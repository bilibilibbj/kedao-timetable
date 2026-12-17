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

/** Update sources in priority order: GitCode first, GitHub as fallback. */
enum class UpdateProvider(val label: String) {
    GITCODE("GitCode"),
    GITHUB("GitHub"),
}

data class UpdateRepo(
    val provider: UpdateProvider,
    val owner: String,
    val repo: String,
) {
    val slug: String get() = "$owner/$repo"
    val apiLatestUrl: String get() = "https://api.github.com/repos/$owner/$repo/releases/latest"
    val gitcodeManifestUrl: String
        get() = "https://gitcode.com/$owner/$repo/releases/download/$GITCODE_MANIFEST_TAG/latest.json"
    val releasePage: String
        get() = when (provider) {
            UpdateProvider.GITCODE -> "https://gitcode.com/$owner/$repo/releases"
            UpdateProvider.GITHUB -> "https://github.com/$owner/$repo/releases"
        }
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
    val provider: UpdateProvider,
)

sealed interface UpdateResult {
    data class Available(
        val currentVersion: String,
        val latest: ReleaseInfo,
        val fallbackNote: String? = null,
    ) : UpdateResult

    data class UpToDate(
        val currentVersion: String,
        val latest: ReleaseInfo,
        val fallbackNote: String? = null,
    ) : UpdateResult

    data class Error(val message: String) : UpdateResult
    data object NotConfigured : UpdateResult
}

private const val GITCODE_MANIFEST_TAG = "update-manifest"

/**
 * Checks for updates from GitCode first and falls back to GitHub Releases when GitCode is
 * unreachable or its update manifest is missing. No token is bundled in the APK.
 *
 * GitCode's unauthenticated OpenAPI is rate limited to a shared pool (HTTP 429 is common),
 * so the primary source is a small static `latest.json` attached to the fixed
 * `update-manifest` GitCode Release. The manifest points at the APK uploaded to the
 * version's GitCode Release. GitHub's public Releases API is the fallback.
 */
object UpdateChecker {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private val SEGMENT = Regex("^[A-Za-z0-9_.-]+$")
    private val VERSION = Regex("""(?<!\d)(\d+(?:\.\d+)*)""")
    private val GITCODE_HOSTS = setOf("gitcode.com", "www.gitcode.com", "atomgit.com", "www.atomgit.com")
    private val GITHUB_HOSTS = setOf("github.com", "www.github.com")

    /** A daily foreground check is due once per local calendar day. */
    fun isDailyCheckDue(lastCheckDay: Long, todayEpochDay: Long): Boolean =
        lastCheckDay != todayEpochDay

    /**
     * Accepts "owner/repo" or a full repository URL for [provider]. Extra path segments
     * are ignored. A URL from the other provider is rejected.
     */
    fun parseRepo(input: String, provider: UpdateProvider): UpdateRepo? {
        var value = input.trim().trimEnd('/')
        if (value.isBlank()) return null
        val allowedHosts = when (provider) {
            UpdateProvider.GITCODE -> GITCODE_HOSTS
            UpdateProvider.GITHUB -> GITHUB_HOSTS
        }
        if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) {
            val uri = runCatching { URI(value) }.getOrNull() ?: return null
            val host = uri.host.orEmpty().lowercase()
            if (host !in allowedHosts) return null
            value = uri.path.orEmpty().trim('/')
        } else {
            val host = allowedHosts.firstOrNull { value.startsWith("$it/", ignoreCase = true) }
            if (host != null) {
                value = value.substringAfter('/').trim('/')
            } else if (value.substringBefore('/').contains('.')) {
                // Reject "gitlab.com/owner/repo"-style input in a provider row.
                return null
            }
        }
        val parts = value.split('/').filter { it.isNotBlank() }
        if (parts.size < 2) return null
        val owner = parts[0]
        val repo = parts[1].removeSuffix(".git")
        if (owner == "." || owner == ".." || repo == "." || repo == "..") return null
        if (!SEGMENT.matches(owner) || !SEGMENT.matches(repo)) return null
        return UpdateRepo(provider = provider, owner = owner, repo = repo)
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

    /**
     * Checks GitCode first. Only when GitCode fails (network, missing manifest, invalid
     * data) is the GitHub fallback requested. A successful GitCode "up to date" result
     * does not make an extra GitHub request.
     */
    suspend fun check(
        currentVersion: String,
        gitcodeRepoInput: String,
        githubRepoInput: String,
    ): UpdateResult = withContext(Dispatchers.IO) {
        val primaryInput = gitcodeRepoInput.trim()
        val fallbackInput = githubRepoInput.trim()
        if (primaryInput.isBlank() && fallbackInput.isBlank()) {
            return@withContext UpdateResult.NotConfigured
        }

        var primaryError: String? = null
        val primaryRepo = if (primaryInput.isNotBlank()) {
            parseRepo(primaryInput, UpdateProvider.GITCODE).also {
                if (it == null) primaryError = "更新源格式不正确，请填写「用户名/仓库名」或 GitCode 仓库地址。"
            }
        } else {
            null
        }

        var fallbackError: String? = null
        val fallbackRepo = if (fallbackInput.isNotBlank()) {
            parseRepo(fallbackInput, UpdateProvider.GITHUB).also {
                if (it == null) fallbackError = "备用源格式不正确，请填写「用户名/仓库名」或 GitHub 仓库地址。"
            }
        } else {
            null
        }

        if (primaryRepo == null && fallbackRepo == null) {
            return@withContext UpdateResult.Error(
                listOfNotNull(primaryError, fallbackError).joinToString("\n")
            )
        }

        if (primaryRepo != null) {
            when (val attempt = fetchGitCode(primaryRepo, currentVersion)) {
                is Attempt.Success -> return@withContext attempt.result
                is Attempt.Failure -> primaryError = attempt.message
            }
        }

        if (fallbackRepo != null) {
            when (val attempt = fetchGitHub(fallbackRepo, currentVersion)) {
                is Attempt.Success -> {
                    val note = if (primaryInput.isNotBlank()) {
                        "GitCode 暂不可用，已使用 GitHub 备用源。"
                    } else {
                        null
                    }
                    return@withContext attempt.result.withFallbackNote(note)
                }
                is Attempt.Failure -> fallbackError = attempt.message
            }
        }

        val messages = buildList {
            if (primaryInput.isNotBlank()) add("GitCode：" + (primaryError ?: "检查失败"))
            if (fallbackInput.isNotBlank()) add("GitHub：" + (fallbackError ?: "检查失败"))
        }
        UpdateResult.Error(messages.joinToString("\n"))
    }

    private fun fetchGitCode(repo: UpdateRepo, currentVersion: String): Attempt {
        val raw = try {
            val (code, body) = getText(
                repo.gitcodeManifestUrl,
                mapOf(
                    "Accept" to "application/json",
                    "Cache-Control" to "no-cache",
                    "User-Agent" to "Kedao-Timetable-Android/$currentVersion",
                ),
            )
            if (code !in 200..299) return Attempt.Failure(gitCodeErrorMessage(code))
            body
        } catch (error: SocketTimeoutException) {
            return Attempt.Failure("连接 GitCode 超时，请检查网络后重试。")
        } catch (error: UnknownHostException) {
            return Attempt.Failure("无法连接 GitCode，请检查网络后重试。")
        } catch (error: IOException) {
            return Attempt.Failure("GitCode 网络请求失败：${error.message ?: "请稍后重试"}")
        }

        val parsed = parseGitCodeManifest(raw, repo, currentVersion)
        return if (parsed is UpdateResult.Error) {
            Attempt.Failure(parsed.message)
        } else {
            Attempt.Success(parsed)
        }
    }

    /**
     * Parses the static GitCode `latest.json` manifest. Exposed as a pure function so
     * the manifest contract can be unit tested without network access.
     */
    internal fun parseGitCodeManifest(
        raw: String,
        repo: UpdateRepo,
        currentVersion: String,
    ): UpdateResult {
        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return UpdateResult.Error("GitCode 更新清单无法解析（latest.json 格式不正确）。")
        val tag = json.optString("tag").trim()
        val version = json.optString("version").trim().ifBlank { tag }
        val comparison = compareVersions(currentVersion, version)
            ?: return UpdateResult.Error("无法识别 GitCode 更新版本号「$version」。")
        val releaseUrl = json.optString("releaseUrl").trim().ifBlank {
            repo.releasePage
        }
        val apkUrl = json.optString("apkUrl").trim().takeIf {
            it.startsWith("https://", ignoreCase = true) &&
                it.substringBefore('?').endsWith(".apk", ignoreCase = true)
        }
        val fallbackTag = tag.ifBlank { "v$version" }
        val info = ReleaseInfo(
            version = version,
            tagName = fallbackTag,
            name = json.optString("name").trim().ifBlank { fallbackTag },
            notes = json.optString("notes").orEmpty().trim(),
            releaseUrl = releaseUrl,
            apkUrl = apkUrl,
            publishedAt = json.optString("publishedAt").trim().takeIf { it.isNotBlank() },
            repoSlug = repo.slug,
            provider = UpdateProvider.GITCODE,
        )
        return if (comparison < 0) {
            UpdateResult.Available(currentVersion = currentVersion, latest = info)
        } else {
            UpdateResult.UpToDate(currentVersion = currentVersion, latest = info)
        }
    }

    private fun fetchGitHub(repo: UpdateRepo, currentVersion: String): Attempt {
        val raw = try {
            val (code, body) = getText(
                "${repo.apiLatestUrl}",
                mapOf(
                    "Accept" to "application/vnd.github+json",
                    "X-GitHub-Api-Version" to "2022-11-28",
                    "User-Agent" to "Kedao-Timetable-Android/$currentVersion",
                ),
            )
            if (code !in 200..299) return Attempt.Failure(gitHubHttpErrorMessage(code))
            body
        } catch (error: SocketTimeoutException) {
            return Attempt.Failure("连接 GitHub 超时，请检查网络后重试。")
        } catch (error: UnknownHostException) {
            return Attempt.Failure("无法连接 GitHub，请检查网络后重试。")
        } catch (error: IOException) {
            return Attempt.Failure("GitHub 网络请求失败：${error.message ?: "请稍后重试"}")
        }

        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return Attempt.Failure("GitHub 返回的数据无法解析，请稍后重试。")
        val tag = json.optString("tag_name").trim()
        val name = json.optString("name").trim()
        val version = tag.ifBlank { name }
        val comparison = compareVersions(currentVersion, version)
            ?: return Attempt.Failure("无法识别 Release 版本号「$version」。请使用 v1.8.3 这样的标签格式。")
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
            provider = UpdateProvider.GITHUB,
        )
        val result = if (comparison < 0) {
            UpdateResult.Available(currentVersion = currentVersion, latest = info)
        } else {
            UpdateResult.UpToDate(currentVersion = currentVersion, latest = info)
        }
        return Attempt.Success(result)
    }

    private fun getText(url: String, headers: Map<String, String>): Pair<Int, String> {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                headers.forEach { (key, value) -> setRequestProperty(key, value) }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return code to raw
        } finally {
            connection?.disconnect()
        }
    }

    private fun gitCodeErrorMessage(code: Int): String = when (code) {
        404 -> "未找到 GitCode 更新清单（HTTP 404）。请确认仓库公开，且已上传 latest.json 更新清单。"
        in 500..599 -> "GitCode 暂时不可用（HTTP $code），请稍后重试。"
        else -> "GitCode 更新清单返回错误（HTTP $code），请稍后重试。"
    }

    private fun gitHubHttpErrorMessage(code: Int): String = when (code) {
        401 -> "无法访问该仓库（HTTP 401）。检查更新仅支持公开仓库。"
        403 -> "GitHub 拒绝请求或当前网络触发了访问限制（HTTP 403），请稍后重试。"
        404 -> "未找到最新 Release（HTTP 404）。请确认仓库地址正确，并已发布正式 Release。"
        in 500..599 -> "GitHub 暂时不可用（HTTP $code），请稍后重试。"
        else -> "GitHub 返回错误（HTTP $code），请稍后重试。"
    }

    private sealed interface Attempt {
        data class Success(val result: UpdateResult) : Attempt
        data class Failure(val message: String) : Attempt
    }

    private fun UpdateResult.withFallbackNote(note: String?): UpdateResult = when (this) {
        is UpdateResult.Available -> copy(fallbackNote = note)
        is UpdateResult.UpToDate -> copy(fallbackNote = note)
        else -> this
    }
}
