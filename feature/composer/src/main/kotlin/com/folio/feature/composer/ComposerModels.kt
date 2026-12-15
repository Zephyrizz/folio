package com.folio.feature.composer

import android.content.Context
import android.os.Build
import com.folio.core.database.DraftDao
import com.folio.core.database.DraftEntity
import com.folio.core.network.NetworkConnectivityMonitor
import com.folio.core.network.WeiboNetworkClient
import com.folio.feature.auth.AccountRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.Charset

enum class ComposerType(val label: String) {
    ORIGINAL("发微博"),
    REPOST("转发微博"),
    COMMENT("写评论"),
    REPLY_COMMENT("回复评论"),
}

enum class ComposerMediaType(val label: String) {
    IMAGE("图片"),
    GIF("GIF"),
    VIDEO("视频"),
    LIVE_PHOTO("LIVE"),
}

enum class DraftStatus {
    DRAFT,
    SCHEDULED,
    UPLOADING,
    FAILED,
}

enum class VisibilityOption(val code: Int, val label: String, val subtitle: String) {
    PUBLIC(0, "公开", "所有人可见"),
    FRIEND_CIRCLE(6, "好友圈", "仅互相关注好友可见"),
    SELF_ONLY(1, "仅自己可见", "仅自己可见"),
    GROUP(3, "指定分组", "仅所选关注分组可见"),
    ;

    companion object {
        fun fromCode(code: Int): VisibilityOption {
            return entries.firstOrNull { it.code == code } ?: PUBLIC
        }
    }
}

@Serializable
data class ComposerMediaItem(
    val id: String,
    val localPath: String,
    val mimeType: String = "image/jpeg",
    val type: ComposerMediaType = ComposerMediaType.IMAGE,
    val durationMs: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val uploadedPicId: String? = null,
    val uploadedMediaId: String? = null,
)

data class ComposerLaunchRequest(
    val type: ComposerType = ComposerType.ORIGINAL,
    val draftId: Long? = null,
    val initialText: String = "",
    val initialMedia: List<ComposerMediaItem> = emptyList(),
    val targetMid: String? = null,
    val targetCommentId: String? = null,
    val targetAuthorName: String? = null,
    val targetSnippet: String? = null,
    val articleUrl: String? = null,
)

sealed class ComposerGlobalEvent {
    data class PublishSucceeded(
        val draftId: Long,
        val composerType: ComposerType,
        val message: String,
    ) : ComposerGlobalEvent()

    data class PublishFailed(
        val draftId: Long,
        val message: String,
    ) : ComposerGlobalEvent()
}

object ComposerEventBus {
    private val _events = MutableSharedFlow<ComposerGlobalEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<ComposerGlobalEvent> = _events.asSharedFlow()

    fun emit(event: ComposerGlobalEvent) {
        _events.tryEmit(event)
    }
}

/**
 * Runtime dependencies registered once by Application so WorkManager workers
 * can read encrypted credentials and Room `drafts` without depending on `:app`.
 */
object ComposerRuntimeBridge {
    @Volatile
    var draftDao: DraftDao? = null
        private set

    @Volatile
    var accountRepository: AccountRepository? = null
        private set

    @Volatile
    var networkClient: WeiboNetworkClient? = null
        private set

    @Volatile
    var connectivityMonitor: NetworkConnectivityMonitor? = null
        private set

    @Volatile
    var openDraftsExtraKey: String = "extra_open_drafts"
        private set

    @Volatile
    var launcherActivityClass: Class<*>? = null
        private set

    fun initialize(
        draftDao: DraftDao,
        accountRepository: AccountRepository,
        networkClient: WeiboNetworkClient,
        connectivityMonitor: NetworkConnectivityMonitor,
        launcherActivityClass: Class<*>,
        openDraftsExtraKey: String = "extra_open_drafts",
    ) {
        this.draftDao = draftDao
        this.accountRepository = accountRepository
        this.networkClient = networkClient
        this.connectivityMonitor = connectivityMonitor
        this.launcherActivityClass = launcherActivityClass
        this.openDraftsExtraKey = openDraftsExtraKey
    }
}

object ComposerLogic {
    const val MAX_MEDIA_COUNT = 18

    private val json = Json { ignoreUnknownKeys = true }

    private val gbkCharset: Charset? = runCatching { Charset.forName("GBK") }.getOrNull()

    private val gbkCodeThresholds = intArrayOf(
        0xB0A1, 0xB0C5, 0xB2C1, 0xB4EE, 0xB6EA, 0xB7A2, 0xB8C1, 0xB9FE,
        0xBBF7, 0xBFA6, 0xC0AC, 0xC2E8, 0xC4C3, 0xC5B6, 0xC5BE, 0xC6DA,
        0xC8BB, 0xC8F6, 0xCBFA, 0xCDDA, 0xCEF4, 0xD1B9, 0xD4D1,
    )
    private val gbkInitialChars = charArrayOf(
        'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H',
        'J', 'K', 'L', 'M', 'N', 'O', 'P', 'Q',
        'R', 'S', 'T', 'W', 'X', 'Y', 'Z',
    )

    fun moveMediaItem(
        items: List<ComposerMediaItem>,
        fromIndex: Int,
        toIndex: Int,
    ): List<ComposerMediaItem> {
        if (fromIndex == toIndex) return items
        if (fromIndex !in items.indices || toIndex !in items.indices) return items
        val mutable = items.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    fun appendMediaWithCap(
        current: List<ComposerMediaItem>,
        incoming: List<ComposerMediaItem>,
        maxCount: Int = MAX_MEDIA_COUNT,
    ): Pair<List<ComposerMediaItem>, Int> {
        if (incoming.isEmpty() || current.size >= maxCount) {
            return current to incoming.size
        }
        val remaining = (maxCount - current.size).coerceAtLeast(0)
        val accepted = incoming.take(remaining)
        val dropped = (incoming.size - accepted.size).coerceAtLeast(0)
        return (current + accepted) to dropped
    }

    data class MediaMergeResult(
        val accepted: List<ComposerMediaItem>,
        val rejected: List<ComposerMediaItem>,
        val warningMessage: String? = null,
    )

    /**
     * Enforces Weibo Web publish rules:
     * - Either up to [maxImageCount] images/GIFs/LivePhotos, OR a single VIDEO (never mixed).
     */
    fun mergeSelectedMedia(
        current: List<ComposerMediaItem>,
        incoming: List<ComposerMediaItem>,
        maxImageCount: Int = MAX_MEDIA_COUNT,
    ): MediaMergeResult {
        if (incoming.isEmpty()) {
            return MediaMergeResult(accepted = current, rejected = emptyList(), warningMessage = null)
        }
        val currentHasVideo = current.any { it.type == ComposerMediaType.VIDEO }
        val currentHasImages = current.any { it.type != ComposerMediaType.VIDEO }
        val incomingVideos = incoming.filter { it.type == ComposerMediaType.VIDEO }
        val incomingImages = incoming.filter { it.type != ComposerMediaType.VIDEO }

        if (currentHasVideo) {
            return MediaMergeResult(
                accepted = current,
                rejected = incoming,
                warningMessage = "单条微博仅支持发布 1 个视频，移除视频后可改选最多 $maxImageCount 张图片",
            )
        }
        if (currentHasImages && incomingVideos.isNotEmpty()) {
            val (mergedImages, overflow) = appendMediaWithCap(current, incomingImages, maxImageCount)
            val rejectedImages = incomingImages.drop((mergedImages.size - current.size).coerceAtLeast(0))
            val msg = if (overflow > 0) {
                "微博网页通道不支持图片与视频同时发布，已忽略视频及超出 $maxImageCount 张的图片"
            } else {
                "微博网页通道不支持图片与视频同时发布，已保留当前图片"
            }
            return MediaMergeResult(
                accepted = mergedImages,
                rejected = incomingVideos + rejectedImages,
                warningMessage = msg,
            )
        }
        if (!currentHasImages && incomingVideos.isNotEmpty() && incomingImages.isNotEmpty()) {
            return MediaMergeResult(
                accepted = emptyList(),
                rejected = incoming,
                warningMessage = "微博网页通道不支持图片与视频同时发布，请分开选择（最多 $maxImageCount 张图，或单独 1 个视频）",
            )
        }
        if (incomingVideos.isNotEmpty()) {
            val kept = incomingVideos.first()
            val extra = incomingVideos.drop(1)
            return MediaMergeResult(
                accepted = listOf(kept),
                rejected = extra,
                warningMessage = if (extra.isNotEmpty()) "单条微博仅支持发布 1 个视频，已为您保留第 1 个" else null,
            )
        }

        val (merged, overflow) = appendMediaWithCap(current, incomingImages, maxImageCount)
        val rejectedImages = incomingImages.drop((merged.size - current.size).coerceAtLeast(0))
        return MediaMergeResult(
            accepted = merged,
            rejected = rejectedImages,
            warningMessage = if (overflow > 0) "最多支持 $maxImageCount 张图片，已忽略超出的 $overflow 项" else null,
        )
    }

    fun buildFinalContent(
        content: String,
        tailText: String,
        articleUrl: String?,
        composerType: ComposerType = ComposerType.ORIGINAL,
    ): String {
        val parts = mutableListOf<String>()
        val trimmedBody = content.trim()
        if (trimmedBody.isNotBlank()) {
            parts += trimmedBody
        }
        val cleanArticle = articleUrl?.trim().orEmpty()
        if (cleanArticle.isNotBlank() && !trimmedBody.contains(cleanArticle)) {
            parts += cleanArticle
        }
        val cleanTail = tailText.trim()
        if (cleanTail.isNotBlank() && !trimmedBody.endsWith(cleanTail)) {
            parts += cleanTail
        }
        val joined = parts.joinToString(" ")
        if (joined.isBlank() && composerType == ComposerType.REPOST) {
            return "转发微博"
        }
        return joined
    }

    fun computeScheduleDelayMs(scheduledAtMs: Long, nowMs: Long = System.currentTimeMillis()): Long {
        return (scheduledAtMs - nowMs).coerceAtLeast(0L)
    }

    fun serializeMediaItems(items: List<ComposerMediaItem>): String {
        return json.encodeToString(items)
    }

    fun parseMediaItems(rawJson: String?): List<ComposerMediaItem> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<ComposerMediaItem>>(rawJson)
        }.getOrDefault(emptyList())
    }

    fun pinyinInitial(name: String): Char {
        val first = name.trim().firstOrNull() ?: return '#'
        if (first in 'a'..'z' || first in 'A'..'Z') {
            return first.uppercaseChar()
        }
        if (first.code < 128) return '#'

        val icuFirst = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val transliterator = android.icu.text.Transliterator.getInstance("Han-Latin; Latin-ASCII")
                transliterator.transliterate(first.toString()).firstOrNull()?.uppercaseChar()
            }.getOrNull()
        } else {
            null
        }
        if (icuFirst != null && icuFirst in 'A'..'Z') {
            return icuFirst
        }

        val charset = gbkCharset ?: return '#'
        val bytes = runCatching { first.toString().toByteArray(charset) }.getOrNull() ?: return '#'
        if (bytes.size < 2) return '#'
        val hi = bytes[0].toInt() and 0xFF
        val lo = bytes[1].toInt() and 0xFF
        val code = (hi shl 8) or lo
        if (code < 0xB0A1 || code > 0xD7F9) return '#'
        for (i in gbkCodeThresholds.indices.reversed()) {
            if (code >= gbkCodeThresholds[i]) {
                return gbkInitialChars[i]
            }
        }
        return '#'
    }
}

fun DraftEntity.toComposerType(): ComposerType {
    return runCatching { ComposerType.valueOf(composerType) }.getOrDefault(ComposerType.ORIGINAL)
}

fun DraftEntity.toDraftStatus(): DraftStatus {
    return runCatching { DraftStatus.valueOf(status) }.getOrDefault(DraftStatus.DRAFT)
}
