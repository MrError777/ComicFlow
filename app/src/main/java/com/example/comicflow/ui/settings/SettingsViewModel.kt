package com.example.comicflow.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.comicflow.AppContainer
import com.example.comicflow.core.format.CodecCapabilities
import com.example.comicflow.core.model.CodecCapabilityItem
import com.example.comicflow.core.model.DisplayFilterConfig
import com.example.comicflow.core.model.ImageFormat
import com.example.comicflow.core.model.LibraryLayoutMode
import com.example.comicflow.core.model.LibrarySortOrder
import com.example.comicflow.core.model.PageTransitionStyle
import com.example.comicflow.core.model.ReaderBackground
import com.example.comicflow.core.model.ReadingDirection
import com.example.comicflow.core.model.ReadingMode
import com.example.comicflow.core.model.ScaleMode
import com.example.comicflow.core.model.TapAction
import com.example.comicflow.core.model.UpscaleMethod
import com.example.comicflow.data.local.WatchedFolderEntity
import com.example.comicflow.data.preferences.AppThemeMode
import com.example.comicflow.data.preferences.ReaderUserPreferences
import com.example.comicflow.data.repository.HealthReport
import com.example.comicflow.data.storage.StorageStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: ReaderUserPreferences = ReaderUserPreferences(),
    val storageStats: StorageStats = StorageStats(0L, 0L, 0L, 0L),
    val watchedFolders: List<WatchedFolderEntity> = emptyList(),
    val codecReport: List<CodecCapabilityItem> = CodecCapabilities.getFullReport(),
    val healthReport: HealthReport? = null,
    val statusMessage: String? = null
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val prefsRepo = container.preferencesRepository
    private val storageStats = MutableStateFlow(StorageStats(0L, 0L, 0L, 0L))
    private val healthReport = MutableStateFlow<HealthReport?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsRepo.preferencesFlow,
        storageStats,
        container.libraryRepository.watchedFolders,
        healthReport,
        statusMessage
    ) { prefs, stats, folders, health, msg ->
        SettingsUiState(
            preferences = prefs,
            storageStats = stats,
            watchedFolders = folders,
            codecReport = CodecCapabilities.getFullReport(),
            healthReport = health,
            statusMessage = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    init {
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            storageStats.value = container.storageManager.getStorageStats()
        }
    }

    fun clearTempCaches() {
        viewModelScope.launch {
            container.storageManager.clearCachesAndExports()
            container.imageDecoder.clearMemoryCache()
            refreshStorageStats()
            statusMessage.value = "Temporary archive & decoded image caches cleared"
        }
    }

    fun runHealthCheck() {
        viewModelScope.launch {
            val report = container.libraryRepository.runLibraryHealthCheck()
            healthReport.value = report
            statusMessage.value = "Health check: ${report.brokenChapters.size} broken, ${report.missingChapters.size} missing, ${report.duplicateUris.size} duplicate"
        }
    }

    fun removeWatchedFolder(folder: WatchedFolderEntity) {
        viewModelScope.launch { container.libraryRepository.removeWatchedFolder(folder) }
    }

    fun clearStatus() { statusMessage.value = null }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { prefsRepo.updateAppSettings(themeMode = mode) }
    }

    fun updateReading(
        readingMode: ReadingMode? = null,
        readingDirection: ReadingDirection? = null,
        scaleMode: ScaleMode? = null,
        pageTransition: PageTransitionStyle? = null,
        smartSpread: Boolean? = null,
        autoCrop: Boolean? = null,
        pageMarginDp: Int? = null,
        readerBackground: ReaderBackground? = null,
        volumeKeyNav: Boolean? = null,
        leftTapAction: TapAction? = null,
        rightTapAction: TapAction? = null,
        keepScreenOn: Boolean? = null
    ) {
        viewModelScope.launch {
            prefsRepo.updateReadingPreferences(
                readingMode = readingMode,
                readingDirection = readingDirection,
                scaleMode = scaleMode,
                pageTransition = pageTransition,
                smartSpread = smartSpread,
                autoCrop = autoCrop,
                pageMarginDp = pageMarginDp,
                readerBackground = readerBackground,
                volumeKeyNav = volumeKeyNav,
                leftTapAction = leftTapAction,
                rightTapAction = rightTapAction,
                keepScreenOn = keepScreenOn
            )
        }
    }

    fun updateDisplayFilter(config: DisplayFilterConfig) {
        viewModelScope.launch { prefsRepo.updateDisplayFilter(config) }
    }

    fun updateProcessingAndLibrary(
        outputFormat: ImageFormat? = null,
        imageQuality: Int? = null,
        upscaleMethod: UpscaleMethod? = null,
        preserveOriginals: Boolean? = null,
        copyToLibrary: Boolean? = null,
        libraryLayout: LibraryLayoutMode? = null,
        librarySort: LibrarySortOrder? = null,
        cacheSizeMb: Int? = null,
        preloadPages: Int? = null,
        maxConcurrent: Int? = null,
        useGpuShader: Boolean? = null
    ) {
        viewModelScope.launch {
            cacheSizeMb?.let { container.imageDecoder.updateCacheBudgetMb(it) }
            prefsRepo.updateAppSettings(
                outputFormat = outputFormat,
                imageQuality = imageQuality,
                upscaleMethod = upscaleMethod,
                preserveOriginals = preserveOriginals,
                copyToLibrary = copyToLibrary,
                libraryLayout = libraryLayout,
                librarySort = librarySort,
                cacheSizeMb = cacheSizeMb,
                preloadPages = preloadPages,
                maxConcurrent = maxConcurrent,
                useGpuShader = useGpuShader
            )
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(container) as T
        }
    }
}
