package com.unspektrawesome.spektra

import kotlin.math.exp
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
    const val CLASSIC_DR_V3_MAX_RESPONSE_BLEND = 0.25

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

    /**
     * V3 baseline is C1 continuous at S and S*2^T. Below S it is exact full recovery.
     * Above S it reduces recovered stops smoothly with a bounded shoulder strength A.
     */
    fun classicV3RecoveredLuminance(
        recovered: Double,
        gain: Double,
        shoulderStart: Double = CLASSIC_DR_V3_SHOULDER_START,
        strength: Double = CLASSIC_DR_V3_SHOULDER_STRENGTH,
        transitionStops: Double = CLASSIC_DR_V3_TRANSITION_STOPS,
    ): Double {
        require(recovered.isFinite() && gain.isFinite() && gain >= 1.0)
        require(shoulderStart > 0.0 && shoulderStart.isFinite())
        require(strength in 0.0..1.0 && transitionStops > 0.0 && transitionStops.isFinite())
        if (gain == 1.0 || recovered <= 0.0 || recovered / gain <= shoulderStart) return recovered
        val excessStops = log2((recovered / gain) / shoulderStart)
        val reduction = if (excessStops < transitionStops) {
            strength * excessStops * excessStops / (2.0 * transitionStops)
        } else {
            strength * (excessStops - transitionStops / 2.0)
        }
        // Never discard more than the capture actually recovered; this is also the safe
        // fallback when a film response LUT is absent or unusable.
        val availableStops = log2(gain) * CLASSIC_DR_V3_SHOULDER_STRENGTH
        val boundedReduction = availableStops * (1.0 - exp(-reduction / availableStops))
        val mapped = recovered * 2.0.pow(-boundedReduction)
        val protected = recovered / gain
        return mapped.coerceIn(protected, recovered)
    }

    /** Validated immutable response sample set; validation happens once at cache/bake time. */
    class NeutralCompositeResponseLut(
        responseY: DoubleArray,
        val minimum: Double = 0.0,
        val maximum: Double = 4.0,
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
    }

    /**
     * Optional response-aware blend. The cached LUT describes neutral input luminance through
     * the active composite response. A regularized local slope controls a small blend back
     * toward full recovery, bounded by [baseline, recovered]. Flat/clipped or absent LUTs
     * fall back safely; this path never numerically inverts the response.
     */
    fun classicV3ResponseAwareLuminance(
        protected: Double,
        gain: Double,
        response: NeutralCompositeResponseLut?,
    ): Double {
        require(protected.isFinite() && gain.isFinite() && gain >= 1.0)
        val recovered = protected * gain
        val baseline = classicV3RecoveredLuminance(recovered, gain)
        if (gain == 1.0) return baseline
        val lut = response ?: return baseline
        if (!lut.usable) return baseline
        val lo = minOf(baseline, recovered)
        val hi = maxOf(baseline, recovered)
        if (hi <= lo) return baseline
        val lowResponse = lut.sample(lo)
        val highResponse = lut.sample(hi)
        if (!lowResponse.isFinite() || !highResponse.isFinite()) return baseline
        val slope = (highResponse - lowResponse) / (hi - lo)
        val scale = maxOf(kotlin.math.abs(highResponse), kotlin.math.abs(lowResponse), 1e-4)
        val normalizedSlope = (slope * (hi - lo) / scale).coerceAtLeast(0.0)
        // Tikhonov-style regularization keeps noise from amplifying the correction;
        // zero/near-zero response slopes are rejected rather than inverted.
        val blend = CLASSIC_DR_V3_MAX_RESPONSE_BLEND *
            (normalizedSlope / (normalizedSlope + 0.10)).coerceIn(0.0, 1.0)
        return (baseline + (recovered - baseline) * blend).coerceIn(lo, hi)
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
