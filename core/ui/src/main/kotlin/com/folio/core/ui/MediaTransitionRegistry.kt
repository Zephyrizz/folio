package com.folio.core.ui

import android.graphics.Bitmap
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.lang.ref.WeakReference

@Immutable
data class MediaSourceBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerRadiusPx: Float = 0f,
) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
    val centerX: Float get() = left + width / 2f
    val centerY: Float get() = top + height / 2f
    val isValid: Boolean get() = width > 1f && height > 1f

    fun offsetBy(dx: Float, dy: Float): MediaSourceBounds {
        return copy(left = left + dx, top = top + dy)
    }
}

fun mediaTransitionKey(itemId: String, fallbackUrl: String = ""): String {
    return itemId.trim().ifBlank { fallbackUrl.trim() }
}

@Stable
class MediaTransitionRegistry {
    private data class AnchorEntry(
        val token: Any,
        var bounds: MediaSourceBounds? = null,
        var coordinates: LayoutCoordinates? = null,
        var cornerRadiusPx: Float = 0f,
        var isCircle: Boolean = false,
    )

    private val anchorsByKey = mutableMapOf<String, MutableList<AnchorEntry>>()
    private val aspectRatiosByKey = mutableMapOf<String, Float>()
    private val previewBitmapsByKey = mutableMapOf<String, WeakReference<Bitmap>>()

    var hiddenKey by mutableStateOf<String?>(null)

    fun recordPreviewBitmap(key: String, bitmap: Bitmap?) {
        if (key.isBlank() || bitmap == null || bitmap.isRecycled) return
        previewBitmapsByKey[key] = WeakReference(bitmap)
    }

    fun lookupPreviewBitmap(key: String): Bitmap? {
        if (key.isBlank()) return null
        val bmp = previewBitmapsByKey[key]?.get()
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun recordAspectRatio(key: String, ratio: Float) {
        if (key.isNotBlank() && ratio.isFinite() && ratio > 0.05f) {
            aspectRatiosByKey[key] = ratio
        }
    }

    fun lookupAspectRatio(key: String): Float? {
        if (key.isBlank()) return null
        return aspectRatiosByKey[key]
    }

    fun updateBounds(key: String, token: Any, bounds: MediaSourceBounds) {
        if (key.isBlank() || !bounds.isValid) return
        val stack = anchorsByKey.getOrPut(key) { mutableListOf() }
        val existingIdx = stack.indexOfFirst { it.token === token }
        if (existingIdx >= 0) {
            val entry = stack[existingIdx]
            entry.bounds = bounds
            entry.coordinates = null
        } else {
            stack.add(AnchorEntry(token = token, bounds = bounds))
        }
    }

    fun updateAnchorCoordinates(
        key: String,
        token: Any,
        coordinates: LayoutCoordinates,
        cornerRadiusPx: Float,
        isCircle: Boolean,
    ) {
        if (key.isBlank() || !coordinates.isAttached) return
        val stack = anchorsByKey.getOrPut(key) { mutableListOf() }
        val existingIdx = stack.indexOfFirst { it.token === token }
        if (existingIdx >= 0) {
            val entry = stack[existingIdx]
            entry.coordinates = coordinates
            entry.bounds = null
            entry.cornerRadiusPx = cornerRadiusPx
            entry.isCircle = isCircle
        } else {
            stack.add(
                AnchorEntry(
                    token = token,
                    coordinates = coordinates,
                    cornerRadiusPx = cornerRadiusPx,
                    isCircle = isCircle,
                ),
            )
        }
    }

    fun unregister(key: String, token: Any) {
        val stack = anchorsByKey[key] ?: return
        stack.removeAll { it.token === token }
        if (stack.isEmpty()) {
            anchorsByKey.remove(key)
        }
    }

    fun lookupVisibleBounds(
        key: String,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        rootOffsetX: Float = 0f,
        rootOffsetY: Float = 0f,
    ): MediaSourceBounds? {
        if (key.isBlank() || viewportWidthPx <= 0f || viewportHeightPx <= 0f) return null
        val entry = anchorsByKey[key]?.lastOrNull() ?: return null
        val resolvedBounds = resolveEntryBounds(entry) ?: return null
        val local = resolvedBounds.offsetBy(-rootOffsetX, -rootOffsetY)
        if (!local.isValid) return null
        val intersectsViewport = local.right > 0f &&
            local.left < viewportWidthPx &&
            local.bottom > 0f &&
            local.top < viewportHeightPx
        return if (intersectsViewport) local else null
    }

    private fun resolveEntryBounds(entry: AnchorEntry): MediaSourceBounds? {
        val coords = entry.coordinates
        if (coords != null) {
            if (!coords.isAttached) return null
            val size = coords.size
            if (size.width <= 0 || size.height <= 0) return null
            val rect = coords.boundsInWindow()
            val radiusPx = if (entry.isCircle) {
                minOf(rect.width, rect.height) / 2f
            } else {
                entry.cornerRadiusPx
            }
            return MediaSourceBounds(
                left = rect.left,
                top = rect.top,
                width = rect.width,
                height = rect.height,
                cornerRadiusPx = radiusPx.coerceAtLeast(0f),
            ).takeIf { it.isValid }
        }
        return entry.bounds?.takeIf { it.isValid }
    }

    fun clearHiddenIfMatches(key: String?) {
        if (key != null && hiddenKey == key) {
            hiddenKey = null
        }
    }
}

val LocalMediaTransitionRegistry = staticCompositionLocalOf<MediaTransitionRegistry?> { null }

fun Modifier.folioMediaTransitionAnchor(
    key: String,
    cornerRadiusDp: Dp = 0.dp,
    isCircle: Boolean = false,
): Modifier = composed {
    val registry = LocalMediaTransitionRegistry.current ?: return@composed this
    if (key.isBlank()) return@composed this

    val token = remember { Any() }
    val density = LocalDensity.current
    val cornerRadiusPx = remember(density, cornerRadiusDp) {
        with(density) { cornerRadiusDp.toPx() }.coerceAtLeast(0f)
    }

    DisposableEffect(registry, key, token) {
        onDispose {
            registry.unregister(key, token)
        }
    }

    this
        .onGloballyPositioned { coords ->
            if (!coords.isAttached) return@onGloballyPositioned
            registry.updateAnchorCoordinates(
                key = key,
                token = token,
                coordinates = coords,
                cornerRadiusPx = cornerRadiusPx,
                isCircle = isCircle,
            )
        }
        .graphicsLayer {
            alpha = if (registry.hiddenKey == key) 0f else 1f
        }
}
