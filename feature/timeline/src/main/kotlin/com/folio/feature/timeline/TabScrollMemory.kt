package com.folio.feature.timeline

sealed class ScrollCommand {
    data object ScrollToTopAndRefresh : ScrollCommand()
    data object SaveAndScrollToTop : ScrollCommand()
    data class RestorePosition(val index: Int, val offset: Int) : ScrollCommand()
}

data class SavedScrollPosition(
    val index: Int = 0,
    val offset: Int = 0,
)

/**
 * Pure state machine implementing Share's classic "reselect current tab" gesture (`02` §2.1):
 * - When `reselectRefresh` is true: smoothly scroll to top and refresh.
 * - Otherwise:
 *   - If currently scrolled down (`index > 0 || offset > 0`), remember position and jump to top.
 *   - If already at top (`index == 0 && offset == 0`) and a saved position exists, restore it and clear memory.
 *   - If at top with no saved position, jump to top & refresh.
 */
class TabScrollMemory {
    private val savedByTab = mutableMapOf<Int, SavedScrollPosition>()

    fun onReselectTab(
        tabIndex: Int,
        currentIndex: Int,
        currentOffset: Int,
        reselectRefresh: Boolean,
    ): ScrollCommand {
        if (reselectRefresh) {
            savedByTab.remove(tabIndex)
            return ScrollCommand.ScrollToTopAndRefresh
        }

        if (currentIndex > 0 || currentOffset > 0) {
            savedByTab[tabIndex] = SavedScrollPosition(index = currentIndex, offset = currentOffset)
            return ScrollCommand.SaveAndScrollToTop
        }

        val saved = savedByTab.remove(tabIndex)
        return if (saved != null && (saved.index > 0 || saved.offset > 0)) {
            ScrollCommand.RestorePosition(index = saved.index, offset = saved.offset)
        } else {
            ScrollCommand.ScrollToTopAndRefresh
        }
    }

    fun hasSavedPosition(tabIndex: Int): Boolean = savedByTab.containsKey(tabIndex)

    fun clear(tabIndex: Int) {
        savedByTab.remove(tabIndex)
    }

    fun clearAll() {
        savedByTab.clear()
    }
}
