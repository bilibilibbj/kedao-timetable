package com.kedao.timetable.data

import java.time.LocalDate

/**
 * A complete, realistic timetable used by "载入示例课表". The semester is positioned so
 * that the current week is week 15, which keeps the demo lively regardless of the date
 * on which it is loaded.
 */
fun demoSnapshot(today: LocalDate = LocalDate.now()): TimetableSnapshot {
    val semesterStart = defaultSemesterStart(today).minusWeeks(14)
    val settings = AppSettings(
        semesterStart = semesterStart,
        totalWeeks = 20,
        showWeekend = true,
        dynamicColor = false,
        themeMode = ThemeMode.SYSTEM,
        remindersEnabled = true,
        reminderMinutes = 15,
        periods = defaultPeriods(),
        lastEduUrl = "",
    )
    val all = (1..16).toSet()
    val later = (2..16).toSet()
    val odd = (1..16 step 2).toSet()
    val even = (2..16 step 2).toSet()
    val fromWeek5 = (5..16).toSet()
    val fromWeek3 = (3..16).toSet()

    val courses = listOf(
        demoCourse("demo-01", "高等数学A", "张明", "教A-101", 1, 1, 2, all, 0),
        demoCourse("demo-02", "大学英语", "王琳", "文科楼B-305", 1, 5, 6, odd, 2),
        demoCourse("demo-03", "程序设计基础", "陈晨", "实验楼C-402", 1, 9, 10, all, 4),
        demoCourse("demo-04", "数学分析", "李华", "教A-203", 2, 3, 4, all, 0),
        demoCourse("demo-05", "大学体育", "赵强", "田径场", 2, 7, 8, all, 1),
        demoCourse("demo-06", "心理健康教育", "何静", "教C-105", 2, 9, 10, fromWeek3, 7),
        demoCourse("demo-07", "高等数学A", "张明", "教A-101", 3, 1, 2, all, 0),
        demoCourse("demo-08", "中国近现代史纲要", "刘芳", "教B-102", 3, 3, 4, all, 3),
        demoCourse("demo-09", "程序设计基础实验", "陈晨", "实验楼C-402", 3, 7, 8, later, 4),
        demoCourse("demo-10", "概率论与数理统计", "周宁", "教A-305", 4, 1, 2, all, 5),
        demoCourse("demo-11", "大学英语", "王琳", "文科楼B-305", 4, 3, 4, even, 2),
        demoCourse("demo-12", "马克思主义基本原理", "孙浩", "教B-201", 4, 5, 6, all, 6),
        demoCourse("demo-13", "数学分析", "李华", "教A-203", 5, 1, 2, all, 0),
        demoCourse("demo-14", "程序设计基础", "陈晨", "实验楼C-402", 5, 3, 4, all, 4),
        demoCourse("demo-15", "创新创业实践", "吴桐", "创客空间", 5, 7, 8, fromWeek5, 5),
        demoCourse("demo-16", "创新创业实践", "吴桐", "创客空间", 6, 3, 4, fromWeek5, 5),
        demoCourse("demo-17", "书法鉴赏", "林溪", "艺术楼D-201", 6, 7, 8, all, 3),
    )
    return TimetableSnapshot(
        courses = courses.sortedWith(compareBy<Course> { it.dayOfWeek }.thenBy { it.startPeriod }.thenBy { it.name }),
        settings = settings,
    )
}

private fun demoCourse(
    id: String,
    name: String,
    teacher: String,
    location: String,
    dayOfWeek: Int,
    startPeriod: Int,
    endPeriod: Int,
    weeks: Set<Int>,
    colorIndex: Int,
) = Course(
    id = id,
    name = name,
    teacher = teacher,
    location = location,
    dayOfWeek = dayOfWeek,
    startPeriod = startPeriod,
    endPeriod = endPeriod,
    weeks = weeks,
    colorIndex = colorIndex,
)
