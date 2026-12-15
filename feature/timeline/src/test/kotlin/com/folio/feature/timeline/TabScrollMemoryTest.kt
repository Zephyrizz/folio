package com.folio.feature.timeline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabScrollMemoryTest {

    @Test
    fun `scrolling down 20 items then reselecting jumps to top and second tap restores exact offset`() {
        val memory = TabScrollMemory()

        // User scrolled down 20 items
        val firstTap = memory.onReselectTab(
            tabIndex = 0,
            currentIndex = 20,
            currentOffset = 148,
            reselectRefresh = false,
        )
        assertEquals(ScrollCommand.SaveAndScrollToTop, firstTap)
        assertTrue(memory.hasSavedPosition(0))

        // At top now, user taps tab 0 again -> restores item 20, offset 148
        val secondTap = memory.onReselectTab(
            tabIndex = 0,
            currentIndex = 0,
            currentOffset = 0,
            reselectRefresh = false,
        )
        assertEquals(ScrollCommand.RestorePosition(index = 20, offset = 148), secondTap)
        assertFalse(memory.hasSavedPosition(0))
    }

    @Test
    fun `when reselectRefresh is enabled it scrolls to top and refreshes immediately`() {
        val memory = TabScrollMemory()
        val cmd = memory.onReselectTab(
            tabIndex = 0,
            currentIndex = 15,
            currentOffset = 30,
            reselectRefresh = true,
        )
        assertEquals(ScrollCommand.ScrollToTopAndRefresh, cmd)
        assertFalse(memory.hasSavedPosition(0))
    }
}
