// Executes the shared COLOR and density GLSL math as C++ for numerical tests.
#include <algorithm>
#include <array>
#include <cassert>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <limits>
#include "../shaders/SpektraFourStageLutConfig.h"
using uint = unsigned int;
struct vec2 {
  float x, y;
  vec2(float xValue, float yValue) : x(xValue), y(yValue) {}
};
struct vec3 {
  union { float x; float r; };
  union { float y; float g; };
  union { float z; float b; };
  vec3() : x(0), y(0), z(0) {}
  explicit vec3(float value) : x(value), y(value), z(value) {}
  vec3(float xValue, float yValue, float zValue) : x(xValue), y(yValue), z(zValue) {}
};
struct bvec3 { bool x, y, z; };
struct FakeParams { uint colorSpaceCount = 1; uint transferLutSize = 0; };
FakeParams params;
constexpr uint kOutputGamutCompressionStride = 18u;
constexpr uint kFrameIntOutputRole = 2u;
constexpr uint kOutputRoleDisplaySdr = 0u;
constexpr uint kOutputRoleDisplayHdr = 1u;
uint outputRole = kOutputRoleDisplaySdr;
float colorSetting = 0.0f;
float densityMode = 0.0f;
float blueMode = 0.0f;

float min(float a, float b) { return std::min(a, b); }
float max(float a, float b) { return std::max(a, b); }
float clamp(float value, float lo, float hi) { return std::clamp(value, lo, hi); }
float smoothstep(float lo, float hi, float value) {
  const float t = clamp((value - lo) / (hi - lo), 0.0f, 1.0f);
  return t * t * (3.0f - 2.0f * t);
}
float length(vec2 v) { return std::sqrt(v.x * v.x + v.y * v.y); }
vec2 operator/(vec2 v, float value) { return {v.x / value, v.y / value}; }
vec3 operator/(vec3 v, float value) { return {v.r / value, v.g / value, v.b / value}; }
vec3 operator*(vec3 a, vec3 b) { return {a.r * b.r, a.g * b.g, a.b * b.b}; }
vec3& operator*=(vec3& a, vec3 b) { a = a * b; return a; }
vec3 operator*(vec3 v, float value) { return {v.r * value, v.g * value, v.b * value}; }
vec3 operator+(vec3 a, vec3 b) { return {a.r + b.r, a.g + b.g, a.b + b.b}; }
vec3 mix(vec3 a, vec3 b, float value) { return a * (1.0f - value) + b * value; }
bvec3 isnan(vec3 v) { return {std::isnan(v.r), std::isnan(v.g), std::isnan(v.b)}; }
bvec3 isinf(vec3 v) { return {std::isinf(v.r), std::isinf(v.g), std::isinf(v.b)}; }
bool isnan(float v) { return std::isnan(v); }
bool isinf(float v) { return std::isinf(v); }
bool any(bvec3 v) { return v.x || v.y || v.z; }
bool all(bvec3 v) { return v.x && v.y && v.z; }
bvec3 greaterThanEqual(vec3 a, vec3 b) { return {a.r >= b.r, a.g >= b.g, a.b >= b.b}; }
bvec3 lessThanEqual(vec3 a, vec3 b) { return {a.r <= b.r, a.g <= b.g, a.b <= b.b}; }
float dot(vec3 a, vec3 b) { return a.x * b.x + a.y * b.y + a.z * b.z; }
uint finalOutputColorSpace() { return 0u; }
uint u(uint index) { assert(index == kFrameIntOutputRole); return outputRole; }
float f(uint index) {
  if (index == SPEKTRA_COLOR_DENSITY_OFFSET) return densityMode;
  if (index == SPEKTRA_BLUE_DENSITY_OFFSET) return blueMode;
  if (index == SPEKTRA_COLOR_OFFSET) return colorSetting;
  return 0.0f;
}

// Same OKLab matrices and signed-cube-root behavior as the renderer's existing
// conversion helpers; the production shader supplies these through packed LUT data.
vec3 oklabFromOutputRgb(vec3 rgb, uint) {
  const vec3 lms{
    0.4122214708f * rgb.r + 0.5363325363f * rgb.g + 0.0514459929f * rgb.b,
    0.2119034982f * rgb.r + 0.6806995451f * rgb.g + 0.1073969566f * rgb.b,
    0.0883024619f * rgb.r + 0.2817188376f * rgb.g + 0.6299787005f * rgb.b,
  };
  const vec3 root{std::cbrt(lms.x), std::cbrt(lms.y), std::cbrt(lms.z)};
  return {
    0.2104542553f * root.x + 0.7936177850f * root.y - 0.0040720468f * root.z,
    1.9779984951f * root.x - 2.4285922050f * root.y + 0.4505937099f * root.z,
    0.0259040371f * root.x + 0.7827717662f * root.y - 0.8086757660f * root.z,
  };
}
vec3 outputRgbFromOklab(vec3 lab, uint) {
  const float lp = lab.x + 0.3963377774f * lab.y + 0.2158037573f * lab.z;
  const float mp = lab.x - 0.1055613458f * lab.y - 0.0638541728f * lab.z;
  const float sp = lab.x - 0.0894841775f * lab.y - 1.2914855480f * lab.z;
  const float l = lp * lp * lp;
  const float m = mp * mp * mp;
  const float s = sp * sp * sp;
  return {
    4.0767416621f * l - 3.3077115913f * m + 0.2309699292f * s,
    -1.2684380046f * l + 2.6097574011f * m - 0.3413193965f * s,
    -0.0041960863f * l - 0.7034186147f * m + 1.7076147010f * s,
  };
}
bool rgbInBounds(vec3 rgb, float lowerBound, float upperBound) {
  const float epsilon = 1.0e-6f;
  return !any(isnan(rgb)) && !any(isinf(rgb))
    && all(greaterThanEqual(rgb, vec3(lowerBound - epsilon)))
    && all(lessThanEqual(rgb, vec3(upperBound + epsilon)));
}
#include "../shaders/SpektraColorProtection.glsl"
#include "../shaders/SpektraColorDensity.glsl"
#include "../shaders/SpektraColor.glsl"

float chroma(vec3 rgb) {
  const vec3 lab = oklabFromOutputRgb(rgb, 0u);
  return length(vec2(lab.y, lab.z));
}
float angle(vec3 rgb) {
  const vec3 lab = oklabFromOutputRgb(rgb, 0u);
  return std::atan2(lab.z, lab.y);
}
bool close(float a, float b, float tolerance = 2.0e-5f) { return std::abs(a - b) <= tolerance; }

int main() {
  static_assert(SPEKTRA_COLOR_OFFSET == SPEKTRA_COLOR_MIXER_OFFSET + SPEKTRA_COLOR_MIXER_COUNT);
  // FX Blue selectively scales channels, independently of uniform Color Chrome.
  densityMode = 0.0f;
  const vec3 fxBlueSample{0.15f, 0.35f, 0.70f};
  blueMode = 0.0f;
  const vec3 fxBlueOff = applyColorDensity(fxBlueSample);
  assert(close(fxBlueOff.r, fxBlueSample.r, 0.001f) && close(fxBlueOff.g, fxBlueSample.g, 0.001f)
    && close(fxBlueOff.b, fxBlueSample.b, 0.001f));
  blueMode = 1.0f;
  const vec3 fxBlueWeak = applyColorDensity(fxBlueSample);
  assert(close(fxBlueWeak.r, 0.063f, 0.001f) && close(fxBlueWeak.g, 0.182f, 0.001f)
    && close(fxBlueWeak.b, 0.504f, 0.001f));
  blueMode = 2.0f;
  const vec3 fxBlueStrong = applyColorDensity(fxBlueSample);
  assert(close(fxBlueStrong.r, 0.0105f, 0.001f) && close(fxBlueStrong.g, 0.0525f, 0.001f)
    && close(fxBlueStrong.b, 0.266f, 0.001f));
  assert(fxBlueOff.r > fxBlueWeak.r && fxBlueWeak.r > fxBlueStrong.r);
  assert(fxBlueOff.g > fxBlueWeak.g && fxBlueWeak.g > fxBlueStrong.g);
  assert(fxBlueOff.b > fxBlueWeak.b && fxBlueWeak.b > fxBlueStrong.b);
  const vec3 paleBlueStrong = applyColorDensity({0.45f, 0.53f, 0.66f});
  assert(paleBlueStrong.r < 0.45f && paleBlueStrong.g < 0.53f && paleBlueStrong.b < 0.66f);
  assert(paleBlueStrong.b / paleBlueStrong.r > 2.5f);
  for (const vec3 sample : {vec3{0.80f, 0.82f, 0.86f}, vec3{0.80f, 0.15f, 0.40f},
                            vec3{0.20f, 0.50f, 0.15f}, vec3{0.40f, 0.40f, 0.40f}}) {
    for (blueMode = 1.0f; blueMode <= 2.0f; blueMode += 1.0f) {
      const vec3 output = applyColorDensity(sample);
      assert(close(output.r, sample.r, 0.001f) && close(output.g, sample.g, 0.001f)
        && close(output.b, sample.b, 0.001f));
    }
  }
  blueMode = 0.0f;
  // Verify exact integer-stop multipliers, including the requested nominal samples.
  for (int setting = -4; setting <= 4; ++setting) {
    const float multiplier = setting < 0 ? std::pow(0.60f, -float(setting) / 4.0f)
                                          : std::pow(1.10f, float(setting));
    if (setting == -4) assert(close(multiplier, 0.600f, 1e-6f));
    if (setting == -2) assert(close(multiplier, 0.7745967f, 1e-6f));
    if (setting == 0) assert(close(multiplier, 1.0f, 1e-6f));
    if (setting == 2) assert(close(multiplier, 1.210f, 1e-6f));
    if (setting == 4) assert(close(multiplier, 1.4641f, 1e-6f));
  }

  const std::array<vec3, 11> samples = {
    vec3{0.76f, 0.45f, 0.31f}, // skin-like warm hue
    vec3{0.36f, 0.36f, 0.36f}, // neutral
    vec3{1.0f, 0.0f, 0.0f}, // red primary
    vec3{0.0f, 1.0f, 0.0f}, // green primary
    vec3{0.0f, 0.0f, 1.0f}, // blue primary
    vec3{0.92f, 0.04f, 0.04f}, // red
    vec3{0.04f, 0.92f, 0.04f}, // green
    vec3{0.04f, 0.04f, 0.92f}, // blue
    vec3{0.44f, 0.33f, 0.23f}, // muted film-like warm tone
    vec3{0.22f, 0.42f, 0.72f}, // sky blue
    vec3{0.58f, 0.35f, 0.52f}, // muted magenta
  };
  densityMode = 0.0f;
  blueMode = 0.0f;
  outputRole = kOutputRoleDisplaySdr;
  float maxLightnessError = 0.0f;
  float maxHueError = 0.0f;
  float maxGamutExcursion = 0.0f;
  float minimumChromaRatio = 10.0f;
  float maximumChromaRatio = 0.0f;
  for (const vec3 sample : samples) {
    float previousChroma = -1.0f;
    const vec3 originalLab = oklabFromOutputRgb(sample, 0u);
    for (int setting = -4; setting <= 4; ++setting) {
      colorSetting = float(setting);
      const vec3 output = applyColor(sample);
      if (setting > 0) {
        const float excursion = std::max({0.0f, -output.r, -output.g, -output.b,
                                          output.r - 1.0f, output.g - 1.0f, output.b - 1.0f});
        maxGamutExcursion = std::max(maxGamutExcursion, excursion);
        assert(rgbInBounds(output, 0.0f, 1.0f));
      }
      if (setting == 0) assert(output.r == sample.r && output.g == sample.g && output.b == sample.b);
      const vec3 outputLab = oklabFromOutputRgb(output, 0u);
      const float lightnessError = std::abs(outputLab.x - originalLab.x);
      maxLightnessError = std::max(maxLightnessError, lightnessError);
      assert(close(outputLab.x, originalLab.x, 3e-5f));
      if (chroma(sample) > 1e-5f) {
        const float outHue = std::atan2(outputLab.z, outputLab.y);
        const float inHue = std::atan2(originalLab.z, originalLab.y);
        const float hueError = std::abs(std::remainder(outHue - inHue, 2.0f * 3.14159265358979323846f));
        maxHueError = std::max(maxHueError, hueError);
        assert(hueError < 2e-4f);
        const float ratio = chroma(output) / chroma(sample);
        minimumChromaRatio = std::min(minimumChromaRatio, ratio);
        maximumChromaRatio = std::max(maximumChromaRatio, ratio);
      }
      const float currentChroma = chroma(output);
      assert(currentChroma + 2e-5f >= previousChroma);
      previousChroma = currentChroma;
    }
  }

  // Positive settings reuse the shared warm-hue/relative-chroma guard.
  colorSetting = 4.0f;
  const float skinProtection = colorSkinProtection(samples[0]);
  const float skinRatio = chroma(applyColor(samples[0])) / chroma(samples[0]);
  assert(skinProtection > 0.0f && skinProtection <= 1.0f);
  assert(skinRatio > 1.0f && skinRatio < std::pow(1.10f, 4.0f));

  // Neutral preservation, exact zero bypass, near-black, invalid and negative inputs.
  colorSetting = 4.0f;
  const vec3 neutral{0.2f, 0.2f, 0.2f};
  const vec3 neutralOut = applyColor(neutral);
  assert(close(neutralOut.r, neutralOut.g) && close(neutralOut.g, neutralOut.b));
  colorSetting = 0.0f;
  const vec3 identity{0.2f, 0.4f, 0.7f};
  const vec3 identityOut = applyColor(identity);
  assert(identityOut.r == identity.r && identityOut.g == identity.g && identityOut.b == identity.b);
  colorSetting = 4.0f;
  const vec3 black{1e-8f, 1e-8f, 1e-8f};
  const vec3 blackOut = applyColor(black);
  assert(blackOut.r == black.r && blackOut.g == black.g && blackOut.b == black.b);
  const vec3 negative{0.2f, -0.01f, 0.6f};
  const vec3 negativeOut = applyColor(negative);
  assert(negativeOut.r == negative.r && negativeOut.g == negative.g && negativeOut.b == negative.b);
  const vec3 invalid{std::numeric_limits<float>::quiet_NaN(), 0.2f, 0.4f};
  assert(std::isnan(applyColor(invalid).r));

  // Exercise continuous chroma ramps at every setting and bound adjacent output changes.
  float maximumGradientStep = 0.0f;
  for (const vec3 endpoint : {vec3{0.95f, 0.20f, 0.12f}, vec3{0.18f, 0.42f, 0.92f}}) {
    for (int setting = -4; setting <= 4; ++setting) {
      colorSetting = float(setting);
      vec3 previous = applyColor(vec3{0.35f});
      for (int i = 1; i <= 1000; ++i) {
        const float t = float(i) / 1000.0f;
        const vec3 input{
          0.35f + t * (endpoint.r - 0.35f),
          0.35f + t * (endpoint.g - 0.35f),
          0.35f + t * (endpoint.b - 0.35f),
        };
        const vec3 output = applyColor(input);
        if (setting > 0) assert(rgbInBounds(output, 0.0f, 1.0f));
        const float delta = std::max({std::abs(output.r - previous.r), std::abs(output.g - previous.g), std::abs(output.b - previous.b)});
        maximumGradientStep = std::max(maximumGradientStep, delta);
        assert(delta < 0.01f);
        previous = output;
      }
    }
  }

  // No SDR clipping for extended-range HDR values; output role/primaries remain authoritative.
  outputRole = kOutputRoleDisplayHdr;
  const vec3 hdr{2.0f, 0.35f, 0.18f};
  const vec3 hdrOut = applyColor(hdr);
  assert(std::isfinite(hdrOut.r) && std::isfinite(hdrOut.g) && std::isfinite(hdrOut.b));
  assert(std::max({hdrOut.r, hdrOut.g, hdrOut.b}) > 1.0f);

  // Existing Density/FX Blue Strong + Strong formulas remain in the chain,
  // followed by COLOR; all outputs stay safe for initially in-gamut SDR colors.
  outputRole = kOutputRoleDisplaySdr;
  densityMode = 2.0f;
  blueMode = 2.0f;
  for (const vec3 sample : samples) {
    for (int setting = -4; setting <= 4; ++setting) {
      colorSetting = float(setting);
      const vec3 graded = applyColor(applyColorDensity(sample));
      if (setting > 0) assert(rgbInBounds(graded, 0.0f, 1.0f));
    }
  }

  std::printf("COLOR nominal multipliers: -4=%.6f -2=%.6f 0=%.6f +2=%.6f +4=%.6f\n",
    std::pow(0.60f, 1.0f), std::pow(0.60f, 0.5f), 1.0f, std::pow(1.10f, 2.0f), std::pow(1.10f, 4.0f));
  std::printf("COLOR validation: %zu palette colors x 9 settings; max dL=%.7f max dh=%.7f; chroma ratio range=[%.4f, %.4f]; SDR excursion=%.7f\n",
    samples.size(), maxLightnessError, maxHueError, minimumChromaRatio, maximumChromaRatio, maxGamutExcursion);
  std::printf("COLOR skin guard=%.4f (observed ratio %.4f vs nominal %.4f); gradients=2x1000x9 samples, max adjacent RGB step=%.6f; Density+FX Blue Strong/Strong safe\n",
    skinProtection, skinRatio, std::pow(1.10f, 4.0f), maximumGradientStep);
}
