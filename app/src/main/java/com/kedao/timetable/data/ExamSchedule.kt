package com.kedao.timetable.data

import java.time.LocalDate
import java.time.LocalTime

/** Formats an ISO exam date as e.g. "2027年1月5日 周二". */
fun formatExamDateLabel(isoDate: String): String {
    val date = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return isoDate
    return "${date.year}年${date.monthValue}月${date.dayOfMonth}日 ${ScheduleLogic.weekdayShort(date)}"
}

/** Date + optional time range, or null when no exam date has been added. */
fun Course.examDateTimeLabel(): String? {
    if (examDate.isBlank()) return null
    val dateLabel = formatExamDateLabel(examDate)
    val timeLabel = when {
        examStart.isBlank() -> ""
        examEnd.isNotBlank() && examEnd != examStart -> "$examStart–$examEnd"
        else -> examStart
    }
    return if (timeLabel.isBlank()) dateLabel else "$dateLabel $timeLabel"
}

/** Date/time plus optional exam location, used in lists. */
fun Course.examSummaryLabel(): String? =
    examDateTimeLabel()?.let { label ->
        val place = examLocation.trim()
        if (place.isBlank()) label else "$label · $place"
    }

fun Course.hasExamSchedule(): Boolean = examDateTimeLabel() != null

/**
 * Returns a user-facing error, or null when the inputs are valid. Only the exam date
 * is required; start/end times are optional. An end time requires a start time.
 */
fun validateExamSchedule(date: String, start: String, end: String): String? {
    if (date.isBlank()) return "请选择考试日期。"
    if (runCatching { LocalDate.parse(date) }.isFailure) return "考试日期格式不正确。"
    if (start.isBlank()) {
        return if (end.isNotBlank()) "设置结束时间前请先选择开始时间。" else null
    }
    val startTime = runCatching { LocalTime.parse(start) }.getOrNull()
        ?: return "开始时间格式不正确。"
    if (end.isNotBlank()) {
        val endTime = runCatching { LocalTime.parse(end) }.getOrNull()
            ?: return "结束时间格式不正确。"
        if (!endTime.isAfter(startTime)) return "结束时间必须晚于开始时间。"
    }
    return null
}
