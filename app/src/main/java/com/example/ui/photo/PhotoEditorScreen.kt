package com.example.ui.photo

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.i18n.LocalAppStrings
import com.example.media.MediaStoreExporter
import com.example.media.PhotoEngine
import com.example.model.StickerKind
import com.example.model.TextFontStyle
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.video.AdjustmentSlider
import com.example.ui.video.ToolActionChip
import com.example.viewmodel.PhotoEditorViewModel
import com.example.viewmodel.PhotoToolTab

@Composable
fun PhotoEditorScreen(
    projectId: String?,
    initialUri: String? = null,
    onNavigateBack: () -> Unit,
    viewModel: PhotoEditorViewModel = viewModel()
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val previewBmp by viewModel.previewBitmap.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val savedResult by viewModel.savedResult.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var textDraft by remember { mutableStateOf("") }
    var objectRemovePrompt by remember { mutableStateOf("") }
    var bgReplacePrompt by remember { mutableStateOf("") }

    LaunchedEffect(projectId, initialUri) {
        viewModel.initNewOrLoad(projectId, initialUri)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    BackHandler { onNavigateBack() }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.importPhoto(uri)
    }

    val stickerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.addSticker(StickerKind.CUSTOM_IMAGE, uri.toString())
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.backBtn)
                    }
                    Text(strings.photoEditor, style = MaterialTheme.typography.titleMedium)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isBusy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import")
                    }
                    Button(
                        onClick = { viewModel.savePhotoToGallery() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                        modifier = Modifier.testTag("photo_save_button")
                    ) {
                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.saveBtn, color = Color.White)
                    }
                }
            }

            // Photo Canvas Preview
            Box(
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxWidth()
                    .background(Color(0xFF07090F))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBmp
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Edited Photo Preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, null, tint = CyanSecondary, modifier = Modifier.size(44.dp))
                        Text("Select a photo to start editing", color = Color.White, style = MaterialTheme.typography.titleMedium)
                        Button(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Text("Choose Photo")
                        }
                    }
                }
            }

            // Tool Panel
            Box(
                modifier = Modifier
                    .weight(0.36f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        PhotoToolTab.TRANSFORM -> {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    ToolActionChip(Icons.Rounded.Rotate90DegreesCw, "Rotate 90°") {
                                        viewModel.updateState { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
                                    }
                                }
                                item {
                                    ToolActionChip(Icons.Rounded.Flip, "Flip H") {
                                        viewModel.updateState { it.copy(flipHorizontal = !it.flipHorizontal) }
                                    }
                                }
                                item {
                                    ToolActionChip(Icons.Rounded.SwapHoriz, "Flip V") {
                                        viewModel.updateState { it.copy(flipVertical = !it.flipVertical) }
                                    }
                                }
                            }
                            Text("Crop Presets", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    "Full" to listOf(0f, 0f, 1f, 1f),
                                    "1:1" to listOf(0.1f, 0.1f, 0.9f, 0.9f),
                                    "4:5" to listOf(0.1f, 0.04f, 0.9f, 0.96f),
                                    "16:9" to listOf(0f, 0.22f, 1f, 0.78f)
                                ).forEach { (label, rect) ->
                                    FilterChip(
                                        selected = kotlin.math.abs(state.cropLeft - rect[0]) < 0.02f && kotlin.math.abs(state.cropTop - rect[1]) < 0.02f,
                                        onClick = {
                                            viewModel.updateState {
                                                it.copy(cropLeft = rect[0], cropTop = rect[1], cropRight = rect[2], cropBottom = rect[3])
                                            }
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            Text("Resize Output", style = MaterialTheme.typography.labelLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Original" to (0 to 0), "1080p" to (1080 to 1080), "720p" to (720 to 720)).forEach { (label, dim) ->
                                    FilterChip(
                                        selected = state.targetResizeWidth == dim.first,
                                        onClick = { viewModel.updateState { it.copy(targetResizeWidth = dim.first, targetResizeHeight = dim.second) } },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }

                        PhotoToolTab.FILTERS -> {
                            Text("Studio Filters (${state.activeFilterName})", style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(PhotoEngine.filterPresets) { preset ->
                                    FilterChip(
                                        selected = state.activeFilterName == preset.name,
                                        onClick = { viewModel.applyFilter(preset) },
                                        label = { Text(preset.name) }
                                    )
                                }
                            }
                        }

                        PhotoToolTab.ADJUST -> {
                            val adj = state.colorAdjustments
                            AdjustmentSlider("Brightness", adj.brightness, -0.6f..0.6f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(brightness = v)) } }
                            AdjustmentSlider("Contrast", adj.contrast, 0.4f..2.0f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(contrast = v)) } }
                            AdjustmentSlider("Saturation", adj.saturation, 0f..2.0f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(saturation = v)) } }
                            AdjustmentSlider("Exposure", adj.exposure, -0.8f..0.8f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(exposure = v)) } }
                            AdjustmentSlider("Temperature", adj.temperature, -0.8f..0.8f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(temperature = v)) } }
                            AdjustmentSlider("Tint", adj.tint, -0.8f..0.8f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(tint = v)) } }
                            AdjustmentSlider("Highlights", adj.highlights, -0.8f..0.8f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(highlights = v)) } }
                            AdjustmentSlider("Shadows", adj.shadows, -0.8f..0.8f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(shadows = v)) } }
                            AdjustmentSlider("Vignette", adj.vignette, 0f..1.0f) { v -> viewModel.updateState { it.copy(colorAdjustments = adj.copy(vignette = v)) } }
                        }

                        PhotoToolTab.HSL -> {
                            val hsl = state.hslAdjustments
                            AdjustmentSlider("Hue Shift (°)", hsl.hueShift, -180f..180f) { v -> viewModel.updateState { it.copy(hslAdjustments = hsl.copy(hueShift = v)) } }
                            AdjustmentSlider("Saturation Boost", hsl.saturationBoost, -1f..1f) { v -> viewModel.updateState { it.copy(hslAdjustments = hsl.copy(saturationBoost = v)) } }
                            AdjustmentSlider("Luminance Boost", hsl.lightnessBoost, -0.6f..0.6f) { v -> viewModel.updateState { it.copy(hslAdjustments = hsl.copy(lightnessBoost = v)) } }
                        }

                        PhotoToolTab.BLUR -> {
                            AdjustmentSlider("Full Blur", state.blurRadius, 0f..22f) { v -> viewModel.updateState { it.copy(blurRadius = v) } }
                            AdjustmentSlider("Portrait Background Blur", state.backgroundBlurRadius, 0f..22f) { v -> viewModel.updateState { it.copy(backgroundBlurRadius = v) } }
                            Text("Backdrop Color (for cutouts)", style = MaterialTheme.typography.labelMedium)
                            val swatches = listOf<Long?>(null, 0xFF0D0F18, 0xFFFFFFFF, 0xFFFF3D68, 0xFF00E5FF, 0xFF8B5CF6)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(swatches) { hex ->
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(hex?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .clickable { viewModel.updateState { it.copy(backgroundReplacementHex = hex) } }
                                    )
                                }
                            }
                        }

                        PhotoToolTab.TEXT -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = textDraft,
                                    onValueChange = { textDraft = it },
                                    placeholder = { Text("Enter photo text...") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                Button(onClick = {
                                    if (textDraft.isNotBlank()) {
                                        viewModel.addText(textDraft.trim())
                                        textDraft = ""
                                    }
                                }) { Text("Add") }
                            }
                            if (state.textLayers.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(TextFontStyle.entries) { font ->
                                        FilterChip(
                                            selected = state.textLayers.last().fontStyle == font,
                                            onClick = {
                                                val last = state.textLayers.last()
                                                viewModel.updateState {
                                                    it.copy(textLayers = it.textLayers.dropLast(1) + last.copy(fontStyle = font))
                                                }
                                            },
                                            label = { Text(font.displayName) }
                                        )
                                    }
                                }
                            }
                        }

                        PhotoToolTab.STICKER -> {
                            OutlinedButton(onClick = {
                                stickerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Text("Import Custom Sticker")
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(listOf("✨", "🔥", "❤️", "📸", "🌈", "🎉", "😎", "💫")) { emoji ->
                                    Text(
                                        text = emoji,
                                        fontSize = 28.sp,
                                        modifier = Modifier.clickable { viewModel.addSticker(StickerKind.EMOJI, emoji) }.padding(4.dp)
                                    )
                                }
                            }
                        }

                        PhotoToolTab.AI -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.runAiPhotoEdit("Enhance photo lighting, sharpness, clarity, and balanced natural color like a DSLR camera.", "Enhance") },
                                    modifier = Modifier.weight(1f)
                                ) { Text("AI Enhance") }
                                Button(
                                    onClick = { viewModel.runAiPhotoEdit("Retouch portrait naturally: smooth skin blemishes subtly while preserving realistic texture and bright eyes.", "Retouch") },
                                    modifier = Modifier.weight(1f)
                                ) { Text("AI Retouch") }
                            }
                            Button(
                                onClick = { viewModel.runAiPhotoEdit("Isolate the main subject cleanly and place it on a pure solid studio #FFFFFF background.", "Cutout") },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("AI Background Remover / Cutout") }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = bgReplacePrompt,
                                    onValueChange = { bgReplacePrompt = it },
                                    placeholder = { Text("New background (e.g. neon Tokyo street)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                Button(onClick = {
                                    if (bgReplacePrompt.isNotBlank()) {
                                        viewModel.runAiPhotoEdit("Keep the main foreground subject intact and replace the background with: $bgReplacePrompt", "BG Replace")
                                    }
                                }) { Text("Apply") }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = objectRemovePrompt,
                                    onValueChange = { objectRemovePrompt = it },
                                    placeholder = { Text("Object to remove (e.g. person on left)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                Button(onClick = {
                                    if (objectRemovePrompt.isNotBlank()) {
                                        viewModel.runAiPhotoEdit("Cleanly remove '$objectRemovePrompt' from the photo and fill in the background naturally.", "Object Remove")
                                    }
                                }) { Text("Erase") }
                            }
                        }
                    }
                }
            }

            // Bottom Tool Strip
            Surface(color = MaterialTheme.colorScheme.surface) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(PhotoToolTab.entries) { tab ->
                        val sel = tab == activeTab
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent)
                                .clickable { viewModel.selectTab(tab) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = when (tab) {
                                    PhotoToolTab.TRANSFORM -> Icons.Rounded.Crop
                                    PhotoToolTab.FILTERS -> Icons.Rounded.PhotoFilter
                                    PhotoToolTab.ADJUST -> Icons.Rounded.Tune
                                    PhotoToolTab.HSL -> Icons.Rounded.Palette
                                    PhotoToolTab.BLUR -> Icons.Rounded.BlurOn
                                    PhotoToolTab.TEXT -> Icons.Rounded.TextFields
                                    PhotoToolTab.STICKER -> Icons.Rounded.SentimentSatisfiedAlt
                                    PhotoToolTab.AI -> Icons.Rounded.AutoAwesome
                                },
                                contentDescription = tab.label,
                                tint = if (sel) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(tab.label, style = MaterialTheme.typography.labelSmall, color = if (sel) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp))
    }

    savedResult?.let { saved ->
        AlertDialog(
            onDismissRequest = { viewModel.clearSavedResult() },
            icon = { Icon(Icons.Rounded.CheckCircle, null, tint = EmeraldSuccess) },
            title = { Text("Photo Saved to Gallery") },
            text = { Text("${saved.fileName}\n${saved.displayPath}") },
            confirmButton = {
                Button(onClick = {
                    MediaStoreExporter.launchShareIntent(context, saved.contentUri, "image/*", saved.fileName)
                }) {
                    Icon(Icons.Rounded.Share, null)
                    Spacer(Modifier.width(6.dp))
                    Text(strings.shareBtn)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.clearSavedResult() }) { Text("Done") }
            }
        )
    }
}
