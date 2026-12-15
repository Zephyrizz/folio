package com.folio.feature.composer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.media.ExifInterface
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

private enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("自由/原比例", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    SIXTEEN_NINE("16:9", 16f / 9f),
}

private enum class EditorToolMode(val label: String) {
    TRANSFORM("裁切旋转"),
    DOODLE("涂鸦画笔"),
    WATERMARK("文字水印"),
}

private data class DoodleStroke(
    val color: Color,
    val widthFactor: Float,
    val normalizedPoints: List<Offset>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerImageEditorScreen(
    item: ComposerMediaItem,
    onSave: (ComposerMediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(item.localPath) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(item.localPath) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    var rotationSteps by remember { mutableIntStateOf(0) }
    var flipHorizontal by remember { mutableStateOf(false) }
    var cropPreset by remember { mutableStateOf(CropAspectPreset.FREE) }
    var cropZoom by remember { mutableFloatStateOf(1f) } // 1f = full, 1.5f = center crop
    var activeMode by remember { mutableStateOf(EditorToolMode.TRANSFORM) }

    val doodlePalette = remember {
        listOf(
            Color(0xFFE53935),
            Color(0xFFFB8C00),
            Color(0xFFFDD835),
            Color(0xFF43A047),
            Color(0xFF1E88E5),
            Color.White,
        )
    }
    var selectedColor by remember { mutableStateOf(doodlePalette.first()) }
    var brushWidthFactor by remember { mutableFloatStateOf(0.012f) }
    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    var activeStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    var watermarkText by remember { mutableStateOf("") }
    var watermarkAlpha by remember { mutableFloatStateOf(0.75f) }
    var watermarkCorner by remember { mutableIntStateOf(3) } // 0=TL, 1=TR, 2=BL, 3=BR
    var showWatermarkDialog by remember { mutableStateOf(false) }

    LaunchedEffect(item.localPath) {
        isLoading = true
        sourceBitmap = withContext(Dispatchers.IO) {
            loadOrientedBitmap(item.localPath, maxEdge = 1800)
        }
        isLoading = false
    }

    val previewBitmap = remember(sourceBitmap, rotationSteps, flipHorizontal, cropPreset, cropZoom) {
        val base = sourceBitmap ?: return@remember null
        buildTransformedBitmap(
            source = base,
            rotationDegrees = rotationSteps * 90,
            flipHorizontal = flipHorizontal,
            cropRatio = cropPreset.ratio,
            centerZoom = cropZoom,
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "取消编辑")
                    }
                },
                title = { Text("图片编辑") },
                actions = {
                    Button(
                        enabled = !isLoading && !isSaving && previewBitmap != null,
                        onClick = {
                            val currentPreview = previewBitmap ?: return@Button
                            scope.launch {
                                isSaving = true
                                val newItem = withContext(Dispatchers.IO) {
                                    val baked = bakeFinalBitmap(
                                        transformed = currentPreview,
                                        strokes = strokes.toList(),
                                        watermarkText = watermarkText.trim(),
                                        watermarkAlpha = watermarkAlpha,
                                        watermarkCorner = watermarkCorner,
                                    )
                                    val outFile = ComposerMediaStorage.createEditedOutputFile(context)
                                    outFile.outputStream().use { out ->
                                        baked.compress(Bitmap.CompressFormat.JPEG, 90, out)
                                    }
                                    val w = baked.width
                                    val h = baked.height
                                    if (baked !== currentPreview) baked.recycle()
                                    item.copy(
                                        localPath = outFile.absolutePath,
                                        mimeType = "image/jpeg",
                                        type = ComposerMediaType.IMAGE,
                                        width = w,
                                        height = h,
                                        uploadedPicId = null,
                                    )
                                }
                                isSaving = false
                                onSave(newItem)
                            }
                        },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isSaving) "保存中" else "完成")
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        FilterChip(
                            selected = activeMode == EditorToolMode.TRANSFORM,
                            onClick = { activeMode = EditorToolMode.TRANSFORM },
                            leadingIcon = { Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("裁切旋转") },
                        )
                        FilterChip(
                            selected = activeMode == EditorToolMode.DOODLE,
                            onClick = { activeMode = EditorToolMode.DOODLE },
                            leadingIcon = { Icon(Icons.Rounded.Brush, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("涂鸦") },
                        )
                        FilterChip(
                            selected = activeMode == EditorToolMode.WATERMARK,
                            onClick = { activeMode = EditorToolMode.WATERMARK },
                            leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("水印") },
                        )
                    }

                    when (activeMode) {
                        EditorToolMode.TRANSFORM -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(onClick = { rotationSteps = (rotationSteps + 1) % 4 }) {
                                    Icon(Icons.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("旋转 90°")
                                }
                                TextButton(onClick = { flipHorizontal = !flipHorizontal }) {
                                    Icon(Icons.Rounded.Flip, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("镜像")
                                }
                                CropAspectPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = cropPreset == preset,
                                        onClick = { cropPreset = preset },
                                        label = { Text(preset.label) },
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("裁切缩放", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = cropZoom,
                                    onValueChange = { cropZoom = it },
                                    valueRange = 1f..2f,
                                    modifier = Modifier.weight(1f),
                                )
                                Text("${(cropZoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        EditorToolMode.DOODLE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    doodlePalette.forEach { color ->
                                        val selected = selectedColor == color
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(color)
                                                .border(
                                                    width = if (selected) 2.5.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray,
                                                    shape = CircleShape,
                                                )
                                                .clickable { selectedColor = color },
                                        )
                                    }
                                }
                                Row {
                                    IconButton(
                                        enabled = strokes.isNotEmpty(),
                                        onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "撤销一笔")
                                    }
                                    IconButton(
                                        enabled = strokes.isNotEmpty(),
                                        onClick = { strokes.clear() },
                                    ) {
                                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "清空涂鸦")
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("画笔粗细", style = MaterialTheme.typography.labelMedium)
                                listOf(0.007f to "细", 0.013f to "中", 0.024f to "粗").forEach { (factor, label) ->
                                    FilterChip(
                                        selected = brushWidthFactor == factor,
                                        onClick = { brushWidthFactor = factor },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }

                        EditorToolMode.WATERMARK -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Button(onClick = { showWatermarkDialog = true }) {
                                    Text(if (watermarkText.isBlank()) "添加水印文字" else "修改文字: $watermarkText")
                                }
                                if (watermarkText.isNotBlank()) {
                                    TextButton(onClick = { watermarkText = "" }) {
                                        Text("清除")
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf(0 to "左上", 1 to "右上", 2 to "左下", 3 to "右下").forEach { (idx, label) ->
                                    FilterChip(
                                        selected = watermarkCorner == idx,
                                        onClick = { watermarkCorner = idx },
                                        label = { Text(label) },
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text("透明度", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = watermarkAlpha,
                                    onValueChange = { watermarkAlpha = it },
                                    valueRange = 0.25f..1f,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF121212))
                .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isLoading -> CircularProgressIndicator()
                previewBitmap == null -> Text("图片读取失败", color = Color.White)
                else -> {
                    val bmpAspect = previewBitmap.width.toFloat() / previewBitmap.height.coerceAtLeast(1).toFloat()
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        val maxW = constraints.maxWidth.toFloat()
                        val maxH = constraints.maxHeight.toFloat()
                        val boxAspect = maxW / maxH.coerceAtLeast(1f)
                        val drawW = if (bmpAspect > boxAspect) maxW else maxH * bmpAspect
                        val drawH = if (bmpAspect > boxAspect) maxW / bmpAspect else maxH
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val widthDp = with(density) { drawW.toDp() }
                        val heightDp = with(density) { drawH.toDp() }

                        Box(
                            modifier = Modifier
                                .size(widthDp, heightDp)
                                .pointerInput(activeMode, selectedColor, brushWidthFactor) {
                                    if (activeMode != EditorToolMode.DOODLE) return@pointerInput
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            val nx = (start.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val ny = (start.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            activeStrokePoints = listOf(Offset(nx, ny))
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            activeStrokePoints = activeStrokePoints + Offset(nx, ny)
                                        },
                                        onDragEnd = {
                                            if (activeStrokePoints.isNotEmpty()) {
                                                strokes += DoodleStroke(
                                                    color = selectedColor,
                                                    widthFactor = brushWidthFactor,
                                                    normalizedPoints = activeStrokePoints,
                                                )
                                                activeStrokePoints = emptyList()
                                            }
                                        },
                                        onDragCancel = {
                                            activeStrokePoints = emptyList()
                                        },
                                    )
                                },
                        ) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "编辑预览",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val minDim = min(size.width, size.height)
                                val allStrokes = if (activeStrokePoints.isNotEmpty()) {
                                    strokes + DoodleStroke(selectedColor, brushWidthFactor, activeStrokePoints)
                                } else {
                                    strokes
                                }
                                allStrokes.forEach { stroke ->
                                    val pts = stroke.normalizedPoints
                                    if (pts.size == 1) {
                                        drawCircle(
                                            color = stroke.color,
                                            radius = (stroke.widthFactor * minDim) / 2f,
                                            center = Offset(pts[0].x * size.width, pts[0].y * size.height),
                                        )
                                    } else if (pts.size > 1) {
                                        val composePath = androidx.compose.ui.graphics.Path().apply {
                                            moveTo(pts[0].x * size.width, pts[0].y * size.height)
                                            for (i in 1 until pts.size) {
                                                lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                            }
                                        }
                                        drawPath(
                                            path = composePath,
                                            color = stroke.color,
                                            style = Stroke(
                                                width = stroke.widthFactor * minDim,
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round,
                                            ),
                                        )
                                    }
                                }
                            }
                            if (watermarkText.isNotBlank()) {
                                val alignment = when (watermarkCorner) {
                                    0 -> Alignment.TopStart
                                    1 -> Alignment.TopEnd
                                    2 -> Alignment.BottomStart
                                    else -> Alignment.BottomEnd
                                }
                                Text(
                                    text = watermarkText,
                                    color = Color.White.copy(alpha = watermarkAlpha),
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier
                                        .align(alignment)
                                        .padding(12.dp)
                                        .background(Color.Black.copy(alpha = 0.35f * watermarkAlpha), MaterialTheme.shapes.small)
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWatermarkDialog) {
        var draftWatermark by remember(watermarkText) { mutableStateOf(watermarkText) }
        AlertDialog(
            onDismissRequest = { showWatermarkDialog = false },
            title = { Text("设置图片水印") },
            text = {
                OutlinedTextField(
                    value = draftWatermark,
                    onValueChange = { draftWatermark = it.take(32) },
                    label = { Text("水印文字（如 @你的微博名）") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        watermarkText = draftWatermark
                        showWatermarkDialog = false
                    },
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWatermarkDialog = false }) { Text("取消") }
            },
        )
    }
}

private fun loadOrientedBitmap(path: String, maxEdge: Int): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    var longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / 2 >= maxEdge) {
        longest /= 2
        sample *= 2
    }
    val decoded = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?: return null

    val orientation = runCatching {
        ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        else -> return decoded
    }
    return runCatching {
        val out = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (out !== decoded) decoded.recycle()
        out
    }.getOrDefault(decoded)
}

private fun buildTransformedBitmap(
    source: Bitmap,
    rotationDegrees: Int,
    flipHorizontal: Boolean,
    cropRatio: Float?,
    centerZoom: Float,
): Bitmap {
    val matrix = Matrix().apply {
        if (flipHorizontal) postScale(-1f, 1f)
        if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
    }
    val oriented = if (rotationDegrees == 0 && !flipHorizontal) {
        source
    } else {
        Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    val w = oriented.width
    val h = oriented.height
    var cropW = w.toFloat()
    var cropH = h.toFloat()
    if (cropRatio != null) {
        val currentRatio = cropW / cropH.coerceAtLeast(1f)
        if (currentRatio > cropRatio) {
            cropW = cropH * cropRatio
        } else {
            cropH = cropW / cropRatio
        }
    }
    val zoom = centerZoom.coerceIn(1f, 3f)
    cropW /= zoom
    cropH /= zoom

    val intW = cropW.roundToInt().coerceIn(1, w)
    val intH = cropH.roundToInt().coerceIn(1, h)
    val left = ((w - intW) / 2).coerceIn(0, w - intW)
    val top = ((h - intH) / 2).coerceIn(0, h - intH)

    if (intW == w && intH == h) return oriented
    val cropped = Bitmap.createBitmap(oriented, left, top, intW, intH)
    if (oriented !== source) oriented.recycle()
    return cropped
}

private fun bakeFinalBitmap(
    transformed: Bitmap,
    strokes: List<DoodleStroke>,
    watermarkText: String,
    watermarkAlpha: Float,
    watermarkCorner: Int,
): Bitmap {
    val out = transformed.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    val w = out.width.toFloat()
    val h = out.height.toFloat()
    val minDim = min(w, h)

    strokes.forEach { stroke ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = stroke.color.toArgb()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = stroke.widthFactor * minDim
        }
        val pts = stroke.normalizedPoints
        if (pts.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(pts[0].x * w, pts[0].y * h, paint.strokeWidth / 2f, paint)
        } else if (pts.size > 1) {
            val path = Path().apply {
                moveTo(pts[0].x * w, pts[0].y * h)
                for (i in 1 until pts.size) {
                    lineTo(pts[i].x * w, pts[i].y * h)
                }
            }
            canvas.drawPath(path, paint)
        }
    }

    if (watermarkText.isNotBlank()) {
        val textSize = (minDim * 0.042f).coerceIn(22f, 64f)
        val pad = textSize * 0.8f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb((90 * watermarkAlpha).roundToInt(), 0, 0, 0)
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb((255 * watermarkAlpha).roundToInt(), 255, 255, 255)
            this.textSize = textSize
            isFakeBoldText = true
        }
        val textW = textPaint.measureText(watermarkText)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val boxPadX = textSize * 0.45f
        val boxPadY = textSize * 0.25f

        val boxLeft = when (watermarkCorner) {
            0, 2 -> pad
            else -> (w - pad - textW - boxPadX * 2f).coerceAtLeast(pad)
        }
        val boxTop = when (watermarkCorner) {
            0, 1 -> pad
            else -> (h - pad - textH - boxPadY * 2f).coerceAtLeast(pad)
        }
        canvas.drawRoundRect(
            boxLeft,
            boxTop,
            boxLeft + textW + boxPadX * 2f,
            boxTop + textH + boxPadY * 2f,
            12f,
            12f,
            bgPaint,
        )
        canvas.drawText(
            watermarkText,
            boxLeft + boxPadX,
            boxTop + boxPadY - fm.ascent,
            textPaint,
        )
    }

    return out
}
