package com.kedao.timetable.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Rebuilds the rolling reminder window after reboot, app update or a clock change.
 * AlarmManager alarms do not survive these events.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val wakeLock = acquireReminderWakeLock(context, "Boot")
        try {
            ReminderScheduler.reschedule(context.applicationContext)
        } finally {
            releaseReminderWakeLock(wakeLock)
        }
    }
}
