package com.folio.feature.timeline

import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.ui.statusCardContentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedPerformanceHelpersTest {

    private fun fakeUser(uid: String, avatar: String = "https://img.example.com/a_$uid.jpg") =
        WeiboUser(uid = uid, screenName = "User$uid", avatarUrl = avatar)

    private fun fakeImg(id: String) = WeiboMediaItem(
        id = id,
        type = WeiboMediaType.IMAGE,
        thumbnailUrl = "https://img.example.com/thumb_$id.jpg",
        largeUrl = "https://img.example.com/large_$id.jpg",
        originalUrl = "https://img.example.com/orig_$id.jpg",
    )

    private fun fakeStatus(
        mid: String,
        media: List<WeiboMediaItem> = emptyList(),
        totalPicCount: Int = media.size,
        retweet: WeiboStatus? = null,
        avatar: String = "https://img.example.com/a_$mid.jpg",
    ) = WeiboStatus(
        id = mid,
        mid = mid,
        user = fakeUser(mid, avatar),
        mediaItems = media,
        totalPicCount = totalPicCount,
        retweetedStatus = retweet,
    )

    @Test
    fun statusCardContentTypeCoversAllFiveBuckets() {
        assertEquals("text", statusCardContentType(fakeStatus("1")))
        assertEquals("single_media", statusCardContentType(fakeStatus("2", media = listOf(fakeImg("i1")))))
        assertEquals("grid_media", statusCardContentType(fakeStatus("3", media = listOf(fakeImg("i1"), fakeImg("i2")))))
        assertEquals("grid_media", statusCardContentType(fakeStatus("4", media = listOf(fakeImg("i1")), totalPicCount = 12)))
        assertEquals("retweet_text", statusCardContentType(fakeStatus("5", retweet = fakeStatus("r1"))))
        assertEquals(
            "retweet_media",
            statusCardContentType(fakeStatus("6", retweet = fakeStatus("r2", media = listOf(fakeImg("ri1"))))),
        )
    }

    @Test
    fun collectFeedPrefetchTargetsRespectsLookAheadQualityAndDedups() {
        val statuses = listOf(
            fakeStatus("0", media = listOf(fakeImg("0"))),
            fakeStatus("1", media = listOf(fakeImg("1"))),
            fakeStatus("2", media = listOf(fakeImg("2a"), fakeImg("2b"))),
            fakeStatus("3", retweet = fakeStatus("r3", media = listOf(fakeImg("r3a")))),
            fakeStatus("4", media = listOf(fakeImg("4"))),
        )

        val targets = collectFeedPrefetchTargets(
            statuses = statuses,
            lastVisibleIndex = 0,
            lookAheadCount = 3,
            imageQualityTier = 1,
        )

        // Status 1 (single large), Status 2 (grid thumbs), Status 3 (avatar + retweet single large). Status 0 & 4 excluded.
        assertTrue(targets.contains(FeedPrefetchTarget("https://img.example.com/a_1.jpg", FeedPrefetchKind.AVATAR)))
        assertTrue(targets.contains(FeedPrefetchTarget("https://img.example.com/large_1.jpg", FeedPrefetchKind.SINGLE_MEDIA)))
        assertTrue(targets.contains(FeedPrefetchTarget("https://img.example.com/thumb_2a.jpg", FeedPrefetchKind.GRID_MEDIA)))
        assertTrue(targets.contains(FeedPrefetchTarget("https://img.example.com/thumb_2b.jpg", FeedPrefetchKind.GRID_MEDIA)))
        assertTrue(targets.contains(FeedPrefetchTarget("https://img.example.com/large_r3a.jpg", FeedPrefetchKind.SINGLE_MEDIA)))
        assertTrue(targets.none { it.url.contains("_0.") || it.url.contains("_4.") })
    }

    @Test
    fun collectFeedPrefetchTargetsHandlesOutOfBoundsAndBlankUrls() {
        val statuses = listOf(
            fakeStatus("0", avatar = "   ", media = emptyList()),
        )
        assertTrue(collectFeedPrefetchTargets(statuses, lastVisibleIndex = 5, lookAheadCount = 3).isEmpty())
        assertTrue(collectFeedPrefetchTargets(statuses, lastVisibleIndex = -1, lookAheadCount = 3).isEmpty())
    }

    @Test
    fun resolveDockPillPositionPreventsSnapBackDuringSettle() {
        // While dragging: follow finger position directly
        assertEquals(
            1.42f,
            resolveDockPillPosition(
                isDragging = true,
                dragPosition = 1.42f,
                isSettlingFromDrag = true,
                settlingPosition = 1.85f,
                pagerPosition = 0f,
            ),
            0.0001f,
        )
        // After release while pager is still at old page 0: keep settling position
        assertEquals(
            1.73f,
            resolveDockPillPosition(
                isDragging = false,
                dragPosition = 1.42f,
                isSettlingFromDrag = true,
                settlingPosition = 1.73f,
                pagerPosition = 0f,
            ),
            0.0001f,
        )
        // Once settled: track live pager position
        assertEquals(
            0.35f,
            resolveDockPillPosition(
                isDragging = false,
                dragPosition = 1.42f,
                isSettlingFromDrag = false,
                settlingPosition = 2f,
                pagerPosition = 0.35f,
            ),
            0.0001f,
        )
    }
}
