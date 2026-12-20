package com.kedao.timetable.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.kedao.timetable.R
import com.kedao.timetable.data.CourseDraft
import com.kedao.timetable.data.isValid
import com.kedao.timetable.ui.components.CourseEditorForm
import com.kedao.timetable.ui.components.KedaoTopBar

private val CourseDraftSaver = listSaver<CourseDraft, Any>(
    save = {
        listOf(
            it.id.orEmpty(),
            it.name,
            it.teacher,
            it.location,
            it.dayOfWeek,
            it.startPeriod,
            it.endPeriod,
            it.weeks.toIntArray(),
            it.colorIndex,
            it.note,
            it.examDate,
            it.examStart,
            it.examEnd,
            it.examLocation,
        )
    },
    restore = { values ->
        CourseDraft(
            id = (values[0] as String).ifBlank { null },
            name = values[1] as String,
            teacher = values[2] as String,
            location = values[3] as String,
            dayOfWeek = values[4] as Int,
            startPeriod = values[5] as Int,
            endPeriod = values[6] as Int,
            weeks = (values[7] as IntArray).toSet(),
            colorIndex = values[8] as Int,
            note = values[9] as String,
            examDate = values.getOrNull(10) as? String ?: "",
            examStart = values.getOrNull(11) as? String ?: "",
            examEnd = values.getOrNull(12) as? String ?: "",
            examLocation = values.getOrNull(13) as? String ?: "",
        )
    },
)

@Composable
fun CourseEditScreen(
    initialDraft: CourseDraft,
    title: String,
    subtitle: String,
    formKey: String,
    totalWeeks: Int,
    periods: List<com.kedao.timetable.data.PeriodTime>,
    saveLabel: String,
    onSave: (CourseDraft) -> Unit,
    onBack: () -> Unit,
) {
    var draft by rememberSaveable(formKey, stateSaver = CourseDraftSaver) {
        mutableStateOf(initialDraft)
    }
    var showErrors by rememberSaveable(formKey) { mutableStateOf(false) }
    val maxPeriod = periods.size.coerceAtLeast(1)
    val valid = draft.isValid(maxPeriod)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            KedaoTopBar(
                title = title,
                subtitle = subtitle,
                onBack = onBack,
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    if (showErrors && !valid) {
                        Text(
                            "请补全必填项：课程名称与至少一个上课周次",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    Button(
                        onClick = {
                            if (!draft.isValid(maxPeriod)) {
                                showErrors = true
                            } else {
                                onSave(draft)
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
                        Text(saveLabel)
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
            CourseEditorForm(
                draft = draft,
                totalWeeks = totalWeeks,
                periods = periods,
                onDraftChange = { draft = it },
                showErrors = showErrors,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}
