package com.kedao.timetable.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.BuildConfig
import com.kedao.timetable.MainTab
import com.kedao.timetable.R
import com.kedao.timetable.data.Course
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.notify.CourseNotifier
import com.kedao.timetable.ui.components.CourseDetailSheet
import com.kedao.timetable.ui.components.KedaoTopBar
import com.kedao.timetable.ui.components.rememberResumeTick
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    vm: AppViewModel,
    onOpenImport: () -> Unit,
    onOpenManualAdd: () -> Unit,
    onOpenCourseEdit: (String) -> Unit,
    onAddAgendaEvent: () -> Unit,
    onOpenEventEdit: (String) -> Unit,
    onOpenPeriods: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenAllCourses: () -> Unit,
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedCourse by remember { mutableStateOf<Course?>(null) }

    val resumeTick = rememberResumeTick()
    val notificationsEnabled = remember(resumeTick) { CourseNotifier.notificationsEnabled(context) }
    val permissionPrefs = remember {
        context.getSharedPreferences("kedao_permission_prompts", android.content.Context.MODE_PRIVATE)
    }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(vm.courses.isNotEmpty(), vm.settings.remindersEnabled) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            vm.courses.isNotEmpty() &&
            vm.settings.remindersEnabled &&
            !notificationsEnabled &&
            !permissionPrefs.getBoolean("notification_asked", false)
        ) {
            permissionPrefs.edit().putBoolean("notification_asked", true).apply()
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            vm.refreshToday()
        }
    }

    LaunchedEffect(vm.uiMessage) {
        val message = vm.uiMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            vm.consumeMessage()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            when (vm.selectedTab) {
                MainTab.TIMETABLE -> {
                    val weekLabel = if (vm.isInSemester) "第 ${vm.selectedWeek} 周" else "假期中"
                    KedaoTopBar(
                        title = "课岛",
                        subtitle = "${ScheduleLogic.termLabel(vm.settings.semesterStart)} · $weekLabel",
                        actions = {
                            if (vm.selectedWeek != vm.currentWeek) {
                                TextButton(onClick = { vm.goToCurrentWeek() }) {
                                    Text("回到本周")
                                }
                            }
                        },
                    )
                }
                MainTab.TODAY -> {
                    val weekLabel = if (vm.isInSemester) "第 ${vm.currentWeek} 周" else "假期中"
                    KedaoTopBar(
                        title = "今天",
                        subtitle = "${ScheduleLogic.formatMonthDay(vm.today)} · ${ScheduleLogic.weekdayShort(vm.today)} · $weekLabel",
                        actions = {
                            TextButton(onClick = onAddAgendaEvent) {
                                Text("添加日程")
                            }
                        },
                    )
                }
                MainTab.SETTINGS -> {
                    KedaoTopBar(
                        title = "设置",
                        subtitle = "课岛 ${BuildConfig.VERSION_NAME}",
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = vm.selectedTab == MainTab.TIMETABLE,
                    onClick = { vm.selectedTab = MainTab.TIMETABLE },
                    icon = {
                        Icon(
                            painterResource(
                                if (vm.selectedTab == MainTab.TIMETABLE) R.drawable.ic_calendar_month_filled
                                else R.drawable.ic_calendar_month
                            ),
                            contentDescription = "课表",
                        )
                    },
                    label = { Text("课表") },
                )
                NavigationBarItem(
                    selected = vm.selectedTab == MainTab.TODAY,
                    onClick = { vm.selectedTab = MainTab.TODAY },
                    icon = {
                        Icon(
                            painterResource(
                                if (vm.selectedTab == MainTab.TODAY) R.drawable.ic_today_filled
                                else R.drawable.ic_today
                            ),
                            contentDescription = "今日",
                        )
                    },
                    label = { Text("今日") },
                )
                NavigationBarItem(
                    selected = vm.selectedTab == MainTab.SETTINGS,
                    onClick = { vm.selectedTab = MainTab.SETTINGS },
                    icon = {
                        Icon(
                            painterResource(
                                if (vm.selectedTab == MainTab.SETTINGS) R.drawable.ic_settings_filled
                                else R.drawable.ic_settings
                            ),
                            contentDescription = "设置",
                        )
                    },
                    label = { Text("设置") },
                )
            }
        },
        floatingActionButton = {
            if (vm.selectedTab != MainTab.SETTINGS && vm.courses.isNotEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onOpenImport,
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_upload_file),
                            contentDescription = null,
                        )
                    },
                    text = { Text("导入") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
        ) {
            when (vm.selectedTab) {
                MainTab.TIMETABLE -> TimetableScreen(
                    vm = vm,
                    onCourseClick = { selectedCourse = it },
                    onImportClick = onOpenImport,
                    onManualAddClick = onOpenManualAdd,
                )
                MainTab.TODAY -> TodayScreen(
                    vm = vm,
                    onCourseClick = { selectedCourse = it },
                    onEventClick = onOpenEventEdit,
                    onImportClick = onOpenImport,
                    onAddEvent = onAddAgendaEvent,
                )
                MainTab.SETTINGS -> SettingsScreen(
                    vm = vm,
                    onOpenImport = onOpenImport,
                    onOpenPeriods = onOpenPeriods,
                    onOpenDiagnostics = onOpenDiagnostics,
                    onOpenAllCourses = onOpenAllCourses,
                )
            }
        }
    }

    selectedCourse?.let { course ->
        val current = vm.courses.firstOrNull { it.id == course.id } ?: course
        CourseDetailSheet(
            course = current,
            settings = vm.settings,
            onDismiss = { selectedCourse = null },
            onEdit = {
                selectedCourse = null
                onOpenCourseEdit(current.id)
            },
            onDelete = {
                selectedCourse = null
                vm.deleteCourse(current.id)
            },
            onSaveExam = { date, start, end, location ->
                vm.updateCourseExam(current.id, date, start, end, location)
            },
        )
    }
}
