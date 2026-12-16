package com.kedao.timetable.parser

import com.kedao.timetable.data.MAX_PERIOD_COUNT
import com.kedao.timetable.data.ParsedCourse
import com.kedao.timetable.data.PeriodTime
import com.kedao.timetable.data.autoColorIndex
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/**
 * OpenAI-compatible vision recognition: request building, response extraction and
 * conversion of the model's JSON into the same [ParsedCourse] list used by the
 * local OCR and web-table importers.
 */
object AiCourseParser {
    const val WARNING_AI_NO_COURSES =
        "AI 没有识别到可导入的课程；请确认图片包含完整课表，或改用本地 OCR。"
    const val WARNING_AI_SKIPPED = "AI 返回了 %d 条格式不完整的课程，已跳过。"

    fun endpointFor(rawBaseUrl: String): String {
        var base = rawBaseUrl.trim()
        require(base.isNotEmpty()) { "服务商地址为空，请在设置 → AI 识别中填写。" }
        if (!base.startsWith("http://", ignoreCase = true) &&
            !base.startsWith("https://", ignoreCase = true)
        ) {
            base = "https://$base"
        }
        base = base.trimEnd('/')
        if (base.endsWith("/chat/completions", ignoreCase = true)) return base
        val uri = runCatching { URI(base) }.getOrNull()
            ?: throw IllegalArgumentException("服务商地址格式不正确：$rawBaseUrl")
        require(!uri.host.isNullOrBlank()) { "服务商地址格式不正确：$rawBaseUrl" }
        val path = uri.path.orEmpty().trimEnd('/')
        return if (path.isEmpty()) "$base/v1/chat/completions" else "$base/chat/completions"
    }

    private fun systemPrompt(totalWeeks: Int, periods: List<PeriodTime>): String {
        val periodHint = if (periods.isEmpty()) {
            ""
        } else {
            "\n当前节次时间（如截图没有直接标出节次，可据此对照）：" +
                periods.mapIndexed { index, period ->
                    "${index + 1} ${period.startLabel}-${period.endLabel}"
                }.joinToString("；") + "。"
        }
        return """
            你是课表识别助手。请从用户上传的课表图片中提取所有课程，并只输出一个 JSON 对象，不要输出 Markdown、解释或多余文字。
            JSON 格式：
            {"courses":[{"name":"课程名称","teacher":"任课教师","location":"上课地点","dayOfWeek":1,"startPeriod":1,"endPeriod":2,"weeks":[1,2,3]}]}
            要求：
            1. dayOfWeek 使用 1-7，周一=1，周日=7。
            2. startPeriod/endPeriod 使用 1-12 的整数；如果截图写的是“第1-2节”，则 startPeriod=1、endPeriod=2。
            3. weeks 必须是包含所有上课周的整数数组，例如 1-16 周写成 [1,2,...,16]；有单双周或分段周次时也要展开。
            4. 同一门课如果分成多个周次/时段块，请分别列出，不要漏掉同一时段里不同周次的课程。
            5. 课程名称只保留课程名本身，不要把周次、地点、教师、教学班、学时、学分写进 name。
            6. teacher、location 没有时填空字符串；不要编造。
            7. 如果图片不是课表，或无法识别课程，返回 {"courses":[]}。
            当前学期总周数：$totalWeeks。$periodHint
        """.trimIndent()
    }

    fun buildRequestBody(
        model: String,
        imageDataUrl: String,
        totalWeeks: Int,
        periods: List<PeriodTime>,
    ): String {
        val root = JSONObject()
        root.put("model", model.trim())
        val messages = JSONArray()
        messages.put(
            JSONObject()
                .put("role", "system")
                .put("content", systemPrompt(totalWeeks, periods))
        )
        messages.put(
            JSONObject()
                .put("role", "user")
                .put(
                    "content",
                    JSONArray()
                        .put(
                            JSONObject()
                                .put("type", "text")
                                .put("text", "请识别这张课表截图，并按指定 JSON 返回全部课程。")
                        )
                        .put(
                            JSONObject()
                                .put("type", "image_url")
                                .put("image_url", JSONObject().put("url", imageDataUrl))
                        )
                )
        )
        root.put("messages", messages)
        return root.toString()
    }

    fun extractMessageContent(responseBody: String): String {
        val root = runCatching { JSONObject(responseBody) }.getOrNull()
            ?: throw IllegalStateException("服务商返回的不是有效 JSON。")
        val choices = root.optJSONArray("choices")
        if (choices != null && choices.length() > 0) {
            val choice = choices.optJSONObject(0)
            val message = choice?.optJSONObject("message")
            val content = contentToText(message?.opt("content"))
            if (content.isNotBlank()) return content
            val legacy = choice?.optString("text").orEmpty()
            if (legacy.isNotBlank()) return legacy
        }
        val error = root.optJSONObject("error")
        if (error != null) {
            val message = contentToText(error.opt("message")).ifBlank { error.toString() }
            throw IllegalStateException("服务商返回错误：${message.take(300)}")
        }
        throw IllegalStateException("服务商返回格式异常：没有找到 choices.message.content，请确认模型支持图片输入。")
    }

    private fun contentToText(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is String -> value
        is JSONObject -> value.optString("text")
        is JSONArray -> buildString {
            for (i in 0 until value.length()) {
                when (val item = value.opt(i)) {
                    is String -> append(item)
                    is JSONObject -> append(item.optString("text"))
                }
            }
        }
        else -> value.toString()
    }

    fun parseResponse(content: String, fallbackWeeks: Int): ParseResult {
        val json = extractBalancedJson(content)
            ?: throw IllegalStateException("AI 返回内容不是有效 JSON，请更换模型或稍后重试。")
        val parsed: Any = runCatching {
            if (json.trimStart().startsWith("[")) JSONArray(json) else JSONObject(json)
        }.getOrElse { error ->
            throw IllegalStateException("AI 返回的 JSON 无法解析：${error.message ?: "格式错误"}")
        }
        val array = when (parsed) {
            is JSONArray -> parsed
            is JSONObject -> parsed.optJSONArray("courses")
                ?: parsed.optJSONArray("data")
                ?: parsed.optJSONArray("list")
                ?: parsed.optJSONArray("items")
            else -> null
        } ?: throw IllegalStateException("AI 返回的 JSON 中没有 courses 课程数组。")

        val fallbackWeekSet = (1..fallbackWeeks.coerceIn(1, 60)).toSet()
        val courses = mutableListOf<ParsedCourse>()
        var skipped = 0
        for (i in 0 until array.length()) {
            val course = array.optJSONObject(i)
            if (course == null) {
                skipped++
                continue
            }
            val name = cleanName(
                asText(valueOf(course, listOf("name", "courseName", "course_name", "course", "title")))
            )
            if (name.isBlank()) {
                skipped++
                continue
            }
            val day = parseDay(valueOf(course, listOf("dayOfWeek", "day_of_week", "weekday", "weekDay", "day", "dayName")))
            val range = parsePeriods(course)
            if (day == null || range == null) {
                skipped++
                continue
            }

            val rawWeeks = valueOf(
                course,
                listOf("weeks", "week", "weekRange", "week_range", "weekRanges", "week_ranges")
            )
            val parsedWeeks = parseWeeks(rawWeeks)
            val courseWarnings = mutableListOf<String>()
            val weeks = if (parsedWeeks.isEmpty()) {
                courseWarnings += TextCourseParser.WARNING_MISSING_WEEKS
                fallbackWeekSet
            } else {
                parsedWeeks
            }

            val teacher = asText(valueOf(course, listOf("teacher", "instructor", "teachers", "teacherName", "teacher_name"))).take(60)
            val location = asText(valueOf(course, listOf("location", "room", "classroom", "place"))).take(60)
            val note = asText(valueOf(course, listOf("note", "remark", "remarks", "notes"))).take(120)
            courses += ParsedCourse(
                name = name,
                teacher = teacher,
                location = location,
                dayOfWeek = day,
                startPeriod = range.first,
                endPeriod = range.second,
                weeks = weeks,
                colorIndex = autoColorIndex(name),
                note = note,
                warnings = courseWarnings,
            )
        }

        val warnings = mutableListOf<String>()
        if (skipped > 0) warnings += WARNING_AI_SKIPPED.format(skipped)
        val missingWeeks = courses.count { it.warnings.contains(TextCourseParser.WARNING_MISSING_WEEKS) }
        if (missingWeeks > 0) warnings += ScheduleParser.WARNING_SUMMARY_MISSING_WEEKS.format(missingWeeks)
        val merged = ScheduleParser.mergeCourses(courses)
        if (merged.isEmpty() && warnings.isEmpty()) warnings += WARNING_AI_NO_COURSES
        return ParseResult(courses = merged, warnings = warnings.distinct())
    }

    private fun extractBalancedJson(raw: String): String? {
        val text = raw.trim()
        var start = -1
        for (i in text.indices) {
            if (text[i] == '{' || text[i] == '[') {
                start = i
                break
            }
        }
        if (start < 0) return null
        val stack = ArrayDeque<Char>()
        var inString = false
        var escaping = false
        for (i in start until text.length) {
            val ch = text[i]
            if (inString) {
                if (escaping) {
                    escaping = false
                } else if (ch == '\\') {
                    escaping = true
                } else if (ch == '"') {
                    inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{', '[' -> stack.addLast(if (ch == '{') '}' else ']')
                '}', ']' -> {
                    val expected = stack.removeLastOrNull() ?: return null
                    if (ch != expected) return null
                    if (stack.isEmpty()) return text.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun valueOf(obj: JSONObject, keys: List<String>): Any? {
        for (key in keys) {
            val value = obj.opt(key)
            if (value != null && value !== JSONObject.NULL) return value
        }
        return null
    }

    private fun asText(value: Any?): String = when (value) {
        null, JSONObject.NULL -> ""
        is String -> value.trim()
        is Number -> value.toString()
        is JSONArray -> buildString {
            for (i in 0 until value.length()) {
                val part = asText(value.opt(i))
                if (part.isNotBlank()) {
                    if (isNotEmpty()) append("、")
                    append(part)
                }
            }
        }
        else -> value.toString().trim()
    }

    private fun asInt(value: Any?): Int? = when (value) {
        is Number -> value.toInt()
        is String -> Regex("""\d{1,2}""").find(value.trim())?.value?.toIntOrNull()
        else -> null
    }

    private fun parseDay(value: Any?): Int? {
        asInt(value)?.let { if (it in 1..7) return it }
        if (value !is String) return null
        val text = value.trim()
        val chinese = Regex("""(?:星期|周|礼拜)\s*([一二三四五六日天])""").find(text)
        if (chinese != null) {
            return when (chinese.groupValues[1]) {
                "一" -> 1
                "二" -> 2
                "三" -> 3
                "四" -> 4
                "五" -> 5
                "六" -> 6
                "日", "天" -> 7
                else -> null
            }
        }
        return when (text.lowercase()) {
            "mon", "monday" -> 1
            "tue", "tues", "tuesday" -> 2
            "wed", "wednesday" -> 3
            "thu", "thur", "thurs", "thursday" -> 4
            "fri", "friday" -> 5
            "sat", "saturday" -> 6
            "sun", "sunday" -> 7
            else -> null
        }
    }

    private fun parsePeriods(course: JSONObject): Pair<Int, Int>? {
        var start = asInt(valueOf(course, listOf("startPeriod", "start_period", "periodStart", "period_start")))
        var end = asInt(valueOf(course, listOf("endPeriod", "end_period", "periodEnd", "period_end")))
        if (start == null && end == null) {
            val raw = valueOf(course, listOf("period", "periods", "section", "sections"))
            val range = parsePeriodRange(raw) ?: return null
            start = range.first
            end = range.second
        } else {
            if (start == null) start = end
            if (end == null) end = start
        }
        if (start == null || end == null) return null
        if (start !in 1..MAX_PERIOD_COUNT || end !in 1..MAX_PERIOD_COUNT) return null
        return if (start <= end) start to end else end to start
    }

    private fun parsePeriodRange(raw: Any?): Pair<Int, Int>? {
        return when (raw) {
            is Number -> raw.toInt().takeIf { it in 1..MAX_PERIOD_COUNT }?.let { it to it }
            is String -> {
                val text = raw.trim()
                val range = Regex("""(\d{1,2})\s*[-~—–－～至到]\s*(\d{1,2})""").find(text)
                if (range != null) {
                    val a = range.groupValues[1].toIntOrNull()
                    val b = range.groupValues[2].toIntOrNull()
                    if (a != null && b != null && a in 1..MAX_PERIOD_COUNT && b in 1..MAX_PERIOD_COUNT) {
                        return if (a <= b) a to b else b to a
                    }
                }
                Regex("""\d{1,2}""").find(text)?.value?.toIntOrNull()
                    ?.takeIf { it in 1..MAX_PERIOD_COUNT }
                    ?.let { it to it }
            }
            is JSONArray -> {
                if (raw.length() == 0) return null
                if (raw.length() >= 2) {
                    val a = asInt(raw.opt(0))
                    val b = asInt(raw.opt(1))
                    if (a != null && b != null && a in 1..MAX_PERIOD_COUNT && b in 1..MAX_PERIOD_COUNT) {
                        return if (a <= b) a to b else b to a
                    }
                }
                parsePeriodRange(raw.opt(0))
            }
            else -> null
        }
    }

    private fun parseWeeks(raw: Any?): Set<Int> {
        val result = sortedSetOf<Int>()
        fun addAllWeeks(text: String) {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return
            val withSuffix = if (trimmed.contains("周")) trimmed else "${trimmed}周"
            TextCourseParser.parseWeeks(withSuffix)?.let { parsed ->
                result.addAll(parsed)
                return
            }
            trimmed.replace("第", "").replace("周", "")
                .split(Regex("""[,，、;；/\s]+"""))
                .forEach { part ->
                    val match = Regex("""^(\d{1,2})(?:\s*[-~—–至到]\s*(\d{1,2}))?$""").matchEntire(part)
                        ?: return@forEach
                    val a = match.groupValues[1].toIntOrNull() ?: return@forEach
                    val b = match.groupValues[2].toIntOrNull() ?: a
                    if (a <= b) result.addAll(a..b) else result.addAll(b..a)
                }
        }
        fun add(value: Any?) {
            when (value) {
                is Number -> result += value.toInt()
                is String -> addAllWeeks(value)
                is JSONArray -> for (i in 0 until value.length()) add(value.opt(i))
                is JSONObject -> {
                    val start = asInt(valueOf(value, listOf("start", "from")))
                    val end = asInt(valueOf(value, listOf("end", "to")))
                    if (start != null && end != null) {
                        if (start <= end) result.addAll(start..end) else result.addAll(end..start)
                    }
                }
            }
        }
        add(raw)
        return result.filter { it in 1..60 }.toSortedSet()
    }

    private fun cleanName(raw: String): String = raw
        .replace(Regex("""\s+"""), " ")
        .trim()
        .trimEnd('★', '☆', '〇', '■', '◆')
        .trim()
        .take(80)
}
