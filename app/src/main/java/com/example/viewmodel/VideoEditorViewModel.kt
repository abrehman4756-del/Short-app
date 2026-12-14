package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ShortAppAiRepository
import com.example.data.local.ProjectRepository
import com.example.data.local.SettingsRepository
import com.example.media.AudioLibraryEngine
import com.example.media.BuiltinAudioPreset
import com.example.media.FilterPreset
import com.example.media.MediaStoreExporter
import com.example.media.SavedMediaResult
import com.example.media.VideoProcessingEngine
import com.example.model.AspectRatioOption
import com.example.model.AudioSourceType
import com.example.model.AudioTrackItem
import com.example.model.CanvasBackgroundConfig
import com.example.model.ColorAdjustments
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.PipOverlayItem
import com.example.model.SpeedRampPreset
import com.example.model.StickerKind
import com.example.model.StickerLayerItem
import com.example.model.TextAlignMode
import com.example.model.TextAnimationType
import com.example.model.TextFontStyle
import com.example.model.TextLayerItem
import com.example.model.TransitionType
import com.example.model.VideoClipItem
import com.example.model.VideoEffectType
import com.example.model.VideoProjectState
import com.example.model.VoiceEffectPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class VideoToolTab(val label: String) {
    CANVAS("Canvas"),
    TRIM("Edit"),
    SPEED("Speed"),
    AUDIO("Audio"),
    TEXT("Text"),
    STICKER("Stickers"),
    EFFECTS("FX"),
    FILTERS("Adjust"),
    PIP("PIP"),
    CAPTIONS("Captions"),
    TRANSITION("Trans")
}

sealed interface ExportUiState {
    data object Idle : ExportUiState
    data class Exporting(val progress: Float) : ExportUiState
    data class Success(val result: SavedMediaResult) : ExportUiState
    data class Error(val message: String) : ExportUiState
}

sealed interface ClipboardItem {
    data class Clip(val clip: VideoClipItem) : ClipboardItem
    data class Text(val layer: TextLayerItem) : ClipboardItem
    data class Sticker(val layer: StickerLayerItem) : ClipboardItem
    data class Audio(val track: AudioTrackItem) : ClipboardItem
}

class VideoEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val projectRepo = ProjectRepository(context)
    private val settingsRepo = SettingsRepository(context)
    private val aiRepo = ShortAppAiRepository()

    private val _project = MutableStateFlow(VideoProjectState(projectId = UUID.randomUUID().toString()))
    val project: StateFlow<VideoProjectState> = _project.asStateFlow()

    private val _playheadMs = MutableStateFlow(0L)
    val playheadMs: StateFlow<Long> = _playheadMs.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _timelineZoom = MutableStateFlow(1f)
    val timelineZoom: StateFlow<Float> = _timelineZoom.asStateFlow()

    private val _activeTab = MutableStateFlow(VideoToolTab.TRIM)
    val activeTab: StateFlow<VideoToolTab> = _activeTab.asStateFlow()

    private val _selectedClipId = MutableStateFlow<String?>(null)
    val selectedClipId: StateFlow<String?> = _selectedClipId.asStateFlow()

    private val _selectedAudioId = MutableStateFlow<String?>(null)
    val selectedAudioId: StateFlow<String?> = _selectedAudioId.asStateFlow()

    private val _selectedTextId = MutableStateFlow<String?>(null)
    val selectedTextId: StateFlow<String?> = _selectedTextId.asStateFlow()

    private val _selectedStickerId = MutableStateFlow<String?>(null)
    val selectedStickerId: StateFlow<String?> = _selectedStickerId.asStateFlow()

    private val _selectedPipId = MutableStateFlow<String?>(null)
    val selectedPipId: StateFlow<String?> = _selectedPipId.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _exportState = MutableStateFlow<ExportUiState>(ExportUiState.Idle)
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private val _clipboard = MutableStateFlow<ClipboardItem?>(null)
    val clipboard: StateFlow<ClipboardItem?> = _clipboard.asStateFlow()

    private val undoStack = ArrayDeque<VideoProjectState>()
    private val redoStack = ArrayDeque<VideoProjectState>()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private var autosaveJob: Job? = null
    private var cancelExportCallback: (() -> Unit)? = null

    fun initNewOrLoad(projectId: String?) {
        viewModelScope.launch {
            undoStack.clear()
            redoStack.clear()
            refreshUndoRedoFlags()
            if (!projectId.isNullOrBlank()) {
                val loaded = projectRepo.loadVideoProject(projectId)
                if (loaded != null) {
                    _project.value = loaded
                    _selectedClipId.value = loaded.clips.firstOrNull()?.id
                    _playheadMs.value = 0L
                    return@launch
                }
            }
            _project.value = VideoProjectState(projectId = UUID.randomUUID().toString())
            _selectedClipId.value = null
            _playheadMs.value = 0L
        }
    }

    private fun commitChange(transform: (VideoProjectState) -> VideoProjectState) {
        val prev = _project.value
        val next = transform(prev)
        if (next == prev) return
        undoStack.addLast(prev)
        if (undoStack.size > 30) undoStack.removeFirst()
        redoStack.clear()
        _project.value = next
        refreshUndoRedoFlags()
        scheduleAutosave()
    }

    private fun refreshUndoRedoFlags() {
        _canUndo.value = undoStack.isNotEmpty()
        _canRedo.value = redoStack.isNotEmpty()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(_project.value)
        _project.value = undoStack.removeLast()
        refreshUndoRedoFlags()
        scheduleAutosave()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(_project.value)
        _project.value = redoStack.removeLast()
        refreshUndoRedoFlags()
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(600L)
            val state = _project.value
            if (state.clips.isNotEmpty()) {
                val firstThumb = state.clips.firstOrNull()?.thumbnailPaths?.firstOrNull()
                val bmp = firstThumb?.let { runCatching { android.graphics.BitmapFactory.decodeFile(it) }.getOrNull() }
                projectRepo.saveVideoProject(state, bmp, isDraft = true)
                bmp?.recycle()
            }
        }
    }

    fun setTitle(title: String) {
        commitChange { it.copy(title = title.ifBlank { "Untitled Video" }) }
    }

    fun setPlayhead(ms: Long) {
        val total = _project.value.totalDurationMs
        _playheadMs.value = ms.coerceIn(0L, total.coerceAtLeast(0L))
    }

    fun setPlaying(playing: Boolean) {
        _isPlaying.value = playing
    }

    fun setTimelineZoom(zoom: Float) {
        _timelineZoom.value = zoom.coerceIn(0.5f, 3.0f)
    }

    fun selectTab(tab: VideoToolTab) {
        _activeTab.value = tab
    }

    fun selectClip(id: String?) {
        _selectedClipId.value = id
    }

    fun selectAudio(id: String?) {
        _selectedAudioId.value = id
    }

    fun selectText(id: String?) {
        _selectedTextId.value = id
    }

    fun selectSticker(id: String?) {
        _selectedStickerId.value = id
    }

    fun selectPip(id: String?) {
        _selectedPipId.value = id
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun importMediaUris(uris: List<Uri>, isImage: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val newClips = uris.mapIndexed { idx, uri ->
                    val meta = VideoProcessingEngine.inspectMedia(context, uri, isImage)
                    val thumbs = VideoProcessingEngine.extractClipThumbnails(context, uri, isImage, meta.durationMs)
                    VideoClipItem(
                        id = UUID.randomUUID().toString(),
                        uri = uri.toString(),
                        displayName = if (isImage) "Photo ${idx + 1}" else "Clip ${idx + 1}",
                        isImage = isImage,
                        originalDurationMs = meta.durationMs,
                        trimStartMs = 0L,
                        trimEndMs = meta.durationMs,
                        thumbnailPaths = thumbs
                    )
                }
                commitChange { st -> st.copy(clips = st.clips + newClips) }
                if (_selectedClipId.value == null) {
                    _selectedClipId.value = newClips.firstOrNull()?.id
                }
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Failed to import media."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun updateSelectedClip(transform: (VideoClipItem) -> VideoClipItem) {
        val targetId = _selectedClipId.value ?: _project.value.clips.firstOrNull()?.id ?: return
        commitChange { state ->
            state.copy(clips = state.clips.map { if (it.id == targetId) transform(it) else it })
        }
    }

    fun splitAtPlayhead() {
        val clips = _project.value.clips
        if (clips.isEmpty()) return
        val playhead = _playheadMs.value
        var cursor = 0L
        for (index in clips.indices) {
            val clip = clips[index]
            val dur = clip.effectiveDurationMs
            if (playhead > cursor + 250L && playhead < cursor + dur - 250L) {
                val localOffsetOrig = ((playhead - cursor) * clip.speed).toLong()
                val splitPoint = (clip.trimStartMs + localOffsetOrig)
                    .coerceIn(clip.trimStartMs + 200L, clip.trimEndMs - 200L)
                val firstHalf = clip.copy(trimEndMs = splitPoint)
                val secondHalf = clip.copy(
                    id = UUID.randomUUID().toString(),
                    displayName = "${clip.displayName} (B)",
                    trimStartMs = splitPoint
                )
                val updated = clips.toMutableList().apply {
                    removeAt(index)
                    add(index, secondHalf)
                    add(index, firstHalf)
                }
                commitChange { it.copy(clips = updated) }
                _selectedClipId.value = secondHalf.id
                _statusMessage.value = "Clip split at ${playhead / 1000f}s"
                return
            }
            cursor += dur
        }
        _statusMessage.value = "Move playhead inside a clip (not near the edges) to split."
    }

    fun duplicateSelectedClip() {
        val targetId = _selectedClipId.value ?: return
        val idx = _project.value.clips.indexOfFirst { it.id == targetId }
        if (idx < 0) return
        val copy = _project.value.clips[idx].copy(
            id = UUID.randomUUID().toString(),
            displayName = "${_project.value.clips[idx].displayName} Copy"
        )
        val updated = _project.value.clips.toMutableList().apply { add(idx + 1, copy) }
        commitChange { it.copy(clips = updated) }
        _selectedClipId.value = copy.id
    }

    fun deleteSelectedClip() {
        val targetId = _selectedClipId.value ?: return
        val updated = _project.value.clips.filterNot { it.id == targetId }
        commitChange { it.copy(clips = updated) }
        _selectedClipId.value = updated.firstOrNull()?.id
    }

    fun moveSelectedClip(delta: Int) {
        val targetId = _selectedClipId.value ?: return
        val list = _project.value.clips.toMutableList()
        val idx = list.indexOfFirst { it.id == targetId }
        val newIdx = (idx + delta).coerceIn(0, list.lastIndex)
        if (idx < 0 || idx == newIdx) return
        val item = list.removeAt(idx)
        list.add(newIdx, item)
        commitChange { it.copy(clips = list) }
    }

    fun mergeWithNextClip() {
        val targetId = _selectedClipId.value ?: return
        val list = _project.value.clips.toMutableList()
        val idx = list.indexOfFirst { it.id == targetId }
        if (idx < 0 || idx >= list.lastIndex) {
            _statusMessage.value = "Select a clip followed by another clip to merge."
            return
        }
        val a = list[idx]
        val b = list[idx + 1]
        if (a.uri == b.uri && !a.isImage && !b.isImage) {
            val merged = a.copy(
                trimStartMs = minOf(a.trimStartMs, b.trimStartMs),
                trimEndMs = maxOf(a.trimEndMs, b.trimEndMs),
                displayName = "${a.displayName} + ${b.displayName}"
            )
            list.removeAt(idx + 1)
            list[idx] = merged
            commitChange { it.copy(clips = list) }
            _statusMessage.value = "Adjacent segments merged."
        } else {
            // Sequential clips play seamlessly as one timeline; remove transition gap
            list[idx] = a.copy(transitionAfter = TransitionType.NONE)
            commitChange { it.copy(clips = list) }
            _statusMessage.value = "Joined seamlessly with next clip."
        }
    }

    fun reverseSelectedClip() {
        val targetId = _selectedClipId.value ?: return
        val clip = _project.value.clips.firstOrNull { it.id == targetId } ?: return
        if (clip.isImage) {
            _statusMessage.value = "Static images cannot be reversed."
            return
        }
        if (clip.isReversed) {
            updateSelectedClip { it.copy(isReversed = false) }
            return
        }
        if (!clip.reversedUri.isNullOrBlank() && File(Uri.parse(clip.reversedUri).path.orEmpty()).exists()) {
            updateSelectedClip { it.copy(isReversed = true) }
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _statusMessage.value = "Reversing clip frames..."
            try {
                val outFile = VideoProcessingEngine.reverseClipToMp4(context, clip) { _ -> }
                val revUri = Uri.fromFile(outFile).toString()
                updateSelectedClip { it.copy(isReversed = true, reversedUri = revUri) }
                _statusMessage.value = "Clip reversed successfully."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Failed to reverse clip."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun setAspectRatio(ratio: AspectRatioOption, customW: Int = 1080, customH: Int = 1920) {
        commitChange {
            it.copy(
                aspectRatio = ratio,
                customWidth = customW,
                customHeight = customH
            )
        }
    }

    fun setCanvasBackground(config: CanvasBackgroundConfig) {
        commitChange { it.copy(canvasBackground = config) }
    }

    fun setVideoEffect(effect: VideoEffectType, intensity: Float = _project.value.effectIntensity) {
        commitChange { it.copy(activeEffect = effect, effectIntensity = intensity.coerceIn(0f, 1f)) }
    }

    fun updateColorAdjustments(adj: ColorAdjustments, presetName: String = "Custom") {
        commitChange { it.copy(colorAdjustments = adj, activeFilterPreset = presetName) }
    }

    fun applyFilterPreset(preset: FilterPreset) {
        commitChange { it.copy(colorAdjustments = preset.adjustments, activeFilterPreset = preset.name) }
    }

    // Audio Track operations
    fun addBuiltinAudio(preset: BuiltinAudioPreset) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val file = AudioLibraryEngine.ensureBuiltinAudioFile(context, preset)
                val uri = Uri.fromFile(file)
                val wave = AudioLibraryEngine.computeWaveformSamples(context, uri)
                val track = AudioTrackItem(
                    id = UUID.randomUUID().toString(),
                    title = preset.title,
                    uri = uri.toString(),
                    sourceType = if (preset.isSfx) AudioSourceType.BUILTIN_SFX else AudioSourceType.BUILTIN_MUSIC,
                    startTimeMs = _playheadMs.value,
                    originalDurationMs = preset.durationMs,
                    trimEndMs = preset.durationMs,
                    waveformSamples = wave
                )
                commitChange { it.copy(audioTracks = it.audioTracks + track) }
                _selectedAudioId.value = track.id
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun importDeviceAudio(uri: Uri, title: String = "Imported Audio") {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val dur = AudioLibraryEngine.getAudioDurationMs(context, uri)
                val wave = AudioLibraryEngine.computeWaveformSamples(context, uri)
                val track = AudioTrackItem(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    uri = uri.toString(),
                    sourceType = AudioSourceType.DEVICE_IMPORT,
                    startTimeMs = _playheadMs.value,
                    originalDurationMs = dur,
                    trimEndMs = dur,
                    waveformSamples = wave
                )
                commitChange { it.copy(audioTracks = it.audioTracks + track) }
                _selectedAudioId.value = track.id
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "Failed to import audio."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun extractAudioFromSelectedClip() {
        val clip = _project.value.clips.firstOrNull { it.id == _selectedClipId.value }
            ?: _project.value.clips.firstOrNull()
        if (clip == null || clip.isImage) {
            _statusMessage.value = "Select a video clip with an audio track first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val extracted = AudioLibraryEngine.extractAudioFromVideo(context, Uri.parse(clip.uri))
                if (extracted == null) {
                    _statusMessage.value = "Selected video has no extractable audio track."
                    return@launch
                }
                val (file, dur) = extracted
                val uri = Uri.fromFile(file)
                val wave = AudioLibraryEngine.computeWaveformSamples(context, uri)
                val track = AudioTrackItem(
                    id = UUID.randomUUID().toString(),
                    title = "Extracted: ${clip.displayName}",
                    uri = uri.toString(),
                    sourceType = AudioSourceType.EXTRACTED,
                    startTimeMs = 0L,
                    originalDurationMs = dur,
                    trimEndMs = dur,
                    waveformSamples = wave
                )
                commitChange { it.copy(audioTracks = it.audioTracks + track) }
                _selectedAudioId.value = track.id
                _statusMessage.value = "Audio extracted to timeline."
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun addRecordedAudioFile(file: File, title: String = "Voice-Over") {
        viewModelScope.launch {
            val uri = Uri.fromFile(file)
            val dur = AudioLibraryEngine.getAudioDurationMs(context, uri)
            val wave = AudioLibraryEngine.computeWaveformSamples(context, uri)
            val track = AudioTrackItem(
                id = UUID.randomUUID().toString(),
                title = title,
                uri = uri.toString(),
                sourceType = AudioSourceType.VOICEOVER,
                startTimeMs = _playheadMs.value,
                originalDurationMs = dur,
                trimEndMs = dur,
                waveformSamples = wave
            )
            commitChange { it.copy(audioTracks = it.audioTracks + track) }
            _selectedAudioId.value = track.id
        }
    }

    fun updateSelectedAudio(transform: (AudioTrackItem) -> AudioTrackItem) {
        val id = _selectedAudioId.value ?: return
        commitChange { st ->
            st.copy(audioTracks = st.audioTracks.map { if (it.id == id) transform(it) else it })
        }
    }

    fun splitSelectedAudioAtPlayhead() {
        val id = _selectedAudioId.value ?: return
        val track = _project.value.audioTracks.firstOrNull { it.id == id } ?: return
        val playhead = _playheadMs.value
        val offset = playhead - track.startTimeMs
        if (offset <= 250L || offset >= track.effectiveDurationMs - 250L) {
            _statusMessage.value = "Place playhead inside the audio track to split."
            return
        }
        val splitPoint = track.trimStartMs + offset
        val first = track.copy(trimEndMs = splitPoint)
        val second = track.copy(
            id = UUID.randomUUID().toString(),
            title = "${track.title} (2)",
            startTimeMs = playhead,
            trimStartMs = splitPoint
        )
        commitChange { st ->
            val updated = st.audioTracks.flatMap { if (it.id == id) listOf(first, second) else listOf(it) }
            st.copy(audioTracks = updated)
        }
        _selectedAudioId.value = second.id
    }

    fun deleteSelectedAudio() {
        val id = _selectedAudioId.value ?: return
        commitChange { st -> st.copy(audioTracks = st.audioTracks.filterNot { it.id == id }) }
        _selectedAudioId.value = _project.value.audioTracks.firstOrNull()?.id
    }

    // Text & Captions
    fun addTextLayer(
        text: String,
        isCaption: Boolean = false,
        fontStyle: TextFontStyle = TextFontStyle.STUDIO_DISPLAY,
        animation: TextAnimationType = TextAnimationType.POP
    ) {
        val item = TextLayerItem(
            id = UUID.randomUUID().toString(),
            text = text,
            startTimeMs = _playheadMs.value,
            durationMs = 3000L,
            fontStyle = fontStyle,
            animation = animation,
            isCaption = isCaption,
            backgroundColorHex = if (isCaption) 0xCC0D0F18 else 0x00000000
        )
        commitChange { it.copy(textLayers = it.textLayers + item) }
        _selectedTextId.value = item.id
    }

    fun updateSelectedText(transform: (TextLayerItem) -> TextLayerItem) {
        val id = _selectedTextId.value ?: return
        commitChange { st ->
            st.copy(textLayers = st.textLayers.map { if (it.id == id) transform(it) else it })
        }
    }

    fun deleteSelectedText() {
        val id = _selectedTextId.value ?: return
        commitChange { st -> st.copy(textLayers = st.textLayers.filterNot { it.id == id }) }
        _selectedTextId.value = _project.value.textLayers.firstOrNull()?.id
    }

    fun generateAiAutoCaptions() {
        val audioSourceUri = _project.value.audioTracks.firstOrNull()?.uri?.let { Uri.parse(it) }
        val videoClip = _project.value.clips.firstOrNull { !it.isImage }
        if (audioSourceUri == null && videoClip == null) {
            _statusMessage.value = "Add a video with speech or an audio track first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val targetUri = if (audioSourceUri != null) {
                    audioSourceUri
                } else {
                    val extracted = AudioLibraryEngine.extractAudioFromVideo(context, Uri.parse(videoClip!!.uri))
                        ?: throw IllegalStateException("No audio track found in the video clip.")
                    Uri.fromFile(extracted.first)
                }
                val mime = if (targetUri.toString().endsWith(".wav")) "audio/wav" else "audio/mp4"
                val captions = aiRepo.generateAutoCaptionsFromAudio(context, targetUri, mime)
                settingsRepo.recordAiUsage()
                commitChange { st ->
                    st.copy(textLayers = st.textLayers.filterNot { it.isCaption } + captions)
                }
                _selectedTextId.value = captions.firstOrNull()?.id
                _statusMessage.value = "Generated ${captions.size} AI captions on timeline."
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "AI auto-captions failed."
            } finally {
                _isBusy.value = false
            }
        }
    }

    // Stickers
    fun addSticker(kind: StickerKind, content: String) {
        val item = StickerLayerItem(
            id = UUID.randomUUID().toString(),
            kind = kind,
            content = content,
            startTimeMs = _playheadMs.value,
            durationMs = 3000L
        )
        commitChange { it.copy(stickerLayers = it.stickerLayers + item) }
        _selectedStickerId.value = item.id
    }

    fun updateSelectedSticker(transform: (StickerLayerItem) -> StickerLayerItem) {
        val id = _selectedStickerId.value ?: return
        commitChange { st ->
            st.copy(stickerLayers = st.stickerLayers.map { if (it.id == id) transform(it) else it })
        }
    }

    fun deleteSelectedSticker() {
        val id = _selectedStickerId.value ?: return
        commitChange { st -> st.copy(stickerLayers = st.stickerLayers.filterNot { it.id == id }) }
        _selectedStickerId.value = _project.value.stickerLayers.firstOrNull()?.id
    }

    // PIP / Overlays
    fun addPipOverlay(uri: Uri, isVideo: Boolean) {
        val item = PipOverlayItem(
            id = UUID.randomUUID().toString(),
            uri = uri.toString(),
            isVideo = isVideo,
            startTimeMs = _playheadMs.value,
            durationMs = 4000L
        )
        commitChange { it.copy(pipOverlays = it.pipOverlays + item) }
        _selectedPipId.value = item.id
    }

    fun updateSelectedPip(transform: (PipOverlayItem) -> PipOverlayItem) {
        val id = _selectedPipId.value ?: return
        commitChange { st ->
            st.copy(pipOverlays = st.pipOverlays.map { if (it.id == id) transform(it) else it })
        }
    }

    fun deleteSelectedPip() {
        val id = _selectedPipId.value ?: return
        commitChange { st -> st.copy(pipOverlays = st.pipOverlays.filterNot { it.id == id }) }
        _selectedPipId.value = _project.value.pipOverlays.firstOrNull()?.id
    }

    // Copy & Paste
    fun copySelection() {
        _selectedTextId.value?.let { id ->
            _project.value.textLayers.firstOrNull { it.id == id }?.let {
                _clipboard.value = ClipboardItem.Text(it)
                _statusMessage.value = "Copied text layer."
                return
            }
        }
        _selectedStickerId.value?.let { id ->
            _project.value.stickerLayers.firstOrNull { it.id == id }?.let {
                _clipboard.value = ClipboardItem.Sticker(it)
                _statusMessage.value = "Copied sticker."
                return
            }
        }
        _selectedAudioId.value?.let { id ->
            _project.value.audioTracks.firstOrNull { it.id == id }?.let {
                _clipboard.value = ClipboardItem.Audio(it)
                _statusMessage.value = "Copied audio track."
                return
            }
        }
        _selectedClipId.value?.let { id ->
            _project.value.clips.firstOrNull { it.id == id }?.let {
                _clipboard.value = ClipboardItem.Clip(it)
                _statusMessage.value = "Copied video clip."
            }
        }
    }

    fun pasteClipboard() {
        when (val item = _clipboard.value) {
            is ClipboardItem.Clip -> {
                val copy = item.clip.copy(id = UUID.randomUUID().toString(), displayName = "${item.clip.displayName} Paste")
                commitChange { it.copy(clips = it.clips + copy) }
                _selectedClipId.value = copy.id
            }
            is ClipboardItem.Text -> {
                val copy = item.layer.copy(id = UUID.randomUUID().toString(), startTimeMs = _playheadMs.value)
                commitChange { it.copy(textLayers = it.textLayers + copy) }
                _selectedTextId.value = copy.id
            }
            is ClipboardItem.Sticker -> {
                val copy = item.layer.copy(id = UUID.randomUUID().toString(), startTimeMs = _playheadMs.value)
                commitChange { it.copy(stickerLayers = it.stickerLayers + copy) }
                _selectedStickerId.value = copy.id
            }
            is ClipboardItem.Audio -> {
                val copy = item.track.copy(id = UUID.randomUUID().toString(), startTimeMs = _playheadMs.value)
                commitChange { it.copy(audioTracks = it.audioTracks + copy) }
                _selectedAudioId.value = copy.id
            }
            null -> _statusMessage.value = "Nothing copied yet."
        }
    }

    // AI Look Application
    fun applyAiStyleRecipe(goalPrompt: String) {
        val firstClip = _project.value.clips.firstOrNull()
        if (firstClip == null) {
            _statusMessage.value = "Import a video or photo clip first."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val bmp: Bitmap? = if (firstClip.isImage) {
                    com.example.media.PhotoEngine.decodeSampledBitmapSync(context, Uri.parse(firstClip.uri), 768)
                } else {
                    VideoProcessingEngine.extractSingleFrame(context, Uri.parse(firstClip.uri), firstClip.trimStartMs + 500L)
                }
                val frame = bmp ?: throw IllegalStateException("Could not extract frame for AI analysis.")
                val recipe = aiRepo.analyzeFrameForVideoRecipe(frame, goalPrompt)
                frame.recycle()
                settingsRepo.recordAiUsage()
                commitChange {
                    it.copy(
                        activeEffect = recipe.effect,
                        effectIntensity = recipe.intensity,
                        colorAdjustments = recipe.adjustments,
                        activeFilterPreset = recipe.title
                    )
                }
                _statusMessage.value = "Applied AI Look: ${recipe.title}"
            } catch (e: Exception) {
                _statusMessage.value = e.localizedMessage ?: "AI video style failed."
            } finally {
                _isBusy.value = false
            }
        }
    }

    // Real Media3 Export
    fun startExport(
        resolution: ExportResolution,
        fps: ExportFps,
        quality: ExportQuality,
        customBitrateMbps: Int
    ) {
        val state = _project.value
        if (state.clips.isEmpty()) {
            _exportState.value = ExportUiState.Error("Add at least one video or image clip before exporting.")
            return
        }
        viewModelScope.launch {
            _exportState.value = ExportUiState.Exporting(0f)
            try {
                val outFile = VideoProcessingEngine.exportVideoProject(
                    context = context,
                    project = state,
                    resolution = resolution,
                    fps = fps,
                    quality = quality,
                    customBitrateMbps = customBitrateMbps,
                    onProgress = { progress ->
                        _exportState.value = ExportUiState.Exporting(progress)
                    },
                    onRegisterCancel = { cancelFn ->
                        cancelExportCallback = cancelFn
                    }
                )
                val safeTitle = state.title.replace(Regex("[^A-Za-z0-9_\\-]"), "_").take(24)
                val fileName = "ShortApp_${safeTitle}_${System.currentTimeMillis()}.mp4"
                val saved = MediaStoreExporter.saveVideoToGallery(context, outFile, fileName)
                projectRepo.recordExport(
                    projectId = state.projectId,
                    fileName = saved.fileName,
                    contentUri = saved.contentUri.toString(),
                    mediaType = "VIDEO",
                    resolutionLabel = resolution.label,
                    fps = fps.fps,
                    fileSizeBytes = saved.fileSizeBytes
                )
                projectRepo.saveVideoProject(state, isDraft = false)
                _exportState.value = ExportUiState.Success(saved)
            } catch (e: Exception) {
                _exportState.value = ExportUiState.Error(e.localizedMessage ?: "Video export failed.")
            } finally {
                cancelExportCallback = null
            }
        }
    }

    fun cancelExport() {
        cancelExportCallback?.invoke()
        cancelExportCallback = null
        _exportState.value = ExportUiState.Idle
    }

    fun resetExportState() {
        _exportState.value = ExportUiState.Idle
    }
}
