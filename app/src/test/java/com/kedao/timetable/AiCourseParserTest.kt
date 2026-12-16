package com.kedao.timetable

import com.kedao.timetable.data.defaultPeriods
import com.kedao.timetable.parser.AiCourseParser
import com.kedao.timetable.parser.TextCourseParser
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiCourseParserTest {
    @Test
    fun `builds chat completions endpoints from base urls`() {
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiCourseParser.endpointFor("https://api.openai.com/v1"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiCourseParser.endpointFor("https://api.openai.com"),
        )
        assertEquals(
            "https://ark.cn-beijing.volces.com/api/v3/chat/completions",
            AiCourseParser.endpointFor("https://ark.cn-beijing.volces.com/api/v3/"),
        )
        assertEquals(
            "https://api.openai.com/v1/chat/completions",
            AiCourseParser.endpointFor("https://api.openai.com/v1/chat/completions"),
        )
    }

    @Test
    fun `builds an OpenAI-compatible vision request`() {
        val body = AiCourseParser.buildRequestBody(
            model = "gpt-4o-mini",
            imageDataUrl = "data:image/jpeg;base64,AAAA",
            totalWeeks = 20,
            periods = defaultPeriods(),
        )
        val root = JSONObject(body)
        assertEquals("gpt-4o-mini", root.getString("model"))
        val messages = root.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertTrue(messages.getJSONObject(0).getString("content").contains("courses"))
        val userContent = messages.getJSONObject(1).getJSONArray("content")
        assertEquals("image_url", userContent.getJSONObject(1).getString("type"))
        assertEquals(
            "data:image/jpeg;base64,AAAA",
            userContent.getJSONObject(1).getJSONObject("image_url").getString("url"),
        )
    }

    @Test
    fun `extracts content from string and array responses`() {
        val stringResponse = """{"choices":[{"message":{"role":"assistant","content":"{\"courses\":[]}"}}]}"""
        assertEquals("""{"courses":[]}""", AiCourseParser.extractMessageContent(stringResponse))

        val arrayResponse =
            """{"choices":[{"message":{"content":[{"type":"text","text":"a"},{"type":"text","text":"b"}]}}]}"""
        assertEquals("ab", AiCourseParser.extractMessageContent(arrayResponse))
    }

    @Test
    fun `parses fenced course json and normalizes days periods and weeks`() {
        val content = """
            ```json
            {"courses":[
              {"name":"高等数学A（上）★","teacher":"示例教师","location":"示例校区 [桂]二教503【公共教室】","dayOfWeek":2,"startPeriod":1,"endPeriod":2,"weeks":[3,4,5,9,10,12,13,14,15,16,17,18]},
              {"name":"大学英语（一）","teacher":"示例教师","location":"[桂]外语303【语音室】","day":"星期二","period":"3-4节","weeks":"3-5周"}
            ]}
            ```
        """.trimIndent()
        val result = AiCourseParser.parseResponse(content, 20)
        assertEquals(2, result.courses.size)
        val math = result.courses[0]
        assertEquals("高等数学A（上）", math.name)
        assertEquals("示例教师", math.teacher)
        assertEquals("示例校区 [桂]二教503【公共教室】", math.location)
        assertEquals(2, math.dayOfWeek)
        assertEquals(1 to 2, math.startPeriod to math.endPeriod)
        assertEquals(setOf(3, 4, 5, 9, 10, 12, 13, 14, 15, 16, 17, 18), math.weeks)
        val english = result.courses[1]
        assertEquals("大学英语（一）", english.name)
        assertEquals(2, english.dayOfWeek)
        assertEquals(3 to 4, english.startPeriod to english.endPeriod)
        assertEquals(setOf(3, 4, 5), english.weeks)
    }

    @Test
    fun `falls back to full term weeks and skips malformed courses`() {
        val content = """
            {"courses":[
              {"name":"课程A","weekday":"周三","startPeriod":5,"endPeriod":6},
              {"name":"坏课","dayOfWeek":9,"startPeriod":1,"endPeriod":2,"weeks":[1]},
              {"name":"课程B","dayOfWeek":1,"period":"7-8节","weeks":["1-5","7-10"]}
            ]}
        """.trimIndent()
        val result = AiCourseParser.parseResponse(content, 20)
        assertEquals(2, result.courses.size)
        val fallback = result.courses.first { it.name == "课程A" }
        assertEquals((1..20).toSet(), fallback.weeks)
        assertTrue(fallback.warnings.contains(TextCourseParser.WARNING_MISSING_WEEKS))
        assertTrue(result.warnings.any { it.contains("1 条") })
        assertTrue(result.warnings.any { it.contains("未识别到周次") })
        val other = result.courses.first { it.name == "课程B" }
        assertEquals(setOf(1, 2, 3, 4, 5, 7, 8, 9, 10), other.weeks)
        assertEquals(7 to 8, other.startPeriod to other.endPeriod)
    }
}
