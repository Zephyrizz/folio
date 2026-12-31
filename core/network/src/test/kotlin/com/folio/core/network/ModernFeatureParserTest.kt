package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernFeatureParserTest {

    @Test
    fun `detects all 6 modern features on weibo com ajax payload and retweet`() {
        val sampleJson = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "5001",
                  "mblogid": "Q18Pics",
                  "text_raw": "十八宫格+实况图+IP属地测试",
                  "region_name": "发布于 上海",
                  "user": { "screen_name": "Tester" },
                  "pic_num": 18,
                  "pic_ids": ["1","2","3","4","5","6","7","8","9","10","11","12","13","14","15","16","17","18"],
                  "pic_infos": {
                    "1": { "type": "livephoto", "video": "https://video.weibo.com/live/1.mov" }
                  }
                },
                {
                  "idstr": "5002",
                  "mblogid": "QMixed",
                  "text_raw": "混排+已编辑测试",
                  "edit_count": 2,
                  "edit_at": "Tue Dec 08 10:00:00 +0800 2026",
                  "user": { "screen_name": "Mixer", "ip_location": "IP属地：北京" },
                  "mix_media_info": {
                    "items": [
                      { "type": "pic", "id": "a1" },
                      { "type": "video", "id": "v1" }
                    ]
                  },
                  "retweeted_status": {
                    "idstr": "4999",
                    "text_raw": "转发里的长文章",
                    "user": { "screen_name": "Writer" },
                    "isLongText": true,
                    "page_info": {
                      "type": "article",
                      "page_url": "https://weibo.com/ttarticle/p/show?id=123"
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(sampleJson).jsonObject
        val report = ModernFeatureInspector.inspectPayload(root)

        assertEquals(3, report.statusCount)
        assertEquals(1, report.multiPicOver9Count)
        assertEquals(1, report.mixedMediaCount)
        assertEquals(1, report.livePhotoCount)
        assertEquals(1, report.longArticleCount)
        assertEquals(1, report.editedStatusCount)
        assertEquals(2, report.ipLocationCount)
        assertTrue(report.detectedFields.any { it.contains("18图") })
        assertTrue(report.detectedFields.any { it.contains("混排") })
        assertTrue(report.detectedFields.any { it.contains("实况图") })
        assertTrue(report.detectedFields.any { it.contains("长文章") })
        assertTrue(report.detectedFields.any { it.contains("已编辑") })
        assertTrue(report.detectedFields.any { it.contains("IP属地") })
    }

    @Test
    fun `detects m weibo cn cards livephoto extend longtext and hotflow comment IP`() {
        val cardsJson = """
            {
              "ok": 1,
              "data": {
                "cards": [
                  {
                    "card_type": 9,
                    "mblog": {
                      "id": "5100",
                      "bid": "M5100",
                      "text": "m站卡片测试",
                      "user": { "screen_name": "MobileUser" },
                      "pics": [
                        { "type": "livephoto", "videoSrc": "https://f.video.weibocdn.com/live.mp4" }
                      ],
                      "status_title": { "text": "已编辑" }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val extendJson = """
            {
              "ok": 1,
              "data": {
                "ok": 1,
                "longTextContent": "这是完整展开的长文本内容"
              }
            }
        """.trimIndent()

        val hotflowJson = """
            {
              "ok": 1,
              "data": {
                "data": [
                  {
                    "id": "9001",
                    "text": "楼层评论",
                    "source": "浙江",
                    "user": { "screen_name": "Commenter1" },
                    "comments": [
                      {
                        "id": "9002",
                        "text": "楼中楼回复",
                        "source": "广东",
                        "user": { "screen_name": "Commenter2" }
                      }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val merged = ModernFeatureInspector.inspectPayload(Json.parseToJsonElement(cardsJson).jsonObject)
            .merge(ModernFeatureInspector.inspectPayload(Json.parseToJsonElement(extendJson).jsonObject))
            .merge(ModernFeatureInspector.inspectPayload(Json.parseToJsonElement(hotflowJson).jsonObject))

        assertEquals(2, merged.statusCount)
        assertEquals(2, merged.commentCount)
        assertEquals(1, merged.livePhotoCount)
        assertEquals(1, merged.longArticleCount)
        assertEquals(1, merged.editedStatusCount)
        assertEquals(2, merged.ipLocationCount)
        assertTrue(merged.ipSamples.any { it.contains("浙江") })
        assertTrue(merged.ipSamples.any { it.contains("广东") })
    }

    @Test
    fun `extracts mid and mblogid from weibo com hotSearch payload`() {
        val hotSearchJson = """
            {
              "ok": 1,
              "data": {
                "hotgov": {
                  "word": "#置顶话题#",
                  "mid": "5373607200949410",
                  "url": "http://weibo.com/1699432410/RuSRi3YZ4"
                },
                "realtime": [
                  {
                    "word": "热搜第一",
                    "mid": "5373609999999999",
                    "url": "http://weibo.com/123456/AbCdEf123"
                  }
                ]
              }
            }
        """.trimIndent()

        val report = ModernFeatureInspector.inspectPayload(Json.parseToJsonElement(hotSearchJson).jsonObject)
        assertEquals(2, report.discoveredIds.size)
        assertEquals("5373607200949410", report.discoveredIds[0].mid)
        assertEquals("RuSRi3YZ4", report.discoveredIds[0].mblogid)
        assertEquals("5373609999999999", report.discoveredIds[1].mid)
        assertEquals("AbCdEf123", report.discoveredIds[1].mblogid)
    }

    @Test
    fun `session store separates domains tracks xsrf and st fallback and clears cleanly`() {
        val store = WeiboSessionStore()
        val jar = WeiboCookieJar(store)

        store.importCookieHeader("https://m.weibo.cn", "SUB=sub_cn; SSOLoginState=123; XSRF-TOKEN=deleted")
        store.importCookieHeader("https://weibo.com", "SUB=sub_com; XSRF-TOKEN=xsrf_initial")
        store.updateFromConfig(loggedIn = true, uid = "10086", stToken = "st_abc")

        var snap = store.snapshot.value
        assertTrue(snap.loggedIn)
        assertEquals("10086", snap.uid)
        assertTrue(snap.hasMWeiboSub)
        assertTrue(snap.hasWeiboComSub)
        assertEquals("st_abc", store.xsrfTokenForHost("m.weibo.cn"))
        assertEquals("xsrf_initial", store.xsrfTokenForHost("weibo.com"))
        assertEquals("st_abc", store.currentStToken())

        val weiboComUrl = "https://weibo.com/ajax/side/hotSearch".toHttpUrl()
        jar.saveFromResponse(
            weiboComUrl,
            listOf(
                Cookie.Builder()
                    .domain("weibo.com")
                    .path("/")
                    .name("XSRF-TOKEN")
                    .value("xsrf_rotated")
                    .build(),
            ),
        )
        assertEquals("xsrf_rotated", store.xsrfTokenForHost("weibo.com"))
        val loadedForCom = jar.loadForRequest(weiboComUrl)
        assertTrue(loadedForCom.any { it.name == "SUB" && it.value == "sub_com" })
        assertTrue(loadedForCom.any { it.name == "XSRF-TOKEN" && it.value == "xsrf_rotated" })

        val mWeiboLoaded = jar.loadForRequest("https://m.weibo.cn/api/config".toHttpUrl())
        assertTrue(mWeiboLoaded.any { it.name == "SUB" && it.value == "sub_cn" })
        assertFalse(mWeiboLoaded.any { it.name == "XSRF-TOKEN" })

        store.clear()
        snap = store.snapshot.value
        assertFalse(snap.loggedIn)
        assertNull(snap.uid)
        assertEquals(0, snap.mWeiboCookieCount)
        assertEquals(0, snap.weiboComCookieCount)
        assertNull(store.currentStToken())
    }

    @Test
    fun `video duration parser handles floating point and hour-long durations`() {
        val sampleJson = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "7001",
                  "text_raw": "浮点时长视频",
                  "user": { "screen_name": "Vid1" },
                  "page_info": {
                    "type": "video",
                    "object_id": "1034:float",
                    "page_pic": { "url": "https://wx1.sinaimg.cn/large/cover1.jpg" },
                    "media_info": {
                      "duration": 12.6,
                      "mp4_hd_url": "https://f.video.weibocdn.com/v1.mp4"
                    }
                  }
                },
                {
                  "idstr": "7002",
                  "text_raw": "超一小时视频",
                  "user": { "screen_name": "Vid2" },
                  "page_info": {
                    "type": "video",
                    "object_id": "1034:hour",
                    "page_pic": { "url": "https://wx1.sinaimg.cn/large/cover2.jpg" },
                    "media_info": {
                      "duration": 3665,
                      "mp4_hd_url": "https://f.video.weibocdn.com/v2.mp4"
                    }
                  }
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(sampleJson).jsonObject
        val statuses = WeiboJsonParser.parseTimelinePage(root).statuses
        assertEquals(2, statuses.size)
        assertEquals("0:13", statuses[0].mediaItems.first().durationText)
        assertEquals("1:01:05", statuses[1].mediaItems.first().durationText)
    }
}
