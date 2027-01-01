package com.folio.feature.composer

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.folioRecessedWell
import com.folio.core.ui.rememberFolioHaptics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposerScreen(
    viewModel: ComposerViewModel,
    onDismiss: (resultMessage: String?) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = FolioDesign.tokens
    val readingStyle = FolioDesign.readingStyle
    val haptics = rememberFolioHaptics()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val snackbarHostState = remember { SnackbarHostState() }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var showMoreOptionsSheet by remember { mutableStateOf(false) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = ComposerLogic.MAX_MEDIA_COUNT),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPickedUris(uris)
        }
    }

    val singleMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.importPickedUris(listOf(uri))
        }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.submitPublish()
    }

    fun launchMediaPicker() {
        when {
            state.hasVideo -> {
                viewModel.notifyMessage("已选 1 个视频，移除后可改选图片或重新选择视频")
            }
            state.composerType != ComposerType.ORIGINAL -> {
                singleMediaLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
            state.mediaItems.isNotEmpty() -> {
                mediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
            else -> {
                mediaPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                )
            }
        }
    }

    fun triggerPublishWithPermissionCheck() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PublishNotificationHelper.canPostNotifications(context)
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.submitPublish()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is ComposerUiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.text)
                is ComposerUiEffect.Finished -> {
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onDismiss(effect.message)
                }
            }
        }
    }

    LaunchedEffect(state.showEmojiPanel) {
        if (state.showEmojiPanel) {
            keyboardController?.hide()
        }
    }

    val hasDraftContent = state.textFieldValue.text.isNotBlank() ||
        state.mediaItems.isNotEmpty() ||
        !state.articleUrl.isNullOrBlank()
    BackHandler(enabled = state.editingMediaItem == null && (state.showEmojiPanel || (state.isDirty && hasDraftContent))) {
        if (state.showEmojiPanel) {
            viewModel.closeEmojiPanel()
        } else {
            viewModel.requestClose()
        }
    }

    val canSend = !state.isSubmitting && !state.isImportingMedia && (
        state.composerType == ComposerType.REPOST ||
            state.textFieldValue.text.isNotBlank() ||
            state.mediaItems.isNotEmpty()
        )
    val charCount = state.textFieldValue.text.length

    Scaffold(
        containerColor = tokens.canvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                        .padding(start = 6.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = viewModel::requestClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭",
                            tint = tokens.inkPrimary,
                        )
                    }

                    // Center title + compact switchable account pill
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = state.composerType.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.inkPrimary,
                            maxLines = 1,
                        )
                        Box {
                            val acc = state.selectedAccount
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(tokens.surface)
                                    .border(0.75.dp, tokens.hairline, CircleShape)
                                    .clickable(enabled = state.accounts.size > 1) {
                                        haptics.tick()
                                        accountMenuExpanded = true
                                    }
                                    .padding(start = if (acc?.avatarUrl?.isNotBlank() == true) 3.dp else 8.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                            ) {
                                if (acc != null && acc.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = acc.avatarUrl,
                                        contentDescription = acc.screenName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clip(CircleShape),
                                    )
                                }
                                Text(
                                    text = acc?.screenName ?: "未登录账号",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 120.dp),
                                )
                                if (state.accounts.size > 1) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "切换发博账号",
                                        tint = tokens.inkSecondary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = accountMenuExpanded,
                                onDismissRequest = { accountMenuExpanded = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = tokens.glassPopover,
                            ) {
                                state.accounts.forEach { option ->
                                    val selected = option.uid == state.selectedAccountUid
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    text = option.screenName,
                                                    style = MaterialTheme.typography.bodySmall.copy(
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                    ),
                                                    color = tokens.inkPrimary,
                                                )
                                                if (selected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(6.dp)
                                                            .clip(CircleShape)
                                                            .background(tokens.accent),
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            haptics.tick()
                                            accountMenuExpanded = false
                                            viewModel.selectAccount(option.uid)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            haptics.tick()
                            viewModel.setScheduleDialogVisible(true)
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "定时发送",
                            tint = if (state.scheduledAt != null) tokens.searchBlue else tokens.inkSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // 32dp solid pill Send button (gallery accent when active)
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(if (canSend) tokens.accent else tokens.surface)
                            .clickable(enabled = canSend) {
                                haptics.confirm()
                                triggerPublishWithPermissionCheck()
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.scheduledAt != null) "定时" else "发送",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (canSend) Color.White else tokens.inkSecondary.copy(alpha = 0.55f),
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
                AnimatedVisibility(
                    visible = state.showEmojiPanel,
                    enter = FolioMotion.panelEnter(),
                    exit = FolioMotion.panelExit(),
                ) {
                    EmojiPickerPanel(
                        categories = state.emojiCategories,
                        isSyncing = state.emojiSyncing,
                        cachedCount = state.emojiCachedCount,
                        totalCount = state.emojiTotalCount,
                        onRefreshSync = { viewModel.ensureFullEmojisSynced(forceRefresh = true) },
                        onEmojiClick = viewModel::insertTokenAtCursor,
                        onClose = viewModel::closeEmojiPanel,
                    )
                }
                FolioHairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(onClick = { haptics.tick(); launchMediaPicker() }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "选择图片/视频",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(onClick = { haptics.tick(); viewModel.toggleEmojiPanel() }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "表情",
                            tint = if (state.showEmojiPanel) tokens.accent else tokens.inkPrimary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    IconButton(onClick = { haptics.tick(); viewModel.openMentionSheet() }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.AlternateEmail,
                            contentDescription = "@好友",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = { haptics.tick(); viewModel.openTopicSheet() }, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Tag,
                            contentDescription = "插入话题",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (state.composerType == ComposerType.ORIGINAL) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                showMoreOptionsSheet = true
                            },
                            modifier = Modifier.size(40.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreHoriz,
                                contentDescription = "更多选项",
                                tint = tokens.inkSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = if (charCount > 140) "$charCount · 长文本" else "$charCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (charCount > 140) tokens.searchBlue else tokens.inkSecondary,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.canvas)
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = tokens.gutter, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.isImportingMedia) {
                LinearProgressIndicator(
                    color = tokens.accent,
                    trackColor = tokens.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(CircleShape),
                )
            }

            // Target quote preview when reposting / commenting / replying
            if (state.composerType != ComposerType.ORIGINAL && !state.targetSnippet.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .folioRecessedWell(shape = RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!state.targetAuthorName.isNullOrBlank()) {
                        Text(
                            text = "@${state.targetAuthorName}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.searchBlue,
                        )
                    }
                    Text(
                        text = state.targetSnippet.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        color = tokens.inkSecondary,
                    )
                    val checked = state.repostCommentMode > 0
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                haptics.tick()
                                viewModel.setRepostCommentMode(if (checked) 0 else 1)
                            }
                            .padding(vertical = 2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (checked) tokens.accent else Color.Transparent)
                                .border(
                                    width = 1.5.dp,
                                    color = if (checked) tokens.accent else tokens.hairlineStrong,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }
                        Text(
                            text = if (state.composerType == ComposerType.REPOST) {
                                "同时评论给原作者"
                            } else {
                                "同时转发到我的微博"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.inkPrimary,
                        )
                    }
                }
            }

            // Borderless immersive text input
            val bodySize = readingStyle.statusFontSizeSp.sp
            val lineHeight = (readingStyle.statusFontSizeSp * readingStyle.lineHeightMultiplier).sp
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 128.dp),
            ) {
                if (state.textFieldValue.text.isEmpty()) {
                    Text(
                        text = when (state.composerType) {
                            ComposerType.ORIGINAL -> "分享新鲜事…"
                            ComposerType.REPOST -> "说说转发理由（留空直接转发）…"
                            ComposerType.COMMENT -> "写下你的评论…"
                            ComposerType.REPLY_COMMENT -> "回复 @${state.targetAuthorName.orEmpty()}…"
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = bodySize,
                            lineHeight = lineHeight,
                        ),
                        color = tokens.inkSecondary.copy(alpha = 0.72f),
                    )
                }
                BasicTextField(
                    value = state.textFieldValue,
                    onValueChange = viewModel::updateText,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = bodySize,
                        lineHeight = lineHeight,
                        color = tokens.inkPrimary,
                    ),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 128.dp)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused && state.showEmojiPanel) {
                                viewModel.closeEmojiPanel()
                            }
                        },
                )
            }

            // Minimal pill meta chips row
            val showAnyMetaChip = state.composerType == ComposerType.ORIGINAL ||
                state.scheduledAt != null ||
                state.tailText.isNotBlank() ||
                !state.articleUrl.isNullOrBlank()
            if (showAnyMetaChip) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (state.composerType == ComposerType.ORIGINAL) {
                        val visLabel = if (state.visibility == VisibilityOption.GROUP && !state.visibilityGroupTitle.isNullOrBlank()) {
                            "分组 · ${state.visibilityGroupTitle}"
                        } else {
                            state.visibility.label
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(tokens.surface)
                                .border(0.75.dp, tokens.hairline, CircleShape)
                                .clickable {
                                    haptics.tick()
                                    viewModel.setVisibilitySheetVisible(true)
                                }
                                .padding(horizontal = 10.dp),
                        ) {
                            Icon(
                                imageVector = if (state.visibility == VisibilityOption.PUBLIC) Icons.Rounded.Public else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = tokens.inkSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = visLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = tokens.inkPrimary,
                                maxLines = 1,
                            )
                        }
                    }

                    state.scheduledAt?.let { ts ->
                        val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(tokens.searchBlue.copy(alpha = 0.10f))
                                .clickable {
                                    haptics.tick()
                                    viewModel.setScheduleDialogVisible(true)
                                }
                                .padding(start = 10.dp, end = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = tokens.searchBlue,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = fmt.format(Date(ts)),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = tokens.searchBlue,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "取消定时",
                                tint = tokens.searchBlue,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { viewModel.updateScheduledAt(null) },
                            )
                        }
                    }

                    if (state.tailText.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(tokens.surface)
                                .border(0.75.dp, tokens.hairline, CircleShape)
                                .clickable { viewModel.setTailDialogVisible(true) }
                                .padding(start = 10.dp, end = 6.dp),
                        ) {
                            Text(
                                text = "尾巴：${state.tailText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "移除小尾巴",
                                tint = tokens.inkSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { viewModel.updateTail("", false) },
                            )
                        }
                    }

                    if (!state.articleUrl.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .height(28.dp)
                                .clip(CircleShape)
                                .background(tokens.surface)
                                .border(0.75.dp, tokens.hairline, CircleShape)
                                .clickable { viewModel.setArticleDialogVisible(true) }
                                .padding(start = 10.dp, end = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = tokens.inkSecondary,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = "外链卡片",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.inkSecondary,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "移除外链",
                                tint = tokens.inkSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { viewModel.updateArticleUrl(null) },
                            )
                        }
                    }
                }
            }

            // Draggable 18-media grid with WeChat-style live reordering
            if (state.mediaItems.isNotEmpty() || state.composerType == ComposerType.ORIGINAL) {
                val hasVideo = state.mediaItems.any { it.type == ComposerMediaType.VIDEO }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DraggableMediaGrid(
                        items = state.mediaItems,
                        maxCount = state.maxMediaLimit,
                        onMoveItem = viewModel::moveMediaItem,
                        onRemoveItem = viewModel::removeMediaItem,
                        onEditItem = viewModel::openMediaEditor,
                        onAddClick = ::launchMediaPicker,
                    )
                    Text(
                        text = when {
                            state.mediaItems.isEmpty() -> if (state.composerType == ComposerType.ORIGINAL) {
                                "最多 18 张图片/GIF，或单独 1 个视频"
                            } else {
                                "可选配 1 张图片"
                            }
                            hasVideo -> "已选 1 个视频 · 后台自动分片上传"
                            else -> "${state.mediaItems.size} / ${state.maxMediaLimit} · 长按拖拽排序"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.inkSecondary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showMoreOptionsSheet) {
        ComposerMoreOptionsSheet(
            tailText = state.tailText,
            articleUrl = state.articleUrl,
            onOpenTail = { viewModel.setTailDialogVisible(true) },
            onOpenArticle = { viewModel.setArticleDialogVisible(true) },
            onDismiss = { showMoreOptionsSheet = false },
        )
    }

    if (state.showMentionSheet) {
        MentionFriendsSheet(
            friends = state.friendsList,
            isLoading = state.friendsLoading,
            errorMessage = state.friendsError,
            onSelectFriend = { user ->
                viewModel.closeMentionSheet()
                viewModel.insertTokenAtCursor("@${user.screenName} ")
            },
            onManualInput = { rawName ->
                viewModel.closeMentionSheet()
                viewModel.insertTokenAtCursor("@${rawName.trimStart('@')} ")
            },
            onDismiss = viewModel::closeMentionSheet,
        )
    }

    if (state.showTopicSheet) {
        TopicPickerSheet(
            query = state.topicQuery,
            isSearching = state.topicSearchLoading,
            searchResults = state.topicSearchResults,
            searchError = state.topicSearchError,
            hotSearches = state.hotSearches,
            onQueryChange = viewModel::updateTopicQuery,
            onSearchNow = viewModel::searchTopicsNow,
            onSelectTopic = { topic ->
                viewModel.closeTopicSheet()
                viewModel.insertTokenAtCursor("#$topic# ")
            },
            onDismiss = viewModel::closeTopicSheet,
        )
    }

    if (state.showVisibilitySheet) {
        VisibilityPickerSheet(
            selectedVisibility = state.visibility,
            selectedGroupId = state.visibilityGroupId,
            customGroups = state.customGroups,
            onSelect = viewModel::updateVisibility,
            onDismiss = { viewModel.setVisibilitySheetVisible(false) },
        )
    }

    if (state.showScheduleDialog) {
        ScheduleTimeDialog(
            currentScheduledAt = state.scheduledAt,
            onConfirm = { ts ->
                viewModel.updateScheduledAt(ts)
                viewModel.setScheduleDialogVisible(false)
            },
            onClearSchedule = {
                viewModel.updateScheduledAt(null)
                viewModel.setScheduleDialogVisible(false)
            },
            onDismiss = { viewModel.setScheduleDialogVisible(false) },
        )
    }

    if (state.showTailDialog) {
        TailEditorDialog(
            currentTail = state.tailText,
            saveAsDefaultInitial = state.tailText == state.defaultTailText && state.tailText.isNotBlank(),
            onConfirm = viewModel::updateTail,
            onDismiss = { viewModel.setTailDialogVisible(false) },
        )
    }

    if (state.showArticleDialog) {
        ArticleLinkDialog(
            currentUrl = state.articleUrl,
            onConfirm = viewModel::updateArticleUrl,
            onDismiss = { viewModel.setArticleDialogVisible(false) },
        )
    }

    if (state.showDiscardDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDiscardDialog,
            containerColor = tokens.canvas,
            titleContentColor = tokens.inkPrimary,
            textContentColor = tokens.inkSecondary,
            title = {
                Text(
                    text = "保存草稿？",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            },
            text = { Text("当前编辑内容尚未发送，是否保存到草稿箱以便稍后继续？") },
            confirmButton = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .clickable {
                                haptics.tick()
                                viewModel.discardAndExit()
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "放弃",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.semanticRed,
                        )
                    }
                    FolioTactilePillButton(
                        text = "保存草稿",
                        accent = true,
                        height = 36.dp,
                        onClick = viewModel::saveDraftAndExit,
                    )
                }
            },
            dismissButton = null,
        )
    }

    state.editingMediaItem?.let { editing ->
        Surface(color = tokens.canvas, modifier = Modifier.fillMaxSize()) {
            ComposerImageEditorScreen(
                item = editing,
                onSave = viewModel::replaceEditedMediaItem,
                onDismiss = viewModel::closeMediaEditor,
            )
        }
    }
}
