package com.kedao.timetable

import com.kedao.timetable.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    @Test
    fun `parses owner slash repo and full GitHub URLs`() {
        assertEquals("owner/repo", UpdateChecker.parseRepo("owner/repo")?.slug)
        assertEquals("owner/repo", UpdateChecker.parseRepo("  https://github.com/owner/repo/  ")?.slug)
        assertEquals("owner/repo", UpdateChecker.parseRepo("https://github.com/owner/repo.git")?.slug)
        assertEquals("owner/repo", UpdateChecker.parseRepo("https://github.com/owner/repo/releases")?.slug)
        assertEquals("owner/repo", UpdateChecker.parseRepo("github.com/owner/repo")?.slug)
        assertEquals(
            "https://api.github.com/repos/owner/repo/releases/latest",
            UpdateChecker.parseRepo("owner/repo")?.apiLatestUrl,
        )
    }

    @Test
    fun `rejects malformed or non GitHub sources`() {
        assertNull(UpdateChecker.parseRepo(""))
        assertNull(UpdateChecker.parseRepo("owner"))
        assertNull(UpdateChecker.parseRepo("owner/"))
        assertNull(UpdateChecker.parseRepo("https://gitlab.com/owner/repo"))
        assertNull(UpdateChecker.parseRepo("owner/repo with space"))
        assertNull(UpdateChecker.parseRepo("https://github.com/only-owner"))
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
        assertNotNull(UpdateChecker.parseRepo("kedao/kedao-timetable"))
    }
}
