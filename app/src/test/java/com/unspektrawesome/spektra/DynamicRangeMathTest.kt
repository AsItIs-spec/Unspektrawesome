package com.unspektrawesome.spektra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.log2

class DynamicRangeMathTest {
    @Test fun requestedStopsUseLog2Gain() {
        assertEquals(0.0, DynamicRangeMath.stopsFromPercent(100), 1e-12)
        assertEquals(1.0, DynamicRangeMath.stopsFromPercent(200), 1e-12)
        assertEquals(log2(3.0), DynamicRangeMath.stopsFromPercent(300), 1e-12)
        assertEquals(2.0, DynamicRangeMath.stopsFromPercent(400), 1e-12)
        assertEquals(3.0, DynamicRangeMath.stopsFromPercent(800), 1e-12)
    }

    @Test fun shutterProtectionClampsToTheDeviceLimits() {
        assertEquals(5_000_000L,
            DynamicRangeMath.protectedExposureTime(20_000_000L, 400, 1_000_000L, 100_000_000L))
        assertEquals(2_000_000L,
            DynamicRangeMath.protectedExposureTime(20_000_000L, 1600, 2_000_000L, 100_000_000L))
        assertEquals(20_000_000L,
            DynamicRangeMath.protectedExposureTime(20_000_000L, 100, 1_000_000L, 40_000_000L))
    }

    @Test fun rationalShoulderIsContinuousMonotoneAndPreservesGrey() {
        for (percent in 100..1600) {
            val gain = DynamicRangeMath.gainFromPercent(percent)
            val coefficient = DynamicRangeMath.shoulderCoefficient(gain)
            assertTrue(coefficient >= 0.0)
            assertEquals(0.0, DynamicRangeMath.compressRecoveredLuminance(0.0, gain), 1e-10)
            assertEquals(0.18, DynamicRangeMath.processProtectedLuminance(
                0.18 / gain, gain, DynamicRangeMath.ProcessingMode.CLASSIC_DR), 1e-9)
            assertEquals(1.0, DynamicRangeMath.compressRecoveredLuminance(gain, gain), 1e-9)
            assertEquals(0.5, DynamicRangeMath.compressRecoveredLuminance(0.5, gain), 1e-9)
            var previous = -1.0
            for (i in 0..1000) {
                val value = DynamicRangeMath.compressRecoveredLuminance(i / 1000.0, gain)
                assertTrue("DR$percent is non-monotone at $i", value > previous)
                assertTrue(value.isFinite())
                previous = value
            }
            val epsilon = 1e-6
            val left = (DynamicRangeMath.compressRecoveredLuminance(0.5, gain) -
                DynamicRangeMath.compressRecoveredLuminance(0.5 - epsilon, gain)) / epsilon
            val right = (DynamicRangeMath.compressRecoveredLuminance(0.5 + epsilon, gain) -
                DynamicRangeMath.compressRecoveredLuminance(0.5, gain)) / epsilon
            assertEquals(1.0, left, 1e-5)
            assertEquals(1.0, right, 1e-5)
            assertTrue(abs(left - right) < 1e-5)
        }
    }

    @Test fun dr100IsAnIdentityAndModesDoNotDoubleRecover() {
        for (value in listOf(-0.1, 0.0, 0.01, 0.18, 0.5, 1.0, 2.0, 4.0)) {
            assertEquals(value, DynamicRangeMath.processProtectedLuminance(
                value, 1.0, DynamicRangeMath.ProcessingMode.CLASSIC_DR), 0.0)
            assertEquals(value, DynamicRangeMath.processProtectedLuminance(
                value, 1.0, DynamicRangeMath.ProcessingMode.FILM_NATIVE), 0.0)
        }
        assertEquals(2.0, DynamicRangeMath.processProtectedLuminance(
            0.5, 4.0, DynamicRangeMath.ProcessingMode.FILM_NATIVE), 0.0)
        assertEquals(1.0, DynamicRangeMath.processProtectedLuminance(
            0.25, 4.0, DynamicRangeMath.ProcessingMode.CLASSIC_DR), 1e-9)
    }

    @Test fun oldColorParameterBlocksUpgradeWithoutApplyingDr() {
        val legacy = java.nio.ByteBuffer.allocateDirect(144).order(java.nio.ByteOrder.nativeOrder())
        for (i in 0 until 144) legacy.put(i, i.toByte())
        legacy.position(0)
        legacy.limit(144)
        val upgraded = com.unspektrawesome.vulkan.params.RawColorShaderParameters.upgrade(legacy)
        assertEquals(160, upgraded.remaining())
        for (i in 0 until 144) assertEquals(legacy.get(i), upgraded.get(i))
        assertEquals(1f, upgraded.getFloat(com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET), 0f)
        assertEquals(0f, upgraded.getFloat(com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 12), 0f)
    }

    @Test fun captureMetadataKeepsActualExposureRecovery() {
        val dr = com.unspektrawesome.capture.DynamicRangeCaptureMetadata(
            requestedDrPercent = 400, requestedDrStops = 2.0, actualDrStops = 1.0,
            actualRecoveryGain = 2.0, baselineExposureTimeNs = 20_000_000L,
            actualExposureTimeNs = 10_000_000L, baselineSensitivity = 100,
            actualSensitivity = 100, processingMode = 2, captureProtectionAvailable = true,
            achievedDrPercent = 200.0, protectionMode = "SENSOR_SHUTTER",
            requestedAeMode = 0, returnedAeMode = 0,
        )
        val metadata = com.unspektrawesome.capture.CaptureMetadata(
            sensorTimestampNs = 1L, exposureTimeNs = 10_000_000L, sensitivityIso = 100,
            focalLengthMm = 24f, lensModel = "test", dynamicRange = dr,
        )
        val restored = com.unspektrawesome.capture.CaptureMetadata.fromJson(metadata.toJson())
        val restoredDr = requireNotNull(restored.dynamicRange)
        assertEquals(400, restoredDr.requestedDrPercent)
        assertEquals(2.0, restoredDr.actualRecoveryGain, 0.0)
        assertEquals(200.0, restoredDr.achievedDrPercent!!, 0.0)
        assertEquals("SENSOR_SHUTTER", restoredDr.protectionMode)
        assertEquals(0, restoredDr.requestedAeMode)
        assertEquals(0, restoredDr.returnedAeMode)
        assertEquals(20_000_000L, restoredDr.baselineExposureTimeNs)
    }

    @Test fun captureDiagnosticsDistinguishSelectedAndEffectiveDrAndDoNotInventLegacyValues() {
        val selectedAndEffective = com.unspektrawesome.capture.DynamicRangeCaptureMetadata(
            requestedDrPercent = 800, requestedDrStops = 3.0, actualDrStops = 0.0,
            actualRecoveryGain = 1.0, baselineExposureTimeNs = 0L,
            actualExposureTimeNs = 10_000_000L, baselineSensitivity = 0,
            actualSensitivity = 100, processingMode = 2, captureProtectionAvailable = false,
            selectedDrPercent = 800, selectedDrEnabled = true, effectiveCaptureDrPercent = 100,
            bypassReason = "PREVIEW_FRAME_CAPTURE_NO_STILL_PROTECTION",
            diagnosticsVersion = 1,
        )
        val restored = com.unspektrawesome.capture.DynamicRangeCaptureMetadata.fromJson(selectedAndEffective.toJson())
        assertTrue(restored.selectedDrPercent == 800)
        assertTrue(restored.selectedDrEnabled == true)
        assertTrue(restored.effectiveCaptureDrPercent == 100)
        assertEquals("PREVIEW_FRAME_CAPTURE_NO_STILL_PROTECTION", restored.bypassReason)

        val legacy = com.unspektrawesome.capture.DynamicRangeCaptureMetadata.fromJson(
            JSONObject().put("requestedDrPercent", 100).put("captureProtectionAvailable", false),
        )
        assertEquals(0, legacy.diagnosticsVersion)
        assertEquals(null, legacy.selectedDrPercent)
        assertEquals(null, legacy.effectiveCaptureDrPercent)
        assertEquals(null, legacy.drControls)
        assertEquals(null, legacy.requestedExposureCompensation)
    }

    @Test fun missingOrInvalidLegacyDrProfileLoadsAsDr100() {
        assertEquals(100, SpektraFilmParams.fromJson(JSONObject()).dynamicRangePercent)
        assertEquals(false, SpektraFilmParams.fromJson(JSONObject()).applyDynamicRangeToManualExposure)
        assertEquals(100, SpektraFilmParams.fromJson(JSONObject().put("dynamicRangePercent", 0)).dynamicRangePercent)
        val manualOverride = SpektraFilmParams(applyDynamicRangeToManualExposure = true)
        assertEquals(true, SpektraFilmParams.fromJson(manualOverride.toJsonObject()).applyDynamicRangeToManualExposure)
        val custom = SpektraFilmParams(dynamicRangePercent = 537, dynamicRangeEnabled = false,
            dynamicRangeProcessingMode = DynamicRangeMath.ProcessingMode.FILM_NATIVE.shaderValue)
        val restored = SpektraFilmParams.fromJson(custom.toJsonObject())
        assertEquals(537, restored.dynamicRangePercent)
        assertEquals(false, restored.dynamicRangeEnabled)
        assertEquals(custom.dynamicRangeProcessingMode, restored.dynamicRangeProcessingMode)
        val resolvedForCamera = SpektraCameraContract.resolve(restored)
        assertEquals(537, resolvedForCamera.dynamicRangePercent)
        assertEquals(false, resolvedForCamera.dynamicRangeEnabled)
        assertEquals(custom.dynamicRangeProcessingMode, resolvedForCamera.dynamicRangeProcessingMode)
    }
}
