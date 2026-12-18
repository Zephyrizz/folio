package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboFollowGroupParserTest {

    @Test
    fun `parseGroups filters hot channels and distinguishes system vs custom groups`() {
        val payload = """
            {
              "ok": 1,
              "groups": [
                {
                  "title": "默认分组",
                  "group": [
                    { "gid": "10001", "title": "全部关注", "type": "all", "sysgroup": 1 },
                    { "gid": "10002", "title": "最新微博", "sysgroup": 1 },
                    { "gid": "10003", "title": "特别关注", "sysgroup": 1 },
                    { "gid": "10004", "title": "好友圈", "sysgroup": 1 },
                    { "gid": "10005", "title": "我的订阅", "sysgroup": 1 }
                  ]
                },
                {
                  "title": "自定义分组",
                  "group": [
                    { "gid": "489001", "title": "科技博主", "sysgroup": 0 },
                    { "gid": "489002", "title": "摄影日常" }
                  ]
                },
                {
                  "title": "热门频道",
                  "group": [
                    { "gid": "102803", "containerid": "102803", "title": "热门" },
                    { "gid": "102803_ctg1_4388", "containerid": "102803_ctg1_4388", "title": "数码" }
                  ]
                }
              ]
            }
        """.trimIndent()

        val groups = WeiboJsonParser.parseGroups(Json.parseToJsonElement(payload).jsonObject)
        assertEquals(6, groups.size)
        assertFalse(
            groups.any {
                it.gid.startsWith("102803") ||
                    it.title == "热门" ||
                    it.title == "数码" ||
                    it.title.contains("订阅")
            },
        )

        val all = groups.first { it.gid == "10001" }
        assertEquals(TimelineGroupType.ALL_FRIENDS, all.type)
        assertFalse(all.canHide)
        assertFalse(all.canRenameOrDelete)
        assertFalse(all.canManageMembers)

        val special = groups.first { it.gid == "10003" }
        assertTrue(special.isSystem)
        assertFalse(special.canRenameOrDelete)
        assertFalse(special.canManageMembers)

        val friendsCircle = groups.first { it.gid == "10004" }
        assertFalse(friendsCircle.canManageMembers)

        val tech = groups.first { it.gid == "489001" }
        assertEquals(TimelineGroupType.CUSTOM, tech.type)
        assertFalse(tech.isSystem)
        assertTrue(tech.canHide)
        assertTrue(tech.canRenameOrDelete)
        assertTrue(tech.canManageMembers)
    }

    @Test
    fun `parseCreatedGroup handles real idstr nested data and empty fallback`() {
        val nested = """{"ok": 1, "data": {"idstr": "500123", "name": "独立开发", "mode": "private"}}"""
        val g1 = WeiboJsonParser.parseCreatedGroup(Json.parseToJsonElement(nested).jsonObject, "fallback")
        assertNotNull(g1)
        assertEquals("500123", g1!!.gid)
        assertEquals("独立开发", g1.title)
        assertTrue(g1.canRenameOrDelete)

        val empty = """{"ok": 1}"""
        assertNull(WeiboJsonParser.parseCreatedGroup(Json.parseToJsonElement(empty).jsonObject, "fallback"))
    }

    @Test
    fun `parseProfileCustomGroups and parseUserGroupIds filter system and ungrouped entries`() {
        val listsPayload = """
            {
              "ok": 1,
              "data": {
                "lists": [
                  { "id": "0", "idstr": "0", "name": "未分组", "mode": "system" },
                  { "id": "10", "idstr": "10", "name": "特别关注", "mode": "system" },
                  { "id": "500123", "idstr": "500123", "name": "独立开发", "mode": "private" },
                  { "id": "500124", "idstr": "500124", "name": "摄影", "mode": "public" }
                ],
                "total_number": 4
              }
            }
        """.trimIndent()
        val customGroups = WeiboJsonParser.parseProfileCustomGroups(Json.parseToJsonElement(listsPayload).jsonObject)
        assertEquals(listOf("500123", "500124"), customGroups.map { it.gid })
        assertTrue(customGroups.all { it.canManageMembers && it.canRenameOrDelete })

        val userGroupPayload = """
            {
              "ok": 1,
              "data": [
                { "idstr": "0", "name": "未分组" },
                { "idstr": "500123", "name": "独立开发" }
              ]
            }
        """.trimIndent()
        val groupIds = WeiboJsonParser.parseUserGroupIds(Json.parseToJsonElement(userGroupPayload).jsonObject)
        assertEquals(listOf("500123"), groupIds)
    }

    @Test
    fun `parseUserRelationPage parses follows users and members arrays`() {
        val followsPayload = """
            {
              "ok": 1,
              "data": {
                "follows": {
                  "users": [
                    { "idstr": "2001", "screen_name": "博主A", "remark": "朋友A", "following": true }
                  ]
                },
                "next_cursor": 20
              }
            }
        """.trimIndent()

        val page = WeiboJsonParser.parseUserRelationPage(Json.parseToJsonElement(followsPayload).jsonObject, page = 1)
        assertEquals(1, page.users.size)
        assertEquals("2001", page.users.first().user.uid)
        assertEquals("朋友A", page.users.first().remark)
        assertTrue(page.hasMore)

        val membersPayload = """
            {
              "ok": 1,
              "data": {
                "idstr": "500123",
                "name": "独立开发",
                "users": [
                  { "idstr": "2002", "screen_name": "博主B" }
                ],
                "next_cursor": 0,
                "total_number": 1
              }
            }
        """.trimIndent()
        val mPage = WeiboJsonParser.parseUserRelationPage(Json.parseToJsonElement(membersPayload).jsonObject, page = 1)
        assertEquals(1, mPage.users.size)
        assertEquals("2002", mPage.users.first().user.uid)
        assertFalse(mPage.hasMore)
    }

    @Test
    fun `error mapper maps HTTP 404 and builds real Weibo V7 group payloads`() {
        val mapped404 = WeiboErrorMapper.map(null, null, httpCode = 404)
        assertEquals("HTTP_404", mapped404.code)
        assertEquals(WeiboErrorCategory.API_ERROR, mapped404.category)

        val createPayload = buildCreateGroupPayload(" 新分组 ")
        assertTrue(createPayload.contains("\"name\":\"新分组\""))
        assertTrue(createPayload.contains("\"isOpen\":false"))

        val renamePayload = buildRenameGroupPayload("g1", "新组名")
        assertTrue(renamePayload.contains("\"name\":\"新组名\""))
        assertTrue(renamePayload.contains("\"isOpen\":false"))
        assertTrue(renamePayload.contains("\"list_id\":\"g1\""))

        val deletePayload = buildDeleteGroupPayload("g1")
        assertEquals("""{"list_id":"g1"}""", deletePayload)

        val setPayload = buildSetGroupPayload(
            uids = listOf(" 101 ", "101"),
            listIds = listOf("g1", "g2"),
            originListIds = listOf("g1"),
        )
        assertTrue(setPayload.contains("\"uids\":\"101\""))
        assertTrue(setPayload.contains("\"list_ids\":\"g1,g2\""))
        assertTrue(setPayload.contains("\"list_name\":\"\""))
        assertTrue(setPayload.contains("\"origin_list_ids\":\"g1\""))
    }
}
