package com.xixi.todo.nativeapp.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * 待办提醒调度 —— 对齐桌面 app.py collect_reminders 的口径：
 *   - 未完成的待办，due + time 到点弹通知
 *   - 逾期任务每天提醒一次（键带今天日期）
 *   - 超过 6 小时宽限期的陈旧提醒只记去重键、不弹窗（避免晚上开应用被轰炸）
 *
 * 用 AlarmManager 精确定时：每条待办一个 alarm，改数据时整体重排。
 * 去重键存 SharedPreferences，重启不重复。
 */
object ReminderScheduler {
    const val CHANNEL_ID = "xixi_todo_reminder"
    const val ACTION_REMIND = "com.xixi.todo.nativeapp.REMIND"
    private const val PREFS = "xixi_todo_reminder"
    private const val KEY_NOTIFIED = "notified"
    private const val KEY_CODES = "scheduled_codes"
    private const val GRACE_MINUTES = 360
    private const val REQ_BASE = 1000

    /** Android 13+ 需要运行时权限；13 以下 manifest 声明即可。 */
    fun hasPermission(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(
            CHANNEL_ID, "待办提醒", NotificationManager.IMPORTANCE_HIGH
        ).apply { description = "到点提醒和逾期提醒" }
        nm.createNotificationChannel(ch)
    }

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * 去重键集合。★存 "key|timestamp" 到 StringSet（SharedPreferences 不保序），
     * 读取时按 timestamp 排序，淘汰真正最早的 2000 条。
     * 原来直接 HashSet.takeLast(2000) 是随机的，会把今天的键删掉、留下几个月前的。
     */
    fun notified(ctx: Context): MutableSet<String> {
        val stored = prefs(ctx).getStringSet(KEY_NOTIFIED, emptySet()) ?: emptySet()
        return stored.map { raw ->
            val i = raw.lastIndexOf('|')
            // ★兼容升级前的裸 key（如 t123|2026-12-02|09:00）：末段不是纯数字时间戳，
            //   整条就是 key。原来无脑截最后一段，会把 key 截短 → 升级后重复提醒。
            if (i > 0 && raw.substring(i + 1).all { it.isDigit() }) raw.substring(0, i)
            else raw
        }.toHashSet()
    }

    fun markNotified(ctx: Context, keys: Collection<String>) {
        if (keys.isEmpty()) return
        val now = System.currentTimeMillis().toString()
        val stored = (prefs(ctx).getStringSet(KEY_NOTIFIED, emptySet()) ?: emptySet()).toMutableSet()
        val existing = notified(ctx)
        keys.forEach { k -> if (k !in existing) stored.add("$k|$now") }
        // key 里本身含 |，按最后一个 | 分隔时间；排序取最近 2000
        val keep = stored.sortedBy { raw ->
            raw.substringAfterLast('|').toLongOrNull() ?: 0L
        }.takeLast(2000).toSet()
        prefs(ctx).edit().putStringSet(KEY_NOTIFIED, keep).apply()
    }

    /**
     * 重排全部提醒。必须在待办数据变化后调用（persist 成功时）。
     * 重复任务推进后 due 变了，旧 alarm 会被同 id 的新 alarm 覆盖。
     */
    @Synchronized
    fun reschedule(ctx: Context, todos: List<Todo>) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        // ★精确取消：只取消上次记录的 reqCode，不再猜 0..500 —— 待办超 500 条会漏。
        val prevCodes = prefs(ctx).getStringSet(KEY_CODES, emptySet()) ?: emptySet()
        for (code in prevCodes) {
            val pi = PendingIntent.getBroadcast(
                ctx, code.toInt(), Intent(ctx, ReminderReceiver::class.java).apply {
                    action = ACTION_REMIND
                },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: continue
            am.cancel(pi); pi.cancel()
        }
        prefs(ctx).edit().putStringSet(KEY_CODES, emptySet<String>()).apply()

        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val seen = notified(ctx)
        val codes = HashSet<String>()

        for (t in todos) {
            if (t.done || t.due.isBlank()) continue
            val due = runCatching { LocalDate.parse(t.due) }.getOrNull() ?: continue
            val timeParts = t.time.split(":")
            val hh = timeParts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..23 } ?: 9
            val mm = timeParts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..59 } ?: 0
            val key: String
            var fireAt: LocalDateTime

            if (due.isBefore(today)) {
                key = "${t.id}|${t.due}|overdue|$today"
                if (key in seen) continue
                // ★2026-12-10：逾期项原来每次重排都 now+1分钟 —— 用户频繁编辑待办时
                //   重排不断触发，闹钟被一次次推到未来，永远不响。改成固定当天 9:00；
                //   已过 9 点就立即响（+5s）。同一天多次重排时间不再往后漂。
                val fixed = LocalDateTime.of(today, java.time.LocalTime.of(9, 0))
                fireAt = if (fixed.isBefore(now)) now.plusSeconds(5) else fixed
            } else {
                // ★未来日期也排（原来直接 continue，跨天/重启后再没机会排 → 永远不提醒）
                key = "${t.id}|${t.due}|${if (t.time.isBlank()) "day" else t.time}"
                if (key in seen) continue
                fireAt = LocalDateTime.of(due, java.time.LocalTime.of(hh, mm))
                if (fireAt.isBefore(now.minusMinutes(GRACE_MINUTES.toLong()))) {
                    markNotified(ctx, listOf(key))
                    continue
                }
                if (fireAt.isBefore(now)) fireAt = now.plusSeconds(5)
            }

            // ★reqCode：id 哈希做基准 + 线性探测解决碰撞。
            //   原来只用 hashCode%100000，300 条待办约 45% 概率碰撞，
            //   碰上的那条会被 FLAG_UPDATE_CURRENT 覆盖 → 永远不提醒。
            var req = (t.id.hashCode() and 0x7FFFFFFF) % 100000
            var attempts = 0
            while (req.toString() in codes && attempts < 1000) {
                req = (req + 1) % 100000
                attempts++
            }
            val intent = Intent(ctx, ReminderReceiver::class.java).apply {
                action = ACTION_REMIND
                putExtra("key", key)
                putExtra("id", t.id)          // ★Receiver 按 id 精确匹配，不再按标题
                putExtra("title", t.title.take(60))
                putExtra("due", t.due)
                putExtra("time", t.time)
                putExtra("overdue", due.isBefore(today))
            }
            val pi = PendingIntent.getBroadcast(
                ctx, req, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val ms = fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val set = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
                } else {
                    am.set(AlarmManager.RTC_WAKEUP, ms, pi)
                }
                true
            }.getOrElse {
                android.util.Log.w("ReminderScheduler", "set alarm failed: ${it.message}")
                false
            }
            if (set) codes.add(req.toString())
            else android.util.Log.w("ReminderScheduler", "排程失败 key=$key fire=$fireAt")
        }
        prefs(ctx).edit().putStringSet(KEY_CODES, codes).apply()
    }

    /** 清空所有提醒（清除已完成 / 数据恢复时用）。 */
    @Synchronized
    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prevCodes = prefs(ctx).getStringSet(KEY_CODES, emptySet()) ?: emptySet()
        for (code in prevCodes) {
            val pi = PendingIntent.getBroadcast(
                ctx, code.toInt(), Intent(ctx, ReminderReceiver::class.java).apply {
                    action = ACTION_REMIND
                },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            ) ?: continue
            am.cancel(pi); pi.cancel()
        }
        prefs(ctx).edit().putStringSet(KEY_CODES, emptySet<String>()).apply()
    }
}

/** 到点收广播、弹通知、记去重键。 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        android.util.Log.i("ReminderReceiver", "onReceive action=${intent.action}")
        if (intent.action != ReminderScheduler.ACTION_REMIND) return
        val key = intent.getStringExtra("key") ?: return
        val id = intent.getStringExtra("id") ?: ""
        val title = intent.getStringExtra("title") ?: "待办"
        val due = intent.getStringExtra("due") ?: ""
        val time = intent.getStringExtra("time") ?: ""
        val overdue = intent.getBooleanExtra("overdue", false)

        // 再判一次完成状态：alarm 触发时任务可能已被勾掉
        val list = TodoStore.load(ctx)
        // ★按 id 精确匹配：原来按标题，同名任务（周会）一条完成一条未完成会误弹
        val stillPending = list.any { t ->
            t.id == id && !t.done && t.due == due &&
                (t.time == time || (t.time.isBlank() && time.isBlank()))
        }
        if (stillPending) {
            // ★照徒步小记：发通知前双检权限（个别 ROM 上 notify 会抛 SecurityException）
            if (!androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled() ||
                !ReminderScheduler.hasPermission(ctx)) return
            ReminderScheduler.ensureChannel(ctx)
            // ★点通知打开 App（原来没有 contentIntent，点了没反应）
            val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pi = PendingIntent.getActivity(
                ctx, key.hashCode() and Int.MAX_VALUE, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
            )
            val content = if (overdue) "已逾期 · $due" else
                if (time.isNotBlank()) "$due $time" else due
            val contentText = when {
                overdue -> "已逾期：$title"
                time.isNotBlank() -> "$time $title"
                else -> "今天到期：$title"
            }
            val n = NotificationCompat.Builder(ctx, ReminderScheduler.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pi)
                .setContentTitle("待办提醒")
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            val sent = runCatching {
                androidx.core.app.NotificationManagerCompat.from(ctx).notify(
                    (key.hashCode() and Int.MAX_VALUE), n
                )
                true
            }.getOrDefault(false)
            // ★只有真的弹了通知才记键：任务已完成/已改期时不记，
            //   否则用户后来改回未完成、due 改回原值，键已在 seen 里 → 永远不再提醒。
            if (sent) ReminderScheduler.markNotified(ctx, listOf(key))
        }
    }
}
