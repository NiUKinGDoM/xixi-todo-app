package com.xixi.todo.nativeapp.ui

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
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
import java.util.Collections
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * 桌面小部件（AppWidget / RemoteViews）—— 与电脑版、手机版共用同一份 todos.json，
 * 所以 WebDAV 同步落地的数据会直接反映到桌面，小部件里勾选也会写回并补推云端。
 *
 * 两套样式（设置 → 外观 → 桌面小部件，弹窗选择，默认「经典清单」）：
 *   · classic  经典清单：方框 + 标题 + 截止时间 + 重要度点 + 进度条 + 新建
 *   · card     卡片玻璃：靛蓝分组底 + 独立任务小卡 + 截止时间 + 重要度点
 *
 * 可配：分类筛选、背景透明度（20%~100%）、截止时间 / 重要度 / 进度条开关。
 * 点方框直接勾选完成，先播放「横线划过 + 勾选 + 变灰」两段过渡再消失；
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
            WidgetUpdater.strikeThenComplete(ctx, id)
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

    private const val STRIKE_FLAGS = 0x11   // Paint.STRIKE_THRU_TEXT_FLAG(0x10) | ANTIALIAS_FLAG(0x1)
    private const val PLAIN_FLAGS = 0x1
    private val ROW_IDS = intArrayOf(R.id.row0, R.id.row1, R.id.row2, R.id.row3, R.id.row4)
    private val CARD_IDS = intArrayOf(R.id.card0, R.id.card1, R.id.card2, R.id.card3, R.id.card4)
    private val CB_IDS = intArrayOf(R.id.cb0, R.id.cb1, R.id.cb2, R.id.cb3, R.id.cb4)
    private val TITLE_IDS = intArrayOf(R.id.title0, R.id.title1, R.id.title2, R.id.title3, R.id.title4)
    private val DOT_IDS = intArrayOf(R.id.dot0, R.id.dot1, R.id.dot2, R.id.dot3, R.id.dot4)
    private val DUE_IDS = intArrayOf(R.id.due0, R.id.due1, R.id.due2, R.id.due3, R.id.due4)
    private val ALPHA_STEPS = intArrayOf(20, 40, 60, 80, 100)
    // 静态引用五档透明度，确保 R8 资源压缩不会删掉任何一档（不用 getIdentifier 反射）
    private val BG_CLASSIC_L = intArrayOf(
        R.drawable.widget_bg_l_20, R.drawable.widget_bg_l_40, R.drawable.widget_bg_l_60,
        R.drawable.widget_bg_l_80, R.drawable.widget_bg_l_100)
    private val BG_CLASSIC_D = intArrayOf(
        R.drawable.widget_bg_d_20, R.drawable.widget_bg_d_40, R.drawable.widget_bg_d_60,
        R.drawable.widget_bg_d_80, R.drawable.widget_bg_d_100)
    private val BG_CARD_L = intArrayOf(
        R.drawable.widget_card_bg_l_20, R.drawable.widget_card_bg_l_40, R.drawable.widget_card_bg_l_60,
        R.drawable.widget_card_bg_l_80, R.drawable.widget_card_bg_l_100)
    private val BG_CARD_D = intArrayOf(
        R.drawable.widget_card_bg_d_20, R.drawable.widget_card_bg_d_40, R.drawable.widget_card_bg_d_60,
        R.drawable.widget_card_bg_d_80, R.drawable.widget_card_bg_d_100)
    private val BG_INNER_L = intArrayOf(
        R.drawable.widget_inner_l_20, R.drawable.widget_inner_l_40, R.drawable.widget_inner_l_60,
        R.drawable.widget_inner_l_80, R.drawable.widget_inner_l_100)
    private val BG_INNER_D = intArrayOf(
        R.drawable.widget_inner_d_20, R.drawable.widget_inner_d_40, R.drawable.widget_inner_d_60,
        R.drawable.widget_inner_d_80, R.drawable.widget_inner_d_100)
    private val EXECUTOR = Executors.newSingleThreadExecutor { r -> Thread(r, "todo-widget-sync") }
    private val strikeHandler = Handler(Looper.getMainLooper())
    private val animating = Collections.synchronizedSet(HashSet<String>())

    private fun component(ctx: Context) = ComponentName(ctx, TodoWidgetProvider::class.java)

    /** 刷新桌面上所有本 App 的小部件实例；设置切换样式/分类/透明度/显示项后也调这里。 */
    fun refreshAll(ctx: Context, strikeId: String? = null, faded: Boolean = false) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val ids = mgr.getAppWidgetIds(component(ctx))
            if (ids.isEmpty()) return
            val style = Prefs.getString(ctx, Prefs.KEY_WIDGET_STYLE, "classic").let {
                if (it == "card") "card" else "classic"
            }
            val dark = isDark(ctx)
            val views = build(ctx, style, dark, strikeId, faded)
            ids.forEach { mgr.updateAppWidget(it, views) }
        } catch (t: Throwable) {
            Log.w("TodoWidget", "刷新小部件失败", t)
        }
    }

    /**
     * 点方框完成：先立即把该行渲染成「横线划过 + 勾选 + 变灰」（150ms），
     * 再淡化一下（到 320ms），最后提交完成并从列表移除 —— RemoteViews 不支持
     * 逐帧动画，用两段状态更新实现「划掉 → 消失」的节奏，同时防重复点击。
     */
    fun strikeThenComplete(ctx: Context, id: String) {
        if (!animating.add(id)) return
        refreshAll(ctx, strikeId = id)
        strikeHandler.postDelayed({ refreshAll(ctx, strikeId = id, faded = true) }, 150)
        strikeHandler.postDelayed({
            animating.remove(id)
            toggle(ctx, id)
            refreshAll(ctx)
            syncAndRefresh(ctx)
        }, 320)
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

    /** 动画过渡期禁用该行点击，防止连点重复提交。 */
    private fun noopPi(ctx: Context): PendingIntent {
        val i = Intent(ctx, TodoWidgetProvider::class.java).apply {
            action = "com.xixi.todo.nativeapp.widget.NOOP"
            `package` = ctx.packageName
        }
        return PendingIntent.getBroadcast(ctx, 799, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun alphaStep(ctx: Context): Int = when (Prefs.getInt(ctx, Prefs.KEY_WIDGET_ALPHA, 100)) {
        in Int.MIN_VALUE..20 -> 20
        in 21..40 -> 40
        in 41..60 -> 60
        in 61..80 -> 80
        else -> 100
    }

    private fun alphaIndex(pct: Int): Int = ALPHA_STEPS.indexOf(pct).coerceAtLeast(0)

    private fun rootBg(style: String, dark: Boolean, pct: Int): Int {
        val i = alphaIndex(pct)
        return when {
            style == "card" && dark -> BG_CARD_D[i]
            style == "card" -> BG_CARD_L[i]
            dark -> BG_CLASSIC_D[i]
            else -> BG_CLASSIC_L[i]
        }
    }

    private fun innerBg(dark: Boolean, pct: Int): Int =
        (if (dark) BG_INNER_D else BG_INNER_L)[alphaIndex(pct)]

    private fun build(
        ctx: Context, style: String, dark: Boolean, strikeId: String?, faded: Boolean
    ): RemoteViews {
        val layout = if (style == "card") R.layout.widget_card else R.layout.widget_classic
        val views = RemoteViews(ctx.packageName, layout)
        val pct = alphaStep(ctx)
        val showDue = Prefs.getBool(ctx, Prefs.KEY_WIDGET_SHOW_DUE, true)
        val showPriority = Prefs.getBool(ctx, Prefs.KEY_WIDGET_SHOW_PRIORITY, true)
        val showProgress = Prefs.getBool(ctx, Prefs.KEY_WIDGET_SHOW_PROGRESS, true)
        val category = Prefs.getString(ctx, Prefs.KEY_WIDGET_CATEGORY, "").trim()

        val all = TodoStore.load(ctx)
        val roots = all.filter {
            it.parentId.isBlank() && (category.isBlank() || it.category == category)
        }
        val doneCount = roots.count { it.done }
        val total = roots.size
        val pending = sortTodos(roots.filter { !it.done })
        val doneRoots = sortTodos(roots.filter { it.done })
        // 未完成在前、已完成在后；固定留 1 行给最近完成的条目（划线＋勾选），
        // 保证待办多时已完成的也能在小部件里看到；分项紧跟所属大项缩进显示
        fun appendTree(list: List<Todo>, target: MutableList<Pair<Todo, Boolean>>) {
            for (p in list) {
                target.add(p to false)
                val kids = all.filter { it.parentId == p.id }
                    .sortedWith(compareBy<Todo> { it.done }
                        .thenBy { it.order ?: Int.MAX_VALUE }.thenBy { it.createdAt })
                for (k in kids) target.add(k to true)
            }
        }
        val pendingRows = mutableListOf<Pair<Todo, Boolean>>()
        appendTree(pending, pendingRows)
        val doneRows = mutableListOf<Pair<Todo, Boolean>>()
        appendTree(doneRoots.sortedByDescending { it.doneAt ?: 0L }, doneRows)
        val rows = mutableListOf<Pair<Todo, Boolean>>()
        val doneQuota = if (doneRows.isNotEmpty()) 1 else 0
        rows.addAll(pendingRows.take(ROW_IDS.size - doneQuota))
        rows.addAll(doneRows.take(ROW_IDS.size - rows.size))
        val today = LocalDate.now()
        val todayStr = today.toString()
        val overdue = pending.count { it.due.isNotBlank() && it.due < todayStr }
        val progress = if (total > 0) doneCount * 100 / total else 0

        val ink = if (dark) -1 else -0x1000000
        val muted = if (dark) 0xFFB6C2D6.toInt() else 0xFF64748B.toInt()
        val accent = if (dark) 0xFFA5B4FC.toInt() else 0xFF4F46E5.toInt()
        val danger = if (dark) 0xFFF87171.toInt() else 0xFFDC2626.toInt()
        val strikeColor = if (dark) 0xFFCBD5E1.toInt() else 0xFF475569.toInt()
        val cbOff = if (dark) R.drawable.widget_cb_off_dark else R.drawable.widget_cb_off_light
        val cbSubOff = if (dark) R.drawable.widget_cb_sub_dark else R.drawable.widget_cb_sub_light

        views.setInt(R.id.widget_root, "setBackgroundResource", rootBg(style, dark, pct))
        views.setTextColor(R.id.widget_title, ink)
        views.setTextColor(R.id.widget_sub, muted)
        views.setTextColor(R.id.widget_done, muted)
        views.setTextColor(R.id.widget_new, accent)
        views.setViewVisibility(R.id.widget_progress, if (showProgress) View.VISIBLE else View.GONE)
        views.setProgressBar(R.id.widget_progress, progress, 100, false)
        views.setInt(R.id.widget_progress, "setBackgroundResource", android.R.color.transparent)
        views.setOnClickPendingIntent(R.id.widget_new, newPi(ctx))

        val containerIds = if (style == "card") CARD_IDS else ROW_IDS
        val innerRes = innerBg(dark, pct)

        when (style) {
            "card" -> {
                views.setTextColor(R.id.widget_title, if (dark) 0xFFC7D2FE.toInt() else 0xFF312E81.toInt())
                views.setTextColor(R.id.widget_sub, if (dark) 0xFFA5B4FC.toInt() else 0xFF6366F1.toInt())
                views.setTextColor(R.id.widget_done, if (dark) 0xFFA5B4FC.toInt() else 0xFF6366F1.toInt())
                views.setTextColor(R.id.widget_new, if (dark) 0xFFC7D2FE.toInt() else 0xFF312E81.toInt())
                views.setTextViewText(R.id.widget_title, "未完成")
                views.setTextViewText(R.id.widget_sub,
                    (if (category.isNotBlank()) "$category · " else "") +
                        "$total 项" + (if (overdue > 0) " · $overdue 逾期" else ""))
                views.setTextViewText(R.id.widget_done, "$doneCount / $total 完成")
                for (i in containerIds.indices) {
                    views.setInt(containerIds[i], "setBackgroundResource", innerRes)
                }
            }
            else -> {
                val fmt = java.text.SimpleDateFormat("M月d日", java.util.Locale.getDefault())
                // 与 App 顶栏完全同一份自定义标题（TodoApp 存在 xixi_todo_prefs/app_title）
                val appTitle = ctx.getSharedPreferences("xixi_todo_prefs", Context.MODE_PRIVATE)
                    .getString("app_title", ctx.getString(R.string.app_name))
                    ?: ctx.getString(R.string.app_name)
                views.setTextViewText(R.id.widget_title, appTitle)
                views.setTextViewText(R.id.widget_sub,
                    (if (category.isNotBlank()) "$category · " else "${fmt.format(java.util.Date())} · ") +
                        "${rows.size} 项")
                views.setTextViewText(R.id.widget_done, "已完成 $doneCount / $total")
            }
        }

        for (i in containerIds.indices) {
            val rowId = containerIds[i]
            val cbId = CB_IDS[i]
            val titleId = TITLE_IDS[i]
            val dueId = DUE_IDS[i]
            val dotId = DOT_IDS[i]
            views.setTextColor(titleId, ink)
            if (i < rows.size) {
                val (t, isSub) = rows[i]
                val striking = t.id == strikeId
                val isDone = t.done || striking
                views.setViewVisibility(rowId, View.VISIBLE)
                views.setTextViewText(titleId, if (isSub) "↳ ${t.title}" else t.title)
                views.setInt(titleId, "setPaintFlags", if (isDone) STRIKE_FLAGS else PLAIN_FLAGS)
                views.setTextColor(titleId, when {
                    striking && faded -> if (dark) 0xFF5A6780.toInt() else 0xFFCBD5E1.toInt()
                    isDone -> strikeColor
                    isSub -> muted
                    else -> ink
                })

                views.setTextViewText(cbId, if (isDone) "✓" else "")
                views.setTextColor(cbId, if (dark) -1 else -0x1000000)
                // 分项明显右缩进 + 更淡的方框描边，和大项一眼区分开
                val indent = if (isSub) 14f else 0f
                views.setViewLayoutMargin(cbId, RemoteViews.MARGIN_LEFT, indent,
                    android.util.TypedValue.COMPLEX_UNIT_DIP)
                views.setViewLayoutMargin(cbId, RemoteViews.MARGIN_START, indent,
                    android.util.TypedValue.COMPLEX_UNIT_DIP)
                views.setInt(cbId, "setBackgroundResource",
                    if (isDone) R.drawable.widget_cb_on else if (isSub) cbSubOff else cbOff)

                // 分项与已完成项不单独显示截止日期/重要度，元数据跟着未完成大项看
                views.setViewVisibility(dueId, if (showDue && !isSub && !t.done) View.VISIBLE else View.GONE)
                views.setTextViewText(dueId, dueLabel(t, today))
                views.setTextColor(dueId, if (t.due.isNotBlank() && t.due < todayStr) danger else muted)
                views.setViewVisibility(dotId, if (showPriority && !isSub && !t.done) View.VISIBLE else View.GONE)
                views.setInt(dotId, "setBackgroundResource", when (t.priority) {
                    "high" -> R.drawable.widget_dot_high
                    "low" -> R.drawable.widget_dot_low
                    else -> R.drawable.widget_dot_medium
                })

                if (striking) {
                    views.setOnClickPendingIntent(rowId, noopPi(ctx))
                    views.setOnClickPendingIntent(cbId, noopPi(ctx))
                } else {
                    views.setOnClickPendingIntent(rowId, openPi(ctx, t.id))
                    views.setOnClickPendingIntent(cbId, togglePi(ctx, t.id))
                }
            } else {
                views.setViewVisibility(rowId, View.GONE)
            }
        }
        if (rows.isEmpty()) {
            views.setViewVisibility(containerIds[0], View.VISIBLE)
            views.setTextViewText(TITLE_IDS[0], "这里还没有待办")
            views.setTextColor(TITLE_IDS[0], muted)
            views.setViewVisibility(CB_IDS[0], View.GONE)
            views.setViewVisibility(DUE_IDS[0], View.GONE)
            views.setViewVisibility(DOT_IDS[0], View.GONE)
            views.setOnClickPendingIntent(containerIds[0], openPi(ctx))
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
