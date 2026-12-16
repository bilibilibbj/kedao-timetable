package com.kedao.timetable.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.kedao.timetable.R
import com.kedao.timetable.data.CourseDraft
import com.kedao.timetable.data.PeriodTime
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.ui.theme.coursePalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CourseEditorForm(
    draft: CourseDraft,
    totalWeeks: Int,
    periods: List<PeriodTime>,
    onDraftChange: (CourseDraft) -> Unit,
    modifier: Modifier = Modifier,
    showErrors: Boolean = false,
) {
    val weekChipCount = maxOf(totalWeeks, draft.weeks.maxOrNull() ?: 0, 1).coerceAtMost(40)
    val nameError = showErrors && draft.name.isBlank()
    val weeksError = showErrors && draft.weeks.isEmpty()
    val invalidPeriod = draft.endPeriod < draft.startPeriod
    val maxPeriod = periods.size.coerceAtLeast(1)

    Column(modifier = modifier) {
        FormSectionTitle("课程信息")
        OutlinedTextField(
            value = draft.name,
            onValueChange = { onDraftChange(draft.copy(name = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("课程名称") },
            placeholder = { Text("例如：高等数学A") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_school), contentDescription = null) },
            singleLine = true,
            isError = nameError,
            shape = RoundedCornerShape(16.dp),
        )
        if (nameError) FieldHint("请填写课程名称", error = true)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = draft.teacher,
            onValueChange = { onDraftChange(draft.copy(teacher = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("任课教师（选填）") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_person), contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = draft.location,
            onValueChange = { onDraftChange(draft.copy(location = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("上课地点（选填）") },
            placeholder = { Text("例如：教A-101") },
            leadingIcon = { Icon(painterResource(R.drawable.ic_location_on), contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )

        Spacer(Modifier.height(26.dp))
        FormSectionTitle("上课时间")
        Text(
            "星期",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (day in 1..7) {
                FilterChip(
                    selected = draft.dayOfWeek == day,
                    onClick = { onDraftChange(draft.copy(dayOfWeek = day)) },
                    label = { Text(ScheduleLogic.weekdayShort(day)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    "开始节次",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                PeriodDropdown(
                    selectedPeriod = draft.startPeriod,
                    periods = periods,
                    options = (1..maxPeriod).toList(),
                    onSelect = { selected ->
                        onDraftChange(
                            draft.copy(
                                startPeriod = selected,
                                endPeriod = maxOf(draft.endPeriod, selected),
                            )
                        )
                    },
                    contentDescription = "选择开始节次",
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "结束节次",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                PeriodDropdown(
                    selectedPeriod = draft.endPeriod.coerceAtLeast(draft.startPeriod),
                    periods = periods,
                    options = (draft.startPeriod.coerceIn(1, maxPeriod)..maxPeriod).toList(),
                    onSelect = { selected -> onDraftChange(draft.copy(endPeriod = selected)) },
                    contentDescription = "选择结束节次",
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.ic_schedule),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    ScheduleLogic.periodRangeLabel(periods, draft.startPeriod, draft.endPeriod),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (invalidPeriod) FieldHint("结束节次不能早于开始节次", error = true)

        Spacer(Modifier.height(26.dp))
        FormSectionTitle("上课周次")
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                ScheduleLogic.formatWeeks(draft.weeks),
                style = MaterialTheme.typography.titleSmall,
                color = if (weeksError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
            Text(
                "共 ${draft.weeks.size} 周",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (weeksError) FieldHint("请至少选择一个上课周次", error = true)
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AssistChip(
                onClick = { onDraftChange(draft.copy(weeks = (1..weekChipCount).toSet())) },
                label = { Text("全部") },
            )
            AssistChip(
                onClick = { onDraftChange(draft.copy(weeks = (1..weekChipCount step 2).toSet())) },
                label = { Text("单周") },
            )
            AssistChip(
                onClick = { onDraftChange(draft.copy(weeks = (2..weekChipCount step 2).toSet())) },
                label = { Text("双周") },
            )
            AssistChip(
                onClick = { onDraftChange(draft.copy(weeks = emptySet())) },
                label = { Text("清空") },
            )
        }
        Spacer(Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            for (week in 1..weekChipCount) {
                val selected = week in draft.weeks
                FilterChip(
                    selected = selected,
                    onClick = {
                        val weeks = draft.weeks.toMutableSet()
                        if (!weeks.add(week)) weeks.remove(week)
                        onDraftChange(draft.copy(weeks = weeks.toSortedSet()))
                    },
                    label = {
                        Text(
                            week.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Clip,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        }

        Spacer(Modifier.height(26.dp))
        FormSectionTitle("颜色与备注")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (index in 0 until com.kedao.timetable.data.COURSE_COLOR_COUNT) {
                val palette = coursePalette(index)
                val selected = draft.colorIndex == index
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(
                            selected = selected,
                            onClick = { onDraftChange(draft.copy(colorIndex = index)) },
                            role = Role.RadioButton,
                        )
                        .semantics {
                            contentDescription = "课程颜色 ${index + 1}" + if (selected) "，已选择" else ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(palette.container)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else palette.accent.copy(alpha = 0.5f),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(palette.accent),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = draft.note,
            onValueChange = { onDraftChange(draft.copy(note = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("备注（选填）") },
            placeholder = { Text("例如：单周线上授课，请提前查看通知") },
            minLines = 2,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun FormSectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(bottom = 12.dp),
    )
}

@Composable
private fun FieldHint(text: String, error: Boolean) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp, start = 2.dp),
    )
}

@Composable
private fun PeriodDropdown(
    selectedPeriod: Int,
    periods: List<PeriodTime>,
    options: List<Int>,
    onSelect: (Int) -> Unit,
    contentDescription: String,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .semantics { this.contentDescription = contentDescription },
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Text(
                "第${selectedPeriod}节",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            for (option in options) {
                DropdownMenuItem(
                    text = {
                        Column {
                            Text("第${option}节", style = MaterialTheme.typography.bodyLarge)
                            periods.getOrNull(option - 1)?.let { period ->
                                Text(
                                    "${period.startLabel} - ${period.endLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp),
                )
            }
        }
    }
}
