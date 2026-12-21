package com.folio.feature.media

import com.folio.core.network.VideoSubtitleTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalSubtitleLoaderTest {

    @Test
    fun `parseSubtitleContent supports WebVTT and SRT cues`() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:03.500
            第一行<i>字幕</i>

            00:05.200 --> 00:08.000
            第二行字幕
        """.trimIndent()
        val vttCues = ExternalSubtitleLoader.parseSubtitleContent(vtt)
        assertEquals(2, vttCues.size)
        assertEquals(1000L, vttCues[0].startMs)
        assertEquals(3500L, vttCues[0].endMs)
        assertEquals("第一行字幕", vttCues[0].text)
        assertEquals("第一行字幕", ExternalSubtitleLoader.activeSubtitleText(vttCues, 2000L))
        assertNull(ExternalSubtitleLoader.activeSubtitleText(vttCues, 4500L))
        assertEquals("第二行字幕", ExternalSubtitleLoader.activeSubtitleText(vttCues, 6000L))

        val srt = """
            1
            00:00:10,250 --> 00:00:12,500
            Hello Weibo
        """.trimIndent()
        val srtCues = ExternalSubtitleLoader.parseSubtitleContent(srt)
        assertEquals(1, srtCues.size)
        assertEquals(10250L, srtCues[0].startMs)
        assertEquals("Hello Weibo", srtCues[0].text)
    }

    @Test
    fun `parseSubtitleContent supports JSON and ASS subtitle tracks`() {
        val jsonSub = """
            {
              "body": [
                { "from": 1.5, "to": 4.2, "content": "JSON 第一句" },
                { "from": 5.0, "to": 7.5, "content": "JSON 第二句" }
              ]
            }
        """.trimIndent()
        val jsonCues = ExternalSubtitleLoader.parseSubtitleContent(jsonSub)
        assertEquals(2, jsonCues.size)
        assertEquals("JSON 第一句", ExternalSubtitleLoader.activeSubtitleText(jsonCues, 2000L))

        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:02.10,0:00:05.50,Default,,0,0,0,,{\fs20}ASS 字幕\N第二行
        """.trimIndent()
        val assCues = ExternalSubtitleLoader.parseSubtitleContent(ass)
        assertEquals(1, assCues.size)
        assertEquals(2100L, assCues[0].startMs)
        assertEquals("ASS 字幕\n第二行", assCues[0].text)
    }

    @Test
    fun `resolveActiveSubtitleTrack keeps user language choice across list updates and honors off state`() {
        val zh = VideoSubtitleTrack("中文字幕", "zh", "https://f.video.weibocdn.com/zh.vtt?Expires=1")
        val en = VideoSubtitleTrack("英文字幕", "en", "https://f.video.weibocdn.com/en.vtt?Expires=1")
        val ja = VideoSubtitleTrack("日文字幕", "ja", "https://f.video.weibocdn.com/ja.vtt?Expires=1")

        // Default picks first track
        assertEquals(zh, resolveActiveSubtitleTrack(listOf(zh, en), selectedKey = null, disabledByUser = false))

        // After user picks Japanese and async refresh prepends Chinese + refreshes ssig, Japanese stays selected
        val refreshedJa = ja.copy(url = "https://f.video.weibocdn.com/ja.vtt?Expires=999&ssig=new")
        assertEquals(
            refreshedJa,
            resolveActiveSubtitleTrack(
                tracks = listOf(zh, en, refreshedJa),
                selectedKey = canonicalSubtitleKey(ja.url),
                disabledByUser = false,
            ),
        )

        // When user explicitly turned off subtitles, returns null even when tracks exist
        assertNull(resolveActiveSubtitleTrack(listOf(zh, en), selectedKey = null, disabledByUser = true))

        // When list is empty, returns null
        assertNull(resolveActiveSubtitleTrack(emptyList(), selectedKey = null, disabledByUser = false))
    }

    @Test
    fun `detectSubtitleLanguage corrects mislabeled English, Chinese, bilingual, Japanese, and Korean cues`() {
        val enCues = listOf(
            SubtitleCue(0L, 2000L, "Hello everyone, welcome back to the channel."),
            SubtitleCue(2000L, 4500L, "Today we are testing the new camera system."),
            SubtitleCue(4500L, 7000L, "The low light performance is really impressive."),
        )
        // Weibo mistakenly labeled English track as zh / 中文字幕
        assertEquals("en" to "英文字幕", ExternalSubtitleLoader.detectSubtitleLanguage(enCues, "zh", "中文字幕"))

        // Explicit French metadata is preserved for pure Latin cues
        assertEquals("fr" to "法文字幕", ExternalSubtitleLoader.detectSubtitleLanguage(enCues, "fr", "法文字幕"))

        val zhCues = listOf(
            SubtitleCue(0L, 2000L, "大家好，欢迎回到我的频道。"),
            SubtitleCue(2000L, 4500L, "今天我们来看看新款手机的拍照表现。"),
            SubtitleCue(4500L, 7000L, "夜景画质真的提升非常明显。"),
        )
        // Weibo mistakenly labeled Chinese-only track as zh-en / 中英双语
        assertEquals("zh" to "中文字幕", ExternalSubtitleLoader.detectSubtitleLanguage(zhCues, "zh-en", "中英双语"))

        // Chinese with inline English product terms remains Chinese
        val zhWithTerms = listOf(
            SubtitleCue(0L, 2500L, "今天测评新款 iPhone Pro 和 AI 功能"),
            SubtitleCue(2500L, 5000L, "这个 USB-C 接口支持更快的传输速度"),
            SubtitleCue(5000L, 7500L, "整体续航表现非常不错"),
        )
        assertEquals("zh" to "中文字幕", ExternalSubtitleLoader.detectSubtitleLanguage(zhWithTerms, "zh-en", "中英双语"))

        // True Chinese + English bilingual multi-line cues
        val zhEnBilingual = listOf(
            SubtitleCue(0L, 2500L, "大家好，欢迎回来。\nHello everyone, welcome back."),
            SubtitleCue(2500L, 5000L, "今天我们测评新相机。\nToday we test the new camera."),
            SubtitleCue(5000L, 7500L, "夜景表现非常出色。\nNight performance is really great."),
        )
        assertEquals("zh-en" to "中英双语", ExternalSubtitleLoader.detectSubtitleLanguage(zhEnBilingual, "zh", "中文字幕"))

        // Pure Japanese cues
        val jaCues = listOf(
            SubtitleCue(0L, 2500L, "みなさんこんにちは、今日もよろしくお願いします。"),
            SubtitleCue(2500L, 5000L, "今日は新しいカメラをレビューします。"),
        )
        assertEquals("ja" to "日文字幕", ExternalSubtitleLoader.detectSubtitleLanguage(jaCues, "zh", "中文字幕"))

        // Chinese + Japanese bilingual cues
        val zhJaBilingual = listOf(
            SubtitleCue(0L, 2500L, "大家好，请多关照。\nみなさんこんにちは、よろしくお願いします。"),
            SubtitleCue(2500L, 5000L, "今天评测新相机。\n今日は新しいカメラをレビューします。"),
        )
        assertEquals("zh-ja" to "中日双语", ExternalSubtitleLoader.detectSubtitleLanguage(zhJaBilingual, "zh", "中文字幕"))

        // Pure Korean cues
        val koCues = listOf(
            SubtitleCue(0L, 2500L, "안녕하세요 여러분 오늘도 반갑습니다."),
            SubtitleCue(2500L, 5000L, "오늘은 새로운 카메라를 리뷰합니다."),
        )
        assertEquals("ko" to "韩文字幕", ExternalSubtitleLoader.detectSubtitleLanguage(koCues, "zh", "中文字幕"))

        // Chinese + Korean bilingual cues
        val zhKoBilingual = listOf(
            SubtitleCue(0L, 2500L, "大家好，很高兴见到大家。\n안녕하세요 여러분 반갑습니다."),
            SubtitleCue(2500L, 5000L, "今天评测新相机。\n오늘은 새로운 카메라를 리뷰합니다."),
        )
        assertEquals("zh-ko" to "中韩双语", ExternalSubtitleLoader.detectSubtitleLanguage(zhKoBilingual, "zh", "中文字幕"))

        // Empty cues keep original metadata
        assertEquals("zh-en" to "中英双语", ExternalSubtitleLoader.detectSubtitleLanguage(emptyList(), "zh-en", "中英双语"))
    }

    @Test
    fun `resolveVerifiedSubtitleTracks relabels, reorders true Chinese first, and disambiguates duplicates`() {
        val mislabeledEn = VideoSubtitleTrack("中文字幕", "zh", "https://f.video.weibocdn.com/track_a.vtt?Expires=1")
        val mislabeledZh = VideoSubtitleTrack("中英双语", "zh-en", "https://f.video.weibocdn.com/track_b.vtt?Expires=1")
        val extraZh = VideoSubtitleTrack("外挂字幕", "", "https://f.video.weibocdn.com/track_c.vtt?Expires=1")

        val cuesByKey = mapOf(
            canonicalSubtitleKey(mislabeledEn.url) to listOf(
                SubtitleCue(0L, 2000L, "This track is actually English subtitles."),
                SubtitleCue(2000L, 4000L, "Weibo labeled it incorrectly."),
            ),
            canonicalSubtitleKey(mislabeledZh.url) to listOf(
                SubtitleCue(0L, 2000L, "这条字幕实际上是纯中文内容。"),
                SubtitleCue(2000L, 4000L, "应该排在第一位默认显示。"),
            ),
            canonicalSubtitleKey(extraZh.url) to listOf(
                SubtitleCue(0L, 2000L, "这是第二条纯中文字幕轨。"),
                SubtitleCue(2000L, 4000L, "需要自动消歧义编号。"),
            ),
        )

        val verified = resolveVerifiedSubtitleTracks(listOf(mislabeledEn, mislabeledZh, extraZh), cuesByKey)
        assertEquals(listOf("中文字幕", "中文字幕 (2)", "英文字幕"), verified.map { it.label })
        assertEquals(listOf("zh", "zh", "en"), verified.map { it.language })
        assertEquals(mislabeledZh.url, verified[0].url)
        assertEquals(extraZh.url, verified[1].url)
        assertEquals(mislabeledEn.url, verified[2].url)
    }
}
