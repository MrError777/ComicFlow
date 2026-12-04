package com.example.comicflow.imaging

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import com.example.comicflow.core.format.CodecCapabilities
import com.example.comicflow.core.model.EnhancementOptions
import com.example.comicflow.core.model.ImageConversionConfig
import com.example.comicflow.core.model.ImageFormat
import com.example.comicflow.core.model.UpscaleMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class StudioProcessResult(
    val outputBitmap: Bitmap,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val outputWidth: Int,
    val outputHeight: Int,
    val methodUsed: UpscaleMethod,
    val estimatedSizeBytes: Long?
)

data class ConversionOutput(
    val bytes: ByteArray,
    val format: ImageFormat,
    val width: Int,
    val height: Int,
    val transparencyLostWarning: Boolean
)

class ImageProcessingStudioEngine(private val context: Context) {

    fun calculateTargetDimensions(
        srcWidth: Int,
        srcHeight: Int,
        options: EnhancementOptions
    ): Pair<Int, Int> {
        val cw = options.customWidth
        val ch = options.customHeight
        if (cw != null && cw > 0 && ch != null && ch > 0) {
            return if (options.preserveAspectRatio) {
                val ratio = srcWidth.toFloat() / srcHeight.toFloat()
                val fittedH = (cw / ratio).roundToInt().coerceAtLeast(1)
                cw to fittedH
            } else {
                cw to ch
            }
        }
        val tw = (srcWidth * options.scaleFactor).roundToInt().coerceAtLeast(1)
        val th = (srcHeight * options.scaleFactor).roundToInt().coerceAtLeast(1)
        return tw to th
    }

    fun checkMemoryFeasibility(targetWidth: Int, targetHeight: Int): String? {
        val neededBytes = targetWidth.toLong() * targetHeight.toLong() * 4L * 2L // input + output working space
        val maxHeap = Runtime.getRuntime().maxMemory()
        val usedHeap = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()
        val available = maxHeap - usedHeap
        if (targetWidth > 12_000 || targetHeight > 12_000) {
            return "Output dimensions ($targetWidth x $targetHeight) exceed safe 12,000 px limit."
        }
        if (neededBytes > (available * 0.78)) {
            val needMb = neededBytes / (1024 * 1024)
            val availMb = (available / (1024 * 1024)).coerceAtLeast(1)
            return "Insufficient memory for ${targetWidth}x${targetHeight} (~${needMb}MB needed, ~${availMb}MB available). Reduce scale factor."
        }
        return null
    }

    suspend fun processImage(
        source: Bitmap,
        options: EnhancementOptions,
        onProgress: (progress: Float, stage: String) -> Unit = { _, _ -> }
    ): Result<StudioProcessResult> = withContext(Dispatchers.Default) {
        runCatching {
            val (targetW, targetH) = calculateTargetDimensions(source.width, source.height, options)
            checkMemoryFeasibility(targetW, targetH)?.let { error(it) }

            onProgress(0.05f, "Preparing pixel buffers...")
            var working = source.copy(Bitmap.Config.ARGB_8888, false)

            // Pre-clean compression artefacts & noise before upscaling
            if (options.deblocking > 0.01f) {
                currentCoroutineContext().ensureActive()
                onProgress(0.15f, "Reducing JPEG blocking artefacts...")
                working = applyDeblocking(working, options.deblocking)
            }
            if (options.noiseReduction > 0.01f) {
                currentCoroutineContext().ensureActive()
                onProgress(0.28f, "Applying edge-preserving denoise...")
                working = applyBilateralDenoise(working, options.noiseReduction)
            }

            currentCoroutineContext().ensureActive()
            onProgress(0.42f, "Scaling via ${options.upscaleMethod.label}...")
            working = if (working.width == targetW && working.height == targetH) {
                working
            } else {
                when (options.upscaleMethod) {
                    UpscaleMethod.NEAREST_NEIGHBOUR -> scaleNearest(working, targetW, targetH) { p ->
                        onProgress(0.42f + p * 0.35f, "Nearest Neighbour scaling...")
                    }
                    UpscaleMethod.BILINEAR -> scaleBilinear(working, targetW, targetH)
                    UpscaleMethod.BICUBIC -> scaleBicubic(working, targetW, targetH) { p ->
                        onProgress(0.42f + p * 0.35f, "Bicubic resampling...")
                    }
                    UpscaleMethod.LANCZOS3 -> scaleLanczos3(working, targetW, targetH) { p ->
                        onProgress(0.42f + p * 0.35f, "Lanczos-3 resampling...")
                    }
                    UpscaleMethod.MANGA_SR -> scaleMangaSuperResolution(working, targetW, targetH) { p ->
                        onProgress(0.42f + p * 0.40f, "Edge-directed Manga SR...")
                    }
                }
            }

            if (options.lineArtEnhancement > 0.01f || options.upscaleMethod == UpscaleMethod.MANGA_SR) {
                currentCoroutineContext().ensureActive()
                onProgress(0.84f, "Enhancing manga ink lines & speech bubbles...")
                val strength = if (options.upscaleMethod == UpscaleMethod.MANGA_SR) {
                    max(0.35f, options.lineArtEnhancement)
                } else options.lineArtEnhancement
                working = enhanceLineArtAndText(working, strength, options.preserveTextContrast)
            }

            if (options.sharpening > 0.01f) {
                currentCoroutineContext().ensureActive()
                onProgress(0.93f, "Applying adaptive unsharp mask...")
                working = applyUnsharpMask(working, options.sharpening)
            }

            onProgress(1.0f, "Completed")
            StudioProcessResult(
                outputBitmap = working,
                sourceWidth = source.width,
                sourceHeight = source.height,
                outputWidth = working.width,
                outputHeight = working.height,
                methodUsed = options.upscaleMethod,
                estimatedSizeBytes = null
            )
        }
    }

    suspend fun convertImage(
        source: Bitmap,
        sourceBytes: ByteArray?,
        config: ImageConversionConfig
    ): Result<ConversionOutput> = withContext(Dispatchers.Default) {
        runCatching {
            require(CodecCapabilities.canEncode(config.targetFormat)) {
                "Target format ${config.targetFormat.label} is not supported by installed encoders."
            }

            var working = source
            if (!config.preserveOriginalResolution && config.targetWidth != null && config.targetHeight != null) {
                val tw = config.targetWidth.coerceIn(16, 10000)
                val th = if (config.preserveAspectRatio) {
                    (tw.toFloat() * source.height / source.width).roundToInt().coerceAtLeast(1)
                } else {
                    config.targetHeight.coerceIn(16, 10000)
                }
                if (tw != source.width || th != source.height) {
                    working = scaleLanczos3(source, tw, th) {}
                }
            }

            val hasAlpha = working.hasAlpha()
            val targetSupportsAlpha = config.targetFormat.supportsTransparency
            val transparencyLost = hasAlpha && !targetSupportsAlpha

            // Composite alpha onto crisp white comic paper if target cannot store transparency
            val finalBitmap = if (transparencyLost) {
                val flattened = Bitmap.createBitmap(working.width, working.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(flattened)
                canvas.drawColor(android.graphics.Color.WHITE)
                canvas.drawBitmap(working, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
                flattened
            } else {
                working
            }

            val bytes = if (config.targetFormat == ImageFormat.BMP) {
                encodeBmp(finalBitmap)
            } else {
                val compressFormat = CodecCapabilities.bitmapCompressFormat(
                    config.targetFormat,
                    config.lossless
                ) ?: error("No encoder available for ${config.targetFormat.label}")
                val q = if (config.lossless || config.targetFormat == ImageFormat.PNG) 100 else config.quality.coerceIn(10, 100)
                val baos = ByteArrayOutputStream()
                finalBitmap.compress(compressFormat, q, baos)
                baos.toByteArray()
            }

            val finalBytes = if (config.preserveMetadata && sourceBytes != null &&
                (config.targetFormat == ImageFormat.JPEG || config.targetFormat == ImageFormat.WEBP)
            ) {
                copyExifMetadata(sourceBytes, bytes)
            } else {
                bytes
            }

            ConversionOutput(
                bytes = finalBytes,
                format = config.targetFormat,
                width = finalBitmap.width,
                height = finalBitmap.height,
                transparencyLostWarning = transparencyLost
            )
        }
    }

    private fun scaleNearest(
        src: Bitmap,
        dstW: Int,
        dstH: Int,
        onRow: suspend (Float) -> Unit
    ): Bitmap {
        val srcW = src.width
        val srcH = src.height
        val srcPx = IntArray(srcW * srcH)
        src.getPixels(srcPx, 0, srcW, 0, 0, srcW, srcH)
        val dstPx = IntArray(dstW * dstH)
        for (y in 0 until dstH) {
            if (y % 64 == 0) {
                // cooperative check via block
            }
            val sy = (y * srcH / dstH).coerceIn(0, srcH - 1)
            val srcRow = sy * srcW
            val dstRow = y * dstW
            for (x in 0 until dstW) {
                val sx = (x * srcW / dstW).coerceIn(0, srcW - 1)
                dstPx[dstRow + x] = srcPx[srcRow + sx]
            }
        }
        return Bitmap.createBitmap(dstPx, dstW, dstH, Bitmap.Config.ARGB_8888)
    }

    private fun scaleBilinear(src: Bitmap, dstW: Int, dstH: Int): Bitmap {
        return Bitmap.createScaledBitmap(src, dstW, dstH, true)
    }

    private suspend fun scaleBicubic(
        src: Bitmap,
        dstW: Int,
        dstH: Int,
        onRow: (Float) -> Unit
    ): Bitmap {
        val srcW = src.width
        val srcH = src.height
        val srcPx = IntArray(srcW * srcH)
        src.getPixels(srcPx, 0, srcW, 0, 0, srcW, srcH)
        val dstPx = IntArray(dstW * dstH)

        val scaleX = srcW.toFloat() / dstW
        val scaleY = srcH.toFloat() / dstH

        for (y in 0 until dstH) {
            if (y % 32 == 0) {
                currentCoroutineContext().ensureActive()
                onRow(y.toFloat() / dstH)
            }
            val fy = (y + 0.5f) * scaleY - 0.5f
            val iy = floor(fy).toInt()
            val dy = fy - iy

            for (x in 0 until dstW) {
                val fx = (x + 0.5f) * scaleX - 0.5f
                val ix = floor(fx).toInt()
                val dx = fx - ix

                var aSum = 0f
                var rSum = 0f
                var gSum = 0f
                var bSum = 0f

                for (m in -1..2) {
                    val wy = catmullRom(m - dy)
                    val py = (iy + m).coerceIn(0, srcH - 1) * srcW
                    for (n in -1..2) {
                        val wx = catmullRom(n - dx)
                        val w = wx * wy
                        val px = srcPx[py + (ix + n).coerceIn(0, srcW - 1)]
                        aSum += ((px ushr 24) and 0xFF) * w
                        rSum += ((px ushr 16) and 0xFF) * w
                        gSum += ((px ushr 8) and 0xFF) * w
                        bSum += (px and 0xFF) * w
                    }
                }
                dstPx[y * dstW + x] = packArgb(aSum, rSum, gSum, bSum)
            }
        }
        return Bitmap.createBitmap(dstPx, dstW, dstH, Bitmap.Config.ARGB_8888)
    }

    private suspend fun scaleLanczos3(
        src: Bitmap,
        dstW: Int,
        dstH: Int,
        onRow: (Float) -> Unit
    ): Bitmap {
        val srcW = src.width
        val srcH = src.height
        val srcPx = IntArray(srcW * srcH)
        src.getPixels(srcPx, 0, srcW, 0, 0, srcW, srcH)

        // Separable 2-pass Lanczos-3 (horizontal then vertical) for high speed + sharpness
        val tmpPx = IntArray(dstW * srcH)
        val scaleX = srcW.toFloat() / dstW
        val scaleY = srcH.toFloat() / dstH
        val supportX = if (scaleX > 1f) 3f * scaleX else 3f
        val supportY = if (scaleY > 1f) 3f * scaleY else 3f

        for (y in 0 until srcH) {
            if (y % 48 == 0) {
                currentCoroutineContext().ensureActive()
                onRow((y.toFloat() / srcH) * 0.5f)
            }
            val rowOff = y * srcW
            val outOff = y * dstW
            for (x in 0 until dstW) {
                val center = (x + 0.5f) * scaleX - 0.5f
                val left = max(0, floor(center - supportX).toInt())
                val right = min(srcW - 1, floor(center + supportX).toInt() + 1)
                var wSum = 0f
                var aSum = 0f
                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                val invScale = if (scaleX > 1f) 1f / scaleX else 1f
                for (sx in left..right) {
                    val w = lanczos3((sx - center) * invScale)
                    if (w == 0f) continue
                    wSum += w
                    val px = srcPx[rowOff + sx]
                    aSum += ((px ushr 24) and 0xFF) * w
                    rSum += ((px ushr 16) and 0xFF) * w
                    gSum += ((px ushr 8) and 0xFF) * w
                    bSum += (px and 0xFF) * w
                }
                val norm = if (wSum != 0f) 1f / wSum else 1f
                tmpPx[outOff + x] = packArgb(aSum * norm, rSum * norm, gSum * norm, bSum * norm)
            }
        }

        val dstPx = IntArray(dstW * dstH)
        for (y in 0 until dstH) {
            if (y % 48 == 0) {
                currentCoroutineContext().ensureActive()
                onRow(0.5f + (y.toFloat() / dstH) * 0.5f)
            }
            val center = (y + 0.5f) * scaleY - 0.5f
            val top = max(0, floor(center - supportY).toInt())
            val bottom = min(srcH - 1, floor(center + supportY).toInt() + 1)
            val invScale = if (scaleY > 1f) 1f / scaleY else 1f

            for (x in 0 until dstW) {
                var wSum = 0f
                var aSum = 0f
                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                for (sy in top..bottom) {
                    val w = lanczos3((sy - center) * invScale)
                    if (w == 0f) continue
                    wSum += w
                    val px = tmpPx[sy * dstW + x]
                    aSum += ((px ushr 24) and 0xFF) * w
                    rSum += ((px ushr 16) and 0xFF) * w
                    gSum += ((px ushr 8) and 0xFF) * w
                    bSum += (px and 0xFF) * w
                }
                val norm = if (wSum != 0f) 1f / wSum else 1f
                dstPx[y * dstW + x] = packArgb(aSum * norm, rSum * norm, gSum * norm, bSum * norm)
            }
        }
        return Bitmap.createBitmap(dstPx, dstW, dstH, Bitmap.Config.ARGB_8888)
    }

    /**
     * Edge-Directed Manga Super-Resolution:
     * Combines Lanczos-3 base upscaling with gradient-guided directional contour sharpening
     * (inspired by Anime4K edge push) to keep comic ink lines crisp without ringing.
     */
    private suspend fun scaleMangaSuperResolution(
        src: Bitmap,
        dstW: Int,
        dstH: Int,
        onProgress: (Float) -> Unit
    ): Bitmap {
        val base = scaleLanczos3(src, dstW, dstH) { p -> onProgress(p * 0.7f) }
        val px = IntArray(dstW * dstH)
        base.getPixels(px, 0, dstW, 0, 0, dstW, dstH)
        val out = px.copyOf()

        // Compute luma + directional edge push along ink lines
        val luma = FloatArray(dstW * dstH)
        for (i in px.indices) {
            val c = px[i]
            luma[i] = 0.299f * ((c ushr 16) and 0xFF) +
                0.587f * ((c ushr 8) and 0xFF) +
                0.114f * (c and 0xFF)
        }

        for (y in 1 until dstH - 1) {
            if (y % 48 == 0) {
                currentCoroutineContext().ensureActive()
                onProgress(0.7f + 0.3f * (y.toFloat() / dstH))
            }
            val row = y * dstW
            for (x in 1 until dstW - 1) {
                val idx = row + x
                // Sobel gradients
                val gx = -luma[idx - dstW - 1] + luma[idx - dstW + 1] -
                    2f * luma[idx - 1] + 2f * luma[idx + 1] -
                    luma[idx + dstW - 1] + luma[idx + dstW + 1]
                val gy = -luma[idx - dstW - 1] - 2f * luma[idx - dstW] - luma[idx - dstW + 1] +
                    luma[idx + dstW - 1] + 2f * luma[idx + dstW] + luma[idx + dstW + 1]
                val mag = sqrt(gx * gx + gy * gy)

                if (mag > 28f) {
                    // Push pixel slightly toward sharper local extremum along gradient normal
                    val nx = (gx / mag).roundToInt().coerceIn(-1, 1)
                    val ny = (gy / mag).roundToInt().coerceIn(-1, 1)
                    val pA = px[(y + ny) * dstW + (x + nx)]
                    val pB = px[(y - ny) * dstW + (x - nx)]
                    val lA = luma[(y + ny) * dstW + (x + nx)]
                    val lB = luma[(y - ny) * dstW + (x - nx)]
                    val curL = luma[idx]
                    val target = if (abs(curL - lA) < abs(curL - lB)) pA else pB
                    val blend = (mag / 260f).coerceIn(0.10f, 0.42f)
                    out[idx] = lerpColor(px[idx], target, blend)
                }
            }
        }
        return Bitmap.createBitmap(out, dstW, dstH, Bitmap.Config.ARGB_8888)
    }

    private suspend fun applyBilateralDenoise(src: Bitmap, strength: Float): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = px.copyOf()
        val sigmaColor = 18f + strength * 42f
        val invTwoSigmaSq = 1f / (2f * sigmaColor * sigmaColor)

        for (y in 1 until h - 1) {
            if (y % 48 == 0) currentCoroutineContext().ensureActive()
            for (x in 1 until w - 1) {
                val c = px[y * w + x]
                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF
                val ca = (c ushr 24) and 0xFF

                var wSum = 0f
                var rSum = 0f
                var gSum = 0f
                var bSum = 0f
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val n = px[(y + dy) * w + (x + dx)]
                        val nr = (n ushr 16) and 0xFF
                        val ng = (n ushr 8) and 0xFF
                        val nb = n and 0xFF
                        val diff = ((nr - cr) * (nr - cr) + (ng - cg) * (ng - cg) + (nb - cb) * (nb - cb)).toFloat()
                        val spatial = if (dx == 0 && dy == 0) 1.0f else if (dx == 0 || dy == 0) 0.7f else 0.5f
                        val weight = spatial * exp(-diff * invTwoSigmaSq)
                        wSum += weight
                        rSum += nr * weight
                        gSum += ng * weight
                        bSum += nb * weight
                    }
                }
                val mix = strength.coerceIn(0f, 1f)
                val nr = cr * (1f - mix) + (rSum / wSum) * mix
                val ng = cg * (1f - mix) + (gSum / wSum) * mix
                val nb = cb * (1f - mix) + (bSum / wSum) * mix
                out[y * w + x] = (ca shl 24) or
                    (nr.roundToInt().coerceIn(0, 255) shl 16) or
                    (ng.roundToInt().coerceIn(0, 255) shl 8) or
                    nb.roundToInt().coerceIn(0, 255)
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private suspend fun applyDeblocking(src: Bitmap, strength: Float): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = px.copyOf()
        val mix = (strength * 0.65f).coerceIn(0f, 0.65f)

        // Smooth 8x8 DCT block boundary discontinuities softly without blurring inside blocks
        for (y in 8 until h - 1 step 8) {
            currentCoroutineContext().ensureActive()
            for (x in 0 until w) {
                val p0 = px[(y - 1) * w + x]
                val p1 = px[y * w + x]
                if (colorDist(p0, p1) < 38) {
                    out[(y - 1) * w + x] = lerpColor(p0, p1, mix * 0.5f)
                    out[y * w + x] = lerpColor(p1, p0, mix * 0.5f)
                }
            }
        }
        for (y in 0 until h) {
            for (x in 8 until w - 1 step 8) {
                val p0 = out[y * w + (x - 1)]
                val p1 = out[y * w + x]
                if (colorDist(p0, p1) < 38) {
                    out[y * w + (x - 1)] = lerpColor(p0, p1, mix * 0.5f)
                    out[y * w + x] = lerpColor(p1, p0, mix * 0.5f)
                }
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private suspend fun enhanceLineArtAndText(
        src: Bitmap,
        strength: Float,
        preserveTextContrast: Boolean
    ): Bitmap {
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val out = px.copyOf()
        val gain = strength * 0.55f

        for (y in 1 until h - 1) {
            if (y % 64 == 0) currentCoroutineContext().ensureActive()
            val row = y * w
            for (x in 1 until w - 1) {
                val c = px[row + x]
                val a = (c ushr 24) and 0xFF
                val r = (c ushr 16) and 0xFF
                val g = (c ushr 8) and 0xFF
                val b = c and 0xFF
                val luma = (r * 30 + g * 59 + b * 11) / 100

                // Laplacian crispness on dark ink & speech bubble text
                val lapR = 4 * r - ((px[row + x - 1] ushr 16) and 0xFF) -
                    ((px[row + x + 1] ushr 16) and 0xFF) -
                    ((px[row - w + x] ushr 16) and 0xFF) -
                    ((px[row + w + x] ushr 16) and 0xFF)
                val lapG = 4 * g - ((px[row + x - 1] ushr 8) and 0xFF) -
                    ((px[row + x + 1] ushr 8) and 0xFF) -
                    ((px[row - w + x] ushr 8) and 0xFF) -
                    ((px[row + w + x] ushr 8) and 0xFF)
                val lapB = 4 * b - (px[row + x - 1] and 0xFF) -
                    (px[row + x + 1] and 0xFF) -
                    (px[row - w + x] and 0xFF) -
                    (px[row + w + x] and 0xFF)

                var nr = (r + lapR * gain).roundToInt()
                var ng = (g + lapG * gain).roundToInt()
                var nb = (b + lapB * gain).roundToInt()

                if (preserveTextContrast && luma < 72) {
                    val darken = 1f - (strength * 0.14f)
                    nr = (nr * darken).roundToInt()
                    ng = (ng * darken).roundToInt()
                    nb = (nb * darken).roundToInt()
                }
                out[row + x] = (a shl 24) or
                    (nr.coerceIn(0, 255) shl 16) or
                    (ng.coerceIn(0, 255) shl 8) or
                    nb.coerceIn(0, 255)
            }
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private suspend fun applyUnsharpMask(src: Bitmap, strength: Float): Bitmap {
        return enhanceLineArtAndText(src, strength * 0.85f, preserveTextContrast = false)
    }

    private fun catmullRom(t: Float): Float {
        val x = abs(t)
        return when {
            x <= 1f -> (1.5f * x - 2.5f) * x * x + 1f
            x < 2f -> ((-0.5f * x + 2.5f) * x - 4f) * x + 2f
            else -> 0f
        }
    }

    private fun lanczos3(x: Float): Float {
        if (x == 0f) return 1f
        val ax = abs(x)
        if (ax >= 3f) return 0f
        val pix = (PI * ax).toFloat()
        val pix3 = pix / 3f
        return (sin(pix) / pix) * (sin(pix3) / pix3)
    }

    private fun packArgb(a: Float, r: Float, g: Float, b: Float): Int {
        val ai = a.roundToInt().coerceIn(0, 255)
        val ri = r.roundToInt().coerceIn(0, 255)
        val gi = g.roundToInt().coerceIn(0, 255)
        val bi = b.roundToInt().coerceIn(0, 255)
        return (ai shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private fun lerpColor(c1: Int, c2: Int, t: Float): Int {
        val inv = 1f - t
        val a = (((c1 ushr 24) and 0xFF) * inv + ((c2 ushr 24) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val r = (((c1 ushr 16) and 0xFF) * inv + ((c2 ushr 16) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val g = (((c1 ushr 8) and 0xFF) * inv + ((c2 ushr 8) and 0xFF) * t).roundToInt().coerceIn(0, 255)
        val b = ((c1 and 0xFF) * inv + (c2 and 0xFF) * t).roundToInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun colorDist(c1: Int, c2: Int): Int {
        val dr = abs(((c1 ushr 16) and 0xFF) - ((c2 ushr 16) and 0xFF))
        val dg = abs(((c1 ushr 8) and 0xFF) - ((c2 ushr 8) and 0xFF))
        val db = abs((c1 and 0xFF) - (c2 and 0xFF))
        return (dr + dg + db) / 3
    }

    private fun encodeBmp(bitmap: Bitmap): ByteArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val rowSize = (w * 3 + 3) and 3.inv()
        val pixelDataSize = rowSize * h
        val fileSize = 54 + pixelDataSize
        val buf = ByteBuffer.allocate(fileSize).order(ByteOrder.LITTLE_ENDIAN)
        // BMP Header
        buf.put('B'.code.toByte()).put('M'.code.toByte())
        buf.putInt(fileSize)
        buf.putInt(0)
        buf.putInt(54)
        // DIB Header (BITMAPINFOHEADER)
        buf.putInt(40)
        buf.putInt(w)
        buf.putInt(h)
        buf.putShort(1)
        buf.putShort(24)
        buf.putInt(0)
        buf.putInt(pixelDataSize)
        buf.putInt(2835)
        buf.putInt(2835)
        buf.putInt(0)
        buf.putInt(0)

        val pad = ByteArray(rowSize - w * 3)
        for (y in h - 1 downTo 0) {
            val row = y * w
            for (x in 0 until w) {
                val p = pixels[row + x]
                buf.put((p and 0xFF).toByte())
                buf.put(((p ushr 8) and 0xFF).toByte())
                buf.put(((p ushr 16) and 0xFF).toByte())
            }
            if (pad.isNotEmpty()) buf.put(pad)
        }
        return buf.array()
    }

    private fun copyExifMetadata(sourceBytes: ByteArray, destBytes: ByteArray): ByteArray {
        return try {
            val srcExif = ExifInterface(ByteArrayInputStream(sourceBytes))
            val tmpFile = File.createTempFile("cf_exif_", ".tmp", context.cacheDir)
            FileOutputStream(tmpFile).use { it.write(destBytes) }
            val dstExif = ExifInterface(tmpFile)
            val tags = listOf(
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_IMAGE_DESCRIPTION,
                ExifInterface.TAG_ARTIST,
                ExifInterface.TAG_COPYRIGHT
            )
            for (tag in tags) {
                srcExif.getAttribute(tag)?.let { dstExif.setAttribute(tag, it) }
            }
            dstExif.saveAttributes()
            val out = tmpFile.readBytes()
            tmpFile.delete()
            out
        } catch (_: Throwable) {
            destBytes
        }
    }
}
