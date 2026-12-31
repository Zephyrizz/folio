package com.folio.feature.discovery

import com.folio.core.database.HotSearchCategoryConfig
import com.folio.core.network.HotSearchCategory
import com.folio.core.network.SuperTopicItem
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.network.WeiboUserProfile
import com.folio.feature.discovery.search.SearchBackAction
import com.folio.feature.discovery.search.SearchDiscoveryUiState
import com.folio.feature.discovery.search.clearedToLanding
import com.folio.feature.discovery.search.resolveSearchBackAction
import com.folio.feature.discovery.search.resolveSelectedHotSearchCategory
import com.folio.feature.discovery.search.stepVisibleHotSearchCategory
import com.folio.feature.discovery.search.toggleHotSearchCategoryVisibility
import com.folio.feature.discovery.search.visibleHotSearchCategories
import com.folio.feature.discovery.search.withSearchSubmitted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchBackNavigationTest {

    private fun fakeStatus(mid: String) = WeiboStatus(
        id = mid,
        mid = mid,
        textPlain = "post $mid",
        user = WeiboUser(uid = "1", screenName = "user1"),
    )

    private fun fakeUser(uid: String) = WeiboUserProfile(
        user = WeiboUser(uid = uid, screenName = "user$uid"),
    )

    private fun fakeTopic(title: String) = SuperTopicItem(
        containerId = "100808$title",
        title = title,
    )

    @Test
    fun `hot search entered from landing returns to landing then exits search`() {
        val landing = SearchDiscoveryUiState()
        assertEquals(SearchBackAction.EXIT_SEARCH, resolveSearchBackAction(landing))

        val afterHotSearch = landing.withSearchSubmitted(keyword = "热搜词", fromLanding = true)
        assertTrue(afterHotSearch.hasSubmitted)
        assertTrue(afterHotSearch.canReturnToLanding)
        assertEquals("热搜词", afterHotSearch.query)
        assertEquals(SearchBackAction.RETURN_TO_LANDING, resolveSearchBackAction(afterHotSearch))

        val backToLanding = afterHotSearch.clearedToLanding()
        assertFalse(backToLanding.hasSubmitted)
        assertFalse(backToLanding.canReturnToLanding)
        assertEquals("", backToLanding.query)
        assertEquals(SearchBackAction.EXIT_SEARCH, resolveSearchBackAction(backToLanding))
    }

    @Test
    fun `direct topic entry exits search on back until user returns to landing`() {
        val directEntry = SearchDiscoveryUiState(query = "#话题#")
            .withSearchSubmitted(keyword = "#话题#", fromLanding = false)
        assertEquals(SearchBackAction.EXIT_SEARCH, resolveSearchBackAction(directEntry))

        val cleared = directEntry.clearedToLanding()
        assertEquals(SearchBackAction.EXIT_SEARCH, resolveSearchBackAction(cleared))

        val afterTappingHotSearch = cleared.withSearchSubmitted(keyword = "新热搜", fromLanding = true)
        assertEquals(SearchBackAction.RETURN_TO_LANDING, resolveSearchBackAction(afterTappingHotSearch))
    }

    @Test
    fun `submitting new query clears old tab results while same query preserves them`() {
        val populated = SearchDiscoveryUiState(
            query = "旧词",
            hasSubmitted = true,
            canReturnToLanding = true,
            statusResults = listOf(fakeStatus("1")),
            statusPage = 3,
            statusHasMore = true,
            userResults = listOf(fakeUser("2")),
            userPage = 2,
            userHasMore = true,
            topicResults = listOf(fakeTopic("话题")),
        )

        val sameQueryTabSwitch = populated.withSearchSubmitted(keyword = "旧词", fromLanding = true)
        assertEquals(1, sameQueryTabSwitch.statusResults.size)
        assertEquals(3, sameQueryTabSwitch.statusPage)
        assertTrue(sameQueryTabSwitch.statusHasMore)
        assertEquals(1, sameQueryTabSwitch.userResults.size)
        assertEquals(2, sameQueryTabSwitch.userPage)
        assertTrue(sameQueryTabSwitch.userHasMore)
        assertEquals(1, sameQueryTabSwitch.topicResults.size)

        val newQuery = populated.withSearchSubmitted(keyword = "新词", fromLanding = true)
        assertTrue(newQuery.statusResults.isEmpty())
        assertEquals(1, newQuery.statusPage)
        assertFalse(newQuery.statusHasMore)
        assertTrue(newQuery.userResults.isEmpty())
        assertEquals(1, newQuery.userPage)
        assertFalse(newQuery.userHasMore)
        assertTrue(newQuery.topicResults.isEmpty())
    }

    @Test
    fun `hot search category helpers filter step and protect last visible item`() {
        val configs = listOf(
            HotSearchCategoryConfig("realtime", enabled = false),
            HotSearchCategoryConfig("mine", enabled = true),
            HotSearchCategoryConfig("acg", enabled = true),
        )
        val visible = visibleHotSearchCategories(configs)
        assertEquals(listOf(HotSearchCategory.MINE, HotSearchCategory.ACG), visible)
        assertEquals(
            HotSearchCategory.MINE,
            resolveSelectedHotSearchCategory(configs, HotSearchCategory.REALTIME),
        )
        assertEquals(
            HotSearchCategory.ACG,
            resolveSelectedHotSearchCategory(configs, HotSearchCategory.ACG),
        )

        assertNull(stepVisibleHotSearchCategory(visible, HotSearchCategory.MINE, -1))
        assertEquals(HotSearchCategory.ACG, stepVisibleHotSearchCategory(visible, HotSearchCategory.MINE, 1))
        assertEquals(HotSearchCategory.MINE, stepVisibleHotSearchCategory(visible, HotSearchCategory.ACG, -1))
        assertNull(stepVisibleHotSearchCategory(visible, HotSearchCategory.ACG, 1))

        val hiddenMine = toggleHotSearchCategoryVisibility(configs, "mine")!!
        assertEquals(1, hiddenMine.count { it.enabled })
        assertNull(toggleHotSearchCategoryVisibility(hiddenMine, "acg"))
    }

    @Test
    fun `searchSessionId increments monotonically across searches and preserves on tab switch`() {
        val landing = SearchDiscoveryUiState()
        assertEquals(0L, landing.searchSessionId)

        val firstSearch = landing.withSearchSubmitted(keyword = "热搜词", fromLanding = true)
        assertEquals(1L, firstSearch.searchSessionId)

        val sameQueryTabSwitch = firstSearch.withSearchSubmitted(
            keyword = "热搜词",
            fromLanding = true,
            resetSession = false,
        )
        assertEquals(1L, sameQueryTabSwitch.searchSessionId)

        val explicitResearch = sameQueryTabSwitch.withSearchSubmitted(
            keyword = "热搜词",
            fromLanding = true,
            resetSession = true,
        )
        assertEquals(2L, explicitResearch.searchSessionId)

        val newKeyword = explicitResearch.withSearchSubmitted(
            keyword = "新热搜",
            fromLanding = true,
            resetSession = false,
        )
        assertEquals(3L, newKeyword.searchSessionId)

        val backToLanding = newKeyword.clearedToLanding()
        assertEquals(3L, backToLanding.searchSessionId)

        val nextHotSearch = backToLanding.withSearchSubmitted(
            keyword = "热搜词",
            fromLanding = true,
            resetSession = false,
        )
        assertEquals(4L, nextHotSearch.searchSessionId)
    }
}
