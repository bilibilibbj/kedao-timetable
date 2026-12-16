package com.kedao.timetable.notify

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.kedao.timetable.data.AppSettings

/**
 * Android 16+ Live Updates support and promotion probes.
 *
 * Live Updates upgrade an ongoing notification into a system-managed card/chip. The
 * app still posts an ordinary notification; the system decides whether it qualifies
 * and whether the user allowed this app to use promoted notifications. AndroidX Core
 * 1.17.0 backports the promotion request methods to compile against base API 36.
 */
object LiveUpdates {
    const val MIN_API = 36

    fun isSupported(): Boolean = isSupported(Build.VERSION.SDK_INT)

    fun isSupported(sdkInt: Int): Boolean = sdkInt >= MIN_API

    /**
     * True only when the app is allowed to post promoted notifications. This checks
     * the POST_PROMOTED_NOTIFICATIONS permission and the user's system-level Live
     * Updates setting for the app.
     */
    fun canPostPromotedNotifications(context: Context): Boolean {
        if (!isSupported()) return false
        return runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.canPostPromotedNotifications() == true
        }.getOrDefault(false)
    }

    /**
     * Pure policy used by [CourseNotifier] and unit tests. The system permission is
     * part of the decision so that when Live Updates is disabled the lead reminder
     * stays a normal, swipeable notification.
     */
    fun shouldRequestPromotion(
        sdkInt: Int,
        liveUpdatesEnabled: Boolean,
        systemAllowsPromotion: Boolean,
    ): Boolean = sdkInt >= MIN_API && liveUpdatesEnabled && systemAllowsPromotion

    fun shouldRequestPromotion(context: Context, settings: AppSettings): Boolean =
        shouldRequestPromotion(
            sdkInt = Build.VERSION.SDK_INT,
            liveUpdatesEnabled = settings.liveUpdatesEnabled,
            systemAllowsPromotion = canPostPromotedNotifications(context),
        )

    /**
     * Opens the system screen where the user can allow this app to post Live Updates.
     * Falls back to the app's notification settings if the promotion screen is missing.
     */
    fun openPromotionSettings(context: Context): Boolean {
        if (!isSupported()) return false
        val promotion = Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(promotion) }.isSuccess) return true
        val fallback = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(fallback) }.isSuccess
    }
}
