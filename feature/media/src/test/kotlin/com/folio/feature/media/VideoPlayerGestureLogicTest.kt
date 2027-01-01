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

    @Test
    fun `subtitle transform hides during opening and stays identity when idle open`() {
        val opening = computeVideoSubtitleLayerTransform(
            isOpening = true,
            isClosing = false,
            isSharedClose = false,
            isInPipMode = false,
            predictiveProgress = 0.5f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0f,
            closeStartScale = 1f,
            closeStartTx = 0f,
        )
        assertFalse(opening.visible)
        assertEquals(0f, opening.alpha, 0.0001f)

        val idle = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = false,
            isSharedClose = false,
            isInPipMode = false,
            predictiveProgress = 0f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0f,
            closeStartScale = 1f,
            closeStartTx = 0f,
        )
        assertTrue(idle.visible)
        assertEquals(1f, idle.scale, 0.0001f)
        assertEquals(0f, idle.translationX, 0.0001f)
        assertEquals(1f, idle.alpha, 0.0001f)
    }

    @Test
    fun `subtitle transform matches video layer during left and right predictive back`() {
        val fromLeft = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = false,
            isSharedClose = false,
            isInPipMode = false,
            predictiveProgress = 0.5f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0f,
            closeStartScale = 1f,
            closeStartTx = 0f,
        )
        assertTrue(fromLeft.visible)
        assertEquals(0.92f, fromLeft.scale, 0.0001f)
        assertEquals(30f, fromLeft.translationX, 0.0001f)
        assertEquals(1f, fromLeft.alpha, 0.0001f)

        val fromRight = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = false,
            isSharedClose = false,
            isInPipMode = false,
            predictiveProgress = 0.5f,
            predictiveSwipeFromRight = true,
            viewportWidthPx = 1000f,
            closeProgress = 0f,
            closeStartScale = 1f,
            closeStartTx = 0f,
        )
        assertTrue(fromRight.visible)
        assertEquals(0.92f, fromRight.scale, 0.0001f)
        assertEquals(-30f, fromRight.translationX, 0.0001f)
        assertEquals(1f, fromRight.alpha, 0.0001f)
    }

    @Test
    fun `subtitle transform is C0 continuous on close commit and fades appropriately`() {
        val sharedStart = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = true,
            isSharedClose = true,
            isInPipMode = false,
            predictiveProgress = 0f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0f,
            closeStartScale = 0.92f,
            closeStartTx = 30f,
        )
        assertTrue(sharedStart.visible)
        assertEquals(0.92f, sharedStart.scale, 0.0001f)
        assertEquals(30f, sharedStart.translationX, 0.0001f)
        assertEquals(1f, sharedStart.alpha, 0.0001f)

        val sharedMid = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = true,
            isSharedClose = true,
            isInPipMode = false,
            predictiveProgress = 0f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0.34f,
            closeStartScale = 0.92f,
            closeStartTx = 30f,
        )
        assertFalse(sharedMid.visible)
        assertEquals(0f, sharedMid.alpha, 0.0001f)

        val fallbackStart = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = true,
            isSharedClose = false,
            isInPipMode = false,
            predictiveProgress = 0f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0f,
            closeStartScale = 0.92f,
            closeStartTx = -30f,
        )
        assertTrue(fallbackStart.visible)
        assertEquals(0.92f, fallbackStart.scale, 0.0001f)
        assertEquals(-30f, fallbackStart.translationX, 0.0001f)
        assertEquals(1f, fallbackStart.alpha, 0.0001f)

        val fallbackMid = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = true,
            isSharedClose = false,
            isInPipMode = false,
            predictiveProgress = 0f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0.5f,
            closeStartScale = 0.92f,
            closeStartTx = -30f,
        )
        assertTrue(fallbackMid.visible)
        assertEquals(0.92f * 0.93f, fallbackMid.scale, 0.0001f)
        assertEquals(-30f * 1.175f, fallbackMid.translationX, 0.0001f)
        assertEquals(0.5f, fallbackMid.alpha, 0.0001f)
    }

    @Test
    fun `subtitle transform stays untransformed in pip mode and hides on pip close`() {
        val pipOpen = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = false,
            isSharedClose = false,
            isInPipMode = true,
            predictiveProgress = 0.8f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0f,
            closeStartScale = 1f,
            closeStartTx = 0f,
        )
        assertTrue(pipOpen.visible)
        assertEquals(1f, pipOpen.scale, 0.0001f)
        assertEquals(0f, pipOpen.translationX, 0.0001f)
        assertEquals(1f, pipOpen.alpha, 0.0001f)

        val pipClosing = computeVideoSubtitleLayerTransform(
            isOpening = false,
            isClosing = true,
            isSharedClose = false,
            isInPipMode = true,
            predictiveProgress = 0f,
            predictiveSwipeFromRight = false,
            viewportWidthPx = 1000f,
            closeProgress = 0.2f,
            closeStartScale = 1f,
            closeStartTx = 0f,
        )
        assertFalse(pipClosing.visible)
        assertEquals(0f, pipClosing.alpha, 0.0001f)
    }
}
