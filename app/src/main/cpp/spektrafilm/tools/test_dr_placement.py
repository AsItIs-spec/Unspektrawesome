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


def reference_placement(xs, response_encoded, gain, highlights=0):
    response = [srgb_decode(x) for x in response_encoded]
    response_max = response[-1]
    shoulder = 0.15
    at_shoulder = interp(xs, response, shoulder)
    ceiling = min(srgb_decode(0.86 + 0.02 * highlights), response_max * 0.98)
    if ceiling <= at_shoulder + max(1e-12, (response_max-response[0]) * 1e-10):
        return None
    shape_stops = max(2.0, math.log2(gain) + 1.0)
    output, previous, previous_target = [], xs[0], at_shoulder
    for y in xs:
        if y <= shoulder:
            mapped = y
        else:
            v3_target = max(shoulder, v3(y, gain))
            stops = max(0.0, math.log2(v3_target / shoulder))
            target = at_shoulder + (ceiling-at_shoulder) * (1-math.exp(-stops/shape_stops))
            target = max(target, math.nextafter(previous_target, math.inf))
            target = min(target, math.nextafter(ceiling, -math.inf))
            if target <= previous_target or target >= response_max:
                return None
            hi = next((i for i, value in enumerate(response) if value >= target), None)
            if hi is None or hi == 0:
                return None
            lo = hi - 1
            delta = response[hi] - response[lo]
            if delta <= max(1e-12, (response_max-response[0]) * 1e-10):
                return None
            slope = delta/(xs[hi]-xs[lo])
            solved = xs[lo] + (target-response[lo])/delta * (xs[hi]-xs[lo])
            mapped = min(y, max(v3(y, gain), solved))
            mapped = min(y, max(mapped, math.nextafter(previous, math.inf)))
            previous_target = target
        if output and mapped <= previous:
            mapped = math.nextafter(previous, math.inf)
        if mapped > y:
            return None
        output.append(mapped)
        previous = mapped
    return output


class DynamicRangePlacementTests(unittest.TestCase):
    def test_log_stops_target_is_reachable_strictly_rising_and_bounded(self):
        xs = [32 * i / 2048 for i in range(2049)]
        profiles = (
            lambda x: 10 * (1-math.exp(-x/10)),
            lambda x: 12 * (x/(x+4))**1.15,
        )
        for profile in profiles:
            encoded = [srgb_encode(profile(x)) for x in xs]
            for gain in (2.0, 2.5, 4.0):
                mapping = reference_placement(xs, encoded, gain)
                self.assertIsNotNone(mapping, f"gain={gain}")
                self.assertTrue(all(a < b for a,b in zip(mapping, mapping[1:])))
                for y, mapped in zip(xs, mapping):
                    self.assertLessEqual(mapped, y + 1e-9)
                    self.assertGreaterEqual(mapped + 1e-9, v3(y,gain))
                for y in (1.0, 2.0, 4.0, 16.0):
                    idx = round(y/32*2048)
                    self.assertGreater(mapping[idx], mapping[idx-1])

    def test_genuine_flat_or_clipped_before_shoulder_uses_baseline(self):
        xs = [32 * i / 2048 for i in range(2049)]
        flat = [srgb_encode(0.3)] * len(xs)
        self.assertIsNone(reference_placement(xs, flat, 4.0))
        clipped = [srgb_encode(min(1.0, x/0.1)) for x in xs]
        self.assertIsNone(reference_placement(xs, clipped, 4.0))

    def test_kotlin_uses_reachable_linear_ceiling_log_stops_and_strict_map_guard(self):
        source = (JAVA / "spektra/DynamicRangeMath.kt").read_text()
        self.assertIn("runningMaximum[index] = maxOf(runningMaximum[index], runningMaximum[index - 1])", source)
        body = source.split("fun compensatedPlacementResult(", 1)[1].split("\n        }", 1)[0]
        for contract in (
            "responseMaximum * 0.98",
            "targetAtShoulder = responseAt(shoulderStart)",
            "val shapeStops = maxOf(2.0, log2(gain) + 1.0)",
            "expm1(-stops / shapeStops)",
            "if (y <= shoulderStart)",
            "Math.nextUp(previousMapped)",
            "classicV3RecoveredLuminance(y, gain)",
            "delta <= maxOf(1e-12, responseRange * 1e-10)",
            "solved.coerceIn(baseline, y)",
        ):
            self.assertIn(contract, body)
        self.assertIn("fun sampleLinearLight(x: Double)", source)
        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("PLACEMENT_ALGORITHM_VERSION = 5", cache)
        self.assertIn("R(x)_linear=", cache)
        self.assertIn("anchors=[${anchors.joinToString", cache)
        self.assertIn("fallback=baseline_V3 reason=", cache)

    def test_capture_panel_disambiguates_disabled_baseline_and_fallback(self):
        panel = (JAVA / "ui/camera/DynamicRangeDiagnosticsPanel.kt").read_text()
        metadata = (JAVA / "capture/CaptureMetadata.kt").read_text()
        for text in (
            "DR disabled by user switch",
            "DR100 baseline — no capture protection required",
            "[DRCurve] fallback reason:",
            "[DRCurve] f(y)/R(f(y)) anchors:",
            "fallback reason: ${dr.v3PlacementFallbackReason",
        ):
            self.assertIn(text, panel)
        self.assertIn("v3PlacementFallbackReason", metadata)
        self.assertIn("v3PlacementAnchors", metadata)

    def test_v3_map_is_pre_film_and_no_output_domain_route_remains(self):
        xs = [32 * i / 4096 for i in range(4097)]
        response = []
        for x in xs:
            linear = min(1.0, max(0.0, x))
            response.append(12.92 * linear if linear <= 0.0031308 else 1.055 * linear ** (1 / 2.4) - 0.055)
        mapping = reference_placement(xs, response, 4.0)
        self.assertIsNotNone(mapping)  # The target ceiling stays below the response's reachable linear maximum.
        self.assertTrue(all(a < b for a, b in zip(mapping, mapping[1:])))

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
        self.assertIn("sRGB_response_fallback", cache)
        self.assertIn("local_response_flat", math_source)
        self.assertIn("sRGB_response_fallback", cache)
        for diagnostic in ("R(x)_linear=", "x_at_R_fraction_of_max=", "f(y)=", "R(f(y))_linear=", "anchors=[", "DRCurve"):
            self.assertIn(diagnostic, cache)

    def test_preview_capture_and_saved_jpeg_share_one_map(self):
        renderer = (JAVA / "vulkan/VulkanRenderer.kt").read_text()
        controls = (JAVA / "vulkan/params/RawColorShaderParameters.kt").read_text()
        self.assertIn("val actualGain = if (capture)", controls)
        self.assertIn("metadata.actualRecoveryGain", controls)
        self.assertIn("else math.gainFromPercent(params.dynamicRangePercent)", controls)
        self.assertEqual(controls.count("SpektraCompositeResponseCache\n                .placementDecision(params, actualGain)"), 1)
        self.assertIn("controls[2] = 1f", controls)
        self.assertIn("responsePlacement.copyInto(controls, destinationOffset = 4)", controls)

        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("private const val PLACEMENT_ALGORITHM_VERSION = 5", cache)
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
