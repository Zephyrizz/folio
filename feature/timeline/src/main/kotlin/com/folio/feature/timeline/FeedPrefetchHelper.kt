package com.folio.feature.timeline

import com.folio.core.network.WeiboStatus

internal enum class FeedPrefetchKind {
    AVATAR,
    SINGLE_MEDIA,
    GRID_MEDIA,
}

internal data class FeedPrefetchTarget(
    val url: String,
    val kind: FeedPrefetchKind,
)

/**
 * Extracts bounded look-ahead avatar and preview image URLs for upcoming feed cards so
 * scrolling into view hits Coil's memory/disk cache directly with matching downsampled sizes.
 */
internal fun collectFeedPrefetchTargets(
    statuses: List<WeiboStatus>,
    lastVisibleIndex: Int,
    lookAheadCount: Int = 3,
    imageQualityTier: Int = 1,
): List<FeedPrefetchTarget> {
    if (statuses.isEmpty() || lookAheadCount <= 0) return emptyList()
    val startIndex = (lastVisibleIndex + 1).coerceAtLeast(0)
    if (startIndex >= statuses.size) return emptyList()
    val endExclusive = (startIndex + lookAheadCount).coerceAtMost(statuses.size)
    val seenUrls = linkedSetOf<String>()
    val result = mutableListOf<FeedPrefetchTarget>()

    fun addTarget(rawUrl: String, kind: FeedPrefetchKind) {
        val url = rawUrl.trim()
        if (url.isNotEmpty() && seenUrls.add(url)) {
            result.add(FeedPrefetchTarget(url = url, kind = kind))
        }
    }

    fun collectMediaFrom(status: WeiboStatus) {
        val items = status.mediaItems
        if (items.isEmpty()) return
        val effectiveTotal = maxOf(status.totalPicCount, items.size)
        val isSingle = items.size == 1 && effectiveTotal <= 9
        if (isSingle) {
            val item = items.first()
            addTarget(item.feedPreviewUrl(imageQualityTier, isSingle = true), FeedPrefetchKind.SINGLE_MEDIA)
        } else {
            items.take(9).forEach { item ->
                addTarget(item.feedPreviewUrl(imageQualityTier, isSingle = false), FeedPrefetchKind.GRID_MEDIA)
            }
        }
    }

    for (idx in startIndex until endExclusive) {
        val status = statuses[idx]
        addTarget(status.user.avatarUrl, FeedPrefetchKind.AVATAR)
        collectMediaFrom(status)
        status.retweetedStatus?.let { rt ->
            collectMediaFrom(rt)
        }
    }
    return result
}
