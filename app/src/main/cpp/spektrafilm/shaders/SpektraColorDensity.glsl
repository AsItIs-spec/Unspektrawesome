#ifndef SPEKTRA_COLOR_DENSITY_GLSL
#define SPEKTRA_COLOR_DENSITY_GLSL
#include "SpektraFourStageLutConfig.h"
#include "SpektraColorProtection.glsl"

const vec3 kFxBlueWeakMultiplier = vec3(0.70, 0.78, 0.90);
const vec3 kFxBlueStrongMultiplier = vec3(0.07, 0.15, 0.38);

// Original density-style Color Chrome, not Fujifilm's proprietary effect.
// Runs on output-linear RGB at final encoding, including baked LUT output.
// Color Chrome uniformly scales RGB; FX Blue below is a selective channel multiplier.
vec3 applyColorDensity(vec3 rgb) {
  const float mode = f(uint(SPEKTRA_COLOR_DENSITY_OFFSET));
  const float blueMode = f(uint(SPEKTRA_BLUE_DENSITY_OFFSET));
  if (mode < 0.5 && blueMode < 0.5) return rgb; // Exact bypass for existing looks.
  const float hi = max(max(rgb.r, rgb.g), rgb.b);
  const float lo = min(min(rgb.r, rgb.g), rgb.b);
  if (hi <= 1.0e-6) return rgb;
  const float span = hi - lo;
  const float colorful = colorRelativeChromaProtection(hi, span);
  // Reduce the effect around orange/warm skin-like hues. This is a hue
  // heuristic, not skin detection; it deliberately also protects warm objects.
  const float warm = colorSkinHueProtection(rgb, span);
  const float strength = mode < 0.5 ? 0.0 : (mode < 1.5 ? 0.18 : 0.36);
  // Blue dominance smoothly vanishes at cyan (B=G) and purple (B=R).
  // Strong reaches farther into blue-cyan skies while still excluding those
  // hue boundaries; the normalized mask is independent of exposure.
  const float blueEdge = blueMode < 1.5 ? 0.05 : 0.0;
  const float blueFull = blueMode < 1.5 ? 0.55 : 0.45;
  const float blueMask = smoothstep(blueEdge, blueFull, (rgb.b - rgb.r) / max(span, 1.0e-6))
    * smoothstep(blueEdge, blueFull, (rgb.b - rgb.g) / max(span, 1.0e-6));
  // Color Chrome remains a shared, uniformly applied density with its existing cap.
  const float density = min(colorful * strength * (1.0 - 0.75 * warm), 0.50);
  vec3 result = rgb / (1.0 + density);
  // FX Blue is an independent, selective channel multiplier. Its mask and
  // saturation are both measured from the original input RGB, not result.
  const float sat = clamp(span / max(hi, 1.0e-6), 0.0, 1.0);
  const float saturationMask = blueMode < 1.5
    ? smoothstep(0.15, 0.60, sat)
    : smoothstep(0.08, 0.42, sat);
  const float w = blueMask * saturationMask;
  const vec3 blueMultiplier = blueMode < 1.5
    ? kFxBlueWeakMultiplier : kFxBlueStrongMultiplier;
  if (blueMode >= 0.5) result *= mix(vec3(1.0), blueMultiplier, w);
  return result;
}
#endif
