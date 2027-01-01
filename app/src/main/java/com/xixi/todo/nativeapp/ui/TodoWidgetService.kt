package com.xixi.todo.nativeapp.ui

import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.xixi.todo.nativeapp.R
import com.xixi.todo.nativeapp.data.Prefs
import com.xixi.todo.nativeapp.data.Todo
import com.xixi.todo.nativeapp.data.TodoStore

/**
 * 桌面小部件「已完成区」的远程集合视图服务。
 *
 * RemoteViews 不允许普通 ScrollView，真正可上下滑动必须用 ListView + RemoteViewsFactory。
 * 已完成条目按最近完成顺序排列，分项跟在大项后缩进显示；点击条目直接恢复未完成。
 */
class TodoWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        DoneListFactory(applicationContext)
}

private class DoneListFactory(private val ctx: Context) : RemoteViewsService.RemoteViewsFactory {
    private var items: List<Pair<Todo, Boolean>> = emptyList()

    override fun onCreate() = load()
    override fun onDataSetChanged() = load()
    override fun onDestroy() { items = emptyList() }
    override fun getCount(): Int = items.size
    override fun getViewTypeCount(): Int = 1
    override fun hasStableIds(): Boolean = true
    override fun getItemId(position: Int): Long = items[position].first.id.hashCode().toLong()
    override fun getLoadingView(): RemoteViews? = null

    private fun load() {
        val all = TodoStore.load(ctx)
        val category = Prefs.getString(ctx, Prefs.KEY_WIDGET_CATEGORY, "").trim()
        val doneRoots = all.filter {
            it.parentId.isBlank() && it.done && (category.isBlank() || it.category == category)
        }.sortedByDescending { it.doneAt ?: 0L }
        val limit = Prefs.getInt(ctx, Prefs.KEY_WIDGET_DONE_LINES, 5).coerceIn(0, 10)
        val out = mutableListOf<Pair<Todo, Boolean>>()
        for (p in doneRoots) {
            if (out.size >= limit) break
            out.add(p to false)
            val kids = all.filter { it.parentId == p.id }
                .sortedWith(compareBy<Todo> { it.order ?: Int.MAX_VALUE }.thenBy { it.createdAt })
            for (k in kids.take(2)) {
                if (out.size >= limit) break
                out.add(k to true)
            }
        }
        items = out
    }

    override fun getViewAt(position: Int): RemoteViews {
        val (t, isSub) = items[position]
        val dark = WidgetUpdater.isDark(ctx)
        val style = Prefs.getString(ctx, Prefs.KEY_WIDGET_STYLE, "classic")
        val pct = WidgetUpdater.alphaStep(ctx)
        val views = RemoteViews(ctx.packageName,
            if (style == "card") R.layout.widget_done_item_card else R.layout.widget_done_item_classic)
        if (style == "card") {
            views.setInt(R.id.done_item_root, "setBackgroundResource", WidgetUpdater.innerBg(dark, pct))
        }
        views.setTextViewText(R.id.dtitle, if (isSub) "↳ ${t.title}" else t.title)
        views.setInt(R.id.dtitle, "setPaintFlags", WidgetUpdater.STRIKE_FLAGS)
        views.setTextColor(R.id.dtitle,
            if (dark) 0xFFCBD5E1.toInt() else 0xFF475569.toInt())
        val indent = if (isSub) 14f else 0f
        views.setViewLayoutMargin(R.id.dcb, RemoteViews.MARGIN_LEFT, indent,
            android.util.TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutMargin(R.id.dcb, RemoteViews.MARGIN_START, indent,
            android.util.TypedValue.COMPLEX_UNIT_DIP)
        views.setTextViewText(R.id.dcb, "✓")
        views.setTextColor(R.id.dcb, if (dark) -1 else -0x1000000)
        views.setInt(R.id.dcb, "setBackgroundResource", R.drawable.widget_cb_on)
        // 集合视图必须用 fillInIntent 给父 ListView 的 PendingIntent 模板补 todo_id
        views.setOnClickFillInIntent(R.id.done_item_root,
            Intent().putExtra(WidgetUpdater.EXTRA_ID, t.id))
        return views
    }
}
