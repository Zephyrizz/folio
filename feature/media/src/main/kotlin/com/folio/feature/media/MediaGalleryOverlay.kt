package com.folio.feature.media

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.MotionPhotosOn
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.folio.core.network.WeiboMediaItem
import com.folio.core.network.WeiboMediaType
import com.folio.core.ui.FolioDesign
import com.folio.core.ui.FolioEaseOut
import com.folio.core.ui.FolioGroupedCard
import com.folio.core.ui.FolioGroupedRow
import com.folio.core.ui.FolioSheetHandle
import com.folio.core.ui.rememberFolioHaptics
import com.folio.core.ui.folioRaisedSurface
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import kotlin.math.abs

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGalleryOverlay(
    items: List<WeiboMediaItem>,
    initialIndex: Int,
    imageQualityTier: Int = 1,
    okHttpClient: OkHttpClient,
    onOpenVideo: (WeiboMediaItem) -> Unit,
    onResolveStatusCaption: (suspend (mid: String) -> String?)? = null,
    onOpenSourceStatus: ((mid: String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = FolioDesign.tokens
    val haptics = rememberFolioHaptics()
    val snackbarHostState = remember { SnackbarHostState() }
    val safeStartIndex = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(initialPage = safeStartIndex, pageCount = { items.size })

    var showChrome by remember { mutableStateOf(true) }
    var activeScale by remember { mutableFloatStateOf(1f) }
    var dismissProgress by remember { mutableFloatStateOf(0f) }
    var actionMenuTarget by remember { mutableStateOf<WeiboMediaItem?>(null) }
    var qrDecodedResult by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    BackHandler { onDismiss() }

    val currentItem = items.getOrElse(pagerState.currentPage) { items.first() }
    val backdropAlpha = (1f - dismissProgress * 0.85f).coerceIn(0.15f, 1f)
    val resolvedCaptions = remember { mutableStateMapOf<String, String>() }
    val activeSourceMid = currentItem.sourceMid?.takeIf { it.isNotBlank() }

    LaunchedEffect(activeSourceMid, currentItem.sourceText) {
        val mid = activeSourceMid ?: return@LaunchedEffect
        if (currentItem.sourceText.isNullOrBlank() &&
            !resolvedCaptions.containsKey(mid) &&
            onResolveStatusCaption != null
        ) {
            val fetched = runCatching { onResolveStatusCaption(mid) }.getOrNull()?.trim().orEmpty()
            resolvedCaptions[mid] = fetched
        }
    }

    val activeCaption = (
        currentItem.sourceText?.takeIf { it.isNotBlank() }
            ?: activeSourceMid?.let { resolvedCaptions[it] }
        )?.trim().orEmpty()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = backdropAlpha)),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = activeScale <= 1.02f && dismissProgress == 0f,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            when (item.type) {
                WeiboMediaType.VIDEO -> {
                    VideoPosterPage(
                        item = item,
                        onPlayClick = { onOpenVideo(item) },
                        onTap = { showChrome = !showChrome },
                        onLongPress = { actionMenuTarget = item },
                    )
                }
                WeiboMediaType.LIVE_PHOTO -> {
                    LivePhotoGalleryPage(
                        item = item,
                        imageQualityTier = imageQualityTier,
                        isCurrentPage = page == pagerState.currentPage,
                        okHttpClient = okHttpClient,
                        onScaleChanged = { if (page == pagerState.currentPage) activeScale = it },
                        onDismissProgress = { if (page == pagerState.currentPage) dismissProgress = it },
                        onPullDismiss = onDismiss,
                        onTap = { showChrome = !showChrome },
                        onLongPress = { actionMenuTarget = item },
                    )
                }
                WeiboMediaType.IMAGE, WeiboMediaType.GIF -> {
                    val displayUrl = item.imageUrlForTier(imageQualityTier)
                    if (item.isUltraLong && item.type == WeiboMediaType.IMAGE) {
                        TiledLongImage(
                            url = displayUrl,
                            okHttpClient = okHttpClient,
                            onTap = { showChrome = !showChrome },
                            onLongPress = { actionMenuTarget = item },
                            topToolbarClearance = 60.dp,
                        )
                    } else {
                        ZoomableImagePage(
                            item = item,
                            imageUrl = displayUrl,
                            onScaleChanged = { if (page == pagerState.currentPage) activeScale = it },
                            onDismissProgress = { if (page == pagerState.currentPage) dismissProgress = it },
                            onPullDismiss = onDismiss,
                            onTap = { onDismiss() },
                            onLongPress = { actionMenuTarget = item },
                        )
                    }
                }
            }
        }

        // Top Floating Capsule Chrome (Braun OLED Dark)
        AnimatedVisibility(
            visible = showChrome && dismissProgress < 0.05f,
            enter = fadeIn(androidx.compose.animation.core.tween(200, easing = FolioEaseOut)),
            exit = fadeOut(androidx.compose.animation.core.tween(180, easing = FolioEaseOut)),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GalleryCapsuleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "关闭画廊",
                        onClick = onDismiss,
                    )
                    val typeLabel = when {
                        currentItem.type == WeiboMediaType.LIVE_PHOTO -> "LIVE"
                        currentItem.type == WeiboMediaType.GIF -> "GIF"
                        currentItem.type == WeiboMediaType.VIDEO -> "视频"
                        currentItem.isUltraLong -> "超长图"
                        else -> null
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xA6131317))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${items.size}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum",
                            ),
                        )
                        if (typeLabel != null) {
                            Text(
                                text = typeLabel,
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (items.size > 1) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xA6131317))
                                .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                                .clickable {
                                    if (isWorking) return@clickable
                                    haptics.confirm()
                                    scope.launch {
                                        isWorking = true
                                        var savedCount = 0
                                        for (media in items) {
                                            val res = saveMediaItem(context, okHttpClient, media, forceStaticImage = true)
                                            if (res.isSuccess) savedCount++
                                        }
                                        isWorking = false
                                        snackbarHostState.showSnackbar("已保存全部 $savedCount/${items.size} 项至相册 FolioMedia")
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DownloadForOffline,
                                contentDescription = "下载全部原图",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "全部原图",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    GalleryCapsuleIconButton(
                        icon = Icons.Rounded.Download,
                        contentDescription = "下载原图",
                        onClick = {
                            if (isWorking) return@GalleryCapsuleIconButton
                            haptics.confirm()
                            scope.launch {
                                isWorking = true
                                val res = saveMediaItem(context, okHttpClient, currentItem, forceStaticImage = true)
                                isWorking = false
                                snackbarHostState.showSnackbar(
                                    res.fold(
                                        onSuccess = { name -> "已保存原图至相册 FolioMedia ($name)" },
                                        onFailure = { err -> "保存失败：${err.message}" },
                                    ),
                                )
                            }
                        },
                    )
                    GalleryCapsuleIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = "系统分享",
                        onClick = {
                            if (isWorking) return@GalleryCapsuleIconButton
                            scope.launch {
                                isWorking = true
                                val shareUrl = if (currentItem.type == WeiboMediaType.VIDEO && !currentItem.videoUrl.isNullOrBlank()) {
                                    currentItem.videoUrl!!
                                } else {
                                    currentItem.originalUrl.ifBlank { currentItem.largeUrl }
                                }
                                val mime = when (currentItem.type) {
                                    WeiboMediaType.VIDEO -> "video/mp4"
                                    WeiboMediaType.GIF -> "image/gif"
                                    else -> "image/jpeg"
                                }
                                val uriRes = MediaStoreSaver.exportShareFileUri(context, okHttpClient, shareUrl, mime)
                                isWorking = false
                                uriRes.onSuccess { uri ->
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = mime
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "分享媒体"))
                                }.onFailure { err ->
                                    snackbarHostState.showSnackbar("分享失败：${err.message}")
                                }
                            }
                        },
                    )
                }
            }
        }

        if (isWorking) {
            CircularProgressIndicator(
                color = Color.White,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        val hasBottomCaption = activeSourceMid != null && activeCaption.isNotBlank()

        AnimatedVisibility(
            visible = showChrome && dismissProgress < 0.05f && hasBottomCaption,
            enter = fadeIn(androidx.compose.animation.core.tween(200, easing = FolioEaseOut)),
            exit = fadeOut(androidx.compose.animation.core.tween(180, easing = FolioEaseOut)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xD90B0B0E))
                    .clickable(enabled = activeSourceMid != null && onOpenSourceStatus != null) {
                        activeSourceMid?.let { mid ->
                            onDismiss()
                            onOpenSourceStatus?.invoke(mid)
                        }
                    }
                    .navigationBarsPadding(),
            ) {
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = Color.White.copy(alpha = 0.12f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = activeCaption,
                        color = Color.White.copy(alpha = 0.94f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (onOpenSourceStatus != null) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "查看原微博",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = if (hasBottomCaption) 68.dp else 16.dp),
        )

        // Long-press / More iOS-style grouped Action Sheet (`UI_DESIGN_SPEC.md` §6.7)
        actionMenuTarget?.let { target ->
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { actionMenuTarget = null },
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
                    val hasLiveVideo = target.type == WeiboMediaType.LIVE_PHOTO && !target.videoUrl.isNullOrBlank()
                    val hasQrScan = target.type != WeiboMediaType.VIDEO
                    FolioGroupedCard {
                        FolioGroupedRow(
                            title = when (target.type) {
                                WeiboMediaType.LIVE_PHOTO -> "保存实况照片（静态原图）"
                                WeiboMediaType.GIF -> "保存 GIF 动图至相册"
                                WeiboMediaType.VIDEO -> "保存视频至 Movies/FolioMedia"
                                WeiboMediaType.IMAGE -> "保存原图至 Pictures/FolioMedia"
                            },
                            leadingIcon = Icons.Rounded.Download,
                            showChevron = false,
                            onClick = {
                                actionMenuTarget = null
                                haptics.confirm()
                                scope.launch {
                                    isWorking = true
                                    val res = saveMediaItem(context, okHttpClient, target, forceStaticImage = true)
                                    isWorking = false
                                    snackbarHostState.showSnackbar(
                                        res.fold(
                                            onSuccess = { "已保存至相册 FolioMedia ($it)" },
                                            onFailure = { "保存失败：${it.message}" },
                                        ),
                                    )
                                }
                            },
                        )
                        if (hasLiveVideo) {
                            FolioGroupedRow(
                                title = "保存实况动态视频 (MP4)",
                                subtitle = "以安卓兼容视频保存至 Movies/FolioMedia",
                                leadingIcon = Icons.Rounded.MotionPhotosOn,
                                showChevron = false,
                                onClick = {
                                    actionMenuTarget = null
                                    haptics.confirm()
                                    scope.launch {
                                        isWorking = true
                                        val res = MediaStoreSaver.saveVideoToGallery(
                                            context = context,
                                            okHttpClient = okHttpClient,
                                            url = target.videoUrl!!,
                                            filenamePrefix = "Folio_Live",
                                        )
                                        isWorking = false
                                        snackbarHostState.showSnackbar(
                                            res.fold(
                                                onSuccess = { "已保存实况动态视频 ($it)" },
                                                onFailure = { "保存失败：${it.message}" },
                                            ),
                                        )
                                    }
                                },
                            )
                        }
                        FolioGroupedRow(
                            title = "调用系统分享",
                            leadingIcon = Icons.Rounded.Share,
                            showChevron = false,
                            showDivider = hasQrScan,
                            onClick = {
                                actionMenuTarget = null
                                scope.launch {
                                    isWorking = true
                                    val shareUrl = if (target.type == WeiboMediaType.VIDEO && !target.videoUrl.isNullOrBlank()) {
                                        target.videoUrl!!
                                    } else {
                                        target.originalUrl.ifBlank { target.largeUrl }
                                    }
                                    val mime = when (target.type) {
                                        WeiboMediaType.VIDEO -> "video/mp4"
                                        WeiboMediaType.GIF -> "image/gif"
                                        else -> "image/jpeg"
                                    }
                                    val uriRes = MediaStoreSaver.exportShareFileUri(context, okHttpClient, shareUrl, mime)
                                    isWorking = false
                                    uriRes.onSuccess { uri ->
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = mime
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "分享媒体"))
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar("分享失败：${err.message}")
                                    }
                                }
                            },
                        )
                        if (hasQrScan) {
                            FolioGroupedRow(
                                title = "识别图中二维码",
                                leadingIcon = Icons.Rounded.QrCodeScanner,
                                showChevron = false,
                                showDivider = false,
                                onClick = {
                                    actionMenuTarget = null
                                    scope.launch {
                                        isWorking = true
                                        val qrRes = QrCodeDecoder.decodeQrFromUrl(okHttpClient, target.largeUrl)
                                        isWorking = false
                                        qrRes.onSuccess { code ->
                                            if (code.isNullOrBlank()) {
                                                snackbarHostState.showSnackbar("未在图片中检测到二维码")
                                            } else {
                                                qrDecodedResult = code
                                            }
                                        }.onFailure { err ->
                                            snackbarHostState.showSnackbar("识码失败：${err.message}")
                                        }
                                    }
                                },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .folioRaisedSurface(
                                shape = RoundedCornerShape(14.dp),
                                backgroundColor = tokens.surface,
                                borderColor = tokens.hairline,
                                elevation = 1.dp,
                            )
                            .clickable { actionMenuTarget = null },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "取消",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = tokens.inkPrimary,
                        )
                    }
                }
            }
        }

        qrDecodedResult?.let { code ->
            AlertDialog(
                onDismissRequest = { qrDecodedResult = null },
                containerColor = tokens.canvas,
                title = { Text("识别到二维码内容", color = tokens.inkPrimary) },
                text = { Text(code, color = tokens.inkSecondary) },
                confirmButton = {
                    if (code.startsWith("https://", ignoreCase = true)) {
                        Button(
                            onClick = {
                                qrDecodedResult = null
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(code)))
                                }
                            },
                        ) {
                            Text("打开链接")
                        }
                    } else {
                        Button(
                            onClick = {
                                copyToClipboard(context, code)
                                qrDecodedResult = null
                                scope.launch { snackbarHostState.showSnackbar("已复制二维码内容") }
                            },
                        ) {
                            Text("复制内容")
                        }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            copyToClipboard(context, code)
                            qrDecodedResult = null
                            scope.launch { snackbarHostState.showSnackbar("已复制二维码内容") }
                        },
                    ) {
                        Text("复制")
                    }
                },
            )
        }
    }
}

@Composable
private fun ZoomableImagePage(
    item: WeiboMediaItem,
    imageUrl: String,
    onScaleChanged: (Float) -> Unit,
    onDismissProgress: (Float) -> Unit,
    onPullDismiss: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    var scale by remember(item.id) { mutableFloatStateOf(1f) }
    var offset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var dragY by remember(item.id) { mutableFloatStateOf(0f) }

    LaunchedEffect(scale) { onScaleChanged(scale) }
    LaunchedEffect(dragY) {
        val progress = if (scale <= 1.02f && dragY > 0f) (dragY / 480f).coerceIn(0f, 1f) else 0f
        onDismissProgress(progress)
    }

    val pullScale = if (scale <= 1.02f && dragY > 0f) {
        (1f - (dragY / 480f).coerceIn(0f, 1f) * 0.35f)
    } else {
        1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = {
                        if (scale > 1.2f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    },
                    onLongPress = { onLongPress() },
                )
            }
            .pointerInput(item.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pullingDown = false
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pressedCount >= 2 || scale > 1.02f) {
                            val newScale = (scale * zoomChange).coerceIn(1f, 4f)
                            val newOffset = if (newScale <= 1.02f) {
                                Offset.Zero
                            } else {
                                Offset(
                                    x = (offset.x + panChange.x).coerceIn(-900f, 900f),
                                    y = (offset.y + panChange.y).coerceIn(-1200f, 1200f),
                                )
                            }
                            scale = newScale
                            offset = newOffset
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (pressedCount == 1) {
                            val isVerticalDown = panChange.y > 0f && abs(panChange.y) > abs(panChange.x) * 1.15f
                            if (pullingDown || isVerticalDown) {
                                pullingDown = true
                                dragY = (dragY + panChange.y).coerceAtLeast(0f)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (pullingDown) {
                        if (dragY > 220f) {
                            onPullDismiss()
                        } else {
                            dragY = 0f
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val effectiveScale = scale * pullScale
                    scaleX = effectiveScale
                    scaleY = effectiveScale
                    translationX = offset.x
                    translationY = offset.y + dragY
                },
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun LivePhotoGalleryPage(
    item: WeiboMediaItem,
    imageQualityTier: Int,
    isCurrentPage: Boolean,
    okHttpClient: OkHttpClient,
    onScaleChanged: (Float) -> Unit,
    onDismissProgress: (Float) -> Unit,
    onPullDismiss: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val context = LocalContext.current
    var isPlayingLive by remember(item.id) { mutableStateOf(false) }
    var isMuted by remember(item.id) { mutableStateOf(false) }

    val exoPlayer = remember(item.id, item.videoUrl) {
        if (!item.videoUrl.isNullOrBlank()) {
            val dsFactory = OkHttpDataSource.Factory(okHttpClient)
            ExoPlayer.Builder(context)
                .setMediaSourceFactory(DefaultMediaSourceFactory(dsFactory))
                .build()
                .apply {
                    setMediaItem(MediaItem.fromUri(item.videoUrl!!))
                    prepare()
                    addListener(
                        object : Player.Listener {
                            override fun onPlaybackStateChanged(playbackState: Int) {
                                if (playbackState == Player.STATE_ENDED) {
                                    isPlayingLive = false
                                    seekTo(0)
                                    playWhenReady = false
                                }
                            }
                        },
                    )
                }
        } else {
            null
        }
    }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && isPlayingLive) {
            isPlayingLive = false
            exoPlayer?.pause()
            exoPlayer?.seekTo(0)
        }
    }

    LaunchedEffect(isMuted, exoPlayer) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer?.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ZoomableImagePage(
            item = item,
            imageUrl = item.imageUrlForTier(imageQualityTier),
            onScaleChanged = onScaleChanged,
            onDismissProgress = onDismissProgress,
            onPullDismiss = onPullDismiss,
            onTap = onTap,
            onLongPress = onLongPress,
        )

        if (isPlayingLive && exoPlayer != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        player = exoPlayer
                    }
                },
                update = { view -> view.player = exoPlayer },
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                isPlayingLive = false
                                exoPlayer.pause()
                                exoPlayer.seekTo(0)
                            },
                            onLongPress = { onLongPress() },
                        )
                    },
            )
        }

        if (!item.videoUrl.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isPlayingLive) FolioDesign.tokens.accent else Color(0xA6131317))
                        .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        .clickable {
                            val player = exoPlayer ?: return@clickable
                            if (isPlayingLive) {
                                isPlayingLive = false
                                player.pause()
                                player.seekTo(0)
                            } else {
                                player.seekTo(0)
                                player.volume = if (isMuted) 0f else 1f
                                player.playWhenReady = true
                                isPlayingLive = true
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MotionPhotosOn,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (isPlayingLive) "实况播放中 · 点按停止" else "LIVE · 点按播放实况",
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                GalleryCapsuleIconButton(
                    icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "取消静音" else "静音",
                    onClick = { isMuted = !isMuted },
                )
            }
        }
    }
}

@Composable
private fun VideoPosterPage(
    item: WeiboMediaItem,
    onPlayClick: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(item.id) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = item.largeUrl.ifBlank { item.thumbnailUrl },
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xA6131317))
                .border(0.75.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                .clickable(onClick = onPlayClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayCircleFilled,
                contentDescription = "播放视频",
                tint = Color.White,
                modifier = Modifier.size(44.dp),
            )
        }
    }
}

@Composable
private fun GalleryCapsuleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0xA6131317))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}

private suspend fun saveMediaItem(
    context: Context,
    okHttpClient: OkHttpClient,
    item: WeiboMediaItem,
    forceStaticImage: Boolean = false,
): Result<String> {
    return when {
        item.type == WeiboMediaType.VIDEO && !item.videoUrl.isNullOrBlank() ->
            MediaStoreSaver.saveVideoToGallery(context, okHttpClient, item.videoUrl!!)
        item.type == WeiboMediaType.LIVE_PHOTO && !forceStaticImage && !item.videoUrl.isNullOrBlank() ->
            MediaStoreSaver.saveVideoToGallery(context, okHttpClient, item.videoUrl!!, "Folio_Live")
        else -> MediaStoreSaver.saveOriginalImageToGallery(
            context = context,
            okHttpClient = okHttpClient,
            item = item,
        )
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Folio", text))
}
