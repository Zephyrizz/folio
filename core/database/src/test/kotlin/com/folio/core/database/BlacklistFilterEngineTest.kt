package com.folio.core.database

import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import org.junit.Assert.assertEquals
import org.junit.Test

class BlacklistFilterEngineTest {

    private fun status(
        mid: String,
        uid: String = "100",
        name: String = "NormalUser",
        text: String = "今天天气不错",
        source: String = "iPhone",
        retweet: WeiboStatus? = null,
    ) = WeiboStatus(
        id = mid,
        mid = mid,
        user = WeiboUser(uid = uid, screenName = name),
        textPlain = text,
        source = source,
        retweetedStatus = retweet,
    )

    @Test
    fun `filters keyword, user, source, and matching retweet locally`() {
        val items = listOf(
            status(mid = "1", text = "包含广告推广文案"),
            status(mid = "2", uid = "888", name = "BadUser", text = "正常内容"),
            status(mid = "3", source = "营销号客户端", text = "正常内容"),
            status(
                mid = "4",
                text = "转发一下",
                retweet = status(mid = "40", text = "原博里有剧透关键词"),
            ),
            status(mid = "5", text = "干净的原创微博"),
        )

        val rules = listOf(
            BlacklistRuleEntity(id = 1, ruleType = BlacklistRuleType.KEYWORD.name, pattern = "广告推广"),
            BlacklistRuleEntity(id = 2, ruleType = BlacklistRuleType.USER.name, pattern = "888"),
            BlacklistRuleEntity(id = 3, ruleType = BlacklistRuleType.SOURCE.name, pattern = "营销号"),
            BlacklistRuleEntity(id = 4, ruleType = BlacklistRuleType.KEYWORD.name, pattern = "剧透"),
        )

        val filtered = BlacklistFilterEngine.filter(items, rules)
        assertEquals(listOf("5"), filtered.map { it.mid })
    }
}
