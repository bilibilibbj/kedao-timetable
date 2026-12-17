package com.kedao.timetable

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.kedao.timetable.notify.CourseNotifier
import com.kedao.timetable.ui.KedaoApp
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    /**
     * 课岛 is a Chinese-first app; forcing the in-app locale keeps system-provided
     * Material components (date picker, time input, etc.) consistent with the rest of
     * the UI even on devices set to another language.
     */
    override fun attachBaseContext(newBase: Context) {
        val configuration = Configuration(newBase.resources.configuration)
        configuration.setLocale(Locale.SIMPLIFIED_CHINESE)
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleNotificationIntent(intent)
        setContent {
            KedaoApp(viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) {
            viewModel.openStartupPage()
            return
        }
        handleNotificationIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshToday()
        viewModel.maybeCheckDailyUpdate()
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getStringExtra(CourseNotifier.EXTRA_OPEN_TAB) == CourseNotifier.OPEN_TAB_TODAY) {
            viewModel.openTodayFromNotification()
            intent.removeExtra(CourseNotifier.EXTRA_OPEN_TAB)
        }
    }
}
