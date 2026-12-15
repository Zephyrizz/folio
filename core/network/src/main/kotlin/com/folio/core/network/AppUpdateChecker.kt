package com.folio.core.network

import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val publishedAt: String,
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckResult
    data class UpToDate(val currentVersion: String, val latestVersion: String) : AppUpdateCheckResult
    data class Failed(val message: String) : AppUpdateCheckResult
}

object SemanticVersionComparator {
    private data class ParsedVersion(
        val numbers: List<Int>,
        val preRelease: String?,
    )

    private fun parse(raw: String): ParsedVersion {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").trim()
        val dashIdx = cleaned.indexOf('-')
        val corePart = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
        val prePart = if (dashIdx >= 0) cleaned.substring(dashIdx + 1).trim().takeIf { it.isNotEmpty() } else null
        val numbers = corePart
            .split('.')
            .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }
        return ParsedVersion(numbers = numbers, preRelease = prePart)
    }

    fun compare(left: String, right: String): Int {
        val a = parse(left)
        val b = parse(right)
        val maxLen = maxOf(a.numbers.size, b.numbers.size)
        for (i in 0 until maxLen) {
            val av = a.numbers.getOrElse(i) { 0 }
            val bv = b.numbers.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        val aPre = a.preRelease
        val bPre = b.preRelease
        if (aPre == null && bPre == null) return 0
        if (aPre == null) return 1
        if (bPre == null) return -1

        val aTokens = aPre.split('.', '-')
        val bTokens = bPre.split('.', '-')
        val preLen = maxOf(aTokens.size, bTokens.size)
        for (i in 0 until preLen) {
            val at = aTokens.getOrNull(i) ?: return -1
            val bt = bTokens.getOrNull(i) ?: return 1
            val aNum = at.toIntOrNull()
            val bNum = bt.toIntOrNull()
            val cmp = when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null -> -1
                bNum != null -> 1
                else -> at.compareTo(bt, ignoreCase = true)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    fun isRemoteNewer(currentVersion: String, remoteTag: String): Boolean {
        return compare(remoteTag, currentVersion) > 0
    }
}

@Serializable
private data class GitHubLatestReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val draft: Boolean = false,
)

class GitHubAppUpdateChecker(
    private val latestReleaseApiUrl: String = DEFAULT_API_URL,
    private val fallbackReleasePageUrl: String = DEFAULT_RELEASE_PAGE_URL,
    private val okHttpClient: OkHttpClient = defaultClient(),
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(currentVersion: String): AppUpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(latestReleaseApiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "Folio-Android/$currentVersion")
                .get()
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                when {
                    response.code == 404 -> {
                        AppUpdateCheckResult.UpToDate(
                            currentVersion = normalizeVersion(currentVersion),
                            latestVersion = normalizeVersion(currentVersion),
                        )
                    }
                    response.code == 403 || response.code == 429 -> {
                        AppUpdateCheckResult.Failed("GitHub 访问受限，请稍后再试")
                    }
                    !response.isSuccessful -> {
                        AppUpdateCheckResult.Failed("检查更新失败 (HTTP ${response.code})")
                    }
                    else -> {
                        val bodyText = response.body?.string().orEmpty()
                        parseLatestReleaseJson(bodyText, currentVersion)
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            AppUpdateCheckResult.Failed("无法连接 GitHub，请检查网络后重试")
        }
    }

    fun parseLatestReleaseJson(rawJson: String, currentVersion: String): AppUpdateCheckResult {
        val dto = runCatching { json.decodeFromString<GitHubLatestReleaseDto>(rawJson) }
            .getOrNull()
            ?: return AppUpdateCheckResult.Failed("解析版本信息失败")

        if (dto.draft || dto.tagName.isBlank()) {
            return AppUpdateCheckResult.Failed("未读取到有效版本信息")
        }

        val normalizedCurrent = normalizeVersion(currentVersion)
        val latestVersion = normalizeVersion(dto.tagName)
        val safeUrl = dto.htmlUrl.trim()
            .takeIf { it.startsWith("https://github.com/") }
            ?: fallbackReleasePageUrl

        return if (SemanticVersionComparator.isRemoteNewer(normalizedCurrent, latestVersion)) {
            AppUpdateCheckResult.UpdateAvailable(
                AppUpdateInfo(
                    latestVersion = latestVersion,
                    releaseTitle = dto.name.trim(),
                    releaseNotes = dto.body.trim(),
                    releasePageUrl = safeUrl,
                    publishedAt = dto.publishedAt.trim(),
                ),
            )
        } else {
            AppUpdateCheckResult.UpToDate(
                currentVersion = normalizedCurrent,
                latestVersion = latestVersion,
            )
        }
    }

    private fun normalizeVersion(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V").trim()
    }

    companion object {
        const val DEFAULT_API_URL = "https://api.github.com/repos/Zephyrizz/folio/releases/latest"
        const val DEFAULT_RELEASE_PAGE_URL = "https://github.com/Zephyrizz/folio/releases/latest"

        fun defaultClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .build()
        }
    }
}
