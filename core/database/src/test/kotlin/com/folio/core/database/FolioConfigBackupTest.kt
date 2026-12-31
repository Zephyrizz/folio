package com.folio.core.database

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class FolioConfigBackupTest {

    @Test
    fun roundTripEncryptAndDecryptPreservesPreferencesMineMenuAndBlacklist() {
        val customMine = listOf(
            MineMenuItemConfig("history", "浏览历史", group = 1, enabled = false),
            MineMenuItemConfig("profile", "我的主页", group = 1, enabled = true),
            MineMenuItemConfig("accounts", "账号管理", group = 2, enabled = true, pinned = true),
        )
        val customHotCategories = listOf(
            HotSearchCategoryConfig("acg", enabled = true),
            HotSearchCategoryConfig("realtime", enabled = true),
            HotSearchCategoryConfig("mine", enabled = false),
        )
        val prefs = FolioUserPreferences(
            themeMode = ThemeMode.DARK,
            dynamicColorEnabled = true,
            accentPreset = AccentPreset.BRAUN_ORANGE,
            lineSpacingMode = LineSpacingMode.RELAXED,
            timeFormatMode = TimeFormatMode.EXACT,
            avatarShapeMode = AvatarShapeMode.ROUNDED_SQUARE,
            imageCornerMode = ImageCornerMode.LARGE,
            expertSettingsEnabled = true,
            fabMode = FabMode.REFRESH,
            reselectTabRefresh = true,
            scrollIdleLoadImage = true,
            autoHideBarsOnScroll = false,
            homeBackToBackground = true,
            recordBrowseHistory = false,
            detailSwipeTabsEnabled = false,
            showFastRepost = true,
            galleryImageQuality = ImageViewQuality.ORIGINAL,
            saveOriginalImageByDefault = false,
            videoQualityPreference = VideoQualityPreference.STANDARD,
            showMediaInfoBadges = true,
            defaultCommentSort = CommentSortPreference.TIME,
            showAuthorBadgeInComments = false,
            openLinksInExternalBrowser = true,
            showStatusDividers = false,
            hideHotTab = true,
            hapticsEnabled = false,
            predictiveBackEnabled = false,
            homeSwipeMode = HomeSwipeMode.TOP_BAR,
            doubleTapTopBarRefresh = false,
            autoRefreshOnLaunch = false,
            autoRefreshOnGroupSwitch = false,
            refreshKeepPosition = true,
            longPressLikeEnabled = true,
            unreadBadgeStyle = UnreadBadgeStyle.NUMBER_AND_DOT,
            unreadBadgeCategories = setOf(UnreadBadgeCategory.COMMENT.key, UnreadBadgeCategory.DM.key),
            defaultPublishTail = "Sent from Folio",
            unreadPollingEnabled = false,
            unreadPollingIntervalMinutes = 60,
            recordSearchHistory = false,
            showHotSearchInSearch = false,
            hotSearchCategories = customHotCategories,
            browserTextZoom = 115,
            statusFontSizeSp = 19,
            mineMenuItems = customMine,
            cacheSizeLimit = CacheSizeLimit.MB_500,
        )
        val rules = listOf(
            BlacklistRuleEntity(
                id = 1L,
                ruleType = BlacklistRuleType.KEYWORD.name,
                pattern = "热搜广告",
                label = "热搜广告",
                createdAt = 1_700_000_000_000L,
            ),
            BlacklistRuleEntity(
                id = 2L,
                ruleType = BlacklistRuleType.USER.name,
                pattern = "1234567890",
                label = "某营销号",
                createdAt = 1_700_000_010_000L,
            ),
        )

        val payload = FolioConfigBackup.fromState(
            preferences = prefs,
            blacklistRules = rules,
            appVersionName = "0.6.0-M5",
            exportedAtEpochMs = 1_765_000_000_000L,
        )
        val encrypted = FolioConfigBackup.encryptBackup(payload, "folio-pass-2026")
        val decrypted = FolioConfigBackup.decryptBackup(encrypted, "folio-pass-2026")

        assertEquals(payload.appVersionName, decrypted.appVersionName)
        assertEquals(payload.exportedAtEpochMs, decrypted.exportedAtEpochMs)
        assertEquals(AccentPreset.BRAUN_ORANGE.name, decrypted.preferences.accentPreset)
        assertEquals(LineSpacingMode.RELAXED.name, decrypted.preferences.lineSpacingMode)
        assertEquals(TimeFormatMode.EXACT.name, decrypted.preferences.timeFormatMode)
        assertEquals(AvatarShapeMode.ROUNDED_SQUARE.name, decrypted.preferences.avatarShapeMode)
        assertEquals(ImageCornerMode.LARGE.name, decrypted.preferences.imageCornerMode)
        assertEquals(19, decrypted.preferences.statusFontSizeSp)
        assertEquals(false, decrypted.preferences.showHotSearchInSearch)
        assertEquals("Sent from Folio", decrypted.preferences.defaultPublishTail)
        assertEquals(ImageViewQuality.ORIGINAL.name, decrypted.preferences.galleryImageQuality)
        assertEquals(false, decrypted.preferences.saveOriginalImageByDefault)
        assertEquals(VideoQualityPreference.STANDARD.name, decrypted.preferences.videoQualityPreference)
        assertEquals(true, decrypted.preferences.showMediaInfoBadges)
        assertEquals(CommentSortPreference.TIME.name, decrypted.preferences.defaultCommentSort)
        assertEquals(false, decrypted.preferences.showAuthorBadgeInComments)
        assertEquals(true, decrypted.preferences.openLinksInExternalBrowser)
        assertEquals(false, decrypted.preferences.showStatusDividers)
        assertEquals(true, decrypted.preferences.hideHotTab)
        assertEquals(false, decrypted.preferences.hapticsEnabled)
        assertEquals(false, decrypted.preferences.predictiveBackEnabled)
        assertEquals(HomeSwipeMode.TOP_BAR.name, decrypted.preferences.homeSwipeMode)
        assertEquals(false, decrypted.preferences.doubleTapTopBarRefresh)
        assertEquals(false, decrypted.preferences.autoRefreshOnLaunch)
        assertEquals(false, decrypted.preferences.autoRefreshOnGroupSwitch)
        assertEquals(true, decrypted.preferences.refreshKeepPosition)
        assertEquals(true, decrypted.preferences.longPressLikeEnabled)
        assertEquals(UnreadBadgeStyle.NUMBER_AND_DOT.name, decrypted.preferences.unreadBadgeStyle)
        assertEquals(setOf("comment", "dm"), decrypted.preferences.unreadBadgeCategories)
        assertEquals(2, decrypted.blacklistRules.size)
        assertEquals("某营销号", decrypted.blacklistRules[1].label)
        assertEquals("history", decrypted.preferences.mineMenuItems.first().id)
        assertEquals(false, decrypted.preferences.mineMenuItems.first().enabled)
        assertEquals("acg", decrypted.preferences.hotSearchCategories[0].id)
        assertEquals("realtime", decrypted.preferences.hotSearchCategories[1].id)
        assertEquals("mine", decrypted.preferences.hotSearchCategories[2].id)
        assertEquals(false, decrypted.preferences.hotSearchCategories[2].enabled)
        assertEquals(8, decrypted.preferences.hotSearchCategories.size)
        assertEquals(CacheSizeLimit.MB_500.name, decrypted.preferences.cacheSizeLimit)
    }

    @Test
    fun normalizeHotSearchCategoriesDeduplicatesDropsUnknownAndKeepsAtLeastOneVisible() {
        val defaults = FolioUserPreferences.defaultHotSearchCategories()
        assertEquals("realtime", defaults.first().id)
        assertEquals(8, defaults.size)
        assertTrue(defaults.none { it.id == "local" || it.id == "city" })

        val normalized = FolioUserPreferences.normalizeHotSearchCategories(
            listOf(
                HotSearchCategoryConfig("unknown", enabled = true),
                HotSearchCategoryConfig("sport", enabled = false),
                HotSearchCategoryConfig("sport", enabled = true),
                HotSearchCategoryConfig("mine", enabled = false),
            ),
        )
        assertEquals(8, normalized.size)
        assertEquals("sport", normalized[0].id)
        assertEquals(false, normalized[0].enabled)
        assertEquals("mine", normalized[1].id)
        assertEquals("realtime", normalized[2].id)

        val allHidden = defaults.map { it.copy(enabled = false) }
        val safeguarded = FolioUserPreferences.normalizeHotSearchCategories(allHidden)
        assertTrue(safeguarded.first().enabled)
        assertEquals(1, safeguarded.count { it.enabled })
    }

    @Test(expected = BackupDecryptionException::class)
    fun wrongPassphraseThrowsBackupDecryptionException() {
        val payload = FolioConfigBackup.fromState(
            preferences = FolioUserPreferences(),
            blacklistRules = emptyList(),
            appVersionName = "0.6.0-M5",
        )
        val encrypted = FolioConfigBackup.encryptBackup(payload, "correct-pass")
        FolioConfigBackup.decryptBackup(encrypted, "wrong-pass")
    }

    @Test(expected = BackupDecryptionException::class)
    fun tamperedCiphertextFailsSafely() {
        val payload = FolioConfigBackup.fromState(
            preferences = FolioUserPreferences(),
            blacklistRules = emptyList(),
            appVersionName = "0.6.0-M5",
        )
        val encrypted = FolioConfigBackup.encryptBackup(payload, "correct-pass")
        val tampered = encrypted.replace("\"cipherB64\":\"", "\"cipherB64\":\"AA")
        FolioConfigBackup.decryptBackup(tampered, "correct-pass")
    }

    @Test(expected = IllegalArgumentException::class)
    fun shortPassphraseIsRejected() {
        val payload = FolioConfigBackup.fromState(
            preferences = FolioUserPreferences(),
            blacklistRules = emptyList(),
            appVersionName = "0.6.0-M5",
        )
        FolioConfigBackup.encryptBackup(payload, "123")
    }

    @Test
    fun normalizeMineMenuItemsPreservesOrderEnforcesPinnedAndRecoversMissing() {
        val partial = listOf(
            MineMenuItemConfig("accounts", "账号管理", group = 2, enabled = false, pinned = true),
            MineMenuItemConfig("unknown_legacy", "废除项", group = 1, enabled = true),
            MineMenuItemConfig("drafts", "草稿箱", group = 1, enabled = false),
        )
        val normalized = FolioUserPreferences.normalizeMineMenuItems(partial)
        val defaults = FolioUserPreferences.defaultMineMenuItems()

        assertEquals(defaults.size, normalized.size)
        assertEquals("accounts", normalized[0].id)
        assertTrue(normalized[0].enabled)
        assertEquals("drafts", normalized[1].id)
        assertEquals(false, normalized[1].enabled)
        assertTrue(normalized.none { it.id == "unknown_legacy" })
        assertTrue(normalized.any { it.id == "favorites" })
    }

    @Test
    fun decryptBackupSupportsLegacySnextBackupEnvelope() {
        val payload = FolioConfigBackup.fromState(
            preferences = FolioUserPreferences(defaultPublishTail = "来自 SNext"),
            blacklistRules = emptyList(),
            appVersionName = "0.6.2-M5",
            exportedAtEpochMs = 1_765_000_000_000L,
        )
        val json = Json { encodeDefaults = true }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val spec = PBEKeySpec("legacy-pass-2026".toCharArray(), salt, 120_000, 256)
        val keyBytes = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
        cipher.updateAAD("snext_config_backup_v1".toByteArray(StandardCharsets.UTF_8))
        val cipherBytes = cipher.doFinal(json.encodeToString(payload).toByteArray(StandardCharsets.UTF_8))
        val encoder = Base64.getEncoder()
        val legacyEnvelope = FolioBackupEnvelope(
            format = "snext_backup",
            version = 1,
            kdf = "PBKDF2WithHmacSHA256",
            iterations = 120_000,
            saltB64 = encoder.encodeToString(salt),
            ivB64 = encoder.encodeToString(iv),
            cipherB64 = encoder.encodeToString(cipherBytes),
        )
        val decrypted = FolioConfigBackup.decryptBackup(json.encodeToString(legacyEnvelope), "legacy-pass-2026")
        assertEquals("来自 SNext", decrypted.preferences.defaultPublishTail)
        assertEquals("0.6.2-M5", decrypted.appVersionName)
    }

    @Test
    fun qualityAndVideoPreferencesResolveByWifiState() {
        assertEquals(2, ImageViewQuality.AUTO.resolveTier(isOnWifi = true))
        assertEquals(1, ImageViewQuality.AUTO.resolveTier(isOnWifi = false))
        assertEquals(0, ImageViewQuality.STANDARD.resolveTier(isOnWifi = true))
        assertEquals(1, ImageViewQuality.HIGH.resolveTier(isOnWifi = false))
        assertEquals(2, ImageViewQuality.ORIGINAL.resolveTier(isOnWifi = false))

        assertEquals(true, VideoQualityPreference.AUTO.preferHighQuality(isOnWifi = true))
        assertEquals(false, VideoQualityPreference.AUTO.preferHighQuality(isOnWifi = false))
        assertEquals(true, VideoQualityPreference.HIGH.preferHighQuality(isOnWifi = false))
        assertEquals(false, VideoQualityPreference.STANDARD.preferHighQuality(isOnWifi = true))

        assertEquals(UnreadBadgeStyle.DOT_ONLY, FolioUserPreferences().unreadBadgeStyle)
        assertEquals(ImageViewQuality.AUTO, FolioUserPreferences().galleryImageQuality)
        assertEquals(true, FolioUserPreferences().saveOriginalImageByDefault)
    }

    @Test
    fun legacyBackupJsonMissingNewFieldsDeserializesWithDefaults() {
        val rawPayload = """
            {
              "schemaVersion": 1,
              "exportedAtEpochMs": 1765000000000,
              "appVersionName": "0.7.1",
              "preferences": {
                "themeMode": "DARK",
                "galleryImageQuality": "HIGH"
              },
              "blacklistRules": []
            }
        """.trimIndent()
        val decoded = Json { ignoreUnknownKeys = true }.decodeFromString<FolioBackupPayload>(rawPayload)
        assertEquals("DARK", decoded.preferences.themeMode)
        assertEquals("HIGH", decoded.preferences.galleryImageQuality)
        assertEquals(true, decoded.preferences.saveOriginalImageByDefault)
        assertEquals(true, decoded.preferences.showAuthorBadgeInComments)
        assertEquals(true, decoded.preferences.showStatusDividers)
        assertEquals(true, decoded.preferences.hapticsEnabled)
        assertEquals(true, decoded.preferences.predictiveBackEnabled)
        assertEquals(UnreadBadgeStyle.DOT_ONLY.name, decoded.preferences.unreadBadgeStyle)
        assertEquals(HomeSwipeMode.BOTTOM_BAR.name, decoded.preferences.homeSwipeMode)
        assertEquals(UnreadBadgeCategory.defaultKeys(), decoded.preferences.unreadBadgeCategories)
        assertEquals(CacheSizeLimit.MB_250.name, decoded.preferences.cacheSizeLimit)
    }
}
