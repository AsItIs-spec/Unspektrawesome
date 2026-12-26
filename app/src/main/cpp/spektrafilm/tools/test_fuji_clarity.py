import math
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[6]


def clarity(luma, blurred, value):
    adjusted = luma + 0.09 * value * (luma - blurred) * 4.0 * luma * (1.0 - luma)
    return max(adjusted, 0.0)


class FujiClarityTest(unittest.TestCase):
    def test_math_anchors_and_zero_bypass(self):
        for value in range(-5, 6):
            for anchor in (0.0, 1.0):
                self.assertAlmostEqual(clarity(anchor, 0.37, value), anchor, places=14)
        for luma in (0.0, 0.03, 0.2, 0.5, 0.8, 0.97, 1.0):
            self.assertEqual(clarity(luma, 0.41, 0), luma)
        self.assertAlmostEqual(clarity(0.5, 0.2, 5), 0.5 + 0.09 * 5 * 0.3 * 4.0 * 0.5 * 0.5)

    def test_adjusted_luma_never_goes_negative(self):
        for value in range(-5, 6):
            for luma_step in range(101):
                luma = luma_step / 100.0
                for blurred_step in range(101):
                    blurred = blurred_step / 100.0
                    self.assertGreaterEqual(clarity(luma, blurred, value), 0.0)

    def test_control_persistence_ui_and_native_layout(self):
        params = (ROOT / "app/src/main/java/com/unspektrawesome/spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val clarity: Int = 0", params)
        self.assertIn("require(clarity in -5..5)", params)
        self.assertIn('o.put("clarity", clarity)', params)
        self.assertIn('clarity = obj.optInt("clarity", 0).coerceIn(-5, 5)', params)
        self.assertIn("b.putInt(sharpness); b.putInt(clarity)", params)
        jni = (ROOT / "app/src/main/cpp/spektrafilm_android_jni.cpp").read_text()
        self.assertIn("int32_t clarity;", jni)
        self.assertIn("p.clarity = std::clamp(in.clarity, -5, 5)", jni)
        native = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraParameters.h").read_text()
        self.assertIn("int32_t clarity = 0;", native)
        ui = (ROOT / "app/src/main/java/com/unspektrawesome/ui/camera/SpektraToneCurve.kt").read_text()
        self.assertIn('ToneCurveRow("Clarity", params.clarity.toFloat()', ui)
        self.assertIn("Saved JPEGs and redevelopment only; the live preview is unchanged.", ui)

    def test_large_edge_aware_blur_runs_only_for_saved_output(self):
        shader = (ROOT / "app/src/main/cpp/spektrafilm/shaders/SpektraScannerPost.comp").read_text()
        self.assertIn("params.operation == kOpClarityBlurX || params.operation == kOpClarityBlurY", shader)
        self.assertIn("float longEdge = float(max(params.fullWidth, params.fullHeight))", shader)
        self.assertIn("longEdge * 0.02 / 3.0", shader)
        self.assertIn("const float rangeSigma = 0.08", shader)
        self.assertIn("max(luma + 0.09 * clarity * (luma - blurredLuma) * 4.0 * luma * (1.0 - luma), 0.0)", shader)
        self.assertNotIn("0.06 * clarity *", shader)
        renderer = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("params.clarity != 0 && !previewOptimizations && finalPostProcessPath", renderer)
        self.assertIn("kScannerPostOpClarityBlurX = 9u", renderer)
        self.assertIn("kScannerPostOpClarityBlurY = 10u", renderer)
        self.assertIn("SPEKTRA_CLARITY_OFFSET", renderer)
        self.assertIn("scannerPostPath = printGlarePath || scannerBlurPath || scannerUnsharpPath || clarityPath", renderer)
        self.assertIn("!previewOptimizations && params.clarity != 0", renderer)
        self.assertIn("estimateVulkanTileOverlap(params, radius(false), radius(true)", renderer)


if __name__ == "__main__":
    unittest.main()
