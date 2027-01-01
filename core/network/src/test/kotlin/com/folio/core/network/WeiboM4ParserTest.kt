package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboM4ParserTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun `parseUnreadCounts reads all five interaction categories`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "mention_status": 2,
                "mention_cmt": 1,
                "cmt": 5,
                "attitude": 9,
                "follower": 3
              }
            }
        """.trimIndent()
        val root = json.parseToJsonElement(raw) as JsonObject
        val summary = WeiboJsonParser.parseUnreadCounts(root)
        assertEquals(2, summary.mentionStatus)
        assertEquals(1, summary.mentionCmt)
        assertEquals(5, summary.cmt)
        assertEquals(9, summary.attitude)
        assertEquals(3, summary.follower)
        assertEquals(20, summary.totalInteractCount)
        assertEquals("2:1:5:9:3", summary.fingerprint())
    }

    @Test
    fun `parsePushCountUnreadSummary reads live push_count schema and ignores noisy fields`() {
        val raw = """
            {
              "cmt": 2,
              "mention_status": 1,
              "mention_cmt": 3,
              "attitude": 4,
              "message_flow_attitude_unread": 6,
              "follower": 1,
              "dm_total": 5,
              "dm_pub_total": 2,
              "dm": 318,
              "chat_group": 318,
              "attention_follower_cmt": 298,
              "attention_follower_mention_status": 21,
              "status_24unread": 100
            }
        """.trimIndent()
        val summary = WeiboJsonParser.parsePushCountUnreadSummary(raw)
        assertNotNull(summary)
        summary!!
        assertEquals(1, summary.mentionStatus)
        assertEquals(3, summary.mentionCmt)
        assertEquals(2, summary.cmt)
        assertEquals(6, summary.attitude)
        assertEquals(1, summary.follower)
        assertEquals(5, summary.dm)
        assertEquals(2, summary.dmPublic)
        assertEquals(13, summary.totalInteractCount)
        assertEquals(7, summary.totalDmCount)
    }

    @Test
    fun `parsePushCountUnreadSummary handles JSONP wrapper and rejects error payloads`() {
        val jsonp = """__jp0({"cmt":1,"attitude":2,"follower":0,"dm_total":3,"dm_pub_total":0});"""
        val summary = WeiboJsonParser.parsePushCountUnreadSummary(jsonp)
        assertNotNull(summary)
        assertEquals(1, summary!!.cmt)
        assertEquals(2, summary.attitude)
        assertEquals(3, summary.dm)

        assertNull(WeiboJsonParser.parsePushCountUnreadSummary("""{"error":"Forbidden"}"""))
        assertNull(WeiboJsonParser.parsePushCountUnreadSummary("""{"error_code":21332,"error":"token expired"}"""))
        assertNull(WeiboJsonParser.parsePushCountUnreadSummary("<html>404</html>"))
    }

    @Test
    fun `parseMessageNotices preserves targetMid and anchorCommentId separately`() {
        val raw = """
            {
              "ok": 1,
              "data": [
                {
                  "idstr": "99887766",
                  "created_at": "Tue Dec 09 10:00:00 +0800 2026",
                  "text": "这条评论很赞",
                  "region_name": "发布于 北京",
                  "user": { "idstr": "1001", "screen_name": "评论者A", "verified": true },
                  "status": {
                    "mid": "50011223344",
                    "text": "原微博正文内容",
                    "user": { "idstr": "2002", "screen_name": "博主B" }
                  }
                }
              ]
            }
        """.trimIndent()
        val root = json.parseToJsonElement(raw) as JsonObject
        val page = WeiboJsonParser.parseMessageNotices(root, MessageCategory.RECEIVED_COMMENT, page = 1)
        assertEquals(1, page.items.size)
        val item = page.items.first()
        assertEquals("99887766", item.anchorCommentId)
        assertEquals("50011223344", item.targetMid)
        assertEquals("IP属地：北京", item.regionName)
        assertNotNull(item.targetStatus)
        assertEquals("50011223344", item.targetStatus?.mid)
    }

    @Test
    fun `parseUserProfile merges info and detail including IP location`() {
        val infoRaw = """
            {
              "ok": 1,
              "data": {
                "user": {
                  "idstr": "1195230310",
                  "screen_name": "测试博主",
                  "avatar_hd": "https://tvax1.sinaimg.cn/avatar.jpg",
                  "followers_count": 12345,
                  "friends_count": 321,
                  "statuses_count": 888,
                  "following": true,
                  "follow_me": false,
                  "verified": true
                }
              }
            }
        """.trimIndent()
        val detailRaw = """
            {
              "ok": 1,
              "data": {
                "ip_location": "IP属地：上海",
                "description": "个人简介文本",
                "verified_reason": "数码博主",
                "gender": "m",
                "remark": "老友"
              }
            }
        """.trimIndent()
        val profile = WeiboJsonParser.parseUserProfile(
            infoRoot = json.parseToJsonElement(infoRaw) as JsonObject,
            detailRoot = json.parseToJsonElement(detailRaw) as JsonObject,
        )
        assertNotNull(profile)
        assertEquals("1195230310", profile!!.user.uid)
        assertEquals("IP属地：上海", profile.ipLocation)
        assertEquals("数码博主", profile.verifiedReason)
        assertEquals("男", profile.gender)
        assertEquals("老友", profile.remark)
        assertEquals(12345, profile.followersCount)
        assertTrue(profile.following)
    }

    @Test
    fun `parseSuperTopics and parseSuperTopicDetailPage extract containerId and checkin status`() {
        val listRaw = """
            {
              "ok": 1,
              "data": {
                "list": [
                  {
                    "topic_name": "Android开发",
                    "link": "https://weibo.com/p/100808abc123def/super_index",
                    "content1": "1.2万帖子",
                    "level": "8",
                    "is_sign": 1
                  }
                ]
              }
            }
        """.trimIndent()
        val items = WeiboJsonParser.parseSuperTopics(json.parseToJsonElement(listRaw) as JsonObject)
        assertEquals(1, items.size)
        assertEquals("100808abc123def", items.first().containerId)
        assertEquals("Android开发", items.first().title)
        assertEquals("Lv.8", items.first().levelText)
        assertTrue(items.first().checkedIn)

        val detailRaw = """
            {
              "ok": 1,
              "data": {
                "pageInfo": {
                  "page_title": "Android开发",
                  "desc_more": "Android 开发者交流超话",
                  "content1": "3.4万粉丝",
                  "content2": "5.6万帖子",
                  "toolbar_menus": [
                    { "name": "签到", "type": "checkin", "scheme": "/api/container/button?id=100808abc123def" }
                  ]
                },
                "cards": []
              }
            }
        """.trimIndent()
        val detailPage = WeiboJsonParser.parseSuperTopicDetailPage(
            root = json.parseToJsonElement(detailRaw) as JsonObject,
            containerId = "100808abc123def",
            page = 1,
        )
        assertNotNull(detailPage.detail)
        assertEquals("Android开发", detailPage.detail!!.item.title)
        assertEquals("Android 开发者交流超话", detailPage.detail!!.description)
        assertEquals("/api/container/button?id=100808abc123def", detailPage.detail!!.checkInButtonScheme)
    }

    @Test
    fun `WeiboDeepLinkParser resolves web, sinaweibo, folio, QR login, and blocks unsafe schemes`() {
        val status = WeiboDeepLinkParser.parse("https://weibo.com/1195230310/P1a2B3c4D?commentId=778899")
        assertTrue(status is FolioDeepLink.Status)
        assertEquals("P1a2B3c4D", (status as FolioDeepLink.Status).idOrMblogId)
        assertEquals("778899", status.anchorCommentId)

        val profile = WeiboDeepLinkParser.parse("https://m.weibo.cn/u/1195230310")
        assertTrue(profile is FolioDeepLink.Profile)
        assertEquals("1195230310", (profile as FolioDeepLink.Profile).uid)

        val nickProfile = WeiboDeepLinkParser.parse("sinaweibo://userinfo?nick=FolioTester")
        assertTrue(nickProfile is FolioDeepLink.Profile)
        assertEquals("FolioTester", (nickProfile as FolioDeepLink.Profile).screenName)

        val topic = WeiboDeepLinkParser.parse("https://weibo.com/p/100808abc123/super_index")
        assertTrue(topic is FolioDeepLink.SuperTopic)
        assertEquals("100808abc123", (topic as FolioDeepLink.SuperTopic).containerId)

        val search = WeiboDeepLinkParser.parse("https://s.weibo.com/weibo?q=Android16")
        assertTrue(search is FolioDeepLink.Search)
        assertEquals("Android16", (search as FolioDeepLink.Search).keyword)

        val qrConfirm = WeiboDeepLinkParser.parse("https://passport.weibo.cn/signin/qrlogin?qrid=xyz")
        assertTrue(qrConfirm is FolioDeepLink.WebLoginQrConfirm)

        val folioMsg = WeiboDeepLinkParser.parse("folio://messages")
        assertEquals(FolioDeepLink.MessageTab, folioMsg)

        val unsafeJs = WeiboDeepLinkParser.parse("javascript:alert(1)")
        assertTrue(unsafeJs is FolioDeepLink.Unsupported)

        val unsafeFile = WeiboDeepLinkParser.parse("file:///etc/passwd")
        assertTrue(unsafeFile is FolioDeepLink.Unsupported)

        assertTrue(WeiboDeepLinkParser.isTrustedWeiboCookieHost("m.weibo.cn"))
        assertTrue(WeiboDeepLinkParser.isTrustedWeiboCookieHost("weibo.com"))
        assertEquals(false, WeiboDeepLinkParser.isTrustedWeiboCookieHost("evil-weibo.com"))
        assertNull(WeiboDeepLinkParser.ensureHttpsIfSupported("javascript:void(0)"))
    }

    @Test
    fun `parseTimelinePage supports data_list and since_id from web mymblog`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "since_id": "500999888777",
                "list": [
                  {
                    "mid": "50012345678",
                    "text": "个人主页分享图片",
                    "visible": { "type": 1 },
                    "user": { "idstr": "1195230310", "screen_name": "御剑斩樱" }
                  }
                ]
              }
            }
        """.trimIndent()
        val page = WeiboJsonParser.parseTimelinePage(json.parseToJsonElement(raw) as JsonObject)
        assertEquals(1, page.statuses.size)
        assertEquals("50012345678", page.statuses.first().mid)
        assertEquals(1, page.statuses.first().visibleType)
        assertEquals("500999888777", page.nextMaxId)
        assertTrue(page.hasMore)
    }

    @Test
    fun `parseUserProfile normalizes cover url and extracts rich about details`() {
        val infoRaw = """
            {
              "ok": 1,
              "data": {
                "user": {
                  "idstr": "1195230310",
                  "screen_name": "御剑斩樱",
                  "cover_image_phone": "https://ww1.sinaimg.cn/crop.0.0/cover1.jpg;https://ww2.sinaimg.cn/cover2.jpg",
                  "mbrank": 6,
                  "followers_count": 43,
                  "friends_count": 186,
                  "statuses_count": 761
                }
              }
            }
        """.trimIndent()
        val detailRaw = """
            {
              "ok": 1,
              "data": {
                "ip_location": "IP属地：日本",
                "location": "海外 日本",
                "birthday": "1998-05-12 金牛座",
                "created_at": "2012-03-10 12:00:00",
                "education": { "school": "东京某大学" },
                "career": [{ "company": "独立工作室" }],
                "sunshine_credit": { "level": "信用极好" },
                "domain": "yujianzhanying",
                "label_desc": [
                  { "name": "摄影" },
                  "动漫"
                ]
              }
            }
        """.trimIndent()
        val profile = WeiboJsonParser.parseUserProfile(
            infoRoot = json.parseToJsonElement(infoRaw) as JsonObject,
            detailRoot = json.parseToJsonElement(detailRaw) as JsonObject,
        )
        assertNotNull(profile)
        assertEquals("https://ww1.sinaimg.cn/crop.0.0/cover1.jpg", profile!!.coverImageUrl)
        assertEquals("海外 日本", profile.location)
        assertEquals("1998-05-12 金牛座", profile.birthday)
        assertEquals("2012-03-10 12:00:00", profile.createdAtText)
        assertEquals("东京某大学", profile.education)
        assertEquals("独立工作室", profile.company)
        assertEquals("信用极好", profile.sunshineCredit)
        assertEquals("yujianzhanying", profile.domain)
        assertEquals(6, profile.mbrank)
        assertEquals(listOf("摄影", "动漫"), profile.labels)
    }

    @Test
    fun `parseUserImageWall extracts album pids and since_id cursor`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "since_id": "20261210_99",
                "list": [
                  { "pid": "006abc123gy1" },
                  { "pid": "006def456gy1", "type": "gif" }
                ]
              }
            }
        """.trimIndent()
        val wall = WeiboJsonParser.parseUserImageWall(json.parseToJsonElement(raw) as JsonObject)
        assertEquals(2, wall.items.size)
        assertEquals("https://wx1.sinaimg.cn/orj360/006abc123gy1.jpg", wall.items[0].thumbnailUrl)
        assertEquals(WeiboMediaType.GIF, wall.items[1].type)
        assertEquals("https://wx1.sinaimg.cn/large/006def456gy1.gif", wall.items[1].largeUrl)
        assertEquals("20261210_99", wall.nextSinceId)
        assertTrue(wall.hasMore)
    }

    @Test
    fun `WeiboDeepLinkParser routes qr_weibo_cn and passport qr scan urls to WebLoginQrConfirm`() {
        val qrShort = WeiboDeepLinkParser.parse("https://qr.weibo.cn/g/abc123")
        assertTrue(qrShort is FolioDeepLink.WebLoginQrConfirm)

        val cnScan = WeiboDeepLinkParser.parse("https://passport.weibo.cn/signin/qrcode/scan?qr=xyz789")
        assertTrue(cnScan is FolioDeepLink.WebLoginQrConfirm)

        val comScan = WeiboDeepLinkParser.parse("https://passport.weibo.com/sso/qrcode/scan?qr=xyz789")
        assertTrue(comScan is FolioDeepLink.WebLoginQrConfirm)

        val realQrUrl = "https://passport.weibo.cn/signin/qrcode/scan?qr=3OWFrIC3qAANGvIGR1SMA8SC_ihoYypaqBnFyY29kZQ..&sinainternalbrowser=topnav&showmenu=0"
        val realParsed = WeiboDeepLinkParser.parse(realQrUrl)
        assertTrue(realParsed is FolioDeepLink.WebLoginQrConfirm)
        assertEquals(realQrUrl, (realParsed as FolioDeepLink.WebLoginQrConfirm).url)
    }

    @Test
    fun `parseVideoComponentPlayInfo filters subtitles, audio, and extracts all sorted video resolutions`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "Component_Play_Playinfo": {
                  "object_id": "1034:5111222333",
                  "urls": {
                    "高清 720P": "https://f.video.weibocdn.com/720p.mp4",
                    "zh_media_subtitle": "https://f.video.weibocdn.com/zh_sub.vtt",
                    "en_subtitle": "https://f.video.weibocdn.com/en_sub.srt"
                  },
                  "playback_list": [
                    {
                      "meta": { "label": "mp4_360p", "quality_index": 360 },
                      "play_info": { "url": "https://f.video.weibocdn.com/360p.mp4", "mime": "video/mp4", "bitrate": 400000 }
                    },
                    {
                      "meta": { "label": "mp4_1080p", "quality_index": 1080, "fps": 60 },
                      "play_info": { "url": "https://f.video.weibocdn.com/1080p60.mp4", "mime": "video/mp4", "fps": 60, "bitrate": 4000000 }
                    },
                    {
                      "meta": { "label": "mp4_2160p", "quality_index": 2160 },
                      "play_info": { "url": "https://f.video.weibocdn.com/4k_hevc.mp4", "mime": "video/mp4", "video_codecs": "hev1.1.6", "bitrate": 8000000 }
                    },
                    {
                      "meta": { "label": "audio_mp4", "quality_index": 0 },
                      "play_info": { "url": "https://f.video.weibocdn.com/audio.m4a", "mime": "audio/mp4" }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val bundle = WeiboJsonParser.parseVideoComponentPlayInfo(json.parseToJsonElement(raw) as JsonObject)
        assertEquals(listOf("1080P 60帧", "720P", "360P", "4K (HEVC)"), bundle.qualities.map { it.label })
        assertEquals(2, bundle.subtitles.size)
        assertEquals("中文字幕", bundle.subtitles[0].label)
        assertEquals("zh", bundle.subtitles[0].language)
        assertEquals("英文字幕", bundle.subtitles[1].label)
    }

    @Test
    fun `classifySubtitleTrack distinguishes bilingual, non-Chinese languages, and ignores cn domain`() {
        assertEquals("zh-en" to "中英双语", WeiboJsonParser.classifySubtitleTrack("zh_en_subtitle", "", "https://f.video.weibocdn.cn/a.vtt"))
        assertEquals("zh-en" to "中英双语", WeiboJsonParser.classifySubtitleTrack("中英双语", "", "https://f.video.weibocdn.cn/b.srt"))
        assertEquals("zh-ja" to "中日双语", WeiboJsonParser.classifySubtitleTrack("中日双语", "", "https://f.video.weibocdn.cn/c.srt"))
        assertEquals("ja" to "日文字幕", WeiboJsonParser.classifySubtitleTrack("ja_media_subtitle", "", "https://f.video.weibocdn.cn/d.srt"))
        assertEquals("ja" to "日文字幕", WeiboJsonParser.classifySubtitleTrack("日语", "", "https://f.video.weibocdn.cn/e.srt"))
        assertEquals("ko" to "韩文字幕", WeiboJsonParser.classifySubtitleTrack("ko_subtitle", "", "https://f.video.weibocdn.cn/f.srt"))
        assertEquals("en" to "英文字幕", WeiboJsonParser.classifySubtitleTrack("英语", "", "https://f.video.weibocdn.cn/g.srt"))
        assertEquals("fr" to "法文字幕", WeiboJsonParser.classifySubtitleTrack("French", "", "https://f.video.weibocdn.cn/h.srt"))
        // Must NOT misclassify as Chinese just because URL host ends in .cn
        assertEquals("en" to "英文字幕", WeiboJsonParser.classifySubtitleTrack("subtitle", "", "https://f.video.weibocdn.cn/track_en.vtt"))
        assertEquals("" to "外挂字幕", WeiboJsonParser.classifySubtitleTrack("media_subtitle", "", "https://f.video.weibocdn.cn/unknown.vtt"))
    }

    @Test
    fun `parseVideoComponentPlayInfo parses subtitle_list metadata, deduplicates signed URLs, and disambiguates duplicate labels`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "Component_Play_Playinfo": {
                  "object_id": "1034:999888777",
                  "subtitle_list": [
                    {
                      "url": "https://f.video.weibocdn.cn/sub_zh.vtt?Expires=100&ssig=aaa",
                      "language_desc": "简体中文"
                    },
                    {
                      "url": "https://f.video.weibocdn.cn/sub_zh.vtt?Expires=200&ssig=bbb",
                      "lan_doc": "中文字幕"
                    },
                    {
                      "url": "https://f.video.weibocdn.cn/sub_zh_2.vtt?Expires=200&ssig=ccc",
                      "display_name": "中文"
                    },
                    {
                      "url": "https://f.video.weibocdn.cn/sub_bilingual.srt",
                      "title": "中英双语"
                    },
                    {
                      "url": "https://f.video.weibocdn.cn/sub_ja.srt",
                      "language": "ja",
                      "name": "日语"
                    }
                  ],
                  "playback_list": [
                    {
                      "meta": { "label": "mp4_720p", "quality_index": 720 },
                      "play_info": { "url": "https://f.video.weibocdn.com/720p.mp4", "mime": "video/mp4", "protocol": "general" }
                    },
                    {
                      "meta": { "label": "mp4_1080p", "quality_index": 1080 },
                      "play_info": { "url": "https://f.video.weibocdn.com/1080p_video_only.mp4", "mime": "video/mp4", "protocol": "dash" }
                    },
                    {
                      "meta": { "label": "mp4_4k_dash", "quality_index": 2160 },
                      "play_info": { "url": "https://f.video.weibocdn.com/4k_video_only.m4s", "mime": "video/mp4", "protocol": "dash" }
                    },
                    {
                      "meta": { "label": "mp4_1080p_mpd", "quality_index": 1080 },
                      "play_info": { "url": "https://f.video.weibocdn.com/1080p.mpd", "mime": "application/dash+xml", "protocol": "dash" }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val bundle = WeiboJsonParser.parseVideoComponentPlayInfo(json.parseToJsonElement(raw) as JsonObject)
        // Video-only DASH .mp4/.m4s segments must be filtered out; muxed 720P stays
        assertEquals(listOf("720P"), bundle.qualities.map { it.label })
        // Subtitles: 2 distinct zh (deduped signed URL, disambiguated label), 1 zh-en, 1 ja
        assertEquals(4, bundle.subtitles.size)
        assertEquals(listOf("中文字幕", "中文字幕 (2)", "中英双语", "日文字幕"), bundle.subtitles.map { it.label })
        assertEquals(listOf("zh", "zh", "zh-en", "ja"), bundle.subtitles.map { it.language })
    }

    @Test
    fun `parseMessageNotices parses mixed status likes, top-level comment likes, and sub-comment likes`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "max_id_str": "500999",
                "attitudes": [
                  {
                    "idstr": "9001",
                    "created_at": "Mon Dec 21 10:00:00 +0800 2026",
                    "text": "",
                    "user": { "idstr": "101", "screen_name": "点赞人A" },
                    "status": {
                      "mid": "5100",
                      "text": "我的原微博正文",
                      "user": { "idstr": "200", "screen_name": "我" }
                    }
                  },
                  {
                    "idstr": "9002",
                    "created_at": "Mon Dec 21 10:01:00 +0800 2026",
                    "text": "赞",
                    "user": { "idstr": "102", "screen_name": "点赞人B" },
                    "comment": {
                      "idstr": "6001",
                      "rootidstr": "6001",
                      "text": "我的一级评论",
                      "user": { "idstr": "200", "screen_name": "我" },
                      "status": {
                        "mid": "5200",
                        "text": "别人的原微博",
                        "user": { "idstr": "300", "screen_name": "博主C" }
                      }
                    }
                  },
                  {
                    "idstr": "9003",
                    "created_at": "Mon Dec 21 10:02:00 +0800 2026",
                    "text": "",
                    "user": { "idstr": "103", "screen_name": "点赞人C" },
                    "comment": {
                      "idstr": "6002",
                      "rootidstr": "6001",
                      "text": "我的楼中楼回复",
                      "user": { "idstr": "200", "screen_name": "我" },
                      "status": {
                        "mid": "5200",
                        "text": "别人的原微博",
                        "user": { "idstr": "300", "screen_name": "博主C" }
                      }
                    }
                  },
                  {
                    "idstr": "9004",
                    "created_at": "Mon Dec 21 10:03:00 +0800 2026",
                    "text": "",
                    "object_type": "comment",
                    "user": { "idstr": "104", "screen_name": "点赞人D" },
                    "status": {
                      "idstr": "6010",
                      "rootidstr": "6010",
                      "text": "被赞的多态评论字段",
                      "user": { "idstr": "200", "screen_name": "我" },
                      "status": {
                        "mid": "5300",
                        "text": "多态原微博正文",
                        "user": { "idstr": "301", "screen_name": "博主D" }
                      }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val page = WeiboJsonParser.parseMessageNotices(
            root = json.parseToJsonElement(raw) as JsonObject,
            category = MessageCategory.LIKES,
            page = 1,
        )
        assertEquals("500999", page.nextMaxId)
        assertTrue(page.hasMore)
        assertEquals(4, page.items.size)

        // 1. Status like
        val statusLike = page.items[0]
        assertEquals("赞了这条微博", statusLike.textPlain)
        assertEquals("5100", statusLike.targetMid)
        assertNull(statusLike.anchorCommentId)
        assertNull(statusLike.anchorRootCommentId)

        // 2. Top-level comment like
        val topCmtLike = page.items[1]
        assertEquals("赞了你的评论", topCmtLike.textPlain)
        assertTrue(topCmtLike.replySnippet.contains("我的一级评论"))
        assertEquals("6001", topCmtLike.anchorCommentId)
        assertNull(topCmtLike.anchorRootCommentId)
        assertEquals("5200", topCmtLike.targetMid)
        assertNotNull(topCmtLike.targetStatus)

        // 3. Floor-in-floor sub-comment like
        val subCmtLike = page.items[2]
        assertEquals("赞了你的评论", subCmtLike.textPlain)
        assertEquals("6002", subCmtLike.anchorCommentId)
        assertEquals("6001", subCmtLike.anchorRootCommentId)
        assertEquals("5200", subCmtLike.targetMid)
        assertNotNull(subCmtLike.targetStatus)

        // 4. Polymorphic comment placed under `status`
        val polyCmtLike = page.items[3]
        assertEquals("赞了你的评论", polyCmtLike.textPlain)
        assertEquals("6010", polyCmtLike.anchorCommentId)
        assertNull(polyCmtLike.anchorRootCommentId)
        assertEquals("5300", polyCmtLike.targetMid)
        assertNotNull(polyCmtLike.targetStatus)
    }

    @Test
    fun `parseMessageNotices extracts root comment id and seed for floor-in-floor comment notifications`() {
        val raw = """
            {
              "ok": 1,
              "data": {
                "max_id": 0,
                "comments": [
                  {
                    "idstr": "7001",
                    "rootidstr": "7001",
                    "created_at": "Mon Dec 21 10:05:00 +0800 2026",
                    "text": "一级评论正文",
                    "user": { "idstr": "401", "screen_name": "网友A" },
                    "status": {
                      "mid": "5400",
                      "text": "原微博内容",
                      "user": { "idstr": "200", "screen_name": "我" }
                    }
                  },
                  {
                    "idstr": "7002",
                    "rootidstr": "7001",
                    "created_at": "Mon Dec 21 10:06:00 +0800 2026",
                    "text": "楼中楼回复正文",
                    "user": { "idstr": "402", "screen_name": "网友B" },
                    "reply_comment": {
                      "idstr": "7001",
                      "text": "一级评论正文",
                      "user": { "idstr": "401", "screen_name": "网友A" }
                    },
                    "status": {
                      "mid": "5400",
                      "text": "原微博内容",
                      "user": { "idstr": "200", "screen_name": "我" }
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val page = WeiboJsonParser.parseMessageNotices(
            root = json.parseToJsonElement(raw) as JsonObject,
            category = MessageCategory.RECEIVED_COMMENT,
            page = 1,
        )
        assertNull(page.nextMaxId)
        assertEquals(false, page.hasMore)
        assertEquals(2, page.items.size)

        val topComment = page.items[0]
        assertEquals("7001", topComment.anchorCommentId)
        assertNull(topComment.anchorRootCommentId)
        assertNull(topComment.anchorRootComment)

        val subComment = page.items[1]
        assertEquals("7002", subComment.anchorCommentId)
        assertEquals("7001", subComment.anchorRootCommentId)
        assertNotNull(subComment.anchorRootComment)
        assertEquals("7001", subComment.anchorRootComment?.id)
    }
}
