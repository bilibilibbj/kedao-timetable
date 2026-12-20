package com.kedao.timetable.ui

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.BuildConfig
import com.kedao.timetable.MainTab
import com.kedao.timetable.data.AgendaEvent
import com.kedao.timetable.data.toDraft
import com.kedao.timetable.ui.components.AutoUpdateDialog
import com.kedao.timetable.ui.screens.AgendaEventEditScreen
import com.kedao.timetable.ui.screens.AllCoursesScreen
import com.kedao.timetable.ui.screens.CourseEditScreen
import com.kedao.timetable.ui.screens.EduImportScreen
import com.kedao.timetable.ui.screens.ImportHubScreen
import com.kedao.timetable.ui.screens.MainScreen
import com.kedao.timetable.ui.screens.NotificationDiagnosticsScreen
import com.kedao.timetable.ui.screens.OcrImportScreen
import com.kedao.timetable.ui.screens.PeriodSettingsScreen
import com.kedao.timetable.ui.screens.ReviewScreen
import com.kedao.timetable.ui.theme.KedaoTheme
import java.time.LocalDate
import java.time.LocalTime

object Routes {
    const val MAIN = "main"
    const val IMPORT = "import"
    const val EDU = "edu"
    const val OCR = "ocr"
    const val REVIEW = "review"
    const val EDIT = "edit"
    const val EDIT_EXISTING = "edit/{courseId}"
    const val CANDIDATE_EDIT = "candidate/{index}"
    const val EVENT_NEW = "event/new"
    const val EVENT_EDIT = "event/edit/{eventId}"
    const val PERIODS = "periods"
    const val DIAGNOSTICS = "diagnostics"
    const val ALL_COURSES = "all-courses"
}

@Composable
fun KedaoApp(vm: AppViewModel) {
    KedaoTheme(settings = vm.settings) {
        val navController = rememberNavController()
        var handledNavigationRequest by rememberSaveable { mutableIntStateOf(0) }

        LaunchedEffect(vm.mainNavigationRequest) {
            if (vm.mainNavigationRequest > handledNavigationRequest) {
                navController.popBackStack(Routes.MAIN, inclusive = false)
                handledNavigationRequest = vm.mainNavigationRequest
            }
        }

        NavHost(
            navController = navController,
            startDestination = Routes.MAIN,
            enterTransition = {
                fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 12 }
            },
            exitTransition = {
                fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { -it / 12 }
            },
            popEnterTransition = {
                fadeIn(tween(200)) + slideInHorizontally(tween(240)) { -it / 12 }
            },
            popExitTransition = {
                fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 12 }
            },
        ) {
            composable(Routes.MAIN) {
                MainScreen(
                    vm = vm,
                    onOpenImport = { navController.navigate(Routes.IMPORT) },
                    onOpenManualAdd = { navController.navigate(Routes.EDIT) },
                    onOpenCourseEdit = { id ->
                        navController.navigate("${Routes.EDIT}/${Uri.encode(id)}")
                    },
                    onAddAgendaEvent = { navController.navigate(Routes.EVENT_NEW) },
                    onOpenEventEdit = { id ->
                        navController.navigate("event/edit/${Uri.encode(id)}")
                    },
                    onOpenPeriods = { navController.navigate(Routes.PERIODS) },
                    onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                    onOpenAllCourses = { navController.navigate(Routes.ALL_COURSES) },
                )
            }

            composable(Routes.IMPORT) {
                ImportHubScreen(
                    onBack = { navController.popBackStack() },
                    onEduImport = { navController.navigate(Routes.EDU) },
                    onImageImport = { navController.navigate(Routes.OCR) },
                    onManualAdd = { navController.navigate(Routes.EDIT) },
                )
            }

            composable(Routes.EDU) {
                EduImportScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onReviewReady = { navController.navigate(Routes.REVIEW) },
                )
            }

            composable(Routes.OCR) {
                OcrImportScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = {
                        vm.selectedTab = MainTab.SETTINGS
                        if (!navController.popBackStack(Routes.MAIN, inclusive = false)) {
                            navController.navigate(Routes.MAIN)
                        }
                    },
                    onReviewReady = { navController.navigate(Routes.REVIEW) },
                )
            }

            composable(Routes.REVIEW) {
                ReviewScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onEditCandidate = { index ->
                        navController.navigate("candidate/$index")
                    },
                    onImported = {
                        val popped = navController.popBackStack(Routes.MAIN, inclusive = false)
                        if (!popped) {
                            navController.navigate(Routes.MAIN) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }

            composable(Routes.EDIT) {
                val initial = vm.newCourseDraft()
                CourseEditScreen(
                    initialDraft = initial,
                    title = "添加课程",
                    subtitle = "补全课程信息与上课时间",
                    formKey = "edit-new",
                    totalWeeks = vm.settings.totalWeeks,
                    periods = vm.settings.periods,
                    saveLabel = "保存课程",
                    onSave = { draft ->
                        if (vm.upsertCourse(draft)) {
                            vm.postMessage("已保存课程")
                        }
                        // Return to the timetable whether the form was opened from the
                        // empty state or from the import hub, so the new course is visible.
                        navController.popBackStack(Routes.MAIN, inclusive = false)
                    },
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = Routes.EDIT_EXISTING,
                arguments = listOf(navArgument("courseId") { type = NavType.StringType }),
            ) { entry ->
                val courseId = entry.arguments?.getString("courseId")
                val course = vm.courses.firstOrNull { it.id == courseId }
                if (course == null) {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                } else {
                    CourseEditScreen(
                        initialDraft = course.toDraft(),
                        title = "编辑课程",
                        subtitle = "修改课程信息与上课时间",
                        formKey = "edit-${course.id}",
                        totalWeeks = vm.settings.totalWeeks,
                        periods = vm.settings.periods,
                        saveLabel = "保存修改",
                        onSave = { draft ->
                            if (vm.upsertCourse(draft)) {
                                vm.postMessage("已修改课程")
                            }
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            composable(
                route = Routes.CANDIDATE_EDIT,
                arguments = listOf(navArgument("index") { type = NavType.IntType }),
            ) { entry ->
                val index = entry.arguments?.getInt("index") ?: -1
                val candidate = vm.reviewState?.candidates?.getOrNull(index)
                if (candidate == null) {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                } else {
                    val draft = candidate.toDraft()
                    CourseEditScreen(
                        initialDraft = draft,
                        title = "编辑识别结果",
                        subtitle = "修改后会应用到核对列表",
                        formKey = "candidate-$index",
                        totalWeeks = vm.settings.totalWeeks,
                        periods = vm.settings.periods,
                        saveLabel = "保存修改",
                        onSave = { updated ->
                            vm.updateReviewCandidate(index, updated)
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            composable(Routes.PERIODS) {
                PeriodSettingsScreen(vm = vm, onBack = { navController.popBackStack() })
            }

            composable(Routes.EVENT_NEW) {
                val initial = remember {
                    val now = LocalTime.now()
                    val roundedMinutes = ((now.hour * 60 + now.minute + 29) / 30) * 30
                    val useTomorrow = roundedMinutes + 60 > 23 * 60 + 59
                    val startMinutes = if (useTomorrow) 9 * 60 else roundedMinutes
                    val endMinutes = startMinutes + 60
                    AgendaEvent(
                        title = "",
                        date = if (useTomorrow) LocalDate.now().plusDays(1) else LocalDate.now(),
                        start = LocalTime.of(startMinutes / 60, startMinutes % 60),
                        end = LocalTime.of(endMinutes / 60, endMinutes % 60),
                    )
                }
                AgendaEventEditScreen(
                    initial = initial,
                    isNew = true,
                    onSave = { event ->
                        if (vm.upsertEvent(event)) {
                            vm.postMessage("已保存日程")
                            navController.popBackStack()
                        }
                    },
                    onDelete = null,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(
                route = Routes.EVENT_EDIT,
                arguments = listOf(navArgument("eventId") { type = NavType.StringType }),
            ) { entry ->
                val eventId = entry.arguments?.getString("eventId")
                val event = vm.events.firstOrNull { it.id == eventId }
                if (event == null) {
                    // Deleting the event makes it disappear from vm.events; return to
                    // MAIN exactly once from here. onDelete must not pop as well, or a
                    // second pop removes MAIN itself and leaves a blank/black screen.
                    LaunchedEffect(Unit) {
                        if (!navController.popBackStack(Routes.MAIN, inclusive = false)) {
                            navController.navigate(Routes.MAIN) {
                                popUpTo(0) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    }
                } else {
                    AgendaEventEditScreen(
                        initial = event,
                        isNew = false,
                        onSave = { updated ->
                            if (vm.upsertEvent(updated)) {
                                vm.postMessage("已修改日程")
                                navController.popBackStack()
                            }
                        },
                        onDelete = {
                            vm.deleteEvent(event.id)
                            vm.postMessage("已删除日程")
                            // The event == null branch above pops back to MAIN once.
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            composable(Routes.DIAGNOSTICS) {
                NotificationDiagnosticsScreen(vm = vm, onBack = { navController.popBackStack() })
            }

            composable(Routes.ALL_COURSES) {
                AllCoursesScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onOpenCourseEdit = { id ->
                        navController.navigate("${Routes.EDIT}/${Uri.encode(id)}")
                    },
                    onOpenImport = { navController.navigate(Routes.IMPORT) },
                    onOpenManualAdd = { navController.navigate(Routes.EDIT) },
                )
            }
        }

        vm.autoUpdate?.let { latest ->
            AutoUpdateDialog(
                latest = latest,
                currentVersion = BuildConfig.VERSION_NAME,
                onUpdate = { vm.openUpdateFromAutoPrompt() },
                onDismiss = { vm.dismissAutoUpdatePrompt() },
            )
        }
    }
}
