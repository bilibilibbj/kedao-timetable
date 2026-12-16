package com.kedao.timetable.ocr

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.kedao.timetable.parser.OcrBox
import com.kedao.timetable.parser.OcrLine
import com.kedao.timetable.parser.OcrPage
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * On-device Chinese text recognition backed by the bundled ML Kit model.
 * No image leaves the phone and no Google Play Services installation is required.
 */
class MlKitOcrEngine {
    private val recognizer: TextRecognizer =
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

    suspend fun recognize(bitmap: Bitmap): OcrPage = suspendCancellableCoroutine { continuation ->
        val image = InputImage.fromBitmap(bitmap, 0)
        recognizer.process(image)
            .addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result.toOcrPage(bitmap))
            }
            .addOnFailureListener { error ->
                if (continuation.isActive) continuation.resumeWithException(error)
            }
    }

    fun close() {
        recognizer.close()
    }

    private fun Text.toOcrPage(bitmap: Bitmap): OcrPage {
        val outputLines = mutableListOf<OcrLine>()
        val outputElements = mutableListOf<OcrBox>()
        var blockIndex = 0
        for (block in textBlocks) {
            for (line in block.lines) {
                val lineBox = line.boundingBox ?: continue
                val textValue = line.text.trim()
                if (textValue.isNotEmpty()) {
                    outputLines += OcrLine(
                        text = textValue,
                        left = lineBox.left.toFloat(),
                        top = lineBox.top.toFloat(),
                        right = lineBox.right.toFloat(),
                        bottom = lineBox.bottom.toFloat(),
                        blockId = blockIndex,
                    )
                }
                for (element in line.elements) {
                    val box = element.boundingBox ?: continue
                    val elementText = element.text.trim()
                    if (elementText.isNotEmpty()) {
                        outputElements += OcrBox(
                            text = elementText,
                            left = box.left.toFloat(),
                            top = box.top.toFloat(),
                            right = box.right.toFloat(),
                            bottom = box.bottom.toFloat(),
                        )
                    }
                }
            }
            blockIndex++
        }
        return OcrPage(
            width = bitmap.width,
            height = bitmap.height,
            lines = outputLines,
            elements = outputElements,
        )
    }
}
