package com.folio.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XActionEffectsMathTest {

    @Test
    fun `like thumb transform rests at start and end and pops with tilt mid-animation`() {
        val start = evaluateLikeThumbTransform(0f)
        val end = evaluateLikeThumbTransform(1f)
        assertEquals(1f, start.scale, 1e-4f)
        assertEquals(0f, start.rotationDeg, 1e-4f)
        assertEquals(1f, end.scale, 1e-4f)
        assertEquals(0f, end.rotationDeg, 1e-4f)

        val anticipation = evaluateLikeThumbTransform(0.14f)
        assertTrue(anticipation.scale < 0.8f)

        val peak = evaluateLikeThumbTransform(0.42f)
        assertTrue(peak.scale > 1.25f)
        assertTrue(peak.rotationDeg < -10f)
    }

    @Test
    fun `like burst ring expands monotonically and fades out cleanly`() {
        val start = evaluateLikeBurstRing(0f)
        val mid = evaluateLikeBurstRing(0.24f)
        val end = evaluateLikeBurstRing(0.48f)
        val after = evaluateLikeBurstRing(0.8f)

        assertEquals(0f, start.alpha, 1e-4f)
        assertTrue(mid.radiusFraction > 0.5f)
        assertTrue(mid.alpha > 0f && mid.alpha < 1f)
        assertTrue(mid.strokeFraction > 0f && mid.strokeFraction < 1f)
        assertEquals(0f, end.alpha, 1e-4f)
        assertEquals(0f, after.alpha, 1e-4f)
    }

    @Test
    fun `like burst particles launch after delay and vanish at end`() {
        assertEquals(0f, evaluateLikeBurstParticle(0.10f).alpha, 1e-4f)

        val flying = evaluateLikeBurstParticle(0.45f)
        assertTrue(flying.distanceFraction > 0.3f)
        assertTrue(flying.radiusFraction > 0.5f)
        assertEquals(1f, flying.alpha, 1e-4f)

        val fading = evaluateLikeBurstParticle(0.85f)
        assertTrue(fading.distanceFraction > flying.distanceFraction)
        assertTrue(fading.radiusFraction < flying.radiusFraction)
        assertTrue(fading.alpha < 1f && fading.alpha > 0f)

        val done = evaluateLikeBurstParticle(1f)
        assertEquals(0f, done.alpha, 1e-4f)
        assertEquals(0f, done.radiusFraction, 1e-4f)
    }

    @Test
    fun `repost spin rotates smoothly to 180 degrees and resets at boundaries`() {
        assertEquals(0f, evaluateRepostSpinDegrees(0f), 1e-4f)
        val mid = evaluateRepostSpinDegrees(0.5f)
        assertTrue(mid > 120f && mid < 180f)
        assertEquals(0f, evaluateRepostSpinDegrees(1f), 1e-4f)
    }

    @Test
    fun `repost scale anticipates, pops, and settles back to 1`() {
        assertEquals(1f, evaluateRepostScale(0f), 1e-4f)
        assertTrue(evaluateRepostScale(0.18f) < 0.85f)
        assertTrue(evaluateRepostScale(0.52f) > 1.2f)
        assertEquals(1f, evaluateRepostScale(1f), 1e-4f)
    }
}
