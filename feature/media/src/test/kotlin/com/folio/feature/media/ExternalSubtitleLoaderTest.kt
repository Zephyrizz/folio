package com.folio.feature.media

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
}
