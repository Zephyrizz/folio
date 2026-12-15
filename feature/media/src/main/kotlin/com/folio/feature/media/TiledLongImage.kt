package com.folio.feature.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.security.MessageDigest

private data class LongImageTile(
    val index: Int,
    val rect: Rect,
    val imageWidth: Int,
)

/**
 * Renders ultra-long Weibo images using Android's native `BitmapRegionDecoder` sliced into
 * crisp vertical tiles starting from the top (`y = 0`), preventing blur or OOM.
 */
@Composable
fun TiledLongImage(
    url: String,
    okHttpClient: OkHttpClient,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    topToolbarClearance: Dp = 60.dp,
    bottomClearance: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    var cachedFile by remember(url) { mutableStateOf<File?>(null) }
    var decoder by remember(url) { mutableStateOf<BitmapRegionDecoder?>(null) }
    var tiles by remember(url) { mutableStateOf<List<LongImageTile>>(emptyList()) }
    var loadError by remember(url) { mutableStateOf<String?>(null) }
    var zoomScale by remember(url) { mutableFloatStateOf(1f) }

    LaunchedEffect(url) {
        loadError = null
        tiles = emptyList()
        runCatching {
            val file = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "long_img_cache").apply { mkdirs() }
                val key = sha256Hex(url)
                val target = File(dir, "$key.img")
                if (!target.exists() || target.length() == 0L) {
                    val bytes = MediaStoreSaver.downloadBytes(okHttpClient, url)
                    target.writeBytes(bytes)
                }
                target
            }
            val regionDecoder = withContext(Dispatchers.IO) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    BitmapRegionDecoder.newInstance(file.absolutePath)
                } else {
                    @Suppress("DEPRECATION")
                    BitmapRegionDecoder.newInstance(file.absolutePath, false)
                }
            } ?: error("不支持分片解码该超长图")

            val imgWidth = regionDecoder.width.coerceAtLeast(1)
            val imgHeight = regionDecoder.height.coerceAtLeast(1)
            val tileHeightPx = 1200
            val builtTiles = mutableListOf<LongImageTile>()
            var y = 0
            var idx = 0
            while (y < imgHeight) {
                val bottom = minOf(y + tileHeightPx, imgHeight)
                builtTiles += LongImageTile(
                    index = idx++,
                    rect = Rect(0, y, imgWidth, bottom),
                    imageWidth = imgWidth,
                )
                y = bottom
            }
            cachedFile = file
            decoder = regionDecoder
            tiles = builtTiles
        }.onFailure { err ->
            loadError = err.message ?: "超长图加载失败"
        }
    }

    DisposableEffect(decoder) {
        val current = decoder
        onDispose {
            runCatching { current?.recycle() }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .clipToBounds()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { zoomScale = if (zoomScale > 1.2f) 1f else 2f },
                    onLongPress = { onLongPress() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        val viewportWidthPx = with(density) { maxWidth.toPx() }

        when {
            loadError != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp),
                ) {
                    Text(
                        text = loadError ?: "超长图加载失败",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            decoder == null || tiles.isEmpty() -> {
                CircularProgressIndicator(color = Color.White)
            }
            else -> {
                val activeDecoder = decoder!!
                val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    contentPadding = PaddingValues(
                        top = topToolbarClearance,
                        bottom = navBottom + bottomClearance,
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                        },
                ) {
                    items(tiles, key = { "${cachedFile?.name}_${it.index}" }) { tile ->
                        val tileHeightDp = with(density) {
                            val scaledPx = viewportWidthPx * (tile.rect.height().toFloat() / tile.imageWidth.toFloat())
                            scaledPx.toDp()
                        }
                        var bitmap by remember(tile.index, activeDecoder) { mutableStateOf<Bitmap?>(null) }

                        LaunchedEffect(tile.index, activeDecoder) {
                            bitmap = withContext(Dispatchers.IO) {
                                runCatching {
                                    val opts = BitmapFactory.Options().apply {
                                        inPreferredConfig = Bitmap.Config.ARGB_8888
                                    }
                                    synchronized(activeDecoder) {
                                        activeDecoder.decodeRegion(tile.rect, opts)
                                    }
                                }.getOrNull()
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(tileHeightDp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = bitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                CircularProgressIndicator(color = Color.White.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(24)
}
