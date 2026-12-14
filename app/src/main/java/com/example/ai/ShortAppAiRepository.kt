package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.model.ColorAdjustments
import com.example.model.TextAlignMode
import com.example.model.TextAnimationType
import com.example.model.TextFontStyle
import com.example.model.TextLayerItem
import com.example.model.VideoEffectType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

data class AiStyleRecipe(
    val title: String,
    val summary: String,
    val effect: VideoEffectType,
    val intensity: Float,
    val adjustments: ColorAdjustments
)

class ShortAppAiRepository {

    companion object {
        private const val TAG = "ShortAppAiRepo"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val IMAGE_TIMEOUT_MS = 60_000L
        private const val MAX_INLINE_MEDIA_BYTES = 18 * 1024 * 1024
    }

    private val transientHttpRegex = Regex("\\b(?:429|503|504)\\b")
    private val nonTransientHttpRegex = Regex("\\b(?:400|401|403)\\b")
    private val transientPhrases = listOf(
        "unavailable", "overloaded", "high demand", "resource exhausted",
        "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
    )

    private val captionSchema = Schema.obj(
        properties = mapOf(
            "captions" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "startMs" to Schema.integer(description = "Caption start time in milliseconds"),
                        "durationMs" to Schema.integer(description = "Caption display duration in milliseconds"),
                        "text" to Schema.string(description = "Short punchy subtitle phrase"),
                        "highlightWordIndex" to Schema.integer(description = "0-based index of key word to highlight")
                    )
                ),
                description = "Timed subtitle segments"
            )
        )
    )

    private val styleRecipeSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Creative look name"),
            "summary" to Schema.string(description = "Brief explanation of the color/FX grade"),
            "effect" to Schema.enumeration(
                values = VideoEffectType.entries.map { it.name },
                description = "Closest VideoEffectType"
            ),
            "intensity" to Schema.double(description = "Effect intensity from 0.2 to 0.95"),
            "brightness" to Schema.double(description = "Brightness -0.4 to 0.4"),
            "contrast" to Schema.double(description = "Contrast 0.7 to 1.6"),
            "saturation" to Schema.double(description = "Saturation 0.0 to 1.8"),
            "temperature" to Schema.double(description = "Temperature -0.5 to 0.5"),
            "tint" to Schema.double(description = "Tint -0.4 to 0.4"),
            "sharpness" to Schema.double(description = "Sharpness 0.0 to 0.8"),
            "vignette" to Schema.double(description = "Vignette 0.0 to 0.7")
        )
    )

    private fun captionConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = captionSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private fun styleConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = styleRecipeSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryCaptionModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = captionConfig(ThinkingLevel.LOW))
    }
    private val fallbackCaptionModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = captionConfig(ThinkingLevel.MINIMAL))
    }

    private val primaryStyleModel by lazy {
        Firebase.ai.generativeModel("gemini-4-hydrogen", generationConfig = styleConfig(ThinkingLevel.LOW))
    }
    private val fallbackStyleModel by lazy {
        Firebase.ai.generativeModel("gemini-3.5-flash-lite", generationConfig = styleConfig(ThinkingLevel.MINIMAL))
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            }
        )
    }
    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            }
        )
    }

    private val imageGenModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || nonTransientHttpRegex.containsMatchIn(msg)) return false
            return transientHttpRegex.containsMatchIn(msg) || transientPhrases.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; failing over to gemini-3.5-flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun generateImage(prompt: String): Bitmap = withContext(Dispatchers.IO) {
        withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(prompt)
            val part = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            part?.image ?: throw IllegalStateException("AI model did not return an image. Check Firebase Blaze plan or try another prompt.")
        }
    }

    suspend fun editPhotoWithAi(inputBitmap: Bitmap, instruction: String): Bitmap = withContext(Dispatchers.IO) {
        val scaled = downscaleForInlinePayload(inputBitmap, 1280)
        withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageGenModel.generateContent(
                content {
                    image(scaled)
                    text(instruction)
                }
            )
            val part = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            part?.image ?: throw IllegalStateException("AI image editor returned no image. Ensure Firebase Blaze billing is active for Nano Banana.")
        }
    }

    suspend fun generateAutoCaptionsFromAudio(
        context: Context,
        audioUri: Uri,
        mimeType: String = "audio/mp4"
    ): List<TextLayerItem> = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(audioUri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("Unable to read audio file for caption transcription.")
        require(bytes.size <= MAX_INLINE_MEDIA_BYTES) {
            "Audio clip exceeds 18 MB inline limit. Trim or split the clip first."
        }
        val prompt = content {
            inlineData(bytes, mimeType)
            text(
                "Transcribe the spoken words or vocal sounds in this audio into short, punchy social-video subtitle phrases. " +
                    "Return accurate startMs, durationMs, text (max 6 words per line), and highlightWordIndex."
            )
        }
        val jsonStr = runWithFallback(primaryCaptionModel, fallbackCaptionModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Caption model returned an empty response.")
        val arr = JSONObject(jsonStr).getJSONArray("captions")
        val list = mutableListOf<TextLayerItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            list += TextLayerItem(
                id = UUID.randomUUID().toString(),
                text = obj.getString("text"),
                startTimeMs = obj.optLong("startMs", i * 2500L).coerceAtLeast(0L),
                durationMs = obj.optLong("durationMs", 2400L).coerceIn(600L, 8000L),
                xFraction = 0.5f,
                yFraction = 0.80f,
                fontSizeSp = 22f,
                fontStyle = TextFontStyle.STUDIO_DISPLAY,
                textColorHex = 0xFFFFFFFF,
                backgroundColorHex = 0xBB0D0F18,
                outlineColorHex = 0xFF000000,
                outlineWidth = 1.5f,
                hasShadow = true,
                alignMode = TextAlignMode.CENTER,
                animation = TextAnimationType.KARAOKE,
                isCaption = true,
                highlightWordIndex = obj.optInt("highlightWordIndex", 0)
            )
        }
        list
    }

    suspend fun analyzeFrameForVideoRecipe(
        frameBitmap: Bitmap,
        goalPrompt: String
    ): AiStyleRecipe = withContext(Dispatchers.IO) {
        val scaled = downscaleForInlinePayload(frameBitmap, 768)
        val prompt = content {
            image(scaled)
            text(
                "You are a professional colorist and VFX director for short-form video. " +
                    "Analyze this video frame and create a look matching the user's goal: \"$goalPrompt\"."
            )
        }
        val jsonStr = runWithFallback(primaryStyleModel, fallbackStyleModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString()
        }
        if (jsonStr.isBlank()) throw IllegalStateException("Style model returned an empty response.")
        val json = JSONObject(jsonStr)
        val effectName = json.optString("effect", VideoEffectType.CINEMATIC.name)
        val effect = runCatching { VideoEffectType.valueOf(effectName) }.getOrDefault(VideoEffectType.CINEMATIC)
        AiStyleRecipe(
            title = json.optString("title", "AI Studio Grade"),
            summary = json.optString("summary", "Balanced tone & cinematic contrast"),
            effect = effect,
            intensity = json.optDouble("intensity", 0.65).toFloat().coerceIn(0.1f, 1f),
            adjustments = ColorAdjustments(
                brightness = json.optDouble("brightness", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                contrast = json.optDouble("contrast", 1.1).toFloat().coerceIn(0.5f, 1.8f),
                saturation = json.optDouble("saturation", 1.1).toFloat().coerceIn(0f, 2f),
                temperature = json.optDouble("temperature", 0.0).toFloat().coerceIn(-0.6f, 0.6f),
                tint = json.optDouble("tint", 0.0).toFloat().coerceIn(-0.5f, 0.5f),
                sharpness = json.optDouble("sharpness", 0.25).toFloat().coerceIn(0f, 1f),
                vignette = json.optDouble("vignette", 0.2).toFloat().coerceIn(0f, 0.9f)
            )
        )
    }

    suspend fun refineVoiceoverScript(topicOrDraft: String, tone: String): String = withContext(Dispatchers.IO) {
        val prompt = "Write a concise, engaging 2-sentence voiceover script for a short-form video about: \"$topicOrDraft\". " +
            "Tone: $tone. Output only the spoken voiceover text with no stage directions."
        val text = runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString().trim()
        }
        if (text.isBlank()) throw IllegalStateException("AI script generator returned empty text.")
        text
    }

    private fun downscaleForInlinePayload(bmp: Bitmap, maxEdge: Int): Bitmap {
        val maxDim = maxOf(bmp.width, bmp.height)
        if (maxDim <= maxEdge) return bmp
        val ratio = maxEdge.toFloat() / maxDim
        return Bitmap.createScaledBitmap(
            bmp,
            (bmp.width * ratio).toInt().coerceAtLeast(64),
            (bmp.height * ratio).toInt().coerceAtLeast(64),
            true
        )
    }
}
