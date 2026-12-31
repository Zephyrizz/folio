package com.folio.core.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.folio.core.network.WeiboEmojiCacheManager
import com.folio.core.network.WeiboEmojiRegistry
import com.folio.core.network.WeiboLinkItem
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType

private val richTokenRegex = Regex(
    """https?://\S+|\[[^\[\]\s]{1,20}\]|@[A-Za-z0-9_\-\u4E00-\u9FA5]+|#[^#\n]+#""",
)
private val directImageExtRegex = Regex("""\.(?:jpg|jpeg|png|webp|gif)(?:\?.*)?$""", RegexOption.IGNORE_CASE)

private const val TAG_IMAGE_URL = "IMAGE_URL"
private const val TAG_URL = "URL"
private const val TAG_MENTION = "MENTION"
private const val TAG_TOPIC = "TOPIC"

private val interactiveTags = setOf(TAG_IMAGE_URL, TAG_URL, TAG_MENTION, TAG_TOPIC)

fun isDirectImageUrl(url: String): Boolean {
    val lower = url.lowercase()
    return lower.contains("sinaimg.cn") || directImageExtRegex.containsMatchIn(lower)
}

/**
 * Renders Weibo status or comment text with:
 * - Inline Weibo official emoji images via [WeiboEmojiRegistry]
 * - Image URLs replaced inline with clickable `查看图片` opening the in-app gallery
 * - Web URLs replaced inline with clickable `🔗网页链接` opening the original HTTPS URL
 * - Highlighted `@mentions` and `#topics#`
 *
 * Uses per-glyph bounding-box hit testing against [TextLayoutResult] (within exact line
 * horizontal bounds `[getLineLeft(line), getLineRight(line)]`) so wrapped links never produce
 * oversized rectangles covering ordinary text or trailing whitespace on a line.
 */
/**
 * Compact solid accent capsule pill marking the post author ("博主") in comment rows
 * and sub-comment threads (Style A: full capsule, accent background, auto-contrast label).
 */
@Composable
fun FolioAuthorBadgePill(modifier: Modifier = Modifier) {
    val tokens = FolioDesign.tokens
    val textColor = if (tokens.accent.luminance() > 0.52f) Color(0xFF08080A) else Color.White
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(tokens.accent)
            .padding(horizontal = 6.dp, vertical = 1.5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "博主",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.2.sp,
            ),
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun WeiboRichText(
    text: String,
    modifier: Modifier = Modifier,
    links: List<WeiboLinkItem> = emptyList(),
    style: TextStyle = LocalTextStyle.current,
    color: Color = MaterialTheme.colorScheme.onSurface,
    linkColor: Color = FolioDesign.tokens.searchBlue,
    leadingAuthorName: String? = null,
    leadingAuthorNameColor: Color = linkColor,
    showLeadingAuthorBadge: Boolean = false,
    trailingSuffix: String? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    onLinkClick: ((String) -> Unit)? = null,
    onImageLinkClick: ((WeiboMediaItem) -> Unit)? = null,
    onImageLinksClick: ((List<WeiboMediaItem>) -> Unit)? = null,
    onMentionClick: ((String) -> Unit)? = null,
    onTopicClick: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val highlightColor = linkColor
    val emojiRevision by WeiboEmojiRegistry.revision.collectAsState()
    val enableMentions = onMentionClick != null
    val enableTopics = onTopicClick != null

    val currentOnLinkClick by rememberUpdatedState(onLinkClick)
    val currentOnImageLinkClick by rememberUpdatedState(onImageLinkClick)
    val currentOnImageLinksClick by rememberUpdatedState(onImageLinksClick)
    val currentOnMentionClick by rememberUpdatedState(onMentionClick)
    val currentOnTopicClick by rememberUpdatedState(onTopicClick)

    val structure = remember(
        text,
        links,
        highlightColor,
        leadingAuthorName,
        leadingAuthorNameColor,
        showLeadingAuthorBadge,
        trailingSuffix,
        emojiRevision,
        enableMentions,
        enableTopics,
    ) {
        parseWeiboRichTextData(
            text = text,
            links = links,
            highlightColorArgb = highlightColor.value.toLong(),
            leadingAuthorName = leadingAuthorName,
            leadingAuthorNameColorArgb = leadingAuthorNameColor.value.toLong(),
            showLeadingAuthorBadge = showLeadingAuthorBadge,
            trailingSuffix = trailingSuffix,
            emojiRevision = emojiRevision,
            enableMentions = enableMentions,
            enableTopics = enableTopics,
            emojiResolver = WeiboEmojiRegistry::resolve,
        )
    }

    val inlineContent = remember(structure, highlightColor, context) {
        if (!structure.hasAuthorBadge && !structure.hasInlineImageIcon && structure.emojiTokens.isEmpty()) {
            emptyMap()
        } else {
            val inlineMap = linkedMapOf<String, InlineTextContent>()
            if (structure.hasAuthorBadge) {
                inlineMap[INLINE_AUTHOR_BADGE_ID] = InlineTextContent(
                    placeholder = PlaceholderCompat.authorBadge(),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FolioAuthorBadgePill()
                    }
                }
            }
            if (structure.hasInlineImageIcon) {
                inlineMap[INLINE_IMAGE_ICON_ID] = InlineTextContent(
                    PlaceholderCompat.imageIcon(highlightColor),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = highlightColor,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            structure.emojiTokens.forEach { (inlineId, emojiUrl) ->
                val tokenLabel = inlineId.removePrefix("emoji_")
                inlineMap[inlineId] = InlineTextContent(
                    PlaceholderCompat.emoji(),
                ) {
                    AsyncImage(
                        model = WeiboEmojiCacheManager.localIconFile(context, emojiUrl) ?: emojiUrl,
                        contentDescription = tokenLabel,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            inlineMap
        }
    }

    var layoutResult by remember(structure.annotated) { mutableStateOf<TextLayoutResult?>(null) }

    val hitModifier = if (structure.hasInteractive) {
        Modifier.pointerInput(structure) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val layout = layoutResult ?: return@awaitEachGesture
                val startRange = findRichTextAnnotationAt(structure.annotated, layout, down.position)
                    ?: return@awaitEachGesture
                val up = waitForUpOrCancellation() ?: return@awaitEachGesture
                val endLayout = layoutResult ?: return@awaitEachGesture
                val endRange = findRichTextAnnotationAt(structure.annotated, endLayout, up.position)
                    ?: return@awaitEachGesture
                if (endRange.tag == startRange.tag &&
                    endRange.start == startRange.start &&
                    endRange.end == startRange.end
                ) {
                    up.consume()
                    when (endRange.tag) {
                        TAG_IMAGE_URL -> {
                            val mediaList = structure.imageTargets[endRange.item].orEmpty()
                            if (mediaList.isNotEmpty()) {
                                val multiCb = currentOnImageLinksClick
                                val singleCb = currentOnImageLinkClick
                                when {
                                    multiCb != null -> multiCb(mediaList)
                                    singleCb != null -> singleCb(mediaList.first())
                                    else -> {
                                        val first = mediaList.first()
                                        val fallbackUrl = first.originalUrl.ifBlank { first.largeUrl }
                                        if (fallbackUrl.startsWith("https://")) {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        TAG_URL -> {
                            val resolvedUrl = endRange.item
                            val linkCb = currentOnLinkClick
                            if (linkCb != null) {
                                linkCb(resolvedUrl)
                            } else if (resolvedUrl.startsWith("https://")) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(resolvedUrl)))
                                }
                            }
                        }
                        TAG_MENTION -> currentOnMentionClick?.invoke(endRange.item)
                        TAG_TOPIC -> currentOnTopicClick?.invoke(endRange.item)
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Text(
        text = structure.annotated,
        inlineContent = inlineContent,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = { result ->
            layoutResult = result
            onTextLayout?.invoke(result)
        },
        modifier = modifier.then(hitModifier),
    )
}

private const val INLINE_AUTHOR_BADGE_ID = "author_badge"
private const val INLINE_IMAGE_ICON_ID = "inline_image_icon"
private const val RICH_TEXT_CACHE_CAPACITY = 256

internal data class RichTextCacheKey(
    val text: String,
    val links: List<WeiboLinkItem>,
    val highlightColorArgb: Long,
    val leadingAuthorName: String?,
    val leadingAuthorNameColorArgb: Long,
    val showLeadingAuthorBadge: Boolean,
    val trailingSuffix: String?,
    val emojiRevision: Int,
    val enableMentions: Boolean,
    val enableTopics: Boolean,
)

/**
 * Pure immutable parsed rich-text structure safe to share in a bounded LRU cache.
 * Never retains Android Context or composable lambdas.
 */
internal data class CachedRichTextStructure(
    val annotated: AnnotatedString,
    val imageTargets: Map<String, List<WeiboMediaItem>>,
    val emojiTokens: Map<String, String>,
    val hasAuthorBadge: Boolean,
    val hasInlineImageIcon: Boolean,
    val hasInteractive: Boolean,
)

internal class BoundedRichTextCache(private val maxSize: Int = RICH_TEXT_CACHE_CAPACITY) {
    private val map = object : LinkedHashMap<RichTextCacheKey, CachedRichTextStructure>(maxSize, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<RichTextCacheKey, CachedRichTextStructure>?,
        ): Boolean = size > maxSize
    }

    @Synchronized
    fun get(key: RichTextCacheKey): CachedRichTextStructure? = map[key]

    @Synchronized
    fun put(key: RichTextCacheKey, value: CachedRichTextStructure) {
        map[key] = value
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun size(): Int = map.size
}

private val sharedRichTextCache = BoundedRichTextCache(RICH_TEXT_CACHE_CAPACITY)

internal fun clearWeiboRichTextCacheForTests() {
    sharedRichTextCache.clear()
}

internal fun parseWeiboRichTextData(
    text: String,
    links: List<WeiboLinkItem> = emptyList(),
    highlightColorArgb: Long,
    leadingAuthorName: String? = null,
    leadingAuthorNameColorArgb: Long = highlightColorArgb,
    showLeadingAuthorBadge: Boolean = false,
    trailingSuffix: String? = null,
    emojiRevision: Int = 0,
    enableMentions: Boolean = false,
    enableTopics: Boolean = false,
    emojiResolver: (String) -> String? = WeiboEmojiRegistry::resolve,
    cache: BoundedRichTextCache? = sharedRichTextCache,
): CachedRichTextStructure {
    val key = RichTextCacheKey(
        text = text,
        links = links,
        highlightColorArgb = highlightColorArgb,
        leadingAuthorName = leadingAuthorName,
        leadingAuthorNameColorArgb = leadingAuthorNameColorArgb,
        showLeadingAuthorBadge = showLeadingAuthorBadge,
        trailingSuffix = trailingSuffix,
        emojiRevision = emojiRevision,
        enableMentions = enableMentions,
        enableTopics = enableTopics,
    )
    cache?.get(key)?.let { return it }

    val highlightColor = Color(highlightColorArgb.toULong())
    val leadingAuthorNameColor = Color(leadingAuthorNameColorArgb.toULong())
    val imageTargets = linkedMapOf<String, List<WeiboMediaItem>>()
    val emojiTokens = linkedMapOf<String, String>()
    var hasAuthorBadge = false
    var hasInlineImageIcon = false
    var hasInteractive = false

    val built = buildAnnotatedString {
        if (!leadingAuthorName.isNullOrBlank()) {
            withStyle(
                SpanStyle(
                    color = leadingAuthorNameColor,
                    fontWeight = FontWeight.Medium,
                ),
            ) {
                append(leadingAuthorName)
            }
            if (showLeadingAuthorBadge) {
                append(" ")
                appendInlineContent(INLINE_AUTHOR_BADGE_ID, "[博主]")
                hasAuthorBadge = true
            }
            append("：")
        }
        var lastIdx = 0
        richTokenRegex.findAll(text).forEach { match ->
            if (match.range.first > lastIdx) {
                append(text.substring(lastIdx, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("http://", ignoreCase = true) ||
                    token.startsWith("https://", ignoreCase = true) -> {
                    val safeRaw = if (token.startsWith("http://", ignoreCase = true)) {
                        "https://${token.removePrefix("http://").removePrefix("HTTP://")}"
                    } else {
                        token
                    }
                    val matchedLink = links.firstOrNull { link ->
                        link.shortUrl.equals(safeRaw, ignoreCase = true) ||
                            link.shortUrl.equals(token, ignoreCase = true) ||
                            safeRaw.contains(link.shortUrl.removePrefix("https://"), ignoreCase = true)
                    }
                    val resolvedUrl = matchedLink?.originalUrl?.takeIf { it.startsWith("https://") } ?: safeRaw
                    val isImageLink = matchedLink?.isImage == true ||
                        matchedLink?.imageItem != null ||
                        isDirectImageUrl(resolvedUrl)

                    if (isImageLink) {
                        val fallbackMedia = WeiboMediaItem(
                            id = "inline_img_${resolvedUrl.hashCode()}",
                            type = if (resolvedUrl.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                            thumbnailUrl = resolvedUrl,
                            largeUrl = resolvedUrl,
                            originalUrl = resolvedUrl,
                        )
                        val targetList = matchedLink?.resolvedImageItems
                            ?.takeIf { it.isNotEmpty() }
                            ?: listOf(fallbackMedia)
                        val imgKey = "img_${imageTargets.size}"
                        imageTargets[imgKey] = targetList
                        hasInlineImageIcon = true
                        hasInteractive = true
                        val labelText = if (targetList.size > 1) {
                            "查看${targetList.size}张图片"
                        } else {
                            "查看图片"
                        }
                        pushStringAnnotation(tag = TAG_IMAGE_URL, annotation = imgKey)
                        withStyle(SpanStyle(color = highlightColor)) {
                            appendInlineContent(id = INLINE_IMAGE_ICON_ID, alternateText = "[图]")
                            append(labelText)
                        }
                        pop()
                    } else {
                        hasInteractive = true
                        pushStringAnnotation(tag = TAG_URL, annotation = resolvedUrl)
                        withStyle(SpanStyle(color = highlightColor)) {
                            append("🔗网页链接")
                        }
                        pop()
                    }
                }

                token.startsWith("[") && token.endsWith("]") -> {
                    val emojiUrl = emojiResolver(token)
                    if (emojiUrl != null) {
                        val inlineId = "emoji_$token"
                        emojiTokens.putIfAbsent(inlineId, emojiUrl)
                        appendInlineContent(id = inlineId, alternateText = token)
                    } else {
                        append(token)
                    }
                }

                token.startsWith("@") && enableMentions -> {
                    val screenName = token.removePrefix("@").trim()
                    if (screenName.isNotEmpty()) {
                        hasInteractive = true
                        pushStringAnnotation(tag = TAG_MENTION, annotation = screenName)
                        withStyle(SpanStyle(color = highlightColor)) {
                            append(token)
                        }
                        pop()
                    } else {
                        withStyle(SpanStyle(color = highlightColor)) {
                            append(token)
                        }
                    }
                }

                token.startsWith("#") && token.endsWith("#") && token.length > 2 && enableTopics -> {
                    val topicName = token.removeSurrounding("#").trim()
                    if (topicName.isNotEmpty()) {
                        hasInteractive = true
                        pushStringAnnotation(tag = TAG_TOPIC, annotation = topicName)
                        withStyle(SpanStyle(color = highlightColor)) {
                            append(token)
                        }
                        pop()
                    } else {
                        withStyle(SpanStyle(color = highlightColor)) {
                            append(token)
                        }
                    }
                }

                else -> {
                    withStyle(SpanStyle(color = highlightColor)) {
                        append(token)
                    }
                }
            }
            lastIdx = match.range.last + 1
        }
        if (lastIdx < text.length) {
            append(text.substring(lastIdx))
        }
        if (!trailingSuffix.isNullOrBlank()) {
            withStyle(SpanStyle(color = highlightColor)) {
                append(trailingSuffix)
            }
        }
    }

    return CachedRichTextStructure(
        annotated = built,
        imageTargets = imageTargets,
        emojiTokens = emojiTokens,
        hasAuthorBadge = hasAuthorBadge,
        hasInlineImageIcon = hasInlineImageIcon,
        hasInteractive = hasInteractive,
    ).also {
        cache?.put(key, it)
    }
}

private object PlaceholderCompat {
    fun imageIcon(@Suppress("UNUSED_PARAMETER") tint: Color) =
        androidx.compose.ui.text.Placeholder(
            width = 1.15.em,
            height = 1.15.em,
            placeholderVerticalAlign = androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter,
        )

    fun emoji() =
        androidx.compose.ui.text.Placeholder(
            width = 1.25.em,
            height = 1.25.em,
            placeholderVerticalAlign = androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter,
        )

    fun authorBadge() =
        androidx.compose.ui.text.Placeholder(
            width = 2.95.em,
            height = 1.32.em,
            placeholderVerticalAlign = androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter,
        )
}

private fun findRichTextAnnotationAt(
    annotated: AnnotatedString,
    layout: TextLayoutResult,
    pos: Offset,
): AnnotatedString.Range<String>? {
    if (annotated.isEmpty() || layout.lineCount <= 0) return null
    if (pos.x < 0f || pos.y < 0f || pos.y > layout.size.height.toFloat()) return null

    val line = layout.getLineForVerticalPosition(pos.y)
    if (pos.y < layout.getLineTop(line) || pos.y > layout.getLineBottom(line)) return null

    val lineLeft = layout.getLineLeft(line)
    val lineRight = layout.getLineRight(line)
    if (pos.x < lineLeft || pos.x > lineRight) return null

    val lineStart = layout.getLineStart(line)
    val lineEnd = layout.getLineEnd(line, visibleEnd = true)
    if (lineEnd <= lineStart) return null

    val rawOffset = layout.getOffsetForPosition(pos)
    val candidates = listOf(rawOffset, rawOffset - 1).distinct()
    for (idx in candidates) {
        if (idx < lineStart || idx >= lineEnd || idx < 0 || idx >= annotated.length) continue
        val box = runCatching { layout.getBoundingBox(idx) }.getOrNull() ?: continue
        val hitY = pos.y >= layout.getLineTop(line) && pos.y <= layout.getLineBottom(line)
        val hitX = pos.x >= box.left - 2f && pos.x <= box.right + 2f
        if (!hitX || !hitY) continue

        val match = annotated.getStringAnnotations(start = idx, end = idx + 1)
            .firstOrNull { it.tag in interactiveTags }
        if (match != null) return match
    }
    return null
}
