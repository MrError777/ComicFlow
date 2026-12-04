package com.example.comicflow.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.comicflow.AppContainer
import com.example.comicflow.core.model.BundleAnalysisProposal
import com.example.comicflow.core.model.LibraryFilter
import com.example.comicflow.core.model.LibraryLayoutMode
import com.example.comicflow.core.model.LibrarySortOrder
import com.example.comicflow.data.local.BookmarkEntity
import com.example.comicflow.data.local.ChapterEntity
import com.example.comicflow.data.local.CollectionEntity
import com.example.comicflow.data.local.DisplayPresetEntity
import com.example.comicflow.data.local.SeriesCollectionCrossRef
import com.example.comicflow.data.local.SeriesEntity
import com.example.comicflow.data.local.VolumeEntity
import com.example.comicflow.data.local.WatchedFolderEntity
import com.example.comicflow.data.preferences.ReaderUserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SeriesWithStats(
    val series: SeriesEntity,
    val chapterCount: Int,
    val volumeCount: Int,
    val completedChapters: Int,
    val unreadChapters: Int,
    val progressFraction: Float,
    val latestReadAt: Long?,
    val continueChapter: ChapterEntity?,
    val collectionIds: Set<Long>
)

data class ContinueReadingItem(
    val series: SeriesEntity,
    val chapter: ChapterEntity
)

data class LibraryUiState(
    val allSeriesStats: List<SeriesWithStats> = emptyList(),
    val filteredSeries: List<SeriesWithStats> = emptyList(),
    val continueReading: List<ContinueReadingItem> = emptyList(),
    val recentlyOpened: List<SeriesWithStats> = emptyList(),
    val recentlyAdded: List<SeriesWithStats> = emptyList(),
    val favourites: List<SeriesWithStats> = emptyList(),
    val collections: List<CollectionEntity> = emptyList(),
    val watchedFolders: List<WatchedFolderEntity> = emptyList(),
    val bookmarksCount: Int = 0,
    val searchQuery: String = "",
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val activeCollectionId: Long? = null,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.RECENTLY_OPENED,
    val layoutMode: LibraryLayoutMode = LibraryLayoutMode.GRID,
    val isImporting: Boolean = false,
    val statusBanner: String? = null,
    val pendingBundleProposal: BundleAnalysisProposal? = null
)

class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    private val repo = container.libraryRepository
    private val prefsRepo = container.preferencesRepository

    private val searchQuery = MutableStateFlow("")
    private val activeFilter = MutableStateFlow(LibraryFilter.ALL)
    private val activeCollectionId = MutableStateFlow<Long?>(null)
    private val isImporting = MutableStateFlow(false)
    private val statusBanner = MutableStateFlow<String?>(null)
    private val pendingBundleProposal = MutableStateFlow<BundleAnalysisProposal?>(null)

    private data class BaseData(
        val series: List<SeriesEntity>,
        val chapters: List<ChapterEntity>,
        val collections: List<CollectionEntity>,
        val crossRefs: List<SeriesCollectionCrossRef>,
        val bookmarks: List<BookmarkEntity>,
        val watchedFolders: List<WatchedFolderEntity>,
        val prefs: ReaderUserPreferences
    )

    private val baseDataFlow = combine(
        repo.allSeries,
        repo.allChapters,
        repo.allCollections,
        repo.allSeriesCollections,
        repo.allBookmarks
    ) { s, ch, col, refs, bm ->
        arrayOf<Any>(s, ch, col, refs, bm)
    }.combine(repo.watchedFolders) { arr, folders ->
        @Suppress("UNCHECKED_CAST")
        Triple(arr, folders, Unit)
    }.combine(prefsRepo.preferencesFlow) { (arr, folders, _), prefs ->
        @Suppress("UNCHECKED_CAST")
        BaseData(
            series = arr[0] as List<SeriesEntity>,
            chapters = arr[1] as List<ChapterEntity>,
            collections = arr[2] as List<CollectionEntity>,
            crossRefs = arr[3] as List<SeriesCollectionCrossRef>,
            bookmarks = arr[4] as List<BookmarkEntity>,
            watchedFolders = folders,
            prefs = prefs
        )
    }

    val uiState: StateFlow<LibraryUiState> = combine(
        baseDataFlow,
        searchQuery,
        activeFilter,
        activeCollectionId,
        combine(isImporting, statusBanner, pendingBundleProposal) { imp, msg, prop -> Triple(imp, msg, prop) }
    ) { base, query, filter, colId, (importing, banner, proposal) ->
        val chaptersBySeries = base.chapters.groupBy { it.seriesId }
        val colsBySeries = base.crossRefs.groupBy({ it.seriesId }, { it.collectionId })

        val statsList = base.series.map { s ->
            val chs = chaptersBySeries[s.id].orEmpty()
            val completed = chs.count { it.isCompleted }
            val unread = chs.count { !it.isCompleted && it.lastReadPage == 0 }
            val totalPages = chs.sumOf { it.pageCount.coerceAtLeast(1) }
            val readPages = chs.sumOf {
                if (it.isCompleted) it.pageCount.coerceAtLeast(1) else it.lastReadPage.coerceAtLeast(0)
            }
            val progress = if (chs.isEmpty()) 0f else (readPages.toFloat() / totalPages.coerceAtLeast(1)).coerceIn(0f, 1f)
            val latestRead = chs.mapNotNull { it.lastReadAt }.maxOrNull()
            val continueCh = chs
                .filter { !it.isCompleted }
                .sortedWith(compareByDescending<ChapterEntity> { it.lastReadAt ?: 0L }.thenBy { it.sortOrder })
                .firstOrNull() ?: chs.firstOrNull()

            SeriesWithStats(
                series = s,
                chapterCount = chs.size,
                volumeCount = chs.map { it.volumeId }.distinct().size,
                completedChapters = completed,
                unreadChapters = unread,
                progressFraction = progress,
                latestReadAt = latestRead,
                continueChapter = continueCh,
                collectionIds = colsBySeries[s.id]?.toSet().orEmpty()
            )
        }

        val filtered = statsList.filter { item ->
            val matchesQuery = query.isBlank() ||
                item.series.title.contains(query, ignoreCase = true) ||
                item.series.author.contains(query, ignoreCase = true)
            val matchesCol = colId == null || colId in item.collectionIds
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.CONTINUE_READING -> item.progressFraction > 0f && item.completedChapters < item.chapterCount
                LibraryFilter.UNREAD -> item.unreadChapters > 0
                LibraryFilter.COMPLETED -> item.chapterCount > 0 && item.completedChapters == item.chapterCount
                LibraryFilter.FAVOURITES -> item.series.isFavorite
            }
            matchesQuery && matchesCol && matchesFilter
        }

        val sorted = when (base.prefs.librarySortOrder) {
            LibrarySortOrder.RECENTLY_OPENED -> filtered.sortedByDescending { it.latestReadAt ?: it.series.updatedAt }
            LibrarySortOrder.RECENTLY_ADDED -> filtered.sortedByDescending { it.series.createdAt }
            LibrarySortOrder.TITLE_ASC -> filtered.sortedBy { it.series.title.lowercase() }
            LibrarySortOrder.TITLE_DESC -> filtered.sortedByDescending { it.series.title.lowercase() }
            LibrarySortOrder.PROGRESS -> filtered.sortedByDescending { it.progressFraction }
        }

        val seriesMap = base.series.associateBy { it.id }
        val continueItems = base.chapters
            .filter { it.lastReadAt != null && !it.isCompleted }
            .sortedByDescending { it.lastReadAt }
            .mapNotNull { ch -> seriesMap[ch.seriesId]?.let { ContinueReadingItem(it, ch) } }
            .take(10)

        LibraryUiState(
            allSeriesStats = statsList,
            filteredSeries = sorted,
            continueReading = continueItems,
            recentlyOpened = statsList.filter { it.latestReadAt != null }.sortedByDescending { it.latestReadAt }.take(10),
            recentlyAdded = statsList.sortedByDescending { it.series.createdAt }.take(10),
            favourites = statsList.filter { it.series.isFavorite },
            collections = base.collections,
            watchedFolders = base.watchedFolders,
            bookmarksCount = base.bookmarks.size,
            searchQuery = query,
            activeFilter = filter,
            activeCollectionId = colId,
            sortOrder = base.prefs.librarySortOrder,
            layoutMode = base.prefs.libraryLayoutMode,
            isImporting = importing,
            statusBanner = banner,
            pendingBundleProposal = proposal
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

    val displayPresets: StateFlow<List<DisplayPresetEntity>> = repo.displayPresets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observeSeries(seriesId: Long): Flow<SeriesEntity?> = repo.observeSeries(seriesId)
    fun observeVolumes(seriesId: Long): Flow<List<VolumeEntity>> = repo.observeVolumes(seriesId)
    fun observeChapters(seriesId: Long): Flow<List<ChapterEntity>> = repo.observeChapters(seriesId)

    fun setSearchQuery(q: String) { searchQuery.value = q }
    fun setFilter(filter: LibraryFilter) { activeFilter.value = filter }
    fun setCollectionFilter(collectionId: Long?) { activeCollectionId.value = collectionId }

    fun setSortOrder(order: LibrarySortOrder) {
        viewModelScope.launch { prefsRepo.updateAppSettings(librarySort = order) }
    }

    fun toggleLayoutMode() {
        viewModelScope.launch {
            val next = if (uiState.value.layoutMode == LibraryLayoutMode.GRID) LibraryLayoutMode.LIST else LibraryLayoutMode.GRID
            prefsRepo.updateAppSettings(libraryLayout = next)
        }
    }

    fun clearBanner() { statusBanner.value = null }

    fun importDocuments(uris: List<Uri>, copyToAppLibrary: Boolean) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isImporting.value = true
            val res = repo.importDocuments(uris, copyToAppLibrary)
            isImporting.value = false
            statusBanner.value = buildString {
                append("Imported ${res.importedChapters} item(s)")
                if (res.skippedDuplicates > 0) append(", skipped ${res.skippedDuplicates} duplicate(s)")
                if (res.brokenCount > 0) append(" (${res.brokenCount} reported archive warning)")
            }
        }
    }

    fun loadSampleComic(onReadyToRead: ((Long) -> Unit)? = null) {
        viewModelScope.launch {
            isImporting.value = true
            val uriRes = container.storageManager.copySampleComicAssetToManagedLibrary()
            uriRes.onSuccess { uri ->
                val res = repo.importDocuments(listOf(uri), copyToAppLibrary = false)
                isImporting.value = false
                statusBanner.value = if (res.importedChapters > 0) {
                    "Loaded Sample Comic (5 pages, includes 2-page spread)"
                } else {
                    "Sample Comic is already in your library"
                }
                res.firstChapterId?.let { chId -> onReadyToRead?.invoke(chId) }
            }.onFailure { err ->
                isImporting.value = false
                statusBanner.value = err.message ?: "Failed to load sample comic"
            }
        }
    }

    fun exportSampleComicToUri(destUri: Uri) {
        viewModelScope.launch {
            val bytes = container.storageManager.readSampleComicAssetBytes()
            if (bytes == null) {
                statusBanner.value = "Sample comic asset unavailable"
                return@launch
            }
            container.storageManager.writeBytesToExportUri(destUri, bytes)
                .onSuccess { size ->
                    statusBanner.value = "Saved sample CBZ (${size / 1024} KB). Pick it anytime via Android File Picker."
                }
                .onFailure { err ->
                    statusBanner.value = err.message ?: "Could not save sample CBZ"
                }
        }
    }

    fun importWatchedFolder(treeUri: Uri, copyToAppLibrary: Boolean) {
        viewModelScope.launch {
            isImporting.value = true
            val res = repo.addWatchedFolder(treeUri, copyToAppLibrary)
            isImporting.value = false
            statusBanner.value = "Folder scanned: ${res.importedChapters} new comic(s) added"
        }
    }

    fun rescanWatchedFolders(copyToAppLibrary: Boolean) {
        viewModelScope.launch {
            isImporting.value = true
            val res = repo.rescanAllWatchedFolders(copyToAppLibrary)
            isImporting.value = false
            statusBanner.value = "Re-scan complete: ${res.importedChapters} new chapter(s) found"
        }
    }

    fun analyzeZipBundle(uri: Uri) {
        viewModelScope.launch {
            isImporting.value = true
            container.storageManager.takePersistablePermission(uri)
            val result = container.bundleAnalyzer.analyzeBundle(uri.toString())
            isImporting.value = false
            result.onSuccess { proposal ->
                pendingBundleProposal.value = proposal
            }.onFailure { err ->
                statusBanner.value = err.message ?: "Could not analyze ZIP bundle"
            }
        }
    }

    fun updatePendingProposal(proposal: BundleAnalysisProposal) {
        pendingBundleProposal.value = proposal
    }

    fun dismissPendingProposal() {
        pendingBundleProposal.value = null
    }

    fun confirmImportBundle(copyOuterArchive: Boolean) {
        val proposal = pendingBundleProposal.value ?: return
        pendingBundleProposal.value = null
        viewModelScope.launch {
            isImporting.value = true
            val outcome = repo.importBundleProposal(proposal, copyOuterArchive)
            isImporting.value = false
            statusBanner.value = "Organized ${outcome.importedChapters} chapter(s) into \"${proposal.proposedSeriesTitle}\""
        }
    }

    fun toggleFavorite(series: SeriesEntity) {
        viewModelScope.launch { repo.updateSeriesMetadata(series.copy(isFavorite = !series.isFavorite)) }
    }

    fun updateSeriesDetails(
        series: SeriesEntity,
        title: String,
        author: String,
        description: String,
        directionOverride: String?,
        displayPresetId: String?
    ) {
        viewModelScope.launch {
            repo.updateSeriesMetadata(
                series.copy(
                    title = title.trim().ifBlank { series.title },
                    author = author.trim(),
                    description = description.trim(),
                    readingDirectionOverride = directionOverride,
                    displayPresetId = displayPresetId
                )
            )
        }
    }

    fun createSeries(title: String, author: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repo.createSeries(title, author) }
    }

    fun createVolume(seriesId: Long, title: String) {
        if (title.isBlank()) return
        viewModelScope.launch { repo.createVolume(seriesId, title) }
    }

    fun renameVolume(volume: VolumeEntity, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch { repo.renameVolume(volume, newTitle) }
    }

    fun renameChapter(chapter: ChapterEntity, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch { repo.renameChapter(chapter, newTitle) }
    }

    fun moveChapter(chapter: ChapterEntity, targetSeriesId: Long, targetVolumeId: Long) {
        viewModelScope.launch { repo.moveChapter(chapter, targetSeriesId, targetVolumeId) }
    }

    fun moveChapterOrder(chapters: List<ChapterEntity>, index: Int, delta: Int) {
        val target = index + delta
        if (index !in chapters.indices || target !in chapters.indices) return
        val mutable = chapters.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(target, moved)
        viewModelScope.launch { repo.reorderChapters(mutable) }
    }

    fun mergeChapters(chapters: List<ChapterEntity>, title: String) {
        viewModelScope.launch {
            repo.mergeChaptersIntoCbz(chapters, title)
                .onSuccess { statusBanner.value = "Merged ${chapters.size} chapters into CBZ" }
                .onFailure { statusBanner.value = it.message ?: "Merge failed" }
        }
    }

    fun splitChapter(chapter: ChapterEntity, splitAfterOneBasedPage: Int) {
        viewModelScope.launch {
            repo.splitChapterAtPage(chapter, splitAfterOneBasedPage - 1)
                .onSuccess { statusBanner.value = "Chapter split into two parts" }
                .onFailure { statusBanner.value = it.message ?: "Split failed" }
        }
    }

    fun updateCoverFromPicker(seriesId: Long, uri: Uri) {
        viewModelScope.launch {
            val bytes = container.storageManager.readRawUriBytes(uri)
            if (bytes != null) {
                repo.updateSeriesCoverFromUri(seriesId, bytes)
                statusBanner.value = "Series cover updated"
            }
        }
    }

    fun removeSeries(series: SeriesEntity, deletePhysicalFiles: Boolean) {
        viewModelScope.launch {
            repo.removeSeriesFromLibrary(series, deletePhysicalFiles)
            statusBanner.value = if (deletePhysicalFiles) "Series & files deleted" else "Removed from library (source files kept)"
        }
    }

    fun removeChapter(chapter: ChapterEntity, deletePhysicalFile: Boolean) {
        viewModelScope.launch {
            repo.removeChapterFromLibrary(chapter, deletePhysicalFile)
            statusBanner.value = if (deletePhysicalFile) "Chapter & file deleted" else "Removed from library"
        }
    }

    fun createCollection(name: String) {
        viewModelScope.launch { repo.createCollection(name) }
    }

    fun toggleSeriesCollection(seriesId: Long, collectionId: Long, currentlyIn: Boolean) {
        viewModelScope.launch { repo.toggleSeriesInCollection(seriesId, collectionId, currentlyIn) }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = LibraryViewModel(container) as T
        }
    }
}
