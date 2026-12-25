package com.unspektrawesome.capture

import com.unspektrawesome.spektra.SpektraFilmParams
import com.unspektrawesome.spektra.SpektraLook
import org.json.JSONObject
import kotlin.math.roundToInt

data class CaptureMetadata(
    val sensorTimestampNs: Long,
    val exposureTimeNs: Long?,
    val sensitivityIso: Int?,
    val focalLengthMm: Float?,
    val lensModel: String,
    val aperture: Float? = null,
    val equivalentFocalLengthMm: Float? = null,
    val identity: CaptureIdentity? = null,
    val spektra: SpektraShotMetadata? = null,
    val utcOffsetSeconds: Int? = null,
    val location: CaptureLocation? = null,
    val colorCalibration: String? = null,
    val dcpId: String? = null,
    val lensProfile: LensProfileShotMetadata? = null,
    val merge: MergeShotMetadata? = null,
    /** Digital gain added to the picture on top of [sensitivityIso], in stops. */
    val digitalGainEv: Float = 0f,
    /** Capture-specific DR metadata; null on older captures and when no DR request was selected. */
    val dynamicRange: DynamicRangeCaptureMetadata? = null,
) {
    /** ISO of the finished picture, with its digital gain. */
    val pictureIso: Int? get() = sensitivityIso?.let { com.unspektrawesome.settings.extendedIso(it, digitalGainEv) }

    fun toJson(): JSONObject = JSONObject().apply {
        put("timestamp", sensorTimestampNs)
        put("exposure", exposureTimeNs)
        put("iso", sensitivityIso)
        if (digitalGainEv > 0f) put("digitalGainEv", digitalGainEv.toDouble())
        dynamicRange?.let { put("dynamicRange", it.toJson()) }
        put("focalLength", focalLengthMm?.takeIf { it.isFinite() })
        put("lens", lensModel)
        put("utcOffsetSeconds", utcOffsetSeconds)
        put("colorCalibration", colorCalibration)
        put("dcpId", dcpId)
        put("aperture", aperture?.takeIf { it.isFinite() })
        put("equivalentFocalLength", equivalentFocalLengthMm?.takeIf { it.isFinite() })
        identity?.let { put("identity", it.toJson()) }
        spektra?.let { put("spektra", it.toJson()) }
        location?.let { put("location", it.toJson()) }
        lensProfile?.let { put("lensProfile", it.toJson()) }
        merge?.let { put("merge", it.toJson()) }
    }

    fun description(): String = buildList {
        if (digitalGainEv > 0f && sensitivityIso != null)
            add(String.format(java.util.Locale.ROOT, "Digital gain: +%.1f EV (sensor ISO %d)", digitalGainEv, sensitivityIso))
        identity?.let {
            add("Device: ${it.marketingName}")
            add("Codename: ${it.codename}")
        }
        colorCalibration?.let { add("Color calibration: $it") }
        dynamicRange?.let {
            add("Dynamic Range: DR${it.requestedDrPercent} (actual ${String.format(java.util.Locale.ROOT, "%.2f", it.actualDrStops)} EV)")
            if (!it.captureProtectionAvailable) add("Capture highlight protection: unavailable or limited; no recovery applied")
        }
        lensProfile?.let {
            add("Lens profile: ${it.name}")
            add("RAW stream: ${it.rawFormat} ${it.rawWidth} × ${it.rawHeight}")
            add("RAW crop: ${it.cropWidth} × ${it.cropHeight} (${it.cropFactor}×)")
        }
        merge?.let { addAll(it.description()) }
        spektra?.let {
            add("Spektra: ${if (it.enabled) "Enabled" else "Disabled"}")
            it.profile?.let { name -> add("Preset: $name") }
            val look = "FILM: ${it.film}; FORMAT: ${it.format}"
            add(if (it.print.isEmpty()) look else "$look; PRINT: ${it.print}")
            addAll(it.effectDescription())
        }
    }.joinToString("; ")

    companion object {
        fun fromJson(value: JSONObject) = CaptureMetadata(
            sensorTimestampNs = value.getLong("timestamp"),
            exposureTimeNs = if (value.isNull("exposure")) null else value.getLong("exposure"),
            sensitivityIso = if (value.isNull("iso")) null else value.getInt("iso"),
            focalLengthMm = value.optionalFloat("focalLength"),
            lensModel = value.getString("lens"),
            aperture = value.optionalFloat("aperture"),
            equivalentFocalLengthMm = value.optionalFloat("equivalentFocalLength"),
            identity = value.optJSONObject("identity")?.let(CaptureIdentity::fromJson),
            spektra = value.optJSONObject("spektra")?.let(SpektraShotMetadata::fromJson),
            utcOffsetSeconds = if (value.isNull("utcOffsetSeconds")) null else value.getInt("utcOffsetSeconds"),
            location = CaptureLocation.fromJson(value.optJSONObject("location")),
            colorCalibration = value.optString("colorCalibration").takeIf { it.isNotBlank() },
            dcpId = value.optString("dcpId").takeIf { it.isNotBlank() },
            lensProfile = value.optJSONObject("lensProfile")?.let(LensProfileShotMetadata::fromJson),
            digitalGainEv = value.optionalFloat("digitalGainEv") ?: 0f,
            dynamicRange = value.optJSONObject("dynamicRange")?.let {
                runCatching { DynamicRangeCaptureMetadata.fromJson(it) }.getOrNull()
            },
            merge = value.optJSONObject("merge")?.let { runCatching { MergeShotMetadata.fromJson(it) }.getOrNull() },
        )

        private fun JSONObject.optionalFloat(key: String): Float? =
            if (isNull(key)) null else getDouble(key).toFloat().takeIf { it.isFinite() }
    }
}

data class DynamicRangeCaptureMetadata(
    val requestedDrPercent: Int,
    val requestedDrStops: Double,
    val actualDrStops: Double,
    val actualRecoveryGain: Double,
    val baselineExposureTimeNs: Long,
    val actualExposureTimeNs: Long,
    val baselineSensitivity: Int,
    val actualSensitivity: Int,
    val processingMode: Int,
    val algorithmVersion: Int = 1,
    val captureProtectionAvailable: Boolean,
    val selectedDrPercent: Int? = null,
    val selectedDrEnabled: Boolean? = null,
    val effectiveCaptureDrPercent: Int? = null,
    /** Fractional measured DR percentage, retained even when it does not match the requested target. */
    val achievedDrPercent: Double? = null,
    val requestedExposureCompensation: Int? = null,
    val clampedExposureCompensation: Int? = null,
    val returnedExposureCompensation: Int? = null,
    val aeState: Int? = null,
    val requestedAeMode: Int? = null,
    val returnedAeMode: Int? = null,
    val bypassReason: String = "",
    val protectionMode: String = "",
    val drControls: List<Float>? = null,
    val diagnosticsVersion: Int = 0,
    val v3PlacementFallbackReason: String? = null,
    val v3PlacementAnchors: List<String> = emptyList(),
) {
    fun toJson() = JSONObject().apply {
        put("requestedDrPercent", requestedDrPercent)
        put("requestedDrStops", requestedDrStops)
        put("actualDrStops", actualDrStops)
        put("actualRecoveryGain", actualRecoveryGain)
        put("baselineExposureTimeNs", baselineExposureTimeNs)
        put("actualExposureTimeNs", actualExposureTimeNs)
        put("baselineSensitivity", baselineSensitivity)
        put("actualSensitivity", actualSensitivity)
        put("processingMode", processingMode)
        put("algorithmVersion", algorithmVersion)
        put("captureProtectionAvailable", captureProtectionAvailable)
        put("selectedDrPercent", selectedDrPercent)
        put("selectedDrEnabled", selectedDrEnabled)
        put("effectiveCaptureDrPercent", effectiveCaptureDrPercent)
        put("achievedDrPercent", achievedDrPercent)
        put("requestedExposureCompensation", requestedExposureCompensation)
        put("clampedExposureCompensation", clampedExposureCompensation)
        put("returnedExposureCompensation", returnedExposureCompensation)
        put("aeState", aeState)
        put("requestedAeMode", requestedAeMode)
        put("returnedAeMode", returnedAeMode)
        put("bypassReason", bypassReason)
        put("protectionMode", protectionMode)
        put("drControls", drControls?.let { org.json.JSONArray(it) })
        put("diagnosticsVersion", diagnosticsVersion)
        put("v3PlacementFallbackReason", v3PlacementFallbackReason)
        put("v3PlacementAnchors", org.json.JSONArray(v3PlacementAnchors))
    }

    companion object {
        fun fromJson(value: JSONObject) = DynamicRangeCaptureMetadata(
            value.optInt("requestedDrPercent", 100).coerceIn(100, 1600),
            value.optDouble("requestedDrStops", 0.0).takeIf(Double::isFinite) ?: 0.0,
            value.optDouble("actualDrStops", 0.0).takeIf(Double::isFinite) ?: 0.0,
            value.optDouble("actualRecoveryGain", 1.0).takeIf { it.isFinite() && it >= 1.0 } ?: 1.0,
            value.optLong("baselineExposureTimeNs", 0L).coerceAtLeast(0L),
            value.optLong("actualExposureTimeNs", 0L).coerceAtLeast(0L),
            value.optInt("baselineSensitivity", 0).coerceAtLeast(0),
            value.optInt("actualSensitivity", 0).coerceAtLeast(0),
            value.optInt("processingMode", 0).let { mode ->
                if (mode in 0..4 || mode == 6) mode else 4
            },
            value.optInt("algorithmVersion", 1).coerceAtLeast(1),
            value.optBoolean("captureProtectionAvailable", false),
            if (value.has("selectedDrPercent")) value.optInt("selectedDrPercent").coerceIn(100, 1600) else null,
            if (value.has("selectedDrEnabled")) value.optBoolean("selectedDrEnabled") else null,
            if (value.has("effectiveCaptureDrPercent")) value.optInt("effectiveCaptureDrPercent").coerceIn(100, 1600) else null,
            if (value.has("achievedDrPercent")) value.optDouble("achievedDrPercent").takeIf { it.isFinite() && it >= 100.0 } else null,
            if (value.has("requestedExposureCompensation")) value.optInt("requestedExposureCompensation") else null,
            if (value.has("clampedExposureCompensation")) value.optInt("clampedExposureCompensation") else null,
            if (value.isNull("returnedExposureCompensation")) null else value.optInt("returnedExposureCompensation"),
            if (value.isNull("aeState")) null else value.optInt("aeState"),
            if (value.isNull("requestedAeMode")) null else value.optInt("requestedAeMode"),
            if (value.isNull("returnedAeMode")) null else value.optInt("returnedAeMode"),
            value.optString("bypassReason", ""),
            value.optString("protectionMode", ""),
            value.optJSONArray("drControls")?.let { array -> (0 until array.length()).map { array.optDouble(it, 0.0).toFloat() }.takeIf { it.size == 4 && it.all { component -> component.isFinite() } } },
            value.optInt("diagnosticsVersion", 0),
            value.optString("v3PlacementFallbackReason").takeIf { it.isNotBlank() },
            value.optJSONArray("v3PlacementAnchors")?.let { array ->
                (0 until array.length()).mapNotNull { array.optString(it).takeIf { anchor -> anchor.isNotBlank() } }
            }.orEmpty(),
        )
    }
}

data class SpektraShotMetadata(
    val enabled: Boolean,
    val film: String,
    val format: String,
    val print: String,
    val settingsJson: String,
    /** Custom preset selected when the photo was taken. */
    val profile: String? = null,
) {
    fun effectDescription(): List<String> {
        val params = SpektraFilmParams.fromJson(JSONObject(settingsJson))
        fun diffusion(label: String, active: Boolean, family: Int, strength: Float): String {
            if (!enabled || !active) return "$label: Disabled"
            val name = SpektraLook.diffusionFamilies.getOrElse(family) { "Unknown ($family)" }
            return "$label: $name; Strength: $strength"
        }
        return listOf(
            if (enabled && params.halationEnabled)
                "HALATION: Enabled; Amount: ${params.halationAmount}; Scale: ${params.halationScale}"
            else "HALATION: Disabled",
            diffusion("CAMERA DIFFUSION", params.cameraDiffusionEnabled,
                params.cameraDiffusionFamily, params.cameraDiffusionStrength),
            diffusion("PRINT DIFFUSION", params.printDiffusionEnabled && !params.isMonochromeFilm,
                params.printDiffusionFamily, params.printDiffusionStrength),
        )
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("film", film)
        put("format", format)
        put("print", print)
        put("settings", JSONObject(settingsJson))
        profile?.let { put("profile", it) }
    }

    companion object {
        fun from(params: SpektraFilmParams, profile: String? = null) = SpektraShotMetadata(
            params.enabled,
            SpektraFilmParams.FILM_LABELS.getOrElse(params.film) { "Unknown (${params.film})" },
            SpektraLook.formats.getOrElse(params.filmFormat) { "Unknown (${params.filmFormat})" },
            if (params.isMonochromeFilm) "" else SpektraFilmParams.PAPER_LABELS.getOrElse(params.paper) { "Unknown (${params.paper})" },
            params.toJsonObject().toString(),
            profile.takeIf { params.enabled },
        )

        fun fromJson(value: JSONObject) = SpektraShotMetadata(
            value.getBoolean("enabled"), value.getString("film"), value.getString("format"),
            value.getString("print"), value.getJSONObject("settings").toString(),
            value.optString("profile").takeIf { it.isNotBlank() },
        )
    }
}

/** Multi-frame merge settings at the shutter press and what the merge actually used. */
data class MergeShotMetadata(
    /** Frames to merge, as set in the lens profile. */
    val frames: Int,
    /** Motion sensitivity slider, 0 to 1. */
    val motion: Float,
    /** Frames merged, including the frame shown at the shutter press. 1 means the photo was not merged. */
    val merged: Int,
    /** Average number of frames that contributed to each pixel after moving areas were rejected. */
    val averagePerPixel: Float,
) {
    /** Share of the extra frames' pixels left out because something moved, 0 to 100. */
    val motionRejectedPercent: Int?
        get() = if (merged < 2) null
        else (100f * (1f - (averagePerPixel - 1f) / (merged - 1)).coerceIn(0f, 1f)).roundToInt()

    fun description(): List<String> = buildList {
        add("Frames to merge: $frames frames")
        add("Motion sensitivity: ${(motion * 100).roundToInt()}%")
        add("Frames merged: $merged of $frames")
        motionRejectedPercent?.let { add("Rejected for motion: $it%") }
    }

    fun toJson(): JSONObject = JSONObject().put("frames", frames).put("motion", motion.toDouble())
        .put("merged", merged).put("averagePerPixel", averagePerPixel.toDouble())

    companion object {
        fun fromJson(value: JSONObject) = MergeShotMetadata(value.getInt("frames"), value.getDouble("motion").toFloat(),
            value.getInt("merged"), value.getDouble("averagePerPixel").toFloat())
    }
}
