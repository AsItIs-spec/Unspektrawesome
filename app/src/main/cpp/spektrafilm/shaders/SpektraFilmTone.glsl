#ifndef SPEKTRA_FILM_TONE_GLSL
#define SPEKTRA_FILM_TONE_GLSL
#include "SpektraFourStageLutConfig.h"

// Fuji-inspired Highlight Tone and Shadow Tone. Runs inside finalizeOutputRgb on
// output-linear RGB, before Color Density (Color Chrome), in every path that
// finalizes: the baked preview LUT, direct print-scan output and the deferred
// scanner-post finalize. The curve is driven by the sRGB-encoded luminance and
// linear RGB is scaled by the new/old linear luminance ratio, so hue and
// saturation hold while 0, 0.5 and 1 never move.
float filmToneSrgbDecode(float value) {
  return value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4);
}

float filmToneEncodedLuminance(vec3 rgb) {
  return signedSrgbEncode(0.2126 * rgb.r + 0.7152 * rgb.g + 0.0722 * rgb.b);
}

vec3 applyFilmTone(vec3 rgb) {
  const float highlight = f(uint(SPEKTRA_FILM_TONE_HIGHLIGHT_OFFSET));
  const float shadow = f(uint(SPEKTRA_FILM_TONE_SHADOW_OFFSET));
  if (highlight == 0.0 && shadow == 0.0) return rgb; // Exact bypass for existing looks.
  const float luminance = 0.2126 * rgb.r + 0.7152 * rgb.g + 0.0722 * rgb.b;
  // The curve lives on the clamped 0..1 encoded domain where 0 and 1 never move,
  // so luminance outside that domain stays untouched (HDR superwhites keep their
  // headroom instead of being pulled back to white).
  if (luminance <= 0.0 || luminance >= 1.0) return rgb;
  const float encoded = clamp(signedSrgbEncode(luminance), 0.0, 1.0);
  if (encoded <= 0.0 || encoded >= 1.0) return rgb;
  float adjusted = encoded;
  if (encoded < 0.5) {
    adjusted -= 0.15 * shadow * encoded * (1.0 - 2.0 * encoded) * (1.0 - 2.0 * encoded);
  } else {
    const float t = 1.0 - encoded;
    adjusted += 0.15 * highlight * t * (1.0 - 2.0 * t) * (1.0 - 2.0 * t);
  }
  // Scale linear RGB by the new/old linear luminance ratio: the adjusted encoded
  // luminance decodes back to linear, so the encoded result lands exactly on the
  // curve while channel ratios (hue and saturation) are preserved.
  const float adjustedLuminance = filmToneSrgbDecode(adjusted);
  if (adjustedLuminance <= 0.0) return rgb;
  return rgb * (adjustedLuminance / luminance);
}

// Fuji-inspired Sharpness: luminance-only unsharp masking that reuses the existing
// scanner unsharp blur. Scaling RGB by the sharpened/old luminance ratio keeps hue
// and saturation while the legacy min(source, 0) floor stays in force.
vec3 applyFilmSharpness(vec3 source, vec3 blurred, float amount) {
  const float sourceLuma = 0.2126 * source.r + 0.7152 * source.g + 0.0722 * source.b;
  const float blurredLuma = 0.2126 * blurred.r + 0.7152 * blurred.g + 0.0722 * blurred.b;
  if (sourceLuma <= 1.0e-6) return source;
  const float sharpenedLuma = sourceLuma + amount * (sourceLuma - blurredLuma);
  return max(source * (sharpenedLuma / sourceLuma), min(source, vec3(0.0)));
}

// Fuji-inspired Clarity: large-radius, edge-aware local contrast on the sRGB-encoded
// luminance. The 4*L*(1-L) profile fades the effect out at black and white and the
// RGB ratio keeps hue and saturation. Saved JPEG and redevelopment only.
vec3 applyFilmClarity(vec3 rgb, float blurredLuma, float clarity) {
  if (clarity == 0.0) return rgb; // Exact bypass.
  const float linearLuminance = 0.2126 * rgb.r + 0.7152 * rgb.g + 0.0722 * rgb.b;
  // The profile lives on the clamped 0..1 encoded domain where 0 and 1 never
  // move, so luminance outside it stays untouched (HDR superwhites included).
  if (linearLuminance <= 0.0 || linearLuminance >= 1.0) return rgb;
  const float luminance = clamp(signedSrgbEncode(linearLuminance), 0.0, 1.0);
  const float detail = luminance - clamp(blurredLuma, 0.0, 1.0);
  const float adjusted = luminance + 0.06 * clarity * detail * 4.0 * luminance * (1.0 - luminance);
  if (adjusted <= 0.0) return rgb;
  // Decode the adjusted encoded luminance back to linear so the encoded result
  // lands exactly on the profile while channel ratios (hue and saturation) hold.
  const float adjustedLuminance = filmToneSrgbDecode(adjusted);
  if (adjustedLuminance <= 0.0) return rgb;
  return rgb * (adjustedLuminance / linearLuminance);
}
#endif
