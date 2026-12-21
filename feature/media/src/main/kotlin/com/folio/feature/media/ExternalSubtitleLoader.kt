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
    private val latinWordRegex = Regex("""[A-Za-z]{2,}""")
    private val preservedLatinLanguages = setOf("fr", "de", "es", "pt", "vi", "it")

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

    /**
     * Infers the actual subtitle language from parsed cue text, correcting cases where
     * upstream metadata mislabels English ASR tracks as Chinese or Chinese translations as bilingual.
     */
    fun detectSubtitleLanguage(
        cues: List<SubtitleCue>,
        fallbackLanguage: String = "",
        fallbackLabel: String = "外挂字幕",
    ): Pair<String, String> {
        if (cues.isEmpty()) return fallbackLanguage to fallbackLabel

        var totalHan = 0
        var totalKana = 0
        var totalHangul = 0
        var totalCyrillic = 0
        var totalArabic = 0
        var totalThai = 0
        var totalLatinWords = 0

        var bilingualEnCues = 0
        var bilingualJaCues = 0
        var bilingualKoCues = 0
        var hanOnlyCues = 0
        var latinOnlyCues = 0

        for (cue in cues) {
            var hasKanaLine = false
            var hasHangulLine = false
            var hasHanOnlyLine = false
            var hasLatinDominantLine = false

            for (rawLine in cue.text.lines()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue

                var han = 0
                var kana = 0
                var hangul = 0
                var cyrillic = 0
                var arabic = 0
                var thai = 0

                for (ch in line) {
                    val code = ch.code
                    when {
                        code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF -> han++
                        code in 0x3040..0x309F || code in 0x30A0..0x30FF -> kana++
                        code in 0xAC00..0xD7AF || code in 0x1100..0x11FF -> hangul++
                        code in 0x0400..0x04FF -> cyrillic++
                        code in 0x0600..0x06FF -> arabic++
                        code in 0x0E00..0x0E7F -> thai++
                    }
                }
                val latinWords = latinWordRegex.findAll(line).count()

                totalHan += han
                totalKana += kana
                totalHangul += hangul
                totalCyrillic += cyrillic
                totalArabic += arabic
                totalThai += thai
                totalLatinWords += latinWords

                if (kana >= 1) hasKanaLine = true
                if (hangul >= 2) hasHangulLine = true
                if (han >= 2 && kana == 0 && hangul == 0 && latinWords <= han) {
                    hasHanOnlyLine = true
                }
                if (kana == 0 && hangul == 0 &&
                    ((han == 0 && latinWords >= 2) || (latinWords >= 4 && latinWords > han))
                ) {
                    hasLatinDominantLine = true
                }
            }

            if (hasHanOnlyLine && hasLatinDominantLine) bilingualEnCues++
            if (hasHanOnlyLine && hasKanaLine) bilingualJaCues++
            if (hasHanOnlyLine && hasHangulLine) bilingualKoCues++
            if (hasHanOnlyLine && !hasLatinDominantLine && !hasKanaLine && !hasHangulLine) hanOnlyCues++
            if (hasLatinDominantLine && !hasHanOnlyLine && !hasKanaLine && !hasHangulLine) latinOnlyCues++
        }

        val totalCues = cues.size
        val minBilingualCues = if (totalCues <= 2) 1 else 2

        return when {
            totalKana >= 3 && (totalKana * 10 >= (totalHan + totalKana) || totalKana >= 8) -> {
                if (bilingualJaCues >= minBilingualCues && bilingualJaCues * 5 >= totalCues) {
                    "zh-ja" to "中日双语"
                } else {
                    "ja" to "日文字幕"
                }
            }
            totalHangul >= 4 -> {
                if (bilingualKoCues >= minBilingualCues && bilingualKoCues * 5 >= totalCues) {
                    "zh-ko" to "中韩双语"
                } else {
                    "ko" to "韩文字幕"
                }
            }
            totalCyrillic >= 6 && totalHan == 0 -> "ru" to "俄文字幕"
            totalArabic >= 6 && totalHan == 0 -> "ar" to "阿文字幕"
            totalThai >= 6 && totalHan == 0 -> "th" to "泰文字幕"
            totalHan >= 4 && totalLatinWords >= 4 &&
                ((bilingualEnCues >= minBilingualCues && bilingualEnCues * 5 >= totalCues) ||
                    (hanOnlyCues >= 2 && latinOnlyCues >= 2 && minOf(hanOnlyCues, latinOnlyCues) * 6 >= totalCues)) -> {
                "zh-en" to "中英双语"
            }
            totalHan >= 2 && (totalHan >= totalLatinWords || hanOnlyCues >= latinOnlyCues) -> {
                if (fallbackLanguage == "zh-hant") {
                    "zh-hant" to "繁体中文"
                } else {
                    "zh" to "中文字幕"
                }
            }
            totalLatinWords >= 2 && totalHan == 0 -> {
                if (fallbackLanguage in preservedLatinLanguages) {
                    fallbackLanguage to fallbackLabel
                } else {
                    "en" to "英文字幕"
                }
            }
            else -> fallbackLanguage to fallbackLabel
        }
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
