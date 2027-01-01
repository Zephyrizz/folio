package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.roundToInt

/**
 * Unified JSON parser supporting both `m.weibo.cn` and `weibo.com/ajax` payloads.
 */
object WeiboJsonParser {
    private val htmlTagRegex = Regex("<[^>]+>")
    private val emojiImgRegex = Regex("""<img[^>]*\b(?:alt|title)\s*=\s*(?:["'](\[[^"']+\])["']|(\[[^\s"'<>]+\]))[^>]*>""", RegexOption.IGNORE_CASE)
    private val subtitleTokenSplitRegex = Regex("""[^a-z0-9]+""")
    private val genericSubtitleLabelRegex = Regex("""^[a-z0-9_\-\s]*(?:subtitle|subtitles|caption|captions|media_sub|sub)[a-z0-9_\-\s]*$""", RegexOption.IGNORE_CASE)
    private val commentImgHrefRegex = Regex(
        """<a[^>]+href\s*=\s*["'](https?://[^"']*sinaimg\.cn[^"']+)["'][^>]*>[^<]*图[^<]*</a>""",
        RegexOption.IGNORE_CASE,
    )
    private val htmlAnchorRegex = Regex(
        """<a\b([^>]*)>(.*?)</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val hrefAttrRegex = Regex("""\bhref\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val dataUrlAttrRegex = Regex("""\bdata-url\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val inlineImgAnchorRegex = Regex(
        """<a[^>]+href\s*=\s*["'](https?://[^"']*sinaimg\.cn[^"']+)["'][^>]*>.*?</a>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val tCnUrlRegex = Regex("""https?://t\.cn/[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)
    private val sinaImgUrlRegex = Regex("""https?://[^/\s"']*sinaimg\.cn/\S+""", RegexOption.IGNORE_CASE)
    private val weiboVideoSuffixRegex = Regex("""(?:^|\s)[^\s#\[\]@：:，,。！？!?()（）]{1,40}的微博视频(?=\s|$)""")
    private val mblogUrlRegex = Regex("""weibo\.com/\d+/([A-Za-z0-9]+)""")
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonpWrapperRegex = Regex("""^\s*[A-Za-z0-9_$.]+\s*\((.*)\)\s*;?\s*$""", setOf(RegexOption.DOT_MATCHES_ALL))
    private val articleHeadingRegex = Regex("""<h[1-4][^>]*>(.*?)</h[1-4]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val articleParaOrImgRegex = Regex(
        """<p[^>]*>(.*?)</p>|<img[^>]+src=["']([^"']+)["'][^>]*>|<h[1-4][^>]*>(.*?)</h[1-4]>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val imgSrcRegex = Regex("""<img[^>]+(?:data-src|src)=["']([^"']+)["'][^>]*>""", RegexOption.IGNORE_CASE)
    private val titleTagRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val userActivityKeywords = listOf(
        "赞过", "赞了", "点赞",
        "评论过", "评论了", "回复过", "回复了",
        "关注了", "也关注", "好友关注", "新关注",
        "收藏过", "收藏了",
    )
    private val promotedTitleKeywords = listOf(
        "广告", "推广", "品牌速递", "粉丝头条",
        "热门内容", "热门推荐", "推荐内容", "精选推荐",
        "热点推荐", "微博推荐", "为你推荐", "你可能感兴趣", "大家正在看",
    )

    private fun isSafeStatusTitle(clean: String): Boolean =
        clean == "置顶" || clean == "置顶微博" || clean.contains("已编辑") ||
            clean == "公开" || clean == "好友圈" || clean == "仅自己可见" || clean == "粉丝可见"

    fun isUserActivityTitle(title: String?): Boolean {
        val clean = title?.trim().orEmpty()
        if (clean.isBlank() || isSafeStatusTitle(clean)) return false
        return userActivityKeywords.any { clean.contains(it) }
    }

    fun isPromotedOrRecommendTitle(title: String?): Boolean {
        val clean = title?.trim().orEmpty()
        if (clean.isBlank() || isSafeStatusTitle(clean)) return false
        return clean == "推荐" || promotedTitleKeywords.any { clean.contains(it) }
    }

    private fun isPromotedOrAdStatus(
        obj: JsonObject,
        statusTitle: String?,
        titleSourceName: String?,
    ): Boolean {
        val isAdFlag = (obj["isAd"]?.jsonPrimitive?.let { it.booleanOrNull == true || it.intOrNull == 1 } == true) ||
            (obj["is_ad"]?.jsonPrimitive?.let { it.booleanOrNull == true || it.intOrNull == 1 } == true)
        if (isAdFlag) return true
        if ((obj["ad_state"]?.jsonPrimitive?.intOrNull ?: 0) > 0) return true
        if ((obj["promotion"] as? JsonObject)?.isNotEmpty() == true) return true
        val promotionInfo = obj["promotion_info"] as? JsonObject
        if (promotionInfo?.isNotEmpty() == true) return true
        if (obj.str("readtimetype").equals("adMblog", ignoreCase = true)) return true
        if (obj["mblogtype"]?.jsonPrimitive?.intOrNull == 1) return true
        val mark = obj.str("mark")
        if (mark != null && (mark.contains("mark_ad", ignoreCase = true) || mark.contains("adtype", ignoreCase = true))) {
            return true
        }
        return isPromotedOrRecommendTitle(statusTitle) ||
            isPromotedOrRecommendTitle(titleSourceName) ||
            isPromotedOrRecommendTitle(promotionInfo?.str("display_text"))
    }

    fun parseTimelinePage(
        root: JsonObject,
        excludeUserActivity: Boolean = false,
        excludePromotedOrAd: Boolean = false,
        excludeUnfollowedForUid: String? = null,
    ): TimelinePageResult {
        val dataObj = root["data"] as? JsonObject
        val statusObjects = mutableListOf<JsonObject>()

        fun appendStatuses(arr: JsonArray?) {
            arr?.forEach { (it as? JsonObject)?.let(statusObjects::add) }
        }

        fun appendCards(arr: JsonArray?) {
            arr?.forEach { el ->
                val card = el as? JsonObject ?: return@forEach
                (card["mblog"] as? JsonObject)?.let(statusObjects::add)
                (card["card_group"] as? JsonArray)?.let(::appendCards)
            }
        }

        appendStatuses(root["statuses"] as? JsonArray)
        appendStatuses(root["list"] as? JsonArray)
        appendCards(root["cards"] as? JsonArray)
        if (dataObj != null) {
            appendStatuses(dataObj["statuses"] as? JsonArray)
            appendStatuses(dataObj["list"] as? JsonArray)
            appendCards(dataObj["cards"] as? JsonArray)
            appendStatuses(dataObj["data"] as? JsonArray)
        }

        val rawStatuses = statusObjects.mapNotNull(::parseStatus).distinctBy { it.mid }

        val nextMaxId = root.str("max_id_str")
            ?: root.str("max_id")
            ?: dataObj?.str("max_id_str")
            ?: dataObj?.str("max_id")
            ?: dataObj?.str("since_id")
            ?: (dataObj?.get("cardlistInfo") as? JsonObject)?.str("since_id")
            ?: rawStatuses.lastOrNull()?.mid

        val cleanSelfUid = excludeUnfollowedForUid?.trim()?.takeIf { it.isNotEmpty() }
        val statuses = rawStatuses.filterNot { status ->
            (excludeUserActivity && status.isUserActivity) ||
                (excludePromotedOrAd && status.isPromotedOrAd) ||
                (cleanSelfUid != null && status.user.following == false && status.user.uid != cleanSelfUid)
        }
        val hasMore = rawStatuses.isNotEmpty() && (!nextMaxId.isNullOrBlank() && nextMaxId != "0")
        return TimelinePageResult(
            statuses = statuses,
            nextMaxId = nextMaxId,
            hasMore = hasMore,
        )
    }

    /**
     * Parses notification/message responses from both `m.weibo.cn/message/...` (where `data` is
     * a `JsonArray` or boolean `false` when empty, and the target post is nested under `status`)
     * and `weibo.com/ajax/...` (`data.comments`/`data.statuses`/`data.attitudes`/`data.list`).
     */
    fun parseMessagePage(root: JsonObject, category: MessageCategory): TimelinePageResult {
        val rawObjects = mutableListOf<JsonObject>()

        fun appendObjects(arr: JsonArray?) {
            arr?.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val mblog = obj["mblog"] as? JsonObject
                if (mblog != null && obj["user"] == null && obj["text"] == null) {
                    rawObjects += mblog
                } else {
                    rawObjects += obj
                }
            }
        }

        fun appendCards(arr: JsonArray?) {
            arr?.forEach { el ->
                val card = el as? JsonObject ?: return@forEach
                (card["mblog"] as? JsonObject)?.let(rawObjects::add)
                (card["card_group"] as? JsonArray)?.let(::appendCards)
            }
        }

        val dataEl = root["data"]
        when (dataEl) {
            is JsonArray -> appendObjects(dataEl)
            is JsonObject -> {
                appendObjects(dataEl["data"] as? JsonArray)
                appendObjects(dataEl["list"] as? JsonArray)
                appendObjects(dataEl["comments"] as? JsonArray)
                appendObjects(dataEl["statuses"] as? JsonArray)
                appendObjects(dataEl["attitudes"] as? JsonArray)
                appendCards(dataEl["cards"] as? JsonArray)
            }
            else -> Unit // e.g., `data: false` when empty
        }

        appendObjects(root["comments"] as? JsonArray)
        appendObjects(root["statuses"] as? JsonArray)
        appendObjects(root["attitudes"] as? JsonArray)
        appendCards(root["cards"] as? JsonArray)

        val statuses = rawObjects.mapIndexedNotNull { idx, item ->
            parseMessageItem(item, category, idx)
        }.distinctBy { it.mid }

        val dataObj = dataEl as? JsonObject
        val totalNumber = root["total_number"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("total_number")?.jsonPrimitive?.intOrNull
        val hasMore = statuses.isNotEmpty() && (totalNumber == null || statuses.size < totalNumber)

        return TimelinePageResult(
            statuses = statuses,
            nextMaxId = null,
            hasMore = hasMore,
        )
    }

    private fun parseMessageItem(
        obj: JsonObject,
        category: MessageCategory,
        index: Int,
    ): WeiboStatus? {
        val userObj = obj["user"] as? JsonObject
        val user = parseUser(userObj)
        val createdRaw = obj.str("created_at").orEmpty()
        val mid = obj.str("mid")
            ?: obj.str("idstr")
            ?: obj.str("id")
            ?: "${category.name}_${index}_${createdRaw.hashCode()}"
        val id = obj.str("idstr") ?: obj.str("id") ?: mid

        val htmlText = obj.str("text").orEmpty()
        WeiboEmojiRegistry.registerFromHtml(htmlText)
        val rawText = cleanHtmlText(
            obj.str("text_raw")
                ?: htmlText,
        )
        val replyComment = (obj["reply_comment"] as? JsonObject) ?: (obj["comment"] as? JsonObject)
        val replyText = replyComment?.let { rc ->
            val rcUser = (rc["user"] as? JsonObject)?.str("screen_name").orEmpty()
            val rcBody = cleanHtmlText(rc.str("text").orEmpty())
            if (rcBody.isNotBlank()) {
                if (rcUser.isNotBlank()) "回复 @$rcUser：$rcBody" else rcBody
            } else {
                ""
            }
        }.orEmpty()

        val displayText = when {
            category == MessageCategory.LIKES && rawText.isBlank() -> {
                if (replyComment != null) "赞了你的评论" else "赞了这条微博"
            }
            rawText.isNotBlank() && replyText.isNotBlank() -> "$rawText\n$replyText"
            rawText.isNotBlank() -> rawText
            replyText.isNotBlank() -> replyText
            else -> category.title
        }

        val targetStatusObj = (obj["status"] as? JsonObject)
            ?: (obj["mblog"] as? JsonObject)
            ?: (obj["retweeted_status"] as? JsonObject)
        val targetStatus = targetStatusObj?.let(::parseStatus)

        val regionName = obj.str("region_name")?.takeIf { it.isNotBlank() }
            ?: obj.str("status_province")?.takeIf { it.isNotBlank() }
            ?: user.ipLocation?.takeIf { it.isNotBlank() }

        return WeiboStatus(
            id = id,
            mid = mid,
            mblogid = obj.str("mblogid") ?: obj.str("bid"),
            createdAt = WeiboTimeFormatter.formatWeiboCreatedAt(createdRaw),
            createdAtEpochMs = WeiboTimeFormatter.parseWeiboEpochMillis(createdRaw) ?: 0L,
            source = cleanHtmlText(obj.str("source").orEmpty()),
            regionName = regionName,
            textPlain = displayText,
            user = user,
            retweetedStatus = targetStatus,
            repostsCount = obj["reposts_count"]?.jsonPrimitive?.intOrNull ?: 0,
            commentsCount = obj["comments_count"]?.jsonPrimitive?.intOrNull ?: 0,
            attitudesCount = obj["attitudes_count"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }

    fun parseStatus(obj: JsonObject): WeiboStatus? {
        val mid = obj.str("mid") ?: obj.str("idstr") ?: obj.str("id") ?: return null
        if (mid.isBlank()) return null

        val id = obj.str("idstr") ?: obj.str("id") ?: mid
        val mblogid = obj.str("mblogid") ?: obj.str("bid")
        val userObj = obj["user"] as? JsonObject
        val user = parseUser(userObj)

        val htmlText = obj.str("text").orEmpty()
        WeiboEmojiRegistry.registerFromHtml(htmlText)
        val rawExplicit = obj.str("longTextContent")
            ?: (obj["longText"] as? JsonObject)?.str("longTextContent")
            ?: obj.str("text_raw")
        val rawTextPlain = if (rawExplicit != null) {
            cleanHtmlText(rawExplicit)
        } else {
            cleanHtmlText(preserveInlineImageLinksInHtml(htmlText))
        }
        val createdRaw = obj.str("created_at").orEmpty()

        val regionName = obj.str("region_name")?.takeIf { it.isNotBlank() }
            ?: obj.str("status_province")?.takeIf { it.isNotBlank() }
            ?: user.ipLocation?.takeIf { it.isNotBlank() }

        val editCount = obj["edit_count"]?.jsonPrimitive?.intOrNull ?: 0
        val editAt = obj.str("edit_at")
        val statusTitle = (obj["status_title"] as? JsonObject)?.str("text")
            ?: (obj["title"] as? JsonObject)?.str("text")
            ?: obj.str("title")
        val titleSourceName = (obj["title_source"] as? JsonObject)?.str("name")
        val activityTitle = listOfNotNull(statusTitle, titleSourceName)
            .firstOrNull { isUserActivityTitle(it) }
            ?.trim()
        val isPromotedOrAd = isPromotedOrAdStatus(obj, statusTitle, titleSourceName)
        val isEdited = editCount > 0 || !editAt.isNullOrBlank() || (statusTitle?.contains("已编辑") == true)

        val retweetObj = obj["retweeted_status"] as? JsonObject
        var retweeted = retweetObj?.let(::parseStatus)

        val pageInfo = obj["page_info"] as? JsonObject
        val effectiveOwnPageInfo = if (retweeted == null) pageInfo else null

        val isLongArticle = effectiveOwnPageInfo != null && isPageArticle(effectiveOwnPageInfo)
        val articleTitle = effectiveOwnPageInfo?.str("title") ?: effectiveOwnPageInfo?.str("content1")
        val articleUrl = ensureHttps(effectiveOwnPageInfo?.str("page_url").orEmpty())
            .takeIf { isLongArticle && it.isNotBlank() }
        val articleCoverUrl = ensureHttps(
            (effectiveOwnPageInfo?.get("page_pic") as? JsonObject)?.str("url")
                ?: effectiveOwnPageInfo?.str("page_pic")
                ?: "",
        ).takeIf { isLongArticle && it.isNotBlank() }
        val articleSummary = (effectiveOwnPageInfo?.str("content2") ?: effectiveOwnPageInfo?.str("summary"))
            ?.takeIf { isLongArticle && it.isNotBlank() }

        // If ajax/statuses/show hoisted the retweeted status's video/article page_info onto the outer repost,
        // move it onto `retweeted` when missing there and NEVER duplicate it onto the outer repost.
        if (retweeted != null && pageInfo != null) {
            if (isPageArticle(pageInfo) && !retweeted.isLongArticle) {
                val hoistedArticleUrl = ensureHttps(pageInfo.str("page_url").orEmpty()).takeIf { it.isNotBlank() }
                val hoistedCover = ensureHttps(
                    (pageInfo["page_pic"] as? JsonObject)?.str("url")
                        ?: pageInfo.str("page_pic")
                        ?: "",
                ).takeIf { it.isNotBlank() }
                retweeted = retweeted.copy(
                    isLongArticle = true,
                    articleTitle = retweeted.articleTitle ?: pageInfo.str("title") ?: pageInfo.str("content1"),
                    articleUrl = retweeted.articleUrl ?: hoistedArticleUrl,
                    articleCoverUrl = retweeted.articleCoverUrl ?: hoistedCover,
                    articleSummary = retweeted.articleSummary ?: (pageInfo.str("content2") ?: pageInfo.str("summary"))?.takeIf { it.isNotBlank() },
                )
            } else if (retweeted.mediaItems.none { it.type == WeiboMediaType.VIDEO }) {
                val hoistedVideo = extractPageInfoVideo(pageInfo)
                if (hoistedVideo != null) {
                    val hasOtherPics = retweeted.mediaItems.any { it.type != WeiboMediaType.VIDEO }
                    val nextItems = retweeted.mediaItems + hoistedVideo
                    val rtHtml = retweetObj?.str("text").orEmpty()
                    val (cleanRtText, cleanRtLinks) = stripRedundantVideoCardLinks(
                        textPlain = retweeted.textPlain,
                        htmlText = rtHtml,
                        urlStruct = retweetObj?.get("url_struct") as? JsonArray,
                        pageInfo = pageInfo,
                        links = retweeted.links,
                    )
                    retweeted = retweeted.copy(
                        textPlain = cleanRtText,
                        links = cleanRtLinks,
                        mediaItems = nextItems,
                        totalPicCount = maxOf(retweeted.totalPicCount, nextItems.size),
                        hasMixedMedia = retweeted.hasMixedMedia || hasOtherPics,
                    )
                }
            }
        }

        val isLongText = obj["isLongText"]?.jsonPrimitive?.booleanOrNull == true ||
            !obj.str("longTextContent").isNullOrBlank()

        val (rawMediaItems, rawTotalPicCount, hasMixedMedia) = parseMedia(obj, effectiveOwnPageInfo)

        val isTop = (obj["isTop"]?.jsonPrimitive?.intOrNull == 1) ||
            (obj["mblogtype"]?.jsonPrimitive?.intOrNull == 2)
        val visibleType = (obj["visible"] as? JsonObject)?.get("type")?.jsonPrimitive?.intOrNull ?: 0
        val commentManageHint = parseCommentManageHint(obj["comment_manage_info"] as? JsonObject)
        val rawLinks = parseStatusLinks(obj, htmlText, rawTextPlain, fallbackMedia = rawMediaItems)
        val linkImageIds = rawLinks
            .filter { it.isImage }
            .flatMap { it.resolvedImageItems }
            .map { it.id }
            .toSet()
        val suppressRepostMediaGrid = retweeted != null &&
            rawMediaItems.isNotEmpty() &&
            rawLinks.any { it.isImage && it.resolvedImageItems.size > 1 } &&
            rawMediaItems.all { it.id in linkImageIds }
        val mediaItems = if (suppressRepostMediaGrid) emptyList() else rawMediaItems
        val totalPicCount = if (suppressRepostMediaGrid) 0 else rawTotalPicCount
        val (textPlain, links) = if (mediaItems.any { it.type == WeiboMediaType.VIDEO } || rawTextPlain.contains("的微博视频")) {
            stripRedundantVideoCardLinks(
                textPlain = rawTextPlain,
                htmlText = htmlText,
                urlStruct = obj["url_struct"] as? JsonArray,
                pageInfo = effectiveOwnPageInfo ?: pageInfo,
                links = rawLinks,
            )
        } else {
            rawTextPlain to rawLinks
        }

        return WeiboStatus(
            id = id,
            mid = mid,
            mblogid = mblogid,
            createdAt = WeiboTimeFormatter.formatWeiboCreatedAt(createdRaw),
            createdAtEpochMs = WeiboTimeFormatter.parseWeiboEpochMillis(createdRaw) ?: 0L,
            source = cleanHtmlText(obj.str("source").orEmpty()),
            regionName = regionName,
            textPlain = textPlain,
            isLongText = isLongText,
            isLongArticle = isLongArticle,
            articleTitle = articleTitle?.takeIf { isLongArticle && it.isNotBlank() },
            articleUrl = articleUrl,
            articleCoverUrl = articleCoverUrl,
            articleSummary = articleSummary,
            editCount = editCount,
            isEdited = isEdited,
            user = user,
            mediaItems = mediaItems,
            totalPicCount = totalPicCount,
            hasMixedMedia = hasMixedMedia,
            repostsCount = obj["reposts_count"]?.jsonPrimitive?.intOrNull ?: 0,
            commentsCount = obj["comments_count"]?.jsonPrimitive?.intOrNull ?: 0,
            attitudesCount = obj["attitudes_count"]?.jsonPrimitive?.intOrNull ?: 0,
            liked = obj["liked"]?.jsonPrimitive?.booleanOrNull == true,
            favorited = obj["favorited"]?.jsonPrimitive?.booleanOrNull == true,
            retweetedStatus = retweeted,
            commentManageHint = commentManageHint,
            isTop = isTop,
            visibleType = visibleType,
            links = links,
            activityTitle = activityTitle,
            isPromotedOrAd = isPromotedOrAd,
        )
    }

    fun parseUser(userObj: JsonObject?): WeiboUser {
        if (userObj == null) {
            return WeiboUser(uid = "0", screenName = "微博用户")
        }
        val uid = userObj.str("idstr") ?: userObj.str("id") ?: "0"
        val screenName = userObj.str("screen_name") ?: "微博用户"
        val avatar = ensureHttps(
            userObj.str("avatar_large")
                ?: userObj.str("profile_image_url")
                ?: userObj.str("avatar_hd")
                ?: "",
        )
        val avatarOriginal = ensureHttps(
            userObj.str("avatar_hd")
                ?: userObj.str("avatar_large")
                ?: userObj.str("profile_image_url")
                ?: "",
        )
        return WeiboUser(
            uid = uid,
            screenName = screenName,
            avatarUrl = avatar,
            avatarOriginalUrl = avatarOriginal,
            verified = userObj["verified"]?.jsonPrimitive?.booleanOrNull == true,
            verifiedType = userObj["verified_type"]?.jsonPrimitive?.intOrNull ?: -1,
            description = userObj.str("description").orEmpty(),
            ipLocation = userObj.str("ip_location"),
            following = userObj["following"]?.jsonPrimitive?.booleanOrNull,
        )
    }

    private val systemGroupTitles = setOf(
        "全部关注", "最新微博", "未读微博", "特别关注", "好友圈", "悄悄关注", "群微博", "V+微博",
    )

    fun parseGroups(root: JsonObject): List<TimelineGroup> {
        val groupsArray = root["groups"] as? JsonArray ?: return listOf(
            TimelineGroup.DEFAULT_ALL,
            TimelineGroup.DEFAULT_UNREAD,
        )
        val parsed = mutableListOf<TimelineGroup>()
        val seenIds = hashSetOf<String>()

        fun isExcludedSectionOrItem(
            sectionTitle: String,
            cleanTitle: String,
            gid: String?,
            containerId: String?,
        ): Boolean {
            if (sectionTitle.contains("热门") || sectionTitle.contains("推荐") ||
                sectionTitle.contains("发现") || sectionTitle.contains("榜单") ||
                sectionTitle.contains("订阅")
            ) {
                return true
            }
            if (cleanTitle.contains("订阅")) {
                return true
            }
            if (gid?.startsWith("102803") == true || containerId?.startsWith("102803") == true) {
                return true
            }
            return false
        }

        fun addGroup(
            gid: String?,
            title: String?,
            typeHint: String? = null,
            isSystemHint: Boolean = false,
            sectionTitle: String = "",
            containerId: String? = null,
        ) {
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: return
            val cleanId = gid?.trim()?.takeIf { it.isNotEmpty() } ?: cleanTitle
            if (isExcludedSectionOrItem(sectionTitle, cleanTitle, cleanId, containerId)) return
            if (!seenIds.add(cleanId)) return
            val groupType = when {
                cleanTitle.contains("全部关注") || typeHint == "all" -> TimelineGroupType.ALL_FRIENDS
                cleanTitle.contains("未读") || cleanTitle.contains("最新") -> TimelineGroupType.UNREAD
                else -> TimelineGroupType.CUSTOM
            }
            val isSystem = groupType != TimelineGroupType.CUSTOM ||
                isSystemHint ||
                sectionTitle.contains("默认") ||
                sectionTitle.contains("系统") ||
                cleanTitle in systemGroupTitles
            parsed += TimelineGroup(
                gid = cleanId,
                title = cleanTitle,
                type = groupType,
                isHidden = false,
                isSystem = isSystem,
                sortOrder = parsed.size,
            )
        }

        groupsArray.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val sectionTitle = obj.str("title").orEmpty()
            val subGroups = obj["group"] as? JsonArray
            if (subGroups != null && subGroups.isNotEmpty()) {
                subGroups.forEach { sub ->
                    val subObj = sub as? JsonObject ?: return@forEach
                    val containerId = subObj.str("containerid")
                    val gid = subObj.str("gid") ?: subObj.str("list_id") ?: containerId ?: subObj.str("uid")
                    val title = subObj.str("title") ?: subObj.str("name")
                    val isSys = subObj["sysgroup"]?.jsonPrimitive?.intOrNull == 1 ||
                        subObj.str("type").equals("sys", ignoreCase = true)
                    addGroup(
                        gid = gid,
                        title = title,
                        typeHint = subObj.str("type"),
                        isSystemHint = isSys,
                        sectionTitle = sectionTitle,
                        containerId = containerId,
                    )
                }
            } else {
                val containerId = obj.str("containerid")
                val gid = obj.str("gid") ?: obj.str("list_id") ?: containerId ?: obj.str("id")
                val isSys = obj["sysgroup"]?.jsonPrimitive?.intOrNull == 1 ||
                    obj.str("type").equals("sys", ignoreCase = true)
                addGroup(
                    gid = gid,
                    title = obj.str("title") ?: obj.str("name"),
                    typeHint = obj.str("type"),
                    isSystemHint = isSys,
                    sectionTitle = "",
                    containerId = containerId,
                )
            }
        }

        if (parsed.none { it.type == TimelineGroupType.ALL_FRIENDS }) {
            parsed.add(0, TimelineGroup.DEFAULT_ALL)
        }
        if (parsed.none { it.type == TimelineGroupType.UNREAD }) {
            parsed.add(1.coerceAtMost(parsed.size), TimelineGroup.DEFAULT_UNREAD)
        }
        return parsed.mapIndexed { idx, g -> g.copy(sortOrder = idx) }
    }

    fun parseCreatedGroup(root: JsonObject, fallbackName: String): TimelineGroup? {
        val dataObj = root["data"] as? JsonObject
        val candidate = dataObj ?: root
        val gid = candidate.str("idstr")
            ?: candidate.str("gid")
            ?: candidate.str("list_id")
            ?: candidate.str("id_str")
            ?: candidate.str("id")
            ?: root.str("idstr")
            ?: root.str("gid")
            ?: root.str("list_id")
            ?: return null
        val name = candidate.str("name")
            ?: candidate.str("title")
            ?: candidate.str("list_name")
            ?: fallbackName.trim()
        return TimelineGroup(
            gid = gid,
            title = name.ifBlank { fallbackName.trim() },
            type = TimelineGroupType.CUSTOM,
            isHidden = false,
            isSystem = false,
        )
    }

    fun parseProfileCustomGroups(root: JsonObject): List<TimelineGroup> {
        val dataObj = root["data"] as? JsonObject ?: return emptyList()
        val lists = dataObj["lists"] as? JsonArray ?: return emptyList()
        val parsed = mutableListOf<TimelineGroup>()
        val seenIds = hashSetOf<String>()
        lists.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val gid = obj.str("idstr") ?: obj.str("gid") ?: obj.str("list_id") ?: obj.str("id") ?: return@forEach
            val name = obj.str("name") ?: obj.str("title") ?: return@forEach
            val mode = obj.str("mode").orEmpty()
            if (gid == "0" || mode.equals("system", ignoreCase = true) || name.contains("订阅")) return@forEach
            if (!seenIds.add(gid)) return@forEach
            parsed += TimelineGroup(
                gid = gid,
                title = name,
                type = TimelineGroupType.CUSTOM,
                isHidden = false,
                isSystem = false,
                sortOrder = parsed.size,
            )
        }
        return parsed
    }

    fun parseUserGroupIds(root: JsonObject): List<String> {
        val dataArr = root["data"] as? JsonArray ?: return emptyList()
        return dataArr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val gid = obj.str("idstr") ?: obj.str("list_id") ?: obj.str("gid") ?: obj.str("id")
            gid?.trim()?.takeIf { it.isNotEmpty() && it != "0" }
        }.distinct()
    }

    fun parseHotSearch(root: JsonObject): List<HotSearchItem> {
        val dataObj = root["data"] as? JsonObject ?: return emptyList()
        val list = mutableListOf<HotSearchItem>()

        (dataObj["hotgov"] as? JsonObject)?.let { gov ->
            val word = gov.str("word") ?: gov.str("note")
            if (!word.isNullOrBlank()) {
                val url = gov.str("url").orEmpty()
                list += HotSearchItem(
                    rank = 0,
                    word = word,
                    labelDesc = gov.str("icon_desc").orEmpty().ifBlank { "置顶" },
                    mid = gov.str("mid"),
                    mblogid = mblogUrlRegex.find(url)?.groupValues?.getOrNull(1),
                )
            }
        }

        val entries = (dataObj["realtime"] as? JsonArray)
            ?: (dataObj["band_list"] as? JsonArray)
            ?: return list
        var nextRank = 1
        entries.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val isAdFlag = obj.str("is_ad")?.trim()
            if (isAdFlag == "1" || isAdFlag.equals("true", ignoreCase = true) ||
                obj.str("ad_channel")?.isNotBlank() == true
            ) {
                return@forEach
            }
            val word = obj.str("word") ?: obj.str("note") ?: return@forEach
            val rawMeta = obj.str("num")?.trim().orEmpty()
                .ifBlank { obj.str("hot_num")?.trim().orEmpty() }
                .ifBlank { obj.str("description")?.trim().orEmpty() }
            val url = obj.str("url").orEmpty()
            list += HotSearchItem(
                rank = nextRank++,
                word = word,
                hotValueText = formatCountText(rawMeta),
                labelDesc = obj.str("label_name").orEmpty()
                    .ifBlank { obj.str("icon_desc").orEmpty() }
                    .ifBlank { obj.str("small_icon_desc").orEmpty() },
                mid = obj.str("mid"),
                mblogid = mblogUrlRegex.find(url)?.groupValues?.getOrNull(1),
            )
        }
        return list
    }

    private fun parseMedia(
        status: JsonObject,
        pageInfo: JsonObject?,
    ): Triple<List<WeiboMediaItem>, Int, Boolean> {
        val items = mutableListOf<WeiboMediaItem>()
        var hasPhoto = false
        var hasVideoOrLive = false

        // 1. Prefer mix_media_info.items when present (contains mixed photo + video/livephoto in exact order)
        val mixItems = (status["mix_media_info"] as? JsonObject)?.get("items") as? JsonArray
        if (mixItems != null && mixItems.isNotEmpty()) {
            mixItems.forEachIndexed { idx, el ->
                val itemObj = el as? JsonObject ?: return@forEachIndexed
                val rawType = itemObj.str("type").orEmpty().lowercase()
                val dataObj = itemObj["data"] as? JsonObject ?: itemObj
                val dataType = dataObj.str("type").orEmpty().lowercase()
                val dataObjType = dataObj.str("object_type").orEmpty().lowercase()
                val isMixVideo = rawType == "video" ||
                    dataType == "video" ||
                    dataObjType == "video" ||
                    dataObj["media_info"] is JsonObject
                val id = itemObj.str("id") ?: dataObj.str("pic_id") ?: "mix_$idx"
                if (isMixVideo) {
                    val mediaInfo = dataObj["media_info"] as? JsonObject
                    val thumb = extractMixVideoThumb(
                        itemObj = itemObj,
                        dataObj = dataObj,
                        mediaInfo = mediaInfo,
                        status = status,
                        itemId = id,
                    )
                    val bundle = extractVideoStreams(
                        mediaInfo = mediaInfo,
                        urls = (dataObj["urls"] as? JsonObject) ?: (mediaInfo?.get("urls") as? JsonObject),
                        pageInfo = dataObj,
                    )
                    val videoUrl = bundle.qualities.firstOrNull { !it.label.contains("HEVC", ignoreCase = true) }?.url
                        ?: bundle.qualities.firstOrNull()?.url
                    val videoObjectId = dataObj.nonBlankStr("object_id")
                        ?: itemObj.nonBlankStr("object_id")
                        ?: mediaInfo?.nonBlankStr("media_id")
                    val duration = formatDuration(extractDurationSeconds(mediaInfo, dataObj))
                    val pagePicObj = (dataObj["page_pic"] as? JsonObject) ?: (itemObj["page_pic"] as? JsonObject)
                    val picInfoObj = dataObj["pic_info"] as? JsonObject
                    val picMiddleObj = (picInfoObj?.get("pic_big") as? JsonObject)
                        ?: (picInfoObj?.get("pic_middle") as? JsonObject)
                        ?: (picInfoObj?.get("pic_small") as? JsonObject)
                    val width = pagePicObj?.get("width")?.jsonPrimitive?.intOrNull
                        ?: picMiddleObj?.get("width")?.jsonPrimitive?.intOrNull
                        ?: mediaInfo?.get("width")?.jsonPrimitive?.intOrNull
                        ?: 0
                    val height = pagePicObj?.get("height")?.jsonPrimitive?.intOrNull
                        ?: picMiddleObj?.get("height")?.jsonPrimitive?.intOrNull
                        ?: mediaInfo?.get("height")?.jsonPrimitive?.intOrNull
                        ?: 0
                    if (thumb.isNotBlank() || videoUrl != null) {
                        hasVideoOrLive = true
                        items += WeiboMediaItem(
                            id = id,
                            type = WeiboMediaType.VIDEO,
                            thumbnailUrl = thumb,
                            largeUrl = thumb,
                            originalUrl = thumb,
                            videoUrl = videoUrl,
                            videoQualities = bundle.qualities,
                            videoSubtitles = bundle.subtitles,
                            videoObjectId = videoObjectId,
                            durationText = duration,
                            width = width,
                            height = height,
                        )
                    }
                } else {
                    val parsedPic = parsePicObject(id, dataObj, rawType)
                    if (parsedPic != null) {
                        if (parsedPic.type == WeiboMediaType.LIVE_PHOTO) hasVideoOrLive = true else hasPhoto = true
                        items += parsedPic
                    }
                }
            }
        }

        // 2. Fallback to m.weibo.cn `pics` array
        if (items.isEmpty()) {
            val pics = status["pics"] as? JsonArray
            pics?.forEachIndexed { idx, el ->
                val picObj = el as? JsonObject ?: return@forEachIndexed
                val pid = picObj.str("pid") ?: "pic_$idx"
                val typeStr = picObj.str("type").orEmpty()
                if (typeStr.equals("video", ignoreCase = true) ||
                    picObj["media_info"] is JsonObject ||
                    picObj["page_info"] is JsonObject
                ) {
                    val videoItem = extractPageInfoVideo((picObj["page_info"] as? JsonObject) ?: picObj)
                    if (videoItem != null) {
                        val fallbackThumb = ensureHttps(
                            (picObj["large"] as? JsonObject)?.str("url")
                                ?: picObj.str("url")
                                ?: "",
                        )
                        val effectiveThumb = videoItem.thumbnailUrl.ifBlank { fallbackThumb }
                        hasVideoOrLive = true
                        items += videoItem.copy(
                            id = if (videoItem.id == "page_video") pid else videoItem.id,
                            thumbnailUrl = effectiveThumb,
                            largeUrl = effectiveThumb,
                            originalUrl = effectiveThumb,
                        )
                    }
                } else {
                    val parsed = parsePicObject(pid, picObj, typeStr)
                    if (parsed != null) {
                        if (parsed.type == WeiboMediaType.LIVE_PHOTO) hasVideoOrLive = true else hasPhoto = true
                        items += parsed
                    }
                }
            }
        }

        // 3. Fallback to weibo.com/ajax `pic_infos` map ordered by `pic_ids`
        if (items.isEmpty()) {
            val picInfos = status["pic_infos"] as? JsonObject
            if (picInfos != null && picInfos.isNotEmpty()) {
                val picIds = (status["pic_ids"] as? JsonArray)
                    ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
                    .orEmpty()
                val keys = if (picIds.isNotEmpty()) picIds else picInfos.keys.toList()
                for (key in keys) {
                    val info = picInfos[key] as? JsonObject ?: continue
                    val parsed = parsePicObject(key, info, info.str("type").orEmpty())
                    if (parsed != null) {
                        if (parsed.type == WeiboMediaType.LIVE_PHOTO) hasVideoOrLive = true else hasPhoto = true
                        items += parsed
                    }
                }
            }
        }

        // 4. Video in page_info (when not already included by mix_media_info)
        // Note: `weibo.com/ajax/statuses/show` uses `type="11"` + `object_type="video"` + `media_info`.
        if (items.none { it.type == WeiboMediaType.VIDEO }) {
            val pageVideo = extractPageInfoVideo(pageInfo)
            if (pageVideo != null) {
                val pagePicPid = (pageInfo?.get("page_pic") as? JsonObject)?.nonBlankStr("pid")
                val pageThumbStem = urlFileStem(pageVideo.thumbnailUrl)
                val matchIdx = items.indexOfFirst { existing ->
                    existing.type == WeiboMediaType.IMAGE && (
                        (!pagePicPid.isNullOrBlank() && (existing.id == pagePicPid || existing.thumbnailUrl.contains(pagePicPid) || existing.largeUrl.contains(pagePicPid))) ||
                            (!pageThumbStem.isNullOrBlank() && (urlFileStem(existing.thumbnailUrl) == pageThumbStem || urlFileStem(existing.largeUrl) == pageThumbStem))
                        )
                }
                hasVideoOrLive = true
                if (matchIdx >= 0) {
                    val replacedPic = items[matchIdx]
                    val resolvedThumb = pageVideo.thumbnailUrl.ifBlank { replacedPic.largeUrl.ifBlank { replacedPic.thumbnailUrl } }
                    items[matchIdx] = pageVideo.copy(
                        thumbnailUrl = resolvedThumb,
                        largeUrl = resolvedThumb,
                        originalUrl = resolvedThumb,
                        width = if (pageVideo.width > 0) pageVideo.width else replacedPic.width,
                        height = if (pageVideo.height > 0) pageVideo.height else replacedPic.height,
                    )
                    hasPhoto = items.any { it.type == WeiboMediaType.IMAGE || it.type == WeiboMediaType.GIF }
                } else {
                    items += pageVideo
                }
            }
        }

        val picIdsCount = (status["pic_ids"] as? JsonArray)?.size ?: 0
        val picNum = status["pic_num"]?.jsonPrimitive?.intOrNull ?: 0
        val totalCount = maxOf(items.size, picNum, picIdsCount)
        val hasMixedMedia = (status["is_show_mixed"]?.jsonPrimitive?.booleanOrNull == true) ||
            (hasPhoto && hasVideoOrLive) ||
            (mixItems != null && mixItems.size > 1 && items.map { it.type }.distinct().size > 1)

        return Triple(items, totalCount, hasMixedMedia)
    }

    private fun extractMixVideoThumb(
        itemObj: JsonObject,
        dataObj: JsonObject,
        mediaInfo: JsonObject?,
        status: JsonObject,
        itemId: String,
    ): String {
        val dataPagePicObj = dataObj["page_pic"] as? JsonObject
        val itemPagePicObj = itemObj["page_pic"] as? JsonObject
        val mediaPagePicObj = mediaInfo?.get("page_pic") as? JsonObject
        val picInfoObj = dataObj["pic_info"] as? JsonObject
        val picInfoUrl = (picInfoObj?.get("pic_big") as? JsonObject)?.nonBlankStr("url")
            ?: (picInfoObj?.get("pic_middle") as? JsonObject)?.nonBlankStr("url")
            ?: (picInfoObj?.get("pic_small") as? JsonObject)?.nonBlankStr("url")
            ?: (picInfoObj?.get("large") as? JsonObject)?.nonBlankStr("url")
            ?: (picInfoObj?.get("bmiddle") as? JsonObject)?.nonBlankStr("url")
            ?: picInfoObj?.nonBlankStr("url")

        val directCandidate = dataPagePicObj?.nonBlankStr("url")
            ?: dataObj.nonBlankStr("page_pic")
            ?: itemPagePicObj?.nonBlankStr("url")
            ?: itemObj.nonBlankStr("page_pic")
            ?: picInfoUrl
            ?: dataObj.nonBlankStr("pic")
            ?: dataObj.nonBlankStr("cover_image")
            ?: dataObj.nonBlankStr("cover_image_phone")
            ?: mediaInfo?.nonBlankStr("cover_image")
            ?: mediaPagePicObj?.nonBlankStr("url")
            ?: mediaInfo?.nonBlankStr("page_pic")
            ?: mediaInfo?.nonBlankStr("pic")
            ?: (dataObj["bmiddle"] as? JsonObject)?.nonBlankStr("url")
            ?: (dataObj["large"] as? JsonObject)?.nonBlankStr("url")
            ?: (dataObj["original"] as? JsonObject)?.nonBlankStr("url")

        if (!directCandidate.isNullOrBlank()) {
            return ensureHttps(directCandidate)
        }

        val candidateIds = listOfNotNull(
            dataObj.nonBlankStr("pic_id"),
            itemObj.nonBlankStr("pic_id"),
            dataPagePicObj?.nonBlankStr("pid"),
            itemId.takeIf { it.isNotBlank() && !it.startsWith("mix_") },
        )
        val picInfos = status["pic_infos"] as? JsonObject
        if (picInfos != null) {
            for (cid in candidateIds) {
                val info = picInfos[cid] as? JsonObject ?: continue
                val parsed = parsePicObject(cid, info, info.str("type").orEmpty())
                if (parsed != null && parsed.thumbnailUrl.isNotBlank()) {
                    return parsed.thumbnailUrl
                }
            }
        }
        val pics = status["pics"] as? JsonArray
        if (pics != null) {
            for (el in pics) {
                val picObj = el as? JsonObject ?: continue
                val pid = picObj.nonBlankStr("pid")
                if (pid != null && pid in candidateIds) {
                    val u = (picObj["large"] as? JsonObject)?.nonBlankStr("url") ?: picObj.nonBlankStr("url")
                    if (!u.isNullOrBlank()) return ensureHttps(u)
                }
            }
        }
        return ""
    }

    private fun urlFileStem(url: String): String? {
        if (url.isBlank()) return null
        return url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.').takeIf { it.isNotBlank() }
    }

    private fun parsePicObject(id: String, obj: JsonObject, typeHint: String): WeiboMediaItem? {
        val bmiddle = (obj["bmiddle"] as? JsonObject)?.str("url")
        val largeObj = obj["large"] as? JsonObject
        val mw2000Obj = obj["mw2000"] as? JsonObject
        val originalObj = obj["original"] as? JsonObject
        val largestObj = obj["largest"] as? JsonObject
        val thumb = ensureHttps(
            bmiddle
                ?: (obj["thumbnail"] as? JsonObject)?.str("url")
                ?: obj.str("url")
                ?: largeObj?.str("url")
                ?: "",
        )
        val high = ensureHttps(
            mw2000Obj?.str("url")
                ?: largeObj?.str("url")
                ?: originalObj?.str("url")
                ?: largestObj?.str("url")
                ?: obj.str("url")
                ?: thumb,
        )
        val original = ensureHttps(
            largestObj?.str("url")
                ?: mw2000Obj?.str("url")
                ?: originalObj?.str("url")
                ?: high,
        )
        if (thumb.isBlank() && high.isBlank() && original.isBlank()) return null

        val liveVideoUrl = ensureHttps(
            obj.str("video")
                ?: obj.str("videoSrc")
                ?: "",
        ).takeIf { it.isNotBlank() }

        val type = when {
            typeHint.equals("livephoto", ignoreCase = true) || liveVideoUrl != null -> WeiboMediaType.LIVE_PHOTO
            typeHint.equals("gif", ignoreCase = true) || original.contains(".gif", ignoreCase = true) -> WeiboMediaType.GIF
            else -> WeiboMediaType.IMAGE
        }
        val geoObj = obj["geo"] as? JsonObject
        val width = largestObj?.get("width")?.jsonPrimitive?.intOrNull
            ?: originalObj?.get("width")?.jsonPrimitive?.intOrNull
            ?: largeObj?.get("width")?.jsonPrimitive?.intOrNull
            ?: geoObj?.get("width")?.jsonPrimitive?.intOrNull
            ?: obj["width"]?.jsonPrimitive?.intOrNull
            ?: 0
        val height = largestObj?.get("height")?.jsonPrimitive?.intOrNull
            ?: originalObj?.get("height")?.jsonPrimitive?.intOrNull
            ?: largeObj?.get("height")?.jsonPrimitive?.intOrNull
            ?: geoObj?.get("height")?.jsonPrimitive?.intOrNull
            ?: obj["height"]?.jsonPrimitive?.intOrNull
            ?: 0
        return WeiboMediaItem(
            id = id,
            type = type,
            thumbnailUrl = thumb.ifBlank { high },
            largeUrl = high.ifBlank { original.ifBlank { thumb } },
            originalUrl = toUntouchedOriginalUrl(original.ifBlank { high.ifBlank { thumb } }, type),
            videoUrl = liveVideoUrl,
            width = width,
            height = height,
        )
    }

    /**
     * `sinaimg.cn/oslarge/` returns HTTP 200 with a silently downscaled 690px (`mw690`) image on modern CDN.
     * True full-resolution originals live under `/large/` (matching Weibo web `largest.url` and legacy Share `UB.O0000O0o`).
     */
    private fun toUntouchedOriginalUrl(url: String, type: WeiboMediaType): String {
        if (type != WeiboMediaType.IMAGE && type != WeiboMediaType.LIVE_PHOTO) return url
        return sinaimgSizeSegmentRegex.replace(url) { m -> "${m.groupValues[1]}large/" }
    }

    private val sinaimgSizeSegmentRegex = Regex(
        """^(https://[A-Za-z0-9.\-]*sinaimg\.cn/)(?:thumb\d+|thumbnail|bmiddle|small|square|mw\d+|orj\d+|large|oslarge|woriginal|wap\d+|crop\.[^/]+|middle|original|largest)/""",
    )

    private data class VideoQualityCandidate(
        val label: String,
        val url: String,
        val rank: Int,
        val isHevc: Boolean,
        val bitrate: Long,
    )

    private fun extractVideoStreams(
        mediaInfo: JsonObject?,
        urls: JsonObject?,
        pageInfo: JsonObject? = null,
    ): VideoStreamBundle {
        val candidates = mutableListOf<VideoQualityCandidate>()
        val subtitles = mutableListOf<VideoSubtitleTrack>()
        val seenVideoUrls = hashSetOf<String>()
        val seenSubtitleUrls = hashSetOf<String>()

        fun isSubtitleEntry(rawLabel: String, mime: String, protocol: String, url: String): Boolean {
            val l = rawLabel.lowercase()
            val m = mime.lowercase()
            val p = protocol.lowercase()
            val path = url.substringBefore('?').lowercase()
            return l.contains("subtitle") ||
                l.contains("caption") ||
                l.contains("字幕") ||
                l.startsWith("sub_") ||
                l.contains("_sub") ||
                m.startsWith("text/") ||
                m.contains("vtt") ||
                m.contains("srt") ||
                m.contains("subrip") ||
                m.contains("subtitle") ||
                m.contains("ttml") ||
                m.contains("ass") ||
                m.contains("ssa") ||
                p.contains("subtitle") ||
                path.endsWith(".vtt") ||
                path.endsWith(".srt") ||
                path.endsWith(".ass") ||
                path.endsWith(".ssa") ||
                path.endsWith(".ttml") ||
                path.contains("subtitle")
        }

        fun isNonVideoStream(rawLabel: String, mime: String, url: String): Boolean {
            val l = rawLabel.lowercase()
            val m = mime.lowercase()
            val path = url.substringBefore('?').lowercase()
            if (m.contains("audio") || m.contains("image")) return true
            if (m.isNotBlank() &&
                !m.contains("video") &&
                !m.contains("mpegurl") &&
                !m.contains("mp4") &&
                !m.contains("octet-stream")
            ) {
                return true
            }
            if (l.contains("audio") || l.contains("thumb") || l.contains("sprite") ||
                l.contains("scrubber") || l.contains("cover") || l.contains("poster")
            ) {
                return true
            }
            return path.endsWith(".flv") ||
                path.endsWith(".m4a") ||
                path.endsWith(".mp3") ||
                path.endsWith(".aac") ||
                path.endsWith(".jpg") ||
                path.endsWith(".jpeg") ||
                path.endsWith(".png") ||
                path.endsWith(".webp") ||
                path.endsWith(".json") ||
                path.endsWith(".xml")
        }

        fun addSubtitle(rawLabel: String, langHint: String, rawUrl: String?, mime: String) {
            val safe = ensureHttps(rawUrl.orEmpty())
            if (!safe.startsWith("https://") || !seenSubtitleUrls.add(canonicalSubtitleKey(safe))) return
            val (lang, friendly) = classifySubtitleTrack(rawLabel, langHint, safe)
            subtitles += VideoSubtitleTrack(
                label = friendly,
                language = lang,
                url = safe,
                mimeType = mime,
            )
        }

        fun addVideoCandidate(
            rawLabel: String,
            rawUrl: String?,
            qualityIndex: Int = 0,
            width: Int = 0,
            height: Int = 0,
            fps: Int = 0,
            codec: String = "",
            mime: String = "",
            protocol: String = "",
            bitrate: Long = 0L,
            subtitleLangHint: String = "",
        ) {
            val safe = ensureHttps(rawUrl.orEmpty())
            if (!safe.startsWith("https://")) return
            if (isSubtitleEntry(rawLabel, mime, protocol, safe)) {
                addSubtitle(rawLabel, subtitleLangHint, safe, mime)
                return
            }
            if (protocol.equals("dash", ignoreCase = true) &&
                !safe.substringBefore('?').endsWith(".mpd", ignoreCase = true)
            ) {
                return
            }
            if (isNonVideoStream(rawLabel, mime, safe)) return
            if (!seenVideoUrls.add(safe)) return

            val lowerLabel = rawLabel.lowercase()
            val lowerCodec = codec.lowercase()
            val isHevc = lowerCodec.contains("hevc") ||
                lowerCodec.contains("265") ||
                lowerCodec.contains("hvc1") ||
                lowerCodec.contains("hev1") ||
                lowerLabel.contains("hevc") ||
                lowerLabel.contains("265")

            val minDim = if (width > 0 && height > 0) minOf(width, height) else 0
            val baseRank = when {
                qualityIndex >= 2000 || minDim >= 2000 || lowerLabel.contains("4k") || lowerLabel.contains("2160") -> 2160
                qualityIndex >= 1400 || minDim >= 1400 || lowerLabel.contains("2k") || lowerLabel.contains("1440") -> 1440
                qualityIndex >= 1000 || minDim >= 1000 || lowerLabel.contains("1080") -> 1080
                qualityIndex >= 700 || minDim >= 700 || lowerLabel.contains("720") -> 720
                qualityIndex >= 500 || minDim >= 500 || lowerLabel.contains("540") -> 540
                qualityIndex >= 400 || minDim >= 400 || lowerLabel.contains("480") ||
                    lowerLabel.contains("hd") || lowerLabel.contains("高清") -> 480
                qualityIndex > 0 || minDim > 0 || lowerLabel.contains("360") ||
                    lowerLabel.contains("ld") || lowerLabel.contains("sd") ||
                    lowerLabel.contains("标清") || lowerLabel.contains("流畅") -> 360
                else -> 400
            }

            val is60Fps = fps >= 50 ||
                lowerLabel.contains("1080p60") ||
                lowerLabel.contains("720p60") ||
                lowerLabel.contains("60fps") ||
                lowerLabel.contains("60帧")

            val resolutionName = when (baseRank) {
                2160 -> "4K"
                1440 -> "2K"
                1080 -> "1080P"
                720 -> "720P"
                540 -> "540P"
                480 -> "480P"
                360 -> "360P"
                else -> rawLabel.trim().ifBlank { "默认" }
            }
            val finalLabel = buildString {
                append(resolutionName)
                if (is60Fps && !resolutionName.contains("60帧")) append(" 60帧")
                if (isHevc) append(" (HEVC)")
            }
            val effectiveRank = baseRank + if (is60Fps) 10 else 0
            candidates += VideoQualityCandidate(
                label = finalLabel,
                url = safe,
                rank = effectiveRank,
                isHevc = isHevc,
                bitrate = bitrate,
            )
        }

        fun scanPlaybackList(playbackList: JsonArray?) {
            playbackList?.forEach { el ->
                val pb = el as? JsonObject ?: return@forEach
                val playInfo = pb["play_info"] as? JsonObject ?: return@forEach
                val meta = pb["meta"] as? JsonObject
                val url = playInfo.str("url") ?: return@forEach
                val mime = playInfo.str("mime").orEmpty()
                val protocol = playInfo.str("protocol").orEmpty()
                val rawLabel = meta?.nonBlankStr("label")
                    ?: meta?.nonBlankStr("quality_label")
                    ?: meta?.nonBlankStr("quality_desc")
                    ?: meta?.nonBlankStr("display_name")
                    ?: playInfo.nonBlankStr("label")
                    ?: playInfo.nonBlankStr("quality_desc")
                    ?: playInfo.nonBlankStr("quality_label")
                    ?: ""
                val subtitleLangHint = listOfNotNull(
                    meta?.nonBlankStr("language"),
                    meta?.nonBlankStr("lang"),
                    meta?.nonBlankStr("lan"),
                    meta?.nonBlankStr("quality_desc"),
                    meta?.nonBlankStr("display_name"),
                    playInfo.nonBlankStr("language"),
                    playInfo.nonBlankStr("lang"),
                    playInfo.nonBlankStr("lan"),
                    playInfo.nonBlankStr("quality_desc"),
                ).distinct().joinToString(" ")
                val codec = playInfo.str("video_codec")
                    ?: playInfo.str("video_codecs")
                    ?: meta?.str("video_codec")
                    ?: meta?.str("video_codecs")
                    ?: ""
                val qIndex = meta?.get("quality_index")?.jsonPrimitive?.intOrNull
                    ?: meta?.get("quality_group")?.jsonPrimitive?.intOrNull
                    ?: playInfo["quality_index"]?.jsonPrimitive?.intOrNull
                    ?: 0
                val width = playInfo["width"]?.jsonPrimitive?.intOrNull
                    ?: meta?.get("width")?.jsonPrimitive?.intOrNull
                    ?: 0
                val height = playInfo["height"]?.jsonPrimitive?.intOrNull
                    ?: meta?.get("height")?.jsonPrimitive?.intOrNull
                    ?: 0
                val fps = playInfo["fps"]?.jsonPrimitive?.intOrNull
                    ?: meta?.get("fps")?.jsonPrimitive?.intOrNull
                    ?: 0
                val bitrate = playInfo["bitrate"]?.jsonPrimitive?.longOrNull
                    ?: meta?.get("bitrate")?.jsonPrimitive?.longOrNull
                    ?: 0L
                addVideoCandidate(
                    rawLabel = rawLabel,
                    rawUrl = url,
                    qualityIndex = qIndex,
                    width = width,
                    height = height,
                    fps = fps,
                    codec = codec,
                    mime = mime,
                    protocol = protocol,
                    bitrate = bitrate,
                    subtitleLangHint = subtitleLangHint,
                )
            }
        }

        fun scanSubtitleArray(arr: JsonArray?) {
            arr?.forEach { el ->
                when (el) {
                    is JsonObject -> {
                        val subUrl = el.nonBlankStr("url")
                            ?: el.nonBlankStr("srt_url")
                            ?: el.nonBlankStr("vtt_url")
                            ?: el.nonBlankStr("subtitle_url")
                        val lang = el.nonBlankStr("language")
                            ?: el.nonBlankStr("lang")
                            ?: el.nonBlankStr("lan")
                            ?: el.nonBlankStr("locale")
                            ?: el.nonBlankStr("language_code")
                            ?: ""
                        val label = el.nonBlankStr("language_desc")
                            ?: el.nonBlankStr("lan_doc")
                            ?: el.nonBlankStr("display_name")
                            ?: el.nonBlankStr("title")
                            ?: el.nonBlankStr("label")
                            ?: el.nonBlankStr("name")
                            ?: el.nonBlankStr("desc")
                            ?: lang
                        val mime = el.nonBlankStr("mime").orEmpty()
                        addSubtitle(label, lang, subUrl, mime)
                    }
                    is JsonPrimitive -> addSubtitle("", "", el.content, "")
                    else -> Unit
                }
            }
        }

        fun scanUrlsObject(urlsObj: JsonObject?) {
            urlsObj?.forEach { (key, valEl) ->
                val url = runCatching { valEl.jsonPrimitive.content }.getOrNull() ?: return@forEach
                addVideoCandidate(rawLabel = key, rawUrl = url)
            }
        }

        val mediaPb = mediaInfo?.get("playback_list") as? JsonArray
        val pagePb = pageInfo?.get("playback_list") as? JsonArray
        scanPlaybackList(mediaPb)
        if (pagePb != null && pagePb !== mediaPb) {
            scanPlaybackList(pagePb)
        }

        val pageUrls = urls
        val mediaUrls = mediaInfo?.get("urls") as? JsonObject
        scanUrlsObject(pageUrls)
        if (mediaUrls != null && mediaUrls !== pageUrls) {
            scanUrlsObject(mediaUrls)
        }

        addVideoCandidate("2160P", mediaInfo?.str("mp4_2160p_mp4") ?: urls?.str("mp4_2160p_mp4"), qualityIndex = 2160)
        addVideoCandidate("1440P", mediaInfo?.str("mp4_1440p_mp4") ?: urls?.str("mp4_1440p_mp4"), qualityIndex = 1440)
        addVideoCandidate("1080P", mediaInfo?.str("mp4_1080p_mp4") ?: urls?.str("mp4_1080p_mp4"), qualityIndex = 1080)
        addVideoCandidate("720P", mediaInfo?.str("mp4_720p_mp4") ?: urls?.str("mp4_720p_mp4"), qualityIndex = 720)
        addVideoCandidate("480P", mediaInfo?.str("mp4_hd_url") ?: mediaInfo?.str("stream_url_hd") ?: urls?.str("mp4_hd_mp4"), qualityIndex = 480)
        addVideoCandidate("360P", mediaInfo?.str("mp4_sd_url") ?: mediaInfo?.str("stream_url") ?: urls?.str("mp4_ld_mp4"), qualityIndex = 360)

        scanSubtitleArray(mediaInfo?.get("subtitle_list") as? JsonArray)
        scanSubtitleArray(mediaInfo?.get("subtitles") as? JsonArray)
        scanSubtitleArray(pageInfo?.get("subtitle_list") as? JsonArray)
        scanSubtitleArray(pageInfo?.get("subtitles") as? JsonArray)

        val dedupedQualities = candidates
            .sortedWith(
                compareBy<VideoQualityCandidate> { it.isHevc }
                    .thenByDescending { it.rank }
                    .thenByDescending { it.bitrate },
            )
            .distinctBy { it.label }
            .map { VideoQualityOption(label = it.label, url = it.url) }

        val sortedRawSubtitles = subtitles.sortedBy {
            when {
                it.language == "zh" -> 0
                it.language.startsWith("zh-") || it.language == "bilingual" -> 1
                else -> 2
            }
        }
        val labelCounts = hashMapOf<String, Int>()
        val sortedSubtitles = sortedRawSubtitles.map { track ->
            val count = (labelCounts[track.label] ?: 0) + 1
            labelCounts[track.label] = count
            if (count == 1) track else track.copy(label = "${track.label} ($count)")
        }
        return VideoStreamBundle(
            qualities = dedupedQualities,
            subtitles = sortedSubtitles,
        )
    }

    internal fun canonicalSubtitleKey(url: String): String =
        url.substringBefore('?').lowercase()

    internal fun classifySubtitleTrack(rawLabel: String, langHint: String, url: String): Pair<String, String> {
        fun detectFromText(text: String): Pair<String, String>? {
            val lower = text.lowercase()
            if (lower.isBlank()) return null
            val tokens = subtitleTokenSplitRegex.split(lower).filter { it.isNotBlank() }.toSet()

            val hasHant = "cht" in tokens || "hant" in tokens || "tw" in tokens || "hk" in tokens ||
                lower.contains("繁体") || lower.contains("繁體")
            val hasZh = hasHant || "zh" in tokens || "cn" in tokens || "chs" in tokens ||
                "hans" in tokens || "chi" in tokens || "zho" in tokens || "cmn" in tokens ||
                lower.contains("中文") || lower.contains("简体") || lower.contains("簡體") ||
                lower.contains("国语") || lower.contains("普通话") ||
                lower.contains("中英") || lower.contains("中日") || lower.contains("中韩") ||
                lower.contains("chinese") || lower.contains("mandarin")
            val hasEn = "en" in tokens || "eng" in tokens || "us" in tokens || "uk" in tokens ||
                lower.contains("英文") || lower.contains("英语") || lower.contains("中英") ||
                lower.contains("english")
            val hasJa = "ja" in tokens || "jp" in tokens || "jpn" in tokens ||
                lower.contains("日文") || lower.contains("日语") || lower.contains("中日") ||
                lower.contains("japanese")
            val hasKo = "ko" in tokens || "kr" in tokens || "kor" in tokens ||
                lower.contains("韩文") || lower.contains("韩语") || lower.contains("中韩") ||
                lower.contains("korean")
            val hasFr = "fr" in tokens || "fra" in tokens || "fre" in tokens ||
                lower.contains("法文") || lower.contains("法语") || lower.contains("french")
            val hasDe = "de" in tokens || "deu" in tokens || "ger" in tokens ||
                lower.contains("德文") || lower.contains("德语") || lower.contains("german")
            val hasEs = "es" in tokens || "spa" in tokens ||
                lower.contains("西语") || lower.contains("西班牙语") || lower.contains("spanish")
            val hasRu = "ru" in tokens || "rus" in tokens ||
                lower.contains("俄文") || lower.contains("俄语") || lower.contains("russian")
            val hasPt = "pt" in tokens || "por" in tokens ||
                lower.contains("葡语") || lower.contains("葡萄牙语") || lower.contains("portuguese")
            val hasTh = "th" in tokens || "tha" in tokens ||
                lower.contains("泰语") || lower.contains("泰文") || lower.contains("thai")
            val hasVi = "vi" in tokens || "vie" in tokens ||
                lower.contains("越南语") || lower.contains("越语") || lower.contains("vietnamese")
            val hasAr = "ar" in tokens || "ara" in tokens ||
                lower.contains("阿拉伯语") || lower.contains("arabic")
            val hasYue = "yue" in tokens || lower.contains("粤语") || lower.contains("廣東話") || lower.contains("cantonese")
            val hasBilingual = "bilingual" in tokens || "dual" in tokens ||
                lower.contains("双语") || lower.contains("雙語")

            // Bilingual combinations MUST be checked before single-language Chinese.
            return when {
                hasZh && hasEn -> "zh-en" to "中英双语"
                hasZh && hasJa -> "zh-ja" to "中日双语"
                hasZh && hasKo -> "zh-ko" to "中韩双语"
                hasBilingual -> "bilingual" to "双语字幕"
                hasYue -> "yue" to "粤语字幕"
                hasJa -> "ja" to "日文字幕"
                hasKo -> "ko" to "韩文字幕"
                hasEn -> "en" to "英文字幕"
                hasFr -> "fr" to "法文字幕"
                hasDe -> "de" to "德文字幕"
                hasEs -> "es" to "西语字幕"
                hasRu -> "ru" to "俄文字幕"
                hasPt -> "pt" to "葡语字幕"
                hasTh -> "th" to "泰语字幕"
                hasVi -> "vi" to "越语字幕"
                hasAr -> "ar" to "阿语字幕"
                hasHant -> "zh-hant" to "繁体中文"
                hasZh -> "zh" to "中文字幕"
                else -> null
            }
        }

        val primaryText = "$langHint $rawLabel".trim()
        detectFromText(primaryText)?.let { return it }

        // Only inspect URL path filename and label/lang query params — NEVER the host domain (.cn).
        val withoutFragment = url.substringBefore('#')
        val withoutSchemeAndHost = withoutFragment
            .substringAfter("://", "")
            .substringAfter('/', "")
        val pathPart = withoutSchemeAndHost.substringBefore('?')
        val fileName = pathPart.substringAfterLast('/').substringBeforeLast('.')
        val queryPart = withoutSchemeAndHost.substringAfter('?', "")
        val queryHints = if (queryPart.isNotBlank()) {
            queryPart.split('&').mapNotNull { kv ->
                val key = kv.substringBefore('=').lowercase()
                val value = kv.substringAfter('=', "")
                if (key == "label" || key == "lang" || key == "language" || key == "lan") value else null
            }
        } else {
            emptyList()
        }
        val urlHintText = (listOf(fileName) + queryHints).filter { it.isNotBlank() }.joinToString(" ")
        detectFromText(urlHintText)?.let { return it }

        val cleanRawLabel = rawLabel.trim()
        val fallbackLabel = if (cleanRawLabel.isNotBlank() && !genericSubtitleLabelRegex.matches(cleanRawLabel)) {
            cleanRawLabel
        } else {
            "外挂字幕"
        }
        return langHint.trim().lowercase() to fallbackLabel
    }

    fun parseVideoComponentPlayInfo(root: JsonObject): VideoStreamBundle {
        val dataObj = root["data"] as? JsonObject
        val comp = (dataObj?.get("Component_Play_Playinfo") as? JsonObject) ?: dataObj ?: root
        return extractVideoStreams(
            mediaInfo = comp,
            urls = comp["urls"] as? JsonObject,
            pageInfo = comp,
        )
    }

    internal fun cleanHtmlText(raw: String): String {
        if (raw.isBlank()) return ""
        WeiboEmojiRegistry.registerFromHtml(raw)
        return raw
            .replace(emojiImgRegex) { m -> m.groupValues[1].ifEmpty { m.groupValues[2] } }
            .replace("<br />", "\n")
            .replace("<br/>", "\n")
            .replace("<br>", "\n")
            .replace(htmlTagRegex, "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .trim()
    }

    internal fun ensureHttps(url: String): String {
        val trimmed = url.trim()
        return when {
            trimmed.startsWith("//") -> "https:$trimmed"
            trimmed.startsWith("http://") -> "https://${trimmed.removePrefix("http://")}"
            else -> trimmed
        }
    }

    private fun preserveInlineImageLinksInHtml(html: String): String {
        if (html.isBlank()) return html
        return html.replace(inlineImgAnchorRegex) { match ->
            " ${ensureHttps(match.groupValues[1])} "
        }
    }

    private fun extractDurationSeconds(mediaInfo: JsonObject?, pageInfo: JsonObject? = null): Int? {
        fun JsonElement?.positiveSeconds(): Int? {
            if (this !is JsonPrimitive) return null
            val raw = runCatching { this.doubleOrNull }.getOrNull() ?: return null
            if (!raw.isFinite() || raw <= 0.0) return null
            return raw.roundToInt().coerceAtLeast(1)
        }
        val firstPlayInfo = (mediaInfo?.get("playback_list") as? JsonArray)
            ?.firstOrNull()
            ?.let { (it as? JsonObject)?.get("play_info") as? JsonObject }
        return mediaInfo?.get("duration").positiveSeconds()
            ?: mediaInfo?.get("duration_s").positiveSeconds()
            ?: pageInfo?.get("duration").positiveSeconds()
            ?: firstPlayInfo?.get("duration").positiveSeconds()
    }

    private fun formatDuration(seconds: Int?): String? {
        if (seconds == null || seconds <= 0) return null
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) {
            "%d:%02d:%02d".format(h, m, s)
        } else {
            "%d:%02d".format(m, s)
        }
    }

    private fun formatCountText(raw: String): String {
        val n = raw.toLongOrNull() ?: return raw
        return when {
            n >= 10000 -> "%.1f万".format(n / 10000.0)
            n > 0 -> n.toString()
            else -> ""
        }
    }

    private fun JsonObject.str(key: String): String? {
        val el: JsonElement = this[key] ?: return null
        return runCatching { el.jsonPrimitive.content }.getOrNull()
    }

    fun parseStatusDetail(root: JsonObject): WeiboStatus? {
        val dataObj = root["data"] as? JsonObject
        val target = when {
            dataObj != null && (dataObj.containsKey("mid") || dataObj.containsKey("id") || dataObj.containsKey("idstr")) -> dataObj
            root.containsKey("mid") || root.containsKey("id") || root.containsKey("idstr") -> root
            else -> null
        } ?: return null
        return parseStatus(target)
    }

    fun parseLongTextContent(root: JsonObject): String? {
        val dataObj = root["data"] as? JsonObject
        val raw = dataObj?.str("longTextContent")
            ?: root.str("longTextContent")
            ?: (dataObj?.get("longText") as? JsonObject)?.str("longTextContent")
            ?: return null
        return cleanHtmlText(raw).takeIf { it.isNotBlank() }
    }

    fun parseCommentsPage(root: JsonObject): WeiboCommentPage {
        val dataEl = root["data"]
        val dataObj = dataEl as? JsonObject
        val rawArray = when {
            dataEl is JsonArray -> dataEl
            dataObj?.get("data") is JsonArray -> dataObj["data"] as JsonArray
            root["comments"] is JsonArray -> root["comments"] as JsonArray
            else -> null
        }

        val comments = rawArray?.mapNotNull { el ->
            (el as? JsonObject)?.let(::parseComment)
        }.orEmpty()

        val maxId = root.str("max_id_str")
            ?: root.str("max_id")
            ?: dataObj?.str("max_id_str")
            ?: dataObj?.str("max_id")
        val maxIdType = root["max_id_type"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("max_id_type")?.jsonPrimitive?.intOrNull
            ?: 0
        val totalCount = root["total_number"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("total_number")?.jsonPrimitive?.intOrNull
            ?: comments.size
        val filterHint = root.str("tips")
            ?: dataObj?.str("tips")
            ?: (root["filter_group"] as? JsonArray)?.firstOrNull()?.let { el ->
                (el as? JsonObject)?.str("title")
            }?.takeIf { it.contains("精选") || it.contains("筛选") }

        val hasMore = !maxId.isNullOrBlank() && maxId != "0" && comments.isNotEmpty()
        return WeiboCommentPage(
            comments = comments,
            maxId = maxId,
            maxIdType = maxIdType,
            totalCount = totalCount,
            hasMore = hasMore,
            filterHint = filterHint?.takeIf { it.isNotBlank() },
        )
    }

    fun parseSubCommentsPage(root: JsonObject): WeiboCommentPage = parseCommentsPage(root)

    private data class CommentPicExtraction(
        val picItem: WeiboMediaItem?,
        val stripUrls: List<String>,
    )

    private fun parseComment(obj: JsonObject): WeiboComment? {
        val id = obj.str("idstr") ?: obj.str("id") ?: obj.str("mid") ?: return null
        val mid = obj.str("mid") ?: id
        val user = parseUser(obj["user"] as? JsonObject)
        val htmlText = obj.str("text").orEmpty()
        WeiboEmojiRegistry.registerFromHtml(htmlText)
        val rawExplicit = obj.str("text_raw")
        val textPlain = if (rawExplicit != null) {
            cleanHtmlText(rawExplicit)
        } else {
            cleanHtmlText(preserveInlineImageLinksInHtml(htmlText))
        }
        val createdRaw = obj.str("created_at").orEmpty()

        val regionName = normalizeCommentIpLocation(
            regionName = obj.str("region_name"),
            source = obj.str("source"),
            userIp = user.ipLocation,
        )

        val subArray = obj["comments"] as? JsonArray
        val subComments = subArray?.mapNotNull { el ->
            (el as? JsonObject)?.let(::parseComment)
        }.orEmpty()
        val totalSub = obj["total_number"]?.jsonPrimitive?.intOrNull
            ?: subComments.size

        val replyCommentObj = obj["reply_comment"] as? JsonObject
        val replyToName = replyCommentObj
            ?.let { rc -> (rc["user"] as? JsonObject)?.str("screen_name") }
            ?: obj.str("reply_original_text")?.takeIf { it.isNotBlank() }

        val extraction = extractCommentPic(
            commentId = id,
            obj = obj,
            htmlText = htmlText,
            textRaw = rawExplicit,
            replyCommentObj = replyCommentObj,
        )
        val picItem = extraction.picItem
        val allLinks = parseUrlStruct(obj["url_struct"] as? JsonArray)
        val stripNormalized = extraction.stripUrls.map { ensureHttps(it).lowercase() }.toSet()
        val commentLinks = if (picItem != null) {
            allLinks.filter { link ->
                !link.isImage && ensureHttps(link.shortUrl).lowercase() !in stripNormalized
            }
        } else {
            allLinks
        }

        val finalCommentText = if (picItem != null) {
            stripCommentPictureLinks(
                textPlain = textPlain,
                htmlText = htmlText,
                stripUrls = extraction.stripUrls,
                protectedNonImageLinks = commentLinks,
            )
        } else {
            textPlain
        }

        val likeCount = obj["like_counts"]?.jsonPrimitive?.intOrNull
            ?: obj["like_count"]?.jsonPrimitive?.intOrNull
            ?: 0

        return WeiboComment(
            id = id,
            mid = mid,
            createdAt = WeiboTimeFormatter.formatWeiboCreatedAt(createdRaw),
            createdAtEpochMs = WeiboTimeFormatter.parseWeiboEpochMillis(createdRaw) ?: 0L,
            source = cleanHtmlText(obj.str("source").orEmpty()),
            regionName = regionName,
            textPlain = finalCommentText,
            user = user,
            likeCount = likeCount,
            liked = obj["liked"]?.jsonPrimitive?.booleanOrNull == true,
            totalSubCommentsCount = totalSub,
            subComments = subComments,
            replyToUserName = replyToName,
            picItem = picItem,
            links = commentLinks,
        )
    }

    private fun extractCommentPic(
        commentId: String,
        obj: JsonObject,
        htmlText: String,
        textRaw: String? = null,
        replyCommentObj: JsonObject? = null,
    ): CommentPicExtraction {
        var resolvedPic: WeiboMediaItem? = null
        val ownTextSource = "${textRaw.orEmpty()}\n$htmlText"
        val hasOwnPicMarker = ownTextSource.contains("评论配图") ||
            ownTextSource.contains("查看图片") ||
            ownTextSource.contains("sinaimg.cn", ignoreCase = true)
        val replyPicKeys = collectReplyCommentPicKeys(replyCommentObj)

        // 1. Direct `pic` object (`m.weibo.cn` and `weibo.com/ajax`)
        val picObj = obj["pic"] as? JsonObject
        if (picObj != null) {
            val pid = picObj.str("pid") ?: "cmt_pic_$commentId"
            resolvedPic = parsePicObject(pid, picObj, picObj.str("type").orEmpty())
            if (resolvedPic == null && !picObj.str("pid").isNullOrBlank()) {
                val cleanPid = picObj.str("pid")!!
                resolvedPic = WeiboMediaItem(
                    id = cleanPid,
                    type = WeiboMediaType.IMAGE,
                    thumbnailUrl = "https://wx1.sinaimg.cn/orj360/$cleanPid.jpg",
                    largeUrl = "https://wx1.sinaimg.cn/large/$cleanPid.jpg",
                    originalUrl = toUntouchedOriginalUrl("https://wx1.sinaimg.cn/large/$cleanPid.jpg", WeiboMediaType.IMAGE),
                )
            }
        }

        // 2. Top-level `pic_infos` map on comment
        if (resolvedPic == null) {
            val topPicInfos = obj["pic_infos"] as? JsonObject
            if (topPicInfos != null && topPicInfos.isNotEmpty()) {
                for ((key, valEl) in topPicInfos) {
                    val info = valEl as? JsonObject ?: continue
                    val parsed = parsePicObject(key, info, info.str("type").orEmpty())
                    if (parsed != null) {
                        resolvedPic = parsed
                        break
                    }
                }
            }
        }

        // 3. Always scan `url_struct` so image-related short_url / ori_url / long_url are collected for stripping,
        // but only promote a `url_struct` entry to `resolvedPic` when this comment's own text references it
        // (avoids echoing a replied-to comment's attachment onto a plain-text reply).
        val stripUrls = linkedSetOf<String>()
        val urlStruct = obj["url_struct"] as? JsonArray
        urlStruct?.forEach { el ->
            val uObj = el as? JsonObject ?: return@forEach
            val shortUrlRaw = uObj.str("short_url").orEmpty().trim()
            val shortUrlHttps = ensureHttps(shortUrlRaw)
            val oriUrl = ensureHttps(uObj.str("ori_url").orEmpty())
            val longUrl = ensureHttps(uObj.str("long_url").orEmpty())
            val title = uObj.str("url_title").orEmpty()
            val urlTypePic = uObj.str("url_type_pic").orEmpty()
            val structPicInfos = uObj["pic_infos"] as? JsonObject
            val structPicIds = (uObj["pic_ids"] as? JsonArray)
                ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
                .orEmpty()

            var structPic: WeiboMediaItem? = null
            if (structPicInfos != null && structPicInfos.isNotEmpty()) {
                for ((key, valEl) in structPicInfos) {
                    val info = valEl as? JsonObject ?: continue
                    val parsed = parsePicObject(key, info, info.str("type").orEmpty())
                    if (parsed != null) {
                        structPic = parsed
                        break
                    }
                }
            } else if (structPicIds.isNotEmpty()) {
                val pid = structPicIds.first().trim()
                if (pid.isNotEmpty()) {
                    structPic = WeiboMediaItem(
                        id = pid,
                        type = WeiboMediaType.IMAGE,
                        thumbnailUrl = "https://wx1.sinaimg.cn/orj360/$pid.jpg",
                        largeUrl = "https://wx1.sinaimg.cn/large/$pid.jpg",
                        originalUrl = toUntouchedOriginalUrl("https://wx1.sinaimg.cn/large/$pid.jpg", WeiboMediaType.IMAGE),
                    )
                }
            }

            val isCommentPicStruct = structPic != null ||
                title.contains("评论配图") ||
                title.contains("查看图片") ||
                urlTypePic.contains("photo", ignoreCase = true) ||
                urlTypePic.contains("pic", ignoreCase = true) ||
                oriUrl.contains("sinaimg.cn", ignoreCase = true) ||
                longUrl.contains("sinaimg.cn", ignoreCase = true) ||
                (resolvedPic != null && (oriUrl.contains(resolvedPic!!.id) || longUrl.contains(resolvedPic!!.id)))

            if (isCommentPicStruct) {
                if (shortUrlRaw.isNotBlank()) stripUrls += shortUrlRaw
                if (shortUrlHttps.isNotBlank()) stripUrls += shortUrlHttps
                if (oriUrl.isNotBlank()) stripUrls += oriUrl
                if (longUrl.isNotBlank()) stripUrls += longUrl
                val referencedInOwnText = hasOwnPicMarker ||
                    (shortUrlRaw.isNotBlank() && ownTextSource.contains(shortUrlRaw, ignoreCase = true)) ||
                    (shortUrlHttps.isNotBlank() && ownTextSource.contains(shortUrlHttps, ignoreCase = true))
                if (resolvedPic == null && referencedInOwnText) {
                    resolvedPic = structPic ?: run {
                        val targetUrl = oriUrl.ifBlank { longUrl }
                        if (targetUrl.startsWith("https://")) {
                            WeiboMediaItem(
                                id = "cmt_struct_$commentId",
                                type = if (targetUrl.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                                thumbnailUrl = targetUrl,
                                largeUrl = targetUrl,
                                originalUrl = targetUrl,
                            )
                        } else {
                            null
                        }
                    }
                }
            }
        }

        // 4. Fallback `sinaimg.cn` link in HTML text (`评论配图`)
        val hrefMatch = commentImgHrefRegex.find(htmlText) ?: inlineImgAnchorRegex.find(htmlText)
        if (hrefMatch != null) {
            val imgUrl = ensureHttps(hrefMatch.groupValues[1])
            if (imgUrl.startsWith("https://")) {
                stripUrls += imgUrl
                if (resolvedPic == null) {
                    resolvedPic = WeiboMediaItem(
                        id = "cmt_href_$commentId",
                        type = if (imgUrl.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                        thumbnailUrl = imgUrl,
                        largeUrl = imgUrl,
                        originalUrl = imgUrl,
                    )
                }
            }
        }

        if (resolvedPic != null && replyPicKeys.isNotEmpty() && !hasOwnPicMarker) {
            val resolvedKeys = mediaKeysForDedupe(resolvedPic!!)
            if (resolvedKeys.any { it in replyPicKeys }) {
                resolvedPic = null
            }
        }

        return CommentPicExtraction(
            picItem = resolvedPic,
            stripUrls = stripUrls.toList(),
        )
    }

    private fun collectReplyCommentPicKeys(replyObj: JsonObject?): Set<String> {
        if (replyObj == null) return emptySet()
        val keys = linkedSetOf<String>()
        fun addUrlKey(url: String?) {
            val stem = url?.substringBefore('?')?.substringAfterLast('/')?.substringBeforeLast('.')?.trim()
            if (!stem.isNullOrBlank()) keys += stem
        }
        (replyObj["pic"] as? JsonObject)?.let { p ->
            p.str("pid")?.takeIf { it.isNotBlank() }?.let { keys += it }
            addUrlKey(p.str("url"))
            addUrlKey((p["large"] as? JsonObject)?.str("url"))
            addUrlKey((p["original"] as? JsonObject)?.str("url"))
        }
        (replyObj["pic_infos"] as? JsonObject)?.forEach { (k, v) ->
            if (k.isNotBlank()) keys += k
            val info = v as? JsonObject
            addUrlKey((info?.get("large") as? JsonObject)?.str("url"))
            addUrlKey((info?.get("original") as? JsonObject)?.str("url"))
        }
        (replyObj["url_struct"] as? JsonArray)?.forEach { el ->
            val u = el as? JsonObject ?: return@forEach
            (u["pic_ids"] as? JsonArray)?.forEach { pidEl ->
                runCatching { pidEl.jsonPrimitive.content }.getOrNull()?.takeIf { it.isNotBlank() }?.let { keys += it }
            }
            (u["pic_infos"] as? JsonObject)?.keys?.forEach { if (it.isNotBlank()) keys += it }
            addUrlKey(u.str("ori_url"))
            addUrlKey(u.str("long_url"))
        }
        return keys
    }

    private fun mediaKeysForDedupe(item: WeiboMediaItem): Set<String> {
        val keys = linkedSetOf<String>()
        if (item.id.isNotBlank()) keys += item.id
        listOf(item.thumbnailUrl, item.largeUrl, item.originalUrl).forEach { url ->
            val stem = url.substringBefore('?').substringAfterLast('/').substringBeforeLast('.').trim()
            if (stem.isNotBlank()) keys += stem
        }
        return keys
    }

    private fun stripCommentPictureLinks(
        textPlain: String,
        htmlText: String,
        stripUrls: List<String>,
        protectedNonImageLinks: List<WeiboLinkItem>,
    ): String {
        var cleaned = textPlain
        for (rawUrl in stripUrls) {
            if (rawUrl.isBlank()) continue
            val httpsUrl = ensureHttps(rawUrl)
            val httpUrl = "http://${httpsUrl.removePrefix("https://")}"
            cleaned = cleaned
                .replace(rawUrl, "", ignoreCase = true)
                .replace(httpsUrl, "", ignoreCase = true)
                .replace(httpUrl, "", ignoreCase = true)
        }
        cleaned = cleaned.replace(sinaImgUrlRegex, "")

        // Fallback for `weibo.com/ajax/statuses/buildComments` when `pic` is present, `url_struct`
        // omits the pic entry, and `text_raw` appends a trailing `http://t.cn/xxxx` rendered in HTML as `评论配图`.
        val nonPicHtmlLinkCount = htmlAnchorRegex.findAll(htmlText).count { m ->
            val attrs = m.groupValues[1]
            val inner = cleanHtmlText(m.groupValues[2])
            val href = ensureHttps(hrefAttrRegex.find(attrs)?.groupValues?.getOrNull(1).orEmpty())
            val isMention = inner.startsWith("@") || href.contains("/n/", ignoreCase = true)
            val isTopic = (inner.startsWith("#") && inner.endsWith("#")) || href.contains("/k/", ignoreCase = true)
            val isPicLink = href.contains("sinaimg.cn", ignoreCase = true) ||
                inner.contains("评论配图") ||
                inner.contains("查看图片") ||
                attrs.contains("comment_pic", ignoreCase = true)
            href.startsWith("https://") && !isMention && !isTopic && !isPicLink
        }
        val protectedShortUrls = protectedNonImageLinks.map { ensureHttps(it.shortUrl).lowercase() }.toSet()
        val remainingUnprotectedWebLinks = (nonPicHtmlLinkCount - protectedShortUrls.size).coerceAtLeast(0)
        val candidateTCns = tCnUrlRegex.findAll(cleaned)
            .filter { ensureHttps(it.value).lowercase() !in protectedShortUrls }
            .toList()
        if (candidateTCns.isNotEmpty()) {
            val toRemove = if (remainingUnprotectedWebLinks == 0) {
                candidateTCns
            } else if (candidateTCns.size > remainingUnprotectedWebLinks) {
                candidateTCns.takeLast(candidateTCns.size - remainingUnprotectedWebLinks)
            } else {
                emptyList()
            }
            for (match in toRemove.asReversed()) {
                cleaned = cleaned.removeRange(match.range)
            }
        }

        cleaned = cleaned
            .replace(Regex("""\s*(?:评论配图|查看图片)\s*$"""), "")
            .replace("评论配图", "")
            .replace("查看图片", "")
            .replace(Regex("[ \\t]{2,}"), " ")
            .trim()
        return cleaned
    }

    private fun normalizeCommentIpLocation(
        regionName: String?,
        source: String?,
        userIp: String?,
    ): String? {
        val raw = regionName?.takeIf { it.isNotBlank() }
            ?: source?.takeIf { it.isNotBlank() }
            ?: userIp?.takeIf { it.isNotBlank() }
            ?: return null
        val cleaned = cleanHtmlText(raw).removePrefix("来自").trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    fun parseEditHistory(root: JsonObject): List<WeiboEditHistoryItem> {
        val dataObj = root["data"] as? JsonObject
        val array = (root["statuses"] as? JsonArray)
            ?: (dataObj?.get("statuses") as? JsonArray)
            ?: (root["data"] as? JsonArray)
            ?: (dataObj?.get("list") as? JsonArray)
            ?: return emptyList()

        val rawItems = array.mapNotNull { it as? JsonObject }
        val total = rawItems.size
        return rawItems.mapIndexed { idx, obj ->
            val version = obj["version"]?.jsonPrimitive?.intOrNull ?: (total - idx)
            val editedAt = WeiboTimeFormatter.formatExactDateTime(obj.str("edit_at") ?: obj.str("created_at") ?: "")
            val text = cleanHtmlText(
                obj.str("longTextContent")
                    ?: obj.str("text_raw")
                    ?: obj.str("text")
                    ?: "",
            )
            val picCount = (obj["pic_ids"] as? JsonArray)?.size
                ?: obj["pic_num"]?.jsonPrimitive?.intOrNull
                ?: (obj["pics"] as? JsonArray)?.size
                ?: 0
            WeiboEditHistoryItem(
                version = version,
                editedAt = editedAt,
                textPlain = text,
                picCount = picCount,
            )
        }
    }

    fun parseRepostsPage(root: JsonObject, currentPage: Int): WeiboRepostPage {
        val dataObj = root["data"] as? JsonObject
        val array = (dataObj?.get("data") as? JsonArray)
            ?: (dataObj?.get("statuses") as? JsonArray)
            ?: (root["reposts"] as? JsonArray)
            ?: (root["statuses"] as? JsonArray)
            ?: (root["data"] as? JsonArray)
            ?: return WeiboRepostPage(reposts = emptyList(), nextPage = currentPage + 1, hasMore = false)

        val reposts = array.mapNotNull { (it as? JsonObject)?.let(::parseStatus) }.distinctBy { it.mid }
        val total = root["total_number"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("total_number")?.jsonPrimitive?.intOrNull
            ?: reposts.size
        val maxPage = dataObj?.get("max")?.jsonPrimitive?.intOrNull ?: root["max"]?.jsonPrimitive?.intOrNull
        val hasMore = reposts.isNotEmpty() && (maxPage == null || currentPage < maxPage)
        return WeiboRepostPage(
            reposts = reposts,
            nextPage = currentPage + 1,
            totalCount = total,
            hasMore = hasMore,
        )
    }

    fun parseLikesPage(root: JsonObject, currentPage: Int): WeiboLikeUsersPage {
        val dataObj = root["data"] as? JsonObject
        val array = (dataObj?.get("data") as? JsonArray)
            ?: (dataObj?.get("users") as? JsonArray)
            ?: (root["users"] as? JsonArray)
            ?: (root["data"] as? JsonArray)
            ?: return WeiboLikeUsersPage(users = emptyList(), nextPage = currentPage + 1, hasMore = false)

        val users = array.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val userObj = (obj["user"] as? JsonObject) ?: obj
            parseUser(userObj)
        }.distinctBy { it.uid }

        val total = root["total_number"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("total_number")?.jsonPrimitive?.intOrNull
            ?: users.size
        val maxPage = dataObj?.get("max")?.jsonPrimitive?.intOrNull ?: root["max"]?.jsonPrimitive?.intOrNull
        val hasMore = users.isNotEmpty() && (maxPage == null || currentPage < maxPage)
        return WeiboLikeUsersPage(
            users = users,
            nextPage = currentPage + 1,
            totalCount = total,
            hasMore = hasMore,
        )
    }

    fun parseArticleContent(
        rawBody: String,
        fallbackTitle: String,
        articleUrl: String,
    ): WeiboArticleDetail {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("{")) {
            val root = runCatching { jsonParser.parseToJsonElement(trimmed) as? JsonObject }.getOrNull()
            val dataObj = (root?.get("data") as? JsonObject) ?: root
            if (dataObj != null) {
                val title = cleanHtmlText(dataObj.str("title").orEmpty()).ifBlank { fallbackTitle }
                val summary = cleanHtmlText(dataObj.str("summary").orEmpty())
                val cover = ensureHttps(dataObj.str("cover_img").orEmpty()).takeIf { it.isNotBlank() }
                val userObj = dataObj["userinfo"] as? JsonObject ?: dataObj["user"] as? JsonObject
                val authorName = userObj?.str("screen_name").orEmpty()
                val publishTime = dataObj.str("create_at").orEmpty()
                val htmlContent = dataObj.str("content").orEmpty()
                val blocks = extractHtmlArticleBlocks(htmlContent)
                return WeiboArticleDetail(
                    title = title,
                    summary = summary,
                    coverUrl = cover,
                    authorName = authorName,
                    publishTime = publishTime,
                    blocks = if (blocks.isNotEmpty()) blocks else listOf(ArticleBlock.Paragraph(cleanHtmlText(htmlContent).ifBlank { summary })),
                    articleUrl = articleUrl,
                )
            }
        }

        val pageTitle = articleHeadingRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText)
            ?.takeIf { it.isNotBlank() }
            ?: titleTagRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let(::cleanHtmlText)
                ?.takeIf { it.isNotBlank() }
            ?: fallbackTitle
        val bodyScope = extractHtmlArticleScope(trimmed)
        val blocks = extractHtmlArticleBlocks(bodyScope)
        val cover = blocks.filterIsInstance<ArticleBlock.Image>().firstOrNull()?.url
        return WeiboArticleDetail(
            title = pageTitle,
            coverUrl = cover,
            blocks = if (blocks.isNotEmpty()) blocks else listOf(ArticleBlock.Paragraph(cleanHtmlText(bodyScope).take(4000))),
            articleUrl = articleUrl,
        )
    }

    private fun extractHtmlArticleScope(html: String): String {
        val markerIdx = html.indexOf("WB_editor_iframe")
        if (markerIdx >= 0) return html.substring(markerIdx)
        val articleIdx = html.indexOf("<article", ignoreCase = true)
        if (articleIdx >= 0) return html.substring(articleIdx)
        return html
    }

    private fun extractHtmlArticleBlocks(html: String): List<ArticleBlock> {
        if (html.isBlank()) return emptyList()
        val blocks = mutableListOf<ArticleBlock>()
        articleParaOrImgRegex.findAll(html).forEach { match ->
            val pContent = match.groups[1]?.value
            val imgSrc = match.groups[2]?.value
            val headingContent = match.groups[3]?.value

            when {
                !headingContent.isNullOrBlank() -> {
                    val text = cleanHtmlText(headingContent)
                    if (text.isNotBlank()) blocks += ArticleBlock.Heading(text)
                }
                !imgSrc.isNullOrBlank() -> {
                    val safeUrl = ensureHttps(imgSrc)
                    if (safeUrl.startsWith("https://")) blocks += ArticleBlock.Image(url = safeUrl)
                }
                !pContent.isNullOrBlank() -> {
                    imgSrcRegex.findAll(pContent).forEach { imgMatch ->
                        val src = ensureHttps(imgMatch.groupValues[1])
                        if (src.startsWith("https://")) blocks += ArticleBlock.Image(url = src)
                    }
                    val text = cleanHtmlText(pContent)
                    if (text.isNotBlank()) blocks += ArticleBlock.Paragraph(text)
                }
            }
        }
        return blocks
    }

    private fun isPageArticle(pageInfo: JsonObject?): Boolean {
        if (pageInfo == null) return false
        val pageType = pageInfo.str("type")
        val pageObjType = pageInfo.str("object_type")
        val pageUrl = pageInfo.str("page_url").orEmpty()
        return pageType.equals("article", ignoreCase = true) ||
            pageObjType.equals("article", ignoreCase = true) ||
            pageUrl.contains("ttarticle", ignoreCase = true)
    }

    private fun extractPageInfoVideo(pageInfo: JsonObject?): WeiboMediaItem? {
        if (pageInfo == null || isPageArticle(pageInfo)) return null
        val pageType = pageInfo.str("type")
        val pageObjType = pageInfo.str("object_type")
        val isPageVideo = pageType.equals("video", ignoreCase = true) ||
            pageObjType.equals("video", ignoreCase = true) ||
            pageType == "11" ||
            pageInfo["media_info"] is JsonObject
        if (!isPageVideo) return null
        val pagePicObj = pageInfo["page_pic"] as? JsonObject
        val thumb = ensureHttps(
            pagePicObj?.str("url")
                ?: pageInfo.str("page_pic")
                ?: "",
        )
        val mediaInfo = pageInfo["media_info"] as? JsonObject
        val picInfoObj = pageInfo["pic_info"] as? JsonObject
        val picCandidate = (picInfoObj?.get("pic_big") as? JsonObject)
            ?: (picInfoObj?.get("pic_middle") as? JsonObject)
            ?: (picInfoObj?.get("pic_small") as? JsonObject)
        val firstPlayInfo = (mediaInfo?.get("playback_list") as? JsonArray)
            ?.firstOrNull()
            ?.let { (it as? JsonObject)?.get("play_info") as? JsonObject }
        val width = mediaInfo?.get("video_width")?.jsonPrimitive?.intOrNull
            ?: mediaInfo?.get("width")?.jsonPrimitive?.intOrNull
            ?: firstPlayInfo?.get("width")?.jsonPrimitive?.intOrNull
            ?: pagePicObj?.get("width")?.jsonPrimitive?.intOrNull
            ?: picCandidate?.get("width")?.jsonPrimitive?.intOrNull
            ?: 0
        val height = mediaInfo?.get("video_height")?.jsonPrimitive?.intOrNull
            ?: mediaInfo?.get("height")?.jsonPrimitive?.intOrNull
            ?: firstPlayInfo?.get("height")?.jsonPrimitive?.intOrNull
            ?: pagePicObj?.get("height")?.jsonPrimitive?.intOrNull
            ?: picCandidate?.get("height")?.jsonPrimitive?.intOrNull
            ?: 0
        val urls = (pageInfo["urls"] as? JsonObject) ?: (mediaInfo?.get("urls") as? JsonObject)
        val bundle = extractVideoStreams(mediaInfo = mediaInfo, urls = urls, pageInfo = pageInfo)
        val videoUrl = bundle.qualities.firstOrNull { !it.label.contains("HEVC", ignoreCase = true) }?.url
            ?: bundle.qualities.firstOrNull()?.url
        val videoObjectId = pageInfo.nonBlankStr("object_id") ?: mediaInfo?.nonBlankStr("media_id")
        if (thumb.isBlank() && videoUrl == null) return null
        return WeiboMediaItem(
            id = pageInfo.str("object_id") ?: "page_video",
            type = WeiboMediaType.VIDEO,
            thumbnailUrl = thumb,
            largeUrl = thumb,
            originalUrl = thumb,
            videoUrl = videoUrl,
            videoQualities = bundle.qualities,
            videoSubtitles = bundle.subtitles,
            videoObjectId = videoObjectId,
            durationText = formatDuration(extractDurationSeconds(mediaInfo, pageInfo)),
            width = width,
            height = height,
        )
    }

    private fun stripRedundantVideoCardLinks(
        textPlain: String,
        htmlText: String,
        urlStruct: JsonArray?,
        pageInfo: JsonObject?,
        links: List<WeiboLinkItem>,
    ): Pair<String, List<WeiboLinkItem>> {
        val pageUrl = ensureHttps(pageInfo?.str("page_url").orEmpty())
        val objectId = pageInfo?.str("object_id").orEmpty()
        val stripUrls = linkedSetOf<String>()
        val stripLabels = linkedSetOf<String>()
        val protectedShortUrls = hashSetOf<String>()

        urlStruct?.forEach { el ->
            val uObj = el as? JsonObject ?: return@forEach
            val shortUrlRaw = uObj.str("short_url").orEmpty().trim()
            val shortUrlHttps = ensureHttps(shortUrlRaw)
            val oriUrl = ensureHttps(uObj.str("ori_url") ?: uObj.str("long_url") ?: "")
            val title = uObj.str("url_title").orEmpty()
            val objType = uObj.str("object_type").orEmpty()
            val urlTypePic = uObj.str("url_type_pic").orEmpty()

            val isVideoCardStruct = title.contains("的微博视频") ||
                title.contains("微博视频") ||
                title.contains("秒拍视频") ||
                objType.equals("video", ignoreCase = true) ||
                urlTypePic.contains("video", ignoreCase = true) ||
                oriUrl.contains("video.weibo.com", ignoreCase = true) ||
                oriUrl.contains("/tv/show/", ignoreCase = true) ||
                (pageUrl.isNotBlank() && (oriUrl == pageUrl || shortUrlHttps == pageUrl)) ||
                (objectId.isNotBlank() && (oriUrl.contains(objectId) || pageUrl.contains(objectId)))

            if (isVideoCardStruct) {
                if (shortUrlRaw.isNotBlank()) stripUrls += shortUrlRaw
                if (shortUrlHttps.isNotBlank()) stripUrls += shortUrlHttps
                if (oriUrl.isNotBlank()) stripUrls += oriUrl
                if (title.contains("微博视频") || title.contains("秒拍视频")) {
                    stripLabels += title.trim()
                }
            } else if (shortUrlHttps.isNotBlank()) {
                protectedShortUrls += shortUrlHttps.lowercase()
            }
        }

        var videoHtmlAnchors = 0
        var nonVideoHtmlLinks = 0
        htmlAnchorRegex.findAll(htmlText).forEach { m ->
            val attrs = m.groupValues[1]
            val inner = cleanHtmlText(m.groupValues[2])
            val href = ensureHttps(hrefAttrRegex.find(attrs)?.groupValues?.getOrNull(1).orEmpty())
            val dataUrl = ensureHttps(dataUrlAttrRegex.find(attrs)?.groupValues?.getOrNull(1).orEmpty())
            val isMention = inner.startsWith("@") || href.contains("/n/", ignoreCase = true)
            val isTopic = (inner.startsWith("#") && inner.endsWith("#")) || href.contains("/k/", ignoreCase = true)
            if (isMention || isTopic) return@forEach

            val isVideoAnchor = inner.contains("微博视频") ||
                inner.contains("秒拍视频") ||
                href.contains("video.weibo.com", ignoreCase = true) ||
                href.contains("/tv/show/", ignoreCase = true) ||
                (objectId.isNotBlank() && href.contains(objectId))

            if (isVideoAnchor) {
                videoHtmlAnchors++
                if (dataUrl.isNotBlank()) stripUrls += dataUrl
                if (href.contains("t.cn", ignoreCase = true) || href.contains("video.weibo.com", ignoreCase = true)) {
                    stripUrls += href
                }
                if (inner.contains("微博视频") || inner.contains("秒拍视频")) {
                    stripLabels += inner.trim()
                }
            } else if (href.startsWith("https://")) {
                nonVideoHtmlLinks++
            }
        }

        var cleaned = textPlain
        for (rawUrl in stripUrls) {
            if (rawUrl.isBlank()) continue
            val httpsUrl = ensureHttps(rawUrl)
            val httpUrl = "http://${httpsUrl.removePrefix("https://")}"
            cleaned = cleaned
                .replace(rawUrl, "", ignoreCase = true)
                .replace(httpsUrl, "", ignoreCase = true)
                .replace(httpUrl, "", ignoreCase = true)
        }

        // Fallback if url_struct omitted the video short_url while text_raw still carries it
        val candidateTCns = tCnUrlRegex.findAll(cleaned)
            .filter { ensureHttps(it.value).lowercase() !in protectedShortUrls }
            .toList()
        if (candidateTCns.isNotEmpty() && videoHtmlAnchors > 0) {
            val remainingUnprotectedWebLinks = (nonVideoHtmlLinks - protectedShortUrls.size).coerceAtLeast(0)
            val toRemove = if (remainingUnprotectedWebLinks == 0) {
                candidateTCns.takeLast(minOf(videoHtmlAnchors, candidateTCns.size))
            } else if (candidateTCns.size > remainingUnprotectedWebLinks) {
                candidateTCns.takeLast(candidateTCns.size - remainingUnprotectedWebLinks)
            } else {
                emptyList()
            }
            for (match in toRemove.asReversed()) {
                cleaned = cleaned.removeRange(match.range)
            }
        }

        for (label in stripLabels) {
            if (label.isBlank()) continue
            cleaned = cleaned.replace(label, "", ignoreCase = true)
        }
        cleaned = weiboVideoSuffixRegex.replace(cleaned, " ")

        cleaned = cleaned
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\s+$"), "")
            .trim()

        val stripLower = stripUrls.map { ensureHttps(it).lowercase() }.toSet()
        val filteredLinks = links.filter { link ->
            ensureHttps(link.shortUrl).lowercase() !in stripLower &&
                ensureHttps(link.originalUrl).lowercase() !in stripLower
        }
        return cleaned to filteredLinks
    }

    private fun parseCommentManageHint(manageInfo: JsonObject?): String? {
        if (manageInfo == null) return null
        val approvalType = manageInfo["approval_comment_type"]?.jsonPrimitive?.intOrNull ?: 0
        val permissionType = manageInfo["comment_permission_type"]?.jsonPrimitive?.intOrNull ?: -1
        return when {
            approvalType == 1 -> "博主已开启精选评论，部分评论需审核后显示"
            permissionType == 1 -> "博主已设置仅粉丝可评论"
            permissionType == 3 -> "博主已关闭本条微博评论"
            permissionType == 4 -> "博主已设置仅关注人可评论"
            else -> null
        }
    }

    private fun parseStatusLinks(
        obj: JsonObject,
        htmlText: String,
        textPlain: String,
        fallbackMedia: List<WeiboMediaItem> = emptyList(),
    ): List<WeiboLinkItem> {
        val result = parseUrlStruct(
            arr = obj["url_struct"] as? JsonArray,
            fallbackPicInfos = obj["pic_infos"] as? JsonObject,
        ).toMutableList()
        val harvestedAnchors = htmlAnchorRegex.findAll(htmlText).mapNotNull { match ->
            val attrs = match.groupValues[1]
            val inner = cleanHtmlText(match.groupValues[2])
            val href = ensureHttps(hrefAttrRegex.find(attrs)?.groupValues?.getOrNull(1).orEmpty())
            val dataUrl = ensureHttps(dataUrlAttrRegex.find(attrs)?.groupValues?.getOrNull(1).orEmpty())
            val isMention = inner.startsWith("@") || href.contains("/n/", ignoreCase = true)
            val isTopic = (inner.startsWith("#") && inner.endsWith("#")) || href.contains("/k/", ignoreCase = true)
            if (isMention || isTopic) return@mapNotNull null
            Triple(href, dataUrl, inner)
        }.toList()

        val tCnInText = tCnUrlRegex.findAll(textPlain).map { ensureHttps(it.value) }.toList()
        harvestedAnchors.forEachIndexed { anchorIdx, (href, dataUrl, inner) ->
            val looksLikeImageAnchor = href.contains("sinaimg.cn", ignoreCase = true) || inner.contains("查看图片")
            if (!looksLikeImageAnchor) return@forEachIndexed

            val imgMedia = if (href.contains("sinaimg.cn", ignoreCase = true) && href.startsWith("https://")) {
                WeiboMediaItem(
                    id = "html_img_${href.hashCode()}",
                    type = if (href.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                    thumbnailUrl = href,
                    largeUrl = href,
                    originalUrl = href,
                )
            } else {
                null
            }

            if (dataUrl.isNotBlank()) {
                val existingIdx = result.indexOfFirst { ensureHttps(it.shortUrl).equals(dataUrl, ignoreCase = true) }
                if (existingIdx >= 0) {
                    val prev = result[existingIdx]
                        val nextImg = prev.imageItem ?: imgMedia
                        result[existingIdx] = prev.copy(
                            title = prev.title.ifBlank { "查看图片" },
                            originalUrl = href.ifBlank { prev.originalUrl },
                            isImage = true,
                            imageItem = nextImg,
                            imageItems = prev.imageItems.ifEmpty { listOfNotNull(nextImg) },
                        )
                    } else {
                        result += WeiboLinkItem(
                            shortUrl = dataUrl,
                            title = "查看图片",
                            originalUrl = href.ifBlank { dataUrl },
                            isImage = true,
                            imageItem = imgMedia,
                            imageItems = listOfNotNull(imgMedia),
                        )
                    }
                } else if (imgMedia != null) {
                    val missingIdx = result.indexOfFirst { it.isImage && it.imageItem == null }
                    if (missingIdx >= 0) {
                        val prev = result[missingIdx]
                        result[missingIdx] = prev.copy(
                            originalUrl = if (prev.originalUrl.contains("sinaimg.cn", ignoreCase = true)) prev.originalUrl else href,
                            imageItem = imgMedia,
                            imageItems = prev.imageItems.ifEmpty { listOf(imgMedia) },
                        )
                    } else {
                        val candidateShort = when {
                            harvestedAnchors.size == tCnInText.size -> tCnInText.getOrNull(anchorIdx)
                            else -> tCnInText.lastOrNull { t ->
                                result.none { ensureHttps(it.shortUrl).equals(t, ignoreCase = true) }
                            }
                        }
                        if (!candidateShort.isNullOrBlank()) {
                            result += WeiboLinkItem(
                                shortUrl = candidateShort,
                                title = "查看图片",
                                originalUrl = href,
                                isImage = true,
                                imageItem = imgMedia,
                                imageItems = listOf(imgMedia),
                            )
                        }
                    }
                } else {
                    // Anchor says "查看图片" with non-sinaimg URL (e.g. t.cn)
                    val targetShort = href.takeIf { it.contains("t.cn", ignoreCase = true) }
                        ?: if (harvestedAnchors.size == tCnInText.size) tCnInText.getOrNull(anchorIdx) else null
                    if (!targetShort.isNullOrBlank()) {
                        val existingIdx = result.indexOfFirst { ensureHttps(it.shortUrl).equals(targetShort, ignoreCase = true) }
                        if (existingIdx >= 0) {
                            result[existingIdx] = result[existingIdx].copy(isImage = true, title = "查看图片")
                        } else {
                            result += WeiboLinkItem(
                                shortUrl = targetShort,
                                title = "查看图片",
                                originalUrl = targetShort,
                                isImage = true,
                                imageItem = null,
                                imageItems = emptyList(),
                            )
                        }
                    }
                }

            if (imgMedia != null && result.none { ensureHttps(it.shortUrl).equals(href, ignoreCase = true) }) {
                result += WeiboLinkItem(
                    shortUrl = href,
                    title = "查看图片",
                    originalUrl = href,
                    isImage = true,
                    imageItem = imgMedia,
                    imageItems = listOf(imgMedia),
                )
            }
        }

        // If a repost carries multiple photos on the outer status (`pics`/`pic_infos`) while `url_struct`
        // only exposed a single image or bare short link for "查看图片", attach all photos to that link.
        if (obj["retweeted_status"] != null && fallbackMedia.size > 1) {
            val idxToUpgrade = result.indexOfFirst { link ->
                link.isImage && link.resolvedImageItems.size <= 1
            }
            if (idxToUpgrade >= 0) {
                val prev = result[idxToUpgrade]
                result[idxToUpgrade] = prev.copy(
                    isImage = true,
                    imageItem = fallbackMedia.first(),
                    imageItems = fallbackMedia,
                    originalUrl = fallbackMedia.first().originalUrl.ifBlank { prev.originalUrl },
                )
            }
        }
        return result
    }

    private fun parseUrlStruct(
        arr: JsonArray?,
        fallbackPicInfos: JsonObject? = null,
    ): List<WeiboLinkItem> {
        if (arr == null || arr.isEmpty()) return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val shortUrl = ensureHttps(obj.str("short_url").orEmpty())
            val oriUrl = ensureHttps(obj.str("ori_url") ?: obj.str("long_url") ?: shortUrl)
            val title = obj.str("url_title").orEmpty()
            val urlTypePic = obj.str("url_type_pic").orEmpty()
            val picInfos = obj["pic_infos"] as? JsonObject
            val picIds = (obj["pic_ids"] as? JsonArray)
                ?.mapNotNull { runCatching { it.jsonPrimitive.content.trim() }.getOrNull()?.takeIf { s -> s.isNotBlank() } }
                .orEmpty()

            val orderedKeys = buildList {
                val seen = LinkedHashSet<String>()
                for (pid in picIds) {
                    if (seen.add(pid)) add(pid)
                }
                picInfos?.keys?.forEach { key ->
                    if (key.isNotBlank() && seen.add(key)) add(key)
                }
            }

            val parsedImages = mutableListOf<WeiboMediaItem>()
            for (key in orderedKeys) {
                val info = (picInfos?.get(key) as? JsonObject) ?: (fallbackPicInfos?.get(key) as? JsonObject)
                val parsed = if (info != null) {
                    parsePicObject(key, info, info.str("type").orEmpty())
                } else {
                    WeiboMediaItem(
                        id = key,
                        type = WeiboMediaType.IMAGE,
                        thumbnailUrl = "https://wx1.sinaimg.cn/orj360/$key.jpg",
                        largeUrl = "https://wx1.sinaimg.cn/large/$key.jpg",
                        originalUrl = "https://wx1.sinaimg.cn/large/$key.jpg",
                    )
                }
                if (parsed != null) {
                    parsedImages += parsed
                }
            }

            if (parsedImages.isEmpty() && oriUrl.contains("sinaimg.cn", ignoreCase = true) && oriUrl.startsWith("https://")) {
                parsedImages += WeiboMediaItem(
                    id = "struct_img_${oriUrl.hashCode()}",
                    type = if (oriUrl.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                    thumbnailUrl = oriUrl,
                    largeUrl = oriUrl,
                    originalUrl = oriUrl,
                )
            }

            val primaryImage = parsedImages.firstOrNull()
            val isImage = parsedImages.isNotEmpty() ||
                title.contains("查看图片") ||
                title.contains("评论配图") ||
                urlTypePic.contains("photo", ignoreCase = true) ||
                urlTypePic.contains("pic", ignoreCase = true) ||
                oriUrl.contains("sinaimg.cn", ignoreCase = true)

            if (shortUrl.isBlank() && oriUrl.isBlank()) {
                null
            } else {
                WeiboLinkItem(
                    shortUrl = shortUrl.ifBlank { oriUrl },
                    title = title.ifBlank { oriUrl },
                    originalUrl = primaryImage?.originalUrl?.takeIf { it.isNotBlank() } ?: oriUrl.ifBlank { shortUrl },
                    isImage = isImage,
                    imageItem = primaryImage,
                    imageItems = parsedImages,
                )
            }
        }
    }

    /**
     * Parses uploaded image ID (`pic_id` / `pid`) from both `m.weibo.cn/api/statuses/uploadPic`
     * and `picupload.weibo.com` (including STK JSONP-wrapped responses).
     */
    fun parseUploadedPicId(rawBody: String): String? {
        val trimmed = rawBody.trim()
        if (trimmed.isBlank()) return null
        val jsonText = if (trimmed.startsWith("{")) {
            trimmed
        } else {
            extractFirstJsonObject(trimmed) ?: return null
        }
        val root = runCatching { jsonParser.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
        val dataObj = root["data"] as? JsonObject
        val picsObj = (dataObj?.get("pics") as? JsonObject) ?: (root["pics"] as? JsonObject)
        val pic1 = picsObj?.get("pic_1") as? JsonObject
        val firstPicObj = pic1 ?: picsObj?.values?.firstOrNull() as? JsonObject
        val candidates = listOf(
            root.str("pic_id"),
            root.str("pid"),
            dataObj?.str("pic_id"),
            dataObj?.str("pid"),
            firstPicObj?.str("pid"),
            firstPicObj?.str("pic_id"),
        )
        return candidates.firstOrNull { !it.isNullOrBlank() && it != "null" && it != "-1" }
    }

    private fun extractFirstJsonObject(text: String): String? {
        var i = 0
        while (i < text.length) {
            val openIdx = text.indexOf('{', i)
            if (openIdx < 0) return null
            var nextCharIdx = openIdx + 1
            while (nextCharIdx < text.length && text[nextCharIdx].isWhitespace()) {
                nextCharIdx++
            }
            if (nextCharIdx < text.length && (text[nextCharIdx] == '"' || text[nextCharIdx] == '}')) {
                var depth = 0
                var inString = false
                var escaped = false
                for (j in openIdx until text.length) {
                    val c = text[j]
                    if (inString) {
                        if (escaped) {
                            escaped = false
                        } else if (c == '\\') {
                            escaped = true
                        } else if (c == '"') {
                            inString = false
                        }
                    } else {
                        when (c) {
                            '"' -> inString = true
                            '{' -> depth++
                            '}' -> {
                                depth--
                                if (depth == 0) {
                                    return text.substring(openIdx, j + 1)
                                }
                            }
                        }
                    }
                }
            }
            i = openIdx + 1
        }
        return null
    }

    /**
     * Parses follow/friends list from `weibo.com/ajax/friendships/friends` or `m.weibo.cn` cards.
     */
    fun parseFriendsList(root: JsonObject): List<WeiboUser> {
        val dataObj = root["data"] as? JsonObject
        val userObjects = mutableListOf<JsonObject>()
        val directUsers = (root["users"] as? JsonArray) ?: (dataObj?.get("users") as? JsonArray)
        directUsers?.forEach { (it as? JsonObject)?.let(userObjects::add) }
        val cards = (root["cards"] as? JsonArray) ?: (dataObj?.get("cards") as? JsonArray)
        cards?.forEach { cardEl ->
            val card = cardEl as? JsonObject ?: return@forEach
            (card["user"] as? JsonObject)?.let(userObjects::add)
            (card["card_group"] as? JsonArray)?.forEach { subEl ->
                val sub = subEl as? JsonObject ?: return@forEach
                (sub["user"] as? JsonObject)?.let(userObjects::add)
            }
        }
        return userObjects
            .map(::parseUser)
            .filter { it.uid.isNotBlank() && it.screenName.isNotBlank() && it.screenName != "微博用户" }
            .distinctBy { it.uid }
    }

    /**
     * Parses topic search results from `m.weibo.cn` (`containerid=100103type=38`),
     * `weibo.com/ajax/statuses/searchTopic`, and `weibo.com/ajax/search/suggest`.
     */
    fun parseTopicSearchResults(root: JsonObject): List<WeiboTopicItem> {
        val items = mutableListOf<WeiboTopicItem>()
        val dataEl = root["data"]
        val dataObj = dataEl as? JsonObject

        fun addTopic(rawTitle: String?, subtitle: String = "") {
            val clean = rawTitle.orEmpty()
                .trim()
                .trim('#')
                .trim()
            if (clean.isBlank() || clean.length > 60) return
            if (clean == "查看更多" || clean == "相关搜索" || clean == "热门话题") return
            items += WeiboTopicItem(title = clean, subtitle = subtitle.trim())
        }

        fun inspectCard(card: JsonObject) {
            val cardType = card["card_type"]?.jsonPrimitive?.intOrNull
            // Card type 42 / 8 / 11 / 17 / 32 in m.weibo.cn topic search
            val rawTitle = card.str("title_sub")
                ?: card.str("topic_title")
                ?: card.str("title")
                ?: card.str("word")
                ?: card.str("name")
            val desc1 = card.str("desc1").orEmpty()
            val desc2 = card.str("desc2").orEmpty()
            val desc = card.str("desc").orEmpty()
            val sub = listOf(desc1, desc2, desc).filter { it.isNotBlank() }.joinToString(" · ")
            if (!rawTitle.isNullOrBlank() && cardType != 11) {
                addTopic(rawTitle, sub)
            }
            (card["card_group"] as? JsonArray)?.forEach { el ->
                (el as? JsonObject)?.let(::inspectCard)
            }
        }

        (root["cards"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::inspectCard) }
        (dataObj?.get("cards") as? JsonArray)?.forEach { (it as? JsonObject)?.let(::inspectCard) }

        val arrayCandidates = listOfNotNull(
            dataEl as? JsonArray,
            dataObj?.get("list") as? JsonArray,
            dataObj?.get("topics") as? JsonArray,
            dataObj?.get("sug") as? JsonArray,
            root["topics"] as? JsonArray,
        )
        arrayCandidates.forEach { arr ->
            arr.forEach { el ->
                when (el) {
                    is JsonObject -> {
                        val title = el.str("topic")
                            ?: el.str("title_sub")
                            ?: el.str("title")
                            ?: el.str("word")
                            ?: el.str("name")
                            ?: el.str("keyword")
                        val read = el.str("read")?.takeIf { it.isNotBlank() }?.let { "${it}阅读" }
                        val discuss = el.str("discuss")?.takeIf { it.isNotBlank() }?.let { "${it}讨论" }
                        val sub = el.str("summary")
                            ?: el.str("desc")
                            ?: listOfNotNull(discuss, read).joinToString(" · ")
                        addTopic(title, sub)
                    }
                    else -> {
                        val text = runCatching { el.jsonPrimitive.content }.getOrNull()
                        addTopic(text)
                    }
                }
            }
        }

        return items.distinctBy { it.title.lowercase() }
    }

    /**
     * Parses `weibo.com/ajax/statuses/config` `data.emoticon` structure into categorized emoji packs.
     */
    fun parseEmojiCatalog(root: JsonObject): List<WeiboEmojiCategory> {
        val dataObj = root["data"] as? JsonObject ?: root
        val emoticonObj = dataObj["emoticon"] as? JsonObject ?: return emptyList()
        val langRoot = (emoticonObj["ZH_CN"] ?: emoticonObj["zh_cn"] ?: emoticonObj.values.firstOrNull())
            ?: return emptyList()

        val categories = linkedMapOf<String, LinkedHashMap<String, WeiboEmojiEntry>>()

        fun addEmoji(categoryName: String, obj: JsonObject) {
            val rawPhrase = obj.str("value") ?: obj.str("phrase") ?: return
            val phrase = if (rawPhrase.startsWith("[") && rawPhrase.endsWith("]")) {
                rawPhrase
            } else {
                "[$rawPhrase]"
            }
            val rawUrl = obj.str("url") ?: obj.str("icon") ?: return
            val safeUrl = ensureHttps(rawUrl)
            if (!safeUrl.startsWith("https://")) return
            val cat = categoryName.ifBlank { "常用表情" }
            val bucket = categories.getOrPut(cat) { linkedMapOf() }
            if (!bucket.containsKey(phrase)) {
                bucket[phrase] = WeiboEmojiEntry(phrase = phrase, url = safeUrl, category = cat)
                WeiboEmojiRegistry.registerEmoji(phrase, safeUrl)
            }
        }

        fun walk(el: JsonElement, currentCategory: String) {
            when (el) {
                is JsonArray -> {
                    el.forEach { child -> walk(child, currentCategory) }
                }
                is JsonObject -> {
                    if (el.containsKey("value") || el.containsKey("phrase")) {
                        addEmoji(currentCategory, el)
                        return
                    }
                    val nodeCat = el.str("category")?.takeIf { it.isNotBlank() } ?: currentCategory
                    val listArr = el["list"] as? JsonArray
                    if (listArr != null) {
                        walk(listArr, nodeCat)
                    }
                    val childrenArr = el["children"] as? JsonArray
                    if (childrenArr != null) {
                        walk(childrenArr, nodeCat)
                    }
                    el.entries.forEach { (k, v) ->
                        if (k == "list" || k == "children" || k == "category") return@forEach
                        when (v) {
                            is JsonArray -> {
                                val subCat = if (k.equals("default", ignoreCase = true) || k.equals("more", ignoreCase = true)) {
                                    nodeCat
                                } else {
                                    k
                                }
                                walk(v, subCat)
                            }
                            is JsonObject -> walk(v, k)
                            else -> Unit
                        }
                    }
                }
                else -> Unit
            }
        }

        walk(langRoot, "常用表情")
        return categories.mapNotNull { (name, entries) ->
            if (entries.isEmpty()) null else WeiboEmojiCategory(name = name, items = entries.values.toList())
        }
    }

    fun parseVideoDispatchUrls(root: JsonObject): VideoDispatchUrls? {
        val dataObj = root["data"] as? JsonObject ?: return null
        val videoObj = dataObj["video"] as? JsonObject ?: return null
        val initUrl = ensureHttps(videoObj.str("init_url").orEmpty())
        val uploadUrl = ensureHttps(videoObj.str("upload_url").orEmpty())
        val checkUrl = ensureHttps(videoObj.str("check_url").orEmpty())
        if (initUrl.isBlank() || uploadUrl.isBlank()) return null
        return VideoDispatchUrls(initUrl = initUrl, uploadUrl = uploadUrl, checkUrl = checkUrl)
    }

    fun parseVideoInitResult(root: JsonObject, fileSizeBytes: Long): VideoInitResult? {
        val dataObj = (root["data"] as? JsonObject)
            ?.takeIf { !it.str("media_id").isNullOrBlank() }
            ?: root
        val mediaId = dataObj.str("media_id").orEmpty()
        val uploadId = dataObj.str("upload_id").orEmpty()
        val auth = dataObj.str("auth").orEmpty()
        if (mediaId.isBlank() || uploadId.isBlank() || auth.isBlank()) return null

        val strategy = dataObj["strategy"] as? JsonObject
        val chunkKb = strategy?.get("chunk_size")?.jsonPrimitive?.longOrNull
            ?.takeIf { it in 128L..32_768L }
            ?: 4096L
        val chunkSize = (chunkKb * 1024L)
            .coerceAtMost(8L * 1024L * 1024L)
            .coerceAtMost(fileSizeBytes.coerceAtLeast(1L))
        return VideoInitResult(
            mediaId = mediaId,
            uploadId = uploadId,
            auth = auth,
            chunkSizeBytes = chunkSize,
        )
    }

    fun buildVideoMediaJson(
        mediaId: String,
        title: String,
        coverPid: String? = null,
    ): String {
        val obj = buildJsonObject {
            put(
                "titles",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("title", title.ifBlank { "视频" })
                            put("default", "true")
                        },
                    )
                },
            )
            if (!coverPid.isNullOrBlank()) {
                put(
                    "covers",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("pid", coverPid)
                            },
                        )
                    },
                )
            }
            put("type", "video")
            put("media_id", mediaId)
            put("resource", buildJsonObject { put("video_tail", false) })
        }
        return obj.toString()
    }

    // --- M4 Parsers: Unread Counts, Message Notices, User Profiles, Relations, SuperTopics, Favorites ---

    fun parseUnreadCounts(root: JsonObject): UnreadCountSummary {
        val dataObj = (root["data"] as? JsonObject) ?: root
        fun intVal(vararg keys: String): Int {
            for (k in keys) {
                val v = dataObj[k]?.jsonPrimitive?.intOrNull ?: root[k]?.jsonPrimitive?.intOrNull
                if (v != null && v >= 0) return v
            }
            return 0
        }
        return UnreadCountSummary(
            mentionStatus = intVal("mention_status", "mention_weibo"),
            mentionCmt = intVal("mention_cmt"),
            cmt = intVal("cmt", "comment"),
            attitude = intVal("attitude", "like"),
            follower = intVal("follower", "fans"),
        )
    }

    /**
     * Parses `https://rm.api.weibo.com/2/remind/push_count.json` (raw JSON or JSONP-wrapped).
     * Returns `null` on blank, non-object, or explicit error payloads so callers can fall back.
     */
    fun parsePushCountUnreadSummary(rawText: String): UnreadCountSummary? {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) return null
        val stripped = jsonpWrapperRegex.matchEntire(trimmed)?.groupValues?.getOrNull(1) ?: trimmed
        val root = runCatching { jsonParser.parseToJsonElement(stripped) as? JsonObject }.getOrNull() ?: return null
        val hasError = !root["error"]?.jsonPrimitive?.content.isNullOrBlank() ||
            !root["error_code"]?.jsonPrimitive?.content.isNullOrBlank() ||
            (root["errno"]?.jsonPrimitive?.intOrNull?.let { it != 0 } == true)
        if (hasError) return null

        val dataObj = (root["data"] as? JsonObject) ?: root
        fun intVal(vararg keys: String): Int {
            for (k in keys) {
                val v = runCatching { dataObj[k]?.jsonPrimitive?.intOrNull }.getOrNull()
                    ?: runCatching { root[k]?.jsonPrimitive?.intOrNull }.getOrNull()
                if (v != null && v >= 0) return v
            }
            return 0
        }

        val attitude = maxOf(
            intVal("attitude", "like"),
            intVal("message_flow_attitude_unread"),
        )
        return UnreadCountSummary(
            mentionStatus = intVal("mention_status", "mention_weibo"),
            mentionCmt = intVal("mention_cmt"),
            cmt = intVal("cmt", "comment"),
            attitude = attitude,
            follower = intVal("follower", "fans"),
            dm = intVal("dm_total", "dm"),
            dmPublic = intVal("dm_pub_total"),
        )
    }

    fun parseMessageNotices(
        root: JsonObject,
        category: MessageCategory,
        page: Int = 1,
    ): MessageNoticePage {
        val rawObjects = mutableListOf<JsonObject>()
        val dataEl = root["data"]
        val dataObj = dataEl as? JsonObject

        fun appendObjects(arr: JsonArray?) {
            arr?.forEach { el ->
                val obj = el as? JsonObject ?: return@forEach
                val mblog = obj["mblog"] as? JsonObject
                if (mblog != null && obj["user"] == null && obj["text"] == null) {
                    rawObjects += mblog
                } else {
                    rawObjects += obj
                }
            }
        }

        fun appendCards(arr: JsonArray?) {
            arr?.forEach { el ->
                val card = el as? JsonObject ?: return@forEach
                (card["mblog"] as? JsonObject)?.let(rawObjects::add)
                (card["user"] as? JsonObject)?.let { user ->
                    if (category == MessageCategory.NEW_FOLLOWERS) {
                        rawObjects += card
                    } else if (card["mblog"] == null) {
                        rawObjects += user
                    }
                }
                (card["card_group"] as? JsonArray)?.let(::appendCards)
            }
        }

        when (dataEl) {
            is JsonArray -> appendObjects(dataEl)
            is JsonObject -> {
                appendObjects(dataEl["data"] as? JsonArray)
                appendObjects(dataEl["list"] as? JsonArray)
                appendObjects(dataEl["comments"] as? JsonArray)
                appendObjects(dataEl["statuses"] as? JsonArray)
                appendObjects(dataEl["attitudes"] as? JsonArray)
                appendObjects(dataEl["like_list"] as? JsonArray)
                appendObjects(dataEl["users"] as? JsonArray)
                appendCards(dataEl["cards"] as? JsonArray)
            }
            else -> Unit
        }
        appendObjects(root["comments"] as? JsonArray)
        appendObjects(root["statuses"] as? JsonArray)
        appendObjects(root["attitudes"] as? JsonArray)
        appendObjects(root["like_list"] as? JsonArray)
        appendObjects(root["users"] as? JsonArray)
        appendCards(root["cards"] as? JsonArray)

        val items = rawObjects.mapIndexedNotNull { idx, obj ->
            if (category == MessageCategory.NEW_FOLLOWERS) {
                parseFollowerNoticeItem(obj, idx)
            } else {
                parseInteractNoticeItem(obj, category, idx)
            }
        }.distinctBy { it.id }

        val hasExplicitMaxId = (dataObj?.containsKey("max_id_str") == true) ||
            (dataObj?.containsKey("max_id") == true) ||
            root.containsKey("max_id_str") ||
            root.containsKey("max_id")
        val rawMaxId = dataObj?.nonBlankStr("max_id_str")
            ?: dataObj?.nonBlankStr("max_id")
            ?: root.nonBlankStr("max_id_str")
            ?: root.nonBlankStr("max_id")
            ?: dataObj?.nonBlankStr("next_cursor")
        val normalizedMaxId = rawMaxId?.takeIf { it != "0" }
        val nextMaxId = normalizedMaxId ?: if (!hasExplicitMaxId) items.lastOrNull()?.id else null

        val totalNumber = root["total_number"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("total_number")?.jsonPrimitive?.intOrNull
        val maxPage = dataObj?.get("max")?.jsonPrimitive?.intOrNull
            ?: root["max"]?.jsonPrimitive?.intOrNull
        val hasMore = items.isNotEmpty() && when {
            hasExplicitMaxId -> !normalizedMaxId.isNullOrBlank()
            maxPage != null -> page < maxPage
            totalNumber != null -> items.size < totalNumber
            else -> items.size >= 10
        }
        return MessageNoticePage(
            items = items,
            nextPage = page + 1,
            hasMore = hasMore,
            nextMaxId = nextMaxId,
        )
    }

    private fun parseFollowerNoticeItem(obj: JsonObject, index: Int): MessageNoticeItem? {
        val userObj = (obj["user"] as? JsonObject) ?: obj
        val user = parseUser(userObj)
        if (user.uid == "0" && user.screenName == "微博用户") return null
        val createdRaw = obj.str("created_at").orEmpty()
        val bio = userObj.str("description").orEmpty().ifBlank { obj.str("desc1").orEmpty() }
        val following = userObj["following"]?.jsonPrimitive?.booleanOrNull == true
        val followMe = userObj["follow_me"]?.jsonPrimitive?.booleanOrNull ?: true
        return MessageNoticeItem(
            id = "follower_${user.uid}_$index",
            category = MessageCategory.NEW_FOLLOWERS,
            user = user.copy(description = bio),
            createdAt = WeiboTimeFormatter.formatWeiboCreatedAt(createdRaw),
            createdAtEpochMs = WeiboTimeFormatter.parseWeiboEpochMillis(createdRaw) ?: 0L,
            regionName = normalizeIpLocation(user.ipLocation),
            textPlain = bio.ifBlank { "关注了你" },
            isFollowing = following,
            followMe = followMe,
        )
    }

    private fun parseInteractNoticeItem(
        obj: JsonObject,
        category: MessageCategory,
        index: Int,
    ): MessageNoticeItem? {
        val user = parseUser(obj["user"] as? JsonObject)
        val createdRaw = obj.str("created_at").orEmpty()
        val itemId = obj.str("idstr") ?: obj.str("id") ?: obj.str("mid")
            ?: "${category.name}_${index}_${createdRaw.hashCode()}"
        val htmlText = obj.str("text").orEmpty()
        WeiboEmojiRegistry.registerFromHtml(htmlText)
        val rawText = cleanHtmlText(obj.str("text_raw") ?: preserveInlineImageLinksInHtml(htmlText))

        val rawStatusObj = obj["status"] as? JsonObject
        val objectObj = obj["object"] as? JsonObject
        val objectType = (
            obj.nonBlankStr("object_type")
                ?: obj.nonBlankStr("attitude_object_type")
                ?: obj.nonBlankStr("type")
                ?: ""
            ).lowercase()
        val statusIsComment = category == MessageCategory.LIKES && rawStatusObj != null && (
            rawStatusObj["status"] is JsonObject ||
                rawStatusObj.nonBlankStr("rootidstr") != null ||
                rawStatusObj.nonBlankStr("rootid") != null ||
                rawStatusObj["reply_comment"] is JsonObject ||
                rawStatusObj["floor_number"] != null ||
                objectType.contains("comment")
            )
        val likedCommentObj = if (category == MessageCategory.LIKES) {
            (obj["comment"] as? JsonObject)
                ?: (obj["reply_comment"] as? JsonObject)
                ?: (obj["ori_comment"] as? JsonObject)
                ?: objectObj?.takeIf {
                    objectType.contains("comment") ||
                        it["status"] is JsonObject ||
                        it.nonBlankStr("rootidstr") != null ||
                        it.nonBlankStr("rootid") != null
                }
                ?: rawStatusObj?.takeIf { statusIsComment }
        } else {
            null
        }
        val replyCommentObj = (obj["reply_comment"] as? JsonObject) ?: (obj["comment"] as? JsonObject)
        val activeCommentObj = if (category == MessageCategory.LIKES) likedCommentObj else replyCommentObj

        val replySnippet = activeCommentObj?.let { rc ->
            val rcUser = (rc["user"] as? JsonObject)?.str("screen_name").orEmpty()
            val rcBody = cleanHtmlText(rc.str("text_raw") ?: rc.str("text").orEmpty())
            when {
                rcBody.isNotBlank() && rcUser.isNotBlank() -> "@$rcUser：$rcBody"
                rcBody.isNotBlank() -> rcBody
                else -> ""
            }
        }.orEmpty()

        val targetObj = if (category == MessageCategory.LIKES && statusIsComment) {
            (rawStatusObj?.get("status") as? JsonObject)
                ?: (obj["ori_status"] as? JsonObject)
                ?: (obj["mblog"] as? JsonObject)
        } else {
            rawStatusObj
                ?: (activeCommentObj?.get("status") as? JsonObject)
                ?: (obj["ori_status"] as? JsonObject)
                ?: (obj["mblog"] as? JsonObject)
                ?: (obj["retweeted_status"] as? JsonObject)
        }
        val targetStatus = targetObj?.let(::parseStatus)

        val targetMid = when (category) {
            MessageCategory.AT_STATUS -> obj.str("mid") ?: obj.str("idstr") ?: obj.str("id") ?: targetStatus?.mid
            else -> targetStatus?.mid
                ?: (activeCommentObj?.get("status") as? JsonObject)?.let {
                    it.nonBlankStr("mid") ?: it.nonBlankStr("idstr") ?: it.nonBlankStr("id")
                }
                ?: obj.nonBlankStr("ori_mid")
        }
        val anchorCommentId = when (category) {
            MessageCategory.AT_COMMENT,
            MessageCategory.RECEIVED_COMMENT,
            MessageCategory.SENT_COMMENT,
            -> itemId
            MessageCategory.LIKES -> likedCommentObj?.let {
                it.nonBlankStr("idstr") ?: it.nonBlankStr("id") ?: it.nonBlankStr("mid")
            }
            else -> null
        }
        val rawAnchorRootId = when (category) {
            MessageCategory.AT_COMMENT,
            MessageCategory.RECEIVED_COMMENT,
            MessageCategory.SENT_COMMENT,
            -> obj.nonBlankStr("rootidstr")
                ?: obj.nonBlankStr("rootid")
                ?: replyCommentObj?.let {
                    it.nonBlankStr("rootidstr")
                        ?: it.nonBlankStr("rootid")
                        ?: it.nonBlankStr("idstr")
                        ?: it.nonBlankStr("id")
                }
            MessageCategory.LIKES -> likedCommentObj?.let {
                it.nonBlankStr("rootidstr") ?: it.nonBlankStr("rootid")
            }
            else -> null
        }
        val anchorRootCommentId = rawAnchorRootId?.takeIf {
            it.isNotBlank() && it != "0" && it != anchorCommentId
        }
        val anchorRootComment = if (anchorRootCommentId != null) {
            val candidateObj = when (category) {
                MessageCategory.LIKES -> (likedCommentObj?.get("reply_comment") as? JsonObject)
                    ?.takeIf { (it.nonBlankStr("idstr") ?: it.nonBlankStr("id")) == anchorRootCommentId }
                else -> replyCommentObj
                    ?.takeIf { (it.nonBlankStr("idstr") ?: it.nonBlankStr("id")) == anchorRootCommentId }
            }
            candidateObj?.let(::parseComment)
        } else {
            null
        }

        val displayText = when {
            category == MessageCategory.LIKES && (rawText.isBlank() || rawText == "赞") -> {
                if (likedCommentObj != null) "赞了你的评论" else "赞了这条微博"
            }
            rawText.isNotBlank() -> rawText
            replySnippet.isNotBlank() -> replySnippet
            else -> category.title
        }

        val regionName = normalizeIpLocation(
            obj.str("region_name")?.takeIf { it.isNotBlank() }
                ?: obj.str("status_province")?.takeIf { it.isNotBlank() }
                ?: user.ipLocation,
        )
        val links = parseStatusLinks(obj, htmlText, displayText)

        return MessageNoticeItem(
            id = itemId,
            category = category,
            user = user,
            createdAt = WeiboTimeFormatter.formatWeiboCreatedAt(createdRaw),
            createdAtEpochMs = WeiboTimeFormatter.parseWeiboEpochMillis(createdRaw) ?: 0L,
            source = cleanHtmlText(obj.str("source").orEmpty()),
            regionName = regionName,
            textPlain = displayText,
            replySnippet = replySnippet,
            targetStatus = targetStatus,
            targetMid = targetMid,
            anchorCommentId = anchorCommentId,
            anchorRootCommentId = anchorRootCommentId,
            anchorRootComment = anchorRootComment,
            links = links,
        )
    }

    private fun JsonObject.nonBlankStr(key: String): String? =
        str(key)?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

    private fun normalizeCoverUrl(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val firstSegment = raw.split(';')
            .map { it.trim() }
            .firstOrNull { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: return ""
        val normalized = ensureHttps(firstSegment)
        return if (normalized.startsWith("https://")) normalized else ""
    }

    private fun extractJoinedFieldText(el: JsonElement?, vararg objectKeys: String): String {
        if (el == null) return ""
        return when (el) {
            is JsonPrimitive -> el.content.trim().takeUnless { it.equals("null", ignoreCase = true) }.orEmpty()
            is JsonObject -> objectKeys.firstNotNullOfOrNull { el.nonBlankStr(it) }.orEmpty()
            is JsonArray -> el.mapNotNull { item ->
                when (item) {
                    is JsonPrimitive -> item.content.trim().takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                    is JsonObject -> objectKeys.firstNotNullOfOrNull { item.nonBlankStr(it) }
                    else -> null
                }
            }.distinct().joinToString(" · ")
        }
    }

    fun parseUserProfile(
        infoRoot: JsonObject,
        detailRoot: JsonObject? = null,
    ): WeiboUserProfile? {
        val infoData = (infoRoot["data"] as? JsonObject) ?: infoRoot
        val userObj = (infoData["user"] as? JsonObject)
            ?: (infoData["userInfo"] as? JsonObject)
            ?: infoData.takeIf { it.containsKey("screen_name") || it.containsKey("idstr") }
            ?: return null
        val detailData = (detailRoot?.get("data") as? JsonObject) ?: detailRoot

        val baseUser = parseUser(userObj)
        val ipLoc = normalizeIpLocation(
            detailData?.nonBlankStr("ip_location")
                ?: userObj.nonBlankStr("ip_location")
                ?: infoData.nonBlankStr("ip_location"),
        )
        val description = detailData?.nonBlankStr("description")
            ?: userObj.nonBlankStr("description")
            ?: baseUser.description
        val coverUrl = normalizeCoverUrl(
            userObj.nonBlankStr("cover_image_phone")
                ?: userObj.nonBlankStr("cover_image")
                ?: detailData?.nonBlankStr("cover_image_phone")
                ?: detailData?.nonBlankStr("cover_image")
                ?: infoData.nonBlankStr("cover_image_phone")
                ?: infoData.nonBlankStr("cover_image"),
        )
        val verifiedReason = detailData?.nonBlankStr("verified_reason")
            ?: userObj.nonBlankStr("verified_reason")
            ?: detailData?.nonBlankStr("desc_text")
            ?: ""
        val gender = when ((detailData?.nonBlankStr("gender") ?: userObj.nonBlankStr("gender"))?.lowercase()) {
            "m", "男" -> "男"
            "f", "女" -> "女"
            else -> ""
        }
        val createdAtText = detailData?.nonBlankStr("created_at")
            ?: userObj.nonBlankStr("created_at")
            ?: ""
        val remark = detailData?.nonBlankStr("remark")
            ?: userObj.nonBlankStr("remark")
            ?: ""
        val followersCount = userObj["followers_count"]?.jsonPrimitive?.intOrNull
            ?: detailData?.get("followers_count")?.jsonPrimitive?.intOrNull
            ?: 0
        val friendsCount = userObj["friends_count"]?.jsonPrimitive?.intOrNull
            ?: detailData?.get("friends_count")?.jsonPrimitive?.intOrNull
            ?: 0
        val statusesCount = userObj["statuses_count"]?.jsonPrimitive?.intOrNull
            ?: detailData?.get("statuses_count")?.jsonPrimitive?.intOrNull
            ?: 0
        val following = userObj["following"]?.jsonPrimitive?.booleanOrNull == true
        val followMe = userObj["follow_me"]?.jsonPrimitive?.booleanOrNull == true
        val blocked = detailData?.get("block_me")?.jsonPrimitive?.booleanOrNull == true ||
            userObj["blocking"]?.jsonPrimitive?.booleanOrNull == true

        val groupIds = (detailData?.get("group_ids") as? JsonArray ?: userObj["group_ids"] as? JsonArray)
            ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
            .orEmpty()

        val location = detailData?.nonBlankStr("location")
            ?: userObj.nonBlankStr("location")
            ?: ""
        val birthday = detailData?.nonBlankStr("birthday") ?: ""
        val education = extractJoinedFieldText(detailData?.get("education"), "school", "name")
        val company = extractJoinedFieldText(detailData?.get("career"), "company", "name")
            .ifBlank { extractJoinedFieldText(detailData?.get("company"), "company", "name") }
        val sunshineCredit = (detailData?.get("sunshine_credit") as? JsonObject)?.nonBlankStr("level")
            ?: detailData?.nonBlankStr("sunshine_credit")
            ?: ""
        val domain = detailData?.nonBlankStr("domain")
            ?: userObj.nonBlankStr("domain")
            ?: userObj.nonBlankStr("weihao")
            ?: ""
        val mbrank = userObj["mbrank"]?.jsonPrimitive?.intOrNull
            ?: detailData?.get("mbrank")?.jsonPrimitive?.intOrNull
            ?: 0
        val labels = (detailData?.get("label_desc") as? JsonArray)?.mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> el.content.trim().takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                is JsonObject -> el.nonBlankStr("name")
                else -> null
            }
        }.orEmpty()

        return WeiboUserProfile(
            user = baseUser.copy(description = description, ipLocation = ipLoc ?: baseUser.ipLocation),
            coverImageUrl = coverUrl,
            followersCount = followersCount,
            friendsCount = friendsCount,
            statusesCount = statusesCount,
            gender = gender,
            verifiedReason = verifiedReason,
            ipLocation = ipLoc,
            createdAtText = createdAtText,
            following = following,
            followMe = followMe,
            remark = remark,
            blocked = blocked,
            memberGroupIds = groupIds,
            location = location,
            birthday = birthday,
            education = education,
            company = company,
            sunshineCredit = sunshineCredit,
            domain = domain,
            mbrank = mbrank,
            labels = labels,
        )
    }

    fun formatAlbumMonthFromEpoch(epochMs: Long): String? =
        WeiboTimeFormatter.formatYearMonth(epochMs)

    private fun formatAlbumMonthLabel(year: String?, month: String?): String? {
        val y = year?.trim().orEmpty()
        val m = month?.trim()?.trimStart('0').orEmpty()
        if (y.isBlank() || m.isBlank()) return null
        return "${y}年${m}月"
    }

    fun parseUserImageWall(root: JsonObject): UserAlbumPage {
        val dataObj = root["data"] as? JsonObject
        val arr = (dataObj?.get("list") as? JsonArray) ?: (root["list"] as? JsonArray)
        var currentMonthLabel: String? = null
        val items = arr?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            formatAlbumMonthLabel(
                year = obj.nonBlankStr("timeline_year"),
                month = obj.nonBlankStr("timeline_month"),
            )?.let { currentMonthLabel = it }

            val sourceMid = obj.nonBlankStr("mid")
            val sourceText = obj.nonBlankStr("text")?.let(::cleanHtmlText)?.takeIf { it.isNotBlank() }

            val rawPid = obj.nonBlankStr("pid") ?: obj.nonBlankStr("pic_id") ?: return@mapNotNull null
            val isDirectUrl = rawPid.startsWith("http://", ignoreCase = true) ||
                rawPid.startsWith("https://", ignoreCase = true) ||
                rawPid.startsWith("//")
            val isGif = obj.str("type").equals("gif", ignoreCase = true) ||
                rawPid.contains(".gif", ignoreCase = true)
            val mediaType = if (isGif) WeiboMediaType.GIF else WeiboMediaType.IMAGE
            if (isDirectUrl) {
                val cleanUrl = ensureHttps(rawPid)
                if (!cleanUrl.startsWith("https://")) return@mapNotNull null
                WeiboMediaItem(
                    id = cleanUrl,
                    type = mediaType,
                    thumbnailUrl = cleanUrl,
                    largeUrl = cleanUrl,
                    originalUrl = cleanUrl,
                    sourceMid = sourceMid,
                    sourceText = sourceText,
                    timelineMonthLabel = currentMonthLabel,
                )
            } else {
                val ext = if (isGif) "gif" else "jpg"
                WeiboMediaItem(
                    id = rawPid,
                    type = mediaType,
                    thumbnailUrl = "https://wx1.sinaimg.cn/orj360/$rawPid.$ext",
                    largeUrl = "https://wx1.sinaimg.cn/large/$rawPid.$ext",
                    originalUrl = "https://wx1.sinaimg.cn/large/$rawPid.$ext",
                    sourceMid = sourceMid,
                    sourceText = sourceText,
                    timelineMonthLabel = currentMonthLabel,
                )
            }
        }?.distinctBy { it.id }.orEmpty()

        val sinceId = dataObj?.nonBlankStr("since_id")
            ?: dataObj?.nonBlankStr("sinceid")
        val hasMore = items.isNotEmpty() && !sinceId.isNullOrBlank() && sinceId != "0"
        return UserAlbumPage(
            items = items,
            nextSinceId = sinceId,
            hasMore = hasMore,
        )
    }

    fun parseUserRelationPage(root: JsonObject, page: Int = 1): UserRelationPage {
        val dataObj = root["data"] as? JsonObject
        val followsObj = dataObj?.get("follows") as? JsonObject
        val userObjects = mutableListOf<JsonObject>()
        (
            (root["users"] as? JsonArray)
                ?: (dataObj?.get("users") as? JsonArray)
                ?: (followsObj?.get("users") as? JsonArray)
                ?: (dataObj?.get("members") as? JsonArray)
                ?: (root["members"] as? JsonArray)
            )?.forEach { (it as? JsonObject)?.let(userObjects::add) }
        val cards = (root["cards"] as? JsonArray) ?: (dataObj?.get("cards") as? JsonArray)
        fun scanCards(arr: JsonArray?) {
            arr?.forEach { el ->
                val card = el as? JsonObject ?: return@forEach
                (card["user"] as? JsonObject)?.let(userObjects::add)
                (card["card_group"] as? JsonArray)?.let(::scanCards)
            }
        }
        scanCards(cards)

        val profiles = userObjects.mapNotNull { uObj ->
            val user = parseUser(uObj)
            if (user.uid == "0" && user.screenName == "微博用户") return@mapNotNull null
            WeiboUserProfile(
                user = user,
                followersCount = uObj["followers_count"]?.jsonPrimitive?.intOrNull ?: 0,
                friendsCount = uObj["friends_count"]?.jsonPrimitive?.intOrNull ?: 0,
                statusesCount = uObj["statuses_count"]?.jsonPrimitive?.intOrNull ?: 0,
                verifiedReason = uObj.str("verified_reason").orEmpty(),
                ipLocation = normalizeIpLocation(uObj.str("ip_location")),
                following = uObj["following"]?.jsonPrimitive?.booleanOrNull == true,
                followMe = uObj["follow_me"]?.jsonPrimitive?.booleanOrNull == true,
                remark = uObj.str("remark").orEmpty(),
            )
        }.distinctBy { it.user.uid }

        val total = root["total_number"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("total_number")?.jsonPrimitive?.intOrNull
            ?: profiles.size
        val nextCursor = root["next_cursor"]?.jsonPrimitive?.longOrNull
            ?: dataObj?.get("next_cursor")?.jsonPrimitive?.longOrNull
        val hasMore = profiles.isNotEmpty() && when {
            nextCursor != null -> nextCursor > 0L
            else -> profiles.size >= 15
        }
        return UserRelationPage(
            users = profiles,
            nextPage = page + 1,
            totalCount = total,
            hasMore = hasMore,
        )
    }

    fun parseSearchUsers(root: JsonObject, page: Int = 1): UserRelationPage = parseUserRelationPage(root, page)

    fun parseSuperTopics(root: JsonObject): List<SuperTopicItem> {
        val result = mutableListOf<SuperTopicItem>()
        val dataObj = root["data"] as? JsonObject

        fun normalizeContainerId(raw: String?): String {
            if (raw.isNullOrBlank()) return ""
            val match = Regex("""100808[A-Za-z0-9_]+""").find(raw)
            return match?.value ?: raw.trim()
        }

        fun addTopic(
            containerId: String,
            title: String?,
            subtitle: String = "",
            avatarUrl: String = "",
            levelText: String = "",
            checkedIn: Boolean = false,
            isSuperTopic: Boolean = true,
            followCountText: String = "",
            postCountText: String = "",
        ) {
            val cleanTitle = title.orEmpty().trim().trim('#').trim()
            if (cleanTitle.isBlank() || cleanTitle in setOf("查看更多", "相关搜索", "热门话题")) return
            val cid = normalizeContainerId(containerId).ifBlank { "topic:$cleanTitle" }
            result += SuperTopicItem(
                containerId = cid,
                title = cleanTitle,
                subtitle = subtitle.trim(),
                avatarUrl = ensureHttps(avatarUrl),
                levelText = levelText.trim(),
                checkedIn = checkedIn,
                isSuperTopic = isSuperTopic || cid.startsWith("100808"),
                followCountText = followCountText,
                postCountText = postCountText,
            )
        }

        // 1. `weibo.com/ajax/profile/topicContent` (`data.list`)
        (dataObj?.get("list") as? JsonArray)?.forEach { el ->
            val obj = el as? JsonObject ?: return@forEach
            val title = obj.str("topic_name") ?: obj.str("title")
            val schemeOrUrl = obj.str("link") ?: obj.str("url") ?: obj.str("containerid") ?: obj.str("oid")
            val cid = normalizeContainerId(schemeOrUrl)
            val sub = obj.str("content1") ?: obj.str("desc") ?: ""
            val level = obj.str("level")?.takeIf { it.isNotBlank() }?.let { "Lv.$it" } ?: ""
            val pic = obj.str("pic") ?: obj.str("avatar") ?: ""
            val checkedIn = obj["is_sign"]?.jsonPrimitive?.intOrNull == 1 ||
                obj.str("sign_status") == "1" ||
                (obj.str("button_text")?.contains("已签") == true)
            addTopic(
                containerId = cid,
                title = title,
                subtitle = sub,
                avatarUrl = pic,
                levelText = level,
                checkedIn = checkedIn,
                isSuperTopic = true,
            )
        }

        // 2. `m.weibo.cn` cards (`100803_-_followsuper` or `100103type=38`)
        fun scanCard(card: JsonObject) {
            val cardType = card["card_type"]?.jsonPrimitive?.intOrNull
            val rawTitle = card.str("title_sub")
                ?: card.str("topic_title")
                ?: card.str("title")
                ?: card.str("word")
            val scheme = card.str("scheme").orEmpty()
            val cid = normalizeContainerId(card.str("itemid") ?: scheme)
            val sub = listOf(card.str("desc1").orEmpty(), card.str("desc2").orEmpty(), card.str("desc").orEmpty())
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            val pic = card.str("pic").orEmpty()
            val btnName = ((card["buttons"] as? JsonArray)?.firstOrNull() as? JsonObject)?.str("name").orEmpty()
            val checkedIn = btnName.contains("已签")
            val isSuper = cid.startsWith("100808") || scheme.contains("100808") || card.str("card_type_name") == "超话"
            if (!rawTitle.isNullOrBlank() && cardType != 11) {
                addTopic(
                    containerId = cid,
                    title = rawTitle,
                    subtitle = sub,
                    avatarUrl = pic,
                    checkedIn = checkedIn,
                    isSuperTopic = isSuper,
                )
            }
            (card["card_group"] as? JsonArray)?.forEach { el ->
                (el as? JsonObject)?.let(::scanCard)
            }
        }
        (root["cards"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::scanCard) }
        (dataObj?.get("cards") as? JsonArray)?.forEach { (it as? JsonObject)?.let(::scanCard) }

        return result.distinctBy { if (it.containerId.startsWith("100808")) it.containerId else it.title.lowercase() }
    }

    fun parseSuperTopicDetailPage(
        root: JsonObject,
        containerId: String,
        page: Int = 1,
    ): SuperTopicFeedPage {
        val dataObj = root["data"] as? JsonObject
        val pageInfo = dataObj?.get("pageInfo") as? JsonObject
        val detail = pageInfo?.let { info ->
            val title = info.str("page_title")
                ?: info.str("title_top")
                ?: info.str("nick")
                ?: containerId
            val portrait = ensureHttps(info.str("portrait").orEmpty())
            val cover = ensureHttps(info.str("page_pic") ?: info.str("bg_pic") ?: portrait)
            val desc = info.str("desc_more")?.takeIf { it.isNotBlank() }
                ?: info.str("desc")
                ?: ""
            val content1 = info.str("content1").orEmpty()
            val content2 = info.str("content2").orEmpty()
            val toolbar = info["toolbar_menus"] as? JsonArray
            var isFollowed = false
            var checkedIn = false
            var checkInScheme: String? = null
            toolbar?.forEach { el ->
                val btn = el as? JsonObject ?: return@forEach
                val name = btn.str("name").orEmpty()
                val params = btn["params"] as? JsonObject
                if (name.contains("已关注")) isFollowed = true
                if (name.contains("已签")) checkedIn = true
                if (name.contains("签到") || btn.str("type") == "checkin") {
                    checkInScheme = btn.str("scheme") ?: params?.str("scheme")
                }
            }
            val item = SuperTopicItem(
                containerId = containerId,
                title = title.trim('#'),
                subtitle = listOf(content1, content2).filter { it.isNotBlank() }.joinToString(" · "),
                avatarUrl = portrait,
                checkedIn = checkedIn,
                isSuperTopic = true,
                followCountText = content1,
                postCountText = content2,
            )
            SuperTopicDetail(
                item = item,
                coverUrl = cover,
                description = desc,
                readCountText = content2,
                isFollowed = isFollowed,
                checkInButtonScheme = checkInScheme,
            )
        }

        val timeline = parseTimelinePage(root)
        val hasMore = timeline.statuses.isNotEmpty() && (timeline.hasMore || timeline.statuses.size >= 8)
        return SuperTopicFeedPage(
            detail = detail,
            statuses = timeline.statuses,
            nextPage = page + 1,
            hasMore = hasMore,
        )
    }

    fun parseFavoritesPage(root: JsonObject, page: Int = 1): TimelinePageResult {
        val dataEl = root["data"]
        val dataObj = dataEl as? JsonObject
        val arr = (dataObj?.get("status") as? JsonArray)
            ?: (dataObj?.get("list") as? JsonArray)
            ?: (dataObj?.get("favorites") as? JsonArray)
            ?: (dataEl as? JsonArray)
            ?: (root["favorites"] as? JsonArray)
            ?: (root["statuses"] as? JsonArray)
        val statuses = arr?.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val inner = (obj["status"] as? JsonObject) ?: (obj["mblog"] as? JsonObject) ?: obj
            parseStatus(inner)
        }?.distinctBy { it.mid }.orEmpty()

        val totalPage = root["total_page"]?.jsonPrimitive?.intOrNull
            ?: dataObj?.get("total_page")?.jsonPrimitive?.intOrNull
        val countPerPage = root["count"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 } ?: 20
        val total = dataObj?.get("total_number")?.jsonPrimitive?.intOrNull
            ?: root["total_number"]?.jsonPrimitive?.intOrNull
        val hasMore = when {
            statuses.isEmpty() -> false
            totalPage != null -> page < totalPage
            total != null -> page * countPerPage < total
            else -> statuses.size >= 10
        }
        return TimelinePageResult(
            statuses = statuses,
            nextMaxId = (page + 1).toString(),
            hasMore = hasMore,
        )
    }

    private fun normalizeIpLocation(raw: String?): String? {
        val cleaned = raw?.let(::cleanHtmlText)?.trim().orEmpty()
        if (cleaned.isBlank()) return null
        val stripped = cleaned
            .removePrefix("IP属地：")
            .removePrefix("IP属地:")
            .removePrefix("发布于")
            .removePrefix("来自")
            .trim()
        return if (stripped.isBlank()) null else "IP属地：$stripped"
    }
}
