package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.AspectRatioOption
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.model.OverlayMaskShape
import com.example.model.VideoClipItem
import com.example.model.VideoEffectType
import com.example.model.VideoProjectState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class VideoMetadataInfo(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int
)

object VideoProcessingEngine {
    private const val TAG = "VideoProcessingEngine"

    suspend fun inspectMedia(context: Context, uri: Uri, isImage: Boolean): VideoMetadataInfo =
        withContext(Dispatchers.IO) {
            if (isImage) {
                return@withContext VideoMetadataInfo(5000L, 1080, 1920, 0)
            }
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L
                val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1080
                val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1920
                val rot = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
                VideoMetadataInfo(dur.coerceAtLeast(500L), w, h, rot)
            } catch (_: Exception) {
                VideoMetadataInfo(5000L, 1080, 1920, 0)
            } finally {
                runCatching { mmr.release() }
            }
        }

    suspend fun extractClipThumbnails(
        context: Context,
        uri: Uri,
        isImage: Boolean,
        durationMs: Long,
        count: Int = 5
    ): List<String> = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "clip_thumbs").apply { mkdirs() }
        val paths = mutableListOf<String>()
        if (isImage) {
            val bmp = PhotoEngine.decodeSampledBitmapSync(context, uri, 256) ?: return@withContext emptyList()
            val f = File(dir, "thumb_${UUID.randomUUID().toString().take(8)}.jpg")
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 75, it) }
            bmp.recycle()
            return@withContext listOf(f.absolutePath)
        }

        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, uri)
            val safeDur = durationMs.coerceAtLeast(1000L)
            for (i in 0 until count) {
                val timeUs = ((i + 0.5f) / count * safeDur * 1000f).toLong()
                val raw = mmr.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val scaled = Bitmap.createScaledBitmap(raw, 160, 90, true)
                    if (scaled != raw) raw.recycle()
                    val f = File(dir, "thumb_${UUID.randomUUID().toString().take(8)}.jpg")
                    FileOutputStream(f).use { scaled.compress(Bitmap.CompressFormat.JPEG, 75, it) }
                    scaled.recycle()
                    paths += f.absolutePath
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Thumbnail extraction failed", e)
        } finally {
            runCatching { mmr.release() }
        }
        paths
    }

    suspend fun extractSingleFrame(context: Context, uri: Uri, timeMs: Long): Bitmap? =
        withContext(Dispatchers.IO) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                mmr.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { mmr.release() }
            }
        }

    /**
     * Reverses a video segment into an actual reversed MP4 file using MediaMetadataRetriever + AVC MediaCodec + MediaMuxer.
     */
    suspend fun reverseClipToMp4(
        context: Context,
        clip: VideoClipItem,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val outDir = File(context.cacheDir, "reversed_clips").apply { mkdirs() }
        val outFile = File(outDir, "rev_${clip.id.take(8)}_${System.currentTimeMillis()}.mp4")
        val mmr = MediaMetadataRetriever()
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null

        try {
            mmr.setDataSource(context, Uri.parse(clip.uri))
            val fps = 15
            val startMs = clip.trimStartMs
            val endMs = clip.trimEndMs.coerceAtLeast(startMs + 500L)
            val spanMs = (endMs - startMs).coerceAtMost(20_000L) // cap single-clip reverse to 20s for speed
            val frameCount = ((spanMs / 1000.0) * fps).toInt().coerceIn(8, 300)

            val firstFrame = mmr.getFrameAtTime(endMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: throw IllegalStateException("Could not decode video frames for reversal.")
            val encW = ((firstFrame.width.coerceAtMost(720)) / 16) * 16
            val encH = ((firstFrame.height.coerceAtMost(1280)) / 16) * 16
            firstFrame.recycle()

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW.coerceAtLeast(256), encH.coerceAtLeast(256)).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 2_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC).apply {
                configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            }
            val inputSurface = encoder.createInputSurface()
            encoder.start()
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            var trackIndex = -1
            var muxerStarted = false
            val bufferInfo = MediaCodec.BufferInfo()
            val frameDurationUs = 1_000_000L / fps

            fun drainEncoder(endOfStream: Boolean) {
                if (endOfStream) encoder.signalEndOfInputStream()
                while (true) {
                    val idx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                    if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!endOfStream) break
                    } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        trackIndex = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    } else if (idx >= 0) {
                        val data = encoder.getOutputBuffer(idx)
                        if (data != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                            data.position(bufferInfo.offset)
                            data.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, data, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(idx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }

            for (i in 0 until frameCount) {
                val srcMs = endMs - ((i.toFloat() / (frameCount - 1).coerceAtLeast(1)) * spanMs).toLong()
                val bmp = mmr.getFrameAtTime(srcMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (bmp != null) {
                    val canvas = inputSurface.lockCanvas(null)
                    canvas.drawColor(Color.BLACK)
                    canvas.drawBitmap(bmp, null, RectF(0f, 0f, encW.toFloat(), encH.toFloat()), null)
                    inputSurface.unlockCanvasAndPost(canvas)
                    bmp.recycle()
                }
                drainEncoder(false)
                onProgress((i + 1).toFloat() / frameCount)
            }
            drainEncoder(true)
            outFile
        } finally {
            runCatching { mmr.release() }
            runCatching { encoder?.stop(); encoder?.release() }
            runCatching { muxer?.stop(); muxer?.release() }
        }
    }

    @OptIn(UnstableApi::class)
    fun resolveOutputDimensions(
        aspectRatio: AspectRatioOption,
        customWidth: Int,
        customHeight: Int,
        resolution: ExportResolution
    ): Pair<Int, Int> {
        val shortEdge = resolution.shortEdge
        val (rw, rh) = if (aspectRatio == AspectRatioOption.CUSTOM) {
            customWidth.coerceIn(320, 4096) to customHeight.coerceIn(320, 4096)
        } else {
            aspectRatio.widthRatio to aspectRatio.heightRatio
        }
        val (w, h) = if (rw <= rh) {
            shortEdge to ((shortEdge.toFloat() / rw) * rh).toInt()
        } else {
            ((shortEdge.toFloat() / rh) * rw).toInt() to shortEdge
        }
        // Align to even multiples of 16 for MediaCodec compatibility
        return ((w / 16) * 16).coerceAtLeast(256) to ((h / 16) * 16).coerceAtLeast(256)
    }

    @OptIn(UnstableApi::class)
    suspend fun exportVideoProject(
        context: Context,
        project: VideoProjectState,
        resolution: ExportResolution,
        fps: ExportFps,
        quality: ExportQuality,
        customBitrateMbps: Int,
        onProgress: (Float) -> Unit,
        onRegisterCancel: (() -> Unit) -> Unit
    ): File = withContext(Dispatchers.Main) {
        require(project.clips.isNotEmpty()) { "Add at least one video or photo clip before exporting." }

        val (outW, outH) = resolveOutputDimensions(
            project.aspectRatio,
            project.customWidth,
            project.customHeight,
            resolution
        )

        val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(outDir, "shortapp_export_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        // Build global effects (Color Adjustments + FX + Overlay Bitmap for Text/Stickers/PIP/Vignette)
        val globalVideoEffects = mutableListOf<Effect>()
        globalVideoEffects += Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT)

        val colorEff = buildMedia3ColorEffects(project)
        globalVideoEffects += colorEff

        val compositeOverlay = renderExportOverlayBitmap(context, project, outW, outH)
        if (compositeOverlay != null) {
            globalVideoEffects += OverlayEffect(listOf(BitmapOverlay.createStaticBitmapOverlay(compositeOverlay)))
        }

        // Build primary video sequence
        val editedVideoClips = project.clips.map { clip ->
            val mediaSourceUri = if (clip.isReversed && !clip.reversedUri.isNullOrBlank()) {
                clip.reversedUri
            } else {
                clip.uri
            }
            val itemBuilder = MediaItem.Builder().setUri(Uri.parse(mediaSourceUri))
            if (clip.isImage) {
                itemBuilder.setImageDurationMs(clip.effectiveDurationMs.coerceAtLeast(1000L))
            } else {
                itemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(clip.trimEndMs.coerceAtLeast(clip.trimStartMs + 250L))
                        .build()
                )
            }

            val clipEffects = mutableListOf<Effect>()
            if (clip.cropLeft > 0.01f || clip.cropTop > 0.01f || clip.cropRight < 0.99f || clip.cropBottom < 0.99f) {
                val ndcLeft = clip.cropLeft * 2f - 1f
                val ndcRight = clip.cropRight * 2f - 1f
                val ndcTop = 1f - clip.cropTop * 2f
                val ndcBottom = 1f - clip.cropBottom * 2f
                clipEffects += Crop(ndcLeft, ndcRight, ndcBottom, ndcTop)
            }
            val sx = (if (clip.flipHorizontal) -1f else 1f) * clip.zoomScale.coerceIn(0.5f, 3f)
            val sy = (if (clip.flipVertical) -1f else 1f) * clip.zoomScale.coerceIn(0.5f, 3f)
            if (clip.rotationDegrees != 0f || sx != 1f || sy != 1f) {
                clipEffects += ScaleAndRotateTransformation.Builder()
                    .setRotationDegrees(clip.rotationDegrees)
                    .setScale(sx, sy)
                    .build()
            }

            val audioProcs = mutableListOf<androidx.media3.common.audio.AudioProcessor>()
            if (clip.speed != 1f && !clip.isImage) {
                val sonic = SonicAudioProcessor().apply {
                    setSpeed(clip.speed.coerceIn(0.25f, 4f))
                }
                audioProcs += sonic
            }

            EditedMediaItem.Builder(itemBuilder.build())
                .setRemoveAudio(clip.isMuted || clip.isImage)
                .apply {
                    if (clip.isImage) {
                        setFrameRate(fps.fps)
                    }
                }
                .setEffects(Effects(audioProcs, clipEffects + globalVideoEffects))
                .build()
        }

        val videoSequence = EditedMediaItemSequence.withAudioAndVideoFrom(editedVideoClips)
        val sequences = mutableListOf(videoSequence)

        // Add additional audio track if present
        val primaryAudio = project.audioTracks.firstOrNull()
        if (primaryAudio != null) {
            val audioItem = MediaItem.Builder()
                .setUri(Uri.parse(primaryAudio.uri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(primaryAudio.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(primaryAudio.trimEndMs.coerceAtLeast(primaryAudio.trimStartMs + 250L))
                        .build()
                )
                .build()
            val audioEdited = EditedMediaItem.Builder(audioItem).build()
            val audioSeq = EditedMediaItemSequence.withAudioFrom(listOf(audioEdited))
                .buildUpon()
                .setIsLooping(false)
                .build()
            sequences += audioSeq
        }

        val composition = Composition.Builder(sequences).build()

        suspendCancellableCoroutine<File> { cont ->
            val handler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var finished = false
            var transformerRef: Transformer? = null

            val pollRunnable = object : Runnable {
                override fun run() {
                    if (finished) return
                    val t = transformerRef ?: return
                    val state = t.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    if (!finished && state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        handler.postDelayed(this, 250L)
                    }
                }
            }

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    finished = true
                    handler.removeCallbacks(pollRunnable)
                    compositeOverlay?.recycle()
                    onProgress(1f)
                    if (cont.isActive) cont.resume(outFile)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exception: ExportException
                ) {
                    finished = true
                    handler.removeCallbacks(pollRunnable)
                    compositeOverlay?.recycle()
                    Log.e(TAG, "Transformer export failed", exception)
                    if (cont.isActive) cont.resumeWithException(exception)
                }
            }

            val bitrateBps = (if (quality == ExportQuality.CUSTOM) customBitrateMbps else quality.bitrateMbps) * 1_000_000
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .addListener(listener)
                .build()
            transformerRef = transformer

            onRegisterCancel {
                finished = true
                handler.removeCallbacks(pollRunnable)
                runCatching { transformer.cancel() }
                compositeOverlay?.recycle()
            }

            cont.invokeOnCancellation {
                finished = true
                handler.removeCallbacks(pollRunnable)
                runCatching { transformer.cancel() }
                compositeOverlay?.recycle()
            }

            Log.d(TAG, "Starting Media3 export ${outW}x${outH} @ ${fps.fps}fps (${bitrateBps}bps)")
            transformer.start(composition, outFile.absolutePath)
            handler.postDelayed(pollRunnable, 200L)
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildMedia3ColorEffects(project: VideoProjectState): List<Effect> {
        val effects = mutableListOf<Effect>()
        val adj = project.colorAdjustments
        val intensity = project.effectIntensity.coerceIn(0f, 1f)

        // Base color adjustments
        val contrastDelta = (adj.contrast - 1f).coerceIn(-0.9f, 0.9f)
        if (kotlin.math.abs(contrastDelta) > 0.02f) {
            effects += Contrast(contrastDelta)
        }
        val satDelta = ((adj.saturation - 1f) * 100f).coerceIn(-100f, 100f)
        val lightDelta = ((adj.brightness + adj.exposure * 0.5f) * 60f).coerceIn(-80f, 80f)
        if (kotlin.math.abs(satDelta) > 1f || kotlin.math.abs(lightDelta) > 1f) {
            effects += HslAdjustment.Builder()
                .adjustSaturation(satDelta)
                .adjustLightness(lightDelta)
                .build()
        }
        val rScale = (1f + adj.temperature * 0.25f + adj.tint * 0.1f).coerceIn(0.3f, 2f)
        val gScale = (1f - adj.tint * 0.15f).coerceIn(0.3f, 2f)
        val bScale = (1f - adj.temperature * 0.25f + adj.tint * 0.1f).coerceIn(0.3f, 2f)
        if (rScale != 1f || gScale != 1f || bScale != 1f) {
            effects += RgbAdjustment.Builder()
                .setRedScale(rScale)
                .setGreenScale(gScale)
                .setBlueScale(bScale)
                .build()
        }

        // Stylized FX mapping to real Media3 color/tonal shaders
        when (project.activeEffect) {
            VideoEffectType.NONE -> Unit
            VideoEffectType.RETRO, VideoEffectType.OLD_TV -> {
                effects += RgbAdjustment.Builder()
                    .setRedScale(1f + 0.18f * intensity)
                    .setGreenScale(1f + 0.05f * intensity)
                    .setBlueScale(1f - 0.25f * intensity)
                    .build()
                effects += Contrast(0.15f * intensity)
            }
            VideoEffectType.CINEMATIC -> {
                effects += Contrast(0.28f * intensity)
                effects += HslAdjustment.Builder().adjustSaturation(-18f * intensity).build()
                effects += RgbAdjustment.Builder()
                    .setRedScale(1f + 0.08f * intensity)
                    .setBlueScale(1f + 0.14f * intensity)
                    .build()
            }
            VideoEffectType.RGB_SPLIT, VideoEffectType.GLITCH -> {
                effects += Contrast(0.22f * intensity)
                effects += HslAdjustment.Builder().adjustSaturation(35f * intensity).build()
            }
            VideoEffectType.VHS, VideoEffectType.FADE -> {
                effects += Contrast(-0.22f * intensity)
                effects += HslAdjustment.Builder().adjustSaturation(-24f * intensity).adjustLightness(10f * intensity).build()
            }
            VideoEffectType.COLOR_POP -> {
                effects += HslAdjustment.Builder().adjustSaturation(55f * intensity).build()
            }
            else -> {
                effects += Contrast(0.1f * intensity)
            }
        }
        return effects
    }

    private fun renderExportOverlayBitmap(
        context: Context,
        project: VideoProjectState,
        width: Int,
        height: Int
    ): Bitmap? {
        val hasOverlays = project.textLayers.isNotEmpty() ||
            project.stickerLayers.isNotEmpty() ||
            project.pipOverlays.isNotEmpty() ||
            project.colorAdjustments.vignette > 0.02f ||
            project.activeEffect in setOf(VideoEffectType.VHS, VideoEffectType.OLD_TV, VideoEffectType.LIGHT_LEAK, VideoEffectType.WEATHER_RAIN)

        if (!hasOverlays) return null

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Draw image PIPs onto export composite
        project.pipOverlays.filter { !it.isVideo }.forEach { pip ->
            val pipBmp = PhotoEngine.decodeSampledBitmapSync(context, Uri.parse(pip.uri), 640)
            if (pipBmp != null) {
                canvas.save()
                val pw = pip.widthFraction * width
                val ph = pw * (pipBmp.height.toFloat() / pipBmp.width.coerceAtLeast(1))
                val cx = pip.xFraction * width
                val cy = pip.yFraction * height
                canvas.translate(cx, cy)
                canvas.rotate(pip.rotationDegrees)
                val rect = RectF(-pw / 2f, -ph / 2f, pw / 2f, ph / 2f)
                val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    alpha = (pip.opacity.coerceIn(0f, 1f) * 255).toInt()
                }
                if (pip.maskShape == OverlayMaskShape.CIRCLE) {
                    val path = android.graphics.Path().apply { addOval(rect, android.graphics.Path.Direction.CW) }
                    canvas.clipPath(path)
                } else if (pip.maskShape == OverlayMaskShape.ROUNDED) {
                    val path = android.graphics.Path().apply { addRoundRect(rect, 20f, 20f, android.graphics.Path.Direction.CW) }
                    canvas.clipPath(path)
                }
                canvas.drawBitmap(pipBmp, null, rect, p)
                pipBmp.recycle()
                canvas.restore()
            }
        }

        // Subtle scanlines / light leak / rain overlay for stylized FX
        val fxAlpha = (project.effectIntensity * 90).toInt().coerceIn(15, 110)
        when (project.activeEffect) {
            VideoEffectType.VHS, VideoEffectType.OLD_TV -> {
                val linePaint = Paint().apply { color = Color.argb(fxAlpha, 0, 0, 0); strokeWidth = 2f }
                var y = 0f
                while (y < height) {
                    canvas.drawLine(0f, y, width.toFloat(), y, linePaint)
                    y += 8f
                }
            }
            VideoEffectType.LIGHT_LEAK -> {
                val leakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        width * 0.15f, height * 0.2f, width * 0.7f,
                        intArrayOf(Color.argb(fxAlpha + 40, 255, 95, 60), Color.TRANSPARENT),
                        null, android.graphics.Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), leakPaint)
            }
            VideoEffectType.WEATHER_RAIN -> {
                val rainPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(fxAlpha + 30, 210, 235, 255)
                    strokeWidth = 2.5f
                }
                for (i in 0 until 75) {
                    val rx = ((i * 197) % width).toFloat()
                    val ry = ((i * 313) % height).toFloat()
                    canvas.drawLine(rx, ry, rx - 12f, ry + 42f, rainPaint)
                }
            }
            else -> Unit
        }

        // Vignette
        if (project.colorAdjustments.vignette > 0.02f) {
            val vAlpha = (project.colorAdjustments.vignette.coerceIn(0f, 1f) * 200).toInt()
            val vPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.RadialGradient(
                    width / 2f, height / 2f, maxOf(width, height) * 0.65f,
                    intArrayOf(0x00000000, 0x00000000, (vAlpha shl 24)),
                    floatArrayOf(0f, 0.5f, 1f), android.graphics.Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), vPaint)
        }

        PhotoEngine.drawStickersOnCanvas(context, canvas, width, height, project.stickerLayers)
        PhotoEngine.drawTextLayersOnCanvas(context, canvas, width, height, project.textLayers)
        return bmp
    }
}
