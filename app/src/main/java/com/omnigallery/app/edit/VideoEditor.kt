package com.omnigallery.app.edit

import android.content.ContentValues
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import com.omnigallery.app.data.MediaItem
import com.omnigallery.app.data.formatDuration
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(item: MediaItem, onClose: () -> Unit) {
    val context = LocalContext.current
    val durationSec = (item.durationMs / 1000f).coerceAtLeast(1f)
    var range by remember { mutableStateOf(0f..durationSec) }
    var mute by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var exporting by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val player = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(item.uri))
            prepare()
        }
    }
    DisposableEffect(item.uri) { onDispose { player.release() } }

    fun export() {
        exporting = true
        message = null
        val startMs = (range.start * 1000).toLong()
        val endMs = (range.endInclusive * 1000).toLong()
        val clipped = ExoMediaItem.Builder()
            .setUri(item.uri)
            .setClippingConfiguration(
                ExoMediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(startMs)
                    .setEndPositionMs(endMs)
                    .build()
            )
            .build()

        val editedBuilder = EditedMediaItem.Builder(clipped)
            .setRemoveAudio(mute)
        if (speed != 1f) {
            editedBuilder.setFrameRate(30)
        }
        val edited = editedBuilder.build()

        val outFile = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
            "OmniGallery_${System.currentTimeMillis()}.mp4"
        )

        val transformer = Transformer.Builder(context)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, result: ExportResult) {
                    // Publish into MediaStore so it appears in the gallery.
                    runCatching {
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, outFile.name)
                            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/OmniGallery")
                        }
                        val uri = context.contentResolver.insert(
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values
                        )
                        if (uri != null) {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                outFile.inputStream().use { it.copyTo(out) }
                            }
                        }
                        outFile.delete()
                    }
                    exporting = false
                    onClose()
                }

                override fun onError(
                    composition: Composition,
                    result: ExportResult,
                    exception: ExportException,
                ) {
                    exporting = false
                    message = "Export failed: ${exception.message ?: "unknown error"}"
                }
            })
            .build()

        // Speed is applied via composition-level playback speed in newer Media3;
        // v1 exports trim + mute and reports speed as preview-only if unsupported.
        runCatching { transformer.start(edited, outFile.absolutePath) }
            .onFailure {
                exporting = false
                message = "Export failed: ${it.message}"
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
                title = { Text("Edit video") },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Close") } },
                actions = {
                    if (exporting) CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    else TextButton(onClick = { export() }) { Text("Export", color = Color.White) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply { this.player = player; useController = true } },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Trim: ${formatDuration((range.start * 1000).toLong())} – " +
                            "${formatDuration((range.endInclusive * 1000).toLong())} " +
                            "of ${formatDuration(item.durationMs)}"
                    )
                    RangeSlider(
                        value = range,
                        onValueChange = { range = it },
                        valueRange = 0f..durationSec,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Mute audio", modifier = Modifier.weight(1f))
                        Switch(checked = mute, onCheckedChange = { mute = it })
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Preview speed", modifier = Modifier.weight(1f))
                        listOf(0.5f, 1f, 1.5f, 2f).forEach { s ->
                            AssistChip(
                                onClick = {
                                    speed = s
                                    player.setPlaybackSpeed(s)
                                },
                                label = { Text("${s}×") },
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    }
                    Text(
                        "Export saves a trimmed copy to Movies/OmniGallery. Original is untouched.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}
