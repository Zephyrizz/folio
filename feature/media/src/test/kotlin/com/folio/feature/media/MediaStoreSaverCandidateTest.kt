package com.folio.feature.media

import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class MediaStoreSaverCandidateTest {

    @Test
    fun `static image upgrades orj960 and strips oslarge into large, woriginal, mw2000`() {
        val item = WeiboMediaItem(
            id = "p1",
            type = WeiboMediaType.IMAGE,
            thumbnailUrl = "https://wx1.sinaimg.cn/orj360/p1.jpg",
            largeUrl = "https://wx1.sinaimg.cn/orj960/p1.jpg",
            originalUrl = "https://wx1.sinaimg.cn/oslarge/p1.jpg",
        )

        val candidates = MediaStoreSaver.buildOriginalImageCandidates(item)
        assertFalse(candidates.any { it.contains("/oslarge/") })
        assertEquals(
            listOf(
                "https://wx1.sinaimg.cn/large/p1.jpg",
                "https://wx1.sinaimg.cn/woriginal/p1.jpg",
                "https://wx1.sinaimg.cn/mw2000/p1.jpg",
                "https://wx1.sinaimg.cn/orj960/p1.jpg",
                "https://wx1.sinaimg.cn/orj360/p1.jpg",
            ),
            candidates,
        )
    }

    @Test
    fun `live photo static save also resolves large, woriginal, mw2000`() {
        val item = WeiboMediaItem(
            id = "lp1",
            type = WeiboMediaType.LIVE_PHOTO,
            thumbnailUrl = "//wx2.sinaimg.cn/orj360/lp1.jpg",
            largeUrl = "https://wx2.sinaimg.cn/orj960/lp1.jpg",
            originalUrl = "",
            videoUrl = "https://video.weibo.com/lp1.mov",
        )

        val candidates = MediaStoreSaver.buildOriginalImageCandidates(item)
        assertFalse(candidates.any { it.contains("/oslarge/") })
        assertEquals(
            listOf(
                "https://wx2.sinaimg.cn/large/lp1.jpg",
                "https://wx2.sinaimg.cn/woriginal/lp1.jpg",
                "https://wx2.sinaimg.cn/mw2000/lp1.jpg",
                "https://wx2.sinaimg.cn/orj960/lp1.jpg",
                "https://wx2.sinaimg.cn/orj360/lp1.jpg",
            ),
            candidates,
        )
    }

    @Test
    fun `gif prefers large and skips oslarge bucket`() {
        val item = WeiboMediaItem(
            id = "g1",
            type = WeiboMediaType.GIF,
            thumbnailUrl = "https://wx3.sinaimg.cn/orj360/g1.gif",
            largeUrl = "https://wx3.sinaimg.cn/orj960/g1.gif",
            originalUrl = "https://wx3.sinaimg.cn/large/g1.gif",
        )

        val candidates = MediaStoreSaver.buildOriginalImageCandidates(item)
        assertFalse(candidates.any { it.contains("/oslarge/") })
        assertEquals("https://wx3.sinaimg.cn/large/g1.gif", candidates.first())
    }

    @Test
    fun `non sinaimg urls are preserved in order without rewriting`() {
        val item = WeiboMediaItem(
            id = "ext1",
            type = WeiboMediaType.IMAGE,
            thumbnailUrl = "https://cdn.example.com/thumb.jpg",
            largeUrl = "https://cdn.example.com/big.jpg",
            originalUrl = "https://cdn.example.com/orig.jpg",
        )

        val candidates = MediaStoreSaver.buildOriginalImageCandidates(item)
        assertEquals(
            listOf(
                "https://cdn.example.com/orig.jpg",
                "https://cdn.example.com/big.jpg",
                "https://cdn.example.com/thumb.jpg",
            ),
            candidates,
        )
    }
}
