# Dynamic Range implementation notes

## Status

This is an initial, fixed-mode implementation. It is not a claim of physical-device validation. The supplied reference documents were not present as files in the checkout at the start of the work; the Kotlin, GLSL and Python reference content supplied in the conversation was used to implement this repository version.

## Repository integration map

| Responsibility | Existing / modified repository path |
|---|---|
| Camera2 session and AE request construction | `app/src/main/java/com/unspektrawesome/camera/session/Camera2RawSession.java` |
| Selected DR value handed to the still request | `app/src/main/java/com/unspektrawesome/preview/RawVulkanPreviewController.kt` |
| Per-frame Camera2 exposure and DR result metadata | `app/src/main/java/com/unspektrawesome/camera/session/RawCaptureMetadata.java` |
| Capture/DNG metadata serialization | `app/src/main/java/com/unspektrawesome/capture/CaptureMetadata.kt` and `app/src/main/java/com/unspektrawesome/gallery/DeferredCaptureWriter.kt` |
| DR settings persistence and custom-profile serialization | `app/src/main/java/com/unspektrawesome/spektra/SpektraFilmParams.kt` (existing Spektra profile/state JSON path) |
| Camera/film adjustment UI | `app/src/main/java/com/unspektrawesome/ui/camera/SpektraAdjustmentTray.kt` |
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

The capture UBO carries the actual recovery gain, knee, CPU-computed coefficient and mode in one appended `vec4`. `rgba16f` image intermediates retain positive values above 1.0. The `Film Native` mode forwards extended positive values to the existing film response without the new shoulder. The `Classic DR` mode applies the reference rational shoulder after recovering exposure. The existing film exposure remains independent. DR100 uses gain 1 and takes the identity branch; old 144-byte color UBOs are upgraded with the DR branch disabled.

Film Native is exposed for evaluation, not asserted as physically validated. The existing film path's positive linear input handling was inspected; device photographs and complete LUT-domain checks are still required before treating it as a production recommendation. Already-clipped sensor channels cannot be reconstructed by this operation.

## Persistence and originals

The selected percentage and processing mode are part of Spektra settings JSON and custom profiles. Missing fields in older profiles default to DR100 and Classic DR. Each processed shot stores its requested settings and actual recovery metadata. The existing DNG description embeds the capture recipe; the DNG writer continues to write original RAW samples, not the recovered/shoulder-processed image. Recovery is attached to the developed image parameters, not baked into RAW.

## Validation and outstanding work

- `python3 tools/validate_dr.py`: passed DR100–DR1600 mathematics, middle-grey, black, endpoint, continuity, derivative and monotonicity checks.
- `tools/language_catalog.py`: passed all 12 bundled translation catalogs.
- Kotlin unit tests are added but could not be run in this environment because no Java/JDK is installed.
- Android debug APK build and shader compilation could not be run here: no `java` executable/JDK, Android SDK, or `glslc` was available. Do not consider compilation complete.
- No Vivo X200 Pro or other physical camera was connected. Camera characteristics, RAW headroom, exposure convergence, and resulting image quality remain untested on hardware.

Next validation should compare baseline and protected RAW captures of the same static, high-contrast scene at a fixed composition, inspect per-channel RAW values and Camera2 result metadata, confirm measured recovery against actual exposure-time ratios, and compare preview, exported photo, and DNG re-development. Test each logical/physical camera independently. In manual exposure, verify that the requested settings do not change and that metadata reports protection unavailable.
