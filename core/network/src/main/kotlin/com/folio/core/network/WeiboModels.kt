package com.folio.core.network

import kotlinx.serialization.Serializable

@Serializable
data class WeiboUser(
    val uid: String,
    val screenName: String,
    val avatarUrl: String = "",
    val avatarOriginalUrl: String = "",
    val verified: Boolean = false,
    val verifiedType: Int = -1,
    val description: String = "",
    val ipLocation: String? = null,
    val following: Boolean? = null,
) {
    val fullAvatarUrl: String
        get() = avatarOriginalUrl.ifBlank { avatarUrl }
}

enum class WeiboMediaType {
    IMAGE,
    GIF,
    LIVE_PHOTO,
    VIDEO,
}

@Serializable
data class VideoQualityOption(
    val label: String,
    val url: String,
)

@Serializable
data class VideoSubtitleTrack(
    val label: String,
    val language: String = "",
    val url: String,
    val mimeType: String = "",
)

data class VideoStreamBundle(
    val qualities: List<VideoQualityOption>,
    val subtitles: List<VideoSubtitleTrack>,
)

@Serializable
data class WeiboMediaItem(
    val id: String,
    val type: WeiboMediaType,
    val thumbnailUrl: String,
    val largeUrl: String,
    val originalUrl: String = "",
    val videoUrl: String? = null,
    val videoQualities: List<VideoQualityOption> = emptyList(),
    val videoSubtitles: List<VideoSubtitleTrack> = emptyList(),
    val videoObjectId: String? = null,
    val durationText: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val sourceMid: String? = null,
    val sourceText: String? = null,
    val timelineMonthLabel: String? = null,
) {
    val isUltraLong: Boolean
        get() = width > 0 && height > 0 && (height.toFloat() / width.toFloat() >= 2.2f || height >= 3200)

    fun imageUrlForTier(tier: Int): String {
        return when (tier) {
            0 -> thumbnailUrl.ifBlank { largeUrl }
            2 -> originalUrl.ifBlank { largeUrl.ifBlank { thumbnailUrl } }
            else -> largeUrl.ifBlank { originalUrl.ifBlank { thumbnailUrl } }
        }
    }

    fun feedPreviewUrl(tier: Int, isSingle: Boolean): String {
        if (type == WeiboMediaType.VIDEO) return thumbnailUrl.ifBlank { largeUrl }
        return when (tier) {
            0 -> thumbnailUrl.ifBlank { largeUrl }
            1 -> if (isSingle) largeUrl.ifBlank { thumbnailUrl } else thumbnailUrl.ifBlank { largeUrl }
            2 -> if (isSingle) originalUrl.ifBlank { largeUrl.ifBlank { thumbnailUrl } } else largeUrl.ifBlank { thumbnailUrl }
            else -> if (isSingle) largeUrl.ifBlank { thumbnailUrl } else thumbnailUrl.ifBlank { largeUrl }
        }
    }
}

@Serializable
data class WeiboLinkItem(
    val shortUrl: String,
    val title: String = "",
    val originalUrl: String = "",
    val isImage: Boolean = false,
    val imageItem: WeiboMediaItem? = null,
    val imageItems: List<WeiboMediaItem> = emptyList(),
) {
    val resolvedImageItems: List<WeiboMediaItem>
        get() = imageItems.ifEmpty { listOfNotNull(imageItem) }
}

@Serializable
data class WeiboStatus(
    val id: String,
    val mid: String,
    val mblogid: String? = null,
    val createdAt: String = "",
    val createdAtEpochMs: Long = 0L,
    val source: String = "",
    val regionName: String? = null,
    val textPlain: String = "",
    val isLongText: Boolean = false,
    val isLongArticle: Boolean = false,
    val articleTitle: String? = null,
    val articleUrl: String? = null,
    val articleCoverUrl: String? = null,
    val articleSummary: String? = null,
    val editCount: Int = 0,
    val isEdited: Boolean = false,
    val user: WeiboUser,
    val mediaItems: List<WeiboMediaItem> = emptyList(),
    val totalPicCount: Int = 0,
    val hasMixedMedia: Boolean = false,
    val repostsCount: Int = 0,
    val commentsCount: Int = 0,
    val attitudesCount: Int = 0,
    val liked: Boolean = false,
    val reposted: Boolean = false,
    val favorited: Boolean = false,
    val retweetedStatus: WeiboStatus? = null,
    val commentManageHint: String? = null,
    val isTop: Boolean = false,
    val visibleType: Int = 0,
    val links: List<WeiboLinkItem> = emptyList(),
    val activityTitle: String? = null,
    val isPromotedOrAd: Boolean = false,
) {
    val isUserActivity: Boolean
        get() = !activityTitle.isNullOrBlank()
}

enum class TimelineGroupType {
    ALL_FRIENDS,
    UNREAD,
    CUSTOM,
    HOT,
}

@Serializable
data class TimelineGroup(
    val gid: String,
    val title: String,
    val type: TimelineGroupType = TimelineGroupType.CUSTOM,
    val isHidden: Boolean = false,
    val isSystem: Boolean = type != TimelineGroupType.CUSTOM,
    val sortOrder: Int = 0,
) {
    val canHide: Boolean
        get() = type != TimelineGroupType.ALL_FRIENDS

    val canRenameOrDelete: Boolean
        get() = type == TimelineGroupType.CUSTOM && !isSystem

    val canManageMembers: Boolean
        get() = type == TimelineGroupType.CUSTOM && !isSystem

    companion object {
        val DEFAULT_ALL = TimelineGroup(
            gid = "all_friends",
            title = "全部关注",
            type = TimelineGroupType.ALL_FRIENDS,
            isHidden = false,
            isSystem = true,
            sortOrder = 0,
        )
        val DEFAULT_UNREAD = TimelineGroup(
            gid = "unread_friends",
            title = "未读微博",
            type = TimelineGroupType.UNREAD,
            isHidden = false,
            isSystem = true,
            sortOrder = 1,
        )
    }
}

@Serializable
data class TimelinePageResult(
    val statuses: List<WeiboStatus>,
    val nextMaxId: String? = null,
    val hasMore: Boolean = false,
)

@Serializable
data class HotSearchItem(
    val rank: Int,
    val word: String,
    val hotValueText: String = "",
    val labelDesc: String = "",
    val mid: String? = null,
    val mblogid: String? = null,
)

enum class HotSearchCategory(val id: String, val label: String) {
    REALTIME("realtime", "热搜"),
    MINE("mine", "我的"),
    ENTERTAINMENT("entertainment", "文娱"),
    SOCIAL("social", "社会"),
    TECHNOLOGY("technology", "科技"),
    LIFE("life", "生活"),
    SPORT("sport", "体育"),
    ACG("acg", "ACG"),
    ;

    companion object {
        fun fromId(id: String): HotSearchCategory? = entries.firstOrNull { it.id == id }
    }
}

enum class MessageCategory(val title: String) {
    AT_STATUS("@我的微博"),
    AT_COMMENT("@我的评论"),
    RECEIVED_COMMENT("收到的评论"),
    SENT_COMMENT("发出的评论"),
    LIKES("收到的赞"),
    NEW_FOLLOWERS("新粉丝"),
}

@Serializable
data class WeiboComment(
    val id: String,
    val mid: String,
    val createdAt: String = "",
    val createdAtEpochMs: Long = 0L,
    val source: String = "",
    val regionName: String? = null,
    val textPlain: String = "",
    val user: WeiboUser,
    val likeCount: Int = 0,
    val liked: Boolean = false,
    val totalSubCommentsCount: Int = 0,
    val subComments: List<WeiboComment> = emptyList(),
    val replyToUserName: String? = null,
    val picItem: WeiboMediaItem? = null,
    val links: List<WeiboLinkItem> = emptyList(),
)

@Serializable
data class WeiboCommentPage(
    val comments: List<WeiboComment>,
    val maxId: String? = null,
    val maxIdType: Int = 0,
    val totalCount: Int = 0,
    val hasMore: Boolean = false,
    val filterHint: String? = null,
)

@Serializable
data class WeiboEditHistoryItem(
    val version: Int,
    val editedAt: String,
    val textPlain: String,
    val picCount: Int = 0,
)

@Serializable
data class WeiboRepostPage(
    val reposts: List<WeiboStatus>,
    val nextPage: Int = 2,
    val totalCount: Int = 0,
    val hasMore: Boolean = false,
)

@Serializable
data class WeiboLikeUsersPage(
    val users: List<WeiboUser>,
    val nextPage: Int = 2,
    val totalCount: Int = 0,
    val hasMore: Boolean = false,
)

sealed class ArticleBlock {
    data class Heading(val text: String) : ArticleBlock()
    data class Paragraph(val text: String) : ArticleBlock()
    data class Image(val url: String, val caption: String = "") : ArticleBlock()
}

data class WeiboArticleDetail(
    val title: String,
    val summary: String = "",
    val coverUrl: String? = null,
    val authorName: String = "",
    val publishTime: String = "",
    val blocks: List<ArticleBlock> = emptyList(),
    val articleUrl: String,
)

enum class CommentSortMode(val label: String) {
    HOT("按热度"),
    TIME_DESC("按时间倒序"),
    TIME_ASC("按时间正序"),
}

enum class StatusDetailTab(val label: String) {
    REPOSTS("转发"),
    COMMENTS("评论"),
    LIKES("赞"),
}

enum class TranslateTargetLanguage(val code: String, val label: String) {
    ZH_CN("zh-CN", "简体中文"),
    EN("en", "English"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
}

@Serializable
data class WeiboTopicItem(
    val title: String,
    val subtitle: String = "",
)

@Serializable
data class WeiboEmojiEntry(
    val phrase: String,
    val url: String,
    val category: String = "默认",
)

@Serializable
data class WeiboEmojiCategory(
    val name: String,
    val items: List<WeiboEmojiEntry>,
)

data class VideoDispatchUrls(
    val initUrl: String,
    val uploadUrl: String,
    val checkUrl: String,
)

data class VideoInitResult(
    val mediaId: String,
    val uploadId: String,
    val auth: String,
    val chunkSizeBytes: Long,
)

data class UploadedVideoResult(
    val mediaId: String,
    val title: String,
)

@Serializable
data class MessageNoticeItem(
    val id: String,
    val category: MessageCategory,
    val user: WeiboUser,
    val createdAt: String = "",
    val createdAtEpochMs: Long = 0L,
    val source: String = "",
    val regionName: String? = null,
    val textPlain: String = "",
    val replySnippet: String = "",
    val targetStatus: WeiboStatus? = null,
    val targetMid: String? = null,
    val anchorCommentId: String? = null,
    val anchorRootCommentId: String? = null,
    val anchorRootComment: WeiboComment? = null,
    val isFollowing: Boolean = false,
    val followMe: Boolean = false,
    val links: List<WeiboLinkItem> = emptyList(),
)

@Serializable
data class MessageNoticePage(
    val items: List<MessageNoticeItem>,
    val nextPage: Int = 2,
    val hasMore: Boolean = false,
    val nextMaxId: String? = null,
)

@Serializable
data class UnreadCountSummary(
    val mentionStatus: Int = 0,
    val mentionCmt: Int = 0,
    val cmt: Int = 0,
    val attitude: Int = 0,
    val follower: Int = 0,
    val dm: Int = 0,
    val dmPublic: Int = 0,
) {
    val totalInteractCount: Int
        get() = (mentionStatus + mentionCmt + cmt + attitude + follower).coerceAtLeast(0)

    val totalDmCount: Int
        get() = (dm + dmPublic).coerceAtLeast(0)

    val totalAllCount: Int
        get() = totalInteractCount + totalDmCount

    fun countFor(category: MessageCategory): Int = when (category) {
        MessageCategory.AT_STATUS -> mentionStatus
        MessageCategory.AT_COMMENT -> mentionCmt
        MessageCategory.RECEIVED_COMMENT -> cmt
        MessageCategory.SENT_COMMENT -> 0
        MessageCategory.LIKES -> attitude
        MessageCategory.NEW_FOLLOWERS -> follower
    }

    fun fingerprint(): String = "$mentionStatus:$mentionCmt:$cmt:$attitude:$follower"

    fun fingerprint(includeDm: Boolean): String =
        if (includeDm && totalDmCount > 0) "${fingerprint()}:$dm:$dmPublic" else fingerprint()
}

enum class ProfileStatusFilter(val label: String, val weiboFeature: Int) {
    ALL("全部", 0),
    ORIGINAL("原创", 1),
    IMAGE("图片", 2),
    VIDEO("视频", 3),
}

@Serializable
data class UserAlbumPage(
    val items: List<WeiboMediaItem>,
    val nextSinceId: String? = null,
    val hasMore: Boolean = false,
)

@Serializable
data class WeiboUserProfile(
    val user: WeiboUser,
    val coverImageUrl: String = "",
    val followersCount: Int = 0,
    val friendsCount: Int = 0,
    val statusesCount: Int = 0,
    val gender: String = "",
    val verifiedReason: String = "",
    val ipLocation: String? = null,
    val createdAtText: String = "",
    val following: Boolean = false,
    val followMe: Boolean = false,
    val remark: String = "",
    val blocked: Boolean = false,
    val memberGroupIds: List<String> = emptyList(),
    val location: String = "",
    val birthday: String = "",
    val education: String = "",
    val company: String = "",
    val sunshineCredit: String = "",
    val domain: String = "",
    val mbrank: Int = 0,
    val labels: List<String> = emptyList(),
)

@Serializable
data class UserRelationPage(
    val users: List<WeiboUserProfile>,
    val nextPage: Int = 2,
    val totalCount: Int = 0,
    val hasMore: Boolean = false,
)

enum class SearchTabType(val label: String) {
    STATUS("微博"),
    USER("用户"),
    TOPIC("话题"),
}

@Serializable
data class SuperTopicItem(
    val containerId: String,
    val title: String,
    val subtitle: String = "",
    val avatarUrl: String = "",
    val levelText: String = "",
    val checkedIn: Boolean = false,
    val isSuperTopic: Boolean = true,
    val followCountText: String = "",
    val postCountText: String = "",
)

@Serializable
data class SuperTopicDetail(
    val item: SuperTopicItem,
    val coverUrl: String = "",
    val description: String = "",
    val readCountText: String = "",
    val isFollowed: Boolean = false,
    val checkInButtonScheme: String? = null,
)

@Serializable
data class SuperTopicFeedPage(
    val detail: SuperTopicDetail? = null,
    val statuses: List<WeiboStatus>,
    val nextPage: Int = 2,
    val hasMore: Boolean = false,
)
