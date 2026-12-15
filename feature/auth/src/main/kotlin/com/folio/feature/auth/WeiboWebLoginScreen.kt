package com.folio.feature.auth

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

enum class WebLoginMode {
    ADD_ACCOUNT,
    REAUTH,
    RISK_CHALLENGE,
}

const val DEFAULT_WEIBO_LOGIN_URL =
    "https://passport.weibo.com/sso/signin?entry=wapsso&source=wapssowb&url=https%3A%2F%2Fm.weibo.cn%2F"

/**
 * Full-screen Material 3 WebView login/captcha flow.
 * Clears CookieManager when adding a separate account so multi-account logins do not overwrite each other.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WeiboWebLoginScreen(
    mode: WebLoginMode,
    initialUrl: String = DEFAULT_WEIBO_LOGIN_URL,
    statusMessage: String? = null,
    isVerifying: Boolean = false,
    onSubmitCookies: (mWeiboCookie: String?, weiboComCookie: String?) -> Unit,
    onClose: () -> Unit,
) {
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var cookiesClearedForNewAccount by remember(mode) { mutableStateOf(mode != WebLoginMode.ADD_ACCOUNT) }

    LaunchedEffect(mode) {
        if (mode == WebLoginMode.ADD_ACCOUNT) {
            val cm = CookieManager.getInstance()
            cm.removeAllCookies {
                cm.flush()
                cookiesClearedForNewAccount = true
            }
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    fun captureAndSubmit() {
        val cm = CookieManager.getInstance()
        cm.flush()
        val mCookie = cm.getCookie("https://m.weibo.cn")
        val comCookie = cm.getCookie("https://weibo.com")
        onSubmitCookies(mCookie, comCookie)
    }

    val titleText = when (mode) {
        WebLoginMode.ADD_ACCOUNT -> "添加微博账号（Keystore 加密存盘）"
        WebLoginMode.REAUTH -> "重新登录以刷新授权"
        WebLoginMode.RISK_CHALLENGE -> "安全验证 / 滑块恢复"
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(titleText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = onClose) {
                            Text("取消")
                        }
                    }
                    Text(
                        text = currentUrl,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!statusMessage.isNullOrBlank()) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (isVerifying) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { webViewRef?.loadUrl("https://weibo.com/") },
                            enabled = !isVerifying,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("同步 weibo.com")
                        }
                        Button(
                            onClick = ::captureAndSubmit,
                            enabled = !isVerifying,
                            modifier = Modifier.weight(1.3f),
                        ) {
                            Text(
                                if (mode == WebLoginMode.RISK_CHALLENGE) "验证完成，继续请求" else "完成并保存账号",
                            )
                        }
                    }
                }
            }

            if (cookiesClearedForNewAccount) {
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    factory = { context ->
                        WebView(context).apply {
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.userAgentString = settings.userAgentString.replace("; wv", "")
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val scheme = request.url.scheme?.lowercase()
                                    return scheme != "http" && scheme != "https"
                                }

                                override fun onPageFinished(view: WebView, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                }
                            }
                            loadUrl(initialUrl)
                            webViewRef = this
                        }
                    },
                )
            }
        }
    }
}
