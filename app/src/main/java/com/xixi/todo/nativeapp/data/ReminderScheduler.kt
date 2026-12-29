package com.xixi.todo.nativeapp.data

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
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
    const val ACTION_MORNING = "com.xixi.todo.nativeapp.MORNING"
    const val ACTION_COMPLETE = "com.xixi.todo.nativeapp.COMPLETE"
    const val ACTION_TEST = "com.xixi.todo.nativeapp.TEST"
    private const val MORNING_REQ = 99999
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

    /**
     * ★2026-12-11 顶部悬浮横幅（heads-up）关键：渠道必须 IMPORTANCE_HIGH + 有声音/震动。
     *   小米/vivo/MIUI/OriginOS 会按渠道重要性决定通知是"悬浮横幅"还是"悄无声息进通知栏"：
     *   IMPORTANCE_HIGH + 声音 → 横幅滑下来；IMPORTANCE_DEFAULT/LOW → 只进通知栏不弹。
     *   老渠道如果已经建成 DEFAULT（旧版本建的），这里一并升级，否则用户更新后还是不弹。
     */
    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val old = nm.getNotificationChannel(CHANNEL_ID)
        if (old != null && old.importance == NotificationManager.IMPORTANCE_HIGH) return
        val ch = NotificationChannel(
            CHANNEL_ID, "待办提醒", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "到点提醒和逾期提醒（顶部悬浮横幅）"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 300, 200, 300)
            enableLights(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            // 用系统默认通知铃声（不自带音频资源，避免引用不存在的 raw 文件导致无声）
            setSound(
                android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
        }
        nm.createNotificationChannel(ch)
    }

    /**
     * 通知渠道是否被用户手动关掉/降级（小米/vivo 上用户常在通知管理里单独关）。
     * 关了的话，即便 POST_NOTIFICATIONS  granted，横幅也永远不会弹。
     */
    fun channelEnabled(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return true
        val ch = nm.getNotificationChannel(CHANNEL_ID) ?: return true // 还没建，下次 ensure 会建
        return ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    /**
     * 厂商 ROM 的"后台弹窗"/"悬浮通知"权限检测。这些不是 Android 标准权限，
     * 没有公开 API 能读，只能返回"可能需要手动开"的提示，让设置页引导用户去系统设置。
     * 小米：通知管理 → 悬浮通知；vivo：通知管理 → 横幅提醒。
     */
    fun isKnownChineseRom(): Boolean {
        val m = android.os.Build.MANUFACTURER.lowercase(java.util.Locale.ROOT)
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("oppo") ||
            m.contains("vivo") || m.contains("huawei") || m.contains("honor") ||
            m.contains("oneplus") || m.contains("realme") || m.contains("samsung")
    }

    /**
     * 综合权限状态：系统开关 + 通知渠道 + 通知总开关。
     * 返回 (是否已开, 状态说明)。设置页据此显示，用户一眼知道为什么没横幅。
     */
    fun permissionStatus(ctx: Context): Pair<Boolean, String> {
        if (!areEnabled(ctx)) return false to "系统通知未开启"
        if (!channelEnabled(ctx)) return false to "待办提醒渠道被关闭"
        return true to if (isKnownChineseRom())
            "已开启（国产 ROM 若仍不弹横幅，请检查系统的「悬浮通知/横幅提醒」开关）"
        else "已开启，到点会弹顶部横幅"
    }

    fun areEnabled(ctx: Context): Boolean =
        androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled() &&
            hasPermission(ctx)

    /** 跳转到本 App 的系统通知设置页（各 ROM 都支持这个标准 action）。 */
    fun notificationSettingsIntent(ctx: Context): Intent? = try {
        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } catch (t: Throwable) { null }

    /**
     * ★2026-12-11 电池优化 / 自启动限制。
     * 国产 ROM（小米/vivo/OPPO/华为）会把 App 加入省电策略后冻结进程，
     * 闹钟虽由系统调度，但到点拉不起我们的广播接收器 → 不弹通知。
     * 已加白名单返回 true；没加就提示用户去设置里关掉省电/允许自启动。
     */
    fun isIgnoringBatteryOptimizations(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
            ?: return true
        return pm.isIgnoringBatteryOptimizations(ctx.packageName)
    }

    /** 跳到电池优化白名单设置页（国产 ROM 上会落到自启动/省电策略页）。 */
    fun batteryOptimizationIntent(ctx: Context): Intent? = try {
        Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(android.net.Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } catch (t: Throwable) { null }

    /** 兜底：应用详情页（用户可在里面找「自启动/省电策略」）。 */
    fun appDetailsIntent(ctx: Context): Intent? = try {
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    } catch (t: Throwable) { null }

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
        val lead = Prefs.getInt(ctx, Prefs.KEY_REMIND_LEAD, 0).coerceIn(0, 240)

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
                // ★未来日期也排；有时间的任务按「提前提醒」分钟数提前响，
                //   去重键带 lead，改提醒提前量后旧键不会挡住新闹钟
                key = "${t.id}|${t.due}|${if (t.time.isBlank()) "day" else t.time}" +
                    (if (t.time.isBlank() || lead == 0) "" else "|lead$lead")
                if (key in seen) continue
                fireAt = LocalDateTime.of(due, java.time.LocalTime.of(hh, mm))
                if (t.time.isNotBlank() && lead > 0) fireAt = fireAt.minusMinutes(lead.toLong())
                if (fireAt.isBefore(now.minusMinutes(GRACE_MINUTES.toLong()))) {
                    markNotified(ctx, listOf(key))
                    continue
                }
                if (fireAt.isBefore(now)) fireAt = now.plusSeconds(5)
            }

            // ★reqCode：id 哈希做基准 + 线性探测解决碰撞；留出 90000~99999 给晨报/测试
            var req = (t.id.hashCode() and 0x7FFFFFFF) % 90000
            var attempts = 0
            while (req.toString() in codes && attempts < 1000) {
                req = (req + 1) % 90000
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
                putExtra("lead", if (t.time.isBlank()) 0 else lead)
            }
            val pi = PendingIntent.getBroadcast(
                ctx, req, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val ms = fireAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val set = runCatching {
                // ★2026-12-11 用户报「提醒受自启动限制」。改用 setAlarmClock：
                //   系统把它当真正的闹钟（状态栏有闹钟图标），比 setAndAllowWhileIdle
                //   在国产 ROM 上更不容易被自启动/后台限制拦掉。showIntent 点闹钟图标打开 App。
                val showIntent = PendingIntent.getActivity(
                    ctx, (req + 500000),
                    ctx.packageManager.getLaunchIntentForPackage(ctx.packageName),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, showIntent), pi)
                true
            }.getOrElse {
                android.util.Log.w("ReminderScheduler", "set alarm failed: ${it.message}")
                false
            }
            if (set) codes.add(req.toString())
            else android.util.Log.w("ReminderScheduler", "排程失败 key=$key fire=$fireAt")
        }

        // ★每日晨报：固定时间提醒当天有几项任务要完成
        if (Prefs.getBool(ctx, Prefs.KEY_MORNING_REPORT, true)) {
            val mt = Prefs.getString(ctx, Prefs.KEY_MORNING_TIME, "08:00")
            val parts = mt.split(":")
            val mh = parts.getOrNull(0)?.toIntOrNull()?.takeIf { it in 0..23 }
            val mm = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 0..59 }
            if (mh != null && mm != null) {
                val morningKey = "morning|$today|$mt"
                if (morningKey !in seen) {
                    var fire = LocalDateTime.of(today, java.time.LocalTime.of(mh, mm))
                    if (fire.isBefore(now)) fire = fire.plusDays(1)
                    val intent = Intent(ctx, ReminderReceiver::class.java).apply {
                        action = ACTION_MORNING
                        putExtra("key", morningKey)
                    }
                    val pi = PendingIntent.getBroadcast(
                        ctx, MORNING_REQ, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val showIntent = PendingIntent.getActivity(
                        ctx, MORNING_REQ + 500000,
                        ctx.packageManager.getLaunchIntentForPackage(ctx.packageName),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val ok = runCatching {
                        am.setAlarmClock(
                            AlarmManager.AlarmClockInfo(
                                fire.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                                showIntent
                            ), pi
                        )
                        true
                    }.getOrDefault(false)
                    if (ok) codes.add(MORNING_REQ.toString())
                }
            }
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
        when (intent.action) {
            ReminderScheduler.ACTION_MORNING -> {
                showMorningReport(ctx, intent.getStringExtra("key") ?: "morning")
                return
            }
            ReminderScheduler.ACTION_COMPLETE -> {
                completeFromNotification(ctx, intent.getStringExtra("id") ?: "")
                return
            }
            ReminderScheduler.ACTION_TEST -> {
                showTestNotification(ctx)
                return
            }
            ReminderScheduler.ACTION_REMIND -> {}
            else -> return
        }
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
            val lead = intent.getIntExtra("lead", 0)
            val contentText = when {
                overdue -> "已逾期：$title"
                lead > 0 -> "提前 $lead 分钟：$time $title"
                time.isNotBlank() -> "$time $title"
                else -> "今天到期：$title"
            }
            val doneIntent = Intent(ctx, ReminderReceiver::class.java).apply {
                action = ReminderScheduler.ACTION_COMPLETE
                putExtra("id", id)
            }
            val donePi = PendingIntent.getBroadcast(
                ctx, (key.hashCode() and Int.MAX_VALUE) + 1, doneIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // ★2026-12-11 顶部悬浮横幅（heads-up）关键标记：
            //   · CATEGORY_REMINDER：系统/厂商 ROM 识别为提醒，才给横幅待遇
            //   · PRIORITY_HIGH + 渠道 IMPORTANCE_HIGH：横幅从顶部滑下来
            //   · DEFAULT_SOUND|VIBRATE：有声有震动才不会被判静默、降级成不弹
            //   · VISIBILITY_PUBLIC：锁屏也显示
            //   · setTimeoutAfter：横幅 60 秒后自动收，不常驻通知栏
            //   · 用自己的 launcher 图标当 smallIcon（系统 ic_dialog_info 在部分 ROM 被当低优先级）
            val n = NotificationCompat.Builder(ctx, ReminderScheduler.CHANNEL_ID)
                .setSmallIcon(com.xixi.todo.nativeapp.R.mipmap.ic_launcher)
                .setContentIntent(pi)
                .setContentTitle(if (overdue) "待办已逾期" else "待办提醒")
                .setContentText(contentText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setTimeoutAfter(60_000L)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .addAction(
                    NotificationCompat.Action(
                        com.xixi.todo.nativeapp.R.mipmap.ic_launcher, "完成", donePi
                    )
                )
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

    /** 每日晨报：当天要完成几项、其中高优先级与逾期各几项 */
    private fun showMorningReport(ctx: Context, key: String) {
        if (!ReminderScheduler.areEnabled(ctx)) return
        ReminderScheduler.ensureChannel(ctx)
        val today = java.time.LocalDate.now().toString()
        val list = TodoStore.load(ctx)
        val dueToday = list.count { !it.done && it.due == today }
        val high = list.count { !it.done && it.due == today && it.priority == "high" }
        val overdue = list.count { !it.done && it.due.isNotBlank() && it.due < today }
        val title = if (dueToday == 0 && overdue == 0) "今日晨报 · 暂无待办" else "今日晨报 · $dueToday 项待完成"
        val text = buildString {
            append("今天有 $dueToday 项任务要完成")
            if (high > 0) append("，其中高优先级 $high 项")
            if (overdue > 0) append("；另有 $overdue 项已逾期")
            append("。加油！")
        }
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            ctx, (key.hashCode() and Int.MAX_VALUE), launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(com.xixi.todo.nativeapp.R.mipmap.ic_launcher)
            .setContentIntent(pi)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(120_000L)
            .setAutoCancel(true)
            .build()
        val sent = runCatching {
            androidx.core.app.NotificationManagerCompat.from(ctx)
                .notify((key.hashCode() and Int.MAX_VALUE), n)
            true
        }.getOrDefault(false)
        if (sent) ReminderScheduler.markNotified(ctx, listOf(key))
    }

    /** 通知栏「完成」快捷动作：直接勾掉该待办，不用点开 App */
    private fun completeFromNotification(ctx: Context, id: String) {
        if (id.isBlank()) return
        val list = TodoStore.load(ctx).toMutableList()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        list[i] = list[i].copy(done = true, doneAt = System.currentTimeMillis())
        if (TodoStore.save(ctx, list)) {
            ReminderScheduler.reschedule(ctx, list)
        }
    }

    /** 设置页「测试提醒」：5 秒后弹一条测试通知，帮用户确认横幅/权限/渠道都通 */
    private fun showTestNotification(ctx: Context) {
        if (!ReminderScheduler.areEnabled(ctx)) return
        ReminderScheduler.ensureChannel(ctx)
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            ctx, 99998, launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, ReminderScheduler.CHANNEL_ID)
            .setSmallIcon(com.xixi.todo.nativeapp.R.mipmap.ic_launcher)
            .setContentIntent(pi)
            .setContentTitle("提醒测试")
            .setContentText("提醒通道正常，到点会这样弹出横幅")
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setTimeoutAfter(60_000L)
            .setAutoCancel(true)
            .build()
        runCatching {
            androidx.core.app.NotificationManagerCompat.from(ctx).notify(99998, n)
        }
    }
}
