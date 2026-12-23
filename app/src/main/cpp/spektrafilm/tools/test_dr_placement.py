"""Film/print response placement checks and shared preview/capture wiring checks."""
from pathlib import Path
import math
import unittest

TOOLS = Path(__file__).resolve().parent
ROOT = TOOLS.parents[5]
JAVA = ROOT / "app/src/main/java/com/unspektrawesome"
SHADERS = ROOT / "app/src/main/shaders"


def interp(xs, ys, x):
    x = min(xs[-1], max(xs[0], x))
    position = (x - xs[0]) / (xs[-1] - xs[0]) * (len(xs) - 1)
    lo = min(int(position), len(xs) - 2)
    return ys[lo] + (ys[lo + 1] - ys[lo]) * (position - lo)


def inverse(xs, ys, target):
    if target <= ys[0]:
        return xs[0]
    if target >= ys[-1]:
        return xs[-1]
    hi = next(i for i, value in enumerate(ys) if value >= target)
    lo = hi - 1
    if ys[hi] <= ys[lo]:
        return xs[lo]
    return xs[lo] + (target - ys[lo]) / (ys[hi] - ys[lo]) * (xs[hi] - xs[lo])


def reference_placement(xs, response, gain):
    target_white = min(0.86, response[-1])
    if gain <= 1 or interp(xs, response, gain) <= target_white:
        return list(xs)
    k = min(0.25, inverse(xs, response, 0.55))
    rk = interp(xs, response, k)
    if k <= xs[0] or gain <= k or target_white <= rk:
        return list(xs)
    log_range = math.log(gain / k)
    out, previous = [], xs[0]
    for y in xs:
        if y <= k:
            mapped = y
        else:
            recovered = min(y, gain)
            u = min(1.0, max(0.0, math.log(recovered / k) / log_range))
            target = rk + (target_white - rk) * u
            mapped = min(y, inverse(xs, response, target))
        mapped = max(previous, mapped)
        out.append(mapped)
        previous = mapped
    return out


class DynamicRangePlacementTests(unittest.TestCase):
    def test_logarithmic_target_anchor_values_at_dr400(self):
        xs = [32 * i / 3200 for i in range(3201)]
        knee = 0.23
        response = [0.55 * x / knee if x <= knee else min(1.4, 0.55 + 0.22 * (x - knee)) for x in xs]
        mapping = reference_placement(xs, response, 4.0)
        for y, target in ((1.0, 0.710), (2.0, 0.785), (4.0, 0.860)):
            mapped = interp(xs, mapping, y)
            self.assertAlmostEqual(target, interp(xs, response, mapped), delta=0.001)
        self.assertTrue(all(a <= b + 1e-9 for a, b in zip(mapping, mapping[1:])))

    def test_soft_contrasty_and_early_clipping_responses_reach_target(self):
        profiles = (
            lambda x: 1 - math.exp(-1.5 * x),
            lambda x: (x / (x + 0.08)) ** 1.35,
            lambda x: min(0.96, x * 0.82),
        )
        xs = [32 * i / 4096 for i in range(4097)]
        for profile in profiles:
            response = [profile(x) for x in xs]
            for gain in (2.0, 4.0):
                mapping = reference_placement(xs, response, gain)
                target = min(0.86, response[-1])
                mapped_gain = mapping[round(gain / 32 * 4096)]
                if interp(xs, response, gain) > target:
                    self.assertAlmostEqual(target, interp(xs, response, mapped_gain), delta=0.01)
                k = min(0.25, inverse(xs, response, 0.55))
                for y, mapped in zip(xs, mapping):
                    self.assertGreaterEqual(mapped + 1e-10, mapping[max(0, round(y / 32 * 4096) - 1)])
                    self.assertLessEqual(mapped, y + 1e-9)
                    if y <= k:
                        self.assertAlmostEqual(y, mapped, delta=1e-9)
                self.assertLess(abs(mapping[round(k / 32 * 4096) + 1] - k), 0.02)
            identity = reference_placement(xs, response, 1.0)
            self.assertEqual(identity, xs)

    def test_kotlin_curve_uses_inverse_response_log_targets_and_monotone_fallback(self):
        source = (JAVA / "spektra/DynamicRangeMath.kt").read_text()
        self.assertIn("runningMaximum[index] = maxOf(runningMaximum[index], runningMaximum[index - 1])", source)
        body = source.split("fun compensatedPlacement(", 1)[1].split("\n        }", 1)[0]
        for contract in (
            "minOf(0.86 + 0.02 * dynamicRangeHighlights, values.last())",
            "inverseResponse(0.55)",
            "responseAt(gain) <= targetWhite",
            "kotlin.math.ln(gain / k)",
            "kotlin.math.ln(recovered / k) / logRange",
            "responseK + (targetWhite - responseK) * u",
            "minOf(y, inverseResponse(target))",
            ".coerceAtLeast(previous)",
            "classicV3RecoveredLuminance(y, gain).toFloat()",
        ):
            self.assertIn(contract, body)
        self.assertIn("finalizeDisplaySdrRgb() applies the sRGB OETF", body)
        camera_contract = (JAVA / "spektra/SpektraCameraContract.kt").read_text()
        self.assertIn("const val OUTPUT_SRGB = 17", camera_contract)
        self.assertIn("outputColorSpace = OUTPUT_SRGB", camera_contract)

    def test_v3_map_is_pre_film_and_no_output_domain_route_remains(self):
        xs = [32 * i / 4096 for i in range(4097)]
        response = []
        for x in xs:
            linear = min(1.0, max(0.0, x))
            response.append(12.92 * linear if linear <= 0.0031308 else 1.055 * linear ** (1 / 2.4) - 0.055)
        mapping = reference_placement(xs, response, 4.0)
        mapped_white = interp(xs, mapping, 4.0)
        encoded_white = 12.92 * mapped_white if mapped_white <= 0.0031308 else 1.055 * mapped_white ** (1 / 2.4) - 0.055
        self.assertAlmostEqual(encoded_white, 0.86, delta=0.002)
        self.assertTrue(all(a <= b + 1e-9 for a, b in zip(mapping, mapping[1:])))

        renderer = (JAVA / "vulkan/VulkanRenderer.kt").read_text()
        self.assertIn("nativeCaptureAmaze(current, null, packedRawBytes, rawParameters, rawColorParameters", renderer)
        self.assertIn("geometryParameters, spektraFilmParameters, lensShadingMap", renderer)
        self.assertNotIn("copyFilmParametersWithRecovery", renderer)
        self.assertNotIn("PostFilmDynamicRange", renderer)
        self.assertFalse((JAVA / "vulkan/PostFilmDynamicRange.kt").exists())
        math_source = (JAVA / "spektra/DynamicRangeMath.kt").read_text()
        self.assertNotIn("compensatedOutputPlacement", math_source)
        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertNotIn("postFilm", cache)
        self.assertIn("fallback=sRGB reason=", cache)
        for diagnostic in ("R(x)=", "x_at_R_fraction_of_max=", "f(y)=", "R(f(y))=", "DRCurve"):
            self.assertIn(diagnostic, cache)

    def test_preview_capture_and_saved_jpeg_share_one_map(self):
        renderer = (JAVA / "vulkan/VulkanRenderer.kt").read_text()
        controls = (JAVA / "vulkan/params/RawColorShaderParameters.kt").read_text()
        self.assertIn("val actualGain = if (capture)", controls)
        self.assertIn("metadata.actualRecoveryGain", controls)
        self.assertIn("else math.gainFromPercent(params.dynamicRangePercent)", controls)
        self.assertEqual(controls.count("SpektraCompositeResponseCache.placement(params, actualGain)"), 1)
        self.assertIn("controls[2] = 1f", controls)
        self.assertIn("responsePlacement.copyInto(controls, destinationOffset = 4)", controls)

        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("private const val PLACEMENT_ALGORITHM_VERSION = 3", cache)
        self.assertIn("$PLACEMENT_ALGORITHM_VERSION:${selection.key}", cache)
        self.assertIn(":$highlights\"", cache)
        self.assertIn("dynamicRangeHighlights=${params.dynamicRangeHighlights.coerceIn(-3, 3)}", cache)
        self.assertIn("val key = cacheKey(neutralParams)", cache)
        self.assertIn("responseKey = key.takeIf { result.lut != null }", cache)
        self.assertIn("filmExposureEv = params.filmExposureEv + if (params.autoExposure) params.autoExposureEv else 0f", cache)
        exclusions = cache.split("val excludedExact = setOf(", 1)[1].split(")", 1)[0]
        self.assertNotIn('"filmExposureEv"', exclusions)
        self.assertNotIn('"printExposureEv"', exclusions)

        capture_controller = (JAVA / "preview/RawVulkanPreviewController.kt").read_text()
        self.assertIn("val shaderDrMode = drControls[3].toInt()", capture_controller)
        self.assertIn("processingMode = shaderDrMode", capture_controller)
        self.assertIn("dynamicRangeProcessingMode = shaderDrMode", capture_controller)
        self.assertIn("drControls = drControls", capture_controller)

        persisted = (JAVA / "preview/PersistedCapture.kt").read_text()
        self.assertIn("val alignedMetadata = metadata.withShaderDrControls(color)", persisted)
        self.assertIn("withV3ResponseMap(alignedMetadata)", persisted)
        self.assertIn("val finalMetadata = alignedMetadata.withShaderDrControls(restoredColor)", persisted)
        self.assertIn("dr.copy(processingMode = shaderMode, drControls = controls)", persisted)
        self.assertIn("dynamicRangeProcessingMode = shaderMode", persisted)
        self.assertIn("SpektraCompositeResponseCache.placement(\n                effectiveParams, dr.actualRecoveryGain,", persisted)
        self.assertIn("putFloat(offset + 8, 1f)", persisted)
        self.assertIn("normalizeV3ResponseMapMarker()", persisted)
        self.assertIn("marker != 0f && marker != 1f", persisted)
        self.assertNotIn("PostFilm", persisted)
        self.assertNotIn("postFilm", persisted)
        exporter = (JAVA / "gallery/GalleryProcessingService.kt").read_text()
        self.assertIn("captureAmazeToBitmap(pixels, capture.raw, capture.color", exporter)
        raw = (SHADERS / "raw_color.glsl").read_text()
        self.assertEqual(raw.count("working = drProcessProtectedRGB("), 1)
        dr = (SHADERS / "dynamic_range.glsl").read_text()
        self.assertIn("drClassicV3Placement(y, gain, responseMapAvailable)", dr)
        self.assertIn("return recoveredRGB * (mappedY / y);", dr)
        placement = dr.split("float drClassicV3Placement(", 1)[1].split("\n}\n", 1)[0]
        self.assertIn("if (responseMapAvailable <= 0.5) return drClassicV3Baseline(y, gain);", placement)
        self.assertIn("float fraction = position - float(index);", placement)
        self.assertIn("return clamp(mix(first, second, fraction), 0.0, y);", placement)
        self.assertNotIn("baseline, y", placement)
        self.assertNotIn("y <= DR_CLASSIC_V3_SHOULDER_START", placement)


if __name__ == "__main__":
    unittest.main()
