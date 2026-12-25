package com.example.ui.studio

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.SumerGlassSpinner
import com.example.ui.theme.SumerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

private data class DrawStroke(
    val color: Color,
    val widthPx: Float,
    val points: List<Offset>, // normalized 0..1 relative to canvas
)

private data class ImageEditSnapshot(
    val filter: StudioFilter = StudioFilter.ORIGINAL,
    val aspect: AspectPreset = AspectPreset.FREE,
    val rotationDeg: Int = 0,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val overlayText: String = "",
    val overlayEmoji: String = "",
    val textColor: Color = Color.White,
    val strokesCount: Int = 0,
)

private enum class EditorTool { FILTERS, ADJUST, CROP, TEXT, STICKER, DRAW }

@Composable
fun ImageEditorScreen(
    sourceUri: Uri,
    initialAspect: AspectPreset = AspectPreset.FREE,
    onBack: () -> Unit,
    onSaved: (editedUri: Uri, aspectRatio: Float, overlayJson: String?) -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val glass = SumerTheme.glass
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var loadingBitmap by remember(sourceUri) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }

    var activeTool by remember { mutableStateOf(EditorTool.FILTERS) }
    var filter by remember { mutableStateOf(StudioFilter.ORIGINAL) }
    var aspect by remember { mutableStateOf(initialAspect) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var overlayText by remember { mutableStateOf("") }
    var overlayEmoji by remember { mutableStateOf("") }
    var textColor by remember { mutableStateOf(Color.White) }
    var brushColor by remember { mutableStateOf(Color(0xFF0A84FF)) }

    val strokes = remember { mutableStateListOf<DrawStroke>() }
    val activeStrokePoints = remember { mutableStateListOf<Offset>() }
    val undoStack = remember { mutableStateListOf<ImageEditSnapshot>() }
    val redoStack = remember { mutableStateListOf<ImageEditSnapshot>() }

    fun pushUndo() {
        undoStack.add(
            ImageEditSnapshot(
                filter = filter,
                aspect = aspect,
                rotationDeg = rotationDeg,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation,
                overlayText = overlayText,
                overlayEmoji = overlayEmoji,
                textColor = textColor,
                strokesCount = strokes.size,
            )
        )
        if (undoStack.size > 25) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun resetAll() {
        pushUndo()
        filter = StudioFilter.ORIGINAL
        aspect = initialAspect
        rotationDeg = 0
        brightness = 0f
        contrast = 1f
        saturation = 1f
        zoom = 1f
        panOffset = Offset.Zero
        overlayText = ""
        overlayEmoji = ""
        strokes.clear()
    }

    LaunchedEffect(sourceUri) {
        loadingBitmap = true
        sourceBitmap = withContext(Dispatchers.IO) { decodeSampledBitmap(context, sourceUri, 1600) }
        loadingBitmap = false
    }

    val colorMatrix = remember(filter, brightness, contrast, saturation) {
        MediaStudioUtils.buildColorMatrix(filter, brightness, contrast, saturation)
    }

    val composeColorFilter = remember(colorMatrix) {
        ColorFilter.colorMatrix(androidx.compose.ui.graphics.ColorMatrix(colorMatrix.array))
    }

    val quickStickers = remember { listOf("✨", "🔥", "❤️", "😂", "👏", "🌟", "💫", "📍", "🎵", "📸", "👑", "💯") }
    val paletteColors = remember {
        listOf(Color.White, Color.Black, Color(0xFF0A84FF), Color(0xFFFF375F), Color(0xFFFFD60A), Color(0xFF30D158), Color(0xFF64D2FF), Color(0xFFBF5AF2))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(com.example.ui.theme.ObsidianBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = Color.White)
                }
                Text(
                    text = stringResource(R.string.studio_edit_photo),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        if (undoStack.isNotEmpty()) {
                            val current = ImageEditSnapshot(filter, aspect, rotationDeg, brightness, contrast, saturation, overlayText, overlayEmoji, textColor, strokes.size)
                            redoStack.add(current)
                            val prev = undoStack.removeAt(undoStack.lastIndex)
                            filter = prev.filter
                            aspect = prev.aspect
                            rotationDeg = prev.rotationDeg
                            brightness = prev.brightness
                            contrast = prev.contrast
                            saturation = prev.saturation
                            overlayText = prev.overlayText
                            overlayEmoji = prev.overlayEmoji
                            textColor = prev.textColor
                            while (strokes.size > prev.strokesCount) strokes.removeAt(strokes.lastIndex)
                        }
                    },
                    enabled = undoStack.isNotEmpty(),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo", tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(0.35f))
                }
                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            val next = redoStack.removeAt(redoStack.lastIndex)
                            undoStack.add(ImageEditSnapshot(filter, aspect, rotationDeg, brightness, contrast, saturation, overlayText, overlayEmoji, textColor, strokes.size))
                            filter = next.filter
                            aspect = next.aspect
                            rotationDeg = next.rotationDeg
                            brightness = next.brightness
                            contrast = next.contrast
                            saturation = next.saturation
                            overlayText = next.overlayText
                            overlayEmoji = next.overlayEmoji
                            textColor = next.textColor
                        }
                    },
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, contentDescription = "Redo", tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(0.35f))
                }
                IconButton(onClick = ::resetAll, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset", tint = Color.White)
                }
            }

            // Canvas preview area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = sourceBitmap
                if (loadingBitmap || bmp == null) {
                    SumerGlassSpinner(size = 36.dp)
                } else {
                    val bmpRatio = if (rotationDeg % 180 == 0) {
                        bmp.width.toFloat() / max(1, bmp.height).toFloat()
                    } else {
                        bmp.height.toFloat() / max(1, bmp.width).toFloat()
                    }
                    val targetRatio = if (aspect.ratio > 0f) aspect.ratio else bmpRatio.coerceIn(0.55f, 1.9f)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(targetRatio)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black)
                            .border(0.8.dp, Color.White.copy(0.20f), RoundedCornerShape(20.dp))
                            .pointerInput(activeTool) {
                                if (activeTool == EditorTool.DRAW) {
                                    detectDragGestures(
                                        onDragStart = { start ->
                                            pushUndo()
                                            activeStrokePoints.clear()
                                            activeStrokePoints.add(Offset(start.x / size.width, start.y / size.height))
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            activeStrokePoints.add(Offset(change.position.x / size.width, change.position.y / size.height))
                                        },
                                        onDragEnd = {
                                            if (activeStrokePoints.size > 1) {
                                                strokes.add(DrawStroke(brushColor, 8f, activeStrokePoints.toList()))
                                            }
                                            activeStrokePoints.clear()
                                        },
                                        onDragCancel = { activeStrokePoints.clear() },
                                    )
                                } else {
                                    detectTransformGestures { _, pan, z, _ ->
                                        zoom = (zoom * z).coerceIn(1f, 3.5f)
                                        panOffset = if (zoom > 1f) panOffset + pan else Offset.Zero
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Edited photo preview",
                            contentScale = ContentScale.Crop,
                            colorFilter = composeColorFilter,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    rotationZ = rotationDeg.toFloat()
                                    scaleX = zoom
                                    scaleY = zoom
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                },
                        )
                        // Drawing strokes overlay
                        ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                            fun render(pts: List<Offset>, color: Color, width: Float) {
                                if (pts.size < 2) return
                                val path = androidx.compose.ui.graphics.Path()
                                path.moveTo(pts.first().x * size.width, pts.first().y * size.height)
                                for (i in 1 until pts.size) {
                                    path.lineTo(pts[i].x * size.width, pts[i].y * size.height)
                                }
                                drawPath(path, color = color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                            strokes.forEach { render(it.points, it.color, it.widthPx) }
                            if (activeStrokePoints.size > 1) render(activeStrokePoints, brushColor, 8f)
                        }
                        if (overlayEmoji.isNotBlank()) {
                            Text(
                                text = overlayEmoji,
                                fontSize = 52.sp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(18.dp),
                            )
                        }
                        if (overlayText.isNotBlank()) {
                            Text(
                                text = overlayText,
                                color = textColor,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(18.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.Black.copy(alpha = 0.42f))
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            // Tool controls panel
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                shape = RoundedCornerShape(24.dp),
                elevated = true,
                contentPadding = PaddingValues(14.dp),
            ) {
                when (activeTool) {
                    EditorTool.FILTERS -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StudioFilter.entries.forEach { preset ->
                                val selected = preset == filter
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) glass.accent else glass.glassFill)
                                        .border(0.8.dp, if (selected) Color.White.copy(0.45f) else glass.glassBorder, RoundedCornerShape(14.dp))
                                        .clickable {
                                            pushUndo()
                                            filter = preset
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) Color.White else glass.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                    EditorTool.ADJUST -> {
                        EditorSliderRow("Brightness", brightness, -0.8f..0.8f) { brightness = it }
                        EditorSliderRow("Contrast", contrast, 0.5f..1.7f) { contrast = it }
                        EditorSliderRow("Saturation", saturation, 0f..2f) { saturation = it }
                    }
                    EditorTool.CROP -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AspectPreset.entries.forEach { preset ->
                                val selected = aspect == preset
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) glass.accent else glass.glassFill)
                                        .clickable {
                                            pushUndo()
                                            aspect = preset
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) Color.White else glass.textPrimary,
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    pushUndo()
                                    rotationDeg = (rotationDeg + 90) % 360
                                },
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = "Rotate 90 degrees", tint = glass.accent)
                            }
                        }
                    }
                    EditorTool.TEXT -> {
                        GlassTextField(
                            value = overlayText,
                            onValueChange = { overlayText = it.take(80) },
                            label = stringResource(R.string.studio_text_hint),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            paletteColors.forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(if (textColor == c) 2.5.dp else 1.dp, if (textColor == c) glass.accent else Color.White.copy(0.4f), CircleShape)
                                        .clickable { textColor = c },
                                )
                            }
                        }
                    }
                    EditorTool.STICKER -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(glass.glassFill)
                                    .clickable { overlayEmoji = "" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("✕", color = glass.textSecondary, fontSize = 18.sp)
                            }
                            quickStickers.forEach { emoji ->
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (overlayEmoji == emoji) glass.accent.copy(0.28f) else glass.glassFill)
                                        .clickable {
                                            pushUndo()
                                            overlayEmoji = emoji
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(emoji, fontSize = 24.sp)
                                }
                            }
                        }
                    }
                    EditorTool.DRAW -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            paletteColors.forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(if (brushColor == c) 2.5.dp else 1.dp, if (brushColor == c) glass.accent else Color.White.copy(0.4f), CircleShape)
                                        .clickable { brushColor = c },
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.studio_draw_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Tool switcher + Save button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val toolItems = listOf(
                        Triple(EditorTool.FILTERS, Icons.Rounded.AutoAwesome, "Filters"),
                        Triple(EditorTool.ADJUST, Icons.Rounded.Tune, "Adjust"),
                        Triple(EditorTool.CROP, Icons.Rounded.Crop, "Crop"),
                        Triple(EditorTool.TEXT, Icons.Rounded.TextFields, "Text"),
                        Triple(EditorTool.STICKER, Icons.Rounded.EmojiEmotions, "Sticker"),
                        Triple(EditorTool.DRAW, Icons.Rounded.Brush, "Draw"),
                    )
                    toolItems.forEach { (tool, icon, label) ->
                        val active = activeTool == tool
                        IconButton(
                            onClick = { activeTool = tool },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) glass.accent.copy(alpha = 0.25f) else Color.Transparent),
                        ) {
                            Icon(icon, contentDescription = label, tint = if (active) glass.accent else Color.White.copy(0.75f))
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                GlassPrimaryButton(
                    text = stringResource(R.string.action_save),
                    loading = saving,
                    icon = Icons.Rounded.Check,
                    testTag = "studio_save_image_button",
                    onClick = {
                        val bmp = sourceBitmap ?: return@GlassPrimaryButton
                        saving = true
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                exportEditedBitmap(
                                    context = context,
                                    source = bmp,
                                    rotationDeg = rotationDeg,
                                    aspect = aspect,
                                    colorMatrix = colorMatrix,
                                    overlayText = overlayText,
                                    textColor = textColor.toArgb(),
                                    overlayEmoji = overlayEmoji,
                                    strokes = strokes.toList(),
                                )
                            }
                            saving = false
                            if (saved != null) {
                                val overlayJson = MediaStudioUtils.buildOverlayJson(overlayText, overlayEmoji, false, 0L, 0L)
                                onSaved(saved.first, saved.second, overlayJson)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun EditorSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val glass = SumerTheme.glass
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = glass.textSecondary,
            modifier = Modifier.width(78.dp),
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = glass.accent,
                activeTrackColor = glass.accent,
                inactiveTrackColor = glass.hairline,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

private fun decodeSampledBitmap(context: android.content.Context, uri: Uri, maxDim: Int): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (opts.outWidth / sample > maxDim || opts.outHeight / sample > maxDim) sample *= 2
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
}.getOrNull()

private fun exportEditedBitmap(
    context: android.content.Context,
    source: Bitmap,
    rotationDeg: Int,
    aspect: AspectPreset,
    colorMatrix: android.graphics.ColorMatrix,
    overlayText: String,
    textColor: Int,
    overlayEmoji: String,
    strokes: List<DrawStroke>,
): Pair<Uri, Float>? = runCatching {
    val matrix = Matrix().apply { postRotate(rotationDeg.toFloat()) }
    val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)

    val srcRatio = rotated.width.toFloat() / max(1, rotated.height).toFloat()
    val targetRatio = if (aspect.ratio > 0f) aspect.ratio else srcRatio
    val cropW: Int
    val cropH: Int
    if (srcRatio > targetRatio) {
        cropH = rotated.height
        cropW = (cropH * targetRatio).toInt().coerceIn(1, rotated.width)
    } else {
        cropW = rotated.width
        cropH = (cropW / targetRatio).toInt().coerceIn(1, rotated.height)
    }
    val offsetX = (rotated.width - cropW) / 2
    val offsetY = (rotated.height - cropH) / 2
    val cropped = Bitmap.createBitmap(rotated, offsetX, offsetY, cropW, cropH)

    val out = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(colorMatrix)
    }
    canvas.drawBitmap(cropped, 0f, 0f, imgPaint)

    // Draw freehand strokes
    strokes.forEach { s ->
        if (s.points.size < 2) return@forEach
        val path = Path()
        path.moveTo(s.points.first().x * out.width, s.points.first().y * out.height)
        for (i in 1 until s.points.size) {
            path.lineTo(s.points[i].x * out.width, s.points[i].y * out.height)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = s.color.toArgb()
            style = Paint.Style.STROKE
            strokeWidth = (s.widthPx / 320f) * min(out.width, out.height)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(path, paint)
    }

    // Draw emoji sticker
    if (overlayEmoji.isNotBlank()) {
        val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = min(out.width, out.height) * 0.14f
        }
        canvas.drawText(overlayEmoji, out.width * 0.78f, out.height * 0.18f, emojiPaint)
    }

    // Draw caption overlay
    if (overlayText.isNotBlank()) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
            textSize = min(out.width, out.height) * 0.06f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            setShadowLayer(8f, 0f, 3f, android.graphics.Color.argb(180, 0, 0, 0))
        }
        canvas.drawText(overlayText, out.width / 2f, out.height * 0.90f, textPaint)
    }

    val file = File(context.cacheDir, "sg_studio_${System.currentTimeMillis()}.jpg")
    FileOutputStream(file).use { stream -> out.compress(Bitmap.CompressFormat.JPEG, 88, stream) }
    val uri = Uri.fromFile(file)
    uri to (out.width.toFloat() / max(1, out.height).toFloat())
}.getOrNull()
