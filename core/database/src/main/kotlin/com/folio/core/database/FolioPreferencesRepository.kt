package com.folio.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.folioDataStore: DataStore<Preferences> by preferencesDataStore(name = "folio_preferences")

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("日间模式"),
    DARK("夜间模式"),
}

enum class FabMode(val label: String) {
    HIDDEN("隐藏"),
    SWITCH_GROUP("切换分组"),
    REFRESH("刷新时间线"),
    COMPOSE("发布微博"),
}

enum class ImageViewQuality(val label: String, val tier: Int) {
    STANDARD("标清", 0),
    HIGH("高清", 1),
    ORIGINAL("原画", 2),
}

enum class AccentPreset(val label: String) {
    CLASSIC_GALLERY("画廊原版"),
    APPLE_BLUE("苹果蓝"),
    BRAUN_ORANGE("博朗橙"),
    FOREST_GREEN("森林绿"),
    GRAPHITE("极简石墨"),
}

enum class LineSpacingMode(val label: String, val multiplier: Float) {
    COMPACT("紧凑", 1.35f),
    STANDARD("标准", 1.48f),
    RELAXED("舒展", 1.65f),
}

enum class TimeFormatMode(val label: String) {
    RELATIVE("相对时间"),
    EXACT("精确时间"),
}

enum class AvatarShapeMode(val label: String, val cornerPercent: Int) {
    CIRCLE("圆形", 50),
    ROUNDED_SQUARE("圆角方形", 26),
}

enum class ImageCornerMode(val label: String, val gridDp: Int, val singleDp: Int) {
    SHARP("直角", 0, 0),
    STANDARD("标准", 10, 14),
    LARGE("大圆角", 14, 18),
}

@Serializable
data class MineMenuItemConfig(
    val id: String,
    val title: String,
    val group: Int,
    val enabled: Boolean = true,
    val pinned: Boolean = false,
)

@Serializable
data class DrawerItemConfig(
    val id: String,
    val title: String,
    val enabled: Boolean = true,
    val pinned: Boolean = false,
)

data class FolioUserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.CLASSIC_GALLERY,
    val lineSpacingMode: LineSpacingMode = LineSpacingMode.STANDARD,
    val timeFormatMode: TimeFormatMode = TimeFormatMode.RELATIVE,
    val avatarShapeMode: AvatarShapeMode = AvatarShapeMode.CIRCLE,
    val imageCornerMode: ImageCornerMode = ImageCornerMode.STANDARD,
    val expertSettingsEnabled: Boolean = false,
    val fabMode: FabMode = FabMode.COMPOSE,
    val reselectTabRefresh: Boolean = false,
    val hasShownReselectHint: Boolean = false,
    val hasShownUnreadGroupHint: Boolean = false,
    val scrollIdleLoadImage: Boolean = false,
    val autoHideBarsOnScroll: Boolean = true,
    val homeBackToBackground: Boolean = false,
    val showDrawerFromLeft: Boolean = true,
    val lastSelectedTab: Int = 0,
    val selectedGroupId: String = "all_friends",
    val selectedGroupByAccount: Map<String, String> = emptyMap(),
    val recordBrowseHistory: Boolean = true,
    val detailSwipeTabsEnabled: Boolean = true,
    val showFastRepost: Boolean = false,
    val galleryImageQuality: ImageViewQuality = ImageViewQuality.HIGH,
    val defaultPublishTail: String = "",
    val unreadPollingEnabled: Boolean = true,
    val dmUnreadPollingEnabled: Boolean = true,
    val unreadPollingIntervalMinutes: Int = 30,
    val recordSearchHistory: Boolean = true,
    val showHotSearchInSearch: Boolean = true,
    val searchHistory: List<String> = emptyList(),
    val browserTextZoom: Int = 100,
    val statusFontSizeSp: Int = 16,
    val lastNotifiedUnreadFingerprint: String = "",
    val drawerItems: List<DrawerItemConfig> = defaultDrawerItems(),
    val mineMenuItems: List<MineMenuItemConfig> = defaultMineMenuItems(),
    val autoCheckUpdatesEnabled: Boolean = true,
    val lastUpdateCheckAtMillis: Long = 0L,
) {
    /** Returns the remembered group ID for [accountUid], falling back to global [selectedGroupId]. */
    fun selectedGroupForAccount(accountUid: String?): String {
        val uid = accountUid?.trim().orEmpty()
        if (uid.isNotEmpty()) {
            selectedGroupByAccount[uid]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return selectedGroupId
    }

    companion object {
        fun defaultMineMenuItems(): List<MineMenuItemConfig> = listOf(
            MineMenuItemConfig("profile", "我的主页", group = 1, enabled = true),
            MineMenuItemConfig("favorites", "我的收藏", group = 1, enabled = true),
            MineMenuItemConfig("supertopic", "超级话题", group = 1, enabled = true),
            MineMenuItemConfig("groups", "关注分组", group = 1, enabled = true),
            MineMenuItemConfig("drafts", "草稿箱", group = 1, enabled = true),
            MineMenuItemConfig("history", "浏览历史", group = 1, enabled = true),
            MineMenuItemConfig("scanner", "扫一扫", group = 2, enabled = true),
            MineMenuItemConfig("blacklist", "本地黑名单", group = 2, enabled = true),
            MineMenuItemConfig("accounts", "账号管理", group = 2, enabled = true, pinned = true),
        )

        fun normalizeMineMenuItems(saved: List<MineMenuItemConfig>): List<MineMenuItemConfig> {
            val defaults = defaultMineMenuItems()
            val defaultById = defaults.associateBy { it.id }
            val seen = mutableSetOf<String>()
            val result = mutableListOf<MineMenuItemConfig>()
            for (item in saved) {
                val base = defaultById[item.id] ?: continue
                if (!seen.add(item.id)) continue
                result += base.copy(
                    enabled = if (base.pinned) true else item.enabled,
                )
            }
            for (base in defaults) {
                if (seen.add(base.id)) {
                    result += base
                }
            }
            return result
        }

        /**
         * 12 customizable drawer items inherited from `01_user_flows_and_pages.md` §2.1,
         * updated for V1 scope (retaining all 12 slots with clean modern labels).
         */
        fun defaultDrawerItems(): List<DrawerItemConfig> = listOf(
            DrawerItemConfig("comment", "我的动态", enabled = true),
            DrawerItemConfig("favorites", "我的收藏", enabled = true),
            DrawerItemConfig("friend", "关注分组", enabled = true, pinned = true),
            DrawerItemConfig("topic", "超级话题", enabled = true),
            DrawerItemConfig("blacklist", "本地黑名单", enabled = true),
            DrawerItemConfig("history", "浏览历史", enabled = true),
            DrawerItemConfig("qrcode", "扫一扫", enabled = true),
            DrawerItemConfig("probe", "M0.5 协议诊断", enabled = true),
            DrawerItemConfig("draft", "草稿箱", enabled = true, pinned = true),
            DrawerItemConfig("theme", "主题与取色", enabled = true, pinned = true),
            DrawerItemConfig("night", "夜间模式", enabled = true, pinned = true),
            DrawerItemConfig("setting", "设置与手势", enabled = true, pinned = true),
        )
    }
}

class FolioPreferencesRepository(
    private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    val preferences: Flow<FolioUserPreferences> = context.folioDataStore.data.map { prefs ->
        val themeMode = prefs[KEY_THEME_MODE]
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val fabMode = prefs[KEY_FAB_MODE]
            ?.let { runCatching { FabMode.valueOf(it) }.getOrNull() }
            ?: FabMode.COMPOSE
        val galleryImageQuality = prefs[KEY_GALLERY_IMAGE_QUALITY]
            ?.let { runCatching { ImageViewQuality.valueOf(it) }.getOrNull() }
            ?: ImageViewQuality.HIGH
        val accentPreset = prefs[KEY_ACCENT_PRESET]
            ?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() }
            ?: AccentPreset.CLASSIC_GALLERY
        val lineSpacingMode = prefs[KEY_LINE_SPACING]
            ?.let { runCatching { LineSpacingMode.valueOf(it) }.getOrNull() }
            ?: LineSpacingMode.STANDARD
        val timeFormatMode = prefs[KEY_TIME_FORMAT]
            ?.let { runCatching { TimeFormatMode.valueOf(it) }.getOrNull() }
            ?: TimeFormatMode.RELATIVE
        val avatarShapeMode = prefs[KEY_AVATAR_SHAPE]
            ?.let { runCatching { AvatarShapeMode.valueOf(it) }.getOrNull() }
            ?: AvatarShapeMode.CIRCLE
        val imageCornerMode = prefs[KEY_IMAGE_CORNER]
            ?.let { runCatching { ImageCornerMode.valueOf(it) }.getOrNull() }
            ?: ImageCornerMode.STANDARD
        val drawerItems = prefs[KEY_DRAWER_ITEMS_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<List<DrawerItemConfig>>(raw) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: FolioUserPreferences.defaultDrawerItems()
        val mineMenuItems = prefs[KEY_MINE_MENU_ITEMS_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<List<MineMenuItemConfig>>(raw) }.getOrNull() }
            ?.let { FolioUserPreferences.normalizeMineMenuItems(it) }
            ?: FolioUserPreferences.defaultMineMenuItems()
        val searchHistory = prefs[KEY_SEARCH_HISTORY_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull() }
            .orEmpty()
        val selectedGroupByAccount = prefs[KEY_SELECTED_GROUP_BY_ACCOUNT_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
            .orEmpty()

        FolioUserPreferences(
            themeMode = themeMode,
            dynamicColorEnabled = prefs[KEY_DYNAMIC_COLOR] ?: false,
            accentPreset = accentPreset,
            lineSpacingMode = lineSpacingMode,
            timeFormatMode = timeFormatMode,
            avatarShapeMode = avatarShapeMode,
            imageCornerMode = imageCornerMode,
            expertSettingsEnabled = prefs[KEY_EXPERT_SETTINGS] ?: false,
            fabMode = fabMode,
            reselectTabRefresh = prefs[KEY_RESELECT_TAB_REFRESH] ?: false,
            hasShownReselectHint = prefs[KEY_HAS_SHOWN_RESELECT_HINT] ?: false,
            hasShownUnreadGroupHint = prefs[KEY_HAS_SHOWN_UNREAD_HINT] ?: false,
            scrollIdleLoadImage = prefs[KEY_SCROLL_IDLE_LOAD_IMAGE] ?: false,
            autoHideBarsOnScroll = prefs[KEY_AUTO_HIDE_BARS_ON_SCROLL] ?: true,
            homeBackToBackground = prefs[KEY_HOME_BACK_TO_BG] ?: false,
            showDrawerFromLeft = prefs[KEY_SHOW_DRAWER_LEFT] ?: true,
            lastSelectedTab = (prefs[KEY_LAST_TAB] ?: 0).coerceIn(0, 2),
            selectedGroupId = prefs[KEY_SELECTED_GROUP] ?: "all_friends",
            selectedGroupByAccount = selectedGroupByAccount,
            recordBrowseHistory = prefs[KEY_RECORD_BROWSE_HISTORY] ?: true,
            detailSwipeTabsEnabled = prefs[KEY_DETAIL_SWIPE_TABS] ?: true,
            showFastRepost = prefs[KEY_SHOW_FAST_REPOST] ?: false,
            galleryImageQuality = galleryImageQuality,
            defaultPublishTail = prefs[KEY_DEFAULT_PUBLISH_TAIL] ?: "",
            unreadPollingEnabled = prefs[KEY_UNREAD_POLLING_ENABLED] ?: true,
            dmUnreadPollingEnabled = prefs[KEY_DM_UNREAD_POLLING_ENABLED] ?: true,
            unreadPollingIntervalMinutes = (prefs[KEY_UNREAD_POLLING_INTERVAL] ?: 30).coerceIn(15, 60),
            recordSearchHistory = prefs[KEY_RECORD_SEARCH_HISTORY] ?: true,
            showHotSearchInSearch = prefs[KEY_SHOW_HOT_SEARCH] ?: true,
            searchHistory = searchHistory,
            browserTextZoom = (prefs[KEY_BROWSER_TEXT_ZOOM] ?: 100).coerceIn(85, 130),
            statusFontSizeSp = (prefs[KEY_STATUS_FONT_SIZE_SP] ?: 16).coerceIn(13, 22),
            lastNotifiedUnreadFingerprint = prefs[KEY_LAST_NOTIFIED_UNREAD] ?: "",
            drawerItems = drawerItems,
            mineMenuItems = mineMenuItems,
            autoCheckUpdatesEnabled = prefs[KEY_AUTO_CHECK_UPDATES] ?: true,
            lastUpdateCheckAtMillis = prefs[KEY_LAST_UPDATE_CHECK_MS] ?: 0L,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.folioDataStore.edit { it[KEY_THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColorEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setFabMode(mode: FabMode) {
        context.folioDataStore.edit { it[KEY_FAB_MODE] = mode.name }
    }

    suspend fun setReselectTabRefresh(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_RESELECT_TAB_REFRESH] = enabled }
    }

    suspend fun markReselectHintShown() {
        context.folioDataStore.edit { it[KEY_HAS_SHOWN_RESELECT_HINT] = true }
    }

    suspend fun markUnreadGroupHintShown() {
        context.folioDataStore.edit { it[KEY_HAS_SHOWN_UNREAD_HINT] = true }
    }

    suspend fun setScrollIdleLoadImage(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_SCROLL_IDLE_LOAD_IMAGE] = enabled }
    }

    suspend fun setAutoHideBarsOnScroll(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_AUTO_HIDE_BARS_ON_SCROLL] = enabled }
    }

    suspend fun setHomeBackToBackground(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_HOME_BACK_TO_BG] = enabled }
    }

    suspend fun setLastSelectedTab(tabIndex: Int) {
        context.folioDataStore.edit { it[KEY_LAST_TAB] = tabIndex.coerceIn(0, 2) }
    }

    suspend fun setSelectedGroupId(gid: String, accountUid: String? = null) {
        context.folioDataStore.edit { prefs ->
            prefs[KEY_SELECTED_GROUP] = gid
            val cleanUid = accountUid?.trim().orEmpty()
            if (cleanUid.isNotEmpty()) {
                val currentMap = prefs[KEY_SELECTED_GROUP_BY_ACCOUNT_JSON]
                    ?.let { raw -> runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
                    .orEmpty()
                    .toMutableMap()
                currentMap[cleanUid] = gid
                prefs[KEY_SELECTED_GROUP_BY_ACCOUNT_JSON] = json.encodeToString(currentMap)
            }
        }
    }

    suspend fun updateDrawerItems(items: List<DrawerItemConfig>) {
        context.folioDataStore.edit { it[KEY_DRAWER_ITEMS_JSON] = json.encodeToString(items) }
    }

    suspend fun setRecordBrowseHistory(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_RECORD_BROWSE_HISTORY] = enabled }
    }

    suspend fun setDetailSwipeTabsEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_DETAIL_SWIPE_TABS] = enabled }
    }

    suspend fun setShowFastRepost(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_SHOW_FAST_REPOST] = enabled }
    }

    suspend fun setGalleryImageQuality(quality: ImageViewQuality) {
        context.folioDataStore.edit { it[KEY_GALLERY_IMAGE_QUALITY] = quality.name }
    }

    suspend fun setDefaultPublishTail(tail: String) {
        context.folioDataStore.edit { it[KEY_DEFAULT_PUBLISH_TAIL] = tail }
    }

    suspend fun setUnreadPollingEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_UNREAD_POLLING_ENABLED] = enabled }
    }

    suspend fun setDmUnreadPollingEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_DM_UNREAD_POLLING_ENABLED] = enabled }
    }

    suspend fun setUnreadPollingIntervalMinutes(minutes: Int) {
        context.folioDataStore.edit { it[KEY_UNREAD_POLLING_INTERVAL] = minutes.coerceIn(15, 60) }
    }

    suspend fun setRecordSearchHistory(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_RECORD_SEARCH_HISTORY] = enabled }
    }

    suspend fun setShowHotSearchInSearch(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_SHOW_HOT_SEARCH] = enabled }
    }

    suspend fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isBlank()) return
        context.folioDataStore.edit { prefs ->
            val current = prefs[KEY_SEARCH_HISTORY_JSON]
                ?.let { raw -> runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull() }
                .orEmpty()
            val updated = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(20)
            prefs[KEY_SEARCH_HISTORY_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun removeSearchHistory(query: String) {
        context.folioDataStore.edit { prefs ->
            val current = prefs[KEY_SEARCH_HISTORY_JSON]
                ?.let { raw -> runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull() }
                .orEmpty()
            val updated = current.filterNot { it == query }
            prefs[KEY_SEARCH_HISTORY_JSON] = json.encodeToString(updated)
        }
    }

    suspend fun clearSearchHistory() {
        context.folioDataStore.edit { it.remove(KEY_SEARCH_HISTORY_JSON) }
    }

    suspend fun setBrowserTextZoom(zoom: Int) {
        context.folioDataStore.edit { it[KEY_BROWSER_TEXT_ZOOM] = zoom.coerceIn(85, 130) }
    }

    suspend fun setStatusFontSizeSp(sizeSp: Int) {
        context.folioDataStore.edit { it[KEY_STATUS_FONT_SIZE_SP] = sizeSp.coerceIn(13, 22) }
    }

    suspend fun setLastNotifiedUnreadFingerprint(fingerprint: String) {
        context.folioDataStore.edit { it[KEY_LAST_NOTIFIED_UNREAD] = fingerprint }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.folioDataStore.edit { it[KEY_ACCENT_PRESET] = preset.name }
    }

    suspend fun setLineSpacingMode(mode: LineSpacingMode) {
        context.folioDataStore.edit { it[KEY_LINE_SPACING] = mode.name }
    }

    suspend fun setTimeFormatMode(mode: TimeFormatMode) {
        context.folioDataStore.edit { it[KEY_TIME_FORMAT] = mode.name }
    }

    suspend fun setAvatarShapeMode(mode: AvatarShapeMode) {
        context.folioDataStore.edit { it[KEY_AVATAR_SHAPE] = mode.name }
    }

    suspend fun setImageCornerMode(mode: ImageCornerMode) {
        context.folioDataStore.edit { it[KEY_IMAGE_CORNER] = mode.name }
    }

    suspend fun setExpertSettingsEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_EXPERT_SETTINGS] = enabled }
    }

    suspend fun updateMineMenuItems(items: List<MineMenuItemConfig>) {
        val normalized = FolioUserPreferences.normalizeMineMenuItems(items)
        context.folioDataStore.edit { it[KEY_MINE_MENU_ITEMS_JSON] = json.encodeToString(normalized) }
    }

    suspend fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setLastUpdateCheckAtMillis(timestampMillis: Long) {
        context.folioDataStore.edit { it[KEY_LAST_UPDATE_CHECK_MS] = timestampMillis }
    }

    suspend fun restoreFromBackup(snapshot: FolioBackupPreferences) {
        val themeMode = runCatching { ThemeMode.valueOf(snapshot.themeMode) }.getOrDefault(ThemeMode.SYSTEM)
        val accentPreset = runCatching { AccentPreset.valueOf(snapshot.accentPreset) }.getOrDefault(AccentPreset.CLASSIC_GALLERY)
        val lineSpacing = runCatching { LineSpacingMode.valueOf(snapshot.lineSpacingMode) }.getOrDefault(LineSpacingMode.STANDARD)
        val timeFormat = runCatching { TimeFormatMode.valueOf(snapshot.timeFormatMode) }.getOrDefault(TimeFormatMode.RELATIVE)
        val avatarShape = runCatching { AvatarShapeMode.valueOf(snapshot.avatarShapeMode) }.getOrDefault(AvatarShapeMode.CIRCLE)
        val imageCorner = runCatching { ImageCornerMode.valueOf(snapshot.imageCornerMode) }.getOrDefault(ImageCornerMode.STANDARD)
        val fabMode = runCatching { FabMode.valueOf(snapshot.fabMode) }.getOrDefault(FabMode.COMPOSE)
        val galleryQuality = runCatching { ImageViewQuality.valueOf(snapshot.galleryImageQuality) }.getOrDefault(ImageViewQuality.HIGH)
        val normalizedMine = FolioUserPreferences.normalizeMineMenuItems(snapshot.mineMenuItems)

        context.folioDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = themeMode.name
            prefs[KEY_DYNAMIC_COLOR] = snapshot.dynamicColorEnabled
            prefs[KEY_ACCENT_PRESET] = accentPreset.name
            prefs[KEY_LINE_SPACING] = lineSpacing.name
            prefs[KEY_TIME_FORMAT] = timeFormat.name
            prefs[KEY_AVATAR_SHAPE] = avatarShape.name
            prefs[KEY_IMAGE_CORNER] = imageCorner.name
            prefs[KEY_EXPERT_SETTINGS] = snapshot.expertSettingsEnabled
            prefs[KEY_FAB_MODE] = fabMode.name
            prefs[KEY_RESELECT_TAB_REFRESH] = snapshot.reselectTabRefresh
            prefs[KEY_SCROLL_IDLE_LOAD_IMAGE] = snapshot.scrollIdleLoadImage
            prefs[KEY_AUTO_HIDE_BARS_ON_SCROLL] = snapshot.autoHideBarsOnScroll
            prefs[KEY_HOME_BACK_TO_BG] = snapshot.homeBackToBackground
            prefs[KEY_RECORD_BROWSE_HISTORY] = snapshot.recordBrowseHistory
            prefs[KEY_DETAIL_SWIPE_TABS] = snapshot.detailSwipeTabsEnabled
            prefs[KEY_SHOW_FAST_REPOST] = snapshot.showFastRepost
            prefs[KEY_GALLERY_IMAGE_QUALITY] = galleryQuality.name
            prefs[KEY_DEFAULT_PUBLISH_TAIL] = snapshot.defaultPublishTail
            prefs[KEY_UNREAD_POLLING_ENABLED] = snapshot.unreadPollingEnabled
            prefs[KEY_UNREAD_POLLING_INTERVAL] = snapshot.unreadPollingIntervalMinutes.coerceIn(15, 60)
            prefs[KEY_RECORD_SEARCH_HISTORY] = snapshot.recordSearchHistory
            prefs[KEY_SHOW_HOT_SEARCH] = snapshot.showHotSearchInSearch
            prefs[KEY_BROWSER_TEXT_ZOOM] = snapshot.browserTextZoom.coerceIn(85, 130)
            prefs[KEY_STATUS_FONT_SIZE_SP] = snapshot.statusFontSizeSp.coerceIn(13, 22)
            prefs[KEY_MINE_MENU_ITEMS_JSON] = json.encodeToString(normalizedMine)
            prefs[KEY_AUTO_CHECK_UPDATES] = snapshot.autoCheckUpdatesEnabled
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        private val KEY_ACCENT_PRESET = stringPreferencesKey("accent_preset")
        private val KEY_LINE_SPACING = stringPreferencesKey("line_spacing_mode")
        private val KEY_TIME_FORMAT = stringPreferencesKey("time_format_mode")
        private val KEY_AVATAR_SHAPE = stringPreferencesKey("avatar_shape_mode")
        private val KEY_IMAGE_CORNER = stringPreferencesKey("image_corner_mode")
        private val KEY_EXPERT_SETTINGS = booleanPreferencesKey("expert_settings_enabled")
        private val KEY_FAB_MODE = stringPreferencesKey("fab_mode")
        private val KEY_RESELECT_TAB_REFRESH = booleanPreferencesKey("reselect_tab_refresh")
        private val KEY_HAS_SHOWN_RESELECT_HINT = booleanPreferencesKey("has_shown_reselect_hint")
        private val KEY_HAS_SHOWN_UNREAD_HINT = booleanPreferencesKey("has_shown_unread_hint")
        private val KEY_SCROLL_IDLE_LOAD_IMAGE = booleanPreferencesKey("scroll_idle_load_image")
        private val KEY_AUTO_HIDE_BARS_ON_SCROLL = booleanPreferencesKey("auto_hide_bars_on_scroll")
        private val KEY_HOME_BACK_TO_BG = booleanPreferencesKey("home_back_to_background")
        private val KEY_SHOW_DRAWER_LEFT = booleanPreferencesKey("show_drawer_from_left")
        private val KEY_LAST_TAB = intPreferencesKey("last_selected_tab")
        private val KEY_SELECTED_GROUP = stringPreferencesKey("selected_group_id")
        private val KEY_SELECTED_GROUP_BY_ACCOUNT_JSON = stringPreferencesKey("selected_group_by_account_json")
        private val KEY_DRAWER_ITEMS_JSON = stringPreferencesKey("drawer_items_json")
        private val KEY_MINE_MENU_ITEMS_JSON = stringPreferencesKey("mine_menu_items_json")
        private val KEY_RECORD_BROWSE_HISTORY = booleanPreferencesKey("record_browse_history")
        private val KEY_DETAIL_SWIPE_TABS = booleanPreferencesKey("detail_swipe_tabs_enabled")
        private val KEY_SHOW_FAST_REPOST = booleanPreferencesKey("show_fast_repost")
        private val KEY_GALLERY_IMAGE_QUALITY = stringPreferencesKey("gallery_image_quality")
        private val KEY_DEFAULT_PUBLISH_TAIL = stringPreferencesKey("default_publish_tail")
        private val KEY_UNREAD_POLLING_ENABLED = booleanPreferencesKey("unread_polling_enabled")
        private val KEY_DM_UNREAD_POLLING_ENABLED = booleanPreferencesKey("dm_unread_polling_enabled")
        private val KEY_UNREAD_POLLING_INTERVAL = intPreferencesKey("unread_polling_interval_minutes")
        private val KEY_RECORD_SEARCH_HISTORY = booleanPreferencesKey("record_search_history")
        private val KEY_SHOW_HOT_SEARCH = booleanPreferencesKey("show_hot_search_in_search")
        private val KEY_SEARCH_HISTORY_JSON = stringPreferencesKey("search_history_json")
        private val KEY_BROWSER_TEXT_ZOOM = intPreferencesKey("browser_text_zoom")
        private val KEY_STATUS_FONT_SIZE_SP = intPreferencesKey("status_font_size_sp")
        private val KEY_LAST_NOTIFIED_UNREAD = stringPreferencesKey("last_notified_unread_fingerprint")
        private val KEY_AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates_enabled")
        private val KEY_LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_at_millis")
    }
}
