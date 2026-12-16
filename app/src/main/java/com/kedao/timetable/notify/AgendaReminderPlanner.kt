package com.kedao.timetable.notify

import com.kedao.timetable.data.AgendaEvent
import java.time.ZoneId

data class AgendaReminderTrigger(
    val type: ReminderType,
    val triggerAt: Long,
)

/**
 * Pure time calculations for manual-agenda reminders. Kept free of Android types so
 * the rolling seven-day trigger logic can be unit tested.
 */
object AgendaReminderPlanner {
    fun startMillis(event: AgendaEvent, zone: ZoneId = ZoneId.systemDefault()): Long =
        event.date.atTime(event.start).atZone(zone).toInstant().toEpochMilli()

    fun endMillis(event: AgendaEvent, zone: ZoneId = ZoneId.systemDefault()): Long =
        event.date.atTime(event.end).atZone(zone).toInstant().toEpochMilli()

    fun triggersFor(
        event: AgendaEvent,
        reminderMinutes: Int,
        nowMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<AgendaReminderTrigger> {
        val start = startMillis(event, zone)
        val end = endMillis(event, zone)
        if (end <= nowMillis) return emptyList()
        val leadAt = start - reminderMinutes.coerceAtLeast(0) * 60_000L
        return buildList {
            if (leadAt > nowMillis) add(AgendaReminderTrigger(ReminderType.LEAD, leadAt))
            if (start > nowMillis) add(AgendaReminderTrigger(ReminderType.START, start))
            if (end > nowMillis) add(AgendaReminderTrigger(ReminderType.END, end))
        }
    }
}
