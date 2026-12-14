package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.StorageStats
import com.example.data.local.UserPreferences
import com.example.i18n.LocalAppStrings
import com.example.model.ExportFps
import com.example.model.ExportQuality
import com.example.model.ExportResolution
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    storageStats: StorageStats,
    onRefreshStorage: () -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onOpenLanguagePicker: () -> Unit,
    onUpdateExportDefaults: (ExportResolution, ExportFps, ExportQuality) -> Unit,
    onClearTempFiles: suspend () -> Long
) {
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogBody by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { onRefreshStorage() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
    ) {
        SnackbarHost(hostState = snackbarHostState)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    text = strings.settings,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            // Appearance: Dark / Light Mode
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (prefs.isDarkMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(strings.themeSetting, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (prefs.isDarkMode) strings.darkMode else strings.lightMode,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = prefs.isDarkMode,
                            onCheckedChange = onToggleDarkMode,
                            modifier = Modifier.testTag("settings_dark_mode_switch")
                        )
                    }
                }
            }

            // Language Picker
            item {
                SettingsActionRow(
                    icon = Icons.Rounded.Translate,
                    title = strings.languageSetting,
                    subtitle = "${prefs.language.nativeName} (${prefs.language.englishName})",
                    testTag = "settings_language_row",
                    onClick = onOpenLanguagePicker
                )
            }

            // Export Preferences
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.HighQuality, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text(strings.exportPrefs, style = MaterialTheme.typography.titleMedium)
                        }
                        Text("Resolution", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(ExportResolution.P720, ExportResolution.P1080, ExportResolution.QHD_2K, ExportResolution.UHD_4K).forEach { res ->
                                FilterChip(
                                    selected = prefs.defaultResolution == res,
                                    onClick = { onUpdateExportDefaults(res, prefs.defaultFps, prefs.defaultQuality) },
                                    label = { Text(res.label) }
                                )
                            }
                        }
                        Text("Frame Rate & Quality", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExportFps.entries.forEach { fps ->
                                FilterChip(
                                    selected = prefs.defaultFps == fps,
                                    onClick = { onUpdateExportDefaults(prefs.defaultResolution, fps, prefs.defaultQuality) },
                                    label = { Text("${fps.fps} FPS") }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(ExportQuality.LOW, ExportQuality.MEDIUM, ExportQuality.HIGH).forEach { q ->
                                FilterChip(
                                    selected = prefs.defaultQuality == q,
                                    onClick = { onUpdateExportDefaults(prefs.defaultResolution, prefs.defaultFps, q) },
                                    label = { Text(q.label) }
                                )
                            }
                        }
                    }
                }
            }

            // Storage & Clear Temp Files
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.storageManagement, style = MaterialTheme.typography.titleMedium)
                        }
                        val tempMb = String.format(Locale.US, "%.2f MB", storageStats.tempCacheBytes / (1024f * 1024f))
                        val projMb = String.format(Locale.US, "%.2f MB", storageStats.projectsBytes / (1024f * 1024f))
                        Text(
                            "Temporary Cache: $tempMb • Saved Projects & Thumbnails: $projMb",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                scope.launch {
                                    val freed = onClearTempFiles()
                                    val freedMb = String.format(Locale.US, "%.2f MB", freed / (1024f * 1024f))
                                    snackbarHostState.showSnackbar("${strings.tempClearedMsg} ($freedMb)")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("settings_clear_temp_button")
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null)
                            Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                            Text(strings.clearTempFiles)
                        }
                    }
                }
            }

            // Legal, Support, About
            item {
                SettingsActionRow(
                    icon = Icons.Rounded.PrivacyTip,
                    title = strings.privacyPolicy,
                    subtitle = "Local-first media processing & App Check AI safety",
                    onClick = {
                        infoDialogTitle = strings.privacyPolicy
                        infoDialogBody = "Short App processes your video, photo, and collage projects locally on your device. " +
                            "Media selection uses the zero-permission Android Photo Picker. When you explicitly invoke an AI Tool, " +
                            "the selected prompt, frame, or audio snippet is securely sent to Gemini via Firebase AI Logic protected by App Check."
                    }
                )
            }
            item {
                SettingsActionRow(
                    icon = Icons.Rounded.Description,
                    title = strings.termsConditions,
                    subtitle = "Built-in audio licensing & creator usage terms",
                    onClick = {
                        infoDialogTitle = strings.termsConditions
                        infoDialogBody = "Built-in music tracks and sound effects are procedurally synthesized royalty-free assets cleared for personal and commercial creator videos. " +
                            "Ensure you hold rights to any external videos, images, or audio imported from your device."
                    }
                )
            }
            item {
                SettingsActionRow(
                    icon = Icons.AutoMirrored.Rounded.HelpOutline,
                    title = strings.helpSupport,
                    subtitle = "Tips for timeline editing, AI captions & 4K export",
                    onClick = {
                        infoDialogTitle = strings.helpSupport
                        infoDialogBody = "• Video Editor: Import clips via Photo Picker, scrub the timeline, split at the playhead, add audio/text/stickers/PIP, and tap Export.\n" +
                            "• Photo & Collage: Adjust HSL/filters or pick from 110+ collage layouts and Save directly to Pictures/ShortApp.\n" +
                            "• AI Tools: Requires internet and Firebase App Check; image generation (Nano Banana) requires Firebase Blaze billing."
                    }
                )
            }
            item {
                SettingsActionRow(
                    icon = Icons.Rounded.Info,
                    title = strings.aboutApp,
                    subtitle = "Short App Studio • v1.0.0 (Native Kotlin + Media3 + Gemini)",
                    onClick = {
                        infoDialogTitle = strings.aboutApp
                        infoDialogBody = "Short App v1.0.0\nNative Android Video, Photo, Collage & AI Editing Studio built with Jetpack Compose, Material 3, AndroidX Media3 Transformer, Room, and Firebase AI Logic."
                    }
                )
            }
        }
    }

    if (infoDialogTitle != null) {
        AlertDialog(
            onDismissRequest = { infoDialogTitle = null },
            title = { Text(infoDialogTitle!!) },
            text = { Text(infoDialogBody) },
            confirmButton = {
                TextButton(onClick = { infoDialogTitle = null }) { Text("OK") }
            }
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String = "",
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
