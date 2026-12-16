package com.kedao.timetable.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.MainTab
import com.kedao.timetable.R
import com.kedao.timetable.data.Course
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.ui.components.IslandEmblem
import com.kedao.timetable.ui.theme.coursePalette
import kotlinx.coroutines.delay
import java.time.LocalTime
import kotlin.math.roundToInt

private const val DAY_AXIS_WIDTH_DP = 36
private val AXIS_WIDTH = DAY_AXIS_WIDTH_DP.dp
private val ROW_HEIGHT = 62.dp
private val CARD_GAP = 3.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimetableScreen(
    vm: AppViewModel,
    onCourseClick: (Course) -> Unit,
    onImportClick: () -> Unit,
    onManualAddClick: () -> Unit,
) {
    if (vm.courses.isEmpty()) {
        EmptyTimetable(
            vm = vm,
            onImportClick = onImportClick,
            onManualAddClick = onManualAddClick,
        )
        return
    }

    var showWeekPicker by remember { mutableStateOf(false) }
    val selectedWeek = vm.selectedWeek
    val totalWeeks = vm.settings.totalWeeks
    val days = if (vm.settings.showWeekend) 7 else 5
    val weekMonday = ScheduleLogic.weekStart(vm.settings.semesterStart, selectedWeek)
    val weekCourses = remember(vm.courses, selectedWeek, days) {
        vm.courses.filter { course ->
            selectedWeek in course.weeks && course.dayOfWeek in 1..days
        }.sortedWith(compareBy<Course> { it.dayOfWeek }.thenBy { it.startPeriod }.thenBy { it.name })
    }
    val todayColumn = if (vm.selectedWeek == vm.currentWeek && vm.isInSemester) {
        vm.today.dayOfWeek.value.takeIf { it in 1..days }?.minus(1)
    } else null
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    var autoScrolled by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(vm.selectedWeek, vm.currentWeek, vm.isInSemester) {
        if (!autoScrolled && vm.isInSemester && vm.selectedWeek == vm.currentWeek) {
            val now = LocalTime.now()
            val index = vm.settings.periods.indexOfFirst { now.isBefore(it.end) }
            val targetPeriod = if (index < 0) vm.settings.periods.size else index
            val targetY = with(density) {
                (ROW_HEIGHT * (targetPeriod - 1).coerceAtLeast(0)).roundToPx()
            }
            delay(80)
            scrollState.animateScrollTo(targetY)
            autoScrolled = true
        }
    }

    Column(Modifier.fillMaxSize()) {
        WeekNavigator(
            selectedWeek = selectedWeek,
            currentWeek = vm.currentWeek,
            totalWeeks = totalWeeks,
            dateRange = ScheduleLogic.formatWeekRange(weekMonday),
            onPrevious = { vm.goToWeek(selectedWeek - 1) },
            onNext = { vm.goToWeek(selectedWeek + 1) },
            onPickWeek = { showWeekPicker = true },
        )
        if (!vm.isInSemester) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            ) {
                Text(
                    when {
                        ScheduleLogic.rawWeekNumber(vm.settings.semesterStart, vm.today) < 1 -> "还没到第 1 周，现在看到的是学期开始前的课表预览"
                        else -> "学期已经结束，现在看到的是学期最后一周的课表"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        WeekdayHeader(
            weekMonday = weekMonday,
            days = days,
            todayColumn = todayColumn,
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 12.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        )
        Surface(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(ROW_HEIGHT * vm.settings.periods.size),
                ) {
                    PeriodAxis(vm = vm)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        TimetableGrid(
                            courses = weekCourses,
                            days = days,
                            periodCount = vm.settings.periods.size,
                            todayColumn = todayColumn,
                            onCourseClick = onCourseClick,
                        )
                        if (weekCourses.isEmpty()) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 22.dp),
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                tonalElevation = 1.dp,
                            ) {
                                Text(
                                    "这一周没有课 · 享受空闲时光",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
                // Leave breathing room so the last period can scroll above the FAB.
                Spacer(Modifier.height(84.dp))
            }
        }
    }

    if (showWeekPicker) {
        WeekPickerSheet(
            vm = vm,
            onDismiss = { showWeekPicker = false },
        )
    }
}

@Composable
private fun EmptyTimetable(
    vm: AppViewModel,
    onImportClick: () -> Unit,
    onManualAddClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .padding(top = 12.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IslandEmblem(size = 158.dp)
        Spacer(Modifier.height(18.dp))
        Text(
            "把课表装进课岛",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "从教务系统一键导入，或上传课表截图识别。\n每一节课、每一个周次，都替你排得清清楚楚。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))
        Button(
            onClick = onImportClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("导入课表")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onManualAddClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_edit_note), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("手动添加课程")
        }
        TextButton(onClick = { vm.loadDemo() }) {
            Text("先载入示例课表看看")
        }
        Spacer(Modifier.height(14.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.ic_calendar_month),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "学期第 1 周从",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${ScheduleLogic.formatFullDate(vm.settings.semesterStart)} · 共 ${vm.settings.totalWeeks} 周",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                TextButton(onClick = { vm.selectedTab = MainTab.SETTINGS }) {
                    Text("去设置")
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "导入后如果周次对不上，可以在「设置 → 学期开始」里调整第 1 周的周一。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun WeekNavigator(
    selectedWeek: Int,
    currentWeek: Int,
    totalWeeks: Int,
    dateRange: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPickWeek: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevious, enabled = selectedWeek > 1) {
                Icon(
                    painterResource(R.drawable.ic_chevron_left),
                    contentDescription = "上一周",
                )
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onPickWeek),
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "第 $selectedWeek 周",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (selectedWeek == currentWeek) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "· 本周",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        painterResource(R.drawable.ic_expand_more),
                        contentDescription = "选择周次",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(onClick = onNext, enabled = selectedWeek < totalWeeks) {
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "下一周",
                )
            }
        }
        Text(
            dateRange,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun WeekdayHeader(
    weekMonday: java.time.LocalDate,
    days: Int,
    todayColumn: Int?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Spacer(Modifier.width(AXIS_WIDTH))
        for (index in 0 until days) {
            val date = weekMonday.plusDays(index.toLong())
            val isToday = index == todayColumn
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    ScheduleLogic.weekdayShort(date),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
                )
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isToday) MaterialTheme.colorScheme.primary else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        date.dayOfMonth.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isToday) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun PeriodAxis(vm: AppViewModel) {
    Column(Modifier.width(AXIS_WIDTH)) {
        repeat(vm.settings.periods.size) { index ->
            val period = vm.settings.periods.getOrNull(index)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ROW_HEIGHT),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    (index + 1).toString(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                if (period != null) {
                    Text(
                        period.startLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun TimetableGrid(
    courses: List<Course>,
    days: Int,
    periodCount: Int,
    todayColumn: Int?,
    onCourseClick: (Course) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val rowPx = with(density) { ROW_HEIGHT.toPx() }
    val gapPx = with(density) { CARD_GAP.toPx() }

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT * periodCount)
            .drawBehind {
                val dayWidth = size.width / days
                todayColumn?.let { column ->
                    drawRect(
                        color = colors.primary.copy(alpha = 0.05f),
                        topLeft = Offset(column * dayWidth, 0f),
                        size = Size(dayWidth, size.height),
                    )
                }
                for (row in 0..periodCount) {
                    val y = row * rowPx
                    drawLine(
                        color = colors.outlineVariant.copy(alpha = 0.42f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                for (column in 0..days) {
                    val x = column * dayWidth
                    drawLine(
                        color = colors.outlineVariant.copy(alpha = 0.42f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            },
        content = {
            for (course in courses) {
                val span = (course.endPeriod - course.startPeriod + 1).coerceAtLeast(1)
                CourseGridCard(
                    course = course,
                    span = span,
                    onClick = { onCourseClick(course) },
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val dayWidth = width.toFloat() / days
        val placeables = measurables.mapIndexed { index, measurable ->
            val course = courses[index]
            val span = (course.endPeriod - course.startPeriod + 1).coerceAtLeast(1)
            val cardWidth = (dayWidth - gapPx * 2f).roundToInt().coerceAtLeast(1)
            val cardHeight = (span * rowPx - gapPx * 2f).roundToInt().coerceAtLeast(1)
            measurable.measure(Constraints.fixed(cardWidth, cardHeight))
        }
        layout(width, (rowPx * periodCount).roundToInt()) {
            placeables.forEachIndexed { index, placeable ->
                val course = courses[index]
                val column = course.dayOfWeek - 1
                if (column in 0 until days) {
                    val x = (column * dayWidth + gapPx).roundToInt()
                    val y = (((course.startPeriod - 1).coerceAtLeast(0)) * rowPx + gapPx).roundToInt()
                    placeable.place(x, y)
                }
            }
        }
    }
}

@Composable
private fun CourseGridCard(
    course: Course,
    span: Int,
    onClick: () -> Unit,
) {
    val palette = coursePalette(course.colorIndex)
    val shape = RoundedCornerShape(13.dp)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(shape)
            .background(palette.container)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 5.dp),
    ) {
        Text(
            course.name,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.onContainer,
            maxLines = if (span >= 2) 3 else 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (course.location.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                course.location,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                color = palette.onContainer.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (span >= 2 && course.teacher.isNotBlank()) {
            Spacer(Modifier.height(1.dp))
            Text(
                course.teacher,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                color = palette.onContainer.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WeekPickerSheet(
    vm: AppViewModel,
    onDismiss: () -> Unit,
) {
    val totals = vm.settings.totalWeeks
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "选择周次",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                if (vm.selectedWeek != vm.currentWeek) {
                    TextButton(onClick = {
                        vm.goToCurrentWeek()
                        onDismiss()
                    }) { Text("回到本周") }
                }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (week in 1..totals) {
                    val selected = week == vm.selectedWeek
                    val isCurrent = week == vm.currentWeek
                    FilterChip(
                        selected = selected,
                        onClick = {
                            vm.goToWeek(week)
                            onDismiss()
                        },
                        label = { Text("第${week}周") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = if (isCurrent) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            labelColor = if (isCurrent) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                    )
                }
            }
        }
    }
}
