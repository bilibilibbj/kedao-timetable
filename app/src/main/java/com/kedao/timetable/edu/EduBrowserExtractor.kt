package com.kedao.timetable.edu

import android.content.Context
import com.kedao.timetable.parser.RawCell
import com.kedao.timetable.parser.RawTable
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

data class EduPageSnapshot(
    val title: String = "",
    val url: String = "",
    val tables: List<RawTable> = emptyList(),
    val error: String? = null,
)

/**
 * Bridges the WebView table collector (assets/edu_extract.js) and the Kotlin parser.
 */
object EduBrowserExtractor {
    fun loadScript(context: Context): String =
        context.assets.open("edu_extract.js").bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun parseJavascriptResult(raw: String?): EduPageSnapshot {
        if (raw.isNullOrBlank() || raw == "null") {
            return EduPageSnapshot(error = "页面没有返回识别结果，请刷新后重试")
        }
        return runCatching {
            val decoded = JSONTokener(raw).nextValue()
            val jsonText = (decoded as? String) ?: raw
            val root = JSONObject(jsonText)
            val tablesArray = root.optJSONArray("tables")
            EduPageSnapshot(
                title = root.optString("title"),
                url = root.optString("url"),
                tables = parseTables(tablesArray),
                error = root.optString("error").ifBlank { null },
            )
        }.getOrElse { error ->
            EduPageSnapshot(error = "无法解析页面识别结果：${error.message ?: "未知错误"}")
        }
    }

    private fun parseTables(array: JSONArray?): List<RawTable> {
        if (array == null) return emptyList()
        val tables = mutableListOf<RawTable>()
        for (i in 0 until array.length()) {
            val tableJson = array.optJSONObject(i) ?: continue
            val rowsJson = tableJson.optJSONArray("rows") ?: continue
            val rows = mutableListOf<List<RawCell>>()
            for (r in 0 until rowsJson.length()) {
                val rowJson = rowsJson.optJSONArray(r) ?: continue
                val cells = mutableListOf<RawCell>()
                for (c in 0 until rowJson.length()) {
                    val cellJson = rowJson.optJSONObject(c) ?: continue
                    cells += RawCell(
                        text = cellJson.optString("text"),
                        rowSpan = cellJson.optInt("rowSpan", 1),
                        colSpan = cellJson.optInt("colSpan", 1),
                    )
                }
                if (cells.isNotEmpty()) rows += cells
            }
            if (rows.isNotEmpty()) tables += RawTable(rows)
        }
        return tables
    }
}
