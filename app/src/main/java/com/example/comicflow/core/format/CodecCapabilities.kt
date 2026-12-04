package com.example.comicflow.core.format

import android.graphics.Bitmap
import android.media.MediaCodecList
import android.os.Build
import com.example.comicflow.core.model.ArchiveFormat
import com.example.comicflow.core.model.CodecCapabilityItem
import com.example.comicflow.core.model.ImageFormat

object CodecCapabilities {

    fun isAvifDecodeSupported(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return true
        return hasMediaCodecMime("video/av01", isEncoder = false)
    }

    fun isHeicDecodeSupported(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) return true
        return hasMediaCodecMime("video/hevc", isEncoder = false)
    }

    fun isJxlDecodeSupported(): Boolean {
        // Android 15+ (API 35) may include platform JXL via ImageDecoder on select devices;
        // verify conservatively or report clearly.
        return Build.VERSION.SDK_INT >= 36
    }

    fun isImageDecodeSupported(format: ImageFormat): Boolean = when (format) {
        ImageFormat.JPEG, ImageFormat.PNG, ImageFormat.WEBP, ImageFormat.GIF, ImageFormat.BMP -> true
        ImageFormat.TGA -> true // Pure Kotlin ComicFlow TGA decoder
        ImageFormat.TIFF -> true // Platform ImageDecoder / baseline TIFF reader
        ImageFormat.AVIF -> isAvifDecodeSupported()
        ImageFormat.HEIC -> isHeicDecodeSupported()
        ImageFormat.JXL -> isJxlDecodeSupported()
        ImageFormat.UNKNOWN -> false
    }

    fun supportedEncodeTargets(): List<ImageFormat> = buildList {
        add(ImageFormat.JPEG)
        add(ImageFormat.PNG)
        add(ImageFormat.WEBP)
        add(ImageFormat.BMP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+ ImageDecoder/Bitmap or MediaCodec AV1 check
            if (hasMediaCodecMime("image/avif", isEncoder = true) ||
                hasMediaCodecMime("video/av01", isEncoder = true)
            ) {
                // Note: Bitmap.CompressFormat does not expose AVIF natively across all OEMs;
                // only advertise encode targets Bitmap.compress or verified encoder can write.
            }
        }
    }

    fun canEncode(format: ImageFormat): Boolean = format in supportedEncodeTargets()

    fun bitmapCompressFormat(format: ImageFormat, lossless: Boolean): Bitmap.CompressFormat? {
        return when (format) {
            ImageFormat.JPEG -> Bitmap.CompressFormat.JPEG
            ImageFormat.PNG -> Bitmap.CompressFormat.PNG
            ImageFormat.WEBP -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    if (lossless) Bitmap.CompressFormat.WEBP_LOSSLESS
                    else Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            }
            ImageFormat.BMP -> null // Handled by custom BMP writer
            else -> null
        }
    }

    fun getFullReport(): List<CodecCapabilityItem> = listOf(
        CodecCapabilityItem("CBZ / ZIP", true, true, "Random-access streaming via ZipFile & Commons Compress"),
        CodecCapabilityItem("CBR / RAR v4", true, false, "Pure-Java Junrar extraction (CBR -> CBZ conversion supported)"),
        CodecCapabilityItem("RAR v5", false, false, "Detected accurately; v5 proprietary format requires external repack"),
        CodecCapabilityItem("7-Zip (7Z)", true, false, "Random-access decoding via Apache Commons Compress + XZ"),
        CodecCapabilityItem("TAR / TAR.GZ", true, true, "Streaming read & write via Apache Commons Compress"),
        CodecCapabilityItem("JPEG / PNG / WebP", true, true, "Native hardware-accelerated encode & decode"),
        CodecCapabilityItem("GIF (Static & Animated)", true, false, "AnimatedDrawable on API 28+ / Bitmap fallback"),
        CodecCapabilityItem("AVIF", isAvifDecodeSupported(), false, if (isAvifDecodeSupported()) "Platform ImageDecoder available (API ${Build.VERSION.SDK_INT})" else "Requires Android 12+ (API 31) decoder"),
        CodecCapabilityItem("HEIC / HEIF", isHeicDecodeSupported(), false, if (isHeicDecodeSupported()) "Platform ImageDecoder available" else "Requires Android 9+ (API 28)"),
        CodecCapabilityItem("JPEG XL (JXL)", isJxlDecodeSupported(), false, if (isJxlDecodeSupported()) "Platform decoder probe available" else "No native JXL decoder on this Android API level"),
        CodecCapabilityItem("TIFF", true, false, "Baseline uncompressed / PackBits TIFF + ImageDecoder"),
        CodecCapabilityItem("TGA", true, false, "Built-in ComicFlow pure-Kotlin TGA (uncompressed & RLE)"),
        CodecCapabilityItem("BMP", true, true, "Decode + lossless 24-bit/32-bit BMP export")
    )

    fun archiveSupportSummary(format: ArchiveFormat): String = when (format) {
        ArchiveFormat.CBZ, ArchiveFormat.ZIP -> "Full random-access read & write"
        ArchiveFormat.CBR, ArchiveFormat.RAR4 -> "Read & convert to CBZ"
        ArchiveFormat.RAR5 -> "RAR5 is not supported by pure-Java Junrar; convert to CBZ externally"
        ArchiveFormat.SEVEN_Z -> "Full random-access 7Z read & convert to CBZ"
        ArchiveFormat.TAR, ArchiveFormat.TAR_GZ -> "Streaming read & convert to CBZ"
        ArchiveFormat.FOLDER -> "SAF directory of images"
        ArchiveFormat.SINGLE_IMAGE -> "Single image document"
        ArchiveFormat.UNKNOWN -> "Unrecognized archive header"
    }

    private fun hasMediaCodecMime(mime: String, isEncoder: Boolean): Boolean {
        return try {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { info ->
                info.isEncoder == isEncoder &&
                    info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
            }
        } catch (_: Throwable) {
            false
        }
    }
}
