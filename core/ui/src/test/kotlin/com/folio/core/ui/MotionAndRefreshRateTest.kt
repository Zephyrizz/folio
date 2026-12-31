package com.folio.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class MotionAndRefreshRateTest {

    @Test
    fun selectBestRefreshRateModePreservesActiveResolution() {
        val modes = listOf(
            DisplayModeCandidate(modeId = 1, physicalWidth = 1440, physicalHeight = 3120, refreshRate = 60f),
            DisplayModeCandidate(modeId = 2, physicalWidth = 1440, physicalHeight = 3120, refreshRate = 90f),
            DisplayModeCandidate(modeId = 3, physicalWidth = 1080, physicalHeight = 2340, refreshRate = 90f),
            DisplayModeCandidate(modeId = 4, physicalWidth = 1080, physicalHeight = 2340, refreshRate = 60f),
        )

        val fhdBest = selectBestRefreshRateMode(modes, currentWidth = 1080, currentHeight = 2340)
        assertNotNull(fhdBest)
        assertEquals(3, fhdBest!!.modeId)
        assertEquals(90f, fhdBest.refreshRate, 0.01f)

        val qhdBest = selectBestRefreshRateMode(modes, currentWidth = 1440, currentHeight = 3120)
        assertNotNull(qhdBest)
        assertEquals(2, qhdBest!!.modeId)
        assertEquals(90f, qhdBest.refreshRate, 0.01f)
    }

    @Test
    fun selectBestRefreshRateModeFallsBackAndHandlesEmpty() {
        assertNull(selectBestRefreshRateMode(emptyList(), currentWidth = 1080, currentHeight = 2340))

        val modes = listOf(
            DisplayModeCandidate(modeId = 10, physicalWidth = 1280, physicalHeight = 2800, refreshRate = 60f),
            DisplayModeCandidate(modeId = 11, physicalWidth = 1280, physicalHeight = 2800, refreshRate = 120f),
        )
        val fallback = selectBestRefreshRateMode(modes, currentWidth = 1080, currentHeight = 2340)
        assertNotNull(fallback)
        assertEquals(11, fallback!!.modeId)
    }

    @Test
    fun criticallyDampedLaunchVelocitiesHaveZeroOvershoot() {
        val pageOmega = sqrt(FolioMotion.PageSpringStiffness)
        val modalOmega = sqrt(FolioMotion.ModalSpringStiffness)

        assertTrue(FolioMotion.PageLaunchVelocity > 0f && FolioMotion.PageLaunchVelocity < pageOmega)
        assertTrue(FolioMotion.ModalLaunchVelocity > 0f && FolioMotion.ModalLaunchVelocity < modalOmega)
        assertTrue(
            FolioMotion.GestureDismissLaunchVelocity > 0f &&
                FolioMotion.GestureDismissLaunchVelocity < modalOmega,
        )
    }

    @Test
    fun shouldApplyStateDuringRouteMotionHoldsNonUrgentAndAllowsBypass() {
        assertFalse(
            shouldApplyStateDuringRouteMotion(
                isRouteMoving = true,
                hasChanged = true,
                bypassHold = false,
            ),
        )
        assertTrue(
            shouldApplyStateDuringRouteMotion(
                isRouteMoving = true,
                hasChanged = true,
                bypassHold = true,
            ),
        )
        assertTrue(
            shouldApplyStateDuringRouteMotion(
                isRouteMoving = false,
                hasChanged = true,
                bypassHold = false,
            ),
        )
        assertFalse(
            shouldApplyStateDuringRouteMotion(
                isRouteMoving = false,
                hasChanged = false,
                bypassHold = true,
            ),
        )
    }

    @Test
    fun popoverCloseLaunchVelocityHasZeroUndershootAtAnyInterruptionPoint() {
        val closeOmega = sqrt(FolioMotion.PopoverCloseStiffness)
        assertTrue(FolioMotion.PopoverCloseLaunchVelocity < 0f)
        assertTrue(abs(FolioMotion.PopoverCloseLaunchVelocity) < closeOmega)

        assertEquals(0f, popoverDismissLaunchVelocity(0f), 0.0001f)
        assertEquals(
            FolioMotion.PopoverCloseLaunchVelocity,
            popoverDismissLaunchVelocity(1f),
            0.0001f,
        )
        assertEquals(
            FolioMotion.PopoverCloseLaunchVelocity * 0.45f,
            popoverDismissLaunchVelocity(0.45f),
            0.0001f,
        )
        assertEquals(
            FolioMotion.PopoverCloseLaunchVelocity,
            popoverDismissLaunchVelocity(1.25f),
            0.0001f,
        )
    }

    @Test
    fun computePopoverMotionFrameChoreographsOpenCloseAndClamp() {
        val closed = computePopoverMotionFrame(
            progress = 0f,
            isOpening = false,
            isDark = false,
            maxRisePx = 20f,
            contentDriftPx = 12f,
        )
        assertEquals(0.78f, closed.scaleX, 0.0001f)
        assertEquals(0.66f, closed.scaleY, 0.0001f)
        assertEquals(-20f, closed.translationYPx, 0.0001f)
        assertEquals(0f, closed.containerAlpha, 0.0001f)
        assertEquals(0f, closed.contentAlpha, 0.0001f)
        assertEquals(-12f, closed.contentTranslationYPx, 0.0001f)
        assertEquals(0f, closed.scrimAlpha, 0.0001f)

        val opened = computePopoverMotionFrame(
            progress = 1f,
            isOpening = true,
            isDark = true,
            maxRisePx = 20f,
            contentDriftPx = 12f,
        )
        assertEquals(1f, opened.scaleX, 0.0001f)
        assertEquals(1f, opened.scaleY, 0.0001f)
        assertEquals(0f, opened.translationYPx, 0.0001f)
        assertEquals(1f, opened.containerAlpha, 0.0001f)
        assertEquals(1f, opened.contentAlpha, 0.0001f)
        assertEquals(0f, opened.contentTranslationYPx, 0.0001f)
        assertEquals(0.22f, opened.scrimAlpha, 0.0001f)

        val midOpen = computePopoverMotionFrame(
            progress = 0.30f,
            isOpening = true,
            isDark = false,
            maxRisePx = 20f,
            contentDriftPx = 12f,
        )
        assertTrue(midOpen.containerAlpha > midOpen.contentAlpha)

        val overshot = computePopoverMotionFrame(
            progress = 1.02f,
            isOpening = true,
            isDark = false,
            maxRisePx = 20f,
            contentDriftPx = 12f,
        )
        assertTrue(overshot.scaleX > 1f && overshot.scaleY > 1f)
        assertEquals(1f, overshot.containerAlpha, 0.0001f)
        assertEquals(1f, overshot.contentAlpha, 0.0001f)
        assertEquals(0f, overshot.contentTranslationYPx, 0.0001f)
        assertEquals(0.055f, overshot.scrimAlpha, 0.0001f)
    }
}
