package com.unspektrawesome.spektra

import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToLong

/** Pure dynamic-range calculations shared by camera control, RAW development and tests. */
object DynamicRangeMath {
    const val MIN_DR = 100
    const val MAX_DR = 1600
    const val DEFAULT_KNEE = 0.5
    const val DEFAULT_WHITE = 1.0
    const val CLASSIC_DR_V2_TRANSITION_STOPS = 0.5
    const val CLASSIC_DR_V3_SHOULDER_START = 0.15
    const val CLASSIC_DR_V3_SHOULDER_STRENGTH = 0.90
    const val CLASSIC_DR_V3_TRANSITION_STOPS = 0.50
    const val CLASSIC_DR_V3_RESPONSE_SAMPLES = 2048
    const val CLASSIC_DR_V3_RESPONSE_MAX = 32.0

    val presets = intArrayOf(100, 125, 150, 175, 200, 250, 300, 350, 400, 500, 600, 700, 800, 1200, 1600)

    enum class ProcessingMode(val shaderValue: Int) {
        OFF(0), FILM_NATIVE(1), CLASSIC_DR(2), CLASSIC_DR_V2(3), CLASSIC_DR_V3(4);

        companion object {
            fun fromShaderValue(value: Int): ProcessingMode = values().firstOrNull { it.shaderValue == value } ?: CLASSIC_DR
        }
    }

    data class Parameters(
        val requestedPercent: Int,
        val requestedStops: Double,
        val requestedGain: Double,
        val actualStops: Double,
        val actualGain: Double,
        val knee: Double,
        val white: Double,
        /** The Classic V1 coefficient c, or Classic V2 q; this is the existing shader scalar slot. */
        val coefficient: Double,
        val mode: ProcessingMode,
    )

    fun normalizedPercent(percent: Int): Int = percent.coerceIn(MIN_DR, MAX_DR)

    fun gainFromPercent(percent: Int): Double = normalizedPercent(percent) / 100.0

    fun stopsFromPercent(percent: Int): Double = log2(gainFromPercent(percent))

    fun exposureMultiplier(percent: Int): Double = 1.0 / gainFromPercent(percent)

    /** Fixed-sensitivity, shutter-controlled initial capture strategy. */
    fun protectedExposureTime(
        baselineTimeNs: Long,
        percent: Int,
        minimumTimeNs: Long,
        maximumTimeNs: Long,
    ): Long {
        require(baselineTimeNs > 0L)
        require(minimumTimeNs > 0L && maximumTimeNs >= minimumTimeNs)
        return (baselineTimeNs.toDouble() * exposureMultiplier(percent)).roundToLong()
            .coerceIn(minimumTimeNs, maximumTimeNs)
    }

    /** Valid only when sensitivity and other linear sensor gain have not changed. */
    fun recoveryGainAtFixedSensitivity(baselineTimeNs: Long, actualTimeNs: Long): Double {
        require(baselineTimeNs > 0L && actualTimeNs > 0L)
        return (baselineTimeNs.toDouble() / actualTimeNs.toDouble()).coerceAtLeast(1.0)
    }

    fun shoulderCoefficient(
        gain: Double,
        knee: Double = DEFAULT_KNEE,
        white: Double = DEFAULT_WHITE,
    ): Double {
        require(gain.isFinite() && white.isFinite() && knee.isFinite())
        require(gain >= 1.0 && white > 0.0 && knee >= 0.0 && knee < white)
        if (gain == 1.0) return 0.0
        return 1.0 / (white - knee) - 1.0 / (gain * white - knee)
    }

    fun compressRecoveredLuminance(
        recovered: Double,
        gain: Double,
        knee: Double = DEFAULT_KNEE,
        white: Double = DEFAULT_WHITE,
    ): Double {
        require(recovered.isFinite())
        val coefficient = shoulderCoefficient(gain, knee, white)
        if (gain <= 1.0 || recovered <= knee) return recovered
        val delta = recovered - knee
        return knee + delta / (1.0 + coefficient * delta)
    }

    /** V2's precomputed shader-slot value. The existing coefficient slot carries q in V2 mode. */
    fun classicV2Q(
        gain: Double,
        knee: Double = DEFAULT_KNEE,
        white: Double = DEFAULT_WHITE,
    ): Double {
        val transitionStops = CLASSIC_DR_V2_TRANSITION_STOPS
        require(gain.isFinite() && knee.isFinite() && white.isFinite())
        require(gain > 1.0 && knee > 0.0 && white > knee)
        val lowerEndpoint = log2(white / knee)
        val upperEndpoint = log2(gain * white / knee)
        val numerator = lowerEndpoint - transitionStops / 2.0
        val denominator = upperEndpoint - transitionStops / 2.0
        require(numerator > 0.0 && denominator > 0.0) { "V2 endpoints must exceed half the transition width" }
        return numerator / denominator
    }

    /** Map already-recovered scene-linear luminance using the reference Classic DR V2 curve. */
    fun classicV2RecoveredLuminance(
        recovered: Double,
        gain: Double,
        knee: Double = DEFAULT_KNEE,
        white: Double = DEFAULT_WHITE,
    ): Double {
        require(recovered.isFinite() && gain.isFinite() && gain >= 1.0)
        if (gain <= 1.0 || recovered <= knee) return recovered
        val transitionStops = CLASSIC_DR_V2_TRANSITION_STOPS
        val q = classicV2Q(gain, knee, white)
        val s = log2(recovered / knee)
        val h = if (s < transitionStops) {
            s - (1.0 - q) * s * s / (2.0 * transitionStops)
        } else {
            q * s + (1.0 - q) * transitionStops / 2.0
        }
        return knee * 2.0.pow(h)
    }

    /** Original integrated-smootherstep V3 reference, operating on recovered luminance y. */
    fun classicV3RecoveredLuminance(
        y: Double,
        gain: Double,
        shoulderStart: Double = CLASSIC_DR_V3_SHOULDER_START,
        strength: Double = CLASSIC_DR_V3_SHOULDER_STRENGTH,
        transitionStops: Double = CLASSIC_DR_V3_TRANSITION_STOPS,
    ): Double {
        require(y.isFinite() && gain.isFinite() && gain >= 1.0)
        require(shoulderStart > 0.0 && shoulderStart.isFinite())
        require(strength in 1e-9..1.0 && transitionStops > 0.0 && transitionStops.isFinite())
        if (gain <= 1.0 || y <= shoulderStart) return y
        if (y >= gain * strength) return y / gain

        val d = log2(gain)
        val l = d + log2(strength / shoulderStart)
        val q = (l - d - transitionStops) / (l - transitionStops)
        val a = 1.0 - q
        val s = log2(y / shoulderStart)
        val h = when {
            s < transitionStops -> s - a * transitionStops * integratedSmootherstep(s / transitionStops)
            s <= l - transitionStops -> q * s + a * transitionStops / 2.0
            else -> s - d + a * transitionStops * integratedSmootherstep((l - s) / transitionStops)
        }
        return shoulderStart * 2.0.pow(h)
    }

    /** I(t)=t^4(t^2-3t+2.5), the integrated smootherstep primitive used by V3. */
    fun integratedSmootherstep(t: Double): Double = t.pow(4) * (t * t - 3.0 * t + 2.5)

    /** Validated immutable samples of the neutral active Spektra composite response. */
    class NeutralCompositeResponseLut(
        responseY: DoubleArray,
        val minimum: Double = 0.0,
        val maximum: Double = CLASSIC_DR_V3_RESPONSE_MAX,
    ) {
        private val responseIsFinite = responseY.all { it.isFinite() }
        private val values = responseY.copyOf().also { runningMaximum ->
            if (responseIsFinite) {
                for (index in 1 until runningMaximum.size) {
                    runningMaximum[index] = maxOf(runningMaximum[index], runningMaximum[index - 1])
                }
            }
        }
        val usable: Boolean = values.size >= 3 && minimum.isFinite() && maximum.isFinite() && maximum > minimum &&
            responseIsFinite && values.last() > values.first() + 1e-9 &&
            values.indices.drop(1).all { values[it] >= values[it - 1] }

        fun sample(x: Double): Double {
            if (!usable) return Double.NaN
            val position = ((x - minimum) / (maximum - minimum) * (values.size - 1))
                .coerceIn(0.0, (values.size - 1).toDouble())
            val lo = position.toInt().coerceAtMost(values.lastIndex - 1)
            return values[lo] + (values[lo + 1] - values[lo]) * (position - lo)
        }

        /** Build an output-domain curve that applies the recovered placement after film/print rendering. */
        fun compensatedOutputPlacement(gain: Double, count: Int = CLASSIC_DR_V3_RESPONSE_SAMPLES): FloatArray {
            require(gain.isFinite() && gain >= 1.0 && count >= 2)
            val inputPlacement = compensatedPlacement(gain, count)
            val span = maximum - minimum
            fun inverseResponse(target: Double): Double {
                if (target <= values.first()) return minimum
                if (target >= values.last()) return maximum
                var low = 0
                var high = values.lastIndex
                while (low < high) {
                    val middle = (low + high) ushr 1
                    if (values[middle] < target) low = middle + 1 else high = middle
                }
                val upper = low.coerceIn(1, values.lastIndex)
                val lower = upper - 1
                val a = values[lower]
                val b = values[upper]
                if (b <= a) return minimum + span * lower / values.lastIndex
                val fraction = ((target - a) / (b - a)).coerceIn(0.0, 1.0)
                return minimum + span * (lower + fraction) / values.lastIndex
            }
            fun samplePlacement(x: Double): Double {
                val position = ((x - minimum) / span * inputPlacement.lastIndex)
                    .coerceIn(0.0, inputPlacement.lastIndex.toDouble())
                val lower = position.toInt().coerceAtMost(inputPlacement.lastIndex - 1)
                val fraction = position - lower
                return inputPlacement[lower] + (inputPlacement[lower + 1] - inputPlacement[lower]) * fraction
            }
            fun encodeSrgb(value: Double): Double =
                if (value <= 0.0031308) value * 12.92 else 1.055 * value.pow(1.0 / 2.4) - 0.055
            fun decodeSrgb(value: Double): Double =
                if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)

            val output = FloatArray(count)
            var previous = 0.0
            for (index in output.indices) {
                val linearOutput = index.toDouble() / (count - 1)
                val encodedOutput = encodeSrgb(linearOutput)
                val sceneInput = inverseResponse(encodedOutput)
                val correctedInput = samplePlacement(sceneInput)
                val correctedEncoded = sample(correctedInput)
                val correctedLinear = decodeSrgb(correctedEncoded).coerceIn(0.0, 1.0)
                val mapped = minOf(linearOutput, correctedLinear).coerceAtLeast(previous)
                output[index] = mapped.toFloat()
                previous = mapped
            }
            return output
        }

        /** Build a response-aware placement map for recovered linear scene luminance. */
        fun compensatedPlacement(gain: Double, count: Int = CLASSIC_DR_V3_RESPONSE_SAMPLES): FloatArray {
            require(gain.isFinite() && gain >= 1.0 && count >= 2)
            val span = maximum - minimum
            if (!usable) {
                // If the neutral response could not be baked/validated, retain the existing V3 fallback.
                return FloatArray(count) { index ->
                    val y = span * index / (count - 1)
                    classicV3RecoveredLuminance(y, gain).toFloat()
                }
            }

            // The neutral bake uses the renderer's SDR output path: its default camera output
            // color space is sRGB, and finalizeDisplaySdrRgb() applies the sRGB OETF. Therefore
            // these LUT values are already sRGB-encoded; do not encode them a second time.
            // Inputs and inverse-R results remain linear scene luminance.
            fun responseAt(x: Double): Double {
                val position = ((x - minimum) / span * values.lastIndex).coerceIn(0.0, values.lastIndex.toDouble())
                val lo = position.toInt().coerceAtMost(values.lastIndex - 1)
                return values[lo] + (values[lo + 1] - values[lo]) * (position - lo)
            }
            fun inverseResponse(target: Double): Double {
                if (target <= values.first()) return minimum
                if (target >= values.last()) return maximum
                var lowerBound = 0
                var upperBound = values.lastIndex
                while (lowerBound < upperBound) {
                    val middle = (lowerBound + upperBound) ushr 1
                    if (values[middle] < target) lowerBound = middle + 1 else upperBound = middle
                }
                val high = lowerBound.coerceIn(1, values.lastIndex)
                val low = high - 1
                val lowerValue = values[low]
                val upperValue = values[high]
                if (upperValue <= lowerValue) return minimum + span * low / values.lastIndex
                val fraction = ((target - lowerValue) / (upperValue - lowerValue)).coerceIn(0.0, 1.0)
                return minimum + span * (low + fraction) / values.lastIndex
            }
            fun identityMap() = FloatArray(count) { index ->
                (minimum + span * index / (count - 1)).toFloat()
            }

            if (gain <= 1.0) return identityMap()
            val targetWhite = minOf(0.90, values.last())
            if (responseAt(gain) <= targetWhite) return identityMap()

            val k = minOf(0.25, inverseResponse(0.55))
            val responseK = responseAt(k)
            val d = gain - k
            val whiteRange = targetWhite - responseK
            if (d <= 0.0 || whiteRange <= 0.0) return identityMap()

            // Estimate the local slope over a few LUT intervals, avoiding a noisy one-cell derivative.
            val interval = maxOf(span / values.lastIndex * 4.0, span * 1.0e-5)
            val slopeStart = maxOf(minimum, k - interval * 0.5)
            val slopeEnd = minOf(maximum, k + interval * 0.5)
            val slope = if (slopeEnd > slopeStart) {
                (responseAt(slopeEnd) - responseAt(slopeStart)) / (slopeEnd - slopeStart)
            } else 0.0

            // target(y) = R(k) + W * ln(1 + a * (y-k)) / ln(1 + a * D).
            // For a -> 0 this is linear. A positive a exists only above the linear-slope boundary.
            var lowA = 0.0
            var highA = 1.0
            val useLogCurve = slope.isFinite() && slope * d > whiteRange
            if (useLogCurve) {
                fun slopeFor(a: Double): Double = a * whiteRange / kotlin.math.ln1p(a * d)
                while (slopeFor(highA) < slope && highA < 1.0e16) highA *= 2.0
                repeat(80) {
                    val middle = (lowA + highA) * 0.5
                    if (slopeFor(middle) < slope) lowA = middle else highA = middle
                }
            }
            val a = if (useLogCurve) (lowA + highA) * 0.5 else 0.0
            val denominator = if (useLogCurve) kotlin.math.ln1p(a * d) else d
            val output = FloatArray(count)
            var previous = minimum
            for (index in output.indices) {
                val y = minimum + span * index / (count - 1)
                val mapped = when {
                    y <= k -> y
                    else -> {
                        val recovered = minOf(y, gain)
                        val target = if (useLogCurve) {
                            responseK + whiteRange * kotlin.math.ln1p(a * (recovered - k)) / denominator
                        } else {
                            responseK + whiteRange * (recovered - k) / d
                        }
                        minOf(y, inverseResponse(target))
                    }
                }.coerceAtLeast(previous)
                output[index] = mapped.toFloat()
                previous = mapped
            }
            return output
        }
    }

    /** Mode-specific scalar passed through the existing shader coefficient slot. */
    fun shaderControlValue(
        gain: Double,
        mode: ProcessingMode,
        knee: Double = DEFAULT_KNEE,
        white: Double = DEFAULT_WHITE,
    ): Double = when (mode) {
        ProcessingMode.CLASSIC_DR -> shoulderCoefficient(gain, knee, white)
        ProcessingMode.CLASSIC_DR_V2 -> if (gain > 1.0) classicV2Q(gain, knee, white) else 0.0
        ProcessingMode.CLASSIC_DR_V3 -> 0.0
        ProcessingMode.OFF, ProcessingMode.FILM_NATIVE -> 0.0
    }

    fun processProtectedLuminance(
        protected: Double,
        gain: Double,
        mode: ProcessingMode,
        knee: Double = DEFAULT_KNEE,
        white: Double = DEFAULT_WHITE,
    ): Double {
        require(protected.isFinite() && gain.isFinite() && gain >= 1.0)
        if (gain == 1.0 || mode == ProcessingMode.OFF) return protected
        val recovered = protected * gain
        return when (mode) {
            ProcessingMode.OFF -> protected
            ProcessingMode.FILM_NATIVE -> recovered
            ProcessingMode.CLASSIC_DR -> compressRecoveredLuminance(recovered, gain, knee, white)
            ProcessingMode.CLASSIC_DR_V2 -> classicV2RecoveredLuminance(recovered, gain, knee, white)
            ProcessingMode.CLASSIC_DR_V3 -> classicV3RecoveredLuminance(recovered, gain)
        }
    }

    fun createParameters(
        requestedPercent: Int,
        actualRecoveryGain: Double,
        mode: ProcessingMode,
        knee: Double = DEFAULT_KNEE,
        white: Double = DEFAULT_WHITE,
    ): Parameters {
        require(actualRecoveryGain.isFinite() && actualRecoveryGain >= 1.0)
        val percent = normalizedPercent(requestedPercent)
        val actualGain = if (percent == MIN_DR) 1.0 else actualRecoveryGain
        val coefficient = shaderControlValue(actualGain, mode, knee, white)
        return Parameters(
            requestedPercent = percent,
            requestedStops = stopsFromPercent(percent),
            requestedGain = gainFromPercent(percent),
            actualStops = log2(actualGain),
            actualGain = actualGain,
            knee = knee,
            white = white,
            coefficient = coefficient,
            mode = mode,
        )
    }
}
