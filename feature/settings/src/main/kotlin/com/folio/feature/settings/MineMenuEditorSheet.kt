package com.folio.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.folio.core.database.MineMenuItemConfig
import com.folio.core.database.FolioUserPreferences
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.FolioSheetHeader
import com.folio.core.ui.FolioSwitch
import com.folio.core.ui.rememberFolioHaptics

/**
 * Customizes the ordering and visibility of entries in the "我的" tab,
 * inheriting the legacy drawer-customization habit cleanly within the M4/M5 tab architecture.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MineMenuEditorSheet(
    items: List<MineMenuItemConfig>,
    onUpdateItems: (List<MineMenuItemConfig>) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val group1 = items.filter { it.group == 1 }
    val group2 = items.filter { it.group == 2 }

    fun moveWithinGroup(target: MineMenuItemConfig, delta: Int) {
        val sameGroup = items.filter { it.group == target.group }.toMutableList()
        val idx = sameGroup.indexOfFirst { it.id == target.id }
        val nextIdx = idx + delta
        if (idx < 0 || nextIdx !in sameGroup.indices) return
        val removed = sameGroup.removeAt(idx)
        sameGroup.add(nextIdx, removed)
        val reassembled = if (target.group == 1) {
            sameGroup + group2
        } else {
            group1 + sameGroup
        }
        haptics.tick()
        onUpdateItems(reassembled)
    }

    FolioModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.canvas,
        scrimColor = tokens.scrim,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        dragHandle = { FolioSheetHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = tokens.gutter)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FolioSheetHeader(
                title = "定制「我的」页入口",
                trailing = {
                    TextButton(
                        onClick = {
                            haptics.confirm()
                            onUpdateItems(FolioUserPreferences.defaultMineMenuItems())
                        },
                    ) {
                        Text("恢复默认", color = tokens.searchBlue)
                    }
                },
            )

            Text(
                text = "按分组调整显示顺序，或隐藏不常用的功能入口。",
                style = MaterialTheme.typography.labelSmall,
                color = tokens.inkSecondary,
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "group_1_label") {
                    Text(
                        text = "内容与发现",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.inkSecondary,
                    )
                }
                item(key = "group_1_card") {
                    FolioGroupedCard {
                        group1.forEachIndexed { idx, item ->
                            MineEditorRow(
                                item = item,
                                canMoveUp = idx > 0,
                                canMoveDown = idx < group1.lastIndex,
                                showDivider = idx < group1.lastIndex,
                                onMoveUp = { moveWithinGroup(item, -1) },
                                onMoveDown = { moveWithinGroup(item, +1) },
                                onToggleEnabled = { checked ->
                                    onUpdateItems(
                                        items.map { if (it.id == item.id) it.copy(enabled = checked) else it },
                                    )
                                },
                            )
                        }
                    }
                }

                item(key = "group_2_label") {
                    Text(
                        text = "工具与账号",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.inkSecondary,
                    )
                }
                item(key = "group_2_card") {
                    FolioGroupedCard {
                        group2.forEachIndexed { idx, item ->
                            MineEditorRow(
                                item = item,
                                canMoveUp = idx > 0,
                                canMoveDown = idx < group2.lastIndex,
                                showDivider = idx < group2.lastIndex,
                                onMoveUp = { moveWithinGroup(item, -1) },
                                onMoveDown = { moveWithinGroup(item, +1) },
                                onToggleEnabled = { checked ->
                                    onUpdateItems(
                                        items.map { if (it.id == item.id) it.copy(enabled = checked) else it },
                                    )
                                },
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun MineEditorRow(
    item: MineMenuItemConfig,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    showDivider: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
) {
    val tokens = FolioDesign.tokens
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = tokens.inkPrimary,
                )
                if (item.pinned) {
                    Text(
                        text = "核心固定入口",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.inkSecondary,
                    )
                }
            }
            IconButton(enabled = canMoveUp, onClick = onMoveUp) {
                Icon(
                    imageVector = Icons.Rounded.ArrowUpward,
                    contentDescription = "上移",
                    tint = if (canMoveUp) tokens.inkPrimary else tokens.inkSecondary.copy(alpha = 0.35f),
                )
            }
            IconButton(enabled = canMoveDown, onClick = onMoveDown) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = "下移",
                    tint = if (canMoveDown) tokens.inkPrimary else tokens.inkSecondary.copy(alpha = 0.35f),
                )
            }
            if (!item.pinned) {
                FolioSwitch(
                    checked = item.enabled,
                    onCheckedChange = onToggleEnabled,
                )
            }
        }
        if (showDivider) {
            FolioHairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
}
