"""COLOR control math, routing, persistence, and propagation regressions."""
from pathlib import Path
import subprocess
import tempfile
import unittest

TOOLS = Path(__file__).resolve().parent
MAIN = TOOLS.parents[2]
JAVA = MAIN / "java/com/unspektrawesome"
CPP = MAIN / "cpp"


class ColorControlTests(unittest.TestCase):
    def test_oklab_math_palette_gradients_and_density_interaction(self):
        with tempfile.TemporaryDirectory() as tmp:
            binary = Path(tmp) / "color"
            subprocess.run(["g++", "-std=c++20", "-Wall", "-Wextra", "-Werror",
                            str(TOOLS / "test_color.cpp"), "-o", str(binary)], check=True)
            subprocess.run([str(binary)], check=True)

    def test_saved_looks_recipes_ui_and_native_transport(self):
        kotlin = (JAVA / "spektra/SpektraFilmParams.kt").read_text()
        self.assertIn("val color: Int = 0", kotlin)
        self.assertIn("require(color in -4..4)", kotlin)
        self.assertIn('o.put("color", color)', kotlin)
        self.assertIn('color = obj.optInt("color", d.color).coerceIn(-4, 4)', kotlin)
        self.assertIn("b.putInt(color)", kotlin)
        self.assertIn("const val STRUCT_SIZE = 752", kotlin)

        selector = (JAVA / "ui/camera/SpektraLookSelector.kt").read_text()
        self.assertIn('ColorMixer("COLOR MIXER"), ToneCurve("TONE CURVE"), ColorControl("COLOR")', selector)
        self.assertIn("LookSection.ToneCurve -> SpektraToneCurve(", selector)
        tone_curve = (JAVA / "ui/camera/SpektraToneCurve.kt").read_text()
        for control in ("Highlight Tone", "Shadow Tone", "Sharpness", "Clarity"):
            self.assertIn(f'ToneCurveRow("{control}"', tone_curve)
        tray = (JAVA / "ui/camera/SpektraAdjustmentTray.kt").read_text()
        self.assertNotIn('Section("FUJI-INSPIRED IMAGE CONTROLS")', tray)
        self.assertIn("Saved JPEGs and redevelopment only; the live preview is unchanged.", tone_curve)
        self.assertIn("LookSection.ColorControl -> SpektraColorControl(", selector)
        color_ui = (JAVA / "ui/camera/SpektraColorControl.kt").read_text()
        self.assertIn("(-4..4).map", color_ui)
        self.assertIn('kind = "color"', color_ui)
        self.assertIn("ChoiceCards(", color_ui)
        self.assertNotIn("CameraCompactSlider", color_ui)
        self.assertIn('CardCopy("COLOR", label', selector)
        tray = (JAVA / "ui/camera/SpektraAdjustmentTray.kt").read_text()
        self.assertNotIn('IntRow("Color", p.color', tray)

        jni = (CPP / "spektrafilm_android_jni.cpp").read_text()
        self.assertIn("int32_t color;", jni)
        self.assertIn("p.color = std::clamp(in.color, -4, 4)", jni)
        params = (CPP / "spektrafilm/src/SpektraParameters.h").read_text()
        self.assertIn("int32_t color = 0;", params)

        # The shared settings JSON and parameter block cover profiles/recipes,
        # capture snapshots, JPEG redevelopment, DNG and RAW editor rendering.
        for relative, expected in (
            ("spektra/SpektraStateJson.kt", "state.params.toJsonObject()"),
            ("spektra/SpektraProfileFile.kt", "profile.params.toJsonObject()"),
            ("capture/CaptureMetadata.kt", "params.toJsonObject().toString()"),
            ("gallery/RawSourcePreview.kt", "params.writeTo("),
            ("preview/RawVulkanPreviewController.kt", "snapshot.params.toByteBuffer()"),
            ("gallery/GalleryProcessingService.kt", "SpektraFilmParams.STRUCT_SIZE"),
        ):
            self.assertIn(expected, (JAVA / relative).read_text())

    def test_cache_exclusion_and_single_finalization_routing(self):
        renderer = (CPP / "spektrafilm/src/SpektraVulkanRenderer.cpp").read_text()
        self.assertIn("frameFloats[SPEKTRA_COLOR_OFFSET] =", renderer)
        self.assertIn("params.color != 0) && scannerPostPath", renderer)
        self.assertIn("params.color == 0 && previewColorLut", renderer)
        lut_key = (CPP / "spektrafilm/src/SpektraColorLutKey.h").read_text()
        self.assertNotIn("p.color,", lut_key)

        composite_cache = (JAVA / "spektra/SpektraCompositeResponseCache.kt").read_text()
        self.assertIn("color = 0", composite_cache)
        self.assertIn('"diffusionAmounts", "color"', composite_cache)

        print_shader = (CPP / "spektrafilm/shaders/SpektraPrintScan.comp").read_text()
        scanner_shader = (CPP / "spektrafilm/shaders/SpektraScannerPost.comp").read_text()
        for shader in (print_shader, scanner_shader):
            self.assertIn("rgb = applyColorDensity(rgb);\n  rgb = applyColorMixer(rgb);\n  if (includeColor) rgb = applyColor(rgb);", shader)
            self.assertEqual(shader.count("applyColor(rgb)"), 1)
        self.assertIn("finalizeOutputRgb(rgb, false)", print_shader)  # DR neutral calibration bypass
        self.assertIn("finalizeOutputRgb(rgb, true)", print_shader)
        self.assertIn("finalizeOutputRgb(rgb, true)", scanner_shader)
        color_shader = (CPP / "spektrafilm/shaders/SpektraColor.glsl").read_text()
        self.assertIn("finalOutputColorSpace()", color_shader)
        self.assertIn("oklabFromOutputRgb(rgb, dataOffset)", color_shader)
        self.assertIn("outputRgbFromOklab(requestedLab, dataOffset)", color_shader)
        self.assertIn("rgbInBounds(rgb, 0.0, 1.0)", color_shader)
        self.assertIn("for (uint iteration = 0u; iteration < 16u; ++iteration)", color_shader)
        self.assertNotIn("clamp(requestedRgb", color_shader)


if __name__ == "__main__":
    unittest.main()
