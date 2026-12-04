package com.example.comicflow.imaging

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import com.example.comicflow.core.format.CodecCapabilities
import com.example.comicflow.core.format.FormatDetector
import com.example.comicflow.core.model.ImageFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed class ImageDecodeResult {
    data class Success(
        val bitmap: Bitmap,
        val originalWidth: Int,
        val originalHeight: Int,
        val detectedFormat: ImageFormat,
        val animatedDrawable: Drawable? = null
    ) : ImageDecodeResult()

    data class Error(val message: String) : ImageDecodeResult()
}

data class ImageBounds(
    val width: Int,
    val height: Int,
    val format: ImageFormat
)

class ComicImageDecoder(cacheBudgetMb: Int = 64) {

    private var memoryCache: LruCache<String, Bitmap> = createCache(cacheBudgetMb)

    fun updateCacheBudgetMb(budgetMb: Int) {
        val safeMb = budgetMb.coerceIn(16, 256)
        memoryCache.evictAll()
        memoryCache = createCache(safeMb)
    }

    fun clearMemoryCache() {
        memoryCache.evictAll()
    }

    fun getCachedBitmap(key: String): Bitmap? = memoryCache.get(key)

    suspend fun decodeBounds(bytes: ByteArray, fileNameHint: String = ""): ImageBounds? =
        withContext(Dispatchers.Default) {
            val fmt = FormatDetector.detectImageFormat(bytes, fileNameHint)
            if (fmt == ImageFormat.TGA) {
                val tga = TgaDecoder.readBounds(bytes) ?: return@withContext null
                return@withContext ImageBounds(tga.width, tga.height, fmt)
            }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                return@withContext ImageBounds(opts.outWidth, opts.outHeight, fmt)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    var w = 0
                    var h = 0
                    val src = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                    ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        w = info.size.width
                        h = info.size.height
                        decoder.setTargetSampleSize(max(1, max(w, h) / 64))
                    }
                    if (w > 0 && h > 0) return@withContext ImageBounds(w, h, fmt)
                } catch (_: Throwable) {
                }
            }
            null
        }

    suspend fun decodePage(
        cacheKey: String,
        bytes: ByteArray,
        fileNameHint: String = "",
        maxWidth: Int = 2400,
        maxHeight: Int = 6000,
        autoCropMargins: Boolean = false
    ): ImageDecodeResult = withContext(Dispatchers.Default) {
        try {
            val cached = memoryCache.get(cacheKey)
            if (cached != null && !cached.isRecycled) {
                return@withContext ImageDecodeResult.Success(
                    bitmap = cached,
                    originalWidth = cached.width,
                    originalHeight = cached.height,
                    detectedFormat = FormatDetector.detectImageFormat(bytes, fileNameHint)
                )
            }

            val format = FormatDetector.detectImageFormat(bytes, fileNameHint)
            if (!CodecCapabilities.isImageDecodeSupported(format)) {
                return@withContext ImageDecodeResult.Error(
                    "Format ${format.label} is not supported by decoders on this device (Android API ${Build.VERSION.SDK_INT})."
                )
            }

            if (format == ImageFormat.TGA) {
                val bmp = TgaDecoder.decode(bytes)
                    ?: return@withContext ImageDecodeResult.Error("Malformed TGA image: $fileNameHint")
                val finalBmp = applyLimitsAndCrop(bmp, maxWidth, maxHeight, autoCropMargins)
                memoryCache.put(cacheKey, finalBmp)
                return@withContext ImageDecodeResult.Success(finalBmp, bmp.width, bmp.height, format)
            }

            val isAnimated = format == ImageFormat.GIF ||
                (format == ImageFormat.WEBP && FormatDetector.isAnimatedWebP(bytes))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                var origW = 0
                var origH = 0
                val src = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                if (isAnimated) {
                    try {
                        val drawable = ImageDecoder.decodeDrawable(src) { decoder, info, _ ->
                            origW = info.size.width
                            origH = info.size.height
                            val sample = calculateSampleSize(origW, origH, maxWidth, maxHeight)
                            if (sample > 1) decoder.setTargetSampleSize(sample)
                        }
                        val fallbackBmp = decodeWithBitmapFactory(bytes, maxWidth, maxHeight)
                        if (fallbackBmp != null) {
                            memoryCache.put(cacheKey, fallbackBmp.first)
                            return@withContext ImageDecodeResult.Success(
                                bitmap = fallbackBmp.first,
                                originalWidth = origW.takeIf { it > 0 } ?: fallbackBmp.second,
                                originalHeight = origH.takeIf { it > 0 } ?: fallbackBmp.third,
                                detectedFormat = format,
                                animatedDrawable = drawable
                            )
                        }
                    } catch (_: Throwable) {
                        // Fall through to static decode
                    }
                }

                try {
                    val decoded = ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                        origW = info.size.width
                        origH = info.size.height
                        val sample = calculateSampleSize(origW, origH, maxWidth, maxHeight)
                        if (sample > 1) decoder.setTargetSampleSize(sample)
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = false
                    }
                    val processed = if (autoCropMargins) cropWhiteMargins(decoded) else decoded
                    memoryCache.put(cacheKey, processed)
                    return@withContext ImageDecodeResult.Success(processed, origW, origH, format)
                } catch (_: Throwable) {
                    // Fallback to BitmapFactory
                }
            }

            val bf = decodeWithBitmapFactory(bytes, maxWidth, maxHeight)
                ?: return@withContext ImageDecodeResult.Error("Corrupted or unsupported image data: $fileNameHint")

            val processed = if (autoCropMargins) cropWhiteMargins(bf.first) else bf.first
            memoryCache.put(cacheKey, processed)
            ImageDecodeResult.Success(processed, bf.second, bf.third, format)
        } catch (oom: OutOfMemoryError) {
            memoryCache.evictAll()
            ImageDecodeResult.Error("Image exceeds available memory limits: $fileNameHint")
        } catch (t: Throwable) {
            ImageDecodeResult.Error(t.message ?: "Failed to decode $fileNameHint")
        }
    }

    suspend fun decodeFullForProcessing(bytes: ByteArray, fileNameHint: String = ""): Bitmap? =
        withContext(Dispatchers.Default) {
            val format = FormatDetector.detectImageFormat(bytes, fileNameHint)
            if (format == ImageFormat.TGA) return@withContext TgaDecoder.decode(bytes)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val src = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                    return@withContext ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        decoder.isMutableRequired = true
                    }
                } catch (_: Throwable) {
                }
            }
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }

    private fun decodeWithBitmapFactory(
        bytes: ByteArray,
        maxWidth: Int,
        maxHeight: Int
    ): Triple<Bitmap, Int, Int>? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val origW = bounds.outWidth
        val origH = bounds.outHeight
        if (origW <= 0 || origH <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateSampleSize(origW, origH, maxWidth, maxHeight)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        return Triple(bmp, origW, origH)
    }

    private fun applyLimitsAndCrop(
        bmp: Bitmap,
        maxWidth: Int,
        maxHeight: Int,
        autoCrop: Boolean
    ): Bitmap {
        var current = bmp
        if (current.width > maxWidth || current.height > maxHeight) {
            val scale = min(
                maxWidth.toFloat() / current.width,
                maxHeight.toFloat() / current.height
            ).coerceAtMost(1f)
            val nw = (current.width * scale).roundToInt().coerceAtLeast(1)
            val nh = (current.height * scale).roundToInt().coerceAtLeast(1)
            current = Bitmap.createScaledBitmap(current, nw, nh, true)
        }
        return if (autoCrop) cropWhiteMargins(current) else current
    }

    private fun calculateSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        // Allow tall webtoon strips up to reqHeight while constraining extreme width/area
        val totalPixels = width.toLong() * height.toLong()
        val maxPixels = reqWidth.toLong() * reqHeight.toLong()
        while ((width / inSampleSize) > reqWidth * 1.5f ||
            (height / inSampleSize) > reqHeight * 1.5f ||
            (totalPixels / (inSampleSize.toLong() * inSampleSize.toLong())) > maxPixels
        ) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    fun cropWhiteMargins(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 32 || h < 32) return source

        val stepX = max(1, w / 80)
        val stepY = max(1, h / 80)
        val threshold = 242 // Near-white margin threshold

        fun isRowBlank(y: Int): Boolean {
            var x = 0
            while (x < w) {
                val p = source.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r < threshold || g < threshold || b < threshold) return false
                x += stepX
            }
            return true
        }

        fun isColBlank(x: Int, top: Int, bottom: Int): Boolean {
            var y = top
            while (y <= bottom) {
                val p = source.getPixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r < threshold || g < threshold || b < threshold) return false
                y += stepY
            }
            return true
        }

        var top = 0
        while (top < h / 4 && isRowBlank(top)) top += 2
        var bottom = h - 1
        while (bottom > h * 3 / 4 && isRowBlank(bottom)) bottom -= 2
        var left = 0
        while (left < w / 4 && isColBlank(left, top, bottom)) left += 2
        var right = w - 1
        while (right > w * 3 / 4 && isColBlank(right, top, bottom)) right -= 2

        val cropRect = Rect(
            (left - 4).coerceAtLeast(0),
            (top - 4).coerceAtLeast(0),
            (right + 4).coerceAtMost(w - 1),
            (bottom + 4).coerceAtMost(h - 1)
        )
        val cw = cropRect.width() + 1
        val ch = cropRect.height() + 1
        if (cw >= w * 0.96f && ch >= h * 0.96f) return source
        if (cw < w / 3 || ch < h / 3) return source
        return Bitmap.createBitmap(source, cropRect.left, cropRect.top, cw, ch)
    }

    private fun createCache(budgetMb: Int): LruCache<String, Bitmap> {
        val maxKb = (budgetMb.coerceIn(16, 256) * 1024)
        return object : LruCache<String, Bitmap>(maxKb) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return (value.allocationByteCount / 1024).coerceAtLeast(1)
            }
        }
    }
}
