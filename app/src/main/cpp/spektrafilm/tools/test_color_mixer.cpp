// Exercise the actual shared mixer shader as C++ (no GPU required).
#include <algorithm>
#include <array>
#include <cassert>
#include <cmath>
#include <random>
#include "../src/SpektraColorLutKey.h"
#include "../shaders/SpektraFourStageLutConfig.h"
using uint = unsigned int;
using std::pow;
using std::abs;
using std::floor;
using std::exp2;
float max(float a, float b) { return std::max(a,b); }
float min(float a, float b) { return std::min(a,b); }
float clamp(float x, float a, float b) { return std::clamp(x,a,b); }
float fract(float x) { return x - std::floor(x); }
float mod(float x, float y) { return x - y * std::floor(x/y); }
float smoothstep(float a, float b, float x) {
  float t = clamp((x-a)/(b-a),0,1); return t*t*(3-2*t);
}
struct vec3 { float r,g,b; };
std::array<float, SPEKTRA_COLOR_MIXER_OFFSET + 18> frame{};
float f(uint index) { return frame.at(index); }
#include "../shaders/SpektraColorMixer.glsl"
bool same(vec3 a,vec3 b) { return a.r==b.r && a.g==b.g && a.b==b.b; }
bool near(float a,float b) { return std::abs(a-b)<2e-5f; }
void setBand(int band,float h,float s,float l) {
  frame[SPEKTRA_COLOR_MIXER_OFFSET+band*3]=h;
  frame[SPEKTRA_COLOR_MIXER_OFFSET+band*3+1]=s;
  frame[SPEKTRA_COLOR_MIXER_OFFSET+band*3+2]=l;
}
int main() {
  frame[SPEKTRA_COLOR_MIXER_ENABLED_OFFSET]=1;
  std::mt19937 gen(17);
  std::uniform_real_distribution<float> color(0,4), slider(-1,1);
  // Neutral settings are an exact bypass, not an HSV roundtrip.
  for(int i=0;i<1000;++i) {
    vec3 x{color(gen),color(gen),color(gen)};
    assert(same(x,applyColorMixer(x)));
  }
  setBand(0,1,0,0);
  auto shifted=applyColorMixer({0.8f,0.01f,0.01f});
  assert(shifted.g>0.01f && near(shifted.b,0.01f));
  assert(same(applyColorMixer({0.01f,0.8f,0.01f}),{0.01f,0.8f,0.01f}));
  assert(same(applyColorMixer({0.2f,0.2f,0.2f}),{0.2f,0.2f,0.2f}));
  setBand(0,0,-1,0);
  auto gray=applyColorMixer({0.8f,0.01f,0.01f});
  assert(near(gray.r,gray.g) && near(gray.g,gray.b));
  setBand(0,0,0,1);
  auto brighter=applyColorMixer({0.8f,0.01f,0.01f});
  assert(near(brighter.r,1.6f));
  frame[SPEKTRA_COLOR_MIXER_ENABLED_OFFSET]=0;
  assert(same(applyColorMixer({0.8f,0.01f,0.01f}),{0.8f,0.01f,0.01f}));
  frame[SPEKTRA_COLOR_MIXER_ENABLED_OFFSET]=1;
  assert(same(applyColorMixer({-0.1f,0.4f,0.8f}),{-0.1f,0.4f,0.8f}));
  for(int i=0;i<10000;++i) {
    for(int b=0;b<6;++b) setBand(b,slider(gen),slider(gen),slider(gen));
    auto out=applyColorMixer({color(gen),color(gen),color(gen)});
    assert(std::isfinite(out.r) && std::isfinite(out.g) && std::isfinite(out.b));
    assert(out.r>=0 && out.g>=0 && out.b>=0);
    assert(out.r<=8.001f && out.g<=8.001f && out.b<=8.001f);
  }
  // Hue-wrap continuity across red (magenta/red and red/yellow).
  for(int b=0;b<6;++b) setBand(b,0.3f,-0.3f,0.2f);
  auto left=applyColorMixer({0.8f,0.1f,0.100001f});
  auto right=applyColorMixer({0.8f,0.100001f,0.1f});
  assert(near(left.r,right.r) && near(left.g,right.g) && near(left.b,right.b));
  // All controls must invalidate the baked look.
  spektrafilm::RenderParams p;
  auto key=spektrafilm::fourStageColorLutKey(p);
  p.colorMixerEnabled=false;
  assert(key!=spektrafilm::fourStageColorLutKey(p));
  for(int i=0;i<18;++i) {
    p.colorMixerEnabled=true;
    p.colorMixer.fill(0);
    key=spektrafilm::fourStageColorLutKey(p);
    p.colorMixer[i]=0.5f;
    assert(key!=spektrafilm::fourStageColorLutKey(p));
  }
}
