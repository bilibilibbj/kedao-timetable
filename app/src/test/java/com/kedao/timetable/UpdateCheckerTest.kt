package com.kedao.timetable

import com.kedao.timetable.update.UpdateChecker
import com.kedao.timetable.update.UpdateProvider
import com.kedao.timetable.update.UpdateResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private fun parse(input: String, provider: UpdateProvider = UpdateProvider.GITHUB) =
        UpdateChecker.parseRepo(input, provider)

    @Test
    fun `parses owner slash repo and full GitHub URLs`() {
        assertEquals("owner/repo", parse("owner/repo")?.slug)
        assertEquals("owner/repo", parse("  https://github.com/owner/repo/  ")?.slug)
        assertEquals("owner/repo", parse("https://github.com/owner/repo.git")?.slug)
        assertEquals("owner/repo", parse("https://github.com/owner/repo/releases")?.slug)
        assertEquals("owner/repo", parse("github.com/owner/repo")?.slug)
        assertEquals(
            "https://api.github.com/repos/owner/repo/releases/latest",
            parse("owner/repo")?.apiLatestUrl,
        )
        assertEquals(UpdateProvider.GITHUB, parse("owner/repo")?.provider)
    }

    @Test
    fun `parses GitCode repository paths and URLs`() {
        assertEquals("baibaijun/kedao-timetable", parse("baibaijun/kedao-timetable", UpdateProvider.GITCODE)?.slug)
        assertEquals(
            "baibaijun/kedao-timetable",
            parse("https://gitcode.com/baibaijun/kedao-timetable/releases", UpdateProvider.GITCODE)?.slug,
        )
        assertEquals(
            "baibaijun/kedao-timetable",
            parse("gitcode.com/baibaijun/kedao-timetable.git", UpdateProvider.GITCODE)?.slug,
        )
        assertEquals(
            "https://gitcode.com/baibaijun/kedao-timetable/releases/download/update-manifest/latest.json",
            parse("baibaijun/kedao-timetable", UpdateProvider.GITCODE)?.gitcodeManifestUrl,
        )
        assertEquals(UpdateProvider.GITCODE, parse("baibaijun/kedao-timetable", UpdateProvider.GITCODE)?.provider)
    }

    @Test
    fun `rejects malformed sources and URLs from the wrong provider`() {
        assertNull(parse(""))
        assertNull(parse("owner"))
        assertNull(parse("owner/"))
        assertNull(parse("https://gitlab.com/owner/repo"))
        assertNull(parse("owner/repo with space"))
        assertNull(parse("https://github.com/only-owner"))
        assertNull(parse("https://github.com/owner/repo", UpdateProvider.GITCODE))
        assertNull(parse("https://gitcode.com/owner/repo", UpdateProvider.GITHUB))
        assertNull(parse("gitlab.com/owner/repo", UpdateProvider.GITCODE))
        assertNull(parse("gitlab.com/owner/repo", UpdateProvider.GITHUB))
    }

    @Test
    fun `compares dotted versions numerically`() {
        assertTrue((UpdateChecker.compareVersions("1.6.0", "v1.7.0") ?: 0) < 0)
        assertTrue((UpdateChecker.compareVersions("1.9.0", "v1.10.0") ?: 0) < 0)
        assertTrue((UpdateChecker.compareVersions("1.10.0", "1.9.9") ?: 0) > 0)
        assertTrue((UpdateChecker.compareVersions("1.7.0", "1.7.0") ?: 0) == 0)
        assertTrue((UpdateChecker.compareVersions("1.7", "v1.7.0") ?: 0) == 0)
    }

    @Test
    fun `ignores release suffixes when comparing versions`() {
        assertTrue((UpdateChecker.compareVersions("1.7.0", "v1.7.0-beta.1") ?: 0) == 0)
        assertTrue((UpdateChecker.compareVersions("1.6.1", "v1.6.0-beta.1") ?: 0) > 0)
        assertTrue((UpdateChecker.compareVersions("1.6.0", "release-v2.0") ?: 0) < 0)
    }

    @Test
    fun `returns null when a version has no numeric component`() {
        assertNull(UpdateChecker.compareVersions("nightly", "v1.7.0"))
        assertNull(UpdateChecker.compareVersions("1.7.0", "latest"))
        assertNotNull(parse("kedao/kedao-timetable"))
        assertNotNull(parse("baibaijun/kedao-timetable", UpdateProvider.GITCODE))
    }

    @Test
    fun `parses GitCode latest manifest into a newer release`() {
        val repo = parse("baibaijun/kedao-timetable", UpdateProvider.GITCODE)!!
        val manifest = """
            {
              "version": "1.8.1",
              "tag": "v1.8.1",
              "name": "课岛 1.8.1",
              "notes": "GitCode 优先，GitHub 备用",
              "releaseUrl": "https://gitcode.com/baibaijun/kedao-timetable/releases/tag/v1.8.1",
              "apkUrl": "https://gitcode.com/baibaijun/kedao-timetable/releases/download/v1.8.1/kedao-timetable-1.8.1-release.apk",
              "publishedAt": "2026-12-17T20:30:37+08:00"
            }
        """.trimIndent()
        val result = UpdateChecker.parseGitCodeManifest(manifest, repo, "1.8.0")
        assertTrue(result is UpdateResult.Available)
        result as UpdateResult.Available
        assertEquals("1.8.1", result.latest.version)
        assertEquals("v1.8.1", result.latest.tagName)
        assertEquals(UpdateProvider.GITCODE, result.latest.provider)
        assertEquals("baibaijun/kedao-timetable", result.latest.repoSlug)
        assertEquals(
            "https://gitcode.com/baibaijun/kedao-timetable/releases/download/v1.8.1/kedao-timetable-1.8.1-release.apk",
            result.latest.apkUrl,
        )
    }

    @Test
    fun `handles up to date or invalid GitCode manifests`() {
        val repo = parse("baibaijun/kedao-timetable", UpdateProvider.GITCODE)!!
        val same = UpdateChecker.parseGitCodeManifest("""{"version":"1.8.1"}""", repo, "1.8.1")
        assertTrue(same is UpdateResult.UpToDate)
        val invalid = UpdateChecker.parseGitCodeManifest("not-json", repo, "1.8.0")
        assertTrue(invalid is UpdateResult.Error)
        val noVersion = UpdateChecker.parseGitCodeManifest("""{"tag":"nightly"}""", repo, "1.8.0")
        assertTrue(noVersion is UpdateResult.Error)
    }

    @Test
    fun `daily foreground update check is due once per calendar day`() {
        assertTrue(UpdateChecker.isDailyCheckDue(lastCheckDay = 0L, todayEpochDay = 20_000L))
        assertTrue(UpdateChecker.isDailyCheckDue(lastCheckDay = 19_999L, todayEpochDay = 20_000L))
        assertTrue(!UpdateChecker.isDailyCheckDue(lastCheckDay = 20_000L, todayEpochDay = 20_000L))
    }
}
