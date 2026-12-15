package com.folio.feature.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/**
 * Saves images, GIFs, LivePhoto dynamic videos, videos, and long-image share cards
 * into `Pictures/Folio` / `Movies/Folio` via `MediaStore` (`IS_PENDING`)
 * without requesting legacy `WRITE_EXTERNAL_STORAGE`.
 */
object MediaStoreSaver {

    suspend fun saveImageToGallery(
        context: Context,
        okHttpClient: OkHttpClient,
        url: String,
        isGif: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = downloadBytes(okHttpClient, url)
            val ext = when {
                isGif || url.contains(".gif", ignoreCase = true) -> "gif"
                url.substringBefore('?').endsWith(".png", ignoreCase = true) -> "png"
                url.substringBefore('?').endsWith(".webp", ignoreCase = true) -> "webp"
                else -> "jpg"
            }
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
                relativePath = "${Environment.DIRECTORY_PICTURES}/Folio",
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
                relativePath = "${Environment.DIRECTORY_MOVIES}/Folio",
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
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Folio")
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

    internal fun downloadBytes(okHttpClient: OkHttpClient, url: String): ByteArray {
        val safeUrl = when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://") -> "https://${url.removePrefix("http://")}"
            else -> url
        }
        val req = Request.Builder().url(safeUrl).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
            return resp.body?.bytes() ?: error("响应体为空")
        }
    }
}
