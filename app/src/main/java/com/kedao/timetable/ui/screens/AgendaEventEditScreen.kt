package com.kedao.timetable.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedao.timetable.R
import com.kedao.timetable.data.AgendaEvent
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.data.autoColorIndex
import com.kedao.timetable.ui.components.KedaoTopBar
import com.kedao.timetable.ui.components.KedaoTimePickerDialog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private enum class EventTimeField { START, END }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgendaEventEditScreen(
    initial: AgendaEvent,
    isNew: Boolean,
    onSave: (AgendaEvent) -> Unit,
    onDelete: (() -> Unit)?,
    onBack: () -> Unit,
) {
    var title by rememberSaveable(initial.id) { mutableStateOf(initial.title) }
    var dateEpochDay by rememberSaveable(initial.id) { mutableLongStateOf(initial.date.toEpochDay()) }
    var startMinute by rememberSaveable(initial.id) {
        mutableIntStateOf(initial.start.hour * 60 + initial.start.minute)
    }
    var endMinute by rememberSaveable(initial.id) {
        mutableIntStateOf(initial.end.hour * 60 + initial.end.minute)
    }
    var location by rememberSaveable(initial.id) { mutableStateOf(initial.location) }
    var note by rememberSaveable(initial.id) { mutableStateOf(initial.note) }
    var showErrors by rememberSaveable(initial.id) { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var editingTime by remember { mutableStateOf<EventTimeField?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val date = LocalDate.ofEpochDay(dateEpochDay)
    val start = LocalTime.of(startMinute / 60, startMinute % 60)
    val end = LocalTime.of(endMinute / 60, endMinute % 60)
    val dateValid = !isNew || date >= LocalDate.now()
    val valid = title.isNotBlank() && end > start && dateValid

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            KedaoTopBar(
                title = if (isNew) "添加日程" else "编辑日程",
                subtitle = "显示在「今日」模块，并按设置提前提醒",
                onBack = onBack,
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    if (showErrors && !valid) {
                        Text(
                            "请填写日程名称，选择今天或之后的日期，并确保结束时间晚于开始时间。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Button(
                        onClick = {
                            if (!valid) {
                                showErrors = true
                            } else {
                                onSave(
                                    AgendaEvent(
                                        id = initial.id,
                                        title = title.trim(),
                                        date = date,
                                        start = start,
                                        end = end,
                                        location = location.trim(),
                                        note = note.trim(),
                                        colorIndex = if (isNew) autoColorIndex(title.trim()) else initial.colorIndex,
                                    )
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        Text(if (isNew) "保存日程" else "保存修改")
                    }
                }
            }
        },
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 20.dp),
        ) {
            Text(
                "日程信息",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("日程名称") },
                placeholder = { Text("例如：小组讨论、取快递、复习高数") },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_event_note), contentDescription = null)
                },
                singleLine = true,
                isError = showErrors && title.isBlank(),
                shape = RoundedCornerShape(16.dp),
            )
            if (showErrors && title.isBlank()) {
                Text(
                    "请填写日程名称",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Icon(
                    painterResource(R.drawable.ic_calendar_today),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                    Text(
                        "日期",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "${ScheduleLogic.formatFullDate(date)} · ${ScheduleLogic.weekdayShort(date)}",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TimeFieldButton(
                    label = "开始时间",
                    time = start.format(com.kedao.timetable.data.CLOCK_FORMAT),
                    onClick = { editingTime = EventTimeField.START },
                    modifier = Modifier.weight(1f),
                )
                TimeFieldButton(
                    label = "结束时间",
                    time = end.format(com.kedao.timetable.data.CLOCK_FORMAT),
                    onClick = { editingTime = EventTimeField.END },
                    modifier = Modifier.weight(1f),
                )
            }
            if (showErrors && end <= start) {
                Text(
                    "结束时间必须晚于开始时间",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_notifications_active),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "保存后会在开始前按「提前提醒」设置发送通知，可在设置中关闭。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("地点（选填）") },
                placeholder = { Text("例如：图书馆 3 楼") },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_location_on), contentDescription = null)
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp),
                label = { Text("备注（选填）") },
                placeholder = { Text("还可以写点什么…") },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_edit_note), contentDescription = null)
                },
                shape = RoundedCornerShape(16.dp),
            )
            if (!isNew && onDelete != null) {
                Spacer(Modifier.height(14.dp))
                TextButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("删除此日程", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { millis ->
                        dateEpochDay = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    }
                    showDatePicker = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            },
        ) {
            DatePicker(state = state, showModeToggle = false)
        }
    }

    editingTime?.let { field ->
        val initialTime = if (field == EventTimeField.START) start else end
        KedaoTimePickerDialog(
            title = if (field == EventTimeField.START) "开始时间" else "结束时间",
            initial = initialTime,
            onDismiss = { editingTime = null },
            onConfirm = { picked ->
                val minutes = picked.hour * 60 + picked.minute
                if (field == EventTimeField.START) startMinute = minutes else endMinute = minutes
                editingTime = null
            },
        )
    }

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("删除这个日程？") },
            text = { Text("删除后无法恢复，今日模块将不再显示这个日程。") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun TimeFieldButton(
    label: String,
    time: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(16.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Icon(
            painterResource(R.drawable.ic_schedule),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(time, style = MaterialTheme.typography.titleMedium)
        }
    }
}
