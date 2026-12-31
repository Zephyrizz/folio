package com.folio.feature.media

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TiledLongImageZoomMathTest {

    @Test
    fun `clampLongImageOffset returns zero when scale is near 1`() {
        val offset = clampLongImageOffset(
            offset = Offset(120f, -80f),
            scale = 1.0f,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        assertEquals(Offset.Zero, offset)
    }

    @Test
    fun `clampLongImageOffset clamps horizontally and vertically to scaled edge bounds`() {
        // At 2x scale: maxX = (2160 - 1080) / 2 = 540, maxY = (4800 - 2400) / 2 = 1200
        val clamped = clampLongImageOffset(
            offset = Offset(900f, -1500f),
            scale = 2f,
            viewportWidth = 1080f,
            viewportHeight = 2400f,
        )
        assertEquals(540f, clamped.x, 0.01f)
        assertEquals(-1200f, clamped.y, 0.01f)
    }

    @Test
    fun `computeLongImageDoubleTapZoom zooms in around focal point and zooms back out`() {
        val (zoomedScale, zoomedOffset) = computeLongImageDoubleTapZoom(
            tapOffset = Offset(270f, 600f),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            currentScale = 1f,
            targetScale = 2.5f,
        )
        assertEquals(2.5f, zoomedScale, 0.01f)
        // center = (540, 1200), rawX = (540 - 270) * 1.5 = 405, rawY = (1200 - 600) * 1.5 = 900
        assertEquals(405f, zoomedOffset.x, 0.01f)
        assertEquals(900f, zoomedOffset.y, 0.01f)

        val (resetScale, resetOffset) = computeLongImageDoubleTapZoom(
            tapOffset = Offset(540f, 1200f),
            viewportWidth = 1080f,
            viewportHeight = 2400f,
            currentScale = zoomedScale,
            targetScale = 2.5f,
        )
        assertEquals(1f, resetScale, 0.01f)
        assertEquals(Offset.Zero, resetOffset)
    }

    @Test
    fun `computeLongImageDoubleTapZoom clamps corner focal point to viewport edges`() {
        val (zoomedScale, zoomedOffset) = computeLongImageDoubleTapZoom(
            tapOffset = Offset(0f, 0f),
            viewportWidth = 1000f,
            viewportHeight = 2000f,
            currentScale = 1f,
            targetScale = 2f,
        )
        assertEquals(2f, zoomedScale, 0.01f)
        // maxX = 500, maxY = 1000
        assertEquals(500f, zoomedOffset.x, 0.01f)
        assertEquals(1000f, zoomedOffset.y, 0.01f)
    }

    @Test
    fun `computeLongImagePanStep converts vertical overflow beyond clampedY into list scroll delta`() {
        // At 2x scale, viewport 1000x2000 -> maxX = 500, maxY = 1000
        // Starting at bottom edge offsetY = -1000, user drags finger up by -200 (wants to see further down)
        val (nextOffset, scrollDelta) = computeLongImagePanStep(
            currentOffset = Offset(450f, -1000f),
            panDelta = Offset(100f, -200f),
            scale = 2f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(500f, nextOffset.x, 0.01f)
        assertEquals(-1000f, nextOffset.y, 0.01f)
        // Dragging up past bottom edge (rawY=-1200, clampedY=-1000) -> positive scrollDelta (+100) scrolls LazyColumn down
        assertEquals(100f, scrollDelta, 0.01f)

        val (topOffset, topScrollDelta) = computeLongImagePanStep(
            currentOffset = Offset(0f, 1000f),
            panDelta = Offset(0f, 200f),
            scale = 2f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(1000f, topOffset.y, 0.01f)
        // Dragging down past top edge (rawY=1200, clampedY=1000) -> negative scrollDelta (-100) scrolls LazyColumn up
        assertEquals(-100f, topScrollDelta, 0.01f)
    }

    @Test
    fun `resolveLongImageTopVisiblePx shrinks as list scrolls past clearance`() {
        assertEquals(270f, resolveLongImageTopVisiblePx(270f, 0, 0), 0.01f)
        assertEquals(170f, resolveLongImageTopVisiblePx(270f, 0, 100), 0.01f)
        assertEquals(0f, resolveLongImageTopVisiblePx(270f, 0, 320), 0.01f)
        assertEquals(0f, resolveLongImageTopVisiblePx(270f, 1, 0), 0.01f)
    }

    @Test
    fun `evaluateLongImageScrollChrome hides on downward scroll and reveals on upward scroll and boundaries`() {
        val hideThreshold = 40
        val revealDelta = 48

        // Non-user scroll resets accumulators and emits NONE
        val (idleTracker, idleAction) = evaluateLongImageScrollChrome(
            tracker = LongImageScrollChromeTracker(0, 0, upwardAccumPx = 30, downwardAccumPx = 30),
            isScrollInProgress = false,
            currIndex = 0,
            currOffset = 120,
            hideThresholdPx = hideThreshold,
            revealDeltaPx = revealDelta,
        )
        assertEquals(LongImageScrollChromeAction.NONE, idleAction)
        assertEquals(0, idleTracker.upwardAccumPx)
        assertEquals(0, idleTracker.downwardAccumPx)

        // Small downward scroll below threshold does not hide
        val (downSmallTracker, downSmallAction) = evaluateLongImageScrollChrome(
            tracker = LongImageScrollChromeTracker(0, 0),
            isScrollInProgress = true,
            currIndex = 0,
            currOffset = 30,
            hideThresholdPx = hideThreshold,
            revealDeltaPx = revealDelta,
        )
        assertEquals(LongImageScrollChromeAction.NONE, downSmallAction)
        assertEquals(30, downSmallTracker.downwardAccumPx)

        // Continuing downward past threshold emits HIDE
        val (downHideTracker, downHideAction) = evaluateLongImageScrollChrome(
            tracker = downSmallTracker,
            isScrollInProgress = true,
            currIndex = 0,
            currOffset = 60,
            hideThresholdPx = hideThreshold,
            revealDeltaPx = revealDelta,
        )
        assertEquals(LongImageScrollChromeAction.HIDE, downHideAction)
        assertEquals(0, downHideTracker.downwardAccumPx)

        // Small upward jitter below revealDelta does not reveal
        val (upJitterTracker, upJitterAction) = evaluateLongImageScrollChrome(
            tracker = LongImageScrollChromeTracker(1, 300),
            isScrollInProgress = true,
            currIndex = 1,
            currOffset = 275,
            hideThresholdPx = hideThreshold,
            revealDeltaPx = revealDelta,
        )
        assertEquals(LongImageScrollChromeAction.NONE, upJitterAction)
        assertEquals(25, upJitterTracker.upwardAccumPx)

        // Cumulative upward scroll reaching revealDelta emits SHOW
        val (upShowTracker, upShowAction) = evaluateLongImageScrollChrome(
            tracker = upJitterTracker,
            isScrollInProgress = true,
            currIndex = 1,
            currOffset = 250,
            hideThresholdPx = hideThreshold,
            revealDeltaPx = revealDelta,
        )
        assertEquals(LongImageScrollChromeAction.SHOW, upShowAction)
        assertEquals(0, upShowTracker.upwardAccumPx)

        // Crossing upward across a tile boundary (currIndex < prevIndex, large currOffset) emits SHOW
        val (_, tileUpAction) = evaluateLongImageScrollChrome(
            tracker = LongImageScrollChromeTracker(2, 10),
            isScrollInProgress = true,
            currIndex = 1,
            currOffset = 950,
            hideThresholdPx = hideThreshold,
            revealDeltaPx = revealDelta,
        )
        assertEquals(LongImageScrollChromeAction.SHOW, tileUpAction)

        // Scrolling up back into top clearance immediately emits SHOW even with small step
        val (_, topClearAction) = evaluateLongImageScrollChrome(
            tracker = LongImageScrollChromeTracker(0, 50),
            isScrollInProgress = true,
            currIndex = 0,
            currOffset = 35,
            hideThresholdPx = hideThreshold,
            revealDeltaPx = revealDelta,
        )
        assertEquals(LongImageScrollChromeAction.SHOW, topClearAction)
    }
}
