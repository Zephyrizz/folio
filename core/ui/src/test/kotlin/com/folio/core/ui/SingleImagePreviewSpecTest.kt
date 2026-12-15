package com.folio.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SingleImagePreviewSpecTest {

    @Test
    fun `landscape keeps aspect ratio and fills width`() {
        val spec = singleImagePreviewSpec(1600, 900, maxHeightRatio = 1.5f)

        assertEquals(1f / (1600f / 900f), spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `three by four portrait is shown completely`() {
        val spec = singleImagePreviewSpec(1080, 1440, maxHeightRatio = 1.5f)

        assertEquals(4f / 3f, spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertTrue(spec.portrait)
    }

    @Test
    fun `nine by sixteen portrait is capped and cropped from top`() {
        val spec = singleImagePreviewSpec(1080, 1920, maxHeightRatio = 1.5f)

        assertEquals(1.5f, spec.heightRatio, 0.0001f)
        assertTrue(spec.cropped)
        assertTrue(spec.portrait)
    }

    @Test
    fun `panorama is capped to avoid a thin strip`() {
        val spec = singleImagePreviewSpec(4000, 1000, maxHeightRatio = 1.5f)

        assertEquals(1f / 2.4f, spec.heightRatio, 0.0001f)
        assertTrue(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `square image uses full width and square height`() {
        val spec = singleImagePreviewSpec(800, 800, maxHeightRatio = 1.5f)

        assertEquals(1f, spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `missing dimensions fall back to three by two preview`() {
        val spec = singleImagePreviewSpec(0, 0, maxHeightRatio = 1.5f)

        assertEquals(0.66f, spec.heightRatio, 0.0001f)
        assertFalse(spec.cropped)
        assertFalse(spec.portrait)
    }

    @Test
    fun `short screen height further caps portrait preview`() {
        val spec = singleImagePreviewSpec(1080, 1440, maxHeightRatio = 0.9f)

        assertEquals(0.9f, spec.heightRatio, 0.0001f)
        assertTrue(spec.cropped)
        assertTrue(spec.portrait)
    }
}
