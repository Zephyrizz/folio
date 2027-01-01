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
    AUTO("自动", -1),
    STANDARD("标清", 0),
    HIGH("高清", 1),
    ORIGINAL("原画", 2);

    fun resolveTier(isOnWifi: Boolean): Int = when (this) {
        AUTO -> if (isOnWifi) 2 else 1
        STANDARD -> 0
        HIGH -> 1
        ORIGINAL -> 2
    }
}

enum class HomeSwipeMode(val label: String) {
    BOTTOM_BAR("切换底栏"),
    TOP_BAR("切换顶栏"),
    DISABLED("禁用横滑"),
}

enum class UnreadBadgeStyle(val label: String) {
    NUMBER_AND_DOT("数字+红点"),
    DOT_ONLY("仅小圆点"),
    HIDDEN("不显示红点"),
}

enum class VideoQualityPreference(val label: String) {
    AUTO("自动"),
    HIGH("优先高画质"),
    STANDARD("优先标清");

    fun preferHighQuality(isOnWifi: Boolean): Boolean = when (this) {
        AUTO -> isOnWifi
        HIGH -> true
        STANDARD -> false
    }
}

enum class CommentSortPreference(val label: String) {
    HOT("按热度"),
    TIME("按时间"),
}

enum class UnreadBadgeCategory(val key: String, val label: String) {
    COMMENT("comment", "评论"),
    MENTION("mention", "@我"),
    LIKE("like", "赞"),
    FOLLOWER("follower", "新粉丝"),
    DM("dm", "私聊");

    companion object {
        fun defaultKeys(): Set<String> = entries.map { it.key }.toSet()
    }
}

enum class AccentPreset(val label: String) {
    CLASSIC_GALLERY("原版"),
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

enum class CacheSizeLimit(val label: String, val maxSizeMb: Int) {
    MB_100("100 MB", 100),
    MB_250("250 MB", 250),
    MB_500("500 MB", 500),
    GB_1("1 GB", 1024),
    MANUAL_ONLY("仅手动", 0);

    val isAutoManaged: Boolean
        get() = maxSizeMb > 0

    val maxTotalBytes: Long
        get() = if (isAutoManaged) maxSizeMb.toLong() * 1024L * 1024L else Long.MAX_VALUE

    val coilDiskCacheBytes: Long
        get() = if (isAutoManaged) {
            (maxTotalBytes * 0.75).toLong()
        } else {
            2L * 1024L * 1024L * 1024L
        }

    val longImageMaxBytes: Long
        get() = if (isAutoManaged) {
            maxOf(24L * 1024L * 1024L, (maxTotalBytes * 0.25).toLong())
        } else {
            Long.MAX_VALUE
        }

    val longImageTargetBytes: Long
        get() = if (isAutoManaged) {
            (longImageMaxBytes * 0.80).toLong()
        } else {
            Long.MAX_VALUE
        }

    val webCacheHighWaterBytes: Long
        get() = if (isAutoManaged) {
            maxOf(64L * 1024L * 1024L, (maxTotalBytes * 0.35).toLong())
        } else {
            Long.MAX_VALUE
        }
}

@Serializable
data class HotSearchCategoryConfig(
    val id: String,
    val enabled: Boolean = true,
)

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
    val lastSeenLikeIdByAccount: Map<String, String> = emptyMap(),
    val recordBrowseHistory: Boolean = true,
    val detailSwipeTabsEnabled: Boolean = true,
    val showFastRepost: Boolean = false,
    val galleryImageQuality: ImageViewQuality = ImageViewQuality.AUTO,
    val saveOriginalImageByDefault: Boolean = true,
    val videoQualityPreference: VideoQualityPreference = VideoQualityPreference.AUTO,
    val showMediaInfoBadges: Boolean = false,
    val defaultCommentSort: CommentSortPreference = CommentSortPreference.HOT,
    val showAuthorBadgeInComments: Boolean = true,
    val openLinksInExternalBrowser: Boolean = false,
    val showStatusDividers: Boolean = true,
    val hideHotTab: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val predictiveBackEnabled: Boolean = true,
    val homeSwipeMode: HomeSwipeMode = HomeSwipeMode.BOTTOM_BAR,
    val doubleTapTopBarRefresh: Boolean = true,
    val autoRefreshOnLaunch: Boolean = true,
    val autoRefreshOnGroupSwitch: Boolean = true,
    val refreshKeepPosition: Boolean = false,
    val longPressLikeEnabled: Boolean = false,
    val unreadBadgeStyle: UnreadBadgeStyle = UnreadBadgeStyle.DOT_ONLY,
    val unreadBadgeCategories: Set<String> = UnreadBadgeCategory.defaultKeys(),
    val defaultPublishTail: String = "",
    val unreadPollingEnabled: Boolean = true,
    val dmUnreadPollingEnabled: Boolean = true,
    val unreadPollingIntervalMinutes: Int = 30,
    val recordSearchHistory: Boolean = true,
    val showHotSearchInSearch: Boolean = true,
    val hotSearchCategories: List<HotSearchCategoryConfig> = defaultHotSearchCategories(),
    val searchHistory: List<String> = emptyList(),
    val browserTextZoom: Int = 100,
    val statusFontSizeSp: Int = 16,
    val lastNotifiedUnreadFingerprint: String = "",
    val drawerItems: List<DrawerItemConfig> = defaultDrawerItems(),
    val mineMenuItems: List<MineMenuItemConfig> = defaultMineMenuItems(),
    val autoCheckUpdatesEnabled: Boolean = true,
    val lastUpdateCheckAtMillis: Long = 0L,
    val cacheSizeLimit: CacheSizeLimit = CacheSizeLimit.MB_250,
    val lastAutoCacheCleanAtMillis: Long = 0L,
) {
    /** Returns the remembered group ID for [accountUid], falling back to global [selectedGroupId]. */
    fun selectedGroupForAccount(accountUid: String?): String {
        val uid = accountUid?.trim().orEmpty()
        if (uid.isNotEmpty()) {
            selectedGroupByAccount[uid]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return selectedGroupId
    }

    fun lastSeenLikeIdForAccount(accountUid: String?): String? {
        val uid = accountUid?.trim().orEmpty()
        if (uid.isEmpty()) return null
        return lastSeenLikeIdByAccount[uid]?.takeIf { it.isNotBlank() }
    }

    companion object {
        fun defaultHotSearchCategories(): List<HotSearchCategoryConfig> = listOf(
            HotSearchCategoryConfig("realtime", enabled = true),
            HotSearchCategoryConfig("mine", enabled = true),
            HotSearchCategoryConfig("entertainment", enabled = true),
            HotSearchCategoryConfig("social", enabled = true),
            HotSearchCategoryConfig("technology", enabled = true),
            HotSearchCategoryConfig("life", enabled = true),
            HotSearchCategoryConfig("sport", enabled = true),
            HotSearchCategoryConfig("acg", enabled = true),
        )

        fun normalizeHotSearchCategories(saved: List<HotSearchCategoryConfig>): List<HotSearchCategoryConfig> {
            val defaults = defaultHotSearchCategories()
            val defaultIds = defaults.map { it.id }.toSet()
            val seen = mutableSetOf<String>()
            val result = mutableListOf<HotSearchCategoryConfig>()
            for (item in saved) {
                if (item.id !in defaultIds) continue
                if (!seen.add(item.id)) continue
                result += HotSearchCategoryConfig(id = item.id, enabled = item.enabled)
            }
            for (base in defaults) {
                if (seen.add(base.id)) {
                    result += base
                }
            }
            if (result.none { it.enabled } && result.isNotEmpty()) {
                result[0] = result[0].copy(enabled = true)
            }
            return result
        }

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
            ?: ImageViewQuality.AUTO
        val homeSwipeMode = prefs[KEY_HOME_SWIPE_MODE]
            ?.let { runCatching { HomeSwipeMode.valueOf(it) }.getOrNull() }
            ?: HomeSwipeMode.BOTTOM_BAR
        val unreadBadgeStyle = prefs[KEY_UNREAD_BADGE_STYLE]
            ?.let { runCatching { UnreadBadgeStyle.valueOf(it) }.getOrNull() }
            ?: UnreadBadgeStyle.DOT_ONLY
        val videoQualityPreference = prefs[KEY_VIDEO_QUALITY_PREF]
            ?.let { runCatching { VideoQualityPreference.valueOf(it) }.getOrNull() }
            ?: VideoQualityPreference.AUTO
        val defaultCommentSort = prefs[KEY_DEFAULT_COMMENT_SORT]
            ?.let { runCatching { CommentSortPreference.valueOf(it) }.getOrNull() }
            ?: CommentSortPreference.HOT
        val unreadBadgeCategories = prefs[KEY_UNREAD_BADGE_CATEGORIES_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<Set<String>>(raw) }.getOrNull() }
            ?: UnreadBadgeCategory.defaultKeys()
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
        val cacheSizeLimit = prefs[KEY_CACHE_SIZE_LIMIT]
            ?.let { runCatching { CacheSizeLimit.valueOf(it) }.getOrNull() }
            ?: CacheSizeLimit.MB_250
        val drawerItems = prefs[KEY_DRAWER_ITEMS_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<List<DrawerItemConfig>>(raw) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
            ?: FolioUserPreferences.defaultDrawerItems()
        val mineMenuItems = prefs[KEY_MINE_MENU_ITEMS_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<List<MineMenuItemConfig>>(raw) }.getOrNull() }
            ?.let { FolioUserPreferences.normalizeMineMenuItems(it) }
            ?: FolioUserPreferences.defaultMineMenuItems()
        val hotSearchCategories = prefs[KEY_HOT_SEARCH_CATEGORIES_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<List<HotSearchCategoryConfig>>(raw) }.getOrNull() }
            ?.let { FolioUserPreferences.normalizeHotSearchCategories(it) }
            ?: FolioUserPreferences.defaultHotSearchCategories()
        val searchHistory = prefs[KEY_SEARCH_HISTORY_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull() }
            .orEmpty()
        val selectedGroupByAccount = prefs[KEY_SELECTED_GROUP_BY_ACCOUNT_JSON]
            ?.let { raw -> runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
            .orEmpty()
        val lastSeenLikeIdByAccount = prefs[KEY_LAST_SEEN_LIKE_BY_ACCOUNT_JSON]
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
            lastSeenLikeIdByAccount = lastSeenLikeIdByAccount,
            recordBrowseHistory = prefs[KEY_RECORD_BROWSE_HISTORY] ?: true,
            detailSwipeTabsEnabled = prefs[KEY_DETAIL_SWIPE_TABS] ?: true,
            showFastRepost = prefs[KEY_SHOW_FAST_REPOST] ?: false,
            galleryImageQuality = galleryImageQuality,
            saveOriginalImageByDefault = prefs[KEY_SAVE_ORIGINAL_IMAGE] ?: true,
            videoQualityPreference = videoQualityPreference,
            showMediaInfoBadges = prefs[KEY_SHOW_MEDIA_INFO_BADGES] ?: false,
            defaultCommentSort = defaultCommentSort,
            showAuthorBadgeInComments = prefs[KEY_SHOW_AUTHOR_BADGE_IN_COMMENTS] ?: true,
            openLinksInExternalBrowser = prefs[KEY_OPEN_LINKS_EXTERNAL] ?: false,
            showStatusDividers = prefs[KEY_SHOW_STATUS_DIVIDERS] ?: true,
            hideHotTab = prefs[KEY_HIDE_HOT_TAB] ?: false,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED] ?: true,
            predictiveBackEnabled = prefs[KEY_PREDICTIVE_BACK] ?: true,
            homeSwipeMode = homeSwipeMode,
            doubleTapTopBarRefresh = prefs[KEY_DOUBLE_TAP_TOP_BAR_REFRESH] ?: true,
            autoRefreshOnLaunch = prefs[KEY_AUTO_REFRESH_ON_LAUNCH] ?: true,
            autoRefreshOnGroupSwitch = prefs[KEY_AUTO_REFRESH_ON_GROUP_SWITCH] ?: true,
            refreshKeepPosition = prefs[KEY_REFRESH_KEEP_POSITION] ?: false,
            longPressLikeEnabled = prefs[KEY_LONG_PRESS_LIKE] ?: false,
            unreadBadgeStyle = unreadBadgeStyle,
            unreadBadgeCategories = unreadBadgeCategories,
            defaultPublishTail = prefs[KEY_DEFAULT_PUBLISH_TAIL] ?: "",
            unreadPollingEnabled = prefs[KEY_UNREAD_POLLING_ENABLED] ?: true,
            dmUnreadPollingEnabled = prefs[KEY_DM_UNREAD_POLLING_ENABLED] ?: true,
            unreadPollingIntervalMinutes = (prefs[KEY_UNREAD_POLLING_INTERVAL] ?: 30).coerceIn(15, 60),
            recordSearchHistory = prefs[KEY_RECORD_SEARCH_HISTORY] ?: true,
            showHotSearchInSearch = prefs[KEY_SHOW_HOT_SEARCH] ?: true,
            hotSearchCategories = hotSearchCategories,
            searchHistory = searchHistory,
            browserTextZoom = (prefs[KEY_BROWSER_TEXT_ZOOM] ?: 100).coerceIn(85, 130),
            statusFontSizeSp = (prefs[KEY_STATUS_FONT_SIZE_SP] ?: 16).coerceIn(13, 22),
            lastNotifiedUnreadFingerprint = prefs[KEY_LAST_NOTIFIED_UNREAD] ?: "",
            drawerItems = drawerItems,
            mineMenuItems = mineMenuItems,
            autoCheckUpdatesEnabled = prefs[KEY_AUTO_CHECK_UPDATES] ?: true,
            lastUpdateCheckAtMillis = prefs[KEY_LAST_UPDATE_CHECK_MS] ?: 0L,
            cacheSizeLimit = cacheSizeLimit,
            lastAutoCacheCleanAtMillis = prefs[KEY_LAST_AUTO_CACHE_CLEAN_MS] ?: 0L,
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

    suspend fun setSaveOriginalImageByDefault(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_SAVE_ORIGINAL_IMAGE] = enabled }
    }

    suspend fun setVideoQualityPreference(pref: VideoQualityPreference) {
        context.folioDataStore.edit { it[KEY_VIDEO_QUALITY_PREF] = pref.name }
    }

    suspend fun setShowMediaInfoBadges(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_SHOW_MEDIA_INFO_BADGES] = enabled }
    }

    suspend fun setDefaultCommentSort(pref: CommentSortPreference) {
        context.folioDataStore.edit { it[KEY_DEFAULT_COMMENT_SORT] = pref.name }
    }

    suspend fun setShowAuthorBadgeInComments(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_SHOW_AUTHOR_BADGE_IN_COMMENTS] = enabled }
    }

    suspend fun setOpenLinksInExternalBrowser(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_OPEN_LINKS_EXTERNAL] = enabled }
    }

    suspend fun setShowStatusDividers(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_SHOW_STATUS_DIVIDERS] = enabled }
    }

    suspend fun setHideHotTab(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_HIDE_HOT_TAB] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setPredictiveBackEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_PREDICTIVE_BACK] = enabled }
    }

    suspend fun setHomeSwipeMode(mode: HomeSwipeMode) {
        context.folioDataStore.edit { it[KEY_HOME_SWIPE_MODE] = mode.name }
    }

    suspend fun setDoubleTapTopBarRefresh(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_DOUBLE_TAP_TOP_BAR_REFRESH] = enabled }
    }

    suspend fun setAutoRefreshOnLaunch(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_AUTO_REFRESH_ON_LAUNCH] = enabled }
    }

    suspend fun setAutoRefreshOnGroupSwitch(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_AUTO_REFRESH_ON_GROUP_SWITCH] = enabled }
    }

    suspend fun setRefreshKeepPosition(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_REFRESH_KEEP_POSITION] = enabled }
    }

    suspend fun setLongPressLikeEnabled(enabled: Boolean) {
        context.folioDataStore.edit { it[KEY_LONG_PRESS_LIKE] = enabled }
    }

    suspend fun setUnreadBadgeStyle(style: UnreadBadgeStyle) {
        context.folioDataStore.edit { it[KEY_UNREAD_BADGE_STYLE] = style.name }
    }

    suspend fun setUnreadBadgeCategories(categories: Set<String>) {
        val valid = UnreadBadgeCategory.defaultKeys()
        val filtered = categories.intersect(valid)
        context.folioDataStore.edit { it[KEY_UNREAD_BADGE_CATEGORIES_JSON] = json.encodeToString(filtered) }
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

    suspend fun setHotSearchCategories(items: List<HotSearchCategoryConfig>) {
        val normalized = FolioUserPreferences.normalizeHotSearchCategories(items)
        context.folioDataStore.edit { it[KEY_HOT_SEARCH_CATEGORIES_JSON] = json.encodeToString(normalized) }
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

    suspend fun setLastSeenLikeId(accountUid: String, likeId: String) {
        val cleanUid = accountUid.trim()
        val cleanId = likeId.trim()
        if (cleanUid.isEmpty() || cleanId.isEmpty()) return
        context.folioDataStore.edit { prefs ->
            val currentMap = prefs[KEY_LAST_SEEN_LIKE_BY_ACCOUNT_JSON]
                ?.let { raw -> runCatching { json.decodeFromString<Map<String, String>>(raw) }.getOrNull() }
                .orEmpty()
                .toMutableMap()
            currentMap[cleanUid] = cleanId
            prefs[KEY_LAST_SEEN_LIKE_BY_ACCOUNT_JSON] = json.encodeToString(currentMap)
        }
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

    suspend fun setCacheSizeLimit(limit: CacheSizeLimit) {
        context.folioDataStore.edit { it[KEY_CACHE_SIZE_LIMIT] = limit.name }
        syncCacheSizeLimitMirror(context, limit)
    }

    suspend fun setLastAutoCacheCleanAtMillis(timestampMillis: Long) {
        context.folioDataStore.edit { it[KEY_LAST_AUTO_CACHE_CLEAN_MS] = timestampMillis }
    }

    suspend fun restoreFromBackup(snapshot: FolioBackupPreferences) {
        val themeMode = runCatching { ThemeMode.valueOf(snapshot.themeMode) }.getOrDefault(ThemeMode.SYSTEM)
        val accentPreset = runCatching { AccentPreset.valueOf(snapshot.accentPreset) }.getOrDefault(AccentPreset.CLASSIC_GALLERY)
        val lineSpacing = runCatching { LineSpacingMode.valueOf(snapshot.lineSpacingMode) }.getOrDefault(LineSpacingMode.STANDARD)
        val timeFormat = runCatching { TimeFormatMode.valueOf(snapshot.timeFormatMode) }.getOrDefault(TimeFormatMode.RELATIVE)
        val avatarShape = runCatching { AvatarShapeMode.valueOf(snapshot.avatarShapeMode) }.getOrDefault(AvatarShapeMode.CIRCLE)
        val imageCorner = runCatching { ImageCornerMode.valueOf(snapshot.imageCornerMode) }.getOrDefault(ImageCornerMode.STANDARD)
        val fabMode = runCatching { FabMode.valueOf(snapshot.fabMode) }.getOrDefault(FabMode.COMPOSE)
        val galleryQuality = runCatching { ImageViewQuality.valueOf(snapshot.galleryImageQuality) }.getOrDefault(ImageViewQuality.AUTO)
        val homeSwipeMode = runCatching { HomeSwipeMode.valueOf(snapshot.homeSwipeMode) }.getOrDefault(HomeSwipeMode.BOTTOM_BAR)
        val unreadBadgeStyle = runCatching { UnreadBadgeStyle.valueOf(snapshot.unreadBadgeStyle) }.getOrDefault(UnreadBadgeStyle.DOT_ONLY)
        val videoQualityPref = runCatching { VideoQualityPreference.valueOf(snapshot.videoQualityPreference) }.getOrDefault(VideoQualityPreference.AUTO)
        val commentSortPref = runCatching { CommentSortPreference.valueOf(snapshot.defaultCommentSort) }.getOrDefault(CommentSortPreference.HOT)
        val cacheSizeLimit = runCatching { CacheSizeLimit.valueOf(snapshot.cacheSizeLimit) }.getOrDefault(CacheSizeLimit.MB_250)
        val validCategories = UnreadBadgeCategory.defaultKeys()
        val badgeCategories = snapshot.unreadBadgeCategories.intersect(validCategories)
        val normalizedMine = FolioUserPreferences.normalizeMineMenuItems(snapshot.mineMenuItems)
        val normalizedHotCategories = FolioUserPreferences.normalizeHotSearchCategories(snapshot.hotSearchCategories)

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
            prefs[KEY_SAVE_ORIGINAL_IMAGE] = snapshot.saveOriginalImageByDefault
            prefs[KEY_VIDEO_QUALITY_PREF] = videoQualityPref.name
            prefs[KEY_SHOW_MEDIA_INFO_BADGES] = snapshot.showMediaInfoBadges
            prefs[KEY_DEFAULT_COMMENT_SORT] = commentSortPref.name
            prefs[KEY_SHOW_AUTHOR_BADGE_IN_COMMENTS] = snapshot.showAuthorBadgeInComments
            prefs[KEY_OPEN_LINKS_EXTERNAL] = snapshot.openLinksInExternalBrowser
            prefs[KEY_SHOW_STATUS_DIVIDERS] = snapshot.showStatusDividers
            prefs[KEY_HIDE_HOT_TAB] = snapshot.hideHotTab
            prefs[KEY_HAPTICS_ENABLED] = snapshot.hapticsEnabled
            prefs[KEY_PREDICTIVE_BACK] = snapshot.predictiveBackEnabled
            prefs[KEY_HOME_SWIPE_MODE] = homeSwipeMode.name
            prefs[KEY_DOUBLE_TAP_TOP_BAR_REFRESH] = snapshot.doubleTapTopBarRefresh
            prefs[KEY_AUTO_REFRESH_ON_LAUNCH] = snapshot.autoRefreshOnLaunch
            prefs[KEY_AUTO_REFRESH_ON_GROUP_SWITCH] = snapshot.autoRefreshOnGroupSwitch
            prefs[KEY_REFRESH_KEEP_POSITION] = snapshot.refreshKeepPosition
            prefs[KEY_LONG_PRESS_LIKE] = snapshot.longPressLikeEnabled
            prefs[KEY_UNREAD_BADGE_STYLE] = unreadBadgeStyle.name
            prefs[KEY_UNREAD_BADGE_CATEGORIES_JSON] = json.encodeToString(badgeCategories)
            prefs[KEY_DEFAULT_PUBLISH_TAIL] = snapshot.defaultPublishTail
            prefs[KEY_UNREAD_POLLING_ENABLED] = snapshot.unreadPollingEnabled
            prefs[KEY_UNREAD_POLLING_INTERVAL] = snapshot.unreadPollingIntervalMinutes.coerceIn(15, 60)
            prefs[KEY_RECORD_SEARCH_HISTORY] = snapshot.recordSearchHistory
            prefs[KEY_SHOW_HOT_SEARCH] = snapshot.showHotSearchInSearch
            prefs[KEY_HOT_SEARCH_CATEGORIES_JSON] = json.encodeToString(normalizedHotCategories)
            prefs[KEY_BROWSER_TEXT_ZOOM] = snapshot.browserTextZoom.coerceIn(85, 130)
            prefs[KEY_STATUS_FONT_SIZE_SP] = snapshot.statusFontSizeSp.coerceIn(13, 22)
            prefs[KEY_MINE_MENU_ITEMS_JSON] = json.encodeToString(normalizedMine)
            prefs[KEY_AUTO_CHECK_UPDATES] = snapshot.autoCheckUpdatesEnabled
            prefs[KEY_CACHE_SIZE_LIMIT] = cacheSizeLimit.name
        }
        syncCacheSizeLimitMirror(context, cacheSizeLimit)
    }

    companion object {
        private const val CACHE_POLICY_SYNC_PREFS = "folio_cache_policy_sync"
        private const val SYNC_KEY_CACHE_SIZE_LIMIT = "cache_size_limit"

        fun readCacheSizeLimitSync(context: Context): CacheSizeLimit {
            val raw = context.applicationContext
                .getSharedPreferences(CACHE_POLICY_SYNC_PREFS, Context.MODE_PRIVATE)
                .getString(SYNC_KEY_CACHE_SIZE_LIMIT, null)
            return raw
                ?.let { runCatching { CacheSizeLimit.valueOf(it) }.getOrNull() }
                ?: CacheSizeLimit.MB_250
        }

        fun syncCacheSizeLimitMirror(context: Context, limit: CacheSizeLimit) {
            context.applicationContext
                .getSharedPreferences(CACHE_POLICY_SYNC_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(SYNC_KEY_CACHE_SIZE_LIMIT, limit.name)
                .apply()
        }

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
        private val KEY_LAST_SEEN_LIKE_BY_ACCOUNT_JSON = stringPreferencesKey("last_seen_like_by_account_json")
        private val KEY_DRAWER_ITEMS_JSON = stringPreferencesKey("drawer_items_json")
        private val KEY_MINE_MENU_ITEMS_JSON = stringPreferencesKey("mine_menu_items_json")
        private val KEY_RECORD_BROWSE_HISTORY = booleanPreferencesKey("record_browse_history")
        private val KEY_DETAIL_SWIPE_TABS = booleanPreferencesKey("detail_swipe_tabs_enabled")
        private val KEY_SHOW_FAST_REPOST = booleanPreferencesKey("show_fast_repost")
        private val KEY_GALLERY_IMAGE_QUALITY = stringPreferencesKey("gallery_image_quality")
        private val KEY_SAVE_ORIGINAL_IMAGE = booleanPreferencesKey("save_original_image_by_default")
        private val KEY_VIDEO_QUALITY_PREF = stringPreferencesKey("video_quality_preference")
        private val KEY_SHOW_MEDIA_INFO_BADGES = booleanPreferencesKey("show_media_info_badges")
        private val KEY_DEFAULT_COMMENT_SORT = stringPreferencesKey("default_comment_sort")
        private val KEY_SHOW_AUTHOR_BADGE_IN_COMMENTS = booleanPreferencesKey("show_author_badge_in_comments")
        private val KEY_OPEN_LINKS_EXTERNAL = booleanPreferencesKey("open_links_in_external_browser")
        private val KEY_SHOW_STATUS_DIVIDERS = booleanPreferencesKey("show_status_dividers")
        private val KEY_HIDE_HOT_TAB = booleanPreferencesKey("hide_hot_tab")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_PREDICTIVE_BACK = booleanPreferencesKey("predictive_back_enabled")
        private val KEY_HOME_SWIPE_MODE = stringPreferencesKey("home_swipe_mode")
        private val KEY_DOUBLE_TAP_TOP_BAR_REFRESH = booleanPreferencesKey("double_tap_top_bar_refresh")
        private val KEY_AUTO_REFRESH_ON_LAUNCH = booleanPreferencesKey("auto_refresh_on_launch")
        private val KEY_AUTO_REFRESH_ON_GROUP_SWITCH = booleanPreferencesKey("auto_refresh_on_group_switch")
        private val KEY_REFRESH_KEEP_POSITION = booleanPreferencesKey("refresh_keep_position")
        private val KEY_LONG_PRESS_LIKE = booleanPreferencesKey("long_press_like_enabled")
        private val KEY_UNREAD_BADGE_STYLE = stringPreferencesKey("unread_badge_style")
        private val KEY_UNREAD_BADGE_CATEGORIES_JSON = stringPreferencesKey("unread_badge_categories_json")
        private val KEY_DEFAULT_PUBLISH_TAIL = stringPreferencesKey("default_publish_tail")
        private val KEY_UNREAD_POLLING_ENABLED = booleanPreferencesKey("unread_polling_enabled")
        private val KEY_DM_UNREAD_POLLING_ENABLED = booleanPreferencesKey("dm_unread_polling_enabled")
        private val KEY_UNREAD_POLLING_INTERVAL = intPreferencesKey("unread_polling_interval_minutes")
        private val KEY_RECORD_SEARCH_HISTORY = booleanPreferencesKey("record_search_history")
        private val KEY_SHOW_HOT_SEARCH = booleanPreferencesKey("show_hot_search_in_search")
        private val KEY_HOT_SEARCH_CATEGORIES_JSON = stringPreferencesKey("hot_search_categories_json")
        private val KEY_SEARCH_HISTORY_JSON = stringPreferencesKey("search_history_json")
        private val KEY_BROWSER_TEXT_ZOOM = intPreferencesKey("browser_text_zoom")
        private val KEY_STATUS_FONT_SIZE_SP = intPreferencesKey("status_font_size_sp")
        private val KEY_LAST_NOTIFIED_UNREAD = stringPreferencesKey("last_notified_unread_fingerprint")
        private val KEY_AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates_enabled")
        private val KEY_LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_at_millis")
        private val KEY_CACHE_SIZE_LIMIT = stringPreferencesKey("cache_size_limit")
        private val KEY_LAST_AUTO_CACHE_CLEAN_MS = longPreferencesKey("last_auto_cache_clean_at_millis")
    }
}
