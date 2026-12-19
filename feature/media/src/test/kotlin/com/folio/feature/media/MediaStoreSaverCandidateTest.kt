package com.folio.feature.media

import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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

    @Test
    fun `dedup key normalizes sinaimg hosts and buckets as well as dm fid`() {
        val a = WeiboMediaItem(
            id = "a",
            type = WeiboMediaType.IMAGE,
            thumbnailUrl = "https://wx1.sinaimg.cn/orj360/006AbC12gy1xyz.jpg?kid=1",
            largeUrl = "https://wx1.sinaimg.cn/orj960/006AbC12gy1xyz.jpg",
            originalUrl = "https://wx1.sinaimg.cn/large/006AbC12gy1xyz.jpg",
        )
        val b = WeiboMediaItem(
            id = "b",
            type = WeiboMediaType.IMAGE,
            thumbnailUrl = "https://wx4.sinaimg.cn/bmiddle/006AbC12gy1xyz.jpg",
            largeUrl = "https://wx4.sinaimg.cn/mw2000/006AbC12gy1xyz.jpg",
            originalUrl = "https://wx4.sinaimg.cn/woriginal/006AbC12gy1xyz.jpg",
        )
        assertEquals("sinaimg:006abc12gy1xyz.jpg", MediaStoreSaver.buildImageDedupKey(a))
        assertEquals(MediaStoreSaver.buildImageDedupKey(a), MediaStoreSaver.buildImageDedupKey(b))

        val dm = WeiboMediaItem(
            id = "dm1",
            type = WeiboMediaType.IMAGE,
            thumbnailUrl = "https://upload.api.weibo.com/2/mss/msget?source=209678993&fid=123456",
            largeUrl = "https://upload.api.weibo.com/2/mss/msget?source=209678993&fid=123456",
            originalUrl = "https://upload.api.weibo.com/2/mss/msget?source=209678993&fid=123456",
        )
        assertEquals("dm_fid:123456", MediaStoreSaver.buildImageDedupKey(dm))
    }

    @Test
    fun `deterministic image file name depends on content hash and extension`() {
        val bytesA = byteArrayOf(1, 2, 3, 4, 5)
        val bytesB = byteArrayOf(1, 2, 3, 4, 6)
        val nameA1 = MediaStoreSaver.buildDeterministicImageFileName(bytesA, "jpg")
        val nameA2 = MediaStoreSaver.buildDeterministicImageFileName(bytesA, "JPG")
        val nameB = MediaStoreSaver.buildDeterministicImageFileName(bytesB, "jpg")

        assertEquals(nameA1, nameA2)
        assertNotEquals(nameA1, nameB)
        assertEquals(true, nameA1.startsWith("Folio_") && nameA1.endsWith(".jpg"))
    }
}
