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
const int DR_CLASSIC_V3_PREVIEW = 5;
const int DR_CLASSIC_V4_FUJI_TONE = 6;
const int DR_CLASSIC_V3_RESPONSE_SAMPLES = 2048;
const float DR_CLASSIC_V3_RESPONSE_MAX = 32.0;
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

float drClassicV3Baseline(float y, float gain) {
    if (gain <= 1.0 || y <= DR_CLASSIC_V3_SHOULDER_START) return y;
    if (y >= gain * DR_CLASSIC_V3_SHOULDER_STRENGTH) return y / gain;
    float D = log2(gain);
    float L = D + log2(DR_CLASSIC_V3_SHOULDER_STRENGTH / DR_CLASSIC_V3_SHOULDER_START);
    float q = (L - D - DR_CLASSIC_V3_TRANSITION_STOPS) / (L - DR_CLASSIC_V3_TRANSITION_STOPS);
    float a = 1.0 - q;
    float s = log2(y / DR_CLASSIC_V3_SHOULDER_START);
    float h;
    if (s < DR_CLASSIC_V3_TRANSITION_STOPS) {
        float t = s / DR_CLASSIC_V3_TRANSITION_STOPS;
        float I = t * t * t * t * (t * t - 3.0 * t + 2.5);
        h = s - a * DR_CLASSIC_V3_TRANSITION_STOPS * I;
    } else if (s <= L - DR_CLASSIC_V3_TRANSITION_STOPS) {
        h = q * s + a * DR_CLASSIC_V3_TRANSITION_STOPS / 2.0;
    } else {
        float t = (L - s) / DR_CLASSIC_V3_TRANSITION_STOPS;
        float I = t * t * t * t * (t * t - 3.0 * t + 2.5);
        h = s - D + a * DR_CLASSIC_V3_TRANSITION_STOPS * I;
    }
    return DR_CLASSIC_V3_SHOULDER_START * exp2(h);
}

float drClassicV3Placement(float y, float gain, float responseMapAvailable) {
    // The generic V3 curve is only a fallback. A valid film/print response map already
    // contains the complete placement curve; flooring it to the generic baseline would
    // undo its highlight compression for some film/print responses.
    if (responseMapAvailable <= 0.5) return drClassicV3Baseline(y, gain);
    if (y > DR_CLASSIC_V3_RESPONSE_MAX) {
        int last = DR_CLASSIC_V3_RESPONSE_SAMPLES - 1;
        float mappedLast = rawColor.drResponseSamples[last >> 2][last & 3];
        // The response map is constant above the recovery gain, so extend its endpoint.
        return clamp(mappedLast, 0.0, y);
    }
    float position = clamp(y / DR_CLASSIC_V3_RESPONSE_MAX * float(DR_CLASSIC_V3_RESPONSE_SAMPLES - 1),
                           0.0, float(DR_CLASSIC_V3_RESPONSE_SAMPLES - 1));
    int index = min(int(floor(position)), DR_CLASSIC_V3_RESPONSE_SAMPLES - 2);
    float first = rawColor.drResponseSamples[index >> 2][index & 3];
    float second = rawColor.drResponseSamples[(index + 1) >> 2][(index + 1) & 3];
    float fraction = position - float(index);
    return clamp(mix(first, second, fraction), 0.0, y);
}

vec3 drClassicV3RecoveredRGB(vec3 recoveredRGB, float gain, float responseMapAvailable,
                             vec3 luminanceCoefficients) {
    float y = dot(recoveredRGB, luminanceCoefficients);
    if (isnan(y) || isinf(y) || y <= 1e-7) return recoveredRGB;
    float mappedY = drClassicV3Placement(y, gain, responseMapAvailable);
    return recoveredRGB * (mappedY / y);
}

vec3 drProcessProtectedRGB(vec3 protectedRGB, float recoveryGain, float knee,
                           float coefficient, vec3 luminanceCoefficients, int mode) {
    // This identity branch intentionally preserves the existing DR100 path.
    if (mode == DR_MODE_OFF || recoveryGain <= 1.0) return protectedRGB;
    // Viewfinder pixels are already at normal scene exposure; apply the selected V3 mapping
    // without pretending the preview sensor image is a protected still.
    if (mode == DR_CLASSIC_V3_PREVIEW)
        return drClassicV3RecoveredRGB(protectedRGB, recoveryGain, coefficient, luminanceCoefficients);
    // Recover exactly once. All capture DR curves operate on this already-recovered RGB.
    vec3 recoveredRGB = protectedRGB * recoveryGain;
    if (mode == DR_MODE_FILM_NATIVE) return recoveredRGB;
    if (mode == DR_MODE_CLASSIC)
        return drCompressRecoveredRGB(recoveredRGB, knee, coefficient, luminanceCoefficients);
    if (mode == DR_MODE_CLASSIC_V2)
        return drClassicV2RecoveredRGB(recoveredRGB, knee, coefficient, luminanceCoefficients);
    if (mode == DR_MODE_CLASSIC_V3 || mode == DR_CLASSIC_V4_FUJI_TONE)
        return drClassicV3RecoveredRGB(recoveredRGB, recoveryGain, coefficient, luminanceCoefficients);
    return protectedRGB;
}

#endif
