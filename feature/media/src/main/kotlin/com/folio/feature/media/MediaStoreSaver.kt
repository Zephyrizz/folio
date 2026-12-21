package com.folio.feature.media

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface MediaSaveOutcome {
    data class Saved(val displayName: String) : MediaSaveOutcome
    data class AlreadyExists(val displayName: String) : MediaSaveOutcome
}

/**
 * Saves images, GIFs, LivePhoto dynamic videos, videos, and long-image share cards
 * into `Pictures/FolioMedia` / `Movies/FolioMedia` via `MediaStore` (`IS_PENDING`)
 * without requesting legacy `WRITE_EXTERNAL_STORAGE`.
 */
object MediaStoreSaver {

    private const val MEDIA_FOLDER_NAME = "FolioMedia"
    private const val SAVED_INDEX_PREFS = "folio_saved_media_index"
    private val dmFidQueryRegex = Regex("""[?&]fid=([^&]+)""", RegexOption.IGNORE_CASE)

    private val sinaimgBucketRegex = Regex(
        """^(https?://[A-Za-z0-9.\-]*sinaimg\.cn/)(?:thumb\d+|thumbnail|bmiddle|small|square|mw\d+|orj\d+|large|oslarge|woriginal|wap\d+|crop\.[^/]+|middle|original|largest)/""",
        RegexOption.IGNORE_CASE,
    )

    fun buildOriginalImageCandidates(item: WeiboMediaItem): List<String> {
        fun normalizeHttps(raw: String): String {
            val trimmed = raw.trim()
            return when {
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("http://", ignoreCase = true) -> "https://${trimmed.substring(7)}"
                else -> trimmed
            }
        }

        val primary = normalizeHttps(item.originalUrl)
        val large = normalizeHttps(item.largeUrl)
        val thumb = normalizeHttps(item.thumbnailUrl)
        val sinaimgSeed = listOf(primary, large, thumb)
            .firstOrNull { it.isNotBlank() && sinaimgBucketRegex.containsMatchIn(it) }

        val candidates = linkedSetOf<String>()
        if (sinaimgSeed != null) {
            if (item.type == WeiboMediaType.GIF) {
                candidates += sinaimgBucketRegex.replace(sinaimgSeed) { m -> "${m.groupValues[1]}large/" }
            } else {
                candidates += sinaimgBucketRegex.replace(sinaimgSeed) { m -> "${m.groupValues[1]}large/" }
                candidates += sinaimgBucketRegex.replace(sinaimgSeed) { m -> "${m.groupValues[1]}woriginal/" }
                candidates += sinaimgBucketRegex.replace(sinaimgSeed) { m -> "${m.groupValues[1]}mw2000/" }
            }
        }
        fun addSafeFallback(url: String) {
            if (url.isNotBlank() && !url.contains("/oslarge/", ignoreCase = true)) {
                candidates += url
            }
        }
        addSafeFallback(primary)
        addSafeFallback(large)
        addSafeFallback(thumb)
        return candidates.toList()
    }

    internal fun buildImageDedupKey(item: WeiboMediaItem): String {
        fun normalizeHttps(raw: String): String {
            val trimmed = raw.trim()
            return when {
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("http://", ignoreCase = true) -> "https://${trimmed.substring(7)}"
                else -> trimmed
            }
        }

        val urls = listOf(item.originalUrl, item.largeUrl, item.thumbnailUrl)
            .map(::normalizeHttps)
            .filter { it.isNotBlank() }

        val sinaimgSeed = urls.firstOrNull { sinaimgBucketRegex.containsMatchIn(it) }
        if (sinaimgSeed != null) {
            val filePart = sinaimgBucketRegex.replace(sinaimgSeed, "")
                .substringBefore('?')
                .substringBefore('#')
                .trim()
                .lowercase()
            if (filePart.isNotBlank()) {
                return "sinaimg:$filePart"
            }
        }

        val dmSeed = urls.firstOrNull { it.contains("msget", ignoreCase = true) && dmFidQueryRegex.containsMatchIn(it) }
        if (dmSeed != null) {
            val fid = dmFidQueryRegex.find(dmSeed)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (fid.isNotBlank()) {
                return "dm_fid:$fid"
            }
        }

        val fallback = urls.firstOrNull()?.substringBefore('#')
            ?: item.id.trim()
        return "url:$fallback"
    }

    internal fun buildDeterministicImageFileName(bytes: ByteArray, ext: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val hex16 = buildString(16) {
            for (i in 0 until 8) {
                val b = digest[i].toInt() and 0xFF
                append("0123456789abcdef"[b ushr 4])
                append("0123456789abcdef"[b and 0x0F])
            }
        }
        val safeExt = ext.trim().lowercase().ifBlank { "jpg" }
        return "Folio_$hex16.$safeExt"
    }

    suspend fun saveOriginalImageWithOutcome(
        context: Context,
        okHttpClient: OkHttpClient,
        item: WeiboMediaItem,
    ): Result<MediaSaveOutcome> = withContext(Dispatchers.IO) {
        val candidates = buildOriginalImageCandidates(item)
        if (candidates.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("图片地址为空"))
        }

        val prefs = context.applicationContext.getSharedPreferences(SAVED_INDEX_PREFS, Context.MODE_PRIVATE)
        val dedupKey = buildImageDedupKey(item)
        val indexedUri = prefs.getString(dedupKey, null)
        if (!indexedUri.isNullOrBlank()) {
            val existingName = isMediaUriStillPresent(context, indexedUri)
            if (!existingName.isNullOrBlank()) {
                return@withContext Result.success(MediaSaveOutcome.AlreadyExists(existingName))
            } else {
                prefs.edit().remove(dedupKey).apply()
            }
        }

        val isGif = item.type == WeiboMediaType.GIF
        var lastError: Throwable? = null
        for (candidateUrl in candidates) {
            try {
                val bytes = downloadBytes(okHttpClient, candidateUrl, requireImage = true)
                val ext = detectImageExtension(bytes = bytes, url = candidateUrl, isGifHint = isGif)
                val mime = when (ext) {
                    "gif" -> "image/gif"
                    "png" -> "image/png"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                val displayName = buildDeterministicImageFileName(bytes = bytes, ext = ext)
                val existingUri = findExistingImageByDisplayName(context, displayName)
                if (existingUri != null) {
                    prefs.edit().putString(dedupKey, existingUri.toString()).apply()
                    return@withContext Result.success(MediaSaveOutcome.AlreadyExists(displayName))
                }
                val savedUri = insertMediaBytes(
                    context = context,
                    collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    relativePath = "${Environment.DIRECTORY_PICTURES}/$MEDIA_FOLDER_NAME",
                    displayName = displayName,
                    mimeType = mime,
                    bytes = bytes,
                )
                prefs.edit().putString(dedupKey, savedUri.toString()).apply()
                return@withContext Result.success(MediaSaveOutcome.Saved(displayName))
            } catch (t: Throwable) {
                lastError = t
            }
        }
        Result.failure(lastError ?: IllegalStateException("保存失败"))
    }

    suspend fun saveImageWithOutcome(
        context: Context,
        okHttpClient: OkHttpClient,
        item: WeiboMediaItem,
        preferredUrl: String,
        saveOriginal: Boolean,
    ): Result<MediaSaveOutcome> {
        if (saveOriginal) {
            return saveOriginalImageWithOutcome(context, okHttpClient, item)
        }
        return withContext(Dispatchers.IO) {
            val candidates = listOf(preferredUrl, item.thumbnailUrl, item.largeUrl)
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (candidates.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("图片地址为空"))
            }

            val prefs = context.applicationContext.getSharedPreferences(SAVED_INDEX_PREFS, Context.MODE_PRIVATE)
            val dedupKey = "${buildImageDedupKey(item)}:preview"
            val indexedUri = prefs.getString(dedupKey, null)
            if (!indexedUri.isNullOrBlank()) {
                val existingName = isMediaUriStillPresent(context, indexedUri)
                if (!existingName.isNullOrBlank()) {
                    return@withContext Result.success(MediaSaveOutcome.AlreadyExists(existingName))
                } else {
                    prefs.edit().remove(dedupKey).apply()
                }
            }

            val isGif = item.type == WeiboMediaType.GIF
            var lastError: Throwable? = null
            for (candidateUrl in candidates) {
                try {
                    val bytes = downloadBytes(okHttpClient, candidateUrl, requireImage = true)
                    val ext = detectImageExtension(bytes = bytes, url = candidateUrl, isGifHint = isGif)
                    val mime = when (ext) {
                        "gif" -> "image/gif"
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                    val displayName = buildDeterministicImageFileName(bytes = bytes, ext = ext)
                    val existingUri = findExistingImageByDisplayName(context, displayName)
                    if (existingUri != null) {
                        prefs.edit().putString(dedupKey, existingUri.toString()).apply()
                        return@withContext Result.success(MediaSaveOutcome.AlreadyExists(displayName))
                    }
                    val savedUri = insertMediaBytes(
                        context = context,
                        collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        relativePath = "${Environment.DIRECTORY_PICTURES}/$MEDIA_FOLDER_NAME",
                        displayName = displayName,
                        mimeType = mime,
                        bytes = bytes,
                    )
                    prefs.edit().putString(dedupKey, savedUri.toString()).apply()
                    return@withContext Result.success(MediaSaveOutcome.Saved(displayName))
                } catch (t: Throwable) {
                    lastError = t
                }
            }
            Result.failure(lastError ?: IllegalStateException("保存失败"))
        }
    }

    suspend fun saveOriginalImageToGallery(
        context: Context,
        okHttpClient: OkHttpClient,
        item: WeiboMediaItem,
    ): Result<String> {
        return saveOriginalImageWithOutcome(
            context = context,
            okHttpClient = okHttpClient,
            item = item,
        ).map { outcome ->
            when (outcome) {
                is MediaSaveOutcome.Saved -> outcome.displayName
                is MediaSaveOutcome.AlreadyExists -> outcome.displayName
            }
        }
    }

    suspend fun saveImageToGallery(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        isGif: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = downloadBytes(okHttpClient, url, requireImage = true)
            val ext = detectImageExtension(bytes = bytes, url = url, isGifHint = isGif)
            val mime = when (ext) {
                "gif" -> "image/gif"
                "png" -> "image/png"
                "webp" -> "image/webp"
                else -> "image/jpeg"
            }
            val displayName = "Folio_${System.currentTimeMillis()}.$ext"
            insertMediaBytes(
                context = context,
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                relativePath = "${Environment.DIRECTORY_PICTURES}/$MEDIA_FOLDER_NAME",
                displayName = displayName,
                mimeType = mime,
                bytes = bytes,
            )
            displayName
        }
    }

    suspend fun saveVideoToGallery(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        filenamePrefix: String = "Folio_Video",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = downloadBytes(okHttpClient, url)
            val displayName = "${filenamePrefix}_${System.currentTimeMillis()}.mp4"
            insertMediaBytes(
                context = context,
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                relativePath = "${Environment.DIRECTORY_MOVIES}/$MEDIA_FOLDER_NAME",
                displayName = displayName,
                mimeType = "video/mp4",
                bytes = bytes,
            )
            displayName
        }
    }

    suspend fun saveBitmapToGallery(
        context: Context,
        bitmap: Bitmap,
        filenamePrefix: String = "Folio_Card",
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = "${filenamePrefix}_${System.currentTimeMillis()}.png"
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$MEDIA_FOLDER_NAME")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建相册媒体记录")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)) { "图片编码失败" }
                } ?: error("无法写入相册文件")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                uri
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
        }
    }

    suspend fun exportShareFileUri(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        mimeType: String,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = downloadBytes(okHttpClient, url)
            val ext = when {
                mimeType.contains("gif") -> "gif"
                mimeType.contains("mp4") || mimeType.contains("video") -> "mp4"
                mimeType.contains("png") -> "png"
                else -> "jpg"
            }
            val shareDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val target = File(shareDir, "share_${System.currentTimeMillis()}.$ext")
            target.writeBytes(bytes)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        }
    }

    suspend fun saveBitmapForShare(
        context: Context,
        bitmap: Bitmap,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val shareDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val target = File(shareDir, "card_${System.currentTimeMillis()}.png")
            target.outputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)) { "分享图片导出失败" }
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        }
    }

    private fun detectImageExtension(bytes: ByteArray, url: String, isGifHint: Boolean): String {
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte()
        ) {
            return "gif"
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return "png"
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return "webp"
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return "jpg"
        }
        return when {
            isGifHint || url.contains(".gif", ignoreCase = true) -> "gif"
            url.substringBefore('?').endsWith(".png", ignoreCase = true) -> "png"
            url.substringBefore('?').endsWith(".webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
    }

    private fun isMediaUriStillPresent(context: Context, uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val projection = arrayOf(MediaStore.MediaColumns.DISPLAY_NAME)
        val selectionParts = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selectionParts += "${MediaStore.MediaColumns.IS_PENDING} = 0"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selectionParts += "${MediaStore.MediaColumns.IS_TRASHED} = 0"
        }
        val selection = selectionParts.joinToString(" AND ").ifBlank { null }
        return runCatching {
            context.contentResolver.query(uri, projection, selection, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun findExistingImageByDisplayName(context: Context, displayName: String): Uri? {
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val selectionParts = mutableListOf("${MediaStore.Images.Media.DISPLAY_NAME} = ?")
        val selectionArgs = mutableListOf(displayName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selectionParts += "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            selectionArgs += "${Environment.DIRECTORY_PICTURES}/$MEDIA_FOLDER_NAME%"
            selectionParts += "${MediaStore.Images.Media.IS_PENDING} = 0"
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selectionParts += "${MediaStore.Images.Media.IS_TRASHED} = 0"
        }
        val selection = selectionParts.joinToString(" AND ")
        return runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs.toTypedArray(),
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    ContentUris.withAppendedId(collection, id)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun insertMediaBytes(
        context: Context,
        collection: Uri,
        relativePath: String,
        displayName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(collection, values) ?: error("无法写入系统相册")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("无法打开相册输出流")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            return uri
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            throw t
        }
    }

    internal fun downloadBytes(
        okHttpClient: OkHttpClient,
        url: String,
        requireImage: Boolean = false,
    ): ByteArray {
        val safeUrl = when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://", ignoreCase = true) -> "https://${url.substring(7)}"
            else -> url
        }
        val req = Request.Builder().url(safeUrl).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
            if (requireImage) {
                val contentType = resp.header("Content-Type")?.lowercase()?.substringBefore(';')?.trim()
                if (!contentType.isNullOrBlank() &&
                    !contentType.startsWith("image/") &&
                    contentType != "application/octet-stream"
                ) {
                    error("响应非图片内容 ($contentType)")
                }
            }
            val bytes = resp.body?.bytes() ?: error("响应体为空")
            if (bytes.isEmpty()) error("响应体为空")
            return bytes
        }
    }
}
