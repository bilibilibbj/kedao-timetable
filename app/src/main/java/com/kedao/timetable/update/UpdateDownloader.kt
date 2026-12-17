package com.kedao.timetable.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlin.coroutines.coroutineContext

/**
 * Downloads a release APK inside the app and hands it to Android's package installer.
 * Files stay in the app's private files directory and are shared only through the
 * non-exported [FileProvider] declared in the manifest.
 */
object UpdateDownloader {
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val BUFFER_SIZE = 64 * 1024
    private const val PROGRESS_INTERVAL_MS = 200L

    data class Progress(val bytesRead: Long, val totalBytes: Long?)

    /** Keeps version strings from escaping the updates directory or containing odd characters. */
    fun safeVersion(version: String): String =
        version.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "update" }

    fun updatesDir(context: Context): File = File(context.filesDir, "updates").apply { mkdirs() }

    fun apkFile(context: Context, version: String): File =
        File(updatesDir(context), "kedao-timetable-${safeVersion(version)}.apk")

    /** Removes APKs/partial files from earlier update attempts. */
    fun cleanupOld(context: Context, keep: File? = null) {
        updatesDir(context).listFiles()?.forEach { file ->
            if (file != keep && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                runCatching { file.delete() }
            }
        }
    }

    /**
     * Streams [url] into [target]. Progress is throttled and delivered on the IO dispatcher;
     * callers that update UI state should post it to the main thread. Cancellation removes
     * the partial `.part` file. Only HTTPS URLs are accepted.
     */
    suspend fun downloadToFile(
        url: String,
        target: File,
        onProgress: (Progress) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IOException("下载地址必须使用 HTTPS。"))
        }
        val part = File(target.parentFile, target.name + ".part")
        target.parentFile?.mkdirs()
        var connection: HttpURLConnection? = null
        var succeeded = false
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream, */*")
                setRequestProperty("User-Agent", "Kedao-Timetable-Android")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IOException(httpErrorMessage(code)))
            }
            val total = connection.contentLengthLong.takeIf { it > 0 }
            var read = 0L
            var lastReportedAt = 0L
            onProgress(Progress(0, total))
            connection.inputStream.use { input ->
                part.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        read += count
                        val now = System.currentTimeMillis()
                        if (now - lastReportedAt >= PROGRESS_INTERVAL_MS || (total != null && read == total)) {
                            lastReportedAt = now
                            onProgress(Progress(read, total))
                        }
                    }
                    output.flush()
                }
            }
            if (read <= 0L) throw IOException("下载失败：没有收到文件内容。")
            if (total != null && read != total) {
                throw IOException("下载不完整（$read / $total 字节），请重试。")
            }
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            succeeded = true
            onProgress(Progress(read, total))
            Result.success(target)
        } catch (error: SocketTimeoutException) {
            Result.failure(IOException("下载超时，请检查网络后重试。", error))
        } catch (error: UnknownHostException) {
            Result.failure(IOException("无法连接下载服务器，请检查网络后重试。", error))
        } catch (error: IOException) {
            Result.failure(IOException(error.message ?: "下载失败，请重试。", error))
        } finally {
            connection?.disconnect()
            if (!succeeded) runCatching { part.delete() }
        }
    }

    /**
     * Opens Android's package installer for a downloaded APK. If the user has not allowed
     * installs from Kedao yet, opens the relevant system setting and returns false so the
     * caller can keep the download dialog open for another tap after granting it.
     */
    fun install(context: Context, file: File): Boolean {
        val appContext = context.applicationContext
        if (!file.exists() || file.length() <= 0L) {
            Toast.makeText(appContext, "安装包不存在或已损坏，请重新下载。", Toast.LENGTH_LONG).show()
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            val packageUri = Uri.parse("package:${appContext.packageName}")
            val opened = runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess || runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess
            Toast.makeText(
                appContext,
                if (opened) "请允许课岛安装应用，返回后再点「安装 APK」。" else "请在系统设置中允许课岛安装未知应用。",
                Toast.LENGTH_LONG,
            ).show()
            return false
        }
        return runCatching {
            val uri = FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.fileprovider",
                file,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                clipData = ClipData.newRawUri("apk", uri)
            }
            appContext.startActivity(intent)
            true
        }.getOrElse { error ->
            Toast.makeText(
                appContext,
                "无法启动系统安装器：${error.message ?: "请重试"}",
                Toast.LENGTH_LONG,
            ).show()
            false
        }
    }

    private fun httpErrorMessage(code: Int): String = when (code) {
        403 -> "下载服务器拒绝访问（HTTP 403），请稍后重试。"
        404 -> "安装包不存在或已下架（HTTP 404）。请稍后重新检查更新。"
        in 500..599 -> "下载服务器暂时不可用（HTTP $code），请稍后重试。"
        else -> "下载失败（HTTP $code），请稍后重试。"
    }
}
