package com.folio.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboEmojiRegistryTest {

    @Test
    fun `registerFromHtml supports unquoted alt, single-quoted alt, title fallback, and data-src`() {
        val before = WeiboEmojiRegistry.revision.value

        WeiboEmojiRegistry.registerFromHtml(
            """<img alt=[测试手指比心_u1] src="//face.t.sinajs.cn/test/heart_u1.png" />""",
        )
        assertEquals(
            "https://face.t.sinajs.cn/test/heart_u1.png",
            WeiboEmojiRegistry.resolve("[测试手指比心_u1]"),
        )
        val afterFirst = WeiboEmojiRegistry.revision.value
        assertTrue(afterFirst > before)

        // Duplicate identical registration must NOT increment revision
        WeiboEmojiRegistry.registerFromHtml(
            """<img alt="[测试手指比心_u1]" src="https://face.t.sinajs.cn/test/heart_u1.png" />""",
        )
        assertEquals(afterFirst, WeiboEmojiRegistry.revision.value)

        // Single-quoted alt + data-src
        WeiboEmojiRegistry.registerFromHtml(
            """<img alt='[测试单引_u2]' data-src='//face.t.sinajs.cn/test/sq_u2.png' />""",
        )
        assertEquals(
            "https://face.t.sinajs.cn/test/sq_u2.png",
            WeiboEmojiRegistry.resolve("[测试单引_u2]"),
        )

        // Title fallback when alt is absent
        WeiboEmojiRegistry.registerFromHtml(
            """<img title="[测试标题_u3]" src="https://face.t.sinajs.cn/test/title_u3.png" />""",
        )
        assertEquals(
            "https://face.t.sinajs.cn/test/title_u3.png",
            WeiboEmojiRegistry.resolve("[测试标题_u3]"),
        )
        assertTrue(WeiboEmojiRegistry.revision.value > afterFirst)
    }

    @Test
    fun `cleanHtmlText preserves bracketed emoji from unquoted img tag and registers url`() {
        val html = """今天真开心<img alt=[测试无引号_u4] src="//face.t.sinajs.cn/test/uq_u4.png" />！"""
        val cleaned = WeiboJsonParser.cleanHtmlText(html)
        assertEquals("今天真开心[测试无引号_u4]！", cleaned)
        assertEquals(
            "https://face.t.sinajs.cn/test/uq_u4.png",
            WeiboEmojiRegistry.resolve("[测试无引号_u4]"),
        )
    }
}
