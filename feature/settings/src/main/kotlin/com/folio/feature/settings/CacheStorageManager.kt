package com.folio.feature.settings

import android.content.Context
import android.webkit.WebView
import coil3.SingletonImageLoader
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CacheBreakdown(
    val imageCacheBytes: Long = 0L,
    val webCacheBytes: Long = 0L,
    val composerOrphanBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = imageCacheBytes + webCacheBytes + composerOrphanBytes
}

/**
 * Precision cache storage inspector & cleaner.
 * Strictly protects Room database (`folio.db`), DataStore preferences, Tink keystore prefs,
 * WebView login cookies, and media files referenced by saved/scheduled drafts.
 */
object CacheStorageManager {
    private val imageCacheDirNames = listOf("image_cache", "coil3_disk_cache", "http_cache")
    private val webCacheDirNames = listOf("WebView", "org.chromium.android_webview")

    suspend fun inspectCache(
        context: Context,
        activeDraftMediaPaths: Set<String>,
    ): CacheBreakdown = withContext(Dispatchers.IO) {
        val cacheRoot = context.cacheDir
        val imageBytes = imageCacheDirNames.sumOf { dirSize(File(cacheRoot, it)) }
        val webBytes = webCacheDirNames.sumOf { dirSize(File(cacheRoot, it)) }
        val composerDir = File(context.filesDir, "composer_media")
        val orphanBytes = orphanFilesSize(composerDir, activeDraftMediaPaths)
        CacheBreakdown(
            imageCacheBytes = imageBytes,
            webCacheBytes = webBytes,
            composerOrphanBytes = orphanBytes,
        )
    }

    suspend fun clearCache(
        context: Context,
        activeDraftMediaPaths: Set<String>,
    ): Long {
        val before = inspectCache(context, activeDraftMediaPaths)

        withContext(Dispatchers.Main) {
            runCatching {
                val loader = SingletonImageLoader.get(context)
                loader.memoryCache?.clear()
            }
            runCatching {
                // Only clear HTTP/page cache; never touch CookieManager.
                val tempWebView = WebView(context)
                tempWebView.clearCache(true)
                tempWebView.destroy()
            }
        }

        withContext(Dispatchers.IO) {
            runCatching {
                SingletonImageLoader.get(context).diskCache?.clear()
            }
            val cacheRoot = context.cacheDir
            imageCacheDirNames.forEach { name ->
                File(cacheRoot, name).deleteRecursively()
            }
            webCacheDirNames.forEach { name ->
                File(cacheRoot, name).deleteRecursively()
            }
            val composerDir = File(context.filesDir, "composer_media")
            deleteOrphanFiles(composerDir, activeDraftMediaPaths)
        }

        val after = inspectCache(context, activeDraftMediaPaths)
        return (before.totalBytes - after.totalBytes).coerceAtLeast(0L)
    }

    internal fun dirSize(target: File): Long {
        if (!target.exists()) return 0L
        if (target.isFile) return target.length()
        return target.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }

    internal fun orphanFilesSize(composerDir: File, activeDraftMediaPaths: Set<String>): Long {
        if (!composerDir.exists() || !composerDir.isDirectory) return 0L
        val activeCanonical = activeDraftMediaPaths.mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }.toSet()
        return composerDir.listFiles().orEmpty()
            .filter { file ->
                if (!file.isFile) return@filter false
                val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
                canonical !in activeCanonical && file.absolutePath !in activeDraftMediaPaths
            }
            .sumOf { it.length() }
    }

    internal fun deleteOrphanFiles(composerDir: File, activeDraftMediaPaths: Set<String>): Long {
        if (!composerDir.exists() || !composerDir.isDirectory) return 0L
        val activeCanonical = activeDraftMediaPaths.mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }.toSet()
        var freed = 0L
        composerDir.listFiles().orEmpty().forEach { file ->
            if (!file.isFile) return@forEach
            val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
            if (canonical !in activeCanonical && file.absolutePath !in activeDraftMediaPaths) {
                val len = file.length()
                if (file.delete()) {
                    freed += len
                }
            }
        }
        return freed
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
