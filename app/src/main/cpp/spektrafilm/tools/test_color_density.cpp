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
};
vec3 operator/(vec3 v, float s) { return {v.r / s, v.g / s, v.b / s}; }
float smoothstep(float a, float b, float x) {
  const float t = std::clamp((x - a) / (b - a), 0.0f, 1.0f);
  return t * t * (3.0f - 2.0f * t);
}
float mode = 0;
float blueMode = 0;
float f(uint index) { return index == SPEKTRA_BLUE_DENSITY_OFFSET ? blueMode : mode; }
#include "../shaders/SpektraColorDensity.glsl"

bool same(vec3 a, vec3 b) { return a.r == b.r && a.g == b.g && a.b == b.b; }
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
  // Blue can work independently, with non-blue hues and neutrals untouched.
  mode = 0;
  const vec3 blue{0.1f, 0.3f, 0.8f};
  blueMode = 1;
  const auto blueWeak = applyColorDensity(blue);
  blueMode = 2;
  const auto blueStrong = applyColorDensity(blue);
  assert(blueStrong.b < blueWeak.b && blueWeak.b < blue.b);
  assert(std::abs(blueStrong.b - blue.b / 1.32f) < 1e-5f);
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
        assert(std::abs(out.b * input.g - out.g * input.b) < 1e-5f);
        assert(std::abs(out.r * input.g - out.g * input.r) < 1e-5f);
        assert(std::abs(out.r) + 1e-6f >= std::abs(input.r) / 1.5f);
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
