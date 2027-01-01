package com.folio.feature.timeline.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.folio.core.network.DirectMessageConversation
import com.folio.core.network.WeiboUser
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.FolioSheetHeader
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.PageLoadState
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

enum class NotificationSubTab {
    NOTICES,
    DIRECT_MESSAGES,
}

data class DirectMessageListUiState(
    val loadState: PageLoadState = PageLoadState.LOADING,
    val conversations: List<DirectMessageConversation> = emptyList(),
    val hasStrangerFolder: Boolean = false,
    val strangerFolderUnread: Int = 0,
    val strangerFolderPreview: String = "",
    val strangerFolderTime: String = "",
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextCursor: Long = 0L,
    val errorMessage: String? = null,
    val requiresLogin: Boolean = false,
)

data class StrangerInboxUiState(
    val loadState: PageLoadState = PageLoadState.LOADING,
    val conversations: List<DirectMessageConversation> = emptyList(),
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextCursor: Long = 0L,
    val errorMessage: String? = null,
)

data class StartChatSheetUiState(
    val query: String = "",
    val isLoadingFollowings: Boolean = false,
    val followings: List<WeiboUser> = emptyList(),
    val isSearchingRemote: Boolean = false,
    val remoteResults: List<WeiboUser> = emptyList(),
    val errorMessage: String? = null,
)

data class DirectMessageTabUiState(
    val selectedSubTab: NotificationSubTab = NotificationSubTab.NOTICES,
    val dmList: DirectMessageListUiState = DirectMessageListUiState(),
    val strangerInbox: StrangerInboxUiState = StrangerInboxUiState(),
    val showStartChatSheet: Boolean = false,
    val startChatState: StartChatSheetUiState = StartChatSheetUiState(),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectMessageListContent(
    feed: DirectMessageListUiState,
    listState: LazyListState,
    bottomInsetExtra: Dp,
    requiresLogin: Boolean,
    hasUnreadDm: Boolean,
    unreadDmCount: Int = 0,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoginClick: () -> Unit,
    onOpenConversation: (DirectMessageConversation) -> Unit,
    onToggleBlockConversation: (DirectMessageConversation) -> Unit = {},
    onDeleteConversation: (DirectMessageConversation) -> Unit = {},
    onOpenStrangerInbox: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenWebChat: () -> Unit,
    topInsetExtra: Dp = 0.dp,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    var actionTarget by remember { mutableStateOf<DirectMessageConversation?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<DirectMessageConversation?>(null) }

    LaunchedEffect(listState, feed.conversations.size, feed.hasMore, feed.isLoadingMore) {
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
        val effectiveState = if (
            feed.loadState == PageLoadState.EMPTY &&
            (feed.hasStrangerFolder || feed.strangerFolderUnread > 0)
        ) {
            PageLoadState.CONTENT
        } else {
            feed.loadState
        }

        FolioStateContainer(
            state = effectiveState,
            errorMessage = feed.errorMessage,
            emptyMessage = if (requiresLogin) "登录后查看私聊消息" else "暂无近期单聊会话",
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
                    if (hasUnreadDm || unreadDmCount > 0) {
                        item(key = "dm_unread_banner") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = tokens.gutter, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(tokens.semanticRed),
                                        )
                                        Text(
                                            text = if (unreadDmCount > 0) "$unreadDmCount 条未读私聊" else "有未读私聊",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = tokens.inkSecondary,
                                        )
                                    }
                                    Text(
                                        text = "全部已读",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = tokens.searchBlue,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                haptics.tick()
                                                onMarkAllRead()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                FolioHairlineDivider()
                            }
                        }
                    }

                    if (feed.hasStrangerFolder || feed.strangerFolderUnread > 0) {
                        item(key = "dm_stranger_folder") {
                            StrangerFolderRow(
                                preview = feed.strangerFolderPreview,
                                timeText = feed.strangerFolderTime,
                                unreadCount = feed.strangerFolderUnread,
                                onClick = {
                                    haptics.tick()
                                    onOpenStrangerInbox()
                                },
                            )
                        }
                    }

                    items(feed.conversations, key = { "dm_${it.peerUid}" }) { conversation ->
                        DirectMessageConversationRow(
                            conversation = conversation,
                            onClick = { onOpenConversation(conversation) },
                            onLongClick = {
                                haptics.confirm()
                                actionTarget = conversation
                            },
                        )
                    }

                    if (feed.isLoadingMore) {
                        item(key = "dm_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = tokens.inkSecondary,
                                )
                            }
                        }
                    }

                    item(key = "dm_web_chat_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenWebChat)
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "群聊暂未在客户端展示 · 在网页端查看",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.inkSecondary,
                            )
                        }
                    }
                }
            }
        }
    }

    actionTarget?.let { target ->
        DirectMessageConversationActionSheet(
            conversation = target,
            onToggleBlock = {
                actionTarget = null
                onToggleBlockConversation(target)
            },
            onRequestDelete = {
                actionTarget = null
                deleteConfirmTarget = target
            },
            onDismiss = { actionTarget = null },
        )
    }

    deleteConfirmTarget?.let { target ->
        DeleteConversationConfirmDialog(
            conversation = target,
            onConfirm = {
                deleteConfirmTarget = null
                onDeleteConversation(target)
            },
            onDismiss = { deleteConfirmTarget = null },
        )
    }
}

@Composable
private fun StrangerFolderRow(
    preview: String,
    timeText: String,
    unreadCount: Int,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "未关注人消息",
                    tint = tokens.inkSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "未关注人消息",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (timeText.isNotBlank()) {
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.inkSecondary,
                        )
                    }
                }
                Text(
                    text = preview.ifBlank { "查看未关注用户发来的私信" },
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (unreadCount > 0) {
                Box(
                    modifier = Modifier
                        .widthIn(min = 18.dp)
                        .height(18.dp)
                        .clip(CircleShape)
                        .background(tokens.semanticRed)
                        .padding(horizontal = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (unreadCount > 99) "99+" else unreadCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color.White,
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = tokens.inkSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
        FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DirectMessageConversationRow(
    conversation: DirectMessageConversation,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val tokens = FolioDesign.tokens
    val avatarShape = RoundedCornerShape(percent = FolioDesign.readingStyle.avatarCornerPercent)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.size(46.dp)) {
                AsyncImage(
                    model = conversation.peerUser.avatarUrl,
                    contentDescription = conversation.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(avatarShape)
                        .background(tokens.surface)
                        .border(0.75.dp, tokens.hairline, avatarShape),
                )
                if (conversation.peerUser.verified) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = null,
                        tint = tokens.searchBlue,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(15.dp)
                            .clip(CircleShape)
                            .background(tokens.canvas)
                            .padding(1.dp),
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
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = conversation.displayName,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (conversation.isPinned) {
                            Text(
                                text = "置顶",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = tokens.inkSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(tokens.surface)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                        if (conversation.isBlocked) {
                            Text(
                                text = "已屏蔽",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = tokens.inkSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(tokens.surface)
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }

                    if (conversation.lastMessageTime.isNotBlank()) {
                        Text(
                            text = conversation.lastMessageTime,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.inkSecondary,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = conversation.lastMessageText.ifBlank { "暂无消息" },
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
                    )
                    if (conversation.unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .widthIn(min = 18.dp)
                                .height(18.dp)
                                .clip(CircleShape)
                                .background(tokens.semanticRed)
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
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
        FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StrangerInboxScreen(
    state: StrangerInboxUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpenConversation: (DirectMessageConversation) -> Unit,
    onToggleBlockConversation: (DirectMessageConversation, onFeedback: (String) -> Unit) -> Unit = { _, _ -> },
    onDeleteConversation: (DirectMessageConversation, onFeedback: (String) -> Unit) -> Unit = { _, _ -> },
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var actionTarget by remember { mutableStateOf<DirectMessageConversation?>(null) }
    var deleteConfirmTarget by remember { mutableStateOf<DirectMessageConversation?>(null) }

    val showToast: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        if (state.conversations.isEmpty() && state.loadState == PageLoadState.LOADING) {
            onRefresh()
        }
    }

    LaunchedEffect(listState, state.conversations.size, state.hasMore, state.isLoadingMore) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && lastVisible >= total - 3
        }.collect { nearBottom ->
            if (nearBottom && state.hasMore && !state.isLoadingMore && !state.isRefreshing) {
                onLoadMore()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = tokens.inkPrimary,
                    )
                }
                Text(
                    text = "未关注人消息",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.inkPrimary,
                )
            }
            if (state.conversations.any { it.unreadCount > 0 }) {
                Text(
                    text = "全部已读",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = tokens.searchBlue,
                    modifier = Modifier
                        .padding(end = 12.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptics.tick()
                            onMarkAllRead()
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        FolioHairlineDivider()

        FolioStateContainer(
            state = state.loadState,
            errorMessage = state.errorMessage,
            emptyMessage = "暂无未关注人的私信",
            onRetry = onRefresh,
        ) {
            val pullRefreshState = rememberPullToRefreshState()
            PullToRefreshBox(
                state = pullRefreshState,
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 20.dp,
                    ),
                ) {
                    items(state.conversations, key = { "stranger_${it.peerUid}" }) { conversation ->
                        DirectMessageConversationRow(
                            conversation = conversation,
                            onClick = { onOpenConversation(conversation) },
                            onLongClick = {
                                haptics.confirm()
                                actionTarget = conversation
                            },
                        )
                    }
                    if (state.isLoadingMore) {
                        item(key = "stranger_loading_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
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

    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
    )
    }

    actionTarget?.let { target ->
        DirectMessageConversationActionSheet(
            conversation = target,
            onToggleBlock = {
                actionTarget = null
                onToggleBlockConversation(target, showToast)
            },
            onRequestDelete = {
                actionTarget = null
                deleteConfirmTarget = target
            },
            onDismiss = { actionTarget = null },
        )
    }

    deleteConfirmTarget?.let { target ->
        DeleteConversationConfirmDialog(
            conversation = target,
            onConfirm = {
                deleteConfirmTarget = null
                onDeleteConversation(target, showToast)
            },
            onDismiss = { deleteConfirmTarget = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DirectMessageConversationActionSheet(
    conversation: DirectMessageConversation,
    onToggleBlock: () -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    FolioModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Text(
                text = conversation.displayName,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            FolioGroupedCard {
                FolioGroupedRow(
                    title = if (conversation.isBlocked) "取消屏蔽此人消息" else "屏蔽此人消息",
                    leadingIcon = Icons.Rounded.Block,
                    showChevron = false,
                    showDivider = true,
                    onClick = onToggleBlock,
                )
                FolioGroupedRow(
                    title = "删除对话",
                    leadingIcon = Icons.Rounded.DeleteOutline,
                    destructive = true,
                    showChevron = false,
                    showDivider = false,
                    onClick = onRequestDelete,
                )
            }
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
                    .clickable(onClick = onDismiss),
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

@Composable
private fun DeleteConversationConfirmDialog(
    conversation: DirectMessageConversation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除对话") },
        text = { Text("确认删除与「${conversation.displayName}」的私聊记录吗？删除后无法恢复。") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = tokens.semanticRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartDirectMessageSheet(
    state: StartChatSheetUiState,
    onQueryChange: (String) -> Unit,
    onSearchRemote: () -> Unit,
    onSelectUser: (WeiboUser) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val avatarShape = RoundedCornerShape(percent = FolioDesign.readingStyle.avatarCornerPercent)
    val q = state.query.trim()

    val filteredFollowings = if (q.isBlank()) {
        state.followings
    } else {
        state.followings.filter { it.screenName.contains(q, ignoreCase = true) || it.uid == q }
    }
    val combinedUsers = (filteredFollowings + state.remoteResults).distinctBy { it.uid }

    FolioModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.canvas,
        scrimColor = tokens.scrim,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { FolioSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 14.dp),
        ) {
            FolioSheetHeader(
                title = "发起私聊",
                modifier = Modifier.padding(horizontal = tokens.gutter),
                trailing = {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = tokens.inkSecondary,
                        )
                    }
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.gutter, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(tokens.surface)
                        .border(0.75.dp, tokens.hairline, CircleShape)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = tokens.inkSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.query.isEmpty()) {
                            Text(
                                text = "搜索关注的人或输入微博昵称",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = state.query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.inkPrimary),
                            cursorBrush = SolidColor(tokens.searchBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearchRemote() }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (state.query.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空",
                            tint = tokens.inkSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onQueryChange("") },
                        )
                    }
                }

                if (q.isNotBlank()) {
                    Text(
                        text = "全网搜",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.searchBlue,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onSearchRemote)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }

            if ((state.isLoadingFollowings && combinedUsers.isEmpty()) || state.isSearchingRemote) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = tokens.searchBlue,
                    )
                }
            } else if (!state.errorMessage.isNullOrBlank() && combinedUsers.isEmpty()) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                    modifier = Modifier.padding(horizontal = tokens.gutter, vertical = 20.dp),
                )
            } else if (combinedUsers.isEmpty()) {
                Text(
                    text = if (q.isBlank()) "暂无可发起私聊的关注列表，可输入昵称点击「全网搜」" else "未找到匹配用户，可点右上角「全网搜」",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                    modifier = Modifier.padding(horizontal = tokens.gutter, vertical = 20.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                ) {
                    items(combinedUsers, key = { "pick_${it.uid}" }) { user ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectUser(user) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = tokens.gutter, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = user.avatarUrl,
                                    contentDescription = user.screenName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(avatarShape)
                                        .background(tokens.surface)
                                        .border(0.75.dp, tokens.hairline, avatarShape),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.screenName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = tokens.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (user.description.isNotBlank()) {
                                        Text(
                                            text = user.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.inkSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = "私信",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.searchBlue,
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
                        }
                    }
                }
            }
        }
    }
}
