package com.example.comicflow.data.repository

import android.graphics.Bitmap
import android.net.Uri
import com.example.comicflow.archive.ArchiveHandler
import com.example.comicflow.archive.NaturalSort
import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.BuiltInDisplayPresets
import com.example.comicflow.core.model.BundleAnalysisProposal
import com.example.comicflow.core.model.DisplayFilterConfig
import com.example.comicflow.data.local.BookmarkEntity
import com.example.comicflow.data.local.ChapterEntity
import com.example.comicflow.data.local.CollectionEntity
import com.example.comicflow.data.local.ComicDao
import com.example.comicflow.data.local.DisplayPresetEntity
import com.example.comicflow.data.local.SeriesCollectionCrossRef
import com.example.comicflow.data.local.SeriesEntity
import com.example.comicflow.data.local.VolumeEntity
import com.example.comicflow.data.local.WatchedFolderEntity
import com.example.comicflow.data.storage.StorageManager
import com.example.comicflow.imaging.ComicImageDecoder
import com.example.comicflow.imaging.ImageDecodeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

data class ImportOutcome(
    val importedChapters: Int,
    val skippedDuplicates: Int,
    val brokenCount: Int,
    val firstSeriesId: Long?,
    val firstChapterId: Long?
)

data class HealthReport(
    val duplicateUris: List<String>,
    val brokenChapters: List<ChapterEntity>,
    val missingChapters: List<ChapterEntity>
)

class ComicLibraryRepository(
    private val dao: ComicDao,
    private val archiveHandler: ArchiveHandler,
    private val imageDecoder: ComicImageDecoder,
    private val storageManager: StorageManager
) {
    val allSeries: Flow<List<SeriesEntity>> = dao.observeAllSeries()
    val allChapters: Flow<List<ChapterEntity>> = dao.observeAllChapters()
    val allBookmarks: Flow<List<BookmarkEntity>> = dao.observeAllBookmarks()
    val allCollections: Flow<List<CollectionEntity>> = dao.observeAllCollections()
    val allSeriesCollections: Flow<List<SeriesCollectionCrossRef>> = dao.observeAllSeriesCollections()
    val displayPresets: Flow<List<DisplayPresetEntity>> = dao.observeDisplayPresets()
    val watchedFolders: Flow<List<WatchedFolderEntity>> = dao.observeWatchedFolders()

    fun observeSeries(seriesId: Long): Flow<SeriesEntity?> = dao.observeSeriesById(seriesId)
    fun observeVolumes(seriesId: Long): Flow<List<VolumeEntity>> = dao.observeVolumesForSeries(seriesId)
    fun observeChapters(seriesId: Long): Flow<List<ChapterEntity>> = dao.observeChaptersForSeries(seriesId)
    fun observeChapter(chapterId: Long): Flow<ChapterEntity?> = dao.observeChapterById(chapterId)
    fun observeBookmarks(chapterId: Long): Flow<List<BookmarkEntity>> = dao.observeBookmarksForChapter(chapterId)

    suspend fun ensureBuiltInPresetsSeeded() = withContext(Dispatchers.IO) {
        for (preset in BuiltInDisplayPresets.all) {
            if (dao.getDisplayPreset(preset.presetId) == null) {
                dao.insertDisplayPreset(DisplayPresetEntity.fromConfig(preset, isBuiltIn = true))
            }
        }
    }

    suspend fun saveCustomPreset(config: DisplayFilterConfig) = withContext(Dispatchers.IO) {
        dao.insertDisplayPreset(DisplayPresetEntity.fromConfig(config, isBuiltIn = false))
    }

    suspend fun deleteDisplayPreset(preset: DisplayPresetEntity) = withContext(Dispatchers.IO) {
        if (!preset.isBuiltIn) dao.deleteDisplayPreset(preset)
    }

    suspend fun importDocuments(
        uris: List<Uri>,
        copyToAppLibrary: Boolean
    ): ImportOutcome = withContext(Dispatchers.IO) {
        var imported = 0
        var duplicates = 0
        var broken = 0
        var firstSeriesId: Long? = null
        var firstChapterId: Long? = null

        for (uri in uris) {
            storageManager.takePersistablePermission(uri)
            val displayName = archiveHandler.resolveDisplayName(uri)
            val finalUri = if (copyToAppLibrary && !uri.toString().contains("/tree/")) {
                storageManager.copyUriToManagedLibrary(uri, displayName).getOrDefault(uri)
            } else uri

            val existing = dao.findChaptersBySourceUri(finalUri.toString())
            if (existing.isNotEmpty()) {
                duplicates++
                if (firstSeriesId == null) firstSeriesId = existing.first().seriesId
                if (firstChapterId == null) firstChapterId = existing.first().id
                continue
            }

            val inspect = archiveHandler.inspectArchive(finalUri.toString(), hintName = displayName)
            val parsed = NaturalSort.parseChapterName(displayName)
            val guessedSeriesTitle = guessSeriesTitle(displayName)
            val series = getOrCreateSeries(guessedSeriesTitle)
            val volumeTitle = parsed.volumeNumber?.let {
                "Volume ${if (it % 1.0 == 0.0) String.format("%02d", it.toInt()) else it}"
            } ?: "Volume 01"
            val volume = getOrCreateVolume(series.id, volumeTitle)
            val existingCount = dao.getChaptersForSeries(series.id).size

            val isBroken = inspect.errorMessage != null && inspect.pages.isEmpty()
            if (isBroken) broken++

            val chapterId = dao.insertChapter(
                ChapterEntity(
                    seriesId = series.id,
                    volumeId = volume.id,
                    title = parsed.displayTitle.ifBlank { displayName.substringBeforeLast('.') },
                    chapterNumber = parsed.chapterNumber,
                    sortOrder = existingCount,
                    sourceUri = finalUri.toString(),
                    sourceFormat = inspect.format.name,
                    pageCount = inspect.pages.size,
                    isCopiedToAppStorage = copyToAppLibrary && finalUri.scheme == "file",
                    isBroken = isBroken,
                    errorMessage = inspect.errorMessage,
                    fileSizeBytes = inspect.fileSizeBytes
                )
            )
            if (series.coverPath == null && inspect.pages.isNotEmpty()) {
                generateAndSaveSeriesCover(series.id, finalUri.toString(), null, inspect.pages.first().entryPath)
            }
            if (firstSeriesId == null) firstSeriesId = series.id
            if (firstChapterId == null) firstChapterId = chapterId
            imported++
        }
        ImportOutcome(imported, duplicates, broken, firstSeriesId, firstChapterId)
    }

    suspend fun importBundleProposal(
        proposal: BundleAnalysisProposal,
        copyOuterArchiveToAppLibrary: Boolean
    ): ImportOutcome = withContext(Dispatchers.IO) {
        val originalUri = Uri.parse(proposal.archiveUri)
        storageManager.takePersistablePermission(originalUri)
        val finalUri = if (copyOuterArchiveToAppLibrary) {
            storageManager.copyUriToManagedLibrary(originalUri, proposal.archiveDisplayName)
                .getOrDefault(originalUri)
                .toString()
        } else proposal.archiveUri

        val series = getOrCreateSeries(proposal.proposedSeriesTitle.ifBlank { "Imported Series" })
        var imported = 0
        var firstChapterId: Long? = null
        val includedNodes = proposal.chapters.filter { it.included }
        val baseSort = dao.getChaptersForSeries(series.id).size

        for ((idx, node) in includedNodes.withIndex()) {
            val vol = getOrCreateVolume(series.id, node.proposedVolume.ifBlank { "Volume 01" })
            val pageCount = if (node.isNestedArchive) {
                // Lazy count only when opened unless small, or inspect safely if fast
                node.imageCount
            } else {
                node.imageCount
            }
            val chId = dao.insertChapter(
                ChapterEntity(
                    seriesId = series.id,
                    volumeId = vol.id,
                    title = node.proposedTitle,
                    chapterNumber = node.chapterNumber,
                    sortOrder = baseSort + idx,
                    sourceUri = finalUri,
                    sourceFormat = (node.nestedArchiveFormat ?: proposal.detectedFormat).name,
                    subFolderOrNestedPath = node.sourcePath,
                    pageCount = pageCount,
                    isCopiedToAppStorage = copyOuterArchiveToAppLibrary,
                    fileSizeBytes = node.totalBytes
                )
            )
            if (firstChapterId == null) firstChapterId = chId
            imported++
        }

        if (series.coverPath == null && includedNodes.isNotEmpty()) {
            val firstNode = includedNodes.first()
            val inspect = archiveHandler.inspectArchive(finalUri, firstNode.sourcePath)
            if (inspect.pages.isNotEmpty()) {
                generateAndSaveSeriesCover(series.id, finalUri, firstNode.sourcePath, inspect.pages.first().entryPath)
            }
        }

        ImportOutcome(imported, 0, 0, series.id, firstChapterId)
    }

    suspend fun addWatchedFolder(treeUri: Uri, copyToAppLibrary: Boolean): ImportOutcome =
        withContext(Dispatchers.IO) {
            storageManager.takePersistablePermission(treeUri)
            val name = archiveHandler.resolveDisplayName(treeUri)
            val existing = dao.getWatchedFolders().firstOrNull { it.treeUri == treeUri.toString() }
            if (existing == null) {
                dao.insertWatchedFolder(WatchedFolderEntity(treeUri = treeUri.toString(), displayName = name))
            }
            val discovered = storageManager.scanTreeForArchivesAndFolders(treeUri)
            importDocuments(discovered.map { it.first }, copyToAppLibrary)
        }

    suspend fun rescanAllWatchedFolders(copyToAppLibrary: Boolean): ImportOutcome =
        withContext(Dispatchers.IO) {
            var totalImported = 0
            var totalDup = 0
            var totalBroken = 0
            var firstS: Long? = null
            var firstC: Long? = null
            for (folder in dao.getWatchedFolders()) {
                val uri = Uri.parse(folder.treeUri)
                val discovered = storageManager.scanTreeForArchivesAndFolders(uri)
                val res = importDocuments(discovered.map { it.first }, copyToAppLibrary)
                totalImported += res.importedChapters
                totalDup += res.skippedDuplicates
                totalBroken += res.brokenCount
                if (firstS == null) firstS = res.firstSeriesId
                if (firstC == null) firstC = res.firstChapterId
                dao.updateWatchedFolder(folder.copy(lastScannedAt = System.currentTimeMillis()))
            }
            ImportOutcome(totalImported, totalDup, totalBroken, firstS, firstC)
        }

    suspend fun removeWatchedFolder(folder: WatchedFolderEntity) = dao.deleteWatchedFolder(folder)

    // Library Organization Actions
    suspend fun createSeries(title: String, author: String = "", description: String = ""): Long {
        val id = dao.insertSeries(SeriesEntity(title = title.trim(), author = author.trim(), description = description.trim()))
        dao.insertVolume(VolumeEntity(seriesId = id, title = "Volume 01", sortOrder = 0))
        return id
    }

    suspend fun updateSeriesMetadata(series: SeriesEntity) {
        dao.updateSeries(series.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun createVolume(seriesId: Long, title: String): Long {
        val count = dao.getVolumesForSeries(seriesId).size
        return dao.insertVolume(VolumeEntity(seriesId = seriesId, title = title.trim(), sortOrder = count))
    }

    suspend fun renameVolume(volume: VolumeEntity, newTitle: String) {
        dao.updateVolume(volume.copy(title = newTitle.trim()))
    }

    suspend fun renameChapter(chapter: ChapterEntity, newTitle: String) {
        dao.updateChapter(chapter.copy(title = newTitle.trim()))
    }

    suspend fun moveChapter(chapter: ChapterEntity, targetSeriesId: Long, targetVolumeId: Long) {
        dao.updateChapter(chapter.copy(seriesId = targetSeriesId, volumeId = targetVolumeId))
    }

    suspend fun reorderChapters(chaptersInOrder: List<ChapterEntity>) = withContext(Dispatchers.IO) {
        chaptersInOrder.forEachIndexed { idx, ch ->
            if (ch.sortOrder != idx) dao.updateChapter(ch.copy(sortOrder = idx))
        }
    }

    /**
     * Merges two chapters into a single combined CBZ stored in the app's managed library,
     * preserving the original source files untouched.
     */
    suspend fun mergeChaptersIntoCbz(
        chapters: List<ChapterEntity>,
        mergedTitle: String
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(chapters.size >= 2) { "Select at least two chapters to merge" }
            val first = chapters.first()
            val outFile = File(storageManager.managedLibraryDir, "merged_${System.currentTimeMillis()}.cbz")
            archiveHandler.mergeArchivesToCbz(chapters.map { it.sourceUri }, outFile).getOrThrow()
            val inspect = archiveHandler.inspectArchive(Uri.fromFile(outFile).toString())
            dao.insertChapter(
                ChapterEntity(
                    seriesId = first.seriesId,
                    volumeId = first.volumeId,
                    title = mergedTitle.ifBlank { "${first.title} (Merged)" },
                    chapterNumber = first.chapterNumber,
                    sortOrder = first.sortOrder,
                    sourceUri = Uri.fromFile(outFile).toString(),
                    sourceFormat = ArchiveFormat.CBZ.name,
                    pageCount = inspect.pages.size,
                    isCopiedToAppStorage = true,
                    fileSizeBytes = outFile.length()
                )
            )
        }
    }

    /**
     * Splits a chapter cleanly at [splitAfterPageIndex] into two non-destructive virtual chapters
     * (part 1: 0..splitAfterPageIndex, part 2: splitAfterPageIndex+1..end).
     */
    suspend fun splitChapterAtPage(chapter: ChapterEntity, splitAfterPageIndex: Int): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val effectiveEnd = chapter.pageEndIndex ?: (chapter.pageCount - 1)
                require(splitAfterPageIndex in chapter.pageStartIndex until effectiveEnd) {
                    "Split point must be between pages ${chapter.pageStartIndex + 1} and $effectiveEnd"
                }
                val part1Count = splitAfterPageIndex - chapter.pageStartIndex + 1
                val part2Count = effectiveEnd - splitAfterPageIndex
                dao.updateChapter(
                    chapter.copy(
                        title = "${chapter.title} (Part 1)",
                        pageEndIndex = splitAfterPageIndex,
                        pageCount = part1Count,
                        lastReadPage = chapter.lastReadPage.coerceAtMost(part1Count - 1)
                    )
                )
                dao.insertChapter(
                    ChapterEntity(
                        seriesId = chapter.seriesId,
                        volumeId = chapter.volumeId,
                        title = "${chapter.title} (Part 2)",
                        chapterNumber = chapter.chapterNumber?.let { it + 0.5 },
                        sortOrder = chapter.sortOrder + 1,
                        sourceUri = chapter.sourceUri,
                        sourceFormat = chapter.sourceFormat,
                        subFolderOrNestedPath = chapter.subFolderOrNestedPath,
                        pageStartIndex = splitAfterPageIndex + 1,
                        pageEndIndex = effectiveEnd,
                        pageCount = part2Count,
                        isCopiedToAppStorage = chapter.isCopiedToAppStorage,
                        fileSizeBytes = chapter.fileSizeBytes
                    )
                )
                Unit
            }
        }

    suspend fun updateSeriesCoverFromUri(seriesId: Long, imageBytes: ByteArray) {
        val path = storageManager.saveCoverBitmapBytes(seriesId, imageBytes)
        dao.getSeriesById(seriesId)?.let {
            dao.updateSeries(it.copy(coverPath = path, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun removeSeriesFromLibrary(series: SeriesEntity, deletePhysicalFiles: Boolean) =
        withContext(Dispatchers.IO) {
            if (deletePhysicalFiles) {
                val chapters = dao.getChaptersForSeries(series.id)
                chapters.map { it.sourceUri }.distinct().forEach { uri ->
                    storageManager.deletePhysicalSource(uri)
                }
            }
            series.coverPath?.let { File(it).delete() }
            dao.deleteSeries(series)
        }

    suspend fun removeChapterFromLibrary(chapter: ChapterEntity, deletePhysicalFile: Boolean) =
        withContext(Dispatchers.IO) {
            if (deletePhysicalFile) {
                storageManager.deletePhysicalSource(chapter.sourceUri)
            }
            dao.deleteChapter(chapter)
        }

    suspend fun updateChapterProgress(chapterId: Long, pageIndex: Int, totalPages: Int) {
        val safeTotal = totalPages.coerceAtLeast(1)
        val completed = pageIndex >= safeTotal - 1
        dao.updateReadingProgress(chapterId, pageIndex.coerceIn(0, safeTotal - 1), completed, System.currentTimeMillis())
    }

    suspend fun updateChapterPageCount(chapter: ChapterEntity, pageCount: Int, isBroken: Boolean, errorMsg: String?) {
        dao.updateChapter(chapter.copy(pageCount = pageCount, isBroken = isBroken, errorMessage = errorMsg))
    }

    suspend fun toggleChapterSpreadOverride(chapterId: Long, pageIndex: Int) {
        val ch = dao.getChapterById(chapterId) ?: return
        val set = ch.customSpreadOverrides
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .toMutableSet()
        if (!set.add(pageIndex)) set.remove(pageIndex)
        dao.updateChapter(ch.copy(customSpreadOverrides = set.sorted().joinToString(",")))
    }

    suspend fun toggleBookmark(chapterId: Long, pageIndex: Int, existingBookmarks: List<BookmarkEntity>, note: String = "") {
        val match = existingBookmarks.firstOrNull { it.pageIndex == pageIndex }
        if (match != null) {
            dao.deleteBookmark(match)
        } else {
            dao.insertBookmark(BookmarkEntity(chapterId = chapterId, pageIndex = pageIndex, note = note))
        }
    }

    suspend fun createCollection(name: String) {
        if (name.isNotBlank()) dao.insertCollection(CollectionEntity(name = name.trim()))
    }

    suspend fun deleteCollection(collection: CollectionEntity) = dao.deleteCollection(collection)

    suspend fun toggleSeriesInCollection(seriesId: Long, collectionId: Long, currentlyIn: Boolean) {
        val ref = SeriesCollectionCrossRef(seriesId, collectionId)
        if (currentlyIn) dao.removeSeriesFromCollection(ref) else dao.addSeriesToCollection(ref)
    }

    suspend fun runLibraryHealthCheck(): HealthReport = withContext(Dispatchers.IO) {
        val chapters = dao.getAllChaptersSnapshot()
        val duplicates = chapters.groupBy { it.sourceUri to it.subFolderOrNestedPath }
            .filter { it.value.size > 1 }
            .keys.map { it.first }
        val broken = chapters.filter { it.isBroken }
        val missing = chapters.filter { !storageManager.checkUriAccessible(it.sourceUri) }
        HealthReport(duplicates, broken, missing)
    }

    private suspend fun getOrCreateSeries(title: String): SeriesEntity {
        val existing = dao.findSeriesByTitle(title)
        if (existing != null) return existing
        val id = dao.insertSeries(SeriesEntity(title = title))
        return dao.getSeriesById(id) ?: SeriesEntity(id = id, title = title)
    }

    private suspend fun getOrCreateVolume(seriesId: Long, title: String): VolumeEntity {
        val existing = dao.findVolumeByTitle(seriesId, title)
        if (existing != null) return existing
        val sort = dao.getVolumesForSeries(seriesId).size
        val id = dao.insertVolume(VolumeEntity(seriesId = seriesId, title = title, sortOrder = sort))
        return VolumeEntity(id = id, seriesId = seriesId, title = title, sortOrder = sort)
    }

    private suspend fun generateAndSaveSeriesCover(
        seriesId: Long,
        uriString: String,
        subPath: String?,
        firstEntryPath: String
    ) {
        try {
            val bytes = archiveHandler.openPageBytes(uriString, subPath, firstEntryPath) ?: return
            val decoded = imageDecoder.decodePage("cover_$seriesId", bytes, firstEntryPath, maxWidth = 600, maxHeight = 900)
            if (decoded is ImageDecodeResult.Success) {
                val baos = ByteArrayOutputStream()
                decoded.bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                updateSeriesCoverFromUri(seriesId, baos.toByteArray())
            }
        } catch (_: Throwable) {
        }
    }

    private fun guessSeriesTitle(fileName: String): String {
        val base = fileName.substringBeforeLast('.').replace('_', ' ').trim()
        val stripped = base
            .replace(Regex("""(?i)\b(?:vol(?:ume)?|v|ch(?:apter)?|ep)\.?\s*\d+(?:\.\d+)?.*$"""), "")
            .trim(' ', '-', '_', '.')
        return stripped.ifBlank { base }.ifBlank { "Imported Comic" }
    }
}
