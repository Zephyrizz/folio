package com.folio.feature.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VideoAudioDiagnosticsTest {

    @Before
    fun setUp() {
        VideoAudioDiagnostics.clear()
    }

    @Test
    fun ringBufferEvictsOldestEntriesBeyondCapacity() {
        val total = VideoAudioDiagnostics.MAX_EVENTS + 15
        for (i in 1..total) {
            VideoAudioDiagnostics.record("Test", "event_$i")
        }
        val snapshot = VideoAudioDiagnostics.snapshotEvents()
        assertEquals(VideoAudioDiagnostics.MAX_EVENTS, snapshot.size)
        assertFalse(snapshot.any { it.endsWith("event_1") })
        assertTrue(snapshot.first().endsWith("event_16"))
        assertTrue(snapshot.last().endsWith("event_$total"))
    }

    @Test
    fun sanitizeUrlForLogMasksSensitiveParamsAndPreservesSafeOnes() {
        val raw = "https://f.video.weibocdn.com/o0/abc.mp4?label=mp4_720p&template=1280x720.25.0&Expires=1765000000&ssig=SECRET123&KID=unistore&token=TOK999&sub=MYSUB"
        val sanitized = VideoAudioDiagnostics.sanitizeUrlForLog(raw)
        assertTrue(sanitized.contains("https://f.video.weibocdn.com/o0/abc.mp4"))
        assertTrue(sanitized.contains("label=mp4_720p"))
        assertTrue(sanitized.contains("template=1280x720.25.0"))
        assertFalse(sanitized.contains("SECRET123"))
        assertFalse(sanitized.contains("1765000000"))
        assertFalse(sanitized.contains("unistore"))
        assertFalse(sanitized.contains("TOK999"))
        assertFalse(sanitized.contains("MYSUB"))
        assertTrue(sanitized.contains("ssig=<redacted>"))
        assertTrue(sanitized.contains("Expires=<redacted>"))
        assertTrue(sanitized.contains("token=<redacted>"))
    }

    @Test
    fun sanitizeSensitiveTextRedactsCookiesAndAuthHeaders() {
        val raw = "Request failed\nCookie: SUB=secretSub; SUBP=secretSubp; XSRF-TOKEN=abc123\nAuthorization: Bearer xyz999\nssig=sigval"
        val sanitized = VideoAudioDiagnostics.sanitizeSensitiveText(raw)
        assertFalse(sanitized.contains("secretSub"))
        assertFalse(sanitized.contains("secretSubp"))
        assertFalse(sanitized.contains("abc123"))
        assertFalse(sanitized.contains("xyz999"))
        assertFalse(sanitized.contains("sigval"))
        assertTrue(sanitized.contains("Cookie: <redacted>"))
        assertTrue(sanitized.contains("Authorization: <redacted>"))
        assertTrue(sanitized.contains("ssig=<redacted>"))
    }
}
