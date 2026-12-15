package com.folio.feature.discovery.notifications

import com.folio.core.network.UnreadCountSummary

data class UnreadDeltaDecision(
    val shouldNotify: Boolean,
    val summaryText: String,
    val nextFingerprint: String,
)

object UnreadDeltaEvaluator {
    fun evaluate(
        summary: UnreadCountSummary,
        previousFingerprint: String,
    ): UnreadDeltaDecision {
        if (summary.totalInteractCount <= 0) {
            return UnreadDeltaDecision(
                shouldNotify = false,
                summaryText = "",
                nextFingerprint = "",
            )
        }
        val fp = summary.fingerprint()
        if (fp == previousFingerprint) {
            return UnreadDeltaDecision(
                shouldNotify = false,
                summaryText = "",
                nextFingerprint = fp,
            )
        }
        val parts = buildList {
            if (summary.mentionStatus > 0) add("${summary.mentionStatus}条@微博")
            if (summary.mentionCmt > 0) add("${summary.mentionCmt}条@评论")
            if (summary.cmt > 0) add("${summary.cmt}条新评论")
            if (summary.attitude > 0) add("${summary.attitude}个赞")
            if (summary.follower > 0) add("${summary.follower}位新粉丝")
        }
        return UnreadDeltaDecision(
            shouldNotify = parts.isNotEmpty(),
            summaryText = parts.joinToString(" · "),
            nextFingerprint = fp,
        )
    }
}
