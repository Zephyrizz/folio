package com.folio.feature.timeline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.folio.core.database.BlacklistRuleEntity
import com.folio.core.database.BlacklistRuleType
import com.folio.core.database.DrawerItemConfig
import com.folio.core.database.FabMode
import com.folio.core.database.ImageViewQuality
import com.folio.core.database.FolioUserPreferences
import com.folio.core.database.ThemeMode
import com.folio.core.network.HotSearchItem
import com.folio.core.network.TimelineGroup
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboStatus
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.FolioSheetHeader
import com.folio.core.ui.WeiboStatusCard
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.rememberFolioHaptics

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupPickerSheet(
    groups: List<TimelineGroup>,
    currentGroup: TimelineGroup,
    onSelectGroup: (TimelineGroup) -> Unit,
    onEditGroups: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    FolioModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FolioSheetHeader(
                title = "切换关注分组",
                trailing = {
                    TextButton(
                        onClick = {
                            haptics.tick()
                            onEditGroups()
                        },
                    ) {
                        Text("编辑分组", color = tokens.searchBlue)
                    }
                },
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
            ) {
                items(groups, key = { it.gid }) { group ->
                    val selected = group.gid == currentGroup.gid
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .folioRaisedSurface(
                                shape = RoundedCornerShape(14.dp),
                                backgroundColor = if (selected) tokens.accent.copy(alpha = 0.12f) else tokens.surface,
                                borderColor = if (selected) tokens.accent.copy(alpha = 0.45f) else tokens.hairline,
                            )
                            .clickable {
                                haptics.tick()
                                onSelectGroup(group)
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = if (selected) tokens.accent else tokens.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlacklistManagerSheet(
    rules: List<BlacklistRuleEntity>,
    onAddRule: (BlacklistRuleType, String) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedType by remember { mutableStateOf(BlacklistRuleType.KEYWORD) }
    var inputText by remember { mutableStateOf("") }

    FolioModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "本地黑名单过滤（零网络请求）",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "添加后将实时从时间线隐藏匹配的微博与转发内容。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedType == BlacklistRuleType.KEYWORD,
                    onClick = { selectedType = BlacklistRuleType.KEYWORD },
                    label = { Text("关键词") },
                )
                FilterChip(
                    selected = selectedType == BlacklistRuleType.USER,
                    onClick = { selectedType = BlacklistRuleType.USER },
                    label = { Text("用户昵称/UID") },
                )
                FilterChip(
                    selected = selectedType == BlacklistRuleType.SOURCE,
                    onClick = { selectedType = BlacklistRuleType.SOURCE },
                    label = { Text("尾巴来源") },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = {
                        Text(
                            when (selectedType) {
                                BlacklistRuleType.KEYWORD -> "输入屏蔽关键词"
                                BlacklistRuleType.USER -> "输入博主昵称或 UID"
                                BlacklistRuleType.SOURCE -> "输入来源小尾巴关键词"
                            },
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onAddRule(selectedType, inputText)
                            inputText = ""
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text("添加")
                }
            }

            if (rules.isEmpty()) {
                Text(
                    text = "暂未添加本地屏蔽规则",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(rules, key = { it.id }) { rule ->
                        val typeLabel = when (rule.ruleType) {
                            BlacklistRuleType.KEYWORD.name -> "关键词"
                            BlacklistRuleType.USER.name -> "用户"
                            else -> "来源"
                        }
                        ListItem(
                            headlineContent = { Text(rule.label.ifBlank { rule.pattern }) },
                            supportingContent = { Text("$typeLabel · ${rule.pattern}") },
                            trailingContent = {
                                IconButton(onClick = { onDeleteRule(rule.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除规则")
                                }
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickKeywordBlockDialog(
    initialHint: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var keyword by remember(initialHint) { mutableStateOf(initialHint.take(12)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加关键词屏蔽") },
        text = {
            OutlinedTextField(
                value = keyword,
                onValueChange = { keyword = it },
                label = { Text("包含此关键词的微博将立即隐藏") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (keyword.isNotBlank()) onConfirm(keyword)
                    onDismiss()
                },
            ) {
                Text("立即屏蔽")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickSearchSheet(
    query: String,
    isLoading: Boolean,
    results: List<WeiboStatus>,
    errorMessage: String?,
    hotSearches: List<HotSearchItem>,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onCardClick: (WeiboStatus) -> Unit,
    onMediaClick: (List<WeiboMediaItem>, Int) -> Unit = { _, _ -> },
    onLikeClick: (WeiboStatus) -> Unit,
    onFavoriteClick: (WeiboStatus) -> Unit,
    onDismiss: () -> Unit,
) {
    FolioModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "搜索微博",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("输入关键词、话题或博主名") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { onSearch(query) },
                    enabled = !isLoading && query.isNotBlank(),
                ) {
                    Text("搜索")
                }
            }

            if (hotSearches.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    hotSearches.take(10).forEach { item ->
                        AssistChip(
                            onClick = { onSearch(item.word) },
                            label = { Text(item.word) },
                        )
                    }
                }
            }

            when {
                isLoading -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
                !errorMessage.isNullOrBlank() -> Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                results.isNotEmpty() -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(results, key = { it.mid }) { status ->
                        WeiboStatusCard(
                            status = status,
                            onCardClick = onCardClick,
                            onMediaClick = onMediaClick,
                            onLikeClick = onLikeClick,
                            onFavoriteClick = onFavoriteClick,
                        )
                    }
                }
                else -> Text(
                    text = "输入关键词或点选上方热搜词即可搜索微博（完整综合搜索页将在 M4 交付）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
    }
}
