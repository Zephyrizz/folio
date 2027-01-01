package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboWritePayloadTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `follow payload uses friend_uid and omits uid`() {
        val obj = json.parseToJsonElement(buildFollowUserPayload(" 123456 ", follow = true)).jsonObject
        assertEquals("123456", obj["friend_uid"]?.jsonPrimitive?.content)
        assertFalse(obj.containsKey("uid"))
        assertEquals("profile", obj["page"]?.jsonPrimitive?.content)
    }

    @Test
    fun `unfollow payload uses uid and omits friend_uid`() {
        val obj = json.parseToJsonElement(buildFollowUserPayload(" 123456 ", follow = false)).jsonObject
        assertEquals("123456", obj["uid"]?.jsonPrimitive?.content)
        assertFalse(obj.containsKey("friend_uid"))
    }

    @Test
    fun `web ajax unfollowUser targets destory endpoint with form encoded uid`() {
        val method = WeiboWebAjaxApi::class.java.getDeclaredMethod(
            "unfollowUser",
            String::class.java,
            kotlin.coroutines.Continuation::class.java,
        )
        val post = method.getAnnotation(retrofit2.http.POST::class.java)
        val formUrlEncoded = method.getAnnotation(retrofit2.http.FormUrlEncoded::class.java)
        val field = method.parameterAnnotations[0].filterIsInstance<retrofit2.http.Field>().firstOrNull()
        assertEquals("ajax/friendships/destory", post?.value)
        assertTrue(formUrlEncoded != null)
        assertEquals("uid", field?.value)
    }

    @Test
    fun `strips author weibo video suffix text from video status`() {
        val rawJson = """
            {
              "mid": "5001",
              "idstr": "5001",
              "text": "bro 以为他在玩山脊赛车 黄浦春马的微博视频",
              "text_raw": "bro 以为他在玩山脊赛车 黄浦春马的微博视频 http://t.cn/A6x123",
              "user": { "idstr": "101", "screen_name": "黄浦春马" },
              "page_info": {
                "type": "video",
                "object_type": "video",
                "object_id": "1034:5001",
                "page_url": "https://weibo.com/tv/show/1034:5001",
                "page_pic": { "url": "https://wx1.sinaimg.cn/large/cover.jpg" },
                "media_info": { "mp4_hd_url": "https://f.video.weibocdn.com/test.mp4" }
              },
              "url_struct": [
                {
                  "short_url": "http://t.cn/A6x123",
                  "url_title": "黄浦春马的微博视频",
                  "object_type": "video",
                  "ori_url": "https://weibo.com/tv/show/1034:5001"
                }
              ]
            }
        """.trimIndent()
        val status = WeiboJsonParser.parseStatus(json.parseToJsonElement(rawJson).jsonObject)!!
        assertEquals("bro 以为他在玩山脊赛车", status.textPlain)
    }

    @Test
    fun `does not promote reply_comment url_struct picture onto plain text subcomment`() {
        val rawComments = """
            {
              "ok": 1,
              "data": [
                {
                  "idstr": "2001",
                  "text": "纯文字回复，我没带图",
                  "text_raw": "纯文字回复，我没带图",
                  "user": { "idstr": "1", "screen_name": "路人乙" },
                  "reply_comment": {
                    "idstr": "2000",
                    "text": "上一条带图回复 查看图片",
                    "user": { "idstr": "2", "screen_name": "路人甲" },
                    "pic": { "pid": "sharedPid999", "url": "https://wx1.sinaimg.cn/orj360/sharedPid999.jpg" }
                  },
                  "url_struct": [
                    {
                      "short_url": "http://t.cn/replyPic",
                      "url_title": "查看图片",
                      "pic_ids": ["sharedPid999"]
                    }
                  ]
                },
                {
                  "idstr": "2002",
                  "text": "这条自己确实带图",
                  "text_raw": "这条自己确实带图",
                  "user": { "idstr": "3", "screen_name": "路人丙" },
                  "pic": { "pid": "ownPid888", "url": "https://wx1.sinaimg.cn/orj360/ownPid888.jpg" }
                }
              ]
            }
        """.trimIndent()
        val page = WeiboJsonParser.parseSubCommentsPage(json.parseToJsonElement(rawComments).jsonObject)
        assertEquals(2, page.comments.size)
        assertNull(page.comments[0].picItem)
        assertEquals("ownPid888", page.comments[1].picItem?.id)
        assertTrue(page.comments[1].picItem?.originalUrl?.contains("/large/ownPid888.jpg") == true)
    }
}
