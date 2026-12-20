package com.kedao.timetable.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.R
import com.kedao.timetable.data.Course
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.examSummaryLabel
import com.kedao.timetable.ui.components.CourseDetailSheet
import com.kedao.timetable.ui.components.KedaoTopBar
import com.kedao.timetable.ui.theme.coursePalette

/**
 * Opened from the Settings brand card: lists every course and reuses the regular
 * CourseDetailSheet for details, exam-time editing, course editing and deletion.
 */
@Composable
fun AllCoursesScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
    onOpenCourseEdit: (String) -> Unit,
    onOpenImport: () -> Unit,
    onOpenManualAdd: () -> Unit,
) {
    var selectedCourse by remember { mutableStateOf<Course?>(null) }
    val courses = vm.courses

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            KedaoTopBar(
                title = "所有课程",
                subtitle = if (courses.isEmpty()) {
                    "还没有课程"
                } else {
                    "共 ${courses.size} 门 · ${ScheduleLogic.termLabel(vm.settings.semesterStart)}"
                },
                onBack = onBack,
            )
        },
    ) { inner ->
        if (courses.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_school),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(54.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    "还没有课程",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "导入课表或手动添加课程后，这里会列出全部课程，也可以为每门课程添加考试时间。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onOpenImport, shape = RoundedCornerShape(14.dp)) {
                        Text("去导入")
                    }
                    OutlinedButton(onClick = onOpenManualAdd, shape = RoundedCornerShape(14.dp)) {
                        Text("手动添加")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(inner),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "hint") {
                    Text(
                        "点击课程查看详情，可为每门课程添加或修改考试时间。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                    )
                }
                items(courses, key = { it.id }) { course ->
                    CourseListCard(
                        course = course,
                        periods = vm.settings.periods,
                        onClick = { selectedCourse = course },
                    )
                }
            }
        }
    }

    val current = selectedCourse?.let { selected ->
        vm.courses.firstOrNull { it.id == selected.id }
    }
    if (current != null) {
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

@Composable
private fun CourseListCard(
    course: Course,
    periods: List<com.kedao.timetable.data.PeriodTime>,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val palette = coursePalette(course.colorIndex)
    val schedule = buildString {
        append(ScheduleLogic.weekdayShort(course.dayOfWeek))
        append(" · ")
        append(ScheduleLogic.periodLabel(course.startPeriod, course.endPeriod))
        append(" · ")
        append(
            ScheduleLogic.periodRangeLabel(
                periods = periods,
                startPeriod = course.startPeriod,
                endPeriod = course.endPeriod,
            )
        )
    }
    val teacherPlace = listOf(course.teacher.trim(), course.location.trim())
        .filter { it.isNotBlank() }
        .joinToString(" · ")
    val exam = course.examSummaryLabel()

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colors.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(palette.container),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    course.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (teacherPlace.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        teacherPlace,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    schedule,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (exam != null) {
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_event_note),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "考试：$exam",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                painterResource(R.drawable.ic_chevron_right),
                contentDescription = "查看课程详情",
                tint = colors.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(22.dp),
            )
        }
    }
}
