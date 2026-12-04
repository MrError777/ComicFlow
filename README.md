# ComicFlow — v0.1

**ComicFlow** is an offline-first native Android comic, manga, and manhwa reader built with **Kotlin**, **Jetpack Compose**, and **Material Design 3**. It combines a responsive multi-mode reader, non-destructive dark-room eye comfort controls, a ZIP bundle & chapter analyzer, and an on-device Image Processing Studio.

---

## Highlights (v0.1)

- **Multi-Mode Adaptive Reader**
  - Horizontal Paged (LTR Western Comics & RTL Manga), Vertical Webtoon continuous strip, Double-Page Spread, and Smart Spread auto-detection for wide art pages.
  - Smooth double-tap / pinch-to-zoom, auto-crop white margins, hardware volume-key navigation, and persistent per-series reading progress.
- **Dark-Room Eye Comfort Engine**
  - Hardware-accelerated non-destructive display filters (`ColorMatrix` & AGSL shader pipeline): Brightness, Contrast, Warmth/Sepia, Soft-Dark Tint, and **Smart White-Panel Dimming** to tone down bright white gutters at night while preserving crisp ink lines.
- **Smart Archive & Bundle Analyzer**
  - Opens `CBZ`, `ZIP`, `CBR`, `RAR` (RAR4 & RAR5), `CB7`, `7Z`, `CBT`, and `TAR` archives directly via Android Storage Access Framework (`OpenMultipleDocuments`, `OpenDocument`, `OpenDocumentTree`) or Photo Picker (`PickMultipleVisualMedia`).
  - Automatically inspects multi-chapter ZIP/CBZ bundles, detects folder chapters and nested archives, sorts chapters naturally (`Prologue`, `Ch. 001.5`, `Ch. 2`, `Ch. 10`), and lets you split or reorganize chapters on import.
  - Enforces path-traversal / zip-slip sanitization and entry safety limits.
- **Image Processing Studio & Converter**
  - Converts pages and archives between `WebP`, `JPEG`, `PNG`, `AVIF`, and `HEIF`, decodes legacy `TGA` assets, and upscales artwork with **Lanczos-3**, **Bicubic**, or **Manga Edge-Enhance (SR)**.
- **Built-in Sample Issue & Offline Privacy**
  - Includes a bundled 5-page sample comic (`sample_comicflow_demo.cbz`) with wide spread pages so you can test every reader mode immediately.
  - 100% offline: no analytics SDKs, no cloud uploads, and optional in-place SAF URI referencing without duplicating files.

---

## Supported Formats

| Category | Formats | Notes |
| --- | --- | --- |
| **Archives** | `CBZ`, `ZIP`, `CBR`, `RAR` (v4/v5), `CB7`, `7Z`, `CBT`, `TAR` | Safe virtual streaming + temp cache cleanup |
| **Images** | `WebP`, `JPEG`, `PNG`, `GIF`, `BMP`, `AVIF`, `HEIF/HEIC`, `TGA` | Magic-byte format detection regardless of file extension |

---

## Architecture

```text
app/src/main/java/com/example/comicflow/
├── archive/       # Natural sorting, zip-slip guard, archive handler, bundle analyzer
├── core/          # Domain models, magic-byte FormatDetector, runtime codec capabilities
├── data/          # Room SQLite DB, DataStore preferences, SAF storage manager, repository
├── imaging/       # ComicImageDecoder, TgaDecoder, DisplayFilterEngine, ImageProcessingStudioEngine
└── ui/            # Jetpack Compose M3 screens (Home, Library, Series, Reader, Tools, Settings, About)
```

- **UI**: Jetpack Compose, Material Design 3, Navigation Compose, Coil
- **Persistence**: Room (SQLite + KSP), Jetpack DataStore Preferences, Android SAF `DocumentFile`
- **Archives**: Apache Commons Compress, XZ for Java, Junrar
- **Min / Target SDK**: `minSdk 24` (Android 7.0) · `targetSdk 36`

---

## Building Locally

### Prerequisites
- JDK 21 (or JDK 17+)
- Android SDK (compileSdk 36)

### Build & Test Commands

```bash
# Copy environment template
cp .env.example .env

# Run core JVM unit tests
./gradlew :app:testDebugUnitTest --tests "com.example.comicflow.ComicFlowCoreUnitTest" --tests "com.example.ExampleUnitTest"

# Build Debug APK
./gradlew assembleDebug

# Build Release APK (uses KEYSTORE_PATH / STORE_PASSWORD / KEY_PASSWORD env vars)
./gradlew assembleRelease
```

---

## GitHub Actions CI, APK Releases & GitHub Pages

- **Android CI & Release (`.github/workflows/blank.yml`)**:
  - Automatically runs unit tests, builds `assembleDebug` and `assembleRelease`, uploads APK artifacts + `SHA256SUMS.txt`, and publishes a GitHub Release (`v0.1` or pushed `v*` tags) with `ComicFlow-v0.1-release.apk`.
  - Optionally add repository secrets `KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` (alias `upload`) to sign releases with your production upload key; otherwise CI generates an ephemeral upload keystore automatically.
- **GitHub Pages (`.github/workflows/pages.yml`)**:
  - Deploys the static showcase and documentation site from `docs/` to GitHub Pages whenever `docs/**` updates on `main` (enable **Settings → Pages → Source: GitHub Actions** in your repository).
