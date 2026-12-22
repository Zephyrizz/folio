package com.folio.feature.composer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerLogicTest {

    private fun sampleItem(id: String) = ComposerMediaItem(
        id = id,
        localPath = "/tmp/$id.jpg",
        type = ComposerMediaType.IMAGE,
    )

    @Test
    fun appendMediaWithCap_respects18ItemLimit() {
        val existing = (1..15).map { sampleItem("m$it") }
        val incoming = (16..20).map { sampleItem("m$it") }

        val (merged, dropped) = ComposerLogic.appendMediaWithCap(existing, incoming, maxCount = 18)
        assertEquals(18, merged.size)
        assertEquals(2, dropped)
        assertEquals("m18", merged.last().id)
    }

    @Test
    fun moveMediaItem_reordersCorrectlyAndGuardsBounds() {
        val items = listOf(sampleItem("a"), sampleItem("b"), sampleItem("c"), sampleItem("d"))
        val moved = ComposerLogic.moveMediaItem(items, fromIndex = 0, toIndex = 2)
        assertEquals(listOf("b", "c", "a", "d"), moved.map { it.id })

        val outOfBounds = ComposerLogic.moveMediaItem(items, fromIndex = -1, toIndex = 2)
        assertEquals(items, outOfBounds)
    }

    @Test
    fun buildFinalContent_appendsArticleAndTailWithoutDuplication() {
        val result = ComposerLogic.buildFinalContent(
            content = "今天测试发博",
            tailText = "来自 Folio",
            articleUrl = "https://weibo.com/ttarticle/p/show?id=123",
        )
        assertEquals("今天测试发博 https://weibo.com/ttarticle/p/show?id=123 来自 Folio", result)

        val repostFallback = ComposerLogic.buildFinalContent(
            content = "   ",
            tailText = "",
            articleUrl = null,
            composerType = ComposerType.REPOST,
        )
        assertEquals("转发微博", repostFallback)
    }

    @Test
    fun pinyinInitial_groupsLatinChineseAndSymbols() {
        assertEquals('A', ComposerLogic.pinyinInitial("alice"))
        assertEquals('Z', ComposerLogic.pinyinInitial("张三"))
        assertEquals('L', ComposerLogic.pinyinInitial("李四"))
        assertEquals('#', ComposerLogic.pinyinInitial("123用户"))
    }

    @Test
    fun serializeAndParseMediaItems_roundTripsUploadedPicIds() {
        val items = listOf(
            sampleItem("1").copy(uploadedPicId = "pid_001"),
            sampleItem("2").copy(type = ComposerMediaType.GIF, mimeType = "image/gif"),
        )
        val encoded = ComposerLogic.serializeMediaItems(items)
        val decoded = ComposerLogic.parseMediaItems(encoded)
        assertEquals(2, decoded.size)
        assertEquals("pid_001", decoded[0].uploadedPicId)
        assertEquals(ComposerMediaType.GIF, decoded[1].type)
    }

    @Test
    fun computeScheduleDelayMs_neverReturnsNegative() {
        assertEquals(120_000L, ComposerLogic.computeScheduleDelayMs(200_000L, 80_000L))
        assertEquals(0L, ComposerLogic.computeScheduleDelayMs(50_000L, 80_000L))
    }

    @Test
    fun mergeSelectedMedia_rejectsMixingImageAndVideoAndMultipleVideos() {
        val img1 = sampleItem("img1")
        val img2 = sampleItem("img2")
        val vid1 = ComposerMediaItem("v1", "/tmp/v1.mp4", "video/mp4", ComposerMediaType.VIDEO)
        val vid2 = ComposerMediaItem("v2", "/tmp/v2.mp4", "video/mp4", ComposerMediaType.VIDEO)

        // Batch containing both image and video from empty state -> rejected completely
        val mixedBatch = ComposerLogic.mergeSelectedMedia(emptyList(), listOf(img1, vid1))
        assertTrue(mixedBatch.accepted.isEmpty())
        assertEquals(2, mixedBatch.rejected.size)
        assertTrue(mixedBatch.warningMessage!!.contains("不支持图片与视频同时发布"))

        // Adding video when images already exist -> keeps images, rejects video
        val addVidToImg = ComposerLogic.mergeSelectedMedia(listOf(img1), listOf(img2, vid1))
        assertEquals(listOf("img1", "img2"), addVidToImg.accepted.map { it.id })
        assertEquals(listOf("v1"), addVidToImg.rejected.map { it.id })

        // Selecting multiple videos -> keeps only first video
        val multiVid = ComposerLogic.mergeSelectedMedia(emptyList(), listOf(vid1, vid2))
        assertEquals(listOf("v1"), multiVid.accepted.map { it.id })
        assertEquals(listOf("v2"), multiVid.rejected.map { it.id })

        // Adding anything when a video is already selected -> rejected
        val addImgToVid = ComposerLogic.mergeSelectedMedia(listOf(vid1), listOf(img1))
        assertEquals(listOf("v1"), addImgToVid.accepted.map { it.id })
        assertEquals(listOf("img1"), addImgToVid.rejected.map { it.id })
    }

    @Test
    fun computeLiveGridDropIndex_clampsToGridBounds() {
        assertEquals(0, computeLiveGridDropIndex(centerX = -50f, centerY = -10f, stepPx = 100f, columns = 3, itemCount = 5))
        assertEquals(1, computeLiveGridDropIndex(centerX = 150f, centerY = 50f, stepPx = 100f, columns = 3, itemCount = 5))
        assertEquals(4, computeLiveGridDropIndex(centerX = 150f, centerY = 150f, stepPx = 100f, columns = 3, itemCount = 5))
        assertEquals(4, computeLiveGridDropIndex(centerX = 280f, centerY = 250f, stepPx = 100f, columns = 3, itemCount = 5))
    }

    @Test
    fun moveItemInList_shiftsNeighborsAndMatchesComposerLogic() {
        val items = (1..5).map { sampleItem("m$it") }
        val forward = moveItemInList(items, fromIndex = 3, toIndex = 0)
        assertEquals(listOf("m4", "m1", "m2", "m3", "m5"), forward.map { it.id })
        assertEquals(ComposerLogic.moveMediaItem(items, 3, 0).map { it.id }, forward.map { it.id })

        val backward = moveItemInList(items, fromIndex = 0, toIndex = 3)
        assertEquals(listOf("m2", "m3", "m4", "m1", "m5"), backward.map { it.id })
        assertEquals(ComposerLogic.moveMediaItem(items, 0, 3).map { it.id }, backward.map { it.id })

        assertEquals(items, moveItemInList(items, fromIndex = 2, toIndex = 2))
        assertEquals(items, moveItemInList(items, fromIndex = -1, toIndex = 2))
    }
}
