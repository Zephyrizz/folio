package com.folio.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed class NetworkResult<out T> {
    data class Success<T>(val data: T, val rawJson: String = "") : NetworkResult<T>()
    data class Failure(val error: MappedWeiboError) : NetworkResult<Nothing>()
}

/**
 * Android 16 compliant connectivity monitor using [ConnectivityManager.NetworkCallback]
 * (replaces legacy CONNECTIVITY_ACTION broadcasts).
 */
class NetworkConnectivityMonitor(context: Context) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _isOnline = MutableStateFlow(checkCurrentOnline())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _isOnWifi = MutableStateFlow(checkCurrentWifi())
    val isOnWifi: StateFlow<Boolean> = _isOnWifi.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = checkCurrentOnline()
            _isOnWifi.value = checkCurrentWifi()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentOnline()
            _isOnWifi.value = checkCurrentWifi()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            _isOnline.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            _isOnWifi.value = networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }
    }

    init {
        runCatching { connectivityManager.registerDefaultNetworkCallback(callback) }
    }

    fun isCurrentlyOnline(): Boolean {
        val current = checkCurrentOnline()
        _isOnline.value = current
        return current
    }

    fun isCurrentlyOnWifi(): Boolean {
        val current = checkCurrentWifi()
        _isOnWifi.value = current
        return current
    }

    private fun checkCurrentOnline(): Boolean {
        return runCatching {
            val active = connectivityManager.activeNetwork ?: return false
            val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun checkCurrentWifi(): Boolean {
        return runCatching {
            val active = connectivityManager.activeNetwork ?: return false
            val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(true)
    }
}

/**
 * Production dual-channel Weibo network client (`m.weibo.cn` + `weibo.com/ajax`),
 * integrated with [RiskControlCoordinator] (suspend/resume on captcha) and [SessionExpiredCoordinator].
 */
class WeiboNetworkClient(
    val sessionStore: WeiboSessionStore,
    val riskCoordinator: RiskControlCoordinator,
    val sessionExpiredCoordinator: SessionExpiredCoordinator,
    private val connectivityMonitor: NetworkConnectivityMonitor? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    val apiOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(WeiboCookieJar(sessionStore))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(WeiboHeaderInterceptor(sessionStore))
        .addInterceptor(
            HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC },
        )
        .build()

    val videoOkHttpClient: OkHttpClient = apiOkHttpClient.newBuilder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    /**
     * Dedicated image loader OkHttpClient that injects `Referer` and desktop/mobile UA for `sinaimg.cn`
     * / `weibocdn.com` to prevent HTTP 403 hotlink rejections in Coil 3.
     */
    val imageOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(
            Interceptor { chain ->
                val req = chain.request()
                val host = req.url.host.lowercase()
                val builder = req.newBuilder()
                when {
                    host == "upload.api.weibo.com" || host == "api.weibo.com" -> {
                        builder.header("Referer", "https://api.weibo.com/chat")
                        builder.header("User-Agent", WeiboHeaderInterceptor.DESKTOP_USER_AGENT)
                        val cookieHeader = sessionStore.cookieHeaderForHost(host)
                        if (cookieHeader.isNotBlank()) {
                            builder.header("Cookie", cookieHeader)
                        }
                    }
                    host.contains("sinaimg.cn") || host.contains("sinaimg.") || host.contains("weibocdn.com") || host.contains("weibo.cn") || host.contains("weibo.com") || host.contains("sinajs.cn") -> {
                        builder.header("Referer", "https://weibo.com/")
                        builder.header("User-Agent", WeiboHeaderInterceptor.DESKTOP_USER_AGENT)
                    }
                }
                chain.proceed(builder.build())
            },
        )
        .build()

    val mobileApi: WeiboMobileWebApi = Retrofit.Builder()
        .baseUrl("https://m.weibo.cn/")
        .client(apiOkHttpClient)
        .build()
        .create(WeiboMobileWebApi::class.java)

    val webAjaxApi: WeiboWebAjaxApi = Retrofit.Builder()
        .baseUrl("https://weibo.com/")
        .client(apiOkHttpClient)
        .build()
        .create(WeiboWebAjaxApi::class.java)

    val chatApi: WeiboChatApi = Retrofit.Builder()
        .baseUrl("https://api.weibo.com/")
        .client(apiOkHttpClient)
        .build()
        .create(WeiboChatApi::class.java)

    val remindApi: WeiboRemindApi = Retrofit.Builder()
        .baseUrl("https://rm.api.weibo.com/")
        .client(apiOkHttpClient)
        .build()
        .create(WeiboRemindApi::class.java)

    suspend fun fetchSessionConfig(): NetworkResult<SessionSnapshot> {
        return executeGuarded(
            call = { mobileApi.getConfig() },
            parser = { root, _ ->
                val data = root["data"] as? JsonObject
                val loggedIn = data?.get("login")?.jsonPrimitive?.booleanOrNull == true
                val uid = runCatching { data?.get("uid")?.jsonPrimitive?.content }.getOrNull()
                val st = runCatching { data?.get("st")?.jsonPrimitive?.content }.getOrNull()
                sessionStore.updateFromConfig(loggedIn = loggedIn, uid = uid, stToken = st)
                sessionStore.snapshot.value
            },
        )
    }

    suspend fun fetchUserProfile(uid: String): NetworkResult<WeiboUser> {
        val ajaxResult = executeGuarded(
            call = { webAjaxApi.getProfileInfo(uid = uid) },
            parser = { root, _ ->
                val userObj = (root["data"] as? JsonObject)?.get("user") as? JsonObject
                WeiboJsonParser.parseUser(userObj)
            },
        )
        if (ajaxResult is NetworkResult.Success && ajaxResult.data.screenName != "微博用户") {
            return ajaxResult
        }
        return executeGuarded(
            call = { mobileApi.getContainerIndex(type = "uid", value = uid) },
            parser = { root, _ ->
                val userObj = (root["data"] as? JsonObject)?.get("userInfo") as? JsonObject
                WeiboJsonParser.parseUser(userObj)
            },
        )
    }

    suspend fun fetchGroups(): NetworkResult<List<TimelineGroup>> {
        val primary = executeGuarded(
            call = { webAjaxApi.getAllGroups(isNewSegment = 1, fetchHot = 0) },
            parser = { root, _ -> WeiboJsonParser.parseGroups(root) },
        )
        if (primary is NetworkResult.Success && primary.data.isNotEmpty()) {
            return primary
        }
        if (primary is NetworkResult.Failure &&
            (primary.error.category == WeiboErrorCategory.SESSION_EXPIRED ||
                primary.error.category == WeiboErrorCategory.NO_NETWORK)
        ) {
            return primary
        }
        val fallback = executeGuarded(
            call = { webAjaxApi.getAllGroups(isNewSegment = 1, fetchHot = 1) },
            parser = { root, _ -> WeiboJsonParser.parseGroups(root) },
        )
        return if (fallback is NetworkResult.Success || primary !is NetworkResult.Success) {
            fallback
        } else {
            primary
        }
    }

    suspend fun fetchFriendsTimeline(
        group: TimelineGroup,
        maxId: String? = null,
        currentAccountUid: String? = null,
    ): NetworkResult<TimelinePageResult> {
        val effectiveSelfUid = currentAccountUid?.takeIf { it.isNotBlank() } ?: sessionStore.snapshot.value.uid
        return when (group.type) {
            TimelineGroupType.ALL_FRIENDS -> {
                val preferWebAjax = sessionStore.snapshot.value.hasWeiboComSub
                if (preferWebAjax) {
                    val ajaxPrimary = executeGuarded(
                        call = { webAjaxApi.getFriendsTimeline(maxId = maxId) },
                        parser = { root, _ ->
                            WeiboJsonParser.parseTimelinePage(
                                root,
                                excludeUserActivity = true,
                                excludePromotedOrAd = true,
                                excludeUnfollowedForUid = effectiveSelfUid,
                            )
                        },
                    )
                    if (ajaxPrimary is NetworkResult.Success && ajaxPrimary.data.statuses.isNotEmpty()) {
                        return ajaxPrimary
                    }
                    if (ajaxPrimary is NetworkResult.Failure &&
                        ajaxPrimary.error.category == WeiboErrorCategory.SESSION_EXPIRED
                    ) {
                        return ajaxPrimary
                    }
                    val mobileFallback = executeGuarded(
                        call = { mobileApi.getFriendsTimeline(maxId = maxId) },
                        parser = { root, _ ->
                            WeiboJsonParser.parseTimelinePage(
                                root,
                                excludeUserActivity = true,
                                excludePromotedOrAd = true,
                                excludeUnfollowedForUid = effectiveSelfUid,
                            )
                        },
                    )
                    if (mobileFallback is NetworkResult.Success || ajaxPrimary !is NetworkResult.Success) {
                        mobileFallback
                    } else {
                        ajaxPrimary
                    }
                } else {
                    val primary = executeGuarded(
                        call = { mobileApi.getFriendsTimeline(maxId = maxId) },
                        parser = { root, _ ->
                            WeiboJsonParser.parseTimelinePage(
                                root,
                                excludeUserActivity = true,
                                excludePromotedOrAd = true,
                                excludeUnfollowedForUid = effectiveSelfUid,
                            )
                        },
                    )
                    if (primary is NetworkResult.Success) {
                        primary
                    } else if (primary is NetworkResult.Failure &&
                        primary.error.category == WeiboErrorCategory.SESSION_EXPIRED
                    ) {
                        primary
                    } else {
                        executeGuarded(
                            call = { webAjaxApi.getFriendsTimeline(maxId = maxId) },
                            parser = { root, _ ->
                                WeiboJsonParser.parseTimelinePage(
                                    root,
                                    excludeUserActivity = true,
                                    excludePromotedOrAd = true,
                                    excludeUnfollowedForUid = effectiveSelfUid,
                                )
                            },
                        )
                    }
                }
            }

            TimelineGroupType.UNREAD -> {
                val unreadRes = executeGuarded(
                    call = { webAjaxApi.getUnreadFriendsTimeline(maxId = maxId) },
                    parser = { root, _ ->
                        WeiboJsonParser.parseTimelinePage(
                            root,
                            excludeUserActivity = true,
                            excludePromotedOrAd = true,
                            excludeUnfollowedForUid = effectiveSelfUid,
                        )
                    },
                )
                if (unreadRes is NetworkResult.Success) unreadRes
                else executeGuarded(
                    call = { webAjaxApi.getFriendsTimeline(maxId = maxId) },
                    parser = { root, _ ->
                        WeiboJsonParser.parseTimelinePage(
                            root,
                            excludeUserActivity = true,
                            excludePromotedOrAd = true,
                            excludeUnfollowedForUid = effectiveSelfUid,
                        )
                    },
                )
            }

            TimelineGroupType.CUSTOM -> {
                executeGuarded(
                    call = { webAjaxApi.getGroupTimeline(listId = group.gid, maxId = maxId) },
                    parser = { root, _ ->
                        WeiboJsonParser.parseTimelinePage(
                            root,
                            excludeUserActivity = true,
                            excludePromotedOrAd = true,
                        )
                    },
                )
            }

            TimelineGroupType.HOT -> fetchHotTimeline(maxId = maxId)
        }
    }

    suspend fun fetchHotTimeline(maxId: String? = null): NetworkResult<TimelinePageResult> {
        if (sessionStore.snapshot.value.loggedIn) {
            val primary = executeGuarded(
                notifyOnExpired = true,
                call = { webAjaxApi.getHotTimeline(maxId = maxId) },
                parser = { root, _ -> WeiboJsonParser.parseTimelinePage(root) },
            )
            if (primary is NetworkResult.Success && primary.data.statuses.isNotEmpty()) {
                return primary
            }
        }
        val page = maxId?.toIntOrNull() ?: 1
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = "102803", page = page) },
            parser = { root, _ ->
                val pageResult = WeiboJsonParser.parseTimelinePage(root)
                pageResult.copy(nextMaxId = (page + 1).toString())
            },
        )
    }

    suspend fun fetchHotSearch(): NetworkResult<List<HotSearchItem>> =
        fetchHotSearch(HotSearchCategory.REALTIME)

    suspend fun fetchHotSearch(category: HotSearchCategory): NetworkResult<List<HotSearchItem>> {
        val call: suspend () -> Response<ResponseBody> = when (category) {
            HotSearchCategory.REALTIME -> ({ webAjaxApi.getHotSearch() })
            HotSearchCategory.MINE -> ({ webAjaxApi.getHotSearchMine() })
            HotSearchCategory.ENTERTAINMENT -> ({ webAjaxApi.getHotSearchEntertainment() })
            HotSearchCategory.SOCIAL -> ({ webAjaxApi.getHotSearchSocial() })
            HotSearchCategory.TECHNOLOGY -> ({ webAjaxApi.getHotSearchTechnology() })
            HotSearchCategory.LIFE -> ({ webAjaxApi.getHotSearchLife() })
            HotSearchCategory.SPORT -> ({ webAjaxApi.getHotSearchSport() })
            HotSearchCategory.ACG -> ({ webAjaxApi.getHotSearchAcg() })
        }
        return executeGuarded(
            notifyOnExpired = false,
            call = call,
            parser = { root, _ -> WeiboJsonParser.parseHotSearch(root) },
        )
    }

    suspend fun fetchMessageStatuses(category: MessageCategory, page: Int = 1): NetworkResult<TimelinePageResult> {
        if (category == MessageCategory.NEW_FOLLOWERS) {
            return NetworkResult.Success(TimelinePageResult(statuses = emptyList()))
        }
        val mobileCall: suspend () -> Response<ResponseBody> = when (category) {
            MessageCategory.AT_STATUS -> ({ mobileApi.getMentionsAt(page = page) })
            MessageCategory.AT_COMMENT -> ({ mobileApi.getMentionsCmt(page = page) })
            MessageCategory.RECEIVED_COMMENT -> ({ mobileApi.getReceivedComments(page = page) })
            MessageCategory.SENT_COMMENT -> ({ mobileApi.getMyComments(page = page) })
            MessageCategory.LIKES -> ({ mobileApi.getReceivedLikes(page = page) })
            MessageCategory.NEW_FOLLOWERS -> ({ mobileApi.getConfig() })
        }

        val mobileRes = executeGuarded(
            call = mobileCall,
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseMessagePage(root, category)
                Log.d(
                    "FolioMsg",
                    "mobile cat=${category.name} page=$page ok=${root["ok"]} keys=${root.keys} count=${parsed.statuses.size}",
                )
                parsed
            },
        )
        if (mobileRes is NetworkResult.Success && (mobileRes.data.statuses.isNotEmpty() || page > 1)) {
            return mobileRes
        }

        val ajaxCall: suspend () -> Response<ResponseBody> = when (category) {
            MessageCategory.AT_STATUS -> ({ webAjaxApi.getAtStatuses(page = page) })
            MessageCategory.AT_COMMENT -> ({ webAjaxApi.getAtComments(page = page) })
            MessageCategory.RECEIVED_COMMENT -> ({ webAjaxApi.getCommentsToMe(page = page) })
            MessageCategory.SENT_COMMENT -> ({ webAjaxApi.getCommentsByMe(page = page) })
            MessageCategory.LIKES -> ({ webAjaxApi.getAttitudesToMe(page = page) })
            MessageCategory.NEW_FOLLOWERS -> ({ webAjaxApi.getAllGroups() })
        }

        val ajaxRes = executeGuarded(
            call = ajaxCall,
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseMessagePage(root, category)
                Log.d(
                    "FolioMsg",
                    "ajax cat=${category.name} page=$page ok=${root["ok"]} keys=${root.keys} count=${parsed.statuses.size}",
                )
                parsed
            },
        )
        return when {
            ajaxRes is NetworkResult.Success && ajaxRes.data.statuses.isNotEmpty() -> ajaxRes
            mobileRes is NetworkResult.Success -> mobileRes
            else -> ajaxRes
        }
    }

    suspend fun searchStatuses(keyword: String, page: Int = 1): NetworkResult<TimelinePageResult> {
        val clean = keyword.trim()
        if (clean.isBlank()) {
            return NetworkResult.Success(TimelinePageResult(statuses = emptyList()))
        }
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = "100103type=1&q=$clean", page = page) },
            parser = { root, _ -> WeiboJsonParser.parseTimelinePage(root) },
        )
    }

    suspend fun toggleLike(mid: String, targetLiked: Boolean): NetworkResult<Boolean> {
        val body = buildJsonObject { put("id", mid) }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = {
                if (targetLiked) webAjaxApi.setLike(body) else webAjaxApi.cancelLike(body)
            },
            parser = { _, _ -> targetLiked },
        )
    }

    suspend fun toggleFavorite(mid: String, targetFavorited: Boolean): NetworkResult<Boolean> {
        val body = buildJsonObject { put("id", mid) }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = {
                if (targetFavorited) webAjaxApi.createFavorite(body) else webAjaxApi.destroyFavorite(body)
            },
            parser = { _, _ -> targetFavorited },
        )
    }

    suspend fun fetchStatusDetail(mid: String, mblogid: String? = null): NetworkResult<WeiboStatus> {
        val queryId = mblogid?.takeIf { it.isNotBlank() } ?: mid
        val ajaxRes = executeGuarded(
            call = { webAjaxApi.showStatus(id = queryId, isGetLongText = true) },
            parser = { root, _ -> WeiboJsonParser.parseStatusDetail(root) },
        )
        val primaryStatus = when {
            ajaxRes is NetworkResult.Success && ajaxRes.data != null -> ajaxRes.data
            ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED ->
                return ajaxRes
            else -> {
                val mobileRes = executeGuarded(
                    call = { mobileApi.showStatus(id = mid) },
                    parser = { root, _ -> WeiboJsonParser.parseStatusDetail(root) },
                )
                when (mobileRes) {
                    is NetworkResult.Success -> mobileRes.data
                        ?: return NetworkResult.Failure(WeiboErrorMapper.map("-100000", "未找到该微博详情"))
                    is NetworkResult.Failure -> return mobileRes
                }
            }
        }

        if (!primaryStatus.isLongText) {
            return NetworkResult.Success(primaryStatus)
        }
        val longRes = executeGuarded(
            call = {
                val longId = primaryStatus.mblogid?.takeIf { it.isNotBlank() } ?: primaryStatus.mid
                webAjaxApi.getLongText(id = longId)
            },
            parser = { root, _ -> WeiboJsonParser.parseLongTextContent(root) },
        )
        val longContent = (longRes as? NetworkResult.Success)?.data
            ?: (executeGuarded(
                call = { mobileApi.extendStatus(id = primaryStatus.mid) },
                parser = { root, _ -> WeiboJsonParser.parseLongTextContent(root) },
            ) as? NetworkResult.Success)?.data

        return NetworkResult.Success(
            if (!longContent.isNullOrBlank()) primaryStatus.copy(textPlain = longContent) else primaryStatus,
        )
    }

    suspend fun fetchComments(
        mid: String,
        statusUid: String? = null,
        sortMode: CommentSortMode = CommentSortMode.HOT,
        maxId: String? = null,
        maxIdType: Int = 0,
        anchorId: String? = null,
    ): NetworkResult<WeiboCommentPage> {
        val flow = if (sortMode == CommentSortMode.HOT) 0 else 1
        val effectiveAnchor = if (maxId == null) anchorId?.takeIf { it.isNotBlank() } else null
        val ajaxRes = executeGuarded(
            call = {
                webAjaxApi.getComments(
                    id = mid,
                    maxId = maxId,
                    maxIdType = maxIdType,
                    flow = flow,
                    uid = statusUid,
                    anchorId = effectiveAnchor,
                    isReload = if (maxId == null) 1 else 0,
                )
            },
            parser = { root, _ -> WeiboJsonParser.parseCommentsPage(root) },
        )
        val result = when {
            ajaxRes is NetworkResult.Success -> ajaxRes
            ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED -> ajaxRes
            else -> executeGuarded(
                call = {
                    mobileApi.getHotComments(
                        id = mid,
                        mid = mid,
                        maxId = maxId,
                        maxIdType = maxIdType,
                    )
                },
                parser = { root, _ -> WeiboJsonParser.parseCommentsPage(root) },
            )
        }
        return if (result is NetworkResult.Success && sortMode == CommentSortMode.TIME_ASC) {
            result.copy(data = result.data.copy(comments = result.data.comments.reversed()))
        } else {
            result
        }
    }

    suspend fun fetchSubComments(
        commentId: String,
        statusUid: String? = null,
        maxId: String? = null,
        maxIdType: Int = 0,
        anchorId: String? = null,
    ): NetworkResult<WeiboCommentPage> {
        val effectiveAnchor = if (maxId == null) anchorId?.takeIf { it.isNotBlank() } else null
        val effectiveMaxId = if (maxId == null && effectiveAnchor != null) "0" else maxId
        val ajaxRes = executeGuarded(
            call = {
                webAjaxApi.getSubComments(
                    commentId = commentId,
                    statusUid = statusUid,
                    maxId = effectiveMaxId,
                    maxIdType = maxIdType,
                    anchorId = effectiveAnchor,
                    isReload = if (maxId == null) 1 else 0,
                )
            },
            parser = { root, _ -> WeiboJsonParser.parseSubCommentsPage(root) },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }
        return executeGuarded(
            call = { mobileApi.getHotFlowChild(cid = commentId, maxId = maxId, maxIdType = maxIdType) },
            parser = { root, _ -> WeiboJsonParser.parseSubCommentsPage(root) },
        )
    }

    suspend fun fetchEditHistory(mid: String): NetworkResult<List<WeiboEditHistoryItem>> {
        return executeGuarded(
            call = { webAjaxApi.getEditHistory(mid = mid) },
            parser = { root, _ -> WeiboJsonParser.parseEditHistory(root) },
        )
    }

    suspend fun fetchReposts(mid: String, page: Int = 1): NetworkResult<WeiboRepostPage> {
        val ajaxRes = executeGuarded(
            call = { webAjaxApi.getRepostTimeline(id = mid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseRepostsPage(root, page) },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }
        return executeGuarded(
            call = { mobileApi.getRepostTimeline(id = mid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseRepostsPage(root, page) },
        )
    }

    suspend fun fetchLikes(mid: String, page: Int = 1): NetworkResult<WeiboLikeUsersPage> {
        val ajaxRes = executeGuarded(
            call = { webAjaxApi.getLikeShow(id = mid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseLikesPage(root, page) },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }
        return executeGuarded(
            call = { mobileApi.getAttitudesShow(id = mid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseLikesPage(root, page) },
        )
    }

    suspend fun postComment(mid: String, content: String): NetworkResult<Unit> {
        val clean = content.trim()
        val ajaxRes = executeGuarded(
            call = { webAjaxApi.createComment(id = mid, comment = clean) },
            parser = { _, _ -> Unit },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        val st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) return ajaxRes
        return executeGuarded(
            call = { mobileApi.createComment(id = mid, mid = mid, content = clean, st = st) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun replyToComment(mid: String, commentId: String, content: String): NetworkResult<Unit> {
        val clean = content.trim()
        val ajaxRes = executeGuarded(
            call = { webAjaxApi.replyComment(id = mid, cid = commentId, comment = clean) },
            parser = { _, _ -> Unit },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        val st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) return ajaxRes
        return executeGuarded(
            call = { mobileApi.replyComment(id = mid, mid = mid, cid = commentId, content = clean, st = st) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun toggleCommentLike(commentId: String, targetLiked: Boolean): NetworkResult<Boolean> {
        val cleanId = commentId.trim()
        if (cleanId.isEmpty()) {
            return NetworkResult.Failure(
                MappedWeiboError("INVALID_COMMENT_ID", "无效评论ID", WeiboErrorCategory.API_ERROR),
            )
        }

        val primary = executeGuarded(
            call = {
                if (targetLiked) {
                    webAjaxApi.updateObjectLike(objectId = cleanId, objectType = "comment")
                } else {
                    webAjaxApi.destroyObjectLike(objectId = cleanId, objectType = "comment")
                }
            },
            parser = { _, _ -> targetLiked },
        )
        if (primary is NetworkResult.Success) return primary
        if (primary is NetworkResult.Failure && primary.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return primary
        }
        Log.w("FolioCommentLike", "updateObjectLike/destroyObjectLike failed: ${(primary as? NetworkResult.Failure)?.error}")

        val st = ensureMobileStToken()
        if (st.isNotBlank()) {
            val firstMobile = executeGuarded(
                call = {
                    if (targetLiked) {
                        mobileApi.likeComment(id = cleanId, st = st)
                    } else {
                        mobileApi.cancelLikeComment(id = cleanId, st = st)
                    }
                },
                parser = { _, _ -> targetLiked },
            )
            if (firstMobile is NetworkResult.Success) return firstMobile
            if (firstMobile is NetworkResult.Failure && firstMobile.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
                return firstMobile
            }
            Log.w("FolioCommentLike", "mobile endpoint failed: ${(firstMobile as? NetworkResult.Failure)?.error}")

            val refreshedSt = ensureMobileStToken(forceRefresh = true)
            if (refreshedSt.isNotBlank() && refreshedSt != st) {
                val retryMobile = executeGuarded(
                    call = {
                        if (targetLiked) {
                            mobileApi.likeComment(id = cleanId, st = refreshedSt)
                        } else {
                            mobileApi.cancelLikeComment(id = cleanId, st = refreshedSt)
                        }
                    },
                    parser = { _, _ -> targetLiked },
                )
                if (retryMobile is NetworkResult.Success) return retryMobile
                if (retryMobile is NetworkResult.Failure && retryMobile.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
                    return retryMobile
                }
                Log.w("FolioCommentLike", "mobile retry failed: ${(retryMobile as? NetworkResult.Failure)?.error}")
            }
        }
        return primary
    }

    private suspend fun ensureMobileStToken(forceRefresh: Boolean = false): String {
        val current = if (!forceRefresh) sessionStore.currentStToken().orEmpty() else ""
        if (current.isNotBlank()) return current
        fetchSessionConfig()
        return sessionStore.currentStToken().orEmpty()
    }

    suspend fun repostStatus(mid: String, content: String, isFastRepost: Boolean = false): NetworkResult<Unit> {
        val finalText = content.trim().ifBlank { if (isFastRepost) "转发微博" else "" }
        val ajaxRes = executeGuarded(
            call = { webAjaxApi.repostStatus(id = mid, comment = finalText) },
            parser = { _, _ -> Unit },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        val st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) return ajaxRes
        return executeGuarded(
            call = { mobileApi.repostStatus(id = mid, content = finalText, st = st) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun destroyStatus(mid: String): NetworkResult<Unit> {
        val body = buildJsonObject { put("id", mid) }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.destroyStatus(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun deleteComment(cid: String): NetworkResult<Unit> {
        val webRes = executeGuarded(
            call = { webAjaxApi.destroyComment(cid = cid) },
            parser = { _, _ -> Unit },
        )
        if (webRes is NetworkResult.Success) return webRes
        if (webRes is NetworkResult.Failure && webRes.error.category == WeiboErrorCategory.NO_NETWORK) {
            return webRes
        }
        var st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) {
            fetchSessionConfig()
            st = sessionStore.currentStToken().orEmpty()
        }
        if (st.isBlank()) return webRes
        return executeGuarded(
            call = { mobileApi.destroyComment(cid = cid, st = st) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun setTopStatus(mid: String, isTop: Boolean): NetworkResult<Unit> {
        val body = buildJsonObject {
            put("id", mid)
            put("isTop", if (isTop) 1 else 0)
        }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.setTopStatus(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun modifyStatusVisibility(mid: String, visible: Int): NetworkResult<Unit> {
        val body = buildJsonObject {
            put("id", mid)
            put("visible", visible)
        }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.modifyVisible(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun editStatus(mid: String, content: String): NetworkResult<Unit> {
        return executeGuarded(
            call = { webAjaxApi.editStatus(id = mid, content = content.trim()) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun fetchLongArticle(articleUrl: String, fallbackTitle: String): NetworkResult<WeiboArticleDetail> =
        withContext(Dispatchers.IO) {
            if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
                return@withContext NetworkResult.Failure(
                    MappedWeiboError(
                        code = "NO_NETWORK",
                        message = "当前无网络连接，请检查网络后重试",
                        category = WeiboErrorCategory.NO_NETWORK,
                    ),
                )
            }
            val safeUrl = when {
                articleUrl.startsWith("http://") -> "https://${articleUrl.removePrefix("http://")}"
                articleUrl.startsWith("//") -> "https:$articleUrl"
                else -> articleUrl
            }
            val articleId = Regex("""(?:id|object_id)=([0-9A-Za-z:_]+)""").find(safeUrl)?.groupValues?.getOrNull(1)
            val candidateUrls = buildList {
                if (!articleId.isNullOrBlank()) {
                    add("https://weibo.com/ttarticle/x/m/aj/detail?id=$articleId")
                }
                if (safeUrl.startsWith("https://")) {
                    add(safeUrl)
                }
            }
            for (url in candidateUrls) {
                try {
                    val req = Request.Builder().url(url).get().build()
                    apiOkHttpClient.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (resp.isSuccessful && body.isNotBlank()) {
                            val parsed = WeiboJsonParser.parseArticleContent(
                                rawBody = body,
                                fallbackTitle = fallbackTitle,
                                articleUrl = safeUrl,
                            )
                            if (parsed.blocks.isNotEmpty() || parsed.summary.isNotBlank()) {
                                return@withContext NetworkResult.Success(parsed)
                            }
                        }
                    }
                } catch (_: Throwable) {
                    // Try fallback URL
                }
            }
            NetworkResult.Failure(
                MappedWeiboError(
                    code = "ARTICLE_LOAD_FAILED",
                    message = "无法加载该头条文章正文，可尝试使用系统浏览器打开原文",
                    category = WeiboErrorCategory.API_ERROR,
                ),
            )
        }

    suspend fun translateText(text: String, target: TranslateTargetLanguage): NetworkResult<String> =
        withContext(Dispatchers.IO) {
            val clean = text.trim()
            if (clean.isBlank()) {
                return@withContext NetworkResult.Failure(
                    MappedWeiboError("EMPTY", "暂无可翻译的正文内容", WeiboErrorCategory.API_ERROR),
                )
            }
            if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
                return@withContext NetworkResult.Failure(
                    MappedWeiboError("NO_NETWORK", "当前无网络连接，无法翻译", WeiboErrorCategory.NO_NETWORK),
                )
            }
            try {
                val encoded = URLEncoder.encode(clean.take(2000), "UTF-8")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=${target.code}&dt=t&q=$encoded"
                val req = Request.Builder().url(url).get().build()
                imageOkHttpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful || body.isBlank()) {
                        return@withContext NetworkResult.Failure(
                            MappedWeiboError("TRANSLATE_HTTP_${resp.code}", "翻译服务暂时不可用 (${resp.code})", WeiboErrorCategory.API_ERROR),
                        )
                    }
                    val rootArr = json.parseToJsonElement(body) as? JsonArray
                    val segments = rootArr?.firstOrNull() as? JsonArray
                    val translated = buildString {
                        segments?.forEach { segEl ->
                            val segArr = segEl as? JsonArray ?: return@forEach
                            val piece = runCatching { segArr.firstOrNull()?.jsonPrimitive?.content }.getOrNull()
                            if (!piece.isNullOrEmpty()) append(piece)
                        }
                    }.trim()
                    if (translated.isBlank()) {
                        NetworkResult.Failure(MappedWeiboError("TRANSLATE_EMPTY", "未能识别出有效翻译结果", WeiboErrorCategory.API_ERROR))
                    } else {
                        NetworkResult.Success(translated)
                    }
                }
            } catch (e: IOException) {
                NetworkResult.Failure(
                    MappedWeiboError("NO_NETWORK", "翻译请求连接失败：${e.message ?: "请检查网络"}", WeiboErrorCategory.NO_NETWORK),
                )
            } catch (t: Throwable) {
                NetworkResult.Failure(
                    MappedWeiboError("TRANSLATE_ERR", "翻译失败：${t.message ?: "未知错误"}", WeiboErrorCategory.API_ERROR),
                )
            }
        }

    suspend fun fetchFriendsList(uid: String, page: Int = 1): NetworkResult<List<WeiboUser>> {
        return executeGuarded(
            call = { webAjaxApi.getFriends(uid = uid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseFriendsList(root) },
        )
    }

    fun newIsolatedClient(credentials: StoredAccountCredentials): WeiboNetworkClient {
        val isolatedStore = WeiboSessionStore().apply { restoreCredentials(credentials) }
        return WeiboNetworkClient(
            sessionStore = isolatedStore,
            riskCoordinator = RiskControlCoordinator(),
            sessionExpiredCoordinator = SessionExpiredCoordinator(),
            connectivityMonitor = connectivityMonitor,
        )
    }

    suspend fun uploadImageBytes(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
        allowRiskRetry: Boolean = true,
        notifyOnExpired: Boolean = sessionStore.snapshot.value.loggedIn,
    ): NetworkResult<String> {
        if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
            return NetworkResult.Failure(
                MappedWeiboError("NO_NETWORK", "当前无网络连接，请检查网络后重试", WeiboErrorCategory.NO_NETWORK),
            )
        }
        var st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) {
            fetchSessionConfig()
            st = sessionStore.currentStToken().orEmpty()
        }
        if (st.isNotBlank()) {
            val mediaType = runCatching { mimeType.toMediaType() }.getOrElse { "image/jpeg".toMediaType() }
            val typePart = "json".toRequestBody("text/plain".toMediaType())
            val stPart = st.toRequestBody("text/plain".toMediaType())
            val picPart = MultipartBody.Part.createFormData(
                "pic",
                fileName,
                bytes.toRequestBody(mediaType),
            )
            val mobileRes = executeGuarded(
                allowRiskRetry = allowRiskRetry,
                notifyOnExpired = notifyOnExpired,
                call = { mobileApi.uploadPic(type = typePart, pic = picPart, st = stPart) },
                parser = { _, rawBody -> WeiboJsonParser.parseUploadedPicId(rawBody).orEmpty() },
            )
            if (mobileRes is NetworkResult.Success && mobileRes.data.isNotBlank()) {
                return mobileRes
            }
            if (mobileRes is NetworkResult.Failure && mobileRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
                return mobileRes
            }
        }

        return withContext(Dispatchers.IO) {
            try {
                val safeMime = URLEncoder.encode(mimeType.ifBlank { "image/jpeg" }, "UTF-8")
                val url = "https://picupload.weibo.com/interface/pic_upload.php?mime=$safeMime&data=base64&url=0&markpos=1&logo=&nick=0&marks=0&app=miniblog&s=json&pri=null&file_source=1"
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val formBody = FormBody.Builder()
                    .add("b64_data", b64)
                    .build()
                val req = Request.Builder()
                    .url(url)
                    .post(formBody)
                    .build()
                apiOkHttpClient.newCall(req).execute().use { resp ->
                    val bodyText = resp.body?.string().orEmpty()
                    val pid = WeiboJsonParser.parseUploadedPicId(bodyText)
                    if (resp.isSuccessful && !pid.isNullOrBlank()) {
                        NetworkResult.Success(pid, bodyText)
                    } else {
                        NetworkResult.Failure(
                            MappedWeiboError(
                                code = "UPLOAD_HTTP_${resp.code}",
                                message = "图片上传失败 (${resp.code})，请稍后重试",
                                category = WeiboErrorCategory.API_ERROR,
                            ),
                        )
                    }
                }
            } catch (e: IOException) {
                NetworkResult.Failure(
                    MappedWeiboError("NO_NETWORK", "图片上传网络中断：${e.message ?: "请检查网络"}", WeiboErrorCategory.NO_NETWORK),
                )
            } catch (t: Throwable) {
                NetworkResult.Failure(
                    MappedWeiboError("UPLOAD_ERR", "图片上传异常：${t.message ?: "未知错误"}", WeiboErrorCategory.API_ERROR),
                )
            }
        }
    }

    suspend fun searchTopics(keyword: String): NetworkResult<List<WeiboTopicItem>> {
        val clean = keyword.trim().trim('#')
        if (clean.isBlank()) {
            return NetworkResult.Success(emptyList())
        }
        val mobileRes = executeGuarded(
            notifyOnExpired = false,
            call = {
                mobileApi.getContainerIndex(
                    containerId = "100103type=38&q=$clean&t=0",
                    page = 1,
                )
            },
            parser = { root, _ -> WeiboJsonParser.parseTopicSearchResults(root) },
        )
        if (mobileRes is NetworkResult.Success && mobileRes.data.isNotEmpty()) {
            return mobileRes
        }

        val topicRes = executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.searchTopic(keyword = clean) },
            parser = { root, _ -> WeiboJsonParser.parseTopicSearchResults(root) },
        )
        if (topicRes is NetworkResult.Success && topicRes.data.isNotEmpty()) {
            return topicRes
        }

        val suggestRes = executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.searchSuggest(keyword = clean) },
            parser = { root, _ -> WeiboJsonParser.parseTopicSearchResults(root) },
        )
        return when {
            suggestRes is NetworkResult.Success && suggestRes.data.isNotEmpty() -> suggestRes
            mobileRes is NetworkResult.Success -> mobileRes
            topicRes is NetworkResult.Success -> topicRes
            else -> suggestRes
        }
    }

    suspend fun fetchEmojiCatalog(): NetworkResult<List<WeiboEmojiCategory>> {
        return executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.getStatusesConfig() },
            parser = { root, _ -> WeiboJsonParser.parseEmojiCatalog(root) },
        )
    }

    suspend fun uploadVideoFile(
        file: File,
        fileName: String,
        onProgress: (uploadedChunks: Int, totalChunks: Int) -> Unit = { _, _ -> },
        allowRiskRetry: Boolean = false,
        notifyOnExpired: Boolean = false,
    ): NetworkResult<UploadedVideoResult> = withContext(Dispatchers.IO) {
        if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
            return@withContext NetworkResult.Failure(
                MappedWeiboError("NO_NETWORK", "当前无网络连接，请检查网络后重试", WeiboErrorCategory.NO_NETWORK),
            )
        }
        if (!file.exists() || file.length() <= 0L) {
            return@withContext NetworkResult.Failure(
                MappedWeiboError("VIDEO_MISSING", "视频文件不存在或为空，请重新选择", WeiboErrorCategory.API_ERROR),
            )
        }
        val fileSize = file.length()
        if (fileSize > MAX_VIDEO_BYTES) {
            return@withContext NetworkResult.Failure(
                MappedWeiboError("VIDEO_TOO_LARGE", "视频体积超过 4GB 上限，请压缩后上传", WeiboErrorCategory.API_ERROR),
            )
        }

        try {
            val dispatchBody = FormBody.Builder()
                .add("source", DESKTOP_UPLOAD_SOURCE)
                .add("types", "video")
                .add("version", "4")
                .add("auth_accept", "video")
                .add("size", fileSize.toString())
                .add("timeout", "180000")
                .build()
            val dispatchReq = Request.Builder()
                .url("https://weibo.com/ajax/multimedia/dispatch")
                .header("Referer", "https://weibo.com/upload/channel")
                .header("Origin", "https://weibo.com")
                .post(dispatchBody)
                .build()

            val dispatchUrls: VideoDispatchUrls = videoOkHttpClient.newCall(dispatchReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                val okInt = root?.get("ok")?.jsonPrimitive?.intOrNull
                val okBool = root?.get("ok")?.jsonPrimitive?.booleanOrNull == true
                if (!resp.isSuccessful || root == null || (okInt != 1 && !okBool)) {
                    val errno = root?.get("errno")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                        ?: root?.get("code")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                    val msg = root?.get("msg")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                        ?: root?.get("message")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                    val mapped = WeiboErrorMapper.map(errno, msg ?: "视频上传调度失败", resp.code)
                    if (notifyOnExpired && mapped.category == WeiboErrorCategory.SESSION_EXPIRED) {
                        sessionExpiredCoordinator.notifyExpired(sessionStore.snapshot.value.uid, mapped.message)
                    }
                    return@withContext NetworkResult.Failure(mapped)
                }
                WeiboJsonParser.parseVideoDispatchUrls(root)
                    ?: return@withContext NetworkResult.Failure(
                        MappedWeiboError("VIDEO_DISPATCH_EMPTY", "视频上传通道暂不可用，请稍后重试", WeiboErrorCategory.API_ERROR),
                    )
            }

            val sessionId = UUID.randomUUID().toString().replace("-", "")
            val initBoundary = "----FolioVideo$sessionId"
            val initPayload = buildString {
                append("--").append(initBoundary).append("\r\n")
                append("Content-Disposition: form-data; name=\"biz_file\"\r\n\r\n")
                append("{\"mediaprops\":\"{\\\"screenshot\\\":1}\"}")
                append("\r\n--").append(initBoundary).append("--\r\n")
            }
            val initUrl = appendQueryParams(
                dispatchUrls.initUrl,
                listOf(
                    "source" to DESKTOP_UPLOAD_SOURCE,
                    "size" to fileSize.toString(),
                    "name" to fileName,
                    "type" to "video",
                    "client" to "web",
                    "session_id" to sessionId,
                ),
            )
            val initReq = Request.Builder()
                .url(initUrl)
                .header("Referer", "https://weibo.com/upload/channel")
                .header("Origin", "https://weibo.com")
                .post(initPayload.toRequestBody("multipart/mixed; boundary=$initBoundary".toMediaType()))
                .build()

            val initResult: VideoInitResult = videoOkHttpClient.newCall(initReq).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                val parsed = root?.let { WeiboJsonParser.parseVideoInitResult(it, fileSize) }
                if (!resp.isSuccessful || parsed == null) {
                    val msg = root?.get("error")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                        ?: root?.get("msg")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                        ?: root?.get("message")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                        ?: "视频上传初始化失败 (${resp.code})"
                    return@withContext NetworkResult.Failure(
                        MappedWeiboError("VIDEO_INIT_FAIL", msg, WeiboErrorCategory.API_ERROR),
                    )
                }
                parsed
            }

            val chunkSize = initResult.chunkSizeBytes.toInt().coerceAtLeast(1)
            val chunkCount = ((fileSize + chunkSize - 1L) / chunkSize).toInt().coerceAtLeast(1)
            val buffer = ByteArray(chunkSize)

            file.inputStream().use { input ->
                for (index in 0 until chunkCount) {
                    val startLoc = index.toLong() * chunkSize
                    val expected = minOf(chunkSize.toLong(), fileSize - startLoc).toInt()
                    var readTotal = 0
                    while (readTotal < expected) {
                        val n = input.read(buffer, readTotal, expected - readTotal)
                        if (n <= 0) {
                            return@withContext NetworkResult.Failure(
                                MappedWeiboError("VIDEO_READ_EOF", "读取视频分片中断", WeiboErrorCategory.API_ERROR),
                            )
                        }
                        readTotal += n
                    }
                    val chunkBytes = if (readTotal == buffer.size) buffer else buffer.copyOf(readTotal)
                    val chunkUrl = appendQueryParams(
                        dispatchUrls.uploadUrl,
                        listOf(
                            "source" to DESKTOP_UPLOAD_SOURCE,
                            "upload_id" to initResult.uploadId,
                            "media_id" to initResult.mediaId,
                            "upload_protocol" to "binary",
                            "type" to "video",
                            "client" to "web",
                            "check" to md5Hex(chunkBytes),
                            "index" to index.toString(),
                            "size" to chunkBytes.size.toString(),
                            "start_loc" to startLoc.toString(),
                            "count" to chunkCount.toString(),
                        ),
                    )
                    val chunkReq = Request.Builder()
                        .url(chunkUrl)
                        .header("Referer", "https://weibo.com/upload/channel")
                        .header("Origin", "https://weibo.com")
                        .header("X-Up-Auth", initResult.auth)
                        .post(chunkBytes.toRequestBody("application/octet-stream".toMediaType()))
                        .build()

                    videoOkHttpClient.newCall(chunkReq).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                        val errCode = root?.get("error_code")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                        if (!resp.isSuccessful || (!errCode.isNullOrBlank() && errCode != "0")) {
                            val msg = root?.get("error")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                                ?: root?.get("msg")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                                ?: "视频分片 ${index + 1}/$chunkCount 上传失败 (${resp.code})"
                            return@withContext NetworkResult.Failure(
                                MappedWeiboError("VIDEO_CHUNK_FAIL", msg, WeiboErrorCategory.API_ERROR),
                            )
                        }
                    }
                    onProgress(index + 1, chunkCount)
                }
            }

            if (dispatchUrls.checkUrl.isNotBlank()) {
                val checkBody = FormBody.Builder()
                    .add("source", DESKTOP_UPLOAD_SOURCE)
                    .add("upload_id", initResult.uploadId)
                    .add("media_id", initResult.mediaId)
                    .add("upload_protocol", "binary")
                    .add("count", chunkCount.toString())
                    .add("action", "finish")
                    .add("size", fileSize.toString())
                    .add("client", "web")
                    .add("status", "")
                    .build()
                val checkReq = Request.Builder()
                    .url(dispatchUrls.checkUrl)
                    .header("Referer", "https://weibo.com/upload/channel")
                    .header("Origin", "https://weibo.com")
                    .header("X-Up-Auth", initResult.auth)
                    .post(checkBody)
                    .build()
                videoOkHttpClient.newCall(checkReq).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                    val resultEl = root?.get("result")
                    val okInt = root?.get("ok")?.jsonPrimitive?.intOrNull
                    val checked = resultEl?.let {
                        runCatching { it.jsonPrimitive.booleanOrNull == true }.getOrDefault(false) ||
                            runCatching { it.jsonPrimitive.intOrNull == 1 }.getOrDefault(false) ||
                            runCatching { it.jsonPrimitive.content.equals("true", ignoreCase = true) }.getOrDefault(false)
                    } ?: (okInt == 1)
                    if (!resp.isSuccessful || !checked) {
                        val msg = root?.get("msg")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                            ?: root?.get("message")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                            ?: "视频合并校验失败 (${resp.code})"
                        return@withContext NetworkResult.Failure(
                            MappedWeiboError("VIDEO_CHECK_FAIL", msg, WeiboErrorCategory.API_ERROR),
                        )
                    }
                }
            }

            NetworkResult.Success(UploadedVideoResult(mediaId = initResult.mediaId, title = fileName))
        } catch (e: IOException) {
            NetworkResult.Failure(
                MappedWeiboError("NO_NETWORK", "视频上传网络中断：${e.message ?: "请检查网络"}", WeiboErrorCategory.NO_NETWORK),
            )
        } catch (t: Throwable) {
            NetworkResult.Failure(
                MappedWeiboError("VIDEO_ERR", "视频上传异常：${t.message ?: "未知错误"}", WeiboErrorCategory.API_ERROR),
            )
        }
    }

    suspend fun publishVideoStatus(
        content: String,
        visible: Int = 0,
        listId: String? = null,
        mediaId: String,
        title: String,
        coverPid: String? = null,
        picIds: List<String> = emptyList(),
        allowRiskRetry: Boolean = false,
        notifyOnExpired: Boolean = false,
    ): NetworkResult<String> {
        val cleanContent = content.trim().ifBlank { "分享视频" }
        val picIdParam = picIds.filter { it.isNotBlank() }.joinToString(",").takeIf { it.isNotBlank() }
        val effectiveListId = if (visible == 3) listId?.takeIf { it.isNotBlank() } else null
        val mediaJson = WeiboJsonParser.buildVideoMediaJson(
            mediaId = mediaId,
            title = title,
            coverPid = coverPid,
        )
        return executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                webAjaxApi.updateStatus(
                    content = cleanContent,
                    visible = visible,
                    picId = picIdParam,
                    listId = effectiveListId,
                    mediaJson = mediaJson,
                )
            },
            parser = { root, _ ->
                val dataObj = root["data"] as? JsonObject
                runCatching { dataObj?.get("idstr")?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { dataObj?.get("mid")?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { dataObj?.get("id")?.jsonPrimitive?.content }.getOrNull()
                    ?: ""
            },
        )
    }

    private fun appendQueryParams(baseUrl: String, params: List<Pair<String, String>>): String {
        val parsed = baseUrl.toHttpUrlOrNull() ?: return baseUrl
        val builder = parsed.newBuilder()
        params.forEach { (k, v) -> builder.setQueryParameter(k, v) }
        return builder.build().toString()
    }

    private fun md5Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    suspend fun publishStatus(
        content: String,
        visible: Int = 0,
        listId: String? = null,
        picIds: List<String> = emptyList(),
        allowRiskRetry: Boolean = true,
        notifyOnExpired: Boolean = sessionStore.snapshot.value.loggedIn,
    ): NetworkResult<String> {
        val cleanContent = content.trim()
        val picIdParam = picIds.filter { it.isNotBlank() }.joinToString(",").takeIf { it.isNotBlank() }
        val effectiveListId = if (visible == 3) listId?.takeIf { it.isNotBlank() } else null

        val ajaxRes = executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                webAjaxApi.updateStatus(
                    content = cleanContent,
                    visible = visible,
                    picId = picIdParam,
                    listId = effectiveListId,
                )
            },
            parser = { root, _ ->
                val dataObj = root["data"] as? JsonObject
                runCatching { dataObj?.get("idstr")?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { dataObj?.get("mid")?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { dataObj?.get("id")?.jsonPrimitive?.content }.getOrNull()
                    ?: ""
            },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }

        var st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) {
            fetchSessionConfig()
            st = sessionStore.currentStToken().orEmpty()
        }
        if (st.isBlank()) return ajaxRes

        return executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                mobileApi.updateStatus(
                    content = cleanContent,
                    visible = visible,
                    st = st,
                    picId = picIdParam,
                    listId = effectiveListId,
                )
            },
            parser = { root, _ ->
                val dataObj = root["data"] as? JsonObject
                runCatching { dataObj?.get("idstr")?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { dataObj?.get("mid")?.jsonPrimitive?.content }.getOrNull()
                    ?: runCatching { dataObj?.get("id")?.jsonPrimitive?.content }.getOrNull()
                    ?: ""
            },
        )
    }

    suspend fun publishRepost(
        mid: String,
        content: String,
        commentMode: Int = 0,
        picId: String? = null,
        allowRiskRetry: Boolean = true,
        notifyOnExpired: Boolean = sessionStore.snapshot.value.loggedIn,
    ): NetworkResult<Unit> {
        val finalText = content.trim().ifBlank { "转发微博" }
        val isComment = if (commentMode == 1 || commentMode == 3) 1 else 0
        val isCommentBase = if (commentMode == 2 || commentMode == 3) 1 else 0
        val cleanPicId = picId?.takeIf { it.isNotBlank() }

        val ajaxRes = executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                webAjaxApi.repostStatus(
                    id = mid,
                    comment = finalText,
                    isComment = isComment,
                    isCommentBase = isCommentBase,
                    picId = cleanPicId,
                )
            },
            parser = { _, _ -> Unit },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }

        var st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) {
            fetchSessionConfig()
            st = sessionStore.currentStToken().orEmpty()
        }
        if (st.isBlank()) return ajaxRes

        return executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                mobileApi.repostStatus(
                    id = mid,
                    content = finalText,
                    st = st,
                    dualPost = if (commentMode > 0) 1 else 0,
                    picId = cleanPicId,
                )
            },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun publishComment(
        mid: String,
        content: String,
        picId: String? = null,
        alsoRepost: Boolean = false,
        commentOri: Boolean = false,
        allowRiskRetry: Boolean = true,
        notifyOnExpired: Boolean = sessionStore.snapshot.value.loggedIn,
    ): NetworkResult<Unit> {
        val clean = content.trim()
        val cleanPicId = picId?.takeIf { it.isNotBlank() }
        val ajaxRes = executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                webAjaxApi.createComment(
                    id = mid,
                    comment = clean,
                    isRepost = if (alsoRepost) 1 else 0,
                    commentOri = if (commentOri) 1 else 0,
                    picId = cleanPicId,
                )
            },
            parser = { _, _ -> Unit },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }

        var st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) {
            fetchSessionConfig()
            st = sessionStore.currentStToken().orEmpty()
        }
        if (st.isBlank()) return ajaxRes

        return executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                mobileApi.createComment(
                    id = mid,
                    mid = mid,
                    content = clean,
                    st = st,
                    picId = cleanPicId,
                    dualPost = if (alsoRepost) 1 else null,
                )
            },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun publishReply(
        mid: String,
        commentId: String,
        content: String,
        picId: String? = null,
        alsoRepost: Boolean = false,
        allowRiskRetry: Boolean = true,
        notifyOnExpired: Boolean = sessionStore.snapshot.value.loggedIn,
    ): NetworkResult<Unit> {
        val clean = content.trim()
        val cleanPicId = picId?.takeIf { it.isNotBlank() }
        val ajaxRes = executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                webAjaxApi.replyComment(
                    id = mid,
                    cid = commentId,
                    comment = clean,
                    isRepost = if (alsoRepost) 1 else 0,
                    picId = cleanPicId,
                )
            },
            parser = { _, _ -> Unit },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }

        var st = sessionStore.currentStToken().orEmpty()
        if (st.isBlank()) {
            fetchSessionConfig()
            st = sessionStore.currentStToken().orEmpty()
        }
        if (st.isBlank()) return ajaxRes

        return executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = {
                mobileApi.replyComment(
                    id = mid,
                    mid = mid,
                    cid = commentId,
                    content = clean,
                    st = st,
                    picId = cleanPicId,
                    dualPost = if (alsoRepost) 1 else null,
                )
            },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun <T> executeGuarded(
        allowRiskRetry: Boolean = true,
        notifyOnExpired: Boolean = sessionStore.snapshot.value.loggedIn,
        call: suspend () -> Response<ResponseBody>,
        parser: (root: JsonObject, rawBody: String) -> T,
    ): NetworkResult<T> = withContext(Dispatchers.IO) {
        if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
            return@withContext NetworkResult.Failure(
                MappedWeiboError(
                    code = "NO_NETWORK",
                    message = "当前无网络连接，请检查网络或关闭飞行模式后重试",
                    category = WeiboErrorCategory.NO_NETWORK,
                ),
            )
        }

        try {
            val response = call()
            val bodyText = (response.body() ?: response.errorBody())?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(bodyText) as? JsonObject }.getOrNull()

            val okInt = root?.get("ok")?.jsonPrimitive?.intOrNull
            val errorCodeInt = root?.get("error_code")?.jsonPrimitive?.intOrNull
            val errnoStr = root?.get("errno")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                ?: root?.get("error_code")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                    ?.takeIf { it != "0" }
                ?: okInt?.takeIf { it != 1 }?.toString()
            val serverMsg = root?.get("msg")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                ?: root?.get("message")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                ?: root?.get("errmsg")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                ?: root?.get("error")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }

            if (WeiboErrorMapper.isRiskChallenge(errnoStr, bodyText)) {
                val mapped = WeiboErrorMapper.map(errnoStr ?: "-1005", serverMsg, response.code())
                if (allowRiskRetry) {
                    val outcome = riskCoordinator.awaitResolution(
                        code = mapped.code,
                        message = mapped.message,
                    )
                    if (outcome == RiskChallengeOutcome.RESOLVED) {
                        return@withContext executeGuarded(
                            allowRiskRetry = false,
                            notifyOnExpired = notifyOnExpired,
                            call = call,
                            parser = parser,
                        )
                    }
                }
                return@withContext NetworkResult.Failure(mapped)
            }

            if (WeiboErrorMapper.isSessionExpired(errnoStr, response.code(), bodyText)) {
                val mapped = WeiboErrorMapper.map(errnoStr ?: "-100", serverMsg, response.code())
                if (notifyOnExpired) {
                    sessionExpiredCoordinator.notifyExpired(
                        uid = sessionStore.snapshot.value.uid,
                        message = mapped.message,
                    )
                }
                return@withContext NetworkResult.Failure(mapped)
            }

            if (errnoStr == "-200" && allowRiskRetry) {
                return@withContext executeGuarded(
                    allowRiskRetry = false,
                    notifyOnExpired = notifyOnExpired,
                    call = call,
                    parser = parser,
                )
            }

            if (!response.isSuccessful || root == null || (okInt != null && okInt != 1) || (errorCodeInt != null && errorCodeInt != 0)) {
                val mapped = WeiboErrorMapper.map(errnoStr, serverMsg, response.code())
                return@withContext NetworkResult.Failure(mapped)
            }

            NetworkResult.Success(data = parser(root, bodyText), rawJson = bodyText)
        } catch (e: IOException) {
            NetworkResult.Failure(
                MappedWeiboError(
                    code = "NO_NETWORK",
                    message = "网络连接中断：${e.message ?: "请检查网络后重试"}",
                    category = WeiboErrorCategory.NO_NETWORK,
                ),
            )
        } catch (t: Throwable) {
            NetworkResult.Failure(
                WeiboErrorMapper.map(
                    code = "-100000",
                    serverMessage = t.message,
                ),
            )
        }
    }

    /**
     * Resolves an inline `t.cn` image short link (e.g. "查看图片" inside a repost) to the actual
     * `sinaimg.cn` image URL so the in-app gallery can display it without opening an external browser.
     */
    suspend fun resolveInlineImageItem(item: WeiboMediaItem): WeiboMediaItem = withContext(Dispatchers.IO) {
        val url = item.largeUrl.ifBlank { item.originalUrl }.ifBlank { item.thumbnailUrl }
        val lower = url.lowercase()
        val alreadyDirect = lower.contains("sinaimg.cn") ||
            Regex("""\.(?:jpg|jpeg|png|webp|gif)(?:\?.*)?$""", RegexOption.IGNORE_CASE).containsMatchIn(lower)
        if (alreadyDirect || !url.startsWith("https://")) {
            return@withContext item
        }
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("Referer", "https://weibo.com/")
                .header("User-Agent", WeiboHeaderInterceptor.DESKTOP_USER_AGENT)
                .build()
            imageOkHttpClient.newCall(request).execute().use { resp ->
                val finalUrl = resp.request.url.toString()
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                val resolvedUrl = if (contentType.startsWith("image/") || finalUrl.contains("sinaimg.cn", ignoreCase = true)) {
                    finalUrl
                } else {
                    val body = resp.body?.string().orEmpty()
                    val match = Regex("""https?:\\?/\\?/wx\d+\.sinaimg\.cn\\?/[^"'\s<>]+""").find(body)
                    match?.value?.replace("\\/", "/")?.let { found ->
                        if (found.startsWith("http://")) "https://${found.removePrefix("http://")}" else found
                    }
                }
                if (!resolvedUrl.isNullOrBlank() && resolvedUrl.startsWith("https://")) {
                    item.copy(
                        type = if (resolvedUrl.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                        thumbnailUrl = resolvedUrl,
                        largeUrl = resolvedUrl,
                        originalUrl = resolvedUrl,
                    )
                } else {
                    item
                }
            }
        }.getOrDefault(item)
    }

    // --- M4 Dual-Channel APIs: Unread, Message Notices, User Profile/Relations, Search, SuperTopics, Favorites ---

    suspend fun fetchUnreadCounts(
        allowRiskRetry: Boolean = false,
        notifyOnExpired: Boolean = false,
    ): NetworkResult<UnreadCountSummary> {
        if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
            return NetworkResult.Failure(
                MappedWeiboError("NO_NETWORK", "当前无网络连接", WeiboErrorCategory.NO_NETWORK),
            )
        }

        // Primary: `rm.api.weibo.com/2/remind/push_count.json` returns all interaction & 1v1 DM counters in one shot.
        val pushCountResult = withContext(Dispatchers.IO) {
            try {
                val response = remindApi.getPushCount()
                val raw = (response.body() ?: response.errorBody())?.string().orEmpty()
                if (response.isSuccessful && raw.isNotBlank()) {
                    val summary = WeiboJsonParser.parsePushCountUnreadSummary(raw)
                    if (summary != null) {
                        Log.d(
                            "FolioUnread",
                            "push_count ok cmt=${summary.cmt} mentionS=${summary.mentionStatus} " +
                                "mentionC=${summary.mentionCmt} att=${summary.attitude} " +
                                "fol=${summary.follower} dm=${summary.dm} dmPub=${summary.dmPublic}",
                        )
                        return@withContext NetworkResult.Success(summary, raw)
                    }
                    Log.w("FolioUnread", "push_count parse failed http=${response.code()} len=${raw.length}")
                } else {
                    Log.w("FolioUnread", "push_count http=${response.code()} blank=${raw.isBlank()}")
                }
                null
            } catch (e: IOException) {
                Log.w("FolioUnread", "push_count io error: ${e.message}")
                null
            } catch (t: Throwable) {
                Log.w("FolioUnread", "push_count error: ${t.message}")
                null
            }
        }
        if (pushCountResult != null) return pushCountResult

        // Fallback to legacy mobile/web endpoints (both deprecated on some accounts/regions).
        val mobileRes = executeGuarded(
            allowRiskRetry = allowRiskRetry,
            notifyOnExpired = notifyOnExpired,
            call = { mobileApi.getUnreadCount() },
            parser = { root, _ -> WeiboJsonParser.parseUnreadCounts(root) },
        )
        val baseResult = if (mobileRes is NetworkResult.Success) {
            mobileRes
        } else {
            executeGuarded(
                allowRiskRetry = allowRiskRetry,
                notifyOnExpired = notifyOnExpired,
                call = { webAjaxApi.getUnreadCount() },
                parser = { root, _ -> WeiboJsonParser.parseUnreadCounts(root) },
            )
        }
        if (baseResult !is NetworkResult.Success) return baseResult

        val dmCounts = (fetchDmUnreadCounts() as? NetworkResult.Success)?.data ?: (0 to 0)
        return NetworkResult.Success(
            data = baseResult.data.copy(
                dm = dmCounts.first,
                dmPublic = dmCounts.second,
            ),
            rawJson = baseResult.rawJson,
        )
    }

    suspend fun fetchDmUnreadCounts(): NetworkResult<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
            return@withContext NetworkResult.Failure(
                MappedWeiboError("NO_NETWORK", "当前无网络连接", WeiboErrorCategory.NO_NETWORK),
            )
        }
        try {
            val response = remindApi.getPushCount()
            val raw = (response.body() ?: response.errorBody())?.string().orEmpty()
            if (!response.isSuccessful || raw.isBlank()) {
                return@withContext NetworkResult.Failure(WeiboErrorMapper.map(null, null, response.code()))
            }
            NetworkResult.Success(WeiboDirectMessageParser.parseDmUnreadCounts(raw), raw)
        } catch (e: IOException) {
            NetworkResult.Failure(MappedWeiboError("NO_NETWORK", e.message ?: "网络异常", WeiboErrorCategory.NO_NETWORK))
        } catch (t: Throwable) {
            NetworkResult.Failure(WeiboErrorMapper.map("-100000", t.message))
        }
    }

    suspend fun fetchDmContacts(
        cursor: Long = 0L,
        count: Int = 50,
    ): NetworkResult<DirectMessageContactPage> {
        return executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = {
                chatApi.getContacts(
                    count = count,
                    cursor = cursor.takeIf { it > 0L },
                )
            },
            parser = { root, _ ->
                WeiboDirectMessageParser.parseContactPage(root, isStrangerList = false)
            },
        )
    }

    suspend fun fetchStrangerDmContacts(
        cursor: Long = 0L,
        count: Int = 50,
    ): NetworkResult<DirectMessageContactPage> {
        return executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = {
                chatApi.getStrangerContacts(
                    count = count,
                    cursor = cursor,
                )
            },
            parser = { root, _ ->
                WeiboDirectMessageParser.parseContactPage(root, isStrangerList = true)
            },
        )
    }

    suspend fun fetchDmConversation(
        peerUid: String,
        maxId: String = "0",
        count: Int = 20,
        isStranger: Boolean = false,
    ): NetworkResult<DirectMessageHistoryPage> {
        val primary = executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = {
                if (isStranger) {
                    chatApi.getStrangerConversation(uid = peerUid, maxId = maxId, count = count)
                } else {
                    chatApi.getConversation(uid = peerUid, maxId = maxId, count = count)
                }
            },
            parser = { root, _ ->
                WeiboDirectMessageParser.parseHistoryPage(root, countHint = count)
            },
        )
        if (isStranger) {
            if (primary is NetworkResult.Success && primary.data.messages.isNotEmpty()) {
                return primary
            }
            val fallback = executeGuarded(
                allowRiskRetry = false,
                notifyOnExpired = false,
                call = { chatApi.getConversation(uid = peerUid, maxId = maxId, count = count) },
                parser = { root, _ -> WeiboDirectMessageParser.parseHistoryPage(root, countHint = count) },
            )
            return if (fallback is NetworkResult.Success && fallback.data.messages.isNotEmpty()) {
                fallback
            } else {
                primary
            }
        }
        if (primary is NetworkResult.Success && primary.data.messages.isEmpty() && maxId == "0") {
            val strangerFallback = executeGuarded(
                allowRiskRetry = false,
                notifyOnExpired = false,
                call = { chatApi.getStrangerConversation(uid = peerUid, maxId = maxId, count = count) },
                parser = { root, _ -> WeiboDirectMessageParser.parseHistoryPage(root, countHint = count) },
            )
            if (strangerFallback is NetworkResult.Success && strangerFallback.data.messages.isNotEmpty()) {
                return strangerFallback
            }
        }
        return primary
    }

    suspend fun sendDirectMessageText(
        peerUid: String,
        text: String,
    ): NetworkResult<DirectMessageItem> {
        val extensions = buildJsonObject { put("clientid", "folio_${UUID.randomUUID().toString().take(8)}") }.toString()
        return executeGuarded(
            notifyOnExpired = true,
            call = {
                chatApi.sendDirectMessage(
                    uid = peerUid,
                    text = text,
                    extensions = extensions,
                )
            },
            parser = { root, _ ->
                val msgObj = (root["direct_message"] as? JsonObject) ?: root
                WeiboDirectMessageParser.parseSingleMessage(msgObj)
            },
        )
    }

    suspend fun uploadDirectMessageImage(
        peerUid: String,
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ): NetworkResult<String> {
        val mediaType = runCatching { mimeType.toMediaType() }.getOrElse { "image/jpeg".toMediaType() }
        val filePart = MultipartBody.Part.createFormData(
            name = "blob",
            filename = fileName.ifBlank { "image.jpg" },
            body = bytes.toRequestBody(mediaType),
        )
        return executeGuarded(
            notifyOnExpired = true,
            call = {
                chatApi.uploadImage(
                    uid = peerUid,
                    file = filePart,
                )
            },
            parser = { root, _ ->
                WeiboDirectMessageParser.parseUploadFid(root)
                    ?: throw IllegalStateException("图片上传未返回有效标识")
            },
        )
    }

    suspend fun sendDirectMessageImage(
        peerUid: String,
        fid: String,
    ): NetworkResult<DirectMessageItem> {
        val extensions = buildJsonObject { put("clientid", "folio_${UUID.randomUUID().toString().take(8)}") }.toString()
        return executeGuarded(
            notifyOnExpired = true,
            call = {
                chatApi.sendDirectMessage(
                    uid = peerUid,
                    text = "分享图片",
                    fids = fid,
                    mediaType = 1,
                    extensions = extensions,
                )
            },
            parser = { root, _ ->
                val msgObj = (root["direct_message"] as? JsonObject) ?: root
                WeiboDirectMessageParser.parseSingleMessage(msgObj)
            },
        )
    }

    suspend fun markDmConversationRead(
        peerUid: String,
        isStranger: Boolean = false,
    ): NetworkResult<Unit> {
        return executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = {
                if (isStranger) {
                    chatApi.markStrangerConversationRead(uid = peerUid)
                } else {
                    chatApi.markConversationRead(uid = peerUid)
                }
            },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun resetStrangerDmUnread(): NetworkResult<Unit> {
        return executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = { chatApi.resetStrangerUnread() },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun clearMessageRemindCount(type: String): NetworkResult<Unit> {
        val cleanType = type.trim()
        if (cleanType.isEmpty()) return NetworkResult.Success(Unit, "")
        return executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = { webAjaxApi.clearRemindUnread(type = cleanType, value = 0) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun deleteDmConversation(
        peerUid: String,
        isStranger: Boolean = false,
    ): NetworkResult<Unit> {
        return executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = {
                if (isStranger) {
                    chatApi.deleteStrangerConversation(uid = peerUid)
                } else {
                    chatApi.deleteConversation(uid = peerUid)
                }
            },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun setDmUserBlocked(
        peerUid: String,
        block: Boolean,
    ): NetworkResult<Boolean> {
        return executeGuarded(
            allowRiskRetry = false,
            notifyOnExpired = false,
            call = {
                if (block) {
                    chatApi.blockDirectMessageUser(uids = peerUid)
                } else {
                    chatApi.unblockDirectMessageUser(uids = peerUid)
                }
            },
            parser = { _, _ -> block },
        )
    }

    suspend fun fetchMessageNotices(
        category: MessageCategory,
        page: Int = 1,
        maxId: String? = null,
    ): NetworkResult<MessageNoticePage> {
        if (category == MessageCategory.NEW_FOLLOWERS) {
            val uid = sessionStore.snapshot.value.uid.orEmpty()
            if (uid.isBlank()) {
                return NetworkResult.Failure(
                    MappedWeiboError("-100", "登录后可查看新粉丝提醒", WeiboErrorCategory.SESSION_EXPIRED),
                )
            }
            val ajaxFollowers = executeGuarded(
                call = { webAjaxApi.getUserFollowers(uid = uid, relate = "fans", page = page) },
                parser = { root, _ -> WeiboJsonParser.parseMessageNotices(root, category, page) },
            )
            if (ajaxFollowers is NetworkResult.Success) return ajaxFollowers
            return executeGuarded(
                call = { mobileApi.getContainerIndex(containerId = "231051_-_fans_-_$uid", page = page) },
                parser = { root, _ -> WeiboJsonParser.parseMessageNotices(root, category, page) },
            )
        }

        val cursor = if (page > 1) maxId?.takeIf { it.isNotBlank() && it != "0" } else null

        fun parseAndLog(root: JsonObject): MessageNoticePage {
            val parsed = WeiboJsonParser.parseMessageNotices(root, category, page)
            Log.d(
                "FolioNotice",
                "cat=${category.name} page=$page items=${parsed.items.size} " +
                    "hasAnchor=${parsed.items.count { it.anchorCommentId != null }} " +
                    "hasRoot=${parsed.items.count { it.anchorRootCommentId != null }} " +
                    "topKeys=${root.keys}",
            )
            return parsed
        }

        val preferWebAjax = sessionStore.snapshot.value.hasWeiboComSub
        if (preferWebAjax) {
            val modernWebCall: suspend () -> Response<ResponseBody> = when (category) {
                MessageCategory.LIKES -> ({ webAjaxApi.getMessageAttitudes(maxId = cursor) })
                MessageCategory.RECEIVED_COMMENT -> ({ webAjaxApi.getMessageComments(maxId = cursor) })
                MessageCategory.SENT_COMMENT -> ({ webAjaxApi.getMessageMyComments(maxId = cursor) })
                MessageCategory.AT_COMMENT -> ({ webAjaxApi.getAtComments(page = page) })
                MessageCategory.AT_STATUS -> ({ webAjaxApi.getAtStatuses(page = page) })
                MessageCategory.NEW_FOLLOWERS -> ({ webAjaxApi.getAllGroups() })
            }
            val modernRes = executeGuarded(
                call = modernWebCall,
                parser = { root, _ -> parseAndLog(root) },
            )
            if (modernRes is NetworkResult.Success && (modernRes.data.items.isNotEmpty() || page > 1)) {
                return modernRes
            }
            if (modernRes is NetworkResult.Failure &&
                modernRes.error.category == WeiboErrorCategory.SESSION_EXPIRED
            ) {
                return modernRes
            }

            if (category == MessageCategory.LIKES ||
                category == MessageCategory.RECEIVED_COMMENT ||
                category == MessageCategory.SENT_COMMENT
            ) {
                val legacyAjaxCall: suspend () -> Response<ResponseBody> = when (category) {
                    MessageCategory.LIKES -> ({ webAjaxApi.getAttitudesToMe(page = page) })
                    MessageCategory.RECEIVED_COMMENT -> ({ webAjaxApi.getCommentsToMe(page = page) })
                    MessageCategory.SENT_COMMENT -> ({ webAjaxApi.getCommentsByMe(page = page) })
                    else -> ({ webAjaxApi.getAllGroups() })
                }
                val legacyAjaxRes = executeGuarded(
                    call = legacyAjaxCall,
                    parser = { root, _ -> parseAndLog(root) },
                )
                if (legacyAjaxRes is NetworkResult.Success && legacyAjaxRes.data.items.isNotEmpty()) {
                    return legacyAjaxRes
                }
            }
        }

        val mobileCall: suspend () -> Response<ResponseBody> = when (category) {
            MessageCategory.AT_STATUS -> ({ mobileApi.getMentionsAt(page = page) })
            MessageCategory.AT_COMMENT -> ({ mobileApi.getMentionsCmt(page = page) })
            MessageCategory.RECEIVED_COMMENT -> ({ mobileApi.getReceivedComments(page = page) })
            MessageCategory.SENT_COMMENT -> ({ mobileApi.getMyComments(page = page) })
            MessageCategory.LIKES -> ({ mobileApi.getReceivedLikes(page = page) })
            MessageCategory.NEW_FOLLOWERS -> ({ mobileApi.getConfig() })
        }

        val mobileRes = executeGuarded(
            call = mobileCall,
            parser = { root, _ -> parseAndLog(root) },
        )
        if (mobileRes is NetworkResult.Success && (mobileRes.data.items.isNotEmpty() || page > 1)) {
            return mobileRes
        }

        if (!preferWebAjax) {
            val ajaxCall: suspend () -> Response<ResponseBody> = when (category) {
                MessageCategory.AT_STATUS -> ({ webAjaxApi.getAtStatuses(page = page) })
                MessageCategory.AT_COMMENT -> ({ webAjaxApi.getAtComments(page = page) })
                MessageCategory.RECEIVED_COMMENT -> ({ webAjaxApi.getCommentsToMe(page = page) })
                MessageCategory.SENT_COMMENT -> ({ webAjaxApi.getCommentsByMe(page = page) })
                MessageCategory.LIKES -> ({ webAjaxApi.getAttitudesToMe(page = page) })
                MessageCategory.NEW_FOLLOWERS -> ({ webAjaxApi.getAllGroups() })
            }
            val ajaxRes = executeGuarded(
                call = ajaxCall,
                parser = { root, _ -> parseAndLog(root) },
            )
            return when {
                ajaxRes is NetworkResult.Success && ajaxRes.data.items.isNotEmpty() -> ajaxRes
                mobileRes is NetworkResult.Success -> mobileRes
                else -> ajaxRes
            }
        }
        return mobileRes
    }

    suspend fun fetchUserProfileDetail(
        uid: String? = null,
        screenName: String? = null,
    ): NetworkResult<WeiboUserProfile> {
        val cleanUid = uid?.trim()?.takeIf { it.isNotBlank() && it != "0" }
        val cleanName = screenName?.trim()?.removePrefix("@")?.takeIf { it.isNotBlank() }

        var infoJson: JsonObject? = null
        val infoRes = executeGuarded(
            notifyOnExpired = false,
            call = {
                if (cleanUid != null) {
                    webAjaxApi.getProfileInfo(uid = cleanUid)
                } else {
                    webAjaxApi.getProfileInfoByName(screenName = cleanName.orEmpty())
                }
            },
            parser = { root, _ ->
                infoJson = root
                WeiboJsonParser.parseUserProfile(root)
            },
        )

        val resolvedUid = cleanUid ?: (infoRes as? NetworkResult.Success)?.data?.user?.uid
            ?.takeIf { it.isNotBlank() && it != "0" }
        val detailJson: JsonObject? = if (!resolvedUid.isNullOrBlank()) {
            var captured: JsonObject? = null
            executeGuarded(
                notifyOnExpired = false,
                call = { webAjaxApi.getProfileDetail(uid = resolvedUid) },
                parser = { root, _ ->
                    captured = root
                    Unit
                },
            )
            captured
        } else {
            null
        }

        if (infoRes is NetworkResult.Success && infoJson != null) {
            var merged = WeiboJsonParser.parseUserProfile(infoJson!!, detailJson)
            if (merged != null && merged.user.screenName != "微博用户") {
                if (merged.coverImageUrl.isBlank() && !resolvedUid.isNullOrBlank()) {
                    val mobileFallback = executeGuarded(
                        notifyOnExpired = false,
                        call = { mobileApi.getContainerIndex(type = "uid", value = resolvedUid) },
                        parser = { root, _ -> WeiboJsonParser.parseUserProfile(root, detailJson) },
                    )
                    val mProfile = (mobileFallback as? NetworkResult.Success)?.data
                    if (mProfile != null) {
                        merged = merged.copy(
                            coverImageUrl = mProfile.coverImageUrl.ifBlank { merged.coverImageUrl },
                            user = merged.user.copy(
                                description = merged.user.description.ifBlank { mProfile.user.description },
                            ),
                            followersCount = if (merged.followersCount > 0) merged.followersCount else mProfile.followersCount,
                            friendsCount = if (merged.friendsCount > 0) merged.friendsCount else mProfile.friendsCount,
                            statusesCount = if (merged.statusesCount > 0) merged.statusesCount else mProfile.statusesCount,
                        )
                    }
                }
                return NetworkResult.Success(merged)
            }
        }

        val mobileRes = executeGuarded(
            notifyOnExpired = false,
            call = {
                if (cleanUid != null) {
                    mobileApi.getContainerIndex(type = "uid", value = cleanUid)
                } else {
                    mobileApi.getContainerIndex(type = "name", value = cleanName)
                }
            },
            parser = { root, _ -> WeiboJsonParser.parseUserProfile(root, detailJson) },
        )
        return when (mobileRes) {
            is NetworkResult.Success -> mobileRes.data?.let { NetworkResult.Success(it) }
                ?: NetworkResult.Failure(WeiboErrorMapper.map("-100000", "未找到该微博用户"))
            is NetworkResult.Failure -> mobileRes
        }
    }

    suspend fun fetchUserStatuses(
        uid: String,
        page: Int = 1,
        filter: ProfileStatusFilter = ProfileStatusFilter.ALL,
    ): NetworkResult<TimelinePageResult> {
        val ajaxRes = executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.getUserStatuses(uid = uid, page = page, feature = filter.weiboFeature) },
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseTimelinePage(root, excludeUserActivity = true)
                parsed.copy(
                    nextMaxId = (page + 1).toString(),
                    hasMore = parsed.statuses.isNotEmpty(),
                )
            },
        )
        if (ajaxRes is NetworkResult.Success && (filter != ProfileStatusFilter.ALL || ajaxRes.data.statuses.isNotEmpty() || page > 1)) {
            return ajaxRes
        }
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = "107603$uid", page = page) },
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseTimelinePage(root, excludeUserActivity = true)
                val filtered = when (filter) {
                    ProfileStatusFilter.ALL -> parsed.statuses
                    ProfileStatusFilter.ORIGINAL -> parsed.statuses.filter { it.retweetedStatus == null }
                    ProfileStatusFilter.IMAGE -> parsed.statuses.filter { st ->
                        st.mediaItems.any {
                            it.type == WeiboMediaType.IMAGE ||
                                it.type == WeiboMediaType.GIF ||
                                it.type == WeiboMediaType.LIVE_PHOTO
                        }
                    }
                    ProfileStatusFilter.VIDEO -> parsed.statuses.filter { st ->
                        st.mediaItems.any { it.type == WeiboMediaType.VIDEO }
                    }
                }
                parsed.copy(
                    statuses = filtered,
                    nextMaxId = (page + 1).toString(),
                    hasMore = parsed.statuses.isNotEmpty(),
                )
            },
        )
    }

    suspend fun fetchUserAlbum(uid: String, sinceId: String = "0"): NetworkResult<UserAlbumPage> {
        fun extractItemsFromStatuses(statuses: List<WeiboStatus>): List<WeiboMediaItem> {
            return statuses.flatMap { st ->
                val monthLabel = WeiboJsonParser.formatAlbumMonthFromEpoch(st.createdAtEpochMs)
                val caption = st.textPlain.takeIf { it.isNotBlank() }
                st.mediaItems.map { media ->
                    media.copy(
                        sourceMid = media.sourceMid ?: st.mid,
                        sourceText = media.sourceText ?: caption,
                        timelineMonthLabel = media.timelineMonthLabel ?: monthLabel,
                    )
                }
            }.filter {
                it.type == WeiboMediaType.IMAGE ||
                    it.type == WeiboMediaType.GIF ||
                    it.type == WeiboMediaType.LIVE_PHOTO
            }.distinctBy { it.id }
        }

        if (sinceId.startsWith("fallback:")) {
            val fallbackPage = sinceId.removePrefix("fallback:").toIntOrNull() ?: 1
            return when (val res = fetchUserStatuses(uid = uid, page = fallbackPage, filter = ProfileStatusFilter.IMAGE)) {
                is NetworkResult.Success -> {
                    NetworkResult.Success(
                        UserAlbumPage(
                            items = extractItemsFromStatuses(res.data.statuses),
                            nextSinceId = "fallback:${fallbackPage + 1}",
                            hasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                        ),
                    )
                }
                is NetworkResult.Failure -> res
            }
        }
        val wallRes = executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.getUserImageWall(uid = uid, sinceId = sinceId, hasAlbum = sinceId == "0") },
            parser = { root, _ -> WeiboJsonParser.parseUserImageWall(root) },
        )
        if (wallRes is NetworkResult.Success && (wallRes.data.items.isNotEmpty() || sinceId != "0")) {
            return wallRes
        }
        return when (val res = fetchUserStatuses(uid = uid, page = 1, filter = ProfileStatusFilter.IMAGE)) {
            is NetworkResult.Success -> {
                NetworkResult.Success(
                    UserAlbumPage(
                        items = extractItemsFromStatuses(res.data.statuses),
                        nextSinceId = "fallback:2",
                        hasMore = res.data.hasMore && res.data.statuses.isNotEmpty(),
                    ),
                )
            }
            is NetworkResult.Failure -> if (wallRes is NetworkResult.Success) wallRes else res
        }
    }

    suspend fun fetchUserFeaturedStatuses(uid: String, page: Int = 1): NetworkResult<TimelinePageResult> {
        val hotRes = executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.getUserHotStatuses(uid = uid, page = page) },
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseTimelinePage(root)
                parsed.copy(
                    nextMaxId = (page + 1).toString(),
                    hasMore = parsed.statuses.isNotEmpty(),
                )
            },
        )
        if (hotRes is NetworkResult.Success && (hotRes.data.statuses.isNotEmpty() || page > 1)) {
            return hotRes
        }
        return when (val fallback = fetchUserStatuses(uid = uid, page = page, filter = ProfileStatusFilter.ORIGINAL)) {
            is NetworkResult.Success -> {
                val sorted = fallback.data.statuses.sortedByDescending {
                    it.attitudesCount + it.commentsCount * 2 + it.repostsCount * 2
                }
                NetworkResult.Success(fallback.data.copy(statuses = sorted))
            }
            is NetworkResult.Failure -> if (hotRes is NetworkResult.Success) hotRes else fallback
        }
    }

    suspend fun fetchUserLikes(uid: String, page: Int = 1): NetworkResult<TimelinePageResult> {
        return executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.getUserLikeList(uid = uid, page = page) },
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseTimelinePage(root)
                parsed.copy(
                    nextMaxId = (page + 1).toString(),
                    hasMore = parsed.statuses.isNotEmpty(),
                )
            },
        )
    }

    suspend fun searchUserStatuses(
        uid: String,
        keyword: String,
        page: Int = 1,
    ): NetworkResult<TimelinePageResult> {
        val clean = keyword.trim()
        if (clean.isBlank()) return fetchUserStatuses(uid, page)
        val ajaxRes = executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.searchUserStatuses(uid = uid, page = page, keyword = clean) },
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseTimelinePage(root)
                parsed.copy(
                    nextMaxId = (page + 1).toString(),
                    hasMore = parsed.statuses.isNotEmpty(),
                )
            },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        // Fallback to mobile container search within user timeline if searchProfile fails
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = "100103type=1&q=$clean", page = page) },
            parser = { root, _ ->
                val parsed = WeiboJsonParser.parseTimelinePage(root)
                val userOnly = parsed.statuses.filter { it.user.uid == uid }
                parsed.copy(statuses = userOnly, nextMaxId = (page + 1).toString(), hasMore = false)
            },
        )
    }

    suspend fun fetchUserRelations(
        uid: String,
        followers: Boolean,
        page: Int = 1,
    ): NetworkResult<UserRelationPage> {
        val ajaxRes = executeGuarded(
            notifyOnExpired = false,
            call = {
                if (followers) {
                    webAjaxApi.getUserFollowers(uid = uid, relate = "fans", page = page)
                } else {
                    webAjaxApi.getFriends(uid = uid, page = page)
                }
            },
            parser = { root, _ -> WeiboJsonParser.parseUserRelationPage(root, page) },
        )
        if (ajaxRes is NetworkResult.Success && (ajaxRes.data.users.isNotEmpty() || page > 1)) {
            return ajaxRes
        }
        val cid = if (followers) "231051_-_fans_-_$uid" else "231051_-_followers_-_$uid"
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = cid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseUserRelationPage(root, page) },
        )
    }

    suspend fun setFollowUser(uid: String, follow: Boolean): NetworkResult<Boolean> {
        val cleanUid = uid.trim()
        if (cleanUid.isEmpty() || cleanUid == "0") {
            return NetworkResult.Failure(
                MappedWeiboError("INVALID_UID", "无效用户ID", WeiboErrorCategory.API_ERROR),
            )
        }
        val ajaxRes = executeGuarded(
            call = {
                if (follow) {
                    val body = buildFollowUserPayload(cleanUid, true).toRequestBody(jsonMediaType)
                    webAjaxApi.followUser(body)
                } else {
                    webAjaxApi.unfollowUser(uid = cleanUid)
                }
            },
            parser = { _, _ -> follow },
        )
        if (ajaxRes is NetworkResult.Success) return ajaxRes
        if (ajaxRes is NetworkResult.Failure && ajaxRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
            return ajaxRes
        }
        Log.w("FolioFollow", "ajax follow=$follow failed: ${(ajaxRes as? NetworkResult.Failure)?.error}")

        val st = ensureMobileStToken()
        if (st.isNotBlank()) {
            val mobileRes = executeGuarded(
                call = {
                    if (follow) {
                        mobileApi.followUser(uid = cleanUid, st = st)
                    } else {
                        mobileApi.unfollowUser(uid = cleanUid, st = st)
                    }
                },
                parser = { _, _ -> follow },
            )
            if (mobileRes is NetworkResult.Success) return mobileRes
            if (mobileRes is NetworkResult.Failure && mobileRes.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
                return mobileRes
            }
            Log.w("FolioFollow", "mobile follow=$follow failed: ${(mobileRes as? NetworkResult.Failure)?.error}")

            val refreshedSt = ensureMobileStToken(forceRefresh = true)
            if (refreshedSt.isNotBlank() && refreshedSt != st) {
                val retryMobile = executeGuarded(
                    call = {
                        if (follow) {
                            mobileApi.followUser(uid = cleanUid, st = refreshedSt)
                        } else {
                            mobileApi.unfollowUser(uid = cleanUid, st = refreshedSt)
                        }
                    },
                    parser = { _, _ -> follow },
                )
                if (retryMobile is NetworkResult.Success) return retryMobile
                if (retryMobile is NetworkResult.Failure && retryMobile.error.category == WeiboErrorCategory.SESSION_EXPIRED) {
                    return retryMobile
                }
                Log.w("FolioFollow", "mobile retry follow=$follow failed: ${(retryMobile as? NetworkResult.Failure)?.error}")
                return retryMobile
            }
            return mobileRes
        }
        return ajaxRes
    }

    suspend fun updateUserRemark(uid: String, remark: String): NetworkResult<Unit> {
        val body = buildJsonObject {
            put("uid", uid)
            put("remark", remark.trim())
        }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.updateRemark(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun removeFollower(uid: String): NetworkResult<Unit> {
        val body = buildJsonObject { put("uid", uid) }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.removeFollower(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun setWeiboUserBlocked(uid: String, block: Boolean): NetworkResult<Boolean> {
        val body = buildJsonObject {
            put("uid", uid)
            put("status", if (block) 1 else 0)
            put("interact", if (block) 1 else 0)
            put("follow", if (block) 1 else 0)
        }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.setUserBlock(body) },
            parser = { _, _ -> block },
        )
    }

    suspend fun fetchProfileCustomGroups(): NetworkResult<List<TimelineGroup>> {
        return executeGuarded(
            call = { webAjaxApi.getProfileGroups(showBilateral = 1) },
            parser = { root, _ -> WeiboJsonParser.parseProfileCustomGroups(root) },
        )
    }

    suspend fun fetchUserGroupIds(uid: String): NetworkResult<List<String>> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("INVALID_UID", "无效用户ID", WeiboErrorCategory.API_ERROR),
            )
        }
        return executeGuarded(
            notifyOnExpired = false,
            call = { webAjaxApi.getUserGroupList(uid = cleanUid) },
            parser = { root, _ -> WeiboJsonParser.parseUserGroupIds(root) },
        )
    }

    suspend fun updateUserGroupMembership(
        uid: String,
        groupIds: List<String>,
        originGroupIds: List<String>? = null,
    ): NetworkResult<Unit> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("INVALID_UID", "无效用户ID", WeiboErrorCategory.API_ERROR),
            )
        }
        val resolvedOrigin = originGroupIds
            ?: (fetchUserGroupIds(cleanUid) as? NetworkResult.Success)?.data
            ?: emptyList()
        val body = buildSetGroupPayload(
            uids = listOf(cleanUid),
            listIds = groupIds,
            originListIds = resolvedOrigin,
        ).toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.setUserGroup(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun createFollowGroup(name: String): NetworkResult<TimelineGroup?> {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_NAME_EMPTY", "分组名称不能为空", WeiboErrorCategory.API_ERROR),
            )
        }
        if (cleanName.length > 16) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_NAME_TOO_LONG", "分组名称最多 16 个字", WeiboErrorCategory.API_ERROR),
            )
        }
        val body = buildCreateGroupPayload(cleanName).toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.createGroup(body) },
            parser = { root, _ -> WeiboJsonParser.parseCreatedGroup(root, cleanName) },
        )
    }

    suspend fun renameFollowGroup(gid: String, newName: String): NetworkResult<Unit> {
        val cleanGid = gid.trim()
        val cleanName = newName.trim()
        if (cleanGid.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_ID_EMPTY", "无效分组标识", WeiboErrorCategory.API_ERROR),
            )
        }
        if (cleanName.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_NAME_EMPTY", "分组名称不能为空", WeiboErrorCategory.API_ERROR),
            )
        }
        if (cleanName.length > 16) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_NAME_TOO_LONG", "分组名称最多 16 个字", WeiboErrorCategory.API_ERROR),
            )
        }
        val body = buildRenameGroupPayload(cleanGid, cleanName).toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.updateGroup(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun deleteFollowGroup(gid: String): NetworkResult<Unit> {
        val cleanGid = gid.trim()
        if (cleanGid.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_ID_EMPTY", "无效分组标识", WeiboErrorCategory.API_ERROR),
            )
        }
        val body = buildDeleteGroupPayload(cleanGid).toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.destroyGroup(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun fetchGroupMembers(
        gid: String,
        accountUid: String,
        page: Int = 1,
    ): NetworkResult<UserRelationPage> {
        val cleanGid = gid.trim()
        if (cleanGid.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_ID_EMPTY", "无效分组标识", WeiboErrorCategory.API_ERROR),
            )
        }
        return executeGuarded(
            call = { webAjaxApi.getGroupMembers(listId = cleanGid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseUserRelationPage(root, page) },
        )
    }

    suspend fun addMembersToGroup(gid: String, uids: List<String>): NetworkResult<Unit> {
        val cleanGid = gid.trim()
        val cleanUids = uids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanGid.isBlank() || cleanUids.isEmpty()) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_MEMBER_EMPTY", "请选择要加入分组的关注用户", WeiboErrorCategory.API_ERROR),
            )
        }
        for (uid in cleanUids) {
            val originIds = (fetchUserGroupIds(uid) as? NetworkResult.Success)?.data.orEmpty()
            val targetIds = (originIds + cleanGid).distinct()
            val body = buildSetGroupPayload(
                uids = listOf(uid),
                listIds = targetIds,
                originListIds = originIds,
            ).toRequestBody(jsonMediaType)
            val res = executeGuarded(
                call = { webAjaxApi.setUserGroup(body) },
                parser = { _, _ -> Unit },
            )
            if (res is NetworkResult.Failure) {
                return res
            }
        }
        return NetworkResult.Success(Unit)
    }

    suspend fun removeMemberFromGroup(gid: String, uid: String): NetworkResult<Unit> {
        val cleanGid = gid.trim()
        val cleanUid = uid.trim()
        if (cleanGid.isBlank() || cleanUid.isBlank()) {
            return NetworkResult.Failure(
                MappedWeiboError("GROUP_MEMBER_EMPTY", "无效分组或成员标识", WeiboErrorCategory.API_ERROR),
            )
        }
        val originIds = (fetchUserGroupIds(cleanUid) as? NetworkResult.Success)?.data ?: listOf(cleanGid)
        val targetIds = originIds.filterNot { it == cleanGid }
        val body = buildSetGroupPayload(
            uids = listOf(cleanUid),
            listIds = targetIds,
            originListIds = originIds,
        ).toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.setUserGroup(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun updateSelfProfile(screenName: String?, description: String?): NetworkResult<Unit> {
        val body = buildJsonObject {
            screenName?.trim()?.takeIf { it.isNotBlank() }?.let { put("screen_name", it) }
            description?.let { put("description", it.trim()) }
        }.toString().toRequestBody(jsonMediaType)
        return executeGuarded(
            call = { webAjaxApi.updateProfileInfo(body) },
            parser = { _, _ -> Unit },
        )
    }

    suspend fun fetchFavorites(page: Int = 1): NetworkResult<TimelinePageResult> {
        return executeGuarded(
            call = { webAjaxApi.getFavorites(page = page, withTotal = true) },
            parser = { root, _ -> WeiboJsonParser.parseFavoritesPage(root, page) },
        )
    }

    suspend fun searchUsers(keyword: String, page: Int = 1): NetworkResult<UserRelationPage> {
        val clean = keyword.trim()
        if (clean.isBlank()) return NetworkResult.Success(UserRelationPage(users = emptyList()))
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = "100103type=3&q=$clean", page = page) },
            parser = { root, _ -> WeiboJsonParser.parseSearchUsers(root, page) },
        )
    }

    suspend fun searchTopicsDetailed(keyword: String, page: Int = 1): NetworkResult<List<SuperTopicItem>> {
        val clean = keyword.trim()
        if (clean.isBlank()) return NetworkResult.Success(emptyList())
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = "100103type=38&q=$clean", page = page) },
            parser = { root, _ -> WeiboJsonParser.parseSuperTopics(root) },
        )
    }

    suspend fun fetchFollowedSuperTopics(page: Int = 1): NetworkResult<List<SuperTopicItem>> {
        val ajaxRes = executeGuarded(
            call = { webAjaxApi.getFollowedSuperTopics(page = page) },
            parser = { root, _ -> WeiboJsonParser.parseSuperTopics(root) },
        )
        if (ajaxRes is NetworkResult.Success && ajaxRes.data.isNotEmpty()) {
            return ajaxRes
        }
        return executeGuarded(
            call = { mobileApi.getContainerIndex(containerId = "100803_-_followsuper", page = page) },
            parser = { root, _ -> WeiboJsonParser.parseSuperTopics(root) },
        )
    }

    suspend fun fetchSuperTopicPage(
        containerId: String,
        page: Int = 1,
        essenceOnly: Boolean = false,
    ): NetworkResult<SuperTopicFeedPage> {
        val cleanId = containerId.trim()
        val effectiveCid = when {
            essenceOnly && cleanId.startsWith("100808") -> "${cleanId}_-_essence"
            cleanId.startsWith("100808") -> "${cleanId}_-_feed"
            else -> cleanId
        }
        return executeGuarded(
            notifyOnExpired = false,
            call = { mobileApi.getContainerIndex(containerId = effectiveCid, page = page) },
            parser = { root, _ -> WeiboJsonParser.parseSuperTopicDetailPage(root, cleanId, page) },
        )
    }

    suspend fun checkInSuperTopic(
        containerId: String,
        buttonScheme: String? = null,
    ): NetworkResult<String> = withContext(Dispatchers.IO) {
        if (connectivityMonitor != null && !connectivityMonitor.isCurrentlyOnline()) {
            return@withContext NetworkResult.Failure(
                MappedWeiboError("NO_NETWORK", "当前无网络连接，无法签到", WeiboErrorCategory.NO_NETWORK),
            )
        }
        val cleanCid = Regex("""100808[A-Za-z0-9_]+""").find(containerId)?.value ?: containerId.trim()
        if (!buttonScheme.isNullOrBlank()) {
            val mobileRes = executeGuarded(
                call = { mobileApi.triggerContainerButton(requestUrl = buttonScheme) },
                parser = { root, _ ->
                    root["msg"]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                        ?.takeIf { it.isNotBlank() }
                        ?: "超话签到成功"
                },
            )
            if (mobileRes is NetworkResult.Success) return@withContext mobileRes
        }
        try {
            val encodedApi = URLEncoder.encode("http://i.huati.weibo.com/aj/super/checkin", "UTF-8")
            val url = "https://weibo.com/p/aj/general/button?ajwvr=6&api=$encodedApi" +
                "&texta=%E7%AD%BE%E5%88%B0&textb=%E5%B7%B2%E7%AD%BE%E5%88%B0&status=0" +
                "&id=${URLEncoder.encode(cleanCid, "UTF-8")}&location=page_100808_super_index" +
                "&timezone=GMT%2B0800&lang=zh-cn&plat=Win32&ua=Mozilla/5.0&screen=1920*1080"
            val req = Request.Builder()
                .url(url)
                .header("Referer", "https://weibo.com/p/$cleanCid/super_index")
                .header("X-Requested-With", "XMLHttpRequest")
                .get()
                .build()
            apiOkHttpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                val code = root?.get("code")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                val msg = root?.get("msg")?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                if (resp.isSuccessful && (code == "100000" || code == "382004" || (msg?.contains("已签") == true))) {
                    NetworkResult.Success(msg?.takeIf { it.isNotBlank() } ?: "超话签到成功")
                } else {
                    val mapped = WeiboErrorMapper.map(code, msg ?: "超话签到失败", resp.code)
                    NetworkResult.Failure(mapped)
                }
            }
        } catch (e: IOException) {
            NetworkResult.Failure(
                MappedWeiboError("NO_NETWORK", "签到网络中断：${e.message ?: "请检查网络"}", WeiboErrorCategory.NO_NETWORK),
            )
        } catch (t: Throwable) {
            NetworkResult.Failure(WeiboErrorMapper.map("-100000", t.message ?: "签到失败"))
        }
    }

    suspend fun fetchVideoPlayInfo(objectId: String): NetworkResult<VideoStreamBundle> = withContext(Dispatchers.IO) {
        val oid = objectId.trim()
        if (oid.isBlank() || oid == "page_video" || (!oid.contains(':') && oid.none(Char::isDigit))) {
            return@withContext NetworkResult.Failure(
                MappedWeiboError("VIDEO_OID_INVALID", "无效视频标识", WeiboErrorCategory.API_ERROR),
            )
        }
        val payload = """{"Component_Play_Playinfo":{"oid":"$oid"}}"""
        val endpoints = listOf(
            "https://weibo.com/tv/api/component?page=/tv/show/$oid" to "https://weibo.com/tv/show/$oid",
            "https://h5.video.weibo.com/api/component?page=/show/$oid" to "https://h5.video.weibo.com/show/$oid",
        )
        for ((url, referer) in endpoints) {
            try {
                val formBody = FormBody.Builder()
                    .add("data", payload)
                    .build()
                val reqBuilder = Request.Builder()
                    .url(url)
                    .header("Referer", referer)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .post(formBody)
                if (url.contains("weibo.com/tv")) {
                    reqBuilder.header("Page-Referer", "/tv/show/$oid")
                }
                apiOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (resp.isSuccessful && body.isNotBlank()) {
                        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull()
                        if (root != null) {
                            val bundle = WeiboJsonParser.parseVideoComponentPlayInfo(root)
                            if (bundle.qualities.isNotEmpty() || bundle.subtitles.isNotEmpty()) {
                                return@withContext NetworkResult.Success(bundle, body)
                            }
                        }
                    }
                }
            } catch (_: Throwable) {
                // Fall back to next video component endpoint
            }
        }
        NetworkResult.Failure(
            MappedWeiboError("VIDEO_INFO_EMPTY", "未获取到更多清晰度", WeiboErrorCategory.API_ERROR),
        )
    }

    companion object {
        private const val DESKTOP_UPLOAD_SOURCE = "339644097"
        private const val MAX_VIDEO_BYTES = 4L * 1024L * 1024L * 1024L
    }
}

internal fun buildCreateGroupPayload(name: String, isOpen: Boolean = false): String =
    buildJsonObject {
        put("name", name.trim())
        put("isOpen", isOpen)
    }.toString()

internal fun buildRenameGroupPayload(gid: String, newName: String, isOpen: Boolean = false): String =
    buildJsonObject {
        put("name", newName.trim())
        put("isOpen", isOpen)
        put("list_id", gid.trim())
    }.toString()

internal fun buildDeleteGroupPayload(gid: String): String =
    buildJsonObject {
        put("list_id", gid.trim())
    }.toString()

internal fun buildSetGroupPayload(
    uids: List<String>,
    listIds: List<String>,
    originListIds: List<String>,
): String {
    val cleanUids = uids.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanListIds = listIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val cleanOriginIds = originListIds.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    return buildJsonObject {
        put("uids", cleanUids.joinToString(","))
        put("list_ids", cleanListIds.joinToString(","))
        put("list_name", "")
        put("origin_list_ids", cleanOriginIds.joinToString(","))
    }.toString()
}

internal fun buildFollowUserPayload(uid: String, follow: Boolean): String {
    val cleanUid = uid.trim()
    return if (follow) {
        buildJsonObject {
            put("friend_uid", cleanUid)
            put("lpage", "profile")
            put("page", "profile")
        }.toString()
    } else {
        buildJsonObject {
            put("uid", cleanUid)
        }.toString()
    }
}
