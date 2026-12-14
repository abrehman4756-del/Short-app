package com.example.ui.collage

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.i18n.LocalAppStrings
import com.example.media.CollageLayouts
import com.example.media.MediaStoreExporter
import com.example.model.AspectRatioOption
import com.example.ui.theme.CoralPrimary
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import com.example.viewmodel.CollageViewModel

@Composable
fun CollageScreen(
    projectId: String?,
    onNavigateBack: () -> Unit,
    viewModel: CollageViewModel = viewModel()
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selectedCellIdx by viewModel.selectedCellIndex.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val savedResult by viewModel.savedResult.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var activeSection by remember { mutableIntStateOf(0) } // 0=Layouts, 1=Frame/BG, 2=Cell

    LaunchedEffect(projectId) { viewModel.initNewOrLoad(projectId) }
    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    BackHandler { onNavigateBack() }

    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 9)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.importPhotos(uris)
    }

    val singleReplacePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.replaceCellPhoto(selectedCellIdx, uri)
    }

    val template = remember(state.layoutId) { CollageLayouts.findById(state.layoutId) }
    val matchingTemplates = remember(state.cells.size) {
        CollageLayouts.templatesForCount(state.cells.size.coerceIn(1, 9))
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
                    Text("${strings.collageMaker} (${CollageLayouts.allTemplates.size} Layouts)", style = MaterialTheme.typography.titleMedium)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isBusy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    OutlinedButton(onClick = {
                        multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Rounded.Collections, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Photos")
                    }
                    Button(
                        onClick = { viewModel.saveCollageToGallery() },
                        colors = ButtonDefaults.buttonColors(containerColor = CoralPrimary),
                        modifier = Modifier.testTag("collage_save_button")
                    ) {
                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.saveBtn, color = Color.White)
                    }
                }
            }

            // Live Interactive Collage Canvas
            val ratio = when (state.aspectRatio) {
                AspectRatioOption.CUSTOM -> (state.customWidth.toFloat() / state.customHeight.coerceAtLeast(1)).coerceIn(0.4f, 2.2f)
                else -> state.aspectRatio.widthRatio.toFloat() / state.aspectRatio.heightRatio.toFloat()
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxWidth()
                    .background(Color(0xFF07090F))
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val fitMod = if (maxWidth / maxHeight > ratio) {
                    Modifier.height(maxHeight).aspectRatio(ratio)
                } else {
                    Modifier.fillMaxWidth().aspectRatio(ratio)
                }

                val bgBrush = state.backgroundGradientHex?.let { g ->
                    Brush.linearGradient(listOf(Color(state.backgroundColorHex), Color(g)))
                } ?: Brush.linearGradient(listOf(Color(state.backgroundColorHex), Color(state.backgroundColorHex)))

                BoxWithConstraints(
                    modifier = fitMod
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgBrush)
                        .padding(state.outerBorderDp.dp)
                ) {
                    val density = LocalDensity.current
                    val cw = maxWidth
                    val ch = maxHeight
                    val cwPx = with(density) { cw.toPx() }
                    val chPx = with(density) { ch.toPx() }

                    if (state.isFreestyle) {
                        state.cells.forEachIndexed { idx, cell ->
                            val isSel = idx == selectedCellIdx
                            val boxW = cw * cell.freeWidthFraction
                            val boxH = ch * cell.freeHeightFraction
                            Box(
                                modifier = Modifier
                                    .offset(x = cw * cell.freeX - boxW / 2f, y = ch * cell.freeY - boxH / 2f)
                                    .size(boxW, boxH)
                                    .clip(RoundedCornerShape(state.cornerRadiusDp.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(if (isSel) 2.dp else 1.dp, if (isSel) CoralPrimary else Color.Transparent, RoundedCornerShape(state.cornerRadiusDp.dp))
                                    .pointerInput(cell.id) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            viewModel.selectCell(idx)
                                            viewModel.updateSelectedCell {
                                                it.copy(
                                                    freeX = (it.freeX + drag.x / cwPx).coerceIn(0.1f, 0.9f),
                                                    freeY = (it.freeY + drag.y / chPx).coerceIn(0.1f, 0.9f)
                                                )
                                            }
                                        }
                                    }
                                    .clickable { viewModel.selectCell(idx) }
                            ) {
                                CollageCellImage(cell.imageUri, cell.zoom, cell.rotationDegrees) {
                                    viewModel.selectCell(idx)
                                    singleReplacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            }
                        }
                    } else {
                        val gap = state.innerSpacingDp.dp
                        template.slots.forEachIndexed { idx, slot ->
                            val cell = state.cells.getOrNull(idx)
                            val isSel = idx == selectedCellIdx
                            val sx = cw * slot.left
                            val sy = ch * slot.top
                            val sw = cw * (slot.right - slot.left)
                            val sh = ch * (slot.bottom - slot.top)
                            Box(
                                modifier = Modifier
                                    .offset(x = sx, y = sy)
                                    .size(sw, sh)
                                    .padding(gap / 2f)
                                    .clip(RoundedCornerShape(state.cornerRadiusDp.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(if (isSel) 2.dp else 0.dp, if (isSel) CoralPrimary else Color.Transparent, RoundedCornerShape(state.cornerRadiusDp.dp))
                                    .clickable {
                                        viewModel.selectCell(idx)
                                        if (cell?.imageUri == null) {
                                            singleReplacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    }
                            ) {
                                CollageCellImage(cell?.imageUri, cell?.zoom ?: 1f, cell?.rotationDegrees ?: 0f) {
                                    viewModel.selectCell(idx)
                                    singleReplacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            }
                        }
                    }
                }
            }

            // Section Tabs
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Layouts (${matchingTemplates.size})", "Style & BG", "Cell Adjust").forEachIndexed { i, title ->
                    FilterChip(
                        selected = activeSection == i,
                        onClick = { activeSection = i },
                        label = { Text(title) }
                    )
                }
            }

            // Controls Area
            Column(
                modifier = Modifier
                    .weight(0.38f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (activeSection) {
                    0 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Freestyle Mode (Drag & Resize)", style = MaterialTheme.typography.titleMedium)
                            Switch(
                                checked = state.isFreestyle,
                                onCheckedChange = { f -> viewModel.updateState { it.copy(isFreestyle = f) } }
                            )
                        }
                        Text("All Layout Variations (${CollageLayouts.allTemplates.size} total across 1–9 photos)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(matchingTemplates + CollageLayouts.allTemplates.take(40), key = { it.id }) { tpl ->
                                val sel = !state.isFreestyle && state.layoutId == tpl.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (sel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                    border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) CoralPrimary else MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .size(62.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { viewModel.setLayout(tpl.id) }
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                        tpl.slots.forEach { s ->
                                            drawRect(
                                                color = if (sel) CoralPrimary else CyanSecondary,
                                                topLeft = Offset(s.left * size.width, s.top * size.height),
                                                size = Size((s.right - s.left) * size.width, (s.bottom - s.top) * size.height),
                                                style = Stroke(width = 2.5f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(AspectRatioOption.entries) { ratioOpt ->
                                FilterChip(
                                    selected = state.aspectRatio == ratioOpt,
                                    onClick = { viewModel.updateState { it.copy(aspectRatio = ratioOpt) } },
                                    label = { Text(ratioOpt.label) }
                                )
                            }
                        }
                        if (state.aspectRatio == AspectRatioOption.CUSTOM) {
                            Text("Custom: ${state.customWidth} x ${state.customHeight}", style = MaterialTheme.typography.labelSmall)
                            Slider(value = state.customWidth.toFloat(), onValueChange = { w -> viewModel.updateState { it.copy(customWidth = w.toInt()) } }, valueRange = 480f..2160f)
                            Slider(value = state.customHeight.toFloat(), onValueChange = { h -> viewModel.updateState { it.copy(customHeight = h.toInt()) } }, valueRange = 480f..2160f)
                        }
                        Text("Border (${state.outerBorderDp.toInt()}dp) • Spacing (${state.innerSpacingDp.toInt()}dp) • Radius (${state.cornerRadiusDp.toInt()}dp)", style = MaterialTheme.typography.labelSmall)
                        Slider(value = state.outerBorderDp, onValueChange = { b -> viewModel.updateState { it.copy(outerBorderDp = b) } }, valueRange = 0f..36f)
                        Slider(value = state.innerSpacingDp, onValueChange = { s -> viewModel.updateState { it.copy(innerSpacingDp = s) } }, valueRange = 0f..28f)
                        Slider(value = state.cornerRadiusDp, onValueChange = { r -> viewModel.updateState { it.copy(cornerRadiusDp = r) } }, valueRange = 0f..32f)

                        Text("Background Color / Gradient", style = MaterialTheme.typography.labelLarge)
                        val bgs = listOf(
                            0xFF141824 to null,
                            0xFFFFFFFF to null,
                            0xFF000000 to null,
                            0xFFFF3D68 to 0xFF8B5CF6,
                            0xFF00E5FF to 0xFF1E3A8A,
                            0xFFFFB020 to 0xFFE11D48
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(bgs) { (c1, c2) ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (c2 != null) Brush.linearGradient(listOf(Color(c1), Color(c2)))
                                            else Brush.linearGradient(listOf(Color(c1), Color(c1)))
                                        )
                                        .clickable {
                                            viewModel.updateState { it.copy(backgroundColorHex = c1, backgroundGradientHex = c2) }
                                        }
                                )
                            }
                        }
                    }

                    2 -> {
                        val cell = state.cells.getOrNull(selectedCellIdx)
                        if (cell == null) {
                            Text("Tap a collage slot to edit or replace its photo.")
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    singleReplacePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }) { Text("Replace Photo") }
                                OutlinedButton(onClick = {
                                    viewModel.updateSelectedCell { it.copy(rotationDegrees = (it.rotationDegrees + 90f) % 360f) }
                                }) { Text("Rotate 90°") }
                            }
                            Text("Zoom: ${String.format("%.2fx", cell.zoom)}", style = MaterialTheme.typography.labelSmall)
                            Slider(value = cell.zoom, onValueChange = { z -> viewModel.updateSelectedCell { it.copy(zoom = z) } }, valueRange = 0.6f..3.0f)
                            if (state.isFreestyle) {
                                Text("Freestyle Card Size", style = MaterialTheme.typography.labelSmall)
                                Slider(value = cell.freeWidthFraction, onValueChange = { w -> viewModel.updateSelectedCell { it.copy(freeWidthFraction = w, freeHeightFraction = w) } }, valueRange = 0.2f..0.85f)
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(hostState = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }

    savedResult?.let { saved ->
        AlertDialog(
            onDismissRequest = { viewModel.clearSavedResult() },
            icon = { Icon(Icons.Rounded.CheckCircle, null, tint = EmeraldSuccess) },
            title = { Text("Collage Saved to Gallery") },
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

@Composable
private fun CollageCellImage(
    uriStr: String?,
    zoom: Float,
    rotationDegrees: Float,
    onAddClick: () -> Unit
) {
    if (uriStr.isNullOrBlank()) {
        Box(
            modifier = Modifier.fillMaxSize().clickable(onClick = onAddClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Add photo", tint = CyanSecondary)
        }
    } else {
        AsyncImage(
            model = Uri.parse(uriStr),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoom
                    scaleY = zoom
                    rotationZ = rotationDegrees
                },
            contentScale = ContentScale.Crop
        )
    }
}
