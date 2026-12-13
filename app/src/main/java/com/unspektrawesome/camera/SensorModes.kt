package com.unspektrawesome.camera

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager

/** One readout mode of the sensor. [index] is the number the sensor mode vendor tag takes. */
data class SensorMode(val index: Int, val size: Size2d, val framesPerSecond: Int)

/** Reads the sensor modes some phones publish beside Android's own list of RAW sizes. */
object SensorModes {
    private val TABLE = CameraCharacteristics.Key("org.quic.camera2.sensormode.info.SensorModeTable", IntArray::class.java)
    /** Largest RAW image that photo processing accepts. */
    const val MAX_RAW_BYTES = 300L * 1024 * 1024

    fun read(manager: CameraManager, route: CameraRoute): List<SensorMode> =
        listOf(route.characteristicsCameraId, route.openCameraId).distinct().firstNotNullOfOrNull { id ->
            runCatching { manager.getCameraCharacteristics(id).get(TABLE) }.getOrNull()?.let(::parse)?.takeIf { it.isNotEmpty() }
        }.orEmpty()

    /** The table starts with the number of modes and the values per mode, which are width, height and frame rate. */
    fun parse(table: IntArray): List<SensorMode> {
        if (table.size < 2) return emptyList()
        val count = table[0]
        val values = table[1]
        if (count <= 0 || values < 3 || table.size < 2 + count.toLong() * values) return emptyList()
        return List(count) { index ->
            val start = 2 + index * values
            Triple(table[start], table[start + 1], table[start + 2])
        }.mapIndexedNotNull { index, (width, height, fps) ->
            if (width > 0 && height > 0 && fps > 0) SensorMode(index, Size2d(width, height), fps) else null
        }
    }

    /** The first mode of each size larger than every RAW size Android offers for this camera. */
    fun beyondAdvertised(modes: List<SensorMode>, advertised: List<RawOutput>): List<SensorMode> {
        val largest = advertised.maxOfOrNull { it.size.area() } ?: 0L
        return modes.filter { it.size.area() > largest && it.size.area() * 2 <= MAX_RAW_BYTES }
            .distinctBy { it.size }.sortedByDescending { it.size.area() }
    }
}
