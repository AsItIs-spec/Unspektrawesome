package com.unspektrawesome.spektra

import com.unspektrawesome.vulkan.params.RawWhiteBalanceShift
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RawWhiteBalanceShiftTest {
    @Test fun all361MultipliersArePositiveFiniteAndPreserveNeutralLuminance() {
        for (red in -9..9) for (blue in -9..9) {
            val m = RawWhiteBalanceShift.normalizedMultipliers(red, blue)
            assertEquals(4, m.size)
            assertTrue(m.take(3).all { it.isFinite() && it > 0f })
            val neutralLuminance = 0.2126f * m[0] + 0.7152f * m[1] + 0.0722f * m[2]
            assertEquals("R=$red B=$blue", 1f, neutralLuminance, 2e-7f)
            assertEquals(if (red == 0 && blue == 0) 0f else 1f, m[3], 0f)
        }
    }

    @Test fun identityAxisDirectionsAndRequestedNormalizedExample() {
        assertTrue(RawWhiteBalanceShift.normalizedMultipliers(0, 0).contentEquals(floatArrayOf(1f, 1f, 1f, 0f)))
        val redPlus = RawWhiteBalanceShift.normalizedMultipliers(9, 0)
        val redMinus = RawWhiteBalanceShift.normalizedMultipliers(-9, 0)
        val bluePlus = RawWhiteBalanceShift.normalizedMultipliers(0, 9)
        val blueMinus = RawWhiteBalanceShift.normalizedMultipliers(0, -9)
        assertTrue(redPlus[0] > redMinus[0])
        assertTrue(bluePlus[2] > blueMinus[2])
        val example = RawWhiteBalanceShift.normalizedMultipliers(2, -4)
        assertEquals(1.0522f, example[0], 0.001f)
        assertEquals(0.9955f, example[1], 0.001f)
        assertEquals(0.8910f, example[2], 0.001f)
    }

    @Test fun rgbMultiplicationPreservesNegativeValuesAndHdrHeadroom() {
        val m = RawWhiteBalanceShift.normalizedMultipliers(2, -4)
        val input = floatArrayOf(-0.25f, 1.4f, 3.0f)
        val result = FloatArray(3) { input[it] * m[it] }
        assertTrue(result.all { it.isFinite() })
        assertTrue(result[0] < 0f)
        assertTrue(result[1] > 1f && result[2] > 1f)
    }

    @Test fun protectionParametersPackSixBandsAndSkipShaderWorkWhenUnused() {
        assertTrue(RawWhiteBalanceShift.protectionParameters(List(6) { 0f })
            .contentEquals(FloatArray(8)))
        val packed = RawWhiteBalanceShift.protectionParameters(listOf(0f, 0.25f, 0.5f, 0.75f, 1f, 0.3f))
        assertEquals(listOf(0f, 0.25f, 0.5f, 0.75f, 1f, 0.3f, 1f, 0f), packed.toList())
        assertTrue(RawWhiteBalanceShift.protectionParameters(listOf(-1f, 2f, Float.NaN, 0f, 0f, 0f))
            .contentEquals(floatArrayOf(0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f)))
    }

    @Test fun rawColorBlockAppendsTwoAlignedVec4sWithoutMovingExistingFields() {
        val raw = com.unspektrawesome.vulkan.params.RawColorShaderParameters
        val shiftOffset = raw.WB_SHIFT_MULTIPLIERS_OFFSET
        assertEquals(8_352, shiftOffset)
        assertEquals(8_368, raw.PRE_PROTECTION_SIZE_BYTES)
        assertEquals(8_368, raw.WB_SHIFT_PROTECTION_OFFSET)
        assertEquals(8_384, raw.WB_SHIFT_PROTECTION_SECOND_OFFSET)
        assertEquals(8_400, raw.SIZE_BYTES)
        assertEquals(0, shiftOffset % raw.STD140_ALIGNMENT_BYTES)
        assertEquals(0, raw.WB_SHIFT_PROTECTION_OFFSET % raw.STD140_ALIGNMENT_BYTES)
        assertEquals(0, raw.WB_SHIFT_PROTECTION_SECOND_OFFSET % raw.STD140_ALIGNMENT_BYTES)
    }

    @Test fun oldRawColorBlockRetainsShiftAndDefaultsProtectionToOff() {
        val raw = com.unspektrawesome.vulkan.params.RawColorShaderParameters
        val old = java.nio.ByteBuffer.allocateDirect(raw.PRE_PROTECTION_SIZE_BYTES).order(java.nio.ByteOrder.nativeOrder())
        old.putFloat(raw.WB_SHIFT_MULTIPLIERS_OFFSET, 1.1f)
        old.putFloat(raw.WB_SHIFT_MULTIPLIERS_OFFSET + 4, 0.9f)
        old.putFloat(raw.WB_SHIFT_MULTIPLIERS_OFFSET + 8, 1.2f)
        old.putFloat(raw.WB_SHIFT_MULTIPLIERS_OFFSET + 12, 1f)
        val upgraded = raw.upgrade(old)
        assertEquals(1.1f, upgraded.getFloat(raw.WB_SHIFT_MULTIPLIERS_OFFSET), 0f)
        assertEquals(0.9f, upgraded.getFloat(raw.WB_SHIFT_MULTIPLIERS_OFFSET + 4), 0f)
        assertEquals(1.2f, upgraded.getFloat(raw.WB_SHIFT_MULTIPLIERS_OFFSET + 8), 0f)
        for (index in 0 until 8) assertEquals(0f,
            upgraded.getFloat(raw.WB_SHIFT_PROTECTION_OFFSET + index * Float.SIZE_BYTES), 0f)
    }

    @Test fun settingsAndOldRecipeDefaultsRoundTrip() {
        val protection = listOf(0f, 0.15f, 0.4f, 0.65f, 0.9f, 1f)
        val params = SpektraFilmParams(wbShiftRed = -9, wbShiftBlue = 7, wbShiftProtection = protection)
        val restored = SpektraFilmParams.fromJson(params.toJsonObject())
        assertEquals(-9, restored.wbShiftRed)
        assertEquals(7, restored.wbShiftBlue)
        assertEquals(protection, restored.wbShiftProtection)
        val oldRecipe = SpektraFilmParams.fromJson(JSONObject())
        assertEquals(0, oldRecipe.wbShiftRed)
        assertEquals(0, oldRecipe.wbShiftBlue)
        assertEquals(List(6) { 0f }, oldRecipe.wbShiftProtection)
        assertEquals(-9, SpektraFilmParams.fromJson(JSONObject().put("wbShiftRed", -99)).wbShiftRed)
        assertEquals(9, SpektraFilmParams.fromJson(JSONObject().put("wbShiftBlue", 99)).wbShiftBlue)
        val clamped = SpektraFilmParams.fromJson(JSONObject().put("wbShiftProtection",
            org.json.JSONArray(listOf(-1, 0.4, 2, 0.6, 0.2, 0.8))))
        assertEquals(0f, clamped.wbShiftProtection[0], 0f)
        assertEquals(1f, clamped.wbShiftProtection[2], 0f)
    }
}
