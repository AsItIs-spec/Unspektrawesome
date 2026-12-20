# Spektra Vulkan exposure-sweep diagnostic

This opt-in Android instrumentation test renders synthetic linear RGBA16F values through the existing Spektra Vulkan renderer. It does not run or modify the camera RAW, RAW dynamic-range, capture, or application rendering paths.

## Device and app-data precautions

- Run on the Vivo X200 Pro with USB debugging enabled, Android platform-tools installed, and the repo's Android SDK/NDK/Gradle setup working.
- The configured instrumentation target is the **QA app**, package `com.unspektrawesome.testing` (`testBuildType = "qa"`). It installs alongside the normal `com.unspektrawesome` app; it does not replace or read the normal app's private data.
- The test reads the QA app's current saved Spektra settings. To measure the same look you use in the normal app, launch the QA app first and select the corresponding film, paper, and other look settings there. If QA has no saved state, the app defaults are used. No settings are written by the test.
- Installing/updating QA preserves its own app data, but any pre-existing QA installation is updated in place. The test overwrites only `files/spektra_exposure_sweep.csv` inside that QA app's private files directory. Retrieve an earlier CSV before running again if it matters.
- Do not uninstall the QA package until after retrieving the result. Uninstalling QA removes its private CSV and QA-only settings; it does not uninstall the normal app.

## Run

From the repository root, confirm the phone is connected:

```sh
adb devices
```

Optionally install and configure QA before the measurement:

```sh
bash gradlew :app:installQa
adb shell monkey -p com.unspektrawesome.testing 1
```

In that QA app, choose the desired film/paper/look. Then run only the diagnostic test (the test skips when the opt-in argument is absent):

```sh
bash gradlew :app:connectedQaAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.unspektrawesome.spektra.SpektraExposureSweepInstrumentationTest \
  -Pandroid.testInstrumentationRunnerArguments.runSpektraExposureSweep=true
```

The test creates `spektra_exposure_sweep.csv` in the QA app's private files directory. Retrieve it with `run-as` (the QA build is debuggable):

```sh
adb exec-out run-as com.unspektrawesome.testing cat files/spektra_exposure_sweep.csv > spektra_exposure_sweep.csv
```

If the Gradle task reports no connected device, check `adb devices` and USB authorization. If Vulkan initialization or a render fails, the test fails and writes a small failure CSV with renderer diagnostics and the selected settings in place of any stale successful output.

## What is measured

- 105 requests at `Y = 0.184 * 2^EV`, EV −4 through +9 by 0.125 stops, plus the exact requested Y probes `0.184, 0.5, 0.75, 1, 1.25, 1.5, 2, 3, 4, 6, 8, 12, 16`.
- Synthetic neutral RGB is uploaded directly as RGBA16F with input color space Linear Rec.709. The requested Y and the actual half-float-rounded Y are both recorded. Arctic 2026, the active QA film/paper/settings, final render output, and the camera's sRGB/SDR output contract are passed to Spektra.
- Diagnostic-only overrides: Spektra enabled, final output selected, Arctic 2026, the camera's Linear Rec.709 → sRGB/SDR contract, legacy full-frame (non-tiled) dispatch, AE off, film EV zero, grain/halation/camera and print diffusion/scanner spatial effects/DIR couplers off. The spectral scan conversion remains part of the selected processing path; scanner spatial post effects are off. These overrides are in-memory only.
- Encoded float RGB, derived 8-bit code values, channel clipping flags, signed output RGB changes for +0.125 EV and +1 EV, and bit-exact repeat-render results.
- A separate 105×1 render is compared against the expanded patch batch for all 105 sweep samples. Dimensions, tiling state, pass count, final-post-process-path status, settings, and renderer diagnostics are included in the CSV.

The instrumented entry point uses `SpektraFilmRenderer.renderRgba16f` → `VulkanRenderer.render` → `renderCoreBootstrap`. Full-resolution camera capture enters through the shared-device image entry point and `renderExternalImages`; without tiling it calls the same `renderCoreBootstrap`, and with tiling it dispatches that same core for each tile. This diagnostic input with spatial features disabled is expected not to tile; the test records and asserts that. The dedicated 105×1 result is also compared with the expanded render to detect dimensions/layout-dependent output.

The float RGB values are Spektra's transfer-encoded RGBA16F result, not bytes from a JPEG file. The 8-bit values are derived by clamping the encoded floats to [0, 1] and rounding `255 * value`; JPEG chroma subsampling/compression and any later file-writer processing are not included.
