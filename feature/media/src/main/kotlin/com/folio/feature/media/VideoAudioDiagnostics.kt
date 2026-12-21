package com.folio.feature.media

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, permission-free video/audio diagnostics ring buffer and exporter.
 * Captures ExoPlayer audio pipeline events, AudioManager state, and a filtered tail
 * of the current process's logcat, sanitizing all credentials/tokens before export.
 */
object VideoAudioDiagnostics {
    internal const val MAX_EVENTS = 250
    private const val MAX_LOGCAT_LINES = 250
    private const val LOG_TAG = "FolioVideoAudio"

    private val sensitiveQueryParams = setOf(
        "ssig",
        "expires",
        "kid",
        "token",
        "cookie",
        "sub",
        "subp",
        "gsid",
        "auth",
        "sig",
        "sign",
        "xsrf-token",
        "authorization",
    )

    private val logcatKeywords = listOf(
        "FolioVideoAudio",
        "ExoPlayer",
        "MediaCodec",
        "AudioTrack",
        "AudioSink",
        "DefaultAudioSink",
        "AudioManager",
        "AudioFlinger",
        "CCodec",
        "ACodec",
        "Media3",
        "C2",
    )

    private val queryParamRegex = Regex("""([?&])([^=&]+)=([^&#]*)""")
    private val cookieHeaderRegex = Regex("""(?i)(cookie|authorization)\s*:\s*[^\r\n]+""")
    private val keyValSecretRegex = Regex("""(?i)\b(SUB|SUBP|XSRF-TOKEN|ssig|gsid|token)=([^;\s&#"]+)""")

    private val lock = Any()
    private val events = ArrayDeque<String>(MAX_EVENTS)

    fun record(
        tag: String,
        message: String,
        level: Char = 'I',
        throwable: Throwable? = null,
    ) {
        val stamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        val safeMsg = sanitizeSensitiveText(message)
        val suffix = throwable?.let { " | err=${it::class.java.simpleName}: ${sanitizeSensitiveText(it.message.orEmpty())}" }.orEmpty()
        val line = "$stamp [$tag] $safeMsg$suffix"
        synchronized(lock) {
            while (events.size >= MAX_EVENTS) {
                events.removeFirst()
            }
            events.addLast(line)
        }
        when (level) {
            'W' -> runCatching { Log.w(LOG_TAG, "[$tag] $safeMsg", throwable) }
            'E' -> runCatching { Log.e(LOG_TAG, "[$tag] $safeMsg", throwable) }
        }
    }

    fun eventCount(): Int = synchronized(lock) { events.size }

    fun clear() = synchronized(lock) { events.clear() }

    internal fun snapshotEvents(): List<String> = synchronized(lock) { events.toList() }

    fun snapshotAudioEnvironment(context: Context): String {
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return "AudioManager unavailable"
            val musicVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val musicMax = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val ringerLabel = when (am.ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> "SILENT"
                AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"
                AudioManager.RINGER_MODE_NORMAL -> "NORMAL"
                else -> am.ringerMode.toString()
            }
            val modeLabel = when (am.mode) {
                AudioManager.MODE_NORMAL -> "NORMAL"
                AudioManager.MODE_RINGTONE -> "RINGTONE"
                AudioManager.MODE_IN_CALL -> "IN_CALL"
                AudioManager.MODE_IN_COMMUNICATION -> "IN_COMMUNICATION"
                else -> am.mode.toString()
            }
            val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .joinToString(", ") { device ->
                    "${deviceTypeName(device.type)}(${device.productName})"
                }
                .ifBlank { "none" }
            val muted = am.isStreamMute(AudioManager.STREAM_MUSIC)
            "mode=$modeLabel ringer=$ringerLabel musicVol=$musicVol/$musicMax streamMuted=$muted " +
                "isMusicActive=${am.isMusicActive} outputs=[$outputs]"
        }.getOrElse { err ->
            "AudioManager snapshot failed: ${err.message}"
        }
    }

    suspend fun buildDiagnosticReport(
        context: Context,
        appVersionName: String,
    ): String = withContext(Dispatchers.IO) {
        val nowStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
        val capturedEvents = snapshotEvents()
        val logcatLines = readFilteredProcessLogcat()

        buildString {
            appendLine("=== Folio 视频播放诊断日志 ===")
            appendLine("exportedAt: $nowStr")
            appendLine("appVersion: $appVersionName")
            appendLine("device: ${Build.MANUFACTURER} / ${Build.BRAND} / ${Build.MODEL} (${Build.DEVICE})")
            appendLine("android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("buildDisplay: ${Build.DISPLAY}")
            appendLine()
            appendLine("--- 当前音频环境 ---")
            appendLine(snapshotAudioEnvironment(context))
            appendLine()
            appendLine("--- 应用内播放事件 (${capturedEvents.size}) ---")
            if (capturedEvents.isEmpty()) {
                appendLine("尚未记录到视频播放事件；建议先播放一次无声视频后再导出。")
            } else {
                capturedEvents.forEach { appendLine(it) }
            }
            appendLine()
            appendLine("--- 本进程系统日志摘录 (${logcatLines.size}) ---")
            if (logcatLines.isEmpty()) {
                appendLine("未读取到相关日志。")
            } else {
                logcatLines.forEach { appendLine(it) }
            }
        }
    }

    suspend fun exportReportUri(
        context: Context,
        appVersionName: String,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val report = buildDiagnosticReport(context, appVersionName)
            val shareDir = File(context.cacheDir, "shared_media").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val target = File(shareDir, "folio_video_diag_$stamp.txt")
            target.writeText(report, Charsets.UTF_8)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        }
    }

    internal fun sanitizeUrlForLog(url: String): String {
        if (url.isBlank()) return ""
        return queryParamRegex.replace(url) { match ->
            val sep = match.groupValues[1]
            val key = match.groupValues[2]
            val value = match.groupValues[3]
            if (key.lowercase(Locale.US) in sensitiveQueryParams) {
                "$sep$key=<redacted>"
            } else {
                "$sep$key=$value"
            }
        }
    }

    internal fun sanitizeSensitiveText(raw: String): String {
        if (raw.isEmpty()) return ""
        var out = cookieHeaderRegex.replace(raw) { match ->
            "${match.groupValues[1]}: <redacted>"
        }
        out = keyValSecretRegex.replace(out) { match ->
            "${match.groupValues[1]}=<redacted>"
        }
        return out
    }

    private fun readFilteredProcessLogcat(): List<String> {
        return runCatching {
            val process = ProcessBuilder("logcat", "-d", "-v", "time", "-t", "400")
                .redirectErrorStream(true)
                .start()
            val lines = process.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                reader.readLines()
            }
            process.waitFor()
            lines.filter { line ->
                logcatKeywords.any { kw -> line.contains(kw, ignoreCase = true) } ||
                    line.contains(" E/") ||
                    line.contains(" W/")
            }
                .takeLast(MAX_LOGCAT_LINES)
                .map { sanitizeSensitiveText(it) }
        }.getOrDefault(emptyList())
    }

    private fun deviceTypeName(type: Int): String = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "BUILTIN_EARPIECE"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "BUILTIN_SPEAKER"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "WIRED_HEADSET"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "WIRED_HEADPHONES"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "BLUETOOTH_SCO"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "BLUETOOTH_A2DP"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB_DEVICE"
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB_ACCESSORY"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB_HEADSET"
        AudioDeviceInfo.TYPE_HDMI -> "HDMI"
        AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE_HEADSET"
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> "BLE_SPEAKER"
        else -> "TYPE_$type"
    }
}
