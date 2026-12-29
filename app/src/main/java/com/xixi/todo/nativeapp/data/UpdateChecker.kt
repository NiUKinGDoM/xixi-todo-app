package com.xixi.todo.nativeapp.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * 检查更新（照徒步小记 Updater 的节点策略）：
 *   ① jsDelivr 三节点串行读 version.json，谁给出比本机新的版本就立刻信；
 *      明显比本机旧的（缓存脏）跳过，绝不据此判"已是最新"。
 *   ② 全失败/全脏 → GitHub API 发布列表兜底。
 *
 * version.json 字段：tag / version / apk / url / notes / published
 */
object UpdateChecker {

    data class Release(
        val tag: String,
        val apkUrl: String,
        val name: String,
        val body: String,
        val isBeta: Boolean = false
    )

    sealed interface Result {
        data class Update(val release: Release) : Result
        data object UpToDate : Result
        data object Offline : Result
        data object Failed : Result
    }

    private const val RELEASES_API =
        "https://api.github.com/repos/NiUKinGDoM/xixi-todo-app/releases?per_page=30"

    /** 三个 jsDelivr 节点，小时级时间戳绕缓存 */
    private val VERSION_HOSTS = listOf(
        "cdn.jsdelivr.net", "fastly.jsdelivr.net", "gcore.jsdelivr.net"
    )

    /** 资产名带这些词才算本应用的安装包 */
    private val NATIVE_MARKERS = listOf("xixi-todo-android", "todo-android", "android")

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    fun currentVersion(): String = com.xixi.todo.nativeapp.BuildConfig.VERSION_NAME

    fun check(ctx: Context): Result {
        if (!Net.isOnline(ctx)) return Result.Offline
        jsonCheck()?.let { return it }
        return query(RELEASES_API)
    }

    /** 兼容旧调用点 */
    fun fetchLatest(ctx: Context): Release? = (check(ctx) as? Result.Update)?.release

    /** 三节点串行；返回 null = 源本身不可用，交给 API 兜底 */
    private fun jsonCheck(): Result? {
        val local = currentVersion()
        var sawCurrent = false
        val stamp = System.currentTimeMillis() / 3_600_000L
        // ★★raw 直连排第一：2026-12-04 事故——jsDelivr 三节点 returned
        //   1.0.2.7 / 1.0.3.2 / 1.0.3.1 三个不同版本，purge 后 cdn/gcore 仍停在 1.0.3.1。
        //   手机若恰好 fastly 不通 + GitHub API 国内不通 ⇒ 用户永远收不到更新。
        //   raw 直连是唯一"永远准"的源，volatile 时间戳绕缓存。
        // ★2026-12-29：国内 raw 常被墙、jsDelivr 分支缓存滞后 12h，导致发版后检测不到更新。
        //   补上与桌面端一致的反代源（ghfast / gh-proxy），再兜底 raw 与 jsDelivr。
        val rawPath = "NiUKinGDoM/xixi-todo-app/main/version-android.json"
        val urls = listOf(
            "https://ghfast.top/https://raw.githubusercontent.com/$rawPath?t=$stamp",
            "https://gh-proxy.com/https://raw.githubusercontent.com/$rawPath?t=$stamp",
            "https://raw.githubusercontent.com/$rawPath?t=$stamp"
        ) + VERSION_HOSTS.map {
            "https://$it/gh/NiUKinGDoM/xixi-todo-app@main/version-android.json?t=$stamp"
        }

        for (url in urls) {
            val host = try { java.net.URI(url).host } catch (e: Throwable) { "unknown" }
            try {
                val req = Request.Builder().url(url).header("Accept", "application/json").build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use
                    val txt = res.body?.string() ?: return@use
                    val o = JSONObject(txt)
                    val tag = o.optString("tag", "")
                    // ★新字段 url；兼容旧字段 apk
                    val apkUrl = o.optString("url", "").ifBlank { o.optString("apk", "") }
                    if (tag.isBlank() || apkUrl.isBlank()) return@use

                    if (isNewer(tag, local)) {
                        return Result.Update(
                            Release(tag, apkUrl, o.optString("version", tag), o.optString("notes", ""))
                        )
                    }
                    if (isNewer(local, tag)) {
                        Log.i("todo", "$host 版本清单是旧的($tag)，跳过")
                        return@use
                    }
                    sawCurrent = true
                }
            } catch (e: Throwable) {
                Log.i("todo", "$host 版本清单不可用：${e.message}")
            }
        }
        if (sawCurrent) return Result.UpToDate
        Log.i("todo", "所有 CDN 节点版本清单都落后，改用 GitHub API")
        return null
    }

    /** GitHub API 发布列表兜底：找带 APK 资产且比本机新的那条 */
    private fun query(apiUrl: String): Result {
        val releases: JSONArray = try {
            val req = Request.Builder().url(apiUrl)
                .header("Accept", "application/vnd.github+json").build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return Result.Failed
                JSONArray(res.body?.string() ?: return Result.Failed)
            }
        } catch (e: Throwable) {
            Log.i("todo", "检查更新失败（已忽略）：${e.message}")
            return Result.Failed
        }

        for (i in 0 until releases.length()) {
            val o = releases.optJSONObject(i) ?: continue
            if (o.optBoolean("draft", false)) continue
            if (o.optBoolean("prerelease", false)) continue   // 测试版永不推
            val tag = o.optString("tag_name", "")
            val apkUrl = nativeApkUrl(o) ?: continue
            if (tag.isBlank() || !isNewer(tag, currentVersion())) continue
            return Result.Update(
                Release(tag, apkUrl, o.optString("name", tag), o.optString("body", ""))
            )
        }
        return Result.UpToDate
    }

    private fun nativeApkUrl(o: JSONObject): String? {
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val name = a.optString("name", "")
            val url = a.optString("browser_download_url", "")
            if (!name.endsWith(".apk", ignoreCase = true) || url.isBlank()) continue
            if (NATIVE_MARKERS.any { name.lowercase().contains(it) }) return url
        }
        return null
    }

    /** 逐数字段比较，忽略前后缀文字：1.0.0.9 vs 1.0.0.10 不会判错 */
    fun isNewer(remoteTag: String, localVersion: String = currentVersion()): Boolean {
        val a = nums(remoteTag)
        val b = nums(localVersion)
        if (a.isEmpty()) return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun nums(s: String): List<Int> =
        Regex("\\d+").findAll(s).mapNotNull { it.value.toIntOrNull() }.toList()

    /** 版本比较（兼容旧调用点）：a > b 返回正数 */
    fun compare(a: String, b: String): Int {
        val pa = nums(a)
        val pb = nums(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x - y
        }
        return 0
    }

    /** 浏览器兜底：打开新仓库 Releases 页 */
    fun openDownload(ctx: Context) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://github.com/NiUKinGDoM/xixi-todo-app/releases/latest")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        } catch (e: Throwable) {
            Log.w("todo", "打不开下载页", e)
        }
    }
}
