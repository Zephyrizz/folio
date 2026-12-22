package com.folio.feature.timeline.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.BitmapImage
import coil3.compose.AsyncImage
import com.folio.core.network.StatusDetailTab
import com.folio.core.network.WeiboComment
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.network.WeiboUser
import com.folio.core.ui.FolioAuthorBadgePill
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.LocalMediaTransitionRegistry
import com.folio.core.ui.StatusMediaSection
import com.folio.core.ui.WeiboRichText
import com.folio.core.ui.rememberFolioHaptics
import com.folio.core.ui.folioHorizontalTabSwipe
import com.folio.core.ui.folioMediaTransitionAnchor
import com.folio.core.ui.folioRecessedWell
import com.folio.core.ui.mediaTransitionKey

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StatusDetailScreen(
    controller: StatusDetailController,
    currentAccountUid: String?,
    showFastRepost: Boolean,
    detailSwipeTabsEnabled: Boolean = true,
    isEmbeddedPane: Boolean,
    snackbarHostState: SnackbarHostState? = null,
    onBack: () -> Unit,
    onOpenMedia: (List<WeiboMediaItem>, Int) -> Unit,
    onOpenArticle: (WeiboStatus) -> Unit,
    onOpenRetweet: (WeiboStatus) -> Unit,
    onToggleLike: (WeiboStatus) -> Unit,
    onToggleFavorite: (WeiboStatus) -> Unit,
    onCopyText: (String) -> Unit,
    onSearchKeyword: (String) -> Unit,
    onBlockUser: (WeiboStatus) -> Unit,
    onBlockSource: (WeiboStatus) -> Unit,
    onQuickKeywordBlock: (WeiboStatus) -> Unit,
    onOpenFullCommentComposer: (WeiboStatus, WeiboComment?, String) -> Unit = { _, _, _ -> },
    onOpenFullRepostComposer: (WeiboStatus, String) -> Unit = { _, _ -> },
    onOpenUserProfile: (WeiboUser) -> Unit = {},
    onOpenMention: (String) -> Unit = {},
    onOpenTopic: (String) -> Unit = {},
    onOpenLink: ((String) -> Unit)? = null,
    onToast: (String) -> Unit,
    subCommentGalleryContent: @Composable (List<WeiboMediaItem>, Int, () -> Unit) -> Unit = { _, _, _ -> },
) {
    val state by controller.uiState.collectAsStateWithLifecycle()
    val status = state.status
    val context = LocalContext.current
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val reading = FolioDesign.readingStyle
    val bodyTextStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = reading.statusFontSizeSp.sp,
        lineHeight = (reading.statusFontSizeSp * reading.lineHeightMultiplier).sp,
    )
    val detailAvatarShape = RoundedCornerShape(percent = reading.avatarCornerPercent)
    val isOwnPost = currentAccountUid != null && currentAccountUid == status.user.uid
    var moreExpanded by remember { mutableStateOf(false) }
    var activeCommentMenuTarget by remember { mutableStateOf<WeiboComment?>(null) }
    val listState = rememberLazyListState()

    val anchorId = state.anchorCommentId
    val anchorRootId = state.anchorRootCommentId
    val anchorKey = if (!anchorId.isNullOrBlank() || !anchorRootId.isNullOrBlank()) {
        "$anchorId:$anchorRootId"
    } else {
        null
    }
    var lastScrolledAnchorKey by remember(status.mid) { mutableStateOf<String?>(null) }
    var triggeredFlashKey by remember(status.mid) { mutableStateOf<String?>(null) }
    var activeFlashTrigger by remember(status.mid) { mutableStateOf<String?>(null) }
    var pageEntered by remember(status.mid) { mutableStateOf(false) }
    val anchorHighlightAlpha = remember(status.mid) { Animatable(0f) }
    LaunchedEffect(status.mid) {
        delay(280L)
        pageEntered = true
    }
    LaunchedEffect(anchorKey, state.comments, state.commentsLoading, state.selectedTab, pageEntered, state.activeSubCommentRoot) {
        if (anchorKey != null && state.selectedTab == StatusDetailTab.COMMENTS) {
            val matchIdx = state.comments.indexOfFirst { c ->
                matchesAnchoredComment(c, anchorId, anchorRootId)
            }
            if (matchIdx >= 0) {
                if (lastScrolledAnchorKey != anchorKey) {
                    lastScrolledAnchorKey = anchorKey
                    // Header (1) + TabRow (1) + SortBar (1) = 3 items before comment list
                    listState.animateScrollToItem(3 + matchIdx)
                }
                val matchedComment = state.comments[matchIdx]
                val isTopLevelTarget = (anchorRootId.isNullOrBlank() || anchorRootId == anchorId) &&
                    (matchedComment.id == anchorId || matchedComment.mid == anchorId)
                if (pageEntered &&
                    !state.commentsLoading &&
                    state.activeSubCommentRoot == null &&
                    isTopLevelTarget &&
                    triggeredFlashKey != anchorKey
                ) {
                    triggeredFlashKey = anchorKey
                    activeFlashTrigger = anchorKey
                }
            }
        }
    }
    LaunchedEffect(activeFlashTrigger) {
        if (activeFlashTrigger == null) return@LaunchedEffect
        try {
            delay(120L)
            anchorHighlightAlpha.snapTo(0f)
            anchorHighlightAlpha.animateTo(1f, tween(durationMillis = 160, easing = FolioEaseOut))
            delay(320L)
            anchorHighlightAlpha.animateTo(0f, tween(durationMillis = 720, easing = FolioEaseOut))
        } finally {
            if (anchorHighlightAlpha.value > 0f) {
                anchorHighlightAlpha.snapTo(0f)
            }
        }
    }

    LaunchedEffect(
        listState,
        state.selectedTab,
        state.comments.size,
        state.commentsHasMore,
        state.commentsLoading,
        state.commentsLoadingMore,
        state.commentsLoadMoreError,
        state.reposts.size,
        state.repostsHasMore,
        state.repostsLoading,
        state.repostsLoadingMore,
        state.repostsLoadMoreError,
        state.likesUsers.size,
        state.likesHasMore,
        state.likesLoading,
        state.likesLoadingMore,
        state.likesLoadMoreError,
    ) {
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to layoutInfo.totalItemsCount
        }
            .distinctUntilChanged()
            .filter { (lastVisible, total) -> total > 0 && lastVisible >= total - 3 }
            .collect {
                when (state.selectedTab) {
                    StatusDetailTab.COMMENTS -> {
                        if (state.commentsHasMore &&
                            !state.commentsLoading &&
                            !state.commentsLoadingMore &&
                            state.commentsLoadMoreError == null
                        ) {
                            controller.loadComments(reset = false)
                        }
                    }
                    StatusDetailTab.REPOSTS -> {
                        if (state.repostsHasMore &&
                            !state.repostsLoading &&
                            !state.repostsLoadingMore &&
                            state.repostsLoadMoreError == null
                        ) {
                            controller.loadReposts(reset = false)
                        }
                    }
                    StatusDetailTab.LIKES -> {
                        if (state.likesHasMore &&
                            !state.likesLoading &&
                            !state.likesLoadingMore &&
                            state.likesLoadMoreError == null
                        ) {
                            controller.loadLikes(reset = false)
                        }
                    }
                }
            }
    }

    Scaffold(
        containerColor = tokens.canvas,
        snackbarHost = {
            if (!isEmbeddedPane && snackbarHostState != null) {
                SnackbarHost(hostState = snackbarHostState)
            }
        },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = tokens.canvas,
                    scrolledContainerColor = tokens.canvas,
                    titleContentColor = tokens.inkPrimary,
                    navigationIconContentColor = tokens.inkPrimary,
                    actionIconContentColor = tokens.inkSecondary,
                ),
                navigationIcon = {
                    if (!isEmbeddedPane) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                        }
                    }
                },
                title = {
                    Text(
                        text = "正文",
                        style = MaterialTheme.typography.titleMedium,
                        color = tokens.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            val shareUrl = "https://weibo.com/${status.user.uid}/${status.mblogid ?: status.mid}"
                            val shareText = "@${status.user.screenName}：${status.textPlain.take(120)}\n$shareUrl"
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "分享微博"))
                        },
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "分享微博")
                    }
                    Box {
                        IconButton(onClick = { moreExpanded = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "更多操作")
                        }
                        DropdownMenu(
                            expanded = moreExpanded,
                            onDismissRequest = { moreExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(if (status.favorited) "取消收藏" else "收藏微博") },
                                onClick = {
                                    moreExpanded = false
                                    onToggleFavorite(status)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("刷新正文") },
                                onClick = {
                                    moreExpanded = false
                                    controller.refreshAll()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("大爆炸分词选字") },
                                onClick = {
                                    moreExpanded = false
                                    controller.openBigBang()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("多语言翻译") },
                                onClick = {
                                    moreExpanded = false
                                    controller.openTranslate()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (state.longImageGenerating) "正在生成长图..." else "生成长图分享卡片") },
                                enabled = !state.longImageGenerating,
                                onClick = {
                                    moreExpanded = false
                                    controller.generateLongImageCard()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("复制完整正文") },
                                onClick = {
                                    moreExpanded = false
                                    onCopyText(status.textPlain)
                                },
                            )
                            if (status.isEdited) {
                                DropdownMenuItem(
                                    text = { Text("查看编辑历史对照") },
                                    onClick = {
                                        moreExpanded = false
                                        controller.openEditHistory()
                                    },
                                )
                            }
                            HorizontalDivider()
                            if (isOwnPost) {
                                DropdownMenuItem(
                                    text = { Text("编辑微博") },
                                    onClick = {
                                        moreExpanded = false
                                        controller.setSelfEditVisible(true)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (status.isTop) "取消置顶" else "设为置顶") },
                                    onClick = {
                                        moreExpanded = false
                                        controller.togglePinStatus()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("修改可见范围") },
                                    onClick = {
                                        moreExpanded = false
                                        controller.setVisibilityDialogVisible(true)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("删除微博", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        moreExpanded = false
                                        controller.setDeleteConfirmVisible(true)
                                    },
                                )
                            } else {
                                DropdownMenuItem(
                                    text = { Text("本地屏蔽 @${status.user.screenName}") },
                                    onClick = {
                                        moreExpanded = false
                                        onBlockUser(status)
                                    },
                                )
                                if (status.source.isNotBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("屏蔽来源「${status.source}」") },
                                        onClick = {
                                            moreExpanded = false
                                            onBlockSource(status)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("添加关键词屏蔽") },
                                    onClick = {
                                        moreExpanded = false
                                        onQuickKeywordBlock(status)
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
        bottomBar = {
            DetailBottomBar(
                status = status,
                showFastRepost = showFastRepost,
                onCommentClick = { controller.openCommentComposer(null) },
                onRepostClick = controller::openRepostSheet,
                onFastRepostClick = {
                    haptics.confirm()
                    controller.submitRepost("", isFastRepost = true)
                },
                onLikeClick = {
                    if (reading.longPressLikeEnabled) {
                        onToast("已开启防误触，请长按点赞")
                    } else {
                        haptics.like()
                        onToggleLike(status)
                    }
                },
                onLikeLongClick = if (reading.longPressLikeEnabled) {
                    {
                        haptics.like()
                        onToggleLike(status)
                    }
                } else {
                    null
                },
            )
        },
    ) { innerPadding ->
        val tabEntries = StatusDetailTab.entries
        val currentTabIndex = state.selectedTab.ordinal
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .folioHorizontalTabSwipe(
                    enabled = detailSwipeTabsEnabled,
                    canSwipePrev = currentTabIndex > 0,
                    canSwipeNext = currentTabIndex < tabEntries.lastIndex,
                    onSwipePrev = {
                        haptics.tick()
                        controller.selectTab(tabEntries[currentTabIndex - 1])
                    },
                    onSwipeNext = {
                        haptics.tick()
                        controller.selectTab(tabEntries[currentTabIndex + 1])
                    },
                ),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            // 1. Author + Meta (Time / Source / IP) + Edited Badge + Rich Body + Media + Retweet
            item(key = "detail_header_body") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.gutter, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(detailAvatarShape)
                                .background(tokens.surface)
                                .border(0.75.dp, tokens.hairline, detailAvatarShape)
                                .clickable { onOpenUserProfile(status.user) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (status.user.avatarUrl.isNotBlank()) {
                                AsyncImage(
                                    model = status.user.avatarUrl,
                                    contentDescription = status.user.screenName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = status.user.screenName.take(1).ifBlank { "微" },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.inkPrimary,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.clickable { onOpenUserProfile(status.user) },
                            ) {
                                Text(
                                    text = status.user.screenName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = tokens.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (status.user.verified) {
                                    Icon(
                                        imageVector = Icons.Rounded.Verified,
                                        contentDescription = "认证",
                                        tint = tokens.searchBlue,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                                if (status.isTop) {
                                    Text(
                                        text = "置顶",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = tokens.inkSecondary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(tokens.surface)
                                            .border(0.75.dp, tokens.hairline, CircleShape)
                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val plainRegion = formatDetailRegion(status.regionName)
                                val displayCreatedAt = WeiboTimeFormatter.displayTime(
                                    epochMillis = status.createdAtEpochMs,
                                    fallback = status.createdAt,
                                    exactFormat = reading.exactTimeFormat,
                                )
                                val meta = listOfNotNull(
                                    displayCreatedAt.takeIf { it.isNotBlank() },
                                    status.source.takeIf { it.isNotBlank() }?.let { "来自 $it" },
                                    plainRegion,
                                ).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = tokens.inkSecondary,
                                    )
                                }
                                if (status.isEdited) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(tokens.surface)
                                            .border(0.75.dp, tokens.hairline, CircleShape)
                                            .clickable { controller.openEditHistory() }
                                            .padding(horizontal = 7.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.EditNote,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = tokens.inkSecondary,
                                        )
                                        Text(
                                            text = if (status.editCount > 0) "已编辑(${status.editCount})" else "已编辑",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.sp,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = tokens.inkSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Body text: user-configurable px size, long-press triggers BigBang
                    if (status.textPlain.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {},
                                    onLongClick = { controller.openBigBang(status.textPlain) },
                                ),
                        ) {
                            WeiboRichText(
                                text = status.textPlain,
                                links = status.links,
                                style = bodyTextStyle,
                                color = tokens.inkPrimary,
                                onLinkClick = onOpenLink,
                                onImageLinkClick = { media -> onOpenMedia(listOf(media), 0) },
                                onImageLinksClick = { list -> onOpenMedia(list, 0) },
                                onMentionClick = onOpenMention,
                                onTopicClick = onOpenTopic,
                            )
                        }
                    }

                    // Long Article Card (clean flat well)
                    if (status.isLongArticle) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .folioRecessedWell(
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { onOpenArticle(status) }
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
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = status.articleTitle ?: "头条长文章",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = tokens.inkPrimary,
                                )
                                Text(
                                    text = status.articleSummary?.takeIf { it.isNotBlank() } ?: "点击进入原生图文阅读",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Full Media Grid (unified with Home feed: up to 18 items, zero text overlays on images)
                    if (status.mediaItems.isNotEmpty()) {
                        StatusMediaSection(
                            statusKey = "detail_${status.mid}",
                            items = status.mediaItems,
                            totalPicCount = status.totalPicCount,
                            onMediaClick = onOpenMedia,
                        )
                    }

                    // Retweeted Status (clean flat well without left bar/shadow, same font size as main post)
                    status.retweetedStatus?.let { rt ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .folioRecessedWell(
                                    shape = RoundedCornerShape(14.dp),
                                    backgroundColor = tokens.surface,
                                )
                                .clickable { onOpenRetweet(rt) }
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "@${rt.user.screenName}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.inkPrimary,
                                    modifier = Modifier.clickable { onOpenUserProfile(rt.user) },
                                )
                                formatDetailRegion(rt.regionName)?.let { ip ->
                                    Text(
                                        text = ip,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = tokens.inkSecondary,
                                    )
                                }
                            }
                            if (rt.textPlain.isNotBlank()) {
                                WeiboRichText(
                                    text = rt.textPlain,
                                    links = rt.links,
                                    style = bodyTextStyle,
                                    color = tokens.inkSecondary,
                                    onLinkClick = onOpenLink,
                                    onImageLinkClick = { media -> onOpenMedia(listOf(media), 0) },
                                    onImageLinksClick = { list -> onOpenMedia(list, 0) },
                                    onMentionClick = onOpenMention,
                                    onTopicClick = onOpenTopic,
                                )
                            }
                            if (rt.mediaItems.isNotEmpty()) {
                                StatusMediaSection(
                                    statusKey = "detail_rt_${rt.mid}",
                                    items = rt.mediaItems,
                                    totalPicCount = rt.totalPicCount,
                                    onMediaClick = onOpenMedia,
                                )
                            }
                        }
                    }
                }
            }

            // 2. Repost & Comment on left, gap in middle, Likes on far right (default Comments)
            item(key = "detail_tab_row") {
                DetailTabStrip(
                    selectedTab = state.selectedTab,
                    repostsCount = status.repostsCount,
                    commentsCount = status.commentsCount,
                    likesCount = status.attitudesCount,
                    onSelectTab = { tab ->
                        if (tab != state.selectedTab) haptics.tick()
                        controller.selectTab(tab)
                    },
                )
            }

            // 3. Tab Body
            when (state.selectedTab) {
                StatusDetailTab.COMMENTS -> {
                    item(key = "comment_sort_bar") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = controller::cycleCommentSortMode)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = state.commentSortMode.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = "切换评论排序",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            state.commentFilterHint?.let { hint ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = hint,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }

                    when {
                        state.commentsLoading && state.comments.isEmpty() -> {
                            item(key = "comments_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(160.dp),
                                    contentAlignment = Alignment.Center,
                                ) { CircularProgressIndicator() }
                            }
                        }
                        !state.commentsError.isNullOrBlank() && state.comments.isEmpty() -> {
                            item(key = "comments_error") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(state.commentsError ?: "评论加载失败")
                                    Button(onClick = { controller.loadComments(reset = true) }) { Text("重试") }
                                }
                            }
                        }
                        state.comments.isEmpty() -> {
                            item(key = "comments_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = state.commentFilterHint ?: "暂无评论，快来抢沙发吧",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        else -> {
                            if (anchorKey != null && !state.commentsLoading && state.comments.isNotEmpty() &&
                                state.comments.none { c -> matchesAnchoredComment(c, anchorId, anchorRootId) } &&
                                state.activeSubCommentRoot == null
                            ) {
                                item(key = "anchor_hint") {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = "目标评论不在当前页，可切换按时间排序或加载更多查找",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                            items(state.comments, key = { it.id }) { comment ->
                                val isAnchored = anchorKey != null &&
                                    matchesAnchoredComment(comment, anchorId, anchorRootId)
                                CommentRowItem(
                                    comment = comment,
                                    statusAuthor = status.user,
                                    highlightAlpha = if (isAnchored) anchorHighlightAlpha.value else 0f,
                                    onUserClick = onOpenUserProfile,
                                    onLikeClick = {
                                        if (reading.longPressLikeEnabled) {
                                            onToast("已开启防误触，请长按点赞")
                                        } else {
                                            haptics.like()
                                            controller.toggleCommentLike(comment)
                                        }
                                    },
                                    onLikeLongClick = if (reading.longPressLikeEnabled) {
                                        {
                                            haptics.like()
                                            controller.toggleCommentLike(comment)
                                        }
                                    } else {
                                        null
                                    },
                                    onReplyClick = { controller.openCommentComposer(comment) },
                                    onOpenSubComments = { controller.openSubComments(comment) },
                                    onLongPress = { activeCommentMenuTarget = comment },
                                    onOpenPic = { pic -> onOpenMedia(listOf(pic), 0) },
                                    onMentionClick = onOpenMention,
                                    onTopicClick = onOpenTopic,
                                    onLinkClick = onOpenLink,
                                )
                                FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
                            }
                            if (state.commentsHasMore || state.commentsLoadingMore || state.commentsLoadMoreError != null) {
                                item(key = "comments_load_more") {
                                    DetailAutoLoadFooter(
                                        isLoading = state.commentsLoadingMore,
                                        errorMessage = state.commentsLoadMoreError,
                                        onRetry = { controller.loadComments(reset = false) },
                                    )
                                }
                            }
                        }
                    }
                }

                StatusDetailTab.REPOSTS -> {
                    when {
                        state.repostsLoading && state.reposts.isEmpty() -> item(key = "reposts_loading") {
                            Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        state.reposts.isEmpty() -> item(key = "reposts_empty") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(state.repostsError ?: "暂无转发记录", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        else -> {
                            items(state.reposts, key = { it.mid }) { rp ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenRetweet(rp) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(rp.user.screenName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                        rp.regionName?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                        Text(
                                            text = WeiboTimeFormatter.displayTime(
                                                rp.createdAtEpochMs,
                                                rp.createdAt,
                                                exactFormat = reading.exactTimeFormat,
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    WeiboRichText(
                                        text = rp.textPlain.ifBlank { "转发微博" },
                                        links = rp.links,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.inkPrimary,
                                        onLinkClick = onOpenLink,
                                        onImageLinkClick = { media -> onOpenMedia(listOf(media), 0) },
                                        onImageLinksClick = { list -> onOpenMedia(list, 0) },
                                        onMentionClick = onOpenMention,
                                        onTopicClick = onOpenTopic,
                                    )
                                }
                                FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
                            }
                            if (state.repostsHasMore || state.repostsLoadingMore || state.repostsLoadMoreError != null) {
                                item(key = "reposts_more") {
                                    DetailAutoLoadFooter(
                                        isLoading = state.repostsLoadingMore,
                                        errorMessage = state.repostsLoadMoreError,
                                        onRetry = { controller.loadReposts(reset = false) },
                                    )
                                }
                            }
                        }
                    }
                }

                StatusDetailTab.LIKES -> {
                    when {
                        state.likesLoading && state.likesUsers.isEmpty() -> item(key = "likes_loading") {
                            Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        state.likesUsers.isEmpty() -> item(key = "likes_empty") {
                            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text(state.likesError ?: "暂无点赞用户", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        else -> {
                            items(state.likesUsers, key = { it.uid }) { user ->
                                LikeUserRow(
                                    user = user,
                                    onClick = { onOpenUserProfile(user) },
                                )
                                FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
                            }
                            if (state.likesHasMore || state.likesLoadingMore || state.likesLoadMoreError != null) {
                                item(key = "likes_more") {
                                    DetailAutoLoadFooter(
                                        isLoading = state.likesLoadingMore,
                                        errorMessage = state.likesLoadMoreError,
                                        onRetry = { controller.loadLikes(reset = false) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Sub-sheets & Dialogs
    var subSheetGallery by remember { mutableStateOf<Pair<List<WeiboMediaItem>, Int>?>(null) }
    state.activeSubCommentRoot?.let { root ->
        SubCommentsSheet(
            rootComment = root,
            subComments = state.subComments,
            statusAuthor = status.user,
            anchorCommentId = state.activeSubCommentAnchorId ?: state.anchorCommentId,
            isLoading = state.subCommentsLoading,
            hasMore = state.subCommentsHasMore,
            loadMoreError = state.subCommentsLoadMoreError,
            onLoadMore = { controller.loadSubComments(reset = false) },
            onReplyClick = { target -> controller.openCommentComposer(target) },
            onLikeClick = { target ->
                haptics.like()
                controller.toggleCommentLike(target)
            },
            onCommentLongPress = { target -> activeCommentMenuTarget = target },
            onOpenPic = { pic -> subSheetGallery = listOf(pic) to 0 },
            onUserClick = { user ->
                controller.closeSubComments()
                onOpenUserProfile(user)
            },
            onMentionClick = { nick ->
                controller.closeSubComments()
                onOpenMention(nick)
            },
            onTopicClick = { topic ->
                controller.closeSubComments()
                onOpenTopic(topic)
            },
            onLinkClick = onOpenLink?.let { openLink ->
                { url ->
                    controller.closeSubComments()
                    openLink(url)
                }
            },
            onDismiss = controller::closeSubComments,
        )
    }
    var pendingDeleteComment by remember { mutableStateOf<WeiboComment?>(null) }
    activeCommentMenuTarget?.let { target ->
        val canDelete = !currentAccountUid.isNullOrBlank() &&
            (currentAccountUid == state.status.user.uid || currentAccountUid == target.user.uid)
        CommentActionSheet(
            comment = target,
            canDelete = canDelete,
            onCopyComment = {
                onCopyText(target.textPlain)
            },
            onRepostComment = {
                controller.closeSubComments()
                controller.openRepostSheet("//@${target.user.screenName}:${target.textPlain}")
            },
            onDeleteComment = {
                pendingDeleteComment = target
            },
            onReportComment = {
                controller.closeSubComments()
                val reportUrl = "https://service.account.weibo.com/reportspamobile?rid=${target.id}&type=2&from=40000"
                if (onOpenLink != null) {
                    onOpenLink(reportUrl)
                } else {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(reportUrl)))
                    }
                }
            },
            onDismiss = { activeCommentMenuTarget = null },
        )
    }
    pendingDeleteComment?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteComment = null },
            title = { Text("删除评论") },
            text = { Text("确定要删除这条评论吗？删除后将无法恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteComment = null
                        controller.deleteComment(target)
                    },
                ) {
                    Text("删除", color = tokens.semanticRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteComment = null }) {
                    Text("取消")
                }
            },
        )
    }
    subSheetGallery?.let { (items, idx) ->
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { subSheetGallery = null },
            properties = androidx.compose.ui.window.DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            subCommentGalleryContent(items, idx) { subSheetGallery = null }
        }
    }

    if (state.showEditHistorySheet) {
        EditHistorySheet(
            items = state.editHistoryItems,
            isLoading = state.editHistoryLoading,
            errorMessage = state.editHistoryError,
            onDismiss = controller::closeEditHistory,
        )
    }

    if (state.showBigBangSheet) {
        BigBangSheet(
            sourceText = state.bigBangText,
            onCopySelected = onCopyText,
            onSearchSelected = onSearchKeyword,
            onDismiss = controller::closeBigBang,
        )
    }

    if (state.showTranslateSheet) {
        TranslationSheet(
            originalText = status.textPlain,
            targetLanguage = state.translateTarget,
            translatedText = state.translatedText,
            isLoading = state.translateLoading,
            errorMessage = state.translateError,
            onSelectLanguage = controller::openTranslate,
            onCopyResult = onCopyText,
            onDismiss = controller::closeTranslate,
        )
    }

    state.generatedLongImage?.let { bmp ->
        LongImagePreviewDialog(
            bitmap = bmp,
            onToast = onToast,
            onDismiss = controller::dismissLongImagePreview,
        )
    }

    if (state.showCommentComposer) {
        CommentComposerSheet(
            replyTo = state.commentComposerTarget,
            isSubmitting = state.commentSubmitting,
            onSubmit = { text, alsoRepost -> controller.submitComment(text, alsoRepost = alsoRepost) },
            onOpenFullComposer = { draftText ->
                onOpenFullCommentComposer(status, state.commentComposerTarget, draftText)
            },
            onDismiss = controller::closeCommentComposer,
        )
    }

    if (state.showRepostSheet) {
        RepostComposerSheet(
            authorName = status.user.screenName,
            initialText = state.repostInitialText,
            isSubmitting = state.repostSubmitting,
            onSubmitRepost = { txt, alsoComment ->
                controller.submitRepost(txt, isFastRepost = false, alsoComment = alsoComment)
            },
            onOpenFullComposer = { draftText ->
                onOpenFullRepostComposer(status, draftText)
            },
            onDismiss = controller::closeRepostSheet,
        )
    }

    if (state.showSelfEditDialog) {
        SelfEditStatusDialog(
            initialText = status.textPlain,
            onConfirm = controller::editOwnStatus,
            onDismiss = { controller.setSelfEditVisible(false) },
        )
    }

    if (state.showVisibilityDialog) {
        SelfVisibilityDialog(
            currentVisible = status.visibleType,
            onSelect = controller::changeVisibility,
            onDismiss = { controller.setVisibilityDialogVisible(false) },
        )
    }

    if (state.showDeleteConfirmDialog) {
        SelfDeleteConfirmDialog(
            onConfirmDelete = controller::deleteOwnStatus,
            onDismiss = { controller.setDeleteConfirmVisible(false) },
        )
    }
}

@Composable
private fun DetailTabStrip(
    selectedTab: StatusDetailTab,
    repostsCount: Int,
    commentsCount: Int,
    likesCount: Int,
    onSelectTab: (StatusDetailTab) -> Unit,
) {
    val tokens = FolioDesign.tokens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DetailTabItem(
                label = if (repostsCount > 0) "转发 $repostsCount" else "转发",
                selected = selectedTab == StatusDetailTab.REPOSTS,
                onClick = { onSelectTab(StatusDetailTab.REPOSTS) },
            )
            Spacer(modifier = Modifier.width(24.dp))
            DetailTabItem(
                label = if (commentsCount > 0) "评论 $commentsCount" else "评论",
                selected = selectedTab == StatusDetailTab.COMMENTS,
                onClick = { onSelectTab(StatusDetailTab.COMMENTS) },
            )
            Spacer(modifier = Modifier.weight(1f))
            DetailTabItem(
                label = if (likesCount > 0) "赞 $likesCount" else "赞",
                selected = selectedTab == StatusDetailTab.LIKES,
                onClick = { onSelectTab(StatusDetailTab.LIKES) },
            )
        }
        FolioHairlineDivider()
    }
}

@Composable
private fun DetailTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(top = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = if (selected) tokens.inkPrimary else tokens.inkSecondary,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        Box(
            modifier = Modifier
                .width(28.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (selected) tokens.inkPrimary else Color.Transparent),
        )
    }
}

internal fun matchesAnchoredComment(
    comment: WeiboComment,
    anchorCommentId: String?,
    anchorRootCommentId: String?,
): Boolean {
    val cid = anchorCommentId?.takeIf { it.isNotBlank() }
    val rid = anchorRootCommentId?.takeIf { it.isNotBlank() }
    if (cid == null && rid == null) return false
    if (cid != null && (comment.id == cid || comment.mid == cid)) return true
    if (rid != null && (comment.id == rid || comment.mid == rid)) return true
    if (cid != null && comment.subComments.any { it.id == cid || it.mid == cid }) return true
    return false
}

internal fun isStatusAuthorUser(
    commentUser: WeiboUser,
    statusAuthor: WeiboUser,
): Boolean {
    val cUid = commentUser.uid.trim()
    val aUid = statusAuthor.uid.trim()
    if (cUid.isNotEmpty() && aUid.isNotEmpty()) return cUid == aUid
    val cName = commentUser.screenName.trim()
    val aName = statusAuthor.screenName.trim()
    return cName.isNotEmpty() && aName.isNotEmpty() && cName == aName
}

@Composable
private fun CommentRowItem(
    comment: WeiboComment,
    statusAuthor: WeiboUser? = null,
    highlightAlpha: Float = 0f,
    onUserClick: (WeiboUser) -> Unit = {},
    onLikeClick: () -> Unit,
    onLikeLongClick: (() -> Unit)? = null,
    onReplyClick: () -> Unit,
    onOpenSubComments: () -> Unit,
    onLongPress: () -> Unit,
    onOpenPic: (WeiboMediaItem) -> Unit,
    onMentionClick: (String) -> Unit = {},
    onTopicClick: (String) -> Unit = {},
    onLinkClick: ((String) -> Unit)? = null,
) {
    val tokens = FolioDesign.tokens
    val commentAvatarShape = RoundedCornerShape(percent = FolioDesign.readingStyle.avatarCornerPercent)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlightAlpha > 0.001f) {
                    Modifier.background(tokens.inkPrimary.copy(alpha = 0.14f * highlightAlpha))
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                onClick = onReplyClick,
                onLongClick = onLongPress,
            )
            .padding(horizontal = tokens.gutter, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(commentAvatarShape)
                .background(tokens.surface)
                .border(0.75.dp, tokens.hairline, commentAvatarShape)
                .clickable { onUserClick(comment.user) },
            contentAlignment = Alignment.Center,
        ) {
            if (comment.user.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = comment.user.avatarUrl,
                    contentDescription = comment.user.screenName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = comment.user.screenName.take(1).ifBlank { "微" },
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.inkPrimary,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val showAuthorBadge = FolioDesign.readingStyle.showAuthorBadgeInComments &&
                        statusAuthor != null &&
                        isStatusAuthorUser(comment.user, statusAuthor)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = comment.user.screenName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable { onUserClick(comment.user) },
                        )
                        if (showAuthorBadge) {
                            FolioAuthorBadgePill()
                        }
                    }
                    val displayCreatedAt = WeiboTimeFormatter.displayTime(
                        epochMillis = comment.createdAtEpochMs,
                        fallback = comment.createdAt,
                        exactFormat = FolioDesign.readingStyle.exactTimeFormat,
                    )
                    val metaLine = listOfNotNull(
                        displayCreatedAt.takeIf { it.isNotBlank() },
                        comment.regionName?.takeIf { it.isNotBlank() }?.let { "来自 $it" },
                    ).joinToString("  ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .then(
                            if (onLikeLongClick != null) {
                                Modifier.combinedClickable(onClick = onLikeClick, onLongClick = onLikeLongClick)
                            } else {
                                Modifier.clickable(onClick = onLikeClick)
                            },
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = if (comment.liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "赞评论",
                        tint = if (comment.liked) tokens.semanticRed else tokens.inkSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                    if (comment.likeCount > 0) {
                        Text(
                            text = comment.likeCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (comment.liked) tokens.semanticRed else tokens.inkSecondary,
                        )
                    }
                }
            }

            if (comment.textPlain.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                WeiboRichText(
                    text = comment.textPlain,
                    links = comment.links,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    onLinkClick = onLinkClick,
                    onImageLinkClick = onOpenPic,
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                )
            }

            comment.picItem?.let { pic ->
                val picKey = mediaTransitionKey(pic.id, pic.thumbnailUrl)
                val transitionRegistry = LocalMediaTransitionRegistry.current
                AsyncImage(
                    model = pic.thumbnailUrl.ifBlank { pic.largeUrl },
                    contentDescription = "评论配图",
                    contentScale = ContentScale.Crop,
                    onSuccess = { imgState ->
                        val bmp = (imgState.result.image as? BitmapImage)?.bitmap
                        transitionRegistry?.recordPreviewBitmap(picKey, bmp)
                        val s = imgState.painter.intrinsicSize
                        if (s.isSpecified && s.width > 0f && s.height > 0f) {
                            transitionRegistry?.recordAspectRatio(picKey, s.width / s.height)
                        }
                    },
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .widthIn(min = 96.dp, max = 180.dp)
                        .heightIn(min = 90.dp, max = 160.dp)
                        .folioMediaTransitionAnchor(
                            key = picKey,
                            cornerRadiusDp = 8.dp,
                        )
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenPic(pic) },
                )
            }

            if (comment.subComments.isNotEmpty() || comment.totalSubCommentsCount > 0) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.surface)
                        .border(0.75.dp, tokens.hairline, RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenSubComments)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    val showSubBadges = FolioDesign.readingStyle.showAuthorBadgeInComments
                    comment.subComments.take(2).forEach { sub ->
                        WeiboRichText(
                            text = sub.textPlain,
                            links = sub.links,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.inkPrimary,
                            leadingAuthorName = sub.user.screenName,
                            leadingAuthorNameColor = tokens.searchBlue,
                            showLeadingAuthorBadge = showSubBadges &&
                                statusAuthor != null &&
                                isStatusAuthorUser(sub.user, statusAuthor),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            onImageLinkClick = onOpenPic,
                        )
                    }
                    val total = maxOf(comment.totalSubCommentsCount, comment.subComments.size)
                    Text(
                        text = "共 $total 条回复 >",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        color = tokens.searchBlue,
                    )
                }
            }
        }
    }
}

private fun formatDetailRegion(region: String?): String? {
    val clean = region
        ?.trim()
        ?.removePrefix("发布于")
        ?.removePrefix("来自")
        ?.trim()
    return clean?.takeIf { it.isNotEmpty() }
}

@Composable
private fun LikeUserRow(
    user: WeiboUser,
    onClick: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (user.avatarUrl.isNotBlank()) {
            AsyncImage(
                model = user.avatarUrl,
                contentDescription = user.screenName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape),
            )
        } else {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(36.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Text(user.screenName.take(1)) }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(user.screenName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                user.ipLocation?.takeIf { it.isNotBlank() }?.let { ip ->
                    Text(ip, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (user.description.isNotBlank()) {
                Text(
                    text = user.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun DetailBottomBar(
    status: WeiboStatus,
    showFastRepost: Boolean,
    onCommentClick: () -> Unit,
    onRepostClick: () -> Unit,
    onFastRepostClick: () -> Unit,
    onLikeClick: () -> Unit,
    onLikeLongClick: (() -> Unit)? = null,
) {
    val tokens = FolioDesign.tokens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas),
    ) {
        FolioHairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = tokens.gutter, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, CircleShape)
                    .clickable(onClick = onCommentClick)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "写评论…",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                )
            }
            if (showFastRepost) {
                IconButton(onClick = onFastRepostClick) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "快转",
                        tint = tokens.inkSecondary,
                    )
                }
            }
            IconButton(onClick = onRepostClick) {
                Icon(
                    imageVector = Icons.Outlined.Repeat,
                    contentDescription = "转发",
                    tint = tokens.inkSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .then(
                        if (onLikeLongClick != null) {
                            Modifier.combinedClickable(onClick = onLikeClick, onLongClick = onLikeLongClick)
                        } else {
                            Modifier.clickable(onClick = onLikeClick)
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (status.liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,
                    contentDescription = "点赞",
                    tint = if (status.liked) tokens.semanticRed else tokens.inkSecondary,
                )
            }
        }
    }
}

@Composable
private fun DetailAutoLoadFooter(
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            errorMessage != null -> TextButton(onClick = onRetry) {
                Text("加载失败，点此重试")
            }
            isLoading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Text(
                    text = "加载中…",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.inkSecondary,
                )
            }
            else -> Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
