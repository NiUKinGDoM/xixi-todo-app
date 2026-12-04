package com.xixi.todo.nativeapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 手机版更新检测 —— 对齐桌面版的多源并行取最高版本。
 * 版本源：仓库根目录 version-android.json（与桌面 version.json 并列）。
 * 手机版本号是四段式 1.0.0.9，逐段比较，不能当浮点/普通字符串比。
 */
object UpdateChecker {
    private const val PREFS = "xixi_todo_prefs"
    private const val KEY_LAST_CHECK = "update_last_check"
    private const val KEY_SKIP = "update_skip_version"
    private const val MIN_INTERVAL = 6 * 60 * 60 * 1000L  // 自动检查 6 小时一次

    data class Update(
        val version: String,
        val notes: String,
        val apk: String,
        val code: Int
    )

    private val sources = listOf(
        "https://raw.githubusercontent.com/NiUKinGDoM/xixi-todo-app/main/version-android.json",
        "https://ghfast.top/https://raw.githubusercontent.com/NiUKinGDoM/xixi-todo-app/main/version-android.json",
        "https://cdn.jsdelivr.net/gh/NiUKinGDoM/xixi-todo-app@main/version-android.json",
        // ★国内直连最快（实测 715ms，jsDelivr 在国内有节点），放前面
        "https://fastly.jsdelivr.net/gh/NiUKinGDoM/xixi-todo-app@main/version-android.json"
    )

    private fun client() = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    /**
     * 下载镜像（按国内速度排序）：ghfast 最快、gh-proxy 次之、官网兜底。
     * GitHub 直连在国内常只有几十 KB/s，镜像能快一个数量级。
     */
    fun downloadMirrors(official: String): List<Pair<String, String>> {
        val direct = official.ifBlank {
            "https://github.com/NiUKinGDoM/xixi-todo-app/releases/latest/download/xixi-todo-android.apk"
        }
        return listOf(
            "高速下载" to "https://gh-proxy.com/$direct",
            "备用下载" to "https://ghfast.top/$direct",
            "官网下载" to direct
        )
    }

    /** 四段式版本比较：a > b 返回正数。非法段按 0。 */
    fun compare(a: String, b: String): Int {
        val pa = a.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        val pb = b.trim().removePrefix("v").split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }; val y = pb.getOrElse(i) { 0 }
            if (x != y) return x - y
        }
        return 0
    }

    /** 并行问所有源，取版本号最高的那份（单个源失败不影响其它）。 */
    suspend fun check(): Update? = withContext(Dispatchers.IO) {
        val jobs = sources.map { url ->
            async(Dispatchers.IO) {
                try {
                    val req = Request.Builder().url(url).header("Cache-Control", "no-cache").build()
                    val body = client().newCall(req).execute().use { r ->
                        if (!r.isSuccessful) null else r.body?.string()
                    }
                    if (body.isNullOrBlank()) return@async null
                    val o = JSONObject(body)
                    val ver = o.optString("version", "")
                    if (ver.isBlank()) return@async null
                    Update(
                        version = ver,
                        notes = o.optString("notes", ""),
                        apk = o.optString("apk", "https://github.com/NiUKinGDoM/xixi-todo-app/releases/latest/download/xixi-todo-android.apk"),
                        code = o.optInt("versionCode", 0)
                    )
                } catch (t: Throwable) {
                    android.util.Log.w("UpdateChecker", "源失败 $url", t)
                    null
                }
            }
        }
        val results = jobs.awaitAll().filterNotNull()
        // 取版本号最高的一份（逐段比较，跟桌面 fetchUpdateManifest 同思路）
        var best: Update? = null
        for (u in results) {
            if (best == null || compare(u.version, best!!.version) > 0) best = u
        }
        best
    }

    fun shouldAutoCheck(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = sp.getLong(KEY_LAST_CHECK, 0L)
        return System.currentTimeMillis() - last >= MIN_INTERVAL
    }

    fun markChecked(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
    }

    fun isSkipped(ctx: Context, version: String): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_SKIP, "") == version

    fun skip(ctx: Context, version: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_SKIP, version).apply()
    }

    fun clearSkip(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_SKIP).apply()
    }
}
