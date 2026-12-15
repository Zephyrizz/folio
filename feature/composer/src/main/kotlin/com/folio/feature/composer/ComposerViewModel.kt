package com.folio.feature.composer

import android.content.Context
import android.net.Uri
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.database.AccountEntity
import com.folio.core.database.DraftDao
import com.folio.core.database.DraftEntity
import com.folio.core.database.FolioPreferencesRepository
import com.folio.core.database.TimelineGroupDao
import com.folio.core.database.UserHistoryDao
import com.folio.core.network.HotSearchItem
import com.folio.core.network.NetworkResult
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import com.folio.core.network.WeiboEmojiCacheManager
import com.folio.core.network.WeiboEmojiCategory
import com.folio.core.network.WeiboEmojiRegistry
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboTopicItem
import com.folio.core.network.WeiboUser
import com.folio.feature.auth.AccountRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class ComposerUiEffect {
    data class ShowMessage(val text: String) : ComposerUiEffect()
    data class Finished(val message: String?) : ComposerUiEffect()
}

data class ComposerUiState(
    val composerType: ComposerType = ComposerType.ORIGINAL,
    val draftId: Long? = null,
    val wasExistingDraft: Boolean = false,
    val accounts: List<AccountEntity> = emptyList(),
    val selectedAccountUid: String = "",
    val textFieldValue: TextFieldValue = TextFieldValue(""),
    val mediaItems: List<ComposerMediaItem> = emptyList(),
    val visibility: VisibilityOption = VisibilityOption.PUBLIC,
    val visibilityGroupId: String? = null,
    val visibilityGroupTitle: String? = null,
    val customGroups: List<TimelineGroup> = emptyList(),
    val tailText: String = "",
    val defaultTailText: String = "",
    val articleUrl: String? = null,
    val scheduledAt: Long? = null,
    val targetMid: String? = null,
    val targetCommentId: String? = null,
    val targetAuthorName: String? = null,
    val targetSnippet: String? = null,
    val repostCommentMode: Int = 0,
    val showEmojiPanel: Boolean = false,
    val emojiCategories: List<WeiboEmojiCategory> = WeiboEmojiRegistry.categories(),
    val emojiSyncing: Boolean = false,
    val emojiCachedCount: Int = 0,
    val emojiTotalCount: Int = 0,
    val showMentionSheet: Boolean = false,
    val friendsLoading: Boolean = false,
    val friendsList: List<WeiboUser> = emptyList(),
    val friendsError: String? = null,
    val showTopicSheet: Boolean = false,
    val topicQuery: String = "",
    val topicSearchLoading: Boolean = false,
    val topicSearchResults: List<WeiboTopicItem> = emptyList(),
    val topicSearchError: String? = null,
    val hotSearches: List<HotSearchItem> = emptyList(),
    val showVisibilitySheet: Boolean = false,
    val showScheduleDialog: Boolean = false,
    val showTailDialog: Boolean = false,
    val showArticleDialog: Boolean = false,
    val showDiscardDialog: Boolean = false,
    val editingMediaItem: ComposerMediaItem? = null,
    val isImportingMedia: Boolean = false,
    val isSubmitting: Boolean = false,
    val isDirty: Boolean = false,
) {
    val selectedAccount: AccountEntity?
        get() = accounts.firstOrNull { it.uid == selectedAccountUid } ?: accounts.firstOrNull()

    val hasVideo: Boolean
        get() = mediaItems.any { it.type == ComposerMediaType.VIDEO }

    val maxMediaLimit: Int
        get() = if (composerType == ComposerType.ORIGINAL && !hasVideo) ComposerLogic.MAX_MEDIA_COUNT else 1
}

class ComposerViewModel(
    private val appContext: Context,
    private val accountRepository: AccountRepository,
    private val draftDao: DraftDao,
    private val timelineGroupDao: TimelineGroupDao,
    private val userHistoryDao: UserHistoryDao,
    private val preferencesRepository: FolioPreferencesRepository,
    private val networkClient: WeiboNetworkClient,
    initialRequest: ComposerLaunchRequest,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ComposerUiState())
    val uiState: StateFlow<ComposerUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<ComposerUiEffect>(extraBufferCapacity = 16)
    val effects: SharedFlow<ComposerUiEffect> = _effects.asSharedFlow()

    private var autoSaveJob: Job? = null
    private var groupsJob: Job? = null
    private var topicSearchJob: Job? = null
    private var emojiSyncJob: Job? = null

    init {
        viewModelScope.launch {
            accountRepository.accounts.collect { list ->
                _uiState.update { state ->
                    val resolvedUid = state.selectedAccountUid
                        .takeIf { uid -> uid.isNotBlank() && list.any { it.uid == uid } }
                        ?: list.firstOrNull { it.isActive }?.uid
                        ?: list.firstOrNull()?.uid.orEmpty()
                    state.copy(accounts = list, selectedAccountUid = resolvedUid)
                }
            }
        }
        loadInitialRequest(initialRequest)
    }

    private fun loadInitialRequest(request: ComposerLaunchRequest) {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val accountsList = accountRepository.accounts.first()
            val activeUid = accountsList.firstOrNull { it.isActive }?.uid ?: accountsList.firstOrNull()?.uid.orEmpty()

            if (request.draftId != null) {
                val existing = draftDao.getById(request.draftId)
                if (existing != null) {
                    val cType = existing.toComposerType()
                    val loadedUid = existing.accountUid.ifBlank { activeUid }
                    _uiState.update {
                        it.copy(
                            composerType = cType,
                            draftId = existing.id,
                            wasExistingDraft = true,
                            accounts = accountsList,
                            selectedAccountUid = loadedUid,
                            textFieldValue = TextFieldValue(
                                text = existing.content,
                                selection = TextRange(existing.content.length),
                            ),
                            mediaItems = ComposerLogic.parseMediaItems(existing.mediaUrisJson),
                            visibility = VisibilityOption.fromCode(existing.visibility),
                            visibilityGroupId = existing.visibilityGroupId,
                            visibilityGroupTitle = existing.visibilityGroupTitle,
                            tailText = existing.tailText,
                            defaultTailText = prefs.defaultPublishTail,
                            articleUrl = existing.articleUrl,
                            scheduledAt = existing.scheduledAt,
                            targetMid = existing.targetMid,
                            targetCommentId = existing.targetCommentId,
                            targetAuthorName = existing.targetAuthorName,
                            targetSnippet = existing.targetSnippet,
                            repostCommentMode = existing.repostCommentMode,
                            isDirty = false,
                        )
                    }
                    observeGroupsForAccount(loadedUid)
                    return@launch
                }
            }

            val defaultTail = if (request.type == ComposerType.ORIGINAL) prefs.defaultPublishTail else ""
            val maxLimit = if (request.type == ComposerType.ORIGINAL) ComposerLogic.MAX_MEDIA_COUNT else 1
            val initialMerge = ComposerLogic.mergeSelectedMedia(
                current = emptyList(),
                incoming = request.initialMedia,
                maxImageCount = maxLimit,
            )
            if (initialMerge.rejected.isNotEmpty()) {
                ComposerMediaStorage.cleanupDraftFiles(initialMerge.rejected)
            }
            _uiState.update {
                it.copy(
                    composerType = request.type,
                    draftId = null,
                    wasExistingDraft = false,
                    accounts = accountsList,
                    selectedAccountUid = activeUid,
                    textFieldValue = TextFieldValue(
                        text = request.initialText,
                        selection = TextRange(request.initialText.length),
                    ),
                    mediaItems = initialMerge.accepted,
                    tailText = defaultTail,
                    defaultTailText = prefs.defaultPublishTail,
                    targetMid = request.targetMid,
                    targetCommentId = request.targetCommentId,
                    targetAuthorName = request.targetAuthorName,
                    targetSnippet = request.targetSnippet,
                    articleUrl = request.articleUrl,
                    isDirty = request.initialText.isNotBlank() || initialMerge.accepted.isNotEmpty(),
                )
            }
            initialMerge.warningMessage?.let { msg ->
                _effects.tryEmit(ComposerUiEffect.ShowMessage(msg))
            }
            observeGroupsForAccount(activeUid)
        }
    }

    private fun observeGroupsForAccount(uid: String) {
        groupsJob?.cancel()
        if (uid.isBlank()) return
        groupsJob = viewModelScope.launch {
            timelineGroupDao.observeForAccount(uid).collect { entities ->
                val mapped = entities.map {
                    TimelineGroup(
                        gid = it.gid,
                        title = it.title,
                        type = runCatching { TimelineGroupType.valueOf(it.groupType) }
                            .getOrDefault(TimelineGroupType.CUSTOM),
                    )
                }
                _uiState.update { it.copy(customGroups = mapped) }
            }
        }
    }

    fun selectAccount(uid: String) {
        _uiState.update {
            it.copy(
                selectedAccountUid = uid,
                visibility = if (it.visibility == VisibilityOption.GROUP) VisibilityOption.PUBLIC else it.visibility,
                visibilityGroupId = if (it.visibility == VisibilityOption.GROUP) null else it.visibilityGroupId,
                visibilityGroupTitle = if (it.visibility == VisibilityOption.GROUP) null else it.visibilityGroupTitle,
                friendsList = emptyList(),
            )
        }
        observeGroupsForAccount(uid)
        scheduleAutoSave()
    }

    fun updateText(value: TextFieldValue) {
        _uiState.update { it.copy(textFieldValue = value, isDirty = true) }
        scheduleAutoSave()
    }

    fun insertTokenAtCursor(token: String) {
        _uiState.update { state ->
            val current = state.textFieldValue
            val text = current.text
            val start = current.selection.start.coerceIn(0, text.length)
            val end = current.selection.end.coerceIn(0, text.length)
            val minIdx = minOf(start, end)
            val maxIdx = maxOf(start, end)
            val updated = buildString {
                append(text.substring(0, minIdx))
                append(token)
                append(text.substring(maxIdx))
            }
            val newCursor = minIdx + token.length
            state.copy(
                textFieldValue = TextFieldValue(updated, TextRange(newCursor)),
                isDirty = true,
            )
        }
        scheduleAutoSave()
    }

    fun toggleEmojiPanel() {
        val nextVisible = !_uiState.value.showEmojiPanel
        _uiState.update { it.copy(showEmojiPanel = nextVisible) }
        if (nextVisible) {
            ensureFullEmojisSynced(forceRefresh = false)
        }
    }

    fun closeEmojiPanel() {
        _uiState.update { it.copy(showEmojiPanel = false) }
    }

    fun ensureFullEmojisSynced(forceRefresh: Boolean = false) {
        if (emojiSyncJob?.isActive == true && !forceRefresh) return
        emojiSyncJob?.cancel()
        emojiSyncJob = viewModelScope.launch {
            _uiState.update { it.copy(emojiSyncing = true) }
            val uid = _uiState.value.selectedAccountUid
            val creds = accountRepository.loadCredentialsForAccount(uid)
            val client = if (creds != null) networkClient.newIsolatedClient(creds) else networkClient
            val categories = WeiboEmojiCacheManager.syncAndDownloadAll(
                context = appContext,
                networkClient = client,
                forceRefreshCatalog = forceRefresh,
                onProgress = { cached, total ->
                    _uiState.update {
                        it.copy(
                            emojiCategories = WeiboEmojiRegistry.categories(),
                            emojiCachedCount = cached,
                            emojiTotalCount = total,
                        )
                    }
                },
            )
            val allEntries = categories.flatMap { it.items }.distinctBy { it.url }
            val finalCached = WeiboEmojiCacheManager.countCachedIcons(appContext, allEntries)
            _uiState.update {
                it.copy(
                    emojiCategories = categories,
                    emojiSyncing = false,
                    emojiCachedCount = finalCached,
                    emojiTotalCount = allEntries.size,
                )
            }
        }
    }

    fun openMentionSheet() {
        _uiState.update { it.copy(showMentionSheet = true, showEmojiPanel = false) }
        if (_uiState.value.friendsList.isEmpty()) {
            loadFriends()
        }
    }

    fun closeMentionSheet() {
        _uiState.update { it.copy(showMentionSheet = false) }
    }

    private fun loadFriends() {
        viewModelScope.launch {
            _uiState.update { it.copy(friendsLoading = true, friendsError = null) }
            val historyUsers = userHistoryDao.observeRecent().first().map {
                WeiboUser(
                    uid = it.uid,
                    screenName = it.screenName,
                    avatarUrl = it.avatarUrl,
                )
            }
            val uid = _uiState.value.selectedAccountUid
            val creds = accountRepository.loadCredentialsForAccount(uid)
            val remoteUsers = if (creds != null && uid.isNotBlank()) {
                val client = networkClient.newIsolatedClient(creds)
                val p1 = (client.fetchFriendsList(uid, page = 1) as? NetworkResult.Success)?.data.orEmpty()
                val p2 = if (p1.size >= 15) {
                    (client.fetchFriendsList(uid, page = 2) as? NetworkResult.Success)?.data.orEmpty()
                } else {
                    emptyList()
                }
                p1 + p2
            } else {
                emptyList()
            }
            val merged = (remoteUsers + historyUsers).distinctBy { it.uid }
            _uiState.update {
                it.copy(
                    friendsLoading = false,
                    friendsList = merged,
                    friendsError = if (merged.isEmpty()) "暂未拉取到关注列表，可在上方输入框直接键入昵称" else null,
                )
            }
        }
    }

    fun openTopicSheet() {
        _uiState.update { it.copy(showTopicSheet = true, showEmojiPanel = false) }
        if (_uiState.value.hotSearches.isEmpty()) {
            viewModelScope.launch {
                val res = networkClient.fetchHotSearch()
                if (res is NetworkResult.Success) {
                    _uiState.update { it.copy(hotSearches = res.data) }
                }
            }
        }
    }

    fun closeTopicSheet() {
        _uiState.update { it.copy(showTopicSheet = false) }
    }

    fun updateTopicQuery(query: String) {
        _uiState.update { it.copy(topicQuery = query, topicSearchError = null) }
        val clean = query.trim().trim('#')
        topicSearchJob?.cancel()
        if (clean.isBlank()) {
            _uiState.update { it.copy(topicSearchLoading = false, topicSearchResults = emptyList(), topicSearchError = null) }
            return
        }
        topicSearchJob = viewModelScope.launch {
            delay(350L)
            performTopicSearch(clean)
        }
    }

    fun searchTopicsNow() {
        val clean = _uiState.value.topicQuery.trim().trim('#')
        topicSearchJob?.cancel()
        if (clean.isBlank()) {
            _uiState.update { it.copy(topicSearchLoading = false, topicSearchResults = emptyList(), topicSearchError = null) }
            return
        }
        topicSearchJob = viewModelScope.launch {
            performTopicSearch(clean)
        }
    }

    private suspend fun performTopicSearch(cleanKeyword: String) {
        _uiState.update { it.copy(topicSearchLoading = true, topicSearchError = null) }
        val uid = _uiState.value.selectedAccountUid
        val creds = accountRepository.loadCredentialsForAccount(uid)
        val client = if (creds != null) networkClient.newIsolatedClient(creds) else networkClient
        when (val res = client.searchTopics(cleanKeyword)) {
            is NetworkResult.Success -> {
                _uiState.update {
                    it.copy(
                        topicSearchLoading = false,
                        topicSearchResults = res.data,
                        topicSearchError = if (res.data.isEmpty()) "未搜到相关话题，可直接点上方插入 #$cleanKeyword#" else null,
                    )
                }
            }
            is NetworkResult.Failure -> {
                _uiState.update {
                    it.copy(
                        topicSearchLoading = false,
                        topicSearchResults = emptyList(),
                        topicSearchError = res.error.message,
                    )
                }
            }
        }
    }

    fun setVisibilitySheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showVisibilitySheet = visible, showEmojiPanel = false) }
    }

    fun updateVisibility(option: VisibilityOption, groupId: String?, groupTitle: String?) {
        _uiState.update {
            it.copy(
                visibility = option,
                visibilityGroupId = groupId,
                visibilityGroupTitle = groupTitle,
                isDirty = true,
            )
        }
        scheduleAutoSave()
    }

    fun setScheduleDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showScheduleDialog = visible, showEmojiPanel = false) }
    }

    fun updateScheduledAt(scheduledAtMs: Long?) {
        _uiState.update { it.copy(scheduledAt = scheduledAtMs, isDirty = true) }
        scheduleAutoSave()
    }

    fun setTailDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showTailDialog = visible, showEmojiPanel = false) }
    }

    fun updateTail(tail: String, saveAsDefault: Boolean) {
        viewModelScope.launch {
            if (saveAsDefault) {
                preferencesRepository.setDefaultPublishTail(tail)
            }
            _uiState.update {
                it.copy(
                    tailText = tail,
                    defaultTailText = if (saveAsDefault) tail else it.defaultTailText,
                    showTailDialog = false,
                    isDirty = true,
                )
            }
            scheduleAutoSave()
        }
    }

    fun setArticleDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showArticleDialog = visible, showEmojiPanel = false) }
    }

    fun updateArticleUrl(url: String?) {
        _uiState.update { it.copy(articleUrl = url, showArticleDialog = false, isDirty = true) }
        scheduleAutoSave()
    }

    fun setRepostCommentMode(mode: Int) {
        _uiState.update { it.copy(repostCommentMode = mode, isDirty = true) }
    }

    fun notifyMessage(text: String) {
        _effects.tryEmit(ComposerUiEffect.ShowMessage(text))
    }

    fun importPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true) }
            val imported = mutableListOf<ComposerMediaItem>()
            for (uri in uris) {
                val item = ComposerMediaStorage.copyUriToDraftMedia(appContext, uri)
                if (item != null) imported += item
            }
            var mergeResult: ComposerLogic.MediaMergeResult? = null
            _uiState.update { state ->
                val limit = if (state.composerType == ComposerType.ORIGINAL) ComposerLogic.MAX_MEDIA_COUNT else 1
                val res = ComposerLogic.mergeSelectedMedia(
                    current = state.mediaItems,
                    incoming = imported,
                    maxImageCount = limit,
                )
                mergeResult = res
                state.copy(
                    mediaItems = res.accepted,
                    isImportingMedia = false,
                    isDirty = state.isDirty || res.accepted != state.mediaItems,
                )
            }
            val res = mergeResult
            if (res != null && res.rejected.isNotEmpty()) {
                ComposerMediaStorage.cleanupDraftFiles(res.rejected)
            }
            if (imported.isEmpty()) {
                _effects.tryEmit(ComposerUiEffect.ShowMessage("未能读取所选媒体文件"))
            } else if (!res?.warningMessage.isNullOrBlank()) {
                _effects.tryEmit(ComposerUiEffect.ShowMessage(res!!.warningMessage!!))
            }
            scheduleAutoSave()
        }
    }

    fun moveMediaItem(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            state.copy(
                mediaItems = ComposerLogic.moveMediaItem(state.mediaItems, fromIndex, toIndex),
                isDirty = true,
            )
        }
        scheduleAutoSave()
    }

    fun removeMediaItem(item: ComposerMediaItem) {
        _uiState.update { state ->
            state.copy(
                mediaItems = state.mediaItems.filterNot { it.id == item.id },
                isDirty = true,
            )
        }
        ComposerMediaStorage.cleanupDraftFiles(listOf(item))
        scheduleAutoSave()
    }

    fun openMediaEditor(item: ComposerMediaItem) {
        if (item.type != ComposerMediaType.IMAGE && item.type != ComposerMediaType.LIVE_PHOTO) {
            _effects.tryEmit(ComposerUiEffect.ShowMessage("仅静态图片支持裁切、旋转、涂鸦与水印编辑"))
            return
        }
        _uiState.update { it.copy(editingMediaItem = item) }
    }

    fun closeMediaEditor() {
        _uiState.update { it.copy(editingMediaItem = null) }
    }

    fun replaceEditedMediaItem(updated: ComposerMediaItem) {
        val oldItem = _uiState.value.editingMediaItem
        _uiState.update { state ->
            state.copy(
                mediaItems = state.mediaItems.map { if (it.id == updated.id) updated else it },
                editingMediaItem = null,
                isDirty = true,
            )
        }
        if (oldItem != null && oldItem.localPath != updated.localPath) {
            ComposerMediaStorage.cleanupDraftFiles(listOf(oldItem))
        }
        scheduleAutoSave()
    }

    fun requestClose() {
        val state = _uiState.value
        val hasContent = state.textFieldValue.text.isNotBlank() ||
            state.mediaItems.isNotEmpty() ||
            !state.articleUrl.isNullOrBlank()
        if (state.isDirty && hasContent) {
            _uiState.update { it.copy(showDiscardDialog = true) }
        } else {
            _effects.tryEmit(ComposerUiEffect.Finished(null))
        }
    }

    fun dismissDiscardDialog() {
        _uiState.update { it.copy(showDiscardDialog = false) }
    }

    fun saveDraftAndExit() {
        viewModelScope.launch {
            autoSaveJob?.cancel()
            val state = _uiState.value
            val status = if (state.scheduledAt != null && state.scheduledAt > System.currentTimeMillis()) {
                DraftStatus.SCHEDULED
            } else {
                DraftStatus.DRAFT
            }
            val savedId = persistDraft(state, status)
            if (status == DraftStatus.SCHEDULED && state.scheduledAt != null) {
                val workId = ComposerWorkScheduler.enqueueScheduled(appContext, savedId, state.scheduledAt)
                draftDao.updateSchedule(savedId, state.scheduledAt, DraftStatus.SCHEDULED.name, workId.toString())
            }
            _uiState.update { it.copy(showDiscardDialog = false, isDirty = false) }
            _effects.tryEmit(ComposerUiEffect.Finished("已保存到草稿箱"))
        }
    }

    fun discardAndExit() {
        viewModelScope.launch {
            autoSaveJob?.cancel()
            val state = _uiState.value
            if (!state.wasExistingDraft && state.draftId != null) {
                draftDao.deleteById(state.draftId)
                ComposerMediaStorage.cleanupDraftFiles(state.mediaItems)
            }
            _uiState.update { it.copy(showDiscardDialog = false) }
            _effects.tryEmit(ComposerUiEffect.Finished(null))
        }
    }

    fun submitPublish() {
        val state = _uiState.value
        if (state.isSubmitting) return
        if (state.selectedAccountUid.isBlank()) {
            _effects.tryEmit(ComposerUiEffect.ShowMessage("请先登录微博账号后再发布"))
            return
        }
        val bodyText = state.textFieldValue.text.trim()
        val hasPayload = bodyText.isNotEmpty() ||
            state.mediaItems.isNotEmpty() ||
            !state.articleUrl.isNullOrBlank() ||
            state.composerType == ComposerType.REPOST
        if (!hasPayload) {
            _effects.tryEmit(ComposerUiEffect.ShowMessage("请输入内容或添加图片后再发送"))
            return
        }

        viewModelScope.launch {
            autoSaveJob?.cancel()
            _uiState.update { it.copy(isSubmitting = true) }

            val now = System.currentTimeMillis()
            val scheduledTime = state.scheduledAt?.takeIf { it > now + 15_000L }
            val targetStatus = if (scheduledTime != null) DraftStatus.SCHEDULED else DraftStatus.UPLOADING
            val draftId = persistDraft(state, targetStatus)

            val workId = if (scheduledTime != null) {
                val uuid = ComposerWorkScheduler.enqueueScheduled(appContext, draftId, scheduledTime)
                draftDao.updateSchedule(draftId, scheduledTime, DraftStatus.SCHEDULED.name, uuid.toString())
                uuid
            } else {
                val uuid = ComposerWorkScheduler.enqueueNow(appContext, draftId)
                draftDao.updateSchedule(draftId, null, DraftStatus.UPLOADING.name, uuid.toString())
                uuid
            }

            _uiState.update { it.copy(draftId = draftId, isSubmitting = false, isDirty = false) }
            val msg = if (scheduledTime != null) {
                "已加入定时队列（WorkManager #${workId.toString().take(6)}）"
            } else {
                "已开始后台发送，可在通知栏查看实时进度"
            }
            _effects.tryEmit(ComposerUiEffect.Finished(msg))
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(1500L)
            val state = _uiState.value
            val hasPayload = state.textFieldValue.text.isNotBlank() ||
                state.mediaItems.isNotEmpty() ||
                !state.articleUrl.isNullOrBlank()
            if (state.isDirty && hasPayload && state.selectedAccountUid.isNotBlank() && !state.isSubmitting) {
                val id = persistDraft(state, DraftStatus.DRAFT)
                _uiState.update { it.copy(draftId = id) }
            }
        }
    }

    private suspend fun persistDraft(state: ComposerUiState, status: DraftStatus): Long {
        val entity = DraftEntity(
            id = state.draftId ?: 0L,
            accountUid = state.selectedAccountUid,
            content = state.textFieldValue.text,
            mediaUrisJson = ComposerLogic.serializeMediaItems(state.mediaItems),
            visibility = state.visibility.code,
            scheduledAt = state.scheduledAt,
            status = status.name,
            updatedAt = System.currentTimeMillis(),
            composerType = state.composerType.name,
            targetMid = state.targetMid,
            targetCommentId = state.targetCommentId,
            targetAuthorName = state.targetAuthorName,
            targetSnippet = state.targetSnippet,
            repostCommentMode = state.repostCommentMode,
            visibilityGroupId = state.visibilityGroupId,
            visibilityGroupTitle = state.visibilityGroupTitle,
            tailText = state.tailText,
            articleUrl = state.articleUrl,
            errorMessage = null,
            workId = null,
        )
        return draftDao.upsert(entity)
    }
}

class ComposerViewModelFactory(
    private val appContext: Context,
    private val accountRepository: AccountRepository,
    private val draftDao: DraftDao,
    private val timelineGroupDao: TimelineGroupDao,
    private val userHistoryDao: UserHistoryDao,
    private val preferencesRepository: FolioPreferencesRepository,
    private val networkClient: WeiboNetworkClient,
    private val initialRequest: ComposerLaunchRequest,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return ComposerViewModel(
            appContext = appContext,
            accountRepository = accountRepository,
            draftDao = draftDao,
            timelineGroupDao = timelineGroupDao,
            userHistoryDao = userHistoryDao,
            preferencesRepository = preferencesRepository,
            networkClient = networkClient,
            initialRequest = initialRequest,
        ) as T
    }
}
