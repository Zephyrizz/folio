package com.folio.feature.timeline

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.size.Precision
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.folio.core.database.BlacklistRuleType
import com.folio.core.database.FabMode
import com.folio.core.database.HomeSwipeMode
import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.database.UnreadBadgeStyle
import com.folio.core.network.HotSearchItem
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticeItem
import com.folio.core.network.TimelineGroup
import com.folio.core.network.WeiboComment
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.ui.FolioCircleIconButton
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.FolioFrostedDockBackdrop
import com.folio.core.ui.FolioFrostedSurfaceBackdrop
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPageStyle
import com.folio.core.ui.FolioPredictiveStack
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.FolioUnfollowConfirmDialog
import com.folio.core.ui.LocalPredictiveBackEnabled
import com.folio.core.ui.WeiboStatusCard
import com.folio.core.ui.computePopoverMotionFrame
import com.folio.core.ui.popoverDismissLaunchVelocity
import com.folio.core.ui.statusCardContentType
import com.folio.core.ui.rememberFolioHaptics
import com.folio.core.ui.folioDockActivePill
import com.folio.core.ui.folioFrostedDockShadow
import com.folio.core.ui.folioFrostedSurfaceShadow
import com.folio.core.ui.folioPageBackdrop
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.mediaTransitionKey
import com.folio.feature.auth.AccountManagerSheet
import com.folio.feature.auth.WebLoginMode
import com.folio.feature.auth.WeiboWebLoginScreen
import com.folio.feature.media.MediaGalleryOverlay
import com.folio.feature.media.VideoPipBridge
import com.folio.feature.media.VideoPlayerOverlay
import com.folio.feature.timeline.chat.DirectMessageListContent
import com.folio.feature.timeline.chat.NotificationSubTab
import com.folio.feature.timeline.chat.StartDirectMessageSheet
import com.folio.feature.timeline.detail.BrowseHistorySheet
import com.folio.feature.timeline.detail.FolioCommentCapsuleOverlay
import com.folio.feature.timeline.detail.LongArticleReaderScreen
import com.folio.feature.timeline.detail.StatusDetailScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class BottomDockTab(val index: Int, val label: String) {
    FEED(0, "动态"),
    NOTIFICATIONS(1, "通知"),
    MINE(2, "我的"),
}

private val TOP_HEADER_HEIGHT = 54.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: TimelineViewModel,
    videoPipBridge: VideoPipBridge,
    imageOkHttpClient: OkHttpClient,
    onOpenSettings: () -> Unit = {},
    onOpenGroupManager: () -> Unit = {},
    onOpenComposer: () -> Unit = {},
    onOpenDraftBox: () -> Unit = {},
    onOpenRepostComposer: (WeiboStatus, String) -> Unit = { _, _ -> },
    onOpenCommentComposer: (WeiboStatus, WeiboComment?, String) -> Unit = { _, _, _ -> },
    onOpenUserProfile: (uid: String?, screenName: String?, seedUser: WeiboUser?) -> Unit = { _, _, _ -> },
    onOpenSearch: (initialQuery: String) -> Unit = {},
    onOpenFavorites: () -> Unit = {},
    onOpenSuperTopicList: () -> Unit = {},
    onOpenSuperTopic: (containerId: String, title: String) -> Unit = { _, _ -> },
    onOpenQrScanner: () -> Unit = {},
    onOpenLink: (url: String) -> Unit = {},
    onOpenDirectMessage: (WeiboUser, Boolean) -> Unit = { _, _ -> },
    onOpenStrangerInbox: () -> Unit = {},
    onOpenWebChat: () -> Unit = {},
    onToggleUnreadPolling: (enabled: Boolean, intervalMinutes: Int) -> Unit = { _, _ -> },
    renderFullscreenMediaOverlays: Boolean = true,
    onMoveTaskToBack: () -> Unit,
    onExitApp: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dmState by viewModel.dmState.collectAsStateWithLifecycle()
    val isInPipMode by videoPipBridge.isInPipMode.collectAsStateWithLifecycle()
    val tokens = FolioDesign.tokens
    val effectiveImageTier = state.preferences.galleryImageQuality.resolveTier(state.isOnWifi)
    val preferHighVideoQuality = state.preferences.videoQualityPreference.preferHighQuality(state.isOnWifi)

    val badgeCategories = state.preferences.unreadBadgeCategories
    val unreadBadgeStyle = state.preferences.unreadBadgeStyle
    val filteredInteractUnread = remember(state.unreadSummary, badgeCategories) {
        val u = state.unreadSummary
        (if (UnreadBadgeCategory.COMMENT.key in badgeCategories) u.cmt else 0) +
            (if (UnreadBadgeCategory.MENTION.key in badgeCategories) u.mentionStatus + u.mentionCmt else 0) +
            (if (UnreadBadgeCategory.LIKE.key in badgeCategories) u.attitude else 0) +
            (if (UnreadBadgeCategory.FOLLOWER.key in badgeCategories) u.follower else 0)
    }
    val hasLocalDmUnread = dmState.dmList.conversations.any { it.unreadCount > 0 } ||
        dmState.dmList.strangerFolderUnread > 0
    val filteredDmUnread = remember(state.unreadSummary, dmState.dmList, badgeCategories) {
        if (UnreadBadgeCategory.DM.key in badgeCategories) {
            maxOf(
                state.unreadSummary.totalDmCount,
                dmState.dmList.conversations.sumOf { it.unreadCount.coerceAtLeast(0) } +
                    dmState.dmList.strangerFolderUnread.coerceAtLeast(0),
            )
        } else {
            0
        }
    }
    val filteredTotalUnread = filteredInteractUnread + filteredDmUnread

    if (renderFullscreenMediaOverlays && isInPipMode && state.activeVideoItem != null) {
        val video = state.activeVideoItem!!
        VideoPlayerOverlay(
            videoUrl = video.videoUrl.orEmpty(),
            videoQualities = video.videoQualities,
            videoSubtitles = video.videoSubtitles,
            videoKey = mediaTransitionKey(video.id, video.thumbnailUrl),
            posterUrl = video.thumbnailUrl.ifBlank { video.largeUrl },
            initialAspectRatio = if (video.width > 0 && video.height > 0) {
                video.width.toFloat() / video.height.toFloat()
            } else {
                0f
            },
            preferHighQuality = preferHighVideoQuality,
            title = state.activeVideoTitle,
            skipOpenTransition = state.activeVideoSkipOpenTransition,
            okHttpClient = imageOkHttpClient,
            videoPipBridge = videoPipBridge,
            onDismiss = viewModel::closeVideo,
        )
        return
    }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberFolioHaptics()
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    val weiboListState = rememberLazyListState()
    val noticeListStates = MessageCategory.entries.associateWith { rememberLazyListState() }
    val dmListState = rememberLazyListState()
    val hotListState = rememberLazyListState()
    val mineListState = rememberLazyListState()

    var mineTabSelected by remember { mutableStateOf(false) }
    var lastFeedSubTab by remember { mutableStateOf(HomeTab.WEIBO) }
    var groupPopoverOpen by remember { mutableStateOf(false) }
    var noticePopoverTab by remember { mutableStateOf<NotificationPrimaryTab?>(null) }
    var pendingUnfollowNotice by remember { mutableStateOf<MessageNoticeItem?>(null) }

    // Keep track of external tab switches (e.g. folio://messages deep link)
    LaunchedEffect(state.selectedTab) {
        if (state.selectedTab == HomeTab.WEIBO || state.selectedTab == HomeTab.HOT) {
            lastFeedSubTab = state.selectedTab
        }
        if (state.selectedTab == HomeTab.MESSAGE) {
            mineTabSelected = false
        }
        groupPopoverOpen = false
        noticePopoverTab = null
    }

    val activeDockTab = when {
        mineTabSelected -> BottomDockTab.MINE
        state.selectedTab == HomeTab.MESSAGE -> BottomDockTab.NOTIFICATIONS
        else -> BottomDockTab.FEED
    }

    val homePagerState = rememberPagerState(
        initialPage = activeDockTab.index,
        pageCount = { 3 },
    )
    val feedSubPageCount = if (state.preferences.hideHotTab) 1 else 2
    val feedSubPagerState = rememberPagerState(
        initialPage = if (state.selectedTab == HomeTab.HOT && !state.preferences.hideHotTab) 1 else 0,
        pageCount = { feedSubPageCount },
    )
    val notifSubPagerState = rememberPagerState(
        initialPage = if (dmState.selectedSubTab == NotificationSubTab.DIRECT_MESSAGES) 1 else 0,
        pageCount = { 2 },
    )

    fun listStateFor(tab: HomeTab): LazyListState = when (tab) {
        HomeTab.WEIBO -> weiboListState
        HomeTab.MESSAGE -> if (dmState.selectedSubTab == NotificationSubTab.DIRECT_MESSAGES) {
            dmListState
        } else {
            noticeListStates.getValue(state.messageCategory)
        }
        HomeTab.HOT -> hotListState
    }

    LaunchedEffect(state.preferences.hideHotTab, state.selectedTab) {
        if (state.preferences.hideHotTab && state.selectedTab == HomeTab.HOT) {
            val ls = listStateFor(HomeTab.WEIBO)
            viewModel.selectTab(HomeTab.WEIBO, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
        }
    }

    LaunchedEffect(weiboListState, state.pendingNewWeiboCount) {
        if (state.pendingNewWeiboCount > 0) {
            snapshotFlow { weiboListState.firstVisibleItemIndex == 0 && weiboListState.firstVisibleItemScrollOffset <= 24 }
                .collect { atTop ->
                    if (atTop) viewModel.clearPendingNewWeiboCount()
                }
        }
    }

    val currentActiveDockTab by rememberUpdatedState(activeDockTab)
    val currentHaptics by rememberUpdatedState(haptics)

    // Sync user horizontal swipe -> tab state + haptic tick
    LaunchedEffect(homePagerState) {
        snapshotFlow { homePagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                val targetDock = BottomDockTab.entries[settled]
                if (targetDock != currentActiveDockTab) {
                    currentHaptics.tick()
                }
                when (targetDock) {
                    BottomDockTab.FEED -> {
                        mineTabSelected = false
                        if (state.selectedTab == HomeTab.MESSAGE) {
                            val ls = listStateFor(lastFeedSubTab)
                            viewModel.selectTab(lastFeedSubTab, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                        }
                    }
                    BottomDockTab.NOTIFICATIONS -> {
                        mineTabSelected = false
                        if (state.selectedTab != HomeTab.MESSAGE) {
                            val ls = listStateFor(HomeTab.MESSAGE)
                            viewModel.selectTab(HomeTab.MESSAGE, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                        }
                    }
                    BottomDockTab.MINE -> {
                        mineTabSelected = true
                    }
                }
            }
    }

    // Sync programmatic tab switches (dock tap, BackHandler, deep link) -> pager animation
    LaunchedEffect(activeDockTab) {
        if (homePagerState.currentPage != activeDockTab.index && !homePagerState.isScrollInProgress) {
            homePagerState.animateScrollToPage(
                page = activeDockTab.index,
                animationSpec = FolioMotion.pagerSpring(),
            )
        }
    }

    // Sync feed sub-tab (关注 / 热门) <-> real HorizontalPager
    LaunchedEffect(feedSubPagerState) {
        snapshotFlow { feedSubPagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                if (state.selectedTab == HomeTab.MESSAGE || mineTabSelected) return@collect
                val target = if (settled == 1 && !state.preferences.hideHotTab) HomeTab.HOT else HomeTab.WEIBO
                if (state.selectedTab != target) {
                    currentHaptics.tick()
                    val ls = listStateFor(state.selectedTab)
                    viewModel.selectTab(target, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                }
            }
    }
    val targetFeedSubPage = if (state.selectedTab == HomeTab.HOT && !state.preferences.hideHotTab) 1 else 0
    LaunchedEffect(targetFeedSubPage, feedSubPageCount) {
        val safeTarget = targetFeedSubPage.coerceIn(0, feedSubPageCount - 1)
        if (feedSubPagerState.currentPage != safeTarget && !feedSubPagerState.isScrollInProgress) {
            feedSubPagerState.animateScrollToPage(
                page = safeTarget,
                animationSpec = FolioMotion.pagerSpring(),
            )
        }
    }

    // Sync notification sub-tab (通知 / 私聊) <-> real HorizontalPager
    LaunchedEffect(notifSubPagerState) {
        snapshotFlow { notifSubPagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                val target = if (settled == 1) NotificationSubTab.DIRECT_MESSAGES else NotificationSubTab.NOTICES
                if (dmState.selectedSubTab != target) {
                    currentHaptics.tick()
                    viewModel.selectNotificationSubTab(target)
                }
            }
    }
    val targetNotifSubPage = if (dmState.selectedSubTab == NotificationSubTab.DIRECT_MESSAGES) 1 else 0
    LaunchedEffect(targetNotifSubPage) {
        if (notifSubPagerState.currentPage != targetNotifSubPage && !notifSubPagerState.isScrollInProgress) {
            notifSubPagerState.animateScrollToPage(
                page = targetNotifSubPage,
                animationSpec = FolioMotion.pagerSpring(),
            )
        }
    }

    val autoHideBars = state.preferences.autoHideBarsOnScroll
    var chromeBarsVisible by remember { mutableStateOf(true) }
    val popoverOpenState by rememberUpdatedState(
        groupPopoverOpen || noticePopoverTab != null || state.inlineReplyNotice != null,
    )

    LaunchedEffect(activeDockTab, dmState.selectedSubTab, state.inlineReplyNotice) {
        if (
            activeDockTab != BottomDockTab.NOTIFICATIONS ||
            dmState.selectedSubTab != NotificationSubTab.NOTICES ||
            state.inlineReplyNotice != null
        ) {
            noticePopoverTab = null
        }
    }

    val chromeScrollConnection = remember(autoHideBars) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (popoverOpenState) return Offset.Zero
                if (!autoHideBars) return Offset.Zero
                if (available.y < -10f) {
                    chromeBarsVisible = false
                    groupPopoverOpen = false
                    noticePopoverTab = null
                } else if (available.y > 10f) {
                    chromeBarsVisible = true
                }
                return Offset.Zero
            }
        }
    }

    val activeListState = when {
        mineTabSelected -> mineListState
        state.selectedTab == HomeTab.MESSAGE && dmState.selectedSubTab == NotificationSubTab.DIRECT_MESSAGES -> dmListState
        else -> listStateFor(state.selectedTab)
    }
    LaunchedEffect(state.selectedTab, state.messageCategory, dmState.selectedSubTab, mineTabSelected, autoHideBars) {
        chromeBarsVisible = true
    }
    LaunchedEffect(activeListState, autoHideBars) {
        snapshotFlow {
            activeListState.firstVisibleItemIndex == 0 && activeListState.firstVisibleItemScrollOffset <= 12
        }.collect { atTop ->
            if (atTop || !autoHideBars) {
                chromeBarsVisible = true
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is TimelineUiEffect.ScrollToTop -> {
                    chromeBarsVisible = true
                    val target = when {
                        effect.isDmSubTab -> dmListState
                        effect.noticeCategory != null -> noticeListStates.getValue(effect.noticeCategory)
                        else -> listStateFor(HomeTab.entries[effect.tabIndex])
                    }
                    if (effect.animate) target.animateScrollToItem(0) else target.scrollToItem(0)
                }
                is TimelineUiEffect.RestoreScroll -> {
                    val target = listStateFor(HomeTab.entries[effect.tabIndex])
                    target.scrollToItem(effect.index, effect.offset)
                }
                is TimelineUiEffect.PreserveScrollAfterPrepend -> {
                    val target = listStateFor(HomeTab.entries[effect.tabIndex])
                    if (target.firstVisibleItemIndex > 0 || target.firstVisibleItemScrollOffset > 0) {
                        target.scrollToItem(
                            target.firstVisibleItemIndex + effect.prependedCount,
                            target.firstVisibleItemScrollOffset,
                        )
                    }
                }
                is TimelineUiEffect.ShowMessage -> {
                    snackbarHostState.showSnackbar(effect.text)
                }
                is TimelineUiEffect.CopyText -> {
                    clipboardManager.setText(AnnotatedString(effect.text))
                }
                TimelineUiEffect.MoveTaskToBack -> onMoveTaskToBack()
            }
        }
    }

    fun openMyProfile() {
        state.activeAccount?.let { acc ->
            onOpenUserProfile(
                acc.uid,
                acc.screenName,
                WeiboUser(
                    uid = acc.uid,
                    screenName = acc.screenName,
                    avatarUrl = acc.avatarUrl,
                    description = acc.description,
                ),
            )
        }
    }

    fun selectDockTab(dockTab: BottomDockTab, suppressHaptic: Boolean = false) {
        groupPopoverOpen = false
        if (!suppressHaptic && dockTab != activeDockTab) {
            haptics.tick()
        }
        when (dockTab) {
            BottomDockTab.FEED -> {
                if (mineTabSelected) {
                    mineTabSelected = false
                    if (state.selectedTab == HomeTab.MESSAGE) {
                        val ls = listStateFor(lastFeedSubTab)
                        viewModel.selectTab(lastFeedSubTab, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                    }
                } else if (state.selectedTab == HomeTab.MESSAGE) {
                    val ls = listStateFor(lastFeedSubTab)
                    viewModel.selectTab(lastFeedSubTab, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                } else {
                    // Reselect current feed tab -> classic Share scroll-to-top / jump-back
                    val current = state.selectedTab
                    val ls = listStateFor(current)
                    viewModel.selectTab(current, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                }
            }
            BottomDockTab.NOTIFICATIONS -> {
                mineTabSelected = false
                val ls = listStateFor(HomeTab.MESSAGE)
                viewModel.selectTab(HomeTab.MESSAGE, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
            }
            BottomDockTab.MINE -> {
                if (mineTabSelected) {
                    scope.launch { mineListState.animateScrollToItem(0) }
                } else {
                    mineTabSelected = true
                }
            }
        }
        scope.launch {
            if (homePagerState.currentPage != dockTab.index) {
                homePagerState.animateScrollToPage(
                    page = dockTab.index,
                    animationSpec = FolioMotion.pagerSpring(),
                )
            }
        }
    }

    // Classic Share Back chain coordinated with Android 16 Predictive Back & runtime toggle
    val predictiveBackEnabled = LocalPredictiveBackEnabled.current
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var armedForSystemExit by remember { mutableStateOf(false) }

    LaunchedEffect(armedForSystemExit) {
        if (armedForSystemExit) {
            delay(2000L)
            armedForSystemExit = false
        }
    }

    val hasFullscreenDetailOrOverlay = state.activeVideoItem != null ||
        state.galleryItems.isNotEmpty() ||
        state.activeArticleUrl != null ||
        state.showHistorySheet

    val allowSystemHomeBack = predictiveBackEnabled && (
        (state.preferences.homeBackToBackground && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ||
            (!state.preferences.homeBackToBackground && armedForSystemExit)
        )

    val interceptBack = state.webLoginMode == null && !hasFullscreenDetailOrOverlay && state.inlineReplyNotice == null && (
        groupPopoverOpen ||
            noticePopoverTab != null ||
            state.showGroupPicker ||
            mineTabSelected ||
            state.selectedTab != HomeTab.WEIBO ||
            !allowSystemHomeBack
        )

    BackHandler(enabled = interceptBack) {
        when {
            groupPopoverOpen -> groupPopoverOpen = false
            noticePopoverTab != null -> noticePopoverTab = null
            state.showGroupPicker -> viewModel.setGroupPickerVisible(false)
            mineTabSelected -> {
                haptics.tick()
                mineTabSelected = false
                if (state.selectedTab != HomeTab.WEIBO) {
                    val ls = listStateFor(state.selectedTab)
                    viewModel.selectTab(HomeTab.WEIBO, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                }
            }
            state.selectedTab != HomeTab.WEIBO -> {
                haptics.tick()
                val ls = listStateFor(state.selectedTab)
                viewModel.selectTab(HomeTab.WEIBO, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
            }
            state.preferences.homeBackToBackground -> onMoveTaskToBack()
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs <= 2000L) {
                    if (predictiveBackEnabled) {
                        armedForSystemExit = true
                    } else {
                        onExitApp()
                    }
                } else {
                    lastBackPressMs = now
                    armedForSystemExit = true
                    scope.launch {
                        snackbarHostState.showSnackbar("再按一次返回键退出 Folio")
                    }
                }
            }
        }
    }

    val detailCoverDepthState = remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp
                val useDualPane = maxWidth >= 840.dp
                val selectedDualPaneMid = if (useDualPane) state.detailStack.firstOrNull()?.mid else null
                val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val topContentInset = statusBarTop + TOP_HEADER_HEIGHT
                val bottomContentInset = if (useNavigationRail) 24.dp else 108.dp

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!useDualPane) {
                                Modifier.folioPageBackdrop(
                                    style = FolioPageStyle.PUSH,
                                    coverDepthProvider = { detailCoverDepthState.floatValue },
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    if (useNavigationRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = tokens.canvas,
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            BottomDockTab.entries.forEach { dockTab ->
                                val selected = activeDockTab == dockTab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { selectDockTab(dockTab) },
                                    icon = {
                                        val unread = if (dockTab == BottomDockTab.NOTIFICATIONS) {
                                            filteredTotalUnread
                                        } else {
                                            0
                                        }
                                        BadgedBox(
                                            badge = {
                                                if (unread > 0 && unreadBadgeStyle != UnreadBadgeStyle.HIDDEN) {
                                                    if (unreadBadgeStyle == UnreadBadgeStyle.DOT_ONLY) {
                                                        Badge(containerColor = tokens.semanticRed)
                                                    } else {
                                                        Badge(containerColor = tokens.semanticRed) {
                                                            Text(if (unread > 99) "99+" else unread.toString())
                                                        }
                                                    }
                                                }
                                            },
                                        ) {
                                            Icon(dockTabIcon(dockTab, selected), contentDescription = dockTab.label)
                                        }
                                    },
                                    label = { Text(dockTab.label) },
                                )
                            }
                        }
                        VerticalDivider(thickness = 0.75.dp, color = tokens.hairline)
                    }

                    // Main Feed / Notifications / Mine stage
                    val backdropLayer = rememberGraphicsLayer()
                    val stageRootOffsetState = remember { mutableStateOf(Offset.Zero) }
                    val stageWidthPxState = remember { mutableIntStateOf(0) }
                    val canvasColor = tokens.canvas
                    var activeBackdropConsumers by remember { mutableIntStateOf(0) }
                    val registerBackdropConsumer: (Boolean) -> Unit = remember {
                        { active ->
                            if (active) {
                                activeBackdropConsumers += 1
                            } else {
                                activeBackdropConsumers = (activeBackdropConsumers - 1).coerceAtLeast(0)
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(if (useDualPane) 0.45f else 1f)
                            .fillMaxHeight()
                            .background(canvasColor)
                            .nestedScroll(chromeScrollConnection),
                    ) {
                        // Primary Content Layer (HorizontalPager for 3 dock tabs + recorded for frosted dock)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { coords ->
                                    stageRootOffsetState.value = coords.positionInRoot()
                                    stageWidthPxState.intValue = coords.size.width
                                }
                                .drawWithContent {
                                    if (activeBackdropConsumers > 0) {
                                        backdropLayer.record {
                                            drawRect(canvasColor)
                                            this@drawWithContent.drawContent()
                                        }
                                        drawLayer(backdropLayer)
                                    } else {
                                        drawContent()
                                    }
                                },
                        ) {
                            HorizontalPager(
                                state = homePagerState,
                                beyondViewportPageCount = 1,
                                userScrollEnabled = state.preferences.homeSwipeMode == HomeSwipeMode.BOTTOM_BAR,
                                modifier = Modifier.fillMaxSize(),
                            ) { pageIndex ->
                                when (BottomDockTab.entries[pageIndex]) {
                                    BottomDockTab.FEED -> {
                                        val isTopBarSwipe = state.preferences.homeSwipeMode == HomeSwipeMode.TOP_BAR
                                        HorizontalPager(
                                            state = feedSubPagerState,
                                            beyondViewportPageCount = 1,
                                            userScrollEnabled = isTopBarSwipe && !state.preferences.hideHotTab,
                                            modifier = Modifier.fillMaxSize(),
                                        ) { subPage ->
                                            val isHot = subPage == 1 && !state.preferences.hideHotTab
                                            if (isHot) {
                                                TimelineFeedContent(
                                                    feed = state.hotFeed,
                                                    listState = hotListState,
                                                    scrollIdleLoadImage = state.preferences.scrollIdleLoadImage,
                                                    showFastRepost = state.preferences.showFastRepost,
                                                    selectedMid = selectedDualPaneMid,
                                                    topInsetExtra = topContentInset,
                                                    bottomInsetExtra = bottomContentInset,
                                                    emptyMessage = "暂无热门微博",
                                                    headerContent = if (state.hotSearches.isNotEmpty()) {
                                                        {
                                                            HotSearchStrip(
                                                                items = state.hotSearches,
                                                                onItemClick = { item -> onOpenSearch(item.word) },
                                                            )
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                    onRefresh = { viewModel.refreshHotTab(showRefreshSpinner = true) },
                                                    onLoadMore = { viewModel.loadMore(HomeTab.HOT) },
                                                    onLoginClick = { viewModel.openWebLogin(WebLoginMode.ADD_ACCOUNT) },
                                                    onCardClick = { st -> viewModel.openStatusDetail(st, replaceRoot = true) },
                                                    onEditedBadgeClick = { st -> viewModel.openStatusDetail(st, openEditHistory = true, replaceRoot = true) },
                                                    onMediaClick = { items, idx -> viewModel.openMedia(items, idx) },
                                                    onArticleClick = viewModel::openArticle,
                                                    onRetweetClick = { rt -> viewModel.openStatusDetail(rt, replaceRoot = !useDualPane) },
                                                    onLikeClick = viewModel::toggleLike,
                                                    onFavoriteClick = viewModel::toggleFavorite,
                                                    onFastRepostClick = viewModel::fastRepostStatus,
                                                    onRepostClick = { st -> onOpenRepostComposer(st, "") },
                                                    onBlockUser = viewModel::blockUser,
                                                    onBlockSource = viewModel::blockSource,
                                                    onCopyText = viewModel::copyStatusText,
                                                    onQuickKeywordBlock = viewModel::openQuickKeywordDialog,
                                                    onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                                    onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                                    onTopicClick = { topic -> onOpenSearch("#$topic#") },
                                                    onLinkClick = onOpenLink,
                                                )
                                            } else {
                                                TimelineFeedContent(
                                                    feed = state.weiboFeed,
                                                    listState = weiboListState,
                                                    scrollIdleLoadImage = state.preferences.scrollIdleLoadImage,
                                                    showFastRepost = state.preferences.showFastRepost,
                                                    selectedMid = selectedDualPaneMid,
                                                    topInsetExtra = topContentInset,
                                                    bottomInsetExtra = bottomContentInset,
                                                    emptyMessage = if (state.activeAccount == null) "尚未登录微博账号" else "当前分组暂无微博",
                                                    onRefresh = { viewModel.refreshWeiboTab(showRefreshSpinner = true) },
                                                    onLoadMore = { viewModel.loadMore(HomeTab.WEIBO) },
                                                    onLoginClick = { viewModel.openWebLogin(WebLoginMode.ADD_ACCOUNT) },
                                                    onCardClick = { st -> viewModel.openStatusDetail(st, replaceRoot = true) },
                                                    onEditedBadgeClick = { st -> viewModel.openStatusDetail(st, openEditHistory = true, replaceRoot = true) },
                                                    onMediaClick = { items, idx -> viewModel.openMedia(items, idx) },
                                                    onArticleClick = viewModel::openArticle,
                                                    onRetweetClick = { rt -> viewModel.openStatusDetail(rt, replaceRoot = !useDualPane) },
                                                    onLikeClick = viewModel::toggleLike,
                                                    onFavoriteClick = viewModel::toggleFavorite,
                                                    onFastRepostClick = viewModel::fastRepostStatus,
                                                    onRepostClick = { st -> onOpenRepostComposer(st, "") },
                                                    onBlockUser = viewModel::blockUser,
                                                    onBlockSource = viewModel::blockSource,
                                                    onCopyText = viewModel::copyStatusText,
                                                    onQuickKeywordBlock = viewModel::openQuickKeywordDialog,
                                                    onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                                    onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                                    onTopicClick = { topic -> onOpenSearch("#$topic#") },
                                                    onLinkClick = onOpenLink,
                                                )
                                            }
                                        }
                                    }

                                    BottomDockTab.NOTIFICATIONS -> {
                                        val isTopBarSwipe = state.preferences.homeSwipeMode == HomeSwipeMode.TOP_BAR
                                        HorizontalPager(
                                            state = notifSubPagerState,
                                            beyondViewportPageCount = 1,
                                            userScrollEnabled = isTopBarSwipe,
                                            modifier = Modifier.fillMaxSize(),
                                        ) { subPage ->
                                            val isDmTab = subPage == 1
                                            if (isDmTab) {
                                                DirectMessageListContent(
                                                    feed = dmState.dmList,
                                                    listState = dmListState,
                                                    topInsetExtra = topContentInset,
                                                    bottomInsetExtra = bottomContentInset,
                                                    requiresLogin = state.activeAccount == null,
                                                    hasUnreadDm = state.unreadSummary.totalDmCount > 0 ||
                                                        dmState.dmList.conversations.any { it.unreadCount > 0 } ||
                                                        dmState.dmList.strangerFolderUnread > 0,
                                                    unreadDmCount = filteredDmUnread,
                                                    onRefresh = { viewModel.refreshDirectMessages(showRefreshSpinner = true) },
                                                    onLoadMore = viewModel::loadMoreDirectMessages,
                                                    onLoginClick = { viewModel.openWebLogin(WebLoginMode.ADD_ACCOUNT) },
                                                    onOpenConversation = { conv ->
                                                        onOpenDirectMessage(conv.peerUser, conv.isStranger)
                                                    },
                                                    onToggleBlockConversation = { conv ->
                                                        viewModel.toggleBlockDirectMessageUser(conv)
                                                    },
                                                    onDeleteConversation = { conv ->
                                                        viewModel.deleteDirectMessageConversation(conv)
                                                    },
                                                    onOpenStrangerInbox = onOpenStrangerInbox,
                                                    onMarkAllRead = viewModel::markAllDirectMessagesRead,
                                                    onOpenWebChat = onOpenWebChat,
                                                )
                                            } else {
                                                AnimatedContent(
                                                    targetState = state.messageCategory,
                                                    transitionSpec = {
                                                        val targetPrimary = resolvePrimaryTab(targetState).ordinal
                                                        val initialPrimary = resolvePrimaryTab(initialState).ordinal
                                                        val direction = when {
                                                            targetPrimary != initialPrimary -> if (targetPrimary > initialPrimary) 1 else -1
                                                            else -> if (targetState.ordinal >= initialState.ordinal) 1 else -1
                                                        }
                                                        (fadeIn(tween(180, easing = FolioEaseOut)) +
                                                            slideInHorizontally(FolioMotion.pagerSpring()) { fullWidth ->
                                                                (fullWidth * 0.06f * direction).roundToInt()
                                                            })
                                                            .togetherWith(
                                                                fadeOut(tween(110, easing = FolioEaseOut)) +
                                                                    slideOutHorizontally(tween(140, easing = FolioEaseOut)) { fullWidth ->
                                                                        -(fullWidth * 0.04f * direction).roundToInt()
                                                                    },
                                                            )
                                                            .using(SizeTransform(clip = false))
                                                    },
                                                    label = "noticeCategoryContentTransition",
                                                    modifier = Modifier.fillMaxSize(),
                                                ) { targetCategory ->
                                                    val targetFeed = state.messageNoticeFeeds[targetCategory]
                                                        ?: MessageNoticeFeedUiState()
                                                    val targetListState = noticeListStates.getValue(targetCategory)
                                                    MessageCenterContent(
                                                        selectedCategory = targetCategory,
                                                        feed = targetFeed,
                                                        listState = targetListState,
                                                        topInsetExtra = topContentInset + NOTIFICATION_CATEGORY_BAR_HEIGHT,
                                                        bottomInsetExtra = bottomContentInset,
                                                        requiresLogin = state.activeAccount == null,
                                                        onRefresh = {
                                                            viewModel.refreshMessageTab(
                                                                showRefreshSpinner = true,
                                                                category = targetCategory,
                                                            )
                                                        },
                                                        onLoadMore = { viewModel.loadMoreMessages(targetCategory) },
                                                        onLoginClick = { viewModel.openWebLogin(WebLoginMode.ADD_ACCOUNT) },
                                                        onNoticeOpenTarget = { notice ->
                                                            val target = notice.targetStatus
                                                            val targetMid = notice.targetMid
                                                            when {
                                                                target != null -> viewModel.openStatusDetail(
                                                                    status = target,
                                                                    anchorCommentId = notice.anchorCommentId,
                                                                    anchorRootCommentId = notice.anchorRootCommentId,
                                                                    anchorRootComment = notice.anchorRootComment,
                                                                    replaceRoot = true,
                                                                )
                                                                !targetMid.isNullOrBlank() -> viewModel.openStatusByMid(
                                                                    mid = targetMid,
                                                                    anchorCommentId = notice.anchorCommentId,
                                                                    anchorRootCommentId = notice.anchorRootCommentId,
                                                                    anchorRootComment = notice.anchorRootComment,
                                                                )
                                                                else -> onOpenUserProfile(notice.user.uid, notice.user.screenName, notice.user)
                                                            }
                                                        },
                                                        onReplyNotice = { notice ->
                                                            haptics.tick()
                                                            viewModel.openInlineNoticeReply(notice)
                                                        },
                                                        onToggleFollowNoticeUser = { notice ->
                                                            if (notice.isFollowing) {
                                                                pendingUnfollowNotice = notice
                                                            } else {
                                                                viewModel.toggleFollowFromNotice(notice)
                                                            }
                                                        },
                                                        onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                                        onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                                        onTopicClick = { topic -> onOpenSearch("#$topic#") },
                                                        onLinkClick = onOpenLink,
                                                        onMediaClick = { items, idx -> viewModel.openMedia(items, idx) },
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    BottomDockTab.MINE -> MineTabContent(
                                        activeAccount = state.activeAccount,
                                        accountCount = state.accounts.size,
                                        themeMode = state.preferences.themeMode,
                                        draftCount = state.draftCount,
                                        blacklistCount = state.blacklistRules.size,
                                        mineMenuItems = state.preferences.mineMenuItems,
                                        listState = mineListState,
                                        topInsetExtra = topContentInset,
                                        bottomInsetExtra = bottomContentInset,
                                        onOpenAccountManager = viewModel::openAccountManager,
                                        onOpenMyProfile = ::openMyProfile,
                                        onOpenFavorites = onOpenFavorites,
                                        onOpenSuperTopics = onOpenSuperTopicList,
                                        onOpenDraftBox = onOpenDraftBox,
                                        onOpenHistory = { viewModel.setHistorySheetVisible(true) },
                                        onOpenGroupPicker = { viewModel.setGroupPickerVisible(true) },
                                        onOpenQrScanner = onOpenQrScanner,
                                        onOpenBlacklist = { viewModel.setBlacklistSheetVisible(true) },
                                        onSetThemeMode = viewModel::setThemeMode,
                                        onOpenSettings = onOpenSettings,
                                        onShowMessage = { msg ->
                                            scope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(msg)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        val barsShown = !autoHideBars || chromeBarsVisible
                        val followingAnchorCenterXPxState = remember { mutableFloatStateOf(0f) }
                        val commentsTabCenterXPxState = remember { mutableFloatStateOf(0f) }
                        val mentionsTabCenterXPxState = remember { mutableFloatStateOf(0f) }
                        val showNoticeCategoryBar = activeDockTab == BottomDockTab.NOTIFICATIONS &&
                            dmState.selectedSubTab == NotificationSubTab.NOTICES

                        // Minimalist Top Header (54dp) + optional 4-slot Notification Category Bar (54dp),
                        // auto-hiding together seamlessly on scroll.
                        androidx.compose.animation.AnimatedVisibility(
                            visible = barsShown,
                            enter = FolioMotion.chromeTopEnter(),
                            exit = FolioMotion.chromeTopExit(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .zIndex(25f),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                MinimalHomeTopBar(
                                    activeDockTab = activeDockTab,
                                    isHotSelected = state.selectedTab == HomeTab.HOT,
                                    feedSubPagePositionProvider = {
                                        if (feedSubPageCount > 1) {
                                            (feedSubPagerState.currentPage + feedSubPagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                                        } else {
                                            0f
                                        }
                                    },
                                    hideHotTab = state.preferences.hideHotTab,
                                    notificationSubTab = dmState.selectedSubTab,
                                    notifSubPagePositionProvider = {
                                        (notifSubPagerState.currentPage + notifSubPagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
                                    },
                                    hasUnreadNotice = unreadBadgeStyle != UnreadBadgeStyle.HIDDEN && filteredInteractUnread > 0,
                                    hasUnreadDm = unreadBadgeStyle != UnreadBadgeStyle.HIDDEN &&
                                        UnreadBadgeCategory.DM.key in badgeCategories &&
                                        (filteredDmUnread > 0 || hasLocalDmUnread),
                                    currentGroup = state.currentGroup,
                                    isOnline = state.isOnline,
                                    onSelectFollowing = {
                                        if (state.selectedTab == HomeTab.WEIBO) {
                                            groupPopoverOpen = !groupPopoverOpen
                                            haptics.tick()
                                        } else {
                                            groupPopoverOpen = false
                                            haptics.tick()
                                            val ls = listStateFor(HomeTab.WEIBO)
                                            viewModel.selectTab(HomeTab.WEIBO, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                                        }
                                    },
                                    onSelectHot = {
                                        groupPopoverOpen = false
                                        if (state.selectedTab != HomeTab.HOT) {
                                            haptics.tick()
                                            val ls = listStateFor(HomeTab.HOT)
                                            viewModel.selectTab(HomeTab.HOT, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                                        } else {
                                            val ls = listStateFor(HomeTab.HOT)
                                            viewModel.selectTab(HomeTab.HOT, ls.firstVisibleItemIndex, ls.firstVisibleItemScrollOffset)
                                        }
                                    },
                                    onSelectNoticeSubTab = {
                                        haptics.tick()
                                        viewModel.selectNotificationSubTab(NotificationSubTab.NOTICES)
                                    },
                                    onSelectDmSubTab = {
                                        haptics.tick()
                                        noticePopoverTab = null
                                        viewModel.selectNotificationSubTab(NotificationSubTab.DIRECT_MESSAGES)
                                    },
                                    onStartDirectMessageClick = {
                                        haptics.tick()
                                        viewModel.openStartChatSheet()
                                    },
                                    onDoubleTap = viewModel::onTopBarDoubleTap,
                                    onSearchClick = { onOpenSearch("") },
                                    onFollowingAnchorCenterX = { followingAnchorCenterXPxState.floatValue = it },
                                )

                                if (showNoticeCategoryBar) {
                                    NotificationCategoryBar(
                                        selectedCategory = state.messageCategory,
                                        commentSubCategory = state.commentSubCategory,
                                        mentionSubCategory = state.mentionSubCategory,
                                        unreadSummary = state.unreadSummary,
                                        unreadBadgeStyle = unreadBadgeStyle,
                                        enabledBadgeCategories = badgeCategories,
                                        openPopoverTab = noticePopoverTab,
                                        onPrimaryTabClick = { tab ->
                                            val currentPrimary = resolvePrimaryTab(state.messageCategory)
                                            if (currentPrimary == tab) {
                                                if (hasSubFilter(tab)) {
                                                    haptics.tick()
                                                    noticePopoverTab = if (noticePopoverTab == tab) null else tab
                                                } else {
                                                    haptics.tick()
                                                    noticePopoverTab = null
                                                    val ls = noticeListStates.getValue(state.messageCategory)
                                                    scope.launch { ls.animateScrollToItem(0) }
                                                }
                                            } else {
                                                haptics.tick()
                                                noticePopoverTab = null
                                                viewModel.selectPrimaryNotificationTab(tab)
                                            }
                                        },
                                        onTabCenterXChanged = { tab, rootCenterX ->
                                            when (tab) {
                                                NotificationPrimaryTab.COMMENTS -> commentsTabCenterXPxState.floatValue = rootCenterX
                                                NotificationPrimaryTab.MENTIONS -> mentionsTabCenterXPxState.floatValue = rootCenterX
                                                else -> Unit
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        // Status bar backdrop scrim so scrolled content never collides visually with status bar
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth()
                                .height(statusBarTop)
                                .background(tokens.canvas.copy(alpha = 0.92f))
                                .zIndex(28f),
                        )

                        // New-weibo count pill when refresh-keep-position is enabled
                        androidx.compose.animation.AnimatedVisibility(
                            visible = activeDockTab == BottomDockTab.FEED &&
                                state.selectedTab == HomeTab.WEIBO &&
                                state.pendingNewWeiboCount > 0,
                            enter = FolioMotion.pillBannerEnter(),
                            exit = FolioMotion.pillBannerExit(),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = topContentInset + 10.dp)
                                .zIndex(23f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .folioRaisedSurface(
                                        shape = CircleShape,
                                        backgroundColor = tokens.inkPrimary,
                                        borderColor = Color.Transparent,
                                        elevation = 4.dp,
                                    )
                                    .clickable {
                                        haptics.tick()
                                        viewModel.clearPendingNewWeiboCount()
                                        scope.launch { weiboListState.animateScrollToItem(0) }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accent),
                                )
                                Text(
                                    text = "有 ${state.pendingNewWeiboCount} 条新微博 · 点击查看",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = tokens.canvas,
                                )
                            }
                        }

                        // Frosted Group Popover anchored below "关注" (single-driver interruptible spring)
                        val popoverVisible = groupPopoverOpen && activeDockTab == BottomDockTab.FEED
                        val popoverProgress = remember { Animatable(0f) }
                        var popoverOpening by remember { mutableStateOf(true) }

                        LaunchedEffect(popoverVisible) {
                            if (popoverVisible) {
                                popoverOpening = true
                                val launchV = if (popoverProgress.value < 0.85f) {
                                    maxOf(popoverProgress.velocity, FolioMotion.PopoverOpenLaunchVelocity)
                                } else {
                                    popoverProgress.velocity
                                }
                                popoverProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = FolioMotion.popoverOpenFloatSpring(),
                                    initialVelocity = launchV,
                                )
                            } else {
                                popoverOpening = false
                                if (popoverProgress.value > 0.001f) {
                                    popoverProgress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = FolioMotion.popoverCloseFloatSpring(),
                                        initialVelocity = popoverDismissLaunchVelocity(popoverProgress.value),
                                    )
                                }
                            }
                        }

                        val isPopoverAnimating by remember {
                            derivedStateOf { popoverProgress.value > 0.004f }
                        }
                        val isPopoverMounted = popoverVisible || isPopoverAnimating

                        if (isPopoverMounted) {
                            val scrimIsDark = tokens.isDark
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(24f)
                                    .drawBehind {
                                        val frame = computePopoverMotionFrame(
                                            progress = popoverProgress.value,
                                            isOpening = popoverOpening,
                                            isDark = scrimIsDark,
                                            maxRisePx = 0f,
                                            contentDriftPx = 0f,
                                        )
                                        if (frame.scrimAlpha > 0f) {
                                            drawRect(Color.Black.copy(alpha = frame.scrimAlpha))
                                        }
                                    }
                                    .then(
                                        if (popoverVisible) {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = { groupPopoverOpen = false },
                                            )
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = tokens.gutter, top = topContentInset + 4.dp)
                                    .zIndex(26f),
                            ) {
                                GroupFilterPopover(
                                    groups = state.visibleGroups,
                                    currentGroup = state.currentGroup,
                                    backdropLayer = backdropLayer,
                                    stageRootOffsetProvider = { stageRootOffsetState.value },
                                    progressProvider = { popoverProgress.value },
                                    isOpeningProvider = { popoverOpening },
                                    anchorCenterXPxProvider = { followingAnchorCenterXPxState.floatValue },
                                    interactive = popoverVisible,
                                    onBackdropConsumerChanged = registerBackdropConsumer,
                                    onSelectGroup = { group ->
                                        groupPopoverOpen = false
                                        viewModel.selectGroup(group)
                                    },
                                    onEditGroups = {
                                        groupPopoverOpen = false
                                        onOpenGroupManager()
                                    },
                                )
                            }
                        }

                        // Frosted Notification Sub-Filter Popover (评论 / @我)
                        val activeNoticePopoverTab = noticePopoverTab.takeIf { showNoticeCategoryBar && barsShown }
                        var lastRenderedNoticePopoverTab by remember { mutableStateOf(NotificationPrimaryTab.COMMENTS) }
                        if (activeNoticePopoverTab != null) {
                            lastRenderedNoticePopoverTab = activeNoticePopoverTab
                        }
                        val noticePopoverVisible = activeNoticePopoverTab != null
                        val noticePopoverProgress = remember { Animatable(0f) }
                        var noticePopoverOpening by remember { mutableStateOf(true) }

                        LaunchedEffect(noticePopoverVisible) {
                            if (noticePopoverVisible) {
                                noticePopoverOpening = true
                                val launchV = if (noticePopoverProgress.value < 0.85f) {
                                    maxOf(noticePopoverProgress.velocity, FolioMotion.PopoverOpenLaunchVelocity)
                                } else {
                                    noticePopoverProgress.velocity
                                }
                                noticePopoverProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = FolioMotion.popoverOpenFloatSpring(),
                                    initialVelocity = launchV,
                                )
                            } else {
                                noticePopoverOpening = false
                                if (noticePopoverProgress.value > 0.001f) {
                                    noticePopoverProgress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = FolioMotion.popoverCloseFloatSpring(),
                                        initialVelocity = popoverDismissLaunchVelocity(noticePopoverProgress.value),
                                    )
                                }
                            }
                        }

                        val isNoticePopoverAnimating by remember {
                            derivedStateOf { noticePopoverProgress.value > 0.004f }
                        }
                        if (noticePopoverVisible || isNoticePopoverAnimating) {
                            val scrimIsDark = tokens.isDark
                            val density = LocalDensity.current
                            val popWidthDp = 188.dp
                            val popWidthPx = with(density) { popWidthDp.roundToPx() }
                            val edgeMarginPx = with(density) { 16.dp.roundToPx() }
                            val topOffsetPx = with(density) { (topContentInset + NOTIFICATION_CATEGORY_BAR_HEIGHT + 4.dp).roundToPx() }
                            val tabForPopover = activeNoticePopoverTab ?: lastRenderedNoticePopoverTab

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(24f)
                                    .drawBehind {
                                        val frame = computePopoverMotionFrame(
                                            progress = noticePopoverProgress.value,
                                            isOpening = noticePopoverOpening,
                                            isDark = scrimIsDark,
                                            maxRisePx = 0f,
                                            contentDriftPx = 0f,
                                        )
                                        if (frame.scrimAlpha > 0f) {
                                            drawRect(Color.Black.copy(alpha = frame.scrimAlpha))
                                        }
                                    }
                                    .then(
                                        if (noticePopoverVisible) {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = { noticePopoverTab = null },
                                            )
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset {
                                        val anchorRootX = when (tabForPopover) {
                                            NotificationPrimaryTab.COMMENTS -> commentsTabCenterXPxState.floatValue
                                            NotificationPrimaryTab.MENTIONS -> mentionsTabCenterXPxState.floatValue
                                            else -> 0f
                                        }
                                        val localCenterX = anchorRootX - stageRootOffsetState.value.x
                                        val stageW = stageWidthPxState.intValue
                                        val desiredX = (localCenterX - popWidthPx / 2f).roundToInt()
                                        val maxX = (stageW - popWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                                        val clampedX = if (anchorRootX > 0f && stageW > 0) {
                                            desiredX.coerceIn(edgeMarginPx, maxX)
                                        } else {
                                            edgeMarginPx
                                        }
                                        IntOffset(clampedX, topOffsetPx)
                                    }
                                    .zIndex(26f),
                            ) {
                                NotificationSubFilterPopover(
                                    primaryTab = tabForPopover,
                                    selectedCategory = state.messageCategory,
                                    unreadSummary = state.unreadSummary,
                                    unreadBadgeStyle = unreadBadgeStyle,
                                    enabledBadgeCategories = badgeCategories,
                                    popoverWidth = popWidthDp,
                                    backdropLayer = backdropLayer,
                                    stageRootOffsetProvider = { stageRootOffsetState.value },
                                    progressProvider = { noticePopoverProgress.value },
                                    isOpeningProvider = { noticePopoverOpening },
                                    interactive = noticePopoverVisible,
                                    onBackdropConsumerChanged = registerBackdropConsumer,
                                    onSelectCategory = { subCat ->
                                        noticePopoverTab = null
                                        viewModel.selectMessageCategory(subCat)
                                    },
                                )
                            }
                        }

                        // Bottom Floating Layer: Snackbar + Floating FAB + Floating Frosted Pill Dock
                        val inlineReplyNotice = state.inlineReplyNotice
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .zIndex(20f),
                            horizontalAlignment = Alignment.End,
                        ) {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = tokens.gutter)
                                    .then(
                                        if (!barsShown || useNavigationRail) Modifier.navigationBarsPadding() else Modifier,
                                    ),
                            )

                            // Floating bottom-right + / Compose CTA button (matches original position!)
                            AnimatedVisibility(
                                visible = barsShown &&
                                    inlineReplyNotice == null &&
                                    !mineTabSelected &&
                                    !(activeDockTab == BottomDockTab.NOTIFICATIONS &&
                                        dmState.selectedSubTab == NotificationSubTab.DIRECT_MESSAGES),
                                enter = FolioMotion.fabEnter(),
                                exit = FolioMotion.fabExit(),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = tokens.gutter, bottom = 14.dp)
                                        .then(if (useNavigationRail) Modifier.navigationBarsPadding() else Modifier),
                                ) {
                                    HomeFab(
                                        fabMode = state.preferences.fabMode,
                                        onSwitchGroup = { viewModel.setGroupPickerVisible(true) },
                                        onRefresh = { viewModel.refreshTab(state.selectedTab) },
                                        onCompose = onOpenComposer,
                                    )
                                }
                            }

                            // Floating Frosted Pill Bottom Dock (NO solid plate, NO top divider)
                            AnimatedVisibility(
                                visible = !useNavigationRail && barsShown && inlineReplyNotice == null,
                                enter = FolioMotion.chromeBottomEnter(),
                                exit = FolioMotion.chromeBottomExit(),
                            ) {
                                FloatingBottomDock(
                                    selectedTab = activeDockTab,
                                    pagePositionProvider = {
                                        (homePagerState.currentPage + homePagerState.currentPageOffsetFraction).coerceIn(0f, 2f)
                                    },
                                    unreadCount = filteredTotalUnread,
                                    unreadBadgeStyle = unreadBadgeStyle,
                                    backdropLayer = backdropLayer,
                                    stageRootOffsetProvider = { stageRootOffsetState.value },
                                    onBackdropConsumerChanged = registerBackdropConsumer,
                                    onSelectTab = { tab, suppressHaptic -> selectDockTab(tab, suppressHaptic) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(start = tokens.gutter, end = tokens.gutter, bottom = 10.dp),
                                )
                            }
                        }

                        // Inline Frosted Quick-Reply Capsule for comment/@comment notifications
                        inlineReplyNotice?.let { notice ->
                            DisposableEffect(Unit) {
                                registerBackdropConsumer(true)
                                onDispose { registerBackdropConsumer(false) }
                            }
                            val latestDraftText by rememberUpdatedState(state.inlineReplyText)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(34f),
                            ) {
                                FolioCommentCapsuleOverlay(
                                    expanded = true,
                                    text = state.inlineReplyText,
                                    onTextChange = viewModel::updateInlineNoticeReplyText,
                                    alsoToggleLabel = "同时转发",
                                    alsoChecked = state.inlineReplyAlsoRepost,
                                    onAlsoCheckedChange = viewModel::setInlineNoticeReplyAlsoRepost,
                                    quotePrefix = "回复 @${notice.user.screenName}：",
                                    quoteBody = notice.textPlain.ifBlank { notice.replySnippet },
                                    quoteIsRepost = false,
                                    canClearQuote = false,
                                    collapsedPlaceholder = "写下你的回复…",
                                    expandedPlaceholder = "回复 @${notice.user.screenName}…",
                                    currentAccountAvatarUrl = state.activeAccount?.avatarUrl,
                                    currentAccountName = state.activeAccount?.screenName,
                                    submitLabel = "发送",
                                    isSubmitting = state.isSubmittingInlineReply,
                                    focusTriggerKey = notice.id,
                                    backdropLayer = backdropLayer,
                                    stageRootOffsetProvider = { stageRootOffsetState.value },
                                    showCollapsedActions = false,
                                    onExpand = {},
                                    onDismiss = viewModel::dismissInlineNoticeReply,
                                    onSubmit = viewModel::submitInlineNoticeReply,
                                    onOpenFullComposer = {
                                        val draft = latestDraftText
                                        val target = notice.targetStatus
                                        val targetMid = notice.targetMid
                                        if (target != null) {
                                            val seedComment = notice.anchorCommentId?.let { cid ->
                                                WeiboComment(
                                                    id = cid,
                                                    mid = cid,
                                                    textPlain = notice.textPlain,
                                                    user = notice.user,
                                                )
                                            }
                                            onOpenCommentComposer(target, seedComment, draft)
                                        } else if (!targetMid.isNullOrBlank()) {
                                            viewModel.openStatusByMid(targetMid, notice.anchorCommentId)
                                        }
                                    },
                                    enableBackHandler = true,
                                    imeAlreadyLiftedByHost = false,
                                )
                            }
                        }
                    }

                    if (useDualPane) {
                        VerticalDivider(thickness = 0.75.dp, color = tokens.hairline)
                        Box(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .background(tokens.canvas),
                        ) {
                            val activeDetail = state.detailStack.lastOrNull()
                            if (activeDetail != null) {
                                val controller = remember(activeDetail.mid) {
                                    viewModel.getOrCreateDetailController(activeDetail)
                                }
                                StatusDetailScreen(
                                    controller = controller,
                                    currentAccountUid = state.activeAccount?.uid,
                                    currentAccountAvatarUrl = state.activeAccount?.avatarUrl,
                                    currentAccountName = state.activeAccount?.screenName,
                                    showFastRepost = state.preferences.showFastRepost,
                                    detailSwipeTabsEnabled = state.preferences.detailSwipeTabsEnabled,
                                    isEmbeddedPane = state.detailStack.size <= 1,
                                    onBack = viewModel::popStatusDetail,
                                    onOpenMedia = { items, idx -> viewModel.openMedia(items, idx, activeDetail.user.screenName) },
                                    onOpenArticle = viewModel::openArticle,
                                    onOpenRetweet = { rt -> viewModel.openStatusDetail(rt) },
                                    onToggleLike = viewModel::toggleLike,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onCopyText = { txt ->
                                        clipboardManager.setText(AnnotatedString(txt))
                                        viewModel.notifyMessage("已复制正文内容")
                                    },
                                    onSearchKeyword = { kw -> onOpenSearch(kw) },
                                    onBlockUser = viewModel::blockUser,
                                    onBlockSource = viewModel::blockSource,
                                    onQuickKeywordBlock = viewModel::openQuickKeywordDialog,
                                    onOpenFullCommentComposer = onOpenCommentComposer,
                                    onOpenFullRepostComposer = onOpenRepostComposer,
                                    onOpenUserProfile = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                    onOpenMention = { nick -> onOpenUserProfile(null, nick, null) },
                                    onOpenTopic = { topic -> onOpenSearch("#$topic#") },
                                    onOpenLink = onOpenLink,
                                    onToast = viewModel::notifyMessage,
                                    subCommentGalleryContent = { items, idx, dismiss ->
                                        MediaGalleryOverlay(
                                            items = items,
                                            initialIndex = idx,
                                            imageQualityTier = effectiveImageTier,
                                            saveOriginalByDefault = state.preferences.saveOriginalImageByDefault,
                                            okHttpClient = imageOkHttpClient,
                                            onOpenVideo = { video ->
                                                if (viewModel.openVideo(video, skipOpenTransition = true)) {
                                                    dismiss()
                                                }
                                            },
                                            onDismiss = dismiss,
                                        )
                                    },
                                )
                            } else {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(24.dp),
                                    ) {
                                        Text(
                                            text = "大屏双栏阅读模式",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = tokens.inkPrimary,
                                        )
                                        Text(
                                            text = "点击左侧任意微博查看完整正文与评论",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.inkSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Single-pane fullscreen Status Detail stack with unified depth parallax & predictive back
                val detailTarget = if (!useDualPane) state.detailStack else emptyList()
                FolioPredictiveStack(
                    items = detailTarget,
                    itemKey = { it.mid },
                    styleOf = { FolioPageStyle.PUSH },
                    backEnabled = state.activeVideoItem == null && state.galleryItems.isEmpty() && state.activeArticleUrl == null,
                    onPop = viewModel::popStatusDetail,
                    onRootCoverChange = { depth, _ -> detailCoverDepthState.floatValue = depth },
                ) { activeDetail ->
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = tokens.canvas,
                    ) {
                        val controller = remember(activeDetail.mid) {
                            viewModel.getOrCreateDetailController(activeDetail)
                        }
                        StatusDetailScreen(
                            controller = controller,
                            currentAccountUid = state.activeAccount?.uid,
                            currentAccountAvatarUrl = state.activeAccount?.avatarUrl,
                            currentAccountName = state.activeAccount?.screenName,
                            showFastRepost = state.preferences.showFastRepost,
                            detailSwipeTabsEnabled = state.preferences.detailSwipeTabsEnabled,
                            isEmbeddedPane = false,
                            snackbarHostState = snackbarHostState,
                            onBack = viewModel::popStatusDetail,
                            onOpenMedia = { items, idx -> viewModel.openMedia(items, idx, activeDetail.user.screenName) },
                            onOpenArticle = viewModel::openArticle,
                            onOpenRetweet = { rt -> viewModel.openStatusDetail(rt) },
                            onToggleLike = viewModel::toggleLike,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onCopyText = { txt ->
                                clipboardManager.setText(AnnotatedString(txt))
                                viewModel.notifyMessage("已复制正文内容")
                            },
                            onSearchKeyword = { kw -> onOpenSearch(kw) },
                            onBlockUser = viewModel::blockUser,
                            onBlockSource = viewModel::blockSource,
                            onQuickKeywordBlock = viewModel::openQuickKeywordDialog,
                            onOpenFullCommentComposer = onOpenCommentComposer,
                            onOpenFullRepostComposer = onOpenRepostComposer,
                            onOpenUserProfile = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                            onOpenMention = { nick -> onOpenUserProfile(null, nick, null) },
                            onOpenTopic = { topic -> onOpenSearch("#$topic#") },
                            onOpenLink = onOpenLink,
                            onToast = viewModel::notifyMessage,
                            subCommentGalleryContent = { items, idx, dismiss ->
                                MediaGalleryOverlay(
                                    items = items,
                                    initialIndex = idx,
                                    imageQualityTier = effectiveImageTier,
                                    saveOriginalByDefault = state.preferences.saveOriginalImageByDefault,
                                    okHttpClient = imageOkHttpClient,
                                    onOpenVideo = { video ->
                                        if (viewModel.openVideo(video, skipOpenTransition = true)) {
                                            dismiss()
                                        }
                                    },
                                    onDismiss = dismiss,
                                )
                            },
                        )
                    }
                }
            }

        // Bottom sheets & Dialogs
        if (state.showAccountManager) {
            AccountManagerSheet(
                accounts = state.accounts,
                onSwitchAccount = viewModel::switchAccount,
                onAddAccount = { viewModel.openWebLogin(WebLoginMode.ADD_ACCOUNT) },
                onReauthActive = { viewModel.openWebLogin(WebLoginMode.REAUTH) },
                onRemoveAccount = viewModel::removeAccount,
                onDismiss = viewModel::closeAccountManager,
            )
        }

        if (dmState.showStartChatSheet) {
            StartDirectMessageSheet(
                state = dmState.startChatState,
                onQueryChange = viewModel::updateStartChatQuery,
                onSearchRemote = viewModel::searchUsersForStartChat,
                onSelectUser = { user ->
                    viewModel.closeStartChatSheet()
                    onOpenDirectMessage(user, false)
                },
                onDismiss = viewModel::closeStartChatSheet,
            )
        }

        if (state.showGroupPicker) {
            GroupPickerSheet(
                groups = state.visibleGroups,
                currentGroup = state.currentGroup,
                onSelectGroup = { group ->
                    viewModel.selectGroup(group)
                    if (mineTabSelected || state.selectedTab != HomeTab.WEIBO) {
                        selectDockTab(BottomDockTab.FEED)
                        viewModel.selectTabIndex(HomeTab.WEIBO.index)
                    }
                },
                onEditGroups = {
                    viewModel.setGroupPickerVisible(false)
                    onOpenGroupManager()
                },
                onDismiss = { viewModel.setGroupPickerVisible(false) },
            )
        }

        pendingUnfollowNotice?.let { notice ->
            FolioUnfollowConfirmDialog(
                screenName = notice.user.screenName,
                onConfirm = {
                    pendingUnfollowNotice = null
                    viewModel.toggleFollowFromNotice(notice)
                },
                onDismiss = { pendingUnfollowNotice = null },
            )
        }

        if (state.showUnreadGroupDialog) {
            AlertDialog(
                onDismissRequest = viewModel::dismissUnreadGroupDialog,
                title = { Text("关于“未读微博”分组") },
                text = { Text("微博官方未读池按热度与互动权重排序，而非严格时间倒序；该提示仅展示一次。") },
                confirmButton = {
                    Button(onClick = viewModel::dismissUnreadGroupDialog) { Text("知道了") }
                },
            )
        }

        if (state.showReselectHintDialog) {
            AlertDialog(
                onDismissRequest = viewModel::dismissReselectHintDialog,
                title = { Text("小技巧：重复点当前 Tab") },
                text = { Text("您刚才从下方快速回到了顶部；再次点击当前 Tab 将精确跳回刚才阅读的那一条。可在“设置与手势”中改为直接刷新。") },
                confirmButton = {
                    Button(onClick = viewModel::dismissReselectHintDialog) { Text("明白了") }
                },
            )
        }

        if (state.showBlacklistSheet) {
            BlacklistManagerSheet(
                rules = state.blacklistRules,
                onAddRule = { type, pattern -> viewModel.addBlacklistRule(type, pattern) },
                onDeleteRule = viewModel::removeBlacklistRule,
                onDismiss = { viewModel.setBlacklistSheetVisible(false) },
            )
        }

        if (state.showSearchSheet) {
            QuickSearchSheet(
                query = state.searchQuery,
                isLoading = state.searchLoading,
                results = state.searchResults,
                errorMessage = state.searchError,
                hotSearches = state.hotSearches,
                onQueryChange = viewModel::updateSearchQuery,
                onSearch = viewModel::executeSearch,
                onCardClick = { st ->
                    viewModel.closeSearchSheet()
                    viewModel.openStatusDetail(st, replaceRoot = true)
                },
                onMediaClick = { items, idx -> viewModel.openMedia(items, idx) },
                onLikeClick = viewModel::toggleLike,
                onFavoriteClick = viewModel::toggleFavorite,
                onDismiss = viewModel::closeSearchSheet,
            )
        }

        state.quickKeywordTarget?.let { target ->
            QuickKeywordBlockDialog(
                initialHint = target.textPlain.trim(),
                onConfirm = { kw -> viewModel.addBlacklistRule(BlacklistRuleType.KEYWORD, kw) },
                onDismiss = { viewModel.openQuickKeywordDialog(null) },
            )
        }

        if (state.showHistorySheet) {
            BrowseHistorySheet(
                historyItems = state.browseHistory,
                userHistoryItems = state.userHistory,
                onOpenMid = viewModel::openHistoryEntry,
                onOpenUser = { entry ->
                    viewModel.setHistorySheetVisible(false)
                    onOpenUserProfile(
                        entry.uid,
                        entry.screenName,
                        WeiboUser(uid = entry.uid, screenName = entry.screenName, avatarUrl = entry.avatarUrl),
                    )
                },
                onClearAll = viewModel::clearBrowseHistory,
                onClearUserHistory = viewModel::clearUserHistory,
                onDismiss = { viewModel.setHistorySheetVisible(false) },
            )
        }

        if (renderFullscreenMediaOverlays && state.activeArticleUrl != null) {
            LongArticleReaderScreen(
                title = state.activeArticleTitle,
                articleUrl = state.activeArticleUrl!!,
                isLoading = state.articleLoading,
                articleDetail = state.articleDetail,
                errorMessage = state.articleError,
                onRetry = viewModel::retryArticle,
                onOpenImage = { items, idx -> viewModel.openMedia(items, idx, state.activeArticleTitle) },
                onBack = viewModel::closeArticle,
            )
        }

        if (renderFullscreenMediaOverlays && state.galleryItems.isNotEmpty()) {
            MediaGalleryOverlay(
                items = state.galleryItems,
                initialIndex = state.galleryInitialIndex,
                imageQualityTier = effectiveImageTier,
                saveOriginalByDefault = state.preferences.saveOriginalImageByDefault,
                okHttpClient = imageOkHttpClient,
                onOpenVideo = { video -> viewModel.openVideo(video, skipOpenTransition = true) },
                onDismiss = viewModel::closeGallery,
            )
        }

        if (renderFullscreenMediaOverlays) {
            state.activeVideoItem?.let { video ->
                VideoPlayerOverlay(
                    videoUrl = video.videoUrl.orEmpty(),
                    videoQualities = video.videoQualities,
                    videoSubtitles = video.videoSubtitles,
                    videoKey = mediaTransitionKey(video.id, video.thumbnailUrl),
                    posterUrl = video.thumbnailUrl.ifBlank { video.largeUrl },
                    initialAspectRatio = if (video.width > 0 && video.height > 0) {
                        video.width.toFloat() / video.height.toFloat()
                    } else {
                        0f
                    },
                    title = state.activeVideoTitle,
                    skipOpenTransition = state.activeVideoSkipOpenTransition,
                    preferHighQuality = preferHighVideoQuality,
                    okHttpClient = imageOkHttpClient,
                    videoPipBridge = videoPipBridge,
                    onDismiss = viewModel::closeVideo,
                )
            }

            state.webLoginMode?.let { mode ->
                WeiboWebLoginScreen(
                    mode = mode,
                    statusMessage = state.webLoginMessage,
                    isVerifying = state.isVerifyingLogin,
                    onSubmitCookies = viewModel::submitWebLoginCookies,
                    onClose = viewModel::closeWebLogin,
                )
            }
        }
    }
}

/**
 * Minimalist 54dp top bar (zero bottom divider):
 * - Feed tab: "关注" / "热门" segment tabs with sliding 4dp red accent dot + blue circular search button on right.
 * - Notifications tab: "通知" title + blue circular search button.
 * - Mine tab: "我的" title + tactile account pill.
 */
@Composable
private fun MinimalHomeTopBar(
    activeDockTab: BottomDockTab,
    isHotSelected: Boolean,
    feedSubPagePositionProvider: () -> Float = { if (isHotSelected) 1f else 0f },
    hideHotTab: Boolean = false,
    notificationSubTab: NotificationSubTab,
    notifSubPagePositionProvider: () -> Float = { if (notificationSubTab == NotificationSubTab.DIRECT_MESSAGES) 1f else 0f },
    hasUnreadNotice: Boolean,
    hasUnreadDm: Boolean,
    currentGroup: TimelineGroup,
    isOnline: Boolean,
    onSelectFollowing: () -> Unit,
    onSelectHot: () -> Unit,
    onSelectNoticeSubTab: () -> Unit,
    onSelectDmSubTab: () -> Unit,
    onStartDirectMessageClick: () -> Unit,
    onDoubleTap: () -> Unit,
    onSearchClick: () -> Unit,
    onFollowingAnchorCenterX: (Float) -> Unit = {},
) {
    val tokens = FolioDesign.tokens

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TOP_HEADER_HEIGHT)
                .pointerInput(activeDockTab) {
                    detectTapGestures(onDoubleTap = { onDoubleTap() })
                }
                .padding(horizontal = tokens.gutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            when (activeDockTab) {
                BottomDockTab.FEED -> {
                    val followCenterXState = remember { mutableFloatStateOf(0f) }
                    val hotCenterXState = remember { mutableFloatStateOf(0f) }
                    val effectiveHot = isHotSelected && !hideHotTab

                    val followingLabel = if (currentGroup.gid == TimelineGroup.DEFAULT_ALL.gid) {
                        "关注"
                    } else {
                        currentGroup.title.take(6)
                    }

                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            val followInteraction = remember { MutableInteractionSource() }
                            val followPressed by followInteraction.collectIsPressedAsState()
                            val followPressScale by animateFloatAsState(
                                targetValue = if (followPressed) 0.94f else 1f,
                                animationSpec = FolioMotion.pressSpring(),
                                label = "followingTabPressScale",
                            )
                            Text(
                                text = followingLabel,
                                style = MaterialTheme.typography.titleLarge,
                                color = if (!effectiveHot) tokens.inkPrimary else tokens.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        val centerX = coords.positionInParent().x + coords.size.width / 2f
                                        followCenterXState.floatValue = centerX
                                        onFollowingAnchorCenterX(centerX)
                                    }
                                    .graphicsLayer {
                                        scaleX = followPressScale
                                        scaleY = followPressScale
                                        alpha = if (followPressed) 0.72f else 1f
                                    }
                                    .clickable(
                                        interactionSource = followInteraction,
                                        indication = null,
                                        onClick = onSelectFollowing,
                                    )
                                    .padding(top = 4.dp, bottom = 10.dp),
                            )

                            if (!hideHotTab) {
                                Text(
                                    text = "热门",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (effectiveHot) tokens.inkPrimary else tokens.inkSecondary,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            hotCenterXState.floatValue = coords.positionInParent().x + coords.size.width / 2f
                                        }
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onSelectHot,
                                        )
                                        .padding(top = 4.dp, bottom = 10.dp),
                                )
                            }

                            if (!isOnline) {
                                Text(
                                    text = "离线",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accent,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .graphicsLayer {
                                    val fX = followCenterXState.floatValue
                                    val hX = hotCenterXState.floatValue
                                    val dotX = when {
                                        !hideHotTab && fX > 0f && hX > 0f ->
                                            fX + (hX - fX) * feedSubPagePositionProvider().coerceIn(0f, 1f)
                                        effectiveHot -> hX
                                        else -> fX
                                    }
                                    translationX = dotX - 2.dp.toPx()
                                    translationY = (-2).dp.toPx()
                                    alpha = if (dotX > 0f) 1f else 0f
                                }
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(tokens.accent),
                        )
                    }

                    // Blue circular search button with tactile shadow
                    FolioCircleIconButton(
                        icon = Icons.Rounded.Search,
                        contentDescription = "搜索微博",
                        onClick = onSearchClick,
                        size = 38.dp,
                        iconSize = 19.dp,
                        containerColor = tokens.searchBlue,
                        pressedColor = tokens.searchBluePressed,
                        contentColor = Color.White,
                        borderColor = Color.Transparent,
                        elevation = 4.dp,
                        shadowTint = tokens.searchBlue.copy(alpha = 0.34f),
                    )
                }

                BottomDockTab.NOTIFICATIONS -> {
                    val noticeCenterXState = remember { mutableFloatStateOf(0f) }
                    val dmCenterXState = remember { mutableFloatStateOf(0f) }
                    val isDm = notificationSubTab == NotificationSubTab.DIRECT_MESSAGES

                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            Box(
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    noticeCenterXState.floatValue = coords.positionInParent().x + coords.size.width / 2f
                                },
                            ) {
                                Text(
                                    text = "通知",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (!isDm) tokens.inkPrimary else tokens.inkSecondary,
                                    modifier = Modifier
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onSelectNoticeSubTab,
                                        )
                                        .padding(top = 4.dp, bottom = 10.dp),
                                )
                                if (isDm && hasUnreadNotice) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = 4.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(tokens.semanticRed),
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    dmCenterXState.floatValue = coords.positionInParent().x + coords.size.width / 2f
                                },
                            ) {
                                Text(
                                    text = "私聊",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = if (isDm) tokens.inkPrimary else tokens.inkSecondary,
                                    modifier = Modifier
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onSelectDmSubTab,
                                        )
                                        .padding(top = 4.dp, bottom = 10.dp),
                                )
                                if (!isDm && hasUnreadDm) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 6.dp, y = 4.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(tokens.semanticRed),
                                    )
                                }
                            }

                            if (!isOnline) {
                                Text(
                                    text = "离线",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.accent,
                                    modifier = Modifier.padding(bottom = 6.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .graphicsLayer {
                                    val nX = noticeCenterXState.floatValue
                                    val dX = dmCenterXState.floatValue
                                    val dotX = when {
                                        nX > 0f && dX > 0f ->
                                            nX + (dX - nX) * notifSubPagePositionProvider().coerceIn(0f, 1f)
                                        isDm -> dX
                                        else -> nX
                                    }
                                    translationX = dotX - 2.dp.toPx()
                                    translationY = (-2).dp.toPx()
                                    alpha = if (dotX > 0f) 1f else 0f
                                }
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(tokens.accent),
                        )
                    }

                    FolioCircleIconButton(
                        icon = if (isDm) Icons.Outlined.AddComment else Icons.Rounded.Search,
                        contentDescription = if (isDm) "发起私聊" else "搜索微博",
                        onClick = if (isDm) onStartDirectMessageClick else onSearchClick,
                        size = 38.dp,
                        iconSize = 19.dp,
                        containerColor = tokens.searchBlue,
                        pressedColor = tokens.searchBluePressed,
                        contentColor = Color.White,
                        borderColor = Color.Transparent,
                        elevation = 4.dp,
                        shadowTint = tokens.searchBlue.copy(alpha = 0.34f),
                    )
                }

                BottomDockTab.MINE -> {
                    Text(
                        text = "我的",
                        style = MaterialTheme.typography.titleLarge,
                        color = tokens.inkPrimary,
                    )
                }
            }
        }
    }
}

/**
 * Anchored Frosted Group Popover (`UI_DESIGN_SYSTEM.md` §4.1):
 * 212dp wide, 16dp radius, real-time frosted backdrop blur, scrollable groups + fixed "编辑分组" action.
 */
@Composable
private fun GroupFilterPopover(
    groups: List<TimelineGroup>,
    currentGroup: TimelineGroup,
    backdropLayer: GraphicsLayer,
    stageRootOffsetProvider: () -> Offset,
    progressProvider: () -> Float,
    isOpeningProvider: () -> Boolean,
    anchorCenterXPxProvider: () -> Float,
    interactive: Boolean,
    onBackdropConsumerChanged: (Boolean) -> Unit,
    onSelectGroup: (TimelineGroup) -> Unit,
    onEditGroups: () -> Unit,
) {
    DisposableEffect(Unit) {
        onBackdropConsumerChanged(true)
        onDispose { onBackdropConsumerChanged(false) }
    }
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val isDark = tokens.isDark
    val popoverAnchorOffsetState = remember { mutableStateOf(Offset.Zero) }
    val consumeResidualScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = available

            override suspend fun onPostFling(
                consumed: Velocity,
                available: Velocity,
            ): Velocity = available
        }
    }

    // Outer stationary Box measures the un-transformed anchor offset so the frosted blur slice never lags.
    Box(
        modifier = Modifier
            .width(212.dp)
            .onGloballyPositioned { coords -> popoverAnchorOffsetState.value = coords.positionInRoot() }
            .nestedScroll(consumeResidualScroll),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val frame = computePopoverMotionFrame(
                        progress = progressProvider(),
                        isOpening = isOpeningProvider(),
                        isDark = isDark,
                        maxRisePx = 10.dp.toPx(),
                        contentDriftPx = 6.dp.toPx(),
                    )
                    val anchorX = anchorCenterXPxProvider()
                    val pivotX = if (size.width > 0f && anchorX > 0f) {
                        (anchorX / size.width).coerceIn(0.10f, 0.45f)
                    } else {
                        0.16f
                    }
                    transformOrigin = TransformOrigin(pivotX, 0f)
                    scaleX = frame.scaleX
                    scaleY = frame.scaleY
                    translationY = frame.translationYPx
                    alpha = frame.containerAlpha
                }
                .folioFrostedSurfaceShadow(cornerRadius = 16.dp),
        ) {
            FolioFrostedSurfaceBackdrop(
                backdropLayer = backdropLayer,
                backdropOffsetProvider = { popoverAnchorOffsetState.value - stageRootOffsetProvider() },
                cornerRadius = 16.dp,
                blurRadius = 24.dp,
                modifier = Modifier.matchParentSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .graphicsLayer {
                        val frame = computePopoverMotionFrame(
                            progress = progressProvider(),
                            isOpening = isOpeningProvider(),
                            isDark = isDark,
                            maxRisePx = 10.dp.toPx(),
                            contentDriftPx = 6.dp.toPx(),
                        )
                        alpha = frame.contentAlpha
                        translationY = frame.contentTranslationYPx
                    }
                    .padding(6.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 312.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    groups.forEach { group ->
                        val selected = group.gid == currentGroup.gid
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .clickable(enabled = interactive) {
                                    haptics.tick()
                                    onSelectGroup(group)
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = group.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = tokens.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accent),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = tokens.hairline,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .clickable(enabled = interactive) {
                            haptics.tick()
                            onEditGroups()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = tokens.searchBlue,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "编辑分组",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                        color = tokens.searchBlue,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationSubFilterPopover(
    primaryTab: NotificationPrimaryTab,
    selectedCategory: MessageCategory,
    unreadSummary: com.folio.core.network.UnreadCountSummary,
    unreadBadgeStyle: UnreadBadgeStyle,
    enabledBadgeCategories: Set<String>,
    popoverWidth: Dp,
    backdropLayer: GraphicsLayer,
    stageRootOffsetProvider: () -> Offset,
    progressProvider: () -> Float,
    isOpeningProvider: () -> Boolean,
    interactive: Boolean,
    onBackdropConsumerChanged: (Boolean) -> Unit,
    onSelectCategory: (MessageCategory) -> Unit,
) {
    DisposableEffect(Unit) {
        onBackdropConsumerChanged(true)
        onDispose { onBackdropConsumerChanged(false) }
    }
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val isDark = tokens.isDark
    val popoverAnchorOffsetState = remember { mutableStateOf(Offset.Zero) }
    val options = subCategoriesFor(primaryTab)

    // Outer stationary Box measures the un-transformed anchor offset so the frosted blur slice never lags.
    Box(
        modifier = Modifier
            .width(popoverWidth)
            .onGloballyPositioned { coords -> popoverAnchorOffsetState.value = coords.positionInRoot() },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val frame = computePopoverMotionFrame(
                        progress = progressProvider(),
                        isOpening = isOpeningProvider(),
                        isDark = isDark,
                        maxRisePx = 10.dp.toPx(),
                        contentDriftPx = 6.dp.toPx(),
                    )
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    scaleX = frame.scaleX
                    scaleY = frame.scaleY
                    translationY = frame.translationYPx
                    alpha = frame.containerAlpha
                }
                .folioFrostedSurfaceShadow(cornerRadius = 16.dp),
        ) {
            FolioFrostedSurfaceBackdrop(
                backdropLayer = backdropLayer,
                backdropOffsetProvider = { popoverAnchorOffsetState.value - stageRootOffsetProvider() },
                cornerRadius = 16.dp,
                blurRadius = 24.dp,
                modifier = Modifier.matchParentSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .graphicsLayer {
                        val frame = computePopoverMotionFrame(
                            progress = progressProvider(),
                            isOpening = isOpeningProvider(),
                            isDark = isDark,
                            maxRisePx = 10.dp.toPx(),
                            contentDriftPx = 6.dp.toPx(),
                        )
                        alpha = frame.contentAlpha
                        translationY = frame.contentTranslationYPx
                    }
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                options.forEach { category ->
                    val selected = category == selectedCategory
                    val count = unreadCountForCategory(category, unreadSummary, enabledBadgeCategories)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) tokens.surface.copy(alpha = 0.72f) else Color.Transparent)
                            .clickable(enabled = interactive) {
                                haptics.tick()
                                onSelectCategory(category)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = tokens.inkPrimary,
                                maxLines = 1,
                            )
                            NoticeUnreadBadge(
                                count = count,
                                style = unreadBadgeStyle,
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "已选中",
                                tint = tokens.accent,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Resolves the floating dock pill's horizontal position without snapping back to the old
 * pager index during the handoff between finger release and pager settle.
 */
internal fun resolveDockPillPosition(
    isDragging: Boolean,
    dragPosition: Float,
    isSettlingFromDrag: Boolean,
    settlingPosition: Float,
    pagerPosition: Float,
): Float = when {
    isDragging -> dragPosition
    isSettlingFromDrag -> settlingPosition
    else -> pagerPosition
}

/**
 * Floating Frosted Pill Bottom Dock (`UI_DESIGN_SYSTEM.md` §3.3):
 * 54dp pill, 4dp inset, sliding raised white/dark active capsule, zero solid backdrop plate.
 */
@Composable
private fun FloatingBottomDock(
    selectedTab: BottomDockTab,
    pagePositionProvider: () -> Float,
    unreadCount: Int,
    unreadBadgeStyle: UnreadBadgeStyle = UnreadBadgeStyle.DOT_ONLY,
    backdropLayer: GraphicsLayer,
    stageRootOffsetProvider: () -> Offset,
    onBackdropConsumerChanged: (Boolean) -> Unit,
    onSelectTab: (BottomDockTab, suppressHaptic: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val density = LocalDensity.current
    val dockScope = rememberCoroutineScope()
    val tabs = BottomDockTab.entries
    val dockRootOffsetState = remember { mutableStateOf(Offset.Zero) }
    val settlingPillAnim = remember { Animatable(selectedTab.index.toFloat()) }
    var isDraggingPill by remember { mutableStateOf(false) }
    var dragPillPosition by remember { mutableFloatStateOf(selectedTab.index.toFloat()) }
    var dragHoveredIndex by remember { mutableIntStateOf(selectedTab.index) }
    var isSettlingFromDrag by remember { mutableStateOf(false) }
    var settleAnimReady by remember { mutableStateOf(false) }
    var pendingSettleStartPos by remember { mutableFloatStateOf(selectedTab.index.toFloat()) }
    var settleTargetIndex by remember { mutableIntStateOf(selectedTab.index) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var settleGeneration by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onBackdropConsumerChanged(true)
        onDispose {
            settleGeneration += 1
            settleJob?.cancel()
            settleJob = null
            onBackdropConsumerChanged(false)
        }
    }

    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)
    val currentHaptics by rememberUpdatedState(haptics)
    val currentPagePositionProvider by rememberUpdatedState(pagePositionProvider)

    fun startSettleAnimation(releasePos: Float, targetIdx: Int) {
        val myGen = settleGeneration + 1
        settleGeneration = myGen
        pendingSettleStartPos = releasePos
        settleAnimReady = false
        settleTargetIndex = targetIdx
        isSettlingFromDrag = true
        isDraggingPill = false
        settleJob?.cancel()
        settleJob = dockScope.launch {
            try {
                settlingPillAnim.snapTo(releasePos)
                settleAnimReady = true
                settlingPillAnim.animateTo(
                    targetValue = targetIdx.toFloat(),
                    animationSpec = FolioMotion.pagerSpring(),
                )
                withTimeoutOrNull(450L) {
                    snapshotFlow {
                        abs(currentPagePositionProvider() - targetIdx.toFloat()) < 0.01f
                    }.first { it }
                }
            } finally {
                if (settleGeneration == myGen) {
                    isSettlingFromDrag = false
                    settleAnimReady = false
                }
            }
        }
    }

    val pillScale by animateFloatAsState(
        targetValue = if (isDraggingPill) 1.045f else 1f,
        animationSpec = FolioMotion.microSpring(),
        label = "dockPillDragScale",
    )

    Box(
        modifier = modifier
            .height(54.dp)
            .onGloballyPositioned { coords -> dockRootOffsetState.value = coords.positionInRoot() }
            .folioFrostedDockShadow(),
    ) {
        FolioFrostedDockBackdrop(
            backdropLayer = backdropLayer,
            backdropOffsetProvider = { dockRootOffsetState.value - stageRootOffsetProvider() },
            modifier = Modifier.matchParentSize(),
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        ) {
            val segmentWidth = maxWidth / tabs.size
            val segmentWidthPx = with(density) { segmentWidth.toPx() }
            val dragSlopPx = with(density) { 8.dp.toPx() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(tabs.size, segmentWidthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (segmentWidthPx <= 0f) return@awaitEachGesture
                            val startX = down.position.x
                            val startTabIdx = (startX / segmentWidthPx).toInt().coerceIn(0, tabs.lastIndex)
                            var dragging = false
                            var totalDx = 0f
                            var hoveredIdx = currentSelectedTab.index
                            val pointerId = down.id

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed) {
                                    break
                                }
                                val delta = change.positionChange()
                                totalDx += delta.x
                                if (!dragging && abs(totalDx) > dragSlopPx) {
                                    dragging = true
                                    settleGeneration += 1
                                    settleJob?.cancel()
                                    settleJob = null
                                    isSettlingFromDrag = false
                                    settleAnimReady = false
                                    isDraggingPill = true
                                    val initialPos = ((change.position.x - segmentWidthPx / 2f) / segmentWidthPx)
                                        .coerceIn(0f, (tabs.size - 1).toFloat())
                                    hoveredIdx = initialPos.roundToInt()
                                    dragHoveredIndex = hoveredIdx
                                    dragPillPosition = initialPos
                                    if (hoveredIdx != currentSelectedTab.index) {
                                        currentHaptics.tick()
                                    }
                                }
                                if (dragging) {
                                    change.consume()
                                    val clampedPos = ((change.position.x - segmentWidthPx / 2f) / segmentWidthPx)
                                        .coerceIn(0f, (tabs.size - 1).toFloat())
                                    dragPillPosition = clampedPos
                                    val nextHovered = clampedPos.roundToInt().coerceIn(0, tabs.lastIndex)
                                    if (nextHovered != hoveredIdx) {
                                        hoveredIdx = nextHovered
                                        dragHoveredIndex = nextHovered
                                        currentHaptics.tick()
                                    }
                                }
                            }

                            if (dragging) {
                                val releasePos = dragPillPosition
                                val targetIdx = hoveredIdx.coerceIn(0, tabs.lastIndex)
                                val targetTab = tabs[targetIdx]
                                startSettleAnimation(releasePos = releasePos, targetIdx = targetIdx)
                                if (targetTab != currentSelectedTab) {
                                    currentOnSelectTab(targetTab, true)
                                }
                            } else {
                                settleGeneration += 1
                                settleJob?.cancel()
                                settleJob = null
                                isSettlingFromDrag = false
                                settleAnimReady = false
                                val targetTab = tabs[startTabIdx]
                                currentOnSelectTab(targetTab, false)
                            }
                        }
                    },
            ) {
                // Liquid-glass sliding raised active pill (tracks pager drag or direct finger scrub 1:1)
                Box(
                    modifier = Modifier
                        .offset {
                            val settlingPos = if (settleAnimReady) settlingPillAnim.value else pendingSettleStartPos
                            val effectivePos = resolveDockPillPosition(
                                isDragging = isDraggingPill,
                                dragPosition = dragPillPosition,
                                isSettlingFromDrag = isSettlingFromDrag,
                                settlingPosition = settlingPos,
                                pagerPosition = pagePositionProvider(),
                            )
                            IntOffset((segmentWidthPx * effectivePos).roundToInt(), 0)
                        }
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = pillScale
                            scaleY = pillScale
                        }
                        .folioDockActivePill(),
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    tabs.forEach { tab ->
                        val isSelected = when {
                            isDraggingPill -> dragHoveredIndex == tab.index
                            isSettlingFromDrag -> settleTargetIndex == tab.index
                            else -> selectedTab == tab
                        }
                        val contentColor = if (isSelected) tokens.inkPrimary else tokens.inkSecondary
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            Row(
                                modifier = Modifier.align(Alignment.Center),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = dockTabIcon(tab, isSelected),
                                    contentDescription = tab.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = contentColor,
                                    maxLines = 1,
                                )
                            }

                            if (tab == BottomDockTab.NOTIFICATIONS &&
                                unreadCount > 0 &&
                                unreadBadgeStyle != UnreadBadgeStyle.HIDDEN
                            ) {
                                if (unreadBadgeStyle == UnreadBadgeStyle.DOT_ONLY) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 6.dp, end = 12.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(tokens.semanticRed),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 3.dp, end = 8.dp)
                                            .widthIn(min = 16.dp)
                                            .height(16.dp)
                                            .clip(CircleShape)
                                            .background(tokens.semanticRed)
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (unreadCount > 99) "99+" else unreadCount.toString(),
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
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeFab(
    fabMode: FabMode,
    onSwitchGroup: () -> Unit,
    onRefresh: () -> Unit,
    onCompose: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val ctaShadow = if (tokens.isDark) {
        tokens.accent.copy(alpha = 0.40f)
    } else {
        tokens.accent.copy(alpha = 0.34f)
    }
    when (fabMode) {
        FabMode.HIDDEN -> Unit
        FabMode.SWITCH_GROUP -> FolioCircleIconButton(
            icon = Icons.Rounded.SwapVert,
            contentDescription = "切换分组",
            onClick = onSwitchGroup,
            size = 38.dp,
            iconSize = 19.dp,
            containerColor = tokens.accent,
            pressedColor = tokens.accentPressed,
            contentColor = Color.White,
            borderColor = Color.Transparent,
            elevation = 4.dp,
            shadowTint = ctaShadow,
        )
        FabMode.REFRESH -> FolioCircleIconButton(
            icon = Icons.Rounded.Refresh,
            contentDescription = "刷新",
            onClick = onRefresh,
            size = 38.dp,
            iconSize = 19.dp,
            containerColor = tokens.accent,
            pressedColor = tokens.accentPressed,
            contentColor = Color.White,
            borderColor = Color.Transparent,
            elevation = 4.dp,
            shadowTint = ctaShadow,
        )
        FabMode.COMPOSE -> FolioCircleIconButton(
            icon = Icons.Rounded.Add,
            contentDescription = "发微博",
            onClick = onCompose,
            size = 38.dp,
            iconSize = 20.dp,
            containerColor = tokens.accent,
            pressedColor = tokens.accentPressed,
            contentColor = Color.White,
            borderColor = Color.Transparent,
            elevation = 4.dp,
            shadowTint = ctaShadow,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimelineFeedContent(
    feed: TabFeedUiState,
    listState: LazyListState,
    scrollIdleLoadImage: Boolean,
    showFastRepost: Boolean,
    selectedMid: String?,
    topInsetExtra: Dp,
    bottomInsetExtra: Dp,
    emptyMessage: String,
    headerContent: (@Composable () -> Unit)? = null,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onLoginClick: () -> Unit,
    onCardClick: (WeiboStatus) -> Unit,
    onEditedBadgeClick: (WeiboStatus) -> Unit,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit,
    onArticleClick: (WeiboStatus) -> Unit,
    onRetweetClick: (WeiboStatus) -> Unit,
    onLikeClick: (WeiboStatus) -> Unit,
    onFavoriteClick: (WeiboStatus) -> Unit,
    onFastRepostClick: (WeiboStatus) -> Unit,
    onRepostClick: ((WeiboStatus) -> Unit)? = null,
    onBlockUser: (WeiboStatus) -> Unit,
    onBlockSource: (WeiboStatus) -> Unit,
    onCopyText: (WeiboStatus) -> Unit,
    onQuickKeywordBlock: (WeiboStatus) -> Unit,
    onUserClick: (WeiboUser) -> Unit,
    onMentionClick: (String) -> Unit,
    onTopicClick: (String) -> Unit,
    onLinkClick: (String) -> Unit,
) {
    LaunchedEffect(listState, feed.statuses.size, feed.hasMore, feed.isLoadingMore) {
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

    val pauseImages by remember(listState, scrollIdleLoadImage) {
        derivedStateOf { scrollIdleLoadImage && listState.isScrollInProgress }
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val reading = FolioDesign.readingStyle
    val tokens = FolioDesign.tokens
    val hasHeaderItem = headerContent != null
    val prefetchedUrls = remember(feed.statuses.firstOrNull()?.mid, reading.imageQualityTier) {
        mutableSetOf<String>()
    }
    val avatarPrefetchPx = with(density) { 40.dp.roundToPx() }.coerceAtLeast(32)
    val screenWidthPx = with(density) { config.screenWidthDp.dp.toPx() }.toInt().coerceAtLeast(320)
    val screenHeightPx = with(density) { config.screenHeightDp.dp.toPx() }
    val gridPadPx = with(density) { (tokens.gutter * 2f + 12.dp).toPx() }
    val gridPrefetchPx = ((screenWidthPx - gridPadPx) / 3f).toInt().coerceAtLeast(160)
    val singlePrefetchHeightPx = minOf(screenWidthPx * 0.75f, screenHeightPx * 0.29f)
        .coerceAtLeast(with(density) { 110.dp.toPx() })
        .toInt()
        .coerceAtLeast(240)

    LaunchedEffect(
        listState,
        feed.statuses,
        reading.imageQualityTier,
        scrollIdleLoadImage,
        hasHeaderItem,
        screenWidthPx,
        singlePrefetchHeightPx,
        gridPrefetchPx,
        avatarPrefetchPx,
    ) {
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val isScrolling = scrollIdleLoadImage && listState.isScrollInProgress
            lastVisible to isScrolling
        }
            .distinctUntilChanged()
            .collect { (lastVisibleItemIndex, isPaused) ->
                if (isPaused || feed.statuses.isEmpty()) return@collect
                val statusIndex = if (hasHeaderItem) {
                    (lastVisibleItemIndex - 1).coerceAtLeast(-1)
                } else {
                    lastVisibleItemIndex
                }
                if (statusIndex < 0) return@collect
                val targets = collectFeedPrefetchTargets(
                    statuses = feed.statuses,
                    lastVisibleIndex = statusIndex,
                    lookAheadCount = 3,
                    imageQualityTier = reading.imageQualityTier,
                )
                if (targets.isEmpty()) return@collect
                if (prefetchedUrls.size > 400) {
                    prefetchedUrls.clear()
                }
                val imageLoader = SingletonImageLoader.get(context)
                targets.forEach { target ->
                    if (!prefetchedUrls.add(target.url)) return@forEach
                    val (w, h) = when (target.kind) {
                        FeedPrefetchKind.AVATAR -> avatarPrefetchPx to avatarPrefetchPx
                        FeedPrefetchKind.GRID_MEDIA -> gridPrefetchPx to gridPrefetchPx
                        FeedPrefetchKind.SINGLE_MEDIA -> screenWidthPx to singlePrefetchHeightPx
                    }
                    imageLoader.enqueue(
                        ImageRequest.Builder(context)
                            .data(target.url)
                            .size(w, h)
                            .precision(Precision.INEXACT)
                            .build(),
                    )
                }
            }
    }
    val haptics = rememberFolioHaptics()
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

    FolioStateContainer(
        state = feed.loadState,
        errorMessage = feed.errorMessage,
        emptyMessage = emptyMessage,
        requiresLogin = feed.requiresLogin,
        onRetry = onRefresh,
        onLoginClick = onLoginClick,
    ) {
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
                    .background(FolioDesign.tokens.canvas),
                contentPadding = PaddingValues(
                    top = topInsetExtra,
                    bottom = bottomInsetExtra + navBarBottom,
                ),
            ) {
                if (headerContent != null) {
                    item(key = "header_strip") {
                        headerContent()
                    }
                }
                items(
                    items = feed.statuses,
                    key = { it.mid },
                    contentType = { statusCardContentType(it) },
                ) { status ->
                    WeiboStatusCard(
                        status = status,
                        pauseImageLoading = pauseImages,
                        isSelected = selectedMid != null && status.mid == selectedMid,
                        showFastRepost = showFastRepost,
                        onCardClick = onCardClick,
                        onEditedBadgeClick = onEditedBadgeClick,
                        onMediaClick = onMediaClick,
                        onArticleClick = onArticleClick,
                        onRetweetClick = onRetweetClick,
                        onLikeClick = onLikeClick,
                        onFavoriteClick = onFavoriteClick,
                        onFastRepostClick = onFastRepostClick,
                        onRepostClick = onRepostClick,
                        onBlockUser = onBlockUser,
                        onBlockSource = onBlockSource,
                        onCopyText = onCopyText,
                        onQuickKeywordBlock = onQuickKeywordBlock,
                        onUserClick = onUserClick,
                        onMentionClick = onMentionClick,
                        onTopicClick = onTopicClick,
                        onLinkClick = onLinkClick,
                    )
                }
                if (feed.isLoadingMore) {
                    item(key = "loading_more_footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp,
                                color = FolioDesign.tokens.inkSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HotSearchStrip(
    items: List<HotSearchItem>,
    onItemClick: (HotSearchItem) -> Unit,
) {
    val tokens = FolioDesign.tokens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "实时热搜",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkSecondary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items.forEach { item ->
                    val prefix = if (item.rank == 0) "顶" else "${item.rank}"
                    Row(
                        modifier = Modifier
                            .folioRaisedSurface(
                                shape = CircleShape,
                                backgroundColor = tokens.surface,
                                borderColor = tokens.hairline,
                                elevation = 1.dp,
                            )
                            .clickable { onItemClick(item) }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = prefix,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (item.rank in 0..3) tokens.accent else tokens.inkSecondary,
                        )
                        Text(
                            text = item.word,
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.inkPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
    }
}

private fun dockTabIcon(tab: BottomDockTab, selected: Boolean) = when (tab) {
    BottomDockTab.FEED -> if (selected) Icons.AutoMirrored.Rounded.Article else Icons.AutoMirrored.Outlined.Article
    BottomDockTab.NOTIFICATIONS -> if (selected) Icons.Rounded.Notifications else Icons.Outlined.Notifications
    BottomDockTab.MINE -> if (selected) Icons.Rounded.Person else Icons.Outlined.Person
}
