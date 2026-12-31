package com.folio.android

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.gif.AnimatedImageDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.folio.core.database.FolioDatabase
import com.folio.core.database.FolioPreferencesRepository
import com.folio.core.database.TinkAndroidKeystoreCipher
import com.folio.core.network.GitHubAppUpdateChecker
import com.folio.core.network.NetworkConnectivityMonitor
import com.folio.core.network.RiskControlCoordinator
import com.folio.core.network.SessionExpiredCoordinator
import com.folio.core.network.WeiboEmojiCacheManager
import com.folio.core.network.WeiboEmojiRegistry
import com.folio.core.network.WeiboNetworkClient
import com.folio.core.network.WeiboSessionStore
import com.folio.feature.auth.AccountRepository
import com.folio.feature.composer.ComposerLogic
import com.folio.feature.composer.ComposerRuntimeBridge
import com.folio.feature.composer.PublishNotificationHelper
import com.folio.feature.settings.CacheStorageManager
import java.io.File
import com.folio.feature.discovery.notifications.UnreadNotificationHelper
import com.folio.feature.discovery.notifications.UnreadPollingScheduler
import com.folio.feature.discovery.notifications.UnreadRuntimeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.folio.feature.media.VideoPipBridge
import com.folio.feature.timeline.TimelineRepository

class FolioAppContainer(context: Context) {
    private val appContext = context.applicationContext

    val sessionStore = WeiboSessionStore()
    val riskCoordinator = RiskControlCoordinator()
    val sessionExpiredCoordinator = SessionExpiredCoordinator()
    val connectivityMonitor = NetworkConnectivityMonitor(appContext)
    val videoPipBridge = VideoPipBridge()
    val updateChecker = GitHubAppUpdateChecker()

    val networkClient = WeiboNetworkClient(
        sessionStore = sessionStore,
        riskCoordinator = riskCoordinator,
        sessionExpiredCoordinator = sessionExpiredCoordinator,
        connectivityMonitor = connectivityMonitor,
    )

    val database: FolioDatabase = Room.databaseBuilder(
        appContext,
        FolioDatabase::class.java,
        "folio.db",
    )
        .addMigrations(FolioDatabase.MIGRATION_1_2, FolioDatabase.MIGRATION_2_3)
        .build()

    val cipher = TinkAndroidKeystoreCipher(appContext)
    val preferencesRepository = FolioPreferencesRepository(appContext)

    val accountRepository = AccountRepository(
        accountDao = database.accountDao(),
        timelineGroupDao = database.timelineGroupDao(),
        cipher = cipher,
        networkClient = networkClient,
    )

    val timelineRepository = TimelineRepository(
        networkClient = networkClient,
        timelineGroupDao = database.timelineGroupDao(),
    )
}

class FolioApplication : Application(), SingletonImageLoader.Factory {

    lateinit var container: FolioAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = FolioAppContainer(this)
        PublishNotificationHelper.ensureChannel(this)
        UnreadNotificationHelper.ensureChannel(this)
        WeiboEmojiCacheManager.loadCachedCatalog(this)
        ComposerRuntimeBridge.initialize(
            draftDao = container.database.draftDao(),
            accountRepository = container.accountRepository,
            networkClient = container.networkClient,
            connectivityMonitor = container.connectivityMonitor,
            launcherActivityClass = MainActivity::class.java,
            openDraftsExtraKey = MainActivity.EXTRA_OPEN_DRAFTS,
        )
        UnreadRuntimeBridge.initialize(
            accountRepository = container.accountRepository,
            networkClient = container.networkClient,
            preferencesRepository = container.preferencesRepository,
            launcherActivityClass = MainActivity::class.java,
            openTabExtraKey = MainActivity.EXTRA_OPEN_TAB,
        )
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        appScope.launch {
            runCatching {
                WeiboEmojiCacheManager.syncCatalogOnly(this@FolioApplication, container.networkClient)
            }
        }
        appScope.launch {
            runCatching {
                container.sessionStore.snapshot.first { it.hasWeiboComSub || it.loggedIn }
                if (!WeiboEmojiRegistry.hasSyncedCatalog()) {
                    WeiboEmojiCacheManager.syncCatalogOnly(this@FolioApplication, container.networkClient)
                }
            }
        }
        appScope.launch {
            val prefs = runCatching { container.preferencesRepository.preferences.first() }.getOrNull()
            if (prefs != null) {
                FolioPreferencesRepository.syncCacheSizeLimitMirror(this@FolioApplication, prefs.cacheSizeLimit)
                runCatching {
                    UnreadPollingScheduler.syncSchedule(
                        context = this@FolioApplication,
                        enabled = prefs.unreadPollingEnabled,
                        intervalMinutes = prefs.unreadPollingIntervalMinutes,
                    )
                }
                val now = System.currentTimeMillis()
                val elapsed = now - prefs.lastAutoCacheCleanAtMillis
                if (elapsed >= CacheStorageManager.AUTO_MAINTENANCE_INTERVAL_MS || elapsed < 0L) {
                    runCatching {
                        val activeDrafts = container.database.draftDao().getAll()
                        val referencedPaths = activeDrafts
                            .flatMap { ComposerLogic.parseMediaItems(it.mediaUrisJson) }
                            .map { it.localPath }
                            .toSet()
                        CacheStorageManager.runAutoMaintenance(
                            context = this@FolioApplication,
                            limit = prefs.cacheSizeLimit,
                            activeDraftMediaPaths = referencedPaths,
                            nowMs = now,
                        )
                        container.database.statusHistoryDao().trimToLatest(200)
                        container.database.userHistoryDao().trimToLatest(100)
                        container.preferencesRepository.setLastAutoCacheCleanAtMillis(now)
                    }
                }
            }
        }
    }

    override fun newImageLoader(context: Context): ImageLoader {
        val cacheLimit = FolioPreferencesRepository.readCacheSizeLimitSync(context)
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .strongReferencesEnabled(true)
                    .weakReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, CacheStorageManager.COIL_IMAGE_CACHE_DIR))
                    .maxSizeBytes(cacheLimit.coilDiskCacheBytes)
                    .build()
            }
            .components {
                add(AnimatedImageDecoder.Factory())
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { container.networkClient.imageOkHttpClient },
                    ),
                )
            }
            .build()
    }
}
