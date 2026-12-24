// Execute the actual shared GLSL tone math as C++ to test its numeric contract.
#include <algorithm>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <random>
#include "../src/SpektraColorLutKey.h"
#include "../shaders/SpektraFourStageLutConfig.h"
using uint = unsigned int;
float min(float a, float b) { return std::min(a, b); }
float max(float a, float b) { return std::max(a, b); }
struct vec3 {
  float r, g, b;
  vec3() = default;
  explicit vec3(float v) : r(v), g(v), b(v) {}
  vec3(float x, float y, float z) : r(x), g(y), b(z) {}
};
vec3 min(vec3 a, vec3 b) { return {std::min(a.r, b.r), std::min(a.g, b.g), std::min(a.b, b.b)}; }
vec3 max(vec3 a, vec3 b) { return {std::max(a.r, b.r), std::max(a.g, b.g), std::max(a.b, b.b)}; }
vec3 operator*(vec3 v, float s) { return {v.r * s, v.g * s, v.b * s}; }
float clamp(float x, float a, float b) { return std::clamp(x, a, b); }
// Stub of the shader helpers the tone include relies on.
float signedSrgbEncode(float value) {
  const float x = std::abs(value);
  const float y = x <= 0.0031308f ? 12.92f * x : 1.055f * std::pow(x, 1.0f / 2.4f) - 0.055f;
  return value < 0.0f ? -y : y;
}
float highlightTone = 0.0f;
float shadowTone = 0.0f;
float f(uint index) {
  if (index == SPEKTRA_FILM_TONE_HIGHLIGHT_OFFSET) return highlightTone;
  if (index == SPEKTRA_FILM_TONE_SHADOW_OFFSET) return shadowTone;
  return 0.0f;
}
#include "../shaders/SpektraFilmTone.glsl"

float srgbDecode(float value) {
  return value <= 0.04045f ? value / 12.92f : std::pow((value + 0.055f) / 1.055f, 2.4f);
}
vec3 gray(float encoded) {
  const float linear = srgbDecode(encoded);
  return {linear, linear, linear};
}
float encodedLuma(vec3 rgb) { return filmToneEncodedLuminance(rgb); }
bool same(vec3 a, vec3 b) { return a.r == b.r && a.g == b.g && a.b == b.b; }
bool close(float a, float b, float epsilon) { return std::abs(a - b) <= epsilon; }

int main() {
  static_assert(SPEKTRA_FILM_TONE_HIGHLIGHT_OFFSET == 198);
  static_assert(SPEKTRA_FILM_TONE_SHADOW_OFFSET == 199);
  // 0 settings are an exact bypass for any input, including HDR and negative values.
  for (vec3 v : {vec3{0.0f, 0.0f, 0.0f}, vec3{0.02f, 0.1f, 0.4f}, vec3{1.0f, 2.0f, 8.0f},
                 vec3{-0.1f, 0.5f, 3.0f}}) {
    assert(same(applyFilmTone(v), v));
  }
  // The validation anchors: exact single-step expectations from the spec.
  for (float tone : {-2.0f, -1.5f, -1.0f, -0.5f, 0.5f, 1.0f, 1.5f, 2.0f, 2.5f, 3.0f, 3.5f, 4.0f}) {
    shadowTone = tone;
    highlightTone = 0.0f;
    const float shadowOut = encodedLuma(applyFilmTone(gray(0.15f)));
    shadowTone = 0.0f;
    highlightTone = tone;
    const float highlightOut = encodedLuma(applyFilmTone(gray(0.85f)));
    highlightTone = 0.0f;
    if (tone == 4.0f) {
      assert(close(shadowOut, 0.106f, 1.0e-3f));
      assert(close(highlightOut, 0.894f, 1.0e-3f));
    }
    if (tone == -2.0f) {
      assert(close(shadowOut, 0.172f, 1.0e-3f));
      assert(close(highlightOut, 0.828f, 1.0e-3f));
    }
    // 0, 0.5 and 1 never move, for every setting.
    for (float anchor : {0.0f, 0.5f, 1.0f}) {
      const float input = anchor;
      const vec3 pixel = anchor == 0.0f ? vec3{0.0f, 0.0f, 0.0f} : gray(anchor);
      if (anchor == 0.0f) {
        assert(same(applyFilmTone(pixel), pixel));
        continue;
      }
      assert(close(encodedLuma(applyFilmTone(pixel)), input, 1.0e-6f));
    }
    // The curve is monotonic over the whole shadow and highlight half-ranges.
    float previousShadow = 0.0f;
    for (int step = 1; step <= 500; ++step) {
      const float v = float(step) / 1000.0f;
      const float out = encodedLuma(applyFilmTone(gray(v)));
      assert(out >= previousShadow - 1.0e-7f);
      previousShadow = out;
    }
    float previousHighlight = 0.5f;
    for (int step = 501; step <= 1000; ++step) {
      const float v = float(step) / 1000.0f;
      const float out = encodedLuma(applyFilmTone(gray(v)));
      assert(out >= previousHighlight - 1.0e-7f);
      previousHighlight = out;
    }
  }
  // Interpolation: midpoints of the anchors from the spec.
  shadowTone = 2.0f;
  assert(close(encodedLuma(applyFilmTone(gray(0.15f))), 0.15f - 0.15f * 2.0f * 0.15f * 0.49f, 2.0e-3f));
  shadowTone = 0.0f;
  highlightTone = -2.0f;
  assert(close(encodedLuma(applyFilmTone(gray(0.85f))), 0.85f - 0.15f * 2.0f * 0.15f * 0.49f, 2.0e-3f));
  highlightTone = 0.0f;
  // RGB ratios are preserved: no hue rotation or saturation change.
  std::mt19937 gen(7);
  std::uniform_real_distribution<float> channel(-0.05f, 1.6f);
  shadowTone = 4.0f;
  highlightTone = -2.0f;
  for (int i = 0; i < 10000; ++i) {
    const vec3 input{channel(gen), channel(gen), channel(gen)};
    const vec3 out = applyFilmTone(input);
    assert(std::isfinite(out.r) && std::isfinite(out.g) && std::isfinite(out.b));
    if (encodedLuma(input) > 0.0f) {
      assert(std::abs(out.r * input.g - out.g * input.r) < 1.0e-4f);
      assert(std::abs(out.b * input.g - out.g * input.b) < 1.0e-4f);
    }
  }
  // Both settings together stay monotonic and anchored.
  shadowTone = -2.0f;
  highlightTone = 4.0f;
  float previous = 0.0f;
  for (int step = 1; step <= 1000; ++step) {
    const float v = float(step) / 1000.0f;
    const float out = encodedLuma(applyFilmTone(gray(v)));
    assert(out >= previous - 1.0e-7f);
    previous = out;
  }
  assert(close(previous, 1.0f, 1.0e-6f));
  // Sharpness: luminance-only unsharp reusing the scanner unsharp blur.
  const vec3 flat{0.2f, 0.4f, 0.7f};
  // Amount 0 is an exact bypass; a flat neighborhood (blur equals source) never moves.
  assert(same(applyFilmSharpness(flat, {0.3f, 0.5f, 0.8f}, 0.0f), flat));
  assert(same(applyFilmSharpness(flat, flat, 2.0f), flat));
  // RGB ratios are preserved: no hue rotation or saturation change.
  for (int i = 0; i < 10000; ++i) {
    const vec3 source{channel(gen), channel(gen), channel(gen)};
    const vec3 blurred{channel(gen), channel(gen), channel(gen)};
    const float amount = 0.15f * float(-4 + (i % 9));
    const vec3 out = applyFilmSharpness(source, blurred, amount);
    assert(std::isfinite(out.r) && std::isfinite(out.g) && std::isfinite(out.b));
    const float sourceLuma = 0.2126f * source.r + 0.7152f * source.g + 0.0722f * source.b;
    // With positive channels and no floor clamping the RGB ratio is exact.
    if (sourceLuma > 1.0e-6f && source.r > 0.0f && source.g > 0.0f && source.b > 0.0f &&
        out.r > 0.0f && out.g > 0.0f && out.b > 0.0f) {
      assert(std::abs(out.r * source.g - out.g * source.r) < 1.0e-3f);
      assert(std::abs(out.b * source.g - out.g * source.b) < 1.0e-3f);
    }
    // The min(source, 0) floor blocks sign inversion when the amount overshoots.
    for (int c = 0; c < 3; ++c) {
      const float channelOut = c == 0 ? out.r : (c == 1 ? out.g : out.b);
      const float channelIn = c == 0 ? source.r : (c == 1 ? source.g : source.b);
      assert(channelOut >= std::min(channelIn, 0.0f) - 1.0e-6f);
    }
  }
  // Positive detail (source brighter than its blur) is amplified, not attenuated.
  const vec3 edge{0.4f, 0.2f, 0.1f};
  const vec3 smooth{0.3f, 0.15f, 0.075f};
  const float edgeLuma = 0.2126f * edge.r + 0.7152f * edge.g + 0.0722f * edge.b;
  const float sharpened = 0.2126f * applyFilmSharpness(edge, smooth, 1.0f).r +
    0.7152f * applyFilmSharpness(edge, smooth, 1.0f).g + 0.0722f * applyFilmSharpness(edge, smooth, 1.0f).b;
  assert(sharpened > edgeLuma);
  // Heavy negative detail collapses to the floor instead of inverting.
  const vec3 collapsed = applyFilmSharpness(edge, {0.8f, 0.6f, 0.5f}, 4.0f);
  assert(collapsed.r == 0.0f && collapsed.g == 0.0f && collapsed.b == 0.0f);
  // Clarity: c = 0 is an exact bypass.
  assert(same(applyFilmClarity(flat, 0.35f, 0.0f), flat));
  // Anchors from the spec: L' = L + 0.06*c*(L - blur)*4*L*(1-L).
  {
    const vec3 mid = gray(0.5f);
    const float out = encodedLuma(applyFilmClarity(mid, 0.4f, 5.0f));
    const float l = 0.5f;
    const float expected = l + 0.06f * 5.0f * (l - 0.4f) * 4.0f * l * (1.0f - l);
    assert(close(out, expected, 2.0e-3f));
    // 0 and 1 never move: the 4*L*(1-L) profile vanishes at the endpoints.
    const vec3 black{0.0f, 0.0f, 0.0f};
    assert(same(applyFilmClarity(black, 0.5f, 5.0f), black));
    const vec3 white = gray(1.0f);
    assert(close(encodedLuma(applyFilmClarity(white, 0.5f, 5.0f)), 1.0f, 1.0e-6f));
    // Positive clarity amplifies local contrast, negative clarity flattens it.
    const vec3 detailPixel = gray(0.45f);
    const float up = encodedLuma(applyFilmClarity(detailPixel, 0.4f, 5.0f));
    const float down = encodedLuma(applyFilmClarity(detailPixel, 0.4f, -5.0f));
    assert(up > 0.45f && down < 0.45f);
    // Hue and saturation hold for positive-channel input.
    const vec3 source{0.5f, 0.3f, 0.15f};
    const vec3 clarified = applyFilmClarity(source, 0.3f, 3.0f);
    assert(std::abs(clarified.r * source.g - clarified.g * source.r) < 1.0e-4f);
    assert(std::abs(clarified.b * source.g - clarified.g * source.b) < 1.0e-4f);
  }
  return 0;
}
