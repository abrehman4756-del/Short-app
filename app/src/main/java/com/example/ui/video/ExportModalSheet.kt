package com.example.ui.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalAppStrings
import com.example.media.MediaStoreExporter
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.EmeraldSuccess
import com.example.viewmodel.ExportUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportModalSheet(
    exportState: ExportUiState,
    defaultResolution: ExportResolution,
    defaultFps: ExportFps,
    defaultQuality: ExportQuality,
    onStartExport: (ExportResolution, ExportFps, ExportQuality, Int) -> Unit,
    onCancelExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val caps = remember { MediaStoreExporter.queryDeviceCapabilities() }

    var resolution by remember { mutableStateOf(defaultResolution) }
    var fps by remember { mutableStateOf(defaultFps) }
    var quality by remember { mutableStateOf(defaultQuality) }
    var customBitrate by remember { mutableIntStateOf(14) }

    ModalBottomSheet(onDismissRequest = {
        if (exportState !is ExportUiState.Exporting) onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (exportState) {
                is ExportUiState.Idle -> {
                    Text(strings.exportBtn, style = MaterialTheme.typography.headlineMedium)

                    Text("Resolution", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExportResolution.entries.forEach { res ->
                            val supported = MediaStoreExporter.isResolutionSupported(res, caps)
                            FilterChip(
                                selected = resolution == res,
                                enabled = supported,
                                onClick = { resolution = res },
                                label = { Text(if (supported) res.label else "${res.label}*") }
                            )
                        }
                    }

                    Text("Frame Rate", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExportFps.entries.forEach { f ->
                            val supported = MediaStoreExporter.isFpsSupported(f, caps)
                            FilterChip(
                                selected = fps == f,
                                enabled = supported,
                                onClick = { fps = f },
                                label = { Text("${f.fps} FPS") }
                            )
                        }
                    }

                    Text("Quality & Bitrate", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExportQuality.entries.forEach { q ->
                            FilterChip(
                                selected = quality == q,
                                onClick = { quality = q },
                                label = { Text(q.label) }
                            )
                        }
                    }

                    if (quality == ExportQuality.CUSTOM) {
                        Text("Custom Bitrate: $customBitrate Mbps", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = customBitrate.toFloat(),
                            onValueChange = { customBitrate = it.toInt() },
                            valueRange = 2f..40f
                        )
                    }

                    Button(
                        onClick = { onStartExport(resolution, fps, quality, customBitrate) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("confirm_export_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary)
                    ) {
                        Text("Render & Save to Gallery", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                }

                is ExportUiState.Exporting -> {
                    Text(strings.exportingTitle, style = MaterialTheme.typography.titleLarge)
                    LinearProgressIndicator(
                        progress = { exportState.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(10.dp)
                    )
                    Text(
                        "${(exportState.progress * 100).toInt()}% • Encoding MP4 via Media3...",
                        style = MaterialTheme.typography.labelMedium
                    )
                    OutlinedButton(
                        onClick = onCancelExport,
                        modifier = Modifier.fillMaxWidth().testTag("cancel_export_button")
                    ) {
                        Text(strings.cancelBtn)
                    }
                }

                is ExportUiState.Success -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = EmeraldSuccess)
                        Text(strings.exportSuccess, style = MaterialTheme.typography.titleLarge)
                    }
                    val sizeMb = String.format(Locale.US, "%.2f MB", exportState.result.fileSizeBytes / (1024f * 1024f))
                    Text(
                        "${exportState.result.fileName}\n${exportState.result.displayPath} • $sizeMb",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                MediaStoreExporter.launchShareIntent(
                                    context,
                                    exportState.result.contentUri,
                                    "video/mp4",
                                    exportState.result.fileName
                                )
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Share, null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.shareBtn)
                        }
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                            Text("Done")
                        }
                    }
                }

                is ExportUiState.Error -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                        Text("Export Failed", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.error)
                    }
                    Text(exportState.message, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text("Close")
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
