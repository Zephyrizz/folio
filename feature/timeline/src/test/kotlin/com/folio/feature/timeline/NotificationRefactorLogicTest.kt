package com.folio.feature.timeline

import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticeItem
import com.folio.core.network.UnreadCountSummary
import com.folio.core.network.WeiboUser
import com.folio.core.ui.PageLoadState
import com.folio.feature.timeline.chat.NotificationSubTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationRefactorLogicTest {

    private val sampleUser = WeiboUser(uid = "10001", screenName = "测试用户")

    private fun notice(
        id: String = "1",
        category: MessageCategory,
        replySnippet: String = "",
        anchorCommentId: String? = null,
    ) = MessageNoticeItem(
        id = id,
        category = category,
        user = sampleUser,
        textPlain = "正文",
        replySnippet = replySnippet,
        anchorCommentId = anchorCommentId,
    )

    @Test
    fun `resolvePrimaryTab maps all six categories to four primary tabs`() {
        assertEquals(NotificationPrimaryTab.COMMENTS, resolvePrimaryTab(MessageCategory.RECEIVED_COMMENT))
        assertEquals(NotificationPrimaryTab.COMMENTS, resolvePrimaryTab(MessageCategory.SENT_COMMENT))
        assertEquals(NotificationPrimaryTab.MENTIONS, resolvePrimaryTab(MessageCategory.AT_STATUS))
        assertEquals(NotificationPrimaryTab.MENTIONS, resolvePrimaryTab(MessageCategory.AT_COMMENT))
        assertEquals(NotificationPrimaryTab.LIKES, resolvePrimaryTab(MessageCategory.LIKES))
        assertEquals(NotificationPrimaryTab.FOLLOWERS, resolvePrimaryTab(MessageCategory.NEW_FOLLOWERS))
    }

    @Test
    fun `subCategoriesFor and hasSubFilter match four-tab structure`() {
        assertEquals(
            listOf(MessageCategory.RECEIVED_COMMENT, MessageCategory.SENT_COMMENT),
            subCategoriesFor(NotificationPrimaryTab.COMMENTS),
        )
        assertEquals(
            listOf(MessageCategory.AT_STATUS, MessageCategory.AT_COMMENT),
            subCategoriesFor(NotificationPrimaryTab.MENTIONS),
        )
        assertEquals(listOf(MessageCategory.LIKES), subCategoriesFor(NotificationPrimaryTab.LIKES))
        assertEquals(listOf(MessageCategory.NEW_FOLLOWERS), subCategoriesFor(NotificationPrimaryTab.FOLLOWERS))

        assertTrue(hasSubFilter(NotificationPrimaryTab.COMMENTS))
        assertTrue(hasSubFilter(NotificationPrimaryTab.MENTIONS))
        assertFalse(hasSubFilter(NotificationPrimaryTab.LIKES))
        assertFalse(hasSubFilter(NotificationPrimaryTab.FOLLOWERS))
    }

    @Test
    fun `primaryTabLabel updates dynamically for comment and mention sub-categories`() {
        assertEquals(
            "评论",
            primaryTabLabel(NotificationPrimaryTab.COMMENTS, MessageCategory.RECEIVED_COMMENT, MessageCategory.AT_STATUS),
        )
        assertEquals(
            "发出",
            primaryTabLabel(NotificationPrimaryTab.COMMENTS, MessageCategory.SENT_COMMENT, MessageCategory.AT_STATUS),
        )
        assertEquals(
            "@我",
            primaryTabLabel(NotificationPrimaryTab.MENTIONS, MessageCategory.RECEIVED_COMMENT, MessageCategory.AT_STATUS),
        )
        assertEquals(
            "@评论",
            primaryTabLabel(NotificationPrimaryTab.MENTIONS, MessageCategory.RECEIVED_COMMENT, MessageCategory.AT_COMMENT),
        )
        assertEquals(
            "赞",
            primaryTabLabel(NotificationPrimaryTab.LIKES, MessageCategory.RECEIVED_COMMENT, MessageCategory.AT_STATUS),
        )
        assertEquals(
            "粉丝",
            primaryTabLabel(NotificationPrimaryTab.FOLLOWERS, MessageCategory.RECEIVED_COMMENT, MessageCategory.AT_STATUS),
        )
    }

    @Test
    fun `unreadCountForPrimaryTab respects enabledBadgeCategories`() {
        val unread = UnreadCountSummary(
            cmt = 2,
            mentionStatus = 1,
            mentionCmt = 3,
            attitude = 5,
            follower = 4,
        )
        val allEnabled = UnreadBadgeCategory.defaultKeys()
        assertEquals(2, unreadCountForPrimaryTab(NotificationPrimaryTab.COMMENTS, unread, allEnabled))
        assertEquals(4, unreadCountForPrimaryTab(NotificationPrimaryTab.MENTIONS, unread, allEnabled))
        assertEquals(5, unreadCountForPrimaryTab(NotificationPrimaryTab.LIKES, unread, allEnabled))
        assertEquals(4, unreadCountForPrimaryTab(NotificationPrimaryTab.FOLLOWERS, unread, allEnabled))

        val noLikes = allEnabled - UnreadBadgeCategory.LIKE.key
        assertEquals(0, unreadCountForPrimaryTab(NotificationPrimaryTab.LIKES, unread, noLikes))
        assertEquals(4, unreadCountForPrimaryTab(NotificationPrimaryTab.MENTIONS, unread, noLikes))
    }

    @Test
    fun `resolveSmartLandingCategory keeps current when current has unread`() {
        val unread = UnreadCountSummary(cmt = 1, mentionCmt = 4, attitude = 9)
        val result = resolveSmartLandingCategory(
            current = MessageCategory.LIKES,
            unread = unread,
            enabledBadgeCategories = UnreadBadgeCategory.defaultKeys(),
        )
        assertEquals(MessageCategory.LIKES, result)
    }

    @Test
    fun `resolveSmartLandingCategory jumps by priority and skips disabled categories`() {
        val allEnabled = UnreadBadgeCategory.defaultKeys()
        val unreadMentionsAndLikes = UnreadCountSummary(cmt = 0, mentionCmt = 3, mentionStatus = 1, attitude = 5)
        assertEquals(
            MessageCategory.AT_COMMENT,
            resolveSmartLandingCategory(MessageCategory.RECEIVED_COMMENT, unreadMentionsAndLikes, allEnabled),
        )

        val mentionsDisabled = allEnabled - UnreadBadgeCategory.MENTION.key
        assertEquals(
            MessageCategory.LIKES,
            resolveSmartLandingCategory(MessageCategory.RECEIVED_COMMENT, unreadMentionsAndLikes, mentionsDisabled),
        )

        assertEquals(
            MessageCategory.SENT_COMMENT,
            resolveSmartLandingCategory(MessageCategory.SENT_COMMENT, UnreadCountSummary(), allEnabled),
        )
    }

    @Test
    fun `resolveNoticeActionLabel covers all six categories and context variants`() {
        assertEquals(
            "评论了你的微博",
            resolveNoticeActionLabel(notice(category = MessageCategory.RECEIVED_COMMENT)),
        )
        assertEquals(
            "回复了你的评论",
            resolveNoticeActionLabel(notice(category = MessageCategory.RECEIVED_COMMENT, replySnippet = "@我：原评论")),
        )
        assertEquals(
            "评论了微博",
            resolveNoticeActionLabel(notice(category = MessageCategory.SENT_COMMENT)),
        )
        assertEquals(
            "回复了评论",
            resolveNoticeActionLabel(notice(category = MessageCategory.SENT_COMMENT, replySnippet = "@TA：评论")),
        )
        assertEquals(
            "在微博中提到了你",
            resolveNoticeActionLabel(notice(category = MessageCategory.AT_STATUS)),
        )
        assertEquals(
            "在评论中提到了你",
            resolveNoticeActionLabel(notice(category = MessageCategory.AT_COMMENT)),
        )
        assertEquals(
            "赞了你的微博",
            resolveNoticeActionLabel(notice(category = MessageCategory.LIKES)),
        )
        assertEquals(
            "赞了你的评论",
            resolveNoticeActionLabel(notice(category = MessageCategory.LIKES, anchorCommentId = "c_123")),
        )
        assertEquals(
            "关注了你",
            resolveNoticeActionLabel(notice(category = MessageCategory.NEW_FOLLOWERS)),
        )
    }

    @Test
    fun `updateCategoryFeedMap isolates updates per category`() {
        val commentItem = notice(id = "c1", category = MessageCategory.RECEIVED_COMMENT)
        val likeItem = notice(id = "l1", category = MessageCategory.LIKES)
        val initial = mapOf(
            MessageCategory.RECEIVED_COMMENT to MessageNoticeFeedUiState(
                loadState = PageLoadState.CONTENT,
                items = listOf(commentItem),
            ),
        )
        val updated = updateCategoryFeedMap(initial, MessageCategory.LIKES) {
            it.copy(loadState = PageLoadState.CONTENT, items = listOf(likeItem))
        }
        assertEquals(listOf(commentItem), updated[MessageCategory.RECEIVED_COMMENT]?.items)
        assertEquals(listOf(likeItem), updated[MessageCategory.LIKES]?.items)
    }

    @Test
    fun `resolveSmartNotificationDestination handles DM-only, notice-only, likes, and disabled DM`() {
        val allEnabled = UnreadBadgeCategory.defaultKeys()

        // On NOTICES, only DM has unread -> jump to DIRECT_MESSAGES & refresh/scroll top
        val dmOnly = resolveSmartNotificationDestination(
            currentSubTab = NotificationSubTab.NOTICES,
            currentCategory = MessageCategory.RECEIVED_COMMENT,
            unread = UnreadCountSummary(dm = 2),
            localDmUnreadCount = 0,
            enabledBadgeCategories = allEnabled,
        )
        assertEquals(NotificationSubTab.DIRECT_MESSAGES, dmOnly.subTab)
        assertTrue(dmOnly.hasTargetUnread)

        // On DIRECT_MESSAGES, DM is 0 and comment has unread -> jump to NOTICES/RECEIVED_COMMENT
        val commentOnDm = resolveSmartNotificationDestination(
            currentSubTab = NotificationSubTab.DIRECT_MESSAGES,
            currentCategory = MessageCategory.AT_STATUS,
            unread = UnreadCountSummary(cmt = 3),
            localDmUnreadCount = 0,
            enabledBadgeCategories = allEnabled,
        )
        assertEquals(NotificationSubTab.NOTICES, commentOnDm.subTab)
        assertEquals(MessageCategory.RECEIVED_COMMENT, commentOnDm.category)
        assertTrue(commentOnDm.hasTargetUnread)

        // Local like unread -> jumps to NOTICES/LIKES
        val likesOnly = resolveSmartNotificationDestination(
            currentSubTab = NotificationSubTab.NOTICES,
            currentCategory = MessageCategory.RECEIVED_COMMENT,
            unread = UnreadCountSummary(attitude = 1),
            localDmUnreadCount = 0,
            enabledBadgeCategories = allEnabled,
        )
        assertEquals(NotificationSubTab.NOTICES, likesOnly.subTab)
        assertEquals(MessageCategory.LIKES, likesOnly.category)
        assertTrue(likesOnly.hasTargetUnread)

        // DM badge disabled -> do not jump to DIRECT_MESSAGES
        val dmDisabled = resolveSmartNotificationDestination(
            currentSubTab = NotificationSubTab.NOTICES,
            currentCategory = MessageCategory.RECEIVED_COMMENT,
            unread = UnreadCountSummary(dm = 4),
            localDmUnreadCount = 2,
            enabledBadgeCategories = allEnabled - UnreadBadgeCategory.DM.key,
        )
        assertEquals(NotificationSubTab.NOTICES, dmDisabled.subTab)
        assertFalse(dmDisabled.hasTargetUnread)

        // Nothing unread -> stay put without forcing refresh/scroll
        val idle = resolveSmartNotificationDestination(
            currentSubTab = NotificationSubTab.DIRECT_MESSAGES,
            currentCategory = MessageCategory.LIKES,
            unread = UnreadCountSummary(),
            localDmUnreadCount = 0,
            enabledBadgeCategories = allEnabled,
        )
        assertEquals(NotificationSubTab.DIRECT_MESSAGES, idle.subTab)
        assertEquals(MessageCategory.LIKES, idle.category)
        assertFalse(idle.hasTargetUnread)
    }

    @Test
    fun `explicitRemindClearTypeFor returns follower only for NEW_FOLLOWERS`() {
        assertEquals("follower", explicitRemindClearTypeFor(MessageCategory.NEW_FOLLOWERS))
        assertEquals(null, explicitRemindClearTypeFor(MessageCategory.RECEIVED_COMMENT))
        assertEquals(null, explicitRemindClearTypeFor(MessageCategory.SENT_COMMENT))
        assertEquals(null, explicitRemindClearTypeFor(MessageCategory.AT_STATUS))
        assertEquals(null, explicitRemindClearTypeFor(MessageCategory.AT_COMMENT))
        assertEquals(null, explicitRemindClearTypeFor(MessageCategory.LIKES))
    }
}
