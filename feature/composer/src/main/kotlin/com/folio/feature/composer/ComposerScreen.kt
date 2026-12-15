package com.folio.feature.composer

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ComposerScreen(
    viewModel: ComposerViewModel,
    onDismiss: (resultMessage: String?) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var accountMenuExpanded by remember { mutableStateOf(false) }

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
                is ComposerUiEffect.Finished -> onDismiss(effect.message)
            }
        }
    }

    BackHandler(enabled = state.editingMediaItem == null) {
        if (state.showEmojiPanel) {
            viewModel.closeEmojiPanel()
        } else {
            viewModel.requestClose()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = viewModel::requestClose) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = state.composerType.label,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = state.accounts.size > 1) { accountMenuExpanded = true },
                            ) {
                                val acc = state.selectedAccount
                                if (acc != null && acc.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = acc.avatarUrl,
                                        contentDescription = acc.screenName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape),
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = acc?.screenName ?: "未登录账号",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (state.accounts.size > 1) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = "切换发博账号",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = accountMenuExpanded,
                                onDismissRequest = { accountMenuExpanded = false },
                            ) {
                                state.accounts.forEach { acc ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (acc.uid == state.selectedAccountUid) "✓ ${acc.screenName}" else acc.screenName,
                                            )
                                        },
                                        onClick = {
                                            accountMenuExpanded = false
                                            viewModel.selectAccount(acc.uid)
                                        },
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.setScheduleDialogVisible(true) }) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = "定时发送",
                            tint = if (state.scheduledAt != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    Button(
                        enabled = !state.isSubmitting && !state.isImportingMedia,
                        onClick = ::triggerPublishWithPermissionCheck,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (state.scheduledAt != null) "定时" else "发送")
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                AnimatedVisibility(visible = state.showEmojiPanel) {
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
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(onClick = ::launchMediaPicker) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "选择图片/视频")
                    }
                    IconButton(onClick = viewModel::toggleEmojiPanel) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "表情",
                            tint = if (state.showEmojiPanel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = viewModel::openMentionSheet) {
                        Icon(Icons.Rounded.AlternateEmail, contentDescription = "@好友")
                    }
                    IconButton(onClick = viewModel::openTopicSheet) {
                        Icon(Icons.Rounded.Tag, contentDescription = "插入话题")
                    }
                    if (state.composerType == ComposerType.ORIGINAL) {
                        IconButton(onClick = { viewModel.setTailDialogVisible(true) }) {
                            Icon(Icons.Rounded.Mood, contentDescription = "小尾巴")
                        }
                        IconButton(onClick = { viewModel.setArticleDialogVisible(true) }) {
                            Icon(Icons.Rounded.Link, contentDescription = "长文章外链")
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    val charCount = state.textFieldValue.text.length
                    Text(
                        text = if (charCount > 140) "$charCount 字（长文本）" else "$charCount 字",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (charCount > 140) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.isImportingMedia) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Target quote preview when reposting / commenting / replying
            if (state.composerType != ComposerType.ORIGINAL && !state.targetSnippet.isNullOrBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (!state.targetAuthorName.isNullOrBlank()) {
                            Text(
                                text = "@${state.targetAuthorName}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            text = state.targetSnippet.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                viewModel.setRepostCommentMode(if (state.repostCommentMode == 0) 1 else 0)
                            },
                        ) {
                            Checkbox(
                                checked = state.repostCommentMode > 0,
                                onCheckedChange = { checked ->
                                    viewModel.setRepostCommentMode(if (checked) 1 else 0)
                                },
                            )
                            Text(
                                text = if (state.composerType == ComposerType.REPOST) {
                                    "同时评论给原作者"
                                } else {
                                    "同时转发到我的微博"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            // Main text input
            OutlinedTextField(
                value = state.textFieldValue,
                onValueChange = viewModel::updateText,
                placeholder = {
                    Text(
                        when (state.composerType) {
                            ComposerType.ORIGINAL -> "分享新鲜事…（支持长文本、18 图/混排长按拖拽排序）"
                            ComposerType.REPOST -> "说说转发理由（留空默认转发微博）…"
                            ComposerType.COMMENT -> "写下你的评论（可配 1 张图片）…"
                            ComposerType.REPLY_COMMENT -> "回复 @${state.targetAuthorName.orEmpty()}…"
                        },
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp),
            )

            // Meta chips row: Visibility / Schedule / Tail / Article URL
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.composerType == ComposerType.ORIGINAL) {
                    val visLabel = if (state.visibility == VisibilityOption.GROUP && !state.visibilityGroupTitle.isNullOrBlank()) {
                        "分组: ${state.visibilityGroupTitle}"
                    } else {
                        state.visibility.label
                    }
                    AssistChip(
                        onClick = { viewModel.setVisibilitySheetVisible(true) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (state.visibility == VisibilityOption.PUBLIC) Icons.Rounded.Public else Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(visLabel) },
                    )
                }

                state.scheduledAt?.let { ts ->
                    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
                    InputChip(
                        selected = true,
                        onClick = { viewModel.setScheduleDialogVisible(true) },
                        leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "取消定时",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.updateScheduledAt(null) },
                            )
                        },
                        label = { Text("定时 ${fmt.format(Date(ts))}") },
                    )
                }

                if (state.tailText.isNotBlank()) {
                    InputChip(
                        selected = false,
                        onClick = { viewModel.setTailDialogVisible(true) },
                        label = { Text("尾巴: ${state.tailText}") },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "移除小尾巴",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.updateTail("", false) },
                            )
                        },
                    )
                }

                if (!state.articleUrl.isNullOrBlank()) {
                    InputChip(
                        selected = false,
                        onClick = { viewModel.setArticleDialogVisible(true) },
                        leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("外链卡片", maxLines = 1) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "移除外链",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.updateArticleUrl(null) },
                            )
                        },
                    )
                }
            }

            // Draggable 18-media grid
            if (state.mediaItems.isNotEmpty() || state.composerType == ComposerType.ORIGINAL) {
                val hasVideo = state.mediaItems.any { it.type == ComposerMediaType.VIDEO }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            state.mediaItems.isEmpty() -> "最多 18 张图片/GIF，或单独 1 个视频（网页接口暂不支持图+视频混发）"
                            hasVideo -> "已选 1 个视频，后台将自动分片上传并生成封面"
                            else -> "长按拖拽松手换序 · 点击静态图裁切涂鸦（${state.mediaItems.size}/${state.maxMediaLimit}）"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DraggableMediaGrid(
                    items = state.mediaItems,
                    maxCount = state.maxMediaLimit,
                    onMoveItem = viewModel::moveMediaItem,
                    onRemoveItem = viewModel::removeMediaItem,
                    onEditItem = viewModel::openMediaEditor,
                    onAddClick = ::launchMediaPicker,
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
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
            title = { Text("保存草稿？") },
            text = { Text("当前编辑的内容尚未发送，是否保存到草稿箱以便稍后继续或重试？") },
            confirmButton = {
                Button(onClick = viewModel::saveDraftAndExit) {
                    Text("保存草稿")
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = viewModel::discardAndExit) {
                        Text("放弃", color = MaterialTheme.colorScheme.error)
                    }
                    TextButton(onClick = viewModel::dismissDiscardDialog) {
                        Text("继续编辑")
                    }
                }
            },
        )
    }

    state.editingMediaItem?.let { editing ->
        Surface(modifier = Modifier.fillMaxSize()) {
            ComposerImageEditorScreen(
                item = editing,
                onSave = viewModel::replaceEditedMediaItem,
                onDismiss = viewModel::closeMediaEditor,
            )
        }
    }
}
