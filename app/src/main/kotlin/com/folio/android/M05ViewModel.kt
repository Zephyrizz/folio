package com.folio.android

import android.os.Build
import android.system.Os
import android.system.OsConstants
import android.util.Log
import android.webkit.CookieManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.folio.core.network.ApiProbeResult
import com.folio.core.network.DiscoveredStatusId
import com.folio.core.network.ModernFeatureReport
import com.folio.core.network.ModernWeiboProbeRepository
import com.folio.core.network.ProbeChannel
import com.folio.core.network.SessionSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CumulativeFeatureStatus(
    val over9Pics: Boolean = false,
    val mixedMedia: Boolean = false,
    val livePhoto: Boolean = false,
    val longArticle: Boolean = false,
    val editedHistory: Boolean = false,
    val ipLocation: Boolean = false,
    val latestIpSample: String? = null,
) {
    fun accumulate(report: ModernFeatureReport?): CumulativeFeatureStatus {
        if (report == null) return this
        return copy(
            over9Pics = over9Pics || report.multiPicOver9Count > 0,
            mixedMedia = mixedMedia || report.mixedMediaCount > 0,
            livePhoto = livePhoto || report.livePhotoCount > 0,
            longArticle = longArticle || report.longArticleCount > 0,
            editedHistory = editedHistory || report.editedStatusCount > 0,
            ipLocation = ipLocation || report.ipLocationCount > 0,
            latestIpSample = report.ipSamples.firstOrNull() ?: latestIpSample,
        )
    }
}

data class M05UiState(
    val packageName: String = BuildConfig.APPLICATION_ID,
    val versionName: String = BuildConfig.VERSION_NAME,
    val sdkInt: Int = Build.VERSION.SDK_INT,
    val releaseVersion: String = Build.VERSION.RELEASE,
    val pageSizeBytes: Long = runCatching { Os.sysconf(OsConstants._SC_PAGESIZE) }.getOrDefault(-1L),
    val deviceModel: String = "${Build.MANUFACTURER} ${Build.MODEL}",
    val supportedAbis: List<String> = Build.SUPPORTED_ABIS.toList(),
    val session: SessionSnapshot = SessionSnapshot(),
    val selectedChannel: ProbeChannel = ProbeChannel.MOBILE_WEB,
    val statusIdInput: String = "",
    val discoveredIds: List<DiscoveredStatusId> = emptyList(),
    val testPostContent: String = "[Folio M0.5 仅自己可见接口测试]",
    val showWebLogin: Boolean = false,
    val webLoginUrl: String = DEFAULT_WEIBO_LOGIN_URL,
    val cumulativeFeatures: CumulativeFeatureStatus = CumulativeFeatureStatus(),
    val isProbingNetwork: Boolean = false,
    val apiProbeResult: ApiProbeResult? = null,
    val probeHistorySummary: List<String> = emptyList(),
) {
    companion object {
        const val DEFAULT_WEIBO_LOGIN_URL =
            "https://passport.weibo.com/sso/signin?entry=wapsso&source=wapssowb&url=https%3A%2F%2Fm.weibo.cn%2F"
    }
}

class M05ViewModel : ViewModel() {
    private val repository = ModernWeiboProbeRepository()

    private val _uiState = MutableStateFlow(M05UiState())
    val uiState: StateFlow<M05UiState> = _uiState.asStateFlow()

    init {
        val initState = _uiState.value
        Log.i(
            TAG,
            "ENV pkg=${initState.packageName} ver=${initState.versionName} sdk=${initState.sdkInt} " +
                "pageSize=${initState.pageSizeBytes} abis=${initState.supportedAbis} legacySoCount=0",
        )
        viewModelScope.launch {
            repository.sessionStore.snapshot.collect { snap ->
                _uiState.update { it.copy(session = snap) }
            }
        }
        runStartupAnonymousProbe()
    }

    private fun runStartupAnonymousProbe() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingNetwork = true) }

            val configRes = repository.probeSessionConfig()
            recordResult(configRes)

            val hotRes = repository.probeHotSearch()
            recordResult(hotRes)

            val firstId = hotRes.featureReport?.discoveredIds?.firstOrNull()?.mid
            val finalRes = if (!firstId.isNullOrBlank()) {
                val bundleRes = repository.probeStatusBundle(firstId, ProbeChannel.MOBILE_WEB)
                recordResult(bundleRes)
                bundleRes
            } else {
                hotRes
            }

            _uiState.update { it.copy(isProbingNetwork = false, apiProbeResult = finalRes) }
        }
    }

    fun selectChannel(channel: ProbeChannel) {
        _uiState.update { it.copy(selectedChannel = channel) }
    }

    fun updateStatusId(value: String) {
        _uiState.update { it.copy(statusIdInput = value) }
    }

    fun updateTestPostContent(value: String) {
        _uiState.update { it.copy(testPostContent = value) }
    }

    fun selectDiscoveredId(item: DiscoveredStatusId) {
        val channel = _uiState.value.selectedChannel
        val chosenId = if (channel == ProbeChannel.WEB_AJAX && !item.mblogid.isNullOrBlank()) {
            item.mblogid!!
        } else {
            item.mid
        }
        _uiState.update { it.copy(statusIdInput = chosenId) }
    }

    fun openWebLogin() {
        _uiState.update { it.copy(showWebLogin = true) }
    }

    fun closeWebLogin() {
        _uiState.update { it.copy(showWebLogin = false) }
    }

    fun onWebViewCookiesCaptured(
        mWeiboCookie: String?,
        weiboComCookie: String?,
        closeOverlay: Boolean = true,
    ) {
        repository.sessionStore.importCookieHeader("https://m.weibo.cn", mWeiboCookie)
        repository.sessionStore.importCookieHeader("https://weibo.com", weiboComCookie)
        if (closeOverlay) {
            _uiState.update { it.copy(showWebLogin = false) }
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingNetwork = true) }
            val cfg = repository.probeSessionConfig()
            recordResult(cfg)
            val finalRes = if (repository.sessionStore.snapshot.value.loggedIn) {
                val groups = repository.probeAllGroups()
                recordResult(groups)
                groups
            } else {
                cfg
            }
            _uiState.update { it.copy(isProbingNetwork = false, apiProbeResult = finalRes) }
        }
    }

    fun clearSession() {
        repository.sessionStore.clear()
        runCatching { CookieManager.getInstance().removeAllCookies(null) }
        _uiState.update {
            it.copy(
                apiProbeResult = null,
                probeHistorySummary = emptyList(),
                cumulativeFeatures = CumulativeFeatureStatus(),
            )
        }
    }

    fun probeSessionConfig() = launchProbe { repository.probeSessionConfig() }

    fun probeHotSearch() = launchProbe { repository.probeHotSearch() }

    fun probeAllGroups() = launchProbe { repository.probeAllGroups() }

    fun probeFriendsTimeline() = launchProbe {
        repository.probeFriendsTimeline(_uiState.value.selectedChannel)
    }

    fun probeStatusBundle() = launchProbe {
        repository.probeStatusBundle(_uiState.value.statusIdInput, _uiState.value.selectedChannel)
    }

    fun probeEditHistory() = launchProbe {
        val id = _uiState.value.statusIdInput.trim()
        if (id.isBlank()) {
            ApiProbeResult(
                endpoint = "ajax/statuses/editHistory",
                channel = ProbeChannel.WEB_AJAX,
                requestUrl = "",
                httpCode = 0,
                succeeded = false,
                exceptionMessage = "请先填入或点选数字 MID（编辑历史接口需要数字 MID）",
            )
        } else {
            repository.probeEditHistory(id)
        }
    }

    fun probeLikeStatus() = launchProbe {
        val id = _uiState.value.statusIdInput.trim()
        if (id.isBlank()) {
            ApiProbeResult(
                endpoint = "like",
                channel = _uiState.value.selectedChannel,
                requestUrl = "",
                httpCode = 0,
                succeeded = false,
                exceptionMessage = "请先填入或点选微博 ID 再测试点赞",
            )
        } else {
            repository.probeLikeStatus(id, _uiState.value.selectedChannel)
        }
    }

    fun probeFavoriteStatus() = launchProbe {
        val id = _uiState.value.statusIdInput.trim()
        if (id.isBlank()) {
            ApiProbeResult(
                endpoint = "createFavorites",
                channel = ProbeChannel.WEB_AJAX,
                requestUrl = "",
                httpCode = 0,
                succeeded = false,
                exceptionMessage = "请先填入或点选微博 ID 再测试收藏",
            )
        } else {
            repository.probeFavoriteStatus(id)
        }
    }

    fun probePostSelfOnly() = launchProbe {
        repository.probePostSelfOnly(_uiState.value.testPostContent, _uiState.value.selectedChannel)
    }

    private fun launchProbe(block: suspend () -> ApiProbeResult) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingNetwork = true) }
            val res = block()
            recordResult(res)
            _uiState.update { it.copy(isProbingNetwork = false, apiProbeResult = res) }
        }
    }

    private fun recordResult(res: ApiProbeResult) {
        val rep = res.featureReport
        Log.i(
            TAG,
            "PROBE endpoint=${res.endpoint} ch=${res.channel.label} http=${res.httpCode} " +
                "ok=${res.succeeded} weiboOk=${res.weiboOk} reqLogin=${res.requiresLogin} " +
                "statuses=${rep?.statusCount ?: 0} comments=${rep?.commentCount ?: 0} " +
                "fields=${rep?.detectedFields.orEmpty()} err=${res.exceptionMessage ?: res.weiboErrorMsg}",
        )
        val summaryLine = buildString {
            append(if (res.succeeded) "✓ " else "✗ ")
            append(res.endpoint)
            append(" [HTTP ").append(res.httpCode)
            res.weiboOk?.let { append(" ok=").append(it) }
            append("]")
            if (rep != null && rep.detectedFields.isNotEmpty()) {
                append(" → ").append(rep.detectedFields.joinToString(", "))
            }
        }
        _uiState.update { state ->
            val mergedIds = if (rep != null && rep.discoveredIds.isNotEmpty()) {
                (rep.discoveredIds + state.discoveredIds).distinctBy { it.mid }.take(8)
            } else {
                state.discoveredIds
            }
            val nextStatusId = state.statusIdInput.ifBlank {
                mergedIds.firstOrNull()?.mid.orEmpty()
            }
            state.copy(
                discoveredIds = mergedIds,
                statusIdInput = nextStatusId,
                cumulativeFeatures = state.cumulativeFeatures.accumulate(rep),
                probeHistorySummary = (listOf(summaryLine) + state.probeHistorySummary).take(6),
            )
        }
    }

    companion object {
        private const val TAG = "FolioM05"
    }
}
