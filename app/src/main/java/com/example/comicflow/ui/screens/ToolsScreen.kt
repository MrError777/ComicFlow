package com.example.comicflow.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.comicflow.AppContainer
import com.example.comicflow.core.model.ImageFormat
import com.example.comicflow.core.model.ProcessingJobState
import com.example.comicflow.core.model.UpscaleMethod
import com.example.comicflow.ui.components.BeforeAfterSplitComparison
import com.example.comicflow.ui.components.LabeledSliderRow
import com.example.comicflow.ui.components.formatBytesHuman
import com.example.comicflow.ui.tools.ToolCategory
import com.example.comicflow.ui.tools.ToolsUiState
import com.example.comicflow.ui.tools.ToolsViewModel

@Composable
fun ToolsScreen(
    container: AppContainer,
    toolsViewModel: ToolsViewModel,
    onAnalyzeZipBundle: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by toolsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val studioImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) toolsViewModel.loadStudioImage(uri) }

    val studioDocPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) toolsViewModel.loadStudioImage(uri) }

    val studioExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri -> if (uri != null) toolsViewModel.exportStudioOutputToUri(uri) }

    val converterPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) toolsViewModel.loadConverterImage(uri) }

    val converterExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(state.conversionConfig.targetFormat.mimeType)
    ) { uri -> if (uri != null) toolsViewModel.exportConvertedImage(uri) }

    val multiArchivePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) toolsViewModel.setSelectedArchives(uris) }

    val bundlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onAnalyzeZipBundle(uri) }

    val archiveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri -> if (uri != null) toolsViewModel.exportLastArchiveToUri(uri) }

    val batchImagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) toolsViewModel.setBatchFiles(uris) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Processing & Archive Studio", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ToolCategory.entries) { cat ->
                    FilterChip(
                        selected = state.selectedCategory == cat,
                        onClick = { toolsViewModel.selectCategory(cat) },
                        label = { Text(cat.label) },
                        modifier = Modifier.testTag("tool_tab_${cat.name.lowercase()}")
                    )
                }
            }
        }

        // Active Job Progress Banner
        state.activeJob?.let { job ->
            item {
                ActiveJobCard(
                    job = job,
                    onCancel = toolsViewModel::cancelActiveJob
                )
            }
        }

        state.statusMessage?.let { msg ->
            item {
                Surface(
                    tonalElevation = 2.dp,
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = toolsViewModel::clearStatus) { Text("Dismiss") }
                    }
                }
            }
        }

        when (state.selectedCategory) {
            ToolCategory.STUDIO -> item {
                StudioCategorySection(
                    state = state,
                    onPickPhoto = {
                        studioImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onPickFile = { studioDocPicker.launch(arrayOf("image/*")) },
                    onLoadSamplePage = toolsViewModel::loadSamplePageForStudio,
                    onUpdateOptions = toolsViewModel::updateEnhancementOptions,
                    onRunProcess = toolsViewModel::runStudioProcessing,
                    onExportResult = {
                        val base = state.studioSourceName?.substringBeforeLast('.') ?: "enhanced"
                        studioExportLauncher.launch("${base}_upscaled.png")
                    }
                )
            }

            ToolCategory.CONVERTER -> item {
                ConverterCategorySection(
                    state = state,
                    onPickImage = { converterPicker.launch(arrayOf("image/*")) },
                    onUpdateConfig = toolsViewModel::updateConversionConfig,
                    onConvert = toolsViewModel::runImageConversion,
                    onExport = {
                        val base = state.converterSourceName?.substringBeforeLast('.') ?: "converted"
                        val ext = state.conversionConfig.targetFormat.extension
                        converterExportLauncher.launch("$base.$ext")
                    }
                )
            }

            ToolCategory.ARCHIVES -> item {
                ArchiveToolsCategorySection(
                    state = state,
                    onSelectArchives = { multiArchivePicker.launch(arrayOf("*/*")) },
                    onAnalyzeBundle = { bundlePicker.launch(arrayOf("application/zip", "application/x-cbz", "*/*")) },
                    onConvertToCbz = { toolsViewModel.convertFirstArchiveToCbz(recompressPages = false) },
                    onRecompressCbz = { toolsViewModel.convertFirstArchiveToCbz(recompressPages = true) },
                    onUpdateRecompress = toolsViewModel::updateArchiveRecompressSettings,
                    onUpdateSplitPages = toolsViewModel::updateSplitPages,
                    onMerge = toolsViewModel::mergeSelectedArchives,
                    onSplit = toolsViewModel::splitFirstArchiveToCache,
                    onExtract = toolsViewModel::extractFirstArchiveImages,
                    onExportGenerated = {
                        val name = state.lastGeneratedArchiveFile?.name ?: "comicflow_export.cbz"
                        archiveExportLauncher.launch(name)
                    },
                    onShareGenerated = {
                        state.lastGeneratedArchiveFile?.let { file ->
                            val intent = container.storageManager.createShareIntent(
                                file = file,
                                mimeType = "application/zip",
                                chooserTitle = "Share Comic Archive"
                            )
                            context.startActivity(Intent.createChooser(intent, "Share Archive"))
                        }
                    }
                )
            }

            ToolCategory.BATCH -> item {
                BatchQueueCategorySection(
                    state = state,
                    onPickFiles = { batchImagePicker.launch(arrayOf("image/*")) },
                    onToggleMode = toolsViewModel::setBatchMode,
                    onUpdateConfig = toolsViewModel::updateConversionConfig,
                    onRunBatch = toolsViewModel::runBatchQueue,
                    onExportBatchZip = {
                        val name = state.lastGeneratedArchiveFile?.name ?: "ComicFlow_Batch.zip"
                        archiveExportLauncher.launch(name)
                    }
                )
            }
        }
    }
}

@Composable
private fun ActiveJobCard(job: ProcessingJobState, onCancel: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(job.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                if (job.isRunning) {
                    TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel_job_button")) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cancel")
                    }
                }
            }
            if (job.isRunning) {
                LinearProgressIndicator(progress = { job.progress }, modifier = Modifier.fillMaxWidth())
            }
            Text(
                text = job.errorMessage ?: job.statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = if (job.errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (job.sourceSizeBytes != null && job.outputSizeBytes != null && job.sourceSizeBytes > 0L) {
                val diffPct = ((job.sourceSizeBytes - job.outputSizeBytes) * 100.0 / job.sourceSizeBytes)
                Text(
                    text = "Size: ${formatBytesHuman(job.sourceSizeBytes)} -> ${formatBytesHuman(job.outputSizeBytes)} (${String.format("%.1f", diffPct)}% change)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun StudioCategorySection(
    state: ToolsUiState,
    onPickPhoto: () -> Unit,
    onPickFile: () -> Unit,
    onLoadSamplePage: () -> Unit,
    onUpdateOptions: ((com.example.comicflow.core.model.EnhancementOptions) -> com.example.comicflow.core.model.EnhancementOptions) -> Unit,
    onRunProcess: () -> Unit,
    onExportResult: () -> Unit
) {
    val opts = state.enhancementOptions
    var customWText by remember(opts.customWidth) { mutableStateOf(opts.customWidth?.toString() ?: "") }
    var customHText by remember(opts.customHeight) { mutableStateOf(opts.customHeight?.toString() ?: "") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. Source Image", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPickPhoto, modifier = Modifier.weight(1f).testTag("studio_pick_photo_button")) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Photo Picker")
                    }
                    OutlinedButton(onClick = onPickFile, modifier = Modifier.weight(1f)) {
                        Text("File Picker")
                    }
                    OutlinedButton(onClick = onLoadSamplePage) {
                        Text("Sample")
                    }
                }
                state.studioSourceBitmap?.let { src ->
                    val targetDims = remember(src, opts) {
                        val tw = opts.customWidth ?: (src.width * opts.scaleFactor).toInt()
                        val th = opts.customHeight ?: (src.height * opts.scaleFactor).toInt()
                        tw to th
                    }
                    Text(
                        text = "${state.studioSourceName ?: "Image"} • Original: ${src.width}x${src.height} -> Output: ${targetDims.first}x${targetDims.second}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2. Upscale & Enhancement Method", style = MaterialTheme.typography.titleMedium)
                UpscaleMethod.entries.forEach { method ->
                    FilterChip(
                        selected = opts.upscaleMethod == method,
                        onClick = { onUpdateOptions { it.copy(upscaleMethod = method) } },
                        label = {
                            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                Text(
                                    text = if (method.isAiStyle) "${method.label} [Super-Res]" else "${method.label} [Interpolation]",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Text(method.description, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text("Scale Factor", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1f to "1x", 2f to "2x", 4f to "4x").forEach { (factor, label) ->
                        FilterChip(
                            selected = opts.customWidth == null && opts.scaleFactor == factor,
                            onClick = { onUpdateOptions { it.copy(scaleFactor = factor, customWidth = null, customHeight = null) } },
                            label = { Text(label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customWText,
                        onValueChange = { v ->
                            customWText = v.filter { it.isDigit() }
                            onUpdateOptions { it.copy(customWidth = customWText.toIntOrNull()) }
                        },
                        label = { Text("Custom W") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customHText,
                        onValueChange = { v ->
                            customHText = v.filter { it.isDigit() }
                            onUpdateOptions { it.copy(customHeight = customHText.toIntOrNull()) }
                        },
                        label = { Text("Custom H") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                HorizontalDivider()

                LabeledSliderRow(
                    label = "Line-Art Enhancement",
                    value = opts.lineArtEnhancement,
                    valueRange = 0f..1f,
                    formattedValue = "${(opts.lineArtEnhancement * 100).toInt()}%",
                    onValueChange = { v -> onUpdateOptions { it.copy(lineArtEnhancement = v) } }
                )
                LabeledSliderRow(
                    label = "Noise Reduction (Bilateral)",
                    value = opts.noiseReduction,
                    valueRange = 0f..1f,
                    formattedValue = "${(opts.noiseReduction * 100).toInt()}%",
                    onValueChange = { v -> onUpdateOptions { it.copy(noiseReduction = v) } }
                )
                LabeledSliderRow(
                    label = "JPEG Deblocking",
                    value = opts.deblocking,
                    valueRange = 0f..1f,
                    formattedValue = "${(opts.deblocking * 100).toInt()}%",
                    onValueChange = { v -> onUpdateOptions { it.copy(deblocking = v) } }
                )
                LabeledSliderRow(
                    label = "Sharpening",
                    value = opts.sharpening,
                    valueRange = 0f..1f,
                    formattedValue = "${(opts.sharpening * 100).toInt()}%",
                    onValueChange = { v -> onUpdateOptions { it.copy(sharpening = v) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Preserve Speech-Bubble Text Contrast", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = opts.preserveTextContrast,
                        onCheckedChange = { v -> onUpdateOptions { it.copy(preserveTextContrast = v) } }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onRunProcess,
                        enabled = state.studioSourceBitmap != null && state.activeJob?.isRunning != true,
                        modifier = Modifier.weight(1f).testTag("studio_process_button")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Process Image")
                    }
                    if (state.studioOutputBitmap != null) {
                        OutlinedButton(onClick = onExportResult, modifier = Modifier.testTag("studio_save_button")) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
            }
        }

        if (state.studioSourceBitmap != null && state.studioOutputBitmap != null) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Before / After Preview", style = MaterialTheme.typography.titleMedium)
                    state.studioEstimatedOutputBytes?.let { est ->
                        Text(
                            text = "Estimated PNG size: ${formatBytesHuman(est)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    BeforeAfterSplitComparison(
                        beforeBitmap = state.studioSourceBitmap,
                        afterBitmap = state.studioOutputBitmap,
                        beforeLabel = "${state.studioSourceBitmap.width}x${state.studioSourceBitmap.height}",
                        afterLabel = "${state.studioOutputBitmap.width}x${state.studioOutputBitmap.height}"
                    )
                }
            }
        }
    }
}

@Composable
private fun ConverterCategorySection(
    state: ToolsUiState,
    onPickImage: () -> Unit,
    onUpdateConfig: ((com.example.comicflow.core.model.ImageConversionConfig) -> com.example.comicflow.core.model.ImageConversionConfig) -> Unit,
    onConvert: () -> Unit,
    onExport: () -> Unit
) {
    val cfg = state.conversionConfig
    val srcHasAlpha = state.converterSourceBitmap?.hasAlpha() == true
    val willLoseAlpha = srcHasAlpha && !cfg.targetFormat.supportsTransparency

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Image Format & Compression", style = MaterialTheme.typography.titleMedium)
            Button(onClick = onPickImage, modifier = Modifier.fillMaxWidth().testTag("converter_pick_button")) {
                Icon(Icons.Default.Transform, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(state.converterSourceName ?: "Select Source Image (AVIF/HEIC/WebP/PNG/JPG/TGA/TIFF)")
            }

            Text("Target Format (Verified Device Encoders)", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.supportedEncodeFormats.forEach { fmt ->
                    FilterChip(
                        selected = cfg.targetFormat == fmt,
                        onClick = { onUpdateConfig { it.copy(targetFormat = fmt) } },
                        label = { Text(fmt.label) }
                    )
                }
            }

            if (willLoseAlpha) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${cfg.targetFormat.label} does not support transparency. Transparent regions will be flattened onto white.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (cfg.targetFormat.supportsLossless) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Lossless Compression", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = cfg.lossless,
                        onCheckedChange = { l -> onUpdateConfig { it.copy(lossless = l) } }
                    )
                }
            }

            if (!cfg.lossless && cfg.targetFormat != ImageFormat.PNG && cfg.targetFormat != ImageFormat.BMP) {
                LabeledSliderRow(
                    label = "Lossy Quality",
                    value = cfg.quality.toFloat(),
                    valueRange = 15f..100f,
                    formattedValue = "${cfg.quality}%",
                    onValueChange = { q -> onUpdateConfig { it.copy(quality = q.toInt()) } }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Preserve EXIF Metadata", style = MaterialTheme.typography.bodyMedium)
                Switch(
                    checked = cfg.preserveMetadata,
                    onCheckedChange = { m -> onUpdateConfig { it.copy(preserveMetadata = m) } }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onConvert,
                    enabled = state.converterSourceBitmap != null,
                    modifier = Modifier.weight(1f).testTag("converter_run_button")
                ) {
                    Text("Convert")
                }
                if (state.conversionOutput != null) {
                    OutlinedButton(onClick = onExport, modifier = Modifier.testTag("converter_save_button")) {
                        Text("Save Output")
                    }
                }
            }

            state.conversionOutput?.let { out ->
                val srcSize = state.converterSourceBytes?.size?.toLong() ?: 0L
                val reduction = if (srcSize > 0L) ((srcSize - out.bytes.size) * 100.0 / srcSize) else 0.0
                Text(
                    text = "Output: ${out.width}x${out.height} ${out.format.label} • ${formatBytesHuman(out.bytes.size.toLong())}" +
                        if (srcSize > 0L) " (${String.format("%+.1f%%", -reduction)})" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ArchiveToolsCategorySection(
    state: ToolsUiState,
    onSelectArchives: () -> Unit,
    onAnalyzeBundle: () -> Unit,
    onConvertToCbz: () -> Unit,
    onRecompressCbz: () -> Unit,
    onUpdateRecompress: (ImageFormat, Int) -> Unit,
    onUpdateSplitPages: (Int) -> Unit,
    onMerge: () -> Unit,
    onSplit: () -> Unit,
    onExtract: () -> Unit,
    onExportGenerated: () -> Unit,
    onShareGenerated: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ZIP Bundle Chapter Analyzer", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Inspect multi-chapter ZIP collections containing folders or nested CBZ/CBR archives and import directly into your library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onAnalyzeBundle, modifier = Modifier.fillMaxWidth().testTag("tools_analyze_bundle_button")) {
                    Icon(Icons.Default.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze ZIP Bundle")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Archive Operations", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = onSelectArchives, modifier = Modifier.fillMaxWidth().testTag("tools_select_archives_button")) {
                    Text(
                        if (state.selectedArchiveNames.isEmpty()) "Select Archive(s) (CBR / CBZ / ZIP / 7Z / TAR)"
                        else "Selected (${state.selectedArchiveNames.size}): ${state.selectedArchiveNames.joinToString()}"
                    )
                }

                val hasOne = state.selectedArchiveUris.isNotEmpty()
                val hasTwo = state.selectedArchiveUris.size >= 2

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onConvertToCbz, enabled = hasOne, modifier = Modifier.weight(1f)) {
                        Text("Convert -> CBZ")
                    }
                    OutlinedButton(onClick = onExtract, enabled = hasOne, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Unarchive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Extract Pages")
                    }
                }

                HorizontalDivider()
                Text("Recompress CBZ Pages", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ImageFormat.WEBP, ImageFormat.JPEG, ImageFormat.PNG).forEach { fmt ->
                        FilterChip(
                            selected = state.archiveRecompressTarget == fmt,
                            onClick = { onUpdateRecompress(fmt, state.archiveRecompressQuality) },
                            label = { Text(fmt.label) }
                        )
                    }
                }
                LabeledSliderRow(
                    label = "Recompression Quality",
                    value = state.archiveRecompressQuality.toFloat(),
                    valueRange = 30f..100f,
                    formattedValue = "${state.archiveRecompressQuality}%",
                    onValueChange = { q -> onUpdateRecompress(state.archiveRecompressTarget, q.toInt()) }
                )
                Button(onClick = onRecompressCbz, enabled = hasOne, modifier = Modifier.fillMaxWidth()) {
                    Text("Recompress Archive -> CBZ (Keeps Original)")
                }

                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = onMerge, enabled = hasTwo, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Merge (${state.selectedArchiveUris.size})")
                    }
                    OutlinedButton(onClick = onSplit, enabled = hasOne, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Split (${state.splitPagesPerPart}p)")
                    }
                }
                LabeledSliderRow(
                    label = "Pages per Split Part",
                    value = state.splitPagesPerPart.toFloat(),
                    valueRange = 5f..100f,
                    formattedValue = "${state.splitPagesPerPart} pages",
                    onValueChange = { onUpdateSplitPages(it.toInt()) }
                )

                if (state.lastGeneratedArchiveFile != null) {
                    HorizontalDivider()
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onExportGenerated, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Export")
                        }
                        OutlinedButton(onClick = onShareGenerated, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchQueueCategorySection(
    state: ToolsUiState,
    onPickFiles: () -> Unit,
    onToggleMode: (Boolean) -> Unit,
    onUpdateConfig: ((com.example.comicflow.core.model.ImageConversionConfig) -> com.example.comicflow.core.model.ImageConversionConfig) -> Unit,
    onRunBatch: () -> Unit,
    onExportBatchZip: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Batch Image Queue", style = MaterialTheme.typography.titleMedium)
            Button(onClick = onPickFiles, modifier = Modifier.fillMaxWidth().testTag("batch_pick_files_button")) {
                Text(
                    if (state.batchNames.isEmpty()) "Select Multiple Images for Batch Processing"
                    else "${state.batchNames.size} images queued"
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !state.batchModeIsUpscale,
                    onClick = { onToggleMode(false) },
                    label = { Text("Batch Convert & Compress") }
                )
                FilterChip(
                    selected = state.batchModeIsUpscale,
                    onClick = { onToggleMode(true) },
                    label = { Text("Batch Upscale + Convert") }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.supportedEncodeFormats.forEach { fmt ->
                    FilterChip(
                        selected = state.conversionConfig.targetFormat == fmt,
                        onClick = { onUpdateConfig { it.copy(targetFormat = fmt) } },
                        label = { Text(fmt.label) }
                    )
                }
            }
            Button(
                onClick = onRunBatch,
                enabled = state.batchUris.isNotEmpty() && state.activeJob?.isRunning != true,
                modifier = Modifier.fillMaxWidth().testTag("batch_run_button")
            ) {
                Text("Start Batch Queue (${state.batchUris.size} files)")
            }
            if (state.lastGeneratedArchiveFile != null) {
                OutlinedButton(onClick = onExportBatchZip, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Batch Results ZIP")
                }
            }
        }
    }
}
