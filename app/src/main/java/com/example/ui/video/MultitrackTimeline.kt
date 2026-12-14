package com.example.ui.video

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.TransitionType
import com.example.model.VideoProjectState
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.VioletTertiary
import java.io.File
import java.util.Locale

@Composable
fun MultitrackTimeline(
    project: VideoProjectState,
    playheadMs: Long,
    timelineZoom: Float,
    selectedClipId: String?,
    selectedAudioId: String?,
    selectedTextId: String?,
    selectedStickerId: String?,
    selectedPipId: String?,
    canUndo: Boolean,
    canRedo: Boolean,
    hasClipboard: Boolean,
    onScrub: (Long) -> Unit,
    onZoomChange: (Float) -> Unit,
    onSelectClip: (String) -> Unit,
    onSelectAudio: (String) -> Unit,
    onSelectText: (String) -> Unit,
    onSelectSticker: (String) -> Unit,
    onSelectPip: (String) -> Unit,
    onAddClip: () -> Unit,
    onSplitAtPlayhead: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit
) {
    val pxPerSec = (56f * timelineZoom).dp
    val totalMs = project.totalDurationMs.coerceAtLeast(5000L)
    val totalWidthDp = pxPerSec * (totalMs / 1000f) + 120.dp
    val scrollState = rememberScrollState()
    val density = LocalDensity.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
    ) {
        // Timeline Precision Action Bar: Undo/Redo, Split, Copy/Paste, Zoom, Timecode
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(36.dp).testTag("timeline_undo")) {
                    Icon(Icons.Rounded.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(36.dp).testTag("timeline_redo")) {
                    Icon(Icons.Rounded.Redo, contentDescription = "Redo", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onSplitAtPlayhead, modifier = Modifier.size(36.dp).testTag("timeline_split")) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = "Split", modifier = Modifier.size(18.dp), tint = CoralPrimary)
                }
                IconButton(onClick = onCopy, modifier = Modifier.size(36.dp).testTag("timeline_copy")) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(17.dp))
                }
                IconButton(onClick = onPaste, enabled = hasClipboard, modifier = Modifier.size(36.dp).testTag("timeline_paste")) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = "Paste", modifier = Modifier.size(17.dp))
                }
            }

            Text(
                text = "${formatTimecode(playheadMs)} / ${formatTimecode(project.totalDurationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.secondary
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onZoomChange(timelineZoom - 0.35f) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { onZoomChange(timelineZoom + 0.35f) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Zoom in", modifier = Modifier.size(18.dp))
                }
            }
        }

        // Scrollable Multitrack Canvas + Scrubbing Playhead
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .horizontalScroll(scrollState)
                .pointerInput(totalMs, pxPerSec) {
                    val pxPerMs = with(density) { pxPerSec.toPx() } / 1000f
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val deltaMs = (dragAmount / pxPerMs).toLong()
                        onScrub((playheadMs + deltaMs).coerceIn(0L, project.totalDurationMs))
                    }
                }
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.width(totalWidthDp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Time Ruler
                Row(modifier = Modifier.height(18.dp), verticalAlignment = Alignment.CenterVertically) {
                    val secCount = ((totalMs / 1000L).toInt() + 1).coerceAtLeast(5)
                    for (s in 0..secCount) {
                        Box(modifier = Modifier.width(pxPerSec)) {
                            Text(
                                text = "${s}s",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Track 1: Video Track (Thumbnails + Transitions + Add button)
                Row(
                    modifier = Modifier.height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    project.clips.forEach { clip ->
                        val widthDp = (pxPerSec * (clip.effectiveDurationMs / 1000f)).coerceAtLeast(48.dp)
                        val isSel = clip.id == selectedClipId
                        Box(
                            modifier = Modifier
                                .width(widthDp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (isSel) 2.dp else 1.dp,
                                    color = if (isSel) CoralPrimary else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onSelectClip(clip.id) }
                                .testTag("timeline_clip_${clip.id}")
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                val thumbs = clip.thumbnailPaths
                                if (thumbs.isNotEmpty()) {
                                    thumbs.forEach { path ->
                                        AsyncImage(
                                            model = File(path),
                                            contentDescription = null,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(3.dp),
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xB30B0D14)
                            ) {
                                Text(
                                    text = "${clip.displayName} ${if (clip.speed != 1f) "${clip.speed}x" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (clip.transitionAfter != TransitionType.NONE) {
                            Surface(
                                shape = CircleShape,
                                color = VioletTertiary,
                                modifier = Modifier.size(18.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("T", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onAddClip)
                            .testTag("timeline_add_clip_button"),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, CoralPrimary)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add clip", tint = CoralPrimary)
                        }
                    }
                }

                // Track 2: Audio Track with Real Waveforms
                Box(modifier = Modifier.height(30.dp).fillMaxWidth()) {
                    if (project.audioTracks.isEmpty()) {
                        TrackPlaceholderPill(Icons.Rounded.MusicNote, "Audio Track", Color(0xFF1B2B38))
                    } else {
                        project.audioTracks.forEach { audio ->
                            val offsetDp = pxPerSec * (audio.startTimeMs / 1000f)
                            val widthDp = (pxPerSec * (audio.effectiveDurationMs / 1000f)).coerceAtLeast(48.dp)
                            val isSel = audio.id == selectedAudioId
                            Surface(
                                modifier = Modifier
                                    .offset(x = offsetDp)
                                    .width(widthDp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectAudio(audio.id) },
                                color = Color(0xFF0E3A47),
                                border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) CyanSecondary else CyanSecondary.copy(alpha = 0.45f))
                            ) {
                                Box(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val samples = audio.waveformSamples
                                        if (samples.isNotEmpty()) {
                                            val step = size.width / samples.size
                                            samples.forEachIndexed { idx, amp ->
                                                val h = (amp * size.height * 0.78f).coerceAtLeast(3f)
                                                val x = idx * step + step / 2f
                                                drawLine(
                                                    color = CyanSecondary.copy(alpha = 0.65f),
                                                    start = Offset(x, size.height / 2f - h / 2f),
                                                    end = Offset(x, size.height / 2f + h / 2f),
                                                    strokeWidth = (step * 0.55f).coerceIn(1.5f, 4f)
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = audio.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.align(Alignment.CenterStart)
                                    )
                                }
                            }
                        }
                    }
                }

                // Track 3: PIP / Overlay Track
                Box(modifier = Modifier.height(24.dp).fillMaxWidth()) {
                    if (project.pipOverlays.isEmpty()) {
                        TrackPlaceholderPill(Icons.Rounded.Layers, "Overlay / PIP", Color(0xFF231D38))
                    } else {
                        project.pipOverlays.forEach { pip ->
                            val offsetDp = pxPerSec * (pip.startTimeMs / 1000f)
                            val widthDp = (pxPerSec * (pip.durationMs / 1000f)).coerceAtLeast(44.dp)
                            val isSel = pip.id == selectedPipId
                            TimedTrackChip(
                                offsetDp = offsetDp,
                                widthDp = widthDp,
                                label = if (pip.isVideo) "PIP Video" else "PIP Image",
                                bg = Color(0xFF3A2463),
                                border = if (isSel) Color.White else VioletTertiary,
                                onClick = { onSelectPip(pip.id) }
                            )
                        }
                    }
                }

                // Track 4: Text & Captions Track
                Box(modifier = Modifier.height(24.dp).fillMaxWidth()) {
                    if (project.textLayers.isEmpty()) {
                        TrackPlaceholderPill(Icons.Rounded.TextFields, "Text & Captions", Color(0xFF2E1E2B))
                    } else {
                        project.textLayers.forEach { txt ->
                            val offsetDp = pxPerSec * (txt.startTimeMs / 1000f)
                            val widthDp = (pxPerSec * (txt.durationMs / 1000f)).coerceAtLeast(44.dp)
                            val isSel = txt.id == selectedTextId
                            TimedTrackChip(
                                offsetDp = offsetDp,
                                widthDp = widthDp,
                                label = if (txt.isCaption) "CC: ${txt.text}" else txt.text,
                                bg = if (txt.isCaption) Color(0xFF5B2145) else Color(0xFF701A35),
                                border = if (isSel) Color.White else CoralPrimary,
                                onClick = { onSelectText(txt.id) }
                            )
                        }
                    }
                }

                // Track 5: Sticker Track
                Box(modifier = Modifier.height(24.dp).fillMaxWidth()) {
                    if (project.stickerLayers.isEmpty()) {
                        TrackPlaceholderPill(Icons.Rounded.SentimentSatisfiedAlt, "Stickers", Color(0xFF2B261A))
                    } else {
                        project.stickerLayers.forEach { st ->
                            val offsetDp = pxPerSec * (st.startTimeMs / 1000f)
                            val widthDp = (pxPerSec * (st.durationMs / 1000f)).coerceAtLeast(44.dp)
                            val isSel = st.id == selectedStickerId
                            TimedTrackChip(
                                offsetDp = offsetDp,
                                widthDp = widthDp,
                                label = st.content,
                                bg = Color(0xFF5C4314),
                                border = if (isSel) Color.White else Color(0xFFFFB020),
                                onClick = { onSelectSticker(st.id) }
                            )
                        }
                    }
                }
            }

            // Vertical Playhead Needle
            val playheadX = pxPerSec * (playheadMs / 1000f)
            Box(
                modifier = Modifier
                    .offset(x = playheadX)
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .background(Color.White)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .align(Alignment.TopCenter)
                        .background(CoralPrimary, CircleShape)
                )
            }
        }
    }
}

@Composable
private fun TrackPlaceholderPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, color: Color) {
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(7.dp))
            .background(color.copy(alpha = 0.55f))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(12.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
    }
}

@Composable
private fun TimedTrackChip(
    offsetDp: Dp,
    widthDp: Dp,
    label: String,
    bg: Color,
    border: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .offset(x = offsetDp)
            .width(widthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick),
        color = bg,
        border = BorderStroke(1.5.dp, border)
    ) {
        Box(modifier = Modifier.padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatTimecode(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    val tenths = (ms % 1000) / 100
    return String.format(Locale.US, "%02d:%02d.%d", min, sec, tenths)
}
