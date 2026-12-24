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
};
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
  return 0;
}
