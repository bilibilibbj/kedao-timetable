package com.kedao.timetable

import com.kedao.timetable.data.AgendaEvent
import com.kedao.timetable.notify.AgendaReminderPlanner
import com.kedao.timetable.notify.ReminderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class AgendaReminderPlannerTest {
    private val zone = ZoneOffset.UTC
    private val date = LocalDate.of(2026, 12, 16)
    private val event = AgendaEvent(
        id = "event-1",
        title = "小组讨论",
        date = date,
        start = LocalTime.of(16, 0),
        end = LocalTime.of(17, 0),
    )

    private fun at(hour: Int, minute: Int): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun schedulesLeadStartAndEndWhenBeforeLeadWindow() {
        val triggers = AgendaReminderPlanner.triggersFor(event, 15, at(15, 30), zone)
        assertEquals(
            listOf(ReminderType.LEAD, ReminderType.START, ReminderType.END),
            triggers.map { it.type },
        )
        assertEquals(at(15, 45), triggers[0].triggerAt)
        assertEquals(at(16, 0), triggers[1].triggerAt)
        assertEquals(at(17, 0), triggers[2].triggerAt)
    }

    @Test
    fun skipsLeadWhenAlreadyInsideLeadWindow() {
        val triggers = AgendaReminderPlanner.triggersFor(event, 15, at(15, 50), zone)
        assertEquals(listOf(ReminderType.START, ReminderType.END), triggers.map { it.type })
        assertEquals(at(16, 0), triggers[0].triggerAt)
    }

    @Test
    fun onlySchedulesEndDuringEvent() {
        val triggers = AgendaReminderPlanner.triggersFor(event, 15, at(16, 30), zone)
        assertEquals(listOf(ReminderType.END), triggers.map { it.type })
        assertEquals(at(17, 0), triggers[0].triggerAt)
    }

    @Test
    fun schedulesNothingAfterEventEnds() {
        assertTrue(AgendaReminderPlanner.triggersFor(event, 15, at(17, 0), zone).isEmpty())
        assertTrue(AgendaReminderPlanner.triggersFor(event, 15, at(17, 1), zone).isEmpty())
    }

    @Test
    fun customLeadMinutesAreRespected() {
        val triggers = AgendaReminderPlanner.triggersFor(event, 30, at(15, 29), zone)
        assertEquals(ReminderType.LEAD, triggers.first().type)
        assertEquals(at(15, 30), triggers.first().triggerAt)
    }
}
