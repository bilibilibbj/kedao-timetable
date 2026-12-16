package com.kedao.timetable.parser

import com.kedao.timetable.data.MAX_PERIOD_COUNT
import com.kedao.timetable.data.ParsedCourse
import com.kedao.timetable.data.PeriodTime
import com.kedao.timetable.data.autoColorIndex
import java.time.LocalTime

/**
 * Heuristic parser for one timetable cell. It understands both labelled cells
 * ("教师：张三") and compact cells ("高等数学\n1-16周\n教A101\n张老师").
 * The parser is deliberately pure Kotlin so it can be unit tested and shared by
 * the WebView table importer and the OCR importer.
 */
object TextCourseParser {
    const val WARNING_MISSING_WEEKS = "未识别到周次，已按全学期处理"

    private val WEEK_EXPR = Regex(
        """第?\s*(\d{1,2}(?:\s*[-~—–－～至到]\s*\d{1,2})?(?:\s*[,，、]\s*\d{1,2}(?:\s*[-~—–－～至到]\s*\d{1,2})?)*)\s*周"""
    )
    private val PARITY_EXPR = Regex("""(?:单周|双周|[（(]\s*[单双]\s*[)）])""")
    private val PERIOD_RANGE = Regex(
        """第?\s*(\d{1,2})\s*[-~—–－～至到、,，]\s*(\d{1,2})\s*(?:大)?节"""
    )
    private val PERIOD_SINGLE = Regex("""第?\s*(\d{1,2})\s*(?:大)?节""")
    private val PURE_RANGE = Regex("""^\s*(\d{1,2})\s*[-~—–－～至到]\s*(\d{1,2})\s*$""")
    private val PURE_SINGLE = Regex("""^\s*(\d{1,2})\s*$""")
    private val TIME_RANGE_ONLY = Regex(
        """^\s*\d{1,2}[:：]\d{2}\s*[-~—–－～至到]\s*\d{1,2}[:：]\d{2}\s*$"""
    )
    private val DAY_ANYWHERE = Regex("""(?:星期|周|礼拜)\s*([一二三四五六日天])""")
    private val TEACHER_SUFFIX = Regex("""[\p{IsHan}·]{1,8}(?:老师|教授|讲师|助教)(?:[（(][^）)]*[)）])?""")
    private val TEACHER_LINE = Regex("""^[\p{IsHan}·]{1,8}(?:老师|教授|讲师|助教)(?:[（(][^）)]*[)）])?$""")
    private val TEACHER_LABEL_VALUE = Regex("""^(?:任课教师|授课教师|教师|老师)\s*[:：]\s*(.+)$""")
    private val LOCATION_LABEL_VALUE = Regex("""^(?:上课地点|地点|教室|上课教室)\s*[:：]\s*(.+)$""")
    private val TITLE_LABEL_VALUE = Regex("""^(?:课程名称|课程名|课程)\s*[:：]\s*(.+)$""")
    private val LOCATION_HINT_WORDS = listOf(
        "教学楼", "实验楼", "文科楼", "理科楼", "综合楼", "创客空间", "教室", "实验室",
        "机房", "报告厅", "礼堂", "田径场", "操场", "体育场", "会议室", "腾讯会议",
        "线上", "校区", "楼", "体育馆", "语音室", "公共教室", "自主学习", "羽毛球",
    )
    private val LOCATION_SUFFIXES = listOf("楼", "馆", "场", "厅", "室", "中心", "校区")
    private val INLINE_LOCATION = Regex(
        """(?:[\p{IsHan}]{1,4})?(?:(?:教|楼|馆|场|实验|外语|信息)[A-Za-z0-9\-－]*\d{1,4}|田径场|操场|体育场|体育馆|创客空间|报告厅|礼堂|会议室|腾讯会议|线上|公共教室)(?:【[^】\n]{1,20}】|[（(][^）)\n]{1,12}[）)])?"""
    )
    private val INLINE_TEACHER = Regex(
        """^([\p{IsHan}·]{2,8}(?:\d{1,2})?)(?=\d{4}|[\s，,;；:：|/／◇◆丨]|$)"""
    )
    private val INLINE_TEACHER_SUFFIX = Regex("""^[\p{IsHan}·]{1,8}(?:老师|教授|讲师|助教)""")
    private val NON_TEACHER_WORDS = setOf(
        "必修", "选修", "限选", "任选", "公选", "必修课", "选修课", "公共课", "专业课",
        "考试", "考查", "理论", "实践", "实验", "上机", "课程",
    )

    private val EXACT_LABELS = mapOf(
        "课程名称" to Field.NAME, "课程名" to Field.NAME, "课程" to Field.NAME,
        "任课教师" to Field.TEACHER, "授课教师" to Field.TEACHER, "教师" to Field.TEACHER, "老师" to Field.TEACHER,
        "上课地点" to Field.LOCATION, "地点" to Field.LOCATION, "教室" to Field.LOCATION, "上课教室" to Field.LOCATION,
        "周次" to Field.WEEKS, "上课周次" to Field.WEEKS,
        "节次" to Field.PERIODS, "上课节次" to Field.PERIODS,
    )
    private val INLINE_LABEL = Regex(
        """^(课程名称|课程名|课程|任课教师|授课教师|教师|老师|上课地点|地点|教室|上课教室|周次|上课周次|节次|上课节次)\s*[:：]\s*(.*)$"""
    )
    private val SPACE_LABEL = Regex(
        """^(课程名称|课程名|任课教师|授课教师|教师|老师|上课地点|地点|教室|上课教室|周次|上课周次|节次|上课节次)[ \t]+(\S.*)$"""
    )
    private val MULTI_LABEL_BOUNDARY = Regex("""(?=(?:课程名称|课程名)\s*[:：])""")

    private enum class Field { NAME, TEACHER, LOCATION, WEEKS, PERIODS }

    private data class InlineFields(
        val name: String,
        val location: String,
        val teacher: String,
    )

    fun normalize(text: String): String = text
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace('\u00A0', ' ')
        .replace('\u3000', ' ')

    fun stripWeeks(text: String): String = WEEK_EXPR.replace(text, " ")

    /**
     * Parses week expressions such as "1-16周", "1-16周(单)", "1-8,10-16周",
     * "第1-16周（双）" or "1-4周,6-8周".
     */
    fun parseWeeks(text: String): Set<Int>? {
        val matches = WEEK_EXPR.findAll(text).toList()
        if (matches.isEmpty()) return null
        val parityMatch = PARITY_EXPR.find(text)
        val parity = when {
            parityMatch == null -> null
            parityMatch.value.contains("单") -> 1
            else -> 0
        }
        val result = sortedSetOf<Int>()
        for (match in matches) {
            val groups = match.groupValues[1].split(Regex("""[,，、]"""))
            for (part in groups) {
                val numbers = part.trim().split(Regex("""[-~—–－～至到]"""))
                    .mapNotNull { it.trim().toIntOrNull() }
                when (numbers.size) {
                    1 -> result += numbers[0]
                    2 -> {
                        val start = minOf(numbers[0], numbers[1])
                        val end = maxOf(numbers[0], numbers[1])
                        if (end - start <= 80) {
                            for (week in start..end) result += week
                        }
                    }
                }
            }
        }
        var weeks = result.filter { it in 1..60 }.toSet()
        if (parity != null) {
            weeks = weeks.filter { it % 2 == parity }.toSet()
        }
        return weeks.ifEmpty { null }
    }

    private val LOOSE_WEEK_RANGE = Regex(
        """^(\d{1,2})\s*[-~—–－至到]\s*(\d{1,2})\s*周?\s*([FfSsGg/／()（）\[\]【】]|[0-9]){0,3}$"""
    )

    /**
     * OCR sometimes loses the character 周 or reads it as a trailing artifact, turning
     * "1-16周" into "1-16", "1-163", "1-16F" or "3-12/3". Loose parsing only runs for
     * OCR results and only accepts an entire line that is a numeric range. Trailing
     * artifacts are limited to the characters OCR commonly confuses with 周, so a
     * range followed by 节 or other lesson metadata is never treated as weeks.
     */
    private fun parseLooseWeeks(text: String): Set<Int>? {
        val result = sortedSetOf<Int>()
        for (line in text.lines()) {
            parseLooseWeekLine(line)?.let { result += it }
        }
        return result.ifEmpty { null }
    }

    private fun parseLooseWeekLine(raw: String): Set<Int>? {
        val line = raw.trim().trim('(', '（', ')', '）', '/', '／', ' ', '\t')
        if (line.isEmpty()) return null
        LOOSE_WEEK_RANGE.matchEntire(line)?.let { match ->
            val start = match.groupValues[1].toIntOrNull() ?: return@let
            val endText = match.groupValues[2]
            val end = endText.toIntOrNull() ?: return@let
            weeksForRange(start, end)?.let { return it }
            // The clean range may hide a misread 周 inside a two-digit number, e.g. 1-83.
            if (end > 30 && endText.length == 2 && endText.endsWith("3")) {
                weeksForRange(start, endText.dropLast(1).toIntOrNull())?.let { return it }
            }
        }
        return null
    }

    private fun weeksForRange(a: Int?, b: Int?): Set<Int>? {
        if (a == null || b == null) return null
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        if (lo !in 1..60 || hi !in 1..60) return null
        return (lo..hi).toSet()
    }

    fun parseDayHeader(text: String): Int? {
        val compact = text.replace(Regex("""\s+"""), "")
        if (compact.isEmpty() || compact.length > 24 || compact.contains("节")) return null
        if (WEEK_EXPR.containsMatchIn(text)) return null
        val match = DAY_ANYWHERE.find(compact) ?: return null
        return dayNumber(match.groupValues[1])
    }

    fun parseDayAnywhere(text: String): Int? {
        val match = DAY_ANYWHERE.find(text) ?: return null
        return dayNumber(match.groupValues[1])
    }

    private fun dayNumber(char: String): Int = when (char) {
        "一" -> 1
        "二" -> 2
        "三" -> 3
        "四" -> 4
        "五" -> 5
        "六" -> 6
        else -> 7
    }

    /** Parses period ranges from cell text; a 节 marker is required. */
    fun parsePeriodsInCell(text: String): Pair<Int, Int>? {
        PERIOD_RANGE.find(text)?.let { match ->
            val a = match.groupValues[1].toIntOrNull() ?: return@let
            val b = match.groupValues[2].toIntOrNull() ?: return@let
            return validPeriods(a, b)
        }
        PERIOD_SINGLE.find(text)?.let { match ->
            val a = match.groupValues[1].toIntOrNull() ?: return@let
            return validPeriods(a, a)
        }
        return null
    }

    /** Parses a period label from the left axis of a timetable. */
    fun parsePeriodAxisLabel(text: String): Pair<Int, Int>? {
        parsePeriodsInCell(text)?.let { return it }
        if (text.contains(":") || text.contains("：")) return null
        val cleaned = text.replace(Regex("""\s+"""), " ").trim()
        PURE_RANGE.matchEntire(cleaned)?.let { match ->
            val a = match.groupValues[1].toIntOrNull() ?: return@let
            val b = match.groupValues[2].toIntOrNull() ?: return@let
            return validPeriods(a, b)
        }
        PURE_SINGLE.matchEntire(cleaned)?.let { match ->
            val a = match.groupValues[1].toIntOrNull() ?: return@let
            return validPeriods(a, a)
        }
        return null
    }

    private fun validPeriods(a: Int, b: Int): Pair<Int, Int>? {
        if (a !in 1..MAX_PERIOD_COUNT || b !in 1..MAX_PERIOD_COUNT) return null
        val start = minOf(a, b)
        val end = maxOf(a, b)
        return start to end
    }

    private val TIME_RANGE = Regex(
        """(\d{1,2})[:：](\d{2})\s*[-~—–－～至到]\s*(\d{1,2})[:：](\d{2})"""
    )

    /** Maps an axis label such as "08:00-09:35" to the matching configured periods. */
    fun parseTimeRangeToPeriods(text: String, periodTimes: List<PeriodTime>): Pair<Int, Int>? {
        if (periodTimes.isEmpty()) return null
        val match = TIME_RANGE.find(text) ?: return null
        val startMinutes = match.groupValues[1].toIntOrNull()?.times(60)?.plus(match.groupValues[2].toIntOrNull() ?: return null) ?: return null
        val endMinutes = match.groupValues[3].toIntOrNull()?.times(60)?.plus(match.groupValues[4].toIntOrNull() ?: return null) ?: return null
        fun nearestIndex(minutes: Int, useEnd: Boolean): Int? {
            var bestIndex: Int? = null
            var bestDistance = Int.MAX_VALUE
            periodTimes.forEachIndexed { index, period ->
                val time: LocalTime = if (useEnd) period.end else period.start
                val candidate = time.hour * 60 + time.minute
                val distance = kotlin.math.abs(candidate - minutes)
                if (distance < bestDistance) {
                    bestDistance = distance
                    bestIndex = index
                }
            }
            return bestIndex?.takeIf { bestDistance <= 10 }
        }
        val start = nearestIndex(startMinutes, false) ?: return null
        val end = nearestIndex(endMinutes, true) ?: start
        return validPeriods(start + 1, end + 1)
    }

    fun looksLikeLocation(raw: String): Boolean {
        val text = raw.trim().trim('(', ')', '（', '）', '-', '—', '–').trim()
        if (text.isEmpty() || text.length > 40) return false
        if (TIME_RANGE_ONLY.matches(text)) return false
        if (LOCATION_HINT_WORDS.any { text.contains(it) }) return true
        val withoutAnnotation = text
            .replace(Regex("""(?:【[^】\n]{1,20}】|[（(][^）)\n]{1,12}[）)])+$"""), "")
            .trim()
        if (LOCATION_SUFFIXES.any { withoutAnnotation.endsWith(it) }) return true
        val compact = text.replace(Regex("""\s+"""), "")
        if (compact.length <= 40 && Regex("""(?:教|楼|馆|场|实验|外语|信息)[A-Za-z0-9\-－]*\d{1,4}""").containsMatchIn(compact)) return true
        if (compact.length <= 30 && text.contains("【") && compact.any { it.isDigit() }) return true
        if (compact.length <= 12 && Regex("""^[A-Za-z]{1,3}[-－]?\d{1,4}$""").matches(compact)) return true
        if (compact.length <= 12 && Regex("""^[A-Za-z]\d{1,4}[-－]\d{1,4}$""").matches(compact)) return true
        if (compact.length <= 12 && Regex("""^教[A-Za-z]?[-－]?\d{1,4}$""").matches(compact)) return true
        return false
    }

    fun parseCell(
        text: String,
        dayOfWeek: Int,
        defaultStartPeriod: Int,
        defaultEndPeriod: Int,
        defaultWeeks: Int,
        allowLooseWeeks: Boolean = false,
    ): List<ParsedCourse> {
        val normalized = normalize(text).trim()
        if (normalized.isEmpty()) return emptyList()
        val defaultWeekSet = (1..defaultWeeks.coerceAtLeast(1)).toSet()
        val segments = splitSegments(normalized)
        val courses = mutableListOf<ParsedCourse>()
        for (segment in segments) {
            parseSegment(
                segment = segment,
                dayOfWeek = dayOfWeek,
                defaultStartPeriod = defaultStartPeriod,
                defaultEndPeriod = defaultEndPeriod,
                defaultWeeks = defaultWeekSet,
                allowLooseWeeks = allowLooseWeeks,
            )?.let { courses += it }
        }
        return courses
    }

    // ---------------------------------------------------------------------
    // Segment splitting
    // ---------------------------------------------------------------------

    private fun splitSegments(text: String): List<String> {
        val blocks = text.split(Regex("""\n[ \t]*\n+""")).map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<String>()
        for (block in blocks) {
            val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val expanded = mutableListOf<String>()
            for (line in lines) {
                if (MULTI_LABEL_BOUNDARY.findAll(line).count() > 1) {
                    expanded += line.split(MULTI_LABEL_BOUNDARY)
                        .map { it.trim() }.filter { it.isNotEmpty() }
                } else {
                    expanded += line
                }
            }
            result += groupLines(expanded)
        }
        return result
    }

    private fun groupLines(lines: List<String>): List<String> {
        if (lines.isEmpty()) return emptyList()
        val groups = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        for ((index, line) in lines.withIndex()) {
            val remaining = lines.subList(index + 1, lines.size)
            if (current.isNotEmpty() && startsCourseNameLabel(line)) {
                groups += current
                current = mutableListOf(line)
                continue
            }
            if (current.isNotEmpty() && shouldStartNewCourse(current, line, remaining)) {
                groups += current
                current = mutableListOf(line)
                continue
            }
            current += line
        }
        if (current.isNotEmpty()) groups += current
        return groups.map { it.joinToString("\n") }
    }

    private fun startsCourseNameLabel(line: String): Boolean =
        Regex("""^(?:课程名称|课程名)(?:\s*[:：]|\s*$)|^课程\s*[:：]""").containsMatchIn(line.trim())

    private fun shouldStartNewCourse(current: List<String>, line: String, remaining: List<String>): Boolean {
        val hasWeek = current.any { WEEK_EXPR.containsMatchIn(it) }
        if (!hasWeek) return false
        val hasTitle = current.any { looksLikeTitleLine(it) }
        if (!hasTitle) return false
        if (remaining.none { WEEK_EXPR.containsMatchIn(it) }) return false
        if (stripWeeks(line).trim().isEmpty()) return false
        if (parseLabelLine(line) != null) return false
        if (parsePeriodsInCell(line) != null) return false
        if (parseDayAnywhere(line) != null) return false
        if (looksLikeLocation(line)) return false
        if (TEACHER_LINE.matches(line.trim())) return false
        if (TIME_RANGE_ONLY.matches(line.trim())) return false
        return looksLikeTitleLine(line)
    }

    private fun looksLikeTitleLine(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return false
        if (parseLabelLine(trimmed) != null) return false
        if (stripWeeks(trimmed).trim(' ', '(', ')', '（', '）', '-', '—', '–', ',', '，', ':', '：').isEmpty()) return false
        if (parsePeriodsInCell(trimmed) != null && stripWeeks(trimmed).length <= 16) return false
        if (parseDayAnywhere(trimmed) != null) return false
        if (looksLikeLocation(trimmed)) return false
        if (TEACHER_LINE.matches(trimmed)) return false
        if (TIME_RANGE_ONLY.matches(trimmed)) return false
        return true
    }

    // ---------------------------------------------------------------------
    // Field parsing
    // ---------------------------------------------------------------------

    private fun parseLabelLine(line: String): Pair<Field, String?>? {
        val trimmed = line.trim()
        val exact = trimmed.trimEnd(':', '：', ' ', '\t')
        EXACT_LABELS[exact]?.let { return it to null }

        INLINE_LABEL.matchEntire(trimmed)?.let { match ->
            val field = EXACT_LABELS[match.groupValues[1]]
            if (field != null) {
                val value = match.groupValues[2].trim()
                return field to value.ifEmpty { null }
            }
        }
        SPACE_LABEL.matchEntire(trimmed)?.let { match ->
            val field = EXACT_LABELS[match.groupValues[1]]
            if (field != null) {
                val value = match.groupValues[2].trim()
                return field to value.ifEmpty { null }
            }
        }
        return null
    }

    private fun parseSegment(
        segment: String,
        dayOfWeek: Int,
        defaultStartPeriod: Int,
        defaultEndPeriod: Int,
        defaultWeeks: Set<Int>,
        allowLooseWeeks: Boolean,
    ): ParsedCourse? {
        val lines = segment.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val parsedWeeks = parseWeeks(segment)
            ?: if (allowLooseWeeks) parseLooseWeeks(segment) else null
        val fields = mutableMapOf<Field, String>()
        var pending: Field? = null
        val remaining = mutableListOf<String>()

        for (line in lines) {
            val labelled = parseLabelLine(line)
            if (labelled != null) {
                val (field, value) = labelled
                if (value.isNullOrBlank()) {
                    pending = field
                } else {
                    fields[field] = value
                    pending = null
                }
                continue
            }
            if (pending != null) {
                fields[pending] = line
                pending = null
                continue
            }
            remaining += line
        }

        var title = fields[Field.NAME]
        var teacher = fields[Field.TEACHER]
        var location = fields[Field.LOCATION]
        var titleCandidate: String? = null

        for (rawLine in remaining) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (parseLooseWeekLine(line) != null) continue
            if (location.isNullOrBlank() || teacher.isNullOrBlank()) {
                val inline = splitInlineFields(line)
                if (inline != null) {
                    if (title.isNullOrBlank()) title = inline.name
                    if (location.isNullOrBlank()) location = inline.location
                    if (teacher.isNullOrBlank()) teacher = inline.teacher
                    continue
                }
            }
            val teacherMatch = if (teacher.isNullOrBlank()) TEACHER_SUFFIX.find(line) else null
            if (teacherMatch != null) {
                teacher = teacherMatch.value.trim()
            }
            var residual = stripWeeks(line)
            if (teacherMatch != null) residual = residual.replace(teacherMatch.value, " ")
            residual = PERIOD_RANGE.replace(residual, " ")
            residual = PERIOD_SINGLE.replace(residual, " ")
            residual = residual.replace(Regex("""\s+"""), " ").trim()
            residual = residual.trim(' ', '-', '—', '–', '(', ')', '（', '）', '/', '|', ',', '，', ';', '；', ':', '：')
            if (residual.isEmpty()) continue
            if (parseDayHeader(residual) != null) continue
            if (TIME_RANGE_ONLY.matches(residual)) continue
            if (TEACHER_LINE.matches(residual)) {
                if (teacher.isNullOrBlank()) teacher = residual
                continue
            }
            if (location.isNullOrBlank() && looksLikeLocation(residual)) {
                location = residual
                continue
            }
            if (title.isNullOrBlank() && titleCandidate == null) {
                titleCandidate = residual
            }
        }

        var rawTitle = title?.takeIf { it.isNotBlank() } ?: titleCandidate ?: return null
        if (location.isNullOrBlank() || teacher.isNullOrBlank()) {
            splitInlineFields(rawTitle)?.let { inline ->
                if (location.isNullOrBlank()) location = inline.location
                if (teacher.isNullOrBlank()) teacher = inline.teacher
                rawTitle = inline.name
            }
        }
        val cleanTitle = cleanTitle(rawTitle) ?: return null

        val warnings = mutableListOf<String>()
        val weeks = if (parsedWeeks != null) {
            parsedWeeks
        } else {
            warnings += WARNING_MISSING_WEEKS
            defaultWeeks
        }

        val explicitPeriods = parsePeriodsInCell(segment)
        val start = explicitPeriods?.first ?: defaultStartPeriod.coerceIn(1, MAX_PERIOD_COUNT)
        val end = explicitPeriods?.second ?: defaultEndPeriod.coerceIn(start, MAX_PERIOD_COUNT)

        return ParsedCourse(
            name = cleanTitle,
            teacher = cleanFieldValue(teacher),
            location = cleanFieldValue(location),
            dayOfWeek = dayOfWeek,
            startPeriod = start,
            endPeriod = maxOf(start, end),
            weeks = weeks,
            colorIndex = autoColorIndex(cleanTitle),
            warnings = warnings.distinct(),
        )
    }

    private fun cleanTitle(raw: String): String? {
        if (raw.isBlank()) return null
        var title = raw
        title = TITLE_LABEL_VALUE.replace(title, "$1")
        title = TEACHER_LABEL_VALUE.replace(title, " ")
        title = LOCATION_LABEL_VALUE.replace(title, " ")
        title = stripWeeks(title)
        title = PERIOD_RANGE.replace(title, " ")
        title = PERIOD_SINGLE.replace(title, " ")
        title = title.replace(Regex("""(?<=[\p{IsHan}])\s+(?=[\p{IsHan}])"""), "")
        title = title.replace(Regex("""\s+"""), " ")
        title = title.trim(' ', ':', '：', '-', '—', '–', '/', '|', ',', '，', ';', '；')
        // Keep meaningful parentheses (e.g. "高等数学A（上）") but drop an empty
        // trailing pair left behind by a separator-heavy export.
        title = title.replace(Regex("""[（(]\s*[)）]$"""), "").trim()
        // 正方教务 appends course-type markers (★讲课 ☆实验 〇课外 ■实践 ◆上机)
        // to the title. They are metadata, not part of the course name.
        title = title.replace(Regex("""[★☆〇■◆]+\s*$"""), "").trim()
        title = title.trim()
        if (title.isEmpty() || title in EXACT_LABELS.keys) return null
        if (title == "课程名称" || title == "课程名") return null
        return title.take(80)
    }

    private fun cleanFieldValue(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var value = raw.replace(Regex("""\s+"""), " ").trim()
        value = TEACHER_LABEL_VALUE.replace(value, "$1")
        value = LOCATION_LABEL_VALUE.replace(value, "$1")
        value = value.trim(' ', ':', '：', '-', '—', '–', '/', '|', ',', '，', ';', '；', '(', ')', '（', '）')
        return value.take(60)
    }

    /**
     * Some 教务 pages (and occasionally OCR) put the name, location, teacher and
     * teaching-class fields into a single unseparated line, for example:
     *
     *   思想政治理论课一★(),，桂林洋[桂]二教402【公共教室】王婧薇2026大数据班;...
     *
     * The normal compact-cell parser expects these to be separate lines. When a
     * room/venue token is present, split the name/location/teacher out so the
     * course name does not swallow all the metadata.
     */
    private fun splitInlineFields(raw: String): InlineFields? {
        val venue = INLINE_LOCATION.find(raw) ?: return null
        val beforeVenue = raw.substring(0, venue.range.first)
        val strongBreak = beforeVenue.indexOfLast { it in "，,；;、|:：/／◇◆丨" }
        val strongStart = strongBreak + 1
        // OCR / grid exports often have no separator between the week field and
        // the campus prefix, e.g. "...12-17周桂林洋[桂]实验102...". Start the
        // location after the last week expression as well as after punctuation.
        val weekStart = WEEK_EXPR.findAll(beforeVenue).lastOrNull()?.let { it.range.last + 1 } ?: 0
        val start = if (maxOf(strongStart, weekStart) > 0) {
            maxOf(strongStart, weekStart)
        } else {
            val whitespace = beforeVenue.indexOfLast { it.isWhitespace() }
            if (whitespace >= 0) whitespace + 1 else return null
        }
        val name = raw.substring(0, start).trim()
        if (name.isBlank()) return null
        val location = raw.substring(start, venue.range.last + 1).trim()
        if (location.isBlank()) return null
        val rest = raw.substring(venue.range.last + 1)
            .trimStart(' ', '，', ',', '；', ';', '、', '|', '/', '／', '◇', '◆', '丨', ':', '：')
        val teacher = teacherFromInlineRest(rest) ?: return null
        if (teacher in NON_TEACHER_WORDS || teacher.contains('班')) return null
        return InlineFields(name, location, teacher)
    }

    private fun teacherFromInlineRest(rest: String): String? {
        val suffix = INLINE_TEACHER_SUFFIX.find(rest)
        if (suffix != null) {
            val after = rest.substring(suffix.range.last + 1)
            // "外语助教11" + "2026大数据班": keep the 1-2 digit staff number,
            // but do not swallow the four-digit class year in "王老师2026...".
            val digits = Regex("""^(\d{1,2})(?=\d{4}(?:\D|$)|(?:\D|$))""")
                .find(after)?.groupValues?.get(1).orEmpty()
            return suffix.value + digits
        }
        return INLINE_TEACHER.find(rest)?.groupValues?.get(1)
    }

    fun dayName(dayOfWeek: Int): String =
        listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
            .getOrElse(dayOfWeek - 1) { "周$dayOfWeek" }
}
