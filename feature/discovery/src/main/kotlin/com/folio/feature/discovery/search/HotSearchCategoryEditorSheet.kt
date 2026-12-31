package com.folio.feature.discovery.search

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import com.folio.core.ui.FolioMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.folio.core.database.HotSearchCategoryConfig
import com.folio.core.network.HotSearchCategory
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.FolioSheetHeader
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.rememberFolioHaptics

/**
 * Half-sheet editor for hot search sub-channels, mirroring the homepage "编辑分组"
 * interaction: long-press to lift and drag-reorder, tap the eye icon to hide or restore.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HotSearchCategoryEditorSheet(
    categories: List<HotSearchCategoryConfig>,
    selectedCategory: HotSearchCategory,
    onCommitOrder: (List<HotSearchCategoryConfig>) -> Unit,
    onToggleHidden: (String) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val density = LocalDensity.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()

    var orderedItems by remember { mutableStateOf(categories) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(categories, draggingId) {
        if (draggingId == null) {
            orderedItems = categories
        }
    }

    val enabledCount = orderedItems.count { it.enabled }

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
                title = "编辑热搜栏目",
                trailing = {
                    TextButton(
                        onClick = {
                            haptics.confirm()
                            onResetDefault()
                        },
                    ) {
                        Text("恢复默认", color = tokens.searchBlue)
                    }
                },
            )

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .pointerInput(Unit) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val hit = listState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                    val key = item.key as? String ?: return@firstOrNull false
                                    offset.y.toInt() in item.offset..(item.offset + item.size) &&
                                        orderedItems.any { it.id == key }
                                }
                                val hitId = hit?.key as? String
                                if (hitId != null) {
                                    draggingId = hitId
                                    draggingOffsetY = 0f
                                    haptics.confirm()
                                }
                            },
                            onDrag = { change, dragAmount ->
                                val activeId = draggingId ?: return@detectDragGesturesAfterLongPress
                                change.consume()
                                draggingOffsetY += dragAmount.y

                                val visible = listState.layoutInfo.visibleItemsInfo
                                val currentItem = visible.firstOrNull { it.key == activeId }
                                    ?: return@detectDragGesturesAfterLongPress
                                val currentIdx = orderedItems.indexOfFirst { it.id == activeId }
                                if (currentIdx < 0) return@detectDragGesturesAfterLongPress

                                val currentCenterY = currentItem.offset + currentItem.size / 2f + draggingOffsetY
                                if (draggingOffsetY > 0f && currentIdx < orderedItems.lastIndex) {
                                    val nextId = orderedItems[currentIdx + 1].id
                                    val nextItem = visible.firstOrNull { it.key == nextId }
                                    if (nextItem != null && currentCenterY > nextItem.offset + nextItem.size / 2f) {
                                        val mutable = orderedItems.toMutableList()
                                        val moved = mutable.removeAt(currentIdx)
                                        mutable.add(currentIdx + 1, moved)
                                        orderedItems = mutable
                                        val newTop = nextItem.offset + nextItem.size - currentItem.size
                                        draggingOffsetY -= (newTop - currentItem.offset).toFloat()
                                        haptics.tick()
                                    }
                                } else if (draggingOffsetY < 0f && currentIdx > 0) {
                                    val prevId = orderedItems[currentIdx - 1].id
                                    val prevItem = visible.firstOrNull { it.key == prevId }
                                    if (prevItem != null && currentCenterY < prevItem.offset + prevItem.size / 2f) {
                                        val mutable = orderedItems.toMutableList()
                                        val moved = mutable.removeAt(currentIdx)
                                        mutable.add(currentIdx - 1, moved)
                                        orderedItems = mutable
                                        draggingOffsetY += (currentItem.offset - prevItem.offset).toFloat()
                                        haptics.tick()
                                    }
                                }
                            },
                            onDragEnd = {
                                if (draggingId != null) {
                                    onCommitOrder(orderedItems)
                                    draggingId = null
                                    draggingOffsetY = 0f
                                }
                            },
                            onDragCancel = {
                                draggingId = null
                                draggingOffsetY = 0f
                                orderedItems = categories
                            },
                        )
                    },
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(orderedItems, key = { it.id }) { config ->
                    val category = HotSearchCategory.fromId(config.id) ?: return@items
                    val isDragging = config.id == draggingId
                    val isActive = category == selectedCategory && config.enabled
                    val isLastVisible = config.enabled && enabledCount <= 1

                    val liftScale by animateFloatAsState(
                        targetValue = if (isDragging) 1.03f else 1f,
                        animationSpec = FolioMotion.pressSpring(),
                        label = "hotCategoryLiftScale",
                    )
                    val liftElevation by animateDpAsState(
                        targetValue = if (isDragging) 12.dp else 0.dp,
                        animationSpec = FolioMotion.pressDpSpring(),
                        label = "hotCategoryLiftElevation",
                    )
                    val liftShadowPx = with(density) { liftElevation.toPx() }

                    HotSearchCategoryEditorRow(
                        label = category.label,
                        enabled = config.enabled,
                        isActive = isActive,
                        isLastVisible = isLastVisible,
                        isDragging = isDragging,
                        onToggleHidden = {
                            haptics.tick()
                            onToggleHidden(config.id)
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

                item(key = "hot_category_editor_footer_note") {
                    Text(
                        text = "长按栏目浮起后可上下拖动排序，点按眼睛图标隐藏或恢复显示。",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.inkSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HotSearchCategoryEditorRow(
    label: String,
    enabled: Boolean,
    isActive: Boolean,
    isLastVisible: Boolean,
    isDragging: Boolean,
    onToggleHidden: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = FolioDesign.tokens
    val tagText = when {
        !enabled -> "已隐藏"
        isActive -> "当前"
        else -> null
    }
    val tagBg = when {
        !enabled -> tokens.hairline
        isActive -> tokens.accent.copy(alpha = 0.12f)
        else -> tokens.canvas
    }
    val tagInk = when {
        isActive -> tokens.accent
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
                    isActive -> tokens.accent.copy(alpha = 0.38f)
                    else -> tokens.hairline
                },
                elevation = if (isDragging) 8.dp else 0.dp,
            )
            .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.DragHandle,
            contentDescription = "长按拖动排序",
            tint = if (isDragging) tokens.accent else tokens.inkSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(18.dp),
        )

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (!enabled) tokens.inkSecondary else tokens.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (tagText != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(tagBg)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = tagText,
                        style = MaterialTheme.typography.labelSmall,
                        color = tagInk,
                        maxLines = 1,
                    )
                }
            }
        }

        IconButton(onClick = onToggleHidden) {
            Icon(
                imageVector = if (!enabled) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (!enabled) "恢复显示" else "隐藏栏目",
                tint = when {
                    isLastVisible -> tokens.inkSecondary.copy(alpha = 0.28f)
                    !enabled -> tokens.inkSecondary
                    else -> tokens.inkPrimary
                },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
