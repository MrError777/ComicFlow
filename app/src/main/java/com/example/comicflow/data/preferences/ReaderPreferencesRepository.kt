package com.example.comicflow.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.comicFlowDataStore: DataStore<Preferences> by preferencesDataStore(name = "comicflow_prefs")

enum class AppThemeMode(val label: String) {
    SYSTEM("Follow System"),
    LIGHT("Light"),
    DARK("Dark")
}

data class ReaderUserPreferences(
    // Theme & UI
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    // Reading
    val defaultReadingMode: ReadingMode = ReadingMode.HORIZONTAL_PAGED,
    val defaultReadingDirection: ReadingDirection = ReadingDirection.AUTO,
    val defaultScaleMode: ScaleMode = ScaleMode.FIT_SCREEN,
    val pageTransitionStyle: PageTransitionStyle = PageTransitionStyle.SLIDE,
    val smartSpreadDetection: Boolean = true,
    val spreadAspectRatioThreshold: Float = 1.15f,
    val autoCropMargins: Boolean = false,
    val pageMarginDp: Int = 0,
    val readerBackground: ReaderBackground = ReaderBackground.PURE_BLACK,
    val volumeKeyNavigation: Boolean = true,
    val leftTapAction: TapAction = TapAction.PREV_PAGE,
    val rightTapAction: TapAction = TapAction.NEXT_PAGE,
    val keepScreenOn: Boolean = true,
    // Active Global Display Filter
    val displayFilter: DisplayFilterConfig = DisplayFilterConfig(),
    // Image Processing defaults
    val defaultOutputFormat: ImageFormat = ImageFormat.WEBP,
    val defaultImageQuality: Int = 85,
    val defaultUpscaleMethod: UpscaleMethod = UpscaleMethod.LANCZOS3,
    val preserveOriginalFiles: Boolean = true,
    val copyImportedToLibrary: Boolean = false,
    // Library
    val libraryLayoutMode: LibraryLayoutMode = LibraryLayoutMode.GRID,
    val librarySortOrder: LibrarySortOrder = LibrarySortOrder.RECENTLY_OPENED,
    // Performance
    val imageCacheSizeMb: Int = 64,
    val preloadPagesCount: Int = 2,
    val maxConcurrentTasks: Int = 2,
    val useGpuShader: Boolean = true
)

class ReaderPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READING_MODE = stringPreferencesKey("reading_mode")
        val READING_DIRECTION = stringPreferencesKey("reading_direction")
        val SCALE_MODE = stringPreferencesKey("scale_mode")
        val PAGE_TRANSITION = stringPreferencesKey("page_transition")
        val SMART_SPREAD = booleanPreferencesKey("smart_spread")
        val SPREAD_THRESHOLD = floatPreferencesKey("spread_threshold")
        val AUTO_CROP = booleanPreferencesKey("auto_crop")
        val PAGE_MARGIN_DP = intPreferencesKey("page_margin_dp")
        val READER_BG = stringPreferencesKey("reader_bg")
        val VOLUME_KEYS = booleanPreferencesKey("volume_keys")
        val LEFT_TAP = stringPreferencesKey("left_tap")
        val RIGHT_TAP = stringPreferencesKey("right_tap")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")

        val FILTER_PRESET_ID = stringPreferencesKey("filter_preset_id")
        val FILTER_PRESET_NAME = stringPreferencesKey("filter_preset_name")
        val FILTER_BRIGHTNESS = floatPreferencesKey("filter_brightness")
        val FILTER_EXPOSURE = floatPreferencesKey("filter_exposure")
        val FILTER_LIGHTNESS = floatPreferencesKey("filter_lightness")
        val FILTER_GAMMA = floatPreferencesKey("filter_gamma")
        val FILTER_CONTRAST = floatPreferencesKey("filter_contrast")
        val FILTER_SATURATION = floatPreferencesKey("filter_saturation")
        val FILTER_WARMTH = floatPreferencesKey("filter_warmth")
        val FILTER_WHITE_POINT = floatPreferencesKey("filter_white_point")
        val FILTER_BLACK_OVERLAY = floatPreferencesKey("filter_black_overlay")
        val FILTER_SMART_WHITE = booleanPreferencesKey("filter_smart_white")
        val FILTER_SMART_THRESHOLD = floatPreferencesKey("filter_smart_threshold")
        val FILTER_SMART_INTENSITY = floatPreferencesKey("filter_smart_intensity")
        val FILTER_TINT_COLOR = stringPreferencesKey("filter_tint_color")
        val FILTER_TINT_OPACITY = floatPreferencesKey("filter_tint_opacity")

        val OUTPUT_FORMAT = stringPreferencesKey("output_format")
        val IMAGE_QUALITY = intPreferencesKey("image_quality")
        val UPSCALE_METHOD = stringPreferencesKey("upscale_method")
        val PRESERVE_ORIGINALS = booleanPreferencesKey("preserve_originals")
        val COPY_TO_LIBRARY = booleanPreferencesKey("copy_to_library")

        val LIBRARY_LAYOUT = stringPreferencesKey("library_layout")
        val LIBRARY_SORT = stringPreferencesKey("library_sort")

        val CACHE_SIZE_MB = intPreferencesKey("cache_size_mb")
        val PRELOAD_PAGES = intPreferencesKey("preload_pages")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
        val USE_GPU_SHADER = booleanPreferencesKey("use_gpu_shader")
    }

    val preferencesFlow: Flow<ReaderUserPreferences> = context.comicFlowDataStore.data.map { p ->
        val filter = DisplayFilterConfig(
            presetId = p[Keys.FILTER_PRESET_ID] ?: "normal",
            presetName = p[Keys.FILTER_PRESET_NAME] ?: "Normal",
            brightness = p[Keys.FILTER_BRIGHTNESS] ?: 0f,
            exposure = p[Keys.FILTER_EXPOSURE] ?: 0f,
            lightness = p[Keys.FILTER_LIGHTNESS] ?: 0f,
            gamma = p[Keys.FILTER_GAMMA] ?: 1.0f,
            contrast = p[Keys.FILTER_CONTRAST] ?: 1.0f,
            saturation = p[Keys.FILTER_SATURATION] ?: 1.0f,
            warmth = p[Keys.FILTER_WARMTH] ?: 0f,
            whitePointIntensity = p[Keys.FILTER_WHITE_POINT] ?: 1.0f,
            blackOverlayOpacity = p[Keys.FILTER_BLACK_OVERLAY] ?: 0f,
            smartWhiteDimmingEnabled = p[Keys.FILTER_SMART_WHITE] ?: false,
            smartWhiteThreshold = p[Keys.FILTER_SMART_THRESHOLD] ?: 0.80f,
            smartWhiteIntensity = p[Keys.FILTER_SMART_INTENSITY] ?: 0.45f,
            tintColorHex = p[Keys.FILTER_TINT_COLOR]?.toLongOrNull() ?: 0L,
            tintOpacity = p[Keys.FILTER_TINT_OPACITY] ?: 0f
        )

        ReaderUserPreferences(
            themeMode = enumOrDefault(p[Keys.THEME_MODE], AppThemeMode.SYSTEM),
            defaultReadingMode = enumOrDefault(p[Keys.READING_MODE], ReadingMode.HORIZONTAL_PAGED),
            defaultReadingDirection = enumOrDefault(p[Keys.READING_DIRECTION], ReadingDirection.AUTO),
            defaultScaleMode = enumOrDefault(p[Keys.SCALE_MODE], ScaleMode.FIT_SCREEN),
            pageTransitionStyle = enumOrDefault(p[Keys.PAGE_TRANSITION], PageTransitionStyle.SLIDE),
            smartSpreadDetection = p[Keys.SMART_SPREAD] ?: true,
            spreadAspectRatioThreshold = p[Keys.SPREAD_THRESHOLD] ?: 1.15f,
            autoCropMargins = p[Keys.AUTO_CROP] ?: false,
            pageMarginDp = p[Keys.PAGE_MARGIN_DP] ?: 0,
            readerBackground = enumOrDefault(p[Keys.READER_BG], ReaderBackground.PURE_BLACK),
            volumeKeyNavigation = p[Keys.VOLUME_KEYS] ?: true,
            leftTapAction = enumOrDefault(p[Keys.LEFT_TAP], TapAction.PREV_PAGE),
            rightTapAction = enumOrDefault(p[Keys.RIGHT_TAP], TapAction.NEXT_PAGE),
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            displayFilter = filter,
            defaultOutputFormat = enumOrDefault(p[Keys.OUTPUT_FORMAT], ImageFormat.WEBP),
            defaultImageQuality = p[Keys.IMAGE_QUALITY] ?: 85,
            defaultUpscaleMethod = enumOrDefault(p[Keys.UPSCALE_METHOD], UpscaleMethod.LANCZOS3),
            preserveOriginalFiles = p[Keys.PRESERVE_ORIGINALS] ?: true,
            copyImportedToLibrary = p[Keys.COPY_TO_LIBRARY] ?: false,
            libraryLayoutMode = enumOrDefault(p[Keys.LIBRARY_LAYOUT], LibraryLayoutMode.GRID),
            librarySortOrder = enumOrDefault(p[Keys.LIBRARY_SORT], LibrarySortOrder.RECENTLY_OPENED),
            imageCacheSizeMb = p[Keys.CACHE_SIZE_MB] ?: 64,
            preloadPagesCount = p[Keys.PRELOAD_PAGES] ?: 2,
            maxConcurrentTasks = p[Keys.MAX_CONCURRENT] ?: 2,
            useGpuShader = p[Keys.USE_GPU_SHADER] ?: true
        )
    }

    suspend fun updateDisplayFilter(config: DisplayFilterConfig) {
        context.comicFlowDataStore.edit { p ->
            p[Keys.FILTER_PRESET_ID] = config.presetId
            p[Keys.FILTER_PRESET_NAME] = config.presetName
            p[Keys.FILTER_BRIGHTNESS] = config.brightness
            p[Keys.FILTER_EXPOSURE] = config.exposure
            p[Keys.FILTER_LIGHTNESS] = config.lightness
            p[Keys.FILTER_GAMMA] = config.gamma
            p[Keys.FILTER_CONTRAST] = config.contrast
            p[Keys.FILTER_SATURATION] = config.saturation
            p[Keys.FILTER_WARMTH] = config.warmth
            p[Keys.FILTER_WHITE_POINT] = config.whitePointIntensity
            p[Keys.FILTER_BLACK_OVERLAY] = config.blackOverlayOpacity
            p[Keys.FILTER_SMART_WHITE] = config.smartWhiteDimmingEnabled
            p[Keys.FILTER_SMART_THRESHOLD] = config.smartWhiteThreshold
            p[Keys.FILTER_SMART_INTENSITY] = config.smartWhiteIntensity
            p[Keys.FILTER_TINT_COLOR] = config.tintColorHex.toString()
            p[Keys.FILTER_TINT_OPACITY] = config.tintOpacity
        }
    }

    suspend fun updateReadingPreferences(
        readingMode: ReadingMode? = null,
        readingDirection: ReadingDirection? = null,
        scaleMode: ScaleMode? = null,
        pageTransition: PageTransitionStyle? = null,
        smartSpread: Boolean? = null,
        spreadThreshold: Float? = null,
        autoCrop: Boolean? = null,
        pageMarginDp: Int? = null,
        readerBackground: ReaderBackground? = null,
        volumeKeyNav: Boolean? = null,
        leftTapAction: TapAction? = null,
        rightTapAction: TapAction? = null,
        keepScreenOn: Boolean? = null
    ) {
        context.comicFlowDataStore.edit { p ->
            readingMode?.let { p[Keys.READING_MODE] = it.name }
            readingDirection?.let { p[Keys.READING_DIRECTION] = it.name }
            scaleMode?.let { p[Keys.SCALE_MODE] = it.name }
            pageTransition?.let { p[Keys.PAGE_TRANSITION] = it.name }
            smartSpread?.let { p[Keys.SMART_SPREAD] = it }
            spreadThreshold?.let { p[Keys.SPREAD_THRESHOLD] = it }
            autoCrop?.let { p[Keys.AUTO_CROP] = it }
            pageMarginDp?.let { p[Keys.PAGE_MARGIN_DP] = it }
            readerBackground?.let { p[Keys.READER_BG] = it.name }
            volumeKeyNav?.let { p[Keys.VOLUME_KEYS] = it }
            leftTapAction?.let { p[Keys.LEFT_TAP] = it.name }
            rightTapAction?.let { p[Keys.RIGHT_TAP] = it.name }
            keepScreenOn?.let { p[Keys.KEEP_SCREEN_ON] = it }
        }
    }

    suspend fun updateAppSettings(
        themeMode: AppThemeMode? = null,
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
        context.comicFlowDataStore.edit { p ->
            themeMode?.let { p[Keys.THEME_MODE] = it.name }
            outputFormat?.let { p[Keys.OUTPUT_FORMAT] = it.name }
            imageQuality?.let { p[Keys.IMAGE_QUALITY] = it }
            upscaleMethod?.let { p[Keys.UPSCALE_METHOD] = it.name }
            preserveOriginals?.let { p[Keys.PRESERVE_ORIGINALS] = it }
            copyToLibrary?.let { p[Keys.COPY_TO_LIBRARY] = it }
            libraryLayout?.let { p[Keys.LIBRARY_LAYOUT] = it.name }
            librarySort?.let { p[Keys.LIBRARY_SORT] = it.name }
            cacheSizeMb?.let { p[Keys.CACHE_SIZE_MB] = it }
            preloadPages?.let { p[Keys.PRELOAD_PAGES] = it }
            maxConcurrent?.let { p[Keys.MAX_CONCURRENT] = it }
            useGpuShader?.let { p[Keys.USE_GPU_SHADER] = it }
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return try {
            enumValueOf<T>(raw)
        } catch (_: Throwable) {
            default
        }
    }
}
