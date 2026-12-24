"""Live Color Mixer integration and shared shader-math checks."""
from pathlib import Path
import subprocess
import tempfile
import unittest

TOOLS = Path(__file__).resolve().parent
MAIN = TOOLS.parents[2]
JAVA = MAIN / "java/com/unspektrawesome"
CPP = MAIN / "cpp"


class ColorMixerTests(unittest.TestCase):
    def test_shader_math(self):
        with tempfile.TemporaryDirectory() as tmp:
            binary = Path(tmp) / "mixer"
            subprocess.run(["g++", "-std=c++20", "-Wall", "-Wextra", "-Werror",
                            str(TOOLS / "test_color_mixer.cpp"), "-o", str(binary)], check=True)
            subprocess.run([str(binary)], check=True)

    def test_saved_settings_defaults_and_validation(self):
        params = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        for text in ('val colorMixer: List<Float> = List(18) { 0f }',
                     'val colorMixerEnabled: Boolean = true',
                     'bool(colorMixerEnabled)', 'colorMixer.forEach { b.putFloat(it) }',
                     'o.put("colorMixer", JSONArray(colorMixer))',
                     'o.put("colorMixerEnabled", colorMixerEnabled)',
                     'obj.optJSONArray("colorMixer")?.optDouble(index, 0.0)',
                     'colorMixer.size == 18 && colorMixer.all { it.isFinite() && it in -1f..1f }'):
            self.assertIn(text, params)
        profile = (JAVA / "spektra/SpektraProfileFile.kt").read_text()
        self.assertIn('is JSONArray -> actual is JSONArray && actual.length() == 18', profile)

    def test_live_ui_and_finalization_wiring(self):
        ui = (JAVA / "ui/camera/SpektraColorMixer.kt").read_text()
        self.assertIn('listOf("Red", "Yellow", "Green", "Cyan", "Blue", "Magenta")', ui)
        self.assertIn('listOf("Hue", "Saturation", "Luminance")', ui)
        self.assertIn('onValueChange = { amount -> update', ui)
        self.assertIn('colorMixerEnabled = !it.colorMixerEnabled', ui)
        self.assertIn('i / 3 == selected', ui)
        self.assertIn('colorMixer = List(18) { 0f }', ui)
        tabs = (JAVA / "ui/camera/SpektraLookSelector.kt").read_text()
        self.assertIn('ColorMixer("COLOR MIXER"), ToneCurve("TONE CURVE"), ColorControl("COLOR")', tabs)
        self.assertIn('repository.updateParams(transform)', tabs)
        renderer = (CPP / "spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn('frameFloats[SPEKTRA_COLOR_MIXER_ENABLED_OFFSET] = mixerActive', renderer)
        self.assertIn('frameFloats.begin() + SPEKTRA_COLOR_MIXER_OFFSET', renderer)
        for name in ('SpektraPrintScan.comp', 'SpektraScannerPost.comp'):
            shader = (CPP / "spektrafilm/shaders" / name).read_text()
            self.assertEqual(shader.count('rgb = applyColorMixer(rgb);'), 1)
            self.assertIn('rgb = applyColorDensity(rgb);\n  rgb = applyColorMixer(rgb);\n  if (includeColor) rgb = applyColor(rgb);', shader)


if __name__ == '__main__':
    unittest.main()
