#ifndef SPEKTRA_COLOR_MIXER_GLSL
#define SPEKTRA_COLOR_MIXER_GLSL
#include "SpektraFourStageLutConfig.h"

// Original creative H/S/L mixer. Hue selection is evaluated once from the
// unmodified color, avoiding order-dependent interactions between ranges.
// A reversible gamma working domain gives useful perceptual hue ranges.
vec3 applyColorMixer(vec3 rgb) {
  if (f(uint(SPEKTRA_COLOR_MIXER_ENABLED_OFFSET)) < 0.5) return rgb;
  // Preserve negative out-of-gamut values rather than clipping them for grading.
  if (min(min(rgb.r, rgb.g), rgb.b) < 0.0) return rgb;
  const float r = pow(rgb.r, 1.0 / 2.2);
  const float g = pow(rgb.g, 1.0 / 2.2);
  const float b = pow(rgb.b, 1.0 / 2.2);
  const float hi = max(max(r, g), b);
  const float lo = min(min(r, g), b);
  const float chroma = hi - lo;
  if (hi <= 1.0e-6 || chroma <= 1.0e-6) return rgb;
  const float saturation = chroma / hi;
  float hue;
  if (hi == r) hue = (g - b) / chroma;
  else if (hi == g) hue = (b - r) / chroma + 2.0;
  else hue = (r - g) / chroma + 4.0;
  hue = fract(hue / 6.0 + 1.0);
  float dh = 0.0;
  float ds = 0.0;
  float dl = 0.0;
  for (uint band = 0u; band < 6u; ++band) {
    const float directDistance = abs(hue - float(band) / 6.0);
    const float distance = min(directDistance, 1.0 - directDistance);
    const float weight = 1.0 - smoothstep(0.0, 1.0 / 6.0, distance);
    const uint offset = uint(SPEKTRA_COLOR_MIXER_OFFSET) + band * 3u;
    dh += weight * f(offset);
    ds += weight * f(offset + 1u);
    dl += weight * f(offset + 2u);
  }
  if (dh == 0.0 && ds == 0.0 && dl == 0.0) return rgb;
  // Fade edits near gray to avoid unstable hue selection from tiny chroma noise.
  const float gate = smoothstep(0.02, 0.12, saturation);
  hue = fract(hue + dh * gate / 12.0 + 1.0); // +/-30 degrees.
  const float sat = clamp(saturation * (1.0 + ds * gate), 0.0, 1.0);
  const float value = hi * exp2(dl * gate / 2.2); // +/-1 stop in linear output.
  const float c = value * sat;
  const float x = c * (1.0 - abs(mod(hue * 6.0, 2.0) - 1.0));
  const float m = value - c;
  float rr = 0.0;
  float gg = 0.0;
  float bb = 0.0;
  const int sector = int(floor(hue * 6.0));
  if (sector == 0) { rr = c; gg = x; }
  else if (sector == 1) { rr = x; gg = c; }
  else if (sector == 2) { gg = c; bb = x; }
  else if (sector == 3) { gg = x; bb = c; }
  else if (sector == 4) { rr = x; bb = c; }
  else { rr = c; bb = x; }
  return vec3(pow(max(rr + m, 0.0), 2.2),
              pow(max(gg + m, 0.0), 2.2),
              pow(max(bb + m, 0.0), 2.2));
}
#endif
