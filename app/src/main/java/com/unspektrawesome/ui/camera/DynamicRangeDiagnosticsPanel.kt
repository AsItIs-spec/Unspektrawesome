package com.unspektrawesome.ui.camera

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.BasicText

@Composable
internal fun DynamicRangeDiagnosticsPanel() {

    val context = LocalContext.current
    val store = remember { com.unspektrawesome.gallery.GalleryStore.get(context) }
    val shots by store.shots.collectAsState()
    val newest = shots.firstOrNull()
    var loaded by remember { mutableStateOf<Pair<String, com.unspektrawesome.preview.PersistedCapture?>?>(null) }
    LaunchedEffect(store, newest?.id) {
        val shot = newest
        loaded = shot?.let { item -> item.id to withContext(Dispatchers.IO) {
            runCatching { store.recipe(item.id) }.getOrNull()
        } }
    }
    val capture = loaded?.takeIf { it.first == newest?.id }?.second
    val loading = newest != null && loaded?.first != newest.id
    val dr = capture?.metadata?.dynamicRange
    val report = remember(newest?.id, capture, dr, loading) {
        if (newest == null) "No saved captures found."
        else if (loading) "Loading the last saved capture diagnostics…"
        else if (dr == null) "The newest saved capture has no DR diagnostic metadata. Capture a new photo to record diagnostics."
        else buildString {
            appendLine("DR Diagnostics — last saved capture")
            appendLine("Capture ID: ${newest.id}")
            appendLine("Captured at: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(newest.capturedAt))}")
            appendLine("Selected DR: DR${dr.selectedDrPercent ?: "unavailable"} (${if (dr.selectedDrEnabled == true) "enabled" else if (dr.selectedDrEnabled == false) "disabled" else "enable state unavailable"})")
            appendLine("Planned capture DR: ${dr.effectiveCaptureDrPercent?.let { "DR$it" } ?: "unavailable (capture request metadata missing)"}")
            appendLine("Protection method: ${dr.protectionMode.ifBlank { "unavailable" }}")
            appendLine("Measured achieved DR: ${dr.achievedDrPercent?.let { "DR${String.format(java.util.Locale.ROOT, "%.2f", it)}" } ?: "unavailable"}")
            appendLine("Camera2 DR target: ${if (dr.diagnosticsVersion == 0) "unavailable" else "DR${dr.requestedDrPercent} (${String.format(java.util.Locale.ROOT, "%.3f", dr.requestedDrStops)} stops)"}")
            appendLine("Processing mode: ${when (dr.processingMode) { 0 -> "OFF"; 1 -> "FILM_NATIVE"; 2 -> "CLASSIC_DR_V1"; 3 -> "CLASSIC_DR_V2_EXPERIMENTAL"; 4 -> "CLASSIC_DR_V3_FILM_AWARE"; else -> "Unknown (${dr.processingMode})" }}")
            appendLine("Exposure compensation (requested / clamped / returned): ${dr.requestedExposureCompensation ?: "unavailable"} / ${dr.clampedExposureCompensation ?: "unavailable"} / ${dr.returnedExposureCompensation ?: "unavailable"}")
            appendLine("Baseline shutter: ${formatDiagnosticShutter(dr.baselineExposureTimeNs)}; ISO ${dr.baselineSensitivity.takeIf { it > 0 } ?: "unavailable"}")
            appendLine("Actual shutter: ${formatDiagnosticShutter(dr.actualExposureTimeNs)}; ISO ${dr.actualSensitivity.takeIf { it > 0 } ?: "unavailable"}")
            appendLine("AE mode requested / returned: ${dr.requestedAeMode?.let(::aeModeName) ?: "unavailable"} / ${dr.returnedAeMode?.let(::aeModeName) ?: "unavailable"}")
            appendLine("AE state: ${dr.aeState?.let(::aeStateName) ?: "unavailable"}")
            appendLine("Achieved protection: ${if (dr.diagnosticsVersion == 0) "unavailable (capture metadata missing)" else "${String.format(java.util.Locale.ROOT, "%.3f", dr.actualDrStops)} stops"}")
            appendLine("Actual recovery gain: ${if (dr.diagnosticsVersion == 0) "unavailable (capture metadata missing)" else "${String.format(java.util.Locale.ROOT, "%.5f", dr.actualRecoveryGain)}×"}")
            appendLine("captureProtectionAvailable: ${if (dr.diagnosticsVersion == 0) "unavailable (capture metadata missing)" else dr.captureProtectionAvailable}")
            if (dr.bypassReason.startsWith("SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED")) {
                appendLine("WARNING: shutter reduction occurred but recovery validation failed; this is not a validated DR-protected capture.")
            }
            val bypassReason = when {
                dr.diagnosticsVersion == 0 -> "not recorded (capture metadata missing)"
                dr.bypassReason.isNotBlank() -> bypassReasonDescription(dr.bypassReason)
                dr.captureProtectionAvailable -> "None — protection was available"
                else -> "No bypass reason recorded although capture protection is unavailable"
            }
            appendLine("Protection/recovery bypass reason: $bypassReason")
            appendLine("Capture verdict: ${when {
                dr.diagnosticsVersion == 0 -> "unavailable — capture metadata missing"
                dr.selectedDrEnabled == false && (dr.selectedDrPercent ?: dr.requestedDrPercent) > 100 ->
                    "DR disabled by user switch — selected DR${dr.selectedDrPercent ?: dr.requestedDrPercent}; captured at DR100 baseline"
                (dr.effectiveCaptureDrPercent ?: dr.requestedDrPercent) <= 100 -> "DR100 baseline — no capture protection required"
                dr.captureProtectionAvailable -> "protected exposure validated; measured DR ${String.format(java.util.Locale.ROOT, "%.3f", dr.actualDrStops)} stops"
                else -> "not protected/validated — ${bypassReasonDescription(dr.bypassReason.ifBlank { "PROTECTION_RESULT_UNAVAILABLE" })}"
            }}")
            val v3Requested = dr.processingMode == 4 && dr.selectedDrEnabled == true &&
                (dr.selectedDrPercent ?: 100) > 100
            val responseMapAvailable = dr.drControls?.getOrNull(2)?.let { it >= 0.5f }
            val shaderGain = dr.drControls?.getOrNull(0)
            appendLine("V3 render verdict: ${when {
                !v3Requested -> "not applicable — V3 recovery was not selected and enabled above DR100"
                shaderGain != null && shaderGain <= 1f -> "V3 active, but no recovery gain was available; baseline V3 identity path"
                responseMapAvailable == true && dr.v3PlacementFallbackReason.isNullOrBlank() -> "film-response placement map selected"
                responseMapAvailable == true -> "map marker is set, but diagnostic reports fallback: ${dr.v3PlacementFallbackReason}"
                responseMapAvailable == false -> "baseline V3 selected; fallback reason: ${dr.v3PlacementFallbackReason ?: "not recorded"}"
                else -> "unavailable — shader controls were not recorded"
            }}")
            appendLine("[DRCurve] fallback reason: ${dr.v3PlacementFallbackReason ?: if (responseMapAvailable == true) "none — response map selected" else "not recorded for this capture"}")
            appendLine("[DRCurve] f(y)/R(f(y))_linear anchors: ${dr.v3PlacementAnchors.takeIf { it.isNotEmpty() }?.joinToString("; ") ?: "unavailable"}")
            appendLine("Final Vulkan drControls vec4: ${dr.drControls?.let { controls -> "[${controls.joinToString(", ") { String.format(java.util.Locale.ROOT, "%.6f", it) }}]" } ?: "unavailable (not recorded in this capture)"}")
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BasicText(report, style = TextStyle(color = CameraColors.Text, fontSize = 12.sp, lineHeight = 18.sp,
            fontFamily = FontFamily.Monospace))
        Button(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("DR Diagnostics", report))
        }, modifier = Modifier.heightIn(min = 48.dp)) {
            BasicText("Copy Diagnostics")
        }
    }
}

private fun bypassReasonDescription(code: String): String = when (code) {
    "" -> "None — protection was available"
    "REQUESTED_DR_100" -> "Requested DR is 100% (protection disabled)"
    "DR_SELECTION_DISABLED" -> "DR was selected but its enable switch was off in the saved capture settings"
    "PREVIEW_FRAME_CAPTURE_NO_STILL_PROTECTION" -> "The photo used an already-running preview request; the still-request DR protection control was not applied"
    "DR_PROCESSING_MODE_OFF" -> "Saved processing mode was OFF; Vulkan received identity DR controls"
    "AE_MODE_NOT_ON" -> "Camera2 auto exposure was not active"
    "MANUAL_EXPOSURE_PROTECTION_DISABLED" -> "Manual exposure is preserved; enable Apply DR to manual exposure to allow a capture-only shutter override"
    "BASELINE_EXPOSURE_UNAVAILABLE" -> "No valid manual/automatic baseline shutter and ISO were available"
    "AUTOMATIC_BASELINE_UNAVAILABLE" -> "No completed preview result matched the active exposure-control generation"
    "MANUAL_SENSOR_CONTROL_UNAVAILABLE" -> "The camera does not support manual sensor exposure controls for this manual capture"
    "SHUTTER_LIMITS_UNAVAILABLE" -> "The sensor did not report usable shutter limits"
    "SENSOR_RESULT_VALIDATION_PENDING" -> "Sensor shutter request issued; waiting for the returned still result"
    "AE_COMPENSATION_RESULT_VALIDATION_PENDING" -> "AE compensation fallback issued; returned exposure still requires validation"
    "PROTECTION_RESULT_UNAVAILABLE" -> "Shutter override was requested but returned exposure metadata could not be validated"
    "SHUTTER_REDUCTION_NOT_ACHIEVED" -> "The sensor did not apply a measurable shutter reduction"
    "SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_ISO" -> "Shutter was reduced, but returned ISO differed; recovery validation failed. This capture must not be treated as normal DR100"
    "SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_METADATA" -> "Shutter was reduced, but returned exposure metadata was incomplete; recovery validation failed"
    "SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_AE_MODE" -> "Shutter was reduced, but returned AE mode differed from the manual protected-still request; recovery validation failed"
    "RECOVERY_VALIDATION_FAILED_AE_MODE" -> "Returned AE mode did not validate the protected-still request"
    "RECOVERY_VALIDATION_FAILED_METADATA" -> "Returned exposure metadata was incomplete"
    "CAPTURE_FLASH_ACTIVE" -> "Capture flash was active"
    "AE_COMPENSATION_UNAVAILABLE" -> "Exposure compensation is unsupported or has no usable range"
    "RETURNED_ISO_DIFFERS" -> "Returned ISO differed from baseline ISO"
    "SHUTTER_TIME_UNAVAILABLE" -> "Baseline or returned shutter time was unavailable"
    "NO_FIXED_ISO_SHUTTER_PROTECTION" -> "Protection was requested; capture did not report usable fixed-ISO exposure reduction"
    else -> code
}

private fun formatDiagnosticShutter(exposureNs: Long): String =
    if (exposureNs <= 0L) "unavailable" else String.format(java.util.Locale.ROOT, "%.6f s", exposureNs / 1_000_000_000.0)

private fun aeModeName(mode: Int): String = when (mode) {
    0 -> "OFF (0)"
    1 -> "ON (1)"
    2 -> "ON_AUTO_FLASH (2)"
    3 -> "ON_ALWAYS_FLASH (3)"
    4 -> "ON_AUTO_FLASH_REDEYE (4)"
    5 -> "ON_EXTERNAL_FLASH (5)"
    else -> "Unknown ($mode)"
}

private fun aeStateName(state: Int): String = when (state) {
    0 -> "INACTIVE (0)"
    1 -> "SEARCHING (1)"
    2 -> "CONVERGED (2)"
    3 -> "LOCKED (3)"
    4 -> "FLASH_REQUIRED (4)"
    5 -> "PRECAPTURE (5)"
    else -> "Unknown ($state)"
}
