#ifndef SPEKTRA_COLOR_PROTECTION_GLSL
#define SPEKTRA_COLOR_PROTECTION_GLSL

// Shared relative-chroma and warm skin-hue guards used by the existing
// density grading and the new COLOR control. Keep these terms unchanged so
// the established density behavior remains identical.
float colorRelativeChromaProtection(float hi, float span) {
  const float relativeChroma = span / max(hi, 1.0e-6);
  return smoothstep(0.15, 0.75, relativeChroma);
}

float colorSkinHueProtection(vec3 rgb, float span) {
  const float greenFraction = (rgb.g - rgb.b) / max(span, 1.0e-6);
  return (rgb.r >= rgb.g && rgb.g >= rgb.b)
    ? smoothstep(0.10, 0.30, greenFraction) * (1.0 - smoothstep(0.70, 0.95, greenFraction))
    : 0.0;
}

float colorSkinProtection(vec3 rgb) {
  const float hi = max(max(rgb.r, rgb.g), rgb.b);
  const float lo = min(min(rgb.r, rgb.g), rgb.b);
  const float span = hi - lo;
  return colorRelativeChromaProtection(hi, span) * colorSkinHueProtection(rgb, span);
}
#endif
