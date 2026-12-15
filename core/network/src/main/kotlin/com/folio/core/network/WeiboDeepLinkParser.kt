package com.folio.core.network

import java.net.URI
import java.net.URLDecoder

sealed class FolioDeepLink {
    data class Status(
        val idOrMblogId: String,
        val anchorCommentId: String? = null,
    ) : FolioDeepLink()

    data class Profile(
        val uid: String? = null,
        val screenName: String? = null,
    ) : FolioDeepLink()

    data class SuperTopic(
        val containerId: String,
        val title: String = "",
    ) : FolioDeepLink()

    data class Search(
        val keyword: String,
    ) : FolioDeepLink()

    data object MessageTab : FolioDeepLink()

    data class WebLoginQrConfirm(
        val url: String,
    ) : FolioDeepLink()

    data class InAppBrowser(
        val url: String,
    ) : FolioDeepLink()

    data class Unsupported(
        val raw: String,
    ) : FolioDeepLink()
}

/**
 * Pure Kotlin Deep Link & QR payload parser supporting `https://weibo.com`, `m.weibo.cn`,
 * `s.weibo.com`, `sinaweibo://`, `folio://`, and QR web-login confirmation links.
 */
object WeiboDeepLinkParser {

    private val trustedCookieHosts = listOf("weibo.com", "weibo.cn", "sina.com.cn")
    private val qrLoginHosts = listOf(
        "passport.weibo.cn",
        "passport.weibo.com",
        "qr.weibo.cn",
        "login.sina.com.cn",
        "login.weibo.cn",
    )

    fun isTrustedWeiboCookieHost(host: String): Boolean {
        val h = host.trim().lowercase()
        if (h.isBlank()) return false
        return trustedCookieHosts.any { base -> h == base || h.endsWith(".$base") }
    }

    fun isWebAuthOrVerifyUrl(rawUrl: String): Boolean {
        val parsed = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val host = parsed.host?.lowercase().orEmpty()
        val path = parsed.path?.lowercase().orEmpty()
        return qrLoginHosts.any { host == it || host.endsWith(".$it") } ||
            path.contains("/qrlogin") ||
            path.contains("/signin") ||
            path.contains("/login") ||
            path.contains("/captcha") ||
            path.contains("/verify")
    }

    fun parse(raw: String): FolioDeepLink {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return FolioDeepLink.Unsupported(raw)

        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return FolioDeepLink.Unsupported(raw)
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        val params = parseQueryParams(uri.rawQuery)

        if (scheme == "folio") {
            return when (host) {
                "profile" -> {
                    val uid = params["uid"]?.takeIf { it.isNotBlank() }
                    val nick = params["screenName"]?.takeIf { it.isNotBlank() }
                        ?: params["nick"]?.takeIf { it.isNotBlank() }
                    if (uid != null || nick != null) FolioDeepLink.Profile(uid = uid, screenName = nick)
                    else FolioDeepLink.Unsupported(raw)
                }
                "supertopic" -> {
                    val cid = params["containerId"] ?: params["containerid"]
                    if (!cid.isNullOrBlank()) {
                        FolioDeepLink.SuperTopic(containerId = cid, title = params["title"].orEmpty())
                    } else {
                        FolioDeepLink.Unsupported(raw)
                    }
                }
                "status" -> {
                    val mid = params["mid"] ?: params["id"]
                    if (!mid.isNullOrBlank()) {
                        FolioDeepLink.Status(idOrMblogId = mid, anchorCommentId = params["commentId"])
                    } else {
                        FolioDeepLink.Unsupported(raw)
                    }
                }
                "messages" -> FolioDeepLink.MessageTab
                "search" -> {
                    val q = params["q"].orEmpty()
                    if (q.isNotBlank()) FolioDeepLink.Search(q) else FolioDeepLink.Unsupported(raw)
                }
                else -> FolioDeepLink.Unsupported(raw)
            }
        }

        if (scheme == "sinaweibo") {
            return when (host) {
                "detail", "mblogdetail" -> {
                    val id = params["mblogid"] ?: params["id"] ?: params["mid"]
                    if (!id.isNullOrBlank()) {
                        FolioDeepLink.Status(idOrMblogId = id, anchorCommentId = params["commentId"] ?: params["cid"])
                    } else {
                        FolioDeepLink.Unsupported(raw)
                    }
                }
                "userinfo", "user", "profile" -> {
                    val uid = params["uid"]?.takeIf { it.isNotBlank() }
                    val nick = (params["nick"] ?: params["screen_name"])?.takeIf { it.isNotBlank() }
                    if (uid != null || nick != null) FolioDeepLink.Profile(uid = uid, screenName = nick)
                    else FolioDeepLink.Unsupported(raw)
                }
                "pageinfo", "supertopic" -> {
                    val cid = params["containerid"] ?: params["containerId"]
                    if (!cid.isNullOrBlank()) {
                        FolioDeepLink.SuperTopic(containerId = cid, title = params["title"].orEmpty())
                    } else {
                        FolioDeepLink.Unsupported(raw)
                    }
                }
                "searchall", "search" -> {
                    val q = params["q"] ?: params["keyword"]
                    if (!q.isNullOrBlank()) FolioDeepLink.Search(q) else FolioDeepLink.Unsupported(raw)
                }
                "browser" -> {
                    val target = params["url"].orEmpty()
                    val safe = ensureHttpsIfSupported(target)
                    if (safe != null) parse(safe) else FolioDeepLink.Unsupported(raw)
                }
                else -> FolioDeepLink.Unsupported(raw)
            }
        }

        val safeHttps = ensureHttpsIfSupported(trimmed) ?: return FolioDeepLink.Unsupported(raw)
        val httpsUri = runCatching { URI(safeHttps) }.getOrNull() ?: return FolioDeepLink.Unsupported(raw)
        val httpsHost = httpsUri.host?.lowercase().orEmpty()
        val httpsPath = httpsUri.path.orEmpty()
        val httpsParams = parseQueryParams(httpsUri.rawQuery)

        // QR web login confirmation URLs should open inside the authenticated InAppBrowser
        if ((qrLoginHosts.any { httpsHost == it || httpsHost.endsWith(".$it") } &&
                (httpsHost == "qr.weibo.cn" ||
                    httpsPath.contains("qr", ignoreCase = true) ||
                    httpsParams.containsKey("qrid") ||
                    httpsParams.containsKey("qr") ||
                    httpsPath.contains("signin", ignoreCase = true))) ||
            (isTrustedWeiboCookieHost(httpsHost) &&
                (httpsPath.contains("qrcode", ignoreCase = true) || httpsParams.containsKey("qrid")))
        ) {
            return FolioDeepLink.WebLoginQrConfirm(safeHttps)
        }

        if (httpsHost == "s.weibo.com") {
            val q = httpsParams["q"]?.takeIf { it.isNotBlank() }
                ?: Regex("""^/weibo/([^/?#]+)""").find(httpsPath)?.groupValues?.getOrNull(1)
                    ?.let(::decodeUrlComponent)
            if (!q.isNullOrBlank()) return FolioDeepLink.Search(q)
        }

        val isWeiboDomain = isTrustedWeiboCookieHost(httpsHost)
        if (isWeiboDomain) {
            // SuperTopic `/p/100808...` or `/p/index?containerid=100808...`
            val superCidFromPath = Regex("""^/p/(100808[A-Za-z0-9_]+)""").find(httpsPath)?.groupValues?.getOrNull(1)
            val superCidFromParam = httpsParams["containerid"]?.takeIf { it.startsWith("100808") }
            val superCid = superCidFromPath ?: superCidFromParam
            if (!superCid.isNullOrBlank()) {
                return FolioDeepLink.SuperTopic(containerId = superCid, title = httpsParams["title"].orEmpty())
            }

            // Profile `/u/{uid}`, `/profile/{uid}`, `/n/{screenName}`
            val profileUid = Regex("""^/(?:u|profile)/(\d{5,15})/?$""").find(httpsPath)?.groupValues?.getOrNull(1)
                ?: httpsParams["uid"]?.takeIf { httpsPath.startsWith("/u") && it.all(Char::isDigit) }
            if (!profileUid.isNullOrBlank()) {
                return FolioDeepLink.Profile(uid = profileUid)
            }
            val profileNick = Regex("""^/n/([^/?#]+)/?$""").find(httpsPath)?.groupValues?.getOrNull(1)
                ?.let(::decodeUrlComponent)
            if (!profileNick.isNullOrBlank()) {
                return FolioDeepLink.Profile(screenName = profileNick)
            }

            // Status `/{uid}/{mblogid}`, `/detail/{mid}`, `/status/{mid}`
            val statusDetailId = Regex("""^/(?:detail|status)/([A-Za-z0-9]+)/?$""").find(httpsPath)?.groupValues?.getOrNull(1)
                ?: Regex("""^/\d{5,15}/([A-Za-z0-9]{6,20})/?$""").find(httpsPath)?.groupValues?.getOrNull(1)
            if (!statusDetailId.isNullOrBlank()) {
                return FolioDeepLink.Status(
                    idOrMblogId = statusDetailId,
                    anchorCommentId = httpsParams["commentId"] ?: httpsParams["cid"],
                )
            }

            // Bare numeric UID path `weibo.com/1234567890`
            val bareUid = Regex("""^/(\d{5,15})/?$""").find(httpsPath)?.groupValues?.getOrNull(1)
            if (!bareUid.isNullOrBlank()) {
                return FolioDeepLink.Profile(uid = bareUid)
            }

            // Search keyword `m.weibo.cn/search?containerid=100103type=1&q=...`
            val searchCid = httpsParams["containerid"]
            if (!searchCid.isNullOrBlank() && searchCid.contains("q=")) {
                val q = searchCid.substringAfter("q=").substringBefore("&").let(::decodeUrlComponent)
                if (q.isNotBlank()) return FolioDeepLink.Search(q)
            }
        }

        return FolioDeepLink.InAppBrowser(safeHttps)
    }

    fun ensureHttpsIfSupported(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase()
        return when {
            lower.startsWith("https://") -> trimmed
            lower.startsWith("http://") -> "https://${trimmed.substring(7)}"
            lower.startsWith("//") -> "https:$trimmed"
            else -> null
        }
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        val map = linkedMapOf<String, String>()
        rawQuery.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val idx = pair.indexOf('=')
            val key = decodeUrlComponent(if (idx >= 0) pair.substring(0, idx) else pair)
            val value = if (idx >= 0) decodeUrlComponent(pair.substring(idx + 1)) else ""
            if (key.isNotBlank()) map[key] = value
        }
        return map
    }

    private fun decodeUrlComponent(value: String): String {
        return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
