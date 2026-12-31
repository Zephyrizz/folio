package com.folio.feature.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mood
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.folio.core.ui.FolioModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioHairlineDivider
import com.folio.core.ui.FolioPagedEmojiPicker
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.FolioSheetHeader
import com.folio.core.ui.FolioTactilePillButton
import com.folio.core.ui.folioRaisedSurface
import com.folio.core.ui.folioRecessedWell
import com.folio.core.ui.rememberFolioHaptics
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
    val tokens = FolioDesign.tokens
    val entries = remember(categories) {
        WeiboEmojiRegistry.flattenedEntries(categories)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.canvas),
    ) {
        FolioHairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(tokens.surface)
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "微博表情",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tokens.inkPrimary,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    enabled = !isSyncing,
                    onClick = onRefreshSync,
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "同步全部官方表情",
                        tint = if (isSyncing) tokens.inkSecondary.copy(alpha = 0.4f) else tokens.inkSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭表情面板",
                        tint = tokens.inkSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
        FolioHairlineDivider()
        FolioPagedEmojiPicker(
            entries = entries,
            cacheKeyVersion = cachedCount,
            onEmojiClick = onEmojiClick,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerMoreOptionsSheet(
    tailText: String,
    articleUrl: String?,
    onOpenTail: () -> Unit,
    onOpenArticle: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            FolioSheetHeader(title = "更多选项")
            FolioGroupedCard {
                FolioGroupedRow(
                    title = "自定义小尾巴",
                    trailingText = tailText.ifBlank { "未设置" },
                    leadingIcon = Icons.Rounded.Mood,
                    onClick = {
                        onDismiss()
                        onOpenTail()
                    },
                )
                FolioGroupedRow(
                    title = "附带长文章 / 外链",
                    trailingText = if (!articleUrl.isNullOrBlank()) "已添加" else "未设置",
                    leadingIcon = Icons.Rounded.Link,
                    showDivider = false,
                    onClick = {
                        onDismiss()
                        onOpenArticle()
                    },
                )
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
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            idx += 1 + groupUsers.size
        }
        map
    }

    val sidebarLetters = remember {
        listOf('↑') + ('A'..'Z').toList() + listOf('#')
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
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FolioSheetHeader(title = "@好友")

            // 38dp Pill Search Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, CircleShape)
                    .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = tokens.inkSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索或输入完整昵称",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.inkSecondary,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = tokens.inkPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotBlank()) {
                    TextButton(
                        onClick = { onManualInput(query.trim()) },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text("插入", color = tokens.searchBlue, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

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
                        CircularProgressIndicator(color = tokens.inkPrimary, strokeWidth = 2.dp)
                    }
                    filtered.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = errorMessage ?: "未找到匹配好友，可直接点右上角“插入”",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.inkSecondary,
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
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = tokens.inkSecondary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(tokens.surface)
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                items(users, key = { it.uid }) { user ->
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    haptics.tick()
                                                    onSelectFriend(user)
                                                }
                                                .padding(vertical = 10.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(CircleShape)
                                                    .background(tokens.surface)
                                                    .border(0.75.dp, tokens.hairline, CircleShape),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (user.avatarUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = user.avatarUrl,
                                                        contentDescription = user.screenName,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                } else {
                                                    Text(
                                                        text = user.screenName.take(1).ifBlank { "微" },
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = tokens.inkPrimary,
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = user.screenName,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                                                    color = tokens.inkPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (user.description.isNotBlank()) {
                                                    Text(
                                                        text = user.description,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = tokens.inkSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        FolioHairlineDivider(modifier = Modifier.padding(start = 52.dp))
                                    }
                                }
                            }
                        }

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
                                    color = if (hasItems) tokens.searchBlue else tokens.inkSecondary.copy(alpha = 0.3f),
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
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val cleanQuery = query.trim().trim('#')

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
            FolioSheetHeader(title = "插入 #话题#")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(CircleShape)
                    .background(tokens.surface)
                    .border(0.75.dp, tokens.hairline, CircleShape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tag,
                    contentDescription = null,
                    tint = tokens.inkSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "搜索或直接输入话题名",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.inkSecondary,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = tokens.inkPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearchNow() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotBlank()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空",
                            tint = tokens.inkSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    IconButton(onClick = onSearchNow, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "搜索话题",
                            tint = tokens.searchBlue,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            if (cleanQuery.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(tokens.surface)
                        .border(0.75.dp, tokens.hairline, RoundedCornerShape(12.dp))
                        .clickable {
                            haptics.tick()
                            onSelectTopic(cleanQuery)
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = tokens.searchBlue,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "直接插入 #$cleanQuery#",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tokens.searchBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 320.dp),
                ) {
                    when {
                        isSearching && searchResults.isEmpty() -> Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = tokens.inkPrimary, strokeWidth = 2.dp)
                        }
                        searchResults.isNotEmpty() -> LazyColumn {
                            items(searchResults, key = { it.title }) { topic ->
                                Column {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                haptics.tick()
                                                onSelectTopic(topic.title)
                                            }
                                            .padding(vertical = 11.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tag,
                                            contentDescription = null,
                                            tint = tokens.searchBlue,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "#${topic.title}#",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = tokens.inkPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (topic.subtitle.isNotBlank()) {
                                                Text(
                                                    text = topic.subtitle,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = tokens.inkSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    FolioHairlineDivider(modifier = Modifier.padding(start = 32.dp))
                                }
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
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.inkSecondary,
                            )
                        }
                    }
                }
            } else if (hotSearches.isNotEmpty()) {
                Text(
                    text = "热门话题",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkSecondary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    hotSearches.take(18).forEach { hot ->
                        val word = hot.word.trim('#')
                        Box(
                            modifier = Modifier
                                .folioRaisedSurface(
                                    shape = CircleShape,
                                    backgroundColor = tokens.surface,
                                    borderColor = tokens.hairline,
                                    elevation = 0.dp,
                                )
                                .clickable {
                                    haptics.tick()
                                    onSelectTopic(word)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "#$word#",
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.inkPrimary,
                                maxLines = 1,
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
fun VisibilityPickerSheet(
    selectedVisibility: VisibilityOption,
    selectedGroupId: String?,
    customGroups: List<TimelineGroup>,
    onSelect: (VisibilityOption, String?, String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
            FolioSheetHeader(title = "谁可以看")

            val baseOptions = listOf(
                VisibilityOption.PUBLIC to Icons.Rounded.Public,
                VisibilityOption.FRIEND_CIRCLE to Icons.Rounded.People,
                VisibilityOption.SELF_ONLY to Icons.Rounded.Lock,
            )
            FolioGroupedCard {
                baseOptions.forEachIndexed { idx, (option, icon) ->
                    val isSelected = selectedVisibility == option
                    FolioGroupedRow(
                        title = option.label,
                        subtitle = option.subtitle,
                        leadingIcon = icon,
                        showChevron = false,
                        showDivider = idx < baseOptions.lastIndex,
                        trailingContent = if (isSelected) {
                            {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(tokens.accent),
                                )
                            }
                        } else null,
                        onClick = {
                            haptics.tick()
                            onSelect(option, null, null)
                            onDismiss()
                        },
                    )
                }
            }

            val groupChoices = customGroups.filter { it.type == TimelineGroupType.CUSTOM }
            if (groupChoices.isNotEmpty()) {
                Text(
                    text = "指定分组可见",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = tokens.inkSecondary,
                )
                FolioGroupedCard {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(groupChoices, key = { it.gid }) { group ->
                            val isSelected = selectedVisibility == VisibilityOption.GROUP && selectedGroupId == group.gid
                            val isLast = group.gid == groupChoices.last().gid
                            FolioGroupedRow(
                                title = group.title,
                                showChevron = false,
                                showDivider = !isLast,
                                trailingContent = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else null,
                                onClick = {
                                    haptics.tick()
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleTimeDialog(
    currentScheduledAt: Long?,
    onConfirm: (Long) -> Unit,
    onClearSchedule: () -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val now = remember { System.currentTimeMillis() }
    var targetMs by remember(currentScheduledAt) {
        mutableLongStateOf(
            currentScheduledAt?.takeIf { it > now + 60_000L } ?: (now + 2 * 60_000L),
        )
    }
    val formatter = remember { SimpleDateFormat("MM月dd日 HH:mm", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.canvas,
        titleContentColor = tokens.inkPrimary,
        textContentColor = tokens.inkPrimary,
        icon = { Icon(Icons.Rounded.Schedule, contentDescription = null, tint = tokens.inkPrimary) },
        title = {
            Text(
                text = "定时发送",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .folioRecessedWell(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = formatter.format(Date(targetMs)),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = tokens.searchBlue,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val baseNow = System.currentTimeMillis()
                    listOf(
                        "2 分钟后" to (baseNow + 2 * 60_000L),
                        "10 分钟后" to (baseNow + 10 * 60_000L),
                        "1 小时后" to (baseNow + 60 * 60_000L),
                        "明天 09:00" to tomorrowNineAmMillis(),
                    ).forEach { (label, ts) ->
                        val selected = kotlin.math.abs(targetMs - ts) < 30_000L
                        Box(
                            modifier = Modifier
                                .folioRaisedSurface(
                                    shape = CircleShape,
                                    backgroundColor = if (selected) tokens.inkPrimary else tokens.surface,
                                    borderColor = if (selected) tokens.inkPrimary else tokens.hairline,
                                    elevation = 0.dp,
                                )
                                .clickable {
                                    haptics.tick()
                                    targetMs = ts
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) tokens.canvas else tokens.inkPrimary,
                            )
                        }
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
                        Text("-5 分钟", color = tokens.inkSecondary)
                    }
                    TextButton(onClick = { targetMs += 5 * 60_000L }) {
                        Text("+5 分钟", color = tokens.inkPrimary)
                    }
                    TextButton(onClick = { targetMs += 60 * 60_000L }) {
                        Text("+1 小时", color = tokens.inkPrimary)
                    }
                }
                Text(
                    text = "使用系统 WorkManager 低功耗调度，无需精准闹钟权限；失败时自动转入草稿箱。",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.inkSecondary,
                )
            }
        },
        confirmButton = {
            FolioTactilePillButton(
                text = "确认定时",
                accent = true,
                onClick = {
                    val minValid = System.currentTimeMillis() + 60_000L
                    onConfirm(targetMs.coerceAtLeast(minValid))
                },
            )
        },
        dismissButton = {
            Row {
                if (currentScheduledAt != null) {
                    TextButton(onClick = onClearSchedule) {
                        Text("取消定时", color = tokens.semanticRed)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("关闭", color = tokens.inkSecondary)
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
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    var tailInput by remember(currentTail) { mutableStateOf(currentTail) }
    var saveAsDefault by remember(saveAsDefaultInitial) { mutableStateOf(saveAsDefaultInitial) }

    val presets = remember {
        listOf("来自 Folio", "来自 Android 客户端", "via Folio", "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.canvas,
        titleContentColor = tokens.inkPrimary,
        textContentColor = tokens.inkPrimary,
        title = {
            Text(
                text = "自定义发博小尾巴",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .folioRecessedWell(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (tailInput.isEmpty()) {
                        Text(
                            text = "留空即不附加",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.inkSecondary,
                        )
                    }
                    BasicTextField(
                        value = tailInput,
                        onValueChange = { tailInput = it.take(36) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = tokens.inkPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .folioRaisedSurface(
                                    shape = CircleShape,
                                    backgroundColor = tokens.surface,
                                    borderColor = tokens.hairline,
                                    elevation = 0.dp,
                                )
                                .clickable {
                                    haptics.tick()
                                    tailInput = preset
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = preset.ifBlank { "清空" },
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.inkPrimary,
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            haptics.tick()
                            saveAsDefault = !saveAsDefault
                        }
                        .padding(vertical = 2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (saveAsDefault) tokens.accent else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (saveAsDefault) tokens.accent else tokens.hairlineStrong,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (saveAsDefault) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                    Text(
                        text = "设为默认发博小尾巴",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.inkPrimary,
                    )
                }
            }
        },
        confirmButton = {
            FolioTactilePillButton(
                text = "应用",
                accent = true,
                onClick = { onConfirm(tailInput.trim(), saveAsDefault) },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = tokens.inkSecondary)
            }
        },
    )
}

@Composable
fun ArticleLinkDialog(
    currentUrl: String?,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = FolioDesign.tokens
    var urlInput by remember(currentUrl) { mutableStateOf(currentUrl.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = tokens.canvas,
        titleContentColor = tokens.inkPrimary,
        textContentColor = tokens.inkPrimary,
        title = {
            Text(
                text = "附带长文章 / 外链卡片",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .folioRecessedWell(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    if (urlInput.isEmpty()) {
                        Text(
                            text = "输入 https:// 链接或头条文章地址",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.inkSecondary,
                        )
                    }
                    BasicTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it.trim() },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = tokens.inkPrimary),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Text(
                    text = "微博会自动将合法链接解析为网页或长文章卡片。",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.inkSecondary,
                )
            }
        },
        confirmButton = {
            FolioTactilePillButton(
                text = "确定",
                accent = true,
                onClick = {
                    val clean = urlInput.trim().takeIf { it.isNotBlank() }
                    onConfirm(clean)
                },
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = tokens.inkSecondary)
            }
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
