package com.kedao.timetable.parser

import com.kedao.timetable.data.ParsedCourse
import com.kedao.timetable.data.PeriodTime
import kotlin.math.abs

/**
 * Parses course tables (from the in-app education-system browser) and OCR pages
 * (from uploaded timetable images) into a common [ParsedCourse] representation.
 *
 * The algorithms are heuristic by nature: review-before-import is a core part of the
 * product so users can fix weeks or periods that a particular school system / screenshot
 * does not expose in machine-readable form.
 */
object ScheduleParser {
    const val WARNING_NO_TABLE = "当前页面没有识别到课程表。请先登录教务系统并打开「学生课表查询」结果页，再点击识别。"
    const val WARNING_TABLE_NO_HEADER = "找到了表格，但没有识别到“星期一…星期日”表头。请尝试切换到电脑版视图并打开完整的周课表。"
    const val WARNING_TABLE_NO_COURSES = "找到了课表结构，但没有解析出课程。请确认当前页面是完整周课表。"
    const val WARNING_TABLE_PERIOD_FALLBACK = "部分节次未识别到行标签，已按表格行顺序推断，请核对。"
    const val WARNING_OCR_NO_HEADER = "没有识别到“周一…周日”表头。请上传包含完整表头的课表截图。"
    const val WARNING_OCR_NO_AXIS = "没有识别到左侧的节次或时间轴。请上传包含节次/时间的完整课表截图。"
    const val WARNING_OCR_NO_COURSES = "找到了表头，但没有解析出课程。请尝试上传更清晰、完整的课表截图。"
    const val WARNING_OCR_PERIODS_ESTIMATED = "节次由文字在截图中的位置推断，请在导入前核对。"
    const val WARNING_SUMMARY_MISSING_WEEKS = "有 %d 门课程未识别到周次，已按全学期处理，请核对。"

    /**
     * Parse WebView table snapshots. [periodTimes] lets us map time-only left axes
     * (e.g. "08:00-09:35") onto the user's configured periods.
     */
    fun parseTables(
        tables: List<RawTable>,
        defaultWeeks: Int,
        periodTimes: List<PeriodTime> = emptyList(),
    ): ParseResult {
        if (tables.isEmpty()) return ParseResult(warnings = listOf(WARNING_NO_TABLE))
        var best: TableOutcome? = null
        var foundTableWithDays = false
        for (table in tables) {
            val grid = expand(table) ?: continue
            val header = findHeader(grid) ?: continue
            foundTableWithDays = true
            val outcome = parseGrid(grid, header, defaultWeeks, periodTimes) ?: continue
            if (best == null || outcome.courses.size > best.courses.size) {
                best = outcome
            }
        }
        if (!foundTableWithDays) return ParseResult(warnings = listOf(WARNING_TABLE_NO_HEADER))
        if (best == null || best.courses.isEmpty()) {
            return ParseResult(warnings = listOf(WARNING_TABLE_NO_COURSES))
        }
        val merged = mergeCourses(best.courses)
        val warnings = buildList {
            addAll(best.warnings)
            val missingWeeks = merged.count { it.warnings.contains(TextCourseParser.WARNING_MISSING_WEEKS) }
            if (missingWeeks > 0) add(WARNING_SUMMARY_MISSING_WEEKS.format(missingWeeks))
        }.distinct()
        return ParseResult(courses = merged, warnings = warnings)
    }

    // ------------------------------------------------------------------
    // HTML table expansion
    // ------------------------------------------------------------------

    private data class PlacedCell(
        val row: Int,
        val col: Int,
        val rowSpan: Int,
        val colSpan: Int,
        val text: String,
    )

    private data class Grid(
        val rowCount: Int,
        val colCount: Int,
        val placements: List<PlacedCell>,
    )

    private data class TableHeader(
        val row: Int,
        val dayByCol: Map<Int, Int>,
    )

    private data class TableOutcome(
        val courses: List<ParsedCourse>,
        val warnings: List<String>,
    )

    private fun expand(table: RawTable): Grid? {
        if (table.rows.isEmpty()) return null
        val occupied = mutableListOf<MutableList<Boolean>>()
        fun ensure(row: Int, col: Int) {
            while (occupied.size <= row) occupied.add(mutableListOf())
            while (occupied[row].size <= col) occupied[row].add(false)
        }
        val placements = mutableListOf<PlacedCell>()
        table.rows.forEachIndexed { rowIndex, row ->
            var col = 0
            for (cell in row) {
                ensure(rowIndex, col)
                while (occupied[rowIndex][col]) {
                    col++
                    ensure(rowIndex, col)
                }
                val rowSpan = cell.rowSpan.coerceIn(1, 12)
                val colSpan = cell.colSpan.coerceIn(1, 12)
                for (rr in rowIndex until rowIndex + rowSpan) {
                    for (cc in col until col + colSpan) {
                        ensure(rr, cc)
                        occupied[rr][cc] = true
                    }
                }
                placements += PlacedCell(
                    row = rowIndex,
                    col = col,
                    rowSpan = rowSpan,
                    colSpan = colSpan,
                    text = TextCourseParser.normalize(cell.text).trim(),
                )
                col += colSpan
            }
        }
        val rowCount = occupied.size
        val colCount = occupied.maxOfOrNull { it.size } ?: 0
        if (rowCount == 0 || colCount == 0) return null
        return Grid(rowCount, colCount, placements)
    }

    private fun findHeader(grid: Grid): TableHeader? {
        val byRow = grid.placements.groupBy { it.row }
        var best: TableHeader? = null
        var bestScore = 0
        for (row in byRow.keys.sortedDescending()) {
            val map = mutableMapOf<Int, Int>()
            for (cell in byRow[row].orEmpty().sortedBy { it.col }) {
                val day = TextCourseParser.parseDayHeader(cell.text) ?: continue
                for (col in cell.col until minOf(cell.col + cell.colSpan, grid.colCount)) {
                    map.putIfAbsent(col, day)
                }
            }
            val days = map.values.toSet().size
            if (days >= 3) {
                val score = days * 100 + byRow[row].orEmpty().size
                if (score > bestScore) {
                    bestScore = score
                    best = TableHeader(row, map)
                }
            }
        }
        return best
    }

    private fun parseGrid(
        grid: Grid,
        header: TableHeader,
        defaultWeeks: Int,
        periodTimes: List<PeriodTime>,
    ): TableOutcome? {
        val firstDayCol = header.dayByCol.keys.minOrNull() ?: return null
        val bodyStart = header.row + 1
        if (bodyStart >= grid.rowCount) return TableOutcome(emptyList(), listOf(WARNING_TABLE_NO_COURSES))

        val axisCellsByRow = grid.placements
            .filter { it.row >= bodyStart && it.col < firstDayCol && it.col + it.colSpan <= firstDayCol }
            .groupBy { it.row }

        val parsedRanges = mutableMapOf<Int, Pair<Int, Int>>()
        for (row in bodyStart until grid.rowCount) {
            val texts = axisCellsByRow[row].orEmpty().sortedBy { it.col }.map { it.text }
            val range = texts.firstNotNullOfOrNull { axisTextToPeriods(it, periodTimes) }
                ?: texts.takeIf { it.size > 1 }?.joinToString(" ")?.let { axisTextToPeriods(it, periodTimes) }
            if (range != null) parsedRanges[row] = range
        }

        var fallbackUsed = false
        fun rangeForRow(row: Int): Pair<Int, Int>? {
            parsedRanges[row]?.let { return it }
            val sequential = row - bodyStart + 1
            if (sequential in 1..12) {
                fallbackUsed = true
                return sequential to sequential
            }
            return null
        }

        val courses = mutableListOf<ParsedCourse>()
        for (cell in grid.placements) {
            if (cell.row < bodyStart) continue
            val day = cellDay(cell, header.dayByCol, grid.colCount) ?: continue
            val startRange = rangeForRow(cell.row) ?: continue
            val endRowRange = if (cell.rowSpan > 1) rangeForRow(cell.row + cell.rowSpan - 1) else startRange
            val defaultStart = startRange.first
            val defaultEnd = maxOf(startRange.second, endRowRange?.second ?: startRange.second)
            val parsed = TextCourseParser.parseCell(
                text = cell.text,
                dayOfWeek = day,
                defaultStartPeriod = defaultStart,
                defaultEndPeriod = defaultEnd,
                defaultWeeks = defaultWeeks,
            )
            courses += parsed
        }

        val warnings = mutableListOf<String>()
        if (fallbackUsed && parsedRanges.isNotEmpty()) warnings += WARNING_TABLE_PERIOD_FALLBACK
        // With no parsed axis labels the sequential mapping is the normal fallback for
        // simple tables; only warn when the table is taller than a normal day.
        if (parsedRanges.isEmpty() && grid.rowCount - bodyStart > 12) warnings += WARNING_TABLE_PERIOD_FALLBACK
        return TableOutcome(courses, warnings)
    }

    private fun cellDay(cell: PlacedCell, dayByCol: Map<Int, Int>, colCount: Int): Int? {
        // A normal course sits inside one weekday column. A cell that spans
        // several weekday columns is a footer/legend row (e.g. 正方教务's
        // "其它课程" line), not a timetable entry.
        val days = (cell.col until minOf(cell.col + cell.colSpan, colCount))
            .mapNotNull { dayByCol[it] }
            .distinct()
        return days.singleOrNull()
    }

    private fun axisTextToPeriods(text: String, periodTimes: List<PeriodTime>): Pair<Int, Int>? {
        if (text.isBlank()) return null
        TextCourseParser.parsePeriodAxisLabel(text)?.let { return it }
        if (periodTimes.isNotEmpty()) {
            TextCourseParser.parseTimeRangeToPeriods(text, periodTimes)?.let { return it }
        }
        return null
    }

    // ------------------------------------------------------------------
    // Shared result helpers
    // ------------------------------------------------------------------

    internal fun mergeCourses(input: List<ParsedCourse>): List<ParsedCourse> {
        val merged = LinkedHashMap<String, ParsedCourse>()
        for (course in input) {
            if (course.name.isBlank() || course.dayOfWeek !in 1..7 || course.weeks.isEmpty()) continue
            val key = listOf(
                course.name.trim(),
                course.teacher.trim(),
                course.location.trim(),
                course.dayOfWeek.toString(),
                course.startPeriod.toString(),
                course.endPeriod.toString(),
            ).joinToString("|")
            val existing = merged[key]
            if (existing == null) {
                merged[key] = course.copy(weeks = course.weeks.toSortedSet(), warnings = course.warnings.distinct())
            } else {
                merged[key] = existing.copy(
                    weeks = (existing.weeks + course.weeks).toSortedSet(),
                    warnings = (existing.warnings + course.warnings).distinct(),
                )
            }
        }
        return merged.values.sortedWith(
            compareBy<ParsedCourse> { it.dayOfWeek }
                .thenBy { it.startPeriod }
                .thenBy { it.endPeriod }
                .thenBy { it.name }
        )
    }

    // ------------------------------------------------------------------
    // OCR parsing
    // ------------------------------------------------------------------

    private data class AxisEntry(
        val startPeriod: Int,
        val endPeriod: Int,
        val centerY: Float,
    )

    private data class DayHeaderToken(
        val day: Int,
        val centerX: Float,
        val centerY: Float,
        val top: Float,
        val bottom: Float,
        val height: Float,
    )

    private data class DayColumn(
        val day: Int,
        val centerX: Float,
        val left: Float,
        val right: Float,
    )

    private val DAY_TOKEN = Regex("""(?:星期|周|礼拜)\s*([一二三四五六日天])""")

    fun parseOcr(
        page: OcrPage,
        defaultWeeks: Int,
        periodTimes: List<PeriodTime> = emptyList(),
    ): ParseResult {
        if (page.lines.isEmpty()) return ParseResult(warnings = listOf(WARNING_OCR_NO_HEADER))

        val tokens = ocrDayTokens(page)
        val header = chooseHeaderTokens(tokens) ?: return ParseResult(warnings = listOf(WARNING_OCR_NO_HEADER))
        val headerBottom = header.maxOf { it.bottom }
        val columns = buildDayColumns(header) ?: return ParseResult(warnings = listOf(WARNING_OCR_NO_HEADER))
        val firstLeft = columns.first().left
        val lastRight = columns.last().right

        // ---- left period axis ----
        // A period label and its time range are often two separate OCR lines in the
        // same visual row ("第1-2节" + "08:00-09:35"). Group candidate lines by their
        // vertical gap so they become one axis entry instead of two.
        data class AxisCandidate(val line: OcrLine, val range: Pair<Int, Int>)
        val axisCandidates: List<AxisCandidate> = page.lines
            .filter { it.centerY > headerBottom + 2f && it.left < firstLeft }
            .mapNotNull { line ->
                val range = TextCourseParser.parsePeriodAxisLabel(line.text)
                    ?: if (periodTimes.isNotEmpty()) TextCourseParser.parseTimeRangeToPeriods(line.text, periodTimes) else null
                range?.let { AxisCandidate(line, it) }
            }
            .sortedBy { it.line.top }
        if (axisCandidates.isEmpty()) return ParseResult(warnings = listOf(WARNING_OCR_NO_AXIS))
        val axisHeight = median(axisCandidates.map { it.line.height })
        val axisGapTolerance = (axisHeight * 0.65f).coerceAtLeast(8f)
        val axisGroups = mutableListOf<MutableList<AxisCandidate>>()
        for (candidate in axisCandidates) {
            val current = axisGroups.lastOrNull()
            if (current != null && candidate.line.top - current.maxOf { it.line.bottom } <= axisGapTolerance) {
                current += candidate
            } else {
                axisGroups += mutableListOf(candidate)
            }
        }
        val mergedAxis = axisGroups.map { group ->
            val widest = group.maxByOrNull { it.range.second - it.range.first }?.range
                ?: group.first().range
            AxisEntry(
                startPeriod = widest.first,
                endPeriod = widest.second,
                centerY = (group.minOf { it.line.top } + group.maxOf { it.line.bottom }) / 2f,
            )
        }.sortedBy { it.centerY }
        if (mergedAxis.size < 2) return ParseResult(warnings = listOf(WARNING_OCR_NO_AXIS))

        val sortedAxis = mergedAxis.sortedBy { it.centerY }
        val spacing = median(sortedAxis.zipWithNext { a, b -> (b.centerY - a.centerY).coerceAtLeast(1f) })
        val tableBottom = sortedAxis.last().centerY + spacing * 0.75f
        val tableTop = headerBottom + 2f

        // ---- body lines grouped by day column ----
        val bodyLines = page.lines.filter { line ->
            line.centerY > tableTop && line.centerY < tableBottom &&
                line.centerX >= firstLeft && line.centerX <= lastRight &&
                TextCourseParser.parseDayHeader(line.text) == null
        }
        if (bodyLines.isEmpty()) return ParseResult(warnings = listOf(WARNING_OCR_NO_COURSES))

        val lineHeights = bodyLines.map { it.height }.sorted()
        val medianHeight = median(lineHeights)
        val groupGap = (medianHeight * 1.35f).coerceAtLeast(14f)
        val axisHasSinglePeriodRows = sortedAxis.any { it.startPeriod == it.endPeriod }

        val courses = mutableListOf<ParsedCourse>()
        for (column in columns) {
            val columnLines = bodyLines
                .filter { it.centerX in column.left..column.right }
                .sortedBy { it.top }
            if (columnLines.isEmpty()) continue
            val groups = mutableListOf<MutableList<OcrLine>>()
            var current = mutableListOf<OcrLine>()
            var previousBottom = Float.NaN
            for (line in columnLines) {
                val gap = if (previousBottom.isNaN()) 0f else line.top - previousBottom
                if (current.isNotEmpty() && gap > groupGap) {
                    groups += current
                    current = mutableListOf()
                }
                current += line
                previousBottom = maxOf(previousBottom.takeIf { !it.isNaN() } ?: line.bottom, line.bottom)
            }
            if (current.isNotEmpty()) groups += current

            for (group in groups) {
                val top = group.minOf { it.top }
                val bottom = group.maxOf { it.bottom }
                val center = (top + bottom) / 2f
                val overlapping = sortedAxis.filter { it.centerY in top..bottom }
                val startPeriod: Int
                val endPeriod: Int
                if (overlapping.isNotEmpty()) {
                    startPeriod = overlapping.minOf { it.startPeriod }
                    endPeriod = overlapping.maxOf { it.endPeriod }
                } else {
                    val nearest = sortedAxis.minByOrNull { abs(it.centerY - center) } ?: continue
                    startPeriod = nearest.startPeriod
                    endPeriod = nearest.endPeriod
                }
                val text = group.joinToString("\n") { it.text }
                courses += TextCourseParser.parseCell(
                    text = text,
                    dayOfWeek = column.day,
                    defaultStartPeriod = startPeriod,
                    defaultEndPeriod = endPeriod,
                    defaultWeeks = defaultWeeks,
                    allowLooseWeeks = true,
                )
            }
        }

        if (courses.isEmpty()) return ParseResult(warnings = listOf(WARNING_OCR_NO_COURSES))
        val merged = mergeCourses(courses)
        val warnings = buildList {
            if (axisHasSinglePeriodRows) add(WARNING_OCR_PERIODS_ESTIMATED)
            val missing = merged.count { it.warnings.contains(TextCourseParser.WARNING_MISSING_WEEKS) }
            if (missing > 0) add(WARNING_SUMMARY_MISSING_WEEKS.format(missing))
        }.distinct()
        return ParseResult(merged, warnings)
    }

    private fun ocrDayTokens(page: OcrPage): List<DayHeaderToken> {
        fun tokenize(boxes: List<OcrBox>): List<DayHeaderToken> {
            val result = mutableListOf<DayHeaderToken>()
            for (box in boxes) {
                val matches = DAY_TOKEN.findAll(box.text).toList()
                if (matches.isEmpty()) continue
                val textLength = box.text.length.coerceAtLeast(1)
                for (match in matches) {
                    val day = dayNumber(match.groupValues[1]) ?: continue
                    val centerFraction = (match.range.first + match.range.last + 1) / 2f / textLength
                    val x = box.left + box.width * centerFraction
                    result += DayHeaderToken(day, x, box.centerY, box.top, box.bottom, box.height)
                }
            }
            return result
        }
        val fromElements = tokenize(page.elements)
        if (fromElements.map { it.day }.distinct().size >= 3) return fromElements
        return tokenize(page.lines.map { it.toBox() })
    }

    private fun dayNumber(char: String): Int? = when (char) {
        "一" -> 1
        "二" -> 2
        "三" -> 3
        "四" -> 4
        "五" -> 5
        "六" -> 6
        "日", "天" -> 7
        else -> null
    }

    private fun chooseHeaderTokens(tokens: List<DayHeaderToken>): List<DayHeaderToken>? {
        if (tokens.isEmpty()) return null
        val medianHeight = median(tokens.map { it.height }.sorted())
        val tolerance = (medianHeight * 0.65f).coerceAtLeast(6f)
        data class Cluster(val tokens: MutableList<DayHeaderToken> = mutableListOf()) {
            val meanY: Float get() = tokens.map { it.centerY }.average().toFloat()
        }
        val clusters = mutableListOf<Cluster>()
        for (token in tokens.sortedBy { it.centerY }) {
            val cluster = clusters.firstOrNull { abs(it.meanY - token.centerY) <= tolerance }
            if (cluster != null) {
                cluster.tokens.add(token)
            } else {
                val newCluster = Cluster()
                newCluster.tokens.add(token)
                clusters += newCluster
            }
        }
        val best = clusters
            .filter { cluster -> cluster.tokens.map { it.day }.distinct().size >= 3 }
            .maxWithOrNull(
                compareBy<Cluster> { it.tokens.map { token -> token.day }.distinct().size }
                    .thenByDescending { it.meanY }
            ) ?: return null
        val chosen = best.tokens
            .groupBy { it.day }
            .mapNotNull { (day, list) ->
                val y = best.meanY
                list.minByOrNull { abs(it.centerY - y) }?.copy(day = day)
            }
            .sortedBy { it.centerX }
        return chosen.takeIf { it.size >= 3 }
    }

    private fun buildDayColumns(tokens: List<DayHeaderToken>): List<DayColumn>? {
        if (tokens.size < 3) return null
        val centers = tokens.map { it.centerX }
        val gaps = centers.zipWithNext { a, b -> (b - a).coerceAtLeast(1f) }
        val mid = median(gaps)
        val boundaries = mutableListOf<Float>()
        boundaries += centers.first() - mid * 0.5f
        for (index in 0 until centers.size - 1) {
            boundaries += (centers[index] + centers[index + 1]) / 2f
        }
        boundaries += centers.last() + mid * 0.5f
        return tokens.mapIndexed { index, token ->
            DayColumn(
                day = token.day,
                centerX = token.centerX,
                left = boundaries[index],
                right = boundaries[index + 1],
            )
        }
    }

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
    }
}
