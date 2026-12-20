package com.kedao.timetable

import com.kedao.timetable.data.Course
import com.kedao.timetable.data.examDateTimeLabel
import com.kedao.timetable.data.examSummaryLabel
import com.kedao.timetable.data.hasExamSchedule
import com.kedao.timetable.data.toCourse
import com.kedao.timetable.data.toDraft
import com.kedao.timetable.data.validateExamSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamScheduleTest {
    private val base = Course(
        id = "c1",
        name = "数学分析",
        teacher = "李华",
        location = "教A-203",
        dayOfWeek = 1,
        startPeriod = 1,
        endPeriod = 2,
        weeks = setOf(1, 2, 3),
    )

    @Test
    fun `formats exam date, time range and location`() {
        val course = base.copy(
            examDate = "2027-01-05",
            examStart = "09:00",
            examEnd = "11:00",
            examLocation = "教A-101",
        )
        assertEquals("2027年1月5日 周二 09:00–11:00", course.examDateTimeLabel())
        assertEquals("2027年1月5日 周二 09:00–11:00 · 教A-101", course.examSummaryLabel())
        assertTrue(course.hasExamSchedule())
    }

    @Test
    fun `handles no exam and optional end time`() {
        assertNull(base.examDateTimeLabel())
        assertNull(base.examSummaryLabel())
        assertFalse(base.hasExamSchedule())

        val singlePoint = base.copy(examDate = "2027-01-05", examStart = "14:30")
        assertEquals("2027年1月5日 周二 14:30", singlePoint.examDateTimeLabel())
        assertEquals("2027年1月5日 周二 14:30", singlePoint.examSummaryLabel())

        val dateOnly = base.copy(examDate = "2027-01-05")
        assertEquals("2027年1月5日 周二", dateOnly.examDateTimeLabel())
        assertEquals("2027年1月5日 周二", dateOnly.examSummaryLabel())

        val malformedDate = base.copy(examDate = "not-a-date", examStart = "09:00")
        assertEquals("not-a-date 09:00", malformedDate.examDateTimeLabel())
    }

    @Test
    fun `validates exam date and time inputs`() {
        assertEquals("请选择考试日期。", validateExamSchedule("", "09:00", ""))
        assertEquals("设置结束时间前请先选择开始时间。", validateExamSchedule("2027-01-05", "", "11:00"))
        assertEquals("结束时间必须晚于开始时间。", validateExamSchedule("2027-01-05", "11:00", "09:00"))
        assertEquals("结束时间必须晚于开始时间。", validateExamSchedule("2027-01-05", "09:00", "09:00"))
        assertNull(validateExamSchedule("2027-01-05", "", ""))
        assertNull(validateExamSchedule("2027-01-05", "09:00", ""))
        assertNull(validateExamSchedule("2027-01-05", "09:00", "11:00"))
    }

    @Test
    fun `course draft roundtrip preserves exam schedule`() {
        val original = base.copy(
            examDate = "2027-01-05",
            examStart = "09:00",
            examEnd = "11:00",
            examLocation = "教A-101",
        )
        val restored = original.toDraft().toCourse()
        assertEquals("2027-01-05", restored.examDate)
        assertEquals("09:00", restored.examStart)
        assertEquals("11:00", restored.examEnd)
        assertEquals("教A-101", restored.examLocation)
        assertEquals(original.examDateTimeLabel(), restored.examDateTimeLabel())
    }
}
