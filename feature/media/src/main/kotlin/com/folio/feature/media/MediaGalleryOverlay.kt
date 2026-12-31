package com.folio.feature.media

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.view.ViewGroup
import java.lang.ref.WeakReference
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.BitmapImage
import coil3.compose.AsyncImage
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPageTransitionMath
import com.folio.core.ui.FolioPredictiveBackEffect
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.LocalMediaTransitionRegistry
import com.folio.core.ui.MediaSourceBounds
import com.folio.core.ui.applyDragToBounds
import com.folio.core.ui.clampPanOffset
import com.folio.core.ui.computeClosingBackdropAlpha
import com.folio.core.ui.computeDoubleTapZoom
import com.folio.core.ui.computeDragBackdropAlpha
import com.folio.core.ui.computeDragDismissScale
import com.folio.core.ui.computeFittedRect
import com.folio.core.ui.computeUltraLongLandingRect
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.lerpBounds
import com.folio.core.ui.mediaTransitionKey
import com.folio.core.ui.rememberFolioHaptics
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class MediaTransitionPhase {
    OPENING,
    OPEN,
    CLOSING,
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGalleryOverlay(
    items: List<WeiboMediaItem>,
    initialIndex: Int,
    imageQualityTier: Int = 1,
    saveOriginalByDefault: Boolean = true,
    okHttpClient: OkHttpClient,
    onOpenVideo: (WeiboMediaItem) -> Unit,
    onResolveStatusCaption: (suspend (mid: String) -> String?)? = null,
    onOpenSourceStatus: ((mid: String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val registry = LocalMediaTransitionRegistry.current
    val snackbarHostState = remember { SnackbarHostState() }
    val safeStartIndex = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStartIndex, pageCount = { items.size })

    var showChrome by remember { mutableStateOf(true) }
    var activeScale by remember { mutableFloatStateOf(1f) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }
    var dragBackdropAlpha by remember { mutableFloatStateOf(1f) }
    var actionMenuTarget by remember { mutableStateOf<WeiboMediaItem?>(null) }
    var qrDecodedResult by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    var transitionPhase by remember { mutableStateOf(MediaTransitionPhase.OPENING) }
    val openProgress = remember { Animatable(0f) }
    val closeProgress = remember { Animatable(0f) }
    val predictiveBackReturnAnim = remember { Animatable(0f) }
    var isDraggingPredictiveBack by remember { mutableStateOf(false) }
    var livePredictiveProgress by remember { mutableFloatStateOf(0f) }
    var predictiveBackReturnJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var recentCancelledBackProgress by remember { mutableFloatStateOf(0f) }
    var recentCancelledBackFromRight by remember { mutableStateOf(false) }
    var recentCancelledBackAtMs by remember { mutableLongStateOf(0L) }
    var predictiveSwipeFromRight by remember { mutableStateOf(false) }
    var openSourceBounds by remember { mutableStateOf<MediaSourceBounds?>(null) }
    var closeStartBounds by remember { mutableStateOf<MediaSourceBounds?>(null) }
    var closeTargetBounds by remember { mutableStateOf<MediaSourceBounds?>(null) }
    var closeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var closeStartBackdropAlpha by remember { mutableFloatStateOf(1f) }
    var closeStartScale by remember { mutableFloatStateOf(1f) }
    var closeStartTx by remember { mutableFloatStateOf(0f) }
    var closeStartCornerDp by remember { mutableFloatStateOf(0f) }
    var rootOffset by remember { mutableStateOf(Offset.Zero) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    val aspectRatios = remember { mutableStateMapOf<String, Float>() }
    val loadedBitmaps = remember { mutableMapOf<String, WeakReference<Bitmap>>() }
    val longImageTopVisibleOffsets = remember { mutableStateMapOf<String, Float>() }
    val ultraLongTopClearance = 60.dp
    val ultraLongTopInsetPx = with(density) {
        (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + ultraLongTopClearance).toPx()
    }

    val currentItem = items.getOrElse(pagerState.currentPage) { items.first() }
    val currentKey = mediaTransitionKey(currentItem.id, currentItem.thumbnailUrl)
    val resolvedCaptions = remember { mutableStateMapOf<String, String>() }
    val activeSourceMid = currentItem.sourceMid?.takeIf { it.isNotBlank() }

    fun itemAspectRatio(item: WeiboMediaItem): Float {
        aspectRatios[item.id]?.let { if (it > 0.05f) return it }
        if (item.width > 0 && item.height > 0) return item.width.toFloat() / item.height.toFloat()
        val key = mediaTransitionKey(item.id, item.thumbnailUrl)
        registry?.lookupAspectRatio(key)?.let { if (it > 0.05f) return it }
        val bmp = loadedBitmaps[item.id]?.get()?.takeUnless { it.isRecycled }
            ?: registry?.lookupPreviewBitmap(key)
        if (bmp != null && bmp.width > 0 && bmp.height > 0) {
            return bmp.width.toFloat() / bmp.height.toFloat()
        }
        return if (viewportHeightPx > 0f) viewportWidthPx / viewportHeightPx else 1f
    }

    fun requestAnimatedClose(
        dragOffset: Offset = Offset.Zero,
        dragScale: Float = 1f,
        startAlpha: Float = 1f,
        startCornerDp: Float = 0f,
    ) {
        if (transitionPhase == MediaTransitionPhase.CLOSING) return
        showChrome = false
        actionMenuTarget = null
        qrDecodedResult = null
        val targetItem = items.getOrElse(pagerState.currentPage) { items.first() }
        val targetKey = mediaTransitionKey(targetItem.id, targetItem.thumbnailUrl)
        val fitted = if (targetItem.isUltraLong && targetItem.type == WeiboMediaType.IMAGE) {
            val visibleTopPx = longImageTopVisibleOffsets[targetItem.id] ?: ultraLongTopInsetPx
            computeUltraLongLandingRect(viewportWidthPx, viewportHeightPx, visibleTopPx)
        } else {
            computeFittedRect(viewportWidthPx, viewportHeightPx, itemAspectRatio(targetItem))
        }
        if (transitionPhase == MediaTransitionPhase.OPENING && openSourceBounds != null) {
            val openFraction = openProgress.value.coerceIn(0f, 1f)
            closeStartBounds = lerpBounds(openSourceBounds!!, fitted, openFraction)
            closeStartBackdropAlpha = openFraction
            closeStartScale = 1f
            closeStartTx = 0f
            closeStartCornerDp = with(density) { (closeStartBounds?.cornerRadiusPx ?: 0f).toDp().value }
        } else {
            val cornerPx = with(density) { startCornerDp.dp.toPx() }
            closeStartBounds = applyDragToBounds(fitted, dragOffset.x, dragOffset.y, dragScale)
                .copy(cornerRadiusPx = cornerPx.coerceAtLeast(0f))
            closeStartBackdropAlpha = startAlpha.coerceIn(0f, 1f)
            closeStartScale = dragScale
            closeStartTx = dragOffset.x
            closeStartCornerDp = startCornerDp.coerceAtLeast(0f)
        }
        val resolvedCloseBmp = loadedBitmaps[targetItem.id]?.get()?.takeUnless { it.isRecycled }
            ?: registry?.lookupPreviewBitmap(targetKey)
        closeBitmap = resolvedCloseBmp
        closeTargetBounds = if (resolvedCloseBmp != null) {
            registry?.lookupVisibleBounds(
                key = targetKey,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                rootOffsetX = rootOffset.x,
                rootOffsetY = rootOffset.y,
            )
        } else {
            null
        }
        if (closeTargetBounds != null) {
            registry?.hiddenKey = targetKey
        } else {
            registry?.clearHiddenIfMatches(targetKey)
        }
        transitionPhase = MediaTransitionPhase.CLOSING
    }

    DisposableEffect(registry) {
        onDispose {
            registry?.hiddenKey = null
        }
    }

    LaunchedEffect(Unit) {
        val initialItem = items[safeStartIndex]
        val initKey = mediaTransitionKey(initialItem.id, initialItem.thumbnailUrl)
        val found = if (viewportWidthPx > 0f && viewportHeightPx > 0f) {
            registry?.lookupVisibleBounds(
                key = initKey,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                rootOffsetX = rootOffset.x,
                rootOffsetY = rootOffset.y,
            )
        } else {
            null
        }
        openSourceBounds = found
        if (found != null) {
            registry?.hiddenKey = initKey
            openProgress.snapTo(0f)
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = FolioMotion.mediaOpenSpring(),
            )
        } else {
            openProgress.snapTo(0f)
            openProgress.animateTo(
                targetValue = 1f,
                animationSpec = FolioMotion.fadeSpec(),
            )
        }
        if (transitionPhase == MediaTransitionPhase.OPENING) {
            transitionPhase = MediaTransitionPhase.OPEN
        }
    }

    LaunchedEffect(transitionPhase) {
        if (transitionPhase == MediaTransitionPhase.CLOSING) {
            closeProgress.snapTo(0f)
            if (closeTargetBounds != null) {
                closeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = FolioMotion.mediaCloseSpring(),
                )
            } else {
                closeProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = FolioMotion.fadeSpec(),
                )
            }
            registry?.hiddenKey = null
            onDismiss()
        }
    }

    LaunchedEffect(pagerState.currentPage, transitionPhase) {
        if (transitionPhase == MediaTransitionPhase.OPEN) {
            registry?.hiddenKey = currentKey
        }
    }

    FolioPredictiveBackEffect(
        enabled = transitionPhase == MediaTransitionPhase.OPEN,
        onProgress = { progress, fromRight, _ ->
            if (transitionPhase != MediaTransitionPhase.OPEN) return@FolioPredictiveBackEffect
            predictiveBackReturnJob?.cancel()
            predictiveBackReturnJob = null
            isDraggingPredictiveBack = true
            predictiveSwipeFromRight = fromRight
            val clamped = progress.coerceIn(0f, 1f)
            livePredictiveProgress = clamped
            if (clamped > 0.01f) {
                recentCancelledBackProgress = 0f
            }
        },
        onCancel = {
            if (transitionPhase != MediaTransitionPhase.OPEN) return@FolioPredictiveBackEffect
            val startP = livePredictiveProgress.coerceIn(0f, 1f)
            recentCancelledBackProgress = startP
            recentCancelledBackFromRight = predictiveSwipeFromRight
            recentCancelledBackAtMs = SystemClock.uptimeMillis()
            isDraggingPredictiveBack = false
            livePredictiveProgress = 0f
            predictiveBackReturnJob?.cancel()
            predictiveBackReturnJob = scope.launch {
                predictiveBackReturnAnim.snapTo(startP)
                predictiveBackReturnAnim.animateTo(0f, FolioMotion.mediaDismissSpring())
            }
        },
        onCommit = { _ ->
            if (transitionPhase != MediaTransitionPhase.OPEN) return@FolioPredictiveBackEffect
            predictiveBackReturnJob?.cancel()
            predictiveBackReturnJob = null
            val elapsed = SystemClock.uptimeMillis() - recentCancelledBackAtMs
            val p = FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = isDraggingPredictiveBack,
                liveProgress = livePredictiveProgress,
                returnAnimProgress = predictiveBackReturnAnim.value,
                recentCancelledProgress = recentCancelledBackProgress,
                elapsedSinceCancelMs = elapsed,
            )
            val fromRight = if (isDraggingPredictiveBack || predictiveBackReturnAnim.value >= recentCancelledBackProgress) {
                predictiveSwipeFromRight
            } else {
                recentCancelledBackFromRight
            }
            isDraggingPredictiveBack = false
            livePredictiveProgress = 0f
            recentCancelledBackProgress = 0f
            if (p > 0.01f) {
                val scale = 1f - 0.16f * p
                val dir = if (fromRight) -1f else 1f
                val tx = dir * viewportWidthPx * 0.06f * p
                val alpha = (1f - 0.65f * p).coerceIn(0f, 1f)
                val cornerDp = 20f * p
                requestAnimatedClose(
                    dragOffset = Offset(tx, 0f),
                    dragScale = scale,
                    startAlpha = minOf(dragBackdropAlpha, alpha),
                    startCornerDp = cornerDp,
                )
            } else {
                requestAnimatedClose()
            }
        },
    )

    val predPProvider: () -> Float = {
        if (transitionPhase == MediaTransitionPhase.OPEN) {
            (if (isDraggingPredictiveBack) livePredictiveProgress else predictiveBackReturnAnim.value).coerceIn(0f, 1f)
        } else {
            0f
        }
    }
    val backdropAlphaProvider: () -> Float = {
        when (transitionPhase) {
            MediaTransitionPhase.OPENING -> openProgress.value.coerceIn(0f, 1f)
            MediaTransitionPhase.OPEN -> minOf(dragBackdropAlpha, 1f - 0.65f * predPProvider())
            MediaTransitionPhase.CLOSING -> computeClosingBackdropAlpha(closeStartBackdropAlpha, closeProgress.value)
        }
    }

    LaunchedEffect(activeSourceMid, currentItem.sourceText) {
        val mid = activeSourceMid ?: return@LaunchedEffect
        if (currentItem.sourceText.isNullOrBlank() &&
            !resolvedCaptions.containsKey(mid) &&
            onResolveStatusCaption != null
        ) {
            val fetched = runCatching { onResolveStatusCaption(mid) }.getOrNull()?.trim().orEmpty()
            resolvedCaptions[mid] = fetched
        }
    }

    val activeCaption = (
        currentItem.sourceText?.takeIf { it.isNotBlank() }
            ?: activeSourceMid?.let { resolvedCaptions[it] }
        )?.trim().orEmpty()

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootOffset = coords.positionInWindow()
                viewportWidthPx = coords.size.width.toFloat()
                viewportHeightPx = coords.size.height.toFloat()
            }
            .drawBehind {
                drawRect(Color.Black.copy(alpha = backdropAlphaProvider()))
            },
    ) {
        viewportWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        viewportHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val initItem = items[safeStartIndex]
        val initKey = mediaTransitionKey(initItem.id, initItem.thumbnailUrl)
        val syncOpenBounds = remember(safeStartIndex, constraints.maxWidth, constraints.maxHeight, rootOffset) {
            registry?.lookupVisibleBounds(
                key = initKey,
                viewportWidthPx = viewportWidthPx,
                viewportHeightPx = viewportHeightPx,
                rootOffsetX = rootOffset.x,
                rootOffsetY = rootOffset.y,
            )
        }
        val activeOpenBounds = openSourceBounds ?: syncOpenBounds

        val fallbackContentScaleProvider: () -> Float = {
            val cp = closeProgress.value.coerceIn(0f, 1f)
            val predP = predPProvider()
            when {
                transitionPhase == MediaTransitionPhase.OPENING && activeOpenBounds == null ->
                    0.90f + 0.10f * openProgress.value
                transitionPhase == MediaTransitionPhase.OPEN && predP > 0f ->
                    1f - 0.16f * predP
                transitionPhase == MediaTransitionPhase.CLOSING && closeTargetBounds == null ->
                    closeStartScale * (1f - 0.14f * cp)
                else -> 1f
            }
        }
        val predTranslationXProvider: () -> Float = {
            val cp = closeProgress.value.coerceIn(0f, 1f)
            val predP = predPProvider()
            when {
                transitionPhase == MediaTransitionPhase.OPEN && predP > 0f ->
                    (if (predictiveSwipeFromRight) -1f else 1f) * viewportWidthPx * 0.06f * predP
                transitionPhase == MediaTransitionPhase.CLOSING && closeTargetBounds == null ->
                    closeStartTx * (1f + 0.35f * cp)
                else -> 0f
            }
        }
        val activeCornerDpProvider: () -> Float = {
            val cp = closeProgress.value.coerceIn(0f, 1f)
            val predP = predPProvider()
            when {
                transitionPhase == MediaTransitionPhase.OPEN && predP > 0.01f -> 20f * predP
                transitionPhase == MediaTransitionPhase.CLOSING && closeTargetBounds == null ->
                    closeStartCornerDp + (20f - closeStartCornerDp).coerceAtLeast(0f) * cp
                else -> 0f
            }
        }
        val pagerAlphaProvider: () -> Float = {
            val cp = closeProgress.value.coerceIn(0f, 1f)
            when {
                transitionPhase == MediaTransitionPhase.OPENING && activeOpenBounds != null -> 0f
                transitionPhase == MediaTransitionPhase.CLOSING && closeTargetBounds != null -> 0f
                transitionPhase == MediaTransitionPhase.OPENING && activeOpenBounds == null ->
                    openProgress.value.coerceIn(0f, 1f)
                transitionPhase == MediaTransitionPhase.CLOSING && closeTargetBounds == null ->
                    (1f - cp).coerceIn(0f, 1f)
                else -> 1f
            }
        }
        val pagerUserScrollEnabled by remember {
            derivedStateOf {
                transitionPhase == MediaTransitionPhase.OPEN &&
                    activeScale <= 1.02f &&
                    dismissProgress == 0f &&
                    predPProvider() == 0f
            }
        }
        val chromeVisibleBase by remember {
            derivedStateOf {
                transitionPhase == MediaTransitionPhase.OPEN &&
                    showChrome &&
                    dismissProgress < 0.05f &&
                    predPProvider() < 0.05f
            }
        }
        var lastCornerHalfDp by remember { mutableIntStateOf(-1) }
        var cachedCornerShape by remember { mutableStateOf<RoundedCornerShape?>(null) }

        // Always keep HorizontalPager composed so the high-res image starts loading on frame 0
        // and hands off seamlessly with zero blank flash when the hero flight lands.
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = pagerUserScrollEnabled,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val sc = fallbackContentScaleProvider()
                    val cornerDp = activeCornerDpProvider()
                    scaleX = sc
                    scaleY = sc
                    translationX = predTranslationXProvider()
                    alpha = pagerAlphaProvider()
                    if (cornerDp > 0.5f) {
                        val halfDp = (cornerDp * 2f).toInt()
                        val cornerShape = if (cachedCornerShape != null && lastCornerHalfDp == halfDp) {
                            cachedCornerShape!!
                        } else {
                            RoundedCornerShape((halfDp / 2f).dp).also {
                                lastCornerHalfDp = halfDp
                                cachedCornerShape = it
                            }
                        }
                        shape = cornerShape
                        clip = true
                    } else {
                        shape = RectangleShape
                        clip = false
                    }
                },
        ) { page ->
            val item = items[page]
            when (item.type) {
                WeiboMediaType.VIDEO -> {
                    VideoPosterPage(
                        item = item,
                        onPlayClick = { onOpenVideo(item) },
                        onTap = { showChrome = !showChrome },
                        onLongPress = { actionMenuTarget = item },
                    )
                }
                WeiboMediaType.LIVE_PHOTO -> {
                    LivePhotoGalleryPage(
                        item = item,
                        imageQualityTier = imageQualityTier,
                        isCurrentPage = page == pagerState.currentPage,
                        isOverlayOpen = transitionPhase == MediaTransitionPhase.OPEN,
                        okHttpClient = okHttpClient,
                        onIntrinsicAspectRatio = { ratio -> aspectRatios[item.id] = ratio },
                        onLoadedBitmap = { bmp ->
                            if (bmp != null && !bmp.isRecycled) {
                                loadedBitmaps[item.id] = WeakReference(bmp)
                            }
                        },
                        onScaleChanged = { if (page == pagerState.currentPage) activeScale = it },
                        onDismissProgress = { progress, alpha ->
                            if (page == pagerState.currentPage) {
                                dismissProgress = progress
                                dragBackdropAlpha = alpha
                            }
                        },
                        onPullDismiss = { dragOff, dragScale, alpha ->
                            requestAnimatedClose(dragOff, dragScale, alpha)
                        },
                        onTap = { requestAnimatedClose() },
                        onLongPress = { actionMenuTarget = item },
                    )
                }
                WeiboMediaType.IMAGE, WeiboMediaType.GIF -> {
                    val displayUrl = item.imageUrlForTier(imageQualityTier)
                    if (item.isUltraLong && item.type == WeiboMediaType.IMAGE) {
                        val previewBmp = remember(item.id, item.thumbnailUrl) {
                            registry?.lookupPreviewBitmap(mediaTransitionKey(item.id, item.thumbnailUrl))
                        }
                        TiledLongImage(
                            url = displayUrl,
                            okHttpClient = okHttpClient,
                            onTap = { showChrome = !showChrome },
                            onLongPress = { actionMenuTarget = item },
                            onScaleChanged = { if (page == pagerState.currentPage) activeScale = it },
                            previewBitmap = previewBmp,
                            onUserScrollDown = {
                                if (page == pagerState.currentPage && showChrome) {
                                    showChrome = false
                                }
                            },
                            onUserScrollUp = {
                                if (page == pagerState.currentPage && !showChrome) {
                                    showChrome = true
                                }
                            },
                            onVisibleTopOffsetPxChanged = { topPx ->
                                longImageTopVisibleOffsets[item.id] = topPx
                            },
                            topToolbarClearance = ultraLongTopClearance,
                        )
                    } else {
                        ZoomableImagePage(
                            item = item,
                            imageUrl = displayUrl,
                            isOverlayOpen = transitionPhase == MediaTransitionPhase.OPEN,
                            onIntrinsicAspectRatio = { ratio -> aspectRatios[item.id] = ratio },
                            onLoadedBitmap = { bmp ->
                                if (bmp != null && !bmp.isRecycled) {
                                    loadedBitmaps[item.id] = WeakReference(bmp)
                                }
                            },
                            onScaleChanged = { if (page == pagerState.currentPage) activeScale = it },
                            onDismissProgress = { progress, alpha ->
                                if (page == pagerState.currentPage) {
                                    dismissProgress = progress
                                    dragBackdropAlpha = alpha
                                }
                            },
                            onPullDismiss = { dragOff, dragScale, alpha ->
                                requestAnimatedClose(dragOff, dragScale, alpha)
                            },
                            onTap = { requestAnimatedClose() },
                            onLongPress = { actionMenuTarget = item },
                        )
                    }
                }
            }
        }

        // Shared-element hero flight overlay (opening & closing using synchronous Bitmaps for zero black flash)
        if (transitionPhase == MediaTransitionPhase.OPENING && activeOpenBounds != null) {
            val isInitUltraLong = initItem.isUltraLong && initItem.type == WeiboMediaType.IMAGE
            val destRect = if (isInitUltraLong) {
                computeUltraLongLandingRect(viewportWidthPx, viewportHeightPx, ultraLongTopInsetPx)
            } else {
                computeFittedRect(viewportWidthPx, viewportHeightPx, itemAspectRatio(initItem))
            }
            val frameRect = lerpBounds(activeOpenBounds, destRect, openProgress.value.coerceIn(0f, 1.05f))
            val cornerDp = with(density) { frameRect.cornerRadiusPx.toDp() }
            val widthDp = with(density) { frameRect.width.toDp() }
            val heightDp = with(density) { frameRect.height.toDp() }
            val openBmp = remember(initKey) { registry?.lookupPreviewBitmap(initKey) }
            val heroAlignment = if (isInitUltraLong) Alignment.TopCenter else Alignment.Center
            Box(
                modifier = Modifier
                    .offset { IntOffset(frameRect.left.roundToInt(), frameRect.top.roundToInt()) }
                    .size(widthDp, heightDp)
                    .clip(RoundedCornerShape(cornerDp)),
            ) {
                if (openBmp != null && !openBmp.isRecycled) {
                    Image(
                        bitmap = openBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = heroAlignment,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val thumbUrl = initItem.thumbnailUrl.ifBlank { initItem.largeUrl }
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = heroAlignment,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        } else if (transitionPhase == MediaTransitionPhase.CLOSING && closeTargetBounds != null && closeStartBounds != null) {
            val targetItem = items.getOrElse(pagerState.currentPage) { items.first() }
            val isTargetUltraLong = targetItem.isUltraLong && targetItem.type == WeiboMediaType.IMAGE
            val frameRect = lerpBounds(closeStartBounds!!, closeTargetBounds!!, closeProgress.value.coerceIn(0f, 1.05f))
            val cornerDp = with(density) { frameRect.cornerRadiusPx.toDp() }
            val widthDp = with(density) { frameRect.width.toDp() }
            val heightDp = with(density) { frameRect.height.toDp() }
            val snapCloseBmp = closeBitmap
            val heroAlignment = if (isTargetUltraLong) Alignment.TopCenter else Alignment.Center
            Box(
                modifier = Modifier
                    .offset { IntOffset(frameRect.left.roundToInt(), frameRect.top.roundToInt()) }
                    .size(widthDp, heightDp)
                    .clip(RoundedCornerShape(cornerDp)),
            ) {
                if (snapCloseBmp != null && !snapCloseBmp.isRecycled) {
                    Image(
                        bitmap = snapCloseBmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = heroAlignment,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val thumbUrl = targetItem.thumbnailUrl.ifBlank { targetItem.largeUrl }
                    AsyncImage(
                        model = thumbUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = heroAlignment,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Top Floating Capsule Chrome (Braun OLED Dark)
        AnimatedVisibility(
            visible = chromeVisibleBase,
            enter = FolioMotion.overlayControlsEnter(),
            exit = FolioMotion.overlayControlsExit(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GalleryCapsuleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "关闭画廊",
                        onClick = { requestAnimatedClose() },
                    )
                    val typeLabel = when {
                        currentItem.type == WeiboMediaType.LIVE_PHOTO -> "LIVE"
                        currentItem.type == WeiboMediaType.GIF -> "GIF"
                        currentItem.type == WeiboMediaType.VIDEO -> "视频"
                        currentItem.isUltraLong -> "超长图"
                        else -> null
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xA6131317))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${items.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        if (typeLabel != null) {
                            Text(
                                text = typeLabel,
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (items.size > 1) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xA6131317))
                                .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .clickable {
                                    if (isWorking) return@clickable
                                    haptics.confirm()
                                    scope.launch {
                                        isWorking = true
                                        var savedCount = 0
                                        var duplicateCount = 0
                                        for (media in items) {
                                            val res = saveMediaItem(
                                                context = context,
                                                okHttpClient = okHttpClient,
                                                item = media,
                                                forceStaticImage = true,
                                                imageQualityTier = imageQualityTier,
                                                saveOriginalByDefault = saveOriginalByDefault,
                                            )
                                            when (res.getOrNull()) {
                                                is MediaSaveOutcome.Saved -> savedCount++
                                                is MediaSaveOutcome.AlreadyExists -> duplicateCount++
                                                null -> Unit
                                            }
                                        }
                                        isWorking = false
                                        val msg = when {
                                            savedCount == 0 && duplicateCount == items.size ->
                                                "全部 ${items.size} 张图片均已保存过，未重复保存"
                                            savedCount > 0 && duplicateCount > 0 ->
                                                "已保存 $savedCount 张至相册 FolioMedia，跳过 $duplicateCount 张重复图片"
                                            savedCount == 0 && duplicateCount > 0 ->
                                                "跳过 $duplicateCount 张重复图片，其余保存失败"
                                            savedCount > 0 ->
                                                "已保存全部 $savedCount/${items.size} 项至相册 FolioMedia"
                                            else ->
                                                "保存失败，请稍后重试"
                                        }
                                        snackbarHostState.showSnackbar(msg)
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = "下载全部原图",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "全部原图",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    GalleryCapsuleIconButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = "下载原图",
                        onClick = {
                            if (isWorking) return@GalleryCapsuleIconButton
                            haptics.confirm()
                            scope.launch {
                                isWorking = true
                                val res = saveMediaItem(
                                    context = context,
                                    okHttpClient = okHttpClient,
                                    item = currentItem,
                                    forceStaticImage = true,
                                    imageQualityTier = imageQualityTier,
                                    saveOriginalByDefault = saveOriginalByDefault,
                                )
                                isWorking = false
                                snackbarHostState.showSnackbar(
                                    res.fold(
                                        onSuccess = { outcome ->
                                            when (outcome) {
                                                is MediaSaveOutcome.Saved -> "已保存原图至相册 FolioMedia (${outcome.displayName})"
                                                is MediaSaveOutcome.AlreadyExists -> "该图片已保存过，未重复保存"
                                            }
                                        },
                                        onFailure = { err -> "保存失败：${err.message}" },
                                    ),
                                )
                            }
                        },
                    )
                    GalleryCapsuleIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = "系统分享",
                        onClick = {
                            if (isWorking) return@GalleryCapsuleIconButton
                            scope.launch {
                                isWorking = true
                                val shareUrl = if (currentItem.type == WeiboMediaType.VIDEO && !currentItem.videoUrl.isNullOrBlank()) {
                                    currentItem.videoUrl!!
                                } else {
                                    currentItem.originalUrl.ifBlank { currentItem.largeUrl }
                                }
                                val mime = when (currentItem.type) {
                                    WeiboMediaType.VIDEO -> "video/mp4"
                                    WeiboMediaType.GIF -> "image/gif"
                                    else -> "image/jpeg"
                                }
                                val uriRes = MediaStoreSaver.exportShareFileUri(context, okHttpClient, shareUrl, mime)
                                isWorking = false
                                uriRes.onSuccess { uri ->
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = mime
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "分享媒体"))
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar("分享失败：${err.message}")
                                }
                            }
                        },
                    )
                }
            }
        }

        if (isWorking) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        val hasBottomCaption = activeSourceMid != null && activeCaption.isNotBlank()

        AnimatedVisibility(
            visible = chromeVisibleBase && hasBottomCaption,
            enter = FolioMotion.overlayControlsEnter(),
            exit = FolioMotion.overlayControlsExit(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xD90B0B0E))
                    .clickable(enabled = activeSourceMid != null && onOpenSourceStatus != null) {
                        activeSourceMid?.let { mid ->
                            registry?.hiddenKey = null
                            onDismiss()
                            onOpenSourceStatus?.invoke(mid)
                        }
                    }
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = Color.White.copy(alpha = 0.12f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = activeCaption,
                        color = Color.White.copy(alpha = 0.94f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (onOpenSourceStatus != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "查看原微博",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = if (hasBottomCaption) 68.dp else 16.dp),
        )

        // Long-press / More iOS-style grouped Action Sheet (`UI_DESIGN_SPEC.md` §6.7)
        actionMenuTarget?.let { target ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            FolioModalBottomSheet(
                onDismissRequest = { actionMenuTarget = null },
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
                    val hasLiveVideo = target.type == WeiboMediaType.LIVE_PHOTO && !target.videoUrl.isNullOrBlank()
                    val hasQrScan = target.type != WeiboMediaType.VIDEO
                    FolioGroupedCard {
                        FolioGroupedRow(
                            title = when (target.type) {
                                WeiboMediaType.LIVE_PHOTO -> "保存实况照片（静态原图）"
                                WeiboMediaType.GIF -> "保存 GIF 动图至相册"
                                WeiboMediaType.VIDEO -> "保存视频至 Movies/FolioMedia"
                                WeiboMediaType.IMAGE -> "保存原图至 Pictures/FolioMedia"
                            },
                            leadingIcon = Icons.Rounded.Download,
                            showChevron = false,
                            onClick = {
                                actionMenuTarget = null
                                haptics.confirm()
                                scope.launch {
                                    isWorking = true
                                    val res = saveMediaItem(
                                        context = context,
                                        okHttpClient = okHttpClient,
                                        item = target,
                                        forceStaticImage = true,
                                        imageQualityTier = imageQualityTier,
                                        saveOriginalByDefault = saveOriginalByDefault,
                                    )
                                    isWorking = false
                                    snackbarHostState.showSnackbar(
                                        res.fold(
                                            onSuccess = { outcome ->
                                                when (outcome) {
                                                    is MediaSaveOutcome.Saved -> "已保存至相册 FolioMedia (${outcome.displayName})"
                                                    is MediaSaveOutcome.AlreadyExists -> "该图片已保存过，未重复保存"
                                                }
                                            },
                                            onFailure = { "保存失败：${it.message}" },
                                        ),
                                    )
                                }
                            },
                        )
                        if (hasLiveVideo) {
                            FolioGroupedRow(
                                title = "保存实况动态视频 (MP4)",
                                subtitle = "以安卓兼容视频保存至 Movies/FolioMedia",
                                leadingIcon = Icons.Rounded.MotionPhotosOn,
                                showChevron = false,
                                onClick = {
                                    actionMenuTarget = null
                                    haptics.confirm()
                                    scope.launch {
                                        isWorking = true
                                        val res = MediaStoreSaver.saveVideoToGallery(
                                            context = context,
                                            okHttpClient = okHttpClient,
                                            url = target.videoUrl!!,
                                            filenamePrefix = "Folio_Live",
                                        )
                                        isWorking = false
                                        snackbarHostState.showSnackbar(
                                            res.fold(
                                                onSuccess = { "已保存实况动态视频 ($it)" },
                                                onFailure = { "保存失败：${it.message}" },
                                            ),
                                        )
                                    }
                                },
                            )
                        }
                        FolioGroupedRow(
                            title = "调用系统分享",
                            leadingIcon = Icons.Rounded.Share,
                            showChevron = false,
                            showDivider = hasQrScan,
                            onClick = {
                                actionMenuTarget = null
                                scope.launch {
                                    isWorking = true
                                    val shareUrl = if (target.type == WeiboMediaType.VIDEO && !target.videoUrl.isNullOrBlank()) {
                                        target.videoUrl!!
                                    } else {
                                        target.originalUrl.ifBlank { target.largeUrl }
                                    }
                                    val mime = when (target.type) {
                                        WeiboMediaType.VIDEO -> "video/mp4"
                                        WeiboMediaType.GIF -> "image/gif"
                                        else -> "image/jpeg"
                                    }
                                    val uriRes = MediaStoreSaver.exportShareFileUri(context, okHttpClient, shareUrl, mime)
                                    isWorking = false
                                    uriRes.onSuccess { uri ->
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = mime
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "分享媒体"))
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar("分享失败：${err.message}")
                                    }
                                }
                            },
                        )
                        if (hasQrScan) {
                            FolioGroupedRow(
                                title = "识别图中二维码",
                                leadingIcon = Icons.Rounded.QrCodeScanner,
                                showChevron = false,
                                showDivider = false,
                                onClick = {
                                    actionMenuTarget = null
                                    scope.launch {
                                        isWorking = true
                                        val qrRes = QrCodeDecoder.decodeQrFromUrl(okHttpClient, target.largeUrl)
                                        isWorking = false
                                        qrRes.onSuccess { code ->
                                            if (code.isNullOrBlank()) {
                                                snackbarHostState.showSnackbar("未在图片中检测到二维码")
                                            } else {
                                                qrDecodedResult = code
                                            }
                                        }.onFailure { err ->
                                            snackbarHostState.showSnackbar("识码失败：${err.message}")
                                        }
                                    }
                                },
                            )
                        }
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
                            .clickable { actionMenuTarget = null },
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

        qrDecodedResult?.let { code ->
            AlertDialog(
                onDismissRequest = { qrDecodedResult = null },
                containerColor = tokens.canvas,
                title = { Text("识别到二维码内容", color = tokens.inkPrimary) },
                text = { Text(code, color = tokens.inkSecondary) },
                confirmButton = {
                    if (code.startsWith("https://", ignoreCase = true)) {
                        Button(
                            onClick = {
                                qrDecodedResult = null
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(code)))
                                }
                            },
                        ) {
                            Text("打开链接")
                        }
                    } else {
                        Button(
                            onClick = {
                                copyToClipboard(context, code)
                                qrDecodedResult = null
                                scope.launch { snackbarHostState.showSnackbar("已复制二维码内容") }
                            },
                        ) {
                            Text("复制内容")
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            copyToClipboard(context, code)
                            qrDecodedResult = null
                            scope.launch { snackbarHostState.showSnackbar("已复制二维码内容") }
                        },
                    ) {
                        Text("复制")
                    }
                },
            )
        }
    }
}

@Composable
private fun ZoomableImagePage(
    item: WeiboMediaItem,
    imageUrl: String,
    isOverlayOpen: Boolean,
    onIntrinsicAspectRatio: (Float) -> Unit,
    onLoadedBitmap: (Bitmap?) -> Unit = {},
    onScaleChanged: (Float) -> Unit,
    onDismissProgress: (progress: Float, backdropAlpha: Float) -> Unit,
    onPullDismiss: (dragOffset: Offset, dragScale: Float, backdropAlpha: Float) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scaleAnim = remember(item.id) { Animatable(1f) }
    val offsetXAnim = remember(item.id) { Animatable(0f) }
    val offsetYAnim = remember(item.id) { Animatable(0f) }
    val dragXAnim = remember(item.id) { Animatable(0f) }
    val dragYAnim = remember(item.id) { Animatable(0f) }
    val registry = LocalMediaTransitionRegistry.current
    val transitionKey = mediaTransitionKey(item.id, item.thumbnailUrl)
    val thumbUrl = item.thumbnailUrl.ifBlank { item.largeUrl }
    val previewBmp = remember(transitionKey) { registry?.lookupPreviewBitmap(transitionKey) }
    var imageAspectRatio by remember(item.id) {
        mutableFloatStateOf(
            when {
                item.width > 0 && item.height > 0 -> item.width.toFloat() / item.height.toFloat()
                else -> registry?.lookupAspectRatio(transitionKey) ?: 1f
            },
        )
    }
    var isLoadingHighRes by remember(item.id, imageUrl) { mutableStateOf(true) }
    var highResLoaded by remember(item.id, imageUrl) { mutableStateOf(false) }
    var loadFailed by remember(item.id, imageUrl) { mutableStateOf(false) }
    var retryNonce by remember(item.id, imageUrl) { mutableIntStateOf(0) }
    var showLoadingIndicator by remember(item.id, imageUrl) { mutableStateOf(false) }

    LaunchedEffect(isLoadingHighRes, highResLoaded, isOverlayOpen) {
        if (isLoadingHighRes && !highResLoaded && isOverlayOpen) {
            delay(120L)
            if (isLoadingHighRes && !highResLoaded) {
                showLoadingIndicator = true
            }
        } else {
            showLoadingIndicator = false
        }
    }

    LaunchedEffect(scaleAnim.value) {
        onScaleChanged(scaleAnim.value)
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val vpW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val vpH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val fitted = computeFittedRect(vpW, vpH, imageAspectRatio)

        LaunchedEffect(dragYAnim.value, scaleAnim.value, vpH) {
            val activeDrag = scaleAnim.value <= 1.02f && dragYAnim.value > 0f
            val progress = if (activeDrag) (dragYAnim.value / (vpH * 0.45f)).coerceIn(0f, 1f) else 0f
            val alpha = if (activeDrag) computeDragBackdropAlpha(dragYAnim.value, vpH) else 1f
            onDismissProgress(progress, alpha)
        }

        val pullScale = if (scaleAnim.value <= 1.02f && dragYAnim.value > 0f) {
            computeDragDismissScale(dragYAnim.value, vpH)
        } else {
            1f
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.id, vpW, vpH, imageAspectRatio) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { tapOffset ->
                            val (targetScale, targetOffset) = computeDoubleTapZoom(
                                tapOffset = tapOffset,
                                viewportWidth = vpW,
                                viewportHeight = vpH,
                                contentWidth = fitted.width,
                                contentHeight = fitted.height,
                                currentScale = scaleAnim.value,
                                targetScale = 2.5f,
                            )
                            val spec = FolioMotion.mediaZoomSpring<Float>()
                            scope.launch {
                                coroutineScope {
                                    launch { scaleAnim.animateTo(targetScale, spec) }
                                    launch { offsetXAnim.animateTo(targetOffset.x, spec) }
                                    launch { offsetYAnim.animateTo(targetOffset.y, spec) }
                                }
                            }
                        },
                        onLongPress = { onLongPress() },
                    )
                }
                .pointerInput(item.id, vpW, vpH, imageAspectRatio) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var pullingDown = false
                        var lastPanY = 0f
                        var didPinchOrPan = false
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)

                            if (pressedCount >= 2 || scaleAnim.value > 1.02f) {
                                didPinchOrPan = true
                                val currentScale = scaleAnim.value
                                val nextScale = (currentScale * zoomChange).coerceIn(0.78f, 4.8f)
                                val scaleRatio = if (currentScale > 0.01f) nextScale / currentScale else 1f
                                val centerX = vpW / 2f
                                val centerY = vpH / 2f
                                val rawX = if (pressedCount >= 2 && centroid.isSpecified) {
                                    (offsetXAnim.value + (centerX - centroid.x)) * scaleRatio - (centerX - centroid.x) + panChange.x
                                } else {
                                    offsetXAnim.value + panChange.x
                                }
                                val rawY = if (pressedCount >= 2 && centroid.isSpecified) {
                                    (offsetYAnim.value + (centerY - centroid.y)) * scaleRatio - (centerY - centroid.y) + panChange.y
                                } else {
                                    offsetYAnim.value + panChange.y
                                }
                                val softClamped = if (nextScale <= 1.02f) {
                                    Offset(rawX * 0.35f, rawY * 0.35f)
                                } else {
                                    Offset(rawX, rawY)
                                }
                                scope.launch {
                                    scaleAnim.snapTo(nextScale)
                                    offsetXAnim.snapTo(softClamped.x)
                                    offsetYAnim.snapTo(softClamped.y)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pressedCount == 1) {
                                val isVerticalDown = panChange.y > 0f && abs(panChange.y) > abs(panChange.x) * 1.15f
                                if (pullingDown || isVerticalDown) {
                                    pullingDown = true
                                    lastPanY = panChange.y
                                    val nextDragX = dragXAnim.value + panChange.x
                                    val nextDragY = (dragYAnim.value + panChange.y).coerceAtLeast(0f)
                                    scope.launch {
                                        dragXAnim.snapTo(nextDragX)
                                        dragYAnim.snapTo(nextDragY)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (didPinchOrPan) {
                            val clampedScale = scaleAnim.value.coerceIn(1f, 4f)
                            val clampedOffset = clampPanOffset(
                                offset = Offset(offsetXAnim.value, offsetYAnim.value),
                                scale = clampedScale,
                                contentWidth = fitted.width,
                                contentHeight = fitted.height,
                                viewportWidth = vpW,
                                viewportHeight = vpH,
                            )
                            val spec = FolioMotion.mediaZoomSpring<Float>()
                            scope.launch {
                                coroutineScope {
                                    launch { scaleAnim.animateTo(clampedScale, spec) }
                                    launch { offsetXAnim.animateTo(clampedOffset.x, spec) }
                                    launch { offsetYAnim.animateTo(clampedOffset.y, spec) }
                                }
                            }
                        }

                        if (pullingDown) {
                            val curDragY = dragYAnim.value
                            val curDragX = dragXAnim.value
                            if (curDragY > 160f || lastPanY > 24f) {
                                onPullDismiss(
                                    Offset(curDragX, curDragY),
                                    computeDragDismissScale(curDragY, vpH),
                                    computeDragBackdropAlpha(curDragY, vpH),
                                )
                            } else {
                                val spec = FolioMotion.mediaDismissSpring<Float>()
                                scope.launch {
                                    coroutineScope {
                                        launch { dragXAnim.animateTo(0f, spec) }
                                        launch { dragYAnim.animateTo(0f, spec) }
                                    }
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val effectiveScale = scaleAnim.value * pullScale
                        scaleX = effectiveScale
                        scaleY = effectiveScale
                        translationX = offsetXAnim.value + dragXAnim.value
                        translationY = offsetYAnim.value + dragYAnim.value
                    },
            ) {
                if (!highResLoaded) {
                    if (previewBmp != null && !previewBmp.isRecycled) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (thumbUrl.isNotBlank() && thumbUrl != imageUrl) {
                        AsyncImage(
                            model = thumbUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            onSuccess = { state ->
                                val s = state.painter.intrinsicSize
                                if (s.isSpecified && s.width > 0f && s.height > 0f) {
                                    val ratio = s.width / s.height
                                    imageAspectRatio = ratio
                                    onIntrinsicAspectRatio(ratio)
                                    registry?.recordAspectRatio(transitionKey, ratio)
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                androidx.compose.runtime.key(retryNonce) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        onLoading = {
                            isLoadingHighRes = true
                            loadFailed = false
                        },
                        onSuccess = { state ->
                            isLoadingHighRes = false
                            highResLoaded = true
                            loadFailed = false
                            onLoadedBitmap((state.result.image as? BitmapImage)?.bitmap)
                            val s = state.painter.intrinsicSize
                            if (s.isSpecified && s.width > 0f && s.height > 0f) {
                                val ratio = s.width / s.height
                                imageAspectRatio = ratio
                                onIntrinsicAspectRatio(ratio)
                                registry?.recordAspectRatio(transitionKey, ratio)
                            }
                        },
                        onError = {
                            isLoadingHighRes = false
                            loadFailed = true
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            AnimatedVisibility(
                visible = showLoadingIndicator && isOverlayOpen && dragYAnim.value <= 2f,
                enter = FolioMotion.overlayControlsEnter(),
                exit = FolioMotion.overlayControlsExit(),
            ) {
                GalleryLoadingPill()
            }

            if (loadFailed && !highResLoaded && isOverlayOpen) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xB8131317))
                        .border(0.75.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                        .clickable {
                            loadFailed = false
                            isLoadingHighRes = true
                            retryNonce++
                        }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "图片加载失败 · 点按重试",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryLoadingPill() {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(Color(0xA6131317))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            color = Color.White,
            strokeWidth = 2.dp,
            modifier = Modifier.size(20.dp),
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun LivePhotoGalleryPage(
    item: WeiboMediaItem,
    imageQualityTier: Int,
    isCurrentPage: Boolean,
    isOverlayOpen: Boolean,
    okHttpClient: OkHttpClient,
    onIntrinsicAspectRatio: (Float) -> Unit,
    onLoadedBitmap: (Bitmap?) -> Unit = {},
    onScaleChanged: (Float) -> Unit,
    onDismissProgress: (progress: Float, backdropAlpha: Float) -> Unit,
    onPullDismiss: (dragOffset: Offset, dragScale: Float, backdropAlpha: Float) -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    var isPlayingLive by remember(item.id) { mutableStateOf(false) }
    var isMuted by remember(item.id) { mutableStateOf(false) }
    var isBufferingLive by remember(item.id) { mutableStateOf(false) }
    var hasRenderedLiveFirstFrame by remember(item.id) { mutableStateOf(false) }
    var showLiveLoadingSpinner by remember(item.id) { mutableStateOf(false) }

    val exoPlayer = remember(item.id, item.videoUrl) {
        if (!item.videoUrl.isNullOrBlank()) {
            val dsFactory = OkHttpDataSource.Factory(okHttpClient)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(item.videoUrl!!))
                    prepare()
                    addListener(
                        object : Player.Listener {
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                when (playbackState) {
                                    Player.STATE_BUFFERING -> isBufferingLive = true
                                    Player.STATE_READY -> isBufferingLive = false
                                    Player.STATE_ENDED -> {
                                        isBufferingLive = false
                                        isPlayingLive = false
                                        seekTo(0)
                                        playWhenReady = false
                                    }
                                    Player.STATE_IDLE -> isBufferingLive = false
                                }
                            }

                            override fun onRenderedFirstFrame() {
                                hasRenderedLiveFirstFrame = true
                                isBufferingLive = false
                            }
                        },
                    )
                }
        } else {
            null
        }
    }

    LaunchedEffect(isPlayingLive, isBufferingLive, hasRenderedLiveFirstFrame) {
        if (isPlayingLive && (isBufferingLive || !hasRenderedLiveFirstFrame)) {
            delay(120L)
            if (isPlayingLive && (isBufferingLive || !hasRenderedLiveFirstFrame)) {
                showLiveLoadingSpinner = true
            }
        } else {
            showLiveLoadingSpinner = false
        }
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && isPlayingLive) {
            isPlayingLive = false
            exoPlayer?.pause()
            exoPlayer?.seekTo(0)
        }
    }

    LaunchedEffect(isMuted, exoPlayer) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer?.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ZoomableImagePage(
            item = item,
            imageUrl = item.imageUrlForTier(imageQualityTier),
            isOverlayOpen = isOverlayOpen,
            onIntrinsicAspectRatio = onIntrinsicAspectRatio,
            onLoadedBitmap = onLoadedBitmap,
            onScaleChanged = onScaleChanged,
            onDismissProgress = onDismissProgress,
            onPullDismiss = { off, sc, alpha ->
                isPlayingLive = false
                exoPlayer?.pause()
                onPullDismiss(off, sc, alpha)
            },
            onTap = {
                isPlayingLive = false
                exoPlayer?.pause()
                onTap()
            },
            onLongPress = onLongPress,
        )

        if (isPlayingLive && exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                    }
                },
                update = { view -> view.player = exoPlayer },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (hasRenderedLiveFirstFrame) 1f else 0f
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                isPlayingLive = false
                                exoPlayer.pause()
                                exoPlayer.seekTo(0)
                            },
                            onLongPress = { onLongPress() },
                        )
                    },
            )
        }

        AnimatedVisibility(
            visible = showLiveLoadingSpinner && isOverlayOpen,
            enter = FolioMotion.overlayControlsEnter(),
            exit = FolioMotion.overlayControlsExit(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            GalleryLoadingPill()
        }

        if (!item.videoUrl.isNullOrBlank()) {
            val isLiveLoadingNow = isPlayingLive && (isBufferingLive || !hasRenderedLiveFirstFrame)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isPlayingLive) FolioDesign.tokens.accent else Color(0xA6131317))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable {
                            val player = exoPlayer ?: return@clickable
                            if (isPlayingLive) {
                                isPlayingLive = false
                                player.pause()
                                player.seekTo(0)
                            } else {
                                player.seekTo(0)
                                player.volume = if (isMuted) 0f else 1f
                                player.playWhenReady = true
                                isPlayingLive = true
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isLiveLoadingNow) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MotionPhotosOn,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = when {
                                isLiveLoadingNow -> "加载实况中..."
                                isPlayingLive -> "实况播放中 · 点按停止"
                                else -> "LIVE · 点按播放实况"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                GalleryCapsuleIconButton(
                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "取消静音" else "静音",
                    onClick = { isMuted = !isMuted },
                )
            }
        }
    }
}

@Composable
private fun VideoPosterPage(
    item: WeiboMediaItem,
    onPlayClick: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = item.largeUrl.ifBlank { item.thumbnailUrl },
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xA6131317))
                .border(0.75.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                .clickable(onClick = onPlayClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayCircleFilled,
                contentDescription = "播放视频",
                tint = Color.White,
                modifier = Modifier.size(44.dp),
            )
        }
    }
}

@Composable
private fun GalleryCapsuleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xA6131317))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}

private suspend fun saveMediaItem(
    context: Context,
    okHttpClient: OkHttpClient,
    item: WeiboMediaItem,
    forceStaticImage: Boolean = false,
    imageQualityTier: Int = 2,
    saveOriginalByDefault: Boolean = true,
): Result<MediaSaveOutcome> {
    return when {
        item.type == WeiboMediaType.VIDEO && !item.videoUrl.isNullOrBlank() ->
            MediaStoreSaver.saveVideoToGallery(context, okHttpClient, item.videoUrl!!)
                .map { MediaSaveOutcome.Saved(it) }
        item.type == WeiboMediaType.LIVE_PHOTO && !forceStaticImage && !item.videoUrl.isNullOrBlank() ->
            MediaStoreSaver.saveVideoToGallery(context, okHttpClient, item.videoUrl!!, "Folio_Live")
                .map { MediaSaveOutcome.Saved(it) }
        else -> MediaStoreSaver.saveImageWithOutcome(
            context = context,
            okHttpClient = okHttpClient,
            item = item,
            preferredUrl = item.imageUrlForTier(imageQualityTier),
            saveOriginal = saveOriginalByDefault,
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Folio", text))
}
