package com.kedao.timetable.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException

data class GitHubRepo(
    val owner: String,
    val repo: String,
) {
    val slug: String get() = "$owner/$repo"
    val apiLatestUrl: String get() = "https://api.github.com/repos/$owner/$repo/releases/latest"
    val releasePage: String get() = "https://github.com/$owner/$repo/releases"
}

data class ReleaseInfo(
    val version: String,
    val tagName: String,
    val name: String,
    val notes: String,
    val releaseUrl: String,
    val apkUrl: String?,
    val publishedAt: String?,
    val repoSlug: String,
)

sealed interface UpdateResult {
    data class Available(val currentVersion: String, val latest: ReleaseInfo) : UpdateResult
    data class UpToDate(val currentVersion: String, val latest: ReleaseInfo) : UpdateResult
    data class Error(val message: String) : UpdateResult
    data object NotConfigured : UpdateResult
}

/**
 * Checks the latest published GitHub Release of a public repository. No token is
 * bundled in the APK; the unauthenticated REST API allows 60 requests per hour per IP.
 */
object UpdateChecker {
    private const val API_BASE = "https://api.github.com"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private val SEGMENT = Regex("^[A-Za-z0-9_.-]+$")
    private val VERSION = Regex("""(?<!\d)(\d+(?:\.\d+)*)""")

    /**
     * Accepts "owner/repo", "github.com/owner/repo", or a full
     * "https://github.com/owner/repo" URL (extra path segments are ignored).
     */
    fun parseRepo(input: String): GitHubRepo? {
        var value = input.trim().trimEnd('/')
        if (value.isBlank()) return null
        if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) {
            val uri = runCatching { URI(value) }.getOrNull() ?: return null
            val host = uri.host.orEmpty().lowercase()
            if (host != "github.com" && host != "www.github.com") return null
            value = uri.path.orEmpty().trim('/')
        } else if (value.startsWith("github.com/", ignoreCase = true)) {
            value = value.substringAfter('/').trim('/')
        } else if (value.startsWith("www.github.com/", ignoreCase = true)) {
            value = value.substringAfter('/').trim('/')
        }
        val parts = value.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")
        if (owner == "." || owner == ".." || repo == "." || repo == "..") return null
        if (!SEGMENT.matches(owner) || !SEGMENT.matches(repo)) return null
        return GitHubRepo(owner = owner, repo = repo)
    }

    /**
     * Compares dotted numeric versions. Returns positive when [current] is newer,
     * negative when [latest] is newer, and 0 when equal. Non-numeric suffixes such as
     * "-beta.1" are ignored. Returns null when either string has no numeric version.
     */
    fun compareVersions(current: String, latest: String): Int? {
        val left = numericVersion(current) ?: return null
        val right = numericVersion(latest) ?: return null
        val count = maxOf(left.size, right.size)
        for (index in 0 until count) {
            val a = left.getOrElse(index) { 0 }
            val b = right.getOrElse(index) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    private fun numericVersion(input: String): List<Int>? {
        val match = VERSION.find(input.trim()) ?: return null
        val parts = match.groupValues[1].split('.').map { it.toIntOrNull() ?: return null }
        return parts.ifEmpty { null }
    }

    suspend fun check(currentVersion: String, repoInput: String): UpdateResult =
        withContext(Dispatchers.IO) {
            if (repoInput.isBlank()) return@withContext UpdateResult.NotConfigured
            val repo = parseRepo(repoInput)
                ?: return@withContext UpdateResult.Error("更新源格式不正确，请填写「用户名/仓库名」或 GitHub 仓库地址。")
            var connection: HttpURLConnection? = null
            try {
                connection = (URL("$API_BASE/repos/${repo.owner}/${repo.repo}/releases/latest")
                    .openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    useCaches = false
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    setRequestProperty("User-Agent", "Kedao-Timetable-Android/$currentVersion")
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    return@withContext UpdateResult.Error(httpErrorMessage(code))
                }
                val json = runCatching { JSONObject(raw) }.getOrNull()
                    ?: return@withContext UpdateResult.Error("GitHub 返回的数据无法解析，请稍后重试。")
                val tag = json.optString("tag_name").trim()
                val name = json.optString("name").trim()
                val version = tag.ifBlank { name }
                val comparison = compareVersions(currentVersion, version)
                    ?: return@withContext UpdateResult.Error(
                        "无法识别 Release 版本号「$version」。请使用 v1.7.0 这样的标签格式。"
                    )
                val releaseUrl = json.optString("html_url").trim().ifBlank {
                    "https://github.com/${repo.slug}/releases/tag/$tag"
                }
                var apkUrl: String? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (index in 0 until assets.length()) {
                        val asset = assets.optJSONObject(index) ?: continue
                        val url = asset.optString("browser_download_url").trim()
                        if (url.startsWith("https://", ignoreCase = true) &&
                            url.substringBefore('?').endsWith(".apk", ignoreCase = true)
                        ) {
                            apkUrl = url
                            break
                        }
                    }
                }
                val info = ReleaseInfo(
                    version = version,
                    tagName = tag,
                    name = name.ifBlank { tag },
                    notes = json.optString("body").orEmpty().trim(),
                    releaseUrl = releaseUrl,
                    apkUrl = apkUrl,
                    publishedAt = json.optString("published_at").takeIf { it.isNotBlank() },
                    repoSlug = repo.slug,
                )
                if (comparison < 0) {
                    UpdateResult.Available(currentVersion = currentVersion, latest = info)
                } else {
                    UpdateResult.UpToDate(currentVersion = currentVersion, latest = info)
                }
            } catch (error: SocketTimeoutException) {
                UpdateResult.Error("连接 GitHub 超时，请检查网络后重试。")
            } catch (error: UnknownHostException) {
                UpdateResult.Error("无法连接 GitHub，请检查网络后重试。")
            } catch (error: IOException) {
                UpdateResult.Error("网络请求失败：${error.message ?: "请稍后重试"}")
            } finally {
                connection?.disconnect()
            }
        }

    private fun httpErrorMessage(code: Int): String = when (code) {
        401 -> "无法访问该仓库（HTTP 401）。检查更新仅支持公开仓库。"
        403 -> "GitHub 拒绝请求或当前网络触发了访问限制（HTTP 403），请稍后重试。"
        404 -> "未找到最新 Release（HTTP 404）。请确认仓库地址正确，并已发布正式 Release。"
        in 500..599 -> "GitHub 暂时不可用（HTTP $code），请稍后重试。"
        else -> "GitHub 返回错误（HTTP $code），请稍后重试。"
    }
}
