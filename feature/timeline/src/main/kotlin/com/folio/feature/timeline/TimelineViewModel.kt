package com.folio.feature.timeline

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.database.AccountEntity
import com.folio.core.database.BlacklistDao
import com.folio.core.database.BlacklistFilterEngine
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.BlacklistRuleType
import com.folio.core.database.CommentSortPreference
import com.folio.core.database.DraftDao
import com.folio.core.database.DrawerItemConfig
import com.folio.core.database.FabMode
import com.folio.core.database.ImageViewQuality
import com.folio.core.database.FolioPreferencesRepository
import com.folio.core.database.FolioUserPreferences
import com.folio.core.database.StatusHistoryDao
import com.folio.core.database.StatusHistoryEntity
import com.folio.core.database.ThemeMode
import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.database.UserHistoryDao
import com.folio.core.database.UserHistoryEntity
import com.folio.core.network.CommentSortMode
import com.folio.core.network.DirectMessageConversation
import com.folio.core.network.HotSearchItem
import com.folio.core.network.LocalLikeUnreadEvaluator
import com.folio.core.network.MessageCategory
import com.folio.core.network.MessageNoticeItem
import com.folio.core.network.NetworkConnectivityMonitor
import com.folio.core.network.NetworkResult
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import com.folio.core.network.UnreadCountSummary
import com.folio.core.network.WeiboArticleDetail
import com.folio.core.network.WeiboComment
import com.folio.core.network.WeiboErrorCategory
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.network.WeiboUser
import com.folio.core.network.WeiboUserProfile
import com.folio.core.ui.PageLoadState
import com.folio.feature.auth.AccountRepository
import com.folio.feature.auth.AuthSaveResult
import com.folio.feature.auth.WebLoginMode
import com.folio.feature.timeline.chat.DirectMessageListUiState
import com.folio.feature.timeline.chat.DirectMessageTabUiState
import com.folio.feature.timeline.chat.NotificationSubTab
import com.folio.feature.timeline.chat.StartChatSheetUiState
import com.folio.feature.timeline.chat.StrangerInboxUiState
import com.folio.feature.timeline.detail.StatusDetailController
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HomeTab(val index: Int, val label: String) {
    WEIBO(0, "微博"),
    MESSAGE(1, "消息"),
    HOT(2, "热门"),
}

sealed class TimelineUiEffect {
    data class ScrollToTop(
        val tabIndex: Int,
        val animate: Boolean,
        val noticeCategory: MessageCategory? = null,
        val isDmSubTab: Boolean = false,
    ) : TimelineUiEffect()
    data class RestoreScroll(val tabIndex: Int, val index: Int, val offset: Int) : TimelineUiEffect()
    data class PreserveScrollAfterPrepend(val tabIndex: Int, val prependedCount: Int) : TimelineUiEffect()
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
    val messageCategory: MessageCategory = MessageCategory.RECEIVED_COMMENT,
    val commentSubCategory: MessageCategory = MessageCategory.RECEIVED_COMMENT,
    val mentionSubCategory: MessageCategory = MessageCategory.AT_STATUS,
    val unreadSummary: UnreadCountSummary = UnreadCountSummary(),
    val hotSearches: List<HotSearchItem> = emptyList(),
    val weiboFeed: TabFeedUiState = TabFeedUiState(),
    val messageFeed: TabFeedUiState = TabFeedUiState(),
    val messageNoticeFeeds: Map<MessageCategory, MessageNoticeFeedUiState> = emptyMap(),
    val hotFeed: TabFeedUiState = TabFeedUiState(),
    val inlineReplyNotice: MessageNoticeItem? = null,
    val inlineReplyText: String = "",
    val inlineReplyAlsoRepost: Boolean = false,
    val isSubmittingInlineReply: Boolean = false,
    val blacklistRules: List<BlacklistRuleEntity> = emptyList(),
    val draftCount: Int = 0,
    val isOnline: Boolean = true,
    val isOnWifi: Boolean = true,
    val pendingNewWeiboCount: Int = 0,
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
    val activeVideoSkipOpenTransition: Boolean = false,
    val activeArticleTitle: String = "",
    val activeArticleUrl: String? = null,
    val articleLoading: Boolean = false,
    val articleDetail: WeiboArticleDetail? = null,
    val articleError: String? = null,
    val showHistorySheet: Boolean = false,
    val browseHistory: List<StatusHistoryEntity> = emptyList(),
    val userHistory: List<UserHistoryEntity> = emptyList(),
) {
    val visibleGroups: List<TimelineGroup>
        get() = groups.filterNot { it.isHidden }.ifEmpty { listOf(TimelineGroup.DEFAULT_ALL) }

    val messageNoticeFeed: MessageNoticeFeedUiState
        get() = messageNoticeFeeds[messageCategory] ?: MessageNoticeFeedUiState()
}

data class GroupEditorUiState(
    val isRefreshingGroups: Boolean = false,
    val isMutatingGroup: Boolean = false,
    val mutationError: String? = null,
    val activeDetailGid: String? = null,
    val membersLoading: Boolean = false,
    val membersLoadingMore: Boolean = false,
    val membersHasMore: Boolean = false,
    val membersNextPage: Int = 1,
    val membersError: String? = null,
    val members: List<WeiboUserProfile> = emptyList(),
    val removingMemberUids: Set<String> = emptySet(),
    val followingLoading: Boolean = false,
    val followingLoadingMore: Boolean = false,
    val followingHasMore: Boolean = false,
    val followingNextPage: Int = 1,
    val followingError: String? = null,
    val followings: List<WeiboUserProfile> = emptyList(),
    val addingMembers: Boolean = false,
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
    private val rawMessageNoticesByCategory = MutableStateFlow<Map<MessageCategory, List<MessageNoticeItem>>>(emptyMap())
    private val rawHotStatuses = MutableStateFlow<List<WeiboStatus>>(emptyList())

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _groupEditorState = MutableStateFlow(GroupEditorUiState())
    val groupEditorState: StateFlow<GroupEditorUiState> = _groupEditorState.asStateFlow()

    private val _dmState = MutableStateFlow(DirectMessageTabUiState())
    val dmState: StateFlow<DirectMessageTabUiState> = _dmState.asStateFlow()

    private val _effects = MutableSharedFlow<TimelineUiEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<TimelineUiEffect> = _effects.asSharedFlow()

    private var lastObservedAccountUid: String? = null
    private var initialRestoreCompleted = false
    private var lastUnreadRefreshAtMs: Long = 0L
    private var lastLikeProbeAtMs: Long = 0L
    private var localLikeUnreadCount: Int = 0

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
                        messageNoticeFeeds = mapOf(
                            MessageCategory.RECEIVED_COMMENT to MessageNoticeFeedUiState(
                                loadState = PageLoadState.EMPTY,
                                requiresLogin = true,
                            ),
                        ),
                        inlineReplyNotice = null,
                        inlineReplyText = "",
                        inlineReplyAlsoRepost = false,
                        isSubmittingInlineReply = false,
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
                    val preferredGid = prefs.selectedGroupForAccount(state.activeAccount?.uid)
                    val resolvedGroup = if (state.groups.any { !it.isHidden && it.gid == state.currentGroup.gid }) {
                        state.currentGroup
                    } else {
                        TimelineGroupOrderLogic.resolveActiveGroup(state.groups, preferredGid)
                    }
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
            connectivityMonitor.isOnWifi.collect { onWifi ->
                _uiState.update { it.copy(isOnWifi = onWifi) }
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
                        _dmState.value = DirectMessageTabUiState()
                        rawMessageNoticesByCategory.value = emptyMap()
                        lastLikeProbeAtMs = 0L
                        localLikeUnreadCount = 0
                        if (newUid != null) {
                            _uiState.update {
                                it.copy(
                                    messageNoticeFeeds = emptyMap(),
                                    inlineReplyNotice = null,
                                    inlineReplyText = "",
                                    inlineReplyAlsoRepost = false,
                                    isSubmittingInlineReply = false,
                                )
                            }
                            loadAccountFeedAndGroups(newUid, allowNetwork = true)
                        } else {
                            rawWeiboStatuses.value = emptyList()
                            rawMessageStatuses.value = emptyList()
                            _uiState.update {
                                it.copy(
                                    groups = listOf(TimelineGroup.DEFAULT_ALL, TimelineGroup.DEFAULT_UNREAD),
                                    currentGroup = TimelineGroup.DEFAULT_ALL,
                                    unreadSummary = UnreadCountSummary(),
                                    weiboFeed = TabFeedUiState(loadState = PageLoadState.EMPTY, requiresLogin = true),
                                    messageFeed = TabFeedUiState(loadState = PageLoadState.EMPTY, requiresLogin = true),
                                    messageNoticeFeeds = mapOf(
                                        MessageCategory.RECEIVED_COMMENT to MessageNoticeFeedUiState(
                                            loadState = PageLoadState.EMPTY,
                                            requiresLogin = true,
                                        ),
                                    ),
                                    inlineReplyNotice = null,
                                    inlineReplyText = "",
                                    inlineReplyAlsoRepost = false,
                                    isSubmittingInlineReply = false,
                                )
                            }
                        }
                    }
                }
        }
    }

    private suspend fun loadAccountFeedAndGroups(uid: String, allowNetwork: Boolean) {
        val prefs = preferencesRepository.preferences.first()
        val cachedGroups = timelineRepository.loadCachedGroups(uid)
        val preferredGid = prefs.selectedGroupForAccount(uid)
        val selectedGroup = TimelineGroupOrderLogic.resolveActiveGroup(cachedGroups, preferredGid)
        val cachedStatuses = timelineRepository.loadCachedStatuses(uid, selectedGroup.gid)
        if (cachedStatuses.isNotEmpty()) {
            rawWeiboStatuses.value = cachedStatuses
            _uiState.update {
                it.copy(
                    preferences = prefs,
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
                    preferences = prefs,
                    groups = cachedGroups,
                    currentGroup = selectedGroup,
                    weiboFeed = TabFeedUiState(loadState = PageLoadState.LOADING),
                )
            }
        }

        if (allowNetwork) {
            if (prefs.autoRefreshOnLaunch || cachedStatuses.isEmpty()) {
                refreshWeiboTab(showRefreshSpinner = cachedStatuses.isNotEmpty())
            }
            refreshUnreadCounts()
            val groupRes = timelineRepository.refreshGroups(uid)
            if (groupRes is NetworkResult.Success && groupRes.data.isNotEmpty()) {
                val previousGid = _uiState.value.currentGroup.gid
                val nextGroup = TimelineGroupOrderLogic.resolveActiveGroup(groupRes.data, previousGid)
                _uiState.update { state ->
                    state.copy(groups = groupRes.data, currentGroup = nextGroup)
                }
                if (nextGroup.gid != previousGid) {
                    preferencesRepository.setSelectedGroupId(nextGroup.gid, uid)
                    if (prefs.autoRefreshOnGroupSwitch || cachedStatuses.isEmpty()) {
                        refreshWeiboTab(showRefreshSpinner = false)
                    }
                }
            }
        }
    }

    private fun currentLocalDmUnreadCount(): Int {
        val list = _dmState.value.dmList
        return list.conversations.sumOf { it.unreadCount.coerceAtLeast(0) } +
            list.strangerFolderUnread.coerceAtLeast(0)
    }

    private fun isCurrentlyViewingLikesTab(): Boolean =
        _uiState.value.selectedTab == HomeTab.MESSAGE &&
            _dmState.value.selectedSubTab == NotificationSubTab.NOTICES &&
            _uiState.value.messageCategory == MessageCategory.LIKES

    private fun markLikesSeen(items: List<MessageNoticeItem>) {
        val topId = items.firstOrNull()?.id?.takeIf { it.isNotBlank() }
        val uid = _uiState.value.activeAccount?.uid ?: networkClient.sessionStore.snapshot.value.uid
        val hadLocalUnread = localLikeUnreadCount > 0
        localLikeUnreadCount = 0
        if (hadLocalUnread) {
            _uiState.update { state ->
                state.copy(unreadSummary = state.unreadSummary.copy(attitude = 0))
            }
        }
        if (!uid.isNullOrBlank() && topId != null) {
            viewModelScope.launch {
                preferencesRepository.setLastSeenLikeId(uid, topId)
            }
        }
    }

    private fun markFollowersSeenIfNeeded(triggerUnreadRefreshAfter: Boolean = false) {
        val hadFollowerUnread = _uiState.value.unreadSummary.follower > 0
        if (!hadFollowerUnread) return
        _uiState.update { state ->
            state.copy(unreadSummary = state.unreadSummary.copy(follower = 0))
        }
        viewModelScope.launch {
            timelineRepository.clearMessageRemindCount("follower")
            if (triggerUnreadRefreshAfter) {
                refreshUnreadCounts(allowLocalLikeProbe = true)
            }
        }
    }

    fun refreshUnreadCounts(allowLocalLikeProbe: Boolean = true) {
        if (_uiState.value.activeAccount == null && !networkClient.sessionStore.snapshot.value.loggedIn) return
        lastUnreadRefreshAtMs = System.currentTimeMillis()
        viewModelScope.launch {
            val res = timelineRepository.fetchUnreadCounts()
            if (res is NetworkResult.Success) {
                val serverSummary = res.data
                _uiState.update { state ->
                    state.copy(
                        unreadSummary = serverSummary.copy(
                            attitude = maxOf(serverSummary.attitude, localLikeUnreadCount),
                        ),
                    )
                }

                val prefs = _uiState.value.preferences
                val uid = _uiState.value.activeAccount?.uid ?: networkClient.sessionStore.snapshot.value.uid
                val likeEnabled = UnreadBadgeCategory.LIKE.key in prefs.unreadBadgeCategories
                val now = System.currentTimeMillis()
                if (
                    allowLocalLikeProbe &&
                    likeEnabled &&
                    serverSummary.attitude == 0 &&
                    !uid.isNullOrBlank() &&
                    !isCurrentlyViewingLikesTab() &&
                    (now - lastLikeProbeAtMs >= 45_000L)
                ) {
                    lastLikeProbeAtMs = now
                    val likeRes = timelineRepository.fetchMessageNotices(MessageCategory.LIKES, page = 1)
                    if (likeRes is NetworkResult.Success) {
                        val rules = _uiState.value.blacklistRules
                        val filteredLikes = likeRes.data.items.filter { item ->
                            val st = item.targetStatus
                            if (st != null) BlacklistFilterEngine.filter(listOf(st), rules).isNotEmpty() else true
                        }
                        val eval = LocalLikeUnreadEvaluator.evaluate(
                            items = filteredLikes,
                            lastSeenLikeId = prefs.lastSeenLikeIdForAccount(uid),
                        )
                        eval.baselineIdToPersist?.let { baselineId ->
                            preferencesRepository.setLastSeenLikeId(uid, baselineId)
                        }
                        localLikeUnreadCount = eval.unreadCount
                        _uiState.update { state ->
                            val mergedSummary = state.unreadSummary.copy(
                                attitude = maxOf(serverSummary.attitude, eval.unreadCount),
                            )
                            val existingLikeFeed = state.messageNoticeFeeds[MessageCategory.LIKES]
                            val shouldPrewarm = eval.unreadCount > 0 ||
                                existingLikeFeed == null ||
                                existingLikeFeed.items.isEmpty()
                            val nextFeeds = if (shouldPrewarm) {
                                rawMessageNoticesByCategory.update { it + (MessageCategory.LIKES to filteredLikes) }
                                updateCategoryFeedMap(state.messageNoticeFeeds, MessageCategory.LIKES) {
                                    it.copy(
                                        loadState = if (filteredLikes.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                                        items = filteredLikes,
                                        isRefreshing = false,
                                        hasMore = likeRes.data.hasMore,
                                        nextPage = likeRes.data.nextPage,
                                        nextMaxId = likeRes.data.nextMaxId,
                                        errorMessage = null,
                                        requiresLogin = false,
                                    )
                                }
                            } else {
                                state.messageNoticeFeeds
                            }
                            state.copy(
                                unreadSummary = mergedSummary,
                                messageNoticeFeeds = nextFeeds,
                            )
                        }
                    }
                }
            }
        }
    }

    fun refreshUnreadCountsIfStale(minIntervalMs: Long = 15_000L) {
        if (_uiState.value.activeAccount == null && !networkClient.sessionStore.snapshot.value.loggedIn) return
        if (System.currentTimeMillis() - lastUnreadRefreshAtMs < minIntervalMs) return
        refreshUnreadCounts()
    }

    private fun applyMessageCategorySelection(state: HomeUiState, category: MessageCategory): HomeUiState =
        when (category) {
            MessageCategory.RECEIVED_COMMENT,
            MessageCategory.SENT_COMMENT,
            -> state.copy(messageCategory = category, commentSubCategory = category)

            MessageCategory.AT_STATUS,
            MessageCategory.AT_COMMENT,
            -> state.copy(messageCategory = category, mentionSubCategory = category)

            else -> state.copy(messageCategory = category)
        }

    private fun enterMessageTabWithSmartLanding(forceRefreshIfCached: Boolean = false) {
        val currentState = _uiState.value
        val dest = resolveSmartNotificationDestination(
            currentSubTab = _dmState.value.selectedSubTab,
            currentCategory = currentState.messageCategory,
            unread = currentState.unreadSummary,
            localDmUnreadCount = currentLocalDmUnreadCount(),
            enabledBadgeCategories = currentState.preferences.unreadBadgeCategories,
        )
        if (dest.subTab == NotificationSubTab.DIRECT_MESSAGES) {
            _dmState.update { it.copy(selectedSubTab = NotificationSubTab.DIRECT_MESSAGES) }
            val hasCachedDm = _dmState.value.dmList.conversations.isNotEmpty()
            if (dest.hasTargetUnread) {
                viewModelScope.launch {
                    _effects.emit(TimelineUiEffect.ScrollToTop(HomeTab.MESSAGE.index, animate = true, isDmSubTab = true))
                }
                refreshDirectMessages(showRefreshSpinner = hasCachedDm)
            } else if (forceRefreshIfCached || !hasCachedDm) {
                refreshDirectMessages(showRefreshSpinner = forceRefreshIfCached && hasCachedDm)
            }
        } else {
            _dmState.update { it.copy(selectedSubTab = NotificationSubTab.NOTICES) }
            _uiState.update { applyMessageCategorySelection(it, dest.category) }
            val cachedItems = rawMessageNoticesByCategory.value[dest.category].orEmpty()
            if (dest.hasTargetUnread) {
                viewModelScope.launch {
                    _effects.emit(
                        TimelineUiEffect.ScrollToTop(
                            HomeTab.MESSAGE.index,
                            animate = true,
                            noticeCategory = dest.category,
                        ),
                    )
                }
                refreshMessageTab(showRefreshSpinner = cachedItems.isNotEmpty(), category = dest.category)
            } else if (forceRefreshIfCached || cachedItems.isEmpty()) {
                refreshMessageTab(
                    showRefreshSpinner = forceRefreshIfCached && cachedItems.isNotEmpty(),
                    category = dest.category,
                )
            } else if (dest.category == MessageCategory.LIKES) {
                markLikesSeen(cachedItems)
            } else if (dest.category == MessageCategory.NEW_FOLLOWERS) {
                markFollowersSeenIfNeeded()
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
                HomeTab.MESSAGE -> enterMessageTabWithSmartLanding(forceRefreshIfCached = true)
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
                HomeTab.MESSAGE -> enterMessageTabWithSmartLanding(forceRefreshIfCached = false)
                HomeTab.HOT -> if (rawHotStatuses.value.isEmpty()) refreshHotTab()
            }
        }
    }

    fun onTopBarDoubleTap() {
        val tab = _uiState.value.selectedTab
        viewModelScope.launch {
            _effects.emit(TimelineUiEffect.ScrollToTop(tab.index, animate = true))
        }
        if (_uiState.value.preferences.doubleTapTopBarRefresh) {
            refreshTab(tab)
        }
    }

    fun clearPendingNewWeiboCount() {
        if (_uiState.value.pendingNewWeiboCount > 0) {
            _uiState.update { it.copy(pendingNewWeiboCount = 0) }
        }
    }

    fun onTopBarTitleTap() {
        when (_uiState.value.selectedTab) {
            HomeTab.WEIBO -> _uiState.update { it.copy(showGroupPicker = true) }
            HomeTab.MESSAGE -> Unit // Category cycling removed; use 4-slot bar & sub-filter popover
            HomeTab.HOT -> Unit // Disabled on Hot tab per `01` §2.1
        }
    }

    fun selectPrimaryNotificationTab(tab: NotificationPrimaryTab) {
        val state = _uiState.value
        val target = when (tab) {
            NotificationPrimaryTab.COMMENTS -> state.commentSubCategory
            NotificationPrimaryTab.MENTIONS -> state.mentionSubCategory
            NotificationPrimaryTab.LIKES -> MessageCategory.LIKES
            NotificationPrimaryTab.FOLLOWERS -> MessageCategory.NEW_FOLLOWERS
        }
        selectMessageCategory(target)
    }

    fun selectMessageCategory(category: MessageCategory) {
        val state = _uiState.value
        _uiState.update { applyMessageCategorySelection(it, category) }
        val existingFeed = state.messageNoticeFeeds[category]
        val hasUnread = unreadCountForCategory(
            category = category,
            unread = state.unreadSummary,
            enabledBadgeCategories = state.preferences.unreadBadgeCategories,
        ) > 0
        if (hasUnread) {
            viewModelScope.launch {
                _effects.emit(
                    TimelineUiEffect.ScrollToTop(
                        HomeTab.MESSAGE.index,
                        animate = true,
                        noticeCategory = category,
                    ),
                )
            }
            refreshMessageTab(
                showRefreshSpinner = existingFeed?.items?.isNotEmpty() == true,
                category = category,
            )
            return
        }
        val shouldFetch = existingFeed == null ||
            existingFeed.loadState == PageLoadState.LOADING ||
            existingFeed.loadState == PageLoadState.SERVICE_ERROR ||
            existingFeed.loadState == PageLoadState.NO_NETWORK
        if (shouldFetch) {
            refreshMessageTab(showRefreshSpinner = false, category = category)
        } else if (category == MessageCategory.LIKES) {
            markLikesSeen(existingFeed.items)
        } else if (category == MessageCategory.NEW_FOLLOWERS) {
            markFollowersSeenIfNeeded()
        }
    }

    fun selectGroup(group: TimelineGroup) {
        val prefs = _uiState.value.preferences
        val showUnreadHint = group.type == TimelineGroupType.UNREAD && !prefs.hasShownUnreadGroupHint
        _uiState.update {
            it.copy(
                currentGroup = group,
                showGroupPicker = false,
                showUnreadGroupDialog = showUnreadHint,
                pendingNewWeiboCount = 0,
            )
        }
        viewModelScope.launch {
            val uid = _uiState.value.activeAccount?.uid
            preferencesRepository.setSelectedGroupId(group.gid, uid)
            var loadedCached = false
            if (uid != null) {
                val cached = timelineRepository.loadCachedStatuses(uid, group.gid)
                if (cached.isNotEmpty()) {
                    rawWeiboStatuses.value = cached
                    loadedCached = true
                }
            }
            if (prefs.autoRefreshOnGroupSwitch || !loadedCached) {
                refreshWeiboTab(showRefreshSpinner = rawWeiboStatuses.value.isNotEmpty())
            }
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
            HomeTab.MESSAGE -> {
                if (_dmState.value.selectedSubTab == NotificationSubTab.DIRECT_MESSAGES) {
                    refreshDirectMessages(showRefreshSpinner = true)
                } else {
                    refreshMessageTab(showRefreshSpinner = true)
                }
            }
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
        if (showRefreshSpinner) {
            refreshUnreadCountsIfStale(minIntervalMs = 10_000L)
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
            val previousFiltered = _uiState.value.weiboFeed.statuses
            val previousRaw = rawWeiboStatuses.value
            val keepPosition = _uiState.value.preferences.refreshKeepPosition && previousFiltered.isNotEmpty()
            when (val res = timelineRepository.fetchTimelinePage(account?.uid, group, maxId = null)) {
                is NetworkResult.Success -> {
                    val rules = _uiState.value.blacklistRules
                    if (keepPosition) {
                        val existingFilteredMids = previousFiltered.map { it.mid }.toSet()
                        val existingRawMids = previousRaw.map { it.mid }.toSet()
                        val incomingRawNew = res.data.statuses.filterNot { it.mid in existingRawMids }
                        val mergedRaw = (incomingRawNew + previousRaw).distinctBy { it.mid }
                        val incomingFilteredNew = BlacklistFilterEngine.filter(res.data.statuses, rules)
                            .filterNot { it.mid in existingFilteredMids }
                        val mergedFiltered = (incomingFilteredNew + previousFiltered).distinctBy { it.mid }
                        rawWeiboStatuses.value = mergedRaw
                        _uiState.update { state ->
                            state.copy(
                                pendingNewWeiboCount = incomingFilteredNew.size,
                                weiboFeed = state.weiboFeed.copy(
                                    loadState = if (mergedFiltered.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                                    statuses = mergedFiltered,
                                    isRefreshing = false,
                                    hasMore = state.weiboFeed.hasMore || res.data.hasMore,
                                    nextMaxId = state.weiboFeed.nextMaxId ?: res.data.nextMaxId,
                                    errorMessage = null,
                                    requiresLogin = false,
                                ),
                            )
                        }
                        if (incomingFilteredNew.isNotEmpty()) {
                            _effects.emit(
                                TimelineUiEffect.PreserveScrollAfterPrepend(
                                    tabIndex = HomeTab.WEIBO.index,
                                    prependedCount = incomingFilteredNew.size,
                                ),
                            )
                        }
                    } else {
                        rawWeiboStatuses.value = res.data.statuses
                        val filtered = BlacklistFilterEngine.filter(res.data.statuses, rules)
                        _uiState.update { state ->
                            state.copy(
                                pendingNewWeiboCount = 0,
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
                }
                is NetworkResult.Failure -> {
                    applyFailureToTab(HomeTab.WEIBO, res.error)
                }
            }
        }
    }

    fun refreshMessageTab(
        showRefreshSpinner: Boolean = false,
        category: MessageCategory = _uiState.value.messageCategory,
    ) {
        val requestCategory = category
        if (_uiState.value.activeAccount == null && !networkClient.sessionStore.snapshot.value.loggedIn) {
            rawMessageStatuses.value = emptyList()
            rawMessageNoticesByCategory.value = emptyMap()
            _uiState.update {
                it.copy(
                    messageFeed = TabFeedUiState(
                        loadState = PageLoadState.EMPTY,
                        requiresLogin = true,
                    ),
                    messageNoticeFeeds = updateCategoryFeedMap(it.messageNoticeFeeds, requestCategory) {
                        MessageNoticeFeedUiState(
                            loadState = PageLoadState.EMPTY,
                            requiresLogin = true,
                        )
                    },
                )
            }
            return
        }
        val remindClearType = explicitRemindClearTypeFor(requestCategory)
        val shouldClearFollowerBeforeRefresh = remindClearType == "follower" && _uiState.value.unreadSummary.follower > 0
        if (shouldClearFollowerBeforeRefresh) {
            _uiState.update { state ->
                state.copy(unreadSummary = state.unreadSummary.copy(follower = 0))
            }
        } else {
            refreshUnreadCounts()
        }
        viewModelScope.launch {
            if (shouldClearFollowerBeforeRefresh && remindClearType != null) {
                timelineRepository.clearMessageRemindCount(remindClearType)
            }
            _uiState.update { state ->
                val currentFeed = state.messageNoticeFeeds[requestCategory] ?: MessageNoticeFeedUiState()
                val hasNoticeContent = currentFeed.items.isNotEmpty()
                state.copy(
                    messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, requestCategory) {
                        it.copy(
                            isRefreshing = showRefreshSpinner && hasNoticeContent,
                            loadState = if (hasNoticeContent) PageLoadState.CONTENT else PageLoadState.LOADING,
                            errorMessage = null,
                        )
                    },
                )
            }
            when (val res = timelineRepository.fetchMessageNotices(requestCategory, page = 1)) {
                is NetworkResult.Success -> {
                    val rules = _uiState.value.blacklistRules
                    val filteredItems = res.data.items.filter { item ->
                        val st = item.targetStatus
                        if (st != null) BlacklistFilterEngine.filter(listOf(st), rules).isNotEmpty() else true
                    }
                    rawMessageNoticesByCategory.update { it + (requestCategory to filteredItems) }
                    _uiState.update { state ->
                        state.copy(
                            messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, requestCategory) {
                                it.copy(
                                    loadState = if (filteredItems.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                                    items = filteredItems,
                                    isRefreshing = false,
                                    hasMore = res.data.hasMore,
                                    nextPage = res.data.nextPage,
                                    nextMaxId = res.data.nextMaxId,
                                    errorMessage = null,
                                    requiresLogin = false,
                                )
                            },
                        )
                    }
                    if (requestCategory == MessageCategory.LIKES && isCurrentlyViewingLikesTab()) {
                        markLikesSeen(filteredItems)
                    }
                    refreshUnreadCounts(allowLocalLikeProbe = requestCategory != MessageCategory.LIKES)
                }
                is NetworkResult.Failure -> {
                    val current = _uiState.value.messageNoticeFeeds[requestCategory] ?: MessageNoticeFeedUiState()
                    if (current.items.isNotEmpty()) {
                        _uiState.update { state ->
                            state.copy(
                                messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, requestCategory) {
                                    it.copy(isRefreshing = false)
                                },
                            )
                        }
                        _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                    } else {
                        val nextLoadState = when (res.error.category) {
                            WeiboErrorCategory.NO_NETWORK -> PageLoadState.NO_NETWORK
                            else -> PageLoadState.SERVICE_ERROR
                        }
                        _uiState.update { state ->
                            state.copy(
                                messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, requestCategory) {
                                    it.copy(
                                        loadState = nextLoadState,
                                        isRefreshing = false,
                                        errorMessage = res.error.message,
                                        requiresLogin = res.error.category == WeiboErrorCategory.SESSION_EXPIRED,
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    fun loadMoreMessages(category: MessageCategory = _uiState.value.messageCategory) {
        val requestCategory = category
        val feed = _uiState.value.messageNoticeFeeds[requestCategory] ?: return
        if (feed.isLoadingMore || feed.isRefreshing || !feed.hasMore) return
        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, requestCategory) {
                        it.copy(isLoadingMore = true)
                    },
                )
            }
            when (
                val res = timelineRepository.fetchMessageNotices(
                    category = requestCategory,
                    page = feed.nextPage,
                    maxId = feed.nextMaxId,
                )
            ) {
                is NetworkResult.Success -> {
                    val rules = _uiState.value.blacklistRules
                    val filteredNew = res.data.items.filter { item ->
                        val st = item.targetStatus
                        if (st != null) BlacklistFilterEngine.filter(listOf(st), rules).isNotEmpty() else true
                    }
                    val merged = (rawMessageNoticesByCategory.value[requestCategory].orEmpty() + filteredNew).distinctBy { it.id }
                    rawMessageNoticesByCategory.update { it + (requestCategory to merged) }
                    _uiState.update { state ->
                        state.copy(
                            messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, requestCategory) {
                                it.copy(
                                    items = merged,
                                    isLoadingMore = false,
                                    hasMore = res.data.hasMore && res.data.items.isNotEmpty(),
                                    nextPage = res.data.nextPage,
                                    nextMaxId = res.data.nextMaxId,
                                )
                            },
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { state ->
                        state.copy(
                            messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, requestCategory) {
                                it.copy(isLoadingMore = false)
                            },
                        )
                    }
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
        val targetCategory = item.category
        val targetFollow = !item.isFollowing
        rawMessageNoticesByCategory.update { map ->
            val list = map[targetCategory] ?: return@update map
            map + (targetCategory to list.map { if (it.id == item.id) it.copy(isFollowing = targetFollow) else it })
        }
        _uiState.update { state ->
            state.copy(
                messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, targetCategory) { feed ->
                    feed.copy(
                        items = feed.items.map {
                            if (it.id == item.id) it.copy(isFollowing = targetFollow) else it
                        },
                    )
                },
            )
        }
        viewModelScope.launch {
            val res = networkClient.setFollowUser(item.user.uid, targetFollow)
            if (res is NetworkResult.Failure) {
                rawMessageNoticesByCategory.update { map ->
                    val list = map[targetCategory] ?: return@update map
                    map + (targetCategory to list.map { if (it.id == item.id) item else it })
                }
                _uiState.update { state ->
                    state.copy(
                        messageNoticeFeeds = updateCategoryFeedMap(state.messageNoticeFeeds, targetCategory) { feed ->
                            feed.copy(
                                items = feed.items.map {
                                    if (it.id == item.id) item else it
                                },
                            )
                        },
                    )
                }
                _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            } else {
                _effects.emit(TimelineUiEffect.ShowMessage(if (targetFollow) "已关注 @${item.user.screenName}" else "已取消关注"))
            }
        }
    }

    fun openInlineNoticeReply(item: MessageNoticeItem) {
        if (_uiState.value.activeAccount == null) {
            openWebLogin(WebLoginMode.ADD_ACCOUNT)
            return
        }
        val targetMid = item.targetStatus?.mid ?: item.targetMid
        if (targetMid.isNullOrBlank()) {
            viewModelScope.launch { _effects.emit(TimelineUiEffect.ShowMessage("暂无法定位原微博")) }
            return
        }
        _uiState.update {
            it.copy(
                inlineReplyNotice = item,
                inlineReplyText = "",
                inlineReplyAlsoRepost = false,
                isSubmittingInlineReply = false,
            )
        }
    }

    fun updateInlineNoticeReplyText(text: String) {
        _uiState.update { it.copy(inlineReplyText = text) }
    }

    fun setInlineNoticeReplyAlsoRepost(checked: Boolean) {
        _uiState.update { it.copy(inlineReplyAlsoRepost = checked) }
    }

    fun dismissInlineNoticeReply() {
        _uiState.update {
            it.copy(
                inlineReplyNotice = null,
                inlineReplyText = "",
                inlineReplyAlsoRepost = false,
                isSubmittingInlineReply = false,
            )
        }
    }

    fun submitInlineNoticeReply() {
        val state = _uiState.value
        val notice = state.inlineReplyNotice ?: return
        if (state.isSubmittingInlineReply) return
        val clean = state.inlineReplyText.trim()
        if (clean.isEmpty()) return
        val targetMid = notice.targetStatus?.mid ?: notice.targetMid.orEmpty()
        if (targetMid.isBlank()) {
            viewModelScope.launch { _effects.emit(TimelineUiEffect.ShowMessage("暂无法定位原微博")) }
            return
        }
        val alsoRepost = state.inlineReplyAlsoRepost
        val commentId = notice.anchorCommentId?.takeIf { it.isNotBlank() }

        _uiState.update { it.copy(isSubmittingInlineReply = true) }
        viewModelScope.launch {
            val replyRes = if (commentId != null) {
                networkClient.replyToComment(mid = targetMid, commentId = commentId, content = clean)
            } else {
                networkClient.postComment(mid = targetMid, content = clean)
            }
            when (replyRes) {
                is NetworkResult.Success -> {
                    var repostFailedMsg: String? = null
                    if (alsoRepost) {
                        val repostRes = networkClient.repostStatus(
                            mid = targetMid,
                            content = clean,
                            isFastRepost = false,
                        )
                        if (repostRes is NetworkResult.Failure) {
                            repostFailedMsg = repostRes.error.message
                        }
                    }
                    _uiState.update {
                        it.copy(
                            inlineReplyNotice = null,
                            inlineReplyText = "",
                            inlineReplyAlsoRepost = false,
                            isSubmittingInlineReply = false,
                        )
                    }
                    val feedback = when {
                        repostFailedMsg != null -> "已回复 @${notice.user.screenName}（转发失败：$repostFailedMsg）"
                        alsoRepost -> "已回复 @${notice.user.screenName} 并同时转发"
                        else -> "已回复 @${notice.user.screenName}"
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage(feedback))
                }
                is NetworkResult.Failure -> {
                    _uiState.update { it.copy(isSubmittingInlineReply = false) }
                    _effects.emit(TimelineUiEffect.ShowMessage(replyRes.error.message))
                }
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
        mutateStatusEverywhere(status.mid) { it.copy(repostsCount = it.repostsCount + 1, reposted = true) }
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

    private fun syncStatusFromDetail(updated: WeiboStatus) {
        listOf(rawWeiboStatuses, rawMessageStatuses, rawHotStatuses).forEach { flow ->
            flow.update { list ->
                list.map { existing ->
                    if (existing.mid != updated.mid) {
                        existing
                    } else {
                        val selfEdited = updated.editCount > existing.editCount
                        val keepFeedTruncation = !selfEdited &&
                            existing.textPlain.isNotBlank() &&
                            (existing.isLongText || updated.textPlain.length > existing.textPlain.length)
                        val existingRt = existing.retweetedStatus
                        val updatedRt = updated.retweetedStatus
                        val mergedRt = if (
                            !selfEdited &&
                            existingRt != null &&
                            updatedRt != null &&
                            existingRt.textPlain.isNotBlank() &&
                            (existingRt.isLongText || updatedRt.textPlain.length > existingRt.textPlain.length)
                        ) {
                            updatedRt.copy(
                                textPlain = existingRt.textPlain,
                                isLongText = existingRt.isLongText,
                                links = existingRt.links.ifEmpty { updatedRt.links },
                            )
                        } else {
                            updatedRt ?: existingRt
                        }
                        existing.copy(
                            textPlain = if (keepFeedTruncation) existing.textPlain else updated.textPlain,
                            isLongText = if (keepFeedTruncation) existing.isLongText else updated.isLongText,
                            links = if (keepFeedTruncation) existing.links else updated.links,
                            retweetedStatus = mergedRt,
                            liked = updated.liked,
                            favorited = updated.favorited,
                            repostsCount = updated.repostsCount,
                            commentsCount = updated.commentsCount,
                            attitudesCount = updated.attitudesCount,
                            isTop = updated.isTop,
                            visibleType = updated.visibleType,
                            editCount = updated.editCount,
                            isEdited = updated.isEdited,
                            mediaItems = existing.mediaItems.ifEmpty { updated.mediaItems },
                        )
                    }
                }
            }
        }
        _uiState.update { cur ->
            cur.copy(
                detailStack = cur.detailStack.map { item ->
                    if (item.mid == updated.mid) updated else item
                },
            )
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

    fun setDmUnreadPollingEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDmUnreadPollingEnabled(enabled) }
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

    fun openStatusByMid(
        mid: String,
        anchorCommentId: String? = null,
        anchorRootCommentId: String? = null,
        anchorRootComment: WeiboComment? = null,
    ) {
        if (mid.isBlank()) return
        viewModelScope.launch {
            when (val res = networkClient.fetchStatusDetail(mid)) {
                is NetworkResult.Success -> openStatusDetail(
                    status = res.data,
                    anchorCommentId = anchorCommentId,
                    anchorRootCommentId = anchorRootCommentId,
                    anchorRootComment = anchorRootComment,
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
        anchorRootCommentId: String? = null,
        anchorRootComment: WeiboComment? = null,
    ): StatusDetailController {
        val existing = detailControllers[status.mid]
        if (existing != null) {
            if (openEditHistory) existing.openEditHistory()
            if (!anchorCommentId.isNullOrBlank() || !anchorRootCommentId.isNullOrBlank()) {
                existing.setAnchorTarget(
                    commentId = anchorCommentId,
                    rootCommentId = anchorRootCommentId,
                    rootCommentSeed = anchorRootComment,
                )
            }
            return existing
        }
        val controller = StatusDetailController(
            initialStatus = status,
            scope = viewModelScope,
            networkClient = networkClient,
            statusHistoryDao = statusHistoryDao,
            recordHistory = _uiState.value.preferences.recordBrowseHistory,
            onStatusMutated = { updated ->
                syncStatusFromDetail(updated)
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
            initialAnchorRootCommentId = anchorRootCommentId,
            initialAnchorRootComment = anchorRootComment,
            initialCommentSortMode = if (_uiState.value.preferences.defaultCommentSort == CommentSortPreference.TIME) {
                CommentSortMode.TIME_DESC
            } else {
                CommentSortMode.HOT
            },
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
        anchorRootCommentId: String? = null,
        anchorRootComment: WeiboComment? = null,
        replaceRoot: Boolean = false,
    ) {
        getOrCreateDetailController(
            status = status,
            openEditHistory = openEditHistory,
            anchorCommentId = anchorCommentId,
            anchorRootCommentId = anchorRootCommentId,
            anchorRootComment = anchorRootComment,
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
        if (tapped.type == WeiboMediaType.VIDEO &&
            (!tapped.videoUrl.isNullOrBlank() || tapped.videoQualities.isNotEmpty())
        ) {
            openVideo(tapped, title, skipOpenTransition = false)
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

    fun openVideo(
        item: WeiboMediaItem,
        title: String = "",
        skipOpenTransition: Boolean = false,
    ): Boolean {
        val initialPlayUrl = item.videoUrl?.takeIf { it.isNotBlank() }
            ?: item.videoQualities.firstOrNull()?.url
        if (initialPlayUrl.isNullOrBlank()) {
            notifyMessage("该视频暂无可播放地址")
            return false
        }
        val normalizedItem = if (item.videoUrl == initialPlayUrl) item else item.copy(videoUrl = initialPlayUrl)
        _uiState.update {
            it.copy(
                galleryItems = emptyList(),
                galleryInitialIndex = 0,
                activeVideoItem = normalizedItem,
                activeVideoTitle = title,
                activeVideoSkipOpenTransition = skipOpenTransition,
            )
        }
        val oid = normalizedItem.videoObjectId?.takeIf { it.isNotBlank() } ?: return true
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
                                .distinctBy { it.url.substringBefore('?').lowercase() }
                                .sortedBy {
                                    when {
                                        it.language == "zh" -> 0
                                        it.language.startsWith("zh-") || it.language == "bilingual" -> 1
                                        else -> 2
                                    }
                                }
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
        return true
    }

    fun closeVideo() {
        _uiState.update {
            it.copy(
                activeVideoItem = null,
                activeVideoTitle = "",
                activeVideoSkipOpenTransition = false,
            )
        }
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

    fun refreshGroupsManually() {
        val uid = _uiState.value.activeAccount?.uid ?: return
        viewModelScope.launch {
            _groupEditorState.update { it.copy(isRefreshingGroups = true) }
            when (val res = timelineRepository.refreshGroups(uid)) {
                is NetworkResult.Success -> {
                    val previousGid = _uiState.value.currentGroup.gid
                    val resolved = TimelineGroupOrderLogic.resolveActiveGroup(res.data, previousGid)
                    _uiState.update { it.copy(groups = res.data, currentGroup = resolved) }
                    if (resolved.gid != previousGid) {
                        preferencesRepository.setSelectedGroupId(resolved.gid, uid)
                        refreshWeiboTab(showRefreshSpinner = false)
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage("已同步关注分组"))
                }
                is NetworkResult.Failure -> _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
            }
            _groupEditorState.update { it.copy(isRefreshingGroups = false) }
        }
    }

    fun moveGroupOrder(gid: String, delta: Int) {
        val uid = _uiState.value.activeAccount?.uid ?: return
        val reordered = TimelineGroupOrderLogic.moveGroup(_uiState.value.groups, gid, delta)
        if (reordered == _uiState.value.groups) return
        _uiState.update { it.copy(groups = reordered) }
        viewModelScope.launch {
            timelineRepository.saveGroupOrderAndVisibility(uid, reordered)
        }
    }

    fun commitGroupOrder(reordered: List<TimelineGroup>) {
        val uid = _uiState.value.activeAccount?.uid ?: return
        val normalized = reordered.mapIndexed { idx, group -> group.copy(sortOrder = idx) }
        _uiState.update { it.copy(groups = normalized) }
        viewModelScope.launch {
            timelineRepository.saveGroupOrderAndVisibility(uid, normalized)
        }
    }

    fun toggleGroupHidden(gid: String) {
        val uid = _uiState.value.activeAccount?.uid ?: return
        val updated = TimelineGroupOrderLogic.toggleHidden(_uiState.value.groups, gid)
        if (updated == _uiState.value.groups) return
        val previousGid = _uiState.value.currentGroup.gid
        val resolved = TimelineGroupOrderLogic.resolveActiveGroup(updated, previousGid)
        _uiState.update { it.copy(groups = updated, currentGroup = resolved) }
        viewModelScope.launch {
            timelineRepository.saveGroupOrderAndVisibility(uid, updated)
            if (resolved.gid != previousGid) {
                preferencesRepository.setSelectedGroupId(resolved.gid, uid)
                refreshWeiboTab(showRefreshSpinner = false)
            }
        }
    }

    fun clearGroupMutationError() {
        _groupEditorState.update { it.copy(mutationError = null) }
    }

    fun createFollowGroup(name: String, onComplete: (Boolean) -> Unit = {}) {
        val uid = _uiState.value.activeAccount?.uid ?: run {
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _groupEditorState.update { it.copy(isMutatingGroup = true, mutationError = null) }
            when (val res = timelineRepository.createFollowGroup(uid, name)) {
                is NetworkResult.Success -> {
                    val resolved = TimelineGroupOrderLogic.resolveActiveGroup(
                        res.data,
                        _uiState.value.currentGroup.gid,
                    )
                    _uiState.update { it.copy(groups = res.data, currentGroup = resolved) }
                    _groupEditorState.update { it.copy(isMutatingGroup = false, mutationError = null) }
                    _effects.emit(TimelineUiEffect.ShowMessage("已创建分组「${name.trim()}」"))
                    onComplete(true)
                }
                is NetworkResult.Failure -> {
                    _groupEditorState.update {
                        it.copy(isMutatingGroup = false, mutationError = res.error.message)
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                    onComplete(false)
                }
            }
        }
    }

    fun renameFollowGroup(gid: String, newName: String, onComplete: (Boolean) -> Unit = {}) {
        val uid = _uiState.value.activeAccount?.uid ?: run {
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _groupEditorState.update { it.copy(isMutatingGroup = true, mutationError = null) }
            when (val res = timelineRepository.renameFollowGroup(uid, gid, newName)) {
                is NetworkResult.Success -> {
                    val current = _uiState.value.currentGroup
                    val updatedCurrent = res.data.firstOrNull { it.gid == current.gid } ?: current
                    _uiState.update { it.copy(groups = res.data, currentGroup = updatedCurrent) }
                    _groupEditorState.update { it.copy(isMutatingGroup = false, mutationError = null) }
                    _effects.emit(TimelineUiEffect.ShowMessage("分组已重命名为「${newName.trim()}」"))
                    onComplete(true)
                }
                is NetworkResult.Failure -> {
                    _groupEditorState.update {
                        it.copy(isMutatingGroup = false, mutationError = res.error.message)
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                    onComplete(false)
                }
            }
        }
    }

    fun deleteFollowGroup(gid: String, onComplete: (Boolean) -> Unit = {}) {
        val uid = _uiState.value.activeAccount?.uid ?: run {
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _groupEditorState.update { it.copy(isMutatingGroup = true) }
            when (val res = timelineRepository.deleteFollowGroup(uid, gid)) {
                is NetworkResult.Success -> {
                    val previousGid = _uiState.value.currentGroup.gid
                    val resolved = TimelineGroupOrderLogic.resolveActiveGroup(res.data, previousGid)
                    _uiState.update { it.copy(groups = res.data, currentGroup = resolved) }
                    if (resolved.gid != previousGid) {
                        preferencesRepository.setSelectedGroupId(resolved.gid, uid)
                        refreshWeiboTab(showRefreshSpinner = false)
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage("已删除分组"))
                    onComplete(true)
                }
                is NetworkResult.Failure -> {
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                    onComplete(false)
                }
            }
            _groupEditorState.update { it.copy(isMutatingGroup = false) }
        }
    }

    fun openGroupMemberDetail(gid: String) {
        _groupEditorState.update {
            GroupEditorUiState(
                activeDetailGid = gid,
                membersLoading = true,
            )
        }
        loadGroupMembers(gid = gid, reset = true)
    }

    fun closeGroupMemberDetail() {
        _groupEditorState.update {
            it.copy(
                activeDetailGid = null,
                members = emptyList(),
                membersError = null,
                membersLoading = false,
                membersLoadingMore = false,
                followings = emptyList(),
                followingError = null,
            )
        }
    }

    fun loadGroupMembers(gid: String, reset: Boolean = false) {
        val uid = _uiState.value.activeAccount?.uid ?: return
        val editor = _groupEditorState.value
        val targetPage = if (reset) 1 else editor.membersNextPage
        if (!reset && (editor.membersLoading || editor.membersLoadingMore || !editor.membersHasMore)) return

        viewModelScope.launch {
            _groupEditorState.update {
                if (reset) {
                    it.copy(membersLoading = true, membersError = null)
                } else {
                    it.copy(membersLoadingMore = true, membersError = null)
                }
            }
            when (val res = timelineRepository.fetchGroupMembers(gid = gid, accountUid = uid, page = targetPage)) {
                is NetworkResult.Success -> {
                    _groupEditorState.update { state ->
                        val merged = if (reset) {
                            res.data.users
                        } else {
                            (state.members + res.data.users).distinctBy { it.user.uid }
                        }
                        state.copy(
                            membersLoading = false,
                            membersLoadingMore = false,
                            membersHasMore = res.data.hasMore,
                            membersNextPage = res.data.nextPage,
                            members = merged,
                            membersError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _groupEditorState.update { state ->
                        state.copy(
                            membersLoading = false,
                            membersLoadingMore = false,
                            membersError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun removeMemberFromGroup(gid: String, memberUid: String) {
        viewModelScope.launch {
            _groupEditorState.update { it.copy(removingMemberUids = it.removingMemberUids + memberUid) }
            when (val res = timelineRepository.removeMemberFromGroup(gid = gid, uid = memberUid)) {
                is NetworkResult.Success -> {
                    _groupEditorState.update { state ->
                        state.copy(
                            members = state.members.filterNot { it.user.uid == memberUid },
                            removingMemberUids = state.removingMemberUids - memberUid,
                        )
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage("已移出分组"))
                }
                is NetworkResult.Failure -> {
                    _groupEditorState.update { state ->
                        state.copy(removingMemberUids = state.removingMemberUids - memberUid)
                    }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                }
            }
        }
    }

    fun loadMyFollowings(reset: Boolean = false) {
        val uid = _uiState.value.activeAccount?.uid ?: return
        val editor = _groupEditorState.value
        val targetPage = if (reset) 1 else editor.followingNextPage
        if (!reset && (editor.followingLoading || editor.followingLoadingMore || !editor.followingHasMore)) return

        viewModelScope.launch {
            _groupEditorState.update {
                if (reset) {
                    it.copy(followingLoading = true, followingError = null)
                } else {
                    it.copy(followingLoadingMore = true, followingError = null)
                }
            }
            when (val res = timelineRepository.fetchMyFollowingPage(accountUid = uid, page = targetPage)) {
                is NetworkResult.Success -> {
                    _groupEditorState.update { state ->
                        val merged = if (reset) {
                            res.data.users
                        } else {
                            (state.followings + res.data.users).distinctBy { it.user.uid }
                        }
                        state.copy(
                            followingLoading = false,
                            followingLoadingMore = false,
                            followingHasMore = res.data.hasMore,
                            followingNextPage = res.data.nextPage,
                            followings = merged,
                            followingError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _groupEditorState.update { state ->
                        state.copy(
                            followingLoading = false,
                            followingLoadingMore = false,
                            followingError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun addMembersToGroup(gid: String, uids: List<String>, onComplete: (Boolean) -> Unit = {}) {
        val cleanUids = uids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanUids.isEmpty()) {
            onComplete(false)
            return
        }
        viewModelScope.launch {
            _groupEditorState.update { it.copy(addingMembers = true) }
            when (val res = timelineRepository.addMembersToGroup(gid = gid, uids = cleanUids)) {
                is NetworkResult.Success -> {
                    _groupEditorState.update { it.copy(addingMembers = false) }
                    _effects.emit(TimelineUiEffect.ShowMessage("已添加 ${cleanUids.size} 位成员"))
                    loadGroupMembers(gid = gid, reset = true)
                    onComplete(true)
                }
                is NetworkResult.Failure -> {
                    _groupEditorState.update { it.copy(addingMembers = false) }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                    onComplete(false)
                }
            }
        }
    }

    // --- Direct Messages (Stage 1) ---

    fun selectNotificationSubTab(tab: NotificationSubTab) {
        if (_dmState.value.selectedSubTab == tab) return
        _dmState.update { it.copy(selectedSubTab = tab) }
        val state = _uiState.value
        val enabled = state.preferences.unreadBadgeCategories
        if (tab == NotificationSubTab.DIRECT_MESSAGES) {
            val hasCachedDm = _dmState.value.dmList.conversations.isNotEmpty()
            val hasDmUnread = UnreadBadgeCategory.DM.key in enabled &&
                (state.unreadSummary.totalDmCount > 0 || currentLocalDmUnreadCount() > 0)
            if (hasDmUnread) {
                viewModelScope.launch {
                    _effects.emit(TimelineUiEffect.ScrollToTop(HomeTab.MESSAGE.index, animate = true, isDmSubTab = true))
                }
                refreshDirectMessages(showRefreshSpinner = hasCachedDm)
            } else if (!hasCachedDm) {
                refreshDirectMessages(showRefreshSpinner = false)
            }
        } else {
            val smartCategory = resolveSmartLandingCategory(
                current = state.messageCategory,
                unread = state.unreadSummary,
                enabledBadgeCategories = enabled,
            )
            _uiState.update { applyMessageCategorySelection(it, smartCategory) }
            val cachedItems = rawMessageNoticesByCategory.value[smartCategory].orEmpty()
            val hasUnread = unreadCountForCategory(smartCategory, state.unreadSummary, enabled) > 0
            if (hasUnread) {
                viewModelScope.launch {
                    _effects.emit(
                        TimelineUiEffect.ScrollToTop(
                            HomeTab.MESSAGE.index,
                            animate = true,
                            noticeCategory = smartCategory,
                        ),
                    )
                }
                refreshMessageTab(showRefreshSpinner = cachedItems.isNotEmpty(), category = smartCategory)
            } else if (cachedItems.isEmpty()) {
                refreshMessageTab(showRefreshSpinner = false, category = smartCategory)
            } else if (smartCategory == MessageCategory.LIKES) {
                markLikesSeen(cachedItems)
            } else if (smartCategory == MessageCategory.NEW_FOLLOWERS) {
                markFollowersSeenIfNeeded()
            }
        }
    }

    fun refreshDirectMessages(showRefreshSpinner: Boolean = false) {
        if (_uiState.value.activeAccount == null) {
            _dmState.update {
                it.copy(
                    dmList = DirectMessageListUiState(
                        loadState = PageLoadState.EMPTY,
                        requiresLogin = true,
                    ),
                )
            }
            return
        }
        viewModelScope.launch {
            _dmState.update { st ->
                val list = st.dmList
                st.copy(
                    dmList = list.copy(
                        loadState = if (list.conversations.isEmpty() && !list.hasStrangerFolder) {
                            PageLoadState.LOADING
                        } else {
                            PageLoadState.CONTENT
                        },
                        isRefreshing = showRefreshSpinner,
                        errorMessage = null,
                        requiresLogin = false,
                    ),
                )
            }
            when (val res = networkClient.fetchDmContacts(cursor = 0L, count = 50)) {
                is NetworkResult.Success -> {
                    val page = res.data
                    val totalUnread = page.conversations.sumOf { it.unreadCount }
                    val hasAny = page.conversations.isNotEmpty() || page.hasStrangerFolder
                    _dmState.update { st ->
                        st.copy(
                            dmList = DirectMessageListUiState(
                                loadState = if (hasAny) PageLoadState.CONTENT else PageLoadState.EMPTY,
                                conversations = page.conversations,
                                hasStrangerFolder = page.hasStrangerFolder,
                                strangerFolderUnread = page.strangerFolderUnread,
                                strangerFolderPreview = page.strangerFolderPreview,
                                strangerFolderTime = page.strangerFolderTime,
                                isRefreshing = false,
                                isLoadingMore = false,
                                hasMore = page.hasMore,
                                nextCursor = page.nextCursor,
                            ),
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            unreadSummary = state.unreadSummary.copy(
                                dm = totalUnread.coerceAtLeast(state.unreadSummary.dm),
                                dmPublic = page.strangerFolderUnread,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    val currentList = _dmState.value.dmList
                    if (currentList.conversations.isNotEmpty()) {
                        _dmState.update { st ->
                            st.copy(dmList = st.dmList.copy(isRefreshing = false))
                        }
                        _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                    } else {
                        _dmState.update { st ->
                            st.copy(
                                dmList = st.dmList.copy(
                                    loadState = if (res.error.category == WeiboErrorCategory.NO_NETWORK) {
                                        PageLoadState.NO_NETWORK
                                    } else {
                                        PageLoadState.SERVICE_ERROR
                                    },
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

    fun loadMoreDirectMessages() {
        val current = _dmState.value.dmList
        if (current.isLoadingMore || current.isRefreshing || !current.hasMore || current.nextCursor <= 0L) return
        viewModelScope.launch {
            _dmState.update { it.copy(dmList = it.dmList.copy(isLoadingMore = true)) }
            when (val res = networkClient.fetchDmContacts(cursor = current.nextCursor, count = 50)) {
                is NetworkResult.Success -> {
                    _dmState.update { st ->
                        val merged = (st.dmList.conversations + res.data.conversations).distinctBy { it.peerUid }
                        st.copy(
                            dmList = st.dmList.copy(
                                conversations = merged,
                                isLoadingMore = false,
                                hasMore = res.data.hasMore && res.data.conversations.any { c ->
                                    st.dmList.conversations.none { it.peerUid == c.peerUid }
                                },
                                nextCursor = res.data.nextCursor,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _dmState.update { it.copy(dmList = it.dmList.copy(isLoadingMore = false)) }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                }
            }
        }
    }

    fun refreshStrangerMessages(showRefreshSpinner: Boolean = false) {
        viewModelScope.launch {
            _dmState.update { st ->
                st.copy(
                    strangerInbox = st.strangerInbox.copy(
                        loadState = if (st.strangerInbox.conversations.isEmpty()) PageLoadState.LOADING else PageLoadState.CONTENT,
                        isRefreshing = showRefreshSpinner,
                        errorMessage = null,
                    ),
                )
            }
            when (val res = networkClient.fetchStrangerDmContacts(cursor = 0L, count = 50)) {
                is NetworkResult.Success -> {
                    _dmState.update { st ->
                        st.copy(
                            strangerInbox = StrangerInboxUiState(
                                loadState = if (res.data.conversations.isNotEmpty()) PageLoadState.CONTENT else PageLoadState.EMPTY,
                                conversations = res.data.conversations,
                                isRefreshing = false,
                                isLoadingMore = false,
                                hasMore = res.data.hasMore,
                                nextCursor = res.data.nextCursor,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    val existing = _dmState.value.strangerInbox.conversations
                    _dmState.update { st ->
                        st.copy(
                            strangerInbox = st.strangerInbox.copy(
                                loadState = if (existing.isNotEmpty()) PageLoadState.CONTENT else PageLoadState.SERVICE_ERROR,
                                isRefreshing = false,
                                errorMessage = res.error.message,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun loadMoreStrangerMessages() {
        val current = _dmState.value.strangerInbox
        if (current.isLoadingMore || current.isRefreshing || !current.hasMore || current.nextCursor <= 0L) return
        viewModelScope.launch {
            _dmState.update { it.copy(strangerInbox = it.strangerInbox.copy(isLoadingMore = true)) }
            when (val res = networkClient.fetchStrangerDmContacts(cursor = current.nextCursor, count = 50)) {
                is NetworkResult.Success -> {
                    _dmState.update { st ->
                        val merged = (st.strangerInbox.conversations + res.data.conversations).distinctBy { it.peerUid }
                        st.copy(
                            strangerInbox = st.strangerInbox.copy(
                                conversations = merged,
                                isLoadingMore = false,
                                hasMore = res.data.hasMore && res.data.conversations.any { c ->
                                    st.strangerInbox.conversations.none { it.peerUid == c.peerUid }
                                },
                                nextCursor = res.data.nextCursor,
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _dmState.update { it.copy(strangerInbox = it.strangerInbox.copy(isLoadingMore = false)) }
                    _effects.emit(TimelineUiEffect.ShowMessage(res.error.message))
                }
            }
        }
    }

    fun markAllDirectMessagesRead() {
        val current = _dmState.value.dmList
        val unreadPeers = current.conversations.filter { it.unreadCount > 0 }.map { it.peerUid }
        viewModelScope.launch {
            unreadPeers.forEach { uid ->
                networkClient.markDmConversationRead(peerUid = uid, isStranger = false)
            }
            if (current.strangerFolderUnread > 0) {
                networkClient.resetStrangerDmUnread()
            }
            _dmState.update { st ->
                st.copy(
                    dmList = st.dmList.copy(
                        conversations = st.dmList.conversations.map { it.copy(unreadCount = 0) },
                        strangerFolderUnread = 0,
                    ),
                )
            }
            _uiState.update { state ->
                state.copy(unreadSummary = state.unreadSummary.copy(dm = 0, dmPublic = 0))
            }
            _effects.emit(TimelineUiEffect.ShowMessage("已将私聊标为已读"))
        }
    }

    fun markAllStrangerMessagesRead() {
        viewModelScope.launch {
            networkClient.resetStrangerDmUnread()
            _dmState.update { st ->
                st.copy(
                    strangerInbox = st.strangerInbox.copy(
                        conversations = st.strangerInbox.conversations.map { it.copy(unreadCount = 0) },
                    ),
                    dmList = st.dmList.copy(strangerFolderUnread = 0),
                )
            }
            _uiState.update { state ->
                state.copy(unreadSummary = state.unreadSummary.copy(dmPublic = 0))
            }
            _effects.emit(TimelineUiEffect.ShowMessage("已清空未关注人未读红点"))
        }
    }

    fun deleteDirectMessageConversation(
        conversation: DirectMessageConversation,
        onFeedback: ((String) -> Unit)? = null,
    ) {
        val emitMsg: suspend (String) -> Unit = { msg ->
            if (onFeedback != null) onFeedback(msg) else _effects.emit(TimelineUiEffect.ShowMessage(msg))
        }
        viewModelScope.launch {
            when (val res = networkClient.deleteDmConversation(conversation.peerUid, isStranger = conversation.isStranger)) {
                is NetworkResult.Success -> {
                    _dmState.update { st ->
                        val nextDmList = st.dmList.conversations.filterNot { it.peerUid == conversation.peerUid }
                        val nextStrangerList = st.strangerInbox.conversations.filterNot { it.peerUid == conversation.peerUid }
                        st.copy(
                            dmList = st.dmList.copy(
                                conversations = nextDmList,
                                loadState = if (
                                    nextDmList.isEmpty() &&
                                    !st.dmList.hasStrangerFolder &&
                                    st.dmList.loadState == PageLoadState.CONTENT
                                ) {
                                    PageLoadState.EMPTY
                                } else {
                                    st.dmList.loadState
                                },
                            ),
                            strangerInbox = st.strangerInbox.copy(
                                conversations = nextStrangerList,
                                loadState = if (
                                    nextStrangerList.isEmpty() &&
                                    st.strangerInbox.loadState == PageLoadState.CONTENT
                                ) {
                                    PageLoadState.EMPTY
                                } else {
                                    st.strangerInbox.loadState
                                },
                            ),
                        )
                    }
                    refreshUnreadCounts()
                    emitMsg("已删除与 ${conversation.displayName} 的对话")
                }
                is NetworkResult.Failure -> {
                    emitMsg("删除对话失败：${res.error.message}")
                }
            }
        }
    }

    fun toggleBlockDirectMessageUser(
        conversation: DirectMessageConversation,
        onFeedback: ((String) -> Unit)? = null,
    ) {
        val targetBlock = !conversation.isBlocked
        val emitMsg: suspend (String) -> Unit = { msg ->
            if (onFeedback != null) onFeedback(msg) else _effects.emit(TimelineUiEffect.ShowMessage(msg))
        }
        viewModelScope.launch {
            when (val res = networkClient.setDmUserBlocked(conversation.peerUid, block = targetBlock)) {
                is NetworkResult.Success -> {
                    _dmState.update { st ->
                        st.copy(
                            dmList = st.dmList.copy(
                                conversations = st.dmList.conversations.map {
                                    if (it.peerUid == conversation.peerUid) it.copy(isBlocked = targetBlock) else it
                                },
                            ),
                            strangerInbox = st.strangerInbox.copy(
                                conversations = st.strangerInbox.conversations.map {
                                    if (it.peerUid == conversation.peerUid) it.copy(isBlocked = targetBlock) else it
                                },
                            ),
                        )
                    }
                    val tip = if (targetBlock) {
                        "已屏蔽 ${conversation.displayName} 的消息"
                    } else {
                        "已取消屏蔽 ${conversation.displayName} 的消息"
                    }
                    emitMsg(tip)
                }
                is NetworkResult.Failure -> {
                    val action = if (targetBlock) "屏蔽" else "取消屏蔽"
                    emitMsg("${action}失败：${res.error.message}")
                }
            }
        }
    }

    fun onDirectMessageUpdatedLocally(
        peerUid: String,
        lastText: String,
        epochMs: Long,
        clearedUnread: Boolean,
    ) {
        _dmState.update { st ->
            val updatedConversations = st.dmList.conversations.map { conv ->
                if (conv.peerUid == peerUid) {
                    conv.copy(
                        lastMessageText = lastText.ifBlank { conv.lastMessageText },
                        lastMessageEpochMs = if (epochMs > 0L) epochMs else conv.lastMessageEpochMs,
                        lastMessageTime = if (epochMs > 0L) WeiboTimeFormatter.formatRelativeTime(epochMs) else conv.lastMessageTime,
                        unreadCount = if (clearedUnread) 0 else conv.unreadCount,
                    )
                } else {
                    conv
                }
            }
            val updatedStranger = st.strangerInbox.conversations.map { conv ->
                if (conv.peerUid == peerUid) {
                    conv.copy(
                        lastMessageText = lastText.ifBlank { conv.lastMessageText },
                        lastMessageEpochMs = if (epochMs > 0L) epochMs else conv.lastMessageEpochMs,
                        lastMessageTime = if (epochMs > 0L) WeiboTimeFormatter.formatRelativeTime(epochMs) else conv.lastMessageTime,
                        unreadCount = if (clearedUnread) 0 else conv.unreadCount,
                    )
                } else {
                    conv
                }
            }
            st.copy(
                dmList = st.dmList.copy(conversations = updatedConversations),
                strangerInbox = st.strangerInbox.copy(conversations = updatedStranger),
            )
        }
        if (clearedUnread) {
            refreshUnreadCounts()
        }
    }

    fun openStartChatSheet() {
        _dmState.update {
            it.copy(
                showStartChatSheet = true,
                startChatState = it.startChatState.copy(query = "", remoteResults = emptyList(), errorMessage = null),
            )
        }
        val uid = _uiState.value.activeAccount?.uid ?: return
        if (_dmState.value.startChatState.followings.isEmpty()) {
            viewModelScope.launch {
                _dmState.update {
                    it.copy(startChatState = it.startChatState.copy(isLoadingFollowings = true, errorMessage = null))
                }
                when (val res = networkClient.fetchFriendsList(uid = uid, page = 1)) {
                    is NetworkResult.Success -> {
                        _dmState.update {
                            it.copy(
                                startChatState = it.startChatState.copy(
                                    isLoadingFollowings = false,
                                    followings = res.data,
                                ),
                            )
                        }
                    }
                    is NetworkResult.Failure -> {
                        _dmState.update {
                            it.copy(
                                startChatState = it.startChatState.copy(
                                    isLoadingFollowings = false,
                                    errorMessage = res.error.message,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun closeStartChatSheet() {
        _dmState.update { it.copy(showStartChatSheet = false) }
    }

    fun updateStartChatQuery(query: String) {
        _dmState.update {
            it.copy(startChatState = it.startChatState.copy(query = query, errorMessage = null))
        }
    }

    fun searchUsersForStartChat() {
        val keyword = _dmState.value.startChatState.query.trim()
        if (keyword.isBlank()) return
        viewModelScope.launch {
            _dmState.update {
                it.copy(startChatState = it.startChatState.copy(isSearchingRemote = true, errorMessage = null))
            }
            when (val res = networkClient.searchUsers(keyword = keyword, page = 1)) {
                is NetworkResult.Success -> {
                    _dmState.update {
                        it.copy(
                            startChatState = it.startChatState.copy(
                                isSearchingRemote = false,
                                remoteResults = res.data.users.map { profile -> profile.user },
                            ),
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _dmState.update {
                        it.copy(
                            startChatState = it.startChatState.copy(
                                isSearchingRemote = false,
                                errorMessage = res.error.message,
                            ),
                        )
                    }
                }
            }
        }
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
