package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ShortAppAiRepository
import com.example.data.local.ProjectRepository
import com.example.data.local.SettingsRepository
import com.example.media.FilterPreset
import com.example.media.MediaStoreExporter
import com.example.media.PhotoEngine
import com.example.media.SavedMediaResult
import com.example.model.PhotoProjectState
import com.example.model.StickerKind
import com.example.model.StickerLayerItem
import com.example.model.TextFontStyle
import com.example.model.TextLayerItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

enum class PhotoToolTab(val label: String) {
    TRANSFORM("Transform"),
    FILTERS("Filters"),
    ADJUST("Adjust"),
    HSL("HSL"),
    BLUR("Blur & BG"),
    TEXT("Text"),
    STICKER("Stickers"),
    AI("AI Tools")
}

class PhotoEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val projectRepo = ProjectRepository(context)
    private val settingsRepo = SettingsRepository(context)
    private val aiRepo = ShortAppAiRepository()

    private val _state = MutableStateFlow(PhotoProjectState(projectId = UUID.randomUUID().toString()))
    val state: StateFlow<PhotoProjectState> = _state.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val _activeTab = MutableStateFlow(PhotoToolTab.FILTERS)
    val activeTab: StateFlow<PhotoToolTab> = _activeTab.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _savedResult = MutableStateFlow<SavedMediaResult?>(null)
    val savedResult: StateFlow<SavedMediaResult?> = _savedResult.asStateFlow()

    private var baseBitmap: Bitmap? = null
    private var renderJob: Job? = null
    private var autosaveJob: Job? = null

    fun initNewOrLoad(projectId: String?, initialUri: String? = null) {
        viewModelScope.launch {
            if (!projectId.isNullOrBlank()) {
                val loaded = projectRepo.loadPhotoProject(projectId)
                if (loaded != null) {
                    _state.value = loaded
                    reloadBaseAndRender()
                    return@launch
                }
            }
            _state.value = PhotoProjectState(
                projectId = UUID.randomUUID().toString(),
                sourceUri = initialUri
            )
            reloadBaseAndRender()
        }
    }

    fun importPhoto(uri: Uri) {
        _state.value = _state.value.copy(sourceUri = uri.toString(), processedFilePath = null)
        viewModelScope.launch {
            reloadBaseAndRender()
            scheduleAutosave()
        }
    }

    private suspend fun reloadBaseAndRender() {
        baseBitmap?.recycle()
        baseBitmap = PhotoEngine.loadBaseBitmap(context, _state.value, maxDim = 1440)
        triggerRender()
    }

    fun selectTab(tab: PhotoToolTab) {
        _activeTab.value = tab
    }

    fun updateState(transform: (PhotoProjectState) -> PhotoProjectState) {
        _state.value = transform(_state.value)
        triggerRender()
        scheduleAutosave()
    }

    fun applyFilter(preset: FilterPreset) {
        updateState { it.copy(activeFilterName = preset.name, colorAdjustments = preset.adjustments) }
    }

    fun addText(text: String, font: TextFontStyle = TextFontStyle.STUDIO_DISPLAY) {
        val item = TextLayerItem(
            id = UUID.randomUUID().toString(),
            text = text,
            yFraction = 0.5f,
            fontStyle = font
        )
        updateState { it.copy(textLayers = it.textLayers + item) }
    }

    fun addSticker(kind: StickerKind, content: String) {
        val item = StickerLayerItem(
            id = UUID.randomUUID().toString(),
            kind = kind,
            content = content
        )
        updateState { it.copy(stickerLayers = it.stickerLayers + item) }
    }

    fun clearStatusMessage() { _statusMessage.value = null }
    fun clearSavedResult() { _savedResult.value = null }

    private fun triggerRender() {
        val src = baseBitmap ?: run {
            _previewBitmap.value = null
            return
        }
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            delay(35L)
            val rendered = PhotoEngine.renderPhotoState(context, src, _state.value)
            _previewBitmap.value = rendered
        }
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(700L)
            val st = _state.value
            if (!st.sourceUri.isNullOrBlank() || !st.processedFilePath.isNullOrBlank()) {
                projectRepo.savePhotoProject(st, _previewBitmap.value, isDraft = true)
            }
        }
    }

    fun runAiPhotoEdit(instruction: String, label: String) {
        val current = _previewBitmap.value ?: baseBitmap
        if (current == null) {
            _statusMessage.value = "Import a photo first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val edited = aiRepo.editPhotoWithAi(current, instruction)
                settingsRepo.recordAiUsage()
                val savedFile = PhotoEngine.saveTempProcessedBitmap(context, edited)
                _state.value = _state.value.copy(
                    processedFilePath = savedFile.absolutePath,
                    colorAdjustments = com.example.model.ColorAdjustments(),
                    hslAdjustments = com.example.model.HslAdjustments(),
                    activeFilterName = label
                )
                reloadBaseAndRender()
                scheduleAutosave()
                _statusMessage.value = "AI $label applied."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "AI $label failed."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun savePhotoToGallery(asPng: Boolean = false) {
        val src = _previewBitmap.value
        if (src == null) {
            _statusMessage.value = "Import a photo before saving."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                // Render full resolution if possible
                val fullSrc = PhotoEngine.loadBaseBitmap(context, _state.value, maxDim = 2560) ?: src
                val fullOut = PhotoEngine.renderPhotoState(context, fullSrc, _state.value)
                val ext = if (asPng) "png" else "jpg"
                val fileName = "ShortApp_Photo_${System.currentTimeMillis()}.$ext"
                val saved = MediaStoreExporter.saveBitmapToGallery(context, fullOut, fileName, asPng)
                projectRepo.recordExport(
                    projectId = _state.value.projectId,
                    fileName = saved.fileName,
                    contentUri = saved.contentUri.toString(),
                    mediaType = "IMAGE",
                    resolutionLabel = "${fullOut.width}x${fullOut.height}",
                    fps = 0,
                    fileSizeBytes = saved.fileSizeBytes
                )
                projectRepo.savePhotoProject(_state.value, fullOut, isDraft = false)
                if (fullSrc !== src) fullSrc.recycle()
                fullOut.recycle()
                _savedResult.value = saved
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Failed to save photo."
            } finally {
                _isBusy.value = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        baseBitmap?.recycle()
    }
}
