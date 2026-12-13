package com.unspektrawesome.settings

import com.unspektrawesome.camera.IntRange
import com.unspektrawesome.camera.Size2d
import com.unspektrawesome.camera.session.RawSessionConfiguration
import org.json.JSONObject

/** A copy with the changed options. */
fun RawSessionConfiguration.edited(
    companionFormat: Int = this.companionFormat,
    auxiliaryJpegSize: Size2d? = this.auxiliaryJpegSize,
    previewRequestTemplate: Int = this.previewRequestTemplate,
    rawStreamUseCase: Long = this.rawStreamUseCase,
    photoSize: Size2d? = this.photoSize,
    packedRawBits: Int = this.packedRawBits,
    companionSize: Size2d? = this.companionSize,
    physicalCompanion: Boolean = this.physicalCompanion,
    targetCompanion: Boolean = this.targetCompanion,
    allowUnadvertisedRaw: Boolean = this.allowUnadvertisedRaw,
    rawReaderUsage: Long = this.rawReaderUsage,
    jpegReaderUsage: Long = this.jpegReaderUsage,
    startupDelayMs: Int = this.startupDelayMs,
) = RawSessionConfiguration(companionFormat, if (companionFormat == 0) null else companionSize ?: Size2d(640, 480),
    physicalCompanion && companionFormat != 0, fpsRange, allowUnadvertisedRaw, rawReaderUsage, auxiliaryJpegSize, jpegReaderUsage,
    startupDelayMs, targetCompanion, previewRequestTemplate, rawStreamUseCase, photoSize, packedRawBits)

/** Sessions and vendor tags for sensor sizes that Android does not offer. */
object FullSizeSession {
    const val SENSOR_MODE_KEY = "org.codeaurora.qcamera3.sensor_meta_data.current_mode"
    const val REMOSAIC_KEY = "xiaomi.remosaic.enabled"
    /** Xiaomi's session type that accepts a full-size photo stream beside the viewfinder. */
    const val PHOTO_STREAM_OPMODE = "33011"
    private const val GPU_READER_USAGE = 1048579L
    /** Newer Xiaomi camera software needs this use case and the sensor mode before it delivers a full-size photo. */
    private const val PHOTO_USE_CASE = 524547L
    private const val NEWER_VENDOR_USE_CASE = 65547L
    private const val FULL_SIZE_VENDOR_USE_CASE = 65540L

    /** Xiaomi phones accept these tags although they leave them out of the list of request keys. */
    val xiaomi: Boolean get() = android.os.Build.MANUFACTURER.equals("xiaomi", ignoreCase = true)

    fun needsPhotoUseCase(reportedUseCases: LongArray?) = reportedUseCases?.contains(NEWER_VENDOR_USE_CASE) == true

    /** Older Xiaomi camera software crashes when the viewfinder runs at the full size, but it accepts a photo stream. */
    fun acceptsFullSizeViewfinder(xiaomi: Boolean, reportedUseCases: LongArray?) =
        !xiaomi || reportedUseCases?.contains(FULL_SIZE_VENDOR_USE_CASE) == true

    /** The small ISP stream keeps focus, exposure and white balance running while the viewfinder shows the full size. */
    fun viewfinder() = RawSessionConfiguration(android.graphics.ImageFormat.PRIVATE, Size2d(640, 480), false, IntRange(30, 30), true,
        GPU_READER_USAGE, null, 3L, 500)

    fun photo(size: Size2d, useCase: Boolean) = RawSessionConfiguration(0, null, false, IntRange(30, 30), true, GPU_READER_USAGE,
        null, 3L, 0, true, 1, if (useCase) PHOTO_USE_CASE else 0L, size, 0)

    /** Starting point for a session set up by hand on a stream that Android offers. */
    fun custom(stream: com.unspektrawesome.camera.RawOutput?) = viewfinder().edited(allowUnadvertisedRaw = stream == null, startupDelayMs = 0)

    /** Sets the sensor mode for a full-size viewfinder. A null [mode] removes the tags that only suit the full size. */
    fun withSensorMode(overrides: VendorOverrides, mode: Int?, xiaomi: Boolean): VendorOverrides {
        val targets = setOf(VendorTagTarget.SESSION, VendorTagTarget.REQUEST)
        val others = overrides.tags.filterNot { it.key.trim() == SENSOR_MODE_KEY && it.target in targets }
        if (mode == null) return overrides.copy(tags = others.filterNot { it.key.trim() == REMOSAIC_KEY && it.target in targets })
            .disabledWhenEmpty()
        if (!xiaomi || others.size + targets.size > VendorOverrides.MAX_TAGS) return overrides
        return overrides.copy(enabled = true, tags = others + targets.map {
            VendorTagOverride(SENSOR_MODE_KEY, it, VendorValueType.I32_ARRAY, "[$mode]")
        })
    }

    /**
     * Adds the full-size readout tags for photos and their session type, or removes them. The modes are null when the
     * phone picks them. Otherwise the viewfinder states its own mode too, because the sensor stays in the photo's mode.
     */
    fun withPhotoReadout(overrides: VendorOverrides, enabled: Boolean, photoMode: Int? = null,
                         viewfinderMode: Int? = null): VendorOverrides {
        val others = overrides.tags.filterNot {
            it.key.trim() == REMOSAIC_KEY && it.target == VendorTagTarget.PHOTO ||
                it.key.trim() == SENSOR_MODE_KEY && it.target in setOf(VendorTagTarget.PHOTO, VendorTagTarget.REQUEST)
        }
        if (!enabled) return overrides.copy(tags = others,
            opMode = if (overrides.opMode.trim() == PHOTO_STREAM_OPMODE) "0" else overrides.opMode).disabledWhenEmpty()
        val modeTags = if (photoMode == null || viewfinderMode == null) emptyList() else listOf(
            VendorTagOverride(SENSOR_MODE_KEY, VendorTagTarget.PHOTO, VendorValueType.I32_ARRAY, "[$photoMode]"),
            VendorTagOverride(SENSOR_MODE_KEY, VendorTagTarget.REQUEST, VendorValueType.I32_ARRAY, "[$viewfinderMode]"))
        if (others.size + 3 > VendorOverrides.MAX_TAGS) return overrides
        return overrides.copy(enabled = true, opMode = if (overrides.opMode.trim() == "0") PHOTO_STREAM_OPMODE else overrides.opMode,
            tags = others + VendorTagOverride(REMOSAIC_KEY, VendorTagTarget.PHOTO, VendorValueType.U8_ARRAY, "[1]") + modeTags)
    }

    private fun VendorOverrides.disabledWhenEmpty() =
        if (tags.isEmpty() && opMode.trim() == "0") copy(enabled = false) else this
}

/** Limits and text parsing for session values typed by hand. */
object RawSessionInput {
    const val MAX_START_DELAY_MS = 5_000
    private const val MAX_ISP_EDGE = 8_192
    private const val MAX_RAW_EDGE = 65_536

    fun startDelay(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 0..MAX_START_DELAY_MS }

    fun ispEdge(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 2..MAX_ISP_EDGE && it % 2 == 0 }

    /** Buffer flags in decimal or hex. */
    fun bufferUsage(text: String): Long? {
        val value = text.trim()
        return if (value.startsWith("0x", ignoreCase = true)) value.drop(2).toLongOrNull(16)?.takeIf { it >= 0 }
            else value.toLongOrNull()?.takeIf { it >= 0 }
    }

    /** RAW frames are read by the processor, which the last four bits have to allow. */
    fun rawBufferUsage(text: String): Long? = bufferUsage(text)?.takeIf { it and 0xfL == 3L }

    fun rawEdge(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 2..MAX_RAW_EDGE && it % 2 == 0 }

    /** What keeps a typed RAW size from being used, or null when it can be used. */
    fun rawSizeError(width: String, height: String, format: com.unspektrawesome.camera.RawFormat): String? {
        val size = Size2d(rawEdge(width) ?: return "Enter even numbers from 2 to 65536.",
            rawEdge(height) ?: return "Enter even numbers from 2 to 65536.")
        return when {
            format == com.unspektrawesome.camera.RawFormat.RAW10 && size.width % 4 != 0 -> "RAW10 needs a width divisible by 4."
            size.area() * 2 > com.unspektrawesome.camera.SensorModes.MAX_RAW_BYTES -> "This size is too large."
            else -> null
        }
    }
}

object RawSessionSettings {
    fun encode(configuration: RawSessionConfiguration): JSONObject = JSONObject().apply {
        put("companionFormat", configuration.companionFormat)
        configuration.companionSize?.let { put("companionWidth", it.width); put("companionHeight", it.height) }
        put("physicalCompanion", configuration.physicalCompanion)
        put("fpsMin", configuration.fpsRange.lower); put("fpsMax", configuration.fpsRange.upper)
        put("allowUnadvertisedRaw", configuration.allowUnadvertisedRaw)
        put("rawReaderUsage", configuration.rawReaderUsage)
        configuration.auxiliaryJpegSize?.let { put("jpegWidth", it.width); put("jpegHeight", it.height) }
        put("jpegReaderUsage", configuration.jpegReaderUsage)
        put("startupDelayMs", configuration.startupDelayMs)
        put("targetCompanion", configuration.targetCompanion)
        put("previewRequestTemplate", configuration.previewRequestTemplate)
        if (configuration.rawStreamUseCase != 0L) put("rawStreamUseCase", configuration.rawStreamUseCase)
        configuration.photoSize?.let { put("photoWidth", it.width); put("photoHeight", it.height) }
        if (configuration.packedRawBits != 0) put("packedRawBits", configuration.packedRawBits)
    }

    fun decode(json: JSONObject?): RawSessionConfiguration? {
        if (json == null) return null
        val companion = json.optInt("companionFormat", 0)
        require(json.has("jpegWidth") == json.has("jpegHeight"))
        require(json.has("photoWidth") == json.has("photoHeight"))
        return RawSessionConfiguration(companion, if (companion == 0) null
            else Size2d(json.getInt("companionWidth"), json.getInt("companionHeight")),
            json.optBoolean("physicalCompanion", false), IntRange(json.getInt("fpsMin"), json.getInt("fpsMax")),
            json.optBoolean("allowUnadvertisedRaw", false), json.optLong("rawReaderUsage", 3L),
            if (json.has("jpegWidth")) Size2d(json.getInt("jpegWidth"), json.getInt("jpegHeight")) else null,
            json.optLong("jpegReaderUsage", 3L), json.optInt("startupDelayMs", 0),
            json.optBoolean("targetCompanion", true), json.optInt("previewRequestTemplate", 1),
            json.optLong("rawStreamUseCase", 0L),
            if (json.has("photoWidth")) Size2d(json.getInt("photoWidth"), json.getInt("photoHeight")) else null,
            json.optInt("packedRawBits", 0))
    }
}
