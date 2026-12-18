package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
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
}
