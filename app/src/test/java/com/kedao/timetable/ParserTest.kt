package com.kedao.timetable

import com.kedao.timetable.data.defaultPeriods
import com.kedao.timetable.parser.OcrBox
import com.kedao.timetable.parser.OcrLine
import com.kedao.timetable.parser.OcrPage
import com.kedao.timetable.parser.RawCell
import com.kedao.timetable.parser.RawTable
import com.kedao.timetable.parser.ScheduleParser
import com.kedao.timetable.parser.TextCourseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    // ---------------------------------------------------------------
    // Week / period primitives
    // ---------------------------------------------------------------

    @Test
    fun `parses common week formats`() {
        assertEquals((1..16).toSet(), TextCourseParser.parseWeeks("周次：1-16周"))
        assertEquals((1..15 step 2).toSet(), TextCourseParser.parseWeeks("1-16周(单)"))
        assertEquals((2..16 step 2).toSet(), TextCourseParser.parseWeeks("第2-16周（双）"))
        assertEquals((1..8).toSet() + (10..16).toSet(), TextCourseParser.parseWeeks("1-8,10-16周"))
        assertEquals(setOf(3, 4, 5, 8), TextCourseParser.parseWeeks("第3-5周、第8周"))
        assertNull(TextCourseParser.parseWeeks("周一第1-2节"))
        assertNull(TextCourseParser.parseWeeks("08:00-09:35"))
    }

    @Test
    fun `parses period labels`() {
        assertEquals(1 to 2, TextCourseParser.parsePeriodAxisLabel("第1-2节"))
        assertEquals(1 to 2, TextCourseParser.parsePeriodAxisLabel("1-2节 08:00-09:35"))
        assertEquals(1 to 2, TextCourseParser.parsePeriodAxisLabel("1-2"))
        assertEquals(3 to 3, TextCourseParser.parsePeriodAxisLabel("3"))
        assertEquals(3 to 6, TextCourseParser.parsePeriodAxisLabel("第3-6节"))
        assertNull(TextCourseParser.parsePeriodAxisLabel("08:00-09:35"))
        assertEquals(1 to 2, TextCourseParser.parseTimeRangeToPeriods("08:00-09:35", defaultPeriods()))
        assertEquals(3 to 4, TextCourseParser.parseTimeRangeToPeriods("09:55-11:30", defaultPeriods()))
    }

    @Test
    fun `parses weekday headers`() {
        assertEquals(1, TextCourseParser.parseDayHeader("周一"))
        assertEquals(1, TextCourseParser.parseDayHeader("星期一"))
        assertEquals(7, TextCourseParser.parseDayHeader("星期天"))
        assertEquals(1, TextCourseParser.parseDayHeader("周一(12月14日)"))
        assertNull(TextCourseParser.parseDayHeader("周一第1-2节"))
    }

    // ---------------------------------------------------------------
    // Cell parsing
    // ---------------------------------------------------------------

    @Test
    fun `parses a labelled cell`() {
        val text = """
            课程名称：高等数学A
            教师：张明
            周次：1-16周
            节次：1-2节
            地点：教A-101
        """.trimIndent()
        val result = TextCourseParser.parseCell(text, dayOfWeek = 3, defaultStartPeriod = 5, defaultEndPeriod = 6, defaultWeeks = 20)
        assertEquals(1, result.size)
        val course = result.first()
        assertEquals("高等数学A", course.name)
        assertEquals("张明", course.teacher)
        assertEquals("教A-101", course.location)
        assertEquals(1 to 2, course.startPeriod to course.endPeriod)
        assertEquals((1..16).toSet(), course.weeks)
        assertEquals(3, course.dayOfWeek)
        assertTrue(course.warnings.isEmpty())
    }

    @Test
    fun `parses a compact unlabelled cell`() {
        val result = TextCourseParser.parseCell(
            "大学英语\n1-16周\n文科楼B-305\n王老师",
            dayOfWeek = 2, defaultStartPeriod = 1, defaultEndPeriod = 1, defaultWeeks = 20,
        )
        assertEquals(1, result.size)
        val course = result.first()
        assertEquals("大学英语", course.name)
        assertEquals("文科楼B-305", course.location)
        assertEquals("王老师", course.teacher)
        assertEquals((1..16).toSet(), course.weeks)
    }

    @Test
    fun `parses two courses in one cell separated by a blank line`() {
        val text = """
            高等数学
            1-16周
            教A-101
            张老师

            大学英语
            2-16周(双)
            文科楼B-305
            王老师
        """.trimIndent()
        val result = TextCourseParser.parseCell(text, 1, 1, 2, 20)
        assertEquals(2, result.size)
        assertEquals("高等数学", result[0].name)
        assertEquals((1..16).toSet(), result[0].weeks)
        assertEquals("大学英语", result[1].name)
        assertEquals((2..16 step 2).toSet(), result[1].weeks)
    }

    @Test
    fun `splits repeated course labels without blank lines`() {
        val text = """
            课程名称：高等数学
            周次：1-16周
            地点：教A-101
            教师：张老师
            课程名称：大学英语
            周次：2-16周
            地点：文科楼B-305
            教师：王老师
        """.trimIndent()
        val result = TextCourseParser.parseCell(text, 1, 1, 2, 20)
        assertEquals(2, result.size)
        assertEquals(listOf("高等数学", "大学英语"), result.map { it.name })
        assertEquals("王老师", result[1].teacher)
    }

    @Test
    fun `parses OCR damaged week lines without inventing weeks for clean web cells`() {
        val ocrText = "高等数学\n1-163\n教A-101\n张老师"
        val ocrResult = TextCourseParser.parseCell(ocrText, 1, 1, 2, 20, allowLooseWeeks = true)
        assertEquals(1, ocrResult.size)
        assertEquals((1..16).toSet(), ocrResult.first().weeks)
        assertEquals("教A-101", ocrResult.first().location)
        assertTrue(ocrResult.first().warnings.isEmpty())

        val webResult = TextCourseParser.parseCell(ocrText, 1, 1, 2, 20)
        assertEquals((1..20).toSet(), webResult.first().weeks)
        assertTrue(webResult.first().warnings.isNotEmpty())
    }

    @Test
    fun `falls back to semester weeks and keeps a warning`() {
        val result = TextCourseParser.parseCell("高等数学\n教A-101\n张老师", 4, 3, 4, 20)
        assertEquals(1, result.size)
        assertEquals((1..20).toSet(), result.first().weeks)
        assertTrue(result.first().warnings.contains(TextCourseParser.WARNING_MISSING_WEEKS))
    }

    @Test
    fun `explicit periods in the cell override grid periods`() {
        val text = "课程名称：实验课\n周次：1-8周\n节次：3-4节\n地点：实验楼C-402\n教师：陈老师"
        val result = TextCourseParser.parseCell(text, 5, 1, 2, 20)
        assertEquals(3 to 4, result.first().startPeriod to result.first().endPeriod)
    }

    // ---------------------------------------------------------------
    // Web tables
    // ---------------------------------------------------------------

    @Test
    fun `parses a grid table with weekday headers`() {
        val empty = RawCell("")
        val table = RawTable(
            listOf(
                listOf("节次", "星期一", "星期二", "星期三", "星期四", "星期五").map { RawCell(it) },
                listOf(RawCell("第1-2节"), RawCell("高等数学\n1-16周\n教A-101\n张老师"), empty, empty, empty, empty),
                listOf(RawCell("第3-4节"), empty, RawCell("大学英语\n1-16周(单)\n文科楼B-305\n王老师"), empty, empty, empty),
            )
        )
        val result = ScheduleParser.parseTables(listOf(table), 20, defaultPeriods())
        assertEquals(2, result.courses.size)
        val math = result.courses.first()
        assertEquals("高等数学", math.name)
        assertEquals(1, math.dayOfWeek)
        assertEquals(1 to 2, math.startPeriod to math.endPeriod)
        assertEquals((1..16).toSet(), math.weeks)
        assertEquals("张老师", math.teacher)
        assertEquals("教A-101", math.location)
        val english = result.courses[1]
        assertEquals("大学英语", english.name)
        assertEquals(2, english.dayOfWeek)
        assertEquals(3 to 4, english.startPeriod to english.endPeriod)
        assertEquals((1..15 step 2).toSet(), english.weeks)
    }

    @Test
    fun `merges the same course from multiple cells`() {
        val table = RawTable(
            listOf(
                listOf("节次", "星期一", "星期二", "星期三").map { RawCell(it) },
                listOf(
                    RawCell("1-2节"),
                    RawCell(
                        "课程名称：专题\n周次：1-8周\n地点：教A-101\n教师：张老师" +
                            "\n\n课程名称：专题\n周次：9-16周\n地点：教A-101\n教师：张老师"
                    ),
                    RawCell(""),
                    RawCell(""),
                ),
            )
        )
        val result = ScheduleParser.parseTables(listOf(table), 20)
        assertEquals(1, result.courses.size)
        assertEquals((1..16).toSet(), result.courses.first().weeks)
    }

    @Test
    fun `table without weekday headers is rejected`() {
        val table = RawTable(listOf(listOf(RawCell("A"), RawCell("B")), listOf(RawCell("1"), RawCell("2"))))
        val result = ScheduleParser.parseTables(listOf(table), 20)
        assertTrue(result.courses.isEmpty())
        assertEquals(ScheduleParser.WARNING_TABLE_NO_HEADER, result.warnings.first())
    }

    @Test
    fun `row span extends the course end period`() {
        val empty = RawCell("")
        val table = RawTable(
            listOf(
                listOf(RawCell("节次"), RawCell("星期一"), RawCell("星期二"), RawCell("星期三")),
                listOf(RawCell("1-2节"), RawCell("实验课\n1-8周\n实验楼C-402\n陈老师", rowSpan = 2), empty, empty),
                listOf(RawCell("3-4节"), empty, empty),
            )
        )
        val result = ScheduleParser.parseTables(listOf(table), 20)
        assertEquals(1, result.courses.size)
        assertEquals(1 to 4, result.courses.first().startPeriod to result.courses.first().endPeriod)
    }

    @Test
    fun `skips footer rows that span all weekday columns`() {
        val empty = RawCell("")
        val table = RawTable(
            listOf(
                listOf(RawCell("节次"), RawCell("星期一"), RawCell("星期二"), RawCell("星期三")),
                listOf(RawCell("1-2"), RawCell("高等数学\n1-16周\n教A-101\n张老师"), empty, empty),
                listOf(RawCell("其它课程：军事技能/3-5周/无", colSpan = 4)),
            )
        )
        val result = ScheduleParser.parseTables(listOf(table), 20, defaultPeriods())
        assertEquals(1, result.courses.size)
        assertEquals("高等数学", result.courses.first().name)
    }

    // ---------------------------------------------------------------
    // OCR layout
    // ---------------------------------------------------------------

    @Test
    fun `parses an OCR page with headers axis and blocks`() {
        val elements = listOf(
            box("周一", 160f, 40f, 200f, 68f),
            box("周二", 280f, 40f, 320f, 68f),
            box("周三", 400f, 40f, 440f, 68f),
            box("周四", 520f, 40f, 560f, 68f),
            box("周五", 640f, 40f, 680f, 68f),
        )
        val lines = listOf(
            line("第1-2节", 20f, 100f, 120f, 130f),
            line("08:00-09:35", 20f, 132f, 120f, 154f),
            line("第3-4节", 20f, 300f, 120f, 330f),
            line("09:55-11:30", 20f, 332f, 120f, 354f),
            line("高等数学", 160f, 120f, 246f, 150f),
            line("1-16周", 170f, 154f, 235f, 178f),
            line("教A-101", 168f, 180f, 238f, 202f),
            line("张老师", 172f, 204f, 232f, 228f),
            line("大学英语", 280f, 320f, 366f, 350f),
            line("1-16周(单)", 286f, 354f, 360f, 378f),
            line("文科楼B-305", 280f, 380f, 370f, 402f),
            line("王老师", 292f, 404f, 352f, 428f),
        )
        val page = OcrPage(760, 500, lines, elements)
        val result = ScheduleParser.parseOcr(page, 20, defaultPeriods())
        assertEquals(2, result.courses.size)
        val math = result.courses.first()
        assertEquals("高等数学", math.name)
        assertEquals(1, math.dayOfWeek)
        assertEquals(1 to 2, math.startPeriod to math.endPeriod)
        assertEquals("张老师", math.teacher)
        assertEquals("教A-101", math.location)
        val english = result.courses[1]
        assertEquals("大学英语", english.name)
        assertEquals(2, english.dayOfWeek)
        assertEquals(3 to 4, english.startPeriod to english.endPeriod)
        assertEquals((1..15 step 2).toSet(), english.weeks)
    }

    @Test
    fun `OCR without a weekday header reports a clear warning`() {
        val page = OcrPage(100, 100, listOf(line("高等数学", 10f, 10f, 80f, 30f)), emptyList())
        val result = ScheduleParser.parseOcr(page, 20)
        assertTrue(result.courses.isEmpty())
        assertNotNull(result.warnings.firstOrNull { it.contains("表头") })
    }

    @Test
    fun `splits a concatenated name location teacher line`() {
        val text = "示例课程一★(),，示例校区[桂]二教402【公共教室】示例教师2026大数据班;2026统计班483.0"
        val result = TextCourseParser.parseCell(
            text = text,
            dayOfWeek = 5,
            defaultStartPeriod = 3,
            defaultEndPeriod = 4,
            defaultWeeks = 20,
        )
        assertEquals(1, result.size)
        val course = result.first()
        assertEquals("示例课程一", course.name)
        assertEquals("示例校区[桂]二教402【公共教室】", course.location)
        assertEquals("示例教师", course.teacher)
    }

    @Test
    fun `parses the exported timetable slash field order`() {
        val text = "高等数学A（上）/3-5周,9-10周,12-18周/[桂]二教503【公共教室】/示例教师/2026大数据班;2026人工智能//72"
        val result = TextCourseParser.parseCell(
            text = text,
            dayOfWeek = 2,
            defaultStartPeriod = 1,
            defaultEndPeriod = 2,
            defaultWeeks = 20,
        )
        assertEquals(1, result.size)
        val course = result.first()
        assertEquals("高等数学A（上）", course.name)
        assertEquals("示例教师", course.teacher)
        assertEquals("[桂]二教503【公共教室】", course.location)
        assertEquals(setOf(3, 4, 5, 9, 10, 12, 13, 14, 15, 16, 17, 18), course.weeks)
    }

    @Test
    fun `parses a labelled zftal cell with tooltip fields`() {
        val text = """
            示例课程一★
            节/周：(3-4节)3周,7-10周,12-18周
            上课地点：示例校区 [桂]二教402【公共教室】
            教师：示例教师
            教学班组成：2026大数据班;2026统计班
            总学时：48
            学分：3.0
        """.trimIndent()
        val result = TextCourseParser.parseCell(text, dayOfWeek = 5, defaultStartPeriod = 3, defaultEndPeriod = 4, defaultWeeks = 20)
        assertEquals(1, result.size)
        val course = result.first()
        assertEquals("示例课程一", course.name)
        assertEquals("示例校区 [桂]二教402【公共教室】", course.location)
        assertEquals("示例教师", course.teacher)
        assertEquals(setOf(3, 7, 8, 9, 10, 12, 13, 14, 15, 16, 17, 18), course.weeks)
        assertEquals(3 to 4, course.startPeriod to course.endPeriod)
    }

    @Test
    fun `parses two zftal course blocks in one cell`() {
        val text = """
            示例英语（一）★
            节/周：(3-4节)3-5周
            上课地点：示例校区 [桂]外语303【语音室】
            教师：示例教师
            教学班组成：2026大数据班
            总学时：22
            学分：2.0

            示例英语（一）★
            节/周：(3-4节)9-10周,12-17周
            上课地点：示例校区 [桂]二教307【公共教室】
            教师：示例教师
            教学班组成：2026大数据班
            总学时：22
            学分：2.0
        """.trimIndent()
        val result = TextCourseParser.parseCell(text, dayOfWeek = 2, defaultStartPeriod = 3, defaultEndPeriod = 4, defaultWeeks = 20)
        assertEquals(2, result.size)
        assertEquals("示例英语（一）", result[0].name)
        assertEquals("示例校区 [桂]外语303【语音室】", result[0].location)
        assertEquals("示例教师", result[0].teacher)
        assertEquals(setOf(3, 4, 5), result[0].weeks)
        assertEquals("示例英语（一）", result[1].name)
        assertEquals("示例校区 [桂]二教307【公共教室】", result[1].location)
        assertEquals(setOf(9, 10, 12, 13, 14, 15, 16, 17), result[1].weeks)
    }

    @Test
    fun `parses zftal grid cells through the web table pipeline`() {
        val cell = """
            示例课程一★
            节/周：(3-4节)3周,7-10周,12-18周
            上课地点：示例校区 [桂]二教402【公共教室】
            教师：示例教师
            教学班组成：2026大数据班;2026统计班
            总学时：48
            学分：3.0
        """.trimIndent()
        val table = RawTable(
            listOf(
                listOf("节次", "星期一", "星期二", "星期三").map { RawCell(it) },
                listOf(RawCell("1-2"), RawCell(""), RawCell(""), RawCell("")),
                listOf(RawCell("3-4"), RawCell(""), RawCell(cell), RawCell("")),
            )
        )
        val result = ScheduleParser.parseTables(listOf(table), 20, defaultPeriods())
        assertEquals(1, result.courses.size)
        val course = result.courses.first()
        assertEquals("示例课程一", course.name)
        assertEquals(2, course.dayOfWeek)
        assertEquals(3 to 4, course.startPeriod to course.endPeriod)
        assertEquals("示例校区 [桂]二教402【公共教室】", course.location)
        assertEquals("示例教师", course.teacher)
    }

    @Test
    fun `parses a compressed zftal cell with an annotated room`() {
        val text = "大学英语技能实训（一）◆(1-2节)4-5周,9-10周,12-17周示例校区[桂]实验102【自主学习中心3】外语助教112026大数据班20"
        val result = TextCourseParser.parseCell(text, dayOfWeek = 3, defaultStartPeriod = 1, defaultEndPeriod = 2, defaultWeeks = 20)
        assertEquals(1, result.size)
        val course = result.first()
        assertEquals("大学英语技能实训（一）", course.name)
        assertEquals("示例校区[桂]实验102【自主学习中心3】", course.location)
        assertEquals("外语助教11", course.teacher)
        assertEquals(setOf(4, 5, 9, 10, 12, 13, 14, 15, 16, 17), course.weeks)
    }

    @Test
    fun `parses a compressed zftal cell with a nested room annotation`() {
        val text = "Python程序设计与人工智能基础★(1-2节)4周,8-10周,12-15周示例校区[桂]信息408-409【计算机基础实验室(六)】示例教师2026大数据班;2026统计班16"
        val result = TextCourseParser.parseCell(text, dayOfWeek = 4, defaultStartPeriod = 1, defaultEndPeriod = 2, defaultWeeks = 20)
        assertEquals(1, result.size)
        val course = result.first()
        assertEquals("Python程序设计与人工智能基础", course.name)
        assertEquals("示例校区[桂]信息408-409【计算机基础实验室(六)】", course.location)
        assertEquals("示例教师", course.teacher)
    }

    @Test
    fun `recognizes annotated zftal venues as locations`() {
        listOf(
            "示例校区 [桂]实验102【自主学习中心3】",
            "示例校区 [桂]外语303【语音室】",
            "示例校区 [桂]信息408-409【计算机基础实验室(六)】",
            "示例校区 [桂]体育馆【羽毛球场地1】",
            "示例校区[桂]二教402【公共教室】",
            "桂林洋[桂]实验102",
        ).forEach { text ->
            assertTrue("expected location: $text", TextCourseParser.looksLikeLocation(text))
        }
    }

    private fun box(text: String, l: Float, t: Float, r: Float, b: Float) = OcrBox(text, l, t, r, b)

    private fun line(text: String, l: Float, t: Float, r: Float, b: Float) = OcrLine(text, l, t, r, b)
}
