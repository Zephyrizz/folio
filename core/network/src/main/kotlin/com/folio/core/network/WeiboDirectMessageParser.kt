package com.folio.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Pure Kotlin parser for Weibo WebIM (`api.weibo.com/webim/...` and `rm.api.weibo.com/2/remind/push_count.json`).
 */
object WeiboDirectMessageParser {
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonpWrapperRegex = Regex("""^\s*[A-Za-z0-9_$.]+\s*\((.*)\)\s*;?\s*$""", setOf(RegexOption.DOT_MATCHES_ALL))

    fun parseContactPage(
        root: JsonObject,
        isStrangerList: Boolean = false,
    ): DirectMessageContactPage {
        val contactsArr = root["contacts"] as? JsonArray ?: JsonArray(emptyList())
        val conversations = mutableListOf<DirectMessageConversation>()

        var hasStrangerFolder = false
        var strangerFolderUnread = 0
        var strangerFolderPreview = ""
        var strangerFolderTime = ""

        contactsArr.forEach { el ->
            val entry = el as? JsonObject ?: return@forEach
            val userObj = entry["user"] as? JsonObject ?: return@forEach
            val msgObj = entry["message"] as? JsonObject

            val userType = userObj["type"]?.jsonPrimitive?.intOrNull ?: 1
            val rawUid = userObj.strVal("idstr") ?: userObj.strVal("id") ?: "0"
            val unreadCount = (entry["unread_count"]?.jsonPrimitive?.intOrNull ?: 0).coerceAtLeast(0)

            // Virtual folder for unfollowed/stranger messages: id == -100 or type == 3
            if (!isStrangerList && (rawUid == "-100" || userType == 3)) {
                hasStrangerFolder = true
                strangerFolderUnread = unreadCount
                val parsedFolderMsg = msgObj?.let(::parseSingleMessage)
                strangerFolderPreview = parsedFolderMsg?.let(::summaryForConversation).orEmpty()
                strangerFolderTime = parsedFolderMsg?.let {
                    WeiboTimeFormatter.displayTime(it.createdAtEpochMs, it.createdAt)
                }.orEmpty()
                return@forEach
            }

            // Stage 1: exclude group chats (type == 2 or 15+ digit IDs) & virtual/system folders (type == 12 or <= 0)
            val isGroup = userType == 2 || rawUid.length >= 15
            val isVirtualOrSystem = userType == 12 || rawUid == "0" || rawUid.startsWith("-")
            if (isGroup || isVirtualOrSystem) return@forEach

            val parsedMsg = msgObj?.let(::parseSingleMessage)
            val displayUser = parseContactUser(userObj, rawUid)
            val remark = userObj.strVal("remark").orEmpty()
            val position = userObj["position"]?.jsonPrimitive?.intOrNull ?: 0
            val isBlockedRaw = userObj["is_blocked"]?.jsonPrimitive?.content?.lowercase()
            val isBlocked = isBlockedRaw == "true" || isBlockedRaw == "1"
            val epochMs = parsedMsg?.createdAtEpochMs ?: 0L
            val timeFallback = parsedMsg?.createdAt.orEmpty()
            val lastMessageTime = if (epochMs > 0L || timeFallback.isNotBlank()) {
                WeiboTimeFormatter.displayTime(epochMs, timeFallback)
            } else {
                ""
            }

            conversations += DirectMessageConversation(
                peerUid = rawUid,
                peerUser = displayUser,
                remark = remark,
                lastMessageId = parsedMsg?.id.orEmpty(),
                lastMessageText = parsedMsg?.let(::summaryForConversation).orEmpty(),
                lastMessageTime = lastMessageTime,
                lastMessageEpochMs = epochMs,
                unreadCount = unreadCount,
                isPinned = position > 0,
                isBlocked = isBlocked,
                isStranger = isStrangerList,
            )
        }

        val nextCursor = root["next_cursor"]?.jsonPrimitive?.longOrNull ?: 0L
        val totalNumber = root["totalNumber"]?.jsonPrimitive?.intOrNull
            ?: root["total_number"]?.jsonPrimitive?.intOrNull
            ?: conversations.size

        return DirectMessageContactPage(
            conversations = conversations.distinctBy { it.peerUid },
            nextCursor = nextCursor,
            hasMore = nextCursor > 0L && conversations.isNotEmpty(),
            totalNumber = totalNumber,
            hasStrangerFolder = hasStrangerFolder,
            strangerFolderUnread = strangerFolderUnread,
            strangerFolderPreview = strangerFolderPreview,
            strangerFolderTime = strangerFolderTime,
        )
    }

    fun parseHistoryPage(
        root: JsonObject,
        countHint: Int = 20,
    ): DirectMessageHistoryPage {
        val rawMessages = (root["direct_messages"] as? JsonArray)
            ?.mapNotNull { el -> (el as? JsonObject)?.let(::parseSingleMessage) }
            .orEmpty()
        val ascending = rawMessages.sortedWith(
            compareBy<DirectMessageItem>(
                { if (it.createdAtEpochMs > 0L) it.createdAtEpochMs else Long.MAX_VALUE },
                { it.id.toLongOrNull() ?: 0L },
                { it.id },
            ),
        ).distinctBy { it.id }

        val oldestId = ascending.firstOrNull()?.id ?: "0"
        val nextCursor = root["next_cursor"]?.jsonPrimitive?.longOrNull ?: 0L
        val hasMore = ascending.isNotEmpty() && (nextCursor > 0L || rawMessages.size >= countHint)

        return DirectMessageHistoryPage(
            messages = ascending,
            nextMaxId = oldestId,
            hasMore = hasMore,
            lastReadMid = root.strVal("last_read_mid").orEmpty(),
            following = root["following"]?.jsonPrimitive?.content != "false",
        )
    }

    fun parseSingleMessage(obj: JsonObject): DirectMessageItem {
        val id = obj.strVal("idstr") ?: obj.strVal("mid") ?: obj.strVal("id") ?: "0"
        val senderObj = obj["sender"] as? JsonObject
        val senderUid = obj.strVal("sender_id")
            ?: senderObj?.strVal("idstr")
            ?: senderObj?.strVal("id")
            ?: "0"
        val recipientUid = obj.strVal("recipient_id")
            ?: (obj["recipient"] as? JsonObject)?.strVal("idstr")
            ?: (obj["recipient"] as? JsonObject)?.strVal("id")
            ?: "0"

        val senderScreenName = obj.strVal("sender_screen_name")
            ?: senderObj?.strVal("screen_name")
            ?: ""
        val senderAvatarUrl = WeiboJsonParser.ensureHttps(
            senderObj?.strVal("avatar_large")
                ?: senderObj?.strVal("profile_image_url")
                ?: "",
        )

        val createdRaw = obj.strVal("created_at").orEmpty()
        val extObj = obj["ext_text"] as? JsonObject
        val dmSendTime = extObj?.get("dm_send_time")?.jsonPrimitive?.longOrNull ?: 0L
        val createdAtEpochMs = if (dmSendTime > 0L) {
            dmSendTime
        } else {
            WeiboTimeFormatter.parseWeiboEpochMillis(createdRaw) ?: 0L
        }

        val mediaType = obj["media_type"]?.jsonPrimitive?.intOrNull ?: 0
        val recallStatus = obj["recall_status"]?.jsonPrimitive?.intOrNull ?: 0
        val isRecalled = recallStatus == 1
        val rawText = obj.strVal("text").orEmpty()
        val cleanedText = WeiboJsonParser.cleanHtmlText(rawText)

        // Collect attachments from `att_ids[]`, `fid`, and comma-separated `fids`
        val fidList = linkedSetOf<String>()
        (obj["att_ids"] as? JsonArray)?.forEach { el ->
            (el as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() && it != "0" }?.let(fidList::add)
        }
        obj.strVal("fid")?.trim()?.takeIf { it.isNotEmpty() && it != "0" }?.let(fidList::add)
        obj.strVal("fids")?.split(',')?.forEach { part ->
            part.trim().takeIf { it.isNotEmpty() && it != "0" }?.let(fidList::add)
        }
        val attachments = fidList.map { fid ->
            val mediaUrl = "https://upload.api.weibo.com/2/mss/msget?source=$WEBIM_SOURCE&fid=$fid"
            DirectMessageAttachment(
                fid = fid,
                thumbnailUrl = mediaUrl,
                originalUrl = mediaUrl,
            )
        }

        // Collect direct image URLs from `pic_infos[]`
        val picUrls = mutableListOf<String>()
        (obj["pic_infos"] as? JsonArray)?.forEach { el ->
            val pObj = el as? JsonObject ?: return@forEach
            val picUrl = pObj.strVal("original_pic")
                ?: pObj.strVal("large_pic")
                ?: pObj.strVal("thumbnail_pic")
            if (!picUrl.isNullOrBlank()) {
                picUrls += WeiboJsonParser.ensureHttps(picUrl)
            }
        }

        val card = parseUrlObjectsCard(obj)

        val mediaKind = classifyMediaKind(
            mediaType = mediaType,
            text = cleanedText,
            attachments = attachments,
            picUrls = picUrls,
            card = card,
        )

        return DirectMessageItem(
            id = id,
            senderUid = senderUid,
            recipientUid = recipientUid,
            senderScreenName = senderScreenName,
            senderAvatarUrl = senderAvatarUrl,
            text = cleanedText,
            createdAt = createdRaw,
            createdAtEpochMs = createdAtEpochMs,
            mediaType = mediaType,
            mediaKind = mediaKind,
            isRecalled = isRecalled,
            attachments = attachments,
            imageUrls = picUrls,
            card = card,
        )
    }

    fun parseUploadFid(root: JsonObject): String? {
        val dataObj = root["data"] as? JsonObject
        return root.strVal("fid")
            ?: root.strVal("v_fid")
            ?: root.strVal("tovfid")
            ?: dataObj?.strVal("fid")
            ?: dataObj?.strVal("v_fid")
    }

    fun parseDmUnreadCounts(rawText: String): Pair<Int, Int> {
        val stripped = jsonpWrapperRegex.matchEntire(rawText.trim())?.groupValues?.getOrNull(1) ?: rawText.trim()
        if (stripped.isBlank()) return 0 to 0
        val root = runCatching { jsonParser.parseToJsonElement(stripped) as? JsonObject }.getOrNull() ?: return 0 to 0
        val dataObj = (root["data"] as? JsonObject) ?: root
        val dmTotal = (dataObj["dm_total"]?.jsonPrimitive?.intOrNull
            ?: dataObj["dm"]?.jsonPrimitive?.intOrNull
            ?: root["dm_total"]?.jsonPrimitive?.intOrNull
            ?: 0).coerceAtLeast(0)
        val dmPubTotal = (dataObj["dm_pub_total"]?.jsonPrimitive?.intOrNull
            ?: root["dm_pub_total"]?.jsonPrimitive?.intOrNull
            ?: 0).coerceAtLeast(0)
        return dmTotal to dmPubTotal
    }

    fun summaryForConversation(msg: DirectMessageItem): String {
        if (msg.isRecalled) return "对方撤回了一条消息"
        return when (msg.mediaKind) {
            DirectMessageMediaKind.IMAGE -> "[图片]"
            DirectMessageMediaKind.VOICE -> "[语音消息]"
            DirectMessageMediaKind.VIDEO -> "[视频]"
            DirectMessageMediaKind.FILE -> "[文件]"
            DirectMessageMediaKind.WEIBO_CARD -> msg.text.ifBlank {
                msg.card?.title?.takeIf { it.isNotBlank() }?.let { "[分享] $it" } ?: "[分享卡片]"
            }
            DirectMessageMediaKind.SYSTEM_LINK -> msg.text.ifBlank { "[链接消息]" }
            DirectMessageMediaKind.UNSUPPORTED -> msg.text.ifBlank { "[不支持的消息类型]" }
            DirectMessageMediaKind.TEXT -> msg.text
        }
    }

    private fun parseContactUser(userObj: JsonObject, rawUid: String): WeiboUser {
        val screenName = userObj.strVal("screen_name")
            ?: userObj.strVal("name")
            ?: "微博用户"
        val avatar = WeiboJsonParser.ensureHttps(
            userObj.strVal("avatar_large")
                ?: userObj.strVal("profile_image_url")
                ?: "",
        )
        return WeiboUser(
            uid = rawUid,
            screenName = screenName,
            avatarUrl = avatar,
            avatarOriginalUrl = avatar,
            verified = userObj["verified"]?.jsonPrimitive?.content == "true",
            verifiedType = userObj["verified_type"]?.jsonPrimitive?.intOrNull ?: -1,
        )
    }

    private fun parseUrlObjectsCard(obj: JsonObject): DirectMessageCard? {
        val arr = (obj["url_objects"] as? JsonArray)
            ?: (obj["urlObjectsWithOutTransition"] as? JsonArray)
            ?: return null
        for (el in arr) {
            val item = el as? JsonObject ?: continue
            val info = item["info"] as? JsonObject
            val outerObj = item["object"] as? JsonObject
            val innerObj = outerObj?.get("object") as? JsonObject
            val targetObj = innerObj ?: outerObj ?: item

            val rawUrl = targetObj.strVal("url")
                ?: info?.strVal("url_long")
                ?: info?.strVal("url_short")
                ?: ""
            val title = targetObj.strVal("display_name")
                ?: targetObj.strVal("title")
                ?: info?.strVal("title")
                ?: ""
            val summary = targetObj.strVal("summary")
                ?: targetObj.strVal("content")
                ?: ""
            val authorName = (targetObj["author"] as? JsonObject)?.strVal("display_name")
                ?: (targetObj["author"] as? JsonObject)?.strVal("screen_name")
                ?: ""
            val imageUrl = (targetObj["image"] as? JsonObject)?.strVal("url")
                ?.let(WeiboJsonParser::ensureHttps)
                ?.takeIf { it.isNotBlank() }
            val objectType = outerObj?.strVal("object_type")
                ?: targetObj.strVal("object_type")
                ?: ""

            if (title.isNotBlank() || summary.isNotBlank() || rawUrl.isNotBlank()) {
                return DirectMessageCard(
                    title = WeiboJsonParser.cleanHtmlText(title),
                    summary = WeiboJsonParser.cleanHtmlText(summary),
                    authorName = authorName,
                    url = WeiboJsonParser.ensureHttps(rawUrl),
                    imageUrl = imageUrl,
                    objectType = objectType,
                )
            }
        }
        return null
    }

    private fun classifyMediaKind(
        mediaType: Int,
        text: String,
        attachments: List<DirectMessageAttachment>,
        picUrls: List<String>,
        card: DirectMessageCard?,
    ): DirectMessageMediaKind {
        return when {
            mediaType == 1 || picUrls.isNotEmpty() || (mediaType == 0 && attachments.isNotEmpty() && text.contains("图片")) ->
                DirectMessageMediaKind.IMAGE
            mediaType == 10 -> DirectMessageMediaKind.VIDEO
            mediaType == 5 -> DirectMessageMediaKind.FILE
            mediaType == 2 || mediaType == 4 || text == "[语音]" || text.contains("语音消息") ->
                DirectMessageMediaKind.VOICE
            mediaType == 13 || mediaType == 17 -> DirectMessageMediaKind.SYSTEM_LINK
            card != null -> DirectMessageMediaKind.WEIBO_CARD
            attachments.isNotEmpty() -> DirectMessageMediaKind.IMAGE
            text.isNotBlank() -> DirectMessageMediaKind.TEXT
            else -> DirectMessageMediaKind.UNSUPPORTED
        }
    }

    private fun JsonObject.strVal(key: String): String? {
        val prim = this[key] as? JsonPrimitive ?: return null
        return runCatching { prim.content }.getOrNull()?.takeIf { it.isNotBlank() && it != "null" }
    }
}
