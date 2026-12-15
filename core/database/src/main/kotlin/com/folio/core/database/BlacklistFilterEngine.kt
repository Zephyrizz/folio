package com.folio.core.database

import com.folio.core.network.WeiboStatus

/**
 * Pure-Kotlin local blacklist filter engine. Applies keyword, user UID/screenName,
 * and source-tail rules to both primary statuses and their retweeted statuses without network calls.
 */
object BlacklistFilterEngine {

    fun filter(
        statuses: List<WeiboStatus>,
        rules: List<BlacklistRuleEntity>,
    ): List<WeiboStatus> {
        if (rules.isEmpty() || statuses.isEmpty()) return statuses

        val keywords = mutableListOf<String>()
        val users = mutableListOf<String>()
        val sources = mutableListOf<String>()

        for (rule in rules) {
            val pattern = rule.pattern.trim()
            if (pattern.isEmpty()) continue
            when (rule.ruleType) {
                BlacklistRuleType.KEYWORD.name -> keywords += pattern.lowercase()
                BlacklistRuleType.USER.name -> users += pattern.lowercase()
                BlacklistRuleType.SOURCE.name -> sources += pattern.lowercase()
            }
        }

        if (keywords.isEmpty() && users.isEmpty() && sources.isEmpty()) return statuses
        return statuses.filterNot { status ->
            matchesStatus(status, keywords, users, sources) ||
                (status.retweetedStatus != null && matchesStatus(status.retweetedStatus!!, keywords, users, sources))
        }
    }

    private fun matchesStatus(
        status: WeiboStatus,
        keywords: List<String>,
        users: List<String>,
        sources: List<String>,
    ): Boolean {
        if (users.isNotEmpty()) {
            val uid = status.user.uid.lowercase()
            val name = status.user.screenName.lowercase()
            if (users.any { it == uid || it == name }) return true
        }
        if (sources.isNotEmpty() && status.source.isNotBlank()) {
            val src = status.source.lowercase()
            if (sources.any { src.contains(it) }) return true
        }
        if (keywords.isNotEmpty()) {
            val haystack = buildString {
                append(status.textPlain)
                if (!status.articleTitle.isNullOrBlank()) {
                    append(' ').append(status.articleTitle)
                }
            }.lowercase()
            if (keywords.any { haystack.contains(it) }) return true
        }
        return false
    }
}
