package com.example.ui.video

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.OverlayBlendMode
import com.example.model.OverlayMaskShape
import com.example.model.PipOverlayItem
import com.example.model.StickerKind
import com.example.model.StickerLayerItem
import com.example.model.TextAnimationType
import com.example.model.TextFontStyle
import com.example.model.TextLayerItem
import com.example.model.TransitionType
import com.example.model.VideoClipItem
import com.example.ui.theme.CoralPrimary
import com.example.viewmodel.VideoEditorViewModel

@Composable
fun TextAndCaptionsPanel(
    isCaptionsTab: Boolean,
    selectedText: TextLayerItem?,
    viewModel: VideoEditorViewModel
) {
    var draftText by remember(selectedText?.id) { mutableStateOf(selectedText?.text ?: "") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    val text = draftText.ifBlank { if (isCaptionsTab) "Tap to edit subtitle" else "Short App" }
                    viewModel.addTextLayer(text, isCaption = isCaptionsTab)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).testTag("add_text_layer_button")
            ) {
                Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isCaptionsTab) "Add Caption" else "Add Text")
            }

            if (isCaptionsTab) {
                OutlinedButton(
                    onClick = { viewModel.generateAiAutoCaptions() },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("ai_auto_captions_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("AI Auto CC")
                }
            }
        }

        if (selectedText != null) {
            OutlinedTextField(
                value = draftText,
                onValueChange = { txt ->
                    draftText = txt
                    viewModel.updateSelectedText { it.copy(text = txt) }
                },
                label = { Text(if (isCaptionsTab) "Caption Text" else "Overlay Text") },
                modifier = Modifier.fillMaxWidth()
            )

            Text("Font Style", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TextFontStyle.entries) { font ->
                    FilterChip(
                        selected = selectedText.fontStyle == font,
                        onClick = { viewModel.updateSelectedText { it.copy(fontStyle = font) } },
                        label = { Text(font.displayName) }
                    )
                }
            }

            Text("Text Animation", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(TextAnimationType.entries) { anim ->
                    FilterChip(
                        selected = selectedText.animation == anim,
                        onClick = { viewModel.updateSelectedText { it.copy(animation = anim) } },
                        label = { Text(anim.displayName) }
                    )
                }
            }

            Text("Text Color & Background", style = MaterialTheme.typography.labelMedium)
            val colors = listOf(0xFFFFFFFF, 0xFF000000, 0xFFFF3D68, 0xFF00E5FF, 0xFFFFB020, 0xFF8B5CF6, 0xFF22C55E)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(colors) { hex ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .clickable { viewModel.updateSelectedText { it.copy(textColorHex = hex) } }
                    )
                }
            }

            Text("Duration: ${selectedText.durationMs / 1000f}s", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = selectedText.durationMs.toFloat(),
                onValueChange = { d -> viewModel.updateSelectedText { it.copy(durationMs = d.toLong()) } },
                valueRange = 500f..15000f
            )

            if (isCaptionsTab) {
                val wordCount = selectedText.text.split(" ").size.coerceAtLeast(1)
                Text("Highlight Word Index: ${selectedText.highlightWordIndex + 1}", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = selectedText.highlightWordIndex.coerceIn(0, wordCount - 1).toFloat(),
                    onValueChange = { w -> viewModel.updateSelectedText { it.copy(highlightWordIndex = w.toInt()) } },
                    valueRange = 0f..(wordCount - 1).toFloat().coerceAtLeast(0f)
                )
            }

            OutlinedButton(
                onClick = { viewModel.deleteSelectedText() },
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.Delete, null, tint = CoralPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete Layer", color = CoralPrimary)
            }
        }
    }
}

@Composable
fun StickersToolPanel(
    selectedSticker: StickerLayerItem?,
    viewModel: VideoEditorViewModel
) {
    val customStickerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.addSticker(StickerKind.CUSTOM_IMAGE, uri.toString())
    }

    val emojis = listOf("🔥", "✨", "🎬", "❤️", "⚡", "🎵", "💯", "🚀", "😍", "👏", "🌟", "💥")
    val badges = listOf("NEW", "VLOG", "4K HD", "SUBSCRIBE", "FOLLOW", "POV", "REEL")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedButton(
            onClick = {
                customStickerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Import Custom Sticker / GIF")
        }

        Text("Emojis", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(emojis) { em ->
                Text(
                    text = em,
                    fontSize = 28.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.addSticker(StickerKind.EMOJI, em) }
                        .padding(6.dp)
                )
            }
        }

        Text("Studio Badges", style = MaterialTheme.typography.labelMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(badges) { badge ->
                FilterChip(
                    selected = false,
                    onClick = { viewModel.addSticker(StickerKind.STUDIO_BADGE, badge) },
                    label = { Text(badge) }
                )
            }
        }

        if (selectedSticker != null) {
            Text("Scale (${String.format("%.1fx", selectedSticker.scale)}) & Rotation (${selectedSticker.rotationDegrees.toInt()}°)", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = selectedSticker.scale,
                onValueChange = { s -> viewModel.updateSelectedSticker { it.copy(scale = s) } },
                valueRange = 0.4f..3.0f
            )
            Slider(
                value = selectedSticker.rotationDegrees,
                onValueChange = { r -> viewModel.updateSelectedSticker { it.copy(rotationDegrees = r) } },
                valueRange = -180f..180f
            )
            OutlinedButton(onClick = { viewModel.deleteSelectedSticker() }) {
                Icon(Icons.Rounded.Delete, null, tint = CoralPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Remove Sticker", color = CoralPrimary)
            }
        }
    }
}

@Composable
fun PipOverlayToolPanel(
    selectedPip: PipOverlayItem?,
    viewModel: VideoEditorViewModel
) {
    val pipImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.addPipOverlay(uri, isVideo = false)
    }
    val pipVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.addPipOverlay(uri, isVideo = true)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { pipImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Image, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Image PIP")
            }
            OutlinedButton(
                onClick = { pipVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Movie, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Video PIP")
            }
        }

        if (selectedPip != null) {
            Text("Mask Shape", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OverlayMaskShape.entries) { mask ->
                    FilterChip(
                        selected = selectedPip.maskShape == mask,
                        onClick = { viewModel.updateSelectedPip { it.copy(maskShape = mask) } },
                        label = { Text(mask.displayName) }
                    )
                }
            }

            Text("Blend Mode", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OverlayBlendMode.entries) { mode ->
                    FilterChip(
                        selected = selectedPip.blendMode == mode,
                        onClick = { viewModel.updateSelectedPip { it.copy(blendMode = mode) } },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            Text("Size & Opacity", style = MaterialTheme.typography.labelSmall)
            Slider(
                value = selectedPip.widthFraction,
                onValueChange = { w -> viewModel.updateSelectedPip { it.copy(widthFraction = w) } },
                valueRange = 0.15f..0.85f
            )
            Slider(
                value = selectedPip.opacity,
                onValueChange = { o -> viewModel.updateSelectedPip { it.copy(opacity = o) } },
                valueRange = 0.1f..1.0f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Chroma Key (Green Screen)", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = selectedPip.chromaKeyEnabled,
                    onCheckedChange = { on -> viewModel.updateSelectedPip { it.copy(chromaKeyEnabled = on) } }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Keyframe Motion Animation", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = selectedPip.keyframeEndEnabled,
                    onCheckedChange = { on -> viewModel.updateSelectedPip { it.copy(keyframeEndEnabled = on) } }
                )
            }

            OutlinedButton(onClick = { viewModel.deleteSelectedPip() }) {
                Icon(Icons.Rounded.Delete, null, tint = CoralPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete PIP Overlay", color = CoralPrimary)
            }
        }
    }
}

@Composable
fun TransitionToolPanel(
    clip: VideoClipItem?,
    viewModel: VideoEditorViewModel
) {
    if (clip == null) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Transition After \"${clip.displayName}\"", style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(TransitionType.entries) { trans ->
                FilterChip(
                    selected = clip.transitionAfter == trans,
                    onClick = { viewModel.updateSelectedClip { it.copy(transitionAfter = trans) } },
                    label = { Text(trans.displayName) }
                )
            }
        }
        Text("Duration: ${clip.transitionDurationMs / 1000f}s", style = MaterialTheme.typography.labelSmall)
        Slider(
            value = clip.transitionDurationMs.toFloat(),
            onValueChange = { d -> viewModel.updateSelectedClip { it.copy(transitionDurationMs = d.toLong()) } },
            valueRange = 200f..2000f
        )
    }
}
