package com.omnigallery.app.ui

import android.app.Activity
import android.app.WallpaperManager
import android.graphics.BitmapFactory
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.omnigallery.app.data.MediaItem
import com.omnigallery.app.data.formatBytes
import com.omnigallery.app.data.formatDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    vm: GalleryViewModel,
    items: List<MediaItem>,
    startIndex: Int,
    onClose: () -> Unit,
    onEditPhoto: (MediaItem) -> Unit,
    onEditVideo: (MediaItem) -> Unit,
    onChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = startIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    val current = items.getOrNull(pagerState.currentPage) ?: run { onClose(); return }
    var showDetails by remember { mutableStateOf(false) }
    var showTags by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    val states by vm.states.collectAsState()
    val index by vm.index.collectAsState()
    val manualTags by vm.manualTags.collectAsState()
    val state = states.firstOrNull { it.uri == current.uri.toString() }
    val indexEntry = index.firstOrNull { it.uri == current.uri.toString() }
    val myTags = manualTags.filter { it.uri == current.uri.toString() }.map { it.tag }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            onChanged()
            onClose()
        }
    }

    fun deleteCurrent() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val pending = MediaStore.createTrashRequest(
                context.contentResolver, listOf(current.uri), true
            )
            deleteLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        } else {
            runCatching { context.contentResolver.delete(current.uri, null, null) }
            onChanged()
            onClose()
        }
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black.copy(alpha = 0.6f),
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                ),
                title = {
                    Column {
                        Text(current.name, maxLines = 1, fontSize = 16.sp)
                        Text(
                            SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault())
                                .format(Date(current.dateTakenMs)),
                            fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { showDetails = true }) { Icon(Icons.Filled.Info, "Details") }
                },
            )
        },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = { shareItem(context, current) }) {
                    Icon(Icons.Filled.Share, "Share", tint = Color.White)
                }
                IconButton(onClick = { vm.toggleFavourite(current) }) {
                    Icon(
                        if (state?.favourite == true) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        "Favourite",
                        tint = if (state?.favourite == true) Color(0xFFFF5A76) else Color.White,
                    )
                }
                IconButton(onClick = {
                    if (current.isVideo) onEditVideo(current) else onEditPhoto(current)
                }) { Icon(Icons.Filled.Edit, "Edit", tint = Color.White) }
                IconButton(onClick = { showTags = true }) {
                    Icon(Icons.Filled.LocalOffer, "Tags", tint = Color.White)
                }
                IconButton(onClick = {
                    val locked = state?.locked == true
                    vm.setLocked(current, !locked)
                    message = if (locked) "Unlocked" else "Locked and hidden"
                    if (!locked) onClose()
                }) {
                    Icon(
                        if (state?.locked == true) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        "Lock", tint = Color.White,
                    )
                }
                IconButton(onClick = { deleteCurrent() }) {
                    Icon(Icons.Filled.Delete, "Delete", tint = Color.White)
                }
            }
        },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                VideoPlayer(uri = item.uri, active = page == pagerState.currentPage)
            } else {
                ZoomableImage(item)
            }
        }
    }

    if (showDetails) {
        DetailsSheet(item = current, labels = indexEntry?.labels, faceCount = indexEntry?.faceCount ?: 0) {
            showDetails = false
        }
    }
    if (showTags) {
        TagsDialog(
            tags = myTags,
            autoLabels = indexEntry?.labels?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
            onAdd = { vm.addTag(current, it) },
            onRemove = { vm.removeTag(current, it) },
            onDismiss = { showTags = false },
        )
    }
    message?.let { msg ->
        LaunchedEffect(msg) {
            kotlinx.coroutines.delay(1800)
            message = null
        }
        Box(Modifier.fillMaxSize().padding(bottom = 96.dp), Alignment.BottomCenter) {
            Text(
                msg, color = Color.White,
                modifier = Modifier.background(Color.DarkGray, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }

    // Wallpaper action lives in details; keep a scope reference for future use.
    LaunchedEffect(current.uri) { }
    DisposableEffect(Unit) { onDispose { scope.launch { } } }
}

@Composable
fun ZoomableImage(item: MediaItem) {
    var scale by remember(item.uri) { mutableFloatStateOf(1f) }
    var offset by remember(item.uri) { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(item.uri) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 6f)
                    offset = if (scale > 1f) offset + pan else Offset.Zero
                }
            }
            .pointerInput(item.uri) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer(
                scaleX = scale, scaleY = scale,
                translationX = offset.x, translationY = offset.y,
            ),
        )
    }
}

@Composable
fun VideoPlayer(uri: android.net.Uri, active: Boolean) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(uri))
            prepare()
        }
    }
    LaunchedEffect(active) {
        if (active) player.play() else player.pause()
    }
    DisposableEffect(uri) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                useController = true
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsSheet(item: MediaItem, labels: String?, faceCount: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exifText by remember { mutableStateOf("Loading…") }
    LaunchedEffect(item.uri) {
        exifText = withContext(Dispatchers.IO) {
            if (item.isVideo) "" else runCatching {
                context.contentResolver.openInputStream(item.uri)?.use { input ->
                    val exif = ExifInterface(input)
                    val parts = mutableListOf<String>()
                    exif.getAttribute(ExifInterface.TAG_MAKE)?.let { make ->
                        val model = exif.getAttribute(ExifInterface.TAG_MODEL) ?: ""
                        parts += "Camera: $make $model".trim()
                    }
                    exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { parts += "Aperture: f/$it" }
                    exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { parts += "Exposure: $it s" }
                    exif.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)?.let { parts += "ISO: $it" }
                    exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { parts += "Focal length: $it mm" }
                    exif.latLong?.let { parts += "Location: %.5f, %.5f".format(it[0], it[1]) }
                    parts.joinToString("\n")
                } ?: ""
            }.getOrDefault("")
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.padding(20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(item.name, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Date: " + SimpleDateFormat("d MMM yyyy, h:mm a", Locale.getDefault()).format(Date(item.dateTakenMs)))
            Text("Size: ${formatBytes(item.sizeBytes)}")
            if (item.width > 0) Text("Dimensions: ${item.width} × ${item.height}")
            if (item.isVideo) Text("Duration: ${formatDuration(item.durationMs)}")
            Text("Album: ${item.bucketName}")
            Text("Path: ${item.relativePath}")
            Text("Type: ${item.mimeType}")
            if (faceCount > 0) Text("Faces detected: $faceCount")
            if (!labels.isNullOrBlank()) Text("AI tags: ${labels.replace(",", ", ")}")
            if (exifText.isNotBlank()) Text(exifText)
            Spacer(Modifier.height(12.dp))
            if (!item.isVideo) {
                OutlinedButton(onClick = {
                    scope.launch(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openInputStream(item.uri)?.use { input ->
                                val bitmap = BitmapFactory.decodeStream(input)
                                WallpaperManager.getInstance(context).setBitmap(bitmap)
                            }
                        }
                    }
                    onDismiss()
                }) {
                    Icon(Icons.Filled.Wallpaper, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Set as wallpaper")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun TagsDialog(
    tags: List<String>,
    autoLabels: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newTag by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tags") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (autoLabels.isNotEmpty()) {
                    Text("AI tags", fontWeight = FontWeight.Bold)
                    Text(autoLabels.joinToString(", "))
                }
                Text("My tags", fontWeight = FontWeight.Bold)
                if (tags.isEmpty()) Text("None yet")
                tags.forEach { tag ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tag, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onRemove(tag) }) { Icon(Icons.Filled.Close, "Remove tag") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newTag,
                        onValueChange = { newTag = it },
                        label = { Text("Add tag") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onAdd(newTag); newTag = "" }, enabled = newTag.isNotBlank()) {
                        Text("Add")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
