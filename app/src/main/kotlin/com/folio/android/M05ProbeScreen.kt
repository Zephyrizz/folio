package com.folio.android

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import com.folio.core.ui.FolioMotion
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.folio.core.network.ProbeChannel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun M05ProbeScreen(
    onBack: (() -> Unit)? = null,
    vm: M05ViewModel = viewModel(),
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    var showWriteOps by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Folio M0.5 现代接口探路台", fontWeight = FontWeight.Bold)
                            Text(
                                "${state.packageName} · v${state.versionName} · 零旧.so",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        if (onBack != null) {
                            TextButton(onClick = onBack) {
                                Text("返回主页")
                            }
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Card 1: 16KB & Zero-.so Status
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("1. 16KB 合规与零旧 .so 运行态", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        DiagnosticRow("系统环境", "Android ${state.releaseVersion} (API ${state.sdkInt}) · ${state.deviceModel}")
                        DiagnosticRow(
                            "内核页大小 (_SC_PAGESIZE)",
                            when (state.pageSizeBytes) {
                                16384L -> "16384 bytes (16KB 页环境 ✓)"
                                4096L -> "4096 bytes (4KB 页环境)"
                                else -> "${state.pageSizeBytes} bytes"
                            },
                        )
                        DiagnosticRow("原生 .so 依赖", "0 个 (已退役旧版 4KB/8KB .so，纯 Kotlin 现代网络栈)")
                        DiagnosticRow("系统 ABI", state.supportedAbis.joinToString(", "))
                    }
                }

                // Card 2: Modern WebView Login & Session Status
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("2. 现代 Web 登录态与会话同步", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val sessionText = if (state.session.loggedIn) {
                            "已登录 ✓ (UID: ${state.session.uid ?: "未知"})"
                        } else {
                            "未登录（当前仅执行匿名公开探路）"
                        }
                        DiagnosticRow("会话状态", sessionText)
                        DiagnosticRow(
                            "m.weibo.cn 凭据",
                            "Cookies=${state.session.mWeiboCookieCount} · SUB=${if (state.session.hasMWeiboSub) "✓" else "✗"} · st=${state.session.stToken ?: "<无>"}",
                        )
                        DiagnosticRow(
                            "weibo.com 凭据",
                            "Cookies=${state.session.weiboComCookieCount} · SUB=${if (state.session.hasWeiboComSub) "✓" else "✗"} · XSRF=${state.session.weiboComXsrf?.take(12) ?: "<无>"}",
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = vm::openWebLogin,
                                modifier = Modifier.weight(1.4f),
                            ) {
                                Text("内置 WebView 登录微博")
                            }
                            FilledTonalButton(
                                onClick = vm::probeSessionConfig,
                                enabled = !state.isProbingNetwork,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("校验登录态")
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = vm::clearSession) {
                                Text("清空会话与 Cookie")
                            }
                        }
                    }
                }

                // Card 3: 6-Item Modern Feature Scoreboard
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("3. V1 六项现代特性字段实测看板", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val f = state.cumulativeFeatures
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeatureBadge("18图 (>9)", f.over9Pics, Modifier.weight(1f))
                            FeatureBadge("图视频混排", f.mixedMedia, Modifier.weight(1f))
                            FeatureBadge("实况图 Live", f.livePhoto, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FeatureBadge("长文章/长文", f.longArticle, Modifier.weight(1f))
                            FeatureBadge("已编辑/历史", f.editedHistory, Modifier.weight(1f))
                            FeatureBadge("IP 属地", f.ipLocation, Modifier.weight(1f))
                        }
                        f.latestIpSample?.let { sample ->
                            DiagnosticRow("最近捕获 IP 属地", sample)
                        }
                    }
                }

                // Card 4: Dual-channel Probe Panel
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("4. 双通道接口探测面板", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProbeChannel.entries.forEach { channel ->
                                FilterChip(
                                    selected = state.selectedChannel == channel,
                                    onClick = { vm.selectChannel(channel) },
                                    label = { Text(channel.label) },
                                )
                            }
                        }

                        if (state.discoveredIds.isNotEmpty()) {
                            Text(
                                "热搜/动态自动发现的真实微博 ID（点选填入）：",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                state.discoveredIds.forEach { item ->
                                    AssistChip(
                                        onClick = { vm.selectDiscoveredId(item) },
                                        label = { Text(item.label) },
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.statusIdInput,
                            onValueChange = vm::updateStatusId,
                            label = { Text("微博 ID（数字 mid 或 mblogid）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = vm::probeHotSearch,
                                enabled = !state.isProbingNetwork,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("热搜探路")
                            }
                            FilledTonalButton(
                                onClick = vm::probeFriendsTimeline,
                                enabled = !state.isProbingNetwork,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("关注时间线")
                            }
                            FilledTonalButton(
                                onClick = vm::probeAllGroups,
                                enabled = !state.isProbingNetwork,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("关注分组")
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(
                                onClick = vm::probeStatusBundle,
                                enabled = !state.isProbingNetwork,
                                modifier = Modifier.weight(1.3f),
                            ) {
                                Text("单条+评论+长文")
                            }
                            OutlinedButton(
                                onClick = vm::probeEditHistory,
                                enabled = !state.isProbingNetwork,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("编辑历史")
                            }
                        }

                        TextButton(onClick = { showWriteOps = !showWriteOps }) {
                            Text(if (showWriteOps) "收起安全写操作验证 ▲" else "展开安全写操作验证（点赞/收藏/仅自己可见发博） ▼")
                        }

                        AnimatedVisibility(
                visible = showWriteOps,
                enter = FolioMotion.panelEnter(),
                exit = FolioMotion.panelExit(),
            ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = state.testPostContent,
                                    onValueChange = vm::updateTestPostContent,
                                    label = { Text("测试微博文案（强制 visible=1 仅自己可见）") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = vm::probeLikeStatus,
                                        enabled = !state.isProbingNetwork,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("点赞测试")
                                    }
                                    OutlinedButton(
                                        onClick = vm::probeFavoriteStatus,
                                        enabled = !state.isProbingNetwork,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("收藏测试")
                                    }
                                    Button(
                                        onClick = vm::probePostSelfOnly,
                                        enabled = !state.isProbingNetwork,
                                        modifier = Modifier.weight(1.2f),
                                    ) {
                                        Text("仅自己可见发博")
                                    }
                                }
                            }
                        }

                        if (state.isProbingNetwork) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        if (state.probeHistorySummary.isNotEmpty()) {
                            Text(
                                "最近探路流水：\n" + state.probeHistorySummary.joinToString("\n"),
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        state.apiProbeResult?.let { res ->
                            DiagnosticRow("最近请求接口", "${res.endpoint} (${res.channel.label})")
                            DiagnosticRow(
                                "响应结果",
                                "HTTP ${res.httpCode} · ${if (res.succeeded) "成功 ✓" else "失败 ✗"}" +
                                    (res.weiboOk?.let { " · ok=$it" }.orEmpty()),
                            )
                            if (res.requiresLogin) {
                                Text(
                                    "提示：该接口返回需要登录（ok=-100），请点击上方“内置 WebView 登录微博”后再试。",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            res.weiboErrorMsg?.takeIf { !res.succeeded }?.let {
                                Text("服务端提示：$it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            res.exceptionMessage?.let {
                                Text("请求异常：$it", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                            res.featureReport?.let { rep ->
                                DiagnosticRow(
                                    "解析计数",
                                    "微博 ${rep.statusCount} 条 · 评论 ${rep.commentCount} 条 · IP属地 ${rep.ipLocationCount} 处",
                                )
                                DiagnosticRow(
                                    "本次检出特性",
                                    if (rep.detectedFields.isEmpty()) "无" else rep.detectedFields.joinToString(", "),
                                )
                                if (rep.ipSamples.isNotEmpty()) {
                                    Text(
                                        "IP 属地样本：\n" + rep.ipSamples.joinToString("\n"),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (rep.sampleLines.isNotEmpty()) {
                                    Text(
                                        "内容预览：\n" + rep.sampleLines.joinToString("\n"),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                            if (res.rawPreview.isNotBlank()) {
                                Text(
                                    res.rawPreview.take(1200),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (state.showWebLogin) {
            WeiboWebLoginOverlay(
                initialUrl = state.webLoginUrl,
                onCookiesCaptured = { mCookie, comCookie, close ->
                    vm.onWebViewCookiesCaptured(mCookie, comCookie, close)
                },
                onClose = vm::closeWebLogin,
            )
        }
    }
}

@Composable
private fun FeatureBadge(
    label: String,
    detected: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = if (detected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (detected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (detected) "已实测 ✓" else "待样本",
                style = MaterialTheme.typography.labelSmall,
                color = if (detected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WeiboWebLoginOverlay(
    initialUrl: String,
    onCookiesCaptured: (mWeiboCookie: String?, weiboComCookie: String?, closeOverlay: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    fun extractCookiesAndNotify(closeOverlay: Boolean) {
        val cm = CookieManager.getInstance()
        cm.flush()
        val mCookie = cm.getCookie("https://m.weibo.cn")
        val comCookie = cm.getCookie("https://weibo.com")
        onCookiesCaptured(mCookie, comCookie, closeOverlay)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("微博网页登录（自动提取 Cookie）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = onClose) {
                            Text("关闭")
                        }
                    }
                    Text(
                        currentUrl,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { webViewRef?.loadUrl("https://weibo.com/") },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("同步 weibo.com")
                        }
                        Button(
                            onClick = { extractCookiesAndNotify(closeOverlay = true) },
                            modifier = Modifier.weight(1.3f),
                        ) {
                            Text("完成并提取登录态")
                        }
                    }
                }
            }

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
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                val scheme = request.url.scheme?.lowercase()
                                return scheme != "http" && scheme != "https"
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                super.onPageFinished(view, url)
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                    val cmNow = CookieManager.getInstance()
                                    val mCookie = cmNow.getCookie("https://m.weibo.cn")
                                    val comCookie = cmNow.getCookie("https://weibo.com")
                                    if (!mCookie.isNullOrBlank() || !comCookie.isNullOrBlank()) {
                                        onCookiesCaptured(mCookie, comCookie, false)
                                    }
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

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        )
    }
}
