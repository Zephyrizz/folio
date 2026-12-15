package com.folio.feature.composer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

/**
 * Copies Photo Picker / external share `content://` URIs into app-private storage (`filesDir/composer_drafts/`)
 * with a `.nomedia` marker so drafts and scheduled posts never fail from expired temporary URI grants.
 */
object ComposerMediaStorage {

    private const val DIR_NAME = "composer_drafts"
    private const val MAX_UPLOAD_EDGE_PX = 2560

    fun draftDir(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) {
            runCatching { nomedia.createNewFile() }
        }
        return dir
    }

    suspend fun copyUriToDraftMedia(context: Context, uri: Uri): ComposerMediaItem? =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val detectedMime = resolver.getType(uri)?.lowercase()
                ?: guessMimeFromUri(uri)
                ?: "image/jpeg"
            val ext = extensionForMime(detectedMime)
            val id = UUID.randomUUID().toString()
            val outFile = File(draftDir(context), "media_${System.currentTimeMillis()}_${id.take(8)}.$ext")

            val copied = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } != null
            }.getOrDefault(false)

            if (!copied || !outFile.exists() || outFile.length() == 0L) {
                runCatching { outFile.delete() }
                return@withContext null
            }

            inspectLocalMediaFile(id = id, file = outFile, mimeType = detectedMime)
        }

    fun inspectLocalMediaFile(
        id: String = UUID.randomUUID().toString(),
        file: File,
        mimeType: String,
    ): ComposerMediaItem {
        val lowerMime = mimeType.lowercase()
        val isVideo = lowerMime.startsWith("video/")
        val isGif = lowerMime == "image/gif" || file.extension.equals("gif", ignoreCase = true)

        if (isVideo) {
            var durationMs = 0L
            var width = 0
            var height = 0
            runCatching {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(file.absolutePath)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                retriever.release()
            }
            return ComposerMediaItem(
                id = id,
                localPath = file.absolutePath,
                mimeType = lowerMime,
                type = ComposerMediaType.VIDEO,
                durationMs = durationMs,
                width = width,
                height = height,
            )
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val width = bounds.outWidth.coerceAtLeast(0)
        val height = bounds.outHeight.coerceAtLeast(0)

        val mediaType = when {
            isGif -> ComposerMediaType.GIF
            isMotionPhotoFile(file) -> ComposerMediaType.LIVE_PHOTO
            else -> ComposerMediaType.IMAGE
        }

        return ComposerMediaItem(
            id = id,
            localPath = file.absolutePath,
            mimeType = lowerMime,
            type = mediaType,
            width = width,
            height = height,
        )
    }

    /**
     * Checks JPEG/XMP header bytes for Android/Pixel MotionPhoto or Xiaomi/Oppo MicroVideo tags
     * without loading the entire file into memory.
     */
    private fun isMotionPhotoFile(file: File): Boolean {
        if (!file.exists() || file.length() < 64) return false
        return runCatching {
            val probeBytes = ByteArray(minOf(file.length(), 65_536L).toInt())
            file.inputStream().use { it.read(probeBytes) }
            val text = String(probeBytes, Charsets.ISO_8859_1)
            text.contains("MotionPhoto", ignoreCase = true) ||
                text.contains("MicroVideo", ignoreCase = true)
        }.getOrDefault(false)
    }

    suspend fun prepareUploadImageBytes(
        filePath: String,
        mimeType: String,
    ): Pair<ByteArray, String>? = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return@withContext null

        val lowerMime = mimeType.lowercase()
        if (lowerMime == "image/gif" || file.extension.equals("gif", ignoreCase = true)) {
            return@withContext runCatching {
                file.readBytes() to "image/gif"
            }.getOrNull()
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return@withContext runCatching { file.readBytes() to lowerMime }.getOrNull()
        }

        val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_UPLOAD_EDGE_PX)
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@withContext null
        val rotated = applyExifOrientation(file.absolutePath, decoded)
        val scaled = scaleDownIfNeeded(rotated, MAX_UPLOAD_EDGE_PX)

        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
        if (scaled !== rotated) scaled.recycle()
        if (rotated !== decoded) rotated.recycle()
        decoded.recycle()

        out.toByteArray() to "image/jpeg"
    }

    fun cleanupDraftFiles(items: List<ComposerMediaItem>) {
        items.forEach { item ->
            runCatching {
                val f = File(item.localPath)
                if (f.exists() && f.parentFile?.name == DIR_NAME) {
                    f.delete()
                }
            }
        }
    }

    suspend fun extractVideoCoverBytes(videoPath: String): Pair<ByteArray, String>? =
        withContext(Dispatchers.IO) {
            val file = File(videoPath)
            if (!file.exists() || file.length() == 0L) return@withContext null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                    ?: return@withContext null
                val scaled = scaleDownIfNeeded(frame, 1280)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 86, out)
                if (scaled !== frame) scaled.recycle()
                frame.recycle()
                out.toByteArray() to "image/jpeg"
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    suspend fun pruneOrphanedFiles(
        context: Context,
        referencedPaths: Set<String>,
        minAgeMs: Long = 3_600_000L,
    ): Int = withContext(Dispatchers.IO) {
        val dir = draftDir(context)
        val now = System.currentTimeMillis()
        var deleted = 0
        dir.listFiles()?.forEach { file ->
            if (!file.isFile || file.name == ".nomedia") return@forEach
            val path = file.absolutePath
            val age = now - file.lastModified()
            if (path !in referencedPaths && age >= minAgeMs) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    deleted++
                }
            }
        }
        deleted
    }

    fun createEditedOutputFile(context: Context): File {
        return File(draftDir(context), "edited_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
    }

    fun formatDuration(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return "%d:%02d".format(min, sec)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
        var inSampleSize = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= maxEdge) {
            longest /= 2
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(path: String, bitmap: Bitmap): Bitmap {
        val orientation = runCatching {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun guessMimeFromUri(uri: Uri): String? {
        val ext = MimeTypeMap.getFileExtensionFromUrl(uri.toString())?.lowercase().orEmpty()
        return if (ext.isNotBlank()) MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) else null
    }

    private fun extensionForMime(mime: String): String {
        return when (mime.lowercase()) {
            "image/gif" -> "gif"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "video/mp4" -> "mp4"
            "video/quicktime" -> "mov"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "jpg"
        }
    }
}
