package com.unspektrawesome.vulkan.params

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RawColorParameterCompatibilityTest {
    @Test fun legacyColorBlocksAreTrimmedToCurrentLayout() {
        val oldSizes = listOf(144, 160, 160 + 2048 * Float.SIZE_BYTES)
        for (size in oldSizes) {
            val old = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
            for (index in 0 until minOf(size, RawColorShaderParameters.SIZE_BYTES)) {
                old.put(index, (index * 7).toByte())
            }
            old.position(0)
            old.limit(size)

            val upgraded = RawColorShaderParameters.upgrade(old)
            assertEquals(RawColorShaderParameters.SIZE_BYTES, upgraded.remaining())
            for (index in 0 until minOf(size, RawColorShaderParameters.SIZE_BYTES)) {
                assertEquals(old.get(index), upgraded.get(index))
            }
        }
    }

    @Test fun legacyDrSettingsAreIgnoredAndNotWrittenBack() {
        val settings = JSONObject()
            .put("dynamicRangePercent", 800)
            .put("dynamicRangeEnabled", true)
            .put("applyDynamicRangeToManualExposure", true)
            .put("dynamicRangeProcessingMode", 4)
        val params = com.unspektrawesome.spektra.SpektraFilmParams.fromJson(settings)
        val saved = params.toJsonObject()
        assertFalse(saved.has("dynamicRangePercent"))
        assertFalse(saved.has("dynamicRangeEnabled"))
        assertFalse(saved.has("applyDynamicRangeToManualExposure"))
        assertFalse(saved.has("dynamicRangeProcessingMode"))
    }

    @Test fun oldCaptureDynamicRangeMetadataIsIgnored() {
        val capture = com.unspektrawesome.capture.CaptureMetadata.fromJson(
            JSONObject()
                .put("timestamp", 12L)
                .put("lens", "legacy")
                .put("dynamicRange", JSONObject().put("requestedDrPercent", 800)),
        )
        assertTrue(capture.toJson().has("timestamp"))
        assertFalse(capture.toJson().has("dynamicRange"))
    }
}
