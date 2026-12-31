package com.folio.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolioPageTransitionMathTest {

    @Test
    fun effectiveCoverDepthHandlesEnterBackAndCommit() {
        assertEquals(0f, FolioPageTransitionMath.effectiveCoverDepth(0f, 0f, 0f), 1e-4f)
        assertEquals(1f, FolioPageTransitionMath.effectiveCoverDepth(1f, 0f, 0f), 1e-4f)
        assertEquals(0.5f, FolioPageTransitionMath.effectiveCoverDepth(1f, 0.5f, 0f), 1e-4f)
        assertEquals(0.25f, FolioPageTransitionMath.effectiveCoverDepth(1f, 0.5f, 0.5f), 1e-4f)
        assertEquals(0f, FolioPageTransitionMath.effectiveCoverDepth(1f, 0.5f, 1f), 1e-4f)
        // Clamps out-of-range inputs safely
        assertEquals(1f, FolioPageTransitionMath.effectiveCoverDepth(1.8f, -0.3f, -0.2f), 1e-4f)
        assertEquals(0f, FolioPageTransitionMath.effectiveCoverDepth(1f, 1.5f, 0f), 1e-4f)
    }

    @Test
    fun pushForegroundNormalTransitionSlidesFullWidthWithEdgeShadow() {
        val mid = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.PUSH,
            enterProgress = 0.5f,
            backProgress = 0f,
            dismissProgress = 0f,
            swipeFromRightEdge = false,
            touchYDeltaFraction = 0f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertEquals(500f, mid.translationX, 1e-3f)
        assertEquals(0f, mid.translationY, 1e-3f)
        assertEquals(1f, mid.scale, 1e-4f)
        assertEquals(0f, mid.cornerRadiusDp, 1e-4f)
        assertEquals(1f, mid.alpha, 1e-4f)
        assertEquals(1f, mid.edgeShadowAlpha, 1e-4f)

        val settled = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.PUSH,
            enterProgress = 1f,
            backProgress = 0f,
            dismissProgress = 0f,
            swipeFromRightEdge = false,
            touchYDeltaFraction = 0f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertEquals(0f, settled.translationX, 1e-3f)
        assertEquals(0f, settled.edgeShadowAlpha, 1e-4f)
    }

    @Test
    fun pushPredictiveBackShrinksRoundsAndRespectsEdgeDirection() {
        val fromLeft = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.PUSH,
            enterProgress = 1f,
            backProgress = 1f,
            dismissProgress = 0f,
            swipeFromRightEdge = false,
            touchYDeltaFraction = 0.5f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertEquals(80f, fromLeft.translationX, 1e-3f)
        assertEquals(14f, fromLeft.translationY, 1e-3f)
        assertEquals(0.90f, fromLeft.scale, 1e-4f)
        assertEquals(24f, fromLeft.cornerRadiusDp, 1e-4f)
        assertEquals(16f, fromLeft.shadowElevationDp, 1e-4f)
        assertEquals(1f, fromLeft.alpha, 1e-4f)

        val fromRight = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.PUSH,
            enterProgress = 1f,
            backProgress = 1f,
            dismissProgress = 0f,
            swipeFromRightEdge = true,
            touchYDeltaFraction = 0f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertEquals(-80f, fromRight.translationX, 1e-3f)
        assertEquals(0.90f, fromRight.scale, 1e-4f)

        val committing = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.PUSH,
            enterProgress = 1f,
            backProgress = 0.5f,
            dismissProgress = 0.5f,
            swipeFromRightEdge = false,
            touchYDeltaFraction = 0f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertTrue(committing.alpha in 0.49f..0.51f)
        assertTrue(committing.scale < fromLeft.scale + 0.05f)
        assertEquals(24f, committing.cornerRadiusDp, 1e-4f)
    }

    @Test
    fun modalForegroundRisesVerticallyAndShrinksOnPredictiveBack() {
        val entering = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.MODAL,
            enterProgress = 0.5f,
            backProgress = 0f,
            dismissProgress = 0f,
            swipeFromRightEdge = false,
            touchYDeltaFraction = 0f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertEquals(0f, entering.translationX, 1e-3f)
        assertEquals(1000f, entering.translationY, 1e-3f)
        assertEquals(12f, entering.cornerRadiusDp, 1e-3f)

        val predictive = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.MODAL,
            enterProgress = 1f,
            backProgress = 1f,
            dismissProgress = 0f,
            swipeFromRightEdge = true,
            touchYDeltaFraction = 0f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertEquals(0f, predictive.translationX, 1e-3f)
        assertEquals(160f, predictive.translationY, 1e-3f)
        assertEquals(0.91f, predictive.scale, 1e-4f)
        assertEquals(24f, predictive.cornerRadiusDp, 1e-4f)

        val dismissed = FolioPageTransitionMath.computeForegroundTransform(
            style = FolioPageStyle.MODAL,
            enterProgress = 1f,
            backProgress = 1f,
            dismissProgress = 1f,
            swipeFromRightEdge = false,
            touchYDeltaFraction = 0f,
            widthPx = 1000f,
            heightPx = 2000f,
        )
        assertEquals(0f, dismissed.alpha, 1e-4f)
        assertEquals(0.86f, dismissed.scale, 1e-4f)
    }

    @Test
    fun backdropTransformAppliesParallaxAndScrimByStyleAndTheme() {
        val pushLight = FolioPageTransitionMath.computeBackdropTransform(
            style = FolioPageStyle.PUSH,
            coverDepth = 1f,
            isDark = false,
            widthPx = 1000f,
        )
        assertEquals(-200f, pushLight.translationX, 1e-3f)
        assertEquals(1f, pushLight.scale, 1e-4f)
        assertEquals(0.10f, pushLight.scrimAlpha, 1e-4f)

        val pushDark = FolioPageTransitionMath.computeBackdropTransform(
            style = FolioPageStyle.PUSH,
            coverDepth = 0.5f,
            isDark = true,
            widthPx = 1000f,
        )
        assertEquals(-100f, pushDark.translationX, 1e-3f)
        assertEquals(0.12f, pushDark.scrimAlpha, 1e-4f)

        val modalLight = FolioPageTransitionMath.computeBackdropTransform(
            style = FolioPageStyle.MODAL,
            coverDepth = 1f,
            isDark = false,
            widthPx = 1000f,
        )
        assertEquals(0f, modalLight.translationX, 1e-3f)
        assertEquals(0.97f, modalLight.scale, 1e-4f)
        assertEquals(0.14f, modalLight.scrimAlpha, 1e-4f)

        val modalDark = FolioPageTransitionMath.computeBackdropTransform(
            style = FolioPageStyle.MODAL,
            coverDepth = 1f,
            isDark = true,
            widthPx = 1000f,
        )
        assertEquals(0.30f, modalDark.scrimAlpha, 1e-4f)
    }

    @Test
    fun resolveCommitBackProgressHandlesLiveDragOemCancelCommitAndStaleCancel() {
        // Active drag immediately returns live progress even if Animatable is still 0f
        assertEquals(
            0.35f,
            FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = true,
                liveProgress = 0.35f,
                returnAnimProgress = 0f,
                recentCancelledProgress = 0f,
                elapsedSinceCancelMs = 9999L,
            ),
            1e-4f,
        )
        // HyperOS short-drag cancel-then-commit within 240ms recovers the shrunken progress
        assertEquals(
            0.18f,
            FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = false,
                liveProgress = 0f,
                returnAnimProgress = 0.04f,
                recentCancelledProgress = 0.18f,
                elapsedSinceCancelMs = 90L,
            ),
            1e-4f,
        )
        // Genuine cancel well before a subsequent back press ignores stale progress
        assertEquals(
            0f,
            FolioPageTransitionMath.resolveCommitBackProgress(
                isDragging = false,
                liveProgress = 0f,
                returnAnimProgress = 0f,
                recentCancelledProgress = 0.28f,
                elapsedSinceCancelMs = 600L,
            ),
            1e-4f,
        )
    }
}
