package com.folio.feature.timeline

import com.folio.feature.timeline.detail.BigBangTokenizer
import com.folio.feature.timeline.detail.DiffOp
import com.folio.feature.timeline.detail.EditHistoryDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BigBangAndDiffTest {

    @Test
    fun `big bang tokenizer preserves mentions, topics, urls, and segments Chinese clauses`() {
        val text = "分享 @Antigravity 的 #Android16# 实测，访问 https://developer.android.com 了解 16KB 适配！"
        val tokens = BigBangTokenizer.tokenize(text)

        assertTrue(tokens.contains("@Antigravity"))
        assertTrue(tokens.contains("#Android16#"))
        assertTrue(tokens.contains("https://developer.android.com"))
        assertTrue(tokens.contains("16KB"))
        assertTrue(tokens.isNotEmpty())

        val chars = BigBangTokenizer.splitToSingleChars("你好 S")
        assertEquals(listOf("你", "好", "S"), chars)
    }

    @Test
    fun `edit history diff marks added and removed segments accurately`() {
        val oldText = "今天天气真好，我们去公园散步"
        val newText = "今天天气真不错，我们去西湖公园散步吧"
        val segments = EditHistoryDiff.computeSegments(oldText, newText)

        assertTrue(segments.any { it.op == DiffOp.UNCHANGED && it.text.contains("今天天气真") })
        assertTrue(segments.any { it.op == DiffOp.REMOVED && it.text.contains("好") })
        assertTrue(segments.any { it.op == DiffOp.ADDED && it.text.contains("不错") })
        assertTrue(segments.any { it.op == DiffOp.ADDED && it.text.contains("西湖") })
        assertTrue(segments.any { it.op == DiffOp.ADDED && it.text.contains("吧") })
    }
}
