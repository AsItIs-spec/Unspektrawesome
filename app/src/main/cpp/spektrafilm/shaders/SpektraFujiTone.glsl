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
    const float shadowCoefficient = S < 0.0 ? 0.45 : 0.15;
    adjustedV = v - shadowCoefficient * S * v * pow(1.0 - 2.0 * v, 2.0);
  } else {
    const float t = 1.0 - v;
    const float highlightCoefficient = H < 0.0 ? 0.45 : 0.15;
    adjustedV = v + highlightCoefficient * H * t * pow(1.0 - 2.0 * t, 2.0);
  }
  const float newY = fujiSrgbDecode(adjustedV);
  return rgb * (newY / oldY);
}

// Film-white-bounded DR shoulder in encoded Rec.709. Its value and slope are
// continuous at both the toe join and the measured film-white join; above W it
// keeps a 0.4 terminal slope rather than inventing a flat HDR-like plateau.
float fujiDrShoulder(float value, float white) {
  const float t = 0.4;
  const float s = 0.4;
  white = clamp(white, 0.0, 1.0);
  if (!(white > t + 1.0e-4) || value < t) return value;
  if (value <= white) {
    float L = white - t;
    float u = clamp((value - t) / L, 0.0, 1.0);
    float h = (s - 1.0) * u * u * u + (1.0 - s) * u * u + u;
    return t + L * h;
  }
  return white + s * (value - white);
}

vec3 applyDrHighlightRolloffEncoded(vec3 encodedRgb) {
  float gain = f(SPEKTRA_DR_RECOVERY_GAIN_OFFSET);
  float rolloff = clamp(f(SPEKTRA_DR_HIGHLIGHT_ROLLOFF_OFFSET), 0.0, 1.0);
  float white = clamp(f(SPEKTRA_DR_HIGHLIGHT_WHITE_OFFSET), 0.01, 1.0);
  if (!(gain > 1.0) || !(rolloff > 0.0) || isnan(gain) || isinf(gain) ||
      isnan(rolloff) || isinf(rolloff)) return encodedRgb;

  vec3 encoded = clamp(encodedRgb, vec3(0.0), vec3(1.0));
  const vec3 luma = vec3(0.2126, 0.7152, 0.0722);
  float v = dot(encoded, luma);
  if (!(v > 1.0e-8) || isnan(v) || isinf(v)) return encodedRgb;
  float mapped = fujiDrShoulder(v, white);
  vec3 luminancePreserving = encoded * (mapped / v);
  vec3 perChannel = vec3(
    fujiDrShoulder(encoded.r, white),
    fujiDrShoulder(encoded.g, white),
    fujiDrShoulder(encoded.b, white));
  return mix(luminancePreserving, perChannel, rolloff);
}

#endif
