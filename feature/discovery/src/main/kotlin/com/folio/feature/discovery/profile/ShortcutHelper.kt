package com.folio.feature.discovery.profile

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder

object ShortcutHelper {

    suspend fun pinProfileShortcut(
        context: Context,
        okHttpClient: OkHttpClient,
        uid: String,
        screenName: String,
        avatarUrl: String,
    ): Result<String> {
        val deepLink = "folio://profile?uid=${URLEncoder.encode(uid, "UTF-8")}" +
            "&screenName=${URLEncoder.encode(screenName, "UTF-8")}"
        return pinShortcut(
            context = context,
            okHttpClient = okHttpClient,
            shortcutId = "profile_$uid",
            shortLabel = screenName.ifBlank { "微博主页" },
            deepLink = deepLink,
            avatarUrl = avatarUrl,
        )
    }

    suspend fun pinSuperTopicShortcut(
        context: Context,
        okHttpClient: OkHttpClient,
        containerId: String,
        title: String,
        avatarUrl: String,
    ): Result<String> {
        val deepLink = "folio://supertopic?containerId=${URLEncoder.encode(containerId, "UTF-8")}" +
            "&title=${URLEncoder.encode(title, "UTF-8")}"
        return pinShortcut(
            context = context,
            okHttpClient = okHttpClient,
            shortcutId = "supertopic_$containerId",
            shortLabel = "#$title#",
            deepLink = deepLink,
            avatarUrl = avatarUrl,
        )
    }

    private suspend fun pinShortcut(
        context: Context,
        okHttpClient: OkHttpClient,
        shortcutId: String,
        shortLabel: String,
        deepLink: String,
        avatarUrl: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
                error("当前桌面启动器不支持固定快捷方式")
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).apply {
                setPackage(context.packageName)
            }
            val iconBmp = if (avatarUrl.startsWith("https://")) {
                loadCircularBitmap(okHttpClient, avatarUrl)
            } else {
                null
            }
            val icon = if (iconBmp != null) {
                IconCompat.createWithBitmap(iconBmp)
            } else {
                IconCompat.createWithResource(context, context.applicationInfo.icon)
            }
            val info = ShortcutInfoCompat.Builder(context, shortcutId)
                .setShortLabel(shortLabel.take(24))
                .setLongLabel(shortLabel.take(40))
                .setIcon(icon)
                .setIntent(intent)
                .build()
            val requested = ShortcutManagerCompat.requestPinShortcut(context, info, null)
            if (!requested) {
                error("系统未能创建桌面快捷方式")
            }
            "已请求将「$shortLabel」添加到桌面"
        }
    }

    private fun loadCircularBitmap(okHttpClient: OkHttpClient, url: String): Bitmap? {
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val bytes = resp.body?.bytes() ?: return@use null
                val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                val size = 192
                val scaled = Bitmap.createScaledBitmap(raw, size, size, true)
                if (scaled !== raw) raw.recycle()
                val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(output)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val rect = Rect(0, 0, size, size)
                canvas.drawARGB(0, 0, 0, 0)
                canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
                paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
                canvas.drawBitmap(scaled, rect, rect, paint)
                scaled.recycle()
                output
            }
        }.getOrNull()
    }
}
