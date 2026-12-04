package com.example.comicflow.imaging

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.example.comicflow.core.model.DisplayFilterConfig
import kotlin.math.pow
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect

/**
 * Non-destructive real-time eye comfort & dark-room rendering pipeline.
 * Uses GPU AGSL RuntimeShader on Android 13+ (API 33+) for per-pixel gamma and
 * smooth smart white-panel dimming without banding or halos, and GPU ColorMatrix
 * + LUT fallback on older Android versions.
 */
object DisplayFilterEngine {

    private const val AGSL_DISPLAY_SHADER = """
        uniform shader inputShader;
        uniform float brightness;
        uniform float exposure;
        uniform float lightness;
        uniform float gammaVal;
        uniform float contrast;
        uniform float saturation;
        uniform float warmth;
        uniform float whitePoint;
        uniform float blackOverlay;
        uniform float smartWhiteEnabled;
        uniform float smartWhiteThreshold;
        uniform float smartWhiteIntensity;
        uniform float4 tintColor;
        uniform float tintOpacity;

        half4 main(float2 coord) {
            half4 src = inputShader.eval(coord);
            float3 rgb = float3(src.rgb);

            // Exposure (2^EV)
            rgb *= exp2(exposure);

            // Brightness & Lightness
            rgb += float3(brightness + lightness);

            // Contrast around mid-grey 0.5
            rgb = (rgb - 0.5) * contrast + 0.5;
            rgb = clamp(rgb, 0.0, 1.0);

            // Gamma curve
            rgb = pow(max(rgb, float3(0.0001)), float3(gammaVal));

            // Saturation
            float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
            rgb = mix(float3(luma), rgb, saturation);

            // Warmth / Colour temperature (warm shifts R+, G+mild, B-)
            rgb.r *= (1.0 + warmth * 0.14);
            rgb.g *= (1.0 + warmth * 0.03);
            rgb.b *= (1.0 - warmth * 0.18);

            // Smart White-Panel Dimming: smoothly attenuates bright paper regions
            // while preserving dark ink lines and rich colored illustrations.
            if (smartWhiteEnabled > 0.5) {
                float minChannel = min(rgb.r, min(rgb.g, rgb.b));
                float maxChannel = max(rgb.r, max(rgb.g, rgb.b));
                float chroma = maxChannel - minChannel;
                float paperLuma = dot(rgb, float3(0.299, 0.587, 0.114));
                float brightMask = smoothstep(smartWhiteThreshold - 0.12, smartWhiteThreshold + 0.04, paperLuma);
                // Protect saturated colored art slightly more than neutral white paper
                float neutralWeight = 1.0 - smoothstep(0.08, 0.45, chroma) * 0.45;
                float dimAmount = brightMask * neutralWeight * smartWhiteIntensity;
                rgb *= (1.0 - dimAmount);
            }

            // Global White-Point intensity cap
            rgb *= whitePoint;

            // Optional custom colour tint
            if (tintOpacity > 0.001) {
                rgb = mix(rgb, tintColor.rgb, tintOpacity);
            }

            // Translucent black dimming overlay
            rgb *= (1.0 - blackOverlay);

            rgb = clamp(rgb, 0.0, 1.0);
            return half4(rgb, src.a);
        }
    """

    fun buildComposeColorFilter(config: DisplayFilterConfig): ColorFilter? {
        if (config.isIdentity) return null
        val matrix = buildColorMatrix(config)
        return ColorFilter.colorMatrix(ComposeColorMatrix(matrix.array))
    }

    fun buildColorMatrix(config: DisplayFilterConfig): ColorMatrix {
        val result = ColorMatrix()

        // 1. Exposure + White-point + Black overlay combined linear gain
        val exposureGain = 2.0f.pow(config.exposure)
        val whiteGain = config.whitePointIntensity
        val overlayGain = (1f - config.blackOverlayOpacity).coerceIn(0.1f, 1f)
        val totalGain = exposureGain * whiteGain * overlayGain

        // 2. Warmth channel multipliers
        val rWarm = (1f + config.warmth * 0.14f).coerceIn(0.5f, 1.4f)
        val gWarm = (1f + config.warmth * 0.03f).coerceIn(0.7f, 1.2f)
        val bWarm = (1f - config.warmth * 0.18f).coerceIn(0.4f, 1.4f)

        // 3. Contrast & Brightness/Lightness
        val c = config.contrast
        val shift = ((config.brightness + config.lightness) * 255f) + (1f - c) * 127.5f

        val toneMatrix = ColorMatrix(
            floatArrayOf(
                c * totalGain * rWarm, 0f, 0f, 0f, shift * totalGain * rWarm,
                0f, c * totalGain * gWarm, 0f, 0f, shift * totalGain * gWarm,
                0f, 0f, c * totalGain * bWarm, 0f, shift * totalGain * bWarm,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(toneMatrix)

        // 4. Saturation
        if (config.saturation != 1f) {
            val sat = ColorMatrix().apply { setSaturation(config.saturation) }
            result.preConcat(sat)
        }

        // 5. Custom tint mix
        if (config.tintOpacity > 0.005f && config.tintColorHex != 0L) {
            val tr = ((config.tintColorHex shr 16) and 0xFF).toFloat()
            val tg = ((config.tintColorHex shr 8) and 0xFF).toFloat()
            val tb = (config.tintColorHex and 0xFF).toFloat()
            val t = config.tintOpacity.coerceIn(0f, 0.5f)
            val inv = 1f - t
            val tintMat = ColorMatrix(
                floatArrayOf(
                    inv, 0f, 0f, 0f, tr * t,
                    0f, inv, 0f, 0f, tg * t,
                    0f, 0f, inv, 0f, tb * t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            result.postConcat(tintMat)
        }

        return result
    }

    fun buildGpuRenderEffect(config: DisplayFilterConfig, useGpuShader: Boolean): ComposeRenderEffect? {
        if (!useGpuShader || config.isIdentity) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return try {
            createAgslRenderEffect(config).asComposeRenderEffect()
        } catch (_: Throwable) {
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun createAgslRenderEffect(config: DisplayFilterConfig): RenderEffect {
        val shader = RuntimeShader(AGSL_DISPLAY_SHADER)
        shader.setFloatUniform("brightness", config.brightness)
        shader.setFloatUniform("exposure", config.exposure)
        shader.setFloatUniform("lightness", config.lightness)
        shader.setFloatUniform("gammaVal", config.gamma.coerceIn(0.4f, 2.5f))
        shader.setFloatUniform("contrast", config.contrast)
        shader.setFloatUniform("saturation", config.saturation)
        shader.setFloatUniform("warmth", config.warmth)
        shader.setFloatUniform("whitePoint", config.whitePointIntensity)
        shader.setFloatUniform("blackOverlay", config.blackOverlayOpacity)
        shader.setFloatUniform("smartWhiteEnabled", if (config.smartWhiteDimmingEnabled) 1f else 0f)
        shader.setFloatUniform("smartWhiteThreshold", config.smartWhiteThreshold)
        shader.setFloatUniform("smartWhiteIntensity", config.smartWhiteIntensity)
        val tr = ((config.tintColorHex shr 16) and 0xFF) / 255f
        val tg = ((config.tintColorHex shr 8) and 0xFF) / 255f
        val tb = (config.tintColorHex and 0xFF) / 255f
        shader.setFloatUniform("tintColor", tr, tg, tb, 1f)
        shader.setFloatUniform("tintOpacity", config.tintOpacity)
        return RenderEffect.createRuntimeShaderEffect(shader, "inputShader")
    }

    /**
     * Software preview helper for API < 33 before/after Smart White-Panel Dimming & Gamma previews.
     */
    fun applyPreviewSoftwareFilter(source: Bitmap, config: DisplayFilterConfig): Bitmap {
        if (config.isIdentity) return source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val expGain = 2.0f.pow(config.exposure)
        val rWarm = 1f + config.warmth * 0.14f
        val gWarm = 1f + config.warmth * 0.03f
        val bWarm = 1f - config.warmth * 0.18f
        val tr = ((config.tintColorHex shr 16) and 0xFF) / 255f
        val tg = ((config.tintColorHex shr 8) and 0xFF) / 255f
        val tb = (config.tintColorHex and 0xFF) / 255f
        val tintOp = config.tintOpacity.coerceIn(0f, 0.5f)
        val overlayGain = (1f - config.blackOverlayOpacity).coerceIn(0f, 1f)

        for (i in pixels.indices) {
            val p = pixels[i]
            val a = (p ushr 24) and 0xFF
            var r = ((p ushr 16) and 0xFF) / 255f
            var g = ((p ushr 8) and 0xFF) / 255f
            var b = (p and 0xFF) / 255f

            r = (r * expGain + config.brightness + config.lightness)
            g = (g * expGain + config.brightness + config.lightness)
            b = (b * expGain + config.brightness + config.lightness)

            r = ((r - 0.5f) * config.contrast + 0.5f).coerceIn(0f, 1f)
            g = ((g - 0.5f) * config.contrast + 0.5f).coerceIn(0f, 1f)
            b = ((b - 0.5f) * config.contrast + 0.5f).coerceIn(0f, 1f)

            if (config.gamma != 1f) {
                r = r.coerceAtLeast(0.0001f).pow(config.gamma)
                g = g.coerceAtLeast(0.0001f).pow(config.gamma)
                b = b.coerceAtLeast(0.0001f).pow(config.gamma)
            }

            if (config.saturation != 1f) {
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                r = luma + (r - luma) * config.saturation
                g = luma + (g - luma) * config.saturation
                b = luma + (b - luma) * config.saturation
            }

            r *= rWarm
            g *= gWarm
            b *= bWarm

            if (config.smartWhiteDimmingEnabled) {
                val minC = minOf(r, g, b)
                val maxC = maxOf(r, g, b)
                val chroma = maxC - minC
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val edge0 = config.smartWhiteThreshold - 0.12f
                val edge1 = config.smartWhiteThreshold + 0.04f
                val t = ((luma - edge0) / (edge1 - edge0).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                val smooth = t * t * (3f - 2f * t)
                val chromaT = ((chroma - 0.08f) / 0.37f).coerceIn(0f, 1f)
                val neutralWeight = 1f - (chromaT * chromaT * (3f - 2f * chromaT)) * 0.45f
                val dim = smooth * neutralWeight * config.smartWhiteIntensity
                val factor = 1f - dim
                r *= factor
                g *= factor
                b *= factor
            }

            r *= config.whitePointIntensity
            g *= config.whitePointIntensity
            b *= config.whitePointIntensity

            if (tintOp > 0.001f) {
                r = r * (1f - tintOp) + tr * tintOp
                g = g * (1f - tintOp) + tg * tintOp
                b = b * (1f - tintOp) + tb * tintOp
            }

            r = (r * overlayGain * 255f).toInt().coerceIn(0, 255) / 255f
            g = (g * overlayGain * 255f).toInt().coerceIn(0, 255) / 255f
            b = (b * overlayGain * 255f).toInt().coerceIn(0, 255) / 255f

            val ri = (r * 255f).toInt().coerceIn(0, 255)
            val gi = (g * 255f).toInt().coerceIn(0, 255)
            val bi = (b * 255f).toInt().coerceIn(0, 255)
            pixels[i] = (a shl 24) or (ri shl 16) or (gi shl 8) or bi
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }
}
