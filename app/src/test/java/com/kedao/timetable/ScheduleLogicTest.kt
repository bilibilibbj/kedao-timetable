package com.kedao.timetable

import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.data.Course
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.defaultPeriods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ScheduleLogicTest {
    private val start = LocalDate.of(2026, 9, 7)

    @Test
    fun `week number follows monday based semester`() {
        assertEquals(1, ScheduleLogic.rawWeekNumber(start, LocalDate.of(2026, 9, 7)))
        assertEquals(1, ScheduleLogic.rawWeekNumber(start, LocalDate.of(2026, 9, 13)))
        assertEquals(2, ScheduleLogic.rawWeekNumber(start, LocalDate.of(2026, 9, 14)))
        assertEquals(15, ScheduleLogic.currentWeek(start, 20, LocalDate.of(2026, 12, 15)))
        assertEquals(20, ScheduleLogic.currentWeek(start, 20, LocalDate.of(2027, 3, 1)))
        assertEquals(1, ScheduleLogic.currentWeek(start, 20, LocalDate.of(2026, 8, 1)))
    }

    @Test
    fun `term and week ranges`() {
        assertEquals("2026 秋季学期", ScheduleLogic.termLabel(start))
        assertEquals("2027 春季学期", ScheduleLogic.termLabel(LocalDate.of(2027, 2, 22)))
        assertEquals("12月14日 - 20日", ScheduleLogic.formatWeekRange(LocalDate.of(2026, 12, 14)))
        assertEquals("12月28日 - 1月3日", ScheduleLogic.formatWeekRange(LocalDate.of(2026, 12, 28)))
        assertEquals(LocalDate.of(2026, 12, 15), ScheduleLogic.dateFor(start, 15, 2))
    }

    @Test
    fun `week summary detects ranges parity and gaps`() {
        assertEquals("1-16周", ScheduleLogic.formatWeeks((1..16).toSet()))
        assertEquals("1-15周 · 单周", ScheduleLogic.formatWeeks((1..15 step 2).toSet()))
        assertEquals("2-16周 · 双周", ScheduleLogic.formatWeeks((2..16 step 2).toSet()))
        assertEquals("1-3, 5, 7周", ScheduleLogic.formatWeeks(setOf(1, 2, 3, 5, 7)))
        assertEquals("5周", ScheduleLogic.formatWeeks(setOf(5)))
        assertEquals("未设置周次", ScheduleLogic.formatWeeks(emptySet()))
    }

    @Test
    fun `sessions respect explicit weeks and period times`() {
        val course = Course(
            id = "c1", name = "高等数学", teacher = "张明", location = "教A-101",
            dayOfWeek = 2, startPeriod = 3, endPeriod = 4, weeks = setOf(15), colorIndex = 0,
        )
        val settings = AppSettings(
            semesterStart = start,
            totalWeeks = 20,
            periods = defaultPeriods(),
        )
        val active = ScheduleLogic.sessionsOn(listOf(course), settings, LocalDate.of(2026, 12, 15))
        assertEquals(1, active.size)
        assertEquals("10:00", active.first().start.toLocalTime().toString().take(5))
        assertEquals("11:40", active.first().end.toLocalTime().toString().take(5))
        assertTrue(ScheduleLogic.sessionsOn(listOf(course), settings, LocalDate.of(2026, 12, 8)).isEmpty())
        // Outside the configured 20-week semester the same week number must not produce classes.
        assertTrue(
            ScheduleLogic.sessionsOn(
                listOf(course.copy(weeks = setOf(21))),
                settings,
                LocalDate.of(2027, 2, 2),
            ).isEmpty()
        )
    }

    @Test
    fun `semester boundaries are reported`() {
        val settings = AppSettings(semesterStart = start, totalWeeks = 20)
        assertFalse(ScheduleLogic.isInSemester(start, 20, LocalDate.of(2026, 9, 6)))
        assertTrue(ScheduleLogic.isInSemester(start, 20, LocalDate.of(2026, 9, 7)))
        assertTrue(ScheduleLogic.isInSemester(start, 20, LocalDate.of(2027, 1, 24)))
        assertFalse(ScheduleLogic.isInSemester(start, 20, LocalDate.of(2027, 1, 25)))
    }
}
