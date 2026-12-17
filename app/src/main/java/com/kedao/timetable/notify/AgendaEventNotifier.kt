package com.kedao.timetable.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.app.NotificationCompat
import com.kedao.timetable.MainActivity
import com.kedao.timetable.R
import com.kedao.timetable.data.AgendaEvent
import kotlin.math.max

/**
 * Android notifications for manually created agenda events. Uses the same reminder
 * window, lead minutes and Android 16+ Live Updates policy as courses, with its own
 * channel and a notification tag per event so several events can remind independently.
 */
object AgendaEventNotifier {
    const val CHANNEL_ID = "agenda_reminders_v1"
    const val ACTION_DISMISS = "com.kedao.timetable.action.DISMISS_AGENDA"
    const val EXTRA_EVENT_KEY = "agenda_event_key"

    private const val NOTIFICATION_ID = 5101
    private const val PREFS = "kedao_agenda_notification_state"
    private const val KEY_ACTIVE = "active_keys"
    private const val COLOR = "#006A60"

    private enum class Stage { LEAD, START }

    fun key(event: AgendaEvent): String = "agenda:${event.id}@${event.date}"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_agenda_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_agenda_description)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notifyLead(
        context: Context,
        event: AgendaEvent,
        nowMillis: Long,
        liveUpdatesEnabled: Boolean,
    ): Boolean {
        val start = AgendaReminderPlanner.startMillis(event)
        if (nowMillis >= start) return false
        val remaining = max(1, ((start - nowMillis + 59_999) / 60_000).toInt())
        return post(context, event, Stage.LEAD, remaining, liveUpdatesEnabled)
    }

    fun notifyStart(
        context: Context,
        event: AgendaEvent,
        nowMillis: Long,
        liveUpdatesEnabled: Boolean,
    ): Boolean {
        val end = AgendaReminderPlanner.endMillis(event)
        if (nowMillis >= end) return false
        return post(context, event, Stage.START, null, liveUpdatesEnabled)
    }

    fun cancel(context: Context, eventKey: String) {
        val appContext = context.applicationContext
        appContext.getSystemService(NotificationManager::class.java)?.cancel(eventKey, NOTIFICATION_ID)
        val active = activeKeys(appContext) - eventKey
        prefs(appContext).edit().putStringSet(KEY_ACTIVE, active).apply()
    }

    fun cancel(context: Context, event: AgendaEvent) = cancel(context, key(event))

    /** Removes all event reminder notifications, e.g. when reminders are turned off. */
    fun cancelAllActive(context: Context) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java)
        val active = activeKeys(appContext)
        for (key in active) manager?.cancel(key, NOTIFICATION_ID)
        prefs(appContext).edit().remove(KEY_ACTIVE).commit()
    }

    private fun post(
        context: Context,
        event: AgendaEvent,
        stage: Stage,
        leadMinutes: Int?,
        liveUpdatesEnabled: Boolean,
    ): Boolean {
        val appContext = context.applicationContext
        if (!CourseNotifier.notificationsEnabled(appContext)) return false
        ensureChannel(appContext)
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return false
        val eventKey = key(event)
        val startMillis = AgendaReminderPlanner.startMillis(event)
        val endMillis = AgendaReminderPlanner.endMillis(event)
        val liveUpdate = LiveUpdates.shouldRequestPromotion(
            sdkInt = Build.VERSION.SDK_INT,
            liveUpdatesEnabled = liveUpdatesEnabled,
            systemAllowsPromotion = LiveUpdates.canPostPromotedNotifications(appContext),
        )
        val timeText = "${event.startLabel} – ${event.endLabel}"
        val placeSuffix = if (event.location.isBlank()) "" else " · ${event.location}"
        val statusText = when (stage) {
            Stage.LEAD -> if (liveUpdate) "即将开始 · $timeText" else "${leadMinutes ?: 0} 分钟后开始 · $timeText"
            Stage.START -> if (liveUpdate) "正在进行 · $timeText" else "日程开始 · $timeText"
        }
        val contentText = statusText + placeSuffix
        val expanded = buildString {
            append("时间：").append(timeText)
            append('\n')
            append("地点：").append(event.location.ifBlank { "未填写" })
            if (event.note.isNotBlank()) {
                append('\n')
                append("备注：").append(
                    event.note.trim().replace(Regex("""\s+"""), " ").take(160)
                )
            }
            append('\n')
            append(if (stage == Stage.LEAD) "即将开始" else "正在进行")
        }
        val subText = when (stage) {
            Stage.LEAD -> if (liveUpdate) "距开始" else "还有 ${leadMinutes ?: 0} 分钟"
            Stage.START -> "正在进行"
        }
        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(CourseNotifier.EXTRA_OPEN_TAB, CourseNotifier.OPEN_TAB_TODAY)
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            2101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissIntent = Intent(appContext, ReminderReceiver::class.java).apply {
            action = ACTION_DISMISS
            putExtra(EXTRA_EVENT_KEY, eventKey)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            appContext,
            eventKey.hashCode(),
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val timeout = when (stage) {
            Stage.LEAD -> (startMillis - System.currentTimeMillis() + 10 * 60_000L).coerceAtLeast(60_000L)
            Stage.START -> (endMillis - System.currentTimeMillis() + 5 * 60_000L).coerceAtLeast(60_000L)
        }
        val builder = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_event_note)
            .setColor(Color.parseColor(COLOR))
            .setContentTitle(event.title)
            .setContentText(contentText)
            .setSubText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .addAction(R.drawable.ic_close, "关闭提醒", dismissPendingIntent)
            .setAutoCancel(false)
            .setOnlyAlertOnce(stage == Stage.START)
            .setOngoing(liveUpdate || stage == Stage.START)
            .setUsesChronometer(liveUpdate)
            .setChronometerCountDown(liveUpdate && stage == Stage.LEAD)
            .setShowWhen(liveUpdate)
            .setWhen(startMillis)
        if (liveUpdate) {
            builder
                .setShortCriticalText(if (stage == Stage.LEAD) "即将开始" else "正在进行")
                .setRequestPromotedOngoing(true)
        } else {
            builder.setTimeoutAfter(timeout)
        }
        val notification = builder.build()
        manager.notify(eventKey, NOTIFICATION_ID, notification)
        val active = activeKeys(appContext) + eventKey
        prefs(appContext).edit().putStringSet(KEY_ACTIVE, active).apply()
        return true
    }

    private fun activeKeys(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_ACTIVE, emptySet()).orEmpty().toSet()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
