package com.unspektrawesome.vulkan

import android.hardware.HardwareBuffer
import android.view.Surface
import com.unspektrawesome.vulkan.params.IspShaderParameters
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log2

/** Lifecycle-safe owner of one native Vulkan renderer instance. */
class VulkanRenderer(cachePath: String = "") : AutoCloseable {
    private var handle: Long = nativeCreate(cachePath).also {
        check(it != 0L) { "Native Vulkan renderer creation failed" }
    }
    internal val rawUploads = RawUploadPool(nativeRawUploads(handle))

    @Synchronized
    fun setSurface(surface: Surface?): Boolean = withHandle { nativeSetSurface(it, surface) }

    @Synchronized
    internal fun setGpuPerformanceActive(active: Boolean) = withHandle { nativeSetGpuPerformanceActive(it, active) }

    private var gpuPerformanceAllowed: Boolean? = null

    /** Lets the GPU clock be held up for video only; other modes leave the clock to follow the load. */
    @Synchronized
    internal fun setGpuPerformanceAllowed(allowed: Boolean) {
        if (gpuPerformanceAllowed == allowed) return
        gpuPerformanceAllowed = allowed
        withHandle { nativeSetGpuPerformanceAllowed(it, allowed) }
    }

    private var frameBudgetNs = -1L

    /** Time one camera frame may take, so the renderer can move work off helpers that fall behind. */
    @Synchronized
    internal fun setFrameBudgetNs(budgetNs: Long) {
        if (frameBudgetNs == budgetNs) return
        frameBudgetNs = budgetNs
        withHandle { nativeSetFrameBudgetNs(it, budgetNs) }
    }

    @Synchronized
    fun setVideoSurface(surface: Surface?, width: Int = 0, height: Int = 0, fullRange: Boolean = false): Boolean = withHandle {
        nativeSetVideoSurface(it, surface, width, height, fullRange)
    }

    @Synchronized
    fun videoFrames(): Long = withHandle { nativeVideoFrames(it) }

    @Synchronized
    fun presentedFrames(): Long = withHandle { nativePresentedFrames(it) }

    /** Focus loupe request for the following frames, encoded by FocusLoupeRequest. */
    fun setFocusLoupe(values: FloatArray) = withHandle { nativeSetFocusLoupe(it, values) }

    /** Latest focus loupe result, decoded by FocusLoupeResult. */
    fun focusLoupeResult(): FloatArray? = withHandle { nativeFocusLoupeResult(it) }

    @Synchronized
    fun warmUp(preview: Boolean, step: Int, part: Int = -1): Boolean = withHandle {
        require(step in 0 until warmupStepCount(preview))
        require(part == -1 || part in 0 until warmupPartCount(preview, step))
        nativeWarmUp(it, preview, step, part)
    }

    internal data class PipelineCreationStats(
        val feedbackEnabled: Boolean,
        val created: Long,
        val cacheHits: Long,
        val cacheMisses: Long,
        val unreported: Long,
    )

    @Synchronized
    internal fun pipelineCreationStats(): PipelineCreationStats = withHandle {
        val values = nativePipelineCreationStats(it)
        PipelineCreationStats(values[0] != 0L, values[1], values[2], values[3], values[4])
    }

    @Synchronized
    internal fun preparationIdentity(): String = withHandle { nativePreparationIdentity(it) }

    @Synchronized
    internal fun loadedPipelineCache(): Boolean = withHandle { nativeLoadedPipelineCache(it) }

    @Synchronized
    fun beginLensSwitchBlur(): Boolean = withHandle { nativeBeginLensSwitchBlur(it) }

    @Synchronized
    fun histogramPixels(cropAspect: Float): IntArray? = withHandle { nativeHistogramPixels(it, cropAspect) }

    @Synchronized
    fun histogramBins(cropAspect: Float, generation: Long = 0): IntArray? =
        withHandle { nativeHistogramBins(it, cropAspect, generation) }

    @Synchronized
    internal fun previewSnapshot(bitmap: android.graphics.Bitmap): Long = withHandle { nativePreviewSnapshot(it, bitmap) }

    @Synchronized
    fun pollExposureMeter(meter: ExposureMeterBuffer): Boolean = withHandle { nativePollExposureMeter(it, meter.bytes) }

    @Synchronized
    fun render(
        hardwareBuffer: HardwareBuffer?,
        packedRawBytes: ByteBuffer?,
        rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer,
        spektraFilmParameters: ByteBuffer,
        lensShadingMap: ByteBuffer?,
        processingWidth: Int,
        processingHeight: Int,
        performanceOutput: ByteBuffer? = null,
        exposureMeter: ExposureMeterBuffer? = null,
        videoTimestampNs: Long = 0L,
        rawUpload: RawUpload? = null,
        averageGroup: Long = 0L,
        averageIndex: Int = 0,
        averageCount: Int = 1,
        averageRevision: Long = 0L,
        previewTimestampNs: Long = 0L,
        ispHardwareBuffer: HardwareBuffer? = null,
        ispPlaneBytes: ByteBuffer? = null,
        ispParameters: ByteBuffer? = null,
    ): Boolean = withHandle { current ->
        require(rawParameters.isDirect) { "RAW parameters must be direct" }
        require(packedRawBytes == null || packedRawBytes.isDirect) {
            "Packed RAW bytes must be direct"
        }
        require(ispParameters == null || ispParameters.isDirect && ispParameters.capacity() >= IspShaderParameters.SIZE_BYTES &&
            (ispPlaneBytes == null || ispPlaneBytes.isDirect) && (ispHardwareBuffer != null || ispPlaneBytes != null)) {
            "ISP viewfinder frame is invalid"
        }
        require(rawColorParameters.isDirect) { "RAW color parameters must be direct" }
        require(geometryParameters.isDirect) { "Geometry parameters must be direct" }
        require(spektraFilmParameters.isDirect) { "SpektraFilm parameters must be direct" }
        require(lensShadingMap == null || lensShadingMap.isDirect) {
            "Lens-shading parameters must be direct"
        }
        require(performanceOutput == null || performanceOutput.isDirect && performanceOutput.capacity() >= 8) {
            "Preview timing output must be a direct ByteBuffer of at least 8 bytes"
        }
        // A count of 0 measures the frame without showing it.
        require(averageCount == 0 && averageIndex == 0 || averageCount in 1..120 && averageIndex in 0 until averageCount)
        fun submit(upload: Long) = nativeRender(
            current,
            hardwareBuffer,
            packedRawBytes,
            rawParameters,
            rawColorParameters,
            geometryParameters,
            spektraFilmParameters,
            lensShadingMap,
            processingWidth,
            processingHeight,
            performanceOutput,
            exposureMeter?.bytes,
            videoTimestampNs,
            upload, averageGroup, averageIndex, averageCount, averageRevision,
            previewTimestampNs,
            ispHardwareBuffer, ispPlaneBytes, ispParameters,
        )
        rawUpload?.render(::submit) ?: submit(0L)
    }

    @Synchronized
    fun captureAmaze(
        hardwareBuffer: HardwareBuffer?,
        packedRawBytes: ByteBuffer?,
        rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer,
        spektraFilmParameters: ByteBuffer,
        lensShadingMap: ByteBuffer?,
        rgbaOutput: ByteBuffer,
        spektraTimeSeconds: Double,
        halfFloatOutput: Boolean = false,
        cooperativeScheduling: Boolean = true,
    ): Boolean = withHandle { current ->
        require(rawParameters.isDirect) { "RAW parameters must be direct" }
        require(packedRawBytes == null || packedRawBytes.isDirect) {
            "Packed RAW bytes must be direct"
        }
        require(rawColorParameters.isDirect) { "RAW color parameters must be direct" }
        require(geometryParameters.isDirect) { "Geometry parameters must be direct" }
        require(spektraFilmParameters.isDirect) { "SpektraFilm parameters must be direct" }
        require(lensShadingMap == null || lensShadingMap.isDirect) {
            "Lens-shading parameters must be direct"
        }
        require(rgbaOutput.isDirect) { "RGBA capture output must be direct" }
        nativeCaptureAmaze(
            current,
            hardwareBuffer,
            packedRawBytes,
            rawParameters,
            rawColorParameters,
            geometryParameters,
            spektraFilmParameters,
            lensShadingMap,
            rgbaOutput,
            spektraTimeSeconds,
            halfFloatOutput,
            cooperativeScheduling,
            false,
            0,
        )
    }

    @Synchronized
    fun captureAmazeToBitmap(
        packedRawBytes: ByteBuffer,
        rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer,
        spektraFilmParameters: ByteBuffer,
        lensShadingMap: ByteBuffer?,
        bitmap: android.graphics.Bitmap,
        spektraTimeSeconds: Double,
        gpuPauseMillis: Int = 0,
    ): Boolean = withHandle { current ->
        require(bitmap.isMutable && bitmap.config == android.graphics.Bitmap.Config.ARGB_8888)
        val postFilmGain = postFilmDrGain(rawColorParameters, spektraFilmParameters)
        val renderColorParameters = if (postFilmGain != null)
            copyColorParametersWithoutDr(rawColorParameters) else rawColorParameters
        val renderFilmParameters = if (postFilmGain != null)
            copyFilmParametersWithRecovery(spektraFilmParameters, postFilmGain) else spektraFilmParameters
        val rendered = nativeCaptureAmaze(current, null, packedRawBytes, rawParameters, renderColorParameters,
            geometryParameters, renderFilmParameters, lensShadingMap, bitmap, spektraTimeSeconds,
            false, true, true, gpuPauseMillis.coerceIn(0, 20))
        if (rendered && postFilmGain != null)
            PostFilmDynamicRange.apply(bitmap, postFilmCurve(rawColorParameters))
        rendered
    }

    private fun postFilmDrGain(color: ByteBuffer, film: ByteBuffer): Float? {
        val controls = com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET
        if (color.capacity() < controls + 16 || film.capacity() < 96 || film.getInt(0) == 0 ||
            film.getInt(20) != com.unspektrawesome.spektra.SpektraCameraContract.OUTPUT_SRGB ||
            film.getInt(24) != com.unspektrawesome.spektra.SpektraCameraContract.DISPLAY_SDR ||
            film.getInt(com.unspektrawesome.spektra.SpektraFilmParams.AUTO_EXPOSURE_ENABLED_OFFSET) != 0)
            return null // Leave image-metered AE on its existing pre-film DR path.
        val gain = color.getFloat(controls)
        val postFilmMarker = color.getFloat(controls + 8)
        val mode = color.getFloat(controls + 12).toInt()
        return gain.takeIf { postFilmMarker > 1.5f &&
            mode == com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3.shaderValue &&
            it.isFinite() && it > 1f }
    }

    private fun postFilmCurve(color: ByteBuffer): FloatArray {
        val first = com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_RESPONSE_OFFSET
        val count = com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_RESPONSE_SAMPLES
        require(color.capacity() >= first + count * Float.SIZE_BYTES) { "RAW color parameters are too small for DR" }
        return FloatArray(count) { index -> color.getFloat(first + index * Float.SIZE_BYTES) }
    }

    /** Add the measured sensor-protection stops to film exposure before applying the output shoulder. */
    private fun copyFilmParametersWithRecovery(source: ByteBuffer, gain: Float): ByteBuffer {
        val size = com.unspektrawesome.spektra.SpektraFilmParams.STRUCT_SIZE
        require(source.isDirect && source.capacity() >= size) {
            "SpektraFilm parameters must be a direct ByteBuffer of at least 736 bytes"
        }
        val sourceBytes = source.duplicate().order(ByteOrder.nativeOrder()).apply {
            position(0); limit(size)
        }
        return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).apply {
            put(sourceBytes)
            val filmExposureEvOffset = com.unspektrawesome.spektra.SpektraFilmParams.FILM_EXPOSURE_EV_OFFSET
            putFloat(filmExposureEvOffset, getFloat(filmExposureEvOffset) + log2(gain.toDouble()).toFloat())
            position(0); limit(size)
        }
    }

    /** Keep sensor recovery out of the RAW shader; recover in film exposure and shoulder the final sRGB output. */
    private fun copyColorParametersWithoutDr(source: ByteBuffer): ByteBuffer {
        val size = com.unspektrawesome.vulkan.params.RawColorShaderParameters.SIZE_BYTES
        require(source.isDirect && source.capacity() >= size) { "RAW color parameters are too small for DR" }
        val sourceBytes = source.duplicate().order(ByteOrder.nativeOrder()).apply {
            position(0); limit(size)
        }
        return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).apply {
            put(sourceBytes)
            putFloat(com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 12, 0f)
            position(0); limit(size)
        }
    }

    /** Comparison-export-only capture that also reads the tapped pre/post-DR scene samples into [diagnostics]. */
    @Synchronized
    fun captureAmazeToBitmapWithDiagnostics(
        packedRawBytes: ByteBuffer,
        rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer,
        spektraFilmParameters: ByteBuffer,
        lensShadingMap: ByteBuffer?,
        bitmap: android.graphics.Bitmap,
        spektraTimeSeconds: Double,
        diagnostics: ByteBuffer,
        gpuPauseMillis: Int = 0,
    ): Boolean = withHandle { current ->
        require(bitmap.isMutable && bitmap.config == android.graphics.Bitmap.Config.ARGB_8888)
        require(diagnostics.isDirect) { "Comparison diagnostic samples must be a direct ByteBuffer" }
        val postFilmGain = postFilmDrGain(rawColorParameters, spektraFilmParameters)
        val renderColorParameters = if (postFilmGain != null)
            copyColorParametersWithoutDr(rawColorParameters) else rawColorParameters
        val renderFilmParameters = if (postFilmGain != null)
            copyFilmParametersWithRecovery(spektraFilmParameters, postFilmGain) else spektraFilmParameters
        val rendered = nativeCaptureAmazeDiagnostics(current, packedRawBytes, rawParameters, renderColorParameters,
            geometryParameters, renderFilmParameters, lensShadingMap, bitmap, spektraTimeSeconds,
            diagnostics, gpuPauseMillis.coerceIn(0, 20))
        if (rendered && postFilmGain != null)
            PostFilmDynamicRange.apply(bitmap, postFilmCurve(rawColorParameters))
        rendered
    }

    /**
     * Look editor: develops a 16-bit RAW mosaic once and keeps the result on the GPU, so [editorGrade] only has to
     * run the film look. [editorRelease] frees it.
     */
    @Synchronized
    fun editorDevelop(packedRawBytes: ByteBuffer, rawParameters: ByteBuffer, rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer, lensShadingMap: ByteBuffer?): Boolean = withHandle { current ->
        nativeEditorDevelop(current, packedRawBytes, rawParameters, rawColorParameters, geometryParameters, lensShadingMap)
    }

    /**
     * Renders the part of the developed photo given as fractions of its size into [bitmap], scaled to fit it.
     * [preview] uses the viewfinder's quicker film path; otherwise the film look matches a saved photo.
     */
    @Synchronized
    fun editorGrade(spektraFilmParameters: ByteBuffer, spektraTimeSeconds: Double, bitmap: android.graphics.Bitmap,
        preview: Boolean, viewX: Float = 0f, viewY: Float = 0f, viewWidth: Float = 1f, viewHeight: Float = 1f): Boolean =
        withHandle { current ->
        require(bitmap.isMutable && bitmap.config == android.graphics.Bitmap.Config.ARGB_8888)
        nativeEditorGrade(current, spektraFilmParameters, spektraTimeSeconds, bitmap, viewX, viewY, viewWidth, viewHeight, preview)
    }

    @Synchronized
    fun editorRelease() {
        if (handle != 0L) nativeEditorRelease(handle)
    }

    @Synchronized
    fun diagnostics(): String = if (handle == 0L) {
        "Renderer is released"
    } else {
        nativeGetDiagnosticString(handle)
    }

    @Synchronized
    override fun close() {
        val current = handle
        if (current == 0L) return
        handle = 0L
        rawUploads.close()
        nativeRelease(current)
    }

    private inline fun <T> withHandle(block: (Long) -> T): T {
        check(handle != 0L) { "Renderer is released" }
        return block(handle)
    }

    private external fun nativeCreate(cachePath: String): Long
    private external fun nativeRawUploads(handle: Long): Long
    private external fun nativeWarmUp(handle: Long, preview: Boolean, step: Int, part: Int): Boolean
    private external fun nativePipelineCreationStats(handle: Long): LongArray
    private external fun nativePreparationIdentity(handle: Long): String
    private external fun nativeLoadedPipelineCache(handle: Long): Boolean
    private external fun nativeSetSurface(handle: Long, surface: Surface?): Boolean
    private external fun nativeSetGpuPerformanceActive(handle: Long, active: Boolean)
    private external fun nativeSetGpuPerformanceAllowed(handle: Long, allowed: Boolean)
    private external fun nativeSetFrameBudgetNs(handle: Long, budgetNs: Long)
    private external fun nativeSetVideoSurface(handle: Long, surface: Surface?, width: Int, height: Int, fullRange: Boolean): Boolean
    private external fun nativeVideoFrames(handle: Long): Long
    private external fun nativePresentedFrames(handle: Long): Long
    private external fun nativeSetFocusLoupe(handle: Long, values: FloatArray)
    private external fun nativeFocusLoupeResult(handle: Long): FloatArray?
    private external fun nativeBeginLensSwitchBlur(handle: Long): Boolean
    private external fun nativeHistogramPixels(handle: Long, cropAspect: Float): IntArray?
    private external fun nativeHistogramBins(handle: Long, cropAspect: Float, generation: Long): IntArray?
    private external fun nativePreviewSnapshot(handle: Long, bitmap: android.graphics.Bitmap): Long
    private external fun nativePollExposureMeter(handle: Long, meter: ByteBuffer): Boolean
    private external fun nativeRender(
        handle: Long,
        hardwareBuffer: HardwareBuffer?,
        packedRawBytes: ByteBuffer?,
        rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer,
        spektraFilmParameters: ByteBuffer,
        lensShadingMap: ByteBuffer?,
        processingWidth: Int,
        processingHeight: Int,
        performanceOutput: ByteBuffer?,
        exposureMeter: ByteBuffer?,
        videoTimestampNs: Long,
        rawUpload: Long,
        averageGroup: Long,
        averageIndex: Int,
        averageCount: Int,
        averageRevision: Long,
        previewTimestampNs: Long,
        ispHardwareBuffer: HardwareBuffer?,
        ispPlaneBytes: ByteBuffer?,
        ispParameters: ByteBuffer?,
    ): Boolean
    private external fun nativeGetDiagnosticString(handle: Long): String
    private external fun nativeCaptureAmazeDiagnostics(
        handle: Long,
        packedRawBytes: ByteBuffer,
        rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer,
        spektraFilmParameters: ByteBuffer,
        lensShadingMap: ByteBuffer?,
        bitmap: android.graphics.Bitmap,
        spektraTimeSeconds: Double,
        diagnostics: ByteBuffer,
        gpuPauseMillis: Int,
    ): Boolean
    private external fun nativeEditorDevelop(handle: Long, packedRawBytes: ByteBuffer, rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer, geometryParameters: ByteBuffer, lensShadingMap: ByteBuffer?): Boolean
    private external fun nativeEditorGrade(handle: Long, spektraFilmParameters: ByteBuffer, spektraTimeSeconds: Double,
        bitmap: android.graphics.Bitmap, viewX: Float, viewY: Float, viewWidth: Float, viewHeight: Float, preview: Boolean): Boolean
    private external fun nativeEditorRelease(handle: Long)
    private external fun nativeCaptureAmaze(
        handle: Long,
        hardwareBuffer: HardwareBuffer?,
        packedRawBytes: ByteBuffer?,
        rawParameters: ByteBuffer,
        rawColorParameters: ByteBuffer,
        geometryParameters: ByteBuffer,
        spektraFilmParameters: ByteBuffer,
        lensShadingMap: ByteBuffer?,
        rgbaOutput: Any,
        spektraTimeSeconds: Double,
        halfFloatOutput: Boolean,
        cooperativeScheduling: Boolean,
        bitmapOutput: Boolean,
        gpuPauseMillis: Int,
    ): Boolean
    private external fun nativeRelease(handle: Long)

    companion object {
        init {
            System.loadLibrary("unspektrawesome_vulkan")
        }

        fun warmupStepCount(preview: Boolean): Int = nativeWarmupStepCount(preview)
        fun warmupPartCount(preview: Boolean, step: Int): Int = nativeWarmupPartCount(preview, step)
        internal fun setVideoColorSpace(surface: Surface, fullRange: Boolean): Boolean = nativeSetVideoColorSpace(surface, fullRange)
        @JvmStatic private external fun nativeSetVideoColorSpace(surface: Surface, fullRange: Boolean): Boolean
        @JvmStatic private external fun nativeWarmupPartCount(preview: Boolean, step: Int): Int
        @JvmStatic private external fun nativeWarmupStepCount(preview: Boolean): Int
    }
}
