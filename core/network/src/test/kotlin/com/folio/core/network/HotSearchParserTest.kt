package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HotSearchParserTest {

    @Test
    fun `default categories place realtime first and exclude local city`() {
        val ids = HotSearchCategory.entries.map { it.id }
        val labels = HotSearchCategory.entries.map { it.label }
        assertEquals(8, ids.size)
        assertEquals("realtime", ids.first())
        assertEquals("热搜", labels.first())
        assertFalse(labels.contains("同城"))
        assertEquals(
            listOf("热搜", "我的", "文娱", "社会", "科技", "生活", "体育", "ACG"),
            labels,
        )
    }

    @Test
    fun `parses hotSearch realtime list filtering ad items and keeping continuous ranks`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "hotgov": {
                  "word": "置顶要闻",
                  "icon_desc": "置顶",
                  "mid": "5001",
                  "url": "https://weibo.com/100/AbcDef12"
                },
                "realtime": [
                  {
                    "word": "第一条热搜",
                    "num": 950883,
                    "label_name": "新",
                    "rank": 0
                  },
                  {
                    "word": "广告推广位",
                    "num": 500000,
                    "is_ad": 1,
                    "rank": 1
                  },
                  {
                    "word": "第三条实际顺位二",
                    "num": 712522,
                    "icon_desc": "沸",
                    "rank": 2
                  }
                ]
              }
            }
        """.trimIndent()

        val items = WeiboJsonParser.parseHotSearch(Json.parseToJsonElement(raw).jsonObject)
        assertEquals(3, items.size)
        assertEquals(0, items[0].rank)
        assertEquals("置顶要闻", items[0].word)
        assertEquals("置顶", items[0].labelDesc)
        assertEquals("AbcDef12", items[0].mblogid)

        assertEquals(1, items[1].rank)
        assertEquals("第一条热搜", items[1].word)
        assertEquals("95.1万", items[1].hotValueText)
        assertEquals("新", items[1].labelDesc)

        assertEquals(2, items[2].rank)
        assertEquals("第三条实际顺位二", items[2].word)
        assertEquals("71.3万", items[2].hotValueText)
        assertEquals("沸", items[2].labelDesc)
    }

    @Test
    fun `parses mineBand description supporting both text and numeric hot value`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "realtime": [
                  {
                    "word": "文王",
                    "description": "昨晚霸榜",
                    "rank": 0
                  },
                  {
                    "word": "司马懿直播被封禁",
                    "description": 313601,
                    "icon_desc": "热",
                    "rank": 1
                  }
                ]
              }
            }
        """.trimIndent()

        val items = WeiboJsonParser.parseHotSearch(Json.parseToJsonElement(raw).jsonObject)
        assertEquals(2, items.size)
        assertEquals("昨晚霸榜", items[0].hotValueText)
        assertEquals("31.4万", items[1].hotValueText)
        assertEquals("热", items[1].labelDesc)
    }

    @Test
    fun `parses vertical band_list without leaking category label`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "band_list": [
                  {
                    "word": "苏梅岛",
                    "hot_num": 2945741,
                    "category": "艺人",
                    "small_icon_desc": "沸",
                    "rank": 0
                  },
                  {
                    "word": "广告位",
                    "hot_num": 1000,
                    "ad_channel": "promo"
                  },
                  {
                    "word": "字节23.32亿上海拿地",
                    "num": 712522,
                    "category": "财经,互联网",
                    "rank": 1
                  }
                ]
              }
            }
        """.trimIndent()

        val items = WeiboJsonParser.parseHotSearch(Json.parseToJsonElement(raw).jsonObject)
        assertEquals(2, items.size)
        assertEquals(1, items[0].rank)
        assertEquals("294.6万", items[0].hotValueText)
        assertEquals("沸", items[0].labelDesc)
        assertTrue(!items[0].word.contains("艺人"))
        assertEquals(2, items[1].rank)
        assertEquals("71.3万", items[1].hotValueText)
    }
}
