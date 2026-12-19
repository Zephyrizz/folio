package com.folio.core.network

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboJsonParserAndErrorTest {

    @Test
    fun `parses 18 pics, mixed media, live photo, edited, and IP location into domain model`() {
        val payload = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "6001",
                  "mid": "6001",
                  "mblogid": "P6001",
                  "created_at": "Tue Dec 08 17:15:00 +0800 2026",
                  "source": "<a href=\"#\">iPhone 16 Pro</a>",
                  "region_name": "发布于 浙江",
                  "text_raw": "测试十八宫格与实况",
                  "edit_count": 3,
                  "pic_num": 18,
                  "pic_ids": ["1","2","3","4","5","6","7","8","9","10","11","12","13","14","15","16","17","18"],
                  "pic_infos": {
                    "1": {
                      "type": "livephoto",
                      "bmiddle": { "url": "//wx1.sinaimg.cn/bmiddle/1.jpg" },
                      "largest": { "url": "//wx1.sinaimg.cn/large/1.jpg" },
                      "video": "https://video.weibo.com/live/1.mov"
                    }
                  },
                  "user": {
                    "idstr": "999",
                    "screen_name": "产品测试号",
                    "avatar_hd": "http://tvax1.sinaimg.cn/avatar.jpg",
                    "verified": true
                  }
                }
              ],
              "max_id_str": "6000"
            }
        """.trimIndent()

        val page = WeiboJsonParser.parseTimelinePage(Json.parseToJsonElement(payload).jsonObject)
        assertEquals(1, page.statuses.size)
        assertEquals("6000", page.nextMaxId)
        assertTrue(page.hasMore)

        val st = page.statuses.first()
        assertEquals("发布于 浙江", st.regionName)
        assertEquals("iPhone 16 Pro", st.source)
        assertTrue(st.isEdited)
        assertEquals(3, st.editCount)
        assertEquals(18, st.totalPicCount)
        assertEquals(WeiboMediaType.LIVE_PHOTO, st.mediaItems.first().type)
        assertTrue(st.mediaItems.first().thumbnailUrl.startsWith("https://"))
        assertTrue(st.user.avatarUrl.startsWith("https://"))
    }

    @Test
    fun `maps Chinese Weibo error codes and categorizes expired and risk codes`() {
        val expired = WeiboErrorMapper.map("-100")
        assertEquals(WeiboErrorCategory.SESSION_EXPIRED, expired.category)
        assertEquals("授权已失效，请重新登录账号", expired.message)

        val risk = WeiboErrorMapper.map("20031")
        assertEquals(WeiboErrorCategory.RISK_CHALLENGE, risk.category)
        assertTrue(risk.message.contains("验证码"))

        val paused = WeiboErrorMapper.map(null, httpCode = 503)
        assertEquals(WeiboErrorCategory.SERVICE_PAUSED, paused.category)
        assertEquals("服务暂停，请稍后尝试", paused.message)
    }

    @Test
    fun `formats relative vs exact time cleanly`() {
        val zone = java.time.ZoneId.of("Asia/Shanghai")
        val now = java.time.ZonedDateTime.of(2026, 12, 15, 10, 30, 0, 0, zone).toInstant().toEpochMilli()
        val fiveMinAgo = java.time.ZonedDateTime.of(2026, 12, 15, 10, 25, 0, 0, zone).toInstant().toEpochMilli()
        val lastYear = java.time.ZonedDateTime.of(2025, 6, 1, 8, 5, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("5分钟前", WeiboTimeFormatter.displayTime(fiveMinAgo, "", exactFormat = false, nowMillis = now, zoneId = zone))
        assertEquals("12-15 10:25", WeiboTimeFormatter.displayTime(fiveMinAgo, "", exactFormat = true, nowMillis = now, zoneId = zone))
        assertEquals("2025-06-01 08:05", WeiboTimeFormatter.displayTime(lastYear, "", exactFormat = true, nowMillis = now, zoneId = zone))
    }

    @Test
    fun `risk coordinator suspends concurrent callers and resumes all on resolution`() = runTest {
        val coordinator = RiskControlCoordinator()
        val first = async { coordinator.awaitResolution("20031", "需要验证码") }
        val second = async { coordinator.awaitResolution("20031", "需要验证码") }
        delay(20)

        assertNotNull(coordinator.pendingChallenge.value)
        coordinator.resolve(RiskChallengeOutcome.RESOLVED)

        assertEquals(RiskChallengeOutcome.RESOLVED, first.await())
        assertEquals(RiskChallengeOutcome.RESOLVED, second.await())
        assertNull(coordinator.pendingChallenge.value)
    }

    @Test
    fun `session store exports and restores credentials for instant account switching`() {
        val store = WeiboSessionStore()
        store.importCookieHeader("https://m.weibo.cn", "SUB=sub_a; M_WEIBO=1")
        store.importCookieHeader("https://weibo.com", "SUB=sub_com_a; XSRF-TOKEN=xsrf_a")
        store.updateFromConfig(loggedIn = true, uid = "111", stToken = "st_a")

        val exportedA = store.exportCredentials()
        assertNotNull(exportedA)
        assertEquals("111", exportedA!!.uid)

        store.clear()
        assertFalse(store.snapshot.value.loggedIn)

        store.restoreCredentials(exportedA)
        assertTrue(store.snapshot.value.loggedIn)
        assertEquals("111", store.snapshot.value.uid)
        assertEquals("xsrf_a", store.xsrfTokenForHost("weibo.com"))
        assertEquals("st_a", store.currentStToken())
    }

    @Test
    fun `parses m weibo cn message array with nested status, likes default text, and false empty state`() {
        val commentsArrayJson = """
            {
              "ok": 1,
              "data": [
                {
                  "id": "8801",
                  "created_at": "10分钟前",
                  "region_name": "广东",
                  "source": "iPhone客户端",
                  "text": "说得太对了！",
                  "user": { "id": 2001, "screen_name": "评论者A" },
                  "status": {
                    "id": "7701",
                    "mid": "7701",
                    "text": "原微博内容",
                    "user": { "id": 1001, "screen_name": "原作者" }
                  }
                }
              ]
            }
        """.trimIndent()
        val parsedComments = WeiboJsonParser.parseMessagePage(
            Json.parseToJsonElement(commentsArrayJson).jsonObject,
            MessageCategory.RECEIVED_COMMENT,
        )
        assertEquals(1, parsedComments.statuses.size)
        assertEquals("说得太对了！", parsedComments.statuses.first().textPlain)
        assertEquals("广东", parsedComments.statuses.first().regionName)
        assertEquals("7701", parsedComments.statuses.first().retweetedStatus?.mid)

        val likesJson = """
            {
              "ok": 1,
              "data": [
                {
                  "id": "8802",
                  "created_at": "刚刚",
                  "user": { "id": 2002, "screen_name": "点赞者B" },
                  "status": {
                    "id": "7702",
                    "mid": "7702",
                    "text": "被赞的微博",
                    "user": { "id": 1001, "screen_name": "原作者" }
                  }
                }
              ]
            }
        """.trimIndent()
        val parsedLikes = WeiboJsonParser.parseMessagePage(
            Json.parseToJsonElement(likesJson).jsonObject,
            MessageCategory.LIKES,
        )
        assertEquals(1, parsedLikes.statuses.size)
        assertEquals("赞了这条微博", parsedLikes.statuses.first().textPlain)
        assertEquals("被赞的微博", parsedLikes.statuses.first().retweetedStatus?.textPlain)

        val falseEmptyJson = """{ "ok": 1, "data": false }"""
        val emptyParsed = WeiboJsonParser.parseMessagePage(
            Json.parseToJsonElement(falseEmptyJson).jsonObject,
            MessageCategory.AT_STATUS,
        )
        assertTrue(emptyParsed.statuses.isEmpty())
        assertFalse(emptyParsed.hasMore)

        val ajaxCommentsJson = """
            {
              "ok": 1,
              "data": {
                "comments": [
                  {
                    "id": "8803",
                    "text": "ajax 通道评论",
                    "user": { "idstr": "2003", "screen_name": "AjaxUser" }
                  }
                ],
                "total_number": 5
              }
            }
        """.trimIndent()
        val ajaxParsed = WeiboJsonParser.parseMessagePage(
            Json.parseToJsonElement(ajaxCommentsJson).jsonObject,
            MessageCategory.SENT_COMMENT,
        )
        assertEquals(1, ajaxParsed.statuses.size)
        assertEquals("ajax 通道评论", ajaxParsed.statuses.first().textPlain)
        assertTrue(ajaxParsed.hasMore)
    }

    @Test
    fun `parseUser defaults avatarUrl to thumbnail and preserves original for full preview`() {
        val allThree = WeiboJsonParser.parseUser(
            Json.parseToJsonElement(
                """
                {
                  "idstr": "101",
                  "screen_name": "FullFields",
                  "profile_image_url": "http://tvax1.sinaimg.cn/thumb50.jpg",
                  "avatar_large": "http://tvax1.sinaimg.cn/large180.jpg",
                  "avatar_hd": "http://tvax1.sinaimg.cn/hd1024.jpg"
                }
                """.trimIndent(),
            ).jsonObject,
        )
        assertEquals("https://tvax1.sinaimg.cn/large180.jpg", allThree.avatarUrl)
        assertEquals("https://tvax1.sinaimg.cn/hd1024.jpg", allThree.avatarOriginalUrl)
        assertEquals("https://tvax1.sinaimg.cn/hd1024.jpg", allThree.fullAvatarUrl)

        val thumbAndHd = WeiboJsonParser.parseUser(
            Json.parseToJsonElement(
                """
                {
                  "idstr": "102",
                  "screen_name": "ThumbAndHd",
                  "profile_image_url": "http://tvax1.sinaimg.cn/thumb50.jpg",
                  "avatar_hd": "https://tvax1.sinaimg.cn/hd1024.jpg"
                }
                """.trimIndent(),
            ).jsonObject,
        )
        assertEquals("https://tvax1.sinaimg.cn/thumb50.jpg", thumbAndHd.avatarUrl)
        assertEquals("https://tvax1.sinaimg.cn/hd1024.jpg", thumbAndHd.fullAvatarUrl)

        val hdOnly = WeiboJsonParser.parseUser(
            Json.parseToJsonElement(
                """
                {
                  "idstr": "103",
                  "screen_name": "HdOnly",
                  "avatar_hd": "http://tvax1.sinaimg.cn/hd1024.jpg"
                }
                """.trimIndent(),
            ).jsonObject,
        )
        assertEquals("https://tvax1.sinaimg.cn/hd1024.jpg", hdOnly.avatarUrl)
        assertEquals("https://tvax1.sinaimg.cn/hd1024.jpg", hdOnly.fullAvatarUrl)
    }

    @Test
    fun `parseStatus extracts portrait dimensions for page_info videos`() {
        val fromPagePic = WeiboJsonParser.parseStatus(
            Json.parseToJsonElement(
                """
                {
                  "idstr": "9001",
                  "mid": "9001",
                  "text": "竖屏视频A",
                  "user": { "idstr": "1", "screen_name": "Poster" },
                  "page_info": {
                    "type": "video",
                    "object_type": "video",
                    "object_id": "1034:5001",
                    "page_pic": {
                      "url": "https://wx1.sinaimg.cn/orj480/cover_a.jpg",
                      "width": 540,
                      "height": 960
                    },
                    "media_info": {
                      "stream_url": "https://f.video.weibocdn.com/a.mp4",
                      "duration": 17
                    }
                  }
                }
                """.trimIndent(),
            ).jsonObject,
        )
        val videoA = fromPagePic?.mediaItems?.singleOrNull()
        assertEquals(540, videoA?.width)
        assertEquals(960, videoA?.height)

        val fromMediaInfo = WeiboJsonParser.parseStatus(
            Json.parseToJsonElement(
                """
                {
                  "idstr": "9002",
                  "mid": "9002",
                  "text": "竖屏视频B",
                  "user": { "idstr": "1", "screen_name": "Poster" },
                  "page_info": {
                    "type": "11",
                    "object_type": "video",
                    "object_id": "1034:5002",
                    "page_pic": {
                      "url": "https://wx1.sinaimg.cn/orj480/cover_b.jpg",
                      "width": 540,
                      "height": 960
                    },
                    "media_info": {
                      "video_width": 720,
                      "video_height": 1280,
                      "stream_url": "https://f.video.weibocdn.com/b.mp4",
                      "duration": 12
                    }
                  }
                }
                """.trimIndent(),
            ).jsonObject,
        )
        val videoB = fromMediaInfo?.mediaItems?.singleOrNull()
        assertEquals(720, videoB?.width)
        assertEquals(1280, videoB?.height)
    }
}
