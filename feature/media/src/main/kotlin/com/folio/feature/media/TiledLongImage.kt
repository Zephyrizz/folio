package com.folio.feature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import androidx.compose.animation.core.Animatable
import com.folio.core.ui.FolioMotion
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs

private data class LongImageTile(
    val index: Int,
    val rect: Rect,
    val imageWidth: Int,
)

internal fun clampLongImageOffset(
    offset: Offset,
    scale: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): Offset {
    if (scale <= 1.01f) return Offset.Zero
    val maxX = ((viewportWidth * scale - viewportWidth) / 2f).coerceAtLeast(0f)
    val maxY = ((viewportHeight * scale - viewportHeight) / 2f).coerceAtLeast(0f)
    return Offset(
        x = if (abs(maxX) < 0.5f) 0f else offset.x.coerceIn(-maxX, maxX),
        y = if (abs(maxY) < 0.5f) 0f else offset.y.coerceIn(-maxY, maxY),
    )
}

internal fun computeLongImageDoubleTapZoom(
    tapOffset: Offset,
    viewportWidth: Float,
    viewportHeight: Float,
    currentScale: Float,
    targetScale: Float = 2.5f,
): Pair<Float, Offset> {
    if (currentScale > 1.2f) {
        return 1f to Offset.Zero
    }
    val safeTarget = targetScale.coerceIn(1.5f, 4f)
    val cx = viewportWidth / 2f
    val cy = viewportHeight / 2f
    val rawOffset = Offset(
        x = (cx - tapOffset.x) * (safeTarget - 1f),
        y = (cy - tapOffset.y) * (safeTarget - 1f),
    )
    val clamped = clampLongImageOffset(
        offset = rawOffset,
        scale = safeTarget,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )
    return safeTarget to clamped
}

internal fun computeLongImagePanStep(
    currentOffset: Offset,
    panDelta: Offset,
    scale: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): Pair<Offset, Float> {
    if (scale <= 1.01f) {
        return Offset.Zero to -panDelta.y
    }
    val rawX = currentOffset.x + panDelta.x
    val rawY = currentOffset.y + panDelta.y
    val clamped = clampLongImageOffset(
        offset = Offset(rawX, rawY),
        scale = scale,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )
    // Positive LazyListState.dispatchRawDelta scrolls down (opposite of upward finger drag).
    val scrollDelta = (clamped.y - rawY) / scale
    return clamped to scrollDelta
}

internal fun resolveLongImageTopVisiblePx(
    initialTopInsetPx: Float,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
): Float {
    if (firstVisibleItemIndex > 0) return 0f
    return (initialTopInsetPx - firstVisibleItemScrollOffset).coerceAtLeast(0f)
}

internal enum class LongImageScrollChromeAction {
    NONE,
    HIDE,
    SHOW,
}

internal data class LongImageScrollChromeTracker(
    val prevIndex: Int = 0,
    val prevOffset: Int = 0,
    val upwardAccumPx: Int = 0,
    val downwardAccumPx: Int = 0,
)

internal fun evaluateLongImageScrollChrome(
    tracker: LongImageScrollChromeTracker,
    isScrollInProgress: Boolean,
    currIndex: Int,
    currOffset: Int,
    hideThresholdPx: Int,
    revealDeltaPx: Int,
): Pair<LongImageScrollChromeTracker, LongImageScrollChromeAction> {
    if (!isScrollInProgress) {
        return tracker.copy(
            prevIndex = currIndex,
            prevOffset = currOffset,
            upwardAccumPx = 0,
            downwardAccumPx = 0,
        ) to LongImageScrollChromeAction.NONE
    }
    val indexDelta = currIndex - tracker.prevIndex
    val boundaryStep = (revealDeltaPx + hideThresholdPx).coerceAtLeast(1)
    val rawStepPx = when {
        indexDelta == 0 -> currOffset - tracker.prevOffset
        indexDelta > 0 -> boundaryStep
        else -> -boundaryStep
    }
    return when {
        rawStepPx > 0 -> {
            val nextDown = tracker.downwardAccumPx + rawStepPx
            val shouldHide = (currIndex > 0 || currOffset > hideThresholdPx) && nextDown >= hideThresholdPx
            tracker.copy(
                prevIndex = currIndex,
                prevOffset = currOffset,
                upwardAccumPx = 0,
                downwardAccumPx = if (shouldHide) 0 else nextDown,
            ) to if (shouldHide) LongImageScrollChromeAction.HIDE else LongImageScrollChromeAction.NONE
        }
        rawStepPx < 0 -> {
            val nextUp = tracker.upwardAccumPx - rawStepPx
            val shouldShow = (currIndex == 0 && currOffset <= hideThresholdPx) || nextUp >= revealDeltaPx
            tracker.copy(
                prevIndex = currIndex,
                prevOffset = currOffset,
                upwardAccumPx = if (shouldShow) 0 else nextUp,
                downwardAccumPx = 0,
            ) to if (shouldShow) LongImageScrollChromeAction.SHOW else LongImageScrollChromeAction.NONE
        }
        else -> tracker.copy(prevIndex = currIndex, prevOffset = currOffset) to LongImageScrollChromeAction.NONE
    }
}

/**
 * Renders ultra-long Weibo images using Android's native `BitmapRegionDecoder` sliced into
 * crisp vertical tiles starting from the top (`y = 0`), preventing blur or OOM.
 * Supports animated double-tap zoom around the tap point, two-finger pinch zoom,
 * and single-finger panning with seamless vertical list scrolling while zoomed.
 */
@Composable
fun TiledLongImage(
    url: String,
    okHttpClient: OkHttpClient,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onScaleChanged: (Float) -> Unit = {},
    previewBitmap: Bitmap? = null,
    onUserScrollDown: () -> Unit = {},
    onUserScrollUp: () -> Unit = {},
    onVisibleTopOffsetPxChanged: (Float) -> Unit = {},
    topToolbarClearance: Dp = 60.dp,
    bottomClearance: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val effectiveTopClearance = statusTop + topToolbarClearance
    val effectiveTopClearancePx = with(density) { effectiveTopClearance.toPx() }
    val hideThresholdPx = with(density) { 20.dp.toPx() }.toInt()
    val revealDeltaPx = with(density) { 24.dp.toPx() }.toInt()
    val currentOnUserScrollDown by rememberUpdatedState(onUserScrollDown)
    val currentOnUserScrollUp by rememberUpdatedState(onUserScrollUp)
    val currentOnVisibleTopOffsetPxChanged by rememberUpdatedState(onVisibleTopOffsetPxChanged)

    var cachedFile by remember(url) { mutableStateOf<File?>(null) }
    var decoder by remember(url) { mutableStateOf<BitmapRegionDecoder?>(null) }
    var tiles by remember(url) { mutableStateOf<List<LongImageTile>>(emptyList()) }
    var loadError by remember(url) { mutableStateOf<String?>(null) }
    var firstTileReady by remember(url) { mutableStateOf(false) }

    val scaleAnim = remember(url) { Animatable(1f) }
    val offsetXAnim = remember(url) { Animatable(0f) }
    val offsetYAnim = remember(url) { Animatable(0f) }

    LaunchedEffect(scaleAnim.value) {
        onScaleChanged(scaleAnim.value)
    }

    LaunchedEffect(listState, effectiveTopClearancePx) {
        var tracker = LongImageScrollChromeTracker(
            prevIndex = listState.firstVisibleItemIndex,
            prevOffset = listState.firstVisibleItemScrollOffset,
        )
        currentOnVisibleTopOffsetPxChanged(
            resolveLongImageTopVisiblePx(effectiveTopClearancePx, tracker.prevIndex, tracker.prevOffset),
        )
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.isScrollInProgress,
            )
        }.collect { (currIndex, currOffset, isScrolling) ->
            currentOnVisibleTopOffsetPxChanged(
                resolveLongImageTopVisiblePx(effectiveTopClearancePx, currIndex, currOffset),
            )
            val (nextTracker, action) = evaluateLongImageScrollChrome(
                tracker = tracker,
                isScrollInProgress = isScrolling,
                currIndex = currIndex,
                currOffset = currOffset,
                hideThresholdPx = hideThresholdPx,
                revealDeltaPx = revealDeltaPx,
            )
            tracker = nextTracker
            when (action) {
                LongImageScrollChromeAction.HIDE -> currentOnUserScrollDown()
                LongImageScrollChromeAction.SHOW -> currentOnUserScrollUp()
                LongImageScrollChromeAction.NONE -> Unit
            }
        }
    }

    DisposableEffect(url) {
        onDispose {
            onScaleChanged(1f)
        }
    }

    LaunchedEffect(url) {
        loadError = null
        tiles = emptyList()
        firstTileReady = false
        runCatching {
            val file = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "long_img_cache").apply { mkdirs() }
                val key = sha256Hex(url)
                val target = File(dir, "$key.img")
                if (!target.exists() || target.length() == 0L) {
                    val bytes = MediaStoreSaver.downloadBytes(okHttpClient, url)
                    target.writeBytes(bytes)
                } else {
                    runCatching { target.setLastModified(System.currentTimeMillis()) }
                }
                target
            }
            val regionDecoder = withContext(Dispatchers.IO) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(file.absolutePath)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(file.absolutePath, false)
                }
            } ?: error("不支持分片解码该超长图")

            val imgWidth = regionDecoder.width.coerceAtLeast(1)
            val imgHeight = regionDecoder.height.coerceAtLeast(1)
            val tileHeightPx = 1200
            val builtTiles = mutableListOf<LongImageTile>()
            var y = 0
            var idx = 0
            while (y < imgHeight) {
                val bottom = minOf(y + tileHeightPx, imgHeight)
                builtTiles += LongImageTile(
                    index = idx++,
                    rect = Rect(0, y, imgWidth, bottom),
                    imageWidth = imgWidth,
                )
                y = bottom
            }
            cachedFile = file
            decoder = regionDecoder
            tiles = builtTiles
        }.onFailure { err ->
            loadError = err.message ?: "超长图加载失败"
        }
    }

    DisposableEffect(decoder) {
        val current = decoder
        onDispose {
            runCatching { current?.recycle() }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val vpW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val vpH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val viewportWidthDpPx = with(density) { maxWidth.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(url, vpW, vpH) {
                    detectTapGestures(
                        onTap = { onTap() },
                        onDoubleTap = { tapOffset ->
                            val (targetScale, targetOffset) = computeLongImageDoubleTapZoom(
                                tapOffset = tapOffset,
                                viewportWidth = vpW,
                                viewportHeight = vpH,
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
                .pointerInput(url, vpW, vpH) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var didPinchOrPan = false
                        var singleFingerMoved = 0f
                        var curScale = scaleAnim.value
                        var curOffX = offsetXAnim.value
                        var curOffY = offsetYAnim.value

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                didPinchOrPan = true
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                val nextScale = (curScale * zoomChange).coerceIn(0.8f, 4.5f)
                                val scaleRatio = if (curScale > 0.01f) nextScale / curScale else 1f
                                val centerX = vpW / 2f
                                val centerY = vpH / 2f
                                val rawX = if (centroid.isSpecified) {
                                    (curOffX + (centerX - centroid.x)) * scaleRatio - (centerX - centroid.x) + panChange.x
                                } else {
                                    curOffX + panChange.x
                                }
                                val rawY = if (centroid.isSpecified) {
                                    (curOffY + (centerY - centroid.y)) * scaleRatio - (centerY - centroid.y) + panChange.y
                                } else {
                                    curOffY + panChange.y
                                }
                                if (nextScale <= 1.02f) {
                                    curOffX = rawX * 0.35f
                                    curOffY = rawY * 0.35f
                                } else {
                                    curOffX = rawX
                                    curOffY = rawY
                                }
                                curScale = nextScale
                                val snapS = curScale
                                val snapX = curOffX
                                val snapY = curOffY
                                scope.launch {
                                    scaleAnim.snapTo(snapS)
                                    offsetXAnim.snapTo(snapX)
                                    offsetYAnim.snapTo(snapY)
                                }
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pressedCount == 1 && curScale > 1.02f) {
                                val panChange = event.calculatePan()
                                singleFingerMoved += panChange.getDistance()
                                if (didPinchOrPan || singleFingerMoved > touchSlop) {
                                    didPinchOrPan = true
                                    val (nextOffset, scrollDelta) = computeLongImagePanStep(
                                        currentOffset = Offset(curOffX, curOffY),
                                        panDelta = panChange,
                                        scale = curScale,
                                        viewportWidth = vpW,
                                        viewportHeight = vpH,
                                    )
                                    curOffX = nextOffset.x
                                    curOffY = nextOffset.y
                                    val snapX = curOffX
                                    val snapY = curOffY
                                    scope.launch {
                                        offsetXAnim.snapTo(snapX)
                                        offsetYAnim.snapTo(snapY)
                                    }
                                    if (abs(scrollDelta) > 0.01f) {
                                        listState.dispatchRawDelta(scrollDelta)
                                    }
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        if (didPinchOrPan) {
                            val clampedScale = curScale.coerceIn(1f, 4f)
                            val clampedOffset = clampLongImageOffset(
                                offset = Offset(curOffX, curOffY),
                                scale = clampedScale,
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
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val hasPreview = previewBitmap != null && !previewBitmap.isRecycled
            if (loadError == null && !firstTileReady && hasPreview) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = effectiveTopClearance),
                ) {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            when {
                loadError != null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = loadError ?: "超长图加载失败",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                decoder == null || tiles.isEmpty() -> {
                    if (hasPreview) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.85f),
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
                else -> {
                    val activeDecoder = decoder!!
                    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = scaleAnim.value <= 1.02f,
                        contentPadding = PaddingValues(
                            top = effectiveTopClearance,
                            bottom = navBottom + bottomClearance,
                        ),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = scaleAnim.value
                                scaleY = scaleAnim.value
                                translationX = offsetXAnim.value
                                translationY = offsetYAnim.value
                            },
                    ) {
                        items(tiles, key = { "${cachedFile?.name}_${it.index}" }) { tile ->
                            val tileHeightDp = with(density) {
                                val scaledPx = viewportWidthDpPx * (tile.rect.height().toFloat() / tile.imageWidth.toFloat())
                                scaledPx.toDp()
                            }
                            var bitmap by remember(tile.index, activeDecoder) { mutableStateOf<Bitmap?>(null) }

                            LaunchedEffect(tile.index, activeDecoder) {
                                val decoded = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val opts = BitmapFactory.Options().apply {
                                            inPreferredConfig = Bitmap.Config.ARGB_8888
                                        }
                                        synchronized(activeDecoder) {
                                            activeDecoder.decodeRegion(tile.rect, opts)
                                        }
                                    }.getOrNull()
                                }
                                bitmap = decoded
                                if (tile.index == 0 && decoded != null) {
                                    firstTileReady = true
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(tileHeightDp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val bmp = bitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else if (!hasPreview || tile.index > 0) {
                                    CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(24)
}
