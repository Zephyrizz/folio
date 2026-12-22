package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class WeiboM2ParserTest {

    @Test
    fun `parses comments with floor-in-floor replies, normalized IP location, and filter hint`() {
        val jsonText = """
            {
              "ok": 1,
              "tips": "已开启精选评论",
              "max_id_str": "9002",
              "max_id_type": 0,
              "total_number": 42,
              "data": [
                {
                  "idstr": "5001",
                  "mid": "5001",
                  "created_at": "Tue Dec 08 18:10:00 +0800 2026",
                  "source": "来自广东",
                  "text": "主评论测试 <a href=\"#\">@测试号</a>",
                  "like_counts": 18,
                  "liked": false,
                  "total_number": 5,
                  "user": { "idstr": "101", "screen_name": "一级评论者" },
                  "comments": [
                    {
                      "idstr": "5002",
                      "created_at": "5分钟前",
                      "region_name": "发布于 北京",
                      "text": "楼中楼回复内容",
                      "user": { "idstr": "102", "screen_name": "二级回复者" }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val page = WeiboJsonParser.parseCommentsPage(Json.parseToJsonElement(jsonText).jsonObject)
        assertEquals(1, page.comments.size)
        assertEquals("9002", page.maxId)
        assertTrue(page.hasMore)
        assertEquals("已开启精选评论", page.filterHint)

        val c = page.comments.first()
        assertEquals("广东", c.regionName)
        assertEquals(18, c.likeCount)
        assertEquals(5, c.totalSubCommentsCount)
        assertEquals(1, c.subComments.size)
        assertEquals("发布于 北京", c.subComments.first().regionName)
    }

    @Test
    fun `parses edit history versions chronologically`() {
        val jsonText = """
            {
              "ok": 1,
              "statuses": [
                {
                  "version": 2,
                  "edit_at": "Tue Dec 08 18:20:00 +0800 2026",
                  "text_raw": "修改后的第二版正文",
                  "pic_num": 2
                },
                {
                  "version": 1,
                  "created_at": "Tue Dec 08 18:00:00 +0800 2026",
                  "text_raw": "初始第一版正文",
                  "pic_num": 1
                }
              ]
            }
        """.trimIndent()

        val history = WeiboJsonParser.parseEditHistory(Json.parseToJsonElement(jsonText).jsonObject)
        assertEquals(2, history.size)
        assertEquals(2, history[0].version)
        assertEquals("修改后的第二版正文", history[0].textPlain)
        assertEquals(2, history[0].picCount)
        assertEquals(1, history[1].version)
        assertEquals("初始第一版正文", history[1].textPlain)
    }

    @Test
    fun `parses long article JSON and HTML blocks cleanly`() {
        val jsonBody = """
            {
              "ok": 1,
              "data": {
                "title": "Android 16 适配指南",
                "summary": "16KB 对齐实践",
                "cover_img": "//wx1.sinaimg.cn/large/cover.jpg",
                "create_at": "2026-12-08",
                "userinfo": { "screen_name": "技术专栏" },
                "content": "<h2>背景</h2><p>第一段正文</p><p><img src=\"https://wx2.sinaimg.cn/large/fig1.jpg\" />图注说明</p>"
              }
            }
        """.trimIndent()

        val detail = WeiboJsonParser.parseArticleContent(jsonBody, "默认标题", "https://weibo.com/ttarticle/p/show?id=1")
        assertEquals("Android 16 适配指南", detail.title)
        assertEquals("https://wx1.sinaimg.cn/large/cover.jpg", detail.coverUrl)
        assertEquals("技术专栏", detail.authorName)
        assertTrue(detail.blocks.any { it is ArticleBlock.Heading && it.text == "背景" })
        assertTrue(detail.blocks.any { it is ArticleBlock.Paragraph && it.text == "第一段正文" })
        assertTrue(detail.blocks.any { it is ArticleBlock.Image && it.url == "https://wx2.sinaimg.cn/large/fig1.jpg" })
    }

    @Test
    fun `parses reposts, likes users, and ultra-long image dimensions`() {
        val repostJson = """
            {
              "ok": 1,
              "data": {
                "data": [
                  {
                    "idstr": "7001",
                    "mid": "7001",
                    "region_name": "上海",
                    "text_raw": "转发支持",
                    "user": { "idstr": "301", "screen_name": "转发者" }
                  }
                ],
                "max": 2,
                "total_number": 12
              }
            }
        """.trimIndent()
        val repostPage = WeiboJsonParser.parseRepostsPage(Json.parseToJsonElement(repostJson).jsonObject, currentPage = 1)
        assertEquals(1, repostPage.reposts.size)
        assertTrue(repostPage.hasMore)

        val likesJson = """
            {
              "ok": 1,
              "data": {
                "data": [
                  { "user": { "idstr": "401", "screen_name": "点赞用户", "ip_location": "四川" } }
                ],
                "max": 1
              }
            }
        """.trimIndent()
        val likesPage = WeiboJsonParser.parseLikesPage(Json.parseToJsonElement(likesJson).jsonObject, currentPage = 1)
        assertEquals(1, likesPage.users.size)
        assertFalse(likesPage.hasMore)
        assertEquals("四川", likesPage.users.first().ipLocation)

        val ultraLongJson = """
            {
              "ok": 1,
              "statuses": [
                {
                  "mid": "8001",
                  "text": "超长图测试",
                  "user": { "idstr": "501", "screen_name": "长图作者" },
                  "pic_infos": {
                    "p1": {
                      "type": "pic",
                      "largest": { "url": "https://wx1.sinaimg.cn/large/long.jpg", "width": 800, "height": 4200 }
                    }
                  }
                }
              ]
            }
        """.trimIndent()
        val status = WeiboJsonParser.parseTimelinePage(Json.parseToJsonElement(ultraLongJson).jsonObject).statuses.first()
        assertTrue(status.mediaItems.first().isUltraLong)
    }

    @Test
    fun `parses ajax page_info type 11 video playback_list qualities, image tiers, and Weibo emojis`() {
        val statusJson = """
            {
              "ok": 1,
              "data": {
                "idstr": "9101",
                "mid": "9101",
                "text": "测试视频和表情 <img alt=\"[doge]\" src=\"//face.t.sinajs.cn/t4/appstyle/expression/ext/normal/a1/2018new_doge02_org.png\"> <a href=\"https://t.cn/abc\">网页链接</a>",
                "user": { "idstr": "601", "screen_name": "视频博主" },
                "page_info": {
                  "type": "11",
                  "object_type": "video",
                  "object_id": "v9101",
                  "page_pic": { "url": "//wx1.sinaimg.cn/orj480/vcover.jpg" },
                  "media_info": {
                    "duration": 95,
                    "playback_list": [
                      {
                        "meta": { "label": "mp4_1080p" },
                        "play_info": { "url": "//f.video.weibocdn.com/1080.mp4" }
                      },
                      {
                        "meta": { "label": "mp4_720p" },
                        "play_info": { "url": "//f.video.weibocdn.com/720.mp4" }
                      },
                      {
                        "meta": { "label": "mp4_hd" },
                        "play_info": { "url": "//f.video.weibocdn.com/480.mp4" }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()

        val parsed = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(statusJson).jsonObject)!!
        assertTrue(parsed.textPlain.contains("[doge]"))
        assertEquals(
            "https://face.t.sinajs.cn/t4/appstyle/expression/ext/normal/a1/2018new_doge02_org.png",
            WeiboEmojiRegistry.resolve("[doge]"),
        )
        assertEquals(1, parsed.mediaItems.size)
        val video = parsed.mediaItems.first()
        assertEquals(WeiboMediaType.VIDEO, video.type)
        assertEquals("https://f.video.weibocdn.com/1080.mp4", video.videoUrl)
        assertEquals(listOf("1080P", "720P", "480P"), video.videoQualities.map { it.label })

        val imgJson = """
            {
              "ok": 1,
              "statuses": [
                {
                  "mid": "9102",
                  "text": "多清晰度图片",
                  "user": { "idstr": "602", "screen_name": "图博" },
                  "pic_infos": {
                    "img1": {
                      "type": "pic",
                      "bmiddle": { "url": "//wx1.sinaimg.cn/wap360/a.jpg" },
                      "large": { "url": "//wx1.sinaimg.cn/orj960/a.jpg" },
                      "largest": { "url": "//wx1.sinaimg.cn/large/a.jpg" }
                    }
                  }
                }
              ]
            }
        """.trimIndent()
        val imgItem = WeiboJsonParser.parseTimelinePage(Json.parseToJsonElement(imgJson).jsonObject).statuses.first().mediaItems.first()
        assertEquals("https://wx1.sinaimg.cn/wap360/a.jpg", imgItem.imageUrlForTier(0))
        assertEquals("https://wx1.sinaimg.cn/orj960/a.jpg", imgItem.imageUrlForTier(1))
        assertEquals("https://wx1.sinaimg.cn/large/a.jpg", imgItem.imageUrlForTier(2))
    }

    @Test
    fun `extracts comment pictures from pic pid fallback and url_struct pic_infos`() {
        val commentJson = """
            {
              "ok": 1,
              "data": [
                {
                  "idstr": "c1",
                  "text": "看看图 https://t.cn/p1",
                  "user": { "idstr": "1", "screen_name": "图评A" },
                  "url_struct": [
                    {
                      "short_url": "https://t.cn/p1",
                      "url_title": "评论配图",
                      "pic_infos": {
                        "pid123": {
                          "type": "pic",
                          "bmiddle": { "url": "//wx1.sinaimg.cn/orj360/pid123.jpg" },
                          "largest": { "url": "//wx1.sinaimg.cn/large/pid123.jpg" }
                        }
                      }
                    }
                  ]
                },
                {
                  "idstr": "c2",
                  "text": "评论配图",
                  "user": { "idstr": "2", "screen_name": "图评B" },
                  "pic": { "pid": "007abcGY" }
                }
              ]
            }
        """.trimIndent()

        val page = WeiboJsonParser.parseCommentsPage(Json.parseToJsonElement(commentJson).jsonObject)
        assertEquals(2, page.comments.size)
        assertEquals("看看图", page.comments[0].textPlain)
        assertEquals("https://wx1.sinaimg.cn/large/pid123.jpg", page.comments[0].picItem?.originalUrl)
        assertEquals("", page.comments[1].textPlain)
        assertEquals("https://wx1.sinaimg.cn/large/007abcGY.jpg", page.comments[1].picItem?.largeUrl)
    }

    @Test
    fun `prioritizes H264 MP4 streams over HEVC in playback_list`() {
        val jsonText = """
            {
              "ok": 1,
              "data": {
                "idstr": "9201",
                "mid": "9201",
                "text": "HEVC排序测试",
                "user": { "idstr": "701", "screen_name": "测试者" },
                "page_info": {
                  "type": "11",
                  "object_type": "video",
                  "media_info": {
                    "playback_list": [
                      {
                        "meta": { "label": "mp4_1080p", "video_codec": "hevc" },
                        "play_info": { "url": "//f.video.weibocdn.com/hevc1080.mp4", "video_codec": "hevc" }
                      },
                      {
                        "meta": { "label": "mp4_720p", "video_codec": "h264" },
                        "play_info": { "url": "//f.video.weibocdn.com/avc720.mp4", "video_codec": "h264" }
                      }
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val parsed = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(jsonText).jsonObject)!!
        val video = parsed.mediaItems.first()
        assertEquals("https://f.video.weibocdn.com/avc720.mp4", video.videoUrl)
        assertEquals(listOf("720P", "1080P (HEVC)"), video.videoQualities.map { it.label })
    }

    @Test
    fun `formats relative timeline time across minutes, today, yesterday, day before, and dates`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val now = ZonedDateTime.of(2026, 12, 8, 21, 30, 0, 0, zone).toInstant().toEpochMilli()

        val justNow = ZonedDateTime.of(2026, 12, 8, 21, 29, 25, 0, zone).toInstant().toEpochMilli()
        val minsAgo = ZonedDateTime.of(2026, 12, 8, 21, 5, 0, 0, zone).toInstant().toEpochMilli()
        val todayEarlier = ZonedDateTime.of(2026, 12, 8, 18, 55, 0, 0, zone).toInstant().toEpochMilli()
        val yesterday = ZonedDateTime.of(2026, 12, 7, 14, 5, 0, 0, zone).toInstant().toEpochMilli()
        val dayBefore = ZonedDateTime.of(2026, 12, 6, 9, 8, 0, 0, zone).toInstant().toEpochMilli()
        val olderSameYear = ZonedDateTime.of(2026, 12, 5, 23, 59, 0, 0, zone).toInstant().toEpochMilli()
        val lastYear = ZonedDateTime.of(2025, 12, 8, 10, 0, 0, 0, zone).toInstant().toEpochMilli()

        assertEquals("刚刚", WeiboTimeFormatter.formatRelativeTime(justNow, now, zone))
        assertEquals("25分钟前", WeiboTimeFormatter.formatRelativeTime(minsAgo, now, zone))
        assertEquals("今天18:55", WeiboTimeFormatter.formatRelativeTime(todayEarlier, now, zone))
        assertEquals("昨天14:05", WeiboTimeFormatter.formatRelativeTime(yesterday, now, zone))
        assertEquals("前天09:08", WeiboTimeFormatter.formatRelativeTime(dayBefore, now, zone))
        assertEquals("12-05", WeiboTimeFormatter.formatRelativeTime(olderSameYear, now, zone))
        assertEquals("2025-12-08", WeiboTimeFormatter.formatRelativeTime(lastYear, now, zone))

        // Cross-midnight within 1 hour prefers "x分钟前" over "昨天xx:xx"
        val earlyMidnightNow = ZonedDateTime.of(2026, 12, 8, 0, 15, 0, 0, zone).toInstant().toEpochMilli()
        val crossMidnightPost = ZonedDateTime.of(2026, 12, 7, 23, 55, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("20分钟前", WeiboTimeFormatter.formatRelativeTime(crossMidnightPost, earlyMidnightNow, zone))
    }

    @Test
    fun `strips redundant picture links in comments while keeping genuine web links`() {
        val commentJson = """
            {
              "ok": 1,
              "data": [
                {
                  "idstr": "c_no_struct",
                  "text_raw": "如果链接无法跳转，可以复制截图上的 http://t.cn/AXyqPic",
                  "text": "如果链接无法跳转，可以复制截图上的 <a target=\"_blank\" href=\"https://wx1.sinaimg.cn/large/abc.jpg\"><span class=\"url-icon\"></span>评论配图</a>",
                  "user": { "idstr": "1", "screen_name": "评论者1" },
                  "pic": { "pid": "007picOnly" }
                },
                {
                  "idstr": "c_with_struct",
                  "text_raw": "带url_struct的配图 https://t.cn/AXyqStruct",
                  "text": "带url_struct的配图 <a href=\"https://t.cn/AXyqStruct\">评论配图</a>",
                  "user": { "idstr": "2", "screen_name": "评论者2" },
                  "pic": { "pid": "007structPic" },
                  "url_struct": [
                    {
                      "short_url": "http://t.cn/AXyqStruct",
                      "url_title": "评论配图",
                      "pic_infos": {
                        "007structPic": {
                          "type": "pic",
                          "bmiddle": { "url": "//wx1.sinaimg.cn/orj360/007structPic.jpg" },
                          "largest": { "url": "//wx1.sinaimg.cn/large/007structPic.jpg" }
                        }
                      }
                    }
                  ]
                },
                {
                  "idstr": "c_mixed_link_and_pic",
                  "text_raw": "原文地址 http://t.cn/RealWeb 附截图 http://t.cn/PicOnly",
                  "text": "原文地址 <a href=\"https://example.org/news\">网页链接</a> 附截图 <a href=\"https://wx2.sinaimg.cn/large/mixpic.jpg\">评论配图</a>",
                  "user": { "idstr": "3", "screen_name": "评论者3" },
                  "pic": { "pid": "mixpic" },
                  "url_struct": [
                    {
                      "short_url": "http://t.cn/RealWeb",
                      "ori_url": "https://example.org/news",
                      "url_title": "网页链接"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val page = WeiboJsonParser.parseCommentsPage(Json.parseToJsonElement(commentJson).jsonObject)
        assertEquals(3, page.comments.size)
        assertEquals("如果链接无法跳转，可以复制截图上的", page.comments[0].textPlain)
        assertTrue(page.comments[0].picItem != null)
        assertEquals("带url_struct的配图", page.comments[1].textPlain)
        assertTrue(page.comments[1].picItem != null)
        assertEquals("原文地址 http://t.cn/RealWeb 附截图", page.comments[2].textPlain)
        assertEquals(1, page.comments[2].links.size)
        assertEquals("https://example.org/news", page.comments[2].links.first().originalUrl)
    }

    @Test
    fun `parses inline repost查看图片 links across url_struct pic_infos, pic_ids, and html anchors`() {
        val statusJson = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "r1",
                  "mid": "r1",
                  "text_raw": "这个应该是刘亦菲吧。。 http://t.cn/AXyqView",
                  "text": "这个应该是刘亦菲吧。。 <a data-url=\"http://t.cn/AXyqView\" href=\"https://wx3.sinaimg.cn/large/lyf.jpg\">查看图片</a>",
                  "user": { "idstr": "10", "screen_name": "转发者1" },
                  "url_struct": [
                    {
                      "short_url": "http://t.cn/AXyqView",
                      "url_title": "查看图片",
                      "pic_ids": ["lyf"]
                    }
                  ]
                },
                {
                  "idstr": "r2",
                  "mid": "r2",
                  "text_raw": "纯pic_infos配图 http://t.cn/AXyqInfo",
                  "text": "纯pic_infos配图",
                  "user": { "idstr": "11", "screen_name": "转发者2" },
                  "url_struct": [
                    {
                      "short_url": "http://t.cn/AXyqInfo",
                      "url_title": "查看图片",
                      "pic_infos": {
                        "p22": {
                          "type": "pic",
                          "bmiddle": { "url": "//wx1.sinaimg.cn/orj360/p22.jpg" },
                          "largest": { "url": "//wx1.sinaimg.cn/large/p22.jpg" }
                        }
                      }
                    }
                  ]
                },
                {
                  "idstr": "r3",
                  "mid": "r3",
                  "text": "m站纯HTML转发 <a href=\"https://wx4.sinaimg.cn/large/mhtml.jpg\">查看图片</a>",
                  "user": { "idstr": "12", "screen_name": "转发者3" }
                }
              ]
            }
        """.trimIndent()

        val statuses = WeiboJsonParser.parseTimelinePage(Json.parseToJsonElement(statusJson).jsonObject).statuses
        assertEquals(3, statuses.size)

        val l1 = statuses[0].links.first { it.shortUrl.contains("AXyqView") }
        assertTrue(l1.isImage)
        assertEquals("https://wx1.sinaimg.cn/large/lyf.jpg", l1.imageItem?.originalUrl)

        val l2 = statuses[1].links.first { it.shortUrl.contains("AXyqInfo") }
        assertTrue(l2.isImage)
        assertEquals("https://wx1.sinaimg.cn/large/p22.jpg", l2.imageItem?.originalUrl)

        assertTrue(statuses[2].textPlain.contains("https://wx4.sinaimg.cn/large/mhtml.jpg"))
        val l3 = statuses[2].links.first { it.isImage }
        assertEquals("https://wx4.sinaimg.cn/large/mhtml.jpg", l3.imageItem?.originalUrl)
    }

    @Test
    fun `deduplicates hoisted video page_info on reposts and strips redundant video card links`() {
        // Case 1: Both outer repost AND retweeted_status have video page_info (ajax/statuses/show hoisting)
        val duplicateHoistedJson = """
            {
              "ok": 1,
              "data": {
                "idstr": "rt_dup_1",
                "mid": "rt_dup_1",
                "text_raw": "//@路人甲: 说得好",
                "user": { "idstr": "10", "screen_name": "转发博主" },
                "page_info": {
                  "type": "11",
                  "object_type": "video",
                  "object_id": "v_inner",
                  "page_pic": { "url": "//wx1.sinaimg.cn/orj480/vcover.jpg" },
                  "media_info": {
                    "duration": 73,
                    "mp4_hd_url": "//f.video.weibocdn.com/inner.mp4"
                  }
                },
                "retweeted_status": {
                  "idstr": "orig_1",
                  "mid": "orig_1",
                  "text_raw": "房租5000也不愿意买房 #话题# http://t.cn/VidShort 更多看 http://t.cn/WebKeep",
                  "text": "房租5000也不愿意买房 <a href=\"#\">#话题#</a> <a href=\"https://video.weibo.com/show?fid=v_inner\">原博主的微博视频</a> 更多看 <a href=\"https://example.org/article\">网页链接</a>",
                  "user": { "idstr": "20", "screen_name": "原博主" },
                  "url_struct": [
                    {
                      "short_url": "http://t.cn/VidShort",
                      "url_title": "原博主的微博视频",
                      "object_type": "video",
                      "ori_url": "https://video.weibo.com/show?fid=v_inner"
                    },
                    {
                      "short_url": "http://t.cn/WebKeep",
                      "url_title": "网页链接",
                      "ori_url": "https://example.org/article"
                    }
                  ],
                  "page_info": {
                    "type": "11",
                    "object_type": "video",
                    "object_id": "v_inner",
                    "page_pic": { "url": "//wx1.sinaimg.cn/orj480/vcover.jpg" },
                    "media_info": {
                      "duration": 73,
                      "mp4_hd_url": "//f.video.weibocdn.com/inner.mp4"
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val parsedDup = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(duplicateHoistedJson).jsonObject)!!
        assertTrue(parsedDup.mediaItems.isEmpty())
        val inner = parsedDup.retweetedStatus!!
        assertEquals(1, inner.mediaItems.size)
        assertEquals(WeiboMediaType.VIDEO, inner.mediaItems.first().type)
        assertEquals("房租5000也不愿意买房 #话题# 更多看 http://t.cn/WebKeep", inner.textPlain)
        assertEquals(1, inner.links.size)
        assertEquals("https://example.org/article", inner.links.first().originalUrl)

        // Case 2: ajax/statuses/show hoists video page_info to outer repost and omits it inside retweeted_status
        val hoistedOnlyOnOuterJson = """
            {
              "ok": 1,
              "data": {
                "idstr": "rt_hoist_2",
                "mid": "rt_hoist_2",
                "text_raw": "转发这条视频",
                "user": { "idstr": "11", "screen_name": "转发者2" },
                "page_info": {
                  "type": "11",
                  "object_type": "video",
                  "object_id": "v_hoisted",
                  "page_pic": { "url": "//wx1.sinaimg.cn/orj480/v2.jpg" },
                  "media_info": {
                    "duration": 45,
                    "mp4_720p_mp4": "//f.video.weibocdn.com/v2.mp4"
                  }
                },
                "retweeted_status": {
                  "idstr": "orig_2",
                  "mid": "orig_2",
                  "text_raw": "无url_struct的视频文案 http://t.cn/V2Link",
                  "text": "无url_struct的视频文案 <a href=\"https://video.weibo.com/show?fid=v_hoisted\">原作者的微博视频</a>",
                  "user": { "idstr": "21", "screen_name": "原作者2" }
                }
              }
            }
        """.trimIndent()
        val parsedHoist = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(hoistedOnlyOnOuterJson).jsonObject)!!
        assertTrue(parsedHoist.mediaItems.isEmpty())
        val inner2 = parsedHoist.retweetedStatus!!
        assertEquals(1, inner2.mediaItems.size)
        assertEquals("https://f.video.weibocdn.com/v2.mp4", inner2.mediaItems.first().videoUrl)
        assertEquals("无url_struct的视频文案", inner2.textPlain)

        // Case 3: Original standalone video post without url_struct strips video short link while keeping video media
        val standaloneVideoJson = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "orig_vid_3",
                  "mid": "orig_vid_3",
                  "text_raw": "独立视频正文 http://t.cn/StandaloneVid",
                  "text": "独立视频正文 <a href=\"https://video.weibo.com/show?fid=v3\">独立作者的微博视频</a>",
                  "user": { "idstr": "30", "screen_name": "独立作者" },
                  "page_info": {
                    "type": "video",
                    "object_id": "v3",
                    "page_pic": "//wx1.sinaimg.cn/orj480/v3.jpg",
                    "media_info": { "stream_url": "//f.video.weibocdn.com/v3.mp4" }
                  }
                }
              ]
            }
        """.trimIndent()
        val standalone = WeiboJsonParser.parseTimelinePage(Json.parseToJsonElement(standaloneVideoJson).jsonObject).statuses.first()
        assertEquals(1, standalone.mediaItems.size)
        assertEquals("独立视频正文", standalone.textPlain)
    }

    @Test
    fun `parses repost url_struct multi-image attachments and keeps all photos for inline link`() {
        val repostMultiPicJson = """
            {
              "ok": 1,
              "data": {
                "idstr": "5375273743682569",
                "mid": "5375273743682569",
                "text_raw": "转发看两张图 http://t.cn/AXTwoPics",
                "user": { "idstr": "5357699078", "screen_name": "测试博主" },
                "url_struct": [
                  {
                    "short_url": "http://t.cn/AXTwoPics",
                    "url_title": "查看图片",
                    "pic_ids": ["picA", "picB"],
                    "pic_infos": {
                      "picA": {
                        "type": "pic",
                        "bmiddle": { "url": "//wx1.sinaimg.cn/orj360/picA.jpg" },
                        "largest": { "url": "//wx1.sinaimg.cn/large/picA.jpg" }
                      },
                      "picB": {
                        "type": "pic",
                        "bmiddle": { "url": "//wx2.sinaimg.cn/orj360/picB.jpg" },
                        "largest": { "url": "//wx2.sinaimg.cn/large/picB.jpg" }
                      }
                    }
                  }
                ],
                "retweeted_status": {
                  "idstr": "orig_999",
                  "mid": "orig_999",
                  "text_raw": "原微博内容",
                  "user": { "idstr": "100", "screen_name": "原作者" }
                }
              }
            }
        """.trimIndent()

        val parsed = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(repostMultiPicJson).jsonObject)!!
        val link = parsed.links.first { it.isImage }
        assertEquals(2, link.resolvedImageItems.size)
        assertEquals("picA", link.resolvedImageItems[0].id)
        assertEquals("picB", link.resolvedImageItems[1].id)
        assertEquals("https://wx1.sinaimg.cn/large/picA.jpg", link.resolvedImageItems[0].originalUrl)
        assertEquals("https://wx2.sinaimg.cn/large/picB.jpg", link.resolvedImageItems[1].originalUrl)
        assertTrue(parsed.mediaItems.isEmpty())

        val repostOuterPicsJson = """
            {
              "ok": 1,
              "data": {
                "idstr": "rp_outer_2",
                "mid": "rp_outer_2",
                "text_raw": "外层带图转发 http://t.cn/AXOuterTwo",
                "user": { "idstr": "5357699078", "screen_name": "测试博主" },
                "pic_ids": ["o1", "o2"],
                "pic_infos": {
                  "o1": { "bmiddle": { "url": "//wx1.sinaimg.cn/orj360/o1.jpg" }, "largest": { "url": "//wx1.sinaimg.cn/large/o1.jpg" } },
                  "o2": { "bmiddle": { "url": "//wx1.sinaimg.cn/orj360/o2.jpg" }, "largest": { "url": "//wx1.sinaimg.cn/large/o2.jpg" } }
                },
                "url_struct": [
                  {
                    "short_url": "http://t.cn/AXOuterTwo",
                    "url_title": "查看图片",
                    "pic_ids": ["o1", "o2"]
                  }
                ],
                "retweeted_status": {
                  "idstr": "orig_888",
                  "mid": "orig_888",
                  "text_raw": "原微博",
                  "user": { "idstr": "101", "screen_name": "原作者2" }
                }
              }
            }
        """.trimIndent()
        val parsedOuter = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(repostOuterPicsJson).jsonObject)!!
        val outerLink = parsedOuter.links.first { it.isImage }
        assertEquals(2, outerLink.resolvedImageItems.size)
        assertEquals("o1", outerLink.resolvedImageItems[0].id)
        assertEquals("o2", outerLink.resolvedImageItems[1].id)
        assertTrue(parsedOuter.mediaItems.isEmpty())
    }

    @Test
    fun `parses multi-video mix_media_info covers and replaces matching pics cover with page_info video`() {
        val mixMultiVideoJson = """
            {
              "ok": 1,
              "data": {
                "idstr": "mv_1",
                "mid": "mv_1",
                "text_raw": "多视频混排",
                "user": { "idstr": "1", "screen_name": "摄影师" },
                "mix_media_info": {
                  "items": [
                    {
                      "type": "video",
                      "id": "v1",
                      "data": {
                        "object_id": "1034:111",
                        "page_pic": "//wx1.sinaimg.cn/orj480/cover1.jpg",
                        "media_info": { "stream_url": "//f.video.weibocdn.com/v1.mp4", "duration": 12 }
                      }
                    },
                    {
                      "type": "video",
                      "id": "v2",
                      "data": {
                        "object_id": "1034:222",
                        "pic_info": {
                          "pic_middle": { "url": "//wx2.sinaimg.cn/orj480/cover2.jpg", "width": 720, "height": 1280 }
                        },
                        "media_info": { "stream_url": "//f.video.weibocdn.com/v2.mp4", "duration": 25 }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val mixStatus = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(mixMultiVideoJson).jsonObject)!!
        assertEquals(2, mixStatus.mediaItems.size)
        assertEquals(WeiboMediaType.VIDEO, mixStatus.mediaItems[0].type)
        assertEquals(WeiboMediaType.VIDEO, mixStatus.mediaItems[1].type)
        assertEquals("https://wx1.sinaimg.cn/orj480/cover1.jpg", mixStatus.mediaItems[0].thumbnailUrl)
        assertEquals("https://wx2.sinaimg.cn/orj480/cover2.jpg", mixStatus.mediaItems[1].thumbnailUrl)
        assertEquals(720, mixStatus.mediaItems[1].width)
        assertEquals(1280, mixStatus.mediaItems[1].height)

        val picsWithPageVideoJson = """
            {
              "ok": 1,
              "data": {
                "idstr": "mv_2",
                "mid": "mv_2",
                "text_raw": "m站pics加page_info匹配封面去重",
                "user": { "idstr": "2", "screen_name": "拍客" },
                "pics": [
                  {
                    "pid": "samecover",
                    "url": "https://wx1.sinaimg.cn/orj360/samecover.jpg",
                    "large": { "url": "https://wx1.sinaimg.cn/large/samecover.jpg" }
                  }
                ],
                "page_info": {
                  "type": "video",
                  "object_id": "1034:333",
                  "page_pic": { "pid": "samecover", "url": "//wx1.sinaimg.cn/orj480/samecover.jpg" },
                  "media_info": { "stream_url": "//f.video.weibocdn.com/v3.mp4" }
                }
              }
            }
        """.trimIndent()
        val dedupedStatus = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(picsWithPageVideoJson).jsonObject)!!
        assertEquals(1, dedupedStatus.mediaItems.size)
        assertEquals(WeiboMediaType.VIDEO, dedupedStatus.mediaItems[0].type)
        assertEquals("https://wx1.sinaimg.cn/orj480/samecover.jpg", dedupedStatus.mediaItems[0].thumbnailUrl)
    }

    @Test
    fun `pic_infos prefers largest and mw2000 over orj960 large bucket`() {
        val jsonText = """
            {
              "ok": 1,
              "data": {
                "idstr": "pic_orig_1",
                "mid": "pic_orig_1",
                "text_raw": "原图档位优先级测试",
                "user": { "idstr": "1", "screen_name": "摄影师" },
                "pic_ids": ["p100"],
                "pic_infos": {
                  "p100": {
                    "bmiddle": { "url": "//wx1.sinaimg.cn/orj360/p100.jpg" },
                    "large": { "url": "//wx1.sinaimg.cn/orj960/p100.jpg" },
                    "mw2000": { "url": "//wx1.sinaimg.cn/mw2000/p100.jpg" },
                    "largest": { "url": "//wx1.sinaimg.cn/large/p100.jpg" }
                  }
                }
              }
            }
        """.trimIndent()

        val status = WeiboJsonParser.parseStatusDetail(Json.parseToJsonElement(jsonText).jsonObject)!!
        val media = status.mediaItems.first()
        assertEquals("https://wx1.sinaimg.cn/mw2000/p100.jpg", media.largeUrl)
        assertEquals("https://wx1.sinaimg.cn/large/p100.jpg", media.originalUrl)
    }

    @Test
    fun `parseTimelinePage filters user activity posts while preserving normal posts and cursor`() {
        val jsonText = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "1001",
                  "mid": "1001",
                  "text_raw": "好友A赞过的微博正文",
                  "title": { "text": "好友A 赞过的微博" },
                  "user": { "idstr": "1", "screen_name": "原博主" }
                },
                {
                  "idstr": "1002",
                  "mid": "1002",
                  "text_raw": "普通原创微博，正文里提到了赞了这两个字",
                  "title": { "text": "已编辑" },
                  "edit_count": 1,
                  "user": { "idstr": "2", "screen_name": "博主B" }
                },
                {
                  "idstr": "1003",
                  "mid": "1003",
                  "text_raw": "置顶微博内容",
                  "title": { "text": "置顶" },
                  "mblogtype": 2,
                  "user": { "idstr": "3", "screen_name": "博主C" }
                },
                {
                  "idstr": "1004",
                  "mid": "1004",
                  "text_raw": "被评论的微博",
                  "status_title": { "text": "好友B 评论了这条微博" },
                  "user": { "idstr": "4", "screen_name": "博主D" }
                },
                {
                  "idstr": "1005",
                  "mid": "1005",
                  "text_raw": "新关注推荐",
                  "title": { "text": "好友C 关注了 博主E" },
                  "user": { "idstr": "5", "screen_name": "博主E" }
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(jsonText).jsonObject
        val filteredPage = WeiboJsonParser.parseTimelinePage(root, excludeUserActivity = true)
        assertEquals(listOf("1002", "1003"), filteredPage.statuses.map { it.mid })
        assertEquals("1005", filteredPage.nextMaxId)
        assertTrue(filteredPage.hasMore)

        val unfilteredPage = WeiboJsonParser.parseTimelinePage(root, excludeUserActivity = false)
        assertEquals(5, unfilteredPage.statuses.size)
    }

    @Test
    fun `parseTimelinePage filters promoted ads and recommendation cards while preserving cursor`() {
        val jsonText = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "2001",
                  "mid": "2001",
                  "text_raw": "带promotion字段的广告",
                  "promotion": { "type": "ad" },
                  "user": { "idstr": "1", "screen_name": "广告主A" }
                },
                {
                  "idstr": "2002",
                  "mid": "2002",
                  "text_raw": "带promotion_info的推荐",
                  "promotion_info": { "display_text": "推荐内容" },
                  "user": { "idstr": "2", "screen_name": "广告主B" }
                },
                {
                  "idstr": "2003",
                  "mid": "2003",
                  "text_raw": "ad_state大于0",
                  "ad_state": 1,
                  "user": { "idstr": "3", "screen_name": "广告主C" }
                },
                {
                  "idstr": "2004",
                  "mid": "2004",
                  "text_raw": "isAd为true",
                  "isAd": true,
                  "user": { "idstr": "4", "screen_name": "广告主D" }
                },
                {
                  "idstr": "2005",
                  "mid": "2005",
                  "text_raw": "is_ad为1",
                  "is_ad": 1,
                  "user": { "idstr": "5", "screen_name": "广告主E" }
                },
                {
                  "idstr": "2006",
                  "mid": "2006",
                  "text_raw": "readtimetype广告",
                  "readtimetype": "adMblog",
                  "user": { "idstr": "6", "screen_name": "广告主F" }
                },
                {
                  "idstr": "2007",
                  "mid": "2007",
                  "text_raw": "mblogtype等于1",
                  "mblogtype": 1,
                  "user": { "idstr": "7", "screen_name": "广告主G" }
                },
                {
                  "idstr": "2008",
                  "mid": "2008",
                  "text_raw": "mark包含广告标记",
                  "mark": "1_mark_ad_123",
                  "user": { "idstr": "8", "screen_name": "广告主H" }
                },
                {
                  "idstr": "2009",
                  "mid": "2009",
                  "text_raw": "标题热门内容",
                  "title": { "text": "热门内容" },
                  "user": { "idstr": "9", "screen_name": "推荐号" }
                },
                {
                  "idstr": "2010",
                  "mid": "2010",
                  "text_raw": "标题广告",
                  "title": { "text": "广告" },
                  "user": { "idstr": "10", "screen_name": "广告主I" }
                },
                {
                  "idstr": "2011",
                  "mid": "2011",
                  "text_raw": "标题推荐",
                  "title": { "text": "推荐" },
                  "user": { "idstr": "11", "screen_name": "推荐号B" }
                },
                {
                  "idstr": "2012",
                  "mid": "2012",
                  "text_raw": "普通微博",
                  "mblogtype": 0,
                  "user": { "idstr": "12", "screen_name": "好友A" }
                },
                {
                  "idstr": "2013",
                  "mid": "2013",
                  "text_raw": "置顶微博",
                  "mblogtype": 2,
                  "title": { "text": "置顶" },
                  "user": { "idstr": "13", "screen_name": "好友B" }
                },
                {
                  "idstr": "2014",
                  "mid": "2014",
                  "text_raw": "已编辑微博",
                  "title": { "text": "已编辑" },
                  "edit_count": 1,
                  "user": { "idstr": "14", "screen_name": "好友C" }
                },
                {
                  "idstr": "2015",
                  "mid": "2015",
                  "text_raw": "is_ad为true",
                  "is_ad": true,
                  "user": { "idstr": "15", "screen_name": "广告主J" }
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(jsonText).jsonObject
        val filteredPage = WeiboJsonParser.parseTimelinePage(root, excludePromotedOrAd = true)
        assertEquals(listOf("2012", "2013", "2014"), filteredPage.statuses.map { it.mid })
        assertEquals("2015", filteredPage.nextMaxId)
        assertTrue(filteredPage.hasMore)

        val unfilteredPage = WeiboJsonParser.parseTimelinePage(root, excludePromotedOrAd = false)
        assertEquals(15, unfilteredPage.statuses.size)
    }

    @Test
    fun `parseTimelinePage filters unfollowed authors except self null and reposts`() {
        val jsonText = """
            {
              "ok": 1,
              "statuses": [
                {
                  "idstr": "3001",
                  "mid": "3001",
                  "text_raw": "未关注的陌生人微博",
                  "user": { "idstr": "101", "screen_name": "陌生人", "following": false }
                },
                {
                  "idstr": "3002",
                  "mid": "3002",
                  "text_raw": "已关注好友微博",
                  "user": { "idstr": "102", "screen_name": "好友", "following": true }
                },
                {
                  "idstr": "3003",
                  "mid": "3003",
                  "text_raw": "自己发的微博",
                  "user": { "idstr": "999", "screen_name": "我自己", "following": false }
                },
                {
                  "idstr": "3004",
                  "mid": "3004",
                  "text_raw": "缺少following字段的微博",
                  "user": { "idstr": "104", "screen_name": "未知关注态" }
                },
                {
                  "idstr": "3005",
                  "mid": "3005",
                  "text_raw": "好友转发了未关注人的微博",
                  "user": { "idstr": "105", "screen_name": "转发好友", "following": true },
                  "retweeted_status": {
                    "idstr": "3006",
                    "mid": "3006",
                    "text_raw": "原微博内容",
                    "user": { "idstr": "106", "screen_name": "原博主", "following": false }
                  }
                }
              ]
            }
        """.trimIndent()

        val root = Json.parseToJsonElement(jsonText).jsonObject
        val filteredPage = WeiboJsonParser.parseTimelinePage(root, excludeUnfollowedForUid = "999")
        assertEquals(listOf("3002", "3003", "3004", "3005"), filteredPage.statuses.map { it.mid })
        assertEquals("3005", filteredPage.nextMaxId)
        assertTrue(filteredPage.hasMore)

        val unfilteredPage = WeiboJsonParser.parseTimelinePage(root, excludeUnfollowedForUid = null)
        assertEquals(5, unfilteredPage.statuses.size)
    }
}
