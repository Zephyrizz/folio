package com.folio.feature.composer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * 3-column media grid supporting up to 18 mixed media items and long-press drag reordering.
 * Dragging highlights the target slot without mutating the list until finger release.
 */
@Composable
fun DraggableMediaGrid(
    items: List<ComposerMediaItem>,
    maxCount: Int = ComposerLogic.MAX_MEDIA_COUNT,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveItem: (ComposerMediaItem) -> Unit,
    onEditItem: (ComposerMediaItem) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val currentItems by rememberUpdatedState(items)

    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var hoverTargetIndex by remember { mutableStateOf<Int?>(null) }
    var dragDelta by remember { mutableStateOf(Offset.Zero) }

    val showAddTile = items.size < maxCount
    val totalSlots = items.size + if (showAddTile) 1 else 0
    val columns = 3
    val rows = ceil(totalSlots / columns.toFloat()).toInt().coerceAtLeast(1)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val spacingPx = with(density) { 8.dp.toPx() }
        val cellSizePx = ((constraints.maxWidth - spacingPx * (columns - 1)) / columns).coerceAtLeast(64f)
        val cellSizeDp = with(density) { cellSizePx.toDp() }
        val totalHeightDp = with(density) { (rows * cellSizePx + (rows - 1) * spacingPx).toDp() }
        val stepPx = cellSizePx + spacingPx

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp)
                .pointerInput(cellSizePx, stepPx) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startOffset ->
                            val liveList = currentItems
                            if (liveList.isEmpty()) return@detectDragGesturesAfterLongPress
                            val col = (startOffset.x / stepPx).toInt().coerceIn(0, columns - 1)
                            val row = (startOffset.y / stepPx).toInt().coerceAtLeast(0)
                            val localX = startOffset.x - col * stepPx
                            val localY = startOffset.y - row * stepPx
                            val hitIndex = row * columns + col
                            if (localX in 0f..cellSizePx &&
                                localY in 0f..cellSizePx &&
                                hitIndex in liveList.indices
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                draggingIndex = hitIndex
                                hoverTargetIndex = hitIndex
                                dragDelta = Offset.Zero
                            }
                        },
                        onDrag = { change, dragAmount ->
                            val activeIdx = draggingIndex ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            dragDelta += dragAmount
                            val liveList = currentItems
                            if (liveList.isEmpty()) return@detectDragGesturesAfterLongPress
                            val startCol = activeIdx % columns
                            val startRow = activeIdx / columns
                            val centerX = startCol * stepPx + cellSizePx / 2f + dragDelta.x
                            val centerY = startRow * stepPx + cellSizePx / 2f + dragDelta.y
                            val targetCol = (centerX / stepPx).toInt().coerceIn(0, columns - 1)
                            val targetRow = (centerY / stepPx).toInt().coerceAtLeast(0)
                            val candidate = (targetRow * columns + targetCol).coerceIn(0, liveList.lastIndex)
                            if (candidate != hoverTargetIndex) {
                                hoverTargetIndex = candidate
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val from = draggingIndex
                            val to = hoverTargetIndex
                            draggingIndex = null
                            hoverTargetIndex = null
                            dragDelta = Offset.Zero
                            if (from != null && to != null && from != to &&
                                from in currentItems.indices && to in currentItems.indices
                            ) {
                                onMoveItem(from, to)
                            }
                        },
                        onDragCancel = {
                            draggingIndex = null
                            hoverTargetIndex = null
                            dragDelta = Offset.Zero
                        },
                    )
                },
        ) {
            items.forEachIndexed { index, item ->
                key(item.id) {
                    val isBeingDragged = draggingIndex == index
                    val isHoverTarget = draggingIndex != null &&
                        hoverTargetIndex == index &&
                        draggingIndex != index
                    val baseRow = index / columns
                    val baseCol = index % columns
                    val baseX = baseCol * stepPx
                    val baseY = baseRow * stepPx

                    if (isBeingDragged) {
                        // Ghost slot at original position while dragging
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(baseX.roundToInt(), baseY.roundToInt()) }
                                .size(cellSizeDp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f))
                                .border(
                                    width = 1.5.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp),
                                ),
                        )
                    } else {
                        MediaGridTile(
                            item = item,
                            index = index,
                            cellSizeDp = cellSizeDp,
                            offsetX = baseX,
                            offsetY = baseY,
                            isDragging = false,
                            isHoverTarget = isHoverTarget,
                            dragInteractionActive = draggingIndex != null,
                            onEditClick = { onEditItem(item) },
                            onRemoveClick = { onRemoveItem(item) },
                        )
                    }
                }
            }

            if (showAddTile) {
                val addIndex = items.size
                val addRow = addIndex / columns
                val addCol = addIndex % columns
                val addX = addCol * stepPx
                val addY = addRow * stepPx

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .offset { IntOffset(addX.roundToInt(), addY.roundToInt()) }
                        .size(cellSizeDp)
                        .alpha(if (draggingIndex != null) 0.5f else 1f)
                        .clickable(enabled = draggingIndex == null, onClick = onAddClick),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = "添加媒体",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = "${items.size}/$maxCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Floating dragged overlay rendered last so it stays above all slots
            val activeIdx = draggingIndex
            val activeItem = activeIdx?.let { items.getOrNull(it) }
            if (activeIdx != null && activeItem != null) {
                val baseX = (activeIdx % columns) * stepPx
                val baseY = (activeIdx / columns) * stepPx
                MediaGridTile(
                    item = activeItem,
                    index = hoverTargetIndex ?: activeIdx,
                    cellSizeDp = cellSizeDp,
                    offsetX = baseX + dragDelta.x,
                    offsetY = baseY + dragDelta.y,
                    isDragging = true,
                    isHoverTarget = false,
                    dragInteractionActive = true,
                    onEditClick = {},
                    onRemoveClick = {},
                )
            }
        }
    }
}

@Composable
private fun MediaGridTile(
    item: ComposerMediaItem,
    index: Int,
    cellSizeDp: Dp,
    offsetX: Float,
    offsetY: Float,
    isDragging: Boolean,
    isHoverTarget: Boolean,
    dragInteractionActive: Boolean,
    onEditClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .size(cellSizeDp)
            .zIndex(if (isDragging) 20f else if (isHoverTarget) 5f else 0f)
            .graphicsLayer {
                scaleX = if (isDragging) 1.07f else if (isHoverTarget) 0.96f else 1f
                scaleY = if (isDragging) 1.07f else if (isHoverTarget) 0.96f else 1f
                shadowElevation = if (isDragging) 18f else 0f
            }
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(
                if (isHoverTarget) {
                    Modifier.border(
                        width = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(12.dp),
                    )
                } else {
                    Modifier
                },
            )
            .clickable(enabled = !dragInteractionActive, onClick = onEditClick),
    ) {
        AsyncImage(
            model = File(item.localPath),
            contentDescription = "已选媒体 ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (item.type == ComposerMediaType.VIDEO) {
            Icon(
                imageVector = Icons.Rounded.PlayCircleFilled,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp),
            )
        }

        // Top-left order index badge (1..18)
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (isDragging) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.58f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(5.dp),
        ) {
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }

        if (!dragInteractionActive) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clickable(onClick = onRemoveClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "移除",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        if (isHoverTarget) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp),
            ) {
                Text(
                    text = "松手移至第 ${index + 1} 位",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        } else {
            val typeTag = when (item.type) {
                ComposerMediaType.GIF -> "GIF"
                ComposerMediaType.LIVE_PHOTO -> "LIVE"
                ComposerMediaType.VIDEO -> ComposerMediaStorage.formatDuration(item.durationMs)
                ComposerMediaType.IMAGE -> null
            }
            if (typeTag != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (item.type == ComposerMediaType.LIVE_PHOTO) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                    } else {
                        Color.Black.copy(alpha = 0.65f)
                    },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp),
                ) {
                    Text(
                        text = typeTag,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            } else if (!isDragging) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.52f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑图片",
                        tint = Color.White,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(12.dp),
                    )
                }
            }
        }
    }
}
