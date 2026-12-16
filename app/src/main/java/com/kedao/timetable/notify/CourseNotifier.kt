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
import androidx.core.app.NotificationManagerCompat
import com.kedao.timetable.MainActivity
import com.kedao.timetable.R
import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.data.CourseSession
import com.kedao.timetable.data.ScheduleLogic
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max

/**
 * Builds the local course reminder. On Android 16+ the builder can request Live
 * Updates promotion and use a native countdown/chronometer. The system decides
 * the final presentation and falls back to a regular Android notification.
 */
object CourseNotifier {
    const val CHANNEL_ID = "course_reminders_v1"
    const val NOTIFICATION_ID = 4101
    const val EXTRA_OPEN_TAB = "kedao_open_tab"
    const val OPEN_TAB_TODAY = "today"
    const val ACTION_DISMISS = "com.kedao.timetable.action.DISMISS_ACTIVE"

    private const val PREFS = "kedao_notification_state"
    private const val KEY_ACTIVE = "active_key"

    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

    enum class Stage { LEAD, START }

    private data class NotificationModel(
        val courseName: String,
        val teacher: String,
        val location: String,
        val periodLabel: String,
        val startMillis: Long,
        val endMillis: Long,
        val stage: Stage,
        val leadMinutes: Int?,
        val key: String,
        val liveUpdatesEnabled: Boolean,
    )

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_description)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                setShowBadge(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notificationsEnabled(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    fun notifyLead(context: Context, session: CourseSession, settings: AppSettings, nowMillis: Long): Boolean {
        if (!settings.remindersEnabled || nowMillis >= session.startMillis) return false
        if (!notificationsEnabled(context)) return false
        val remainingMinutes = max(1, ((session.startMillis - nowMillis + 59_999) / 60_000).toInt())
        val model = NotificationModel(
            courseName = session.course.name,
            teacher = session.course.teacher,
            location = session.course.location,
            periodLabel = ScheduleLogic.periodRangeLabel(settings.periods, session.course.startPeriod, session.course.endPeriod),
            startMillis = session.startMillis,
            endMillis = session.endMillis,
            stage = Stage.LEAD,
            leadMinutes = remainingMinutes,
            key = slotKey(session.course.id, session.date),
            liveUpdatesEnabled = settings.liveUpdatesEnabled,
        )
        return post(context, model, announce = true)
    }

    fun notifyStart(context: Context, session: CourseSession, settings: AppSettings, nowMillis: Long): Boolean {
        if (!settings.remindersEnabled || nowMillis >= session.endMillis) return false
        if (!notificationsEnabled(context)) return false
        val model = NotificationModel(
            courseName = session.course.name,
            teacher = session.course.teacher,
            location = session.course.location,
            periodLabel = ScheduleLogic.periodRangeLabel(settings.periods, session.course.startPeriod, session.course.endPeriod),
            startMillis = session.startMillis,
            endMillis = session.endMillis,
            stage = Stage.START,
            leadMinutes = null,
            key = slotKey(session.course.id, session.date),
            liveUpdatesEnabled = settings.liveUpdatesEnabled,
        )
        return post(context, model, announce = false)
    }

    fun cancelIfActive(context: Context, key: String) {
        if (activeKey(context) == key) {
            cancelActive(context)
        }
    }

    fun cancelActive(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.cancel(NOTIFICATION_ID)
        prefs(context).edit().remove(KEY_ACTIVE).apply()
    }

    /** Posts a realistic 10-minute countdown reminder for testing notification enhancements. */
    fun showTest(
        context: Context,
        liveUpdatesEnabled: Boolean = true,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!notificationsEnabled(context)) return false
        val start = nowMillis + 10 * 60_000L
        val end = start + 95 * 60_000L
        val model = NotificationModel(
            courseName = "高等数学A",
            teacher = "张明",
            location = "教A-101",
            periodLabel = timeRangeLabel(start, end),
            startMillis = start,
            endMillis = end,
            stage = Stage.LEAD,
            leadMinutes = 10,
            key = "kedao-test-$nowMillis",
            liveUpdatesEnabled = liveUpdatesEnabled,
        )
        return post(context, model, announce = true)
    }

    private fun slotKey(courseId: String, date: java.time.LocalDate): String = "$courseId@$date"

    private fun post(context: Context, model: NotificationModel, announce: Boolean): Boolean {
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        val previousKey = activeKey(context)
        val onlyAlertOnce = previousKey == model.key || !announce
        if (previousKey != null && previousKey != model.key) {
            manager.cancel(NOTIFICATION_ID)
        }
        val notification = buildNotification(context, model, onlyAlertOnce)
        manager.notify(NOTIFICATION_ID, notification)
        prefs(context).edit().putString(KEY_ACTIVE, model.key).apply()
        return true
    }

    private fun buildNotification(
        context: Context,
        model: NotificationModel,
        onlyAlertOnce: Boolean,
    ): Notification {
        val liveUpdate = LiveUpdates.shouldRequestPromotion(
            sdkInt = Build.VERSION.SDK_INT,
            liveUpdatesEnabled = model.liveUpdatesEnabled,
            systemAllowsPromotion = LiveUpdates.canPostPromotedNotifications(context),
        )
        val timeText = model.periodLabel
        val placeSuffix = if (model.location.isBlank()) "" else " · ${model.location}"
        val statusText = when (model.stage) {
            Stage.LEAD -> if (liveUpdate) {
                // The system chronometer supplies the live countdown; keep the text
                // timeless so it never contradicts the timer as minutes pass.
                "即将上课 · $timeText"
            } else {
                "${model.leadMinutes ?: 0} 分钟后上课 · $timeText"
            }
            Stage.START -> "正在上课 · $timeText"
        }
        // Keep the collapsed line compact but include the room when known.
        val contentText = statusText + placeSuffix
        val expanded = buildString {
            // The notification title is already the course name; keep the body
            // focused on teacher, location and time instead of repeating it.
            if (model.teacher.isNotBlank()) {
                append("任课教师：").append(model.teacher)
                append('\n')
            }
            append("上课地点：").append(model.location.ifBlank { "未填写" })
            append('\n')
            append(statusText)
            if (model.key.startsWith("kedao-test-")) append("\n这是一条来自「课岛」的测试提醒")
        }
        val subText = when {
            liveUpdate && model.stage == Stage.LEAD -> "距上课"
            liveUpdate -> "正在上课"
            model.stage == Stage.LEAD -> "还有 ${model.leadMinutes ?: 0} 分钟"
            else -> "正在上课"
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, OPEN_TAB_TODAY)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissIntent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_DISMISS
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            2003,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_class)
            .setColor(Color.parseColor("#006A60"))
            .setContentTitle(model.courseName)
            .setContentText(contentText)
            // The notification header already shows the app label; avoid repeating it.
            .setSubText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded))
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(contentIntent)
            .addAction(R.drawable.ic_close, "关闭提醒", dismissPendingIntent)
            .setAutoCancel(false)
            .setOnlyAlertOnce(onlyAlertOnce)
            // Live Updates must be ongoing. Use a native system chronometer so
            // pre-class countdown and in-class elapsed time tick without polling.
            .setOngoing(model.stage == Stage.START || liveUpdate)
            .setUsesChronometer(liveUpdate)
            .setChronometerCountDown(liveUpdate && model.stage == Stage.LEAD)
            .setShowWhen(liveUpdate)
            .setWhen(model.startMillis)
        if (liveUpdate) {
            builder
                .setShortCriticalText(
                    when (model.stage) {
                        Stage.LEAD -> "即将上课"
                        Stage.START -> "正在上课"
                    },
                )
                .setRequestPromotedOngoing(true)
        }
        if (model.key.startsWith("kedao-test-")) {
            builder.setTimeoutAfter(20 * 60_000L)
        }
        return builder.build()
    }

    private fun timeRangeLabel(startMillis: Long, endMillis: Long): String {
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(startMillis).atZone(zone).toLocalTime().format(TIME_FORMAT)
        val end = Instant.ofEpochMilli(endMillis).atZone(zone).toLocalTime().format(TIME_FORMAT)
        return "$start – $end"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun activeKey(context: Context): String? = prefs(context).getString(KEY_ACTIVE, null)
}
