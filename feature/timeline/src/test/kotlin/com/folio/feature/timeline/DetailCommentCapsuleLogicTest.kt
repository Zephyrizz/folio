package com.folio.feature.timeline

import com.folio.feature.timeline.detail.computeCommentCapsuleBottomDockPx
import com.folio.feature.timeline.detail.formatCollapsedCapsulePreview
import com.folio.feature.timeline.detail.shouldDismissInWindowSheet
import com.folio.feature.timeline.detail.shouldHideKeyboardOnCapsuleCollapse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailCommentCapsuleLogicTest {

    @Test
    fun `collapsed capsule rests exactly on navigation bar`() {
        val dockPx = computeCommentCapsuleBottomDockPx(
            expanded = false,
            showEmojiPanel = false,
            holdEmojiSlotUntilImeRises = false,
            imeBottomPx = 780,
            navBarBottomPx = 48,
            lastKnownImeHeightPx = 820,
            minEmojiPanelHeightPx = 680,
        )
        assertEquals(48, dockPx)
    }

    @Test
    fun `expanded keyboard state tracks ime height frame by frame`() {
        assertEquals(
            48,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 0,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
            ),
        )
        assertEquals(
            412,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 412,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
            ),
        )
        assertEquals(
            840,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 840,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
            ),
        )
    }

    @Test
    fun `emoji panel locks recorded keyboard height or fallback minimum`() {
        assertEquals(
            820,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = true,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 0,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
            ),
        )
        assertEquals(
            680,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = true,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 0,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 500,
                minEmojiPanelHeightPx = 680,
            ),
        )
    }

    @Test
    fun `switching from emoji back to keyboard holds slot until ime rises`() {
        assertEquals(
            820,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = true,
                imeBottomPx = 120,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
            ),
        )
        assertEquals(
            860,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = true,
                imeBottomPx = 860,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
            ),
        )
    }

    @Test
    fun `host-lifted sheet subtracts ime height to prevent double lifting`() {
        // Collapsed above nav bar
        assertEquals(
            48,
            computeCommentCapsuleBottomDockPx(
                expanded = false,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 0,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
                imeAlreadyLiftedByHost = true,
            ),
        )
        // Expanded with keyboard already lifting the Dialog window
        assertEquals(
            0,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 820,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
                imeAlreadyLiftedByHost = true,
            ),
        )
        // Emoji panel open with keyboard closed fills full recorded height
        assertEquals(
            820,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = true,
                holdEmojiSlotUntilImeRises = false,
                imeBottomPx = 0,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
                imeAlreadyLiftedByHost = true,
            ),
        )
        // Switching emoji back to keyboard shrinks smoothly as host rises
        assertEquals(
            520,
            computeCommentCapsuleBottomDockPx(
                expanded = true,
                showEmojiPanel = false,
                holdEmojiSlotUntilImeRises = true,
                imeBottomPx = 300,
                navBarBottomPx = 48,
                lastKnownImeHeightPx = 820,
                minEmojiPanelHeightPx = 680,
                imeAlreadyLiftedByHost = true,
            ),
        )
    }

    @Test
    fun `collapsed preview prioritizes draft and flattens newlines`() {
        val (text, isDraft) = formatCollapsedCapsulePreview(
            draftText = "  第一行\n第二行  ",
            replyTargetName = "小明",
            defaultPlaceholder = "写评论…",
        )
        assertEquals("[草稿] 第一行 第二行", text)
        assertTrue(isDraft)
    }

    @Test
    fun `collapsed preview shows reply target or default placeholder when draft empty`() {
        val (replyText, replyIsDraft) = formatCollapsedCapsulePreview(
            draftText = "   ",
            replyTargetName = "小明",
            defaultPlaceholder = "写评论…",
        )
        assertEquals("回复 @小明…", replyText)
        assertFalse(replyIsDraft)

        val (defaultText, defaultIsDraft) = formatCollapsedCapsulePreview(
            draftText = "",
            replyTargetName = null,
            defaultPlaceholder = "写评论…",
        )
        assertEquals("写评论…", defaultText)
        assertFalse(defaultIsDraft)
    }

    @Test
    fun `shouldDismissInWindowSheet respects drag distance threshold and fling velocity`() {
        // Small drag and slow release snaps back
        assertFalse(
            shouldDismissInWindowSheet(
                dragOffsetPx = 120f,
                sheetHeightPx = 1000f,
                velocityPxPerSec = 200f,
                minDragDistancePx = 280f,
                minVelocityPxPerSec = 1800f,
            ),
        )
        // Drag past threshold (minOf(280f, 280f)) dismisses
        assertTrue(
            shouldDismissInWindowSheet(
                dragOffsetPx = 300f,
                sheetHeightPx = 1000f,
                velocityPxPerSec = 0f,
                minDragDistancePx = 280f,
                minVelocityPxPerSec = 1800f,
            ),
        )
        // Fast downward fling dismisses even with short drag
        assertTrue(
            shouldDismissInWindowSheet(
                dragOffsetPx = 80f,
                sheetHeightPx = 1000f,
                velocityPxPerSec = 2100f,
                minDragDistancePx = 280f,
                minVelocityPxPerSec = 1800f,
            ),
        )
        // Upward fling never dismisses
        assertFalse(
            shouldDismissInWindowSheet(
                dragOffsetPx = 100f,
                sheetHeightPx = 1000f,
                velocityPxPerSec = -2200f,
                minDragDistancePx = 280f,
                minVelocityPxPerSec = 1800f,
            ),
        )
    }

    @Test
    fun `shouldHideKeyboardOnCapsuleCollapse triggers only on expanded to collapsed transition`() {
        assertTrue(shouldHideKeyboardOnCapsuleCollapse(wasExpanded = true, isExpanded = false))
        assertFalse(shouldHideKeyboardOnCapsuleCollapse(wasExpanded = false, isExpanded = false))
        assertFalse(shouldHideKeyboardOnCapsuleCollapse(wasExpanded = false, isExpanded = true))
        assertFalse(shouldHideKeyboardOnCapsuleCollapse(wasExpanded = true, isExpanded = true))
    }
}
