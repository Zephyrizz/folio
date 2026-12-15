package com.folio.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `semantic comparator handles standard and prerelease versions`() {
        assertTrue(SemanticVersionComparator.isRemoteNewer("0.6.4", "v0.6.5"))
        assertTrue(SemanticVersionComparator.isRemoteNewer("0.6.2", "v0.6.10"))
        assertTrue(SemanticVersionComparator.isRemoteNewer("0.6.3-M5", "v0.6.4"))
        assertTrue(SemanticVersionComparator.isRemoteNewer("0.6.4-beta.1", "0.6.4"))
        assertTrue(SemanticVersionComparator.isRemoteNewer("0.6.4", "1.0"))

        assertFalse(SemanticVersionComparator.isRemoteNewer("0.6.4", "v0.6.4"))
        assertFalse(SemanticVersionComparator.isRemoteNewer("0.6.4", "0.6.3"))
        assertFalse(SemanticVersionComparator.isRemoteNewer("0.6.4", "0.6.4-beta.1"))
    }

    @Test
    fun `parseLatestReleaseJson returns UpdateAvailable with safe GitHub url`() {
        val checker = GitHubAppUpdateChecker()
        val payload = """
            {
              "tag_name": "v0.6.5",
              "name": "Folio 0.6.5",
              "body": "- 新增夜间护眼微调\n- 修复部分图集加载",
              "html_url": "https://github.com/Zephyrizz/folio/releases/tag/v0.6.5",
              "published_at": "2026-12-20T08:00:00Z",
              "draft": false
            }
        """.trimIndent()

        val result = checker.parseLatestReleaseJson(payload, "0.6.4")
        assertTrue(result is AppUpdateCheckResult.UpdateAvailable)
        val info = (result as AppUpdateCheckResult.UpdateAvailable).info
        assertEquals("0.6.5", info.latestVersion)
        assertEquals("Folio 0.6.5", info.releaseTitle)
        assertTrue(info.releaseNotes.contains("夜间护眼微调"))
        assertEquals("https://github.com/Zephyrizz/folio/releases/tag/v0.6.5", info.releasePageUrl)
    }

    @Test
    fun `parseLatestReleaseJson falls back to default url when html_url is non-github`() {
        val checker = GitHubAppUpdateChecker()
        val payload = """
            {
              "tag_name": "v0.7.0",
              "name": "Folio 0.7.0",
              "body": "update",
              "html_url": "http://evil.example.com/folio.apk",
              "draft": false
            }
        """.trimIndent()

        val result = checker.parseLatestReleaseJson(payload, "0.6.4")
        assertTrue(result is AppUpdateCheckResult.UpdateAvailable)
        val info = (result as AppUpdateCheckResult.UpdateAvailable).info
        assertEquals(GitHubAppUpdateChecker.DEFAULT_RELEASE_PAGE_URL, info.releasePageUrl)
    }

    @Test
    fun `parseLatestReleaseJson returns UpToDate when remote is same or older`() {
        val checker = GitHubAppUpdateChecker()
        val payload = """
            {
              "tag_name": "v0.6.4",
              "name": "Folio 0.6.4",
              "html_url": "https://github.com/Zephyrizz/folio/releases/tag/v0.6.4",
              "draft": false
            }
        """.trimIndent()

        val result = checker.parseLatestReleaseJson(payload, "0.6.4")
        assertEquals(AppUpdateCheckResult.UpToDate("0.6.4", "0.6.4"), result)
    }

    @Test
    fun `parseLatestReleaseJson rejects draft or blank tag`() {
        val checker = GitHubAppUpdateChecker()
        val draftJson = """{"tag_name":"v0.6.5","draft":true}"""
        val blankTagJson = """{"tag_name":"   ","draft":false}"""

        assertTrue(checker.parseLatestReleaseJson(draftJson, "0.6.4") is AppUpdateCheckResult.Failed)
        assertTrue(checker.parseLatestReleaseJson(blankTagJson, "0.6.4") is AppUpdateCheckResult.Failed)
    }
}
