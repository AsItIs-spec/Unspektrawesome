package com.unspektrawesome.camera.session;

import com.unspektrawesome.spektra.DynamicRangeMath;

/** Capture-only shutter planning and returned-result validation. No user exposure state is mutated. */
public final class CaptureDrProtection {
    public static final class Plan {
        public final long baselineTimeNs;
        public final int baselineIso;
        public final long requestedTimeNs;
        public final long targetTimeNs;
        public final double plannedDrPercent;

        Plan(long baselineTimeNs, int baselineIso, long requestedTimeNs, long targetTimeNs,
             double plannedDrPercent) {
            this.baselineTimeNs = baselineTimeNs;
            this.baselineIso = baselineIso;
            this.requestedTimeNs = requestedTimeNs;
            this.targetTimeNs = targetTimeNs;
            this.plannedDrPercent = plannedDrPercent;
        }
    }

    public static final class Measurement {
        public final boolean validated;
        public final boolean shutterReduced;
        public final double recoveryGain;
        public final double achievedDrPercent;
        public final double stops;
        public final String failureReason;

        Measurement(boolean validated, boolean shutterReduced, double recoveryGain,
                    double achievedDrPercent, double stops, String failureReason) {
            this.validated = validated;
            this.shutterReduced = shutterReduced;
            this.recoveryGain = recoveryGain;
            this.achievedDrPercent = achievedDrPercent;
            this.stops = stops;
            this.failureReason = failureReason;
        }
    }

    private CaptureDrProtection() { }

    public static Plan plan(long baselineTimeNs, int baselineIso, int requestedPercent,
                     long minimumTimeNs, long maximumTimeNs) {
        if (baselineTimeNs <= 0L || baselineIso <= 0 || requestedPercent <= 100
                || minimumTimeNs <= 0L || maximumTimeNs < minimumTimeNs) return null;
        long target = DynamicRangeMath.INSTANCE.protectedExposureTime(
                baselineTimeNs, requestedPercent, minimumTimeNs, maximumTimeNs);
        double plannedPercent = Math.max(100.0, Math.min(requestedPercent,
                baselineTimeNs * 100.0 / target));
        return new Plan(baselineTimeNs, baselineIso, baselineTimeNs, target, plannedPercent);
    }

    public static Measurement measure(Plan plan, Long actualTimeNs, Integer actualIso) {
        return measure(plan, actualTimeNs, actualIso, null, Integer.MIN_VALUE);
    }

    public static Measurement measure(Plan plan, Long actualTimeNs, Integer actualIso,
                                     Integer actualAeMode, int expectedAeMode) {
        Measurement exposureMeasurement = measureExposure(plan, actualTimeNs, actualIso);
        if (expectedAeMode == Integer.MIN_VALUE) return exposureMeasurement;
        boolean aeModeValidated = actualAeMode != null && actualAeMode == expectedAeMode;
        if (!aeModeValidated) return new Measurement(false, exposureMeasurement.shutterReduced,
                1.0, 100.0, 0.0, exposureMeasurement.shutterReduced
                ? "SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_AE_MODE" : "RECOVERY_VALIDATION_FAILED_AE_MODE");
        return exposureMeasurement;
    }

    private static Measurement measureExposure(Plan plan, Long actualTimeNs, Integer actualIso) {
        if (plan == null) return new Measurement(false, false, 1.0, 100.0, 0.0,
                "PROTECTION_PLAN_UNAVAILABLE");
        boolean reduced = actualTimeNs != null && actualTimeNs > 0L
                && actualTimeNs < plan.baselineTimeNs;
        if (actualTimeNs == null || actualTimeNs <= 0L || actualIso == null || actualIso <= 0) {
            return new Measurement(false, reduced, 1.0, 100.0, 0.0,
                    reduced ? "SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_METADATA" : "RECOVERY_VALIDATION_FAILED_METADATA");
        }
        if (actualIso != plan.baselineIso) {
            return new Measurement(false, reduced, 1.0, 100.0, 0.0,
                    reduced ? "SHUTTER_REDUCED_RECOVERY_VALIDATION_FAILED_ISO" : "RETURNED_ISO_DIFFERS");
        }
        double gain = Math.max(1.0, plan.baselineTimeNs / (double) actualTimeNs);
        return new Measurement(true, reduced, gain, gain * 100.0,
                Math.log(gain) / Math.log(2.0), gain > 1.0001 ? "" : "SHUTTER_REDUCTION_NOT_ACHIEVED");
    }
}
