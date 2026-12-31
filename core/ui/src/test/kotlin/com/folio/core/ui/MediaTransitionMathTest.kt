package com.folio.core.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTransitionMathTest {

    @Test
    fun `computeFittedRect handles landscape, portrait, square, and invalid ratios`() {
        val landscape = computeFittedRect(1080f, 2400f, 2f)
        assertEquals(0f, landscape.left, 0.01f)
        assertEquals(1080f, landscape.width, 0.01f)
        assertEquals(540f, landscape.height, 0.01f)
        assertEquals(930f, landscape.top, 0.01f)

        val portrait = computeFittedRect(1080f, 1920f, 0.25f)
        assertEquals(0f, portrait.top, 0.01f)
        assertEquals(1920f, portrait.height, 0.01f)
        assertEquals(480f, portrait.width, 0.01f)
        assertEquals(300f, portrait.left, 0.01f)

        val invalid = computeFittedRect(1080f, 1920f, 0f)
        assertEquals(1080f, invalid.width, 0.01f)
        assertEquals(1920f, invalid.height, 0.01f)
    }

    @Test
    fun `lerpBounds and applyDragToBounds interpolate accurately`() {
        val from = MediaSourceBounds(100f, 200f, 300f, 300f, 24f)
        val to = MediaSourceBounds(0f, 600f, 1000f, 700f, 0f)

        val mid = lerpBounds(from, to, 0.5f)
        assertEquals(50f, mid.left, 0.01f)
        assertEquals(400f, mid.top, 0.01f)
        assertEquals(650f, mid.width, 0.01f)
        assertEquals(500f, mid.height, 0.01f)
        assertEquals(12f, mid.cornerRadiusPx, 0.01f)

        val dragged = applyDragToBounds(to, dragOffsetX = 40f, dragOffsetY = 120f, dragScale = 0.8f)
        assertEquals(800f, dragged.width, 0.01f)
        assertEquals(560f, dragged.height, 0.01f)
        assertEquals(to.centerX + 40f, dragged.centerX, 0.01f)
        assertEquals(to.centerY + 120f, dragged.centerY, 0.01f)
    }

    @Test
    fun `computeDoubleTapZoom zooms toward tap point and resets when already zoomed`() {
        val (zoomedScale, zoomedOffset) = computeDoubleTapZoom(
            tapOffset = Offset(x = 200f, y = 400f),
            viewportWidth = 1000f,
            viewportHeight = 2000f,
            contentWidth = 1000f,
            contentHeight = 1000f,
            currentScale = 1f,
            targetScale = 2.5f,
        )
        assertEquals(2.5f, zoomedScale, 0.01f)
        // Tapping left/top of center should pan image right/down (positive offsets).
        assertTrue(zoomedOffset.x > 0f)
        assertTrue(zoomedOffset.y > 0f)
        // Clamped within (content * scale - viewport) / 2
        assertTrue(zoomedOffset.x <= 750f)
        assertTrue(zoomedOffset.y <= 250f)

        val (resetScale, resetOffset) = computeDoubleTapZoom(
            tapOffset = Offset(200f, 400f),
            viewportWidth = 1000f,
            viewportHeight = 2000f,
            contentWidth = 1000f,
            contentHeight = 1000f,
            currentScale = 2.5f,
        )
        assertEquals(1f, resetScale, 0.01f)
        assertEquals(Offset.Zero, resetOffset)
    }

    @Test
    fun `clampPanOffset locks axes that fit inside viewport`() {
        val clamped = clampPanOffset(
            offset = Offset(x = 2000f, y = -2000f),
            scale = 2f,
            contentWidth = 1000f,
            contentHeight = 500f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
        )
        assertEquals(500f, clamped.x, 0.01f)
        assertEquals(0f, clamped.y, 0.01f)
    }

    @Test
    fun `MediaTransitionRegistry stacks overlapping anchors and hides offscreen bounds`() {
        val registry = MediaTransitionRegistry()
        val feedToken = Any()
        val detailToken = Any()

        registry.updateBounds("pic1", feedToken, MediaSourceBounds(10f, 100f, 200f, 200f, 16f))
        registry.updateBounds("pic1", detailToken, MediaSourceBounds(50f, 300f, 400f, 400f, 24f))

        val topBounds = registry.lookupVisibleBounds("pic1", 1080f, 2400f)
        assertNotNull(topBounds)
        assertEquals(50f, topBounds!!.left, 0.01f)

        registry.unregister("pic1", detailToken)
        val restoredFeed = registry.lookupVisibleBounds("pic1", 1080f, 2400f)
        assertNotNull(restoredFeed)
        assertEquals(10f, restoredFeed!!.left, 0.01f)

        registry.updateBounds("offscreen", feedToken, MediaSourceBounds(0f, 2600f, 200f, 200f, 0f))
        assertNull(registry.lookupVisibleBounds("offscreen", 1080f, 2400f))

        registry.hiddenKey = "pic1"
        registry.clearHiddenIfMatches("other")
        assertEquals("pic1", registry.hiddenKey)
        registry.clearHiddenIfMatches("pic1")
        assertNull(registry.hiddenKey)

        registry.recordAspectRatio("album_1", 1.5f)
        registry.recordAspectRatio("album_bad", 0f)
        assertEquals(1.5f, registry.lookupAspectRatio("album_1")!!, 0.001f)
        assertNull(registry.lookupAspectRatio("album_bad"))
        assertNull(registry.lookupAspectRatio("missing"))
    }

    @Test
    fun `closing frame zero keeps start bounds and start backdrop alpha`() {
        val start = MediaSourceBounds(0f, 400f, 1080f, 1200f, 0f)
        val target = MediaSourceBounds(40f, 900f, 300f, 300f, 24f)

        val frameZeroBounds = lerpBounds(start, target, 0f)
        assertEquals(start, frameZeroBounds)
        assertEquals(0.82f, computeClosingBackdropAlpha(startBackdropAlpha = 0.82f, closeProgress = 0f), 0.001f)

        val frameEndBounds = lerpBounds(start, target, 1f)
        assertEquals(target, frameEndBounds)
        assertEquals(0f, computeClosingBackdropAlpha(startBackdropAlpha = 0.82f, closeProgress = 1f), 0.001f)
    }

    @Test
    fun `resolveVideoAspectRatio prioritizes decoded size then portrait fallbacks`() {
        val portraitBounds = MediaSourceBounds(40f, 500f, 360f, 640f, 24f)

        assertEquals(
            16f / 9f,
            resolveVideoAspectRatio(
                videoWidth = 0,
                videoHeight = 0,
                initialAspectRatio = 0f,
                recordedAspectRatio = null,
            ),
            0.001f,
        )
        assertEquals(
            360f / 640f,
            resolveVideoAspectRatio(
                videoWidth = 0,
                videoHeight = 0,
                initialAspectRatio = 0f,
                recordedAspectRatio = null,
                sourceBounds = portraitBounds,
            ),
            0.001f,
        )
        assertEquals(
            0.5f,
            resolveVideoAspectRatio(
                videoWidth = 0,
                videoHeight = 0,
                initialAspectRatio = 0f,
                recordedAspectRatio = null,
                previewBitmapWidth = 500,
                previewBitmapHeight = 1000,
                sourceBounds = portraitBounds,
            ),
            0.001f,
        )
        assertEquals(
            0.56f,
            resolveVideoAspectRatio(
                videoWidth = 0,
                videoHeight = 0,
                initialAspectRatio = 0f,
                recordedAspectRatio = 0.56f,
                previewBitmapWidth = 500,
                previewBitmapHeight = 1000,
                sourceBounds = portraitBounds,
            ),
            0.001f,
        )
        assertEquals(
            0.75f,
            resolveVideoAspectRatio(
                videoWidth = 0,
                videoHeight = 0,
                initialAspectRatio = 0.75f,
                recordedAspectRatio = 0.56f,
                previewBitmapWidth = 500,
                previewBitmapHeight = 1000,
                sourceBounds = portraitBounds,
            ),
            0.001f,
        )
        assertEquals(
            9f / 16f,
            resolveVideoAspectRatio(
                videoWidth = 720,
                videoHeight = 1280,
                initialAspectRatio = 0.75f,
                recordedAspectRatio = 0.56f,
                previewBitmapWidth = 500,
                previewBitmapHeight = 1000,
                sourceBounds = portraitBounds,
            ),
            0.001f,
        )
    }

    @Test
    fun `computeUltraLongLandingRect handles normal, zero, clamped, and invalid inputs`() {
        val normal = computeUltraLongLandingRect(1080f, 2400f, 270f)
        assertEquals(0f, normal.left, 0.01f)
        assertEquals(270f, normal.top, 0.01f)
        assertEquals(1080f, normal.width, 0.01f)
        assertEquals(2130f, normal.height, 0.01f)
        assertEquals(0f, normal.cornerRadiusPx, 0.01f)

        val zeroInset = computeUltraLongLandingRect(1080f, 2400f, 0f)
        assertEquals(0f, zeroInset.top, 0.01f)
        assertEquals(2400f, zeroInset.height, 0.01f)

        val clamped = computeUltraLongLandingRect(1080f, 500f, 900f)
        assertEquals(499f, clamped.top, 0.01f)
        assertEquals(1f, clamped.height, 0.01f)

        val invalid = computeUltraLongLandingRect(0f, 2400f, 100f)
        assertEquals(0f, invalid.width, 0.01f)
        assertEquals(0f, invalid.height, 0.01f)
    }
}
