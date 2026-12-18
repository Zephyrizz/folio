package com.folio.feature.timeline.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.folio.core.network.DirectMessageItem
import com.folio.core.network.DirectMessageMediaKind
import com.folio.core.network.NetworkResult
import com.folio.core.network.WeiboDirectMessageParser
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.network.WeiboUser
import com.folio.core.ui.PageLoadState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class DirectMessageChatUiState(
    val peerUid: String,
    val peerUser: WeiboUser,
    val isStranger: Boolean = false,
    val following: Boolean = true,
    val loadState: PageLoadState = PageLoadState.LOADING,
    val messages: List<DirectMessageItem> = emptyList(),
    val isLoadingOlder: Boolean = false,
    val hasMoreOlder: Boolean = false,
    val nextMaxId: String = "0",
    val isSending: Boolean = false,
    val errorMessage: String? = null,
)

data class StagedDmImage(
    val id: String = UUID.randomUUID().toString(),
    val bytes: ByteArray,
    val fileName: String,
    val mimeType: String,
)

private data class PendingOutgoingPayload(
    val text: String? = null,
    val imageBytes: ByteArray? = null,
    val fileName: String = "image.jpg",
    val mimeType: String = "image/jpeg",
)

class DirectMessageChatViewModel(
    private val peerUid: String,
    initialPeerUser: WeiboUser,
    private val isStranger: Boolean,
    private val selfUid: String,
    private val networkClient: WeiboNetworkClient,
    private val onConversationUpdated: (peerUid: String, lastText: String, epochMs: Long, clearedUnread: Boolean) -> Unit = { _, _, _, _ -> },
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        DirectMessageChatUiState(
            peerUid = peerUid,
            peerUser = initialPeerUser,
            isStranger = isStranger,
        ),
    )
    val uiState: StateFlow<DirectMessageChatUiState> = _uiState.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private val pendingRetries = linkedMapOf<String, PendingOutgoingPayload>()

    init {
        loadInitial()
    }

    fun loadInitial() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loadState = if (it.messages.isEmpty()) PageLoadState.LOADING else PageLoadState.CONTENT,
                    errorMessage = null,
                )
            }
            when (
                val res = networkClient.fetchDmConversation(
                    peerUid = peerUid,
                    maxId = "0",
                    count = 20,
                    isStranger = isStranger,
                )
            ) {
                is NetworkResult.Success -> {
                    val fetched = res.data.messages
                    val resolvedPeer = resolvePeerUser(_uiState.value.peerUser, fetched)
                    val merged = mergeMessages(fetched, _uiState.value.messages.filter { it.isSending || it.sendFailed })
                    _uiState.update {
                        it.copy(
                            peerUser = resolvedPeer,
                            following = res.data.following,
                            loadState = if (merged.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                            messages = merged,
                            hasMoreOlder = res.data.hasMore,
                            nextMaxId = res.data.nextMaxId,
                            errorMessage = null,
                        )
                    }
                    markReadQuietly()
                }
                is NetworkResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            loadState = if (it.messages.isEmpty()) PageLoadState.SERVICE_ERROR else PageLoadState.CONTENT,
                            errorMessage = res.error.message,
                        )
                    }
                    if (_uiState.value.messages.isNotEmpty()) {
                        _toast.tryEmit(res.error.message)
                    }
                }
            }
        }
    }

    fun pollLatestSilently() {
        val current = _uiState.value
        if (current.loadState == PageLoadState.LOADING) return
        viewModelScope.launch {
            val res = networkClient.fetchDmConversation(
                peerUid = peerUid,
                maxId = "0",
                count = 20,
                isStranger = isStranger,
            )
            if (res is NetworkResult.Success) {
                val oldIds = current.messages.map { it.id }.toHashSet()
                val incoming = res.data.messages
                val hasNew = incoming.any { it.id !in oldIds }
                val localPending = _uiState.value.messages.filter { it.isSending || it.sendFailed }
                val olderLoaded = _uiState.value.messages.filter { existing ->
                    !existing.isSending && !existing.sendFailed && incoming.none { it.id == existing.id }
                }
                val combined = mergeMessages(olderLoaded + incoming, localPending)
                _uiState.update {
                    it.copy(
                        peerUser = resolvePeerUser(it.peerUser, combined),
                        following = res.data.following,
                        loadState = if (combined.isEmpty()) PageLoadState.EMPTY else PageLoadState.CONTENT,
                        messages = combined,
                    )
                }
                if (hasNew) {
                    val lastServer = incoming.lastOrNull()
                    if (lastServer != null) {
                        onConversationUpdated(
                            peerUid,
                            WeiboDirectMessageParser.summaryForConversation(lastServer),
                            lastServer.createdAtEpochMs,
                            true,
                        )
                    }
                    markReadQuietly()
                }
            }
        }
    }

    fun loadOlderMessages() {
        val current = _uiState.value
        if (current.isLoadingOlder || !current.hasMoreOlder || current.nextMaxId == "0") return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOlder = true) }
            when (
                val res = networkClient.fetchDmConversation(
                    peerUid = peerUid,
                    maxId = current.nextMaxId,
                    count = 20,
                    isStranger = isStranger,
                )
            ) {
                is NetworkResult.Success -> {
                    val existing = _uiState.value.messages
                    val merged = mergeMessages(res.data.messages, existing)
                    _uiState.update {
                        it.copy(
                            isLoadingOlder = false,
                            messages = merged,
                            hasMoreOlder = res.data.hasMore && res.data.messages.any { m -> existing.none { e -> e.id == m.id } },
                            nextMaxId = res.data.nextMaxId,
                        )
                    }
                }
                is NetworkResult.Failure -> {
                    _uiState.update { it.copy(isLoadingOlder = false) }
                    _toast.tryEmit(res.error.message)
                }
            }
        }
    }

    fun sendText(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank()) return
        val tempId = "local_${UUID.randomUUID()}"
        val nowMs = System.currentTimeMillis()
        pendingRetries[tempId] = PendingOutgoingPayload(text = text)

        val optimistic = DirectMessageItem(
            id = tempId,
            senderUid = selfUid.ifBlank { "me" },
            recipientUid = peerUid,
            text = text,
            createdAt = WeiboTimeFormatter.formatRelativeTime(nowMs),
            createdAtEpochMs = nowMs,
            mediaKind = DirectMessageMediaKind.TEXT,
            isSending = true,
        )
        _uiState.update {
            it.copy(
                loadState = PageLoadState.CONTENT,
                isSending = true,
                messages = it.messages + optimistic,
            )
        }
        dispatchTextSend(tempId, text)
    }

    fun sendImage(bytes: ByteArray, fileName: String, mimeType: String) {
        sendImages(
            listOf(
                StagedDmImage(
                    bytes = bytes,
                    fileName = fileName,
                    mimeType = mimeType,
                ),
            ),
        )
    }

    fun sendImages(images: List<StagedDmImage>) {
        val valid = images.filter { it.bytes.isNotEmpty() }
        if (valid.isEmpty()) return

        val queued = mutableListOf<Pair<String, StagedDmImage>>()
        val optimisticItems = valid.mapIndexed { idx, img ->
            val tempId = "local_img_${UUID.randomUUID()}"
            val nowMs = System.currentTimeMillis() + idx
            pendingRetries[tempId] = PendingOutgoingPayload(
                imageBytes = img.bytes,
                fileName = img.fileName,
                mimeType = img.mimeType,
            )
            queued += tempId to img
            DirectMessageItem(
                id = tempId,
                senderUid = selfUid.ifBlank { "me" },
                recipientUid = peerUid,
                text = "分享图片",
                createdAt = WeiboTimeFormatter.formatRelativeTime(nowMs),
                createdAtEpochMs = nowMs,
                mediaType = 1,
                mediaKind = DirectMessageMediaKind.IMAGE,
                isSending = true,
                localPreviewBytes = img.bytes,
            )
        }
        _uiState.update {
            it.copy(
                loadState = PageLoadState.CONTENT,
                isSending = true,
                messages = it.messages + optimisticItems,
            )
        }
        viewModelScope.launch {
            for ((tempId, img) in queued) {
                uploadAndSendImageSequential(
                    tempId = tempId,
                    bytes = img.bytes,
                    fileName = img.fileName,
                    mimeType = img.mimeType,
                )
            }
        }
    }

    fun retryFailedMessage(tempId: String) {
        val payload = pendingRetries[tempId] ?: return
        _uiState.update { st ->
            st.copy(
                isSending = true,
                messages = st.messages.map { item ->
                    if (item.id == tempId) item.copy(isSending = true, sendFailed = false) else item
                },
            )
        }
        val text = payload.text
        val bytes = payload.imageBytes
        if (text != null) {
            dispatchTextSend(tempId, text)
        } else if (bytes != null) {
            dispatchImageSend(tempId, bytes, payload.fileName, payload.mimeType)
        }
    }

    private fun dispatchTextSend(tempId: String, text: String) {
        viewModelScope.launch {
            when (val res = networkClient.sendDirectMessageText(peerUid = peerUid, text = text)) {
                is NetworkResult.Success -> {
                    pendingRetries.remove(tempId)
                    val sent = res.data.copy(
                        senderUid = selfUid.ifBlank { res.data.senderUid },
                        createdAtEpochMs = res.data.createdAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    )
                    _uiState.update { st ->
                        val updated = st.messages.map { if (it.id == tempId) sent else it }
                            .distinctBy { it.id }
                        st.copy(
                            isSending = updated.any { it.isSending },
                            messages = updated,
                        )
                    }
                    onConversationUpdated(peerUid, text, sent.createdAtEpochMs, true)
                }
                is NetworkResult.Failure -> {
                    markLocalFailed(tempId)
                    _toast.tryEmit("发送失败：${res.error.message}")
                }
            }
        }
    }

    private fun dispatchImageSend(
        tempId: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ) {
        viewModelScope.launch {
            uploadAndSendImageSequential(tempId, bytes, fileName, mimeType)
        }
    }

    private suspend fun uploadAndSendImageSequential(
        tempId: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ) {
        val uploadRes = networkClient.uploadDirectMessageImage(
            peerUid = peerUid,
            bytes = bytes,
            fileName = fileName,
            mimeType = mimeType,
        )
        if (uploadRes !is NetworkResult.Success) {
            val errMsg = (uploadRes as NetworkResult.Failure).error.message
            markLocalFailed(tempId)
            _toast.tryEmit("图片上传失败：$errMsg")
            return
        }
        when (val sendRes = networkClient.sendDirectMessageImage(peerUid = peerUid, fid = uploadRes.data)) {
            is NetworkResult.Success -> {
                pendingRetries.remove(tempId)
                val sent = sendRes.data.copy(
                    senderUid = selfUid.ifBlank { sendRes.data.senderUid },
                    createdAtEpochMs = sendRes.data.createdAtEpochMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    localPreviewBytes = bytes,
                )
                _uiState.update { st ->
                    val updated = st.messages.map { if (it.id == tempId) sent else it }
                        .distinctBy { it.id }
                    st.copy(
                        isSending = updated.any { it.isSending },
                        messages = updated,
                    )
                }
                onConversationUpdated(peerUid, "[图片]", sent.createdAtEpochMs, true)
            }
            is NetworkResult.Failure -> {
                markLocalFailed(tempId)
                _toast.tryEmit("发送图片失败：${sendRes.error.message}")
            }
        }
    }

    private fun markLocalFailed(tempId: String) {
        _uiState.update { st ->
            val updated = st.messages.map { item ->
                if (item.id == tempId) item.copy(isSending = false, sendFailed = true) else item
            }
            st.copy(
                isSending = updated.any { it.isSending },
                messages = updated,
            )
        }
    }

    private fun markReadQuietly() {
        viewModelScope.launch {
            networkClient.markDmConversationRead(peerUid = peerUid, isStranger = isStranger)
            onConversationUpdated(peerUid, "", 0L, true)
        }
    }

    private fun resolvePeerUser(current: WeiboUser, messages: List<DirectMessageItem>): WeiboUser {
        if (current.screenName != "微博用户" && current.avatarUrl.isNotBlank()) return current
        val peerMsg = messages.firstOrNull { it.senderUid == peerUid }
        return if (peerMsg != null) {
            current.copy(
                screenName = current.screenName.takeIf { it.isNotBlank() && it != "微博用户" }
                    ?: peerMsg.senderScreenName.ifBlank { "微博用户" },
                avatarUrl = current.avatarUrl.ifBlank { peerMsg.senderAvatarUrl },
                avatarOriginalUrl = current.avatarOriginalUrl.ifBlank { peerMsg.senderAvatarUrl },
            )
        } else {
            current
        }
    }

    private fun mergeMessages(
        serverList: List<DirectMessageItem>,
        extraList: List<DirectMessageItem>,
    ): List<DirectMessageItem> {
        val byId = linkedMapOf<String, DirectMessageItem>()
        serverList.forEach { byId[it.id] = it }
        extraList.forEach { item ->
            val prev = byId[item.id]
            byId[item.id] = if (prev == null) {
                item
            } else if (prev.localPreviewBytes == null && item.localPreviewBytes != null) {
                prev.copy(localPreviewBytes = item.localPreviewBytes)
            } else {
                prev
            }
        }
        return byId.values.sortedWith(
            compareBy<DirectMessageItem>(
                { if (it.createdAtEpochMs > 0L) it.createdAtEpochMs else Long.MAX_VALUE },
                { it.id.toLongOrNull() ?: Long.MAX_VALUE },
                { it.id },
            ),
        )
    }
}

class DirectMessageChatViewModelFactory(
    private val peerUid: String,
    private val initialPeerUser: WeiboUser,
    private val isStranger: Boolean,
    private val selfUid: String,
    private val networkClient: WeiboNetworkClient,
    private val onConversationUpdated: (peerUid: String, lastText: String, epochMs: Long, clearedUnread: Boolean) -> Unit,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return DirectMessageChatViewModel(
            peerUid = peerUid,
            initialPeerUser = initialPeerUser,
            isStranger = isStranger,
            selfUid = selfUid,
            networkClient = networkClient,
            onConversationUpdated = onConversationUpdated,
        ) as T
    }
}
