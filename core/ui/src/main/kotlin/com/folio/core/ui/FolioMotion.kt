package com.folio.core.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Global motion specifications adhering to `UI_DESIGN_SYSTEM.md` §5
 * (`cubic-bezier(0.22, 1, 0.36, 1)` restrained deceleration curve).
 */
object FolioMotion {
    const val DurationFast = 180
    const val DurationMedium = 260
    const val DurationPage = 340
    const val DurationSheet = 380

    fun pushEnter(): EnterTransition =
        slideInHorizontally(tween(DurationPage, easing = FolioEaseOut)) { it } +
            fadeIn(tween(DurationFast, easing = FolioEaseOut))

    fun popExit(): ExitTransition =
        slideOutHorizontally(tween(320, easing = FolioEaseOut)) { it } +
            fadeOut(tween(DurationFast, easing = FolioEaseOut))

    fun pushPopContentTransform(isPush: Boolean): ContentTransform {
        return if (isPush) {
            (slideInHorizontally(tween(DurationPage, easing = FolioEaseOut)) { it } +
                fadeIn(tween(DurationFast, easing = FolioEaseOut))) togetherWith
                (slideOutHorizontally(tween(DurationPage, easing = FolioEaseOut)) { -(it * 0.24f).toInt() } +
                    fadeOut(tween(DurationMedium, easing = FolioEaseOut), targetAlpha = 0.88f))
        } else {
            (slideInHorizontally(tween(320, easing = FolioEaseOut)) { -(it * 0.24f).toInt() } +
                fadeIn(tween(240, easing = FolioEaseOut), initialAlpha = 0.88f)) togetherWith
                (slideOutHorizontally(tween(320, easing = FolioEaseOut)) { it } +
                    fadeOut(tween(DurationFast, easing = FolioEaseOut)))
        }
    }

    fun modalEnter(): EnterTransition =
        slideInVertically(tween(360, easing = FolioEaseOut)) { it } +
            fadeIn(tween(200, easing = FolioEaseOut))

    fun modalExit(): ExitTransition =
        slideOutVertically(tween(320, easing = FolioEaseOut)) { it } +
            fadeOut(tween(DurationFast, easing = FolioEaseOut))

    fun mediaEnter(): EnterTransition =
        scaleIn(tween(240, easing = FolioEaseOut), initialScale = 0.94f) +
            fadeIn(tween(200, easing = FolioEaseOut))

    fun mediaExit(): ExitTransition =
        scaleOut(tween(200, easing = FolioEaseOut), targetScale = 0.96f) +
            fadeOut(tween(DurationFast, easing = FolioEaseOut))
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
                        dragOffsetX.animateTo(0f, tween(220, easing = FolioEaseOut))
                    }
                }
            }
        }
        .graphicsLayer {
            translationX = dragOffsetX.value
        }
}
