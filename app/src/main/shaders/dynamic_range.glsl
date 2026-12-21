#ifndef UNSPEKTRAWESOME_DYNAMIC_RANGE_GLSL
#define UNSPEKTRAWESOME_DYNAMIC_RANGE_GLSL

// Dynamic-range processing for positive scene-linear working RGB. The shader
// receives the measured recovery gain for this particular RAW frame.
const int DR_MODE_OFF = 0;
const int DR_MODE_FILM_NATIVE = 1;
const int DR_MODE_CLASSIC_V3 = 4;
const float DR_CLASSIC_V3_SHOULDER_START = 0.15;
const float DR_CLASSIC_V3_SHOULDER_STRENGTH = 0.90;
const float DR_CLASSIC_V3_TRANSITION_STOPS = 0.50;
const int DR_CLASSIC_V3_PREVIEW = 5;
const int DR_CLASSIC_V3_RESPONSE_SAMPLES = 2048;
const float DR_CLASSIC_V3_RESPONSE_MAX = 32.0;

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
    float baseline = drClassicV3Baseline(y, gain);
    if (responseMapAvailable <= 0.5 || y <= DR_CLASSIC_V3_SHOULDER_START) return baseline;
    if (y > DR_CLASSIC_V3_RESPONSE_MAX) {
        int last = DR_CLASSIC_V3_RESPONSE_SAMPLES - 1;
        float mappedLast = rawColor.drResponseSamples[last >> 2][last & 3];
        float baselineLast = drClassicV3Baseline(DR_CLASSIC_V3_RESPONSE_MAX, gain);
        return clamp(mappedLast + baseline - baselineLast, baseline, y);
    }
    float position = clamp(y / DR_CLASSIC_V3_RESPONSE_MAX * float(DR_CLASSIC_V3_RESPONSE_SAMPLES - 1),
                           0.0, float(DR_CLASSIC_V3_RESPONSE_SAMPLES - 1));
    int index = min(int(floor(position)), DR_CLASSIC_V3_RESPONSE_SAMPLES - 2);
    float first = rawColor.drResponseSamples[index >> 2][index & 3];
    float second = rawColor.drResponseSamples[(index + 1) >> 2][(index + 1) & 3];
    return clamp(mix(first, second, fract(position)), baseline, y);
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
    // IDs 2 and 3 were persisted V1/V2 selections; treat them as V3 for old captures.
    if (mode == DR_MODE_CLASSIC_V3 || mode == 2 || mode == 3)
        return drClassicV3RecoveredRGB(recoveredRGB, recoveryGain, coefficient, luminanceCoefficients);
    return protectedRGB;
}

#endif
