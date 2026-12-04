package com.example.comicflow.core.format

import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.ImageFormat
import java.io.InputStream
import java.util.Locale

object FormatDetector {

    private val imageExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "avif", "heic", "heif", "jxl", "gif", "bmp", "tif", "tiff", "tga"
    )

    private val archiveExtensions = setOf(
        "cbz", "cbr", "zip", "rar", "7z", "tar", "tgz", "gz"
    )

    fun isProbableImageName(name: String): Boolean {
        val ext = extensionOf(name)
        return ext in imageExtensions
    }

    fun isProbableArchiveName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        if (lower.endsWith(".tar.gz") || lower.endsWith(".tgz")) return true
        return extensionOf(lower) in archiveExtensions
    }

    fun extensionOf(name: String): String {
        val clean = name.substringAfterLast('/').substringAfterLast('\\')
        val dot = clean.lastIndexOf('.')
        return if (dot >= 0 && dot < clean.length - 1) {
            clean.substring(dot + 1).lowercase(Locale.ROOT)
        } else ""
    }

    fun detectArchiveFormat(header: ByteArray, fileName: String = ""): ArchiveFormat {
        val lower = fileName.lowercase(Locale.ROOT)
        if (header.size >= 4) {
            // ZIP / CBZ: PK\x03\x04 or PK\x05\x06 (empty zip) or PK\x07\x08
            if (header[0] == 0x50.toByte() && header[1] == 0x4B.toByte() &&
                (header[2] == 0x03.toByte() || header[2] == 0x05.toByte() || header[2] == 0x07.toByte())
            ) {
                return if (lower.endsWith(".cbz")) ArchiveFormat.CBZ else ArchiveFormat.ZIP
            }
            // RAR5: Rar!\x1A\x07\x01\x00
            if (header.size >= 8 &&
                header[0] == 0x52.toByte() && header[1] == 0x61.toByte() &&
                header[2] == 0x72.toByte() && header[3] == 0x21.toByte() &&
                header[4] == 0x1A.toByte() && header[5] == 0x07.toByte() &&
                header[6] == 0x01.toByte() && header[7] == 0x00.toByte()
            ) {
                return ArchiveFormat.RAR5
            }
            // RAR4 / CBR: Rar!\x1A\x07\x00
            if (header.size >= 7 &&
                header[0] == 0x52.toByte() && header[1] == 0x61.toByte() &&
                header[2] == 0x72.toByte() && header[3] == 0x21.toByte() &&
                header[4] == 0x1A.toByte() && header[5] == 0x07.toByte() &&
                header[6] == 0x00.toByte()
            ) {
                return if (lower.endsWith(".cbr")) ArchiveFormat.CBR else ArchiveFormat.RAR4
            }
            // 7Z: 37 7A BC AF 27 1C
            if (header.size >= 6 &&
                header[0] == 0x37.toByte() && header[1] == 0x7A.toByte() &&
                header[2] == 0xBC.toByte() && header[3] == 0xAF.toByte() &&
                header[4] == 0x27.toByte() && header[5] == 0x1C.toByte()
            ) {
                return ArchiveFormat.SEVEN_Z
            }
            // GZIP / TAR.GZ: 1F 8B
            if (header[0] == 0x1F.toByte() && header[1] == 0x8B.toByte()) {
                return ArchiveFormat.TAR_GZ
            }
        }
        // TAR: "ustar" at offset 257
        if (header.size >= 263) {
            val magic = String(header, 257, 5, Charsets.US_ASCII)
            if (magic == "ustar") {
                return ArchiveFormat.TAR
            }
        }
        // Fallback to filename only if magic check inconclusive
        return when {
            lower.endsWith(".cbz") -> ArchiveFormat.CBZ
            lower.endsWith(".zip") -> ArchiveFormat.ZIP
            lower.endsWith(".cbr") -> ArchiveFormat.CBR
            lower.endsWith(".rar") -> ArchiveFormat.RAR4
            lower.endsWith(".7z") -> ArchiveFormat.SEVEN_Z
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> ArchiveFormat.TAR_GZ
            lower.endsWith(".tar") -> ArchiveFormat.TAR
            else -> ArchiveFormat.UNKNOWN
        }
    }

    fun detectImageFormat(header: ByteArray, fileName: String = ""): ImageFormat {
        if (header.size >= 4) {
            // JPEG: FF D8 FF
            if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
                return ImageFormat.JPEG
            }
            // PNG: 89 50 4E 47 0D 0A 1A 0A
            if (header.size >= 8 &&
                header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
                header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
            ) {
                return ImageFormat.PNG
            }
            // GIF: GIF87a / GIF89a
            if (header.size >= 6 &&
                header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte()
            ) {
                return ImageFormat.GIF
            }
            // BMP: BM
            if (header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) {
                return ImageFormat.BMP
            }
            // WebP: RIFF....WEBP
            if (header.size >= 12 &&
                header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
                header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
                header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
            ) {
                return ImageFormat.WEBP
            }
            // TIFF: II*\0 or MM\0*
            if ((header[0] == 'I'.code.toByte() && header[1] == 'I'.code.toByte() &&
                    header[2] == 0x2A.toByte() && header[3] == 0x00.toByte()) ||
                (header[0] == 'M'.code.toByte() && header[1] == 'M'.code.toByte() &&
                    header[2] == 0x00.toByte() && header[3] == 0x2A.toByte())
            ) {
                return ImageFormat.TIFF
            }
            // JXL codestream: FF 0A or ISOBMFF container: 00 00 00 0C 4A 58 4C 20
            if (header[0] == 0xFF.toByte() && header[1] == 0x0A.toByte()) {
                return ImageFormat.JXL
            }
            if (header.size >= 12 &&
                header[4] == 'J'.code.toByte() && header[5] == 'X'.code.toByte() &&
                header[6] == 'L'.code.toByte() && header[7] == ' '.code.toByte()
            ) {
                return ImageFormat.JXL
            }
            // ISO BMFF (AVIF / HEIC / HEIF): ftyp at offset 4
            if (header.size >= 12 &&
                header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
            ) {
                val brand = String(header, 8, minOf(16, header.size - 8), Charsets.US_ASCII)
                    .lowercase(Locale.ROOT)
                if (brand.contains("avif") || brand.contains("avis")) {
                    return ImageFormat.AVIF
                }
                if (brand.contains("heic") || brand.contains("heix") ||
                    brand.contains("hevc") || brand.contains("mif1") || brand.contains("msf1")
                ) {
                    return ImageFormat.HEIC
                }
            }
        }
        // TGA has no magic start header; validate basic header fields (imageType & colorMapType)
        if (header.size >= 18) {
            val colorMapType = header[1].toInt() and 0xFF
            val imageType = header[2].toInt() and 0xFF
            val bpp = header[16].toInt() and 0xFF
            val ext = extensionOf(fileName)
            if (ext == "tga" && (colorMapType == 0 || colorMapType == 1) &&
                imageType in setOf(1, 2, 3, 9, 10, 11) &&
                bpp in setOf(8, 15, 16, 24, 32)
            ) {
                return ImageFormat.TGA
            }
        }
        return when (extensionOf(fileName)) {
            "jpg", "jpeg" -> ImageFormat.JPEG
            "png" -> ImageFormat.PNG
            "webp" -> ImageFormat.WEBP
            "avif" -> ImageFormat.AVIF
            "heic", "heif" -> ImageFormat.HEIC
            "jxl" -> ImageFormat.JXL
            "gif" -> ImageFormat.GIF
            "bmp" -> ImageFormat.BMP
            "tif", "tiff" -> ImageFormat.TIFF
            "tga" -> ImageFormat.TGA
            else -> ImageFormat.UNKNOWN
        }
    }

    fun readHeader(stream: InputStream, maxBytes: Int = 512): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buffer, total, maxBytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total == maxBytes) buffer else buffer.copyOf(total)
    }

    fun isAnimatedWebP(bytes: ByteArray): Boolean {
        if (bytes.size < 21) return false
        val header = String(bytes, 0, minOf(bytes.size, 64), Charsets.US_ASCII)
        return header.contains("ANIM") || header.contains("VP8X") && (bytes[20].toInt() and 0x02) != 0
    }
}
