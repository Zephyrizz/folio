package com.folio.feature.discovery.supertopic

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.ui.PageLoadState
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.WeiboStatusCard
import com.folio.core.ui.collectStateHoldingRouteMotion
import com.folio.feature.discovery.profile.ShortcutHelper
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperTopicListScreen(
    viewModel: SuperTopicListViewModel,
    onBack: () -> Unit,
    onOpenSuperTopic: (containerId: String, title: String) -> Unit,
    onOpenSearch: (String) -> Unit,
) {
    val state by collectStateHoldingRouteMotion(viewModel.uiState)
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.toast.collect { snackbarHostState.showSnackbar(it) }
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
                title = { Text("我的超级话题") },
                actions = {
                    IconButton(onClick = { onOpenSearch("") }) {
                        Icon(Icons.Rounded.Search, contentDescription = "搜索超话")
                    }
                },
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
                state = state.loadState,
                errorMessage = state.errorMessage,
                emptyMessage = "暂未关注超级话题，可在搜索中发现超话",
                onRetry = viewModel::refresh,
            ) {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 10.dp,
                            bottom = 24.dp + navBarBottom,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(state.topics, key = { it.containerId }) { topic ->
                            ElevatedCard(
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenSuperTopic(topic.containerId, topic.title) },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    if (topic.avatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = topic.avatarUrl,
                                            contentDescription = topic.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Rounded.Tag, contentDescription = null)
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = topic.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (topic.levelText.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                                ) {
                                                    Text(
                                                        text = topic.levelText,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (topic.subtitle.isNotBlank()) {
                                            Text(
                                                text = topic.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (topic.checkedIn) {
                                        OutlinedButton(onClick = {}, enabled = false) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("已签")
                                        }
                                    } else {
                                        Button(onClick = { viewModel.checkIn(topic) }) {
                                            Text("签到")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SuperTopicDetailScreen(
    viewModel: SuperTopicDetailViewModel,
    okHttpClient: OkHttpClient,
    showFastRepost: Boolean = false,
    onBack: () -> Unit,
    onOpenComposerForTopic: (String) -> Unit,
    onOpenStatusDetail: (WeiboStatus, Boolean) -> Unit,
    onOpenMedia: (List<WeiboMediaItem>, Int, String) -> Unit,
    onOpenArticle: (WeiboStatus) -> Unit,
    onOpenRepostComposer: (WeiboStatus, String) -> Unit,
    onOpenUserProfile: (uid: String?, screenName: String?, seedUser: WeiboUser?) -> Unit,
    onOpenSearch: (String) -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val state by collectStateHoldingRouteMotion(viewModel.uiState) { held, incoming ->
        held.essenceOnly != incoming.essenceOnly
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        viewModel.toast.collect { snackbarHostState.showSnackbar(it) }
    }

    LaunchedEffect(listState, state.statuses.size, state.hasMore, state.isLoadingMore) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }.collect { nearBottom ->
            if (nearBottom && state.hasMore && !state.isLoadingMore && !state.isRefreshing) {
                viewModel.loadFeed(reset = false)
            }
        }
    }

    val detail = state.detail
    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Text(
                        text = "#${state.title}#",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val res = ShortcutHelper.pinSuperTopicShortcut(
                                    context = context,
                                    okHttpClient = okHttpClient,
                                    containerId = state.containerId,
                                    title = state.title,
                                    avatarUrl = detail?.item?.avatarUrl.orEmpty(),
                                )
                                snackbarHostState.showSnackbar(
                                    res.getOrElse { it.message ?: "添加桌面快捷方式失败" },
                                )
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.AddToHomeScreen, contentDescription = "添加到桌面")
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onOpenComposerForTopic("#${state.title}[超话]# ") },
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "发超话帖")
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                bottom = 84.dp + navBarBottom,
            ),
        ) {
            item(key = "topic_header") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            val avatar = detail?.item?.avatarUrl.orEmpty()
                            if (avatar.isNotBlank()) {
                                AsyncImage(
                                    model = avatar,
                                    contentDescription = state.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                                )
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(56.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Tag, contentDescription = null)
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = state.title,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                val subtitle = detail?.item?.subtitle.orEmpty()
                                if (subtitle.isNotBlank()) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val checkedIn = detail?.item?.checkedIn == true
                            if (checkedIn) {
                                OutlinedButton(onClick = {}, enabled = false) {
                                    Text("已签到")
                                }
                            } else {
                                Button(
                                    onClick = viewModel::checkIn,
                                    enabled = !state.checkingIn,
                                ) {
                                    Text(if (state.checkingIn) "签到中" else "每日签到")
                                }
                            }
                        }

                        if (!detail?.description.isNullOrBlank()) {
                            Text(
                                text = detail!!.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !state.essenceOnly,
                                onClick = { viewModel.setEssenceOnly(false) },
                                label = { Text("最新广场") },
                            )
                            FilterChip(
                                selected = state.essenceOnly,
                                onClick = { viewModel.setEssenceOnly(true) },
                                label = { Text("精华帖") },
                            )
                        }
                    }
                }
            }

            if (state.statuses.isEmpty()) {
                item(key = "topic_feed_state") {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)) {
                        FolioStateContainer(
                            state = if (state.loadState == PageLoadState.CONTENT) PageLoadState.EMPTY else state.loadState,
                            errorMessage = state.errorMessage,
                            emptyMessage = "该超话暂无帖子",
                            onRetry = { viewModel.loadFeed(reset = true) },
                        ) {}
                    }
                }
            } else {
                items(state.statuses, key = { it.mid }) { status ->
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
                        onTopicClick = { topic -> onOpenSearch("#$topic#") },
                        onLinkClick = onOpenLink,
                    )
                }
                if (state.isLoadingMore) {
                    item(key = "topic_loading_more") {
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
