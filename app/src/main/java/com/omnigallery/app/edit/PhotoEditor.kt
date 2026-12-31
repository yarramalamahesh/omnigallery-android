package com.omnigallery.app.edit

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.provider.MediaStore
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.omnigallery.app.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class FilterPreset(val name: String, val brightness: Float, val contrast: Float, val saturation: Float, val warmth: Float)

private val Presets = listOf(
    FilterPreset("Original", 0f, 1f, 1f, 0f),
    FilterPreset("Vivid", 5f, 1.15f, 1.5f, 0f),
    FilterPreset("Warm", 5f, 1.05f, 1.2f, 25f),
    FilterPreset("Cool", 0f, 1.05f, 1.1f, -25f),
    FilterPreset("Mono", 0f, 1.1f, 0f, 0f),
    FilterPreset("Fade", 18f, 0.85f, 0.7f, 8f),
    FilterPreset("Noir", -5f, 1.35f, 0f, 0f),
)

private enum class Tool { Adjust, Filters, Crop, Draw }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorScreen(item: MediaItem, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf<Bitmap?>(null) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var warmth by remember { mutableFloatStateOf(0f) }
    var rotation by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var cropRatio by remember { mutableStateOf<Float?>(null) } // width/height
    var tool by remember { mutableStateOf(Tool.Adjust) }
    var saving by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(item.uri) {
        original = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(item.uri)?.use { input ->
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    val bytes = input.readBytes()
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (bounds.outWidth / sample > 2048 || bounds.outHeight / sample > 2048) sample *= 2
                    BitmapFactory.decodeByteArray(
                        bytes, 0, bytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sample }
                    )
                }
            }.getOrNull()
        }
    }

    val preview = remember(original, brightness, contrast, saturation, warmth, rotation, flipH, cropRatio) {
        original?.let {
            applyEdits(it, brightness, contrast, saturation, warmth, rotation, flipH, cropRatio, emptyList(), IntSize.Zero)
        }
    }

    fun save() {
        val src = original ?: return
        saving = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val edited = applyEdits(
                        src, brightness, contrast, saturation, warmth, rotation, flipH, cropRatio,
                        strokes.toList(), canvasSize,
                    )
                    val name = "OmniGallery_${System.currentTimeMillis()}.jpg"
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, name)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OmniGallery")
                    }
                    val uri = context.contentResolver.insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                    ) ?: error("insert failed")
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        edited.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    true
                }.getOrDefault(false)
            }
            saving = false
            if (ok) onClose() else message = "Could not save"
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black, titleContentColor = Color.White,
                    navigationIconContentColor = Color.White, actionIconContentColor = Color.White,
                ),
                title = { Text("Edit photo") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close") } },
                actions = {
                    if (saving) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    else TextButton(onClick = { save() }) { Text("Save copy", color = Color.White) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                if (preview == null) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Box(
                        Modifier.fillMaxSize().onSizeChanged { canvasSize = it }
                            .then(
                                if (tool == Tool.Draw) Modifier.pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { currentStroke = listOf(it) },
                                        onDrag = { change, _ -> currentStroke = currentStroke + change.position },
                                        onDragEnd = {
                                            if (currentStroke.size > 1) strokes.add(currentStroke)
                                            currentStroke = emptyList()
                                        },
                                    )
                                } else Modifier
                            )
                    ) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = "Edited photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                        ComposeCanvas(Modifier.fillMaxSize()) {
                            (strokes + listOf(currentStroke)).forEach { stroke ->
                                if (stroke.size > 1) {
                                    val path = Path().apply {
                                        moveTo(stroke.first().x, stroke.first().y)
                                        stroke.drop(1).forEach { lineTo(it.x, it.y) }
                                    }
                                    drawPath(path, Color.Red, style = Stroke(width = 8f))
                                }
                            }
                        }
                    }
                }
            }

            message?.let {
                Text(it, color = Color.White, modifier = Modifier.padding(horizontal = 16.dp))
            }

            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(12.dp)) {
                    when (tool) {
                        Tool.Adjust -> {
                            AdjustSlider("Brightness", brightness, -100f..100f) { brightness = it }
                            AdjustSlider("Contrast", contrast, 0.5f..1.8f) { contrast = it }
                            AdjustSlider("Saturation", saturation, 0f..2.5f) { saturation = it }
                            AdjustSlider("Warmth", warmth, -60f..60f) { warmth = it }
                        }
                        Tool.Filters -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(Presets) { preset ->
                                    AssistChip(
                                        onClick = {
                                            brightness = preset.brightness
                                            contrast = preset.contrast
                                            saturation = preset.saturation
                                            warmth = preset.warmth
                                        },
                                        label = { Text(preset.name) },
                                    )
                                }
                            }
                        }
                        Tool.Crop -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { AssistChip(onClick = { cropRatio = null }, label = { Text("Original") }) }
                                item { AssistChip(onClick = { cropRatio = 1f }, label = { Text("1:1") }) }
                                item { AssistChip(onClick = { cropRatio = 4f / 5f }, label = { Text("4:5") }) }
                                item { AssistChip(onClick = { cropRatio = 9f / 16f }, label = { Text("9:16") }) }
                                item { AssistChip(onClick = { cropRatio = 16f / 9f }, label = { Text("16:9") }) }
                                item {
                                    AssistChip(
                                        onClick = { rotation = (rotation + 90) % 360 },
                                        label = { Text("Rotate") },
                                        leadingIcon = { Icon(Icons.Filled.RotateRight, null) },
                                    )
                                }
                                item {
                                    AssistChip(
                                        onClick = { flipH = !flipH },
                                        label = { Text("Flip") },
                                        leadingIcon = { Icon(Icons.Filled.Flip, null) },
                                    )
                                }
                            }
                        }
                        Tool.Draw -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Draw on the photo", modifier = Modifier.weight(1f))
                                TextButton(onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }) {
                                    Text("Undo")
                                }
                                TextButton(onClick = { strokes.clear() }) { Text("Clear") }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Tool.entries.forEach { t ->
                            val icon = when (t) {
                                Tool.Adjust -> Icons.Filled.Tune
                                Tool.Filters -> Icons.Filled.AutoAwesome
                                Tool.Crop -> Icons.Filled.Crop
                                Tool.Draw -> Icons.Filled.Draw
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                IconButton(onClick = { tool = t }) {
                                    Icon(
                                        icon, t.name,
                                        tint = if (tool == t) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(t.name, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdjustSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.width(96.dp))
        Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.weight(1f))
    }
}

private fun applyEdits(
    src: Bitmap,
    brightness: Float,
    contrast: Float,
    saturation: Float,
    warmth: Float,
    rotation: Int,
    flipH: Boolean,
    cropRatio: Float?,
    strokes: List<List<Offset>>,
    canvasSize: IntSize,
): Bitmap {
    var bitmap = src

    if (rotation != 0 || flipH) {
        val matrix = Matrix()
        if (flipH) matrix.postScale(-1f, 1f)
        if (rotation != 0) matrix.postRotate(rotation.toFloat())
        bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    if (cropRatio != null) {
        val currentRatio = bitmap.width.toFloat() / bitmap.height
        bitmap = if (currentRatio > cropRatio) {
            val w = (bitmap.height * cropRatio).toInt().coerceAtLeast(1)
            Bitmap.createBitmap(bitmap, (bitmap.width - w) / 2, 0, w, bitmap.height)
        } else {
            val h = (bitmap.width / cropRatio).toInt().coerceAtLeast(1)
            Bitmap.createBitmap(bitmap, 0, (bitmap.height - h) / 2, bitmap.width, h)
        }
    }

    val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
    val translate = brightness + (1f - contrast) * 127.5f
    val contrastMatrix = ColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate + warmth,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate - warmth,
            0f, 0f, 0f, 1f, 0f,
        )
    )
    contrastMatrix.postConcat(satMatrix)
    paint.colorFilter = ColorMatrixColorFilter(contrastMatrix)
    canvas.drawBitmap(bitmap, 0f, 0f, paint)

    if (strokes.isNotEmpty() && canvasSize.width > 0 && canvasSize.height > 0) {
        // Map screen-space strokes (Fit content scale) into bitmap space.
        val scale = minOf(
            canvasSize.width.toFloat() / out.width,
            canvasSize.height.toFloat() / out.height,
        )
        val drawnW = out.width * scale
        val drawnH = out.height * scale
        val offsetX = (canvasSize.width - drawnW) / 2f
        val offsetY = (canvasSize.height - drawnH) / 2f
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 8f / scale
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        strokes.forEach { stroke ->
            if (stroke.size > 1) {
                val path = android.graphics.Path()
                stroke.forEachIndexed { i, p ->
                    val x = (p.x - offsetX) / scale
                    val y = (p.y - offsetY) / scale
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                canvas.drawPath(path, strokePaint)
            }
        }
    }
    return out
}
