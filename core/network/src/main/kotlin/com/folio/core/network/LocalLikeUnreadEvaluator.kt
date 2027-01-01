package com.folio.core.network

data class LocalLikeUnreadResult(
    val unreadCount: Int,
    val baselineIdToPersist: String? = null,
)

/**
 * Pure local diff evaluator for Weibo likes (`LIKES` feed page 1).
 * Works around Weibo server returning `attitude = 0` for likes even when new items exist in the inbox.
 */
object LocalLikeUnreadEvaluator {
    fun evaluate(
        items: List<MessageNoticeItem>,
        lastSeenLikeId: String?,
    ): LocalLikeUnreadResult {
        if (items.isEmpty()) return LocalLikeUnreadResult(unreadCount = 0)
        val newestId = items.first().id.trim()
        if (newestId.isEmpty()) return LocalLikeUnreadResult(unreadCount = 0)

        val seenId = lastSeenLikeId?.trim().orEmpty()
        if (seenId.isEmpty()) {
            // First-time baseline initialization: persist top item silently with zero false alarms.
            return LocalLikeUnreadResult(unreadCount = 0, baselineIdToPersist = newestId)
        }

        val exactIndex = items.indexOfFirst { it.id == seenId }
        if (exactIndex >= 0) {
            return LocalLikeUnreadResult(unreadCount = exactIndex)
        }

        // Fallback when `lastSeenLikeId` is absent from page 1 (either >20 new likes or top like was unliked/deleted).
        val seenNumeric = seenId.toLongOrNull()
        val unread = if (seenNumeric != null) {
            items.count { item ->
                val itemNumeric = item.id.toLongOrNull()
                itemNumeric != null && itemNumeric > seenNumeric
            }
        } else {
            if (newestId != seenId) 1 else 0
        }
        return LocalLikeUnreadResult(unreadCount = unread)
    }
}
