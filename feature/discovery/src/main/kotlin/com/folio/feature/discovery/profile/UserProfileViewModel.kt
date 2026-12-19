package com.folio.feature.discovery.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.database.BlacklistDao
import com.folio.core.database.BlacklistFilterEngine
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.BlacklistRuleType
import com.folio.core.database.TimelineGroupDao
import com.folio.core.database.UserHistoryDao
import com.folio.core.database.UserHistoryEntity
import com.folio.core.network.NetworkResult
import com.folio.core.network.ProfileStatusFilter
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.network.WeiboUserProfile
import com.folio.core.ui.PageLoadState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ProfileFeedTab(val label: String) {
    ABOUT("关于"),
    STATUSES("微博"),
    ALBUM("相册"),
    FEATURED("精选"),
    VIDEO("视频"),
}

data class UserProfileUiState(
    val profile: WeiboUserProfile? = null,
    val profileLoading: Boolean = true,
    val profileError: String? = null,
    val isSelf: Boolean = false,
    val selectedTab: ProfileFeedTab = ProfileFeedTab.STATUSES,
    val statusFilter: ProfileStatusFilter = ProfileStatusFilter.ALL,
    val inProfileSearchActive: Boolean = false,
    val inProfileSearchQuery: String = "",
    val statuses: List<WeiboStatus> = emptyList(),
    val statusesState: PageLoadState = PageLoadState.LOADING,
    val statusesLoadingMore: Boolean = false,
    val statusesHasMore: Boolean = false,
    val statusesNextPage: Int = 2,
    val statusesError: String? = null,
    val albumItems: List<WeiboMediaItem> = emptyList(),
    val albumState: PageLoadState = PageLoadState.LOADING,
    val albumLoadingMore: Boolean = false,
    val albumHasMore: Boolean = false,
    val albumNextSinceId: String = "0",
    val albumError: String? = null,
    val featuredStatuses: List<WeiboStatus> = emptyList(),
    val featuredState: PageLoadState = PageLoadState.LOADING,
    val featuredLoadingMore: Boolean = false,
    val featuredHasMore: Boolean = false,
    val featuredNextPage: Int = 2,
    val featuredError: String? = null,
    val videoStatuses: List<WeiboStatus> = emptyList(),
    val videoState: PageLoadState = PageLoadState.LOADING,
    val videoLoadingMore: Boolean = false,
    val videoHasMore: Boolean = false,
    val videoNextPage: Int = 2,
    val videoError: String? = null,
    val showRelationSheet: Boolean = false,
    val relationFollowersMode: Boolean = false,
    val relationUsers: List<WeiboUserProfile> = emptyList(),
    val relationLoading: Boolean = false,
    val relationHasMore: Boolean = false,
    val relationNextPage: Int = 2,
    val relationError: String? = null,
    val showRemarkDialog: Boolean = false,
    val showEditProfileDialog: Boolean = false,
    val showGroupAssignDialog: Boolean = false,
    val availableGroups: List<TimelineGroup> = emptyList(),
)

class UserProfileViewModel(
    private val initialUid: String?,
    private val initialScreenName: String?,
    private val seedUser: WeiboUser?,
    private val currentAccountUid: String?,
    private val recordUserHistory: Boolean,
    private val networkClient: WeiboNetworkClient,
    private val blacklistDao: BlacklistDao,
    private val timelineGroupDao: TimelineGroupDao,
    private val userHistoryDao: UserHistoryDao,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        UserProfileUiState(
            profile = seedUser?.let { WeiboUserProfile(user = it, ipLocation = it.ipLocation) },
            isSelf = currentAccountUid != null && initialUid != null && currentAccountUid == initialUid,
        ),
    )
    val uiState: StateFlow<UserProfileUiState> = _uiState.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private var blacklistRules: List<BlacklistRuleEntity> = emptyList()
    private var savedListIndex: Int = 0
    private var savedListOffset: Int = 0

    fun savedScrollPosition(): Pair<Int, Int> = savedListIndex to savedListOffset

    fun saveScrollPosition(index: Int, offset: Int) {
        savedListIndex = index.coerceAtLeast(0)
        savedListOffset = offset.coerceAtLeast(0)
    }

    init {
        viewModelScope.launch {
            blacklistDao.observeAll().collect { rules ->
                blacklistRules = rules
                _uiState.update { state ->
                    state.copy(
                        statuses = BlacklistFilterEngine.filter(state.statuses, rules),
                        featuredStatuses = BlacklistFilterEngine.filter(state.featuredStatuses, rules),
                        videoStatuses = BlacklistFilterEngine.filter(state.videoStatuses, rules),
                    )
                }
            }
        }
        loadProfileAndFeed()
    }

    fun loadProfileAndFeed() {
        viewModelScope.launch {
            _uiState.update { it.copy(profileLoading = true, profileError = null) }
            when (val res = networkClient.fetchUserProfileDetail(uid = initialUid, screenName = initialScreenName)) {
                is NetworkResult.Success -> {
                    val profile = res.data
                    val self = currentAccountUid != null && currentAccountUid == profile.user.uid
                    _uiState.update {
                        it.copy(
                            profile = profile,
                            profileLoading = false,
                            profileError = null,
                            isSelf = self,
                        )
                    }
                    if (recordUserHistory) {
                        userHistoryDao.upsert(
                            UserHistoryEntity(
                                uid = profile.user.uid,
                                screenName = profile.user.screenName,
                                avatarUrl = profile.user.avatarUrl,
                                visitedAt = System.currentTimeMillis(),
                            ),
                        )
                    }
                    loadStatuses(reset = true)
                }
                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            profileLoading = false,
                            profileError = res.error.message,
                            statusesState = if (it.statuses.isEmpty()) PageLoadState.SERVICE_ERROR else it.statusesState,
                            statusesError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: ProfileFeedTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        val current = _uiState.value
        when (tab) {
            ProfileFeedTab.ABOUT -> Unit
            ProfileFeedTab.STATUSES -> if (current.statuses.isEmpty() && current.statusesState != PageLoadState.EMPTY) {
                loadStatuses(reset = true)
            }
            ProfileFeedTab.ALBUM -> if (current.albumItems.isEmpty()) {
                loadAlbum(reset = true)
            }
            ProfileFeedTab.FEATURED -> if (current.featuredStatuses.isEmpty()) {
                loadFeatured(reset = true)
            }
            ProfileFeedTab.VIDEO -> if (current.videoStatuses.isEmpty()) {
                loadVideos(reset = true)
            }
        }
    }

    fun selectStatusFilter(filter: ProfileStatusFilter) {
        if (filter == _uiState.value.statusFilter) return
        _uiState.update {
            it.copy(
                selectedTab = ProfileFeedTab.STATUSES,
                statusFilter = filter,
                statuses = emptyList(),
                statusesState = PageLoadState.LOADING,
                statusesHasMore = false,
                statusesNextPage = 2,
                statusesError = null,
            )
        }
        loadStatuses(reset = true)
    }

    fun toggleInProfileSearch(active: Boolean) {
        _uiState.update {
            it.copy(
                inProfileSearchActive = active,
                inProfileSearchQuery = if (!active) "" else it.inProfileSearchQuery,
                statuses = if (!active) emptyList() else it.statuses,
                statusesState = if (!active) PageLoadState.LOADING else it.statusesState,
            )
        }
        if (!active) {
            loadStatuses(reset = true)
        }
    }

    fun updateSearchQuery(q: String) {
        _uiState.update { it.copy(inProfileSearchQuery = q) }
    }

    fun executeInProfileSearch() {
        _uiState.update {
            it.copy(
                selectedTab = ProfileFeedTab.STATUSES,
                statuses = emptyList(),
                statusesState = PageLoadState.LOADING,
                statusesHasMore = false,
                statusesError = null,
            )
        }
        loadStatuses(reset = true)
    }

    fun loadStatuses(reset: Boolean) {
        val uid = _uiState.value.profile?.user?.uid ?: initialUid ?: return
        val state = _uiState.value
        if (!reset && (state.statusesLoadingMore || !state.statusesHasMore)) return

        val targetPage = if (reset) 1 else state.statusesNextPage
        val query = state.inProfileSearchQuery.trim()
        val filter = state.statusFilter

        viewModelScope.launch {
            _uiState.update {
                if (reset) {
                    it.copy(
                        statusesState = if (it.statuses.isEmpty()) PageLoadState.LOADING else PageLoadState.CONTENT,
                        statusesError = null,
                    )
                } else {
                    it.copy(statusesLoadingMore = true)
                }
            }
            val res = if (state.inProfileSearchActive && query.isNotBlank()) {
                networkClient.searchUserStatuses(uid = uid, keyword = query, page = targetPage)
            } else {
                networkClient.fetchUserStatuses(uid = uid, page = targetPage, filter = filter)
            }
            when (res) {
                is NetworkResult.Success -> {
                    val incoming = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                    _uiState.update { cur ->
                        val merged = if (reset) incoming else (cur.statuses + incoming).distinctBy { it.mid }
                        cur.copy(
                            statuses = merged,
                            statusesState = if (merged.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                            statusesLoadingMore = false,
                            statusesHasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                            statusesNextPage = targetPage + 1,
                            statusesError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            statusesState = if (cur.statuses.isEmpty()) PageLoadState.SERVICE_ERROR else PageLoadState.CONTENT,
                            statusesLoadingMore = false,
                            statusesError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun loadAlbum(reset: Boolean) {
        val uid = _uiState.value.profile?.user?.uid ?: initialUid ?: return
        val state = _uiState.value
        if (!reset && (state.albumLoadingMore || !state.albumHasMore)) return
        val sinceId = if (reset) "0" else state.albumNextSinceId

        viewModelScope.launch {
            _uiState.update {
                if (reset) {
                    it.copy(
                        albumState = if (it.albumItems.isEmpty()) PageLoadState.LOADING else PageLoadState.CONTENT,
                        albumError = null,
                    )
                } else {
                    it.copy(albumLoadingMore = true)
                }
            }
            when (val res = networkClient.fetchUserAlbum(uid = uid, sinceId = sinceId)) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        val statusTextByMid = cur.statuses.associate { it.mid to it.textPlain }
                        var runningMonth = if (reset) null else cur.albumItems.lastOrNull()?.timelineMonthLabel
                        val enriched = res.data.items.map { item ->
                            if (!item.timelineMonthLabel.isNullOrBlank()) {
                                runningMonth = item.timelineMonthLabel
                            }
                            val resolvedText = item.sourceText
                                ?: item.sourceMid?.let { statusTextByMid[it] }?.takeIf { it.isNotBlank() }
                            item.copy(
                                timelineMonthLabel = item.timelineMonthLabel ?: runningMonth,
                                sourceText = resolvedText,
                            )
                        }
                        val merged = if (reset) enriched else (cur.albumItems + enriched).distinctBy { it.id }
                        cur.copy(
                            albumItems = merged,
                            albumState = if (merged.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                            albumLoadingMore = false,
                            albumHasMore = res.data.hasMore && !res.data.nextSinceId.isNullOrBlank(),
                            albumNextSinceId = res.data.nextSinceId ?: "0",
                            albumError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            albumState = if (cur.albumItems.isEmpty()) PageLoadState.SERVICE_ERROR else PageLoadState.CONTENT,
                            albumLoadingMore = false,
                            albumError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun loadFeatured(reset: Boolean) {
        val uid = _uiState.value.profile?.user?.uid ?: initialUid ?: return
        val state = _uiState.value
        if (!reset && (state.featuredLoadingMore || !state.featuredHasMore)) return
        val targetPage = if (reset) 1 else state.featuredNextPage

        viewModelScope.launch {
            _uiState.update {
                if (reset) {
                    it.copy(
                        featuredState = if (it.featuredStatuses.isEmpty()) PageLoadState.LOADING else PageLoadState.CONTENT,
                        featuredError = null,
                    )
                } else {
                    it.copy(featuredLoadingMore = true)
                }
            }
            when (val res = networkClient.fetchUserFeaturedStatuses(uid = uid, page = targetPage)) {
                is NetworkResult.Success -> {
                    val incoming = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                    _uiState.update { cur ->
                        val merged = if (reset) incoming else (cur.featuredStatuses + incoming).distinctBy { it.mid }
                        cur.copy(
                            featuredStatuses = merged,
                            featuredState = if (merged.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                            featuredLoadingMore = false,
                            featuredHasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                            featuredNextPage = targetPage + 1,
                            featuredError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            featuredState = if (cur.featuredStatuses.isEmpty()) PageLoadState.SERVICE_ERROR else PageLoadState.CONTENT,
                            featuredLoadingMore = false,
                            featuredError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun loadVideos(reset: Boolean) {
        val uid = _uiState.value.profile?.user?.uid ?: initialUid ?: return
        val state = _uiState.value
        if (!reset && (state.videoLoadingMore || !state.videoHasMore)) return
        val targetPage = if (reset) 1 else state.videoNextPage

        viewModelScope.launch {
            _uiState.update {
                if (reset) {
                    it.copy(
                        videoState = if (it.videoStatuses.isEmpty()) PageLoadState.LOADING else PageLoadState.CONTENT,
                        videoError = null,
                    )
                } else {
                    it.copy(videoLoadingMore = true)
                }
            }
            when (val res = networkClient.fetchUserStatuses(uid = uid, page = targetPage, filter = ProfileStatusFilter.VIDEO)) {
                is NetworkResult.Success -> {
                    val incoming = BlacklistFilterEngine.filter(res.data.statuses, blacklistRules)
                    _uiState.update { cur ->
                        val merged = if (reset) incoming else (cur.videoStatuses + incoming).distinctBy { it.mid }
                        cur.copy(
                            videoStatuses = merged,
                            videoState = if (merged.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                            videoLoadingMore = false,
                            videoHasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                            videoNextPage = targetPage + 1,
                            videoError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            videoState = if (cur.videoStatuses.isEmpty()) PageLoadState.SERVICE_ERROR else PageLoadState.CONTENT,
                            videoLoadingMore = false,
                            videoError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun toggleFollow() {
        val profile = _uiState.value.profile ?: return
        val target = !profile.following
        _uiState.update {
            it.copy(
                profile = profile.copy(
                    following = target,
                    followersCount = (profile.followersCount + if (target) 1 else -1).coerceAtLeast(0),
                ),
            )
        }
        viewModelScope.launch {
            when (val res = networkClient.setFollowUser(profile.user.uid, target)) {
                is NetworkResult.Success -> _toast.emit(if (target) "已关注 @${profile.user.screenName}" else "已取消关注")
                is NetworkResult.Failure -> {
                    _uiState.update { it.copy(profile = profile) }
                    _toast.emit(res.error.message)
                }
            }
        }
    }

    fun openRelationSheet(followers: Boolean) {
        _uiState.update {
            it.copy(
                showRelationSheet = true,
                relationFollowersMode = followers,
                relationUsers = emptyList(),
                relationNextPage = 1,
                relationError = null,
            )
        }
        loadRelations(reset = true)
    }

    fun closeRelationSheet() {
        _uiState.update { it.copy(showRelationSheet = false) }
    }

    fun loadRelations(reset: Boolean) {
        val uid = _uiState.value.profile?.user?.uid ?: initialUid ?: return
        val state = _uiState.value
        val page = if (reset) 1 else state.relationNextPage
        viewModelScope.launch {
            _uiState.update { it.copy(relationLoading = true, relationError = null) }
            when (val res = networkClient.fetchUserRelations(uid = uid, followers = state.relationFollowersMode, page = page)) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        val merged = if (reset) res.data.users else (cur.relationUsers + res.data.users).distinctBy { it.user.uid }
                        cur.copy(
                            relationUsers = merged,
                            relationLoading = false,
                            relationHasMore = res.data.hasMore,
                            relationNextPage = res.data.nextPage,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { it.copy(relationLoading = false, relationError = res.error.message) }
                }
            }
        }
    }

    fun removeFollowerFromList(target: WeiboUserProfile) {
        viewModelScope.launch {
            when (val res = networkClient.removeFollower(target.user.uid)) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        cur.copy(relationUsers = cur.relationUsers.filterNot { it.user.uid == target.user.uid })
                    }
                    _toast.emit("已移除粉丝 @${target.user.screenName}")
                }
                is NetworkResult.Failure -> _toast.emit(res.error.message)
            }
        }
    }

    fun setRemarkDialogVisible(visible: Boolean) = _uiState.update { it.copy(showRemarkDialog = visible) }

    fun saveRemark(remark: String) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            when (val res = networkClient.updateUserRemark(profile.user.uid, remark)) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            profile = profile.copy(remark = remark.trim()),
                            showRemarkDialog = false,
                        )
                    }
                    _toast.emit("已更新备注")
                }
                is NetworkResult.Failure -> _toast.emit(res.error.message)
            }
        }
    }

    fun setEditProfileDialogVisible(visible: Boolean) = _uiState.update { it.copy(showEditProfileDialog = visible) }

    fun saveSelfProfile(screenName: String, description: String) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            when (val res = networkClient.updateSelfProfile(screenName, description)) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            profile = profile.copy(
                                user = profile.user.copy(
                                    screenName = screenName.trim().ifBlank { profile.user.screenName },
                                    description = description.trim(),
                                ),
                            ),
                            showEditProfileDialog = false,
                        )
                    }
                    _toast.emit("个人资料已更新")
                }
                is NetworkResult.Failure -> _toast.emit(res.error.message)
            }
        }
    }

    fun openGroupAssignDialog() {
        val accountUid = currentAccountUid ?: return
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            val rows = timelineGroupDao.getForAccount(accountUid)
            var customGroups = rows.mapNotNull { row ->
                val type = runCatching { TimelineGroupType.valueOf(row.groupType) }.getOrNull()
                if (type == TimelineGroupType.CUSTOM && !row.isSystem && !row.title.contains("订阅")) {
                    TimelineGroup(
                        gid = row.gid,
                        title = row.title,
                        type = type,
                        isHidden = row.isHidden,
                        isSystem = row.isSystem,
                        sortOrder = row.sortOrder,
                    )
                } else {
                    null
                }
            }
            if (customGroups.isEmpty()) {
                customGroups = (networkClient.fetchProfileCustomGroups() as? NetworkResult.Success)
                    ?.data
                    .orEmpty()
            }
            val liveGroupIds = (networkClient.fetchUserGroupIds(profile.user.uid) as? NetworkResult.Success)?.data
            _uiState.update { state ->
                val latestProfile = state.profile
                state.copy(
                    profile = if (latestProfile != null && liveGroupIds != null) {
                        latestProfile.copy(memberGroupIds = liveGroupIds)
                    } else {
                        latestProfile
                    },
                    availableGroups = customGroups,
                    showGroupAssignDialog = true,
                )
            }
        }
    }

    fun closeGroupAssignDialog() = _uiState.update { it.copy(showGroupAssignDialog = false) }

    fun saveUserGroups(selectedGids: List<String>) {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            when (
                val res = networkClient.updateUserGroupMembership(
                    uid = profile.user.uid,
                    groupIds = selectedGids,
                    originGroupIds = profile.memberGroupIds,
                )
            ) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            profile = profile.copy(memberGroupIds = selectedGids),
                            showGroupAssignDialog = false,
                        )
                    }
                    _toast.emit("已更新好友分组")
                }
                is NetworkResult.Failure -> _toast.emit(res.error.message)
            }
        }
    }

    fun toggleLocalBlacklist() {
        val profile = _uiState.value.profile ?: return
        viewModelScope.launch {
            blacklistDao.insert(
                BlacklistRuleEntity(
                    ruleType = BlacklistRuleType.USER.name,
                    pattern = profile.user.uid,
                    label = "@${profile.user.screenName}",
                ),
            )
            _toast.emit("已本地屏蔽 @${profile.user.screenName}")
        }
    }

    fun toggleWeiboAccountBlock() {
        val profile = _uiState.value.profile ?: return
        val next = !profile.blocked
        viewModelScope.launch {
            when (val res = networkClient.setWeiboUserBlocked(profile.user.uid, next)) {
                is NetworkResult.Success -> {
                    _uiState.update { it.copy(profile = profile.copy(blocked = next)) }
                    _toast.emit(if (next) "已将该用户加入微博黑名单" else "已移出微博黑名单")
                }
                is NetworkResult.Failure -> _toast.emit(res.error.message)
            }
        }
    }

    fun toggleLikeStatus(status: WeiboStatus) {
        val target = !status.liked
        mutateStatus(status.mid) {
            it.copy(liked = target, attitudesCount = (it.attitudesCount + if (target) 1 else -1).coerceAtLeast(0))
        }
        viewModelScope.launch {
            val res = networkClient.toggleLike(status.mid, target)
            if (res is NetworkResult.Failure) {
                mutateStatus(status.mid) { status }
                _toast.emit(res.error.message)
            }
        }
    }

    fun toggleFavoriteStatus(status: WeiboStatus) {
        val target = !status.favorited
        mutateStatus(status.mid) { it.copy(favorited = target) }
        viewModelScope.launch {
            val res = networkClient.toggleFavorite(status.mid, target)
            if (res is NetworkResult.Failure) {
                mutateStatus(status.mid) { status }
                _toast.emit(res.error.message)
            } else {
                _toast.emit(if (target) "已加入收藏" else "已取消收藏")
            }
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
            _toast.emit("已屏蔽来源「${status.source}」")
        }
    }

    private fun mutateStatus(mid: String, transform: (WeiboStatus) -> WeiboStatus) {
        _uiState.update { cur ->
            cur.copy(
                statuses = cur.statuses.map { if (it.mid == mid) transform(it) else it },
                featuredStatuses = cur.featuredStatuses.map { if (it.mid == mid) transform(it) else it },
                videoStatuses = cur.videoStatuses.map { if (it.mid == mid) transform(it) else it },
            )
        }
    }
}

class UserProfileViewModelFactory(
    private val initialUid: String?,
    private val initialScreenName: String?,
    private val seedUser: WeiboUser?,
    private val currentAccountUid: String?,
    private val recordUserHistory: Boolean,
    private val networkClient: WeiboNetworkClient,
    private val blacklistDao: BlacklistDao,
    private val timelineGroupDao: TimelineGroupDao,
    private val userHistoryDao: UserHistoryDao,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return UserProfileViewModel(
            initialUid = initialUid,
            initialScreenName = initialScreenName,
            seedUser = seedUser,
            currentAccountUid = currentAccountUid,
            recordUserHistory = recordUserHistory,
            networkClient = networkClient,
            blacklistDao = blacklistDao,
            timelineGroupDao = timelineGroupDao,
            userHistoryDao = userHistoryDao,
        ) as T
    }
}
