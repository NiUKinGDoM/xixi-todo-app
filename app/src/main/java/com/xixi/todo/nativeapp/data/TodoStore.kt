package com.xixi.todo.nativeapp.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/**
 * 待办数据 —— 字段与桌面版 `todos.json` 严格一致。
 *
 * 桌面版字段（ui/app.js 里 addTodo / saveEdit）：
 *   id, title, priority, due, time, repeat, note, done, createdAt,
 *   pinned, order, doneAt, doneCount, lastDoneAt
 *
 * 这里不另起一套字段名，也不做数据库表 —— 直接以 JSON 文件为真源：
 *   · 云端 WebDAV 传的就是同一个 todos.json
 *   · 桌面版拿到就能用，不用转格式
 *   · 手动复制文件也能两头互通
 */
data class Todo(
    val id: String,
    val title: String,
    val priority: String = "medium",
    val due: String = "",
    val time: String = "",
    val repeat: String = "none",
    val note: String = "",
    val done: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val pinned: Boolean = false,
    val order: Int? = null,
    val doneAt: Long? = null,
    val doneCount: Int = 0,
    val lastDoneAt: Long? = null,
    /** 卡片视图分类名；空串表示归入默认「收集箱」。两端 todos.json 共用此字段。 */
    val category: String = "",
    /** 分项归属的大项 id；空串=大项。两端 todos.json 共用（桌面 app.js parentId）。 */
    val parentId: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("priority", priority)
        put("due", due)
        put("time", time)
        put("repeat", repeat)
        put("note", note)
        put("done", done)
        put("createdAt", createdAt)
        if (pinned) put("pinned", true)
        if (order != null) put("order", order)
        if (doneAt != null) put("doneAt", doneAt)
        if (doneCount > 0) put("doneCount", doneCount)
        if (lastDoneAt != null) put("lastDoneAt", lastDoneAt)
        if (category.isNotBlank()) put("category", category)
        if (parentId.isNotBlank()) put("parentId", parentId)
    }

    companion object {
        fun from(o: JSONObject): Todo? {
            val id = o.optString("id", "")
            val title = o.optString("title", "")
            if (id.isBlank() || title.isBlank()) return null
            return Todo(
                id = id,
                title = title,
                // 非法值不要带进内存：priority 只认三档，repeat 只认六种，
                // 否则 segButtons 的 indexOf 返回 -1，一个都不高亮
                priority = if (PRIORITIES.contains(o.optString("priority", "medium")))
                    o.optString("priority", "medium") else "medium",
                due = normalizeDate(o.optString("due", "")),
                time = o.optString("time", ""),
                repeat = if (REPEATS.contains(o.optString("repeat", "none")))
                    o.optString("repeat", "none") else "none",
                note = o.optString("note", ""),
                done = o.optBoolean("done", false),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                pinned = o.optBoolean("pinned", false),
                order = if (o.has("order")) o.optInt("order") else null,
                doneAt = if (o.has("doneAt") && !o.isNull("doneAt")) o.optLong("doneAt") else null,
                doneCount = o.optInt("doneCount", 0).coerceAtLeast(0),
                lastDoneAt = if (o.has("lastDoneAt") && !o.isNull("lastDoneAt")) o.optLong("lastDoneAt") else null,
                category = o.optString("category", "").trim().take(12),
                parentId = o.optString("parentId", "").trim().take(40)
            )
        }

        val PRIORITIES = listOf("high", "medium", "low")
        val REPEATS = listOf("none", "daily", "weekday", "weekly", "monthly", "yearly")
        /** 卡片视图内置分类（顺序与配色见 CardView.kt）；空 category 归入第一项「收集箱」。 */
        val CATEGORIES = listOf("收集箱", "自媒体", "工作", "看书", "电影", "购物", "生活", "学习")

        /**
         * 只接受严格的 yyyy-MM-dd（10 位、两段补零）——与桌面版 DATE_RE 完全一致。
         * 桌面 normalizeTodos 对 "2026-1-5" 直接置空，这里也必须置空，否则两端
         * 同步同一条脏数据时显示的日期不一样。日期选择器/快速语法产出的都是补零格式，
         * 严格化不会丢我们自己产生的数据。
         */
        fun normalizeDate(raw: String): String {
            val s = raw.trim()
            if (s.length != 10) return ""
            if (!Regex("""\d{4}-\d{2}-\d{2}""").matches(s)) return ""
            return try {
                java.time.LocalDate.parse(s)
                s
            } catch (t: Throwable) { "" }
        }
    }
}

/**
 * 重复任务勾选后的“下一次”推进，跟桌面版 ui/app.js 的 advanceRepeat 对齐：
 *   daily    +1 天
 *   weekday  跳到下一个工作日
 *   weekly   +7 天
 *   monthly  +1 月（日期不存在就取月末）
 *   yearly   +1 年
 *   none     直接标记完成，不改日期
 *
 * 关键：重复任务勾选后**不保持 done=true**，而是 done=false + 日期前进 +
 * doneCount+1，这样它每天/每周还能再勾一次。以前手机端字段对齐了、逻辑没写，
 * 重复任务勾一次就永远完成，等于重复功能在手机端是坏的。
 */
fun advanceRepeat(todo: Todo, today: LocalDate = LocalDate.now()): Todo {
    if (todo.repeat == "none") return todo.copy(done = true, doneAt = System.currentTimeMillis())

    val base = try {
        if (todo.due.isNotBlank()) LocalDate.parse(todo.due) else today
    } catch (t: Throwable) { today }

    // 单个周期推进（对齐桌面 addPeriod）
    fun addPeriod(d: LocalDate): LocalDate = when (todo.repeat) {
        "daily" -> d.plusDays(1)
        "weekday" -> {
            var x = d.plusDays(1)
            while (x.dayOfWeek.value > 5) x = x.plusDays(1)
            x
        }
        "weekly" -> d.plusDays(7)
        "monthly" -> {
            val m = d.monthValue + 1
            val (yy, mm) = if (m > 12) (d.year + 1 to 1) else (d.year to m)
            val last = java.time.YearMonth.of(yy, mm).lengthOfMonth()
            LocalDate.of(yy, mm, minOf(d.dayOfMonth, last))
        }
        "yearly" -> {
            val yy = d.year + 1
            val last = java.time.YearMonth.of(yy, d.monthValue).lengthOfMonth()
            LocalDate.of(yy, d.monthValue, minOf(d.dayOfMonth, last))
        }
        else -> d.plusDays(1)
    }

    // ★对齐桌面 nextDueDate：先推进一个周期；若仍早于今天，按类型一次追赶/循环到今天。
    //  安卓以前只推进一次，逾期很久的重复任务勾选后仍然逾期（桌面会追到今天）。
    var next = addPeriod(base)
    if (next.isBefore(today)) {
        when (todo.repeat) {
            "daily" -> next = next.plusDays(ChronoUnit.DAYS.between(next, today))
            "weekly" -> {
                val gap = ChronoUnit.DAYS.between(next, today)
                val weeks = (gap + 6) / 7  // ceil(gap/7)，跟桌面 Math.ceil 一致
                if (weeks > 0) next = next.plusWeeks(weeks)
            }
            else -> {
                // 工作日/每月/每年：逐步推进，给足上限（对齐桌面 guard 3000）
                var guard = 0
                while (next.isBefore(today) && guard < 3000) {
                    next = addPeriod(next)
                    guard++
                }
            }
        }
    }

    return todo.copy(
        done = false,
        due = next.toString(),
        doneAt = null,
        doneCount = todo.doneCount + 1,
        lastDoneAt = System.currentTimeMillis()
    )
}

/** 本地 JSON 文件存储；保存串行化由调用方保证（见 TodoApp.persist 的 Mutex）。 */
object TodoStore {
    const val FILE_NAME = "todos.json"
    private const val TAG = "TodoStore"

    private fun file(ctx: Context): File = File(ctx.filesDir, FILE_NAME)

    fun load(ctx: Context): MutableList<Todo> {
        val f = file(ctx)
        if (!f.exists()) return mutableListOf()
        return try {
            val arr = JSONArray(f.readText(Charsets.UTF_8))
            val out = mutableListOf<Todo>()
            val seen = HashSet<String>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val t = Todo.from(o) ?: continue
                // 重复 id 会让 LazyColumn 的 key 冲突、勾选错行
                if (seen.add(t.id)) out.add(t)
            }
            out
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "读取待办失败", t)
            // 坏文件另存，别直接覆盖 —— 用户还能手动救回来
            try {
                f.renameTo(File(ctx.filesDir, "todos.json.${System.currentTimeMillis()}.corrupt"))
            } catch (ignored: Throwable) {}
            mutableListOf()
        }
    }

    /**
     * 原子写：直接 rename 覆盖，不再先 delete ——
     * 以前 delete 成功、rename 失败中间 crashed 就把用户数据清空了。
     * Android/Linux 上 rename 到已存在文件本身就是原子的，检查返回值即可。
     */
    @Synchronized
    fun save(ctx: Context, list: List<Todo>): Boolean {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        val target = file(ctx)
        // ★锁下沉到这里：persist / 导入 / 云同步三条写路径原来只有 persist 加锁，
        //   其余两条直接写同一个 tmp，并发时 rename 互相覆盖 → 数据丢失。
        //   tmp 再加 UUID，彻底杜绝跨路径撞名。
        val tmp = File(ctx.filesDir,
            "todos.json.${android.os.Process.myPid()}.${java.util.UUID.randomUUID()}.tmp")
        return try {
            tmp.writeText(arr.toString(2), Charsets.UTF_8)
            val ok = tmp.renameTo(target)
            if (!ok) android.util.Log.e(TAG, "rename 失败，目标=${target.exists()} tmp=${tmp.exists()}")
            ok
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "保存待办失败", t)
            false
        }
    }

    /**
     * 云端覆盖本地前先留一份带时间戳的副本（对齐桌面版 _backup_before_overwrite）。
     * 返回备份文件名（空 = 没有可备份的本地文件）。
     */
    fun backupBeforeOverwrite(ctx: Context): String {
        val src = file(ctx)
        if (!src.exists()) return ""
        return try {
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault())
                .format(Date())
            val dst = File(ctx.filesDir, "todos.json.before-sync-$stamp")
            dst.writeBytes(src.readBytes())
            dst.name
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "覆盖前备份失败", t)
            ""
        }
    }

    /** 桌面版传过来的整段 JSON 字符串（导入 / WebDAV 下载后用）。 */
    /**
     * 解析备份 / 云端数据。★兼容三种格式：
     *   ① 裸数组 [...]
     *   ② 桌面版备份 {"version":3,"todos":[...]}
     *   ③ WebDAV 用的 {"todos":[...],"updatedAt":...}
     * 返回 null 表示格式错误；空数组但原始内容非空视为"无有效条目"（调用方据此拒绝覆盖）。
     */
    fun parse(raw: String): MutableList<Todo>? { return try {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val obj = runCatching { org.json.JSONObject(trimmed) }.getOrNull()
        val arr = if (obj != null) obj.optJSONArray("todos")
                  else runCatching { JSONArray(trimmed) }.getOrNull()
            ?: return null
        val out = mutableListOf<Todo>()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val t = Todo.from(o) ?: continue
            if (seen.add(t.id)) out.add(t)
        }
        // ★选错文件（如 [] / ["hello"] / 别的 App 的 JSON）不能把所有数据清空
        // 空数组是合法备份（桌面导出的 {"version":3,"todos":[]} 也要能导入）
        if (obj == null && trimmed != "[]" && out.isEmpty()) return null
        // ★同步/导入兜底：父项不存在（另一端删了大项）或自指的分项，清掉 parentId 变回普通待办，
        //   否则会被「只显示大项」过滤掉，看着像数据丢了
        val rootIds = out.filter { it.parentId.isBlank() }.map { it.id }.toHashSet()
        for (i in out.indices) {
            val p = out[i].parentId
            if (p.isNotBlank() && (p == out[i].id || p !in rootIds)) {
                out[i] = out[i].copy(parentId = "")
            }
        }
        out
    } catch (t: Throwable) {
        android.util.Log.e(TAG, "解析待办失败", t)
        null
    } }

    /** 导出给桌面版 / 云端的 JSON 字符串。 */
    fun serialize(list: List<Todo>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        return arr.toString(2)
    }

    /** 文件 mtime，作为同步判断「谁更新」的粗略依据（秒级足够单人用）。 */
    fun localModified(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() else 0L }

    /** WebDAV 同步元数据（独立于 todos.json，桌面版也写同一份）。 */
    fun readMeta(ctx: Context): Long {
        val f = File(ctx.filesDir, "todos.meta.json")
        return try {
            if (!f.exists()) return 0L
            JSONObject(f.readText(Charsets.UTF_8)).optLong("updatedAt", 0L)
        } catch (t: Throwable) { 0L }
    }

    fun writeMeta(ctx: Context, updatedAt: Long) {
        try {
            existingMeta(ctx).put("updatedAt", updatedAt).put("device", "android").also { writeMetaJson(ctx, it) }
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "写同步元数据失败", t)
        }
    }

    private fun metaFile(ctx: Context) = File(ctx.filesDir, "todos.meta.json")

    private fun existingMeta(ctx: Context): JSONObject = try {
        val f = metaFile(ctx)
        if (f.exists()) JSONObject(f.readText(Charsets.UTF_8)) else JSONObject()
    } catch (t: Throwable) { JSONObject() }

    private fun writeMetaJson(ctx: Context, o: JSONObject) {
        metaFile(ctx).writeText(o.toString(2), Charsets.UTF_8)
    }

    /**
     * ★2026-12-10 记录「最后一次成功推上云的时间」。退出前 flush 靠它判断
     * 有没有还没推的改动：updatedAt > pushedAt 才需要补推，避免每次切后台都白传一遍。
     * 老 meta 没这个字段时返回 0（会被当成"有未推改动"推一次，之后就正常了）。
     */
    fun readPushedAt(ctx: Context): Long = try {
        existingMeta(ctx).optLong("pushedAt", 0L)
    } catch (t: Throwable) { 0L }

    fun markPushed(ctx: Context, at: Long) {
        try {
            existingMeta(ctx).put("pushedAt", at).also { writeMetaJson(ctx, it) }
        } catch (t: Throwable) {
            android.util.Log.e(TAG, "记推送时间失败", t)
        }
    }
}
