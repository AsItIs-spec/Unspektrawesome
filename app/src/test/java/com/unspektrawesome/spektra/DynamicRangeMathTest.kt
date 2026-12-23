package com.unspektrawesome.spektra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow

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

    @Test fun classicV2MatchesReferenceEndpointsContinuityAndMonotonicity() {
        assertEquals(3.0 / 7.0, DynamicRangeMath.classicV2Q(2.0), 1e-12)
        // Frozen reference outputs produced by the supplied Python classic_v2(y, g, .5, 1.0, .5).
        assertEquals(0.591420315773788, DynamicRangeMath.classicV2RecoveredLuminance(0.6, 1.25), 1e-12)
        assertEquals(0.656813350709644, DynamicRangeMath.classicV2RecoveredLuminance(0.75, 2.0), 1e-12)
        assertEquals(0.685175492360062, DynamicRangeMath.classicV2RecoveredLuminance(1.0, 4.0), 1e-12)
        assertEquals(0.645469598973702, DynamicRangeMath.classicV2RecoveredLuminance(1.0, 16.0), 1e-12)
        for (percent in 101..1600) {
            val gain = percent / 100.0
            val q = DynamicRangeMath.classicV2Q(gain)
            assertTrue("V2 q must be in (0, 1] for DR$percent", q > 0.0 && q <= 1.0)
            assertEquals(1.0, DynamicRangeMath.classicV2RecoveredLuminance(gain, gain), 1e-10)
            assertEquals(0.5, DynamicRangeMath.classicV2RecoveredLuminance(0.5, gain), 0.0)

            var previous = -1.0
            for (i in 0..1000) {
                val recovered = gain * i / 1000.0
                val mapped = DynamicRangeMath.classicV2RecoveredLuminance(recovered, gain)
                assertTrue("V2 DR$percent is non-monotone at $i", mapped > previous)
                assertTrue(mapped.isFinite())
                previous = mapped
            }

            val epsilon = 1e-6
            val transition = 0.5 * 2.0.pow(DynamicRangeMath.CLASSIC_DR_V2_TRANSITION_STOPS)
            val left = (DynamicRangeMath.classicV2RecoveredLuminance(transition, gain) -
                DynamicRangeMath.classicV2RecoveredLuminance(transition - epsilon, gain)) / epsilon
            val right = (DynamicRangeMath.classicV2RecoveredLuminance(transition + epsilon, gain) -
                DynamicRangeMath.classicV2RecoveredLuminance(transition, gain)) / epsilon
            assertTrue("V2 DR$percent derivative is discontinuous at transition", abs(left - right) < 1e-5)
        }
    }

    @Test fun classicV3MatchesIntegratedSmootherstepReferenceAndDR400Values() {
        val mode = DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3
        assertEquals(0.2693714530, DynamicRangeMath.classicV3RecoveredLuminance(0.4, 4.0), 1e-9)
        assertEquals(0.4719260836, DynamicRangeMath.classicV3RecoveredLuminance(1.2, 4.0), 1e-9)
        assertEquals(1.0, DynamicRangeMath.classicV3RecoveredLuminance(4.0, 4.0), 1e-12)
        assertEquals(0.4, DynamicRangeMath.classicV3RecoveredLuminance(0.4, 1.0), 0.0)
        assertEquals(0.15, DynamicRangeMath.classicV3RecoveredLuminance(0.15, 4.0), 0.0)
        assertEquals(0.9, DynamicRangeMath.classicV3RecoveredLuminance(3.6, 4.0), 1e-12)
        assertEquals(mode, DynamicRangeMath.ProcessingMode.fromShaderValue(4))

        for (percent in 101..1600 step 25) {
            val gain = percent / 100.0
            var previous = -1.0
            val maxSample = (gain * DynamicRangeMath.CLASSIC_DR_V3_SHOULDER_STRENGTH * 100.0).toInt() + 100
            for (i in 0..maxSample) {
                val y = i / 100.0
                val mapped = DynamicRangeMath.classicV3RecoveredLuminance(y, gain)
                assertTrue("V3 is non-monotone for gain=$gain at $y", mapped >= previous - 1e-12)
                assertTrue("V3 exceeds recovered luminance", mapped <= y + 1e-12)
                assertTrue("V3 falls below protected luminance", mapped + 1e-12 >= y / gain)
                previous = mapped
            }
        }
    }

    @Test fun responsePlacementUsesLogarithmicTargetsAtDR400Anchors() {
        val knee = 0.23
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(3201) { index ->
                val x = 32.0 * index / 3200.0
                if (x <= knee) 0.55 * x / knee else minOf(1.4, 0.55 + 0.22 * (x - knee))
            },
            maximum = 32.0,
        )
        assertTrue(response.usable)
        assertEquals(0.55, response.sample(knee), 1e-12)
        val map = response.compensatedPlacement(4.0, count = 3201)
        assertEquals(0.709525, response.sample(map[100].toDouble()), 0.001)
        assertEquals(0.784763, response.sample(map[200].toDouble()), 0.001)
        assertEquals(0.860000, response.sample(map[400].toDouble()), 0.001)
        assertEquals(knee, map[23].toDouble(), 1e-6)
        for (index in 1 until map.size) assertTrue(map[index] >= map[index - 1])
    }

    @Test fun responsePlacementHighlightsOnlyMoveTheV3CeilingAndRemainMonotone() {
        val knee = 0.23
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(3201) { index ->
                val x = 32.0 * index / 3200.0
                if (x <= knee) 0.55 * x / knee else minOf(1.4, 0.55 + 0.22 * (x - knee))
            },
            maximum = 32.0,
        )
        val targetAnchors = mapOf(
            -3 to listOf(0.679, 0.739, 0.800),
            0 to listOf(0.710, 0.785, 0.860),
            3 to listOf(0.740, 0.830, 0.920),
        )
        val guardedOutputs = mapOf(
            -3 to listOf(0.679, 0.739, 0.800),
            0 to listOf(0.710, 0.785, 0.860),
            // At y=1 the target exceeds R(y), so min(y, inverseResponse(target)) keeps R(f(y)) near 0.719.
            3 to listOf(0.719, 0.830, 0.920),
        )
        for ((highlights, targets) in targetAnchors) {
            val map = response.compensatedPlacement(4.0, count = 3201, dynamicRangeHighlights = highlights)
            for (index in 1 until map.size) assertTrue("h=$highlights at $index", map[index] >= map[index - 1])
            val targetWhite = minOf(0.86 + 0.02 * highlights, response.sample(32.0))
            listOf(100, 200, 400).forEachIndexed { anchorIndex, sample ->
                val y = sample / 100.0
                val targetBeforeGuard = 0.55 + (targetWhite - 0.55) * kotlin.math.ln(y / knee) / kotlin.math.ln(4.0 / knee)
                assertEquals("h=$highlights target at y=$y", targets[anchorIndex], targetBeforeGuard, 0.003)
                assertEquals("h=$highlights guarded output at y=$y", guardedOutputs.getValue(highlights)[anchorIndex],
                    response.sample(map[sample].toDouble()), 0.001)
            }
            val identity = response.compensatedPlacement(1.0, count = 3201, dynamicRangeHighlights = highlights)
            for (index in identity.indices) assertEquals(32.0 * index / identity.lastIndex, identity[index].toDouble(), 1e-5)
        }
    }

    @Test fun dynamicRangeHighlightsRoundTripAndStayOutsideNativeParameterBlock() {
        val old = SpektraFilmParams.fromJson(JSONObject())
        assertEquals(0, old.dynamicRangeHighlights)
        val params = SpektraFilmParams(dynamicRangeHighlights = -3)
        val restored = SpektraFilmParams.fromJson(params.toJsonObject())
        assertEquals(-3, restored.dynamicRangeHighlights)
        assertEquals(3, SpektraFilmParams.fromJson(JSONObject().put("dynamicRangeHighlights", 9)).dynamicRangeHighlights)
        assertEquals(params.toByteBuffer().remaining(), restored.toByteBuffer().remaining())
        assertEquals(params.toByteBuffer().capacity(), SpektraFilmParams(dynamicRangeHighlights = 3).toByteBuffer().capacity())
        val a = params.toByteBuffer()
        val b = SpektraFilmParams(dynamicRangeHighlights = 3).toByteBuffer()
        assertEquals(a.remaining(), b.remaining())
        for (index in 0 until a.remaining()) assertEquals(a.get(index), b.get(index))
    }

    @Test fun responsePlacementIsMonotoneBoundedAndFallsBackAtFlatOrInvalidRegions() {
        val gain = 4.0
        val flat = DynamicRangeMath.NeutralCompositeResponseLut(DoubleArray(2049) { 0.5 }, maximum = 32.0)
        val flatMap = flat.compensatedPlacement(gain)
        for (i in flatMap.indices) {
            val y = 32.0 * i / (flatMap.lastIndex)
            assertEquals(DynamicRangeMath.classicV3RecoveredLuminance(y, gain), flatMap[i].toDouble(), 1e-5)
        }
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(2049) { i -> (32.0 * i / 2048.0).pow(1.2) }, maximum = 32.0,
        )
        val mapped = response.compensatedPlacement(gain)
        var previous = -1f
        for (i in mapped.indices) {
            val y = 32f * i / mapped.lastIndex
            assertTrue(mapped[i] >= previous)
            assertTrue(mapped[i] <= y + 1e-5f)
            if (y <= DynamicRangeMath.CLASSIC_DR_V3_SHOULDER_START)
                assertEquals(y, mapped[i], 1e-6f)
            previous = mapped[i]
        }
        val invalid = DynamicRangeMath.NeutralCompositeResponseLut(doubleArrayOf(0.0, Double.NaN, 0.2))
        assertTrue(!invalid.usable)
    }

    @Test fun responsePlacementKeepsDifferentFilmPrintHighlightsAtTheChosenOutputTarget() {
        val responseFunctions = listOf<(Double) -> Double>(
            { x -> 1.0 - kotlin.math.exp(-1.5 * x) }, // soft shoulder
            { x -> (x / (x + 0.08)).pow(1.35) }, // high-contrast toe and shoulder
            { x -> minOf(0.96, x * 0.82) }, // early clipping plateau
        )
        for ((profile, responseFunction) in responseFunctions.withIndex()) {
            val response = DynamicRangeMath.NeutralCompositeResponseLut(
                DoubleArray(4097) { index ->
                    val x = 32.0 * index / 4096.0
                    responseFunction(x)
                },
                maximum = 32.0,
            )
            assertTrue("synthetic response $profile should be usable", response.usable)
            for (gain in listOf(2.0, 4.0)) {
                val map = response.compensatedPlacement(gain, count = 4097)
                val k = minOf(0.25, inverseResponseForTest(response, 0.55))
                var previous = -1f
                for (index in map.indices) {
                    val y = 32.0 * index / map.lastIndex
                    val mapped = map[index].toDouble()
                    assertTrue("profile=$profile gain=$gain non-monotone at $y", mapped >= previous)
                    assertTrue("profile=$profile gain=$gain exceeds y", mapped <= y + 1e-5)
                    if (y <= k) assertEquals(y, mapped, 1e-5)
                    previous = map[index]
                }
                val gainIndex = (gain / 32.0 * map.lastIndex).toInt()
                val mappedGain = map[gainIndex].toDouble()
                val target = minOf(0.86, response.sample(32.0))
                if (response.sample(gain) > target) {
                    assertEquals("profile=$profile gain=$gain output target", target,
                        response.sample(mappedGain), 0.01)
                }
                val belowKIndex = ((k * map.lastIndex / 32.0).toInt()).coerceAtLeast(0)
                assertTrue("profile=$profile gain=$gain should join continuously at k",
                    kotlin.math.abs(map[belowKIndex + 1] - map[belowKIndex]) < 0.02f)
            }
            val identity = response.compensatedPlacement(1.0, count = 4097)
            for (index in identity.indices) {
                assertEquals(32.0 * index / identity.lastIndex, identity[index].toDouble(), 1e-5)
            }
        }
    }

    private fun inverseResponseForTest(response: DynamicRangeMath.NeutralCompositeResponseLut, target: Double): Double {
        var low = 0.0
        var high = 32.0
        repeat(60) {
            val middle = (low + high) * 0.5
            if (response.sample(middle) < target) low = middle else high = middle
        }
        return high
    }

    @Test fun responseThresholdInputsInterpolateAgainstTheResponseMaximum() {
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(33) { index -> index / 32.0 }, maximum = 1.0,
        )
        assertTrue(response.usable)
        for (fraction in listOf(0.55, 0.80, 0.90, 0.98)) {
            assertEquals(fraction, response.sample(response.inputAtMaximumFraction(fraction)), 1e-12)
        }
    }

    @Test fun responseCurveRunningMaximumToleratesSmallRendererDips() {
        val curve = DoubleArray(161) { index ->
            val x = 32.0 * index / 160.0
            x / 32.0
        }
        curve[80] = curve[79] - 1e-5
        val response = DynamicRangeMath.NeutralCompositeResponseLut(curve, maximum = 32.0)
        assertTrue("A small half-float response dip should be repaired by the running maximum", response.usable)
        val map = response.compensatedPlacement(4.0)
        for (index in 1 until map.size) assertTrue(map[index] >= map[index - 1])
    }

    @Test fun v3RecoversExactlyOnceAndKeepsExistingModeIdsAndDefault() {
        for (gain in listOf(1.25, 2.0, 4.0, 16.0)) {
            assertEquals(1.0, DynamicRangeMath.processProtectedLuminance(
                1.0, gain, DynamicRangeMath.ProcessingMode.CLASSIC_DR_V2), 1e-10)
        }
        assertEquals(1, DynamicRangeMath.ProcessingMode.FILM_NATIVE.shaderValue)
        assertEquals(2, DynamicRangeMath.ProcessingMode.CLASSIC_DR.shaderValue)
        assertEquals(3, DynamicRangeMath.ProcessingMode.CLASSIC_DR_V2.shaderValue)
        assertEquals(4, DynamicRangeMath.ProcessingMode.CLASSIC_DR_V3.shaderValue)
        assertEquals(2, SpektraFilmParams().dynamicRangeProcessingMode)
        assertEquals(3, SpektraFilmParams.fromJson(JSONObject().put("dynamicRangeProcessingMode", 3))
            .dynamicRangeProcessingMode)
        assertEquals(4, SpektraFilmParams.fromJson(JSONObject().put("dynamicRangeProcessingMode", 4))
            .dynamicRangeProcessingMode)
        assertEquals(DynamicRangeMath.shoulderCoefficient(4.0), DynamicRangeMath.shaderControlValue(
            4.0, DynamicRangeMath.ProcessingMode.CLASSIC_DR), 0.0)
        assertEquals(DynamicRangeMath.classicV2Q(4.0), DynamicRangeMath.shaderControlValue(
            4.0, DynamicRangeMath.ProcessingMode.CLASSIC_DR_V2), 0.0)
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
        assertEquals(0.5, DynamicRangeMath.processProtectedLuminance(
            0.5, 4.0, DynamicRangeMath.ProcessingMode.OFF), 0.0)
        assertEquals(0.5, DynamicRangeMath.processProtectedLuminance(
            0.5, 1.0, DynamicRangeMath.ProcessingMode.FILM_NATIVE), 0.0)
        assertEquals(1.0, DynamicRangeMath.processProtectedLuminance(
            0.25, 4.0, DynamicRangeMath.ProcessingMode.CLASSIC_DR), 1e-9)
    }

    @Test fun oldColorParameterBlocksUpgradeWithoutApplyingDr() {
        val legacy = java.nio.ByteBuffer.allocateDirect(144).order(java.nio.ByteOrder.nativeOrder())
        for (i in 0 until 144) legacy.put(i, i.toByte())
        legacy.position(0)
        legacy.limit(144)
        val upgraded = com.unspektrawesome.vulkan.params.RawColorShaderParameters.upgrade(legacy)
        assertEquals(com.unspektrawesome.vulkan.params.RawColorShaderParameters.SIZE_BYTES, upgraded.remaining())
        for (i in 0 until 144) assertEquals(legacy.get(i), upgraded.get(i))
        assertEquals(1f, upgraded.getFloat(com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET), 0f)
        assertEquals(0f, upgraded.getFloat(com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_OFFSET + 12), 0f)

        val v2Block = java.nio.ByteBuffer.allocateDirect(160).order(java.nio.ByteOrder.nativeOrder())
        for (i in 0 until 160) v2Block.put(i, (255 - i).toByte())
        v2Block.position(0)
        v2Block.limit(160)
        val upgradedV2 = com.unspektrawesome.vulkan.params.RawColorShaderParameters.upgrade(v2Block)
        for (i in 0 until 160) assertEquals(v2Block.get(i), upgradedV2.get(i))
        assertEquals(com.unspektrawesome.vulkan.params.RawColorShaderParameters.SIZE_BYTES, upgradedV2.remaining())

        val previousLayout = java.nio.ByteBuffer.allocateDirect(
            com.unspektrawesome.vulkan.params.RawColorShaderParameters.LEGACY_SIZE_BYTES,
        ).order(java.nio.ByteOrder.nativeOrder())
        previousLayout.putFloat(com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_RESPONSE_OFFSET, 0.375f)
        previousLayout.position(0)
        previousLayout.limit(previousLayout.capacity())
        val upgradedPrevious = com.unspektrawesome.vulkan.params.RawColorShaderParameters.upgrade(previousLayout)
        assertEquals(com.unspektrawesome.vulkan.params.RawColorShaderParameters.SIZE_BYTES, upgradedPrevious.remaining())
        assertEquals(0.375f, upgradedPrevious.getFloat(
            com.unspektrawesome.vulkan.params.RawColorShaderParameters.DYNAMIC_RANGE_RESPONSE_OFFSET), 0f)
        val shiftOffset = com.unspektrawesome.vulkan.params.RawColorShaderParameters.WB_SHIFT_MULTIPLIERS_OFFSET
        assertEquals(1f, upgradedPrevious.getFloat(shiftOffset), 0f)
        assertEquals(1f, upgradedPrevious.getFloat(shiftOffset + 4), 0f)
        assertEquals(1f, upgradedPrevious.getFloat(shiftOffset + 8), 0f)
        assertEquals(0f, upgradedPrevious.getFloat(shiftOffset + 12), 0f)
    }

    @Test fun captureMetadataKeepsActualExposureRecovery() {
        val dr = com.unspektrawesome.capture.DynamicRangeCaptureMetadata(
            requestedDrPercent = 400, requestedDrStops = 2.0, actualDrStops = 1.0,
            actualRecoveryGain = 2.0, baselineExposureTimeNs = 20_000_000L,
            actualExposureTimeNs = 10_000_000L, baselineSensitivity = 100,
            actualSensitivity = 100, processingMode = 3, captureProtectionAvailable = true,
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
        assertEquals(3, restoredDr.processingMode)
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
