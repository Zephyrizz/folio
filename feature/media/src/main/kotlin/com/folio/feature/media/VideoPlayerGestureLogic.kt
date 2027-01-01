package com.folio.feature.media

import kotlin.math.abs

internal enum class VideoGestureMode {
    NONE,
    LONG_PRESS_BOOST,
    VERTICAL_BRIGHTNESS,
    VERTICAL_VOLUME,
    HORIZONTAL_SEEK,
}

internal fun canActivateLongPressBoost(mode: VideoGestureMode): Boolean =
    mode == VideoGestureMode.NONE

internal fun shouldApplyVerticalAdjustment(mode: VideoGestureMode): Boolean =
    mode == VideoGestureMode.VERTICAL_BRIGHTNESS || mode == VideoGestureMode.VERTICAL_VOLUME

internal fun shouldApplyHorizontalSeek(mode: VideoGestureMode): Boolean =
    mode == VideoGestureMode.HORIZONTAL_SEEK

internal fun resolveLockedGestureMode(
    currentMode: VideoGestureMode,
    totalDx: Float,
    totalDy: Float,
    touchSlop: Float,
    downX: Float,
    viewportWidthPx: Float,
): VideoGestureMode {
    if (currentMode != VideoGestureMode.NONE) {
        return currentMode
    }
    if (abs(totalDx) <= touchSlop && abs(totalDy) <= touchSlop) {
        return VideoGestureMode.NONE
    }
    return if (abs(totalDy) >= abs(totalDx)) {
        if (downX < viewportWidthPx / 2f) {
            VideoGestureMode.VERTICAL_BRIGHTNESS
        } else {
            VideoGestureMode.VERTICAL_VOLUME
        }
    } else {
        VideoGestureMode.HORIZONTAL_SEEK
    }
}

internal data class VideoSubtitleLayerTransform(
    val visible: Boolean,
    val scale: Float,
    val translationX: Float,
    val alpha: Float,
)

internal fun computeVideoSubtitleLayerTransform(
    isOpening: Boolean,
    isClosing: Boolean,
    isSharedClose: Boolean,
    isInPipMode: Boolean,
    predictiveProgress: Float,
    predictiveSwipeFromRight: Boolean,
    viewportWidthPx: Float,
    closeProgress: Float,
    closeStartScale: Float,
    closeStartTx: Float,
): VideoSubtitleLayerTransform {
    if (isOpening) {
        return VideoSubtitleLayerTransform(
            visible = false,
            scale = 1f,
            translationX = 0f,
            alpha = 0f,
        )
    }
    if (isInPipMode) {
        return VideoSubtitleLayerTransform(
            visible = !isClosing,
            scale = 1f,
            translationX = 0f,
            alpha = if (isClosing) 0f else 1f,
        )
    }
    if (isClosing) {
        val cp = closeProgress.coerceIn(0f, 1f)
        val alpha = if (isSharedClose) {
            (1f - cp * 3f).coerceIn(0f, 1f)
        } else {
            (1f - cp).coerceIn(0f, 1f)
        }
        return VideoSubtitleLayerTransform(
            visible = alpha > 0.001f,
            scale = closeStartScale * (1f - 0.14f * cp),
            translationX = closeStartTx * (1f + 0.35f * cp),
            alpha = alpha,
        )
    }
    val p = predictiveProgress.coerceIn(0f, 1f)
    val dir = if (predictiveSwipeFromRight) -1f else 1f
    return VideoSubtitleLayerTransform(
        visible = true,
        scale = if (p > 0f) 1f - 0.16f * p else 1f,
        translationX = if (p > 0f) dir * viewportWidthPx * 0.06f * p else 0f,
        alpha = 1f,
    )
}
