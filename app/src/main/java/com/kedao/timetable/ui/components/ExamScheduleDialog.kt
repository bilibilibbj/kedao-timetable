package com.kedao.timetable.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedao.timetable.R
import com.kedao.timetable.data.CLOCK_FORMAT
import com.kedao.timetable.data.Course
import com.kedao.timetable.data.formatExamDateLabel
import com.kedao.timetable.data.hasExamSchedule
import com.kedao.timetable.data.validateExamSchedule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private enum class ExamTimeField { START, END }

/**
 * Adds or edits one course's exam date, optional start/end time and optional location.
 * Saving with any field missing reports an inline error; clearing removes the whole
 * exam schedule for the course.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamScheduleDialog(
    course: Course,
    onDismiss: () -> Unit,
    onSave: (examDate: String, examStart: String, examEnd: String, examLocation: String) -> Unit,
    onClear: () -> Unit,
) {
    val hadExam = course.hasExamSchedule()
    var date by remember(course.id) { mutableStateOf(course.examDate) }
    var start by remember(course.id) { mutableStateOf(course.examStart) }
    var end by remember(course.id) { mutableStateOf(course.examEnd) }
    var location by remember(course.id) { mutableStateOf(course.examLocation) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingTime by remember { mutableStateOf<ExamTimeField?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (hadExam) "修改考试时间" else "添加考试时间") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    buildString {
                        append(course.name)
                        if (course.teacher.isNotBlank()) append(" · ").append(course.teacher)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_calendar_month),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.Start) {
                        Text(
                            "考试日期（必填）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (date.isBlank()) "选择日期" else formatExamDateLabel(date),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExamTimeButton(
                        label = "开始时间",
                        value = start.ifBlank { "选填" },
                        onClick = { editingTime = ExamTimeField.START },
                        modifier = Modifier.weight(1f),
                    )
                    ExamTimeButton(
                        label = "结束时间",
                        value = end.ifBlank { "选填" },
                        onClick = { editingTime = ExamTimeField.END },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (start.isNotBlank() || end.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (start.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    start = ""
                                    end = ""
                                    error = null
                                },
                            ) { Text("清除时间") }
                        }
                        if (end.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    end = ""
                                    error = null
                                },
                            ) { Text("清除结束时间") }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = location,
                    onValueChange = {
                        location = it.take(80)
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("考试地点（选填）") },
                    placeholder = { Text("例如：教A-101") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                )
                if (error != null) {
                    Text(
                        error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                    )
                }
                if (hadExam) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = onClear,
                        modifier = Modifier.align(Alignment.Start),
                    ) {
                        Text("清除考试时间", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val validation = validateExamSchedule(date, start, end)
                if (validation != null) {
                    error = validation
                } else {
                    onSave(date.trim(), start.trim(), end.trim(), location.trim())
                }
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )

    if (showDatePicker) {
        val initialDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: LocalDate.now()
        val initialMillis = initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis ?: initialMillis
                    date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toString()
                    error = null
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = pickerState, showModeToggle = false)
        }
    }

    editingTime?.let { field ->
        val startTime = runCatching { LocalTime.parse(start) }.getOrNull() ?: LocalTime.of(9, 0)
        val initial = if (field == ExamTimeField.START) {
            startTime
        } else {
            runCatching { LocalTime.parse(end) }.getOrNull()
                ?: LocalTime.of(minOf(23, startTime.hour + 1), startTime.minute)
        }
        KedaoTimePickerDialog(
            title = if (field == ExamTimeField.START) "开始时间" else "结束时间",
            initial = initial,
            onDismiss = { editingTime = null },
            onConfirm = { picked ->
                val value = picked.format(CLOCK_FORMAT)
                if (field == ExamTimeField.START) start = value else end = value
                error = null
                editingTime = null
            },
        )
    }
}

@Composable
private fun ExamTimeButton(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_schedule),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(7.dp))
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(value, style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}
