package com.xixi.todo.nativeapp.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

/**
 * APK 应用内下载：自动测速选最快镜像 + Range 断点续传 + 进度回调。
 *
 * 断点策略：下载到 `filesDir/update/pending.apk.part`，下次下载先发 `Range: bytes=N-`，
 * 服务端返回 206 就续写、返回 200 就从头覆盖。校验 ETag/Last-Modified 变了就废弃旧分片，
 * 避免把新旧两个版本的 APK 拼在一起（那会装出坏包）。
 */
object ApkDownloader {
    data class Progress(val downloaded: Long, val total: Long, val percent: Int)
    data class Result(val ok: Boolean, val file: File?, val msg: String)

    private const val DIR = "update"
    private const val PART = "pending.apk.part"
    private const val META = "pending.meta"   // 存 url|etag|lastModified|length

    private fun client(timeout: Int = 20) = OkHttpClient.Builder()
        .connectTimeout(timeout.toLong(), TimeUnit.SECONDS)
        .readTimeout(timeout.toLong(), TimeUnit.SECONDS)
        .build()

    private fun dir(ctx: Context): File =
        File(ctx.filesDir, DIR).apply { if (!exists()) mkdirs() }

    /**
     * 并行测三个镜像的响应速度，选最快的一个。
     * 用 HEAD（不下载 body），8 秒超时；全失败就按顺序返回第一个。
     */
    suspend fun pickFastest(urls: List<String>): String = withContext(Dispatchers.IO) {
        if (urls.size <= 1) return@withContext urls.firstOrNull() ?: ""
        val jobs = urls.map { url ->
            async(Dispatchers.IO) {
                // ★用 Range GET 实测前 256KB 的吞吐，而不是 HEAD：
                //   HEAD 只测握手，这些代理握手都快、GET 却只有 40KB/s，
                //   用 HEAD 选出来的"最快"节点实际下载照样慢。
                val t0 = System.currentTimeMillis()
                try {
                    val req = Request.Builder().url(url)
                        .header("Range", "bytes=0-262143")
                        .build()
                    client(12).newCall(req).execute().use { r ->
                        if (r.isSuccessful || r.code == 206) {
                            val bytes = r.body?.byteStream()?.use { input ->
                                val buf = ByteArray(16 * 1024)
                                var total = 0L
                                while (total < 256 * 1024) {
                                    val n = input.read(buf)
                                    if (n <= 0) break
                                    total += n
                                }
                                total
                            } ?: 0L
                            // 字节数/耗时 = 吞吐；读不到数据视为不可用
                            if (bytes < 1024) Long.MAX_VALUE to url
                            else (System.currentTimeMillis() - t0) * 1024 / (bytes / 1024 + 1) to url
                        } else Long.MAX_VALUE to url
                    }
                } catch (t: Throwable) {
                    android.util.Log.w("ApkDownloader", "测速失败 $url", t)
                    Long.MAX_VALUE to url
                }
            }
        }
        jobs.awaitAll().minByOrNull { it.first }?.second ?: urls.first()
    }

    /** 清掉旧的断点缓存（版本变了 / 手动重试时用）。 */
    fun clearPartial(ctx: Context) {
        File(dir(ctx), PART).delete()
        File(dir(ctx), META).delete()
    }

    /**
     * 下载 APK。onProgress 在 IO 线程回调，调用方切主线程更新 UI。
     */
    suspend fun download(
        ctx: Context,
        url: String,
        onProgress: (Progress) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        val part = File(dir(ctx), PART)
        val metaFile = File(dir(ctx), META)

        // 读上次的断点元信息：url|etag|lastModified|length
        val old = if (metaFile.exists()) metaFile.readText().split("|") else emptyList()
        val sameSource = old.size >= 4 && old[0] == url
        var resumeFrom = if (sameSource && part.exists()) part.length() else 0L

        val rb = Request.Builder().url(url)
        if (resumeFrom > 0) rb.header("Range", "bytes=$resumeFrom-")
        val req = rb.build()

        try {
            client(30).newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    return@withContext Result(false, null, "HTTP ${resp.code}")
                }
                val body = resp.body ?: return@withContext Result(false, null, "空响应")
                val etag = resp.header("ETag") ?: ""
                val lastMod = resp.header("Last-Modified") ?: ""

                // ★解析 Content-Range: bytes N-M/L —— 拿真实起点和总长。
                //   镜像可能忽略 Range 却仍回 206（从 0 开始），不校验就 append → 拼出坏 APK。
                val range = resp.header("Content-Range")
                var rangeStart = -1L
                var rangeTotal = -1L
                if (range != null && range.startsWith("bytes ")) {
                    val spec = range.removePrefix("bytes ").trim()
                    val slash = spec.indexOf('/')
                    if (slash > 0) {
                        rangeStart = spec.substring(0, slash).substringBefore('-').toLongOrNull() ?: -1L
                        rangeTotal = spec.substring(slash + 1).toLongOrNull() ?: -1L
                    }
                }

                // 服务端换了文件 / 校验头为空 / 206 起点对不上 → 废弃旧分片从头下。
                // ★原来的坑：etag/lastMod 都为空时校验失效，新旧 APK 会被拼在一起。
                val noValidator = etag.isBlank() && lastMod.isBlank()
                val validatorChanged = sameSource && resumeFrom > 0 &&
                    (noValidator || etag != old[1] || lastMod != old[2])
                val rangeMismatch = resp.code == 206 && resumeFrom > 0 &&
                    rangeStart >= 0 && rangeStart != resumeFrom
                if (validatorChanged || rangeMismatch) {
                    resumeFrom = 0
                    part.delete()
                }

                val total = when {
                    rangeTotal > 0 -> rangeTotal
                    resp.code == 206 -> resumeFrom + (body.contentLength().takeIf { it > 0 } ?: 0L)
                    else -> body.contentLength().takeIf { it > 0 } ?: -1L
                }
                // ★不因 chunked（contentLength=-1）直接判失败：流式下完再用实际长度兜底
                if (total <= 0 && resp.code == 200) {
                    android.util.Log.w("ApkDownloader", "无 Content-Length，按流式下载")
                }

                val appending = resp.code == 206 && resumeFrom > 0
                RandomAccessFile(part, if (appending) "rw" else "rw").use { raf ->
                    if (!appending) raf.setLength(0) else raf.seek(resumeFrom)
                    body.byteStream().use { input ->
                        val buf = ByteArray(64 * 1024)
                        var n: Int
                        var done = resumeFrom
                        var lastReport = 0L
                        while (input.read(buf).also { n = it } != -1) {
                            raf.write(buf, 0, n)
                            done += n
                            val now = System.currentTimeMillis()
                            if (now - lastReport > 120) {
                                lastReport = now
                                val pct = if (total > 0) (done * 100 / total).toInt() else 0
                                onProgress(Progress(done, if (total > 0) total else done, pct))
                            }
                        }
                        onProgress(Progress(done, if (total > 0) total else done,
                            if (total > 0) 100 else 0))
                    }
                }
                // 写完才记元信息，避免中途失败留下"以为能续"的脏分片
                metaFile.writeText("$url|$etag|$lastMod|${part.length()}")
                if (part.length() < 1024 * 1024) {
                    return@withContext Result(false, null, "下载文件过小，可能不是 APK")
                }
                val apk = File(dir(ctx), "xixi-todo-android.apk")
                if (apk.exists()) apk.delete()
                if (!part.renameTo(apk)) return@withContext Result(false, null, "保存 APK 失败")
                Result(true, apk, "下载完成")
            }
        } catch (t: Throwable) {
            android.util.Log.w("ApkDownloader", "下载失败", t)
            Result(false, null, "下载失败：${t.message ?: "未知错误"}")
        }
    }
}
