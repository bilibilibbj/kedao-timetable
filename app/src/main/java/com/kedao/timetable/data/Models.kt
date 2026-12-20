package com.kedao.timetable.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.UUID

const val COURSE_COLOR_COUNT = 8
const val MAX_PERIOD_COUNT = 12
const val DEFAULT_PERIOD_COUNT = 11

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Page shown when the app is launched normally (notification taps still open Today). */
enum class StartupTab { TIMETABLE, TODAY }

data class PeriodTime(
    val start: LocalTime,
    val end: LocalTime,
) {
    val startLabel: String get() = start.format(CLOCK_FORMAT)
    val endLabel: String get() = end.format(CLOCK_FORMAT)
}

val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * The 课岛 timetable template matches the schedule used by the user's school:
 * 08:00 start, four morning periods, four afternoon periods and three evening periods.
 * A 12th slot is available when the user raises the total period count.
 */
fun defaultPeriods(count: Int = DEFAULT_PERIOD_COUNT): List<PeriodTime> =
    periodTemplate.take(count.coerceIn(1, MAX_PERIOD_COUNT))

private val periodTemplate: List<PeriodTime> = listOf(
    period("08:00", "08:45"),
    period("08:55", "09:40"),
    period("10:00", "10:45"),
    period("10:55", "11:40"),
    period("14:30", "15:15"),
    period("15:25", "16:10"),
    period("16:25", "17:10"),
    period("17:20", "18:05"),
    period("19:30", "20:15"),
    period("20:20", "21:05"),
    period("21:10", "21:55"),
    period("22:00", "22:45"),
)

/**
 * The 12-period template used by versions 1.0.x/1.1.x. It is kept only to migrate
 * untouched old installations to the new 11-period schedule; custom periods are preserved.
 */
fun legacyDefaultPeriods(): List<PeriodTime> = listOf(
    period("08:00", "08:45"),
    period("08:50", "09:35"),
    period("09:55", "10:40"),
    period("10:45", "11:30"),
    period("14:00", "14:45"),
    period("14:50", "15:35"),
    period("15:55", "16:40"),
    period("16:45", "17:30"),
    period("19:00", "19:45"),
    period("19:50", "20:35"),
    period("20:45", "21:30"),
    period("21:35", "22:20"),
)

private fun period(start: String, end: String) =
    PeriodTime(LocalTime.parse(start, CLOCK_FORMAT), LocalTime.parse(end, CLOCK_FORMAT))

fun defaultSemesterStart(today: LocalDate = LocalDate.now()): LocalDate =
    today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

data class Course(
    val id: String,
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: Set<Int>,
    val colorIndex: Int = 0,
    val note: String = "",
    /** Exam schedule; ISO yyyy-MM-dd / HH:mm strings, blank when not arranged. */
    val examDate: String = "",
    val examStart: String = "",
    val examEnd: String = "",
    val examLocation: String = "",
)

/** A manual, non-course schedule entry shown in the 今日 module. */
data class AgendaEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,
    val location: String = "",
    val note: String = "",
    val colorIndex: Int = 0,
) {
    val startLabel: String get() = start.format(CLOCK_FORMAT)
    val endLabel: String get() = end.format(CLOCK_FORMAT)
}

data class AppSettings(
    val semesterStart: LocalDate = defaultSemesterStart(),
    val totalWeeks: Int = 20,
    val showWeekend: Boolean = true,
    val dynamicColor: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val startupTab: StartupTab = StartupTab.TIMETABLE,
    /** Optional per-device override for the primary GitCode update source ("owner/repo"). */
    val gitcodeRepo: String = "",
    /** Optional per-device override for the fallback GitHub Releases update source ("owner/repo"). */
    val githubRepo: String = "",
    /** Epoch day of the last automatic foreground update check; 0 = never checked. */
    val lastUpdateCheckDay: Long = 0L,
    val remindersEnabled: Boolean = true,
    val reminderMinutes: Int = 15,
    /** Android 16+ Live Updates (promoted ongoing notifications); ignored on older systems. */
    val liveUpdatesEnabled: Boolean = true,
    /** Optional daytime foreground guard for reminders on aggressive OEM ROMs. */
    val backgroundGuardEnabled: Boolean = false,
    val periods: List<PeriodTime> = defaultPeriods(),
    val lastEduUrl: String = "",
    /** Optional OpenAI-compatible vision endpoint used by AI image recognition. */
    val aiBaseUrl: String = "",
    val aiModel: String = "",
    val aiApiKey: String = "",
)

data class TimetableSnapshot(
    val courses: List<Course> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val events: List<AgendaEvent> = emptyList(),
)

/** Editable form state shared by add/edit/candidate-edit screens. */
data class CourseDraft(
    val id: String? = null,
    val name: String = "",
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int = 1,
    val startPeriod: Int = 1,
    val endPeriod: Int = 2,
    val weeks: Set<Int> = emptySet(),
    val colorIndex: Int = 0,
    val note: String = "",
    val examDate: String = "",
    val examStart: String = "",
    val examEnd: String = "",
    val examLocation: String = "",
)

data class ParsedCourse(
    val name: String,
    val teacher: String = "",
    val location: String = "",
    val dayOfWeek: Int,
    val startPeriod: Int,
    val endPeriod: Int,
    val weeks: Set<Int>,
    val colorIndex: Int = autoColorIndex(name),
    val note: String = "",
    val warnings: List<String> = emptyList(),
)

fun autoColorIndex(name: String): Int = (name.hashCode() and Int.MAX_VALUE) % COURSE_COLOR_COUNT

fun Course.toDraft() = CourseDraft(
    id = id,
    name = name,
    teacher = teacher,
    location = location,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    weeks = weeks,
    colorIndex = colorIndex,
    note = note,
    examDate = examDate,
    examStart = examStart,
    examEnd = examEnd,
    examLocation = examLocation,
)

fun CourseDraft.toCourse(): Course = Course(
    id = id ?: UUID.randomUUID().toString(),
    name = name.trim(),
    teacher = teacher.trim(),
    location = location.trim(),
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    weeks = weeks.toSortedSet(),
    colorIndex = colorIndex,
    note = note.trim(),
    examDate = examDate,
    examStart = examStart,
    examEnd = examEnd,
    examLocation = examLocation.trim(),
)

fun ParsedCourse.toDraft() = CourseDraft(
    id = null,
    name = name,
    teacher = teacher,
    location = location,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    weeks = weeks,
    colorIndex = colorIndex,
    note = note,
)

fun ParsedCourse.toCourse(): Course = Course(
    id = UUID.randomUUID().toString(),
    name = name.trim(),
    teacher = teacher.trim(),
    location = location.trim(),
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    weeks = weeks.toSortedSet(),
    colorIndex = colorIndex,
    note = note.trim(),
)

fun CourseDraft.isValid(maxPeriodCount: Int = MAX_PERIOD_COUNT): Boolean =
    name.isNotBlank() && weeks.isNotEmpty() && startPeriod in 1..maxPeriodCount &&
        endPeriod in startPeriod..maxPeriodCount && dayOfWeek in 1..7

fun AgendaEvent.isValid(): Boolean =
    title.isNotBlank() && end > start
