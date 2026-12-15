package com.folio.core.network

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

data class DiscoveredStatusId(
    val mid: String,
    val mblogid: String? = null,
    val label: String,
)

data class ModernFeatureReport(
    val statusCount: Int = 0,
    val commentCount: Int = 0,
    val multiPicOver9Count: Int = 0,
    val mixedMediaCount: Int = 0,
    val livePhotoCount: Int = 0,
    val longArticleCount: Int = 0,
    val editedStatusCount: Int = 0,
    val ipLocationCount: Int = 0,
    val detectedFields: List<String> = emptyList(),
    val ipSamples: List<String> = emptyList(),
    val discoveredIds: List<DiscoveredStatusId> = emptyList(),
    val sampleLines: List<String> = emptyList(),
) {
    fun merge(other: ModernFeatureReport): ModernFeatureReport {
        val mergedFields = (detectedFields + other.detectedFields).distinct()
        val mergedIps = (ipSamples + other.ipSamples).distinct().take(12)
        val mergedIds = (discoveredIds + other.discoveredIds).distinctBy { it.mid }.take(12)
        val mergedSamples = (sampleLines + other.sampleLines).distinct().take(12)
        return ModernFeatureReport(
            statusCount = statusCount + other.statusCount,
            commentCount = commentCount + other.commentCount,
            multiPicOver9Count = multiPicOver9Count + other.multiPicOver9Count,
            mixedMediaCount = mixedMediaCount + other.mixedMediaCount,
            livePhotoCount = livePhotoCount + other.livePhotoCount,
            longArticleCount = longArticleCount + other.longArticleCount,
            editedStatusCount = editedStatusCount + other.editedStatusCount,
            ipLocationCount = ipLocationCount + other.ipLocationCount,
            detectedFields = mergedFields,
            ipSamples = mergedIps,
            discoveredIds = mergedIds,
            sampleLines = mergedSamples,
        )
    }
}

/**
 * Inspects JSON responses from both `m.weibo.cn` and `weibo.com/ajax` for the 6 V1 modern Weibo features:
 * 1. >9 pics (18-pic)
 * 2. Mixed photo + video/livephoto (`mix_media_info`, `mix_media_ids`, `is_show_mixed`)
 * 3. Live Photo (`type == "livephoto"` or `video` / `videoSrc` on pics/pic_infos/mix_media_info)
 * 4. Long article / long text (`isLongText`, `longText`, `longTextContent`, `page_info.type=article`)
 * 5. Edited status / edit history (`edit_count`, `edit_at`, `version`, `status_title`/`title`)
 * 6. IP location (`region_name`, `status_province`, `user.ip_location`, comment `source`)
 */
object ModernFeatureInspector {
    private val htmlTagRegex = Regex("<[^>]+>")
    private val mblogUrlRegex = Regex("""weibo\.com/\d+/([A-Za-z0-9]+)""")

    fun inspectPayload(root: JsonObject): ModernFeatureReport {
        val statuses = collectStatuses(root)
        val comments = collectComments(root)
        val hotSearchIds = collectHotSearchIds(root)

        var over9 = 0
        var mixed = 0
        var livePhoto = 0
        var longArticle = 0
        var edited = 0
        var ipCount = 0

        val fields = linkedSetOf<String>()
        val ipSamples = linkedSetOf<String>()
        val discoveredIds = linkedMapOf<String, DiscoveredStatusId>()
        val samples = mutableListOf<String>()

        hotSearchIds.forEach { discoveredIds.putIfAbsent(it.mid, it) }

        for (st in statuses) {
            val mid = st.str("mid") ?: st.str("idstr") ?: st.str("id")
            val mblogid = st.str("mblogid") ?: st.str("bid")
            val userObj = st["user"] as? JsonObject
            val screenName = userObj?.str("screen_name") ?: "未知用户"

            if (!mid.isNullOrBlank()) {
                val previewWord = stripHtml(st.str("text").orEmpty()).take(14)
                discoveredIds.putIfAbsent(
                    mid,
                    DiscoveredStatusId(
                        mid = mid,
                        mblogid = mblogid,
                        label = "@$screenName ${previewWord.ifBlank { mid }}",
                    ),
                )
            }

            // 1. 18-pic (>9)
            val picIdsCount = (st["pic_ids"] as? JsonArray)?.size ?: 0
            val picNum = st["pic_num"]?.jsonPrimitive?.intOrNull ?: 0
            val picsCount = (st["pics"] as? JsonArray)?.size ?: 0
            val picInfosCount = (st["pic_infos"] as? JsonObject)?.size ?: 0
            val maxPicCount = maxOf(picIdsCount, picNum, picsCount, picInfosCount)
            if (maxPicCount > 9) {
                over9++
                fields += "18图(picCount=$maxPicCount)"
            }

            // 2. Mixed media
            val mixMediaInfo = st["mix_media_info"] as? JsonObject
            val mixItems = mixMediaInfo?.get("items") as? JsonArray
            val mixIds = st["mix_media_ids"] as? JsonArray
            val isShowMixed = st["is_show_mixed"]?.jsonPrimitive?.booleanOrNull == true
            val hasMix = (mixItems != null && mixItems.isNotEmpty()) ||
                (mixMediaInfo != null && mixMediaInfo.isNotEmpty()) ||
                (mixIds != null && mixIds.isNotEmpty()) ||
                isShowMixed
            if (hasMix) {
                mixed++
                fields += "混排(mix_media)"
            }

            // 3. Live Photo
            if (hasLivePhoto(st)) {
                livePhoto++
                fields += "实况图(LivePhoto)"
            }

            // 4. Long article / long text
            val pageInfo = st["page_info"] as? JsonObject
            val pageType = pageInfo?.str("type")
            val objectType = pageInfo?.str("object_type")
            val pageUrl = pageInfo?.str("page_url").orEmpty()
            val hasLongText = st["isLongText"]?.jsonPrimitive?.booleanOrNull == true ||
                st.containsKey("longText") ||
                !st.str("longTextContent").isNullOrBlank()
            val isArticle = pageType.equals("article", ignoreCase = true) ||
                objectType.equals("article", ignoreCase = true) ||
                pageUrl.contains("ttarticle", ignoreCase = true)
            if (isArticle || hasLongText) {
                longArticle++
                if (isArticle) fields += "长文章(article)"
                if (hasLongText) fields += "长文本(isLongText/longTextContent)"
            }

            // 5. Edited status / edit history
            val editCount = st["edit_count"]?.jsonPrimitive?.intOrNull ?: 0
            val editAt = st.str("edit_at")
            val version = st["version"]?.jsonPrimitive?.intOrNull
            val titleText = (st["status_title"] as? JsonObject)?.str("text")
                ?: (st["title"] as? JsonObject)?.str("text")
                ?: st.str("title")
            val isEdited = editCount > 0 ||
                !editAt.isNullOrBlank() ||
                version != null ||
                (titleText?.contains("已编辑") == true)
            if (isEdited) {
                edited++
                fields += if (editCount > 0) "已编辑(edit_count=$editCount)" else "已编辑/编辑历史"
            }

            // 6. IP location on status/user
            val regionName = st.str("region_name")
            val statusProvince = st.str("status_province")
            val userIp = userObj?.str("ip_location")
            val statusIp = regionName?.takeIf { it.isNotBlank() }
                ?: statusProvince?.takeIf { it.isNotBlank() }
                ?: userIp?.takeIf { it.isNotBlank() }
            if (statusIp != null) {
                ipCount++
                fields += "IP属地(正文)"
                ipSamples += "正文 @$screenName: $statusIp"
            }

            if (samples.size < 8) {
                val rawText = st.str("text_raw") ?: st.str("longTextContent") ?: st.str("text").orEmpty()
                val cleanText = stripHtml(rawText).replace('\n', ' ').trim().take(52)
                val ipBadge = statusIp?.let { " [$it]" }.orEmpty()
                samples += "@$screenName$ipBadge [${mid ?: "?"}]: $cleanText"
            }
        }

        for (comment in comments) {
            val commentUser = (comment["user"] as? JsonObject)?.str("screen_name") ?: "评论用户"
            val commentSource = comment.str("source")
            val commentUserIp = (comment["user"] as? JsonObject)?.str("ip_location")
            val ip = commentSource?.takeIf { it.isNotBlank() }
                ?: commentUserIp?.takeIf { it.isNotBlank() }
            if (ip != null) {
                ipCount++
                fields += "IP属地(评论)"
                ipSamples += "评论 @$commentUser: $ip"
            }
            if (samples.size < 8) {
                val text = stripHtml(comment.str("text").orEmpty()).replace('\n', ' ').trim().take(42)
                val ipTag = ip?.let { " [$it]" }.orEmpty()
                samples += "💬 @$commentUser$ipTag: $text"
            }
        }

        // Also inspect allGroups or hotSearch summaries for helpful display lines
        if (samples.isEmpty()) {
            val dataObj = root["data"] as? JsonObject
            val realtime = dataObj?.get("realtime") as? JsonArray
            realtime?.take(5)?.forEach { item ->
                (item as? JsonObject)?.let { hot ->
                    val word = hot.str("word") ?: hot.str("note")
                    val mid = hot.str("mid")
                    if (!word.isNullOrBlank()) {
                        samples += "🔥 $word" + (mid?.let { " [mid=$it]" }.orEmpty())
                    }
                }
            }
        }

        return ModernFeatureReport(
            statusCount = statuses.size,
            commentCount = comments.size,
            multiPicOver9Count = over9,
            mixedMediaCount = mixed,
            livePhotoCount = livePhoto,
            longArticleCount = longArticle,
            editedStatusCount = edited,
            ipLocationCount = ipCount,
            detectedFields = fields.toList(),
            ipSamples = ipSamples.toList().take(10),
            discoveredIds = discoveredIds.values.toList().take(10),
            sampleLines = samples,
        )
    }

    private fun hasLivePhoto(status: JsonObject): Boolean {
        val picInfos = status["pic_infos"] as? JsonObject
        if (picInfos != null) {
            for (value in picInfos.values) {
                val obj = value as? JsonObject ?: continue
                if (obj.str("type").equals("livephoto", ignoreCase = true) ||
                    !obj.str("video").isNullOrBlank()
                ) {
                    return true
                }
            }
        }

        val pics = status["pics"] as? JsonArray
        if (pics != null) {
            for (el in pics) {
                val obj = el as? JsonObject ?: continue
                if (obj.str("type").equals("livephoto", ignoreCase = true) ||
                    !obj.str("videoSrc").isNullOrBlank()
                ) {
                    return true
                }
            }
        }

        val mixItems = (status["mix_media_info"] as? JsonObject)?.get("items") as? JsonArray
        if (mixItems != null) {
            for (el in mixItems) {
                val obj = el as? JsonObject ?: continue
                val dataObj = obj["data"] as? JsonObject
                if (obj.str("type").equals("livephoto", ignoreCase = true) ||
                    !dataObj?.str("video").isNullOrBlank() ||
                    !dataObj?.str("videoSrc").isNullOrBlank()
                ) {
                    return true
                }
            }
        }
        return false
    }

    private fun collectStatuses(root: JsonObject): List<JsonObject> {
        val result = mutableListOf<JsonObject>()
        val seenIds = hashSetOf<String>()

        fun addStatusWithRetweet(st: JsonObject) {
            val uniqueKey = st.str("mid") ?: st.str("idstr") ?: st.str("id") ?: st.hashCode().toString()
            if (seenIds.add(uniqueKey)) {
                result += st
            }
            (st["retweeted_status"] as? JsonObject)?.let { rt ->
                val rtKey = rt.str("mid") ?: rt.str("idstr") ?: rt.str("id") ?: rt.hashCode().toString()
                if (seenIds.add("rt_$rtKey")) {
                    result += rt
                }
            }
        }

        fun scanStatusArray(arr: JsonArray?) {
            arr?.forEach { el ->
                (el as? JsonObject)?.let(::addStatusWithRetweet)
            }
        }

        fun scanCardsArray(arr: JsonArray?) {
            arr?.forEach { el ->
                val card = el as? JsonObject ?: return@forEach
                (card["mblog"] as? JsonObject)?.let(::addStatusWithRetweet)
                (card["card_group"] as? JsonArray)?.let(::scanCardsArray)
            }
        }

        scanStatusArray(root["statuses"] as? JsonArray)
        scanCardsArray(root["cards"] as? JsonArray)

        val dataObj = root["data"] as? JsonObject
        if (dataObj != null) {
            scanStatusArray(dataObj["statuses"] as? JsonArray)
            scanCardsArray(dataObj["cards"] as? JsonArray)
            if (dataObj.containsKey("id") || dataObj.containsKey("mid") || !dataObj.str("longTextContent").isNullOrBlank()) {
                addStatusWithRetweet(dataObj)
            }
        }

        if (result.isEmpty() && (root.containsKey("id") || root.containsKey("mid") || !root.str("longTextContent").isNullOrBlank())) {
            addStatusWithRetweet(root)
        }

        return result
    }

    private fun collectComments(root: JsonObject): List<JsonObject> {
        val result = mutableListOf<JsonObject>()

        fun addCommentTree(comment: JsonObject) {
            result += comment
            (comment["comments"] as? JsonArray)?.forEach { nested ->
                (nested as? JsonObject)?.let(::addCommentTree)
            }
        }

        val dataEl = root["data"]
        when (dataEl) {
            is JsonArray -> dataEl.forEach { (it as? JsonObject)?.let(::addCommentTree) }
            is JsonObject -> {
                (dataEl["data"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::addCommentTree) }
            }
            else -> Unit
        }
        (root["comments"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::addCommentTree) }
        return result
    }

    private fun collectHotSearchIds(root: JsonObject): List<DiscoveredStatusId> {
        val list = mutableListOf<DiscoveredStatusId>()
        val dataObj = root["data"] as? JsonObject ?: return list

        fun parseHotItem(item: JsonObject) {
            val mid = item.str("mid") ?: return
            if (mid.isBlank()) return
            val word = item.str("word") ?: item.str("note") ?: mid
            val url = item.str("url").orEmpty()
            val mblogid = mblogUrlRegex.find(url)?.groupValues?.getOrNull(1)
            list += DiscoveredStatusId(mid = mid, mblogid = mblogid, label = word.take(18))
        }

        (dataObj["hotgov"] as? JsonObject)?.let(::parseHotItem)
        (dataObj["hotgovs"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::parseHotItem) }
        (dataObj["realtime"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(::parseHotItem) }
        return list
    }

    private fun stripHtml(raw: String): String = raw.replace(htmlTagRegex, " ")

    private fun JsonObject.str(key: String): String? {
        val el: JsonElement = this[key] ?: return null
        return runCatching { el.jsonPrimitive.content }.getOrNull()
    }
}
