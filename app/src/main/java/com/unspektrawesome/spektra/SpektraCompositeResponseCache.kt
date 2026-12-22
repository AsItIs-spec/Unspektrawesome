package com.unspektrawesome.spektra

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.LinkedHashMap

/**
 * Bakes a neutral grayscale chart through the same native Spektra renderer used for image
 * development. The cached curve is output luminance versus linear Rec.709 input luminance.
 */
internal object SpektraCompositeResponseCache {
    private const val SAMPLE_COUNT = DynamicRangeMath.CLASSIC_DR_V3_RESPONSE_SAMPLES
    private const val MAX_INPUT = DynamicRangeMath.CLASSIC_DR_V3_RESPONSE_MAX
    private const val BYTES_PER_PIXEL = 8
    private const val INPUT_LINEAR_REC709 = 15

    private val lock = Any()
    private var responseKey: String? = null
    private var attemptedKey: String? = null
    private var attemptedAtNanos = 0L
    private var response: DynamicRangeMath.NeutralCompositeResponseLut? = null
    private val placementCache = object : LinkedHashMap<String, FloatArray>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?): Boolean = size > 8
    }
    private val postFilmPlacementCache = object : LinkedHashMap<String, FloatArray>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?): Boolean = size > 8
    }

    fun placement(params: SpektraFilmParams, gain: Double): FloatArray? = synchronized(lock) {
        if (!params.enabled || !gain.isFinite() || gain <= 1.0) return@synchronized null
        val (key, neutral) = responseFor(params)
        neutral ?: return@synchronized null
        val gainKey = "$key:${java.lang.Double.doubleToLongBits(gain)}"
        placementCache[gainKey]?.let { return@synchronized it }
        neutral.compensatedPlacement(gain).also { placementCache[gainKey] = it }
    }

    /** Output-domain tone map for DR recovery performed in Spektra's film-exposure stage. */
    fun postFilmPlacement(params: SpektraFilmParams, gain: Double): FloatArray? = synchronized(lock) {
        if (!params.enabled || !gain.isFinite() || gain <= 1.0) return@synchronized null
        val (key, neutral) = responseFor(params)
        val gainKey = "$key:${java.lang.Double.doubleToLongBits(gain)}"
        postFilmPlacementCache[gainKey]?.let { return@synchronized it }
        val curve = (neutral ?: fallbackResponse()).compensatedOutputPlacement(gain)
        postFilmPlacementCache[gainKey] = curve
        curve
    }

    private fun responseFor(params: SpektraFilmParams): Pair<String, DynamicRangeMath.NeutralCompositeResponseLut?> {
        val neutralParams = params.copy(
            inputColorSpace = INPUT_LINEAR_REC709,
            filmExposureEv = params.filmExposureEv + if (params.autoExposure) params.autoExposureEv else 0f,
            autoExposure = false,
            autoExposureMethod = 0,
            autoExposureEv = 0f,
            dynamicRangePercent = DynamicRangeMath.MIN_DR,
            dynamicRangeEnabled = false,
            applyDynamicRangeToManualExposure = false,
            dynamicRangeProcessingMode = DynamicRangeMath.ProcessingMode.CLASSIC_DR.shaderValue,
            inputHighlights = 0f,
            inputHighlightThreshold = 0.5f,
            inputShadows = 0f,
            exportHighlightRecovery = false,
            exportChromaDenoise = false,
            exportHotPixelRemoval = false,
            chromaDenoiseStrength = 0f,
            grainEnabled = false,
            halationEnabled = false,
            cameraDiffusionEnabled = false,
            printDiffusionEnabled = false,
            enlargerScale = 1f,
            enlargerOffsetXPercent = 0f,
            enlargerOffsetYPercent = 0f,
            scannerMtf50LpMm = 60f,
            scannerUnsharpRadiusUm = 5f,
            scannerUnsharpAmount = 0f,
            glarePercent = 0f,
            color = 0,
            wbShiftRed = 0,
            wbShiftBlue = 0,
        )
        val key = cacheKey(neutralParams)
        if (key != responseKey && (key != attemptedKey || System.nanoTime() - attemptedAtNanos > 2_000_000_000L)) {
            attemptedKey = key
            attemptedAtNanos = System.nanoTime()
            responseKey = null
            response = null
            placementCache.clear()
            postFilmPlacementCache.clear()
            val baked = bake(neutralParams)
            responseKey = key.takeIf { baked != null }
            response = baked
        }
        return key to response?.takeIf { responseKey == key }
    }

    private fun fallbackResponse(): DynamicRangeMath.NeutralCompositeResponseLut =
        DynamicRangeMath.NeutralCompositeResponseLut(DoubleArray(SAMPLE_COUNT) { index ->
            val linear = MAX_INPUT * index / (SAMPLE_COUNT - 1)
            val bounded = linear.coerceIn(0.0, 1.0)
            if (bounded <= 0.0031308) 12.92 * bounded
            else 1.055 * Math.pow(bounded, 1.0 / 2.4) - 0.055
        }, 0.0, MAX_INPUT)

    private fun bake(params: SpektraFilmParams): DynamicRangeMath.NeutralCompositeResponseLut? = runCatching {
        val bytes = Math.multiplyExact(SAMPLE_COUNT, BYTES_PER_PIXEL)
        val input = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
        val output = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
        for (i in 0 until SAMPLE_COUNT) {
            val x = (MAX_INPUT * i / (SAMPLE_COUNT - 1)).toFloat()
            val offset = i * BYTES_PER_PIXEL
            val half = floatToHalf(x)
            input.putShort(offset, half.toShort())
            input.putShort(offset + 2, half.toShort())
            input.putShort(offset + 4, half.toShort())
            input.putShort(offset + 6, floatToHalf(1f).toShort())
        }
        if (!SpektraFilmRenderer.renderRgba16f(input, output, SAMPLE_COUNT, 1, params, 0.0)) {
            null
        } else {
            val curve = DoubleArray(SAMPLE_COUNT) { i ->
                val offset = i * BYTES_PER_PIXEL
                val r = halfToFloat(output.getShort(offset).toInt() and 0xffff)
                val g = halfToFloat(output.getShort(offset + 2).toInt() and 0xffff)
                val b = halfToFloat(output.getShort(offset + 4).toInt() and 0xffff)
                0.2126 * r + 0.7152 * g + 0.0722 * b
            }
            DynamicRangeMath.NeutralCompositeResponseLut(curve, 0.0, MAX_INPUT)
                .takeIf { it.usable }
        }
    }.getOrNull()

    /** Key only the effective film/print/scan/output settings; disabled spatial/texture settings are excluded. */
    private fun cacheKey(params: SpektraFilmParams): String {
        val json = params.toJsonObject()
        val keys = json.keys().asSequence().toList()
        val excludedExact = setOf(
            "autoExposure", "autoExposureMethod", "autoExposureEv", "dynamicRangePercent",
            "dynamicRangeEnabled", "applyDynamicRangeToManualExposure", "dynamicRangeProcessingMode",
            "inputHighlights", "inputHighlightThreshold", "inputShadows", "exportHighlightRecovery",
            "exportChromaDenoise", "exportHotPixelRemoval", "chromaDenoiseStrength", "grainEnabled",
            "halationEnabled", "cameraDiffusionEnabled", "printDiffusionEnabled", "enlargerScale",
            "enlargerOffsetXPercent", "enlargerOffsetYPercent", "filmFormat", "scannerMtf50LpMm",
            "scannerUnsharpRadiusUm", "scannerUnsharpAmount", "glarePercent", "glareRoughness",
            "glareBlur", "gpuRenderTiling", "formatGrainAmounts", "diffusionAmounts", "color",
            "wbShiftRed", "wbShiftBlue",
        )
        keys.filter { key ->
            key in excludedExact || key.startsWith("grain") || key.startsWith("halation") ||
                key.startsWith("cameraDiffusion") || key.startsWith("printDiffusion")
        }.forEach { json.remove(it) }
        return json.toString()
    }

    private fun floatToHalf(value: Float): Int {
        val bits = java.lang.Float.floatToRawIntBits(value)
        val sign = (bits ushr 16) and 0x8000
        val exponent = ((bits ushr 23) and 0xff) - 127 + 15
        val mantissa = bits and 0x7fffff
        if (exponent <= 0) {
            if (exponent < -10) return sign
            val shifted = (mantissa or 0x800000) ushr (1 - exponent)
            return sign or ((shifted + 0x1000) ushr 13)
        }
        if (exponent >= 31) return sign or 0x7c00
        return sign or (exponent shl 10) or ((mantissa + 0x1000) ushr 13)
    }

    private fun halfToFloat(value: Int): Float {
        val sign = (value and 0x8000) shl 16
        val exponent = (value ushr 10) and 0x1f
        val mantissa = value and 0x3ff
        val bits = when (exponent) {
            0 -> if (mantissa == 0) sign else {
                var m = mantissa
                var e = -14
                while ((m and 0x400) == 0) { m = m shl 1; e-- }
                ((sign) or ((e + 127) shl 23) or ((m and 0x3ff) shl 13))
            }
            31 -> sign or 0x7f800000 or (mantissa shl 13)
            else -> sign or ((exponent - 15 + 127) shl 23) or (mantissa shl 13)
        }
        return java.lang.Float.intBitsToFloat(bits)
    }
}
