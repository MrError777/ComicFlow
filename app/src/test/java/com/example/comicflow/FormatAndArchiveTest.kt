package com.example.comicflow

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.comicflow.archive.ArchiveHandler
import com.example.comicflow.archive.ArchiveSecurity
import com.example.comicflow.archive.BundleAnalyzer
import com.example.comicflow.archive.NaturalSort
import com.example.comicflow.core.format.FormatDetector
import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.BuiltInDisplayPresets
import com.example.comicflow.core.model.EnhancementOptions
import com.example.comicflow.core.model.ImageConversionConfig
import com.example.comicflow.core.model.ImageFormat
import com.example.comicflow.core.model.UpscaleMethod
import com.example.comicflow.imaging.DisplayFilterEngine
import com.example.comicflow.imaging.ImageProcessingStudioEngine
import com.example.comicflow.imaging.TgaDecoder
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FormatAndArchiveTest {

    @Test
    fun `magic byte detection ignores misleading extensions`() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals(ImageFormat.PNG, FormatDetector.detectImageFormat(pngHeader, "misnamed.jpg"))

        val rar5Header = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        assertEquals(ArchiveFormat.RAR5, FormatDetector.detectArchiveFormat(rar5Header, "comic.cbr"))

        val sevenZHeader = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
        assertEquals(ArchiveFormat.SEVEN_Z, FormatDetector.detectArchiveFormat(sevenZHeader, "archive.zip"))
    }

    @Test
    fun `natural sort orders chapters and decimals accurately`() {
        val names = listOf(
            "Chapter 10",
            "Epilogue",
            "Chapter 2",
            "Chapter 001.5",
            "Prologue",
            "Chapter 1"
        )
        val sorted = names.map { NaturalSort.parseChapterName(it) }
            .sortedWith { a, b -> NaturalSort.compareChapters(a, b) }
            .map { it.displayTitle }

        assertEquals(
            listOf("Prologue", "Chapter 1", "Chapter 001.5", "Chapter 2", "Chapter 10", "Epilogue"),
            sorted
        )
    }

    @Test
    fun `archive security blocks path traversal and macOS forks`() {
        assertNull(ArchiveSecurity.sanitizeEntryPath("../../etc/passwd"))
        assertNull(ArchiveSecurity.sanitizeEntryPath("/../secret.jpg"))
        assertNull(ArchiveSecurity.sanitizeEntryPath("__MACOSX/._001.jpg"))
        assertEquals("Chapter 01/001.jpg", ArchiveSecurity.sanitizeEntryPath("/Chapter 01\\001.jpg"))
    }

    @Test
    fun `bundle analyzer detects folder chapters, nested CBZ, and unclassified files`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val handler = ArchiveHandler(context)
        val analyzer = BundleAnalyzer(handler)

        val pngBytes = createTinyPng(4, 4, Color.WHITE)
        val nestedCbzBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("001.png"))
                zos.write(pngBytes)
                zos.closeEntry()
            }
        }.toByteArray()

        val bundleFile = File(context.cacheDir, "Test_Collection.zip")
        ZipOutputStream(FileOutputStream(bundleFile)).use { zos ->
            zos.putNextEntry(ZipEntry("MyManga/Chapter 010/001.png"))
            zos.write(pngBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("MyManga/Chapter 002/001.png"))
            zos.write(pngBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("MyManga/Chapter 003.cbz"))
            zos.write(nestedCbzBytes)
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("MyManga/readme.txt"))
            zos.write("Credits".toByteArray())
            zos.closeEntry()
        }

        val proposal = analyzer.analyzeBundle(Uri.fromFile(bundleFile).toString()).getOrThrow()
        assertEquals("MyManga", proposal.proposedSeriesTitle)
        assertEquals(3, proposal.chapters.size)
        assertEquals(listOf("MyManga/readme.txt"), proposal.unclassifiedFiles)
        assertEquals("Chapter 002", proposal.chapters[0].proposedTitle)
        assertEquals("Chapter 003", proposal.chapters[1].proposedTitle)
        assertTrue(proposal.chapters[1].isNestedArchive)
        assertEquals("Chapter 010", proposal.chapters[2].proposedTitle)

        // Verify nested CBZ reading works without permanent extraction
        val nestedInspect = handler.inspectArchive(
            Uri.fromFile(bundleFile).toString(),
            proposal.chapters[1].sourcePath
        )
        assertEquals(1, nestedInspect.pages.size)
        bundleFile.delete()
    }

    @Test
    fun `tga decoder decodes uncompressed 24-bit TGA`() {
        val tga = ByteArray(18 + 2 * 2 * 3)
        tga[2] = 2 // Uncompressed true-color
        tga[12] = 2; tga[13] = 0 // width = 2
        tga[14] = 2; tga[15] = 0 // height = 2
        tga[16] = 24 // bpp
        tga[17] = 0x20 // top-down
        // Pixel (0,0) = Red in BGR order (0, 0, 255)
        tga[18] = 0; tga[19] = 0; tga[20] = 255.toByte()

        val bmp = TgaDecoder.decode(tga)
        assertNotNull(bmp)
        assertEquals(2, bmp!!.width)
        assertEquals(2, bmp.height)
        assertEquals(Color.RED, bmp.getPixel(0, 0))
    }

    @Test
    fun `studio upscales and converts with transparency warning`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val engine = ImageProcessingStudioEngine(context)
        val src = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.argb(128, 0, 128, 128))
        }

        val upscaled = engine.processImage(
            src,
            EnhancementOptions(upscaleMethod = UpscaleMethod.MANGA_SR, scaleFactor = 2f)
        ).getOrThrow()
        assertEquals(16, upscaled.outputWidth)
        assertEquals(16, upscaled.outputHeight)

        val conv = engine.convertImage(
            src,
            null,
            ImageConversionConfig(targetFormat = ImageFormat.JPEG, quality = 85)
        ).getOrThrow()
        assertTrue(conv.transparencyLostWarning)
        assertTrue(conv.bytes.isNotEmpty())
    }

    @Test
    fun `display filter smart white dimming darkens white more than black ink`() {
        val src = Bitmap.createBitmap(2, 1, Bitmap.Config.ARGB_8888)
        src.setPixel(0, 0, Color.WHITE)
        src.setPixel(1, 0, Color.rgb(15, 15, 15))

        val filtered = DisplayFilterEngine.applyPreviewSoftwareFilter(src, BuiltInDisplayPresets.NIGHT_READING)
        val whiteAfter = Color.red(filtered.getPixel(0, 0))
        val blackAfter = Color.red(filtered.getPixel(1, 0))
        assertTrue(whiteAfter < 210)
        assertTrue(blackAfter < 30)
        assertFalse(whiteAfter == 255)
    }

    private fun createTinyPng(w: Int, h: Int, color: Int): ByteArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }
}
