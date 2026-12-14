package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ProjectRepository
import com.example.media.CollageLayouts
import com.example.media.CollageRenderer
import com.example.media.MediaStoreExporter
import com.example.media.SavedMediaResult
import com.example.model.AspectRatioOption
import com.example.model.CollageCellItem
import com.example.model.CollageProjectState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class CollageViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val projectRepo = ProjectRepository(context)

    private val _state = MutableStateFlow(CollageProjectState(projectId = UUID.randomUUID().toString()))
    val state: StateFlow<CollageProjectState> = _state.asStateFlow()

    private val _selectedCellIndex = MutableStateFlow(0)
    val selectedCellIndex: StateFlow<Int> = _selectedCellIndex.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _savedResult = MutableStateFlow<SavedMediaResult?>(null)
    val savedResult: StateFlow<SavedMediaResult?> = _savedResult.asStateFlow()

    private var autosaveJob: Job? = null

    fun initNewOrLoad(projectId: String?) {
        viewModelScope.launch {
            if (!projectId.isNullOrBlank()) {
                val loaded = projectRepo.loadCollageProject(projectId)
                if (loaded != null) {
                    _state.value = loaded
                    return@launch
                }
            }
            val defaultTemplate = CollageLayouts.templatesForCount(2).first()
            _state.value = CollageProjectState(
                projectId = UUID.randomUUID().toString(),
                layoutId = defaultTemplate.id,
                cells = List(2) { CollageCellItem(id = UUID.randomUUID().toString()) }
            )
        }
    }

    fun importPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val capped = uris.take(9)
        val templates = CollageLayouts.templatesForCount(capped.size)
        val layout = templates.firstOrNull() ?: CollageLayouts.allTemplates.first()
        val cells = capped.mapIndexed { idx, uri ->
            CollageCellItem(
                id = UUID.randomUUID().toString(),
                imageUri = uri.toString(),
                freeX = 0.25f + (idx % 2) * 0.45f,
                freeY = 0.25f + (idx / 2) * 0.28f
            )
        }
        _state.value = _state.value.copy(layoutId = layout.id, cells = cells)
        _selectedCellIndex.value = 0
        scheduleAutosave()
    }

    fun replaceCellPhoto(index: Int, uri: Uri) {
        val list = _state.value.cells.toMutableList()
        while (list.size <= index) list += CollageCellItem(id = UUID.randomUUID().toString())
        list[index] = list[index].copy(imageUri = uri.toString())
        _state.value = _state.value.copy(cells = list)
        scheduleAutosave()
    }

    fun selectCell(index: Int) { _selectedCellIndex.value = index }

    fun updateState(transform: (CollageProjectState) -> CollageProjectState) {
        _state.value = transform(_state.value)
        scheduleAutosave()
    }

    fun updateSelectedCell(transform: (CollageCellItem) -> CollageCellItem) {
        val idx = _selectedCellIndex.value
        val list = _state.value.cells.toMutableList()
        if (idx !in list.indices) return
        list[idx] = transform(list[idx])
        _state.value = _state.value.copy(cells = list)
        scheduleAutosave()
    }

    fun setLayout(layoutId: String) {
        val tpl = CollageLayouts.findById(layoutId)
        val cur = _state.value.cells.toMutableList()
        while (cur.size < tpl.cellCount) cur += CollageCellItem(id = UUID.randomUUID().toString())
        _state.value = _state.value.copy(layoutId = tpl.id, isFreestyle = false, cells = cur)
        scheduleAutosave()
    }

    fun clearStatusMessage() { _statusMessage.value = null }
    fun clearSavedResult() { _savedResult.value = null }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(700L)
            val st = _state.value
            if (st.cells.any { !it.imageUri.isNullOrBlank() }) {
                val thumb = CollageRenderer.renderCollageBitmap(context, st, 480)
                projectRepo.saveCollageProject(st, thumb, isDraft = true)
                thumb.recycle()
            }
        }
    }

    fun saveCollageToGallery() {
        val st = _state.value
        if (st.cells.none { !it.imageUri.isNullOrBlank() }) {
            _statusMessage.value = "Select photos for your collage first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val bmp = CollageRenderer.renderCollageBitmap(context, st, longEdgePx = 2048)
                val fileName = "ShortApp_Collage_${System.currentTimeMillis()}.jpg"
                val saved = MediaStoreExporter.saveBitmapToGallery(context, bmp, fileName, asPng = false)
                projectRepo.recordExport(
                    projectId = st.projectId,
                    fileName = saved.fileName,
                    contentUri = saved.contentUri.toString(),
                    mediaType = "IMAGE",
                    resolutionLabel = "${bmp.width}x${bmp.height}",
                    fps = 0,
                    fileSizeBytes = saved.fileSizeBytes
                )
                projectRepo.saveCollageProject(st, bmp, isDraft = false)
                bmp.recycle()
                _savedResult.value = saved
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Failed to save collage."
            } finally {
                _isBusy.value = false
            }
        }
    }
}
