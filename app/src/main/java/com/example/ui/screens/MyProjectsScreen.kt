package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.ExportHistoryEntity
import com.example.data.local.ProjectEntity
import com.example.i18n.LocalAppStrings
import com.example.media.MediaStoreExporter
import com.example.model.ProjectType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MyProjectsScreen(
    projects: List<ProjectEntity>,
    exports: List<ExportHistoryEntity>,
    onOpenProject: (ProjectEntity) -> Unit,
    onRenameProject: (String, String) -> Unit,
    onDuplicateProject: (String) -> Unit,
    onDeleteProject: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var filterType by remember { mutableStateOf<String?>(null) }
    var renamingTarget by remember { mutableStateOf<ProjectEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingTarget by remember { mutableStateOf<ProjectEntity?>(null) }

    val filtered = remember(projects, filterType) {
        if (filterType == null) projects else projects.filter { it.type == filterType }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(
            text = strings.myProjects,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = tabIndex,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.clip(RoundedCornerShape(14.dp))
        ) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Projects (${projects.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Saved Exports (${exports.size})") })
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (tabIndex == 0) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = filterType == null,
                        onClick = { filterType = null },
                        label = { Text("All") }
                    )
                }
                items(ProjectType.entries) { type ->
                    FilterChip(
                        selected = filterType == type.name,
                        onClick = { filterType = type.name },
                        label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (filtered.isEmpty()) {
                EmptyProjectsPlaceholder(strings.noProjectsYet, strings.noProjectsHint)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filtered, key = { it.id }) { project ->
                        var menuOpen by remember { mutableStateOf(false) }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onOpenProject(project) }
                                .testTag("project_card_${project.id}"),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val thumb = project.thumbnailPath?.let { File(it) }
                                    if (thumb != null && thumb.exists()) {
                                        AsyncImage(
                                            model = thumb,
                                            contentDescription = project.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            imageVector = when (project.type) {
                                                ProjectType.VIDEO.name -> Icons.Rounded.VideoLibrary
                                                ProjectType.COLLAGE.name -> Icons.Rounded.GridView
                                                else -> Icons.Rounded.AutoFixHigh
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = project.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val timeStr = SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault())
                                        .format(Date(project.updatedAt))
                                    Text(
                                        text = "${project.type} • ${project.aspectRatio}" +
                                            if (project.durationMs > 0) " • ${project.durationMs / 1000}s" else "",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = timeStr + if (project.isDraft) " • Draft" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Box {
                                    IconButton(onClick = { menuOpen = true }) {
                                        Icon(Icons.Rounded.MoreVert, contentDescription = "Project options")
                                    }
                                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                        DropdownMenuItem(
                                            text = { Text(strings.renameBtn) },
                                            leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) },
                                            onClick = {
                                                menuOpen = false
                                                renamingTarget = project
                                                renameText = project.title
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.duplicate) },
                                            leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                            onClick = {
                                                menuOpen = false
                                                onDuplicateProject(project.id)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(strings.deleteBtn, color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error)
                                            },
                                            onClick = {
                                                menuOpen = false
                                                deletingTarget = project
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (exports.isEmpty()) {
                EmptyProjectsPlaceholder("No Exported Media Yet", "Exported videos, photos, and collages appear here with quick Share.")
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(exports, key = { it.id }) { item ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val mb = String.format(Locale.US, "%.2f MB", item.fileSizeBytes / (1024f * 1024f))
                                    Text(
                                        "${item.mediaType} • ${item.resolutionLabel} • $mb",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                IconButton(onClick = {
                                    val mime = if (item.mediaType == "VIDEO") "video/mp4" else "image/*"
                                    MediaStoreExporter.launchShareIntent(context, Uri.parse(item.contentUri), mime, item.fileName)
                                }) {
                                    Icon(Icons.Rounded.Share, contentDescription = strings.shareBtn)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (renamingTarget != null) {
        AlertDialog(
            onDismissRequest = { renamingTarget = null },
            title = { Text(strings.renameBtn) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = renamingTarget
                    if (target != null && renameText.isNotBlank()) {
                        onRenameProject(target.id, renameText.trim())
                    }
                    renamingTarget = null
                }) { Text(strings.saveBtn) }
            },
            dismissButton = {
                TextButton(onClick = { renamingTarget = null }) { Text(strings.cancelBtn) }
            }
        )
    }

    if (deletingTarget != null) {
        AlertDialog(
            onDismissRequest = { deletingTarget = null },
            title = { Text(strings.deleteBtn) },
            text = { Text("Delete \"${deletingTarget?.title}\" from local storage?") },
            confirmButton = {
                TextButton(onClick = {
                    deletingTarget?.let { onDeleteProject(it.id) }
                    deletingTarget = null
                }) { Text(strings.deleteBtn, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deletingTarget = null }) { Text(strings.cancelBtn) }
            }
        )
    }
}

@Composable
private fun EmptyProjectsPlaceholder(title: String, hint: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.FolderOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            )
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
