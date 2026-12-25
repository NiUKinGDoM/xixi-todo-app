package com.xixi.todo.nativeapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 可编辑分类：名称 + 颜色（#RRGGBB）。与待办 category 字段按名称关联。 */
data class CategoryDef(val name: String, val colorHex: String)

/**
 * 分类定义持久化 —— 与桌面版 categories.json 同构，随 WebDAV 独立同步。
 * 云端路径 xixi-todo/categories.json + categories.meta.json，
 * 和 todos.json 各自一套时间戳，互不覆盖。
 */
object Categories {
    val DEFAULT = listOf(
        CategoryDef("收集箱", "#4B82DC"),
        CategoryDef("自媒体", "#F39942"),
        CategoryDef("工作", "#D64BD6"),
        CategoryDef("看书", "#4C97A8"),
        CategoryDef("电影", "#4CCB78"),
        CategoryDef("购物", "#B98F6C"),
        CategoryDef("生活", "#6BA8E8"),
        CategoryDef("学习", "#9B8CE8")
    )

    /** 可选色板（与 Palette 一致） */
    val COLOR_SWATCHES = listOf(
        "#4B82DC", "#F39942", "#D64BD6", "#4C97A8",
        "#4CCB78", "#B98F6C", "#6BA8E8", "#9B8CE8",
        "#E86FA0", "#F0A44B"
    )

    /** 校验并解析分类数组；null 表示格式不对（不能拿空数组覆盖本地）。 */
    fun parse(raw: String): List<CategoryDef>? = try {
        val arr = JSONArray(raw)
        val out = ArrayList<CategoryDef>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val name = o.optString("name", "").trim().take(12)
            val hex = o.optString("color", "").trim()
            if (name.isNotBlank() && hex.matches(Regex("^#[0-9A-Fa-f]{6}$"))) {
                if (out.none { it.name == name }) out.add(CategoryDef(name, hex))
            }
        }
        if (out.isEmpty()) null else out
    } catch (t: Throwable) {
        null
    }

    fun serialize(list: List<CategoryDef>): String {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().put("name", c.name).put("color", c.colorHex))
        }
        return arr.toString(2)
    }

    fun load(ctx: Context): List<CategoryDef> {
        val raw = Prefs.getString(ctx, Prefs.KEY_CATEGORIES, "")
        if (raw.isBlank()) return DEFAULT
        return parse(raw) ?: DEFAULT
    }

    /** 用户编辑分类：落盘并记下「本地最后改动时间」，供同步判新旧。 */
    fun save(ctx: Context, list: List<CategoryDef>) {
        saveRaw(ctx, list)
        Prefs.setLong(ctx, Prefs.KEY_CAT_UPDATED_AT, System.currentTimeMillis())
    }

    /** 云端同步落盘：不更新时间戳，由调用方写入云端时间戳。 */
    fun saveRaw(ctx: Context, list: List<CategoryDef>) {
        Prefs.setString(ctx, Prefs.KEY_CATEGORIES, serialize(list))
    }

    fun readMeta(ctx: Context): Long = Prefs.getLong(ctx, Prefs.KEY_CAT_UPDATED_AT, 0L)

    fun writeMeta(ctx: Context, updatedAt: Long) {
        Prefs.setLong(ctx, Prefs.KEY_CAT_UPDATED_AT, updatedAt)
    }

    fun readPushedAt(ctx: Context): Long = Prefs.getLong(ctx, Prefs.KEY_CAT_PUSHED_AT, 0L)

    fun markPushed(ctx: Context, at: Long) {
        Prefs.setLong(ctx, Prefs.KEY_CAT_PUSHED_AT, at)
    }

    fun parseColor(hex: String, fallback: Long = 0xFF4B82DC): androidx.compose.ui.graphics.Color =
        try {
            androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex))
        } catch (t: Throwable) {
            androidx.compose.ui.graphics.Color(fallback)
        }
}
