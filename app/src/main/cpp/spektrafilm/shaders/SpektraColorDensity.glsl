#ifndef SPEKTRA_COLOR_DENSITY_GLSL
#define SPEKTRA_COLOR_DENSITY_GLSL
#include "SpektraFourStageLutConfig.h"

// Original density-style grading, not Fujifilm's proprietary Color Chrome.
// Runs once on output-linear RGB at final encoding, including baked LUT output.
// Uniform RGB scaling deepens colors without rotating hue or increasing saturation.
vec3 applyColorDensity(vec3 rgb) {
  const float mode = f(uint(SPEKTRA_COLOR_DENSITY_OFFSET));
  const float blueMode = f(uint(SPEKTRA_BLUE_DENSITY_OFFSET));
  if (mode < 0.5 && blueMode < 0.5) return rgb; // Exact bypass for existing looks.
  const float hi = max(max(rgb.r, rgb.g), rgb.b);
  const float lo = min(min(rgb.r, rgb.g), rgb.b);
  if (hi <= 1.0e-6) return rgb;
  const float span = hi - lo;
  const float saturation = span / max(hi, 1.0e-6);
  const float colorful = smoothstep(0.15, 0.75, saturation);
  // Reduce the effect around orange/warm skin-like hues. This is a hue
  // heuristic, not skin detection; it deliberately also protects warm objects.
  const float greenFraction = (rgb.g - rgb.b) / max(span, 1.0e-6);
  const float warm = (rgb.r >= rgb.g && rgb.g >= rgb.b)
    ? smoothstep(0.10, 0.30, greenFraction) * (1.0 - smoothstep(0.70, 0.95, greenFraction))
    : 0.0;
  const float strength = mode < 0.5 ? 0.0 : (mode < 1.5 ? 0.18 : 0.36);
  // Blue dominance smoothly vanishes at cyan (B=G) and purple (B=R).
  // Normalizing by chroma makes this independent of exposure; colorful
  // suppresses weak chroma close to the gray axis.
  const float blueMask = smoothstep(0.05, 0.55, (rgb.b - rgb.r) / max(span, 1.0e-6))
    * smoothstep(0.05, 0.55, (rgb.b - rgb.g) / max(span, 1.0e-6));
  // Strong FX Blue reaches the density cap for saturated blue skies and water.
  const float blueStrength = blueMode < 0.5 ? 0.0 : (blueMode < 1.5 ? 0.16 : 0.50);
  // One shared gain, capped at 1/1.5: stacking cannot darken below 2/3.
  const float density = min(colorful * (strength * (1.0 - 0.75 * warm)
    + blueStrength * blueMask), 0.50);
  return rgb / (1.0 + density);
}
#endif
