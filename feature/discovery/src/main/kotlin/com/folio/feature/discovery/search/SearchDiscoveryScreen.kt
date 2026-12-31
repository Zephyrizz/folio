package com.folio.feature.discovery.search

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.folio.core.network.SearchTabType
import com.folio.core.network.SuperTopicItem
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.network.WeiboUserProfile
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPageStyle
import com.folio.core.ui.FolioPredictiveLayer
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.WeiboStatusCard
import com.folio.core.ui.folioHorizontalTabSwipe
import com.folio.core.ui.folioPageBackdrop
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchDiscoveryScreen(
    viewModel: SearchDiscoveryViewModel,
    showFastRepost: Boolean = false,
    onBack: () -> Unit,
    onOpenStatusDetail: (WeiboStatus, Boolean) -> Unit,
    onOpenMedia: (List<WeiboMediaItem>, Int, String) -> Unit,
    onOpenArticle: (WeiboStatus) -> Unit,
    onOpenRepostComposer: (WeiboStatus, String) -> Unit,
    onOpenUserProfile: (uid: String?, screenName: String?, seedUser: WeiboUser?) -> Unit,
    onOpenSuperTopic: (containerId: String, title: String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val focusManager = LocalFocusManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    var resultsCoverDepth by remember { mutableFloatStateOf(0f) }
    var retainedResultsState by remember { mutableStateOf(state) }
    if (state.hasSubmitted) {
        retainedResultsState = state
    }
    val resultsSessionId = if (state.hasSubmitted) state.searchSessionId else retainedResultsState.searchSessionId
    val statusListState = rememberSaveable(resultsSessionId, saver = LazyListState.Saver) { LazyListState() }
    val userListState = rememberSaveable(resultsSessionId, saver = LazyListState.Saver) { LazyListState() }
    val topicListState = rememberSaveable(resultsSessionId, saver = LazyListState.Saver) { LazyListState() }
    val activeListState = when (state.selectedTab) {
        SearchTabType.STATUS -> statusListState
        SearchTabType.USER -> userListState
        SearchTabType.TOPIC -> topicListState
    }
    val channelRowState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showHotCategoryEditor by remember { mutableStateOf(false) }
    val visibleHotCategories = remember(state.hotSearchCategories) {
        visibleHotSearchCategories(state.hotSearchCategories)
    }
    val selectedHotIndex = visibleHotCategories.indexOf(state.selectedHotCategory).coerceAtLeast(0)
    val activeHotError = state.hotSearchErrors[state.selectedHotCategory]
    val canReturnToLanding = resolveSearchBackAction(state) == SearchBackAction.RETURN_TO_LANDING

    LaunchedEffect(state.showHotSearch) {
        if (!state.showHotSearch) {
            showHotCategoryEditor = false
        }
    }

    LaunchedEffect(selectedHotIndex, visibleHotCategories, state.hasSubmitted, state.showHotSearch) {
        if (!state.hasSubmitted && state.showHotSearch && selectedHotIndex in visibleHotCategories.indices) {
            channelRowState.animateScrollToItem(selectedHotIndex)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toast.collect { snackbarHostState.showSnackbar(it) }
    }

    LaunchedEffect(activeListState, state.selectedTab, state.searchSessionId, state.statusResults.size, state.userResults.size) {
        snapshotFlow {
            val last = activeListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = activeListState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && state.hasSubmitted) {
                    viewModel.loadMoreCurrentTab()
                }
            }
    }

    fun submitQuery(custom: String? = null) {
        focusManager.clearFocus()
        if (custom != null) {
            viewModel.executeSearch(custom, resetSession = true)
        } else {
            viewModel.executeSearch(resetSession = true)
        }
    }

    Scaffold(
        containerColor = tokens.canvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.canvas)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(start = 6.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = {
                            if (canReturnToLanding) {
                                focusManager.clearFocus()
                                viewModel.returnToLanding()
                            } else {
                                onBack()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = tokens.inkPrimary,
                        )
                    }

                    // 38dp Pill Search Bar (does NOT auto-request focus on entry)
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
                            modifier = Modifier.size(18.dp),
                        )
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.query.isEmpty()) {
                                Text(
                                    text = "搜微博、用户、话题或超话",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = state.query,
                                onValueChange = viewModel::updateQuery,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = tokens.inkPrimary),
                                cursorBrush = SolidColor(tokens.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submitQuery() }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(tokens.surfacePressed)
                                    .clickable { viewModel.updateQuery("") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "清空",
                                    tint = tokens.inkSecondary,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }

                    val canSearch = state.query.isNotBlank() && !state.isLoading
                    TextButton(
                        onClick = { submitQuery() },
                        enabled = canSearch,
                    ) {
                        Text(
                            text = "搜索",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (canSearch) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (canSearch) tokens.searchBlue else tokens.inkSecondary.copy(alpha = 0.5f),
                        )
                    }
                }
                FolioHairlineDivider()
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.canvas)
                .padding(innerPadding),
        ) {
            // Landing Layer (Hot Search & History) with live parallax backdrop
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .folioPageBackdrop(style = FolioPageStyle.PUSH, coverDepth = resultsCoverDepth)
                    .background(tokens.canvas)
                    .folioHorizontalTabSwipe(
                            enabled = state.showHotSearch && visibleHotCategories.size > 1,
                            canSwipePrev = selectedHotIndex > 0,
                            canSwipeNext = selectedHotIndex < visibleHotCategories.lastIndex,
                            onSwipePrev = {
                                stepVisibleHotSearchCategory(
                                    visible = visibleHotCategories,
                                    current = state.selectedHotCategory,
                                    delta = -1,
                                )?.let { target ->
                                    haptics.tick()
                                    viewModel.selectHotCategory(target)
                                }
                            },
                            onSwipeNext = {
                                stepVisibleHotSearchCategory(
                                    visible = visibleHotCategories,
                                    current = state.selectedHotCategory,
                                    delta = 1,
                                )?.let { target ->
                                    haptics.tick()
                                    viewModel.selectHotCategory(target)
                                }
                            },
                        ),
                    contentPadding = PaddingValues(
                        top = 14.dp,
                        bottom = 24.dp + navBarBottom,
                    ),
                ) {
                    if (state.searchHistory.isNotEmpty()) {
                        item(key = "history_section") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = tokens.gutter)
                                    .padding(bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "最近搜索",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = tokens.inkSecondary,
                                    )
                                    Text(
                                        text = "清空",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = tokens.inkSecondary,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                haptics.tick()
                                                viewModel.clearHistory()
                                            }
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    state.searchHistory.forEach { item ->
                                        Row(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(tokens.surface)
                                                .border(0.75.dp, tokens.hairline, CircleShape)
                                                .clickable {
                                                    haptics.tick()
                                                    submitQuery(item)
                                                }
                                                .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = item,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "删除历史",
                                                tint = tokens.inkSecondary,
                                                modifier = Modifier
                                                    .size(14.dp)
                                                    .clickable { viewModel.removeHistoryItem(item) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.showHotSearch) {
                        item(key = "hot_title") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = tokens.gutter)
                                    .padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "实时热搜",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = tokens.inkSecondary,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            haptics.tick()
                                            showHotCategoryEditor = true
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "编辑热搜栏目",
                                        tint = tokens.inkSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        item(key = "hot_categories") {
                            LazyRow(
                                state = channelRowState,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                contentPadding = PaddingValues(horizontal = tokens.gutter),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                items(
                                    items = visibleHotCategories,
                                    key = { it.id },
                                ) { category ->
                                    val selected = category == state.selectedHotCategory
                                    Box(
                                        modifier = Modifier
                                            .height(30.dp)
                                            .folioRaisedSurface(
                                                shape = CircleShape,
                                                backgroundColor = if (selected) tokens.inkPrimary else tokens.surface,
                                                borderColor = if (selected) tokens.inkPrimary else tokens.hairline,
                                                elevation = 0.dp,
                                            )
                                            .clickable {
                                                if (!selected) {
                                                    haptics.tick()
                                                    viewModel.selectHotCategory(category)
                                                }
                                            }
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = category.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = if (selected) tokens.canvas else tokens.inkPrimary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }

                        if (state.hotSearchesLoading && state.hotSearches.isEmpty()) {
                            item(key = "hot_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(color = tokens.inkPrimary, strokeWidth = 2.dp)
                                }
                            }
                        } else if (!activeHotError.isNullOrBlank() && state.hotSearches.isEmpty()) {
                            item(key = "hot_error_${state.selectedHotCategory.id}") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = tokens.gutter, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = activeHotError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.inkSecondary,
                                        textAlign = TextAlign.Center,
                                    )
                                    FolioTactilePillButton(
                                        text = "重试",
                                        onClick = {
                                            haptics.tick()
                                            viewModel.loadHotSearches(state.selectedHotCategory, forceRefresh = true)
                                        },
                                        height = 34.dp,
                                    )
                                }
                            }
                        } else {
                            itemsIndexed(
                                items = state.hotSearches,
                                key = { idx, item -> "${state.selectedHotCategory.id}_${idx}_${item.rank}_${item.word}" },
                            ) { idx, item ->
                                val isTop = item.rank in 0..3
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptics.tick()
                                            submitQuery(item.word)
                                        }
                                        .padding(horizontal = tokens.gutter, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = if (item.rank == 0) "顶" else item.rank.toString(),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = if (isTop) tokens.semanticRed else tokens.inkSecondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.width(24.dp),
                                    )
                                    Text(
                                        text = item.word,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isTop) FontWeight.Medium else FontWeight.Normal,
                                        ),
                                        color = tokens.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (item.hotValueText.isNotBlank()) {
                                        Text(
                                            text = item.hotValueText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = tokens.inkSecondary,
                                        )
                                    }
                                    if (item.labelDesc.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(tokens.surface)
                                                .border(0.75.dp, tokens.hairline, RoundedCornerShape(5.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = item.labelDesc,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                                color = if (item.labelDesc == "爆" || item.labelDesc == "沸") {
                                                    tokens.semanticRed
                                                } else {
                                                    tokens.inkSecondary
                                                },
                                            )
                                        }
                                    }
                                }
                                if (idx < state.hotSearches.lastIndex) {
                                    FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
                                }
                            }
                        }
                    } else if (state.searchHistory.isEmpty()) {
                        item(key = "hot_hidden_hint") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = tokens.gutter),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "输入关键词开始搜索",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.inkSecondary,
                                )
                            }
                        }
                    }
                }

            // Results Layer with unified Push/Pop + real-time predictive back to landing
            FolioPredictiveLayer(
                visible = state.hasSubmitted,
                style = FolioPageStyle.PUSH,
                backEnabled = canReturnToLanding,
                onDismiss = {
                    focusManager.clearFocus()
                    viewModel.returnToLanding()
                },
                onCoverDepthChange = { resultsCoverDepth = it },
            ) {
                val resultsState = if (state.hasSubmitted) state else retainedResultsState
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(tokens.canvas),
                ) {
                val searchTabs = SearchTabType.entries
                val searchPagerState = rememberPagerState(
                    initialPage = resultsState.selectedTab.ordinal,
                    pageCount = { searchTabs.size },
                )
                LaunchedEffect(searchPagerState) {
                    snapshotFlow { searchPagerState.settledPage }
                        .distinctUntilChanged()
                        .drop(1)
                        .collect { page ->
                            val targetTab = searchTabs[page]
                            if (state.hasSubmitted && state.selectedTab != targetTab) {
                                haptics.tick()
                                viewModel.selectTab(targetTab)
                            }
                        }
                }
                LaunchedEffect(resultsState.selectedTab, state.hasSubmitted) {
                    if (state.hasSubmitted && searchPagerState.currentPage != resultsState.selectedTab.ordinal && !searchPagerState.isScrollInProgress) {
                        searchPagerState.animateScrollToPage(
                            page = resultsState.selectedTab.ordinal,
                            animationSpec = FolioMotion.pagerSpring(),
                        )
                    }
                }

                // Minimalist 2dp underline Tab strip matching StatusDetailScreen
                Column(modifier = Modifier.fillMaxWidth().background(tokens.canvas)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = tokens.gutter),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        searchTabs.forEach { tab ->
                            val selected = resultsState.selectedTab == tab
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        if (resultsState.selectedTab != tab) haptics.tick()
                                        viewModel.selectTab(tab)
                                        scope.launch {
                                            searchPagerState.animateScrollToPage(
                                                page = tab.ordinal,
                                                animationSpec = FolioMotion.pagerSpring(),
                                            )
                                        }
                                    }
                                    .padding(top = 11.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (selected) tokens.inkPrimary else tokens.inkSecondary,
                                    modifier = Modifier.padding(bottom = 10.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(28.dp)
                                        .height(2.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) tokens.inkPrimary else tokens.canvas),
                                )
                            }
                        }
                    }
                    FolioHairlineDivider()
                }

                when {
                    resultsState.isLoading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = tokens.inkPrimary, strokeWidth = 2.dp)
                    }

                    !resultsState.errorMessage.isNullOrBlank() -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Text(
                                text = resultsState.errorMessage!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.inkSecondary,
                            )
                            FolioTactilePillButton(
                                text = "重新搜索",
                                onClick = { submitQuery() },
                                accent = true,
                            )
                        }
                    }

                    else -> HorizontalPager(
                        state = searchPagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        val tabForPage = searchTabs[pageIndex]
                        val isEmpty = when (tabForPage) {
                            SearchTabType.STATUS -> resultsState.statusResults.isEmpty()
                            SearchTabType.USER -> resultsState.userResults.isEmpty()
                            SearchTabType.TOPIC -> resultsState.topicResults.isEmpty()
                        }
                        if (isEmpty) {
                            FolioStateContainer(
                                state = com.folio.core.ui.PageLoadState.EMPTY,
                                emptyMessage = "未找到相关${tabForPage.label}",
                                onRetry = { submitQuery() },
                            ) {}
                        } else {
                            LazyColumn(
                                state = when (tabForPage) {
                                    SearchTabType.STATUS -> statusListState
                                    SearchTabType.USER -> userListState
                                    SearchTabType.TOPIC -> topicListState
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(tokens.canvas),
                                contentPadding = PaddingValues(bottom = 24.dp + navBarBottom),
                            ) {
                                when (tabForPage) {
                                    SearchTabType.STATUS -> {
                                        itemsIndexed(
                                            items = resultsState.statusResults,
                                            key = { _, it -> it.mid },
                                        ) { _, status ->
                                            WeiboStatusCard(
                                                status = status,
                                                showFastRepost = showFastRepost,
                                                onCardClick = { st -> onOpenStatusDetail(st, false) },
                                                onEditedBadgeClick = { st -> onOpenStatusDetail(st, true) },
                                                onMediaClick = { items, idx -> onOpenMedia(items, idx, status.user.screenName) },
                                                onArticleClick = onOpenArticle,
                                                onRetweetClick = { rt -> onOpenStatusDetail(rt, false) },
                                                onLikeClick = viewModel::toggleLikeStatus,
                                                onFavoriteClick = viewModel::toggleFavoriteStatus,
                                                onRepostClick = { st -> onOpenRepostComposer(st, "") },
                                                onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                                onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                                onTopicClick = { topic -> submitQuery("#$topic#") },
                                                onLinkClick = onOpenLink,
                                            )
                                        }
                                    }
                                    SearchTabType.USER -> {
                                        itemsIndexed(
                                            items = resultsState.userResults,
                                            key = { _, it -> it.user.uid },
                                        ) { idx, userProfile ->
                                            SearchUserRow(
                                                profile = userProfile,
                                                showDivider = idx < resultsState.userResults.lastIndex,
                                                onClick = {
                                                    onOpenUserProfile(
                                                        userProfile.user.uid,
                                                        userProfile.user.screenName,
                                                        userProfile.user,
                                                    )
                                                },
                                                onToggleFollow = {
                                                    haptics.confirm()
                                                    viewModel.toggleFollowUser(userProfile)
                                                },
                                            )
                                        }
                                    }
                                    SearchTabType.TOPIC -> {
                                        itemsIndexed(
                                            items = resultsState.topicResults,
                                            key = { idx, it -> "${idx}_${it.containerId}_${it.title}" },
                                        ) { idx, topic ->
                                            SearchTopicRow(
                                                topic = topic,
                                                showDivider = idx < resultsState.topicResults.lastIndex,
                                                onClick = {
                                                    if (topic.isSuperTopic && topic.containerId.startsWith("100808")) {
                                                        onOpenSuperTopic(topic.containerId, topic.title)
                                                    } else {
                                                        viewModel.selectTab(SearchTabType.STATUS)
                                                        submitQuery("#${topic.title}#")
                                                    }
                                                },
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
    }

    if (showHotCategoryEditor && state.showHotSearch) {
        HotSearchCategoryEditorSheet(
            categories = state.hotSearchCategories,
            selectedCategory = state.selectedHotCategory,
            onCommitOrder = viewModel::commitHotSearchCategories,
            onToggleHidden = viewModel::toggleHotSearchCategoryHidden,
            onResetDefault = viewModel::resetHotSearchCategories,
            onDismiss = { showHotCategoryEditor = false },
        )
    }
}

@Composable
private fun SearchUserRow(
    profile: WeiboUserProfile,
    showDivider: Boolean,
    onClick: () -> Unit,
    onToggleFollow: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val avatarShape = RoundedCornerShape(percent = FolioDesign.readingStyle.avatarCornerPercent)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(avatarShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, avatarShape),
                contentAlignment = Alignment.Center,
            ) {
                if (profile.user.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = profile.user.avatarUrl,
                        contentDescription = profile.user.screenName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = profile.user.screenName.take(1).ifBlank { "微" },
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
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = profile.user.screenName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (profile.user.verified) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "认证",
                            tint = tokens.searchBlue,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                if (profile.user.description.isNotBlank()) {
                    Text(
                        text = profile.user.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (profile.followersCount > 0) {
                    Text(
                        text = "粉丝 ${profile.followersCount}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.inkSecondary,
                    )
                }
            }
            FolioTactilePillButton(
                text = if (profile.following) "已关注" else "关注",
                onClick = onToggleFollow,
                accent = !profile.following,
                height = 32.dp,
            )
        }
        if (showDivider) {
            FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
        }
    }
}

@Composable
private fun SearchTopicRow(
    topic: SuperTopicItem,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.canvas)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (topic.avatarUrl.isNotBlank()) {
                    AsyncImage(
                        model = topic.avatarUrl,
                        contentDescription = topic.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Tag,
                        contentDescription = null,
                        tint = tokens.searchBlue,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "#${topic.title}#",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (topic.isSuperTopic && topic.containerId.startsWith("100808")) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(tokens.surface)
                                .border(0.75.dp, tokens.hairline, RoundedCornerShape(5.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = "超话",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = tokens.searchBlue,
                            )
                        }
                    }
                }
                if (topic.subtitle.isNotBlank()) {
                    Text(
                        text = topic.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (showDivider) {
            FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))
        }
    }
}
