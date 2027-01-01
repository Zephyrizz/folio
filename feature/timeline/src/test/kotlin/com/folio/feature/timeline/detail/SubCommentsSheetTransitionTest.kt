package com.folio.feature.timeline.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubCommentsSheetTransitionTest {

    @Test
    fun `translationY is strictly continuous across predictive back commit handoff`() {
        val height = 1200f
        val backP = 0.65f

        val draggingFrame = computeSubCommentsSheetTranslationY(
            sheetHeightPx = height,
            openProgress = 1f,
            dragOffsetPx = 0f,
            predBackProgress = backP,
            isDismissing = false,
            dismissStartPredBackProgress = 0f,
        )
        val firstCommitFrame = computeSubCommentsSheetTranslationY(
            sheetHeightPx = height,
            openProgress = 1f,
            dragOffsetPx = 0f,
            predBackProgress = 0f,
            isDismissing = true,
            dismissStartPredBackProgress = backP,
        )
        assertEquals(draggingFrame, firstCommitFrame, 0.001f)
    }

    @Test
    fun `commit dismiss progresses monotonically from startOffset to full height`() {
        val height = 1000f
        val startP = 0.5f
        val startY = computeSubCommentsSheetTranslationY(
            sheetHeightPx = height,
            openProgress = 1f,
            dragOffsetPx = 0f,
            predBackProgress = 0f,
            isDismissing = true,
            dismissStartPredBackProgress = startP,
        )
        val midY = computeSubCommentsSheetTranslationY(
            sheetHeightPx = height,
            openProgress = 0.5f,
            dragOffsetPx = 0f,
            predBackProgress = 0f,
            isDismissing = true,
            dismissStartPredBackProgress = startP,
        )
        val endY = computeSubCommentsSheetTranslationY(
            sheetHeightPx = height,
            openProgress = 0f,
            dragOffsetPx = 0f,
            predBackProgress = 0f,
            isDismissing = true,
            dismissStartPredBackProgress = startP,
        )
        assertEquals(height * 0.42f * startP, startY, 0.001f)
        assertTrue(midY > startY && midY < endY)
        assertEquals(height, endY, 0.001f)
    }

    @Test
    fun `normal dismiss without predictive back uses full height interpolation`() {
        val height = 800f
        assertEquals(
            0f,
            computeSubCommentsSheetTranslationY(height, 1f, 0f, 0f, true, 0f),
            0.001f,
        )
        assertEquals(
            400f,
            computeSubCommentsSheetTranslationY(height, 0.5f, 0f, 0f, true, 0f),
            0.001f,
        )
        assertEquals(
            800f,
            computeSubCommentsSheetTranslationY(height, 0f, 0f, 0f, true, 0f),
            0.001f,
        )
    }
}
