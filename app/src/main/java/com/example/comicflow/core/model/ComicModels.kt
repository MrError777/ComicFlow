package com.example.comicflow.core.model

import androidx.compose.ui.graphics.Color

enum class ArchiveFormat(
    val label: String,
    val extension: String,
    val supportsRandomAccess: Boolean,
    val isSupportedForRead: Boolean,
    val isSupportedForWrite: Boolean
) {
    CBZ("CBZ (Comic ZIP)", "cbz", true, true, true),
    ZIP("ZIP Archive", "zip", true, true, true),
    CBR("CBR (Comic RAR)", "cbr", false, true, false),
    RAR4("RAR v4 Archive", "rar", false, true, false),
    RAR5("RAR v5 Archive", "rar", false, false, false),
    SEVEN_Z("7-Zip Archive", "7z", true, true, false),
    TAR("TAR Archive", "tar", false, true, true),
    TAR_GZ("TAR.GZ Archive", "tar.gz", false, true, true),
    FOLDER("Image Folder", "", true, true, false),
    SINGLE_IMAGE("Single Image", "", true, true, false),
    UNKNOWN("Unsupported File", "", false, false, false)
}

enum class ImageFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val supportsTransparency: Boolean,
    val supportsLossless: Boolean,
    val supportsAnimation: Boolean
) {
    JPEG("JPEG", "jpg", "image/jpeg", false, false, false),
    PNG("PNG", "png", "image/png", true, true, false),
    WEBP("WebP", "webp", "image/webp", true, true, true),
    AVIF("AVIF", "avif", "image/avif", true, true, false),
    HEIC("HEIC / HEIF", "heic", "image/heic", true, false, false),
    JXL("JPEG XL", "jxl", "image/jxl", true, true, false),
    GIF("GIF", "gif", "image/gif", true, true, true),
    BMP("BMP", "bmp", "image/bmp", false, true, false),
    TIFF("TIFF", "tiff", "image/tiff", true, true, false),
    TGA("TGA", "tga", "image/x-tga", true, true, false),
    UNKNOWN("Unknown", "", "application/octet-stream", false, false, false)
}

enum class ReadingMode(val label: String, val description: String) {
    HORIZONTAL_PAGED("Horizontal Paged", "Swipe or tap page by page"),
    VERTICAL_SCROLL("Vertical Scroll", "Continuous vertical pages with gaps"),
    WEBTOON("Webtoon Continuous", "Seamless zero-gap vertical strip"),
    DOUBLE_PAGE_SPREAD("Two-Page Spread", "Side-by-side spreads with smart detection")
}

enum class ReadingDirection(val label: String, val shortLabel: String) {
    AUTO("Auto Detect", "Auto"),
    LTR("Left to Right (Comics)", "LTR"),
    RTL("Right to Left (Manga)", "RTL")
}

enum class ScaleMode(val label: String) {
    FIT_SCREEN("Fit Screen"),
    FIT_WIDTH("Fit Width"),
    FIT_HEIGHT("Fit Height"),
    ORIGINAL("Original Size")
}

enum class ReaderBackground(val label: String, val colorValue: Long) {
    PURE_BLACK("Pure Black", 0xFF000000),
    DARK_SLATE("Dark Slate", 0xFF121417),
    PAPER_WHITE("Paper White", 0xFFF8F9FA),
    WARM_SEPIA("Warm Sepia", 0xFFF3EBD8)
}

enum class PageTransitionStyle(val label: String) {
    SLIDE("Smooth Slide"),
    FADE("Crossfade"),
    INSTANT("Instant Cut")
}

enum class TapAction(val label: String) {
    PREV_PAGE("Previous Page"),
    NEXT_PAGE("Next Page"),
    TOGGLE_CONTROLS("Toggle HUD"),
    NONE("Disabled")
}

data class DisplayFilterConfig(
    val presetId: String = "normal",
    val presetName: String = "Normal",
    val brightness: Float = 0f,           // -0.5f .. +0.5f
    val exposure: Float = 0f,             // -1.0f .. +1.0f EV
    val lightness: Float = 0f,            // -0.4f .. +0.4f
    val gamma: Float = 1.0f,              // 0.5f .. 2.2f
    val contrast: Float = 1.0f,           // 0.5f .. 1.8f
    val saturation: Float = 1.0f,         // 0.0f .. 1.6f
    val warmth: Float = 0f,               // -1.0f (cool) .. +1.0f (warm)
    val whitePointIntensity: Float = 1.0f,// 0.45f .. 1.0f
    val blackOverlayOpacity: Float = 0f,  // 0.0f .. 0.75f
    val smartWhiteDimmingEnabled: Boolean = false,
    val smartWhiteThreshold: Float = 0.80f, // 0.60f .. 0.96f luminance threshold
    val smartWhiteIntensity: Float = 0.45f, // 0.0f .. 0.85f attenuation strength
    val tintColorHex: Long = 0x00000000L,   // Optional custom tint ARGB
    val tintOpacity: Float = 0f             // 0.0f .. 0.5f
) {
    val isIdentity: Boolean
        get() = brightness == 0f &&
            exposure == 0f &&
            lightness == 0f &&
            gamma == 1.0f &&
            contrast == 1.0f &&
            saturation == 1.0f &&
            warmth == 0f &&
            whitePointIntensity == 1.0f &&
            blackOverlayOpacity == 0f &&
            !smartWhiteDimmingEnabled &&
            tintOpacity == 0f
}

object BuiltInDisplayPresets {
    val ORIGINAL = DisplayFilterConfig(
        presetId = "original",
        presetName = "Original"
    )
    val NORMAL = DisplayFilterConfig(
        presetId = "normal",
        presetName = "Normal",
        contrast = 1.02f
    )
    val COMFORTABLE = DisplayFilterConfig(
        presetId = "comfortable",
        presetName = "Comfortable",
        warmth = 0.18f,
        whitePointIntensity = 0.92f,
        smartWhiteDimmingEnabled = true,
        smartWhiteThreshold = 0.84f,
        smartWhiteIntensity = 0.25f
    )
    val DIM = DisplayFilterConfig(
        presetId = "dim",
        presetName = "Dim",
        brightness = -0.06f,
        whitePointIntensity = 0.82f,
        blackOverlayOpacity = 0.18f,
        smartWhiteDimmingEnabled = true,
        smartWhiteThreshold = 0.80f,
        smartWhiteIntensity = 0.42f
    )
    val NIGHT_READING = DisplayFilterConfig(
        presetId = "night_reading",
        presetName = "Night Reading",
        brightness = -0.10f,
        gamma = 1.12f,
        contrast = 1.06f,
        whitePointIntensity = 0.72f,
        blackOverlayOpacity = 0.30f,
        smartWhiteDimmingEnabled = true,
        smartWhiteThreshold = 0.76f,
        smartWhiteIntensity = 0.58f
    )
    val WARM_NIGHT = DisplayFilterConfig(
        presetId = "warm_night",
        presetName = "Warm Night",
        brightness = -0.08f,
        gamma = 1.10f,
        warmth = 0.52f,
        whitePointIntensity = 0.75f,
        blackOverlayOpacity = 0.24f,
        smartWhiteDimmingEnabled = true,
        smartWhiteThreshold = 0.78f,
        smartWhiteIntensity = 0.50f,
        tintColorHex = 0xFFFFB74DL,
        tintOpacity = 0.08f
    )

    val all: List<DisplayFilterConfig> = listOf(
        ORIGINAL, NORMAL, COMFORTABLE, DIM, NIGHT_READING, WARM_NIGHT
    )
}

enum class TintOption(val label: String, val argb: Long) {
    NONE("None", 0x00000000L),
    WARM_SEPIA("Warm Sepia", 0xFFD7A86EL),
    SOFT_AMBER("Soft Amber", 0xFFFFB74DL),
    DARK_GREY("Dark Grey", 0xFF37474FL),
    TEAL_MIST("Teal Tint", 0xFF4DB6ACL)
}

enum class UpscaleMethod(
    val label: String,
    val isAiStyle: Boolean,
    val description: String
) {
    NEAREST_NEIGHBOUR("Nearest Neighbour", false, "Crisp pixel-exact scaling without smoothing"),
    BILINEAR("Bilinear", false, "Fast linear interpolation for quick resizing"),
    BICUBIC("Bicubic (Catmull-Rom)", false, "Smooth 16-tap cubic interpolation"),
    LANCZOS3("Lanczos-3", false, "High-sharpness windowed sinc resampling"),
    MANGA_SR("Edge-Directed Manga SR", true, "On-device directional line-art & speech-bubble super-resolution (CPU/tiled)")
}

data class EnhancementOptions(
    val upscaleMethod: UpscaleMethod = UpscaleMethod.LANCZOS3,
    val scaleFactor: Float = 2f,          // 1f, 2f, 4f, or custom
    val customWidth: Int? = null,
    val customHeight: Int? = null,
    val preserveAspectRatio: Boolean = true,
    val lineArtEnhancement: Float = 0f,   // 0f..1f
    val noiseReduction: Float = 0f,       // 0f..1f
    val deblocking: Float = 0f,           // 0f..1f
    val sharpening: Float = 0f,           // 0f..1f
    val preserveTextContrast: Boolean = true
)

data class ImageConversionConfig(
    val targetFormat: ImageFormat = ImageFormat.WEBP,
    val quality: Int = 85,                // 10..100
    val lossless: Boolean = false,
    val preserveOriginalResolution: Boolean = true,
    val targetWidth: Int? = null,
    val targetHeight: Int? = null,
    val preserveAspectRatio: Boolean = true,
    val preserveTransparency: Boolean = true,
    val preserveMetadata: Boolean = false
)

enum class LibrarySortOrder(val label: String) {
    RECENTLY_OPENED("Recently Opened"),
    RECENTLY_ADDED("Recently Added"),
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    PROGRESS("Reading Progress")
}

enum class LibraryFilter(val label: String) {
    ALL("All"),
    CONTINUE_READING("In Progress"),
    UNREAD("Unread"),
    COMPLETED("Completed"),
    FAVOURITES("Favourites")
}

enum class LibraryLayoutMode(val label: String) {
    GRID("Grid"),
    LIST("List")
}

data class ComicPageEntry(
    val index: Int,
    val entryPath: String,
    val fileName: String,
    val sizeBytes: Long,
    val format: ImageFormat,
    val isAnimated: Boolean = false
)

data class DetectedChapterNode(
    val id: String,
    val proposedTitle: String,
    val proposedVolume: String,
    val chapterNumber: Double?,
    val isSpecial: Boolean,
    val sourcePath: String,
    val isNestedArchive: Boolean,
    val nestedArchiveFormat: ArchiveFormat?,
    val imageCount: Int,
    val totalBytes: Long,
    val sampleEntryNames: List<String>,
    val included: Boolean = true
)

data class BundleAnalysisProposal(
    val archiveUri: String,
    val archiveDisplayName: String,
    val proposedSeriesTitle: String,
    val detectedFormat: ArchiveFormat,
    val chapters: List<DetectedChapterNode>,
    val unclassifiedFiles: List<String>,
    val totalPages: Int,
    val totalCompressedSizeBytes: Long
)

data class ProcessingJobState(
    val id: String,
    val title: String,
    val currentStep: Int,
    val totalSteps: Int,
    val statusMessage: String,
    val isRunning: Boolean,
    val isCancelled: Boolean = false,
    val errorMessage: String? = null,
    val outputUri: String? = null,
    val outputSizeBytes: Long? = null,
    val sourceSizeBytes: Long? = null
) {
    val progress: Float
        get() = if (totalSteps <= 0) 0f else (currentStep.toFloat() / totalSteps).coerceIn(0f, 1f)
}

data class CodecCapabilityItem(
    val formatName: String,
    val canDecode: Boolean,
    val canEncode: Boolean,
    val notes: String
)

data class ReaderPagePair(
    val primaryIndex: Int,
    val secondaryIndex: Int? = null,
    val isSpread: Boolean = false
)
