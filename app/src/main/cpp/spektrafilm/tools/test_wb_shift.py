"""Independent creative RAW WB Shift numerical and wiring checks."""
import math
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[6]
JAVA = ROOT / "app/src/main/java/com/unspektrawesome"
CPP = ROOT / "app/src/main/cpp"
SHADERS = ROOT / "app/src/main/shaders"


class WhiteBalanceShiftTests(unittest.TestCase):
    @staticmethod
    def _smoothstep(edge0, edge1, value):
        t = max(0.0, min(1.0, (value - edge0) / (edge1 - edge0)))
        return t * t * (3.0 - 2.0 * t)

    @classmethod
    def protection_for_rgb(cls, rgb, bands):
        perceptual = tuple(max(value, 0.0) ** (1.0 / 2.2) for value in rgb)
        high, low = max(perceptual), min(perceptual)
        chroma = high - low
        if high <= 1e-6 or chroma <= 1e-6:
            return 0.0
        saturation = chroma / high
        if high == perceptual[0]:
            hue = (perceptual[1] - perceptual[2]) / chroma
        elif high == perceptual[1]:
            hue = (perceptual[2] - perceptual[0]) / chroma + 2.0
        else:
            hue = (perceptual[0] - perceptual[1]) / chroma + 4.0
        hue = (hue / 6.0) % 1.0
        weights = []
        for band in range(6):
            direct = abs(hue - band / 6.0)
            distance = min(direct, 1.0 - direct)
            weights.append(1.0 - cls._smoothstep(0.0, 1.0 / 6.0, distance))
        total = sum(weights)
        selected = sum(weight * amount for weight, amount in zip(weights, bands)) / total
        return max(0.0, min(1.0, selected * cls._smoothstep(0.02, 0.12, saturation)))

    @staticmethod
    def multipliers(red, blue):
        r = math.exp2(0.04 * max(-9, min(9, red)))
        b = math.exp2(0.04 * max(-9, min(9, blue)))
        norm = 0.2126 * r + 0.7152 + 0.0722 * b
        return (r / norm, 1.0 / norm, b / norm)

    def test_soft_per_color_protection_and_wb_blending_math(self):
        red = (1.0, 0.0, 0.0)
        green = (0.0, 1.0, 0.0)
        gray = (0.4, 0.4, 0.4)
        red_only = (1.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        self.assertAlmostEqual(1.0, self.protection_for_rgb(red, red_only), places=6)
        self.assertAlmostEqual(0.0, self.protection_for_rgb(green, red_only), places=6)
        self.assertEqual(0.0, self.protection_for_rgb(gray, (1.0,) * 6))
        # The red/yellow boundary blends both selectors, avoiding a hard hue edge.
        boundary = (1.0, 0.5 ** 2.2, 0.0)
        blend = self.protection_for_rgb(boundary, (1.0, 0.0, 0.0, 0.0, 0.0, 0.0))
        self.assertAlmostEqual(0.5, blend, delta=1e-6)
        multipliers = self.multipliers(4, -5)
        for protection in (0.0, 0.5, 1.0):
            effective = tuple(1.0 + (gain - 1.0) * (1.0 - protection) for gain in multipliers)
            if protection == 1.0:
                self.assertEqual((1.0, 1.0, 1.0), effective)
            if protection == 0.0:
                self.assertEqual(multipliers, effective)
            if protection == 0.5:
                for gain, mixed in zip(multipliers, effective):
                    self.assertAlmostEqual(1.0 + (gain - 1.0) * 0.5, mixed)

    def test_all_361_multiplier_combinations_are_valid_and_neutral(self):
        for red in range(-9, 10):
            for blue in range(-9, 10):
                m = self.multipliers(red, blue)
                self.assertTrue(all(math.isfinite(value) and value > 0 for value in m))
                self.assertAlmostEqual(1.0, sum(w * channel for w, channel in
                    zip((0.2126, 0.7152, 0.0722), m)), places=12)
        self.assertEqual((1.0, 1.0, 1.0), self.multipliers(0, 0))

    def test_example_direction_and_extended_rgb_semantics(self):
        example = self.multipliers(2, -4)
        for actual, expected in zip(example, (1.0522, 0.9955, 0.8910)):
            self.assertAlmostEqual(expected, actual, delta=0.001)
        self.assertGreater(self.multipliers(9, 0)[0], self.multipliers(-9, 0)[0])
        self.assertGreater(self.multipliers(0, 9)[2], self.multipliers(0, -9)[2])
        extended = tuple(value * factor for value, factor in zip((-0.25, 1.4, 3.0), example))
        self.assertLess(extended[0], 0)
        self.assertGreater(extended[1], 1)
        self.assertGreater(extended[2], 1)

    def test_calibrated_stage_is_once_before_dr_and_isp_path_is_neutralized(self):
        shader = (SHADERS / "raw_color.glsl").read_text()
        dcp = shader.index("vec3 working = rawDcpCalibration(cameraToWorking * adjustedRgb);")
        clipping = shader.index("working = mix(working, vec3(lum), clipping);")
        shift = shader.index("if (rawColor.wbShiftMultipliers.w > 0.5) {")
        dr = shader.index("working = drProcessProtectedRGB(")
        self.assertLess(dcp, clipping)
        self.assertLess(clipping, shift)
        self.assertLess(shift, dr)
        self.assertIn("working *= rawColor.wbShiftMultipliers.xyz;", shader)
        self.assertIn("rawColorWbProtection(working)", shader)
        self.assertIn("mix(vec3(1.0), rawColor.wbShiftMultipliers.xyz, 1.0 - protection)", shader)
        self.assertIn("vec4 wbShiftMultipliers;", shader)
        self.assertIn("vec4 wbShiftProtection0;", shader)
        self.assertIn("vec4 wbShiftProtection1;", shader)
        self.assertIn("float rawColorWbProtection(vec3 rgb)", shader)
        self.assertIn("hue = fract(hue / 6.0 + 1.0);", shader)
        self.assertIn("smoothstep(0.0, 1.0 / 6.0, distance)", shader)
        self.assertIn("smoothstep(0.02, 0.12, saturation)", shader)
        self.assertIn("float protection = rawColorWbProtection(working);", shader)
        renderer = (CPP / "VulkanRenderer.cpp").read_text()
        neutralize = renderer.split("static void neutralizeRawColor(void* mapped)", 1)[1].split("\n    }", 1)[0]
        self.assertIn("identityShift[4] = {1.0f, 1.0f, 1.0f, 0.0f}", neutralize)
        self.assertIn("bytes + kRawColorWbShiftOffset", neutralize)
        self.assertNotIn("wbShift", (JAVA / "camera/session/Camera2RawSession.java").read_text())
        self.assertIn("working *= rawColor.wbShiftMultipliers.xyz", shader)
        for name in ("preview_bilinear.comp", "capture_color.comp", "focus_loupe.comp"):
            self.assertIn("rawColorProcess(", (SHADERS / name).read_text())

    def test_parameters_recipes_legacy_buffers_and_capture_version(self):
        film = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val wbShiftRed: Int = 0", film)
        self.assertIn("val wbShiftBlue: Int = 0", film)
        self.assertIn("val wbShiftProtection: List<Float> = List(6) { 0f }", film)
        self.assertIn("require(wbShiftProtection.size == 6 && wbShiftProtection.all { it.isFinite() && it in 0f..1f })", film)
        self.assertIn('o.put("wbShiftProtection", JSONArray(wbShiftProtection))', film)
        self.assertIn('wbShiftProtection = List(6) { index ->', film)
        self.assertIn("require(wbShiftRed in -9..9 && wbShiftBlue in -9..9)", film)
        self.assertIn('o.put("wbShiftRed", wbShiftRed)', film)
        self.assertIn('o.put("wbShiftBlue", wbShiftBlue)', film)
        self.assertIn('obj.optInt("wbShiftRed", d.wbShiftRed).coerceIn(-9, 9)', film)
        self.assertIn('obj.optInt("wbShiftBlue", d.wbShiftBlue).coerceIn(-9, 9)', film)
        raw_source = (JAVA / "gallery/RawSourcePreview.kt").read_text()
        self.assertIn("copy(current.originalPixels)", raw_source)
        self.assertIn("if (current.developedWhiteBalance != whiteBalance)", raw_source)
        self.assertIn("val requestedWhiteBalance = RawWhiteBalanceKey.from(request.params)", raw_source)
        self.assertIn("RawWhiteBalanceShift.normalizedMultipliers(key.red, key.blue)", raw_source)
        self.assertIn("RawWhiteBalanceShift.protectionParameters(key.protection)", raw_source)
        self.assertIn("putFloat(protectionOffset + index * Float.SIZE_BYTES, value)", raw_source)
        raw = (JAVA / "vulkan/params/RawColorShaderParameters.kt").read_text()
        math_source = (JAVA / "vulkan/params/RawWhiteBalanceShift.kt").read_text()
        self.assertIn("2.0.pow(0.04 * red)", math_source)
        self.assertIn("2.0.pow(0.04 * blue)", math_source)
        self.assertIn("0.2126 * r + 0.7152 + 0.0722 * b", math_source)
        self.assertIn("const val LEGACY_SIZE_BYTES = DYNAMIC_RANGE_RESPONSE_OFFSET + DYNAMIC_RANGE_RESPONSE_SAMPLES * 4", raw)
        self.assertIn("const val WB_SHIFT_MULTIPLIERS_OFFSET = LEGACY_SIZE_BYTES", raw)
        self.assertIn("const val WB_SHIFT_PROTECTION_OFFSET = WB_SHIFT_MULTIPLIERS_OFFSET + 16", raw)
        self.assertIn("const val PRE_PROTECTION_SIZE_BYTES = WB_SHIFT_PROTECTION_OFFSET", raw)
        self.assertIn("const val SIZE_BYTES = WB_SHIFT_PROTECTION_SECOND_OFFSET + 16", raw)
        self.assertIn("bytes == 144 || bytes == 160 || bytes == LEGACY_SIZE_BYTES || bytes == PRE_PROTECTION_SIZE_BYTES", raw)
        self.assertIn("RawWhiteBalanceShift.normalizedMultipliers(state.params.wbShiftRed, state.params.wbShiftBlue)", raw)
        self.assertIn("RawWhiteBalanceShift.protectionParameters(state.params.wbShiftProtection)", raw)
        self.assertIn("fun protectionParameters(protection: List<Float>): FloatArray", math_source)
        profiles = (JAVA / "spektra/SpektraProfileFile.kt").read_text()
        self.assertIn("profile.params.toJsonObject()", profiles)
        self.assertIn("SpektraFilmParams.fromJson(params)", profiles)
        shot = (JAVA / "capture/CaptureMetadata.kt").read_text()
        self.assertIn("params.toJsonObject().toString()", shot)
        raw_params = (JAVA / "vulkan/params/RawColorShaderParameters.kt").read_text()
        self.assertIn("snapshot.state", raw_params)
        self.assertIn("state.params.wbShiftRed, state.params.wbShiftBlue", raw_params)
        capture = (JAVA / "preview/PersistedCapture.kt").read_text()
        self.assertIn('put("version", 8)', capture)
        self.assertIn("in 1..8", capture)
        self.assertIn("RawColorShaderParameters.upgrade", capture)
        comparison = (JAVA / "gallery/DrComparisonExporter.kt").read_text()
        self.assertIn("copyDirect(capture.color)", comparison)
        self.assertIn("putFloat(RawColorShaderParameters.DYNAMIC_RANGE_OFFSET", comparison)
        cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("wbShiftRed = 0", cache)
        self.assertIn("wbShiftBlue = 0", cache)
        self.assertIn('"wbShiftRed", "wbShiftBlue", "wbShiftProtection"', cache)
        native = (CPP / "VulkanRenderer.cpp").read_text()
        self.assertIn("kRawColorWbShiftOffset = 160 + 2048 * sizeof(float)", native)
        self.assertIn("kRawColorWbProtectionOffset = kRawColorWbShiftOffset + 16", native)
        self.assertIn("kRawColorParametersSize = kRawColorWbProtectionOffset + 32", native)
        self.assertIn("fun colorParametersForWhiteBalance(base: ByteBuffer, key: RawWhiteBalanceKey)", raw_source)


    def test_wb_panel_is_independent_of_awb_and_manual_settings(self):
        panel = (JAVA / "ui/camera/WhiteBalanceShiftPanel.kt").read_text()
        screen = (JAVA / "ui/camera/CameraScreen.kt").read_text()
        self.assertIn("Canvas(", panel)
        self.assertIn("0 until 19", panel)
        self.assertIn("x - 9, 9 - y", panel)
        self.assertIn('Text("White Balance Shift"', panel)
        self.assertIn("R−9 cyan", panel)
        self.assertIn("R+9 red", panel)
        self.assertIn("B+9 blue ↑   ·   B−9 yellow ↓", panel)
        self.assertIn("onShiftChanged(0, 0)", panel)
        self.assertIn('Text("WB Shift"', screen)
        self.assertIn("WhiteBalanceShiftDialog(wbShiftRed, wbShiftBlue, onWhiteBalanceShiftChanged", screen)
        self.assertIn("showWbShift = parameter == CameraParameter.WHITE_BALANCE", screen)
        self.assertIn("copy(wbShiftRed = red, wbShiftBlue = blue)", screen)
        self.assertIn("camera ISP preview is unchanged", panel)
        mixer = (JAVA / "ui/camera/SpektraColorMixer.kt").read_text()
        self.assertIn('Text(if (protectionMode) "WB Protect ✓" else "WB Protect"', mixer)
        self.assertIn('Text("WB Shift protection"', mixer)
        self.assertIn('valueRange = 0f..1f, enabled = true', mixer)
        self.assertIn('import androidx.compose.ui.platform.testTag', mixer)
        self.assertIn('current.copy(wbShiftProtection = current.wbShiftProtection.mapIndexed', mixer)
        self.assertIn('.testTag("WB protection ${names[selected]}")', mixer)


if __name__ == "__main__":
    unittest.main()
