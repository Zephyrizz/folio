package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboM3UploadParserTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun parseUploadedPicId_supportsMobileUploadPicJson() {
        val raw = """{"ok":1,"pic_id":"006abcdegy1hqxyz12345j30u0140abc","thumbnail_pic":"https://wx1.sinaimg.cn/thumbnail/006abcdegy1hqxyz12345j30u0140abc.jpg"}"""
        assertEquals("006abcdegy1hqxyz12345j30u0140abc", WeiboJsonParser.parseUploadedPicId(raw))
    }

    @Test
    fun parseUploadedPicId_supportsPicuploadStkWrappedJson() {
        val raw = """try{STK_1700000({"code":"A00006","data":{"pics":{"pic_1":{"ret":1,"pid":"008xyzpid999"}}}});}catch(e){}"""
        assertEquals("008xyzpid999", WeiboJsonParser.parseUploadedPicId(raw))
    }

    @Test
    fun parseUploadedPicId_returnsNullOnInvalidOrEmptyPayload() {
        assertNull(WeiboJsonParser.parseUploadedPicId(""))
        assertNull(WeiboJsonParser.parseUploadedPicId("""{"ok":0,"msg":"upload failed"}"""))
    }

    @Test
    fun parseFriendsList_parsesAjaxUsersAndDeduplicates() {
        val raw = """
            {
              "ok": 1,
              "users": [
                {"idstr": "1001", "screen_name": "张三", "avatar_large": "https://tvax1.sinaimg.cn/a.jpg"},
                {"idstr": "1002", "screen_name": "Alice", "profile_image_url": "http://tvax1.sinaimg.cn/b.jpg"},
                {"idstr": "1001", "screen_name": "张三", "avatar_large": "https://tvax1.sinaimg.cn/a.jpg"}
              ]
            }
        """.trimIndent()
        val root = json.parseToJsonElement(raw).jsonObject
        val users = WeiboJsonParser.parseFriendsList(root)
        assertEquals(2, users.size)
        assertEquals("张三", users[0].screenName)
        assertEquals("https://tvax1.sinaimg.cn/b.jpg", users[1].avatarUrl)
    }

    @Test
    fun parseTopicSearchResults_parsesMobileCardsAndAjaxTopics() {
        val mobileRaw = """
            {
              "ok": 1,
              "data": {
                "cards": [
                  {
                    "card_type": 11,
                    "card_group": [
                      {"card_type": 42, "title_sub": "#Android16适配#", "desc1": "12万阅读", "desc2": "345讨论"},
                      {"card_type": 42, "title_sub": "Compose开发", "desc": "热门话题"}
                    ]
                  }
                ]
              }
            }
        """.trimIndent()
        val topics = WeiboJsonParser.parseTopicSearchResults(json.parseToJsonElement(mobileRaw).jsonObject)
        assertEquals(2, topics.size)
        assertEquals("Android16适配", topics[0].title)
        assertEquals("12万阅读 · 345讨论", topics[0].subtitle)
        assertEquals("Compose开发", topics[1].title)
    }

    @Test
    fun parseEmojiCatalog_parsesCategorizedEmoticons() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "emoticon": {
                  "ZH_CN": {
                    "children": [
                      {
                        "category": "默认",
                        "list": [
                          {"value": "[微笑]", "url": "//face.t.sinajs.cn/t4/appstyle/expression/ext/normal/e3/2018new_weixioa02_org.png"},
                          {"value": "[测试表情]", "url": "http://face.t.sinajs.cn/test/demo.png"}
                        ]
                      },
                      {
                        "category": "节日",
                        "list": [
                          {"value": "[灯笼]", "url": "https://face.t.sinajs.cn/test/lantern.png"}
                        ]
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val categories = WeiboJsonParser.parseEmojiCatalog(json.parseToJsonElement(raw).jsonObject)
        assertEquals(2, categories.size)
        assertEquals("默认", categories[0].name)
        assertEquals(2, categories[0].items.size)
        assertEquals("https://face.t.sinajs.cn/test/demo.png", categories[0].items[1].url)
        assertEquals("https://face.t.sinajs.cn/test/demo.png", WeiboEmojiRegistry.resolve("[测试表情]"))
    }

    @Test
    fun parseVideoDispatchAndInitAndBuildMediaJson_works() {
        val dispatchRaw = """
            {
              "ok": 1,
              "data": {
                "video": {
                  "init_url": "https://fileplatform.api.weibo.com/2/multimedia/init.json",
                  "upload_url": "https://fileplatform.api.weibo.com/2/multimedia/upload.json",
                  "check_url": "https://fileplatform.api.weibo.com/2/multimedia/check.json"
                }
              }
            }
        """.trimIndent()
        val urls = WeiboJsonParser.parseVideoDispatchUrls(json.parseToJsonElement(dispatchRaw).jsonObject)
        assertNotNull(urls)
        assertEquals("https://fileplatform.api.weibo.com/2/multimedia/init.json", urls?.initUrl)

        val initRaw = """
            {
              "data": {
                "media_id": "5111222333444",
                "upload_id": "up_abc",
                "auth": "auth_xyz",
                "strategy": {"chunk_size": 2048}
              }
            }
        """.trimIndent()
        val initRes = WeiboJsonParser.parseVideoInitResult(
            json.parseToJsonElement(initRaw).jsonObject,
            fileSizeBytes = 10L * 1024L * 1024L,
        )
        assertNotNull(initRes)
        assertEquals("5111222333444", initRes?.mediaId)
        assertEquals(2048L * 1024L, initRes?.chunkSizeBytes)

        val mediaJson = WeiboJsonParser.buildVideoMediaJson("5111222333444", "演示视频", "pid_cover")
        val mediaObj = json.parseToJsonElement(mediaJson).jsonObject
        assertEquals("video", mediaObj["type"]?.jsonPrimitive?.content)
        assertEquals("5111222333444", mediaObj["media_id"]?.jsonPrimitive?.content)
        assertTrue(mediaObj["covers"]?.jsonArray?.isNotEmpty() == true)
    }
}
