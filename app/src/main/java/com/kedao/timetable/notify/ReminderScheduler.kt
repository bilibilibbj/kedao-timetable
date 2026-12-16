package com.kedao.timetable.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.kedao.timetable.MainActivity
import com.kedao.timetable.data.AgendaEvent
import com.kedao.timetable.data.CourseSession
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.TimetableStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ReminderType { LEAD, START, END }

/**
 * Schedules a rolling seven-day window of reminder / start / end alarms and a daily
 * maintenance alarm that extends the window while the app is not opened. Notifications
 * are posted by the alarms themselves; scheduling never raises a reminder immediately.
 */
object ReminderScheduler {
    const val ACTION_REMIND = "com.kedao.timetable.action.REMIND"
    const val ACTION_MAINTENANCE = "com.kedao.timetable.action.MAINTENANCE"
    const val EXTRA_COURSE_ID = "course_id"
    const val EXTRA_EVENT_ID = "event_id"
    const val EXTRA_KIND = "item_kind"
    const val KIND_COURSE = "course"
    const val KIND_AGENDA = "agenda"
    const val EXTRA_DATE = "date"
    const val EXTRA_TYPE = "type"

    private const val PREFS = "kedao_alarm_state"
    private const val KEY_ALARMS = "scheduled_alarms"
    private const val MAINTENANCE_CODE = 9_000_001
    private const val MAINTENANCE_URI = "kedao://maintenance"
    private const val WINDOW_DAYS = 7L
    private const val MAINTENANCE_INTERVAL_MILLIS = 2L * 60L * 60_000L
    private const val GUARD_PRE_START_MILLIS = 30L * 60_000L
    private const val ALARM_CLOCK_SHOW_REQUEST_CODE = 2_000
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Rebuilds all alarms from the stored timetable. Safe to call often: old alarms are
     * cancelled first and the rolling window is re-created.
     *
     * @param cancelActive when true, the currently displayed class notification is
     * removed first (used after deleting courses / changing reminder settings). If a
     * class is still active it is re-posted with the new data.
     */
    fun reschedule(context: Context, cancelActive: Boolean = false) {
        val appContext = context.applicationContext
        CourseNotifier.ensureChannel(appContext)
        AgendaEventNotifier.ensureChannel(appContext)
        if (cancelActive) CourseNotifier.cancelActive(appContext)
        val snapshot = TimetableStore(appContext).load()
        val settings = snapshot.settings
        val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        syncBackgroundGuard(appContext, snapshot, now)

        cancelTrackedAlarms(appContext, alarmManager)
        cancelMaintenance(appContext, alarmManager)

        if (!settings.remindersEnabled || (snapshot.courses.isEmpty() && snapshot.events.isEmpty())) return

        val today = LocalDate.now()
        val sessions = ScheduleLogic.sessionsBetween(snapshot.courses, settings, today, WINDOW_DAYS.toInt())
        val scheduled = mutableListOf<ScheduledEvent>()

        for (session in sessions) {
            val leadAt = session.startMillis - settings.reminderMinutes * 60_000L
            if (leadAt > now) scheduled += eventFor(session, ReminderType.LEAD, leadAt)
            if (session.startMillis > now) scheduled += eventFor(session, ReminderType.START, session.startMillis)
            if (session.endMillis > now) scheduled += eventFor(session, ReminderType.END, session.endMillis)
        }

        val windowEnd = today.plusDays(WINDOW_DAYS)
        for (agenda in snapshot.events) {
            if (agenda.date < today || agenda.date > windowEnd) continue
            for (trigger in AgendaReminderPlanner.triggersFor(agenda, settings.reminderMinutes, now)) {
                scheduled += eventForAgenda(agenda, trigger.type, trigger.triggerAt)
            }
        }

        val tracked = mutableSetOf<String>()
        for (event in scheduled.sortedBy { it.triggerAt }) {
            scheduleEvent(appContext, alarmManager, event, tracked)
        }
        saveTrackedAlarms(appContext, tracked)
        scheduleMaintenance(appContext, alarmManager, now)
    }

    private data class ScheduledEvent(
        val key: String,
        val itemId: String,
        val kind: String,
        val date: LocalDate,
        val type: ReminderType,
        val triggerAt: Long,
        val requestCode: Int,
        val uri: Uri,
    )

    private fun eventFor(session: CourseSession, type: ReminderType, triggerAt: Long): ScheduledEvent {
        val key = "${session.course.id}@${session.date}"
        val uri = Uri.Builder()
            .scheme("kedao")
            .authority("reminder")
            .appendPath(key)
            .appendPath(type.name)
            .build()
        return ScheduledEvent(
            key = key,
            itemId = session.course.id,
            kind = KIND_COURSE,
            date = session.date,
            type = type,
            triggerAt = triggerAt,
            requestCode = ("$key|${type.name}").hashCode(),
            uri = uri,
        )
    }

    private fun eventForAgenda(
        agenda: AgendaEvent,
        type: ReminderType,
        triggerAt: Long,
    ): ScheduledEvent {
        val key = AgendaEventNotifier.key(agenda)
        val uri = Uri.Builder()
            .scheme("kedao")
            .authority("agenda-reminder")
            .appendPath(agenda.id)
            .appendPath(type.name)
            .build()
        return ScheduledEvent(
            key = key,
            itemId = agenda.id,
            kind = KIND_AGENDA,
            date = agenda.date,
            type = type,
            triggerAt = triggerAt,
            requestCode = ("agenda:$key|${type.name}").hashCode(),
            uri = uri,
        )
    }

    private fun scheduleEvent(
        context: Context,
        alarmManager: AlarmManager,
        event: ScheduledEvent,
        tracked: MutableSet<String>,
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMIND
            data = event.uri
            putExtra(EXTRA_KIND, event.kind)
            if (event.kind == KIND_AGENDA) {
                putExtra(EXTRA_EVENT_ID, event.itemId)
            } else {
                putExtra(EXTRA_COURSE_ID, event.itemId)
            }
            putExtra(EXTRA_DATE, event.date.toString())
            putExtra(EXTRA_TYPE, event.type.name)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            event.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        scheduleReminderAlarm(context, alarmManager, event.triggerAt, pendingIntent)
        tracked += "${event.requestCode}|${event.uri}"
    }

    private fun cancelTrackedAlarms(context: Context, alarmManager: AlarmManager) {
        val prefs = prefs(context)
        val tracked = prefs.getStringSet(KEY_ALARMS, emptySet()).orEmpty().toList()
        for (entry in tracked) {
            val separator = entry.indexOf('|')
            if (separator <= 0) continue
            val code = entry.substring(0, separator).toIntOrNull() ?: continue
            val uri = Uri.parse(entry.substring(separator + 1))
            val intent = Intent(context, ReminderReceiver::class.java).apply {
                action = ACTION_REMIND
                data = uri
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        prefs.edit().remove(KEY_ALARMS).apply()
    }

    private fun saveTrackedAlarms(context: Context, tracked: Set<String>) {
        prefs(context).edit().putStringSet(KEY_ALARMS, tracked.toSet()).apply()
    }

    private fun maintenanceIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_MAINTENANCE
            data = Uri.parse(MAINTENANCE_URI)
        }
        return PendingIntent.getBroadcast(
            context,
            MAINTENANCE_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun cancelMaintenance(context: Context, alarmManager: AlarmManager) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_MAINTENANCE
            data = Uri.parse(MAINTENANCE_URI)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            MAINTENANCE_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }

    private fun scheduleMaintenance(context: Context, alarmManager: AlarmManager, nowMillis: Long) {
        // A two-hour rolling safety net catches OEM-dropped alarms and keeps the
        // seven-day window alive while the app is not opened.
        val next = nowMillis + MAINTENANCE_INTERVAL_MILLIS
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, maintenanceIntent(context))
    }

    private fun scheduleReminderAlarm(
        context: Context,
        alarmManager: AlarmManager,
        triggerAt: Long,
        pendingIntent: PendingIntent,
    ) {
        val safeTrigger = maxOf(triggerAt, System.currentTimeMillis() + 1_000L)
        val showIntent = PendingIntent.getActivity(
            context,
            ALARM_CLOCK_SHOW_REQUEST_CODE,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(CourseNotifier.EXTRA_OPEN_TAB, CourseNotifier.OPEN_TAB_TODAY)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alarmClockSet = runCatching {
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(safeTrigger, showIntent), pendingIntent)
            true
        }.getOrDefault(false)
        if (!alarmClockSet) scheduleAlarm(alarmManager, safeTrigger, pendingIntent)
    }

    private fun scheduleAlarm(alarmManager: AlarmManager, triggerAt: Long, pendingIntent: PendingIntent) {
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (exactAllowed) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            // Without the exact-alarm grant this may be delayed by Doze, but it avoids
            // dropping reminders entirely. Settings links to the system grant screen.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Starts or stops the opt-in daytime guard based on today's remaining classes and
     * agenda events. The guard is kept off before the first item window and after the
     * last item, so it is not resident overnight.
     */
    fun syncBackgroundGuard(context: Context) {
        val appContext = context.applicationContext
        val snapshot = TimetableStore(appContext).load()
        syncBackgroundGuard(appContext, snapshot, System.currentTimeMillis())
    }

    private fun syncBackgroundGuard(context: Context, snapshot: com.kedao.timetable.data.TimetableSnapshot, nowMillis: Long) {
        val settings = snapshot.settings
        val today = LocalDate.now()
        val sessions = ScheduleLogic.sessionsOn(snapshot.courses, settings, today)
        val ranges = sessions.map { it.startMillis to it.endMillis } +
            snapshot.events.filter { it.date == today }.map {
                AgendaReminderPlanner.startMillis(it) to AgendaReminderPlanner.endMillis(it)
            }
        val remaining = ranges.filter { it.second > nowMillis }
        val firstStart = remaining.minOfOrNull { it.first } ?: Long.MAX_VALUE
        val shouldRun = settings.remindersEnabled &&
            settings.backgroundGuardEnabled &&
            remaining.isNotEmpty() &&
            nowMillis >= firstStart - GUARD_PRE_START_MILLIS
        if (!shouldRun) {
            ReminderGuardService.stop(context)
            return
        }
        val lastEnd = remaining.maxOf { it.second }
        val summary = "今日还有 ${remaining.size} 项安排，最后一项 ${timeLabel(lastEnd)} 结束"
        ReminderGuardService.startOrUpdate(context, summary)
    }

    private fun timeLabel(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime().format(TIME_FORMAT)
}
