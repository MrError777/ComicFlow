# Advanced Android Comic & Manga Reader

## Product Requirements and Development Draft

**Project type:** Native Android application\
**Primary purpose:** Read, organise, enhance, upscale and convert
digital comics, manga, manhwa and image-based publications.\
**Development environment:** Gemini Hydrogen\
**Platform:** Android phones and tablets\
**Architecture principle:** Modular, offline-first, memory-aware and
extensible.

------------------------------------------------------------------------

## 1. Project Vision

Develop a complete Android comic-reading application, not merely an
image gallery or a basic CBZ viewer.

The application should combine three major systems:

1.  **Comic Reader** --- a high-performance reading engine for comic
    archives, image collections and nested chapter bundles.
2.  **Image Processing Studio** --- image upscaling, enhancement,
    conversion, resizing and compression.
3.  **Comic Library Manager** --- intelligent organisation of series,
    volumes, chapters, archives and individual images.

The app should prioritise reading comfort, image quality, archive
compatibility, stability and efficient resource usage. Core
functionality must work offline.

### Core development requirements

-   Build a native Android application using Kotlin.
-   Use a modern Android architecture and Material Design 3.
-   Support phones and tablets with responsive layouts.
-   Use reliable, actively maintained libraries for archive handling,
    image decoding and image processing.
-   Keep reading, organisation and image-processing functions available
    offline wherever practical.
-   Separate archive handling, decoding, rendering, image processing,
    conversion and library management into independent modules.
-   Do not silently remove or simplify requested features.
-   Verify dependency compatibility, maintenance status, licences and
    Android support before adopting libraries.

------------------------------------------------------------------------

## 2. Supported File Formats

Implement a modular format-handling system. Detect actual file content
where possible instead of trusting file extensions alone.

### 2.1 Comic and archive formats

Target support:

-   CBZ
-   CBR
-   ZIP
-   RAR
-   7Z
-   TAR
-   TAR.GZ

CBZ and CBR are comic archive conventions, while ZIP, RAR, 7Z and TAR
are general archive formats. Keep archive parsing separate from image
decoding.

Some archive formats may require additional libraries or licensing
review. Confirm technical feasibility and legal redistribution
requirements before bundling a dependency.

### 2.2 Image formats

**Modern formats:**

-   AVIF
-   HEIC / HEIF
-   WebP
-   JPEG XL (JXL)

**Traditional formats:**

-   JPEG / JPG
-   PNG
-   GIF
-   BMP
-   TIFF
-   TGA

Requirements:

-   Use Android platform decoders where suitable and specialised
    decoders for formats not supported consistently by the platform.
-   Check decoder availability at runtime.
-   Preserve aspect ratio, colour information and transparency where
    supported.
-   Handle animated formats separately from ordinary static-page
    rendering.
-   Report unsupported, malformed or corrupted images clearly instead of
    crashing.
-   Test real files from different encoders and devices.

Do not promise support for a format until decoding, rendering,
conversion and export have been tested.

------------------------------------------------------------------------

## 3. Comic Reading Engine

Build a dedicated reading interface optimised for comics, manga and
manhwa.

### 3.1 Reading modes

Implement:

1.  Horizontal page-by-page reading.
2.  Vertical continuous scrolling.
3.  Right-to-left reading for Japanese manga.
4.  Left-to-right reading for Western comics.
5.  Two-page spread mode.
6.  Single-page mode.
7.  Webtoon-style continuous vertical reading.
8.  Optional automatic reading-direction detection, with manual
    override.

### 3.2 Navigation

-   Tap the left or right side of the screen to change pages.
-   Swipe gestures for page navigation.
-   Configurable gesture actions.
-   Optional volume-button navigation.
-   Page number indicator.
-   Fast page-navigation slider.
-   Jump to a specific page.
-   Thumbnail-based page navigator.
-   Remember the last reading position for every chapter.
-   Restore the previous chapter and page when reopening the series.
-   Support bookmarks and reading progress.

### 3.3 Image presentation

Provide:

-   Fit to screen.
-   Fit to width.
-   Fit to height.
-   Original resolution.
-   Automatic aspect-ratio preservation.
-   Pinch-to-zoom.
-   Double-tap zoom.
-   Pan while zoomed.
-   Configurable page margins.
-   Background colour selection.
-   Optional automatic page cropping.
-   Correct handling of unusually tall webtoon pages.

Never stretch pages disproportionately. Keep image proportions intact
unless the user explicitly chooses a crop or other transformation.

### 3.4 Smart double-page detection

Add an optional smart spread feature:

-   Detect likely two-page spreads using image dimensions and
    user-configurable rules.
-   Display detected spreads together when appropriate.
-   Keep ordinary portrait pages in single-page mode.
-   Allow manual correction when detection is wrong.
-   Respect the selected reading direction.
-   Do not combine pages merely because they are adjacent.
-   Provide a setting to disable automatic spread detection.

------------------------------------------------------------------------

## 4. Advanced Eye Comfort and Display Controls

This is a core feature, not a cosmetic extra. Comic pages often contain
large, bright white panels that can be uncomfortable in a dark room.

All reading adjustments must be non-destructive. Do not modify the
source image merely because the user changes a display slider.

### 4.1 Image display controls

Provide independent adjustable controls for:

-   Brightness.
-   Exposure.
-   Lightness.
-   Gamma.
-   Contrast.
-   Saturation.
-   Warmth / colour temperature.
-   White-point intensity.
-   Black overlay opacity.

Use clearly labelled sliders, numeric values where useful, and immediate
preview.

### 4.2 Dark-room reading controls

**Page dimming:** Reduce comic-page luminance independently of Android
system brightness.

**White-point reduction:** Reduce the intensity of near-white areas
while avoiding excessive darkening of the rest of the image.

**Warm reading filter:** Apply an adjustable warm tint to reduce the
harsh appearance of white backgrounds.

**Dimming overlay:** Apply an adjustable translucent black overlay over
the rendered page.

**Custom colour filters:** Offer warm sepia, soft amber, dark grey and
user-selected colour tints.

### 4.3 Smart white-panel dimming

Implement an advanced optional filter that identifies near-white or very
bright regions and reduces their intensity more strongly than darker
artwork.

Requirements:

-   Use a configurable threshold and intensity.
-   Preserve line art, speech-bubble text and coloured illustrations as
    much as possible.
-   Avoid halos, patchy transitions and visible banding.
-   Provide a before/after preview.
-   Allow users to disable it instantly.
-   Include performance testing on mid-range devices.

This feature should be treated as an image-rendering filter, not a
permanent image edit. Explain that automatic detection may not work
perfectly on every artwork style.

### 4.4 Display presets

Include:

-   Original
-   Normal
-   Comfortable
-   Dim
-   Night Reading
-   Warm Night
-   Custom

Allow users to save their own presets and optionally assign display
preferences per series.

### 4.5 Technical requirements

-   Apply filters through an efficient rendering pipeline, using GPU
    processing where appropriate.
-   Avoid repeatedly decoding or saving images just to change display
    settings.
-   Preserve colour quality and avoid unnecessary colour banding.
-   Ensure filters work consistently across reading modes.
-   Keep display controls responsive while scrolling and changing pages.

------------------------------------------------------------------------

## 5. Image Processing Studio

Create a separate tools area for image enhancement and batch processing.

### 5.1 Upscaling

Support:

-   2x upscaling.
-   4x upscaling.
-   Custom output dimensions.
-   Aspect-ratio preservation.

Offer these methods where technically supported:

1.  Nearest Neighbour.
2.  Bilinear.
3.  Bicubic.
4.  Lanczos.
5.  AI Super Resolution.

Clearly distinguish traditional interpolation from AI-based
super-resolution. Do not describe conventional resizing as AI
enhancement.

### 5.2 AI image enhancement

Provide optional enhancement features:

-   Anime and manga upscaling.
-   Line-art enhancement.
-   Noise reduction.
-   Deblocking.
-   JPEG artefact removal.
-   Sharpening.
-   Text and speech-bubble preservation.

AI enhancement should use an offline-capable model where practical.
Investigate model size, licence, RAM requirements, device compatibility
and inference performance before selecting a model.

Requirements:

-   AI enhancement must be optional.
-   Use GPU or NN acceleration where supported and beneficial.
-   Provide CPU fallback where feasible.
-   Allow users to compare original and processed images.
-   Preserve original files by default.
-   Process large images incrementally.
-   Show progress and allow cancellation.
-   Report when a device does not have enough resources for a selected
    operation.

### 5.3 Processing interface

Display:

-   Original resolution.
-   Output resolution.
-   Selected method.
-   Estimated output size where it can be calculated.
-   Before/after preview.
-   Processing progress.
-   Cancel action.
-   Save as a new image.
-   Batch processing queue.

------------------------------------------------------------------------

## 6. Image Format Conversion and Compression

Build a dedicated conversion engine.

### 6.1 Conversion targets

Support conversion between compatible formats, including:

-   AVIF to JPEG, PNG or WebP.
-   JPEG to AVIF, WebP or PNG.
-   PNG to WebP, AVIF or JPEG.
-   WebP to AVIF, JPEG or PNG.
-   HEIC to JPEG, PNG or WebP.
-   JXL to supported output formats.
-   Other supported image formats to compatible targets.

Only show conversion targets that the installed encoders can actually
produce.

### 6.2 Conversion settings

Allow users to configure:

-   Output format.
-   Image quality.
-   Compression level.
-   Lossless or lossy compression where supported.
-   Preserve original resolution.
-   Resize dimensions.
-   Preserve aspect ratio.
-   Preserve transparency when the target supports it.
-   Preserve or strip metadata.
-   Output folder.
-   Batch conversion.

Warn users when converting to a format that cannot preserve transparency
or other source properties.

### 6.3 Archive conversion

Allow users to convert entire comic archives, for example:

-   CBR to CBZ.
-   ZIP image collection to CBZ.
-   CBZ with JPEG pages to CBZ with AVIF pages.
-   CBZ with PNG pages to CBZ with WebP pages.

Preserve:

-   Page order.
-   Relevant directory structure.
-   Comic metadata where possible.
-   Reading progression.
-   File integrity.

Allow archive recompression and output-size comparison. Never overwrite
the original archive by default.

### 6.4 Compression

Provide configurable image and archive compression. Show output size and
estimated size reduction only when a reliable estimate is available.
Make clear when compression is lossy.

------------------------------------------------------------------------

## 7. Comic Library and Organisation

Build a proper library rather than presenting every imported file as an
unorganised list.

### 7.1 Library hierarchy

Support:

**Series → Volumes → Chapters → Pages**

Example:

``` text
My Library
├── Solo Leveling
│   ├── Volume 01
│   │   ├── Chapter 001
│   │   ├── Chapter 002
│   │   └── Chapter 003
│   └── Volume 02
│       ├── Chapter 004
│       └── Chapter 005
└── Another Series
    └── Volume 01
        └── Chapter 001
```

### 7.2 Organisation actions

Allow users to:

-   Create and rename series.
-   Create and rename volumes.
-   Create and rename chapters.
-   Reorder chapters manually.
-   Move chapters between volumes or series.
-   Merge chapters.
-   Split chapters.
-   Add or replace cover images.
-   Edit series and chapter metadata.
-   Remove items from the library without deleting their source files.
-   Delete original files only after explicit confirmation.

### 7.3 Library features

Implement:

-   Grid and list layouts.
-   Recently opened.
-   Continue reading.
-   Recently added.
-   Completed comics.
-   Unread chapters.
-   Reading progress.
-   Bookmarks.
-   Favourites.
-   Search.
-   Filters.
-   Custom collections.
-   Configurable sorting.

Keep reading progress independently for every chapter.

------------------------------------------------------------------------

## 8. ZIP Bundled Chapter Management

This is a major feature. Users may receive many comic chapters bundled
into a single ZIP archive. The application should recognise and organise
those chapters without requiring users to extract each one manually.

### 8.1 Example bundle

``` text
Comic_Collection.zip
└── Comic_Collection/
    ├── Chapter 001/
    │   ├── 001.jpg
    │   ├── 002.jpg
    │   └── 003.jpg
    ├── Chapter 002/
    │   ├── 001.jpg
    │   └── 002.jpg
    ├── Chapter 003/
    │   ├── 001.avif
    │   └── 002.avif
    ├── Chapter 004.cbz
    └── Chapter 005.cbr
```

### 8.2 Archive analysis

When a bundled ZIP is imported:

1.  Analyse its directory structure.
2.  Identify likely chapter folders.
3.  Identify image sequences.
4.  Detect nested CBZ, CBR and other supported archives.
5.  Detect likely volume folders.
6.  Identify chapter numbers from folder and file names.
7.  Sort chapters using natural numeric ordering.
8.  Generate a preview of the detected organisation.
9.  Allow users to correct the proposed structure.
10. Import the content into the library without unnecessary duplication
    or permanent extraction.

### 8.3 Nested archive support

Allow users to browse and read supported archives inside another
archive.

Use random-access archive reading, temporary extraction or another
appropriate strategy depending on the archive format and library
capabilities.

Do not automatically extract every nested archive permanently.

### 8.4 Chapter recognition

Handle names such as:

-   Chapter 1
-   Chapter 01
-   Chapter 001
-   Ch. 001
-   Chapter 001.5
-   Special Chapter
-   Prologue
-   Epilogue
-   Volume 01 Chapter 005

Requirements:

-   Use natural numeric sorting, not simple alphabetical sorting.
-   Keep special chapters distinguishable.
-   Avoid confusing chapter 10 with chapter 1.
-   Allow manual ordering when automatic recognition fails.
-   Do not silently discard files that cannot be classified.

------------------------------------------------------------------------

## 9. Import, Storage and File Management

Integrate Android's Storage Access Framework.

Allow users to:

-   Import individual archives.
-   Import multiple archives.
-   Import folders.
-   Import individual images.
-   Import ZIP collections.
-   Browse supported files.
-   Add folders to the library.
-   Re-scan imported directories for new chapters.
-   Export processed images and archives.
-   Share files with other applications.

Where possible, use document URI access instead of copying entire files
into application storage.

Offer an option to copy imported files into app-managed storage for
users who want a self-contained library.

### File management

Implement:

-   Storage usage information.
-   Archive size information.
-   Extracted cache management.
-   Temporary-file cleanup.
-   Duplicate detection.
-   Broken archive detection.
-   Missing chapter detection.
-   Batch deletion.
-   Export and sharing.

Clearly distinguish removing an item from the library, deleting a cached
copy and deleting the original file.

------------------------------------------------------------------------

## 10. User Interface and Visual Design

Create a modern, minimalistic Android interface.

### Design direction

-   Material Design 3 foundation.
-   Clean dark and light themes.
-   Mostly neutral colours.
-   Subtle teal accent colour.
-   Minimal visual clutter.
-   Consistent spacing and typography.
-   Smooth but lightweight animations.
-   Responsive phone and tablet layouts.

Avoid excessive gradients, unnecessary neon effects and oversized
decorative elements.

### 10.1 Main navigation

Use a simple bottom navigation structure:

1.  Home
2.  Library
3.  Tools
4.  Settings

### 10.2 Home

Display:

-   Continue Reading.
-   Recently Opened.
-   Recently Added.
-   Reading Progress.
-   Favourite Series.

### 10.3 Library

Each entry should show:

-   Cover.
-   Series name.
-   Volume or chapter count.
-   Reading progress.
-   Unread indicator.

Provide configurable grid/list layouts, sorting and filters.

### 10.4 Reader

Keep the reading interface clean. Controls should appear when the user
taps the screen and automatically hide when reading.

Provide quick access to:

-   Page navigation.
-   Reading direction.
-   Display adjustments.
-   Reading mode.
-   Bookmarks.
-   Reader settings.

### 10.5 Tools

Separate tools into clear categories.

**Image Processing** - Upscaling. - Enhancement. - Image conversion. -
Compression.

**Archive Tools** - CBR to CBZ. - Archive conversion. - Archive
compression. - Extract images. - Merge archives. - Split archives.

**Batch Processing** - Batch conversion. - Batch upscaling. - Batch
compression.

------------------------------------------------------------------------

## 11. Settings and Customisation

Use clearly organised settings categories with descriptive labels and
sensible defaults.

### Reading

-   Default reading mode.
-   Reading direction.
-   Page transition.
-   Double-page spread.
-   Smart spread detection.
-   Auto-cropping.
-   Page margins.
-   Gesture configuration.
-   Volume-button navigation.

### Display

-   Brightness.
-   Exposure.
-   Lightness.
-   Gamma.
-   Contrast.
-   Warmth.
-   White-point reduction.
-   Smart white-panel dimming.
-   Dimming overlay.
-   Display presets.

### Image Processing

-   Default output format.
-   Default image quality.
-   Default upscaling method.
-   AI enhancement settings.
-   Output directory.
-   Preserve original files.

### Library

-   Default layout.
-   Sorting preferences.
-   Chapter detection.
-   Automatic organisation.
-   Reading progress.
-   Cover management.

### Performance

-   Image cache size.
-   Preloading settings.
-   Maximum concurrent processing tasks.
-   CPU/GPU processing preferences.
-   Temporary storage management.

------------------------------------------------------------------------

## 12. Architecture and Technical Recommendations

Keep the application modular so that each subsystem can be developed,
tested and updated independently.

Suggested modules:

1.  **Reader Engine** --- page presentation, navigation, reading modes
    and progress.
2.  **Archive Handler** --- CBZ, CBR, ZIP and other archive formats.
3.  **Image Decoder** --- image format detection and decoding.
4.  **Image Rendering** --- scaling, filters, zoom and display pipeline.
5.  **Image Processing Engine** --- resizing, enhancement and upscaling.
6.  **Format Conversion Engine** --- image and archive conversion.
7.  **Library Manager** --- series, volumes, chapters and collections.
8.  **Metadata Manager** --- titles, ordering and cover information.
9.  **Storage Manager** --- file access, cache and temporary data.
10. **UI and Settings** --- screens, navigation and preferences.

### Recommended Android technologies

Choose libraries based on current maintenance, licence, Android
compatibility and measured performance.

Potential foundations:

-   Kotlin for application logic.
-   Jetpack Compose and Material 3 for UI, if appropriate for the
    project.
-   Room for structured library data.
-   DataStore for preferences.
-   Android Storage Access Framework for user-selected files.
-   WorkManager for deferrable or persistent background jobs.
-   Coroutines for asynchronous work.
-   A bounded memory and disk cache for decoded images.
-   Platform image decoders where suitable, with specialised decoders
    for missing formats.
-   Native or GPU-assisted processing only where it provides a
    measurable benefit.

Do not add dependencies indiscriminately. Verify their licences,
supported formats, security history, maintenance status and
compatibility with the target Android versions.

### Archive access strategy

Prefer random-access reading for formats and libraries that support it.
Use temporary extraction when random access is unavailable or
unsuitable. Avoid loading complete archives or all decoded pages into
RAM.

### Image rendering strategy

Separate source decoding from display transformations. Keep the original
decoded source or a reusable representation where practical, then apply
display filters without repeatedly writing processed images to disk.

### Image processing strategy

Use incremental processing and bounded concurrency. Process one or a
small number of images at a time according to available memory. Release
intermediate buffers promptly.

------------------------------------------------------------------------

## 13. Performance, Stability and Security

The application must work reliably on mid-range Android devices with
limited RAM and storage.

### Performance requirements

Implement:

-   Lazy loading.
-   Efficient image decoding.
-   Memory-aware bitmap caching.
-   Background processing.
-   Cancellation support.
-   Processing queues.
-   Archive streaming or random access where supported.
-   Temporary-file cleanup.
-   Appropriate thread management.
-   GPU acceleration where beneficial.
-   Recovery from interrupted processing.

Avoid:

-   Loading entire archives into RAM.
-   Decoding every comic page at once.
-   Creating unnecessary bitmap copies.
-   Keeping processed images in memory indefinitely.
-   Blocking the main UI thread.
-   Permanently extracting every imported archive without user consent.
-   Running multiple heavy AI jobs simultaneously by default.

### Security and malformed-file handling

Treat imported archives and images as untrusted input.

Protect against:

-   Archive path traversal.
-   Decompression bombs.
-   Excessively large image dimensions.
-   Malformed headers and metadata.
-   Corrupted archive entries.
-   Unexpected file types.
-   Resource exhaustion.

Use safe extraction paths, validate entry names and impose configurable
resource limits. Fail gracefully when a file exceeds safe processing
limits.

------------------------------------------------------------------------

## 14. Testing and Quality Assurance

Perform extensive testing before release. Do not consider a feature
complete merely because its screen or button exists.

### 14.1 Format testing

Test:

-   CBZ.
-   CBR.
-   ZIP.
-   RAR.
-   7Z.
-   TAR and TAR.GZ.
-   JPEG.
-   PNG.
-   WebP.
-   AVIF.
-   HEIC.
-   JXL.
-   TIFF.
-   BMP.
-   GIF.
-   TGA.

Test files with:

-   Different resolutions.
-   Different colour spaces.
-   Transparency.
-   Large dimensions.
-   Animated content.
-   Corrupted image data.
-   Incorrect file extensions.
-   Unicode filenames.

### 14.2 Reader testing

Test:

-   Horizontal reading.
-   Vertical reading.
-   RTL reading.
-   LTR reading.
-   Double-page mode.
-   Smart spread detection.
-   Zoom and pan.
-   Page navigation.
-   Reading progress restoration.
-   Display filters.
-   Large archives.
-   Long webtoon pages.

### 14.3 Archive testing

Test:

-   Multiple chapters inside ZIP.
-   Nested ZIP files.
-   Nested CBZ and CBR files.
-   Mixed image formats.
-   Incorrect chapter numbering.
-   Duplicate filenames.
-   Missing pages.
-   Empty directories.
-   Corrupted archives.
-   Special chapters and decimal chapter numbers.

### 14.4 Image processing testing

Test:

-   Supported conversion combinations.
-   Lossy and lossless conversion where available.
-   Transparency handling.
-   Batch conversion.
-   2x and 4x upscaling.
-   AI enhancement.
-   Compression.
-   Cancellation.
-   Interrupted operations.
-   Output integrity.

### 14.5 Performance testing

Measure:

-   Application startup.
-   Library loading.
-   Archive opening.
-   Page transition latency.
-   Scrolling performance.
-   Memory consumption.
-   Cache usage.
-   Processing speed.
-   Battery consumption.
-   Storage growth during repeated use.

Repeatedly test features and settings. Fix crashes, memory leaks, UI
freezes, incorrect sorting, corrupted output and resource exhaustion
before release.

------------------------------------------------------------------------

## 15. Development Phases

Build the application in complete, testable phases. Establish the
architecture early, but avoid implementing every advanced feature before
the core reader is stable.

### Phase 1 --- Core Application

-   Android project setup.
-   Main UI and navigation.
-   Library management.
-   CBZ, CBR and ZIP support.
-   Initial image formats.
-   Basic reading engine.
-   Reading progress and bookmarks.

### Phase 2 --- Advanced Reading

-   RTL/LTR.
-   Webtoon mode.
-   Double-page mode.
-   Smart spread detection.
-   Reader gestures.
-   Advanced navigation.
-   Dark-room display controls.
-   Saved display presets.

### Phase 3 --- Image Processing

-   Image conversion.
-   Compression.
-   Image resizing.
-   Traditional upscaling.
-   Batch processing.
-   Before/after preview.

### Phase 4 --- Advanced Image Enhancement

-   AI upscaling.
-   Noise reduction.
-   Deblocking.
-   Line-art enhancement.
-   GPU/NN acceleration where beneficial.
-   Device capability checks and fallbacks.

### Phase 5 --- Advanced Archive Management

-   Nested archive support.
-   ZIP chapter recognition.
-   Automatic volume/chapter organisation.
-   Archive conversion.
-   Archive merge and split tools.
-   Improved metadata and cover management.

### Phase 6 --- Optimisation and Release

-   Comprehensive testing.
-   Performance profiling.
-   Memory optimisation.
-   Storage optimisation.
-   Security testing.
-   UI refinement.
-   Release preparation.

------------------------------------------------------------------------

## 16. Release Acceptance Criteria

Do not mark the application ready for release until the following are
verified:

-   Users can import, browse and read supported comic archives.
-   Page order is correct and can be manually adjusted.
-   Reading direction and reading modes work correctly.
-   Reading progress is restored reliably.
-   Dark-room display controls work without modifying source images.
-   ZIP bundles can be analysed and organised into chapters with user
    review.
-   Nested archives are handled safely.
-   Image conversion produces valid output in the selected format.
-   Upscaling and enhancement preserve the original unless replacement
    is explicitly requested.
-   Batch operations show progress and support cancellation.
-   The app does not load entire large archives or all page bitmaps into
    memory.
-   Library removal does not accidentally delete original files.
-   Corrupted or unsupported files do not crash the application.
-   Temporary files and caches can be managed.
-   Core features have been tested on mid-range Android hardware.

------------------------------------------------------------------------

## 17. Final Instructions to Gemini Hydrogen

Do not treat this as a simple image gallery or basic CBZ reader.

The objective is to build a complete, extensible comic-reading ecosystem
with a powerful reading engine, advanced image processing, comfortable
dark-room reading and intelligent archive organisation.

Make sensible technical decisions independently, but document important
architectural decisions and trade-offs.

Before adding a dependency or claiming a format is supported,
investigate its actual capabilities, Android compatibility, licence and
maintenance status.

Do not create placeholder buttons or screens that appear functional but
do not perform the advertised operation.

Do not silently remove requested features. If a feature is technically
infeasible on a target device or requires a compromise, explain the
limitation and propose an alternative.

Implement each development phase completely, test it, resolve its issues
and then proceed to the next phase.

Prioritise:

1.  Stability and data integrity.
2.  Reading comfort and navigation.
3.  Format compatibility.
4.  Image quality.
5.  Memory and storage efficiency.
6.  Maintainable architecture.
7.  UI polish.

The final product should be a dedicated comic and manga reader capable
of handling a broad range of image-based publications, archives and
chapter collections.
