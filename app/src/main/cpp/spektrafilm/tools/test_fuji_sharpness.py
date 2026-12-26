import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[6]


def amount(current_amount, sharpness):
    return max(0.0, current_amount + 0.22 * sharpness)


class FujiSharpnessTest(unittest.TestCase):
    def test_amount_formula_and_neutral_preservation(self):
        for n in range(-4, 5):
            self.assertAlmostEqual(amount(0.7, n), max(0.0, 0.7 + 0.22 * n))
        self.assertEqual(amount(0.7, 0), 0.7)
        self.assertEqual(amount(0.7, -4), 0.0)
        self.assertEqual(amount(0.7, 4), 1.58)
        self.assertEqual(amount(0.2, -4), 0.0)
        self.assertEqual(amount(0.0, 4), 0.88)

    def test_round_trip_defaults_and_renderer_transport(self):
        params = (ROOT / "app/src/main/java/com/unspektrawesome/spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val sharpness: Int = 0", params)
        self.assertIn("require(sharpness in -4..4)", params)
        self.assertIn('o.put("sharpness", sharpness)', params)
        self.assertIn('sharpness = obj.optInt("sharpness", 0).coerceIn(-4, 4)', params)
        self.assertIn("b.putInt(sharpness)", params)
        jni = (ROOT / "app/src/main/cpp/spektrafilm_android_jni.cpp").read_text()
        self.assertIn("int32_t sharpness;", jni)
        self.assertIn("p.sharpness = std::clamp(in.sharpness, -4, 4)", jni)
        native = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraParameters.h").read_text()
        self.assertIn("int32_t sharpness = 0;", native)

    def test_unsharp_pass_reuses_existing_base_amount_and_radius(self):
        renderer = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        renderer_formula = "params.scannerUnsharpAmount + 0.22f * static_cast<float>(std::clamp(params.sharpness, -4, 4))"
        self.assertEqual(renderer.count(renderer_formula), 2)
        self.assertNotIn("params.scannerUnsharpAmount + 0.15f * static_cast<float>(std::clamp(params.sharpness, -4, 4))", renderer)
        shader = (ROOT / "app/src/main/cpp/spektrafilm/shaders/SpektraScannerPost.comp").read_text()
        self.assertIn("f(kFrameScannerUnsharpAmount) + 0.22 * f(kFrameSharpness)", shader)
        self.assertNotIn("f(kFrameScannerUnsharpAmount) + 0.15 * f(kFrameSharpness)", shader)
        self.assertIn("f(kFrameScannerUnsharpSigmaPx) > 0.0 && unsharpAmount > 0.0", shader)
        self.assertIn("sourceLuma + unsharpAmount * (sourceLuma - blurredLuma)", shader)
        self.assertIn("Keep the existing scanner Unsharp Amount behavior byte-for-byte when Sharpness is neutral.", shader)
        self.assertIn("SPEKTRA_SHARPNESS_OFFSET", shader)
        ui = (ROOT / "app/src/main/java/com/unspektrawesome/ui/camera/SpektraToneCurve.kt").read_text()
        self.assertIn('ToneCurveRow("Sharpness", params.sharpness.toFloat()', ui)
        self.assertIn('String.format(Locale.ROOT, "%+d", params.sharpness)', ui)


if __name__ == "__main__":
    unittest.main()
