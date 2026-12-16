package com.kedao.timetable.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

data class CourseSession(
    val course: Course,
    val date: LocalDate,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val startMillis: Long,
    val endMillis: Long,
)

object ScheduleLogic {
    private val shortWeekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val longWeekdays = listOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")
    private val monthDayFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    private val fullDateFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)

    fun rawWeekNumber(semesterStart: LocalDate, date: LocalDate): Int {
        val days = ChronoUnit.DAYS.between(semesterStart, date).toInt()
        return Math.floorDiv(days, 7) + 1
    }

    fun currentWeek(semesterStart: LocalDate, totalWeeks: Int, date: LocalDate): Int =
        rawWeekNumber(semesterStart, date).coerceIn(1, totalWeeks.coerceAtLeast(1))

    fun isInSemester(semesterStart: LocalDate, totalWeeks: Int, date: LocalDate): Boolean =
        rawWeekNumber(semesterStart, date) in 1..totalWeeks

    fun weekStart(semesterStart: LocalDate, week: Int): LocalDate =
        semesterStart.plusWeeks((week - 1).toLong())

    fun dateFor(semesterStart: LocalDate, week: Int, dayOfWeek: Int): LocalDate =
        weekStart(semesterStart, week).plusDays((dayOfWeek - 1).toLong())

    fun termLabel(semesterStart: LocalDate): String =
        if (semesterStart.monthValue >= 7) {
            "${semesterStart.year} 秋季学期"
        } else {
            "${semesterStart.year} 春季学期"
        }

    fun weekdayShort(dayOfWeek: Int): String = shortWeekdays.getOrElse(dayOfWeek - 1) { "周$dayOfWeek" }

    fun weekdayLong(dayOfWeek: Int): String = longWeekdays.getOrElse(dayOfWeek - 1) { "星期$dayOfWeek" }

    fun weekdayShort(date: LocalDate): String = shortWeekdays[date.dayOfWeek.value - 1]

    fun formatMonthDay(date: LocalDate): String = date.format(monthDayFormatter)

    fun formatFullDate(date: LocalDate): String = date.format(fullDateFormatter)

    fun formatWeekRange(monday: LocalDate): String {
        val sunday = monday.plusDays(6)
        return if (monday.month == sunday.month && monday.year == sunday.year) {
            "${formatMonthDay(monday)} - ${sunday.dayOfMonth}日"
        } else {
            "${formatMonthDay(monday)} - ${formatMonthDay(sunday)}"
        }
    }

    fun periodRangeLabel(periods: List<PeriodTime>, startPeriod: Int, endPeriod: Int): String {
        val start = periods.getOrNull(startPeriod - 1)?.startLabel ?: return "第${startPeriod}-${endPeriod}节"
        val end = periods.getOrNull(endPeriod - 1)?.endLabel ?: return "第${startPeriod}-${endPeriod}节"
        return "$start - $end"
    }

    fun periodLabel(startPeriod: Int, endPeriod: Int): String =
        if (startPeriod == endPeriod) "第${startPeriod}节" else "第${startPeriod}-${endPeriod}节"

    /**
     * Human readable week list. Detects full odd/even week patterns so a course
     * that only meets in odd weeks reads "1-16周 · 单周" instead of listing every week.
     */
    fun formatWeeks(weeks: Set<Int>): String {
        if (weeks.isEmpty()) return "未设置周次"
        val sorted = weeks.sorted()
        val first = sorted.first()
        val last = sorted.last()
        if (sorted.size > 1 && sorted == (first..last step 2).toList() && first % 2 == last % 2) {
            val parity = if (first % 2 == 1) "单周" else "双周"
            return "$first-${last}周 · $parity"
        }
        if (sorted == (first..last).toList()) {
            return if (first == last) "${first}周" else "$first-${last}周"
        }
        val runs = mutableListOf<Pair<Int, Int>>()
        var runStart = sorted.first()
        var previous = sorted.first()
        for (week in sorted.drop(1)) {
            if (week == previous + 1) {
                previous = week
            } else {
                runs += runStart to previous
                runStart = week
                previous = week
            }
        }
        runs += runStart to previous
        val rendered = runs.joinToString(", ") { (a, b) -> if (a == b) "$a" else "$a-$b" }
        return "${rendered}周"
    }

    fun sessionsForDate(
        courses: List<Course>,
        date: LocalDate,
        periods: List<PeriodTime>,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<CourseSession> {
        val day = date.dayOfWeek.value
        return courses.asSequence()
            .filter { it.dayOfWeek == day }
            .mapNotNull { course ->
                val start = periods.getOrNull(course.startPeriod - 1) ?: return@mapNotNull null
                val end = periods.getOrNull(course.endPeriod - 1) ?: return@mapNotNull null
                val startDateTime = LocalDateTime.of(date, start.start)
                val endDateTime = LocalDateTime.of(date, end.end)
                CourseSession(
                    course = course,
                    date = date,
                    start = startDateTime,
                    end = endDateTime,
                    startMillis = startDateTime.atZone(zone).toInstant().toEpochMilli(),
                    endMillis = endDateTime.atZone(zone).toInstant().toEpochMilli(),
                )
            }
            .sortedWith(compareBy<CourseSession> { it.course.startPeriod }.thenBy { it.course.name })
            .toList()
    }

    /**
     * Sessions for a date using the semester configuration. This is the entry point used
     * by the UI and reminder scheduler.
     */
    fun sessionsOn(
        courses: List<Course>,
        settings: AppSettings,
        date: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<CourseSession> {
        val week = rawWeekNumber(settings.semesterStart, date)
        if (week !in 1..settings.totalWeeks) return emptyList()
        return sessionsForDate(courses, date, settings.periods, zone)
            .filter { week in it.course.weeks }
    }

    fun sessionsBetween(
        courses: List<Course>,
        settings: AppSettings,
        fromDate: LocalDate,
        days: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<CourseSession> {
        val result = ArrayList<CourseSession>()
        for (offset in 0 until days) {
            result += sessionsOn(courses, settings, fromDate.plusDays(offset.toLong()), zone)
        }
        return result
    }

    fun localDateTime(date: LocalDate, time: java.time.LocalTime): LocalDateTime =
        LocalDateTime.of(date, time)

    fun instantMillis(date: LocalDate, time: java.time.LocalTime, zone: ZoneId = ZoneId.systemDefault()): Long =
        LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()

    fun millisToLocalDateTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDateTime()

    fun progress(nowMillis: Long, startMillis: Long, endMillis: Long): Float {
        if (endMillis <= startMillis) return 1f
        return ((nowMillis - startMillis).toFloat() / (endMillis - startMillis).toFloat()).coerceIn(0f, 1f)
    }

    fun humanCountdown(targetMillis: Long, nowMillis: Long): String {
        val delta = targetMillis - nowMillis
        if (delta <= 0) return "马上开始"
        val minutes = (delta + 59_999) / 60_000
        return when {
            minutes < 1 -> "不到 1 分钟"
            minutes < 60 -> "$minutes 分钟"
            minutes % 60 == 0L -> "${minutes / 60} 小时"
            else -> "${minutes / 60} 小时 ${minutes % 60} 分钟"
        }
    }

    fun semesterWeekLabel(settings: AppSettings, today: LocalDate): String {
        val raw = rawWeekNumber(settings.semesterStart, today)
        return when {
            raw < 1 -> "未开学"
            raw > settings.totalWeeks -> "假期中"
            else -> "第 $raw 周"
        }
    }

    fun minuteOfDayLabel(minutes: Int): String = String.format(Locale.CHINA, "%02d:%02d", minutes / 60, minutes % 60)

    fun durationMinutes(millis: Long): Long = abs(millis) / 60_000
}
