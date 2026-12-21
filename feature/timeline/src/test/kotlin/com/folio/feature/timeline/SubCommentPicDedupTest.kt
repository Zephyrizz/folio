package com.folio.feature.timeline

import com.folio.core.network.WeiboComment
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.feature.timeline.detail.StatusDetailUiState
import com.folio.feature.timeline.detail.applyCommentLikeState
import com.folio.feature.timeline.detail.deduplicateSubCommentPictures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubCommentPicDedupTest {

    private fun pic(id: String) = WeiboMediaItem(
        id = id,
        type = WeiboMediaType.IMAGE,
        thumbnailUrl = "https://wx1.sinaimg.cn/orj360/$id.jpg",
        largeUrl = "https://wx1.sinaimg.cn/large/$id.jpg",
        originalUrl = "https://wx1.sinaimg.cn/large/$id.jpg",
    )

    private fun comment(id: String, picItem: WeiboMediaItem? = null) = WeiboComment(
        id = id,
        mid = id,
        createdAt = "1分钟前",
        createdAtEpochMs = 1L,
        source = "",
        regionName = null,
        textPlain = "c_$id",
        user = WeiboUser(uid = id, screenName = "u_$id"),
        likeCount = 0,
        liked = false,
        totalSubCommentsCount = 0,
        picItem = picItem,
    )

    @Test
    fun `removes both root pic echoes and repeated subcomment pic echoes across subsequent replies`() {
        val root = comment("root", pic("root_pic"))
        val subComments = listOf(
            comment("s1", pic("root_pic")), // echoed from root
            comment("s2", pic("sub_a_pic")), // genuine picture in subcomment A
            comment("s3", pic("sub_a_pic")), // echoed from subcomment A onto later reply
            comment("s4", pic("sub_b_pic")), // genuine different picture in s4
        )
        val result = deduplicateSubCommentPictures(root, subComments)
        assertNull(result[0].picItem)
        assertEquals("sub_a_pic", result[1].picItem?.id)
        assertNull(result[2].picItem)
        assertEquals("sub_b_pic", result[3].picItem?.id)
    }

    @Test
    fun `applyCommentLikeState syncs root, subComments, and parent comments bidirectionally`() {
        val sub1 = comment("sub_1")
        val root = comment("root_1").copy(subComments = listOf(sub1))
        val initial = StatusDetailUiState(
            status = WeiboStatus(
                id = "st_1",
                mid = "st_1",
                createdAt = "刚刚",
                textPlain = "正文",
                user = WeiboUser(uid = "1", screenName = "博主"),
            ),
            comments = listOf(root),
            activeSubCommentRoot = root,
            subComments = listOf(sub1),
        )

        val likedSub = applyCommentLikeState(initial, "sub_1", liked = true, likeCount = 1)
        assertTrue(likedSub.subComments.first().liked)
        assertEquals(1, likedSub.subComments.first().likeCount)
        assertTrue(likedSub.comments.first().subComments.first().liked)
        assertTrue(likedSub.activeSubCommentRoot!!.subComments.first().liked)

        val likedRoot = applyCommentLikeState(likedSub, "root_1", liked = true, likeCount = 5)
        assertTrue(likedRoot.activeSubCommentRoot!!.liked)
        assertEquals(5, likedRoot.activeSubCommentRoot!!.likeCount)
        assertTrue(likedRoot.comments.first().liked)
        assertEquals(5, likedRoot.comments.first().likeCount)

        val rolledBack = applyCommentLikeState(likedRoot, "sub_1", liked = false, likeCount = 0)
        assertFalse(rolledBack.subComments.first().liked)
        assertEquals(0, rolledBack.subComments.first().likeCount)
        assertFalse(rolledBack.comments.first().subComments.first().liked)
    }

    @Test
    fun `isStatusAuthorUser matches by uid when both present and falls back to screenName`() {
        val author = WeiboUser(uid = "10086", screenName = "原博主")
        assertTrue(com.folio.feature.timeline.detail.isStatusAuthorUser(WeiboUser(uid = "10086", screenName = "改名了"), author))
        assertFalse(com.folio.feature.timeline.detail.isStatusAuthorUser(WeiboUser(uid = "99999", screenName = "原博主"), author))
        assertTrue(com.folio.feature.timeline.detail.isStatusAuthorUser(WeiboUser(uid = "", screenName = "原博主"), author))
        assertFalse(com.folio.feature.timeline.detail.isStatusAuthorUser(WeiboUser(uid = "", screenName = "路人"), author))
    }
}
