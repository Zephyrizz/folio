package com.folio.feature.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Drafts
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.folio.core.database.AccountEntity
import com.folio.core.database.MineMenuItemConfig
import com.folio.core.database.ThemeMode
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioSwitch
import com.folio.core.ui.FolioTactilePillButton

/**
 * "我的" tab styled per `UI_DESIGN_SPEC.md`:
 * Personal overview header + customizable grouped tactile menu cards + appearance/settings card.
 */
@Composable
fun MineTabContent(
    activeAccount: AccountEntity?,
    accountCount: Int,
    themeMode: ThemeMode,
    draftCount: Int,
    blacklistCount: Int,
    mineMenuItems: List<MineMenuItemConfig>,
    listState: LazyListState,
    topInsetExtra: Dp,
    bottomInsetExtra: Dp,
    onOpenAccountManager: () -> Unit,
    onOpenMyProfile: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSuperTopics: () -> Unit,
    onOpenDraftBox: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenGroupPicker: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onOpenSettings: () -> Unit,
    onShowMessage: (String) -> Unit = {},
) {
    val tokens = FolioDesign.tokens
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val visibleGroup1 = mineMenuItems.filter { item ->
        item.group == 1 && item.enabled && (item.id != "profile" || activeAccount != null)
    }
    val visibleGroup2 = mineMenuItems.filter { item ->
        item.group == 2 && item.enabled
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.canvas),
        contentPadding = PaddingValues(
            top = topInsetExtra,
            bottom = bottomInsetExtra + navBarBottom,
        ),
    ) {
        // Profile Overview Header
        item(key = "mine_profile_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.gutter, vertical = 20.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (activeAccount != null) onOpenMyProfile() else onOpenAccountManager()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(tokens.surface)
                            .border(0.75.dp, tokens.hairline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (activeAccount != null && activeAccount.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = activeAccount.avatarUrl,
                                contentDescription = activeAccount.screenName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = activeAccount?.screenName?.take(1) ?: "微",
                                style = MaterialTheme.typography.titleLarge,
                                color = tokens.inkPrimary,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = activeAccount?.screenName ?: "未登录微博账号",
                            style = MaterialTheme.typography.titleLarge,
                            color = tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = activeAccount?.description?.takeIf { it.isNotBlank() }
                                ?: activeAccount?.let { "UID ${it.uid}" }
                                ?: "点击登录，同步关注分组、收藏与互动提醒",
                            style = MaterialTheme.typography.labelMedium,
                            color = tokens.inkSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (activeAccount == null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    FolioTactilePillButton(
                        text = "登录微博账号",
                        onClick = onOpenAccountManager,
                        accent = true,
                        height = 38.dp,
                    )
                }
            }
        }

        // Menu Group 1: Content & Discovery (customizable)
        if (visibleGroup1.isNotEmpty()) {
            item(key = "mine_group_content") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.gutter)
                        .padding(top = 8.dp),
                ) {
                    FolioGroupedCard {
                        visibleGroup1.forEachIndexed { idx, item ->
                            MineDynamicMenuRow(
                                item = item,
                                accountCount = accountCount,
                                draftCount = draftCount,
                                blacklistCount = blacklistCount,
                                showDivider = idx < visibleGroup1.lastIndex,
                                onOpenMyProfile = onOpenMyProfile,
                                onOpenFavorites = onOpenFavorites,
                                onOpenSuperTopics = onOpenSuperTopics,
                                onOpenGroupPicker = onOpenGroupPicker,
                                onOpenDraftBox = onOpenDraftBox,
                                onOpenHistory = onOpenHistory,
                                onOpenQrScanner = onOpenQrScanner,
                                onOpenBlacklist = onOpenBlacklist,
                                onOpenAccountManager = onOpenAccountManager,
                            )
                        }
                    }
                }
            }
        }

        // Menu Group 2: Tools & Account (customizable)
        if (visibleGroup2.isNotEmpty()) {
            item(key = "mine_group_tools") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.gutter)
                        .padding(top = 16.dp),
                ) {
                    FolioGroupedCard {
                        visibleGroup2.forEachIndexed { idx, item ->
                            MineDynamicMenuRow(
                                item = item,
                                accountCount = accountCount,
                                draftCount = draftCount,
                                blacklistCount = blacklistCount,
                                showDivider = idx < visibleGroup2.lastIndex,
                                onOpenMyProfile = onOpenMyProfile,
                                onOpenFavorites = onOpenFavorites,
                                onOpenSuperTopics = onOpenSuperTopics,
                                onOpenGroupPicker = onOpenGroupPicker,
                                onOpenDraftBox = onOpenDraftBox,
                                onOpenHistory = onOpenHistory,
                                onOpenQrScanner = onOpenQrScanner,
                                onOpenBlacklist = onOpenBlacklist,
                                onOpenAccountManager = onOpenAccountManager,
                            )
                        }
                    }
                }
            }
        }

        // Menu Group 3: Appearance & Settings (M0.5 diagnostics hidden inside Settings Expert/About)
        item(key = "mine_group_prefs") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.gutter)
                    .padding(top = 16.dp),
            ) {
                val systemDark = isSystemInDarkTheme()
                val nightEffective = themeMode == ThemeMode.DARK ||
                    (themeMode == ThemeMode.SYSTEM && systemDark)
                val toggleNightMode = {
                    val next = nextThemeMode(themeMode, systemDark)
                    onSetThemeMode(next)
                    if (shouldNotifyNightModeFollowSystem(themeMode, systemDark)) {
                        onShowMessage("夜间模式已跟随系统开启")
                    }
                }
                FolioGroupedCard {
                    FolioGroupedRow(
                        title = "夜间模式",
                        leadingIcon = Icons.Rounded.DarkMode,
                        showChevron = false,
                        onClick = toggleNightMode,
                        trailingContent = {
                            FolioSwitch(
                                checked = nightEffective,
                                onCheckedChange = { toggleNightMode() },
                            )
                        },
                    )
                    FolioGroupedRow(
                        title = "设置",
                        leadingIcon = Icons.Rounded.Settings,
                        showDivider = false,
                        onClick = onOpenSettings,
                    )
                }
            }
        }
    }
}

@Composable
private fun MineDynamicMenuRow(
    item: MineMenuItemConfig,
    accountCount: Int,
    draftCount: Int,
    blacklistCount: Int,
    showDivider: Boolean,
    onOpenMyProfile: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenSuperTopics: () -> Unit,
    onOpenGroupPicker: () -> Unit,
    onOpenDraftBox: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onOpenBlacklist: () -> Unit,
    onOpenAccountManager: () -> Unit,
) {
    when (item.id) {
        "profile" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.PersonOutline,
            showDivider = showDivider,
            onClick = onOpenMyProfile,
        )
        "favorites" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.BookmarkBorder,
            showDivider = showDivider,
            onClick = onOpenFavorites,
        )
        "supertopic" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.Tag,
            showDivider = showDivider,
            onClick = onOpenSuperTopics,
        )
        "groups" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.Group,
            showDivider = showDivider,
            onClick = onOpenGroupPicker,
        )
        "drafts" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.Drafts,
            badgeCount = draftCount.takeIf { it > 0 },
            showDivider = showDivider,
            onClick = onOpenDraftBox,
        )
        "history" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.History,
            showDivider = showDivider,
            onClick = onOpenHistory,
        )
        "scanner" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.QrCodeScanner,
            showDivider = showDivider,
            onClick = onOpenQrScanner,
        )
        "blacklist" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.Block,
            trailingText = if (blacklistCount > 0) "$blacklistCount 条规则" else null,
            showDivider = showDivider,
            onClick = onOpenBlacklist,
        )
        "accounts" -> FolioGroupedRow(
            title = item.title,
            leadingIcon = Icons.Rounded.SwapHoriz,
            trailingText = if (accountCount > 0) "$accountCount 个账号" else "去登录",
            showDivider = showDivider,
            onClick = onOpenAccountManager,
        )
    }
}

/**
 * Night-mode switch semantics:
 * - turning ON while the system is already dark -> follow system (ThemeMode.SYSTEM)
 * - turning ON while the system is light -> force dark
 * - turning OFF (currently showing dark) -> force light
 */
internal fun nextThemeMode(current: ThemeMode, systemDark: Boolean): ThemeMode {
    val effectiveDark = current == ThemeMode.DARK || (current == ThemeMode.SYSTEM && systemDark)
    return when {
        effectiveDark -> ThemeMode.LIGHT
        systemDark -> ThemeMode.SYSTEM
        else -> ThemeMode.DARK
    }
}

internal fun shouldNotifyNightModeFollowSystem(current: ThemeMode, systemDark: Boolean): Boolean {
    return nextThemeMode(current, systemDark) == ThemeMode.SYSTEM
}
