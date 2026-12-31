package com.folio.core.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Global runtime toggle controlling in-app & root predictive back transitions.
 */
val LocalPredictiveBackEnabled = staticCompositionLocalOf { true }

/**
 * Single source of truth for Folio's restrained, physics-driven motion system:
 * - Spatial motion uses critically-damped / near-critically-damped springs (interruptible, no draggy tail).
 * - Opacity & color transitions use crisp short tweens with `FolioEaseOut`.
 * - Tactile micro-interactions (like/favorite/switch/dock pill) retain a subtle calibrated bounce.
 */
object FolioMotion {
    const val DurationFadeFast = 130
    const val DurationFade = 180
    const val DurationColor = 180
    const val DurationHighlightIn = 150
    const val DurationHighlightOut = 640

    // Legacy duration constants retained for callers migrating incrementally
    const val DurationFast = DurationFade
    const val DurationMedium = 240
    const val DurationPage = 300
    const val DurationSheet = 340

    // Physics springs (spatial motion: critically damped + high launch velocity for zero-lag push/pop)
    const val PageSpringStiffness = 440f
    const val ModalSpringStiffness = 440f
    const val PageLaunchVelocity = 9.0f
    const val ModalLaunchVelocity = 7.5f
    const val GestureDismissLaunchVelocity = 7.5f

    // Anchored popover springs (snappy elastic unfold on open, instant zero-undershoot collapse on close)
    const val PopoverOpenStiffness = 540f
    const val PopoverOpenDampingRatio = 0.80f
    const val PopoverOpenLaunchVelocity = 3.2f
    const val PopoverCloseStiffness = 980f
    const val PopoverCloseLaunchVelocity = -4.5f

    fun launchVelocityFor(style: FolioPageStyle): Float = when (style) {
        FolioPageStyle.PUSH -> PageLaunchVelocity
        FolioPageStyle.MODAL -> ModalLaunchVelocity
    }

    fun <T> pageSpring(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = PageSpringStiffness)
    fun <T> modalSpring(): SpringSpec<T> = spring(dampingRatio = 1.0f, stiffness = ModalSpringStiffness)
    fun <T> chromeSpring(): SpringSpec<T> = spring(dampingRatio = 0.94f, stiffness = 480f)
    fun <T> pagerSpring(): SpringSpec<T> = spring(dampingRatio = 0.94f, stiffness = 520f)
    fun <T> microSpring(): SpringSpec<T> = spring(dampingRatio = 0.76f, stiffness = 620f)
    fun <T> pressSpring(): SpringSpec<T> = spring(dampingRatio = 0.88f, stiffness = 700f)

    // Media shared-element & gesture springs
    fun <T> mediaOpenSpring(): SpringSpec<T> = spring(dampingRatio = 0.88f, stiffness = 380f)
    fun <T> mediaCloseSpring(): SpringSpec<T> = spring(dampingRatio = 0.90f, stiffness = 420f)
    fun <T> mediaZoomSpring(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 420f)
    fun <T> mediaDismissSpring(): SpringSpec<T> = spring(dampingRatio = 0.84f, stiffness = 420f)

    // Typed spring specs with explicit visibility thresholds
    fun pageFloatSpring(): SpringSpec<Float> =
        spring(dampingRatio = 1.0f, stiffness = PageSpringStiffness, visibilityThreshold = 0.0025f)

    fun modalFloatSpring(): SpringSpec<Float> =
        spring(dampingRatio = 1.0f, stiffness = ModalSpringStiffness, visibilityThreshold = 0.0025f)

    fun popoverOpenFloatSpring(): SpringSpec<Float> =
        spring(
            dampingRatio = PopoverOpenDampingRatio,
            stiffness = PopoverOpenStiffness,
            visibilityThreshold = 0.002f,
        )

    fun popoverCloseFloatSpring(): SpringSpec<Float> =
        spring(
            dampingRatio = 1.0f,
            stiffness = PopoverCloseStiffness,
            visibilityThreshold = 0.003f,
        )

    fun pageIntOffsetSpring(): SpringSpec<IntOffset> =
        spring(dampingRatio = 1.0f, stiffness = PageSpringStiffness, visibilityThreshold = IntOffset(1, 1))

    fun modalIntOffsetSpring(): SpringSpec<IntOffset> =
        spring(dampingRatio = 1.0f, stiffness = ModalSpringStiffness, visibilityThreshold = IntOffset(1, 1))

    fun chromeIntOffsetSpring(): SpringSpec<IntOffset> =
        spring(dampingRatio = 0.94f, stiffness = 480f, visibilityThreshold = IntOffset(1, 1))

    fun chromeIntSizeSpring(): SpringSpec<IntSize> =
        spring(dampingRatio = 0.94f, stiffness = 480f, visibilityThreshold = IntSize(1, 1))

    fun pagerDpSpring(): SpringSpec<Dp> =
        spring(dampingRatio = 0.95f, stiffness = 460f, visibilityThreshold = 0.25.dp)

    fun microDpSpring(): SpringSpec<Dp> =
        spring(dampingRatio = 0.76f, stiffness = 620f, visibilityThreshold = 0.25.dp)

    fun pressDpSpring(): SpringSpec<Dp> =
        spring(dampingRatio = 0.88f, stiffness = 700f, visibilityThreshold = 0.25.dp)

    // Short ease-out specs (opacity & color)
    fun <T> fadeFastSpec(): TweenSpec<T> = tween(DurationFadeFast, easing = FolioEaseOut)
    fun <T> fadeSpec(): TweenSpec<T> = tween(DurationFade, easing = FolioEaseOut)
    fun <T> colorSpec(): TweenSpec<T> = tween(DurationColor, easing = FolioEaseOut)

    // Page transitions
    fun pushEnter(): EnterTransition =
        slideInHorizontally(pageIntOffsetSpring()) { it } +
            fadeIn(fadeFastSpec())

    fun popExit(): ExitTransition =
        slideOutHorizontally(pageIntOffsetSpring()) { it } +
            fadeOut(fadeFastSpec())

    fun pushPopContentTransform(isPush: Boolean): ContentTransform {
        return if (isPush) {
            (slideInHorizontally(pageIntOffsetSpring()) { it } +
                fadeIn(fadeFastSpec())) togetherWith
                (slideOutHorizontally(pageIntOffsetSpring()) { -(it * 0.20f).toInt() } +
                    fadeOut(fadeSpec(), targetAlpha = 0.90f))
        } else {
            (slideInHorizontally(pageIntOffsetSpring()) { -(it * 0.20f).toInt() } +
                fadeIn(fadeSpec(), initialAlpha = 0.90f)) togetherWith
                (slideOutHorizontally(pageIntOffsetSpring()) { it } +
                    fadeOut(fadeFastSpec()))
        }
    }

    fun modalEnter(): EnterTransition =
        slideInVertically(modalIntOffsetSpring()) { it } +
            fadeIn(fadeFastSpec())

    fun modalExit(): ExitTransition =
        slideOutVertically(modalIntOffsetSpring()) { it } +
            fadeOut(fadeFastSpec())

    fun mediaEnter(): EnterTransition =
        scaleIn(mediaOpenSpring(), initialScale = 0.94f) +
            fadeIn(fadeSpec())

    fun mediaExit(): ExitTransition =
        scaleOut(mediaCloseSpring(), targetScale = 0.96f) +
            fadeOut(fadeFastSpec())

    // Expandable panels (emoji pickers, staged media strip, inline diagnostic drawers)
    fun panelEnter(): EnterTransition =
        expandVertically(animationSpec = chromeIntSizeSpring()) +
            fadeIn(fadeFastSpec())

    fun panelExit(): ExitTransition =
        shrinkVertically(animationSpec = chromeIntSizeSpring()) +
            fadeOut(fadeFastSpec())

    // Floating chrome transitions
    fun chromeTopEnter(): EnterTransition =
        slideInVertically(animationSpec = chromeIntOffsetSpring()) { -it } +
            fadeIn(fadeFastSpec())

    fun chromeTopExit(): ExitTransition =
        slideOutVertically(animationSpec = chromeIntOffsetSpring()) { -it } +
            fadeOut(fadeFastSpec())

    fun chromeBottomEnter(): EnterTransition =
        slideInVertically(animationSpec = chromeIntOffsetSpring()) { it } +
            fadeIn(fadeFastSpec())

    fun chromeBottomExit(): ExitTransition =
        slideOutVertically(animationSpec = chromeIntOffsetSpring()) { it } +
            fadeOut(fadeFastSpec())

    fun fabEnter(): EnterTransition =
        slideInVertically(animationSpec = chromeIntOffsetSpring()) { it / 2 } +
            scaleIn(animationSpec = chromeSpring(), initialScale = 0.90f) +
            fadeIn(fadeFastSpec())

    fun fabExit(): ExitTransition =
        slideOutVertically(animationSpec = chromeIntOffsetSpring()) { it / 2 } +
            scaleOut(animationSpec = chromeSpring(), targetScale = 0.90f) +
            fadeOut(fadeFastSpec())

    fun pillBannerEnter(): EnterTransition =
        slideInVertically(animationSpec = chromeIntOffsetSpring()) { -it / 2 } +
            scaleIn(animationSpec = chromeSpring(), initialScale = 0.94f) +
            fadeIn(fadeFastSpec())

    fun pillBannerExit(): ExitTransition =
        slideOutVertically(animationSpec = chromeIntOffsetSpring()) { -it / 2 } +
            scaleOut(animationSpec = chromeSpring(), targetScale = 0.94f) +
            fadeOut(fadeFastSpec())

    fun popoverEnter(): EnterTransition =
        scaleIn(
            animationSpec = popoverOpenFloatSpring(),
            initialScale = 0.80f,
            transformOrigin = TransformOrigin(0.16f, 0f),
        ) + fadeIn(fadeFastSpec())

    fun popoverExit(): ExitTransition =
        scaleOut(
            animationSpec = popoverCloseFloatSpring(),
            targetScale = 0.80f,
            transformOrigin = TransformOrigin(0.16f, 0f),
        ) + fadeOut(tween(durationMillis = 110, easing = FolioEaseOut))

    // Media overlay HUD controls
    fun overlayControlsEnter(): EnterTransition = fadeIn(fadeSpec())
    fun overlayControlsExit(): ExitTransition = fadeOut(fadeFastSpec())

    // Subtle directional tab content settle
    fun tabContentTransform(direction: Int): ContentTransform {
        val sign = if (direction >= 0) 1 else -1
        return (slideInHorizontally(chromeIntOffsetSpring()) { (it * 0.14f * sign).toInt() } +
            fadeIn(fadeFastSpec())) togetherWith
            (slideOutHorizontally(chromeIntOffsetSpring()) { (-it * 0.10f * sign).toInt() } +
                fadeOut(fadeFastSpec()))
    }
}

/**
 * Per-frame visual transform values for anchored frosted popovers driven by a single spring [0..1].
 */
data class PopoverMotionFrame(
    val scaleX: Float,
    val scaleY: Float,
    val translationYPx: Float,
    val containerAlpha: Float,
    val contentAlpha: Float,
    val contentTranslationYPx: Float,
    val scrimAlpha: Float,
)

/**
 * Pure choreography mapping a spring progress value to container/content/scrim transforms so the
 * frosted shell unfolds slightly ahead of its menu rows on open and collapses cleanly on close.
 */
fun computePopoverMotionFrame(
    progress: Float,
    isOpening: Boolean,
    isDark: Boolean,
    maxRisePx: Float,
    contentDriftPx: Float,
): PopoverMotionFrame {
    val pClamped = progress.coerceIn(0f, 1f)
    val scaleX = (0.78f + 0.22f * progress).coerceAtLeast(0.70f)
    val scaleY = (0.66f + 0.34f * progress).coerceAtLeast(0.60f)
    val translationYPx = -(1f - progress) * maxRisePx
    val containerAlpha = if (isOpening) {
        (progress / 0.38f).coerceIn(0f, 1f)
    } else {
        (progress / 0.72f).coerceIn(0f, 1f)
    }
    val contentAlpha = if (isOpening) {
        ((progress - 0.10f) / 0.50f).coerceIn(0f, 1f)
    } else {
        ((progress - 0.16f) / 0.56f).coerceIn(0f, 1f)
    }
    val contentTranslationYPx = -(1f - pClamped) * contentDriftPx
    val scrimAlpha = pClamped * if (isDark) 0.22f else 0.055f
    return PopoverMotionFrame(
        scaleX = scaleX,
        scaleY = scaleY,
        translationYPx = translationYPx,
        containerAlpha = containerAlpha,
        contentAlpha = contentAlpha,
        contentTranslationYPx = contentTranslationYPx,
        scrimAlpha = scrimAlpha,
    )
}

/**
 * Scales the critically-damped popover dismiss launch velocity by [currentProgress] so closing
 * mid-open satisfies `|v0| < sqrt(k) * x0` and never undershoots past zero.
 */
fun popoverDismissLaunchVelocity(currentProgress: Float): Float =
    FolioMotion.PopoverCloseLaunchVelocity * currentProgress.coerceIn(0f, 1f)

/**
 * Triggers a restrained 1.0 -> 1.22 -> 1.0 tactile bounce ONLY when [active] transitions
 * from `false` to `true` for the given [key]. Prevents false bounces during LazyColumn recycling.
 */
@Composable
fun rememberTactileBounceScale(
    active: Boolean,
    key: Any? = Unit,
): Float {
    val scale = remember(key) { Animatable(1f) }
    var prevActive by remember(key) { mutableStateOf(active) }

    LaunchedEffect(key, active) {
        val justActivated = active && !prevActive
        prevActive = active
        if (justActivated) {
            scale.snapTo(1f)
            scale.animateTo(1.22f, tween(durationMillis = 90, easing = FolioEaseOut))
            scale.animateTo(1f, FolioMotion.microSpring())
        }
    }

    return scale.value
}

/**
 * Computes a subtle directional horizontal settle (`±14dp -> 0dp`) and opacity settle
 * (`0.72 -> 1.0`) whenever [tabOrdinal] changes after initial composition.
 */
@Composable
fun rememberDirectionalTabSettle(tabOrdinal: Int): Pair<Float, Float> {
    val offsetDp = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    var prevOrdinal by remember { mutableStateOf(tabOrdinal) }

    LaunchedEffect(tabOrdinal) {
        if (tabOrdinal != prevOrdinal) {
            val dir = if (tabOrdinal > prevOrdinal) 1f else -1f
            prevOrdinal = tabOrdinal
            offsetDp.snapTo(14f * dir)
            alpha.snapTo(0.72f)
            launch { offsetDp.animateTo(0f, FolioMotion.chromeSpring()) }
            launch { alpha.animateTo(1f, FolioMotion.fadeFastSpec()) }
        }
    }

    return offsetDp.value to alpha.value
}

/**
 * Linear-motor differentiated haptic feedback helper using native Android
 * `HapticFeedbackConstants` (zero `VIBRATE` permission required).
 */
val LocalHapticsEnabled = staticCompositionLocalOf { true }

@Stable
class FolioHaptics(
    private val view: View,
    private val enabled: Boolean = true,
) {

    fun tick() {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= 34) {
            HapticFeedbackConstants.SEGMENT_TICK
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code)
    }

    fun toggle(on: Boolean) {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= 34) {
            if (on) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF
        } else {
            HapticFeedbackConstants.CLOCK_TICK
        }
        view.performHapticFeedback(code)
    }

    fun confirm() {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else {
            HapticFeedbackConstants.VIRTUAL_KEY
        }
        view.performHapticFeedback(code)
    }

    fun like() {
        if (!enabled) return
        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
    }

    fun reject() {
        if (!enabled) return
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        view.performHapticFeedback(code)
    }
}

@Composable
fun rememberFolioHaptics(): FolioHaptics {
    val view = LocalView.current
    val enabled = LocalHapticsEnabled.current
    return remember(view, enabled) { FolioHaptics(view, enabled) }
}

/**
 * Direction-locked horizontal tab-swipe gesture (`|dx| > 16dp && |dx| > |dy| * 1.35`)
 * that coexists cleanly with vertical scrolling in `LazyColumn` and collapsible headers.
 */
fun Modifier.folioHorizontalTabSwipe(
    enabled: Boolean,
    canSwipePrev: Boolean,
    canSwipeNext: Boolean,
    onSwipePrev: () -> Unit,
    onSwipeNext: () -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }

    val currentCanPrev by rememberUpdatedState(canSwipePrev)
    val currentCanNext by rememberUpdatedState(canSwipeNext)
    val currentOnPrev by rememberUpdatedState(onSwipePrev)
    val currentOnNext by rememberUpdatedState(onSwipeNext)

    val lockSlopPx = with(density) { 16.dp.toPx() }
    val triggerPx = with(density) { 42.dp.toPx() }
    val maxFeedbackPx = with(density) { 56.dp.toPx() }

    this
        .pointerInput(enabled) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var totalDx = 0f
                var totalDy = 0f
                var lockedAxis = 0 // 0 = undecided, 1 = horizontal, -1 = vertical
                var pointerId = down.id

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointerId }
                        ?: event.changes.firstOrNull()
                        ?: break
                    pointerId = change.id
                    if (!change.pressed) break

                    val delta = change.positionChange()
                    totalDx += delta.x
                    totalDy += delta.y

                    if (lockedAxis == 0) {
                        if (abs(totalDx) > lockSlopPx && abs(totalDx) > abs(totalDy) * 1.35f) {
                            lockedAxis = 1
                        } else if (abs(totalDy) > lockSlopPx && abs(totalDy) > abs(totalDx)) {
                            lockedAxis = -1
                        }
                    }

                    if (lockedAxis == 1) {
                        change.consume()
                        val validDir = (totalDx > 0f && currentCanPrev) || (totalDx < 0f && currentCanNext)
                        val damping = if (validDir) 0.35f else 0.15f
                        val clamped = (totalDx * damping).coerceIn(-maxFeedbackPx, maxFeedbackPx)
                        scope.launch { dragOffsetX.snapTo(clamped) }
                    } else if (lockedAxis == -1) {
                        break
                    }
                }

                if (lockedAxis == 1) {
                    when {
                        totalDx > triggerPx && currentCanPrev -> currentOnPrev()
                        totalDx < -triggerPx && currentCanNext -> currentOnNext()
                    }
                }
                if (dragOffsetX.value != 0f) {
                    scope.launch {
                        dragOffsetX.animateTo(0f, FolioMotion.chromeSpring())
                    }
                }
            }
        }
        .graphicsLayer {
            translationX = dragOffsetX.value
        }
}
