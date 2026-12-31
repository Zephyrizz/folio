package com.folio.core.database

import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class BackupDecryptionException(message: String, cause: Throwable? = null) : Exception(message, cause)

@Serializable
data class FolioBackupEnvelope(
    val format: String = "folio_backup",
    val version: Int = 1,
    val kdf: String = "PBKDF2WithHmacSHA256",
    val iterations: Int = 120_000,
    val saltB64: String,
    val ivB64: String,
    val cipherB64: String,
)

@Serializable
data class BackupBlacklistRule(
    val ruleType: String,
    val pattern: String,
    val label: String,
    val createdAt: Long,
)

@Serializable
data class FolioBackupPreferences(
    val themeMode: String = ThemeMode.SYSTEM.name,
    val dynamicColorEnabled: Boolean = false,
    val accentPreset: String = AccentPreset.CLASSIC_GALLERY.name,
    val lineSpacingMode: String = LineSpacingMode.STANDARD.name,
    val timeFormatMode: String = TimeFormatMode.RELATIVE.name,
    val avatarShapeMode: String = AvatarShapeMode.CIRCLE.name,
    val imageCornerMode: String = ImageCornerMode.STANDARD.name,
    val expertSettingsEnabled: Boolean = false,
    val fabMode: String = FabMode.COMPOSE.name,
    val reselectTabRefresh: Boolean = false,
    val scrollIdleLoadImage: Boolean = false,
    val autoHideBarsOnScroll: Boolean = true,
    val homeBackToBackground: Boolean = false,
    val recordBrowseHistory: Boolean = true,
    val detailSwipeTabsEnabled: Boolean = true,
    val showFastRepost: Boolean = false,
    val galleryImageQuality: String = ImageViewQuality.AUTO.name,
    val saveOriginalImageByDefault: Boolean = true,
    val videoQualityPreference: String = VideoQualityPreference.AUTO.name,
    val showMediaInfoBadges: Boolean = false,
    val defaultCommentSort: String = CommentSortPreference.HOT.name,
    val showAuthorBadgeInComments: Boolean = true,
    val openLinksInExternalBrowser: Boolean = false,
    val showStatusDividers: Boolean = true,
    val hideHotTab: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val predictiveBackEnabled: Boolean = true,
    val homeSwipeMode: String = HomeSwipeMode.BOTTOM_BAR.name,
    val doubleTapTopBarRefresh: Boolean = true,
    val autoRefreshOnLaunch: Boolean = true,
    val autoRefreshOnGroupSwitch: Boolean = true,
    val refreshKeepPosition: Boolean = false,
    val longPressLikeEnabled: Boolean = false,
    val unreadBadgeStyle: String = UnreadBadgeStyle.DOT_ONLY.name,
    val unreadBadgeCategories: Set<String> = UnreadBadgeCategory.defaultKeys(),
    val defaultPublishTail: String = "",
    val unreadPollingEnabled: Boolean = true,
    val unreadPollingIntervalMinutes: Int = 30,
    val recordSearchHistory: Boolean = true,
    val showHotSearchInSearch: Boolean = true,
    val hotSearchCategories: List<HotSearchCategoryConfig> = FolioUserPreferences.defaultHotSearchCategories(),
    val browserTextZoom: Int = 100,
    val statusFontSizeSp: Int = 16,
    val mineMenuItems: List<MineMenuItemConfig> = FolioUserPreferences.defaultMineMenuItems(),
    val autoCheckUpdatesEnabled: Boolean = true,
    val cacheSizeLimit: String = CacheSizeLimit.MB_250.name,
)

@Serializable
data class FolioBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val appVersionName: String,
    val preferences: FolioBackupPreferences,
    val blacklistRules: List<BackupBlacklistRule>,
)

/**
 * Passphrase-encrypted portable backup engine (`PBKDF2WithHmacSHA256` + `AES-256-GCM`).
 * Intentionally avoids Android Keystore so backups can survive reinstall or move to another device.
 */
object FolioConfigBackup {
    private const val BACKUP_FORMAT = "folio_backup"
    private const val LEGACY_SNEXT_FORMAT = "snext_backup"
    private const val BACKUP_VERSION = 1
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val CIPHER_TRANSFORM = "AES/GCM/NoPadding"
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val DEFAULT_ITERATIONS = 120_000
    private val AAD = "folio_config_backup_v1".toByteArray(StandardCharsets.UTF_8)
    private val LEGACY_SNEXT_AAD = "snext_config_backup_v1".toByteArray(StandardCharsets.UTF_8)

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun fromState(
        preferences: FolioUserPreferences,
        blacklistRules: List<BlacklistRuleEntity>,
        appVersionName: String,
        exportedAtEpochMs: Long = System.currentTimeMillis(),
    ): FolioBackupPayload {
        return FolioBackupPayload(
            schemaVersion = 1,
            exportedAtEpochMs = exportedAtEpochMs,
            appVersionName = appVersionName,
            preferences = FolioBackupPreferences(
                themeMode = preferences.themeMode.name,
                dynamicColorEnabled = preferences.dynamicColorEnabled,
                accentPreset = preferences.accentPreset.name,
                lineSpacingMode = preferences.lineSpacingMode.name,
                timeFormatMode = preferences.timeFormatMode.name,
                avatarShapeMode = preferences.avatarShapeMode.name,
                imageCornerMode = preferences.imageCornerMode.name,
                expertSettingsEnabled = preferences.expertSettingsEnabled,
                fabMode = preferences.fabMode.name,
                reselectTabRefresh = preferences.reselectTabRefresh,
                scrollIdleLoadImage = preferences.scrollIdleLoadImage,
                autoHideBarsOnScroll = preferences.autoHideBarsOnScroll,
                homeBackToBackground = preferences.homeBackToBackground,
                recordBrowseHistory = preferences.recordBrowseHistory,
                detailSwipeTabsEnabled = preferences.detailSwipeTabsEnabled,
                showFastRepost = preferences.showFastRepost,
                galleryImageQuality = preferences.galleryImageQuality.name,
                saveOriginalImageByDefault = preferences.saveOriginalImageByDefault,
                videoQualityPreference = preferences.videoQualityPreference.name,
                showMediaInfoBadges = preferences.showMediaInfoBadges,
                defaultCommentSort = preferences.defaultCommentSort.name,
                showAuthorBadgeInComments = preferences.showAuthorBadgeInComments,
                openLinksInExternalBrowser = preferences.openLinksInExternalBrowser,
                showStatusDividers = preferences.showStatusDividers,
                hideHotTab = preferences.hideHotTab,
                hapticsEnabled = preferences.hapticsEnabled,
                predictiveBackEnabled = preferences.predictiveBackEnabled,
                homeSwipeMode = preferences.homeSwipeMode.name,
                doubleTapTopBarRefresh = preferences.doubleTapTopBarRefresh,
                autoRefreshOnLaunch = preferences.autoRefreshOnLaunch,
                autoRefreshOnGroupSwitch = preferences.autoRefreshOnGroupSwitch,
                refreshKeepPosition = preferences.refreshKeepPosition,
                longPressLikeEnabled = preferences.longPressLikeEnabled,
                unreadBadgeStyle = preferences.unreadBadgeStyle.name,
                unreadBadgeCategories = preferences.unreadBadgeCategories,
                defaultPublishTail = preferences.defaultPublishTail,
                unreadPollingEnabled = preferences.unreadPollingEnabled,
                unreadPollingIntervalMinutes = preferences.unreadPollingIntervalMinutes,
                recordSearchHistory = preferences.recordSearchHistory,
                showHotSearchInSearch = preferences.showHotSearchInSearch,
                hotSearchCategories = FolioUserPreferences.normalizeHotSearchCategories(preferences.hotSearchCategories),
                browserTextZoom = preferences.browserTextZoom,
                statusFontSizeSp = preferences.statusFontSizeSp,
                mineMenuItems = FolioUserPreferences.normalizeMineMenuItems(preferences.mineMenuItems),
                autoCheckUpdatesEnabled = preferences.autoCheckUpdatesEnabled,
                cacheSizeLimit = preferences.cacheSizeLimit.name,
            ),
            blacklistRules = blacklistRules.map {
                BackupBlacklistRule(
                    ruleType = it.ruleType,
                    pattern = it.pattern,
                    label = it.label,
                    createdAt = it.createdAt,
                )
            },
        )
    }

    fun encryptBackup(payload: FolioBackupPayload, passphrase: String): String {
        val cleanPassphrase = passphrase.trim()
        require(cleanPassphrase.length >= 4) { "备份口令至少需要 4 个字符" }

        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val secretKey = deriveKey(cleanPassphrase, salt, DEFAULT_ITERATIONS)

        val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(AAD)

        val plainBytes = json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8)
        val cipherBytes = cipher.doFinal(plainBytes)

        val encoder = Base64.getEncoder()
        val envelope = FolioBackupEnvelope(
            format = BACKUP_FORMAT,
            version = BACKUP_VERSION,
            kdf = KDF_ALGORITHM,
            iterations = DEFAULT_ITERATIONS,
            saltB64 = encoder.encodeToString(salt),
            ivB64 = encoder.encodeToString(iv),
            cipherB64 = encoder.encodeToString(cipherBytes),
        )
        return json.encodeToString(envelope)
    }

    fun decryptBackup(encodedJson: String, passphrase: String): FolioBackupPayload {
        val cleanPassphrase = passphrase.trim()
        if (cleanPassphrase.isEmpty()) {
            throw BackupDecryptionException("请输入备份口令")
        }

        val envelope = runCatching {
            json.decodeFromString<FolioBackupEnvelope>(encodedJson.trim())
        }.getOrElse { e ->
            throw BackupDecryptionException("无法识别的备份文件格式", e)
        }

        val expectedAad = when (envelope.format) {
            BACKUP_FORMAT -> AAD
            LEGACY_SNEXT_FORMAT -> LEGACY_SNEXT_AAD
            else -> throw BackupDecryptionException("不支持的备份文件版本")
        }
        if (envelope.version != BACKUP_VERSION || envelope.kdf != KDF_ALGORITHM) {
            throw BackupDecryptionException("不支持的备份文件版本")
        }
        if (envelope.iterations !in 10_000..1_000_000) {
            throw BackupDecryptionException("备份文件密钥参数异常")
        }

        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(envelope.saltB64) }.getOrElse {
            throw BackupDecryptionException("备份文件损坏（盐值无效）", it)
        }
        val iv = runCatching { decoder.decode(envelope.ivB64) }.getOrElse {
            throw BackupDecryptionException("备份文件损坏（向量无效）", it)
        }
        val cipherBytes = runCatching { decoder.decode(envelope.cipherB64) }.getOrElse {
            throw BackupDecryptionException("备份文件损坏（密文无效）", it)
        }

        val secretKey = deriveKey(cleanPassphrase, salt, envelope.iterations)
        val plainBytes = try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(expectedAad)
            cipher.doFinal(cipherBytes)
        } catch (e: AEADBadTagException) {
            throw BackupDecryptionException("口令不正确或备份文件已损坏", e)
        } catch (e: Exception) {
            throw BackupDecryptionException("解密失败：${e.message ?: "文件损坏"}", e)
        }

        return runCatching {
            json.decodeFromString<FolioBackupPayload>(String(plainBytes, StandardCharsets.UTF_8))
        }.getOrElse { e ->
            throw BackupDecryptionException("备份内容解析失败", e)
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
        val keyBytes = try {
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        return SecretKeySpec(keyBytes, "AES")
    }
}
