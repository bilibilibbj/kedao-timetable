package com.kedao.timetable.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kedao.timetable.AppViewModel
import com.kedao.timetable.R
import com.kedao.timetable.data.AgendaEvent
import com.kedao.timetable.data.CourseSession
import com.kedao.timetable.data.ScheduleLogic
import com.kedao.timetable.ui.components.IslandEmblem
import com.kedao.timetable.ui.components.IslandMark
import com.kedao.timetable.ui.theme.coursePalette
import kotlinx.coroutines.delay
import java.time.ZoneId

@Composable
fun TodayScreen(
    vm: AppViewModel,
    onCourseClick: (com.kedao.timetable.data.Course) -> Unit,
    onEventClick: (String) -> Unit,
    onImportClick: () -> Unit,
    onAddEvent: () -> Unit,
) {
    val todayEvents = remember(vm.events, vm.today) { vm.eventsOn(vm.today) }
    val upcomingEvents = remember(vm.events, vm.today) { vm.eventsAfter(vm.today) }
    if (vm.courses.isEmpty() && todayEvents.isEmpty() && upcomingEvents.isEmpty()) {
        TodayEmpty(onImportClick = onImportClick, onAddEvent = onAddEvent)
        return
    }

    val nowMillis by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis()
        }
    }
    val sessions = remember(vm.courses, vm.settings, vm.today) { vm.sessionsFor(vm.today) }
    val tomorrowFirst = remember(vm.courses, vm.settings, vm.today) {
        vm.sessionsFor(vm.today.plusDays(1)).firstOrNull()
    }
    val active = sessions.firstOrNull { nowMillis in it.startMillis until it.endMillis }
    val next = sessions.firstOrNull { it.startMillis > nowMillis }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hero") {
            TodayHero(
                vm = vm,
                active = active,
                next = next,
                sessions = sessions,
                tomorrowFirst = tomorrowFirst,
                nowMillis = nowMillis,
                onCourseClick = onCourseClick,
            )
        }
        if (todayEvents.isNotEmpty()) {
            item(key = "events_header") {
                TodaySectionHeader("今日日程", "${todayEvents.size} 项")
            }
            items(todayEvents, key = { "event-${it.id}" }) { event ->
                TodayEventRow(
                    event = event,
                    nowMillis = nowMillis,
                    onClick = { onEventClick(event.id) },
                )
            }
        }
        if (sessions.isNotEmpty()) {
            item(key = "section") {
                TodaySectionHeader("今日课程", "${sessions.size} 节")
            }
            items(sessions, key = { "${it.course.id}@${it.date}" }) { session ->
                TodaySessionRow(
                    session = session,
                    settings = vm.settings,
                    nowMillis = nowMillis,
                    onClick = { onCourseClick(session.course) },
                )
            }
        }
        if (upcomingEvents.isNotEmpty()) {
            item(key = "upcoming_header") {
                TodaySectionHeader("即将到来", "${upcomingEvents.size} 项")
            }
            items(upcomingEvents, key = { "upcoming-${it.id}" }) { event ->
                UpcomingEventRow(event = event, onClick = { onEventClick(event.id) })
            }
        }
    }
}

@Composable
private fun TodayEmpty(
    onImportClick: () -> Unit,
    onAddEvent: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        IslandEmblem(size = 168.dp)
        Spacer(Modifier.height(22.dp))
        Text("还没有课程", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "导入课表后，这里会显示今天的课程和下一节课的倒计时；也可以手动添加自己的日程。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onImportClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("去导入课表")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onAddEvent,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("添加日程")
        }
    }
}

@Composable
private fun TodaySectionHeader(title: String, count: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            count,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TodayEventRow(
    event: AgendaEvent,
    nowMillis: Long,
    onClick: () -> Unit,
) {
    val palette = coursePalette(event.colorIndex)
    val startMillis = event.date.atTime(event.start).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val endMillis = event.date.atTime(event.end).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val isPast = nowMillis >= endMillis
    val isCurrent = nowMillis in startMillis until endMillis
    val shape = RoundedCornerShape(20.dp)
    val containerColor = when {
        isCurrent -> MaterialTheme.colorScheme.primaryContainer
        isPast -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isPast) 0.72f else 1f),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .width(48.dp)
                .padding(top = 12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(event.startLabel, style = MaterialTheme.typography.titleSmall)
            Text(
                event.endLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .width(24.dp)
                .padding(top = 16.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isPast) MaterialTheme.colorScheme.outlineVariant else palette.accent),
            )
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(shape)
                .clickable(onClick = onClick),
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)) else null,
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        event.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when {
                        isCurrent -> Text(
                            "进行中",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp, top = 3.dp),
                        )
                        isPast -> Text(
                            "已结束",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, top = 3.dp),
                        )
                    }
                }
                val detail = buildString {
                    if (event.location.isNotBlank()) append(event.location)
                    if (event.note.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(event.note)
                    }
                }
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCurrent) contentColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun UpcomingEventRow(
    event: AgendaEvent,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.width(58.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "${event.date.monthValue}月",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                "${event.date.dayOfMonth}日",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                ScheduleLogic.weekdayShort(event.date),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                event.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append(event.startLabel)
                    append(" - ")
                    append(event.endLabel)
                    if (event.location.isNotBlank()) {
                        append(" · ")
                        append(event.location)
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = "编辑日程",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun TodayHero(
    vm: AppViewModel,
    active: CourseSession?,
    next: CourseSession?,
    sessions: List<CourseSession>,
    tomorrowFirst: CourseSession?,
    nowMillis: Long,
    onCourseClick: (com.kedao.timetable.data.Course) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(30.dp)
    val label: String
    val title: String
    val details: String
    val timeText: String
    val countdownText: String?
    val progress: Float?
    val heroCourse: CourseSession?

    when {
        active != null -> {
            label = "正在上课"
            title = active.course.name
            details = buildString {
                if (active.course.location.isNotBlank()) append(active.course.location)
                if (active.course.teacher.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(active.course.teacher)
                }
            }
            timeText = ScheduleLogic.periodRangeLabel(vm.settings.periods, active.course.startPeriod, active.course.endPeriod)
            countdownText = "距离下课还有 ${ScheduleLogic.humanCountdown(active.endMillis, nowMillis)}"
            progress = ScheduleLogic.progress(nowMillis, active.startMillis, active.endMillis)
            heroCourse = active
        }
        next != null -> {
            label = "下一节"
            title = next.course.name
            details = buildString {
                if (next.course.location.isNotBlank()) append(next.course.location)
                if (next.course.teacher.isNotBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(next.course.teacher)
                }
            }
            timeText = ScheduleLogic.periodRangeLabel(vm.settings.periods, next.course.startPeriod, next.course.endPeriod)
            countdownText = "距离上课还有 ${ScheduleLogic.humanCountdown(next.startMillis, nowMillis)}"
            progress = null
            heroCourse = next
        }
        sessions.isNotEmpty() -> {
            label = "今日已下课"
            title = "今天的课结束啦"
            details = "${sessions.size} 节课已全部结束，辛苦啦"
            timeText = tomorrowFirst?.let { "明天第一节：${it.course.name} · ${ScheduleLogic.periodRangeLabel(vm.settings.periods, it.course.startPeriod, it.course.endPeriod)}" } ?: "明天没有课，好好休息"
            countdownText = null
            progress = null
            heroCourse = null
        }
        else -> {
            label = "今天没课"
            title = "今天没有课"
            details = "给自己充充电，或者看看本周的其他安排"
            timeText = tomorrowFirst?.let { "明天第一节：${it.course.name} · ${ScheduleLogic.periodRangeLabel(vm.settings.periods, it.course.startPeriod, it.course.endPeriod)}" } ?: "明天也没有课，享受空闲时光"
            countdownText = null
            progress = null
            heroCourse = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.primary)
            .then(
                if (heroCourse != null) {
                    Modifier.clickable { onCourseClick(heroCourse.course) }
                } else {
                    Modifier
                }
            ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = colors.onPrimary.copy(alpha = 0.08f),
                radius = size.height * 0.72f,
                center = Offset(size.width * 0.94f, size.height * 0.12f),
            )
            drawCircle(
                color = colors.onPrimary.copy(alpha = 0.06f),
                radius = size.width * 0.38f,
                center = Offset(size.width * 0.08f, size.height * 1.05f),
            )
        }
        Column(Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.onPrimary.copy(alpha = 0.14f),
                    contentColor = colors.onPrimary,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                IslandMark(
                    modifier = Modifier.size(78.dp),
                    islandColor = colors.onPrimary.copy(alpha = 0.92f),
                    sunColor = colors.tertiaryContainer,
                    waveColor = colors.onPrimary.copy(alpha = 0.4f),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onPrimary,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (details.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimary.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(18.dp))
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = colors.onPrimary,
                    trackColor = colors.onPrimary.copy(alpha = 0.2f),
                    drawStopIndicator = {},
                )
                Spacer(Modifier.height(14.dp))
            }
            if (countdownText != null) {
                Text(
                    countdownText,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onPrimary,
                )
            }
            Spacer(Modifier.height(if (countdownText == null) 0.dp else 4.dp))
            Text(
                timeText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onPrimary.copy(alpha = 0.78f),
            )
        }
    }
}

@Composable
private fun TodaySessionRow(
    session: CourseSession,
    settings: com.kedao.timetable.data.AppSettings,
    nowMillis: Long,
    onClick: () -> Unit,
) {
    val palette = coursePalette(session.course.colorIndex)
    val isPast = nowMillis >= session.endMillis
    val isCurrent = nowMillis in session.startMillis until session.endMillis
    val shape = RoundedCornerShape(20.dp)
    val containerColor = when {
        isCurrent -> MaterialTheme.colorScheme.primaryContainer
        isPast -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val start = settings.periods.getOrNull(session.course.startPeriod - 1)?.startLabel.orEmpty()
    val end = settings.periods.getOrNull(session.course.endPeriod - 1)?.endLabel.orEmpty()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (isPast) 0.72f else 1f),
        verticalAlignment = Alignment.Top,
    ) {
        Column(
            modifier = Modifier
                .width(48.dp)
                .padding(top = 12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                start,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                end,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(
            modifier = Modifier
                .width(24.dp)
                .padding(top = 16.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (isPast) MaterialTheme.colorScheme.outlineVariant else palette.accent),
            )
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .clip(shape)
                .clickable(onClick = onClick),
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            border = if (isCurrent) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)) else null,
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        session.course.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isCurrent) {
                        Text(
                            "进行中",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp, top = 3.dp),
                        )
                    } else if (isPast) {
                        Text(
                            "已结束",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, top = 3.dp),
                        )
                    }
                }
                val detail = buildString {
                    if (session.course.location.isNotBlank()) append(session.course.location)
                    if (session.course.teacher.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(session.course.teacher)
                    }
                }
                if (detail.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCurrent) contentColor.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
