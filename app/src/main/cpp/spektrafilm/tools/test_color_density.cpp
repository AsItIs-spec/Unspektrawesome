// Execute the actual shared GLSL math as C++ to test its numeric contract.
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
  vec3() : r(0), g(0), b(0) {}
  vec3(float value) : r(value), g(value), b(value) {}
  vec3(float red, float green, float blue) : r(red), g(green), b(blue) {}
};
vec3 operator/(vec3 v, float s) { return {v.r / s, v.g / s, v.b / s}; }
vec3 operator*(vec3 a, vec3 b) { return {a.r * b.r, a.g * b.g, a.b * b.b}; }
vec3& operator*=(vec3& a, vec3 b) { a = a * b; return a; }
vec3 operator*(vec3 v, float s) { return {v.r * s, v.g * s, v.b * s}; }
vec3 operator+(vec3 a, vec3 b) { return {a.r + b.r, a.g + b.g, a.b + b.b}; }
vec3 mix(vec3 a, vec3 b, float t) { return a * (1.0f - t) + b * t; }
float clamp(float v, float lo, float hi) { return std::clamp(v, lo, hi); }
float smoothstep(float a, float b, float x) {
  const float t = std::clamp((x - a) / (b - a), 0.0f, 1.0f);
  return t * t * (3.0f - 2.0f * t);
}
float mode = 0;
float blueMode = 0;
float f(uint index) { return index == SPEKTRA_BLUE_DENSITY_OFFSET ? blueMode : mode; }
#include "../shaders/SpektraColorDensity.glsl"

bool same(vec3 a, vec3 b) { return a.r == b.r && a.g == b.g && a.b == b.b; }
bool near(vec3 a, vec3 b, float tolerance = 0.001f) {
  return std::abs(a.r - b.r) <= tolerance && std::abs(a.g - b.g) <= tolerance
    && std::abs(a.b - b.b) <= tolerance;
}
int main() {
  static_assert(SPEKTRA_COLOR_DENSITY_OFFSET == 177);
  static_assert(SPEKTRA_BLUE_DENSITY_OFFSET == 178);
  for (float v : {-1.0f, 0.0f, 1e-8f, 0.18f, 1.0f, 10.0f}) {
    for (mode = 0; mode <= 2; mode += 1) {
      for (blueMode = 0; blueMode <= 2; blueMode += 1)
        assert(same(applyColorDensity({v, v, v}), {v, v, v}));
    }
  }
  blueMode = 0;
  std::mt19937 gen(42);
  std::uniform_real_distribution<float> channel(-0.1f, 4.0f);
  for (int i = 0; i < 10000; ++i) {
    const vec3 input{channel(gen), channel(gen), channel(gen)};
    mode = 0;
    assert(same(applyColorDensity(input), input));
    mode = 1;
    const auto weak = applyColorDensity(input);
    mode = 2;
    const auto strong = applyColorDensity(input);
    assert(std::isfinite(strong.r) && std::isfinite(strong.g) && std::isfinite(strong.b));
    assert(std::abs(strong.r) <= std::abs(weak.r) && std::abs(weak.r) <= std::abs(input.r));
    assert(std::abs(strong.g) <= std::abs(weak.g) && std::abs(weak.g) <= std::abs(input.g));
    assert(std::abs(strong.b) <= std::abs(weak.b) && std::abs(weak.b) <= std::abs(input.b));
    // RGB ratios are preserved (no hue rotation or saturation boost).
    assert(std::abs(strong.r * input.g - strong.g * input.r) < 1e-5f);
    assert(std::abs(strong.b * input.g - strong.g * input.b) < 1e-5f);
  }
  mode = 2;
  const float warmScale = applyColorDensity({0.8f, 0.45f, 0.2f}).r / 0.8f;
  const float coolScale = applyColorDensity({0.2f, 0.45f, 0.8f}).b / 0.8f;
  assert(warmScale > coolScale);
  assert(coolScale < 1.0f);
  // Verify the prescribed Color Chrome scales at full chroma-protection and warm-protection endpoints.
  const vec3 coolColorful{0.1f, 0.6f, 0.0f};
  const vec3 warmColorful{0.8f, 0.4f, 0.0f};
  assert(colorRelativeChromaProtection(0.6f, 0.6f) == 1.0f);
  assert(colorSkinHueProtection(coolColorful, 0.6f) == 0.0f);
  assert(colorRelativeChromaProtection(0.8f, 0.8f) == 1.0f);
  assert(colorSkinHueProtection(warmColorful, 0.8f) == 1.0f);
  blueMode = 0.0f;
  mode = 0.0f;
  assert(same(applyColorDensity(coolColorful), coolColorful));
  mode = 1.0f;
  assert(near(applyColorDensity(coolColorful), {0.076923f, 0.461538f, 0.0f}));
  assert(near(applyColorDensity(warmColorful), {0.695652f, 0.347826f, 0.0f}));
  mode = 2.0f;
  assert(near(applyColorDensity(coolColorful), {0.0625f, 0.375f, 0.0f}));
  assert(near(applyColorDensity(warmColorful), {0.615385f, 0.307692f, 0.0f}));
  // FX Blue uses selective channel multipliers measured from original RGB.
  mode = 0;
  const vec3 blue{0.15f, 0.35f, 0.70f};
  blueMode = 0;
  const auto blueOff = applyColorDensity(blue);
  assert(near(blueOff, blue));
  blueMode = 1;
  const auto blueWeak = applyColorDensity(blue);
  assert(near(blueWeak, {0.063f, 0.182f, 0.504f}));
  blueMode = 2;
  const auto blueStrong = applyColorDensity(blue);
  assert(near(blueStrong, {0.0105f, 0.0525f, 0.266f}));
  assert(blueOff.r > blueWeak.r && blueWeak.r > blueStrong.r);
  assert(blueOff.g > blueWeak.g && blueWeak.g > blueStrong.g);
  assert(blueOff.b > blueWeak.b && blueWeak.b > blueStrong.b);
  const vec3 paleBlueStrong = applyColorDensity({0.45f, 0.53f, 0.66f});
  assert(paleBlueStrong.r < 0.45f && paleBlueStrong.g < 0.53f && paleBlueStrong.b < 0.66f);
  assert(paleBlueStrong.b / paleBlueStrong.r > 2.5f);
  for (const vec3 unchanged : {vec3{0.80f, 0.82f, 0.86f}, vec3{0.80f, 0.15f, 0.40f},
                               vec3{0.20f, 0.50f, 0.15f}, vec3{0.40f, 0.40f, 0.40f}}) {
    for (blueMode = 1; blueMode <= 2; ++blueMode)
      assert(near(applyColorDensity(unchanged), unchanged));
  }
  for (vec3 v : {vec3{0.8f, 0.1f, 0.1f}, vec3{0.1f, 0.8f, 0.1f},
                vec3{0.8f, 0.5f, 0.2f}, vec3{0.1f, 0.8f, 0.8f},
                vec3{0.8f, 0.1f, 0.8f}}) {
    assert(same(applyColorDensity(v), v));
  }
  // Exercise all nine combinations, including HDR and out-of-gamut inputs.
  for (int color = 0; color <= 2; ++color) {
    for (int blueSetting = 0; blueSetting <= 2; ++blueSetting) {
      mode = float(color);
      blueMode = float(blueSetting);
      for (int i = 0; i < 1000; ++i) {
        const vec3 input{channel(gen), channel(gen), channel(gen)};
        const auto out = applyColorDensity(input);
        assert(std::isfinite(out.r) && std::isfinite(out.g) && std::isfinite(out.b));
        if (blueSetting == 0) {
          // Main Color Chrome remains uniform with a 0.60 shared density cap.
          assert(std::abs(out.b * input.g - out.g * input.b) < 1e-5f);
          assert(std::abs(out.r * input.g - out.g * input.r) < 1e-5f);
          assert(std::abs(out.r) + 1e-6f >= std::abs(input.r) / 1.6f);
        } else {
          // Selective FX Blue is intentionally not uniform and may exceed that cap.
          assert(std::abs(out.r) <= std::abs(input.r) + 1e-6f);
          assert(std::abs(out.g) <= std::abs(input.g) + 1e-6f);
          assert(std::abs(out.b) <= std::abs(input.b) + 1e-6f);
        }
        if (color == 0 && blueSetting == 0) assert(same(out, input));
      }
    }
  }
  // Smooth selection ramps near the cyan and purple boundaries.
  mode = 0;
  blueMode = 2;
  vec3 previous = applyColorDensity({0.1f, 0.8f, 0.8f});
  for (int i = 1; i <= 1000; ++i) {
    const float green = 0.8f - 0.7f * float(i) / 1000.0f;
    const auto next = applyColorDensity({0.1f, green, 0.8f});
    assert(std::abs(next.b - previous.b) < 0.003f);
    previous = next;
  }
  previous = applyColorDensity({0.8f, 0.1f, 0.8f});
  for (int i = 1; i <= 1000; ++i) {
    const float red = 0.8f - 0.7f * float(i) / 1000.0f;
    const auto next = applyColorDensity({red, 0.1f, 0.8f});
    assert(std::abs(next.b - previous.b) < 0.003f);
    previous = next;
  }
  // Both controls invalidate the baked preview color transform.
  spektrafilm::RenderParams p;
  const auto offKey = spektrafilm::fourStageColorLutKey(p);
  p.colorDensity = 1;
  const auto weakKey = spektrafilm::fourStageColorLutKey(p);
  assert(offKey != weakKey);
  p.colorDensity = 2;
  assert(weakKey != spektrafilm::fourStageColorLutKey(p));
  const auto colorKey = spektrafilm::fourStageColorLutKey(p);
  p.blueDensity = 1;
  const auto blueKey = spektrafilm::fourStageColorLutKey(p);
  assert(colorKey != blueKey);
  p.blueDensity = 2;
  assert(blueKey != spektrafilm::fourStageColorLutKey(p));
}
