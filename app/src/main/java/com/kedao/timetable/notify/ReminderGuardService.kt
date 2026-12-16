package com.kedao.timetable.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.kedao.timetable.MainActivity
import com.kedao.timetable.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Optional daytime foreground guard. While enabled and while today still has a class or
 * agenda item (or one starts soon), a minimal silent foreground notification keeps the
 * process at foreground priority and re-checks the alarm window on screen unlock. It
 * stops itself after the last item of the day, so it does not stay resident overnight.
 *
 * This is intentionally opt-in; the regular scheduling path works without it.
 */
class ReminderGuardService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var lastUnlockSyncMillis: Long = 0L

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action ?: return
            if (action != Intent.ACTION_USER_PRESENT && action != Intent.ACTION_SCREEN_ON) return
            val now = System.currentTimeMillis()
            if (now - lastUnlockSyncMillis < UNLOCK_SYNC_INTERVAL_MILLIS) return
            lastUnlockSyncMillis = now
            serviceScope.launch {
                runCatching { ReminderScheduler.reschedule(applicationContext) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        runCatching {
            ContextCompat.registerReceiver(this, unlockReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundSafely()
            stopSelf()
            return START_NOT_STICKY
        }

        val summary = intent?.getStringExtra(EXTRA_SUMMARY)
            ?.takeIf { it.isNotBlank() }
            ?: "今日安排提醒守护中，最后一项结束后自动停止"

        ensureChannel()
        val started = runCatching {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(summary), type)
            true
        }.getOrDefault(false)

        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent == null) {
            serviceScope.launch {
                runCatching { ReminderScheduler.reschedule(applicationContext) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        runCatching { unregisterReceiver(unlockReceiver) }
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopForegroundSafely() {
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "提醒守护",
            NotificationManager.IMPORTANCE_MIN,
        ).apply {
            description = "今日仍有课程时用于保障课前提醒，最后一节结束后自动停止"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(summary: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CourseNotifier.EXTRA_OPEN_TAB, CourseNotifier.OPEN_TAB_TODAY)
        }
        val contentPi = PendingIntent.getActivity(
            this,
            OPEN_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = Intent(this, ReminderGuardService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPi = PendingIntent.getService(
            this,
            STOP_REQUEST_CODE,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_class)
            .setContentTitle("课岛提醒守护中")
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(contentPi)
            .addAction(R.drawable.ic_close, "关闭守护", stopPi)
            .build()
    }

    companion object {
        const val ACTION_START_OR_UPDATE = "com.kedao.timetable.action.GUARD_START"
        const val ACTION_STOP = "com.kedao.timetable.action.GUARD_STOP"
        const val EXTRA_SUMMARY = "guard_summary"
        const val NOTIFICATION_ID = 4201
        private const val CHANNEL_ID = "reminder_guard"
        private const val OPEN_REQUEST_CODE = 4202
        private const val STOP_REQUEST_CODE = 4203
        private const val UNLOCK_SYNC_INTERVAL_MILLIS = 60_000L

        @Volatile
        var isRunning: Boolean = false
            private set

        fun startOrUpdate(context: Context, summary: String): Boolean {
            val intent = Intent(context, ReminderGuardService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_SUMMARY, summary)
            }
            return runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching { context.applicationContext.stopService(Intent(context, ReminderGuardService::class.java)) }
        }
    }
}
