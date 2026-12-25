package com.unspektrawesome.spektra

import com.unspektrawesome.diagnostics.InternalLogRecorder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.LinkedHashMap
import java.util.Locale

/**
 * Bakes a neutral grayscale chart through the same native Spektra renderer used for image
 * development. The cached curve is output luminance versus linear Rec.709 input luminance.
 */
internal object SpektraCompositeResponseCache {
    private const val SAMPLE_COUNT = DynamicRangeMath.CLASSIC_DR_V3_RESPONSE_SAMPLES
    private const val MAX_INPUT = DynamicRangeMath.CLASSIC_DR_V3_RESPONSE_MAX
    private const val BYTES_PER_PIXEL = 8
    private const val INPUT_LINEAR_REC709 = 15
    private const val PLACEMENT_ALGORITHM_VERSION = 8
    private val LOG_INPUTS = doubleArrayOf(0.018, 0.05, 0.1, 0.18, 0.35, 0.5, 0.7, 1.0, 1.5, 2.0, 3.0, 4.0)
    private val LOG_THRESHOLDS = doubleArrayOf(0.55, 0.80, 0.90, 0.98)
    private val MAP_ANCHORS = doubleArrayOf(1.0, 2.0, 4.0)

    private data class ResponseSelection(
        val key: String,
        val lut: DynamicRangeMath.NeutralCompositeResponseLut,
        val fallback: Boolean,
        val failure: String?,
        val whiteEncoded: Float,
    )

    private data class BakeResult(
        val lut: DynamicRangeMath.NeutralCompositeResponseLut?,
        val failure: String?,
    )

    private val lock = Any()
    private var responseKey: String? = null
    private var activeKey: String? = null
    private var attemptedKey: String? = null
    private var attemptedAtNanos = 0L
    private var response: DynamicRangeMath.NeutralCompositeResponseLut? = null
    private var responseFallback = false
    private var responseFailure: String? = null
    private var toneWhiteKey: String? = null
    private var toneWhiteEncoded: Float = 0.918f
    internal data class PlacementDecision(
        val map: FloatArray?,
        val fallbackReason: String?,
        val anchors: List<String>,
    )

    private val placementCache = object : LinkedHashMap<String, PlacementDecision>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PlacementDecision>?): Boolean = size > 8
    }

    fun placement(params: SpektraFilmParams, gain: Double): FloatArray? = placementDecision(params, gain).map

    fun placementDecision(params: SpektraFilmParams, gain: Double): PlacementDecision = synchronized(lock) {
        if (!gain.isFinite() || gain <= 1.0) return@synchronized PlacementDecision(null, "gain_unity_not_applicable", emptyList())
        val selection = responseFor(params, gain)
        val highlights = params.dynamicRangeHighlights.coerceIn(-3, 3)
        val gainKey = "$PLACEMENT_ALGORITHM_VERSION:${selection.key}:${java.lang.Double.doubleToLongBits(gain)}:$highlights:${params.drHighlightRolloff}"
        placementCache[gainKey]?.let { return@synchronized it }
        val placementResult = if (selection.fallback) {
            DynamicRangeMath.NeutralCompositeResponseLut.PlacementResult(null,
                "sRGB_response_fallback:${selection.failure ?: "neutral_response_unavailable"}")
        } else {
            selection.lut.compensatedPlacementResult(gain, dynamicRangeHighlights = highlights)
        }
        val anchors = logV3Map(params, gain, selection, placementResult.map, placementResult.fallbackReason)
        PlacementDecision(placementResult.map, placementResult.fallbackReason, anchors).also {
            placementCache[gainKey] = it
        }
    }

    /** Params used by preview/capture are made identical to the gain and measured white used by the bake. */
    fun paramsForRender(params: SpektraFilmParams, gain: Double): SpektraFilmParams = synchronized(lock) {
        require(gain.isFinite() && gain in 1.0..16.0)
        if (gain <= 1.0) {
            params.copy(drRecoveryGain = gain.toFloat())
        } else {
            val selection = responseFor(params, gain)
            params.copy(drRecoveryGain = gain.toFloat(), drHighlightWhite = selection.whiteEncoded)
        }
    }

    private fun responseFor(params: SpektraFilmParams, gain: Double): ResponseSelection {
        val baseParams = params.copy(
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
            drRecoveryGain = gain.toFloat(),
        )
        val calibrationParams = baseParams.copy(drHighlightRolloff = 0f, drHighlightWhite = 1f)
        val whiteKey = cacheKey(calibrationParams)
        if (toneWhiteKey != whiteKey) {
            val calibrated = bake(calibrationParams).lut
            toneWhiteEncoded = calibrated?.sample(MAX_INPUT)?.toFloat()
                ?.takeIf { it.isFinite() && it > 0.4f && it <= 1f } ?: 0.918f
            toneWhiteKey = whiteKey
        }
        val neutralParams = baseParams.copy(drHighlightWhite = toneWhiteEncoded)
        val key = cacheKey(neutralParams)
        val shouldBake = key != responseKey &&
            (key != attemptedKey || System.nanoTime() - attemptedAtNanos > 2_000_000_000L)
        if (shouldBake) {
            attemptedKey = key
            attemptedAtNanos = System.nanoTime()
            responseKey = null
            activeKey = key
            response = null
            responseFallback = false
            responseFailure = null
            placementCache.clear()
            val result = bake(neutralParams)
            response = result.lut ?: fallbackResponse()
            responseFallback = result.lut == null
            responseFailure = result.failure
            responseKey = key.takeIf { result.lut != null }
        }
        if (activeKey != key || response == null) {
            responseKey = null
            activeKey = key
            response = fallbackResponse()
            responseFallback = true
            responseFailure = "neutral_response_unavailable"
            placementCache.clear()
        }
        return ResponseSelection(key, requireNotNull(response), responseFallback, responseFailure, toneWhiteEncoded)
    }

    private fun fallbackResponse(): DynamicRangeMath.NeutralCompositeResponseLut =
        DynamicRangeMath.NeutralCompositeResponseLut(DoubleArray(SAMPLE_COUNT) { index ->
            val linear = MAX_INPUT * index / (SAMPLE_COUNT - 1)
            val bounded = linear.coerceIn(0.0, 1.0)
            if (bounded <= 0.0031308) 12.92 * bounded
            else 1.055 * Math.pow(bounded, 1.0 / 2.4) - 0.055
        }, 0.0, MAX_INPUT)

    private fun bake(params: SpektraFilmParams): BakeResult = try {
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
            BakeResult(null, "spektra_render_returned_false")
        } else {
            // The renderer's default SDR output is encoded sRGB/Rec.709. Preserve encoded
            // values for the bounded placement inverse; decode only for linear diagnostics.
            val curve = DoubleArray(SAMPLE_COUNT) { i ->
                val offset = i * BYTES_PER_PIXEL
                val r = halfToFloat(output.getShort(offset).toInt() and 0xffff)
                val g = halfToFloat(output.getShort(offset + 2).toInt() and 0xffff)
                val b = halfToFloat(output.getShort(offset + 4).toInt() and 0xffff)
                0.2126 * r + 0.7152 * g + 0.0722 * b
            }
            val lut = DynamicRangeMath.NeutralCompositeResponseLut(curve, 0.0, MAX_INPUT)
            if (lut.usable) BakeResult(lut, null) else BakeResult(null, "neutral_response_invalid_or_non_monotone")
        }
    } catch (failure: Throwable) {
        val detail = (failure.message ?: "no_message").replace(Regex("\\s+"), "_")
        BakeResult(null, "${failure.javaClass.simpleName}:$detail")
    }

    private fun logV3Map(
        params: SpektraFilmParams,
        gain: Double,
        selection: ResponseSelection,
        map: FloatArray?,
        placementFallback: String?,
    ): List<String> {
        fun fmt(value: Double) = String.format(Locale.US, "%.6f", value)
        fun pairs(values: DoubleArray, sample: (Double) -> Double) = values.joinToString(",") { x ->
            "${fmt(x)}:${fmt(sample(x))}"
        }
        fun mapAt(y: Double): Double {
            if (map == null) return DynamicRangeMath.classicV3RecoveredLuminance(y, gain)
            val position = (y / MAX_INPUT * (map.size - 1)).coerceIn(0.0, (map.size - 1).toDouble())
            val lower = position.toInt().coerceAtMost(map.lastIndex - 1)
            val fraction = position - lower
            return map[lower] + (map[lower + 1] - map[lower]) * fraction
        }
        fun responseAtLinear(x: Double) = selection.lut.sampleLinearLight(x)
        val filmName = SpektraFilmParams.FILM_LABELS.getOrNull(params.film) ?: "unknown"
        val paperName = SpektraFilmParams.PAPER_LABELS.getOrNull(params.paper) ?: "unknown"
        val thresholds = LOG_THRESHOLDS.joinToString(",") { fraction ->
            "${fmt(fraction)}:${fmt(selection.lut.inputAtMaximumFraction(fraction))}"
        }
        val mappedPairs = pairs(LOG_INPUTS, ::mapAt)
        val mappedResponsePairs = pairs(LOG_INPUTS) { y -> responseAtLinear(mapAt(y)) }
        val anchors = MAP_ANCHORS.map { y ->
            "y=${fmt(y)} f(y)=${fmt(mapAt(y))} R(f(y))_linear=${fmt(responseAtLinear(mapAt(y)))}"
        }
        val fallbackDetail = when {
            selection.fallback -> "fallback=sRGB reason=${selection.failure ?: "neutral_response_unavailable"}"
            placementFallback != null -> "fallback=baseline_V3 reason=$placementFallback"
            else -> "fallback=none"
        }
        InternalLogRecorder.event(
            "DRCurve",
            "film=${params.film}:$filmName paper=${params.paper}:$paperName gain=${fmt(gain)} " +
                "dynamicRangeHighlights=${params.dynamicRangeHighlights.coerceIn(-3, 3)} " +
                "drHighlightRolloff=${params.drHighlightRolloff} drRecoveryGain=$gain W_encoded=${selection.whiteEncoded} " +
                "R(x)_linear=[${pairs(LOG_INPUTS, ::responseAtLinear)}] " +
                "x_at_R_fraction_of_max=[${thresholds}] f(y)=[$mappedPairs] " +
                "R(f(y))_linear=[$mappedResponsePairs] anchors=[${anchors.joinToString("; ")}] $fallbackDetail",
        )
        return anchors
    }

    /** Key only the effective film/print/scan/output settings; disabled spatial/texture settings are excluded. */
    private fun cacheKey(params: SpektraFilmParams): String {
        val json = params.toJsonObject()
        val keys = json.keys().asSequence().toList()
        val excludedExact = setOf(
            "autoExposure", "autoExposureMethod", "autoExposureEv", "dynamicRangePercent",
            "dynamicRangeEnabled", "applyDynamicRangeToManualExposure", "dynamicRangeProcessingMode",
            "dynamicRangeHighlights",
            "inputHighlights", "inputHighlightThreshold", "inputShadows", "exportHighlightRecovery",
            "exportChromaDenoise", "exportHotPixelRemoval", "chromaDenoiseStrength", "grainEnabled",
            "halationEnabled", "cameraDiffusionEnabled", "printDiffusionEnabled", "enlargerScale",
            "enlargerOffsetXPercent", "enlargerOffsetYPercent", "filmFormat", "scannerMtf50LpMm",
            "scannerUnsharpRadiusUm", "scannerUnsharpAmount", "glarePercent", "glareRoughness",
            "glareBlur", "gpuRenderTiling", "formatGrainAmounts", "diffusionAmounts", "color",
            "wbShiftRed", "wbShiftBlue", "wbShiftProtection",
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
                (sign or ((e + 127) shl 23) or ((m and 0x3ff) shl 13))
            }
            31 -> sign or 0x7f800000 or (mantissa shl 13)
            else -> sign or ((exponent - 15 + 127) shl 23) or (mantissa shl 13)
        }
        return java.lang.Float.intBitsToFloat(bits)
    }
}
