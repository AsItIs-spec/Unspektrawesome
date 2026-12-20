package com.unspektrawesome.gallery

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.unspektrawesome.UnspektrawesomeApplication
import com.unspektrawesome.capture.DynamicRangeCaptureMetadata
import com.unspektrawesome.capture.JpegMediaStoreWriter
import com.unspektrawesome.preview.PersistedCapture
import com.unspektrawesome.spektra.DynamicRangeMath
import com.unspektrawesome.spektra.SpektraFilmParams
import com.unspektrawesome.vulkan.params.RawColorShaderParameters
import org.json.JSONObject
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/** Four independent, full-resolution developments of one protected app DNG. */
internal object DrComparisonExporter {
    private const val OUTPUT_DIRECTORY = "DCIM/Unspektrawesome/DR Comparisons"

    private data class Variant(
        val mode: DynamicRangeMath.ProcessingMode,
        val suffix: String,
        /** Null uses the recorded protection gain; 1.0 deliberately leaves the protected scene unrecovered. */
        val recoveryGainOverride: Double? = null,
    )

    private val variants = listOf(
        Variant(DynamicRangeMath.ProcessingMode.FILM_NATIVE, "Protected-Native", recoveryGainOverride = 1.0),
        Variant(DynamicRangeMath.ProcessingMode.FILM_NATIVE, "Film-Native"),
        Variant(DynamicRangeMath.ProcessingMode.CLASSIC_DR, "Classic-DR-V1"),
        Variant(DynamicRangeMath.ProcessingMode.CLASSIC_DR_V2, "Classic-DR-V2-Experimental"),
    )

    data class Result(
        val names: List<String>,
        val recoveryGain: Double,
        val fixedFilmExposureEv: Float,
        val outputDirectory: String,
    )

    fun export(context: Context, dngUri: Uri): Result = synchronized(PersistedCapture.exportLock) {
        val appContext = context.applicationContext
        val (capture, _) = RawSourceLibrary.openCapture(appContext, dngUri)
            ?: throw IOException("This DNG has no supported Unspektrawesome RAW recipe.")
        val dr = requireReliableRecovery(capture.metadata.dynamicRange)
        val spektra = capture.metadata.spektra
            ?: throw IOException("This DNG recipe has no saved Spektra settings.")
        val originalParams = runCatching { SpektraFilmParams.fromJson(JSONObject(spektra.settingsJson)) }
            .getOrElse { throw IOException("The DNG's saved Spektra settings could not be read.", it) }
        val fixedFilmExposureEv = originalParams.filmExposureEv +
            if (originalParams.autoExposure) originalParams.autoExposureEv else 0f
        require(fixedFilmExposureEv.isFinite()) { "The saved film exposure is not finite." }

        val rawPixels = ParcelFileDescriptor.AutoCloseInputStream(
            requireNotNull(appContext.contentResolver.openFileDescriptor(dngUri, "r")) {
                "The original DNG is unavailable."
            },
        ).use { input ->
            DngPixels.read(input.channel, capture.raw.getInt(0), capture.raw.getInt(4))
        }
        val writer = JpegMediaStoreWriter(appContext.contentResolver)
        val token = "${capture.capturedAtMillis}-${UUID.randomUUID()}"
        val savedUris = mutableListOf<Uri>()
        val names = mutableListOf<String>()
        val renderer = (appContext as UnspektrawesomeApplication).shaderWarmup.takeRenderer(forExport = true)
        try {
            val renderParams = originalParams.copy(
                // The public renderer API does not return V1's metered EV. Hold a common fixed EV for all variants
                // instead; preserve the recipe's explicit EV and AE bias, but disable film AE.
                filmExposureEv = fixedFilmExposureEv,
                autoExposure = false,
                autoExposureEv = 0f,
                grainEnabled = false,
            )
            val baseFileMetadata = spektra
            val quality = com.unspektrawesome.settings.CameraPreferencesStore(appContext).jpegQuality()

            variants.forEach { variant ->
                // Protected Native's unit gain hits the shader identity guard before recovery or either DR curve.
                val variantRecoveryGain = variant.recoveryGainOverride ?: dr.actualRecoveryGain
                val controls = drShaderControls(variantRecoveryGain, variant.mode)
                val color = copyDirect(capture.color).apply {
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET, controls[0])
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 4, controls[1])
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 8, controls[2])
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 12, controls[3])
                }
                val bitmap = Bitmap.createBitmap(capture.width, capture.height, Bitmap.Config.ARGB_8888)
                try {
                    val rendered = renderer.captureAmazeToBitmap(
                        rawPixels.duplicate().order(ByteOrder.nativeOrder()),
                        copyDirect(capture.raw),
                        color,
                        copyDirect(capture.geometry),
                        renderParams.toByteBuffer(),
                        capture.shading?.let(::copyDirect),
                        bitmap,
                        capture.timeSeconds,
                    )
                    check(rendered) { renderer.diagnostics() }

                    val variantParams = renderParams.copy(dynamicRangeProcessingMode = variant.mode.shaderValue)
                    val variantMetadata = capture.metadata.copy(
                        spektra = baseFileMetadata.copy(settingsJson = variantParams.toJsonObject().toString()),
                        dynamicRange = dr.copy(
                            processingMode = variant.mode.shaderValue,
                            drControls = controls.toList(),
                        ),
                    )
                    val name = "Unspektrawesome-DR-Comparison-$token-${variant.suffix}.jpg"
                    val saved = writer.writeComparison(
                        bitmap = bitmap,
                        metadata = variantMetadata,
                        displayName = name,
                        relativePath = OUTPUT_DIRECTORY,
                        jpegQuality = quality,
                        capturedAtMillis = capture.capturedAtMillis,
                    )
                    savedUris += saved
                    names += name
                } finally {
                    bitmap.recycle()
                }
            }
            Result(names, dr.actualRecoveryGain, fixedFilmExposureEv, OUTPUT_DIRECTORY)
        } catch (failure: Throwable) {
            // These are uniquely named comparison outputs created by this invocation; originals are never touched.
            savedUris.forEach { runCatching { appContext.contentResolver.delete(it, null, null) } }
            throw failure
        } finally {
            renderer.close()
        }
    }

    private fun requireReliableRecovery(dr: DynamicRangeCaptureMetadata?): DynamicRangeCaptureMetadata {
        dr ?: throw IOException("Comparison export rejected: this DNG has no recovery metadata.")
        val measuredTimeRatio = if (dr.actualExposureTimeNs > 0L)
            dr.baselineExposureTimeNs.toDouble() / dr.actualExposureTimeNs else Double.NaN
        val gainMatchesExposure = measuredTimeRatio.isFinite() && measuredTimeRatio > 1.0 &&
            kotlin.math.abs(dr.actualRecoveryGain - measuredTimeRatio) <= measuredTimeRatio * 1e-6
        if (dr.diagnosticsVersion < 2 || !dr.captureProtectionAvailable ||
            !dr.actualRecoveryGain.isFinite() || dr.actualRecoveryGain <= 1.0001 ||
            dr.baselineExposureTimeNs <= 0L || dr.actualExposureTimeNs <= 0L ||
            dr.actualExposureTimeNs >= dr.baselineExposureTimeNs ||
            dr.baselineSensitivity <= 0 || dr.actualSensitivity != dr.baselineSensitivity ||
            !gainMatchesExposure) {
            throw IOException("Comparison export rejected: the DNG does not contain reliable measured recovery metadata.")
        }
        return dr
    }

    private fun drShaderControls(
        gain: Double,
        mode: DynamicRangeMath.ProcessingMode,
    ): FloatArray {
        val scalar = DynamicRangeMath.shaderControlValue(gain, mode).toFloat()
        require(scalar.isFinite()) { "The selected DR mode produced an invalid shader parameter." }
        return floatArrayOf(
            gain.toFloat(),
            DynamicRangeMath.DEFAULT_KNEE.toFloat(),
            scalar,
            mode.shaderValue.toFloat(),
        )
    }

    private fun copyDirect(source: ByteBuffer): ByteBuffer {
        val input = source.duplicate().order(ByteOrder.nativeOrder()).apply { position(0) }
        return ByteBuffer.allocateDirect(input.remaining()).order(ByteOrder.nativeOrder()).apply {
            put(input)
            position(0)
        }
    }
}
