package com.xixi.todo.nativeapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** 可编辑分类：名称 + 颜色（#RRGGBB）。与待办 category 字段按名称关联。 */
data class CategoryDef(val name: String, val colorHex: String)

/** 分类定义持久化（本地偏好，不随 WebDAV 同步；待办上的 category 字段随数据同步）。 */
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

    fun load(ctx: Context): List<CategoryDef> {
        val raw = Prefs.getString(ctx, Prefs.KEY_CATEGORIES, "")
        if (raw.isBlank()) return DEFAULT
        return try {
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
            if (out.isEmpty()) DEFAULT else out
        } catch (t: Throwable) {
            DEFAULT
        }
    }

    fun save(ctx: Context, list: List<CategoryDef>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().put("name", c.name).put("color", c.colorHex))
        }
        Prefs.setString(ctx, Prefs.KEY_CATEGORIES, arr.toString())
    }

    fun parseColor(hex: String, fallback: Long = 0xFF4B82DC): androidx.compose.ui.graphics.Color =
        try {
            androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(hex))
        } catch (t: Throwable) {
            androidx.compose.ui.graphics.Color(fallback)
        }
}
