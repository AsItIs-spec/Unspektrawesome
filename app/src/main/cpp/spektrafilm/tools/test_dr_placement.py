"""Film-aware DR placement curve and shared preview/capture/export wiring checks."""
from pathlib import Path
import math
import unittest

TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parents[5]
JAVA = ROOT / "app/src/main/java/com/unspektrawesome"
SHADERS = ROOT / "app/src/main/shaders"


def placement(y, gain, w=0.8):
    if gain <= 1.0 or w >= gain:
        return y
    k = min(0.25, 0.5 * w)
    c = 1.0 / (w - k) - 1.0 / (gain - k)
    if y <= k:
        return y
    if y > gain:
        return w
    d = y - k
    return k + d / (1.0 + c * d)


class DynamicRangePlacementTests(unittest.TestCase):
    def test_requested_curve_examples_monotonicity_and_join(self):
        expected_dr400 = {0.25: 0.250, 0.5: 0.430, 1.0: 0.597, 2.0: 0.721, 4.0: 0.800}
        for y, expected in expected_dr400.items():
            self.assertAlmostEqual(expected, placement(y, 4.0), delta=0.001)
        self.assertAlmostEqual(0.638, placement(1.0, 2.0), delta=0.001)
        self.assertAlmostEqual(0.800, placement(2.0, 2.0), delta=0.001)
        self.assertEqual(placement(0.37, 1.0), 0.37)
        previous = -1.0
        for index in range(4001):
            y = 8.0 * index / 4000
            mapped = placement(y, 4.0)
            self.assertTrue(math.isfinite(mapped))
            self.assertGreaterEqual(mapped, previous)
            previous = mapped
        self.assertEqual(placement(0.25, 4.0), 0.25)
        self.assertLess(abs(placement(0.25 + 1e-7, 4.0) - 0.25), 1e-6)

    def test_kotlin_curve_and_response_repair_match_the_spec(self):
        source = (JAVA / "spektra/DynamicRangeMath.kt").read_text()
        self.assertIn("runningMaximum[index] = maxOf(runningMaximum[index], runningMaximum[index - 1])", source)
        for contract in (
            "values.first() + 0.98 * (values.last() - values.first())",
            "crossing.coerceAtLeast(0.25)",
            "minOf(0.25, 0.5 * w)",
            "1.0 / (w - k) - 1.0 / (gain - k)",
            "y > gain -> w",
            "classicV3RecoveredLuminance(y, gain).toFloat()",
        ):
            self.assertIn(contract, source)

    def test_preview_capture_and_saved_jpeg_share_one_shader_application_and_map(self):
        controls = (JAVA / "vulkan/params/RawColorShaderParameters.kt").read_text()
        self.assertIn("val actualGain = if (capture)", controls)
        self.assertIn("metadata.actualRecoveryGain", controls)
        self.assertIn("else math.gainFromPercent(params.dynamicRangePercent)", controls)
        self.assertIn("SpektraCompositeResponseCache.placement(params, actualGain)", controls)
        self.assertIn("responsePlacement.copyInto(controls, destinationOffset = 4)", controls)
        self.assertIn("controls[3] = if (capture) mode.shaderValue.toFloat() else 5f", controls)

        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("val key = cacheKey(neutralParams)", cache)
        self.assertIn("responseKey = key.takeIf { baked != null }", cache)
        self.assertIn("filmExposureEv = params.filmExposureEv + if (params.autoExposure) params.autoExposureEv else 0f", cache)
        exclusions = cache.split("val excludedExact = setOf(", 1)[1].split(")", 1)[0]
        self.assertNotIn('"filmExposureEv"', exclusions)
        self.assertNotIn('"printExposureEv"', exclusions)

        persisted = (JAVA / "preview/PersistedCapture.kt").read_text()
        self.assertIn("withV3ResponseMap(metadata)", persisted)
        self.assertIn("responseMap.forEachIndexed", persisted)
        exporter = (JAVA / "gallery/GalleryProcessingService.kt").read_text()
        self.assertIn("captureAmazeToBitmap(pixels, capture.raw, capture.color", exporter)

        raw = (SHADERS / "raw_color.glsl").read_text()
        self.assertEqual(raw.count("working = drProcessProtectedRGB("), 1)
        dr = (SHADERS / "dynamic_range.glsl").read_text()
        self.assertIn("drClassicV3Placement(y, gain, responseMapAvailable)", dr)
        self.assertIn("return recoveredRGB * (mappedY / y);", dr)  # uniform RGB scale preserves hue


if __name__ == "__main__":
    unittest.main()
