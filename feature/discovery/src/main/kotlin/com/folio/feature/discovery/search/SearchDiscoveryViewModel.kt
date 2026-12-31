package com.folio.feature.discovery.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.database.BlacklistDao
import com.folio.core.database.BlacklistFilterEngine
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.FolioPreferencesRepository
import com.folio.core.database.FolioUserPreferences
import com.folio.core.database.HotSearchCategoryConfig
import com.folio.core.network.HotSearchCategory
import com.folio.core.network.HotSearchItem
import com.folio.core.network.NetworkResult
import com.folio.core.network.SearchTabType
import com.folio.core.network.SuperTopicItem
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUserProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchDiscoveryUiState(
    val query: String = "",
    val selectedTab: SearchTabType = SearchTabType.STATUS,
    val hasSubmitted: Boolean = false,
    val canReturnToLanding: Boolean = false,
    val searchSessionId: Long = 0L,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val hotSearches: List<HotSearchItem> = emptyList(),
    val hotSearchesLoading: Boolean = false,
    val hotSearchCategories: List<HotSearchCategoryConfig> = FolioUserPreferences.defaultHotSearchCategories(),
    val selectedHotCategory: HotSearchCategory = HotSearchCategory.REALTIME,
    val hotSearchesByCategory: Map<HotSearchCategory, List<HotSearchItem>> = emptyMap(),
    val loadingHotCategories: Set<HotSearchCategory> = emptySet(),
    val hotSearchErrors: Map<HotSearchCategory, String> = emptyMap(),
    val searchHistory: List<String> = emptyList(),
    val recordSearchHistory: Boolean = true,
    val showHotSearch: Boolean = true,
    val statusResults: List<WeiboStatus> = emptyList(),
    val statusPage: Int = 1,
    val statusHasMore: Boolean = false,
    val userResults: List<WeiboUserProfile> = emptyList(),
    val userPage: Int = 1,
    val userHasMore: Boolean = false,
    val topicResults: List<SuperTopicItem> = emptyList(),
)

internal fun visibleHotSearchCategories(
    configs: List<HotSearchCategoryConfig>,
): List<HotSearchCategory> {
    val visible = configs.mapNotNull { cfg ->
        if (cfg.enabled) HotSearchCategory.fromId(cfg.id) else null
    }
    return visible.ifEmpty { listOf(HotSearchCategory.REALTIME) }
}

internal fun resolveSelectedHotSearchCategory(
    configs: List<HotSearchCategoryConfig>,
    current: HotSearchCategory,
): HotSearchCategory {
    val visible = visibleHotSearchCategories(configs)
    return if (current in visible) current else visible.first()
}

internal fun toggleHotSearchCategoryVisibility(
    configs: List<HotSearchCategoryConfig>,
    id: String,
): List<HotSearchCategoryConfig>? {
    val target = configs.firstOrNull { it.id == id } ?: return configs
    if (target.enabled && configs.count { it.enabled } <= 1) {
        return null
    }
    return configs.map { cfg ->
        if (cfg.id == id) cfg.copy(enabled = !cfg.enabled) else cfg
    }
}

internal fun stepVisibleHotSearchCategory(
    visible: List<HotSearchCategory>,
    current: HotSearchCategory,
    delta: Int,
): HotSearchCategory? {
    val idx = visible.indexOf(current)
    val nextIdx = idx + delta
    if (idx < 0 || nextIdx !in visible.indices || delta == 0) return null
    return visible[nextIdx]
}

internal enum class SearchBackAction {
    RETURN_TO_LANDING,
    EXIT_SEARCH,
}

internal fun resolveSearchBackAction(state: SearchDiscoveryUiState): SearchBackAction =
    if (state.hasSubmitted && state.canReturnToLanding) {
        SearchBackAction.RETURN_TO_LANDING
    } else {
        SearchBackAction.EXIT_SEARCH
    }

internal fun SearchDiscoveryUiState.withSearchSubmitted(
    keyword: String,
    fromLanding: Boolean,
    resetSession: Boolean = false,
): SearchDiscoveryUiState {
    val clean = keyword.trim()
    val queryChanged = clean != query
    val startNewSession = !hasSubmitted || queryChanged || resetSession
    return copy(
        query = clean,
        hasSubmitted = true,
        canReturnToLanding = fromLanding,
        searchSessionId = if (startNewSession) searchSessionId + 1L else searchSessionId,
        isLoading = true,
        errorMessage = null,
        statusResults = if (queryChanged) emptyList() else statusResults,
        statusPage = if (queryChanged) 1 else statusPage,
        statusHasMore = if (queryChanged) false else statusHasMore,
        userResults = if (queryChanged) emptyList() else userResults,
        userPage = if (queryChanged) 1 else userPage,
        userHasMore = if (queryChanged) false else userHasMore,
        topicResults = if (queryChanged) emptyList() else topicResults,
    )
}

internal fun SearchDiscoveryUiState.clearedToLanding(): SearchDiscoveryUiState = copy(
    query = "",
    hasSubmitted = false,
    canReturnToLanding = false,
    isLoading = false,
    errorMessage = null,
    statusResults = emptyList(),
    statusPage = 1,
    statusHasMore = false,
    userResults = emptyList(),
    userPage = 1,
    userHasMore = false,
    topicResults = emptyList(),
)

class SearchDiscoveryViewModel(
    initialQuery: String,
    private val networkClient: WeiboNetworkClient,
    private val preferencesRepository: FolioPreferencesRepository,
    private val blacklistDao: BlacklistDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchDiscoveryUiState(query = initialQuery))
    val uiState: StateFlow<SearchDiscoveryUiState> = _uiState.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private var blacklistRules: List<BlacklistRuleEntity> = emptyList()
    private var searchJob: Job? = null
    private var loadMoreJob: Job? = null

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                val normalizedCategories = FolioUserPreferences.normalizeHotSearchCategories(prefs.hotSearchCategories)
                var activeCategory = HotSearchCategory.REALTIME
                var needLoadHot = false
                _uiState.update { cur ->
                    activeCategory = resolveSelectedHotSearchCategory(normalizedCategories, cur.selectedHotCategory)
                    needLoadHot = prefs.showHotSearchInSearch &&
                        !cur.hotSearchesByCategory.containsKey(activeCategory) &&
                        activeCategory !in cur.loadingHotCategories &&
                        !cur.hotSearchErrors.containsKey(activeCategory)
                    cur.copy(
                        searchHistory = prefs.searchHistory,
                        recordSearchHistory = prefs.recordSearchHistory,
                        showHotSearch = prefs.showHotSearchInSearch,
                        hotSearchCategories = normalizedCategories,
                        selectedHotCategory = activeCategory,
                        hotSearches = cur.hotSearchesByCategory[activeCategory].orEmpty(),
                        hotSearchesLoading = activeCategory in cur.loadingHotCategories,
                    )
                }
                if (needLoadHot) {
                    loadHotSearches(activeCategory)
                }
            }
        }
        viewModelScope.launch {
            blacklistDao.observeAll().collect { rules ->
                blacklistRules = rules
                _uiState.update {
                    it.copy(statusResults = BlacklistFilterEngine.filter(it.statusResults, rules))
                }
            }
        }
        if (initialQuery.isNotBlank()) {
            executeSearch(initialQuery, fromLanding = false)
        }
    }

    fun selectHotCategory(category: HotSearchCategory) {
        val current = _uiState.value
        val visible = visibleHotSearchCategories(current.hotSearchCategories)
        if (category !in visible) return
        val shouldLoad = !current.hotSearchesByCategory.containsKey(category) &&
            category !in current.loadingHotCategories
        _uiState.update { cur ->
            cur.copy(
                selectedHotCategory = category,
                hotSearches = cur.hotSearchesByCategory[category].orEmpty(),
                hotSearchesLoading = category in cur.loadingHotCategories,
            )
        }
        if (shouldLoad && current.showHotSearch) {
            loadHotSearches(category)
        }
    }

    fun loadHotSearches(
        category: HotSearchCategory = _uiState.value.selectedHotCategory,
        forceRefresh: Boolean = false,
    ) {
        val curState = _uiState.value
        if (category in curState.loadingHotCategories) return
        if (!forceRefresh && curState.hotSearchesByCategory.containsKey(category)) return

        viewModelScope.launch {
            _uiState.update { cur ->
                val nextLoading = cur.loadingHotCategories + category
                val nextErrors = cur.hotSearchErrors - category
                cur.copy(
                    loadingHotCategories = nextLoading,
                    hotSearchErrors = nextErrors,
                    hotSearchesLoading = if (cur.selectedHotCategory == category) true else cur.hotSearchesLoading,
                )
            }
            when (val res = networkClient.fetchHotSearch(category)) {
                is NetworkResult.Success -> _uiState.update { cur ->
                    val items = res.data.take(50)
                    val nextMap = cur.hotSearchesByCategory + (category to items)
                    val nextLoading = cur.loadingHotCategories - category
                    cur.copy(
                        hotSearchesByCategory = nextMap,
                        loadingHotCategories = nextLoading,
                        hotSearchErrors = cur.hotSearchErrors - category,
                        hotSearches = if (cur.selectedHotCategory == category) items else cur.hotSearches,
                        hotSearchesLoading = if (cur.selectedHotCategory == category) false else cur.hotSearchesLoading,
                    )
                }
                is NetworkResult.Failure -> _uiState.update { cur ->
                    val nextLoading = cur.loadingHotCategories - category
                    cur.copy(
                        loadingHotCategories = nextLoading,
                        hotSearchErrors = cur.hotSearchErrors + (category to res.error.message),
                        hotSearchesLoading = if (cur.selectedHotCategory == category) false else cur.hotSearchesLoading,
                    )
                }
            }
        }
    }

    fun commitHotSearchCategories(items: List<HotSearchCategoryConfig>) {
        val normalized = FolioUserPreferences.normalizeHotSearchCategories(items)
        _uiState.update { cur ->
            val active = resolveSelectedHotSearchCategory(normalized, cur.selectedHotCategory)
            cur.copy(
                hotSearchCategories = normalized,
                selectedHotCategory = active,
                hotSearches = cur.hotSearchesByCategory[active].orEmpty(),
                hotSearchesLoading = active in cur.loadingHotCategories,
            )
        }
        viewModelScope.launch {
            preferencesRepository.setHotSearchCategories(normalized)
        }
    }

    fun toggleHotSearchCategoryHidden(id: String) {
        val current = _uiState.value.hotSearchCategories
        val updated = toggleHotSearchCategoryVisibility(current, id)
        if (updated == null) {
            viewModelScope.launch {
                _toast.emit("至少保留 1 个栏目，如需全部隐藏请前往设置关闭实时热搜")
            }
            return
        }
        commitHotSearchCategories(updated)
    }

    fun resetHotSearchCategories() {
        val defaults = FolioUserPreferences.defaultHotSearchCategories()
        _uiState.update { cur ->
            cur.copy(
                hotSearchCategories = defaults,
                selectedHotCategory = HotSearchCategory.REALTIME,
                hotSearches = cur.hotSearchesByCategory[HotSearchCategory.REALTIME].orEmpty(),
                hotSearchesLoading = HotSearchCategory.REALTIME in cur.loadingHotCategories,
            )
        }
        viewModelScope.launch {
            preferencesRepository.setHotSearchCategories(defaults)
        }
        if (_uiState.value.showHotSearch && !_uiState.value.hotSearchesByCategory.containsKey(HotSearchCategory.REALTIME)) {
            loadHotSearches(HotSearchCategory.REALTIME)
        }
    }

    fun updateQuery(q: String) {
        if (q.isBlank()) {
            searchJob?.cancel()
            searchJob = null
            loadMoreJob?.cancel()
            loadMoreJob = null
            _uiState.update { it.clearedToLanding() }
        } else {
            _uiState.update { it.copy(query = q) }
        }
    }

    fun returnToLanding() {
        searchJob?.cancel()
        searchJob = null
        loadMoreJob?.cancel()
        loadMoreJob = null
        _uiState.update { it.clearedToLanding() }
    }

    fun selectTab(tab: SearchTabType) {
        _uiState.update { it.copy(selectedTab = tab) }
        val q = _uiState.value.query.trim()
        if (q.isNotBlank() && _uiState.value.hasSubmitted) {
            val needFetch = when (tab) {
                SearchTabType.STATUS -> _uiState.value.statusResults.isEmpty()
                SearchTabType.USER -> _uiState.value.userResults.isEmpty()
                SearchTabType.TOPIC -> _uiState.value.topicResults.isEmpty()
            }
            if (needFetch) executeSearch(q, resetSession = false)
        }
    }

    fun executeSearch(
        keyword: String = _uiState.value.query,
        fromLanding: Boolean = !_uiState.value.hasSubmitted || _uiState.value.canReturnToLanding,
        resetSession: Boolean = false,
    ) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        searchJob?.cancel()
        loadMoreJob?.cancel()
        loadMoreJob = null
        _uiState.update { it.withSearchSubmitted(clean, fromLanding = fromLanding, resetSession = resetSession) }
        val requestSessionId = _uiState.value.searchSessionId
        val targetTab = _uiState.value.selectedTab
        searchJob = viewModelScope.launch {
            if (_uiState.value.recordSearchHistory) {
                preferencesRepository.addSearchHistory(clean)
            }
            when (targetTab) {
                SearchTabType.STATUS -> {
                    when (val res = networkClient.searchStatuses(clean, page = 1)) {
                        is NetworkResult.Success -> {
                            val filtered = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                            _uiState.update { cur ->
                                if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                                cur.copy(
                                    isLoading = false,
                                    statusResults = filtered,
                                    statusPage = 2,
                                    statusHasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                                    errorMessage = if (filtered.isEmpty()) "未找到与「$clean」相关的微博" else null,
                                )
                            }
                        }
                        is NetworkResult.Failure -> _uiState.update { cur ->
                            if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                            cur.copy(isLoading = false, errorMessage = res.error.message)
                        }
                    }
                }
                SearchTabType.USER -> {
                    when (val res = networkClient.searchUsers(clean, page = 1)) {
                        is NetworkResult.Success -> _uiState.update { cur ->
                            if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                            cur.copy(
                                isLoading = false,
                                userResults = res.data.users,
                                userPage = 2,
                                userHasMore = res.data.hasMore,
                                errorMessage = if (res.data.users.isEmpty()) "未找到匹配「$clean」的用户" else null,
                            )
                        }
                        is NetworkResult.Failure -> _uiState.update { cur ->
                            if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                            cur.copy(isLoading = false, errorMessage = res.error.message)
                        }
                    }
                }
                SearchTabType.TOPIC -> {
                    when (val res = networkClient.searchTopicsDetailed(clean, page = 1)) {
                        is NetworkResult.Success -> _uiState.update { cur ->
                            if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                            cur.copy(
                                isLoading = false,
                                topicResults = res.data,
                                errorMessage = if (res.data.isEmpty()) "未找到匹配「$clean」的话题或超话" else null,
                            )
                        }
                        is NetworkResult.Failure -> _uiState.update { cur ->
                            if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                            cur.copy(isLoading = false, errorMessage = res.error.message)
                        }
                    }
                }
            }
        }
    }

    fun loadMoreCurrentTab() {
        val state = _uiState.value
        val clean = state.query.trim()
        if (clean.isBlank() || state.isLoading || !state.hasSubmitted) return
        if (loadMoreJob?.isActive == true) return
        val requestSessionId = state.searchSessionId
        loadMoreJob = viewModelScope.launch {
            when (state.selectedTab) {
                SearchTabType.STATUS -> {
                    if (!state.statusHasMore) return@launch
                    val res = networkClient.searchStatuses(clean, page = state.statusPage)
                    if (res is NetworkResult.Success) {
                        val filtered = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                        _uiState.update { cur ->
                            if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                            cur.copy(
                                statusResults = (cur.statusResults + filtered).distinctBy { it.mid },
                                statusPage = cur.statusPage + 1,
                                statusHasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                            )
                        }
                    }
                }
                SearchTabType.USER -> {
                    if (!state.userHasMore) return@launch
                    val res = networkClient.searchUsers(clean, page = state.userPage)
                    if (res is NetworkResult.Success) {
                        _uiState.update { cur ->
                            if (cur.searchSessionId != requestSessionId || !cur.hasSubmitted) return@update cur
                            cur.copy(
                                userResults = (cur.userResults + res.data.users).distinctBy { it.user.uid },
                                userPage = cur.userPage + 1,
                                userHasMore = res.data.hasMore,
                            )
                        }
                    }
                }
                SearchTabType.TOPIC -> Unit
            }
        }
    }

    fun toggleFollowUser(target: WeiboUserProfile) {
        val next = !target.following
        _uiState.update { cur ->
            cur.copy(
                userResults = cur.userResults.map {
                    if (it.user.uid == target.user.uid) it.copy(following = next) else it
                },
            )
        }
        viewModelScope.launch {
            val res = networkClient.setFollowUser(target.user.uid, next)
            if (res is NetworkResult.Failure) {
                _uiState.update { cur ->
                    cur.copy(
                        userResults = cur.userResults.map {
                            if (it.user.uid == target.user.uid) target else it
                        },
                    )
                }
                _toast.emit(res.error.message)
            } else {
                _toast.emit(if (next) "已关注 @${target.user.screenName}" else "已取消关注")
            }
        }
    }

    fun toggleLikeStatus(status: WeiboStatus) {
        val target = !status.liked
        _uiState.update { cur ->
            cur.copy(
                statusResults = cur.statusResults.map {
                    if (it.mid == status.mid) {
                        it.copy(liked = target, attitudesCount = (it.attitudesCount + if (target) 1 else -1).coerceAtLeast(0))
                    } else it
                },
            )
        }
        viewModelScope.launch {
            val res = networkClient.toggleLike(status.mid, target)
            if (res is NetworkResult.Failure) {
                _uiState.update { cur ->
                    cur.copy(
                        statusResults = cur.statusResults.map { if (it.mid == status.mid) status else it },
                    )
                }
                _toast.emit(res.error.message)
            }
        }
    }

    fun toggleFavoriteStatus(status: WeiboStatus) {
        val target = !status.favorited
        _uiState.update { cur ->
            cur.copy(
                statusResults = cur.statusResults.map {
                    if (it.mid == status.mid) it.copy(favorited = target) else it
                },
            )
        }
        viewModelScope.launch {
            val res = networkClient.toggleFavorite(status.mid, target)
            if (res is NetworkResult.Failure) {
                _uiState.update { cur ->
                    cur.copy(
                        statusResults = cur.statusResults.map { if (it.mid == status.mid) status else it },
                    )
                }
                _toast.emit(res.error.message)
            } else {
                _toast.emit(if (target) "已加入收藏" else "已取消收藏")
            }
        }
    }

    fun removeHistoryItem(keyword: String) {
        viewModelScope.launch { preferencesRepository.removeSearchHistory(keyword) }
    }

    fun clearHistory() {
        viewModelScope.launch { preferencesRepository.clearSearchHistory() }
    }
}

class SearchDiscoveryViewModelFactory(
    private val initialQuery: String,
    private val networkClient: WeiboNetworkClient,
    private val preferencesRepository: FolioPreferencesRepository,
    private val blacklistDao: BlacklistDao,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SearchDiscoveryViewModel(
            initialQuery = initialQuery,
            networkClient = networkClient,
            preferencesRepository = preferencesRepository,
            blacklistDao = blacklistDao,
        ) as T
    }
}
