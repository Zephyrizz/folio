package com.folio.feature.timeline

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.database.UnreadBadgeStyle
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticeItem
import com.folio.core.network.UnreadCountSummary
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.network.WeiboUser
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.PageLoadState
import com.folio.core.ui.WeiboRichText
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.folioRecessedWell
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

val NOTIFICATION_CATEGORY_BAR_HEIGHT: Dp = 54.dp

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

/**
 * 1:1 4-slot segmented bar (`评论 / @我 / 赞 / 粉丝`) rendered inside the auto-hiding top header
 * so it collapses and expands seamlessly together with `MinimalHomeTopBar` on scroll.
 */
@Composable
fun NotificationCategoryBar(
    selectedCategory: MessageCategory,
    commentSubCategory: MessageCategory,
    mentionSubCategory: MessageCategory,
    unreadSummary: UnreadCountSummary,
    unreadBadgeStyle: UnreadBadgeStyle = UnreadBadgeStyle.DOT_ONLY,
    enabledBadgeCategories: Set<String> = UnreadBadgeCategory.defaultKeys(),
    openPopoverTab: NotificationPrimaryTab? = null,
    onPrimaryTabClick: (NotificationPrimaryTab) -> Unit,
    onTabCenterXChanged: (NotificationPrimaryTab, Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val density = LocalDensity.current
    val activePrimary = resolvePrimaryTab(selectedCategory)
    val animatedTabIndex by animateFloatAsState(
        targetValue = activePrimary.ordinal.toFloat(),
        animationSpec = FolioMotion.pagerSpring(),
        label = "noticePrimaryPillIndex",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(NOTIFICATION_CATEGORY_BAR_HEIGHT)
            .background(tokens.canvas),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 2.dp, bottom = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .padding(4.dp),
            ) {
                val tabGap = 4.dp
                val tabCount = NotificationPrimaryTab.entries.size
                val slotWidth = ((maxWidth - tabGap * (tabCount - 1)) / tabCount).coerceAtLeast(0.dp)
                val slotStepPx = with(density) { (slotWidth + tabGap).toPx() }

                // Sliding active pill indicator driven by pagerSpring
                Box(
                    modifier = Modifier
                        .width(slotWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = animatedTabIndex * slotStepPx
                        }
                        .folioRaisedSurface(
                            shape = CircleShape,
                            backgroundColor = tokens.inkPrimary,
                            borderColor = Color.Transparent,
                            elevation = 1.5.dp,
                        ),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(tabGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NotificationPrimaryTab.entries.forEach { tab ->
                        val selected = activePrimary == tab
                        val showSubChevron = hasSubFilter(tab) && selected
                        val popoverOpen = openPopoverTab == tab
                        val chevronRotation by animateFloatAsState(
                            targetValue = if (popoverOpen) 180f else 0f,
                            animationSpec = FolioMotion.pressSpring(),
                            label = "noticeTabChevron_${tab.name}",
                        )
                        val inkColor by animateColorAsState(
                            targetValue = if (selected) tokens.canvas else tokens.inkSecondary,
                            animationSpec = tween(FolioMotion.DurationColor, easing = FolioEaseOut),
                            label = "noticeTabInk_${tab.name}",
                        )
                        val label = primaryTabLabel(
                            tab = tab,
                            commentSub = commentSubCategory,
                            mentionSub = mentionSubCategory,
                        )
                        val unreadCount = unreadCountForPrimaryTab(
                            tab = tab,
                            unread = unreadSummary,
                            enabledBadgeCategories = enabledBadgeCategories,
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .onGloballyPositioned { coords ->
                                    if (hasSubFilter(tab)) {
                                        onTabCenterXChanged(tab, coords.positionInRoot().x + coords.size.width / 2f)
                                    }
                                }
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onPrimaryTabClick(tab) },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = inkColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (showSubChevron) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "切换子筛选",
                                        tint = inkColor.copy(alpha = 0.82f),
                                        modifier = Modifier
                                            .size(14.dp)
                                            .graphicsLayer { rotationZ = chevronRotation },
                                    )
                                }
                                NoticeUnreadBadge(
                                    count = unreadCount,
                                    style = unreadBadgeStyle,
                                )
                            }
                        }
                    }
                }
            }
        }
        FolioHairlineDivider()
    }
}

@Composable
fun NoticeUnreadBadge(
    count: Int,
    style: UnreadBadgeStyle,
    modifier: Modifier = Modifier,
) {
    if (count <= 0 || style == UnreadBadgeStyle.HIDDEN) return
    val tokens = FolioDesign.tokens
    if (style == UnreadBadgeStyle.DOT_ONLY) {
        Box(
            modifier = modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(tokens.semanticRed),
        )
    } else {
        Box(
            modifier = modifier
                .widthIn(min = 16.dp)
                .height(16.dp)
                .clip(CircleShape)
                .background(tokens.semanticRed)
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (count > 99) "99+" else count.toString(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageCenterContent(
    selectedCategory: MessageCategory,
    feed: MessageNoticeFeedUiState,
    listState: LazyListState,
    bottomInsetExtra: Dp,
    requiresLogin: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoginClick: () -> Unit,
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas),
    ) {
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
                indicator = {
                    PullToRefreshDefaults.Indicator(
                        state = pullRefreshState,
                        isRefreshing = feed.isRefreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = topInsetExtra),
                    )
                },
            ) {
                val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.canvas),
                    contentPadding = PaddingValues(
                        top = topInsetExtra,
                        bottom = bottomInsetExtra + navBarBottom,
                    ),
                ) {
                    items(
                        items = feed.items,
                        key = { it.id },
                        contentType = { it.category },
                    ) { item ->
                        when (item.category) {
                            MessageCategory.LIKES -> CompactLikeNoticeRow(
                                item = item,
                                onOpenTarget = { onNoticeOpenTarget(item) },
                                onUserClick = onUserClick,
                                onMediaClick = onMediaClick,
                            )

                            MessageCategory.NEW_FOLLOWERS -> CompactFollowerNoticeRow(
                                item = item,
                                onToggleFollow = { onToggleFollowNoticeUser(item) },
                                onUserClick = onUserClick,
                            )

                            else -> CommentOrMentionNoticeRow(
                                item = item,
                                onOpenTarget = { onNoticeOpenTarget(item) },
                                onReply = { onReplyNotice(item) },
                                onUserClick = onUserClick,
                                onMentionClick = onMentionClick,
                                onTopicClick = onTopicClick,
                                onLinkClick = onLinkClick,
                                onMediaClick = onMediaClick,
                            )
                        }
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
private fun CommentOrMentionNoticeRow(
    item: MessageNoticeItem,
    onOpenTarget: () -> Unit,
    onReply: () -> Unit,
    onUserClick: (WeiboUser) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit,
) {
    val tokens = FolioDesign.tokens
    val timeText = WeiboTimeFormatter.displayTime(item.createdAtEpochMs, item.createdAt)
    val actionLabel = resolveNoticeActionLabel(item)
    val subtitle = if (timeText.isNotBlank()) "$actionLabel · $timeText" else actionLabel
    val canReply = (
        item.category == MessageCategory.RECEIVED_COMMENT ||
            item.category == MessageCategory.AT_COMMENT
        ) && (item.targetStatus?.mid ?: item.targetMid).isNullOrBlank().not()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas)
            .clickable(onClick = onOpenTarget),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NoticeAvatar(
                    user = item.user,
                    size = 40.dp,
                    modifier = Modifier.clickable { onUserClick(item.user) },
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onUserClick(item.user) },
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = item.user.screenName,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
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
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = tokens.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (canReply) {
                    Row(
                        modifier = Modifier
                            .height(30.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                            .border(0.75.dp, tokens.hairline, CircleShape)
                            .clickable(onClick = onReply)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = "回复",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "回复",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = tokens.inkPrimary,
                        )
                    }
                }
            }

            if (item.textPlain.isNotBlank()) {
                WeiboRichText(
                    text = item.textPlain,
                    links = item.links,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 21.5.sp,
                    ),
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.5.dp)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(tokens.hairlineStrong),
                    )
                    Text(
                        text = item.replySnippet,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                        ),
                        color = tokens.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(vertical = 1.dp),
                    )
                }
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
private fun CompactLikeNoticeRow(
    item: MessageNoticeItem,
    onOpenTarget: () -> Unit,
    onUserClick: (WeiboUser) -> Unit,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit,
) {
    val tokens = FolioDesign.tokens
    val timeText = WeiboTimeFormatter.displayTime(item.createdAtEpochMs, item.createdAt)
    val actionLabel = resolveNoticeActionLabel(item)
    val snippet = item.replySnippet
        .ifBlank { item.targetStatus?.textPlain.orEmpty() }
        .ifBlank { item.textPlain }
    val targetMedia = item.targetStatus?.let { st ->
        st.mediaItems.ifEmpty { st.retweetedStatus?.mediaItems.orEmpty() }
    }.orEmpty()
    val thumb = targetMedia.firstOrNull()?.thumbnailUrl

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas)
            .clickable(onClick = onOpenTarget),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable { onUserClick(item.user) },
            ) {
                NoticeAvatar(
                    user = item.user,
                    size = 40.dp,
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                        .border(2.dp, tokens.canvas, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(9.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Text(
                        text = item.user.screenName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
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
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                        color = tokens.inkSecondary,
                        maxLines = 1,
                    )
                }
                if (snippet.isNotBlank()) {
                    Text(
                        text = snippet,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            lineHeight = 16.5.sp,
                        ),
                        color = tokens.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (timeText.isNotBlank()) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum",
                        ),
                        color = tokens.inkSecondary.copy(alpha = 0.78f),
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
            }

            if (!thumb.isNullOrBlank()) {
                AsyncImage(
                    model = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tokens.surfacePressed)
                        .border(0.75.dp, tokens.hairline, RoundedCornerShape(10.dp))
                        .clickable { onMediaClick(targetMedia, 0) },
                )
            }
        }
        FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
    }
}

@Composable
private fun CompactFollowerNoticeRow(
    item: MessageNoticeItem,
    onToggleFollow: () -> Unit,
    onUserClick: (WeiboUser) -> Unit,
) {
    val tokens = FolioDesign.tokens
    val bio = item.user.description.ifBlank { item.textPlain.ifBlank { "关注了你" } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas)
            .clickable { onUserClick(item.user) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NoticeAvatar(
                user = item.user,
                size = 44.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = item.user.screenName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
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
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text(
                    text = bio,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = tokens.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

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
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
                    .size(44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(tokens.surfacePressed)
                    .border(0.75.dp, tokens.hairline, RoundedCornerShape(9.dp))
                    .then(
                        if (targetMedia.isNotEmpty()) {
                            Modifier.clickable { onOpenThumbnail(targetMedia) }
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "@${status.user.screenName}",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = tokens.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = status.textPlain.ifBlank { "查看原微博内容" },
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.5.sp,
                ),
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
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    Box(
        modifier = modifier
            .size(size)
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
