package com.folio.feature.timeline.detail

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.folio.core.network.ArticleBlock
import com.folio.core.network.WeiboArticleDetail
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LongArticleReaderScreen(
    title: String,
    articleUrl: String,
    isLoading: Boolean,
    articleDetail: WeiboArticleDetail?,
    errorMessage: String?,
    onRetry: () -> Unit,
    onOpenImage: (List<WeiboMediaItem>, Int) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val safeUrl = remember(articleUrl) {
        when {
            articleUrl.startsWith("http://") -> "https://${articleUrl.removePrefix("http://")}"
            articleUrl.startsWith("//") -> "https:$articleUrl"
            else -> articleUrl
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                },
                title = {
                    Text(
                        text = articleDetail?.title?.ifBlank { title } ?: title.ifBlank { "头条长文章" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (articleDetail != null) {
                        IconButton(
                            onClick = {
                                val fullText = buildString {
                                    appendLine(articleDetail.title)
                                    articleDetail.blocks.forEach { block ->
                                        when (block) {
                                            is ArticleBlock.Heading -> appendLine("\n${block.text}")
                                            is ArticleBlock.Paragraph -> appendLine("\n${block.text}")
                                            is ArticleBlock.Image -> Unit
                                        }
                                    }
                                }.trim()
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Article", fullText))
                                scope.launch { snackbarHostState.showSnackbar("已复制长文章正文") }
                            },
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "复制正文")
                        }
                    }
                    if (safeUrl.startsWith("https://")) {
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "$title $safeUrl")
                                }
                                context.startActivity(Intent.createChooser(intent, "分享长文章"))
                            },
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "分享链接")
                        }
                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)))
                                }
                            },
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = "在浏览器打开")
                        }
                    }
                },
            )
        },
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding(),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            when {
                isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                errorMessage != null && articleDetail == null -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = onRetry) { Text("重试加载") }
                }
                articleDetail != null -> {
                    val imageMediaItems = remember(articleDetail) {
                        articleDetail.blocks.filterIsInstance<ArticleBlock.Image>().mapIndexed { idx, img ->
                            WeiboMediaItem(
                                id = "article_img_$idx",
                                type = WeiboMediaType.IMAGE,
                                thumbnailUrl = img.url,
                                largeUrl = img.url,
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 40.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        articleDetail.coverUrl?.takeIf { it.isNotBlank() }?.let { cover ->
                            item(key = "cover") {
                                AsyncImage(
                                    model = cover,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(210.dp)
                                        .clip(MaterialTheme.shapes.large),
                                )
                            }
                        }

                        item(key = "title") {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = articleDetail.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                                val meta = listOf(articleDetail.authorName, articleDetail.publishTime)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                            }
                        }

                        itemsIndexed(articleDetail.blocks) { idx, block ->
                            when (block) {
                                is ArticleBlock.Heading -> Text(
                                    text = block.text,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                                is ArticleBlock.Paragraph -> Text(
                                    text = block.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.15f,
                                )
                                is ArticleBlock.Image -> {
                                    val imgIndex = imageMediaItems.indexOfFirst { it.largeUrl == block.url }.coerceAtLeast(0)
                                    AsyncImage(
                                        model = block.url,
                                        contentDescription = block.caption,
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(MaterialTheme.shapes.medium)
                                            .clickable {
                                                if (imageMediaItems.isNotEmpty()) {
                                                    onOpenImage(imageMediaItems, imgIndex)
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
}
