package com.folio.core.network

import kotlinx.serialization.Serializable

@Serializable
enum class DirectMessageMediaKind {
    TEXT,
    IMAGE,
    WEIBO_CARD,
    VOICE,
    VIDEO,
    FILE,
    SYSTEM_LINK,
    UNSUPPORTED,
}

@Serializable
data class DirectMessageCard(
    val title: String = "",
    val summary: String = "",
    val authorName: String = "",
    val url: String = "",
    val imageUrl: String? = null,
    val objectType: String = "",
)

@Serializable
data class DirectMessageAttachment(
    val fid: String,
    val thumbnailUrl: String,
    val originalUrl: String,
)

@Serializable
data class DirectMessageItem(
    val id: String,
    val senderUid: String,
    val recipientUid: String,
    val senderScreenName: String = "",
    val senderAvatarUrl: String = "",
    val text: String = "",
    val createdAt: String = "",
    val createdAtEpochMs: Long = 0L,
    val mediaType: Int = 0,
    val mediaKind: DirectMessageMediaKind = DirectMessageMediaKind.TEXT,
    val isRecalled: Boolean = false,
    val attachments: List<DirectMessageAttachment> = emptyList(),
    val imageUrls: List<String> = emptyList(),
    val card: DirectMessageCard? = null,
    val isSending: Boolean = false,
    val sendFailed: Boolean = false,
    val localPreviewBytes: ByteArray? = null,
) {
    val displayImageUrls: List<String>
        get() = (imageUrls + attachments.map { it.originalUrl })
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()

    val displayThumbnailUrls: List<String>
        get() = if (attachments.isNotEmpty()) {
            attachments.map { it.thumbnailUrl }
        } else {
            imageUrls
        }.distinct()
}

@Serializable
data class DirectMessageConversation(
    val peerUid: String,
    val peerUser: WeiboUser,
    val remark: String = "",
    val lastMessageId: String = "",
    val lastMessageText: String = "",
    val lastMessageTime: String = "",
    val lastMessageEpochMs: Long = 0L,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isBlocked: Boolean = false,
    val isStranger: Boolean = false,
) {
    val displayName: String
        get() = remark.takeIf { it.isNotBlank() } ?: peerUser.screenName.ifBlank { "微博用户" }
}

@Serializable
data class DirectMessageContactPage(
    val conversations: List<DirectMessageConversation> = emptyList(),
    val nextCursor: Long = 0L,
    val hasMore: Boolean = false,
    val totalNumber: Int = 0,
    val hasStrangerFolder: Boolean = false,
    val strangerFolderUnread: Int = 0,
    val strangerFolderPreview: String = "",
    val strangerFolderTime: String = "",
)

@Serializable
data class DirectMessageHistoryPage(
    val messages: List<DirectMessageItem> = emptyList(),
    val nextMaxId: String = "0",
    val hasMore: Boolean = false,
    val lastReadMid: String = "",
    val following: Boolean = true,
)
