package com.xixi.todo.nativeapp.ui.theme

import android.content.Context

/**
 * 深浅主题偏好：默认跟随系统，用户点顶栏的切换钮后固定为手动选择。
 *
 * - mode = "system"：跟随系统（默认）
 * - mode = "light" / "dark"：用户手动指定
 * 由 MainActivity 读入并驱动 XiXiTheme(darkTheme=...)，切换即时生效。
 */
object ThemePrefs {
    private const val PREFS = "xixi_todo_prefs"
    private const val KEY = "theme_mode"

    fun load(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "system") ?: "system"

    fun save(ctx: Context, mode: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, mode).apply()
    }

    /** 当前生效的深浅：手动模式优先，否则由调用方传系统值。 */
    fun resolve(mode: String, systemDark: Boolean): Boolean = when (mode) {
        "dark" -> true
        "light" -> false
        else -> systemDark
    }
}
