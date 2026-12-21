package com.folio.feature.settings

import android.content.Context
import android.webkit.WebView
import coil3.SingletonImageLoader
import com.folio.core.database.CacheSizeLimit
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CacheBreakdown(
    val imageCacheBytes: Long = 0L,
    val longImageCacheBytes: Long = 0L,
    val webCacheBytes: Long = 0L,
    val tempResidualBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = imageCacheBytes + longImageCacheBytes + webCacheBytes + tempResidualBytes
}

data class AutoCacheMaintenanceResult(
    val freedBytes: Long,
    val clearedWebCache: Boolean,
)

/**
 * Precision cache storage inspector, cleaner & quota-based LRU maintainer.
 * Strictly protects Room core tables (`folio.db`), DataStore preferences, Tink keystore prefs,
 * WebView login cookies, offline emoji pack (`filesDir/emoji_cache`), and media files referenced
 * by saved/scheduled drafts.
 */
object CacheStorageManager {
    const val COIL_IMAGE_CACHE_DIR = "image_cache"
    const val LONG_IMAGE_CACHE_DIR = "long_img_cache"
    const val SHARED_MEDIA_DIR = "shared_media"
    const val COMPOSER_DRAFTS_DIR = "composer_drafts"
    const val LEGACY_COMPOSER_DIR = "composer_media"

    const val AUTO_MAINTENANCE_INTERVAL_MS = 6L * 60L * 60L * 1000L
    const val SHARED_MEDIA_MAX_AGE_MS = 24L * 60L * 60L * 1000L
    const val SHARED_MEDIA_RECENT_GUARD_MS = 5L * 60L * 1000L
    const val SHARED_MEDIA_MAX_BYTES = 32L * 1024L * 1024L
    const val SHARED_MEDIA_TARGET_BYTES = 16L * 1024L * 1024L
    const val COMPOSER_ORPHAN_MIN_AGE_MS = 60L * 60L * 1000L

    private val legacyImageCacheDirNames = listOf("coil3_disk_cache", "http_cache")
    private val webCacheDirNames = listOf("WebView", "org.chromium.android_webview")
    private val coilJournalFileNames = setOf("journal", "journal.tmp", "journal.bkp")

    suspend fun inspectCache(
        context: Context,
        activeDraftMediaPaths: Set<String>,
    ): CacheBreakdown = withContext(Dispatchers.IO) {
        val cacheRoot = context.cacheDir
        val imageBytes = imageCacheDirSize(File(cacheRoot, COIL_IMAGE_CACHE_DIR)) +
            legacyImageCacheDirNames.sumOf { dirSize(File(cacheRoot, it)) }
        val longImageBytes = dirSize(File(cacheRoot, LONG_IMAGE_CACHE_DIR))
        val webBytes = webCacheDirNames.sumOf { dirSize(File(cacheRoot, it)) }
        val tempBytes = dirSize(File(cacheRoot, SHARED_MEDIA_DIR)) +
            orphanFilesSize(File(context.filesDir, COMPOSER_DRAFTS_DIR), activeDraftMediaPaths) +
            orphanFilesSize(File(context.filesDir, LEGACY_COMPOSER_DIR), activeDraftMediaPaths)
        CacheBreakdown(
            imageCacheBytes = imageBytes,
            longImageCacheBytes = longImageBytes,
            webCacheBytes = webBytes,
            tempResidualBytes = tempBytes,
        )
    }

    suspend fun clearCache(
        context: Context,
        activeDraftMediaPaths: Set<String>,
    ): Long {
        val before = inspectCache(context, activeDraftMediaPaths)

        withContext(Dispatchers.Main) {
            runCatching {
                SingletonImageLoader.get(context).memoryCache?.clear()
            }
            runCatching {
                // Only clear HTTP/page cache; never touch CookieManager.
                val tempWebView = WebView(context)
                tempWebView.clearCache(true)
                tempWebView.destroy()
            }
        }

        withContext(Dispatchers.IO) {
            val diskCache = runCatching { SingletonImageLoader.get(context).diskCache }.getOrNull()
            val cacheRoot = context.cacheDir
            if (diskCache != null) {
                // Preserve Coil's live DiskLruCache journal; clear entries through its API.
                runCatching { diskCache.clear() }
            } else {
                File(cacheRoot, COIL_IMAGE_CACHE_DIR).deleteRecursively()
            }
            legacyImageCacheDirNames.forEach { name ->
                File(cacheRoot, name).deleteRecursively()
            }
            clearDirectoryContentsPreservingNomedia(File(cacheRoot, LONG_IMAGE_CACHE_DIR))
            clearDirectoryContentsPreservingNomedia(File(cacheRoot, SHARED_MEDIA_DIR))
            webCacheDirNames.forEach { name ->
                File(cacheRoot, name).deleteRecursively()
            }
            deleteOrphanFiles(File(context.filesDir, COMPOSER_DRAFTS_DIR), activeDraftMediaPaths, minAgeMs = 0L)
            deleteOrphanFiles(File(context.filesDir, LEGACY_COMPOSER_DIR), activeDraftMediaPaths, minAgeMs = 0L)
        }

        val after = inspectCache(context, activeDraftMediaPaths)
        return (before.totalBytes - after.totalBytes).coerceAtLeast(0L)
    }

    suspend fun runAutoMaintenance(
        context: Context,
        limit: CacheSizeLimit,
        activeDraftMediaPaths: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
    ): AutoCacheMaintenanceResult {
        var freedBytes = 0L
        var clearedWebCache = false
        var webBytesBefore = 0L

        withContext(Dispatchers.IO) {
            val cacheRoot = context.cacheDir
            freedBytes += pruneTransientDir(
                dir = File(cacheRoot, SHARED_MEDIA_DIR),
                nowMs = nowMs,
                maxAgeMs = SHARED_MEDIA_MAX_AGE_MS,
                recentGuardMs = SHARED_MEDIA_RECENT_GUARD_MS,
                maxBytes = SHARED_MEDIA_MAX_BYTES,
                targetBytes = SHARED_MEDIA_TARGET_BYTES,
            )
            freedBytes += deleteOrphanFiles(
                composerDir = File(context.filesDir, COMPOSER_DRAFTS_DIR),
                activeDraftMediaPaths = activeDraftMediaPaths,
                minAgeMs = COMPOSER_ORPHAN_MIN_AGE_MS,
                nowMs = nowMs,
            )
            freedBytes += deleteOrphanFiles(
                composerDir = File(context.filesDir, LEGACY_COMPOSER_DIR),
                activeDraftMediaPaths = activeDraftMediaPaths,
                minAgeMs = COMPOSER_ORPHAN_MIN_AGE_MS,
                nowMs = nowMs,
            )

            if (limit.isAutoManaged) {
                freedBytes += trimDirectoryLru(
                    dir = File(cacheRoot, LONG_IMAGE_CACHE_DIR),
                    maxBytes = limit.longImageMaxBytes,
                    targetBytes = limit.longImageTargetBytes,
                )
                webBytesBefore = webCacheDirNames.sumOf { dirSize(File(cacheRoot, it)) }
            }
        }

        if (limit.isAutoManaged && webBytesBefore > limit.webCacheHighWaterBytes) {
            // Only spin up WebView when disk usage genuinely breaches the high-water threshold.
            withContext(Dispatchers.Main) {
                runCatching {
                    val tempWebView = WebView(context)
                    tempWebView.clearCache(true)
                    tempWebView.destroy()
                    clearedWebCache = true
                }
            }
            if (clearedWebCache) {
                val webBytesAfter = withContext(Dispatchers.IO) {
                    webCacheDirNames.sumOf { dirSize(File(context.cacheDir, it)) }
                }
                freedBytes += (webBytesBefore - webBytesAfter).coerceAtLeast(0L)
            }
        }

        return AutoCacheMaintenanceResult(
            freedBytes = freedBytes,
            clearedWebCache = clearedWebCache,
        )
    }

    internal fun dirSize(target: File): Long {
        if (!target.exists()) return 0L
        if (target.isFile) return if (target.name == ".nomedia") 0L else target.length()
        return target.walkTopDown()
            .filter { it.isFile && it.name != ".nomedia" }
            .sumOf { it.length() }
    }

    internal fun imageCacheDirSize(target: File): Long {
        if (!target.exists()) return 0L
        if (target.isFile) {
            return if (target.name == ".nomedia" || target.name in coilJournalFileNames) 0L else target.length()
        }
        return target.walkTopDown()
            .filter { it.isFile && it.name != ".nomedia" && it.name !in coilJournalFileNames }
            .sumOf { it.length() }
    }

    internal fun orphanFilesSize(composerDir: File, activeDraftMediaPaths: Set<String>): Long {
        if (!composerDir.exists() || !composerDir.isDirectory) return 0L
        val activeCanonical = activeDraftMediaPaths.mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }.toSet()
        return composerDir.listFiles().orEmpty()
            .filter { file ->
                if (!file.isFile || file.name == ".nomedia") return@filter false
                val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                canonical !in activeCanonical && file.absolutePath !in activeDraftMediaPaths
            }
            .sumOf { it.length() }
    }

    internal fun deleteOrphanFiles(
        composerDir: File,
        activeDraftMediaPaths: Set<String>,
        minAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        if (!composerDir.exists() || !composerDir.isDirectory) return 0L
        val activeCanonical = activeDraftMediaPaths.mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }.toSet()
        var freed = 0L
        composerDir.listFiles().orEmpty().forEach { file ->
            if (!file.isFile || file.name == ".nomedia") return@forEach
            val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
            if (canonical in activeCanonical || file.absolutePath in activeDraftMediaPaths) return@forEach
            if (minAgeMs > 0L && (nowMs - file.lastModified()) < minAgeMs) return@forEach
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                freed += len
            }
        }
        return freed
    }

    internal fun trimDirectoryLru(
        dir: File,
        maxBytes: Long,
        targetBytes: Long,
    ): Long {
        if (!dir.exists() || !dir.isDirectory || maxBytes <= 0L) return 0L
        val files = dir.walkTopDown()
            .filter { it.isFile && it.name != ".nomedia" }
            .toList()
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return 0L

        val safeTarget = targetBytes.coerceIn(0L, maxBytes)
        var freed = 0L
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= safeTarget) break
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                total -= len
                freed += len
            }
        }
        return freed
    }

    internal fun pruneTransientDir(
        dir: File,
        nowMs: Long,
        maxAgeMs: Long,
        recentGuardMs: Long,
        maxBytes: Long,
        targetBytes: Long,
    ): Long {
        if (!dir.exists() || !dir.isDirectory) return 0L
        val files = dir.walkTopDown()
            .filter { it.isFile && it.name != ".nomedia" }
            .toList()
        if (files.isEmpty()) return 0L

        var freed = 0L
        val remaining = mutableListOf<File>()
        for (file in files) {
            val ageMs = nowMs - file.lastModified()
            val canDelete = ageMs >= recentGuardMs
            if (canDelete && ageMs >= maxAgeMs) {
                val len = file.length()
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    freed += len
                    continue
                }
            }
            remaining += file
        }

        var total = remaining.sumOf { it.length() }
        if (total <= maxBytes) return freed

        val safeTarget = targetBytes.coerceIn(0L, maxBytes)
        val evictable = remaining
            .filter { (nowMs - it.lastModified()) >= recentGuardMs }
            .sortedBy { it.lastModified() }
        for (file in evictable) {
            if (total <= safeTarget) break
            val len = file.length()
            if (runCatching { file.delete() }.getOrDefault(false)) {
                total -= len
                freed += len
            }
        }
        return freed
    }

    private fun clearDirectoryContentsPreservingNomedia(dir: File) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles().orEmpty().forEach { entry ->
            if (entry.name == ".nomedia") return@forEach
            if (entry.isDirectory) {
                entry.deleteRecursively()
            } else {
                runCatching { entry.delete() }
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }
}
