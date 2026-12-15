package com.folio.feature.timeline.detail

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.folio.core.network.WeiboStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.roundToInt

/**
 * Generates a crisp 1080px-wide shareable long-image card Bitmap for any [WeiboStatus].
 */
object LongImageCardGenerator {

    suspend fun generate(
        status: WeiboStatus,
        okHttpClient: OkHttpClient,
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            val cardWidth = 1080
            val pad = 56f
            val innerWidth = (cardWidth - pad * 2).toInt()

            val bgColor = Color.parseColor("#FAF9FD")
            val cardBgColor = Color.WHITE
            val primaryColor = Color.parseColor("#2B5EA7")
            val textPrimary = Color.parseColor("#1A1C1E")
            val textSecondary = Color.parseColor("#5F6368")
            val rtBgColor = Color.parseColor("#F1F3F8")

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textPrimary
                textSize = 42f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textSecondary
                textSize = 30f
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textPrimary
                textSize = 38f
            }
            val rtAuthorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryColor
                textSize = 34f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val rtBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textSecondary
                textSize = 34f
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textSecondary
                textSize = 26f
            }

            val bodyLayout = buildStaticLayout(
                status.textPlain.ifBlank { "(无正文内容)" },
                bodyPaint,
                innerWidth,
            )

            val rt = status.retweetedStatus
            val rtLayout = rt?.let {
                buildStaticLayout(it.textPlain.ifBlank { "(无正文)" }, rtBodyPaint, innerWidth - 48)
            }

            val mediaBitmaps = status.mediaItems.take(3).mapNotNull { item ->
                fetchBitmapScaled(okHttpClient, item.largeUrl.ifBlank { item.thumbnailUrl }, innerWidth)
            }

            var totalHeight = pad + 40f // top outer + inner padding
            totalHeight += 56f // author name
            totalHeight += 44f // meta + IP
            totalHeight += 28f
            totalHeight += bodyLayout.height + 24f

            if (rt != null && rtLayout != null) {
                totalHeight += 48f + rtLayout.height + 40f
            }

            mediaBitmaps.forEach { bmp ->
                val targetH = (innerWidth.toFloat() * bmp.height.toFloat() / bmp.width.coerceAtLeast(1)).roundToInt()
                totalHeight += targetH.coerceAtMost(900) + 20f
            }

            totalHeight += 80f + pad // footer + bottom pad
            val finalHeight = totalHeight.roundToInt().coerceIn(500, 7200)

            val out = Bitmap.createBitmap(cardWidth, finalHeight, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(bgColor)

            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBgColor }
            val cardRect = RectF(24f, 24f, cardWidth - 24f, finalHeight - 24f)
            canvas.drawRoundRect(cardRect, 28f, 28f, cardPaint)

            var y = pad + 20f
            canvas.drawText("@${status.user.screenName}", pad, y + 40f, titlePaint)
            y += 58f

            val metaLine = buildString {
                if (status.createdAt.isNotBlank()) append(status.createdAt)
                if (status.source.isNotBlank()) append(" · 来自 ${status.source}")
                status.regionName?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
            }
            if (metaLine.isNotBlank()) {
                canvas.drawText(metaLine, pad, y + 28f, metaPaint)
            }
            y += 54f

            canvas.save()
            canvas.translate(pad, y)
            bodyLayout.draw(canvas)
            canvas.restore()
            y += bodyLayout.height + 24f

            if (rt != null && rtLayout != null) {
                val rtBoxHeight = 56f + rtLayout.height + 32f
                val rtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = rtBgColor }
                canvas.drawRoundRect(RectF(pad, y, cardWidth - pad, y + rtBoxHeight), 18f, 18f, rtPaint)
                canvas.drawText("@${rt.user.screenName}", pad + 24f, y + 44f, rtAuthorPaint)
                canvas.save()
                canvas.translate(pad + 24f, y + 62f)
                rtLayout.draw(canvas)
                canvas.restore()
                y += rtBoxHeight + 24f
            }

            mediaBitmaps.forEach { bmp ->
                val targetH = (innerWidth.toFloat() * bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                    .roundToInt()
                    .coerceAtMost(900)
                val dst = RectF(pad, y, cardWidth - pad, y + targetH)
                canvas.drawBitmap(bmp, null, dst, null)
                bmp.recycle()
                y += targetH + 20f
            }

            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E0E3E7")
                strokeWidth = 2f
            }
            canvas.drawLine(pad, y + 8f, cardWidth - pad, y + 8f, dividerPaint)
            canvas.drawText("由 Folio 生成长图卡片 · 保留原作者署名与 IP 属地", pad, y + 48f, footerPaint)

            out
        }
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(8f, 1.12f)
            .setIncludePad(false)
            .build()
    }

    private fun fetchBitmapScaled(okHttpClient: OkHttpClient, url: String, maxWidth: Int): Bitmap? {
        if (url.isBlank()) return null
        return runCatching {
            val safe = if (url.startsWith("http://")) "https://${url.removePrefix("http://")}" else url
            val req = Request.Builder().url(safe).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / sample > maxWidth * 2) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            }
        }.getOrNull()
    }
}
