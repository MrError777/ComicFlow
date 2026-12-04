package com.example.comicflow.ui.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.comicflow.AppContainer
import com.example.comicflow.core.format.CodecCapabilities
import com.example.comicflow.core.format.FormatDetector
import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.EnhancementOptions
import com.example.comicflow.core.model.ImageConversionConfig
import com.example.comicflow.core.model.ImageFormat
import com.example.comicflow.core.model.ProcessingJobState
import com.example.comicflow.core.model.UpscaleMethod
import com.example.comicflow.imaging.ConversionOutput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class ToolCategory(val label: String) {
    STUDIO("Image Studio"),
    CONVERTER("Converter"),
    ARCHIVES("Archive Tools"),
    BATCH("Batch Queue")
}

data class ToolsUiState(
    val selectedCategory: ToolCategory = ToolCategory.STUDIO,
    // Studio state
    val studioSourceName: String? = null,
    val studioSourceBitmap: Bitmap? = null,
    val studioOutputBitmap: Bitmap? = null,
    val studioSourceSizeBytes: Long? = null,
    val studioEstimatedOutputBytes: Long? = null,
    val enhancementOptions: EnhancementOptions = EnhancementOptions(),
    // Converter state
    val converterSourceUri: Uri? = null,
    val converterSourceName: String? = null,
    val converterSourceFormat: ImageFormat = ImageFormat.UNKNOWN,
    val converterSourceBytes: ByteArray? = null,
    val converterSourceBitmap: Bitmap? = null,
    val conversionConfig: ImageConversionConfig = ImageConversionConfig(),
    val conversionOutput: ConversionOutput? = null,
    val supportedEncodeFormats: List<ImageFormat> = CodecCapabilities.supportedEncodeTargets(),
    // Archive tools state
    val selectedArchiveUris: List<Uri> = emptyList(),
    val selectedArchiveNames: List<String> = emptyList(),
    val archiveRecompressTarget: ImageFormat = ImageFormat.WEBP,
    val archiveRecompressQuality: Int = 82,
    val splitPagesPerPart: Int = 25,
    val lastGeneratedArchiveFile: File? = null,
    // Batch queue state
    val batchUris: List<Uri> = emptyList(),
    val batchNames: List<String> = emptyList(),
    val batchModeIsUpscale: Boolean = false,
    // Active job & status
    val activeJob: ProcessingJobState? = null,
    val statusMessage: String? = null
)

class ToolsViewModel(private val container: AppContainer) : ViewModel() {

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState

    private var currentJob: Job? = null

    fun selectCategory(cat: ToolCategory) {
        _uiState.update { it.copy(selectedCategory = cat) }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun cancelActiveJob() {
        currentJob?.cancel()
        _uiState.update {
            it.copy(
                activeJob = it.activeJob?.copy(
                    isRunning = false,
                    isCancelled = true,
                    statusMessage = "Cancelled by user"
                )
            )
        }
    }

    fun loadSamplePageForStudio() {
        viewModelScope.launch {
            val uri = container.storageManager.copySampleComicAssetToManagedLibrary().getOrNull() ?: return@launch
            val inspect = container.archiveHandler.inspectArchive(uri.toString())
            val page = inspect.pages.getOrNull(1) ?: inspect.pages.firstOrNull() ?: return@launch
            val bytes = container.archiveHandler.openPageBytes(uri.toString(), null, page.entryPath) ?: return@launch
            val bmp = container.imageDecoder.decodeFullForProcessing(bytes, page.fileName) ?: return@launch
            _uiState.update {
                it.copy(
                    studioSourceName = page.fileName,
                    studioSourceBitmap = bmp,
                    studioOutputBitmap = null,
                    studioSourceSizeBytes = bytes.size.toLong(),
                    studioEstimatedOutputBytes = null,
                    statusMessage = "Loaded sample page ${page.fileName} (${bmp.width}x${bmp.height})"
                )
            }
        }
    }

    fun loadStudioImage(uri: Uri) {
        viewModelScope.launch {
            val bytes = container.storageManager.readRawUriBytes(uri) ?: run {
                _uiState.update { it.copy(statusMessage = "Failed to load selected image") }
                return@launch
            }
            val name = container.archiveHandler.resolveDisplayName(uri)
            val bmp = container.imageDecoder.decodeFullForProcessing(bytes, name)
            if (bmp == null) {
                _uiState.update { it.copy(statusMessage = "Unsupported or corrupted image file") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    studioSourceName = name,
                    studioSourceBitmap = bmp,
                    studioOutputBitmap = null,
                    studioSourceSizeBytes = bytes.size.toLong(),
                    studioEstimatedOutputBytes = null,
                    statusMessage = "Loaded $name (${bmp.width}x${bmp.height})"
                )
            }
        }
    }

    fun updateEnhancementOptions(transform: (EnhancementOptions) -> EnhancementOptions) {
        _uiState.update { it.copy(enhancementOptions = transform(it.enhancementOptions)) }
    }

    fun runStudioProcessing() {
        val src = _uiState.value.studioSourceBitmap ?: return
        val opts = _uiState.value.enhancementOptions
        currentJob?.cancel()
        currentJob = viewModelScope.launch {
            val jobId = UUID.randomUUID().toString()
            _uiState.update {
                it.copy(
                    activeJob = ProcessingJobState(
                        id = jobId,
                        title = "Processing (${opts.upscaleMethod.label})",
                        currentStep = 0,
                        totalSteps = 100,
                        statusMessage = "Starting...",
                        isRunning = true
                    )
                )
            }
            val res = container.processingEngine.processImage(src, opts) { prog, stage ->
                _uiState.update { state ->
                    state.copy(
                        activeJob = state.activeJob?.copy(
                            currentStep = (prog * 100).toInt(),
                            statusMessage = stage
                        )
                    )
                }
            }
            res.onSuccess { processed ->
                val estPngSize = estimateOutputSize(processed.outputBitmap, ImageFormat.PNG)
                _uiState.update {
                    it.copy(
                        studioOutputBitmap = processed.outputBitmap,
                        studioEstimatedOutputBytes = estPngSize,
                        activeJob = it.activeJob?.copy(
                            currentStep = 100,
                            isRunning = false,
                            statusMessage = "Done: ${processed.outputWidth}x${processed.outputHeight}"
                        )
                    )
                }
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update {
                        it.copy(
                            activeJob = it.activeJob?.copy(
                                isRunning = false,
                                errorMessage = err.message ?: "Processing failed"
                            )
                        )
                    }
                }
            }
        }
    }

    fun exportStudioOutputToUri(destUri: Uri) {
        val outBmp = _uiState.value.studioOutputBitmap ?: return
        viewModelScope.launch {
            val converted = container.processingEngine.convertImage(
                source = outBmp,
                sourceBytes = null,
                config = ImageConversionConfig(targetFormat = ImageFormat.PNG, lossless = true)
            )
            converted.onSuccess { out ->
                container.storageManager.writeBytesToExportUri(destUri, out.bytes)
                    .onSuccess { written ->
                        _uiState.update { it.copy(statusMessage = "Saved processed PNG (${written / 1024} KB)") }
                    }
                    .onFailure { err ->
                        _uiState.update { it.copy(statusMessage = err.message ?: "Export failed") }
                    }
            }
        }
    }

    fun loadConverterImage(uri: Uri) {
        viewModelScope.launch {
            val bytes = container.storageManager.readRawUriBytes(uri) ?: return@launch
            val name = container.archiveHandler.resolveDisplayName(uri)
            val fmt = FormatDetector.detectImageFormat(bytes, name)
            val bmp = container.imageDecoder.decodeFullForProcessing(bytes, name)
            if (bmp == null) {
                _uiState.update { it.copy(statusMessage = "Cannot decode $name on this device") }
                return@launch
            }
            _uiState.update {
                it.copy(
                    converterSourceUri = uri,
                    converterSourceName = name,
                    converterSourceFormat = fmt,
                    converterSourceBytes = bytes,
                    converterSourceBitmap = bmp,
                    conversionOutput = null,
                    statusMessage = "Ready to convert $name (${fmt.label})"
                )
            }
        }
    }

    fun updateConversionConfig(transform: (ImageConversionConfig) -> ImageConversionConfig) {
        _uiState.update { it.copy(conversionConfig = transform(it.conversionConfig)) }
    }

    fun runImageConversion() {
        val state = _uiState.value
        val src = state.converterSourceBitmap ?: return
        viewModelScope.launch {
            val res = container.processingEngine.convertImage(src, state.converterSourceBytes, state.conversionConfig)
            res.onSuccess { output ->
                _uiState.update {
                    it.copy(
                        conversionOutput = output,
                        statusMessage = "Converted to ${output.format.label}: ${output.bytes.size / 1024} KB"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.message ?: "Conversion failed") }
            }
        }
    }

    fun exportConvertedImage(destUri: Uri) {
        val output = _uiState.value.conversionOutput ?: return
        viewModelScope.launch {
            container.storageManager.writeBytesToExportUri(destUri, output.bytes)
                .onSuccess { size ->
                    _uiState.update { it.copy(statusMessage = "Saved ${output.format.label} (${size / 1024} KB)") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = err.message ?: "Export failed") }
                }
        }
    }

    fun setSelectedArchives(uris: List<Uri>) {
        val names = uris.map { container.archiveHandler.resolveDisplayName(it) }
        _uiState.update { it.copy(selectedArchiveUris = uris, selectedArchiveNames = names) }
    }

    fun updateArchiveRecompressSettings(target: ImageFormat, quality: Int) {
        _uiState.update { it.copy(archiveRecompressTarget = target, archiveRecompressQuality = quality) }
    }

    fun updateSplitPages(pages: Int) {
        _uiState.update { it.copy(splitPagesPerPart = pages.coerceIn(1, 500)) }
    }

    fun convertFirstArchiveToCbz(recompressPages: Boolean) {
        val uri = _uiState.value.selectedArchiveUris.firstOrNull() ?: return
        val name = _uiState.value.selectedArchiveNames.firstOrNull() ?: "comic"
        val targetFmt = _uiState.value.archiveRecompressTarget
        val quality = _uiState.value.archiveRecompressQuality

        currentJob?.cancel()
        currentJob = viewModelScope.launch {
            val outName = "${name.substringBeforeLast('.')}_converted.cbz"
            val outFile = File(container.storageManager.exportsDir, outName)
            val srcSize = container.archiveHandler.resolveFileSize(uri)
            _uiState.update {
                it.copy(
                    activeJob = ProcessingJobState(
                        id = UUID.randomUUID().toString(),
                        title = if (recompressPages) "Recompressing Archive" else "Converting to CBZ",
                        currentStep = 0,
                        totalSteps = 100,
                        statusMessage = "Inspecting archive...",
                        isRunning = true,
                        sourceSizeBytes = srcSize
                    )
                )
            }
            val recompressor: (suspend (com.example.comicflow.core.model.ComicPageEntry, ByteArray) -> Pair<String, ByteArray>)? =
                if (recompressPages) {
                    { page, bytes ->
                        val bmp = container.imageDecoder.decodeFullForProcessing(bytes, page.fileName)
                        if (bmp != null) {
                            val out = container.processingEngine.convertImage(
                                bmp,
                                bytes,
                                ImageConversionConfig(targetFormat = targetFmt, quality = quality)
                            ).getOrNull()
                            if (out != null) {
                                val newPath = page.entryPath.substringBeforeLast('.') + "." + targetFmt.extension
                                newPath to out.bytes
                            } else page.entryPath to bytes
                        } else page.entryPath to bytes
                    }
                } else null

            val res = container.archiveHandler.convertOrRecompressToCbz(
                sourceUriString = uri.toString(),
                outputFile = outFile,
                pageRecompressor = recompressor
            ) { cur, tot, msg ->
                _uiState.update { s ->
                    s.copy(activeJob = s.activeJob?.copy(currentStep = cur, totalSteps = tot, statusMessage = msg))
                }
            }

            res.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        lastGeneratedArchiveFile = file,
                        activeJob = it.activeJob?.copy(
                            currentStep = it.activeJob.totalSteps,
                            isRunning = false,
                            outputSizeBytes = file.length(),
                            statusMessage = "Created ${file.name} (${file.length() / 1024} KB)"
                        )
                    )
                }
            }.onFailure { err ->
                if (err !is CancellationException) {
                    _uiState.update {
                        it.copy(
                            activeJob = it.activeJob?.copy(
                                isRunning = false,
                                errorMessage = err.message ?: "Archive conversion failed"
                            )
                        )
                    }
                }
            }
        }
    }

    fun mergeSelectedArchives() {
        val uris = _uiState.value.selectedArchiveUris
        if (uris.size < 2) {
            _uiState.update { it.copy(statusMessage = "Select at least 2 archives to merge") }
            return
        }
        currentJob?.cancel()
        currentJob = viewModelScope.launch {
            val outFile = File(container.storageManager.exportsDir, "ComicFlow_Merged_${System.currentTimeMillis()}.cbz")
            _uiState.update {
                it.copy(
                    activeJob = ProcessingJobState(
                        id = UUID.randomUUID().toString(),
                        title = "Merging ${uris.size} Archives",
                        currentStep = 0,
                        totalSteps = 100,
                        statusMessage = "Preparing merge...",
                        isRunning = true
                    )
                )
            }
            val res = container.archiveHandler.mergeArchivesToCbz(uris.map { it.toString() }, outFile) { cur, tot, msg ->
                _uiState.update { s ->
                    s.copy(activeJob = s.activeJob?.copy(currentStep = cur, totalSteps = tot, statusMessage = msg))
                }
            }
            res.onSuccess { file ->
                _uiState.update {
                    it.copy(
                        lastGeneratedArchiveFile = file,
                        activeJob = it.activeJob?.copy(
                            currentStep = it.activeJob.totalSteps,
                            isRunning = false,
                            outputSizeBytes = file.length(),
                            statusMessage = "Merged CBZ ready (${file.length() / 1024} KB)"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(activeJob = it.activeJob?.copy(isRunning = false, errorMessage = err.message))
                }
            }
        }
    }

    fun splitFirstArchiveToCache() {
        val uri = _uiState.value.selectedArchiveUris.firstOrNull() ?: return
        val name = _uiState.value.selectedArchiveNames.firstOrNull()?.substringBeforeLast('.') ?: "comic"
        val perPart = _uiState.value.splitPagesPerPart

        currentJob?.cancel()
        currentJob = viewModelScope.launch {
            val tmpDir = File(container.storageManager.exportsDir, "split_${System.currentTimeMillis()}")
            _uiState.update {
                it.copy(
                    activeJob = ProcessingJobState(
                        id = UUID.randomUUID().toString(),
                        title = "Splitting Archive",
                        currentStep = 0,
                        totalSteps = 100,
                        statusMessage = "Splitting every $perPart pages...",
                        isRunning = true
                    )
                )
            }
            val res = container.archiveHandler.splitArchiveByPageCount(uri.toString(), perPart, tmpDir, name) { c, t, msg ->
                _uiState.update { s -> s.copy(activeJob = s.activeJob?.copy(currentStep = c, totalSteps = t, statusMessage = msg)) }
            }
            res.onSuccess { files ->
                _uiState.update {
                    it.copy(
                        lastGeneratedArchiveFile = files.firstOrNull(),
                        activeJob = it.activeJob?.copy(
                            currentStep = it.activeJob.totalSteps,
                            isRunning = false,
                            statusMessage = "Created ${files.size} split CBZ files in Exports"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(activeJob = it.activeJob?.copy(isRunning = false, errorMessage = err.message))
                }
            }
        }
    }

    fun extractFirstArchiveImages() {
        val uri = _uiState.value.selectedArchiveUris.firstOrNull() ?: return
        val name = _uiState.value.selectedArchiveNames.firstOrNull()?.substringBeforeLast('.') ?: "extracted"
        currentJob?.cancel()
        currentJob = viewModelScope.launch {
            val inspect = container.archiveHandler.inspectArchive(uri.toString())
            if (inspect.pages.isEmpty()) {
                _uiState.update { it.copy(statusMessage = inspect.errorMessage ?: "No pages to extract") }
                return@launch
            }
            val outDir = File(container.storageManager.exportsDir, "${name}_pages").apply { mkdirs() }
            _uiState.update {
                it.copy(
                    activeJob = ProcessingJobState(
                        id = UUID.randomUUID().toString(),
                        title = "Extracting ${inspect.pages.size} Pages",
                        currentStep = 0,
                        totalSteps = inspect.pages.size,
                        statusMessage = "Extracting...",
                        isRunning = true
                    )
                )
            }
            var extracted = 0
            for (page in inspect.pages) {
                val bytes = container.archiveHandler.openPageBytes(uri.toString(), null, page.entryPath) ?: continue
                val f = File(outDir, page.fileName)
                FileOutputStream(f).use { it.write(bytes) }
                extracted++
                _uiState.update { s ->
                    s.copy(activeJob = s.activeJob?.copy(currentStep = extracted, statusMessage = "Extracted ${page.fileName}"))
                }
            }
            _uiState.update {
                it.copy(
                    activeJob = it.activeJob?.copy(
                        isRunning = false,
                        statusMessage = "Extracted $extracted pages to ${outDir.name}"
                    )
                )
            }
        }
    }

    fun exportLastArchiveToUri(destUri: Uri) {
        val file = _uiState.value.lastGeneratedArchiveFile ?: return
        viewModelScope.launch {
            container.storageManager.writeFileToExportUri(destUri, file)
                .onSuccess { size ->
                    _uiState.update { it.copy(statusMessage = "Exported ${file.name} (${size / 1024} KB)") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = err.message ?: "Export failed") }
                }
        }
    }

    fun setBatchFiles(uris: List<Uri>) {
        val names = uris.map { container.archiveHandler.resolveDisplayName(it) }
        _uiState.update { it.copy(batchUris = uris, batchNames = names) }
    }

    fun setBatchMode(isUpscale: Boolean) {
        _uiState.update { it.copy(batchModeIsUpscale = isUpscale) }
    }

    fun runBatchQueue() {
        val state = _uiState.value
        if (state.batchUris.isEmpty()) return
        currentJob?.cancel()
        currentJob = viewModelScope.launch {
            val outDir = File(container.storageManager.exportsDir, "batch_${System.currentTimeMillis()}").apply { mkdirs() }
            val total = state.batchUris.size
            _uiState.update {
                it.copy(
                    activeJob = ProcessingJobState(
                        id = UUID.randomUUID().toString(),
                        title = if (state.batchModeIsUpscale) "Batch Upscale ($total files)" else "Batch Convert ($total files)",
                        currentStep = 0,
                        totalSteps = total,
                        statusMessage = "Starting batch queue...",
                        isRunning = true
                    )
                )
            }
            var totalOutBytes = 0L
            state.batchUris.forEachIndexed { idx, uri ->
                val name = state.batchNames.getOrElse(idx) { "image_$idx" }
                _uiState.update { s ->
                    s.copy(activeJob = s.activeJob?.copy(currentStep = idx + 1, statusMessage = "Processing $name (${idx + 1}/$total)"))
                }
                val bytes = container.storageManager.readRawUriBytes(uri) ?: return@forEachIndexed
                val bmp = container.imageDecoder.decodeFullForProcessing(bytes, name) ?: return@forEachIndexed
                val processedBmp = if (state.batchModeIsUpscale) {
                    container.processingEngine.processImage(bmp, state.enhancementOptions).getOrNull()?.outputBitmap ?: bmp
                } else bmp
                val conv = container.processingEngine.convertImage(
                    processedBmp,
                    bytes,
                    state.conversionConfig
                ).getOrNull() ?: return@forEachIndexed
                val outFile = File(outDir, "${name.substringBeforeLast('.')}.${state.conversionConfig.targetFormat.extension}")
                FileOutputStream(outFile).use { it.write(conv.bytes) }
                totalOutBytes += outFile.length()
            }
            // Package batch outputs into a convenient downloadable ZIP if > 1 file
            val zipOut = File(container.storageManager.exportsDir, "ComicFlow_Batch_${System.currentTimeMillis()}.zip")
            java.util.zip.ZipOutputStream(FileOutputStream(zipOut)).use { zos ->
                outDir.listFiles()?.forEach { f ->
                    zos.putNextEntry(java.util.zip.ZipEntry(f.name))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
            }
            _uiState.update {
                it.copy(
                    lastGeneratedArchiveFile = zipOut,
                    activeJob = it.activeJob?.copy(
                        currentStep = total,
                        isRunning = false,
                        outputSizeBytes = totalOutBytes,
                        statusMessage = "Batch complete: $total files (${totalOutBytes / 1024} KB total)"
                    )
                )
            }
        }
    }

    private fun estimateOutputSize(bitmap: Bitmap, format: ImageFormat): Long {
        return try {
            val out = container.processingEngine.run {
                val baos = java.io.ByteArrayOutputStream()
                val cf = CodecCapabilities.bitmapCompressFormat(format, true) ?: Bitmap.CompressFormat.PNG
                bitmap.compress(cf, 100, baos)
                baos.size().toLong()
            }
            out
        } catch (_: Throwable) {
            bitmap.allocationByteCount.toLong() / 3L
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = ToolsViewModel(container) as T
        }
    }
}
