package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboDirectMessageParserTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `parseContactPage extracts 1-on-1 conversations, stranger folder, and filters groups`() {
        val raw = """
            {
              "totalNumber": 4,
              "next_cursor": 15,
              "contacts": [
                {
                  "unread_count": 3,
                  "user": {
                    "id": -100,
                    "idstr": "-100",
                    "type": 3,
                    "name": "留言板"
                  },
                  "message": {
                    "idstr": "9001",
                    "text": "你好请问还在吗",
                    "media_type": 0,
                    "created_at": "Sat Dec 19 00:46:51 +0800 2026"
                  }
                },
                {
                  "unread_count": 2,
                  "user": {
                    "id": 123456789,
                    "idstr": "123456789",
                    "type": 1,
                    "screen_name": "林屿森",
                    "remark": "阿林",
                    "avatar_large": "http://tvax1.sinaimg.cn/crop.jpg",
                    "verified": true,
                    "verified_type": 0,
                    "position": 1,
                    "is_blocked": true
                  },
                  "message": {
                    "idstr": "9002",
                    "text": "分享图片",
                    "media_type": 1,
                    "ext_text": { "dm_send_time": 1766073600000 }
                  }
                },
                {
                  "unread_count": 5,
                  "user": {
                    "id": 4999999999999999,
                    "idstr": "4999999999999999",
                    "type": 2,
                    "name": "极简设计群"
                  },
                  "message": {
                    "idstr": "9003",
                    "text": "群消息"
                  }
                },
                {
                  "unread_count": 1,
                  "user": {
                    "id": 888,
                    "idstr": "888",
                    "type": 12,
                    "name": "订阅号"
                  },
                  "message": {
                    "idstr": "9004",
                    "text": "通知"
                  }
                }
              ]
            }
        """.trimIndent()

        val root = json.parseToJsonElement(raw) as JsonObject
        val page = WeiboDirectMessageParser.parseContactPage(root, isStrangerList = false)

        assertTrue(page.hasStrangerFolder)
        assertEquals(3, page.strangerFolderUnread)
        assertEquals("你好请问还在吗", page.strangerFolderPreview)
        assertEquals(15L, page.nextCursor)
        assertTrue(page.hasMore)

        assertEquals(1, page.conversations.size)
        val conv = page.conversations.first()
        assertEquals("123456789", conv.peerUid)
        assertEquals("阿林", conv.displayName)
        assertEquals("https://tvax1.sinaimg.cn/crop.jpg", conv.peerUser.avatarUrl)
        assertTrue(conv.peerUser.verified)
        assertTrue(conv.isPinned)
        assertTrue(conv.isBlocked)
        assertEquals(2, conv.unreadCount)
        assertEquals("[图片]", conv.lastMessageText)
    }

    @Test
    fun `parseHistoryPage sorts ascending, extracts att_ids, pic_infos, cards, and placeholders`() {
        val raw = """
            {
              "following": true,
              "last_read_mid": "5004",
              "next_cursor": 0,
              "direct_messages": [
                {
                  "idstr": "5004",
                  "sender_id": 222,
                  "recipient_id": 111,
                  "text": "",
                  "media_type": 2,
                  "created_at": "Sat Dec 19 01:04:00 +0800 2026"
                },
                {
                  "idstr": "5003",
                  "sender_id": 111,
                  "recipient_id": 222,
                  "text": "看这条微博",
                  "media_type": 0,
                  "created_at": "Sat Dec 19 01:03:00 +0800 2026",
                  "url_objects": [
                    {
                      "info": { "url_short": "http://t.cn/A6test", "url_long": "http://m.weibo.cn/status/123" },
                      "object": {
                        "object_type": "webpage",
                        "object": {
                          "display_name": "极简美学指南",
                          "summary": "正文摘要",
                          "url": "https://m.weibo.cn/status/123",
                          "author": { "display_name": "设计周刊" }
                        }
                      }
                    }
                  ]
                },
                {
                  "idstr": "5002",
                  "sender_id": 222,
                  "recipient_id": 111,
                  "text": "分享图片",
                  "media_type": 1,
                  "att_ids": ["99887766"],
                  "created_at": "Sat Dec 19 01:02:00 +0800 2026"
                },
                {
                  "idstr": "5001",
                  "sender_id": 111,
                  "recipient_id": 222,
                  "text": "早上好[微笑]",
                  "media_type": 0,
                  "created_at": "Sat Dec 19 01:01:00 +0800 2026"
                }
              ]
            }
        """.trimIndent()

        val root = json.parseToJsonElement(raw) as JsonObject
        val page = WeiboDirectMessageParser.parseHistoryPage(root, countHint = 20)

        assertEquals(listOf("5001", "5002", "5003", "5004"), page.messages.map { it.id })
        assertEquals("5001", page.nextMaxId)
        assertFalse(page.hasMore)

        val textMsg = page.messages[0]
        assertEquals(DirectMessageMediaKind.TEXT, textMsg.mediaKind)
        assertEquals("早上好[微笑]", textMsg.text)

        val imgMsg = page.messages[1]
        assertEquals(DirectMessageMediaKind.IMAGE, imgMsg.mediaKind)
        assertEquals(
            "https://upload.api.weibo.com/2/mss/msget?source=209678993&fid=99887766",
            imgMsg.displayThumbnailUrls.first(),
        )
        assertEquals(
            "https://upload.api.weibo.com/2/mss/msget?source=209678993&fid=99887766",
            imgMsg.displayImageUrls.first(),
        )

        val cardMsg = page.messages[2]
        assertEquals(DirectMessageMediaKind.WEIBO_CARD, cardMsg.mediaKind)
        assertNotNull(cardMsg.card)
        assertEquals("极简美学指南", cardMsg.card?.title)
        assertEquals("https://m.weibo.cn/status/123", cardMsg.card?.url)

        val voiceMsg = page.messages[3]
        assertEquals(DirectMessageMediaKind.VOICE, voiceMsg.mediaKind)
    }

    @Test
    fun `parseUploadFid and parseDmUnreadCounts handle JSON and JSONP responses`() {
        val uploadRoot = json.parseToJsonElement("""{"fid":"51234567890","thumbnail_600":"https://..."}""") as JsonObject
        assertEquals("51234567890", WeiboDirectMessageParser.parseUploadFid(uploadRoot))

        val missingRoot = json.parseToJsonElement("""{"error_code":21301}""") as JsonObject
        assertNull(WeiboDirectMessageParser.parseUploadFid(missingRoot))

        assertEquals(4 to 2, WeiboDirectMessageParser.parseDmUnreadCounts("""{"dm_total":4,"dm_pub_total":2}"""))
        assertEquals(
            7 to 1,
            WeiboDirectMessageParser.parseDmUnreadCounts("""STK_12345({"dm_total":7,"dm_pub_total":1});"""),
        )
        assertEquals(0 to 0, WeiboDirectMessageParser.parseDmUnreadCounts("invalid"))
    }
}
