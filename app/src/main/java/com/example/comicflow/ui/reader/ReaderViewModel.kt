package com.example.comicflow.ui.reader

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.comicflow.AppContainer
import com.example.comicflow.core.model.BuiltInDisplayPresets
import com.example.comicflow.core.model.ComicPageEntry
import com.example.comicflow.core.model.DisplayFilterConfig
import com.example.comicflow.core.model.ReaderBackground
import com.example.comicflow.core.model.ReaderPagePair
import com.example.comicflow.core.model.ReadingDirection
import com.example.comicflow.core.model.ReadingMode
import com.example.comicflow.core.model.ScaleMode
import com.example.comicflow.data.local.BookmarkEntity
import com.example.comicflow.data.local.ChapterEntity
import com.example.comicflow.data.local.DisplayPresetEntity
import com.example.comicflow.data.local.SeriesEntity
import com.example.comicflow.data.preferences.ReaderUserPreferences
import com.example.comicflow.imaging.ImageDecodeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

data class DecodedPageState(
    val pageIndex: Int,
    val bitmap: Bitmap? = null,
    val animatedDrawable: Drawable? = null,
    val width: Int = 0,
    val height: Int = 0,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

data class ReaderUiState(
    val isLoadingChapter: Boolean = true,
    val errorMessage: String? = null,
    val series: SeriesEntity? = null,
    val chapter: ChapterEntity? = null,
    val allSeriesChapters: List<ChapterEntity> = emptyList(),
    val pages: List<ComicPageEntry> = emptyList(),
    val pagePairs: List<ReaderPagePair> = emptyList(),
    val currentPageIndex: Int = 0,
    val effectiveReadingMode: ReadingMode = ReadingMode.HORIZONTAL_PAGED,
    val effectiveDirection: ReadingDirection = ReadingDirection.LTR,
    val effectiveScaleMode: ScaleMode = ScaleMode.FIT_SCREEN,
    val displayFilter: DisplayFilterConfig = DisplayFilterConfig(),
    val presets: List<DisplayPresetEntity> = emptyList(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val decodedPages: Map<Int, DecodedPageState> = emptyMap(),
    val pageAspectRatios: Map<Int, Float> = emptyMap(),
    val manualSpreadOverrides: Set<Int> = emptySet(),
    val preferences: ReaderUserPreferences = ReaderUserPreferences()
) {
    val isCurrentPageBookmarked: Boolean
        get() = bookmarks.any { it.pageIndex == currentPageIndex }

    val nextChapter: ChapterEntity?
        get() {
            val ch = chapter ?: return null
            val idx = allSeriesChapters.indexOfFirst { it.id == ch.id }
            return if (idx >= 0 && idx + 1 < allSeriesChapters.size) allSeriesChapters[idx + 1] else null
        }

    val previousChapter: ChapterEntity?
        get() {
            val ch = chapter ?: return null
            val idx = allSeriesChapters.indexOfFirst { it.id == ch.id }
            return if (idx > 0) allSeriesChapters[idx - 1] else null
        }
}

class ReaderViewModel(
    private val container: AppContainer,
    initialChapterId: Long
) : ViewModel() {

    private val repo = container.libraryRepository
    private val archiveHandler = container.archiveHandler
    private val decoder = container.imageDecoder
    private val prefsRepo = container.preferencesRepository

    private val activeChapterId = MutableStateFlow(initialChapterId)
    private val isLoadingChapter = MutableStateFlow(true)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val pages = MutableStateFlow<List<ComicPageEntry>>(emptyList())
    private val currentPageIndex = MutableStateFlow(0)
    private val decodedPages = MutableStateFlow<Map<Int, DecodedPageState>>(emptyMap())
    private val pageAspectRatios = MutableStateFlow<Map<Int, Float>>(emptyMap())
    private val manualOverrides = MutableStateFlow<Set<Int>>(emptySet())
    private val seriesChapters = MutableStateFlow<List<ChapterEntity>>(emptyList())
    private val activeSeries = MutableStateFlow<SeriesEntity?>(null)
    private val activeChapter = MutableStateFlow<ChapterEntity?>(null)
    private val sessionReadingMode = MutableStateFlow<ReadingMode?>(null)
    private val sessionDirection = MutableStateFlow<ReadingDirection?>(null)
    private val sessionScaleMode = MutableStateFlow<ScaleMode?>(null)
    private val sessionDisplayFilter = MutableStateFlow<DisplayFilterConfig?>(null)

    private val decodeMutex = Mutex()
    private val activeDecodeJobs = mutableMapOf<Int, Job>()

    val uiState: StateFlow<ReaderUiState> = combine(
        combine(
            isLoadingChapter,
            errorMessage,
            activeSeries,
            activeChapter,
            seriesChapters
        ) { loading, err, series, ch, list ->
            arrayOf<Any?>(loading, err, series, ch, list)
        },
        combine(
            pages,
            currentPageIndex,
            decodedPages,
            pageAspectRatios,
            manualOverrides
        ) { p, idx, dec, ratios, ov ->
            arrayOf<Any>(p, idx, dec, ratios, ov)
        },
        combine(
            prefsRepo.preferencesFlow,
            repo.displayPresets,
            sessionReadingMode,
            sessionDirection,
            sessionScaleMode
        ) { prefs, presets, rm, dir, sc ->
            arrayOf<Any?>(prefs, presets, rm, dir, sc)
        },
        combine(
            sessionDisplayFilter,
            repo.allBookmarks
        ) { df, allBm -> df to allBm }
    ) { g1, g2, g3, (sessFilter, allBm) ->
        @Suppress("UNCHECKED_CAST")
        val loading = g1[0] as Boolean
        val err = g1[1] as String?
        val series = g1[2] as SeriesEntity?
        val chapter = g1[3] as ChapterEntity?
        @Suppress("UNCHECKED_CAST")
        val chList = g1[4] as List<ChapterEntity>

        @Suppress("UNCHECKED_CAST")
        val pageList = g2[0] as List<ComicPageEntry>
        val pageIdx = g2[1] as Int
        @Suppress("UNCHECKED_CAST")
        val decMap = g2[2] as Map<Int, DecodedPageState>
        @Suppress("UNCHECKED_CAST")
        val ratios = g2[3] as Map<Int, Float>
        @Suppress("UNCHECKED_CAST")
        val overrides = g2[4] as Set<Int>

        val prefs = g3[0] as ReaderUserPreferences
        @Suppress("UNCHECKED_CAST")
        val presets = g3[1] as List<DisplayPresetEntity>
        val rm = (g3[2] as ReadingMode?) ?: prefs.defaultReadingMode
        val rawDir = (g3[3] as ReadingDirection?)
            ?: series?.readingDirectionOverride?.let { runCatching { ReadingDirection.valueOf(it) }.getOrNull() }
            ?: prefs.defaultReadingDirection
        val resolvedDir = resolveDirection(rawDir, series?.title, chapter?.title, pageList)
        val scale = (g3[4] as ScaleMode?) ?: prefs.defaultScaleMode
        val filter = sessFilter ?: prefs.displayFilter

        val pairs = buildPagePairs(
            pages = pageList,
            mode = rm,
            direction = resolvedDir,
            smartSpread = prefs.smartSpreadDetection,
            threshold = prefs.spreadAspectRatioThreshold,
            ratios = ratios,
            overrides = overrides
        )

        val chapterBookmarks = allBm.filter { it.chapterId == chapter?.id }

        ReaderUiState(
            isLoadingChapter = loading,
            errorMessage = err,
            series = series,
            chapter = chapter,
            allSeriesChapters = chList,
            pages = pageList,
            pagePairs = pairs,
            currentPageIndex = pageIdx,
            effectiveReadingMode = rm,
            effectiveDirection = resolvedDir,
            effectiveScaleMode = scale,
            displayFilter = filter,
            presets = presets,
            bookmarks = chapterBookmarks,
            decodedPages = decMap,
            pageAspectRatios = ratios,
            manualSpreadOverrides = overrides,
            preferences = prefs
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderUiState())

    init {
        loadChapter(initialChapterId)
    }

    fun loadChapter(chapterId: Long) {
        activeChapterId.value = chapterId
        activeDecodeJobs.values.forEach { it.cancel() }
        activeDecodeJobs.clear()
        decodedPages.value = emptyMap()
        pageAspectRatios.value = emptyMap()

        viewModelScope.launch {
            isLoadingChapter.value = true
            errorMessage.value = null
            val dao = container.database.comicDao()
            val ch = dao.getChapterById(chapterId)
            if (ch == null) {
                isLoadingChapter.value = false
                errorMessage.value = "Chapter not found in library."
                return@launch
            }
            activeChapter.value = ch
            val series = dao.getSeriesById(ch.seriesId)
            activeSeries.value = series
            seriesChapters.value = dao.getChaptersForSeries(ch.seriesId)

            // Apply series-specific display preset if configured
            if (series?.displayPresetId != null) {
                val preset = dao.getDisplayPreset(series.displayPresetId)
                if (preset != null) {
                    sessionDisplayFilter.value = preset.toConfig()
                }
            }

            manualOverrides.value = ch.customSpreadOverrides
                .split(',')
                .mapNotNull { it.toIntOrNull() }
                .toSet()

            val prefs = prefsRepo.preferencesFlow.first()
            decoder.updateCacheBudgetMb(prefs.imageCacheSizeMb)

            val inspect = archiveHandler.inspectArchive(ch.sourceUri, ch.subFolderOrNestedPath, ch.title)
            if (inspect.pages.isEmpty()) {
                isLoadingChapter.value = false
                errorMessage.value = inspect.errorMessage ?: "No readable pages found."
                repo.updateChapterPageCount(ch, 0, true, errorMessage.value)
                return@launch
            }

            // Respect virtual split chapter bounds if applicable
            val start = ch.pageStartIndex.coerceIn(0, inspect.pages.lastIndex)
            val end = (ch.pageEndIndex ?: inspect.pages.lastIndex).coerceIn(start, inspect.pages.lastIndex)
            val sliced = inspect.pages.subList(start, end + 1).mapIndexed { i, entry -> entry.copy(index = i) }

            pages.value = sliced
            repo.updateChapterPageCount(ch, sliced.size, false, null)

            val startPage = ch.lastReadPage.coerceIn(0, (sliced.size - 1).coerceAtLeast(0))
            currentPageIndex.value = startPage
            isLoadingChapter.value = false

            ensurePagesLoadedAround(startPage)
        }
    }

    fun onPageSelected(index: Int) {
        val list = pages.value
        if (list.isEmpty()) return
        val clamped = index.coerceIn(0, list.lastIndex)
        currentPageIndex.value = clamped
        val ch = activeChapter.value ?: return
        viewModelScope.launch {
            repo.updateChapterProgress(ch.id, clamped, list.size)
        }
        ensurePagesLoadedAround(clamped)
    }

    fun ensurePagesLoadedAround(centerIndex: Int) {
        val list = pages.value
        if (list.isEmpty()) return
        val prefs = uiState.value.preferences
        val radius = prefs.preloadPagesCount.coerceIn(1, 5)
        val range = (centerIndex - 1).coerceAtLeast(0)..(centerIndex + radius).coerceAtMost(list.lastIndex)
        for (i in range) {
            requestPageDecode(i)
        }
    }

    fun requestPageDecode(pageIndex: Int) {
        val list = pages.value
        if (pageIndex !in list.indices) return
        val existing = decodedPages.value[pageIndex]
        if (existing != null && (existing.bitmap != null || existing.isLoading)) return
        if (activeDecodeJobs[pageIndex]?.isActive == true) return

        val ch = activeChapter.value ?: return
        val entry = list[pageIndex]
        val prefs = uiState.value.preferences

        activeDecodeJobs[pageIndex] = viewModelScope.launch(Dispatchers.IO) {
            decodedPages.value = decodedPages.value + (pageIndex to DecodedPageState(pageIndex, isLoading = true))
            val cacheKey = "${ch.sourceUri}|${ch.subFolderOrNestedPath}|${entry.entryPath}|${prefs.autoCropMargins}"
            try {
                val bytes = archiveHandler.openPageBytes(ch.sourceUri, ch.subFolderOrNestedPath, entry.entryPath)
                if (bytes == null) {
                    decodedPages.value = decodedPages.value + (
                        pageIndex to DecodedPageState(pageIndex, errorMessage = "Unable to read ${entry.fileName}")
                    )
                    return@launch
                }
                when (val result = decoder.decodePage(
                    cacheKey = cacheKey,
                    bytes = bytes,
                    fileNameHint = entry.fileName,
                    autoCropMargins = prefs.autoCropMargins
                )) {
                    is ImageDecodeResult.Success -> {
                        val ratio = if (result.bitmap.height > 0) {
                            result.bitmap.width.toFloat() / result.bitmap.height.toFloat()
                        } else 0.7f
                        decodeMutex.withLock {
                            pageAspectRatios.value = pageAspectRatios.value + (pageIndex to ratio)
                            decodedPages.value = decodedPages.value + (
                                pageIndex to DecodedPageState(
                                    pageIndex = pageIndex,
                                    bitmap = result.bitmap,
                                    animatedDrawable = result.animatedDrawable,
                                    width = result.originalWidth,
                                    height = result.originalHeight,
                                    isLoading = false
                                )
                            )
                        }
                    }
                    is ImageDecodeResult.Error -> {
                        decodedPages.value = decodedPages.value + (
                            pageIndex to DecodedPageState(pageIndex, errorMessage = result.message)
                        )
                    }
                }
            } catch (t: Throwable) {
                decodedPages.value = decodedPages.value + (
                    pageIndex to DecodedPageState(pageIndex, errorMessage = t.message ?: "Decode error")
                )
            }
        }
    }

    fun setReadingMode(mode: ReadingMode) {
        sessionReadingMode.value = mode
        viewModelScope.launch { prefsRepo.updateReadingPreferences(readingMode = mode) }
    }

    fun setReadingDirection(direction: ReadingDirection) {
        sessionDirection.value = direction
        viewModelScope.launch { prefsRepo.updateReadingPreferences(readingDirection = direction) }
    }

    fun setScaleMode(scaleMode: ScaleMode) {
        sessionScaleMode.value = scaleMode
        viewModelScope.launch { prefsRepo.updateReadingPreferences(scaleMode = scaleMode) }
    }

    fun setReaderBackground(bg: ReaderBackground) {
        viewModelScope.launch { prefsRepo.updateReadingPreferences(readerBackground = bg) }
    }

    fun setAutoCrop(enabled: Boolean) {
        decodedPages.value = emptyMap()
        viewModelScope.launch {
            prefsRepo.updateReadingPreferences(autoCrop = enabled)
            ensurePagesLoadedAround(currentPageIndex.value)
        }
    }

    fun toggleSmartSpread(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.updateReadingPreferences(smartSpread = enabled) }
    }

    fun toggleManualSpreadOverride(pageIndex: Int) {
        val ch = activeChapter.value ?: return
        val next = manualOverrides.value.toMutableSet()
        if (!next.add(pageIndex)) next.remove(pageIndex)
        manualOverrides.value = next
        viewModelScope.launch { repo.toggleChapterSpreadOverride(ch.id, pageIndex) }
    }

    fun updateDisplayFilter(config: DisplayFilterConfig) {
        sessionDisplayFilter.value = config
        viewModelScope.launch { prefsRepo.updateDisplayFilter(config) }
    }

    fun applyDisplayPreset(preset: DisplayFilterConfig) {
        updateDisplayFilter(preset)
    }

    fun saveCustomPreset(name: String) {
        val current = uiState.value.displayFilter
        val id = "custom_${System.currentTimeMillis()}"
        val saved = current.copy(presetId = id, presetName = name.trim().ifBlank { "Custom Preset" })
        sessionDisplayFilter.value = saved
        viewModelScope.launch {
            repo.saveCustomPreset(saved)
            prefsRepo.updateDisplayFilter(saved)
        }
    }

    fun assignCurrentPresetToSeries() {
        val s = activeSeries.value ?: return
        val presetId = uiState.value.displayFilter.presetId
        viewModelScope.launch {
            repo.updateSeriesMetadata(s.copy(displayPresetId = presetId))
            activeSeries.value = s.copy(displayPresetId = presetId)
        }
    }

    fun toggleBookmark(note: String = "") {
        val ch = activeChapter.value ?: return
        viewModelScope.launch {
            repo.toggleBookmark(ch.id, currentPageIndex.value, uiState.value.bookmarks, note)
        }
    }

    private fun resolveDirection(
        configured: ReadingDirection,
        seriesTitle: String?,
        chapterTitle: String?,
        pages: List<ComicPageEntry>
    ): ReadingDirection {
        if (configured != ReadingDirection.AUTO) return configured
        val text = "${seriesTitle.orEmpty()} ${chapterTitle.orEmpty()}".lowercase(Locale.ROOT)
        // Heuristic: Japanese manga / tankoubon keywords default to RTL; webtoon / western default to LTR
        val mangaHints = listOf("manga", "jp", "raw", "tankoubon", "chapter", "vol.", "ch.")
        val webtoonHints = listOf("webtoon", "manhwa", "manhua", "comic", "issue")
        return when {
            webtoonHints.any { text.contains(it) } -> ReadingDirection.LTR
            mangaHints.any { text.contains(it) } && pages.isNotEmpty() -> ReadingDirection.RTL
            else -> ReadingDirection.LTR
        }
    }

    private fun buildPagePairs(
        pages: List<ComicPageEntry>,
        mode: ReadingMode,
        direction: ReadingDirection,
        smartSpread: Boolean,
        threshold: Float,
        ratios: Map<Int, Float>,
        overrides: Set<Int>
    ): List<ReaderPagePair> {
        if (pages.isEmpty()) return emptyList()
        if (mode != ReadingMode.DOUBLE_PAGE_SPREAD) {
            return pages.indices.map { ReaderPagePair(it, null, (ratios[it] ?: 0.7f) >= threshold) }
        }

        val pairs = mutableListOf<ReaderPagePair>()
        var i = 0
        while (i < pages.size) {
            val ratioA = ratios[i] ?: 0.72f
            val isWideA = ratioA >= threshold
            val forcedSolo = i in overrides

            if (smartSpread && (isWideA || forcedSolo)) {
                pairs.add(ReaderPagePair(i, null, isSpread = isWideA))
                i += 1
            } else if (i + 1 < pages.size) {
                val ratioB = ratios[i + 1] ?: 0.72f
                val isWideB = ratioB >= threshold
                val bForcedSolo = (i + 1) in overrides
                if (smartSpread && (isWideB || bForcedSolo)) {
                    pairs.add(ReaderPagePair(i, null, isSpread = false))
                    i += 1
                } else {
                    if (direction == ReadingDirection.RTL) {
                        pairs.add(ReaderPagePair(primaryIndex = i + 1, secondaryIndex = i, isSpread = true))
                    } else {
                        pairs.add(ReaderPagePair(primaryIndex = i, secondaryIndex = i + 1, isSpread = true))
                    }
                    i += 2
                }
            } else {
                pairs.add(ReaderPagePair(i, null, isSpread = false))
                i += 1
            }
        }
        return pairs
    }

    companion object {
        fun factory(container: AppContainer, chapterId: Long): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ReaderViewModel(container, chapterId) as T
            }
    }
}
