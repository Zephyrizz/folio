package com.folio.feature.timeline

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import com.folio.core.network.WeiboUser
import com.folio.core.network.WeiboUserProfile
import com.folio.core.ui.FolioCircleIconButton
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPageStyle
import com.folio.core.ui.FolioPredictiveLayer
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.FolioSheetHeader
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.folioPageBackdrop
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.rememberFolioHaptics

@Composable
fun FollowGroupManagerScreen(
    viewModel: TimelineViewModel,
    onBack: () -> Unit,
    onOpenUserProfile: (uid: String?, screenName: String?, seedUser: WeiboUser?) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val editorState by viewModel.groupEditorState.collectAsStateWithLifecycle()
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            if (effect is TimelineUiEffect.ShowMessage) {
                snackbarHostState.showSnackbar(effect.text)
            }
        }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var createInput by remember { mutableStateOf("") }

    var showRenameDialog by remember { mutableStateOf(false) }
    var renameInput by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showAddMembersSheet by remember { mutableStateOf(false) }

    val detailCoverDepthState = remember { mutableFloatStateOf(0f) }
    var retainedDetailGroup by remember { mutableStateOf<com.folio.core.network.TimelineGroup?>(null) }
    val activeDetailGroup = editorState.activeDetailGid?.let { gid ->
        state.groups.firstOrNull { it.gid == gid }
    }
    if (activeDetailGroup != null) {
        retainedDetailGroup = activeDetailGroup
    }

    LaunchedEffect(editorState.activeDetailGid, state.groups) {
        if (editorState.activeDetailGid != null && activeDetailGroup == null) {
            viewModel.closeGroupMemberDetail()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .folioPageBackdrop(
                    style = FolioPageStyle.PUSH,
                    coverDepthProvider = { detailCoverDepthState.floatValue },
                )
                .background(tokens.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Level 1 Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = tokens.gutter),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FolioCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = {
                        haptics.tick()
                        onBack()
                    },
                )

                Text(
                    text = "关注分组管理",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                if (state.activeAccount != null) {
                    if (editorState.isRefreshingGroups) {
                        Box(
                            modifier = Modifier.size(36.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = tokens.accent,
                            )
                        }
                    } else {
                        FolioCircleIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "同步分组",
                            onClick = {
                                haptics.tick()
                                viewModel.refreshGroupsManually()
                            },
                        )
                    }

                    FolioTactilePillButton(
                        text = "新建",
                        accent = true,
                        leadingIcon = Icons.Rounded.Add,
                        height = 36.dp,
                        onClick = {
                            haptics.tick()
                            createInput = ""
                            viewModel.clearGroupMutationError()
                            showCreateDialog = true
                        },
                    )
                }
            }

            FolioHairlineDivider()

            if (state.activeAccount == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(tokens.gutter),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "请先登录微博账号后再管理关注分组",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.inkSecondary,
                        )
                        FolioTactilePillButton(
                            text = "去登录",
                            accent = true,
                            onClick = {
                                viewModel.openAccountManager()
                            },
                        )
                    }
                }
            } else {
                val listState = rememberLazyListState()
                var orderedGroups by remember { mutableStateOf(state.groups) }
                var draggingGid by remember { mutableStateOf<String?>(null) }
                var draggingOffsetY by remember { mutableFloatStateOf(0f) }

                LaunchedEffect(state.groups, draggingGid) {
                    if (draggingGid == null) {
                        orderedGroups = state.groups
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { offset ->
                                    val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                        val key = item.key as? String ?: return@firstOrNull false
                                        offset.y.toInt() in item.offset..(item.offset + item.size) &&
                                            orderedGroups.any { it.gid == key }
                                    }
                                    val hitGid = hit?.key as? String
                                    if (hitGid != null) {
                                        draggingGid = hitGid
                                        draggingOffsetY = 0f
                                        haptics.confirm()
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    val activeGid = draggingGid ?: return@detectDragGesturesAfterLongPress
                                    change.consume()
                                    draggingOffsetY += dragAmount.y

                                    val visible = listState.layoutInfo.visibleItemsInfo
                                    val currentItem = visible.firstOrNull { it.key == activeGid }
                                        ?: return@detectDragGesturesAfterLongPress
                                    val currentIdx = orderedGroups.indexOfFirst { it.gid == activeGid }
                                    if (currentIdx < 0) return@detectDragGesturesAfterLongPress

                                    val currentCenterY = currentItem.offset + currentItem.size / 2f + draggingOffsetY
                                    if (draggingOffsetY > 0f && currentIdx < orderedGroups.lastIndex) {
                                        val nextGid = orderedGroups[currentIdx + 1].gid
                                        val nextItem = visible.firstOrNull { it.key == nextGid }
                                        if (nextItem != null && currentCenterY > nextItem.offset + nextItem.size / 2f) {
                                            val mutable = orderedGroups.toMutableList()
                                            val moved = mutable.removeAt(currentIdx)
                                            mutable.add(currentIdx + 1, moved)
                                            orderedGroups = mutable
                                            val newTop = nextItem.offset + nextItem.size - currentItem.size
                                            draggingOffsetY -= (newTop - currentItem.offset).toFloat()
                                            haptics.tick()
                                        }
                                    } else if (draggingOffsetY < 0f && currentIdx > 0) {
                                        val prevGid = orderedGroups[currentIdx - 1].gid
                                        val prevItem = visible.firstOrNull { it.key == prevGid }
                                        if (prevItem != null && currentCenterY < prevItem.offset + prevItem.size / 2f) {
                                            val mutable = orderedGroups.toMutableList()
                                            val moved = mutable.removeAt(currentIdx)
                                            mutable.add(currentIdx - 1, moved)
                                            orderedGroups = mutable
                                            draggingOffsetY += (currentItem.offset - prevItem.offset).toFloat()
                                            haptics.tick()
                                        }
                                    }
                                },
                                onDragEnd = {
                                    if (draggingGid != null) {
                                        viewModel.commitGroupOrder(orderedGroups)
                                        draggingGid = null
                                        draggingOffsetY = 0f
                                    }
                                },
                                onDragCancel = {
                                    draggingGid = null
                                    draggingOffsetY = 0f
                                    orderedGroups = state.groups
                                },
                            )
                        },
                    contentPadding = PaddingValues(
                        horizontal = tokens.gutter,
                        vertical = 14.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(orderedGroups, key = { it.gid }) { group ->
                        val isDragging = group.gid == draggingGid
                        val liftScale by animateFloatAsState(
                            targetValue = if (isDragging) 1.03f else 1f,
                            animationSpec = FolioMotion.pressSpring(),
                            label = "groupLiftScale",
                        )
                        val liftElevation by animateDpAsState(
                            targetValue = if (isDragging) 12.dp else 0.dp,
                            animationSpec = FolioMotion.pressDpSpring(),
                            label = "groupLiftElevation",
                        )
                        val liftShadowPx = with(density) { liftElevation.toPx() }
                        GroupManagerRow(
                            group = group,
                            isActiveFeedGroup = group.gid == state.currentGroup.gid,
                            isDragging = isDragging,
                            onToggleHidden = {
                                haptics.tick()
                                viewModel.toggleGroupHidden(group.gid)
                            },
                            onOpenDetail = {
                                if (group.canManageMembers || group.canRenameOrDelete) {
                                    haptics.tick()
                                    viewModel.openGroupMemberDetail(group.gid)
                                }
                            },
                            modifier = Modifier
                                .then(if (isDragging) Modifier else Modifier.animateItem())
                                .zIndex(if (isDragging) 10f else 0f)
                                .graphicsLayer {
                                    translationY = if (isDragging) draggingOffsetY else 0f
                                    scaleX = liftScale
                                    scaleY = liftScale
                                    shadowElevation = liftShadowPx
                                    shape = RoundedCornerShape(16.dp)
                                },
                        )
                    }

                    item(key = "group_manager_footer_note") {
                        Text(
                            text = "长按分组浮起后可上下拖动排序，排序与隐藏仅保存于本机，不影响微博网页端；系统分组仅支持排序与显隐。点按自定义分组可修改名称、删除或管理组内成员。",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.inkSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Level 2: Group Detail & Members
        FolioPredictiveLayer(
            visible = activeDetailGroup != null,
            style = FolioPageStyle.PUSH,
            backEnabled = !showAddMembersSheet && !showRenameDialog && !showDeleteConfirmDialog,
            onDismiss = { viewModel.closeGroupMemberDetail() },
            onCoverDepthChange = { detailCoverDepthState.floatValue = it },
        ) {
            val detailGroup = retainedDetailGroup ?: return@FolioPredictiveLayer
            GroupMemberDetailLayer(
                group = detailGroup,
                editorState = editorState,
                onBack = { viewModel.closeGroupMemberDetail() },
                onOpenRename = {
                    renameInput = detailGroup.title
                    viewModel.clearGroupMutationError()
                    showRenameDialog = true
                },
                onOpenDelete = { showDeleteConfirmDialog = true },
                onOpenAddMembers = {
                    viewModel.loadMyFollowings(reset = true)
                    showAddMembersSheet = true
                },
                onRetryLoad = { viewModel.loadGroupMembers(detailGroup.gid, reset = true) },
                onLoadMore = { viewModel.loadGroupMembers(detailGroup.gid, reset = false) },
                onRemoveMember = { memberUid ->
                    haptics.tick()
                    viewModel.removeMemberFromGroup(detailGroup.gid, memberUid)
                },
                onOpenUserProfile = onOpenUserProfile,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = tokens.gutter, vertical = 16.dp),
        )
    }

    if (showCreateDialog) {
        GroupNameInputDialog(
            title = "新建关注分组",
            confirmLabel = "创建",
            value = createInput,
            isBusy = editorState.isMutatingGroup,
            errorText = editorState.mutationError,
            onValueChange = { if (it.length <= 16) createInput = it },
            onDismiss = { if (!editorState.isMutatingGroup) showCreateDialog = false },
            onConfirm = {
                viewModel.createFollowGroup(createInput) { ok ->
                    if (ok) showCreateDialog = false
                }
            },
        )
    }

    if (showRenameDialog && activeDetailGroup != null) {
        GroupNameInputDialog(
            title = "重命名分组",
            confirmLabel = "保存",
            value = renameInput,
            isBusy = editorState.isMutatingGroup,
            errorText = editorState.mutationError,
            onValueChange = { if (it.length <= 16) renameInput = it },
            onDismiss = { if (!editorState.isMutatingGroup) showRenameDialog = false },
            onConfirm = {
                viewModel.renameFollowGroup(activeDetailGroup.gid, renameInput) { ok ->
                    if (ok) showRenameDialog = false
                }
            },
        )
    }

    if (showDeleteConfirmDialog && activeDetailGroup != null) {
        AlertDialog(
            onDismissRequest = { if (!editorState.isMutatingGroup) showDeleteConfirmDialog = false },
            title = { Text("删除分组「${activeDetailGroup.title}」？") },
            text = { Text("删除后仅解散该分组，不会取消关注组内的博主。") },
            confirmButton = {
                Button(
                    enabled = !editorState.isMutatingGroup,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.semanticRed),
                    onClick = {
                        viewModel.deleteFollowGroup(activeDetailGroup.gid) { ok ->
                            if (ok) {
                                showDeleteConfirmDialog = false
                                viewModel.closeGroupMemberDetail()
                            }
                        }
                    },
                ) {
                    Text(if (editorState.isMutatingGroup) "删除中..." else "确认删除", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !editorState.isMutatingGroup,
                    onClick = { showDeleteConfirmDialog = false },
                ) {
                    Text("取消")
                }
            },
        )
    }

    if (showAddMembersSheet && activeDetailGroup != null) {
        AddGroupMembersSheet(
            groupTitle = activeDetailGroup.title,
            existingMemberUids = editorState.members.map { it.user.uid }.toSet(),
            followings = editorState.followings,
            isLoading = editorState.followingLoading,
            isLoadingMore = editorState.followingLoadingMore,
            hasMore = editorState.followingHasMore,
            errorMessage = editorState.followingError,
            isSubmitting = editorState.addingMembers,
            onLoadMore = { viewModel.loadMyFollowings(reset = false) },
            onRetry = { viewModel.loadMyFollowings(reset = true) },
            onConfirmAdd = { selectedUids ->
                viewModel.addMembersToGroup(activeDetailGroup.gid, selectedUids) { ok ->
                    if (ok) showAddMembersSheet = false
                }
            },
            onDismiss = { if (!editorState.addingMembers) showAddMembersSheet = false },
        )
    }
}

@Composable
private fun GroupManagerRow(
    group: TimelineGroup,
    isActiveFeedGroup: Boolean,
    isDragging: Boolean,
    onToggleHidden: () -> Unit,
    onOpenDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val canOpenDetail = group.canManageMembers || group.canRenameOrDelete
    val tagText = when {
        group.type == TimelineGroupType.ALL_FRIENDS -> "固定"
        group.isHidden -> "已隐藏"
        group.isSystem -> "系统"
        else -> "自定义"
    }
    val tagBg = when {
        group.isHidden -> tokens.hairline
        isActiveFeedGroup -> tokens.accent.copy(alpha = 0.12f)
        else -> tokens.canvas
    }
    val tagInk = when {
        isActiveFeedGroup && !group.isHidden -> tokens.accent
        else -> tokens.inkSecondary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .folioRaisedSurface(
                shape = RoundedCornerShape(16.dp),
                backgroundColor = tokens.surface,
                borderColor = when {
                    isDragging -> tokens.accent
                    isActiveFeedGroup -> tokens.accent.copy(alpha = 0.38f)
                    else -> tokens.hairline
                },
                elevation = if (isDragging) 8.dp else 0.dp,
            )
            .then(
                if (canOpenDetail) {
                    Modifier.clickable(onClick = onOpenDetail)
                } else {
                    Modifier
                },
            )
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.DragHandle,
            contentDescription = "长按拖动排序",
            tint = if (isDragging) tokens.accent else tokens.inkSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(18.dp),
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (isActiveFeedGroup) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (group.isHidden) tokens.inkSecondary else tokens.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tagBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (isActiveFeedGroup && !group.isHidden) "当前" else tagText,
                        style = MaterialTheme.typography.labelSmall,
                        color = tagInk,
                        maxLines = 1,
                    )
                }
            }
            if (canOpenDetail) {
                Text(
                    text = "点击管理成员、改名或删除",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.inkSecondary,
                    maxLines = 1,
                )
            }
        }

        IconButton(enabled = group.canHide, onClick = onToggleHidden) {
            Icon(
                imageVector = if (group.isHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (group.isHidden) "取消隐藏" else "在动态页隐藏",
                tint = when {
                    !group.canHide -> tokens.inkSecondary.copy(alpha = 0.28f)
                    group.isHidden -> tokens.inkSecondary
                    else -> tokens.inkPrimary
                },
                modifier = Modifier.size(18.dp),
            )
        }
        if (canOpenDetail) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = tokens.inkSecondary.copy(alpha = 0.65f),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .size(18.dp),
            )
        } else {
            Spacer(modifier = Modifier.width(6.dp))
        }
    }
}

@Composable
private fun GroupMemberDetailLayer(
    group: TimelineGroup,
    editorState: GroupEditorUiState,
    onBack: () -> Unit,
    onOpenRename: () -> Unit,
    onOpenDelete: () -> Unit,
    onOpenAddMembers: () -> Unit,
    onRetryLoad: () -> Unit,
    onLoadMore: () -> Unit,
    onRemoveMember: (uid: String) -> Unit,
    onOpenUserProfile: (uid: String?, screenName: String?, seedUser: WeiboUser?) -> Unit,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = tokens.gutter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回分组列表",
                onClick = {
                    haptics.tick()
                    onBack()
                },
            )
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleLarge,
                color = tokens.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (group.canRenameOrDelete) {
                FolioCircleIconButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "重命名分组",
                    onClick = {
                        haptics.tick()
                        onOpenRename()
                    },
                )
                FolioCircleIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "删除分组",
                    contentColor = tokens.semanticRed,
                    onClick = {
                        haptics.tick()
                        onOpenDelete()
                    },
                )
            }
        }

        FolioHairlineDivider()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = tokens.gutter, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (editorState.membersLoading && editorState.members.isEmpty()) {
                    "当前成员"
                } else {
                    "当前成员 (${editorState.members.size}${if (editorState.membersHasMore) "+" else ""})"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary,
            )
            if (group.canManageMembers) {
                FolioTactilePillButton(
                    text = "添加成员",
                    accent = true,
                    leadingIcon = Icons.Rounded.GroupAdd,
                    height = 34.dp,
                    onClick = {
                        haptics.tick()
                        onOpenAddMembers()
                    },
                )
            }
        }

        when {
            editorState.membersLoading && editorState.members.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = tokens.accent)
                }
            }

            editorState.membersError != null && editorState.members.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(tokens.gutter),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = editorState.membersError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.inkSecondary,
                        )
                        FolioTactilePillButton(
                            text = "重试",
                            accent = true,
                            onClick = onRetryLoad,
                        )
                    }
                }
            }

            editorState.members.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(tokens.gutter),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (group.canManageMembers) {
                            "该分组暂无成员，点击右上角「添加成员」加入关注博主"
                        } else {
                            "暂无可展示的分组成员"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.inkSecondary,
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = tokens.gutter,
                        end = tokens.gutter,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(editorState.members, key = { it.user.uid }) { profile ->
                        val isRemoving = profile.user.uid in editorState.removingMemberUids
                        GroupMemberRow(
                            profile = profile,
                            canRemove = group.canManageMembers,
                            isRemoving = isRemoving,
                            onOpenProfile = {
                                onOpenUserProfile(profile.user.uid, profile.user.screenName, profile.user)
                            },
                            onRemove = { onRemoveMember(profile.user.uid) },
                        )
                    }
                    if (editorState.membersHasMore) {
                        item(key = "load_more_group_members") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (editorState.membersLoadingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = tokens.accent,
                                    )
                                } else {
                                    TextButton(onClick = onLoadMore) {
                                        Text("加载更多成员", color = tokens.searchBlue)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupMemberRow(
    profile: WeiboUserProfile,
    canRemove: Boolean,
    isRemoving: Boolean,
    onOpenProfile: () -> Unit,
    onRemove: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .folioRaisedSurface(
                shape = RoundedCornerShape(14.dp),
                backgroundColor = tokens.surface,
                borderColor = tokens.hairline,
            )
            .clickable(onClick = onOpenProfile)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(tokens.canvas)
                .border(0.75.dp, tokens.hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (profile.user.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = profile.user.avatarUrl,
                    contentDescription = profile.user.screenName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = profile.user.screenName.take(1),
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.inkPrimary,
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = profile.user.screenName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = tokens.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (profile.remark.isNotBlank()) {
                    Text(
                        text = "(${profile.remark})",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.searchBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (profile.user.description.isNotBlank()) {
                Text(
                    text = profile.user.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (canRemove) {
            if (isRemoving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = tokens.semanticRed,
                )
            } else {
                TextButton(onClick = onRemove) {
                    Text("移除", color = tokens.semanticRed)
                }
            }
        }
    }
}

@Composable
private fun GroupNameInputDialog(
    title: String,
    confirmLabel: String,
    value: String,
    isBusy: Boolean,
    errorText: String? = null,
    onValueChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val trimmed = value.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    placeholder = { Text("输入分组名称（最多 16 字）") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.semanticRed,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${trimmed.length}/16",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.inkSecondary,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && trimmed.isNotEmpty(),
                onClick = onConfirm,
            ) {
                Text(if (isBusy) "提交中..." else confirmLabel)
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddGroupMembersSheet(
    groupTitle: String,
    existingMemberUids: Set<String>,
    followings: List<WeiboUserProfile>,
    isLoading: Boolean,
    isLoadingMore: Boolean,
    hasMore: Boolean,
    errorMessage: String?,
    isSubmitting: Boolean,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onConfirmAdd: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var selectedUids by remember { mutableStateOf<Set<String>>(emptySet()) }

    val filtered = remember(followings, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            followings
        } else {
            followings.filter { profile ->
                profile.user.screenName.contains(q, ignoreCase = true) ||
                    profile.remark.contains(q, ignoreCase = true)
            }
        }
    }

    FolioModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.canvas,
        scrimColor = tokens.scrim,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { FolioSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = tokens.gutter)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FolioSheetHeader(
                title = "添加成员到「$groupTitle」",
                trailing = {
                    TextButton(
                        enabled = !isSubmitting && selectedUids.isNotEmpty(),
                        onClick = { onConfirmAdd(selectedUids.toList()) },
                    ) {
                        Text(
                            text = if (isSubmitting) "添加中..." else "添加(${selectedUids.size})",
                            color = if (!isSubmitting && selectedUids.isNotEmpty()) {
                                tokens.searchBlue
                            } else {
                                tokens.inkSecondary.copy(alpha = 0.45f)
                            },
                        )
                    }
                },
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = { Text("搜索我关注的博主昵称或备注") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            when {
                isLoading && followings.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = tokens.accent)
                    }
                }

                errorMessage != null && followings.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(errorMessage, color = tokens.inkSecondary)
                            TextButton(onClick = onRetry) {
                                Text("重试加载关注列表", color = tokens.searchBlue)
                            }
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (filtered.isEmpty()) {
                            item(key = "empty_search_followings") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = if (searchQuery.isBlank()) "暂无关注列表数据" else "未找到匹配的关注用户",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = tokens.inkSecondary,
                                    )
                                }
                            }
                        } else {
                            items(filtered, key = { it.user.uid }) { profile ->
                                val uid = profile.user.uid
                                val alreadyInGroup = uid in existingMemberUids
                                val checked = alreadyInGroup || uid in selectedUids
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !alreadyInGroup && !isSubmitting) {
                                            selectedUids = if (uid in selectedUids) {
                                                selectedUids - uid
                                            } else {
                                                selectedUids + uid
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !alreadyInGroup && !isSubmitting,
                                        onCheckedChange = { isChecked ->
                                            if (!alreadyInGroup) {
                                                selectedUids = if (isChecked) {
                                                    selectedUids + uid
                                                } else {
                                                    selectedUids - uid
                                                }
                                            }
                                        },
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(tokens.surface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (profile.user.avatarUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = profile.user.avatarUrl,
                                                contentDescription = profile.user.screenName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        } else {
                                            Text(
                                                text = profile.user.screenName.take(1),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = tokens.inkPrimary,
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = profile.user.screenName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (alreadyInGroup) tokens.inkSecondary else tokens.inkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (profile.remark.isNotBlank()) {
                                            Text(
                                                text = "备注：${profile.remark}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.searchBlue,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (alreadyInGroup) {
                                        Text(
                                            text = "已在分组",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = tokens.inkSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        if (hasMore) {
                            item(key = "load_more_followings") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isLoadingMore) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = tokens.accent,
                                        )
                                    } else {
                                        TextButton(onClick = onLoadMore) {
                                            Text("加载更多关注", color = tokens.searchBlue)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
