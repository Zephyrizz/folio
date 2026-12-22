package com.folio.feature.composer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.rememberFolioHaptics
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

internal fun computeLiveGridDropIndex(
    centerX: Float,
    centerY: Float,
    stepPx: Float,
    columns: Int,
    itemCount: Int,
): Int {
    if (itemCount <= 0 || columns <= 0 || stepPx <= 0f) return 0
    val targetCol = (centerX / stepPx).toInt().coerceIn(0, columns - 1)
    val targetRow = (centerY / stepPx).toInt().coerceAtLeast(0)
    return (targetRow * columns + targetCol).coerceIn(0, itemCount - 1)
}

internal fun moveItemInList(
    items: List<ComposerMediaItem>,
    fromIndex: Int,
    toIndex: Int,
): List<ComposerMediaItem> {
    if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) {
        return items
    }
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
}

/**
 * 3-column minimalist gallery media grid supporting up to 18 items with WeChat-style
 * real-time drag reordering: neighboring tiles smoothly slide aside while dragging.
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
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val currentOnMove by rememberUpdatedState(onMoveItem)
    val liveItems by rememberUpdatedState(items)

    var displayItems by remember { mutableStateOf(items) }
    var draggingItemId by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragTileTopLeft by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(items) {
        if (draggingItemId == null) {
            displayItems = items
        }
    }

    val liveDisplayItems by rememberUpdatedState(displayItems)
    val showAddTile = displayItems.size < maxCount
    val totalSlots = displayItems.size + if (showAddTile) 1 else 0
    val columns = 3
    val rows = ceil(totalSlots / columns.toFloat()).toInt().coerceAtLeast(1)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val spacingPx = with(density) { 6.dp.toPx() }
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
                            val liveList = liveDisplayItems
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
                                haptics.confirm()
                                draggingItemId = liveList[hitIndex].id
                                dragStartIndex = hitIndex
                                dragCurrentIndex = hitIndex
                                dragTileTopLeft = Offset(col * stepPx, row * stepPx)
                            }
                        },
                        onDrag = { change, dragAmount ->
                            if (draggingItemId == null) return@detectDragGesturesAfterLongPress
                            change.consume()
                            dragTileTopLeft += dragAmount
                            val liveList = liveDisplayItems
                            if (liveList.isEmpty()) return@detectDragGesturesAfterLongPress
                            val candidate = computeLiveGridDropIndex(
                                centerX = dragTileTopLeft.x + cellSizePx / 2f,
                                centerY = dragTileTopLeft.y + cellSizePx / 2f,
                                stepPx = stepPx,
                                columns = columns,
                                itemCount = liveList.size,
                            )
                            if (candidate != dragCurrentIndex && dragCurrentIndex in liveList.indices) {
                                displayItems = moveItemInList(liveList, dragCurrentIndex, candidate)
                                dragCurrentIndex = candidate
                                haptics.tick()
                            }
                        },
                        onDragEnd = {
                            val from = dragStartIndex
                            val to = dragCurrentIndex
                            val latestItems = liveItems
                            draggingItemId = null
                            dragStartIndex = -1
                            dragCurrentIndex = -1
                            dragTileTopLeft = Offset.Zero
                            if (from != to && from in latestItems.indices && to in latestItems.indices) {
                                currentOnMove(from, to)
                            }
                        },
                        onDragCancel = {
                            draggingItemId = null
                            dragStartIndex = -1
                            dragCurrentIndex = -1
                            dragTileTopLeft = Offset.Zero
                            displayItems = liveItems
                        },
                    )
                },
        ) {
            val isDragActive = draggingItemId != null
            val tileShape = RoundedCornerShape(10.dp)

            displayItems.forEachIndexed { index, item ->
                key(item.id) {
                    val isBeingDragged = draggingItemId == item.id
                    val targetX = ((index % columns) * stepPx).roundToInt()
                    val targetY = ((index / columns) * stepPx).roundToInt()
                    val animatedOffset by animateIntOffsetAsState(
                        targetValue = IntOffset(targetX, targetY),
                        animationSpec = tween(durationMillis = 200, easing = FolioEaseOut),
                        label = "mediaGridTileOffset",
                    )

                    if (isBeingDragged) {
                        // Subtle recessed placeholder showing the live insertion slot
                        Box(
                            modifier = Modifier
                                .offset { animatedOffset }
                                .size(cellSizeDp)
                                .clip(tileShape)
                                .background(tokens.surface.copy(alpha = 0.72f))
                                .border(0.75.dp, tokens.hairlineStrong, tileShape),
                        )
                    } else {
                        MediaGridTile(
                            item = item,
                            index = index,
                            cellSizeDp = cellSizeDp,
                            offset = animatedOffset,
                            isDragging = false,
                            dragInteractionActive = isDragActive,
                            onEditClick = { onEditItem(item) },
                            onRemoveClick = { onRemoveItem(item) },
                        )
                    }
                }
            }

            if (showAddTile) {
                val addIndex = displayItems.size
                val addOffset by animateIntOffsetAsState(
                    targetValue = IntOffset(
                        x = ((addIndex % columns) * stepPx).roundToInt(),
                        y = ((addIndex / columns) * stepPx).roundToInt(),
                    ),
                    animationSpec = tween(durationMillis = 200, easing = FolioEaseOut),
                    label = "mediaGridAddOffset",
                )

                Box(
                    modifier = Modifier
                        .offset { addOffset }
                        .size(cellSizeDp)
                        .alpha(if (isDragActive) 0.45f else 1f)
                        .clip(tileShape)
                        .background(tokens.surface)
                        .border(0.75.dp, tokens.hairlineStrong, tileShape)
                        .clickable(enabled = !isDragActive, onClick = onAddClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "添加媒体",
                        tint = tokens.inkSecondary,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            // Floating dragged overlay rendered last so it stays above every slot without jumping
            val activeItem = draggingItemId?.let { id -> displayItems.firstOrNull { it.id == id } }
            if (activeItem != null) {
                MediaGridTile(
                    item = activeItem,
                    index = dragCurrentIndex.coerceAtLeast(0),
                    cellSizeDp = cellSizeDp,
                    offset = IntOffset(dragTileTopLeft.x.roundToInt(), dragTileTopLeft.y.roundToInt()),
                    isDragging = true,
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
    offset: IntOffset,
    isDragging: Boolean,
    dragInteractionActive: Boolean,
    onEditClick: () -> Unit,
    onRemoveClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val tileShape = RoundedCornerShape(10.dp)
    val scale by animateFloatAsState(
        targetValue = if (isDragging) 1.06f else 1f,
        animationSpec = tween(durationMillis = 160, easing = FolioEaseOut),
        label = "mediaTileDragScale",
    )

    Box(
        modifier = Modifier
            .offset { offset }
            .size(cellSizeDp)
            .zIndex(if (isDragging) 20f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (isDragging) 18f else 0f
                shape = tileShape
            }
            .clip(tileShape)
            .background(tokens.surface)
            .border(
                width = if (isDragging) 1.25.dp else 0.75.dp,
                color = if (isDragging) tokens.accent else tokens.hairline,
                shape = tileShape,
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
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        if (!dragInteractionActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f))
                    .clickable(onClick = onRemoveClick),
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
