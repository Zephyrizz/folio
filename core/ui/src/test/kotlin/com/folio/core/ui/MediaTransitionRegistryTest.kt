package com.folio.core.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MediaTransitionRegistryTest {

    private class FakeLayoutCoordinates(
        override val size: IntSize,
        var attached: Boolean,
        var windowOrigin: Offset,
    ) : LayoutCoordinates {
        var boundsCalls: Int = 0
            private set

        override val providedAlignmentLines: Set<AlignmentLine> = emptySet()
        override val parentLayoutCoordinates: LayoutCoordinates? = null
        override val parentCoordinates: LayoutCoordinates? = null
        override val isAttached: Boolean
            get() = attached

        override fun windowToLocal(relativeToWindow: Offset): Offset = relativeToWindow - windowOrigin
        override fun localToWindow(relativeToLocal: Offset): Offset {
            boundsCalls += 1
            return relativeToLocal + windowOrigin
        }
        override fun localToRoot(relativeToLocal: Offset): Offset = relativeToLocal + windowOrigin
        override fun localPositionOf(
            sourceCoordinates: LayoutCoordinates,
            relativeToSource: Offset,
        ): Offset = relativeToSource

        override fun localBoundingBoxOf(
            sourceCoordinates: LayoutCoordinates,
            clipBounds: Boolean,
        ): Rect = Rect(0f, 0f, size.width.toFloat(), size.height.toFloat())

        override fun get(alignmentLine: AlignmentLine): Int = AlignmentLine.Unspecified
    }

    @Test
    fun updateAnchorCoordinatesDefersBoundsCalculationUntilLookup() {
        val registry = MediaTransitionRegistry()
        val token = Any()
        val coords = FakeLayoutCoordinates(
            size = IntSize(300, 200),
            attached = true,
            windowOrigin = Offset(40f, 120f),
        )

        registry.updateAnchorCoordinates(
            key = "img_1",
            token = token,
            coordinates = coords,
            cornerRadiusPx = 12f,
            isCircle = false,
        )
        assertEquals(0, coords.boundsCalls)

        val resolved = registry.lookupVisibleBounds(
            key = "img_1",
            viewportWidthPx = 1080f,
            viewportHeightPx = 2400f,
        )
        assertNotNull(resolved)
        assertEquals(40f, resolved!!.left, 0.01f)
        assertEquals(120f, resolved.top, 0.01f)
        assertEquals(300f, resolved.width, 0.01f)
        assertEquals(200f, resolved.height, 0.01f)
        assertEquals(12f, resolved.cornerRadiusPx, 0.01f)
        assertEquals(true, coords.boundsCalls > 0)
    }

    @Test
    fun detachedCoordinatesReturnNull() {
        val registry = MediaTransitionRegistry()
        val token = Any()
        val coords = FakeLayoutCoordinates(
            size = IntSize(200, 200),
            attached = true,
            windowOrigin = Offset.Zero,
        )
        registry.updateAnchorCoordinates(
            key = "img_detached",
            token = token,
            coordinates = coords,
            cornerRadiusPx = 8f,
            isCircle = true,
        )
        coords.attached = false

        val resolved = registry.lookupVisibleBounds(
            key = "img_detached",
            viewportWidthPx = 1080f,
            viewportHeightPx = 2400f,
        )
        assertNull(resolved)
    }

    @Test
    fun explicitUpdateBoundsAndUnregisterRemainCompatible() {
        val registry = MediaTransitionRegistry()
        val token = Any()
        registry.updateBounds(
            key = "img_explicit",
            token = token,
            bounds = MediaSourceBounds(left = 10f, top = 20f, width = 100f, height = 80f, cornerRadiusPx = 6f),
        )

        val hit = registry.lookupVisibleBounds(
            key = "img_explicit",
            viewportWidthPx = 1080f,
            viewportHeightPx = 2400f,
            rootOffsetX = 5f,
            rootOffsetY = 10f,
        )
        assertNotNull(hit)
        assertEquals(5f, hit!!.left, 0.01f)
        assertEquals(10f, hit.top, 0.01f)

        registry.unregister("img_explicit", token)
        assertNull(
            registry.lookupVisibleBounds(
                key = "img_explicit",
                viewportWidthPx = 1080f,
                viewportHeightPx = 2400f,
            ),
        )
    }
}
