#ifndef SPEKTRA_FUJI_TONE_GLSL
#define SPEKTRA_FUJI_TONE_GLSL
#include "SpektraFourStageLutConfig.h"

float fujiSrgbEncode(float value) {
  value = clamp(value, 0.0, 1.0);
  return value <= 0.0031308 ? 12.92 * value : 1.055 * pow(value, 1.0 / 2.4) - 0.055;
}

float fujiSrgbDecode(float value) {
  value = clamp(value, 0.0, 1.0);
  return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4);
}

vec3 applyFujiTone(vec3 rgb) {
  const float H = clamp(f(SPEKTRA_HIGHLIGHT_TONE_OFFSET), -2.0, 4.0);
  const float S = clamp(f(SPEKTRA_SHADOW_TONE_OFFSET), -2.0, 4.0);
  if (H == 0.0 && S == 0.0) return rgb;
  const float oldY = max(dot(rgb, vec3(0.2126, 0.7152, 0.0722)), 0.0);
  if (!(oldY > 1.0e-8) || isnan(oldY) || isinf(oldY)) return rgb;
  const float v = fujiSrgbEncode(oldY);
  float adjustedV = v;
  if (v < 0.5) {
    adjustedV = v - 0.15 * S * v * pow(1.0 - 2.0 * v, 2.0);
  } else {
    const float t = 1.0 - v;
    adjustedV = v + 0.15 * H * t * pow(1.0 - 2.0 * t, 2.0);
  }
  const float newY = fujiSrgbDecode(adjustedV);
  return rgb * (newY / oldY);
}
#endif
