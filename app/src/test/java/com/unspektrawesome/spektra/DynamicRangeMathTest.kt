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

    @Test fun responsePlacementUsesEncodedLinearStopsAndPreservesIdentityRegion() {
        fun encode(linear: Double) = if (linear <= 0.0031308) 12.92 * linear else 1.055 * linear.pow(1.0 / 2.4) - 0.055
        fun decode(encoded: Double) = if (encoded <= 0.04045) encoded / 12.92 else ((encoded + 0.055) / 1.055).pow(2.4)
        val responseMaximum = decode(0.918)
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(4097) { index ->
                val x = 32.0 * index / 4096.0
                encode(responseMaximum * (1.0 - kotlin.math.exp(-x / 0.5)))
            }, maximum = 32.0,
        )
        val map = requireNotNull(response.compensatedPlacement(4.0, count = 4097))
        for (index in 1 until map.size) assertTrue("map must strictly rise at $index", map[index] > map[index - 1])
        for (index in 0..(DynamicRangeMath.CLASSIC_DR_V3_SHOULDER_START / 32.0 * map.lastIndex).toInt()) {
            val y = 32.0 * index / map.lastIndex
            assertEquals("V3 identity region y=$y", y, map[index].toDouble(), 1e-5)
        }
        val shoulder = DynamicRangeMath.CLASSIC_DR_V3_SHOULDER_START
        val responseAtShoulder = response.sample(shoulder)
        val ceiling = response.sample(32.0) * 0.98
        val maximumStops = kotlin.math.ln(32.0 / shoulder) / kotlin.math.ln(2.0)
        val recoveryEndStops = kotlin.math.ln((4.0 * DynamicRangeMath.CLASSIC_DR_V3_SHOULDER_STRENGTH) / shoulder) / kotlin.math.ln(2.0)
        for (y in listOf(0.3, 0.5)) {
            val index = (y / 32.0 * map.lastIndex).toInt()
            val actualY = 32.0 * index / map.lastIndex
            val mapped = map[index].toDouble()
            val stops = kotlin.math.ln(actualY / shoulder) / kotlin.math.ln(2.0)
            val rise = if (stops <= recoveryEndStops) 0.98 * stops / recoveryEndStops
                else 0.98 + 0.02 * (stops - recoveryEndStops) / (maximumStops - recoveryEndStops)
            val target = responseAtShoulder + (ceiling - responseAtShoulder) * rise
            assertTrue(mapped <= actualY)
            assertEquals("R(f(y)) encoded at $actualY", target, response.sample(mapped), 0.01)
        }
    }

    @Test fun responsePlacementDiffersFromBaselineAtBrightAnchorsAndApproachesReachableWhite() {
        fun encode(linear: Double) = if (linear <= 0.0031308) 12.92 * linear else 1.055 * linear.pow(1.0 / 2.4) - 0.055
        fun decode(encoded: Double) = if (encoded <= 0.04045) encoded / 12.92 else ((encoded + 0.055) / 1.055).pow(2.4)
        val maximum = decode(0.918)
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(4097) { index ->
                val x = 32.0 * index / 4096.0
                encode(maximum * (1.0 - kotlin.math.exp(-x / 6.0)))
            }, maximum = 32.0,
        )
        val map = requireNotNull(response.compensatedPlacement(4.0, count = 4097))
        val ceiling = response.sampleLinearLight(32.0) * 0.98
        var previousResponse = Double.NEGATIVE_INFINITY
        var firstDistanceToWhite = Double.NaN
        var lastDistanceToWhite = Double.NaN
        for (y in listOf(2.0, 4.0, 8.0, 16.0)) {
            val index = (y / 32.0 * map.lastIndex).toInt()
            val actualY = 32.0 * index / map.lastIndex
            val mapped = map[index].toDouble()
            val baseline = DynamicRangeMath.classicV3RecoveredLuminance(actualY, 4.0)
            val output = response.sampleLinearLight(mapped)
            assertTrue("no-op baseline map at y=$actualY", abs(mapped - baseline) > 0.02)
            assertTrue("mapped input must stay at or below y", mapped <= actualY)
            assertTrue("film response must rise at y=$actualY", output > previousResponse)
            previousResponse = output
            if (firstDistanceToWhite.isNaN()) firstDistanceToWhite = ceiling - output
            lastDistanceToWhite = ceiling - output
        }
        assertTrue("bright response should progress toward the reachable white point", lastDistanceToWhite < firstDistanceToWhite)
        assertTrue("neutral white point is 98% of the baked reachable maximum", ceiling < response.sampleLinearLight(32.0))
        val lowWhite = requireNotNull(response.compensatedPlacement(4.0, count = 4097, dynamicRangeHighlights = -3))
        val highWhite = requireNotNull(response.compensatedPlacement(4.0, count = 4097, dynamicRangeHighlights = 3))
        assertTrue(response.sampleLinearLight(lowWhite.last().toDouble()) < response.sampleLinearLight(map.last().toDouble()))
        assertTrue(response.sampleLinearLight(map.last().toDouble()) < response.sampleLinearLight(highWhite.last().toDouble()))
    }

    @Test fun responsePlacementHighlightsStayStrictAndOnlyHardClipBeforeShoulderFallsBack() {
        fun encode(linear: Double) = if (linear <= 0.0031308) 12.92 * linear else 1.055 * linear.pow(1.0 / 2.4) - 0.055
        val maximum = if (0.918 <= 0.04045) 0.918 / 12.92 else ((0.918 + 0.055) / 1.055).pow(2.4)
        val soft = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(4097) { index -> encode(maximum * (1.0 - kotlin.math.exp(-(32.0 * index / 4096.0) / 10.0))) },
            maximum = 32.0,
        )
        for (gain in listOf(2.0, 2.5, 4.0)) {
            val map = requireNotNull(soft.compensatedPlacement(gain, count = 4097))
            for (index in 1 until map.size) assertTrue("gain=$gain map must strictly rise at $index", map[index] > map[index - 1])
        }
        // The response has already hard-clipped before S, leaving no reachable shoulder range.
        val hardClip = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(4097) { index -> encode(minOf(1.0, (32.0 * index / 4096.0) / 0.1)) }, maximum = 32.0,
        )
        val result = hardClip.compensatedPlacementResult(4.0)
        assertEquals("response_flat_or_clipped_at_shoulder", result.fallbackReason)
        assertEquals(null, result.map)
        val identity = requireNotNull(soft.compensatedPlacement(1.0, count = 4097))
        for (index in identity.indices) assertEquals(32.0 * index / identity.lastIndex, identity[index].toDouble(), 1e-5)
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
        assertEquals("flat response cannot be inverted; caller must use baseline V3", null, flat.compensatedPlacement(gain))
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(2049) { i -> (32.0 * i / 2048.0).pow(1.2) }, maximum = 32.0,
        )
        val mapped = requireNotNull(response.compensatedPlacement(gain))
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

    @Test fun softFilmResponsesProduceBoundedMonotonePlacementAcrossGains() {
        fun encode(linear: Double) = if (linear <= 0.0031308) 12.92 * linear else 1.055 * linear.pow(1.0 / 2.4) - 0.055
        val maximum = if (0.918 <= 0.04045) 0.918 / 12.92 else ((0.918 + 0.055) / 1.055).pow(2.4)
        val responseFunctions = listOf<(Double) -> Double>(
            { x -> maximum * (1.0 - kotlin.math.exp(-x / 10.0)) },
            { x -> maximum * (x / (x + 4.0)).pow(1.15) },
        )
        for (responseFunction in responseFunctions) {
            val response = DynamicRangeMath.NeutralCompositeResponseLut(
                DoubleArray(4097) { index -> encode(responseFunction(32.0 * index / 4096.0)) }, maximum = 32.0,
            )
            for (gain in listOf(2.0, 2.5, 4.0)) {
                val map = requireNotNull(response.compensatedPlacement(gain, count = 4097))
                var previous = -1f
                var differsFromBaseline = false
                for (index in map.indices) {
                    val y = 32.0 * index / map.lastIndex
                    assertTrue("non-monotone at $y", map[index] >= previous)
                    assertTrue("mapped value exceeds y", map[index] <= y + 1e-5)
                    if (abs(map[index] - DynamicRangeMath.classicV3RecoveredLuminance(y, gain)) > 0.02) {
                        differsFromBaseline = true
                    }
                    previous = map[index]
                }
                assertTrue("response map must not collapse to baseline V3", differsFromBaseline)
            }
        }
    }

    @Test fun responseThresholdInputsInterpolateAgainstTheResponseMaximum() {
        fun encode(linear: Double) = if (linear <= 0.0031308) 12.92 * linear else 1.055 * linear.pow(1.0 / 2.4) - 0.055
        val response = DynamicRangeMath.NeutralCompositeResponseLut(
            DoubleArray(33) { index -> encode(index / 32.0) }, maximum = 1.0,
        )
        assertTrue(response.usable)
        for (fraction in listOf(0.55, 0.80, 0.90, 0.98)) {
            assertEquals(fraction, response.sampleLinearLight(response.inputAtMaximumFraction(fraction)), 1e-12)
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
        val map = requireNotNull(response.compensatedPlacement(4.0))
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

        val v3Metadata = metadata.copy(dynamicRange = dr.copy(processingMode = 4))
        val restoredV3 = requireNotNull(com.unspektrawesome.capture.CaptureMetadata.fromJson(v3Metadata.toJson()).dynamicRange)
        assertEquals("V3 capture mode must survive metadata restoration", 4, restoredV3.processingMode)
        val v4Metadata = metadata.copy(dynamicRange = dr.copy(processingMode = 6))
        val restoredV4 = requireNotNull(com.unspektrawesome.capture.CaptureMetadata.fromJson(v4Metadata.toJson()).dynamicRange)
        assertEquals("V4 capture mode must survive metadata restoration", 6, restoredV4.processingMode)
        assertEquals(4, com.unspektrawesome.capture.DynamicRangeCaptureMetadata.fromJson(
            JSONObject().put("processingMode", 99),
        ).processingMode)
        assertEquals(0, com.unspektrawesome.capture.DynamicRangeCaptureMetadata.fromJson(
            JSONObject().put("processingMode", -1),
        ).processingMode)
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
            v3PlacementFallbackReason = "local_response_flat",
            v3PlacementAnchors = listOf("y=1 f(y)=0.6 R(f(y))_linear=0.4", "y=2 f(y)=1.1 R(f(y))_linear=0.6"),
        )
        val restored = com.unspektrawesome.capture.DynamicRangeCaptureMetadata.fromJson(selectedAndEffective.toJson())
        assertTrue(restored.selectedDrPercent == 800)
        assertTrue(restored.selectedDrEnabled == true)
        assertTrue(restored.effectiveCaptureDrPercent == 100)
        assertEquals("PREVIEW_FRAME_CAPTURE_NO_STILL_PROTECTION", restored.bypassReason)
        assertEquals("local_response_flat", restored.v3PlacementFallbackReason)
        assertEquals(selectedAndEffective.v3PlacementAnchors, restored.v3PlacementAnchors)

        val legacy = com.unspektrawesome.capture.DynamicRangeCaptureMetadata.fromJson(
            JSONObject().put("requestedDrPercent", 100).put("captureProtectionAvailable", false),
        )
        assertEquals(0, legacy.diagnosticsVersion)
        assertEquals(null, legacy.selectedDrPercent)
        assertEquals(null, legacy.effectiveCaptureDrPercent)
        assertEquals(null, legacy.drControls)
        assertEquals(null, legacy.requestedExposureCompensation)
    }

    @Test fun fujiDrToneParamsRoundTripAndExtendJniFrameLayout() {
        val defaults = SpektraFilmParams.fromJson(JSONObject())
        assertEquals(1f, defaults.drRecoveryGain, 0f)
        assertEquals(0f, defaults.drHighlightRolloff, 0f)
        val configured = SpektraFilmParams(
            dynamicRangeProcessingMode = DynamicRangeMath.ProcessingMode.CLASSIC_DR_V4_FUJI_TONE.shaderValue,
            drRecoveryGain = 4f,
            drHighlightRolloff = 0.65f,
            drHighlightWhite = 0.918f,
        )
        val restored = SpektraFilmParams.fromJson(configured.toJsonObject())
        assertEquals(configured.dynamicRangeProcessingMode, restored.dynamicRangeProcessingMode)
        assertEquals(4f, restored.drRecoveryGain, 0f)
        assertEquals(0.65f, restored.drHighlightRolloff, 0f)
        assertEquals(0.918f, restored.drHighlightWhite, 1e-6f)
        val buffer = restored.toByteBuffer()
        assertEquals(764, buffer.capacity())
        assertEquals(4f, buffer.getFloat(752), 0f)
        assertEquals(0.65f, buffer.getFloat(756), 0f)
        assertEquals(0.918f, buffer.getFloat(760), 1e-6f)
        assertEquals(2, SpektraFilmParams.fromJson(JSONObject().put("dynamicRangeProcessingMode", 99)).dynamicRangeProcessingMode)
        val clamped = SpektraFilmParams.fromJson(JSONObject()
            .put("drRecoveryGain", 99).put("drHighlightRolloff", -1).put("drHighlightWhite", 2))
        assertEquals(16f, clamped.drRecoveryGain, 0f)
        assertEquals(0f, clamped.drHighlightRolloff, 0f)
        assertEquals(1f, clamped.drHighlightWhite, 0f)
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
