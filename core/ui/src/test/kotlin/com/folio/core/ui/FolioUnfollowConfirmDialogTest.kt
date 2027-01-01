package com.folio.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FolioUnfollowConfirmDialogTest {

    @Test
    fun `formats message with normal screen name`() {
        assertEquals("确认取关 米芋说 吗？", formatUnfollowConfirmMessage("米芋说"))
    }

    @Test
    fun `trims surrounding whitespace from screen name`() {
        assertEquals("确认取关 Folio用户 吗？", formatUnfollowConfirmMessage("  Folio用户  "))
    }

    @Test
    fun `falls back to generic label when screen name is blank`() {
        assertEquals("确认取关 该用户 吗？", formatUnfollowConfirmMessage("   "))
    }
}
