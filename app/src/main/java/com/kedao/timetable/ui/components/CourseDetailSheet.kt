package com.kedao.timetable.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedao.timetable.R
import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.data.Course
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.examDateTimeLabel
import com.kedao.timetable.ui.theme.coursePalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseDetailSheet(
    course: Course,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSaveExam: (examDate: String, examStart: String, examEnd: String, examLocation: String) -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var showExamEditor by remember { mutableStateOf(false) }
    val palette = coursePalette(course.colorIndex)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
                .navigationBarsPadding(),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.container,
                contentColor = palette.onContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        course.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = palette.onContainer,
                    )
                    val subtitle = buildString {
                        if (course.teacher.isNotBlank()) append(course.teacher)
                        if (course.location.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(course.location)
                        }
                    }
                    if (subtitle.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.onContainer.copy(alpha = 0.82f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))

            DetailRow(
                iconRes = R.drawable.ic_schedule,
                label = "上课时间",
                value = "${ScheduleLogic.weekdayLong(course.dayOfWeek)} · ${ScheduleLogic.periodLabel(course.startPeriod, course.endPeriod)}",
                supporting = ScheduleLogic.periodRangeLabel(settings.periods, course.startPeriod, course.endPeriod),
            )
            DetailRow(
                iconRes = R.drawable.ic_calendar_month,
                label = "上课周次",
                value = ScheduleLogic.formatWeeks(course.weeks),
                supporting = if (course.weeks.size > 1) "共 ${course.weeks.size} 周有课" else null,
            )
            DetailRow(
                iconRes = R.drawable.ic_location_on,
                label = "地点",
                value = course.location.ifBlank { "未填写" },
                muted = course.location.isBlank(),
            )
            DetailRow(
                iconRes = R.drawable.ic_person,
                label = "教师",
                value = course.teacher.ifBlank { "未填写" },
                muted = course.teacher.isBlank(),
            )
            val examLabel = course.examDateTimeLabel()
            val examPlace = course.examLocation.trim()
            DetailRow(
                iconRes = R.drawable.ic_event_note,
                label = "考试时间",
                value = examLabel ?: "未安排",
                supporting = when {
                    examLabel != null && examPlace.isNotBlank() -> "考试地点：$examPlace"
                    examLabel != null -> "点击下方按钮可修改"
                    else -> "点击下方按钮添加考试时间"
                },
                muted = examLabel == null,
            )
            if (course.note.isNotBlank()) {
                DetailRow(
                    iconRes = R.drawable.ic_edit_note,
                    label = "备注",
                    value = course.note,
                )
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { showExamEditor = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_event_note),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(if (examLabel != null) "修改考试时间" else "添加考试时间")
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onEdit,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_edit),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("编辑")
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("删除")
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这门课程？") },
            text = { Text("「${course.name}」会从课表中移除，对应的上课提醒也会一并取消。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }

    if (showExamEditor) {
        ExamScheduleDialog(
            course = course,
            onDismiss = { showExamEditor = false },
            onSave = { date, start, end, location ->
                onSaveExam(date, start, end, location)
                showExamEditor = false
            },
            onClear = {
                onSaveExam("", "", "", "")
                showExamEditor = false
            },
        )
    }
}

@Composable
private fun DetailRow(
    iconRes: Int,
    label: String,
    value: String,
    supporting: String? = null,
    muted: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (!supporting.isNullOrBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
