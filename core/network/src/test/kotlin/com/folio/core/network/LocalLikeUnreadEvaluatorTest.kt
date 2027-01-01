package com.folio.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalLikeUnreadEvaluatorTest {

    private val user = WeiboUser(uid = "1001", screenName = "点赞用户")

    private fun likeItem(id: String) = MessageNoticeItem(
        id = id,
        category = MessageCategory.LIKES,
        user = user,
    )

    @Test
    fun `first run records top id silently with zero unread`() {
        val result = LocalLikeUnreadEvaluator.evaluate(
            items = listOf(likeItem("500300"), likeItem("500200")),
            lastSeenLikeId = null,
        )
        assertEquals(0, result.unreadCount)
        assertEquals("500300", result.baselineIdToPersist)
    }

    @Test
    fun `exact match returns index as unread count`() {
        val items = listOf(likeItem("500500"), likeItem("500400"), likeItem("500300"), likeItem("500200"))
        val same = LocalLikeUnreadEvaluator.evaluate(items, lastSeenLikeId = "500500")
        assertEquals(0, same.unreadCount)
        assertNull(same.baselineIdToPersist)

        val twoNew = LocalLikeUnreadEvaluator.evaluate(items, lastSeenLikeId = "500300")
        assertEquals(2, twoNew.unreadCount)
        assertNull(twoNew.baselineIdToPersist)
    }

    @Test
    fun `unliked previous top item returns zero unread without false alarm`() {
        val items = listOf(likeItem("500200"), likeItem("500100"))
        val result = LocalLikeUnreadEvaluator.evaluate(items, lastSeenLikeId = "500300")
        assertEquals(0, result.unreadCount)
    }

    @Test
    fun `more than page size new likes counts all items newer than baseline`() {
        val items = (500025L downTo 500006L).map { likeItem(it.toString()) }
        val result = LocalLikeUnreadEvaluator.evaluate(items, lastSeenLikeId = "500000")
        assertEquals(20, result.unreadCount)
    }

    @Test
    fun `empty list returns zero with no baseline update`() {
        val result = LocalLikeUnreadEvaluator.evaluate(emptyList(), lastSeenLikeId = null)
        assertEquals(0, result.unreadCount)
        assertNull(result.baselineIdToPersist)
    }
}
