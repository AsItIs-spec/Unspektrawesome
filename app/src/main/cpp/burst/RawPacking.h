#pragma once

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <cstring>
#if defined(__ARM_NEON)
#include <arm_neon.h>
#endif

namespace raw_packing {

// Packed bytes of a row of width samples: 1 RAW10, 2 RAW12.
inline size_t packedRowBytes(int width, int format)
{
    return format == 1 ? size_t(width) / 4 * 5 : size_t(width) / 2 * 3;
}

// Packs rows of two-byte samples as RAW10 or RAW12. Codes above the format's range are clipped highlights and
// are stored as the largest code. width must be a multiple of 4 for RAW10 and of 2 for RAW12.
inline void packRows(const uint8_t* source, size_t stride, uint8_t* output, int width, int rows, int format)
{
    const size_t rowBytes = packedRowBytes(width, format);
    for (int y = 0; y < rows; ++y) {
        const uint8_t* line = source + size_t(y) * stride;
        uint8_t* out = output + size_t(y) * rowBytes;
        if (format == 1) {
            for (int x = 0; x < width; x += 4, out += 5) {
                uint16_t v[4];
                std::memcpy(v, line + size_t(x) * 2, sizeof(v));
                for (auto& value : v) value = std::min<uint16_t>(value, 1023);
                out[0] = uint8_t(v[0] >> 2);
                out[1] = uint8_t(v[1] >> 2);
                out[2] = uint8_t(v[2] >> 2);
                out[3] = uint8_t(v[3] >> 2);
                out[4] = uint8_t((v[0] & 3) | (v[1] & 3) << 2 | (v[2] & 3) << 4 | (v[3] & 3) << 6);
            }
        } else {
            for (int x = 0; x < width; x += 2, out += 3) {
                uint16_t v[2];
                std::memcpy(v, line + size_t(x) * 2, sizeof(v));
                for (auto& value : v) value = std::min<uint16_t>(value, 4095);
                out[0] = uint8_t(v[0] >> 4);
                out[1] = uint8_t(v[1] >> 4);
                out[2] = uint8_t((v[0] & 15) | (v[1] & 15) << 4);
            }
        }
    }
}

// Bytes of a row of packed 14-bit samples: the high bytes of four samples, then their low six bits in three bytes.
inline size_t packed14RowBytes(int width) { return size_t(width) / 4 * 7; }

// Expands one packed 14-bit row to two-byte samples. width must be a multiple of 4.
inline void unpack14Row(const uint8_t* in, uint16_t* out, int width)
{
    int x = 0;
#if defined(__ARM_NEON)
    static constexpr uint8_t highIndex[8] = {0, 1, 2, 3, 7, 8, 9, 10};
    static constexpr uint8_t lowIndex[16] = {4, 255, 4, 5, 5, 6, 6, 255, 11, 255, 11, 12, 12, 13, 13, 255};
    static constexpr int16_t lowShift[8] = {0, -6, -4, -2, 0, -6, -4, -2};
    const uint8x8_t high = vld1_u8(highIndex);
    const uint8x16_t low = vld1q_u8(lowIndex);
    const int16x8_t shift = vld1q_s16(lowShift);
    const uint16x8_t mask = vdupq_n_u16(63);
    // Every load reads 16 bytes and uses 14, so the last samples of the row are left to the scalar loop.
    for (; x + 12 <= width; x += 8, in += 14, out += 8) {
        const uint8x16_t bytes = vld1q_u8(in);
        const uint16x8_t upper = vshll_n_u8(vqtbl1_u8(bytes, high), 6);
        const uint16x8_t lower = vandq_u16(vshlq_u16(vreinterpretq_u16_u8(vqtbl1q_u8(bytes, low)), shift), mask);
        vst1q_u16(out, vorrq_u16(upper, lower));
    }
#endif
    for (; x < width; x += 4, in += 7, out += 4) {
        const uint32_t low24 = uint32_t(in[4]) | uint32_t(in[5]) << 8 | uint32_t(in[6]) << 16;
        for (int i = 0; i < 4; ++i) out[i] = uint16_t(uint32_t(in[i]) << 6 | (low24 >> (6 * i) & 63));
    }
}

}  // namespace raw_packing
