package com.folio.core.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import java.util.concurrent.TimeUnit

data class ApiProbeResult(
    val endpoint: String,
    val channel: ProbeChannel,
    val requestUrl: String,
    val httpCode: Int,
    val succeeded: Boolean,
    val requiresLogin: Boolean = false,
    val weiboOk: Int? = null,
    val weiboErrorMsg: String? = null,
    val featureReport: ModernFeatureReport? = null,
    val rawPreview: String = "",
    val exceptionMessage: String? = null,
)

class ModernWeiboProbeRepository(
    val sessionStore: WeiboSessionStore = WeiboSessionStore(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(WeiboCookieJar(sessionStore))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(WeiboHeaderInterceptor(sessionStore))
        .addInterceptor(
            HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
        )
        .build()

    private val mobileApi: WeiboMobileWebApi = Retrofit.Builder()
        .baseUrl("https://m.weibo.cn/")
        .client(okHttpClient)
        .build()
        .create(WeiboMobileWebApi::class.java)

    private val webAjaxApi: WeiboWebAjaxApi = Retrofit.Builder()
        .baseUrl("https://weibo.com/")
        .client(okHttpClient)
        .build()
        .create(WeiboWebAjaxApi::class.java)

    suspend fun probeSessionConfig(): ApiProbeResult = withContext(Dispatchers.IO) {
        executeProbe("m.weibo.cn/api/config", ProbeChannel.MOBILE_WEB) {
            mobileApi.getConfig()
        }.also { result ->
            val raw = result.rawPreview
            runCatching {
                val root = json.parseToJsonElement(raw) as? JsonObject ?: return@runCatching
                val data = root["data"] as? JsonObject ?: return@runCatching
                val loggedIn = data["login"]?.jsonPrimitive?.booleanOrNull == true
                val uid = runCatching { data["uid"]?.jsonPrimitive?.content }.getOrNull()
                val st = runCatching { data["st"]?.jsonPrimitive?.content }.getOrNull()
                sessionStore.updateFromConfig(loggedIn = loggedIn, uid = uid, stToken = st)
            }
        }
    }

    suspend fun probeHotSearch(): ApiProbeResult = withContext(Dispatchers.IO) {
        executeProbe("ajax/side/hotSearch", ProbeChannel.WEB_AJAX) {
            webAjaxApi.getHotSearch()
        }
    }

    suspend fun probeAllGroups(): ApiProbeResult = withContext(Dispatchers.IO) {
        val result = executeProbe("ajax/feed/allGroups", ProbeChannel.WEB_AJAX) {
            webAjaxApi.getAllGroups()
        }
        val groupNames = extractGroupNames(result.rawPreview)
        if (groupNames.isEmpty()) {
            result
        } else {
            val baseReport = result.featureReport ?: ModernFeatureReport()
            result.copy(
                featureReport = baseReport.copy(
                    sampleLines = listOf("分组列表(${groupNames.size}): ${groupNames.take(10).joinToString(" · ")}") +
                        baseReport.sampleLines,
                ),
            )
        }
    }

    suspend fun probeFriendsTimeline(channel: ProbeChannel, maxId: String? = null): ApiProbeResult =
        withContext(Dispatchers.IO) {
            when (channel) {
                ProbeChannel.MOBILE_WEB -> executeProbe("m.weibo.cn/feed/friends", channel) {
                    mobileApi.getFriendsTimeline(maxId = maxId)
                }
                ProbeChannel.WEB_AJAX -> executeProbe("ajax/feed/friendstimeline", channel) {
                    webAjaxApi.getFriendsTimeline(maxId = maxId)
                }
            }
        }

    suspend fun probeStatusBundle(statusId: String, channel: ProbeChannel): ApiProbeResult =
        withContext(Dispatchers.IO) {
            val cleanId = statusId.trim()
            if (cleanId.isBlank()) {
                return@withContext ApiProbeResult(
                    endpoint = "status_bundle",
                    channel = channel,
                    requestUrl = "",
                    httpCode = 0,
                    succeeded = false,
                    exceptionMessage = "请先输入或点选一条微博 ID",
                )
            }

            when (channel) {
                ProbeChannel.MOBILE_WEB -> probeMobileStatusBundle(cleanId)
                ProbeChannel.WEB_AJAX -> probeWebAjaxStatusBundle(cleanId)
            }
        }

    suspend fun probeEditHistory(mid: String): ApiProbeResult = withContext(Dispatchers.IO) {
        executeProbe("ajax/statuses/editHistory", ProbeChannel.WEB_AJAX) {
            webAjaxApi.getEditHistory(mid = mid.trim())
        }
    }

    suspend fun probeLikeStatus(mid: String, channel: ProbeChannel): ApiProbeResult = withContext(Dispatchers.IO) {
        val cleanMid = mid.trim()
        when (channel) {
            ProbeChannel.MOBILE_WEB -> {
                val st = sessionStore.currentStToken().orEmpty()
                if (st.isBlank()) {
                    return@withContext ApiProbeResult(
                        endpoint = "api/attitudes/create",
                        channel = channel,
                        requestUrl = "",
                        httpCode = 0,
                        succeeded = false,
                        requiresLogin = true,
                        exceptionMessage = "缺少 m.weibo.cn st 令牌，请先完成登录校验",
                    )
                }
                executeProbe("api/attitudes/create", channel) {
                    mobileApi.likeStatus(id = cleanMid, st = st)
                }
            }
            ProbeChannel.WEB_AJAX -> {
                val body = buildJsonObject { put("id", cleanMid) }.toString().toRequestBody(jsonMediaType)
                executeProbe("ajax/statuses/setLike", channel) {
                    webAjaxApi.setLike(body)
                }
            }
        }
    }

    suspend fun probeFavoriteStatus(mid: String): ApiProbeResult = withContext(Dispatchers.IO) {
        val body = buildJsonObject { put("id", mid.trim()) }.toString().toRequestBody(jsonMediaType)
        executeProbe("ajax/statuses/createFavorites", ProbeChannel.WEB_AJAX) {
            webAjaxApi.createFavorite(body)
        }
    }

    suspend fun probePostSelfOnly(content: String, channel: ProbeChannel): ApiProbeResult =
        withContext(Dispatchers.IO) {
            val cleanText = content.trim()
            if (cleanText.isBlank()) {
                return@withContext ApiProbeResult(
                    endpoint = "statuses/update",
                    channel = channel,
                    requestUrl = "",
                    httpCode = 0,
                    succeeded = false,
                    exceptionMessage = "测试微博内容不能为空",
                )
            }
            when (channel) {
                ProbeChannel.MOBILE_WEB -> {
                    val st = sessionStore.currentStToken().orEmpty()
                    if (st.isBlank()) {
                        return@withContext ApiProbeResult(
                            endpoint = "api/statuses/update",
                            channel = channel,
                            requestUrl = "",
                            httpCode = 0,
                            succeeded = false,
                            requiresLogin = true,
                            exceptionMessage = "缺少 m.weibo.cn st 令牌，请先登录",
                        )
                    }
                    executeProbe("api/statuses/update (visible=1)", channel) {
                        mobileApi.updateStatus(content = cleanText, visible = 1, st = st)
                    }
                }
                ProbeChannel.WEB_AJAX -> {
                    executeProbe("ajax/statuses/update (visible=1)", channel) {
                        webAjaxApi.updateStatus(content = cleanText, visible = 1)
                    }
                }
            }
        }

    private suspend fun probeMobileStatusBundle(statusId: String): ApiProbeResult {
        val showResult = executeProbe("m.weibo.cn/statuses/show", ProbeChannel.MOBILE_WEB) {
            mobileApi.showStatus(id = statusId)
        }
        if (!showResult.succeeded) return showResult

        val statusObj = extractPrimaryStatusObject(showResult.rawPreview)
        val numericMid = statusObj?.get("mid")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?: statusObj?.get("id")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?: statusId
        val isLongText = statusObj?.get("isLongText")?.jsonPrimitive?.booleanOrNull == true

        var merged = showResult.featureReport ?: ModernFeatureReport()
        val subSummaries = mutableListOf("show: HTTP ${showResult.httpCode} ok=${showResult.weiboOk}")

        if (isLongText) {
            val extRes = executeProbe("m.weibo.cn/statuses/extend", ProbeChannel.MOBILE_WEB) {
                mobileApi.extendStatus(id = numericMid)
            }
            subSummaries += "extend: HTTP ${extRes.httpCode} ok=${extRes.weiboOk}"
            extRes.featureReport?.let { merged = merged.merge(it) }
        }

        val cmtRes = executeProbe("m.weibo.cn/comments/hotflow", ProbeChannel.MOBILE_WEB) {
            mobileApi.getHotComments(id = numericMid, mid = numericMid)
        }
        subSummaries += "hotflow: HTTP ${cmtRes.httpCode} ok=${cmtRes.weiboOk}"
        cmtRes.featureReport?.let { merged = merged.merge(it) }

        return showResult.copy(
            endpoint = "m.weibo.cn 详情套件 (${subSummaries.joinToString(" | ")})",
            featureReport = merged,
        )
    }

    private suspend fun probeWebAjaxStatusBundle(statusId: String): ApiProbeResult {
        val showResult = executeProbe("ajax/statuses/show", ProbeChannel.WEB_AJAX) {
            webAjaxApi.showStatus(id = statusId)
        }
        if (!showResult.succeeded) return showResult

        val statusObj = extractPrimaryStatusObject(showResult.rawPreview)
        val numericMid = statusObj?.get("mid")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?: statusObj?.get("idstr")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?: statusId
        val mblogid = statusObj?.get("mblogid")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
            ?: statusId
        val isLongText = statusObj?.get("isLongText")?.jsonPrimitive?.booleanOrNull == true
        val editCount = statusObj?.get("edit_count")?.jsonPrimitive?.intOrNull ?: 0

        var merged = showResult.featureReport ?: ModernFeatureReport()
        val subSummaries = mutableListOf("show: HTTP ${showResult.httpCode} ok=${showResult.weiboOk}")

        if (isLongText) {
            val longRes = executeProbe("ajax/statuses/longtext", ProbeChannel.WEB_AJAX) {
                webAjaxApi.getLongText(id = mblogid)
            }
            subSummaries += "longtext: HTTP ${longRes.httpCode} ok=${longRes.weiboOk}"
            longRes.featureReport?.let { merged = merged.merge(it) }
        }

        val cmtRes = executeProbe("ajax/statuses/buildComments", ProbeChannel.WEB_AJAX) {
            webAjaxApi.getComments(id = numericMid)
        }
        subSummaries += "comments: HTTP ${cmtRes.httpCode} ok=${cmtRes.weiboOk}"
        cmtRes.featureReport?.let { merged = merged.merge(it) }

        if (editCount > 0) {
            val editRes = executeProbe("ajax/statuses/editHistory", ProbeChannel.WEB_AJAX) {
                webAjaxApi.getEditHistory(mid = numericMid)
            }
            subSummaries += "editHistory: HTTP ${editRes.httpCode} ok=${editRes.weiboOk}"
            editRes.featureReport?.let { merged = merged.merge(it) }
        }

        return showResult.copy(
            endpoint = "weibo.com 详情套件 (${subSummaries.joinToString(" | ")})",
            featureReport = merged,
        )
    }

    private suspend fun executeProbe(
        endpoint: String,
        channel: ProbeChannel,
        call: suspend () -> Response<ResponseBody>,
    ): ApiProbeResult {
        return try {
            val response = call()
            val reqUrl = response.raw().request.url.toString()
            val bodyText = (response.body() ?: response.errorBody())?.string().orEmpty()
            val preview = bodyText.take(4000)

            var weiboOk: Int? = null
            var weiboMsg: String? = null
            var report: ModernFeatureReport? = null

            runCatching {
                val root = json.parseToJsonElement(bodyText) as? JsonObject ?: return@runCatching
                weiboOk = root["ok"]?.jsonPrimitive?.intOrNull
                weiboMsg = runCatching { root["msg"]?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { root["message"]?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { root["errmsg"]?.jsonPrimitive?.content }.getOrNull()
                report = ModernFeatureInspector.inspectPayload(root)
            }

            val requiresLogin = weiboOk == -100 ||
                response.code() == 401 ||
                response.code() == 403 ||
                bodyText.contains("passport.weibo.com/sso/signin") ||
                bodyText.contains("weibo.com/login.php")

            val succeeded = response.isSuccessful && !requiresLogin && (weiboOk == null || weiboOk == 1)
            ApiProbeResult(
                endpoint = endpoint,
                channel = channel,
                requestUrl = reqUrl,
                httpCode = response.code(),
                succeeded = succeeded,
                requiresLogin = requiresLogin,
                weiboOk = weiboOk,
                weiboErrorMsg = weiboMsg ?: if (requiresLogin) "需要登录 Cookie / 登录态已过期 (ok=-100)" else null,
                featureReport = report,
                rawPreview = preview,
            )
        } catch (t: Throwable) {
            ApiProbeResult(
                endpoint = endpoint,
                channel = channel,
                requestUrl = "",
                httpCode = -1,
                succeeded = false,
                exceptionMessage = "${t.javaClass.simpleName}: ${t.message}",
            )
        }
    }

    private fun extractPrimaryStatusObject(bodyText: String): JsonObject? {
        return runCatching {
            val root = json.parseToJsonElement(bodyText) as? JsonObject ?: return null
            (root["data"] as? JsonObject)?.takeIf { it.containsKey("id") || it.containsKey("mid") }
                ?: root.takeIf { it.containsKey("id") || it.containsKey("mid") }
        }.getOrNull()
    }

    private fun extractGroupNames(bodyText: String): List<String> {
        return runCatching {
            val root = json.parseToJsonElement(bodyText) as? JsonObject ?: return emptyList()
            val groups = root["groups"] as? JsonArray ?: return emptyList()
            buildList {
                groups.forEach { group ->
                    val gObj = group as? JsonObject ?: return@forEach
                    (gObj["group"] as? JsonArray)?.forEach { sub ->
                        val title = (sub as? JsonObject)?.get("title")?.jsonPrimitive?.content
                        if (!title.isNullOrBlank()) add(title)
                    }
                    val topTitle = runCatching { gObj["title"]?.jsonPrimitive?.content }.getOrNull()
                    if (!topTitle.isNullOrBlank()) add(topTitle)
                }
            }.distinct()
        }.getOrDefault(emptyList())
    }
}
