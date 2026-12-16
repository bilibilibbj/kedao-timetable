package com.kedao.timetable.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.R
import com.kedao.timetable.data.DEFAULT_PERIOD_COUNT
import com.kedao.timetable.data.MAX_PERIOD_COUNT
import com.kedao.timetable.data.PeriodTime
import com.kedao.timetable.ui.components.KedaoTopBar
import com.kedao.timetable.ui.components.KedaoTimePickerDialog

private enum class PeriodTimeField { START, END }

@Composable
fun PeriodSettingsScreen(
    vm: AppViewModel,
    onBack: () -> Unit,
) {
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editingField by remember { mutableStateOf(PeriodTimeField.START) }
    var showResetConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            KedaoTopBar(
                title = "节次时间",
                subtitle = "修改后会同步到课表、倒计时与提醒",
                onBack = onBack,
            )
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "hint") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_info),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "课岛默认使用 ${DEFAULT_PERIOD_COUNT} 节课的作息模板。点击每一节的开始或结束时间即可修改，也可以用上方的加减调整课程总节数；进行中的提醒会按新的时间重新安排。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
            item(key = "period_count") {
                val count = vm.settings.periods.size
                val maxUsed = vm.courses.maxOfOrNull { it.endPeriod } ?: 0
                val canDecrease = count > 1 && count > maxUsed
                val canIncrease = count < MAX_PERIOD_COUNT
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_schedule),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "课程总节数",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                when {
                                    maxUsed >= count -> "已有课程使用到第 $maxUsed 节，请先调整这些课程，再减少总节数"
                                    else -> "可在 1 至 $MAX_PERIOD_COUNT 节之间调整"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { vm.setPeriodCount(count - 1) },
                            enabled = canDecrease,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_remove),
                                contentDescription = "减少课程总节数",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            count.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        IconButton(
                            onClick = { vm.setPeriodCount(count + 1) },
                            enabled = canIncrease,
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_add),
                                contentDescription = "增加课程总节数",
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            item(key = "periods") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        vm.settings.periods.forEachIndexed { index, period ->
                            PeriodRow(
                                index = index,
                                period = period,
                                onEditStart = {
                                    editingField = PeriodTimeField.START
                                    editingIndex = index
                                },
                                onEditEnd = {
                                    editingField = PeriodTimeField.END
                                    editingIndex = index
                                },
                            )
                            if (index != vm.settings.periods.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 58.dp, end = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                                )
                            }
                        }
                    }
                }
            }
            item(key = "reset") {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(onClick = { showResetConfirm = true }) {
                        Text("恢复默认作息时间")
                    }
                }
            }
        }
    }

    val index = editingIndex
    if (index != null) {
        val period = vm.settings.periods.getOrNull(index)
        if (period != null) {
            val editingStart = editingField == PeriodTimeField.START
            KedaoTimePickerDialog(
                title = if (editingStart) {
                    "第 ${index + 1} 节开始时间"
                } else {
                    "第 ${index + 1} 节结束时间"
                },
                initial = if (editingStart) period.start else period.end,
                onDismiss = { editingIndex = null },
                onConfirm = { picked ->
                    if (editingStart) {
                        vm.updatePeriod(index, picked, period.end)
                    } else {
                        vm.updatePeriod(index, period.start, picked)
                    }
                    editingIndex = null
                },
                validate = { picked ->
                    if (editingStart) {
                        if (picked >= period.end) "开始时间必须早于结束时间" else null
                    } else {
                        if (picked <= period.start) "结束时间必须晚于开始时间" else null
                    }
                },
            )
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("恢复默认作息时间？") },
            text = {
                Text(
                    "节次时间会恢复为课岛默认模板（默认 ${DEFAULT_PERIOD_COUNT} 节；若已有课程使用到更后面的节次，会自动补齐）。课程与提醒设置不会改变。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    vm.resetPeriods()
                    showResetConfirm = false
                }) { Text("恢复默认") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PeriodRow(
    index: Int,
    period: PeriodTime,
    onEditStart: () -> Unit,
    onEditEnd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                (index + 1).toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "第 ${index + 1} 节",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PeriodTimePill(
                    text = period.startLabel,
                    description = "第 ${index + 1} 节开始时间 ${period.startLabel}",
                    onClick = onEditStart,
                )
                Text(
                    "—",
                    modifier = Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PeriodTimePill(
                    text = period.endLabel,
                    description = "第 ${index + 1} 节结束时间 ${period.endLabel}",
                    onClick = onEditEnd,
                )
            }
        }
    }
}

@Composable
private fun PeriodTimePill(
    text: String,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Medium,
        )
    }
}
