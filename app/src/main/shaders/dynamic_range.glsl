#ifndef UNSPEKTRAWESOME_DYNAMIC_RANGE_GLSL
#define UNSPEKTRAWESOME_DYNAMIC_RANGE_GLSL

// Dynamic-range processing for positive scene-linear working RGB. The shader
// receives the measured recovery gain for this particular RAW frame.
const int DR_MODE_OFF = 0;
const int DR_MODE_FILM_NATIVE = 1;
const int DR_MODE_CLASSIC = 2;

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

vec3 drProcessProtectedRGB(vec3 protectedRGB, float recoveryGain, float knee,
                           float coefficient, vec3 luminanceCoefficients, int mode) {
    // This identity branch intentionally preserves the existing DR100 path.
    if (mode == DR_MODE_OFF || recoveryGain <= 1.0) return protectedRGB;
    vec3 recoveredRGB = protectedRGB * recoveryGain;
    if (mode == DR_MODE_FILM_NATIVE) return recoveredRGB;
    if (mode == DR_MODE_CLASSIC)
        return drCompressRecoveredRGB(recoveredRGB, knee, coefficient, luminanceCoefficients);
    return protectedRGB;
}

#endif
