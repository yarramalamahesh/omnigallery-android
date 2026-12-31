package com.omnigallery.app.ui

import android.app.Activity
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.omnigallery.app.data.MediaItem
import com.omnigallery.app.data.formatBytes
import com.omnigallery.app.data.formatDuration
import com.omnigallery.app.edit.PhotoEditorScreen
import com.omnigallery.app.edit.VideoEditorScreen
import com.omnigallery.app.ml.IndexWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Tab(val label: String) { Photos("Photos"), Albums("Albums"), Search("Search"), Cleanup("Cleanup"), Settings("Settings") }

sealed interface Overlay {
    data class Viewer(val items: List<MediaItem>, val startIndex: Int) : Overlay
    data class PhotoEdit(val item: MediaItem) : Overlay
    data class VideoEdit(val item: MediaItem) : Overlay
    data class Collection(val title: String, val items: List<MediaItem>) : Overlay
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OmniGalleryApp(vm: GalleryViewModel, hasPermission: Boolean, onRequestPermission: () -> Unit) {
    var dark by remember { mutableStateOf(vm.settings.darkTheme) }
    var tab by remember { mutableStateOf(Tab.Photos) }
    var overlay by remember { mutableStateOf<Overlay?>(null) }
    var unlocked by remember { mutableStateOf(!vm.settings.appLockEnabled || !vm.settings.hasPin) }

    OmniGalleryTheme(dark = dark) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                !hasPermission -> PermissionScreen(onRequestPermission)
                !unlocked -> PinScreen(
                    title = "OmniGallery locked",
                    onPin = { pin -> if (vm.settings.checkPin(pin)) { unlocked = true; true } else false }
                )
                overlay is Overlay.Viewer -> {
                    val o = overlay as Overlay.Viewer
                    ViewerScreen(
                        vm = vm,
                        items = o.items,
                        startIndex = o.startIndex,
                        onClose = { overlay = null },
                        onEditPhoto = { overlay = Overlay.PhotoEdit(it) },
                        onEditVideo = { overlay = Overlay.VideoEdit(it) },
                        onChanged = { vm.refresh() },
                    )
                }
                overlay is Overlay.PhotoEdit -> {
                    val o = overlay as Overlay.PhotoEdit
                    PhotoEditorScreen(item = o.item, onClose = { overlay = null; vm.refresh() })
                }
                overlay is Overlay.VideoEdit -> {
                    val o = overlay as Overlay.VideoEdit
                    VideoEditorScreen(item = o.item, onClose = { overlay = null; vm.refresh() })
                }
                overlay is Overlay.Collection -> {
                    val o = overlay as Overlay.Collection
                    CollectionScreen(
                        title = o.title,
                        items = o.items,
                        vm = vm,
                        onBack = { overlay = null },
                        onOpen = { list, idx -> overlay = Overlay.Viewer(list, idx) },
                    )
                }
                else -> Scaffold(
                    topBar = {
                        TopAppBar(
                            title = { Text("OmniGallery", fontWeight = FontWeight.Bold) },
                            actions = {
                                IconButton(onClick = { dark = !dark; vm.settings.darkTheme = dark }) {
                                    Icon(if (dark) Icons.Filled.LightMode else Icons.Filled.DarkMode, "Theme")
                                }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar {
                            val icons = mapOf(
                                Tab.Photos to Icons.Filled.PhotoLibrary,
                                Tab.Albums to Icons.Filled.Folder,
                                Tab.Search to Icons.Filled.Search,
                                Tab.Cleanup to Icons.Filled.CleaningServices,
                                Tab.Settings to Icons.Filled.Settings,
                            )
                            Tab.entries.forEach { t ->
                                NavigationBarItem(
                                    selected = tab == t,
                                    onClick = { tab = t },
                                    icon = { Icon(icons[t]!!, t.label) },
                                    label = { Text(t.label) },
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(Modifier.padding(padding)) {
                        when (tab) {
                            Tab.Photos -> TimelineScreen(vm) { list, idx -> overlay = Overlay.Viewer(list, idx) }
                            Tab.Albums -> AlbumsScreen(vm) { title, list -> overlay = Overlay.Collection(title, list) }
                            Tab.Search -> SearchScreen(vm) { list, idx -> overlay = Overlay.Viewer(list, idx) }
                            Tab.Cleanup -> CleanupScreen(vm) { list, idx -> overlay = Overlay.Viewer(list, idx) }
                            Tab.Settings -> SettingsScreen(vm, dark, { dark = it }) { title, list -> overlay = Overlay.Collection(title, list) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionScreen(onRequest: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("OmniGallery", fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("Your photos stay on this phone. No account, no cloud, no ads.")
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) { Text("Allow photo access") }
    }
}

@Composable
fun PinScreen(title: String, onPin: (String) -> Boolean) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
            label = { Text("PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            isError = error,
        )
        if (error) Text("Wrong PIN", color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(16.dp))
        Button(onClick = { error = !onPin(pin) }, enabled = pin.length >= 4) { Text("Unlock") }
    }
}

@Composable
fun visibleItems(vm: GalleryViewModel): List<MediaItem> {
    val items by vm.items.collectAsState()
    val states by vm.states.collectAsState()
    val locked = states.filter { it.locked }.map { it.uri }.toSet()
    return items.filter { it.uri.toString() !in locked }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(vm: GalleryViewModel, onOpen: (List<MediaItem>, Int) -> Unit) {
    val items = visibleItems(vm)
    val loading by vm.loading.collectAsState()
    var columns by remember { mutableIntStateOf(vm.settings.gridColumns) }

    if (loading && items.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Text("No photos or videos found") }
        return
    }
    val grouped = remember(items) {
        items.groupBy { dayLabel(it.dateTakenMs) }
    }
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = Modifier.fillMaxSize().pointerInput(Unit) {
            detectTransformGestures { _, _, zoom, _ ->
                if (zoom > 1.15f && columns > 2) { columns--; vm.settings.gridColumns = columns }
                if (zoom < 0.85f && columns < 6) { columns++; vm.settings.gridColumns = columns }
            }
        },
        contentPadding = PaddingValues(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        grouped.forEach { (label, dayItems) ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(label, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp, 16.dp, 12.dp, 6.dp))
            }
            items(dayItems, key = { it.uri.toString() }) { item ->
                MediaThumb(item) { onOpen(items, items.indexOf(item)) }
            }
        }
    }
}

@Composable
fun MediaThumb(item: MediaItem, onClick: () -> Unit) {
    Box(
        Modifier.aspectRatio(1f).clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable { onClick() }
    ) {
        AsyncImage(
            model = item.uri,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (item.isVideo) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(formatDuration(item.durationMs), color = Color.White, fontSize = 11.sp)
            }
        }
        if (item.isGif) {
            Text(
                "GIF", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

fun dayLabel(ms: Long): String {
    val now = System.currentTimeMillis()
    val dayMs = 24 * 60 * 60 * 1000L
    val fmt = SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault())
    return when {
        ms > now - dayMs && SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(ms)) ==
            SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(now)) -> "Today"
        ms > now - 2 * dayMs -> "Yesterday"
        else -> fmt.format(Date(ms))
    }
}

@Composable
fun AlbumsScreen(vm: GalleryViewModel, onOpen: (String, List<MediaItem>) -> Unit) {
    val items = visibleItems(vm)
    val states by vm.states.collectAsState()
    val index by vm.index.collectAsState()
    val favourites = items.filter { item ->
        states.any { it.uri == item.uri.toString() && it.favourite }
    }
    val indexByUri = index.associateBy { it.uri }
    val smart = listOf(
        "Favourites" to favourites,
        "Videos" to items.filter { it.isVideo },
        "Screenshots" to items.filter { it.isScreenshot },
        "Downloads" to items.filter { it.isDownload },
        "People" to items.filter { (indexByUri[it.uri.toString()]?.faceCount ?: 0) > 0 },
        "Documents" to items.filter { (indexByUri[it.uri.toString()]?.ocrText?.length ?: 0) > 40 },
        "GIFs" to items.filter { it.isGif },
    ).filter { it.second.isNotEmpty() }
    val albums = remember(items) { vm.albums() }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (smart.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Smart albums", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            items(smart, key = { "smart-" + it.first }) { (title, list) ->
                AlbumCard(title, list.size, list.firstOrNull()) { onOpen(title, list) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text("Albums", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        items(albums, key = { it.bucketId }) { album ->
            val list = items.filter { it.bucketId == album.bucketId }
            AlbumCard(album.name, album.count, album.cover) { onOpen(album.name, list) }
        }
    }
}

@Composable
fun AlbumCard(title: String, count: Int, cover: MediaItem?, onClick: () -> Unit) {
    Column(Modifier.clickable { onClick() }) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
        ) {
            if (cover != null) {
                AsyncImage(cover.uri, title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("$count items", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f), fontSize = 13.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollectionScreen(
    title: String,
    items: List<MediaItem>,
    vm: GalleryViewModel,
    onBack: () -> Unit,
    onOpen: (List<MediaItem>, Int) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Back") } },
            )
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(vm.settings.gridColumns),
            contentPadding = PaddingValues(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            items(items, key = { it.uri.toString() }) { item ->
                MediaThumb(item) { onOpen(items, items.indexOf(item)) }
            }
        }
    }
}

@Composable
fun SearchScreen(vm: GalleryViewModel, onOpen: (List<MediaItem>, Int) -> Unit) {
    val items = visibleItems(vm)
    val index by vm.index.collectAsState()
    val tags by vm.manualTags.collectAsState()
    var query by remember { mutableStateOf("") }
    val indexByUri = index.associateBy { it.uri }
    val tagsByUri = tags.groupBy { it.uri }

    val popularTags = remember(index, tags) {
        val counts = mutableMapOf<String, Int>()
        index.forEach { e -> e.labels.split(",").filter { it.isNotBlank() }.forEach { counts[it] = (counts[it] ?: 0) + 1 } }
        tags.forEach { counts[it.tag] = (counts[it.tag] ?: 0) + 1 }
        counts.entries.sortedByDescending { it.value }.take(24).map { it.key }
    }

    val results = remember(query, items, index, tags) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList() else items.filter { item ->
            val uri = item.uri.toString()
            val e = indexByUri[uri]
            q.split(" ").all { word ->
                item.name.lowercase().contains(word) ||
                    item.bucketName.lowercase().contains(word) ||
                    (e?.labels?.contains(word) == true) ||
                    (e?.ocrText?.contains(word) == true) ||
                    (tagsByUri[uri]?.any { it.tag.contains(word) } == true) ||
                    (word == "video" && item.isVideo) ||
                    (word == "photo" && !item.isVideo) ||
                    (word == "screenshot" && item.isScreenshot) ||
                    (word == "people" && (e?.faceCount ?: 0) > 0) ||
                    SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(item.dateTakenMs))
                        .lowercase().contains(word)
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search tags, text, places, dates…") },
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, "Clear") }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        )
        val indexed = index.size
        if (indexed < items.size && vm.settings.indexingEnabled) {
            LinearProgressIndicator(
                progress = { if (items.isEmpty()) 0f else indexed.toFloat() / items.size },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            )
            Text(
                "Indexing on device: $indexed of ${items.size}",
                fontSize = 12.sp,
                modifier = Modifier.padding(12.dp, 4.dp),
            )
        }
        if (query.isBlank()) {
            if (popularTags.isEmpty()) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    Text("Tags appear here as indexing runs")
                }
            } else {
                Text("Tags", fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp, 8.dp))
                LazyColumn(contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(popularTags.chunked(3)) { row ->
                        Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { tag ->
                                AssistChip(onClick = { query = tag }, label = { Text(tag) })
                            }
                        }
                    }
                }
            }
        } else if (results.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) { Text("No results for \"$query\"") }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(vm.settings.gridColumns),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(results, key = { it.uri.toString() }) { item ->
                    MediaThumb(item) { onOpen(results, results.indexOf(item)) }
                }
            }
        }
    }
}

@Composable
fun CleanupScreen(vm: GalleryViewModel, onOpen: (List<MediaItem>, Int) -> Unit) {
    val context = LocalContext.current
    val items = visibleItems(vm)
    val index by vm.index.collectAsState()
    val indexByUri = index.associateBy { it.uri }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }

    val duplicates = remember(items) {
        items.groupBy { Triple(it.sizeBytes, it.width, it.height) }
            .values.filter { it.size > 1 }.flatten()
    }
    val large = remember(items) { items.sortedByDescending { it.sizeBytes }.take(50).filter { it.sizeBytes > 10_000_000 } }
    val blurry = remember(items, index) {
        items.filter { item ->
            val score = indexByUri[item.uri.toString()]?.blurScore ?: -1.0
            score in 0.0..80.0 && !item.isVideo
        }
    }
    val screenshots = remember(items) { items.filter { it.isScreenshot } }

    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selected = emptySet()
            vm.refresh()
        }
    }

    fun deleteSelected() {
        val uris = items.filter { it.uri.toString() in selected }.map { it.uri }
        if (uris.isEmpty()) return
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val pending = MediaStore.createTrashRequest(context.contentResolver, uris, true)
            deleteLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        } else {
            uris.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
            selected = emptySet()
            vm.refresh()
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${selected.size} selected", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = { selected = emptySet() }) { Text("Clear") }
                Button(onClick = { deleteSelected() }) {
                    Icon(Icons.Filled.Delete, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Move to trash")
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            cleanupSection("Duplicates", duplicates, selected, { selected = it }, onOpen)
            cleanupSection("Large files", large, selected, { selected = it }, onOpen)
            cleanupSection("Possibly blurry", blurry, selected, { selected = it }, onOpen)
            cleanupSection("Screenshots", screenshots, selected, { selected = it }, onOpen)
            item {
                Text(
                    "Nothing is deleted automatically. Review, select, then move to trash.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun androidx.compose.foundation.lazy.LazyListScope.cleanupSection(
    title: String,
    list: List<MediaItem>,
    selected: Set<String>,
    onSelected: (Set<String>) -> Unit,
    onOpen: (List<MediaItem>, Int) -> Unit,
) {
    if (list.isEmpty()) return
    item(key = "head-$title") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text("${list.size} · ${formatBytes(list.sumOf { it.sizeBytes })}", fontSize = 13.sp)
        }
        Text("Long-press to select", fontSize = 12.sp, color = Color.Gray)
    }
    items(list.chunked(4), key = { title + it.first().uri }) { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            row.forEach { item ->
                val uri = item.uri.toString()
                Box(
                    Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .combinedClickable(
                            onClick = {
                                if (selected.isEmpty()) onOpen(list, list.indexOf(item))
                                else onSelected(if (uri in selected) selected - uri else selected + uri)
                            },
                            onLongClick = { onSelected(if (uri in selected) selected - uri else selected + uri) },
                        )
                ) {
                    AsyncImage(item.uri, item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (uri in selected) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
                        Icon(
                            Icons.Filled.CheckCircle, "Selected", tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                        )
                    }
                    Text(
                        formatBytes(item.sizeBytes), color = Color.White, fontSize = 10.sp,
                        modifier = Modifier.align(Alignment.BottomStart).padding(3.dp)
                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 3.dp),
                    )
                }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
fun SettingsScreen(vm: GalleryViewModel, dark: Boolean, onDark: (Boolean) -> Unit, onOpenCollection: (String, List<MediaItem>) -> Unit) {
    val context = LocalContext.current
    val items by vm.items.collectAsState()
    val index by vm.index.collectAsState()
    var indexing by remember { mutableStateOf(vm.settings.indexingEnabled) }
    var appLock by remember { mutableStateOf(vm.settings.appLockEnabled) }
    var showPinSetup by remember { mutableStateOf(false) }
    var grid by remember { mutableIntStateOf(vm.settings.gridColumns) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Appearance", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        item {
            SettingRow("Dark theme", dark) { onDark(it); vm.settings.darkTheme = it }
        }
        item {
            Column {
                Text("Grid columns: $grid")
                Slider(
                    value = grid.toFloat(),
                    onValueChange = { grid = it.toInt(); vm.settings.gridColumns = grid },
                    valueRange = 2f..6f,
                    steps = 3,
                )
            }
        }
        item { Text("AI indexing (on device)", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        item {
            SettingRow("Index photos for tag search", indexing) {
                indexing = it
                vm.settings.indexingEnabled = it
                if (it) IndexWorker.enqueue(context) else IndexWorker.cancel(context)
            }
        }
        item {
            Text("Indexed ${index.size} of ${items.size} items. Labels, faces and text are recognised on this phone; nothing is uploaded.")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { vm.reindex() }) { Text("Re-index everything") }
        }
        item { Text("Privacy", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        item {
            SettingRow("App lock with PIN", appLock) { enabled ->
                if (enabled && !vm.settings.hasPin) showPinSetup = true
                appLock = enabled
                vm.settings.appLockEnabled = enabled
            }
        }
        item {
            OutlinedButton(onClick = { showPinSetup = true }) {
                Text(if (vm.settings.hasPin) "Change PIN" else "Set PIN")
            }
            Text(
                "Locked photos are hidden from the timeline, albums and search. Open a photo and tap the lock icon to hide it.",
                fontSize = 12.sp,
            )
            Spacer(Modifier.height(8.dp))
            var showLockedPin by remember { mutableStateOf(false) }
            val allItems by vm.items.collectAsState()
            val allStates by vm.states.collectAsState()
            OutlinedButton(onClick = {
                if (vm.settings.hasPin) showLockedPin = true
                else {
                    val lockedUris = allStates.filter { it.locked }.map { it.uri }.toSet()
                    onOpenCollection("Locked", allItems.filter { it.uri.toString() in lockedUris })
                }
            }) { Text("Open locked items") }
            if (showLockedPin) {
                var pin by remember { mutableStateOf("") }
                var wrong by remember { mutableStateOf(false) }
                AlertDialog(
                    onDismissRequest = { showLockedPin = false },
                    title = { Text("Enter PIN") },
                    text = {
                        Column {
                            OutlinedTextField(
                                value = pin,
                                onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
                                label = { Text("PIN") },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                isError = wrong,
                            )
                            if (wrong) Text("Wrong PIN", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    confirmButton = {
                        Button(onClick = {
                            if (vm.settings.checkPin(pin)) {
                                showLockedPin = false
                                val lockedUris = allStates.filter { it.locked }.map { it.uri }.toSet()
                                onOpenCollection("Locked", allItems.filter { it.uri.toString() in lockedUris })
                            } else wrong = true
                        }) { Text("Unlock") }
                    },
                    dismissButton = { TextButton(onClick = { showLockedPin = false }) { Text("Cancel") } },
                )
            }
        }
        item { Text("About", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
        item {
            Text("OmniGallery 1.0.0\nNative Kotlin · Jetpack Compose · ML Kit on-device AI\nFully offline. No account, no cloud, no ads, no internet permission.")
        }
    }

    if (showPinSetup) {
        var pin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinSetup = false },
            title = { Text("Set PIN") },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
                    label = { Text("4–8 digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    onClick = { vm.settings.setPin(pin); showPinSetup = false },
                    enabled = pin.length >= 4,
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPinSetup = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun SettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

fun shareItem(context: android.content.Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = item.mimeType
        putExtra(Intent.EXTRA_STREAM, item.uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share"))
}
