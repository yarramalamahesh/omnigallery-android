package com.omnigallery.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.omnigallery.app.data.AppDatabase
import com.omnigallery.app.data.ItemStateEntity
import com.omnigallery.app.data.ManualTagEntity
import com.omnigallery.app.data.MediaIndexEntity
import com.omnigallery.app.data.MediaItem
import com.omnigallery.app.data.MediaRepository
import com.omnigallery.app.data.Settings
import com.omnigallery.app.ml.IndexWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GalleryViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = MediaRepository(app)
    private val dao = AppDatabase.get(app).dao()
    val settings = Settings(app)

    private val _items = MutableStateFlow<List<MediaItem>>(emptyList())
    val items: StateFlow<List<MediaItem>> = _items

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading

    val index: StateFlow<List<MediaIndexEntity>> =
        dao.observeIndex().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val states: StateFlow<List<ItemStateEntity>> =
        dao.observeStates().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val manualTags: StateFlow<List<ManualTagEntity>> =
        dao.observeTags().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun refresh() {
        viewModelScope.launch {
            _loading.value = true
            _items.value = runCatching { repo.loadAll() }.getOrDefault(emptyList())
            _loading.value = false
            if (settings.indexingEnabled) IndexWorker.enqueue(getApplication())
        }
    }

    fun albums() = repo.albums(_items.value)

    fun toggleFavourite(item: MediaItem) = viewModelScope.launch {
        val uri = item.uri.toString()
        val current = dao.state(uri) ?: ItemStateEntity(uri)
        dao.upsertState(current.copy(favourite = !current.favourite))
    }

    fun setLocked(item: MediaItem, locked: Boolean) = viewModelScope.launch {
        val uri = item.uri.toString()
        val current = dao.state(uri) ?: ItemStateEntity(uri)
        dao.upsertState(current.copy(locked = locked))
    }

    fun addTag(item: MediaItem, tag: String) = viewModelScope.launch {
        val clean = tag.trim().lowercase()
        if (clean.isNotEmpty()) dao.addTag(ManualTagEntity(item.uri.toString(), clean))
    }

    fun removeTag(item: MediaItem, tag: String) = viewModelScope.launch {
        dao.removeTag(item.uri.toString(), tag)
    }

    fun reindex() = viewModelScope.launch {
        dao.clearIndex()
        IndexWorker.cancel(getApplication())
        IndexWorker.enqueue(getApplication())
    }

    fun uriOf(item: MediaItem): Uri = item.uri
}
