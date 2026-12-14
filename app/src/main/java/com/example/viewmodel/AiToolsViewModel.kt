package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiStyleRecipe
import com.example.ai.ShortAppAiRepository
import com.example.data.local.ProjectRepository
import com.example.data.local.SettingsRepository
import com.example.media.AudioLibraryEngine
import com.example.media.MediaStoreExporter
import com.example.media.PhotoEngine
import com.example.media.VideoProcessingEngine
import com.example.model.AudioSourceType
import com.example.model.AudioTrackItem
import com.example.model.TextLayerItem
import com.example.model.VideoClipItem
import com.example.model.VideoProjectState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class AiToolKind(val title: String, val subtitle: String, val badge: String) {
    IMAGE_GEN("AI Image Generation", "Create studio artwork from text", "Nano Banana"),
    BG_REMOVER("AI Background Remover", "Isolate foreground subjects cleanly", "Cutout"),
    BG_REPLACE("AI Background Replacement", "Place subject into a new scene", "Scene Swap"),
    PHOTO_ENHANCER("AI Photo Enhancer", "Boost clarity, lighting & dynamic range", "DSLR"),
    AI_RETOUCH("AI Retouch", "Natural portrait skin & eye polish", "Portrait"),
    OBJECT_REMOVER("AI Object Remover", "Erase unwanted objects by prompt", "Inpaint"),
    AI_CUTOUT("AI Cutout", "Create clean isolated subject cutouts", "Sticker"),
    AUTO_CAPTIONS("AI Auto Captions", "Transcribe video/audio into subtitles", "Gemini"),
    AI_TTS("AI Text to Speech", "Generate natural spoken WAV voiceover", "Voice"),
    VOICE_TOOLS("AI Voice Tools", "Rewrite script tone & preview voice", "Studio"),
    VIDEO_EFFECTS("AI Video Effects", "Analyze video frame for FX grade", "VFX"),
    VIDEO_ENHANCER("AI Video Enhancer", "Auto-optimize video exposure & sharpness", "Grade")
}

sealed interface AiToolResultState {
    data object Idle : AiToolResultState
    data class Loading(val label: String) : AiToolResultState
    data class ImageSuccess(val bitmap: Bitmap, val title: String) : AiToolResultState
    data class CaptionsSuccess(val captions: List<TextLayerItem>) : AiToolResultState
    data class AudioSuccess(val file: File, val scriptText: String) : AiToolResultState
    data class VideoRecipeSuccess(val recipe: AiStyleRecipe, val sourceVideoUri: Uri) : AiToolResultState
    data class Error(val message: String) : AiToolResultState
}

class AiToolsViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val aiRepo = ShortAppAiRepository()
    private val settingsRepo = SettingsRepository(context)
    private val projectRepo = ProjectRepository(context)

    private val _selectedTool = MutableStateFlow(AiToolKind.IMAGE_GEN)
    val selectedTool: StateFlow<AiToolKind> = _selectedTool.asStateFlow()

    private val _resultState = MutableStateFlow<AiToolResultState>(AiToolResultState.Idle)
    val resultState: StateFlow<AiToolResultState> = _resultState.asStateFlow()

    private val _selectedPhotoUri = MutableStateFlow<Uri?>(null)
    val selectedPhotoUri: StateFlow<Uri?> = _selectedPhotoUri.asStateFlow()

    private val _selectedVideoUri = MutableStateFlow<Uri?>(null)
    val selectedVideoUri: StateFlow<Uri?> = _selectedVideoUri.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun selectTool(tool: AiToolKind) {
        _selectedTool.value = tool
        _resultState.value = AiToolResultState.Idle
    }

    fun setPhotoUri(uri: Uri?) { _selectedPhotoUri.value = uri }
    fun setVideoUri(uri: Uri?) { _selectedVideoUri.value = uri }
    fun clearToast() { _toastMessage.value = null }

    private suspend fun checkQuotaOrThrow() {
        val prefs = settingsRepo.preferences.first()
        if (prefs.aiCallsToday >= prefs.dailyAiQuota) {
            throw IllegalStateException("Daily free usage limit reached (${prefs.dailyAiQuota} AI requests/day). Try again tomorrow.")
        }
    }

    fun runImageGeneration(prompt: String) {
        if (prompt.isBlank()) {
            _resultState.value = AiToolResultState.Error("Enter a prompt to generate an image.")
            return
        }
        viewModelScope.launch {
            _resultState.value = AiToolResultState.Loading("Generating image with Gemini Nano Banana...")
            try {
                checkQuotaOrThrow()
                val bmp = aiRepo.generateImage(prompt.trim())
                settingsRepo.recordAiUsage()
                _resultState.value = AiToolResultState.ImageSuccess(bmp, "Generated Artwork")
            } catch (e: TimeoutCancellationException) {
                _resultState.value = AiToolResultState.Error("Image generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiToolsVM", "Image gen failed", e)
                _resultState.value = AiToolResultState.Error(e.localizedMessage ?: "AI image generation failed.")
            }
        }
    }

    fun runPhotoAiTool(tool: AiToolKind, extraPrompt: String) {
        val uri = _selectedPhotoUri.value
        if (uri == null) {
            _resultState.value = AiToolResultState.Error("Select a photo first.")
            return
        }
        val instruction = when (tool) {
            AiToolKind.BG_REMOVER, AiToolKind.AI_CUTOUT ->
                "Isolate the primary subject cleanly with sharp edges and place it on a pure solid white #FFFFFF background."
            AiToolKind.BG_REPLACE -> {
                if (extraPrompt.isBlank()) {
                    _resultState.value = AiToolResultState.Error("Describe the new background scene.")
                    return
                }
                "Keep the foreground subject completely intact and replace the background seamlessly with: $extraPrompt"
            }
            AiToolKind.PHOTO_ENHANCER ->
                "Enhance photo resolution clarity, lighting balance, natural dynamic range, and crisp studio detail."
            AiToolKind.AI_RETOUCH ->
                "Apply subtle professional portrait retouching: smooth blemishes naturally, brighten eyes, preserve authentic texture."
            AiToolKind.OBJECT_REMOVER -> {
                if (extraPrompt.isBlank()) {
                    _resultState.value = AiToolResultState.Error("Specify which object to remove.")
                    return
                }
                "Cleanly remove '$extraPrompt' from the photo and reconstruct the background naturally."
            }
            else -> extraPrompt
        }

        viewModelScope.launch {
            _resultState.value = AiToolResultState.Loading("Running ${tool.title}...")
            try {
                checkQuotaOrThrow()
                val input = PhotoEngine.decodeSampledBitmapSync(context, uri, 1280)
                    ?: throw IllegalStateException("Could not decode selected photo.")
                val output = aiRepo.editPhotoWithAi(input, instruction)
                input.recycle()
                settingsRepo.recordAiUsage()
                _resultState.value = AiToolResultState.ImageSuccess(output, tool.title)
            } catch (e: TimeoutCancellationException) {
                _resultState.value = AiToolResultState.Error("AI processing timed out. Please retry.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiToolsVM", "Photo AI failed", e)
                _resultState.value = AiToolResultState.Error(e.localizedMessage ?: "${tool.title} failed.")
            }
        }
    }

    fun runAutoCaptions() {
        val videoUri = _selectedVideoUri.value
        if (videoUri == null) {
            _resultState.value = AiToolResultState.Error("Select a video clip with speech first.")
            return
        }
        viewModelScope.launch {
            _resultState.value = AiToolResultState.Loading("Extracting audio & transcribing with Gemini...")
            try {
                checkQuotaOrThrow()
                val extracted = AudioLibraryEngine.extractAudioFromVideo(context, videoUri)
                    ?: throw IllegalStateException("No audio track found in the selected video.")
                val captions = aiRepo.generateAutoCaptionsFromAudio(context, Uri.fromFile(extracted.first), "audio/mp4")
                settingsRepo.recordAiUsage()
                _resultState.value = AiToolResultState.CaptionsSuccess(captions)
            } catch (e: TimeoutCancellationException) {
                _resultState.value = AiToolResultState.Error("Caption transcription timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiToolsVM", "Auto captions failed", e)
                _resultState.value = AiToolResultState.Error(e.localizedMessage ?: "Auto captions failed.")
            }
        }
    }

    fun runTtsAndVoiceTool(textOrTopic: String, tone: String, pitch: Float, speed: Float, rewriteWithGemini: Boolean) {
        if (textOrTopic.isBlank()) {
            _resultState.value = AiToolResultState.Error("Enter text or a topic for the voiceover.")
            return
        }
        viewModelScope.launch {
            _resultState.value = AiToolResultState.Loading(if (rewriteWithGemini) "Writing script & synthesizing voice..." else "Synthesizing speech audio...")
            try {
                val finalScript = if (rewriteWithGemini) {
                    checkQuotaOrThrow()
                    val s = aiRepo.refineVoiceoverScript(textOrTopic.trim(), tone)
                    settingsRepo.recordAiUsage()
                    s
                } else textOrTopic.trim()

                val wav = AudioLibraryEngine.synthesizeTtsToWav(context, finalScript, pitch, speed)
                    ?: throw IllegalStateException("Android Text-to-Speech engine could not synthesize audio on this device.")
                _resultState.value = AiToolResultState.AudioSuccess(wav, finalScript)
            } catch (e: TimeoutCancellationException) {
                _resultState.value = AiToolResultState.Error("AI voice request timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiToolsVM", "TTS failed", e)
                _resultState.value = AiToolResultState.Error(e.localizedMessage ?: "Voice generation failed.")
            }
        }
    }

    fun runVideoAiAnalysis(tool: AiToolKind, goalPrompt: String) {
        val videoUri = _selectedVideoUri.value
        if (videoUri == null) {
            _resultState.value = AiToolResultState.Error("Select a video clip first.")
            return
        }
        val prompt = if (tool == AiToolKind.VIDEO_ENHANCER) {
            "Enhance overall clarity, balanced exposure, crisp contrast, natural color vibrancy, and subtle sharpness."
        } else {
            goalPrompt.ifBlank { "Dramatic cinematic look with rich contrast and filmic glow" }
        }
        viewModelScope.launch {
            _resultState.value = AiToolResultState.Loading("Analyzing video frame with Gemini...")
            try {
                checkQuotaOrThrow()
                val frame = VideoProcessingEngine.extractSingleFrame(context, videoUri, 1000L)
                    ?: throw IllegalStateException("Could not sample frame from the selected video.")
                val recipe = aiRepo.analyzeFrameForVideoRecipe(frame, prompt)
                frame.recycle()
                settingsRepo.recordAiUsage()
                _resultState.value = AiToolResultState.VideoRecipeSuccess(recipe, videoUri)
            } catch (e: TimeoutCancellationException) {
                _resultState.value = AiToolResultState.Error("Video analysis timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("AiToolsVM", "Video AI failed", e)
                _resultState.value = AiToolResultState.Error(e.localizedMessage ?: "Video AI analysis failed.")
            }
        }
    }

    fun saveResultBitmapToGallery(bitmap: Bitmap) {
        viewModelScope.launch {
            try {
                val res = MediaStoreExporter.saveBitmapToGallery(
                    context, bitmap, "ShortApp_AI_${System.currentTimeMillis()}.png", asPng = true
                )
                _toastMessage.value = "Saved to ${res.displayPath}"
            } catch (e: Exception) {
                _toastMessage.value = e.localizedMessage ?: "Failed to save image."
            }
        }
    }

    suspend fun createVideoProjectWithAiCaptions(captions: List<TextLayerItem>): String? {
        val videoUri = _selectedVideoUri.value ?: return null
        val meta = VideoProcessingEngine.inspectMedia(context, videoUri, false)
        val thumbs = VideoProcessingEngine.extractClipThumbnails(context, videoUri, false, meta.durationMs)
        val id = UUID.randomUUID().toString()
        val project = VideoProjectState(
            projectId = id,
            title = "AI Captioned Video",
            clips = listOf(
                VideoClipItem(
                    id = UUID.randomUUID().toString(),
                    uri = videoUri.toString(),
                    displayName = "Clip 1",
                    originalDurationMs = meta.durationMs,
                    thumbnailPaths = thumbs
                )
            ),
            textLayers = captions
        )
        projectRepo.saveVideoProject(project, isDraft = true)
        return id
    }

    suspend fun createVideoProjectWithAiRecipe(recipe: AiStyleRecipe, videoUri: Uri): String {
        val meta = VideoProcessingEngine.inspectMedia(context, videoUri, false)
        val thumbs = VideoProcessingEngine.extractClipThumbnails(context, videoUri, false, meta.durationMs)
        val id = UUID.randomUUID().toString()
        val project = VideoProjectState(
            projectId = id,
            title = recipe.title,
            clips = listOf(
                VideoClipItem(
                    id = UUID.randomUUID().toString(),
                    uri = videoUri.toString(),
                    displayName = "Clip 1",
                    originalDurationMs = meta.durationMs,
                    thumbnailPaths = thumbs
                )
            ),
            activeEffect = recipe.effect,
            effectIntensity = recipe.intensity,
            colorAdjustments = recipe.adjustments,
            activeFilterPreset = recipe.title
        )
        projectRepo.saveVideoProject(project, isDraft = true)
        return id
    }

    suspend fun createPhotoProjectFromBitmap(bitmap: Bitmap, title: String): String {
        val file = PhotoEngine.saveTempProcessedBitmap(context, bitmap)
        val id = UUID.randomUUID().toString()
        projectRepo.savePhotoProject(
            com.example.model.PhotoProjectState(
                projectId = id,
                title = title,
                processedFilePath = file.absolutePath
            ),
            thumbnail = bitmap,
            isDraft = true
        )
        return id
    }

    suspend fun createVideoProjectWithVoiceover(audioFile: File, title: String): String {
        val dur = AudioLibraryEngine.getAudioDurationMs(context, Uri.fromFile(audioFile))
        val id = UUID.randomUUID().toString()
        val project = VideoProjectState(
            projectId = id,
            title = title,
            audioTracks = listOf(
                AudioTrackItem(
                    id = UUID.randomUUID().toString(),
                    title = "AI Voiceover",
                    uri = Uri.fromFile(audioFile).toString(),
                    sourceType = AudioSourceType.AI_TTS,
                    originalDurationMs = dur,
                    trimEndMs = dur,
                    waveformSamples = AudioLibraryEngine.computeWaveformSamples(context, Uri.fromFile(audioFile))
                )
            )
        )
        projectRepo.saveVideoProject(project, isDraft = true)
        return id
    }
}
