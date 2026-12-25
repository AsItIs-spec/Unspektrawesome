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
    response_linear = [srgb_decode(x) for x in response_encoded]
    response_max = response_linear[-1]
    shoulder = 0.15
    at_shoulder = interp(xs, response_encoded, shoulder)
    ceiling = response_encoded[-1] * min(0.995, max(0.965, 0.98 + 0.005 * highlights))
    encoded_range = response_encoded[-1] - response_encoded[0]
    if ceiling <= at_shoulder + max(1e-12, encoded_range * 1e-10):
        return None
    flat_epsilon = max(1e-12, response_max * 1e-10)
    tail_start = len(response_linear) - 1
    while tail_start > 0 and response_max - response_linear[tail_start - 1] <= flat_epsilon:
        tail_start -= 1
    if len(response_linear) - tail_start >= max(16, len(response_linear) // 32) and xs[tail_start] <= gain:
        return None

    maximum_stops = math.log2(xs[-1] / shoulder)
    recovery_end_stops = min(maximum_stops, max(1e-6, math.log2(max(gain * 0.90, shoulder * 1.0001) / shoulder)))
    bright_tail_fraction = 0.02
    output, previous, previous_target = [], xs[0], at_shoulder
    for y in xs:
        if y <= shoulder:
            mapped = y
        else:
            stops = max(0.0, math.log2(y / shoulder))
            if stops <= recovery_end_stops:
                rise = (1.0 - bright_tail_fraction) * stops / recovery_end_stops
            else:
                rise = (1.0 - bright_tail_fraction) + bright_tail_fraction * (
                    (stops - recovery_end_stops) / max(1e-9, maximum_stops - recovery_end_stops))
            rise = min(1.0, max(0.0, rise))
            target = at_shoulder + (ceiling - at_shoulder) * rise
            target = max(target, math.nextafter(previous_target, math.inf))
            target = min(target, math.nextafter(ceiling, -math.inf))
            if target <= previous_target or target >= response_encoded[-1]:
                return None
            hi = next((i for i, value in enumerate(response_encoded) if value >= target), None)
            if hi is None or hi == 0:
                return None
            lo = hi - 1
            delta = response_encoded[hi] - response_encoded[lo]
            if delta <= max(1e-12, encoded_range * 1e-10):
                return None
            solved = xs[lo] + (target - response_encoded[lo]) / delta * (xs[hi] - xs[lo])
            baseline = v3(y, gain)
            if target >= interp(xs, response_encoded, baseline):
                solved = max(solved, baseline)
            mapped = min(y, max(solved, math.nextafter(previous, math.inf)))
            previous_target = target
        if output and mapped <= previous:
            mapped = math.nextafter(previous, math.inf)
        if mapped > y:
            return None
        output.append(mapped)
        previous = mapped
    return output


class DynamicRangePlacementTests(unittest.TestCase):
    def test_encoded_targets_are_linear_in_stops_and_bounded(self):
        xs = [32 * i / 2048 for i in range(2049)]
        maximum = srgb_decode(0.918)
        profiles = (
            lambda x: maximum * (1-math.exp(-x/10)),
            lambda x: maximum * (x/(x+4))**1.15,
        )
        for profile in profiles:
            encoded = [srgb_encode(profile(x)) for x in xs]
            for gain in (2.0, 2.5, 4.0):
                mapping = reference_placement(xs, encoded, gain)
                self.assertIsNotNone(mapping, f"gain={gain}")
                self.assertTrue(all(a < b for a,b in zip(mapping, mapping[1:])))
                for y, mapped in zip(xs, mapping):
                    self.assertLessEqual(mapped, y + 1e-9)
                self.assertTrue(any(abs(mapped - v3(y, gain)) > 0.02 for y, mapped in zip(xs, mapping)))
                for y in (1.0, 2.0, 4.0, 16.0):
                    idx = round(y/32*2048)
                    self.assertGreater(mapping[idx], mapping[idx-1])

    def test_bright_map_is_not_baseline_v3_and_response_approaches_reachable_white(self):
        xs = [32 * i / 2048 for i in range(2049)]
        maximum = srgb_decode(0.918)
        encoded = [srgb_encode(maximum * (1 - math.exp(-x / 6))) for x in xs]
        mapping = reference_placement(xs, encoded, 4.0)
        self.assertIsNotNone(mapping)
        outputs = []
        for y in (2.0, 4.0, 8.0, 16.0):
            idx = round(y / 32 * 2048)
            mapped = mapping[idx]
            self.assertGreater(abs(mapped - v3(xs[idx], 4.0)), 0.02, f"no-op at y={y}")
            self.assertLessEqual(mapped, xs[idx])
            outputs.append(interp(xs, encoded, mapped))
        self.assertTrue(all(a < b for a, b in zip(outputs, outputs[1:])))
        ceiling = encoded[-1] * 0.98
        self.assertLess(ceiling - outputs[-1], ceiling - outputs[0])

    def test_highlights_shift_the_white_point_relative_to_response_maximum(self):
        xs = [32 * i / 2048 for i in range(2049)]
        maximum = srgb_decode(0.918)
        encoded = [srgb_encode(maximum * (1 - math.exp(-x / 6))) for x in xs]
        endpoint_outputs = []
        at_shoulder = interp(xs, encoded, 0.15)
        stops = math.log2(v3(32.0, 4.0) / 0.15)
        rise = min(1.0, stops / 3.0)
        for highlights in (-3, 0, 3):
            mapping = reference_placement(xs, encoded, 4.0, highlights)
            self.assertIsNotNone(mapping)
            output = interp(xs, encoded, mapping[-1])
            endpoint_outputs.append(output)
            fraction = min(0.995, max(0.965, 0.98 + 0.005 * highlights))
            expected = at_shoulder + (encoded[-1] * fraction - at_shoulder) * rise
            self.assertAlmostEqual(expected, output, delta=0.002)
        self.assertTrue(all(a < b for a, b in zip(endpoint_outputs, endpoint_outputs[1:])))

    def test_genuine_flat_or_clipped_before_shoulder_uses_baseline(self):
        xs = [32 * i / 2048 for i in range(2049)]
        flat = [srgb_encode(0.3)] * len(xs)
        self.assertIsNone(reference_placement(xs, flat, 4.0))
        clipped = [srgb_encode(min(1.0, x/0.1)) for x in xs]
        self.assertIsNone(reference_placement(xs, clipped, 4.0))

    def test_kotlin_uses_reachable_encoded_ceiling_stops_and_strict_map_guard(self):
        source = (JAVA / "spektra/DynamicRangeMath.kt").read_text()
        self.assertIn("runningMaximum[index] = maxOf(runningMaximum[index], runningMaximum[index - 1])", source)
        body = source.split("fun compensatedPlacementResult(", 1)[1].split("\n        }", 1)[0]
        for contract in (
            "val reachableFraction = (0.98 + 0.005 * dynamicRangeHighlights).coerceIn(0.965, 0.995)",
            "val responseEncoded = values.copyOf()",
            "val reachableCeiling = responseEncoded.last() * reachableFraction",
            "targetAtShoulder = responseAtEncoded(shoulderStart)",
            "val maximumStops = log2(maximum / shoulderStart)",
            "val recoveryEndStops = log2(maxOf(gain * CLASSIC_DR_V3_SHOULDER_STRENGTH, shoulderStart * 1.0001)",
            "val brightTailFraction = 0.02",
            "(1.0 - brightTailFraction) * stops / recoveryEndStops",
            "responseEncoded[middle] < target", 
            "if (y <= shoulderStart)",
            "Math.nextUp(previousMapped)",
            "classicV3RecoveredLuminance(y, gain)",
            "encodedDelta <= maxOf(1e-12, encodedRange * 1e-10)",
            "if (target >= responseAtEncoded(baseline)) maxOf(solved, baseline) else solved",
        ):
            self.assertIn(contract, body)
        self.assertIn("fun sampleLinearLight(x: Double)", source)
        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("PLACEMENT_ALGORITHM_VERSION = 8", cache)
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
            "[DRCurve] f(y)/R(f(y))_linear anchors:",
            "fallback reason: ${dr.v3PlacementFallbackReason",
        ):
            self.assertIn(text, panel)
        self.assertIn("v3PlacementFallbackReason", metadata)
        self.assertIn("v3PlacementAnchors", metadata)

    def test_v3_map_is_pre_film_and_no_output_domain_route_remains(self):
        xs = [32 * i / 4096 for i in range(4097)]
        response = []
        maximum = srgb_decode(0.918)
        for x in xs:
            linear = maximum * (1.0 - math.exp(-x / 6.0))
            response.append(srgb_encode(linear))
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

        capture_controller = (JAVA / "preview/RawVulkanPreviewController.kt").read_text()
        self.assertIn("paramsForRender(state.params, drGain)", capture_controller)
        self.assertIn("paramsForRender(request.snapshot.params, drControls[0].toDouble())", capture_controller)
        raw_editor = (JAVA / "gallery/RawSourcePreview.kt").read_text()
        self.assertIn("paramsForRender(params, params.drRecoveryGain.toDouble())", raw_editor)

        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("private const val PLACEMENT_ALGORITHM_VERSION = 8", cache)
        self.assertIn("$PLACEMENT_ALGORITHM_VERSION:${selection.key}", cache)
        self.assertIn(":$highlights:${params.drHighlightRolloff}", cache)
        self.assertIn("paramsForRender(params: SpektraFilmParams, gain: Double)", cache)
        self.assertIn("drHighlightRolloff=${params.drHighlightRolloff}", cache)
        self.assertIn("dynamicRangeHighlights=${params.dynamicRangeHighlights.coerceIn(-3, 3)}", cache)
        self.assertIn("val key = cacheKey(neutralParams)", cache)
        self.assertIn("responseKey = key.takeIf { result.lut != null }", cache)
        self.assertIn("filmExposureEv = params.filmExposureEv + if (params.autoExposure) params.autoExposureEv else 0f", cache)
        exclusions = cache.split("val excludedExact = setOf(", 1)[1].split(")", 1)[0]
        self.assertNotIn('"filmExposureEv"', exclusions)
        self.assertNotIn('"printExposureEv"', exclusions)
        self.assertIn("drRecoveryGain = gain.toFloat()", cache)
        self.assertIn("val calibrationParams = baseParams.copy(drHighlightRolloff = 0f, drHighlightWhite = 1f)", cache)
        self.assertIn("drHighlightWhite = toneWhiteEncoded", cache)
        self.assertIn("val neutralParams = baseParams.copy(drHighlightWhite = toneWhiteEncoded)", cache)
        exporter = (JAVA / "gallery/DrComparisonExporter.kt").read_text()
        self.assertIn("Classic-DR-V4-Fuji-Tone", exporter)
        self.assertIn("ReportMode.V4", exporter)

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
