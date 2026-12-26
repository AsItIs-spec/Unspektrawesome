import math
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[6]


def shadow(v, amount):
    if v >= .5:
        return v
    coefficient = 0.45 if amount < 0 else 0.15
    return v - coefficient * amount * v * (1.0 - 2.0 * v) ** 2


def highlight(v, amount):
    if v < .5:
        return v
    t = 1.0 - v
    coefficient = 0.45 if amount < 0 else 0.15
    return v + coefficient * amount * t * (1.0 - 2.0 * t) ** 2


def dr_shoulder(v, white, slope=.4):
    t = .4
    if v < t:
        return v
    if v <= white:
        u = max(0.0, min(1.0, (v - t) / (white - t)))
        h = (slope - 1.0) * u**3 + (1.0 - slope) * u**2 + u
        return t + (white - t) * h
    return white + slope * (v - white)


class FujiToneTest(unittest.TestCase):
    def test_reference_values(self):
        self.assertAlmostEqual(shadow(.15, 4), .106, places=3)
        self.assertAlmostEqual(shadow(.15, -2), .21615, places=5)
        self.assertAlmostEqual(highlight(.85, 4), .894, places=3)
        self.assertAlmostEqual(highlight(.85, -2), .78385, places=5)

    def test_anchor_points_are_fixed(self):
        for amount in (-2, -1.5, 0, 0.5, 2, 4):
            for value in (0.0, 0.5, 1.0):
                self.assertEqual(shadow(value, amount), value)
                self.assertEqual(highlight(value, amount), value)

    def test_measured_xt30ii_negative_two_curves(self):
        shadow_anchors = ((0.0700, 0.1137), (0.1458, 0.2118), (0.2303, 0.2824), (0.3586, 0.3765))
        highlight_anchors = ((0.6274, 0.5984), (0.7603, 0.7059), (0.8601, 0.7906), (0.9481, 0.8886))
        for actual, measured in shadow_anchors:
            self.assertAlmostEqual(shadow(actual, -2), measured, delta=0.01)
        for index, (actual, measured) in enumerate(highlight_anchors):
            # The highest measured anchor differs by about six 8-bit codes; the rest are within ~0.01.
            tolerance = 0.025 if index == len(highlight_anchors) - 1 else 0.01
            self.assertAlmostEqual(highlight(actual, -2), measured, delta=tolerance)

    def test_zero_amount_has_unit_input_slope_on_both_curve_branches(self):
        eps = 1e-6
        for fn in (shadow, highlight):
            for value in (0.25, 0.5, 0.75):
                slope = (fn(value + eps, 0.0) - fn(value - eps, 0.0)) / (2.0 * eps)
                self.assertAlmostEqual(slope, 1.0, delta=1e-9)

    def test_monotonic_for_all_allowed_settings(self):
        settings = [(-2.0 + i * .5) for i in range(13)]
        for amount in settings:
            for fn, lo, hi in ((shadow, 0.0, .5), (highlight, .5, 1.0)):
                values = [fn(lo + (hi - lo) * i / 1000.0, amount) for i in range(1001)]
                self.assertTrue(all(math.isfinite(v) for v in values))
                self.assertTrue(all(a < b for a, b in zip(values, values[1:])))

    def test_film_white_shoulder_is_endpoint_bounded_c1_and_invertible(self):
        white = .918
        self.assertEqual(.39, dr_shoulder(.39, white))
        self.assertAlmostEqual(white, dr_shoulder(white, white), places=12)
        self.assertAlmostEqual(white + .4 * (1.0 - white), dr_shoulder(1.0, white), places=12)
        eps = 1e-6
        left = (dr_shoulder(.4, white) - dr_shoulder(.4 - eps, white)) / eps
        right = (dr_shoulder(.4 + eps, white) - dr_shoulder(.4, white)) / eps
        self.assertAlmostEqual(1.0, left, delta=2e-5)
        self.assertAlmostEqual(1.0, right, delta=2e-5)
        left = (dr_shoulder(white, white) - dr_shoulder(white - eps, white)) / eps
        right = (dr_shoulder(white + eps, white) - dr_shoulder(white, white)) / eps
        self.assertAlmostEqual(.4, left, delta=2e-5)
        self.assertAlmostEqual(.4, right, delta=2e-5)
        values = [dr_shoulder(i / 10000, white) for i in range(10001)]
        self.assertTrue(all(a < b for a, b in zip(values, values[1:])))
        shader = (ROOT / "app/src/main/cpp/spektrafilm/shaders/SpektraFujiTone.glsl").read_text()
        self.assertIn("(s - 1.0) * u * u * u + (1.0 - s) * u * u + u", shader)
        self.assertIn("white + s * (value - white)", shader)
        self.assertIn("if (!(gain > 1.0) || !(rolloff > 0.0)", shader)
        self.assertIn("mix(luminancePreserving, perChannel, rolloff)", shader)
        config = (ROOT / "app/src/main/cpp/spektrafilm/shaders/SpektraFourStageLutConfig.h").read_text()
        for offset in ("SPEKTRA_DR_RECOVERY_GAIN_OFFSET", "SPEKTRA_DR_HIGHLIGHT_ROLLOFF_OFFSET", "SPEKTRA_DR_HIGHLIGHT_WHITE_OFFSET"):
            self.assertIn(offset, config)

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
            self.assertEqual(1, shader.count("vec3 finalizeOutputRgb(vec3 rgb) {"), f"duplicate finalize overload in {name}")
            self.assertLess(shader.index("applyFujiTone(rgb)"), shader.index("applyColorDensity(rgb)"))
        renderer = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("params.drRecoveryGain > 1.0f && params.drHighlightRolloff > 0.0f", renderer)
        self.assertIn("!drToneRequiresFinalize", renderer)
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
        self.assertIn("val drRecoveryGain: Float = 1f", source)
        self.assertIn("val drHighlightRolloff: Float = 0f", source)
        self.assertIn('o.put("drHighlightRolloff", drHighlightRolloff.toDouble())', source)
        self.assertIn('obj.optDouble("drHighlightRolloff", 0.0)', source)
        self.assertIn("b.putFloat(drRecoveryGain); b.putFloat(drHighlightRolloff); b.putFloat(drHighlightWhite)", source)
        self.assertEqual(764, struct_size)
        self.assertGreaterEqual(struct_size, 740)
        self.assertIn("float drRecoveryGain;", jni)
        self.assertIn("float drHighlightRolloff;", jni)
        self.assertIn("p.drHighlightRolloff =", jni)
        self.assertIn("p.drRecoveryGain =", jni)
        self.assertIn("float drHighlightRolloff = 0.0f;", (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraParameters.h").read_text())
        renderer = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("SPEKTRA_DR_RECOVERY_GAIN_OFFSET", renderer)
        self.assertIn("SPEKTRA_DR_HIGHLIGHT_ROLLOFF_OFFSET", renderer)
        self.assertIn("SPEKTRA_DR_HIGHLIGHT_WHITE_OFFSET", renderer)
        lut_key = (ROOT / "app/src/main/cpp/spektrafilm/src/SpektraColorLutKey.h").read_text()
        self.assertNotIn("drRecoveryGain", lut_key)
        self.assertNotIn("drHighlightRolloff", lut_key)


if __name__ == "__main__":
    unittest.main()
