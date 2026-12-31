package com.folio.core.ui

import android.os.SystemClock
import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

enum class FolioPageStyle {
    PUSH,
    MODAL,
}

@Immutable
data class FolioForegroundTransform(
    val translationX: Float,
    val translationY: Float,
    val scale: Float,
    val cornerRadiusDp: Float,
    val alpha: Float,
    val shadowElevationDp: Float,
    val edgeShadowAlpha: Float,
)

@Immutable
data class FolioBackdropTransform(
    val translationX: Float,
    val scale: Float,
    val scrimAlpha: Float,
)

/**
 * Pure Kotlin transition math for unified Push/Modal page transitions & Predictive Back.
 * Covered by unit tests in `FolioPageTransitionMathTest`.
 */
object FolioPageTransitionMath {
    private fun lerp(start: Float, stop: Float, fraction: Float): Float =
        start + (stop - start) * fraction

    fun effectiveCoverDepth(
        enterProgress: Float,
        backProgress: Float,
        dismissProgress: Float,
    ): Float {
        val ep = enterProgress.coerceIn(0f, 1f)
        val bp = backProgress.coerceIn(0f, 1f)
        val dp = dismissProgress.coerceIn(0f, 1f)
        return (ep * (1f - bp) * (1f - dp)).coerceIn(0f, 1f)
    }

    /**
     * Resolves the visual back progress at commit time so:
     * - Active drags read live synchronous progress (zero async snap lag).
     * - OEM short-drag sequences that emit onBackCancelled() immediately followed by
     *   onBackPressed() within [recentWindowMs] still continue smoothly from the shrunken frame.
     */
    fun resolveCommitBackProgress(
        isDragging: Boolean,
        liveProgress: Float,
        returnAnimProgress: Float,
        recentCancelledProgress: Float,
        elapsedSinceCancelMs: Long,
        recentWindowMs: Long = 240L,
    ): Float {
        val currentVisual = if (isDragging) liveProgress else returnAnimProgress
        val recent = if (elapsedSinceCancelMs in 0L..recentWindowMs) recentCancelledProgress else 0f
        return maxOf(currentVisual, recent).coerceIn(0f, 1f)
    }

    fun computeForegroundTransform(
        style: FolioPageStyle,
        enterProgress: Float,
        backProgress: Float,
        dismissProgress: Float,
        swipeFromRightEdge: Boolean,
        touchYDeltaFraction: Float,
        widthPx: Float,
        heightPx: Float,
    ): FolioForegroundTransform {
        val ep = enterProgress.coerceIn(0f, 1f)
        val bp = backProgress.coerceIn(0f, 1f)
        val dp = dismissProgress.coerceIn(0f, 1f)
        val tyDelta = touchYDeltaFraction.coerceIn(-1f, 1f)

        if (bp <= 0f && dp <= 0f) {
            return when (style) {
                FolioPageStyle.PUSH -> FolioForegroundTransform(
                    translationX = widthPx * (1f - ep),
                    translationY = 0f,
                    scale = 1f,
                    cornerRadiusDp = 0f,
                    alpha = 1f,
                    shadowElevationDp = 0f,
                    edgeShadowAlpha = if (ep in 0.001f..0.999f) 1f else 0f,
                )
                FolioPageStyle.MODAL -> FolioForegroundTransform(
                    translationX = 0f,
                    translationY = heightPx * (1f - ep),
                    scale = 1f,
                    cornerRadiusDp = (1f - ep) * 24f,
                    alpha = 1f,
                    shadowElevationDp = if (ep in 0.001f..0.999f) 12f else 0f,
                    edgeShadowAlpha = 0f,
                )
            }
        }

        return when (style) {
            FolioPageStyle.PUSH -> {
                val dir = if (swipeFromRightEdge) -1f else 1f
                val baseScale = lerp(1f, 0.90f, bp)
                val baseTx = dir * widthPx * 0.08f * bp
                val baseTy = tyDelta * 28f * bp
                val baseCorner = lerp(0f, 24f, bp)
                val baseShadow = lerp(0f, 16f, bp)

                val finalScale = if (dp > 0f) lerp(baseScale, 0.84f, dp) else baseScale
                val finalTx = if (dp > 0f) baseTx + dir * widthPx * 0.16f * dp else baseTx
                val finalCorner = if (dp > 0f) maxOf(baseCorner, 24f) else baseCorner
                val finalAlpha = (1f - dp).coerceIn(0f, 1f)
                val finalShadow = if (dp > 0f) lerp(maxOf(baseShadow, 12f), 0f, dp) else baseShadow

                FolioForegroundTransform(
                    translationX = finalTx,
                    translationY = baseTy,
                    scale = finalScale,
                    cornerRadiusDp = finalCorner,
                    alpha = finalAlpha,
                    shadowElevationDp = finalShadow,
                    edgeShadowAlpha = 0f,
                )
            }
            FolioPageStyle.MODAL -> {
                val baseScale = lerp(1f, 0.91f, bp)
                val baseTy = heightPx * 0.08f * bp
                val baseCorner = lerp(0f, 24f, bp)
                val baseShadow = lerp(0f, 16f, bp)

                val finalScale = if (dp > 0f) lerp(baseScale, 0.86f, dp) else baseScale
                val finalTy = if (dp > 0f) baseTy + heightPx * 0.22f * dp else baseTy
                val finalCorner = if (dp > 0f) maxOf(baseCorner, 24f) else baseCorner
                val finalAlpha = (1f - dp).coerceIn(0f, 1f)
                val finalShadow = if (dp > 0f) lerp(maxOf(baseShadow, 12f), 0f, dp) else baseShadow

                FolioForegroundTransform(
                    translationX = 0f,
                    translationY = finalTy,
                    scale = finalScale,
                    cornerRadiusDp = finalCorner,
                    alpha = finalAlpha,
                    shadowElevationDp = finalShadow,
                    edgeShadowAlpha = 0f,
                )
            }
        }
    }

    fun computeBackdropTransform(
        style: FolioPageStyle,
        coverDepth: Float,
        isDark: Boolean,
        widthPx: Float,
    ): FolioBackdropTransform {
        val d = coverDepth.coerceIn(0f, 1f)
        return when (style) {
            FolioPageStyle.PUSH -> FolioBackdropTransform(
                translationX = -widthPx * 0.20f * d,
                scale = 1f,
                scrimAlpha = (if (isDark) 0.24f else 0.10f) * d,
            )
            FolioPageStyle.MODAL -> FolioBackdropTransform(
                translationX = 0f,
                scale = lerp(1f, 0.97f, d),
                scrimAlpha = (if (isDark) 0.30f else 0.14f) * d,
            )
        }
    }
}

/**
 * Applies unified depth parallax (PUSH) or subtle scale-down (MODAL) plus a calm scrim
 * to any underlying screen covered by a [FolioPredictiveLayer] or [FolioPredictiveStack].
 * Reads [styleProvider] and [coverDepthProvider] strictly in layer/draw phases to avoid
 * per-frame recomposition of the underlying screen.
 */
fun Modifier.folioPageBackdrop(
    styleProvider: () -> FolioPageStyle,
    coverDepthProvider: () -> Float,
): Modifier = composed {
    val isDark = FolioDesign.tokens.isDark
    this
        .graphicsLayer {
            val d = coverDepthProvider().coerceIn(0f, 1f)
            if (d <= 0.0005f) {
                translationX = 0f
                scaleX = 1f
                scaleY = 1f
            } else {
                val t = FolioPageTransitionMath.computeBackdropTransform(
                    style = styleProvider(),
                    coverDepth = d,
                    isDark = isDark,
                    widthPx = size.width,
                )
                translationX = t.translationX
                scaleX = t.scale
                scaleY = t.scale
            }
        }
        .drawWithContent {
            drawContent()
            val d = coverDepthProvider().coerceIn(0f, 1f)
            if (d > 0.0005f) {
                val t = FolioPageTransitionMath.computeBackdropTransform(
                    style = styleProvider(),
                    coverDepth = d,
                    isDark = isDark,
                    widthPx = size.width,
                )
                if (t.scrimAlpha > 0.001f) {
                    drawRect(Color.Black.copy(alpha = t.scrimAlpha))
                }
            }
        }
}

/**
 * Convenience overload for a fixed [FolioPageStyle] with a deferred [coverDepthProvider].
 */
fun Modifier.folioPageBackdrop(
    style: FolioPageStyle,
    coverDepthProvider: () -> Float,
): Modifier = folioPageBackdrop(
    styleProvider = { style },
    coverDepthProvider = coverDepthProvider,
)

/**
 * Backward-compatible overload accepting an eager [coverDepth] value.
 */
fun Modifier.folioPageBackdrop(
    style: FolioPageStyle,
    coverDepth: Float,
): Modifier = folioPageBackdrop(
    styleProvider = { style },
    coverDepthProvider = { coverDepth },
)

/**
 * Tracks whether the current composition subtree is the active foreground page.
 * Backdrop pages kept mounted underneath a foreground overlay receive `false` so
 * nested `BackHandler` / `PredictiveBackHandler` instances never steal back events.
 */
val LocalPageIsForeground = compositionLocalOf { true }

/**
 * Exposes whether an enclosing [FolioPredictiveLayer] or [FolioPredictiveStack] is actively
 * animating a push/pop transition or predictive-back gesture. Exposed as a [State] holder via
 * `staticCompositionLocalOf` so transitions toggling motion state never force subtree recomposition.
 */
val LocalRouteMotionActive = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }

internal fun shouldApplyStateDuringRouteMotion(
    isRouteMoving: Boolean,
    hasChanged: Boolean,
    bypassHold: Boolean,
): Boolean = hasChanged && (!isRouteMoving || bypassHold)

/**
 * Collects a [StateFlow] while deferring non-interactive updates during active route push/pop/drag
 * transitions so async network responses arriving mid-flight never spike frame time.
 * Once the transition settles, the latest buffered emission is applied immediately in one frame.
 */
@Composable
fun <T> collectStateHoldingRouteMotion(
    flow: StateFlow<T>,
    bypassWhen: (held: T, incoming: T) -> Boolean = { _, _ -> false },
): State<T> {
    val motionActiveState = LocalRouteMotionActive.current
    val currentBypass by rememberUpdatedState(bypassWhen)
    val heldState = remember(flow) { mutableStateOf(flow.value) }

    LaunchedEffect(flow, motionActiveState) {
        var latest = flow.value
        if (latest != heldState.value && !motionActiveState.value) {
            heldState.value = latest
        }
        launch {
            flow.collect { incoming ->
                latest = incoming
                val current = heldState.value
                if (shouldApplyStateDuringRouteMotion(
                        isRouteMoving = motionActiveState.value,
                        hasChanged = incoming != current,
                        bypassHold = currentBypass(current, incoming),
                    )
                ) {
                    heldState.value = incoming
                }
            }
        }
        snapshotFlow { motionActiveState.value }
            .collect { isMoving ->
                if (!isMoving) {
                    val current = heldState.value
                    if (latest != current) {
                        heldState.value = latest
                    }
                }
            }
    }
    return heldState
}

/**
 * Unified back dispatcher honoring [LocalPredictiveBackEnabled] and [LocalPageIsForeground]:
 * - Enabled: collects real-time `PredictiveBackHandler` progress and distinguishes gesture commit from button press.
 * - Disabled: falls back cleanly to standard `BackHandler` invoking `onCommit(false)`.
 */
@Composable
fun FolioPredictiveBackEffect(
    enabled: Boolean,
    onProgress: (progress: Float, swipeFromRightEdge: Boolean, touchYFraction: Float) -> Unit,
    onCancel: () -> Unit,
    onCommit: (fromGesture: Boolean) -> Unit,
) {
    val predictiveEnabled = LocalPredictiveBackEnabled.current
    val effectiveEnabled = enabled && LocalPageIsForeground.current
    val currentOnProgress by rememberUpdatedState(onProgress)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnCommit by rememberUpdatedState(onCommit)

    if (predictiveEnabled) {
        PredictiveBackHandler(enabled = effectiveEnabled) { progressFlow ->
            var sawGesture = false
            var cancelled = false
            var initialTouchY = Float.NaN
            try {
                progressFlow.collect { event ->
                    sawGesture = true
                    if (initialTouchY.isNaN()) {
                        initialTouchY = event.touchY
                    }
                    val deltaFraction = ((event.touchY - initialTouchY) / 300f).coerceIn(-1f, 1f)
                    val fromRight = event.swipeEdge == BackEventCompat.EDGE_RIGHT
                    currentOnProgress(event.progress, fromRight, deltaFraction)
                }
            } catch (_: CancellationException) {
                cancelled = true
                currentOnCancel()
            }
            // Invoke onCommit OUTSIDE try/catch so disabling the handler during commit
            // (which triggers CancellationException in activity-compose) can never fire onCancel().
            if (!cancelled) {
                currentOnCommit(sawGesture)
            }
        }
    } else {
        BackHandler(enabled = effectiveEnabled) {
            currentOnCommit(false)
        }
    }
}

private class RoundedCornerShapeCache {
    private var lastHalfDp = -1
    private var cachedShape: RoundedCornerShape? = null

    fun get(cornerRadiusDp: Float): RoundedCornerShape {
        val halfDp = (cornerRadiusDp * 2f).toInt()
        val existing = cachedShape
        if (existing != null && lastHalfDp == halfDp) return existing
        val created = RoundedCornerShape((halfDp / 2f).dp)
        lastHalfDp = halfDp
        cachedShape = created
        return created
    }
}

private fun Modifier.folioForegroundSurface(
    style: FolioPageStyle,
    enterProgress: () -> Float,
    backProgress: () -> Float,
    dismissProgress: () -> Float,
    swipeFromRightEdge: () -> Boolean,
    touchYDeltaFraction: () -> Float,
): Modifier = composed {
    val density = LocalDensity.current
    val edgeShadowWidthPx = with(density) { 16.dp.toPx() }
    val shapeCache = remember { RoundedCornerShapeCache() }

    this
        .drawBehind {
            if (style != FolioPageStyle.PUSH) return@drawBehind
            val t = FolioPageTransitionMath.computeForegroundTransform(
                style = style,
                enterProgress = enterProgress(),
                backProgress = backProgress(),
                dismissProgress = dismissProgress(),
                swipeFromRightEdge = swipeFromRightEdge(),
                touchYDeltaFraction = touchYDeltaFraction(),
                widthPx = size.width,
                heightPx = size.height,
            )
            if (t.edgeShadowAlpha > 0.005f && t.translationX > 0.5f) {
                val left = t.translationX - edgeShadowWidthPx
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.14f * t.edgeShadowAlpha),
                        ),
                        startX = left,
                        endX = t.translationX,
                    ),
                    topLeft = Offset(left, 0f),
                    size = Size(edgeShadowWidthPx, size.height),
                )
            }
        }
        .graphicsLayer {
            val t = FolioPageTransitionMath.computeForegroundTransform(
                style = style,
                enterProgress = enterProgress(),
                backProgress = backProgress(),
                dismissProgress = dismissProgress(),
                swipeFromRightEdge = swipeFromRightEdge(),
                touchYDeltaFraction = touchYDeltaFraction(),
                widthPx = size.width,
                heightPx = size.height,
            )
            translationX = t.translationX
            translationY = t.translationY
            scaleX = t.scale
            scaleY = t.scale
            alpha = t.alpha
            shadowElevation = t.shadowElevationDp.dp.toPx()
            if (t.cornerRadiusDp > 0.5f) {
                shape = shapeCache.get(t.cornerRadiusDp)
                clip = true
            } else {
                shape = RectangleShape
                clip = false
            }
        }
}

private fun Modifier.blockPointerWhileExiting(exiting: Boolean): Modifier {
    return if (exiting) {
        this.pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                }
            }
        }
    } else {
        this
    }
}

/**
 * Single overlay page container with unified Push/Modal spring enter/exit,
 * real-time predictive back shrink + corner rounding, and live backdrop depth reporting.
 */
@Composable
fun FolioPredictiveLayer(
    visible: Boolean,
    style: FolioPageStyle = FolioPageStyle.PUSH,
    backEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onCoverDepthChange: (Float) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnCoverDepthChange by rememberUpdatedState(onCoverDepthChange)

    var mounted by remember { mutableStateOf(visible) }
    var isExiting by remember { mutableStateOf(false) }
    var isAnimatingTransition by remember { mutableStateOf(false) }
    var gestureDismissed by remember { mutableStateOf(false) }
    var isCommittingGesture by remember { mutableStateOf(false) }

    val enterProgress = remember { Animatable(if (visible) 1f else 0f) }
    val backReturnAnim = remember { Animatable(0f) }
    val dismissProgress = remember { Animatable(0f) }
    var isDraggingBack by remember { mutableStateOf(false) }
    var liveBackProgress by remember { mutableFloatStateOf(0f) }
    var committedBackProgress by remember { mutableFloatStateOf(0f) }
    var backReturnJob by remember { mutableStateOf<Job?>(null) }
    var commitJob by remember { mutableStateOf<Job?>(null) }
    var swipeFromRightEdge by remember { mutableStateOf(false) }
    var touchYDeltaFraction by remember { mutableFloatStateOf(0f) }
    var recentCancelledProgress by remember { mutableFloatStateOf(0f) }
    var recentCancelledFromRight by remember { mutableStateOf(false) }
    var recentCancelledTouchY by remember { mutableFloatStateOf(0f) }
    var recentCancelledAtMs by remember { mutableLongStateOf(0L) }

    fun activeBackProgress(): Float = when {
        isCommittingGesture -> committedBackProgress
        isDraggingBack -> liveBackProgress
        else -> backReturnAnim.value
    }

    val springSpec = remember(style) {
        if (style == FolioPageStyle.MODAL) FolioMotion.modalFloatSpring() else FolioMotion.pageFloatSpring()
    }

    LaunchedEffect(visible) {
        if (visible) {
            commitJob?.cancel()
            commitJob = null
            backReturnJob?.cancel()
            backReturnJob = null
            isDraggingBack = false
            liveBackProgress = 0f
            committedBackProgress = 0f
            recentCancelledProgress = 0f
            mounted = true
            isExiting = false
            isCommittingGesture = false
            gestureDismissed = false
            backReturnAnim.snapTo(0f)
            dismissProgress.snapTo(0f)
            touchYDeltaFraction = 0f
            if (enterProgress.value < 1f) {
                isAnimatingTransition = true
                try {
                    enterProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = springSpec,
                        initialVelocity = FolioMotion.launchVelocityFor(style),
                    )
                } finally {
                    isAnimatingTransition = false
                }
            }
        } else if (mounted) {
            backReturnJob?.cancel()
            backReturnJob = null
            if (gestureDismissed) {
                gestureDismissed = false
                isCommittingGesture = false
                isExiting = false
                isDraggingBack = false
                liveBackProgress = 0f
                committedBackProgress = 0f
                recentCancelledProgress = 0f
                backReturnAnim.snapTo(0f)
                dismissProgress.snapTo(0f)
                enterProgress.snapTo(0f)
                mounted = false
                currentOnCoverDepthChange(0f)
            } else {
                commitJob?.cancel()
                commitJob = null
                isDraggingBack = false
                liveBackProgress = 0f
                committedBackProgress = 0f
                recentCancelledProgress = 0f
                backReturnAnim.snapTo(0f)
                dismissProgress.snapTo(0f)
                isExiting = true
                isAnimatingTransition = true
                try {
                    enterProgress.animateTo(
                        targetValue = 0f,
                        animationSpec = springSpec,
                        initialVelocity = -FolioMotion.launchVelocityFor(style),
                    )
                } finally {
                    isAnimatingTransition = false
                    isExiting = false
                }
                mounted = false
                currentOnCoverDepthChange(0f)
            }
        }
    }

    LaunchedEffect(mounted) {
        if (!mounted) {
            currentOnCoverDepthChange(0f)
            return@LaunchedEffect
        }
        snapshotFlow {
            FolioPageTransitionMath.effectiveCoverDepth(
                enterProgress = enterProgress.value,
                backProgress = activeBackProgress(),
                dismissProgress = dismissProgress.value,
            )
        }
            .distinctUntilChanged()
            .collect { depth ->
                currentOnCoverDepthChange(depth)
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            backReturnJob?.cancel()
            commitJob?.cancel()
            currentOnCoverDepthChange(0f)
        }
    }

    if (!mounted) return

    FolioPredictiveBackEffect(
        enabled = visible && backEnabled && !isExiting && !isCommittingGesture,
        onProgress = { progress, fromRight, touchY ->
            if (isCommittingGesture || isExiting) return@FolioPredictiveBackEffect
            backReturnJob?.cancel()
            backReturnJob = null
            isDraggingBack = true
            swipeFromRightEdge = fromRight
            touchYDeltaFraction = touchY
            val clamped = progress.coerceIn(0f, 1f)
            liveBackProgress = clamped
            if (clamped > 0.01f) {
                recentCancelledProgress = 0f
            }
        },
        onCancel = {
            if (isCommittingGesture || isExiting) return@FolioPredictiveBackEffect
            val startP = liveBackProgress.coerceIn(0f, 1f)
            recentCancelledProgress = startP
            recentCancelledFromRight = swipeFromRightEdge
            recentCancelledTouchY = touchYDeltaFraction
            recentCancelledAtMs = SystemClock.uptimeMillis()
            isDraggingBack = false
            liveBackProgress = 0f
            backReturnJob?.cancel()
            backReturnJob = scope.launch {
                backReturnAnim.snapTo(startP)
                backReturnAnim.animateTo(0f, springSpec)
            }
        },
        onCommit = { _ ->
            if (isCommittingGesture || isExiting) return@FolioPredictiveBackEffect
            backReturnJob?.cancel()
            backReturnJob = null
            val elapsed = SystemClock.uptimeMillis() - recentCancelledAtMs
            val effectiveP = FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = isDraggingBack,
                liveProgress = liveBackProgress,
                returnAnimProgress = backReturnAnim.value,
                recentCancelledProgress = recentCancelledProgress,
                elapsedSinceCancelMs = elapsed,
            )
            if (effectiveP > 0.01f) {
                if (!isDraggingBack && backReturnAnim.value < recentCancelledProgress && elapsed in 0L..240L) {
                    swipeFromRightEdge = recentCancelledFromRight
                    touchYDeltaFraction = recentCancelledTouchY
                }
                committedBackProgress = effectiveP
                isDraggingBack = false
                liveBackProgress = 0f
                recentCancelledProgress = 0f
                isCommittingGesture = true
                commitJob?.cancel()
                commitJob = scope.launch {
                    backReturnAnim.snapTo(effectiveP)
                    dismissProgress.snapTo(0f)
                    isAnimatingTransition = true
                    try {
                        dismissProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = springSpec,
                            initialVelocity = FolioMotion.GestureDismissLaunchVelocity,
                        )
                    } finally {
                        isAnimatingTransition = false
                    }
                    gestureDismissed = true
                    currentOnDismiss()
                }
            } else {
                committedBackProgress = 0f
                isDraggingBack = false
                liveBackProgress = 0f
                recentCancelledProgress = 0f
                scope.launch { backReturnAnim.snapTo(0f) }
                currentOnDismiss()
            }
        },
    )

    val layerIsForeground = LocalPageIsForeground.current && visible && !isExiting && !isCommittingGesture
    val parentMotion = LocalRouteMotionActive.current
    val routeMotionActive = remember(parentMotion) {
        derivedStateOf {
            parentMotion.value ||
                isAnimatingTransition ||
                isDraggingBack ||
                isExiting ||
                isCommittingGesture ||
                enterProgress.isRunning ||
                backReturnAnim.isRunning ||
                dismissProgress.isRunning
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .folioForegroundSurface(
                style = style,
                enterProgress = { enterProgress.value },
                backProgress = { activeBackProgress() },
                dismissProgress = { dismissProgress.value },
                swipeFromRightEdge = { swipeFromRightEdge },
                touchYDeltaFraction = { touchYDeltaFraction },
            )
            .blockPointerWhileExiting(isExiting || isCommittingGesture),
    ) {
        CompositionLocalProvider(
            LocalPageIsForeground provides layerIsForeground,
            LocalRouteMotionActive provides routeMotionActive,
        ) {
            content()
        }
    }
}

/**
 * Multi-level navigation stack with SaveableStateHolder preservation, dual-layer rendering
 * (top + immediate predecessor), unified Push/Modal spring transitions, and real-time predictive back.
 */
@Composable
fun <T : Any> FolioPredictiveStack(
    items: List<T>,
    itemKey: (T) -> Any,
    styleOf: (T) -> FolioPageStyle = { FolioPageStyle.PUSH },
    backEnabled: Boolean = true,
    onPop: () -> Unit,
    onRootCoverChange: (depth: Float, style: FolioPageStyle) -> Unit = { _, _ -> },
    content: @Composable (T) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val stateHolder = rememberSaveableStateHolder()
    val currentOnPop by rememberUpdatedState(onPop)
    val currentOnRootCoverChange by rememberUpdatedState(onRootCoverChange)

    var prevItems by remember { mutableStateOf(items) }
    var exitingItem by remember { mutableStateOf<T?>(null) }
    var exitingKey by remember { mutableStateOf<Any?>(null) }
    var exitingStyle by remember { mutableStateOf(FolioPageStyle.PUSH) }
    var gestureDismissedKey by remember { mutableStateOf<Any?>(null) }
    var isCommittingGesture by remember { mutableStateOf(false) }
    var isAnimatingTransition by remember { mutableStateOf(false) }

    val topEnterProgress = remember { Animatable(if (items.isNotEmpty()) 1f else 0f) }
    val backReturnAnim = remember { Animatable(0f) }
    val dismissProgress = remember { Animatable(0f) }
    var isDraggingBack by remember { mutableStateOf(false) }
    var liveBackProgress by remember { mutableFloatStateOf(0f) }
    var committedBackProgress by remember { mutableFloatStateOf(0f) }
    var backReturnJob by remember { mutableStateOf<Job?>(null) }
    var commitJob by remember { mutableStateOf<Job?>(null) }
    var swipeFromRightEdge by remember { mutableStateOf(false) }
    var touchYDeltaFraction by remember { mutableFloatStateOf(0f) }
    var recentCancelledProgress by remember { mutableFloatStateOf(0f) }
    var recentCancelledFromRight by remember { mutableStateOf(false) }
    var recentCancelledTouchY by remember { mutableFloatStateOf(0f) }
    var recentCancelledAtMs by remember { mutableLongStateOf(0L) }

    fun activeBackProgress(): Float = when {
        isCommittingGesture -> committedBackProgress
        isDraggingBack -> liveBackProgress
        else -> backReturnAnim.value
    }

    val currentTop = items.lastOrNull()
    val currentTopKey = currentTop?.let(itemKey)
    val prevTop = prevItems.lastOrNull()
    val prevTopKey = prevTop?.let(itemKey)

    // Synchronous guards prevent a 1-frame flash before LaunchedEffect starts the push/pop spring
    val pendingPush = currentTop != null &&
        currentTopKey != prevTopKey &&
        items.size >= prevItems.size &&
        exitingItem == null
    val pendingPop = prevItems.isNotEmpty() &&
        items.size < prevItems.size &&
        prevTopKey != null &&
        gestureDismissedKey != prevTopKey &&
        exitingItem == null
    val pendingGesturePop = prevItems.isNotEmpty() &&
        items.size < prevItems.size &&
        prevTopKey != null &&
        gestureDismissedKey == prevTopKey &&
        exitingItem == null
    val effectiveExitingItem = exitingItem ?: if (pendingPop) prevTop else null
    val effectiveExitingKey = exitingKey ?: if (pendingPop) prevTopKey else null
    val effectiveExitingStyle = when {
        exitingItem != null -> exitingStyle
        pendingPop && prevTop != null -> styleOf(prevTop)
        else -> FolioPageStyle.PUSH
    }

    // Detect stack pushes / pops and orchestrate foreground animation
    LaunchedEffect(items.size, currentTopKey) {
        val oldItems = prevItems
        val oldTop = oldItems.lastOrNull()
        val oldTopKey = oldTop?.let(itemKey)

        when {
            // Stack cleared completely or popped programmatically
            oldItems.isNotEmpty() && items.size < oldItems.size && oldTopKey != null -> {
                backReturnJob?.cancel()
                backReturnJob = null
                commitJob?.cancel()
                commitJob = null
                isDraggingBack = false
                liveBackProgress = 0f
                committedBackProgress = 0f
                recentCancelledProgress = 0f
                if (gestureDismissedKey == oldTopKey) {
                    gestureDismissedKey = null
                    isCommittingGesture = false
                    exitingItem = null
                    exitingKey = null
                    backReturnAnim.snapTo(0f)
                    dismissProgress.snapTo(0f)
                    topEnterProgress.snapTo(if (items.isNotEmpty()) 1f else 0f)
                    prevItems = items
                    oldItems.map(itemKey).filterNot { key -> items.any { itemKey(it) == key } }
                        .forEach { stateHolder.removeState(it) }
                } else {
                    val style = styleOf(oldTop)
                    val spec = if (style == FolioPageStyle.MODAL) FolioMotion.modalFloatSpring() else FolioMotion.pageFloatSpring()
                    exitingItem = oldTop
                    exitingKey = oldTopKey
                    exitingStyle = style
                    isCommittingGesture = false
                    backReturnAnim.snapTo(0f)
                    dismissProgress.snapTo(0f)
                    topEnterProgress.snapTo(1f)
                    // Update prevItems BEFORE animating so pendingPop doesn't freeze enterProgress at 1f
                    prevItems = items
                    isAnimatingTransition = true
                    try {
                        topEnterProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = spec,
                            initialVelocity = -FolioMotion.launchVelocityFor(style),
                        )
                    } finally {
                        isAnimatingTransition = false
                    }
                    exitingItem = null
                    exitingKey = null
                    topEnterProgress.snapTo(if (items.isNotEmpty()) 1f else 0f)
                    oldItems.map(itemKey).filterNot { key -> items.any { itemKey(it) == key } }
                        .forEach { stateHolder.removeState(it) }
                }
            }
            // Pushed a new item or replaced top item
            currentTop != null && currentTopKey != oldTopKey && items.size >= oldItems.size -> {
                backReturnJob?.cancel()
                backReturnJob = null
                commitJob?.cancel()
                commitJob = null
                isDraggingBack = false
                liveBackProgress = 0f
                committedBackProgress = 0f
                recentCancelledProgress = 0f
                exitingItem = null
                exitingKey = null
                gestureDismissedKey = null
                isCommittingGesture = false
                val style = styleOf(currentTop)
                val spec = if (style == FolioPageStyle.MODAL) FolioMotion.modalFloatSpring() else FolioMotion.pageFloatSpring()
                backReturnAnim.snapTo(0f)
                dismissProgress.snapTo(0f)
                touchYDeltaFraction = 0f
                topEnterProgress.snapTo(0f)
                // Update prevItems BEFORE animating so pendingPush doesn't freeze enterProgress at 0f
                prevItems = items
                isAnimatingTransition = true
                try {
                    topEnterProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = spec,
                        initialVelocity = FolioMotion.launchVelocityFor(style),
                    )
                } finally {
                    isAnimatingTransition = false
                }
            }
            items.isEmpty() && exitingItem == null -> {
                backReturnJob?.cancel()
                backReturnJob = null
                commitJob?.cancel()
                commitJob = null
                isDraggingBack = false
                liveBackProgress = 0f
                committedBackProgress = 0f
                recentCancelledProgress = 0f
                topEnterProgress.snapTo(0f)
                backReturnAnim.snapTo(0f)
                dismissProgress.snapTo(0f)
                prevItems = items
            }
            else -> {
                prevItems = items
            }
        }
    }

    val activeForeground = effectiveExitingItem ?: currentTop
    val activeForegroundKey = effectiveExitingKey ?: currentTopKey
    val activeForegroundStyle = if (effectiveExitingItem != null) {
        effectiveExitingStyle
    } else {
        currentTop?.let(styleOf) ?: FolioPageStyle.PUSH
    }
    val activeSpring = remember(activeForegroundStyle) {
        if (activeForegroundStyle == FolioPageStyle.MODAL) FolioMotion.modalFloatSpring() else FolioMotion.pageFloatSpring()
    }

    // Immediate underlying page inside the stack (if any)
    val backdropItem = when {
        effectiveExitingItem != null -> items.lastOrNull()
        items.size >= 2 -> items[items.lastIndex - 1]
        else -> null
    }
    val backdropKey = backdropItem?.let(itemKey)

    // Report cover depth applied to root host (e.g. HomeScreen)
    val rootIsDirectlyBelowForeground = backdropItem == null && activeForeground != null
    LaunchedEffect(items.size, effectiveExitingItem != null, pendingGesturePop, rootIsDirectlyBelowForeground, activeForegroundStyle) {
        if (items.isEmpty() && effectiveExitingItem == null) {
            currentOnRootCoverChange(0f, FolioPageStyle.PUSH)
            return@LaunchedEffect
        }
        if (pendingGesturePop && items.isNotEmpty()) {
            currentOnRootCoverChange(1f, items.firstOrNull()?.let(styleOf) ?: FolioPageStyle.PUSH)
            return@LaunchedEffect
        }
        if (!rootIsDirectlyBelowForeground) {
            currentOnRootCoverChange(1f, items.firstOrNull()?.let(styleOf) ?: FolioPageStyle.PUSH)
            return@LaunchedEffect
        }
        snapshotFlow {
            FolioPageTransitionMath.effectiveCoverDepth(
                enterProgress = topEnterProgress.value,
                backProgress = activeBackProgress(),
                dismissProgress = dismissProgress.value,
            )
        }
            .distinctUntilChanged()
            .collect { depth ->
                currentOnRootCoverChange(depth, activeForegroundStyle)
            }
    }

    DisposableEffect(Unit) {
        onDispose {
            backReturnJob?.cancel()
            commitJob?.cancel()
            currentOnRootCoverChange(0f, FolioPageStyle.PUSH)
        }
    }

    if (activeForeground == null && backdropItem == null) return

    // Predictive back handles top item when idle (not during programmatic pop)
    FolioPredictiveBackEffect(
        enabled = items.isNotEmpty() && effectiveExitingItem == null && backEnabled && !isCommittingGesture,
        onProgress = { progress, fromRight, touchY ->
            if (isCommittingGesture || effectiveExitingItem != null) return@FolioPredictiveBackEffect
            backReturnJob?.cancel()
            backReturnJob = null
            isDraggingBack = true
            swipeFromRightEdge = fromRight
            touchYDeltaFraction = touchY
            val clamped = progress.coerceIn(0f, 1f)
            liveBackProgress = clamped
            if (clamped > 0.01f) {
                recentCancelledProgress = 0f
            }
        },
        onCancel = {
            if (isCommittingGesture || effectiveExitingItem != null) return@FolioPredictiveBackEffect
            val startP = liveBackProgress.coerceIn(0f, 1f)
            recentCancelledProgress = startP
            recentCancelledFromRight = swipeFromRightEdge
            recentCancelledTouchY = touchYDeltaFraction
            recentCancelledAtMs = SystemClock.uptimeMillis()
            isDraggingBack = false
            liveBackProgress = 0f
            backReturnJob?.cancel()
            backReturnJob = scope.launch {
                backReturnAnim.snapTo(startP)
                backReturnAnim.animateTo(0f, activeSpring)
            }
        },
        onCommit = { _ ->
            if (isCommittingGesture || effectiveExitingItem != null) return@FolioPredictiveBackEffect
            backReturnJob?.cancel()
            backReturnJob = null
            val topKey = currentTopKey
            val elapsed = SystemClock.uptimeMillis() - recentCancelledAtMs
            val effectiveP = FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = isDraggingBack,
                liveProgress = liveBackProgress,
                returnAnimProgress = backReturnAnim.value,
                recentCancelledProgress = recentCancelledProgress,
                elapsedSinceCancelMs = elapsed,
            )
            if (topKey != null && effectiveP > 0.01f) {
                if (!isDraggingBack && backReturnAnim.value < recentCancelledProgress && elapsed in 0L..240L) {
                    swipeFromRightEdge = recentCancelledFromRight
                    touchYDeltaFraction = recentCancelledTouchY
                }
                committedBackProgress = effectiveP
                isDraggingBack = false
                liveBackProgress = 0f
                recentCancelledProgress = 0f
                isCommittingGesture = true
                commitJob?.cancel()
                commitJob = scope.launch {
                    backReturnAnim.snapTo(effectiveP)
                    dismissProgress.snapTo(0f)
                    isAnimatingTransition = true
                    try {
                        dismissProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = activeSpring,
                            initialVelocity = FolioMotion.GestureDismissLaunchVelocity,
                        )
                    } finally {
                        isAnimatingTransition = false
                    }
                    gestureDismissedKey = topKey
                    currentOnPop()
                }
            } else {
                committedBackProgress = 0f
                isDraggingBack = false
                liveBackProgress = 0f
                recentCancelledProgress = 0f
                scope.launch { backReturnAnim.snapTo(0f) }
                currentOnPop()
            }
        },
    )

    val enterProgressProvider: () -> Float = {
        when {
            pendingPush -> 0f
            pendingPop -> 1f
            pendingGesturePop -> if (items.isNotEmpty()) 1f else 0f
            else -> topEnterProgress.value
        }
    }
    val backProgressProvider: () -> Float = {
        if (pendingGesturePop) 0f else activeBackProgress()
    }
    val dismissProgressProvider: () -> Float = {
        if (pendingGesturePop) 0f else dismissProgress.value
    }
    val effectiveCommitting = isCommittingGesture && !pendingGesturePop
    val topCoverDepthProvider: () -> Float = {
        FolioPageTransitionMath.effectiveCoverDepth(
            enterProgress = enterProgressProvider(),
            backProgress = backProgressProvider(),
            dismissProgress = dismissProgressProvider(),
        )
    }

    // Render backdrop & foreground inside a SINGLE keyed loop with a unified non-composed
    // modifier chain so moving a route between foreground and backdrop never disposes/recreates
    // it or tears down its modifier nodes (preserves live scroll position and avoids flicker!).
    val parentIsForeground = LocalPageIsForeground.current
    val parentMotion = LocalRouteMotionActive.current
    val pendingMotionState = remember { mutableStateOf(false) }
    pendingMotionState.value = pendingPush || pendingPop || effectiveExitingItem != null
    val routeMotionActive = remember(parentMotion) {
        derivedStateOf {
            parentMotion.value ||
                pendingMotionState.value ||
                isAnimatingTransition ||
                isDraggingBack ||
                isCommittingGesture ||
                topEnterProgress.isRunning ||
                backReturnAnim.isRunning ||
                dismissProgress.isRunning
        }
    }
    val isDark = FolioDesign.tokens.isDark
    val density = LocalDensity.current
    val edgeShadowWidthPx = with(density) { 16.dp.toPx() }
    val shapeCache = remember { RoundedCornerShapeCache() }
    val visibleEntries = buildList {
        if (backdropItem != null && backdropKey != null) {
            add(Triple(backdropItem, backdropKey, false))
        }
        if (activeForeground != null && activeForegroundKey != null) {
            add(Triple(activeForeground, activeForegroundKey, true))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        visibleEntries.forEach { (item, entryKey, isForegroundEntry) ->
            key(entryKey) {
                val entryIsActiveForeground = parentIsForeground &&
                    isForegroundEntry &&
                    effectiveExitingItem == null &&
                    !effectiveCommitting
                val blockPointer = isForegroundEntry && (effectiveExitingItem != null || effectiveCommitting)
                val entryModifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        if (!isForegroundEntry || activeForegroundStyle != FolioPageStyle.PUSH) return@drawBehind
                        val t = FolioPageTransitionMath.computeForegroundTransform(
                            style = activeForegroundStyle,
                            enterProgress = enterProgressProvider(),
                            backProgress = backProgressProvider(),
                            dismissProgress = dismissProgressProvider(),
                            swipeFromRightEdge = swipeFromRightEdge,
                            touchYDeltaFraction = touchYDeltaFraction,
                            widthPx = size.width,
                            heightPx = size.height,
                        )
                        if (t.edgeShadowAlpha > 0.005f && t.translationX > 0.5f) {
                            val left = t.translationX - edgeShadowWidthPx
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.14f * t.edgeShadowAlpha),
                                    ),
                                    startX = left,
                                    endX = t.translationX,
                                ),
                                topLeft = Offset(left, 0f),
                                size = Size(edgeShadowWidthPx, size.height),
                            )
                        }
                    }
                    .graphicsLayer {
                        if (isForegroundEntry) {
                            val t = FolioPageTransitionMath.computeForegroundTransform(
                                style = activeForegroundStyle,
                                enterProgress = enterProgressProvider(),
                                backProgress = backProgressProvider(),
                                dismissProgress = dismissProgressProvider(),
                                swipeFromRightEdge = swipeFromRightEdge,
                                touchYDeltaFraction = touchYDeltaFraction,
                                widthPx = size.width,
                                heightPx = size.height,
                            )
                            translationX = t.translationX
                            translationY = t.translationY
                            scaleX = t.scale
                            scaleY = t.scale
                            alpha = t.alpha
                            shadowElevation = t.shadowElevationDp.dp.toPx()
                            if (t.cornerRadiusDp > 0.5f) {
                                shape = shapeCache.get(t.cornerRadiusDp)
                                clip = true
                            } else {
                                shape = RectangleShape
                                clip = false
                            }
                        } else {
                            val d = topCoverDepthProvider().coerceIn(0f, 1f)
                            val t = if (d > 0.0005f) {
                                FolioPageTransitionMath.computeBackdropTransform(
                                    style = activeForegroundStyle,
                                    coverDepth = d,
                                    isDark = isDark,
                                    widthPx = size.width,
                                )
                            } else {
                                null
                            }
                            translationX = t?.translationX ?: 0f
                            translationY = 0f
                            scaleX = t?.scale ?: 1f
                            scaleY = t?.scale ?: 1f
                            alpha = 1f
                            shadowElevation = 0f
                            shape = RectangleShape
                            clip = false
                        }
                    }
                    .drawWithContent {
                        drawContent()
                        if (!isForegroundEntry) {
                            val d = topCoverDepthProvider().coerceIn(0f, 1f)
                            if (d > 0.0005f) {
                                val t = FolioPageTransitionMath.computeBackdropTransform(
                                    style = activeForegroundStyle,
                                    coverDepth = d,
                                    isDark = isDark,
                                    widthPx = size.width,
                                )
                                if (t.scrimAlpha > 0.001f) {
                                    drawRect(Color.Black.copy(alpha = t.scrimAlpha))
                                }
                            }
                        }
                    }
                    .blockPointerWhileExiting(blockPointer)
                Box(modifier = entryModifier) {
                    CompositionLocalProvider(
                        LocalPageIsForeground provides entryIsActiveForeground,
                        LocalRouteMotionActive provides routeMotionActive,
                    ) {
                        stateHolder.SaveableStateProvider(entryKey) {
                            content(item)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Drop-in wrapper around Material 3 [ModalBottomSheet] that honors [LocalPredictiveBackEnabled].
 * When predictive back is disabled, Material 3 skips registering its internal
 * `OnBackAnimationCallback`, while a standard [BackHandler] cleanly hides the sheet on back press.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolioModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    shape: androidx.compose.ui.graphics.Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    content: @Composable ColumnScope.() -> Unit,
) {
    val predictiveEnabled = LocalPredictiveBackEnabled.current
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val scope = rememberCoroutineScope()

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = contentWindowInsets,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = predictiveEnabled),
    ) {
        if (!predictiveEnabled) {
            BackHandler(enabled = true) {
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    if (!sheetState.isVisible) {
                        currentOnDismiss()
                    }
                }
            }
        }
        content()
    }
}
