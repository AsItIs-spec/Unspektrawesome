package com.unspektrawesome.settings

import com.unspektrawesome.camera.exposure.AeEngine
import org.json.JSONObject
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/** Digital gain of a lens profile. It continues the ISO range once the sensor has reached the starting ISO. */
data class LensDigitalExposure(
    val enabled: Boolean = false,
    /** ISO from which the gain takes over, or [ISO_LIMIT] for the highest ISO the camera may use. */
    val startIso: Int = ISO_LIMIT,
    /** Most gain that may be added, in stops. Scenes that need less get less. */
    val maxEv: Float = DEFAULT_MAX_EV,
) {
    /** Highest automatic ISO of the sensor, or null while only the camera's own limit applies. */
    val sensorIsoLimit: Int? get() = startIso.takeIf { enabled && it > 0 }

    /** Where the gain takes over on a sensor that reaches [isoLimit]. */
    fun start(isoLimit: Int): Int = minOf(sensorIsoLimit ?: isoLimit, isoLimit)

    /** Highest ISO that can be chosen by hand. It never falls below what the sensor reaches alone. */
    fun highestIso(isoLimit: Int): Int = if (enabled) maxOf(isoLimit, extendedIso(start(isoLimit), maxEv)) else isoLimit

    /**
     * Splits an ISO chosen by hand into the sensor's share and the stops of gain. The sensor goes up to the start, the
     * gain covers what is above it, and the sensor continues only once the gain is used up.
     */
    fun split(iso: Int, isoLimit: Int): Pair<Int, Double> {
        val start = start(isoLimit)
        if (!enabled || iso <= start) return minOf(iso, isoLimit) to 0.0
        val gain = log2(iso.toDouble() / start)
        if (gain <= maxEv) return start to gain
        return (iso / 2.0.pow(maxEv.toDouble())).roundToInt().coerceIn(start, isoLimit) to maxEv.toDouble()
    }

    fun toJson(): JSONObject = JSONObject().put("enabled", enabled).put("startIso", startIso).put("maxEv", maxEv.toDouble())

    companion object {
        const val ISO_LIMIT = -1
        const val MIN_EV = .5f
        const val MAX_EV = 6f
        const val DEFAULT_MAX_EV = 3f

        fun normalizedMaxEv(value: Float): Float =
            if (value.isFinite()) (value.coerceIn(MIN_EV, MAX_EV) * 2).roundToInt() / 2f else DEFAULT_MAX_EV

        fun fromJson(json: JSONObject?): LensDigitalExposure = if (json == null) LensDigitalExposure() else LensDigitalExposure(
            json.optBoolean("enabled", json.optBoolean("autoExposure", false)),
            json.optInt("startIso", ISO_LIMIT).takeIf { it > 0 } ?: ISO_LIMIT,
            normalizedMaxEv(json.optDouble("maxEv", DEFAULT_MAX_EV.toDouble()).toFloat()))
    }
}

/** The ISO that gives the same brightness as [iso] with [gainEv] stops of digital gain. */
fun extendedIso(iso: Int, gainEv: Float): Int =
    if (gainEv > 0f) (iso * 2.0.pow(gainEv.toDouble())).roundToInt() else iso

/** Digital gain of the lens profile in use. It works with Unspektra AE only. */
fun CameraPreferences.lensDigitalExposure(): LensDigitalExposure =
    lensProfiles.firstOrNull { it.id == activeLensProfileId }?.digitalExposure
        ?.takeIf { selectedAeEngine() == AeEngine.SPEKTRA } ?: LensDigitalExposure()
