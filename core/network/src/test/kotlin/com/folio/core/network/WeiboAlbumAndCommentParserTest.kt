package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboAlbumAndCommentParserTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `parseUserImageWall extracts month labels, carries across blank items, and records sourceMid`() {
        val raw = """
            {
              "data": {
                "since_id": "5358704978690330_next",
                "list": [
                  {
                    "pid": "001P0DUIly1ijntlyxehcj62c0340x6r02",
                    "mid": "5358704929276970",
                    "timeline_year": "2026",
                    "timeline_month": "03",
                    "type": "pic"
                  },
                  {
                    "pid": "001P0DUIgy1iih3u0ct89j63b04eokjo02",
                    "mid": "5358704929276970",
                    "timeline_year": "",
                    "timeline_month": "",
                    "type": "pic"
                  },
                  {
                    "pid": "001P0DUIgy1older00001j62c0340x6r02",
                    "mid": "5200000000000001",
                    "timeline_year": "2025",
                    "timeline_month": "10",
                    "type": "pic"
                  }
                ]
              }
            }
        """.trimIndent()

        val root = json.parseToJsonElement(raw) as JsonObject
        val page = WeiboJsonParser.parseUserImageWall(root)

        assertTrue(page.hasMore)
        assertEquals("5358704978690330_next", page.nextSinceId)
        assertEquals(3, page.items.size)

        assertEquals("2026年3月", page.items[0].timelineMonthLabel)
        assertEquals("5358704929276970", page.items[0].sourceMid)

        assertEquals("2026年3月", page.items[1].timelineMonthLabel)
        assertEquals("5358704929276970", page.items[1].sourceMid)

        assertEquals("2025年10月", page.items[2].timelineMonthLabel)
        assertEquals("5200000000000001", page.items[2].sourceMid)
    }

    @Test
    fun `formatAlbumMonthFromEpoch formats valid epoch and returns null on zero`() {
        assertNull(WeiboJsonParser.formatAlbumMonthFromEpoch(0L))
        val sample = WeiboTimeFormatter.parseWeiboEpochMillis("Sat Dec 19 00:46:51 +0800 2026")!!
        assertEquals("2026年12月", WeiboJsonParser.formatAlbumMonthFromEpoch(sample))
    }

    @Test
    fun `parseFavoritesPage reads direct data_status array and total_page`() {
        val raw = """
            {
              "ok": 1,
              "count": 20,
              "total_page": 2,
              "data": {
                "total_number": 25,
                "status": [
                  {
                    "idstr": "4743605270613001",
                    "mid": "4743605270613001",
                    "text_raw": "收藏的一条微博",
                    "user": { "idstr": "1001", "screen_name": "作者A" }
                  }
                ]
              }
            }
        """.trimIndent()

        val root = json.parseToJsonElement(raw) as JsonObject
        val page1 = WeiboJsonParser.parseFavoritesPage(root, page = 1)
        assertEquals(1, page1.statuses.size)
        assertEquals("4743605270613001", page1.statuses.first().mid)
        assertTrue(page1.hasMore)

        val page2 = WeiboJsonParser.parseFavoritesPage(root, page = 2)
        assertFalse(page2.hasMore)
    }

    @Test
    fun `parseFavoritesPage handles empty data_status list cleanly`() {
        val raw = """{"ok":1,"count":20,"total_page":0,"data":{"status":[],"total_number":0}}"""
        val root = json.parseToJsonElement(raw) as JsonObject
        val page = WeiboJsonParser.parseFavoritesPage(root, page = 1)
        assertTrue(page.statuses.isEmpty())
        assertFalse(page.hasMore)
    }
}
