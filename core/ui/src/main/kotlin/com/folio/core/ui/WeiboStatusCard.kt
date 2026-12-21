package com.folio.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.BitmapImage
import coil3.compose.AsyncImage
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.network.WeiboUser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeiboStatusCard(
    status: WeiboStatus,
    pauseImageLoading: Boolean = false,
    isSelected: Boolean = false,
    showFastRepost: Boolean = false,
    onCardClick: (WeiboStatus) -> Unit = {},
    onEditedBadgeClick: (WeiboStatus) -> Unit = {},
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit = { _, _ -> },
    onArticleClick: (WeiboStatus) -> Unit = {},
    onRetweetClick: (WeiboStatus) -> Unit = {},
    onLikeClick: (WeiboStatus) -> Unit = {},
    onFavoriteClick: (WeiboStatus) -> Unit = {},
    onFastRepostClick: (WeiboStatus) -> Unit = {},
    onRepostClick: ((WeiboStatus) -> Unit)? = null,
    onCommentClick: ((WeiboStatus) -> Unit)? = null,
    onBlockUser: (WeiboStatus) -> Unit = {},
    onBlockSource: (WeiboStatus) -> Unit = {},
    onCopyText: (WeiboStatus) -> Unit = {},
    onQuickKeywordBlock: (WeiboStatus) -> Unit = {},
    onUserClick: ((WeiboUser) -> Unit)? = null,
    onMentionClick: ((String) -> Unit)? = null,
    onTopicClick: ((String) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val reading = FolioDesign.readingStyle
    val onShowHint = LocalOnShowToast.current
    val bodyTextStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = reading.statusFontSizeSp.sp,
        lineHeight = (reading.statusFontSizeSp * reading.lineHeightMultiplier).sp,
    )
    var menuSheetOpen by remember { mutableStateOf(false) }

    val displayCreatedAt = remember(status.createdAtEpochMs, status.createdAt, reading.exactTimeFormat) {
        WeiboTimeFormatter.displayTime(
            epochMillis = status.createdAtEpochMs,
            fallback = status.createdAt,
            exactFormat = reading.exactTimeFormat,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(if (isSelected) tokens.surface.copy(alpha = 0.65f) else tokens.canvas)
            .drawBehind {
                if (isSelected) {
                    drawRect(
                        color = tokens.accent,
                        topLeft = Offset.Zero,
                        size = Size(3.dp.toPx(), size.height),
                    )
                }
            }
            .combinedClickable(
                onClick = { onCardClick(status) },
                onLongClick = { menuSheetOpen = true },
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = tokens.gutter,
                    end = tokens.gutter,
                    top = 14.dp,
                    bottom = 10.dp,
                ),
        ) {
            // Optional restrained visibility / pinned indicator line above header
            val visibilityStrip = when {
                status.visibleType == 1 -> Icons.Rounded.Lock to "仅自己可见"
                status.visibleType == 6 -> Icons.Rounded.Lock to "好友圈可见"
                status.visibleType == 10 -> Icons.Rounded.Lock to "粉丝可见"
                status.isTop -> Icons.Rounded.PushPin to "置顶"
                else -> null
            }
            if (visibilityStrip != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(bottom = 7.dp),
                ) {
                    Icon(
                        imageVector = visibilityStrip.first,
                        contentDescription = null,
                        tint = tokens.inkSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = visibilityStrip.second,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.inkSecondary,
                    )
                }
            }

            // Header:
            // [Avatar(clickable)] [Author Name(clickable) + Verified? / Timestamp below ID] <blank space -> card click> [...]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarImage(
                    url = status.user.avatarUrl,
                    fallbackName = status.user.screenName,
                    pauseImageLoading = pauseImageLoading,
                    modifier = if (onUserClick != null) {
                        Modifier.clickable { onUserClick(status.user) }
                    } else {
                        Modifier
                    },
                )

                Spacer(modifier = Modifier.width(11.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = if (onUserClick != null) {
                            Modifier.clickable { onUserClick(status.user) }
                        } else {
                            Modifier
                        },
                    ) {
                        Text(
                            text = status.user.screenName,
                            style = MaterialTheme.typography.titleSmall,
                            color = tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (status.user.verified) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "认证用户",
                                tint = tokens.searchBlue,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    if (displayCreatedAt.isNotBlank()) {
                        Text(
                            text = displayCreatedAt,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = tokens.inkSecondary,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { menuSheetOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "更多操作",
                        tint = tokens.inkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // Primary body text (user-configurable px size, tightened line height)
            if (status.textPlain.isNotBlank()) {
                var bodyOverflowed by remember(status.mid, status.textPlain) { mutableStateOf(false) }
                val cardText = if (status.isLongText) {
                    trimForLongTextSuffix(status.textPlain)
                } else {
                    status.textPlain
                }
                WeiboRichText(
                    text = cardText,
                    links = status.links,
                    style = bodyTextStyle,
                    color = tokens.inkPrimary,
                    trailingSuffix = if (status.isLongText) "...全文" else null,
                    maxLines = 7,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { bodyOverflowed = it.hasVisualOverflow },
                    onLinkClick = onLinkClick,
                    onImageLinkClick = { media -> onMediaClick(listOf(media), 0) },
                    onImageLinksClick = { list -> onMediaClick(list, 0) },
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                    modifier = Modifier.padding(bottom = if (bodyOverflowed) 4.dp else 10.dp),
                )
                if (bodyOverflowed) {
                    Text(
                        text = "...全文",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = tokens.searchBlue,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }
            }

            // Long article card preview (clean flat well)
            if (status.isLongArticle) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .folioRecessedWell(
                            shape = RoundedCornerShape(14.dp),
                        )
                        .clickable { onArticleClick(status) }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Article,
                        contentDescription = null,
                        tint = tokens.inkSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = status.articleTitle ?: "头条长文章",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Media grid (zero text badges overlaid on images; >9 images expand button below grid)
            if (status.mediaItems.isNotEmpty()) {
                StatusMediaSection(
                    statusKey = status.mid,
                    items = status.mediaItems,
                    totalPicCount = status.totalPicCount,
                    pauseImageLoading = pauseImageLoading,
                    onMediaClick = onMediaClick,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }

            // Retweeted block (flat surface without left bar/shadow, same font size as main post)
            status.retweetedStatus?.let { rt ->
                RetweetSection(
                    retweet = rt,
                    bodyTextStyle = bodyTextStyle,
                    pauseImageLoading = pauseImageLoading,
                    onEditedBadgeClick = onEditedBadgeClick,
                    onRetweetClick = onRetweetClick,
                    onMediaClick = onMediaClick,
                    onUserClick = onUserClick,
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                    onLinkClick = onLinkClick,
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }

            // Bottom Action Row:
            // Right-aligned only: ([FastRepost] -> Repost -> Comment -> Like), scaled to 80%
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp),
                ) {
                    if (showFastRepost) {
                        ActionCounter(
                            icon = Icons.Rounded.Bolt,
                            count = 0,
                            fallbackLabel = "快转",
                            highlighted = false,
                            onClick = {
                                haptics.confirm()
                                onFastRepostClick(status)
                            },
                        )
                    }
                    ActionCounter(
                        icon = Icons.Outlined.Repeat,
                        count = status.repostsCount,
                        fallbackLabel = "转发",
                        highlighted = false,
                        onClick = { (onRepostClick ?: onCardClick)(status) },
                    )
                    ActionCounter(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        count = status.commentsCount,
                        fallbackLabel = "评论",
                        highlighted = false,
                        onClick = { (onCommentClick ?: onCardClick)(status) },
                    )
                    ActionCounter(
                        icon = if (status.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                        count = status.attitudesCount,
                        fallbackLabel = "赞",
                        highlighted = status.liked,
                        onClick = {
                            if (reading.longPressLikeEnabled) {
                                onShowHint("已开启防误触，请长按点赞")
                            } else {
                                haptics.like()
                                onLikeClick(status)
                            }
                        },
                        onLongClick = if (reading.longPressLikeEnabled) {
                            {
                                haptics.like()
                                onLikeClick(status)
                            }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        if (reading.showStatusDividers) {
            FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
        }
    }

    // iOS-style grouped Action Sheet (`UI_DESIGN_SYSTEM.md` §4.2)
    if (menuSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { menuSheetOpen = false },
            sheetState = sheetState,
            containerColor = tokens.canvas,
            scrimColor = tokens.scrim,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = { FolioSheetHandle() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = tokens.gutter)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FolioGroupedCard {
                    FolioGroupedRow(
                        title = if (status.favorited) "取消收藏" else "收藏微博",
                        leadingIcon = if (status.favorited) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        showChevron = false,
                        onClick = {
                            menuSheetOpen = false
                            haptics.confirm()
                            onFavoriteClick(status)
                        },
                    )
                    FolioGroupedRow(
                        title = "复制正文",
                        leadingIcon = Icons.Rounded.ContentCopy,
                        showChevron = false,
                        onClick = {
                            menuSheetOpen = false
                            onCopyText(status)
                        },
                    )
                    FolioGroupedRow(
                        title = "添加关键词屏蔽",
                        leadingIcon = Icons.Rounded.FilterAlt,
                        showChevron = false,
                        onClick = {
                            menuSheetOpen = false
                            onQuickKeywordBlock(status)
                        },
                    )
                    if (status.source.isNotBlank()) {
                        FolioGroupedRow(
                            title = "屏蔽来源「${status.source}」",
                            leadingIcon = Icons.Rounded.Block,
                            destructive = true,
                            showChevron = false,
                            onClick = {
                                menuSheetOpen = false
                                haptics.reject()
                                onBlockSource(status)
                            },
                        )
                    }
                    FolioGroupedRow(
                        title = "屏蔽 @${status.user.screenName}",
                        leadingIcon = Icons.Rounded.Block,
                        destructive = true,
                        showChevron = false,
                        showDivider = false,
                        onClick = {
                            menuSheetOpen = false
                            haptics.reject()
                            onBlockUser(status)
                        },
                    )
                }

                // Independent Cancel pill button (48dp height, 14dp radius)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .folioRaisedSurface(
                            shape = RoundedCornerShape(14.dp),
                            backgroundColor = tokens.surface,
                            borderColor = tokens.hairline,
                            elevation = 1.dp,
                        )
                        .clickable { menuSheetOpen = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "取消",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.inkPrimary,
                    )
                }
            }
        }
    }
}

@Composable
private fun RetweetSection(
    retweet: WeiboStatus,
    bodyTextStyle: androidx.compose.ui.text.TextStyle,
    pauseImageLoading: Boolean,
    onEditedBadgeClick: (WeiboStatus) -> Unit,
    onRetweetClick: (WeiboStatus) -> Unit,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit,
    onUserClick: ((WeiboUser) -> Unit)? = null,
    onMentionClick: ((String) -> Unit)? = null,
    onTopicClick: ((String) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val reading = FolioDesign.readingStyle
    val rtTime = remember(retweet.createdAtEpochMs, retweet.createdAt, reading.exactTimeFormat) {
        WeiboTimeFormatter.displayTime(
            epochMillis = retweet.createdAtEpochMs,
            fallback = retweet.createdAt,
            exactFormat = reading.exactTimeFormat,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .folioRecessedWell(
                shape = RoundedCornerShape(14.dp),
                backgroundColor = tokens.surface,
            )
            .clickable { onRetweetClick(retweet) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Text(
                    text = "@${retweet.user.screenName}",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onUserClick != null) {
                        Modifier.clickable { onUserClick(retweet.user) }
                    } else {
                        Modifier
                    },
                )
                if (retweet.isEdited) {
                    Text(
                        text = "已编辑",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.inkSecondary,
                        modifier = Modifier.clickable { onEditedBadgeClick(retweet) },
                    )
                }
            }
            if (rtTime.isNotBlank()) {
                Text(
                    text = rtTime,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.inkSecondary,
                )
            }
        }
        if (retweet.textPlain.isNotBlank()) {
            val rtText = if (retweet.isLongText) {
                trimForLongTextSuffix(retweet.textPlain)
            } else {
                retweet.textPlain
            }
            WeiboRichText(
                text = rtText,
                links = retweet.links,
                style = bodyTextStyle,
                color = tokens.inkSecondary,
                trailingSuffix = if (retweet.isLongText) "...全文" else null,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                onLinkClick = onLinkClick,
                onImageLinkClick = { media -> onMediaClick(listOf(media), 0) },
                onImageLinksClick = { list -> onMediaClick(list, 0) },
                onMentionClick = onMentionClick,
                onTopicClick = onTopicClick,
            )
        }
        if (retweet.mediaItems.isNotEmpty()) {
            StatusMediaSection(
                statusKey = "rt_${retweet.mid}",
                items = retweet.mediaItems,
                totalPicCount = retweet.totalPicCount,
                pauseImageLoading = pauseImageLoading,
                onMediaClick = onMediaClick,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
fun StatusMediaSection(
    statusKey: String,
    items: List<WeiboMediaItem>,
    totalPicCount: Int = items.size,
    pauseImageLoading: Boolean = false,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val effectiveTotal = maxOf(totalPicCount, items.size)
    val hasMoreThanNine = effectiveTotal > 9
    var expandedAll by remember(statusKey) { mutableStateOf(false) }
    val visibleItems = if (expandedAll && items.size > 9) items else items.take(9)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (visibleItems.size == 1 && !hasMoreThanNine) {
            SingleMediaPreview(
                item = visibleItems.first(),
                pauseImageLoading = pauseImageLoading,
                onClick = { onMediaClick(items, 0) },
            )
        } else {
            val columns = if (visibleItems.size == 2 || visibleItems.size == 4) 2 else 3
            val rows = visibleItems.chunked(columns)
            val reading = FolioDesign.readingStyle
            val gridCorner = reading.gridImageCornerDp
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEachIndexed { rowIdx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            val globalIdx = rowIdx * columns + colIdx
                            MediaTile(
                                item = item,
                                pauseImageLoading = pauseImageLoading,
                                onClick = { onMediaClick(items, globalIdx) },
                                cornerRadius = gridCorner,
                                imageUrl = item.feedPreviewUrl(reading.imageQualityTier, isSingle = false),
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Below-grid expand pill & tabular count when >9 images (never overlay text on images)
        if (hasMoreThanNine) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FolioTactilePillButton(
                    text = if (expandedAll) "收起" else "展开",
                    onClick = {
                        if (items.size > 9) {
                            expandedAll = !expandedAll
                        } else {
                            onMediaClick(items, 0)
                        }
                    },
                    height = 32.dp,
                )
                Text(
                    text = "${visibleItems.size} / $effectiveTotal",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.inkSecondary,
                )
            }
        }
    }
}

/**
 * Single image / video preview preserving aspect ratio:
 * - Zero grey left/right margins (left-aligned when portrait/narrow, cropped cleanly when landscape)
 * - Tall portrait images capped at <= half previous max height (0.75x width / 29% screen height)
 * - Keeps `SingleImagePreviewSpecTest` green.
 */
@Composable
private fun SingleMediaPreview(
    item: WeiboMediaItem,
    pauseImageLoading: Boolean,
    onClick: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val containerWidth = maxWidth
        val screenHeight = LocalConfiguration.current.screenHeightDp.dp
        val maxPreviewHeight = minOf(
            containerWidth * MAX_SINGLE_IMAGE_HEIGHT_RATIO,
            screenHeight * 0.29f,
        ).coerceAtLeast(110.dp)
        val effectiveMaxRatio = (maxPreviewHeight / containerWidth)
            .coerceAtMost(MAX_SINGLE_IMAGE_HEIGHT_RATIO)
            .coerceAtLeast(0.1f)

        val reading = FolioDesign.readingStyle
        val previewUrl = item.feedPreviewUrl(reading.imageQualityTier, isSingle = true)
        var measuredSize by remember(item.id, previewUrl) {
            mutableStateOf<Pair<Int, Int>?>(null)
        }
        val effectiveW = if (item.width > 0) item.width else measuredSize?.first ?: 0
        val effectiveH = if (item.height > 0) item.height else measuredSize?.second ?: 0

        val singleCorner = reading.singleImageCornerDp
        if (effectiveW > 0 && effectiveH > 0 && effectiveW < effectiveH) {
            val ratio = effectiveW.toFloat() / effectiveH.toFloat()
            val targetHeight = minOf(containerWidth / ratio, maxPreviewHeight)
            val targetWidth = if (item.type == WeiboMediaType.VIDEO) {
                (targetHeight * ratio).coerceIn(110.dp, containerWidth)
            } else {
                (targetHeight * ratio).coerceIn(minOf(containerWidth * 0.52f, containerWidth), containerWidth)
            }
            MediaTile(
                item = item,
                pauseImageLoading = pauseImageLoading,
                onClick = onClick,
                cornerRadius = singleCorner,
                modifier = Modifier
                    .width(targetWidth)
                    .height(targetHeight),
                imageUrl = previewUrl,
                contentScale = ContentScale.Crop,
                imageAlignment = if (item.type == WeiboMediaType.VIDEO) Alignment.Center else Alignment.TopCenter,
                onIntrinsicSize = { w, h -> measuredSize = w to h },
            )
        } else {
            val spec = singleImagePreviewSpec(
                imageWidth = effectiveW,
                imageHeight = effectiveH,
                maxHeightRatio = effectiveMaxRatio,
            )
            val targetHeight = (containerWidth * spec.heightRatio).coerceAtMost(maxPreviewHeight)
            MediaTile(
                item = item,
                pauseImageLoading = pauseImageLoading,
                onClick = onClick,
                cornerRadius = singleCorner,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(targetHeight),
                imageUrl = previewUrl,
                contentScale = ContentScale.Crop,
                imageAlignment = if (spec.cropped && spec.portrait) Alignment.TopCenter else Alignment.Center,
                onIntrinsicSize = { w, h -> measuredSize = w to h },
            )
        }
    }
}

internal data class SingleImagePreviewSpec(
    val heightRatio: Float,
    val cropped: Boolean,
    val portrait: Boolean,
)

internal fun singleImagePreviewSpec(
    imageWidth: Int,
    imageHeight: Int,
    maxHeightRatio: Float,
): SingleImagePreviewSpec {
    if (imageWidth <= 0 || imageHeight <= 0) {
        return SingleImagePreviewSpec(heightRatio = 0.66f, cropped = false, portrait = false)
    }
    val widthHeightRatio = imageWidth.toFloat() / imageHeight.toFloat()
    return if (widthHeightRatio >= 1f) {
        val heightRatio = 1f / widthHeightRatio
        SingleImagePreviewSpec(
            heightRatio = heightRatio.coerceAtLeast(MIN_LANDSCAPE_HEIGHT_RATIO),
            cropped = heightRatio < MIN_LANDSCAPE_HEIGHT_RATIO,
            portrait = false,
        )
    } else {
        val heightRatio = 1f / widthHeightRatio
        SingleImagePreviewSpec(
            heightRatio = heightRatio.coerceAtMost(maxHeightRatio),
            cropped = heightRatio > maxHeightRatio,
            portrait = true,
        )
    }
}

private const val MAX_SINGLE_IMAGE_HEIGHT_RATIO = 0.75f
private const val MIN_LANDSCAPE_HEIGHT_RATIO = 1f / 2.4f

private val WeiboMediaItem.singlePreviewUrl: String
    get() = when (type) {
        WeiboMediaType.IMAGE -> largeUrl.ifBlank { thumbnailUrl }
        else -> thumbnailUrl
    }

@Composable
private fun MediaTile(
    item: WeiboMediaItem,
    pauseImageLoading: Boolean,
    onClick: () -> Unit,
    cornerRadius: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    imageUrl: String = item.thumbnailUrl,
    contentScale: ContentScale = ContentScale.Crop,
    imageAlignment: Alignment = Alignment.Center,
    onIntrinsicSize: ((Int, Int) -> Unit)? = null,
) {
    val tokens = FolioDesign.tokens
    val transitionRegistry = LocalMediaTransitionRegistry.current
    val transitionKey = mediaTransitionKey(item.id, item.thumbnailUrl)
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .folioMediaTransitionAnchor(
                key = transitionKey,
                cornerRadiusDp = cornerRadius,
            )
            .clip(shape)
            .background(tokens.surface)
            .border(width = 0.75.dp, color = tokens.hairline, shape = shape)
            .clickable(onClick = onClick),
    ) {
        if (!pauseImageLoading) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = contentScale,
                alignment = imageAlignment,
                onSuccess = { state ->
                    val bmp = (state.result.image as? BitmapImage)?.bitmap
                    transitionRegistry?.recordPreviewBitmap(transitionKey, bmp)
                    val s = state.painter.intrinsicSize
                    if (s.isSpecified && s.width > 0f && s.height > 0f) {
                        transitionRegistry?.recordAspectRatio(transitionKey, s.width / s.height)
                        onIntrinsicSize?.invoke(s.width.toInt(), s.height.toInt())
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Pure non-text play glyph for video affordance (zero text/number overlays on images)
        if (item.type == WeiboMediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "播放视频",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun AvatarImage(
    url: String,
    fallbackName: String,
    pauseImageLoading: Boolean,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val avatarShape = RoundedCornerShape(percent = FolioDesign.readingStyle.avatarCornerPercent)
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(avatarShape)
            .background(tokens.surface)
            .border(0.75.dp, tokens.hairline, avatarShape),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNotBlank() && !pauseImageLoading) {
            AsyncImage(
                model = url,
                contentDescription = fallbackName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = fallbackName.take(1).ifBlank { "微" },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary,
            )
        }
    }
}

@Composable
private fun ActionCounter(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    count: Int,
    fallbackLabel: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val tint = if (highlighted) tokens.semanticRed else tokens.inkSecondary
    Row(
        modifier = modifier
            .clip(CircleShape)
            .then(
                if (onLongClick != null) {
                    Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
                } else {
                    Modifier.clickable(onClick = onClick)
                },
            )
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = fallbackLabel,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = if (count > 0) formatCompactCount(count) else fallbackLabel,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

private fun trimForLongTextSuffix(raw: String): String {
    var trimmed = raw.trimEnd()
    if (trimmed.endsWith("展开")) {
        trimmed = trimmed.removeSuffix("展开").trimEnd()
    } else if (trimmed.endsWith("全文")) {
        trimmed = trimmed.removeSuffix("全文").trimEnd()
    }
    return trimmed.trimEnd('.', '…', ' ', '\t', '\u2026').trimEnd()
}

private fun formatPlainRegion(region: String?): String? {
    val clean = region
        ?.trim()
        ?.removePrefix("发布于")
        ?.removePrefix("来自")
        ?.trim()
    return clean?.takeIf { it.isNotEmpty() }
}

private fun formatCompactCount(count: Int): String {
    return when {
        count >= 10000 -> "%.1f万".format(count / 10000.0)
        else -> count.toString()
    }
}
