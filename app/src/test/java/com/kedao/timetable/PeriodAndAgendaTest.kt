package com.kedao.timetable

import com.kedao.timetable.data.AgendaEvent
import com.kedao.timetable.data.CourseDraft
import com.kedao.timetable.data.DEFAULT_PERIOD_COUNT
import com.kedao.timetable.data.MAX_PERIOD_COUNT
import com.kedao.timetable.data.defaultPeriods
import com.kedao.timetable.data.isValid
import com.kedao.timetable.data.legacyDefaultPeriods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class PeriodAndAgendaTest {
    @Test
    fun `default schedule matches the eleven period template`() {
        val periods = defaultPeriods()
        assertEquals(DEFAULT_PERIOD_COUNT, periods.size)
        assertEquals(11, periods.size)
        assertEquals(LocalTime.of(8, 0), periods.first().start)
        assertEquals(LocalTime.of(8, 45), periods.first().end)
        assertEquals(LocalTime.of(14, 30), periods[4].start)
        assertEquals(LocalTime.of(15, 15), periods[4].end)
        assertEquals(LocalTime.of(19, 30), periods[8].start)
        assertEquals(LocalTime.of(21, 55), periods.last().end)
    }

    @Test
    fun `period count can extend up to the maximum`() {
        val twelve = defaultPeriods(MAX_PERIOD_COUNT)
        assertEquals(MAX_PERIOD_COUNT, twelve.size)
        assertEquals(LocalTime.of(22, 0), twelve.last().start)
        assertEquals(LocalTime.of(22, 45), twelve.last().end)
        assertEquals(legacyDefaultPeriods().size, MAX_PERIOD_COUNT)
    }

    @Test
    fun `course validity follows the configured period count`() {
        val draft = CourseDraft(
            name = "高等数学A",
            dayOfWeek = 1,
            startPeriod = 10,
            endPeriod = 12,
            weeks = setOf(1),
        )
        assertTrue(draft.isValid(MAX_PERIOD_COUNT))
        assertFalse(draft.isValid(11))
        assertFalse(draft.copy(endPeriod = 13).isValid(MAX_PERIOD_COUNT))
    }

    @Test
    fun `manual agenda event requires a title and a positive interval`() {
        val valid = AgendaEvent(
            title = "小组讨论",
            date = LocalDate.of(2026, 12, 15),
            start = LocalTime.of(14, 0),
            end = LocalTime.of(15, 0),
        )
        assertTrue(valid.isValid())
        assertFalse(valid.copy(title = "  ").isValid())
        assertFalse(valid.copy(end = LocalTime.of(14, 0)).isValid())
    }
}
