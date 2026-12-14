package com.example.ui.video

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MergeType
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.media.AudioLibraryEngine
import com.example.media.PhotoEngine
import com.example.model.AspectRatioOption
import com.example.model.AudioTrackItem
import com.example.model.CanvasBackgroundConfig
import com.example.model.CanvasBackgroundType
import com.example.model.SpeedRampPreset
import com.example.model.VideoClipItem
import com.example.model.VideoEffectType
import com.example.model.VideoProjectState
import com.example.model.VoiceEffectPreset
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanSecondary
import com.example.viewmodel.VideoEditorViewModel
import java.io.File

@Composable
fun CanvasToolPanel(
    project: VideoProjectState,
    viewModel: VideoEditorViewModel
) {
    val bgImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.setCanvasBackground(
                project.canvasBackground.copy(type = CanvasBackgroundType.IMAGE, imageUri = uri.toString())
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Aspect Ratio & Dimensions", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AspectRatioOption.entries) { ratio ->
                FilterChip(
                    selected = project.aspectRatio == ratio,
                    onClick = { viewModel.setAspectRatio(ratio) },
                    label = { Text(ratio.label) }
                )
            }
        }
        if (project.aspectRatio == AspectRatioOption.CUSTOM) {
            Text(
                "Custom: ${project.customWidth} x ${project.customHeight}px",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )
            Slider(
                value = project.customWidth.toFloat(),
                onValueChange = { viewModel.setAspectRatio(AspectRatioOption.CUSTOM, it.toInt(), project.customHeight) },
                valueRange = 480f..2160f
            )
            Slider(
                value = project.customHeight.toFloat(),
                onValueChange = { viewModel.setAspectRatio(AspectRatioOption.CUSTOM, project.customWidth, it.toInt()) },
                valueRange = 480f..2160f
            )
        }

        Text("Canvas Background", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(CanvasBackgroundType.entries) { type ->
                FilterChip(
                    selected = project.canvasBackground.type == type,
                    onClick = {
                        if (type == CanvasBackgroundType.IMAGE) {
                            bgImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } else {
                            viewModel.setCanvasBackground(project.canvasBackground.copy(type = type))
                        }
                    },
                    label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }
        val swatches = listOf(0xFF0D0F18, 0xFF000000, 0xFFFFFFFF, 0xFF1F1638, 0xFF0E3A47, 0xFF5D081E, 0xFF1E3A8A, 0xFF064E3B)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(swatches) { hex ->
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .clickable {
                            viewModel.setCanvasBackground(
                                CanvasBackgroundConfig(
                                    type = project.canvasBackground.type,
                                    primaryColorHex = hex,
                                    secondaryColorHex = 0xFF8B5CF6
                                )
                            )
                        }
                )
            }
        }
    }
}

@Composable
fun ClipEditToolPanel(
    clip: VideoClipItem?,
    viewModel: VideoEditorViewModel
) {
    if (clip == null) {
        Text("Import or select a clip to edit.", modifier = Modifier.padding(16.dp))
        return
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { ToolActionChip(Icons.AutoMirrored.Rounded.CallSplit, "Split") { viewModel.splitAtPlayhead() } }
            item { ToolActionChip(Icons.Rounded.ContentCopy, "Duplicate") { viewModel.duplicateSelectedClip() } }
            item { ToolActionChip(Icons.Rounded.MergeType, "Merge") { viewModel.mergeWithNextClip() } }
            item { ToolActionChip(Icons.Rounded.Rotate90DegreesCw, "Rotate") { viewModel.updateSelectedClip { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) } } }
            item { ToolActionChip(Icons.Rounded.Flip, "Flip H") { viewModel.updateSelectedClip { it.copy(flipHorizontal = !it.flipHorizontal) } } }
            item { ToolActionChip(Icons.Rounded.SwapHoriz, "Flip V") { viewModel.updateSelectedClip { it.copy(flipVertical = !it.flipVertical) } } }
            item { ToolActionChip(Icons.AutoMirrored.Rounded.ArrowBack, "Move L") { viewModel.moveSelectedClip(-1) } }
            item { ToolActionChip(Icons.AutoMirrored.Rounded.ArrowForward, "Move R") { viewModel.moveSelectedClip(1) } }
            item {
                ToolActionChip(
                    if (clip.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    if (clip.isMuted) "Unmute" else "Mute"
                ) { viewModel.updateSelectedClip { it.copy(isMuted = !it.isMuted) } }
            }
            item { ToolActionChip(Icons.Rounded.Delete, "Delete", CoralPrimary) { viewModel.deleteSelectedClip() } }
        }

        if (!clip.isImage) {
            Text(
                "Trim: ${formatTimecode(clip.trimStartMs)} – ${formatTimecode(clip.trimEndMs)}",
                style = MaterialTheme.typography.labelMedium
            )
            RangeSlider(
                value = clip.trimStartMs.toFloat()..clip.trimEndMs.toFloat(),
                onValueChange = { range ->
                    val s = range.start.toLong()
                    val e = range.endInclusive.toLong().coerceAtLeast(s + 300L)
                    viewModel.updateSelectedClip { it.copy(trimStartMs = s, trimEndMs = e) }
                },
                valueRange = 0f..clip.originalDurationMs.toFloat().coerceAtLeast(500f)
            )
        } else {
            Text("Photo Duration: ${clip.trimEndMs / 1000f}s", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = clip.trimEndMs.toFloat(),
                onValueChange = { v -> viewModel.updateSelectedClip { it.copy(trimEndMs = v.toLong(), originalDurationMs = v.toLong()) } },
                valueRange = 1000f..15000f
            )
        }

        Text("Zoom (${String.format("%.2fx", clip.zoomScale)}) & Crop Inset", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = clip.zoomScale,
            onValueChange = { z -> viewModel.updateSelectedClip { it.copy(zoomScale = z) } },
            valueRange = 0.5f..2.5f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Full" to 0f, "Tight 10%" to 0.1f, "Tight 20%" to 0.2f).forEach { (label, inset) ->
                FilterChip(
                    selected = kotlin.math.abs(clip.cropLeft - inset) < 0.02f,
                    onClick = {
                        viewModel.updateSelectedClip {
                            it.copy(cropLeft = inset, cropTop = inset, cropRight = 1f - inset, cropBottom = 1f - inset)
                        }
                    },
                    label = { Text(label) }
                )
            }
        }
    }
}

@Composable
fun SpeedToolPanel(
    clip: VideoClipItem?,
    viewModel: VideoEditorViewModel
) {
    if (clip == null) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Playback Speed: ${String.format("%.2fx", clip.speed)}", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = clip.speed,
            onValueChange = { s -> viewModel.updateSelectedClip { it.copy(speed = (s * 20).toInt() / 20f) } },
            valueRange = 0.25f..4.0f
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 4.0f)) { preset ->
                FilterChip(
                    selected = kotlin.math.abs(clip.speed - preset) < 0.05f,
                    onClick = { viewModel.updateSelectedClip { it.copy(speed = preset) } },
                    label = { Text("${preset}x") }
                )
            }
        }
        Text("Speed Ramp & Motion Mode", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(SpeedRampPreset.entries) { ramp ->
                FilterChip(
                    selected = clip.speedRamp == ramp,
                    onClick = {
                        val mappedSpeed = when (ramp) {
                            SpeedRampPreset.NORMAL -> 1.0f
                            SpeedRampPreset.PULSE -> 1.35f
                            SpeedRampPreset.HERO -> 0.65f
                            SpeedRampPreset.MONTAGE -> 1.8f
                            SpeedRampPreset.BULLET -> 2.4f
                        }
                        viewModel.updateSelectedClip { it.copy(speedRamp = ramp, speed = mappedSpeed) }
                    },
                    label = { Text(ramp.displayName) }
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = { viewModel.reverseSelectedClip() },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (clip.isReversed) CoralPrimary else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier.testTag("video_reverse_button")
            ) {
                Text(if (clip.isReversed) "Reversed (Tap to Undo)" else "Reverse Clip")
            }
            FilterChip(
                selected = clip.isStopMotion,
                onClick = { viewModel.updateSelectedClip { it.copy(isStopMotion = !it.isStopMotion) } },
                label = { Text("Stop Motion") }
            )
        }
    }
}

@Composable
fun AudioToolPanel(
    selectedAudio: AudioTrackItem?,
    viewModel: VideoEditorViewModel
) {
    val context = LocalContext.current
    var activeRecorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordedFile by remember { mutableStateOf<File?>(null) }
    var isRecording by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeRecorder?.stop(); activeRecorder?.release() }
        }
    }

    val startVoiceRecord = {
        runCatching {
            val (rec, file) = AudioLibraryEngine.createVoiceRecorder(context)
            rec.start()
            activeRecorder = rec
            recordedFile = file
            isRecording = true
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceRecord()
    }

    val audioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importDeviceAudio(uri, "Device Audio")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { audioFilePicker.launch(arrayOf("audio/*")) },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.LibraryMusic, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Device", maxLines = 1)
            }
            OutlinedButton(
                onClick = { viewModel.extractAudioFromSelectedClip() },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.MusicNote, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Extract", maxLines = 1)
            }
            Button(
                onClick = {
                    if (isRecording) {
                        runCatching { activeRecorder?.stop(); activeRecorder?.release() }
                        activeRecorder = null
                        isRecording = false
                        recordedFile?.let { if (it.exists() && it.length() > 0L) viewModel.addRecordedAudioFile(it) }
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) startVoiceRecord() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRecording) CoralPrimary else MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier.weight(1f).testTag("audio_record_button")
            ) {
                Icon(if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isRecording) "Stop" else "Voice", maxLines = 1)
            }
        }

        Text("Built-in Royalty-Free Music & SFX", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AudioLibraryEngine.builtinTracks) { preset ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, if (preset.isSfx) CyanSecondary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { viewModel.addBuiltinAudio(preset) }
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(preset.title, style = MaterialTheme.typography.labelLarge)
                        Text(preset.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        if (selectedAudio != null) {
            Text("Selected: ${selectedAudio.title}", style = MaterialTheme.typography.titleMedium, color = CyanSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolActionChip(Icons.AutoMirrored.Rounded.CallSplit, "Split") { viewModel.splitSelectedAudioAtPlayhead() }
                ToolActionChip(Icons.Rounded.Delete, "Remove", CoralPrimary) { viewModel.deleteSelectedAudio() }
            }
            Text("Volume (${(selectedAudio.volume * 100).toInt()}%) • Fade In/Out", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = selectedAudio.volume,
                onValueChange = { v -> viewModel.updateSelectedAudio { it.copy(volume = v) } },
                valueRange = 0f..1.5f
            )
            Text("Voice Changer", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VoiceEffectPreset.entries) { fx ->
                    FilterChip(
                        selected = selectedAudio.voiceEffect == fx,
                        onClick = { viewModel.updateSelectedAudio { it.copy(voiceEffect = fx) } },
                        label = { Text(fx.displayName) }
                    )
                }
            }
        }
    }
}

@Composable
fun EffectsAndFiltersPanel(
    showFxTab: Boolean,
    project: VideoProjectState,
    viewModel: VideoEditorViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showFxTab) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Video Effects", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { viewModel.applyAiStyleRecipe("Dramatic high-contrast cinematic neon look") }) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("AI Style")
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(VideoEffectType.entries) { fx ->
                    FilterChip(
                        selected = project.activeEffect == fx,
                        onClick = { viewModel.setVideoEffect(fx) },
                        label = { Text(fx.displayName) }
                    )
                }
            }
            Text("Effect Intensity: ${(project.effectIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = project.effectIntensity,
                onValueChange = { viewModel.setVideoEffect(project.activeEffect, it) },
                valueRange = 0f..1f
            )
        } else {
            Text("Filter Presets (${project.activeFilterPreset})", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PhotoEngine.filterPresets) { preset ->
                    FilterChip(
                        selected = project.activeFilterPreset == preset.name,
                        onClick = { viewModel.applyFilterPreset(preset) },
                        label = { Text(preset.name) }
                    )
                }
            }
            val adj = project.colorAdjustments
            AdjustmentSlider("Brightness", adj.brightness, -0.6f..0.6f) { viewModel.updateColorAdjustments(adj.copy(brightness = it)) }
            AdjustmentSlider("Contrast", adj.contrast, 0.4f..2.0f) { viewModel.updateColorAdjustments(adj.copy(contrast = it)) }
            AdjustmentSlider("Saturation", adj.saturation, 0f..2.0f) { viewModel.updateColorAdjustments(adj.copy(saturation = it)) }
            AdjustmentSlider("Exposure", adj.exposure, -0.8f..0.8f) { viewModel.updateColorAdjustments(adj.copy(exposure = it)) }
            AdjustmentSlider("Temperature", adj.temperature, -0.8f..0.8f) { viewModel.updateColorAdjustments(adj.copy(temperature = it)) }
            AdjustmentSlider("Tint", adj.tint, -0.8f..0.8f) { viewModel.updateColorAdjustments(adj.copy(tint = it)) }
            AdjustmentSlider("Highlights", adj.highlights, -0.8f..0.8f) { viewModel.updateColorAdjustments(adj.copy(highlights = it)) }
            AdjustmentSlider("Shadows", adj.shadows, -0.8f..0.8f) { viewModel.updateColorAdjustments(adj.copy(shadows = it)) }
            AdjustmentSlider("Sharpness", adj.sharpness, 0f..1.0f) { viewModel.updateColorAdjustments(adj.copy(sharpness = it)) }
            AdjustmentSlider("Vignette", adj.vignette, 0f..1.0f) { viewModel.updateColorAdjustments(adj.copy(vignette = it)) }
        }
    }
}

@Composable
fun AdjustmentSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(String.format("%.2f", value), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
fun ToolActionChip(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
        }
    }
}
