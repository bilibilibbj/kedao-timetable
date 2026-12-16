package com.kedao.timetable.parser

import com.kedao.timetable.data.ParsedCourse

data class RawCell(
    val text: String,
    val rowSpan: Int = 1,
    val colSpan: Int = 1,
)

data class RawTable(
    val rows: List<List<RawCell>>,
)

/** Geometry of a line or element returned by an OCR engine, in bitmap pixels. */
data class OcrBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

data class OcrLine(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val blockId: Int = -1,
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    fun toBox() = OcrBox(text, left, top, right, bottom)
}

data class OcrPage(
    val width: Int,
    val height: Int,
    val lines: List<OcrLine>,
    val elements: List<OcrBox>,
)

data class ParseResult(
    val courses: List<ParsedCourse> = emptyList(),
    val warnings: List<String> = emptyList(),
)
