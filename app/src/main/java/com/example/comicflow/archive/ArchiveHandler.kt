package com.example.comicflow.archive

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.comicflow.core.format.FormatDetector
import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.ComicPageEntry
import com.example.comicflow.core.model.ImageFormat
import com.github.junrar.Archive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class ArchiveInspectResult(
    val format: ArchiveFormat,
    val displayName: String,
    val fileSizeBytes: Long,
    val pages: List<ComicPageEntry>,
    val errorMessage: String? = null
)

class ArchiveHandler(private val context: Context) {

    private val stageCacheDir: File
        get() = File(context.cacheDir, "archive_stage").apply { mkdirs() }

    private val nestedCacheDir: File
        get() = File(context.cacheDir, "nested_cache").apply { mkdirs() }

    private val extractedPageCacheDir: File
        get() = File(context.cacheDir, "sequential_pages").apply { mkdirs() }

    suspend fun detectFormat(uriString: String, hintName: String = ""): ArchiveFormat =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            if (isTreeUri(uri)) return@withContext ArchiveFormat.FOLDER

            val name = hintName.ifBlank { resolveDisplayName(uri) }
            val header = openRawStream(uri)?.use { FormatDetector.readHeader(it, 512) }
                ?: return@withContext ArchiveFormat.UNKNOWN

            val archiveFmt = FormatDetector.detectArchiveFormat(header, name)
            if (archiveFmt != ArchiveFormat.UNKNOWN) return@withContext archiveFmt

            val imageFmt = FormatDetector.detectImageFormat(header, name)
            if (imageFmt != ImageFormat.UNKNOWN) return@withContext ArchiveFormat.SINGLE_IMAGE

            ArchiveFormat.UNKNOWN
        }

    suspend fun inspectArchive(
        uriString: String,
        subFolderOrNestedPath: String? = null,
        hintName: String = ""
    ): ArchiveInspectResult = withContext(Dispatchers.IO) {
        try {
            val uri = Uri.parse(uriString)
            val displayName = hintName.ifBlank { resolveDisplayName(uri) }

            if (isTreeUri(uri)) {
                return@withContext inspectFolder(uri, displayName)
            }

            val sizeBytes = resolveFileSize(uri)
            val format = detectFormat(uriString, displayName)

            if (format == ArchiveFormat.SINGLE_IMAGE) {
                val header = openRawStream(uri)?.use { FormatDetector.readHeader(it, 64) } ?: ByteArray(0)
                val imgFmt = FormatDetector.detectImageFormat(header, displayName)
                val page = ComicPageEntry(
                    index = 0,
                    entryPath = uriString,
                    fileName = displayName,
                    sizeBytes = sizeBytes,
                    format = imgFmt,
                    isAnimated = imgFmt == ImageFormat.GIF || (imgFmt == ImageFormat.WEBP && FormatDetector.isAnimatedWebP(header))
                )
                return@withContext ArchiveInspectResult(format, displayName, sizeBytes, listOf(page))
            }

            if (!format.isSupportedForRead) {
                val msg = if (format == ArchiveFormat.RAR5) {
                    "RAR5 archives are not supported for direct reading. Please repack as CBZ/ZIP."
                } else {
                    "Unsupported or unrecognized archive format: $displayName"
                }
                return@withContext ArchiveInspectResult(format, displayName, sizeBytes, emptyList(), msg)
            }

            val localFile = ensureSeekableFile(uri, displayName)
                ?: return@withContext ArchiveInspectResult(format, displayName, sizeBytes, emptyList(), "Unable to open file URI")

            // If subFolderOrNestedPath points to a nested archive file (e.g. "Chapter 004.cbz")
            if (!subFolderOrNestedPath.isNullOrBlank() && FormatDetector.isProbableArchiveName(subFolderOrNestedPath)) {
                val nestedFile = extractNestedArchiveToCache(localFile, format, subFolderOrNestedPath)
                    ?: return@withContext ArchiveInspectResult(
                        format, displayName, sizeBytes, emptyList(),
                        "Could not open nested archive: $subFolderOrNestedPath"
                    )
                val nestedUri = Uri.fromFile(nestedFile).toString()
                return@withContext inspectArchive(nestedUri, null, subFolderOrNestedPath.substringAfterLast('/'))
            }

            val rawPages = listPagesFromFile(localFile, format, subFolderOrNestedPath)
            val sorted = rawPages
                .sortedWith { a, b -> NaturalSort.compareNatural(a.entryPath, b.entryPath) }
                .mapIndexed { idx, entry -> entry.copy(index = idx) }

            val err = if (sorted.isEmpty()) "No readable comic image pages found in $displayName" else null
            ArchiveInspectResult(format, displayName, sizeBytes, sorted, err)
        } catch (t: Throwable) {
            ArchiveInspectResult(
                format = ArchiveFormat.UNKNOWN,
                displayName = hintName.ifBlank { "Archive" },
                fileSizeBytes = 0L,
                pages = emptyList(),
                errorMessage = t.message ?: "Failed to read archive"
            )
        }
    }

    suspend fun openPageBytes(
        uriString: String,
        subFolderOrNestedPath: String?,
        entryPath: String
    ): ByteArray? = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val uri = Uri.parse(uriString)
        if (isTreeUri(uri)) {
            val docUri = Uri.parse(entryPath)
            return@withContext context.contentResolver.openInputStream(docUri)?.use { input ->
                val out = ByteArrayOutputStream()
                ArchiveSecurity.copyWithLimit(input, out, ArchiveSecurity.MAX_SINGLE_ENTRY_BYTES)
                out.toByteArray()
            }
        }

        val format = detectFormat(uriString)
        if (format == ArchiveFormat.SINGLE_IMAGE) {
            return@withContext openRawStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                ArchiveSecurity.copyWithLimit(input, out, ArchiveSecurity.MAX_SINGLE_ENTRY_BYTES)
                out.toByteArray()
            }
        }

        val localFile = ensureSeekableFile(uri, resolveDisplayName(uri)) ?: return@withContext null

        // Handle nested archive reference
        if (!subFolderOrNestedPath.isNullOrBlank() && FormatDetector.isProbableArchiveName(subFolderOrNestedPath)) {
            val nestedFile = extractNestedArchiveToCache(localFile, format, subFolderOrNestedPath)
                ?: return@withContext null
            return@withContext openPageBytes(Uri.fromFile(nestedFile).toString(), null, entryPath)
        }

        readEntryBytesFromFile(localFile, format, entryPath)
    }

    /**
     * Extracts a single page (or reads directly) into a temp file for ImageDecoder / ExifInterface.
     */
    suspend fun readEntryToTempFile(
        uriString: String,
        subFolderOrNestedPath: String?,
        entryPath: String
    ): File? = withContext(Dispatchers.IO) {
        val bytes = openPageBytes(uriString, subFolderOrNestedPath, entryPath) ?: return@withContext null
        val key = sha256("$uriString|$subFolderOrNestedPath|$entryPath")
        val ext = FormatDetector.extensionOf(entryPath).ifBlank { "img" }
        val file = File(extractedPageCacheDir, "$key.$ext")
        if (!file.exists() || file.length() != bytes.size.toLong()) {
            FileOutputStream(file).use { it.write(bytes) }
        }
        file
    }

    /**
     * Converts any supported archive (CBR, 7Z, TAR, TAR.GZ, ZIP) into a clean CBZ archive,
     * optionally recompressing or converting pages on the fly without overwriting the original.
     */
    suspend fun convertOrRecompressToCbz(
        sourceUriString: String,
        outputFile: File,
        pageRecompressor: (suspend (ComicPageEntry, ByteArray) -> Pair<String, ByteArray>)? = null,
        onProgress: (current: Int, total: Int, status: String) -> Unit = { _, _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val inspect = inspectArchive(sourceUriString)
            if (inspect.pages.isEmpty()) {
                throw IOException(inspect.errorMessage ?: "Source archive has no pages")
            }
            val total = inspect.pages.size
            val tempOut = File(outputFile.parentFile ?: context.cacheDir, "${outputFile.name}.part")
            ZipOutputStream(FileOutputStream(tempOut)).use { zos ->
                inspect.pages.forEachIndexed { idx, page ->
                    currentCoroutineContext().ensureActive()
                    onProgress(idx + 1, total, "Processing ${page.fileName}")
                    val rawBytes = openPageBytes(sourceUriString, null, page.entryPath)
                        ?: throw IOException("Failed to read page ${page.entryPath}")
                    val (outName, outBytes) = if (pageRecompressor != null) {
                        pageRecompressor(page, rawBytes)
                    } else {
                        page.entryPath to rawBytes
                    }
                    val safeName = ArchiveSecurity.sanitizeEntryPath(outName)
                        ?: String.format("%04d.%s", idx + 1, page.format.extension.ifBlank { "jpg" })
                    zos.putNextEntry(ZipEntry(safeName))
                    zos.write(outBytes)
                    zos.closeEntry()
                }
            }
            if (outputFile.exists()) outputFile.delete()
            if (!tempOut.renameTo(outputFile)) {
                tempOut.copyTo(outputFile, overwrite = true)
                tempOut.delete()
            }
            outputFile
        }
    }

    suspend fun mergeArchivesToCbz(
        sourceUris: List<String>,
        outputFile: File,
        onProgress: (current: Int, total: Int, status: String) -> Unit = { _, _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val inspections = sourceUris.map { inspectArchive(it) }
            val totalPages = inspections.sumOf { it.pages.size }.coerceAtLeast(1)
            var processed = 0
            ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
                inspections.forEachIndexed { archiveIdx, inspect ->
                    val folderPrefix = String.format("%03d_%s", archiveIdx + 1, sanitizeFolderName(inspect.displayName.substringBeforeLast('.')))
                    for (page in inspect.pages) {
                        currentCoroutineContext().ensureActive()
                        processed++
                        onProgress(processed, totalPages, "Merging ${inspect.displayName}: ${page.fileName}")
                        val bytes = openPageBytes(sourceUris[archiveIdx], null, page.entryPath) ?: continue
                        val entryName = "$folderPrefix/${String.format("%04d", page.index + 1)}_${page.fileName}"
                        zos.putNextEntry(ZipEntry(entryName))
                        zos.write(bytes)
                        zos.closeEntry()
                    }
                }
            }
            outputFile
        }
    }

    suspend fun splitArchiveByPageCount(
        sourceUriString: String,
        pagesPerPart: Int,
        outputDir: File,
        baseName: String,
        onProgress: (current: Int, total: Int, status: String) -> Unit = { _, _, _ -> }
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        runCatching {
            require(pagesPerPart > 0) { "Pages per split must be at least 1" }
            val inspect = inspectArchive(sourceUriString)
            if (inspect.pages.isEmpty()) throw IOException("No pages to split")
            outputDir.mkdirs()
            val chunks = inspect.pages.chunked(pagesPerPart)
            val created = mutableListOf<File>()
            var processed = 0
            val total = inspect.pages.size
            chunks.forEachIndexed { partIdx, chunk ->
                val partFile = File(outputDir, "${sanitizeFolderName(baseName)}_part${partIdx + 1}.cbz")
                ZipOutputStream(FileOutputStream(partFile)).use { zos ->
                    for (page in chunk) {
                        currentCoroutineContext().ensureActive()
                        processed++
                        onProgress(processed, total, "Writing part ${partIdx + 1}/${chunks.size}")
                        val bytes = openPageBytes(sourceUriString, null, page.entryPath) ?: continue
                        zos.putNextEntry(ZipEntry(page.fileName))
                        zos.write(bytes)
                        zos.closeEntry()
                    }
                }
                created.add(partFile)
            }
            created
        }
    }

    fun getCacheSizeBytes(): Long {
        return dirSize(stageCacheDir) + dirSize(nestedCacheDir) + dirSize(extractedPageCacheDir)
    }

    fun clearTemporaryCaches() {
        stageCacheDir.deleteRecursively()
        nestedCacheDir.deleteRecursively()
        extractedPageCacheDir.deleteRecursively()
        stageCacheDir.mkdirs()
        nestedCacheDir.mkdirs()
        extractedPageCacheDir.mkdirs()
    }

    fun resolveDisplayName(uri: Uri): String {
        if (uri.scheme == "file") {
            return uri.lastPathSegment ?: "comic"
        }
        if (isTreeUri(uri)) {
            return DocumentFile.fromTreeUri(context, uri)?.name ?: "Folder"
        }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) return cursor.getString(idx) ?: "comic"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "comic"
    }

    fun resolveFileSize(uri: Uri): Long {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).length() } ?: 0L
        }
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0) return cursor.getLong(idx)
            }
        }
        return 0L
    }

    internal fun ensureSeekableFile(uri: Uri, displayName: String): File? {
        if (uri.scheme == "file" && uri.path != null) {
            val f = File(uri.path!!)
            if (f.exists()) return f
        }
        val size = resolveFileSize(uri)
        val key = sha256("${uri}|$size")
        val ext = FormatDetector.extensionOf(displayName).ifBlank { "bin" }
        val staged = File(stageCacheDir, "$key.$ext")
        if (staged.exists() && staged.length() > 0L && (size <= 0L || staged.length() == size)) {
            staged.setLastModified(System.currentTimeMillis())
            return staged
        }
        trimCacheIfNeeded(stageCacheDir, maxBytes = 512L * 1024L * 1024L)
        val tmp = File(stageCacheDir, "$key.$ext.part")
        openRawStream(uri)?.use { input ->
            FileOutputStream(tmp).use { output ->
                ArchiveSecurity.copyWithLimit(input, output, ArchiveSecurity.MAX_TOTAL_EXTRACTED_BYTES)
            }
        } ?: return null
        if (staged.exists()) staged.delete()
        tmp.renameTo(staged)
        return staged
    }

    private fun extractNestedArchiveToCache(
        outerFile: File,
        outerFormat: ArchiveFormat,
        nestedEntryPath: String
    ): File? {
        val key = sha256("${outerFile.absolutePath}|${outerFile.lastModified()}|$nestedEntryPath")
        val ext = FormatDetector.extensionOf(nestedEntryPath).ifBlank { "cbz" }
        val cached = File(nestedCacheDir, "$key.$ext")
        if (cached.exists() && cached.length() > 0L) {
            cached.setLastModified(System.currentTimeMillis())
            return cached
        }
        trimCacheIfNeeded(nestedCacheDir, maxBytes = 256L * 1024L * 1024L)
        val bytes = readEntryBytesFromFile(outerFile, outerFormat, nestedEntryPath) ?: return null
        FileOutputStream(cached).use { it.write(bytes) }
        return cached
    }

    private fun listPagesFromFile(
        file: File,
        format: ArchiveFormat,
        folderFilter: String?
    ): List<ComicPageEntry> {
        val prefix = folderFilter?.trimEnd('/')?.let { if (it.isEmpty()) "" else "$it/" } ?: ""
        val pages = mutableListOf<ComicPageEntry>()
        var count = 0

        when (format) {
            ArchiveFormat.CBZ, ArchiveFormat.ZIP -> {
                ZipFile(file).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        if (++count > ArchiveSecurity.MAX_ENTRY_COUNT) break
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val safePath = ArchiveSecurity.sanitizeEntryPath(entry.name) ?: continue
                        if (prefix.isNotEmpty() && !safePath.startsWith(prefix)) continue
                        if (!FormatDetector.isProbableImageName(safePath)) continue
                        val header = zip.getInputStream(entry).use { FormatDetector.readHeader(it, 64) }
                        val imgFmt = FormatDetector.detectImageFormat(header, safePath)
                        if (imgFmt != ImageFormat.UNKNOWN) {
                            pages.add(
                                ComicPageEntry(
                                    index = pages.size,
                                    entryPath = safePath,
                                    fileName = safePath.substringAfterLast('/'),
                                    sizeBytes = entry.size.coerceAtLeast(0L),
                                    format = imgFmt,
                                    isAnimated = imgFmt == ImageFormat.GIF ||
                                        (imgFmt == ImageFormat.WEBP && FormatDetector.isAnimatedWebP(header))
                                )
                            )
                        }
                    }
                }
            }

            ArchiveFormat.CBR, ArchiveFormat.RAR4 -> {
                Archive(file).use { rar ->
                    for (header in rar.fileHeaders) {
                        if (++count > ArchiveSecurity.MAX_ENTRY_COUNT) break
                        if (header.isDirectory) continue
                        val safePath = ArchiveSecurity.sanitizeEntryPath(header.fileName) ?: continue
                        if (prefix.isNotEmpty() && !safePath.startsWith(prefix)) continue
                        if (!FormatDetector.isProbableImageName(safePath)) continue
                        val imgFmt = FormatDetector.detectImageFormat(ByteArray(0), safePath)
                        if (imgFmt != ImageFormat.UNKNOWN) {
                            pages.add(
                                ComicPageEntry(
                                    index = pages.size,
                                    entryPath = safePath,
                                    fileName = safePath.substringAfterLast('/'),
                                    sizeBytes = header.fullUnpackSize.coerceAtLeast(0L),
                                    format = imgFmt,
                                    isAnimated = imgFmt == ImageFormat.GIF
                                )
                            )
                        }
                    }
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                SevenZFile.builder().setFile(file).get().use { sevenZ ->
                    for (entry in sevenZ.entries) {
                        if (++count > ArchiveSecurity.MAX_ENTRY_COUNT) break
                        if (entry.isDirectory) continue
                        val safePath = ArchiveSecurity.sanitizeEntryPath(entry.name) ?: continue
                        if (prefix.isNotEmpty() && !safePath.startsWith(prefix)) continue
                        if (!FormatDetector.isProbableImageName(safePath)) continue
                        val imgFmt = FormatDetector.detectImageFormat(ByteArray(0), safePath)
                        if (imgFmt != ImageFormat.UNKNOWN) {
                            pages.add(
                                ComicPageEntry(
                                    index = pages.size,
                                    entryPath = safePath,
                                    fileName = safePath.substringAfterLast('/'),
                                    sizeBytes = entry.size.coerceAtLeast(0L),
                                    format = imgFmt,
                                    isAnimated = imgFmt == ImageFormat.GIF
                                )
                            )
                        }
                    }
                }
            }

            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ -> {
                openTarStream(file, format == ArchiveFormat.TAR_GZ).use { tar ->
                    var entry = tar.nextEntry
                    while (entry != null) {
                        if (++count > ArchiveSecurity.MAX_ENTRY_COUNT) break
                        if (!entry.isDirectory) {
                            val safePath = ArchiveSecurity.sanitizeEntryPath(entry.name)
                            if (safePath != null &&
                                (prefix.isEmpty() || safePath.startsWith(prefix)) &&
                                FormatDetector.isProbableImageName(safePath)
                            ) {
                                val imgFmt = FormatDetector.detectImageFormat(ByteArray(0), safePath)
                                if (imgFmt != ImageFormat.UNKNOWN) {
                                    pages.add(
                                        ComicPageEntry(
                                            index = pages.size,
                                            entryPath = safePath,
                                            fileName = safePath.substringAfterLast('/'),
                                            sizeBytes = entry.size.coerceAtLeast(0L),
                                            format = imgFmt,
                                            isAnimated = imgFmt == ImageFormat.GIF
                                        )
                                    )
                                }
                            }
                        }
                        entry = tar.nextEntry
                    }
                }
            }

            else -> Unit
        }
        return pages
    }

    private fun readEntryBytesFromFile(
        file: File,
        format: ArchiveFormat,
        targetSafePath: String
    ): ByteArray? {
        return when (format) {
            ArchiveFormat.CBZ, ArchiveFormat.ZIP -> {
                ZipFile(file).use { zip ->
                    val direct = zip.getEntry(targetSafePath)
                    val entry = direct ?: run {
                        val entries = zip.entries()
                        var found: ZipEntry? = null
                        while (entries.hasMoreElements()) {
                            val e = entries.nextElement()
                            if (ArchiveSecurity.sanitizeEntryPath(e.name) == targetSafePath) {
                                found = e
                                break
                            }
                        }
                        found
                    } ?: return null

                    zip.getInputStream(entry).use { input ->
                        val out = ByteArrayOutputStream()
                        ArchiveSecurity.copyWithLimit(input, out, ArchiveSecurity.MAX_SINGLE_ENTRY_BYTES)
                        out.toByteArray()
                    }
                }
            }

            ArchiveFormat.CBR, ArchiveFormat.RAR4 -> {
                // For CBR/RAR4, cache extracted entries on first read so subsequent page flips are instant
                val cacheFolder = File(extractedPageCacheDir, "rar_${sha256(file.absolutePath + file.lastModified())}")
                val targetFile = ArchiveSecurity.resolveSafeTargetFile(cacheFolder, targetSafePath)
                if (targetFile != null && targetFile.exists() && targetFile.length() > 0L) {
                    return targetFile.readBytes()
                }
                Archive(file).use { rar ->
                    var result: ByteArray? = null
                    for (header in rar.fileHeaders) {
                        if (header.isDirectory) continue
                        val safe = ArchiveSecurity.sanitizeEntryPath(header.fileName) ?: continue
                        if (safe == targetSafePath) {
                            val out = ByteArrayOutputStream()
                            rar.extractFile(header, out)
                            val bytes = out.toByteArray()
                            if (targetFile != null) {
                                targetFile.parentFile?.mkdirs()
                                FileOutputStream(targetFile).use { it.write(bytes) }
                            }
                            result = bytes
                            break
                        }
                    }
                    result
                }
            }

            ArchiveFormat.SEVEN_Z -> {
                SevenZFile.builder().setFile(file).get().use { sevenZ ->
                    var entry = sevenZ.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && ArchiveSecurity.sanitizeEntryPath(entry.name) == targetSafePath) {
                            val out = ByteArrayOutputStream()
                            val buf = ByteArray(16 * 1024)
                            var total = 0L
                            while (true) {
                                val read = sevenZ.read(buf)
                                if (read <= 0) break
                                total += read
                                if (total > ArchiveSecurity.MAX_SINGLE_ENTRY_BYTES) {
                                    throw IOException("7Z entry exceeds safety limit")
                                }
                                out.write(buf, 0, read)
                            }
                            return out.toByteArray()
                        }
                        entry = sevenZ.nextEntry
                    }
                    null
                }
            }

            ArchiveFormat.TAR, ArchiveFormat.TAR_GZ -> {
                openTarStream(file, format == ArchiveFormat.TAR_GZ).use { tar ->
                    var entry = tar.nextEntry
                    while (entry != null) {
                        if (!entry.isDirectory && ArchiveSecurity.sanitizeEntryPath(entry.name) == targetSafePath) {
                            val out = ByteArrayOutputStream()
                            ArchiveSecurity.copyWithLimit(tar, out, ArchiveSecurity.MAX_SINGLE_ENTRY_BYTES)
                            return out.toByteArray()
                        }
                        entry = tar.nextEntry
                    }
                    null
                }
            }

            else -> null
        }
    }

    private fun inspectFolder(treeUri: Uri, displayName: String): ArchiveInspectResult {
        val dir = DocumentFile.fromTreeUri(context, treeUri)
            ?: return ArchiveInspectResult(ArchiveFormat.FOLDER, displayName, 0L, emptyList(), "Folder unavailable")
        val imageFiles = dir.listFiles()
            .filter { it.isFile && FormatDetector.isProbableImageName(it.name ?: "") }
            .sortedWith { a, b -> NaturalSort.compareNatural(a.name ?: "", b.name ?: "") }

        val pages = imageFiles.mapIndexed { index, doc ->
            val name = doc.name ?: "page_$index"
            val fmt = FormatDetector.detectImageFormat(ByteArray(0), name)
            ComicPageEntry(
                index = index,
                entryPath = doc.uri.toString(),
                fileName = name,
                sizeBytes = doc.length(),
                format = fmt,
                isAnimated = fmt == ImageFormat.GIF
            )
        }
        return ArchiveInspectResult(
            format = ArchiveFormat.FOLDER,
            displayName = displayName,
            fileSizeBytes = pages.sumOf { it.sizeBytes },
            pages = pages,
            errorMessage = if (pages.isEmpty()) "No supported images in folder $displayName" else null
        )
    }

    private fun openTarStream(file: File, gzip: Boolean): TarArchiveInputStream {
        val fis = BufferedInputStream(FileInputStream(file))
        val stream = if (gzip) GzipCompressorInputStream(fis) else fis
        return TarArchiveInputStream(stream)
    }

    private fun openRawStream(uri: Uri): InputStream? {
        return try {
            if (uri.scheme == "file" && uri.path != null) {
                FileInputStream(File(uri.path!!))
            } else {
                context.contentResolver.openInputStream(uri)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun isTreeUri(uri: Uri): Boolean {
        return uri.toString().contains("/tree/")
    }

    private fun sanitizeFolderName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "comic" }
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun trimCacheIfNeeded(dir: File, maxBytes: Long) {
        val files = dir.walkTopDown().filter { it.isFile }.sortedBy { it.lastModified() }.toList()
        var current = files.sumOf { it.length() }
        for (f in files) {
            if (current <= maxBytes) break
            val len = f.length()
            if (f.delete()) current -= len
        }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}
