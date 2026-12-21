package com.folio.feature.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.folio.core.database.AccentPreset
import com.folio.core.database.AvatarShapeMode
import com.folio.core.database.CacheSizeLimit
import com.folio.core.database.CommentSortPreference
import com.folio.core.database.FabMode
import com.folio.core.database.HomeSwipeMode
import com.folio.core.database.ImageCornerMode
import com.folio.core.database.ImageViewQuality
import com.folio.core.database.LineSpacingMode
import com.folio.core.database.MineMenuItemConfig
import com.folio.core.database.FolioUserPreferences
import com.folio.core.database.ThemeMode
import com.folio.core.database.TimeFormatMode
import com.folio.core.database.UnreadBadgeCategory
import com.folio.core.database.UnreadBadgeStyle
import com.folio.core.database.VideoQualityPreference
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioSwitch
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.rememberFolioHaptics
import com.folio.core.ui.folioRecessedWell
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: FolioUserPreferences,
    accountCount: Int,
    blacklistCount: Int,
    browseHistoryCount: Int,
    appVersionName: String,
    notificationPermissionGranted: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onBack: () -> Unit,
    onOpenAccountManager: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenM05Diagnostics: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAccentPresetChange: (AccentPreset) -> Unit,
    onExpertSettingsChange: (Boolean) -> Unit,
    onUpdateMineMenuItems: (List<MineMenuItemConfig>) -> Unit,
    onStatusFontSizeChange: (Int) -> Unit,
    onLineSpacingChange: (LineSpacingMode) -> Unit,
    onTimeFormatChange: (TimeFormatMode) -> Unit,
    onAvatarShapeChange: (AvatarShapeMode) -> Unit,
    onImageCornerChange: (ImageCornerMode) -> Unit,
    onGalleryImageQualityChange: (ImageViewQuality) -> Unit,
    onSaveOriginalImageChange: (Boolean) -> Unit = {},
    onVideoQualityPrefChange: (VideoQualityPreference) -> Unit = {},
    onDefaultCommentSortChange: (CommentSortPreference) -> Unit = {},
    onShowAuthorBadgeInCommentsChange: (Boolean) -> Unit = {},
    onOpenLinksExternalChange: (Boolean) -> Unit = {},
    onShowStatusDividersChange: (Boolean) -> Unit = {},
    onHideHotTabChange: (Boolean) -> Unit = {},
    onHapticsEnabledChange: (Boolean) -> Unit = {},
    onHomeSwipeModeChange: (HomeSwipeMode) -> Unit = {},
    onDoubleTapTopBarRefreshChange: (Boolean) -> Unit = {},
    onAutoRefreshOnLaunchChange: (Boolean) -> Unit = {},
    onAutoRefreshOnGroupSwitchChange: (Boolean) -> Unit = {},
    onRefreshKeepPositionChange: (Boolean) -> Unit = {},
    onLongPressLikeChange: (Boolean) -> Unit = {},
    onUnreadBadgeStyleChange: (UnreadBadgeStyle) -> Unit = {},
    onUnreadBadgeCategoriesChange: (Set<String>) -> Unit = {},
    onShowHotSearchChange: (Boolean) -> Unit = {},
    onBrowserTextZoomChange: (Int) -> Unit,
    onDefaultPublishTailChange: (String) -> Unit,
    onFabModeChange: (FabMode) -> Unit,
    onAutoHideBarsChange: (Boolean) -> Unit,
    onReselectRefreshChange: (Boolean) -> Unit,
    onScrollIdleImageChange: (Boolean) -> Unit,
    onDetailSwipeTabsChange: (Boolean) -> Unit,
    onShowFastRepostChange: (Boolean) -> Unit,
    onHomeBackChange: (Boolean) -> Unit,
    onUnreadPollingChange: (Boolean) -> Unit,
    onDmUnreadPollingChange: (Boolean) -> Unit = {},
    onUnreadIntervalChange: (Int) -> Unit,
    onRecordHistoryChange: (Boolean) -> Unit,
    onClearBrowseHistory: () -> Unit,
    onRecordSearchHistoryChange: (Boolean) -> Unit,
    onClearSearchHistory: () -> Unit,
    onInspectCache: suspend () -> CacheBreakdown,
    onClearCache: suspend () -> Long,
    onCacheSizeLimitChange: suspend (CacheSizeLimit) -> Unit = {},
    onRequestExportBackup: (passphrase: String) -> Unit,
    onRequestImportBackup: () -> Unit,
    onAutoCheckUpdatesChange: (Boolean) -> Unit = {},
    isCheckingUpdate: Boolean = false,
    updateStatusText: String? = null,
    onCheckUpdateNow: () -> Unit = {},
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val scope = rememberCoroutineScope()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val expert = preferences.expertSettingsEnabled

    var showMineEditor by remember { mutableStateOf(false) }
    var showTailDialog by remember { mutableStateOf(false) }
    var showClearCacheConfirm by remember { mutableStateOf(false) }
    var showExportPassphraseDialog by remember { mutableStateOf(false) }
    var cacheBreakdown by remember { mutableStateOf<CacheBreakdown?>(null) }
    var cacheWorking by remember { mutableStateOf(false) }
    var cacheMessage by remember { mutableStateOf<String?>(null) }
    var aboutTapCount by remember { mutableIntStateOf(0) }
    var lastAboutTapMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        cacheBreakdown = onInspectCache()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas),
    ) {
        // Minimal 54dp Top Bar (`UI_DESIGN_SPEC.md`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = tokens.inkPrimary,
                    )
                }
                Text(
                    text = "设置",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.inkPrimary,
                )
            }

            // Concise / Expert layer toggle
            Row(
                modifier = Modifier
                    .padding(end = 12.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ModeToggleChip(
                    label = "简洁",
                    selected = !expert,
                    onClick = {
                        if (expert) {
                            haptics.tick()
                            onExpertSettingsChange(false)
                        }
                    },
                )
                ModeToggleChip(
                    label = "专家",
                    selected = expert,
                    onClick = {
                        if (!expert) {
                            haptics.tick()
                            onExpertSettingsChange(true)
                        }
                    },
                )
            }
        }
        FolioHairlineDivider()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.canvas),
            contentPadding = PaddingValues(
                start = tokens.gutter,
                end = tokens.gutter,
                top = 16.dp,
                bottom = 28.dp + navBarBottom,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Account & Security
            item(key = "sec_account") {
                SettingsSection(title = "账号与安全") {
                    FolioGroupedCard {
                        FolioGroupedRow(
                            title = "账号管理",
                            leadingIcon = Icons.Rounded.SwapHoriz,
                            trailingText = if (accountCount > 0) "$accountCount 个账号" else "未登录",
                            onClick = onOpenAccountManager,
                        )
                        FolioGroupedRow(
                            title = "凭据硬件加密",
                            subtitle = "Android Keystore + Tink AES-256 保护",
                            leadingIcon = Icons.Rounded.VerifiedUser,
                            trailingText = "已启用",
                            showChevron = false,
                        )
                        FolioGroupedRow(
                            title = "本地黑名单",
                            leadingIcon = Icons.Rounded.Block,
                            trailingText = if (blacklistCount > 0) "$blacklistCount 条规则" else "未设置",
                            showDivider = false,
                            onClick = onOpenBlacklist,
                        )
                    }
                }
            }

            // 2. Appearance & Theme
            item(key = "sec_appearance") {
                SettingsSection(title = "外观与主题") {
                    FolioGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "外观模式",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = tokens.inkPrimary,
                            )
                            PillOptionRow(
                                options = ThemeMode.entries,
                                selected = preferences.themeMode,
                                labelOf = { it.label },
                                onSelect = {
                                    haptics.tick()
                                    onThemeModeChange(it)
                                },
                            )
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "点缀色",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                Text(
                                    text = if (preferences.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        "当前由壁纸动态取色接管"
                                    } else {
                                        preferences.accentPreset.label
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                AccentPreset.entries.forEach { preset ->
                                    AccentPresetChip(
                                        preset = preset,
                                        selected = preferences.accentPreset == preset &&
                                            !(preferences.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S),
                                        isDark = tokens.isDark,
                                        onClick = {
                                            haptics.tick()
                                            if (preferences.dynamicColorEnabled) {
                                                onDynamicColorChange(false)
                                            }
                                            onAccentPresetChange(preset)
                                        },
                                    )
                                }
                            }
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        FolioGroupedRow(
                            title = "壁纸动态取色",
                            subtitle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                "关闭时使用纯正画廊四阶色板"
                            } else {
                                "需要 Android 12 及以上系统"
                            },
                            leadingIcon = Icons.Rounded.Palette,
                            showChevron = false,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                                    onCheckedChange = { checked ->
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            onDynamicColorChange(checked)
                                        }
                                    },
                                )
                            },
                        )

                        FolioGroupedRow(
                            title = "定制「我的」页入口",
                            subtitle = "调整排序与隐藏不常用入口",
                            leadingIcon = Icons.Rounded.Tune,
                            onClick = { showMineEditor = true },
                        )

                        FolioGroupedRow(
                            title = "显示微博分割线",
                            subtitle = "关闭后卡片之间保持纯粹画廊留白",
                            showChevron = false,
                            showDivider = expert,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.showStatusDividers,
                                    onCheckedChange = onShowStatusDividersChange,
                                )
                            },
                        )

                        if (expert) {
                            FolioGroupedRow(
                                title = "隐藏首页「热门」板块",
                                subtitle = "开启后顶栏仅保留关注列表",
                                showChevron = false,
                                showDivider = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.hideHotTab,
                                        onCheckedChange = onHideHotTabChange,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // 3. Reading & Typography
            item(key = "sec_reading") {
                SettingsSection(title = "阅读与排版") {
                    ReadingLivePreviewCard(preferences = preferences)
                    Spacer(modifier = Modifier.height(10.dp))
                    FolioGroupedCard {
                        // Font size stepper
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "正文与转发字号",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                Text(
                                    text = "原创正文与引用块同步缩放",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                StepperButton(
                                    text = "−",
                                    enabled = preferences.statusFontSizeSp > 13,
                                    onClick = {
                                        haptics.tick()
                                        onStatusFontSizeChange((preferences.statusFontSizeSp - 1).coerceAtLeast(13))
                                    },
                                )
                                Text(
                                    text = "${preferences.statusFontSizeSp}px",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = tokens.inkPrimary,
                                )
                                StepperButton(
                                    text = "+",
                                    enabled = preferences.statusFontSizeSp < 22,
                                    onClick = {
                                        haptics.tick()
                                        onStatusFontSizeChange((preferences.statusFontSizeSp + 1).coerceAtMost(22))
                                    },
                                )
                            }
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        // Line spacing
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "正文行距",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = tokens.inkPrimary,
                            )
                            PillOptionRow(
                                options = LineSpacingMode.entries,
                                selected = preferences.lineSpacingMode,
                                labelOf = { it.label },
                                onSelect = {
                                    haptics.tick()
                                    onLineSpacingChange(it)
                                },
                            )
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        // Time format
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "时间显示格式",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = tokens.inkPrimary,
                            )
                            PillOptionRow(
                                options = TimeFormatMode.entries,
                                selected = preferences.timeFormatMode,
                                labelOf = { it.label },
                                onSelect = {
                                    haptics.tick()
                                    onTimeFormatChange(it)
                                },
                            )
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        // Image quality (unified feed + gallery)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "图片加载质量",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                Text(
                                    text = "自动：Wi-Fi 下加载原画，移动数据下加载压缩图",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                )
                            }
                            PillOptionRow(
                                options = ImageViewQuality.entries,
                                selected = preferences.galleryImageQuality,
                                labelOf = { it.label },
                                onSelect = {
                                    haptics.tick()
                                    onGalleryImageQualityChange(it)
                                },
                            )
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        FolioGroupedRow(
                            title = "保存图片时默认保存原图",
                            subtitle = "开启后无论浏览清晰度如何，保存时一律下载原图",
                            showChevron = false,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.saveOriginalImageByDefault,
                                    onCheckedChange = onSaveOriginalImageChange,
                                )
                            },
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "视频默认清晰度",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                Text(
                                    text = "自动：Wi-Fi 下优先高画质，移动数据下优先标清",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                )
                            }
                            PillOptionRow(
                                options = VideoQualityPreference.entries,
                                selected = preferences.videoQualityPreference,
                                labelOf = { it.label },
                                onSelect = {
                                    haptics.tick()
                                    onVideoQualityPrefChange(it)
                                },
                            )
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        FolioGroupedRow(
                            title = "搜索页显示实时热搜",
                            subtitle = "关闭后搜索页仅显示搜索框与历史记录",
                            leadingIcon = Icons.Rounded.Search,
                            showChevron = false,
                            showDivider = expert,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.showHotSearchInSearch,
                                    onCheckedChange = onShowHotSearchChange,
                                )
                            },
                        )

                        if (expert) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "头像形状",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                PillOptionRow(
                                    options = AvatarShapeMode.entries,
                                    selected = preferences.avatarShapeMode,
                                    labelOf = { it.label },
                                    onSelect = {
                                        haptics.tick()
                                        onAvatarShapeChange(it)
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "配图圆角",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                PillOptionRow(
                                    options = ImageCornerMode.entries,
                                    selected = preferences.imageCornerMode,
                                    labelOf = { it.label },
                                    onSelect = {
                                        haptics.tick()
                                        onImageCornerChange(it)
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "内置浏览器字体缩放",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                PillOptionRow(
                                    options = listOf(85, 100, 115, 130),
                                    selected = preferences.browserTextZoom,
                                    labelOf = { "$it%" },
                                    onSelect = {
                                        haptics.tick()
                                        onBrowserTextZoomChange(it)
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                            FolioGroupedRow(
                                title = "默认发博小尾巴",
                                leadingIcon = Icons.Rounded.Edit,
                                trailingText = preferences.defaultPublishTail.ifBlank { "无" },
                                onClick = { showTailDialog = true },
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "评论区默认排序",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                PillOptionRow(
                                    options = CommentSortPreference.entries,
                                    selected = preferences.defaultCommentSort,
                                    labelOf = { it.label },
                                    onSelect = {
                                        haptics.tick()
                                        onDefaultCommentSortChange(it)
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "外部链接默认打开方式",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                PillOptionRow(
                                    options = listOf(false, true),
                                    selected = preferences.openLinksInExternalBrowser,
                                    labelOf = { if (it) "系统浏览器" else "内置浏览器" },
                                    onSelect = {
                                        haptics.tick()
                                        onOpenLinksExternalChange(it)
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                            FolioGroupedRow(
                                title = "评论区显示博主标识",
                                subtitle = "在评论与楼中楼中用强调色小胶囊标出博主",
                                showChevron = false,
                                showDivider = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.showAuthorBadgeInComments,
                                        onCheckedChange = onShowAuthorBadgeInCommentsChange,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // 4. Interaction & Gestures
            item(key = "sec_gestures") {
                SettingsSection(title = "操作与手势") {
                    FolioGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "悬浮按钮 (FAB) 模式",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = tokens.inkPrimary,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FabMode.entries.forEach { mode ->
                                    FolioTactilePillButton(
                                        text = mode.label,
                                        onClick = {
                                            haptics.tick()
                                            onFabModeChange(mode)
                                        },
                                        accent = preferences.fabMode == mode,
                                        height = 32.dp,
                                    )
                                }
                            }
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        FolioGroupedRow(
                            title = "震动反馈",
                            subtitle = "关闭后禁用全应用线性马达触感反馈",
                            showChevron = false,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.hapticsEnabled,
                                    onCheckedChange = onHapticsEnabledChange,
                                )
                            },
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "首页左右滑动切换",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = tokens.inkPrimary,
                            )
                            PillOptionRow(
                                options = HomeSwipeMode.entries,
                                selected = preferences.homeSwipeMode,
                                labelOf = { it.label },
                                onSelect = {
                                    haptics.tick()
                                    onHomeSwipeModeChange(it)
                                },
                            )
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        FolioGroupedRow(
                            title = "下滑自动隐藏顶栏与底栏",
                            subtitle = "上滑或回到顶部立即恢复",
                            showChevron = false,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.autoHideBarsOnScroll,
                                    onCheckedChange = onAutoHideBarsChange,
                                )
                            },
                        )

                        FolioGroupedRow(
                            title = "双击顶栏自动刷新",
                            subtitle = "关闭后双击顶栏仅回到顶部",
                            showChevron = false,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.doubleTapTopBarRefresh,
                                    onCheckedChange = onDoubleTapTopBarRefreshChange,
                                )
                            },
                        )

                        FolioGroupedRow(
                            title = "重复点击 Tab 直接刷新",
                            subtitle = "关闭时遵循原版“回顶记位置，再点跳回”",
                            showChevron = false,
                            showDivider = expert,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.reselectTabRefresh,
                                    onCheckedChange = onReselectRefreshChange,
                                )
                            },
                        )

                        if (expert) {
                            FolioGroupedRow(
                                title = "打开 App 时自动刷新",
                                subtitle = "关闭后启动优先停留在上次缓存",
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.autoRefreshOnLaunch,
                                        onCheckedChange = onAutoRefreshOnLaunchChange,
                                    )
                                },
                            )
                            FolioGroupedRow(
                                title = "切换分组时自动刷新",
                                subtitle = "关闭后优先显示该分组本地缓存",
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.autoRefreshOnGroupSwitch,
                                        onCheckedChange = onAutoRefreshOnGroupSwitchChange,
                                    )
                                },
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "刷新后阅读位置",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                PillOptionRow(
                                    options = listOf(false, true),
                                    selected = preferences.refreshKeepPosition,
                                    labelOf = { if (it) "停原位并提示新微博" else "回到顶部看最新" },
                                    onSelect = {
                                        haptics.tick()
                                        onRefreshKeepPositionChange(it)
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                            FolioGroupedRow(
                                title = "长按点赞防误触",
                                subtitle = "开启后需长按点赞图标触发，避免误点",
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.longPressLikeEnabled,
                                        onCheckedChange = onLongPressLikeChange,
                                    )
                                },
                            )
                            FolioGroupedRow(
                                title = "仅滑停时加载图片",
                                subtitle = "快速滑动信息流时暂缓加载图片以省流",
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.scrollIdleLoadImage,
                                        onCheckedChange = onScrollIdleImageChange,
                                    )
                                },
                            )
                            FolioGroupedRow(
                                title = "正文页左右滑动切换 Tab",
                                subtitle = "在转发 / 评论 / 赞之间横滑切换",
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.detailSwipeTabsEnabled,
                                        onCheckedChange = onDetailSwipeTabsChange,
                                    )
                                },
                            )
                            FolioGroupedRow(
                                title = "信息流与正文显示快转按钮",
                                subtitle = "一键快转当前微博",
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.showFastRepost,
                                        onCheckedChange = onShowFastRepostChange,
                                    )
                                },
                            )
                            FolioGroupedRow(
                                title = "首页按返回键直接退到后台",
                                subtitle = "关闭时需 2 秒内连按两次返回键退出",
                                showChevron = false,
                                showDivider = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.homeBackToBackground,
                                        onCheckedChange = onHomeBackChange,
                                    )
                                },
                            )
                        }
                    }
                }
            }

            // 5. Notifications & Cache Storage
            item(key = "sec_notifications_cache") {
                SettingsSection(title = "通知与存储缓存") {
                    FolioGroupedCard {
                        FolioGroupedRow(
                            title = "后台低功耗未读提醒",
                            subtitle = if (preferences.unreadPollingEnabled && !notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                "尚未授予系统通知权限 · 点击此处授权"
                            } else {
                                "定期同步 @我 / 评论 / 赞 / 新粉丝"
                            },
                            leadingIcon = Icons.Rounded.NotificationsActive,
                            showChevron = false,
                            onClick = if (!notificationPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                onRequestNotificationPermission
                            } else {
                                null
                            },
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.unreadPollingEnabled,
                                    onCheckedChange = onUnreadPollingChange,
                                )
                            },
                        )

                        if (preferences.unreadPollingEnabled) {
                            FolioGroupedRow(
                                title = "包含私聊未读提醒",
                                subtitle = "同步检测新私信并通过通知栏提醒",
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.dmUnreadPollingEnabled,
                                        onCheckedChange = onDmUnreadPollingChange,
                                    )
                                },
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "未读提醒轮询间隔",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                PillOptionRow(
                                    options = listOf(15, 30, 60),
                                    selected = preferences.unreadPollingIntervalMinutes,
                                    labelOf = { "${it}分钟" },
                                    onSelect = {
                                        haptics.tick()
                                        onUnreadIntervalChange(it)
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "未读红点样式",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                color = tokens.inkPrimary,
                            )
                            PillOptionRow(
                                options = UnreadBadgeStyle.entries,
                                selected = preferences.unreadBadgeStyle,
                                labelOf = { it.label },
                                onSelect = {
                                    haptics.tick()
                                    onUnreadBadgeStyleChange(it)
                                },
                            )
                            if (preferences.unreadBadgeStyle != UnreadBadgeStyle.HIDDEN) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "红点提醒类型",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    UnreadBadgeCategory.entries.forEach { cat ->
                                        val enabled = cat.key in preferences.unreadBadgeCategories
                                        FolioTactilePillButton(
                                            text = cat.label,
                                            accent = enabled,
                                            height = 30.dp,
                                            onClick = {
                                                haptics.tick()
                                                val next = if (enabled) {
                                                    preferences.unreadBadgeCategories - cat.key
                                                } else {
                                                    preferences.unreadBadgeCategories + cat.key
                                                }
                                                onUnreadBadgeCategoriesChange(next)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))

                        val breakdown = cacheBreakdown
                        val totalText = when {
                            cacheWorking -> "清理中…"
                            breakdown == null -> "统计中…"
                            else -> CacheStorageManager.formatBytes(breakdown.totalBytes)
                        }
                        val detailSubtitle = if (breakdown != null) {
                            "图片 ${CacheStorageManager.formatBytes(breakdown.imageCacheBytes)} · " +
                                "长图 ${CacheStorageManager.formatBytes(breakdown.longImageCacheBytes)} · " +
                                "网页 ${CacheStorageManager.formatBytes(breakdown.webCacheBytes)} · " +
                                "临时 ${CacheStorageManager.formatBytes(breakdown.tempResidualBytes)}"
                        } else {
                            "不会影响账号、草稿箱、黑名单、离线表情与设置"
                        }
                        FolioGroupedRow(
                            title = "清理媒体与网页缓存",
                            subtitle = cacheMessage ?: detailSubtitle,
                            leadingIcon = Icons.Rounded.CleaningServices,
                            trailingText = totalText,
                            showDivider = expert,
                            onClick = {
                                if (!cacheWorking) {
                                    showClearCacheConfirm = true
                                }
                            },
                        )

                        if (expert) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "自动清理缓存上限",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                    color = tokens.inkPrimary,
                                )
                                Text(
                                    text = "超限时启动自动裁剪最旧缓存；不清除账号与离线表情",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.inkSecondary,
                                )
                                PillOptionRow(
                                    options = CacheSizeLimit.entries,
                                    selected = preferences.cacheSizeLimit,
                                    labelOf = { it.label },
                                    onSelect = { selected ->
                                        haptics.tick()
                                        scope.launch {
                                            onCacheSizeLimitChange(selected)
                                            cacheBreakdown = onInspectCache()
                                        }
                                    },
                                )
                            }
                            FolioHairlineDivider(modifier = Modifier.padding(start = 16.dp))
                            FolioGroupedRow(
                                title = "记录微博浏览历史",
                                leadingIcon = Icons.Rounded.History,
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.recordBrowseHistory,
                                        onCheckedChange = onRecordHistoryChange,
                                    )
                                },
                            )
                            FolioGroupedRow(
                                title = "清空浏览历史",
                                trailingText = if (browseHistoryCount > 0) "$browseHistoryCount 条" else "已空",
                                showChevron = false,
                                destructive = browseHistoryCount > 0,
                                onClick = if (browseHistoryCount > 0) onClearBrowseHistory else null,
                            )
                            FolioGroupedRow(
                                title = "记录搜索关键词历史",
                                leadingIcon = Icons.Rounded.Search,
                                showChevron = false,
                                trailingContent = {
                                    FolioSwitch(
                                        checked = preferences.recordSearchHistory,
                                        onCheckedChange = onRecordSearchHistoryChange,
                                    )
                                },
                            )
                            FolioGroupedRow(
                                title = "清空搜索历史",
                                trailingText = if (preferences.searchHistory.isNotEmpty()) "${preferences.searchHistory.size} 条" else "已空",
                                showChevron = false,
                                showDivider = false,
                                destructive = preferences.searchHistory.isNotEmpty(),
                                onClick = if (preferences.searchHistory.isNotEmpty()) onClearSearchHistory else null,
                            )
                        }
                    }
                }
            }

            // 6. Backup & About
            item(key = "sec_backup_about") {
                SettingsSection(title = "配置备份与关于") {
                    FolioGroupedCard {
                        FolioGroupedRow(
                            title = "导出加密配置",
                            subtitle = "备份偏好设置、「我的」入口与黑名单（不含账号 Cookie）",
                            leadingIcon = Icons.Rounded.Upload,
                            onClick = { showExportPassphraseDialog = true },
                        )
                        FolioGroupedRow(
                            title = "导入加密配置",
                            subtitle = "从 .foliobackup 文件还原换机或重装前的配置",
                            leadingIcon = Icons.Rounded.Download,
                            onClick = onRequestImportBackup,
                        )
                        FolioGroupedRow(
                            title = "自动检查更新",
                            subtitle = "启动时每 24 小时静默检查一次 GitHub 新版本",
                            leadingIcon = Icons.Rounded.Update,
                            showChevron = false,
                            trailingContent = {
                                FolioSwitch(
                                    checked = preferences.autoCheckUpdatesEnabled,
                                    onCheckedChange = onAutoCheckUpdatesChange,
                                )
                            },
                        )
                        FolioGroupedRow(
                            title = "检查更新",
                            subtitle = if (isCheckingUpdate) {
                                "正在检查 GitHub 最新版本…"
                            } else {
                                updateStatusText ?: "当前版本 $appVersionName · 点击检查新版本"
                            },
                            leadingIcon = Icons.Rounded.SystemUpdateAlt,
                            onClick = if (!isCheckingUpdate) onCheckUpdateNow else null,
                        )
                        FolioGroupedRow(
                            title = "关于 Folio",
                            subtitle = if (aboutTapCount in 4..6) {
                                "再连点 ${7 - aboutTapCount} 次开启协议诊断"
                            } else {
                                "版本 $appVersionName · Android 16 (API 36) 合规架构"
                            },
                            leadingIcon = Icons.Rounded.Info,
                            showChevron = false,
                            showDivider = false,
                            onClick = {
                                val now = System.currentTimeMillis()
                                val nextCount = if (now - lastAboutTapMs <= 2000L) aboutTapCount + 1 else 1
                                lastAboutTapMs = now
                                if (nextCount >= 7) {
                                    aboutTapCount = 0
                                    haptics.confirm()
                                    onOpenM05Diagnostics()
                                } else {
                                    aboutTapCount = nextCount
                                    if (nextCount >= 4) haptics.tick()
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showMineEditor) {
        MineMenuEditorSheet(
            items = preferences.mineMenuItems,
            onUpdateItems = onUpdateMineMenuItems,
            onDismiss = { showMineEditor = false },
        )
    }

    if (showTailDialog) {
        var tailInput by remember { mutableStateOf(preferences.defaultPublishTail) }
        AlertDialog(
            onDismissRequest = { showTailDialog = false },
            containerColor = tokens.canvas,
            title = { Text("默认发博小尾巴", color = tokens.inkPrimary) },
            text = {
                OutlinedTextField(
                    value = tailInput,
                    onValueChange = { tailInput = it.take(40) },
                    label = { Text("留空表示不附带小尾巴") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDefaultPublishTailChange(tailInput.trim())
                        showTailDialog = false
                    },
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTailDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    if (showClearCacheConfirm) {
        val current = cacheBreakdown
        AlertDialog(
            onDismissRequest = { showClearCacheConfirm = false },
            containerColor = tokens.canvas,
            title = { Text("清理应用缓存", color = tokens.inkPrimary) },
            text = {
                Text(
                    text = buildString {
                        append("将清理图片/动图缓存、超长图缓存、网页缓存与临时残留文件")
                        if (current != null) {
                            append("（共 ${CacheStorageManager.formatBytes(current.totalBytes)}）")
                        }
                        append("。\n\n账号登录态、草稿箱内容、本地黑名单、离线表情与个人设置不会被删除。")
                    },
                    color = tokens.inkSecondary,
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.semanticRed),
                    onClick = {
                        showClearCacheConfirm = false
                        cacheWorking = true
                        scope.launch {
                            val freed = onClearCache()
                            cacheBreakdown = onInspectCache()
                            cacheWorking = false
                            cacheMessage = "已释放 ${CacheStorageManager.formatBytes(freed)}（核心数据完好）"
                        }
                    },
                ) {
                    Text("确认清理", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheConfirm = false }) {
                    Text("取消")
                }
            },
        )
    }

    if (showExportPassphraseDialog) {
        ExportBackupPassphraseDialog(
            onConfirm = { passphrase ->
                showExportPassphraseDialog = false
                onRequestExportBackup(passphrase)
            },
            onDismiss = { showExportPassphraseDialog = false },
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = tokens.inkSecondary,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        content()
    }
}

@Composable
private fun ModeToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) tokens.canvas else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) tokens.inkPrimary else tokens.inkSecondary,
        )
    }
}

@Composable
private fun <T> PillOptionRow(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FolioTactilePillButton(
                text = labelOf(option),
                onClick = { onSelect(option) },
                accent = option == selected,
                height = 32.dp,
            )
        }
    }
}

@Composable
private fun AccentPresetChip(
    preset: AccentPreset,
    selected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val primaryDot = when (preset) {
        AccentPreset.CLASSIC_GALLERY -> if (isDark) Color(0xFFE5483A) else Color(0xFFD93829)
        AccentPreset.APPLE_BLUE -> if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
        AccentPreset.BRAUN_ORANGE -> if (isDark) Color(0xFFF27427) else Color(0xFFD95F18)
        AccentPreset.FOREST_GREEN -> if (isDark) Color(0xFF30A46C) else Color(0xFF1F7A53)
        AccentPreset.GRAPHITE -> if (isDark) Color(0xFFA1A1AA) else Color(0xFF2C2C30)
    }
    val secondaryDot = when (preset) {
        AccentPreset.CLASSIC_GALLERY -> if (isDark) Color(0xFF0A84FF) else Color(0xFF007AFF)
        else -> primaryDot
    }

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) tokens.inkPrimary else tokens.canvas)
            .border(
                width = 0.75.dp,
                color = if (selected) tokens.inkPrimary else tokens.hairlineStrong,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(primaryDot),
            )
            if (secondaryDot != primaryDot) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(secondaryDot),
                )
            }
        }
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) tokens.canvas else tokens.inkPrimary,
            maxLines = 1,
        )
    }
}

@Composable
private fun StepperButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(tokens.canvas)
            .border(0.75.dp, tokens.hairlineStrong, CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) tokens.inkPrimary else tokens.inkSecondary.copy(alpha = 0.35f),
        )
    }
}

@Composable
private fun ReadingLivePreviewCard(preferences: FolioUserPreferences) {
    val tokens = FolioDesign.tokens
    val avatarShape = RoundedCornerShape(percent = preferences.avatarShapeMode.cornerPercent)
    val thumbShape = RoundedCornerShape(preferences.imageCornerMode.gridDp.dp)
    val timeLabel = if (preferences.timeFormatMode == TimeFormatMode.EXACT) {
        "12-15 09:30"
    } else {
        "5分钟前"
    }
    val bodySize = preferences.statusFontSizeSp.coerceIn(13, 22)
    val lineHeight = bodySize * preferences.lineSpacingMode.multiplier

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .folioRecessedWell(shape = RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(avatarShape)
                    .background(tokens.canvas)
                    .border(0.75.dp, tokens.hairlineStrong, avatarShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "微",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkPrimary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "排版实时预览",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.inkPrimary,
                )
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = tokens.inkSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(thumbShape)
                    .background(tokens.canvas)
                    .border(0.75.dp, tokens.hairline, thumbShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "图",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.inkSecondary,
                )
            }
        }
        Text(
            text = "当前字号 ${bodySize}px，行距「${preferences.lineSpacingMode.label}」。@Folio #纯白画廊# 链接与正文对比度清晰。",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = bodySize.sp,
                lineHeight = lineHeight.sp,
                fontFeatureSettings = "tnum",
            ),
            color = tokens.inkPrimary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (preferences.showStatusDividers) {
            FolioHairlineDivider(modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun ExportBackupPassphraseDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    var passphrase by remember { mutableStateOf("") }
    var confirmPassphrase by remember { mutableStateOf("") }
    val errorText = when {
        passphrase.isNotEmpty() && passphrase.trim().length < 4 -> "口令至少需要 4 个字符"
        confirmPassphrase.isNotEmpty() && passphrase != confirmPassphrase -> "两次输入的口令不一致"
        else -> null
    }
    val canSubmit = passphrase.trim().length >= 4 && passphrase == confirmPassphrase

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.canvas,
        title = { Text("设置备份加密口令", color = tokens.inkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "导出文件将使用 AES-256 加密，换机或重装后需凭此口令还原。不包含账号 Cookie。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("输入口令（至少 4 位）") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirmPassphrase,
                    onValueChange = { confirmPassphrase = it },
                    label = { Text("再次确认口令") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.semanticRed,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = { onConfirm(passphrase.trim()) },
            ) {
                Text("选择保存位置")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@Composable
fun ImportBackupPassphraseDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    var passphrase by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.canvas,
        title = { Text("输入备份解密口令", color = tokens.inkPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "导入后将还原外观、排版、手势、「我的」页排序与黑名单规则，现有账号登录态保持不变。",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.inkSecondary,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("备份口令") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = passphrase.trim().isNotEmpty(),
                onClick = { onConfirm(passphrase.trim()) },
            ) {
                Text("解密并还原")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
