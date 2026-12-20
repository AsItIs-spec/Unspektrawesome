package com.unspektrawesome.camera.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureDrProtectionTest {
    @Test fun planUsesExistingDrMathAndClampsAtMinimumShutter() {
        val full = CaptureDrProtection.plan(40_000_000L, 200, 400, 1_000_000L, 80_000_000L)
        assertNotNull(full)
        assertEquals(10_000_000L, full!!.targetTimeNs)
        assertEquals(400.0, full.plannedDrPercent, 1e-9)

        val limited = CaptureDrProtection.plan(4_000_000L, 200, 400, 2_000_000L, 80_000_000L)
        assertNotNull(limited)
        assertEquals(2_000_000L, limited!!.targetTimeNs)
        assertEquals(200.0, limited.plannedDrPercent, 1e-9)
    }

    @Test fun invalidBaselineCannotCreateProtectionPlan() {
        assertNull(CaptureDrProtection.plan(0L, 100, 400, 1_000_000L, 10_000_000L))
        assertNull(CaptureDrProtection.plan(10_000_000L, 100, 100, 1_000_000L, 10_000_000L))
    }

    @Test fun returnedSensorResultPreservesFractionalAchievedRecovery() {
        val plan = CaptureDrProtection.plan(40_000_000L, 200, 400, 1_000_000L, 80_000_000L)!!
        // A camera shutter quantum rounds the requested 10 ms exposure to 12.5 ms.
        val measured = CaptureDrProtection.measure(plan, 12_500_000L, 200)
        assertTrue(measured.validated)
        assertTrue(measured.shutterReduced)
        assertEquals(3.2, measured.recoveryGain, 1e-9)
        assertEquals(320.0, measured.achievedDrPercent, 1e-8)
        assertEquals(1.6780719051, measured.stops, 1e-8)
    }

    @Test fun reducedShutterWithIsoMismatchIsExplicitlyInvalidNotNormalDr100() {
        val plan = CaptureDrProtection.plan(40_000_000L, 200, 400, 1_000_000L, 80_000_000L)!!
        val measured = CaptureDrProtection.measure(plan, 10_000_000L, 400)
        assertFalse(measured.validated)
        assertTrue(measured.shutterReduced)
        assertEquals(100.0, measured.achievedDrPercent, 0.0)
        assertEquals("SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_ISO", measured.failureReason)
    }

    @Test fun reducedShutterWithUnexpectedAeModeIsExplicitlyInvalid() {
        val plan = CaptureDrProtection.plan(40_000_000L, 200, 400, 1_000_000L, 80_000_000L)!!
        val measured = CaptureDrProtection.measure(plan, 10_000_000L, 200, 1, 0)
        assertFalse(measured.validated)
        assertTrue(measured.shutterReduced)
        assertEquals(100.0, measured.achievedDrPercent, 0.0)
        assertEquals("SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_AE_MODE", measured.failureReason)
    }
}
