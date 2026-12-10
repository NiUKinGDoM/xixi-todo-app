package com.xixi.todo.nativeapp.data

import android.content.Context
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * WebDAV 同步 —— 配置入口放在设置页，用户自己填。
 *
 * 参考徒步小记 WebDavClient：
 *   · OkHttp + BasicAuth
 *   · 密码走 SecretBox（Android Keystore AES-GCM）加密存储
 *   · 目标目录先 MKCOL（405 = 已存在也算成功）
 *   · 云端文件名固定 todos.json，和桌面版同名，两边直接互通
 *
 * 判新旧：云端额外传一个 todos.meta.json，里面 {"updatedAt": 毫秒时间戳}。
 * 谁的时间戳新就以谁为准 —— 避免「手机改了、电脑也改了，一同步就互相覆盖」。
 * 老版本云端没有 meta 时按「云端有内容就用云端」，兼容旧数据。
 */
object TodoSync {
    private const val PREFS = "todo_sync"
    private const val DIR = "xixi-todo"
    private const val FILE = "todos.json"
    private const val META = "todos.meta.json"

    data class Config(
        val url: String = "",
        val user: String = "",
        val pass: String = ""
    ) {
        val configured: Boolean get() = url.isNotBlank() && user.isNotBlank()
        val needsPassword: Boolean get() = configured && pass.isBlank()
        val ready: Boolean get() = configured && pass.isNotBlank()
    }

    /** 同步结果：数据 + 云端时间戳，供调用方写本地 meta。 */
    data class Pull(val content: String, val updatedAt: Long)

    fun load(ctx: Context): Config {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return Config(
            url = sp.getString("url", "") ?: "",
            user = sp.getString("user", "") ?: "",
            pass = SecretBox.decrypt(sp.getString("pass", "") ?: "")
        )
    }

    fun save(ctx: Context, c: Config) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("url", stripDir(c.url))
            .putString("user", c.user.trim())
            .putString("pass", SecretBox.encrypt(c.pass))
            .apply()
    }

    /** 容错：用户填地址时可能已经带了 /xixi-todo，先剥掉，只拼一次。 */
    internal fun stripDir(raw: String): String {
        var b = raw.trim().trimEnd('/')
        while (b.endsWith("/$DIR")) b = b.removeSuffix("/$DIR").trimEnd('/')
        return b
    }

    private fun cloudUrl(c: Config, name: String): String =
        "${stripDir(c.url)}/$DIR/$name"

    private fun client(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun auth(c: Config) = Credentials.basic(c.user, c.pass)

    private fun ensureDir(c: Config): Boolean = try {
        val req = Request.Builder()
            .url("${stripDir(c.url)}/$DIR")
            .header("Authorization", auth(c))
            .method("MKCOL", "".toRequestBody(null))
            .build()
        client().newCall(req).execute().use { r ->
            // 与桌面版 _ensure_dir 对齐：405=已存在、301/302=重定向都算成功
            r.isSuccessful || r.code == 405 || r.code == 301 || r.code == 302
        }
    } catch (t: Throwable) {
        android.util.Log.e("TodoSync", "MKCOL 失败", t)
        false
    }

    /** 连通性检测（只 PROPFIND 根目录，不建目录）。 */
    fun test(ctx: Context): Pair<Boolean, String> {
        val c = load(ctx)
        if (!c.configured) return false to "请先填写地址和账号"
        if (!c.ready) return false to "还缺应用密码"
        // ★根路径带斜杠：坚果云对 /dav 会 301 到 /dav/，直接请求 /dav/ 不再重定向。
        //   301/302/405 都是 WebDAV 服务的正常响应（凭据已过校验），不能报成同步失败。
        val rootUrl = stripDir(c.url).trimEnd('/') + "/"
        return try {
            val req = Request.Builder()
                .url(rootUrl)
                .header("Authorization", auth(c))
                .method("PROPFIND", "".toRequestBody(null))
                .header("Depth", "0")
                .build()
            client().newCall(req).execute().use { r ->
                if (r.code in 200..299 || r.code in listOf(301, 302, 405)) true to "连接正常"
                else false to "HTTP ${r.code}"
            }
        } catch (e: Exception) {
            false to (e.message ?: "网络错误")
        }
    }

    /** 上传数据 + 时间戳。meta 写失败也要让主数据算上传成功（老客户端还能读）。 */
    fun upload(ctx: Context, content: String, updatedAt: Long): Pair<Boolean, String> {
        val c = load(ctx)
        if (!c.ready) return false to "同步配置不完整"
        if (!ensureDir(c)) return false to "建不了目录 $DIR"
        return try {
            val req = Request.Builder()
                .url(cloudUrl(c, FILE))
                .header("Authorization", auth(c))
                .put(content.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client().newCall(req).execute().use { r ->
                if (!r.isSuccessful && r.code != 201 && r.code != 204)
                    return false to "HTTP ${r.code}"
            }
            // ★meta 必须跟主数据一起成功！原来失败只记日志返回成功，
            //   云端变成「新内容 + 旧时间戳」，另一台设备会把旧数据反推上云覆盖新数据 → 丢数据。
            val meta = JSONObject().put("updatedAt", updatedAt).put("device", "android").toString()
            val mr = Request.Builder()
                .url(cloudUrl(c, META))
                .header("Authorization", auth(c))
                .put(meta.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client().newCall(mr).execute().use { mr ->
                if (!mr.isSuccessful && mr.code != 201 && mr.code != 204)
                    return false to "数据已传但时间戳写入失败 HTTP ${mr.code}，请重试（否则另一端可能覆盖新数据）"
            }
            true to "已上传"
        } catch (e: Exception) {
            false to (e.message ?: "网络错误")
        }
    }

    /**
     * ★2026-12-10 退出前强制推送（对齐桌面版 flush_sync）。
     *
     * 手机端原来只有 persist() 里的 2 秒防抖 pushJob：改完待办立刻按返回退出时，
     * delay(2000) 还没到就被系统连进程一起杀掉 → 本地已存、云端还是旧的。
     * 下次启动虽然能靠时间戳反推回来，但若这期间桌面版改过数据推上云，
     * 手机本地那次改动就被当成旧数据覆盖，真丢。
     *
     * 这里直接从磁盘读最新数据推一次（幂等，重复推无害），不依赖 Compose 协程。
     * 同步执行，调用方在 onStop 的后台线程里跑并限时等待。
     */
    fun flushOnExit(ctx: Context): Pair<Boolean, String> {
        val c = load(ctx)
        if (!c.ready) return false to "未配置同步"
        // 只在本地有改动还没推时才补推：updatedAt（最后一次本地改动）> pushedAt（最后一次成功推送）。
        // 老 meta 没 pushedAt 时 readPushedAt=0，会推一次补上标记，之后切后台就不白传了。
        val localAt = TodoStore.readMeta(ctx)
        val pushedAt = TodoStore.readPushedAt(ctx)
        if (localAt <= pushedAt) return false to "无未推送改动"
        return try {
            val content = TodoStore.serialize(TodoStore.load(ctx))
            val now = System.currentTimeMillis()
            val r = upload(ctx, content, now)
            if (r.first) {
                // ★推送成功只记 pushedAt，不改 updatedAt —— 后者代表"本地最后改动时间"，
                //   改了会抹掉"是否还有未推改动"的判断依据。
                TodoStore.markPushed(ctx, now)
                true to "退出前已同步"
            } else r
        } catch (e: Exception) {
            false to (e.message ?: "退出同步失败")
        }
    }

    /** 下载数据 + 时间戳。云端没 meta 时 updatedAt=0（按旧规则处理）。 */
    fun download(ctx: Context): Pair<Pull?, String> {
        val c = load(ctx)
        if (!c.ready) return null to "同步配置不完整"
        return try {
            val req = Request.Builder()
                .url(cloudUrl(c, FILE))
                .header("Authorization", auth(c))
                .get()
                .build()
            client().newCall(req).execute().use { r ->
                when {
                    r.isSuccessful -> {
                        val body = r.body?.string() ?: ""
                        var ts = 0L
                        try {
                            val mr = Request.Builder()
                                .url(cloudUrl(c, META))
                                .header("Authorization", auth(c))
                                .get().build()
                            client().newCall(mr).execute().use { mr ->
                                if (mr.isSuccessful) {
                                    ts = JSONObject(mr.body?.string() ?: "{}").optLong("updatedAt", 0L)
                                }
                            }
                        } catch (t: Throwable) {
                            android.util.Log.w("TodoSync", "meta 下载失败", t)
                        }
                        Pull(body, ts) to "已下载"
                    }
                    r.code == 404 -> null to "云端还没有待办文件"
                    else -> null to "HTTP ${r.code}"
                }
            }
        } catch (e: Exception) {
            null to (e.message ?: "网络错误")
        }
    }
}
