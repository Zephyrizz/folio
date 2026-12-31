package com.folio.core.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WeiboRichTextCacheTest {

    @Test
    fun cacheHitSkipsRepeatedParsingAndReusesStructure() {
        val cache = BoundedRichTextCache(maxSize = 8)
        var emojiLookupCalls = 0
        val resolver: (String) -> String? = { token ->
            emojiLookupCalls += 1
            if (token == "[doge]") "https://example.com/doge.png" else null
        }

        val first = parseWeiboRichTextData(
            text = "你好 @Folio [doge] #Compose#",
            highlightColorArgb = Color.Blue.value.toLong(),
            enableMentions = true,
            enableTopics = true,
            emojiResolver = resolver,
            cache = cache,
        )
        val second = parseWeiboRichTextData(
            text = "你好 @Folio [doge] #Compose#",
            highlightColorArgb = Color.Blue.value.toLong(),
            enableMentions = true,
            enableTopics = true,
            emojiResolver = resolver,
            cache = cache,
        )

        assertSame(first, second)
        assertEquals(1, emojiLookupCalls)
        assertEquals(1, cache.size())
        assertTrue(first.hasInteractive)
        assertEquals("https://example.com/doge.png", first.emojiTokens["emoji_[doge]"])
    }

    @Test
    fun cacheKeyIsolatesMentionAndTopicFlagsAndEmojiRevision() {
        val cache = BoundedRichTextCache(maxSize = 8)
        val resolver: (String) -> String? = { null }

        val nonInteractive = parseWeiboRichTextData(
            text = "看看 @User #Topic#",
            highlightColorArgb = Color.Blue.value.toLong(),
            enableMentions = false,
            enableTopics = false,
            emojiResolver = resolver,
            cache = cache,
        )
        val interactive = parseWeiboRichTextData(
            text = "看看 @User #Topic#",
            highlightColorArgb = Color.Blue.value.toLong(),
            enableMentions = true,
            enableTopics = true,
            emojiResolver = resolver,
            cache = cache,
        )
        val bumpedRevision = parseWeiboRichTextData(
            text = "看看 @User #Topic#",
            highlightColorArgb = Color.Blue.value.toLong(),
            emojiRevision = 2,
            enableMentions = true,
            enableTopics = true,
            emojiResolver = resolver,
            cache = cache,
        )

        assertFalse(nonInteractive.hasInteractive)
        assertTrue(interactive.hasInteractive)
        assertEquals(3, cache.size())
        assertTrue(bumpedRevision !== interactive)
    }

    @Test
    fun boundedCacheEvictsOldestEntries() {
        val cache = BoundedRichTextCache(maxSize = 2)
        repeat(3) { idx ->
            parseWeiboRichTextData(
                text = "item_$idx",
                highlightColorArgb = Color.Black.value.toLong(),
                emojiResolver = { null },
                cache = cache,
            )
        }
        assertEquals(2, cache.size())
    }
}
