package com.folio.core.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs

fun computeFittedRect(
    viewportWidth: Float,
    viewportHeight: Float,
    mediaAspectRatio: Float,
): MediaSourceBounds {
    if (viewportWidth <= 0f || viewportHeight <= 0f) {
        return MediaSourceBounds(0f, 0f, 0f, 0f, 0f)
    }
    val safeAspect = if (mediaAspectRatio.isFinite() && mediaAspectRatio > 0.05f) {
        mediaAspectRatio
    } else {
        viewportWidth / viewportHeight
    }
    val viewportAspect = viewportWidth / viewportHeight
    val width: Float
    val height: Float
    if (safeAspect >= viewportAspect) {
        width = viewportWidth
        height = viewportWidth / safeAspect
    } else {
        height = viewportHeight
        width = viewportHeight * safeAspect
    }
    return MediaSourceBounds(
        left = (viewportWidth - width) / 2f,
        top = (viewportHeight - height) / 2f,
        width = width,
        height = height,
        cornerRadiusPx = 0f,
    )
}

fun computeUltraLongLandingRect(
    viewportWidth: Float,
    viewportHeight: Float,
    topInsetPx: Float,
): MediaSourceBounds {
    if (viewportWidth <= 0f || viewportHeight <= 0f) {
        return MediaSourceBounds(0f, 0f, 0f, 0f, 0f)
    }
    val safeTop = topInsetPx.coerceIn(0f, (viewportHeight - 1f).coerceAtLeast(0f))
    return MediaSourceBounds(
        left = 0f,
        top = safeTop,
        width = viewportWidth,
        height = (viewportHeight - safeTop).coerceAtLeast(1f),
        cornerRadiusPx = 0f,
    )
}

fun lerpBounds(
    from: MediaSourceBounds,
    to: MediaSourceBounds,
    fraction: Float,
): MediaSourceBounds {
    val t = fraction
    return MediaSourceBounds(
        left = from.left + (to.left - from.left) * t,
        top = from.top + (to.top - from.top) * t,
        width = (from.width + (to.width - from.width) * t).coerceAtLeast(1f),
        height = (from.height + (to.height - from.height) * t).coerceAtLeast(1f),
        cornerRadiusPx = (from.cornerRadiusPx + (to.cornerRadiusPx - from.cornerRadiusPx) * t).coerceAtLeast(0f),
    )
}

fun applyDragToBounds(
    baseRect: MediaSourceBounds,
    dragOffsetX: Float,
    dragOffsetY: Float,
    dragScale: Float,
): MediaSourceBounds {
    val safeScale = dragScale.coerceAtLeast(0.1f)
    val newWidth = baseRect.width * safeScale
    val newHeight = baseRect.height * safeScale
    val newCenterX = baseRect.centerX + dragOffsetX
    val newCenterY = baseRect.centerY + dragOffsetY
    return MediaSourceBounds(
        left = newCenterX - newWidth / 2f,
        top = newCenterY - newHeight / 2f,
        width = newWidth,
        height = newHeight,
        cornerRadiusPx = baseRect.cornerRadiusPx * safeScale,
    )
}

fun computeDragDismissScale(
    dragY: Float,
    viewportHeight: Float,
): Float {
    if (dragY <= 0f || viewportHeight <= 0f) return 1f
    val progress = (dragY / (viewportHeight * 0.55f)).coerceIn(0f, 1f)
    return (1f - progress * 0.45f).coerceIn(0.55f, 1f)
}

fun computeDragBackdropAlpha(
    dragY: Float,
    viewportHeight: Float,
): Float {
    if (dragY <= 0f || viewportHeight <= 0f) return 1f
    val progress = (dragY / (viewportHeight * 0.45f)).coerceIn(0f, 1f)
    return (1f - progress * 0.92f).coerceIn(0.08f, 1f)
}

fun computeClosingBackdropAlpha(
    startBackdropAlpha: Float,
    closeProgress: Float,
): Float {
    return (startBackdropAlpha.coerceIn(0f, 1f) * (1f - closeProgress.coerceIn(0f, 1f))).coerceIn(0f, 1f)
}

fun resolveVideoAspectRatio(
    videoWidth: Int,
    videoHeight: Int,
    initialAspectRatio: Float,
    recordedAspectRatio: Float?,
    previewBitmapWidth: Int = 0,
    previewBitmapHeight: Int = 0,
    sourceBounds: MediaSourceBounds? = null,
    defaultAspectRatio: Float = 16f / 9f,
): Float {
    return when {
        videoWidth > 0 && videoHeight > 0 -> videoWidth.toFloat() / videoHeight.toFloat()
        initialAspectRatio.isFinite() && initialAspectRatio > 0.05f -> initialAspectRatio
        recordedAspectRatio != null && recordedAspectRatio.isFinite() && recordedAspectRatio > 0.05f -> recordedAspectRatio
        previewBitmapWidth > 0 && previewBitmapHeight > 0 -> previewBitmapWidth.toFloat() / previewBitmapHeight.toFloat()
        sourceBounds != null && sourceBounds.isValid -> sourceBounds.width / sourceBounds.height
        else -> defaultAspectRatio
    }
}

fun clampPanOffset(
    offset: Offset,
    scale: Float,
    contentWidth: Float,
    contentHeight: Float,
    viewportWidth: Float,
    viewportHeight: Float,
): Offset {
    if (scale <= 1.01f) return Offset.Zero
    val scaledW = contentWidth * scale
    val scaledH = contentHeight * scale
    val maxX = ((scaledW - viewportWidth) / 2f).coerceAtLeast(0f)
    val maxY = ((scaledH - viewportHeight) / 2f).coerceAtLeast(0f)
    return Offset(
        x = if (abs(maxX) < 0.5f) 0f else offset.x.coerceIn(-maxX, maxX),
        y = if (abs(maxY) < 0.5f) 0f else offset.y.coerceIn(-maxY, maxY),
    )
}

fun computeDoubleTapZoom(
    tapOffset: Offset,
    viewportWidth: Float,
    viewportHeight: Float,
    contentWidth: Float,
    contentHeight: Float,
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
    val clamped = clampPanOffset(
        offset = rawOffset,
        scale = safeTarget,
        contentWidth = contentWidth,
        contentHeight = contentHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
    )
    return safeTarget to clamped
}
