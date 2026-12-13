package com.unspektrawesome.settings

import android.content.Context
import android.os.Build
import com.unspektrawesome.camera.session.Camera2RawSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** One way to run a camera ID. A RAW stream or vendor setting can select a sensor mode with its own ISO limit. */
data class SensorIsoMode(val routeId: String, val stream: RawStreamSelection, val vendorOverrides: VendorOverrides = VendorOverrides.NONE) {
    internal val key: String = listOf(routeId, stream.format, stream.width, stream.height, stream.maximumResolutionMode,
        vendorOverrides.active().let { if (it == VendorOverrides.NONE) "" else it.toJson().toString() }).joinToString("|")
}

/** The highest ISO a camera stated for one [SensorIsoMode], valid for the [advertised] maximum it had at that time. */
data class SensorIsoLimit(val advertised: Int, val limit: Int, val system: String)

/**
 * The highest ISO of each camera, as answered by the camera itself. Kept apart from lens profiles and lens scans, so
 * editing, adding or scanning lenses can never change it. A camera without an answer is asked when it next opens.
 */
object SensorIsoLimits {
    private const val FILE = "sensor_iso_limits"
    private const val VERSION = 1
    private val mutableLimits = MutableStateFlow<Map<String, SensorIsoLimit>>(emptyMap())
    val limits: StateFlow<Map<String, SensorIsoLimit>> = mutableLimits.asStateFlow()
    @Volatile private var context: Context? = null
    private val system: String get() = "$VERSION:${Build.FINGERPRINT}"

    fun install(value: Context) {
        val application = value.applicationContext
        context = application
        mutableLimits.value = application.getSharedPreferences(FILE, Context.MODE_PRIVATE).all.mapNotNull { (key, saved) ->
            decode(saved as? String)?.let { key to it }
        }.toMap()
    }

    /** Answers and remembers the ISO limit for a camera session running in [mode]. */
    fun source(mode: SensorIsoMode): Camera2RawSession.IsoLimitSource = object : Camera2RawSession.IsoLimitSource {
        override fun limit(advertisedMax: Int): Int = resolve(limits.value, mode, advertisedMax)
        override fun needsAnswer(advertisedMax: Int): Boolean = SensorIsoLimits.needsAnswer(mode, advertisedMax)
        override fun answered(advertisedMax: Int, limit: Int) =
            record(mode.key, SensorIsoLimit(advertisedMax, limit, system))
    }

    /**
     * Highest ISO of [mode], or the advertised maximum until that mode has answered. Answers are never shared: camera
     * IDs of one lens can run its sensor in different modes and still advertise the same maximum.
     */
    fun resolve(limits: Map<String, SensorIsoLimit>, mode: SensorIsoMode, advertisedMax: Int): Int =
        limits[mode.key]?.takeIf { it.advertised == advertisedMax }?.limit ?: advertisedMax

    /** Whether [mode] still has to state its limit for the maximum it advertises now. */
    fun needsAnswer(mode: SensorIsoMode, advertisedMax: Int): Boolean = needsAnswer(limits.value, mode, advertisedMax, system)

    internal fun needsAnswer(limits: Map<String, SensorIsoLimit>, mode: SensorIsoMode, advertisedMax: Int, system: String): Boolean =
        limits[mode.key]?.let { it.advertised != advertisedMax || it.system != system } ?: true

    @Synchronized private fun record(key: String, value: SensorIsoLimit) {
        mutableLimits.value = mutableLimits.value + (key to value)
        context?.getSharedPreferences(FILE, Context.MODE_PRIVATE)?.edit()?.putString(key, encode(value))?.apply()
    }

    internal fun encode(value: SensorIsoLimit): String = JSONObject()
        .put("advertised", value.advertised).put("limit", value.limit).put("system", value.system).toString()

    internal fun decode(text: String?): SensorIsoLimit? = runCatching {
        val json = JSONObject(requireNotNull(text))
        SensorIsoLimit(json.getInt("advertised"), json.getInt("limit"), json.getString("system"))
            .takeIf { it.advertised > 0 && it.limit > 0 }
    }.getOrNull()
}
