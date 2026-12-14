package com.example.ui.ai

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.local.UserPreferences
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.VioletTertiary
import com.example.viewmodel.AiToolKind
import com.example.viewmodel.AiToolResultState
import com.example.viewmodel.AiToolsViewModel
import kotlinx.coroutines.launch

@Composable
fun AiToolsScreen(
    prefs: UserPreferences,
    onOpenVideoProject: (String) -> Unit,
    onOpenPhotoProject: (String) -> Unit,
    viewModel: AiToolsViewModel = viewModel()
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    val selectedTool by viewModel.selectedTool.collectAsStateWithLifecycle()
    val resultState by viewModel.resultState.collectAsStateWithLifecycle()
    val selectedPhotoUri by viewModel.selectedPhotoUri.collectAsStateWithLifecycle()
    val selectedVideoUri by viewModel.selectedVideoUri.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var promptInput by remember { mutableStateOf("") }
    var voiceTone by remember { mutableStateOf("Energetic & Engaging") }
    var voicePitch by remember { mutableFloatStateOf(1.0f) }
    var voiceSpeed by remember { mutableFloatStateOf(1.0f) }

    val previewAudioPlayer = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) { onDispose { previewAudioPlayer.release() } }

    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setPhotoUri(uri)
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setVideoUri(uri)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(strings.aiTools, style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Powered by Firebase AI Logic (Gemini & Nano Banana)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "${prefs.aiCallsToday}/${prefs.dailyAiQuota} today",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Tool Selector Carousel (All 12 AI Tools)
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(AiToolKind.entries) { tool ->
                        val isSel = tool == selectedTool
                        Surface(
                            modifier = Modifier
                                .width(164.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { viewModel.selectTool(tool) }
                                .testTag("ai_tool_${tool.name.lowercase()}"),
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) CoralPrimary else MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSel) CoralPrimary else VioletTertiary.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = tool.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSel) Color.White else VioletTertiary,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(tool.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(tool.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            }
                        }
                    }
                }
            }

            // Active Tool Configuration Card
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = CoralPrimary)
                            Text(selectedTool.title, style = MaterialTheme.typography.titleLarge)
                        }

                        // Media pickers when required
                        when (selectedTool) {
                            AiToolKind.BG_REMOVER, AiToolKind.BG_REPLACE, AiToolKind.PHOTO_ENHANCER,
                            AiToolKind.AI_RETOUCH, AiToolKind.OBJECT_REMOVER, AiToolKind.AI_CUTOUT -> {
                                OutlinedButton(
                                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Image, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (selectedPhotoUri != null) "Photo Selected (Tap to Change)" else "Select Photo from Gallery")
                                }
                            }
                            AiToolKind.AUTO_CAPTIONS, AiToolKind.VIDEO_EFFECTS, AiToolKind.VIDEO_ENHANCER -> {
                                OutlinedButton(
                                    onClick = { videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.VideoLibrary, null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (selectedVideoUri != null) "Video Selected (Tap to Change)" else "Select Video from Gallery")
                                }
                            }
                            else -> Unit
                        }

                        // Prompt field when needed
                        when (selectedTool) {
                            AiToolKind.IMAGE_GEN, AiToolKind.BG_REPLACE, AiToolKind.OBJECT_REMOVER,
                            AiToolKind.AI_TTS, AiToolKind.VOICE_TOOLS, AiToolKind.VIDEO_EFFECTS -> {
                                val hint = when (selectedTool) {
                                    AiToolKind.IMAGE_GEN -> "Describe the image to create..."
                                    AiToolKind.BG_REPLACE -> "Describe new background (e.g. sunset beach)..."
                                    AiToolKind.OBJECT_REMOVER -> "Describe object to remove (e.g. microphone stand)..."
                                    AiToolKind.AI_TTS -> "Enter exact text to speak..."
                                    AiToolKind.VOICE_TOOLS -> "Enter video topic for AI script + voice..."
                                    else -> "Describe desired look (e.g. neon cyberpunk)..."
                                }
                                OutlinedTextField(
                                    value = promptInput,
                                    onValueChange = { promptInput = it },
                                    label = { Text(hint) },
                                    modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input"),
                                    minLines = 2
                                )
                            }
                            else -> Unit
                        }

                        if (selectedTool == AiToolKind.AI_TTS || selectedTool == AiToolKind.VOICE_TOOLS) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(listOf("Energetic", "Calm Documentary", "Dramatic Trailer", "Friendly Vlog")) { tone ->
                                    FilterChip(selected = voiceTone == tone, onClick = { voiceTone = tone }, label = { Text(tone) })
                                }
                            }
                            Text("Pitch (${String.format("%.2f", voicePitch)}) • Speed (${String.format("%.2f", voiceSpeed)})", style = MaterialTheme.typography.labelSmall)
                            Slider(value = voicePitch, onValueChange = { voicePitch = it }, valueRange = 0.6f..1.6f)
                            Slider(value = voiceSpeed, onValueChange = { voiceSpeed = it }, valueRange = 0.7f..1.4f)
                        }

                        Button(
                            onClick = {
                                when (selectedTool) {
                                    AiToolKind.IMAGE_GEN -> viewModel.runImageGeneration(promptInput)
                                    AiToolKind.BG_REMOVER, AiToolKind.BG_REPLACE, AiToolKind.PHOTO_ENHANCER,
                                    AiToolKind.AI_RETOUCH, AiToolKind.OBJECT_REMOVER, AiToolKind.AI_CUTOUT ->
                                        viewModel.runPhotoAiTool(selectedTool, promptInput)
                                    AiToolKind.AUTO_CAPTIONS -> viewModel.runAutoCaptions()
                                    AiToolKind.AI_TTS -> viewModel.runTtsAndVoiceTool(promptInput, voiceTone, voicePitch, voiceSpeed, rewriteWithGemini = false)
                                    AiToolKind.VOICE_TOOLS -> viewModel.runTtsAndVoiceTool(promptInput, voiceTone, voicePitch, voiceSpeed, rewriteWithGemini = true)
                                    AiToolKind.VIDEO_EFFECTS, AiToolKind.VIDEO_ENHANCER -> viewModel.runVideoAiAnalysis(selectedTool, promptInput)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("ai_run_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Run ${selectedTool.title}", color = Color.White)
                        }
                    }
                }
            }

            // Real Output / Error Area
            item {
                when (val state = resultState) {
                    is AiToolResultState.Idle -> Unit
                    is AiToolResultState.Loading -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = CyanSecondary)
                                Text(state.label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    is AiToolResultState.ImageSuccess -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, CyanSecondary)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(state.title, style = MaterialTheme.typography.titleMedium)
                                Image(
                                    bitmap = state.bitmap.asImageBitmap(),
                                    contentDescription = state.title,
                                    modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { viewModel.saveResultBitmapToGallery(state.bitmap) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Save, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val id = viewModel.createPhotoProjectFromBitmap(state.bitmap, state.title)
                                                onOpenPhotoProject(id)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Edit Photo")
                                    }
                                }
                            }
                        }
                    }
                    is AiToolResultState.CaptionsSuccess -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, CyanSecondary)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Generated ${state.captions.size} Captions", style = MaterialTheme.typography.titleMedium)
                                state.captions.take(6).forEach { c ->
                                    Text("• [${c.startTimeMs / 1000f}s] ${c.text}", style = MaterialTheme.typography.bodyMedium)
                                }
                                Button(
                                    onClick = {
                                        scope.launch {
                                            viewModel.createVideoProjectWithAiCaptions(state.captions)?.let(onOpenVideoProject)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Open in Video Editor Timeline")
                                }
                            }
                        }
                    }
                    is AiToolResultState.AudioSuccess -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, CyanSecondary)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Voiceover Ready", style = MaterialTheme.typography.titleMedium)
                                Text(state.scriptText, style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            previewAudioPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(state.file)))
                                            previewAudioPlayer.prepare()
                                            previewAudioPlayer.play()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play Voice")
                                    }
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                val id = viewModel.createVideoProjectWithVoiceover(state.file, "AI Voiceover")
                                                onOpenVideoProject(id)
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Add to Video")
                                    }
                                }
                            }
                        }
                    }
                    is AiToolResultState.VideoRecipeSuccess -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, CyanSecondary)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(state.recipe.title, style = MaterialTheme.typography.titleMedium)
                                Text(state.recipe.summary, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "FX: ${state.recipe.effect.displayName} • Contrast: ${String.format("%.2f", state.recipe.adjustments.contrast)} • Saturation: ${String.format("%.2f", state.recipe.adjustments.saturation)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = CyanSecondary
                                )
                                Button(
                                    onClick = {
                                        scope.launch {
                                            val id = viewModel.createVideoProjectWithAiRecipe(state.recipe, state.sourceVideoUri)
                                            onOpenVideoProject(id)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Apply Look in Video Editor")
                                }
                            }
                        }
                    }
                    is AiToolResultState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                                Column {
                                    Text("AI Request Failed", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                                    Text(state.message, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}
