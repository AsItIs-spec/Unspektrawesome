"""Film Tone math, ABI layout and finalize wiring regression tests."""
from pathlib import Path
import subprocess
import tempfile
import unittest

TOOLS = Path(__file__).resolve().parent
MAIN = TOOLS.parents[2]
JAVA = MAIN / "java/com/unspektrawesome"
CPP = MAIN / "cpp"


class FilmToneTests(unittest.TestCase):
    def test_shared_shader_math_and_validation_anchors(self):
        with tempfile.TemporaryDirectory() as tmp:
            binary = Path(tmp) / "film_tone"
            subprocess.run(["g++", "-std=c++20", "-Wall", "-Wextra", "-Werror",
                            str(TOOLS / "test_film_tone.cpp"), "-o", str(binary)], check=True)
            subprocess.run([str(binary)], check=True)

    def test_tone_runs_before_color_chrome_in_every_finalize(self):
        for name in ("SpektraPrintScan.comp", "SpektraScannerPost.comp"):
            shader = (CPP / "spektrafilm/shaders" / name).read_text()
            self.assertEqual(shader.count("#include \"SpektraFilmTone.glsl\""), 1)
            self.assertEqual(shader.count("rgb = applyFilmTone(rgb);"), 1)
            finalize = shader.index("vec3 finalizeOutputRgb(vec3 rgb) {")
            self.assertLess(shader.index("rgb = applyFilmTone(rgb);", finalize),
                            shader.index("rgb = applyColorDensity(rgb);", finalize))
        # The baked four-stage preview LUT finalizes through the same shared function.
        build = (CPP / "spektrafilm/shaders/SpektraFourStageLutBuild.glsl").read_text()
        self.assertEqual(build.count("finalizeOutputRgb("), 2)

    def test_sharpness_reuses_the_existing_unsharp_pass(self):
        scanner_post = (CPP / "spektrafilm/shaders/SpektraScannerPost.comp").read_text()
        self.assertEqual(scanner_post.count("pixel.rgb = applyFilmSharpness(sourceRgb, blurred, amount);"), 1)
        self.assertIn("max(f(kFrameScannerUnsharpAmount) + 0.15 * sharpness, 0.0)", scanner_post)
        # The scanner unsharp control stays byte-identical at sharpness 0.
        self.assertIn(
            "if (sharpness == 0.0) {\n        pixel.rgb = max(sourceRgb + amount * (sourceRgb - blurred), min(sourceRgb, vec3(0.0)));\n      } else {",
            scanner_post)
        config = (CPP / "spektrafilm/shaders/SpektraFourStageLutConfig.h").read_text()
        self.assertIn("#define SPEKTRA_FILM_SHARPNESS_OFFSET (SPEKTRA_FILM_TONE_SHADOW_OFFSET + 1)", config)
        renderer = (CPP / "spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("frameFloats[SPEKTRA_FILM_SHARPNESS_OFFSET] =", renderer)
        self.assertIn("std::max(currentUnsharpAmount + 0.15f * static_cast<float>(params.filmSharpness), 0.0f);", renderer)
        self.assertIn("(params.scannerEnabled || params.filmSharpness != 0);", renderer)
        self.assertIn("frameFloats[42] = currentUnsharpAmount;", renderer)

    def test_sharpness_persistence_and_ui(self):
        kotlin = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val filmSharpness: Int = 0", kotlin)
        self.assertIn("b.putInt(filmSharpness)", kotlin)
        self.assertIn('o.put("filmSharpness", filmSharpness)', kotlin)
        self.assertIn('filmSharpness = obj.optInt("filmSharpness", 0).coerceIn(-4, 4),', kotlin)
        self.assertIn("require(filmSharpness in -4..4)", kotlin)
        params = (CPP / "spektrafilm/src/SpektraParameters.h").read_text()
        self.assertIn("int32_t filmSharpness = 0;", params)
        jni = (CPP / "spektrafilm_android_jni.cpp").read_text()
        self.assertIn("p.filmSharpness = std::clamp(in.filmSharpness, -4, 4);", jni)
        tray = (JAVA / "ui/camera/SpektraAdjustmentTray.kt").read_text()
        self.assertIn('FloatRow("Sharpness", p.filmSharpness.toFloat(), -4f..4f, 0f, ::formatSignedZero, integer = true)', tray)

    def test_clarity_is_saved_jpeg_and_redevelopment_only(self):
        scanner_post = (CPP / "spektrafilm/shaders/SpektraScannerPost.comp").read_text()
        for op in ("kOpClarityBlurX = 9u", "kOpClarityBlurY = 10u", "kOpClarityApply = 11u"):
            self.assertIn(op, scanner_post)
        self.assertIn("pixel.rgb = applyFilmClarity(pixel.rgb, blurred.r, f(uint(SPEKTRA_CLARITY_OFFSET)));", scanner_post)
        self.assertIn("clamp(0.01 * longEdge, 1.0, 85.0)", scanner_post)
        self.assertIn("exp(-0.5 * difference * difference / (range * range))", scanner_post)
        config = (CPP / "spektrafilm/shaders/SpektraFourStageLutConfig.h").read_text()
        self.assertIn("#define SPEKTRA_CLARITY_OFFSET (SPEKTRA_FILM_SHARPNESS_OFFSET + 1)", config)
        renderer = (CPP / "spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("frameFloats[SPEKTRA_CLARITY_OFFSET] =", renderer)
        self.assertIn("kCoreFrameFloatCount = SPEKTRA_CLARITY_OFFSET + 1u", renderer)
        self.assertIn("kCoreScannerPostSetCount = 12u", renderer)
        # The gate: export/redevelopment only (never the preview-optimized paths).
        self.assertIn(
            "finalPostProcessPath &&\n    !rcmOutput &&\n    !previewOptimizations &&\n    params.filmClarity != 0.0f;",
            renderer)
        self.assertIn("const bool scannerPostPath = printGlarePath || scannerBlurPath || scannerUnsharpPath || clarityPath;", renderer)
        self.assertIn("(clarityPath ? 3u : 0u) +", renderer)
        self.assertIn("(printGlareBlurPath || scannerBlurPath || scannerUnsharpPath || clarityPath) ? kVulkanSpatialEffectRadiusPx : 0u;", renderer)
        self.assertIn("params.filmClarity != 0.0f)) {\n    overlap += kVulkanSpatialEffectRadiusPx;", renderer)

    def test_clarity_persistence_and_ui(self):
        kotlin = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val filmClarity: Float = 0f", kotlin)
        self.assertIn("b.putFloat(filmClarity)", kotlin)
        self.assertIn('o.put("filmClarity", filmClarity.toDouble())', kotlin)
        self.assertIn("require(filmClarity.isFinite() && filmClarity in -5f..5f)", kotlin)
        self.assertIn("const val STRUCT_SIZE = 748", kotlin)
        params = (CPP / "spektrafilm/src/SpektraParameters.h").read_text()
        self.assertIn("float filmClarity = 0.0f;", params)
        jni = (CPP / "spektrafilm_android_jni.cpp").read_text()
        self.assertIn("std::clamp(in.filmClarity, -5.0f, 5.0f)", jni)
        tray = (JAVA / "ui/camera/SpektraAdjustmentTray.kt").read_text()
        self.assertIn('FloatRow("Clarity", p.filmClarity, -5f..5f, 0f, ::formatSignedOne)', tray)
        self.assertIn("Clarity applies to saved photos and redevelopment only.", tray)

    def test_persistence_and_buffer_offsets(self):
        kotlin = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val filmHighlightTone: Float = 0f", kotlin)
        self.assertIn("val filmShadowTone: Float = 0f", kotlin)
        self.assertIn("b.putFloat(filmHighlightTone)\n        b.putFloat(filmShadowTone)", kotlin)
        self.assertIn('o.put("filmHighlightTone", filmHighlightTone.toDouble())', kotlin)
        self.assertIn('o.put("filmShadowTone", filmShadowTone.toDouble())', kotlin)
        self.assertIn("require(filmHighlightTone.isFinite() && filmHighlightTone in -2f..4f)", kotlin)
        self.assertIn("require(filmShadowTone.isFinite() && filmShadowTone in -2f..4f)", kotlin)
        # Old saved files keep their look: missing trailing fields default to 0.
        self.assertIn("fun upgrade(buffer: ByteBuffer): ByteBuffer", kotlin)
        persisted = (JAVA / "preview/PersistedCapture.kt").read_text()
        self.assertIn("SpektraFilmParams.upgrade(decode(value.getString(\"film\")))", persisted)
        config = (CPP / "spektrafilm/shaders/SpektraFourStageLutConfig.h").read_text()
        self.assertIn("#define SPEKTRA_FILM_TONE_HIGHLIGHT_OFFSET (SPEKTRA_COLOR_MIXER_OFFSET + SPEKTRA_COLOR_MIXER_COUNT)", config)
        self.assertIn("#define SPEKTRA_FILM_TONE_SHADOW_OFFSET (SPEKTRA_FILM_TONE_HIGHLIGHT_OFFSET + 1)", config)

    def test_renderer_and_lut_cache_key(self):
        renderer = (CPP / "spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("frameFloats[SPEKTRA_FILM_TONE_HIGHLIGHT_OFFSET] =", renderer)
        self.assertIn("frameFloats[SPEKTRA_FILM_TONE_SHADOW_OFFSET] =", renderer)
        self.assertIn("const bool filmToneActive = params.filmHighlightTone != 0.0f || params.filmShadowTone != 0.0f;", renderer)
        key = (CPP / "spektrafilm/src/SpektraColorLutKey.h").read_text()
        self.assertIn("p.filmHighlightTone, p.filmShadowTone,", key)
        params = (CPP / "spektrafilm/src/SpektraParameters.h").read_text()
        self.assertIn("float filmHighlightTone = 0.0f;", params)
        self.assertIn("float filmShadowTone = 0.0f;", params)

    def test_ui_sliders_are_signed_with_reset(self):
        tray = (JAVA / "ui/camera/SpektraAdjustmentTray.kt").read_text()
        self.assertIn('FloatRow("Shadow Tone", p.filmShadowTone, -2f..4f, 0f, ::formatSignedOne)', tray)
        self.assertIn('FloatRow("Highlight Tone", p.filmHighlightTone, -2f..4f, 0f, ::formatSignedOne)', tray)
        # Half-step snapping keeps the slider on the documented grid.
        self.assertIn("(it * 2f).roundToInt() / 2f", tray)
        self.assertIn('private fun formatSignedOne(value: Float)', tray)


if __name__ == "__main__":
    unittest.main()
