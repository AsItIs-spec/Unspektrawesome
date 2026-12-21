#pragma once

#include <cstddef>

// Shared by the camera/editor handoff buffers and the film JNI decoder.
// Keep in sync with SpektraFilmParams.STRUCT_SIZE; regression tests check both.
inline constexpr std::size_t kSpektraAndroidParamsSize = 724;
