package com.xixi.todo.nativeapp.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.xixi.todo.nativeapp.MainActivity
import com.xixi.todo.nativeapp.R
import com.xixi.todo.nativeapp.data.Prefs
import com.xixi.todo.nativeapp.data.Todo
import com.xixi.todo.nativeapp.data.TodoStore
import com.xixi.todo.nativeapp.data.TodoSync
import com.xixi.todo.nativeapp.data.advanceRepeat
import com.xixi.todo.nativeapp.ui.theme.ThemePrefs
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * 桌面小部件（AppWidget / RemoteViews）—— 与电脑版、手机版共用同一份 todos.json，
 * 所以 WebDAV 同步落地的数据会直接反映到桌面，小部件里勾选也会写回并补推云端。
 *
 * 三套样式（设置 → 外观 → 桌面小部件样式，默认「经典清单」）：
 *   · classic  经典清单：方框 + 标题 + 优先级点 + 进度条 + 新建
 *   · card     卡片玻璃：靛蓝分组底 + 独立任务小卡 + 日期标签
 *   · minimal  极简一行：矮卡摘要 + 进度条 + 新建
 *
 * 交互：点方框直接勾选完成（重复任务按 advanceRepeat 推进，大项联动分项）、
 * 点标题打开 App 并定位该条、点「＋」打开新建；数据变化即时刷新。
 */
class TodoWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, appWidgetIds: IntArray) {
        WidgetUpdater.refreshAll(ctx)
        WidgetUpdater.syncAndRefresh(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == WidgetUpdater.ACTION_TOGGLE) {
            val id = intent.getStringExtra(WidgetUpdater.EXTRA_ID) ?: return
            WidgetUpdater.toggle(ctx, id)
            WidgetUpdater.refreshAll(ctx)
            WidgetUpdater.syncAndRefresh(ctx)
        }
    }
}

/** 小部件在 App 进程外改了数据，用这个计数提醒前台 TodoApp 回读磁盘。 */
object WidgetRoute {
    val externalEdits = AtomicInteger(0)
}

object WidgetUpdater {
    const val ACTION_TOGGLE = "com.xixi.todo.nativeapp.widget.TOGGLE"
    const val ACTION_OPEN = "com.xixi.todo.nativeapp.widget.OPEN"
    const val ACTION_NEW = "com.xixi.todo.nativeapp.action.NEW_TODO"
    const val EXTRA_ID = "todo_id"

    private val ROW_IDS = intArrayOf(R.id.row0, R.id.row1, R.id.row2, R.id.row3)
    private val CARD_IDS = intArrayOf(R.id.card0, R.id.card1, R.id.card2, R.id.card3)
    private val CB_IDS = intArrayOf(R.id.cb0, R.id.cb1, R.id.cb2, R.id.cb3)
    private val TITLE_IDS = intArrayOf(R.id.title0, R.id.title1, R.id.title2, R.id.title3)
    private val DOT_IDS = intArrayOf(R.id.dot0, R.id.dot1, R.id.dot2, R.id.dot3)
    private val DUE_IDS = intArrayOf(R.id.due0, R.id.due1, R.id.due2, R.id.due3)
    private val EXECUTOR = Executors.newSingleThreadExecutor { r -> Thread(r, "todo-widget-sync") }

    private fun component(ctx: Context) = ComponentName(ctx, TodoWidgetProvider::class.java)

    /** 刷新桌面上所有本 App 的小部件实例；设置切换样式后也调这里。 */
    fun refreshAll(ctx: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = mgr.getAppWidgetIds(component(ctx))
            if (ids.isEmpty()) return
            val style = Prefs.getString(ctx, Prefs.KEY_WIDGET_STYLE, "classic")
            val dark = isDark(ctx)
            val views = build(ctx, style, dark)
            ids.forEach { mgr.updateAppWidget(it, views) }
        } catch (t: Throwable) {
            Log.w("TodoWidget", "刷新小部件失败", t)
        }
    }

    /**
     * 后台轻量同步：先把本地未推改动补推上云，再拉云端 meta；
     * 有更新且无双端冲突时覆盖本地并刷新桌面。无 WebDAV 配置时只刷新不联网。
     */
    fun syncAndRefresh(ctx: Context) {
        try {
            EXECUTOR.execute {
                try {
                    val cfg = TodoSync.load(ctx)
                    if (cfg.ready) {
                        val localTs = TodoStore.readMeta(ctx)
                        val pushed = TodoStore.readPushedAt(ctx)
                        if (localTs > pushed) {
                            val r = TodoSync.upload(ctx, TodoStore.serialize(TodoStore.load(ctx)), localTs)
                            if (r.first) TodoSync.markSynced(ctx, localTs)
                        }
                        val (remoteTs, _) = TodoSync.pollMeta(ctx)
                        val afterLocalTs = TodoStore.readMeta(ctx)
                        if (remoteTs > afterLocalTs && !TodoSync.hasConflict(ctx, remoteTs)) {
                            val pull = TodoSync.download(ctx)
                            val parsed = pull.first?.let { TodoStore.parse(it.content) }
                            if (parsed != null) {
                                TodoStore.backupBeforeOverwrite(ctx)
                                if (TodoStore.save(ctx, parsed)) {
                                    TodoSync.markSynced(ctx, pull.first!!.updatedAt)
                                    WidgetRoute.externalEdits.incrementAndGet()
                                }
                            }
                        }
                    }
                } catch (t: Throwable) {
                    Log.w("TodoWidget", "小部件轻量同步失败（不影响使用）", t)
                }
                refreshAll(ctx)
            }
        } catch (ignored: Throwable) {}
    }

    /** 与 TodoApp.applyToggleTodo 同一套完成/恢复语义（重复任务推进 + 父子联动）。 */
    fun toggle(ctx: Context, id: String) {
        val list = TodoStore.load(ctx)
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return
        val t = list[i]
        val now = System.currentTimeMillis()
        if (t.done) {
            list[i] = t.copy(done = false, doneAt = null)
            if (t.parentId.isBlank()) {
                for (j in list.indices) {
                    val k = list[j]
                    if (k.parentId == t.id && k.done) list[j] = k.copy(done = false, doneAt = null)
                }
            }
        } else {
            list[i] = if (t.parentId.isBlank()) advanceRepeat(t)
                      else t.copy(done = true, doneAt = now)
            if (t.parentId.isBlank()) {
                for (j in list.indices) {
                    val k = list[j]
                    if (k.parentId == t.id && !k.done) list[j] = k.copy(done = true, doneAt = now)
                }
            }
        }
        if (TodoStore.save(ctx, list)) {
            TodoStore.writeMeta(ctx, now)
            WidgetRoute.externalEdits.incrementAndGet()
        }
    }

    private fun isDark(ctx: Context): Boolean {
        val sysDark = (ctx.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        return ThemePrefs.resolve(ThemePrefs.load(ctx), sysDark)
    }

    private fun openPi(ctx: Context, id: String? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            action = ACTION_OPEN
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (id != null) putExtra(EXTRA_ID, id)
        }
        return PendingIntent.getActivity(ctx, 701, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun newPi(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            action = ACTION_NEW
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(ctx, 702, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun togglePi(ctx: Context, id: String): PendingIntent {
        val i = Intent(ctx, TodoWidgetProvider::class.java).apply {
            action = ACTION_TOGGLE
            putExtra(EXTRA_ID, id)
            `package` = ctx.packageName
        }
        return PendingIntent.getBroadcast(ctx, id.hashCode(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun build(ctx: Context, style: String, dark: Boolean): RemoteViews {
        val layout = when (style) {
            "card" -> R.layout.widget_card
            "minimal" -> R.layout.widget_minimal
            else -> R.layout.widget_classic
        }
        val views = RemoteViews(ctx.packageName, layout)
        val all = TodoStore.load(ctx)
        val roots = all.filter { it.parentId.isBlank() }
        val doneCount = roots.count { it.done }
        val total = roots.size
        val pending = sortTodos(roots.filter { !it.done })
        val today = LocalDate.now()
        val todayStr = today.toString()
        val overdue = pending.count { it.due.isNotBlank() && it.due < todayStr }
        val pct = if (total > 0) doneCount * 100 / total else 0

        val ink = if (dark) -1 else -0x1000000
        val muted = if (dark) 0xFFB6C2D6.toInt() else 0xFF64748B.toInt()
        val accent = if (dark) 0xFFA5B4FC.toInt() else 0xFF4F46E5.toInt()
        val danger = if (dark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()
        val cbOff = if (dark) R.drawable.widget_cb_off_dark else R.drawable.widget_cb_off_light
        val rootBg = if (style == "card")
            (if (dark) R.drawable.widget_card_bg_dark else R.drawable.widget_card_bg_light)
        else (if (dark) R.drawable.widget_bg_dark else R.drawable.widget_bg_light)
        views.setInt(R.id.widget_root, "setBackgroundResource", rootBg)
        views.setTextColor(R.id.widget_title, ink)
        views.setTextColor(R.id.widget_sub, muted)
        views.setTextColor(R.id.widget_done, muted)
        views.setTextColor(R.id.widget_new, if (style == "minimal") -1 else accent)
        views.setProgressBar(R.id.widget_progress, pct, 100, false)
        // RemoteViews 没有直接换 progressDrawable 的接口，深浅槽色由代码设置 ProgressBar tint 兜底
        views.setInt(R.id.widget_progress, "setBackgroundResource", android.R.color.transparent)
        views.setOnClickPendingIntent(R.id.widget_new, newPi(ctx))

        when (style) {
            "card" -> {
                views.setTextColor(R.id.widget_title, if (dark) 0xFFC7D2FE.toInt() else 0xFF312E81.toInt())
                views.setTextColor(R.id.widget_sub, if (dark) 0xFFA5B4FC.toInt() else 0xFF6366F1.toInt())
                views.setTextColor(R.id.widget_done, if (dark) 0xFFA5B4FC.toInt() else 0xFF6366F1.toInt())
                views.setTextColor(R.id.widget_new, if (dark) 0xFFC7D2FE.toInt() else 0xFF312E81.toInt())
                views.setTextViewText(R.id.widget_title, "未完成")
                views.setTextViewText(R.id.widget_sub,
                    "$total 项" + (if (overdue > 0) " · $overdue 逾期" else ""))
                views.setTextViewText(R.id.widget_done, "$doneCount / $total 完成")
                val innerBg = if (dark) R.drawable.widget_inner_dark else R.drawable.widget_inner_light
                for (i in CARD_IDS.indices) {
                    val cardId = CARD_IDS[i]
                    val cbId = CB_IDS[i]
                    val titleId = TITLE_IDS[i]
                    val dueId = DUE_IDS[i]
                    views.setInt(cardId, "setBackgroundResource", innerBg)
                    views.setTextColor(titleId, ink)
                    if (i < pending.size) {
                        val t = pending[i]
                        views.setViewVisibility(cardId, View.VISIBLE)
                        views.setTextViewText(titleId, t.title)
                        views.setTextColor(cbId, if (dark) -1 else -0x1000000)
                        views.setInt(cbId, "setBackgroundResource", cbOff)
                        views.setTextViewText(cbId, "")
                        views.setTextViewText(dueId, dueLabel(t, today))
                        views.setTextColor(dueId, if (t.due.isNotBlank() && t.due < todayStr) danger else muted)
                        views.setOnClickPendingIntent(cardId, openPi(ctx, t.id))
                        views.setOnClickPendingIntent(cbId, togglePi(ctx, t.id))
                    } else {
                        views.setViewVisibility(cardId, View.GONE)
                    }
                }
            }
            "minimal" -> {
                views.setTextViewText(R.id.widget_title, "未完成 ${pending.size} 项")
                views.setTextViewText(R.id.widget_sub,
                    if (pending.isEmpty()) "全部完成，太棒了！"
                    else pending.take(2).joinToString(" · ") { it.title })
                views.setTextViewText(R.id.widget_done, "已完成 $doneCount / $total")
                views.setOnClickPendingIntent(R.id.widget_summary, openPi(ctx))
            }
            else -> {
                val now = java.util.Date()
                val fmt = java.text.SimpleDateFormat("M月d日", java.util.Locale.getDefault())
                views.setTextViewText(R.id.widget_title, ctx.getString(R.string.app_name))
                views.setTextViewText(R.id.widget_sub, "${fmt.format(now)} · ${pending.size} 项")
                views.setTextViewText(R.id.widget_done, "已完成 $doneCount / $total")
                for (i in ROW_IDS.indices) {
                    val rowId = ROW_IDS[i]
                    val cbId = CB_IDS[i]
                    val titleId = TITLE_IDS[i]
                    val dotId = DOT_IDS[i]
                    views.setTextColor(titleId, ink)
                    if (i < pending.size) {
                        val t = pending[i]
                        views.setViewVisibility(rowId, View.VISIBLE)
                        views.setTextViewText(titleId, t.title)
                        views.setTextColor(cbId, if (dark) -1 else -0x1000000)
                        views.setInt(cbId, "setBackgroundResource", cbOff)
                        views.setTextViewText(cbId, "")
                        views.setViewVisibility(dotId, View.VISIBLE)
                        views.setInt(dotId, "setBackgroundResource", when (t.priority) {
                            "high" -> R.drawable.widget_dot_high
                            "low" -> R.drawable.widget_dot_low
                            else -> R.drawable.widget_dot_medium
                        })
                        views.setOnClickPendingIntent(rowId, openPi(ctx, t.id))
                        views.setOnClickPendingIntent(cbId, togglePi(ctx, t.id))
                    } else {
                        views.setViewVisibility(rowId, View.GONE)
                    }
                }
                if (pending.isEmpty()) {
                    views.setViewVisibility(R.id.row0, View.VISIBLE)
                    views.setTextViewText(R.id.title0, "全部完成，太棒了！")
                    views.setTextColor(R.id.title0, muted)
                    views.setViewVisibility(R.id.cb0, View.GONE)
                    views.setViewVisibility(R.id.dot0, View.GONE)
                    views.setOnClickPendingIntent(R.id.row0, openPi(ctx))
                }
            }
        }
        return views
    }

    private fun dueLabel(t: Todo, today: LocalDate): String = when {
        t.due.isBlank() -> ""
        t.due < today.toString() -> "逾期"
        t.due == today.toString() -> "今天"
        t.due == today.plusDays(1).toString() -> "明天"
        else -> {
            val parts = t.due.split("-")
            if (parts.size == 3) "${parts[1].toIntOrNull() ?: 0}月${parts[2].toIntOrNull() ?: 0}日"
            else t.due
        }
    }
}
