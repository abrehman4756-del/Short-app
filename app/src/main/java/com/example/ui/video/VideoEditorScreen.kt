package com.example.ui.video

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.UserPreferences
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.CoralPrimary
import com.example.viewmodel.ExportUiState
import com.example.viewmodel.VideoEditorViewModel
import com.example.viewmodel.VideoToolTab

@Composable
fun VideoEditorScreen(
    projectId: String?,
    prefs: UserPreferences,
    onNavigateBack: () -> Unit,
    viewModel: VideoEditorViewModel = viewModel()
) {
    val strings = LocalAppStrings.current
    val project by viewModel.project.collectAsStateWithLifecycle()
    val playheadMs by viewModel.playheadMs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val zoom by viewModel.timelineZoom.collectAsStateWithLifecycle()
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val selectedAudioId by viewModel.selectedAudioId.collectAsStateWithLifecycle()
    val selectedTextId by viewModel.selectedTextId.collectAsStateWithLifecycle()
    val selectedStickerId by viewModel.selectedStickerId.collectAsStateWithLifecycle()
    val selectedPipId by viewModel.selectedPipId.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val clipboard by viewModel.clipboard.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    var showExportSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(projectId) {
        viewModel.initNewOrLoad(projectId)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    BackHandler {
        viewModel.setPlaying(false)
        onNavigateBack()
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMediaUris(uris, isImage = false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Studio Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = {
                        viewModel.setPlaying(false)
                        onNavigateBack()
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.backBtn)
                    }
                    Text(
                        text = project.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }

                Button(
                    onClick = {
                        viewModel.setPlaying(false)
                        showExportSheet = true
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                    modifier = Modifier.testTag("video_export_button")
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportBtn, color = Color.White)
                }
            }

            // Live Preview Stage
            VideoPreviewStage(
                project = project,
                playheadMs = playheadMs,
                isPlaying = isPlaying,
                selectedTextId = selectedTextId,
                selectedStickerId = selectedStickerId,
                onPlayheadTick = { viewModel.setPlayhead(it) },
                onPlaybackEnded = { viewModel.setPlaying(false) },
                onImportFirstMedia = {
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
                onMoveText = { id, x, y ->
                    viewModel.selectText(id)
                    viewModel.updateSelectedText { it.copy(xFraction = x, yFraction = y) }
                },
                onMoveSticker = { id, x, y ->
                    viewModel.selectSticker(id)
                    viewModel.updateSelectedSticker { it.copy(xFraction = x, yFraction = y) }
                },
                modifier = Modifier.weight(0.42f)
            )

            // Play / Pause Transport Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${project.aspectRatio.label} • ${project.clips.size} clips",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = CircleShape,
                    color = CoralPrimary,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (project.clips.isNotEmpty()) viewModel.setPlaying(!isPlaying)
                        }
                        .testTag("video_play_pause_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White
                        )
                    }
                }
                Text(
                    text = project.activeFilterPreset,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            // Multitrack Timeline
            MultitrackTimeline(
                project = project,
                playheadMs = playheadMs,
                timelineZoom = zoom,
                selectedClipId = selectedClipId,
                selectedAudioId = selectedAudioId,
                selectedTextId = selectedTextId,
                selectedStickerId = selectedStickerId,
                selectedPipId = selectedPipId,
                canUndo = canUndo,
                canRedo = canRedo,
                hasClipboard = clipboard != null,
                onScrub = { viewModel.setPlayhead(it) },
                onZoomChange = { viewModel.setTimelineZoom(it) },
                onSelectClip = { viewModel.selectClip(it) },
                onSelectAudio = { viewModel.selectAudio(it); viewModel.selectTab(VideoToolTab.AUDIO) },
                onSelectText = { viewModel.selectText(it); viewModel.selectTab(VideoToolTab.TEXT) },
                onSelectSticker = { viewModel.selectSticker(it); viewModel.selectTab(VideoToolTab.STICKER) },
                onSelectPip = { viewModel.selectPip(it); viewModel.selectTab(VideoToolTab.PIP) },
                onAddClip = {
                    mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                },
                onSplitAtPlayhead = { viewModel.splitAtPlayhead() },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onCopy = { viewModel.copySelection() },
                onPaste = { viewModel.pasteClipboard() }
            )

            // Active Tool Panel
            Box(
                modifier = Modifier
                    .weight(0.32f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            ) {
                val selClip = project.clips.firstOrNull { it.id == selectedClipId } ?: project.clips.firstOrNull()
                val selAudio = project.audioTracks.firstOrNull { it.id == selectedAudioId } ?: project.audioTracks.firstOrNull()
                val selText = project.textLayers.firstOrNull { it.id == selectedTextId } ?: project.textLayers.firstOrNull()
                val selSticker = project.stickerLayers.firstOrNull { it.id == selectedStickerId } ?: project.stickerLayers.firstOrNull()
                val selPip = project.pipOverlays.firstOrNull { it.id == selectedPipId } ?: project.pipOverlays.firstOrNull()

                when (activeTab) {
                    VideoToolTab.CANVAS -> CanvasToolPanel(project, viewModel)
                    VideoToolTab.TRIM -> ClipEditToolPanel(selClip, viewModel)
                    VideoToolTab.SPEED -> SpeedToolPanel(selClip, viewModel)
                    VideoToolTab.AUDIO -> AudioToolPanel(selAudio, viewModel)
                    VideoToolTab.EFFECTS -> EffectsAndFiltersPanel(true, project, viewModel)
                    VideoToolTab.FILTERS -> EffectsAndFiltersPanel(false, project, viewModel)
                    VideoToolTab.TEXT -> TextAndCaptionsPanel(false, selText, viewModel)
                    VideoToolTab.CAPTIONS -> TextAndCaptionsPanel(true, selText, viewModel)
                    VideoToolTab.STICKER -> StickersToolPanel(selSticker, viewModel)
                    VideoToolTab.PIP -> PipOverlayToolPanel(selPip, viewModel)
                    VideoToolTab.TRANSITION -> TransitionToolPanel(selClip, viewModel)
                }
            }

            // Bottom Studio Tool Strip
            Surface(color = MaterialTheme.colorScheme.surface) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(VideoToolTab.entries) { tab ->
                        val isActive = tab == activeTab
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                    else Color.Transparent
                                )
                                .clickable { viewModel.selectTab(tab) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("video_tab_${tab.name.lowercase()}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = tabIcon(tab),
                                contentDescription = tab.label,
                                tint = if (isActive) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isActive) CoralPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp)
        )
    }

    if (showExportSheet) {
        ExportModalSheet(
            exportState = exportState,
            defaultResolution = prefs.defaultResolution,
            defaultFps = prefs.defaultFps,
            defaultQuality = prefs.defaultQuality,
            onStartExport = { res, fps, q, customMbps ->
                viewModel.startExport(res, fps, q, customMbps)
            },
            onCancelExport = { viewModel.cancelExport() },
            onDismiss = {
                if (exportState !is ExportUiState.Exporting) {
                    viewModel.resetExportState()
                    showExportSheet = false
                }
            }
        )
    }
}

private fun tabIcon(tab: VideoToolTab): ImageVector = when (tab) {
    VideoToolTab.CANVAS -> Icons.Rounded.AspectRatio
    VideoToolTab.TRIM -> Icons.Rounded.ContentCut
    VideoToolTab.SPEED -> Icons.Rounded.Speed
    VideoToolTab.AUDIO -> Icons.Rounded.MusicNote
    VideoToolTab.TEXT -> Icons.Rounded.TextFields
    VideoToolTab.STICKER -> Icons.Rounded.SentimentSatisfiedAlt
    VideoToolTab.EFFECTS -> Icons.Rounded.AutoFixHigh
    VideoToolTab.FILTERS -> Icons.Rounded.Tune
    VideoToolTab.PIP -> Icons.Rounded.Layers
    VideoToolTab.CAPTIONS -> Icons.Rounded.ClosedCaption
    VideoToolTab.TRANSITION -> Icons.Rounded.SwapHoriz
}
