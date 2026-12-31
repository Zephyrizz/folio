package com.folio.core.ui

import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleImagePreviewSpecTest {

    @Test
    fun `landscape keeps aspect ratio and fills width`() {
        val spec = singleImagePreviewSpec(1600, 900, maxHeightRatio = 1.5f)

        assertEquals(1f / (1600f / 900f), spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `three by four portrait is shown completely`() {
        val spec = singleImagePreviewSpec(1080, 1440, maxHeightRatio = 1.5f)

        assertEquals(4f / 3f, spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertTrue(spec.portrait)
    }

    @Test
    fun `nine by sixteen portrait is capped and cropped from top`() {
        val spec = singleImagePreviewSpec(1080, 1920, maxHeightRatio = 1.5f)

        assertEquals(1.5f, spec.heightRatio, 0.0001f)
        assertTrue(spec.cropped)
        assertTrue(spec.portrait)
    }

    @Test
    fun `panorama is capped to avoid a thin strip`() {
        val spec = singleImagePreviewSpec(4000, 1000, maxHeightRatio = 1.5f)

        assertEquals(1f / 2.4f, spec.heightRatio, 0.0001f)
        assertTrue(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `square image uses full width and square height`() {
        val spec = singleImagePreviewSpec(800, 800, maxHeightRatio = 1.5f)

        assertEquals(1f, spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `missing dimensions fall back to three by two preview`() {
        val spec = singleImagePreviewSpec(0, 0, maxHeightRatio = 1.5f)

        assertEquals(0.66f, spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `short screen height further caps portrait preview`() {
        val spec = singleImagePreviewSpec(1080, 1440, maxHeightRatio = 0.9f)

        assertEquals(0.9f, spec.heightRatio, 0.0001f)
        assertTrue(spec.cropped)
        assertTrue(spec.portrait)
    }

    @Test
    fun `resolveMediaInfoBadgeTextCoversGifLiveVideoAndImage`() {
        val gif = WeiboMediaItem(
            id = "1",
            type = WeiboMediaType.GIF,
            thumbnailUrl = "https://x/a.gif",
            largeUrl = "https://x/a.gif",
        )
        val live = WeiboMediaItem(
            id = "2",
            type = WeiboMediaType.LIVE_PHOTO,
            thumbnailUrl = "https://x/b.jpg",
            largeUrl = "https://x/b.jpg",
        )
        val videoWithDuration = WeiboMediaItem(
            id = "3",
            type = WeiboMediaType.VIDEO,
            thumbnailUrl = "https://x/c.jpg",
            largeUrl = "https://x/c.jpg",
            durationText = "1:23",
        )
        val videoNoDuration = WeiboMediaItem(
            id = "4",
            type = WeiboMediaType.VIDEO,
            thumbnailUrl = "https://x/d.jpg",
            largeUrl = "https://x/d.jpg",
            durationText = "   ",
        )
        val videoNullDuration = WeiboMediaItem(
            id = "5",
            type = WeiboMediaType.VIDEO,
            thumbnailUrl = "https://x/e.jpg",
            largeUrl = "https://x/e.jpg",
            durationText = null,
        )
        val image = WeiboMediaItem(
            id = "6",
            type = WeiboMediaType.IMAGE,
            thumbnailUrl = "https://x/f.jpg",
            largeUrl = "https://x/f.jpg",
        )

        assertEquals("GIF", resolveMediaInfoBadgeText(gif))
        assertEquals("Live", resolveMediaInfoBadgeText(live))
        assertEquals("1:23", resolveMediaInfoBadgeText(videoWithDuration))
        assertNull(resolveMediaInfoBadgeText(videoNoDuration))
        assertNull(resolveMediaInfoBadgeText(videoNullDuration))
        assertNull(resolveMediaInfoBadgeText(image))
    }
}
