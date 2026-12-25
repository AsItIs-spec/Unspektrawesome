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


def srgb_decode(value):
    return value / 12.92 if value <= 0.04045 else ((value + 0.055) / 1.055) ** 2.4


def srgb_encode(value):
    return 12.92 * value if value <= 0.0031308 else 1.055 * value ** (1 / 2.4) - 0.055


def v3(y, gain, shoulder=0.15, strength=0.90, transition=0.50):
    if gain <= 1 or y <= shoulder:
        return y
    if y >= gain * strength:
        return y / gain
    d = math.log2(gain)
    length = d + math.log2(strength / shoulder)
    q = (length - d - transition) / (length - transition)
    a = 1 - q
    x = math.log2(y / shoulder)
    def primitive(t):
        return t**4 * (t*t - 3*t + 2.5)
    if x < transition:
        h = x - a * transition * primitive(x / transition)
    elif x <= length - transition:
        h = q*x + a*transition/2
    else:
        h = x-d + a*transition*primitive((length-x)/transition)
    return shoulder * 2**h


def reference_placement(xs, response_encoded, gain):
    response = [srgb_decode(x) for x in response_encoded]
    out, previous = [], xs[0]
    for y in xs:
        target = v3(y, gain)
        if y <= 0.22:
            mapped = y
        else:
            mapped = inverse(xs, response, target)
            slope_index = min(len(xs)-1, max(1, next((i for i, r in enumerate(response) if r >= target), len(xs)-1)))
            slope = (response[slope_index]-response[slope_index-1])/(xs[slope_index]-xs[slope_index-1])
            if slope < 1e-5:
                return None
            mapped = min(y, max(target, mapped))
        mapped = max(previous, mapped)
        out.append(mapped)
        previous = mapped
    return out


class DynamicRangePlacementTests(unittest.TestCase):
    def test_direct_linear_v3_target_soft_rolloff_and_hard_clip_fallback(self):
        xs = [32 * i / 4096 for i in range(4097)]
        soft = [srgb_encode(10*(1-math.exp(-x/10))) for x in xs]
        mapping = reference_placement(xs, soft, 4.0)
        self.assertIsNotNone(mapping)
        self.assertTrue(all(a <= b + 1e-9 for a, b in zip(mapping, mapping[1:])))
        for y, mapped in zip(xs, mapping):
            self.assertGreaterEqual(mapped + 1e-8, v3(y, 4.0))
            self.assertLessEqual(mapped, y + 1e-8)
        hard_clip = [srgb_encode(min(1.0, 0.82*x)) for x in xs]
        self.assertIsNone(reference_placement(xs, hard_clip, 4.0))

    def test_kotlin_curve_uses_linear_srgb_decode_direct_v3_target_and_slope_guard(self):
        source = (JAVA / "spektra/DynamicRangeMath.kt").read_text()
        self.assertIn("runningMaximum[index] = maxOf(runningMaximum[index], runningMaximum[index - 1])", source)
        body = source.split("fun compensatedPlacement(", 1)[1].split("\n        }", 1)[0]
        for contract in (
            "fun srgbToLinear(encoded: Double)",
            "val responseLinear = DoubleArray(values.size)",
            "classicV3RecoveredLuminance(y, gain)",
            "slope < 1e-5",
            "solved.coerceIn(target, y)",
            "y <= shoulderStart",
            "return null",
        ):
            self.assertIn(contract, body)
        self.assertIn("finalizeDisplaySdrRgb() applies the sRGB OETF", (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text())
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
        self.assertIsNone(mapping)  # An exact sRGB hard clip cannot be inverted; use baseline V3.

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
        self.assertIn("fallback=baseline_V3 reason=", cache)
        self.assertIn("if (selection.fallback)", cache)
        self.assertIn("srgb_response_fallback", cache)
        self.assertIn("linear_inverse_unavailable", cache)
        self.assertIn("return@synchronized null", cache)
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
        self.assertIn("private const val PLACEMENT_ALGORITHM_VERSION = 4", cache)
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
