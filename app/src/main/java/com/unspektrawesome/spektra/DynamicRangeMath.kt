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
    const val CLASSIC_DR_V3_SHOULDER_START = 0.15
    const val CLASSIC_DR_V3_SHOULDER_STRENGTH = 0.90
    const val CLASSIC_DR_V3_TRANSITION_STOPS = 0.50
    const val CLASSIC_DR_V3_RESPONSE_SAMPLES = 2048
    const val CLASSIC_DR_V3_RESPONSE_MAX = 32.0

    val presets = intArrayOf(100, 125, 150, 175, 200, 250, 300, 350, 400, 500, 600, 700, 800, 1200, 1600)

    enum class ProcessingMode(val shaderValue: Int) {
        OFF(0), FILM_NATIVE(1), CLASSIC_DR_V3(4);

        companion object {
            /** Old persisted V1/V2 IDs are migrated to the current film-aware V3 mode. */
            fun fromShaderValue(value: Int): ProcessingMode = when (value) {
                0 -> OFF
                1 -> FILM_NATIVE
                2, 3, 4 -> CLASSIC_DR_V3
                else -> CLASSIC_DR_V3
            }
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
        /** Existing shader scalar slot; used only for optional V3 response-map availability. */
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
        private val values = responseY.copyOf()
        val usable: Boolean = values.size >= 3 && minimum.isFinite() && maximum.isFinite() && maximum > minimum &&
            values.all { it.isFinite() } && values.indices.drop(1).all { values[it] >= values[it - 1] }

        fun sample(x: Double): Double {
            if (!usable) return Double.NaN
            val position = ((x - minimum) / (maximum - minimum) * (values.size - 1))
                .coerceIn(0.0, (values.size - 1).toDouble())
            val lo = position.toInt().coerceAtMost(values.lastIndex - 1)
            return values[lo] + (values[lo + 1] - values[lo]) * (position - lo)
        }

        /**
         * Build an input-placement LUT: apply V3 in final-response space, then invert only
         * locally well-conditioned response segments. Flat/clipped segments fall back to
         * baseline V3. The final forward table is monotonized and bounded by baseline and y.
         */
        fun compensatedPlacement(gain: Double, count: Int = CLASSIC_DR_V3_RESPONSE_SAMPLES): FloatArray {
            require(gain.isFinite() && gain >= 1.0 && count >= 2)
            val output = FloatArray(count)
            val span = maximum - minimum
            if (!usable || gain <= 1.0) {
                for (i in output.indices) {
                    val y = span * i / (count - 1)
                    output[i] = classicV3RecoveredLuminance(y, gain).toFloat()
                }
                return output
            }
            val maxSlope = (values.last() - values.first()) / span
            val minSlope = maxOf(maxSlope * 1.0e-4, 1.0e-7)
            var previous = 0.0
            for (i in output.indices) {
                val y = span * i / (count - 1)
                val baseline = classicV3RecoveredLuminance(y, gain)
                var placed = baseline
                if (y > CLASSIC_DR_V3_SHOULDER_START) {
                    val target = classicV3RecoveredLuminance(sample(y), gain)
                    if (target.isFinite() && target >= values.first() && target <= values.last()) {
                        var low = 0
                        var high = values.lastIndex
                        while (high - low > 1) {
                            val middle = (low + high) ushr 1
                            if (values[middle] <= target) low = middle else high = middle
                        }
                        val x0 = minimum + span * low / values.lastIndex
                        val x1 = minimum + span * high / values.lastIndex
                        val slope = (values[high] - values[low]) / (x1 - x0)
                        if (slope.isFinite() && slope >= minSlope) {
                            val candidate = x0 + (target - values[low]) / slope
                            if (candidate.isFinite()) placed = candidate.coerceIn(baseline, y)
                        }
                    }
                }
                // Preserve exact V3 shadows and make the transfer monotone after local inverse fallbacks.
                if (y <= CLASSIC_DR_V3_SHOULDER_START) placed = y
                placed = placed.coerceIn(maxOf(baseline, previous), y)
                output[i] = placed.toFloat()
                previous = placed
            }
            return output
        }
    }

    fun processProtectedLuminance(
        protected: Double,
        gain: Double,
        mode: ProcessingMode,
    ): Double {
        require(protected.isFinite() && gain.isFinite() && gain >= 1.0)
        if (gain == 1.0 || mode == ProcessingMode.OFF) return protected
        val recovered = protected * gain
        return when (mode) {
            ProcessingMode.OFF -> protected
            ProcessingMode.FILM_NATIVE -> recovered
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
        val coefficient = 0.0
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
