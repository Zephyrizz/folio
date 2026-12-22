package com.folio.feature.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlayerGestureLogicTest {

    @Test
    fun `active long press boost ignores vertical and horizontal drags`() {
        assertFalse(canActivateLongPressBoost(VideoGestureMode.LONG_PRESS_BOOST))
        assertFalse(shouldApplyVerticalAdjustment(VideoGestureMode.LONG_PRESS_BOOST))
        assertFalse(shouldApplyHorizontalSeek(VideoGestureMode.LONG_PRESS_BOOST))

        val leftVertical = resolveLockedGestureMode(
            currentMode = VideoGestureMode.LONG_PRESS_BOOST,
            totalDx = 0f,
            totalDy = -240f,
            touchSlop = 16f,
            downX = 100f,
            viewportWidthPx = 1080f,
        )
        assertEquals(VideoGestureMode.LONG_PRESS_BOOST, leftVertical)

        val rightVertical = resolveLockedGestureMode(
            currentMode = VideoGestureMode.LONG_PRESS_BOOST,
            totalDx = 0f,
            totalDy = 300f,
            touchSlop = 16f,
            downX = 900f,
            viewportWidthPx = 1080f,
        )
        assertEquals(VideoGestureMode.LONG_PRESS_BOOST, rightVertical)

        val horizontal = resolveLockedGestureMode(
            currentMode = VideoGestureMode.LONG_PRESS_BOOST,
            totalDx = 260f,
            totalDy = 10f,
            touchSlop = 16f,
            downX = 500f,
            viewportWidthPx = 1080f,
        )
        assertEquals(VideoGestureMode.LONG_PRESS_BOOST, horizontal)
    }

    @Test
    fun `vertical drag past slop locks left side to brightness and right side to volume`() {
        val leftMode = resolveLockedGestureMode(
            currentMode = VideoGestureMode.NONE,
            totalDx = 4f,
            totalDy = -48f,
            touchSlop = 16f,
            downX = 200f,
            viewportWidthPx = 1080f,
        )
        assertEquals(VideoGestureMode.VERTICAL_BRIGHTNESS, leftMode)
        assertTrue(shouldApplyVerticalAdjustment(leftMode))
        assertFalse(shouldApplyHorizontalSeek(leftMode))
        assertFalse(canActivateLongPressBoost(leftMode))

        val rightMode = resolveLockedGestureMode(
            currentMode = VideoGestureMode.NONE,
            totalDx = 2f,
            totalDy = 48f,
            touchSlop = 16f,
            downX = 800f,
            viewportWidthPx = 1080f,
        )
        assertEquals(VideoGestureMode.VERTICAL_VOLUME, rightMode)
        assertTrue(shouldApplyVerticalAdjustment(rightMode))
        assertFalse(shouldApplyHorizontalSeek(rightMode))
        assertFalse(canActivateLongPressBoost(rightMode))
    }

    @Test
    fun `horizontal drag past slop locks to seek and blocks long press boost`() {
        val mode = resolveLockedGestureMode(
            currentMode = VideoGestureMode.NONE,
            totalDx = 60f,
            totalDy = 12f,
            touchSlop = 16f,
            downX = 300f,
            viewportWidthPx = 1080f,
        )
        assertEquals(VideoGestureMode.HORIZONTAL_SEEK, mode)
        assertTrue(shouldApplyHorizontalSeek(mode))
        assertFalse(shouldApplyVerticalAdjustment(mode))
        assertFalse(canActivateLongPressBoost(mode))
    }

    @Test
    fun `sub slop jitter keeps none mode and allows long press boost`() {
        val mode = resolveLockedGestureMode(
            currentMode = VideoGestureMode.NONE,
            totalDx = 12f,
            totalDy = -16f,
            touchSlop = 16f,
            downX = 200f,
            viewportWidthPx = 1080f,
        )
        assertEquals(VideoGestureMode.NONE, mode)
        assertTrue(canActivateLongPressBoost(mode))
        assertFalse(shouldApplyVerticalAdjustment(mode))
        assertFalse(shouldApplyHorizontalSeek(mode))
    }
}
