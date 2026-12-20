#ifndef UNSPEKTRAWESOME_DYNAMIC_RANGE_GLSL
#define UNSPEKTRAWESOME_DYNAMIC_RANGE_GLSL

// Dynamic-range processing for positive scene-linear working RGB. The shader
// receives the measured recovery gain for this particular RAW frame.
const int DR_MODE_OFF = 0;
const int DR_MODE_FILM_NATIVE = 1;
const int DR_MODE_CLASSIC = 2;
const int DR_MODE_CLASSIC_V2 = 3;
const int DR_MODE_CLASSIC_V3 = 4;
const float DR_CLASSIC_V3_SHOULDER_START = 0.15;
const float DR_CLASSIC_V3_SHOULDER_STRENGTH = 0.90;
const float DR_CLASSIC_V3_TRANSITION_STOPS = 0.50;
const float DR_CLASSIC_V2_TRANSITION_STOPS = 0.5;

float drComputeCoefficient(float gain, float knee, float white) {
    if (gain <= 1.0) return 0.0;
    float lowerRange = max(white - knee, 1e-6);
    float upperRange = max(gain * white - knee, 1e-6);
    return (1.0 / lowerRange) - (1.0 / upperRange);
}

float drShoulder(float recoveredY, float knee, float coefficient) {
    if (recoveredY <= knee || coefficient <= 0.0) return recoveredY;
    float delta = recoveredY - knee;
    return knee + delta / (1.0 + coefficient * delta);
}

vec3 drCompressRecoveredRGB(vec3 recoveredRGB, float knee, float coefficient,
                            vec3 luminanceCoefficients) {
    float Y = dot(recoveredRGB, luminanceCoefficients);
    if (Y <= knee || Y <= 1e-7 || coefficient <= 0.0) return recoveredRGB;
    float mappedY = drShoulder(Y, knee, coefficient);
    return recoveredRGB * (mappedY / Y);
}

vec3 drClassicV2RecoveredRGB(vec3 recoveredRGB, float knee, float q,
                             vec3 luminanceCoefficients) {
    float recoveredY = dot(recoveredRGB, luminanceCoefficients);
    // Do not take logarithms of zero/negative/invalid luminance; keep the source unchanged.
    if (isnan(recoveredY) || isinf(recoveredY) || recoveredY <= knee ||
        recoveredY <= 1e-7 || isnan(q) || isinf(q) || q <= 0.0) {
        return recoveredRGB;
    }
    float s = log2(recoveredY / knee);
    float h;
    if (s < DR_CLASSIC_V2_TRANSITION_STOPS) {
        h = s - (1.0 - q) * s * s / (2.0 * DR_CLASSIC_V2_TRANSITION_STOPS);
    } else {
        h = q * s + (1.0 - q) * DR_CLASSIC_V2_TRANSITION_STOPS / 2.0;
    }
    float mappedY = knee * exp2(h);
    if (isnan(mappedY) || isinf(mappedY) || mappedY <= 0.0) return recoveredRGB;
    // Uniform RGB scaling retains chromaticity, including the sign of individual channels.
    return recoveredRGB * (mappedY / recoveredY);
}

float drClassicV3RecoveredLuminance(float recoveredY, float gain) {
    if (gain <= 1.0 || recoveredY <= 0.0 || recoveredY / gain <= DR_CLASSIC_V3_SHOULDER_START)
        return recoveredY;
    float s = log2((recoveredY / gain) / DR_CLASSIC_V3_SHOULDER_START);
    float reduction = s < DR_CLASSIC_V3_TRANSITION_STOPS
        ? DR_CLASSIC_V3_SHOULDER_STRENGTH * s * s / (2.0 * DR_CLASSIC_V3_TRANSITION_STOPS)
        : DR_CLASSIC_V3_SHOULDER_STRENGTH * (s - DR_CLASSIC_V3_TRANSITION_STOPS / 2.0);
    float availableStops = log2(gain) * DR_CLASSIC_V3_SHOULDER_STRENGTH;
    reduction = availableStops * (1.0 - exp(-reduction / availableStops));
    return clamp(recoveredY * exp2(-reduction), recoveredY / gain, recoveredY);
}

vec3 drClassicV3RecoveredRGB(vec3 recoveredRGB, float gain, vec3 luminanceCoefficients) {
    float y = dot(recoveredRGB, luminanceCoefficients);
    if (isnan(y) || isinf(y) || y <= 1e-7) return recoveredRGB;
    float mappedY = drClassicV3RecoveredLuminance(y, gain);
    return recoveredRGB * (mappedY / y);
}

vec3 drProcessProtectedRGB(vec3 protectedRGB, float recoveryGain, float knee,
                           float coefficient, vec3 luminanceCoefficients, int mode) {
    // This identity branch intentionally preserves the existing DR100 path.
    if (mode == DR_MODE_OFF || recoveryGain <= 1.0) return protectedRGB;
    // Recover exactly once. Both Classic curves operate on this already-recovered RGB.
    vec3 recoveredRGB = protectedRGB * recoveryGain;
    if (mode == DR_MODE_FILM_NATIVE) return recoveredRGB;
    if (mode == DR_MODE_CLASSIC)
        return drCompressRecoveredRGB(recoveredRGB, knee, coefficient, luminanceCoefficients);
    if (mode == DR_MODE_CLASSIC_V2)
        return drClassicV2RecoveredRGB(recoveredRGB, knee, coefficient, luminanceCoefficients);
    if (mode == DR_MODE_CLASSIC_V3)
        return drClassicV3RecoveredRGB(recoveredRGB, recoveryGain, luminanceCoefficients);
    return protectedRGB;
}

#endif
