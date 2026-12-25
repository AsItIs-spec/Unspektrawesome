package com.unspektrawesome.vulkan.params

import com.unspektrawesome.camera.SensorMetadata
import com.unspektrawesome.camera.RawColorCalibration
import com.unspektrawesome.calibration.ResolvedLensColor
import com.unspektrawesome.calibration.RawCalibrationTables
import com.unspektrawesome.camera.session.RawCaptureMetadata
import com.unspektrawesome.spektra.SpektraCaptureSnapshot
import com.unspektrawesome.spektra.SpektraState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow

data class WhiteBalanceGains(val red: Float, val green: Float, val blue: Float) {
    init {
        require(red.isFinite() && red > 0f) { "Red white-balance gain must be finite and positive" }
        require(green.isFinite() && green > 0f) { "Green white-balance gain must be finite and positive" }
        require(blue.isFinite() && blue > 0f) { "Blue white-balance gain must be finite and positive" }
    }

    companion object {
        fun fromRawCaptureMetadata(metadata: RawCaptureMetadata): WhiteBalanceGains {
            val neutral = requireNotNull(metadata.neutralColorPoint()) {
                "Capture metadata has no neutral color point"
            }
            require(neutral.all { it.isFinite() && it > 0f }) {
                "Neutral color point must contain three finite positive values"
            }
            return WhiteBalanceGains(
                red = neutral[1] / neutral[0],
                green = 1f,
                blue = neutral[1] / neutral[2],
            )
        }
    }
}

/** RAW-to-linear working RGB calibration consumed by the demosaic shaders. */
class RawColorShaderParameters private constructor(
    val revisionId: Long,
    private val values: FloatArray,
) {
    init {
        require(values.size * Float.SIZE_BYTES == SIZE_BYTES) {
            "RAW color parameter layout mismatch: ${values.size * Float.SIZE_BYTES} bytes, expected $SIZE_BYTES"
        }
    }

    fun toByteBuffer(): ByteBuffer = writeTo(
        ByteBuffer.allocateDirect(SIZE_BYTES).order(ByteOrder.nativeOrder()),
    )

    fun writeTo(target: ByteBuffer): ByteBuffer {
        require(target.isDirect && target.capacity() >= SIZE_BYTES) {
            "Spektra parameter target must be a direct buffer of at least $SIZE_BYTES bytes"
        }
        return target.order(ByteOrder.nativeOrder()).apply {
            values.forEachIndexed { index, value -> putFloat(index * Float.SIZE_BYTES, value) }
            position(0)
            limit(SIZE_BYTES)
        }
    }

    companion object {
        const val WHITE_BALANCE_EXPOSURE_OFFSET = 0
        const val HOT_PIXEL_REMOVAL_OFFSET = WHITE_BALANCE_EXPOSURE_OFFSET + 12
        const val COLOR_MATRIX_0_OFFSET = 16
        const val COLOR_MATRIX_1_OFFSET = 32
        const val COLOR_MATRIX_2_OFFSET = 48
        /** Digital gain already contained in the color matrix, or 0 for none. */
        const val DIGITAL_GAIN_OFFSET = 60
        const val TONE_OFFSET = 64
        const val FOCUS_PEAKING_OFFSET = TONE_OFFSET + 4
        const val INPUT_HIGHLIGHTS_OFFSET = TONE_OFFSET + 8
        const val EXPORT_HIGHLIGHT_RECOVERY_OFFSET = TONE_OFFSET + 12
        const val LEVELS_OFFSET = 80
        const val COLOR_CONTROLS_OFFSET = 96
        const val DCP_TABLE_OFFSET = COLOR_CONTROLS_OFFSET
        const val DCP_ILLUMINANT_WEIGHT_OFFSET = COLOR_CONTROLS_OFFSET + 4
        const val EXPOSURE_ZEBRA_OFFSET = COLOR_CONTROLS_OFFSET + 8
        const val INPUT_SHADOWS_OFFSET = COLOR_CONTROLS_OFFSET + 12
        const val TEXTURE_CONTROLS_OFFSET = 112
        const val EXPORT_CHROMA_DENOISE_OFFSET = TEXTURE_CONTROLS_OFFSET
        const val NOISE_PROFILE_S_OFFSET = TEXTURE_CONTROLS_OFFSET + 4
        const val NOISE_PROFILE_O_OFFSET = TEXTURE_CONTROLS_OFFSET + 8
        const val SHADOW_NOISE_S_OFFSET = 28
        const val SHADOW_NOISE_O_OFFSET = 44
        const val HIGHLIGHT_THRESHOLD_OFFSET = TEXTURE_CONTROLS_OFFSET + 12
        const val GEOMETRY_CONTROLS_OFFSET = 128
        /** Noise the chroma denoise expects, as a multiple of the noise profile, or 0 for the profile itself. */
        const val CHROMA_NOISE_SCALE_OFFSET = GEOMETRY_CONTROLS_OFFSET
        const val VIDEO_CHROMA_DENOISE_OFFSET = GEOMETRY_CONTROLS_OFFSET + 4
        const val DYNAMIC_RANGE_OFFSET = 144
        const val DYNAMIC_RANGE_RESPONSE_OFFSET = DYNAMIC_RANGE_OFFSET + 16
        const val DYNAMIC_RANGE_RESPONSE_SAMPLES = 2048
        const val LEGACY_SIZE_BYTES = DYNAMIC_RANGE_RESPONSE_OFFSET + DYNAMIC_RANGE_RESPONSE_SAMPLES * 4
        const val WB_SHIFT_MULTIPLIERS_OFFSET = LEGACY_SIZE_BYTES
        const val WB_SHIFT_PROTECTION_OFFSET = WB_SHIFT_MULTIPLIERS_OFFSET + 16
        const val WB_SHIFT_PROTECTION_SECOND_OFFSET = WB_SHIFT_PROTECTION_OFFSET + 16
        const val PRE_PROTECTION_SIZE_BYTES = WB_SHIFT_PROTECTION_OFFSET
        const val SIZE_BYTES = WB_SHIFT_PROTECTION_SECOND_OFFSET + 16
        const val PARAMETER_LAYOUT_VERSION = 3
        const val STD140_ALIGNMENT_BYTES = 16
        const val VEC4_SIZE_BYTES = 16
        const val LENS_SHADING_STRENGTH_OFFSET = LEVELS_OFFSET + 12
        const val LENS_SHADING_WIDTH_OFFSET = GEOMETRY_CONTROLS_OFFSET + 8
        const val LENS_SHADING_HEIGHT_OFFSET = GEOMETRY_CONTROLS_OFFSET + 12

        /** Upgrade old queued blocks, defaulting missing DR/WB fields to identity and new protection to off. */
        fun upgrade(source: ByteBuffer): ByteBuffer {
            val bytes = source.remaining()
            if (bytes == SIZE_BYTES) return source
            require(bytes == 144 || bytes == 160 || bytes == LEGACY_SIZE_BYTES || bytes == PRE_PROTECTION_SIZE_BYTES) {
                "Unsupported RAW color parameter block size: $bytes"
            }
            val old = source.duplicate()
            val upgraded = ByteBuffer.allocateDirect(SIZE_BYTES).order(ByteOrder.nativeOrder())
            old.limit(old.position() + bytes)
            upgraded.put(old)
            if (bytes == 144) {
                upgraded.putFloat(DYNAMIC_RANGE_OFFSET, 1f)
                upgraded.putFloat(DYNAMIC_RANGE_OFFSET + 4, 0.5f)
                upgraded.putFloat(DYNAMIC_RANGE_OFFSET + 8, 0f)
                upgraded.putFloat(DYNAMIC_RANGE_OFFSET + 12, 0f)
            }
            if (bytes <= LEGACY_SIZE_BYTES) {
                // These older blocks have no creative shift; default to its exact identity.
                upgraded.putFloat(WB_SHIFT_MULTIPLIERS_OFFSET, 1f)
                upgraded.putFloat(WB_SHIFT_MULTIPLIERS_OFFSET + 4, 1f)
                upgraded.putFloat(WB_SHIFT_MULTIPLIERS_OFFSET + 8, 1f)
                upgraded.putFloat(WB_SHIFT_MULTIPLIERS_OFFSET + 12, 0f)
            }
            // All pre-protection blocks default to no per-color protection.
            for (index in 0 until 8) {
                val offset = WB_SHIFT_PROTECTION_OFFSET + index * Float.SIZE_BYTES
                upgraded.putFloat(offset, 0f)
            }
            upgraded.position(0)
            upgraded.limit(SIZE_BYTES)
            return upgraded
        }

        /** Digital gain of saved color parameters. */
        fun digitalGain(color: ByteBuffer): Float =
            color.getFloat(DIGITAL_GAIN_OFFSET).takeIf { it.isFinite() && it > 0f } ?: 1f

        fun fromState(
            state: SpektraState,
            sensor: SensorMetadata,
            whiteBalance: WhiteBalanceGains,
            lensShadingMap: LensShadingMapParameters?,
            color: ResolvedLensColor? = null,
            focusPeakingStrength: Float = 0f,
            captureMetadata: RawCaptureMetadata? = null,
            exposureZebraEnabled: Boolean = false,
            videoMode: Boolean = false,
            videoChromaDenoise: Boolean = false,
            videoChromaDenoiseStrength: Float = 1f,
            videoHotPixelRemoval: Boolean = false,
            digitalGainEv: Float = 0f,
        ): RawColorShaderParameters = create(
            state = state,
            sensor = sensor,
            whiteBalance = whiteBalance,
            lensShadingMap = lensShadingMap,
            color = color,
            focusPeakingStrength = focusPeakingStrength,
            captureMetadata = captureMetadata,
            exposureZebraEnabled = exposureZebraEnabled,
            videoMode = videoMode,
            videoChromaDenoise = videoMode && videoChromaDenoise,
            videoChromaDenoiseStrength = videoChromaDenoiseStrength,
            videoHotPixelRemoval = videoMode && videoHotPixelRemoval,
            digitalGainEv = digitalGainEv,
        )

        fun fromState(
            state: SpektraState,
            sensor: SensorMetadata,
            captureMetadata: RawCaptureMetadata,
        ): RawColorShaderParameters = fromState(
            state,
            sensor,
            WhiteBalanceGains.fromRawCaptureMetadata(captureMetadata),
            LensShadingMapParameters.fromRawCaptureMetadataOrNull(captureMetadata),
        )

        fun fromCaptureSnapshot(
            snapshot: SpektraCaptureSnapshot,
            sensor: SensorMetadata,
            whiteBalance: WhiteBalanceGains,
            lensShadingMap: LensShadingMapParameters?,
            color: ResolvedLensColor? = null,
            captureMetadata: RawCaptureMetadata? = null,
            digitalGainEv: Float = 0f,
        ): RawColorShaderParameters = create(
            digitalGainEv = digitalGainEv,
            state = snapshot.state,
            capture = true,
            captureMetadata = captureMetadata,
            sensor = sensor,
            whiteBalance = whiteBalance,
            lensShadingMap = lensShadingMap,
            color = color,
        ).also {
            check(it.revisionId == snapshot.revisionId)
        }

        fun fromCaptureSnapshot(
            snapshot: VulkanCaptureSnapshot,
            sensor: SensorMetadata,
            whiteBalance: WhiteBalanceGains,
            lensShadingMap: LensShadingMapParameters?,
            color: ResolvedLensColor? = null,
            captureMetadata: RawCaptureMetadata? = null,
            digitalGainEv: Float = 0f,
        ): RawColorShaderParameters = fromCaptureSnapshot(
            snapshot.state, sensor, whiteBalance, lensShadingMap, color, captureMetadata, digitalGainEv,
        )

        fun fromCaptureSnapshot(
            snapshot: VulkanCaptureSnapshot,
            sensor: SensorMetadata,
            captureMetadata: RawCaptureMetadata,
        ): RawColorShaderParameters = fromCaptureSnapshot(
            snapshot.state,
            sensor,
            WhiteBalanceGains.fromRawCaptureMetadata(captureMetadata),
            LensShadingMapParameters.fromRawCaptureMetadataOrNull(captureMetadata),
            captureMetadata = captureMetadata,
        )

        private fun dynamicRangeControls(
            params: com.unspektrawesome.spektra.SpektraFilmParams,
            capture: Boolean,
            metadata: RawCaptureMetadata?,
        ): FloatArray {
            val math = com.unspektrawesome.spektra.DynamicRangeMath
            val mode = com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode
                .fromShaderValue(params.dynamicRangeProcessingMode)
            val controls = FloatArray(4 + math.CLASSIC_DR_V3_RESPONSE_SAMPLES)
            controls[1] = 0.5f
            controls[3] = mode.shaderValue.toFloat()
            if (mode != com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3 &&
                mode != com.unspektrawesome.spektra.DynamicRangeMath.ProcessingMode.CLASSIC_DR_V4_FUJI_TONE) {
                controls[0] = 1f
                if (params.dynamicRangeEnabled && capture && params.dynamicRangePercent > 100 &&
                    metadata?.captureProtectionAvailable == true) {
                    val dr = math.createParameters(params.dynamicRangePercent, metadata.actualRecoveryGain, mode)
                    controls[0] = dr.actualGain.toFloat()
                    controls[1] = dr.knee.toFloat()
                    controls[2] = dr.coefficient.toFloat()
                }
                return controls
            }

            if (!params.dynamicRangeEnabled || params.dynamicRangePercent <= 100) {
                controls[0] = 1f
                return controls
            }
            val actualGain = if (capture) {
                if (metadata?.captureProtectionAvailable != true) 1.0 else metadata.actualRecoveryGain
            } else math.gainFromPercent(params.dynamicRangePercent)
            controls[0] = actualGain.toFloat()
            controls[3] = if (capture) mode.shaderValue.toFloat() else 5f // Preview modes apply a look, not capture recovery.
            if (actualGain <= 1.0) return controls
            val placementDecision = com.unspektrawesome.spektra.SpektraCompositeResponseCache
                .placementDecision(params, actualGain)
            if (capture && metadata != null) {
                metadata.drV3PlacementFallbackReason = placementDecision.fallbackReason.orEmpty()
                metadata.drV3PlacementAnchors = placementDecision.anchors.joinToString(";")
            }
            val responsePlacement = placementDecision.map
            if (responsePlacement != null && responsePlacement.size == math.CLASSIC_DR_V3_RESPONSE_SAMPLES) {
                controls[2] = 1f
                responsePlacement.copyInto(controls, destinationOffset = 4)
            }
            return controls
        }

        private fun create(
            state: SpektraState,
            capture: Boolean = false,
            focusPeakingStrength: Float = 0f,
            exposureZebraEnabled: Boolean = false,
            captureMetadata: RawCaptureMetadata? = null,
            sensor: SensorMetadata,
            whiteBalance: WhiteBalanceGains,
            lensShadingMap: LensShadingMapParameters?,
            color: ResolvedLensColor? = null,
            videoMode: Boolean = false,
            videoChromaDenoise: Boolean = false,
            videoChromaDenoiseStrength: Float = 1f,
            videoHotPixelRemoval: Boolean = false,
            digitalGainEv: Float = 0f,
        ): RawColorShaderParameters {
            require(videoChromaDenoiseStrength.isFinite() && videoChromaDenoiseStrength in 0f..1f)
            require(digitalGainEv.isFinite())
            val calibrated = color?.matrix(whiteBalance) ?: RawColorCalibration.afterWhiteBalance(sensor.colorCalibration, whiteBalance)
            // Like a higher ISO, the gain brightens the linear picture before spektrafilm receives it.
            val gain = 2f.pow(digitalGainEv)
            val matrix = if (digitalGainEv == 0f) calibrated else FloatArray(calibrated.size) { calibrated[it] * gain }
            val denoise = capture && state.params.exportChromaDenoise
            val hotPixels = if (capture) state.params.exportHotPixelRemoval else videoHotPixelRemoval
            val photoPeaking = focusPeakingStrength > 0f && !videoMode
            val noise = if (capture || videoChromaDenoise || hotPixels || focusPeakingStrength > 0f) ChromaNoiseProfile.resolveNoiseProfilePair(
                captureMetadata?.noiseProfile(), captureMetadata?.sensitivityIso ?: 100,
            ) else floatArrayOf(0f, 0f)
            // Some phones report less noise than their photos carry. The demosaic's shadow
            // smoothing never assumes less than the level expected from the photo's ISO.
            val isoNoise = ChromaNoiseProfile.resolveNoiseProfilePair(0f, 0f, captureMetadata?.sensitivityIso ?: 100)
            val shadowNoise = if (capture) floatArrayOf(maxOf(noise[0], isoNoise[0]), maxOf(noise[1], isoNoise[1]))
                else floatArrayOf(0f, 0f)
            return RawColorShaderParameters(
                revisionId = state.revisionId,
                values = floatArrayOf(
                    whiteBalance.red, whiteBalance.green, whiteBalance.blue, if (hotPixels) 1f else 0f,
                    matrix[0], matrix[3], matrix[6], shadowNoise[0],
                    matrix[1], matrix[4], matrix[7], shadowNoise[1],
                    matrix[2], matrix[5], matrix[8], if (digitalGainEv == 0f) 0f else gain,
                    if (state.params.enabled || photoPeaking) 0f else 1f, if (capture) 0f else focusPeakingStrength, state.params.inputHighlights,
                    if (capture && state.params.exportHighlightRecovery) 1f else 0f,
                    if (videoMode) 1f else 0f, 0f, 1f, if (color?.settings?.lensShadingEnabled != false) 1f else 0f,
                    RawCalibrationTables.dcpOffset(lensShadingMap, color?.activeDcp).toFloat(),
                    color?.illuminantWeight(whiteBalance) ?: 1f, if (!capture && exposureZebraEnabled) 1f else 0f,
                    if (photoPeaking) 0f else state.params.inputShadows,
                    if (denoise) state.params.chromaDenoiseStrength else 0f, noise[0], noise[1],
                    1f + state.params.inputHighlightThreshold,
                    0f,
                    if (videoChromaDenoise) videoChromaDenoiseStrength else 0f,
                    lensShadingMap?.width?.toFloat() ?: 0f,
                    lensShadingMap?.height?.toFloat() ?: 0f,
                ) + dynamicRangeControls(state.params, capture, captureMetadata) +
                    RawWhiteBalanceShift.normalizedMultipliers(state.params.wbShiftRed, state.params.wbShiftBlue) +
                    RawWhiteBalanceShift.protectionParameters(state.params.wbShiftProtection),
            )
        }


    }
}

data class VulkanCaptureSnapshot(
    val state: SpektraCaptureSnapshot,
    val frameSeed: FrameSeedSnapshot,
) {
    val revisionId: Long get() = state.revisionId

    companion object {
        fun from(
            state: SpektraCaptureSnapshot,
            metadata: RawCaptureMetadata,
        ): VulkanCaptureSnapshot = VulkanCaptureSnapshot(
            state,
            FrameSeedSnapshot.fromFrameNumber(metadata.frameNumber),
        )
    }
}
