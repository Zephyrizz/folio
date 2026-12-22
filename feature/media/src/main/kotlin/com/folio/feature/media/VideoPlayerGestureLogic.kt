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
