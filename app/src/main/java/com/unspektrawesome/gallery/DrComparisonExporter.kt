package com.unspektrawesome.gallery

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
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

/** Six independent, full-resolution developments of one protected app DNG. Diagnostics are only invoked here. */
internal object DrComparisonExporter {
    private const val OUTPUT_DIRECTORY = "DCIM/Unspektrawesome/DR Comparisons"
    private val DIAGNOSTIC_DIRECTORY = "${Environment.DIRECTORY_DOWNLOADS}/Unspektrawesome"
    private const val DIAGNOSTIC_DISPLAY_DIRECTORY = "Downloads/Unspektrawesome"
    private const val SAMPLE_AXIS = 256
    private const val TILE_AXIS = 32
    private const val SAMPLE_BYTES = 64

    private data class Variant(
        val mode: DynamicRangeMath.ProcessingMode,
        val suffix: String,
        /** Null uses the recorded protection gain; 1.0 deliberately leaves the protected scene unrecovered. */
        val recoveryGainOverride: Double? = null,
        val rolloff: Float = 0f,
    )

    private val variants = listOf(
        Variant(DynamicRangeMath.ProcessingMode.FILM_NATIVE, "Protected-Native", recoveryGainOverride = 1.0),
        Variant(DynamicRangeMath.ProcessingMode.FILM_NATIVE, "Film-Native"),
        Variant(DynamicRangeMath.ProcessingMode.CLASSIC_DR, "Classic-DR-V1"),
        Variant(DynamicRangeMath.ProcessingMode.CLASSIC_DR_V2, "Classic-DR-V2-Experimental"),
        Variant(DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3, "Classic-DR-V3-Film-Aware"),
        Variant(DynamicRangeMath.ProcessingMode.CLASSIC_DR_V4_FUJI_TONE, "Classic-DR-V4-Fuji-Tone", rolloff = 1f),
    )

    data class Result(
        val names: List<String>,
        val diagnosticNames: List<String>,
        val reportNames: List<String>,
        val recoveryGain: Double,
        val fixedFilmExposureEv: Float,
        val outputDirectory: String,
        val diagnosticDirectory: String,
    )

    internal data class SampleGrid(val sceneValues: FloatArray, val encodedValues: IntArray)

    internal enum class ReportMode { PROTECTED, FILM, V1, V2, V3, V4 }

    internal data class ReportVariant(
        val mode: ReportMode,
        val controls: FloatArray,
        val samples: SampleGrid,
        val sampleWidth: Int,
        val sampleHeight: Int,
        val imageWidth: Int,
        val imageHeight: Int,
        val clippingFractions: DoubleArray,
    )

    internal data class ReportRegion(
        var count: Int = 0,
        var protectedSum: Double = 0.0,
        var recoveredSum: Double = 0.0,
        var v1Sum: Double = 0.0,
        var v2Sum: Double = 0.0,
        var inputSum: Double = 0.0,
        var inputSquareSum: Double = 0.0,
        var encodedSum: Double = 0.0,
        var encodedSquareSum: Double = 0.0,
    )

    private data class VariantDiagnostic(
        val variant: Variant,
        val controls: FloatArray,
        val samples: SampleGrid,
        val sampleWidth: Int,
        val sampleHeight: Int,
        val imageWidth: Int,
        val imageHeight: Int,
        val clippingFractions: DoubleArray,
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
        val diagnosticUris = mutableListOf<Uri>()
        val reportUris = mutableListOf<Uri>()
        var reportThumbnail: Bitmap? = null
        val diagnosticNames = listOf(
            "Unspektrawesome-DR-Comparison-$token-Summary.csv",
            "Unspektrawesome-DR-Comparison-$token-Matched-Samples.csv",
        )
        val renderer = (appContext as UnspektrawesomeApplication).shaderWarmup.takeRenderer(forExport = true)
        try {
            val renderParams = originalParams.copy(
                // Keep one common film EV; comparison runs do not meter AE or synthesize grain.
                filmExposureEv = fixedFilmExposureEv,
                autoExposure = false,
                autoExposureEv = 0f,
                grainEnabled = false,
                drHighlightRolloff = 0f,
            )
            val quality = com.unspektrawesome.settings.CameraPreferencesStore(appContext).jpegQuality()
            val diagnosticVariants = mutableListOf<VariantDiagnostic>()
            val sampleWidth = minOf(SAMPLE_AXIS, capture.width)
            val sampleHeight = minOf(SAMPLE_AXIS, capture.height)
            val sampleCount = Math.multiplyExact(sampleWidth, sampleHeight)
            val diagnosticBuffer = ByteBuffer.allocateDirect(Math.multiplyExact(sampleCount, SAMPLE_BYTES))
                .order(ByteOrder.nativeOrder())

            variants.forEach { variant ->
                // Protected Native's unit gain hits the shader identity guard before recovery or either DR curve.
                val variantRecoveryGain = variant.recoveryGainOverride ?: dr.actualRecoveryGain
                val controls = drShaderControls(variantRecoveryGain, variant.mode)
                val variantParams = com.unspektrawesome.spektra.SpektraCompositeResponseCache.paramsForRender(
                    renderParams.copy(drHighlightRolloff = variant.rolloff), variantRecoveryGain)
                val color = copyDirect(capture.color).apply {
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET, controls[0])
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 4, controls[1])
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 8, controls[2])
                    putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 12, controls[3])
                    if (variant.mode in setOf(DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3,
                            DynamicRangeMath.ProcessingMode.CLASSIC_DR_V4_FUJI_TONE) && variantParams.enabled) {
                        val response = com.unspektrawesome.spektra.SpektraCompositeResponseCache
                            .placement(variantParams, variantRecoveryGain)
                        putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 8, if (response == null) 0f else 1f)
                        if (response != null) response.forEachIndexed { index, sample ->
                            putFloat(RawColorShaderParameters.DYNAMIC_RANGE_RESPONSE_OFFSET + index * Float.SIZE_BYTES, sample)
                        }
                    }
                }
                val bitmap = Bitmap.createBitmap(capture.width, capture.height, Bitmap.Config.ARGB_8888)
                try {
                    diagnosticBuffer.clear()
                    val rendered = renderer.captureAmazeToBitmapWithDiagnostics(
                        rawPixels.duplicate().order(ByteOrder.nativeOrder()),
                        copyDirect(capture.raw), color, copyDirect(capture.geometry),
                        variantParams.toByteBuffer(), capture.shading?.let(::copyDirect), bitmap,
                        capture.timeSeconds, diagnosticBuffer,
                    )
                    check(rendered) { renderer.diagnostics() }
                    diagnosticBuffer.position(0)
                    val samples = readSamples(diagnosticBuffer, sampleWidth, sampleHeight, capture.width,
                        capture.height, bitmap)
                    diagnosticVariants += VariantDiagnostic(variant, controls, samples, sampleWidth, sampleHeight,
                        capture.width, capture.height, clippingFractions(bitmap))
                    if (variant.mode == DynamicRangeMath.ProcessingMode.CLASSIC_DR) {
                        reportThumbnail = DrComparisonReport.makeThumbnail(bitmap)
                    }

                    val savedVariantParams = variantParams.copy(dynamicRangeProcessingMode = variant.mode.shaderValue)
                    val variantMetadata = capture.metadata.copy(
                        spektra = spektra.copy(settingsJson = savedVariantParams.toJsonObject().toString()),
                        dynamicRange = dr.copy(
                            processingMode = variant.mode.shaderValue,
                            drControls = controls.toList(),
                        ),
                    )
                    val name = "Unspektrawesome-DR-Comparison-$token-${variant.suffix}.jpg"
                    val saved = writer.writeComparison(
                        bitmap = bitmap, metadata = variantMetadata, displayName = name,
                        relativePath = OUTPUT_DIRECTORY, jpegQuality = quality,
                        capturedAtMillis = capture.capturedAtMillis,
                    )
                    savedUris += saved
                    names += name
                } finally {
                    bitmap.recycle()
                }
            }

            val metadata = DiagnosticMetadata(
                filmStock = originalParams.film.toString(), filmEv = fixedFilmExposureEv,
                inputHighlights = renderParams.inputHighlights,
                inputHighlightThreshold = renderParams.inputHighlightThreshold,
                inputShadows = renderParams.inputShadows,
                measuredGain = dr.actualRecoveryGain,
                sourceAeEnabled = originalParams.autoExposure,
                aeEnabled = renderParams.autoExposure,
                sourceGrainEnabled = originalParams.grainEnabled,
                grainEnabled = renderParams.grainEnabled,
            )
            val reportVariants = diagnosticVariants.map { item ->
                val mode = when (item.variant.suffix) {
                    "Protected-Native" -> ReportMode.PROTECTED
                    "Film-Native" -> ReportMode.FILM
                    "Classic-DR-V1" -> ReportMode.V1
                    "Classic-DR-V2-Experimental" -> ReportMode.V2
                    "Classic-DR-V3-Film-Aware" -> ReportMode.V3
                    else -> ReportMode.V4
                }
                ReportVariant(mode, item.controls, item.samples, item.sampleWidth, item.sampleHeight,
                    item.imageWidth, item.imageHeight, item.clippingFractions)
            }
            val reportNames = mutableListOf<String>()
            DrComparisonReport.write(
                context = appContext,
                token = token,
                capturedAtMillis = capture.capturedAtMillis,
                thumbnail = requireNotNull(reportThumbnail),
                diagnostics = reportVariants,
                filmStock = metadata.filmStock,
                filmEv = metadata.filmEv,
                measuredGain = metadata.measuredGain,
                highlights = metadata.inputHighlights,
                highlightThreshold = metadata.inputHighlightThreshold,
                shadows = metadata.inputShadows,
                sourceAeEnabled = metadata.sourceAeEnabled,
                aeEnabled = metadata.aeEnabled,
                sourceGrainEnabled = metadata.sourceGrainEnabled,
                grainEnabled = metadata.grainEnabled,
                outputNames = reportNames,
                savedUris = reportUris,
            )
            diagnosticUris += writeCsv(appContext, diagnosticNames[0], "text/csv") { output ->
                writeSummaryCsv(output, diagnosticVariants, metadata, capture.width, capture.height)
            }
            diagnosticUris += writeCsv(appContext, diagnosticNames[1], "text/csv") { output ->
                writeMatchedCsv(output, diagnosticVariants, metadata)
            }
            Result(names, diagnosticNames, reportNames, dr.actualRecoveryGain, fixedFilmExposureEv,
                OUTPUT_DIRECTORY, DIAGNOSTIC_DISPLAY_DIRECTORY)
        } catch (failure: Throwable) {
            (savedUris + diagnosticUris + reportUris).forEach { runCatching { appContext.contentResolver.delete(it, null, null) } }
            throw failure
        } finally {
            reportThumbnail?.recycle()
            renderer.close()
        }
    }

    private data class DiagnosticMetadata(
        val filmStock: String,
        val filmEv: Float,
        val inputHighlights: Float,
        val inputHighlightThreshold: Float,
        val inputShadows: Float,
        val measuredGain: Double,
        val sourceAeEnabled: Boolean,
        val aeEnabled: Boolean,
        val sourceGrainEnabled: Boolean,
        val grainEnabled: Boolean,
    )

    private fun readSamples(
        buffer: ByteBuffer,
        sampleWidth: Int,
        sampleHeight: Int,
        imageWidth: Int,
        imageHeight: Int,
        bitmap: Bitmap,
    ): SampleGrid {
        val count = Math.multiplyExact(sampleWidth, sampleHeight)
        val scene = FloatArray(Math.multiplyExact(count, 16))
        val encoded = IntArray(Math.multiplyExact(count, 3))
        for (sy in 0 until sampleHeight) for (sx in 0 until sampleWidth) {
            val index = sy * sampleWidth + sx
            val base = index * SAMPLE_BYTES
            val protectedR = buffer.getFloat(base)
            val protectedG = buffer.getFloat(base + 4)
            val protectedB = buffer.getFloat(base + 8)
            val offset = index * 16
            scene[offset] = protectedR
            scene[offset + 1] = protectedG
            scene[offset + 2] = protectedB
            scene[offset + 3] = buffer.getFloat(base + 12)
            for (channel in 0 until 4) {
                scene[offset + 4 + channel] = buffer.getFloat(base + 16 + channel * 4)
                scene[offset + 8 + channel] = buffer.getFloat(base + 32 + channel * 4)
                scene[offset + 12 + channel] = buffer.getFloat(base + 48 + channel * 4)
            }
            val x = (((sx + 0.5) * imageWidth) / sampleWidth).toInt().coerceAtMost(imageWidth - 1)
            val y = (((sy + 0.5) * imageHeight) / sampleHeight).toInt().coerceAtMost(imageHeight - 1)
            val pixel = bitmap.getPixel(x, y)
            val colorOffset = index * 3
            encoded[colorOffset] = android.graphics.Color.red(pixel)
            encoded[colorOffset + 1] = android.graphics.Color.green(pixel)
            encoded[colorOffset + 2] = android.graphics.Color.blue(pixel)
        }
        return SampleGrid(scene, encoded)
    }

    private fun clippingFractions(bitmap: Bitmap): DoubleArray {
        val total = bitmap.width.toLong() * bitmap.height
        val counts = LongArray(3)
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (pixel in row) {
                if (android.graphics.Color.red(pixel) == 255) counts[0]++
                if (android.graphics.Color.green(pixel) == 255) counts[1]++
                if (android.graphics.Color.blue(pixel) == 255) counts[2]++
            }
        }
        return DoubleArray(3) { counts[it].toDouble() / total }
    }

    private fun writeSummaryCsv(
        output: java.io.OutputStream,
        diagnostics: List<VariantDiagnostic>,
        metadata: DiagnosticMetadata,
        imageWidth: Int,
        imageHeight: Int,
    ) = output.bufferedWriter(Charsets.UTF_8).use { csv ->
        val metrics = listOf("protected_r", "protected_g", "protected_b", "protected_y",
            "recovered_r", "recovered_g", "recovered_b", "recovered_y",
            "post_dr_r", "post_dr_g", "post_dr_b", "post_dr_y",
            "spektra_input_linear_r", "spektra_input_linear_g", "spektra_input_linear_b", "spektra_input_linear_y",
            "final_encoded_r", "final_encoded_g", "final_encoded_b")
        csv.appendLine((metadataHeaders() + listOf("variant", "processing_mode", "tile_x", "tile_y",
            "actual_samples", "final_clip_r_fraction", "final_clip_g_fraction", "final_clip_b_fraction") +
            metrics.flatMap { listOf("${it}_mean", "${it}_min", "${it}_max") }).joinToString(","))
        for (diagnostic in diagnostics) {
            val tiles = Array(TILE_AXIS * TILE_AXIS) { TileStats(metrics.size) }
            val count = diagnostic.sampleWidth * diagnostic.sampleHeight
            for (index in 0 until count) {
                val sx = index % diagnostic.sampleWidth
                val sy = index / diagnostic.sampleWidth
                val x = (((sx + 0.5) * diagnostic.imageWidth) / diagnostic.sampleWidth).toInt()
                val y = (((sy + 0.5) * diagnostic.imageHeight) / diagnostic.sampleHeight).toInt()
                val tx = (x.toLong() * TILE_AXIS / imageWidth).toInt().coerceAtMost(TILE_AXIS - 1)
                val ty = (y.toLong() * TILE_AXIS / imageHeight).toInt().coerceAtMost(TILE_AXIS - 1)
                tiles[ty * TILE_AXIS + tx].add(diagnostic.samples.sceneValues,
                    diagnostic.samples.encodedValues, index)
            }
            for (ty in 0 until TILE_AXIS) for (tx in 0 until TILE_AXIS) {
                val tile = tiles[ty * TILE_AXIS + tx]
                val fields = metadataFields(metadata, diagnostic) + listOf(
                    diagnostic.variant.suffix, diagnostic.variant.mode.shaderValue.toString(), tx.toString(), ty.toString(),
                    tile.count.toString(),
                ) + diagnostic.clippingFractions.map(::number) + tile.values()
                csv.appendLine(fields.joinToString(",") { csvField(it) })
            }
        }
    }

    private fun writeMatchedCsv(
        output: java.io.OutputStream,
        diagnostics: List<VariantDiagnostic>,
        metadata: DiagnosticMetadata,
    ) = output.bufferedWriter(Charsets.UTF_8).use { csv ->
        csv.appendLine((metadataHeaders() + listOf("variant", "processing_mode", "sample_x", "sample_y",
            "protected_r", "protected_g", "protected_b", "protected_y",
            "recovered_r", "recovered_g", "recovered_b", "recovered_y",
            "post_dr_r", "post_dr_g", "post_dr_b", "post_dr_y",
            "spektra_input_linear_r", "spektra_input_linear_g", "spektra_input_linear_b", "spektra_input_linear_y",
            "final_encoded_r", "final_encoded_g", "final_encoded_b")).joinToString(","))
        for (diagnostic in diagnostics) {
            val count = diagnostic.sampleWidth * diagnostic.sampleHeight
            for (index in 0 until count) {
                val sx = index % diagnostic.sampleWidth
                val sy = index / diagnostic.sampleWidth
                val x = (((sx + 0.5) * diagnostic.imageWidth) / diagnostic.sampleWidth).toInt()
                val y = (((sy + 0.5) * diagnostic.imageHeight) / diagnostic.sampleHeight).toInt()
                val sceneOffset = index * 16
                val encodedOffset = index * 3
                val values = metadataFields(metadata, diagnostic) + listOf(
                    diagnostic.variant.suffix, diagnostic.variant.mode.shaderValue.toString(), x.toString(), y.toString(),
                ) + (0 until 16).map { number(diagnostic.samples.sceneValues[sceneOffset + it].toDouble()) } +
                    (0 until 3).map { diagnostic.samples.encodedValues[encodedOffset + it].toString() }
                csv.appendLine(values.joinToString(",") { csvField(it) })
            }
        }
    }

    private class TileStats(size: Int) {
        var count = 0
        private val sums = DoubleArray(size)
        private val mins = DoubleArray(size) { Double.POSITIVE_INFINITY }
        private val maxs = DoubleArray(size) { Double.NEGATIVE_INFINITY }
        fun add(scene: FloatArray, encoded: IntArray, sampleIndex: Int) {
            count++
            val sceneOffset = sampleIndex * 16
            val encodedOffset = sampleIndex * 3
            for (i in 0 until 19) {
                val value = if (i < 16) scene[sceneOffset + i].toDouble()
                    else encoded[encodedOffset + i - 16].toDouble()
                sums[i] += value
                mins[i] = minOf(mins[i], value)
                maxs[i] = maxOf(maxs[i], value)
            }
        }
        fun values(): List<String> = buildList(sums.size * 3) {
            for (i in sums.indices) {
                if (count == 0) addAll(listOf("", "", ""))
                else addAll(listOf(number(sums[i] / count), number(mins[i]), number(maxs[i])))
            }
        }
    }

    private fun metadataHeaders() = listOf("film_stock_id", "film_ev", "input_highlights", "input_highlight_threshold",
        "input_shadows", "measured_capture_gain", "applied_recovery_gain", "dr_control_gain", "dr_control_knee",
        "dr_control_coefficient_or_q", "dr_control_mode", "source_spektra_ae_enabled", "spektrafilm_ae_enabled",
        "comparison_ae_override", "source_grain_enabled", "grain_enabled", "comparison_grain_override")

    private fun metadataFields(metadata: DiagnosticMetadata, diagnostic: VariantDiagnostic) = listOf(
        metadata.filmStock, number(metadata.filmEv.toDouble()), number(metadata.inputHighlights.toDouble()),
        number(metadata.inputHighlightThreshold.toDouble()), number(metadata.inputShadows.toDouble()),
        number(metadata.measuredGain), number(diagnostic.controls[0].toDouble()),
        number(diagnostic.controls[0].toDouble()), number(diagnostic.controls[1].toDouble()),
        number(diagnostic.controls[2].toDouble()), number(diagnostic.controls[3].toDouble()),
        if (metadata.sourceAeEnabled) "1" else "0", if (metadata.aeEnabled) "1" else "0",
        if (metadata.sourceAeEnabled) "disabled_for_comparison" else "already_disabled",
        if (metadata.sourceGrainEnabled) "1" else "0", if (metadata.grainEnabled) "1" else "0",
        if (metadata.sourceGrainEnabled) "disabled_for_comparison" else "already_disabled",
    )

    private fun number(value: Double): String = java.lang.Double.toString(value)
    private fun csvField(value: String): String = if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
        "\"${value.replace("\"", "\"\"")}\"" else value

    private fun writeCsv(context: Context, name: String, mimeType: String, write: (java.io.OutputStream) -> Unit): Uri {
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = resolver.insert(collection, ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, DIAGNOSTIC_DIRECTORY)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }) ?: throw IOException("MediaStore refused diagnostic CSV $name")
        try {
            resolver.openOutputStream(uri, "w")?.use(write)
                ?: throw IOException("Unable to open diagnostic CSV $name")
            check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1) {
                "Unable to publish diagnostic CSV $name"
            }
            return uri
        } catch (failure: Throwable) {
            resolver.delete(uri, null, null)
            throw failure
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

    private fun drShaderControls(gain: Double, mode: DynamicRangeMath.ProcessingMode): FloatArray {
        val scalar = DynamicRangeMath.shaderControlValue(gain, mode).toFloat()
        require(scalar.isFinite()) { "The selected DR mode produced an invalid shader parameter." }
        return floatArrayOf(gain.toFloat(), DynamicRangeMath.DEFAULT_KNEE.toFloat(), scalar, mode.shaderValue.toFloat())
    }

    private fun copyDirect(source: ByteBuffer): ByteBuffer {
        val input = source.duplicate().order(ByteOrder.nativeOrder()).apply { position(0) }
        return ByteBuffer.allocateDirect(input.remaining()).order(ByteOrder.nativeOrder()).apply {
            put(input)
            position(0)
        }
    }
}
