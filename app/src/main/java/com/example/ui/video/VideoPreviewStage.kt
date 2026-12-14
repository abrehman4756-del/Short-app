package com.example.ui.video

import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.example.media.PhotoEngine
import com.example.model.AspectRatioOption
import com.example.model.CanvasBackgroundType
import com.example.model.OverlayMaskShape
import com.example.model.StickerKind
import com.example.model.TextAlignMode
import com.example.model.TextFontStyle
import com.example.model.VideoClipItem
import com.example.model.VideoEffectType
import com.example.model.VideoProjectState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.OswaldFamily
import com.example.ui.theme.PacificoFamily
import com.example.ui.theme.PlayfairDisplayFamily
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.SpaceGroteskFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewStage(
    project: VideoProjectState,
    playheadMs: Long,
    isPlaying: Boolean,
    selectedTextId: String?,
    selectedStickerId: String?,
    onPlayheadTick: (Long) -> Unit,
    onPlaybackEnded: () -> Unit,
    onImportFirstMedia: () -> Unit,
    onMoveText: (String, Float, Float) -> Unit,
    onMoveSticker: (String, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val gifImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory())
                else add(GifDecoder.Factory())
            }
            .build()
    }

    // Active clip at playhead
    val activeSlot = remember(project.clips, playheadMs) {
        findClipAtPlayhead(project.clips, playheadMs)
    }

    // Primary ExoPlayer for video clip playback
    val videoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }
    // Secondary ExoPlayer for timeline audio track playback
    val audioPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            videoPlayer.release()
            audioPlayer.release()
        }
    }

    // Sync active video clip URI & trim into ExoPlayer
    val activeClip = activeSlot?.first
    LaunchedEffect(activeClip?.id, activeClip?.uri, activeClip?.isReversed, activeClip?.reversedUri, activeClip?.trimStartMs, activeClip?.trimEndMs) {
        if (activeClip != null && !activeClip.isImage) {
            val uriStr = if (activeClip.isReversed && !activeClip.reversedUri.isNullOrBlank()) {
                activeClip.reversedUri
            } else activeClip.uri
            val item = MediaItem.Builder()
                .setUri(Uri.parse(uriStr))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(activeClip.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(activeClip.trimEndMs.coerceAtLeast(activeClip.trimStartMs + 250L))
                        .build()
                )
                .build()
            videoPlayer.setMediaItem(item)
            videoPlayer.prepare()
            videoPlayer.volume = if (activeClip.isMuted) 0f else activeClip.volume
            videoPlayer.playbackParameters = PlaybackParameters(activeClip.speed.coerceIn(0.25f, 4f))
            if (isPlaying) videoPlayer.play()
        } else {
            videoPlayer.pause()
        }
    }

    // Update volume/speed dynamically
    LaunchedEffect(activeClip?.volume, activeClip?.isMuted, activeClip?.speed) {
        if (activeClip != null && !activeClip.isImage) {
            videoPlayer.volume = if (activeClip.isMuted) 0f else activeClip.volume
            videoPlayer.playbackParameters = PlaybackParameters(activeClip.speed.coerceIn(0.25f, 4f))
        }
    }

    // Sync timeline audio track
    val activeAudio = remember(project.audioTracks, playheadMs) {
        project.audioTracks.firstOrNull { track ->
            playheadMs >= track.startTimeMs && playheadMs < track.startTimeMs + track.effectiveDurationMs
        }
    }
    LaunchedEffect(activeAudio?.id, activeAudio?.uri, activeAudio?.trimStartMs, activeAudio?.trimEndMs) {
        if (activeAudio != null) {
            val item = MediaItem.Builder()
                .setUri(Uri.parse(activeAudio.uri))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(activeAudio.trimStartMs)
                        .setEndPositionMs(activeAudio.trimEndMs.coerceAtLeast(activeAudio.trimStartMs + 250L))
                        .build()
                )
                .build()
            audioPlayer.setMediaItem(item)
            audioPlayer.prepare()
            audioPlayer.volume = activeAudio.volume
            audioPlayer.playbackParameters = PlaybackParameters(
                activeAudio.voiceEffect.speed,
                activeAudio.voiceEffect.pitch
            )
            if (isPlaying) {
                audioPlayer.seekTo((playheadMs - activeAudio.startTimeMs).coerceAtLeast(0L))
                audioPlayer.play()
            }
        } else {
            audioPlayer.pause()
        }
    }

    LaunchedEffect(activeAudio?.volume, activeAudio?.voiceEffect) {
        if (activeAudio != null) {
            audioPlayer.volume = activeAudio.volume
            audioPlayer.playbackParameters = PlaybackParameters(
                activeAudio.voiceEffect.speed,
                activeAudio.voiceEffect.pitch
            )
        }
    }

    // Play/Pause loop driving playhead smoothly across multi-clip timeline
    LaunchedEffect(isPlaying, project.totalDurationMs) {
        if (isPlaying) {
            if (activeClip != null && !activeClip.isImage) {
                val localOffset = (playheadMs - (activeSlot?.second ?: 0L)).coerceAtLeast(0L)
                videoPlayer.seekTo((localOffset * activeClip.speed).toLong())
                videoPlayer.play()
            }
            if (activeAudio != null) {
                audioPlayer.seekTo((playheadMs - activeAudio.startTimeMs).coerceAtLeast(0L))
                audioPlayer.play()
            }
            val stepMs = 40L
            var cursor = playheadMs
            while (isPlaying) {
                delay(stepMs)
                cursor += stepMs
                if (cursor >= project.totalDurationMs) {
                    onPlayheadTick(0L)
                    onPlaybackEnded()
                    break
                } else {
                    onPlayheadTick(cursor)
                }
            }
        } else {
            videoPlayer.pause()
            audioPlayer.pause()
            if (activeClip != null && !activeClip.isImage) {
                val localOffset = (playheadMs - (activeSlot?.second ?: 0L)).coerceAtLeast(0L)
                videoPlayer.seekTo((localOffset * activeClip.speed).toLong())
            }
        }
    }

    val canvasRatio = when (project.aspectRatio) {
        AspectRatioOption.CUSTOM -> (project.customWidth.toFloat() / project.customHeight.coerceAtLeast(1)).coerceIn(0.4f, 2.2f)
        else -> project.aspectRatio.widthRatio.toFloat() / project.aspectRatio.heightRatio.toFloat()
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xFF07090F))
            .padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        val stageW = maxWidth
        val stageH = maxHeight
        val fitModifier = if (stageW / stageH > canvasRatio) {
            Modifier.height(stageH).aspectRatio(canvasRatio)
        } else {
            Modifier.fillMaxWidth().aspectRatio(canvasRatio)
        }

        Box(
            modifier = fitModifier
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (project.clips.isEmpty()) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "Import Video or Photos to Begin",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Button(onClick = onImportFirstMedia, shape = RoundedCornerShape(12.dp)) {
                        Text("Import Media")
                    }
                }
            } else {
                // Canvas Background
                val bg = project.canvasBackground
                when (bg.type) {
                    CanvasBackgroundType.SOLID -> {
                        Box(Modifier.fillMaxSize().background(Color(bg.primaryColorHex)))
                    }
                    CanvasBackgroundType.GRADIENT -> {
                        Box(
                            Modifier.fillMaxSize().background(
                                Brush.linearGradient(listOf(Color(bg.primaryColorHex), Color(bg.secondaryColorHex)))
                            )
                        )
                    }
                    CanvasBackgroundType.BLUR -> {
                        val thumbPath = activeClip?.thumbnailPaths?.firstOrNull()
                        if (thumbPath != null) {
                            AsyncImage(
                                model = java.io.File(thumbPath),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize().blur(bg.blurRadius.dp),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    CanvasBackgroundType.IMAGE -> {
                        if (!bg.imageUri.isNullOrBlank()) {
                            AsyncImage(
                                model = Uri.parse(bg.imageUri),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                }

                // Active Clip Video / Image with transform & live color adjustments
                if (activeClip != null) {
                    val clipTransform = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            rotationZ = activeClip.rotationDegrees
                            scaleX = (if (activeClip.flipHorizontal) -1f else 1f) * activeClip.zoomScale
                            scaleY = (if (activeClip.flipVertical) -1f else 1f) * activeClip.zoomScale
                        }
                    val androidCm = PhotoEngine.buildColorMatrix(project.colorAdjustments)
                    val composeCf = ColorFilter.colorMatrix(ColorMatrix(androidCm.array))

                    if (activeClip.isImage) {
                        AsyncImage(
                            model = Uri.parse(activeClip.uri),
                            contentDescription = activeClip.displayName,
                            modifier = clipTransform,
                            contentScale = ContentScale.Fit,
                            colorFilter = composeCf
                        )
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                    player = videoPlayer
                                }
                            },
                            update = { view -> view.player = videoPlayer },
                            modifier = clipTransform
                        )
                    }
                }

                // Live FX preview overlay
                LiveEffectOverlay(
                    effect = project.activeEffect,
                    intensity = project.effectIntensity,
                    vignette = project.colorAdjustments.vignette,
                    playheadMs = playheadMs
                )

                // Live PIP Overlays
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val boxW = maxWidth
                    val boxH = maxHeight
                    project.pipOverlays.filter {
                        playheadMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
                    }.forEach { pip ->
                        val progress = ((playheadMs - pip.startTimeMs).toFloat() / pip.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                        val curX = if (pip.keyframeEndEnabled) lerp(pip.xFraction, pip.endXFraction, progress) else pip.xFraction
                        val curY = if (pip.keyframeEndEnabled) lerp(pip.yFraction, pip.endYFraction, progress) else pip.yFraction
                        val curScale = if (pip.keyframeEndEnabled) lerp(1f, pip.endScale, progress) else 1f

                        val pipShape = when (pip.maskShape) {
                            OverlayMaskShape.CIRCLE -> CircleShape
                            OverlayMaskShape.ROUNDED -> RoundedCornerShape(14.dp)
                            OverlayMaskShape.DIAMOND -> GenericShape { size, _ ->
                                moveTo(size.width / 2f, 0f)
                                lineTo(size.width, size.height / 2f)
                                lineTo(size.width / 2f, size.height)
                                lineTo(0f, size.height / 2f)
                                close()
                            }
                            else -> RectangleShape
                        }

                        val wDp = boxW * pip.widthFraction * curScale
                        AsyncImage(
                            model = Uri.parse(pip.uri),
                            contentDescription = "PIP Overlay",
                            modifier = Modifier
                                .offset(x = boxW * curX - wDp / 2f, y = boxH * curY - wDp / 2f)
                                .size(wDp)
                                .clip(pipShape)
                                .alpha(pip.opacity)
                                .graphicsLayer { rotationZ = pip.rotationDegrees }
                                .then(
                                    if (pip.chromaKeyEnabled) Modifier.border(1.5.dp, Color(0xFF00E5FF), pipShape)
                                    else Modifier
                                ),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                // Live Stickers (with GIF support & drag)
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val density = LocalDensity.current
                    val wPx = with(density) { maxWidth.toPx() }
                    val hPx = with(density) { maxHeight.toPx() }

                    project.stickerLayers.filter {
                        playheadMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
                    }.forEach { sticker ->
                        val isSel = sticker.id == selectedStickerId
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (sticker.xFraction * wPx - 40f).roundToInt(),
                                        (sticker.yFraction * hPx - 40f).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = sticker.scale
                                    scaleY = sticker.scale
                                    rotationZ = sticker.rotationDegrees
                                    alpha = sticker.opacity
                                }
                                .pointerInput(sticker.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onMoveSticker(
                                            sticker.id,
                                            (sticker.xFraction + dragAmount.x / wPx).coerceIn(0.05f, 0.95f),
                                            (sticker.yFraction + dragAmount.y / hPx).coerceIn(0.05f, 0.95f)
                                        )
                                    }
                                }
                                .then(if (isSel) Modifier.border(1.dp, Color(0xFF00E5FF), RoundedCornerShape(8.dp)) else Modifier)
                                .padding(4.dp)
                        ) {
                            when (sticker.kind) {
                                StickerKind.EMOJI -> Text(sticker.content, fontSize = 36.sp)
                                StickerKind.STUDIO_BADGE -> Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = sticker.content,
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                StickerKind.CUSTOM_IMAGE -> AsyncImage(
                                    model = Uri.parse(sticker.content),
                                    imageLoader = gifImageLoader,
                                    contentDescription = "Sticker",
                                    modifier = Modifier.size(64.dp),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }

                    // Live Text & Captions (draggable + animated + word highlight)
                    project.textLayers.filter {
                        playheadMs in it.startTimeMs..(it.startTimeMs + it.durationMs)
                    }.forEach { layer ->
                        val isSel = layer.id == selectedTextId
                        val fontFamily = when (layer.fontStyle) {
                            TextFontStyle.MODERN_SANS -> PlusJakartaSansFamily
                            TextFontStyle.STUDIO_DISPLAY -> SpaceGroteskFamily
                            TextFontStyle.EDITORIAL_SERIF -> PlayfairDisplayFamily
                            TextFontStyle.SCRIPT_BRUSH -> PacificoFamily
                            TextFontStyle.BOLD_CONDENSED -> OswaldFamily
                            TextFontStyle.TECH_MONO -> JetBrainsMonoFamily
                        }
                        val progress = ((playheadMs - layer.startTimeMs).toFloat() / layer.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
                        val visibleText = if (layer.animation == com.example.model.TextAnimationType.TYPEWRITER) {
                            val chars = ((progress * 2.5f).coerceIn(0f, 1f) * layer.text.length).toInt().coerceAtLeast(1)
                            layer.text.take(chars)
                        } else layer.text

                        val annotated = buildAnnotatedString {
                            val words = visibleText.split(" ")
                            words.forEachIndexed { idx, w ->
                                if (layer.isCaption && idx == layer.highlightWordIndex) {
                                    withStyle(SpanStyle(color = Color(0xFF00E5FF), fontWeight = FontWeight.ExtraBold)) {
                                        append(w)
                                    }
                                } else {
                                    append(w)
                                }
                                if (idx < words.lastIndex) append(" ")
                            }
                        }

                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (layer.xFraction * wPx - 90f).roundToInt(),
                                        (layer.yFraction * hPx - 30f).roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    scaleX = layer.scale
                                    scaleY = layer.scale
                                    rotationZ = layer.rotationDegrees
                                }
                                .pointerInput(layer.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        onMoveText(
                                            layer.id,
                                            (layer.xFraction + dragAmount.x / wPx).coerceIn(0.05f, 0.95f),
                                            (layer.yFraction + dragAmount.y / hPx).coerceIn(0.05f, 0.95f)
                                        )
                                    }
                                }
                                .background(Color(layer.backgroundColorHex), RoundedCornerShape(8.dp))
                                .then(if (isSel) Modifier.border(1.dp, Color(0xFFFF3D68), RoundedCornerShape(8.dp)) else Modifier)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = annotated,
                                style = TextStyle(
                                    fontFamily = fontFamily,
                                    fontSize = (layer.fontSizeSp * 0.72f).sp,
                                    color = Color(layer.textColorHex),
                                    textAlign = when (layer.alignMode) {
                                        TextAlignMode.LEFT -> TextAlign.Start
                                        TextAlignMode.CENTER -> TextAlign.Center
                                        TextAlignMode.RIGHT -> TextAlign.End
                                    }
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveEffectOverlay(
    effect: VideoEffectType,
    intensity: Float,
    vignette: Float,
    playheadMs: Long
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val alpha = (intensity * 0.45f).coerceIn(0f, 0.65f)
        when (effect) {
            VideoEffectType.VHS, VideoEffectType.OLD_TV -> {
                var y = ((playheadMs / 15L) % 12L).toFloat()
                while (y < size.height) {
                    drawLine(Color.Black.copy(alpha = alpha), Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
                    y += 10f
                }
            }
            VideoEffectType.RGB_SPLIT, VideoEffectType.GLITCH -> {
                val shift = (sin(playheadMs * 0.04) * 14f * intensity).toFloat()
                drawRect(Color.Red.copy(alpha = alpha * 0.35f), topLeft = Offset(shift, 0f))
                drawRect(Color.Cyan.copy(alpha = alpha * 0.35f), topLeft = Offset(-shift, 0f))
            }
            VideoEffectType.RETRO -> {
                drawRect(Color(0xFFFFA726).copy(alpha = alpha * 0.32f))
            }
            VideoEffectType.CINEMATIC -> {
                val barH = size.height * 0.08f * intensity
                drawRect(Color.Black, topLeft = Offset.Zero, size = size.copy(height = barH))
                drawRect(Color.Black, topLeft = Offset(0f, size.height - barH), size = size.copy(height = barH))
            }
            VideoEffectType.LIGHT_LEAK -> {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0xFFFF5252).copy(alpha = alpha * 0.85f), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.2f),
                        radius = size.maxDimension * 0.7f
                    )
                )
            }
            VideoEffectType.WEATHER_RAIN -> {
                val phase = (playheadMs % 1000L) / 1000f
                for (i in 0 until 45) {
                    val rx = ((i * 89) % size.width.toInt().coerceAtLeast(1)).toFloat()
                    val ry = (((i * 157) + phase * size.height) % size.height)
                    drawLine(Color(0xCCDAEFFF), Offset(rx, ry), Offset(rx - 8f, ry + 26f), strokeWidth = 2f)
                }
            }
            VideoEffectType.BLUR, VideoEffectType.BG_BLUR -> {
                drawRect(Color.White.copy(alpha = alpha * 0.14f))
            }
            VideoEffectType.FADE -> {
                drawRect(Color(0xFF1F2437).copy(alpha = alpha * 0.45f))
            }
            VideoEffectType.NOISE -> {
                for (i in 0 until 80) {
                    val x = ((i * 97 + playheadMs) % size.width.toInt().coerceAtLeast(1)).toFloat()
                    val y = ((i * 193 + playheadMs * 2) % size.height.toInt().coerceAtLeast(1)).toFloat()
                    drawCircle(Color.White.copy(alpha = alpha * 0.5f), radius = 1.6f, center = Offset(x, y))
                }
            }
            VideoEffectType.BEAT_PULSE -> {
                val pulse = ((playheadMs % 500L) / 500f)
                drawRect(Color(0xFF00E5FF).copy(alpha = (1f - pulse) * alpha * 0.4f))
            }
            else -> Unit
        }
        if (vignette > 0.02f) {
            drawRect(
                Brush.radialGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = vignette.coerceIn(0f, 1f) * 0.72f)),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.maxDimension * 0.65f
                )
            )
        }
    }
}

private fun findClipAtPlayhead(clips: List<VideoClipItem>, playheadMs: Long): Pair<VideoClipItem, Long>? {
    if (clips.isEmpty()) return null
    var cursor = 0L
    for (clip in clips) {
        val dur = clip.effectiveDurationMs
        if (playheadMs < cursor + dur) return clip to cursor
        cursor += dur
    }
    val last = clips.last()
    return last to (cursor - last.effectiveDurationMs).coerceAtLeast(0L)
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
