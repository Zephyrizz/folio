package com.folio.feature.discovery.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.BitmapImage
import coil3.compose.AsyncImage
import com.folio.core.network.ProfileStatusFilter
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.network.WeiboUserProfile
import com.folio.core.ui.PageLoadState
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.FolioUnfollowConfirmDialog
import com.folio.core.ui.LocalMediaTransitionRegistry
import com.folio.core.ui.LocalPageIsForeground
import com.folio.core.ui.WeiboStatusCard
import com.folio.core.ui.collectStateHoldingRouteMotion
import com.folio.core.ui.folioHorizontalTabSwipe
import com.folio.core.ui.folioMediaTransitionAnchor
import com.folio.core.ui.mediaTransitionKey
import com.folio.core.ui.rememberDirectionalTabSettle
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    viewModel: UserProfileViewModel,
    okHttpClient: OkHttpClient,
    showFastRepost: Boolean = false,
    onBack: () -> Unit,
    onOpenStatusDetail: (WeiboStatus, Boolean) -> Unit,
    onOpenMedia: (List<WeiboMediaItem>, Int, String) -> Unit,
    onOpenArticle: (WeiboStatus) -> Unit,
    onOpenRepostComposer: (WeiboStatus, String) -> Unit,
    onOpenUserProfile: (uid: String?, screenName: String?, seedUser: WeiboUser?) -> Unit,
    onOpenDirectMessage: ((WeiboUser) -> Unit)? = null,
    onOpenSearch: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val state by collectStateHoldingRouteMotion(viewModel.uiState) { held, incoming ->
        held.selectedTab != incoming.selectedTab ||
            held.statusFilter != incoming.statusFilter ||
            held.inProfileSearchActive != incoming.inProfileSearchActive ||
            held.inProfileSearchQuery != incoming.inProfileSearchQuery
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = rememberFolioHaptics()
    var menuExpanded by remember { mutableStateOf(false) }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var pendingUnfollowUser by remember { mutableStateOf<WeiboUser?>(null) }

    LaunchedEffect(Unit) {
        viewModel.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = LocalPageIsForeground.current && state.inProfileSearchActive) {
        viewModel.toggleInProfileSearch(false)
    }

    val initialScroll = remember(viewModel) { viewModel.savedScrollPosition() }
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScroll.first,
        initialFirstVisibleItemScrollOffset = initialScroll.second,
    )
    val openStatusPreservingScroll: (WeiboStatus, Boolean) -> Unit = { st, openEditHistory ->
        viewModel.saveScrollPosition(
            listState.firstVisibleItemIndex,
            listState.firstVisibleItemScrollOffset,
        )
        onOpenStatusDetail(st, openEditHistory)
    }

    LaunchedEffect(listState, viewModel) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            viewModel.saveScrollPosition(index, offset)
        }
    }

    DisposableEffect(listState, viewModel) {
        onDispose {
            viewModel.saveScrollPosition(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
            )
        }
    }
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val coverBodyHeight = (screenWidth * 0.56f).coerceIn(210.dp, 260.dp)
    val collapseThresholdPx = with(LocalDensity.current) {
        (coverBodyHeight - 52.dp).coerceAtLeast(120.dp).toPx()
    }
    val collapseFraction by remember {
        derivedStateOf {
            when {
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / collapseThresholdPx).coerceIn(0f, 1f)
            }
        }
    }

    val activeLoadingMore = when (state.selectedTab) {
        ProfileFeedTab.ABOUT -> false
        ProfileFeedTab.STATUSES -> state.statusesLoadingMore
        ProfileFeedTab.ALBUM -> state.albumLoadingMore
        ProfileFeedTab.FEATURED -> state.featuredLoadingMore
        ProfileFeedTab.VIDEO -> state.videoLoadingMore
    }
    val activeHasMore = when (state.selectedTab) {
        ProfileFeedTab.ABOUT -> false
        ProfileFeedTab.STATUSES -> state.statusesHasMore
        ProfileFeedTab.ALBUM -> state.albumHasMore
        ProfileFeedTab.FEATURED -> state.featuredHasMore
        ProfileFeedTab.VIDEO -> state.videoHasMore
    }
    val activeItemCount = when (state.selectedTab) {
        ProfileFeedTab.ABOUT -> 0
        ProfileFeedTab.STATUSES -> state.statuses.size
        ProfileFeedTab.ALBUM -> (state.albumItems.size + 2) / 3
        ProfileFeedTab.FEATURED -> state.featuredStatuses.size
        ProfileFeedTab.VIDEO -> state.videoStatuses.size
    }

    LaunchedEffect(listState, activeItemCount, activeHasMore, activeLoadingMore, state.selectedTab) {
        if (state.selectedTab == ProfileFeedTab.ABOUT) return@LaunchedEffect
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }.collect { nearBottom ->
            if (nearBottom && activeHasMore && !activeLoadingMore) {
                when (state.selectedTab) {
                    ProfileFeedTab.STATUSES -> viewModel.loadStatuses(reset = false)
                    ProfileFeedTab.ALBUM -> viewModel.loadAlbum(reset = false)
                    ProfileFeedTab.FEATURED -> viewModel.loadFeatured(reset = false)
                    ProfileFeedTab.VIDEO -> viewModel.loadVideos(reset = false)
                    ProfileFeedTab.ABOUT -> Unit
                }
            }
        }
    }

    val profile = state.profile

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
        ) {
            val profileTabs = ProfileFeedTab.entries
            val currentProfileTabIndex = state.selectedTab.ordinal
            val (profileTabOffsetDp, profileTabAlpha) = rememberDirectionalTabSettle(currentProfileTabIndex)
            val profileTabDensity = LocalDensity.current
            val profileTabBodyModifier = Modifier.graphicsLayer {
                translationX = with(profileTabDensity) { profileTabOffsetDp.dp.toPx() }
                alpha = profileTabAlpha
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .folioHorizontalTabSwipe(
                        enabled = true,
                        canSwipePrev = currentProfileTabIndex > 0,
                        canSwipeNext = currentProfileTabIndex < profileTabs.lastIndex,
                        onSwipePrev = {
                            haptics.tick()
                            viewModel.selectTab(profileTabs[currentProfileTabIndex - 1])
                        },
                        onSwipeNext = {
                            haptics.tick()
                            viewModel.selectTab(profileTabs[currentProfileTabIndex + 1])
                        },
                    ),
                contentPadding = PaddingValues(bottom = 24.dp + navBarBottom),
            ) {
                item(key = "profile_header") {
                    ProfileHeaderSection(
                        profile = profile,
                        isLoading = state.profileLoading,
                        error = state.profileError,
                        isSelf = state.isSelf,
                        onRetry = viewModel::loadProfileAndFeed,
                        onToggleFollow = {
                            if (profile != null && profile.following) {
                                pendingUnfollowUser = profile.user
                            } else {
                                viewModel.toggleFollow()
                            }
                        },
                        onOpenDirectMessage = onOpenDirectMessage,
                        onOpenFollowing = { viewModel.openRelationSheet(followers = false) },
                        onOpenFollowers = { viewModel.openRelationSheet(followers = true) },
                        onPreviewCover = { url ->
                            onOpenMedia(
                                listOf(
                                    WeiboMediaItem(
                                        id = "cover_${profile?.user?.uid.orEmpty()}",
                                        type = WeiboMediaType.IMAGE,
                                        thumbnailUrl = url,
                                        largeUrl = url,
                                        originalUrl = url,
                                    ),
                                ),
                                0,
                                profile?.user?.screenName ?: "封面图",
                            )
                        },
                        onPreviewAvatar = { url ->
                            onOpenMedia(
                                listOf(
                                    WeiboMediaItem(
                                        id = "avatar_${profile?.user?.uid.orEmpty()}",
                                        type = WeiboMediaType.IMAGE,
                                        thumbnailUrl = url,
                                        largeUrl = url,
                                        originalUrl = url,
                                    ),
                                ),
                                0,
                                profile?.user?.screenName ?: "头像",
                            )
                        },
                    )
                }

                if (state.inProfileSearchActive) {
                    item(key = "profile_search_bar") {
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedTextField(
                                    value = state.inProfileSearchQuery,
                                    onValueChange = viewModel::updateSearchQuery,
                                    placeholder = { Text("搜索 TA 的历史微博关键词") },
                                    singleLine = true,
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(onClick = { viewModel.toggleInProfileSearch(false) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "关闭搜索")
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { viewModel.executeInProfileSearch() }),
                                    modifier = Modifier.weight(1f),
                                )
                                Button(onClick = viewModel::executeInProfileSearch) {
                                    Text("搜索")
                                }
                            }
                        }
                    }
                }

                item(key = "profile_tabs") {
                    ProfileTabStrip(
                        selectedTab = state.selectedTab,
                        statusesCount = profile?.statusesCount ?: 0,
                        onSelectTab = { tab ->
                            if (tab != state.selectedTab) haptics.tick()
                            viewModel.selectTab(tab)
                        },
                    )
                }

                when (state.selectedTab) {
                    ProfileFeedTab.ABOUT -> {
                        item(key = "profile_about") {
                            Box(modifier = profileTabBodyModifier) {
                                ProfileAboutSection(
                                    profile = profile,
                                    isSelf = state.isSelf,
                                    isLoading = state.profileLoading,
                                    onEditSelf = { viewModel.setEditProfileDialogVisible(true) },
                                    onCopyText = { label, value ->
                                        copyToClipboard(context, label, value)
                                        scope.launch { snackbarHostState.showSnackbar("已复制$label") }
                                    },
                                )
                            }
                        }
                    }

                    ProfileFeedTab.STATUSES -> {
                        if (!state.inProfileSearchActive) {
                            item(key = "status_filter_bar") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box {
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { filterMenuExpanded = true }
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Text(
                                                text = state.statusFilter.label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.primary,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                                contentDescription = "筛选微博",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = filterMenuExpanded,
                                            onDismissRequest = { filterMenuExpanded = false },
                                        ) {
                                            ProfileStatusFilter.entries.forEach { filterOption ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = "${filterOption.label}微博",
                                                            fontWeight = if (state.statusFilter == filterOption) FontWeight.SemiBold else FontWeight.Normal,
                                                        )
                                                    },
                                                    trailingIcon = if (state.statusFilter == filterOption) {
                                                        {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Check,
                                                                contentDescription = null,
                                                                tint = MaterialTheme.colorScheme.primary,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                    onClick = {
                                                        filterMenuExpanded = false
                                                        viewModel.selectStatusFilter(filterOption)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (state.statuses.isEmpty()) {
                            item(key = "profile_statuses_state") {
                                FeedStateBox(
                                    state = if (state.statusesState == PageLoadState.CONTENT) PageLoadState.EMPTY else state.statusesState,
                                    errorMessage = state.statusesError,
                                    emptyMessage = when {
                                        state.inProfileSearchActive && state.inProfileSearchQuery.isNotBlank() ->
                                            "未找到包含「${state.inProfileSearchQuery}」的历史微博"
                                        state.statusFilter != ProfileStatusFilter.ALL ->
                                            "暂无${state.statusFilter.label}微博"
                                        else -> "暂无公开微博"
                                    },
                                    onRetry = { viewModel.loadStatuses(reset = true) },
                                )
                            }
                        } else {
                            items(state.statuses, key = { "STATUSES_${it.mid}" }) { status ->
                                Box(modifier = profileTabBodyModifier.padding(horizontal = 12.dp)) {
                                    WeiboStatusCard(
                                        status = status,
                                        showFastRepost = showFastRepost,
                                        onCardClick = { st -> openStatusPreservingScroll(st, false) },
                                        onEditedBadgeClick = { st -> openStatusPreservingScroll(st, true) },
                                        onMediaClick = { items, idx -> onOpenMedia(items, idx, status.user.screenName) },
                                        onArticleClick = onOpenArticle,
                                        onRetweetClick = { rt -> openStatusPreservingScroll(rt, false) },
                                        onLikeClick = viewModel::toggleLikeStatus,
                                        onFavoriteClick = viewModel::toggleFavoriteStatus,
                                        onRepostClick = { st -> onOpenRepostComposer(st, "") },
                                        onBlockUser = { viewModel.toggleLocalBlacklist() },
                                        onBlockSource = viewModel::blockSource,
                                        onCopyText = { st ->
                                            copyToClipboard(context, "微博正文", st.textPlain)
                                            scope.launch { snackbarHostState.showSnackbar("已复制微博正文") }
                                        },
                                        onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                        onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                        onTopicClick = { topic -> onOpenSearch("#$topic#") },
                                        onLinkClick = onOpenLink,
                                    )
                                }
                            }
                            if (state.statusesLoadingMore) {
                                item(key = "statuses_loading_more") { LoadingMoreFooter() }
                            }
                        }
                    }

                    ProfileFeedTab.ALBUM -> {
                        if (state.albumItems.isEmpty()) {
                            item(key = "profile_album_state") {
                                FeedStateBox(
                                    state = if (state.albumState == PageLoadState.CONTENT) PageLoadState.EMPTY else state.albumState,
                                    errorMessage = state.albumError,
                                    emptyMessage = "暂无相册图片",
                                    onRetry = { viewModel.loadAlbum(reset = true) },
                                )
                            }
                        } else {
                            val monthSections = groupAlbumByMonth(state.albumItems)
                            monthSections.forEachIndexed { sectionIndex, section ->
                                val monthTitle = section.monthLabel?.takeIf { it.isNotBlank() }
                                if (monthTitle != null) {
                                    item(key = "album_month_${sectionIndex}_$monthTitle") {
                                        val tokens = FolioDesign.tokens
                                        Text(
                                            text = monthTitle,
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFeatureSettings = "tnum",
                                            ),
                                            color = tokens.inkPrimary,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    start = 12.dp,
                                                    end = 12.dp,
                                                    top = if (sectionIndex == 0) 14.dp else 20.dp,
                                                    bottom = 8.dp,
                                                ),
                                        )
                                    }
                                } else if (sectionIndex == 0) {
                                    item(key = "album_top_spacer") {
                                        Spacer(modifier = Modifier.height(10.dp))
                                    }
                                }

                                val rows = section.items.chunked(3)
                                items(rows.size, key = { rowIdx -> "album_row_${sectionIndex}_$rowIdx" }) { rowIndex ->
                                    val tokens = FolioDesign.tokens
                                    val rowItems = rows[rowIndex]
                                    Row(
                                        modifier = profileTabBodyModifier
                                            .fillMaxWidth()
                                            .padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        for (col in 0 until 3) {
                                            val indexedMedia = rowItems.getOrNull(col)
                                            if (indexedMedia != null) {
                                                val media = indexedMedia.value
                                                val tileKey = mediaTransitionKey(media.id, media.thumbnailUrl)
                                                val tileShape = RoundedCornerShape(6.dp)
                                                val transitionRegistry = LocalMediaTransitionRegistry.current
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .folioMediaTransitionAnchor(
                                                            key = tileKey,
                                                            cornerRadiusDp = 6.dp,
                                                        )
                                                        .clip(tileShape)
                                                        .background(tokens.surface)
                                                        .border(0.5.dp, tokens.hairline, tileShape)
                                                        .clickable {
                                                            onOpenMedia(
                                                                state.albumItems,
                                                                indexedMedia.index,
                                                                profile?.user?.screenName ?: "相册",
                                                            )
                                                        },
                                                ) {
                                                    AsyncImage(
                                                        model = media.thumbnailUrl.ifBlank { media.largeUrl },
                                                        contentDescription = "相册图片",
                                                        contentScale = ContentScale.Crop,
                                                        onSuccess = { imgState ->
                                                            val bmp = (imgState.result.image as? BitmapImage)?.bitmap
                                                            transitionRegistry?.recordPreviewBitmap(tileKey, bmp)
                                                            val s = imgState.painter.intrinsicSize
                                                            if (s.isSpecified && s.width > 0f && s.height > 0f) {
                                                                transitionRegistry?.recordAspectRatio(tileKey, s.width / s.height)
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                    if (media.type == WeiboMediaType.GIF || media.type == WeiboMediaType.LIVE_PHOTO) {
                                                        Surface(
                                                            shape = RoundedCornerShape(4.dp),
                                                            color = Color.Black.copy(alpha = 0.58f),
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .padding(4.dp),
                                                        ) {
                                                            Text(
                                                                text = if (media.type == WeiboMediaType.GIF) "GIF" else "实况",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = Color.White,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                            if (state.albumLoadingMore) {
                                item(key = "album_loading_more") { LoadingMoreFooter() }
                            }
                        }
                    }

                    ProfileFeedTab.FEATURED -> {
                        if (state.featuredStatuses.isEmpty()) {
                            item(key = "profile_featured_state") {
                                FeedStateBox(
                                    state = if (state.featuredState == PageLoadState.CONTENT) PageLoadState.EMPTY else state.featuredState,
                                    errorMessage = state.featuredError,
                                    emptyMessage = "暂无精选微博",
                                    onRetry = { viewModel.loadFeatured(reset = true) },
                                )
                            }
                        } else {
                            items(state.featuredStatuses, key = { "FEATURED_${it.mid}" }) { status ->
                                Box(modifier = profileTabBodyModifier.padding(horizontal = 12.dp)) {
                                    WeiboStatusCard(
                                        status = status,
                                        showFastRepost = showFastRepost,
                                        onCardClick = { st -> openStatusPreservingScroll(st, false) },
                                        onEditedBadgeClick = { st -> openStatusPreservingScroll(st, true) },
                                        onMediaClick = { items, idx -> onOpenMedia(items, idx, status.user.screenName) },
                                        onArticleClick = onOpenArticle,
                                        onRetweetClick = { rt -> openStatusPreservingScroll(rt, false) },
                                        onLikeClick = viewModel::toggleLikeStatus,
                                        onFavoriteClick = viewModel::toggleFavoriteStatus,
                                        onRepostClick = { st -> onOpenRepostComposer(st, "") },
                                        onBlockUser = { viewModel.toggleLocalBlacklist() },
                                        onBlockSource = viewModel::blockSource,
                                        onCopyText = { st ->
                                            copyToClipboard(context, "微博正文", st.textPlain)
                                            scope.launch { snackbarHostState.showSnackbar("已复制微博正文") }
                                        },
                                        onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                        onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                        onTopicClick = { topic -> onOpenSearch("#$topic#") },
                                        onLinkClick = onOpenLink,
                                    )
                                }
                            }
                            if (state.featuredLoadingMore) {
                                item(key = "featured_loading_more") { LoadingMoreFooter() }
                            }
                        }
                    }

                    ProfileFeedTab.VIDEO -> {
                        if (state.videoStatuses.isEmpty()) {
                            item(key = "profile_video_state") {
                                FeedStateBox(
                                    state = if (state.videoState == PageLoadState.CONTENT) PageLoadState.EMPTY else state.videoState,
                                    errorMessage = state.videoError,
                                    emptyMessage = "暂无视频微博",
                                    onRetry = { viewModel.loadVideos(reset = true) },
                                )
                            }
                        } else {
                            items(state.videoStatuses, key = { "VIDEO_${it.mid}" }) { status ->
                                Box(modifier = profileTabBodyModifier.padding(horizontal = 12.dp)) {
                                    WeiboStatusCard(
                                        status = status,
                                        showFastRepost = showFastRepost,
                                        onCardClick = { st -> openStatusPreservingScroll(st, false) },
                                        onEditedBadgeClick = { st -> openStatusPreservingScroll(st, true) },
                                        onMediaClick = { items, idx -> onOpenMedia(items, idx, status.user.screenName) },
                                        onArticleClick = onOpenArticle,
                                        onRetweetClick = { rt -> openStatusPreservingScroll(rt, false) },
                                        onLikeClick = viewModel::toggleLikeStatus,
                                        onFavoriteClick = viewModel::toggleFavoriteStatus,
                                        onRepostClick = { st -> onOpenRepostComposer(st, "") },
                                        onBlockUser = { viewModel.toggleLocalBlacklist() },
                                        onBlockSource = viewModel::blockSource,
                                        onCopyText = { st ->
                                            copyToClipboard(context, "微博正文", st.textPlain)
                                            scope.launch { snackbarHostState.showSnackbar("已复制微博正文") }
                                        },
                                        onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                        onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                        onTopicClick = { topic -> onOpenSearch("#$topic#") },
                                        onLinkClick = onOpenLink,
                                    )
                                }
                            }
                            if (state.videoLoadingMore) {
                                item(key = "video_loading_more") { LoadingMoreFooter() }
                            }
                        }
                    }
                }
            }

            // Floating transparent-to-solid top bar
            val tokens = FolioDesign.tokens
            val topBarBg = tokens.canvas.copy(alpha = collapseFraction)
            val iconTint = lerp(Color.White, tokens.inkPrimary, collapseFraction)
            val pillAlpha = (1f - collapseFraction * 1.4f).coerceIn(0f, 1f)
            val titleAlpha = ((collapseFraction - 0.5f) * 2f).coerceIn(0f, 1f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(topBarBg)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f * pillAlpha))
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = iconTint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Text(
                        text = profile?.user?.screenName ?: "个人主页",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .alpha(titleAlpha),
                    )
                    if (profile != null) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.42f * pillAlpha))
                                    .clickable { menuExpanded = true },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "更多",
                                    tint = iconTint,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (state.inProfileSearchActive) "退出主页搜索" else "搜 TA 的微博") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.toggleInProfileSearch(!state.inProfileSearchActive)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("添加到桌面快捷方式") },
                                    leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        scope.launch {
                                            val res = ShortcutHelper.pinProfileShortcut(
                                                context = context,
                                                okHttpClient = okHttpClient,
                                                uid = profile.user.uid,
                                                screenName = profile.user.screenName,
                                                avatarUrl = profile.user.avatarUrl,
                                            )
                                            snackbarHostState.showSnackbar(
                                                res.getOrElse { it.message ?: "添加快捷方式失败" },
                                            )
                                        }
                                    },
                                )
                                if (!state.isSelf) {
                                    DropdownMenuItem(
                                        text = { Text("设置备注") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.setRemarkDialogVisible(true)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("管理关注分组") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.openGroupAssignDialog()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("本地屏蔽该博主") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.toggleLocalBlacklist()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (profile.blocked) "移出微博黑名单" else "加入微博黑名单") },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.toggleWeiboAccountBlock()
                                        },
                                    )
                                } else {
                                    DropdownMenuItem(
                                        text = { Text("编辑我的资料") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            viewModel.setEditProfileDialogVisible(true)
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("复制主页链接") },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        copyToClipboard(context, "主页链接", "https://weibo.com/u/${profile.user.uid}")
                                        scope.launch { snackbarHostState.showSnackbar("已复制主页链接") }
                                    },
                                )
                            }
                        }
                    }
                }
                if (collapseFraction > 0.9f) {
                    FolioHairlineDivider()
                }
            }
        }
    }

    if (state.showRelationSheet) {
        FollowListSheet(
            isFollowers = state.relationFollowersMode,
            isSelf = state.isSelf,
            users = state.relationUsers,
            isLoading = state.relationLoading,
            hasMore = state.relationHasMore,
            errorMessage = state.relationError,
            onLoadMore = { viewModel.loadRelations(reset = false) },
            onUserClick = { u ->
                viewModel.closeRelationSheet()
                onOpenUserProfile(u.user.uid, u.user.screenName, u.user)
            },
            onRemoveFollower = viewModel::removeFollowerFromList,
            onDismiss = viewModel::closeRelationSheet,
        )
    }

    pendingUnfollowUser?.let { targetUser ->
        FolioUnfollowConfirmDialog(
            screenName = targetUser.screenName,
            onConfirm = {
                pendingUnfollowUser = null
                if (state.profile?.following == true) {
                    viewModel.toggleFollow()
                }
            },
            onDismiss = { pendingUnfollowUser = null },
        )
    }

    if (state.showRemarkDialog && profile != null) {
        var remarkText by remember(profile.remark) { mutableStateOf(profile.remark) }
        AlertDialog(
            onDismissRequest = { viewModel.setRemarkDialogVisible(false) },
            title = { Text("设置备注") },
            text = {
                OutlinedTextField(
                    value = remarkText,
                    onValueChange = { remarkText = it },
                    label = { Text("备注名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = { viewModel.saveRemark(remarkText) }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setRemarkDialogVisible(false) }) { Text("取消") }
            },
        )
    }

    if (state.showEditProfileDialog && profile != null) {
        var nick by remember(profile.user.screenName) { mutableStateOf(profile.user.screenName) }
        var bio by remember(profile.user.description) { mutableStateOf(profile.user.description) }
        AlertDialog(
            onDismissRequest = { viewModel.setEditProfileDialogVisible(false) },
            title = { Text("编辑个人资料") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nick,
                        onValueChange = { nick = it },
                        label = { Text("昵称") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it },
                        label = { Text("简介") },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = { viewModel.saveSelfProfile(nick, bio) }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setEditProfileDialogVisible(false) }) { Text("取消") }
            },
        )
    }

    if (state.showGroupAssignDialog && profile != null) {
        val selected = remember(profile.memberGroupIds) {
            mutableStateListOf<String>().apply { addAll(profile.memberGroupIds) }
        }
        AlertDialog(
            onDismissRequest = viewModel::closeGroupAssignDialog,
            title = { Text("管理关注分组") },
            text = {
                if (state.availableGroups.isEmpty()) {
                    Text("暂无自定义关注分组，请先刷新首页分组列表。")
                } else {
                    Column(modifier = Modifier.heightIn(max = 300.dp)) {
                        LazyColumn {
                            items(state.availableGroups, key = { it.gid }) { grp ->
                                val checked = grp.gid in selected
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (checked) selected.remove(grp.gid) else selected.add(grp.gid)
                                        }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { c ->
                                            if (c) {
                                                if (grp.gid !in selected) selected.add(grp.gid)
                                            } else {
                                                selected.remove(grp.gid)
                                            }
                                        },
                                    )
                                    Text(grp.title, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.saveUserGroups(selected.toList()) },
                    enabled = state.availableGroups.isNotEmpty(),
                ) { Text("保存分组") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::closeGroupAssignDialog) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ProfileHeaderSection(
    profile: WeiboUserProfile?,
    isLoading: Boolean,
    error: String?,
    isSelf: Boolean,
    onRetry: () -> Unit,
    onToggleFollow: () -> Unit,
    onOpenDirectMessage: ((WeiboUser) -> Unit)? = null,
    onOpenFollowing: () -> Unit,
    onOpenFollowers: () -> Unit,
    onPreviewCover: (String) -> Unit,
    onPreviewAvatar: (String) -> Unit,
) {
    val tokens = FolioDesign.tokens
    val transitionRegistry = LocalMediaTransitionRegistry.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val coverBodyHeight = (screenWidth * 0.56f).coerceIn(210.dp, 260.dp)
    val coverHeight = coverBodyHeight + statusBarTop
    val avatarSize = 80.dp
    val avatarOverlap = 40.dp
    val coverUrl = profile?.coverImageUrl?.trim().orEmpty()

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Edge-to-Edge matte cover banner behind status bar & floating top bar (zero gradients)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverHeight)
                    .folioMediaTransitionAnchor(
                        key = mediaTransitionKey("cover_${profile?.user?.uid.orEmpty()}", coverUrl),
                        cornerRadiusDp = 0.dp,
                    )
                    .background(tokens.surface)
                    .then(
                        if (coverUrl.isNotBlank()) {
                            Modifier.clickable { onPreviewCover(coverUrl) }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (coverUrl.isNotBlank()) {
                    val coverKey = mediaTransitionKey("cover_${profile?.user?.uid.orEmpty()}", coverUrl)
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = "个人封面",
                        contentScale = ContentScale.Crop,
                        onSuccess = { imgState ->
                            val bmp = (imgState.result.image as? BitmapImage)?.bitmap
                            transitionRegistry?.recordPreviewBitmap(coverKey, bmp)
                            val s = imgState.painter.intrinsicSize
                            if (s.isSpecified && s.width > 0f && s.height > 0f) {
                                transitionRegistry?.recordAspectRatio(coverKey, s.width / s.height)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Action slot beside the overlapping avatar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = tokens.gutter),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (profile != null && !isSelf) {
                    if (onOpenDirectMessage != null) {
                        FolioTactilePillButton(
                            text = "私信",
                            onClick = { onOpenDirectMessage(profile.user) },
                            accent = false,
                            height = 34.dp,
                        )
                    }
                    FolioTactilePillButton(
                        text = if (profile.following) {
                            if (profile.followMe) "互相关注" else "已关注"
                        } else {
                            "关注"
                        },
                        onClick = onToggleFollow,
                        accent = !profile.following,
                        height = 34.dp,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isLoading && profile == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            text = "正在加载主页资料...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else if (!error.isNullOrBlank() && profile == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onRetry) { Text("重试") }
                    }
                }

                if (profile != null) {
                    // Screen name + verified icon + optional remark pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = profile.user.screenName,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (profile.user.verified) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "认证",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        if (profile.remark.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = "备注: ${profile.remark}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }

                    // Stats row: 关注 186 | 粉丝 43
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ProfileStatText(
                            label = "关注",
                            value = profile.friendsCount,
                            onClick = onOpenFollowing,
                        )
                        VerticalDivider(
                            modifier = Modifier.height(13.dp),
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant,
                        )
                        ProfileStatText(
                            label = "粉丝",
                            value = profile.followersCount,
                            onClick = onOpenFollowers,
                        )
                    }

                    // Bio
                    if (profile.user.description.isNotBlank()) {
                        Text(
                            text = profile.user.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                        )
                    }

                    // IP Location row (no video play count pill, no down chevron)
                    val rawIp = (profile.ipLocation ?: profile.user.ipLocation).orEmpty()
                    val cleanIp = rawIp
                        .removePrefix("IP属地：")
                        .removePrefix("IP属地:")
                        .removePrefix("IP 属地：")
                        .removePrefix("IP 属地:")
                        .trim()
                    if (cleanIp.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            IpCircleBadge(tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = "IP 属地：$cleanIp",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Overlapping avatar anchored across the bottom-left edge of cover banner
        val avatarUrl = profile?.user?.avatarUrl?.trim().orEmpty()
        val previewAvatarUrl = profile?.user?.fullAvatarUrl?.trim().orEmpty().ifBlank { avatarUrl }
        Surface(
            shape = CircleShape,
            color = tokens.canvas,
            shadowElevation = 2.dp,
            modifier = Modifier
                .padding(start = tokens.gutter, top = coverHeight - avatarOverlap)
                .size(avatarSize),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .folioMediaTransitionAnchor(
                        key = mediaTransitionKey("avatar_${profile?.user?.uid.orEmpty()}", previewAvatarUrl),
                        isCircle = true,
                    )
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .then(
                        if (previewAvatarUrl.isNotBlank()) {
                            Modifier.clickable { onPreviewAvatar(previewAvatarUrl) }
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (avatarUrl.isNotBlank()) {
                    val avatarKey = mediaTransitionKey("avatar_${profile?.user?.uid.orEmpty()}", previewAvatarUrl)
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = profile?.user?.screenName ?: "头像",
                        contentScale = ContentScale.Crop,
                        onSuccess = { imgState ->
                            val bmp = (imgState.result.image as? BitmapImage)?.bitmap
                            transitionRegistry?.recordPreviewBitmap(avatarKey, bmp)
                            val s = imgState.painter.intrinsicSize
                            if (s.isSpecified && s.width > 0f && s.height > 0f) {
                                transitionRegistry?.recordAspectRatio(avatarKey, s.width / s.height)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = profile?.user?.screenName?.take(1) ?: "微",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun IpCircleBadge(tint: Color) {
    Box(
        modifier = Modifier
            .size(18.dp)
            .border(BorderStroke(1.2.dp, tint), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "IP",
            fontSize = 7.5.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            lineHeight = 8.sp,
        )
    }
}

@Composable
private fun ProfileStatText(
    label: String,
    value: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = formatStatCount(value),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun ProfileTabStrip(
    selectedTab: ProfileFeedTab,
    statusesCount: Int,
    onSelectTab: (ProfileFeedTab) -> Unit,
) {
    val tokens = FolioDesign.tokens
    Surface(color = tokens.canvas) {
        TabRow(
            selectedTabIndex = selectedTab.ordinal,
            containerColor = tokens.canvas,
            indicator = { tabPositions ->
                if (selectedTab.ordinal in tabPositions.indices) {
                    val current = tabPositions[selectedTab.ordinal]
                    val indicatorOffset by animateDpAsState(
                        targetValue = current.left,
                        animationSpec = FolioMotion.pagerDpSpring(),
                        label = "profileTabIndicatorOffset",
                    )
                    val indicatorWidth by animateDpAsState(
                        targetValue = current.width,
                        animationSpec = FolioMotion.pagerDpSpring(),
                        label = "profileTabIndicatorWidth",
                    )
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentSize(Alignment.BottomStart)
                            .offset(x = indicatorOffset)
                            .width(indicatorWidth),
                        height = 2.dp,
                        color = tokens.inkPrimary,
                    )
                }
            },
            divider = {
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = tokens.hairline,
                )
            },
        ) {
            ProfileFeedTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) tokens.inkPrimary else tokens.inkSecondary,
                    animationSpec = FolioMotion.colorSpec(),
                    label = "profileTabLabelColor",
                )
                val countLabel = if (statusesCount >= 10_000) {
                    "%.1f万".format(statusesCount / 10000.0)
                } else {
                    statusesCount.toString()
                }
                val title = if (tab == ProfileFeedTab.STATUSES && statusesCount > 0) {
                    "微博($countLabel)"
                } else {
                    tab.label
                }
                Tab(
                    selected = isSelected,
                    onClick = { onSelectTab(tab) },
                ) {
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .padding(horizontal = 2.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = title,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = labelColor,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.5.sp,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileAboutSection(
    profile: WeiboUserProfile?,
    isSelf: Boolean,
    isLoading: Boolean,
    onEditSelf: () -> Unit,
    onCopyText: (label: String, value: String) -> Unit,
) {
    if (profile == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp))
            } else {
                Text(
                    text = "暂无详细资料",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val cleanIp = (profile.ipLocation ?: profile.user.ipLocation)
        .orEmpty()
        .removePrefix("IP属地：")
        .removePrefix("IP属地:")
        .removePrefix("IP 属地：")
        .removePrefix("IP 属地:")
        .trim()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AboutGroupCard(title = "基本资料") {
            AboutInfoRow(
                label = "昵称",
                value = profile.user.screenName,
            )
            AboutInfoRow(
                label = "UID",
                value = profile.user.uid,
                onClick = { onCopyText("用户 UID", profile.user.uid) },
                trailingHint = "点击复制",
            )
            if (profile.remark.isNotBlank()) {
                AboutInfoRow(label = "备注名", value = profile.remark)
            }
            if (profile.gender.isNotBlank()) {
                AboutInfoRow(label = "性别", value = profile.gender)
            }
            if (cleanIp.isNotBlank()) {
                AboutInfoRow(label = "IP 属地", value = cleanIp)
            }
            if (profile.location.isNotBlank()) {
                AboutInfoRow(label = "所在地", value = profile.location)
            }
            if (profile.birthday.isNotBlank()) {
                AboutInfoRow(label = "生日/星座", value = profile.birthday)
            }
            if (profile.createdAtText.isNotBlank()) {
                AboutInfoRow(label = "加入微博", value = profile.createdAtText)
            }
            if (profile.domain.isNotBlank()) {
                AboutInfoRow(
                    label = "个性域名",
                    value = "weibo.com/${profile.domain}",
                    onClick = { onCopyText("个性域名", "https://weibo.com/${profile.domain}") },
                )
            }
        }

        AboutGroupCard(title = "简介与认证") {
            AboutInfoRow(
                label = "个人简介",
                value = profile.user.description.ifBlank { "暂未填写个人简介" },
            )
            if (profile.verifiedReason.isNotBlank() || profile.user.verified) {
                AboutInfoRow(
                    label = "微博认证",
                    value = profile.verifiedReason.ifBlank { "已认证账号" },
                )
            }
            if (profile.sunshineCredit.isNotBlank()) {
                AboutInfoRow(label = "阳光信用", value = profile.sunshineCredit)
            }
            if (profile.education.isNotBlank()) {
                AboutInfoRow(label = "教育信息", value = profile.education)
            }
            if (profile.company.isNotBlank()) {
                AboutInfoRow(label = "职业/公司", value = profile.company)
            }
            if (profile.mbrank > 0) {
                AboutInfoRow(label = "会员等级", value = "VIP ${profile.mbrank}")
            }
            if (profile.labels.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "个人标签",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profile.labels.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        AboutGroupCard(title = "账号统计与关系") {
            AboutInfoRow(label = "关注数", value = formatStatCount(profile.friendsCount))
            AboutInfoRow(label = "粉丝数", value = formatStatCount(profile.followersCount))
            AboutInfoRow(label = "全部微博", value = profile.statusesCount.toString())
            AboutInfoRow(
                label = "关系状态",
                value = when {
                    isSelf -> "当前登录账号"
                    profile.blocked -> "已加入微博黑名单"
                    profile.following && profile.followMe -> "互相关注"
                    profile.following -> "已关注"
                    profile.followMe -> "TA 关注了你"
                    else -> "未关注"
                },
            )
            if (isSelf) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onEditSelf,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("编辑昵称与简介")
                }
            }
        }
    }
}

@Composable
private fun AboutGroupCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            content()
        }
    }
}

@Composable
private fun AboutInfoRow(
    label: String,
    value: String,
    trailingHint: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(84.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (!trailingHint.isNullOrBlank()) {
            Text(
                text = trailingHint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun FeedStateBox(
    state: PageLoadState,
    errorMessage: String?,
    emptyMessage: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp),
    ) {
        FolioStateContainer(
            state = state,
            errorMessage = errorMessage,
            emptyMessage = emptyMessage,
            onRetry = onRetry,
        ) {}
    }
}

@Composable
private fun LoadingMoreFooter() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(24.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FollowListSheet(
    isFollowers: Boolean,
    isSelf: Boolean,
    users: List<WeiboUserProfile>,
    isLoading: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    onLoadMore: () -> Unit,
    onUserClick: (WeiboUserProfile) -> Unit,
    onRemoveFollower: (WeiboUserProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    FolioModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = if (isFollowers) "粉丝列表" else "关注列表",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            when {
                isLoading && users.isEmpty() -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                !errorMessage.isNullOrBlank() && users.isEmpty() -> Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
                users.isEmpty() -> Text(
                    text = "暂无用户数据",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
                else -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                ) {
                    items(users, key = { it.user.uid }) { item ->
                        ListItem(
                            modifier = Modifier.clickable { onUserClick(item) },
                            leadingContent = {
                                if (item.user.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = item.user.avatarUrl,
                                        contentDescription = item.user.screenName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape),
                                    )
                                }
                            },
                            headlineContent = { Text(item.user.screenName, fontWeight = FontWeight.SemiBold) },
                            supportingContent = {
                                Text(
                                    text = item.user.description.ifBlank { "微博用户" },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingContent = if (isSelf && isFollowers) {
                                {
                                    TextButton(onClick = { onRemoveFollower(item) }) {
                                        Text("移除粉丝")
                                    }
                                }
                            } else {
                                null
                            },
                        )
                    }
                    if (hasMore) {
                        item(key = "rel_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                OutlinedButton(onClick = onLoadMore) { Text("加载更多") }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private data class AlbumMonthSection(
    val monthLabel: String?,
    val items: List<IndexedValue<WeiboMediaItem>>,
)

private fun groupAlbumByMonth(items: List<WeiboMediaItem>): List<AlbumMonthSection> {
    if (items.isEmpty()) return emptyList()
    val sections = mutableListOf<AlbumMonthSection>()
    var currentLabel = items.first().timelineMonthLabel
    var bucket = mutableListOf<IndexedValue<WeiboMediaItem>>()
    items.forEachIndexed { index, item ->
        val label = item.timelineMonthLabel ?: currentLabel
        if (label != currentLabel && bucket.isNotEmpty()) {
            sections += AlbumMonthSection(currentLabel, bucket)
            bucket = mutableListOf()
            currentLabel = label
        } else if (currentLabel == null && label != null && bucket.isEmpty()) {
            currentLabel = label
        }
        bucket += IndexedValue(index, item)
    }
    if (bucket.isNotEmpty()) {
        sections += AlbumMonthSection(currentLabel, bucket)
    }
    return sections
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun formatStatCount(count: Int): String = when {
    count >= 100_000 -> "%.1f万".format(count / 10000.0)
    else -> count.toString()
}
