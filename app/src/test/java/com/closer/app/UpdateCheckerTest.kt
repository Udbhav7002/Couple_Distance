package com.closer.app

import com.closer.app.util.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `isNewerVersion handles semver tags and debug suffixes`() {
        assertTrue(UpdateChecker.isNewerVersion("v2.0.2", "2.0.1"))
        assertTrue(UpdateChecker.isNewerVersion("2.0.10", "2.0.9"))
        assertTrue(UpdateChecker.isNewerVersion("v2.1.0", "2.0.1-debug"))
        assertFalse(UpdateChecker.isNewerVersion("v2.0.1", "2.0.1"))
        assertFalse(UpdateChecker.isNewerVersion("v1.9.9", "2.0.1"))
        assertFalse(UpdateChecker.isNewerVersion("bad", "2.0.1"))
    }

    @Test
    fun `parseRedirectLocation parses GitHub latest release redirect cleanly`() {
        val u = UpdateChecker.parseRedirectLocation(
            "https://github.com/Udbhav7002/Couple_Distance/releases/tag/v2.0.2",
            "2.0.1",
        )
        assertNotNull(u)
        assertEquals("2.0.2", u!!.version)
        assertEquals(
            "https://github.com/Udbhav7002/Couple_Distance/releases/download/v2.0.2/Closer-v2.0.2.apk",
            u.downloadUrl,
        )
        assertNull(
            UpdateChecker.parseRedirectLocation(
                "https://github.com/Udbhav7002/Couple_Distance/releases/tag/v2.0.1",
                "2.0.1",
            ),
        )
        assertNull(UpdateChecker.parseRedirectLocation("https://github.com/Udbhav7002/Couple_Distance/releases", "2.0.1"))
    }

    @Test
    fun `parseReleaseJson picks apk asset and skips drafts or prereleases`() {
        val releaseJson = """
            {
              "tag_name": "v2.0.2",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/Udbhav7002/Couple_Distance/releases/tag/v2.0.2",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"},
                {"name": "Closer-v2.0.2.apk", "browser_download_url": "https://github.com/Udbhav7002/Couple_Distance/releases/download/v2.0.2/Closer-v2.0.2.apk"}
              ]
            }
        """.trimIndent()
        val update = UpdateChecker.parseReleaseJson(releaseJson, "2.0.1")
        assertNotNull(update)
        assertEquals("2.0.2", update!!.version)
        assertTrue(update.downloadUrl.endsWith("Closer-v2.0.2.apk"))

        assertNull(UpdateChecker.parseReleaseJson(releaseJson, "2.0.2"))
        assertNull(UpdateChecker.parseReleaseJson(releaseJson.replace("\"draft\": false", "\"draft\": true"), "2.0.1"))
        assertNull(UpdateChecker.parseReleaseJson(releaseJson.replace("\"prerelease\": false", "\"prerelease\": true"), "2.0.1"))
        assertNull(UpdateChecker.parseReleaseJson("not-json", "2.0.1"))
    }
}
