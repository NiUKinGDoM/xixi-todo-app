package com.xixi.todo.nativeapp.data

import java.time.LocalDate

/**
 * 自然语言快速添加解析 —— 1:1 移植桌面版 ui/app.js 的 parseQuickInput。
 *
 * 支持：!高/!中/!低  今天/明天/后天/大后天/下周X/周X  M月D日/M-D/M/D
 *       H点/H点M分/H:MM  每天/每周/每月/每年/工作日
 * 解析成功的关键词从标题里剥掉，剩余文字作为标题。
 * 两端同一套语法，用户在电脑上敲「明天9点 开会」、手机上也一样识别。
 */
object QuickInput {
    data class Parsed(
        val title: String,
        val priority: String = "",
        val due: String = "",
        val time: String = "",
        val repeat: String = "",
        val category: String = ""
    )

    private val weekMap = mapOf(
        "日" to 0, "天" to 0, "一" to 1, "二" to 2, "三" to 3,
        "四" to 4, "五" to 5, "六" to 6
    )

    // 关键词后的合法边界：空格、数字、行尾、!#、或中文等非 ASCII 字符
    private const val BOUND = """(?=[\s\d]|$|[!#]|[^\x00-\x7F])"""

    private fun pad2(n: Int) = if (n < 10) "0$n" else "$n"
    private fun fmt(d: LocalDate) = "%04d-%02d-%02d".format(d.year, d.monthValue, d.dayOfMonth)

    /** 中文数字转整数（零一二两三四五六七八九十十一…二十三），解析不了返回 null */
    private fun cnToInt(s: String): Int? {
        if (s.isBlank()) return null
        // 纯阿拉伯
        s.toIntOrNull()?.let { return it }
        val digits = mapOf('零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3,
            '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        // 十 / 十一 / 二十 / 二十三
        if (s == "十") return 10
        if (s.startsWith("十") && s.length == 2) {
            return 10 + (digits[s[1]] ?: return null)
        }
        if (s.startsWith("二十")) {
            return 20 + if (s.length == 2) 0 else (digits[s[2]] ?: return null)
        }
        // 单个汉字
        if (s.length == 1) return digits[s[0]]
        return null
    }

    fun parse(
        raw: String,
        today: LocalDate = LocalDate.now(),
        categories: List<String> = emptyList()
    ): Parsed {
        var text = " $raw "
        var priority = ""
        var repeat = ""
        var due = ""
        var time = ""
        var category = ""
        var dateMatched = false

        // 0) 快速语法分类 #工作（只认已知分类，且优先匹配最长的名字，避免「工作」吃掉「工作安排」）
        if (categories.isNotEmpty()) {
            val names = categories.filter { it.isNotBlank() }.sortedByDescending { it.length }
            for (name in names) {
                val m = Regex("""\s#${Regex.escape(name)}(?=\s|$)""").find(text) ?: continue
                category = name
                text = text.replaceRange(m.range, " ")
                break
            }
        }

        // 1) 优先级 !高/!中/!低（或 !h/!m/!l）
        Regex("""\s!([高中低hml])$BOUND""").find(text)?.let { m ->
            priority = when (m.groupValues[1]) {
                "高", "h" -> "high"
                "低", "l" -> "low"
                else -> "medium"
            }
            text = text.replaceRange(m.range, " ")
        }

        // 2) 重复
        val repeats = listOf(
            """每天|每日""" to "daily",
            """每个?工作日""" to "weekday",
            """每周|每星期""" to "weekly",
            """每月""" to "monthly",
            """每年""" to "yearly"
        )
        for ((pat, value) in repeats) {
            val re = Regex("""\s($pat)$BOUND""")
            val m = re.find(text) ?: continue
            repeat = value
            text = text.replaceRange(m.range, " ")
        }

        // 3) 日期（先于时间；只取第一个匹配，跟桌面 matched 标志一致）
        /** 命中就把日期写进 due、从文本里剥掉关键词，返回是否命中 */
        fun takeDate(keywordRegex: String, calc: (MatchResult) -> LocalDate): Boolean {
            val m = Regex(keywordRegex).find(text) ?: return false
            due = fmt(calc(m))
            text = text.replaceRange(m.range, " ")
            return true
        }

        // ★时段词（明早/今晚/明晚/今早）：日期已由下面处理，这里记下默认时间点
        val periodTime = when {
            Regex("""\s(?:明早|今早)""").containsMatchIn(text) -> "08:00"
            Regex("""\s(?:明晚|今晚)""").containsMatchIn(text) -> "20:00"
            else -> ""
        }

        // ★常用口头语：今儿/明儿/后儿/大后儿 都认；明早/明晚/今晚/今早 顺带设时段
        if (!dateMatched) dateMatched = takeDate("""\s大后(?:天|儿)$BOUND""") { today.plusDays(3) }
        if (!dateMatched) dateMatched = takeDate("""\s后(?:天|儿)$BOUND""") { today.plusDays(2) }
        if (!dateMatched) dateMatched = takeDate("""\s(?:明(?:天|日|儿)|明早|明晚)$BOUND""") { today.plusDays(1) }
        if (!dateMatched) dateMatched = takeDate("""\s(?:今(?:天|日|儿)|今早|今晚)$BOUND""") { today }

        // 下周X / 本周X / 周X
        if (!dateMatched) {
            val re = Regex("""\s(下|本|这)?(?:周|星期)([一二三四五六日天])$BOUND""")
            val m = re.find(text)
            if (m != null) {
                val target = weekMap[m.groupValues[2]]
                if (target != null) {
                    val which = m.groupValues[1]
                    val cur = today.dayOfWeek.value % 7  // 周日=0
                    val d = if (which == "下") {
                        val dowCur = (cur + 6) % 7      // 周一=0
                        val dowTgt = (target + 6) % 7
                        today.plusDays((-dowCur + 7 + dowTgt).toLong())
                    } else {
                        today.plusDays(((target - cur + 7) % 7).toLong())
                    }
                    due = fmt(d); text = text.replaceRange(m.range, " "); dateMatched = true
                }
            }
        }

        // M月D日 / M-D / M/D（未过则今年，过了顺延明年）
        if (!dateMatched) {
            val re = Regex("""\s(\d{1,2})月(\d{1,2})[日号]?$BOUND""")
            val m = re.find(text)
            if (m != null) {
                val mm = m.groupValues[1].toInt(); val dd = m.groupValues[2].toInt()
                if (mm in 1..12 && dd in 1..31) {
                    var cand = LocalDate.of(today.year, mm, minOf(dd, java.time.YearMonth.of(today.year, mm).lengthOfMonth()))
                    if (cand.isBefore(today)) cand = cand.plusYears(1)
                    due = fmt(cand); text = text.replaceRange(m.range, " "); dateMatched = true
                }
            }
        }
        if (!dateMatched) {
            val re = Regex("""\s(\d{1,2})[-/](\d{1,2})$BOUND""")
            val m = re.find(text)
            if (m != null) {
                val mm = m.groupValues[1].toInt(); val dd = m.groupValues[2].toInt()
                if (mm in 1..12 && dd in 1..31) {
                    var cand = LocalDate.of(today.year, mm, minOf(dd, java.time.YearMonth.of(today.year, mm).lengthOfMonth()))
                    if (cand.isBefore(today)) cand = cand.plusYears(1)
                    due = fmt(cand); text = text.replaceRange(m.range, " "); dateMatched = true
                }
            }
        }

        // 4) 时间：H:MM / H点(半|N分)
        Regex("""\s(\d{1,2})[:：](\d{2})(?=[\s]|$|[^\x00-\x7F])""").find(text)?.let { m ->
            val hh = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
            if (hh <= 23 && mm <= 59) {
                time = "${pad2(hh)}:${pad2(mm)}"
                text = text.replaceRange(m.range, " ")
            }
        }
        Regex("""\s(\d{1,2})点(半|\d{1,2}分?)?(?=[\s]|$|[^\x00-\x7F])""").find(text)?.let { m ->
            val hh = m.groupValues[1].toInt()
            if (hh <= 23) {
                val rest = m.groupValues[2]
                val mm = when {
                    rest == "半" -> 30
                    rest.isNotBlank() -> rest.trim('分').toIntOrNull()?.takeIf { it in 0..59 } ?: 0
                    else -> 0
                }
                time = "${pad2(hh)}:${pad2(mm)}"
                text = text.replaceRange(m.range, " ")
            }
        }
        // ★中文数字时间（用户：「明天八点开会」要识别出明天+08:00，不能只认阿拉伯数字）。
        //  八点 / 九点半 / 十一点十五 / 晚上八点 —— 中文数字小时 + 半/N分。
        if (time.isEmpty()) {
            Regex("""\s([零一二两三四五六七八九十]{1,3})点(半|[零一二两三四五六七八九十]{1,3}分?)?(?=[\s]|$|[^\x00-\x7F])""")
                .find(text)?.let { m ->
                    val hh = cnToInt(m.groupValues[1])
                    if (hh != null && hh <= 23) {
                        val rest = m.groupValues[2]
                        val mm = when {
                            rest == "半" -> 30
                            rest.isNotBlank() -> cnToInt(rest.trim('分'))?.takeIf { it in 0..59 } ?: 0
                            else -> 0
                        }
                        time = "${pad2(hh)}:${pad2(mm)}"
                        text = text.replaceRange(m.range, " ")
                    }
                }
        }

        // 时段词兜底：说了「明早/今晚」但没给具体点，用默认时段
        if (time.isEmpty() && periodTime.isNotBlank()) time = periodTime

        val title = text.replace(Regex("""\s+"""), " ").trim()
        return Parsed(title.ifBlank { raw.trim() }, priority, due, time, repeat, category)
    }
}
