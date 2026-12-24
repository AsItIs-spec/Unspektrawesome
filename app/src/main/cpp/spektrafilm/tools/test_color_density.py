"""Color Density math, native ABI and persistence wiring regression tests."""
from pathlib import Path
import re
import subprocess
import tempfile
import unittest

TOOLS = Path(__file__).resolve().parent
MAIN = TOOLS.parents[2]
JAVA = MAIN / "java/com/unspektrawesome"
CPP = MAIN / "cpp"


class ColorDensityTests(unittest.TestCase):
    def test_shared_shader_math_and_preview_cache_key(self):
        with tempfile.TemporaryDirectory() as tmp:
            binary = Path(tmp) / "density"
            subprocess.run(["g++", "-std=c++20", "-Wall", "-Wextra", "-Werror",
                            str(TOOLS / "test_color_density.cpp"), "-o", str(binary)], check=True)
            subprocess.run([str(binary)], check=True)

    def test_native_append_only_abi_matches_kotlin(self):
        kotlin = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        jni = (CPP / "spektrafilm_android_jni.cpp").read_text()
        struct = re.search(r"struct SpektraAndroidParams \{.*?\n\};", jni, re.S)[0]
        self.assertTrue(struct.endswith("int32_t color;\n    float highlightTone;\n    float shadowTone;\n    int32_t sharpness;\n    int32_t clarity;\n};"))
        size = int(re.search(r"const val STRUCT_SIZE = (\d+)", kotlin)[1])
        packing = kotlin.split("bool(enabled);", 1)[1].split("b.flip()", 1)[0]
        # Count initial enabled plus one word per bool/int/float serialization.
        words = 1 + 17 + len(re.findall(r"\bbool\(|b\.put(?:Int|Float)\(", packing))
        self.assertEqual(size, words * 4)
        self.assertEqual(size, 752)
        self.assertIn("b.putInt(gpuRenderTiling)\n        b.putInt(colorDensity)", kotlin)
        source = "#include <cstdint>\n#include <cstddef>\n" + struct + f"\nstatic_assert(sizeof(SpektraAndroidParams) == {size});\nstatic_assert(offsetof(SpektraAndroidParams, colorDensity) == 648);\nstatic_assert(offsetof(SpektraAndroidParams, blueDensity) == 652);\nstatic_assert(offsetof(SpektraAndroidParams, color) == 732);\n"
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "abi.cpp"
            path.write_text(source)
            subprocess.run(["g++", "-std=c++20", "-fsyntax-only", str(path)], check=True)
        self.assertIn("p.colorDensity = std::clamp(in.colorDensity, 0, 2)", jni)
        self.assertIn("p.blueDensity = std::clamp(in.blueDensity, 0, 2)", jni)

    def test_live_renderer_uses_complete_native_parameter_block(self):
        header = CPP / "SpektraAndroidParamsLayout.h"
        layout = header.read_text()
        size = int(re.search(r"kSpektraAndroidParamsSize = (\d+)", layout)[1])
        kotlin = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        self.assertIn(f"const val STRUCT_SIZE = {size}", kotlin)
        renderer = (CPP / "VulkanRenderer.cpp").read_text()
        jni = (CPP / "spektrafilm_android_jni.cpp").read_text()
        self.assertIn('#include "SpektraAndroidParamsLayout.h"', renderer)
        self.assertIn("kSpektraFilmParametersSize = kSpektraAndroidParamsSize", renderer)
        self.assertIn("sizeof(SpektraAndroidParams) == kSpektraAndroidParamsSize", jni)
        self.assertNotIn("at least 648 bytes", renderer)
        # Compile and exercise the same fixed-size handoff as live/capture/editor.
        struct = re.search(r"struct SpektraAndroidParams \{.*?\n\};", jni, re.S)[0]
        source = '#include <array>\n#include <cstdint>\n#include <cstring>\n#include <cassert>\n'
        source += f'#include "{header}"\n' + struct
        source += """
static_assert(sizeof(SpektraAndroidParams) == kSpektraAndroidParamsSize);
int main() {
    SpektraAndroidParams input{};
    input.colorDensity = 1;
    input.blueDensity = 2;
    input.colorMixerEnabled = 1;
    for (int i = 0; i < 18; ++i) input.colorMixer[i] = float(i) / 18.0f;
    input.color = -3;
    std::array<std::byte, kSpektraAndroidParamsSize> handoff{};
    std::memcpy(handoff.data(), &input, handoff.size());
    SpektraAndroidParams output{};
    std::memcpy(&output, handoff.data(), sizeof(output));
    assert(output.colorDensity == 1 && output.blueDensity == 2);
    assert(output.colorMixerEnabled == 1);
    for (int i = 0; i < 18; ++i) assert(output.colorMixer[i] == input.colorMixer[i]);
    assert(output.color == -3);
}
"""
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "handoff.cpp"
            binary = Path(tmp) / "handoff"
            path.write_text(source)
            subprocess.run(["g++", "-std=c++20", "-Wall", "-Wextra", "-Werror",
                            str(path), "-o", str(binary)], check=True)
            subprocess.run([str(binary)], check=True)

    def test_default_persistence_and_ui_wiring(self):
        kotlin = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val colorDensity: Int = 0", kotlin)
        self.assertIn('o.put("colorDensity", colorDensity)', kotlin)
        self.assertIn('obj.optInt("colorDensity", d.colorDensity).coerceIn(0, 2)', kotlin)
        self.assertIn("require(colorDensity in 0..2)", kotlin)
        self.assertIn("val blueDensity: Int = 0", kotlin)
        self.assertIn('o.put("blueDensity", blueDensity)', kotlin)
        self.assertIn('obj.optInt("blueDensity", d.blueDensity).coerceIn(0, 2)', kotlin)
        self.assertIn("b.putInt(colorDensity)\n        b.putInt(blueDensity)", kotlin)
        self.assertIn("require(blueDensity in 0..2)", kotlin)
        ui = (JAVA / "ui/camera/SpektraLookSelector.kt").read_text()
        self.assertIn('Effects("EFFECTS"), ColorDensity("COLOR CHROME")', ui)
        self.assertIn('CardCopy("COLOR CHROME", label, "", "", "")', ui)
        self.assertIn('CardCopy("COLOR CHROME FX BLUE", label, "", "", "")', ui)
        self.assertIn('LookSection.ColorDensity -> Column {', ui)
        self.assertIn("it.copy(colorDensity = mode)", ui)
        self.assertIn('params.blueDensity, "blueDensity"', ui)
        self.assertIn("it.copy(blueDensity = mode)", ui)
        renderer = (CPP / "spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("kCoreFrameFloatCount = SPEKTRA_CLARITY_OFFSET + 1u", renderer)
        self.assertIn("frameFloats[SPEKTRA_COLOR_DENSITY_OFFSET] =", renderer)
        self.assertIn("frameFloats[SPEKTRA_COLOR_OFFSET] =", renderer)
        self.assertIn("params.color != 0) && scannerPostPath", renderer)
        self.assertIn("bool fourStageLut = !outputColorNeedsDeferredFinalize && !toneNeedsDeferredFinalize && params.color == 0 &&", renderer)
        # Shared function is called once at final encoding in both direct and deferred paths.
        for name in ("SpektraPrintScan.comp", "SpektraScannerPost.comp"):
            shader = (CPP / "spektrafilm/shaders" / name).read_text()
            self.assertEqual(shader.count("rgb = applyColorDensity(rgb);"), 1)
            self.assertIn("vec3 finalizeOutputRgb(vec3 rgb, bool includeColor) {\n  if (includeColor) rgb = applyFujiTone(rgb);\n  rgb = applyColorDensity(rgb);\n  rgb = applyColorMixer(rgb);", shader)


if __name__ == "__main__":
    unittest.main()
