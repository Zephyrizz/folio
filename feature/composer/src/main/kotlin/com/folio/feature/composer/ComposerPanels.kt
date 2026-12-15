package com.folio.feature.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.folio.core.network.HotSearchItem
import com.folio.core.network.TimelineGroup
import com.folio.core.network.TimelineGroupType
import com.folio.core.network.WeiboEmojiCacheManager
import com.folio.core.network.WeiboEmojiCategory
import com.folio.core.network.WeiboEmojiRegistry
import com.folio.core.network.WeiboTopicItem
import com.folio.core.network.WeiboUser
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun EmojiPickerPanel(
    categories: List<WeiboEmojiCategory>,
    isSyncing: Boolean,
    cachedCount: Int,
    totalCount: Int,
    onRefreshSync: () -> Unit,
    onEmojiClick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val entries = remember(categories) {
        WeiboEmojiRegistry.flattenedEntries(categories)
    }

    Surface(
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(256.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("微博表情", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    val cacheLabel = when {
                        isSyncing && totalCount > 0 -> "正在缓存 $cachedCount/$totalCount..."
                        isSyncing -> "正在获取全套表情..."
                        totalCount > 0 -> "已本地缓存 $cachedCount/$totalCount"
                        else -> "共 ${entries.size} 个"
                    }
                    Text(
                        text = cacheLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        enabled = !isSyncing,
                        onClick = onRefreshSync,
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "同步全部官方表情", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭表情面板", modifier = Modifier.size(18.dp))
                    }
                }
            }
            HorizontalDivider()
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 46.dp),
                contentPadding = PaddingValues(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(entries, key = { it.phrase }) { entry ->
                    val localFile = remember(entry.url, cachedCount) {
                        WeiboEmojiCacheManager.localIconFile(context, entry.url)
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onEmojiClick(entry.phrase) }
                            .padding(vertical = 4.dp),
                    ) {
                        AsyncImage(
                            model = localFile ?: entry.url,
                            contentDescription = entry.phrase,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MentionFriendsSheet(
    friends: List<WeiboUser>,
    isLoading: Boolean,
    errorMessage: String?,
    onSelectFriend: (WeiboUser) -> Unit,
    onManualInput: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val filtered = remember(friends, query) {
        val clean = query.trim()
        val list = if (clean.isBlank()) friends else friends.filter {
            it.screenName.contains(clean, ignoreCase = true) ||
                it.uid.contains(clean, ignoreCase = true)
        }
        list.sortedWith(
            compareBy<WeiboUser> {
                val init = ComposerLogic.pinyinInitial(it.screenName)
                if (init == '#') 'Z' + 1 else init
            }.thenBy { it.screenName.lowercase() },
        )
    }

    val groupedSections = remember(filtered) {
        filtered.groupBy { ComposerLogic.pinyinInitial(it.screenName) }
    }

    val sectionFirstIndex = remember(groupedSections) {
        val map = mutableMapOf<Char, Int>()
        var idx = 0
        groupedSections.forEach { (initial, groupUsers) ->
            map[initial] = idx
            idx += 1 + groupUsers.size // 1 sticky header + users
        }
        map
    }

    val sidebarLetters = remember {
        listOf('↑') + ('A'..'Z').toList() + listOf('#')
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "@好友",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "右侧首字母快速定位",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                placeholder = { Text("搜索昵称，或直接输入完整昵称") },
                trailingIcon = {
                    if (query.isNotBlank()) {
                        TextButton(onClick = { onManualInput(query.trim()) }) {
                            Text("插入")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp, max = 420.dp),
            ) {
                when {
                    isLoading && friends.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                    filtered.isEmpty() -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = errorMessage ?: "未找到匹配好友，可直接点右上角“插入”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> Row(modifier = Modifier.fillMaxWidth()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        ) {
                            groupedSections.forEach { (initial, users) ->
                                item(key = "header_$initial") {
                                    Text(
                                        text = initial.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                items(users, key = { it.uid }) { user ->
                                    ListItem(
                                        leadingContent = {
                                            if (user.avatarUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = user.avatarUrl,
                                                    contentDescription = user.screenName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(CircleShape),
                                                )
                                            } else {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    modifier = Modifier.size(36.dp),
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(user.screenName.take(1))
                                                    }
                                                }
                                            }
                                        },
                                        headlineContent = {
                                            Text(
                                                text = user.screenName,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        supportingContent = user.description.takeIf { it.isNotBlank() }?.let {
                                            { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        },
                                        modifier = Modifier.clickable { onSelectFriend(user) },
                                    )
                                }
                            }
                        }

                        // Legacy SideBar equivalent: vertical ↑ / A..Z / # quick jump rail
                        Column(
                            modifier = Modifier
                                .width(22.dp)
                                .fillMaxHeight()
                                .padding(vertical = 4.dp)
                                .pointerInput(sectionFirstIndex) {
                                    detectVerticalDragGestures { change, _ ->
                                        change.consume()
                                        val step = size.height.toFloat() / sidebarLetters.size.coerceAtLeast(1)
                                        val idx = (change.position.y / step).toInt().coerceIn(0, sidebarLetters.lastIndex)
                                        val ch = sidebarLetters[idx]
                                        val targetIdx = if (ch == '↑') 0 else sectionFirstIndex[ch]
                                        if (targetIdx != null) {
                                            scope.launch { listState.scrollToItem(targetIdx) }
                                        }
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            sidebarLetters.forEach { ch ->
                                val hasItems = ch == '↑' || sectionFirstIndex.containsKey(ch)
                                Text(
                                    text = ch.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasItems) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier.clickable(enabled = hasItems) {
                                        val targetIdx = if (ch == '↑') 0 else sectionFirstIndex[ch]
                                        if (targetIdx != null) {
                                            scope.launch { listState.scrollToItem(targetIdx) }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TopicPickerSheet(
    query: String,
    isSearching: Boolean,
    searchResults: List<WeiboTopicItem>,
    searchError: String?,
    hotSearches: List<HotSearchItem>,
    onQueryChange: (String) -> Unit,
    onSearchNow: () -> Unit,
    onSelectTopic: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cleanQuery = query.trim().trim('#')
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "搜索或插入 #话题#",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                leadingIcon = { Icon(Icons.Rounded.Tag, contentDescription = null) },
                placeholder = { Text("搜索微博话题，或直接输入话题名") },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotBlank()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空")
                            }
                            IconButton(onClick = onSearchNow) {
                                Icon(Icons.Rounded.Search, contentDescription = "搜索话题")
                            }
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearchNow() }),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (cleanQuery.isNotBlank()) {
                ListItem(
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    headlineContent = {
                        Text(
                            text = "直接插入 #$cleanQuery#",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    },
                    modifier = Modifier.clickable { onSelectTopic(cleanQuery) },
                )
                HorizontalDivider()

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 340.dp),
                ) {
                    when {
                        isSearching && searchResults.isEmpty() -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                        searchResults.isNotEmpty() -> LazyColumn {
                            items(searchResults, key = { it.title }) { topic ->
                                ListItem(
                                    leadingContent = {
                                        Icon(Icons.Rounded.Tag, contentDescription = null)
                                    },
                                    headlineContent = {
                                        Text("#${topic.title}#", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    supportingContent = topic.subtitle.takeIf { it.isNotBlank() }?.let { sub ->
                                        { Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    },
                                    modifier = Modifier.clickable { onSelectTopic(topic.title) },
                                )
                            }
                        }
                        !searchError.isNullOrBlank() -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = searchError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (hotSearches.isNotEmpty()) {
                Text(
                    text = "微博热门话题",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    hotSearches.take(18).forEach { hot ->
                        AssistChip(
                            onClick = { onSelectTopic(hot.word.trim('#')) },
                            label = { Text("#${hot.word.trim('#')}#") },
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
fun VisibilityPickerSheet(
    selectedVisibility: VisibilityOption,
    selectedGroupId: String?,
    customGroups: List<TimelineGroup>,
    onSelect: (VisibilityOption, String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "选择微博可见范围",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            listOf(
                VisibilityOption.PUBLIC to Icons.Rounded.Public,
                VisibilityOption.FRIEND_CIRCLE to Icons.Rounded.People,
                VisibilityOption.SELF_ONLY to Icons.Rounded.Lock,
            ).forEach { (option, icon) ->
                val isSelected = selectedVisibility == option
                ListItem(
                    leadingContent = { Icon(icon, contentDescription = null) },
                    headlineContent = { Text(option.label) },
                    supportingContent = { Text(option.subtitle) },
                    trailingContent = if (isSelected) {
                        { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                    modifier = Modifier.clickable {
                        onSelect(option, null, null)
                        onDismiss()
                    },
                )
            }

            val groupChoices = customGroups.filter { it.type == TimelineGroupType.CUSTOM }
            if (groupChoices.isNotEmpty()) {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "指定关注分组可见",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                    items(groupChoices, key = { it.gid }) { group ->
                        val isSelected = selectedVisibility == VisibilityOption.GROUP && selectedGroupId == group.gid
                        ListItem(
                            headlineContent = { Text(group.title) },
                            trailingContent = if (isSelected) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                            } else null,
                            modifier = Modifier.clickable {
                                onSelect(VisibilityOption.GROUP, group.gid, group.title)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleTimeDialog(
    currentScheduledAt: Long?,
    onConfirm: (Long) -> Unit,
    onClearSchedule: () -> Unit,
    onDismiss: () -> Unit,
) {
    val now = remember { System.currentTimeMillis() }
    var targetMs by remember(currentScheduledAt) {
        mutableLongStateOf(
            currentScheduledAt?.takeIf { it > now + 60_000L } ?: (now + 2 * 60_000L),
        )
    }
    val formatter = remember { SimpleDateFormat("MM月dd日 HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Schedule, contentDescription = null) },
        title = { Text("定时发送微博") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "预计发送时间：${formatter.format(Date(targetMs))}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val baseNow = System.currentTimeMillis()
                    listOf(
                        "2 分钟后" to (baseNow + 2 * 60_000L),
                        "10 分钟后" to (baseNow + 10 * 60_000L),
                        "1 小时后" to (baseNow + 60 * 60_000L),
                        "明天 09:00" to tomorrowNineAmMillis(),
                    ).forEach { (label, ts) ->
                        FilterChip(
                            selected = kotlin.math.abs(targetMs - ts) < 30_000L,
                            onClick = { targetMs = ts },
                            label = { Text(label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = {
                            val minAllowed = System.currentTimeMillis() + 60_000L
                            targetMs = (targetMs - 5 * 60_000L).coerceAtLeast(minAllowed)
                        },
                    ) {
                        Text("-5 分钟")
                    }
                    TextButton(
                        onClick = { targetMs += 5 * 60_000L },
                    ) {
                        Text("+5 分钟")
                    }
                    TextButton(
                        onClick = { targetMs += 60 * 60_000L },
                    ) {
                        Text("+1 小时")
                    }
                }
                Text(
                    text = "使用系统 WorkManager 低功耗调度，无需申请精准闹钟敏感权限；到点后若遇网络异常会自动转入草稿箱并支持通知栏一键重试。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val minValid = System.currentTimeMillis() + 60_000L
                    onConfirm(targetMs.coerceAtLeast(minValid))
                },
            ) {
                Text("确认定时")
            }
        },
        dismissButton = {
            Row {
                if (currentScheduledAt != null) {
                    TextButton(onClick = onClearSchedule) {
                        Text("取消定时")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TailEditorDialog(
    currentTail: String,
    saveAsDefaultInitial: Boolean,
    onConfirm: (tail: String, saveAsDefault: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var tailInput by remember(currentTail) { mutableStateOf(currentTail) }
    var saveAsDefault by remember(saveAsDefaultInitial) { mutableStateOf(saveAsDefaultInitial) }

    val presets = remember {
        listOf("来自 Folio", "来自 Android 客户端", "via Folio", "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("自定义发博小尾巴") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tailInput,
                    onValueChange = { tailInput = it.take(36) },
                    label = { Text("小尾巴内容（留空即不附加）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = { tailInput = preset },
                            label = { Text(preset.ifBlank { "清空" }) },
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { saveAsDefault = !saveAsDefault },
                ) {
                    Checkbox(
                        checked = saveAsDefault,
                        onCheckedChange = { saveAsDefault = it },
                    )
                    Text("设为默认发博小尾巴", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(tailInput.trim(), saveAsDefault) }) {
                Text("应用")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
fun ArticleLinkDialog(
    currentUrl: String?,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("附带长文章 / 外链卡片") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it.trim() },
                    label = { Text("输入 https:// 链接或头条文章地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "微博会自动将附带的合法链接解析为网页/长文章卡片。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = urlInput.trim().takeIf { it.isNotBlank() }
                    onConfirm(clean)
                },
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private fun tomorrowNineAmMillis(): Long {
    val cal = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, 1)
        set(Calendar.HOUR_OF_DAY, 9)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}
