package com.kedao.timetable.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import com.kedao.timetable.data.AppSettings
import com.kedao.timetable.parser.AiCourseParser
import com.kedao.timetable.parser.ParseResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Sends a timetable screenshot to an OpenAI-compatible vision endpoint and
 * converts the model's JSON answer into the shared [ParseResult] format.
 */
object AiCourseClient {
    private const val MAX_IMAGE_DIMENSION = 2048
    private const val JPEG_QUALITY = 88
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 180_000

    suspend fun recognize(settings: AppSettings, bitmap: Bitmap): ParseResult = withContext(Dispatchers.IO) {
        if (settings.aiModel.isBlank()) {
            throw IllegalStateException("请先在 设置 → AI 识别 中填写模型名称。")
        }
        if (settings.aiApiKey.isBlank()) {
            throw IllegalStateException("请先在 设置 → AI 识别 中填写 API Key。")
        }
        val endpoint = AiCourseParser.endpointFor(settings.aiBaseUrl)
        val imageDataUrl = imageDataUrl(bitmap)
        val requestBody = AiCourseParser.buildRequestBody(
            model = settings.aiModel,
            imageDataUrl = imageDataUrl,
            totalWeeks = settings.totalWeeks,
            periods = settings.periods,
        )
        val response = post(endpoint, settings.aiApiKey, requestBody)
        val content = AiCourseParser.extractMessageContent(response)
        AiCourseParser.parseResponse(content, settings.totalWeeks)
    }

    private fun imageDataUrl(bitmap: Bitmap): String {
        require(!bitmap.isRecycled) { "课表图片已被回收，请重新选择。" }
        val longest = maxOf(bitmap.width, bitmap.height)
        val scaled = if (longest > MAX_IMAGE_DIMENSION) {
            val scale = MAX_IMAGE_DIMENSION.toFloat() / longest.toFloat()
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val flattened = if (scaled.hasAlpha()) {
            val white = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
            Canvas(white).apply {
                drawColor(Color.WHITE)
                drawBitmap(scaled, 0f, 0f, null)
            }
            white
        } else {
            scaled
        }
        try {
            val out = ByteArrayOutputStream()
            flattened.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            val base64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            return "data:image/jpeg;base64,$base64"
        } finally {
            if (flattened !== scaled) flattened.recycle()
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun post(endpoint: String, apiKey: String, jsonBody: String): String {
        val bodyBytes = jsonBody.toByteArray(Charsets.UTF_8)
        val connection = try {
            URL(endpoint).openConnection() as HttpURLConnection
        } catch (error: Exception) {
            throw IllegalStateException("服务商地址无效：${error.message ?: endpoint}")
        }
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.doOutput = true
            connection.useCaches = false
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            connection.setRequestProperty("User-Agent", "Kedao-Timetable")
            connection.setFixedLengthStreamingMode(bodyBytes.size)
            connection.outputStream.use { it.write(bodyBytes) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException(httpErrorMessage(code, raw))
            if (raw.isBlank()) throw IllegalStateException("服务商返回了空响应，请稍后重试。")
            return raw
        } catch (error: SocketTimeoutException) {
            throw IllegalStateException("请求超时。请检查网络或服务商地址，稍后重试。")
        } catch (error: UnknownHostException) {
            throw IllegalStateException("无法连接服务商，请检查网络和服务商地址。")
        } catch (error: SSLException) {
            throw IllegalStateException("HTTPS 连接失败：${error.message ?: "证书或网络异常"}")
        } catch (error: IOException) {
            throw IllegalStateException("网络请求失败：${error.message ?: "请稍后重试"}")
        } finally {
            connection.disconnect()
        }
    }

    private fun httpErrorMessage(code: Int, rawBody: String): String {
        val serverMessage = runCatching {
            val root = JSONObject(rawBody)
            val error = root.optJSONObject("error")
            error?.optString("message").orEmpty().ifBlank { root.optString("message") }
        }.getOrDefault("").trim().take(200)
        val prefix = when (code) {
            401 -> "API Key 无效或没有权限（HTTP 401）"
            403 -> "服务商拒绝访问，请检查 API Key 权限或模型是否已开通（HTTP 403）"
            404 -> "接口地址不存在（HTTP 404），请检查服务商地址是否填写到正确的版本路径"
            429 -> "请求过于频繁或额度不足（HTTP 429）"
            in 500..599 -> "服务商暂时不可用（HTTP $code）"
            else -> "服务商返回错误（HTTP $code）"
        }
        return if (serverMessage.isBlank()) prefix else "$prefix：$serverMessage"
    }
}
