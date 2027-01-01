package com.folio.feature.timeline.detail

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as lazyGridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.folio.core.database.StatusHistoryEntity
import com.folio.core.database.UserHistoryEntity
import com.folio.core.network.TranslateTargetLanguage
import com.folio.core.network.WeiboComment
import com.folio.core.network.WeiboEditHistoryItem
import com.folio.core.network.WeiboEmojiCacheManager
import com.folio.core.network.WeiboEmojiRegistry
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboTimeFormatter
import com.folio.core.network.WeiboUser
import com.folio.core.ui.FolioAuthorBadgePill
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPageTransitionMath
import com.folio.core.ui.FolioPagedEmojiPicker
import com.folio.core.ui.FolioPredictiveBackEffect
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.WeiboRichText
import com.folio.core.ui.XLikeActionCounter
import com.folio.core.ui.rememberDownsampledImageRequest
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.folioRecessedWell
import com.folio.core.ui.rememberFolioHaptics
import com.folio.feature.media.MediaStoreSaver
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditHistorySheet(
    items: List<WeiboEditHistoryItem>,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
) {
    FolioModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "编辑历史对照",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            when {
                isLoading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
                !errorMessage.isNullOrBlank() && items.isEmpty() -> Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                else -> {
                    val chronological = remember(items) { items.sortedBy { it.version } }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 440.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(chronological) { idx, entry ->
                            val prev = chronological.getOrNull(idx - 1)
                            val segments = remember(entry, prev) {
                                if (prev == null) {
                                    listOf(DiffSegment(entry.textPlain, DiffOp.UNCHANGED))
                                } else {
                                    EditHistoryDiff.computeSegments(prev.textPlain, entry.textPlain)
                                }
                            }
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = if (idx == 0) "初始版本 v${entry.version}" else "第 ${entry.version} 版修改",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = buildString {
                                                append(entry.editedAt)
                                                if (entry.picCount > 0) append(" · ${entry.picCount}图")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val annotated = buildAnnotatedString {
                                        segments.forEach { seg ->
                                            when (seg.op) {
                                                DiffOp.UNCHANGED -> append(seg.text)
                                                DiffOp.ADDED -> withStyle(
                                                    SpanStyle(
                                                        background = Color(0xFF1B873F).copy(alpha = 0.22f),
                                                        color = Color(0xFF146C2E),
                                                        fontWeight = FontWeight.SemiBold,
                                                    ),
                                                ) {
                                                    append(seg.text)
                                                }
                                                DiffOp.REMOVED -> withStyle(
                                                    SpanStyle(
                                                        background = Color(0xFFB3261E).copy(alpha = 0.16f),
                                                        color = Color(0xFFB3261E),
                                                        textDecoration = TextDecoration.LineThrough,
                                                    ),
                                                ) {
                                                    append(seg.text)
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = annotated,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

internal fun shouldDismissInWindowSheet(
    dragOffsetPx: Float,
    sheetHeightPx: Float,
    velocityPxPerSec: Float,
    minDragDistancePx: Float,
    minVelocityPxPerSec: Float,
): Boolean {
    if (velocityPxPerSec >= minVelocityPxPerSec) return true
    if (sheetHeightPx <= 0f) return dragOffsetPx >= minDragDistancePx
    val threshold = minOf(sheetHeightPx * 0.28f, minDragDistancePx)
    return dragOffsetPx >= threshold
}

/**
 * Computes the vertical translation for the in-window [SubCommentsSheet] while keeping
 * predictive-back drag -> commit/cancel handoffs strictly frame-continuous (zero snap-back jump).
 */
internal fun computeSubCommentsSheetTranslationY(
    sheetHeightPx: Float,
    openProgress: Float,
    dragOffsetPx: Float,
    predBackProgress: Float,
    isDismissing: Boolean,
    dismissStartPredBackProgress: Float,
): Float {
    val h = sheetHeightPx.coerceAtLeast(1f)
    val op = openProgress.coerceIn(0f, 1f)
    val drag = dragOffsetPx.coerceAtLeast(0f)
    if (isDismissing && dismissStartPredBackProgress > 0f) {
        val startOffset = dismissStartPredBackProgress.coerceIn(0f, 1f) * h * 0.42f
        val dismissFraction = (1f - op).coerceIn(0f, 1f)
        return startOffset + dismissFraction * (h - startOffset) + drag
    }
    val pred = predBackProgress.coerceIn(0f, 1f)
    return (1f - op) * h + drag + pred * h * 0.42f
}

@Composable
fun SubCommentsSheet(
    rootComment: WeiboComment,
    subComments: List<WeiboComment>,
    statusAuthor: WeiboUser? = null,
    anchorCommentId: String? = null,
    isLoading: Boolean,
    hasMore: Boolean,
    loadMoreError: String? = null,
    currentAccountAvatarUrl: String? = null,
    currentAccountName: String? = null,
    isSubmitting: Boolean = false,
    commentSentEpoch: Long = 0L,
    isPageForeground: Boolean = true,
    onLoadMore: () -> Unit,
    onSubmitReply: (target: WeiboComment, text: String, alsoRepost: Boolean) -> Unit = { _, _, _ -> },
    onOpenFullReplyComposer: ((target: WeiboComment, draft: String) -> Unit)? = null,
    onLikeClick: (WeiboComment) -> Unit = {},
    onCommentLongPress: (WeiboComment) -> Unit,
    onOpenPic: (WeiboMediaItem) -> Unit = {},
    onUserClick: (WeiboUser) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onTopicClick: (String) -> Unit = {},
    onLinkClick: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val navBarBottomDp = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    val fallbackSheetHeightPx = with(density) { 640.dp.toPx() }
    val dismissDistancePx = with(density) { 140.dp.toPx() }
    val dismissVelocityPxPerSec = with(density) { 900.dp.toPx() }

    val openProgress = remember(rootComment.id) { Animatable(0f) }
    val dragOffsetPx = remember(rootComment.id) { Animatable(0f) }
    val predBackReturnAnim = remember(rootComment.id) { Animatable(0f) }
    var isDraggingPredBack by remember(rootComment.id) { mutableStateOf(false) }
    var livePredBackProgress by remember(rootComment.id) { mutableFloatStateOf(0f) }
    var dismissStartPredBackProgress by remember(rootComment.id) { mutableFloatStateOf(0f) }
    var predBackCancelPendingSnap by remember(rootComment.id) { mutableStateOf(false) }
    var pendingCancelPredBackProgress by remember(rootComment.id) { mutableFloatStateOf(0f) }
    var lastCancelledPredBackProgress by remember(rootComment.id) { mutableFloatStateOf(0f) }
    var lastCancelledPredBackAtMs by remember(rootComment.id) { mutableLongStateOf(0L) }
    var sheetHeightPx by remember(rootComment.id) { mutableFloatStateOf(0f) }
    var isDismissing by remember(rootComment.id) { mutableStateOf(false) }

    val subHighlightAlpha = remember(rootComment.id) { Animatable(0f) }
    var triggeredSubFlash by remember(rootComment.id) { mutableStateOf<String?>(null) }
    var activeSubFlashTrigger by remember(rootComment.id) { mutableStateOf<String?>(null) }
    var sheetEntered by remember(rootComment.id) { mutableStateOf(false) }

    var subExpanded by remember(rootComment.id) { mutableStateOf(false) }
    var subReplyTarget by remember(rootComment.id) { mutableStateOf(rootComment) }
    var subDraftText by remember(rootComment.id) { mutableStateOf("") }
    var subAlsoRepost by remember(rootComment.id) { mutableStateOf(false) }
    val subBackdropLayer = rememberGraphicsLayer()
    var subStageOffset by remember { mutableStateOf(Offset.Zero) }

    fun effectiveHeight(measuredPx: Float): Float =
        if (measuredPx > 1f) measuredPx else if (sheetHeightPx > 1f) sheetHeightPx else fallbackSheetHeightPx

    fun currentPredBackProgress(): Float = when {
        isDraggingPredBack -> livePredBackProgress
        predBackCancelPendingSnap -> pendingCancelPredBackProgress
        else -> predBackReturnAnim.value
    }.coerceIn(0f, 1f)

    fun sheetTranslationYPx(measuredPx: Float): Float =
        computeSubCommentsSheetTranslationY(
            sheetHeightPx = effectiveHeight(measuredPx),
            openProgress = openProgress.value,
            dragOffsetPx = dragOffsetPx.value,
            predBackProgress = currentPredBackProgress(),
            isDismissing = isDismissing,
            dismissStartPredBackProgress = dismissStartPredBackProgress,
        )

    fun requestDismiss(fromDrag: Boolean = false, predBackCommitProgress: Float = 0f) {
        if (isDismissing) return
        val clampedCommitP = predBackCommitProgress.coerceIn(0f, 1f)
        dismissStartPredBackProgress = clampedCommitP
        isDismissing = true
        isDraggingPredBack = false
        predBackCancelPendingSnap = false
        livePredBackProgress = 0f
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        subExpanded = false
        scope.launch {
            if (fromDrag && sheetHeightPx > 1f) {
                dragOffsetPx.animateTo(sheetHeightPx, FolioMotion.modalFloatSpring())
            } else {
                val launchVelocity = if (clampedCommitP > 0f) {
                    -FolioMotion.GestureDismissLaunchVelocity
                } else {
                    -FolioMotion.ModalLaunchVelocity
                }
                openProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = FolioMotion.modalFloatSpring(),
                    initialVelocity = launchVelocity,
                )
            }
            onDismiss()
        }
    }

    LaunchedEffect(rootComment.id) {
        openProgress.snapTo(0f)
        openProgress.animateTo(
            targetValue = 1f,
            animationSpec = FolioMotion.modalFloatSpring(),
            initialVelocity = FolioMotion.ModalLaunchVelocity,
        )
        delay(120L)
        sheetEntered = true
    }

    LaunchedEffect(commentSentEpoch) {
        if (commentSentEpoch > 0L) {
            subDraftText = ""
            subAlsoRepost = false
            subReplyTarget = rootComment
            subExpanded = false
        }
    }

    LaunchedEffect(activeSubFlashTrigger) {
        if (activeSubFlashTrigger == null) return@LaunchedEffect
        try {
            delay(100L)
            subHighlightAlpha.snapTo(0f)
            subHighlightAlpha.animateTo(1f, tween(durationMillis = FolioMotion.DurationHighlightIn, easing = FolioEaseOut))
            delay(320L)
            subHighlightAlpha.animateTo(0f, tween(durationMillis = FolioMotion.DurationHighlightOut, easing = FolioEaseOut))
        } finally {
            if (subHighlightAlpha.value > 0f) {
                subHighlightAlpha.snapTo(0f)
            }
        }
    }

    FolioPredictiveBackEffect(
        enabled = isPageForeground && !subExpanded && !isDismissing,
        onProgress = { progress, _, _ ->
            predBackCancelPendingSnap = false
            isDraggingPredBack = true
            livePredBackProgress = progress.coerceIn(0f, 1f)
        },
        onCancel = {
            val startP = livePredBackProgress.coerceIn(0f, 1f)
            lastCancelledPredBackProgress = startP
            lastCancelledPredBackAtMs = SystemClock.uptimeMillis()
            pendingCancelPredBackProgress = startP
            predBackCancelPendingSnap = true
            isDraggingPredBack = false
            livePredBackProgress = 0f
            scope.launch {
                predBackReturnAnim.snapTo(startP)
                predBackCancelPendingSnap = false
                predBackReturnAnim.animateTo(0f, FolioMotion.modalFloatSpring())
            }
        },
        onCommit = {
            val elapsedSinceCancel = if (lastCancelledPredBackAtMs > 0L) {
                SystemClock.uptimeMillis() - lastCancelledPredBackAtMs
            } else {
                Long.MAX_VALUE
            }
            val commitP = FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = isDraggingPredBack,
                liveProgress = livePredBackProgress,
                returnAnimProgress = if (predBackCancelPendingSnap) {
                    pendingCancelPredBackProgress
                } else {
                    predBackReturnAnim.value
                },
                recentCancelledProgress = lastCancelledPredBackProgress,
                elapsedSinceCancelMs = elapsedSinceCancel,
            )
            requestDismiss(fromDrag = false, predBackCommitProgress = commitP)
        },
    )

    val openReplyTarget: (WeiboComment) -> Unit = { target ->
        subReplyTarget = target
        subExpanded = true
    }

    // In-window overlay stays mounted behind pushed routes (no vanish/re-open on returning from profiles).
    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim synced directly to sheet open/drag/predictive-back progress in draw phase
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val h = effectiveHeight(sheetHeightPx)
                    val dragFrac = if (h > 1f) (dragOffsetPx.value / h).coerceIn(0f, 1f) else 0f
                    val predP = if (isDismissing && dismissStartPredBackProgress > 0f) {
                        dismissStartPredBackProgress.coerceIn(0f, 1f)
                    } else {
                        currentPredBackProgress()
                    }
                    val vis = (openProgress.value * (1f - dragFrac) * (1f - predP * 0.65f)).coerceIn(0f, 1f)
                    if (vis > 0.001f) {
                        drawRect(tokens.scrim.copy(alpha = tokens.scrim.alpha * vis))
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !isDismissing,
                    onClick = {
                        if (!subExpanded) {
                            requestDismiss()
                        }
                    },
                ),
        )

        // Sheet surface anchored at bottom; top drag zone is strictly handle + header + root author comment.
        val sheetShape = remember { RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp) }
        val subCanvasColor = tokens.canvas
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .padding(top = 48.dp)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    sheetHeightPx = size.height.toFloat().coerceAtLeast(1f)
                }
                .graphicsLayer {
                    translationY = sheetTranslationYPx(size.height)
                }
                .clip(sheetShape)
                .background(subCanvasColor)
                .pointerInput(Unit) { detectTapGestures { } }
                .onGloballyPositioned { coords -> subStageOffset = coords.positionInRoot() }
                .drawWithContent {
                    subBackdropLayer.record {
                        drawRect(subCanvasColor)
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(subBackdropLayer)
                }
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // ONLY this top region (drag handle + header + root author comment) allows pull-down-to-dismiss.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        orientation = Orientation.Vertical,
                        enabled = !subExpanded && !isDismissing,
                        state = rememberDraggableState { delta ->
                            scope.launch {
                                dragOffsetPx.snapTo((dragOffsetPx.value + delta).coerceAtLeast(0f))
                            }
                        },
                        onDragStopped = { velocity ->
                            if (shouldDismissInWindowSheet(
                                    dragOffsetPx = dragOffsetPx.value,
                                    sheetHeightPx = sheetHeightPx,
                                    velocityPxPerSec = velocity,
                                    minDragDistancePx = dismissDistancePx,
                                    minVelocityPxPerSec = dismissVelocityPxPerSec,
                                )
                            ) {
                                requestDismiss(fromDrag = true)
                            } else {
                                scope.launch {
                                    dragOffsetPx.animateTo(0f, FolioMotion.modalFloatSpring())
                                }
                            }
                        },
                    )
                    .padding(horizontal = tokens.gutter),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    FolioSheetHandle()
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "评论楼中楼 (${maxOf(rootComment.totalSubCommentsCount, subComments.size)} 条回复)",
                        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.inkPrimary,
                    )
                    TextButton(onClick = { openReplyTarget(rootComment) }) {
                        Text("回复楼主", color = tokens.searchBlue)
                    }
                }

                SubCommentItemRow(
                    comment = rootComment,
                    statusAuthor = statusAuthor,
                    onClick = { openReplyTarget(rootComment) },
                    onLikeClick = { onLikeClick(rootComment) },
                    onLongPress = { onCommentLongPress(rootComment) },
                    onOpenPic = onOpenPic,
                    onUserClick = onUserClick,
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                    onLinkClick = onLinkClick,
                )
            }

            FolioHairlineDivider(modifier = Modifier.padding(horizontal = tokens.gutter))

            // Lower sub-comments zone is completely detached from sheet pull-down-to-dismiss.
            Box(modifier = Modifier.fillMaxWidth()) {
                when {
                    isLoading && subComments.isEmpty() -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = tokens.gutter),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                        Spacer(modifier = Modifier.height(navBarBottomDp + 72.dp))
                    }
                    subComments.isEmpty() -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = tokens.gutter),
                    ) {
                        Text(
                            text = "暂无更多楼中楼回复",
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.inkSecondary,
                            modifier = Modifier.padding(vertical = 20.dp),
                        )
                        Spacer(modifier = Modifier.height(navBarBottomDp + 72.dp))
                    }
                    else -> {
                        val subListState = rememberLazyListState()
                        val dedupedSubComments = remember(rootComment.id, rootComment.picItem, subComments) {
                            deduplicateSubCommentPictures(rootComment, subComments)
                        }
                        var lastScrolledSubAnchor by remember(rootComment.id) { mutableStateOf<String?>(null) }
                        LaunchedEffect(anchorCommentId, dedupedSubComments, isLoading, sheetEntered) {
                            val targetId = anchorCommentId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
                            if (!sheetEntered || isLoading) return@LaunchedEffect
                            val matchIdx = dedupedSubComments.indexOfFirst { it.id == targetId || it.mid == targetId }
                            if (matchIdx < 0) return@LaunchedEffect
                            if (lastScrolledSubAnchor != targetId) {
                                lastScrolledSubAnchor = targetId
                                subListState.animateScrollToItem(matchIdx)
                            }
                            if (triggeredSubFlash != targetId) {
                                triggeredSubFlash = targetId
                                activeSubFlashTrigger = "${rootComment.id}:$targetId"
                            }
                        }
                        LaunchedEffect(subListState, dedupedSubComments.size, hasMore, isLoading, loadMoreError) {
                            snapshotFlow {
                                val layoutInfo = subListState.layoutInfo
                                val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
                                lastVisible to layoutInfo.totalItemsCount
                            }
                                .distinctUntilChanged()
                                .filter { (lastVisible, total) ->
                                    total > 0 &&
                                        lastVisible >= total - 2 &&
                                        hasMore &&
                                        !isLoading &&
                                        loadMoreError == null
                                }
                                .collect { onLoadMore() }
                        }
                        LazyColumn(
                            state = subListState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 420.dp),
                            contentPadding = PaddingValues(
                                start = tokens.gutter,
                                end = tokens.gutter,
                                bottom = navBarBottomDp + 84.dp,
                            ),
                        ) {
                            itemsIndexed(
                                items = dedupedSubComments,
                                key = { _, sub -> sub.id },
                                contentType = { _, _ -> "sub_comment" },
                            ) { idx, sub ->
                                val isAnchoredSub = !anchorCommentId.isNullOrBlank() &&
                                    (sub.id == anchorCommentId || sub.mid == anchorCommentId)
                                SubCommentItemRow(
                                    comment = sub,
                                    statusAuthor = statusAuthor,
                                    highlightAlpha = if (isAnchoredSub) subHighlightAlpha.value else 0f,
                                    onClick = { openReplyTarget(sub) },
                                    onLikeClick = { onLikeClick(sub) },
                                    onLongPress = { onCommentLongPress(sub) },
                                    onOpenPic = onOpenPic,
                                    onUserClick = onUserClick,
                                    onMentionClick = onMentionClick,
                                    onTopicClick = onTopicClick,
                                    onLinkClick = onLinkClick,
                                )
                                if (idx < dedupedSubComments.lastIndex) {
                                    FolioHairlineDivider()
                                }
                            }
                            if (hasMore || isLoading || loadMoreError != null) {
                                item(key = "load_more_sub") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when {
                                            loadMoreError != null -> TextButton(onClick = onLoadMore) {
                                                Text("加载失败，点此重试")
                                            }
                                            isLoading -> Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                                Text(
                                                    text = "正在加载更多回复…",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = tokens.inkSecondary,
                                                )
                                            }
                                            else -> Spacer(modifier = Modifier.height(8.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Reply capsule sits outside the clipped sheet so IME lifts it smoothly over the full screen.
        FolioCommentCapsuleOverlay(
            expanded = subExpanded,
            text = subDraftText,
            onTextChange = { subDraftText = it },
            alsoToggleLabel = "同时转发",
            alsoChecked = subAlsoRepost,
            onAlsoCheckedChange = { subAlsoRepost = it },
            quotePrefix = "@${subReplyTarget.user.screenName}：",
            quoteBody = subReplyTarget.textPlain,
            quoteIsRepost = false,
            canClearQuote = subReplyTarget.id != rootComment.id,
            onClearQuote = { subReplyTarget = rootComment },
            collapsedPlaceholder = "回复 @${rootComment.user.screenName}…",
            expandedPlaceholder = "回复 @${subReplyTarget.user.screenName}…",
            currentAccountAvatarUrl = currentAccountAvatarUrl,
            currentAccountName = currentAccountName,
            allowEmptySubmit = false,
            submitLabel = if (isSubmitting) "发送中" else "回复",
            isSubmitting = isSubmitting,
            focusTriggerKey = subReplyTarget.id,
            backdropLayer = subBackdropLayer,
            stageRootOffsetProvider = { subStageOffset },
            showCollapsedActions = false,
            onExpand = { subExpanded = true },
            onDismiss = { subExpanded = false },
            onSubmit = {
                onSubmitReply(subReplyTarget, subDraftText, subAlsoRepost)
            },
            onOpenFullComposer = {
                val draft = subDraftText
                val target = subReplyTarget
                subExpanded = false
                onOpenFullReplyComposer?.invoke(target, draft)
            },
            enableBackHandler = isPageForeground,
            imeAlreadyLiftedByHost = false,
            fillParentHeight = true,
            showScrim = true,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = if (subExpanded) 0f else sheetTranslationYPx(sheetHeightPx)
                },
        )
    }
}

@Composable
private fun SubCommentItemRow(
    comment: WeiboComment,
    statusAuthor: WeiboUser? = null,
    highlightAlpha: Float = 0f,
    onClick: () -> Unit,
    onLikeClick: () -> Unit,
    onLongPress: () -> Unit,
    onOpenPic: (WeiboMediaItem) -> Unit,
    onUserClick: (WeiboUser) -> Unit = {},
    onMentionClick: (String) -> Unit = {},
    onTopicClick: (String) -> Unit = {},
    onLinkClick: ((String) -> Unit)? = null,
) {
    val tokens = FolioDesign.tokens
    val reading = FolioDesign.readingStyle
    val avatarShape = RoundedCornerShape(percent = reading.avatarCornerPercent)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (highlightAlpha > 0.001f) {
                    Modifier.background(tokens.inkPrimary.copy(alpha = 0.14f * highlightAlpha))
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress,
            )
            .padding(horizontal = 4.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(avatarShape)
                .background(tokens.surface)
                .border(0.75.dp, tokens.hairline, avatarShape)
                .clickable { onUserClick(comment.user) },
            contentAlignment = Alignment.Center,
        ) {
            if (comment.user.avatarUrl.isNotBlank()) {
                val avatarPx = with(LocalDensity.current) { 34.dp.roundToPx() }
                AsyncImage(
                    model = rememberDownsampledImageRequest(comment.user.avatarUrl, avatarPx),
                    contentDescription = comment.user.screenName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = comment.user.screenName.take(1).ifBlank { "微" },
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.inkPrimary,
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val showAuthorBadge = reading.showAuthorBadgeInComments &&
                        statusAuthor != null &&
                        isStatusAuthorUser(comment.user, statusAuthor)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = comment.user.screenName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clickable { onUserClick(comment.user) },
                        )
                        if (showAuthorBadge) {
                            FolioAuthorBadgePill()
                        }
                    }
                    val displayCreatedAt = WeiboTimeFormatter.displayTime(
                        epochMillis = comment.createdAtEpochMs,
                        fallback = comment.createdAt,
                        exactFormat = reading.exactTimeFormat,
                    )
                    val metaLine = listOfNotNull(
                        displayCreatedAt.takeIf { it.isNotBlank() },
                        comment.regionName?.takeIf { it.isNotBlank() }?.let { "来自 $it" },
                    ).joinToString("  ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = tokens.inkSecondary,
                        )
                    }
                }

                XLikeActionCounter(
                    liked = comment.liked,
                    count = comment.likeCount,
                    itemKey = comment.id,
                    formatter = { it.toString() },
                    onClick = onLikeClick,
                    activeIcon = Icons.Rounded.Favorite,
                    inactiveIcon = Icons.Outlined.FavoriteBorder,
                    iconSize = 16.dp,
                    burstScale = 0.82f,
                    fallbackLabel = null,
                    contentDescription = "赞回复",
                    textStyle = MaterialTheme.typography.labelSmall,
                )
            }
            if (comment.textPlain.isNotBlank()) {
                WeiboRichText(
                    text = comment.textPlain,
                    links = comment.links,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.inkPrimary,
                    onLinkClick = onLinkClick,
                    onImageLinkClick = onOpenPic,
                    onMentionClick = onMentionClick,
                    onTopicClick = onTopicClick,
                )
            }
            comment.picItem?.let { pic ->
                AsyncImage(
                    model = pic.thumbnailUrl.ifBlank { pic.largeUrl },
                    contentDescription = "评论配图",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .widthIn(min = 84.dp, max = 160.dp)
                        .heightIn(min = 80.dp, max = 140.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenPic(pic) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BigBangSheet(
    sourceText: String,
    onCopySelected: (String) -> Unit,
    onSearchSelected: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var singleCharMode by remember(sourceText) { mutableStateOf(false) }
    val tokens = remember(sourceText, singleCharMode) {
        if (singleCharMode) BigBangTokenizer.splitToSingleChars(sourceText)
        else BigBangTokenizer.tokenize(sourceText)
    }
    val selectedIndices = remember(tokens) { mutableStateListOf<Int>() }
    val selectedText = remember(selectedIndices.size, tokens) {
        selectedIndices.sorted().mapNotNull { tokens.getOrNull(it) }.joinToString(if (singleCharMode) "" else " ")
    }

    FolioModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("大爆炸分词选字", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                FilterChip(
                    selected = singleCharMode,
                    onClick = { singleCharMode = !singleCharMode },
                    label = { Text(if (singleCharMode) "逐字拆分" else "智能分词") },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    selectedIndices.clear()
                    selectedIndices.addAll(tokens.indices)
                }) { Text("全选") }
                TextButton(onClick = { selectedIndices.clear() }) { Text("清空") }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tokens.forEachIndexed { idx, token ->
                        val isSelected = idx in selectedIndices
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (isSelected) selectedIndices.remove(idx) else selectedIndices.add(idx)
                            },
                            label = { Text(token) },
                        )
                    }
                }
            }

            if (selectedText.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = selectedText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val payload = selectedText.ifBlank { sourceText }
                        onSearchSelected(payload)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("搜微博")
                }
                Button(
                    onClick = {
                        val payload = selectedText.ifBlank { sourceText }
                        onCopySelected(payload)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("复制选中")
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslationSheet(
    originalText: String,
    targetLanguage: TranslateTargetLanguage,
    translatedText: String?,
    isLoading: Boolean,
    errorMessage: String?,
    onSelectLanguage: (TranslateTargetLanguage) -> Unit,
    onCopyResult: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    FolioModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("多语言翻译", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TranslateTargetLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = targetLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.label) },
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = originalText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(10.dp),
                )
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp, max = 260.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    when {
                        isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        !errorMessage.isNullOrBlank() -> Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        !translatedText.isNullOrBlank() -> Text(
                            text = translatedText,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = {
                        translatedText?.let {
                            onCopyResult(it)
                            onDismiss()
                        }
                    },
                    enabled = !translatedText.isNullOrBlank(),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("复制译文")
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun LongImagePreviewDialog(
    bitmap: Bitmap,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("长图分享卡片预览") },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "长图卡片",
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp)),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    scope.launch {
                        val res = MediaStoreSaver.saveBitmapToGallery(context, bitmap)
                        onToast(
                            res.fold(
                                onSuccess = { "长图卡片已保存至 Pictures/FolioMedia" },
                                onFailure = { "保存失败：${it.message}" },
                            ),
                        )
                        onDismiss()
                    }
                },
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("存相册")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    scope.launch {
                        val uriRes = MediaStoreSaver.saveBitmapForShare(context, bitmap)
                        uriRes.onSuccess { uri ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "分享长图卡片"))
                        }.onFailure { err ->
                            onToast("分享失败：${err.message}")
                        }
                    }
                },
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("分享")
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentComposerSheet(
    replyTo: WeiboComment?,
    isSubmitting: Boolean,
    onSubmit: (text: String, alsoRepost: Boolean) -> Unit,
    onOpenFullComposer: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    InlineComposerModalSheet(
        title = if (replyTo == null) "发表评论" else "回复 @${replyTo.user.screenName}",
        placeholder = if (replyTo == null) "友善评论，表达观点…" else "写下你的回复…",
        submitLabel = if (isSubmitting) "发送中" else "发送",
        allowEmptySubmit = false,
        alsoToggleLabel = "同时转发",
        quoteAuthor = replyTo?.user?.screenName,
        quoteSnippet = replyTo?.textPlain,
        initialText = "",
        isSubmitting = isSubmitting,
        fullComposerDescription = "带图 / 高级编辑",
        onSubmit = onSubmit,
        onOpenFullComposer = onOpenFullComposer,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentActionSheet(
    comment: WeiboComment,
    canDelete: Boolean = false,
    onCopyComment: () -> Unit,
    onRepostComment: () -> Unit,
    onDeleteComment: () -> Unit = {},
    onReportComment: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "@${comment.user.screenName}：${comment.textPlain}",
                style = MaterialTheme.typography.bodySmall,
                color = tokens.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            FolioGroupedCard {
                FolioGroupedRow(
                    title = "复制评论",
                    leadingIcon = Icons.Rounded.ContentCopy,
                    showChevron = false,
                    onClick = {
                        onDismiss()
                        onCopyComment()
                    },
                )
                FolioGroupedRow(
                    title = "转发评论",
                    leadingIcon = Icons.Outlined.Repeat,
                    showChevron = false,
                    onClick = {
                        onDismiss()
                        onRepostComment()
                    },
                )
                if (canDelete) {
                    FolioGroupedRow(
                        title = "删除评论",
                        leadingIcon = Icons.Rounded.DeleteOutline,
                        destructive = true,
                        showChevron = false,
                        onClick = {
                            onDismiss()
                            onDeleteComment()
                        },
                    )
                }
                FolioGroupedRow(
                    title = "投诉",
                    leadingIcon = Icons.Rounded.Flag,
                    destructive = true,
                    showChevron = false,
                    showDivider = false,
                    onClick = {
                        onDismiss()
                        onReportComment()
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .folioRaisedSurface(
                        shape = RoundedCornerShape(14.dp),
                        backgroundColor = tokens.surface,
                        borderColor = tokens.hairline,
                        elevation = 1.dp,
                    )
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "取消",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepostComposerSheet(
    authorName: String,
    initialText: String = "",
    isSubmitting: Boolean,
    onSubmitRepost: (text: String, alsoComment: Boolean) -> Unit,
    onOpenFullComposer: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    InlineComposerModalSheet(
        title = "转发 @$authorName",
        placeholder = "说说转发理由（留空直接转发）…",
        submitLabel = if (isSubmitting) "转发中" else "转发",
        allowEmptySubmit = true,
        alsoToggleLabel = "同时评论",
        quoteAuthor = null,
        quoteSnippet = null,
        initialText = initialText,
        isSubmitting = isSubmitting,
        fullComposerDescription = "带图 / 定时转发",
        onSubmit = onSubmitRepost,
        onOpenFullComposer = onOpenFullComposer,
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InlineComposerModalSheet(
    title: String,
    placeholder: String,
    submitLabel: String,
    allowEmptySubmit: Boolean,
    alsoToggleLabel: String,
    quoteAuthor: String?,
    quoteSnippet: String?,
    initialText: String,
    isSubmitting: Boolean,
    fullComposerDescription: String,
    onSubmit: (text: String, alsoFlag: Boolean) -> Unit,
    onOpenFullComposer: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    var text by remember(title, initialText) { mutableStateOf(initialText) }
    var alsoChecked by remember(title) { mutableStateOf(false) }
    var showEmojiPanel by remember { mutableStateOf(false) }
    val emojiEntries = remember {
        WeiboEmojiRegistry.flattenedEntries()
    }

    LaunchedEffect(Unit) {
        delay(120)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val canSubmit = !isSubmitting && (allowEmptySubmit || text.isNotBlank())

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
                .imePadding()
                .padding(horizontal = tokens.gutter)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Minimalist header: title + right solid Send/Repost pill (no redundant Cancel text button)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                )
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(if (canSubmit) tokens.accent else tokens.surface)
                        .clickable(enabled = canSubmit) {
                            haptics.confirm()
                            onSubmit(text, alsoChecked)
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = submitLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (canSubmit) Color.White else tokens.inkSecondary.copy(alpha = 0.55f),
                    )
                }
            }

            // Optional 2-line quote preview when replying to a comment
            if (!quoteAuthor.isNullOrBlank() && !quoteSnippet.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .folioRecessedWell(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = buildAnnotatedString {
                            pushStyle(SpanStyle(color = tokens.searchBlue, fontWeight = FontWeight.Medium))
                            append("@$quoteAuthor：")
                            pop()
                            append(quoteSnippet)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.inkSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Flat 14dp recessed input well
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .folioRecessedWell(shape = RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                        color = tokens.inkSecondary.copy(alpha = 0.72f),
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { text = it },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = tokens.inkPrimary,
                    ),
                    cursorBrush = SolidColor(tokens.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused && showEmojiPanel) {
                                showEmojiPanel = false
                            }
                        },
                )
            }

            // Compact action strip: Emoji / Image / @ / Also-toggle pill / tnum count
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    IconButton(
                        onClick = {
                            haptics.tick()
                            val next = !showEmojiPanel
                            showEmojiPanel = next
                            if (next) {
                                keyboardController?.hide()
                            } else {
                                focusRequester.requestFocus()
                                keyboardController?.show()
                            }
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEmotions,
                            contentDescription = "表情",
                            tint = if (showEmojiPanel) tokens.accent else tokens.inkPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (onOpenFullComposer != null) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                val draft = text
                                onDismiss()
                                onOpenFullComposer(draft)
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = fullComposerDescription,
                                tint = tokens.inkPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
                            text += "@"
                            showEmojiPanel = false
                            focusRequester.requestFocus()
                            keyboardController?.show()
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AlternateEmail,
                            contentDescription = "提及用户",
                            tint = tokens.inkPrimary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .height(28.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                            .border(
                                width = 0.75.dp,
                                color = if (alsoChecked) tokens.accent.copy(alpha = 0.45f) else tokens.hairline,
                                shape = CircleShape,
                            )
                            .clickable {
                                haptics.tick()
                                alsoChecked = !alsoChecked
                            }
                            .padding(horizontal = 10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(if (alsoChecked) tokens.accent else Color.Transparent)
                                .border(
                                    width = 1.4.dp,
                                    color = if (alsoChecked) tokens.accent else tokens.hairlineStrong,
                                    shape = CircleShape,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (alsoChecked) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(10.dp),
                                )
                            }
                        }
                        Text(
                            text = alsoToggleLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (alsoChecked) tokens.inkPrimary else tokens.inkSecondary,
                        )
                    }
                }
                Text(
                    text = "${text.length}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.inkSecondary,
                )
            }

            // Inline 4x7 horizontally paged offline emoji picker
            AnimatedVisibility(
                visible = showEmojiPanel,
                enter = FolioMotion.panelEnter(),
                exit = FolioMotion.panelExit(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    FolioHairlineDivider()
                    FolioPagedEmojiPicker(
                        entries = emojiEntries,
                        onEmojiClick = { phrase -> text += phrase },
                    )
                }
            }
        }
    }
}

@Composable
fun SelfEditStatusDialog(
    initialText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember(initialText) { mutableStateOf(initialText) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑自己的微博") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(text) },
                enabled = text.isNotBlank(),
            ) { Text("保存修改") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
fun SelfVisibilityDialog(
    currentVisible: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        0 to "公开（所有人可见）",
        6 to "仅粉丝可见",
        2 to "好友圈可见",
        1 to "仅自己可见",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改微博可见范围") },
        text = {
            Column {
                options.forEach { (code, label) ->
                    ListItem(
                        headlineContent = { Text(label) },
                        supportingContent = if (code == currentVisible) {
                            { Text("当前状态", color = MaterialTheme.colorScheme.primary) }
                        } else null,
                        modifier = Modifier.clickable { onSelect(code) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
fun SelfDeleteConfirmDialog(
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除这条微博？") },
        text = { Text("删除后将无法恢复。") },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            ) {
                Text("确认删除")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseHistorySheet(
    historyItems: List<StatusHistoryEntity>,
    userHistoryItems: List<UserHistoryEntity> = emptyList(),
    onOpenMid: (StatusHistoryEntity) -> Unit,
    onOpenUser: (UserHistoryEntity) -> Unit = {},
    onClearAll: () -> Unit,
    onClearUserHistory: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val formatter = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    FolioModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (selectedTab == 0) {
                        "微博浏览历史 (${historyItems.size})"
                    } else {
                        "常看博主 (${userHistoryItems.size})"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                val canClear = if (selectedTab == 0) historyItems.isNotEmpty() else userHistoryItems.isNotEmpty()
                if (canClear) {
                    TextButton(onClick = { if (selectedTab == 0) onClearAll() else onClearUserHistory() }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("一键清空")
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("微博历史 (${historyItems.size})") },
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("常看博主 (${userHistoryItems.size})") },
                )
            }

            if (selectedTab == 0) {
                if (historyItems.isEmpty()) {
                    Text(
                        text = "暂无浏览记录；点开任意微博正文后将自动记录在这里。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(historyItems, key = { it.mid }) { item ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenMid(item) },
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = "@${item.authorName}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = formatter.format(Date(item.viewedAt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = item.textSnippet.ifBlank { "(媒体/转发微博)" },
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                if (userHistoryItems.isEmpty()) {
                    Text(
                        text = "暂无常看博主记录；打开个人主页后将自动记录在这里。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(userHistoryItems, key = { it.uid }) { user ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUser(user) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (user.avatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = user.avatarUrl,
                                            contentDescription = user.screenName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "@${user.screenName}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "UID ${user.uid}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = formatter.format(Date(user.visitedAt)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

internal fun deduplicateSubCommentPictures(
    rootComment: WeiboComment,
    subComments: List<WeiboComment>,
): List<WeiboComment> {
    val seenKeys = linkedSetOf<String>()
    rootComment.picItem?.imageKeys()?.let { seenKeys += it }
    return subComments.map { sub ->
        val pic = sub.picItem ?: return@map sub
        val keys = pic.imageKeys()
        if (keys.isNotEmpty() && keys.any { it in seenKeys }) {
            sub.copy(picItem = null)
        } else {
            seenKeys += keys
            sub
        }
    }
}

private fun WeiboMediaItem.imageKeys(): Set<String> =
    listOf(thumbnailUrl, largeUrl, originalUrl)
        .mapNotNull { url ->
            url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.').takeIf { it.isNotBlank() }
        }
        .toMutableSet()
        .apply { if (id.isNotBlank()) add(id) }
