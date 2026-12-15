package com.folio.feature.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.database.AccountEntity
import com.folio.core.database.BlacklistDao
import com.folio.core.database.BlacklistFilterEngine
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.BlacklistRuleType
import com.folio.core.database.DraftDao
import com.folio.core.database.DrawerItemConfig
import com.folio.core.database.FabMode
import com.folio.core.database.ImageViewQuality
import com.folio.core.database.FolioPreferencesRepository
import com.folio.core.database.FolioUserPreferences
import com.folio.core.database.StatusHistoryDao
import com.folio.core.database.StatusHistoryEntity
import com.folio.core.database.ThemeMode
import com.folio.core.database.UserHistoryDao
import com.folio.core.database.UserHistoryEntity
import com.folio.core.network.HotSearchItem
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticeItem
import com.folio.core.network.NetworkConnectivityMonitor
import com.folio.core.network.NetworkResult
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import com.folio.core.network.UnreadCountSummary
import com.folio.core.network.WeiboArticleDetail
import com.folio.core.network.WeiboErrorCategory
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.ui.PageLoadState
import com.folio.feature.auth.AccountRepository
import com.folio.feature.auth.AuthSaveResult
import com.folio.feature.auth.WebLoginMode
import com.folio.feature.timeline.detail.StatusDetailController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeTab(val index: Int, val label: String) {
    WEIBO(0, "微博"),
    MESSAGE(1, "消息"),
    HOT(2, "热门"),
}

sealed class TimelineUiEffect {
    data class ScrollToTop(val tabIndex: Int, val animate: Boolean) : TimelineUiEffect()
    data class RestoreScroll(val tabIndex: Int, val index: Int, val offset: Int) : TimelineUiEffect()
    data class ShowMessage(val text: String) : TimelineUiEffect()
    data class CopyText(val text: String) : TimelineUiEffect()
    data object MoveTaskToBack : TimelineUiEffect()
}

data class TabFeedUiState(
    val loadState: PageLoadState = PageLoadState.LOADING,
    val statuses: List<WeiboStatus> = emptyList(),
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextMaxId: String? = null,
    val errorMessage: String? = null,
    val requiresLogin: Boolean = false,
)

data class HomeUiState(
    val selectedTab: HomeTab = HomeTab.WEIBO,
    val activeAccount: AccountEntity? = null,
    val accounts: List<AccountEntity> = emptyList(),
    val preferences: FolioUserPreferences = FolioUserPreferences(),
    val groups: List<TimelineGroup> = listOf(TimelineGroup.DEFAULT_ALL, TimelineGroup.DEFAULT_UNREAD),
    val currentGroup: TimelineGroup = TimelineGroup.DEFAULT_ALL,
    val messageCategory: MessageCategory = MessageCategory.AT_STATUS,
    val unreadSummary: UnreadCountSummary = UnreadCountSummary(),
    val hotSearches: List<HotSearchItem> = emptyList(),
    val weiboFeed: TabFeedUiState = TabFeedUiState(),
    val messageFeed: TabFeedUiState = TabFeedUiState(),
    val messageNoticeFeed: MessageNoticeFeedUiState = MessageNoticeFeedUiState(),
    val hotFeed: TabFeedUiState = TabFeedUiState(),
    val blacklistRules: List<BlacklistRuleEntity> = emptyList(),
    val draftCount: Int = 0,
    val isOnline: Boolean = true,
    val webLoginMode: WebLoginMode? = null,
    val webLoginMessage: String? = null,
    val isVerifyingLogin: Boolean = false,
    val showAccountManager: Boolean = false,
    val showGroupPicker: Boolean = false,
    val showUnreadGroupDialog: Boolean = false,
    val showReselectHintDialog: Boolean = false,
    val showBlacklistSheet: Boolean = false,
    val showSearchSheet: Boolean = false,
    val searchQuery: String = "",
    val searchLoading: Boolean = false,
    val searchResults: List<WeiboStatus> = emptyList(),
    val searchError: String? = null,
    val quickKeywordTarget: WeiboStatus? = null,
    val detailStack: List<WeiboStatus> = emptyList(),
    val galleryItems: List<WeiboMediaItem> = emptyList(),
    val galleryInitialIndex: Int = 0,
    val activeVideoItem: WeiboMediaItem? = null,
    val activeVideoTitle: String = "",
    val activeArticleTitle: String = "",
    val activeArticleUrl: String? = null,
    val articleLoading: Boolean = false,
    val articleDetail: WeiboArticleDetail? = null,
    val articleError: String? = null,
    val showHistorySheet: Boolean = false,
    val browseHistory: List<StatusHistoryEntity> = emptyList(),
    val userHistory: List<UserHistoryEntity> = emptyList(),
)

class TimelineViewModel(
    private val accountRepository: AccountRepository,
    private val timelineRepository: TimelineRepository,
    private val preferencesRepository: FolioPreferencesRepository,
    private val blacklistDao: BlacklistDao,
    private val draftDao: DraftDao,
    private val statusHistoryDao: StatusHistoryDao,
    private val userHistoryDao: UserHistoryDao,
    private val networkClient: WeiboNetworkClient,
    private val connectivityMonitor: NetworkConnectivityMonitor,
) : ViewModel() {

    private val detailControllers = LinkedHashMap<String, StatusDetailController>()

    private val scrollMemory = TabScrollMemory()

    private val rawWeiboStatuses = MutableStateFlow<List<WeiboStatus>>(emptyList())
    private val rawMessageStatuses = MutableStateFlow<List<WeiboStatus>>(emptyList())
    private val rawMessageNotices = MutableStateFlow<List<MessageNoticeItem>>(emptyList())
    private val rawHotStatuses = MutableStateFlow<List<WeiboStatus>>(emptyList())

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<TimelineUiEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<TimelineUiEffect> = _effects.asSharedFlow()

    private var lastObservedAccountUid: String? = null
    private var initialRestoreCompleted = false

    init {
        observePreferencesAndLocalTables()
        observeFilteredTimelines()
        observeAccountChanges()
        bootstrap()
    }

    private fun bootstrap() {
        viewModelScope.launch {
            val restored = accountRepository.restoreActiveSessionOnStartup()
            initialRestoreCompleted = true
            if (restored != null) {
                loadAccountFeedAndGroups(restored.uid, allowNetwork = true)
            } else {
                _uiState.update { state ->
                    state.copy(
                        weiboFeed = TabFeedUiState(
                            loadState = PageLoadState.EMPTY,
                            emptyStateMessage(),
                            requiresLogin = true,
                        ),
                        messageFeed = TabFeedUiState(
                            loadState = PageLoadState.EMPTY,
                            requiresLogin = true,
                        ),
                        messageNoticeFeed = MessageNoticeFeedUiState(
                            loadState = PageLoadState.EMPTY,
                            requiresLogin = true,
                        ),
                    )
                }
            }
            refreshHotTab()
        }
    }

    private fun emptyStateMessage(): List<WeiboStatus> = emptyList()

    private fun observePreferencesAndLocalTables() {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                _uiState.update { state ->
                    val resolvedGroup = state.groups.firstOrNull { it.gid == prefs.selectedGroupId }
                        ?: state.currentGroup
                    state.copy(
                        preferences = prefs,
                        currentGroup = resolvedGroup,
                    )
                }
            }
        }
        viewModelScope.launch {
            blacklistDao.observeAll().collect { rules ->
                _uiState.update { it.copy(blacklistRules = rules) }
            }
        }
        viewModelScope.launch {
            draftDao.observeCount().collect { count ->
                _uiState.update { it.copy(draftCount = count) }
            }
        }
        viewModelScope.launch {
            connectivityMonitor.isOnline.collect { online ->
                _uiState.update { it.copy(isOnline = online) }
            }
        }
        viewModelScope.launch {
            accountRepository.accounts.collect { list ->
                _uiState.update { it.copy(accounts = list) }
            }
        }
        viewModelScope.launch {
            statusHistoryDao.observeRecent().collect { history ->
                _uiState.update { it.copy(browseHistory = history) }
            }
        }
        viewModelScope.launch {
            userHistoryDao.observeRecent().collect { users ->
                _uiState.update { it.copy(userHistory = users) }
            }
        }
    }

    private fun observeFilteredTimelines() {
        viewModelScope.launch {
            combine(
                rawWeiboStatuses,
                rawMessageStatuses,
                rawHotStatuses,
                blacklistDao.observeAll(),
            ) { weibo, msg, hot, rules ->
                Triple(
                    BlacklistFilterEngine.filter(weibo, rules),
                    BlacklistFilterEngine.filter(msg, rules),
                    BlacklistFilterEngine.filter(hot, rules),
                )
            }.collect { (weiboFiltered, msgFiltered, hotFiltered) ->
                _uiState.update { state ->
                    state.copy(
                        weiboFeed = state.weiboFeed.copy(
                            statuses = weiboFiltered,
                            loadState = resolveContentState(state.weiboFeed.loadState, weiboFiltered),
                        ),
                        messageFeed = state.messageFeed.copy(
                            statuses = msgFiltered,
                            loadState = resolveContentState(state.messageFeed.loadState, msgFiltered),
                        ),
                        hotFeed = state.hotFeed.copy(
                            statuses = hotFiltered,
                            loadState = resolveContentState(state.hotFeed.loadState, hotFiltered),
                        ),
                    )
                }
            }
        }
    }

    private fun resolveContentState(current: PageLoadState, filtered: List<WeiboStatus>): PageLoadState {
        return when {
            filtered.isNotEmpty() -> PageLoadState.CONTENT
            current == PageLoadState.CONTENT -> PageLoadState.EMPTY
            else -> current
        }
    }

    private fun observeAccountChanges() {
        viewModelScope.launch {
            accountRepository.activeAccount
                .distinctUntilChanged { old, new -> old?.uid == new?.uid && old?.updatedAt == new?.updatedAt }
                .collect { account ->
                    _uiState.update { it.copy(activeAccount = account) }
                    if (!initialRestoreCompleted) return@collect
                    val newUid = account?.uid
                    if (newUid != lastObservedAccountUid) {
                        lastObservedAccountUid = newUid
                        scrollMemory.clearAll()
                        if (newUid != null) {
                            loadAccountFeedAndGroups(newUid, allowNetwork = true)
                        } else {
                            rawWeiboStatuses.value = emptyList()
                            rawMessageStatuses.value = emptyList()
                            rawMessageNotices.value = emptyList()
                            _uiState.update {
                                it.copy(
                                    groups = listOf(TimelineGroup.DEFAULT_ALL, TimelineGroup.DEFAULT_UNREAD),
                                    currentGroup = TimelineGroup.DEFAULT_ALL,
                                    unreadSummary = UnreadCountSummary(),
                                    weiboFeed = TabFeedUiState(loadState = PageLoadState.EMPTY, requiresLogin = true),
                                    messageFeed = TabFeedUiState(loadState = PageLoadState.EMPTY, requiresLogin = true),
                                    messageNoticeFeed = MessageNoticeFeedUiState(loadState = PageLoadState.EMPTY, requiresLogin = true),
                                )
                            }
                        }
                    }
                }
        }
    }

    private suspend fun loadAccountFeedAndGroups(uid: String, allowNetwork: Boolean) {
        val cachedGroups = timelineRepository.loadCachedGroups(uid)
        val preferredGid = _uiState.value.preferences.selectedGroupId
        val selectedGroup = cachedGroups.firstOrNull { it.gid == preferredGid } ?: cachedGroups.first()
        val cachedStatuses = timelineRepository.loadCachedStatuses(uid, selectedGroup.gid)
        if (cachedStatuses.isNotEmpty()) {
            rawWeiboStatuses.value = cachedStatuses
            _uiState.update {
                it.copy(
                    groups = cachedGroups,
                    currentGroup = selectedGroup,
                    weiboFeed = it.weiboFeed.copy(
                        loadState = PageLoadState.CONTENT,
                        requiresLogin = false,
                        errorMessage = null,
                    ),
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    groups = cachedGroups,
                    currentGroup = selectedGroup,
                    weiboFeed = TabFeedUiState(loadState = PageLoadState.LOADING),
                )
            }
        }

        if (allowNetwork) {
            refreshWeiboTab(showRefreshSpinner = cachedStatuses.isNotEmpty())
            refreshUnreadCounts()
            val groupRes = timelineRepository.refreshGroups(uid)
            if (groupRes is NetworkResult.Success && groupRes.data.isNotEmpty()) {
                _uiState.update { state ->
                    val nextGroup = groupRes.data.firstOrNull { it.gid == state.currentGroup.gid }
                        ?: groupRes.data.first()
                    state.copy(groups = groupRes.data, currentGroup = nextGroup)
                }
            }
        }
    }

    fun refreshUnreadCounts() {
        if (_uiState.value.activeAccount == null && !networkClient.sessionStore.snapshot.value.loggedIn) return
        viewModelScope.launch {
            val res = timelineRepository.fetchUnreadCounts()
            if (res is NetworkResult.Success) {
                _uiState.update { it.copy(unreadSummary = res.data) }
            }
        }
    }

    fun selectTabIndex(tabIndex: Int) {
        val target = HomeTab.entries.getOrNull(tabIndex) ?: HomeTab.WEIBO
        if (_uiState.value.selectedTab != target) {
            _uiState.update { it.copy(selectedTab = target) }
            viewModelScope.launch { preferencesRepository.setLastSelectedTab(target.index) }
            when (target) {
                HomeTab.WEIBO -> if (rawWeiboStatuses.value.isEmpty()) refreshWeiboTab()
                HomeTab.MESSAGE -> refreshMessageTab(showRefreshSpinner = rawMessageNotices.value.isNotEmpty())
                HomeTab.HOT -> if (rawHotStatuses.value.isEmpty()) refreshHotTab()
            }
        }
    }

    fun selectTab(tab: HomeTab, currentIndex: Int, currentOffset: Int) {
        val state = _uiState.value
        if (state.selectedTab == tab) {
            val reselectRefresh = state.preferences.reselectTabRefresh
            val cmd = scrollMemory.onReselectTab(
                tabIndex = tab.index,
                currentIndex = currentIndex,
                currentOffset = currentOffset,
                reselectRefresh = reselectRefresh,
            )
            if (!reselectRefresh && !state.preferences.hasShownReselectHint && cmd is ScrollCommand.SaveAndScrollToTop) {
                _uiState.update { it.copy(showReselectHintDialog = true) }
            }
            viewModelScope.launch {
                when (cmd) {
                    is ScrollCommand.SaveAndScrollToTop -> {
                        _effects.emit(TimelineUiEffect.ScrollToTop(tab.index, animate = false))
                    }
                    is ScrollCommand.RestorePosition -> {
                        _effects.emit(TimelineUiEffect.RestoreScroll(tab.index, cmd.index, cmd.offset))
                    }
                    is ScrollCommand.ScrollToTopAndRefresh -> {
                        _effects.emit(TimelineUiEffect.ScrollToTop(tab.index, animate = true))
                        refreshTab(tab)
                    }
                }
            }
        } else {
            _uiState.update { it.copy(selectedTab = tab) }
            viewModelScope.launch {
                preferencesRepository.setLastSelectedTab(tab.index)
            }
            when (tab) {
                HomeTab.WEIBO -> if (rawWeiboStatuses.value.isEmpty()) refreshWeiboTab()
                HomeTab.MESSAGE -> if (rawMessageNotices.value.isEmpty()) refreshMessageTab()
                HomeTab.HOT -> if (rawHotStatuses.value.isEmpty()) refreshHotTab()
            }
        }
    }

    fun onTopBarDoubleTap() {
        val tab = _uiState.value.selectedTab
        viewModelScope.launch {
            _effects.emit(TimelineUiEffect.ScrollToTop(tab.index, animate = true))
        }
        refreshTab(tab)
    }

    fun onTopBarTitleTap() {
        when (_uiState.value.selectedTab) {
            HomeTab.WEIBO -> _uiState.update { it.copy(showGroupPicker = true) }
            HomeTab.MESSAGE -> {
                val all = MessageCategory.entries
                val next = all[(_uiState.value.messageCategory.ordinal + 1) % all.size]
                selectMessageCategory(next)
            }
            HomeTab.HOT -> Unit // Disabled on Hot tab per `01` §2.1
        }
    }

    fun selectMessageCategory(category: MessageCategory) {
        _uiState.update { it.copy(messageCategory = category) }
        refreshMessageTab()
    }

    fun selectGroup(group: TimelineGroup) {
        val prefs = _uiState.value.preferences
        val showUnreadHint = group.type == TimelineGroupType.UNREAD && !prefs.hasShownUnreadGroupHint
        _uiState.update {
            it.copy(
                currentGroup = group,
                showGroupPicker = false,
                showUnreadGroupDialog = showUnreadHint,
            )
        }
        viewModelScope.launch {
            preferencesRepository.setSelectedGroupId(group.gid)
            val uid = _uiState.value.activeAccount?.uid
            if (uid != null) {
                val cached = timelineRepository.loadCachedStatuses(uid, group.gid)
                if (cached.isNotEmpty()) {
                    rawWeiboStatuses.value = cached
                }
            }
            refreshWeiboTab(showRefreshSpinner = rawWeiboStatuses.value.isNotEmpty())
        }
    }

    fun dismissUnreadGroupDialog() {
        _uiState.update { it.copy(showUnreadGroupDialog = false) }
        viewModelScope.launch { preferencesRepository.markUnreadGroupHintShown() }
    }

    fun dismissReselectHintDialog() {
        _uiState.update { it.copy(showReselectHintDialog = false) }
        viewModelScope.launch { preferencesRepository.markReselectHintShown() }
    }

    fun refreshTab(tab: HomeTab = _uiState.value.selectedTab) {
        when (tab) {
            HomeTab.WEIBO -> refreshWeiboTab(showRefreshSpinner = true)
            HomeTab.MESSAGE -> refreshMessageTab(showRefreshSpinner = true)
            HomeTab.HOT -> refreshHotTab(showRefreshSpinner = true)
        }
    }

    fun refreshWeiboTab(showRefreshSpinner: Boolean = false) {
        val account = _uiState.value.activeAccount
        if (account == null && !networkClient.sessionStore.snapshot.value.loggedIn) {
            rawWeiboStatuses.value = emptyList()
            _uiState.update {
                it.copy(
                    weiboFeed = TabFeedUiState(
                        loadState = PageLoadState.EMPTY,
                        requiresLogin = true,
                    ),
                )
            }
            return
        }

        if (!connectivityMonitor.isCurrentlyOnline() && rawWeiboStatuses.value.isEmpty()) {
            _uiState.update {
                it.copy(
                    weiboFeed = TabFeedUiState(
                        loadState = PageLoadState.NO_NETWORK,
                        errorMessage = "当前处于离线或飞行模式，请检查网络后重试",
                    ),
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { state ->
                val hasContent = state.weiboFeed.statuses.isNotEmpty()
                state.copy(
                    weiboFeed = state.weiboFeed.copy(
                        isRefreshing = showRefreshSpinner && hasContent,
                        loadState = if (hasContent) PageLoadState.CONTENT else PageLoadState.LOADING,
                        errorMessage = null,
                        requiresLogin = false,
                    ),
                )
            }

            val group = _uiState.value.currentGroup
            when (val res = timelineRepository.fetchTimelinePage(account?.uid, group, maxId = null)) {
                is NetworkResult.Success -> {
                    rawWeiboStatuses.value = res.data.statuses
                    val filtered = BlacklistFilterEngine.filter(res.data.statuses, _uiState.value.blacklistRules)
                    _uiState.update { state ->
                        state.copy(
                            weiboFeed = state.weiboFeed.copy(
                                loadState = if (filtered.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                                statuses = filtered,
                                isRefreshing = false,
                                hasMore = res.data.hasMore,
                                nextMaxId = res.data.nextMaxId,
                                errorMessage = null,
                                requiresLogin = false,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    applyFailureToTab(HomeTab.WEIBO, res.error)
                }
            }
        }
    }

    fun refreshMessageTab(showRefreshSpinner: Boolean = false) {
        if (_uiState.value.activeAccount == null && !networkClient.sessionStore.snapshot.value.loggedIn) {
            rawMessageStatuses.value = emptyList()
            rawMessageNotices.value = emptyList()
            _uiState.update {
                it.copy(
                    messageFeed = TabFeedUiState(
                        loadState = PageLoadState.EMPTY,
                        requiresLogin = true,
                    ),
                    messageNoticeFeed = MessageNoticeFeedUiState(
                        loadState = PageLoadState.EMPTY,
                        requiresLogin = true,
                    ),
                )
            }
            return
        }
        refreshUnreadCounts()
        viewModelScope.launch {
            _uiState.update { state ->
                val hasNoticeContent = state.messageNoticeFeed.items.isNotEmpty()
                state.copy(
                    messageNoticeFeed = state.messageNoticeFeed.copy(
                        isRefreshing = showRefreshSpinner && hasNoticeContent,
                        loadState = if (hasNoticeContent) PageLoadState.CONTENT else PageLoadState.LOADING,
                        errorMessage = null,
                    ),
                )
            }
            when (val res = timelineRepository.fetchMessageNotices(_uiState.value.messageCategory, page = 1)) {
                is NetworkResult.Success -> {
                    val rules = _uiState.value.blacklistRules
                    val filteredItems = res.data.items.filter { item ->
                        val st = item.targetStatus
                        if (st != null) BlacklistFilterEngine.filter(listOf(st), rules).isNotEmpty() else true
                    }
                    rawMessageNotices.value = filteredItems
                    _uiState.update { state ->
                        state.copy(
                            messageNoticeFeed = state.messageNoticeFeed.copy(
                                loadState = if (filteredItems.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                                items = filteredItems,
                                isRefreshing = false,
                                hasMore = res.data.hasMore,
                                nextPage = res.data.nextPage,
                                errorMessage = null,
                                requiresLogin = false,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    val current = _uiState.value.messageNoticeFeed
                    if (current.items.isNotEmpty()) {
                        _uiState.update { it.copy(messageNoticeFeed = it.messageNoticeFeed.copy(isRefreshing = false)) }
                        _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                    } else {
                        val nextLoadState = when (res.error.category) {
                            WeiboErrorCategory.NO_NETWORK -> PageLoadState.NO_NETWORK
                            else -> PageLoadState.SERVICE_ERROR
                        }
                        _uiState.update {
                            it.copy(
                                messageNoticeFeed = it.messageNoticeFeed.copy(
                                    loadState = nextLoadState,
                                    isRefreshing = false,
                                    errorMessage = res.error.message,
                                    requiresLogin = res.error.category == WeiboErrorCategory.SESSION_EXPIRED,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadMoreMessages() {
        val feed = _uiState.value.messageNoticeFeed
        if (feed.isLoadingMore || feed.isRefreshing || !feed.hasMore) return
        viewModelScope.launch {
            _uiState.update { it.copy(messageNoticeFeed = it.messageNoticeFeed.copy(isLoadingMore = true)) }
            when (val res = timelineRepository.fetchMessageNotices(_uiState.value.messageCategory, page = feed.nextPage)) {
                is NetworkResult.Success -> {
                    val merged = (rawMessageNotices.value + res.data.items).distinctBy { it.id }
                    rawMessageNotices.value = merged
                    _uiState.update {
                        it.copy(
                            messageNoticeFeed = it.messageNoticeFeed.copy(
                                items = merged,
                                isLoadingMore = false,
                                hasMore = res.data.hasMore && res.data.items.isNotEmpty(),
                                nextPage = res.data.nextPage,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { it.copy(messageNoticeFeed = it.messageNoticeFeed.copy(isLoadingMore = false)) }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                }
            }
        }
    }

    fun toggleFollowFromNotice(item: MessageNoticeItem) {
        if (_uiState.value.activeAccount == null) {
            openWebLogin(WebLoginMode.ADD_ACCOUNT)
            return
        }
        val targetFollow = !item.isFollowing
        _uiState.update { state ->
            state.copy(
                messageNoticeFeed = state.messageNoticeFeed.copy(
                    items = state.messageNoticeFeed.items.map {
                        if (it.id == item.id) it.copy(isFollowing = targetFollow) else it
                    },
                ),
            )
        }
        viewModelScope.launch {
            val res = networkClient.setFollowUser(item.user.uid, targetFollow)
            if (res is NetworkResult.Failure) {
                _uiState.update { state ->
                    state.copy(
                        messageNoticeFeed = state.messageNoticeFeed.copy(
                            items = state.messageNoticeFeed.items.map {
                                if (it.id == item.id) item else it
                            },
                        ),
                    )
                }
                _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            } else {
                _effects.emit(TimelineUiEffect.ShowMessage(if (targetFollow) "已关注 @${item.user.screenName}" else "已取消关注"))
            }
        }
    }

    fun refreshHotTab(showRefreshSpinner: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { state ->
                val hasContent = state.hotFeed.statuses.isNotEmpty()
                state.copy(
                    hotFeed = state.hotFeed.copy(
                        isRefreshing = showRefreshSpinner && hasContent,
                        loadState = if (hasContent) PageLoadState.CONTENT else PageLoadState.LOADING,
                        errorMessage = null,
                    ),
                )
            }
            val hotSearchRes = timelineRepository.fetchHotSearch()
            if (hotSearchRes is NetworkResult.Success) {
                _uiState.update { it.copy(hotSearches = hotSearchRes.data.take(12)) }
            }
            when (val res = timelineRepository.fetchHotTimeline(maxId = null)) {
                is NetworkResult.Success -> {
                    rawHotStatuses.value = res.data.statuses
                    val filtered = BlacklistFilterEngine.filter(res.data.statuses, _uiState.value.blacklistRules)
                    val hasAnyHotContent = filtered.isNotEmpty() || _uiState.value.hotSearches.isNotEmpty()
                    _uiState.update { state ->
                        state.copy(
                            hotFeed = state.hotFeed.copy(
                                loadState = if (hasAnyHotContent) PageLoadState.CONTENT else PageLoadState.EMPTY,
                                statuses = filtered,
                                isRefreshing = false,
                                hasMore = res.data.hasMore,
                                nextMaxId = res.data.nextMaxId,
                                errorMessage = null,
                                requiresLogin = false,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    if (_uiState.value.hotSearches.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(
                                hotFeed = state.hotFeed.copy(
                                    loadState = PageLoadState.CONTENT,
                                    isRefreshing = false,
                                    errorMessage = null,
                                ),
                            )
                        }
                    } else {
                        applyFailureToTab(HomeTab.HOT, res.error)
                    }
                }
            }
        }
    }

    fun loadMore(tab: HomeTab = _uiState.value.selectedTab) {
        val feed = when (tab) {
            HomeTab.WEIBO -> _uiState.value.weiboFeed
            HomeTab.MESSAGE -> _uiState.value.messageFeed
            HomeTab.HOT -> _uiState.value.hotFeed
        }
        if (feed.isLoadingMore || feed.isRefreshing || !feed.hasMore || feed.nextMaxId.isNullOrBlank()) return

        viewModelScope.launch {
            updateFeed(tab) { it.copy(isLoadingMore = true) }
            val res = when (tab) {
                HomeTab.WEIBO -> timelineRepository.fetchTimelinePage(
                    _uiState.value.activeAccount?.uid,
                    _uiState.value.currentGroup,
                    maxId = feed.nextMaxId,
                )
                HomeTab.MESSAGE -> timelineRepository.fetchMessages(
                    _uiState.value.messageCategory,
                    page = feed.nextMaxId.toIntOrNull() ?: 2,
                )
                HomeTab.HOT -> timelineRepository.fetchHotTimeline(maxId = feed.nextMaxId)
            }

            when (res) {
                is NetworkResult.Success -> {
                    val targetFlow = when (tab) {
                        HomeTab.WEIBO -> rawWeiboStatuses
                        HomeTab.MESSAGE -> rawMessageStatuses
                        HomeTab.HOT -> rawHotStatuses
                    }
                    val merged = (targetFlow.value + res.data.statuses).distinctBy { it.mid }
                    targetFlow.value = merged
                    updateFeed(tab) {
                        it.copy(
                            isLoadingMore = false,
                            hasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                            nextMaxId = res.data.nextMaxId,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    updateFeed(tab) { it.copy(isLoadingMore = false) }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                }
            }
        }
    }

    private fun applyFailureToTab(tab: HomeTab, error: com.folio.core.network.MappedWeiboError) {
        val currentFeed = when (tab) {
            HomeTab.WEIBO -> _uiState.value.weiboFeed
            HomeTab.MESSAGE -> _uiState.value.messageFeed
            HomeTab.HOT -> _uiState.value.hotFeed
        }
        if (currentFeed.statuses.isNotEmpty()) {
            updateFeed(tab) { it.copy(isRefreshing = false, isLoadingMore = false) }
            viewModelScope.launch { _effects.emit(TimelineUiEffect.ShowMessage(error.message)) }
        } else {
            val nextLoadState = when (error.category) {
                WeiboErrorCategory.NO_NETWORK -> PageLoadState.NO_NETWORK
                else -> PageLoadState.SERVICE_ERROR
            }
            updateFeed(tab) {
                it.copy(
                    loadState = nextLoadState,
                    isRefreshing = false,
                    isLoadingMore = false,
                    errorMessage = error.message,
                    requiresLogin = error.category == WeiboErrorCategory.SESSION_EXPIRED,
                )
            }
        }
    }

    private fun updateFeed(tab: HomeTab, transform: (TabFeedUiState) -> TabFeedUiState) {
        _uiState.update { state ->
            when (tab) {
                HomeTab.WEIBO -> state.copy(weiboFeed = transform(state.weiboFeed))
                HomeTab.MESSAGE -> state.copy(messageFeed = transform(state.messageFeed))
                HomeTab.HOT -> state.copy(hotFeed = transform(state.hotFeed))
            }
        }
    }

    // --- Interactions ---

    fun toggleLike(status: WeiboStatus) {
        if (_uiState.value.activeAccount == null) {
            openWebLogin(WebLoginMode.ADD_ACCOUNT)
            return
        }
        val target = !status.liked
        mutateStatusEverywhere(status.mid) {
            it.copy(
                liked = target,
                attitudesCount = (it.attitudesCount + if (target) 1 else -1).coerceAtLeast(0),
            )
        }
        viewModelScope.launch {
            val res = timelineRepository.toggleLike(status.mid, target)
            if (res is NetworkResult.Failure) {
                mutateStatusEverywhere(status.mid) { status }
                _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            }
        }
    }

    fun toggleFavorite(status: WeiboStatus) {
        if (_uiState.value.activeAccount == null) {
            openWebLogin(WebLoginMode.ADD_ACCOUNT)
            return
        }
        val target = !status.favorited
        mutateStatusEverywhere(status.mid) { it.copy(favorited = target) }
        viewModelScope.launch {
            val res = timelineRepository.toggleFavorite(status.mid, target)
            if (res is NetworkResult.Failure) {
                mutateStatusEverywhere(status.mid) { status }
                _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            } else {
                _effects.emit(TimelineUiEffect.ShowMessage(if (target) "已加入收藏" else "已取消收藏"))
            }
        }
    }

    fun fastRepostStatus(status: WeiboStatus) {
        if (_uiState.value.activeAccount == null) {
            openWebLogin(WebLoginMode.ADD_ACCOUNT)
            return
        }
        mutateStatusEverywhere(status.mid) { it.copy(repostsCount = it.repostsCount + 1) }
        viewModelScope.launch {
            val res = networkClient.repostStatus(status.mid, "", isFastRepost = true)
            if (res is NetworkResult.Failure) {
                mutateStatusEverywhere(status.mid) { status }
                _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            } else {
                _effects.emit(TimelineUiEffect.ShowMessage("已快转微博"))
            }
        }
    }

    private fun mutateStatusEverywhere(mid: String, transform: (WeiboStatus) -> WeiboStatus) {
        listOf(rawWeiboStatuses, rawMessageStatuses, rawHotStatuses).forEach { flow ->
            flow.update { list ->
                list.map { item -> if (item.mid == mid) transform(item) else item }
            }
        }
        _uiState.update { cur ->
            cur.copy(
                detailStack = cur.detailStack.map { item ->
                    if (item.mid == mid) transform(item) else item
                },
            )
        }
        detailControllers[mid]?.let { ctrl ->
            ctrl.syncStatus(transform(ctrl.uiState.value.status))
        }
    }

    fun copyStatusText(status: WeiboStatus) {
        viewModelScope.launch {
            _effects.emit(TimelineUiEffect.CopyText(status.textPlain))
            _effects.emit(TimelineUiEffect.ShowMessage("已复制微博正文"))
        }
    }

    fun blockUser(status: WeiboStatus) {
        viewModelScope.launch {
            blacklistDao.insert(
                BlacklistRuleEntity(
                    ruleType = BlacklistRuleType.USER.name,
                    pattern = status.user.uid,
                    label = "@${status.user.screenName}",
                ),
            )
            _effects.emit(TimelineUiEffect.ShowMessage("已本地屏蔽 @${status.user.screenName}"))
        }
    }

    fun blockSource(status: WeiboStatus) {
        if (status.source.isBlank()) return
        viewModelScope.launch {
            blacklistDao.insert(
                BlacklistRuleEntity(
                    ruleType = BlacklistRuleType.SOURCE.name,
                    pattern = status.source,
                    label = "来源: ${status.source}",
                ),
            )
            _effects.emit(TimelineUiEffect.ShowMessage("已屏蔽来源「${status.source}」"))
        }
    }

    fun addBlacklistRule(type: BlacklistRuleType, pattern: String, label: String = pattern) {
        val clean = pattern.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            blacklistDao.insert(
                BlacklistRuleEntity(
                    ruleType = type.name,
                    pattern = clean,
                    label = label.ifBlank { clean },
                ),
            )
            _effects.emit(TimelineUiEffect.ShowMessage("已添加屏蔽规则：$clean"))
        }
    }

    fun removeBlacklistRule(id: Long) {
        viewModelScope.launch { blacklistDao.deleteById(id) }
    }

    // --- Account & Web Login ---

    fun openAccountManager() = _uiState.update { it.copy(showAccountManager = true) }
    fun closeAccountManager() = _uiState.update { it.copy(showAccountManager = false) }

    fun openWebLogin(mode: WebLoginMode) {
        _uiState.update {
            it.copy(
                webLoginMode = mode,
                webLoginMessage = null,
                isVerifyingLogin = false,
            )
        }
    }

    fun closeWebLogin() {
        _uiState.update { it.copy(webLoginMode = null, webLoginMessage = null, isVerifyingLogin = false) }
    }

    fun submitWebLoginCookies(mCookie: String?, comCookie: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isVerifyingLogin = true, webLoginMessage = null) }
            when (val res = accountRepository.saveLoggedInAccount(mCookie, comCookie)) {
                is AuthSaveResult.Success -> {
                    _uiState.update {
                        it.copy(
                            webLoginMode = null,
                            webLoginMessage = null,
                            isVerifyingLogin = false,
                        )
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage("欢迎回来，${res.account.screenName}"))
                }
                is AuthSaveResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isVerifyingLogin = false,
                            webLoginMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun switchAccount(uid: String) {
        viewModelScope.launch {
            val res = accountRepository.switchAccount(uid)
            res.onSuccess {
                _effects.emit(TimelineUiEffect.ShowMessage("已切换账号：${it.screenName}"))
            }.onFailure {
                _effects.emit(TimelineUiEffect.ShowMessage("切换账号失败：${it.message}"))
            }
        }
    }

    fun removeAccount(uid: String) {
        viewModelScope.launch {
            accountRepository.removeAccount(uid)
            _effects.emit(TimelineUiEffect.ShowMessage("已移除账号"))
        }
    }

    // --- Preferences / Drawer / Sheets ---

    fun toggleNightMode() {
        val current = _uiState.value.preferences.themeMode
        val next = if (current == ThemeMode.DARK) ThemeMode.LIGHT else ThemeMode.DARK
        viewModelScope.launch { preferencesRepository.setThemeMode(next) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColorEnabled(enabled) }
    }

    fun setFabMode(mode: FabMode) {
        viewModelScope.launch { preferencesRepository.setFabMode(mode) }
    }

    fun setReselectTabRefresh(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setReselectTabRefresh(enabled) }
    }

    fun setScrollIdleLoadImage(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setScrollIdleLoadImage(enabled) }
    }

    fun setAutoHideBarsOnScroll(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoHideBarsOnScroll(enabled) }
    }

    fun setHomeBackToBackground(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHomeBackToBackground(enabled) }
    }

    fun setRecordBrowseHistory(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRecordBrowseHistory(enabled) }
    }

    fun setDetailSwipeTabsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDetailSwipeTabsEnabled(enabled) }
    }

    fun setShowFastRepost(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setShowFastRepost(enabled) }
    }

    fun setGalleryImageQuality(quality: ImageViewQuality) {
        viewModelScope.launch { preferencesRepository.setGalleryImageQuality(quality) }
    }

    fun setUnreadPollingEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUnreadPollingEnabled(enabled) }
    }

    fun setUnreadPollingIntervalMinutes(minutes: Int) {
        viewModelScope.launch { preferencesRepository.setUnreadPollingIntervalMinutes(minutes) }
    }

    fun setRecordSearchHistory(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRecordSearchHistory(enabled) }
    }

    fun setBrowserTextZoom(zoom: Int) {
        viewModelScope.launch { preferencesRepository.setBrowserTextZoom(zoom) }
    }

    fun setStatusFontSizeSp(sizeSp: Int) {
        viewModelScope.launch { preferencesRepository.setStatusFontSizeSp(sizeSp) }
    }

    fun clearUserHistory() {
        viewModelScope.launch {
            userHistoryDao.clearAll()
            _effects.emit(TimelineUiEffect.ShowMessage("已清空常看博主记录"))
        }
    }

    fun openStatusByMid(mid: String, anchorCommentId: String? = null) {
        if (mid.isBlank()) return
        viewModelScope.launch {
            when (val res = networkClient.fetchStatusDetail(mid)) {
                is NetworkResult.Success -> openStatusDetail(
                    status = res.data,
                    anchorCommentId = anchorCommentId,
                    replaceRoot = true,
                )
                is NetworkResult.Failure -> _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            }
        }
    }

    fun openSearchSheet() {
        _uiState.update { it.copy(showSearchSheet = true, searchError = null) }
    }

    fun closeSearchSheet() {
        _uiState.update { it.copy(showSearchSheet = false) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun executeSearch(keyword: String = _uiState.value.searchQuery) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        _uiState.update {
            it.copy(
                searchQuery = clean,
                searchLoading = true,
                searchError = null,
            )
        }
        viewModelScope.launch {
            when (val res = timelineRepository.searchStatuses(clean, page = 1)) {
                is NetworkResult.Success -> {
                    val filtered = BlacklistFilterEngine.filter(res.data.statuses, _uiState.value.blacklistRules)
                    _uiState.update {
                        it.copy(
                            searchLoading = false,
                            searchResults = filtered,
                            searchError = if (filtered.isEmpty()) "未找到与「$clean」相关的微博" else null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            searchLoading = false,
                            searchError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun setGroupPickerVisible(visible: Boolean) = _uiState.update { it.copy(showGroupPicker = visible) }
    fun setBlacklistSheetVisible(visible: Boolean) = _uiState.update { it.copy(showBlacklistSheet = visible) }
    fun openQuickKeywordDialog(status: WeiboStatus?) = _uiState.update { it.copy(quickKeywordTarget = status) }

    fun setHistorySheetVisible(visible: Boolean) = _uiState.update { it.copy(showHistorySheet = visible) }

    fun clearBrowseHistory() {
        viewModelScope.launch {
            statusHistoryDao.clearAll()
            _effects.emit(TimelineUiEffect.ShowMessage("已清空浏览历史"))
        }
    }

    fun openHistoryEntry(entry: StatusHistoryEntity) {
        _uiState.update { it.copy(showHistorySheet = false) }
        viewModelScope.launch {
            when (val res = networkClient.fetchStatusDetail(entry.mid)) {
                is NetworkResult.Success -> openStatusDetail(res.data, replaceRoot = true)
                is NetworkResult.Failure -> _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            }
        }
    }

    fun getOrCreateDetailController(
        status: WeiboStatus,
        openEditHistory: Boolean = false,
        anchorCommentId: String? = null,
    ): StatusDetailController {
        val existing = detailControllers[status.mid]
        if (existing != null) {
            if (openEditHistory) existing.openEditHistory()
            if (!anchorCommentId.isNullOrBlank()) existing.setAnchorCommentId(anchorCommentId)
            return existing
        }
        val controller = StatusDetailController(
            initialStatus = status,
            scope = viewModelScope,
            networkClient = networkClient,
            statusHistoryDao = statusHistoryDao,
            recordHistory = _uiState.value.preferences.recordBrowseHistory,
            onStatusMutated = { updated ->
                mutateStatusEverywhere(updated.mid) { updated }
            },
            onStatusDeleted = { deletedMid ->
                listOf(rawWeiboStatuses, rawMessageStatuses, rawHotStatuses).forEach { flow ->
                    flow.update { list -> list.filterNot { it.mid == deletedMid } }
                }
                detailControllers.remove(deletedMid)
                _uiState.update { cur ->
                    cur.copy(detailStack = cur.detailStack.filterNot { it.mid == deletedMid })
                }
            },
            onToast = ::notifyMessage,
            openEditHistoryImmediately = openEditHistory,
            initialAnchorCommentId = anchorCommentId,
        )
        detailControllers[status.mid] = controller
        if (detailControllers.size > 16) {
            val oldestKey = detailControllers.keys.firstOrNull { key ->
                _uiState.value.detailStack.none { it.mid == key }
            }
            if (oldestKey != null) detailControllers.remove(oldestKey)
        }
        return controller
    }

    fun openStatusDetail(
        status: WeiboStatus,
        openEditHistory: Boolean = false,
        anchorCommentId: String? = null,
        replaceRoot: Boolean = false,
    ) {
        getOrCreateDetailController(
            status = status,
            openEditHistory = openEditHistory,
            anchorCommentId = anchorCommentId,
        )
        _uiState.update { cur ->
            val nextStack = if (replaceRoot || cur.detailStack.isEmpty()) {
                listOf(status)
            } else if (cur.detailStack.lastOrNull()?.mid == status.mid) {
                cur.detailStack
            } else {
                cur.detailStack + status
            }
            cur.copy(detailStack = nextStack)
        }
    }

    fun popStatusDetail() {
        _uiState.update { cur ->
            if (cur.detailStack.isEmpty()) cur
            else cur.copy(detailStack = cur.detailStack.dropLast(1))
        }
    }

    fun openMedia(items: List<WeiboMediaItem>, initialIndex: Int, title: String = "") {
        if (items.isEmpty()) return
        val safeIdx = initialIndex.coerceIn(0, items.lastIndex)
        val tapped = items[safeIdx]
        if (items.size == 1 && tapped.type == WeiboMediaType.VIDEO && !tapped.videoUrl.isNullOrBlank()) {
            openVideo(tapped, title)
        } else if (items.size == 1 && tapped.type != WeiboMediaType.VIDEO && !isDirectMediaUrl(tapped.largeUrl)) {
            viewModelScope.launch {
                val resolved = networkClient.resolveInlineImageItem(tapped)
                _uiState.update { it.copy(galleryItems = listOf(resolved), galleryInitialIndex = 0) }
            }
        } else {
            _uiState.update { it.copy(galleryItems = items, galleryInitialIndex = safeIdx) }
        }
    }

    private fun isDirectMediaUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("sinaimg.cn") ||
            Regex("""\.(?:jpg|jpeg|png|webp|gif)(?:\?.*)?$""", RegexOption.IGNORE_CASE).containsMatchIn(lower)
    }

    fun closeGallery() {
        _uiState.update { it.copy(galleryItems = emptyList(), galleryInitialIndex = 0) }
    }

    fun openVideo(item: WeiboMediaItem, title: String = "") {
        val initialPlayUrl = item.videoUrl?.takeIf { it.isNotBlank() }
            ?: item.videoQualities.firstOrNull()?.url
        if (initialPlayUrl.isNullOrBlank()) {
            notifyMessage("该视频暂无可播放地址")
            return
        }
        val normalizedItem = if (item.videoUrl == initialPlayUrl) item else item.copy(videoUrl = initialPlayUrl)
        _uiState.update { it.copy(activeVideoItem = normalizedItem, activeVideoTitle = title) }
        val oid = normalizedItem.videoObjectId?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            val res = networkClient.fetchVideoPlayInfo(oid)
            if (res is NetworkResult.Success) {
                val bundle = res.data
                if (bundle.qualities.isNotEmpty() || bundle.subtitles.isNotEmpty()) {
                    _uiState.update { cur ->
                        val active = cur.activeVideoItem
                        if (active?.id != normalizedItem.id) {
                            cur
                        } else {
                            val mergedQualities = (bundle.qualities + active.videoQualities)
                                .distinctBy { it.label }
                                .distinctBy { it.url }
                            val mergedSubtitles = (bundle.subtitles + active.videoSubtitles)
                                .distinctBy { it.url }
                            cur.copy(
                                activeVideoItem = active.copy(
                                    videoQualities = mergedQualities.ifEmpty { active.videoQualities },
                                    videoSubtitles = mergedSubtitles,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun closeVideo() {
        _uiState.update { it.copy(activeVideoItem = null, activeVideoTitle = "") }
    }

    fun openArticle(status: WeiboStatus) {
        val url = status.articleUrl ?: return
        val title = status.articleTitle ?: "头条长文章"
        _uiState.update {
            it.copy(
                activeArticleTitle = title,
                activeArticleUrl = url,
                articleLoading = true,
                articleDetail = null,
                articleError = null,
            )
        }
        loadArticle(url, title)
    }

    fun retryArticle() {
        val url = _uiState.value.activeArticleUrl ?: return
        loadArticle(url, _uiState.value.activeArticleTitle)
    }

    private fun loadArticle(url: String, title: String) {
        _uiState.update { it.copy(articleLoading = true, articleError = null) }
        viewModelScope.launch {
            when (val res = networkClient.fetchLongArticle(url, title)) {
                is NetworkResult.Success -> _uiState.update {
                    it.copy(articleLoading = false, articleDetail = res.data, articleError = null)
                }
                is NetworkResult.Failure -> _uiState.update {
                    it.copy(articleLoading = false, articleError = res.error.message)
                }
            }
        }
    }

    fun closeArticle() {
        _uiState.update {
            it.copy(
                activeArticleUrl = null,
                activeArticleTitle = "",
                articleDetail = null,
                articleError = null,
                articleLoading = false,
            )
        }
    }

    fun moveTaskToBack() {
        viewModelScope.launch { _effects.emit(TimelineUiEffect.MoveTaskToBack) }
    }

    fun notifyMessage(msg: String) {
        viewModelScope.launch { _effects.emit(TimelineUiEffect.ShowMessage(msg)) }
    }
}

class TimelineViewModelFactory(
    private val accountRepository: AccountRepository,
    private val timelineRepository: TimelineRepository,
    private val preferencesRepository: FolioPreferencesRepository,
    private val blacklistDao: BlacklistDao,
    private val draftDao: DraftDao,
    private val statusHistoryDao: StatusHistoryDao,
    private val userHistoryDao: UserHistoryDao,
    private val networkClient: WeiboNetworkClient,
    private val connectivityMonitor: NetworkConnectivityMonitor,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return TimelineViewModel(
            accountRepository = accountRepository,
            timelineRepository = timelineRepository,
            preferencesRepository = preferencesRepository,
            blacklistDao = blacklistDao,
            draftDao = draftDao,
            statusHistoryDao = statusHistoryDao,
            userHistoryDao = userHistoryDao,
            networkClient = networkClient,
            connectivityMonitor = connectivityMonitor,
        ) as T
    }
}
