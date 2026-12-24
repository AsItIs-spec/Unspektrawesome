import math
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[6]


def shadow(v, amount):
    if v >= .5:
        return v
    return v - 0.15 * amount * v * (1.0 - 2.0 * v) ** 2


def highlight(v, amount):
    if v < .5:
        return v
    t = 1.0 - v
    return v + 0.15 * amount * t * (1.0 - 2.0 * t) ** 2


class FujiToneTest(unittest.TestCase):
    def test_reference_values(self):
        self.assertAlmostEqual(shadow(.15, 4), .106, places=3)
        self.assertAlmostEqual(shadow(.15, -2), .172, places=3)
        self.assertAlmostEqual(highlight(.85, 4), .894, places=3)
        self.assertAlmostEqual(highlight(.85, -2), .828, places=3)

    def test_anchor_points_are_fixed(self):
        for amount in (-2, -1.5, 0, 0.5, 2, 4):
            for value in (0.0, 0.5, 1.0):
                self.assertEqual(shadow(value, amount), value)
                self.assertEqual(highlight(value, amount), value)

    def test_monotonic_for_all_allowed_settings(self):
        settings = [(-2.0 + i * .5) for i in range(13)]
        for amount in settings:
            for fn, lo, hi in ((shadow, 0.0, .5), (highlight, .5, 1.0)):
                values = [fn(lo + (hi - lo) * i / 1000.0, amount) for i in range(1001)]
                self.assertTrue(all(math.isfinite(v) for v in values))
                self.assertTrue(all(a <= b for a, b in zip(values, values[1:])))

    def test_zero_is_exact_identity(self):
        for index in range(10001):
            value = index / 10000
            self.assertEqual(shadow(value, 0.0), value)
            self.assertEqual(highlight(value, 0.0), value)
        shader = (ROOT / "app/src/main/cpp/spektrafilm/shaders/SpektraFujiTone.glsl").read_text()
        self.assertIn("if (H == 0.0 && S == 0.0) return rgb;", shader)

    def test_shader_wiring_and_zero_fast_lut_guard(self):
        shader_dir = ROOT / "app/src/main/cpp/spektrafilm/shaders"
        for name in ("SpektraPrintScan.comp", "SpektraScannerPost.comp"):
            shader = (shader_dir / name).read_text()
            self.assertIn('#include "SpektraFujiTone.glsl"', shader)
            self.assertIn("applyFujiTone(rgb)", shader)
            self.assertLess(shader.index("applyFujiTone(rgb)"), shader.index("applyColorDensity(rgb)"))
        renderer = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("(params.highlightTone != 0.0f || params.shadowTone != 0.0f) && scannerPostPath", renderer)
        self.assertIn("!toneNeedsDeferredFinalize", renderer)
        self.assertIn("SPEKTRA_HIGHLIGHT_TONE_OFFSET", renderer)
        self.assertIn("SPEKTRA_SHADOW_TONE_OFFSET", renderer)

    def test_params_round_trip_defaults_and_layout(self):
        source = (ROOT / "app/src/main/java/com/unspektrawesome/spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val highlightTone: Float = 0f", source)
        self.assertIn("val shadowTone: Float = 0f", source)
        self.assertIn('o.put("highlightTone", highlightTone.toDouble())', source)
        self.assertIn('o.put("shadowTone", shadowTone.toDouble())', source)
        self.assertIn('obj.optDouble("highlightTone", 0.0)', source)
        self.assertIn('obj.optDouble("shadowTone", 0.0)', source)
        self.assertTrue(source.index("colorMixer.forEach") < source.index("b.putFloat(highlightTone); b.putFloat(shadowTone)"))
        self.assertIn("b.putFloat(highlightTone); b.putFloat(shadowTone)", source)
        jni = (ROOT / "app/src/main/cpp/spektrafilm_android_jni.cpp").read_text()
        layout = (ROOT / "app/src/main/cpp/SpektraAndroidParamsLayout.h").read_text()
        self.assertIn("float highlightTone;", jni)
        self.assertIn("float shadowTone;", jni)
        self.assertIn("p.highlightTone =", jni)
        self.assertIn("p.shadowTone =", jni)
        struct_size = int(source.split("const val STRUCT_SIZE = ", 1)[1].split("\n", 1)[0])
        native_size = int(layout.split("kSpektraAndroidParamsSize = ", 1)[1].split(";", 1)[0])
        self.assertEqual(struct_size, native_size)
        self.assertGreaterEqual(struct_size, 740)


if __name__ == "__main__":
    unittest.main()
