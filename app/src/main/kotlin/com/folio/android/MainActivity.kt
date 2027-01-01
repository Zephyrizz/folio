package com.folio.android

import android.Manifest
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.folio.core.database.AccentPreset
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.FolioConfigBackup
import com.folio.core.database.FolioUserPreferences
import com.folio.core.database.ThemeMode
import com.folio.core.database.TimeFormatMode
import com.folio.core.network.AppUpdateCheckResult
import com.folio.core.network.AppUpdateInfo
import com.folio.core.network.NetworkResult
import com.folio.core.network.FolioDeepLink
import com.folio.core.network.WeiboDeepLinkParser
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.network.WeiboStatus
import com.folio.core.network.WeiboUser
import com.folio.core.ui.DisplayModeCandidate
import com.folio.core.ui.FolioAccentStyle
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioMotion
import com.folio.core.ui.FolioPageStyle
import com.folio.core.ui.FolioPredictiveLayer
import com.folio.core.ui.FolioPredictiveStack
import com.folio.core.ui.FolioReadingStyle
import com.folio.core.ui.FolioTheme
import com.folio.core.ui.LocalMediaTransitionRegistry
import com.folio.core.ui.LocalPageIsForeground
import com.folio.core.ui.MediaTransitionRegistry
import com.folio.core.ui.folioPageBackdrop
import com.folio.core.ui.isDirectImageUrl
import com.folio.core.ui.mediaTransitionKey
import com.folio.core.ui.selectBestRefreshRateMode
import com.folio.feature.auth.AuthGlobalDialogs
import com.folio.feature.auth.WebLoginMode
import com.folio.feature.auth.WeiboWebLoginScreen
import com.folio.feature.composer.ComposerEventBus
import com.folio.feature.composer.ComposerGlobalEvent
import com.folio.feature.composer.ComposerLaunchRequest
import com.folio.feature.composer.ComposerLogic
import com.folio.feature.composer.ComposerMediaItem
import com.folio.feature.composer.ComposerMediaStorage
import com.folio.feature.composer.ComposerScreen
import com.folio.feature.composer.ComposerType
import com.folio.feature.composer.ComposerViewModel
import com.folio.feature.composer.ComposerViewModelFactory
import com.folio.feature.composer.DraftBoxScreen
import com.folio.feature.discovery.browser.InAppBrowserScreen
import com.folio.feature.discovery.notifications.UnreadPollingScheduler
import com.folio.feature.discovery.profile.FavoritesScreen
import com.folio.feature.discovery.profile.UserProfileScreen
import com.folio.feature.discovery.profile.UserProfileViewModel
import com.folio.feature.discovery.profile.UserProfileViewModelFactory
import com.folio.feature.discovery.scanner.QrScannerScreen
import com.folio.feature.discovery.search.SearchDiscoveryScreen
import com.folio.feature.discovery.search.SearchDiscoveryViewModel
import com.folio.feature.discovery.search.SearchDiscoveryViewModelFactory
import com.folio.feature.discovery.supertopic.SuperTopicDetailScreen
import com.folio.feature.discovery.supertopic.SuperTopicDetailViewModel
import com.folio.feature.discovery.supertopic.SuperTopicDetailViewModelFactory
import com.folio.feature.discovery.supertopic.SuperTopicListScreen
import com.folio.feature.discovery.supertopic.SuperTopicListViewModel
import com.folio.feature.discovery.supertopic.SuperTopicListViewModelFactory
import com.folio.feature.media.MediaGalleryOverlay
import com.folio.feature.media.VideoAudioDiagnostics
import com.folio.feature.media.VideoPlayerOverlay
import com.folio.feature.settings.CacheStorageManager
import com.folio.feature.settings.DiagnosticsHubScreen
import com.folio.feature.settings.ImportBackupPassphraseDialog
import com.folio.feature.settings.SettingsScreen
import com.folio.feature.timeline.FollowGroupManagerScreen
import com.folio.feature.timeline.HomeScreen
import com.folio.feature.timeline.HomeTab
import com.folio.feature.timeline.TimelineViewModel
import com.folio.feature.timeline.TimelineViewModelFactory
import com.folio.feature.timeline.chat.DirectMessageChatScreen
import com.folio.feature.timeline.chat.DirectMessageChatViewModel
import com.folio.feature.timeline.chat.DirectMessageChatViewModelFactory
import com.folio.feature.timeline.chat.StrangerInboxScreen
import com.folio.feature.timeline.detail.LongArticleReaderScreen
import com.folio.feature.timeline.detail.StatusDetailScreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ComposerLaunchSession(
    val id: Long,
    val request: ComposerLaunchRequest,
)

private sealed class DiscoveryOverlayRoute(open val id: Long) {
    data class Search(override val id: Long, val initialQuery: String) : DiscoveryOverlayRoute(id)
    data class UserProfile(
        override val id: Long,
        val uid: String?,
        val screenName: String?,
        val seedUser: WeiboUser?,
    ) : DiscoveryOverlayRoute(id)
    data class Favorites(override val id: Long) : DiscoveryOverlayRoute(id)
    data class SuperTopicList(override val id: Long) : DiscoveryOverlayRoute(id)
    data class SuperTopicDetail(
        override val id: Long,
        val containerId: String,
        val title: String,
    ) : DiscoveryOverlayRoute(id)
    data class QrScanner(override val id: Long) : DiscoveryOverlayRoute(id)
    data class InAppBrowser(override val id: Long, val url: String) : DiscoveryOverlayRoute(id)
    data class OverlayStatusDetail(
        override val id: Long,
        val status: WeiboStatus,
        val openEditHistory: Boolean = false,
        val anchorCommentId: String? = null,
    ) : DiscoveryOverlayRoute(id)
    data class StrangerInbox(override val id: Long) : DiscoveryOverlayRoute(id)
    data class DirectMessageChat(
        override val id: Long,
        val peerUid: String,
        val peerUser: WeiboUser,
        val isStranger: Boolean = false,
    ) : DiscoveryOverlayRoute(id)
}

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: FolioAppContainer
    private val pendingShareRequest = MutableStateFlow<ComposerLaunchRequest?>(null)
    private val openDraftsSignal = MutableStateFlow(false)
    private val openTabSignal = MutableStateFlow<Int?>(null)
    private val pendingDeepLinkUri = MutableStateFlow<String?>(null)

    private val pipActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_PIP_TOGGLE_PLAY) {
                appContainer.videoPipBridge.emitPipTogglePlayPause()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestHighRefreshRate()

        appContainer = (application as FolioApplication).container
        handleIncomingIntent(intent)

        ContextCompat.registerReceiver(
            this,
            pipActionReceiver,
            IntentFilter(ACTION_PIP_TOGGLE_PLAY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        appContainer.videoPipBridge.onRequestEnterPip = { w, h ->
            enterPipMode(w, h)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            lifecycleScope.launch {
                combine(
                    appContainer.videoPipBridge.isVideoActive,
                    appContainer.videoPipBridge.isVideoPlaying,
                ) { active, playing -> active to playing }
                    .collect { (active, playing) ->
                        runCatching {
                            setPictureInPictureParams(
                                buildPipParams(
                                    aspectWidth = 16,
                                    aspectHeight = 9,
                                    isPlaying = playing,
                                    autoEnter = active,
                                ),
                            )
                        }
                    }
            }
        }

        setContent {
            val prefs by appContainer.preferencesRepository.preferences.collectAsStateWithLifecycle(
                initialValue = FolioUserPreferences(),
            )
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (prefs.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
            }

            val timelineViewModel: TimelineViewModel = viewModel(
                factory = TimelineViewModelFactory(
                    accountRepository = appContainer.accountRepository,
                    timelineRepository = appContainer.timelineRepository,
                    preferencesRepository = appContainer.preferencesRepository,
                    blacklistDao = appContainer.database.blacklistDao(),
                    draftDao = appContainer.database.draftDao(),
                    statusHistoryDao = appContainer.database.statusHistoryDao(),
                    userHistoryDao = appContainer.database.userHistoryDao(),
                    networkClient = appContainer.networkClient,
                    connectivityMonitor = appContainer.connectivityMonitor,
                ),
            )
            val timelineState by timelineViewModel.uiState.collectAsStateWithLifecycle()
            val isInPipMode by appContainer.videoPipBridge.isInPipMode.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()
            @Suppress("DEPRECATION")
            val clipboardManager = LocalClipboardManager.current

            val notifPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { /* optional notification permission */ }
            val lifecycleOwner = LocalLifecycleOwner.current
            var promptedNotifPermission by rememberSaveable { mutableStateOf(false) }

            LaunchedEffect(lifecycleOwner, timelineViewModel) {
                lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    timelineViewModel.refreshUnreadCountsIfStale(minIntervalMs = 15_000L)
                    while (true) {
                        delay(60_000L)
                        timelineViewModel.refreshUnreadCountsIfStale(minIntervalMs = 55_000L)
                    }
                }
            }

            LaunchedEffect(prefs.unreadPollingEnabled, timelineState.activeAccount?.uid) {
                if (
                    prefs.unreadPollingEnabled &&
                    timelineState.activeAccount != null &&
                    !promptedNotifPermission &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    promptedNotifPermission = true
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            var showDiagnosticsHub by remember { mutableStateOf(false) }
            var showM05Diagnostics by remember { mutableStateOf(false) }
            var showSettings by remember { mutableStateOf(false) }
            var showGroupManager by remember { mutableStateOf(false) }
            var showDraftBox by remember { mutableStateOf(false) }
            var pendingBackupExportContent by remember { mutableStateOf<String?>(null) }
            var pendingBackupImportText by remember { mutableStateOf<String?>(null) }
            var availableUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
            var isCheckingUpdate by remember { mutableStateOf(false) }
            var updateStatusText by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                delay(2500L)
                val currentPrefs = appContainer.preferencesRepository.preferences.first()
                val now = System.currentTimeMillis()
                val checkIntervalMs = 24L * 60L * 60L * 1000L
                if (currentPrefs.autoCheckUpdatesEnabled &&
                    now - currentPrefs.lastUpdateCheckAtMillis >= checkIntervalMs
                ) {
                    when (val result = appContainer.updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)) {
                        is AppUpdateCheckResult.UpdateAvailable -> {
                            appContainer.preferencesRepository.setLastUpdateCheckAtMillis(now)
                            availableUpdate = result.info
                            updateStatusText = "发现新版本 ${result.info.latestVersion}"
                        }
                        is AppUpdateCheckResult.UpToDate -> {
                            appContainer.preferencesRepository.setLastUpdateCheckAtMillis(now)
                        }
                        is AppUpdateCheckResult.Failed -> {
                            // Keep silent on background startup check failures.
                        }
                    }
                }
            }

            val exportBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
            ) { uri ->
                val content = pendingBackupExportContent
                pendingBackupExportContent = null
                if (uri != null && content != null) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                contentResolver.openOutputStream(uri)?.use { out ->
                                    out.write(content.toByteArray(Charsets.UTF_8))
                                } ?: error("无法打开目标文件")
                            }
                        }
                        saved.onSuccess {
                            timelineViewModel.notifyMessage("加密配置已导出")
                        }.onFailure { err ->
                            timelineViewModel.notifyMessage("导出失败：${err.message ?: "写入异常"}")
                        }
                    }
                }
            }

            val importBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) {
                    scope.launch {
                        val loaded = withContext(Dispatchers.IO) {
                            runCatching {
                                contentResolver.openInputStream(uri)?.use { input ->
                                    input.readBytes().toString(Charsets.UTF_8)
                                } ?: error("无法读取所选文件")
                            }
                        }
                        loaded.onSuccess { raw ->
                            pendingBackupImportText = raw
                        }.onFailure { err ->
                            timelineViewModel.notifyMessage("读取失败：${err.message ?: "文件异常"}")
                        }
                    }
                }
            }
            var composerSessionSeq by remember { mutableLongStateOf(0L) }
            var activeComposerSession by remember { mutableStateOf<ComposerLaunchSession?>(null) }
            var overlaySeq by remember { mutableLongStateOf(0L) }
            var overlayStack by remember { mutableStateOf<List<DiscoveryOverlayRoute>>(emptyList()) }

            fun nextOverlayId(): Long {
                overlaySeq += 1L
                return overlaySeq
            }

            fun pushOverlay(route: DiscoveryOverlayRoute) {
                overlayStack = overlayStack + route
            }

            fun popOverlay() {
                if (overlayStack.isNotEmpty()) {
                    overlayStack = overlayStack.dropLast(1)
                }
            }

            fun openUrlSmart(rawUrl: String) {
                val safeImageUrl = WeiboDeepLinkParser.ensureHttpsIfSupported(rawUrl)
                if (safeImageUrl != null && isDirectImageUrl(safeImageUrl)) {
                    val media = WeiboMediaItem(
                        id = "direct_${safeImageUrl.hashCode()}",
                        type = if (safeImageUrl.contains(".gif", ignoreCase = true)) WeiboMediaType.GIF else WeiboMediaType.IMAGE,
                        thumbnailUrl = safeImageUrl,
                        largeUrl = safeImageUrl,
                        originalUrl = safeImageUrl,
                    )
                    timelineViewModel.openMedia(listOf(media), 0)
                    return
                }
                when (val parsed = WeiboDeepLinkParser.parse(rawUrl)) {
                    is FolioDeepLink.Status -> {
                        scope.launch {
                            when (val res = appContainer.networkClient.fetchStatusDetail(parsed.idOrMblogId)) {
                                is NetworkResult.Success -> pushOverlay(
                                    DiscoveryOverlayRoute.OverlayStatusDetail(
                                        id = nextOverlayId(),
                                        status = res.data,
                                        anchorCommentId = parsed.anchorCommentId,
                                    ),
                                )
                                is NetworkResult.Failure -> {
                                    val fallback = WeiboDeepLinkParser.ensureHttpsIfSupported(rawUrl)
                                    if (fallback != null) {
                                        if (prefs.openLinksInExternalBrowser) {
                                            val opened = runCatching {
                                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallback)))
                                            }.isSuccess
                                            if (!opened) {
                                                pushOverlay(DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), fallback))
                                            }
                                        } else {
                                            pushOverlay(DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), fallback))
                                        }
                                    } else {
                                        timelineViewModel.notifyMessage(res.error.message)
                                    }
                                }
                            }
                        }
                    }
                    is FolioDeepLink.Profile -> pushOverlay(
                        DiscoveryOverlayRoute.UserProfile(
                            id = nextOverlayId(),
                            uid = parsed.uid,
                            screenName = parsed.screenName,
                            seedUser = null,
                        ),
                    )
                    is FolioDeepLink.SuperTopic -> pushOverlay(
                        DiscoveryOverlayRoute.SuperTopicDetail(
                            id = nextOverlayId(),
                            containerId = parsed.containerId,
                            title = parsed.title,
                        ),
                    )
                    is FolioDeepLink.Search -> pushOverlay(
                        DiscoveryOverlayRoute.Search(
                            id = nextOverlayId(),
                            initialQuery = parsed.keyword,
                        ),
                    )
                    FolioDeepLink.MessageTab -> {
                        overlayStack = emptyList()
                        timelineViewModel.selectTabIndex(HomeTab.MESSAGE.index)
                    }
                    is FolioDeepLink.WebLoginQrConfirm -> pushOverlay(
                        DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), parsed.url),
                    )
                    is FolioDeepLink.InAppBrowser -> {
                        if (prefs.openLinksInExternalBrowser) {
                            val opened = runCatching {
                                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(parsed.url)))
                            }.isSuccess
                            if (!opened) {
                                pushOverlay(DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), parsed.url))
                            }
                        } else {
                            pushOverlay(DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), parsed.url))
                        }
                    }
                    is FolioDeepLink.Unsupported -> timelineViewModel.notifyMessage("暂不支持该链接格式")
                }
            }

            fun launchComposer(request: ComposerLaunchRequest) {
                composerSessionSeq += 1L
                activeComposerSession = ComposerLaunchSession(id = composerSessionSeq, request = request)
            }

            val incomingShare by pendingShareRequest.collectAsStateWithLifecycle()
            LaunchedEffect(incomingShare) {
                incomingShare?.let { req ->
                    pendingShareRequest.value = null
                    launchComposer(req)
                }
            }

            val incomingOpenDrafts by openDraftsSignal.collectAsStateWithLifecycle()
            LaunchedEffect(incomingOpenDrafts) {
                if (incomingOpenDrafts) {
                    openDraftsSignal.value = false
                    showDraftBox = true
                }
            }

            val incomingOpenTab by openTabSignal.collectAsStateWithLifecycle()
            LaunchedEffect(incomingOpenTab) {
                incomingOpenTab?.let { tabIdx ->
                    openTabSignal.value = null
                    overlayStack = emptyList()
                    timelineViewModel.selectTabIndex(tabIdx)
                }
            }

            val incomingDeepLink by pendingDeepLinkUri.collectAsStateWithLifecycle()
            LaunchedEffect(incomingDeepLink) {
                incomingDeepLink?.let { raw ->
                    pendingDeepLinkUri.value = null
                    openUrlSmart(raw)
                }
            }

            LaunchedEffect(Unit) {
                ComposerEventBus.events.collect { event ->
                    when (event) {
                        is ComposerGlobalEvent.PublishSucceeded -> {
                            timelineViewModel.notifyMessage(event.message)
                            if (event.composerType == ComposerType.ORIGINAL || event.composerType == ComposerType.REPOST) {
                                timelineViewModel.refreshTab(HomeTab.WEIBO)
                            }
                        }
                        is ComposerGlobalEvent.PublishFailed -> {
                            timelineViewModel.notifyMessage("发送失败：${event.message}")
                        }
                    }
                }
            }

            val isOnWifi by appContainer.connectivityMonitor.isOnWifi.collectAsStateWithLifecycle()
            val effectiveImageTier = prefs.galleryImageQuality.resolveTier(isOnWifi)
            val preferHighVideoQuality = prefs.videoQualityPreference.preferHighQuality(isOnWifi)
            val accentStyle = when (prefs.accentPreset) {
                AccentPreset.CLASSIC_GALLERY -> FolioAccentStyle.CLASSIC_GALLERY
                AccentPreset.APPLE_BLUE -> FolioAccentStyle.APPLE_BLUE
                AccentPreset.BRAUN_ORANGE -> FolioAccentStyle.BRAUN_ORANGE
                AccentPreset.FOREST_GREEN -> FolioAccentStyle.FOREST_GREEN
                AccentPreset.GRAPHITE -> FolioAccentStyle.GRAPHITE
            }
            val readingStyle = FolioReadingStyle(
                statusFontSizeSp = prefs.statusFontSizeSp,
                lineHeightMultiplier = prefs.lineSpacingMode.multiplier,
                exactTimeFormat = prefs.timeFormatMode == TimeFormatMode.EXACT,
                avatarCornerPercent = prefs.avatarShapeMode.cornerPercent,
                gridImageCornerDp = prefs.imageCornerMode.gridDp.dp,
                singleImageCornerDp = prefs.imageCornerMode.singleDp.dp,
                showStatusDividers = prefs.showStatusDividers,
                imageQualityTier = effectiveImageTier,
                longPressLikeEnabled = prefs.longPressLikeEnabled,
                showAuthorBadgeInComments = prefs.showAuthorBadgeInComments,
                showMediaInfoBadges = prefs.showMediaInfoBadges,
            )

            FolioTheme(
                darkTheme = darkTheme,
                dynamicColor = prefs.dynamicColorEnabled,
                accentStyle = accentStyle,
                statusFontSizeSp = prefs.statusFontSizeSp,
                readingStyle = readingStyle,
                hapticsEnabled = prefs.hapticsEnabled,
                predictiveBackEnabled = prefs.predictiveBackEnabled,
                onShowHint = timelineViewModel::notifyMessage,
            ) {
                val mediaTransitionRegistry = remember { MediaTransitionRegistry() }
                CompositionLocalProvider(LocalMediaTransitionRegistry provides mediaTransitionRegistry) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    if (isInPipMode && timelineState.activeVideoItem != null) {
                        val video = timelineState.activeVideoItem!!
                        VideoPlayerOverlay(
                            videoUrl = video.videoUrl.orEmpty(),
                            videoQualities = video.videoQualities,
                            videoSubtitles = video.videoSubtitles,
                            videoKey = mediaTransitionKey(video.id, video.thumbnailUrl),
                            posterUrl = video.thumbnailUrl.ifBlank { video.largeUrl },
                            initialAspectRatio = if (video.width > 0 && video.height > 0) {
                                video.width.toFloat() / video.height.toFloat()
                            } else {
                                0f
                            },
                            title = timelineState.activeVideoTitle,
                            skipOpenTransition = timelineState.activeVideoSkipOpenTransition,
                            preferHighQuality = preferHighVideoQuality,
                            okHttpClient = appContainer.networkClient.imageOkHttpClient,
                            videoPipBridge = appContainer.videoPipBridge,
                            onDismiss = timelineViewModel::closeVideo,
                        )
                    } else {
                        val overlayRootDepthState = remember { mutableFloatStateOf(0f) }
                        val overlayRootStyleState = remember { mutableStateOf(FolioPageStyle.PUSH) }
                        val groupManagerDepthState = remember { mutableFloatStateOf(0f) }
                        val settingsDepthState = remember { mutableFloatStateOf(0f) }
                        val diagnosticsCoverDepthState = remember { mutableFloatStateOf(0f) }
                        val m05CoverDepthState = remember { mutableFloatStateOf(0f) }
                        val draftBoxDepthState = remember { mutableFloatStateOf(0f) }
                        val composerDepthState = remember { mutableFloatStateOf(0f) }
                        val articleDepthState = remember { mutableFloatStateOf(0f) }

                        fun computeHomeBackdropStyle(): FolioPageStyle {
                            val overlayStyle = overlayRootStyleState.value
                            val overlayDepth = overlayRootDepthState.floatValue
                            val maxPushDepth = maxOf(
                                if (overlayStyle == FolioPageStyle.PUSH) overlayDepth else 0f,
                                groupManagerDepthState.floatValue,
                                settingsDepthState.floatValue,
                                draftBoxDepthState.floatValue,
                                articleDepthState.floatValue,
                            )
                            val maxModalDepth = maxOf(
                                if (overlayStyle == FolioPageStyle.MODAL) overlayDepth else 0f,
                                composerDepthState.floatValue,
                            )
                            return if (maxModalDepth > maxPushDepth && maxPushDepth < 0.01f) {
                                FolioPageStyle.MODAL
                            } else {
                                FolioPageStyle.PUSH
                            }
                        }

                        fun computeHomeBackdropDepth(): Float {
                            val overlayStyle = overlayRootStyleState.value
                            val overlayDepth = overlayRootDepthState.floatValue
                            val maxPushDepth = maxOf(
                                if (overlayStyle == FolioPageStyle.PUSH) overlayDepth else 0f,
                                groupManagerDepthState.floatValue,
                                settingsDepthState.floatValue,
                                draftBoxDepthState.floatValue,
                                articleDepthState.floatValue,
                            )
                            val maxModalDepth = maxOf(
                                if (overlayStyle == FolioPageStyle.MODAL) overlayDepth else 0f,
                                composerDepthState.floatValue,
                            )
                            return if (maxModalDepth > maxPushDepth && maxPushDepth < 0.01f) {
                                maxModalDepth
                            } else {
                                maxPushDepth
                            }
                        }

                        val isHomeRootForeground by remember {
                            derivedStateOf {
                                overlayStack.isEmpty() &&
                                    overlayRootDepthState.floatValue < 0.005f &&
                                    !showGroupManager &&
                                    groupManagerDepthState.floatValue < 0.005f &&
                                    !showSettings &&
                                    settingsDepthState.floatValue < 0.005f &&
                                    !showDiagnosticsHub &&
                                    !showM05Diagnostics &&
                                    !showDraftBox &&
                                    draftBoxDepthState.floatValue < 0.005f &&
                                    activeComposerSession == null &&
                                    composerDepthState.floatValue < 0.005f &&
                                    articleDepthState.floatValue < 0.005f
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .folioPageBackdrop(
                                    styleProvider = ::computeHomeBackdropStyle,
                                    coverDepthProvider = ::computeHomeBackdropDepth,
                                ),
                        ) {
                        CompositionLocalProvider(LocalPageIsForeground provides isHomeRootForeground) {
                        HomeScreen(
                            viewModel = timelineViewModel,
                            videoPipBridge = appContainer.videoPipBridge,
                            imageOkHttpClient = appContainer.networkClient.imageOkHttpClient,
                            onOpenSettings = { showSettings = true },
                            onOpenGroupManager = { showGroupManager = true },
                            onOpenComposer = { launchComposer(ComposerLaunchRequest(type = ComposerType.ORIGINAL)) },
                            onOpenDraftBox = { showDraftBox = true },
                            onOpenRepostComposer = { status, draftText ->
                                launchComposer(
                                    ComposerLaunchRequest(
                                        type = ComposerType.REPOST,
                                        initialText = draftText,
                                        targetMid = status.mid,
                                        targetAuthorName = status.user.screenName,
                                        targetSnippet = status.textPlain,
                                    ),
                                )
                            },
                            onOpenCommentComposer = { status, replyTo, draftText ->
                                launchComposer(
                                    ComposerLaunchRequest(
                                        type = if (replyTo != null) ComposerType.REPLY_COMMENT else ComposerType.COMMENT,
                                        initialText = draftText,
                                        targetMid = status.mid,
                                        targetCommentId = replyTo?.id,
                                        targetAuthorName = replyTo?.user?.screenName ?: status.user.screenName,
                                        targetSnippet = replyTo?.textPlain ?: status.textPlain,
                                    ),
                                )
                            },
                            onOpenUserProfile = { uid, screenName, seedUser ->
                                pushOverlay(
                                    DiscoveryOverlayRoute.UserProfile(
                                        id = nextOverlayId(),
                                        uid = uid,
                                        screenName = screenName,
                                        seedUser = seedUser,
                                    ),
                                )
                            },
                            onOpenSearch = { initialQuery ->
                                pushOverlay(
                                    DiscoveryOverlayRoute.Search(
                                        id = nextOverlayId(),
                                        initialQuery = initialQuery,
                                    ),
                                )
                            },
                            onOpenFavorites = {
                                pushOverlay(DiscoveryOverlayRoute.Favorites(nextOverlayId()))
                            },
                            onOpenSuperTopicList = {
                                pushOverlay(DiscoveryOverlayRoute.SuperTopicList(nextOverlayId()))
                            },
                            onOpenSuperTopic = { cid, title ->
                                pushOverlay(
                                    DiscoveryOverlayRoute.SuperTopicDetail(
                                        id = nextOverlayId(),
                                        containerId = cid,
                                        title = title,
                                    ),
                                )
                            },
                            onOpenQrScanner = {
                                pushOverlay(DiscoveryOverlayRoute.QrScanner(nextOverlayId()))
                            },
                            onOpenLink = { url -> openUrlSmart(url) },
                            onOpenDirectMessage = { peerUser, isStranger ->
                                pushOverlay(
                                    DiscoveryOverlayRoute.DirectMessageChat(
                                        id = nextOverlayId(),
                                        peerUid = peerUser.uid,
                                        peerUser = peerUser,
                                        isStranger = isStranger,
                                    ),
                                )
                            },
                            onOpenStrangerInbox = {
                                pushOverlay(DiscoveryOverlayRoute.StrangerInbox(nextOverlayId()))
                            },
                            onOpenWebChat = {
                                pushOverlay(DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), "https://api.weibo.com/chat"))
                            },
                            onToggleUnreadPolling = { enabled, intervalMinutes ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                UnreadPollingScheduler.syncSchedule(
                                    context = applicationContext,
                                    enabled = enabled,
                                    intervalMinutes = intervalMinutes,
                                )
                            },
                            renderFullscreenMediaOverlays = false,
                            onMoveTaskToBack = { moveTaskToBack(true) },
                            onExitApp = { finish() },
                        )
                        }
                        }

                        FolioPredictiveLayer(
                            visible = showGroupManager,
                            style = FolioPageStyle.PUSH,
                            backEnabled = overlayStack.isEmpty() &&
                                !showSettings &&
                                !showDiagnosticsHub &&
                                !showM05Diagnostics &&
                                !showDraftBox &&
                                !timelineState.showAccountManager &&
                                timelineState.webLoginMode == null &&
                                activeComposerSession == null,
                            onDismiss = {
                                timelineViewModel.closeGroupMemberDetail()
                                showGroupManager = false
                            },
                            onCoverDepthChange = { groupManagerDepthState.floatValue = it },
                        ) {
                            FollowGroupManagerScreen(
                                viewModel = timelineViewModel,
                                onBack = {
                                    timelineViewModel.closeGroupMemberDetail()
                                    showGroupManager = false
                                },
                                onOpenUserProfile = { uid, screenName, seedUser ->
                                    pushOverlay(
                                        DiscoveryOverlayRoute.UserProfile(
                                            id = nextOverlayId(),
                                            uid = uid,
                                            screenName = screenName,
                                            seedUser = seedUser,
                                        ),
                                    )
                                },
                            )
                        }

                        FolioPredictiveStack(
                            items = overlayStack,
                            itemKey = { it.id },
                            styleOf = { route ->
                                if (route is DiscoveryOverlayRoute.QrScanner) {
                                    FolioPageStyle.MODAL
                                } else {
                                    FolioPageStyle.PUSH
                                }
                            },
                            backEnabled = !showSettings &&
                                !showDiagnosticsHub &&
                                !showM05Diagnostics &&
                                !showDraftBox &&
                                timelineState.activeVideoItem == null &&
                                timelineState.galleryItems.isEmpty() &&
                                timelineState.activeArticleUrl == null &&
                                activeComposerSession == null,
                            onPop = ::popOverlay,
                            onRootCoverChange = { depth, style ->
                                overlayRootDepthState.floatValue = depth
                                overlayRootStyleState.value = style
                            },
                        ) { route ->
                            Surface(
                                modifier = Modifier.fillMaxSize(),
                                color = FolioDesign.tokens.canvas,
                            ) {
                                when (route) {
                                    is DiscoveryOverlayRoute.Search -> {
                                        val searchVm: SearchDiscoveryViewModel = viewModel(
                                            key = "search_${route.id}",
                                            factory = SearchDiscoveryViewModelFactory(
                                                initialQuery = route.initialQuery,
                                                networkClient = appContainer.networkClient,
                                                preferencesRepository = appContainer.preferencesRepository,
                                                blacklistDao = appContainer.database.blacklistDao(),
                                            ),
                                        )
                                        SearchDiscoveryScreen(
                                            viewModel = searchVm,
                                            showFastRepost = prefs.showFastRepost,
                                            onBack = ::popOverlay,
                                            onOpenStatusDetail = { st, openEditHistory ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.OverlayStatusDetail(
                                                        id = nextOverlayId(),
                                                        status = st,
                                                        openEditHistory = openEditHistory,
                                                    ),
                                                )
                                            },
                                            onOpenMedia = { items, idx, title ->
                                                timelineViewModel.openMedia(items, idx, title)
                                            },
                                            onOpenArticle = timelineViewModel::openArticle,
                                            onOpenRepostComposer = { st, draft ->
                                                launchComposer(
                                                    ComposerLaunchRequest(
                                                        type = ComposerType.REPOST,
                                                        initialText = draft,
                                                        targetMid = st.mid,
                                                        targetAuthorName = st.user.screenName,
                                                        targetSnippet = st.textPlain,
                                                    ),
                                                )
                                            },
                                            onOpenUserProfile = { uid, nick, seed ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.UserProfile(
                                                        id = nextOverlayId(),
                                                        uid = uid,
                                                        screenName = nick,
                                                        seedUser = seed,
                                                    ),
                                                )
                                            },
                                            onOpenSuperTopic = { cid, title ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.SuperTopicDetail(
                                                        id = nextOverlayId(),
                                                        containerId = cid,
                                                        title = title,
                                                    ),
                                                )
                                            },
                                            onOpenLink = { url -> openUrlSmart(url) },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.UserProfile -> {
                                        val profileVm: UserProfileViewModel = viewModel(
                                            key = "profile_${route.id}",
                                            factory = UserProfileViewModelFactory(
                                                initialUid = route.uid,
                                                initialScreenName = route.screenName,
                                                seedUser = route.seedUser,
                                                currentAccountUid = timelineState.activeAccount?.uid,
                                                recordUserHistory = prefs.recordBrowseHistory,
                                                networkClient = appContainer.networkClient,
                                                blacklistDao = appContainer.database.blacklistDao(),
                                                timelineGroupDao = appContainer.database.timelineGroupDao(),
                                                userHistoryDao = appContainer.database.userHistoryDao(),
                                            ),
                                        )
                                        UserProfileScreen(
                                            viewModel = profileVm,
                                            okHttpClient = appContainer.networkClient.imageOkHttpClient,
                                            showFastRepost = prefs.showFastRepost,
                                            onBack = ::popOverlay,
                                            onOpenStatusDetail = { st, openEditHistory ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.OverlayStatusDetail(
                                                        id = nextOverlayId(),
                                                        status = st,
                                                        openEditHistory = openEditHistory,
                                                    ),
                                                )
                                            },
                                            onOpenMedia = { items, idx, title ->
                                                timelineViewModel.openMedia(items, idx, title)
                                            },
                                            onOpenArticle = timelineViewModel::openArticle,
                                            onOpenRepostComposer = { st, draft ->
                                                launchComposer(
                                                    ComposerLaunchRequest(
                                                        type = ComposerType.REPOST,
                                                        initialText = draft,
                                                        targetMid = st.mid,
                                                        targetAuthorName = st.user.screenName,
                                                        targetSnippet = st.textPlain,
                                                    ),
                                                )
                                            },
                                            onOpenUserProfile = { uid, nick, seed ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.UserProfile(
                                                        id = nextOverlayId(),
                                                        uid = uid,
                                                        screenName = nick,
                                                        seedUser = seed,
                                                    ),
                                                )
                                            },
                                            onOpenDirectMessage = { peerUser ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.DirectMessageChat(
                                                        id = nextOverlayId(),
                                                        peerUid = peerUser.uid,
                                                        peerUser = peerUser,
                                                        isStranger = false,
                                                    ),
                                                )
                                            },
                                            onOpenSearch = { q ->
                                                pushOverlay(DiscoveryOverlayRoute.Search(nextOverlayId(), q))
                                            },
                                            onOpenLink = { url -> openUrlSmart(url) },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.Favorites -> {
                                        FavoritesScreen(
                                            networkClient = appContainer.networkClient,
                                            blacklistDao = appContainer.database.blacklistDao(),
                                            showFastRepost = prefs.showFastRepost,
                                            onBack = ::popOverlay,
                                            onOpenStatusDetail = { st, openEditHistory ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.OverlayStatusDetail(
                                                        id = nextOverlayId(),
                                                        status = st,
                                                        openEditHistory = openEditHistory,
                                                    ),
                                                )
                                            },
                                            onOpenMedia = { items, idx, title ->
                                                timelineViewModel.openMedia(items, idx, title)
                                            },
                                            onOpenArticle = timelineViewModel::openArticle,
                                            onOpenRepostComposer = { st, draft ->
                                                launchComposer(
                                                    ComposerLaunchRequest(
                                                        type = ComposerType.REPOST,
                                                        initialText = draft,
                                                        targetMid = st.mid,
                                                        targetAuthorName = st.user.screenName,
                                                        targetSnippet = st.textPlain,
                                                    ),
                                                )
                                            },
                                            onOpenUserProfile = { uid, nick, seed ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.UserProfile(
                                                        id = nextOverlayId(),
                                                        uid = uid,
                                                        screenName = nick,
                                                        seedUser = seed,
                                                    ),
                                                )
                                            },
                                            onOpenSearch = { q ->
                                                pushOverlay(DiscoveryOverlayRoute.Search(nextOverlayId(), q))
                                            },
                                            onOpenLink = { url -> openUrlSmart(url) },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.SuperTopicList -> {
                                        val topicListVm: SuperTopicListViewModel = viewModel(
                                            key = "topic_list_${route.id}",
                                            factory = SuperTopicListViewModelFactory(appContainer.networkClient),
                                        )
                                        SuperTopicListScreen(
                                            viewModel = topicListVm,
                                            onBack = ::popOverlay,
                                            onOpenSuperTopic = { cid, title ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.SuperTopicDetail(
                                                        id = nextOverlayId(),
                                                        containerId = cid,
                                                        title = title,
                                                    ),
                                                )
                                            },
                                            onOpenSearch = { q ->
                                                pushOverlay(DiscoveryOverlayRoute.Search(nextOverlayId(), q))
                                            },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.SuperTopicDetail -> {
                                        val topicDetailVm: SuperTopicDetailViewModel = viewModel(
                                            key = "topic_detail_${route.id}",
                                            factory = SuperTopicDetailViewModelFactory(
                                                containerId = route.containerId,
                                                initialTitle = route.title,
                                                networkClient = appContainer.networkClient,
                                                blacklistDao = appContainer.database.blacklistDao(),
                                            ),
                                        )
                                        SuperTopicDetailScreen(
                                            viewModel = topicDetailVm,
                                            okHttpClient = appContainer.networkClient.imageOkHttpClient,
                                            showFastRepost = prefs.showFastRepost,
                                            onBack = ::popOverlay,
                                            onOpenComposerForTopic = { prefix ->
                                                launchComposer(
                                                    ComposerLaunchRequest(
                                                        type = ComposerType.ORIGINAL,
                                                        initialText = prefix,
                                                    ),
                                                )
                                            },
                                            onOpenStatusDetail = { st, openEditHistory ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.OverlayStatusDetail(
                                                        id = nextOverlayId(),
                                                        status = st,
                                                        openEditHistory = openEditHistory,
                                                    ),
                                                )
                                            },
                                            onOpenMedia = { items, idx, title ->
                                                timelineViewModel.openMedia(items, idx, title)
                                            },
                                            onOpenArticle = timelineViewModel::openArticle,
                                            onOpenRepostComposer = { st, draft ->
                                                launchComposer(
                                                    ComposerLaunchRequest(
                                                        type = ComposerType.REPOST,
                                                        initialText = draft,
                                                        targetMid = st.mid,
                                                        targetAuthorName = st.user.screenName,
                                                        targetSnippet = st.textPlain,
                                                    ),
                                                )
                                            },
                                            onOpenUserProfile = { uid, nick, seed ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.UserProfile(
                                                        id = nextOverlayId(),
                                                        uid = uid,
                                                        screenName = nick,
                                                        seedUser = seed,
                                                    ),
                                                )
                                            },
                                            onOpenSearch = { q ->
                                                pushOverlay(DiscoveryOverlayRoute.Search(nextOverlayId(), q))
                                            },
                                            onOpenLink = { url -> openUrlSmart(url) },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.QrScanner -> {
                                        QrScannerScreen(
                                            onBack = ::popOverlay,
                                            onHandleDeepLink = { parsed ->
                                                popOverlay()
                                                when (parsed) {
                                                    is FolioDeepLink.WebLoginQrConfirm -> pushOverlay(
                                                        DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), parsed.url),
                                                    )
                                                    is FolioDeepLink.Status -> openUrlSmart("https://m.weibo.cn/detail/${parsed.idOrMblogId}")
                                                    is FolioDeepLink.Profile -> pushOverlay(
                                                        DiscoveryOverlayRoute.UserProfile(
                                                            id = nextOverlayId(),
                                                            uid = parsed.uid,
                                                            screenName = parsed.screenName,
                                                            seedUser = null,
                                                        ),
                                                    )
                                                    is FolioDeepLink.SuperTopic -> pushOverlay(
                                                        DiscoveryOverlayRoute.SuperTopicDetail(
                                                            id = nextOverlayId(),
                                                            containerId = parsed.containerId,
                                                            title = parsed.title,
                                                        ),
                                                    )
                                                    is FolioDeepLink.Search -> pushOverlay(
                                                        DiscoveryOverlayRoute.Search(nextOverlayId(), parsed.keyword),
                                                    )
                                                    FolioDeepLink.MessageTab -> {
                                                        overlayStack = emptyList()
                                                        timelineViewModel.selectTabIndex(HomeTab.MESSAGE.index)
                                                    }
                                                    is FolioDeepLink.InAppBrowser -> pushOverlay(
                                                        DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), parsed.url),
                                                    )
                                                    is FolioDeepLink.Unsupported -> timelineViewModel.notifyMessage("未识别的链接")
                                                }
                                            },
                                            onOpenInBrowser = { url ->
                                                popOverlay()
                                                pushOverlay(DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), url))
                                            },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.InAppBrowser -> {
                                        InAppBrowserScreen(
                                            initialUrl = route.url,
                                            sessionStore = appContainer.sessionStore,
                                            darkTheme = darkTheme,
                                            textZoom = prefs.browserTextZoom,
                                            onBack = ::popOverlay,
                                            onOpenNativeDeepLink = { parsed ->
                                                when (parsed) {
                                                    is FolioDeepLink.Status -> openUrlSmart("https://m.weibo.cn/detail/${parsed.idOrMblogId}")
                                                    is FolioDeepLink.Profile -> pushOverlay(
                                                        DiscoveryOverlayRoute.UserProfile(
                                                            id = nextOverlayId(),
                                                            uid = parsed.uid,
                                                            screenName = parsed.screenName,
                                                            seedUser = null,
                                                        ),
                                                    )
                                                    is FolioDeepLink.SuperTopic -> pushOverlay(
                                                        DiscoveryOverlayRoute.SuperTopicDetail(
                                                            id = nextOverlayId(),
                                                            containerId = parsed.containerId,
                                                            title = parsed.title,
                                                        ),
                                                    )
                                                    is FolioDeepLink.Search -> pushOverlay(
                                                        DiscoveryOverlayRoute.Search(nextOverlayId(), parsed.keyword),
                                                    )
                                                    else -> Unit
                                                }
                                            },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.OverlayStatusDetail -> {
                                        val controller = remember(route.id) {
                                            timelineViewModel.getOrCreateDetailController(
                                                status = route.status,
                                                openEditHistory = route.openEditHistory,
                                                anchorCommentId = route.anchorCommentId,
                                            )
                                        }
                                        StatusDetailScreen(
                                            controller = controller,
                                            currentAccountUid = timelineState.activeAccount?.uid,
                                            currentAccountAvatarUrl = timelineState.activeAccount?.avatarUrl,
                                            currentAccountName = timelineState.activeAccount?.screenName,
                                            showFastRepost = prefs.showFastRepost,
                                            detailSwipeTabsEnabled = prefs.detailSwipeTabsEnabled,
                                            isEmbeddedPane = false,
                                            onBack = ::popOverlay,
                                            onOpenMedia = { items, idx ->
                                                timelineViewModel.openMedia(items, idx, route.status.user.screenName)
                                            },
                                            onOpenArticle = timelineViewModel::openArticle,
                                            onOpenRetweet = { rt ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.OverlayStatusDetail(
                                                        id = nextOverlayId(),
                                                        status = rt,
                                                    ),
                                                )
                                            },
                                            onToggleLike = timelineViewModel::toggleLike,
                                            onToggleFavorite = timelineViewModel::toggleFavorite,
                                            onCopyText = { txt ->
                                                clipboardManager.setText(AnnotatedString(txt))
                                                timelineViewModel.notifyMessage("已复制正文内容")
                                            },
                                            onSearchKeyword = { kw ->
                                                pushOverlay(DiscoveryOverlayRoute.Search(nextOverlayId(), kw))
                                            },
                                            onBlockUser = timelineViewModel::blockUser,
                                            onBlockSource = timelineViewModel::blockSource,
                                            onQuickKeywordBlock = timelineViewModel::openQuickKeywordDialog,
                                            onOpenFullCommentComposer = { st, replyTo, draft ->
                                                launchComposer(
                                                    ComposerLaunchRequest(
                                                        type = if (replyTo != null) ComposerType.REPLY_COMMENT else ComposerType.COMMENT,
                                                        initialText = draft,
                                                        targetMid = st.mid,
                                                        targetCommentId = replyTo?.id,
                                                        targetAuthorName = replyTo?.user?.screenName ?: st.user.screenName,
                                                        targetSnippet = replyTo?.textPlain ?: st.textPlain,
                                                    ),
                                                )
                                            },
                                            onOpenFullRepostComposer = { st, draft ->
                                                launchComposer(
                                                    ComposerLaunchRequest(
                                                        type = ComposerType.REPOST,
                                                        initialText = draft,
                                                        targetMid = st.mid,
                                                        targetAuthorName = st.user.screenName,
                                                        targetSnippet = st.textPlain,
                                                    ),
                                                )
                                            },
                                            onOpenUserProfile = { u ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.UserProfile(
                                                        id = nextOverlayId(),
                                                        uid = u.uid,
                                                        screenName = u.screenName,
                                                        seedUser = u,
                                                    ),
                                                )
                                            },
                                            onOpenMention = { nick ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.UserProfile(
                                                        id = nextOverlayId(),
                                                        uid = null,
                                                        screenName = nick,
                                                        seedUser = null,
                                                    ),
                                                )
                                            },
                                            onOpenTopic = { topic ->
                                                pushOverlay(DiscoveryOverlayRoute.Search(nextOverlayId(), "#$topic#"))
                                            },
                                            onOpenLink = { url -> openUrlSmart(url) },
                                            onToast = timelineViewModel::notifyMessage,
                                            subCommentGalleryContent = { items, idx, dismiss ->
                                                MediaGalleryOverlay(
                                                    items = items,
                                                    initialIndex = idx,
                                                    imageQualityTier = effectiveImageTier,
                                                    saveOriginalByDefault = prefs.saveOriginalImageByDefault,
                                                    okHttpClient = appContainer.networkClient.imageOkHttpClient,
                                                    onOpenVideo = { video ->
                                                        if (timelineViewModel.openVideo(video, skipOpenTransition = true)) {
                                                            dismiss()
                                                        }
                                                    },
                                                    onDismiss = dismiss,
                                                )
                                            },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.StrangerInbox -> {
                                        val dmState by timelineViewModel.dmState.collectAsStateWithLifecycle()
                                        StrangerInboxScreen(
                                            state = dmState.strangerInbox,
                                            onBack = ::popOverlay,
                                            onRefresh = {
                                                timelineViewModel.refreshStrangerMessages(
                                                    showRefreshSpinner = dmState.strangerInbox.conversations.isNotEmpty(),
                                                )
                                            },
                                            onLoadMore = timelineViewModel::loadMoreStrangerMessages,
                                            onMarkAllRead = timelineViewModel::markAllStrangerMessagesRead,
                                            onOpenConversation = { conv ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.DirectMessageChat(
                                                        id = nextOverlayId(),
                                                        peerUid = conv.peerUid,
                                                        peerUser = conv.peerUser,
                                                        isStranger = true,
                                                    ),
                                                )
                                            },
                                            onToggleBlockConversation = { conv, onFeedback ->
                                                timelineViewModel.toggleBlockDirectMessageUser(conv, onFeedback)
                                            },
                                            onDeleteConversation = { conv, onFeedback ->
                                                timelineViewModel.deleteDirectMessageConversation(conv, onFeedback)
                                            },
                                        )
                                    }

                                    is DiscoveryOverlayRoute.DirectMessageChat -> {
                                        val chatVm: DirectMessageChatViewModel = viewModel(
                                            key = "dm_${route.id}",
                                            factory = DirectMessageChatViewModelFactory(
                                                peerUid = route.peerUid,
                                                initialPeerUser = route.peerUser,
                                                isStranger = route.isStranger,
                                                selfUid = timelineState.activeAccount?.uid.orEmpty(),
                                                networkClient = appContainer.networkClient,
                                                onConversationUpdated = timelineViewModel::onDirectMessageUpdatedLocally,
                                            ),
                                        )
                                        DirectMessageChatScreen(
                                            viewModel = chatVm,
                                            selfUid = timelineState.activeAccount?.uid.orEmpty(),
                                            selfAvatarUrl = timelineState.activeAccount?.avatarUrl.orEmpty(),
                                            onBack = ::popOverlay,
                                            onOpenUserProfile = { peer ->
                                                pushOverlay(
                                                    DiscoveryOverlayRoute.UserProfile(
                                                        id = nextOverlayId(),
                                                        uid = peer.uid,
                                                        screenName = peer.screenName,
                                                        seedUser = peer,
                                                    ),
                                                )
                                            },
                                            onOpenMedia = { items, idx, title ->
                                                timelineViewModel.openMedia(items, idx, title)
                                            },
                                            onOpenLink = { url -> openUrlSmart(url) },
                                            onOpenWebChat = {
                                                pushOverlay(DiscoveryOverlayRoute.InAppBrowser(nextOverlayId(), "https://api.weibo.com/chat"))
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        FolioPredictiveLayer(
                            visible = showSettings,
                            style = FolioPageStyle.PUSH,
                            backEnabled = !showDiagnosticsHub &&
                                !showM05Diagnostics &&
                                !timelineState.showAccountManager &&
                                !timelineState.showBlacklistSheet &&
                                timelineState.webLoginMode == null &&
                                pendingBackupImportText == null,
                            onDismiss = { showSettings = false },
                            onCoverDepthChange = { settingsDepthState.floatValue = it },
                        ) {
                            val notificationGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                ContextCompat.checkSelfPermission(
                                    this@MainActivity,
                                    Manifest.permission.POST_NOTIFICATIONS,
                                ) == PackageManager.PERMISSION_GRANTED
                            } else {
                                true
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .folioPageBackdrop(
                                        style = FolioPageStyle.PUSH,
                                        coverDepthProvider = { diagnosticsCoverDepthState.floatValue },
                                    ),
                            ) {
                            SettingsScreen(
                                preferences = prefs,
                                accountCount = timelineState.accounts.size,
                                blacklistCount = timelineState.blacklistRules.size,
                                browseHistoryCount = timelineState.browseHistory.size,
                                appVersionName = BuildConfig.VERSION_NAME,
                                notificationPermissionGranted = notificationGranted,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onBack = { showSettings = false },
                                onOpenAccountManager = timelineViewModel::openAccountManager,
                                onOpenBlacklist = { timelineViewModel.setBlacklistSheetVisible(true) },
                                onOpenM05Diagnostics = { showDiagnosticsHub = true },
                                onThemeModeChange = timelineViewModel::setThemeMode,
                                onDynamicColorChange = timelineViewModel::setDynamicColorEnabled,
                                onAccentPresetChange = { preset ->
                                    scope.launch { appContainer.preferencesRepository.setAccentPreset(preset) }
                                },
                                onExpertSettingsChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setExpertSettingsEnabled(enabled) }
                                },
                                onUpdateMineMenuItems = { items ->
                                    scope.launch { appContainer.preferencesRepository.updateMineMenuItems(items) }
                                },
                                onStatusFontSizeChange = timelineViewModel::setStatusFontSizeSp,
                                onLineSpacingChange = { mode ->
                                    scope.launch { appContainer.preferencesRepository.setLineSpacingMode(mode) }
                                },
                                onTimeFormatChange = { mode ->
                                    scope.launch { appContainer.preferencesRepository.setTimeFormatMode(mode) }
                                },
                                onAvatarShapeChange = { mode ->
                                    scope.launch { appContainer.preferencesRepository.setAvatarShapeMode(mode) }
                                },
                                onImageCornerChange = { mode ->
                                    scope.launch { appContainer.preferencesRepository.setImageCornerMode(mode) }
                                },
                                onGalleryImageQualityChange = timelineViewModel::setGalleryImageQuality,
                                onSaveOriginalImageChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setSaveOriginalImageByDefault(enabled) }
                                },
                                onVideoQualityPrefChange = { pref ->
                                    scope.launch { appContainer.preferencesRepository.setVideoQualityPreference(pref) }
                                },
                                onShowMediaInfoBadgesChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setShowMediaInfoBadges(enabled) }
                                },
                                onDefaultCommentSortChange = { pref ->
                                    scope.launch { appContainer.preferencesRepository.setDefaultCommentSort(pref) }
                                },
                                onShowAuthorBadgeInCommentsChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setShowAuthorBadgeInComments(enabled) }
                                },
                                onOpenLinksExternalChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setOpenLinksInExternalBrowser(enabled) }
                                },
                                onShowStatusDividersChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setShowStatusDividers(enabled) }
                                },
                                onHideHotTabChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setHideHotTab(enabled) }
                                },
                                onHapticsEnabledChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setHapticsEnabled(enabled) }
                                },
                                onPredictiveBackChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setPredictiveBackEnabled(enabled) }
                                },
                                onHomeSwipeModeChange = { mode ->
                                    scope.launch { appContainer.preferencesRepository.setHomeSwipeMode(mode) }
                                },
                                onDoubleTapTopBarRefreshChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setDoubleTapTopBarRefresh(enabled) }
                                },
                                onAutoRefreshOnLaunchChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setAutoRefreshOnLaunch(enabled) }
                                },
                                onAutoRefreshOnGroupSwitchChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setAutoRefreshOnGroupSwitch(enabled) }
                                },
                                onRefreshKeepPositionChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setRefreshKeepPosition(enabled) }
                                },
                                onLongPressLikeChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setLongPressLikeEnabled(enabled) }
                                },
                                onUnreadBadgeStyleChange = { style ->
                                    scope.launch { appContainer.preferencesRepository.setUnreadBadgeStyle(style) }
                                },
                                onUnreadBadgeCategoriesChange = { cats ->
                                    scope.launch { appContainer.preferencesRepository.setUnreadBadgeCategories(cats) }
                                },
                                onShowHotSearchChange = { enabled ->
                                    scope.launch { appContainer.preferencesRepository.setShowHotSearchInSearch(enabled) }
                                },
                                onBrowserTextZoomChange = timelineViewModel::setBrowserTextZoom,
                                onDefaultPublishTailChange = { tail ->
                                    scope.launch { appContainer.preferencesRepository.setDefaultPublishTail(tail) }
                                },
                                onFabModeChange = timelineViewModel::setFabMode,
                                onAutoHideBarsChange = timelineViewModel::setAutoHideBarsOnScroll,
                                onReselectRefreshChange = timelineViewModel::setReselectTabRefresh,
                                onScrollIdleImageChange = timelineViewModel::setScrollIdleLoadImage,
                                onDetailSwipeTabsChange = timelineViewModel::setDetailSwipeTabsEnabled,
                                onShowFastRepostChange = timelineViewModel::setShowFastRepost,
                                onHomeBackChange = timelineViewModel::setHomeBackToBackground,
                                onUnreadPollingChange = { enabled ->
                                    timelineViewModel.setUnreadPollingEnabled(enabled)
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            this@MainActivity,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    UnreadPollingScheduler.syncSchedule(
                                        context = applicationContext,
                                        enabled = enabled,
                                        intervalMinutes = prefs.unreadPollingIntervalMinutes,
                                    )
                                },
                                onDmUnreadPollingChange = timelineViewModel::setDmUnreadPollingEnabled,
                                onUnreadIntervalChange = { mins ->
                                    timelineViewModel.setUnreadPollingIntervalMinutes(mins)
                                    UnreadPollingScheduler.syncSchedule(
                                        context = applicationContext,
                                        enabled = prefs.unreadPollingEnabled,
                                        intervalMinutes = mins,
                                    )
                                },
                                onRecordHistoryChange = timelineViewModel::setRecordBrowseHistory,
                                onClearBrowseHistory = timelineViewModel::clearBrowseHistory,
                                onRecordSearchHistoryChange = timelineViewModel::setRecordSearchHistory,
                                onClearSearchHistory = {
                                    scope.launch {
                                        appContainer.preferencesRepository.clearSearchHistory()
                                        timelineViewModel.notifyMessage("已清空搜索历史")
                                    }
                                },
                                onInspectCache = {
                                    val activePaths = withContext(Dispatchers.IO) {
                                        appContainer.database.draftDao().getAll()
                                            .flatMap { ComposerLogic.parseMediaItems(it.mediaUrisJson) }
                                            .map { it.localPath }
                                            .toSet()
                                    }
                                    CacheStorageManager.inspectCache(applicationContext, activePaths)
                                },
                                onClearCache = {
                                    val activePaths = withContext(Dispatchers.IO) {
                                        appContainer.database.draftDao().getAll()
                                            .flatMap { ComposerLogic.parseMediaItems(it.mediaUrisJson) }
                                            .map { it.localPath }
                                            .toSet()
                                    }
                                    CacheStorageManager.clearCache(applicationContext, activePaths)
                                },
                                onCacheSizeLimitChange = { limit ->
                                    appContainer.preferencesRepository.setCacheSizeLimit(limit)
                                    val activePaths = withContext(Dispatchers.IO) {
                                        appContainer.database.draftDao().getAll()
                                            .flatMap { ComposerLogic.parseMediaItems(it.mediaUrisJson) }
                                            .map { it.localPath }
                                            .toSet()
                                    }
                                    CacheStorageManager.runAutoMaintenance(
                                        context = applicationContext,
                                        limit = limit,
                                        activeDraftMediaPaths = activePaths,
                                    )
                                },
                                onRequestExportBackup = { passphrase ->
                                    scope.launch {
                                        val rules = withContext(Dispatchers.IO) {
                                            appContainer.database.blacklistDao().getAll()
                                        }
                                        val payload = FolioConfigBackup.fromState(
                                            preferences = prefs,
                                            blacklistRules = rules,
                                            appVersionName = BuildConfig.VERSION_NAME,
                                        )
                                        val encrypted = withContext(Dispatchers.Default) {
                                            runCatching { FolioConfigBackup.encryptBackup(payload, passphrase) }
                                        }
                                        encrypted.onSuccess { encoded ->
                                            pendingBackupExportContent = encoded
                                            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
                                            exportBackupLauncher.launch("Folio-backup-$stamp.foliobackup")
                                        }.onFailure { err ->
                                            timelineViewModel.notifyMessage(err.message ?: "加密失败")
                                        }
                                    }
                                },
                                onRequestImportBackup = {
                                    importBackupLauncher.launch(arrayOf("*/*"))
                                },
                                onAutoCheckUpdatesChange = { enabled ->
                                    scope.launch {
                                        appContainer.preferencesRepository.setAutoCheckUpdatesEnabled(enabled)
                                    }
                                },
                                isCheckingUpdate = isCheckingUpdate,
                                updateStatusText = updateStatusText,
                                onCheckUpdateNow = {
                                    if (!isCheckingUpdate) {
                                        scope.launch {
                                            isCheckingUpdate = true
                                            val result = appContainer.updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)
                                            isCheckingUpdate = false
                                            when (result) {
                                                is AppUpdateCheckResult.UpdateAvailable -> {
                                                    appContainer.preferencesRepository.setLastUpdateCheckAtMillis(System.currentTimeMillis())
                                                    availableUpdate = result.info
                                                    updateStatusText = "发现新版本 ${result.info.latestVersion}"
                                                }
                                                is AppUpdateCheckResult.UpToDate -> {
                                                    appContainer.preferencesRepository.setLastUpdateCheckAtMillis(System.currentTimeMillis())
                                                    val msg = "当前已是最新版本 (${BuildConfig.VERSION_NAME})"
                                                    updateStatusText = msg
                                                    timelineViewModel.notifyMessage(msg)
                                                }
                                                is AppUpdateCheckResult.Failed -> {
                                                    updateStatusText = result.message
                                                    timelineViewModel.notifyMessage(result.message)
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                            }
                        }

                        pendingBackupImportText?.let { rawBackup ->
                            ImportBackupPassphraseDialog(
                                onConfirm = { passphrase ->
                                    scope.launch {
                                        val decoded = withContext(Dispatchers.Default) {
                                            runCatching { FolioConfigBackup.decryptBackup(rawBackup, passphrase) }
                                        }
                                        decoded.onSuccess { payload ->
                                            pendingBackupImportText = null
                                            appContainer.preferencesRepository.restoreFromBackup(payload.preferences)
                                            withContext(Dispatchers.IO) {
                                                val restoredRules = payload.blacklistRules.map {
                                                    BlacklistRuleEntity(
                                                        ruleType = it.ruleType,
                                                        pattern = it.pattern,
                                                        label = it.label,
                                                        createdAt = it.createdAt,
                                                    )
                                                }
                                                appContainer.database.blacklistDao().replaceAll(restoredRules)
                                            }
                                            UnreadPollingScheduler.syncSchedule(
                                                context = applicationContext,
                                                enabled = payload.preferences.unreadPollingEnabled,
                                                intervalMinutes = payload.preferences.unreadPollingIntervalMinutes,
                                            )
                                            timelineViewModel.notifyMessage(
                                                "已还原配置与 ${payload.blacklistRules.size} 条黑名单规则",
                                            )
                                        }.onFailure { err ->
                                            timelineViewModel.notifyMessage(err.message ?: "解密失败")
                                        }
                                    }
                                },
                                onDismiss = { pendingBackupImportText = null },
                            )
                        }

                        FolioPredictiveLayer(
                            visible = showDiagnosticsHub,
                            style = FolioPageStyle.PUSH,
                            backEnabled = !showM05Diagnostics,
                            onDismiss = { showDiagnosticsHub = false },
                            onCoverDepthChange = { diagnosticsCoverDepthState.floatValue = it },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .folioPageBackdrop(
                                        style = FolioPageStyle.PUSH,
                                        coverDepthProvider = { m05CoverDepthState.floatValue },
                                    ),
                            ) {
                            DiagnosticsHubScreen(
                                videoLogEventCount = VideoAudioDiagnostics.eventCount(),
                                onBack = { showDiagnosticsHub = false },
                                onOpenM05Probe = { showM05Diagnostics = true },
                                onShareVideoAudioLog = {
                                    VideoAudioDiagnostics.exportReportUri(
                                        context = applicationContext,
                                        appVersionName = BuildConfig.VERSION_NAME,
                                    ).map { uri ->
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(Intent.EXTRA_SUBJECT, "Folio 视频播放诊断日志")
                                            clipData = ClipData.newRawUri("Folio 视频播放诊断日志", uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        val chooser = Intent.createChooser(shareIntent, "分享视频播放诊断日志").apply {
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        startActivity(chooser)
                                    }
                                },
                                onCopyVideoAudioLog = {
                                    runCatching {
                                        val report = VideoAudioDiagnostics.buildDiagnosticReport(
                                            context = applicationContext,
                                            appVersionName = BuildConfig.VERSION_NAME,
                                        )
                                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Folio Video Diagnostics", report))
                                        report.length
                                    }
                                },
                            )
                            }
                        }

                        FolioPredictiveLayer(
                            visible = showM05Diagnostics,
                            style = FolioPageStyle.PUSH,
                            onDismiss = { showM05Diagnostics = false },
                            onCoverDepthChange = { m05CoverDepthState.floatValue = it },
                        ) {
                            M05ProbeScreen(onBack = { showM05Diagnostics = false })
                        }

                        FolioPredictiveLayer(
                            visible = showDraftBox,
                            style = FolioPageStyle.PUSH,
                            backEnabled = activeComposerSession == null,
                            onDismiss = { showDraftBox = false },
                            onCoverDepthChange = { draftBoxDepthState.floatValue = it },
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .folioPageBackdrop(
                                        style = FolioPageStyle.MODAL,
                                        coverDepthProvider = { composerDepthState.floatValue },
                                    ),
                                color = FolioDesign.tokens.canvas,
                            ) {
                                DraftBoxScreen(
                                    draftsFlow = appContainer.database.draftDao().observeAll(),
                                    accounts = timelineState.accounts,
                                    draftDao = appContainer.database.draftDao(),
                                    onEditDraft = { draft ->
                                        launchComposer(ComposerLaunchRequest(draftId = draft.id))
                                    },
                                    onCreateNew = {
                                        launchComposer(ComposerLaunchRequest(type = ComposerType.ORIGINAL))
                                    },
                                    onBack = { showDraftBox = false },
                                )
                            }
                        }

                        var retainedComposerSession by remember { mutableStateOf<ComposerLaunchSession?>(null) }
                        if (activeComposerSession != null) {
                            retainedComposerSession = activeComposerSession
                        }
                        FolioPredictiveLayer(
                            visible = activeComposerSession != null,
                            style = FolioPageStyle.MODAL,
                            backEnabled = timelineState.activeArticleUrl == null &&
                                timelineState.galleryItems.isEmpty() &&
                                timelineState.activeVideoItem == null,
                            onDismiss = { activeComposerSession = null },
                            onCoverDepthChange = { composerDepthState.floatValue = it },
                        ) {
                            retainedComposerSession?.let { session ->
                                val composerVm: ComposerViewModel = viewModel(
                                    key = "composer_session_${session.id}",
                                    factory = ComposerViewModelFactory(
                                        appContext = applicationContext,
                                        accountRepository = appContainer.accountRepository,
                                        draftDao = appContainer.database.draftDao(),
                                        timelineGroupDao = appContainer.database.timelineGroupDao(),
                                        userHistoryDao = appContainer.database.userHistoryDao(),
                                        preferencesRepository = appContainer.preferencesRepository,
                                        networkClient = appContainer.networkClient,
                                        initialRequest = session.request,
                                    ),
                                )
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    color = FolioDesign.tokens.canvas,
                                ) {
                                    ComposerScreen(
                                        viewModel = composerVm,
                                        onDismiss = { resultMsg ->
                                            activeComposerSession = null
                                            if (!resultMsg.isNullOrBlank()) {
                                                timelineViewModel.notifyMessage(resultMsg)
                                            }
                                        },
                                    )
                                }
                            }
                        }

                        var retainedArticleUrl by remember { mutableStateOf<String?>(null) }
                        var retainedArticleTitle by remember { mutableStateOf("") }
                        if (timelineState.activeArticleUrl != null) {
                            retainedArticleUrl = timelineState.activeArticleUrl
                            retainedArticleTitle = timelineState.activeArticleTitle
                        }
                        FolioPredictiveLayer(
                            visible = timelineState.activeArticleUrl != null,
                            style = FolioPageStyle.PUSH,
                            backEnabled = timelineState.galleryItems.isEmpty() &&
                                timelineState.activeVideoItem == null,
                            onDismiss = timelineViewModel::closeArticle,
                            onCoverDepthChange = { articleDepthState.floatValue = it },
                        ) {
                            retainedArticleUrl?.let { url ->
                                LongArticleReaderScreen(
                                    title = retainedArticleTitle,
                                    articleUrl = url,
                                    isLoading = timelineState.articleLoading,
                                    articleDetail = timelineState.articleDetail,
                                    errorMessage = timelineState.articleError,
                                    onRetry = timelineViewModel::retryArticle,
                                    onOpenImage = { items, idx ->
                                        timelineViewModel.openMedia(items, idx, retainedArticleTitle)
                                    },
                                    onBack = timelineViewModel::closeArticle,
                                )
                            }
                        }

                        val galleryStatusCache = remember { linkedMapOf<String, WeiboStatus>() }
                        if (timelineState.galleryItems.isNotEmpty()) {
                            MediaGalleryOverlay(
                                items = timelineState.galleryItems,
                                initialIndex = timelineState.galleryInitialIndex,
                                imageQualityTier = effectiveImageTier,
                                saveOriginalByDefault = prefs.saveOriginalImageByDefault,
                                okHttpClient = appContainer.networkClient.imageOkHttpClient,
                                onOpenVideo = { video -> timelineViewModel.openVideo(video, skipOpenTransition = true) },
                                onResolveStatusCaption = { mid ->
                                    galleryStatusCache[mid]?.textPlain ?: when (val res = appContainer.networkClient.fetchStatusDetail(mid)) {
                                        is NetworkResult.Success -> {
                                            galleryStatusCache[mid] = res.data
                                            res.data.textPlain
                                        }
                                        is NetworkResult.Failure -> null
                                    }
                                },
                                onOpenSourceStatus = { mid ->
                                    timelineViewModel.closeGallery()
                                    val cached = galleryStatusCache[mid]
                                    if (cached != null) {
                                        pushOverlay(
                                            DiscoveryOverlayRoute.OverlayStatusDetail(
                                                id = nextOverlayId(),
                                                status = cached,
                                            ),
                                        )
                                    } else {
                                        scope.launch {
                                            when (val res = appContainer.networkClient.fetchStatusDetail(mid)) {
                                                is NetworkResult.Success -> {
                                                    galleryStatusCache[mid] = res.data
                                                    pushOverlay(
                                                        DiscoveryOverlayRoute.OverlayStatusDetail(
                                                            id = nextOverlayId(),
                                                            status = res.data,
                                                        ),
                                                    )
                                                }
                                                is NetworkResult.Failure -> {
                                                    timelineViewModel.notifyMessage(res.error.message)
                                                }
                                            }
                                        }
                                    }
                                },
                                onDismiss = timelineViewModel::closeGallery,
                            )
                        }

                        timelineState.activeVideoItem?.let { video ->
                            VideoPlayerOverlay(
                                videoUrl = video.videoUrl.orEmpty(),
                                videoQualities = video.videoQualities,
                                videoSubtitles = video.videoSubtitles,
                                videoKey = mediaTransitionKey(video.id, video.thumbnailUrl),
                                posterUrl = video.thumbnailUrl.ifBlank { video.largeUrl },
                                initialAspectRatio = if (video.width > 0 && video.height > 0) {
                                    video.width.toFloat() / video.height.toFloat()
                                } else {
                                    0f
                                },
                                title = timelineState.activeVideoTitle,
                                skipOpenTransition = timelineState.activeVideoSkipOpenTransition,
                                preferHighQuality = preferHighVideoQuality,
                                okHttpClient = appContainer.networkClient.imageOkHttpClient,
                                videoPipBridge = appContainer.videoPipBridge,
                                onDismiss = timelineViewModel::closeVideo,
                            )
                        }

                        timelineState.webLoginMode?.let { mode ->
                            WeiboWebLoginScreen(
                                mode = mode,
                                statusMessage = timelineState.webLoginMessage,
                                isVerifying = timelineState.isVerifyingLogin,
                                onSubmitCookies = timelineViewModel::submitWebLoginCookies,
                                onClose = timelineViewModel::closeWebLogin,
                            )
                        }

                        AuthGlobalDialogs(
                            riskCoordinator = appContainer.riskCoordinator,
                            sessionExpiredCoordinator = appContainer.sessionExpiredCoordinator,
                            accountRepository = appContainer.accountRepository,
                            onRequestReLogin = {
                                timelineViewModel.openWebLogin(WebLoginMode.REAUTH)
                            },
                        )

                        availableUpdate?.let { update ->
                            val tokens = FolioDesign.tokens
                            AlertDialog(
                                onDismissRequest = { availableUpdate = null },
                                containerColor = tokens.canvas,
                                title = {
                                    Text(
                                        text = "发现新版本 v${update.latestVersion}",
                                        color = tokens.inkPrimary,
                                    )
                                },
                                text = {
                                    Column(
                                        modifier = Modifier
                                            .heightIn(max = 280.dp)
                                            .verticalScroll(rememberScrollState()),
                                    ) {
                                        Text(
                                            text = "当前版本：v${BuildConfig.VERSION_NAME}",
                                            color = tokens.inkSecondary,
                                        )
                                        if (update.releaseTitle.isNotBlank() &&
                                            !update.releaseTitle.equals(update.latestVersion, ignoreCase = true) &&
                                            !update.releaseTitle.equals("v${update.latestVersion}", ignoreCase = true)
                                        ) {
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = update.releaseTitle,
                                                color = tokens.inkPrimary,
                                            )
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = update.releaseNotes.ifBlank {
                                                "本次更新包含体验优化与问题修复，请前往 GitHub Releases 查看并下载安装。"
                                            },
                                            color = tokens.inkPrimary,
                                        )
                                    }
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            availableUpdate = null
                                            val openResult = runCatching {
                                                startActivity(
                                                    Intent(Intent.ACTION_VIEW, Uri.parse(update.releasePageUrl)),
                                                )
                                            }
                                            if (openResult.isFailure) {
                                                timelineViewModel.notifyMessage("无法打开浏览器")
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.accent,
                                        ),
                                    ) {
                                        Text("前往下载")
                                    }
                                },
                                dismissButton = {
                                    TextButton(onClick = { availableUpdate = null }) {
                                        Text("稍后再说", color = tokens.inkSecondary)
                                    }
                                },
                            )
                        }
                    }
                }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_DRAFTS, false)) {
            intent.removeExtra(EXTRA_OPEN_DRAFTS)
            openDraftsSignal.value = true
        }
        if (intent.hasExtra(EXTRA_OPEN_TAB)) {
            val targetTab = intent.getIntExtra(EXTRA_OPEN_TAB, -1)
            intent.removeExtra(EXTRA_OPEN_TAB)
            if (targetTab in 0..2) {
                openTabSignal.value = targetTab
            }
        }

        val action = intent.action ?: return
        if (action == Intent.ACTION_VIEW) {
            intent.dataString?.takeIf { it.isNotBlank() }?.let { raw ->
                pendingDeepLinkUri.value = raw
            }
            return
        }
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val sharedText = listOfNotNull(
            intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() },
            intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() },
        ).distinct().joinToString("\n")

        val uris = when (action) {
            Intent.ACTION_SEND -> listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java),
            )
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java,
            ).orEmpty()
            else -> emptyList()
        }.take(ComposerLogic.MAX_MEDIA_COUNT)

        if (sharedText.isBlank() && uris.isEmpty()) return

        lifecycleScope.launch {
            val copiedMedia = mutableListOf<ComposerMediaItem>()
            for (uri in uris) {
                val item = ComposerMediaStorage.copyUriToDraftMedia(applicationContext, uri)
                if (item != null) copiedMedia += item
            }
            pendingShareRequest.value = ComposerLaunchRequest(
                type = ComposerType.ORIGINAL,
                initialText = sharedText,
                initialMedia = copiedMedia,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        requestHighRefreshRate()
    }

    private fun requestHighRefreshRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val activeDisplay = display ?: return
        val currentMode = activeDisplay.mode ?: return
        val bestMode = selectBestRefreshRateMode(
            modes = activeDisplay.supportedModes.map { mode ->
                DisplayModeCandidate(
                    modeId = mode.modeId,
                    physicalWidth = mode.physicalWidth,
                    physicalHeight = mode.physicalHeight,
                    refreshRate = mode.refreshRate,
                )
            },
            currentWidth = currentMode.physicalWidth,
            currentHeight = currentMode.physicalHeight,
        ) ?: return
        val attrs = window.attributes
        var changed = false
        if (attrs.preferredRefreshRate != bestMode.refreshRate) {
            attrs.preferredRefreshRate = bestMode.refreshRate
            changed = true
        }
        if (attrs.preferredDisplayModeId != bestMode.modeId) {
            attrs.preferredDisplayModeId = bestMode.modeId
            changed = true
        }
        if (changed) {
            window.attributes = attrs
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(pipActionReceiver) }
        appContainer.videoPipBridge.onRequestEnterPip = null
        super.onDestroy()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S &&
            appContainer.videoPipBridge.isVideoActive.value &&
            !isInPictureInPictureMode
        ) {
            enterPipMode(16, 9)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        appContainer.videoPipBridge.setInPipMode(isInPictureInPictureMode)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) &&
            appContainer.videoPipBridge.isVideoActive.value
        ) {
            appContainer.videoPipBridge.emitVolumeKeyPressed()
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun enterPipMode(aspectWidth: Int, aspectHeight: Int) {
        runCatching {
            val params = buildPipParams(
                aspectWidth = aspectWidth,
                aspectHeight = aspectHeight,
                isPlaying = appContainer.videoPipBridge.isVideoPlaying.value,
                autoEnter = true,
            )
            enterPictureInPictureMode(params)
        }
    }

    private fun buildPipParams(
        aspectWidth: Int,
        aspectHeight: Int,
        isPlaying: Boolean,
        autoEnter: Boolean,
    ): PictureInPictureParams {
        val ratio = Rational(aspectWidth.coerceIn(1, 3000), aspectHeight.coerceIn(1, 3000))
        val toggleIntent = PendingIntent.getBroadcast(
            this,
            PIP_REQUEST_CODE,
            Intent(ACTION_PIP_TOGGLE_PLAY).setPackage(packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val icon = Icon.createWithResource(
            this,
            if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        )
        val actionTitle = if (isPlaying) "暂停" else "播放"
        val remoteAction = RemoteAction(icon, actionTitle, actionTitle, toggleIntent)

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(ratio)
            .setActions(listOf(remoteAction))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    companion object {
        const val EXTRA_OPEN_DRAFTS = "extra_open_drafts"
        const val EXTRA_OPEN_TAB = "extra_open_tab"
        private const val ACTION_PIP_TOGGLE_PLAY = "com.folio.android.ACTION_PIP_TOGGLE_PLAY"
        private const val PIP_REQUEST_CODE = 1002
    }
}
