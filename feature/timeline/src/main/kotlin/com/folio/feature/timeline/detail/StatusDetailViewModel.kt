package com.folio.feature.timeline.detail

import android.graphics.Bitmap
import com.folio.core.database.StatusHistoryDao
import com.folio.core.database.StatusHistoryEntity
import com.folio.core.network.CommentSortMode
import com.folio.core.network.NetworkResult
import com.folio.core.network.StatusDetailTab
import com.folio.core.network.TranslateTargetLanguage
import com.folio.core.network.WeiboArticleDetail
import com.folio.core.network.WeiboComment
import com.folio.core.network.WeiboEditHistoryItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StatusDetailUiState(
    val status: WeiboStatus,
    val isRefreshingDetail: Boolean = false,
    val selectedTab: StatusDetailTab = StatusDetailTab.COMMENTS,
    val commentSortMode: CommentSortMode = CommentSortMode.HOT,
    val comments: List<WeiboComment> = emptyList(),
    val commentsLoading: Boolean = false,
    val commentsLoadingMore: Boolean = false,
    val commentsHasMore: Boolean = false,
    val commentsMaxId: String? = null,
    val commentsMaxIdType: Int = 0,
    val commentsError: String? = null,
    val commentsLoadMoreError: String? = null,
    val commentFilterHint: String? = null,
    val reposts: List<WeiboStatus> = emptyList(),
    val repostsLoading: Boolean = false,
    val repostsLoadingMore: Boolean = false,
    val repostsHasMore: Boolean = false,
    val repostsNextPage: Int = 2,
    val repostsError: String? = null,
    val repostsLoadMoreError: String? = null,
    val likesUsers: List<WeiboUser> = emptyList(),
    val likesLoading: Boolean = false,
    val likesLoadingMore: Boolean = false,
    val likesHasMore: Boolean = false,
    val likesNextPage: Int = 2,
    val likesError: String? = null,
    val likesLoadMoreError: String? = null,
    val activeSubCommentRoot: WeiboComment? = null,
    val subComments: List<WeiboComment> = emptyList(),
    val subCommentsLoading: Boolean = false,
    val subCommentsHasMore: Boolean = false,
    val subCommentsMaxId: String? = null,
    val subCommentsMaxIdType: Int = 0,
    val subCommentsLoadMoreError: String? = null,
    val showEditHistorySheet: Boolean = false,
    val editHistoryLoading: Boolean = false,
    val editHistoryItems: List<WeiboEditHistoryItem> = emptyList(),
    val editHistoryError: String? = null,
    val showBigBangSheet: Boolean = false,
    val bigBangText: String = "",
    val showTranslateSheet: Boolean = false,
    val translateTarget: TranslateTargetLanguage = TranslateTargetLanguage.ZH_CN,
    val translatedText: String? = null,
    val translateLoading: Boolean = false,
    val translateError: String? = null,
    val longImageGenerating: Boolean = false,
    val generatedLongImage: Bitmap? = null,
    val showCommentComposer: Boolean = false,
    val commentComposerTarget: WeiboComment? = null,
    val commentSubmitting: Boolean = false,
    val commentSentEpoch: Long = 0L,
    val showRepostSheet: Boolean = false,
    val repostInitialText: String = "",
    val repostSubmitting: Boolean = false,
    val repostSentEpoch: Long = 0L,
    val showSelfEditDialog: Boolean = false,
    val showVisibilityDialog: Boolean = false,
    val showDeleteConfirmDialog: Boolean = false,
    val anchorCommentId: String? = null,
    val anchorRootCommentId: String? = null,
    val activeSubCommentAnchorId: String? = null,
)

/**
 * Coordinates M2 status detail, floor-in-floor comments, edit history, BigBang,
 * translation, long-image sharing, and self-post management for the current detail pane.
 */
class StatusDetailController(
    initialStatus: WeiboStatus,
    private val scope: CoroutineScope,
    private val networkClient: WeiboNetworkClient,
    private val statusHistoryDao: StatusHistoryDao,
    private val recordHistory: Boolean,
    private val onStatusMutated: (WeiboStatus) -> Unit,
    private val onStatusDeleted: (String) -> Unit,
    private val onToast: (String) -> Unit,
    openEditHistoryImmediately: Boolean = false,
    initialAnchorCommentId: String? = null,
    initialAnchorRootCommentId: String? = null,
    initialAnchorRootComment: WeiboComment? = null,
    initialCommentSortMode: CommentSortMode = CommentSortMode.HOT,
) {
    private var anchorRootCommentSeed: WeiboComment? = initialAnchorRootComment
    private var autoOpenedSubAnchorKey: String? = null

    private val _uiState = MutableStateFlow(
        StatusDetailUiState(
            status = initialStatus,
            commentSortMode = initialCommentSortMode,
            anchorCommentId = initialAnchorCommentId?.takeIf { it.isNotBlank() },
            anchorRootCommentId = initialAnchorRootCommentId?.takeIf { it.isNotBlank() },
        ),
    )
    val uiState: StateFlow<StatusDetailUiState> = _uiState.asStateFlow()

    init {
        if (recordHistory) {
            scope.launch {
                statusHistoryDao.upsert(
                    StatusHistoryEntity(
                        mid = initialStatus.mid,
                        authorName = initialStatus.user.screenName,
                        textSnippet = initialStatus.textPlain.take(120),
                        viewedAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
        refreshAll()
        if (openEditHistoryImmediately) {
            openEditHistory()
        }
    }

    fun refreshAll() {
        val current = _uiState.value.status
        scope.launch {
            _uiState.update { it.copy(isRefreshingDetail = true) }
            when (val detailRes = networkClient.fetchStatusDetail(current.mid, current.mblogid)) {
                is NetworkResult.Success -> {
                    val merged = mergePreservedMedia(current = current, refreshed = detailRes.data)
                    _uiState.update { it.copy(status = merged, isRefreshingDetail = false) }
                    onStatusMutated(merged)
                }
                is NetworkResult.Failure -> {
                    _uiState.update { it.copy(isRefreshingDetail = false) }
                }
            }
        }
        loadComments(reset = true)
    }

    private fun mergePreservedMedia(current: WeiboStatus, refreshed: WeiboStatus): WeiboStatus {
        val mergedMedia = when {
            refreshed.mediaItems.isEmpty() && current.mediaItems.isNotEmpty() -> current.mediaItems
            else -> refreshed.mediaItems.mapIndexed { idx, item ->
                val oldMatch = current.mediaItems.firstOrNull { it.id == item.id }
                    ?: current.mediaItems.getOrNull(idx)
                val oldVideo = current.mediaItems.firstOrNull {
                    it.id == item.id && !it.videoUrl.isNullOrBlank()
                } ?: oldMatch?.takeIf { !it.videoUrl.isNullOrBlank() }

                val preservedThumb = item.thumbnailUrl.ifBlank { oldMatch?.thumbnailUrl.orEmpty() }
                val preservedLarge = item.largeUrl.ifBlank { oldMatch?.largeUrl.orEmpty().ifBlank { preservedThumb } }
                val preservedOrig = item.originalUrl.ifBlank { oldMatch?.originalUrl.orEmpty().ifBlank { preservedLarge } }

                if (item.videoUrl.isNullOrBlank() && oldVideo != null) {
                    item.copy(
                        type = oldVideo.type,
                        thumbnailUrl = preservedThumb,
                        largeUrl = preservedLarge,
                        originalUrl = preservedOrig,
                        videoUrl = oldVideo.videoUrl,
                        videoQualities = oldVideo.videoQualities,
                        videoSubtitles = item.videoSubtitles.ifEmpty { oldVideo.videoSubtitles },
                        videoObjectId = item.videoObjectId ?: oldVideo.videoObjectId,
                        durationText = item.durationText ?: oldVideo.durationText,
                    )
                } else if (preservedThumb != item.thumbnailUrl || preservedLarge != item.largeUrl || preservedOrig != item.originalUrl) {
                    item.copy(
                        thumbnailUrl = preservedThumb,
                        largeUrl = preservedLarge,
                        originalUrl = preservedOrig,
                    )
                } else {
                    item
                }
            }
        }
        val mergedRetweet = refreshed.retweetedStatus?.let { rt ->
            current.retweetedStatus?.let { oldRt -> mergePreservedMedia(oldRt, rt) } ?: rt
        } ?: current.retweetedStatus
        // A repost owns no duplicate video when its retweeted status already has a video.
        val finalMedia = if (mergedRetweet != null && mergedRetweet.mediaItems.any { it.type == WeiboMediaType.VIDEO }) {
            mergedMedia.filterNot { it.type == WeiboMediaType.VIDEO }
        } else {
            mergedMedia
        }
        return refreshed.copy(
            mediaItems = finalMedia,
            totalPicCount = maxOf(refreshed.totalPicCount, finalMedia.size),
            hasMixedMedia = (refreshed.hasMixedMedia || current.hasMixedMedia) && finalMedia.isNotEmpty(),
            retweetedStatus = mergedRetweet,
        )
    }

    fun selectTab(tab: StatusDetailTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        val state = _uiState.value
        when (tab) {
            StatusDetailTab.COMMENTS -> if (state.comments.isEmpty() && !state.commentsLoading) loadComments(reset = true)
            StatusDetailTab.REPOSTS -> if (state.reposts.isEmpty() && !state.repostsLoading) loadReposts(reset = true)
            StatusDetailTab.LIKES -> if (state.likesUsers.isEmpty() && !state.likesLoading) loadLikes(reset = true)
        }
    }

    fun setCommentSortMode(mode: CommentSortMode) {
        if (_uiState.value.commentSortMode == mode) return
        _uiState.update { it.copy(commentSortMode = mode) }
        loadComments(reset = true)
    }

    fun cycleCommentSortMode() {
        val entries = CommentSortMode.entries
        val next = entries[(_uiState.value.commentSortMode.ordinal + 1) % entries.size]
        setCommentSortMode(next)
    }

    fun loadComments(reset: Boolean) {
        val state = _uiState.value
        if (!reset && (state.commentsLoading || state.commentsLoadingMore || !state.commentsHasMore)) return

        scope.launch {
            _uiState.update {
                if (reset) it.copy(commentsLoading = true, commentsError = null, commentsLoadMoreError = null)
                else it.copy(commentsLoadingMore = true, commentsLoadMoreError = null)
            }
            val anchorId = state.anchorCommentId?.takeIf { it.isNotBlank() }
            val anchorRootId = state.anchorRootCommentId?.takeIf { it.isNotBlank() }
            val rootAnchor = if (reset) (anchorRootId ?: anchorId) else null
            var activeSortMode = state.commentSortMode
            val res = networkClient.fetchComments(
                mid = state.status.mid,
                statusUid = state.status.user.uid,
                sortMode = activeSortMode,
                maxId = if (reset) null else state.commentsMaxId,
                maxIdType = if (reset) 0 else state.commentsMaxIdType,
                anchorId = rootAnchor,
            )
            when (res) {
                is NetworkResult.Success -> {
                    var page = res.data
                    var merged = if (reset) page.comments else (state.comments + page.comments).distinctBy { it.id }

                    fun hasAnchorMatch(list: List<WeiboComment>): Boolean {
                        return list.any { c ->
                            (!anchorId.isNullOrBlank() && (c.id == anchorId || c.mid == anchorId)) ||
                                (!anchorRootId.isNullOrBlank() && (c.id == anchorRootId || c.mid == anchorRootId)) ||
                                (!anchorId.isNullOrBlank() && c.subComments.any { it.id == anchorId || it.mid == anchorId })
                        }
                    }

                    if (reset && !rootAnchor.isNullOrBlank() && !hasAnchorMatch(merged)) {
                        if (activeSortMode != CommentSortMode.TIME_DESC) {
                            val retryRes = networkClient.fetchComments(
                                mid = state.status.mid,
                                statusUid = state.status.user.uid,
                                sortMode = CommentSortMode.TIME_DESC,
                                maxId = null,
                                maxIdType = 0,
                                anchorId = rootAnchor,
                            )
                            if (retryRes is NetworkResult.Success) {
                                activeSortMode = CommentSortMode.TIME_DESC
                                page = retryRes.data
                                merged = page.comments
                            }
                        }
                        var scanPages = 0
                        while (!hasAnchorMatch(merged) && page.hasMore && !page.maxId.isNullOrBlank() && scanPages < 2) {
                            scanPages++
                            val nextRes = networkClient.fetchComments(
                                mid = state.status.mid,
                                statusUid = state.status.user.uid,
                                sortMode = activeSortMode,
                                maxId = page.maxId,
                                maxIdType = page.maxIdType,
                            )
                            if (nextRes is NetworkResult.Success) {
                                page = nextRes.data
                                merged = (merged + page.comments).distinctBy { it.id }
                            } else {
                                break
                            }
                        }
                    }

                    _uiState.update { cur ->
                        val nextComments = if (reset) merged else (cur.comments + page.comments).distinctBy { it.id }
                        cur.copy(
                            comments = nextComments,
                            commentSortMode = activeSortMode,
                            commentsLoading = false,
                            commentsLoadingMore = false,
                            commentsHasMore = page.hasMore,
                            commentsMaxId = page.maxId,
                            commentsMaxIdType = page.maxIdType,
                            commentsError = null,
                            commentsLoadMoreError = null,
                            commentFilterHint = page.filterHint ?: cur.status.commentManageHint,
                        )
                    }

                    if (reset) {
                        val subAnchorKey = "$anchorId:$anchorRootId"
                        if (autoOpenedSubAnchorKey != subAnchorKey) {
                            if (!anchorId.isNullOrBlank() && !anchorRootId.isNullOrBlank() && anchorRootId != anchorId) {
                                val rootComment = merged.firstOrNull { c ->
                                    c.id == anchorRootId || c.mid == anchorRootId
                                } ?: anchorRootCommentSeed
                                    ?: WeiboComment(
                                        id = anchorRootId,
                                        mid = anchorRootId,
                                        textPlain = "原评论",
                                        user = com.folio.core.network.WeiboUser(uid = "0", screenName = "评论楼主"),
                                    )
                                autoOpenedSubAnchorKey = subAnchorKey
                                openSubComments(rootComment, anchorSubCommentId = anchorId)
                            } else if (!anchorId.isNullOrBlank()) {
                                val parent = merged.firstOrNull { c ->
                                    c.id != anchorId &&
                                        c.mid != anchorId &&
                                        c.subComments.any { it.id == anchorId || it.mid == anchorId }
                                }
                                if (parent != null) {
                                    autoOpenedSubAnchorKey = subAnchorKey
                                    openSubComments(parent, anchorSubCommentId = anchorId)
                                }
                            }
                        }
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            commentsLoading = false,
                            commentsLoadingMore = false,
                            commentsError = if (reset && cur.comments.isEmpty()) res.error.message else null,
                            commentsLoadMoreError = if (!reset) res.error.message else null,
                        )
                    }
                    if (!reset) onToast(res.error.message)
                }
            }
        }
    }

    fun loadReposts(reset: Boolean) {
        val state = _uiState.value
        if (!reset && (state.repostsLoading || state.repostsLoadingMore || !state.repostsHasMore)) return
        val pageNum = if (reset) 1 else state.repostsNextPage
        scope.launch {
            _uiState.update {
                if (reset) it.copy(repostsLoading = true, repostsError = null, repostsLoadMoreError = null)
                else it.copy(repostsLoadingMore = true, repostsLoadMoreError = null)
            }
            when (val res = networkClient.fetchReposts(state.status.mid, page = pageNum)) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        val merged = if (reset) res.data.reposts else (cur.reposts + res.data.reposts).distinctBy { it.mid }
                        cur.copy(
                            reposts = merged,
                            repostsLoading = false,
                            repostsLoadingMore = false,
                            repostsHasMore = res.data.hasMore,
                            repostsNextPage = res.data.nextPage,
                            repostsError = null,
                            repostsLoadMoreError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            repostsLoading = false,
                            repostsLoadingMore = false,
                            repostsError = if (reset && cur.reposts.isEmpty()) res.error.message else null,
                            repostsLoadMoreError = if (!reset) res.error.message else null,
                        )
                    }
                }
            }
        }
    }

    fun loadLikes(reset: Boolean) {
        val state = _uiState.value
        if (!reset && (state.likesLoading || state.likesLoadingMore || !state.likesHasMore)) return
        val pageNum = if (reset) 1 else state.likesNextPage
        scope.launch {
            _uiState.update {
                if (reset) it.copy(likesLoading = true, likesError = null, likesLoadMoreError = null)
                else it.copy(likesLoadingMore = true, likesLoadMoreError = null)
            }
            when (val res = networkClient.fetchLikes(state.status.mid, page = pageNum)) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        val merged = if (reset) res.data.users else (cur.likesUsers + res.data.users).distinctBy { it.uid }
                        cur.copy(
                            likesUsers = merged,
                            likesLoading = false,
                            likesLoadingMore = false,
                            likesHasMore = res.data.hasMore,
                            likesNextPage = res.data.nextPage,
                            likesError = null,
                            likesLoadMoreError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { cur ->
                        cur.copy(
                            likesLoading = false,
                            likesLoadingMore = false,
                            likesError = if (reset && cur.likesUsers.isEmpty()) res.error.message else null,
                            likesLoadMoreError = if (!reset) res.error.message else null,
                        )
                    }
                }
            }
        }
    }

    // --- Floor-in-floor Sub-comments ---

    fun openSubComments(rootComment: WeiboComment, anchorSubCommentId: String? = null) {
        _uiState.update {
            it.copy(
                activeSubCommentRoot = rootComment,
                activeSubCommentAnchorId = anchorSubCommentId?.takeIf { id -> id.isNotBlank() },
                subComments = rootComment.subComments,
                subCommentsLoading = true,
                subCommentsHasMore = false,
                subCommentsMaxId = null,
                subCommentsLoadMoreError = null,
            )
        }
        loadSubComments(reset = true)
    }

    fun closeSubComments() {
        _uiState.update { it.copy(activeSubCommentRoot = null, activeSubCommentAnchorId = null) }
    }

    fun loadSubComments(reset: Boolean) {
        val state = _uiState.value
        val root = state.activeSubCommentRoot ?: return
        if (!reset && (state.subCommentsLoading || !state.subCommentsHasMore)) return
        scope.launch {
            _uiState.update { it.copy(subCommentsLoading = true, subCommentsLoadMoreError = null) }
            val anchorSubId = if (reset) state.activeSubCommentAnchorId?.takeIf { it.isNotBlank() } else null
            val res = networkClient.fetchSubComments(
                commentId = root.id,
                statusUid = state.status.user.uid,
                maxId = if (reset) null else state.subCommentsMaxId,
                maxIdType = if (reset) 0 else state.subCommentsMaxIdType,
                anchorId = anchorSubId,
            )
            when (res) {
                is NetworkResult.Success -> {
                    var page = res.data
                    var merged = if (reset) {
                        page.comments.ifEmpty { root.subComments }
                    } else {
                        (state.subComments + page.comments).distinctBy { it.id }
                    }
                    if (reset && !anchorSubId.isNullOrBlank()) {
                        var scanPages = 0
                        while (merged.none { it.id == anchorSubId || it.mid == anchorSubId } &&
                            page.hasMore &&
                            !page.maxId.isNullOrBlank() &&
                            scanPages < 3
                        ) {
                            scanPages++
                            val nextRes = networkClient.fetchSubComments(
                                commentId = root.id,
                                statusUid = state.status.user.uid,
                                maxId = page.maxId,
                                maxIdType = page.maxIdType,
                            )
                            if (nextRes is NetworkResult.Success) {
                                page = nextRes.data
                                merged = (merged + page.comments).distinctBy { it.id }
                            } else {
                                break
                            }
                        }
                    }
                    _uiState.update { cur ->
                        val nextSubs = if (reset) {
                            merged
                        } else {
                            (cur.subComments + page.comments).distinctBy { it.id }
                        }
                        cur.copy(
                            subComments = nextSubs,
                            subCommentsLoading = false,
                            subCommentsHasMore = page.hasMore,
                            subCommentsMaxId = page.maxId,
                            subCommentsMaxIdType = page.maxIdType,
                            subCommentsLoadMoreError = null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            subCommentsLoading = false,
                            subCommentsLoadMoreError = if (!reset) res.error.message else null,
                        )
                    }
                    onToast(res.error.message)
                }
            }
        }
    }

    // --- Edit History ---

    fun openEditHistory() {
        val mid = _uiState.value.status.mid
        _uiState.update {
            it.copy(
                showEditHistorySheet = true,
                editHistoryLoading = true,
                editHistoryError = null,
            )
        }
        scope.launch {
            when (val res = networkClient.fetchEditHistory(mid)) {
                is NetworkResult.Success -> {
                    _uiState.update {
                        it.copy(
                            editHistoryLoading = false,
                            editHistoryItems = res.data,
                            editHistoryError = if (res.data.isEmpty()) "暂无可对比的编辑历史记录" else null,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            editHistoryLoading = false,
                            editHistoryError = res.error.message,
                        )
                    }
                }
            }
        }
    }

    fun closeEditHistory() = _uiState.update { it.copy(showEditHistorySheet = false) }

    // --- BigBang & Translation & Long Image ---

    fun openBigBang(text: String = _uiState.value.status.textPlain) {
        _uiState.update { it.copy(showBigBangSheet = true, bigBangText = text) }
    }

    fun closeBigBang() = _uiState.update { it.copy(showBigBangSheet = false) }

    fun openTranslate(target: TranslateTargetLanguage = _uiState.value.translateTarget) {
        val text = _uiState.value.status.textPlain
        _uiState.update {
            it.copy(
                showTranslateSheet = true,
                translateTarget = target,
                translateLoading = true,
                translateError = null,
                translatedText = null,
            )
        }
        scope.launch {
            when (val res = networkClient.translateText(text, target)) {
                is NetworkResult.Success -> _uiState.update {
                    it.copy(translateLoading = false, translatedText = res.data, translateError = null)
                }
                is NetworkResult.Failure -> _uiState.update {
                    it.copy(translateLoading = false, translateError = res.error.message)
                }
            }
        }
    }

    fun closeTranslate() = _uiState.update { it.copy(showTranslateSheet = false) }

    fun generateLongImageCard() {
        if (_uiState.value.longImageGenerating) return
        _uiState.update { it.copy(longImageGenerating = true) }
        scope.launch {
            val res = LongImageCardGenerator.generate(_uiState.value.status, networkClient.imageOkHttpClient)
            res.onSuccess { bmp ->
                _uiState.update { it.copy(longImageGenerating = false, generatedLongImage = bmp) }
            }.onFailure { err ->
                _uiState.update { it.copy(longImageGenerating = false) }
                onToast("生成长图卡片失败：${err.message}")
            }
        }
    }

    fun dismissLongImagePreview() {
        _uiState.value.generatedLongImage?.recycle()
        _uiState.update { it.copy(generatedLongImage = null) }
    }

    // --- Comment / Repost / Like / Self-Status Management ---

    fun toggleCommentLike(comment: WeiboComment) {
        val targetLiked = !comment.liked
        val targetLikeCount = (comment.likeCount + if (targetLiked) 1 else -1).coerceAtLeast(0)
        _uiState.update { cur ->
            applyCommentLikeState(
                state = cur,
                commentId = comment.id,
                liked = targetLiked,
                likeCount = targetLikeCount,
            )
        }
        scope.launch {
            val res = networkClient.toggleCommentLike(comment.id, targetLiked)
            if (res is NetworkResult.Failure) {
                _uiState.update { cur ->
                    applyCommentLikeState(
                        state = cur,
                        commentId = comment.id,
                        liked = comment.liked,
                        likeCount = comment.likeCount,
                    )
                }
                onToast(res.error.message)
            }
        }
    }

    fun openCommentComposer(replyTo: WeiboComment? = null) {
        _uiState.update {
            it.copy(
                showCommentComposer = true,
                commentComposerTarget = replyTo,
                showRepostSheet = false,
                repostInitialText = "",
            )
        }
    }

    fun clearCommentComposerTarget() {
        _uiState.update { it.copy(showCommentComposer = true, commentComposerTarget = null) }
    }

    fun closeCommentComposer() {
        _uiState.update { it.copy(showCommentComposer = false, commentComposerTarget = null) }
    }

    fun submitComment(
        text: String,
        alsoRepost: Boolean = false,
        replyTo: WeiboComment? = _uiState.value.commentComposerTarget,
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val mid = _uiState.value.status.mid
        _uiState.update { it.copy(commentSubmitting = true) }
        scope.launch {
            val res = if (replyTo == null) {
                networkClient.publishComment(mid, clean, alsoRepost = alsoRepost)
            } else {
                networkClient.publishReply(mid, replyTo.id, clean, alsoRepost = alsoRepost)
            }
            _uiState.update { it.copy(commentSubmitting = false) }
            when (res) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        val updatedStatus = if (alsoRepost) {
                            cur.status.copy(repostsCount = cur.status.repostsCount + 1).also(onStatusMutated)
                        } else {
                            cur.status
                        }
                        cur.copy(
                            status = updatedStatus,
                            showCommentComposer = false,
                            commentComposerTarget = null,
                            commentSentEpoch = cur.commentSentEpoch + 1L,
                        )
                    }
                    onToast(if (alsoRepost) "评论并转发成功" else "评论已发送")
                    loadComments(reset = true)
                    if (replyTo != null && _uiState.value.activeSubCommentRoot != null) {
                        loadSubComments(reset = true)
                    }
                }
                is NetworkResult.Failure -> onToast(res.error.message)
            }
        }
    }

    fun openRepostSheet(initialText: String = "") = _uiState.update {
        it.copy(
            showRepostSheet = true,
            repostInitialText = initialText,
            showCommentComposer = false,
            commentComposerTarget = null,
        )
    }

    fun closeRepostSheet() = _uiState.update {
        it.copy(showRepostSheet = false, repostInitialText = "")
    }

    fun submitRepost(content: String, isFastRepost: Boolean = false, alsoComment: Boolean = false) {
        val mid = _uiState.value.status.mid
        _uiState.update { it.copy(repostSubmitting = true) }
        scope.launch {
            val res = if (!isFastRepost && alsoComment) {
                networkClient.publishRepost(mid, content, commentMode = 1)
            } else {
                networkClient.repostStatus(mid, content, isFastRepost = isFastRepost)
            }
            _uiState.update { it.copy(repostSubmitting = false) }
            when (res) {
                is NetworkResult.Success -> {
                    _uiState.update { cur ->
                        val updated = cur.status.copy(
                            repostsCount = cur.status.repostsCount + 1,
                            reposted = true,
                        )
                        onStatusMutated(updated)
                        if (isFastRepost) {
                            cur.copy(status = updated)
                        } else {
                            cur.copy(
                                status = updated,
                                showRepostSheet = false,
                                repostInitialText = "",
                                repostSentEpoch = cur.repostSentEpoch + 1L,
                            )
                        }
                    }
                    if (!isFastRepost && alsoComment) {
                        loadComments(reset = true)
                    }
                    onToast(
                        when {
                            isFastRepost -> "已快转微博"
                            alsoComment -> "转发并评论成功"
                            else -> "转发成功"
                        },
                    )
                }
                is NetworkResult.Failure -> onToast(res.error.message)
            }
        }
    }

    fun setSelfEditVisible(visible: Boolean) = _uiState.update { it.copy(showSelfEditDialog = visible) }
    fun setVisibilityDialogVisible(visible: Boolean) = _uiState.update { it.copy(showVisibilityDialog = visible) }
    fun setDeleteConfirmVisible(visible: Boolean) = _uiState.update { it.copy(showDeleteConfirmDialog = visible) }

    fun editOwnStatus(newContent: String) {
        val curStatus = _uiState.value.status
        val clean = newContent.trim()
        if (clean.isEmpty()) return
        scope.launch {
            when (val res = networkClient.editStatus(curStatus.mid, clean)) {
                is NetworkResult.Success -> {
                    val updated = curStatus.copy(
                        textPlain = clean,
                        isEdited = true,
                        editCount = curStatus.editCount + 1,
                    )
                    _uiState.update { it.copy(status = updated, showSelfEditDialog = false) }
                    onStatusMutated(updated)
                    onToast("已更新微博内容")
                }
                is NetworkResult.Failure -> onToast(res.error.message)
            }
        }
    }

    fun togglePinStatus() {
        val curStatus = _uiState.value.status
        val nextPinned = !curStatus.isTop
        scope.launch {
            when (val res = networkClient.setTopStatus(curStatus.mid, nextPinned)) {
                is NetworkResult.Success -> {
                    val updated = curStatus.copy(isTop = nextPinned)
                    _uiState.update { it.copy(status = updated) }
                    onStatusMutated(updated)
                    onToast(if (nextPinned) "已设为置顶微博" else "已取消置顶")
                }
                is NetworkResult.Failure -> onToast(res.error.message)
            }
        }
    }

    fun changeVisibility(visible: Int) {
        val curStatus = _uiState.value.status
        scope.launch {
            when (val res = networkClient.modifyStatusVisibility(curStatus.mid, visible)) {
                is NetworkResult.Success -> {
                    val updated = curStatus.copy(visibleType = visible)
                    _uiState.update { it.copy(status = updated, showVisibilityDialog = false) }
                    onStatusMutated(updated)
                    val label = when (visible) {
                        1 -> "仅自己可见"
                        2 -> "好友圈可见"
                        6 -> "仅粉丝可见"
                        else -> "公开"
                    }
                    onToast("已设为：$label")
                }
                is NetworkResult.Failure -> onToast(res.error.message)
            }
        }
    }

    fun deleteOwnStatus() {
        val mid = _uiState.value.status.mid
        scope.launch {
            when (val res = networkClient.destroyStatus(mid)) {
                is NetworkResult.Success -> {
                    _uiState.update { it.copy(showDeleteConfirmDialog = false) }
                    onStatusDeleted(mid)
                    onToast("微博已删除")
                }
                is NetworkResult.Failure -> onToast(res.error.message)
            }
        }
    }

    fun deleteComment(comment: WeiboComment) {
        scope.launch {
            when (val res = networkClient.deleteComment(comment.id)) {
                is NetworkResult.Success -> {
                    var nextStatus: WeiboStatus? = null
                    _uiState.update { state ->
                        val updatedComments = state.comments
                            .filterNot { it.id == comment.id }
                            .map { parent ->
                                val hadSub = parent.subComments.any { it.id == comment.id }
                                if (hadSub) {
                                    parent.copy(
                                        subComments = parent.subComments.filterNot { it.id == comment.id },
                                        totalSubCommentsCount = (parent.totalSubCommentsCount - 1).coerceAtLeast(0),
                                    )
                                } else {
                                    parent
                                }
                            }
                        val deletingRootSub = state.activeSubCommentRoot?.id == comment.id
                        val updatedSubList = if (deletingRootSub) {
                            emptyList()
                        } else {
                            state.subComments.filterNot { it.id == comment.id }
                        }
                        val updatedSubRoot = when {
                            deletingRootSub -> null
                            state.activeSubCommentRoot != null && state.subComments.any { it.id == comment.id } ->
                                state.activeSubCommentRoot.copy(
                                    totalSubCommentsCount = (state.activeSubCommentRoot.totalSubCommentsCount - 1).coerceAtLeast(0),
                                )
                            else -> state.activeSubCommentRoot
                        }
                        val updatedStatus = state.status.copy(
                            commentsCount = (state.status.commentsCount - 1).coerceAtLeast(0),
                        )
                        nextStatus = updatedStatus
                        state.copy(
                            status = updatedStatus,
                            comments = updatedComments,
                            activeSubCommentRoot = updatedSubRoot,
                            subComments = updatedSubList,
                        )
                    }
                    nextStatus?.let { onStatusMutated(it) }
                    onToast("评论已删除")
                }
                is NetworkResult.Failure -> onToast("删除评论失败：${res.error.message}")
            }
        }
    }

    fun syncStatus(latest: WeiboStatus) {
        if (latest.mid == _uiState.value.status.mid) {
            _uiState.update { it.copy(status = latest) }
        }
    }

    fun setAnchorTarget(
        commentId: String?,
        rootCommentId: String? = null,
        rootCommentSeed: WeiboComment? = null,
    ) {
        val cleanComment = commentId?.takeIf { it.isNotBlank() }
        val cleanRoot = rootCommentId?.takeIf { it.isNotBlank() && it != cleanComment }
        anchorRootCommentSeed = rootCommentSeed
        autoOpenedSubAnchorKey = null
        _uiState.update {
            it.copy(
                anchorCommentId = cleanComment,
                anchorRootCommentId = cleanRoot,
                activeSubCommentAnchorId = null,
                selectedTab = if (cleanComment != null || cleanRoot != null) StatusDetailTab.COMMENTS else it.selectedTab,
            )
        }
        if (cleanComment != null || cleanRoot != null) {
            loadComments(reset = true)
        }
    }

    fun setAnchorCommentId(commentId: String?) {
        setAnchorTarget(commentId = commentId)
    }
}

internal fun applyCommentLikeState(
    state: StatusDetailUiState,
    commentId: String,
    liked: Boolean,
    likeCount: Int,
): StatusDetailUiState {
    fun updateComment(c: WeiboComment): WeiboComment {
        val updatedSubs = if (c.subComments.any { it.id == commentId }) {
            c.subComments.map { sub ->
                if (sub.id == commentId) sub.copy(liked = liked, likeCount = likeCount) else sub
            }
        } else {
            c.subComments
        }
        return if (c.id == commentId) {
            c.copy(liked = liked, likeCount = likeCount, subComments = updatedSubs)
        } else if (updatedSubs !== c.subComments) {
            c.copy(subComments = updatedSubs)
        } else {
            c
        }
    }

    return state.copy(
        comments = state.comments.map(::updateComment),
        activeSubCommentRoot = state.activeSubCommentRoot?.let(::updateComment),
        subComments = state.subComments.map(::updateComment),
    )
}
