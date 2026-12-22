package com.folio.core.ui

import com.folio.core.network.WeiboEmojiEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolioPagedEmojiPickerTest {

    private fun entry(i: Int) = WeiboEmojiEntry(
        phrase = "[e$i]",
        url = "https://example.com/$i.png",
        category = "全部",
    )

    @Test
    fun chunkEmojisIntoPages_splitsBy4x7Grid() {
        assertTrue(chunkEmojisIntoPages(emptyList()).isEmpty())

        val exactOnePage = (1..28).map(::entry)
        val onePage = chunkEmojisIntoPages(exactOnePage, columns = 7, rows = 4)
        assertEquals(1, onePage.size)
        assertEquals(28, onePage[0].size)

        val multiPage = (1..60).map(::entry)
        val pages = chunkEmojisIntoPages(multiPage, columns = 7, rows = 4)
        assertEquals(3, pages.size)
        assertEquals(28, pages[0].size)
        assertEquals(28, pages[1].size)
        assertEquals(4, pages[2].size)
        assertEquals("[e29]", pages[1][0].phrase)
        assertEquals("[e60]", pages[2].last().phrase)
    }
}
