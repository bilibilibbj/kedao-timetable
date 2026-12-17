package com.kedao.timetable.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.TimetableStore
import java.time.LocalDate

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wakeLock = acquireReminderWakeLock(context, "Reminder")
        try {
            when (intent.action) {
                CourseNotifier.ACTION_DISMISS -> {
                    CourseNotifier.cancelActive(context.applicationContext)
                }
                AgendaEventNotifier.ACTION_DISMISS -> {
                    val key = intent.getStringExtra(AgendaEventNotifier.EXTRA_EVENT_KEY)
                    if (!key.isNullOrBlank()) {
                        AgendaEventNotifier.cancel(context.applicationContext, key)
                    }
                }
                ReminderScheduler.ACTION_MAINTENANCE -> {
                    ReminderScheduler.reschedule(context)
                }
                ReminderScheduler.ACTION_REMIND -> {
                    handleReminder(context, intent)
                    // A lead/start/end alarm can change whether the daytime guard is needed.
                    ReminderScheduler.syncBackgroundGuard(context.applicationContext)
                }
                else -> Unit
            }
        } finally {
            releaseReminderWakeLock(wakeLock)
        }
    }

    private fun handleReminder(context: Context, intent: Intent) {
        val dateText = intent.getStringExtra(ReminderScheduler.EXTRA_DATE) ?: return
        val typeName = intent.getStringExtra(ReminderScheduler.EXTRA_TYPE) ?: return
        val date = runCatching { LocalDate.parse(dateText) }.getOrNull() ?: return
        val type = runCatching { ReminderType.valueOf(typeName) }.getOrNull() ?: return
        if (intent.getStringExtra(ReminderScheduler.EXTRA_KIND) == ReminderScheduler.KIND_AGENDA) {
            handleAgendaReminder(context, intent, date, type)
            return
        }
        val courseId = intent.getStringExtra(ReminderScheduler.EXTRA_COURSE_ID) ?: return

        val snapshot = TimetableStore(context).load()
        val settings = snapshot.settings
        if (!settings.remindersEnabled) {
            if (type == ReminderType.END) {
                CourseNotifier.cancelIfActive(context, "$courseId@$date")
            }
            return
        }
        val session = ScheduleLogic.sessionsOn(snapshot.courses, settings, date)
            .firstOrNull { it.course.id == courseId } ?: return
        val now = System.currentTimeMillis()
        when (type) {
            ReminderType.LEAD -> {
                if (now < session.startMillis) {
                    CourseNotifier.notifyLead(context.applicationContext, session, settings, now)
                }
            }
            ReminderType.START -> {
                if (now < session.endMillis) {
                    CourseNotifier.notifyStart(context.applicationContext, session, settings, now)
                }
            }
            ReminderType.END -> {
                CourseNotifier.cancelIfActive(context, "$courseId@$date")
            }
        }
    }

    private fun handleAgendaReminder(
        context: Context,
        intent: Intent,
        date: LocalDate,
        type: ReminderType,
    ) {
        val eventId = intent.getStringExtra(ReminderScheduler.EXTRA_EVENT_ID) ?: return
        val fallbackKey = "agenda:$eventId@$date"
        val snapshot = TimetableStore(context).load()
        val event = snapshot.events.firstOrNull { it.id == eventId && it.date == date }
        if (event == null) {
            if (type == ReminderType.END) AgendaEventNotifier.cancel(context.applicationContext, fallbackKey)
            return
        }
        val settings = snapshot.settings
        if (!settings.remindersEnabled) {
            if (type == ReminderType.END) AgendaEventNotifier.cancel(context.applicationContext, event)
            return
        }
        val now = System.currentTimeMillis()
        when (type) {
            ReminderType.LEAD -> {
                if (now < AgendaReminderPlanner.startMillis(event)) {
                    AgendaEventNotifier.notifyLead(
                        context.applicationContext,
                        event,
                        now,
                        settings.liveUpdatesEnabled,
                    )
                }
            }
            ReminderType.START -> {
                if (now < AgendaReminderPlanner.endMillis(event)) {
                    AgendaEventNotifier.notifyStart(
                        context.applicationContext,
                        event,
                        now,
                        settings.liveUpdatesEnabled,
                    )
                }
            }
            ReminderType.END -> {
                AgendaEventNotifier.cancel(context.applicationContext, event)
            }
        }
    }
}
