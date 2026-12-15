package com.folio.core.network

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

@Serializable
data class StoredAccountCredentials(
    val uid: String,
    val mWeiboCookies: Map<String, String> = emptyMap(),
    val weiboComCookies: Map<String, String> = emptyMap(),
    val stToken: String? = null,
)

data class SessionSnapshot(
    val loggedIn: Boolean = false,
    val uid: String? = null,
    val stToken: String? = null,
    val mWeiboCookieCount: Int = 0,
    val weiboComCookieCount: Int = 0,
    val hasMWeiboSub: Boolean = false,
    val hasWeiboComSub: Boolean = false,
    val weiboComXsrf: String? = null,
)

/**
 * Thread-safe in-memory store for modern Weibo Web cookies, `XSRF-TOKEN`, and `m.weibo.cn` `st` token.
 * No plaintext credentials are persisted to disk during M0.5 (Keystore + Room arrives in M1).
 */
class WeiboSessionStore {
    private val lock = Any()
    private val mWeiboCookies = linkedMapOf<String, String>()
    private val weiboComCookies = linkedMapOf<String, String>()

    private var loggedIn: Boolean = false
    private var uid: String? = null
    private var stToken: String? = null

    private val _snapshot = MutableStateFlow(SessionSnapshot())
    val snapshot: StateFlow<SessionSnapshot> = _snapshot.asStateFlow()

    fun importCookieHeader(domainOrUrl: String, rawCookieHeader: String?) {
        if (rawCookieHeader.isNullOrBlank()) return
        val bucket = bucketFor(domainOrUrl) ?: return
        synchronized(lock) {
            rawCookieHeader.split(';').forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val name = part.substring(0, idx).trim()
                    val value = part.substring(idx + 1).trim()
                    if (name.isNotEmpty() && value.isNotEmpty() && !value.equals("deleted", ignoreCase = true)) {
                        bucket[name] = value
                    }
                }
            }
            publishLocked()
        }
    }

    fun updateCookiesFromOkHttp(host: String, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val now = System.currentTimeMillis()
        synchronized(lock) {
            for (cookie in cookies) {
                val targetHost = cookie.domain.ifBlank { host }
                val bucket = bucketFor(targetHost) ?: bucketFor(host) ?: continue
                val expired = cookie.expiresAt <= now
                if (expired || cookie.value.isBlank() || cookie.value.equals("deleted", ignoreCase = true)) {
                    bucket.remove(cookie.name)
                } else {
                    bucket[cookie.name] = cookie.value
                }
            }
            publishLocked()
        }
    }

    fun loadCookiesForOkHttp(url: HttpUrl): List<Cookie> {
        val bucket = bucketFor(url.host) ?: return emptyList()
        synchronized(lock) {
            if (bucket.isEmpty()) return emptyList()
            return bucket.entries.mapNotNull { (name, value) ->
                runCatching {
                    Cookie.Builder()
                        .domain(url.host)
                        .path("/")
                        .name(name)
                        .value(value)
                        .build()
                }.getOrNull()
            }
        }
    }

    fun updateFromConfig(loggedIn: Boolean, uid: String?, stToken: String?) {
        synchronized(lock) {
            this.loggedIn = loggedIn
            if (!uid.isNullOrBlank()) {
                this.uid = uid
            } else if (!loggedIn) {
                this.uid = null
            }
            if (!stToken.isNullOrBlank()) {
                this.stToken = stToken
            }
            publishLocked()
        }
    }

    fun cookieHeaderForHost(host: String): String {
        val bucket = bucketFor(host) ?: return ""
        synchronized(lock) {
            return bucket.entries.joinToString("; ") { (k, v) -> "$k=$v" }
        }
    }

    fun xsrfTokenForHost(host: String): String? {
        val lower = host.lowercase()
        synchronized(lock) {
            return when {
                lower.endsWith("weibo.com") -> weiboComCookies["XSRF-TOKEN"]
                lower.endsWith("weibo.cn") -> mWeiboCookies["XSRF-TOKEN"] ?: stToken
                else -> null
            }
        }
    }

    fun currentStToken(): String? = synchronized(lock) {
        stToken ?: mWeiboCookies["XSRF-TOKEN"]
    }

    fun updateUid(newUid: String) {
        if (newUid.isBlank()) return
        synchronized(lock) {
            uid = newUid
            loggedIn = true
            publishLocked()
        }
    }

    fun hasAnySubCookie(): Boolean = synchronized(lock) {
        mWeiboCookies.containsKey("SUB") || weiboComCookies.containsKey("SUB")
    }

    fun exportCredentials(): StoredAccountCredentials? = synchronized(lock) {
        val currentUid = uid?.takeIf { it.isNotBlank() } ?: return@synchronized null
        if (mWeiboCookies.isEmpty() && weiboComCookies.isEmpty()) return@synchronized null
        StoredAccountCredentials(
            uid = currentUid,
            mWeiboCookies = mWeiboCookies.toMap(),
            weiboComCookies = weiboComCookies.toMap(),
            stToken = stToken,
        )
    }

    fun restoreCredentials(credentials: StoredAccountCredentials) {
        synchronized(lock) {
            mWeiboCookies.clear()
            mWeiboCookies.putAll(credentials.mWeiboCookies)
            weiboComCookies.clear()
            weiboComCookies.putAll(credentials.weiboComCookies)
            uid = credentials.uid
            stToken = credentials.stToken
            loggedIn = credentials.uid.isNotBlank() &&
                (mWeiboCookies.containsKey("SUB") || weiboComCookies.containsKey("SUB"))
            publishLocked()
        }
    }

    fun clear() {
        synchronized(lock) {
            mWeiboCookies.clear()
            weiboComCookies.clear()
            loggedIn = false
            uid = null
            stToken = null
            publishLocked()
        }
    }

    private fun bucketFor(domainOrUrl: String): MutableMap<String, String>? {
        val lower = domainOrUrl.lowercase()
        return when {
            lower.contains("weibo.cn") -> mWeiboCookies
            lower.contains("weibo.com") -> weiboComCookies
            else -> null
        }
    }

    private fun publishLocked() {
        _snapshot.value = SessionSnapshot(
            loggedIn = loggedIn,
            uid = uid,
            stToken = stToken,
            mWeiboCookieCount = mWeiboCookies.size,
            weiboComCookieCount = weiboComCookies.size,
            hasMWeiboSub = mWeiboCookies.containsKey("SUB"),
            hasWeiboComSub = weiboComCookies.containsKey("SUB"),
            weiboComXsrf = weiboComCookies["XSRF-TOKEN"],
        )
    }
}

class WeiboCookieJar(
    private val store: WeiboSessionStore,
) : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        store.updateCookiesFromOkHttp(url.host, cookies)
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        return store.loadCookiesForOkHttp(url)
    }
}
