package com.unspektrawesome.spektra

import android.content.Context
import android.util.Half
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Explicitly opted-in device diagnostic. The ordinary connected-QA suite skips it unless
 * runSpektraExposureSweep=true is supplied as an instrumentation argument.
 */
@RunWith(AndroidJUnit4::class)
class SpektraExposureSweepInstrumentationTest {
    @Test
    fun renderSyntheticLinearExposureSweepAndExportCsv() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        assumeTrue(
            "Opt in with runSpektraExposureSweep=true to run the Vulkan exposure sweep",
            instrumentation.arguments.getString(ARG_RUN) == "true",
        )

        val context = instrumentation.targetContext
        val activeParams = readActiveParams(context)
        val diagnosticParams = diagnosticCopy(activeParams)
        val outputFile = File(context.filesDir, CSV_FILENAME)

        SpektraFilmRenderer.destroy()
        var csvWritten = false
        try {
            assertEquals(SpektraFilmParams.RGB_TO_RAW_ARCTIC_2026, diagnosticParams.rgbToRawMethod)
            assertEquals(SpektraCameraContract.INPUT_LINEAR_REC709, diagnosticParams.inputColorSpace)
            assertEquals(SpektraCameraContract.OUTPUT_SRGB, diagnosticParams.outputColorSpace)
            assertEquals(SpektraCameraContract.DISPLAY_SDR, diagnosticParams.outputRole)
            assertEquals(0f, diagnosticParams.filmExposureEv, 0f)
            assertEquals(false, diagnosticParams.autoExposure)
            assertEquals(false, diagnosticParams.grainEnabled)
            assertEquals(false, diagnosticParams.halationEnabled)
            assertEquals(false, diagnosticParams.cameraDiffusionEnabled)
            assertEquals(false, diagnosticParams.printDiffusionEnabled)
            assertEquals(false, diagnosticParams.scannerEnabled)
            assertEquals(0f, diagnosticParams.dirCouplersAmount, 0f)
            assertEquals(GPU_TILING_LEGACY_FULL_FRAME, diagnosticParams.gpuRenderTiling)
            assertTrue("Spektra Vulkan renderer is unavailable", SpektraFilmRenderer.isAvailable())

            val requests = makeOutputRequests()
            val allPatches = uniquePatches(requests)
            val fullInput = rgba16fInput(allPatches)
            val fullPass1 = render(fullInput, allPatches.size, diagnosticParams, outputFile, activeParams)
            val fullDiagnostics = fullPass1.diagnostics
            val fullPass2 = render(fullInput, allPatches.size, diagnosticParams, outputFile, activeParams)

            // Exercise precisely the proposed 105x1 layout as a separate path and compare every
            // sweep output against the larger run (which also carries the exact probes/reference rows).
            val sweepPatches = uniquePatches(requests.filter { it.kind == "sweep" }, includeSeparationTargets = false)
            assertEquals("The primary sweep must be 105 patches", SWEEP_COUNT, sweepPatches.size)
            val sweepPass = render(
                rgba16fInput(sweepPatches), sweepPatches.size, diagnosticParams, outputFile, activeParams,
            )
            val fullDiagnosticsJson = diagnosticsJson(diagnosticParams, fullDiagnostics)
            val sweepDiagnosticsJson = diagnosticsJson(diagnosticParams, sweepPass.diagnostics)

            verifyFinalRendererPath(fullDiagnostics, allPatches.size, fullDiagnosticsJson)
            verifyFinalRendererPath(fullPass2.diagnostics, allPatches.size, diagnosticsJson(diagnosticParams, fullPass2.diagnostics))
            verify105x1Layout(sweepPass.diagnostics, sweepDiagnosticsJson)

            val fullIndexByHalf = allPatches.withIndex().associate { it.value.halfBits to it.index }
            val sweepIndexByHalf = sweepPatches.withIndex().associate { it.value.halfBits to it.index }
            val rows = requests.map { request ->
                val baseIndex = fullIndexByHalf.getValue(Half.toHalf(request.requestedY))
                val base = readRgb(fullPass1.pixels, baseIndex)
                val repeat = readRgb(fullPass2.pixels, baseIndex)
                val adjacentIndex = fullIndexByHalf.getValue(Half.toHalf(separationTargetY(request, ADJACENT_STOPS)))
                val oneStopIndex = fullIndexByHalf.getValue(Half.toHalf(separationTargetY(request, ONE_STOP)))
                val adjacent = readRgb(fullPass1.pixels, adjacentIndex)
                val oneStop = readRgb(fullPass1.pixels, oneStopIndex)
                val sweepMatches = if (request.kind == "sweep") {
                    val narrowRgb = readRgb(sweepPass.pixels, sweepIndexByHalf.getValue(Half.toHalf(request.requestedY)))
                    narrowRgb == base
                } else {
                    null
                }
                SweepRow(
                    request = request,
                    actualFp16Y = allPatches[baseIndex].actualY,
                    encodedRgb = base,
                    derived8BitRgb = base.map { to8Bit(it) },
                    clipped = base.map { isClipped(it) },
                    adjacentDelta = subtract(adjacent, base),
                    oneStopDelta = subtract(oneStop, base),
                    repeatRgb = repeat,
                    repeatDelta = subtract(repeat, base),
                    repeatableBitExact = rgba16fPixelEquals(fullPass1.pixels, fullPass2.pixels, baseIndex),
                    sweep105x1Matches = sweepMatches,
                )
            }

            writeCsv(
                outputFile = outputFile,
                rows = rows,
                activeParams = activeParams,
                diagnosticParams = diagnosticParams,
                fullDiagnostics = fullDiagnostics,
                sweepDiagnostics = sweepPass.diagnostics,
                fullDiagnosticsJson = fullDiagnosticsJson,
                sweepDiagnosticsJson = sweepDiagnosticsJson,
                fullWidth = allPatches.size,
                sweepWidth = sweepPatches.size,
            )
            csvWritten = true

            assertEquals("Expected 105 requested EV sweep rows", SWEEP_COUNT, rows.count { it.request.kind == "sweep" })
            assertEquals("Expected all 13 exact luminance probes", EXACT_PROBES.size, rows.count { it.request.kind == "exact_luminance" })
            assertTrue("Full patch batch was not bit-repeatable; see $CSV_FILENAME", rows.all { it.repeatableBitExact })
            assertTrue(
                "The 105x1 output differs from the expanded batch; see $CSV_FILENAME",
                rows.filter { it.request.kind == "sweep" }.all { it.sweep105x1Matches == true },
            )
        } catch (failure: Throwable) {
            // Replace any older CSV only if this run failed before producing fresh measurements.
            if (!csvWritten) writeFailureCsv(outputFile, activeParams, diagnosticParams, failure)
            throw failure
        } finally {
            SpektraFilmRenderer.destroy()
        }
    }

    private fun readActiveParams(context: Context): SpektraFilmParams {
        val persisted = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getString(PREFERENCES_STATE_KEY, null)
            ?: return SpektraState.DEFAULT.params
        return runCatching { SpektraFilmParams.fromJson(JSONObject(persisted).optJSONObject("params")) }
            .getOrElse { SpektraState.DEFAULT.params }
    }

    /** Only this transient copy is changed; the SharedPreferences state is never written. */
    private fun diagnosticCopy(active: SpektraFilmParams) = active.copy(
        enabled = true,
        renderOutput = RENDER_OUTPUT_FINAL,
        rgbToRawMethod = SpektraFilmParams.RGB_TO_RAW_ARCTIC_2026,
        inputColorSpace = SpektraCameraContract.INPUT_LINEAR_REC709,
        outputColorSpace = SpektraCameraContract.OUTPUT_SRGB,
        outputRole = SpektraCameraContract.DISPLAY_SDR,
        gpuRenderTiling = GPU_TILING_LEGACY_FULL_FRAME,
        filmExposureEv = 0f,
        autoExposure = false,
        autoExposureEv = 0f,
        grainEnabled = false,
        halationEnabled = false,
        cameraDiffusionEnabled = false,
        printDiffusionEnabled = false,
        scannerEnabled = false,
        dirCouplersAmount = 0f,
    )

    private fun makeOutputRequests(): List<OutputRequest> {
        val sweep = (0 until SWEEP_COUNT).map { index ->
            val ev = SWEEP_MIN_EV + index * SWEEP_STEP_EV
            val y = REFERENCE_Y * 2.0.pow(ev).toFloat()
            OutputRequest("sweep", "ev_${format(ev)}", y, ev, Half.toFloat(Half.toHalf(y)))
        }
        val exact = EXACT_PROBES.map { y ->
            OutputRequest(
                kind = "exact_luminance",
                label = "Y_${format(y)}",
                requestedY = y,
                inputEv = log2((y / REFERENCE_Y).toDouble()),
                actualBaseY = Half.toFloat(Half.toHalf(y)),
            )
        }
        return sweep + exact
    }

    /** Include base patches and auxiliary higher-input samples for both separation metrics. */
    private fun uniquePatches(
        requests: List<OutputRequest>,
        includeSeparationTargets: Boolean = true,
    ): List<Patch> {
        val byHalfBits = LinkedHashMap<Short, Patch>()
        fun add(y: Float) {
            require(y.isFinite() && y > 0f) { "Invalid synthetic luminance: $y" }
            val bits = Half.toHalf(y)
            byHalfBits.putIfAbsent(bits, Patch(bits, Half.toFloat(bits)))
        }
        requests.forEach { request ->
            add(request.requestedY)
            if (includeSeparationTargets) {
                add(separationTargetY(request, ADJACENT_STOPS))
                add(separationTargetY(request, ONE_STOP))
            }
        }
        return byHalfBits.values.toList()
    }

    private fun separationTargetY(request: OutputRequest, stops: Double): Float =
        if (request.kind == "sweep") {
            REFERENCE_Y * 2.0.pow(request.inputEv + stops).toFloat()
        } else {
            request.actualBaseY * 2.0.pow(stops).toFloat()
        }

    private fun rgba16fInput(patches: List<Patch>): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(patches.size * RGBA16F_BYTES_PER_PIXEL).order(ByteOrder.nativeOrder())
        patches.forEachIndexed { index, patch ->
            val offset = index * RGBA16F_BYTES_PER_PIXEL
            buffer.putShort(offset, patch.halfBits)
            buffer.putShort(offset + 2, patch.halfBits)
            buffer.putShort(offset + 4, patch.halfBits)
            buffer.putShort(offset + 6, Half.toHalf(1f))
        }
        buffer.position(0)
        return buffer
    }

    private fun render(
        source: ByteBuffer,
        width: Int,
        params: SpektraFilmParams,
        outputFile: File,
        activeParams: SpektraFilmParams,
    ): RenderResult {
        val destination = ByteBuffer.allocateDirect(width * RGBA16F_BYTES_PER_PIXEL).order(ByteOrder.nativeOrder())
        try {
            check(SpektraFilmRenderer.renderRgba16f(source, destination, width, 1, params, timeSeconds = 0.0)) {
                "Spektra Vulkan render returned false: ${SpektraFilmRenderer.lastDiagnostics()}"
            }
        } catch (failure: Throwable) {
            writeFailureCsv(outputFile, activeParams, params, failure)
            throw failure
        }
        destination.position(0)
        return RenderResult(destination, SpektraFilmRenderer.lastDiagnostics())
    }

    private fun verifyFinalRendererPath(diagnostics: SpektraRenderDiagnostics?, expectedWidth: Int, json: String) {
        assertTrue("Spektra render diagnostics were not successful: $json", diagnostics?.success == true)
        assertEquals("Renderer input width differed from the supplied patches", expectedWidth, diagnostics?.width)
        assertEquals("Renderer input height was not one", 1, diagnostics?.height)
        assertEquals("The diagnostic must reach final output", RENDER_OUTPUT_FINAL, diagnostics?.renderOutput)
        assertTrue("The selected process did not run its final film/scan path: $json", diagnostics?.finalPostProcessPath == true)
        assertEquals("The expanded diagnostic layout unexpectedly tiled", false, diagnostics?.tiledRendering)
    }

    private fun verify105x1Layout(diagnostics: SpektraRenderDiagnostics?, json: String) {
        assertTrue("105x1 render diagnostics were not successful: $json", diagnostics?.success == true)
        assertEquals("The renderer did not receive the proposed 105x1 dimensions", SWEEP_COUNT, diagnostics?.width)
        assertEquals("The renderer did not receive a one-row image", 1, diagnostics?.height)
        assertEquals("The 105x1 layout unexpectedly tiled", false, diagnostics?.tiledRendering)
        assertTrue("The 105x1 layout did not reach final output: $json", diagnostics?.finalPostProcessPath == true)
    }

    private fun readRgb(buffer: ByteBuffer, patchIndex: Int): List<Float> {
        val offset = patchIndex * RGBA16F_BYTES_PER_PIXEL
        return (0..2).map { Half.toFloat(buffer.getShort(offset + it * 2)) }
    }

    private fun rgba16fPixelEquals(a: ByteBuffer, b: ByteBuffer, patchIndex: Int): Boolean {
        val offset = patchIndex * RGBA16F_BYTES_PER_PIXEL
        return (0 until RGBA16F_BYTES_PER_PIXEL step 2).all { a.getShort(offset + it) == b.getShort(offset + it) }
    }

    private fun writeCsv(
        outputFile: File,
        rows: List<SweepRow>,
        activeParams: SpektraFilmParams,
        diagnosticParams: SpektraFilmParams,
        fullDiagnostics: SpektraRenderDiagnostics?,
        sweepDiagnostics: SpektraRenderDiagnostics?,
        fullDiagnosticsJson: String,
        sweepDiagnosticsJson: String,
        fullWidth: Int,
        sweepWidth: Int,
    ) {
        val full = requireNotNull(fullDiagnostics)
        val sweep = requireNotNull(sweepDiagnostics)
        check(full.width == fullWidth && full.height == 1) { "Expanded render dimensions did not match supplied patches" }
        check(sweep.width == sweepWidth && sweep.height == 1) { "105x1 render dimensions did not match supplied patches" }
        outputFile.parentFile?.mkdirs()
        val filmLabel = labelAt(SpektraFilmParams.FILM_LABELS, diagnosticParams.film)
        val paperLabel = labelAt(SpektraFilmParams.PAPER_LABELS, diagnosticParams.paper)
        val activeJson = activeParams.toJsonObject().toString()
        val diagnosticJson = diagnosticParams.toJsonObject().toString()
        val header = listOf(
            "sample_kind", "sample_label", "requested_y", "actual_fp16_y", "input_ev",
            "encoded_r_float", "encoded_g_float", "encoded_b_float",
            "derived_r_u8", "derived_g_u8", "derived_b_u8",
            "clipped_r", "clipped_g", "clipped_b",
            "adjacent_0p125ev_delta_r", "adjacent_0p125ev_delta_g", "adjacent_0p125ev_delta_b",
            "one_stop_delta_r", "one_stop_delta_g", "one_stop_delta_b",
            "repeat_r_float", "repeat_g_float", "repeat_b_float",
            "repeat_delta_r", "repeat_delta_g", "repeat_delta_b", "repeat_bit_exact",
            "sweep_105x1_match", "input_source", "raw_stage_bypassed", "dynamic_range_stage_bypassed",
            "arctic_response", "capture_shares_full_resolution_compute_core",
            "film_id", "film_label", "paper_id", "paper_label", "process_id", "render_output_id",
            "rgb_to_raw_method_id", "input_color_space_id", "output_color_space_id", "output_role_id", "gpu_render_tiling_id",
            "film_ev", "auto_exposure", "grain_enabled", "halation_enabled", "camera_diffusion_enabled",
            "print_diffusion_enabled", "scanner_spatial_effects_enabled", "dir_couplers_amount",
            "full_renderer_width", "full_renderer_height", "full_renderer_tiled", "full_renderer_tile_count",
            "full_renderer_final_post_process_path", "full_renderer_pass_count", "full_renderer_diagnostics_json",
            "sweep_renderer_width", "sweep_renderer_height", "sweep_renderer_tiled", "sweep_renderer_tile_count",
            "sweep_renderer_final_post_process_path", "sweep_renderer_diagnostics_json",
            "active_settings_json", "diagnostic_settings_json",
        )
        FileOutputStream(outputFile, false).use { stream ->
            OutputStreamWriter(stream, StandardCharsets.UTF_8).use { writer ->
                writer.appendLine(header.joinToString(","))
                rows.forEach { row ->
                    val p = diagnosticParams
                    val cells = listOf(
                        row.request.kind,
                        row.request.label,
                        number(row.request.requestedY),
                        number(row.actualFp16Y),
                        number(row.request.inputEv),
                        number(row.encodedRgb[0]), number(row.encodedRgb[1]), number(row.encodedRgb[2]),
                        row.derived8BitRgb[0].toString(), row.derived8BitRgb[1].toString(), row.derived8BitRgb[2].toString(),
                        row.clipped[0].toString(), row.clipped[1].toString(), row.clipped[2].toString(),
                        number(row.adjacentDelta[0]), number(row.adjacentDelta[1]), number(row.adjacentDelta[2]),
                        number(row.oneStopDelta[0]), number(row.oneStopDelta[1]), number(row.oneStopDelta[2]),
                        number(row.repeatRgb[0]), number(row.repeatRgb[1]), number(row.repeatRgb[2]),
                        number(row.repeatDelta[0]), number(row.repeatDelta[1]), number(row.repeatDelta[2]), row.repeatableBitExact.toString(),
                        row.sweep105x1Matches?.toString().orEmpty(),
                        "RGBA16F direct linear Rec.709 synthetic RGB", "true", "true", "true", "true",
                        p.film.toString(), filmLabel, p.paper.toString(), paperLabel, p.process.toString(), p.renderOutput.toString(),
                        p.rgbToRawMethod.toString(), p.inputColorSpace.toString(), p.outputColorSpace.toString(), p.outputRole.toString(), p.gpuRenderTiling.toString(),
                        number(p.filmExposureEv), p.autoExposure.toString(), p.grainEnabled.toString(), p.halationEnabled.toString(),
                        p.cameraDiffusionEnabled.toString(), p.printDiffusionEnabled.toString(), p.scannerEnabled.toString(),
                        number(p.dirCouplersAmount), full.width.toString(), full.height.toString(), full.tiledRendering.toString(), full.tileCount.toString(),
                        full.finalPostProcessPath.toString(), full.passCount.toString(), fullDiagnosticsJson,
                        sweepWidth.toString(), "1", sweep?.tiledRendering?.toString() ?: "", sweep?.tileCount?.toString() ?: "",
                        sweep?.finalPostProcessPath?.toString() ?: "", sweepDiagnosticsJson,
                        activeJson, diagnosticJson,
                    )
                    writer.appendLine(cells.joinToString(",") { csv(it) })
                }
            }
        }
    }

    private fun writeFailureCsv(
        file: File,
        activeParams: SpektraFilmParams,
        diagnosticParams: SpektraFilmParams,
        failure: Throwable,
    ) {
        file.parentFile?.mkdirs()
        val rows = listOf(
            listOf("result", "failure", "message", "active_settings_json", "diagnostic_settings_json", "renderer_diagnostics_json"),
            listOf(
                "render_failed", "true", failure.toString(), activeParams.toJsonObject().toString(),
                diagnosticParams.toJsonObject().toString(), SpektraFilmRenderer.lastDiagnostics()?.let { diagnosticsJson(diagnosticParams, it) }.orEmpty(),
            ),
        )
        file.writeText(rows.joinToString("\n") { row -> row.joinToString(",") { csv(it) } } + "\n", StandardCharsets.UTF_8)
    }

    private fun diagnosticsJson(params: SpektraFilmParams, d: SpektraRenderDiagnostics?): String = JSONObject().apply {
        put("diagnostics", d?.let {
            JSONObject().apply {
                put("success", it.success)
                put("width", it.width)
                put("height", it.height)
                put("process", it.process)
                put("renderOutput", it.renderOutput)
                put("passCount", it.passCount)
                put("tiledRendering", it.tiledRendering)
                put("tileCount", it.tileCount)
                put("finalPostProcessPath", it.finalPostProcessPath)
                put("halationPath", it.halationPath)
                put("cameraDiffusionPath", it.cameraDiffusionPath)
                put("printDiffusionPath", it.printDiffusionPath)
                put("dirPath", it.dirPath)
                put("productionGrainPath", it.productionGrainPath)
            }
        })
        put("input", "direct RGBA16F linear Rec.709; RAW and DR stages bypassed")
        put("outputContract", "sRGB DisplaySDR, matching the camera JPEG/display contract")
        put("tiling", "LegacyFullFrame; test dimensions are expected not to tile")
        put("rendererApi", "SpektraFilmRenderer.renderRgba16f -> VulkanRenderer.render -> renderCoreBootstrap")
        put("fullResolutionCaptureApi", "renderVulkanImages -> renderExternalImages -> renderCoreBootstrap")
        put("sameComputeCoreAsFullResolutionCapture", true)
        put("arcticResponse", params.rgbToRawMethod == SpektraFilmParams.RGB_TO_RAW_ARCTIC_2026)
        put("overrides", "AE off; film EV 0; grain/halation/diffusion/scanner spatial/DIR disabled")
    }.toString()

    private fun labelAt(labels: List<String>, id: Int): String = labels.getOrNull(id) ?: "unknown"
    private fun format(value: Double): String = java.lang.String.format(java.util.Locale.US, "%.3f", value)
    private fun format(value: Float): String = java.lang.String.format(java.util.Locale.US, "%.4f", value)
    private fun number(value: Float): String = java.lang.String.format(java.util.Locale.US, "%.9g", value)
    private fun number(value: Double): String = java.lang.String.format(java.util.Locale.US, "%.9g", value)
    private fun to8Bit(value: Float): Int =
        if (!value.isFinite()) 0 else (value.coerceIn(0f, 1f) * 255f).roundToInt()
    private fun isClipped(value: Float): Boolean = !value.isFinite() || value <= 0f || value >= 1f
    private fun subtract(a: List<Float>, b: List<Float>): List<Float> = a.zip(b) { x, y -> x - y }
    private fun csv(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    private data class Patch(val halfBits: Short, val actualY: Float)
    private data class RenderResult(val pixels: ByteBuffer, val diagnostics: SpektraRenderDiagnostics?)
    private data class OutputRequest(
        val kind: String,
        val label: String,
        val requestedY: Float,
        val inputEv: Double,
        val actualBaseY: Float,
    )
    private data class SweepRow(
        val request: OutputRequest,
        val actualFp16Y: Float,
        val encodedRgb: List<Float>,
        val derived8BitRgb: List<Int>,
        val clipped: List<Boolean>,
        val adjacentDelta: List<Float>,
        val oneStopDelta: List<Float>,
        val repeatRgb: List<Float>,
        val repeatDelta: List<Float>,
        val repeatableBitExact: Boolean,
        val sweep105x1Matches: Boolean?,
    )

    companion object {
        const val ARG_RUN = "runSpektraExposureSweep"
        const val CSV_FILENAME = "spektra_exposure_sweep.csv"
        private const val PREFERENCES_NAME = "spektra"
        private const val PREFERENCES_STATE_KEY = "spektra_state_json"
        private const val RENDER_OUTPUT_FINAL = 0
        private const val GPU_TILING_LEGACY_FULL_FRAME = 0
        private const val REFERENCE_Y = 0.184f
        private const val SWEEP_MIN_EV = -4.0
        private const val SWEEP_STEP_EV = 0.125
        private const val SWEEP_COUNT = 105
        private const val ADJACENT_STOPS = 0.125
        private const val ONE_STOP = 1.0
        private const val RGBA16F_BYTES_PER_PIXEL = 8
        private val EXACT_PROBES = listOf(0.184f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f, 3f, 4f, 6f, 8f, 12f, 16f)
    }
}
