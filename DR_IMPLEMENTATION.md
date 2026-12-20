# Dynamic Range implementation notes

## Status

Classic DR V1 remains the default and existing sensor-protection behavior is unchanged. Classic DR V2 is experimental and is implemented from the supplied validated Kotlin/GLSL/Python reference formula, but is not a claim of physical-device validation. No physical-camera comparison has yet been run.

## Repository integration map

| Responsibility | Existing / modified repository path |
|---|---|
| Camera2 session and AE request construction | `app/src/main/java/com/unspektrawesome/camera/session/Camera2RawSession.java` |
| Selected DR value handed to the still request | `app/src/main/java/com/unspektrawesome/preview/RawVulkanPreviewController.kt` |
| Per-frame Camera2 exposure and DR result metadata | `app/src/main/java/com/unspektrawesome/camera/session/RawCaptureMetadata.java` |
| Capture/DNG metadata serialization | `app/src/main/java/com/unspektrawesome/capture/CaptureMetadata.kt` and `app/src/main/java/com/unspektrawesome/gallery/DeferredCaptureWriter.kt` |
| DR settings persistence and custom-profile serialization | `app/src/main/java/com/unspektrawesome/spektra/SpektraFilmParams.kt` (existing Spektra profile/state JSON path) |
| Camera/film adjustment UI | `app/src/main/java/com/unspektrawesome/ui/camera/SpektraAdjustmentTray.kt` |
| Same-RAW DR comparison export | `app/src/main/java/com/unspektrawesome/gallery/DrComparisonExporter.kt` and `app/src/main/java/com/unspektrawesome/ui/camera/RawSourceEditor.kt` |
| DR math | `app/src/main/java/com/unspektrawesome/spektra/DynamicRangeMath.kt` |
| RAW-to-linear-color GPU UBO | `app/src/main/java/com/unspektrawesome/vulkan/params/RawColorShaderParameters.kt` |
| Shared viewfinder and photo color shader | `app/src/main/shaders/raw_color.glsl` |
| Rational shoulder include | `app/src/main/shaders/dynamic_range.glsl` |
| Shader include build dependencies and UBO size | `app/src/main/cpp/CMakeLists.txt`, `app/src/main/cpp/VulkanRenderer.cpp` |
| Offline and deferred captures | Existing `PersistedCapture` and DNG-description capture recipe, modified in `app/src/main/java/com/unspektrawesome/preview/PersistedCapture.kt` |
| Mathematical regression suite | `app/src/test/java/com/unspektrawesome/spektra/DynamicRangeMathTest.kt` |
| Reference Python validation | `tools/validate_dr.py` |
| Localization | `app/src/main/languages/*.json` |

## Capture policy

The still request retains the user's normal exposure-compensation index as its baseline, then subtracts a DR adjustment quantized using that camera's reported AE compensation step and clamps to the camera's reported compensation range. This is done only for an eligible Camera2-auto still; it does not set a sensor shutter while AE is enabled. The ordinary preview AE request is not changed, so it remains a normal baseline rather than feeding a protected exposure back into itself.

The per-frame recovery is deliberately conservative. It compares the latest baseline shutter time and sensitivity with the actual RAW still result. It calculates `baselineExposureTime / actualExposureTime` only when reported sensitivity is unchanged. If sensitivity changed, the request was manual/app-controlled, Camera2 compensation is unavailable, or the measured shutter did not shorten, no development recovery is applied. The requested percentage and actual result are kept separately. User-locked ISO and shutter are not overridden. Flash capture does not use DR protection in this first pass.

This is a constrained Camera2-auto still strategy, not a calibrated sensor-gain model. AE can fail to settle at the target for a one-shot request; actual gain is therefore measured from the capture result and may be below the requested value. The RAW preview is not yet switched to a protected exposure, so the live preview does not show the final capture's DR result.

## Shader and color space

`raw_color.glsl` is shared by the RAW viewfinder and high-resolution RAW development. The DR operation is inserted inline after RAW black correction/normalization, demosaic, white balance, camera color conversion and DCP calibration, before display transfer and before SpektraFilm development. This adds no full-frame DR pass. The working color transform targets linear sRGB, and the existing shader already calculates working luminance with Rec.709 coefficients `(0.2126, 0.7152, 0.0722)`; the DR shoulder uses the same coefficients.

The capture UBO carries the actual recovery gain, knee, one mode-specific scalar and mode in one appended `vec4`; the layout is unchanged. `rgba16f` image intermediates retain positive values above 1.0. Film Native (mode 1) forwards extended positive values to the existing film response. Classic DR V1 (mode 2) applies the original rational shoulder after recovery. Classic DR V2 Experimental (mode 3) reuses the scalar slot for precomputed `q` and applies the validated log-stop transition curve with fixed `T=0.5`, `k=0.5`, and `w=1.0`. Classic DR V3 Film Aware (mode 4) applies a C1-continuous stop-domain shoulder after recovery, scaling RGB uniformly from mapped luminance and retaining channel ratios. Recovery gain is multiplied into protected RGB exactly once before each curve. V1 remains the default; DR100 retains the identity path, and old 144-byte color UBOs are upgraded with DR disabled.

### Classic DR V3 baseline math and response compensation

Let `p` be protected linear luminance and `g >= 1` the measured recovery gain, applied once to form `r = p*g`. The baseline uses `S=0.15`, `A=0.90`, `T=0.50` stops. For `p <= S`, return `r` exactly. Otherwise let `q=log2(p/S)` and define stop reduction `d=A*q^2/(2T)` for `q<T`, or `d=A*(q-T/2)` for `q>=T`. To prevent the shoulder from discarding more than recovered headroom without introducing a hard-clamp kink, smoothly limit the reduction to `d_b=A*log2(g)*(1-exp(-d/(A*log2(g))))`. The candidate is `r*2^-d_b`, bounded to `[p,r]`. The two branches meet with matching first derivative at `q=T`; the `p=S` branch also begins with zero first derivative of the reduction. This makes the CPU/GPU baseline monotone, continuous and safely bounded, with exact full recovery below S and exact identity at gain 1.

`DynamicRangeMath.NeutralCompositeResponseLut` is a validated immutable sample container, and `classicV3ResponseAwareLuminance` uses its normalized local response slope to blend at most 25% from the baseline toward full recovery. It never inverts a response curve; invalid, non-monotone, flat/clipped, or absent response data safely returns the baseline. **Current implementation limitation:** the renderer does not yet generate/cache this response LUT from the active film/print/scan/output pipeline or pass it to the RAW shader. Consequently the live V3 GPU path currently uses the safe baseline only; the optional CPU compensation helper is not yet connected to image rendering. V3 should not be represented as fully film-aware until this renderer integration and relevant-settings cache invalidation are implemented.

Film Native is exposed for evaluation, not asserted as physically validated. The existing film path's positive linear input handling was inspected; device photographs and complete LUT-domain checks are still required before treating it as a production recommendation. Already-clipped sensor channels cannot be reconstructed by this operation.

## Experimental same-RAW comparison export

The RAW source editor offers `Export DR Comparison` for app DNGs with a supported recipe and reliable measured recovery metadata. It rereads the same original DNG mosaic and independently performs five full-resolution `captureAmazeToBitmap` developments in this order: Protected Native, Film Native, Classic DR V1, Classic DR V2 Experimental, and Classic DR V3 Film Aware. Protected Native overrides only the shader recovery-gain control to `1.0`, with Film Native's no-curve mode, so protected scene-linear RGB bypasses both recovery multiplication and DR compression. The other four use the measured recovery gain. Each run copies the same saved RAW color parameters; only the DR control vec4 and its recorded mode/gain change. It never edits the DNG or its embedded recipe. Five uniquely named JPEGs are written to `DCIM/Unspektrawesome/DR Comparisons`; failed batches remove only outputs created by that invocation and never touch the source DNG.

All five renders use identical Spektra film settings and fixed film EV. Film AE is disabled in all five because the public renderer API does not expose a reusable V1-metered EV; the fixed EV is the recipe's explicit film EV plus saved AE exposure bias when AE was enabled. Grain is disabled for all five outputs. The gain is passed explicitly in the DR control vec4; no later stage reads measured recovery gain or compensates for its omission. RAW normalization, white balance, lens shading, camera color conversion, any recipe-selected mosaic highlight reconstruction, and the Spektra film simulation remain shared across variants. Film exposure is fixed and AE is off, preventing auto-exposure from lifting Protected Native. These overrides are reported on completion. Comparison export is rejected unless the recipe records version-2 DR diagnostics, validated protection, a finite recovery gain above 1.0001, shorter actual than baseline exposure, and unchanged positive sensitivity.

Only this comparison action invokes the optional diagnostic capture. It records a matched grid capped at 256×256 coordinates for protected/pre-DR RGB/Y, applied-gain recovered RGB/Y, post-DR RGB/Y, actual post-adjustment/post-chroma scene-linear Spektra input RGB/Y, and final 8-bit encoded RGB. A 32×32 tile summary contains mean/min/max and actual sample count, plus per-channel final-code-255 fractions. Both CSVs carry source/effective film and DR controls, film EV, input tone settings, measured and applied gains, and source/effective AE/grain flags. They are published through MediaStore to `Downloads/Unspektrawesome`; completion reports all five JPEG names and both CSV names. Ordinary photo capture passes no diagnostics buffer and dispatches only the unchanged capture shader; the diagnostic taps are not executed.

## Persistence and originals

The selected percentage and processing mode are part of Spektra settings JSON and custom profiles. Existing mode IDs remain Film Native `1`, Classic DR V1 `2`, and Classic DR V2 Experimental `3`; Classic DR V3 Film Aware uses `4`. Missing fields in older profiles still default to DR100 and Classic DR V1. Each processed shot stores its requested settings and actual recovery metadata. The existing DNG description embeds the capture recipe; the DNG writer continues to write original RAW samples, not the recovered/shoulder-processed image. Recovery is attached to the developed image parameters, not baked into RAW.

## Validation and outstanding work

- `python3 tools/validate_dr.py`: passed Classic V1 and supplied-reference Classic V2 checks across DR100–DR1600, including endpoint behavior, V2 `q` range, continuity, and monotonicity.
- Local numerical sweep of the V3 baseline across gains 1, 1.25, 2, 4, 8, and 16 passed monotonicity, `[protected,recovered]` bounds, full recovery through S, and finite-difference C1 checks at S and S·2^T. This was a standalone Python calculation, not the Kotlin/GPU test suite.
- V3 response-LUT math regression cases are added, but the active composite response generation/cache/renderer hookup is still outstanding as noted above.
- Kotlin tests now include frozen outputs from the supplied Python V2 formula plus V1-preservation, mode-ID/default, gain-once, and metadata-mode round-trip cases; they have not run here because Java/JDK is absent.
- Normal APK assembly was attempted with `bash gradlew :app:assembleDebug` but could not start because no Java/JDK is installed in this environment. No QA instrumentation build was run.
- No device render or physical-camera comparison has been run; full-resolution export, memory/thermal behavior, and rendered image quality remain to be validated on-device.
- Kotlin unit tests are added but could not be run in this environment because no Java/JDK is installed.
- Android debug APK build and shader compilation could not be run here: no `java` executable/JDK, Android SDK, or `glslc` was available. Do not consider compilation complete.
- No Vivo X200 Pro or other physical camera was connected. Camera characteristics, RAW headroom, exposure convergence, and resulting image quality remain untested on hardware.

Next validation should compare baseline and protected RAW captures of the same static, high-contrast scene at a fixed composition, inspect per-channel RAW values and Camera2 result metadata, confirm measured recovery against actual exposure-time ratios, and compare preview, exported photo, and DNG re-development. Test each logical/physical camera independently. In manual exposure, verify that the requested settings do not change and that metadata reports protection unavailable.
