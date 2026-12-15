package com.folio.feature.discovery.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.folio.core.database.BlacklistDao
import com.folio.core.database.BlacklistFilterEngine
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.BlacklistRuleType
import com.folio.core.network.NetworkResult
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.ui.PageLoadState
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.WeiboStatusCard
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    networkClient: WeiboNetworkClient,
    blacklistDao: BlacklistDao,
    showFastRepost: Boolean = false,
    onBack: () -> Unit,
    onOpenStatusDetail: (WeiboStatus, Boolean) -> Unit,
    onOpenMedia: (List<WeiboMediaItem>, Int, String) -> Unit,
    onOpenArticle: (WeiboStatus) -> Unit,
    onOpenRepostComposer: (WeiboStatus, String) -> Unit,
    onOpenUserProfile: (uid: String?, screenName: String?, seedUser: WeiboUser?) -> Unit,
    onOpenSearch: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var loadState by remember { mutableStateOf(PageLoadState.LOADING) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var hasMore by remember { mutableStateOf(false) }
    var nextPage by remember { mutableIntStateOf(1) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var rawStatuses by remember { mutableStateOf<List<WeiboStatus>>(emptyList()) }
    var rules by remember { mutableStateOf<List<BlacklistRuleEntity>>(emptyList()) }

    LaunchedEffect(Unit) {
        blacklistDao.observeAll().collect { rules = it }
    }

    val visibleStatuses = remember(rawStatuses, rules) {
        BlacklistFilterEngine.filter(rawStatuses, rules)
    }

    fun load(reset: Boolean) {
        if (!reset && (isLoadingMore || !hasMore)) return
        val targetPage = if (reset) 1 else nextPage
        scope.launch {
            if (reset) {
                if (rawStatuses.isNotEmpty()) isRefreshing = true else loadState = PageLoadState.LOADING
                errorMessage = null
            } else {
                isLoadingMore = true
            }
            when (val res = networkClient.fetchFavorites(page = targetPage)) {
                is NetworkResult.Success -> {
                    val merged = if (reset) res.data.statuses else (rawStatuses + res.data.statuses).distinctBy { it.mid }
                    rawStatuses = merged
                    isRefreshing = false
                    isLoadingMore = false
                    hasMore = res.data.hasMore
                    nextPage = targetPage + 1
                    loadState = if (merged.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT
                }
                is NetworkResult.Failure -> {
                    isRefreshing = false
                    isLoadingMore = false
                    if (rawStatuses.isEmpty()) {
                        errorMessage = res.error.message
                        loadState = PageLoadState.SERVICE_ERROR
                    } else {
                        snackbarHostState.showSnackbar(res.error.message)
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) { load(reset = true) }

    LaunchedEffect(listState, visibleStatuses.size, hasMore, isLoadingMore) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }.collect { nearBottom ->
            if (nearBottom && hasMore && !isLoadingMore && !isRefreshing) {
                load(reset = false)
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                title = { Text("我的收藏") },
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            FolioStateContainer(
                state = loadState,
                errorMessage = errorMessage,
                emptyMessage = "暂无收藏微博",
                onRetry = { load(reset = true) },
            ) {
                PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = { load(reset = true) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            bottom = 24.dp + navBarBottom,
                        ),
                    ) {
                        items(visibleStatuses, key = { it.mid }) { status ->
                            WeiboStatusCard(
                                status = status.copy(favorited = true),
                                showFastRepost = showFastRepost,
                                onCardClick = { st -> onOpenStatusDetail(st, false) },
                                onEditedBadgeClick = { st -> onOpenStatusDetail(st, true) },
                                onMediaClick = { items, idx -> onOpenMedia(items, idx, status.user.screenName) },
                                onArticleClick = onOpenArticle,
                                onRetweetClick = { rt -> onOpenStatusDetail(rt, false) },
                                onLikeClick = { st ->
                                    scope.launch {
                                        val target = !st.liked
                                        val res = networkClient.toggleLike(st.mid, target)
                                        if (res is NetworkResult.Success) {
                                            rawStatuses = rawStatuses.map {
                                                if (it.mid == st.mid) it.copy(liked = target, attitudesCount = (it.attitudesCount + if (target) 1 else -1).coerceAtLeast(0))
                                                else it
                                            }
                                        }
                                    }
                                },
                                onFavoriteClick = { st ->
                                    scope.launch {
                                        val res = networkClient.toggleFavorite(st.mid, false)
                                        if (res is NetworkResult.Success) {
                                            rawStatuses = rawStatuses.filterNot { it.mid == st.mid }
                                            snackbarHostState.showSnackbar("已取消收藏")
                                        } else if (res is NetworkResult.Failure) {
                                            snackbarHostState.showSnackbar(res.error.message)
                                        }
                                    }
                                },
                                onRepostClick = { st -> onOpenRepostComposer(st, "") },
                                onBlockUser = { st ->
                                    scope.launch {
                                        blacklistDao.insert(
                                            BlacklistRuleEntity(
                                                ruleType = BlacklistRuleType.USER.name,
                                                pattern = st.user.uid,
                                                label = "@${st.user.screenName}",
                                            ),
                                        )
                                        snackbarHostState.showSnackbar("已本地屏蔽 @${st.user.screenName}")
                                    }
                                },
                                onUserClick = { u -> onOpenUserProfile(u.uid, u.screenName, u) },
                                onMentionClick = { nick -> onOpenUserProfile(null, nick, null) },
                                onTopicClick = { topic -> onOpenSearch("#$topic#") },
                                onLinkClick = onOpenLink,
                            )
                        }
                        if (isLoadingMore) {
                            item(key = "fav_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
