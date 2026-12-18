package com.folio.core.network

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Formats Weibo timestamps into user-friendly relative strings:
 * - Within 1 minute: `刚刚`
 * - Within 1 hour: `x分钟前`
 * - Same calendar day: `今天xx:xx`
 * - Yesterday: `昨天xx:xx`
 * - Day before yesterday: `前天xx:xx`
 * - Older (same year): `MM-dd`
 * - Older (previous year): `yyyy-MM-dd`
 */
object WeiboTimeFormatter {
    private val weiboRfcFormatter = DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss Z yyyy", Locale.ENGLISH)
    private val weiboRfcSingleDayFormatter = DateTimeFormatter.ofPattern("EEE MMM d HH:mm:ss Z yyyy", Locale.ENGLISH)
    private val isoSpaceFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH)

    fun parseWeiboEpochMillis(raw: String, fallbackZone: ZoneId = ZoneId.systemDefault()): Long? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        // Already localized / relative string from m.weibo.cn
        if (trimmed.contains("刚刚") || trimmed.contains("分钟前") || trimmed.contains("小时前") ||
            trimmed.contains("今天") || trimmed.contains("昨天") || trimmed.contains("前天")
        ) {
            return null
        }
        runCatching {
            return ZonedDateTime.parse(trimmed, weiboRfcFormatter).toInstant().toEpochMilli()
        }
        runCatching {
            return ZonedDateTime.parse(trimmed, weiboRfcSingleDayFormatter).toInstant().toEpochMilli()
        }
        runCatching {
            return ZonedDateTime.parse(trimmed).toInstant().toEpochMilli()
        }
        runCatching {
            return LocalDateTime.parse(trimmed, isoSpaceFormatter).atZone(fallbackZone).toInstant().toEpochMilli()
        }
        return null
    }

    fun formatRelativeTime(
        epochMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val postTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
        val diffSeconds = ChronoUnit.SECONDS.between(postTime, now)
        if (diffSeconds in -300 until 60) {
            return "刚刚"
        }
        if (diffSeconds in 60 until 3600) {
            return "${diffSeconds / 60}分钟前"
        }
        val daysBetween = ChronoUnit.DAYS.between(postTime.toLocalDate(), now.toLocalDate())
        val hhmm = "%02d:%02d".format(Locale.US, postTime.hour, postTime.minute)
        return when {
            daysBetween == 0L -> "今天$hhmm"
            daysBetween == 1L -> "昨天$hhmm"
            daysBetween == 2L -> "前天$hhmm"
            postTime.year == now.year -> "%02d-%02d".format(Locale.US, postTime.monthValue, postTime.dayOfMonth)
            else -> "%04d-%02d-%02d".format(Locale.US, postTime.year, postTime.monthValue, postTime.dayOfMonth)
        }
    }

    fun formatWeiboCreatedAt(
        raw: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val epoch = parseWeiboEpochMillis(raw, zoneId)
        return if (epoch != null) formatRelativeTime(epoch, nowMillis, zoneId) else raw.trim()
    }

    fun formatExactDateTime(
        raw: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val epoch = parseWeiboEpochMillis(raw, zoneId) ?: return raw.trim()
        val dt = Instant.ofEpochMilli(epoch).atZone(zoneId)
        return "%02d-%02d %02d:%02d".format(Locale.US, dt.monthValue, dt.dayOfMonth, dt.hour, dt.minute)
    }

    fun displayTime(
        epochMillis: Long,
        fallback: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        return displayTime(
            epochMillis = epochMillis,
            fallback = fallback,
            exactFormat = false,
            nowMillis = nowMillis,
            zoneId = zoneId,
        )
    }

    fun displayTime(
        epochMillis: Long,
        fallback: String,
        exactFormat: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        if (!exactFormat) {
            return if (epochMillis > 0L) {
                formatRelativeTime(epochMillis, nowMillis, zoneId)
            } else {
                fallback
            }
        }
        if (epochMillis > 0L) {
            val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
            val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
            return if (dt.year == now.year) {
                "%02d-%02d %02d:%02d".format(Locale.US, dt.monthValue, dt.dayOfMonth, dt.hour, dt.minute)
            } else {
                "%04d-%02d-%02d %02d:%02d".format(Locale.US, dt.year, dt.monthValue, dt.dayOfMonth, dt.hour, dt.minute)
            }
        }
        return formatExactDateTime(fallback, zoneId).ifBlank { fallback }
    }

    fun formatYearMonth(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String? {
        if (epochMillis <= 0L) return null
        val dt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return "${dt.year}年${dt.monthValue}月"
    }
}
