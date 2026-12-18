package com.folio.feature.timeline

import com.folio.core.database.TimelineGroupEntity
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineGroupOrderLogicTest {

    @Test
    fun `mergeRemoteWithLocal preserves local order, hidden flags, and cached json`() {
        val local = listOf(
            TimelineGroupEntity(
                accountUid = "u1",
                gid = "g_tech",
                title = "旧科技名",
                groupType = TimelineGroupType.CUSTOM.name,
                sortOrder = 0,
                isHidden = true,
                isSystem = false,
                cachedStatusesJson = "[{\"mid\":\"1\"}]",
                cachedAt = 1234L,
            ),
            TimelineGroupEntity(
                accountUid = "u1",
                gid = "all_friends",
                title = "全部关注",
                groupType = TimelineGroupType.ALL_FRIENDS.name,
                sortOrder = 1,
                isHidden = true, // should be forced false for ALL_FRIENDS
                isSystem = true,
            ),
        )
        val remote = listOf(
            TimelineGroup("all_friends", "全部关注", TimelineGroupType.ALL_FRIENDS, isSystem = true),
            TimelineGroup("g_tech", "新科技名", TimelineGroupType.CUSTOM, isSystem = false),
            TimelineGroup("g_new", "新增分组", TimelineGroupType.CUSTOM, isSystem = false),
        )

        val merged = TimelineGroupOrderLogic.mergeRemoteWithLocal(remote, local, "u1")
        assertEquals(listOf("g_tech", "all_friends", "g_new"), merged.map { it.gid })
        assertEquals(listOf(0, 1, 2), merged.map { it.sortOrder })

        val tech = merged[0]
        assertEquals("新科技名", tech.title)
        assertTrue(tech.isHidden)
        assertEquals("[{\"mid\":\"1\"}]", tech.cachedStatusesJson)
        assertEquals(1234L, tech.cachedAt)

        val all = merged[1]
        assertFalse(all.isHidden)

        val newGroup = merged[2]
        assertFalse(newGroup.isHidden)
    }

    @Test
    fun `resolveActiveGroup falls back to ALL_FRIENDS when preferred group is hidden or missing`() {
        val groups = listOf(
            TimelineGroup("all_friends", "全部关注", TimelineGroupType.ALL_FRIENDS, isHidden = false, isSystem = true),
            TimelineGroup("g1", "隐身组", TimelineGroupType.CUSTOM, isHidden = true, isSystem = false),
            TimelineGroup("g2", "可见组", TimelineGroupType.CUSTOM, isHidden = false, isSystem = false),
        )

        assertEquals("g2", TimelineGroupOrderLogic.resolveActiveGroup(groups, "g2").gid)
        assertEquals("all_friends", TimelineGroupOrderLogic.resolveActiveGroup(groups, "g1").gid)
        assertEquals("all_friends", TimelineGroupOrderLogic.resolveActiveGroup(groups, "deleted_gid").gid)
    }

    @Test
    fun `moveGroup and toggleHidden enforce bounds and ALL_FRIENDS protection`() {
        val groups = listOf(
            TimelineGroup("all_friends", "全部关注", TimelineGroupType.ALL_FRIENDS, isSystem = true, sortOrder = 0),
            TimelineGroup("g1", "组一", TimelineGroupType.CUSTOM, isSystem = false, sortOrder = 1),
            TimelineGroup("g2", "组二", TimelineGroupType.CUSTOM, isSystem = false, sortOrder = 2),
        )

        val movedUp = TimelineGroupOrderLogic.moveGroup(groups, "g2", -1)
        assertEquals(listOf("all_friends", "g2", "g1"), movedUp.map { it.gid })
        assertEquals(listOf(0, 1, 2), movedUp.map { it.sortOrder })

        val outOfBounds = TimelineGroupOrderLogic.moveGroup(movedUp, "all_friends", -1)
        assertEquals(movedUp, outOfBounds)

        val hiddenProtected = TimelineGroupOrderLogic.toggleHidden(movedUp, "all_friends")
        assertFalse(hiddenProtected.first().isHidden)

        val hiddenCustom = TimelineGroupOrderLogic.toggleHidden(movedUp, "g1")
        assertTrue(hiddenCustom.first { it.gid == "g1" }.isHidden)
    }
}
