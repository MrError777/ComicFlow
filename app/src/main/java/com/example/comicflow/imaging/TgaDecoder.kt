package com.example.comicflow.imaging

import android.graphics.Bitmap

/**
 * Pure-Kotlin TGA image decoder supporting uncompressed & RLE-compressed
 * true-color (15/16/24/32-bit), grayscale (8-bit), and color-mapped (8-bit) TGA images.
 */
object TgaDecoder {

    data class TgaBounds(val width: Int, val height: Int, val bpp: Int)

    fun readBounds(bytes: ByteArray): TgaBounds? {
        if (bytes.size < 18) return null
        val imageType = bytes[2].toInt() and 0xFF
        if (imageType !in setOf(1, 2, 3, 9, 10, 11)) return null
        val width = (bytes[12].toInt() and 0xFF) or ((bytes[13].toInt() and 0xFF) shl 8)
        val height = (bytes[14].toInt() and 0xFF) or ((bytes[15].toInt() and 0xFF) shl 8)
        val bpp = bytes[16].toInt() and 0xFF
        if (width <= 0 || height <= 0 || width > 16384 || height > 16384) return null
        if (bpp !in setOf(8, 15, 16, 24, 32)) return null
        return TgaBounds(width, height, bpp)
    }

    fun decode(bytes: ByteArray): Bitmap? {
        val bounds = readBounds(bytes) ?: return null
        val idLength = bytes[0].toInt() and 0xFF
        val colorMapType = bytes[1].toInt() and 0xFF
        val imageType = bytes[2].toInt() and 0xFF
        val colorMapLength = (bytes[5].toInt() and 0xFF) or ((bytes[6].toInt() and 0xFF) shl 8)
        val colorMapEntryBits = bytes[7].toInt() and 0xFF
        val descriptor = bytes[17].toInt() and 0xFF
        val topToBottom = (descriptor and 0x20) != 0

        var offset = 18 + idLength
        if (offset > bytes.size) return null

        var palette: IntArray? = null
        if (colorMapType == 1 && colorMapLength > 0) {
            val bytesPerColorMapEntry = (colorMapEntryBits + 7) / 8
            if (offset + colorMapLength * bytesPerColorMapEntry > bytes.size) return null
            palette = IntArray(colorMapLength)
            for (i in 0 until colorMapLength) {
                palette[i] = readPixel(bytes, offset, colorMapEntryBits)
                offset += bytesPerColorMapEntry
            }
        }

        val width = bounds.width
        val height = bounds.height
        val totalPixels = width * height
        val pixels = IntArray(totalPixels)
        val bytesPerPixel = (bounds.bpp + 7) / 8
        val isRle = imageType == 9 || imageType == 10 || imageType == 11

        var pixelIndex = 0
        if (!isRle) {
            while (pixelIndex < totalPixels && offset + bytesPerPixel <= bytes.size) {
                pixels[pixelIndex++] = resolvePixel(bytes, offset, bounds.bpp, imageType, palette)
                offset += bytesPerPixel
            }
        } else {
            while (pixelIndex < totalPixels && offset < bytes.size) {
                val packet = bytes[offset++].toInt() and 0xFF
                val count = (packet and 0x7F) + 1
                if ((packet and 0x80) != 0) {
                    if (offset + bytesPerPixel > bytes.size) break
                    val color = resolvePixel(bytes, offset, bounds.bpp, imageType, palette)
                    offset += bytesPerPixel
                    for (i in 0 until count) {
                        if (pixelIndex >= totalPixels) break
                        pixels[pixelIndex++] = color
                    }
                } else {
                    for (i in 0 until count) {
                        if (pixelIndex >= totalPixels || offset + bytesPerPixel > bytes.size) break
                        pixels[pixelIndex++] = resolvePixel(bytes, offset, bounds.bpp, imageType, palette)
                        offset += bytesPerPixel
                    }
                }
            }
        }

        if (!topToBottom) {
            val rowBuf = IntArray(width)
            for (y in 0 until height / 2) {
                val topIdx = y * width
                val botIdx = (height - 1 - y) * width
                System.arraycopy(pixels, topIdx, rowBuf, 0, width)
                System.arraycopy(pixels, botIdx, pixels, topIdx, width)
                System.arraycopy(rowBuf, 0, pixels, botIdx, width)
            }
        }

        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun resolvePixel(
        bytes: ByteArray,
        offset: Int,
        bpp: Int,
        imageType: Int,
        palette: IntArray?
    ): Int {
        if ((imageType == 1 || imageType == 9) && palette != null) {
            val idx = bytes[offset].toInt() and 0xFF
            return palette.getOrElse(idx) { 0xFF000000.toInt() }
        }
        if (imageType == 3 || imageType == 11) {
            val g = bytes[offset].toInt() and 0xFF
            return (0xFF shl 24) or (g shl 16) or (g shl 8) or g
        }
        return readPixel(bytes, offset, bpp)
    }

    private fun readPixel(bytes: ByteArray, offset: Int, bpp: Int): Int {
        return when (bpp) {
            32 -> {
                val b = bytes[offset].toInt() and 0xFF
                val g = bytes[offset + 1].toInt() and 0xFF
                val r = bytes[offset + 2].toInt() and 0xFF
                val a = bytes[offset + 3].toInt() and 0xFF
                (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            24 -> {
                val b = bytes[offset].toInt() and 0xFF
                val g = bytes[offset + 1].toInt() and 0xFF
                val r = bytes[offset + 2].toInt() and 0xFF
                (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            15, 16 -> {
                val lo = bytes[offset].toInt() and 0xFF
                val hi = bytes[offset + 1].toInt() and 0xFF
                val value = lo or (hi shl 8)
                val r = ((value ushr 10) and 0x1F) * 255 / 31
                val g = ((value ushr 5) and 0x1F) * 255 / 31
                val b = (value and 0x1F) * 255 / 31
                val a = if (bpp == 16 && (value and 0x8000) == 0) 0xFF else 0xFF
                (a shl 24) or (r shl 16) or (g shl 8) or b
            }
            else -> {
                val g = bytes[offset].toInt() and 0xFF
                (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            }
        }
    }
}
