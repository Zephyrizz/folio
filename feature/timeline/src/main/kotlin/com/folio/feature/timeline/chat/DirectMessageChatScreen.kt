package com.folio.feature.timeline.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as lazyGridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.BitmapImage
import coil3.compose.AsyncImage
import com.folio.core.network.DirectMessageItem
import com.folio.core.network.DirectMessageMediaKind
import com.folio.core.network.WeiboEmojiCacheManager
import com.folio.core.network.WeiboEmojiRegistry
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.ui.LocalMediaTransitionRegistry
import com.folio.core.ui.folioMediaTransitionAnchor
import com.folio.core.ui.mediaTransitionKey
import com.folio.core.network.WeiboUser
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.FolioStateContainer
import com.folio.core.ui.PageLoadState
import com.folio.core.ui.WeiboRichText
import com.folio.core.ui.folioRecessedWell
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectMessageChatScreen(
    viewModel: DirectMessageChatViewModel,
    selfUid: String,
    selfAvatarUrl: String = "",
    onBack: () -> Unit,
    onOpenUserProfile: (WeiboUser) -> Unit,
    onOpenMedia: (List<WeiboMediaItem>, Int, String) -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenWebChat: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    var inputText by rememberSaveable(state.peerUid) { mutableStateOf("") }
    var stagedImages by remember(state.peerUid) { mutableStateOf<List<StagedDmImage>>(emptyList()) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var showMenuSheet by remember { mutableStateOf(false) }

    val emojiEntries = remember { WeiboEmojiRegistry.flattenedEntries() }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9),
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching {
                        val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?: ByteArray(0)
                        val ext = mime.substringAfter('/', "jpg").take(6)
                        StagedDmImage(
                            bytes = bytes,
                            fileName = "dm_${System.currentTimeMillis()}_${uri.hashCode()}.$ext",
                            mimeType = mime,
                        )
                    }.getOrNull()
                }
            }
            val tooLargeCount = loaded.count { it.bytes.size > 20 * 1024 * 1024 }
            val valid = loaded.filter { it.bytes.isNotEmpty() && it.bytes.size <= 20 * 1024 * 1024 }
            if (valid.isNotEmpty()) {
                val roomLeft = (9 - stagedImages.size).coerceAtLeast(0)
                stagedImages = stagedImages + valid.take(roomLeft)
                if (valid.size > roomLeft) {
                    snackbarHostState.showSnackbar("最多一次添加 9 张图片，超出部分已忽略")
                }
            }
            if (tooLargeCount > 0) {
                snackbarHostState.showSnackbar("有 $tooLargeCount 张图片超过 20MB 限制已跳过")
            } else if (valid.isEmpty() && loaded.isEmpty()) {
                snackbarHostState.showSnackbar("无法读取所选图片")
            }
        }
    }

    fun submitComposer() {
        val text = inputText.trim()
        val imagesToSend = stagedImages
        if (text.isBlank() && imagesToSend.isEmpty()) return
        inputText = ""
        stagedImages = emptyList()
        haptics.tick()
        if (text.isNotBlank()) {
            viewModel.sendText(text)
        }
        if (imagesToSend.isNotEmpty()) {
            viewModel.sendImages(imagesToSend)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toast.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Lifecycle-aware 4-second lightweight auto-polling while screen is STARTED
    LaunchedEffect(lifecycleOwner, state.peerUid) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(4000L)
                viewModel.pollLatestSilently()
            }
        }
    }

    // Auto-scroll to bottom when new latest message arrives
    val lastMessageId = state.messages.lastOrNull()?.id
    LaunchedEffect(lastMessageId) {
        if (state.messages.isNotEmpty() && lastMessageId != null) {
            val lastIdx = state.messages.lastIndex
            val visibleLast = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            if (visibleLast >= (lastIdx - 4).coerceAtLeast(0) || state.messages.size <= 20) {
                listState.scrollToItem(lastIdx)
            }
        }
    }

    // Load older history when scrolling to top
    LaunchedEffect(listState, state.hasMoreOlder, state.isLoadingOlder) {
        snapshotFlow {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.index ?: 0
            state.messages.isNotEmpty() && first <= 1
        }.collect { nearTop ->
            if (nearTop && state.hasMoreOlder && !state.isLoadingOlder) {
                viewModel.loadOlderMessages()
            }
        }
    }

    val avatarShape = RoundedCornerShape(percent = FolioDesign.readingStyle.avatarCornerPercent)

    Scaffold(
        containerColor = tokens.canvas,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.canvas)
                    .statusBarsPadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenUserProfile(state.peerUser) }
                            .padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                                tint = tokens.inkPrimary,
                            )
                        }
                        AsyncImage(
                            model = state.peerUser.avatarUrl,
                            contentDescription = state.peerUser.screenName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(avatarShape)
                                .background(tokens.surface)
                                .border(0.75.dp, tokens.hairline, avatarShape),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.peerUser.screenName.ifBlank { "微博用户" },
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = tokens.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    state.isStranger -> "未关注人消息 · 点击查看主页"
                                    state.following -> "已关注 · 自动同步"
                                    else -> "微博私聊 · 自动同步"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = tokens.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    IconButton(onClick = { showMenuSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "聊天操作",
                            tint = tokens.inkPrimary,
                        )
                    }
                }
                FolioHairlineDivider()
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.canvas)
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                FolioHairlineDivider()
                AnimatedVisibility(
                    visible = stagedImages.isNotEmpty(),
                    enter = FolioMotion.panelEnter(),
                    exit = FolioMotion.panelExit(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tokens.canvas),
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(stagedImages, key = { it.id }) { img ->
                                Box(modifier = Modifier.size(68.dp)) {
                                    AsyncImage(
                                        model = img.bytes,
                                        contentDescription = "待发送图片",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(tokens.surface)
                                            .border(0.75.dp, tokens.hairline, RoundedCornerShape(10.dp)),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.62f))
                                            .clickable {
                                                stagedImages = stagedImages.filterNot { it.id == img.id }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "移除",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                }
                            }
                        }
                        FolioHairlineDivider()
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                            .border(0.75.dp, tokens.hairline, CircleShape)
                            .clickable {
                                showEmojiPicker = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = "添加图片",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                            .border(0.75.dp, tokens.hairline, CircleShape)
                            .clickable {
                                haptics.tick()
                                showEmojiPicker = !showEmojiPicker
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (showEmojiPicker) Icons.Rounded.Keyboard else Icons.Outlined.SentimentSatisfied,
                            contentDescription = "微博表情",
                            tint = if (showEmojiPicker) tokens.searchBlue else tokens.inkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                            .border(0.75.dp, tokens.hairline, CircleShape)
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "发一条私信…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.inkSecondary,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            maxLines = 3,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.inkPrimary),
                            cursorBrush = SolidColor(tokens.searchBlue),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { submitComposer() },
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    val canSend = inputText.isNotBlank() || stagedImages.isNotEmpty()
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (canSend) tokens.searchBlue else tokens.surface)
                            .clickable(enabled = canSend) { submitComposer() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "发送",
                            tint = if (canSend) Color.White else tokens.inkSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showEmojiPicker,
                    enter = FolioMotion.panelEnter(),
                    exit = FolioMotion.panelExit(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(216.dp)
                            .background(tokens.surface),
                    ) {
                        FolioHairlineDivider()
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(7),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            lazyGridItems(emojiEntries, key = { it.phrase }) { entry ->
                                val iconModel: Any = remember(entry.url) {
                                    WeiboEmojiCacheManager.localIconFile(context, entry.url) ?: entry.url
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            haptics.tick()
                                            inputText += entry.phrase
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AsyncImage(
                                        model = iconModel,
                                        contentDescription = entry.phrase,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        FolioStateContainer(
            state = state.loadState,
            errorMessage = state.errorMessage,
            emptyMessage = "还没有聊天记录，发条消息打个招呼吧",
            onRetry = viewModel::loadInitial,
            modifier = Modifier.padding(innerPadding),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(tokens.canvas),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (state.isLoadingOlder) {
                    item(key = "chat_loading_older") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = tokens.inkSecondary,
                            )
                        }
                    }
                }

                itemsIndexed(state.messages, key = { _, m -> m.id }) { index, msg ->
                    val prev = state.messages.getOrNull(index - 1)
                    val showTimestamp = index == 0 ||
                        (msg.createdAtEpochMs > 0L && prev != null && prev.createdAtEpochMs > 0L &&
                            msg.createdAtEpochMs - prev.createdAtEpochMs >= 5 * 60 * 1000L)
                    if (showTimestamp) {
                        val label = WeiboTimeFormatter.displayTime(msg.createdAtEpochMs, msg.createdAt)
                        if (label.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = tokens.inkSecondary,
                                )
                            }
                        }
                    }

                    val isMe = msg.senderUid == selfUid || msg.senderUid == "me" || msg.id.startsWith("local_")
                    DirectMessageBubbleRow(
                        message = msg,
                        isMe = isMe,
                        peerName = state.peerUser.screenName,
                        selfAvatarUrl = selfAvatarUrl,
                        peerAvatarUrl = msg.senderAvatarUrl.ifBlank { state.peerUser.avatarUrl },
                        onPeerAvatarClick = { onOpenUserProfile(state.peerUser) },
                        onRetryClick = { viewModel.retryFailedMessage(msg.id) },
                        onOpenImage = { urls, idx ->
                            val items = urls.mapIndexed { i, url ->
                                WeiboMediaItem(
                                    id = "dm_${msg.id}_$i",
                                    type = if (url.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                                    thumbnailUrl = url,
                                    largeUrl = url,
                                    originalUrl = url,
                                )
                            }
                            onOpenMedia(items, idx, state.peerUser.screenName.ifBlank { "私聊图片" })
                        },
                        onOpenLink = onOpenLink,
                        onOpenWebChat = onOpenWebChat,
                    )
                }
            }
        }
    }

    if (showMenuSheet) {
        FolioModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            containerColor = tokens.canvas,
            scrimColor = tokens.scrim,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            dragHandle = { FolioSheetHandle() },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = tokens.gutter, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FolioGroupedCard {
                    FolioGroupedRow(
                        title = "查看 TA 的主页",
                        onClick = {
                            showMenuSheet = false
                            onOpenUserProfile(state.peerUser)
                        },
                    )
                    FolioGroupedRow(
                        title = "立即刷新聊天记录",
                        onClick = {
                            showMenuSheet = false
                            viewModel.loadInitial()
                        },
                    )
                    FolioGroupedRow(
                        title = "在网页端打开私信",
                        showDivider = false,
                        onClick = {
                            showMenuSheet = false
                            onOpenWebChat()
                        },
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surface)
                        .clickable { showMenuSheet = false },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "取消",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.inkPrimary,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun DirectMessageBubbleRow(
    message: DirectMessageItem,
    isMe: Boolean,
    peerName: String,
    selfAvatarUrl: String,
    peerAvatarUrl: String,
    onPeerAvatarClick: () -> Unit,
    onRetryClick: () -> Unit,
    onOpenImage: (List<String>, Int) -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenWebChat: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val avatarShape = RoundedCornerShape(percent = FolioDesign.readingStyle.avatarCornerPercent)
    val bubbleShape = if (isMe) {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 5.dp)
    } else {
        RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 5.dp, bottomEnd = 18.dp)
    }
    val bubbleBg = if (isMe) tokens.searchBlue else tokens.surface
    val bubbleTextColor = if (isMe) Color.White else tokens.inkPrimary
    val bubbleLinkColor = if (isMe) Color.White.copy(alpha = 0.92f) else tokens.searchBlue

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!isMe) {
            AsyncImage(
                model = peerAvatarUrl,
                contentDescription = peerName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(avatarShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, avatarShape)
                    .clickable(onClick = onPeerAvatarClick),
            )
            Spacer(modifier = Modifier.width(8.dp))
        } else {
            if (message.sendFailed) {
                IconButton(
                    onClick = onRetryClick,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "重新发送",
                        tint = tokens.semanticRed,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else if (message.isSending) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 6.dp)
                        .size(14.dp),
                    strokeWidth = 1.8.dp,
                    color = tokens.inkSecondary,
                )
            }
        }

        Column(
            modifier = Modifier.widthIn(max = 248.dp),
            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            when {
                message.isRecalled -> {
                    Box(
                        modifier = Modifier
                            .clip(bubbleShape)
                            .background(tokens.surface)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (isMe) "你撤回了一条消息" else "${peerName.ifBlank { "对方" }}撤回了一条消息",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.inkSecondary,
                        )
                    }
                }

                message.mediaKind == DirectMessageMediaKind.IMAGE &&
                    (message.localPreviewBytes != null || message.displayThumbnailUrls.isNotEmpty()) -> {
                    val thumbModel: Any = message.localPreviewBytes ?: message.displayThumbnailUrls.first()
                    val fullUrls = message.displayImageUrls
                    val dmKey = mediaTransitionKey("dm_${message.id}_0", fullUrls.firstOrNull().orEmpty())
                    val transitionRegistry = LocalMediaTransitionRegistry.current
                    AsyncImage(
                        model = thumbModel,
                        contentDescription = "私聊图片",
                        contentScale = ContentScale.Crop,
                        onSuccess = { imgState ->
                            val bmp = (imgState.result.image as? BitmapImage)?.bitmap
                            transitionRegistry?.recordPreviewBitmap(dmKey, bmp)
                            val s = imgState.painter.intrinsicSize
                            if (s.isSpecified && s.width > 0f && s.height > 0f) {
                                transitionRegistry?.recordAspectRatio(dmKey, s.width / s.height)
                            }
                        },
                        modifier = Modifier
                            .widthIn(min = 120.dp, max = 220.dp)
                            .aspectRatio(4f / 3f)
                            .folioMediaTransitionAnchor(
                                key = dmKey,
                                cornerRadiusDp = 14.dp,
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(tokens.surface)
                            .border(0.75.dp, tokens.hairline, RoundedCornerShape(14.dp))
                            .clickable(enabled = fullUrls.isNotEmpty()) {
                                onOpenImage(fullUrls, 0)
                            },
                    )
                }

                message.mediaKind == DirectMessageMediaKind.VOICE -> {
                    UnsupportedPlaceholderBubble(
                        icon = Icons.Outlined.GraphicEq,
                        title = "语音消息",
                        subtitle = "首期暂不支持直接播放，点此在网页端查看",
                        onClick = onOpenWebChat,
                    )
                }

                message.mediaKind == DirectMessageMediaKind.VIDEO -> {
                    UnsupportedPlaceholderBubble(
                        icon = Icons.Outlined.PlayCircleOutline,
                        title = "私信视频",
                        subtitle = "点此在网页端查看播放",
                        onClick = onOpenWebChat,
                    )
                }

                message.mediaKind == DirectMessageMediaKind.FILE -> {
                    UnsupportedPlaceholderBubble(
                        icon = Icons.Outlined.Description,
                        title = message.text.ifBlank { "文件消息" },
                        subtitle = "点此在网页端下载查看",
                        onClick = onOpenWebChat,
                    )
                }

                else -> {
                    if (message.text.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(bubbleShape)
                                .background(bubbleBg)
                                .then(
                                    if (!isMe) {
                                        Modifier.border(0.75.dp, tokens.hairline, bubbleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(horizontal = 13.dp, vertical = 9.dp),
                        ) {
                            WeiboRichText(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                                color = bubbleTextColor,
                                linkColor = bubbleLinkColor,
                                onLinkClick = onOpenLink,
                            )
                        }
                    }

                    message.card?.let { card ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .folioRecessedWell()
                                .clickable(enabled = card.url.isNotBlank()) {
                                    onOpenLink(card.url)
                                }
                                .padding(12.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (card.authorName.isNotBlank()) {
                                    Text(
                                        text = card.authorName,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = tokens.searchBlue,
                                    )
                                }
                                if (card.title.isNotBlank()) {
                                    Text(
                                        text = card.title,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = tokens.inkPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (card.summary.isNotBlank()) {
                                    Text(
                                        text = card.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.inkSecondary,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = "点击查看详情",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.searchBlue,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (isMe) {
            Spacer(modifier = Modifier.width(8.dp))
            AsyncImage(
                model = selfAvatarUrl,
                contentDescription = "我的头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(34.dp)
                    .clip(avatarShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, avatarShape),
            )
        }
    }
}

@Composable
private fun UnsupportedPlaceholderBubble(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Row(
        modifier = Modifier
            .folioRecessedWell()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = tokens.searchBlue,
            modifier = Modifier.size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = tokens.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = tokens.inkSecondary,
            )
        }
    }
}
