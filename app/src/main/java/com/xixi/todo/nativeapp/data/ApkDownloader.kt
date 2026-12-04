package com.xixi.todo.nativeapp.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * APK 应用内更新（照徒步小记 ApkDownloader）：
 *   下载（镜像串行、断点续传）→ 校验（包名 + 签名 SHA-256）→ 拉起系统安装器。
 *
 * ★状态用 StateFlow 而不是 Composable 里的 remember：
 *   用户点下载后可能关弹窗、切页面、锁屏，下载必须在应用级继续，回来还在跑。
 */
object ApkDownloader {

    sealed class State {
        object Idle : State()
        /** total <= 0 = 服务端没给长度，UI 只显示已下载大小 */
        data class Downloading(val done: Long, val total: Long) : State()
        data class Installing(val version: String) : State()
        /** 下完校验通过但还没装（用户拒了安装界面 / 需先授权未知来源） */
        data class Ready(val path: String, val version: String) : State()
        /** reason 是给用户看的中文原因 */
        data class Failed(val reason: String) : State()
    }

    private const val DIR = "downloads"
    private const val FILE_NAME = "xixi-todo-android.apk"
    private const val PART = "xixi-todo-android.apk.part"
    private const val META = "pending.meta"   // url|etag|lastModified|length

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var readyVersion = ""

    /** 镜像优先、官方直链永远最后兜底。串行，不测速（照徒步小记）。 */
    private val MIRRORS = listOf("https://gh-proxy.com/", "https://gh.xmly.dev/")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun dir(ctx: Context): File =
        File(ctx.cacheDir, DIR).apply { if (!exists()) mkdirs() }

    // ══════════════════════════════════════════════════════════
    //  对外接口
    // ══════════════════════════════════════════════════════════

    /** 开始下载，校验通过后自动拉起安装器 */
    fun start(ctx: Context, url: String, version: String) {
        val cached = cachedApk(ctx)
        if (cached != null && readyVersion == version && _state.value is State.Ready) {
            install(ctx.applicationContext, cached, version)
            return
        }
        if (job?.isActive == true) return

        _state.value = State.Downloading(0, -1)
        job = scope.launch {
            try {
                val file = download(ctx.applicationContext, url)
                if (file == null) {
                    _state.value = State.Failed("下载失败，请检查网络后重试")
                    return@launch
                }
                val problem = verify(ctx.applicationContext, file)
                if (problem != null) {
                    Log.w("todo", "更新包校验未通过：$problem")
                    runCatching { file.delete() }
                    _state.value = State.Failed(problem)
                    return@launch
                }
                readyVersion = version
                _state.value = State.Ready(file.absolutePath, version)
                withContext(Dispatchers.Main) { install(ctx.applicationContext, file, version) }
            } catch (e: Throwable) {
                Log.e("todo", "下载更新失败", e)
                _state.value = State.Failed("下载失败：${e.message ?: "未知原因"}")
            }
        }
    }

    fun installCached(ctx: Context, version: String) {
        val f = cachedApk(ctx)
        if (f == null) {
            _state.value = State.Failed("安装包已失效，请重新下载")
            return
        }
        install(ctx, f, version)
    }

    fun reset() {
        job?.cancel()
        job = null
        readyVersion = ""
        _state.value = State.Idle
    }

    fun clearCache(ctx: Context) {
        runCatching { cachedApk(ctx)?.delete() }
        readyVersion = ""
    }

    fun cachedApk(ctx: Context): File? {
        val f = File(dir(ctx), FILE_NAME)
        return if (f.exists() && f.length() > 1024 * 1024) f else null
    }

    // ══════════════════════════════════════════════════════════
    //  下载
    // ══════════════════════════════════════════════════════════

    /** 镜像串行 → 官方直链兜底。任一成功即返回。 */
    private fun download(ctx: Context, url: String): File? {
        if (url.isBlank()) return null
        val path = url.removePrefix("https://").removePrefix("http://")
        val candidates = ArrayList<String>(MIRRORS.size + 1)
        MIRRORS.forEach { candidates.add(it + path) }
        candidates.add(url)

        for ((i, c) in candidates.withIndex()) {
            val tag = if (i < MIRRORS.size) "镜像${i + 1}" else "官方直链"
            Log.i("todo", "尝试下载（$tag）")
            val f = tryDownload(ctx, c)
            if (f != null) return f
            Log.w("todo", "$tag 失败，换下一个源")
        }
        return null
    }

    /** 单源下载：断点续传 + ETag/Content-Range 一致性校验 */
    private fun tryDownload(ctx: Context, url: String): File? {
        val d = dir(ctx)
        val part = File(d, PART)
        val target = File(d, FILE_NAME)
        val metaFile = File(d, META)
        runCatching { target.delete() }

        val old = if (metaFile.exists()) metaFile.readText().split("|") else emptyList()
        val sameSource = old.size >= 4 && old[0] == url
        var have = if (sameSource && part.exists()) part.length() else 0L

        var resp: okhttp3.Response? = null
        try {
            val rb = Request.Builder().url(url)
                .header("User-Agent", "XiXiTodo/${com.xixi.todo.nativeapp.BuildConfig.VERSION_NAME}")
            if (have > 0) rb.header("Range", "bytes=$have-")
            resp = client.newCall(rb.build()).execute()

            val resumed = have > 0 && resp.code == 206
            if (!resp.isSuccessful) return null
            val body = resp.body ?: return null

            // 解析 Content-Range: bytes N-M/L，防镜像忽略 Range 却回 206 拼坏包
            val etag = resp.header("ETag") ?: ""
            val lastMod = resp.header("Last-Modified") ?: ""
            var rangeStart = -1L
            var rangeTotal = -1L
            resp.header("Content-Range")?.let { range ->
                if (range.startsWith("bytes ")) {
                    val spec = range.removePrefix("bytes ").trim()
                    val slash = spec.indexOf('/')
                    if (slash > 0) {
                        rangeStart = spec.substring(0, slash).substringBefore('-').toLongOrNull() ?: -1L
                        rangeTotal = spec.substring(slash + 1).toLongOrNull() ?: -1L
                    }
                }
            }
            val noValidator = etag.isBlank() && lastMod.isBlank()
            val validatorChanged = sameSource && have > 0 &&
                (noValidator || etag != old[1] || lastMod != old[2])
            val rangeMismatch = resumed && rangeStart >= 0 && rangeStart != have
            if (validatorChanged || rangeMismatch) {
                have = 0
                runCatching { part.delete() }
            }

            val remain = body.contentLength()
            val total = when {
                rangeTotal > 0 -> rangeTotal
                resumed && remain > 0 -> have + remain
                else -> remain
            }
            var done = if (resumed && have > 0) have else 0L
            if (done == 0L) runCatching { part.delete() }

            var lastNotify = 0L
            FileOutputStream(part, /* append = */ done > 0).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        // 300ms 限频，避免每帧 StateFlow 刷 UI
                        if (now - lastNotify > 300) {
                            lastNotify = now
                            _state.value = State.Downloading(done, total)
                        }
                    }
                    out.flush()
                }
            }
            _state.value = State.Downloading(done, total)
            // 元信息写完才认这份分片
            metaFile.writeText("$url|$etag|$lastMod|${part.length()}")
            if (part.length() < 1024 * 1024) {
                runCatching { part.delete() }
                return null
            }
            if (!part.renameTo(target)) {
                runCatching { part.delete() }
                return null
            }
            return target
        } catch (e: Throwable) {
            // ★不删 .part —— 留着下次续传
            Log.w("todo", "下载中断（保留 ${part.length()} 字节待续传）：${e.message}")
            return null
        } finally {
            runCatching { resp?.close() }
        }
    }

    // ══════════════════════════════════════════════════════════
    //  校验 + 安装
    // ══════════════════════════════════════════════════════════

    /** 返回 null = 通过；否则返回给用户看的中文原因 */
    private fun verify(ctx: Context, apk: File): String? {
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        }
        val info = ctx.packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: return "安装包已损坏，请重新下载"
        if (info.packageName != ctx.packageName) return "安装包不是本应用，已丢弃"

        val sig = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners?.firstOrNull()
        } else {
            @Suppress("DEPRECATION") info.signatures?.firstOrNull()
        } ?: return "安装包没有签名，已丢弃"

        val sha = try {
            MessageDigest.getInstance("SHA-256")
                .digest(sig.toByteArray())
                .joinToString("") { b -> "%02x".format(b) }
        } catch (e: Throwable) {
            return "安装包签名无法校验"
        }
        return if (sha.equals(IntegrityPin.CERT_SHA256, ignoreCase = true)) null
        else "安装包签名与本应用不一致，已丢弃"
    }

    /** 拉起系统安装器（Android 不允许静默安装） */
    private fun install(ctx: Context, apk: File, version: String) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                _state.value = State.Ready(apk.absolutePath, version)
                try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + ctx.packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } catch (t: Throwable) {
                    Log.w("todo", "打不开未知来源设置页", t)
                }
                return
            }
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", apk)
            ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
            _state.value = State.Installing(version)
        } catch (e: Throwable) {
            Log.e("todo", "拉起安装器失败", e)
            _state.value = State.Failed("无法打开安装界面，请检查系统权限")
        }
    }
}
