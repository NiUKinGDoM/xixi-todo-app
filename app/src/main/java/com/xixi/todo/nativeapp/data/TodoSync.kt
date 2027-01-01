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
 *   · 云端文件名固定 todos.json / categories.json，和桌面版同名，两边直接互通
 *
 * 判新旧：云端额外传 todos.meta.json / categories.meta.json，
 * 里面 {"updatedAt": 毫秒时间戳}。谁的时间戳新就以谁为准 ——
 * 避免「手机改了、电脑也改了，一同步就互相覆盖」。
 * 分类定义独立于待办，各自一套时间戳：改分类不会覆盖另一端刚改的待办，反之亦然。
 */
object TodoSync {
    private const val PREFS = "todo_sync"
    private const val DIR = "xixi-todo"
    private const val FILE = "todos.json"
    private const val META = "todos.meta.json"
    private const val CAT_FILE = "categories.json"
    private const val CAT_META = "categories.meta.json"
    private const val MISSING_MSG = "云端还没有文件"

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

    private class NotFound : Exception(MISSING_MSG)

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

    /** 上传单个文件（先确保目录存在）。 */
    private fun putFile(c: Config, name: String, content: String): Pair<Boolean, String> {
        if (!ensureDir(c)) return false to "建不了目录 $DIR"
        return try {
            val req = Request.Builder()
                .url(cloudUrl(c, name))
                .header("Authorization", auth(c))
                .put(content.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client().newCall(req).execute().use { r ->
                if (r.isSuccessful || r.code == 201 || r.code == 204) true to "已上传"
                else false to "HTTP ${r.code}"
            }
        } catch (e: Exception) {
            false to (e.message ?: "网络错误")
        }
    }

    /** 下载单个文件；404 抛 NotFound，让调用方区分「云端还没有」与「网络错误」。 */
    private fun getFile(c: Config, name: String): String {
        val req = Request.Builder()
            .url(cloudUrl(c, name))
            .header("Authorization", auth(c))
            .get()
            .build()
        client().newCall(req).execute().use { r ->
            if (r.isSuccessful) return r.body?.string() ?: ""
            if (r.code == 404) throw NotFound()
            throw IllegalStateException("HTTP ${r.code}")
        }
    }

    /** 上传数据 + 时间戳。meta 必须跟主数据一起成功，否则另一端会反推旧数据覆盖。 */
    fun upload(ctx: Context, content: String, updatedAt: Long): Pair<Boolean, String> {
        val c = load(ctx)
        if (!c.ready) return false to "同步配置不完整"
        val r = putFile(c, FILE, content)
        if (!r.first) return r
        val meta = JSONObject().put("updatedAt", updatedAt).put("device", "android").toString()
        val mr = putFile(c, META, meta)
        return if (mr.first) true to "已上传"
               else false to "数据已传但时间戳写入失败：${mr.second}，请重试（否则另一端可能覆盖新数据）"
    }

    /**
     * 轻量轮询：只拉两个 meta 文件的时间戳，无变化就不下载整份待办/分类。
     * 与电脑版 webdav_sync.poll_meta 同一节奏（20 秒一次）。
     */
    fun pollMeta(ctx: Context): Pair<Long, Long> {
        val c = load(ctx)
        if (!c.ready) return 0L to 0L
        fun stamp(name: String): Long = try {
            JSONObject(getFile(c, name)).optLong("updatedAt", 0L)
        } catch (e: NotFound) {
            0L
        } catch (e: Exception) {
            -1L
        }
        return stamp(META) to stamp(CAT_META)
    }

    /** 本地数据内容哈希，用于识别「上次同步后本地是否又被改过」。 */
    fun contentHash(ctx: Context): String = try {
        val bytes = TodoStore.serialize(TodoStore.load(ctx)).toByteArray(Charsets.UTF_8)
        val md = java.security.MessageDigest.getInstance("SHA-256")
        md.digest(bytes).joinToString("") { "%02x".format(it) }
    } catch (t: Throwable) {
        ""
    }

    /** 上次成功同步时的本地基准（时间戳 + 内容哈希），仅存本地，不上传。 */
    fun readSyncBase(ctx: Context): Pair<Long, String> {
        val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return sp.getLong("base_ts", 0L) to (sp.getString("base_hash", "") ?: "")
    }

    fun writeSyncBase(ctx: Context, ts: Long, hash: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("base_ts", ts).putString("base_hash", hash).apply()
    }

    /** 同步成功后统一落盘 meta / pushedAt / 基准，避免各处漏写导致误判冲突。 */
    fun markSynced(ctx: Context, ts: Long) {
        TodoStore.writeMeta(ctx, ts)
        TodoStore.markPushed(ctx, ts)
        writeSyncBase(ctx, ts, contentHash(ctx))
    }

    /** 云端更新且本地自上次同步后也改过 → 双端同时修改，暂停自动覆盖。 */
    fun hasConflict(ctx: Context, remoteTs: Long): Boolean {
        if (remoteTs <= 0L) return false
        val localTs = TodoStore.readMeta(ctx)
        if (localTs <= 0L || remoteTs <= localTs) return false
        val (_, baseHash) = readSyncBase(ctx)
        return baseHash.isNotBlank() && contentHash(ctx) != baseHash
    }

    /** 下载数据 + 时间戳。云端没 meta 时 updatedAt=0（按旧规则处理）。 */
    fun download(ctx: Context): Pair<Pull?, String> {
        val c = load(ctx)
        if (!c.ready) return null to "同步配置不完整"
        return try {
            val body = getFile(c, FILE)
            var ts = 0L
            try {
                ts = JSONObject(getFile(c, META)).optLong("updatedAt", 0L)
            } catch (t: Throwable) {
                android.util.Log.w("TodoSync", "meta 下载失败", t)
            }
            Pull(body, ts) to "已下载"
        } catch (e: NotFound) {
            null to "云端还没有待办文件"
        } catch (e: Exception) {
            null to (e.message ?: "网络错误")
        }
    }

    /**
     * ★2026-12-10 退出前强制推送（对齐桌面版 flush_sync）。
     * 直接从磁盘读最新数据推一次（幂等，重复推无害），不依赖 Compose 协程。
     * 分类定义也一并补推（各自独立时间戳）。
     */
    fun flushOnExit(ctx: Context): Pair<Boolean, String> {
        val c = load(ctx)
        if (!c.ready) return false to "未配置同步"
        val localAt = TodoStore.readMeta(ctx)
        val pushedAt = TodoStore.readPushedAt(ctx)
        var ok = true
        var msg = "无未推送改动"
        if (localAt > pushedAt) {
            val content = TodoStore.serialize(TodoStore.load(ctx))
            val now = System.currentTimeMillis()
            val r = upload(ctx, content, now)
            if (r.first) TodoStore.markPushed(ctx, now)
            ok = r.first
            msg = if (r.first) "退出前已同步" else r.second
        }
        val cat = flushCategoriesOnExit(ctx)
        if (!cat.first) {
            ok = false
            msg = if (msg == "无未推送改动") cat.second else "$msg；${cat.second}"
        } else if (cat.second == "退出前已同步分类") {
            msg = if (msg == "无未推送改动") cat.second else "$msg；${cat.second}"
        }
        return ok to msg
    }

    // ---------- 分类定义（与桌面版 categories.json 同契约） ----------

    fun uploadCategories(ctx: Context, content: String, updatedAt: Long): Pair<Boolean, String> {
        val c = load(ctx)
        if (!c.ready) return false to "同步配置不完整"
        val r = putFile(c, CAT_FILE, content)
        if (!r.first) return r
        val meta = JSONObject().put("updatedAt", updatedAt).put("device", "android").toString()
        val mr = putFile(c, CAT_META, meta)
        return if (mr.first) true to "已上传"
               else false to "分类数据已传但时间戳写入失败：${mr.second}，请重试"
    }

    fun downloadCategories(ctx: Context): Pair<Pull?, String> {
        val c = load(ctx)
        if (!c.ready) return null to "同步配置不完整"
        return try {
            val body = getFile(c, CAT_FILE)
            var ts = 0L
            try {
                ts = JSONObject(getFile(c, CAT_META)).optLong("updatedAt", 0L)
            } catch (t: Throwable) {
                android.util.Log.w("TodoSync", "分类 meta 下载失败", t)
            }
            Pull(body, ts) to "已下载"
        } catch (e: NotFound) {
            null to MISSING_MSG
        } catch (e: Exception) {
            null to (e.message ?: "网络错误")
        }
    }

    /** 手动「上传到云端」：强制把本地分类覆盖上云。 */
    fun forceUploadCategories(ctx: Context): Pair<Boolean, String> {
        val now = System.currentTimeMillis()
        val r = uploadCategories(ctx, Categories.serialize(Categories.load(ctx)), now)
        if (r.first) {
            Categories.writeMeta(ctx, now)
            Categories.markPushed(ctx, now)
        }
        return r
    }

    /** 手动「从云端下载」：强制用云端分类覆盖本地。返回 (成功, 提示, 是否变化)。 */
    fun forceDownloadCategories(ctx: Context): Triple<Boolean, String, Boolean> {
        val res = downloadCategories(ctx)
        val remote = res.first ?: return Triple(false, res.second, false)
        val cats = Categories.parse(remote.content)
            ?: return Triple(false, "云端分类格式不对", false)
        val ts = if (remote.updatedAt > 0L) remote.updatedAt else System.currentTimeMillis()
        val changed = Categories.load(ctx) != cats || Categories.readMeta(ctx) != ts
        Categories.saveRaw(ctx, cats)
        Categories.writeMeta(ctx, ts)
        Categories.markPushed(ctx, ts)
        return Triple(true, "分类已同步", changed)
    }

    /** 退出/切后台前补推分类定义（只在本地有未推改动时）。 */
    fun flushCategoriesOnExit(ctx: Context): Pair<Boolean, String> {
        val c = load(ctx)
        if (!c.ready) return false to "未配置同步"
        val localAt = Categories.readMeta(ctx)
        val pushedAt = Categories.readPushedAt(ctx)
        if (localAt <= pushedAt) return false to "无未推送分类改动"
        // 用 localAt 作为云端时间戳：与桌面 _do_cat_push 一致，避免重新推一次
        val r = uploadCategories(ctx, Categories.serialize(Categories.load(ctx)), localAt)
        if (r.first) {
            Categories.markPushed(ctx, localAt)
            return true to "退出前已同步分类"
        }
        return r
    }

    /**
     * 分类定义按「谁新用谁」同步（对齐桌面 app.py _sync_categories_once）。
     * 返回 (成功, 提示, 本地分类是否变化)。
     */
    fun syncCategoriesOnce(ctx: Context, force: Boolean = false): Triple<Boolean, String, Boolean> {
        val c = load(ctx)
        if (!c.ready) return Triple(false, "同步配置不完整", false)
        val local = Categories.load(ctx)
        val localTs = Categories.readMeta(ctx)

        fun pushLocal(ts: Long): Triple<Boolean, String, Boolean> {
            if (Categories.readMeta(ctx) > ts) return Triple(true, "分类已是最新", false)
            val r = uploadCategories(ctx, Categories.serialize(local), ts)
            if (r.first && Categories.readMeta(ctx) <= ts) {
                Categories.writeMeta(ctx, ts)
                Categories.markPushed(ctx, ts)
            }
            return Triple(r.first, r.second, false)
        }

        fun applyCloud(cats: List<CategoryDef>, ts: Long): Triple<Boolean, String, Boolean> {
            if (Categories.load(ctx) == cats && Categories.readMeta(ctx) == ts)
                return Triple(true, "分类已是最新", false)
            Categories.saveRaw(ctx, cats)
            Categories.writeMeta(ctx, ts)
            Categories.markPushed(ctx, ts)
            return Triple(true, "分类已同步", true)
        }

        val res = downloadCategories(ctx)
        val remote = res.first
        if (remote == null) {
            // 云端还没有分类文件：把本地（默认或已编辑的）推上去，绝不清空本地
            return if (res.second == MISSING_MSG)
                pushLocal(if (localTs > 0L) localTs else System.currentTimeMillis())
            else Triple(false, res.second, false)
        }
        val remoteCats = Categories.parse(remote.content)
            ?: return Triple(false, "云端分类格式不对", false)
        if (force) return applyCloud(remoteCats,
            if (remote.updatedAt > 0L) remote.updatedAt else System.currentTimeMillis())
        if (remote.updatedAt <= 0L) {
            return if (localTs > 0L) pushLocal(localTs)
                   else applyCloud(remoteCats, System.currentTimeMillis())
        }
        if (remote.updatedAt <= localTs) {
            return if (localTs > remote.updatedAt) pushLocal(localTs)
                   else Triple(true, "分类已是最新", false)
        }
        return applyCloud(remoteCats, remote.updatedAt)
    }
}
