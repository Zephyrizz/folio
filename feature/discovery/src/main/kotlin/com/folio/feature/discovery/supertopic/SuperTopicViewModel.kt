package com.folio.feature.discovery.supertopic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.database.BlacklistDao
import com.folio.core.database.BlacklistFilterEngine
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.network.NetworkResult
import com.folio.core.network.SuperTopicDetail
import com.folio.core.network.SuperTopicItem
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.ui.PageLoadState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SuperTopicListUiState(
    val loadState: PageLoadState = PageLoadState.LOADING,
    val topics: List<SuperTopicItem> = emptyList(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)

class SuperTopicListViewModel(
    private val networkClient: WeiboNetworkClient,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SuperTopicListUiState())
    val uiState: StateFlow<SuperTopicListUiState> = _uiState.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = it.topics.isNotEmpty(),
                    loadState = if (it.topics.isNotEmpty()) PageLoadState.CONTENT else PageLoadState.LOADING,
                    errorMessage = null,
                )
            }
            when (val res = networkClient.fetchFollowedSuperTopics(page = 1)) {
                is NetworkResult.Success -> _uiState.update {
                    it.copy(
                        topics = res.data,
                        isRefreshing = false,
                        loadState = if (res.data.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                    )
                }
                is NetworkResult.Failure -> _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        loadState = if (it.topics.isEmpty()) PageLoadState.SERVICE_ERROR else PageLoadState.CONTENT,
                        errorMessage = res.error.message,
                    )
                }
            }
        }
    }

    fun checkIn(item: SuperTopicItem) {
        viewModelScope.launch {
            when (val res = networkClient.checkInSuperTopic(item.containerId)) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        cur.copy(
                            topics = cur.topics.map {
                                if (it.containerId == item.containerId) it.copy(checkedIn = true) else it
                            },
                        )
                    }
                    _toast.emit(res.data)
                }
                is NetworkResult.Failure -> _toast.emit(res.error.message)
            }
        }
    }
}

class SuperTopicListViewModelFactory(
    private val networkClient: WeiboNetworkClient,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SuperTopicListViewModel(networkClient = networkClient) as T
    }
}

data class SuperTopicDetailUiState(
    val containerId: String,
    val title: String,
    val detail: SuperTopicDetail? = null,
    val essenceOnly: Boolean = false,
    val loadState: PageLoadState = PageLoadState.LOADING,
    val statuses: List<WeiboStatus> = emptyList(),
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val nextPage: Int = 2,
    val errorMessage: String? = null,
    val checkingIn: Boolean = false,
)

class SuperTopicDetailViewModel(
    private val containerId: String,
    initialTitle: String,
    private val networkClient: WeiboNetworkClient,
    private val blacklistDao: BlacklistDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SuperTopicDetailUiState(
            containerId = containerId,
            title = initialTitle.ifBlank { "超级话题" },
        ),
    )
    val uiState: StateFlow<SuperTopicDetailUiState> = _uiState.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private var blacklistRules: List<BlacklistRuleEntity> = emptyList()

    init {
        viewModelScope.launch {
            blacklistDao.observeAll().collect { rules ->
                blacklistRules = rules
                _uiState.update {
                    it.copy(statuses = BlacklistFilterEngine.filter(it.statuses, rules))
                }
            }
        }
        loadFeed(reset = true)
    }

    fun setEssenceOnly(essenceOnly: Boolean) {
        if (_uiState.value.essenceOnly == essenceOnly) return
        _uiState.update { it.copy(essenceOnly = essenceOnly) }
        loadFeed(reset = true)
    }

    fun loadFeed(reset: Boolean) {
        val state = _uiState.value
        if (!reset && (state.isLoadingMore || !state.hasMore)) return
        val targetPage = if (reset) 1 else state.nextPage

        viewModelScope.launch {
            _uiState.update {
                if (reset) {
                    it.copy(
                        isRefreshing = it.statuses.isNotEmpty(),
                        loadState = if (it.statuses.isNotEmpty()) PageLoadState.CONTENT else PageLoadState.LOADING,
                        errorMessage = null,
                    )
                } else {
                    it.copy(isLoadingMore = true)
                }
            }
            when (val res = networkClient.fetchSuperTopicPage(containerId, page = targetPage, essenceOnly = state.essenceOnly)) {
                is NetworkResult.Success -> {
                    val filtered = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                    _uiState.update { cur ->
                        val merged = if (reset) filtered else (cur.statuses + filtered).distinctBy { it.mid }
                        val resolvedDetail = res.data.detail ?: cur.detail
                        cur.copy(
                            title = resolvedDetail?.item?.title?.takeIf { it.isNotBlank() } ?: cur.title,
                            detail = resolvedDetail,
                            statuses = merged,
                            loadState = if (merged.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                            isRefreshing = false,
                            isLoadingMore = false,
                            hasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                            nextPage = res.data.nextPage,
                            errorMessage = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            isRefreshing = false,
                            isLoadingMore = false,
                            loadState = if (cur.statuses.isEmpty()) PageLoadState.SERVICE_ERROR else PageLoadState.CONTENT,
                            errorMessage = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun checkIn() {
        val state = _uiState.value
        if (state.checkingIn) return
        viewModelScope.launch {
            _uiState.update { it.copy(checkingIn = true) }
            val scheme = state.detail?.checkInButtonScheme
            when (val res = networkClient.checkInSuperTopic(containerId, buttonScheme = scheme)) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        val d = cur.detail
                        cur.copy(
                            checkingIn = false,
                            detail = d?.copy(item = d.item.copy(checkedIn = true)),
                        )
                    }
                    _toast.emit(res.data)
                }
                is NetworkResult.Failure -> {
                    _uiState.update { it.copy(checkingIn = false) }
                    _toast.emit(res.error.message)
                }
            }
        }
    }

    fun toggleLikeStatus(status: WeiboStatus) {
        val target = !status.liked
        _uiState.update { cur ->
            cur.copy(
                statuses = cur.statuses.map {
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
                    cur.copy(statuses = cur.statuses.map { if (it.mid == status.mid) status else it })
                }
                _toast.emit(res.error.message)
            }
        }
    }

    fun toggleFavoriteStatus(status: WeiboStatus) {
        val target = !status.favorited
        _uiState.update { cur ->
            cur.copy(
                statuses = cur.statuses.map { if (it.mid == status.mid) it.copy(favorited = target) else it },
            )
        }
        viewModelScope.launch {
            val res = networkClient.toggleFavorite(status.mid, target)
            if (res is NetworkResult.Failure) {
                _uiState.update { cur ->
                    cur.copy(statuses = cur.statuses.map { if (it.mid == status.mid) status else it })
                }
                _toast.emit(res.error.message)
            } else {
                _toast.emit(if (target) "已加入收藏" else "已取消收藏")
            }
        }
    }
}

class SuperTopicDetailViewModelFactory(
    private val containerId: String,
    private val initialTitle: String,
    private val networkClient: WeiboNetworkClient,
    private val blacklistDao: BlacklistDao,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SuperTopicDetailViewModel(
            containerId = containerId,
            initialTitle = initialTitle,
            networkClient = networkClient,
            blacklistDao = blacklistDao,
        ) as T
    }
}
