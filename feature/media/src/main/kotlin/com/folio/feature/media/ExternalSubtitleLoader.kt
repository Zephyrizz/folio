package com.folio.feature.media

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.nio.charset.StandardCharsets

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

object ExternalSubtitleLoader {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val assOverrideRegex = Regex("""\{[^}]*\}""")
    private val htmlTagRegex = Regex("""<[^>]+>""")
    private val cueTimeLineRegex = Regex("""^\s*(?:\d+:)?\d{1,2}:\d{2}(?:[.,]\d{1,3})?\s*-->\s*(?:\d+:)?\d{1,2}:\d{2}(?:[.,]\d{1,3})?""")

    suspend fun loadFromUrl(okHttpClient: OkHttpClient, url: String): List<SubtitleCue> = withContext(Dispatchers.IO) {
        if (!url.startsWith("https://")) return@withContext emptyList()
        runCatching {
            val req = Request.Builder().url(url).get().build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val bytes = resp.body?.bytes() ?: return@use emptyList()
                parseSubtitleContent(String(bytes, StandardCharsets.UTF_8))
            }
        }.getOrDefault(emptyList())
    }

    fun parseSubtitleContent(rawText: String): List<SubtitleCue> {
        val cleaned = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
        if (cleaned.isBlank()) return emptyList()

        return when {
            cleaned.contains("[Events]", ignoreCase = true) || cleaned.contains("Dialogue:", ignoreCase = true) -> parseAssSubtitles(cleaned)
            cleaned.startsWith("{") || cleaned.startsWith("[") -> parseJsonSubtitles(cleaned)
            else -> parseVttOrSrtSubtitles(cleaned)
        }
            .filter { it.text.isNotBlank() && it.endMs >= it.startMs }
            .sortedBy { it.startMs }
    }

    fun activeSubtitleText(cues: List<SubtitleCue>, positionMs: Long): String? {
        if (cues.isEmpty()) return null
        val matched = cues.filter { positionMs in it.startMs..it.endMs }
        if (matched.isEmpty()) return null
        return matched.joinToString("\n") { it.text }.takeIf { it.isNotBlank() }
    }

    private fun parseJsonSubtitles(raw: String): List<SubtitleCue> {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return emptyList()
        val arr = when (root) {
            is JsonArray -> root
            is JsonObject -> (root["body"] as? JsonArray)
                ?: (root["subtitles"] as? JsonArray)
                ?: (root["cues"] as? JsonArray)
                ?: (root["list"] as? JsonArray)
                ?: ((root["data"] as? JsonObject)?.let { d ->
                    (d["body"] as? JsonArray) ?: (d["subtitles"] as? JsonArray) ?: (d["list"] as? JsonArray)
                })
                ?: (root["data"] as? JsonArray)
            else -> null
        } ?: return emptyList()

        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val rawStart = obj.numOrNull("from")
                ?: obj.numOrNull("start")
                ?: obj.numOrNull("start_time")
                ?: obj.numOrNull("begin")
                ?: return@mapNotNull null
            val rawEnd = obj.numOrNull("to")
                ?: obj.numOrNull("end")
                ?: obj.numOrNull("end_time")
                ?: return@mapNotNull null
            val rawContent = obj.str("content")
                ?: obj.str("text")
                ?: obj.str("line")
                ?: return@mapNotNull null
            val isExplicitMs = obj.containsKey("start_ms") || obj.containsKey("startMs")
            val startMs = toMillis(rawStart, forceMs = isExplicitMs)
            val endMs = toMillis(rawEnd, forceMs = isExplicitMs)
            val cleanText = cleanCueText(rawContent)
            if (cleanText.isBlank()) null else SubtitleCue(startMs = startMs, endMs = endMs, text = cleanText)
        }
    }

    private fun parseVttOrSrtSubtitles(raw: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        val lines = raw.lines()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.isBlank() ||
                line.startsWith("WEBVTT", ignoreCase = true) ||
                line.startsWith("NOTE", ignoreCase = true) ||
                line.startsWith("STYLE", ignoreCase = true) ||
                line.startsWith("REGION", ignoreCase = true)
            ) {
                if (line.startsWith("NOTE", ignoreCase = true) ||
                    line.startsWith("STYLE", ignoreCase = true) ||
                    line.startsWith("REGION", ignoreCase = true)
                ) {
                    while (i < lines.size && lines[i].isNotBlank()) i++
                }
                i++
                continue
            }
            if (!cueTimeLineRegex.containsMatchIn(line)) {
                i++
                continue
            }
            val parts = line.split("-->", limit = 2)
            val startStr = parts[0].trim()
            val endStr = parts.getOrNull(1)?.trim()?.substringBefore(' ')?.substringBefore('\t').orEmpty()
            val startMs = parseTimestampMs(startStr)
            val endMs = parseTimestampMs(endStr)
            i++
            val textLines = mutableListOf<String>()
            while (i < lines.size && lines[i].isNotBlank()) {
                textLines += lines[i]
                i++
            }
            if (startMs != null && endMs != null) {
                val cueText = cleanCueText(textLines.joinToString("\n"))
                if (cueText.isNotBlank()) {
                    cues += SubtitleCue(startMs = startMs, endMs = endMs, text = cueText)
                }
            }
        }
        return cues
    }

    private fun parseAssSubtitles(raw: String): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var formatFields: List<String>? = null
        raw.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("Format:", ignoreCase = true)) {
                formatFields = line.substringAfter(':').split(',').map { it.trim().lowercase() }
            } else if (line.startsWith("Dialogue:", ignoreCase = true)) {
                val body = line.substringAfter(':')
                val fields = formatFields ?: listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
                val maxParts = fields.size.coerceAtLeast(10)
                val cols = body.split(',', limit = maxParts)
                val startIdx = fields.indexOf("start").takeIf { it >= 0 } ?: 1
                val endIdx = fields.indexOf("end").takeIf { it >= 0 } ?: 2
                val textIdx = fields.indexOf("text").takeIf { it >= 0 } ?: (maxParts - 1)
                val startMs = cols.getOrNull(startIdx)?.trim()?.let(::parseAssTimestampMs)
                val endMs = cols.getOrNull(endIdx)?.trim()?.let(::parseAssTimestampMs)
                val rawCue = cols.getOrNull(textIdx).orEmpty()
                    .replace("\\N", "\n")
                    .replace("\\n", "\n")
                    .replace(assOverrideRegex, "")
                val cleanText = cleanCueText(rawCue)
                if (startMs != null && endMs != null && cleanText.isNotBlank()) {
                    cues += SubtitleCue(startMs = startMs, endMs = endMs, text = cleanText)
                }
            }
        }
        return cues
    }

    private fun parseTimestampMs(raw: String): Long? {
        val clean = raw.trim().replace(',', '.')
        val secPartSplit = clean.split('.')
        val hmsParts = secPartSplit[0].split(':')
        val millis = secPartSplit.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
        return when (hmsParts.size) {
            3 -> {
                val h = hmsParts[0].toLongOrNull() ?: return null
                val m = hmsParts[1].toLongOrNull() ?: return null
                val s = hmsParts[2].toLongOrNull() ?: return null
                ((h * 3600L) + (m * 60L) + s) * 1000L + millis
            }
            2 -> {
                val m = hmsParts[0].toLongOrNull() ?: return null
                val s = hmsParts[1].toLongOrNull() ?: return null
                ((m * 60L) + s) * 1000L + millis
            }
            else -> null
        }
    }

    private fun parseAssTimestampMs(raw: String): Long? {
        val clean = raw.trim()
        val dotSplit = clean.split('.')
        val hms = dotSplit[0].split(':')
        if (hms.size != 3) return null
        val h = hms[0].toLongOrNull() ?: return null
        val m = hms[1].toLongOrNull() ?: return null
        val s = hms[2].toLongOrNull() ?: return null
        val cs = dotSplit.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0L
        return ((h * 3600L) + (m * 60L) + s) * 1000L + cs * 10L
    }

    private fun toMillis(value: Double, forceMs: Boolean): Long {
        if (forceMs) return value.toLong()
        return (value * 1000.0).toLong()
    }

    private fun cleanCueText(raw: String): String {
        return raw
            .replace(htmlTagRegex, "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    private fun JsonObject.numOrNull(key: String): Double? =
        runCatching { this[key]?.jsonPrimitive?.doubleOrNull }.getOrNull()

    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.content }.getOrNull()
}
