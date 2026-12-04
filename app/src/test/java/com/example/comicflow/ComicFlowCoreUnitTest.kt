package com.example.comicflow

import com.example.comicflow.archive.ArchiveSecurity
import com.example.comicflow.archive.NaturalSort
import com.example.comicflow.core.format.FormatDetector
import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.ImageFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComicFlowCoreUnitTest {

    @Test
    fun `magic byte detection identifies archive and image headers accurately`() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertEquals(ImageFormat.PNG, FormatDetector.detectImageFormat(pngHeader, "misnamed.jpg"))

        val rar4Header = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00)
        assertEquals(ArchiveFormat.CBR, FormatDetector.detectArchiveFormat(rar4Header, "issue.cbr"))

        val rar5Header = byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x01, 0x00)
        assertEquals(ArchiveFormat.RAR5, FormatDetector.detectArchiveFormat(rar5Header, "issue.cbr"))

        val sevenZHeader = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
        assertEquals(ArchiveFormat.SEVEN_Z, FormatDetector.detectArchiveFormat(sevenZHeader, "archive.zip"))

        val gzHeader = byteArrayOf(0x1F, 0x8B.toByte(), 0x08, 0x00)
        assertEquals(ArchiveFormat.TAR_GZ, FormatDetector.detectArchiveFormat(gzHeader, "bundle.tar.gz"))
    }

    @Test
    fun `natural sort orders chapters, volumes, decimals, and specials correctly`() {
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
    fun `archive security rejects path traversal and macOS resource forks`() {
        assertNull(ArchiveSecurity.sanitizeEntryPath("../../etc/passwd"))
        assertNull(ArchiveSecurity.sanitizeEntryPath("/../secret.jpg"))
        assertNull(ArchiveSecurity.sanitizeEntryPath("__MACOSX/._001.jpg"))
        assertEquals("Chapter 01/001.jpg", ArchiveSecurity.sanitizeEntryPath("/Chapter 01\\001.jpg"))
    }
}
