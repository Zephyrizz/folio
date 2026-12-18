package com.folio.core.network

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Injects browser-consistent headers and XSRF/PWA headers for `m.weibo.cn` and `weibo.com/ajax`.
 */
class WeiboHeaderInterceptor(
    private val sessionStore: WeiboSessionStore,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host.lowercase()
        val builder = request.newBuilder()

        when {
            host == "api.weibo.com" || host == "rm.api.weibo.com" || host == "upload.api.weibo.com" -> {
                builder.header("User-Agent", DESKTOP_USER_AGENT)
                builder.header("Referer", "https://api.weibo.com/chat")
                if (request.method != "GET" && request.header("Origin") == null) {
                    builder.header("Origin", "https://api.weibo.com")
                }
                builder.header("Accept", "application/json, text/plain, */*")
            }

            host.endsWith("weibo.cn") -> {
                builder.header("User-Agent", MOBILE_USER_AGENT)
                builder.header("Referer", "https://m.weibo.cn/")
                if (request.method != "GET" && request.header("Origin") == null) {
                    builder.header("Origin", "https://m.weibo.cn")
                }
                builder.header("X-Requested-With", "XMLHttpRequest")
                builder.header("MWeibo-Pwa", "1")
                builder.header("Accept", "application/json, text/plain, */*")
                sessionStore.xsrfTokenForHost(host)?.takeIf { it.isNotBlank() }?.let { xsrf ->
                    builder.header("X-XSRF-TOKEN", xsrf)
                }
            }

            host.endsWith("weibo.com") -> {
                builder.header("User-Agent", DESKTOP_USER_AGENT)
                builder.header("Referer", "https://weibo.com/")
                if (request.method != "GET" && request.header("Origin") == null) {
                    builder.header("Origin", "https://weibo.com")
                }
                builder.header("X-Requested-With", "XMLHttpRequest")
                builder.header("Accept", "application/json, text/plain, */*")
                sessionStore.xsrfTokenForHost(host)?.takeIf { it.isNotBlank() }?.let { xsrf ->
                    builder.header("X-XSRF-TOKEN", xsrf)
                }
            }
        }

        return chain.proceed(builder.build())
    }

    companion object {
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val WEIBO_INAPP_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 8 Build/AP3A.241005.015; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36 Weibo (Google-Pixel8__weibo__14.11.0__android__android15)"
    }
}
