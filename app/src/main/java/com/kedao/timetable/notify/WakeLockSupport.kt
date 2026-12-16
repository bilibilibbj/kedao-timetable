package com.kedao.timetable.notify

import android.content.Context
import android.os.PowerManager

private const val WAKE_LOCK_TIMEOUT_MILLIS = 20_000L

/**
 * Short partial wake lock used while a broadcast receiver posts a notification or
 * re-arms the rolling alarm window. The lock is always released in a finally block.
 */
fun acquireReminderWakeLock(context: Context, tag: String): PowerManager.WakeLock? =
    runCatching {
        val power = context.applicationContext.getSystemService(PowerManager::class.java)
        power?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Kedao:$tag")?.apply {
            setReferenceCounted(false)
            acquire(WAKE_LOCK_TIMEOUT_MILLIS)
        }
    }.getOrNull()

fun releaseReminderWakeLock(wakeLock: PowerManager.WakeLock?) {
    runCatching {
        if (wakeLock != null && wakeLock.isHeld) wakeLock.release()
    }
}
