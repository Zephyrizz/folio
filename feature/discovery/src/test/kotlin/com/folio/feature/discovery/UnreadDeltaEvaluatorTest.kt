package com.folio.feature.discovery

import com.folio.core.network.UnreadCountSummary
import com.folio.feature.discovery.notifications.UnreadDeltaEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnreadDeltaEvaluatorTest {

    @Test
    fun `evaluate notifies on new unread counts and dedupes unchanged fingerprint`() {
        val summary = UnreadCountSummary(
            mentionStatus = 1,
            cmt = 2,
            attitude = 4,
            follower = 1,
        )
        val first = UnreadDeltaEvaluator.evaluate(summary, previousFingerprint = "")
        assertTrue(first.shouldNotify)
        assertEquals("1:0:2:4:1", first.nextFingerprint)
        assertTrue(first.summaryText.contains("1条@微博"))
        assertTrue(first.summaryText.contains("2条新评论"))
        assertTrue(first.summaryText.contains("4个赞"))
        assertTrue(first.summaryText.contains("1位新粉丝"))

        val second = UnreadDeltaEvaluator.evaluate(summary, previousFingerprint = first.nextFingerprint)
        assertFalse(second.shouldNotify)
        assertEquals("", second.summaryText)
    }

    @Test
    fun `evaluate clears fingerprint when unread count drops to zero`() {
        val zero = UnreadCountSummary()
        val decision = UnreadDeltaEvaluator.evaluate(zero, previousFingerprint = "1:0:2:4:1")
        assertFalse(decision.shouldNotify)
        assertEquals("", decision.nextFingerprint)
    }

    @Test
    fun `evaluate respects includeDm toggle for direct message unread counts`() {
        val dmOnly = UnreadCountSummary(dm = 2, dmPublic = 1)
        val excluded = UnreadDeltaEvaluator.evaluate(dmOnly, previousFingerprint = "", includeDm = false)
        assertFalse(excluded.shouldNotify)
        assertEquals("", excluded.nextFingerprint)

        val included = UnreadDeltaEvaluator.evaluate(dmOnly, previousFingerprint = "", includeDm = true)
        assertTrue(included.shouldNotify)
        assertEquals("0:0:0:0:0:2:1", included.nextFingerprint)
        assertTrue(included.summaryText.contains("3条新私信"))
    }
}
