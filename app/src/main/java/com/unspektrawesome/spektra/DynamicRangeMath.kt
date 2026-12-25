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
        OFF(0), FILM_NATIVE(1), CLASSIC_DR(2), CLASSIC_DR_V2(3), CLASSIC_DR_V3(4), CLASSIC_DR_V4_FUJI_TONE(6);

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

        private fun decodeSrgb(encoded: Double): Double {
            val c = encoded.coerceAtLeast(0.0)
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }

        /** Interpolate the baked sRGB LUT in linear light, matching the V3 inverse domain. */
        fun sampleLinearLight(x: Double): Double {
            if (!usable) return Double.NaN
            val position = ((x - minimum) / (maximum - minimum) * (values.size - 1))
                .coerceIn(0.0, (values.size - 1).toDouble())
            val lo = position.toInt().coerceAtMost(values.lastIndex - 1)
            val fraction = position - lo
            val a = decodeSrgb(values[lo])
            val b = decodeSrgb(values[lo + 1])
            return a + (b - a) * fraction
        }

        /** First linear input where the decoded linear-light response reaches this fraction of its maximum. */
        fun inputAtMaximumFraction(fraction: Double): Double {
            require(usable && fraction.isFinite() && fraction in 0.0..1.0)
            val responseLinear = DoubleArray(values.size) { decodeSrgb(values[it]) }
            val target = responseLinear.last() * fraction
            if (target <= responseLinear.first()) return minimum
            var low = 0
            var high = responseLinear.lastIndex
            while (low < high) {
                val middle = (low + high) ushr 1
                if (responseLinear[middle] < target) low = middle + 1 else high = middle
            }
            val upper = low.coerceIn(1, responseLinear.lastIndex)
            val lower = upper - 1
            val a = responseLinear[lower]
            val b = responseLinear[upper]
            val position = if (b <= a) lower.toDouble() else lower + ((target - a) / (b - a)).coerceIn(0.0, 1.0)
            return minimum + (maximum - minimum) * position / values.lastIndex
        }

        data class PlacementResult(val map: FloatArray?, val fallbackReason: String?)

        /** Build a response-aware placement map; a null map selects exact baseline V3. */
        fun compensatedPlacement(
            gain: Double,
            count: Int = CLASSIC_DR_V3_RESPONSE_SAMPLES,
            dynamicRangeHighlights: Int = 0,
        ): FloatArray? = compensatedPlacementResult(gain, count, dynamicRangeHighlights).map

        fun compensatedPlacementResult(
            gain: Double,
            count: Int = CLASSIC_DR_V3_RESPONSE_SAMPLES,
            dynamicRangeHighlights: Int = 0,
        ): PlacementResult {
            require(gain.isFinite() && gain >= 1.0 && count in 2..65_536)
            require(dynamicRangeHighlights in -3..3)
            val span = maximum - minimum
            fun fallback(reason: String) = PlacementResult(null, reason)
            if (!usable) return fallback("invalid_or_flat_response")

            // Keep a decoded copy for real hard-clip detection; placement targets and
            // inversion intentionally use the baked encoded Rec.709 response.
            fun srgbToLinear(encoded: Double): Double {
                val c = encoded.coerceAtLeast(0.0)
                return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
            }
            if (!responseIsFinite || values.size < 3) return fallback("invalid_response")
            val responseLinear = DoubleArray(values.size) { srgbToLinear(values[it]) }
            val responseEncoded = values.copyOf()
            val responseMaximum = responseLinear.last()
            val responseRange = responseMaximum - responseLinear.first()
            val encodedRange = responseEncoded.last() - responseEncoded.first()
            val flatEpsilon = maxOf(1e-12, responseMaximum * 1e-10)
            if (!responseMaximum.isFinite() || responseRange <= flatEpsilon) return fallback("flat_response")

            // A substantial terminal run at the response maximum is a real hard clip,
            // unlike a merely soft shoulder whose slope approaches zero asymptotically.
            var tailStart = responseLinear.lastIndex
            while (tailStart > 0 && responseMaximum - responseLinear[tailStart - 1] <= flatEpsilon) tailStart--
            val tailLength = responseLinear.lastIndex - tailStart + 1
            val minimumClipRun = maxOf(16, responseLinear.size / 32)
            val clipInput = minimum + span * tailStart / responseLinear.lastIndex
            if (tailLength >= minimumClipRun && clipInput <= gain) {
                return fallback("hard_clipped_response_tail_at_${String.format(java.util.Locale.US, "%.4f", clipInput)}")
            }
            fun identityMap() = FloatArray(count) { index -> (minimum + span * index / (count - 1)).toFloat() }
            if (gain <= 1.0) return PlacementResult(identityMap(), null)

            val shoulderStart = CLASSIC_DR_V3_SHOULDER_START
            // Neutral DR Highlights selects 98% of the baked encoded response's own
            // reachable white. Each slider step moves that fraction by 0.5 percentage points;
            // the inverse target stays below the measured response maximum.
            val reachableFraction = (0.98 + 0.005 * dynamicRangeHighlights).coerceIn(0.965, 0.995)
            val reachableCeiling = responseEncoded.last() * reachableFraction
            fun responseAtEncoded(x: Double): Double {
                val position = ((x - minimum) / span * responseEncoded.lastIndex)
                    .coerceIn(0.0, responseEncoded.lastIndex.toDouble())
                val lower = position.toInt().coerceAtMost(responseEncoded.lastIndex - 1)
                val fraction = position - lower
                return responseEncoded[lower] + (responseEncoded[lower + 1] - responseEncoded[lower]) * fraction
            }
            val targetAtShoulder = responseAtEncoded(shoulderStart)
            if (!reachableCeiling.isFinite() || reachableCeiling <= targetAtShoulder + maxOf(1e-12, encodedRange * 1e-10)) {
                return fallback("response_flat_or_clipped_at_shoulder")
            }

            // Rise linearly in stops in encoded output space. Most of the available
            // highlight travel is assigned through the recovered exposure range; the
            // remaining 2% is traversed linearly through the bright tail to avoid a plateau.
            val maximumStops = log2(maximum / shoulderStart)
            val recoveryEndStops = log2(maxOf(gain * CLASSIC_DR_V3_SHOULDER_STRENGTH, shoulderStart * 1.0001) / shoulderStart)
                .coerceIn(1.0e-6, maximumStops)
            val brightTailFraction = 0.02
            val output = FloatArray(count)
            var previousTarget = targetAtShoulder
            var previousMapped = minimum
            var previousFloat = Float.NEGATIVE_INFINITY
            for (index in output.indices) {
                val y = minimum + span * index / (count - 1)
                if (y <= shoulderStart) {
                    output[index] = y.toFloat()
                    previousMapped = y
                    previousFloat = output[index]
                    continue
                }
                val stops = (kotlin.math.ln(y / shoulderStart) / kotlin.math.ln(2.0)).coerceAtLeast(0.0)
                val rise = if (stops <= recoveryEndStops) {
                    (1.0 - brightTailFraction) * stops / recoveryEndStops
                } else {
                    (1.0 - brightTailFraction) + brightTailFraction *
                        ((stops - recoveryEndStops) / (maximumStops - recoveryEndStops).coerceAtLeast(1.0e-9))
                }.coerceIn(0.0, 1.0)
                var target = targetAtShoulder + (reachableCeiling - targetAtShoulder) * rise
                if (target <= previousTarget) target = Math.nextUp(previousTarget)
                if (target >= reachableCeiling) target = Math.nextDown(reachableCeiling)
                if (target <= previousTarget || target >= responseEncoded.last()) {
                    return fallback("target_not_reachable_before_response_clip")
                }
                var inverseLow = 0
                var inverseHigh = responseEncoded.lastIndex
                while (inverseLow < inverseHigh) {
                    val middle = (inverseLow + inverseHigh) ushr 1
                    if (responseEncoded[middle] < target) inverseLow = middle + 1 else inverseHigh = middle
                }
                val upper = inverseLow.coerceIn(1, responseEncoded.lastIndex)
                val lower = upper - 1
                val encodedDelta = responseEncoded[upper] - responseEncoded[lower]
                val sampleStep = span / responseEncoded.lastIndex
                val localSlope = encodedDelta / sampleStep
                if (!localSlope.isFinite() || encodedDelta <= maxOf(1e-12, encodedRange * 1e-10))
                    return fallback("local_response_flat")
                val fraction = ((target - responseEncoded[lower]) / encodedDelta).coerceIn(0.0, 1.0)
                val solved = minimum + span * (lower + fraction) / responseEncoded.lastIndex
                if (localSlope <= 0.0) return fallback("local_response_flat")

                // Do not force the response inverse up to the baseline V3 value: when
                // target < R(V3(y)), that clamp would turn a valid response map into a
                // baseline-V3 no-op. Preserve the baseline only when the reachable target
                // itself is at or above R(baseline), where it is a valid numerical lower bound.
                val baseline = classicV3RecoveredLuminance(y, gain)
                val baselineBounded = if (target >= responseAtEncoded(baseline)) maxOf(solved, baseline) else solved
                val bounded = baselineBounded.coerceAtMost(y)
                val strictlyRising = maxOf(bounded, Math.nextUp(previousMapped)).coerceAtMost(y)
                val value = strictlyRising.toFloat()
                val strictlyRisingFloat = if (value > previousFloat) value else Math.nextUp(previousFloat)
                check(strictlyRisingFloat.isFinite() && strictlyRisingFloat > previousFloat && strictlyRisingFloat <= y.toFloat())
                output[index] = strictlyRisingFloat
                previousTarget = target
                previousMapped = strictlyRisingFloat.toDouble()
                previousFloat = strictlyRisingFloat
            }
            return PlacementResult(output, null)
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
        ProcessingMode.CLASSIC_DR_V3, ProcessingMode.CLASSIC_DR_V4_FUJI_TONE -> 0.0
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
            ProcessingMode.CLASSIC_DR_V3, ProcessingMode.CLASSIC_DR_V4_FUJI_TONE -> classicV3RecoveredLuminance(recovered, gain)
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
