package com.folio.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.folio.core.network.WeiboEmojiCacheManager
import com.folio.core.network.WeiboEmojiEntry

fun chunkEmojisIntoPages(
    entries: List<WeiboEmojiEntry>,
    columns: Int = 7,
    rows: Int = 4,
): List<List<WeiboEmojiEntry>> {
    val pageSize = (columns * rows).coerceAtLeast(1)
    if (entries.isEmpty()) return emptyList()
    return entries.chunked(pageSize)
}

/**
 * Lightweight horizontally-paged Weibo emoji picker (4 rows × 7 columns per page).
 * Uses static rows inside [HorizontalPager] instead of nested lazy grids to eliminate jank.
 */
@Composable
fun FolioPagedEmojiPicker(
    entries: List<WeiboEmojiEntry>,
    onEmojiClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    cacheKeyVersion: Int = 0,
    columns: Int = 7,
    rows: Int = 4,
) {
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val context = LocalContext.current
    val pages = remember(entries, columns, rows) {
        chunkEmojisIntoPages(entries, columns = columns, rows = rows)
    }

    if (pages.isEmpty()) return

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })
    val rowHeight = 42.dp
    val gridHeight = rowHeight * rows

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.canvas),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxWidth()
                .height(gridHeight + 12.dp),
        ) { pageIndex ->
            val pageEntries = pages[pageIndex]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(rowHeight),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        for (c in 0 until columns) {
                            val idx = r * columns + c
                            val entry = pageEntries.getOrNull(idx)
                            if (entry != null) {
                                val iconModel: Any = remember(entry.url, cacheKeyVersion) {
                                    WeiboEmojiCacheManager.localIconFile(context, entry.url) ?: entry.url
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(rowHeight)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            haptics.tick()
                                            onEmojiClick(entry.phrase)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AsyncImage(
                                        model = iconModel,
                                        contentDescription = entry.phrase,
                                        modifier = Modifier.size(26.dp),
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        if (pages.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (pages.size <= 10) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        repeat(pages.size) { index ->
                            val selected = pagerState.currentPage == index
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 14.dp else 5.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) tokens.inkPrimary else tokens.hairlineStrong),
                            )
                        }
                    }
                } else {
                    Text(
                        text = "${pagerState.currentPage + 1} / ${pages.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = tokens.inkSecondary,
                    )
                }
            }
        }
    }
}
