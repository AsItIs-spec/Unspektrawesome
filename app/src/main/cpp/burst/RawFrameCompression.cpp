#include "../NativeBindings.h"
#include "../NativeDiagnostics.h"
#include "../NativeHost.h"
#include "RawPacking.h"
#include "../uraw/frame.h"
#include <android/hardware_buffer_jni.h>
#include <android/log.h>
#include <atomic>
#include <sys/system_properties.h>
#include <algorithm>
#include <array>
#include <chrono>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <vector>

namespace {
namespace raw = uraw::detail;
using Bytes = std::vector<uint8_t>;
// The camera's format for unpacked 16-bit RAW, the value of ImageFormat.RAW_SENSOR.
constexpr uint32_t rawSensorFormat = 0x20;
constexpr size_t headerSize = 40, maximumBytes = 300 * 1024 * 1024;
// Frames store their samples with the lossless RAW tile codec.
constexpr std::array<uint8_t, 8> signature{'S', 'P', 'R', 'A', 'W', '0', '0', '2'};
// Tile payload: u16 tile width, u16 tile height, u32 tile count, one {u32 size, u8 codec, u8[3]} entry per tile,
// then the tile streams in row order.
constexpr uint32_t tileWidth = 512, tileHeight = 256;
constexpr size_t tableHeader = 8, tableEntry = 8;
// The encoded frame is written in place into a buffer of its final size.
struct Frame {
    std::unique_ptr<uint8_t[]> data;
    size_t size = 0;
};
void check(bool valid) { if (!valid) throw std::runtime_error("Invalid compressed RAW frame"); }
size_t pixels(int w, int h) {
    check(w >= 2 && h >= 2 && w <= 16384 && h <= 16384 && !(w & 1) && !(h & 1));
    check(uint64_t(w) * h <= 128 * 1024 * 1024);
    return size_t(w) * h;
}
uint32_t read16(const uint8_t* data) { return uint32_t(data[0]) | uint32_t(data[1]) << 8; }
uint32_t read32(const uint8_t* data) {
    return uint32_t(data[0]) | uint32_t(data[1]) << 8 | uint32_t(data[2]) << 16 | uint32_t(data[3]) << 24;
}
void put16(uint8_t* data, uint32_t value) { data[0] = uint8_t(value); data[1] = uint8_t(value >> 8); }
void put32(uint8_t* data, uint32_t value) { for (unsigned i = 0; i < 4; ++i) data[i] = uint8_t(value >> (i * 8)); }
uint8_t* direct(JNIEnv* env, jobject value, size_t size) {
    auto* data = static_cast<uint8_t*>(env->GetDirectBufferAddress(value));
    const auto capacity = env->GetDirectBufferCapacity(value);
    check(data && capacity >= 0 && uint64_t(capacity) >= size);
    return data;
}
Bytes fromJava(JNIEnv* env, jbyteArray value) {
    const auto size = env->GetArrayLength(value);
    check(size > 0 && size_t(size) <= maximumBytes);
    Bytes bytes(size, 0);
    env->GetByteArrayRegion(value, 0, size, reinterpret_cast<jbyte*>(bytes.data()));
    check(!env->ExceptionCheck());
    return bytes;
}
jbyteArray toJava(JNIEnv* env, const Bytes& bytes) {
    auto value = env->NewByteArray(jsize(bytes.size()));
    if (value) env->SetByteArrayRegion(value, 0, jsize(bytes.size()), reinterpret_cast<const jbyte*>(bytes.data()));
    return value;
}
void failure(JNIEnv* env) {
    if (!env->ExceptionCheck()) env->ThrowNew(env->FindClass("java/io/IOException"), "Unable to read or save compressed RAW data");
}
// The codec works on full 16-bit samples, so frames need no value analysis before coding.
raw::ValueMap sampleRange() {
    raw::ValueMap map;
    map.maxValue = 0xFFFF;
    map.domain = raw::SampleDomain::forRange(65536);
    return map;
}
// Tile buffers are reused between frames, so coding a frame touches no fresh memory once they have grown.
using Tiles = std::vector<raw::ByteBuf>;
std::mutex tilesLock;
std::vector<Tiles> idleTiles;
constexpr size_t maximumIdleTiles = 3;
Tiles acquireTiles() {
    std::lock_guard lock(tilesLock);
    if (idleTiles.empty()) return {};
    Tiles found = std::move(idleTiles.back());
    idleTiles.pop_back();
    return found;
}
void releaseTiles(Tiles tiles) {
    if (tiles.empty()) return;
    std::lock_guard lock(tilesLock);
    if (idleTiles.size() >= maximumIdleTiles) idleTiles.erase(idleTiles.begin());
    idleTiles.push_back(std::move(tiles));
}
// Tile output written by the DSP: tile i starts at data + i * slot.
struct DspOutput {
    uint8_t* data = nullptr;
    size_t bytes = 0;
};
struct Encoded {
    Tiles tiles;
    std::vector<uint8_t> codecs;
    size_t count = 0, size = 0;
    DspOutput dsp;
    size_t slot = 0;
    std::vector<int32_t> dspSizes;
    const uint8_t* tileData(size_t i) const { return dsp.data ? dsp.data + i * slot : tiles[i].ptr(); }
    size_t tileSize(size_t i) const { return dsp.data ? size_t(dspSizes[i]) : tiles[i].size; }
};
// Codes every tile of the frame on the calling thread; callers decide how many frames run at once.
Encoded encodeSamples(const raw::SampleSource& source, Tiles tiles) {
    Encoded result;
    result.tiles = std::move(tiles);
    const auto grid = raw::TileGrid::make(source.width, source.height, tileWidth, tileHeight);
    raw::ThreadPool pool(1);
    std::vector<uint32_t> checksums;
    check(raw::encodeFrame(source, sampleRange(), raw::kTileRealtime, false, grid, pool, result.tiles, result.codecs,
        checksums, nullptr));
    result.count = grid.count();
    result.size = tableHeader + result.count * tableEntry;
    for (size_t i = 0; i < result.count; ++i) result.size += result.tiles[i].size;
    check(result.size <= maximumBytes);
    return result;
}
size_t rowSize(int w, int format) {
    check(format >= 0 && format <= 2 && (format != 1 || w % 4 == 0));
    return format == 1 ? size_t(w) / 4 * 5 : format == 2 ? size_t(w) / 2 * 3 : size_t(w) * 2;
}
bool property(const char* name, bool fallback) {
    char value[PROP_VALUE_MAX] = {};
    if (__system_property_get(name, value) <= 0) return fallback;
    return std::strcmp(value, "0") != 0;
}
// Burst coding entry points handed from the renderer library to the burst archive library through Kotlin.
struct DspBurstCoder {
    uint32_t version;
    void* (*allocate)(size_t);
    void (*release)(void*);
    int (*encode)(const uint8_t*, int, const int32_t*, uint8_t*, int, int32_t*, int, int*);
    int (*decode)(const uint8_t*, int, const int32_t*, int, uint16_t*, int, int*);
};
constexpr uint32_t kDspBurstCoderVersion = 3;
// The DSP coder lives in the renderer library and is handed over at startup; without it, or when the DSP
// is unavailable, frames are coded on the CPU.
using DspCoder = DspBurstCoder;
std::atomic<const DspCoder*> installedDspCoder{nullptr};
const DspCoder* dspCoder() { return installedDspCoder.load(std::memory_order_acquire); }
// Largest stream the realtime tile codec can produce for one tile, plus the bit writer's slack, as the
// DSP checks it.
size_t dspSlotBytes() {
    const size_t planeSamples = size_t((tileWidth + 1) / 2) * ((tileHeight + 1) / 2);
    const size_t maximum = 5 + (planeSamples * 4 / 16 + 4) * 33 + 64;
    return (maximum + 127) / 128 * 128;
}
std::mutex dspOutputLock;
std::vector<DspOutput> idleDspOutputs;
constexpr size_t maximumIdleDspOutputs = 1;
DspOutput acquireDspOutput(const DspCoder& coder, size_t bytes) {
    {
        std::lock_guard lock(dspOutputLock);
        while (!idleDspOutputs.empty()) {
            const DspOutput found = idleDspOutputs.back();
            idleDspOutputs.pop_back();
            if (found.bytes == bytes) return found;
            coder.release(found.data);
        }
    }
    DspOutput output;
    output.data = static_cast<uint8_t*>(coder.allocate(bytes));
    output.bytes = output.data ? bytes : 0;
    return output;
}
void releaseDspOutput(DspOutput output) {
    const DspCoder* coder = dspCoder();
    if (!output.data || !coder) return;
    std::lock_guard lock(dspOutputLock);
    if (idleDspOutputs.size() >= maximumIdleDspOutputs) {
        coder->release(idleDspOutputs.front().data);
        idleDspOutputs.erase(idleDspOutputs.begin());
    }
    idleDspOutputs.push_back(output);
}
void releaseIdleDspOutputs() {
    const DspCoder* coder = dspCoder();
    std::vector<DspOutput> released;
    { std::lock_guard lock(dspOutputLock); released.swap(idleDspOutputs); }
    if (coder) for (const auto& output : released) coder->release(output.data);
}
// The size a frame's reduced copy is stored at, and the CFA period it is sampled in.
struct ReducedSize {
    int period, w, h;
};
// The tiles of a w by h frame that the DSP coded into its output from tile `first` on, when every one of them
// is usable: coded, and smaller than its stored form.
bool dspTiles(const DspOutput& output, size_t slot, const std::vector<int32_t>& sizes, size_t first, int w, int h,
              Encoded& result) {
    const auto grid = raw::TileGrid::make(uint32_t(w), uint32_t(h), tileWidth, tileHeight);
    const size_t count = grid.count();
    size_t total = tableHeader + count * tableEntry;
    for (size_t i = 0; i < count; ++i) {
        const uint32_t tx = uint32_t(i % grid.cols), ty = uint32_t(i / grid.cols);
        const size_t tw = std::min(tileWidth, uint32_t(w) - tx * tileWidth);
        const size_t th = std::min(tileHeight, uint32_t(h) - ty * tileHeight);
        const int32_t size = sizes[first + i];
        if (size <= 0 || size_t(size) >= tw * th * 2 || size_t(size) > slot) return false;
        total += size_t(size);
    }
    if (total > maximumBytes) return false;
    result.dsp.data = output.data + first * slot;
    result.dsp.bytes = 0;
    result.slot = slot;
    result.dspSizes.assign(sizes.begin() + ptrdiff_t(first), sizes.begin() + ptrdiff_t(first + count));
    result.codecs.assign(count, raw::kTileRealtime);
    result.count = count;
    result.size = total;
    return true;
}
// Codes a frame on the DSP, together with its reduced copy when it has one. Returns false, with nothing left
// to release, when the CPU must code the frame instead: the DSP is unavailable or failed, or a tile would not
// be smaller than its stored form. A reduced copy the DSP could not code is left with no tiles.
// Set while a frame of this library is on the DSP; frames arriving meanwhile are coded on the CPU.
std::atomic<bool> dspInUse{false};
bool encodeOnDspNow(const uint8_t* input, int w, int h, size_t stride, int format, ReducedSize small, Encoded& result,
                    Encoded& reduced);
bool encodeOnDsp(const uint8_t* input, int w, int h, size_t stride, int format, ReducedSize small, Encoded& result,
                 Encoded& reduced) {
    if (!property("debug.unspektra.burst_dsp", true) || !dspCoder() || dspInUse.exchange(true)) return false;
    const bool coded = encodeOnDspNow(input, w, h, size_t(stride), format, small, result, reduced);
    dspInUse = false;
    return coded;
}
bool encodeOnDspNow(const uint8_t* input, int w, int h, size_t stride, int format, ReducedSize small, Encoded& result,
                    Encoded& reduced) {
    const DspCoder* coder = dspCoder();
    const auto grid = raw::TileGrid::make(uint32_t(w), uint32_t(h), tileWidth, tileHeight);
    const bool shrink = small.w != w || small.h != h;
    const size_t reducedCount =
        shrink ? raw::TileGrid::make(uint32_t(small.w), uint32_t(small.h), tileWidth, tileHeight).count() : 0;
    const size_t frameCount = grid.count(), count = frameCount + reducedCount, slot = dspSlotBytes();
    if (count * slot > size_t(INT32_MAX)) return false;
    DspOutput output = acquireDspOutput(*coder, count * slot);
    if (!output.data) return false;
    const size_t rawBytes = size_t(h - 1) * stride + rowSize(w, format);
    const int32_t layout[10] = {w, h, int32_t(stride), format, int32_t(tileWidth), int32_t(tileHeight), int32_t(slot),
        small.period, small.w, small.h};
    std::vector<int32_t> sizes(count, -1);
    int computeUs = 0;
    const auto started = std::chrono::steady_clock::now();
    const int error = coder->encode(input, int(rawBytes), layout, output.data, int(count * slot), sizes.data(),
        int(count), &computeUs);
    if (error == -4) {
        // The DSP is busy with another frame; this one is coded on the CPU meanwhile.
        releaseDspOutput(output);
        return false;
    }
    if (error == -3) {
        // The DSP did not answer; it may still write this memory, so it is never reused.
        recordNativeDiagnostic(ANDROID_LOG_WARN, "BurstDsp", "DSP burst coding timed out; coding on the CPU");
        return false;
    }
    if (error != 0 || !dspTiles(output, slot, sizes, 0, w, h, result)) {
        if (error != 0)
            recordNativeDiagnostic(ANDROID_LOG_WARN, "BurstDsp", "DSP burst coding failed (%d); coding on the CPU", error);
        result = Encoded();
        releaseDspOutput(output);
        return false;
    }
    // The frame's tiles own the output; the reduced copy's tiles point into it.
    result.dsp = output;
    if (shrink && !dspTiles(output, slot, sizes, frameCount, small.w, small.h, reduced)) reduced = Encoded();
    if (property("debug.unspektra.burst_perf", false)) {
        const double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - started).count();
        recordNativeDiagnostic(ANDROID_LOG_INFO, "BurstDsp",
            "frame %dx%d format=%d tiles=%zu reduced_tiles=%zu bytes=%zu dsp_ms=%.2f compute_ms=%.2f",
            w, h, format, frameCount, reduced.count, result.size + reduced.size, ms, computeUs / 1000.0);
    }
    return true;
}
void writePayload(const Encoded& encoded, uint8_t* output) {
    put16(output, tileWidth); put16(output + 2, tileHeight); put32(output + 4, uint32_t(encoded.count));
    uint8_t* entry = output + tableHeader;
    uint8_t* data = entry + encoded.count * tableEntry;
    for (size_t i = 0; i < encoded.count; ++i, entry += tableEntry) {
        const size_t size = encoded.tileSize(i);
        put32(entry, uint32_t(size));
        entry[4] = encoded.codecs[i]; entry[5] = entry[6] = entry[7] = 0;
        if (size) std::memcpy(data, encoded.tileData(i), size);
        data += size;
    }
}
// Splits a tile payload into its tiles. The payload must stay readable raw::kDecodePadding bytes past its end.
std::vector<raw::TileRef> parsePayload(const uint8_t* data, size_t size, int w, int h, raw::TileGrid& grid) {
    check(size >= tableHeader);
    const uint32_t tw = read16(data), th = read16(data + 2), count = read32(data + 4);
    check(tw >= 16 && tw <= raw::kMaxTileWidth && th >= 2 && th <= 1024 && !(tw & 1) && !(th & 1));
    grid = raw::TileGrid::make(uint32_t(w), uint32_t(h), tw, th);
    check(count == grid.count() && (size - tableHeader) / tableEntry >= count);
    std::vector<raw::TileRef> tiles(count);
    const uint8_t* entry = data + tableHeader;
    const uint8_t* next = entry + size_t(count) * tableEntry;
    size_t left = size - tableHeader - size_t(count) * tableEntry;
    for (uint32_t i = 0; i < count; ++i, entry += tableEntry) {
        const size_t bytes = read32(entry);
        const uint8_t codec = entry[4];
        check((codec == raw::kTileRealtime || codec == raw::kTileStored) && bytes <= left);
        tiles[i] = {next, bytes, codec};
        next += bytes;
        left -= bytes;
    }
    check(left == 0);
    return tiles;
}
class SampleRows final : public raw::RowSink {
public:
    SampleRows(uint8_t* output, int width) : output(output), width(size_t(width)) {}
    void write(uint32_t y, uint32_t x, uint32_t count, const uint16_t* samples) override {
        std::memcpy(output + (y * width + x) * 2, samples, size_t(count) * 2);
    }
private:
    uint8_t* output;
    size_t width;
};
void decodeSamples(const uint8_t* data, size_t size, int w, int h, uint8_t* output) {
    raw::TileGrid grid;
    const auto tiles = parsePayload(data, size, w, h, grid);
    raw::ThreadPool pool(1);
    SampleRows rows(output, w);
    check(raw::decodeFrame(sampleRange(), grid, tiles, rows, pool, nullptr, nullptr));
}
raw::SampleSource samples(const uint8_t* data, int w, int h, size_t stride, int format) {
    raw::SampleSource source;
    source.width = uint32_t(w);
    source.height = uint32_t(h);
    source.layout = format == 1 ? raw::SampleLayout::Mipi10 : format == 2 ? raw::SampleLayout::Mipi12 : raw::SampleLayout::U16LE;
    source.bits = format == 1 ? 10 : format == 2 ? 12 : 16;
    source.rows.resize(size_t(h));
    for (int y = 0; y < h; ++y) source.rows[size_t(y)] = data + size_t(y) * stride;
    return source;
}
uint16_t sampleAt(const uint8_t* line, int x, int format) {
    if (format == 1) {
        const auto* group = line + size_t(x / 4) * 5;
        const int index = x & 3;
        return uint16_t(unsigned(group[index]) << 2 | (group[4] >> (index * 2) & 3));
    }
    if (format == 2) {
        const auto* pair = line + size_t(x / 2) * 3;
        return x & 1 ? uint16_t(unsigned(pair[1]) << 4 | pair[2] >> 4) : uint16_t(unsigned(pair[0]) << 4 | (pair[2] & 15));
    }
    return uint16_t(line[size_t(x) * 2] | line[size_t(x) * 2 + 1] << 8);
}
void writeHeader(uint8_t* bytes, int w, int h, int period, int pw, int ph, size_t full, size_t preview) {
    std::memset(bytes, 0, headerSize);
    std::copy(signature.begin(), signature.end(), bytes);
    put32(bytes + 8, w); put32(bytes + 12, h); put32(bytes + 16, period);
    put32(bytes + 20, pw); put32(bytes + 24, ph); put32(bytes + 28, uint32_t(full)); put32(bytes + 32, uint32_t(preview));
}
struct Header {
    int w, h, period, pw, ph;
    size_t full, preview;
    Header(const uint8_t* bytes, size_t size) {
        check(size >= headerSize && std::equal(signature.begin(), signature.end(), bytes));
        w = int(read32(bytes + 8)); h = int(read32(bytes + 12));
        period = int(read32(bytes + 16)); pw = int(read32(bytes + 20)); ph = int(read32(bytes + 24));
        full = read32(bytes + 28); preview = read32(bytes + 32);
        pixels(w, h); pixels(pw, ph);
        check(read32(bytes + 36) == 0 && period >= 2 && period <= 16 && !(period & 1));
        check(pw <= w && ph <= h && pw <= 768 && ph <= 768 && pw % period == 0 && ph % period == 0);
        check(full >= tableHeader && full <= size - headerSize &&
            preview == size - headerSize - full && (preview == 0 || preview >= headerSize + tableHeader));
        check(preview > 0 || (w == pw && h == ph));
    }
};
// A frame's bytes with the decoder's padding: in memory the DSP shares when it can decode, so the DSP and
// the CPU decoder read the same copy.
struct FrameBytes {
    const DspCoder* coder;
    uint8_t* shared = nullptr;
    Bytes heap;
    FrameBytes(const DspCoder* coder, size_t bytes) : coder(coder) {
        if (coder) shared = static_cast<uint8_t*>(coder->allocate(bytes));
        if (!shared) heap.resize(bytes);
    }
    ~FrameBytes() {
        if (shared) coder->release(shared);
    }
    FrameBytes(const FrameBytes&) = delete;
    FrameBytes& operator=(const FrameBytes&) = delete;
    uint8_t* data() { return shared ? shared : heap.data(); }
};
// Decodes a frame's tiles on the DSP from the whole frame in memory the DSP shares, readable for bytes.
// Returns false when the frame has to be decoded on the CPU.
bool decodeOnDsp(const DspCoder& coder, const uint8_t* data, size_t bytes, const Header& header, uint8_t* output) {
    raw::TileGrid grid;
    const auto tiles = parsePayload(data + headerSize, header.full, header.w, header.h, grid);
    std::vector<int32_t> layout{header.w, header.h, int32_t(grid.tileWidth), int32_t(grid.tileHeight),
        int32_t(tiles.size())};
    layout.reserve(5 + tiles.size() * 2);
    for (const auto& tile : tiles) {
        // The DSP decodes the tiles of the realtime codec.
        if (tile.codec != raw::kTileRealtime || tile.size < 5) return false;
        layout.push_back(int32_t(tile.data - data));
        layout.push_back(int32_t(tile.size));
    }
    int computeUs = 0;
    const auto started = std::chrono::steady_clock::now();
    const int error = coder.decode(data, int(bytes), layout.data(), int(layout.size()),
        reinterpret_cast<uint16_t*>(output), header.w * header.h, &computeUs);
    if (error != 0) {
        // -8: the DSP is decoding another frame or is unavailable.
        if (error != -8)
            recordNativeDiagnostic(ANDROID_LOG_WARN, "BurstDsp", "DSP burst decoding failed (%d); decoding on the CPU", error);
        return false;
    }
    if (property("debug.unspektra.burst_perf", false)) {
        const double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - started).count();
        recordNativeDiagnostic(ANDROID_LOG_INFO, "BurstDsp", "decode %dx%d tiles=%zu dsp_ms=%.2f compute_ms=%.2f",
            header.w, header.h, tiles.size(), ms, computeUs / 1000.0);
    }
    if (property("debug.unspektra.burst_dsp_check", false)) {
        Bytes cpu(size_t(header.w) * header.h * 2);
        const auto cpuStarted = std::chrono::steady_clock::now();
        decodeSamples(data + headerSize, header.full, header.w, header.h, cpu.data());
        const double ms = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - cpuStarted).count();
        size_t differing = 0;
        for (size_t i = 0; i < cpu.size(); i += 2) differing += cpu[i] != output[i] || cpu[i + 1] != output[i + 1];
        recordNativeDiagnostic(ANDROID_LOG_INFO, "BurstDsp", "decode check %dx%d: %zu of %zu samples differ, cpu_ms=%.2f",
            header.w, header.h, differing, cpu.size() / 2, ms);
    }
    return true;
}
Bytes preview(const Bytes& bytes) {
    const Header header(bytes.data(), bytes.size());
    if (header.preview == 0) return bytes;
    Bytes result(bytes.begin() + headerSize + header.full, bytes.end());
    const Header small(result.data(), result.size());
    check(small.w == header.pw && small.h == header.ph && small.period == header.period && small.preview == 0);
    raw::TileGrid grid;
    parsePayload(result.data() + headerSize, small.full, small.w, small.h, grid);
    return result;
}
jlong Java_com_unspektrawesome_burst_RawFrameCompression_encode(JNIEnv* env, jobject, jobject source, jint w, jint h, jint stride, jint format, jint block) {
    try {
        pixels(w, h);
        const size_t row = rowSize(w, format);
        check(block >= 1 && block <= 8);
        const int period = block * 2;
        check(period <= w && period <= h && stride >= int(row));
        const auto* input = direct(env, source, size_t(h - 1) * stride + row);
        const int factor = std::max(1, (std::max(w, h) + 767) / 768);
        const int pw = std::max(period, w / factor / period * period), ph = std::max(period, h / factor / period * period);
        const bool shrink = w != pw || h != ph;
        // The frame's reduced copy, coded on the CPU.
        auto reduceOnCpu = [&] {
            std::vector<uint16_t> small(pixels(pw, ph));
            for (int y = 0; y < ph; ++y) {
                const int sy = std::min(h - period, int(int64_t(y / period) * h / (ph / period)) / period * period) + y % period;
                const auto* line = input + size_t(sy) * stride;
                for (int x = 0; x < pw; ++x) {
                    const int sx = std::min(w - period, int(int64_t(x / period) * w / (pw / period)) / period * period) + x % period;
                    small[size_t(y) * pw + x] = sampleAt(line, sx, format);
                }
            }
            return encodeSamples(samples(reinterpret_cast<const uint8_t*>(small.data()), pw, ph, size_t(pw) * 2, 0), {});
        };
        auto differingTiles = [](const Encoded& cpu, const Encoded& dsp) {
            size_t differing = cpu.count == dsp.count && cpu.size == dsp.size ? 0 : 1;
            for (size_t i = 0; i < cpu.count && i < dsp.count; ++i) {
                if (cpu.codecs[i] != dsp.codecs[i] || cpu.tileSize(i) != dsp.tileSize(i) ||
                    std::memcmp(cpu.tileData(i), dsp.tileData(i), cpu.tileSize(i)) != 0) ++differing;
            }
            return differing;
        };
        Encoded encoded, small;
        if (!encodeOnDsp(input, w, h, size_t(stride), format, {period, pw, ph}, encoded, small)) {
            encoded = encodeSamples(samples(input, w, h, size_t(stride), format), acquireTiles());
        } else if (property("debug.unspektra.burst_dsp_check", false)) {
            const auto cpu = encodeSamples(samples(input, w, h, size_t(stride), format), {});
            const size_t differing = differingTiles(cpu, encoded);
            const size_t reducedDiffering = small.count != 0 ? differingTiles(reduceOnCpu(), small) : 0;
            recordNativeDiagnostic(ANDROID_LOG_INFO, "BurstDsp",
                "frame check %dx%d format=%d: %zu of %zu tiles differ, reduced %dx%d: %zu of %zu tiles differ",
                w, h, format, differing, encoded.count, pw, ph, reducedDiffering, small.count);
        }
        Bytes reduced;
        if (shrink) {
            if (small.count == 0) small = reduceOnCpu();
            reduced.resize(headerSize + small.size);
            writeHeader(reduced.data(), pw, ph, period, pw, ph, small.size, 0);
            writePayload(small, reduced.data() + headerSize);
        }
        check(headerSize + encoded.size + reduced.size() <= maximumBytes);
        auto result = std::make_unique<Frame>();
        result->size = headerSize + encoded.size + reduced.size();
        result->data = std::make_unique_for_overwrite<uint8_t[]>(result->size);
        auto* bytes = result->data.get();
        writeHeader(bytes, w, h, period, pw, ph, encoded.size, reduced.size());
        writePayload(encoded, bytes + headerSize);
        if (!reduced.empty()) std::memcpy(bytes + headerSize + encoded.size, reduced.data(), reduced.size());
        releaseTiles(std::move(encoded.tiles));
        releaseDspOutput(encoded.dsp);
        return reinterpret_cast<jlong>(result.release());
    } catch (...) { failure(env); return 0; }
}
void Java_com_unspektrawesome_burst_RawFrameCompression_copy(JNIEnv* env, jobject, jobject source, jobject destination, jint w, jint h, jint stride, jint format) {
    try {
        pixels(w, h);
        const size_t row = rowSize(w, format);
        check(stride >= int(row));
        const auto* input = direct(env, source, size_t(h - 1) * stride + row);
        auto* output = direct(env, destination, row * h);
        for (int y = 0; y < h; ++y) std::memcpy(output + size_t(y) * row, input + size_t(y) * stride, row);
    } catch (...) { failure(env); }
}
void Java_com_unspektrawesome_burst_RawFrameCompression_pack(JNIEnv* env, jobject, jobject source, jobject destination, jint w, jint h, jint stride, jint format) {
    try {
        pixels(w, h);
        check((format == 1 && w % 4 == 0) || (format == 2 && w % 2 == 0));
        check(stride >= w * 2);
        const auto* input = direct(env, source, size_t(h - 1) * stride + size_t(w) * 2);
        auto* output = direct(env, destination, raw_packing::packedRowBytes(w, format) * h);
        raw_packing::packRows(input, size_t(stride), output, w, h, format);
    } catch (...) { failure(env); }
}
jobject Java_com_unspektrawesome_burst_RawFrameCompression_rawBuffer(JNIEnv* env, jclass, jint w, jint h) {
    AHardwareBuffer* buffer = nullptr;
    try {
        pixels(w, h);
        AHardwareBuffer_Desc description{};
        description.width = uint32_t(w);
        description.height = uint32_t(h);
        description.layers = 1;
        description.format = rawSensorFormat;
        description.usage = AHARDWAREBUFFER_USAGE_CPU_READ_OFTEN | AHARDWAREBUFFER_USAGE_CPU_WRITE_OFTEN |
            AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE;
        if (AHardwareBuffer_allocate(&description, &buffer) != 0 || !buffer)
            throw std::runtime_error("Unable to allocate a RAW graphics buffer");
        jobject result = AHardwareBuffer_toHardwareBuffer(env, buffer);
        AHardwareBuffer_release(buffer);
        return result;
    } catch (...) { failure(env); return nullptr; }
}
jobject Java_com_unspektrawesome_burst_RawFrameCompression_unpack14(JNIEnv* env, jclass, jobject source, jobject destination, jint w, jint h, jint stride) {
    try {
        pixels(w, h);
        const size_t row = raw_packing::packed14RowBytes(w);
        check(w % 4 == 0 && stride >= int(row));
        const auto* input = direct(env, source, size_t(h - 1) * stride + row);
        AHardwareBuffer* buffer = AHardwareBuffer_fromHardwareBuffer(env, destination);
        AHardwareBuffer_Desc description{};
        AHardwareBuffer_describe(buffer, &description);
        check(description.width == uint32_t(w) && description.height == uint32_t(h) && description.stride >= uint32_t(w));
        void* address = nullptr;
        if (AHardwareBuffer_lock(buffer, AHARDWAREBUFFER_USAGE_CPU_WRITE_OFTEN, -1, nullptr, &address) != 0 || !address)
            throw std::runtime_error("Unable to write a RAW graphics buffer");
        for (int y = 0; y < h; ++y)
            raw_packing::unpack14Row(input + size_t(y) * stride, static_cast<uint16_t*>(address) + size_t(y) * description.stride, w);
        // Unlocking hands the samples to the GPU; the second lock keeps them readable on the CPU.
        if (AHardwareBuffer_unlock(buffer, nullptr) != 0 ||
            AHardwareBuffer_lock(buffer, AHARDWAREBUFFER_USAGE_CPU_READ_OFTEN, -1, nullptr, &address) != 0 || !address)
            throw std::runtime_error("Unable to read a RAW graphics buffer");
        return env->NewDirectByteBuffer(address, jlong(description.stride) * 2 * h);
    } catch (...) { failure(env); return nullptr; }
}
void Java_com_unspektrawesome_burst_RawFrameCompression_endRead(JNIEnv* env, jclass, jobject buffer) {
    AHardwareBuffer_unlock(AHardwareBuffer_fromHardwareBuffer(env, buffer), nullptr);
}
jobject Java_com_unspektrawesome_burst_RawFrameCompression_payload(JNIEnv* env, jobject, jlong handle, jboolean reduced) {
    try {
        auto* value = reinterpret_cast<Frame*>(handle);
        check(value != nullptr && value->size >= headerSize);
        const size_t full = read32(value->data.get() + 28), preview = read32(value->data.get() + 32);
        check(headerSize + full + preview == value->size);
        if (reduced && preview > 0)
            return env->NewDirectByteBuffer(value->data.get() + headerSize + full, jlong(preview));
        return env->NewDirectByteBuffer(value->data.get(), jlong(value->size));
    } catch (...) { failure(env); return nullptr; }
}
void Java_com_unspektrawesome_burst_RawFrameCompression_release(JNIEnv*, jobject, jlong handle) { delete reinterpret_cast<Frame*>(handle); }
void Java_com_unspektrawesome_burst_RawFrameCompression_releaseScratch(JNIEnv*, jobject) {
    std::vector<Tiles> released;
    { std::lock_guard lock(tilesLock); released.swap(idleTiles); }
    releaseIdleDspOutputs();
}
void Java_com_unspektrawesome_burst_RawFrameCompression_decode(JNIEnv* env, jobject, jbyteArray encoded, jobject destination) {
    try {
        const auto length = env->GetArrayLength(encoded);
        check(length > 0 && size_t(length) <= maximumBytes);
        const DspCoder* coder = property("debug.unspektra.burst_decode_dsp", true) ? dspCoder() : nullptr;
        const size_t padded = size_t(length) + raw::kDecodePadding;
        FrameBytes bytes(coder, padded);
        env->GetByteArrayRegion(encoded, 0, length, reinterpret_cast<jbyte*>(bytes.data()));
        check(!env->ExceptionCheck());
        std::memset(bytes.data() + length, 0, raw::kDecodePadding);
        const Header header(bytes.data(), size_t(length));
        const size_t size = pixels(header.w, header.h) * 2;
        check(env->GetDirectBufferCapacity(destination) == jlong(size));
        auto* output = direct(env, destination, size);
        if (bytes.shared && decodeOnDsp(*coder, bytes.shared, padded, header, output)) return;
        decodeSamples(bytes.data() + headerSize, header.full, header.w, header.h, output);
    } catch (...) { failure(env); }
}
void Java_com_unspektrawesome_burst_RawFrameCompression_useDspCoder(JNIEnv*, jobject, jlong coder) {
    const auto* table = reinterpret_cast<const DspCoder*>(static_cast<intptr_t>(coder));
    if (table && table->version == kDspBurstCoderVersion && table->allocate && table->release && table->encode &&
        table->decode)
        installedDspCoder.store(table, std::memory_order_release);
}
jbyteArray Java_com_unspektrawesome_burst_RawFrameCompression_preview(JNIEnv* env, jobject, jbyteArray encoded) {
    try { return toJava(env, preview(fromJava(env, encoded))); }
    catch (...) { failure(env); return nullptr; }
}
}

bool registerPanorama(JNIEnv* environment);
bool registerMultiFrameMerge(JNIEnv* environment);
bool registerDngPreview(JNIEnv* environment);

extern "C" JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
    const JNINativeMethod methods[] = {
        {"encode", "(Ljava/nio/ByteBuffer;IIIII)J", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_encode)},
        {"copy", "(Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;IIII)V", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_copy)},
        {"pack", "(Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;IIII)V", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_pack)},
        {"rawBuffer", "(II)Landroid/hardware/HardwareBuffer;", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_rawBuffer)},
        {"endRead", "(Landroid/hardware/HardwareBuffer;)V", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_endRead)},
        {"unpack14", "(Ljava/nio/ByteBuffer;Landroid/hardware/HardwareBuffer;III)Ljava/nio/ByteBuffer;", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_unpack14)},
        {"payload", "(JZ)Ljava/nio/ByteBuffer;", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_payload)},
        {"release", "(J)V", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_release)},
        {"releaseScratch", "()V", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_releaseScratch)},
        {"decode", "([BLjava/nio/ByteBuffer;)V", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_decode)},
        {"preview", "([B)[B", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_preview)},
        {"useDspCoder", "(J)V", reinterpret_cast<void*>(Java_com_unspektrawesome_burst_RawFrameCompression_useDspCoder)},
    };
    if (!authorizeNativeHost(env) || !registerNativeMethods(env, "com/unspektrawesome/burst/RawFrameCompression", methods) ||
        !registerPanorama(env) || !registerMultiFrameMerge(env) || !registerDngPreview(env)) return JNI_ERR;
    return initializeNativeDiagnostics(vm, env) ? JNI_VERSION_1_6 : JNI_ERR;
}
