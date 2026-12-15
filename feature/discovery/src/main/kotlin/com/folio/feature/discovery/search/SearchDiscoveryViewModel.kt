package com.folio.feature.discovery.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.database.BlacklistDao
import com.folio.core.database.BlacklistFilterEngine
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.FolioPreferencesRepository
import com.folio.core.network.HotSearchItem
import com.folio.core.network.NetworkResult
import com.folio.core.network.SearchTabType
import com.folio.core.network.SuperTopicItem
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUserProfile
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
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val hotSearches: List<HotSearchItem> = emptyList(),
    val hotSearchesLoading: Boolean = false,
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

    init {
        viewModelScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                val needLoadHot = prefs.showHotSearchInSearch &&
                    _uiState.value.hotSearches.isEmpty() &&
                    !_uiState.value.hotSearchesLoading
                _uiState.update {
                    it.copy(
                        searchHistory = prefs.searchHistory,
                        recordSearchHistory = prefs.recordSearchHistory,
                        showHotSearch = prefs.showHotSearchInSearch,
                    )
                }
                if (needLoadHot) {
                    loadHotSearches()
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
            executeSearch(initialQuery)
        }
    }

    fun loadHotSearches() {
        viewModelScope.launch {
            _uiState.update { it.copy(hotSearchesLoading = true) }
            when (val res = networkClient.fetchHotSearch()) {
                is NetworkResult.Success -> _uiState.update {
                    it.copy(hotSearches = res.data.take(50), hotSearchesLoading = false)
                }
                is NetworkResult.Failure -> _uiState.update { it.copy(hotSearchesLoading = false) }
            }
        }
    }

    fun updateQuery(q: String) {
        _uiState.update {
            it.copy(
                query = q,
                hasSubmitted = if (q.isBlank()) false else it.hasSubmitted,
            )
        }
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
            if (needFetch) executeSearch(q)
        }
    }

    fun executeSearch(keyword: String = _uiState.value.query) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        _uiState.update {
            it.copy(
                query = clean,
                hasSubmitted = true,
                isLoading = true,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            if (_uiState.value.recordSearchHistory) {
                preferencesRepository.addSearchHistory(clean)
            }
            when (_uiState.value.selectedTab) {
                SearchTabType.STATUS -> {
                    when (val res = networkClient.searchStatuses(clean, page = 1)) {
                        is NetworkResult.Success -> {
                            val filtered = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    statusResults = filtered,
                                    statusPage = 2,
                                    statusHasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                                    errorMessage = if (filtered.isEmpty()) "未找到与「$clean」相关的微博" else null,
                                )
                            }
                        }
                        is NetworkResult.Failure -> _uiState.update {
                            it.copy(isLoading = false, errorMessage = res.error.message)
                        }
                    }
                }
                SearchTabType.USER -> {
                    when (val res = networkClient.searchUsers(clean, page = 1)) {
                        is NetworkResult.Success -> _uiState.update {
                            it.copy(
                                isLoading = false,
                                userResults = res.data.users,
                                userPage = 2,
                                userHasMore = res.data.hasMore,
                                errorMessage = if (res.data.users.isEmpty()) "未找到匹配「$clean」的用户" else null,
                            )
                        }
                        is NetworkResult.Failure -> _uiState.update {
                            it.copy(isLoading = false, errorMessage = res.error.message)
                        }
                    }
                }
                SearchTabType.TOPIC -> {
                    when (val res = networkClient.searchTopicsDetailed(clean, page = 1)) {
                        is NetworkResult.Success -> _uiState.update {
                            it.copy(
                                isLoading = false,
                                topicResults = res.data,
                                errorMessage = if (res.data.isEmpty()) "未找到匹配「$clean」的话题或超话" else null,
                            )
                        }
                        is NetworkResult.Failure -> _uiState.update {
                            it.copy(isLoading = false, errorMessage = res.error.message)
                        }
                    }
                }
            }
        }
    }

    fun loadMoreCurrentTab() {
        val state = _uiState.value
        val clean = state.query.trim()
        if (clean.isBlank() || state.isLoading) return
        viewModelScope.launch {
            when (state.selectedTab) {
                SearchTabType.STATUS -> {
                    if (!state.statusHasMore) return@launch
                    val res = networkClient.searchStatuses(clean, page = state.statusPage)
                    if (res is NetworkResult.Success) {
                        val filtered = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                        _uiState.update { cur ->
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
