#ifndef SPEKTRA_COLOR_GLSL
#define SPEKTRA_COLOR_GLSL
#include "SpektraFourStageLutConfig.h"
#include "SpektraColorProtection.glsl"

// Use strict SDR bounds here: the generic gamut compressor tolerates tiny
// floating-point epsilon excursions, but COLOR must not introduce any.
bool colorSdrInGamut(vec3 rgb) {
  return rgbInBounds(rgb, 0.0, 1.0)
    && all(greaterThanEqual(rgb, vec3(0.0)))
    && all(lessThanEqual(rgb, vec3(1.0)));
}

// Independent Fujifilm-inspired COLOR control. OKLab conversion, output
// primaries and bounds are shared with the output gamut-management path.
vec3 applyColor(vec3 rgb) {
  const float setting = clamp(f(uint(SPEKTRA_COLOR_OFFSET)), -4.0, 4.0);
  if (setting == 0.0) return rgb;
  if (any(isnan(rgb)) || any(isinf(rgb)) || min(min(rgb.r, rgb.g), rgb.b) < 0.0) return rgb;

  const uint colorSpace = finalOutputColorSpace();
  const uint dataOffset = params.colorSpaceCount * params.transferLutSize
    + colorSpace * kOutputGamutCompressionStride;
  const vec3 lab = oklabFromOutputRgb(rgb, dataOffset);
  if (any(isnan(lab)) || any(isinf(lab)) || !(lab.x > 1.0e-5)) return rgb;

  const vec2 labChroma = vec2(lab.y, lab.z);
  const float chroma = length(labChroma);
  if (!(chroma > 1.0e-7) || isnan(chroma) || isinf(chroma)) return rgb;

  float multiplier = setting < 0.0
    ? pow(0.60, -setting / 4.0)
    : pow(1.10, setting);
  if (setting > 0.0) {
    const float skinProtection = colorSkinProtection(rgb);
    multiplier = 1.0 + (multiplier - 1.0) * (1.0 - 0.40 * skinProtection);
  }

  const float requestedChroma = chroma * multiplier;
  const vec2 hueUnit = labChroma / chroma;
  const vec3 requestedLab = vec3(lab.x, hueUnit.x * requestedChroma, hueUnit.y * requestedChroma);
  const vec3 requestedRgb = outputRgbFromOklab(requestedLab, dataOffset);
  if (any(isnan(requestedRgb)) || any(isinf(requestedRgb))) return rgb;

  const bool positiveInGamutSdr = setting > 0.0
    && u(kFrameIntOutputRole) == kOutputRoleDisplaySdr
    && colorSdrInGamut(rgb);
  if (!positiveInGamutSdr || colorSdrInGamut(requestedRgb)) return requestedRgb;

  // The original in-gamut chroma is a valid lower endpoint; bound the search
  // to it and the requested chroma at fixed OKLab lightness and hue.
  float safeChroma = chroma;
  float outOfGamutChroma = requestedChroma;
  vec3 safeRgb = rgb;
  for (uint iteration = 0u; iteration < 16u; ++iteration) {
    const float candidateChroma = 0.5 * (safeChroma + outOfGamutChroma);
    const vec3 candidateLab = vec3(lab.x, hueUnit.x * candidateChroma, hueUnit.y * candidateChroma);
    const vec3 candidateRgb = outputRgbFromOklab(candidateLab, dataOffset);
    if (colorSdrInGamut(candidateRgb)) {
      safeChroma = candidateChroma;
      safeRgb = candidateRgb;
    } else {
      outOfGamutChroma = candidateChroma;
    }
  }
  return safeRgb;
}
#endif
