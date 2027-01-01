package com.folio.feature.timeline

import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticeItem
import com.folio.core.network.UnreadCountSummary
import com.folio.feature.timeline.chat.NotificationSubTab

/**
 * Primary 4-slot navigation tabs in the refactored Notification center (`通知` sub-tab).
 */
enum class NotificationPrimaryTab {
    COMMENTS,
    MENTIONS,
    LIKES,
    FOLLOWERS,
}

private val SMART_LANDING_PRIORITY = listOf(
    MessageCategory.RECEIVED_COMMENT,
    MessageCategory.AT_COMMENT,
    MessageCategory.AT_STATUS,
    MessageCategory.LIKES,
    MessageCategory.NEW_FOLLOWERS,
)

fun resolvePrimaryTab(category: MessageCategory): NotificationPrimaryTab = when (category) {
    MessageCategory.RECEIVED_COMMENT,
    MessageCategory.SENT_COMMENT,
    -> NotificationPrimaryTab.COMMENTS

    MessageCategory.AT_STATUS,
    MessageCategory.AT_COMMENT,
    -> NotificationPrimaryTab.MENTIONS

    MessageCategory.LIKES -> NotificationPrimaryTab.LIKES
    MessageCategory.NEW_FOLLOWERS -> NotificationPrimaryTab.FOLLOWERS
}

fun subCategoriesFor(tab: NotificationPrimaryTab): List<MessageCategory> = when (tab) {
    NotificationPrimaryTab.COMMENTS -> listOf(
        MessageCategory.RECEIVED_COMMENT,
        MessageCategory.SENT_COMMENT,
    )

    NotificationPrimaryTab.MENTIONS -> listOf(
        MessageCategory.AT_STATUS,
        MessageCategory.AT_COMMENT,
    )

    NotificationPrimaryTab.LIKES -> listOf(MessageCategory.LIKES)
    NotificationPrimaryTab.FOLLOWERS -> listOf(MessageCategory.NEW_FOLLOWERS)
}

fun hasSubFilter(tab: NotificationPrimaryTab): Boolean =
    tab == NotificationPrimaryTab.COMMENTS || tab == NotificationPrimaryTab.MENTIONS

fun primaryTabLabel(
    tab: NotificationPrimaryTab,
    commentSub: MessageCategory,
    mentionSub: MessageCategory,
): String = when (tab) {
    NotificationPrimaryTab.COMMENTS -> if (commentSub == MessageCategory.SENT_COMMENT) "发出" else "评论"
    NotificationPrimaryTab.MENTIONS -> if (mentionSub == MessageCategory.AT_COMMENT) "@评论" else "@我"
    NotificationPrimaryTab.LIKES -> "赞"
    NotificationPrimaryTab.FOLLOWERS -> "粉丝"
}

fun badgeCategoryKeyFor(category: MessageCategory): String = when (category) {
    MessageCategory.AT_STATUS,
    MessageCategory.AT_COMMENT,
    -> UnreadBadgeCategory.MENTION.key

    MessageCategory.RECEIVED_COMMENT,
    MessageCategory.SENT_COMMENT,
    -> UnreadBadgeCategory.COMMENT.key

    MessageCategory.LIKES -> UnreadBadgeCategory.LIKE.key
    MessageCategory.NEW_FOLLOWERS -> UnreadBadgeCategory.FOLLOWER.key
}

fun unreadCountForCategory(
    category: MessageCategory,
    unread: UnreadCountSummary,
    enabledBadgeCategories: Set<String>,
): Int = if (badgeCategoryKeyFor(category) in enabledBadgeCategories) {
    unread.countFor(category).coerceAtLeast(0)
} else {
    0
}

fun unreadCountForPrimaryTab(
    tab: NotificationPrimaryTab,
    unread: UnreadCountSummary,
    enabledBadgeCategories: Set<String>,
): Int = subCategoriesFor(tab).sumOf { sub ->
    unreadCountForCategory(sub, unread, enabledBadgeCategories)
}

/**
 * Picks which notification category to land on when entering the `通知` tab:
 * - Keeps [current] if it already has enabled unread items.
 * - Otherwise picks the first enabled category with unread > 0 by priority.
 * - If nothing is unread, stays on [current].
 */
fun resolveSmartLandingCategory(
    current: MessageCategory,
    unread: UnreadCountSummary,
    enabledBadgeCategories: Set<String>,
): MessageCategory {
    if (unreadCountForCategory(current, unread, enabledBadgeCategories) > 0) {
        return current
    }
    return SMART_LANDING_PRIORITY.firstOrNull { candidate ->
        unreadCountForCategory(candidate, unread, enabledBadgeCategories) > 0
    } ?: current
}

data class SmartNotificationDestination(
    val subTab: NotificationSubTab,
    val category: MessageCategory,
    val hasTargetUnread: Boolean,
)

/**
 * Resolves where to land when entering the `通知` dock tab (covers both interactive notices and 1v1 DMs).
 * When `hasTargetUnread` is true, callers should scroll that target list to top and refresh it.
 */
fun resolveSmartNotificationDestination(
    currentSubTab: NotificationSubTab,
    currentCategory: MessageCategory,
    unread: UnreadCountSummary,
    localDmUnreadCount: Int,
    enabledBadgeCategories: Set<String>,
): SmartNotificationDestination {
    val effectiveDmUnread = if (UnreadBadgeCategory.DM.key in enabledBadgeCategories) {
        maxOf(unread.totalDmCount, localDmUnreadCount.coerceAtLeast(0))
    } else {
        0
    }
    val currentInteractUnread = unreadCountForCategory(currentCategory, unread, enabledBadgeCategories)
    val firstUnreadInteract = SMART_LANDING_PRIORITY.firstOrNull { candidate ->
        unreadCountForCategory(candidate, unread, enabledBadgeCategories) > 0
    }

    return if (currentSubTab == NotificationSubTab.DIRECT_MESSAGES) {
        when {
            effectiveDmUnread > 0 -> SmartNotificationDestination(
                subTab = NotificationSubTab.DIRECT_MESSAGES,
                category = currentCategory,
                hasTargetUnread = true,
            )
            firstUnreadInteract != null -> SmartNotificationDestination(
                subTab = NotificationSubTab.NOTICES,
                category = firstUnreadInteract,
                hasTargetUnread = true,
            )
            else -> SmartNotificationDestination(
                subTab = NotificationSubTab.DIRECT_MESSAGES,
                category = currentCategory,
                hasTargetUnread = false,
            )
        }
    } else {
        when {
            currentInteractUnread > 0 -> SmartNotificationDestination(
                subTab = NotificationSubTab.NOTICES,
                category = currentCategory,
                hasTargetUnread = true,
            )
            firstUnreadInteract != null -> SmartNotificationDestination(
                subTab = NotificationSubTab.NOTICES,
                category = firstUnreadInteract,
                hasTargetUnread = true,
            )
            effectiveDmUnread > 0 -> SmartNotificationDestination(
                subTab = NotificationSubTab.DIRECT_MESSAGES,
                category = currentCategory,
                hasTargetUnread = true,
            )
            else -> SmartNotificationDestination(
                subTab = NotificationSubTab.NOTICES,
                category = currentCategory,
                hasTargetUnread = false,
            )
        }
    }
}

fun resolveNoticeActionLabel(item: MessageNoticeItem): String = when (item.category) {
    MessageCategory.RECEIVED_COMMENT -> if (item.replySnippet.isNotBlank()) "回复了你的评论" else "评论了你的微博"
    MessageCategory.SENT_COMMENT -> if (item.replySnippet.isNotBlank()) "回复了评论" else "评论了微博"
    MessageCategory.AT_STATUS -> "在微博中提到了你"
    MessageCategory.AT_COMMENT -> "在评论中提到了你"
    MessageCategory.LIKES -> if (!item.anchorCommentId.isNullOrBlank()) "赞了你的评论" else "赞了你的微博"
    MessageCategory.NEW_FOLLOWERS -> "关注了你"
}

fun explicitRemindClearTypeFor(category: MessageCategory): String? =
    if (category == MessageCategory.NEW_FOLLOWERS) "follower" else null

fun updateCategoryFeedMap(
    feeds: Map<MessageCategory, MessageNoticeFeedUiState>,
    targetCategory: MessageCategory,
    transform: (MessageNoticeFeedUiState) -> MessageNoticeFeedUiState,
): Map<MessageCategory, MessageNoticeFeedUiState> {
    val existing = feeds[targetCategory] ?: MessageNoticeFeedUiState()
    val updated = transform(existing)
    return feeds + (targetCategory to updated)
}
