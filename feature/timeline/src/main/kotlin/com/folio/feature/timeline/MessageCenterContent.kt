package com.folio.feature.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.database.UnreadBadgeStyle
import com.folio.core.network.WeiboMediaItem
import com.folio.core.ui.rememberFolioHaptics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticeItem
import com.folio.core.network.UnreadCountSummary
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.network.WeiboUser
import com.folio.core.ui.PageLoadState
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.WeiboRichText
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.folioRecessedWell

data class MessageNoticeFeedUiState(
    val loadState: PageLoadState = PageLoadState.LOADING,
    val items: List<MessageNoticeItem> = emptyList(),
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextPage: Int = 2,
    val nextMaxId: String? = null,
    val errorMessage: String? = null,
    val requiresLogin: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageCenterContent(
    selectedCategory: MessageCategory,
    unreadSummary: UnreadCountSummary,
    feed: MessageNoticeFeedUiState,
    listState: LazyListState,
    pollingEnabled: Boolean,
    pollingIntervalMinutes: Int,
    unreadBadgeStyle: UnreadBadgeStyle = UnreadBadgeStyle.DOT_ONLY,
    enabledBadgeCategories: Set<String> = UnreadBadgeCategory.defaultKeys(),
    bottomInsetExtra: Dp,
    requiresLogin: Boolean,
    onSelectCategory: (MessageCategory) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoginClick: () -> Unit,
    onTogglePolling: () -> Unit,
    onNoticeOpenTarget: (MessageNoticeItem) -> Unit,
    onReplyNotice: (MessageNoticeItem) -> Unit,
    onToggleFollowNoticeUser: (MessageNoticeItem) -> Unit,
    onUserClick: (WeiboUser) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit = { _, _ -> },
    topInsetExtra: Dp = 0.dp,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()

    LaunchedEffect(listState, feed.items.size, feed.hasMore, feed.isLoadingMore) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3
        }.collect { nearBottom ->
            if (nearBottom && feed.hasMore && !feed.isLoadingMore && !feed.isRefreshing) {
                onLoadMore()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas)
            .padding(top = topInsetExtra),
    ) {
        // Tactile category pill strip with unread counts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = tokens.gutter, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MessageCategory.entries.forEach { category ->
                val selected = selectedCategory == category
                val badgeKey = when (category) {
                    MessageCategory.AT_STATUS, MessageCategory.AT_COMMENT -> UnreadBadgeCategory.MENTION.key
                    MessageCategory.RECEIVED_COMMENT, MessageCategory.SENT_COMMENT -> UnreadBadgeCategory.COMMENT.key
                    MessageCategory.LIKES -> UnreadBadgeCategory.LIKE.key
                    MessageCategory.NEW_FOLLOWERS -> UnreadBadgeCategory.FOLLOWER.key
                }
                val rawCount = unreadSummary.countFor(category)
                val count = if (badgeKey in enabledBadgeCategories) rawCount else 0
                Row(
                    modifier = Modifier
                        .folioRaisedSurface(
                            shape = CircleShape,
                            backgroundColor = if (selected) tokens.inkPrimary else tokens.surface,
                            borderColor = if (selected) Color.Transparent else tokens.hairline,
                            elevation = if (selected) 2.dp else 1.dp,
                        )
                        .clickable { onSelectCategory(category) }
                        .padding(horizontal = 13.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = category.title,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = if (selected) tokens.canvas else tokens.inkPrimary,
                    )
                    if (count > 0 && unreadBadgeStyle != UnreadBadgeStyle.HIDDEN) {
                        if (unreadBadgeStyle == UnreadBadgeStyle.DOT_ONLY) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(tokens.semanticRed),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tokens.semanticRed)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (count > 99) "99+" else count.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Restrained polling status line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onTogglePolling)
                .padding(horizontal = tokens.gutter, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (pollingEnabled) {
                        Icons.Rounded.NotificationsActive
                    } else {
                        Icons.Rounded.NotificationsOff
                    },
                    contentDescription = null,
                    tint = if (pollingEnabled) tokens.inkPrimary else tokens.inkSecondary,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = if (pollingEnabled) {
                        "后台提醒 · 每 $pollingIntervalMinutes 分钟"
                    } else {
                        "后台提醒已暂停（点此开启）"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.inkSecondary,
                )
            }
            val filteredInteractCount =
                (if (UnreadBadgeCategory.COMMENT.key in enabledBadgeCategories) unreadSummary.cmt else 0) +
                    (if (UnreadBadgeCategory.MENTION.key in enabledBadgeCategories) unreadSummary.mentionStatus + unreadSummary.mentionCmt else 0) +
                    (if (UnreadBadgeCategory.LIKE.key in enabledBadgeCategories) unreadSummary.attitude else 0) +
                    (if (UnreadBadgeCategory.FOLLOWER.key in enabledBadgeCategories) unreadSummary.follower else 0)
            if (filteredInteractCount > 0 && unreadBadgeStyle == UnreadBadgeStyle.NUMBER_AND_DOT) {
                Text(
                    text = "未读 $filteredInteractCount",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = tokens.semanticRed,
                )
            }
        }
        FolioHairlineDivider()

        FolioStateContainer(
            state = feed.loadState,
            errorMessage = feed.errorMessage,
            emptyMessage = if (requiresLogin) {
                "登录后查看消息提醒"
            } else {
                "暂无新${selectedCategory.title}"
            },
            requiresLogin = feed.requiresLogin,
            onRetry = onRefresh,
            onLoginClick = onLoginClick,
        ) {
            val pullRefreshState = rememberPullToRefreshState()
            LaunchedEffect(pullRefreshState) {
                snapshotFlow { pullRefreshState.distanceFraction >= 1f }
                    .distinctUntilChanged()
                    .drop(1)
                    .collect { ready ->
                        if (ready && !feed.isRefreshing) {
                            haptics.confirm()
                        }
                    }
            }
            PullToRefreshBox(
                state = pullRefreshState,
                isRefreshing = feed.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.canvas),
                    contentPadding = PaddingValues(
                        bottom = bottomInsetExtra + navBarBottom,
                    ),
                ) {
                    items(feed.items, key = { it.id }) { item ->
                        MessageNoticeRow(
                            item = item,
                            onOpenTarget = { onNoticeOpenTarget(item) },
                            onReply = { onReplyNotice(item) },
                            onToggleFollow = { onToggleFollowNoticeUser(item) },
                            onUserClick = onUserClick,
                            onMentionClick = onMentionClick,
                            onTopicClick = onTopicClick,
                            onLinkClick = onLinkClick,
                            onMediaClick = onMediaClick,
                        )
                    }
                    if (feed.isLoadingMore) {
                        item(key = "msg_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.inkSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageNoticeRow(
    item: MessageNoticeItem,
    onOpenTarget: () -> Unit,
    onReply: () -> Unit,
    onToggleFollow: () -> Unit,
    onUserClick: (WeiboUser) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit,
) {
    val tokens = FolioDesign.tokens
    val timeText = WeiboTimeFormatter.displayTime(item.createdAtEpochMs, item.createdAt)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas)
            .clickable {
                if (item.category == MessageCategory.NEW_FOLLOWERS) {
                    onUserClick(item.user)
                } else {
                    onOpenTarget()
                }
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                NoticeAvatar(
                    user = item.user,
                    modifier = Modifier.clickable { onUserClick(item.user) },
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Row(
                        modifier = Modifier.clickable { onUserClick(item.user) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = item.user.screenName,
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (item.user.verified) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "认证用户",
                                tint = tokens.searchBlue,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                if (timeText.isNotBlank()) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.inkSecondary,
                    )
                }

                when (item.category) {
                    MessageCategory.NEW_FOLLOWERS -> {
                        FolioTactilePillButton(
                            text = when {
                                item.isFollowing && item.followMe -> "互相关注"
                                item.isFollowing -> "已关注"
                                else -> "回关"
                            },
                            leadingIcon = if (!item.isFollowing) Icons.Rounded.PersonAdd else null,
                            accent = !item.isFollowing,
                            height = 30.dp,
                            onClick = onToggleFollow,
                        )
                    }
                    MessageCategory.AT_COMMENT,
                    MessageCategory.RECEIVED_COMMENT,
                    -> {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onReply)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ChatBubbleOutline,
                                contentDescription = "回复",
                                tint = tokens.inkSecondary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = "回复",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.inkSecondary,
                            )
                        }
                    }
                    MessageCategory.LIKES -> {
                        Icon(
                            imageVector = Icons.Rounded.ThumbUp,
                            contentDescription = "赞",
                            tint = tokens.accent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    else -> Unit
                }
            }

            if (item.textPlain.isNotBlank()) {
                WeiboRichText(
                    text = item.textPlain,
                    links = item.links,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.inkPrimary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    onLinkClick = onLinkClick,
                    onImageLinkClick = { media -> onMediaClick(listOf(media), 0) },
                    onImageLinksClick = { list -> onMediaClick(list, 0) },
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                )
            }

            if (item.replySnippet.isNotBlank() && item.replySnippet != item.textPlain) {
                Text(
                    text = item.replySnippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val target = item.targetStatus
            if (target != null) {
                CompactTargetStatusPreview(
                    status = target,
                    onOpenThumbnail = { mediaItems -> onMediaClick(mediaItems, 0) },
                    onClick = onOpenTarget,
                )
            }
        }
        FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
    }
}

@Composable
private fun CompactTargetStatusPreview(
    status: WeiboStatus,
    onOpenThumbnail: (List<WeiboMediaItem>) -> Unit,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .folioRecessedWell(
                shape = RoundedCornerShape(14.dp),
                backgroundColor = tokens.surface,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val targetMedia = status.mediaItems.ifEmpty { status.retweetedStatus?.mediaItems.orEmpty() }
        val thumb = targetMedia.firstOrNull()?.thumbnailUrl
        if (!thumb.isNullOrBlank()) {
            AsyncImage(
                model = thumb,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.surfacePressed)
                    .border(0.75.dp, tokens.hairline, RoundedCornerShape(10.dp))
                    .then(
                        if (targetMedia.isNotEmpty()) {
                            Modifier.clickable { onOpenThumbnail(targetMedia) }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "@${status.user.screenName}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = status.textPlain.ifBlank { "查看原微博内容" },
                style = MaterialTheme.typography.bodySmall,
                color = tokens.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NoticeAvatar(
    user: WeiboUser,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(tokens.surface)
            .border(0.75.dp, tokens.hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (user.avatarUrl.isNotBlank()) {
            AsyncImage(
                model = user.avatarUrl,
                contentDescription = user.screenName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = user.screenName.take(1).ifBlank { "微" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary,
            )
        }
    }
}
