package com.folio.feature.discovery.browser

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.folio.core.network.FolioDeepLink
import com.folio.core.network.StoredAccountCredentials
import com.folio.core.network.WeiboDeepLinkParser
import com.folio.core.network.WeiboHeaderInterceptor
import com.folio.core.network.WeiboSessionStore
import com.folio.core.ui.LocalPageIsForeground
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InAppBrowserScreen(
    initialUrl: String,
    sessionStore: WeiboSessionStore,
    darkTheme: Boolean,
    textZoom: Int = 100,
    onBack: () -> Unit,
    onOpenNativeDeepLink: (FolioDeepLink) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val safeInitialUrl = remember(initialUrl) {
        WeiboDeepLinkParser.ensureHttpsIfSupported(initialUrl) ?: "https://weibo.com"
    }
    val isAuthFlow = remember(safeInitialUrl) {
        WeiboDeepLinkParser.isWebAuthOrVerifyUrl(safeInitialUrl)
    }
    var currentUrl by remember(safeInitialUrl) { mutableStateOf(safeInitialUrl) }
    var pageTitle by remember { mutableStateOf(if (isAuthFlow) "扫码确认登录" else "安全网页浏览") }
    var progress by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var cookiesReady by remember(safeInitialUrl) { mutableStateOf(false) }

    LaunchedEffect(safeInitialUrl) {
        if (isAuthFlow && sessionStore.exportCredentials() == null) {
            snackbarHostState.showSnackbar("请先在 Folio 登录微博账号后再扫码确认网页登录")
        }
        syncTrustedWeiboCookiesAsync(safeInitialUrl, sessionStore)
        cookiesReady = true
    }

    val nativeCandidate = remember(currentUrl) {
        if (WeiboDeepLinkParser.isWebAuthOrVerifyUrl(currentUrl)) {
            null
        } else {
            when (val parsed = WeiboDeepLinkParser.parse(currentUrl)) {
                is FolioDeepLink.Status,
                is FolioDeepLink.Profile,
                is FolioDeepLink.SuperTopic,
                is FolioDeepLink.Search,
                -> parsed
                else -> null
            }
        }
    }

    BackHandler(enabled = LocalPageIsForeground.current && webViewRef?.canGoBack() == true) {
        webViewRef?.goBack()
    }

    val currentHost = remember(currentUrl) {
        runCatching { Uri.parse(currentUrl).host.orEmpty() }.getOrDefault("")
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "关闭")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = pageTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = "HTTPS",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = currentHost.ifBlank { currentUrl },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    if (nativeCandidate != null) {
                        TextButton(onClick = { onOpenNativeDeepLink(nativeCandidate) }) {
                            Text("原生打开")
                        }
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("复制链接") },
                                onClick = {
                                    menuExpanded = false
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("url", currentUrl))
                                    scope.launch { snackbarHostState.showSnackbar("已复制链接") }
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("在系统浏览器打开") },
                                leadingIcon = { Icon(Icons.Rounded.OpenInBrowser, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
                                    }
                                },
                            )
                        }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
        ) {
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!cookiesReady) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        var hasLoadedInitial = false
                        WebView(ctx).apply {
                            webViewRef = this
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.userAgentString = if (isAuthFlow) {
                                WeiboHeaderInterceptor.WEIBO_INAPP_USER_AGENT
                            } else {
                                WeiboHeaderInterceptor.MOBILE_USER_AGENT
                            }
                            settings.textZoom = textZoom
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                                runCatching {
                                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, darkTheme)
                                }
                            }

                            webChromeClient = object : android.webkit.WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }

                                override fun onReceivedTitle(view: WebView?, title: String?) {
                                    if (!title.isNullOrBlank()) pageTitle = title
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val raw = request?.url?.toString().orEmpty()
                                    val scheme = request?.url?.scheme?.lowercase().orEmpty()
                                    if (scheme == "sinaweibo" || scheme == "folio") {
                                        val parsed = WeiboDeepLinkParser.parse(raw)
                                        if (parsed !is FolioDeepLink.Unsupported) {
                                            onOpenNativeDeepLink(parsed)
                                        }
                                        return true
                                    }
                                    if (scheme == "http") {
                                        val upgraded = WeiboDeepLinkParser.ensureHttpsIfSupported(raw)
                                        if (upgraded != null) {
                                            currentUrl = upgraded
                                            scope.launch {
                                                syncTrustedWeiboCookiesAsync(upgraded, sessionStore)
                                                view?.loadUrl(upgraded)
                                            }
                                        }
                                        return true
                                    }
                                    if (scheme != "https") {
                                        scope.launch { snackbarHostState.showSnackbar("已拦截不安全的非 HTTPS 链接") }
                                        return true
                                    }
                                    if (!isAuthFlow && !WeiboDeepLinkParser.isWebAuthOrVerifyUrl(raw)) {
                                        scope.launch { syncTrustedWeiboCookiesAsync(raw, sessionStore) }
                                    }
                                    currentUrl = raw
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) currentUrl = url
                                }
                            }
                            if (!hasLoadedInitial) {
                                hasLoadedInitial = true
                                loadUrl(safeInitialUrl)
                            }
                        }
                    },
                    update = { wv ->
                        wv.settings.textZoom = textZoom
                        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                            runCatching {
                                WebSettingsCompat.setAlgorithmicDarkeningAllowed(wv.settings, darkTheme)
                            }
                        }
                    },
                )
            }
        }
    }
}

internal data class CookieSyncEntry(
    val url: String,
    val header: String,
)

internal fun buildTrustedCookieSyncEntries(creds: StoredAccountCredentials): List<CookieSyncEntry> {
    val authKeys = listOf("SUB", "SUBP", "ALF", "SCF", "SSOLoginState")
    val cnCookies = linkedMapOf<String, String>().apply {
        putAll(creds.mWeiboCookies.filterKeys { !it.equals("M_WEIBOCN_PARAMS", ignoreCase = true) })
        authKeys.forEach { key ->
            if (this[key].isNullOrBlank()) {
                creds.weiboComCookies[key]?.takeIf { it.isNotBlank() }?.let { put(key, it) }
            }
        }
    }
    val comCookies = linkedMapOf<String, String>().apply {
        putAll(creds.weiboComCookies)
        authKeys.forEach { key ->
            if (this[key].isNullOrBlank()) {
                creds.mWeiboCookies[key]?.takeIf { it.isNotBlank() }?.let { put(key, it) }
            }
        }
    }

    val entries = mutableListOf<CookieSyncEntry>()
    val legacyHostClearUrls = listOf(
        "https://passport.weibo.cn",
        "https://qr.weibo.cn",
        "https://m.weibo.cn",
        "https://passport.weibo.com",
        "https://login.sina.com.cn",
    )
    legacyHostClearUrls.forEach { hostUrl ->
        authKeys.forEach { key ->
            entries += CookieSyncEntry(hostUrl, "$key=; Max-Age=0; Path=/")
        }
    }

    cnCookies.forEach { (k, v) ->
        entries += CookieSyncEntry("https://weibo.cn", "$k=$v; Domain=.weibo.cn; Path=/; Secure")
    }
    comCookies.forEach { (k, v) ->
        entries += CookieSyncEntry("https://weibo.com", "$k=$v; Domain=.weibo.com; Path=/; Secure")
    }

    val sinaSub = cnCookies["SUB"] ?: comCookies["SUB"]
    val sinaSubp = cnCookies["SUBP"] ?: comCookies["SUBP"]
    if (!sinaSub.isNullOrBlank()) {
        entries += CookieSyncEntry("https://sina.com.cn", "SUB=$sinaSub; Domain=.sina.com.cn; Path=/; Secure")
    }
    if (!sinaSubp.isNullOrBlank()) {
        entries += CookieSyncEntry("https://sina.com.cn", "SUBP=$sinaSubp; Domain=.sina.com.cn; Path=/; Secure")
    }
    return entries
}

private suspend fun syncTrustedWeiboCookiesAsync(
    url: String,
    sessionStore: WeiboSessionStore,
) {
    val host = runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
    if (!WeiboDeepLinkParser.isTrustedWeiboCookieHost(host)) return
    val creds = sessionStore.exportCredentials() ?: return
    val cm = CookieManager.getInstance()
    cm.setAcceptCookie(true)
    val entries = buildTrustedCookieSyncEntries(creds)
    withTimeoutOrNull(1500L) {
        entries.forEach { entry ->
            suspendCancellableCoroutine<Unit> { cont ->
                cm.setCookie(entry.url, entry.header) {
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }
    cm.flush()
}
