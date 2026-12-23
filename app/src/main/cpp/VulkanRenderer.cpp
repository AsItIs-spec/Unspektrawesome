#include "NativeBindings.h"
#include "SpektraAndroidParamsLayout.h"
#define VK_USE_PLATFORM_ANDROID_KHR 1

#include <jni.h>
#include "VulkanDiagnostics.h"
#include "RawUploadPool.h"

#include <android/hardware_buffer.h>
#include <android/hardware_buffer_jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <android/bitmap.h>
#include <sys/system_properties.h>
#include <vulkan/vulkan.h>

#include <algorithm>
#include <array>
#include <chrono>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <limits>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>
#include <time.h>

#include "histogram_compute_spv.h"
#include "raw_image_probe_compute_spv.h"
#include "isp_preview_image_compute_spv.h"
#include "isp_preview_buffer_compute_spv.h"
#include "isp_preview_meter_image_compute_spv.h"
#include "isp_preview_meter_buffer_compute_spv.h"
#include "present_fragment_spv.h"
#include "present_vertex_spv.h"
#include "video_fragment_spv.h"
#include "VideoOutput.h"
#include "preview_bilinear_bilinear_compute_spv.h"
#include "preview_bilinear_raw_image_compute_spv.h"
#include "preview_bilinear_mhc_compute_spv.h"
#include "preview_bilinear_mhc_raw_image_compute_spv.h"
#include "preview_bilinear_meter_fixed_compute_spv.h"
#include "preview_bilinear_meter_image_fixed_compute_spv.h"
#include "preview_bilinear_meter_remosaic_compute_spv.h"
#include "preview_bilinear_shading_compute_spv.h"
#include "preview_bilinear_shading_raw_image_compute_spv.h"
#include "capture_color_compute_spv.h"
#include "capture_color_diagnostic_compute_spv.h"
#include "capture_comparison_samples_compute_spv.h"
#include "shadhi_luma_compute_spv.h"
#include "shadhi_bilateral_compute_spv.h"
#include "shadow_color_compute_spv.h"
#include "post_chroma_denoise_compute_spv.h"
#include "video_chroma_compute_spv.h"
#include "stabilized_warp_compute_spv.h"
#include "stabilized_warp_grid_compute_spv.h"
#include "raw_hot_pixels_compute_spv.h"
#include "raw_hot_pixels_image_compute_spv.h"
#include "focus_peaking_compute_spv.h"
#include "preview_average_compute_spv.h"
#include "focus_peaking_overlay_compute_spv.h"
#include "focus_loupe_prepare_compute_spv.h"
#include "focus_loupe_demosaic_compute_spv.h"
#include "focus_loupe_light_compute_spv.h"
#include "focus_loupe_remosaic_compute_spv.h"
#include "focus_loupe_score_compute_spv.h"
#include "focus_loupe_finish_compute_spv.h"
#include "focus_loupe_fragment_spv.h"
#include "FocusLoupe.h"
#include "amz_demosaic_load_buffer_compute_spv.h"
#include "amz_demosaic_load_image_compute_spv.h"
#include "amz_demosaic_p1_compute_spv.h"
#include "amz_demosaic_p1_tx_compute_spv.h"
#include "amz_demosaic_p2_compute_spv.h"
#include "amz_demosaic_p2_tx_compute_spv.h"
#include "amz_demosaic_p3_compute_spv.h"
#include "amz_demosaic_p3_tx_compute_spv.h"
#include "amz_demosaic_p4_compute_spv.h"
#include "amz_demosaic_p4_tx_compute_spv.h"
#include "amz_demosaic_p5_compute_spv.h"
#include "amz_demosaic_p5_tx_compute_spv.h"
#include "amz_demosaic_p6_compute_spv.h"
#include "amz_demosaic_p6_tx_compute_spv.h"
#include "amz_demosaic_p7_compute_spv.h"
#include "amz_demosaic_p7_tx_compute_spv.h"
#include "amz_demosaic_p8_compute_spv.h"
#include "amz_demosaic_p8_tx_compute_spv.h"
#include "amz_demosaic_p9_compute_spv.h"
#include "amz_demosaic_p9_tx_compute_spv.h"
#include "amz_demosaic_p10_compute_spv.h"
#include "amz_demosaic_p10_tx_compute_spv.h"
#include "amz_demosaic_p11_compute_spv.h"
#include "amz_demosaic_p11_tx_compute_spv.h"
#include "amz_demosaic_p12_compute_spv.h"
#include "amz_demosaic_p12_tx_compute_spv.h"
#include "hr_input_compute_spv.h"
#include "hr_input_raw_image_compute_spv.h"
#include "hr.h"
#include "SpektraVulkanRenderer.h"
#include "SpektraProfileCurves.h"
#include "PipelineCache.h"
#include "CooperativeCompute.h"
#include "NativeDiagnostics.h"
#include "RawPreviewMetrics.h"
#include "GpuPerformanceSession.h"
#include <atomic>
#include "RawPreviewQuality.h"
#include "RawPreviewCompatibility.h"
#include "CameraBayerBridge.h"
#include "dsp/HexagonDsp.h"
#include "preview_bayer_cell_input_0_compute_spv.h"
#include "preview_bayer_cell_input_1_compute_spv.h"
#include "preview_bayer_cell_input_2_compute_spv.h"
#include "preview_bayer_cell_input_3_compute_spv.h"
#include "preview_bayer_cell_compat_0_fixed_compute_spv.h"
#include "preview_bayer_cell_compat_1_fixed_compute_spv.h"
#include "preview_bayer_cell_compat_2_fixed_compute_spv.h"
#include "preview_bayer_cell_compat_3_fixed_compute_spv.h"
#include "preview_bilinear_cells_meter_compute_spv.h"
#include "preview_bayer_cell_raster_fragment_spv.h"
#include "recording_downsample_input_0_compute_spv.h"
#include "recording_downsample_input_1_compute_spv.h"
#include "recording_downsample_input_2_compute_spv.h"
#include "recording_downsample_tile_0_compute_spv.h"
#include "recording_downsample_tile_1_compute_spv.h"
#include "recording_downsample_tile_2_compute_spv.h"
#include "recording_downsample_compat_0_fixed_compute_spv.h"
#include "recording_downsample_compat_1_fixed_compute_spv.h"
#include "recording_downsample_compat_2_fixed_compute_spv.h"
#include "recording_downsample_raster_fragment_spv.h"
#include "recording_native_input_0_0_compute_spv.h"
#include "recording_native_input_0_1_compute_spv.h"
#include "recording_native_input_0_2_compute_spv.h"
#include "recording_native_input_1_0_compute_spv.h"
#include "recording_native_input_1_1_compute_spv.h"
#include "recording_native_input_1_2_compute_spv.h"
#include "recording_native_compact_0_0_compute_spv.h"
#include "recording_native_compact_0_1_compute_spv.h"
#include "recording_native_compact_0_2_compute_spv.h"
#include "recording_native_compact_1_0_compute_spv.h"
#include "recording_native_compact_1_1_compute_spv.h"
#include "recording_native_compact_1_2_compute_spv.h"
#include "recording_native_compat_0_0_fixed_compute_spv.h"
#include "recording_native_compat_0_1_fixed_compute_spv.h"
#include "recording_native_compat_0_2_fixed_compute_spv.h"
#include "recording_native_compat_1_0_fixed_compute_spv.h"
#include "recording_native_compat_1_1_fixed_compute_spv.h"
#include "recording_native_compat_1_2_fixed_compute_spv.h"
#include "recording_native_compat_nodcp_0_0_fixed_compute_spv.h"
#include "recording_native_compat_nodcp_0_1_fixed_compute_spv.h"
#include "recording_native_compat_nodcp_0_2_fixed_compute_spv.h"
#include "recording_native_compat_nodcp_1_0_fixed_compute_spv.h"
#include "recording_native_compat_nodcp_1_1_fixed_compute_spv.h"
#include "recording_native_compat_nodcp_1_2_fixed_compute_spv.h"
#include "recording_native_compat_compact_0_0_fixed_compute_spv.h"
#include "recording_native_compat_compact_0_1_fixed_compute_spv.h"
#include "recording_native_compat_compact_0_2_fixed_compute_spv.h"
#include "recording_native_compat_compact_1_0_fixed_compute_spv.h"
#include "recording_native_compat_compact_1_1_fixed_compute_spv.h"
#include "recording_native_compat_compact_1_2_fixed_compute_spv.h"
#include "recording_native_compat_compact_nodcp_0_0_fixed_compute_spv.h"
#include "recording_native_compat_compact_nodcp_0_1_fixed_compute_spv.h"
#include "recording_native_compat_compact_nodcp_0_2_fixed_compute_spv.h"
#include "recording_native_compat_compact_nodcp_1_0_fixed_compute_spv.h"
#include "recording_native_compat_compact_nodcp_1_1_fixed_compute_spv.h"
#include "recording_native_compat_compact_nodcp_1_2_fixed_compute_spv.h"
#include "preview_bilinear_recording_meter_compute_spv.h"
#include "preview_bilinear_light_0_0_compute_spv.h"
#include "preview_bilinear_light_0_1_compute_spv.h"
#include "preview_bilinear_light_1_0_compute_spv.h"
#include "preview_bilinear_light_1_1_compute_spv.h"
#include "preview_bilinear_light_remosaic_fixed_compute_spv.h"
#include "preview_bilinear_compat_0_0_fixed_compute_spv.h"
#include "preview_bilinear_compat_0_1_fixed_compute_spv.h"
#include "preview_bilinear_compat_0_2_fixed_compute_spv.h"
#include "preview_bilinear_compat_1_0_fixed_compute_spv.h"
#include "preview_bilinear_compat_1_1_fixed_compute_spv.h"
#include "preview_bilinear_compat_1_2_fixed_compute_spv.h"
#include "preview_bilinear_compat_2_0_fixed_compute_spv.h"
#include "preview_bilinear_compat_2_1_fixed_compute_spv.h"
#include "preview_bilinear_compat_2_2_fixed_compute_spv.h"
#include "preview_bilinear_light_fast_0_compute_spv.h"
#include "preview_bilinear_light_raster_0_fragment_spv.h"
#include "preview_bilinear_light_fast_1_compute_spv.h"
#include "preview_bilinear_light_raster_1_fragment_spv.h"
#include "preview_bilinear_light_fast_2_compute_spv.h"
#include "preview_bilinear_light_raster_2_fragment_spv.h"
#include "preview_bilinear_fast_0_compute_spv.h"
#include "preview_bilinear_fast_1_compute_spv.h"
#include "preview_bilinear_fast_2_compute_spv.h"
#include "preview_bilinear_raster_0_fragment_spv.h"
#include "preview_bilinear_raster_1_fragment_spv.h"
#include "preview_bilinear_raster_2_fragment_spv.h"
#include "bayer_remosaic_compute_spv.h"
#include "bayer_remosaic_raw_image_compute_spv.h"
#include "preview_native_prefilter_0_compute_spv.h"
#include "preview_native_prefilter_1_compute_spv.h"
#include "preview_native_prefilter_2_compute_spv.h"
#include "preview_native_format_0_compute_spv.h"
#include "preview_native_format_1_compute_spv.h"
#include "preview_native_format_2_compute_spv.h"
#include "raw_area_weights_compute_spv.h"
#include "raw_area_format_0_compute_spv.h"
#include "raw_area_format_1_compute_spv.h"
#include "raw_area_format_2_compute_spv.h"
#include "raw_unpack_format_0_compute_spv.h"
#include "raw_unpack_format_1_compute_spv.h"
#include "raw_unpack_format_2_compute_spv.h"

extern "C" bool SpektraFilmRenderVulkanImagesWithRendererNative(
    spektrafilm::VulkanRenderer* renderer,
    VkImage sourceImage,
    VkImage destinationImage,
    uint32_t width,
    uint32_t height,
    const void* paramsData,
    size_t paramsSize,
    double timeSeconds,
    bool optimizePreview,
    const char** errorMessage,
    VkBuffer exposureRange = VK_NULL_HANDLE,
    spektrafilm::ExternalImageViews views = {},
    bool videoEffects = false);

namespace {

constexpr uint32_t kFramesInFlight = 2;
constexpr jint kWarmupStepCount = 55;
constexpr jint kExportWarmupStepCount = 41;
constexpr VkDeviceSize kRawParametersSize = 80;
constexpr VkDeviceSize kRawColorWbShiftOffset = 160 + 2048 * sizeof(float);
constexpr VkDeviceSize kRawColorWbProtectionOffset = kRawColorWbShiftOffset + 16;
constexpr VkDeviceSize kRawColorParametersSize = kRawColorWbProtectionOffset + 32;
constexpr VkDeviceSize kPinholeGeometryParametersSize = 96 + 32 + 33 * 48;
constexpr VkDeviceSize kGeometryParametersSize = kPinholeGeometryParametersSize + 48;
constexpr VkDeviceSize kSpektraFilmParametersSize = kSpektraAndroidParamsSize;
constexpr VkDeviceSize kMeterPixelsSize = 256u * 256u * 4u * sizeof(float);
constexpr VkDeviceSize kIspParametersSize = 80 + 256 * 16;
constexpr uint32_t kRecordingTileSharedBytes = 24u * 9u * (4u * sizeof(float) + sizeof(uint32_t));
constexpr float kLensSwitchRevealSeconds = 0.22f;

struct ExposureMeterExchange {
    int64_t requestId = 0;
    int32_t method = 0;
    float x = -1.0f;
    float y = -1.0f;
    int32_t reserved = 0;
    int64_t resultId = 0;
    double correctionEv = 0.0;
};
static_assert(sizeof(ExposureMeterExchange) == 40);

bool serialRawPreview()
{
    char value[PROP_VALUE_MAX]{};
    __system_property_get("debug.unspektra.serial_raw", value);
    return value[0] == '1';
}

enum class RawImportKind {
    None,
    Buffer,
    Image,
};

struct RawParameters {
    int32_t dimensions[4];
    int32_t layoutInfo[4];
    float blackLevel[4];
    float whiteLevel[4];
    int32_t remosaic[4]{1, 0, 0, 0};
};

static_assert(sizeof(RawParameters) == kRawParametersSize);

struct GeometryParameters {
    float sourceCrop[4];
    float activeArray[4];
    int32_t transform[4];
    float target[4];
    float calibrationArray[4];
    int32_t rawBounds[4];
    float stabilization[4]{};
    float stabilizationBounds[4]{};
    float stabilizationRows[33][3][4]{};
    float stabilizationIntrinsics[4]{};
    float stabilizationRadial[4]{};
    float stabilizationTangential[4]{};
};

static_assert(sizeof(GeometryParameters) == kGeometryParametersSize);

GeometryParameters readGeometry(const void* address, jlong capacity, const RawParameters& raw)
{
    if (address == nullptr || (capacity != 64 && capacity != 96 && capacity != kPinholeGeometryParametersSize &&
        capacity < static_cast<jlong>(kGeometryParametersSize)))
        throw std::runtime_error("Invalid geometry parameter buffer");
    GeometryParameters geometry{};
    if (capacity == 64) {
        std::memcpy(&geometry, address, 64);
        std::memcpy(geometry.calibrationArray, geometry.activeArray, sizeof(geometry.activeArray));
        geometry.rawBounds[2] = raw.dimensions[0];
        geometry.rawBounds[3] = raw.dimensions[1];
    } else if (capacity == 96) {
        std::memcpy(&geometry, address, 96);
    } else if (capacity == kPinholeGeometryParametersSize) {
        std::memcpy(&geometry, address, kPinholeGeometryParametersSize);
        geometry.stabilization[3] = 0.0f;
    } else {
        std::memcpy(&geometry, address, sizeof(geometry));
    }
    if (geometry.stabilization[0] != 0.0f) {
        if (geometry.stabilization[0] != 1.0f || !std::isfinite(geometry.stabilization[1]) ||
            !std::isfinite(geometry.stabilization[2]) || geometry.stabilization[2] <= 0.0f)
            throw std::runtime_error("Invalid stabilization readout");
        for (const auto& matrix : geometry.stabilizationRows)
            for (const auto& row : matrix)
                for (float value : row) if (!std::isfinite(value))
                    throw std::runtime_error("Invalid stabilization transform");
        for (float value : geometry.stabilizationBounds) if (!std::isfinite(value))
            throw std::runtime_error("Invalid stabilization bounds");
        for (size_t axis = 0; axis < 2; ++axis)
            if (geometry.stabilizationBounds[axis] < 0.0f || geometry.stabilizationBounds[axis + 2] <= 0.0f ||
                geometry.stabilizationBounds[axis] + geometry.stabilizationBounds[axis + 2] > 1.0001f)
                throw std::runtime_error("Invalid stabilization bounds");
        if (geometry.stabilization[3] != 0.0f) {
            if (geometry.stabilization[3] != 1.0f || geometry.stabilizationIntrinsics[0] <= 0.0f ||
                geometry.stabilizationIntrinsics[1] <= 0.0f)
                throw std::runtime_error("Invalid stabilization transform");
            for (float value : geometry.stabilizationIntrinsics) if (!std::isfinite(value))
                throw std::runtime_error("Invalid stabilization transform");
            for (float value : geometry.stabilizationRadial) if (!std::isfinite(value))
                throw std::runtime_error("Invalid stabilization transform");
            for (float value : geometry.stabilizationTangential) if (!std::isfinite(value))
                throw std::runtime_error("Invalid stabilization transform");
        }
    }
    return geometry;
}

void validateRawBounds(const GeometryParameters& geometry, const RawParameters& raw)
{
    const auto& bounds = geometry.rawBounds;
    if (bounds[0] < 0 || bounds[1] < 0 || bounds[2] < 2 || bounds[3] < 2 ||
        static_cast<int64_t>(bounds[0]) + bounds[2] > raw.dimensions[0] ||
        static_cast<int64_t>(bounds[1]) + bounds[3] > raw.dimensions[1])
        throw std::runtime_error("Invalid RAW processing bounds");
}

struct PreviewPresentation {
    float aspect = 1.0f;
    std::array<float, 4> crop{0.0f, 0.0f, 1.0f, 1.0f};
};

// How much wider than tall each output pixel covers on the sensor. Above 1 when the picture of an anamorphic lens
// is stretched back to its true width; rounding of ordinary output sizes counts as 1.
float geometryDesqueeze(const RawParameters& raw, const GeometryParameters& geometry)
{
    const bool swapped = geometry.transform[0] == 1 || geometry.transform[0] == 3;
    const float outputX = static_cast<float>(swapped ? geometry.transform[3] : geometry.transform[2]);
    const float outputY = static_cast<float>(swapped ? geometry.transform[2] : geometry.transform[3]);
    const float cropX = geometry.sourceCrop[2] * static_cast<float>(raw.dimensions[0]);
    const float cropY = geometry.sourceCrop[3] * static_cast<float>(raw.dimensions[1]);
    if (outputX <= 0.0f || outputY <= 0.0f || cropX <= 0.0f || cropY <= 0.0f) return 1.0f;
    const float desqueeze = (outputX / cropX) / (outputY / cropY);
    return std::isfinite(desqueeze) && std::fabs(desqueeze - 1.0f) >= 0.02f ? desqueeze : 1.0f;
}

PreviewPresentation previewPresentation(const RawParameters& raw, const GeometryParameters& geometry)
{
    const auto& active = geometry.activeArray;
    const auto& source = geometry.sourceCrop;
    float x = (source[0] - active[0]) / active[2];
    float y = (source[1] - active[1]) / active[3];
    float width = source[2] / active[2];
    float height = source[3] / active[3];
    float aspect = active[2] * raw.dimensions[0] * geometryDesqueeze(raw, geometry) / (active[3] * raw.dimensions[1]);
    switch (geometry.transform[0]) {
        case 1: {
            const float previousX = x;
            x = 1.0f - y - height;
            y = previousX;
            std::swap(width, height);
            aspect = 1.0f / aspect;
            break;
        }
        case 2:
            x = 1.0f - x - width;
            y = 1.0f - y - height;
            break;
        case 3: {
            const float previousX = x;
            x = y;
            y = 1.0f - previousX - width;
            std::swap(width, height);
            aspect = 1.0f / aspect;
            break;
        }
        default: break;
    }
    if (geometry.transform[1] != 0) x = 1.0f - x - width;
    return {aspect, {x, y, width, height}};
}

void require(VkResult result, const char* operation)
{
    if (result != VK_SUCCESS)
        throw std::runtime_error(std::string(operation) + " failed (" +
                                 std::to_string(result) + ")");
}

bool containsExtension(
    const std::vector<VkExtensionProperties>& extensions,
    const char* name)
{
    return std::any_of(
        extensions.begin(), extensions.end(),
        [name](const VkExtensionProperties& extension) {
            return std::strcmp(extension.extensionName, name) == 0;
        });
}

VkShaderModule makeShader(
    VkDevice device,
    const uint32_t* code,
    size_t wordCount)
{
    VkShaderModuleCreateInfo info{VK_STRUCTURE_TYPE_SHADER_MODULE_CREATE_INFO};
    info.codeSize = wordCount * sizeof(uint32_t);
    info.pCode = code;
    VkShaderModule module = VK_NULL_HANDLE;
    require(vkCreateShaderModule(device, &info, nullptr, &module),
            "vkCreateShaderModule");
#if defined(UNSPEKTRA_VULKAN_VALIDATION)
    const std::pair<const uint32_t*, const char*> names[]{
        {kPreviewBilinearSpirv.data(), "RAW preview buffer"},
        {kPreviewBilinearImageSpirv.data(), "RAW preview image"},
        {kCaptureColorSpirv.data(), "Capture color"},
        {kAmzLoadBufferSpirv.data(), "AMZ load buffer"},
        {kAmzLoadImageSpirv.data(), "AMZ load image"},
        {kHrInputBufferSpirv.data(), "Highlight recovery input buffer"},
        {kHrInputImageSpirv.data(), "Highlight recovery input image"},
    };
    for (const auto& [words, name] : names) {
        if (code == words) nameDiagnosticShader(device, module, name);
    }
#endif
    return module;
}

class VulkanRenderer {
public:
    explicit VulkanRenderer(const std::string& cachePath) : cachePath_(cachePath)
    {
        createInstance();
    }

    ~VulkanRenderer()
    {
        clearSurface();
        destroyDevice();
        validation_.detach(instance_);
        if (instance_ != VK_NULL_HANDLE)
            vkDestroyInstance(instance_, nullptr);
    }

    std::shared_ptr<RawUploadPool> rawUploads() const { return rawUploads_; }

    std::string preparationIdentity() const
    {
        return pipelineCache_.preparationIdentity() + (lightweightRawPreview() ? "/lightweight" : "/filtered") +
            (compatibleRawPreview() ? "/compatible" : "/ordinary") +
            (compatibleNativeRecordingCompute() ? "/native-recording-compatible" : "/native-recording-ordinary");
    }

    bool loadedPipelineCache() const { return pipelineCache_.loadedCompatibleData; }

    std::array<jlong, 5> pipelineCreationStats() const
    {
        return {pipelineCreationStats_.feedbackEnabled ? 1 : 0,
            static_cast<jlong>(pipelineCreationStats_.created.load(std::memory_order_relaxed)),
            static_cast<jlong>(pipelineCreationStats_.cacheHits.load(std::memory_order_relaxed)),
            static_cast<jlong>(pipelineCreationStats_.cacheMisses.load(std::memory_order_relaxed)),
            static_cast<jlong>(pipelineCreationStats_.unreported.load(std::memory_order_relaxed))};
    }

    bool warmUp(bool preview, uint32_t step, int32_t part = -1)
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        camera_gpu::ExportScope exportScope(!preview);
        try {
            if (device_ == VK_NULL_HANDLE) {
                try {
                    selectDeviceAndQueue();
                    createDeviceResources();
                } catch (...) {
                    destroyDevice();
                    throw;
                }
            }
            if (!preview && captureColorPipeline_ == VK_NULL_HANDLE) {
                captureColorPipeline_ = createComputeProgram(
                    kCaptureColorSpirv.data(), kCaptureColorSpirv.size(), nullptr);
            }
            pipelineCache_.refresh();
            if (step > 0 && step <= 24) {
                if (!spektraRenderer_->prepareStartupPipelines(preview, step - 1, part))
                    throw std::runtime_error(spektraRenderer_->lastError());
            } else if (step == 25) {
                ensureShadowPipelines(preview);
            } else if (step == 26 && preview) {
                ensureFocusPreviewPipelines();
                ensureFocusLoupePipelines();
                ensureFocusLoupeDrawPipeline();
                ensureVideoChromaPipeline();
                prepareHotPixelPipeline(false);
                prepareHotPixelPipeline(true);
            } else if (step == 28 && !preview) {
                ensureChromaDenoisePipeline();
                prepareHotPixelPipeline(false);
                prepareHotPixelPipeline(true);
            } else if (step >= 29 && step <= 36 && !preview) {
                ensureAmazePipelines((step - 29) / 2, (step - 29) % 2, true);
            } else if (step == 37 && preview) {
                for (size_t input = 0; input < meterPipelines_.size(); ++input) prepareMeterPipeline(input);
                prepareRawImageProbe();
            } else if (step >= 38 && step <= 40) {
                for (size_t input = 0; input < 3; ++input) for (bool identity : {false, true})
                    for (int mode : preview ? std::array<int, 2>{1, 2} : std::array<int, 2>{0, 0})
                        prepareRemosaicPipeline(step - 36, identity, input, mode);
            } else if (step >= 41 && step <= 52 && preview) {
                prepareRawPreviewPipelines((step - 41) / 4, (step - 41) % 4);
            } else if (step == 53 && preview) {
                prepareHistogramProgram();
            } else if (step == 54 && preview && !compatibleRawPreview()) {
                // GPUs on the compatibility path compile these programs only when the ISP viewfinder is used.
                prepareIspPipelines();
            }
            pipelineCache_.save();
            setDiagnostic("Vulkan startup pipelines prepared");
            return true;
        } catch (const std::exception& error) {
            pipelineCache_.save();
            setDiagnostic(error.what());
            return false;
        }
    }

    bool setSurface(JNIEnv* environment, jobject surfaceObject)
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        const auto started = std::chrono::steady_clock::now();
        bool reused = device_ != VK_NULL_HANDLE;
        clearSurface();
        rejectedCameraImports_.clear();
        rejectedDspImports_.clear();
        reportedDspFormat_ = -1;
        rejectedRawImports_.clear();
        resetRawImageValidation();
        reportedCameraFormat_ = -1;
        if (surfaceObject == nullptr) {
            setDiagnostic("Surface detached");
            return true;
        }

        window_ = ANativeWindow_fromSurface(environment, surfaceObject);
        if (window_ == nullptr) {
            setDiagnostic("Surface does not provide an ANativeWindow");
            return false;
        }

        try {
            VkAndroidSurfaceCreateInfoKHR surfaceInfo{
                VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR};
            surfaceInfo.window = window_;
            require(vkCreateAndroidSurfaceKHR(
                        instance_, &surfaceInfo, nullptr, &surface_),
                    "vkCreateAndroidSurfaceKHR");
            if (device_ != VK_NULL_HANDLE) {
                VkBool32 supported = VK_FALSE;
                if (vkGetPhysicalDeviceSurfaceSupportKHR(physicalDevice_, queueFamily_, surface_, &supported) != VK_SUCCESS || !supported)
                    destroyDevice();
            }
            if (device_ == VK_NULL_HANDLE) {
                reused = false;
                selectDeviceAndQueue();
                createDeviceResources();
            }
            createSwapchain();
            recordNativeDiagnostic(ANDROID_LOG_INFO, "CameraStartup", "Surface ready: device_reused=%d setup_ms=%.1f",
                reused ? 1 : 0, std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - started).count());
            setDiagnostic("Vulkan RAW preview surface ready: " +
                std::to_string(swapchainExtent_.width) + "x" +
                std::to_string(swapchainExtent_.height));
            return true;
        } catch (const std::exception& error) {
            setDiagnostic(error.what());
            clearSurface();
            destroyDevice();
            return false;
        }
    }

    // The clock-holding job only helps video, where recording load spikes. Other modes let the GPU clock follow its load.
    void setGpuPerformanceAllowed(bool allowed)
    {
        gpuPerformanceAllowed_.store(allowed, std::memory_order_relaxed);
    }

    // Time one camera frame may take, so slower helpers can be replaced before they lower the frame rate.
    void setFrameBudgetNs(int64_t budgetNs)
    {
        frameBudgetNs_.store(std::max<int64_t>(0, budgetNs), std::memory_order_relaxed);
    }

    void setGpuPerformanceActive(bool active)
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        if (active && device_ != VK_NULL_HANDLE && swapchain_ != VK_NULL_HANDLE)
            gpuPerformance_.start(physicalDevice_, queueFamily_);
        else
            gpuPerformance_.stop();
    }

    jintArray histogramPixels(JNIEnv* environment, float cropAspect)
    {
        return histogramSamples(environment, cropAspect, 0, false);
    }

    jintArray histogramBins(JNIEnv* environment, float cropAspect, int64_t generation)
    {
        return histogramSamples(environment, cropAspect, generation, true);
    }

    int64_t previewSnapshot(JNIEnv* environment, jobject bitmap)
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        AndroidBitmapInfo info{};
        if (!hasPresentedFrame_ || !lastCleanPreviewImage_ ||
            AndroidBitmap_getInfo(environment, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
            info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || !info.width || !info.height ||
            info.width > 1536 || info.height > 1536) return 0;
        PreviewTexture target;
        VkCommandBuffer command = VK_NULL_HANDLE;
        VkFence fence = VK_NULL_HANDLE;
        void* pixels = nullptr;
        bool submitted = false;
        auto cleanup = [&] {
            if (pixels) AndroidBitmap_unlockPixels(environment, bitmap);
            if (fence) vkDestroyFence(device_, fence, nullptr);
            if (command) vkFreeCommandBuffers(device_, commandPool_, 1, &command);
            destroyPreviewTexture(target);
        };
        try {
            VkFormatProperties sourceFormat{}, targetFormat{};
            vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_R16G16B16A16_SFLOAT, &sourceFormat);
            vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_R8G8B8A8_UNORM, &targetFormat);
            if (!(sourceFormat.optimalTilingFeatures & VK_FORMAT_FEATURE_BLIT_SRC_BIT) ||
                !(sourceFormat.optimalTilingFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) ||
                !(targetFormat.optimalTilingFeatures & VK_FORMAT_FEATURE_BLIT_DST_BIT))
                throw std::runtime_error("Unable to save panorama");
            ensurePreviewTexture(target, info.width, info.height, VK_FORMAT_R8G8B8A8_UNORM,
                VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
            makeBuffer(VkDeviceSize(info.width) * info.height * 4, VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                target.staging, target.stagingMemory, &target.mapped);
            VkCommandBufferAllocateInfo allocate{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
            allocate.commandPool = commandPool_; allocate.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY; allocate.commandBufferCount = 1;
            require(vkAllocateCommandBuffers(device_, &allocate, &command), "Allocate preview snapshot commands");
            VkFenceCreateInfo fenceInfo{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
            require(vkCreateFence(device_, &fenceInfo, nullptr, &fence), "Create preview snapshot fence");
            VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
            begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
            require(vkBeginCommandBuffer(command, &begin), "Begin preview snapshot");
            std::array<VkImageMemoryBarrier, 2> barriers{};
            for (auto& barrier : barriers) {
                barrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
                barrier.srcQueueFamilyIndex = barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            }
            auto& source = barriers[0];
            source.image = lastCleanPreviewImage_; source.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
            source.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
            source.srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            source.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
            auto& destination = barriers[1];
            destination.image = target.image; destination.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            destination.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL; destination.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
            vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
                0, 0, nullptr, 0, nullptr, 2, barriers.data());
            const float aspect = float(info.width) / info.height;
            const float visibleWidth = std::min(1.f, aspect / lastPresentation_.aspect);
            const float visibleHeight = std::min(1.f, lastPresentation_.aspect / aspect);
            const auto& crop = lastPresentation_.crop;
            auto coordinate = [](float p, float origin, float extent, uint32_t size) {
                return std::clamp(int32_t(std::round((p - origin) / extent * size)), 0, int32_t(size));
            };
            VkImageBlit blit{};
            blit.srcSubresource = blit.dstSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
            blit.srcOffsets[0] = {std::min(coordinate((1 - visibleWidth) * .5f, crop[0], crop[2], processingWidth_), int32_t(processingWidth_) - 1),
                std::min(coordinate((1 - visibleHeight) * .5f, crop[1], crop[3], processingHeight_), int32_t(processingHeight_) - 1), 0};
            blit.srcOffsets[1] = {std::max(blit.srcOffsets[0].x + 1, coordinate((1 + visibleWidth) * .5f, crop[0], crop[2], processingWidth_)),
                std::max(blit.srcOffsets[0].y + 1, coordinate((1 + visibleHeight) * .5f, crop[1], crop[3], processingHeight_)), 1};
            blit.dstOffsets[1] = {int32_t(info.width), int32_t(info.height), 1};
            vkCmdBlitImage(command, source.image, source.newLayout, target.image, destination.newLayout, 1, &blit, VK_FILTER_LINEAR);
            source.oldLayout = source.newLayout; source.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            source.srcAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
            source.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            destination.oldLayout = destination.newLayout; destination.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
            destination.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT; destination.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
            vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                0, 0, nullptr, 0, nullptr, 2, barriers.data());
            VkBufferImageCopy copy{};
            copy.imageSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1}; copy.imageExtent = {info.width, info.height, 1};
            vkCmdCopyImageToBuffer(command, target.image, destination.newLayout, target.staging, 1, &copy);
            VkMemoryBarrier readable{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            readable.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT; readable.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
            vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, 1, &readable, 0, nullptr, 0, nullptr);
            require(vkEndCommandBuffer(command), "End preview snapshot");
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO}; submit.commandBufferCount = 1; submit.pCommandBuffers = &command;
            { std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                require(vkQueueSubmit(queue_, 1, &submit, fence), "Submit preview snapshot"); }
            submitted = true;
            require(vkWaitForFences(device_, 1, &fence, VK_TRUE, UINT64_MAX), "Read preview snapshot");
            if (AndroidBitmap_lockPixels(environment, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) throw std::runtime_error("Unable to save panorama");
            for (uint32_t y = 0; y < info.height; ++y)
                std::memcpy(static_cast<char*>(pixels) + size_t(y) * info.stride, static_cast<char*>(target.mapped) + size_t(y) * info.width * 4, size_t(info.width) * 4);
            cleanup();
            return lastPreviewTimestamp_;
        } catch (const std::exception& error) {
            if (submitted) vkWaitForFences(device_, 1, &fence, VK_TRUE, UINT64_MAX);
            cleanup(); setDiagnostic(error.what()); return -1;
        }
    }

    jintArray histogramSamples(JNIEnv* environment, float cropAspect, int64_t generation, bool bins)
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        if (!hasPresentedFrame_ || !std::isfinite(cropAspect) || cropAspect <= 0.0f)
            return nullptr;
        const HistogramKey key{presentationEpoch_, generation, cropAspect, lastPresentation_};
        jintArray completed = nullptr;
        try {
            if (histogramPending_) {
                if (bins) {
                    const VkResult status = vkGetFenceStatus(device_, histogramFence_);
                    if (status == VK_NOT_READY) return nullptr;
                    require(status, "Read histogram fence");
                } else {
                    require(vkWaitForFences(device_, 1, &histogramFence_, VK_TRUE, UINT64_MAX), "Read histogram fence");
                }
                histogramPending_ = false;
                if (bins && histogramBinsRequest_ && histogramKey_ == key) completed = readHistogram(environment, true);
            }
            if (bins && histogramBinsRequest_ && histogramSequence_ == presentedSequence_ && histogramKey_ == key)
                return completed;
            constexpr int32_t edge = 128;
            if (!histogramTexture_.image) {
                VkFormatProperties source{}, target{};
                vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_R16G16B16A16_SFLOAT, &source);
                vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_R8G8B8A8_UNORM, &target);
                if (!(source.optimalTilingFeatures & VK_FORMAT_FEATURE_BLIT_SRC_BIT) ||
                    !(source.optimalTilingFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) ||
                    !(target.optimalTilingFeatures & VK_FORMAT_FEATURE_BLIT_DST_BIT)) return nullptr;
                histogramGpuAvailable_ = (target.optimalTilingFeatures & VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT) != 0;
                ensurePreviewTexture(histogramTexture_, edge, edge, VK_FORMAT_R8G8B8A8_UNORM,
                    VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_SAMPLED_BIT |
                    (histogramGpuAvailable_ ? VK_IMAGE_USAGE_STORAGE_BIT : 0));
            }
            if (!histogramTexture_.staging) {
                makeBuffer(edge * edge * 4, VK_BUFFER_USAGE_TRANSFER_DST_BIT | VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                    VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                    histogramTexture_.staging, histogramTexture_.stagingMemory, &histogramTexture_.mapped);
            }
            if (!histogramFence_) {
                VkFenceCreateInfo info{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
                require(vkCreateFence(device_, &info, nullptr, &histogramFence_), "Reset histogram fence");
            }
            bool gpuBins = bins && histogramGpuAvailable_;
#if !defined(NDEBUG)
            char histogramProperty[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.histogram_cpu", histogramProperty);
            if (histogramProperty[0] == '1') gpuBins = false;
#endif
            if (gpuBins && !histogramDescriptor_) {
                try { prepareHistogramPipeline(); }
                catch (const std::exception& error) {
                    recordNativeDiagnostic(ANDROID_LOG_WARN, "ViewfinderHistogram", "%s", error.what());
                    histogramGpuAvailable_ = false;
                    gpuBins = false;
                }
            }
            require(vkResetCommandBuffer(histogramCommand_, 0), "Reset histogram commands");
            VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
            begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
            require(vkBeginCommandBuffer(histogramCommand_, &begin), "Begin histogram commands");
            std::array<VkImageMemoryBarrier, 2> barriers{};
            for (auto& barrier : barriers) {
                barrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
                barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
                barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            }
            auto& source = barriers[0];
            source.image = lastPresentedImage_;
            source.srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            source.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
            source.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
            source.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
            auto& target = barriers[1];
            target.image = histogramTexture_.image;
            target.srcAccessMask = histogramTexture_.initialized ? VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_SHADER_READ_BIT : 0;
            target.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
            target.oldLayout = histogramTexture_.initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            target.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
            vkCmdPipelineBarrier(histogramCommand_, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT,
                0, 0, nullptr, 0, nullptr, 2, barriers.data());
            // Map the visible crop into the clean processing image, excluding letterboxing and zebra.
            const float visibleWidth = std::min(1.0f, cropAspect / lastPresentation_.aspect);
            const float visibleHeight = std::min(1.0f, lastPresentation_.aspect / cropAspect);
            const auto& crop = lastPresentation_.crop;
            auto coordinate = [](float position, float origin, float extent, uint32_t size) {
                return std::clamp(static_cast<int32_t>(std::round((position - origin) / extent * size)), 0, static_cast<int32_t>(size));
            };
            VkImageBlit blit{};
            blit.srcSubresource = blit.dstSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
            blit.srcOffsets[0] = {
                std::min(coordinate((1.0f - visibleWidth) * 0.5f, crop[0], crop[2], processingWidth_), static_cast<int32_t>(processingWidth_) - 1),
                std::min(coordinate((1.0f - visibleHeight) * 0.5f, crop[1], crop[3], processingHeight_), static_cast<int32_t>(processingHeight_) - 1), 0};
            blit.srcOffsets[1] = {
                std::max(blit.srcOffsets[0].x + 1, coordinate((1.0f + visibleWidth) * 0.5f, crop[0], crop[2], processingWidth_)),
                std::max(blit.srcOffsets[0].y + 1, coordinate((1.0f + visibleHeight) * 0.5f, crop[1], crop[3], processingHeight_)), 1};
            blit.dstOffsets[1] = {edge, edge, 1};
            vkCmdBlitImage(histogramCommand_, lastPresentedImage_, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                histogramTexture_.image, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &blit, VK_FILTER_LINEAR);
            source.srcAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
            source.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            source.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
            source.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            target.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
            target.dstAccessMask = gpuBins ? VK_ACCESS_SHADER_READ_BIT : VK_ACCESS_TRANSFER_READ_BIT;
            target.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
            target.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            vkCmdPipelineBarrier(histogramCommand_, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT,
                0, 0, nullptr, 0, nullptr, 2, barriers.data());
            if (gpuBins) {
                vkCmdFillBuffer(histogramCommand_, histogramTexture_.staging, 0, 768 * sizeof(uint32_t), 0);
                VkMemoryBarrier cleared{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
                cleared.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
                cleared.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
                vkCmdPipelineBarrier(histogramCommand_, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                    0, 1, &cleared, 0, nullptr, 0, nullptr);
                vkCmdBindPipeline(histogramCommand_, VK_PIPELINE_BIND_POINT_COMPUTE, histogramPipeline_);
                vkCmdBindDescriptorSets(histogramCommand_, VK_PIPELINE_BIND_POINT_COMPUTE,
                    histogramPipelineLayout_, 0, 1, &histogramDescriptor_, 0, nullptr);
                vkCmdDispatch(histogramCommand_, edge * edge / 128, 1, 1);
            } else {
                VkBufferImageCopy copy{};
                copy.imageSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
                copy.imageExtent = {edge, edge, 1};
                vkCmdCopyImageToBuffer(histogramCommand_, histogramTexture_.image, VK_IMAGE_LAYOUT_GENERAL,
                    histogramTexture_.staging, 1, &copy);
            }
            VkMemoryBarrier readable{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            readable.srcAccessMask = gpuBins ? VK_ACCESS_SHADER_WRITE_BIT : VK_ACCESS_TRANSFER_WRITE_BIT;
            readable.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
            vkCmdPipelineBarrier(histogramCommand_, gpuBins ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT : VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT,
                0, 1, &readable, 0, nullptr, 0, nullptr);
            require(vkEndCommandBuffer(histogramCommand_), "End histogram commands");
            require(vkResetFences(device_, 1, &histogramFence_), "Reset histogram fence");
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            submit.commandBufferCount = 1;
            submit.pCommandBuffers = &histogramCommand_;
            VkResult submitted;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                submitted = vkQueueSubmit(queue_, 1, &submit, histogramFence_);
            }
            require(submitted, "Submit histogram commands");
            histogramTexture_.initialized = true;
            histogramPending_ = true;
            histogramBinsRequest_ = bins;
            histogramGpuRequest_ = gpuBins;
            histogramKey_ = key;
            histogramSequence_ = presentedSequence_;
            if (bins) return completed;
            require(vkWaitForFences(device_, 1, &histogramFence_, VK_TRUE, UINT64_MAX), "Read histogram fence");
            histogramPending_ = false;
            return readHistogram(environment, false);
        } catch (const std::exception& error) {
            recordNativeDiagnostic(ANDROID_LOG_WARN, "ViewfinderHistogram", "%s", error.what());
            return nullptr;
        }
    }

    bool render(
        JNIEnv* environment,
        jobject hardwareBufferObject,
        jobject packedRawBytesObject,
        jobject rawParametersObject,
        jobject rawColorParametersObject,
        jobject geometryParametersObject,
        jobject spektraFilmParametersObject,
        jobject lensShadingObject,
        int32_t processingWidth,
        int32_t processingHeight,
        jobject performanceOutputObject,
        jobject exposureMeterObject,
        int64_t videoTimestampNs,
        RawUploadPool::Lease* rawUpload, int64_t averageGroup, int averageIndex, int averageCount, int64_t averageRevision,
        int64_t previewTimestampNs,
        jobject ispHardwareBufferObject = nullptr, jobject ispPlanesObject = nullptr, jobject ispParametersObject = nullptr)
    {
        camera_gpu::PreviewScope previewScope;
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        pipelineCache_.refresh();
        RawPreviewCpuTiming timing(performanceOutputObject != nullptr);
        Frame* activeFrame = nullptr;
        bool submitted = false;
        bool rawSubmitted = false;
        DspCellJoin dspJoin;
        std::array<uint64_t, 12> dspCellsKey{};
        // Waits for a DSP remosaic when render() leaves early, and ends its read of a mapped upload.
        struct DspRemosaicJoin {
            DspRemosaic* remosaic = nullptr;
            RawUploadPool::Lease* upload = nullptr;
            ~DspRemosaicJoin()
            {
                if (remosaic) remosaic->wait();
                if (upload) upload->endRead();
            }
        } dspRemosaicJoin;
        int64_t dspMeterRequest = 0;
        // Declared after dspJoin so it is released first; holds the frame until a DSP meter reading has copied it.
        DspMeterHold dspMeterHold;
        bool dspCellsReady = false;
        bool imageAcquired = false;
        try {
            ExposureMeterExchange meter;
            void* meterAddress = nullptr;
            if (exposureMeterObject != nullptr) {
                meterAddress = environment->GetDirectBufferAddress(exposureMeterObject);
                if (!meterAddress || environment->GetDirectBufferCapacity(exposureMeterObject) < static_cast<jlong>(sizeof(meter)))
                    throw std::runtime_error("Exposure meter requires a direct buffer of at least 40 bytes");
                std::memcpy(&meter, meterAddress, sizeof(meter));
                if (meter.method < 0 || meter.method > 1)
                    throw std::runtime_error("Invalid exposure metering method");
                meter.resultId = 0;
                meter.correctionEv = std::numeric_limits<double>::quiet_NaN();
                std::memcpy(meterAddress, &meter, sizeof(meter));
            }
            void* performanceOutput = nullptr;
            void* encoderSubmissionOutput = nullptr;
            void* encoderInputOutput = nullptr;
            void* workPeriodStartOutput = nullptr;
            if (performanceOutputObject != nullptr) {
                performanceOutput = environment->GetDirectBufferAddress(performanceOutputObject);
                if (performanceOutput == nullptr || environment->GetDirectBufferCapacity(performanceOutputObject) < 8)
                    throw std::runtime_error("Preview timing output must be a direct ByteBuffer of at least 8 bytes");
                const double unavailable = -1.0;
                std::memcpy(performanceOutput, &unavailable, sizeof(unavailable));
                if (environment->GetDirectBufferCapacity(performanceOutputObject) >= 16) {
                    encoderSubmissionOutput = static_cast<char*>(performanceOutput) + 8;
                    const int64_t notSubmitted = 0;
                    std::memcpy(encoderSubmissionOutput, &notSubmitted, sizeof(notSubmitted));
                }
                if (environment->GetDirectBufferCapacity(performanceOutputObject) >= 32) {
                    encoderInputOutput = static_cast<char*>(performanceOutput) + 16;
                    const int64_t inputTiming[] = {-1, 0};
                    std::memcpy(encoderInputOutput, inputTiming, sizeof(inputTiming));
                }
                if (environment->GetDirectBufferCapacity(performanceOutputObject) >= 40) {
                    workPeriodStartOutput = static_cast<char*>(performanceOutput) + 32;
                    const int64_t unavailableStart = 0;
                    std::memcpy(workPeriodStartOutput, &unavailableStart, sizeof(unavailableStart));
                }
            }
            if (swapchainRecoveryPending_) recreateSwapchain();
            if (device_ == VK_NULL_HANDLE || swapchain_ == VK_NULL_HANDLE)
                throw std::runtime_error("No Vulkan surface is attached");
            const bool ispInput = ispParametersObject != nullptr;
            if (!ispInput && hardwareBufferObject == nullptr && packedRawBytesObject == nullptr && rawUpload == nullptr)
                throw std::runtime_error("RAW preview has neither a HardwareBuffer nor copied plane bytes");
            if (ispInput && ispHardwareBufferObject == nullptr && ispPlanesObject == nullptr)
                throw std::runtime_error("ISP viewfinder frame has no usable image data");
            if (processingWidth <= 0 || processingHeight <= 0)
                throw std::runtime_error("Processing dimensions must be positive");
            if (gpuPerformanceAllowed_.load(std::memory_order_relaxed))
                gpuPerformance_.start(physicalDevice_, queueFamily_);
            else
                gpuPerformance_.stop();

            void* rawAddress = environment->GetDirectBufferAddress(rawParametersObject);
            jlong rawCapacity = environment->GetDirectBufferCapacity(rawParametersObject);
            void* spektraAddress =
                environment->GetDirectBufferAddress(rawColorParametersObject);
            jlong spektraCapacity =
                environment->GetDirectBufferCapacity(rawColorParametersObject);
            void* geometryAddress =
                environment->GetDirectBufferAddress(geometryParametersObject);
            jlong geometryCapacity =
                environment->GetDirectBufferCapacity(geometryParametersObject);
            void* spektraFilmAddress =
                environment->GetDirectBufferAddress(spektraFilmParametersObject);
            jlong spektraFilmCapacity =
                environment->GetDirectBufferCapacity(spektraFilmParametersObject);
            if (rawAddress == nullptr || (rawCapacity != 64 && rawCapacity <
                    static_cast<jlong>(kRawParametersSize))) {
                throw std::runtime_error(
                    "RAW parameters must be a direct ByteBuffer of at least 64 bytes");
            }
            if (spektraAddress == nullptr || spektraCapacity <
                    static_cast<jlong>(kRawColorParametersSize)) {
                throw std::runtime_error(
                    "RAW color parameters must include the extended V3 response-map block");
            }
            if (spektraFilmAddress == nullptr || spektraFilmCapacity <
                    static_cast<jlong>(kSpektraFilmParametersSize)) {
                throw std::runtime_error(
                    "SpektraFilm parameters must be a direct ByteBuffer of at least 736 bytes");
            }

            std::array<std::byte, kRawColorParametersSize> spektraParameters{};
            std::memcpy(spektraParameters.data(), spektraAddress,
                        spektraParameters.size());
            std::array<std::byte, kSpektraFilmParametersSize> spektraFilmParameters{};
            std::memcpy(spektraFilmParameters.data(), spektraFilmAddress,
                        spektraFilmParameters.size());
            int32_t spektraFilmEnabled = 0;
            std::memcpy(&spektraFilmEnabled, spektraFilmParameters.data(),
                        sizeof(spektraFilmEnabled));
            float shadingWidthValue = 0.0f;
            float shadingHeightValue = 0.0f;
            std::memcpy(&shadingWidthValue, spektraParameters.data() + 136,
                        sizeof(float));
            std::memcpy(&shadingHeightValue, spektraParameters.data() + 140,
                        sizeof(float));
            uint32_t shadingWidth = checkedMapDimension(
                shadingWidthValue, "Lens shading width");
            uint32_t shadingHeight = checkedMapDimension(
                shadingHeightValue, "Lens shading height");
            if ((shadingWidth == 0) != (shadingHeight == 0))
                throw std::runtime_error(
                    "Lens shading width and height must both be zero or positive");
            uint64_t shadingTexels = static_cast<uint64_t>(shadingWidth) *
                                     static_cast<uint64_t>(shadingHeight);
            if (shadingTexels > 1024u * 1024u)
                throw std::runtime_error("Lens shading map is unreasonably large");
            VkDeviceSize shadingBytes = shadingTexels == 0
                ? sizeof(float) * 4
                : shadingTexels * sizeof(float) * 4;
            void* shadingAddress = lensShadingObject == nullptr
                ? nullptr
                : environment->GetDirectBufferAddress(lensShadingObject);
            jlong shadingCapacity = lensShadingObject == nullptr
                ? -1
                : environment->GetDirectBufferCapacity(lensShadingObject);
            if (shadingTexels > 0 &&
                (shadingAddress == nullptr || shadingCapacity <
                    static_cast<jlong>(shadingBytes))) {
                throw std::runtime_error(
                    "Lens shading map must be a direct ByteBuffer containing width times height interleaved R, G-even, G-odd, B float gains");
            }

            RawParameters rawParameters{};
            std::memcpy(&rawParameters, rawAddress, std::min(static_cast<size_t>(rawCapacity), sizeof(rawParameters)));
            if (rawCapacity == 64) rawParameters.remosaic[1] = rawParameters.layoutInfo[2];
            rawParameters.dimensions[2] = processingWidth;
            rawParameters.dimensions[3] = processingHeight;
            validateRawParameters(rawParameters);
            // Hot pixel removal and remosaic rewrite the layout for their GPU outputs. The loupe copies
            // from the camera plane itself, so it keeps the camera's stride, packing and CFA blocks.
            const RawParameters cameraRawParameters = rawParameters;

            Frame& frame = frames_[frameIndex_];
            activeFrame = &frame;
            const auto fenceStarted = timing.now();
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE,
                                    std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences");
            timing.fenceMs = timing.since(fenceStarted);
            if (meterAddress && collectExposureMeter(meter))
                std::memcpy(meterAddress, &meter, sizeof(meter));
            reportPresentSamples(frame);
            collectFocusLoupe(frame);
            if (hasPresentedFrame_ &&
                lastPresentedFrameIndex_ == frameIndex_) {
                hasPresentedFrame_ = false;
                ++presentationEpoch_;
                lastPresentedImage_ = VK_NULL_HANDLE;
            }
            if (!frame.bayerCells || (hardwareBufferObject == nullptr && !frame.dspCells) || !bayerCellRawPreview())
                releaseImportedBuffer(frame);
            releaseIspImage(frame);
            frame.ispActive = ispInput;

            if (processingWidth_ != static_cast<uint32_t>(processingWidth) ||
                processingHeight_ != static_cast<uint32_t>(processingHeight)) {
                require(vkDeviceWaitIdle(device_), "vkDeviceWaitIdle");
                createProcessingImages(
                    static_cast<uint32_t>(processingWidth),
                    static_cast<uint32_t>(processingHeight));
            }
            std::memcpy(&frame.focusStrength, spektraParameters.data() + 68, sizeof(float));
            float videoMode = 0.0f;
            std::memcpy(&videoMode, spektraParameters.data() + 80, sizeof(float));
            const bool photoPeaking = frame.focusStrength > 0.5f && videoMode < 0.5f;
            std::memcpy(&frame.exposureZebra, spektraParameters.data() + 104, sizeof(float));
            const bool hadShadows = frame.shadowStrength > 0.001f;
            std::memcpy(&frame.shadowStrength, spektraParameters.data() + 108, sizeof(float));
            frame.computeDescriptorsDirty |= hadShadows != (frame.shadowStrength > 0.001f);
            if (frame.shadowStrength > 0.001f)
                ensureShadowResources(frame, processingWidth_, processingHeight_, true);
            frame.useSpektraOutput = spektraFilmEnabled != 0 && !photoPeaking;
            if (meter.requestId > 0 && frame.meterPixels == VK_NULL_HANDLE) {
                makeBuffer(kMeterPixelsSize, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
                    frame.meterPixels, frame.meterPixelsMemory, nullptr);
                makeBuffer(sizeof(float), VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                    VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                    frame.meterResult, frame.meterMemory, &frame.meterMapped);
                VkDescriptorBufferInfo info{frame.meterPixels, 0, kMeterPixelsSize};
                VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
                write.dstSet = frame.computeDescriptor;
                write.dstBinding = 11;
                write.descriptorCount = 1;
                write.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
                write.pBufferInfo = &info;
                vkUpdateDescriptorSets(device_, 1, &write, 0, nullptr);
            }
            if (frame.focusStrength > 0.5f) ensureFocusPreviewResources(frame);
            if (frame.useSpektraOutput) ensureSpektraOutput(frame);
            const auto previewGeometry = readGeometry(geometryAddress, geometryCapacity, rawParameters);
            validateRawBounds(previewGeometry, rawParameters);
            const bool stabilized = previewGeometry.stabilization[0] > 0.5f;
            const bool swapsAxes = (previewGeometry.transform[0] & 1) != 0;
            const int32_t sourceWidth = swapsAxes ? processingHeight : processingWidth;
            const int32_t sourceHeight = swapsAxes ? processingWidth : processingHeight;
            // When a recording is at most 1/block of the sensor size, copying one matching sensor site per
            // reduced site gives a Bayer frame at that size with a fraction of the remosaic work.
            const int32_t remosaicBlock = rawParameters.remosaic[0];
            const bool reducedRemosaic = videoOutput_ && !ispInput && remosaicBlock > 1 &&
                rawParameters.remosaic[1] == rawParameters.layoutInfo[2] &&
                rawParameters.remosaic[2] == 0 && rawParameters.remosaic[3] == 0 &&
                previewGeometry.sourceCrop[2] * rawParameters.dimensions[0] >= sourceWidth * remosaicBlock * 0.9999f &&
                previewGeometry.sourceCrop[3] * rawParameters.dimensions[1] >= sourceHeight * remosaicBlock * 0.9999f;
            const int32_t pathWidth = reducedRemosaic ? rawParameters.dimensions[0] / remosaicBlock : rawParameters.dimensions[0];
            const int32_t pathHeight = reducedRemosaic ? rawParameters.dimensions[1] / remosaicBlock : rawParameters.dimensions[1];
            GeometryParameters processingGeometry = previewGeometry;
            const bool downsamplingRaw =
                previewGeometry.sourceCrop[2] * pathWidth > sourceWidth * 1.0001f ||
                previewGeometry.sourceCrop[3] * pathHeight > sourceHeight * 1.0001f;
            // The viewfinder uses the recording programs and film step at every size. Photo preview
            // remosaics only the displayed area, which the recording programs cannot read, and
            // remosaicking the full frame instead is too slow on older devices.
            const bool recordingProcessing = videoOutput_ || rawParameters.remosaic[0] <= 1;
            // On the lightweight path, live stabilization colours the sensor area it needs with the same
            // recording programs, then moves the finished picture by the gyro correction. The filtered
            // path's single-step warp with its prefiltered input measured faster than the extra picture.
            bool stabilizedTwoStage = recordingProcessing && stabilized && !ispInput && lightweightRawPreview();
#if !defined(NDEBUG)
            char warpOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.stabilized_warp", warpOverride);
            if (warpOverride[0] == '0') stabilizedTwoStage = false;
#endif
            const float footprint = std::max(
                previewGeometry.sourceCrop[2] * pathWidth / sourceWidth,
                previewGeometry.sourceCrop[3] * pathHeight / sourceHeight);
            // ISP frames are already demosaicked; only the ISP program reads them.
            const bool recordingDownsample = recordingProcessing && downsamplingRaw && !ispInput;
            const bool recordingNative = recordingProcessing && !downsamplingRaw && (!stabilized || stabilizedTwoStage) && !ispInput;
            frame.computeDescriptorsDirty |= frame.stabilizedStage.active != stabilizedTwoStage;
            frame.stabilizedStage.active = stabilizedTwoStage;
            bool recordingTile = false;
            if (recordingDownsample) {
                // The shared-row tile avoids rereading sensor rows per pixel at every reduction ratio.
                recordingTile = (!stabilized || stabilizedTwoStage) && recordingTileSupported();
#if !defined(NDEBUG)
                char recordingOverride[PROP_VALUE_MAX]{};
                __system_property_get("debug.unspektra.recording_filter", recordingOverride);
                if (std::strcmp(recordingOverride, "reference") == 0) recordingTile = false;
#endif
            }
            frame.computeDescriptorsDirty |= frame.recordingDownsample != recordingDownsample ||
                frame.recordingNative != recordingNative;
            frame.recordingDownsample = recordingDownsample;
            frame.recordingNative = recordingNative;
            frame.recordingTile = recordingTile;
            frame.useSharedRawTile =
                !stabilized &&
                std::abs(previewGeometry.sourceCrop[2] * pathWidth - sourceWidth) < 0.01f &&
                std::abs(previewGeometry.sourceCrop[3] * pathHeight - sourceHeight) < 0.01f;
            frame.reusePreviewShading = optimizedRawPreview() && !ispInput;
            const bool stabilizationPrefilter = stabilized && !stabilizedTwoStage && videoOutput_ && !downsamplingRaw &&
                !lightweightRawPreview() && frame.reusePreviewShading;

            shadingBytes = calibrationTableBytes(spektraParameters, shadingTexels, shadingAddress, shadingCapacity);
            updateLensShadingBuffer(frame,
                shadingTexels > 0 || shadingBytes > sizeof(float) * 4 ? shadingAddress : nullptr, shadingBytes);

            const bool previousTextureShading = frame.textureShading;
            const bool previousUnpackRaw = frame.unpackRaw;
            const bool previousAreaPrefilter = frame.areaPrefilter;
            const bool previousMhcPrefilter = frame.mhcPrefilter;
            frame.textureShading = frame.reusePreviewShading && lensTextureSupported_;
#if !defined(NDEBUG)
            char textureOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.preview_texture", textureOverride);
            if (textureOverride[0] == '0') frame.textureShading = false;
#endif
            if (frame.textureShading) {
                try {
                    prepareLensTexture(frame, std::max(shadingWidth, 1u), std::max(shadingHeight, 1u));
                } catch (const std::exception& error) {
                    destroyPreviewTexture(frame.lensTexture);
                    frame.computeDescriptorsDirty = true;
                    lensTextureSupported_ = false;
                    frame.textureShading = false;
                    recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                        "Using buffered lens shading: %s", error.what());
                }
            }

            const auto uploadStarted = timing.now();
            bool imported = false;
            const bool lightweightPreview = lightweightRawPreview();
            if (ispInput) {
                frame.unpackRaw = false;
                frame.areaPrefilter = false;
                frame.mhcPrefilter = false;
                frame.nativeRawQuad = false;
                frame.rasterRaw = false;
                frame.useSharedRawTile = false;
                frame.remosaic.enabled = false;
                frame.remosaic.previewSized = false;
                frame.hotPixels.enabled = false;
                prepareIspInput(environment, ispHardwareBufferObject, ispPlanesObject, ispParametersObject, frame);
                frame.previewPipeline = frame.ispImageInput ? isp_.imagePipeline : isp_.bufferPipeline;
                frame.computeDescriptorsDirty = true;
                timing.uploadMs = timing.since(uploadStarted);
            } else {
            int inputMode = -1;
#if !defined(NDEBUG)
            char inputOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.preview_input", inputOverride);
            if (inputOverride[0] >= '0' && inputOverride[0] <= '2') inputMode = inputOverride[0] - '0';
#endif
            AHardwareBuffer_Desc cameraDescription{};
            AHardwareBuffer* cameraBuffer = hardwareBufferObject ?
                AHardwareBuffer_fromHardwareBuffer(environment, hardwareBufferObject) : nullptr;
            if (cameraBuffer) AHardwareBuffer_describe(cameraBuffer, &cameraDescription);
            float hotPixelRemoval = 0.0f, noiseS = 0.0f, noiseO = 0.0f;
            std::memcpy(&hotPixelRemoval, spektraParameters.data() + 12, sizeof(float));
            std::memcpy(&noiseS, spektraParameters.data() + 116, sizeof(float));
            std::memcpy(&noiseO, spektraParameters.data() + 120, sizeof(float));
            const std::array<uint64_t, 12> cameraImportKey{
                static_cast<uint64_t>(rawParameters.dimensions[0]), static_cast<uint64_t>(rawParameters.dimensions[1]),
                static_cast<uint64_t>(rawParameters.layoutInfo[0]), static_cast<uint64_t>(rawParameters.layoutInfo[1]),
                cameraDescription.format, cameraDescription.usage, cameraDescription.width, cameraDescription.height,
                cameraDescription.stride, cameraDescription.layers, static_cast<uint64_t>(rawParameters.layoutInfo[2]),
                (lightweightRawPreview() ? 0u : 1u) + (recordingDownsample ? 2u : 0u) + (recordingNative ? 4u : 0u) +
                (hotPixelRemoval > 0.5f ? 8u : 0u)};
            const bool cellsInput = !imported && inputMode != 0 && inputMode != 1 && bayerCellRawPreview() &&
                rawParameters.remosaic[0] <= 1 && !compatibleRawPreview() &&
                (hotPixelRemoval <= 0.5f || (rawParameters.remosaic[2] == 0 && rawParameters.remosaic[3] == 0));
            const bool cellsEligible = cellsInput && (!stabilized || recordingDownsample);
            // Two-stage stabilization records natively and moves the finished picture afterwards, so the
            // native recording program can read DSP cells as well.
            const bool dspEligible = cellsInput && (!stabilized || recordingDownsample || (stabilizedTwoStage && recordingNative));
            const float cellFootprint = std::max(previewGeometry.sourceCrop[2] * rawParameters.dimensions[0] / sourceWidth,
                previewGeometry.sourceCrop[3] * rawParameters.dimensions[1] / sourceHeight);
            // The recording filter reads every Bayer quad. At large reductions in the viewfinder, cells
            // average blocks of at most half an output pixel instead, so the filter reads a fraction of
            // the cells with nearly the same result. Recordings and the exposure zebra, which must see
            // single clipped sites, keep every quad.
            const int cellStep = recordingDownsample ?
                (videoOutput_ || frame.exposureZebra > 0.5f ? 2 : std::max(2, static_cast<int>(std::floor(cellFootprint * 0.25f)) * 2)) :
                std::max(2, static_cast<int>(std::ceil(cellFootprint * 0.5f)) * 2);
            // The DSP builds the cells from the CPU-visible RAW plane, which leaves the GPU free.
            if (dspEligible && packedRawBytesObject &&
                DspCellBuilder::supports(rawParameters.dimensions[0], rawParameters.dimensions[1], cellStep,
                    rawParameters.layoutInfo[1], previewGeometry.rawBounds, hotPixelRemoval > 0.5f) &&
                dspCellRawPreview() &&
                std::find(rejectedDspImports_.begin(), rejectedDspImports_.end(), cameraImportKey) == rejectedDspImports_.end()) {
                try {
                    if (!frame.dspCells) frame.dspCells = std::make_unique<DspCellBuilder>();
                    AHardwareBuffer* cells = frame.dspCells->sample(
                        static_cast<const uint8_t*>(environment->GetDirectBufferAddress(packedRawBytesObject)),
                        static_cast<size_t>(std::max<jlong>(0, environment->GetDirectBufferCapacity(packedRawBytesObject))),
                        cameraBuffer,
                        rawParameters.dimensions[0], rawParameters.dimensions[1], cellStep,
                        rawParameters.layoutInfo[1], rawParameters.layoutInfo[0], rawParameters.layoutInfo[2],
                        rawParameters.blackLevel, rawParameters.whiteLevel,
                        previewGeometry.rawBounds, hotPixelRemoval > 0.5f, noiseS, noiseO);
                    importRawBuffer(environment, nullptr, nullptr, rawParameters, frame, nullptr, cells);
                    frame.bayerCells = true;
                    // The DSP may still be writing the cells; render() waits before submitting GPU work.
                    dspJoin.builder = frame.dspCells.get();
                    dspCellsKey = cameraImportKey;
                    timing.cameraGpuMs = 0.0;
                    imported = true;
                    if (reportedDspFormat_ != rawParameters.layoutInfo[1]) {
                        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
                            "Live RAW input: DSP camera cells shared with Vulkan, format=%d step=%d zero_copy=%d",
                            rawParameters.layoutInfo[1], cellStep, frame.dspCells->zeroCopy());
                        reportedDspFormat_ = rawParameters.layoutInfo[1];
                    }
                } catch (const std::exception& error) {
                    dspJoin.builder = nullptr;
                    releaseImportedBuffer(frame);
                    // Cells that differ from the RAW plane mean the DSP misreads this layout, and a refused call
                    // that it cannot take it: keep the DSP off for this camera setup. Any other failure is
                    // treated as temporary; this frame uses the GPU.
                    if (dynamic_cast<const DspCellError*>(&error)) {
                        frame.dspCells.reset();
                        rejectedDspImports_.push_back(cameraImportKey);
                        recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                            "DSP camera cells rejected: format=%d size=%dx%d stride=%d: %s",
                            rawParameters.layoutInfo[1], rawParameters.dimensions[0], rawParameters.dimensions[1],
                            rawParameters.layoutInfo[0], error.what());
                    } else {
                        noteDspFailure(error.what());
                        noteDspCellPace(cameraImportKey, std::numeric_limits<double>::infinity());
                    }
                }
            }
            if (cellsEligible && !imported && cameraBuffer &&
                std::find(rejectedCameraImports_.begin(), rejectedCameraImports_.end(), cameraImportKey) == rejectedCameraImports_.end()) {
                try {
                    if (!frame.cameraBridge) frame.cameraBridge = std::make_unique<CameraBayerBridge>();
                    const int step = cellStep;
                    AHardwareBuffer* cells = frame.cameraBridge->sample(
                        cameraBuffer, rawParameters.dimensions[0], rawParameters.dimensions[1], step,
                        rawParameters.layoutInfo[1], rawParameters.layoutInfo[0], packedRawBytesObject ?
                            static_cast<const uint8_t*>(environment->GetDirectBufferAddress(packedRawBytesObject)) : nullptr,
                        packedRawBytesObject ?
                            static_cast<size_t>(std::max<jlong>(0, environment->GetDirectBufferCapacity(packedRawBytesObject))) : 0,
                        rawParameters.layoutInfo[2], rawParameters.blackLevel, rawParameters.whiteLevel,
                        previewGeometry.rawBounds, hotPixelRemoval > 0.5f, noiseS, noiseO);
                    importRawBuffer(environment, nullptr, nullptr, rawParameters, frame, nullptr, cells);
                    frame.bayerCells = true;
                    timing.cameraGpuMs = frame.cameraBridge->gpuMs();
                    imported = true;
                    if (reportedCameraFormat_ != rawParameters.layoutInfo[1]) {
                        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
                            "Live RAW input: EGL camera cells shared with Vulkan, format=%d step=%d packed=%d",
                            rawParameters.layoutInfo[1], step, rawParameters.layoutInfo[1] != 0);
                        reportedCameraFormat_ = rawParameters.layoutInfo[1];
                    }
                } catch (const std::exception& error) {
                    releaseImportedBuffer(frame);
                    frame.cameraBridge.reset();
                    rejectedCameraImports_.push_back(cameraImportKey);
                    if (dynamic_cast<const CameraRawLayoutError*>(&error)) rejectedRawImports_.push_back(cameraImportKey);
                    recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                        "Camera input bridge rejected: format=%d size=%dx%d stride=%d ahb=%ux%u stride=%u format=%u usage=%llu: %s",
                        rawParameters.layoutInfo[1], rawParameters.dimensions[0], rawParameters.dimensions[1],
                        rawParameters.layoutInfo[0], cameraDescription.width, cameraDescription.height,
                        cameraDescription.stride, cameraDescription.format,
                        static_cast<unsigned long long>(cameraDescription.usage), error.what());
                }
            }
            if (!imported && !stabilizationPrefilter && inputMode != 0 && inputMode != 2 && hardwareBufferObject && packedRawBytesObject && rawParameters.layoutInfo[1] == 0 &&
                std::find(rejectedRawImports_.begin(), rejectedRawImports_.end(), cameraImportKey) == rejectedRawImports_.end()) {
                try {
                    importRawBuffer(environment, hardwareBufferObject, nullptr, rawParameters, frame);
                    validateRawImage(environment, packedRawBytesObject, rawParameters, frame, cameraImportKey);
                    imported = true;
                    if (!reportedRawImageImport_) {
                        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf", "Live RAW input: direct R16_UINT hardware image");
                        reportedRawImageImport_ = true;
                    }
                } catch (const std::exception& error) {
                    releaseImportedBuffer(frame);
                    rejectedRawImports_.push_back(cameraImportKey);
                    recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Live RAW input: upload fallback: %s", error.what());
                }
            }
            // The DSP remosaics when it can read the camera plane; the GPU program remains the fallback.
            const bool remosaicDsp = (packedRawBytesObject != nullptr || rawUpload != nullptr) &&
                dspRemosaicAllowed(cameraRawParameters);
            // The GPU reads the camera plane only when it remosaics itself, so its copy waits for the DSP.
            if (!imported) importRawBuffer(environment, hardwareBufferObject, packedRawBytesObject,
                rawParameters, frame, rawUpload, nullptr, remosaicDsp);
#if !defined(NDEBUG)
            if (videoTimestampNs > 0 && videoOutput_ && videoOutput_->traceFrames) __android_log_print(ANDROID_LOG_INFO, "VideoFrame",
                "[VideoFrame] native_input pts_ns=%lld path=%s hardware=%d camera_rejections=%zu raw_rejections=%zu upload_us=%.0f",
                static_cast<long long>(videoTimestampNs), frame.bayerCells ? "bayer_cells" :
                    frame.rawImportKind == RawImportKind::Image ? "raw_image" : rawUpload ? "mapped_upload" : "cpu_upload",
                hardwareBufferObject != nullptr, rejectedCameraImports_.size(), rejectedRawImports_.size(),
                timing.since(uploadStarted) * 1000.0);
#endif
            prepareHotPixels(frame, rawParameters, hotPixelRemoval > 0.5f && !frame.bayerCells);
            frame.remosaicOnDsp = false;
            try {
                prepareRemosaic(frame, rawParameters, videoOutput_ ? nullptr : &previewGeometry, reducedRemosaic, remosaicDsp);
            } catch (const std::exception& error) {
                if (!remosaicDsp) throw;
                noteDspFailure(error.what());
                prepareRemosaic(frame, rawParameters, videoOutput_ ? nullptr : &previewGeometry, reducedRemosaic, false);
            }
            if (frame.remosaic.reduced) {
                // Later steps see the reduced frame, so sensor-pixel bounds shrink with it.
                auto& bounds = processingGeometry.rawBounds;
                const int32_t left = (bounds[0] + remosaicBlock - 1) / remosaicBlock;
                const int32_t top = (bounds[1] + remosaicBlock - 1) / remosaicBlock;
                const int32_t right = (bounds[0] + bounds[2]) / remosaicBlock;
                const int32_t bottom = (bounds[1] + bounds[3]) / remosaicBlock;
                bounds[0] = left;
                bounds[1] = top;
                bounds[2] = right - left;
                bounds[3] = bottom - top;
                validateRawBounds(processingGeometry, rawParameters);
            }
            if (recordingDownsample && frame.bayerCells && !frame.cellLinearSupported) frame.textureShading = false;
            frame.useSharedRawTile &= !frame.remosaic.previewSized;
            timing.uploadMs = timing.since(uploadStarted);
            float dcpTableOffset = 0.0f;
            std::memcpy(&dcpTableOffset, spektraParameters.data() + 96, sizeof(float));
            // Native recording uses the tiled compute program on every device.
            frame.rasterRaw = !recordingNative && !stabilizedTwoStage && frame.processingFramebuffer != VK_NULL_HANDLE &&
                frame.reusePreviewShading && processedRawKind(frame) == RawImportKind::Buffer &&
                dcpTableOffset == 0.0f;
#if !defined(NDEBUG)
            char rasterOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.preview_raster", rasterOverride);
            if (rasterOverride[0] == '0') frame.rasterRaw = false;
#endif
            bool mhcDemosaic = !lightweightPreview;
#if !defined(NDEBUG)
            char demosaicOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.demosaic", demosaicOverride);
            if (!lightweightPreview && (demosaicOverride[0] == '0' || demosaicOverride[0] == '1'))
                mhcDemosaic = demosaicOverride[0] == '1';
#endif
            // Area filtering revisits a RAW neighborhood even at small output sizes.
            // The recording programs read the RAW frame directly, before and during recording alike.
            // A gyro warp samples several sensor positions per pixel, so stabilized recording reads a
            // decoded copy on every device; only the faster devices also prefilter it.
            const bool stabilizedRecording = stabilized && !stabilizedTwoStage && videoOutput_ && !downsamplingRaw;
            frame.unpackRaw = (stabilizationPrefilter || stabilizedRecording ||
                (!videoOutput_ && !bayerCellRawPreview() && !recordingNative && !recordingDownsample)) &&
                frame.reusePreviewShading && unpackSupported_ && !frame.remosaic.previewSized &&
                processedRawKind(frame) == RawImportKind::Buffer &&
                ((downsamplingRaw && !lightweightPreview) || static_cast<uint64_t>(processingWidth) * processingHeight * 4 >=
                    static_cast<uint64_t>(rawParameters.dimensions[0]) * rawParameters.dimensions[1]);
#if !defined(NDEBUG)
            char unpackOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.preview_unpack", unpackOverride);
            if (unpackOverride[0] == '0') frame.unpackRaw = false;
#endif
            const bool mhcPrefilterEligible = frame.unpackRaw && (downsamplingRaw || stabilizationPrefilter) && !lightweightPreview &&
                mhcDemosaic && dcpTableOffset == 0.0f && mhcPrefilterSupported_;
            frame.mhcPrefilter = mhcPrefilterEligible &&
                (stabilizationPrefilter || static_cast<uint64_t>(processingWidth) * processingHeight * 5 >=
                    static_cast<uint64_t>(rawParameters.dimensions[0]) * rawParameters.dimensions[1]);
#if !defined(NDEBUG)
            char prefilterOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.preview_prefilter", prefilterOverride);
            if (prefilterOverride[0] == '0' || prefilterOverride[0] == '1')
                frame.mhcPrefilter = mhcPrefilterEligible && prefilterOverride[0] == '1';
#endif
            // Separable weights are tied to fixed output columns and cannot follow a gyro warp.
            frame.areaPrefilter = frame.unpackRaw && downsamplingRaw && !lightweightPreview && !frame.mhcPrefilter && !stabilized;
#if !defined(NDEBUG)
            char areaOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.preview_area", areaOverride);
            if (areaOverride[0] == '0') frame.areaPrefilter = false;
#endif
            for (int attempt = 0; attempt < 2 && frame.unpackRaw; ++attempt) {
                try {
                    if (ensurePreviewTexture(frame.unpackedTexture,
                            frame.areaPrefilter ? sourceWidth * 2 : rawParameters.dimensions[0], rawParameters.dimensions[1],
                            (frame.areaPrefilter || frame.mhcPrefilter) ? VK_FORMAT_R16G16B16A16_SFLOAT : VK_FORMAT_R16_UNORM,
                            VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT))
                        frame.computeDescriptorsDirty = true;
                    frame.unpackPipeline = frame.mhcPrefilter ? nativeRawPipeline(rawParameters.layoutInfo[1], rawParameters.layoutInfo[2], frame.textureShading, true) : frame.areaPrefilter ? rawAreaPipeline(rawParameters.layoutInfo[1], rawParameters.layoutInfo[2]) :
                        rawUnpackPipeline(rawParameters.layoutInfo[1]);
                    require(frame.unpackPipeline != VK_NULL_HANDLE ? VK_SUCCESS : VK_ERROR_FEATURE_NOT_PRESENT,
                        "vkCreateComputePipelines");
                    if (frame.areaPrefilter) {
                        const std::array<float, 4> key{previewGeometry.sourceCrop[0], previewGeometry.sourceCrop[2],
                            static_cast<float>(rawParameters.dimensions[0]), static_cast<float>(sourceWidth)};
                        if (frame.areaWeightsKey != key) {
                            frame.areaWeightsReady = false;
                            frame.areaWeightsKey = key;
                        }
                        const auto blocks = (static_cast<uint32_t>(std::ceil(previewGeometry.sourceCrop[2] *
                            rawParameters.dimensions[0] / sourceWidth)) + 11) / 4;
                        const VkDeviceSize bytes = static_cast<VkDeviceSize>(sourceWidth) * blocks * 3 * 4 * sizeof(float);
                        if (bytes > frame.areaWeightsCapacity) {
                            if (frame.areaWeights) vkDestroyBuffer(device_, frame.areaWeights, nullptr);
                            if (frame.areaWeightsMemory) vkFreeMemory(device_, frame.areaWeightsMemory, nullptr);
                            frame.areaWeights = VK_NULL_HANDLE;
                            frame.areaWeightsMemory = VK_NULL_HANDLE;
                            frame.areaWeightsCapacity = 0;
                            makeBuffer(bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
                                frame.areaWeights, frame.areaWeightsMemory, nullptr);
                            frame.areaWeightsCapacity = bytes;
                            frame.areaWeightsReady = false;
                            frame.computeDescriptorsDirty = true;
                        }
                    }
                    break;
                } catch (const std::exception& error) {
                    destroyPreviewTexture(frame.unpackedTexture);
                    frame.computeDescriptorsDirty = true;
                    if (frame.mhcPrefilter) {
                        mhcPrefilterSupported_ = false;
                        frame.mhcPrefilter = false;
                        frame.areaPrefilter = downsamplingRaw && !stabilized;
#if !defined(NDEBUG)
                        if (areaOverride[0] == '0') frame.areaPrefilter = false;
#endif
                        recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                            "Using separable RAW filtering: %s", error.what());
                        continue;
                    }
                    unpackSupported_ = false;
                    frame.unpackRaw = false;
                    frame.areaPrefilter = false;
                    frame.mhcPrefilter = false;
                    recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Using direct RAW decoding: %s", error.what());
                }
            }
            frame.nativeRawQuad = frame.useSharedRawTile && frame.reusePreviewShading && frame.unpackRaw &&
                !downsamplingRaw && !frame.remosaic.previewSized && dcpTableOffset == 0.0f && mhcDemosaic;
            for (size_t axis = 0; axis < 2; ++axis) {
                const float origin = previewGeometry.sourceCrop[axis] * rawParameters.dimensions[axis];
                frame.nativeRawQuad &= std::abs(origin - std::round(origin)) < 0.01f;
            }
#if !defined(NDEBUG)
            char quadOverride[PROP_VALUE_MAX]{};
            __system_property_get("debug.unspektra.preview_quad", quadOverride);
            if (quadOverride[0] == '0' || ((rasterOverride[0] == '0' || rasterOverride[0] == '1') && quadOverride[0] != '1'))
                frame.nativeRawQuad = false;
#endif
            if (frame.nativeRawQuad) {
                try {
                    frame.previewPipeline = nativeRawPipeline(rawParameters.layoutInfo[1], rawParameters.layoutInfo[2], frame.textureShading);
                    frame.nativeRawQuad = frame.previewPipeline != VK_NULL_HANDLE;
                    if (frame.nativeRawQuad) frame.rasterRaw = false;
                } catch (const std::exception& error) {
                    frame.nativeRawQuad = false;
                    recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Using standard native RAW rendering: %s", error.what());
                }
            }
            if (recordingNative) {
                frame.previewPipeline = nativeRecordingPipeline(processedRawKind(frame), rawParameters.layoutInfo[1],
                    rawParameters.layoutInfo[2], frame.rasterRaw, frame.textureShading, !lightweightPreview, frame.bayerCells,
                    dcpTableOffset != 0.0f);
            } else if (recordingDownsample) {
                frame.previewPipeline = recordingPipeline(processedRawKind(frame), rawParameters.layoutInfo[1],
                    rawParameters.layoutInfo[2], frame.rasterRaw, frame.textureShading, frame.recordingTile,
                    !lightweightPreview, frame.bayerCells, dcpTableOffset != 0.0f);
            } else if (!frame.nativeRawQuad) {
                frame.previewPipeline = previewPipeline(
                    processedRawKind(frame), frame.useSharedRawTile, frame.reusePreviewShading,
                    rawParameters.layoutInfo[1], rawParameters.layoutInfo[2], dcpTableOffset != 0.0f,
                    frame.rasterRaw, frame.textureShading, frame.unpackRaw, frame.remosaic.previewSized, mhcDemosaic, frame.areaPrefilter, frame.mhcPrefilter, !lightweightPreview, frame.bayerCells, stabilized);
            }
            frame.computeDescriptorsDirty |= frame.textureShading != previousTextureShading ||
                frame.unpackRaw != previousUnpackRaw || frame.areaPrefilter != previousAreaPrefilter ||
                frame.mhcPrefilter != previousMhcPrefilter;
            }
            std::memcpy(&frame.videoChromaStrength, spektraParameters.data() + 132, sizeof(float));
            if (photoPeaking) frame.videoChromaStrength = 0.0f;
            frame.averageCount = averageCount;
            if (averageCount > 1) ensureAverageResources(frame);
            const bool averageComplete = prepareAverage(frame, averageGroup, averageIndex, averageCount,
                averageRevision, processingGeometry, lightweightPreview);
            if (frame.videoChromaStrength > 0.001f) ensureVideoChromaResources(frame);
            int64_t workPeriodStartNs = 0;
            const double pipelineMs = frame.metrics.prepare(device_, physicalDevice_, queueFamily_,
                timing.enabled || performanceOutput != nullptr, timing.enabled,
                frame.reusePreviewShading, frame.useSharedRawTile || frame.recordingTile, frame.useSpektraOutput, frame.rasterRaw,
                frame.textureShading, frame.unpackRaw, frame.mhcPrefilter ? 2 : frame.areaPrefilter ? 1 : 0,
                rawParameters.dimensions, rawParameters.layoutInfo[1], rawParameters.layoutInfo[2],
                shadingWidth, shadingHeight,
                frame.remosaic.enabled ? frame.remosaic.width : 0,
                frame.remosaic.enabled ? frame.remosaic.height : 0,
                frame.videoChromaStrength > 0.001f,
                &workPeriodStartNs);
            if (performanceOutput != nullptr)
                std::memcpy(performanceOutput, &pipelineMs, sizeof(pipelineMs));
            if (workPeriodStartOutput != nullptr)
                std::memcpy(workPeriodStartOutput, &workPeriodStartNs, sizeof(workPeriodStartNs));
            std::memcpy(frame.rawMapped, &rawParameters, sizeof(rawParameters));
            std::memcpy(frame.spektraMapped, spektraParameters.data(),
                        spektraParameters.size());
            if (ispInput) neutralizeRawColor(frame.spektraMapped);
            float directSdr = 0.0f;
            std::memcpy(&directSdr, spektraParameters.data() + 64, sizeof(float));
            frame.averageEncodeSdr = directSdr > 0.5f ? 1 : 0;
            frame.videoChromaEncodeSdr = frame.averageEncodeSdr;
            if (frame.videoChromaStrength > 0.001f) frame.averageEncodeSdr = 0;
            if (averageCount > 1 || frame.videoChromaStrength > 0.001f) {
                const float linear = 0.0f;
                std::memcpy(static_cast<uint8_t*>(frame.spektraMapped) + 64, &linear, sizeof(float));
            }
            std::memcpy(frame.geometryMapped, &processingGeometry,
                        static_cast<size_t>(kGeometryParametersSize));
            // The DSP remosaics alongside the frame setup below; it reads the camera plane, which stays valid
            // until this call returns, and is waited for before the GPU work is recorded.
            if (frame.remosaic.enabled && frame.remosaic.target == frame.dspRemosaicBuffer &&
                frame.dspRemosaicBuffer != VK_NULL_HANDLE) {
                const uint8_t* plane = nullptr;
                size_t planeBytes = 0;
                AHardwareBuffer* planeBuffer = nullptr;
                if (packedRawBytesObject) {
                    plane = static_cast<const uint8_t*>(environment->GetDirectBufferAddress(packedRawBytesObject));
                    planeBytes = static_cast<size_t>(std::max<jlong>(0, environment->GetDirectBufferCapacity(packedRawBytesObject)));
                    if (hardwareBufferObject) planeBuffer = AHardwareBuffer_fromHardwareBuffer(environment, hardwareBufferObject);
                } else if (rawUpload) {
                    plane = static_cast<const uint8_t*>(rawUpload->beginRead());
                    if (plane) {
                        dspRemosaicJoin.upload = rawUpload;
                        planeBytes = rawUpload->size();
                    }
                }
                if (plane && startDspRemosaic(frame, plane, planeBytes, planeBuffer, cameraRawParameters, processingGeometry,
                        spektraParameters.data(), frame.hotPixels.enabled))
                    dspRemosaicJoin.remosaic = frame.dspRemosaic.get();
            }
            if (frame.stabilizedStage.active)
                prepareStabilizedStage(frame, processingGeometry, rawParameters, std::max(footprint, 1.0f), frame.recordingNative);
            {
                float directSdrValue = 0.0f;
                std::memcpy(&directSdrValue, spektraParameters.data() + 64, sizeof(float));
                float dcpOffset = 0.0f;
                std::memcpy(&dcpOffset, spektraParameters.data() + 96, sizeof(float));
                // The display-referred recording image is only read by the viewfinder and the video pass.
                const bool compactEligible = videoOutput_ && !ispInput && frame.recordingNative && !frame.rasterRaw &&
                    !frame.stabilizedStage.active &&
                    averageCount <= 1 && directSdrValue > 0.5f && !frame.useSpektraOutput &&
                    frame.videoChromaStrength <= 0.001f && frame.shadowStrength <= 0.001f &&
                    frame.focusStrength <= 0.5f;
                const VkPipeline compact = compactEligible ? compactRecordingPipeline(processedRawKind(frame),
                    rawParameters.layoutInfo[1], rawParameters.layoutInfo[2], frame.textureShading, !lightweightRawPreview(),
                    frame.bayerCells, dcpOffset != 0.0f) : VK_NULL_HANDLE;
                useCompactProcessing(frame, compact != VK_NULL_HANDLE);
                if (compact != VK_NULL_HANDLE) frame.previewPipeline = compact;
            }
            updateFrameDescriptors(frame);
            if (frame.stabilizedStage.active) updateStabilizedDescriptors(frame);
            prepareFocusLoupe(frame, environment, packedRawBytesObject, rawUpload,
                packedRawBytesObject && hardwareBufferObject
                    ? AHardwareBuffer_fromHardwareBuffer(environment, hardwareBufferObject) : nullptr,
                cameraRawParameters, previewGeometry, ispInput);
            if (frame.shadowStrength > 0.001f) updateShadowDescriptors(frame, true);

            uint32_t imageIndex = 0;
            VkResult acquire = VK_SUCCESS;
            if (averageComplete) {
                const auto acquireStarted = timing.now();
                acquire = vkAcquireNextImageKHR(
                    device_, swapchain_, std::numeric_limits<uint64_t>::max(),
                    frame.imageAvailable, VK_NULL_HANDLE, &imageIndex);
                timing.acquireMs = timing.since(acquireStarted);
                if (acquire == VK_ERROR_OUT_OF_DATE_KHR) {
                    releaseImportedBuffer(frame);
                    recreateSwapchain();
                    setDiagnostic("Swapchain recreated after acquire");
                    return false;
                }
                if (acquire != VK_SUCCESS && acquire != VK_SUBOPTIMAL_KHR)
                    require(acquire, "vkAcquireNextImageKHR");
                imageAcquired = true;
                frame.acquirePending = true;
                injectAcquisitionFailure();
            }

            if (dspJoin.builder) {
                // The DSP built the cells alongside the frame setup above. Recording may already submit
                // bounded parts of the RAW work, so the cells must be complete before recording starts.
                DspCellBuilder* builder = dspJoin.builder;
                dspJoin.builder = nullptr;
                // A failed frame is already retried once. Raising an error here would rebuild the swapchain
                // and stop a recording, so the frame keeps the previous cells instead: one repeated picture.
                // The DSP stays in use unless failures repeat.
                bool built = true;
                try {
                    builder->finish();
                } catch (const std::exception& error) {
                    built = false;
                    noteDspFailure(error.what());
                }
                if (built) dspFailures_ = 0;
                dspCellsReady = built;
                // A failed or timed-out frame counts as one that missed its time.
                noteDspCellPace(dspCellsKey, built ? builder->dspMs() : std::numeric_limits<double>::infinity());
                timing.dspMs = builder->dspMs();
                timing.dspComputeMs = builder->dspComputeMs();
                timing.dspWaitMs = builder->waitMs();
            }
            if (dspRemosaicJoin.remosaic) {
                DspRemosaic* remosaic = dspRemosaicJoin.remosaic;
                dspRemosaicJoin.remosaic = nullptr;
                frame.remosaicOnDsp = remosaic->finish();
                if (!frame.remosaicOnDsp) noteDspFailure("DSP remosaic failed");
                timing.dspMs = remosaic->dspMs();
                timing.dspComputeMs = remosaic->dspComputeMs();
                timing.dspWaitMs = remosaic->waitMs();
            }
            if (!frame.remosaicOnDsp) finishPackedRawUpload(frame);
            frame.pendingRawUpload = {};
            // Frames waiting for the renderer are copied into memory the DSP can read while it prepares the frames.
            rawUploads_->pause(frame.remosaicOnDsp || dspCellsReady);
            // Exposure metering can run on the DSP for every viewfinder input it can read, when requested.
            if (meter.requestId > 0 && dspMeterEnabled()) {
                float hotPixels = 0.0f;
                std::memcpy(&hotPixels, spektraParameters.data() + 12, sizeof(float));
                DspMeterInputs inputs{environment, packedRawBytesObject, hardwareBufferObject, rawUpload, ispPlanesObject,
                    ispHardwareBufferObject, &cameraRawParameters, dspCellsReady, hotPixels > 0.5f};
                if (startDspMeter(frame, meter, inputs, dspMeterHold)) dspMeterRequest = meter.requestId;
            }
            require(vkResetCommandBuffer(frame.rawCommandBuffer, 0),
                    "vkResetCommandBuffer");
            // A reading taken on the DSP is not measured again on the GPU, unless the two are being compared.
            ExposureMeterExchange gpuMeter = meter;
            if (dspMeterRequest != 0 && !dspMeterCheck()) gpuMeter.requestId = 0;
            recordRawCommands(frame, gpuMeter, averageComplete);

            VkSubmitInfo rawSubmit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            rawSubmit.commandBufferCount = 1;
            rawSubmit.pCommandBuffers = &frame.rawCommandBuffer;
            const bool serialRaw = serialRawPreview() || !averageComplete;
            if (serialRaw) {
                require(vkResetFences(device_, 1, &frame.fence),
                        "vkResetFences for RAW processing");
            }
            VkResult rawSubmitResult;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                rawSubmitResult = vkQueueSubmit(
                    queue_, 1, &rawSubmit, serialRaw ? frame.fence : VK_NULL_HANDLE);
            }
            if (rawSubmitResult != VK_SUCCESS) {
                if (serialRaw) restoreSignaledFence(frame);
                require(rawSubmitResult, "vkQueueSubmit for RAW processing");
            }
            rawSubmitted = true;
            frame.meterId = gpuMeter.requestId;
            previewFallbackTexture_.initialized = true;
            previewFallbackTexture_.uploadPending = false;
            if (frame.textureShading) {
                frame.lensTexture.initialized = true;
                frame.lensTexture.uploadPending = false;
            }
            if (frame.unpackRaw) frame.unpackedTexture.initialized = true;
            if (frame.areaPrefilter) frame.areaWeightsReady = true;
            if (serialRaw) {
                require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE,
                                        std::numeric_limits<uint64_t>::max()),
                        "vkWaitForFences for RAW processing");
            }

            if (!averageComplete) {
                timing.wallMs = timing.since(timing.started);
                frame.metrics.submitted(device_, timing);
                setDiagnostic("RAW frame accumulated");
                return true;
            }
            const VkImage colorImage = frame.videoChromaStrength > 0.001f ? videoChromaResult(frame).image : frame.processingImage;
            const VkImageView colorView = frame.videoChromaStrength > 0.001f ? videoChromaResult(frame).view : frame.processingView;
            VkImage outputImage = frame.focusStrength > 0.5f ? frame.focusOutput.image : colorImage;
            const auto spektraStarted = timing.now();
            if (frame.useSpektraOutput) {
                const auto now = std::chrono::steady_clock::now().time_since_epoch();
                const double timeSeconds =
                    std::chrono::duration<double>(now).count();
                const char* spektraError = nullptr;
                if (!SpektraFilmRenderVulkanImagesWithRendererNative(
                        spektraRenderer_.get(), colorImage,
                        frame.spektraImage, processingWidth_, processingHeight_,
                        spektraFilmParameters.data(),
                        spektraFilmParameters.size(), timeSeconds, true,
                        &spektraError, frame.exposureZebra > 0.5f ? frame.exposureRange : VK_NULL_HANDLE,
                        {colorView, frame.spektraView, processingImageGeneration_},
                        videoMode > 0.5f || frame.recordingNative || frame.recordingDownsample)) {
                    throw std::runtime_error(
                        std::string("SpektraFilm preview failed: ") +
                        (spektraError ? spektraError : "unknown native error"));
                }
                frame.spektraInitialized = true;
                outputImage = frame.spektraImage;
            }
            if (frame.focusStrength > 0.5f) outputImage = frame.focusOutput.image;
            timing.spektraMs = frame.useSpektraOutput ? timing.since(spektraStarted) : 0;

            bool videoAcquired = false;
            if (videoOutput_ && videoTimestampNs > 0) {
                try { videoAcquired = videoOutput_->acquire(frameIndex_); }
                catch (const std::exception& error) { failVideo(error.what()); }
                if (encoderInputOutput && videoOutput_) {
                    const int64_t inputTiming[] = {videoOutput_->inputWaitNs, videoOutput_->inputCapacity()};
                    std::memcpy(encoderInputOutput, inputTiming, sizeof(inputTiming));
                }
            }

            require(vkResetCommandBuffer(frame.commandBuffer, 0),
                    "vkResetCommandBuffer for presentation");
            const float blurStrength = lensSwitchBlurStrength();
            recordPresentCommands(
                frame, imageIndex, outputImage,
                previewPresentation(rawParameters, previewGeometry), blurStrength, true, videoAcquired);

            std::array<VkPipelineStageFlags, 2> waitStages{
                VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT};
            std::array<VkSemaphore, 2> waits{frame.imageAvailable,
                videoAcquired ? videoOutput_->available() : VK_NULL_HANDLE};
            std::array<VkSemaphore, 2> signals{presentSemaphores_[imageIndex],
                videoAcquired ? videoOutput_->finished() : VK_NULL_HANDLE};
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            submit.waitSemaphoreCount = videoAcquired ? 2 : 1;
            submit.pWaitSemaphores = waits.data();
            submit.pWaitDstStageMask = waitStages.data();
            submit.commandBufferCount = 1;
            submit.pCommandBuffers = &frame.commandBuffer;
            submit.signalSemaphoreCount = videoAcquired ? 2 : 1;
            submit.pSignalSemaphores = signals.data();
            require(vkResetFences(device_, 1, &frame.fence), "vkResetFences");
            VkResult submitResult;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                submitResult = vkQueueSubmit(queue_, 1, &submit, frame.fence);
            }
            if (submitResult != VK_SUCCESS) {
                vkDestroyFence(device_, frame.fence, nullptr);
                VkFenceCreateInfo fenceInfo{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
                fenceInfo.flags = VK_FENCE_CREATE_SIGNALED_BIT;
                require(vkCreateFence(device_, &fenceInfo, nullptr, &frame.fence),
                        "vkCreateFence after failed submit");
                require(submitResult, "vkQueueSubmit");
            }
            submitted = true;
            if (videoAcquired) videoOutput_->submitted();
            frame.acquirePending = false;
            frame.samples.ready = frame.samples.recorded;

            VkPresentInfoKHR present{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
            present.waitSemaphoreCount = 1;
            present.pWaitSemaphores = &presentSemaphores_[imageIndex];
            present.swapchainCount = 1;
            present.pSwapchains = &swapchain_;
            present.pImageIndices = &imageIndex;
            VkResult presented;
            const auto presentStarted = timing.now();
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                presented = presentWithTiming(present);
                if (videoAcquired) {
                    try {
                        timespec submitted{};
                        if (encoderSubmissionOutput) clock_gettime(CLOCK_MONOTONIC, &submitted);
                        videoOutput_->present(videoTimestampNs);
                        if (encoderInputOutput) {
                            const int64_t inputTiming[] = {videoOutput_->inputWaitNs, videoOutput_->inputCapacity()};
                            std::memcpy(encoderInputOutput, inputTiming, sizeof(inputTiming));
                        }
                        if (encoderSubmissionOutput) {
                            const int64_t submittedNs = static_cast<int64_t>(submitted.tv_sec) * 1'000'000'000 + submitted.tv_nsec;
                            std::memcpy(encoderSubmissionOutput, &submittedNs, sizeof(submittedNs));
                        }
                    }
                    catch (const std::exception& error) { failVideo(error.what()); }
                }
            }
            timing.presentMs = timing.since(presentStarted);
            const bool recreate = swapchainNeedsRecreation(presented, acquire);
            const bool stablePresentation = !recreate &&
                (presented == VK_SUCCESS || presented == VK_SUBOPTIMAL_KHR) &&
                (acquire == VK_SUCCESS || acquire == VK_SUBOPTIMAL_KHR);
            if (recreate) {
                recreateSwapchain();
            } else if (presented != VK_SUCCESS && presented != VK_SUBOPTIMAL_KHR) {
                require(presented, "vkQueuePresentKHR");
            }
            if (stablePresentation)
                finishLensSwitchPresentation();

            // The camera's Image lease ends when this call returns.
            if ((imported && !frame.bayerCells) || frame.ispImageInput) require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE,
                    std::numeric_limits<uint64_t>::max()), "vkWaitForFences for camera image release");

            lastPresentedFrameIndex_ = frameIndex_;
            ++presentedSequence_;
            lastPresentedImage_ = outputImage;
            lastCleanPreviewImage_ = stablePresentation ? (frame.useSpektraOutput ? frame.spektraImage : colorImage) : VK_NULL_HANDLE;
            lastPreviewTimestamp_ = stablePresentation ? previewTimestampNs : 0;
            lastPresentation_ = previewPresentation(rawParameters, previewGeometry);
            hasPresentedFrame_ = true;
            pipelineCache_.save();
            frameIndex_ = (frameIndex_ + 1) % kFramesInFlight;
            timing.wallMs = timing.since(timing.started);
            frame.metrics.submitted(device_, timing);
            if (timing.enabled) __android_log_print(ANDROID_LOG_INFO, "RawPreviewPerf",
                "path compact=%d unpack=%d cells=%d dsp=%d import=%d native=%d downsample=%d tile=%d stabilized=%d raster=%d lightweight=%d compat=%d hot=%d stage=%ux%u camera_rejections=%zu raw_rejections=%zu",
                frame.compactActive, frame.unpackRaw, frame.bayerCells, frame.bayerCells && frame.dspCells != nullptr, static_cast<int>(frame.rawImportKind), frame.recordingNative, frame.recordingDownsample,
                frame.recordingTile, previewGeometry.stabilization[0] > 0.5f, frame.rasterRaw, lightweightPreview,
                compatibleRawPreview(), frame.hotPixels.enabled,
                frame.stabilizedStage.active ? frame.stabilizedStage.width : 0u,
                frame.stabilizedStage.active ? frame.stabilizedStage.height : 0u,
                rejectedCameraImports_.size(), rejectedRawImports_.size());
            const char* inputDiagnostic = ispInput ? (frame.ispImageInput ? "Frame rendered from the ISP viewfinder hardware image" :
                    "Frame rendered from copied ISP viewfinder planes") :
                frame.bayerCells ? "Frame rendered from EGL camera cells shared with Vulkan" :
                frame.rawImportKind == RawImportKind::Image ? "Frame rendered from a direct RAW hardware image" :
                "Frame rendered from a row-stride-aware RAW Vulkan upload buffer";
            if (frame.recordingNative)
                setDiagnostic(std::string(inputDiagnostic) + (lightweightPreview ?
                    " (native recording bilinear)" : " (native recording MHC)"));
            else if (frame.recordingDownsample)
                setDiagnostic(std::string(inputDiagnostic) + (frame.recordingTile ?
                    " (tiled recording filter)" : " (reference recording filter)"));
            else setDiagnostic(inputDiagnostic);
            return true;
        } catch (const std::exception& error) {
            gpuPerformance_.stop();
            averageLastIndex_ = -1;
            if (!rawSubmitted) averageHistory_.initialized = false;
            if (activeFrame != nullptr) activeFrame->metrics.cancel();
            if (videoOutput_) failVideo(error.what());
            if (rawSubmitted && (!submitted || hardwareBufferObject != nullptr)) {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                vkQueueWaitIdle(queue_);
            }
            if (activeFrame != nullptr && !submitted) {
                releaseImportedBuffer(*activeFrame);
                releaseIspImage(*activeFrame);
                activeFrame->processingInitialized = false;
            }
            if (imageAcquired && !submitted) {
                try {
                    recreateSwapchain();
                } catch (const std::exception& recoveryError) {
                    recordNativeDiagnostic(ANDROID_LOG_ERROR, "CameraRecovery", "%s", recoveryError.what());
                }
            }
            setDiagnostic(error.what());
            return false;
        }
    }

    bool pollExposureMeter(JNIEnv* environment, jobject buffer)
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        if (device_ == VK_NULL_HANDLE || buffer == nullptr ||
            environment->GetDirectBufferCapacity(buffer) < static_cast<jlong>(sizeof(ExposureMeterExchange))) return false;
        void* address = environment->GetDirectBufferAddress(buffer);
        if (address == nullptr) return false;
        ExposureMeterExchange meter{};
        std::memcpy(&meter, address, sizeof(meter));
        meter.resultId = 0;
        if (!collectExposureMeter(meter)) return false;
        std::memcpy(address, &meter, sizeof(meter));
        return true;
    }

    bool beginLensSwitchBlur()
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        rejectedCameraImports_.clear();
        rejectedDspImports_.clear();
        reportedDspFormat_ = -1;
        resetRawImageValidation();
        rejectedRawImports_.clear();
        reportedCameraFormat_ = -1;
        for (auto& frame : frames_) if (frame.cameraBridge) frame.cameraBridge->resetValidation();
        bool imageAcquired = false;
        bool frameSubmitted = false;
        try {
            if (swapchainRecoveryPending_) recreateSwapchain();
            if (device_ == VK_NULL_HANDLE || swapchain_ == VK_NULL_HANDLE ||
                !hasPresentedFrame_ || lastPresentedImage_ == VK_NULL_HANDLE)
                return false;

            require(vkDeviceWaitIdle(device_), "vkDeviceWaitIdle for lens switch");
            Frame& frame = frames_[lastPresentedFrameIndex_];
            require(vkWaitForFences(
                        device_, 1, &frame.fence, VK_TRUE,
                        std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for lens switch");
            reportPresentSamples(frame);

            uint32_t imageIndex = 0;
            VkResult acquire = vkAcquireNextImageKHR(
                device_, swapchain_, std::numeric_limits<uint64_t>::max(),
                frame.imageAvailable, VK_NULL_HANDLE, &imageIndex);
            if (acquire == VK_ERROR_OUT_OF_DATE_KHR) {
                recreateSwapchain();
                return false;
            }
            if (acquire != VK_SUCCESS && acquire != VK_SUBOPTIMAL_KHR)
                require(acquire, "vkAcquireNextImageKHR for lens switch");
            imageAcquired = true;
            frame.acquirePending = true;
            injectAcquisitionFailure();

            require(vkResetCommandBuffer(frame.commandBuffer, 0),
                    "vkResetCommandBuffer for lens switch");
            recordPresentCommands(
                frame, imageIndex, lastPresentedImage_,
                lastPresentation_, 1.0f, false);

            VkPipelineStageFlags waitStage =
                VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            submit.waitSemaphoreCount = 1;
            submit.pWaitSemaphores = &frame.imageAvailable;
            submit.pWaitDstStageMask = &waitStage;
            submit.commandBufferCount = 1;
            submit.pCommandBuffers = &frame.commandBuffer;
            submit.signalSemaphoreCount = 1;
            submit.pSignalSemaphores = &presentSemaphores_[imageIndex];
            require(vkResetFences(device_, 1, &frame.fence),
                    "vkResetFences for lens switch");
            VkResult submitted;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                submitted = vkQueueSubmit(queue_, 1, &submit, frame.fence);
            }
            if (submitted != VK_SUCCESS) {
                restoreSignaledFence(frame);
                require(submitted, "vkQueueSubmit for lens switch");
            }
            frameSubmitted = true;
            frame.acquirePending = false;
            frame.samples.ready = frame.samples.recorded;

            VkPresentInfoKHR present{VK_STRUCTURE_TYPE_PRESENT_INFO_KHR};
            present.waitSemaphoreCount = 1;
            present.pWaitSemaphores = &presentSemaphores_[imageIndex];
            present.swapchainCount = 1;
            present.pSwapchains = &swapchain_;
            present.pImageIndices = &imageIndex;
            VkResult presented;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                presented = presentWithTiming(present);
            }
            if (swapchainNeedsRecreation(presented, acquire)) {
                recreateSwapchain();
                return false;
            } else if (presented != VK_SUCCESS && presented != VK_SUBOPTIMAL_KHR) {
                require(presented, "vkQueuePresentKHR for lens switch");
            }
            VkResult queueIdle;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                queueIdle = vkQueueWaitIdle(queue_);
            }
            require(queueIdle, "vkQueueWaitIdle for lens switch");

            lensSwitchRevealPending_ = true;
            lensSwitchRevealActive_ = false;
            setDiagnostic("Vulkan lens-switch blur bridge active");
            return true;
        } catch (const std::exception& error) {
            if (imageAcquired && !frameSubmitted) {
                try {
                    recreateSwapchain();
                } catch (const std::exception& recoveryError) {
                    recordNativeDiagnostic(ANDROID_LOG_ERROR, "CameraRecovery", "%s", recoveryError.what());
                }
            }
            lensSwitchRevealPending_ = false;
            lensSwitchRevealActive_ = false;
            setDiagnostic(error.what());
            return false;
        }
    }

    bool captureAmaze(
        JNIEnv* environment,
        jobject hardwareBufferObject,
        jobject packedRawBytesObject,
        jobject rawParametersObject,
        jobject rawColorParametersObject,
        jobject geometryParametersObject,
        jobject spektraFilmParametersObject,
        jobject lensShadingObject,
        jobject outputObject,
        double spektraTimeSeconds,
        bool halfFloatOutput,
        bool cooperativeScheduling,
        bool bitmapOutput,
        uint32_t gpuPauseMillis,
        jobject comparisonDiagnosticsObject = nullptr)
    {
        const auto captureStarted = std::chrono::steady_clock::now();
        recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline", "renderer=%p stage=waiting bitmap=%d pause_ms=%u",
                            static_cast<void*>(this), bitmapOutput, gpuPauseMillis);
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        camera_gpu::ExportScope exportScope(cooperativeScheduling, gpuPauseMillis);
        bool rawSubmitted = false;
        VkBuffer comparisonDiagnosticsBuffer = VK_NULL_HANDLE;
        VkDeviceMemory comparisonDiagnosticsMemory = VK_NULL_HANDLE;
        void* comparisonDiagnosticsMapped = nullptr;
        bool comparisonDiagnosticsDescriptorBound = false;
        auto releaseComparisonDiagnostics = [&] {
            if (comparisonDiagnosticsDescriptorBound && device_ != VK_NULL_HANDLE &&
                captureFrame_.computeDescriptor != VK_NULL_HANDLE && captureFrame_.lensShadingBuffer != VK_NULL_HANDLE) {
                VkDescriptorBufferInfo fallback{captureFrame_.lensShadingBuffer, 0, captureFrame_.lensShadingCapacity};
                VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
                write.dstSet = captureFrame_.computeDescriptor;
                write.dstBinding = 13;
                write.descriptorCount = 1;
                write.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
                write.pBufferInfo = &fallback;
                vkUpdateDescriptorSets(device_, 1, &write, 0, nullptr);
                comparisonDiagnosticsDescriptorBound = false;
            }
            if (device_ != VK_NULL_HANDLE && captureComparisonDescriptorPool_ != VK_NULL_HANDLE) {
                vkDestroyDescriptorPool(device_, captureComparisonDescriptorPool_, nullptr);
                captureComparisonDescriptorPool_ = VK_NULL_HANDLE;
                captureComparisonDescriptorSet_ = VK_NULL_HANDLE;
            }
            if (comparisonDiagnosticsMapped != nullptr && comparisonDiagnosticsMemory != VK_NULL_HANDLE)
                vkUnmapMemory(device_, comparisonDiagnosticsMemory);
            comparisonDiagnosticsMapped = nullptr;
            if (comparisonDiagnosticsBuffer != VK_NULL_HANDLE)
                vkDestroyBuffer(device_, comparisonDiagnosticsBuffer, nullptr);
            if (comparisonDiagnosticsMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, comparisonDiagnosticsMemory, nullptr);
            comparisonDiagnosticsBuffer = VK_NULL_HANDLE;
            comparisonDiagnosticsMemory = VK_NULL_HANDLE;
        };
        struct BitmapLock {
            JNIEnv* environment;
            jobject bitmap = nullptr;
            ~BitmapLock() { if (bitmap != nullptr) AndroidBitmap_unlockPixels(environment, bitmap); }
        } bitmapLock{environment};
        try {
            if (device_ == VK_NULL_HANDLE) {
                selectDeviceAndQueue();
                createDeviceResources();
            }
            pipelineCache_.refresh();
            if (hardwareBufferObject == nullptr && packedRawBytesObject == nullptr)
                throw std::runtime_error("RAW capture has neither a HardwareBuffer nor copied plane bytes");

            void* rawAddress = environment->GetDirectBufferAddress(rawParametersObject);
            jlong rawCapacity = environment->GetDirectBufferCapacity(rawParametersObject);
            void* spektraAddress =
                environment->GetDirectBufferAddress(rawColorParametersObject);
            jlong spektraCapacity =
                environment->GetDirectBufferCapacity(rawColorParametersObject);
            void* geometryAddress =
                environment->GetDirectBufferAddress(geometryParametersObject);
            jlong geometryCapacity =
                environment->GetDirectBufferCapacity(geometryParametersObject);
            void* spektraFilmAddress =
                environment->GetDirectBufferAddress(spektraFilmParametersObject);
            jlong spektraFilmCapacity =
                environment->GetDirectBufferCapacity(spektraFilmParametersObject);
            AndroidBitmapInfo bitmapInfo{};
            void* outputAddress = nullptr;
            jlong outputCapacity = 0;
            void* comparisonDiagnosticsAddress = nullptr;
            jlong comparisonDiagnosticsCapacity = 0;
            if (comparisonDiagnosticsObject != nullptr) {
                comparisonDiagnosticsAddress = environment->GetDirectBufferAddress(comparisonDiagnosticsObject);
                comparisonDiagnosticsCapacity = environment->GetDirectBufferCapacity(comparisonDiagnosticsObject);
                if (comparisonDiagnosticsAddress == nullptr || comparisonDiagnosticsCapacity <= 0 || !bitmapOutput) {
                    throw std::runtime_error("Comparison diagnostics require a direct buffer and RGBA8 bitmap output");
                }
            }
            if (bitmapOutput) {
                if (halfFloatOutput || AndroidBitmap_getInfo(environment, outputObject, &bitmapInfo) != ANDROID_BITMAP_RESULT_SUCCESS ||
                    bitmapInfo.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || bitmapInfo.stride != bitmapInfo.width * 4u ||
                    AndroidBitmap_lockPixels(environment, outputObject, &outputAddress) != ANDROID_BITMAP_RESULT_SUCCESS) {
                    throw std::runtime_error("Capture requires a mutable tightly packed RGBA8 bitmap");
                }
                bitmapLock.bitmap = outputObject;
                outputCapacity = static_cast<jlong>(bitmapInfo.stride) * bitmapInfo.height;
            } else {
                outputAddress = environment->GetDirectBufferAddress(outputObject);
                outputCapacity = environment->GetDirectBufferCapacity(outputObject);
            }
            if (rawAddress == nullptr || (rawCapacity != 64 && rawCapacity <
                    static_cast<jlong>(kRawParametersSize))) {
                throw std::runtime_error(
                    "RAW parameters must be a direct ByteBuffer of at least 64 bytes");
            }
            if (spektraAddress == nullptr || spektraCapacity <
                    static_cast<jlong>(kRawColorParametersSize)) {
                throw std::runtime_error(
                    "RAW color parameters must include the extended V3 response-map block");
            }
            if (spektraFilmAddress == nullptr || spektraFilmCapacity <
                    static_cast<jlong>(kSpektraFilmParametersSize)) {
                throw std::runtime_error(
                    "SpektraFilm parameters must be a direct ByteBuffer of at least 736 bytes");
            }
            if (outputAddress == nullptr)
                throw std::runtime_error("Capture output must be a direct ByteBuffer");

            RawParameters rawParameters{};
            std::memcpy(&rawParameters, rawAddress, std::min(static_cast<size_t>(rawCapacity), sizeof(rawParameters)));
            if (rawCapacity == 64) rawParameters.remosaic[1] = rawParameters.layoutInfo[2];
            validateRawParameters(rawParameters);
            auto geometryParameters = readGeometry(geometryAddress, geometryCapacity, rawParameters);
            if (geometryParameters.transform[0] < 0 ||
                geometryParameters.transform[0] > 3 ||
                geometryParameters.transform[2] <= 0 ||
                geometryParameters.transform[3] <= 0) {
                throw std::runtime_error(
                    "Capture geometry has an invalid transform or output size");
            }
            for (float value : geometryParameters.sourceCrop) {
                if (!std::isfinite(value))
                    throw std::runtime_error(
                        "Capture source crop must be finite");
            }
            // Saved crops re-mapped to a cropped RAW can land a rounding error below zero.
            if (geometryParameters.sourceCrop[0] < -0.0001f ||
                geometryParameters.sourceCrop[1] < -0.0001f ||
                geometryParameters.sourceCrop[2] <= 0.0f ||
                geometryParameters.sourceCrop[3] <= 0.0f ||
                geometryParameters.sourceCrop[0] +
                        geometryParameters.sourceCrop[2] > 1.0001f ||
                geometryParameters.sourceCrop[1] +
                        geometryParameters.sourceCrop[3] > 1.0001f) {
                throw std::runtime_error(
                    "Capture source crop must stay within normalized RAW bounds");
            }
            geometryParameters.sourceCrop[0] = std::max(geometryParameters.sourceCrop[0], 0.0f);
            geometryParameters.sourceCrop[1] = std::max(geometryParameters.sourceCrop[1], 0.0f);
            validateRawBounds(geometryParameters, rawParameters);
            uint32_t rawWidth = static_cast<uint32_t>(geometryParameters.rawBounds[2]);
            uint32_t rawHeight = static_cast<uint32_t>(geometryParameters.rawBounds[3]);
            uint32_t outputWidth =
                static_cast<uint32_t>(geometryParameters.transform[2]);
            uint32_t outputHeight =
                static_cast<uint32_t>(geometryParameters.transform[3]);
            rawParameters.dimensions[2] = static_cast<int32_t>(outputWidth);
            rawParameters.dimensions[3] = static_cast<int32_t>(outputHeight);
            if (bitmapOutput && (bitmapInfo.width != outputWidth || bitmapInfo.height != outputHeight))
                throw std::runtime_error("Capture bitmap dimensions do not match output geometry");
            uint64_t outputBytes64 = static_cast<uint64_t>(outputWidth) *
                                     static_cast<uint64_t>(outputHeight) * (halfFloatOutput ? 8u : 4u);
            if (outputBytes64 > static_cast<uint64_t>(
                    std::numeric_limits<jlong>::max()) ||
                outputCapacity < static_cast<jlong>(outputBytes64)) {
                throw std::runtime_error(
                    "Capture output ByteBuffer is smaller than oriented width times height times four bytes");
            }
            struct ComparisonSample { float protectedRgbY[4]; float recoveredRgbY[4]; float postDrRgbY[4]; float spektraInputRgbY[4]; };
            static_assert(sizeof(ComparisonSample) == 64);
            const uint32_t comparisonSampleWidth = std::min(256u, outputWidth);
            const uint32_t comparisonSampleHeight = std::min(256u, outputHeight);
            const uint64_t comparisonDiagnosticsBytes = static_cast<uint64_t>(comparisonSampleWidth) *
                comparisonSampleHeight * sizeof(ComparisonSample);
            if (comparisonDiagnosticsObject != nullptr &&
                (comparisonDiagnosticsBytes > static_cast<uint64_t>(std::numeric_limits<jlong>::max()) ||
                 comparisonDiagnosticsCapacity < static_cast<jlong>(comparisonDiagnosticsBytes))) {
                throw std::runtime_error("Comparison diagnostic buffer is too small for the matched sample grid");
            }

            std::array<std::byte, kRawColorParametersSize> spektraParameters{};
            std::memcpy(spektraParameters.data(), spektraAddress,
                        spektraParameters.size());
            std::array<std::byte, kSpektraFilmParametersSize> spektraFilmParameters{};
            std::memcpy(spektraFilmParameters.data(), spektraFilmAddress,
                        spektraFilmParameters.size());
            int32_t spektraFilmEnabled = 0;
            std::memcpy(&spektraFilmEnabled, spektraFilmParameters.data(),
                        sizeof(spektraFilmEnabled));
            float shadingWidthValue = 0.0f;
            float shadingHeightValue = 0.0f;
            std::memcpy(&shadingWidthValue, spektraParameters.data() + 136,
                        sizeof(float));
            std::memcpy(&shadingHeightValue, spektraParameters.data() + 140,
                        sizeof(float));
            uint32_t shadingWidth = checkedMapDimension(
                shadingWidthValue, "Lens shading width");
            uint32_t shadingHeight = checkedMapDimension(
                shadingHeightValue, "Lens shading height");
            if ((shadingWidth == 0) != (shadingHeight == 0))
                throw std::runtime_error(
                    "Lens shading width and height must both be zero or positive");
            uint64_t shadingTexels = static_cast<uint64_t>(shadingWidth) *
                                     static_cast<uint64_t>(shadingHeight);
            if (shadingTexels > 1024u * 1024u)
                throw std::runtime_error("Lens shading map is unreasonably large");
            VkDeviceSize shadingBytes = shadingTexels == 0
                ? sizeof(float) * 4
                : shadingTexels * sizeof(float) * 4;
            void* shadingAddress = lensShadingObject == nullptr
                ? nullptr
                : environment->GetDirectBufferAddress(lensShadingObject);
            jlong shadingCapacity = lensShadingObject == nullptr
                ? -1
                : environment->GetDirectBufferCapacity(lensShadingObject);
            if (shadingTexels > 0 &&
                (shadingAddress == nullptr || shadingCapacity <
                    static_cast<jlong>(shadingBytes))) {
                throw std::runtime_error(
                    "Lens shading map must contain width times height interleaved R, G-even, G-odd, B float gains");
            }

            Frame& frame = captureFrame_;
            frame.useSpektraOutput = spektraFilmEnabled != 0;
            recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline",
                "renderer=%p stage=prepare raw=%ux%u output=%ux%u spektra=%d",
                static_cast<void*>(this), rawWidth, rawHeight, outputWidth, outputHeight, frame.useSpektraOutput);
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE,
                                    std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for capture");
            releaseImportedBuffer(frame);
            ensureCaptureResources(outputWidth, outputHeight, halfFloatOutput);
            std::memcpy(&captureChromaStrength_, spektraParameters.data() + 112, sizeof(float));
            if (!std::isfinite(captureChromaStrength_) || captureChromaStrength_ < 0.0f || captureChromaStrength_ > 1.0f)
                throw std::runtime_error("Capture chroma denoise strength must be between 0 and 1");
            if (captureChromaStrength_ > 0.001f) ensureChromaDenoiseResources();
            float recovery = 0.0f;
            std::memcpy(&recovery, spektraParameters.data() + 76, sizeof(float));
            captureHighlightRecovery_ = recovery > 0.5f;
            ensureAmazeResources(rawWidth, rawHeight);
            ensureHighlightRecoveryResources();
            std::memcpy(&frame.shadowStrength, spektraParameters.data() + 108, sizeof(float));
            if (frame.shadowStrength > 0.001f) ensureShadowResources(frame, rawWidth, rawHeight, false);
            shadingBytes = calibrationTableBytes(spektraParameters, shadingTexels, shadingAddress, shadingCapacity);
            updateLensShadingBuffer(frame,
                shadingTexels > 0 || shadingBytes > sizeof(float) * 4 ? shadingAddress : nullptr, shadingBytes);
            float hotPixelRemoval = 0.0f;
            std::memcpy(&hotPixelRemoval, spektraParameters.data() + 12, sizeof(float));
            // The DSP remosaics when it can read the plane, and removes the hot pixels of a frame it does not
            // remosaic; the GPU programs remain the fallback, and read the plane only then.
            const bool remosaicDsp = packedRawBytesObject != nullptr && dspRemosaicAllowed(rawParameters);
            const bool hotPixelsDsp = !remosaicDsp && hotPixelRemoval > 0.5f && packedRawBytesObject != nullptr &&
                dspHotPixelsAllowed(rawParameters);
            importRawBuffer(
                environment, hardwareBufferObject, packedRawBytesObject,
                rawParameters, frame, nullptr, nullptr, remosaicDsp || hotPixelsDsp);
            frame.remosaicOnDsp = remosaicDsp && remosaicPhotoOnDsp(environment, frame, packedRawBytesObject,
                rawParameters, geometryParameters, spektraParameters.data(), hotPixelRemoval > 0.5f);
            frame.hotPixelsOnDsp = hotPixelsDsp && removeHotPixelsOnDsp(environment, frame, packedRawBytesObject,
                rawParameters, geometryParameters, spektraParameters.data());
            if (!frame.remosaicOnDsp) {
                if (!frame.hotPixelsOnDsp) {
                    finishPackedRawUpload(frame);
                    prepareHotPixels(frame, rawParameters, hotPixelRemoval > 0.5f);
                }
                prepareRemosaic(frame, rawParameters);
            }
            frame.pendingRawUpload = {};
            const int32_t croppedCfa = rawParameters.layoutInfo[2] ^ (geometryParameters.rawBounds[0] & 1) ^
                ((geometryParameters.rawBounds[1] & 1) << 1);
            if (captureHighlightRecovery_)
                setHighlightRecoveryFrame(rawParameters, geometryParameters, croppedCfa,
                    spektraParameters.data());
            ensureAmazePipelines(croppedCfa,
                processedRawKind(frame) == RawImportKind::Image ? 1u : 0u);
            if (captureColorPipeline_ == VK_NULL_HANDLE) {
                captureColorPipeline_ = createComputeProgram(
                    kCaptureColorSpirv.data(), kCaptureColorSpirv.size(), nullptr);
            }
            if (comparisonDiagnosticsObject != nullptr && captureColorDiagnosticPipeline_ == VK_NULL_HANDLE) {
                captureColorDiagnosticPipeline_ = createComputeProgram(
                    kCaptureColorDiagnosticSpirv.data(), kCaptureColorDiagnosticSpirv.size(), nullptr);
            }
            if (comparisonDiagnosticsObject != nullptr) ensureCaptureComparisonSamplingPipeline();
            std::memcpy(frame.rawMapped, &rawParameters, sizeof(rawParameters));
            std::memcpy(frame.spektraMapped, spektraParameters.data(),
                        spektraParameters.size());
            std::memcpy(frame.geometryMapped, &geometryParameters,
                        sizeof(geometryParameters));
            updateCaptureDescriptor(frame);
            updateShadowDescriptors(frame, false);
            updateAmazeDescriptors(frame);
            if (comparisonDiagnosticsObject != nullptr) {
                makeBuffer(comparisonDiagnosticsBytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                    VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                    comparisonDiagnosticsBuffer, comparisonDiagnosticsMemory, &comparisonDiagnosticsMapped);
                std::memset(comparisonDiagnosticsMapped, 0, static_cast<size_t>(comparisonDiagnosticsBytes));
            }

            require(vkResetCommandBuffer(frame.commandBuffer, 0),
                    "vkResetCommandBuffer for capture");
            comparisonDiagnosticsDescriptorBound = comparisonDiagnosticsBuffer != VK_NULL_HANDLE;
            VkImage outputImage = recordCaptureCommands(frame, comparisonDiagnosticsBuffer);
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            submit.commandBufferCount = 1;
            submit.pCommandBuffers = &frame.commandBuffer;
            require(vkResetFences(device_, 1, &frame.fence),
                    "vkResetFences for capture");
            VkResult submitResult;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                submitResult = vkQueueSubmit(queue_, 1, &submit, frame.fence);
            }
            if (submitResult != VK_SUCCESS) {
                restoreSignaledFence(frame);
                require(submitResult, "vkQueueSubmit for capture");
            }
            rawSubmitted = true;
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE,
                                    std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for capture RAW processing");
            if (comparisonDiagnosticsBuffer != VK_NULL_HANDLE) {
                std::memcpy(comparisonDiagnosticsAddress, comparisonDiagnosticsMapped,
                    static_cast<size_t>(comparisonDiagnosticsBytes));
                releaseComparisonDiagnostics();
            }
            recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline", "renderer=%p stage=raw_complete",
                                static_cast<void*>(this));
            releaseImportedBuffer(frame);
            // RAW intermediates are no longer needed while the film buffers are allocated.
            destroyAmazeResources();
            destroyShadowResources(frame);
            destroyPackedRawBuffer(frame);
            destroyRawBufferResources(frame.remosaic);
            destroyRawBufferResources(frame.hotPixels);
            releaseDspRemosaic(frame);

            if (frame.useSpektraOutput) {
                const char* spektraError = nullptr;
                if (!SpektraFilmRenderVulkanImagesWithRendererNative(
                        spektraRenderer_.get(), outputImage,
                        captureSpektraImage_, outputWidth, outputHeight,
                        spektraFilmParameters.data(),
                        spektraFilmParameters.size(), spektraTimeSeconds, false,
                        &spektraError)) {
                    throw std::runtime_error(
                        std::string("SpektraFilm capture failed: ") +
                        (spektraError ? spektraError : "unknown native error"));
                }
                outputImage = captureSpektraImage_;
                const auto& diagnostics = spektraRenderer_->lastDiagnostics();
                recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline",
                    "renderer=%p stage=film_complete tiled=%d tiles=%u transient_bytes=%llu",
                    static_cast<void*>(this), diagnostics.tiledRendering, diagnostics.tileCount,
                    static_cast<unsigned long long>(diagnostics.transientCachedBytes));
            }

            recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline", "renderer=%p stage=readback",
                                static_cast<void*>(this));

            require(vkResetCommandBuffer(frame.commandBuffer, 0),
                    "vkResetCommandBuffer for capture readback");
            recordCaptureReadbackCommands(frame, outputImage);
            require(vkResetFences(device_, 1, &frame.fence),
                    "vkResetFences for capture readback");
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                submitResult = vkQueueSubmit(queue_, 1, &submit, frame.fence);
            }
            if (submitResult != VK_SUCCESS) {
                restoreSignaledFence(frame);
                require(submitResult, "vkQueueSubmit for capture readback");
            }
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE,
                                    std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for capture readback");

            std::memcpy(outputAddress, captureStagingMapped_,
                        static_cast<size_t>(outputBytes64));
            recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline", "renderer=%p stage=complete bytes=%llu elapsed_ms=%.1f",
                static_cast<void*>(this), static_cast<unsigned long long>(outputBytes64),
                std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - captureStarted).count());
            pipelineCache_.save();
            if (frame.useSpektraOutput) {
                const auto& diagnostics = spektraRenderer_->lastDiagnostics();
                setDiagnostic("Full-resolution AMAZE capture processed by SpektraFilm (" +
                    std::string(diagnostics.tiledRendering ? "tiled, " : "full-frame, ") +
                    std::to_string(diagnostics.tileCount) + " tiles)");
            } else setDiagnostic("Full-resolution linear AMAZE capture completed");
            releaseCaptureWorkingResources();
            return true;
        } catch (const std::exception& error) {
            if (rawSubmitted && device_ != VK_NULL_HANDLE && queue_ != VK_NULL_HANDLE &&
                captureFrame_.fence != VK_NULL_HANDLE && vkGetFenceStatus(device_, captureFrame_.fence) != VK_SUCCESS) {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                vkQueueWaitIdle(queue_);
            }
            releaseComparisonDiagnostics();
            releaseImportedBuffer(captureFrame_);
            if (!rawSubmitted) {
                captureInitialized_ = false;
                captureSpektraLayoutInitialized_ = false;
                amazeLayoutsInitialized_ = false;
                chromaInitialized_ = false;
            }
            if (device_ != VK_NULL_HANDLE && captureFrame_.fence != VK_NULL_HANDLE &&
                vkGetFenceStatus(device_, captureFrame_.fence) == VK_SUCCESS) {
                releaseCaptureWorkingResources();
            }
            setDiagnostic(error.what());
            return false;
        }
    }

    // Look editor. editorDevelop runs the photo's RAW stage once and keeps the developed image; editorGrade then
    // re-runs only the film stage, and only when the look changed, and reads back any part of the picture scaled to
    // the bitmap. The photo export above is not involved.
    struct EditorImage {
        VkImage image = VK_NULL_HANDLE;
        VkDeviceMemory memory = VK_NULL_HANDLE;
        uint32_t width = 0;
        uint32_t height = 0;
        bool initialized = false;
    };

    bool editorDevelop(
        JNIEnv* environment,
        jobject packedRawBytesObject,
        jobject rawParametersObject,
        jobject rawColorParametersObject,
        jobject geometryParametersObject,
        jobject lensShadingObject)
    {
        const auto started = std::chrono::steady_clock::now();
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        camera_gpu::ExportScope exportScope(true, 0);
        bool rawSubmitted = false;
        editorDeveloped_ = false;
        editorGraded_ = false;
        try {
            if (device_ == VK_NULL_HANDLE) {
                selectDeviceAndQueue();
                createDeviceResources();
            }
            pipelineCache_.refresh();
            void* rawAddress = environment->GetDirectBufferAddress(rawParametersObject);
            jlong rawCapacity = environment->GetDirectBufferCapacity(rawParametersObject);
            void* spektraAddress = environment->GetDirectBufferAddress(rawColorParametersObject);
            jlong spektraCapacity = environment->GetDirectBufferCapacity(rawColorParametersObject);
            void* geometryAddress = environment->GetDirectBufferAddress(geometryParametersObject);
            jlong geometryCapacity = environment->GetDirectBufferCapacity(geometryParametersObject);
            if (packedRawBytesObject == nullptr || rawAddress == nullptr ||
                (rawCapacity != 64 && rawCapacity < static_cast<jlong>(kRawParametersSize)))
                throw std::runtime_error("RAW parameters must be a direct ByteBuffer of at least 64 bytes");
            if (spektraAddress == nullptr || spektraCapacity < static_cast<jlong>(kRawColorParametersSize))
                throw std::runtime_error("RAW color parameters must include the extended V3 response-map block");

            RawParameters rawParameters{};
            std::memcpy(&rawParameters, rawAddress, std::min(static_cast<size_t>(rawCapacity), sizeof(rawParameters)));
            if (rawCapacity == 64) rawParameters.remosaic[1] = rawParameters.layoutInfo[2];
            validateRawParameters(rawParameters);
            auto geometryParameters = readGeometry(geometryAddress, geometryCapacity, rawParameters);
            if (geometryParameters.transform[0] < 0 || geometryParameters.transform[0] > 3 ||
                geometryParameters.transform[2] <= 0 || geometryParameters.transform[3] <= 0)
                throw std::runtime_error("Capture geometry has an invalid transform or output size");
            for (float value : geometryParameters.sourceCrop) {
                if (!std::isfinite(value)) throw std::runtime_error("Capture source crop must be finite");
            }
            if (geometryParameters.sourceCrop[0] < -0.0001f || geometryParameters.sourceCrop[1] < -0.0001f ||
                geometryParameters.sourceCrop[2] <= 0.0f || geometryParameters.sourceCrop[3] <= 0.0f ||
                geometryParameters.sourceCrop[0] + geometryParameters.sourceCrop[2] > 1.0001f ||
                geometryParameters.sourceCrop[1] + geometryParameters.sourceCrop[3] > 1.0001f)
                throw std::runtime_error("Capture source crop must stay within normalized RAW bounds");
            geometryParameters.sourceCrop[0] = std::max(geometryParameters.sourceCrop[0], 0.0f);
            geometryParameters.sourceCrop[1] = std::max(geometryParameters.sourceCrop[1], 0.0f);
            validateRawBounds(geometryParameters, rawParameters);
            const uint32_t rawWidth = static_cast<uint32_t>(geometryParameters.rawBounds[2]);
            const uint32_t rawHeight = static_cast<uint32_t>(geometryParameters.rawBounds[3]);
            const uint32_t outputWidth = static_cast<uint32_t>(geometryParameters.transform[2]);
            const uint32_t outputHeight = static_cast<uint32_t>(geometryParameters.transform[3]);
            rawParameters.dimensions[2] = static_cast<int32_t>(outputWidth);
            rawParameters.dimensions[3] = static_cast<int32_t>(outputHeight);

            std::array<std::byte, kRawColorParametersSize> spektraParameters{};
            std::memcpy(spektraParameters.data(), spektraAddress, spektraParameters.size());
            float shadingWidthValue = 0.0f;
            float shadingHeightValue = 0.0f;
            std::memcpy(&shadingWidthValue, spektraParameters.data() + 136, sizeof(float));
            std::memcpy(&shadingHeightValue, spektraParameters.data() + 140, sizeof(float));
            const uint32_t shadingWidth = checkedMapDimension(shadingWidthValue, "Lens shading width");
            const uint32_t shadingHeight = checkedMapDimension(shadingHeightValue, "Lens shading height");
            if ((shadingWidth == 0) != (shadingHeight == 0))
                throw std::runtime_error("Lens shading width and height must both be zero or positive");
            const uint64_t shadingTexels = static_cast<uint64_t>(shadingWidth) * shadingHeight;
            if (shadingTexels > 1024u * 1024u) throw std::runtime_error("Lens shading map is unreasonably large");
            VkDeviceSize shadingBytes = shadingTexels == 0 ? sizeof(float) * 4 : shadingTexels * sizeof(float) * 4;
            void* shadingAddress = lensShadingObject == nullptr ? nullptr : environment->GetDirectBufferAddress(lensShadingObject);
            const jlong shadingCapacity = lensShadingObject == nullptr ? -1 : environment->GetDirectBufferCapacity(lensShadingObject);
            if (shadingTexels > 0 && (shadingAddress == nullptr || shadingCapacity < static_cast<jlong>(shadingBytes)))
                throw std::runtime_error("Lens shading map must contain width times height interleaved R, G-even, G-odd, B float gains");

            Frame& frame = captureFrame_;
            frame.useSpektraOutput = false;
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE, std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for editor develop");
            releaseImportedBuffer(frame);
            ensureCaptureResources(outputWidth, outputHeight, false);
            // The editor reads back through its own smaller images, so the full-size readback copies can go.
            dropCaptureReadback();
            std::memcpy(&captureChromaStrength_, spektraParameters.data() + 112, sizeof(float));
            if (!std::isfinite(captureChromaStrength_) || captureChromaStrength_ < 0.0f || captureChromaStrength_ > 1.0f)
                throw std::runtime_error("Capture chroma denoise strength must be between 0 and 1");
            if (captureChromaStrength_ > 0.001f) ensureChromaDenoiseResources();
            float recovery = 0.0f;
            std::memcpy(&recovery, spektraParameters.data() + 76, sizeof(float));
            captureHighlightRecovery_ = recovery > 0.5f;
            ensureAmazeResources(rawWidth, rawHeight);
            ensureHighlightRecoveryResources();
            std::memcpy(&frame.shadowStrength, spektraParameters.data() + 108, sizeof(float));
            if (frame.shadowStrength > 0.001f) ensureShadowResources(frame, rawWidth, rawHeight, false);
            shadingBytes = calibrationTableBytes(spektraParameters, shadingTexels, shadingAddress, shadingCapacity);
            updateLensShadingBuffer(frame,
                shadingTexels > 0 || shadingBytes > sizeof(float) * 4 ? shadingAddress : nullptr, shadingBytes);
            float hotPixelRemoval = 0.0f;
            std::memcpy(&hotPixelRemoval, spektraParameters.data() + 12, sizeof(float));
            importRawBuffer(environment, nullptr, packedRawBytesObject, rawParameters, frame, nullptr, nullptr, false);
            frame.remosaicOnDsp = false;
            frame.hotPixelsOnDsp = false;
            finishPackedRawUpload(frame);
            prepareHotPixels(frame, rawParameters, hotPixelRemoval > 0.5f);
            prepareRemosaic(frame, rawParameters);
            frame.pendingRawUpload = {};
            const int32_t croppedCfa = rawParameters.layoutInfo[2] ^ (geometryParameters.rawBounds[0] & 1) ^
                ((geometryParameters.rawBounds[1] & 1) << 1);
            if (captureHighlightRecovery_)
                setHighlightRecoveryFrame(rawParameters, geometryParameters, croppedCfa,
                    spektraParameters.data());
            ensureAmazePipelines(croppedCfa, processedRawKind(frame) == RawImportKind::Image ? 1u : 0u);
            if (captureColorPipeline_ == VK_NULL_HANDLE)
                captureColorPipeline_ = createComputeProgram(kCaptureColorSpirv.data(), kCaptureColorSpirv.size(), nullptr);
            std::memcpy(frame.rawMapped, &rawParameters, sizeof(rawParameters));
            std::memcpy(frame.spektraMapped, spektraParameters.data(), spektraParameters.size());
            std::memcpy(frame.geometryMapped, &geometryParameters, sizeof(geometryParameters));
            updateCaptureDescriptor(frame);
            updateShadowDescriptors(frame, false);
            updateAmazeDescriptors(frame);

            require(vkResetCommandBuffer(frame.commandBuffer, 0), "vkResetCommandBuffer for editor develop");
            const VkImage developed = recordCaptureCommands(frame);
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            submit.commandBufferCount = 1;
            submit.pCommandBuffers = &frame.commandBuffer;
            require(vkResetFences(device_, 1, &frame.fence), "vkResetFences for editor develop");
            VkResult submitResult;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                submitResult = vkQueueSubmit(queue_, 1, &submit, frame.fence);
            }
            if (submitResult != VK_SUCCESS) {
                restoreSignaledFence(frame);
                require(submitResult, "vkQueueSubmit for editor develop");
            }
            rawSubmitted = true;
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE, std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for editor develop");
            releaseImportedBuffer(frame);
            destroyAmazeResources();
            destroyShadowResources(frame);
            destroyPackedRawBuffer(frame);
            destroyRawBufferResources(frame.remosaic);
            destroyRawBufferResources(frame.hotPixels);
            editorDevelopedImage_ = developed;
            editorDeveloped_ = true;
            recordNativeDiagnostic(ANDROID_LOG_INFO, "EditorPipeline", "renderer=%p stage=developed output=%ux%u elapsed_ms=%.1f",
                static_cast<void*>(this), outputWidth, outputHeight,
                std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - started).count());
            pipelineCache_.save();
            return true;
        } catch (const std::exception& error) {
            releaseImportedBuffer(captureFrame_);
            if (!rawSubmitted) {
                captureInitialized_ = false;
                captureSpektraLayoutInitialized_ = false;
                amazeLayoutsInitialized_ = false;
                chromaInitialized_ = false;
            }
            if (device_ != VK_NULL_HANDLE && captureFrame_.fence != VK_NULL_HANDLE &&
                vkGetFenceStatus(device_, captureFrame_.fence) == VK_SUCCESS) {
                editorReleaseLocked();
            }
            setDiagnostic(error.what());
            return false;
        }
    }

    // Renders [viewX, viewY, viewWidth, viewHeight] (fractions of the picture) of the developed image with the
    // film look into the bitmap. The film stage runs again only when the look, time or quality changed; [preview]
    // uses the viewfinder's quicker film path instead of the saved photo's.
    bool editorGrade(JNIEnv* environment, jobject spektraFilmParametersObject, double timeSeconds, jobject bitmapObject,
        float viewX, float viewY, float viewWidth, float viewHeight, bool preview)
    {
        const auto started = std::chrono::steady_clock::now();
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        camera_gpu::ExportScope exportScope(true, 0);
        struct BitmapLock {
            JNIEnv* environment;
            jobject bitmap = nullptr;
            ~BitmapLock() { if (bitmap != nullptr) AndroidBitmap_unlockPixels(environment, bitmap); }
        } bitmapLock{environment};
        if (!editorDeveloped_ || device_ == VK_NULL_HANDLE) {
            setDiagnostic("The editor has no developed RAW");
            return false;
        }
        try {
            void* filmAddress = environment->GetDirectBufferAddress(spektraFilmParametersObject);
            const jlong filmCapacity = environment->GetDirectBufferCapacity(spektraFilmParametersObject);
            if (filmAddress == nullptr || filmCapacity < static_cast<jlong>(kSpektraFilmParametersSize))
                throw std::runtime_error("SpektraFilm parameters must be a direct ByteBuffer of at least 736 bytes");
            std::array<std::byte, kSpektraFilmParametersSize> film{};
            std::memcpy(film.data(), filmAddress, film.size());
            int32_t filmEnabled = 0;
            std::memcpy(&filmEnabled, film.data(), sizeof(filmEnabled));

            AndroidBitmapInfo info{};
            void* pixels = nullptr;
            if (AndroidBitmap_getInfo(environment, bitmapObject, &info) != ANDROID_BITMAP_RESULT_SUCCESS ||
                info.format != ANDROID_BITMAP_FORMAT_RGBA_8888 || info.stride != info.width * 4u ||
                info.width == 0 || info.height == 0 ||
                AndroidBitmap_lockPixels(environment, bitmapObject, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS)
                throw std::runtime_error("Capture requires a mutable tightly packed RGBA8 bitmap");
            bitmapLock.bitmap = bitmapObject;

            const bool filmChanged = filmEnabled != 0 &&
                (!editorGraded_ || editorGradedTime_ != timeSeconds || editorGradedPreview_ != preview || std::memcmp(editorGradedFilm_.data(), film.data(), film.size()) != 0);
            if (filmChanged) {
                editorGraded_ = false;
                const char* spektraError = nullptr;
                if (!SpektraFilmRenderVulkanImagesWithRendererNative(spektraRenderer_.get(), editorDevelopedImage_,
                        captureSpektraImage_, captureWidth_, captureHeight_, film.data(), film.size(), timeSeconds, preview,
                        &spektraError))
                    throw std::runtime_error(std::string("Editor film render failed: ") +
                        (spektraError ? spektraError : "unknown native error"));
                editorGradedFilm_ = film;
                editorGradedTime_ = timeSeconds;
                editorGradedPreview_ = preview;
                editorGraded_ = true;
            }
            const VkImage source = filmEnabled != 0 ? captureSpektraImage_ : editorDevelopedImage_;

            const auto clampView = [](float value) { return std::isfinite(value) ? std::clamp(value, 0.0f, 1.0f) : 0.0f; };
            const int32_t left = static_cast<int32_t>(std::floor(clampView(viewX) * captureWidth_));
            const int32_t top = static_cast<int32_t>(std::floor(clampView(viewY) * captureHeight_));
            const int32_t right = std::max(left + 1, std::min(static_cast<int32_t>(captureWidth_),
                static_cast<int32_t>(std::ceil(clampView(viewX + viewWidth) * captureWidth_))));
            const int32_t bottom = std::max(top + 1, std::min(static_cast<int32_t>(captureHeight_),
                static_cast<int32_t>(std::ceil(clampView(viewY + viewHeight) * captureHeight_))));

            // Steps from the visible part down to the bitmap. Every step after the first halves the size, so the
            // result averages the pixels it covers instead of skipping them.
            std::vector<std::pair<uint32_t, uint32_t>> steps;
            {
                const double factor = std::max(double(right - left) / info.width, double(bottom - top) / info.height);
                int levels = factor > 4.0 ? static_cast<int>(std::ceil(std::log2(factor))) - 2 : 0;
                for (int level = levels; level >= 1; --level)
                    steps.emplace_back(info.width << level, info.height << level);
            }
            steps.emplace_back(info.width, info.height);
            ensureEditorReadback(steps, info.width, info.height);

            Frame& frame = captureFrame_;
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE, std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for editor readback");
            require(vkResetCommandBuffer(frame.commandBuffer, 0), "vkResetCommandBuffer for editor readback");
            recordEditorReadback(frame.commandBuffer, source, {left, top, right, bottom}, info.width, info.height);
            VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            submit.commandBufferCount = 1;
            submit.pCommandBuffers = &frame.commandBuffer;
            require(vkResetFences(device_, 1, &frame.fence), "vkResetFences for editor readback");
            VkResult submitResult;
            {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                submitResult = vkQueueSubmit(queue_, 1, &submit, frame.fence);
            }
            if (submitResult != VK_SUCCESS) {
                restoreSignaledFence(frame);
                require(submitResult, "vkQueueSubmit for editor readback");
            }
            require(vkWaitForFences(device_, 1, &frame.fence, VK_TRUE, std::numeric_limits<uint64_t>::max()),
                    "vkWaitForFences for editor readback");
            std::memcpy(pixels, editorStagingMapped_, static_cast<size_t>(info.width) * info.height * 4u);
            recordNativeDiagnostic(ANDROID_LOG_INFO, "EditorPipeline",
                "renderer=%p stage=graded film=%d view=%dx%d output=%ux%u steps=%zu elapsed_ms=%.1f",
                static_cast<void*>(this), filmChanged ? 1 : 0, right - left, bottom - top, info.width, info.height,
                steps.size(), std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - started).count());
            return true;
        } catch (const std::exception& error) {
            editorGraded_ = false;
            setDiagnostic(error.what());
            return false;
        }
    }

    void editorRelease()
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        if (device_ == VK_NULL_HANDLE) return;
        if (captureFrame_.fence != VK_NULL_HANDLE)
            vkWaitForFences(device_, 1, &captureFrame_.fence, VK_TRUE, std::numeric_limits<uint64_t>::max());
        editorReleaseLocked();
    }

    void editorReleaseLocked()
    {
        editorDeveloped_ = false;
        editorGraded_ = false;
        editorDevelopedImage_ = VK_NULL_HANDLE;
        destroyEditorReadback();
        releaseCaptureWorkingResources();
    }

    void dropCaptureReadback()
    {
        if (captureStagingMapped_ != nullptr) vkUnmapMemory(device_, captureStagingMemory_);
        if (captureStaging_ != VK_NULL_HANDLE) vkDestroyBuffer(device_, captureStaging_, nullptr);
        if (captureStagingMemory_ != VK_NULL_HANDLE) vkFreeMemory(device_, captureStagingMemory_, nullptr);
        if (captureReadbackImage_ != VK_NULL_HANDLE) vkDestroyImage(device_, captureReadbackImage_, nullptr);
        if (captureReadbackMemory_ != VK_NULL_HANDLE) vkFreeMemory(device_, captureReadbackMemory_, nullptr);
        captureStagingMapped_ = nullptr;
        captureStaging_ = VK_NULL_HANDLE;
        captureStagingMemory_ = VK_NULL_HANDLE;
        captureReadbackImage_ = VK_NULL_HANDLE;
        captureReadbackMemory_ = VK_NULL_HANDLE;
        captureReadbackInitialized_ = false;
    }

    void ensureEditorReadback(const std::vector<std::pair<uint32_t, uint32_t>>& steps, uint32_t width, uint32_t height)
    {
        bool same = editorSteps_.size() == steps.size();
        for (size_t index = 0; same && index < steps.size(); ++index)
            same = editorSteps_[index].width == steps[index].first && editorSteps_[index].height == steps[index].second;
        if (!same) {
            for (auto& step : editorSteps_) destroyEditorImage(step);
            editorSteps_.assign(steps.size(), {});
            for (size_t index = 0; index < steps.size(); ++index) {
                EditorImage& step = editorSteps_[index];
                VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
                imageInfo.imageType = VK_IMAGE_TYPE_2D;
                imageInfo.format = VK_FORMAT_R8G8B8A8_UNORM;
                imageInfo.extent = {steps[index].first, steps[index].second, 1};
                imageInfo.mipLevels = 1;
                imageInfo.arrayLayers = 1;
                imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
                imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
                imageInfo.usage = VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
                imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
                imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
                require(vkCreateImage(device_, &imageInfo, nullptr, &step.image), "vkCreateImage for editor readback");
                VkMemoryRequirements requirements{};
                vkGetImageMemoryRequirements(device_, step.image, &requirements);
                VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
                allocation.allocationSize = requirements.size;
                allocation.memoryTypeIndex = memoryType(requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
                require(vkAllocateMemory(device_, &allocation, nullptr, &step.memory), "vkAllocateMemory for editor readback");
                require(vkBindImageMemory(device_, step.image, step.memory, 0), "vkBindImageMemory for editor readback");
                step.width = steps[index].first;
                step.height = steps[index].second;
            }
        }
        const VkDeviceSize stagingSize = VkDeviceSize(width) * height * 4u;
        if (editorStagingSize_ != stagingSize) {
            destroyEditorStaging();
            makeBuffer(stagingSize, VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                editorStaging_, editorStagingMemory_, &editorStagingMapped_);
            editorStagingSize_ = stagingSize;
        }
    }

    void recordEditorReadback(VkCommandBuffer command, VkImage source, std::array<int32_t, 4> region,
        uint32_t width, uint32_t height)
    {
        VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        require(vkBeginCommandBuffer(command, &begin), "vkBeginCommandBuffer for editor readback");
        const VkImageSubresourceRange range{VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        const auto barrier = [&](VkImage image, VkAccessFlags srcAccess, VkAccessFlags dstAccess, VkImageLayout from,
                                 VkImageLayout to, VkPipelineStageFlags srcStage, VkPipelineStageFlags dstStage) {
            VkImageMemoryBarrier value{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            value.srcAccessMask = srcAccess;
            value.dstAccessMask = dstAccess;
            value.oldLayout = from;
            value.newLayout = to;
            value.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            value.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            value.image = image;
            value.subresourceRange = range;
            vkCmdPipelineBarrier(command, srcStage, dstStage, 0, 0, nullptr, 0, nullptr, 1, &value);
        };
        barrier(source, VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT, VK_ACCESS_TRANSFER_READ_BIT,
            VK_IMAGE_LAYOUT_GENERAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT);
        VkImage from = source;
        VkOffset3D fromStart{region[0], region[1], 0};
        VkOffset3D fromEnd{region[2], region[3], 1};
        for (EditorImage& step : editorSteps_) {
            barrier(step.image, step.initialized ? VK_ACCESS_TRANSFER_READ_BIT : 0, VK_ACCESS_TRANSFER_WRITE_BIT,
                step.initialized ? VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL : VK_IMAGE_LAYOUT_UNDEFINED,
                VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
                step.initialized ? VK_PIPELINE_STAGE_TRANSFER_BIT : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_TRANSFER_BIT);
            VkImageBlit blit{};
            blit.srcSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
            blit.srcOffsets[0] = fromStart;
            blit.srcOffsets[1] = fromEnd;
            blit.dstSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
            blit.dstOffsets[1] = {static_cast<int32_t>(step.width), static_cast<int32_t>(step.height), 1};
            vkCmdBlitImage(command, from, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, step.image,
                VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &blit, VK_FILTER_LINEAR);
            barrier(step.image, VK_ACCESS_TRANSFER_WRITE_BIT, VK_ACCESS_TRANSFER_READ_BIT,
                VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_TRANSFER_BIT);
            step.initialized = true;
            from = step.image;
            fromStart = {0, 0, 0};
            fromEnd = {static_cast<int32_t>(step.width), static_cast<int32_t>(step.height), 1};
        }
        VkBufferImageCopy copy{};
        copy.imageSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
        copy.imageExtent = {width, height, 1};
        vkCmdCopyImageToBuffer(command, editorSteps_.back().image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
            editorStaging_, 1, &copy);
        barrier(source, VK_ACCESS_TRANSFER_READ_BIT, VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT,
            VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, VK_IMAGE_LAYOUT_GENERAL,
            VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT);
        VkBufferMemoryBarrier stagingForHost{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        stagingForHost.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        stagingForHost.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
        stagingForHost.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        stagingForHost.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        stagingForHost.buffer = editorStaging_;
        stagingForHost.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, 0, nullptr,
            1, &stagingForHost, 0, nullptr);
        require(vkEndCommandBuffer(command), "vkEndCommandBuffer for editor readback");
    }

    void destroyEditorImage(EditorImage& image)
    {
        if (image.image != VK_NULL_HANDLE) vkDestroyImage(device_, image.image, nullptr);
        if (image.memory != VK_NULL_HANDLE) vkFreeMemory(device_, image.memory, nullptr);
        image = {};
    }

    void destroyEditorStaging()
    {
        if (editorStagingMapped_ != nullptr) vkUnmapMemory(device_, editorStagingMemory_);
        if (editorStaging_ != VK_NULL_HANDLE) vkDestroyBuffer(device_, editorStaging_, nullptr);
        if (editorStagingMemory_ != VK_NULL_HANDLE) vkFreeMemory(device_, editorStagingMemory_, nullptr);
        editorStagingMapped_ = nullptr;
        editorStaging_ = VK_NULL_HANDLE;
        editorStagingMemory_ = VK_NULL_HANDLE;
        editorStagingSize_ = 0;
    }

    void destroyEditorReadback()
    {
        if (device_ == VK_NULL_HANDLE) return;
        for (auto& step : editorSteps_) destroyEditorImage(step);
        editorSteps_.clear();
        destroyEditorStaging();
    }

    std::string diagnostic() const
    {
        std::lock_guard<std::mutex> lock(diagnosticMutex_);
        return diagnostic_;
    }

private:
    struct PresentSamples {
        static constexpr uint32_t kCount = 16;
        VkBuffer buffer = VK_NULL_HANDLE;
        VkDeviceMemory memory = VK_NULL_HANDLE;
        void* mapped = nullptr;
        bool recorded = false;
        bool ready = false;
        bool spektra = false;
        uint64_t sequence = 0;
        uint32_t imageIndex = 0;
        VkExtent2D extent{};
        float aspect = 0;
        float blur = 0;
    };

    struct PreviewTexture {
        VkImage image = VK_NULL_HANDLE;
        VkDeviceMemory memory = VK_NULL_HANDLE;
        VkImageView view = VK_NULL_HANDLE;
        VkBuffer staging = VK_NULL_HANDLE;
        VkDeviceMemory stagingMemory = VK_NULL_HANDLE;
        void* mapped = nullptr;
        VkFormat format = VK_FORMAT_UNDEFINED;
        VkImageUsageFlags usage = 0;
        uint32_t stagingPixelBytes = 0;
        uint32_t width = 0;
        uint32_t height = 0;
        bool initialized = false;
        bool uploadPending = false;
    };

    struct HistogramKey {
        uint64_t epoch = 0;
        int64_t generation = 0;
        float cropAspect = 0;
        PreviewPresentation presentation;

        bool operator==(const HistogramKey& other) const {
            return epoch == other.epoch && generation == other.generation && cropAspect == other.cropAspect &&
                presentation.aspect == other.presentation.aspect && presentation.crop == other.presentation.crop;
        }
    };

    jintArray readHistogram(JNIEnv* environment, bool bins)
    {
        constexpr size_t pixels = 128 * 128;
        const auto* bytes = static_cast<const uint8_t*>(histogramTexture_.mapped);
        if (bins) {
            std::array<jint, 768> counts{};
            if (histogramGpuRequest_) std::memcpy(counts.data(), bytes, sizeof(counts));
            else for (size_t index = 0; index < pixels; ++index) {
                ++counts[bytes[index * 4]];
                ++counts[256 + bytes[index * 4 + 1]];
                ++counts[512 + bytes[index * 4 + 2]];
            }
            jintArray result = environment->NewIntArray(counts.size());
            if (result) environment->SetIntArrayRegion(result, 0, counts.size(), counts.data());
            return result;
        }
        std::array<jint, pixels> colors{};
        for (size_t index = 0; index < pixels; ++index)
            colors[index] = static_cast<jint>(0xff000000u | (bytes[index * 4] << 16) |
                (bytes[index * 4 + 1] << 8) | bytes[index * 4 + 2]);
        jintArray result = environment->NewIntArray(colors.size());
        if (result) environment->SetIntArrayRegion(result, 0, colors.size(), colors.data());
        return result;
    }

    void prepareHistogramProgram()
    {
        if (!histogramDescriptorLayout_) {
            const std::array<VkDescriptorSetLayoutBinding, 2> bindings{{
                {0, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = bindings.size();
            info.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &histogramDescriptorLayout_), "vkCreateDescriptorSetLayout");
        }
        if (!histogramPipelineLayout_) {
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &histogramDescriptorLayout_;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &histogramPipelineLayout_), "vkCreatePipelineLayout");
        }
        if (!histogramPipeline_) histogramPipeline_ = createComputeProgram(kHistogramSpirv.data(), kHistogramSpirv.size(), nullptr, histogramPipelineLayout_);
    }

    void prepareHistogramPipeline()
    {
        prepareHistogramProgram();
        if (!histogramDescriptorPool_) {
            const std::array<VkDescriptorPoolSize, 2> sizes{{
                {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1}, {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1}}};
            VkDescriptorPoolCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            info.maxSets = 1;
            info.poolSizeCount = sizes.size();
            info.pPoolSizes = sizes.data();
            require(vkCreateDescriptorPool(device_, &info, nullptr, &histogramDescriptorPool_), "vkCreateDescriptorPool");
        }
        if (!histogramDescriptor_) {
            VkDescriptorSetAllocateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            info.descriptorPool = histogramDescriptorPool_;
            info.descriptorSetCount = 1;
            info.pSetLayouts = &histogramDescriptorLayout_;
            require(vkAllocateDescriptorSets(device_, &info, &histogramDescriptor_), "vkAllocateDescriptorSets");
            const VkDescriptorImageInfo image{VK_NULL_HANDLE, histogramTexture_.view, VK_IMAGE_LAYOUT_GENERAL};
            const VkDescriptorBufferInfo buffer{histogramTexture_.staging, 0, 768 * sizeof(uint32_t)};
            std::array<VkWriteDescriptorSet, 2> writes{};
            for (uint32_t index = 0; index < writes.size(); ++index) {
                writes[index].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
                writes[index].dstSet = histogramDescriptor_;
                writes[index].dstBinding = index;
                writes[index].descriptorCount = 1;
            }
            writes[0].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
            writes[0].pImageInfo = &image;
            writes[1].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
            writes[1].pBufferInfo = &buffer;
            vkUpdateDescriptorSets(device_, writes.size(), writes.data(), 0, nullptr);
        }
        recordNativeDiagnostic(ANDROID_LOG_INFO, "ViewfinderHistogram", "bins=768 gpu=1");
    }

    void drainHistogram()
    {
        if (histogramPending_) vkWaitForFences(device_, 1, &histogramFence_, VK_TRUE, UINT64_MAX);
        histogramPending_ = false;
    }

    struct ShadowResources {
        PreviewTexture source;
        std::array<PreviewTexture, 3> mask;
        VkFramebuffer framebuffer = VK_NULL_HANDLE;
        VkDescriptorPool pool = VK_NULL_HANDLE;
        std::array<VkDescriptorSet, 4> descriptors{};
        uint32_t fullWidth = 0;
        uint32_t fullHeight = 0;
    };

    struct RawBufferResources {
        VkBuffer output = VK_NULL_HANDLE;
        VkDeviceMemory memory = VK_NULL_HANDLE;
        VkDeviceSize capacity = 0;
        VkBuffer uniform = VK_NULL_HANDLE;
        VkDeviceMemory uniformMemory = VK_NULL_HANDLE;
        void* mapped = nullptr;
        // The buffer later steps read: output, or a buffer the DSP fills.
        VkBuffer target = VK_NULL_HANDLE;
        VkDescriptorPool pool = VK_NULL_HANDLE;
        VkDescriptorSet descriptor = VK_NULL_HANDLE;
        VkPipeline pipeline = VK_NULL_HANDLE;
        uint32_t width = 0;
        uint32_t height = 0;
        bool enabled = false;
        bool previewSized = false;
        bool reduced = false;
    };

    struct FocusLoupeFrame {
        VkBuffer input = VK_NULL_HANDLE;
        VkDeviceMemory inputMemory = VK_NULL_HANDLE;
        void* inputMapped = nullptr;
        VkDeviceSize inputCapacity = 0;
        // The region as the DSP copies it: a hardware buffer the DSP writes, imported as a storage buffer.
        AHardwareBuffer* dspBuffer = nullptr;
        uint16_t* dspMapped = nullptr;
        VkBuffer dspInput = VK_NULL_HANDLE;
        VkDeviceMemory dspMemory = VK_NULL_HANDLE;
        VkDeviceSize dspCapacity = 0;
        VkBuffer score = VK_NULL_HANDLE;
        VkDeviceMemory scoreMemory = VK_NULL_HANDLE;
        void* scoreMapped = nullptr;
        PreviewTexture mosaic;
        PreviewTexture output;
        PreviewTexture detail;
        PreviewTexture display;
        PreviewTexture source;
        VkDescriptorPool pool = VK_NULL_HANDLE;
        VkDescriptorSet compute = VK_NULL_HANDLE;
        VkDescriptorSet draw = VK_NULL_HANDLE;
        focus_loupe::Region region;
        focus_loupe::Request request;
        int block = 1;
        int orientation = 0;
        int mirror = 0;
        bool lightweight = false;
        bool active = false;
        bool scorePending = false;
    };

    struct Frame {
        RawBufferResources remosaic;
        RawBufferResources hotPixels;
        ShadowResources shadows;
        float shadowStrength = 0.0f;
        RawPreviewMetrics metrics;
        PresentSamples samples;
        VkCommandBuffer commandBuffer = VK_NULL_HANDLE;
        VkCommandBuffer rawCommandBuffer = VK_NULL_HANDLE;
        VkFence fence = VK_NULL_HANDLE;
        VkSemaphore imageAvailable = VK_NULL_HANDLE;
        bool acquirePending = false;
        VkBuffer rawUniform = VK_NULL_HANDLE;
        VkDeviceMemory rawUniformMemory = VK_NULL_HANDLE;
        void* rawMapped = nullptr;
        VkBuffer spektraUniform = VK_NULL_HANDLE;
        VkDeviceMemory spektraUniformMemory = VK_NULL_HANDLE;
        void* spektraMapped = nullptr;
        VkBuffer geometryUniform = VK_NULL_HANDLE;
        VkDeviceMemory geometryUniformMemory = VK_NULL_HANDLE;
        void* geometryMapped = nullptr;
        VkBuffer lensShadingBuffer = VK_NULL_HANDLE;
        VkDeviceMemory lensShadingMemory = VK_NULL_HANDLE;
        void* lensShadingMapped = nullptr;
        VkDeviceSize lensShadingCapacity = 0;
        bool lensShadingInitialized = false;
        bool lensTextureSourceDirty = true;
        PreviewTexture lensTexture;
        bool textureShading = false;
        PreviewTexture unpackedTexture;
        // Live stabilization in two steps: the recording colour step fills a sensor-aligned
        // picture of the area this frame needs, then a warp moves it by the gyro correction.
        struct StabilizedStage {
            bool active = false;
            PreviewTexture source;
            PreviewTexture grid;
            VkBuffer rawUniform = VK_NULL_HANDLE;
            VkDeviceMemory rawMemory = VK_NULL_HANDLE;
            void* rawMapped = nullptr;
            VkBuffer geometryUniform = VK_NULL_HANDLE;
            VkDeviceMemory geometryMemory = VK_NULL_HANDLE;
            void* geometryMapped = nullptr;
            VkDescriptorPool pool = VK_NULL_HANDLE;
            VkDescriptorSet colorSet = VK_NULL_HANDLE;
            VkDescriptorSet warpSet = VK_NULL_HANDLE;
            float origin[2]{};
            float covered[2]{};
            // Sensor-oriented size of the coloured area, and the upright size it is stored at.
            uint32_t width = 0;
            uint32_t height = 0;
            uint32_t uprightWidth = 0;
            uint32_t uprightHeight = 0;
        } stabilizedStage;
        bool unpackRaw = false;
        bool bayerCells = false;
        bool recordingDownsample = false;
        bool recordingNative = false;
        bool recordingTile = false;
        bool cellLinearSupported = false;
        std::unique_ptr<CameraBayerBridge> cameraBridge;
        std::unique_ptr<DspCellBuilder> dspCells;
        // Quad-Bayer remosaic on the DSP, written into a hardware buffer imported as the remosaic output.
        std::unique_ptr<DspRemosaic> dspRemosaic;
        AHardwareBuffer* dspRemosaicImported = nullptr;
        VkBuffer dspRemosaicBuffer = VK_NULL_HANDLE;
        VkDeviceMemory dspRemosaicMemory = VK_NULL_HANDLE;
        // Set when this frame's remosaic, with hot pixel removal, was done on the DSP.
        bool remosaicOnDsp = false;
        // Set when the DSP removed this frame's hot pixels without a remosaic, into the same hardware buffer.
        bool hotPixelsOnDsp = false;
        bool areaPrefilter = false;
        bool mhcPrefilter = false;
        bool nativeRawQuad = false;
        VkBuffer areaWeights = VK_NULL_HANDLE;
        VkDeviceMemory areaWeightsMemory = VK_NULL_HANDLE;
        VkDeviceSize areaWeightsCapacity = 0;
        std::array<float, 4> areaWeightsKey{};
        bool areaWeightsReady = false;
        VkPipeline unpackPipeline = VK_NULL_HANDLE;
        VkDescriptorSet computeDescriptor = VK_NULL_HANDLE;
        bool computeDescriptorsDirty = true;
        VkDescriptorSet presentDescriptor = VK_NULL_HANDLE;
        VkDescriptorSet videoDescriptor = VK_NULL_HANDLE;
        float focusStrength = 0.0f;
        float exposureZebra = 0.0f;
        VkBuffer exposureRange = VK_NULL_HANDLE;
        VkDeviceMemory exposureRangeMemory = VK_NULL_HANDLE;
        VkBuffer meterResult = VK_NULL_HANDLE;
        VkBuffer meterPixels = VK_NULL_HANDLE;
        VkDeviceMemory meterPixelsMemory = VK_NULL_HANDLE;
        VkDeviceMemory meterMemory = VK_NULL_HANDLE;
        void* meterMapped = nullptr;
        int64_t meterId = 0;
        VkDescriptorPool averagePool = VK_NULL_HANDLE;
        VkDescriptorSet averageDescriptor = VK_NULL_HANDLE;
        int averageCount = 1;
        int averageIndex = 0;
        int averageEncodeSdr = 0;
        PreviewTexture videoChromaOutput;
        PreviewTexture videoChromaTemporary;
        VkDescriptorPool videoChromaPool = VK_NULL_HANDLE;
        std::array<VkDescriptorSet, 3> videoChromaDescriptors{};
        float videoChromaStrength = 0.0f;
        int videoChromaEncodeSdr = 0;
        PreviewTexture focusIntermediate;
        PreviewTexture focusOutput;
        VkDescriptorPool focusPool = VK_NULL_HANDLE;
        std::array<VkDescriptorSet, 2> focusDescriptors{};
        FocusLoupeFrame loupe;
        VkImage processingImage = VK_NULL_HANDLE;
        VkDeviceMemory processingMemory = VK_NULL_HANDLE;
        VkImageView processingView = VK_NULL_HANDLE;
        VkFramebuffer processingFramebuffer = VK_NULL_HANDLE;
        bool processingInitialized = false;
        // While recording without later processing passes, the frame writes a 10-bit image instead
        // of the half-float one. The inactive set is kept here and swapped back when needed.
        bool compactActive = false;
        VkImage stashedImage = VK_NULL_HANDLE;
        VkDeviceMemory stashedMemory = VK_NULL_HANDLE;
        VkImageView stashedView = VK_NULL_HANDLE;
        bool stashedInitialized = false;
        VkImage spektraImage = VK_NULL_HANDLE;
        VkDeviceMemory spektraMemory = VK_NULL_HANDLE;
        VkImageView spektraView = VK_NULL_HANDLE;
        bool spektraLayoutInitialized = false;
        bool spektraInitialized = false;
        bool useSpektraOutput = false;
        bool useSharedRawTile = false;
        bool reusePreviewShading = false;
        bool rasterRaw = false;
        VkPipeline previewPipeline = VK_NULL_HANDLE;
        RawImportKind rawImportKind = RawImportKind::None;
        VkBuffer packedRawBuffer = VK_NULL_HANDLE;
        // A camera plane whose copy into packedRawBuffer waits until the DSP remosaic is known to have failed.
        struct PendingRawUpload {
            const void* source = nullptr;
            size_t bytes = 0;
            size_t alignedBytes = 0;
        } pendingRawUpload;
        std::unique_ptr<RawUploadPool::GpuUse> rawUpload;
        uint64_t rawUploadGeneration = 0;
        VkDeviceMemory packedRawMemory = VK_NULL_HANDLE;
        void* packedRawMapped = nullptr;
        bool packedRawCoherent = false;
        VkDeviceSize packedRawCapacity = 0;
        VkImage importedImage = VK_NULL_HANDLE;
        VkImageView importedImageView = VK_NULL_HANDLE;
        VkDeviceMemory importedMemory = VK_NULL_HANDLE;
        AHardwareBuffer* retainedHardwareBuffer = nullptr;
        bool ispActive = false;
        bool ispImageInput = false;
        VkBuffer ispUniform = VK_NULL_HANDLE;
        VkDeviceMemory ispUniformMemory = VK_NULL_HANDLE;
        void* ispMapped = nullptr;
        VkBuffer ispPlanes = VK_NULL_HANDLE;
        VkDeviceMemory ispPlanesMemory = VK_NULL_HANDLE;
        void* ispPlanesMapped = nullptr;
        VkDeviceSize ispPlanesCapacity = 0;
        bool ispPlanesCoherent = false;
        VkImage ispImage = VK_NULL_HANDLE;
        VkImageView ispImageView = VK_NULL_HANDLE;
        VkDeviceMemory ispImageMemory = VK_NULL_HANDLE;
        AHardwareBuffer* ispRetainedBuffer = nullptr;
        VkDescriptorSet ispBufferDescriptor = VK_NULL_HANDLE;
        VkDescriptorSet ispImageDescriptor = VK_NULL_HANDLE;
    };

    enum AmazeStage : size_t {
        // Demosaic passes AmazeLoad to AmazeOutput run per tile.
        AmazeLoad = 0,
        AmazeOutput = 12,
        // Copies the mosaic into the buffer that highlight recovery rebuilds before the demosaic.
        AmazeHrInput = 13,
        AmazeStageCount = 14,
    };

    enum AmazeInput : size_t {
        AmazeBufferInput = 0,
        AmazeImageInput = 1,
        AmazeInputCount = 2,
    };

    void setDiagnostic(const std::string& value)
    {
        std::lock_guard<std::mutex> lock(diagnosticMutex_);
        if (diagnostic_ != value) {
            recordNativeDiagnostic(ANDROID_LOG_INFO, "VulkanRenderer", "renderer=%p %s",
                                static_cast<void*>(this), value.c_str());
        }
        diagnostic_ = value;
    }

    float lensSwitchBlurStrength() const
    {
        const auto now = std::chrono::steady_clock::now();
        if (lensSwitchRevealPending_)
            return 1.0f;
        if (!lensSwitchRevealActive_)
            return 0.0f;

        const float elapsed = std::chrono::duration<float>(
            now - lensSwitchRevealStarted_).count();
        const float progress = std::clamp(
            elapsed / kLensSwitchRevealSeconds, 0.0f, 1.0f);
        if (progress >= 1.0f)
            return 0.0f;
        const float eased = progress * progress * (3.0f - 2.0f * progress);
        return 1.0f - eased;
    }

    void finishLensSwitchPresentation()
    {
        const auto now = std::chrono::steady_clock::now();
        if (lensSwitchRevealPending_) {
            lensSwitchRevealPending_ = false;
            lensSwitchRevealActive_ = true;
            lensSwitchRevealStarted_ = now;
            return;
        }
        if (lensSwitchRevealActive_ &&
            std::chrono::duration<float>(
                now - lensSwitchRevealStarted_).count() >=
                kLensSwitchRevealSeconds) {
            lensSwitchRevealActive_ = false;
        }
    }

    void restoreSignaledFence(Frame& frame)
    {
        if (frame.fence != VK_NULL_HANDLE)
            vkDestroyFence(device_, frame.fence, nullptr);
        frame.fence = VK_NULL_HANDLE;
        VkFenceCreateInfo fenceInfo{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
        fenceInfo.flags = VK_FENCE_CREATE_SIGNALED_BIT;
        require(vkCreateFence(device_, &fenceInfo, nullptr, &frame.fence),
                "vkCreateFence after failed submit");
    }

    static uint32_t checkedMapDimension(float value, const char* name)
    {
        if (!std::isfinite(value) || value < 0.0f || value > 65535.0f ||
            std::abs(value - std::round(value)) > 0.001f) {
            throw std::runtime_error(std::string(name) +
                                     " must be a nonnegative integer");
        }
        return static_cast<uint32_t>(std::round(value));
    }

    VkDeviceSize calibrationTableBytes(
        const std::array<std::byte, kRawColorParametersSize>& color,
        uint64_t shadingTexels, const void* address, jlong capacity) const
    {
        auto integer = [](float value, uint32_t maximum) -> uint32_t {
            if (!std::isfinite(value) || value < 0.0f || value > maximum || value != std::floor(value))
                throw std::runtime_error("Invalid DCP calibration table index");
            return static_cast<uint32_t>(value);
        };
        float offsetValue, weight;
        std::memcpy(&offsetValue, color.data() + 96, sizeof(float));
        std::memcpy(&weight, color.data() + 100, sizeof(float));
        const uint64_t offset = integer(offsetValue, 1024u * 1024u);
        const uint64_t prefix = std::max<uint64_t>(1, shadingTexels);
        if (offset == 0) return prefix * 16;
        if (offset != prefix || address == nullptr || capacity < static_cast<jlong>((offset + 2) * 16) ||
            !std::isfinite(weight) || weight < 0.0f || weight > 1.0f)
            throw std::runtime_error("DCP calibration tables are missing or invalid");
        const float* data = static_cast<const float*>(address) + offset * 4;
        const uint64_t hue = integer(data[0], 131072);
        const uint64_t saturation = integer(data[1], 131072);
        const uint64_t value = integer(data[2], 131072);
        integer(data[3], 1);
        const uint64_t entries = hue * saturation * value;
        if (hue < 1 || saturation < 2 || value < 1 || entries > 131072)
            throw std::runtime_error("Invalid DCP calibration dimensions");
        const uint64_t first = integer(data[4], 262146);
        const uint64_t second = integer(data[5], 262146);
        const uint64_t count = integer(data[6], 262146);
        const uint64_t bytes = (offset + count) * 16;
        if (first != 2 || (second != 2 && second != 2 + entries) || count != second + entries ||
            bytes > physicalProperties_.limits.maxStorageBufferRange || capacity < static_cast<jlong>(bytes))
            throw std::runtime_error("DCP calibration tables are truncated or too large");
        for (uint64_t i = 2; i < count; ++i) {
            if (!std::isfinite(data[i * 4]) || std::abs(data[i * 4]) > 360.0f ||
                !std::isfinite(data[i * 4 + 1]) || data[i * 4 + 1] < 0.0f ||
                !std::isfinite(data[i * 4 + 2]) || data[i * 4 + 2] < 0.0f)
                throw std::runtime_error("DCP calibration contains invalid adjustments");
        }
        return bytes;
    }

    bool collectExposureMeter(ExposureMeterExchange& meter)
    {
        bool found = false;
        const bool check = dspMeterCheck();
        int64_t id = 0;
        float ev = 0.0f;
        double computeMs = 0.0, gatherMs = 0.0;
        if (DspMeter::shared().take(id, ev, computeMs, gatherMs)) {
            if (check) {
                compareMeterReadings(dspMeterReadings_, gpuMeterReadings_, {id, ev, computeMs, gatherMs}, true);
            } else if (id > meter.resultId) {
                meter.resultId = id;
                meter.correctionEv = ev;
                found = true;
            }
        }
        for (Frame& completed : frames_) {
            if (completed.meterId == 0 || completed.fence == VK_NULL_HANDLE ||
                vkGetFenceStatus(device_, completed.fence) != VK_SUCCESS) continue;
            if (completed.meterId > meter.resultId) {
                meter.resultId = completed.meterId;
                float ev = 0.0f;
                std::memcpy(&ev, completed.meterMapped, sizeof(ev));
                meter.correctionEv = ev;
                found = true;
                if (check) compareMeterReadings(gpuMeterReadings_, dspMeterReadings_, {completed.meterId, ev, 0.0, 0.0}, false);
            }
            completed.meterId = 0;
        }
        return found;
    }

    struct MeterReading {
        int64_t id;
        float ev;
        double computeMs;
        double gatherMs;
    };

    // Debug comparison of DSP and GPU readings for the same request, whichever arrives second.
    void compareMeterReadings(std::deque<MeterReading>& own, std::deque<MeterReading>& other, MeterReading reading,
                              bool fromDsp)
    {
        for (auto match = other.begin(); match != other.end(); ++match) {
            if (match->id != reading.id) continue;
            const MeterReading dsp = fromDsp ? reading : *match;
            const MeterReading gpu = fromDsp ? *match : reading;
            other.erase(match);
            const double difference = std::abs(static_cast<double>(dsp.ev) - gpu.ev);
            dspMeterLargest_ = std::max(dspMeterLargest_, difference);
            if (++dspMeterCompared_ % 30 == 0) {
                recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
                    "DSP meter check: %d readings, source=%s, last gpu=%.4f dsp=%.4f EV, largest difference %.4f EV, "
                    "dsp_ms=%.2f copy_ms=%.2f", dspMeterCompared_, dspMeterSourceName_, gpu.ev, dsp.ev, dspMeterLargest_,
                    dsp.computeMs, dsp.gatherMs);
                dspMeterLargest_ = 0.0;
            }
            return;
        }
        own.push_back(reading);
        if (own.size() > 16) own.pop_front();
    }

    // Metering runs on the GPU, which is already busy with the frame. Waking the DSP for every
    // frame cost about 0.4 W on an idle viewfinder, so the DSP meter is only used when requested.
    static bool dspMeterEnabled()
    {
        char value[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.meter_dsp", value);
        return value[0] == '1';
    }

    static bool dspMeterCheck()
    {
        char value[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.meter_dsp_check", value);
        return value[0] == '1';
    }

    // What a DSP meter reading may read from the current frame.
    struct DspMeterInputs {
        JNIEnv* environment;
        jobject packedRawBytes;
        jobject hardwareBuffer;
        RawUploadPool::Lease* rawUpload;
        jobject ispPlanes;
        jobject ispHardwareBuffer;
        // The camera plane's own layout, before hot pixel and remosaic outputs replace it.
        const RawParameters* camera;
        bool dspCellsReady;
        bool hotPixels;
    };

    // Keeps the frame a DSP meter reading copies from readable until the copy is done.
    struct DspMeterHold {
        bool waiting = false;
        RawUploadPool::Lease* upload = nullptr;
        AHardwareBuffer* lockedIsp = nullptr;

        void release()
        {
            if (waiting) DspMeter::shared().waitGather();
            if (upload) upload->endRead();
            if (lockedIsp) AHardwareBuffer_unlock(lockedIsp, nullptr);
            waiting = false;
            upload = nullptr;
            lockedIsp = nullptr;
        }

        ~DspMeterHold() { release(); }
    };

    // The source crop in eighths of a sensor site. The GPU and DSP meters find the site under each sample from
    // these whole numbers, so both read the same site where a sample falls exactly between two.
    static std::array<int32_t, 4> meterSiteCrop(const Frame& frame)
    {
        RawParameters raw{};
        std::memcpy(&raw, frame.rawMapped, sizeof(raw));
        GeometryParameters geometry{};
        std::memcpy(&geometry, frame.geometryMapped, sizeof(geometry));
        std::array<int32_t, 4> crop{};
        for (int i = 0; i < 4; ++i)
            crop[i] = static_cast<int32_t>(
                std::lround(static_cast<double>(geometry.sourceCrop[i]) * raw.dimensions[i & 1] * 8.0));
        return crop;
    }

    // Sends the GPU meter's inputs to the DSP, from the same data the GPU meter reads: the DSP colour cells,
    // the camera RAW plane with the same hot pixel removal and remosaic, or the processed camera stream.
    bool startDspMeter(Frame& frame, const ExposureMeterExchange& meter, const DspMeterInputs& inputs,
                       DspMeterHold& hold)
    {
        constexpr int kLinearRec709 = static_cast<int>(spektrafilm::ColorSpace::LinearRec709);
        enum {
            kCellW = 4, kCellH = 5, kCellStride = 6, kSource = 30, kSrcW, kSrcH, kSrcStride, kSrcFormat, kHot, kBlock,
            kBlockCfa, kBlockPx, kBlockPy, kRemosaic, kIdentityLevels, kRemosaicW, kRemosaicH, kCellSites, kIspW,
            kIspH, kIspFlags, kIspModel, kIspPlanes, kMosaicOutput = kIspPlanes + 9, kSiteCrop,
            kLayoutSize = kSiteCrop + 4
        };
        const float* xyz = spektrafilm::inputMeterXyzMatrices();
        const uint32_t* transfers = spektrafilm::colorTransferKinds();
        if (!xyz || !transfers || transfers[kLinearRec709] != 0 || !frame.rawMapped || !frame.spektraMapped ||
            !frame.geometryMapped || processingWidth_ == 0 || processingHeight_ == 0 || DspMeter::shared().busy())
            return false;
        RawParameters raw{};
        std::memcpy(&raw, frame.rawMapped, sizeof(raw));
        GeometryParameters geometry{};
        std::memcpy(&geometry, frame.geometryMapped, sizeof(geometry));
        std::array<float, kRawColorParametersSize / sizeof(float)> color{};
        std::memcpy(color.data(), frame.spektraMapped, kRawColorParametersSize);
        const uint32_t width = processingWidth_, height = processingHeight_;
        const double scale = std::min(1.0, 256.0 / std::max(width, height));
        const int32_t samplesWidth = std::max(1, static_cast<int32_t>(std::lround(width * scale)));
        const int32_t samplesHeight = std::max(1, static_cast<int32_t>(std::lround(height * scale)));
        const bool tapped = std::isfinite(meter.x) && std::isfinite(meter.y) && meter.x >= 0.0f && meter.y >= 0.0f;
        std::vector<int32_t> layout{
            raw.dimensions[0], raw.dimensions[1], static_cast<int32_t>(width), static_cast<int32_t>(height),
            0, 0, 0, raw.layoutInfo[2], geometry.transform[0], geometry.transform[1] != 0 ? 1 : 0,
            geometry.rawBounds[0], geometry.rawBounds[1], geometry.rawBounds[2], geometry.rawBounds[3],
            static_cast<int32_t>(std::lround(color[34])), static_cast<int32_t>(std::lround(color[35])),
            color[23] > 0.0f ? 1 : 0, static_cast<int32_t>(color[24]), meter.method, tapped ? 1 : 0,
            tapped ? static_cast<int32_t>(std::clamp(meter.x, 0.0f, 1.0f) * (width - 1u)) : 0,
            tapped ? static_cast<int32_t>(std::clamp(meter.y, 0.0f, 1.0f) * (height - 1u)) : 0,
            samplesWidth, samplesHeight, videoOutput_ || frame.recordingDownsample ? 1 : 0,
            geometry.transform[2], geometry.transform[3], raw.dimensions[2], raw.dimensions[3], 0};
        layout.resize(kLayoutSize, 0);
        const auto siteCrop = meterSiteCrop(frame);
        std::copy(siteCrop.begin(), siteCrop.end(), layout.begin() + kSiteCrop);
        std::vector<float> values(36);
        for (int i = 0; i < 4; ++i) {
            values[i] = raw.blackLevel[i];
            values[4 + i] = raw.whiteLevel[i];
            values[21 + i] = geometry.sourceCrop[i];
            values[25 + i] = geometry.calibrationArray[i];
        }
        for (int i = 0; i < 3; ++i) {
            values[8 + i] = color[i];
            values[11 + i] = color[4 + i];
            values[14 + i] = color[8 + i];
            values[17 + i] = color[12 + i];
            values[29 + i] = xyz[kLinearRec709 * 9 + 3 + i];
        }
        values[20] = color[25];
        values[32] = color[29];
        values[33] = color[30];

        DspMeter::Source source;
        std::vector<float> lensValues;
        DspMeterHold held;
        const char* sourceName = "";
        if (frame.ispActive) {
            // The processed stream: the copied planes, or the camera's own YUV image read through the CPU.
            IspParameters isp{};
            std::memcpy(&isp, frame.ispMapped, sizeof(isp));
            const int32_t flags = isp.source[2];
            // The DSP meter reads 8-bit planes with the 8-bit tone curve only.
            if ((flags & (kIspSixteenBit | kIspHlg | kIspBt2020)) != 0) return false;
            int32_t model = 0;
            if ((flags & kIspDriverRgb) != 0) {
                if (isp_.key.model < VK_SAMPLER_YCBCR_MODEL_CONVERSION_YCBCR_709 ||
                    isp_.key.model > VK_SAMPLER_YCBCR_MODEL_CONVERSION_YCBCR_2020) return false;
                model = static_cast<int32_t>(isp_.key.model) |
                    (isp_.key.range == VK_SAMPLER_YCBCR_RANGE_ITU_NARROW ? 0x100 : 0);
            }
            int32_t planes[9]{};
            if (frame.ispImageInput) {
                AHardwareBuffer* buffer = inputs.ispHardwareBuffer ?
                    AHardwareBuffer_fromHardwareBuffer(inputs.environment, inputs.ispHardwareBuffer) : nullptr;
                AHardwareBuffer_Planes locked{};
                if (!buffer || AHardwareBuffer_lockPlanes(buffer, AHARDWAREBUFFER_USAGE_CPU_READ_OFTEN, -1, nullptr,
                        &locked) != 0) return false;
                held.lockedIsp = buffer;
                if (locked.planeCount != 3) return false;
                const auto* base = static_cast<const uint8_t*>(locked.planes[0].data);
                for (uint32_t i = 1; i < 3; ++i)
                    base = std::min(base, static_cast<const uint8_t*>(locked.planes[i].data));
                size_t end = 0;
                for (int i = 0; i < 3; ++i) {
                    const auto& plane = locked.planes[i];
                    const size_t planeWidth = i == 0 ? isp.source[0] : std::max(isp.source[0] / 2, 1);
                    const size_t planeHeight = i == 0 ? isp.source[1] : std::max(isp.source[1] / 2, 1);
                    const size_t offset = static_cast<size_t>(static_cast<const uint8_t*>(plane.data) - base);
                    if (!plane.data || plane.rowStride == 0 || plane.pixelStride == 0) return false;
                    end = std::max(end, offset + (planeHeight - 1) * plane.rowStride + (planeWidth - 1) * plane.pixelStride + 1);
                    planes[i * 3] = static_cast<int32_t>(offset);
                    planes[i * 3 + 1] = static_cast<int32_t>(plane.rowStride);
                    planes[i * 3 + 2] = static_cast<int32_t>(plane.pixelStride);
                }
                source.data = base;
                source.bytes = end;
                sourceName = "processed image";
            } else {
                if (!inputs.ispPlanes) return false;
                source.data = static_cast<const uint8_t*>(inputs.environment->GetDirectBufferAddress(inputs.ispPlanes));
                source.bytes = static_cast<size_t>(std::max<jlong>(0, inputs.environment->GetDirectBufferCapacity(inputs.ispPlanes)));
                for (int i = 0; i < 3; ++i)
                    for (int j = 0; j < 3; ++j) planes[i * 3 + j] = isp.planes[i][j];
                sourceName = "processed planes";
            }
            layout[kSource] = 2;
            layout[kIspW] = isp.source[0];
            layout[kIspH] = isp.source[1];
            layout[kIspFlags] = flags;
            layout[kIspModel] = model;
            for (int i = 0; i < 9; ++i) layout[kIspPlanes + i] = planes[i];
            values[34] = isp.exposure[0];
            lensValues.assign(isp.curve, isp.curve + 256 * 4);
        } else {
            if (!frame.lensShadingMapped || frame.lensShadingCapacity < 16) return false;
            const auto* lens = static_cast<const float*>(frame.lensShadingMapped);
            lensValues.assign(lens, lens + frame.lensShadingCapacity / sizeof(float));
            int cellsWidth = 0, cellsHeight = 0, cellsStride = 0;
            if (frame.bayerCells && frame.dspCells && inputs.dspCellsReady &&
                frame.dspCells->meterSource(source, cellsWidth, cellsHeight, cellsStride)) {
                // The finished DSP cells, which outlive the frame, so the frame is not held.
                layout[kCellW] = cellsWidth;
                layout[kCellH] = cellsHeight;
                layout[kCellStride] = cellsStride;
                layout[kSource] = 0;
                sourceName = "dsp cells";
            } else {
                // The camera RAW plane, with the GPU's hot pixel removal and remosaic redone on the DSP, or the
                // DSP's own finished remosaic of this frame.
                const RawParameters& camera = *inputs.camera;
                const bool mosaicOutput = frame.remosaicOnDsp && frame.dspRemosaic && frame.dspRemosaic->data();
                if (mosaicOutput) {
                    source.data = reinterpret_cast<const uint8_t*>(frame.dspRemosaic->data());
                    source.bytes = size_t(frame.remosaic.width) * size_t(frame.remosaic.height) * 2u;
                    source.buffer = frame.dspRemosaic->buffer();
                    source.dspWritten = true;
                    sourceName = "dsp remosaic";
                } else if (inputs.packedRawBytes) {
                    source.data = static_cast<const uint8_t*>(inputs.environment->GetDirectBufferAddress(inputs.packedRawBytes));
                    source.bytes = static_cast<size_t>(std::max<jlong>(0,
                        inputs.environment->GetDirectBufferCapacity(inputs.packedRawBytes)));
                    // The camera's hardware buffer holds this plane and is shared without copies.
                    if (inputs.hardwareBuffer)
                        source.buffer = AHardwareBuffer_fromHardwareBuffer(inputs.environment, inputs.hardwareBuffer);
                    sourceName = inputs.hardwareBuffer ? "raw camera" : "raw copy";
                } else if (inputs.rawUpload) {
                    source.data = static_cast<const uint8_t*>(inputs.rawUpload->beginRead());
                    if (!source.data) return false;
                    held.upload = inputs.rawUpload;
                    source.bytes = inputs.rawUpload->size();
                    sourceName = "raw upload";
                }
                const int32_t format = camera.layoutInfo[1];
                if (!source.data || format < 0 || format > 2) return false;
                layout[kSource] = 1;
                layout[kSrcW] = mosaicOutput ? static_cast<int32_t>(frame.remosaic.width) : camera.dimensions[0];
                layout[kSrcH] = mosaicOutput ? static_cast<int32_t>(frame.remosaic.height) : camera.dimensions[1];
                layout[kSrcStride] = mosaicOutput ? static_cast<int32_t>(frame.remosaic.width) * 2 : camera.layoutInfo[0];
                layout[kSrcFormat] = mosaicOutput ? 0 : format;
                layout[kMosaicOutput] = mosaicOutput ? 1 : 0;
                // The camera colour cells remove hot pixels themselves; a finished remosaic already has.
                layout[kHot] = !mosaicOutput && inputs.hotPixels && (frame.hotPixels.enabled || frame.bayerCells) ? 1 : 0;
                layout[kBlock] = camera.remosaic[0];
                layout[kBlockCfa] = camera.remosaic[1];
                layout[kBlockPx] = camera.remosaic[2];
                layout[kBlockPy] = camera.remosaic[3];
                const auto& remosaic = frame.remosaic;
                layout[kRemosaic] = !remosaic.enabled ? 0 : remosaic.reduced ? 3 : remosaic.previewSized ? 2 : 1;
                layout[kRemosaicW] = static_cast<int32_t>(remosaic.width);
                layout[kRemosaicH] = static_cast<int32_t>(remosaic.height);
                layout[kIdentityLevels] = remosaicKeepsCodes(camera) ? 1 : 0;
                // The GPU meter reads the camera colour cells, which keep one quad per cell, rather than every site.
                layout[kCellSites] = frame.bayerCells ? 1 : 0;
                if (frame.bayerCells) sourceName = "raw as camera cells";
            }
        }
        if (!DspMeter::shared().start(meter.requestId, std::move(source), std::move(layout), std::move(values),
                std::move(lensValues)))
            return false;
        // The DSP cells stay valid on their own; a camera frame is held until the reading has copied it.
        hold.release();
        hold.upload = held.upload;
        hold.lockedIsp = held.lockedIsp;
        hold.waiting = std::strcmp(sourceName, "dsp cells") != 0;
        held.upload = nullptr;
        held.lockedIsp = nullptr;
        dspMeterSourceName_ = sourceName;
        return true;
    }

    void createInstance()
    {
        uint32_t version = VK_API_VERSION_1_0;
        auto enumerateVersion = reinterpret_cast<PFN_vkEnumerateInstanceVersion>(
            vkGetInstanceProcAddr(VK_NULL_HANDLE, "vkEnumerateInstanceVersion"));
        if (enumerateVersion == nullptr ||
            enumerateVersion(&version) != VK_SUCCESS ||
            version < VK_API_VERSION_1_1) {
            throw std::runtime_error("Vulkan 1.1 loader is required");
        }

        uint32_t extensionCount = 0;
        require(vkEnumerateInstanceExtensionProperties(
                    nullptr, &extensionCount, nullptr),
                "vkEnumerateInstanceExtensionProperties");
        std::vector<VkExtensionProperties> extensions(extensionCount);
        require(vkEnumerateInstanceExtensionProperties(
                    nullptr, &extensionCount, extensions.data()),
                "vkEnumerateInstanceExtensionProperties");
        if (!containsExtension(extensions, VK_KHR_SURFACE_EXTENSION_NAME) ||
            !containsExtension(extensions, VK_KHR_ANDROID_SURFACE_EXTENSION_NAME)) {
            throw std::runtime_error("Android Vulkan surface extensions are unavailable");
        }

        VkApplicationInfo application{VK_STRUCTURE_TYPE_APPLICATION_INFO};
        application.pApplicationName = "Unspektrawesome";
        application.applicationVersion = 1;
        application.pEngineName = "Unspektrawesome";
        application.engineVersion = 1;
        application.apiVersion = VK_API_VERSION_1_1;
        std::vector<const char*> names{
            VK_KHR_SURFACE_EXTENSION_NAME,
            VK_KHR_ANDROID_SURFACE_EXTENSION_NAME};
        VkInstanceCreateInfo info{VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO};
        info.pApplicationInfo = &application;
        validation_.configure(info, names);
        info.enabledExtensionCount = static_cast<uint32_t>(names.size());
        info.ppEnabledExtensionNames = names.data();
        require(vkCreateInstance(&info, nullptr, &instance_), "vkCreateInstance");
        validation_.attach(instance_);
    }

    void selectDeviceAndQueue()
    {
        uint32_t deviceCount = 0;
        require(vkEnumeratePhysicalDevices(instance_, &deviceCount, nullptr),
                "vkEnumeratePhysicalDevices");
        std::vector<VkPhysicalDevice> devices(deviceCount);
        require(vkEnumeratePhysicalDevices(
                    instance_, &deviceCount, devices.data()),
                "vkEnumeratePhysicalDevices");

        for (VkPhysicalDevice candidate : devices) {
            VkPhysicalDeviceProperties properties{};
            vkGetPhysicalDeviceProperties(candidate, &properties);
            if (properties.apiVersion < VK_API_VERSION_1_1)
                continue;

            uint32_t extensionCount = 0;
            if (vkEnumerateDeviceExtensionProperties(
                    candidate, nullptr, &extensionCount, nullptr) != VK_SUCCESS)
                continue;
            std::vector<VkExtensionProperties> extensions(extensionCount);
            if (vkEnumerateDeviceExtensionProperties(
                    candidate, nullptr, &extensionCount,
                    extensions.data()) != VK_SUCCESS)
                continue;
            if (!containsExtension(extensions, VK_KHR_SWAPCHAIN_EXTENSION_NAME) ||
                !containsExtension(
                    extensions,
                    VK_ANDROID_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER_EXTENSION_NAME) ||
                !containsExtension(
                    extensions, VK_EXT_QUEUE_FAMILY_FOREIGN_EXTENSION_NAME) ||
                !containsExtension(
                    extensions, VK_KHR_SHADER_FLOAT16_INT8_EXTENSION_NAME))
                continue;

            VkPhysicalDeviceShaderFloat16Int8Features float16Features{
                VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SHADER_FLOAT16_INT8_FEATURES};
            VkPhysicalDeviceFeatures2 features{
                VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2};
            features.pNext = &float16Features;
            vkGetPhysicalDeviceFeatures2(candidate, &features);
            if (float16Features.shaderFloat16 != VK_TRUE)
                continue;

            uint32_t familyCount = 0;
            vkGetPhysicalDeviceQueueFamilyProperties(
                candidate, &familyCount, nullptr);
            std::vector<VkQueueFamilyProperties> families(familyCount);
            vkGetPhysicalDeviceQueueFamilyProperties(
                candidate, &familyCount, families.data());
            for (uint32_t index = 0; index < familyCount; ++index) {
                VkBool32 presentSupported = surface_ == VK_NULL_HANDLE ? VK_TRUE : VK_FALSE;
                if (surface_ != VK_NULL_HANDLE && vkGetPhysicalDeviceSurfaceSupportKHR(
                        candidate, index, surface_, &presentSupported) != VK_SUCCESS)
                    continue;
                VkQueueFlags required =
                    VK_QUEUE_GRAPHICS_BIT | VK_QUEUE_COMPUTE_BIT;
                if ((families[index].queueFlags & required) == required &&
                    presentSupported == VK_TRUE) {
                    physicalDevice_ = candidate;
                    physicalProperties_ = properties;
                    char soc[PROP_VALUE_MAX]{}, platform[PROP_VALUE_MAX]{}, hardware[PROP_VALUE_MAX]{};
                    __system_property_get("ro.soc.model", soc);
                    __system_property_get("ro.board.platform", platform);
                    __system_property_get("ro.hardware", hardware);
                    lightweightPreview_ = raw_preview::useLightweightPreview(
                        properties.vendorID, properties.deviceName, soc, platform, hardware);
                    if (!raw_preview::supportsOptimizedPreview(properties.vendorID,
                            properties.deviceID, properties.deviceName))
                        recordNativeDiagnostic(ANDROID_LOG_INFO, "VulkanRenderer",
                            "Using scalar RAW preview for driver compatibility; quality=%s",
                            lightweightPreview_ ? "lightweight" : "filtered");
                    recordNativeDiagnostic(ANDROID_LOG_INFO, "VulkanRenderer",
                        "GPU=%s vendor=%u device=%u driver=%u api=%u queue=%u maxImage2D=%u vertexStores=%u fragmentStores=%u",
                        properties.deviceName, properties.vendorID, properties.deviceID,
                        properties.driverVersion, properties.apiVersion, index, properties.limits.maxImageDimension2D,
                        features.features.vertexPipelineStoresAndAtomics, features.features.fragmentStoresAndAtomics);
                    vkGetPhysicalDeviceMemoryProperties(candidate, &memoryProperties_);
                    queueFamily_ = index;
                    displayTimingSupported_ = containsExtension(
                        extensions, VK_GOOGLE_DISPLAY_TIMING_EXTENSION_NAME);
#if !defined(NDEBUG)
                    pipelineCreationStats_.feedbackEnabled = containsExtension(
                        extensions, VK_EXT_PIPELINE_CREATION_FEEDBACK_EXTENSION_NAME);
#endif
                    return;
                }
            }
        }
        throw std::runtime_error(
            "No Vulkan 1.1 device supports compute, shaderFloat16 AMAZE, presentation, swapchain, Android HardwareBuffer import, and foreign queue ownership");
    }

    void createDeviceResources()
    {
        VkFormatProperties lensFormat{};
        vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_R16G16B16A16_SFLOAT, &lensFormat);
        const VkFormatFeatureFlags lensFeatures = VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT |
            VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT | VK_FORMAT_FEATURE_TRANSFER_DST_BIT;
        lensTextureSupported_ = (lensFormat.optimalTilingFeatures & lensFeatures) == lensFeatures;
        VkPhysicalDeviceFeatures availableFeatures{};
        vkGetPhysicalDeviceFeatures(physicalDevice_, &availableFeatures);
        VkFormatProperties unpackFormat{};
        vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_R16_UNORM, &unpackFormat);
        const VkFormatFeatureFlags unpackFeatures = VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT;
        unpackSupported_ = availableFeatures.shaderStorageImageExtendedFormats &&
            (unpackFormat.optimalTilingFeatures & unpackFeatures) == unpackFeatures;
        VkFormatProperties compactFormat{};
        vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_A2B10G10R10_UNORM_PACK32, &compactFormat);
        const VkFormatFeatureFlags compactFeatures = VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT |
            VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT | VK_FORMAT_FEATURE_BLIT_SRC_BIT;
        compactProcessingSupported_ = availableFeatures.shaderStorageImageExtendedFormats &&
            (compactFormat.optimalTilingFeatures & compactFeatures) == compactFeatures;
        VkPhysicalDeviceFeatures enabledFeatures{};
        // Avoid print shader faults on affected Arm drivers.
        enabledFeatures.robustBufferAccess = physicalProperties_.vendorID == 0x13b5u &&
            availableFeatures.robustBufferAccess;
        enabledFeatures.shaderStorageImageExtendedFormats = availableFeatures.shaderStorageImageExtendedFormats;
        float priority = camera_gpu::exporting ? 0.0f : 1.0f;
        VkDeviceQueueCreateInfo queueInfo{
            VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO};
        queueInfo.queueFamilyIndex = queueFamily_;
        queueInfo.queueCount = 1;
        queueInfo.pQueuePriorities = &priority;
        std::vector<const char*> extensions{
            VK_KHR_SWAPCHAIN_EXTENSION_NAME,
            VK_ANDROID_EXTERNAL_MEMORY_ANDROID_HARDWARE_BUFFER_EXTENSION_NAME,
            VK_EXT_QUEUE_FAMILY_FOREIGN_EXTENSION_NAME,
            VK_KHR_SHADER_FLOAT16_INT8_EXTENSION_NAME};
        if (displayTimingSupported_)
            extensions.push_back(VK_GOOGLE_DISPLAY_TIMING_EXTENSION_NAME);
        if (pipelineCreationStats_.feedbackEnabled)
            extensions.push_back(VK_EXT_PIPELINE_CREATION_FEEDBACK_EXTENSION_NAME);
        VkPhysicalDeviceSamplerYcbcrConversionFeatures ycbcrAvailable{
            VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SAMPLER_YCBCR_CONVERSION_FEATURES};
        VkPhysicalDeviceFeatures2 features2{VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2};
        features2.pNext = &ycbcrAvailable;
        vkGetPhysicalDeviceFeatures2(physicalDevice_, &features2);
        ispImageSupported_ = ycbcrAvailable.samplerYcbcrConversion == VK_TRUE;
        VkPhysicalDeviceSamplerYcbcrConversionFeatures ycbcrFeatures{
            VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SAMPLER_YCBCR_CONVERSION_FEATURES};
        ycbcrFeatures.samplerYcbcrConversion = VK_TRUE;
        VkPhysicalDeviceShaderFloat16Int8Features float16Features{
            VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_SHADER_FLOAT16_INT8_FEATURES};
        float16Features.shaderFloat16 = VK_TRUE;
        if (ispImageSupported_) float16Features.pNext = &ycbcrFeatures;
        VkDeviceCreateInfo info{VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO};
        info.pNext = &float16Features;
        info.pEnabledFeatures = &enabledFeatures;
        info.queueCreateInfoCount = 1;
        info.pQueueCreateInfos = &queueInfo;
        info.enabledExtensionCount = static_cast<uint32_t>(extensions.size());
        info.ppEnabledExtensionNames = extensions.data();
        require(vkCreateDevice(physicalDevice_, &info, nullptr, &device_),
                "vkCreateDevice");
        rawUploads_->attach(physicalDevice_, device_);
        recordNativeDiagnostic(ANDROID_LOG_INFO, "VulkanRenderer",
            "Device created: vendor=%u robustBufferAccess=%u", physicalProperties_.vendorID,
            enabledFeatures.robustBufferAccess);
        vkGetDeviceQueue(device_, queueFamily_, 0, &queue_);
        getRefreshCycleDuration_ = displayTimingSupported_
            ? reinterpret_cast<PFN_vkGetRefreshCycleDurationGOOGLE>(
                vkGetDeviceProcAddr(device_, "vkGetRefreshCycleDurationGOOGLE")) : nullptr;
        getPastPresentationTiming_ = displayTimingSupported_
            ? reinterpret_cast<PFN_vkGetPastPresentationTimingGOOGLE>(
                vkGetDeviceProcAddr(device_, "vkGetPastPresentationTimingGOOGLE")) : nullptr;
        pipelineCache_.initialize(device_, physicalDevice_, cachePath_);
        getAhbProperties_ =
            reinterpret_cast<PFN_vkGetAndroidHardwareBufferPropertiesANDROID>(
                vkGetDeviceProcAddr(
                    device_, "vkGetAndroidHardwareBufferPropertiesANDROID"));
        if (getAhbProperties_ == nullptr)
            throw std::runtime_error(
                "Android HardwareBuffer import function is unavailable");

        VkCommandPoolCreateInfo poolInfo{
            VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO};
        poolInfo.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;
        poolInfo.queueFamilyIndex = queueFamily_;
        require(vkCreateCommandPool(device_, &poolInfo, nullptr, &commandPool_),
                "vkCreateCommandPool");
        createDescriptorResources();
        createComputePipeline();
        createFrames();
        ensurePreviewTexture(previewFallbackTexture_, 1, 1, VK_FORMAT_R8G8B8A8_UNORM,
            VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT, 4);
        std::memset(previewFallbackTexture_.mapped, 255, 4);
        previewFallbackTexture_.uploadPending = true;
        spektrafilm::ExternalVulkanContext spektraContext{};
        spektraContext.instance = instance_;
        spektraContext.physicalDevice = physicalDevice_;
        spektraContext.device = device_;
        spektraContext.computeQueue = queue_;
        spektraContext.computeQueueFamily = queueFamily_;
        spektraContext.queueMutex = &queueMutex_;
        spektraContext.pipelineCache = pipelineCache_.handle;
        spektraContext.pipelineCacheRevision = &pipelineCache_.revision;
        spektraContext.pipelineCreationStats = &pipelineCreationStats_;
        spektraRenderer_ =
            std::make_unique<spektrafilm::VulkanRenderer>(spektraContext);
        if (!spektraRenderer_->isAvailable()) {
            throw std::runtime_error(
                "Spektra shared Vulkan renderer is unavailable: " +
                spektraRenderer_->lastError());
        }
    }

    uint32_t memoryType(uint32_t bits, VkMemoryPropertyFlags flags) const
    {
        const auto& properties = memoryProperties_;
        for (uint32_t index = 0; index < properties.memoryTypeCount; ++index) {
            if ((bits & (1u << index)) != 0 &&
                (properties.memoryTypes[index].propertyFlags & flags) == flags)
                return index;
        }
        throw std::runtime_error("No compatible Vulkan memory type");
    }

    VkMemoryPropertyFlags makeBuffer(
        VkDeviceSize size,
        VkBufferUsageFlags usage,
        VkMemoryPropertyFlags memoryFlags,
        VkBuffer& buffer,
        VkDeviceMemory& memory,
        void** mapped)
    {
        VkBufferCreateInfo bufferInfo{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
        bufferInfo.size = size;
        bufferInfo.usage = usage;
        bufferInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
        require(vkCreateBuffer(device_, &bufferInfo, nullptr, &buffer),
                "vkCreateBuffer");
        VkMemoryRequirements requirements{};
        vkGetBufferMemoryRequirements(device_, buffer, &requirements);
        VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        allocation.allocationSize = requirements.size;
        allocation.memoryTypeIndex = memoryType(
            requirements.memoryTypeBits, memoryFlags);
        require(vkAllocateMemory(device_, &allocation, nullptr, &memory),
                "vkAllocateMemory");
        require(vkBindBufferMemory(device_, buffer, memory, 0),
                "vkBindBufferMemory");
        if (mapped != nullptr) {
            require(vkMapMemory(device_, memory, 0, size, 0, mapped),
                    "vkMapMemory");
        }
        return memoryProperties_.memoryTypes[allocation.memoryTypeIndex].propertyFlags;
    }

    void destroyPreviewTexture(PreviewTexture& texture)
    {
        if (texture.mapped) vkUnmapMemory(device_, texture.stagingMemory);
        if (texture.staging) vkDestroyBuffer(device_, texture.staging, nullptr);
        if (texture.stagingMemory) vkFreeMemory(device_, texture.stagingMemory, nullptr);
        if (texture.view) vkDestroyImageView(device_, texture.view, nullptr);
        if (texture.image) vkDestroyImage(device_, texture.image, nullptr);
        if (texture.memory) vkFreeMemory(device_, texture.memory, nullptr);
        texture = {};
    }

    bool ensurePreviewTexture(PreviewTexture& texture, uint32_t width, uint32_t height,
                              VkFormat format, VkImageUsageFlags usage, uint32_t stagingPixelBytes = 0)
    {
        if (texture.image && texture.width == width && texture.height == height &&
            texture.format == format && texture.usage == usage && texture.stagingPixelBytes == stagingPixelBytes) return false;
        destroyPreviewTexture(texture);
        VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
        imageInfo.imageType = VK_IMAGE_TYPE_2D;
        imageInfo.format = format;
        imageInfo.extent = {width, height, 1};
        imageInfo.mipLevels = 1;
        imageInfo.arrayLayers = 1;
        imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
        imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
        imageInfo.usage = usage;
        require(vkCreateImage(device_, &imageInfo, nullptr, &texture.image), "vkCreateImage for preview texture");
        VkMemoryRequirements requirements{};
        vkGetImageMemoryRequirements(device_, texture.image, &requirements);
        VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        allocation.allocationSize = requirements.size;
        allocation.memoryTypeIndex = memoryType(requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        require(vkAllocateMemory(device_, &allocation, nullptr, &texture.memory), "vkAllocateMemory for preview texture");
        require(vkBindImageMemory(device_, texture.image, texture.memory, 0), "vkBindImageMemory for preview texture");
        texture.view = createImageView(texture.image, format);
        if (stagingPixelBytes) {
            makeBuffer(static_cast<VkDeviceSize>(width) * height * stagingPixelBytes,
                VK_BUFFER_USAGE_TRANSFER_SRC_BIT, VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                texture.staging, texture.stagingMemory, &texture.mapped);
        }
        texture.width = width;
        texture.height = height;
        texture.format = format;
        texture.usage = usage;
        texture.stagingPixelBytes = stagingPixelBytes;
        return true;
    }

    void prepareLensTexture(Frame& frame, uint32_t width, uint32_t height)
    {
        auto& texture = frame.lensTexture;
        if (ensurePreviewTexture(texture, width, height, VK_FORMAT_R16G16B16A16_SFLOAT,
                VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT, 8)) {
            frame.computeDescriptorsDirty = true;
            frame.lensTextureSourceDirty = true;
        }
        if (!frame.lensTextureSourceDirty) return;
        const auto* source = static_cast<const float*>(frame.lensShadingMapped);
        auto* target = static_cast<__fp16*>(texture.mapped);
        for (size_t index = 0; index < static_cast<size_t>(width) * height * 4; ++index) {
            const float gain = source[index];
            if (!std::isfinite(gain) || gain < 0.0f || gain > 65504.0f)
                throw std::runtime_error("Lens shading gains exceed the half-float texture range");
            const __fp16 packed = static_cast<__fp16>(gain);
            if (!texture.initialized || target[index] != packed) {
                target[index] = packed;
                texture.uploadPending = true;
            }
        }
        frame.lensTextureSourceDirty = false;
    }

    void updateLensShadingBuffer(Frame& frame, const void* data, VkDeviceSize size)
    {
        ensureLensShadingBuffer(frame, size);
        const std::array<float, 4> identity{1.0f, 1.0f, 1.0f, 1.0f};
        const void* source = data ? data : identity.data();
        bool changed = !frame.lensShadingInitialized ||
            std::memcmp(frame.lensShadingMapped, source, static_cast<size_t>(size)) != 0;
#if !defined(NDEBUG)
        char setupProperty[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.reuse_setup", setupProperty);
        changed |= setupProperty[0] == '0';
#endif
        if (changed) {
            std::memcpy(frame.lensShadingMapped, source, static_cast<size_t>(size));
            frame.lensShadingInitialized = true;
            frame.lensTextureSourceDirty = true;
        }
    }

    void recordPreviewTextureUpload(VkCommandBuffer command, PreviewTexture& texture)
    {
        if (!texture.uploadPending) return;
        VkImageMemoryBarrier barrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        barrier.srcAccessMask = texture.initialized ? VK_ACCESS_SHADER_READ_BIT : 0;
        barrier.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        barrier.oldLayout = texture.initialized ? VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL : VK_IMAGE_LAYOUT_UNDEFINED;
        barrier.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.image = texture.image;
        barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vkCmdPipelineBarrier(command, texture.initialized
            ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
            VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr, 1, &barrier);
        VkBufferImageCopy copy{};
        copy.imageSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
        copy.imageExtent = {texture.width, texture.height, 1};
        vkCmdCopyBufferToImage(command, texture.staging, texture.image, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &copy);
        barrier.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        barrier.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        barrier.newLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TRANSFER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            0, 0, nullptr, 0, nullptr, 1, &barrier);
    }

    void ensureLensShadingBuffer(Frame& frame, VkDeviceSize size)
    {
        if (frame.lensShadingBuffer != VK_NULL_HANDLE &&
            frame.lensShadingCapacity == size)
            return;
        frame.computeDescriptorsDirty = true;
        if (frame.lensShadingMapped != nullptr)
            vkUnmapMemory(device_, frame.lensShadingMemory);
        if (frame.lensShadingBuffer != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, frame.lensShadingBuffer, nullptr);
        if (frame.lensShadingMemory != VK_NULL_HANDLE)
            vkFreeMemory(device_, frame.lensShadingMemory, nullptr);
        frame.lensShadingBuffer = VK_NULL_HANDLE;
        frame.lensShadingMemory = VK_NULL_HANDLE;
        frame.lensShadingMapped = nullptr;
        frame.lensShadingCapacity = 0;
        frame.lensShadingInitialized = false;
        frame.lensTextureSourceDirty = true;
        makeBuffer(size, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                   VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                       VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                   frame.lensShadingBuffer, frame.lensShadingMemory,
                   &frame.lensShadingMapped);
        frame.lensShadingCapacity = size;
    }

    void ensurePackedRawBuffer(Frame& frame, VkDeviceSize size)
    {
        if (frame.packedRawBuffer != VK_NULL_HANDLE &&
            frame.packedRawCapacity >= size)
            return;
        frame.computeDescriptorsDirty = true;
        if (frame.packedRawMapped != nullptr)
            vkUnmapMemory(device_, frame.packedRawMemory);
        if (frame.packedRawBuffer != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, frame.packedRawBuffer, nullptr);
        if (frame.packedRawMemory != VK_NULL_HANDLE)
            vkFreeMemory(device_, frame.packedRawMemory, nullptr);
        frame.packedRawBuffer = VK_NULL_HANDLE;
        frame.packedRawMemory = VK_NULL_HANDLE;
        frame.packedRawMapped = nullptr;
        frame.packedRawCapacity = 0;
        frame.packedRawCoherent = (makeBuffer(
            size, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT,
            frame.packedRawBuffer, frame.packedRawMemory,
            &frame.packedRawMapped) & VK_MEMORY_PROPERTY_HOST_COHERENT_BIT) != 0;
        frame.packedRawCapacity = size;
    }

    void destroyPackedRawBuffer(Frame& frame)
    {
        if (frame.packedRawMapped != nullptr)
            vkUnmapMemory(device_, frame.packedRawMemory);
        if (frame.packedRawBuffer != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, frame.packedRawBuffer, nullptr);
        if (frame.packedRawMemory != VK_NULL_HANDLE)
            vkFreeMemory(device_, frame.packedRawMemory, nullptr);
        frame.packedRawBuffer = VK_NULL_HANDLE;
        frame.packedRawMemory = VK_NULL_HANDLE;
        frame.packedRawMapped = nullptr;
        frame.packedRawCapacity = 0;
    }

    void createDescriptorResources()
    {
        std::array<VkDescriptorSetLayoutBinding, 14> computeBindings{};
        computeBindings[0] = {0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[1] = {1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[2] = {2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[3] = {3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[4] = {4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[5] = {5, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[6] = {6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[7] = {7, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[8] = {8, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
                              VK_SHADER_STAGE_COMPUTE_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, nullptr};
        computeBindings[9] = {9, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[10] = {10, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
                               VK_SHADER_STAGE_COMPUTE_BIT | VK_SHADER_STAGE_FRAGMENT_BIT, nullptr};
        computeBindings[11] = {11, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[12] = {12, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        computeBindings[13] = {13, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        for (uint32_t binding : {0u, 1u, 3u, 4u, 6u})
            computeBindings[binding].stageFlags |= VK_SHADER_STAGE_FRAGMENT_BIT;
        VkDescriptorSetLayoutCreateInfo computeInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
        computeInfo.bindingCount = static_cast<uint32_t>(computeBindings.size());
        computeInfo.pBindings = computeBindings.data();
        require(vkCreateDescriptorSetLayout(
                    device_, &computeInfo, nullptr, &computeDescriptorLayout_),
                "vkCreateDescriptorSetLayout");

        std::array<VkDescriptorSetLayoutBinding, 3> presentBindings{{
            {0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_FRAGMENT_BIT, nullptr},
            {1, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_FRAGMENT_BIT, nullptr},
            {2, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_FRAGMENT_BIT, nullptr}}};
        VkDescriptorSetLayoutCreateInfo presentInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
        presentInfo.bindingCount = static_cast<uint32_t>(presentBindings.size());
        presentInfo.pBindings = presentBindings.data();
        require(vkCreateDescriptorSetLayout(
                    device_, &presentInfo, nullptr, &presentDescriptorLayout_),
                "vkCreateDescriptorSetLayout");

        std::array<VkDescriptorPoolSize, 4> sizes{{
            {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, (kFramesInFlight + 1) * 4 + kFramesInFlight * 2},
            {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, (kFramesInFlight + 1) * 3},
            {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, (kFramesInFlight + 1) * 2},
            {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
             (kFramesInFlight + 1) * 5 + kFramesInFlight * 4}}};
        VkDescriptorPoolCreateInfo poolInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
        poolInfo.maxSets = kFramesInFlight * 3 + 1;
        poolInfo.poolSizeCount = static_cast<uint32_t>(sizes.size());
        poolInfo.pPoolSizes = sizes.data();
        require(vkCreateDescriptorPool(
                    device_, &poolInfo, nullptr, &descriptorPool_),
                "vkCreateDescriptorPool");

        VkSamplerCreateInfo samplerInfo{VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO};
        samplerInfo.magFilter = VK_FILTER_LINEAR;
        samplerInfo.minFilter = VK_FILTER_LINEAR;
        samplerInfo.mipmapMode = VK_SAMPLER_MIPMAP_MODE_NEAREST;
        samplerInfo.addressModeU = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        samplerInfo.addressModeV = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        samplerInfo.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        samplerInfo.maxLod = 0.0f;
        require(vkCreateSampler(device_, &samplerInfo, nullptr, &sampler_),
                "vkCreateSampler");

        samplerInfo.magFilter = VK_FILTER_NEAREST;
        samplerInfo.minFilter = VK_FILTER_NEAREST;
        require(vkCreateSampler(
                    device_, &samplerInfo, nullptr, &rawIntegerSampler_),
                "vkCreateSampler for integer RAW image");

        std::array<VkDescriptorSetLayoutBinding, 16> amazeBindings{{
            {0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {5, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {6, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {7, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {8, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {9, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {10, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {11, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {12, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {13, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {14, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {15, VK_DESCRIPTOR_TYPE_UNIFORM_TEXEL_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
        }};
        VkDescriptorSetLayoutCreateInfo amazeLayoutInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
        amazeLayoutInfo.bindingCount =
            static_cast<uint32_t>(amazeBindings.size());
        amazeLayoutInfo.pBindings = amazeBindings.data();
        require(vkCreateDescriptorSetLayout(
                    device_, &amazeLayoutInfo, nullptr,
                    &amazeDescriptorLayout_),
                "vkCreateDescriptorSetLayout for staged AMAZE");

        std::array<VkDescriptorPoolSize, 5> amazePoolSizes{{
            {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, AmazeStageCount * 4},
            {VK_DESCRIPTOR_TYPE_UNIFORM_TEXEL_BUFFER, AmazeStageCount},
            {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, AmazeStageCount * 3},
            {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, AmazeStageCount * 2},
            {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER,
             AmazeStageCount * 6},
        }};
        VkDescriptorPoolCreateInfo amazePoolInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
        amazePoolInfo.maxSets = AmazeStageCount;
        amazePoolInfo.poolSizeCount =
            static_cast<uint32_t>(amazePoolSizes.size());
        amazePoolInfo.pPoolSizes = amazePoolSizes.data();
        require(vkCreateDescriptorPool(
                    device_, &amazePoolInfo, nullptr, &amazeDescriptorPool_),
                "vkCreateDescriptorPool for staged AMAZE");

        std::array<VkDescriptorSetLayout, AmazeStageCount> amazeLayouts{};
        amazeLayouts.fill(amazeDescriptorLayout_);
        VkDescriptorSetAllocateInfo amazeAllocateInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
        amazeAllocateInfo.descriptorPool = amazeDescriptorPool_;
        amazeAllocateInfo.descriptorSetCount = AmazeStageCount;
        amazeAllocateInfo.pSetLayouts = amazeLayouts.data();
        require(vkAllocateDescriptorSets(
                    device_, &amazeAllocateInfo, amazeDescriptorSets_.data()),
                "vkAllocateDescriptorSets for staged AMAZE");

        VkPipelineLayoutCreateInfo amazePipelineLayoutInfo{
            VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
        amazePipelineLayoutInfo.setLayoutCount = 1;
        amazePipelineLayoutInfo.pSetLayouts = &amazeDescriptorLayout_;
        VkPushConstantRange amazePush{VK_SHADER_STAGE_COMPUTE_BIT, 0, 4 * sizeof(int32_t)};
        amazePipelineLayoutInfo.pushConstantRangeCount = 1;
        amazePipelineLayoutInfo.pPushConstantRanges = &amazePush;
        require(vkCreatePipelineLayout(
                    device_, &amazePipelineLayoutInfo, nullptr,
                    &amazePipelineLayout_),
                "vkCreatePipelineLayout for staged AMAZE");
    }

    void createComputePipeline()
    {
        VkPipelineLayoutCreateInfo layoutInfo{
            VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
        layoutInfo.setLayoutCount = 1;
        layoutInfo.pSetLayouts = &computeDescriptorLayout_;
        VkPushConstantRange captureTransform{
            VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(int32_t) * 10};
        layoutInfo.pushConstantRangeCount = 1;
        layoutInfo.pPushConstantRanges = &captureTransform;
        require(vkCreatePipelineLayout(
                    device_, &layoutInfo, nullptr, &computePipelineLayout_),
                "vkCreatePipelineLayout");
        createRawRenderPass();
    }

    void createRawRenderPass()
    {
        VkImageFormatProperties properties{};
        if (vkGetPhysicalDeviceImageFormatProperties(physicalDevice_, VK_FORMAT_R16G16B16A16_SFLOAT,
                VK_IMAGE_TYPE_2D, VK_IMAGE_TILING_OPTIMAL,
                VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT,
                0, &properties) != VK_SUCCESS) return;
        VkAttachmentDescription attachment{};
        attachment.format = VK_FORMAT_R16G16B16A16_SFLOAT;
        attachment.samples = VK_SAMPLE_COUNT_1_BIT;
        attachment.loadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE;
        attachment.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
        attachment.initialLayout = VK_IMAGE_LAYOUT_GENERAL;
        attachment.finalLayout = VK_IMAGE_LAYOUT_GENERAL;
        VkAttachmentReference reference{0, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
        VkSubpassDescription subpass{};
        subpass.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
        subpass.colorAttachmentCount = 1;
        subpass.pColorAttachments = &reference;
        std::array<VkSubpassDependency, 2> dependencies{};
        dependencies[0].srcSubpass = VK_SUBPASS_EXTERNAL;
        dependencies[0].dstSubpass = 0;
        dependencies[0].srcStageMask = VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
        dependencies[0].dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        dependencies[0].srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        dependencies[0].dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        dependencies[1].srcSubpass = 0;
        dependencies[1].dstSubpass = VK_SUBPASS_EXTERNAL;
        dependencies[1].srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        dependencies[1].dstStageMask = VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
        dependencies[1].srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        dependencies[1].dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        VkRenderPassCreateInfo info{VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};
        info.attachmentCount = 1;
        info.pAttachments = &attachment;
        info.subpassCount = 1;
        info.pSubpasses = &subpass;
        info.dependencyCount = static_cast<uint32_t>(dependencies.size());
        info.pDependencies = dependencies.data();
        if (vkCreateRenderPass(device_, &info, nullptr, &rawRenderPass_) != VK_SUCCESS)
            rawRenderPass_ = VK_NULL_HANDLE;
    }

    VkPipeline createComputeProgram(
        const uint32_t* code, size_t wordCount,
        const VkSpecializationInfo* specialization,
        VkPipelineLayout layout = VK_NULL_HANDLE)
    {
        VkShaderModule shader = makeShader(device_, code, wordCount);
        VkPipelineShaderStageCreateInfo stage{
            VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};
        stage.stage = VK_SHADER_STAGE_COMPUTE_BIT;
        stage.module = shader;
        stage.pName = "main";
        stage.pSpecializationInfo = specialization;
        VkComputePipelineCreateInfo pipelineInfo{
            VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO};
        pipelineInfo.flags = VK_PIPELINE_CREATE_DISPATCH_BASE_BIT;
        pipelineInfo.stage = stage;
        pipelineInfo.layout = layout != VK_NULL_HANDLE ? layout : computePipelineLayout_;
        PipelineCreationFeedback feedback(&pipelineCreationStats_);
        pipelineInfo.pNext = feedback.info();
        VkPipeline pipeline = VK_NULL_HANDLE;
        VkResult result = vkCreateComputePipelines(
            device_, pipelineCache_.handle, 1, &pipelineInfo, nullptr, &pipeline);
        vkDestroyShaderModule(device_, shader, nullptr);
        require(result, "vkCreateComputePipelines");
        feedback.record();
        pipelineCache_.markDirty();
        return pipeline;
    }

    VkPipeline prepareMeterPipeline(size_t input)
    {
        auto& pipeline = meterPipelines_.at(input);
        if (pipeline) return pipeline;
        pipeline = input == 4
            ? createComputeProgram(kRecordingMeterSpirv.data(), kRecordingMeterSpirv.size(), nullptr)
            : input == 3
            ? createComputeProgram(kCellMeterSpirv.data(), kCellMeterSpirv.size(), nullptr)
            : input == 2
            ? createComputeProgram(kPreviewMeterRemosaicSpirv.data(), kPreviewMeterRemosaicSpirv.size(), nullptr)
            : input == 1
                ? createComputeProgram(kPreviewMeterImageSpirv.data(), kPreviewMeterImageSpirv.size(), nullptr)
                : createComputeProgram(kPreviewMeterSpirv.data(), kPreviewMeterSpirv.size(), nullptr);
        return pipeline;
    }

    static RawImportKind processedRawKind(const Frame& frame)
    {
        return frame.remosaic.enabled || frame.hotPixels.enabled ? RawImportKind::Buffer : frame.rawImportKind;
    }

    static VkBuffer processedRawBuffer(const Frame& frame)
    {
        return frame.remosaic.enabled ? frame.remosaic.target : frame.hotPixels.enabled ? frame.hotPixels.target : sourceRawBuffer(frame);
    }

    static VkBuffer sourceRawBuffer(const Frame& frame)
    {
        return frame.rawUpload ? frame.rawUpload->buffer() : frame.packedRawBuffer;
    }

    // Imports the DSP remosaic output as a storage buffer.
    void importDspRemosaic(Frame& frame, AHardwareBuffer* hardwareBuffer)
    {
        if (frame.dspRemosaicImported == hardwareBuffer && frame.dspRemosaicBuffer != VK_NULL_HANDLE) return;
        destroyDspRemosaicImport(frame);
        AHardwareBuffer_Desc description{};
        AHardwareBuffer_describe(hardwareBuffer, &description);
        VkExternalMemoryBufferCreateInfo external{VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_BUFFER_CREATE_INFO};
        external.handleTypes = VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID;
        VkBufferCreateInfo info{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
        info.pNext = &external;
        info.size = description.width;
        info.usage = VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
        info.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
        require(vkCreateBuffer(device_, &info, nullptr, &frame.dspRemosaicBuffer), "vkCreateBuffer for the DSP remosaic");
        VkAndroidHardwareBufferPropertiesANDROID properties{VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID};
        require(getAhbProperties_(device_, hardwareBuffer, &properties), "vkGetAndroidHardwareBufferPropertiesANDROID for the DSP remosaic");
        VkMemoryDedicatedAllocateInfo dedicated{VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO};
        dedicated.buffer = frame.dspRemosaicBuffer;
        VkImportAndroidHardwareBufferInfoANDROID importInfo{VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID};
        importInfo.pNext = &dedicated;
        importInfo.buffer = hardwareBuffer;
        VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        allocation.pNext = &importInfo;
        allocation.allocationSize = properties.allocationSize;
        allocation.memoryTypeIndex = memoryType(properties.memoryTypeBits, 0);
        require(vkAllocateMemory(device_, &allocation, nullptr, &frame.dspRemosaicMemory), "vkAllocateMemory for the DSP remosaic");
        require(vkBindBufferMemory(device_, frame.dspRemosaicBuffer, frame.dspRemosaicMemory, 0), "vkBindBufferMemory for the DSP remosaic");
        frame.dspRemosaicImported = hardwareBuffer;
        frame.computeDescriptorsDirty = true;
    }

    void destroyDspRemosaicImport(Frame& frame)
    {
        if (frame.dspRemosaicBuffer != VK_NULL_HANDLE) vkDestroyBuffer(device_, frame.dspRemosaicBuffer, nullptr);
        if (frame.dspRemosaicMemory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.dspRemosaicMemory, nullptr);
        frame.dspRemosaicBuffer = VK_NULL_HANDLE;
        frame.dspRemosaicMemory = VK_NULL_HANDLE;
        frame.dspRemosaicImported = nullptr;
    }

    void releaseDspRemosaic(Frame& frame)
    {
        if (frame.dspRemosaic) frame.dspRemosaic->wait();
        destroyDspRemosaicImport(frame);
        frame.dspRemosaic.reset();
    }

    // Whole-number levels shared by both greens: the remosaic then moves sensor codes between sites without
    // rescaling them.
    static bool remosaicKeepsCodes(const RawParameters& raw)
    {
        bool keeps = raw.blackLevel[1] == raw.blackLevel[2] && raw.whiteLevel[1] == raw.whiteLevel[2];
        for (size_t i = 0; i < 4; ++i) {
            keeps = keeps && raw.blackLevel[i] >= 0 && raw.whiteLevel[i] <= 65535 &&
                raw.whiteLevel[i] > raw.blackLevel[i] && raw.blackLevel[i] == std::floor(raw.blackLevel[i]) &&
                raw.whiteLevel[i] == std::floor(raw.whiteLevel[i]);
        }
        return keeps;
    }

    // Quad-Bayer remosaic on the DSP, when the DSP runs, the levels of this frame need no rescaling and this
    // camera layout has not been rejected.
    bool dspRemosaicAllowed(const RawParameters& camera) const
    {
#if !defined(NDEBUG)
        char override[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.remosaic_dsp", override);
        if (override[0] == '0') return false;
#endif
        const std::array<int32_t, 8> key{camera.dimensions[0], camera.dimensions[1], camera.layoutInfo[0], camera.layoutInfo[1],
            camera.layoutInfo[2], camera.remosaic[0], camera.remosaic[1], camera.remosaic[2] * 16 + camera.remosaic[3]};
        return camera.remosaic[0] > 1 && camera.remosaic[0] <= 4 && camera.layoutInfo[1] >= 0 && camera.layoutInfo[1] <= 2 &&
            remosaicKeepsCodes(camera) &&
            std::find(rejectedDspRemosaic_.begin(), rejectedDspRemosaic_.end(), key) == rejectedDspRemosaic_.end() &&
            std::chrono::steady_clock::now() >= dspPausedUntil_ && hexagon::available();
    }

    // Hot pixel removal alone on the DSP, for a saved photo the DSP does not remosaic, when the DSP runs and
    // this camera layout has not been rejected.
    bool dspHotPixelsAllowed(const RawParameters& camera) const
    {
#if !defined(NDEBUG)
        char override[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.hot_pixels_dsp", override);
        if (override[0] == '0') return false;
#endif
        const std::array<int32_t, 8> key{camera.dimensions[0], camera.dimensions[1], camera.layoutInfo[0], camera.layoutInfo[1],
            camera.layoutInfo[2], camera.remosaic[0], camera.remosaic[1], camera.remosaic[2] * 16 + camera.remosaic[3] + 256};
        bool levels = true;
        for (size_t i = 0; i < 4; ++i) {
            levels = levels && camera.blackLevel[i] >= 0 && camera.whiteLevel[i] <= 65535 &&
                camera.whiteLevel[i] > camera.blackLevel[i];
        }
        return camera.remosaic[0] >= 0 && camera.remosaic[0] <= 4 && camera.layoutInfo[1] >= 0 && camera.layoutInfo[1] <= 2 &&
            levels &&
            std::find(rejectedDspRemosaic_.begin(), rejectedDspRemosaic_.end(), key) == rejectedDspRemosaic_.end() &&
            std::chrono::steady_clock::now() >= dspPausedUntil_ && hexagon::available();
    }

    // Starts the DSP remosaic of the camera plane into the frame's remosaic output, with hot pixel removal first
    // when hot is set. A saved photo's remosaic is complete on return. With clean set the DSP removes the hot
    // pixels and leaves the frame's layout as it is. Returns false when the GPU must process this frame.
    bool startDspRemosaic(Frame& frame, const uint8_t* plane, size_t planeBytes, AHardwareBuffer* planeBuffer,
                          const RawParameters& camera, const GeometryParameters& geometry, const std::byte* color,
                          bool hot, bool photo = false, bool clean = false)
    {
        if (!frame.dspRemosaic || frame.dspRemosaicBuffer == VK_NULL_HANDLE ||
            (!clean && frame.remosaic.target != frame.dspRemosaicBuffer))
            return false;
        const auto& resources = frame.remosaic;
        DspRemosaic::Layout layout{};
        layout[DspRemosaic::kSrcW] = camera.dimensions[0];
        layout[DspRemosaic::kSrcH] = camera.dimensions[1];
        layout[DspRemosaic::kStride] = camera.layoutInfo[0];
        layout[DspRemosaic::kFormat] = camera.layoutInfo[1];
        layout[DspRemosaic::kCfa] = camera.layoutInfo[2];
        layout[DspRemosaic::kBlock] = clean ? std::max(camera.remosaic[0], 1) : camera.remosaic[0];
        layout[DspRemosaic::kBlockCfa] = camera.remosaic[1];
        layout[DspRemosaic::kPhaseX] = camera.remosaic[2];
        layout[DspRemosaic::kPhaseY] = camera.remosaic[3];
        layout[DspRemosaic::kIdentity] = remosaicKeepsCodes(camera) ? 1 : 0;
        layout[DspRemosaic::kMode] = clean ? DspRemosaic::kModeClean : resources.reduced ? DspRemosaic::kModeReduced :
            resources.previewSized ? DspRemosaic::kModePreview : DspRemosaic::kModeFull;
        layout[DspRemosaic::kOutW] = clean ? camera.dimensions[0] : static_cast<int32_t>(resources.width);
        layout[DspRemosaic::kOutH] = clean ? camera.dimensions[1] : static_cast<int32_t>(resources.height);
        for (int i = 0; i < 4; ++i) layout[DspRemosaic::kBoundX + i] = geometry.rawBounds[i];
        // The GPU program rounds the crop with round(), which rounds halves to even.
        for (int i = 0; i < 4; ++i)
            layout[DspRemosaic::kCropX + i] = static_cast<int32_t>(std::nearbyint(geometry.sourceCrop[i] * camera.dimensions[i & 1]));
        layout[DspRemosaic::kHot] = hot ? 1 : 0;
        layout[DspRemosaic::kBackground] = photo ? 1 : 0;
        DspRemosaic::Levels levels{};
        for (int i = 0; i < 4; ++i) {
            levels[i] = camera.blackLevel[i];
            levels[4 + i] = camera.whiteLevel[i];
        }
        std::memcpy(&levels[8], color + 116, sizeof(float));
        std::memcpy(&levels[9], color + 120, sizeof(float));
        try {
            frame.dspRemosaic->start(plane, planeBytes, planeBuffer, layout, levels);
            return true;
        } catch (const DspCellError& error) {
            rejectedDspRemosaic_.push_back({camera.dimensions[0], camera.dimensions[1], camera.layoutInfo[0], camera.layoutInfo[1],
                camera.layoutInfo[2], camera.remosaic[0], camera.remosaic[1],
                camera.remosaic[2] * 16 + camera.remosaic[3] + (clean ? 256 : 0)});
            recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "DSP %s rejected for this camera layout: %s",
                clean ? "hot pixel removal" : "remosaic", error.what());
        } catch (const std::exception& error) {
            noteDspFailure(error.what());
        }
        return false;
    }

    // Quad-Bayer remosaic of a saved photo on the DSP, with hot pixel removal first when hot is set. On success
    // raw describes the remosaiced frame. Returns false when the GPU must do both.
    bool remosaicPhotoOnDsp(JNIEnv* environment, Frame& frame, jobject packedRawBytesObject, RawParameters& raw,
                            const GeometryParameters& geometry, const std::byte* color, bool hot)
    {
        try {
            RawParameters remosaiced = raw;
            // The DSP removes hot pixels itself, so the GPU's hot pixel output is not allocated.
            prepareHotPixels(frame, remosaiced, false);
            prepareRemosaic(frame, remosaiced, nullptr, false, true);
            const auto* plane = static_cast<const uint8_t*>(environment->GetDirectBufferAddress(packedRawBytesObject));
            const auto planeBytes = static_cast<size_t>(std::max<jlong>(0, environment->GetDirectBufferCapacity(packedRawBytesObject)));
            if (plane && startDspRemosaic(frame, plane, planeBytes, nullptr, raw, geometry, color, hot, true)) {
                recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline", "renderer=%p stage=remosaic_dsp hot=%d ms=%.1f compute_ms=%.1f",
                    static_cast<void*>(this), hot, frame.dspRemosaic->dspMs(), frame.dspRemosaic->dspComputeMs());
                raw = remosaiced;
                return true;
            }
        } catch (const std::exception& error) {
            noteDspFailure(error.what());
        }
        destroyRawBufferResources(frame.remosaic);
        releaseDspRemosaic(frame);
        return false;
    }

    // Hot pixel removal of a saved photo on the DSP, for a frame the DSP does not remosaic. On success raw
    // describes the cleaned frame, which later steps read in place of the GPU's hot pixel output. Returns false
    // when the GPU must remove them.
    bool removeHotPixelsOnDsp(JNIEnv* environment, Frame& frame, jobject packedRawBytesObject, RawParameters& raw,
                              const GeometryParameters& geometry, const std::byte* color)
    {
        try {
            const auto* plane = static_cast<const uint8_t*>(environment->GetDirectBufferAddress(packedRawBytesObject));
            const auto planeBytes = static_cast<size_t>(std::max<jlong>(0, environment->GetDirectBufferCapacity(packedRawBytesObject)));
            if (!frame.dspRemosaic) frame.dspRemosaic = std::make_unique<DspRemosaic>();
            // Rows of 16-bit codes without padding, as the DSP remosaic writes them.
            const size_t bytes = ((static_cast<size_t>(raw.dimensions[0]) * static_cast<size_t>(raw.dimensions[1]) + 1u) / 2u) * 4u;
            importDspRemosaic(frame, frame.dspRemosaic->output(bytes));
            if (plane && startDspRemosaic(frame, plane, planeBytes, nullptr, raw, geometry, color, true, true, true)) {
                recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline", "renderer=%p stage=hot_pixels_dsp ms=%.1f compute_ms=%.1f",
                    static_cast<void*>(this), frame.dspRemosaic->dspMs(), frame.dspRemosaic->dspComputeMs());
                auto& resources = frame.hotPixels;
                resources.enabled = true;
                resources.target = frame.dspRemosaicBuffer;
                resources.width = static_cast<uint32_t>(raw.dimensions[0]);
                resources.height = static_cast<uint32_t>(raw.dimensions[1]);
                frame.computeDescriptorsDirty = true;
                raw.layoutInfo[0] = raw.dimensions[0] * 2;
                raw.layoutInfo[1] = 0;
                return true;
            }
        } catch (const std::exception& error) {
            noteDspFailure(error.what());
        }
        releaseDspRemosaic(frame);
        return false;
    }

    void destroyRawBufferResources(RawBufferResources& resources)
    {
        if (resources.pool) vkDestroyDescriptorPool(device_, resources.pool, nullptr);
        if (resources.mapped) vkUnmapMemory(device_, resources.uniformMemory);
        if (resources.uniform) vkDestroyBuffer(device_, resources.uniform, nullptr);
        if (resources.uniformMemory) vkFreeMemory(device_, resources.uniformMemory, nullptr);
        if (resources.output) vkDestroyBuffer(device_, resources.output, nullptr);
        if (resources.memory) vkFreeMemory(device_, resources.memory, nullptr);
        resources = {};
    }

    VkPipeline prepareRemosaicPipeline(int32_t factor, bool identityLevels, size_t input, int mode)
    {
        if (!remosaicDescriptorLayout_) {
            const std::array<VkDescriptorSetLayoutBinding, 5> bindings{{
                {0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {2, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {5, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            }};
            VkDescriptorSetLayoutCreateInfo layout{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            layout.bindingCount = static_cast<uint32_t>(bindings.size());
            layout.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &layout, nullptr, &remosaicDescriptorLayout_), "Remosaic descriptor layout");
            VkPipelineLayoutCreateInfo pipelineLayout{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            pipelineLayout.setLayoutCount = 1;
            pipelineLayout.pSetLayouts = &remosaicDescriptorLayout_;
            require(vkCreatePipelineLayout(device_, &pipelineLayout, nullptr, &remosaicPipelineLayout_), "Remosaic pipeline layout");
        }
        const bool image = input == 2;
        const bool alignedRaw16 = input == 1;
        const int inputVariant = image ? 2 : alignedRaw16 ? 1 : 0;
        const int variant = ((factor - 2) * 2 + (identityLevels ? 1 : 0)) * 3 + inputVariant;
        auto& pipeline = remosaicPipelines_.at(variant * 3 + mode);
        if (!pipeline) {
            const int32_t constants[] = {factor, identityLevels ? 1 : 0, alignedRaw16 ? 1 : 0, mode == 1 ? 1 : 0, mode == 2 ? 1 : 0};
            const VkSpecializationMapEntry entries[] = {{0, 0, 4}, {1, 4, 4}, {3, 8, 4}, {4, 12, 4}, {5, 16, 4}};
            const VkSpecializationInfo specialization{5, entries, sizeof(constants), constants};
            pipeline = image
                ? createComputeProgram(kRemosaicImageSpirv.data(), kRemosaicImageSpirv.size(), &specialization, remosaicPipelineLayout_)
                : createComputeProgram(kRemosaicBufferSpirv.data(), kRemosaicBufferSpirv.size(), &specialization, remosaicPipelineLayout_);
        }
        return pipeline;
    }

    // With dsp, the remosaic output is the DSP's hardware buffer; the GPU program still writes it when the DSP
    // cannot.
    void prepareRemosaic(Frame& frame, RawParameters& raw, const GeometryParameters* preview = nullptr, bool reduced = false,
                         bool dsp = false)
    {
        auto& resources = frame.remosaic;
        const bool enabled = raw.remosaic[0] > 1;
        frame.computeDescriptorsDirty |= resources.enabled != enabled;
        resources.enabled = enabled;
        resources.previewSized = enabled && preview != nullptr && !reduced;
        frame.computeDescriptorsDirty |= resources.reduced != (enabled && reduced);
        resources.reduced = enabled && reduced;
        if (!enabled) return;
        const bool previewSized = resources.previewSized;
        const bool image = !frame.hotPixels.enabled && frame.rawImportKind == RawImportKind::Image;
        const bool alignedRaw16 = !image && raw.layoutInfo[1] == 0 && (raw.layoutInfo[0] & 1) == 0;
        const bool identityLevels = remosaicKeepsCodes(raw);
        const auto pipeline = prepareRemosaicPipeline(raw.remosaic[0], identityLevels,
            image ? 2 : alignedRaw16 ? 1 : 0, reduced ? 2 : previewSized ? 1 : 0);
        const bool swapsAxes = previewSized && (preview->transform[0] & 1) != 0;
        const uint32_t width = previewSized ? raw.dimensions[swapsAxes ? 3 : 2] :
            reduced ? raw.dimensions[0] / raw.remosaic[0] : raw.dimensions[0];
        const uint32_t height = previewSized ? raw.dimensions[swapsAxes ? 2 : 3] :
            reduced ? raw.dimensions[1] / raw.remosaic[0] : raw.dimensions[1];
        const VkDeviceSize bytes = ((static_cast<VkDeviceSize>(width) * height + 1) / 2) * 4;
        VkBuffer target = VK_NULL_HANDLE;
        if (dsp) {
            if (!frame.dspRemosaic) frame.dspRemosaic = std::make_unique<DspRemosaic>();
            importDspRemosaic(frame, frame.dspRemosaic->output(static_cast<size_t>(bytes)));
            target = frame.dspRemosaicBuffer;
        } else {
            if (resources.capacity < bytes) {
                destroyRawBufferResources(resources);
                resources.enabled = true;
                resources.previewSized = previewSized;
                resources.reduced = reduced;
                makeBuffer(bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
                    resources.output, resources.memory, nullptr);
                resources.capacity = bytes;
                frame.computeDescriptorsDirty = true;
            }
            target = resources.output;
        }
        frame.computeDescriptorsDirty |= resources.target != target;
        resources.target = target;
        if (!resources.uniform) {
            makeBuffer(kRawParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                resources.uniform, resources.uniformMemory, &resources.mapped);
            const std::array<VkDescriptorPoolSize, 3> sizes{{
                {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 2}, {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 2},
                {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1},
            }};
            VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            pool.maxSets = 1;
            pool.poolSizeCount = static_cast<uint32_t>(sizes.size());
            pool.pPoolSizes = sizes.data();
            require(vkCreateDescriptorPool(device_, &pool, nullptr, &resources.pool), "Remosaic descriptor pool");
            VkDescriptorSetAllocateInfo allocation{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            allocation.descriptorPool = resources.pool;
            allocation.descriptorSetCount = 1;
            allocation.pSetLayouts = &remosaicDescriptorLayout_;
            require(vkAllocateDescriptorSets(device_, &allocation, &resources.descriptor), "Remosaic descriptor set");
        }
        resources.pipeline = pipeline;
        resources.width = width;
        resources.height = height;
        auto source = raw;
        source.dimensions[2] = static_cast<int32_t>(width);
        source.dimensions[3] = static_cast<int32_t>(height);
        std::memcpy(resources.mapped, &source, sizeof(source));
        const std::array<VkDescriptorBufferInfo, 4> buffers{{
            {frame.hotPixels.enabled ? frame.hotPixels.target : sourceRawBuffer(frame), 0, VK_WHOLE_SIZE},
            {resources.uniform, 0, kRawParametersSize},
            {resources.target, 0, bytes},
            {frame.geometryUniform, 0, kGeometryParametersSize},
        }};
        VkDescriptorImageInfo sourceImage{rawIntegerSampler_, frame.importedImageView, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        std::array<VkWriteDescriptorSet, 4> writes{};
        for (uint32_t i = 0; i < writes.size(); ++i) {
            auto& write = writes[i];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = resources.descriptor;
            write.dstBinding = i == 3 ? 6 : i;
            write.descriptorCount = 1;
            write.descriptorType = i == 1 || i == 3 ? VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER : VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
            write.pBufferInfo = &buffers[i];
        }
        if (image) {
            writes[0].dstBinding = 5;
            writes[0].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
            writes[0].pBufferInfo = nullptr;
            writes[0].pImageInfo = &sourceImage;
        }
        vkUpdateDescriptorSets(device_, static_cast<uint32_t>(writes.size()), writes.data(), 0, nullptr);
        raw.layoutInfo[0] = static_cast<int32_t>(width) * 2;
        raw.layoutInfo[1] = 0;
        if (reduced) {
            raw.dimensions[0] = static_cast<int32_t>(width);
            raw.dimensions[1] = static_cast<int32_t>(height);
        }
        raw.remosaic[0] = 1;
    }

    void recordRemosaic(VkCommandBuffer commandBuffer, Frame& frame, camera_gpu::ComputeRecorder& recorder)
    {
        const auto& resources = frame.remosaic;
        if (!resources.enabled || frame.remosaicOnDsp) return;
        VkBufferMemoryBarrier barrier{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        barrier.srcAccessMask = VK_ACCESS_SHADER_READ_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.buffer = resources.target;
        barrier.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 1, &barrier, 0, nullptr);
        recorder.bindPipeline(commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, resources.pipeline);
        recorder.bindDescriptors(commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, remosaicPipelineLayout_,
            0, 1, &resources.descriptor, 0, nullptr);
        recorder.dispatch(commandBuffer, ((resources.width + 1) / 2 + 15) / 16, (resources.height + 15) / 16, 1);
        barrier.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            0, 0, nullptr, 1, &barrier, 0, nullptr);
    }

    VkPipeline nativeRawPipeline(int32_t format, int32_t cfa, bool texture, bool prefilter = false)
    {
        const size_t index = (prefilter ? 24u : 0u) + (texture ? 12u : 0u) + static_cast<size_t>(format * 4 + cfa);
        if (nativeRawRejected_.at(index)) return VK_NULL_HANDLE;
        auto& pipeline = nativeRawPipelines_.at(index);
        if (pipeline == VK_NULL_HANDLE) {
            const int32_t values[] = {cfa, texture ? 1 : 0, prefilter ? 0 : 1};
            const VkSpecializationMapEntry entries[] = {{2, 0, 4}, {4, 4, 4}, {5, 8, 4}};
            const VkSpecializationInfo specialization{3, entries, sizeof(values), values};
            try {
                if (prefilter) {
                    if (format == 0) pipeline = createComputeProgram(kPreviewPrefilter0Spirv.data(), kPreviewPrefilter0Spirv.size(), &specialization);
                    else if (format == 1) pipeline = createComputeProgram(kPreviewPrefilter1Spirv.data(), kPreviewPrefilter1Spirv.size(), &specialization);
                    else pipeline = createComputeProgram(kPreviewPrefilter2Spirv.data(), kPreviewPrefilter2Spirv.size(), &specialization);
                } else if (format == 0) pipeline = createComputeProgram(kPreviewNative0Spirv.data(), kPreviewNative0Spirv.size(), &specialization);
                else if (format == 1) pipeline = createComputeProgram(kPreviewNative1Spirv.data(), kPreviewNative1Spirv.size(), &specialization);
                else pipeline = createComputeProgram(kPreviewNative2Spirv.data(), kPreviewNative2Spirv.size(), &specialization);
            } catch (...) {
                nativeRawRejected_.at(index) = true;
                throw;
            }
        }
        return pipeline;
    }

    VkPipeline rawUnpackPipeline(int32_t format)
    {
        auto& pipeline = rawUnpackPipelines_.at(static_cast<size_t>(format));
        if (pipeline == VK_NULL_HANDLE) {
            if (format == 0) pipeline = createComputeProgram(kRawUnpack0Spirv.data(), kRawUnpack0Spirv.size(), nullptr);
            else if (format == 1) pipeline = createComputeProgram(kRawUnpack1Spirv.data(), kRawUnpack1Spirv.size(), nullptr);
            else pipeline = createComputeProgram(kRawUnpack2Spirv.data(), kRawUnpack2Spirv.size(), nullptr);
        }
        return pipeline;
    }

    VkPipeline rawAreaPipeline(int32_t format, int32_t cfa)
    {
        if (!rawAreaWeightsPipeline_) rawAreaWeightsPipeline_ = createComputeProgram(
            kRawAreaWeightsSpirv.data(), kRawAreaWeightsSpirv.size(), nullptr);
        auto& pipeline = rawAreaPipelines_.at(static_cast<size_t>(format * 4 + cfa));
        if (pipeline == VK_NULL_HANDLE) {
            const VkSpecializationMapEntry entry{2, 0, sizeof(cfa)};
            const VkSpecializationInfo specialization{1, &entry, sizeof(cfa), &cfa};
            if (format == 0) pipeline = createComputeProgram(kRawArea0Spirv.data(), kRawArea0Spirv.size(), &specialization);
            else if (format == 1) pipeline = createComputeProgram(kRawArea1Spirv.data(), kRawArea1Spirv.size(), &specialization);
            else pipeline = createComputeProgram(kRawArea2Spirv.data(), kRawArea2Spirv.size(), &specialization);
        }
        return pipeline;
    }

    VkPipeline previewPipeline(RawImportKind input, bool tiled, bool& reuse, int32_t format, int32_t cfa,
                               bool dcp, bool& raster, bool& texture, bool& unpack, bool previewRemosaic, bool mhc, bool& area, bool& prefilter, bool filterArea, bool cells = false, bool stabilized = false)
    {
        if (!stabilized && bayerCellRawPreview()) {
            unpack = area = prefilter = false;
            return bayerCellPipeline(input, format, cfa, previewRemosaic, raster, texture, filterArea, cells);
        }
        const bool image = input == RawImportKind::Image;
        reuse &= optimizedRawPreview();
        const size_t base = (dcp ? 48u : 0u) + (image ? 24u : 0u) + (tiled ? 12u : 0u) +
                            static_cast<size_t>(format) * 4u + static_cast<size_t>(cfa);
        const size_t shadingIndex = (filterArea ? 0u : 384u) + base + (previewRemosaic ? 96u : 0u) + (mhc ? 192u : 0u);
        if (previewShadingRejected_.at(shadingIndex)) reuse = false;
        if (!reuse) {
            raster = false;
            texture = false;
            unpack = false;
            area = false;
            prefilter = false;
        }
        // A driver that cannot build the specialized per-sample programs gets the fixed ones of the same quality.
        if (compatibleRawPreview() || (!reuse && scalarPreviewRejected_)) {
            const size_t quality = !filterArea ? 0u : (mhc ? 2u : 1u);
            const size_t source = previewRemosaic ? 2u : (image ? 1u : 0u);
            const size_t compatibleIndex = quality * 3u + source;
            auto& compatiblePipeline = previewCompatiblePipelines_.at(compatibleIndex);
            if (compatiblePipeline == VK_NULL_HANDLE) {
                const std::array<const uint32_t*, 9> programs{{
                    kPreviewCompat00Spirv.data(), kPreviewCompat01Spirv.data(), kPreviewCompat02Spirv.data(),
                    kPreviewCompat10Spirv.data(), kPreviewCompat11Spirv.data(), kPreviewCompat12Spirv.data(),
                    kPreviewCompat20Spirv.data(), kPreviewCompat21Spirv.data(), kPreviewCompat22Spirv.data()}};
                const std::array<size_t, 9> sizes{{
                    kPreviewCompat00Spirv.size(), kPreviewCompat01Spirv.size(), kPreviewCompat02Spirv.size(),
                    kPreviewCompat10Spirv.size(), kPreviewCompat11Spirv.size(), kPreviewCompat12Spirv.size(),
                    kPreviewCompat20Spirv.size(), kPreviewCompat21Spirv.size(), kPreviewCompat22Spirv.size()}};
                recordNativeDiagnostic(ANDROID_LOG_INFO, "VulkanRenderer",
                    "Preparing fixed RAW preview: quality=%zu input=%zu", quality, source);
                compatiblePipeline = createComputeProgram(programs[compatibleIndex], sizes[compatibleIndex], nullptr);
            }
            return compatiblePipeline;
        }
        const size_t index = (filterArea ? 0u : 12288u) + (prefilter ? 6144u : 0u) + (area ? 3072u : 0u) + (mhc ? 1536u : 0u) + (previewRemosaic ? 768u : 0u) + (unpack ? 384u : 0u) + (texture ? 192u : 0u) + (reuse ? 96u : 0u) + base;
        VkPipeline& pipeline = previewPipelines_.at(index);
        const std::array<int32_t, 10> values{tiled ? 1 : 0, format, cfa, dcp ? 1 : 0, texture ? 1 : 0, unpack ? 1 : 0, previewRemosaic ? 1 : 0, mhc ? 1 : 0, area ? 1 : 0, prefilter ? 1 : 0};
        const std::array<VkSpecializationMapEntry, 10> entries{{
            {0, 0, sizeof(int32_t)},
            {1, sizeof(int32_t), sizeof(int32_t)},
            {2, sizeof(int32_t) * 2, sizeof(int32_t)},
            {3, sizeof(int32_t) * 3, sizeof(int32_t)},
            {4, sizeof(int32_t) * 4, sizeof(int32_t)},
            {5, sizeof(int32_t) * 5, sizeof(int32_t)},
            {6, sizeof(int32_t) * 6, sizeof(int32_t)},
            {7, sizeof(int32_t) * 7, sizeof(int32_t)},
            {8, sizeof(int32_t) * 8, sizeof(int32_t)},
            {9, sizeof(int32_t) * 9, sizeof(int32_t)},
        }};
        const VkSpecializationInfo specialization{
            static_cast<uint32_t>(entries.size()), entries.data(),
            sizeof(values), values.data()};
        if (raster) {
            const size_t rasterIndex = (filterArea ? 0u : 768u) + (prefilter ? 384u : 0u) + (area ? 192u : 0u) + (mhc ? 96u : 0u) + (previewRemosaic ? 48u : 0u) + (unpack ? 24u : 0u) + (texture ? 12u : 0u) +
                static_cast<size_t>(format) * 4u + static_cast<size_t>(cfa);
            if (!previewRasterRejected_.at(rasterIndex)) {
                VkPipeline& rasterPipeline = previewRasterPipelines_.at(rasterIndex);
                try {
                    if (rasterPipeline == VK_NULL_HANDLE) {
                        if (!filterArea) {
                            if (format == 0)
                                rasterPipeline = createGraphicsProgram(kPreviewLightRaster0Spirv.data(), kPreviewLightRaster0Spirv.size(),
                                    rawRenderPass_, computePipelineLayout_, &specialization);
                            else if (format == 1)
                                rasterPipeline = createGraphicsProgram(kPreviewLightRaster1Spirv.data(), kPreviewLightRaster1Spirv.size(),
                                    rawRenderPass_, computePipelineLayout_, &specialization);
                            else
                                rasterPipeline = createGraphicsProgram(kPreviewLightRaster2Spirv.data(), kPreviewLightRaster2Spirv.size(),
                                    rawRenderPass_, computePipelineLayout_, &specialization);
                        } else if (format == 0)
                            rasterPipeline = createGraphicsProgram(kPreviewRaster0Spirv.data(), kPreviewRaster0Spirv.size(),
                                rawRenderPass_, computePipelineLayout_, &specialization);
                        else if (format == 1)
                            rasterPipeline = createGraphicsProgram(kPreviewRaster1Spirv.data(), kPreviewRaster1Spirv.size(),
                                rawRenderPass_, computePipelineLayout_, &specialization);
                        else
                            rasterPipeline = createGraphicsProgram(kPreviewRaster2Spirv.data(), kPreviewRaster2Spirv.size(),
                                rawRenderPass_, computePipelineLayout_, &specialization);
                    }
                    return rasterPipeline;
                } catch (const std::exception& error) {
                    previewRasterRejected_[rasterIndex] = true;
                    recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                        "Using compute after RAW raster pipeline rejection: %s", error.what());
                }
            }
            raster = false;
        }
        if (pipeline != VK_NULL_HANDLE) return pipeline;
        if (!reuse)
            recordNativeDiagnostic(ANDROID_LOG_INFO, "VulkanRenderer",
                "Preparing scalar RAW preview: image=%d format=%d cfa=%d tiled=%d dcp=%d remosaic=%d filtered=%d",
                image, format, cfa, tiled, dcp, previewRemosaic, filterArea);
        try {
            if (!filterArea) {
                if (reuse && !image && !dcp) {
                    if (format == 0)
                        pipeline = createComputeProgram(kPreviewLightFast0Spirv.data(), kPreviewLightFast0Spirv.size(), &specialization);
                    else if (format == 1)
                        pipeline = createComputeProgram(kPreviewLightFast1Spirv.data(), kPreviewLightFast1Spirv.size(), &specialization);
                    else
                        pipeline = createComputeProgram(kPreviewLightFast2Spirv.data(), kPreviewLightFast2Spirv.size(), &specialization);
                } else if (reuse) {
                    pipeline = image
                        ? createComputeProgram(kPreviewLight11Spirv.data(), kPreviewLight11Spirv.size(), &specialization)
                        : createComputeProgram(kPreviewLight01Spirv.data(), kPreviewLight01Spirv.size(), &specialization);
                } else if (previewRemosaic && !image) {
                    pipeline = createComputeProgram(kPreviewLightRemosaicSpirv.data(), kPreviewLightRemosaicSpirv.size(), nullptr);
                } else {
                    pipeline = image
                        ? createComputeProgram(kPreviewLight10Spirv.data(), kPreviewLight10Spirv.size(), &specialization)
                        : createComputeProgram(kPreviewLight00Spirv.data(), kPreviewLight00Spirv.size(), &specialization);
                }
            } else if (reuse) {
                if (!image && !dcp) {
                    if (format == 0)
                        pipeline = createComputeProgram(kPreviewFast0Spirv.data(), kPreviewFast0Spirv.size(), &specialization);
                    else if (format == 1)
                        pipeline = createComputeProgram(kPreviewFast1Spirv.data(), kPreviewFast1Spirv.size(), &specialization);
                    else
                        pipeline = createComputeProgram(kPreviewFast2Spirv.data(), kPreviewFast2Spirv.size(), &specialization);
                } else {
                    pipeline = image
                        ? createComputeProgram(kPreviewShadingImageSpirv.data(), kPreviewShadingImageSpirv.size(), &specialization)
                        : createComputeProgram(kPreviewShadingSpirv.data(), kPreviewShadingSpirv.size(), &specialization);
                }
            } else {
                if (mhc) {
                    pipeline = image
                        ? createComputeProgram(kPreviewMhcImageSpirv.data(), kPreviewMhcImageSpirv.size(), &specialization)
                        : createComputeProgram(kPreviewMhcSpirv.data(), kPreviewMhcSpirv.size(), &specialization);
                } else {
                    pipeline = image
                        ? createComputeProgram(kPreviewBilinearImageSpirv.data(), kPreviewBilinearImageSpirv.size(), &specialization)
                        : createComputeProgram(kPreviewBilinearSpirv.data(), kPreviewBilinearSpirv.size(), &specialization);
                }
            }
        } catch (const std::exception& error) {
            if (texture || unpack) {
                lensTextureSupported_ = false;
                unpackSupported_ = false;
                texture = false;
                unpack = false;
                area = false;
                prefilter = false;
                recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                    "Using direct RAW preview after texture pipeline rejection: %s", error.what());
                return previewPipeline(input, tiled, reuse, format, cfa, dcp, raster, texture, unpack, previewRemosaic, mhc, area, prefilter, filterArea, cells, stabilized);
            }
            if (!reuse) {
                if (scalarPreviewRejected_ || compatibleRawPreview()) throw;
                scalarPreviewRejected_ = true;
                recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                    "Using fixed RAW preview after per-sample pipeline rejection: %s", error.what());
                return previewPipeline(input, tiled, reuse, format, cfa, dcp, raster, texture, unpack, previewRemosaic, mhc, area, prefilter, filterArea, cells, stabilized);
            }
            previewShadingRejected_[shadingIndex] = true;
            reuse = false;
            recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf",
                "Using per-sample shading after optimized pipeline rejection: %s", error.what());
            raster = false;
            return previewPipeline(input, tiled, reuse, format, cfa, dcp, raster, texture, unpack, previewRemosaic, mhc, area, prefilter, filterArea, cells, stabilized);
        }
        return pipeline;
    }

    // Colour cells from the Hexagon DSP, when the device runs the bundled DSP library.
    bool dspCellRawPreview() const
    {
#if !defined(NDEBUG)
        char dspOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.preview_dsp", dspOverride);
        if (dspOverride[0] == '0') return false;
#endif
        return std::chrono::steady_clock::now() >= dspPausedUntil_ && hexagon::available();
    }

    // Temporary DSP failures keep the DSP in use. Only three in a row pause it, briefly, and reconnect it
    // before it is tried again.
    void noteDspFailure(const char* reason)
    {
        recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "DSP camera cells failed: %s", reason);
        if (++dspFailures_ < 3) return;
        dspFailures_ = 0;
        dspPausedUntil_ = std::chrono::steady_clock::now() + std::chrono::seconds(2);
        // The session itself may be broken, for example after the DSP restarted: open a fresh one.
        hexagon::replaceSession();
        recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "DSP paused for 2 seconds after repeated failures");
    }

    // The DSP builds cells alongside the GPU, so it only helps while it keeps up with the camera. A camera setup
    // whose cells take longer than a frame, for example a full-resolution sensor mode, or keep failing, for
    // example while other DSP work fills the DSP, moves to the GPU cells.
    void noteDspCellPace(const std::array<uint64_t, 12>& key, double dspMs)
    {
        const int64_t budgetNs = frameBudgetNs_.load(std::memory_order_relaxed);
        if (key != dspPaceKey_) {
            dspPaceKey_ = key;
            dspSlowFrames_ = 0;
        }
        if (budgetNs <= 0 || dspMs * 1'000'000.0 <= static_cast<double>(budgetNs)) {
            dspSlowFrames_ = 0;
            return;
        }
        if (++dspSlowFrames_ < kDspSlowFrameLimit) return;
        dspSlowFrames_ = 0;
        rejectedDspImports_.push_back(key);
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
            "DSP camera cells too slow, using GPU cells: size=%llux%llu format=%llu dsp_ms=%.1f budget_ms=%.1f",
            static_cast<unsigned long long>(key[0]), static_cast<unsigned long long>(key[1]),
            static_cast<unsigned long long>(key[3]), dspMs, budgetNs / 1'000'000.0);
    }

    bool bayerCellRawPreview() const
    {
#if !defined(NDEBUG)
        char samplingOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.preview_sampling", samplingOverride);
        if (samplingOverride[0] == '0') return false;
#endif
        return true;
    }

    VkPipeline bayerCellPipeline(RawImportKind input, int32_t format, int32_t cfa,
                                 bool remosaic, bool& raster, bool& texture, bool filtered, bool cells = false)
    {
        const bool compatible = compatibleRawPreview();
        const size_t source = cells ? 3u : remosaic ? 2u : input == RawImportKind::Image ? 1u : 0u;
        if (compatible) raster = texture = false;
        const size_t index = (filtered ? 384u : 0u) + (compatible ? 192u : 0u) +
            (raster ? 96u : 0u) + (texture ? 48u : 0u) + source * 12u + format * 4u + cfa;
        if (raster && bayerCellRasterRejected_[index]) {
            raster = false;
            return bayerCellPipeline(input, format, cfa, remosaic, raster, texture, filtered, cells);
        }
        auto& pipeline = bayerCellPipelines_.at(index);
        if (pipeline) return pipeline;
        const int32_t values[] = {format, cfa, texture ? 1 : 0, remosaic ? 1 : 0};
        const VkSpecializationMapEntry entries[] = {{1, 0, 4}, {2, 4, 4}, {4, 8, 4}, {6, 12, 4}};
        const VkSpecializationInfo specialization{4, entries, sizeof(values), values};
        const std::array<const uint32_t*, 8> programs{{
            kBayerCell0Spirv.data(), kBayerCell1Spirv.data(), kBayerCell2Spirv.data(), kBayerCell3Spirv.data(),
            kBayerCellCompat0Spirv.data(), kBayerCellCompat1Spirv.data(), kBayerCellCompat2Spirv.data(), kBayerCellCompat3Spirv.data()}};
        const std::array<size_t, 8> sizes{{
            kBayerCell0Spirv.size(), kBayerCell1Spirv.size(), kBayerCell2Spirv.size(), kBayerCell3Spirv.size(),
            kBayerCellCompat0Spirv.size(), kBayerCellCompat1Spirv.size(), kBayerCellCompat2Spirv.size(), kBayerCellCompat3Spirv.size()}};
        try {
            if (raster) {
                pipeline = createGraphicsProgram(kBayerCellRasterSpirv.data(), kBayerCellRasterSpirv.size(),
                    rawRenderPass_, computePipelineLayout_, &specialization);
            } else {
                const size_t program = source + (compatible ? 4u : 0u);
                pipeline = createComputeProgram(programs[program], sizes[program], compatible ? nullptr : &specialization);
            }
        } catch (const std::exception& error) {
            if (!raster) throw;
            bayerCellRasterRejected_[index] = true;
            raster = false;
            recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Using Bayer-cell compute: %s", error.what());
            return bayerCellPipeline(input, format, cfa, remosaic, raster, texture, filtered, cells);
        }
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
            "BayerCell RAW: input=%zu format=%d cfa=%d raster=%d texture=%d compatible=%d filtered_device=%d",
            source, format, cfa, raster, texture, compatible, filtered);
        return pipeline;
    }

    VkPipeline recordingPipeline(RawImportKind input, int32_t format, int32_t cfa,
                                 bool& raster, bool& texture, bool& tiled, bool filtered, bool cells = false,
                                 bool dcp = true)
    {
        const bool compatible = compatibleRawPreview();
        const size_t source = cells ? 2u : input == RawImportKind::Image ? 1u : 0u;
        if (compatible) raster = texture = tiled = false;
        if (tiled) raster = false;
        const size_t index = (dcp ? 0u : 1152u) + (tiled ? 576u : 0u) + (filtered ? 288u : 0u) + (compatible ? 144u : 0u) +
            (raster ? 72u : 0u) + (texture ? 36u : 0u) + source * 12u + format * 4u + cfa;
        if ((raster || tiled) && recordingPipelineRejected_[index]) {
            raster = tiled = false;
            return recordingPipeline(input, format, cfa, raster, texture, tiled, filtered, cells, dcp);
        }
        auto& pipeline = recordingPipelines_.at(index);
        if (pipeline) return pipeline;
        // Without a colour profile the profile code is compiled out, which keeps registers free.
        const int32_t values[] = {format, cfa, texture ? 1 : 0, dcp ? 1 : 0};
        const VkSpecializationMapEntry entries[] = {{1, 0, 4}, {2, 4, 4}, {4, 8, 4}, {3, 12, 4}};
        const VkSpecializationInfo specialization{4, entries, sizeof(values), values};
        const std::array<const uint32_t*, 9> programs{{kRecording0Spirv.data(), kRecording1Spirv.data(),
            kRecording2Spirv.data(), kRecordingCompat0Spirv.data(), kRecordingCompat1Spirv.data(), kRecordingCompat2Spirv.data(),
            kRecordingTile0Spirv.data(), kRecordingTile1Spirv.data(), kRecordingTile2Spirv.data()}};
        const std::array<size_t, 9> sizes{{kRecording0Spirv.size(), kRecording1Spirv.size(), kRecording2Spirv.size(),
            kRecordingCompat0Spirv.size(), kRecordingCompat1Spirv.size(), kRecordingCompat2Spirv.size(),
            kRecordingTile0Spirv.size(), kRecordingTile1Spirv.size(), kRecordingTile2Spirv.size()}};
        try {
            if (raster) {
                pipeline = createGraphicsProgram(kRecordingRasterSpirv.data(), kRecordingRasterSpirv.size(),
                    rawRenderPass_, computePipelineLayout_, &specialization);
            } else {
                const size_t program = source + (tiled ? 6u : compatible ? 3u : 0u);
                pipeline = createComputeProgram(programs[program], sizes[program], compatible ? nullptr : &specialization);
            }
        } catch (const std::exception& error) {
            if (!raster && !tiled) throw;
            recordingPipelineRejected_[index] = true;
            raster = tiled = false;
            recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Using recording compute: %s", error.what());
            return recordingPipeline(input, format, cfa, raster, texture, tiled, filtered, cells, dcp);
        }
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
            "Recording tent: input=%zu format=%d cfa=%d raster=%d texture=%d tiled=%d compatible=%d filtered_device=%d",
            source, format, cfa, raster, texture, tiled, compatible, filtered);
        return pipeline;
    }

    VkPipeline prepareHotPixelPipeline(bool image)
    {
        if (!hotPixelDescriptorLayout_) {
            const VkDescriptorSetLayoutBinding bindings[] = {
                {0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {2, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {5, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}};
            VkDescriptorSetLayoutCreateInfo layout{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            layout.bindingCount = 6;
            layout.pBindings = bindings;
            require(vkCreateDescriptorSetLayout(device_, &layout, nullptr, &hotPixelDescriptorLayout_), "Hot pixel descriptor layout");
            VkPipelineLayoutCreateInfo pipelineLayout{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            pipelineLayout.setLayoutCount = 1;
            pipelineLayout.pSetLayouts = &hotPixelDescriptorLayout_;
            require(vkCreatePipelineLayout(device_, &pipelineLayout, nullptr, &hotPixelPipelineLayout_), "Hot pixel pipeline layout");
        }
        auto& pipeline = hotPixelPipelines_[image ? 1 : 0];
        if (!pipeline) pipeline = image
            ? createComputeProgram(kRawHotPixelsImageSpirv.data(), kRawHotPixelsImageSpirv.size(), nullptr, hotPixelPipelineLayout_)
            : createComputeProgram(kRawHotPixelsBufferSpirv.data(), kRawHotPixelsBufferSpirv.size(), nullptr, hotPixelPipelineLayout_);
        return pipeline;
    }

    void prepareHotPixels(Frame& frame, RawParameters& raw, bool enabled)
    {
        auto& resources = frame.hotPixels;
        frame.computeDescriptorsDirty |= resources.enabled != enabled;
        resources.enabled = enabled;
        if (!enabled) return;
        const bool image = frame.rawImportKind == RawImportKind::Image;
        const VkDeviceSize stride = ((static_cast<VkDeviceSize>(raw.dimensions[0]) + 1) / 2) * 4;
        const VkDeviceSize bytes = stride * raw.dimensions[1];
        const auto pipeline = prepareHotPixelPipeline(image);
        if (resources.capacity < bytes) {
            destroyRawBufferResources(resources);
            resources.enabled = true;
            makeBuffer(bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
                resources.output, resources.memory, nullptr);
            resources.capacity = bytes;
            frame.computeDescriptorsDirty = true;
        }
        frame.computeDescriptorsDirty |= resources.target != resources.output;
        resources.target = resources.output;
        if (!resources.uniform) {
            makeBuffer(kRawParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                resources.uniform, resources.uniformMemory, &resources.mapped);
            const VkDescriptorPoolSize sizes[] = {
                {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 2}, {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 3},
                {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1}};
            VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            pool.maxSets = 1;
            pool.poolSizeCount = 3;
            pool.pPoolSizes = sizes;
            require(vkCreateDescriptorPool(device_, &pool, nullptr, &resources.pool), "Hot pixel descriptor pool");
            VkDescriptorSetAllocateInfo allocation{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            allocation.descriptorPool = resources.pool;
            allocation.descriptorSetCount = 1;
            allocation.pSetLayouts = &hotPixelDescriptorLayout_;
            require(vkAllocateDescriptorSets(device_, &allocation, &resources.descriptor), "Hot pixel descriptor set");
        }
        resources.pipeline = pipeline;
        resources.width = raw.dimensions[0];
        resources.height = raw.dimensions[1];
        std::memcpy(resources.mapped, &raw, sizeof(raw));
        const VkDescriptorBufferInfo buffers[] = {
            {sourceRawBuffer(frame), 0, VK_WHOLE_SIZE}, {resources.uniform, 0, kRawParametersSize},
            {resources.output, 0, bytes}, {frame.spektraUniform, 0, kRawColorParametersSize},
            {frame.geometryUniform, 0, kGeometryParametersSize}};
        const VkDescriptorImageInfo input{rawIntegerSampler_, frame.importedImageView, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        std::array<VkWriteDescriptorSet, 5> writes{};
        for (uint32_t i = 0; i < writes.size(); ++i) {
            auto& write = writes[i];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = resources.descriptor;
            write.dstBinding = i == 4 ? 6 : i;
            write.descriptorCount = 1;
            write.descriptorType = i == 0 || i == 2 ? VK_DESCRIPTOR_TYPE_STORAGE_BUFFER : VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
            write.pBufferInfo = &buffers[i];
        }
        if (image) {
            writes[0].dstBinding = 5;
            writes[0].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
            writes[0].pBufferInfo = nullptr;
            writes[0].pImageInfo = &input;
        }
        vkUpdateDescriptorSets(device_, writes.size(), writes.data(), 0, nullptr);
        raw.layoutInfo[0] = static_cast<int32_t>(stride);
        raw.layoutInfo[1] = 0;
    }

    void recordHotPixels(VkCommandBuffer command, Frame& frame, camera_gpu::ComputeRecorder& recorder)
    {
        const auto& resources = frame.hotPixels;
        // The DSP remosaic removes hot pixels itself, and the DSP may have removed them without a remosaic.
        if (!resources.enabled || frame.remosaicOnDsp || frame.hotPixelsOnDsp) return;
        VkBufferMemoryBarrier barrier{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        barrier.srcAccessMask = VK_ACCESS_SHADER_READ_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        barrier.srcQueueFamilyIndex = barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.buffer = resources.output;
        barrier.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 1, &barrier, 0, nullptr);
        recorder.bindPipeline(command, VK_PIPELINE_BIND_POINT_COMPUTE, resources.pipeline);
        recorder.bindDescriptors(command, VK_PIPELINE_BIND_POINT_COMPUTE, hotPixelPipelineLayout_,
            0, 1, &resources.descriptor, 0, nullptr);
        recorder.dispatch(command, ((resources.width + 1) / 2 + 15) / 16, (resources.height + 15) / 16, 1);
        barrier.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            0, 0, nullptr, 1, &barrier, 0, nullptr);
    }

    VkPipeline nativeRecordingPipeline(RawImportKind input, int32_t format, int32_t cfa,
                                       bool& raster, bool texture, bool filtered, bool cells = false, bool dcp = true)
    {
        const size_t source = cells ? 2u : input == RawImportKind::Image ? 1u : 0u;
        if (compatibleRawPreview() || filtered || source != 0u) raster = false;
        const size_t rasterIndex = (texture ? 12u : 0u) + format * 4u + cfa;
        if (nativeRecordingRasterRejected_.at(rasterIndex)) raster = false;
        const bool compatible = !raster && compatibleNativeRecordingCompute();
        if (compatible) texture = false;
        const size_t index = (dcp ? 0u : 576u) + (raster ? 288u : 0u) + (compatible ? 144u : 0u) + (filtered ? 72u : 0u) +
            (texture ? 36u : 0u) + source * 12u + format * 4u + cfa;
        auto& pipeline = nativeRecordingPipelines_.at(index);
        if (pipeline) return pipeline;
        // Without a colour profile the profile lookup is compiled out, which lowers register use.
        const int32_t values[] = {format, cfa, texture ? 1 : 0, dcp ? 1 : 0};
        const VkSpecializationMapEntry entries[] = {{1, 0, 4}, {2, 4, 4}, {4, 8, 4}, {3, 12, 4}};
        const VkSpecializationInfo specialization{4, entries, sizeof(values), values};
        const std::array<const uint32_t*, 12> programs{{
            kRecordingNative00Spirv.data(), kRecordingNative01Spirv.data(), kRecordingNative02Spirv.data(),
            kRecordingNative10Spirv.data(), kRecordingNative11Spirv.data(), kRecordingNative12Spirv.data(),
            kRecordingNativeCompat00Spirv.data(), kRecordingNativeCompat01Spirv.data(), kRecordingNativeCompat02Spirv.data(),
            kRecordingNativeCompat10Spirv.data(), kRecordingNativeCompat11Spirv.data(), kRecordingNativeCompat12Spirv.data()}};
        const std::array<size_t, 12> sizes{{
            kRecordingNative00Spirv.size(), kRecordingNative01Spirv.size(), kRecordingNative02Spirv.size(),
            kRecordingNative10Spirv.size(), kRecordingNative11Spirv.size(), kRecordingNative12Spirv.size(),
            kRecordingNativeCompat00Spirv.size(), kRecordingNativeCompat01Spirv.size(), kRecordingNativeCompat02Spirv.size(),
            kRecordingNativeCompat10Spirv.size(), kRecordingNativeCompat11Spirv.size(), kRecordingNativeCompat12Spirv.size()}};
        const size_t program = source + (filtered ? 3u : 0u) + (compatible ? 6u : 0u);
        bool scalarFallback = compatible;
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
            "Preparing native recording: input=%zu format=%d cfa=%d raster=%d texture=%d compatible=%d mhc=%d",
            source, format, cfa, raster, texture, compatible, filtered);
        try {
            if (raster) {
                const std::array<const uint32_t*, 3> fragments{{kPreviewLightRaster0Spirv.data(),
                    kPreviewLightRaster1Spirv.data(), kPreviewLightRaster2Spirv.data()}};
                const std::array<size_t, 3> fragmentSizes{{kPreviewLightRaster0Spirv.size(),
                    kPreviewLightRaster1Spirv.size(), kPreviewLightRaster2Spirv.size()}};
                pipeline = createGraphicsProgram(fragments.at(format), fragmentSizes.at(format),
                    rawRenderPass_, computePipelineLayout_, &specialization);
            } else if (compatible) {
                const auto fixed = compatRecordingProgram(program - 6u, dcp, false);
                pipeline = createComputeProgram(fixed.first, fixed.second, nullptr);
            } else {
                pipeline = createComputeProgram(programs[program], sizes[program], &specialization);
            }
        } catch (const std::exception& error) {
            if (raster) {
                nativeRecordingRasterRejected_.at(rasterIndex) = true;
                raster = false;
                recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Using native recording compute: %s", error.what());
                return nativeRecordingPipeline(input, format, cfa, raster, texture, filtered, cells, dcp);
            }
#if !defined(NDEBUG)
            __android_log_print(ANDROID_LOG_ERROR, "RawPreviewPerf",
                "native recording program failed: program=%zu source=%zu filtered=%d compatible=%d dcp=%d format=%d cfa=%d: %s",
                program, source, filtered, compatible, dcp, format, cfa, error.what());
#endif
            if (compatible) throw;
            recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Using scalar native recording: %s", error.what());
            const auto fixed = compatRecordingProgram(program, dcp, false);
            pipeline = createComputeProgram(fixed.first, fixed.second, nullptr);
            scalarFallback = true;
        }
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
            "Native recording: input=%zu format=%d cfa=%d raster=%d texture=%d compatible=%d mhc=%d",
            source, format, cfa, raster, texture && !scalarFallback, scalarFallback, filtered);
        return pipeline;
    }

    bool optimizedRawPreview() const
    {
        return !compatibleRawPreview() && previewShadingReuse();
    }

    bool recordingTileSupported() const
    {
        // Shared-row filtering reads each sensor row once per tile instead of once per output pixel, on every GPU.
        return optimizedRawPreview() &&
            physicalProperties_.limits.maxComputeSharedMemorySize >= kRecordingTileSharedBytes;
    }

    bool compatibleRawPreview() const
    {
#if !defined(NDEBUG)
        char compatibilityOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.preview_compat", compatibilityOverride);
        if (compatibilityOverride[0] == '1') return true;
#endif
        return !raw_preview::supportsOptimizedPreview(physicalProperties_.vendorID,
            physicalProperties_.deviceID, physicalProperties_.deviceName);
    }

    bool compatibleNativeRecordingCompute() const
    {
#if !defined(NDEBUG)
        char compatibilityOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.native_recording_compat", compatibilityOverride);
        if (compatibilityOverride[0] == '1') return true;
#endif
        return compatibleRawPreview() ||
            !raw_preview::supportsOptimizedNativeRecordingCompute(physicalProperties_.vendorID,
                physicalProperties_.deviceID, physicalProperties_.driverVersion, physicalProperties_.deviceName);
    }

    bool lightweightRawPreview() const
    {
#if !defined(NDEBUG)
        char qualityOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.preview_quality", qualityOverride);
        if (qualityOverride[0] == '0') return true;
        if (qualityOverride[0] == '1') return false;
#endif
        return lightweightPreview_;
    }

    void prepareRawPreviewPipelines(int32_t format, int32_t cfa)
    {
        const bool lightweight = lightweightRawPreview();
        const bool optimized = optimizedRawPreview();
        for (const auto input : {RawImportKind::Buffer, RawImportKind::Image}) {
            for (bool dcp : {false, true}) for (bool useRaster : {false, true}) for (bool usePrefilter : {false, true}) {
                if (usePrefilter && (lightweight || !optimized || dcp || input == RawImportKind::Image)) continue;
                bool reuse = optimized;
                bool texture = lensTextureSupported_ && optimized;
                bool raster = useRaster && input == RawImportKind::Buffer && optimized && !dcp && rawRenderPass_ != VK_NULL_HANDLE;
                bool unpack = usePrefilter, area = false, prefilter = usePrefilter;
                previewPipeline(input, false, reuse, format, cfa, dcp, raster, texture, unpack,
                    false, !lightweight, area, prefilter, !lightweight, false, true);
            }
            bool nativeRaster = false;
            nativeRecordingPipeline(input, format, cfa, nativeRaster, lensTextureSupported_ && optimized, !lightweight,
                false, false);
            compactRecordingPipeline(input, format, cfa, lensTextureSupported_ && optimized, !lightweight, false, false);
            bool raster = input == RawImportKind::Buffer && optimized && rawRenderPass_ != VK_NULL_HANDLE;
            bool texture = lensTextureSupported_ && optimized;
            bool tiled = false;
            recordingPipeline(input, format, cfa, raster, texture, tiled, !lightweight);
            raster = false;
            recordingPipeline(input, format, cfa, raster, texture, tiled, !lightweight);
            if (recordingTileSupported()) {
                tiled = true;
                recordingPipeline(input, format, cfa, raster, texture, tiled, !lightweight);
                recordingPipeline(input, format, cfa, raster, texture, tiled, !lightweight, false, false);
            }
        }
        if (optimized) {
            bool raster = false;
            bool texture = lensTextureSupported_;
            bool tiled = false;
            nativeRecordingPipeline(RawImportKind::Image, format, cfa, raster, texture, !lightweight, true, false);
            recordingPipeline(RawImportKind::Image, format, cfa, raster, texture, tiled, !lightweight, true);
            if (recordingTileSupported()) {
                tiled = true;
                recordingPipeline(RawImportKind::Image, format, cfa, raster, texture, tiled, !lightweight, true);
                recordingPipeline(RawImportKind::Image, format, cfa, raster, texture, tiled, !lightweight, true, false);
            }
        }
        if (bayerCellRawPreview()) {
            if (optimized) {
                bool raster = false;
                bool texture = lensTextureSupported_;
                bayerCellPipeline(RawImportKind::Image, format, cfa, false, raster, texture, !lightweight, true);
            }
            for (const auto input : {RawImportKind::Buffer, RawImportKind::Image}) {
                for (bool remosaic : {false, true}) {
                    if (remosaic && input == RawImportKind::Image) continue;
                    bool raster = input == RawImportKind::Buffer && optimized && rawRenderPass_ != VK_NULL_HANDLE;
                    bool texture = lensTextureSupported_ && optimized;
                    bayerCellPipeline(input, format, cfa, remosaic, raster, texture, !lightweight);
                    raster = false;
                    bayerCellPipeline(input, format, cfa, remosaic, raster, texture, !lightweight);
                }
            }
            return;
        }
        if (optimized) {
            rawUnpackPipeline(format);
            if (!lightweight) {
                rawAreaPipeline(format, cfa);
                nativeRawPipeline(format, cfa, lensTextureSupported_, true);
            }
        }
        for (bool image : {false, true}) for (bool dcp : {false, true}) {
            for (int mode = 0; mode < (image ? 2 : 5); ++mode) {
                if (lightweight && mode == 3) continue;
                if (!optimized && (mode == 2 || mode == 3)) continue;
                bool reuse = optimized;
                bool texture = reuse && lensTextureSupported_;
                bool raster = reuse && !image && !dcp && rawRenderPass_ != VK_NULL_HANDLE;
                bool unpack = reuse && !image && mode < 4 && unpackSupported_ && (!lightweight || mode != 0);
                bool area = !lightweight && unpack && mode == 2;
                bool prefilter = unpack && mode == 3 && !dcp && mhcPrefilterSupported_;
                previewPipeline(image ? RawImportKind::Image : RawImportKind::Buffer,
                    mode == 1, reuse, format, cfa, dcp, raster, texture, unpack,
                    !image && mode == 4, !lightweight, area, prefilter, !lightweight);
            }
        }
    }

    struct AmazeWorkgroup {
        uint32_t x;
        uint32_t y;
    };

    AmazeWorkgroup chooseAmazeWorkgroup() const
    {
        VkPhysicalDeviceProperties properties{};
        vkGetPhysicalDeviceProperties(physicalDevice_, &properties);
        const bool supports16x16 =
            properties.limits.maxComputeWorkGroupInvocations >= 256 &&
            properties.limits.maxComputeWorkGroupSize[0] >= 16 &&
            properties.limits.maxComputeWorkGroupSize[1] >= 16 &&
            properties.limits.maxComputeSharedMemorySize >= 8 * 1024;
        if (!supports16x16)
            return {8, 8};

        const char* adreno = std::strstr(properties.deviceName, "Adreno");
        if (adreno != nullptr) {
            while (*adreno != '\0' && (*adreno < '0' || *adreno > '9'))
                ++adreno;
            const int gpu = *adreno == '\0' ? 0 : std::atoi(adreno);
            if (gpu > 0 && gpu < 700)
                return {16, 8};
        }
        return {16, 16};
    }

    // The demosaic passes read the work buffer through a texel buffer view where the device
    // allows one that large: the same values through the texture cache, much faster on some GPUs.
    static constexpr VkDeviceSize amzWorkElements()
    {
        return VkDeviceSize(kAmazeTileCore + 2 * kAmazeTileHalo) * (kAmazeTileCore + 2 * kAmazeTileHalo) * kAmzPlanes;
    }

    bool amzTexelReads()
    {
        if (amzTexelReadsChecked_) return amzTexelReads_;
        VkPhysicalDeviceProperties properties{};
        vkGetPhysicalDeviceProperties(physicalDevice_, &properties);
        VkFormatProperties format{};
        vkGetPhysicalDeviceFormatProperties(physicalDevice_, VK_FORMAT_R32_SFLOAT, &format);
        amzTexelReads_ = properties.limits.maxTexelBufferElements >= amzWorkElements() &&
            (format.bufferFeatures & VK_FORMAT_FEATURE_UNIFORM_TEXEL_BUFFER_BIT) != 0;
        amzTexelReadsChecked_ = true;
        return amzTexelReads_;
    }

    VkPipeline createAmazePipeline(
        const uint32_t* code,
        size_t wordCount,
        int32_t cfaPattern,
        AmazeWorkgroup workgroup)
    {
        std::array<std::array<int32_t, 2>, 4> redOffsets{{
            {{0, 0}},
            {{1, 0}},
            {{0, 1}},
            {{1, 1}},
        }};
        if (cfaPattern < 0 || cfaPattern >=
                static_cast<int32_t>(redOffsets.size())) {
            throw std::runtime_error("AMAZE requires a standard Bayer CFA");
        }

        struct SpecializationData {
            int32_t redOffsetX;
            int32_t redOffsetY;
            uint32_t localSizeX;
            uint32_t localSizeY;
        } data{
            redOffsets[static_cast<size_t>(cfaPattern)][0],
            redOffsets[static_cast<size_t>(cfaPattern)][1],
            workgroup.x,
            workgroup.y,
        };
        std::array<VkSpecializationMapEntry, 4> entries{{
            {7, offsetof(SpecializationData, redOffsetX), sizeof(int32_t)},
            {14, offsetof(SpecializationData, redOffsetY), sizeof(int32_t)},
            {12, offsetof(SpecializationData, localSizeX), sizeof(uint32_t)},
            {13, offsetof(SpecializationData, localSizeY), sizeof(uint32_t)},
        }};
        VkSpecializationInfo specialization{};
        specialization.mapEntryCount =
            static_cast<uint32_t>(entries.size());
        specialization.pMapEntries = entries.data();
        specialization.dataSize = sizeof(data);
        specialization.pData = &data;

        VkShaderModule shader = makeShader(device_, code, wordCount);
        VkPipelineShaderStageCreateInfo stage{
            VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO};
        stage.stage = VK_SHADER_STAGE_COMPUTE_BIT;
        stage.module = shader;
        stage.pName = "main";
        stage.pSpecializationInfo = &specialization;
        VkComputePipelineCreateInfo pipelineInfo{
            VK_STRUCTURE_TYPE_COMPUTE_PIPELINE_CREATE_INFO};
        pipelineInfo.flags |= VK_PIPELINE_CREATE_DISPATCH_BASE_BIT;
        pipelineInfo.stage = stage;
        pipelineInfo.layout = amazePipelineLayout_;
        PipelineCreationFeedback feedback(&pipelineCreationStats_);
        pipelineInfo.pNext = feedback.info();
        VkPipeline pipeline = VK_NULL_HANDLE;
        VkResult result = vkCreateComputePipelines(
            device_, pipelineCache_.handle, 1, &pipelineInfo, nullptr, &pipeline);
        vkDestroyShaderModule(device_, shader, nullptr);
        require(result, "vkCreateComputePipelines for staged AMAZE");
        feedback.record();
        pipelineCache_.markDirty();
        return pipeline;
    }

    void destroyAmazePipelines()
    {
        for (auto& patternPipelines : amazePipelines_) for (auto& inputPipelines : patternPipelines) {
            for (VkPipeline& pipeline : inputPipelines) {
                if (pipeline != VK_NULL_HANDLE)
                    vkDestroyPipeline(device_, pipeline, nullptr);
                pipeline = VK_NULL_HANDLE;
            }
        }
        amazePipelinePattern_ = -1;
    }

    void ensureAmazePipelines(
        int32_t cfaPattern,
        size_t input,
        bool includeHighlightRecovery = false)
    {
        auto& pipelines = amazePipelines_.at(static_cast<size_t>(cfaPattern)).at(input);

        struct SpirvView {
            const uint32_t* data;
            size_t size;
        };
        const std::array<SpirvView, AmazeInputCount> loadShaders{{
            {kAmzLoadBufferSpirv.data(), kAmzLoadBufferSpirv.size()},
            {kAmzLoadImageSpirv.data(), kAmzLoadImageSpirv.size()},
        }};
        const std::array<SpirvView, AmazeOutput> passShaders{{
            {kAmzPass1Spirv.data(), kAmzPass1Spirv.size()},
            {kAmzPass2Spirv.data(), kAmzPass2Spirv.size()},
            {kAmzPass3Spirv.data(), kAmzPass3Spirv.size()},
            {kAmzPass4Spirv.data(), kAmzPass4Spirv.size()},
            {kAmzPass5Spirv.data(), kAmzPass5Spirv.size()},
            {kAmzPass6Spirv.data(), kAmzPass6Spirv.size()},
            {kAmzPass7Spirv.data(), kAmzPass7Spirv.size()},
            {kAmzPass8Spirv.data(), kAmzPass8Spirv.size()},
            {kAmzPass9Spirv.data(), kAmzPass9Spirv.size()},
            {kAmzPass10Spirv.data(), kAmzPass10Spirv.size()},
            {kAmzPass11Spirv.data(), kAmzPass11Spirv.size()},
            {kAmzPass12Spirv.data(), kAmzPass12Spirv.size()},
        }};
        const std::array<SpirvView, AmazeOutput> texelPassShaders{{
            {kAmzPass1TexelSpirv.data(), kAmzPass1TexelSpirv.size()},
            {kAmzPass2TexelSpirv.data(), kAmzPass2TexelSpirv.size()},
            {kAmzPass3TexelSpirv.data(), kAmzPass3TexelSpirv.size()},
            {kAmzPass4TexelSpirv.data(), kAmzPass4TexelSpirv.size()},
            {kAmzPass5TexelSpirv.data(), kAmzPass5TexelSpirv.size()},
            {kAmzPass6TexelSpirv.data(), kAmzPass6TexelSpirv.size()},
            {kAmzPass7TexelSpirv.data(), kAmzPass7TexelSpirv.size()},
            {kAmzPass8TexelSpirv.data(), kAmzPass8TexelSpirv.size()},
            {kAmzPass9TexelSpirv.data(), kAmzPass9TexelSpirv.size()},
            {kAmzPass10TexelSpirv.data(), kAmzPass10TexelSpirv.size()},
            {kAmzPass11TexelSpirv.data(), kAmzPass11TexelSpirv.size()},
            {kAmzPass12TexelSpirv.data(), kAmzPass12TexelSpirv.size()},
        }};
        const std::array<SpirvView, AmazeInputCount> recoveryInputShaders{{
            {kHrInputBufferSpirv.data(), kHrInputBufferSpirv.size()},
            {kHrInputImageSpirv.data(), kHrInputImageSpirv.size()},
        }};
        const bool texelReads = amzTexelReads();
        auto shaderFor = [&](size_t stage) -> SpirvView {
            if (stage == AmazeLoad) return loadShaders[input];
            if (stage <= AmazeOutput) return (texelReads ? texelPassShaders : passShaders)[stage - 1];
            return recoveryInputShaders[input];
        };
        const AmazeWorkgroup workgroup = chooseAmazeWorkgroup();
        const std::array<const char*, AmazeStageCount> stageNames{
            "load", "directional", "lowpass", "chroma rows", "chroma columns", "area green", "weights",
            "refine", "green", "diagonal chroma", "green chroma", "zipper", "output", "highlight recovery input"};
        try {
            for (size_t stage = 0; stage < AmazeStageCount; ++stage) {
                if (pipelines[stage] == VK_NULL_HANDLE &&
                    (stage < AmazeHrInput || captureHighlightRecovery_ || includeHighlightRecovery)) {
                    try {
                        const SpirvView shader = shaderFor(stage);
                        pipelines[stage] = createAmazePipeline(
                            shader.data, shader.size, cfaPattern, workgroup);
                    } catch (const std::exception& error) {
                        throw std::runtime_error(std::string("AMAZE ") + stageNames[stage] +
                            (input == 0 ? " (buffer): " : " (image): ") + error.what());
                    }
                }
            }
        } catch (...) {
            destroyAmazePipelines();
            throw;
        }
        amazeWorkgroup_ = workgroup;
        amazePipelinePattern_ = cfaPattern;
    }

    void createFrames()
    {
        std::array<VkCommandBuffer, kFramesInFlight * 2 + 2> commandBuffers{};
        VkCommandBufferAllocateInfo commandInfo{
            VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
        commandInfo.commandPool = commandPool_;
        commandInfo.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
        commandInfo.commandBufferCount = static_cast<uint32_t>(commandBuffers.size());
        require(vkAllocateCommandBuffers(
                    device_, &commandInfo, commandBuffers.data()),
                "vkAllocateCommandBuffers");

        histogramCommand_ = commandBuffers.back();

        std::array<VkDescriptorSetLayout, kFramesInFlight + 1> computeLayouts{};
        computeLayouts.fill(computeDescriptorLayout_);
        std::array<VkDescriptorSet, kFramesInFlight + 1> computeSets{};
        VkDescriptorSetAllocateInfo computeInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
        computeInfo.descriptorPool = descriptorPool_;
        computeInfo.descriptorSetCount = kFramesInFlight + 1;
        computeInfo.pSetLayouts = computeLayouts.data();
        require(vkAllocateDescriptorSets(
                    device_, &computeInfo, computeSets.data()),
                "vkAllocateDescriptorSets");

        std::array<VkDescriptorSetLayout, kFramesInFlight * 2> presentLayouts{};
        presentLayouts.fill(presentDescriptorLayout_);
        std::array<VkDescriptorSet, kFramesInFlight * 2> presentSets{};
        VkDescriptorSetAllocateInfo presentInfo{
            VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
        presentInfo.descriptorPool = descriptorPool_;
        presentInfo.descriptorSetCount = static_cast<uint32_t>(presentSets.size());
        presentInfo.pSetLayouts = presentLayouts.data();
        require(vkAllocateDescriptorSets(
                    device_, &presentInfo, presentSets.data()),
                "vkAllocateDescriptorSets");

        for (uint32_t index = 0; index < kFramesInFlight; ++index) {
            Frame& frame = frames_[index];
            frame.commandBuffer = commandBuffers[index];
            frame.rawCommandBuffer = commandBuffers[kFramesInFlight + 1 + index];
            frame.computeDescriptor = computeSets[index];
            frame.presentDescriptor = presentSets[index];
            frame.videoDescriptor = presentSets[kFramesInFlight + index];
            makeBuffer(8 * sizeof(float), VK_BUFFER_USAGE_STORAGE_BUFFER_BIT | VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                       VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, frame.exposureRange, frame.exposureRangeMemory, nullptr);
            VkFenceCreateInfo fenceInfo{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
            fenceInfo.flags = VK_FENCE_CREATE_SIGNALED_BIT;
            require(vkCreateFence(device_, &fenceInfo, nullptr, &frame.fence),
                    "vkCreateFence");
            VkSemaphoreCreateInfo semaphoreInfo{
                VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
            require(vkCreateSemaphore(
                        device_, &semaphoreInfo, nullptr, &frame.imageAvailable),
                    "vkCreateSemaphore");
            makeBuffer(kRawParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                       VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                           VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                       frame.rawUniform, frame.rawUniformMemory,
                       &frame.rawMapped);
            makeBuffer(kRawColorParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                       VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                           VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                       frame.spektraUniform, frame.spektraUniformMemory,
                       &frame.spektraMapped);
            makeBuffer(kGeometryParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                       VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                           VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                       frame.geometryUniform, frame.geometryUniformMemory,
                       &frame.geometryMapped);
        }

        captureFrame_.commandBuffer = commandBuffers[kFramesInFlight];
        captureFrame_.computeDescriptor = computeSets[kFramesInFlight];
        VkFenceCreateInfo captureFenceInfo{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
        captureFenceInfo.flags = VK_FENCE_CREATE_SIGNALED_BIT;
        require(vkCreateFence(
                    device_, &captureFenceInfo, nullptr, &captureFrame_.fence),
                "vkCreateFence for capture");
        makeBuffer(kRawParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                   VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                       VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                   captureFrame_.rawUniform, captureFrame_.rawUniformMemory,
                   &captureFrame_.rawMapped);
        makeBuffer(kRawColorParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                   VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                       VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                   captureFrame_.spektraUniform,
                   captureFrame_.spektraUniformMemory,
                   &captureFrame_.spektraMapped);
        makeBuffer(kGeometryParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                   VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                       VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                   captureFrame_.geometryUniform,
                   captureFrame_.geometryUniformMemory,
                   &captureFrame_.geometryMapped);
    }

    void validateRawParameters(const RawParameters& parameters) const
    {
        if (parameters.dimensions[0] <= 0 || parameters.dimensions[1] <= 0)
            throw std::runtime_error("RAW dimensions must be positive");
        if (parameters.layoutInfo[0] <= 0)
            throw std::runtime_error("RAW row stride must be positive");
        if (parameters.layoutInfo[1] < 0 || parameters.layoutInfo[1] > 2)
            throw std::runtime_error("RAW format must be RAW_SENSOR, RAW10, or RAW12");
        if (parameters.layoutInfo[2] < 0 || parameters.layoutInfo[2] > 3)
            throw std::runtime_error("CFA must be RGGB, GRBG, GBRG, or BGGR");
        if (parameters.remosaic[0] < 0 || parameters.remosaic[0] > 4 ||
            parameters.remosaic[1] < 0 || parameters.remosaic[1] > 3 ||
            parameters.remosaic[2] < 0 || parameters.remosaic[3] < 0 ||
            parameters.remosaic[2] >= 2 * std::max(1, parameters.remosaic[0]) ||
            parameters.remosaic[3] >= 2 * std::max(1, parameters.remosaic[0]))
            throw std::runtime_error("Invalid RAW remosaic layout");
        int64_t minimumStride = 0;
        if (parameters.layoutInfo[1] == 1)
            minimumStride = ((static_cast<int64_t>(parameters.dimensions[0]) + 3) / 4) * 5;
        else if (parameters.layoutInfo[1] == 2)
            minimumStride = ((static_cast<int64_t>(parameters.dimensions[0]) + 1) / 2) * 3;
        else
            minimumStride = static_cast<int64_t>(parameters.dimensions[0]) * 2;
        if (parameters.layoutInfo[0] < minimumStride)
            throw std::runtime_error("RAW row stride is too small for its width and format");
    }

    static constexpr uint32_t kRawImageProbeCount = 9 * 5 * 16;

    void resetRawImageValidation()
    {
        for (auto* buffer : validatedRawImages_) AHardwareBuffer_release(buffer);
        validatedRawImages_.clear();
    }

    void prepareRawImageProbe()
    {
        try {
            createRawImageProbeResources();
        } catch (...) {
            destroyRawImageProbe();
            throw;
        }
    }

    void createRawImageProbeResources()
    {
        auto& probe = rawImageProbe_;
        if (!probe.descriptorLayout) {
            const std::array<VkDescriptorSetLayoutBinding, 2> bindings{{
                {0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = bindings.size();
            info.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &probe.descriptorLayout), "RAW image probe descriptors");
        }
        if (!probe.pipelineLayout) {
            VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, 2 * sizeof(int32_t)};
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &probe.descriptorLayout;
            info.pushConstantRangeCount = 1;
            info.pPushConstantRanges = &range;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &probe.pipelineLayout), "RAW image probe layout");
        }
        if (!probe.pipeline) probe.pipeline = createComputeProgram(
            kRawImageProbeSpirv.data(), kRawImageProbeSpirv.size(), nullptr, probe.pipelineLayout);
        if (!probe.buffer) makeBuffer(kRawImageProbeCount * sizeof(uint32_t), VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
            VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
            probe.buffer, probe.memory, &probe.mapped);
        if (!probe.pool) {
            const std::array<VkDescriptorPoolSize, 2> sizes{{
                {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1}, {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1}}};
            VkDescriptorPoolCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            info.maxSets = 1;
            info.poolSizeCount = sizes.size();
            info.pPoolSizes = sizes.data();
            require(vkCreateDescriptorPool(device_, &info, nullptr, &probe.pool), "RAW image probe pool");
        }
        if (!probe.descriptor) {
            VkDescriptorSetAllocateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            info.descriptorPool = probe.pool;
            info.descriptorSetCount = 1;
            info.pSetLayouts = &probe.descriptorLayout;
            require(vkAllocateDescriptorSets(device_, &info, &probe.descriptor), "RAW image probe set");
        }
        if (!probe.command) {
            VkCommandBufferAllocateInfo info{VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO};
            info.commandPool = commandPool_;
            info.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY;
            info.commandBufferCount = 1;
            require(vkAllocateCommandBuffers(device_, &info, &probe.command), "RAW image probe commands");
        }
        if (!probe.fence) {
            VkFenceCreateInfo info{VK_STRUCTURE_TYPE_FENCE_CREATE_INFO};
            require(vkCreateFence(device_, &info, nullptr, &probe.fence), "RAW image probe fence");
        }
    }

    void validateRawImage(JNIEnv* environment, jobject planeObject, const RawParameters& raw,
                          Frame& frame, const std::array<uint64_t, 12>& layout)
    {
        if (validatedRawImageLayout_ != layout) {
            resetRawImageValidation();
            validatedRawImageLayout_ = layout;
        }
        if (std::find(validatedRawImages_.begin(), validatedRawImages_.end(), frame.retainedHardwareBuffer) !=
            validatedRawImages_.end()) return;
        const auto* plane = static_cast<const uint8_t*>(environment->GetDirectBufferAddress(planeObject));
        const jlong capacity = environment->GetDirectBufferCapacity(planeObject);
        const int width = raw.dimensions[0], height = raw.dimensions[1], stride = raw.layoutInfo[0];
        if (!plane || capacity < static_cast<int64_t>(stride) * (height - 1) + int64_t(width) * 2)
            throw CameraRawLayoutError("RAW image probe has no complete CPU plane");
        prepareRawImageProbe();
        auto& probe = rawImageProbe_;
        VkDescriptorImageInfo image{rawIntegerSampler_, frame.importedImageView, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkDescriptorBufferInfo buffer{probe.buffer, 0, kRawImageProbeCount * sizeof(uint32_t)};
        std::array<VkWriteDescriptorSet, 2> writes{};
        for (uint32_t index = 0; index < writes.size(); ++index) {
            writes[index].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            writes[index].dstSet = probe.descriptor;
            writes[index].dstBinding = index;
            writes[index].descriptorCount = 1;
        }
        writes[0].descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        writes[0].pImageInfo = &image;
        writes[1].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        writes[1].pBufferInfo = &buffer;
        vkUpdateDescriptorSets(device_, writes.size(), writes.data(), 0, nullptr);
        require(vkResetCommandBuffer(probe.command, 0), "Reset RAW image probe");
        VkCommandBufferBeginInfo begin{VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        require(vkBeginCommandBuffer(probe.command, &begin), "Begin RAW image probe");
        acquireRawForCompute(probe.command, frame);
        vkCmdBindPipeline(probe.command, VK_PIPELINE_BIND_POINT_COMPUTE, probe.pipeline);
        vkCmdBindDescriptorSets(probe.command, VK_PIPELINE_BIND_POINT_COMPUTE, probe.pipelineLayout,
            0, 1, &probe.descriptor, 0, nullptr);
        vkCmdPushConstants(probe.command, probe.pipelineLayout, VK_SHADER_STAGE_COMPUTE_BIT,
            0, 2 * sizeof(int32_t), raw.dimensions);
        vkCmdDispatch(probe.command, (kRawImageProbeCount + 31) / 32, 1, 1);
        releaseRawFromCompute(probe.command, frame);
        VkMemoryBarrier readable{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        readable.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        readable.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
        vkCmdPipelineBarrier(probe.command, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_HOST_BIT, 0, 1, &readable, 0, nullptr, 0, nullptr);
        require(vkEndCommandBuffer(probe.command), "End RAW image probe");
        require(vkResetFences(device_, 1, &probe.fence), "Reset RAW image probe fence");
        VkSubmitInfo submit{VK_STRUCTURE_TYPE_SUBMIT_INFO};
        submit.commandBufferCount = 1;
        submit.pCommandBuffers = &probe.command;
        {
            std::lock_guard<std::recursive_mutex> lock(queueMutex_);
            require(vkQueueSubmit(queue_, 1, &submit, probe.fence), "Submit RAW image probe");
        }
        require(vkWaitForFences(device_, 1, &probe.fence, VK_TRUE, UINT64_MAX), "Read RAW image probe");
        const auto* samples = static_cast<const uint32_t*>(probe.mapped);
        std::array<uint32_t, 16> low{}, high{};
        low.fill(UINT32_MAX);
        for (uint32_t index = 0; index < kRawImageProbeCount; ++index) {
            const int cell = index / 16, offset = index % 16;
            const int x = std::min(width - 1, ((std::max(width - 4, 0) * (cell % 9) / 8) & ~1) + offset % 4);
            const int y = std::min(height - 1, ((std::max(height - 4, 0) * (cell / 9) / 4) & ~1) + offset / 4);
            const auto* address = plane + size_t(y) * stride + size_t(x) * 2;
            const uint32_t expected = uint32_t(address[0]) | (uint32_t(address[1]) << 8);
            if (samples[index] != expected)
                throw CameraRawLayoutError("Vulkan RAW image differs from CPU plane at " + std::to_string(x) + "," +
                    std::to_string(y) + " expected=" + std::to_string(expected) + " actual=" + std::to_string(samples[index]));
            low[offset] = std::min(low[offset], expected);
            high[offset] = std::max(high[offset], expected);
        }
        // Uniform frames cannot establish that the driver uses the correct row layout.
        bool spatialDetail = false;
        for (size_t phase = 0; phase < low.size(); ++phase) spatialDetail |= high[phase] - low[phase] > 8;
        if (spatialDetail) {
            if (validatedRawImages_.size() >= 16) resetRawImageValidation();
            AHardwareBuffer_acquire(frame.retainedHardwareBuffer);
            validatedRawImages_.push_back(frame.retainedHardwareBuffer);
        }
    }


    // ----- ISP viewfinder: the camera's processed stream as the preview source -----

    struct IspParameters {
        int32_t source[4];
        float exposure[4];
        int32_t planes[3][4];
        float curve[256 * 4];
    };
    static_assert(sizeof(IspParameters) == kIspParametersSize, "ISP parameters must match the shader layout");

    struct IspFormatKey {
        VkFormat format = VK_FORMAT_UNDEFINED;
        uint64_t externalFormat = 0;
        VkSamplerYcbcrModelConversion model = VK_SAMPLER_YCBCR_MODEL_CONVERSION_RGB_IDENTITY;
        VkSamplerYcbcrRange range = VK_SAMPLER_YCBCR_RANGE_ITU_FULL;
        VkComponentMapping components{};
        VkChromaLocation xChroma = VK_CHROMA_LOCATION_COSITED_EVEN;
        VkChromaLocation yChroma = VK_CHROMA_LOCATION_COSITED_EVEN;
        VkFormatFeatureFlags features = 0;

        bool operator==(const IspFormatKey& other) const
        {
            return format == other.format && externalFormat == other.externalFormat && model == other.model &&
                range == other.range && components.r == other.components.r && components.g == other.components.g &&
                components.b == other.components.b && components.a == other.components.a &&
                xChroma == other.xChroma && yChroma == other.yChroma && features == other.features;
        }
    };

    static IspFormatKey ispFormatKey(const VkAndroidHardwareBufferFormatPropertiesANDROID& properties)
    {
        IspFormatKey key;
        key.format = properties.format;
        key.externalFormat = properties.externalFormat;
        key.model = properties.suggestedYcbcrModel;
        key.range = properties.suggestedYcbcrRange;
        key.components = properties.samplerYcbcrConversionComponents;
        key.xChroma = properties.suggestedXChromaOffset;
        key.yChroma = properties.suggestedYChromaOffset;
        key.features = properties.formatFeatures;
        return key;
    }

    // Flag bits in IspParameters::source[2]: 1 full range, 2 driver converted, 4 range from the buffer.
    static constexpr int32_t kIspFullRange = 1;
    static constexpr int32_t kIspDriverRgb = 2;
    static constexpr int32_t kIspRangeFromBuffer = 4;
    // 16-bit samples with ten significant bits, and the BT.2020 HLG encoding of 10-bit camera frames.
    static constexpr int32_t kIspSixteenBit = 8;
    static constexpr int32_t kIspHlg = 16;
    static constexpr int32_t kIspBt2020 = 32;

    // The shadow pass finishes ISP frames with the shared RAW color program, which must not
    // apply the sensor matrix, white balance, lens shading or DCP a second time.
    // Sensor noise profile for pictures that already contain the lens profile's digital gain.
    struct GainedNoise {
        float scale;
        float offset;
    };

    static GainedNoise gainedNoise(const float* color)
    {
        const float gain = color[15] > 0.0f ? color[15] : 1.0f;
        return {color[29] * gain, color[30] * gain * gain};
    }

    static void neutralizeRawColor(void* mapped)
    {
        auto* bytes = static_cast<uint8_t*>(mapped);
        const float identity[16] = {1.0f, 1.0f, 1.0f, 0.0f, 1.0f, 0.0f, 0.0f, 0.0f,
            0.0f, 1.0f, 0.0f, 0.0f, 0.0f, 0.0f, 1.0f, 0.0f};
        // The last value is the digital gain, which the camera preview receives through its own exposure.
        std::memcpy(bytes, identity, sizeof(identity) - sizeof(float));
        const float zero = 0.0f;
        std::memcpy(bytes + 92, &zero, sizeof(zero));
        std::memcpy(bytes + 96, &zero, sizeof(zero));
        // ISP-originated preview already has its own AWB; never apply the RAW creative shift there.
        const float identityShift[4] = {1.0f, 1.0f, 1.0f, 0.0f};
        std::memcpy(bytes + kRawColorWbShiftOffset, identityShift, sizeof(identityShift));
    }

    void ensureIspPool()
    {
        if (isp_.pool) return;
        const uint32_t sets = 2 * kFramesInFlight + 2;
        const std::array<VkDescriptorPoolSize, 4> sizes{{
            // A multi-planar sampler conversion can consume several descriptors per binding.
            {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 3 * sets},
            {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 2 * sets},
            {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 3 * sets},
            {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, sets}}};
        VkDescriptorPoolCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
        info.maxSets = sets;
        info.poolSizeCount = static_cast<uint32_t>(sizes.size());
        info.pPoolSizes = sizes.data();
        require(vkCreateDescriptorPool(device_, &info, nullptr, &isp_.pool), "ISP viewfinder descriptor pool");
    }

    VkDescriptorSetLayout createIspLayout(const VkSampler* immutableSampler)
    {
        const std::array<VkDescriptorSetLayoutBinding, 6> bindings{{
            {0, immutableSampler ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER : VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1,
             VK_SHADER_STAGE_COMPUTE_BIT, immutableSampler},
            {1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            {11, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}}};
        VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
        info.bindingCount = static_cast<uint32_t>(bindings.size());
        info.pBindings = bindings.data();
        VkDescriptorSetLayout layout = VK_NULL_HANDLE;
        require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &layout), "ISP viewfinder descriptor layout");
        return layout;
    }

    VkPipelineLayout createIspPipelineLayout(VkDescriptorSetLayout descriptorLayout)
    {
        VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, 6 * sizeof(uint32_t)};
        VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
        info.setLayoutCount = 1;
        info.pSetLayouts = &descriptorLayout;
        info.pushConstantRangeCount = 1;
        info.pPushConstantRanges = &range;
        VkPipelineLayout layout = VK_NULL_HANDLE;
        require(vkCreatePipelineLayout(device_, &info, nullptr, &layout), "ISP viewfinder pipeline layout");
        return layout;
    }

    void prepareIspBufferPipelines()
    {
        ensureIspPool();
        if (!isp_.bufferLayout) isp_.bufferLayout = createIspLayout(nullptr);
        if (!isp_.bufferPipelineLayout) isp_.bufferPipelineLayout = createIspPipelineLayout(isp_.bufferLayout);
        if (!isp_.bufferPipeline) isp_.bufferPipeline = createComputeProgram(
            kIspPreviewBufferSpirv.data(), kIspPreviewBufferSpirv.size(), nullptr, isp_.bufferPipelineLayout);
        if (!isp_.bufferMeterPipeline) isp_.bufferMeterPipeline = createComputeProgram(
            kIspMeterBufferSpirv.data(), kIspMeterBufferSpirv.size(), nullptr, isp_.bufferPipelineLayout);
    }

    void prepareIspPipelines()
    {
        prepareIspBufferPipelines();
        if (!ispImageSupported_) return;
        // Compile the sampler conversion programs against the camera's usual YUV layout before the first frame.
        AHardwareBuffer_Desc description{};
        description.width = 64;
        description.height = 64;
        description.layers = 1;
        description.format = AHARDWAREBUFFER_FORMAT_Y8Cb8Cr8_420;
        description.usage = AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE | AHARDWAREBUFFER_USAGE_CPU_READ_OFTEN;
        AHardwareBuffer* probe = nullptr;
        if (AHardwareBuffer_allocate(&description, &probe) != 0 || probe == nullptr) {
            recordNativeDiagnostic(ANDROID_LOG_WARN, "IspViewfinder", "YUV probe allocation failed; conversion programs compile on first use");
            return;
        }
        try {
            VkAndroidHardwareBufferFormatPropertiesANDROID formatProperties{
                VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_FORMAT_PROPERTIES_ANDROID};
            VkAndroidHardwareBufferPropertiesANDROID properties{
                VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID};
            properties.pNext = &formatProperties;
            require(getAhbProperties_(device_, probe, &properties), "vkGetAndroidHardwareBufferPropertiesANDROID for the YUV probe");
            ensureIspConversion(formatProperties);
        } catch (const std::exception& error) {
            recordNativeDiagnostic(ANDROID_LOG_WARN, "IspViewfinder", "YUV probe conversion unavailable: %s", error.what());
        }
        AHardwareBuffer_release(probe);
    }

    void destroyIspImageResources()
    {
        // Image views created with the old conversion go first; the caller has already waited for the device.
        for (auto& frame : frames_) releaseIspImage(frame);
        if (isp_.imagePipeline) vkDestroyPipeline(device_, isp_.imagePipeline, nullptr);
        if (isp_.imageMeterPipeline) vkDestroyPipeline(device_, isp_.imageMeterPipeline, nullptr);
        if (isp_.imagePipelineLayout) vkDestroyPipelineLayout(device_, isp_.imagePipelineLayout, nullptr);
        if (isp_.imageLayout) vkDestroyDescriptorSetLayout(device_, isp_.imageLayout, nullptr);
        if (isp_.sampler) vkDestroySampler(device_, isp_.sampler, nullptr);
        if (isp_.conversion) vkDestroySamplerYcbcrConversion(device_, isp_.conversion, nullptr);
        isp_.imagePipeline = VK_NULL_HANDLE;
        isp_.imageMeterPipeline = VK_NULL_HANDLE;
        isp_.imagePipelineLayout = VK_NULL_HANDLE;
        isp_.imageLayout = VK_NULL_HANDLE;
        isp_.sampler = VK_NULL_HANDLE;
        isp_.conversion = VK_NULL_HANDLE;
        isp_.hasConversion = false;
        // Sets of the old image layout are incompatible; the buffer sets are reallocated with them.
        if (isp_.pool) vkResetDescriptorPool(device_, isp_.pool, 0);
        for (auto& frame : frames_) {
            frame.ispImageDescriptor = VK_NULL_HANDLE;
            frame.ispBufferDescriptor = VK_NULL_HANDLE;
        }
    }

    void destroyIspResources()
    {
        destroyIspImageResources();
        if (isp_.bufferPipeline) vkDestroyPipeline(device_, isp_.bufferPipeline, nullptr);
        if (isp_.bufferMeterPipeline) vkDestroyPipeline(device_, isp_.bufferMeterPipeline, nullptr);
        if (isp_.bufferPipelineLayout) vkDestroyPipelineLayout(device_, isp_.bufferPipelineLayout, nullptr);
        if (isp_.bufferLayout) vkDestroyDescriptorSetLayout(device_, isp_.bufferLayout, nullptr);
        if (isp_.pool) vkDestroyDescriptorPool(device_, isp_.pool, nullptr);
        isp_ = {};
    }

    void ensureIspConversion(const VkAndroidHardwareBufferFormatPropertiesANDROID& properties)
    {
        const IspFormatKey key = ispFormatKey(properties);
        if (isp_.hasConversion && key == isp_.key) return;
        if ((properties.formatFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT) == 0)
            ispImportFailure("buffer format cannot be sampled");
        require(vkDeviceWaitIdle(device_), "vkDeviceWaitIdle before replacing the ISP sampler conversion");
        destroyIspImageResources();
        ensureIspPool();
        VkExternalFormatANDROID external{VK_STRUCTURE_TYPE_EXTERNAL_FORMAT_ANDROID};
        external.externalFormat = properties.externalFormat;
        VkSamplerYcbcrConversionCreateInfo info{VK_STRUCTURE_TYPE_SAMPLER_YCBCR_CONVERSION_CREATE_INFO};
        if (properties.format == VK_FORMAT_UNDEFINED) info.pNext = &external;
        info.format = properties.format;
        info.ycbcrRange = properties.suggestedYcbcrRange;
        info.components = properties.samplerYcbcrConversionComponents;
        info.xChromaOffset = properties.suggestedXChromaOffset;
        info.yChromaOffset = properties.suggestedYChromaOffset;
        info.chromaFilter = (properties.formatFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_YCBCR_CONVERSION_LINEAR_FILTER_BIT)
            ? VK_FILTER_LINEAR : VK_FILTER_NEAREST;
        info.forceExplicitReconstruction = VK_FALSE;
        bool driverConverted = false;
#if !defined(NDEBUG)
        char modelOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.isp_driver_rgb", modelOverride);
        driverConverted = modelOverride[0] == '1';
#endif
        // The identity model returns the stored Y, Cb and Cr so the shader applies the camera's full-range matrix.
        info.ycbcrModel = driverConverted ? properties.suggestedYcbcrModel : VK_SAMPLER_YCBCR_MODEL_CONVERSION_RGB_IDENTITY;
        VkResult created = vkCreateSamplerYcbcrConversion(device_, &info, nullptr, &isp_.conversion);
        if (created != VK_SUCCESS && !driverConverted) {
            driverConverted = true;
            info.ycbcrModel = properties.suggestedYcbcrModel;
            created = vkCreateSamplerYcbcrConversion(device_, &info, nullptr, &isp_.conversion);
        }
        require(created, "vkCreateSamplerYcbcrConversion");
        isp_.driverConverted = driverConverted;
        VkSamplerYcbcrConversionInfo conversionInfo{VK_STRUCTURE_TYPE_SAMPLER_YCBCR_CONVERSION_INFO};
        conversionInfo.conversion = isp_.conversion;
        const bool linear = (properties.formatFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) != 0;
        const bool separate = (properties.formatFeatures &
            VK_FORMAT_FEATURE_SAMPLED_IMAGE_YCBCR_CONVERSION_SEPARATE_RECONSTRUCTION_FILTER_BIT) != 0;
        const VkFilter filter = separate ? (linear ? VK_FILTER_LINEAR : VK_FILTER_NEAREST) : info.chromaFilter;
        VkSamplerCreateInfo samplerInfo{VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO};
        samplerInfo.pNext = &conversionInfo;
        samplerInfo.magFilter = filter;
        samplerInfo.minFilter = filter;
        samplerInfo.mipmapMode = VK_SAMPLER_MIPMAP_MODE_NEAREST;
        samplerInfo.addressModeU = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        samplerInfo.addressModeV = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        samplerInfo.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
        samplerInfo.maxLod = 0.0f;
        require(vkCreateSampler(device_, &samplerInfo, nullptr, &isp_.sampler), "vkCreateSampler for the ISP viewfinder");
        isp_.imageLayout = createIspLayout(&isp_.sampler);
        isp_.imagePipelineLayout = createIspPipelineLayout(isp_.imageLayout);
        isp_.imagePipeline = createComputeProgram(
            kIspPreviewImageSpirv.data(), kIspPreviewImageSpirv.size(), nullptr, isp_.imagePipelineLayout);
        isp_.imageMeterPipeline = createComputeProgram(
            kIspMeterImageSpirv.data(), kIspMeterImageSpirv.size(), nullptr, isp_.imagePipelineLayout);
        isp_.key = key;
        isp_.hasConversion = true;
        recordNativeDiagnostic(ANDROID_LOG_INFO, "IspViewfinder",
            "Sampler conversion ready: format=%d external=%llu model=%d range=%d features=0x%x chroma=%d/%d filter=%d shaderMatrix=%d",
            static_cast<int>(properties.format), static_cast<unsigned long long>(properties.externalFormat),
            static_cast<int>(info.ycbcrModel), static_cast<int>(info.ycbcrRange),
            static_cast<unsigned>(properties.formatFeatures), static_cast<int>(info.xChromaOffset),
            static_cast<int>(info.yChromaOffset), static_cast<int>(filter), driverConverted ? 0 : 1);
    }

    [[noreturn]] void ispImportFailure(const char* detail)
    {
        recordNativeDiagnostic(ANDROID_LOG_WARN, "IspViewfinder", "Hardware image import: %s", detail);
        throw std::runtime_error("ISP viewfinder image cannot be imported");
    }

    void releaseIspImage(Frame& frame)
    {
        if (frame.ispImageView != VK_NULL_HANDLE) vkDestroyImageView(device_, frame.ispImageView, nullptr);
        if (frame.ispImage != VK_NULL_HANDLE) vkDestroyImage(device_, frame.ispImage, nullptr);
        if (frame.ispImageMemory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.ispImageMemory, nullptr);
        if (frame.ispRetainedBuffer != nullptr) AHardwareBuffer_release(frame.ispRetainedBuffer);
        frame.ispImageView = VK_NULL_HANDLE;
        frame.ispImage = VK_NULL_HANDLE;
        frame.ispImageMemory = VK_NULL_HANDLE;
        frame.ispRetainedBuffer = nullptr;
        frame.ispImageInput = false;
    }

    void destroyIspPlanes(Frame& frame)
    {
        if (frame.ispPlanesMapped != nullptr) vkUnmapMemory(device_, frame.ispPlanesMemory);
        if (frame.ispPlanes != VK_NULL_HANDLE) vkDestroyBuffer(device_, frame.ispPlanes, nullptr);
        if (frame.ispPlanesMemory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.ispPlanesMemory, nullptr);
        frame.ispPlanes = VK_NULL_HANDLE;
        frame.ispPlanesMemory = VK_NULL_HANDLE;
        frame.ispPlanesMapped = nullptr;
        frame.ispPlanesCapacity = 0;
    }

    void ensureIspDescriptorSets(Frame& frame)
    {
        ensureIspPool();
        const auto allocate = [&](VkDescriptorSetLayout layout, VkDescriptorSet& set) {
            if (set != VK_NULL_HANDLE || layout == VK_NULL_HANDLE) return;
            VkDescriptorSetAllocateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            info.descriptorPool = isp_.pool;
            info.descriptorSetCount = 1;
            info.pSetLayouts = &layout;
            require(vkAllocateDescriptorSets(device_, &info, &set), "ISP viewfinder descriptor set");
        };
        allocate(isp_.bufferLayout, frame.ispBufferDescriptor);
        allocate(isp_.imageLayout, frame.ispImageDescriptor);
    }

    VkDescriptorSet& ispDescriptor(Frame& frame)
    {
        return frame.ispImageInput ? frame.ispImageDescriptor : frame.ispBufferDescriptor;
    }

    VkPipelineLayout ispPipelineLayout(const Frame& frame) const
    {
        return frame.ispImageInput ? isp_.imagePipelineLayout : isp_.bufferPipelineLayout;
    }

    void importIspImage(JNIEnv* environment, jobject hardwareBufferObject, Frame& frame)
    {
        AHardwareBuffer* hardwareBuffer = AHardwareBuffer_fromHardwareBuffer(environment, hardwareBufferObject);
        if (hardwareBuffer == nullptr) ispImportFailure("HardwareBuffer is inaccessible");
        AHardwareBuffer_Desc description{};
        AHardwareBuffer_describe(hardwareBuffer, &description);
        if (description.layers != 1 || description.width == 0 || description.height == 0)
            ispImportFailure("HardwareBuffer is not a single two-dimensional image");
        VkAndroidHardwareBufferFormatPropertiesANDROID formatProperties{
            VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_FORMAT_PROPERTIES_ANDROID};
        VkAndroidHardwareBufferPropertiesANDROID properties{
            VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID};
        properties.pNext = &formatProperties;
        require(getAhbProperties_(device_, hardwareBuffer, &properties),
                "vkGetAndroidHardwareBufferPropertiesANDROID for the ISP viewfinder");
        if (properties.memoryTypeBits == 0)
            ispImportFailure("HardwareBuffer has no compatible Vulkan memory type");
        ensureIspConversion(formatProperties);
        ensureIspDescriptorSets(frame);

        VkExternalFormatANDROID externalFormat{VK_STRUCTURE_TYPE_EXTERNAL_FORMAT_ANDROID};
        externalFormat.externalFormat = formatProperties.externalFormat;
        VkExternalMemoryImageCreateInfo externalCreate{VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_IMAGE_CREATE_INFO};
        externalCreate.handleTypes = VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID;
        if (formatProperties.format == VK_FORMAT_UNDEFINED) externalCreate.pNext = &externalFormat;
        VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
        imageInfo.pNext = &externalCreate;
        imageInfo.imageType = VK_IMAGE_TYPE_2D;
        imageInfo.format = formatProperties.format;
        imageInfo.extent = {description.width, description.height, 1};
        imageInfo.mipLevels = 1;
        imageInfo.arrayLayers = 1;
        imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
        imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
        imageInfo.usage = VK_IMAGE_USAGE_SAMPLED_BIT;
        imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
        imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        require(vkCreateImage(device_, &imageInfo, nullptr, &frame.ispImage), "vkCreateImage for the ISP viewfinder");

        VkMemoryDedicatedAllocateInfo dedicated{VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO};
        dedicated.image = frame.ispImage;
        VkImportAndroidHardwareBufferInfoANDROID importInfo{VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID};
        importInfo.pNext = &dedicated;
        importInfo.buffer = hardwareBuffer;
        VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        allocation.pNext = &importInfo;
        allocation.allocationSize = properties.allocationSize;
        allocation.memoryTypeIndex = memoryType(properties.memoryTypeBits, 0);
        require(vkAllocateMemory(device_, &allocation, nullptr, &frame.ispImageMemory), "vkAllocateMemory for the ISP viewfinder");
        require(vkBindImageMemory(device_, frame.ispImage, frame.ispImageMemory, 0), "vkBindImageMemory for the ISP viewfinder");

        VkSamplerYcbcrConversionInfo conversionInfo{VK_STRUCTURE_TYPE_SAMPLER_YCBCR_CONVERSION_INFO};
        conversionInfo.conversion = isp_.conversion;
        VkImageViewCreateInfo viewInfo{VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
        viewInfo.pNext = &conversionInfo;
        viewInfo.image = frame.ispImage;
        viewInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
        viewInfo.format = formatProperties.format;
        viewInfo.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        viewInfo.subresourceRange.levelCount = 1;
        viewInfo.subresourceRange.layerCount = 1;
        require(vkCreateImageView(device_, &viewInfo, nullptr, &frame.ispImageView), "vkCreateImageView for the ISP viewfinder");
        AHardwareBuffer_acquire(hardwareBuffer);
        frame.ispRetainedBuffer = hardwareBuffer;

        VkDescriptorImageInfo image{VK_NULL_HANDLE, frame.ispImageView, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
        write.dstSet = frame.ispImageDescriptor;
        write.dstBinding = 0;
        write.descriptorCount = 1;
        write.descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        write.pImageInfo = &image;
        vkUpdateDescriptorSets(device_, 1, &write, 0, nullptr);
        frame.ispImageInput = true;
    }

    void uploadIspPlanes(JNIEnv* environment, jobject planesObject, const IspParameters& parameters, Frame& frame)
    {
        const auto* address = static_cast<const std::byte*>(environment->GetDirectBufferAddress(planesObject));
        const jlong capacity = environment->GetDirectBufferCapacity(planesObject);
        if (address == nullptr || capacity <= 0)
            throw std::runtime_error("ISP viewfinder frame is invalid");
        const int64_t width = parameters.source[0];
        const int64_t height = parameters.source[1];
        for (int index = 0; index < 3; ++index) {
            const int32_t* plane = parameters.planes[index];
            const int64_t planeWidth = index == 0 ? width : std::max<int64_t>(width / 2, 1);
            const int64_t planeHeight = index == 0 ? height : std::max<int64_t>(height / 2, 1);
            const int64_t sampleBytes = (parameters.source[2] & kIspSixteenBit) != 0 ? 2 : 1;
            const int64_t end = int64_t(plane[0]) + (planeHeight - 1) * int64_t(plane[1]) + (planeWidth - 1) * int64_t(plane[2]) + sampleBytes;
            if (plane[0] < 0 || plane[1] <= 0 || plane[2] <= 0 || end > capacity)
                throw std::runtime_error("ISP viewfinder frame is invalid");
        }
        const VkDeviceSize bytes = (static_cast<VkDeviceSize>(capacity) + 3u) & ~VkDeviceSize{3u};
        if (bytes > physicalProperties_.limits.maxStorageBufferRange)
            throw std::runtime_error("ISP viewfinder frame is invalid");
        if (frame.ispPlanes == VK_NULL_HANDLE || frame.ispPlanesCapacity < bytes) {
            destroyIspPlanes(frame);
            frame.ispPlanesCoherent = (makeBuffer(bytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT, frame.ispPlanes, frame.ispPlanesMemory,
                &frame.ispPlanesMapped) & VK_MEMORY_PROPERTY_HOST_COHERENT_BIT) != 0;
            frame.ispPlanesCapacity = bytes;
        }
        std::memcpy(frame.ispPlanesMapped, address, static_cast<size_t>(capacity));
        if (bytes != static_cast<VkDeviceSize>(capacity)) {
            std::memset(static_cast<std::byte*>(frame.ispPlanesMapped) + capacity, 0, static_cast<size_t>(bytes - capacity));
        }
        if (!frame.ispPlanesCoherent) {
            VkMappedMemoryRange flush{VK_STRUCTURE_TYPE_MAPPED_MEMORY_RANGE};
            flush.memory = frame.ispPlanesMemory;
            flush.offset = 0;
            flush.size = VK_WHOLE_SIZE;
            require(vkFlushMappedMemoryRanges(device_, 1, &flush), "vkFlushMappedMemoryRanges for ISP viewfinder planes");
        }
    }

    void prepareIspInput(JNIEnv* environment, jobject hardwareBufferObject, jobject planesObject,
                         jobject parametersObject, Frame& frame)
    {
        void* address = environment->GetDirectBufferAddress(parametersObject);
        const jlong capacity = environment->GetDirectBufferCapacity(parametersObject);
        if (address == nullptr || capacity < static_cast<jlong>(kIspParametersSize))
            throw std::runtime_error("ISP viewfinder frame is invalid");
        IspParameters parameters{};
        std::memcpy(&parameters, address, sizeof(parameters));
        if (parameters.source[0] <= 0 || parameters.source[1] <= 0 || parameters.source[0] > 16384 || parameters.source[1] > 16384)
            throw std::runtime_error("ISP viewfinder frame is invalid");
        if (!std::isfinite(parameters.exposure[0]) || parameters.exposure[0] <= 0.0f)
            throw std::runtime_error("ISP viewfinder frame is invalid");
        for (float value : parameters.curve) {
            if (!std::isfinite(value) || value < 0.0f) throw std::runtime_error("ISP viewfinder frame is invalid");
        }
        if (frame.ispUniform == VK_NULL_HANDLE) {
            makeBuffer(kIspParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                frame.ispUniform, frame.ispUniformMemory, &frame.ispMapped);
        }
        bool tryImage = hardwareBufferObject != nullptr && ispImageSupported_ && !isp_.imageRejected;
#if !defined(NDEBUG)
        char inputOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.isp_input", inputOverride);
        if (inputOverride[0] == '0') tryImage = false;
#endif
        frame.ispImageInput = false;
        if (tryImage) {
            try {
                importIspImage(environment, hardwareBufferObject, frame);
            } catch (const std::exception& error) {
                releaseIspImage(frame);
                if (planesObject == nullptr) throw;
                isp_.imageRejected = true;
                recordNativeDiagnostic(ANDROID_LOG_WARN, "IspViewfinder",
                    "Hardware image import rejected, copying planes instead: %s", error.what());
            }
        }
        if (!frame.ispImageInput) {
            if (planesObject == nullptr)
                throw std::runtime_error("ISP viewfinder frame has no usable image data");
            prepareIspBufferPipelines();
            ensureIspDescriptorSets(frame);
            uploadIspPlanes(environment, planesObject, parameters, frame);
        } else {
            if (isp_.driverConverted) parameters.source[2] |= kIspDriverRgb;
            if ((parameters.source[2] & kIspRangeFromBuffer) != 0) {
                if (isp_.key.range == VK_SAMPLER_YCBCR_RANGE_ITU_FULL) parameters.source[2] |= kIspFullRange;
                else parameters.source[2] &= ~kIspFullRange;
            }
        }
        parameters.source[3] = frame.ispImageInput ? 1 : 0;
        std::memcpy(frame.ispMapped, &parameters, sizeof(parameters));
        if (!isp_.reportedInput) {
            recordNativeDiagnostic(ANDROID_LOG_INFO, "IspViewfinder", "Live ISP input: %s %dx%d flags=%d",
                frame.ispImageInput ? "hardware image" : "copied planes", parameters.source[0], parameters.source[1],
                parameters.source[2]);
            isp_.reportedInput = true;
        }
    }

    void updateIspDescriptors(Frame& frame)
    {
        ensureIspDescriptorSets(frame);
        VkDescriptorSet set = ispDescriptor(frame);
        if (set == VK_NULL_HANDLE) ispImportFailure("descriptor sets are unavailable");
        const VkImageView output = frame.shadowStrength > 0.001f ? frame.shadows.source.view : frame.processingView;
        VkDescriptorBufferInfo planes{frame.ispPlanes, 0, VK_WHOLE_SIZE};
        VkDescriptorBufferInfo parameters{frame.ispUniform, 0, kIspParametersSize};
        VkDescriptorImageInfo storage{VK_NULL_HANDLE, output, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorBufferInfo color{frame.spektraUniform, 0, kRawColorParametersSize};
        VkDescriptorBufferInfo geometry{frame.geometryUniform, 0, kGeometryParametersSize};
        VkDescriptorBufferInfo meter{frame.meterPixels, 0, kMeterPixelsSize};
        std::array<VkWriteDescriptorSet, 6> writes{};
        uint32_t count = 0;
        const auto add = [&](uint32_t binding, VkDescriptorType type, const VkDescriptorBufferInfo* buffer,
                             const VkDescriptorImageInfo* image) {
            auto& write = writes[count++];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = set;
            write.dstBinding = binding;
            write.descriptorCount = 1;
            write.descriptorType = type;
            write.pBufferInfo = buffer;
            write.pImageInfo = image;
        };
        if (!frame.ispImageInput) add(0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &planes, nullptr);
        add(1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &parameters, nullptr);
        add(2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, nullptr, &storage);
        add(3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &color, nullptr);
        add(6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &geometry, nullptr);
        if (frame.meterPixels != VK_NULL_HANDLE) add(11, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &meter, nullptr);
        vkUpdateDescriptorSets(device_, count, writes.data(), 0, nullptr);
    }

    // The shadow pass copies shared bindings from the compute set, so every binding must reference a live resource.
    void updateIspComputeDescriptors(Frame& frame)
    {
        const VkImageView output = frame.shadowStrength > 0.001f ? frame.shadows.source.view : frame.processingView;
        VkDescriptorBufferInfo placeholder{frame.lensShadingBuffer, 0, frame.lensShadingCapacity};
        VkDescriptorBufferInfo rawUniform{frame.rawUniform, 0, kRawParametersSize};
        VkDescriptorImageInfo storage{VK_NULL_HANDLE, output, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorBufferInfo color{frame.spektraUniform, 0, kRawColorParametersSize};
        VkDescriptorBufferInfo geometry{frame.geometryUniform, 0, kGeometryParametersSize};
        VkDescriptorImageInfo integerTexture{rawIntegerSampler_, previewFallbackTexture_.view, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkDescriptorImageInfo linearTexture{sampler_, previewFallbackTexture_.view, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        std::array<VkWriteDescriptorSet, 9> writes{};
        uint32_t count = 0;
        const auto add = [&](uint32_t binding, VkDescriptorType type, const VkDescriptorBufferInfo* buffer,
                             const VkDescriptorImageInfo* image) {
            auto& write = writes[count++];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = frame.computeDescriptor;
            write.dstBinding = binding;
            write.descriptorCount = 1;
            write.descriptorType = type;
            write.pBufferInfo = buffer;
            write.pImageInfo = image;
        };
        add(0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &placeholder, nullptr);
        add(1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &rawUniform, nullptr);
        add(2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, nullptr, &storage);
        add(3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &color, nullptr);
        add(4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &placeholder, nullptr);
        add(5, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, nullptr, &integerTexture);
        add(6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &geometry, nullptr);
        add(8, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, nullptr, &linearTexture);
        add(10, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, nullptr, &integerTexture);
        vkUpdateDescriptorSets(device_, count, writes.data(), 0, nullptr);
    }

    void acquireIspForCompute(VkCommandBuffer commandBuffer, const Frame& frame)
    {
        if (frame.ispImageInput) {
            VkImageMemoryBarrier barrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            barrier.srcAccessMask = 0;
            barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            barrier.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
            barrier.newLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_FOREIGN_EXT;
            barrier.dstQueueFamilyIndex = queueFamily_;
            barrier.image = frame.ispImage;
            barrier.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
            barrier.subresourceRange.levelCount = 1;
            barrier.subresourceRange.layerCount = 1;
            vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                0, 0, nullptr, 0, nullptr, 1, &barrier);
            return;
        }
        VkBufferMemoryBarrier barrier{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        barrier.srcAccessMask = VK_ACCESS_HOST_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.buffer = frame.ispPlanes;
        barrier.offset = 0;
        barrier.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_HOST_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            0, 0, nullptr, 1, &barrier, 0, nullptr);
    }

    void releaseIspFromCompute(VkCommandBuffer commandBuffer, const Frame& frame)
    {
        if (!frame.ispImageInput) return;
        VkImageMemoryBarrier barrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        barrier.srcAccessMask = VK_ACCESS_SHADER_READ_BIT;
        barrier.dstAccessMask = 0;
        barrier.oldLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        barrier.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        barrier.srcQueueFamilyIndex = queueFamily_;
        barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_FOREIGN_EXT;
        barrier.image = frame.ispImage;
        barrier.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        barrier.subresourceRange.levelCount = 1;
        barrier.subresourceRange.layerCount = 1;
        vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT,
            0, 0, nullptr, 0, nullptr, 1, &barrier);
    }

    void destroyRawImageProbe()
    {
        resetRawImageValidation();
        auto& probe = rawImageProbe_;
        if (probe.command) vkFreeCommandBuffers(device_, commandPool_, 1, &probe.command);
        if (probe.pipeline) vkDestroyPipeline(device_, probe.pipeline, nullptr);
        if (probe.pool) vkDestroyDescriptorPool(device_, probe.pool, nullptr);
        if (probe.pipelineLayout) vkDestroyPipelineLayout(device_, probe.pipelineLayout, nullptr);
        if (probe.descriptorLayout) vkDestroyDescriptorSetLayout(device_, probe.descriptorLayout, nullptr);
        if (probe.fence) vkDestroyFence(device_, probe.fence, nullptr);
        if (probe.mapped) vkUnmapMemory(device_, probe.memory);
        if (probe.buffer) vkDestroyBuffer(device_, probe.buffer, nullptr);
        if (probe.memory) vkFreeMemory(device_, probe.memory, nullptr);
        probe = {};
    }

    // Copies a camera plane left by importRawBuffer into the frame's GPU buffer. The plane must still be valid.
    void finishPackedRawUpload(Frame& frame)
    {
        const auto upload = frame.pendingRawUpload;
        frame.pendingRawUpload = {};
        if (!upload.source || !frame.packedRawMapped) return;
        std::memcpy(frame.packedRawMapped, upload.source, upload.bytes);
        if (upload.alignedBytes != upload.bytes) {
            std::memset(static_cast<std::byte*>(frame.packedRawMapped) + upload.bytes, 0, upload.alignedBytes - upload.bytes);
        }
        if (!frame.packedRawCoherent) {
            VkMappedMemoryRange flush{
                VK_STRUCTURE_TYPE_MAPPED_MEMORY_RANGE};
            flush.memory = frame.packedRawMemory;
            flush.offset = 0;
            flush.size = VK_WHOLE_SIZE;
            require(vkFlushMappedMemoryRanges(device_, 1, &flush),
                    "vkFlushMappedMemoryRanges for packed RAW upload");
        }
    }

    void importRawBuffer(
        JNIEnv* environment,
        jobject object,
        jobject packedRawBytesObject,
        const RawParameters& parameters,
        Frame& frame,
        RawUploadPool::Lease* rawUpload = nullptr,
        AHardwareBuffer* preparedCells = nullptr,
        bool deferCopy = false)
    {
        if (preparedCells && frame.bayerCells && frame.retainedHardwareBuffer == preparedCells)
            return;
        frame.pendingRawUpload = {};
        releaseImportedBuffer(frame);
        if (packedRawBytesObject != nullptr || rawUpload != nullptr) {
            void* packedAddress = packedRawBytesObject == nullptr
                ? nullptr
                : environment->GetDirectBufferAddress(packedRawBytesObject);
            jlong packedCapacity = packedRawBytesObject == nullptr
                ? -1
                : environment->GetDirectBufferCapacity(packedRawBytesObject);
            if (rawUpload) packedCapacity = static_cast<jlong>(rawUpload->size());
            uint64_t fullRowsBytes =
                static_cast<uint64_t>(parameters.layoutInfo[0]) *
                static_cast<uint64_t>(parameters.dimensions[1]);
            uint64_t finalRowBytes;
            if (parameters.layoutInfo[1] == 1)
                finalRowBytes =
                    ((static_cast<uint64_t>(parameters.dimensions[0]) + 3u) / 4u) * 5u;
            else if (parameters.layoutInfo[1] == 2)
                finalRowBytes =
                    ((static_cast<uint64_t>(parameters.dimensions[0]) + 1u) / 2u) * 3u;
            else
                finalRowBytes = static_cast<uint64_t>(parameters.dimensions[0]) * 2u;
            uint64_t minimumBytes =
                static_cast<uint64_t>(parameters.layoutInfo[0]) *
                    static_cast<uint64_t>(parameters.dimensions[1] - 1) +
                finalRowBytes;
            if (fullRowsBytes == 0 || fullRowsBytes >
                    static_cast<uint64_t>(std::numeric_limits<jlong>::max()) ||
                (packedAddress == nullptr && rawUpload == nullptr) ||
                packedCapacity < static_cast<jlong>(minimumBytes)) {
                throw std::runtime_error(
                    "RAW plane must be a direct ByteBuffer containing its row-stride layout");
            }
            uint64_t alignedBytes = (fullRowsBytes + 3u) & ~uint64_t{3u};
            if (alignedBytes > physicalProperties_.limits.maxStorageBufferRange)
                throw std::runtime_error(
                    "Packed RAW plane exceeds the Vulkan storage buffer range");

            if (rawUpload) {
                frame.rawUpload = rawUploads_->acquire(*rawUpload, device_, minimumBytes, alignedBytes);
                if (!frame.rawUpload) throw std::runtime_error(
                    "RAW plane must be a direct ByteBuffer containing its row-stride layout");
                if (frame.rawUploadGeneration != frame.rawUpload->generation()) {
                    frame.computeDescriptorsDirty = true;
                    frame.rawUploadGeneration = frame.rawUpload->generation();
                }
                if (frame.packedRawBuffer != VK_NULL_HANDLE) destroyPackedRawBuffer(frame);
                frame.rawImportKind = RawImportKind::Buffer;
                return;
            }

            ensurePackedRawBuffer(
                frame, static_cast<VkDeviceSize>(alignedBytes));
            frame.rawUploadGeneration = 0;
            uint64_t copiedBytes = std::min(
                fullRowsBytes, static_cast<uint64_t>(packedCapacity));
            frame.pendingRawUpload = {packedAddress, static_cast<size_t>(copiedBytes), static_cast<size_t>(alignedBytes)};
            if (!deferCopy) finishPackedRawUpload(frame);
            frame.rawImportKind = RawImportKind::Buffer;
            return;
        }

        AHardwareBuffer* hardwareBuffer = preparedCells ? preparedCells :
            AHardwareBuffer_fromHardwareBuffer(environment, object);
        if (hardwareBuffer == nullptr)
            throw std::runtime_error("Unable to access RAW HardwareBuffer");
        AHardwareBuffer_Desc description{};
        AHardwareBuffer_describe(hardwareBuffer, &description);
        VkAndroidHardwareBufferFormatPropertiesANDROID formatProperties{
            VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_FORMAT_PROPERTIES_ANDROID};
        VkAndroidHardwareBufferPropertiesANDROID properties{
            VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID};
        properties.pNext = &formatProperties;
        require(getAhbProperties_(device_, hardwareBuffer, &properties),
                "vkGetAndroidHardwareBufferPropertiesANDROID");

        if (description.format != AHARDWAREBUFFER_FORMAT_BLOB) {
            if (description.height <= 1 || description.layers != 1 || (!preparedCells && (
                description.width !=
                    static_cast<uint32_t>(parameters.dimensions[0]) ||
                description.height !=
                    static_cast<uint32_t>(parameters.dimensions[1])))) {
                throw std::runtime_error(
                    "RAW HardwareBuffer image dimensions do not match Camera2 metadata: format=" +
                    std::to_string(description.format) + " width=" +
                    std::to_string(description.width) + " height=" +
                    std::to_string(description.height) + " layers=" +
                    std::to_string(description.layers));
            }
            const VkFormat expectedFormat = preparedCells ? VK_FORMAT_R16G16B16A16_SFLOAT : VK_FORMAT_R16_UINT;
            if (formatProperties.format != expectedFormat) {
                throw std::runtime_error(
                    "RAW_SENSOR HardwareBuffer does not expose VK_FORMAT_R16_UINT: ahbFormat=" +
                    std::to_string(description.format) + " vkFormat=" +
                    std::to_string(formatProperties.format) + " externalFormat=" +
                    std::to_string(formatProperties.externalFormat));
            }
            VkFormatFeatureFlags requiredFeatures =
                VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT;
            frame.cellLinearSupported = preparedCells &&
                (formatProperties.formatFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) != 0;
            if ((formatProperties.formatFeatures & requiredFeatures) !=
                requiredFeatures) {
                throw std::runtime_error(
                    "RAW_SENSOR R16_UINT HardwareBuffer lacks sampled Vulkan image support: formatFeatures=" +
                    std::to_string(formatProperties.formatFeatures));
            }

            VkExternalMemoryImageCreateInfo externalCreate{
                VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_IMAGE_CREATE_INFO};
            externalCreate.handleTypes =
                VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID;
            VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
            imageInfo.pNext = &externalCreate;
            imageInfo.imageType = VK_IMAGE_TYPE_2D;
            imageInfo.format = expectedFormat;
            imageInfo.extent = {description.width, description.height, 1};
            imageInfo.mipLevels = 1;
            imageInfo.arrayLayers = 1;
            imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
            imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
            imageInfo.usage = VK_IMAGE_USAGE_SAMPLED_BIT;
            imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
            imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            require(vkCreateImage(
                        device_, &imageInfo, nullptr, &frame.importedImage),
                    "vkCreateImage for RAW_SENSOR HardwareBuffer");

            // AHardwareBuffer images obtain allocation requirements from the buffer.
            uint32_t typeBits = properties.memoryTypeBits;
            if (typeBits == 0) {
                throw std::runtime_error(
                    "RAW_SENSOR HardwareBuffer image has no compatible Vulkan memory type");
            }

            VkMemoryDedicatedAllocateInfo dedicated{
                VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO};
            dedicated.image = frame.importedImage;
            VkImportAndroidHardwareBufferInfoANDROID importInfo{
                VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID};
            importInfo.pNext = &dedicated;
            importInfo.buffer = hardwareBuffer;
            VkMemoryAllocateInfo allocation{
                VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
            allocation.pNext = &importInfo;
            allocation.allocationSize = properties.allocationSize;
            allocation.memoryTypeIndex = memoryType(typeBits, 0);
            require(vkAllocateMemory(
                        device_, &allocation, nullptr, &frame.importedMemory),
                    "vkAllocateMemory for RAW_SENSOR HardwareBuffer image");
            require(vkBindImageMemory(
                        device_, frame.importedImage, frame.importedMemory, 0),
                    "vkBindImageMemory for RAW_SENSOR HardwareBuffer");
            frame.importedImageView = createImageView(
                frame.importedImage, expectedFormat);
            frame.computeDescriptorsDirty = true;
            AHardwareBuffer_acquire(hardwareBuffer);
            frame.retainedHardwareBuffer = hardwareBuffer;
            frame.rawImportKind = RawImportKind::Image;
            return;
        }

        throw std::runtime_error(
            "RAW_SENSOR HardwareBuffer is not a two-dimensional R16_UINT image");
    }

    void releaseImportedBuffer(Frame& frame)
    {
        frame.bayerCells = false;
        frame.cellLinearSupported = false;
        frame.rawUpload.reset();
        if (frame.importedImageView != VK_NULL_HANDLE) {
            frame.computeDescriptorsDirty = true;
            vkDestroyImageView(device_, frame.importedImageView, nullptr);
            frame.importedImageView = VK_NULL_HANDLE;
        }
        if (frame.importedImage != VK_NULL_HANDLE) {
            vkDestroyImage(device_, frame.importedImage, nullptr);
            frame.importedImage = VK_NULL_HANDLE;
        }
        if (frame.importedMemory != VK_NULL_HANDLE) {
            vkFreeMemory(device_, frame.importedMemory, nullptr);
            frame.importedMemory = VK_NULL_HANDLE;
        }
        if (frame.retainedHardwareBuffer != nullptr) {
            AHardwareBuffer_release(frame.retainedHardwareBuffer);
            frame.retainedHardwareBuffer = nullptr;
        }
        frame.rawImportKind = RawImportKind::None;
    }

    void ensureSpektraOutput(Frame& frame)
    {
        if (frame.spektraImage != VK_NULL_HANDLE) return;
        PreviewTexture texture;
        try {
            ensurePreviewTexture(texture, processingWidth_, processingHeight_, VK_FORMAT_R16G16B16A16_SFLOAT,
                VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
        } catch (...) {
            destroyPreviewTexture(texture);
            throw;
        }
        frame.spektraImage = texture.image;
        frame.spektraMemory = texture.memory;
        frame.spektraView = texture.view;
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf", "Spektra output allocated: %ux%u",
            processingWidth_, processingHeight_);
    }

    void createProcessingImages(uint32_t width, uint32_t height)
    {
        destroyProcessingImages();
        processingWidth_ = width;
        processingHeight_ = height;
        for (Frame& frame : frames_) {
            VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
            imageInfo.imageType = VK_IMAGE_TYPE_2D;
            imageInfo.format = VK_FORMAT_R16G16B16A16_SFLOAT;
            imageInfo.extent = {width, height, 1};
            imageInfo.mipLevels = 1;
            imageInfo.arrayLayers = 1;
            imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
            imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
            imageInfo.usage =
                VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
            if (rawRenderPass_ != VK_NULL_HANDLE)
                imageInfo.usage |= VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
            imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
            imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            require(vkCreateImage(
                        device_, &imageInfo, nullptr, &frame.processingImage),
                    "vkCreateImage");
            VkMemoryRequirements requirements{};
            vkGetImageMemoryRequirements(
                device_, frame.processingImage, &requirements);
            VkMemoryAllocateInfo allocation{
                VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
            allocation.allocationSize = requirements.size;
            allocation.memoryTypeIndex = memoryType(
                requirements.memoryTypeBits,
                VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            require(vkAllocateMemory(
                        device_, &allocation, nullptr, &frame.processingMemory),
                    "vkAllocateMemory");
            require(vkBindImageMemory(
                        device_, frame.processingImage,
                        frame.processingMemory, 0),
                    "vkBindImageMemory");
            frame.processingView = createImageView(
                frame.processingImage, VK_FORMAT_R16G16B16A16_SFLOAT);
            if (rawRenderPass_ != VK_NULL_HANDLE) {
                VkPhysicalDeviceProperties properties{};
                vkGetPhysicalDeviceProperties(physicalDevice_, &properties);
                if (width <= properties.limits.maxFramebufferWidth && height <= properties.limits.maxFramebufferHeight) {
                    VkFramebufferCreateInfo info{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
                    info.renderPass = rawRenderPass_;
                    info.attachmentCount = 1;
                    info.pAttachments = &frame.processingView;
                    info.width = width;
                    info.height = height;
                    info.layers = 1;
                    if (vkCreateFramebuffer(device_, &info, nullptr, &frame.processingFramebuffer) != VK_SUCCESS)
                        frame.processingFramebuffer = VK_NULL_HANDLE;
                }
            }
            frame.processingInitialized = false;
            frame.spektraLayoutInitialized = false;
            frame.spektraInitialized = false;
        }
    }

    static void swapProcessingImages(Frame& frame)
    {
        std::swap(frame.processingImage, frame.stashedImage);
        std::swap(frame.processingMemory, frame.stashedMemory);
        std::swap(frame.processingView, frame.stashedView);
        std::swap(frame.processingInitialized, frame.stashedInitialized);
        frame.compactActive = !frame.compactActive;
        frame.computeDescriptorsDirty = true;
    }

    // Selects the 10-bit processing image for this frame, creating it on first use.
    void useCompactProcessing(Frame& frame, bool compact)
    {
        if (compact == frame.compactActive) return;
        if (compact && frame.stashedImage == VK_NULL_HANDLE) {
            VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
            imageInfo.imageType = VK_IMAGE_TYPE_2D;
            imageInfo.format = VK_FORMAT_A2B10G10R10_UNORM_PACK32;
            imageInfo.extent = {processingWidth_, processingHeight_, 1};
            imageInfo.mipLevels = 1;
            imageInfo.arrayLayers = 1;
            imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
            imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
            imageInfo.usage = VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
            imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
            imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            require(vkCreateImage(device_, &imageInfo, nullptr, &frame.stashedImage), "vkCreateImage for compact processing");
            VkMemoryRequirements requirements{};
            vkGetImageMemoryRequirements(device_, frame.stashedImage, &requirements);
            VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
            allocation.allocationSize = requirements.size;
            allocation.memoryTypeIndex = memoryType(requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
            require(vkAllocateMemory(device_, &allocation, nullptr, &frame.stashedMemory), "vkAllocateMemory for compact processing");
            require(vkBindImageMemory(device_, frame.stashedImage, frame.stashedMemory, 0), "vkBindImageMemory for compact processing");
            frame.stashedView = createImageView(frame.stashedImage, VK_FORMAT_A2B10G10R10_UNORM_PACK32);
            frame.stashedInitialized = false;
        }
        swapProcessingImages(frame);
    }

    // Fixed native recording program for GPUs that need compatibility programs: quality and input
    // pick the source, the colour profile and output image pick the resolved variant.
    static std::pair<const uint32_t*, size_t> compatRecordingProgram(size_t program, bool dcp, bool compact)
    {
        const std::array<std::array<std::pair<const uint32_t*, size_t>, 6>, 4> programs{{
            {{{kRecordingNativeCompat00Spirv.data(), kRecordingNativeCompat00Spirv.size()},
              {kRecordingNativeCompat01Spirv.data(), kRecordingNativeCompat01Spirv.size()},
              {kRecordingNativeCompat02Spirv.data(), kRecordingNativeCompat02Spirv.size()},
              {kRecordingNativeCompat10Spirv.data(), kRecordingNativeCompat10Spirv.size()},
              {kRecordingNativeCompat11Spirv.data(), kRecordingNativeCompat11Spirv.size()},
              {kRecordingNativeCompat12Spirv.data(), kRecordingNativeCompat12Spirv.size()}}},
            {{{kRecordingNativeCompatNoDcp00Spirv.data(), kRecordingNativeCompatNoDcp00Spirv.size()},
              {kRecordingNativeCompatNoDcp01Spirv.data(), kRecordingNativeCompatNoDcp01Spirv.size()},
              {kRecordingNativeCompatNoDcp02Spirv.data(), kRecordingNativeCompatNoDcp02Spirv.size()},
              {kRecordingNativeCompatNoDcp10Spirv.data(), kRecordingNativeCompatNoDcp10Spirv.size()},
              {kRecordingNativeCompatNoDcp11Spirv.data(), kRecordingNativeCompatNoDcp11Spirv.size()},
              {kRecordingNativeCompatNoDcp12Spirv.data(), kRecordingNativeCompatNoDcp12Spirv.size()}}},
            {{{kRecordingNativeCompatCompact00Spirv.data(), kRecordingNativeCompatCompact00Spirv.size()},
              {kRecordingNativeCompatCompact01Spirv.data(), kRecordingNativeCompatCompact01Spirv.size()},
              {kRecordingNativeCompatCompact02Spirv.data(), kRecordingNativeCompatCompact02Spirv.size()},
              {kRecordingNativeCompatCompact10Spirv.data(), kRecordingNativeCompatCompact10Spirv.size()},
              {kRecordingNativeCompatCompact11Spirv.data(), kRecordingNativeCompatCompact11Spirv.size()},
              {kRecordingNativeCompatCompact12Spirv.data(), kRecordingNativeCompatCompact12Spirv.size()}}},
            {{{kRecordingNativeCompatCompactNoDcp00Spirv.data(), kRecordingNativeCompatCompactNoDcp00Spirv.size()},
              {kRecordingNativeCompatCompactNoDcp01Spirv.data(), kRecordingNativeCompatCompactNoDcp01Spirv.size()},
              {kRecordingNativeCompatCompactNoDcp02Spirv.data(), kRecordingNativeCompatCompactNoDcp02Spirv.size()},
              {kRecordingNativeCompatCompactNoDcp10Spirv.data(), kRecordingNativeCompatCompactNoDcp10Spirv.size()},
              {kRecordingNativeCompatCompactNoDcp11Spirv.data(), kRecordingNativeCompatCompactNoDcp11Spirv.size()},
              {kRecordingNativeCompatCompactNoDcp12Spirv.data(), kRecordingNativeCompatCompactNoDcp12Spirv.size()}}}}};
        return programs.at((compact ? 2u : 0u) + (dcp ? 0u : 1u)).at(program);
    }

    // Native recording program writing the 10-bit processing image.
    VkPipeline compactRecordingPipeline(RawImportKind input, int32_t format, int32_t cfa, bool texture, bool filtered,
                                        bool cells, bool dcp)
    {
        if (!compactProcessingSupported_) return VK_NULL_HANDLE;
        const bool compatible = compatibleRawPreview() || compatibleNativeRecordingCompute();
        if (compatible) texture = false;
        const size_t source = cells ? 2u : input == RawImportKind::Image ? 1u : 0u;
        const size_t index = (compatible ? 288u : 0u) +
            (((dcp ? 4u : 0u) + (filtered ? 2u : 0u) + (texture ? 1u : 0u)) * 3u + source) * 12u +
            static_cast<size_t>(format) * 4u + static_cast<size_t>(cfa);
        if (compactRecordingRejected_.at(index)) return VK_NULL_HANDLE;
        auto& pipeline = compactRecordingPipelines_.at(index);
        if (pipeline) return pipeline;
        const int32_t values[] = {format, cfa, texture ? 1 : 0, dcp ? 1 : 0};
        const VkSpecializationMapEntry entries[] = {{1, 0, 4}, {2, 4, 4}, {4, 8, 4}, {3, 12, 4}};
        const VkSpecializationInfo specialization{4, entries, sizeof(values), values};
        const std::array<const uint32_t*, 6> programs{{
            kRecordingNativeCompact00Spirv.data(), kRecordingNativeCompact01Spirv.data(), kRecordingNativeCompact02Spirv.data(),
            kRecordingNativeCompact10Spirv.data(), kRecordingNativeCompact11Spirv.data(), kRecordingNativeCompact12Spirv.data()}};
        const std::array<size_t, 6> sizes{{
            kRecordingNativeCompact00Spirv.size(), kRecordingNativeCompact01Spirv.size(), kRecordingNativeCompact02Spirv.size(),
            kRecordingNativeCompact10Spirv.size(), kRecordingNativeCompact11Spirv.size(), kRecordingNativeCompact12Spirv.size()}};
        const size_t program = source + (filtered ? 3u : 0u);
        try {
            if (compatible) {
                const auto fixed = compatRecordingProgram(program, dcp, true);
                pipeline = createComputeProgram(fixed.first, fixed.second, nullptr);
            } else {
                pipeline = createComputeProgram(programs[program], sizes[program], &specialization);
            }
        } catch (const std::exception& error) {
            compactRecordingRejected_.at(index) = true;
            recordNativeDiagnostic(ANDROID_LOG_WARN, "RawPreviewPerf", "Using half-float recording image: %s", error.what());
            return VK_NULL_HANDLE;
        }
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf",
            "Native recording writes a 10-bit image: input=%zu format=%d cfa=%d mhc=%d dcp=%d", source, format, cfa, filtered, dcp);
        return pipeline;
    }

    void ensureCaptureResources(uint32_t width, uint32_t height, bool halfFloatOutput)
    {
        if (captureImage_ != VK_NULL_HANDLE && captureWidth_ == width &&
            captureHeight_ == height && captureHalfFloat_ == halfFloatOutput)
            return;
        destroyCaptureResources();
        const VkFormat readbackFormat = halfFloatOutput ? VK_FORMAT_R16G16B16A16_SFLOAT : VK_FORMAT_R8G8B8A8_UNORM;

        VkPhysicalDeviceProperties deviceProperties{};
        vkGetPhysicalDeviceProperties(physicalDevice_, &deviceProperties);
        if (width > deviceProperties.limits.maxImageDimension2D ||
            height > deviceProperties.limits.maxImageDimension2D) {
            throw std::runtime_error(
                "Full-resolution capture exceeds the Vulkan image dimension limit");
        }
        VkFormatProperties formatProperties{};
        vkGetPhysicalDeviceFormatProperties(
            physicalDevice_, VK_FORMAT_R16G16B16A16_SFLOAT, &formatProperties);
        VkFormatFeatureFlags required = VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT |
                                        VK_FORMAT_FEATURE_TRANSFER_SRC_BIT |
                                        VK_FORMAT_FEATURE_BLIT_SRC_BIT;
        if ((formatProperties.optimalTilingFeatures & required) != required) {
            throw std::runtime_error(
                "Device cannot store and read back an RGBA16F capture image");
        }
        VkFormatProperties readbackFormatProperties{};
        vkGetPhysicalDeviceFormatProperties(
            physicalDevice_, readbackFormat,
            &readbackFormatProperties);
        const VkFormatFeatureFlags readbackRequired =
            VK_FORMAT_FEATURE_BLIT_DST_BIT |
            VK_FORMAT_FEATURE_TRANSFER_SRC_BIT;
        if ((readbackFormatProperties.optimalTilingFeatures &
             readbackRequired) != readbackRequired) {
            throw std::runtime_error(
                "Device cannot convert RGBA16F capture output to RGBA8");
        }

        VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
        imageInfo.imageType = VK_IMAGE_TYPE_2D;
        imageInfo.format = VK_FORMAT_R16G16B16A16_SFLOAT;
        imageInfo.extent = {width, height, 1};
        imageInfo.mipLevels = 1;
        imageInfo.arrayLayers = 1;
        imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
        imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
        imageInfo.usage =
            VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_SAMPLED_BIT;
        imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
        imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        require(vkCreateImage(device_, &imageInfo, nullptr, &captureImage_),
                "vkCreateImage for AMAZE capture");
        VkMemoryRequirements requirements{};
        vkGetImageMemoryRequirements(device_, captureImage_, &requirements);
        VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        allocation.allocationSize = requirements.size;
        allocation.memoryTypeIndex = memoryType(
            requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        require(vkAllocateMemory(
                    device_, &allocation, nullptr, &captureMemory_),
                "vkAllocateMemory for AMAZE capture");
        require(vkBindImageMemory(device_, captureImage_, captureMemory_, 0),
                "vkBindImageMemory for AMAZE capture");
        captureView_ = createImageView(
            captureImage_, VK_FORMAT_R16G16B16A16_SFLOAT);
        require(vkCreateImage(
                    device_, &imageInfo, nullptr, &captureSpektraImage_),
                "vkCreateImage for SpektraFilm capture output");
        vkGetImageMemoryRequirements(
            device_, captureSpektraImage_, &requirements);
        allocation.allocationSize = requirements.size;
        allocation.memoryTypeIndex = memoryType(
            requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        require(vkAllocateMemory(
                    device_, &allocation, nullptr, &captureSpektraMemory_),
                "vkAllocateMemory for SpektraFilm capture output");
        require(vkBindImageMemory(
                    device_, captureSpektraImage_, captureSpektraMemory_, 0),
                "vkBindImageMemory for SpektraFilm capture output");
        captureSpektraView_ = createImageView(
            captureSpektraImage_, VK_FORMAT_R16G16B16A16_SFLOAT);

        VkImageCreateInfo readbackImageInfo = imageInfo;
        readbackImageInfo.format = readbackFormat;
        readbackImageInfo.usage =
            VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
        require(vkCreateImage(
                    device_, &readbackImageInfo, nullptr,
                    &captureReadbackImage_),
                "vkCreateImage for capture RGBA8 conversion");
        vkGetImageMemoryRequirements(
            device_, captureReadbackImage_, &requirements);
        allocation.allocationSize = requirements.size;
        allocation.memoryTypeIndex = memoryType(
            requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        require(vkAllocateMemory(
                    device_, &allocation, nullptr, &captureReadbackMemory_),
                "vkAllocateMemory for capture RGBA8 conversion");
        require(vkBindImageMemory(
                    device_, captureReadbackImage_, captureReadbackMemory_, 0),
                "vkBindImageMemory for capture RGBA8 conversion");

        VkDeviceSize stagingSize = static_cast<VkDeviceSize>(width) *
                                   static_cast<VkDeviceSize>(height) * (halfFloatOutput ? 8u : 4u);
        makeBuffer(stagingSize, VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                   VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT |
                       VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                   captureStaging_, captureStagingMemory_,
                   &captureStagingMapped_);
        captureWidth_ = width;
        captureHeight_ = height;
        captureHalfFloat_ = halfFloatOutput;
        captureInitialized_ = false;
        captureSpektraLayoutInitialized_ = false;
        captureReadbackInitialized_ = false;
    }

    void destroyCaptureResources()
    {
        destroyShadowResources(captureFrame_);
        destroyChromaDenoiseResources();
        if (captureStagingMapped_ != nullptr)
            vkUnmapMemory(device_, captureStagingMemory_);
        if (captureStaging_ != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, captureStaging_, nullptr);
        if (captureStagingMemory_ != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureStagingMemory_, nullptr);
        if (captureView_ != VK_NULL_HANDLE)
            vkDestroyImageView(device_, captureView_, nullptr);
        if (captureSpektraView_ != VK_NULL_HANDLE)
            vkDestroyImageView(device_, captureSpektraView_, nullptr);
        if (captureImage_ != VK_NULL_HANDLE)
            vkDestroyImage(device_, captureImage_, nullptr);
        if (captureSpektraImage_ != VK_NULL_HANDLE)
            vkDestroyImage(device_, captureSpektraImage_, nullptr);
        if (captureReadbackImage_ != VK_NULL_HANDLE)
            vkDestroyImage(device_, captureReadbackImage_, nullptr);
        if (captureMemory_ != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureMemory_, nullptr);
        if (captureSpektraMemory_ != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureSpektraMemory_, nullptr);
        if (captureReadbackMemory_ != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureReadbackMemory_, nullptr);
        captureStagingMapped_ = nullptr;
        captureStaging_ = VK_NULL_HANDLE;
        captureStagingMemory_ = VK_NULL_HANDLE;
        captureView_ = VK_NULL_HANDLE;
        captureImage_ = VK_NULL_HANDLE;
        captureMemory_ = VK_NULL_HANDLE;
        captureSpektraView_ = VK_NULL_HANDLE;
        captureSpektraImage_ = VK_NULL_HANDLE;
        captureSpektraMemory_ = VK_NULL_HANDLE;
        captureReadbackImage_ = VK_NULL_HANDLE;
        captureReadbackMemory_ = VK_NULL_HANDLE;
        captureWidth_ = 0;
        captureHeight_ = 0;
        captureInitialized_ = false;
        captureSpektraLayoutInitialized_ = false;
        captureReadbackInitialized_ = false;
    }

    void releaseCaptureWorkingResources()
    {
        if (spektraRenderer_) spektraRenderer_->releaseTransientResources();
        destroyAmazeResources();
        destroyPackedRawBuffer(captureFrame_);
        destroyRawBufferResources(captureFrame_.remosaic);
        destroyRawBufferResources(captureFrame_.hotPixels);
        releaseDspRemosaic(captureFrame_);
        destroyCaptureResources();
        recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline",
            "renderer=%p stage=buffers_released", static_cast<void*>(this));
    }

    VkImageView createImageView(VkImage image, VkFormat format) const
    {
        VkImageViewCreateInfo viewInfo{
            VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO};
        viewInfo.image = image;
        viewInfo.viewType = VK_IMAGE_VIEW_TYPE_2D;
        viewInfo.format = format;
        viewInfo.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        viewInfo.subresourceRange.levelCount = 1;
        viewInfo.subresourceRange.layerCount = 1;
        VkImageView view = VK_NULL_HANDLE;
        require(vkCreateImageView(device_, &viewInfo, nullptr, &view),
                "vkCreateImageView");
        return view;
    }

    void createAmazeImage(
        uint32_t width,
        uint32_t height,
        VkFormat format,
        VkImage& image,
        VkDeviceMemory& memory,
        VkImageView& view,
        VkImageUsageFlags extraUsage = 0)
    {
        VkImageCreateInfo imageInfo{VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO};
        imageInfo.imageType = VK_IMAGE_TYPE_2D;
        imageInfo.format = format;
        imageInfo.extent = {width, height, 1};
        imageInfo.mipLevels = 1;
        imageInfo.arrayLayers = 1;
        imageInfo.samples = VK_SAMPLE_COUNT_1_BIT;
        imageInfo.tiling = VK_IMAGE_TILING_OPTIMAL;
        imageInfo.usage =
            VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | extraUsage;
        imageInfo.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
        imageInfo.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        require(vkCreateImage(device_, &imageInfo, nullptr, &image),
                "vkCreateImage for staged AMAZE");
        VkMemoryRequirements requirements{};
        vkGetImageMemoryRequirements(device_, image, &requirements);
        VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
        allocation.allocationSize = requirements.size;
        allocation.memoryTypeIndex = memoryType(
            requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT);
        require(vkAllocateMemory(device_, &allocation, nullptr, &memory),
                "vkAllocateMemory for staged AMAZE");
        require(vkBindImageMemory(device_, image, memory, 0),
                "vkBindImageMemory for staged AMAZE");
        view = createImageView(image, format);
    }

    void ensureAmazeResources(uint32_t width, uint32_t height)
    {
        if (amazeWidth_ == width && amazeHeight_ == height &&
            amazeDemosaicImage_ != VK_NULL_HANDLE)
            return;
        destroyAmazeResources();

        try {
            const VkDeviceSize tileWidth = std::min(width, kAmazeTileCore) + kAmazeTileHalo * 2;
            const VkDeviceSize tileHeight = std::min(height, kAmazeTileCore) + kAmazeTileHalo * 2;
            const bool texelReads = amzTexelReads();
            makeBuffer(tileWidth * tileHeight * kAmzPlanes * sizeof(float),
                       VK_BUFFER_USAGE_STORAGE_BUFFER_BIT |
                           (texelReads ? VK_BUFFER_USAGE_UNIFORM_TEXEL_BUFFER_BIT : 0),
                       VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, amzWorkBuffer_, amzWorkMemory_, nullptr);
            if (texelReads) {
                VkBufferViewCreateInfo viewInfo{VK_STRUCTURE_TYPE_BUFFER_VIEW_CREATE_INFO};
                viewInfo.buffer = amzWorkBuffer_;
                viewInfo.format = VK_FORMAT_R32_SFLOAT;
                viewInfo.range = VK_WHOLE_SIZE;
                require(vkCreateBufferView(device_, &viewInfo, nullptr, &amzWorkView_),
                        "vkCreateBufferView for AMZ work");
            }
            createAmazeImage(width, height, VK_FORMAT_R16G16B16A16_SFLOAT,
                             amazeDemosaicImage_, amazeDemosaicMemory_, amazeDemosaicView_);
        } catch (...) {
            destroyAmazeResources();
            throw;
        }
        amazeWidth_ = width;
        amazeHeight_ = height;
        amazeLayoutsInitialized_ = false;
    }

    // The 16-bit mosaic that highlight recovery rebuilds: rows padded to a multiple of four samples.
    uint32_t recoveredMosaicStride() const { return (amazeWidth_ + 3u) & ~3u; }

    void ensureHighlightRecoveryResources()
    {
        if (!captureHighlightRecovery_) return;
        const uint32_t stride = recoveredMosaicStride();
        {
            std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
            if (!highlightRecoveryCreated_) {
                if (!highlightRecovery_.create(physicalDevice_, device_, queueFamily_, queue_))
                    throw std::runtime_error("Highlight recovery failed: " + highlightRecovery_.error());
                highlightRecoveryCreated_ = true;
            }
            if (!highlightRecovery_.prepare(static_cast<int>(stride), static_cast<int>(amazeHeight_)))
                throw std::runtime_error("Highlight recovery failed: " + highlightRecovery_.error());
        }
        if (recoveredMosaicBuffer_ != VK_NULL_HANDLE) return;
        try {
            makeBuffer(static_cast<VkDeviceSize>(stride) * amazeHeight_ * sizeof(uint16_t),
                       VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT,
                       recoveredMosaicBuffer_, recoveredMosaicMemory_, nullptr);
        } catch (...) {
            destroyAmazeResources();
            throw;
        }
    }

    // Sensor levels, color layout and white balance of the RAW crop for highlight recovery.
    void setHighlightRecoveryFrame(const RawParameters& raw, const GeometryParameters& geometry,
                                   int32_t croppedCfa, const std::byte* colorParameters)
    {
        highlightRecoveryFrame_ = {};
        highlightRecoveryFrame_.width = static_cast<int>(recoveredMosaicStride());
        highlightRecoveryFrame_.height = static_cast<int>(amazeHeight_);
        highlightRecoveryFrame_.format = hr::HighlightRecovery::Format::Raw16;
        // The recovered mosaic is stored with room above the white level, at no more than 13 bits, so
        // frames kept at a finer scale, such as merged frames, are scaled down like in the copy shader.
        const float largestWhite = *std::max_element(raw.whiteLevel, raw.whiteLevel + 4);
        const float scale = std::min(1.0f, 8191.0f / std::max(largestWhite, 1.0f));
        float white = raw.whiteLevel[0];
        for (int site = 0; site < 4; ++site) {
            const int color = site == croppedCfa ? 0 : site == (croppedCfa ^ 3) ? 2 : 1;
            highlightRecoveryFrame_.cfa[site] = static_cast<uint8_t>(color);
            const int level = color == 0 ? 0 : color == 2 ? 3 : (((site >> 1) ^ (geometry.rawBounds[1] & 1)) + 1);
            highlightRecoveryFrame_.black[site] = raw.blackLevel[level] * scale;
            white = std::min(white, raw.whiteLevel[site]);
        }
        highlightRecoveryFrame_.white = white * scale;
        highlightRecoveryFrame_.clip = 1.0f;
        float whiteBalance[3]{};
        std::memcpy(whiteBalance, colorParameters, sizeof(whiteBalance));
        for (int channel = 0; channel < 3; ++channel)
            highlightRecoveryFrame_.wb[channel] = std::max(whiteBalance[channel], 0.001f);
    }

    void destroyAmazeResources()
    {
        if (recoveredMosaicBuffer_ != VK_NULL_HANDLE) {
            highlightRecovery_.forget(recoveredMosaicBuffer_);
            vkDestroyBuffer(device_, recoveredMosaicBuffer_, nullptr);
        }
        if (recoveredMosaicMemory_ != VK_NULL_HANDLE)
            vkFreeMemory(device_, recoveredMosaicMemory_, nullptr);
        recoveredMosaicBuffer_ = VK_NULL_HANDLE;
        recoveredMosaicMemory_ = VK_NULL_HANDLE;
        if (amazeDemosaicView_ != VK_NULL_HANDLE)
            vkDestroyImageView(device_, amazeDemosaicView_, nullptr);
        if (amazeDemosaicImage_ != VK_NULL_HANDLE)
            vkDestroyImage(device_, amazeDemosaicImage_, nullptr);
        if (amazeDemosaicMemory_ != VK_NULL_HANDLE)
            vkFreeMemory(device_, amazeDemosaicMemory_, nullptr);
        if (amzWorkView_ != VK_NULL_HANDLE) vkDestroyBufferView(device_, amzWorkView_, nullptr);
        if (amzWorkBuffer_ != VK_NULL_HANDLE) vkDestroyBuffer(device_, amzWorkBuffer_, nullptr);
        if (amzWorkMemory_ != VK_NULL_HANDLE) vkFreeMemory(device_, amzWorkMemory_, nullptr);
        amzWorkView_ = VK_NULL_HANDLE;
        amzWorkBuffer_ = VK_NULL_HANDLE;
        amzWorkMemory_ = VK_NULL_HANDLE;
        amazeDemosaicImage_ = VK_NULL_HANDLE;
        amazeDemosaicMemory_ = VK_NULL_HANDLE;
        amazeDemosaicView_ = VK_NULL_HANDLE;
        amazeWidth_ = 0;
        amazeHeight_ = 0;
        amazeLayoutsInitialized_ = false;
    }

    void updateAmazeDescriptorSet(
        Frame& frame,
        AmazeStage stage,
        VkImageView output,
        VkImageView source0,
        VkImageView source1,
        VkImageView source2)
    {
        VkDescriptorBufferInfo rawBuffer{
            processedRawBuffer(frame), 0, VK_WHOLE_SIZE};
        VkDescriptorImageInfo rawImage{
            rawIntegerSampler_, frame.importedImageView,
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkDescriptorBufferInfo rawUniform{
            frame.rawUniform, 0, kRawParametersSize};
        VkDescriptorImageInfo outputImage{
            VK_NULL_HANDLE, output, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo source0Image{
            rawIntegerSampler_, source0, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo source1Image{
            rawIntegerSampler_, source1, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo source2Image{
            rawIntegerSampler_, source2, VK_IMAGE_LAYOUT_GENERAL};

        VkDescriptorBufferInfo colorUniform{frame.spektraUniform, 0, kRawColorParametersSize};
        VkDescriptorBufferInfo shadingBuffer{frame.lensShadingBuffer, 0, frame.lensShadingCapacity};
        VkDescriptorBufferInfo geometryUniform{frame.geometryUniform, 0, kGeometryParametersSize};
        // Without highlight recovery the load pass never reads the recovered mosaic, but its binding
        // still needs a valid buffer.
        VkDescriptorBufferInfo recoveredMosaic{
            recoveredMosaicBuffer_ != VK_NULL_HANDLE ? recoveredMosaicBuffer_ : amzWorkBuffer_, 0, VK_WHOLE_SIZE};
        std::array<VkWriteDescriptorSet, 16> writes{};
        uint32_t writeCount = 0;
        auto& rawWrite = writes[writeCount++];
        rawWrite.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        rawWrite.dstSet = amazeDescriptorSets_[stage];
        rawWrite.dstBinding =
            processedRawKind(frame) == RawImportKind::Image ? 5 : 0;
        rawWrite.descriptorCount = 1;
        rawWrite.descriptorType =
            processedRawKind(frame) == RawImportKind::Image
                ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
                : VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        if (processedRawKind(frame) == RawImportKind::Image)
            rawWrite.pImageInfo = &rawImage;
        else
            rawWrite.pBufferInfo = &rawBuffer;

        auto& uniformWrite = writes[writeCount++];
        uniformWrite.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        uniformWrite.dstSet = amazeDescriptorSets_[stage];
        uniformWrite.dstBinding = 1;
        uniformWrite.descriptorCount = 1;
        uniformWrite.descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        uniformWrite.pBufferInfo = &rawUniform;

        auto& outputWrite = writes[writeCount++];
        outputWrite.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        outputWrite.dstSet = amazeDescriptorSets_[stage];
        outputWrite.dstBinding = 2;
        outputWrite.descriptorCount = 1;
        outputWrite.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
        outputWrite.pImageInfo = &outputImage;

        auto addSampled = [&](uint32_t binding, VkDescriptorImageInfo* info) {
            auto& write = writes[writeCount++];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = amazeDescriptorSets_[stage];
            write.dstBinding = binding;
            write.descriptorCount = 1;
            write.descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
            write.pImageInfo = info;
        };
        if (source0 != VK_NULL_HANDLE)
            addSampled(6, &source0Image);
        if (source1 != VK_NULL_HANDLE)
            addSampled(7, &source1Image);
        if (source2 != VK_NULL_HANDLE)
            addSampled(8, &source2Image);
        auto addBuffer = [&](uint32_t binding, VkDescriptorType type, VkDescriptorBufferInfo* info) {
            auto& write = writes[writeCount++];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = amazeDescriptorSets_[stage];
            write.dstBinding = binding;
            write.descriptorCount = 1;
            write.descriptorType = type;
            write.pBufferInfo = info;
        };
        addBuffer(3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &colorUniform);
        addBuffer(4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &shadingBuffer);
        addBuffer(9, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &geometryUniform);
        VkDescriptorBufferInfo amzWork{amzWorkBuffer_, 0, VK_WHOLE_SIZE};
        if (stage <= AmazeOutput) addBuffer(14, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &amzWork);
        if (stage > AmazeLoad && stage <= AmazeOutput && amzWorkView_ != VK_NULL_HANDLE) {
            auto& write = writes[writeCount++];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = amazeDescriptorSets_[stage];
            write.dstBinding = 15;
            write.descriptorCount = 1;
            write.descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_TEXEL_BUFFER;
            write.pTexelBufferView = &amzWorkView_;
        }
        if (stage == AmazeLoad || stage == AmazeHrInput)
            addBuffer(11, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &recoveredMosaic);
        vkUpdateDescriptorSets(device_, writeCount, writes.data(), 0, nullptr);
    }

    VkImageView captureDemosaicView() const {
        return amazeDemosaicView_;
    }

    void updateAmazeDescriptors(Frame& frame)
    {
        for (size_t stage = AmazeLoad; stage <= AmazeOutput; ++stage)
            updateAmazeDescriptorSet(frame, static_cast<AmazeStage>(stage), amazeDemosaicView_,
                VK_NULL_HANDLE, VK_NULL_HANDLE, VK_NULL_HANDLE);
        if (captureHighlightRecovery_)
            updateAmazeDescriptorSet(frame, AmazeHrInput, amazeDemosaicView_, VK_NULL_HANDLE, VK_NULL_HANDLE, VK_NULL_HANDLE);
    }

    void updateFrameDescriptors(Frame& frame)
    {
        if (frame.ispActive) {
            // The ISP sets are rewritten per frame; RAW descriptors refresh on the next RAW frame.
            updateIspComputeDescriptors(frame);
            updateIspDescriptors(frame);
            frame.computeDescriptorsDirty = true;
        } else if (frame.computeDescriptorsDirty) {
            updatePreviewComputeDescriptors(frame);
            frame.computeDescriptorsDirty = false;
        }

        VkDescriptorImageInfo sampledImage{
            sampler_, frame.focusStrength > 0.5f ? frame.focusOutput.view : frame.useSpektraOutput
                ? frame.spektraView : frame.videoChromaStrength > 0.001f ? videoChromaResult(frame).view : frame.processingView,
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkWriteDescriptorSet presentWrite{
            VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
        presentWrite.dstSet = frame.presentDescriptor;
        presentWrite.dstBinding = 0;
        presentWrite.descriptorCount = 1;
        presentWrite.descriptorType =
            VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        presentWrite.pImageInfo = &sampledImage;
        vkUpdateDescriptorSets(device_, 1, &presentWrite, 0, nullptr);
        VkDescriptorImageInfo exposureImage = frame.focusStrength > 0.5f || frame.useSpektraOutput
            ? VkDescriptorImageInfo{sampler_, frame.processingView, VK_IMAGE_LAYOUT_GENERAL} : sampledImage;
        presentWrite.dstBinding = 1;
        presentWrite.pImageInfo = &exposureImage;
        vkUpdateDescriptorSets(device_, 1, &presentWrite, 0, nullptr);
        VkDescriptorBufferInfo rangeBuffer{frame.exposureRange, 0, 8 * sizeof(float)};
        presentWrite.dstBinding = 2;
        presentWrite.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        presentWrite.pImageInfo = nullptr;
        presentWrite.pBufferInfo = &rangeBuffer;
        vkUpdateDescriptorSets(device_, 1, &presentWrite, 0, nullptr);

        VkDescriptorImageInfo videoImage{sampler_, frame.useSpektraOutput ? frame.spektraView :
            frame.videoChromaStrength > 0.001f ? videoChromaResult(frame).view : frame.processingView,
            VK_IMAGE_LAYOUT_GENERAL};
        presentWrite.dstSet = frame.videoDescriptor;
        presentWrite.dstBinding = 0;
        presentWrite.descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        presentWrite.pImageInfo = &videoImage;
        presentWrite.pBufferInfo = nullptr;
        vkUpdateDescriptorSets(device_, 1, &presentWrite, 0, nullptr);
    }

    void updatePreviewComputeDescriptors(Frame& frame)
    {
        VkDescriptorBufferInfo rawBuffer{
            processedRawBuffer(frame), 0, VK_WHOLE_SIZE};
        VkDescriptorImageInfo rawImage{
            frame.recordingDownsample && frame.bayerCells && frame.textureShading ? sampler_ : rawIntegerSampler_,
            frame.importedImageView,
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkDescriptorBufferInfo rawUniform{
            frame.rawUniform, 0, kRawParametersSize};
        VkDescriptorImageInfo storageImage{
            VK_NULL_HANDLE, frame.shadowStrength > 0.001f ? frame.shadows.source.view : frame.processingView,
            VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorBufferInfo spektraUniform{
            frame.spektraUniform, 0, kRawColorParametersSize};
        VkDescriptorBufferInfo lensShading{
            frame.lensShadingBuffer, 0, frame.lensShadingCapacity};
        VkDescriptorBufferInfo geometryUniform{
            frame.geometryUniform, 0, kGeometryParametersSize};
        std::array<VkWriteDescriptorSet, 6> computeWrites{};
        for (auto& write : computeWrites)
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        computeWrites[0].dstSet = frame.computeDescriptor;
        computeWrites[0].dstBinding =
            processedRawKind(frame) == RawImportKind::Image ? 5 : 0;
        computeWrites[0].descriptorCount = 1;
        computeWrites[0].descriptorType =
            processedRawKind(frame) == RawImportKind::Image
                ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
                : VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        if (processedRawKind(frame) == RawImportKind::Image)
            computeWrites[0].pImageInfo = &rawImage;
        else
            computeWrites[0].pBufferInfo = &rawBuffer;
        computeWrites[1].dstSet = frame.computeDescriptor;
        computeWrites[1].dstBinding = 1;
        computeWrites[1].descriptorCount = 1;
        computeWrites[1].descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        computeWrites[1].pBufferInfo = &rawUniform;
        computeWrites[2].dstSet = frame.computeDescriptor;
        computeWrites[2].dstBinding = 2;
        computeWrites[2].descriptorCount = 1;
        computeWrites[2].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
        computeWrites[2].pImageInfo = &storageImage;
        computeWrites[3].dstSet = frame.computeDescriptor;
        computeWrites[3].dstBinding = 3;
        computeWrites[3].descriptorCount = 1;
        computeWrites[3].descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        computeWrites[3].pBufferInfo = &spektraUniform;
        computeWrites[4].dstSet = frame.computeDescriptor;
        computeWrites[4].dstBinding = 4;
        computeWrites[4].descriptorCount = 1;
        computeWrites[4].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        computeWrites[4].pBufferInfo = &lensShading;
        computeWrites[5].dstSet = frame.computeDescriptor;
        computeWrites[5].dstBinding = 6;
        computeWrites[5].descriptorCount = 1;
        computeWrites[5].descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        computeWrites[5].pBufferInfo = &geometryUniform;
        vkUpdateDescriptorSets(
            device_, static_cast<uint32_t>(computeWrites.size()),
            computeWrites.data(), 0, nullptr);
        VkDescriptorImageInfo lensImage{sampler_, frame.textureShading ? frame.lensTexture.view : previewFallbackTexture_.view,
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkDescriptorImageInfo sampledRaw{frame.mhcPrefilter ? sampler_ : rawIntegerSampler_, frame.unpackRaw ? frame.unpackedTexture.view : previewFallbackTexture_.view,
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkDescriptorImageInfo unpackOutput{VK_NULL_HANDLE, frame.unpackedTexture.view, VK_IMAGE_LAYOUT_GENERAL};
        std::array<VkWriteDescriptorSet, 3> imageWrites{};
        const uint32_t imageWriteCount = frame.unpackRaw ? 3 : 2;
        for (auto& write : imageWrites) {
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = frame.computeDescriptor;
            write.descriptorCount = 1;
            write.descriptorType = VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        }
        imageWrites[0].dstBinding = 8;
        imageWrites[0].pImageInfo = &lensImage;
        imageWrites[1].dstBinding = 10;
        imageWrites[1].pImageInfo = &sampledRaw;
        imageWrites[2].dstBinding = 9;
        imageWrites[2].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
        imageWrites[2].pImageInfo = &unpackOutput;
        vkUpdateDescriptorSets(device_, imageWriteCount, imageWrites.data(), 0, nullptr);
        if (frame.areaPrefilter) {
            VkDescriptorBufferInfo info{frame.areaWeights, 0, frame.areaWeightsCapacity};
            VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
            write.dstSet = frame.computeDescriptor;
            write.dstBinding = 13;
            write.descriptorCount = 1;
            write.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
            write.pBufferInfo = &info;
            vkUpdateDescriptorSets(device_, 1, &write, 0, nullptr);
        }
    }

    void updateCaptureDescriptor(Frame& frame)
    {
        VkDescriptorBufferInfo rawBuffer{
            processedRawBuffer(frame), 0, VK_WHOLE_SIZE};
        VkDescriptorImageInfo rawImage{
            rawIntegerSampler_, frame.importedImageView,
            VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL};
        VkDescriptorBufferInfo rawUniform{
            frame.rawUniform, 0, kRawParametersSize};
        VkDescriptorImageInfo outputImage{
            VK_NULL_HANDLE, captureView_, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorBufferInfo spektraUniform{
            frame.spektraUniform, 0, kRawColorParametersSize};
        VkDescriptorBufferInfo lensShading{
            frame.lensShadingBuffer, 0, frame.lensShadingCapacity};
        VkDescriptorBufferInfo geometryUniform{
            frame.geometryUniform, 0, kGeometryParametersSize};
        VkDescriptorImageInfo amazeInput{
            rawIntegerSampler_, captureDemosaicView(), VK_IMAGE_LAYOUT_GENERAL};
        std::array<VkWriteDescriptorSet, 7> writes{};
        for (auto& write : writes)
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
        writes[0].dstSet = frame.computeDescriptor;
        writes[0].dstBinding =
            processedRawKind(frame) == RawImportKind::Image ? 5 : 0;
        writes[0].descriptorCount = 1;
        writes[0].descriptorType =
            processedRawKind(frame) == RawImportKind::Image
                ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
                : VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        if (processedRawKind(frame) == RawImportKind::Image)
            writes[0].pImageInfo = &rawImage;
        else
            writes[0].pBufferInfo = &rawBuffer;
        writes[1].dstSet = frame.computeDescriptor;
        writes[1].dstBinding = 1;
        writes[1].descriptorCount = 1;
        writes[1].descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        writes[1].pBufferInfo = &rawUniform;
        writes[2].dstSet = frame.computeDescriptor;
        writes[2].dstBinding = 2;
        writes[2].descriptorCount = 1;
        writes[2].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
        writes[2].pImageInfo = &outputImage;
        writes[3].dstSet = frame.computeDescriptor;
        writes[3].dstBinding = 3;
        writes[3].descriptorCount = 1;
        writes[3].descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        writes[3].pBufferInfo = &spektraUniform;
        writes[4].dstSet = frame.computeDescriptor;
        writes[4].dstBinding = 4;
        writes[4].descriptorCount = 1;
        writes[4].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        writes[4].pBufferInfo = &lensShading;
        writes[5].dstSet = frame.computeDescriptor;
        writes[5].dstBinding = 6;
        writes[5].descriptorCount = 1;
        writes[5].descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
        writes[5].pBufferInfo = &geometryUniform;
        writes[6].dstSet = frame.computeDescriptor;
        writes[6].dstBinding = 7;
        writes[6].descriptorCount = 1;
        writes[6].descriptorType =
            VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER;
        writes[6].pImageInfo = &amazeInput;
        vkUpdateDescriptorSets(
            device_, static_cast<uint32_t>(writes.size()),
            writes.data(), 0, nullptr);
    }

    // A swapchain the compositor turns is always reported as suboptimal. Rebuild it only when the
    // panel angle or surface size actually changed, not on every frame.
    bool swapchainNeedsRecreation(VkResult presented, VkResult acquire)
    {
        if (presented == VK_ERROR_OUT_OF_DATE_KHR) return true;
        if (presented != VK_SUBOPTIMAL_KHR && acquire != VK_SUBOPTIMAL_KHR) return false;
        if (!compositorTurnsSwapchain_) return true;
        VkSurfaceCapabilitiesKHR capabilities{};
        if (vkGetPhysicalDeviceSurfaceCapabilitiesKHR(physicalDevice_, surface_, &capabilities) != VK_SUCCESS)
            return true;
        return capabilities.currentTransform != swapchainSurfaceTransform_ ||
            capabilities.currentExtent.width != swapchainSurfaceExtent_.width ||
            capabilities.currentExtent.height != swapchainSurfaceExtent_.height;
    }

    void createSwapchain()
    {
        VkSurfaceCapabilitiesKHR capabilities{};
        require(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(
                    physicalDevice_, surface_, &capabilities),
                "vkGetPhysicalDeviceSurfaceCapabilitiesKHR");
        uint32_t formatCount = 0;
        require(vkGetPhysicalDeviceSurfaceFormatsKHR(
                    physicalDevice_, surface_, &formatCount, nullptr),
                "vkGetPhysicalDeviceSurfaceFormatsKHR");
        if (formatCount == 0)
            throw std::runtime_error("Surface exposes no Vulkan formats");
        std::vector<VkSurfaceFormatKHR> formats(formatCount);
        require(vkGetPhysicalDeviceSurfaceFormatsKHR(
                    physicalDevice_, surface_, &formatCount, formats.data()),
                "vkGetPhysicalDeviceSurfaceFormatsKHR");
        VkSurfaceFormatKHR selected = formats.front();
        for (const VkSurfaceFormatKHR& format : formats) {
            if ((format.format == VK_FORMAT_B8G8R8A8_UNORM ||
                 format.format == VK_FORMAT_R8G8B8A8_UNORM) &&
                format.colorSpace == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) {
                selected = format;
                break;
            }
        }
        swapchainFormat_ = selected.format;
        // The renderer draws upright for the window at the window's size. When the panel is mounted at
        // another angle, as on the inner screen of some foldables and some tablets, the compositor turns
        // the image for the panel instead.
        swapchainSurfaceTransform_ = capabilities.currentTransform;
        swapchainSurfaceExtent_ = capabilities.currentExtent;
        const bool identitySupported =
            (capabilities.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR) != 0;
        const VkSurfaceTransformFlagBitsKHR preTransform = identitySupported
            ? VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR : capabilities.currentTransform;
        compositorTurnsSwapchain_ = preTransform != capabilities.currentTransform;
        swapchainExtent_ = capabilities.currentExtent;
        if (swapchainExtent_.width == std::numeric_limits<uint32_t>::max()) {
            uint32_t width = static_cast<uint32_t>(
                std::max(ANativeWindow_getWidth(window_), 1));
            uint32_t height = static_cast<uint32_t>(
                std::max(ANativeWindow_getHeight(window_), 1));
            swapchainExtent_.width = std::clamp(
                width, capabilities.minImageExtent.width,
                capabilities.maxImageExtent.width);
            swapchainExtent_.height = std::clamp(
                height, capabilities.minImageExtent.height,
                capabilities.maxImageExtent.height);
        }

        uint32_t modeCount = 0;
        require(vkGetPhysicalDeviceSurfacePresentModesKHR(
                    physicalDevice_, surface_, &modeCount, nullptr),
                "vkGetPhysicalDeviceSurfacePresentModesKHR");
        std::vector<VkPresentModeKHR> modes(modeCount);
        require(vkGetPhysicalDeviceSurfacePresentModesKHR(
                    physicalDevice_, surface_, &modeCount, modes.data()),
                "vkGetPhysicalDeviceSurfacePresentModesKHR");
        VkPresentModeKHR presentMode = VK_PRESENT_MODE_FIFO_KHR;
        for (VkPresentModeKHR candidate : {VK_PRESENT_MODE_IMMEDIATE_KHR, VK_PRESENT_MODE_MAILBOX_KHR}) {
            if (std::find(modes.begin(), modes.end(), candidate) != modes.end()) {
                presentMode = candidate;
                break;
            }
        }
        recordNativeDiagnostic(ANDROID_LOG_INFO, "RawPreviewPerf", "Presentation mode=%d immediate=%d mailbox=%d frames=%u",
            presentMode, std::find(modes.begin(), modes.end(), VK_PRESENT_MODE_IMMEDIATE_KHR) != modes.end(),
            std::find(modes.begin(), modes.end(), VK_PRESENT_MODE_MAILBOX_KHR) != modes.end(), kFramesInFlight);
        uint32_t imageCount = std::max(capabilities.minImageCount,
            presentMode == VK_PRESENT_MODE_MAILBOX_KHR ? kFramesInFlight + 1 : kFramesInFlight);
        if (capabilities.maxImageCount > 0)
            imageCount = std::min(imageCount, capabilities.maxImageCount);
        VkSwapchainCreateInfoKHR info{
            VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR};
        info.surface = surface_;
        info.minImageCount = imageCount;
        info.imageFormat = selected.format;
        info.imageColorSpace = selected.colorSpace;
        info.imageExtent = swapchainExtent_;
        info.imageArrayLayers = 1;
        info.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
#if !defined(NDEBUG)
        presentSamplesSupported_ = (capabilities.supportedUsageFlags & VK_IMAGE_USAGE_TRANSFER_SRC_BIT) != 0 &&
            (selected.format == VK_FORMAT_R8G8B8A8_UNORM || selected.format == VK_FORMAT_B8G8R8A8_UNORM ||
             selected.format == VK_FORMAT_R8G8B8A8_SRGB || selected.format == VK_FORMAT_B8G8R8A8_SRGB);
        if (presentSamplesSupported_) info.imageUsage |= VK_IMAGE_USAGE_TRANSFER_SRC_BIT;
#endif
        info.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
        info.preTransform = preTransform;
        info.compositeAlpha = chooseCompositeAlpha(capabilities);
        info.presentMode = presentMode;
        info.clipped = VK_TRUE;
        require(vkCreateSwapchainKHR(device_, &info, nullptr, &swapchain_),
                "vkCreateSwapchainKHR");

        uint32_t actualCount = 0;
        require(vkGetSwapchainImagesKHR(
                    device_, swapchain_, &actualCount, nullptr),
                "vkGetSwapchainImagesKHR");
        swapchainImages_.resize(actualCount);
        require(vkGetSwapchainImagesKHR(
                    device_, swapchain_, &actualCount,
                    swapchainImages_.data()),
                "vkGetSwapchainImagesKHR");
        // Reacquiring an image guarantees its previous presentation wait has finished.
        presentSemaphores_.resize(actualCount, VK_NULL_HANDLE);
        VkSemaphoreCreateInfo semaphoreInfo{VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO};
        for (VkSemaphore& semaphore : presentSemaphores_)
            require(vkCreateSemaphore(device_, &semaphoreInfo, nullptr, &semaphore),
                    "vkCreateSemaphore for swapchain image");
        VkRefreshCycleDurationGOOGLE refresh{};
        if (getRefreshCycleDuration_ != nullptr)
            getRefreshCycleDuration_(device_, swapchain_, &refresh);
        nextPresentId_ = 1;
        recordNativeDiagnostic(ANDROID_LOG_INFO, "CameraPresentation",
            "mode=%s images=%u display_timing=%d refresh_ns=%llu samples=%d format=%d",
            presentMode == VK_PRESENT_MODE_MAILBOX_KHR ? "MAILBOX" : "FIFO",
            actualCount, displayTimingSupported_,
            static_cast<unsigned long long>(refresh.refreshDuration), presentSamplesSupported_, selected.format);
        for (VkImage image : swapchainImages_)
            swapchainViews_.push_back(createImageView(image, swapchainFormat_));
        createPresentationPipeline();
        for (VkImageView view : swapchainViews_) {
            VkFramebufferCreateInfo framebufferInfo{
                VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
            framebufferInfo.renderPass = renderPass_;
            framebufferInfo.attachmentCount = 1;
            framebufferInfo.pAttachments = &view;
            framebufferInfo.width = swapchainExtent_.width;
            framebufferInfo.height = swapchainExtent_.height;
            framebufferInfo.layers = 1;
            VkFramebuffer framebuffer = VK_NULL_HANDLE;
            require(vkCreateFramebuffer(
                        device_, &framebufferInfo, nullptr, &framebuffer),
                    "vkCreateFramebuffer");
            framebuffers_.push_back(framebuffer);
        }
    }

    VkResult presentWithTiming(VkPresentInfoKHR& present)
    {
        VkPresentTimeGOOGLE time{nextPresentId_++, 0};
        VkPresentTimesInfoGOOGLE timing{VK_STRUCTURE_TYPE_PRESENT_TIMES_INFO_GOOGLE};
        if (displayTimingSupported_) {
            timing.swapchainCount = 1;
            timing.pTimes = &time;
            present.pNext = &timing;
        }
        VkResult result = vkQueuePresentKHR(queue_, &present);
        present.pNext = nullptr;
        if ((result == VK_SUCCESS || result == VK_SUBOPTIMAL_KHR) &&
            getPastPresentationTiming_ != nullptr && time.presentID % 30 == 0 &&
            __android_log_is_loggable(ANDROID_LOG_DEBUG, "CameraPresentation", ANDROID_LOG_INFO)) {
            std::array<VkPastPresentationTimingGOOGLE, 64> history{};
            uint32_t count = static_cast<uint32_t>(history.size());
            VkResult queried = getPastPresentationTiming_(device_, swapchain_, &count, history.data());
            if (queried == VK_SUCCESS || queried == VK_INCOMPLETE) {
                for (uint32_t index = 0; index < count; ++index) {
                    const auto& entry = history[index];
                    recordNativeDiagnostic(ANDROID_LOG_DEBUG, "CameraPresentation",
                        "present_id=%u actual_ns=%llu earliest_ns=%llu margin_ns=%llu",
                        entry.presentID,
                        static_cast<unsigned long long>(entry.actualPresentTime),
                        static_cast<unsigned long long>(entry.earliestPresentTime),
                        static_cast<unsigned long long>(entry.presentMargin));
                }
            }
        }
        return result;
    }

    static VkCompositeAlphaFlagBitsKHR chooseCompositeAlpha(
        const VkSurfaceCapabilitiesKHR& capabilities)
    {
        constexpr std::array<VkCompositeAlphaFlagBitsKHR, 4> choices{{
            VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR,
            VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR,
            VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR,
            VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR}};
        for (VkCompositeAlphaFlagBitsKHR choice : choices) {
            if ((capabilities.supportedCompositeAlpha & choice) != 0)
                return choice;
        }
        return VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
    }

    void createPresentationPipeline()
    {
        VkAttachmentDescription attachment{};
        attachment.format = swapchainFormat_;
        attachment.samples = VK_SAMPLE_COUNT_1_BIT;
        attachment.loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
        attachment.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
        attachment.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        attachment.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        VkAttachmentReference reference{0,
            VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL};
        VkSubpassDescription subpass{};
        subpass.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
        subpass.colorAttachmentCount = 1;
        subpass.pColorAttachments = &reference;
        VkSubpassDependency dependency{};
        dependency.srcSubpass = VK_SUBPASS_EXTERNAL;
        dependency.dstSubpass = 0;
        dependency.srcStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        dependency.dstStageMask = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        dependency.dstAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        VkRenderPassCreateInfo renderInfo{
            VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO};
        renderInfo.attachmentCount = 1;
        renderInfo.pAttachments = &attachment;
        renderInfo.subpassCount = 1;
        renderInfo.pSubpasses = &subpass;
        renderInfo.dependencyCount = 1;
        renderInfo.pDependencies = &dependency;
        require(vkCreateRenderPass(
                    device_, &renderInfo, nullptr, &renderPass_),
                "vkCreateRenderPass");

        VkPushConstantRange pushRange{
            VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(float) * 12};
        VkPipelineLayoutCreateInfo layoutInfo{
            VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
        layoutInfo.setLayoutCount = 1;
        layoutInfo.pSetLayouts = &presentDescriptorLayout_;
        layoutInfo.pushConstantRangeCount = 1;
        layoutInfo.pPushConstantRanges = &pushRange;
        require(vkCreatePipelineLayout(
                    device_, &layoutInfo, nullptr, &presentPipelineLayout_),
                "vkCreatePipelineLayout");

        presentPipeline_ = createGraphicsProgram(kPresentFragmentSpirv.data(), kPresentFragmentSpirv.size(),
            renderPass_, presentPipelineLayout_, nullptr);
    }

    VkPipeline createGraphicsProgram(const uint32_t* code, size_t wordCount,
                                     VkRenderPass renderPass, VkPipelineLayout layout,
                                     const VkSpecializationInfo* specialization, bool blending = false)
    {
        VkShaderModule vertex = makeShader(
            device_, kPresentVertexSpirv.data(), kPresentVertexSpirv.size());
        VkShaderModule fragment = VK_NULL_HANDLE;
        try {
            fragment = makeShader(device_, code, wordCount);
        } catch (...) {
            vkDestroyShaderModule(device_, vertex, nullptr);
            throw;
        }
        std::array<VkPipelineShaderStageCreateInfo, 2> stages{};
        stages[0].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        stages[0].stage = VK_SHADER_STAGE_VERTEX_BIT;
        stages[0].module = vertex;
        stages[0].pName = "main";
        stages[1].sType = VK_STRUCTURE_TYPE_PIPELINE_SHADER_STAGE_CREATE_INFO;
        stages[1].stage = VK_SHADER_STAGE_FRAGMENT_BIT;
        stages[1].module = fragment;
        stages[1].pName = "main";
        stages[1].pSpecializationInfo = specialization;
        VkPipelineVertexInputStateCreateInfo vertexInput{
            VK_STRUCTURE_TYPE_PIPELINE_VERTEX_INPUT_STATE_CREATE_INFO};
        VkPipelineInputAssemblyStateCreateInfo assembly{
            VK_STRUCTURE_TYPE_PIPELINE_INPUT_ASSEMBLY_STATE_CREATE_INFO};
        assembly.topology = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
        VkPipelineViewportStateCreateInfo viewport{
            VK_STRUCTURE_TYPE_PIPELINE_VIEWPORT_STATE_CREATE_INFO};
        viewport.viewportCount = 1;
        viewport.scissorCount = 1;
        VkPipelineRasterizationStateCreateInfo raster{
            VK_STRUCTURE_TYPE_PIPELINE_RASTERIZATION_STATE_CREATE_INFO};
        raster.polygonMode = VK_POLYGON_MODE_FILL;
        raster.cullMode = VK_CULL_MODE_NONE;
        raster.frontFace = VK_FRONT_FACE_COUNTER_CLOCKWISE;
        raster.lineWidth = 1.0f;
        VkPipelineMultisampleStateCreateInfo multisample{
            VK_STRUCTURE_TYPE_PIPELINE_MULTISAMPLE_STATE_CREATE_INFO};
        multisample.rasterizationSamples = VK_SAMPLE_COUNT_1_BIT;
        VkPipelineColorBlendAttachmentState blendAttachment{};
        blendAttachment.colorWriteMask =
            VK_COLOR_COMPONENT_R_BIT | VK_COLOR_COMPONENT_G_BIT |
            VK_COLOR_COMPONENT_B_BIT | VK_COLOR_COMPONENT_A_BIT;
        if (blending) {
            blendAttachment.blendEnable = VK_TRUE;
            blendAttachment.srcColorBlendFactor = VK_BLEND_FACTOR_SRC_ALPHA;
            blendAttachment.dstColorBlendFactor = VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA;
            blendAttachment.colorBlendOp = VK_BLEND_OP_ADD;
            blendAttachment.srcAlphaBlendFactor = VK_BLEND_FACTOR_ZERO;
            blendAttachment.dstAlphaBlendFactor = VK_BLEND_FACTOR_ONE;
            blendAttachment.alphaBlendOp = VK_BLEND_OP_ADD;
        }
        VkPipelineColorBlendStateCreateInfo blend{
            VK_STRUCTURE_TYPE_PIPELINE_COLOR_BLEND_STATE_CREATE_INFO};
        blend.attachmentCount = 1;
        blend.pAttachments = &blendAttachment;
        std::array<VkDynamicState, 2> dynamicStates{
            VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR};
        VkPipelineDynamicStateCreateInfo dynamic{
            VK_STRUCTURE_TYPE_PIPELINE_DYNAMIC_STATE_CREATE_INFO};
        dynamic.dynamicStateCount = static_cast<uint32_t>(dynamicStates.size());
        dynamic.pDynamicStates = dynamicStates.data();
        VkGraphicsPipelineCreateInfo pipelineInfo{
            VK_STRUCTURE_TYPE_GRAPHICS_PIPELINE_CREATE_INFO};
        pipelineInfo.stageCount = static_cast<uint32_t>(stages.size());
        pipelineInfo.pStages = stages.data();
        pipelineInfo.pVertexInputState = &vertexInput;
        pipelineInfo.pInputAssemblyState = &assembly;
        pipelineInfo.pViewportState = &viewport;
        pipelineInfo.pRasterizationState = &raster;
        pipelineInfo.pMultisampleState = &multisample;
        pipelineInfo.pColorBlendState = &blend;
        pipelineInfo.pDynamicState = &dynamic;
        pipelineInfo.layout = layout;
        pipelineInfo.renderPass = renderPass;
        PipelineCreationFeedback feedback(&pipelineCreationStats_);
        pipelineInfo.pNext = feedback.info();
        VkPipeline pipeline = VK_NULL_HANDLE;
        VkResult result = vkCreateGraphicsPipelines(
            device_, pipelineCache_.handle, 1, &pipelineInfo, nullptr,
            &pipeline);
        vkDestroyShaderModule(device_, fragment, nullptr);
        vkDestroyShaderModule(device_, vertex, nullptr);
        require(result, "vkCreateGraphicsPipelines");
        feedback.record();
        pipelineCache_.markDirty();
        return pipeline;
    }

    void acquireRawForCompute(VkCommandBuffer commandBuffer, const Frame& frame)
    {
        const VkPipelineStageFlags shaderStage = VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT |
            (frame.rasterRaw ? VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT : 0);
        if (frame.rawImportKind == RawImportKind::Image) {
            VkImageMemoryBarrier barrier{
                VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            barrier.srcAccessMask = 0;
            barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            barrier.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
            barrier.newLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_FOREIGN_EXT;
            barrier.dstQueueFamilyIndex = queueFamily_;
            barrier.image = frame.importedImage;
            barrier.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
            barrier.subresourceRange.levelCount = 1;
            barrier.subresourceRange.layerCount = 1;
            vkCmdPipelineBarrier(
                commandBuffer, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                shaderStage, 0, 0, nullptr,
                0, nullptr, 1, &barrier);
            return;
        }

        VkBufferMemoryBarrier barrier{
            VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        barrier.srcAccessMask = VK_ACCESS_HOST_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.buffer = sourceRawBuffer(frame);
        barrier.offset = 0;
        barrier.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(
            commandBuffer, VK_PIPELINE_STAGE_HOST_BIT,
            shaderStage, 0, 0, nullptr,
            1, &barrier, 0, nullptr);
    }

    void releaseRawFromCompute(VkCommandBuffer commandBuffer, const Frame& frame)
    {
        if (frame.rawImportKind == RawImportKind::Image) {
            VkImageMemoryBarrier barrier{
                VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            barrier.srcAccessMask = VK_ACCESS_SHADER_READ_BIT;
            barrier.dstAccessMask = 0;
            barrier.oldLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            barrier.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            barrier.srcQueueFamilyIndex = queueFamily_;
            barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_FOREIGN_EXT;
            barrier.image = frame.importedImage;
            barrier.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
            barrier.subresourceRange.levelCount = 1;
            barrier.subresourceRange.layerCount = 1;
            vkCmdPipelineBarrier(
                commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT |
                    (frame.rasterRaw ? VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT : 0),
                VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, 0, 0, nullptr,
                0, nullptr, 1, &barrier);
            return;
        }

        return;
    }

    // Copies the RAW crop into the recovered mosaic and rebuilds its clipped samples there.
    void recordHighlightRecovery(VkCommandBuffer commandBuffer, size_t input,
                                 camera_gpu::ComputeRecorder& recorder)
    {
        recorder.bindPipeline(commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
            amazePipelines_[amazePipelinePattern_][input][AmazeHrInput]);
        recorder.bindDescriptors(commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
            amazePipelineLayout_, 0, 1, &amazeDescriptorSets_[AmazeHrInput], 0, nullptr);
        recorder.dispatch(commandBuffer,
            (recoveredMosaicStride() / 2u + amazeWorkgroup_.x - 1) / amazeWorkgroup_.x,
            (amazeHeight_ + amazeWorkgroup_.y - 1) / amazeWorkgroup_.y, 1);
        VkBufferMemoryBarrier mosaic{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        mosaic.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        mosaic.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        mosaic.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        mosaic.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        mosaic.buffer = recoveredMosaicBuffer_;
        mosaic.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 1, &mosaic, 0, nullptr);
        highlightRecovery_.record(commandBuffer, highlightRecoveryFrame_, recoveredMosaicBuffer_, 0);
        if (!highlightRecovery_.error().empty())
            throw std::runtime_error("Highlight recovery failed: " + highlightRecovery_.error());
        mosaic.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 1, &mosaic, 0, nullptr);
    }

    void recordAmazeStages(VkCommandBuffer commandBuffer, Frame& frame, camera_gpu::ComputeRecorder& recorder)
    {
        std::array<VkImageMemoryBarrier, 1> initialize{};
        for (size_t i = 0; i < initialize.size(); ++i) {
            auto& barrier = initialize[i];
            barrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
            barrier.srcAccessMask = amazeLayoutsInitialized_ ? VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT : 0;
            barrier.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            barrier.oldLayout = amazeLayoutsInitialized_ ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            barrier.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            barrier.image = amazeDemosaicImage_;
            barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        }
        VkMemoryBarrier workReady{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        workReady.srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        workReady.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        vkCmdPipelineBarrier(commandBuffer,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 1, &workReady, 0, nullptr,
            static_cast<uint32_t>(initialize.size()), initialize.data());
        amazeLayoutsInitialized_ = true;
        const size_t input = processedRawKind(frame) == RawImportKind::Image ? AmazeImageInput : AmazeBufferInput;
        if (captureHighlightRecovery_) recordHighlightRecovery(commandBuffer, input, recorder);
        VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        ready.srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        for (uint32_t y = 0; y < amazeHeight_; y += kAmazeTileCore) {
            for (uint32_t x = 0; x < amazeWidth_; x += kAmazeTileCore) {
                std::array<int32_t, 4> tile{
                    static_cast<int32_t>(x) - static_cast<int32_t>(kAmazeTileHalo),
                    static_cast<int32_t>(y) - static_cast<int32_t>(kAmazeTileHalo),
                    static_cast<int32_t>(std::min(kAmazeTileCore, amazeWidth_ - x) + 2 * kAmazeTileHalo),
                    static_cast<int32_t>(std::min(kAmazeTileCore, amazeHeight_ - y) + 2 * kAmazeTileHalo)};
                recorder.push(commandBuffer, amazePipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(tile), tile.data());
                for (size_t stage = 0; stage <= AmazeOutput; ++stage) {
                    recorder.bindPipeline(commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                        amazePipelines_[amazePipelinePattern_][input][stage]);
                    recorder.bindDescriptors(commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                        amazePipelineLayout_, 0, 1, &amazeDescriptorSets_[stage], 0, nullptr);
                    recorder.dispatch(commandBuffer,
                        (static_cast<uint32_t>(tile[2]) + amazeWorkgroup_.x - 1) / amazeWorkgroup_.x,
                        (static_cast<uint32_t>(tile[3]) + amazeWorkgroup_.y - 1) / amazeWorkgroup_.y, 1);
                    vkCmdPipelineBarrier(commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                        VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 1, &ready, 0, nullptr, 0, nullptr);
                }
            }
        }
    }

    struct ChromaPushConstants {
        int32_t width;
        int32_t height;
        float sharpenAmount;
        float sharpenRadius;
        float sharpenThreshold;
        float chromaDenoiseStrength;
        float nlmStrength;
        float localContrastStrength;
        float pixelSizeX;
        float pixelSizeY;
        int32_t colorSpace;
        float noiseProfileS;
        float noiseProfileO;
        float wbR;
        float wbG;
        float wbB;
    };
    static_assert(sizeof(ChromaPushConstants) == 64);

    struct FocusPushConstants {
        int32_t width, height;
        float strength, noiseS, noiseO, lumaVarianceGain, quantization;
    };
    static_assert(sizeof(FocusPushConstants) == 28);

    void destroyShadowResources(Frame& frame)
    {
        auto& shadows = frame.shadows;
        if (shadows.pool) vkDestroyDescriptorPool(device_, shadows.pool, nullptr);
        if (shadows.framebuffer) vkDestroyFramebuffer(device_, shadows.framebuffer, nullptr);
        destroyPreviewTexture(shadows.source);
        for (auto& image : shadows.mask) destroyPreviewTexture(image);
        shadows = {};
        frame.computeDescriptorsDirty = true;
    }

    void ensureShadowPipelines(bool preview)
    {
        for (size_t i = 0; i < 2; ++i) {
            if (!shadowDescriptorLayouts_[i]) {
                std::array<VkDescriptorSetLayoutBinding, 3> bindings{};
                for (uint32_t j = 0; j < bindings.size(); ++j)
                    bindings[j] = {j, i == 0 && j == 0 ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
                        : VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
                VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
                info.bindingCount = i == 0 ? 2 : 3;
                info.pBindings = bindings.data();
                require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &shadowDescriptorLayouts_[i]),
                    "Shadow mask descriptor layout");
            }
            if (!shadowPipelineLayouts_[i]) {
                VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, i == 0 ? 8u : 24u};
                VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
                info.setLayoutCount = 1;
                info.pSetLayouts = &shadowDescriptorLayouts_[i];
                info.pushConstantRangeCount = 1;
                info.pPushConstantRanges = &range;
                require(vkCreatePipelineLayout(device_, &info, nullptr, &shadowPipelineLayouts_[i]),
                    "Shadow mask pipeline layout");
            }
            if (!shadowPipelines_[i]) shadowPipelines_[i] = i == 0
                ? createComputeProgram(kShadowLumaSpirv.data(), kShadowLumaSpirv.size(), nullptr, shadowPipelineLayouts_[i])
                : createComputeProgram(kShadowBilateralSpirv.data(), kShadowBilateralSpirv.size(), nullptr, shadowPipelineLayouts_[i]);
        }
        if (preview && !shadowColorPipeline_)
            shadowColorPipeline_ = createComputeProgram(kShadowColorSpirv.data(), kShadowColorSpirv.size(), nullptr);
    }

    void ensureShadowResources(Frame& frame, uint32_t width, uint32_t height, bool preview)
    {
        ensureShadowPipelines(preview);
        auto& shadows = frame.shadows;
        if (shadows.pool && shadows.fullWidth == width && shadows.fullHeight == height) return;
        destroyShadowResources(frame);
        shadows.fullWidth = width;
        shadows.fullHeight = height;
        const uint32_t fullWidth = std::max(width, 16u), fullHeight = std::max(height, 16u);
        const float scale = std::min(1.0f, (preview ? 960.0f : 2048.0f) / std::max(fullWidth, fullHeight));
        const uint32_t guideWidth = std::max(16u, static_cast<uint32_t>(fullWidth * scale) & ~15u);
        const uint32_t guideHeight = std::max(16u, static_cast<uint32_t>(fullHeight * scale) & ~15u);
        for (auto& image : shadows.mask)
            ensurePreviewTexture(image, guideWidth, guideHeight, VK_FORMAT_R16_SFLOAT,
                VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
        if (preview) {
            ensurePreviewTexture(shadows.source, width, height, VK_FORMAT_R16G16B16A16_SFLOAT,
                VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT |
                    (frame.processingFramebuffer ? VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT : 0));
            if (frame.processingFramebuffer) {
                VkFramebufferCreateInfo info{VK_STRUCTURE_TYPE_FRAMEBUFFER_CREATE_INFO};
                info.renderPass = rawRenderPass_;
                info.attachmentCount = 1;
                info.pAttachments = &shadows.source.view;
                info.width = width;
                info.height = height;
                info.layers = 1;
                require(vkCreateFramebuffer(device_, &info, nullptr, &shadows.framebuffer), "Shadow source framebuffer");
            }
        }
        const VkDescriptorPoolSize sizes[] = {
            {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 4}, {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 3},
            {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 9}, {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 6}};
        VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
        pool.maxSets = 4;
        pool.poolSizeCount = 4;
        pool.pPoolSizes = sizes;
        require(vkCreateDescriptorPool(device_, &pool, nullptr, &shadows.pool), "Shadow mask descriptor pool");
        const VkDescriptorSetLayout layouts[] = {shadowDescriptorLayouts_[0], shadowDescriptorLayouts_[1],
            shadowDescriptorLayouts_[1], computeDescriptorLayout_};
        VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
        allocate.descriptorPool = shadows.pool;
        allocate.descriptorSetCount = 4;
        allocate.pSetLayouts = layouts;
        require(vkAllocateDescriptorSets(device_, &allocate, shadows.descriptors.data()), "Shadow mask descriptors");
    }

    void updateShadowDescriptors(Frame& frame, bool preview)
    {
        auto& shadows = frame.shadows;
        const auto writeImage = [&](VkDescriptorSet set, uint32_t binding, VkImageView image, bool sampled) {
            VkDescriptorImageInfo info{sampled ? sampler_ : VK_NULL_HANDLE, image, VK_IMAGE_LAYOUT_GENERAL};
            VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
            write.dstSet = set;
            write.dstBinding = binding;
            write.descriptorCount = 1;
            write.descriptorType = sampled ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER : VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
            write.pImageInfo = &info;
            vkUpdateDescriptorSets(device_, 1, &write, 0, nullptr);
        };
        if (!preview) writeImage(frame.computeDescriptor, 12,
            frame.shadowStrength > 0.001f ? shadows.mask[2].view : captureDemosaicView(), true);
        if (frame.shadowStrength <= 0.001f) return;
        writeImage(shadows.descriptors[0], 0, preview ? shadows.source.view : captureDemosaicView(), true);
        writeImage(shadows.descriptors[0], 1, shadows.mask[0].view, false);
        for (size_t i = 0; i < 2; ++i) {
            writeImage(shadows.descriptors[i + 1], 0, shadows.mask[i].view, false);
            writeImage(shadows.descriptors[i + 1], 1, shadows.mask[0].view, false);
            writeImage(shadows.descriptors[i + 1], 2, shadows.mask[i + 1].view, false);
        }
        if (preview) {
            for (uint32_t binding : {1u, 3u, 4u, 6u}) {
                VkCopyDescriptorSet copy{VK_STRUCTURE_TYPE_COPY_DESCRIPTOR_SET};
                copy.srcSet = frame.computeDescriptor;
                copy.dstSet = shadows.descriptors[3];
                copy.srcBinding = copy.dstBinding = binding;
                copy.descriptorCount = 1;
                vkUpdateDescriptorSets(device_, 0, nullptr, 1, &copy);
            }
            writeImage(shadows.descriptors[3], 2, frame.processingView, false);
            writeImage(shadows.descriptors[3], 7, shadows.source.view, true);
            writeImage(shadows.descriptors[3], 12, shadows.mask[2].view, true);
        }
    }

    void recordShadowGuide(VkCommandBuffer command, ShadowResources& shadows)
    {
        for (auto& image : shadows.mask) {
            VkImageMemoryBarrier barrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            barrier.srcAccessMask = image.initialized ? VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT : 0;
            barrier.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            barrier.oldLayout = image.initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            barrier.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            barrier.srcQueueFamilyIndex = barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            barrier.image = image.image;
            barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            vkCmdPipelineBarrier(command, image.initialized ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &barrier);
            image.initialized = true;
        }
        const uint32_t width = shadows.mask[0].width, height = shadows.mask[0].height;
        struct PushConstants {
            int32_t width, height, horizontal, radius;
            float sigmaSpatial, sigmaRange;
        } pc{};
        pc.width = static_cast<int32_t>(width);
        pc.height = static_cast<int32_t>(height);
        const float guideScale = std::min(static_cast<float>(width) / std::max(shadows.fullWidth, 1u),
            static_cast<float>(height) / std::max(shadows.fullHeight, 1u));
        pc.radius = std::clamp(static_cast<int>(std::round(20.0f * guideScale)), 4, 20);
        pc.sigmaSpatial = std::max(2.0f, 9.0f * guideScale);
        pc.sigmaRange = 0.16f;
        for (size_t i = 0; i < 3; ++i) {
            const size_t pipeline = i == 0 ? 0 : 1;
            pc.horizontal = i == 1 ? 1 : 0;
            vkCmdBindPipeline(command, VK_PIPELINE_BIND_POINT_COMPUTE, shadowPipelines_[pipeline]);
            vkCmdBindDescriptorSets(command, VK_PIPELINE_BIND_POINT_COMPUTE, shadowPipelineLayouts_[pipeline],
                0, 1, &shadows.descriptors[i], 0, nullptr);
            vkCmdPushConstants(command, shadowPipelineLayouts_[pipeline], VK_SHADER_STAGE_COMPUTE_BIT,
                0, i == 0 ? 8 : sizeof(pc), &pc);
            vkCmdDispatch(command, (width + 15) / 16, (height + 15) / 16, 1);
            VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            ready.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                0, 1, &ready, 0, nullptr, 0, nullptr);
        }
    }

    void ensureAverageResources(Frame& frame)
    {
        if (!averageDescriptorLayout_) {
            std::array<VkDescriptorSetLayoutBinding, 2> bindings{{
                {0, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = static_cast<uint32_t>(bindings.size());
            info.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &averageDescriptorLayout_), "Average descriptor layout");
        }
        if (!averagePipelineLayout_) {
            VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, 2 * sizeof(int32_t)};
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &averageDescriptorLayout_;
            info.pushConstantRangeCount = 1;
            info.pPushConstantRanges = &range;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &averagePipelineLayout_), "Average pipeline layout");
        }
        if (!averagePipeline_)
            averagePipeline_ = createComputeProgram(kPreviewAverageSpirv.data(), kPreviewAverageSpirv.size(), nullptr, averagePipelineLayout_);
        ensurePreviewTexture(averageHistory_, processingWidth_, processingHeight_, VK_FORMAT_R16G16B16A16_SFLOAT,
            VK_IMAGE_USAGE_STORAGE_BIT);
        if (!frame.averagePool) {
            VkDescriptorPoolSize size{VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 2};
            VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            pool.maxSets = 1;
            pool.poolSizeCount = 1;
            pool.pPoolSizes = &size;
            require(vkCreateDescriptorPool(device_, &pool, nullptr, &frame.averagePool), "Average descriptor pool");
            VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            allocate.descriptorPool = frame.averagePool;
            allocate.descriptorSetCount = 1;
            allocate.pSetLayouts = &averageDescriptorLayout_;
            require(vkAllocateDescriptorSets(device_, &allocate, &frame.averageDescriptor), "Average descriptor");
        }
        std::array<VkDescriptorImageInfo, 2> images{{
            {VK_NULL_HANDLE, frame.processingView, VK_IMAGE_LAYOUT_GENERAL},
            {VK_NULL_HANDLE, averageHistory_.view, VK_IMAGE_LAYOUT_GENERAL}}};
        std::array<VkWriteDescriptorSet, 2> writes{};
        for (uint32_t binding = 0; binding < 2; ++binding) {
            writes[binding].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            writes[binding].dstSet = frame.averageDescriptor;
            writes[binding].dstBinding = binding;
            writes[binding].descriptorCount = 1;
            writes[binding].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
            writes[binding].pImageInfo = &images[binding];
        }
        vkUpdateDescriptorSets(device_, 2, writes.data(), 0, nullptr);
    }

    bool prepareAverage(Frame& frame, int64_t group, int index, int count, int64_t revision,
                        const GeometryParameters& geometry, bool lightweight)
    {
        // A frame that is only measured is processed but not shown, and leaves any average in progress alone.
        if (count == 0) return false;
        if (count <= 1) { averageLastIndex_ = -1; return true; }
        // Each capture is already warped into its stabilized output coordinates.
        // Motion changes between captures must not discard the average in progress.
        auto averageGeometry = geometry;
        std::memset(averageGeometry.stabilizationRows, 0, sizeof(averageGeometry.stabilizationRows));
        const bool valid = index == 0 || (averageHistory_.initialized && group == averageGroup_ &&
            index == averageLastIndex_ + 1 && revision == averageRevision_ && count == averageCount_ &&
            lightweight == averageLightweight_ &&
            frame.recordingDownsample == averageRecordingDownsample_ &&
            frame.recordingNative == averageRecordingNative_ &&
            frame.recordingTile == averageRecordingTile_ &&
            std::memcmp(&averageGeometry, &averageGeometry_, sizeof(averageGeometry)) == 0);
        frame.averageIndex = valid ? index : 0;
        averageLastIndex_ = valid ? index : -1;
        averageGroup_ = group;
        averageRevision_ = revision;
        averageCount_ = count;
        averageGeometry_ = averageGeometry;
        averageLightweight_ = lightweight;
        averageRecordingDownsample_ = frame.recordingDownsample;
        averageRecordingNative_ = frame.recordingNative;
        averageRecordingTile_ = frame.recordingTile;
        return valid && index == count - 1;
    }

    void recordAverage(Frame& frame)
    {
        if (frame.averageCount <= 1) return;
        VkImageMemoryBarrier history{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        history.srcAccessMask = averageHistory_.initialized ? VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT : 0;
        history.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        history.oldLayout = averageHistory_.initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
        history.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        history.srcQueueFamilyIndex = history.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        history.image = averageHistory_.image;
        history.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        ready.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT;
        ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        vkCmdPipelineBarrier(frame.rawCommandBuffer,
            VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            0, 1, &ready, 0, nullptr, 1, &history);
        vkCmdBindPipeline(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, averagePipeline_);
        vkCmdBindDescriptorSets(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, averagePipelineLayout_,
            0, 1, &frame.averageDescriptor, 0, nullptr);
        const int32_t parameters[] = {frame.averageIndex, frame.averageEncodeSdr};
        vkCmdPushConstants(frame.rawCommandBuffer, averagePipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT,
            0, sizeof(parameters), parameters);
        vkCmdDispatch(frame.rawCommandBuffer, (processingWidth_ + 15) / 16, (processingHeight_ + 15) / 16, 1);
        ready.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        vkCmdPipelineBarrier(frame.rawCommandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            0, 1, &ready, 0, nullptr, 0, nullptr);
        averageHistory_.initialized = true;
    }

    struct VideoChromaParameters {
        float strength;
        float noiseS;
        float noiseO;
        int32_t encodeSdr;
        float varianceWeights[4];
        int32_t spacing;
    };

    static int videoChromaPassCount(float strength)
    {
        return std::clamp(static_cast<int>(std::ceil(strength * 3.0f)), 1, 3);
    }

    static PreviewTexture& videoChromaResult(Frame& frame)
    {
        return videoChromaPassCount(frame.videoChromaStrength) == 2 ? frame.videoChromaTemporary : frame.videoChromaOutput;
    }

    struct StabilizedWarpParameters {
        float origin[2];
        float covered[2];
        float rawSize[2];
        int32_t outputSize[2];
        int32_t sourceSize[2];
    };

    // These follow the stabilization functions in frame_geometry.glsl, so the colour step
    // covers every sensor position the warp will read this frame.
    static void stabilizationCameraPoint(const GeometryParameters& g, float u, float v, float& x, float& y)
    {
        const float* k = g.stabilizationIntrinsics;
        y = (v - k[3]) / k[1];
        x = (u - k[2] - g.stabilizationRadial[0] * y) / k[0];
    }

    static void stabilizationSensorPoint(const GeometryParameters& g, float x, float y, float& u, float& v)
    {
        const float* k = g.stabilizationIntrinsics;
        u = k[0] * x + g.stabilizationRadial[0] * y + k[2];
        v = k[1] * y + k[3];
    }

    static void stabilizationDistortPoint(const GeometryParameters& g, float x, float y, float& dx, float& dy)
    {
        const float* k = g.stabilizationRadial + 1;
        const float* t = g.stabilizationTangential;
        const float r2 = x * x + y * y;
        const float radial = 1.0f + r2 * (k[0] + r2 * (k[1] + r2 * k[2]));
        dx = x * radial + 2.0f * x * y * t[0] + t[1] * (r2 + 2.0f * x * x);
        dy = y * radial + 2.0f * x * y * t[1] + t[0] * (r2 + 2.0f * y * y);
    }

    static void stabilizeSourceUv(const GeometryParameters& g, float& u, float& v)
    {
        if (g.stabilization[0] < 0.5f) return;
        const bool distorted = g.stabilization[3] > 0.5f;
        float px = u, py = v;
        if (distorted) {
            float ox = 0.0f, oy = 0.0f;
            stabilizationCameraPoint(g, u, v, ox, oy);
            float x = ox, y = oy;
            const float* k = g.stabilizationRadial + 1;
            const float* t = g.stabilizationTangential;
            for (int iteration = 0; iteration < 6; ++iteration) {
                const float r2 = x * x + y * y;
                const float radial = 1.0f + r2 * (k[0] + r2 * (k[1] + r2 * k[2]));
                const float derivative = k[0] + r2 * (2.0f * k[1] + 3.0f * r2 * k[2]);
                float dx = 0.0f, dy = 0.0f;
                stabilizationDistortPoint(g, x, y, dx, dy);
                const float ex = dx - ox, ey = dy - oy;
                const float xx = radial + 2.0f * x * x * derivative + 2.0f * t[0] * y + 6.0f * t[1] * x;
                const float yy = radial + 2.0f * y * y * derivative + 6.0f * t[0] * y + 2.0f * t[1] * x;
                const float xy = 2.0f * x * y * derivative + 2.0f * t[0] * x + 2.0f * t[1] * y;
                const float determinant = std::max(xx * yy - xy * xy, 0.00000001f);
                x -= (yy * ex - xy * ey) / determinant;
                y -= (xx * ey - xy * ex) / determinant;
            }
            stabilizationSensorPoint(g, x, y, px, py);
        }
        float su = u, sv = v;
        for (int iteration = 0; iteration < 3; ++iteration) {
            const float band = std::clamp((sv - g.stabilization[1]) / g.stabilization[2] * 32.0f, 0.0f, 32.0f);
            const int row = std::min(static_cast<int>(std::floor(band)), 31);
            const float fraction = band - static_cast<float>(row);
            float mixed[3][3];
            for (int r = 0; r < 3; ++r)
                for (int c = 0; c < 3; ++c)
                    mixed[r][c] = g.stabilizationRows[row][r][c] +
                        (g.stabilizationRows[row + 1][r][c] - g.stabilizationRows[row][r][c]) * fraction;
            const float w = std::max(mixed[2][0] * px + mixed[2][1] * py + mixed[2][2], 0.00000001f);
            su = (mixed[0][0] * px + mixed[0][1] * py + mixed[0][2]) / w;
            sv = (mixed[1][0] * px + mixed[1][1] * py + mixed[1][2]) / w;
            if (distorted) {
                float x = 0.0f, y = 0.0f, dx = 0.0f, dy = 0.0f;
                stabilizationCameraPoint(g, su, sv, x, y);
                stabilizationDistortPoint(g, x, y, dx, dy);
                stabilizationSensorPoint(g, dx, dy, su, sv);
            }
        }
        u = std::clamp(su, g.stabilizationBounds[0], g.stabilizationBounds[0] + g.stabilizationBounds[2]);
        v = std::clamp(sv, g.stabilizationBounds[1], g.stabilizationBounds[1] + g.stabilizationBounds[3]);
    }

    void ensureStabilizedWarpPipeline()
    {
        if (!stabilizedWarpDescriptorLayout_) {
            const VkDescriptorSetLayoutBinding bindings[] = {
                {0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {2, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {3, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = 4;
            info.pBindings = bindings;
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &stabilizedWarpDescriptorLayout_),
                "Stabilized warp descriptor layout");
        }
        if (!stabilizedWarpPipelineLayout_) {
            VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(StabilizedWarpParameters)};
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &stabilizedWarpDescriptorLayout_;
            info.pushConstantRangeCount = 1;
            info.pPushConstantRanges = &range;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &stabilizedWarpPipelineLayout_),
                "Stabilized warp pipeline layout");
        }
        if (!stabilizedWarpPipeline_)
            stabilizedWarpPipeline_ = createComputeProgram(kStabilizedWarpSpirv.data(), kStabilizedWarpSpirv.size(),
                nullptr, stabilizedWarpPipelineLayout_);
        if (!stabilizedGridPipeline_)
            stabilizedGridPipeline_ = createComputeProgram(kStabilizedWarpGridSpirv.data(), kStabilizedWarpGridSpirv.size(),
                nullptr, stabilizedWarpPipelineLayout_);
    }

    // Finds the sensor area the stabilized output reads this frame and prepares the colour step to
    // fill it at the output's pixel density. A native step keeps one sensor pixel per pixel.
    void prepareStabilizedStage(Frame& frame, const GeometryParameters& geometry, const RawParameters& raw,
                                float scale, bool native)
    {
        auto& stage = frame.stabilizedStage;
        ensureStabilizedWarpPipeline();
        float minU = std::numeric_limits<float>::max(), minV = minU;
        float maxU = -minU, maxV = -minU;
        constexpr int kEdgeSamples = 32;
        for (int edge = 0; edge < 4; ++edge) {
            for (int index = 0; index <= kEdgeSamples; ++index) {
                const float t = static_cast<float>(index) / kEdgeSamples;
                const float su = edge < 2 ? t : edge == 2 ? 0.0f : 1.0f;
                const float sv = edge < 2 ? (edge == 0 ? 0.0f : 1.0f) : t;
                float u = geometry.sourceCrop[0] + su * geometry.sourceCrop[2];
                float v = geometry.sourceCrop[1] + sv * geometry.sourceCrop[3];
                stabilizeSourceUv(geometry, u, v);
                minU = std::min(minU, u);
                maxU = std::max(maxU, u);
                minV = std::min(minV, v);
                maxV = std::max(maxV, v);
            }
        }
        const float width = static_cast<float>(raw.dimensions[0]);
        const float height = static_cast<float>(raw.dimensions[1]);
        // Room for the demosaic neighborhood and the warp's filtered read.
        const float margin = 2.0f * scale + 4.0f;
        const int32_t rawRight = geometry.rawBounds[0] + geometry.rawBounds[2];
        const int32_t rawBottom = geometry.rawBounds[1] + geometry.rawBounds[3];
        const int32_t left = std::max(geometry.rawBounds[0], static_cast<int32_t>(std::floor(minU * width - margin))) & ~1;
        const int32_t top = std::max(geometry.rawBounds[1], static_cast<int32_t>(std::floor(minV * height - margin))) & ~1;
        const int32_t right = std::max(left + 4, std::min(rawRight, static_cast<int32_t>(std::ceil(maxU * width + margin))));
        const int32_t bottom = std::max(top + 4, std::min(rawBottom, static_cast<int32_t>(std::ceil(maxV * height + margin))));
        const uint32_t outputWidth = native ? static_cast<uint32_t>((right - left + 1) & ~1) :
            static_cast<uint32_t>(std::ceil((right - left) / scale));
        const uint32_t outputHeight = native ? static_cast<uint32_t>((bottom - top + 1) & ~1) :
            static_cast<uint32_t>(std::ceil((bottom - top) / scale));

        // The picture is stored upright like the output, so the warp reads it along its rows.
        const bool swapsAxes = (geometry.transform[0] & 1) != 0;
        const uint32_t uprightWidth = swapsAxes ? outputHeight : outputWidth;
        const uint32_t uprightHeight = swapsAxes ? outputWidth : outputHeight;
        // Size the picture for the whole stabilization range so it is not recreated as the phone moves.
        const auto capacity = [&](float extent, float size, uint32_t required) {
            const uint32_t range = static_cast<uint32_t>(std::ceil((extent * size + 2.0f * margin + 2.0f) / scale));
            return (std::max(range, required) + 31u) & ~31u;
        };
        if (!stage.source.image || stage.source.width < uprightWidth || stage.source.height < uprightHeight) {
            const uint32_t sensorWidth = capacity(geometry.stabilizationBounds[2], width, outputWidth);
            const uint32_t sensorHeight = capacity(geometry.stabilizationBounds[3], height, outputHeight);
            ensurePreviewTexture(stage.source, swapsAxes ? sensorHeight : sensorWidth, swapsAxes ? sensorWidth : sensorHeight,
                VK_FORMAT_R16G16B16A16_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
            stage.source.initialized = false;
        }
        // One grid point every 16 output pixels, plus the closing row and column.
        const uint32_t gridWidth = (processingWidth_ + 15u) / 16u + 1u;
        const uint32_t gridHeight = (processingHeight_ + 15u) / 16u + 1u;
        if (ensurePreviewTexture(stage.grid, gridWidth, gridHeight, VK_FORMAT_R32G32B32A32_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT))
            stage.grid.initialized = false;
        if (!stage.rawUniform)
            makeBuffer(kRawParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                stage.rawUniform, stage.rawMemory, &stage.rawMapped);
        if (!stage.geometryUniform)
            makeBuffer(kGeometryParametersSize, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                stage.geometryUniform, stage.geometryMemory, &stage.geometryMapped);
        if (!stage.pool) {
            const VkDescriptorPoolSize sizes[] = {
                {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 4}, {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 4},
                {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 4}, {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 6}};
            VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            pool.maxSets = 2;
            pool.poolSizeCount = 4;
            pool.pPoolSizes = sizes;
            require(vkCreateDescriptorPool(device_, &pool, nullptr, &stage.pool), "Stabilized descriptor pool");
            const VkDescriptorSetLayout layouts[] = {computeDescriptorLayout_, stabilizedWarpDescriptorLayout_};
            VkDescriptorSet sets[2]{};
            VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            allocate.descriptorPool = stage.pool;
            allocate.descriptorSetCount = 2;
            allocate.pSetLayouts = layouts;
            require(vkAllocateDescriptorSets(device_, &allocate, sets), "Stabilized descriptors");
            stage.colorSet = sets[0];
            stage.warpSet = sets[1];
        }

        RawParameters stageRaw = raw;
        stageRaw.dimensions[2] = static_cast<int32_t>(uprightWidth);
        stageRaw.dimensions[3] = static_cast<int32_t>(uprightHeight);
        GeometryParameters stageGeometry = geometry;
        const float coveredWidth = native ? static_cast<float>(outputWidth) : outputWidth * scale;
        const float coveredHeight = native ? static_cast<float>(outputHeight) : outputHeight * scale;
        stageGeometry.sourceCrop[0] = static_cast<float>(left) / width;
        stageGeometry.sourceCrop[1] = static_cast<float>(top) / height;
        stageGeometry.sourceCrop[2] = coveredWidth / width;
        stageGeometry.sourceCrop[3] = coveredHeight / height;
        stageGeometry.transform[2] = static_cast<int32_t>(uprightWidth);
        stageGeometry.transform[3] = static_cast<int32_t>(uprightHeight);
        stageGeometry.stabilization[0] = 0.0f;
        std::memcpy(stage.rawMapped, &stageRaw, sizeof(stageRaw));
        std::memcpy(stage.geometryMapped, &stageGeometry, sizeof(stageGeometry));
        stage.origin[0] = static_cast<float>(left);
        stage.origin[1] = static_cast<float>(top);
        stage.covered[0] = coveredWidth;
        stage.covered[1] = coveredHeight;
        stage.width = outputWidth;
        stage.height = outputHeight;
        stage.uprightWidth = uprightWidth;
        stage.uprightHeight = uprightHeight;
    }

    void updateStabilizedDescriptors(Frame& frame)
    {
        auto& stage = frame.stabilizedStage;
        const uint32_t rawBinding = processedRawKind(frame) == RawImportKind::Image ? 5u : 0u;
        for (uint32_t binding : {rawBinding, 3u, 4u, 8u, 10u}) {
            VkCopyDescriptorSet copy{VK_STRUCTURE_TYPE_COPY_DESCRIPTOR_SET};
            copy.srcSet = frame.computeDescriptor;
            copy.dstSet = stage.colorSet;
            copy.srcBinding = copy.dstBinding = binding;
            copy.descriptorCount = 1;
            vkUpdateDescriptorSets(device_, 0, nullptr, 1, &copy);
        }
        const VkDescriptorBufferInfo rawUniform{stage.rawUniform, 0, kRawParametersSize};
        const VkDescriptorBufferInfo stageGeometry{stage.geometryUniform, 0, kGeometryParametersSize};
        const VkDescriptorBufferInfo geometry{frame.geometryUniform, 0, kGeometryParametersSize};
        const VkDescriptorImageInfo sourceStorage{VK_NULL_HANDLE, stage.source.view, VK_IMAGE_LAYOUT_GENERAL};
        const VkDescriptorImageInfo sourceSampled{sampler_, stage.source.view, VK_IMAGE_LAYOUT_GENERAL};
        const VkDescriptorImageInfo output{VK_NULL_HANDLE,
            frame.shadowStrength > 0.001f ? frame.shadows.source.view : frame.processingView, VK_IMAGE_LAYOUT_GENERAL};
        const VkDescriptorImageInfo grid{VK_NULL_HANDLE, stage.grid.view, VK_IMAGE_LAYOUT_GENERAL};
        std::array<VkWriteDescriptorSet, 7> writes{};
        const auto set = [&](size_t index, VkDescriptorSet target, uint32_t binding, VkDescriptorType type,
                             const VkDescriptorBufferInfo* buffer, const VkDescriptorImageInfo* image) {
            auto& write = writes[index];
            write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            write.dstSet = target;
            write.dstBinding = binding;
            write.descriptorCount = 1;
            write.descriptorType = type;
            write.pBufferInfo = buffer;
            write.pImageInfo = image;
        };
        set(0, stage.colorSet, 1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &rawUniform, nullptr);
        set(1, stage.colorSet, 2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, nullptr, &sourceStorage);
        set(2, stage.colorSet, 6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &stageGeometry, nullptr);
        set(3, stage.warpSet, 0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, nullptr, &sourceSampled);
        set(4, stage.warpSet, 1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, nullptr, &output);
        set(5, stage.warpSet, 2, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &geometry, nullptr);
        set(6, stage.warpSet, 3, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, nullptr, &grid);
        vkUpdateDescriptorSets(device_, static_cast<uint32_t>(writes.size()), writes.data(), 0, nullptr);
    }

    void recordStabilizedStage(Frame& frame, camera_gpu::ComputeRecorder& recorder)
    {
        auto& stage = frame.stabilizedStage;
        const VkCommandBuffer command = frame.rawCommandBuffer;
        std::array<VkImageMemoryBarrier, 2> prepare{};
        PreviewTexture* const images[] = {&stage.source, &stage.grid};
        for (size_t index = 0; index < prepare.size(); ++index) {
            auto& barrier = prepare[index];
            barrier.sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
            barrier.srcAccessMask = images[index]->initialized ? VK_ACCESS_SHADER_READ_BIT : 0;
            barrier.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            barrier.oldLayout = images[index]->initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            barrier.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            barrier.srcQueueFamilyIndex = barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            barrier.image = images[index]->image;
            barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            images[index]->initialized = true;
        }
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT | VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr,
            static_cast<uint32_t>(prepare.size()), prepare.data());

        const auto raw = static_cast<const RawParameters*>(frame.rawMapped);
        const StabilizedWarpParameters parameters{{stage.origin[0], stage.origin[1]}, {stage.covered[0], stage.covered[1]},
            {static_cast<float>(raw->dimensions[0]), static_cast<float>(raw->dimensions[1])},
            {static_cast<int32_t>(processingWidth_), static_cast<int32_t>(processingHeight_)},
            {static_cast<int32_t>(stage.uprightWidth), static_cast<int32_t>(stage.uprightHeight)}};
        recorder.bindPipeline(command, VK_PIPELINE_BIND_POINT_COMPUTE, stabilizedGridPipeline_);
        recorder.bindDescriptors(command, VK_PIPELINE_BIND_POINT_COMPUTE, stabilizedWarpPipelineLayout_, 0, 1,
            &stage.warpSet, 0, nullptr);
        recorder.push(command, stabilizedWarpPipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT, 0,
            sizeof(parameters), &parameters);
        // The grid and the warp are light, so they run whole instead of in bounded slices.
        vkCmdDispatch(command, (stage.grid.width + 7) / 8, (stage.grid.height + 7) / 8, 1);

        recorder.bindPipeline(command, VK_PIPELINE_BIND_POINT_COMPUTE, frame.previewPipeline);
        recorder.bindDescriptors(command, VK_PIPELINE_BIND_POINT_COMPUTE, computePipelineLayout_, 0, 1,
            &stage.colorSet, 0, nullptr);
        // The native step works on sensor-oriented pixel pairs; the filter step on upright output pixels.
        if (frame.recordingNative)
            recorder.dispatch(command, (stage.width + 15) / 16, (stage.height + 15) / 16, 1);
        else
            recorder.dispatch(command, (stage.uprightWidth + 7) / 8, (stage.uprightHeight + 7) / 8, 1);

        VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        ready.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            0, 1, &ready, 0, nullptr, 0, nullptr);

        recorder.bindPipeline(command, VK_PIPELINE_BIND_POINT_COMPUTE, stabilizedWarpPipeline_);
        recorder.bindDescriptors(command, VK_PIPELINE_BIND_POINT_COMPUTE, stabilizedWarpPipelineLayout_, 0, 1,
            &stage.warpSet, 0, nullptr);
        recorder.push(command, stabilizedWarpPipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT, 0,
            sizeof(parameters), &parameters);
        vkCmdDispatch(command, (processingWidth_ + 15) / 16, (processingHeight_ + 15) / 16, 1);
    }

    void destroyStabilizedStage(Frame& frame)
    {
        auto& stage = frame.stabilizedStage;
        destroyPreviewTexture(stage.source);
        destroyPreviewTexture(stage.grid);
        if (stage.rawMapped) vkUnmapMemory(device_, stage.rawMemory);
        if (stage.rawUniform) vkDestroyBuffer(device_, stage.rawUniform, nullptr);
        if (stage.rawMemory) vkFreeMemory(device_, stage.rawMemory, nullptr);
        if (stage.geometryMapped) vkUnmapMemory(device_, stage.geometryMemory);
        if (stage.geometryUniform) vkDestroyBuffer(device_, stage.geometryUniform, nullptr);
        if (stage.geometryMemory) vkFreeMemory(device_, stage.geometryMemory, nullptr);
        if (stage.pool) vkDestroyDescriptorPool(device_, stage.pool, nullptr);
        stage = {};
    }

    void ensureVideoChromaPipeline()
    {
        if (!videoChromaDescriptorLayout_) {
            const VkDescriptorSetLayoutBinding bindings[] = {
                {0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = 2;
            info.pBindings = bindings;
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &videoChromaDescriptorLayout_),
                "Video chroma descriptor layout");
        }
        if (!videoChromaPipelineLayout_) {
            VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(VideoChromaParameters)};
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &videoChromaDescriptorLayout_;
            info.pushConstantRangeCount = 1;
            info.pPushConstantRanges = &range;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &videoChromaPipelineLayout_),
                "Video chroma pipeline layout");
        }
        if (!videoChromaPipeline_)
            videoChromaPipeline_ = createComputeProgram(kVideoChromaSpirv.data(), kVideoChromaSpirv.size(),
                nullptr, videoChromaPipelineLayout_);
    }

    void ensureVideoChromaResources(Frame& frame)
    {
        ensureVideoChromaPipeline();
        ensurePreviewTexture(frame.videoChromaOutput, processingWidth_, processingHeight_, VK_FORMAT_R16G16B16A16_SFLOAT,
            VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
        if (videoChromaPassCount(frame.videoChromaStrength) > 1)
            ensurePreviewTexture(frame.videoChromaTemporary, processingWidth_, processingHeight_, VK_FORMAT_R16G16B16A16_SFLOAT,
                VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
        const VkDescriptorPoolSize sizes[] = {
            {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 3}, {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 3}};
        if (!frame.videoChromaPool) {
            VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            pool.maxSets = 3;
            pool.poolSizeCount = 2;
            pool.pPoolSizes = sizes;
            require(vkCreateDescriptorPool(device_, &pool, nullptr, &frame.videoChromaPool), "Video chroma descriptor pool");
            const VkDescriptorSetLayout layouts[] = {videoChromaDescriptorLayout_, videoChromaDescriptorLayout_, videoChromaDescriptorLayout_};
            VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            allocate.descriptorPool = frame.videoChromaPool;
            allocate.descriptorSetCount = 3;
            allocate.pSetLayouts = layouts;
            require(vkAllocateDescriptorSets(device_, &allocate, frame.videoChromaDescriptors.data()), "Video chroma descriptor");
        }
        const VkImageView inputs[] = {frame.processingView, frame.videoChromaOutput.view, frame.videoChromaTemporary.view};
        const VkImageView outputs[] = {frame.videoChromaOutput.view, frame.videoChromaTemporary.view, frame.videoChromaOutput.view};
        const int count = frame.videoChromaTemporary.view ? 3 : 1;
        for (int pass = 0; pass < count; ++pass) {
            const VkDescriptorImageInfo images[] = {
                {rawIntegerSampler_, inputs[pass], VK_IMAGE_LAYOUT_GENERAL},
                {VK_NULL_HANDLE, outputs[pass], VK_IMAGE_LAYOUT_GENERAL}};
            std::array<VkWriteDescriptorSet, 2> writes{};
            for (uint32_t binding = 0; binding < writes.size(); ++binding) {
                auto& write = writes[binding];
                write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
                write.dstSet = frame.videoChromaDescriptors[pass];
                write.dstBinding = binding;
                write.descriptorCount = 1;
                write.descriptorType = sizes[binding].type;
                write.pImageInfo = &images[binding];
            }
            vkUpdateDescriptorSets(device_, writes.size(), writes.data(), 0, nullptr);
        }
    }

    void recordVideoChroma(Frame& frame)
    {
        if (frame.videoChromaStrength <= 0.001f || frame.averageIndex + 1 < frame.averageCount) return;
        const int passes = videoChromaPassCount(frame.videoChromaStrength);
        const auto* color = static_cast<const float*>(frame.spektraMapped);
        const GainedNoise noise = gainedNoise(color);
        VideoChromaParameters parameters{0.0f, noise.scale, noise.offset, 0, {}, 1};
        const float coefficients[3][3] = {
            {0.2126f, 0.7152f, 0.0722f},
            {-0.2126f / 1.8556f, -0.7152f / 1.8556f, 0.5f},
            {0.5f, -0.7152f / 1.5748f, -0.0722f / 1.5748f}};
        for (size_t component = 0; component < 3; ++component)
            for (size_t channel = 0; channel < 3; ++channel) {
                const float gain = coefficients[component][channel] * color[channel];
                parameters.varianceWeights[component] += gain * gain;
            }
        vkCmdBindPipeline(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, videoChromaPipeline_);
        for (int pass = 0; pass < passes; ++pass) {
            auto& output = pass == 1 ? frame.videoChromaTemporary : frame.videoChromaOutput;
            VkImageMemoryBarrier initialize{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            initialize.srcAccessMask = output.initialized ? VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT : 0;
            initialize.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            initialize.oldLayout = output.initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            initialize.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            initialize.srcQueueFamilyIndex = initialize.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initialize.image = output.image;
            initialize.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            ready.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            vkCmdPipelineBarrier(frame.rawCommandBuffer, VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                0, 1, &ready, 0, nullptr, 1, &initialize);
            parameters.strength = std::clamp(frame.videoChromaStrength * 3.0f - pass, 0.0f, 1.0f);
            parameters.spacing = 1 << pass;
            parameters.encodeSdr = pass + 1 == passes ? frame.videoChromaEncodeSdr : 0;
            vkCmdBindDescriptorSets(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                videoChromaPipelineLayout_, 0, 1, &frame.videoChromaDescriptors[pass], 0, nullptr);
            vkCmdPushConstants(frame.rawCommandBuffer, videoChromaPipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT,
                0, sizeof(parameters), &parameters);
            vkCmdDispatch(frame.rawCommandBuffer, (processingWidth_ + 15) / 16, (processingHeight_ + 15) / 16, 1);
            ready.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            vkCmdPipelineBarrier(frame.rawCommandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
                0, 1, &ready, 0, nullptr, 0, nullptr);
            output.initialized = true;
        }
    }

    void ensureFocusPreviewPipelines()
    {
        if (!focusDescriptorLayout_) {
            std::array<VkDescriptorSetLayoutBinding, 2> bindings{{
                {0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr}}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = static_cast<uint32_t>(bindings.size());
            info.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &focusDescriptorLayout_),
                    "Focus preview descriptor layout");
        }
        if (!focusPipelineLayout_) {
            VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(FocusPushConstants)};
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &focusDescriptorLayout_;
            info.pushConstantRangeCount = 1;
            info.pPushConstantRanges = &range;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &focusPipelineLayout_), "Focus preview pipeline layout");
        }
        if (!focusPipeline_)
            focusPipeline_ = createComputeProgram(kFocusPeakingSpirv.data(), kFocusPeakingSpirv.size(), nullptr, focusPipelineLayout_);
        if (!focusOverlayPipeline_)
            focusOverlayPipeline_ = createComputeProgram(kFocusOverlaySpirv.data(), kFocusOverlaySpirv.size(), nullptr, focusPipelineLayout_);
    }

    void ensureFocusPreviewResources(Frame& frame)
    {
        ensureFocusPreviewPipelines();
        ensurePreviewTexture(frame.focusIntermediate, processingWidth_, processingHeight_, VK_FORMAT_R16G16B16A16_SFLOAT,
            VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
        ensurePreviewTexture(frame.focusOutput, processingWidth_, processingHeight_, VK_FORMAT_R16G16B16A16_SFLOAT,
            VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
        if (frame.focusPool) return;
        std::array<VkDescriptorPoolSize, 2> sizes{{
            {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 2}, {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 2}}};
        VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
        pool.maxSets = 2;
        pool.poolSizeCount = static_cast<uint32_t>(sizes.size());
        pool.pPoolSizes = sizes.data();
        require(vkCreateDescriptorPool(device_, &pool, nullptr, &frame.focusPool), "Focus preview descriptor pool");
        std::array<VkDescriptorSetLayout, 2> layouts{};
        layouts.fill(focusDescriptorLayout_);
        VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
        allocate.descriptorPool = frame.focusPool;
        allocate.descriptorSetCount = 2;
        allocate.pSetLayouts = layouts.data();
        require(vkAllocateDescriptorSets(device_, &allocate, frame.focusDescriptors.data()), "Focus preview descriptors");
        for (size_t i = 0; i < 2; ++i) {
            VkDescriptorImageInfo input{rawIntegerSampler_, i == 0 ? frame.processingView : frame.focusIntermediate.view,
                VK_IMAGE_LAYOUT_GENERAL};
            VkDescriptorImageInfo output{VK_NULL_HANDLE,
                i == 0 ? frame.focusIntermediate.view : frame.focusOutput.view, VK_IMAGE_LAYOUT_GENERAL};
            std::array<VkWriteDescriptorSet, 2> writes{};
            for (uint32_t binding = 0; binding < 2; ++binding) {
                writes[binding].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
                writes[binding].dstSet = frame.focusDescriptors[i];
                writes[binding].dstBinding = binding;
                writes[binding].descriptorCount = 1;
                writes[binding].descriptorType = binding == 0 ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER : VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
                writes[binding].pImageInfo = binding == 0 ? &input : &output;
            }
            vkUpdateDescriptorSets(device_, 2, writes.data(), 0, nullptr);
        }
    }

    void recordFocusPreview(Frame& frame)
    {
        VkMemoryBarrier sourceReady{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        sourceReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT | VK_ACCESS_SHADER_READ_BIT;
        sourceReady.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
        vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 1, &sourceReady, 0, nullptr, 0, nullptr);
        for (PreviewTexture* texture : {&frame.focusIntermediate, &frame.focusOutput}) {
            VkImageMemoryBarrier initialize{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            initialize.srcAccessMask = texture->initialized ? VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT : 0;
            initialize.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
            initialize.oldLayout = texture->initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            initialize.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            initialize.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initialize.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initialize.image = texture->image;
            initialize.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            vkCmdPipelineBarrier(frame.commandBuffer, texture->initialized ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &initialize);
            texture->initialized = true;
        }
        const auto* color = static_cast<const float*>(frame.spektraMapped);
        auto dispatch = [&](VkPipeline pipeline, size_t descriptor, const void* parameters, uint32_t size) {
            vkCmdBindPipeline(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdBindDescriptorSets(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, focusPipelineLayout_,
                0, 1, &frame.focusDescriptors[descriptor], 0, nullptr);
            vkCmdPushConstants(frame.commandBuffer, focusPipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT, 0, size, parameters);
            vkCmdDispatch(frame.commandBuffer, (processingWidth_ + 15) / 16, (processingHeight_ + 15) / 16, 1);
            VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            ready.srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
            ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
            vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                0, 1, &ready, 0, nullptr, 0, nullptr);
        };
        const GainedNoise noise = gainedNoise(color);
        FocusPushConstants parameters{static_cast<int32_t>(processingWidth_), static_cast<int32_t>(processingHeight_),
            frame.focusStrength, noise.scale, noise.offset,
            0.04519876f * color[0] * color[0] + 0.25575552f * color[1] * color[1] + 0.00521284f * color[2] * color[2], 0.0001f};
        dispatch(focusPipeline_, 0, &parameters, sizeof(parameters));
        dispatch(focusOverlayPipeline_, 1, &parameters, sizeof(parameters));
    }


    // Focus loupe: a small area of the full-resolution RAW frame rendered at native resolution and
    // drawn over the viewfinder. Only the copied area is processed, never the whole frame.
    struct FocusLoupePush {
        int32_t region[4];
        int32_t shape[4];
        float controls[4];
        float finish[4];
    };
    static_assert(sizeof(FocusLoupePush) == 64, "Focus loupe push constants");

    struct FocusLoupeDraw {
        float rect[4];
        float shape[4];
        int32_t transform[4];
    };
    static_assert(sizeof(FocusLoupeDraw) == 48, "Focus loupe draw constants");

    void ensureFocusLoupePipelines()
    {
        if (!loupeDescriptorLayout_) {
            const VkShaderStageFlags stage = VK_SHADER_STAGE_COMPUTE_BIT;
            std::array<VkDescriptorSetLayoutBinding, 11> bindings{{
                {0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, stage, nullptr},
                {1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, stage, nullptr},
                {2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, stage, nullptr},
                {3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, stage, nullptr},
                {4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, stage, nullptr},
                {5, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, stage, nullptr},
                {6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, stage, nullptr},
                {7, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, stage, nullptr},
                {8, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, stage, nullptr},
                {9, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, stage, nullptr},
                {10, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, stage, nullptr}}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = static_cast<uint32_t>(bindings.size());
            info.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &loupeDescriptorLayout_),
                    "Focus loupe descriptor layout");
        }
        if (!loupePipelineLayout_) {
            VkPushConstantRange range{VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(FocusLoupePush)};
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &loupeDescriptorLayout_;
            info.pushConstantRangeCount = 1;
            info.pPushConstantRanges = &range;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &loupePipelineLayout_), "Focus loupe pipeline layout");
        }
        if (!loupePreparePipeline_)
            loupePreparePipeline_ = createComputeProgram(kFocusLoupePrepareSpirv.data(), kFocusLoupePrepareSpirv.size(),
                nullptr, loupePipelineLayout_);
        // The demosaic follows the device's preview quality path: bilinear on lightweight devices, MHC otherwise.
        const size_t quality = lightweightRawPreview() ? 1 : 0;
        if (!loupeDemosaicPipelines_[quality]) {
            loupeDemosaicPipelines_[quality] = quality == 1
                ? createComputeProgram(kFocusLoupeLightSpirv.data(), kFocusLoupeLightSpirv.size(), nullptr, loupePipelineLayout_)
                : createComputeProgram(kFocusLoupeDemosaicSpirv.data(), kFocusLoupeDemosaicSpirv.size(), nullptr, loupePipelineLayout_);
        }
        if (!loupeRemosaicPipeline_)
            loupeRemosaicPipeline_ = createComputeProgram(kFocusLoupeRemosaicSpirv.data(), kFocusLoupeRemosaicSpirv.size(),
                nullptr, loupePipelineLayout_);
        if (!loupeScorePipeline_)
            loupeScorePipeline_ = createComputeProgram(kFocusLoupeScoreSpirv.data(), kFocusLoupeScoreSpirv.size(),
                nullptr, loupePipelineLayout_);
        if (!loupeFinishPipeline_)
            loupeFinishPipeline_ = createComputeProgram(kFocusLoupeFinishSpirv.data(), kFocusLoupeFinishSpirv.size(),
                nullptr, loupePipelineLayout_);
    }

    void ensureFocusLoupeDrawPipeline()
    {
        if (!loupeDrawDescriptorLayout_) {
            std::array<VkDescriptorSetLayoutBinding, 1> bindings{{
                {0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_FRAGMENT_BIT, nullptr}}};
            VkDescriptorSetLayoutCreateInfo info{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            info.bindingCount = static_cast<uint32_t>(bindings.size());
            info.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &info, nullptr, &loupeDrawDescriptorLayout_),
                    "Focus loupe draw descriptor layout");
        }
        if (!loupeDrawPipelineLayout_) {
            VkPushConstantRange range{VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(FocusLoupeDraw)};
            VkPipelineLayoutCreateInfo info{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            info.setLayoutCount = 1;
            info.pSetLayouts = &loupeDrawDescriptorLayout_;
            info.pushConstantRangeCount = 1;
            info.pPushConstantRanges = &range;
            require(vkCreatePipelineLayout(device_, &info, nullptr, &loupeDrawPipelineLayout_),
                    "Focus loupe draw pipeline layout");
        }
        if (!loupeDrawPipeline_ && renderPass_)
            loupeDrawPipeline_ = createGraphicsProgram(kFocusLoupeFragmentSpirv.data(), kFocusLoupeFragmentSpirv.size(),
                renderPass_, loupeDrawPipelineLayout_, nullptr, true);
    }

    void destroyFocusLoupeInput(FocusLoupeFrame& loupe)
    {
        if (loupe.inputMapped) vkUnmapMemory(device_, loupe.inputMemory);
        if (loupe.input) vkDestroyBuffer(device_, loupe.input, nullptr);
        if (loupe.inputMemory) vkFreeMemory(device_, loupe.inputMemory, nullptr);
        loupe.input = VK_NULL_HANDLE;
        loupe.inputMemory = VK_NULL_HANDLE;
        loupe.inputMapped = nullptr;
        loupe.inputCapacity = 0;
    }

    void destroyFocusLoupeDspInput(FocusLoupeFrame& loupe)
    {
        if (loupe.dspInput) vkDestroyBuffer(device_, loupe.dspInput, nullptr);
        if (loupe.dspMemory) vkFreeMemory(device_, loupe.dspMemory, nullptr);
        if (loupe.dspBuffer && loupe.dspMapped) AHardwareBuffer_unlock(loupe.dspBuffer, nullptr);
        if (loupe.dspBuffer) AHardwareBuffer_release(loupe.dspBuffer);
        loupe.dspInput = VK_NULL_HANDLE;
        loupe.dspMemory = VK_NULL_HANDLE;
        loupe.dspBuffer = nullptr;
        loupe.dspMapped = nullptr;
        loupe.dspCapacity = 0;
    }

    // A hardware buffer of at least bytes for the loupe's region, which the DSP writes and Vulkan reads as a
    // storage buffer. False when the device cannot provide one.
    bool ensureFocusLoupeDspInput(FocusLoupeFrame& loupe, VkDeviceSize bytes)
    {
        if (loupe.dspInput != VK_NULL_HANDLE && bytes <= loupe.dspCapacity) return true;
        destroyFocusLoupeDspInput(loupe);
        const VkDeviceSize capacity = std::max<VkDeviceSize>(bytes, 512u * 1024u);
        AHardwareBuffer_Desc description{};
        description.width = static_cast<uint32_t>(capacity);
        description.height = 1;
        description.layers = 1;
        description.format = AHARDWAREBUFFER_FORMAT_BLOB;
        description.usage = AHARDWAREBUFFER_USAGE_GPU_DATA_BUFFER | AHARDWAREBUFFER_USAGE_CPU_READ_OFTEN |
            AHARDWAREBUFFER_USAGE_CPU_WRITE_OFTEN;
        if (AHardwareBuffer_allocate(&description, &loupe.dspBuffer) != 0) {
            loupe.dspBuffer = nullptr;
            return false;
        }
        void* mapped = nullptr;
        // Kept mapped: the DSP writes through the buffer's memory and the CPU only reads it for checks.
        if (AHardwareBuffer_lock(loupe.dspBuffer,
                AHARDWAREBUFFER_USAGE_CPU_READ_OFTEN | AHARDWAREBUFFER_USAGE_CPU_WRITE_OFTEN, -1, nullptr,
                &mapped) != 0 || !mapped) {
            destroyFocusLoupeDspInput(loupe);
            return false;
        }
        loupe.dspMapped = static_cast<uint16_t*>(mapped);
        try {
            VkExternalMemoryBufferCreateInfo external{VK_STRUCTURE_TYPE_EXTERNAL_MEMORY_BUFFER_CREATE_INFO};
            external.handleTypes = VK_EXTERNAL_MEMORY_HANDLE_TYPE_ANDROID_HARDWARE_BUFFER_BIT_ANDROID;
            VkBufferCreateInfo info{VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO};
            info.pNext = &external;
            info.size = capacity;
            info.usage = VK_BUFFER_USAGE_STORAGE_BUFFER_BIT;
            info.sharingMode = VK_SHARING_MODE_EXCLUSIVE;
            require(vkCreateBuffer(device_, &info, nullptr, &loupe.dspInput), "vkCreateBuffer for the focus loupe region");
            VkAndroidHardwareBufferPropertiesANDROID properties{
                VK_STRUCTURE_TYPE_ANDROID_HARDWARE_BUFFER_PROPERTIES_ANDROID};
            require(getAhbProperties_(device_, loupe.dspBuffer, &properties),
                "vkGetAndroidHardwareBufferPropertiesANDROID for the focus loupe region");
            VkMemoryDedicatedAllocateInfo dedicated{VK_STRUCTURE_TYPE_MEMORY_DEDICATED_ALLOCATE_INFO};
            dedicated.buffer = loupe.dspInput;
            VkImportAndroidHardwareBufferInfoANDROID importInfo{
                VK_STRUCTURE_TYPE_IMPORT_ANDROID_HARDWARE_BUFFER_INFO_ANDROID};
            importInfo.pNext = &dedicated;
            importInfo.buffer = loupe.dspBuffer;
            VkMemoryAllocateInfo allocation{VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO};
            allocation.pNext = &importInfo;
            allocation.allocationSize = properties.allocationSize;
            allocation.memoryTypeIndex = memoryType(properties.memoryTypeBits, 0);
            require(vkAllocateMemory(device_, &allocation, nullptr, &loupe.dspMemory),
                "vkAllocateMemory for the focus loupe region");
            require(vkBindBufferMemory(device_, loupe.dspInput, loupe.dspMemory, 0),
                "vkBindBufferMemory for the focus loupe region");
        } catch (const std::exception&) {
            destroyFocusLoupeDspInput(loupe);
            return false;
        }
        loupe.dspCapacity = capacity;
        return true;
    }

    // Points the loupe's programs at the buffer that holds this frame's region.
    void bindFocusLoupeInput(FocusLoupeFrame& loupe, VkBuffer buffer)
    {
        VkDescriptorBufferInfo input{buffer, 0, VK_WHOLE_SIZE};
        VkWriteDescriptorSet write{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
        write.dstSet = loupe.compute;
        write.dstBinding = 0;
        write.descriptorCount = 1;
        write.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
        write.pBufferInfo = &input;
        vkUpdateDescriptorSets(device_, 1, &write, 0, nullptr);
    }

    // Copies the loupe's region on the DSP, into a buffer Vulkan reads directly. The first region of every
    // plane layout is compared with the CPU's copy. False when the CPU has to copy the region: the DSP does
    // not share the plane's memory or a buffer with Vulkan, or its call failed.
    bool dspFocusLoupeRegion(FocusLoupeFrame& loupe, const focus_loupe::Source& source,
                             const focus_loupe::Region& region, AHardwareBuffer* planeBuffer)
    {
        bool report = false;
#if !defined(NDEBUG)
        char override[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.loupe_dsp", override);
        if (override[0] == '0') return false;
        // debug.unspektra.loupe_check=1 compares every region and records the result.
        char checkOverride[PROP_VALUE_MAX]{};
        __system_property_get("debug.unspektra.loupe_check", checkOverride);
        report = checkOverride[0] == '1';
#endif
        const auto now = std::chrono::steady_clock::now();
        if (loupeDspRejected_ || now < loupeDspPausedUntil_ || now < dspPausedUntil_ || !hexagon::available() ||
            source.capacity > static_cast<size_t>(INT32_MAX))
            return false;
        const int lowX = std::max(0, source.bounds[0]), lowY = std::max(0, source.bounds[1]);
        const int highX = std::min(source.width, source.bounds[0] + source.bounds[2]) - 1;
        const int highY = std::min(source.height, source.bounds[1] + source.bounds[3]) - 1;
        if (highX < lowX || highY < lowY) return false;
        const size_t samples = static_cast<size_t>(region.stride) * static_cast<size_t>(region.height);
        if (!ensureFocusLoupeDspInput(loupe, static_cast<VkDeviceSize>(samples * sizeof(uint16_t)))) {
            loupeDspRejected_ = true;
            recordNativeDiagnostic(ANDROID_LOG_WARN, "FocusLoupe",
                "No buffer for the region that the DSP and Vulkan share; copying on the CPU");
            return false;
        }
        // The job owns what it uses but the two buffers, so a call that never returns cannot touch this stack.
        const std::array<int32_t, hexagon::kRegionLayoutLength> layout{source.rowStride, source.format, lowX, highX,
            lowY, highY, source.block * 2, region.originX, region.originY, region.width, region.height, region.stride};
        const uint8_t* plane = source.plane;
        const int planeBytes = static_cast<int>(source.capacity);
        uint16_t* output = loupe.dspMapped;
        AHardwareBuffer* outputBuffer = loupe.dspBuffer;
        const int outputValues = static_cast<int>(samples);
        const auto compute = std::make_shared<int>(0);
        const int error = runOnDsp([=] {
            if (const int probe = dspDebugProbe()) return probe;
            return hexagon::region(plane, planeBytes, planeBuffer, layout.data(), output, outputValues, outputBuffer,
                                   compute.get());
        }, std::chrono::milliseconds(150), DspWorker::regions());
        const double dspMs = std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - now).count();
        if (error == hexagon::kRegionDeclined) {
            if (report && loupeDeclines_++ < 5)
                recordNativeDiagnostic(ANDROID_LOG_INFO, "FocusLoupe", "region declined by the DSP");
            return false;
        }
        if (error != 0) {
            // This frame's region is left to the CPU, and so are those of the next two seconds.
            loupeDspPausedUntil_ = std::chrono::steady_clock::now() + std::chrono::seconds(2);
            if (!loupeDspErrorReported_) {
                loupeDspErrorReported_ = true;
                recordNativeDiagnostic(ANDROID_LOG_WARN, "FocusLoupe", "DSP region failed (%d); copying on the CPU", error);
            }
            return false;
        }
        const std::array<int32_t, 6> key{source.format, source.rowStride, source.width, source.height, source.block,
            region.halo};
        const bool known = std::find(loupeDspChecked_.begin(), loupeDspChecked_.end(), key) != loupeDspChecked_.end();
        if (known && !report) return true;
        loupeCheck_.resize(samples);
        const auto cpuStarted = std::chrono::steady_clock::now();
        const bool copied = focus_loupe::extract(source, region, loupeCheck_.data(), samples, loupeColumns_);
        const double cpuMs =
            std::chrono::duration<double, std::milli>(std::chrono::steady_clock::now() - cpuStarted).count();
        size_t differing = 0;
        for (size_t i = 0; i < samples; ++i) differing += loupeCheck_[i] != output[i];
        // Every region that differs from the one before is recorded, and every sixtieth of the same.
        const std::array<int32_t, 10> checked{source.format, source.block, region.originX, region.originY,
            region.width, region.height, source.bounds[0], source.bounds[1], source.bounds[2], source.bounds[3]};
        if (report && (differing != 0 || checked != loupeCheckRecorded_ || loupeChecks_ % 60 == 0)) {
            loupeCheckRecorded_ = checked;
            recordNativeDiagnostic(ANDROID_LOG_INFO, "FocusLoupe",
                "region check %dx%d at %d,%d format=%d block=%d: %zu of %zu samples differ, dsp_ms=%.2f "
                "compute_ms=%.2f cpu_ms=%.2f", region.width, region.height, region.originX, region.originY,
                source.format, source.block, differing, samples, dspMs, *compute / 1000.0, cpuMs);
        }
        ++loupeChecks_;
        if (!copied || differing != 0) {
            loupeDspRejected_ = true;
            recordNativeDiagnostic(ANDROID_LOG_WARN, "FocusLoupe",
                "The DSP's region differs from the CPU's in %zu samples; copying on the CPU", differing);
            return false;
        }
        if (!known) {
            if (loupeDspChecked_.size() >= 16) loupeDspChecked_.erase(loupeDspChecked_.begin());
            loupeDspChecked_.push_back(key);
        }
        return true;
    }

    void destroyFocusLoupe(Frame& frame)
    {
        auto& loupe = frame.loupe;
        destroyFocusLoupeInput(loupe);
        destroyFocusLoupeDspInput(loupe);
        if (loupe.scoreMapped) vkUnmapMemory(device_, loupe.scoreMemory);
        if (loupe.score) vkDestroyBuffer(device_, loupe.score, nullptr);
        if (loupe.scoreMemory) vkFreeMemory(device_, loupe.scoreMemory, nullptr);
        destroyPreviewTexture(loupe.mosaic);
        destroyPreviewTexture(loupe.output);
        destroyPreviewTexture(loupe.detail);
        destroyPreviewTexture(loupe.display);
        destroyPreviewTexture(loupe.source);
        if (loupe.pool) vkDestroyDescriptorPool(device_, loupe.pool, nullptr);
        loupe = {};
    }

    void ensureFocusLoupeResources(Frame& frame, const focus_loupe::Region& region, int block)
    {
        ensureFocusLoupePipelines();
        ensureFocusLoupeDrawPipeline();
        auto& loupe = frame.loupe;
        const VkDeviceSize inputBytes = static_cast<VkDeviceSize>(region.stride) *
            static_cast<VkDeviceSize>(region.height) * sizeof(uint16_t);
        if (inputBytes > loupe.inputCapacity) {
            destroyFocusLoupeInput(loupe);
            const VkDeviceSize capacity = std::max<VkDeviceSize>(inputBytes, 512u * 1024u);
            makeBuffer(capacity, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                loupe.input, loupe.inputMemory, &loupe.inputMapped);
            loupe.inputCapacity = capacity;
        }
        if (!loupe.score) {
            makeBuffer(kLoupeScoreBytes, VK_BUFFER_USAGE_STORAGE_BUFFER_BIT,
                VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                loupe.score, loupe.scoreMemory, &loupe.scoreMapped);
            std::memset(loupe.scoreMapped, 0, kLoupeScoreBytes);
        }
        ensurePreviewTexture(loupe.mosaic, static_cast<uint32_t>(region.width), static_cast<uint32_t>(region.height),
            VK_FORMAT_R32_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT);
        ensurePreviewTexture(loupe.output, static_cast<uint32_t>(region.visibleWidth),
            static_cast<uint32_t>(region.visibleHeight), VK_FORMAT_R16G16B16A16_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT);
        ensurePreviewTexture(loupe.display, static_cast<uint32_t>(region.visibleWidth),
            static_cast<uint32_t>(region.visibleHeight), VK_FORMAT_R16G16B16A16_SFLOAT,
            VK_IMAGE_USAGE_STORAGE_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
        ensurePreviewTexture(loupe.detail, static_cast<uint32_t>(region.visibleWidth),
            static_cast<uint32_t>(region.visibleHeight), VK_FORMAT_R32_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT);
        // Quad Bayer samples before the remosaic pass. Bayer input only needs a placeholder.
        const bool remosaic = block > 1;
        ensurePreviewTexture(loupe.source, remosaic ? static_cast<uint32_t>(region.width) : 1u,
            remosaic ? static_cast<uint32_t>(region.height) : 1u, VK_FORMAT_R32_SFLOAT, VK_IMAGE_USAGE_STORAGE_BIT);
        if (!loupe.pool) {
            std::array<VkDescriptorPoolSize, 4> sizes{{
                {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 3}, {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 3},
                {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 5}, {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1}}};
            VkDescriptorPoolCreateInfo pool{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            pool.maxSets = 2;
            pool.poolSizeCount = static_cast<uint32_t>(sizes.size());
            pool.pPoolSizes = sizes.data();
            require(vkCreateDescriptorPool(device_, &pool, nullptr, &loupe.pool), "Focus loupe descriptor pool");
            std::array<VkDescriptorSetLayout, 2> layouts{loupeDescriptorLayout_, loupeDrawDescriptorLayout_};
            std::array<VkDescriptorSet, 2> sets{};
            VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            allocate.descriptorPool = loupe.pool;
            allocate.descriptorSetCount = 2;
            allocate.pSetLayouts = layouts.data();
            require(vkAllocateDescriptorSets(device_, &allocate, sets.data()), "Focus loupe descriptors");
            loupe.compute = sets[0];
            loupe.draw = sets[1];
        }
        // The frame's fence has completed, so its loupe sets are not in use.
        VkDescriptorBufferInfo input{loupe.input, 0, VK_WHOLE_SIZE};
        VkDescriptorBufferInfo raw{frame.rawUniform, 0, kRawParametersSize};
        VkDescriptorBufferInfo color{frame.spektraUniform, 0, kRawColorParametersSize};
        VkDescriptorBufferInfo shading{frame.lensShadingBuffer, 0, frame.lensShadingCapacity};
        VkDescriptorBufferInfo geometry{frame.geometryUniform, 0, kGeometryParametersSize};
        VkDescriptorBufferInfo score{loupe.score, 0, kLoupeScoreBytes};
        VkDescriptorImageInfo mosaic{VK_NULL_HANDLE, loupe.mosaic.view, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo output{VK_NULL_HANDLE, loupe.output.view, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo detail{VK_NULL_HANDLE, loupe.detail.view, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo display{VK_NULL_HANDLE, loupe.display.view, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo sampled{sampler_, loupe.display.view, VK_IMAGE_LAYOUT_GENERAL};
        VkDescriptorImageInfo source{VK_NULL_HANDLE, loupe.source.view, VK_IMAGE_LAYOUT_GENERAL};
        std::array<VkWriteDescriptorSet, 12> writes{};
        auto buffer = [&](size_t index, VkDescriptorSet set, uint32_t binding, VkDescriptorType type,
                          const VkDescriptorBufferInfo* info) {
            writes[index] = {VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
            writes[index].dstSet = set;
            writes[index].dstBinding = binding;
            writes[index].descriptorCount = 1;
            writes[index].descriptorType = type;
            writes[index].pBufferInfo = info;
        };
        auto image = [&](size_t index, VkDescriptorSet set, uint32_t binding, VkDescriptorType type,
                         const VkDescriptorImageInfo* info) {
            writes[index] = {VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
            writes[index].dstSet = set;
            writes[index].dstBinding = binding;
            writes[index].descriptorCount = 1;
            writes[index].descriptorType = type;
            writes[index].pImageInfo = info;
        };
        buffer(0, loupe.compute, 0, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &input);
        buffer(1, loupe.compute, 1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &raw);
        image(2, loupe.compute, 2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &mosaic);
        buffer(3, loupe.compute, 3, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &color);
        buffer(4, loupe.compute, 4, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &shading);
        image(5, loupe.compute, 5, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &output);
        buffer(6, loupe.compute, 6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, &geometry);
        buffer(7, loupe.compute, 7, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, &score);
        image(8, loupe.draw, 0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, &sampled);
        image(9, loupe.compute, 8, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &detail);
        image(10, loupe.compute, 9, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &display);
        image(11, loupe.compute, 10, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, &source);
        vkUpdateDescriptorSets(device_, static_cast<uint32_t>(writes.size()), writes.data(), 0, nullptr);
    }

    // Header plus one edge energy and sample record per workgroup of the largest loupe.
    static constexpr VkDeviceSize kLoupeScoreBytes = 16 + 16 *
        static_cast<VkDeviceSize>(focus_loupe::kMaxVisible / 16) * (focus_loupe::kMaxVisible / 16);

    // Reads the sharpness measured when this frame slot was last rendered.
    void collectFocusLoupe(Frame& frame)
    {
        auto& loupe = frame.loupe;
        if (!loupe.scorePending || !loupe.scoreMapped) return;
        loupe.scorePending = false;
        uint32_t header[4]{};
        std::memcpy(header, loupe.scoreMapped, sizeof(header));
        if (header[2] == 0) return;
        const int groupsX = (loupe.region.visibleWidth + 15) / 16;
        const int groupsY = (loupe.region.visibleHeight + 15) / 16;
        const auto* groups = reinterpret_cast<const float*>(static_cast<const uint8_t*>(loupe.scoreMapped) + 16);
        focus_loupe::Reading reading;
        if (!focus_loupe::summarize(groups, groupsX, groupsY, loupeGroupFine_, reading)) return;
        std::lock_guard<std::mutex> lock(loupeMutex_);
        if (loupe.request.generation < static_cast<int64_t>(loupeResult_[0])) return;
        loupeResult_[0] = static_cast<float>(loupe.request.generation);
        loupeResult_[2] = reading.fine;
        loupeResult_[3] = static_cast<float>(header[1]) / (static_cast<float>(header[2]) * 1048576.0f);
        loupeResult_[9] = reading.flatFine;
        loupeResult_[11] = static_cast<float>(++loupeReadings_ & 0xFFFFFF);
        loupeResult_[12] = loupe.lightweight ? 1.0f : 0.0f;
        loupeResult_[13] = static_cast<float>(loupe.block);
    }

    // Copies the requested area of the RAW plane while the camera buffer is still held.
    // planeBuffer is the hardware buffer behind packedRawBytesObject, when it has one.
    void prepareFocusLoupe(Frame& frame, JNIEnv* environment, jobject packedRawBytesObject,
                           RawUploadPool::Lease* rawUpload, AHardwareBuffer* planeBuffer, const RawParameters& raw,
                           const GeometryParameters& geometry, bool ispInput)
    {
        auto& loupe = frame.loupe;
        loupe.active = false;
        focus_loupe::Request request;
        {
            std::lock_guard<std::mutex> lock(loupeMutex_);
            request = loupeRequest_;
            if (!request.enabled) loupeResult_[1] = 0.0f;
        }
        if (!request.enabled) return;
        bool active = false;
        try {
            const uint8_t* plane = nullptr;
            size_t capacity = 0;
            bool reading = false;
            if (packedRawBytesObject != nullptr) {
                plane = static_cast<const uint8_t*>(environment->GetDirectBufferAddress(packedRawBytesObject));
                capacity = static_cast<size_t>(std::max<jlong>(0, environment->GetDirectBufferCapacity(packedRawBytesObject)));
            } else if (rawUpload != nullptr) {
                plane = static_cast<const uint8_t*>(rawUpload->beginRead());
                reading = plane != nullptr;
                capacity = rawUpload->size();
            }
            struct ReadScope {
                RawUploadPool::Lease* lease;
                bool active;
                ~ReadScope() { if (active) lease->endRead(); }
            } readScope{rawUpload, reading};
            const int format = raw.layoutInfo[1];
            if (!ispInput && plane != nullptr && format >= 0 && format <= 2) {
                focus_loupe::Source source;
                source.plane = plane;
                source.capacity = capacity;
                source.rowStride = raw.layoutInfo[0];
                source.format = format;
                source.width = raw.dimensions[0];
                source.height = raw.dimensions[1];
                for (int i = 0; i < 4; ++i) source.bounds[i] = geometry.rawBounds[i];
                source.block = std::max(1, raw.remosaic[0]);
                source.phaseX = source.block > 1 ? raw.remosaic[2] : 0;
                source.phaseY = source.block > 1 ? raw.remosaic[3] : 0;
                focus_loupe::Region region;
                if (focus_loupe::plan(source, request, region)) {
                    ensureFocusLoupeResources(frame, region, source.block);
                    // The DSP copies the region when it shares the plane's memory; otherwise the CPU does.
                    const bool onDsp = dspFocusLoupeRegion(loupe, source, region, planeBuffer);
                    if (onDsp) bindFocusLoupeInput(loupe, loupe.dspInput);
                    if (onDsp || focus_loupe::extract(source, region, static_cast<uint16_t*>(loupe.inputMapped),
                            static_cast<size_t>(loupe.inputCapacity / sizeof(uint16_t)), loupeColumns_)) {
                        std::memset(loupe.scoreMapped, 0, 16);
                        loupe.region = region;
                        loupe.lightweight = lightweightRawPreview();
                        loupe.request = request;
                        loupe.block = source.block;
                        loupe.orientation = geometry.transform[0] & 3;
                        loupe.mirror = geometry.transform[1] != 0 ? 1 : 0;
                        loupe.scorePending = true;
                        active = true;
                    }
                }
            }
        } catch (const std::exception& error) {
            if (!loupeErrorReported_) {
                loupeErrorReported_ = true;
                recordNativeDiagnostic(ANDROID_LOG_WARN, "FocusLoupe", "Unavailable: %s", error.what());
            }
        }
        loupe.active = active;
        std::lock_guard<std::mutex> lock(loupeMutex_);
        loupeResult_[1] = active ? 1.0f : 0.0f;
        if (active) {
            loupeResult_[4] = static_cast<float>(loupe.region.visibleWidth);
            loupeResult_[5] = static_cast<float>(loupe.region.visibleHeight);
            loupeResult_[6] = static_cast<float>(loupe.region.visibleX) + 0.5f * loupe.region.visibleWidth;
            loupeResult_[7] = static_cast<float>(loupe.region.visibleY) + 0.5f * loupe.region.visibleHeight;
        }
    }

    void recordFocusLoupe(Frame& frame)
    {
        auto& loupe = frame.loupe;
        const auto& region = loupe.region;
        for (PreviewTexture* texture : {&loupe.mosaic, &loupe.output, &loupe.detail, &loupe.display, &loupe.source}) {
            VkImageMemoryBarrier initialize{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            initialize.srcAccessMask = texture->initialized ? VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT : 0;
            initialize.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
            initialize.oldLayout = texture->initialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            initialize.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            initialize.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initialize.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initialize.image = texture->image;
            initialize.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            vkCmdPipelineBarrier(frame.commandBuffer,
                texture->initialized ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
                                     : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &initialize);
            texture->initialized = true;
        }
        FocusLoupePush parameters{
            {region.originX, region.originY, region.width, region.height},
            {region.stride, region.halo, region.visibleWidth, region.visibleHeight},
            {loupe.request.noiseScale, loupe.request.noiseOffset, 1.0f, static_cast<float>(loupe.block)},
            {loupe.request.peaking, focus_loupe::fineNoise(loupe.lightweight), 0.0f, 0.0f}};
        auto dispatch = [&](VkPipeline pipeline, int width, int height, VkPipelineStageFlags next) {
            vkCmdBindPipeline(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdBindDescriptorSets(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, loupePipelineLayout_,
                0, 1, &loupe.compute, 0, nullptr);
            vkCmdPushConstants(frame.commandBuffer, loupePipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT, 0,
                sizeof(parameters), &parameters);
            vkCmdDispatch(frame.commandBuffer, static_cast<uint32_t>((width + 15) / 16),
                static_cast<uint32_t>((height + 15) / 16), 1);
            VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            ready.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT |
                ((next & VK_PIPELINE_STAGE_HOST_BIT) ? VK_ACCESS_HOST_READ_BIT : 0);
            vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, next,
                0, 1, &ready, 0, nullptr, 0, nullptr);
        };
        const size_t quality = lightweightRawPreview() ? 1 : 0;
        dispatch(loupePreparePipeline_, region.width, region.height, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT);
        if (loupe.block > 1)
            dispatch(loupeRemosaicPipeline_, region.width, region.height, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT);
        dispatch(loupeDemosaicPipelines_[quality], region.visibleWidth, region.visibleHeight,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT);
        dispatch(loupeScorePipeline_, region.visibleWidth, region.visibleHeight,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_HOST_BIT);
        dispatch(loupeFinishPipeline_, region.visibleWidth, region.visibleHeight, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT);
    }

    void recordFocusLoupeDraw(Frame& frame)
    {
        auto& loupe = frame.loupe;
        if (!loupeDrawPipeline_) return;
        const float surfaceWidth = static_cast<float>(swapchainExtent_.width);
        const float surfaceHeight = static_cast<float>(swapchainExtent_.height);
        const auto& rect = loupe.request.rect;
        const float x = rect[0] * surfaceWidth;
        const float y = rect[1] * surfaceHeight;
        const float width = rect[2] * surfaceWidth;
        const float height = rect[3] * surfaceHeight;
        const int left = std::max(0, static_cast<int>(std::floor(x)));
        const int top = std::max(0, static_cast<int>(std::floor(y)));
        const int right = std::min(static_cast<int>(swapchainExtent_.width), static_cast<int>(std::ceil(x + width)));
        const int bottom = std::min(static_cast<int>(swapchainExtent_.height), static_cast<int>(std::ceil(y + height)));
        if (width < 8.0f || height < 8.0f || right - left < 1 || bottom - top < 1) return;
        VkViewport viewport{x, y, width, height, 0.0f, 1.0f};
        VkRect2D scissor{{left, top}, {static_cast<uint32_t>(right - left), static_cast<uint32_t>(bottom - top)}};
        vkCmdSetViewport(frame.commandBuffer, 0, 1, &viewport);
        vkCmdSetScissor(frame.commandBuffer, 0, 1, &scissor);
        vkCmdBindPipeline(frame.commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS, loupeDrawPipeline_);
        vkCmdBindDescriptorSets(frame.commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS, loupeDrawPipelineLayout_,
            0, 1, &loupe.draw, 0, nullptr);
        const bool srgb = swapchainFormat_ == VK_FORMAT_B8G8R8A8_SRGB || swapchainFormat_ == VK_FORMAT_R8G8B8A8_SRGB;
        FocusLoupeDraw parameters{
            {x, y, width, height},
            {loupe.request.cornerRadius * width, std::clamp(loupe.request.opacity, 0.0f, 1.0f), srgb ? 1.0f : 0.0f,
             loupe.request.peaking},
            {loupe.orientation, loupe.mirror, loupe.region.visibleWidth, loupe.region.visibleHeight}};
        vkCmdPushConstants(frame.commandBuffer, loupeDrawPipelineLayout_, VK_SHADER_STAGE_FRAGMENT_BIT, 0,
            sizeof(parameters), &parameters);
        vkCmdDraw(frame.commandBuffer, 3, 1, 0, 0);
    }

    void ensureCaptureComparisonSamplingPipeline()
    {
        if (captureComparisonSamplesPipeline_ == VK_NULL_HANDLE) {
            const std::array<VkDescriptorSetLayoutBinding, 3> bindings{{
                {2, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {6, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
                {13, VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr},
            }};
            VkDescriptorSetLayoutCreateInfo descriptorInfo{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
            descriptorInfo.bindingCount = static_cast<uint32_t>(bindings.size());
            descriptorInfo.pBindings = bindings.data();
            require(vkCreateDescriptorSetLayout(device_, &descriptorInfo, nullptr, &captureComparisonDescriptorLayout_),
                "vkCreateDescriptorSetLayout for comparison sample taps");
            VkPipelineLayoutCreateInfo layoutInfo{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
            layoutInfo.setLayoutCount = 1;
            layoutInfo.pSetLayouts = &captureComparisonDescriptorLayout_;
            require(vkCreatePipelineLayout(device_, &layoutInfo, nullptr, &captureComparisonPipelineLayout_),
                "vkCreatePipelineLayout for comparison sample taps");
            captureComparisonSamplesPipeline_ = createComputeProgram(
                kCaptureComparisonSamplesSpirv.data(), kCaptureComparisonSamplesSpirv.size(),
                nullptr, captureComparisonPipelineLayout_);
        }
        if (captureComparisonDescriptorPool_ == VK_NULL_HANDLE) {
            const std::array<VkDescriptorPoolSize, 3> sizes{{
                {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1},
                {VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER, 1},
                {VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, 1},
            }};
            VkDescriptorPoolCreateInfo poolInfo{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
            poolInfo.maxSets = 1;
            poolInfo.poolSizeCount = static_cast<uint32_t>(sizes.size());
            poolInfo.pPoolSizes = sizes.data();
            require(vkCreateDescriptorPool(device_, &poolInfo, nullptr, &captureComparisonDescriptorPool_),
                "vkCreateDescriptorPool for comparison sample taps");
            VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
            allocate.descriptorPool = captureComparisonDescriptorPool_;
            allocate.descriptorSetCount = 1;
            allocate.pSetLayouts = &captureComparisonDescriptorLayout_;
            require(vkAllocateDescriptorSets(device_, &allocate, &captureComparisonDescriptorSet_),
                "vkAllocateDescriptorSets for comparison sample taps");
        }
    }

    void ensureChromaDenoisePipeline()
    {
        if (chromaPipeline_ != VK_NULL_HANDLE) return;
        std::array<VkDescriptorSetLayoutBinding, 2> bindings{};
        bindings[0] = {0, VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        bindings[1] = {1, VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 1, VK_SHADER_STAGE_COMPUTE_BIT, nullptr};
        VkDescriptorSetLayoutCreateInfo descriptorInfo{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO};
        descriptorInfo.bindingCount = static_cast<uint32_t>(bindings.size());
        descriptorInfo.pBindings = bindings.data();
        if (!chromaDescriptorLayout_) {
            require(vkCreateDescriptorSetLayout(device_, &descriptorInfo, nullptr, &chromaDescriptorLayout_),
                    "vkCreateDescriptorSetLayout for export chroma denoise");
        }
        VkPushConstantRange pushRange{VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(ChromaPushConstants)};
        VkPipelineLayoutCreateInfo layoutInfo{VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO};
        layoutInfo.setLayoutCount = 1;
        layoutInfo.pSetLayouts = &chromaDescriptorLayout_;
        layoutInfo.pushConstantRangeCount = 1;
        layoutInfo.pPushConstantRanges = &pushRange;
        if (!chromaPipelineLayout_) {
            require(vkCreatePipelineLayout(device_, &layoutInfo, nullptr, &chromaPipelineLayout_),
                    "vkCreatePipelineLayout for export chroma denoise");
        }
        chromaPipeline_ = createComputeProgram(kPostChromaDenoiseSpirv.data(), kPostChromaDenoiseSpirv.size(),
                                              nullptr, chromaPipelineLayout_);
    }

    void ensureChromaDenoiseResources()
    {
        ensureChromaDenoisePipeline();
        if (chromaDescriptors_[1]) return;
        destroyChromaDenoiseResources();
        createAmazeImage(captureWidth_, captureHeight_, VK_FORMAT_R16G16B16A16_SFLOAT,
                      chromaImage_, chromaMemory_, chromaView_, VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
        std::array<VkDescriptorPoolSize, 2> sizes{{
            {VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, 2}, {VK_DESCRIPTOR_TYPE_STORAGE_IMAGE, 2}}};
        VkDescriptorPoolCreateInfo poolInfo{VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO};
        poolInfo.maxSets = 2;
        poolInfo.poolSizeCount = static_cast<uint32_t>(sizes.size());
        poolInfo.pPoolSizes = sizes.data();
        require(vkCreateDescriptorPool(device_, &poolInfo, nullptr, &chromaDescriptorPool_),
                "vkCreateDescriptorPool for export chroma denoise");
        std::array<VkDescriptorSetLayout, 2> layouts{chromaDescriptorLayout_, chromaDescriptorLayout_};
        VkDescriptorSetAllocateInfo allocate{VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO};
        allocate.descriptorPool = chromaDescriptorPool_;
        allocate.descriptorSetCount = 2;
        allocate.pSetLayouts = layouts.data();
        require(vkAllocateDescriptorSets(device_, &allocate, chromaDescriptors_.data()),
                "vkAllocateDescriptorSets for export chroma denoise");
        for (size_t i = 0; i < chromaDescriptors_.size(); ++i) {
            VkDescriptorImageInfo input{rawIntegerSampler_, i == 0 ? captureView_ : chromaView_, VK_IMAGE_LAYOUT_GENERAL};
            VkDescriptorImageInfo output{VK_NULL_HANDLE, i == 0 ? chromaView_ : captureView_, VK_IMAGE_LAYOUT_GENERAL};
            std::array<VkWriteDescriptorSet, 2> writes{};
            for (uint32_t binding = 0; binding < writes.size(); ++binding) {
                writes[binding].sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
                writes[binding].dstSet = chromaDescriptors_[i];
                writes[binding].dstBinding = binding;
                writes[binding].descriptorCount = 1;
                writes[binding].descriptorType = binding == 0 ? VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER : VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
                writes[binding].pImageInfo = binding == 0 ? &input : &output;
            }
            vkUpdateDescriptorSets(device_, static_cast<uint32_t>(writes.size()), writes.data(), 0, nullptr);
        }
    }

    void destroyChromaDenoiseResources()
    {
        if (chromaDescriptorPool_) vkDestroyDescriptorPool(device_, chromaDescriptorPool_, nullptr);
        if (chromaView_) vkDestroyImageView(device_, chromaView_, nullptr);
        if (chromaImage_) vkDestroyImage(device_, chromaImage_, nullptr);
        if (chromaMemory_) vkFreeMemory(device_, chromaMemory_, nullptr);
        chromaDescriptorPool_ = VK_NULL_HANDLE;
        chromaDescriptors_.fill(VK_NULL_HANDLE);
        chromaView_ = VK_NULL_HANDLE;
        chromaImage_ = VK_NULL_HANDLE;
        chromaMemory_ = VK_NULL_HANDLE;
        chromaInitialized_ = false;
    }

    VkImage recordChromaDenoise(Frame& frame, camera_gpu::ComputeRecorder& recorder)
    {
        if (captureChromaStrength_ <= 0.001f) return captureImage_;
        recorder.beginIndependentPass();
        VkImageMemoryBarrier initialize{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        initialize.srcAccessMask = chromaInitialized_ ? VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT : 0;
        initialize.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        initialize.oldLayout = chromaInitialized_ ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
        initialize.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        initialize.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        initialize.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        initialize.image = chromaImage_;
        initialize.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vkCmdPipelineBarrier(frame.commandBuffer,
            chromaInitialized_ ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &initialize);
        const auto* color = static_cast<const float*>(frame.spektraMapped);
        ChromaPushConstants pc{};
        pc.width = static_cast<int32_t>(captureWidth_);
        pc.height = static_cast<int32_t>(captureHeight_);
        pc.localContrastStrength = color[16] > 0.5f ? 1.0f : 0.0f;
        pc.pixelSizeX = 1.0f / static_cast<float>(captureWidth_);
        pc.pixelSizeY = 1.0f / static_cast<float>(captureHeight_);
        const GainedNoise noise = gainedNoise(color);
        // Merged photos still carry color noise close to that of one frame.
        const float noiseScale = std::max(color[32], 1.0f);
        pc.noiseProfileS = noise.scale * noiseScale;
        pc.noiseProfileO = noise.offset * noiseScale;
        pc.wbR = color[0];
        pc.wbG = color[1];
        pc.wbB = color[2];
        const int activeLevels = std::clamp(static_cast<int>(std::ceil(captureChromaStrength_ * 6.0f)), 1, 6);
        int passCount = 0;
        recorder.bindPipeline(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, chromaPipeline_);
        for (int level = 0; level < 6; ++level) {
            pc.chromaDenoiseStrength = std::clamp(captureChromaStrength_ * 6.0f - static_cast<float>(level), 0.0f, 1.0f);
            if (pc.chromaDenoiseStrength <= 0.001f) continue;
            pc.sharpenRadius = static_cast<float>(1 << level);
            pc.sharpenThreshold = level == activeLevels - 1 ? captureChromaStrength_ : 0.0f;
            recorder.bindDescriptors(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                chromaPipelineLayout_, 0, 1, &chromaDescriptors_[passCount % 2], 0, nullptr);
            recorder.push(frame.commandBuffer, chromaPipelineLayout_, VK_SHADER_STAGE_COMPUTE_BIT, 0, sizeof(pc), &pc);
            recorder.dispatch(frame.commandBuffer, (captureWidth_ + 15) / 16, (captureHeight_ + 15) / 16, 1);
            VkMemoryBarrier ready{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            ready.srcAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
            ready.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_SHADER_WRITE_BIT;
            vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 1, &ready, 0, nullptr, 0, nullptr);
            ++passCount;
        }
        chromaInitialized_ = true;
        recordNativeDiagnostic(ANDROID_LOG_INFO, "CapturePipeline", "stage=chroma_denoise strength=%.3f passes=%d",
                               captureChromaStrength_, passCount);
        return passCount % 2 == 0 ? captureImage_ : chromaImage_;
    }

    VkImage recordCaptureCommands(Frame& frame, VkBuffer comparisonDiagnosticsBuffer = VK_NULL_HANDLE)
    {
        camera_gpu::ComputeRecorder recorder(device_, frame.commandBuffer, [&](const VkSubmitInfo& submit, VkFence fence) {
            std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
            return vkQueueSubmit(queue_, 1, &submit, fence);
        });
        VkCommandBufferBeginInfo begin{
            VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        require(vkBeginCommandBuffer(frame.commandBuffer, &begin),
                "vkBeginCommandBuffer for capture");

        acquireRawForCompute(frame.commandBuffer, frame);
        recordHotPixels(frame.commandBuffer, frame, recorder);
        recordRemosaic(frame.commandBuffer, frame, recorder);

        VkImageMemoryBarrier toGeneral{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        toGeneral.srcAccessMask = captureInitialized_
            ? VK_ACCESS_SHADER_READ_BIT : 0;
        toGeneral.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        toGeneral.oldLayout = captureInitialized_
            ? VK_IMAGE_LAYOUT_GENERAL
            : VK_IMAGE_LAYOUT_UNDEFINED;
        toGeneral.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        toGeneral.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toGeneral.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toGeneral.image = captureImage_;
        toGeneral.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        toGeneral.subresourceRange.levelCount = 1;
        toGeneral.subresourceRange.layerCount = 1;
        vkCmdPipelineBarrier(
            frame.commandBuffer,
            captureInitialized_ ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT
                                : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &toGeneral);

        recordAmazeStages(frame.commandBuffer, frame, recorder);
        if (frame.shadowStrength > 0.001f) recordShadowGuide(frame.commandBuffer, frame.shadows);

        VkPipeline colorPipeline = captureColorPipeline_;
        if (comparisonDiagnosticsBuffer != VK_NULL_HANDLE) {
            VkDescriptorBufferInfo comparisonSamples{comparisonDiagnosticsBuffer, 0, VK_WHOLE_SIZE};
            VkWriteDescriptorSet comparisonWrite{VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET};
            comparisonWrite.dstSet = frame.computeDescriptor;
            comparisonWrite.dstBinding = 13;
            comparisonWrite.descriptorCount = 1;
            comparisonWrite.descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
            comparisonWrite.pBufferInfo = &comparisonSamples;
            vkUpdateDescriptorSets(device_, 1, &comparisonWrite, 0, nullptr);
            colorPipeline = captureColorDiagnosticPipeline_;
        }

        recorder.bindPipeline(
            frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
            colorPipeline);
        recorder.bindDescriptors(
            frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
            computePipelineLayout_, 0, 1, &frame.computeDescriptor,
            0, nullptr);
        recorder.dispatch(
            frame.commandBuffer,
            (captureWidth_ + 7) / 8,
            (captureHeight_ + 7) / 8,
            1);
        if (comparisonDiagnosticsBuffer != VK_NULL_HANDLE) {
            VkMemoryBarrier comparisonSamplesReady{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            comparisonSamplesReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            comparisonSamplesReady.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
            vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_HOST_BIT, 0, 1, &comparisonSamplesReady, 0, nullptr, 0, nullptr);
        }

        VkImageMemoryBarrier sourceReady{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        sourceReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
        sourceReady.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        sourceReady.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
        sourceReady.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        sourceReady.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        sourceReady.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        sourceReady.image = captureImage_;
        sourceReady.subresourceRange = toGeneral.subresourceRange;
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &sourceReady);

        const VkImage outputImage = recordChromaDenoise(frame, recorder);
        if (comparisonDiagnosticsBuffer != VK_NULL_HANDLE) {
            const VkImageView outputView = outputImage == chromaImage_ ? chromaView_ : captureView_;
            VkImageMemoryBarrier diagnosticInputReady{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            diagnosticInputReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            diagnosticInputReady.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            diagnosticInputReady.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
            diagnosticInputReady.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            diagnosticInputReady.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            diagnosticInputReady.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            diagnosticInputReady.image = outputImage;
            diagnosticInputReady.subresourceRange = toGeneral.subresourceRange;
            vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &diagnosticInputReady);

            VkDescriptorImageInfo sampleImage{VK_NULL_HANDLE, outputView, VK_IMAGE_LAYOUT_GENERAL};
            VkDescriptorBufferInfo geometryUniform{frame.geometryUniform, 0, kGeometryParametersSize};
            VkDescriptorBufferInfo sampleBuffer{comparisonDiagnosticsBuffer, 0, VK_WHOLE_SIZE};
            std::array<VkWriteDescriptorSet, 3> sampleWrites{};
            for (auto& write : sampleWrites) write.sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET;
            sampleWrites[0].dstSet = captureComparisonDescriptorSet_;
            sampleWrites[0].dstBinding = 2;
            sampleWrites[0].descriptorCount = 1;
            sampleWrites[0].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_IMAGE;
            sampleWrites[0].pImageInfo = &sampleImage;
            sampleWrites[1].dstSet = captureComparisonDescriptorSet_;
            sampleWrites[1].dstBinding = 6;
            sampleWrites[1].descriptorCount = 1;
            sampleWrites[1].descriptorType = VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER;
            sampleWrites[1].pBufferInfo = &geometryUniform;
            sampleWrites[2].dstSet = captureComparisonDescriptorSet_;
            sampleWrites[2].dstBinding = 13;
            sampleWrites[2].descriptorCount = 1;
            sampleWrites[2].descriptorType = VK_DESCRIPTOR_TYPE_STORAGE_BUFFER;
            sampleWrites[2].pBufferInfo = &sampleBuffer;
            vkUpdateDescriptorSets(device_, static_cast<uint32_t>(sampleWrites.size()), sampleWrites.data(), 0, nullptr);

            recorder.bindPipeline(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                captureComparisonSamplesPipeline_);
            recorder.bindDescriptors(frame.commandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                captureComparisonPipelineLayout_, 0, 1, &captureComparisonDescriptorSet_, 0, nullptr);
            recorder.dispatch(frame.commandBuffer, (std::min(256u, captureWidth_) + 7) / 8,
                (std::min(256u, captureHeight_) + 7) / 8, 1);
            VkMemoryBarrier sampleWritesReady{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            sampleWritesReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            sampleWritesReady.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
            vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_HOST_BIT, 0, 1, &sampleWritesReady, 0, nullptr, 0, nullptr);
        }

        if (frame.useSpektraOutput && !captureSpektraLayoutInitialized_) {
            VkImageMemoryBarrier initializeSpektra{
                VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            initializeSpektra.srcAccessMask = 0;
            initializeSpektra.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            initializeSpektra.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            initializeSpektra.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            initializeSpektra.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initializeSpektra.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initializeSpektra.image = captureSpektraImage_;
            initializeSpektra.subresourceRange = toGeneral.subresourceRange;
            vkCmdPipelineBarrier(
                frame.commandBuffer, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr,
                0, nullptr, 1, &initializeSpektra);
            captureSpektraLayoutInitialized_ = true;
        }

        releaseRawFromCompute(frame.commandBuffer, frame);

        require(vkEndCommandBuffer(frame.commandBuffer),
                "vkEndCommandBuffer for capture RAW processing");
        captureInitialized_ = true;
        return outputImage;
    }

    void recordCaptureReadbackCommands(Frame& frame, VkImage outputImage)
    {
        VkCommandBufferBeginInfo begin{
            VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        require(vkBeginCommandBuffer(frame.commandBuffer, &begin),
                "vkBeginCommandBuffer for capture readback");

        VkImageMemoryBarrier toTransfer{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        toTransfer.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT |
                                   VK_ACCESS_SHADER_READ_BIT;
        toTransfer.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        toTransfer.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
        toTransfer.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        toTransfer.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toTransfer.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toTransfer.image = outputImage;
        toTransfer.subresourceRange = {
            VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &toTransfer);

        VkImageMemoryBarrier readbackToDestination{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        readbackToDestination.srcAccessMask = captureReadbackInitialized_
            ? VK_ACCESS_TRANSFER_READ_BIT : 0;
        readbackToDestination.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        readbackToDestination.oldLayout = captureReadbackInitialized_
            ? VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL
            : VK_IMAGE_LAYOUT_UNDEFINED;
        readbackToDestination.newLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        readbackToDestination.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        readbackToDestination.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        readbackToDestination.image = captureReadbackImage_;
        readbackToDestination.subresourceRange = toTransfer.subresourceRange;
        vkCmdPipelineBarrier(
            frame.commandBuffer,
            captureReadbackInitialized_ ? VK_PIPELINE_STAGE_TRANSFER_BIT
                                        : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
            VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &readbackToDestination);

        VkImageBlit conversion{};
        conversion.srcSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        conversion.srcSubresource.layerCount = 1;
        conversion.srcOffsets[1] = {
            static_cast<int32_t>(captureWidth_),
            static_cast<int32_t>(captureHeight_), 1};
        conversion.dstSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        conversion.dstSubresource.layerCount = 1;
        conversion.dstOffsets[1] = conversion.srcOffsets[1];
        vkCmdBlitImage(
            frame.commandBuffer,
            outputImage, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
            captureReadbackImage_, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL,
            1, &conversion, VK_FILTER_NEAREST);

        VkImageMemoryBarrier readbackToSource{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        readbackToSource.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        readbackToSource.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        readbackToSource.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
        readbackToSource.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        readbackToSource.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        readbackToSource.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        readbackToSource.image = captureReadbackImage_;
        readbackToSource.subresourceRange = toTransfer.subresourceRange;
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_TRANSFER_BIT,
            VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &readbackToSource);

        VkBufferMemoryBarrier stagingForTransfer{
            VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        stagingForTransfer.srcAccessMask = VK_ACCESS_HOST_READ_BIT;
        stagingForTransfer.dstAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        stagingForTransfer.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        stagingForTransfer.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        stagingForTransfer.buffer = captureStaging_;
        stagingForTransfer.offset = 0;
        stagingForTransfer.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_HOST_BIT,
            VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr,
            1, &stagingForTransfer, 0, nullptr);

        VkBufferImageCopy copy{};
        copy.bufferOffset = 0;
        copy.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        copy.imageSubresource.mipLevel = 0;
        copy.imageSubresource.baseArrayLayer = 0;
        copy.imageSubresource.layerCount = 1;
        copy.imageExtent = {captureWidth_, captureHeight_, 1};
        vkCmdCopyImageToBuffer(
            frame.commandBuffer, captureReadbackImage_,
            VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, captureStaging_, 1, &copy);
        captureReadbackInitialized_ = true;

        VkImageMemoryBarrier backToGeneral{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        backToGeneral.srcAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        backToGeneral.dstAccessMask = VK_ACCESS_SHADER_READ_BIT |
                                      VK_ACCESS_SHADER_WRITE_BIT;
        backToGeneral.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        backToGeneral.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        backToGeneral.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        backToGeneral.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        backToGeneral.image = outputImage;
        backToGeneral.subresourceRange = toTransfer.subresourceRange;
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_TRANSFER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &backToGeneral);

        VkBufferMemoryBarrier stagingForHost{
            VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
        stagingForHost.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        stagingForHost.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
        stagingForHost.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        stagingForHost.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        stagingForHost.buffer = captureStaging_;
        stagingForHost.offset = 0;
        stagingForHost.size = VK_WHOLE_SIZE;
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_TRANSFER_BIT,
            VK_PIPELINE_STAGE_HOST_BIT, 0, 0, nullptr,
            1, &stagingForHost, 0, nullptr);
        require(vkEndCommandBuffer(frame.commandBuffer),
                "vkEndCommandBuffer for capture readback");
    }

    void recordRawCommands(Frame& frame, const ExposureMeterExchange& meter, bool averageComplete)
    {
        // DSP-built cells and a DSP remosaic leave a lighter GPU pass. Sliced submission would wait on
        // the GPU after the DSP, putting both in series and costing frame rate.
        const bool dspInput = (frame.bayerCells && frame.dspCells != nullptr) || frame.remosaicOnDsp;
        const bool bounded = !frame.rasterRaw &&
            camera_gpu::boundedPreview(static_cast<uint64_t>(processingWidth_) * processingHeight_,
                frame.nativeRawQuad || dspInput);
        camera_gpu::ComputeRecorder recorder(device_, frame.rawCommandBuffer,
            [this](const VkSubmitInfo& submit, VkFence fence) {
                std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
                return vkQueueSubmit(queue_, 1, &submit, fence);
            }, bounded);
        VkCommandBufferBeginInfo begin{
            VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        require(vkBeginCommandBuffer(frame.rawCommandBuffer, &begin),
                "vkBeginCommandBuffer");
        if (frame.ispActive) acquireIspForCompute(frame.rawCommandBuffer, frame);
        else acquireRawForCompute(frame.rawCommandBuffer, frame);
        frame.metrics.beginGpu(frame.rawCommandBuffer);
        recordHotPixels(frame.rawCommandBuffer, frame, recorder);
        recordRemosaic(frame.rawCommandBuffer, frame, recorder);
        frame.metrics.endRemosaicGpu(frame.rawCommandBuffer);
        recordPreviewTextureUpload(frame.rawCommandBuffer, previewFallbackTexture_);
        if (frame.textureShading) recordPreviewTextureUpload(frame.rawCommandBuffer, frame.lensTexture);
        const bool shadows = frame.shadowStrength > 0.001f;
        const bool rawInitialized = shadows ? frame.shadows.source.initialized : frame.processingInitialized;
        const VkImage rawOutput = shadows ? frame.shadows.source.image : frame.processingImage;
        VkImageMemoryBarrier toGeneral{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        toGeneral.srcAccessMask = rawInitialized
            ? VK_ACCESS_SHADER_READ_BIT : 0;
        toGeneral.dstAccessMask = frame.rasterRaw ? VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT : VK_ACCESS_SHADER_WRITE_BIT;
        toGeneral.oldLayout = rawInitialized
            ? VK_IMAGE_LAYOUT_GENERAL
            : VK_IMAGE_LAYOUT_UNDEFINED;
        toGeneral.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        toGeneral.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toGeneral.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toGeneral.image = rawOutput;
        toGeneral.subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
        toGeneral.subresourceRange.levelCount = 1;
        toGeneral.subresourceRange.layerCount = 1;
        vkCmdPipelineBarrier(
            frame.rawCommandBuffer,
            rawInitialized
                ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
                : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
            frame.rasterRaw ? VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT : VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            0, 0, nullptr, 0, nullptr,
            1, &toGeneral);
        if (frame.areaPrefilter && !frame.areaWeightsReady) {
            VkBufferMemoryBarrier weights{VK_STRUCTURE_TYPE_BUFFER_MEMORY_BARRIER};
            weights.srcAccessMask = VK_ACCESS_SHADER_READ_BIT;
            weights.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            weights.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            weights.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            weights.buffer = frame.areaWeights;
            weights.size = VK_WHOLE_SIZE;
            vkCmdPipelineBarrier(frame.rawCommandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 1, &weights, 0, nullptr);
            vkCmdBindPipeline(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, rawAreaWeightsPipeline_);
            vkCmdBindDescriptorSets(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                computePipelineLayout_, 0, 1, &frame.computeDescriptor, 0, nullptr);
            vkCmdDispatch(frame.rawCommandBuffer, (frame.unpackedTexture.width / 2 + 63) / 64, 1, 1);
            weights.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            weights.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            vkCmdPipelineBarrier(frame.rawCommandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 1, &weights, 0, nullptr);
        }
        if (frame.unpackRaw) {
            VkImageMemoryBarrier unpackBarrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            unpackBarrier.srcAccessMask = frame.unpackedTexture.initialized ? VK_ACCESS_SHADER_READ_BIT : 0;
            unpackBarrier.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            unpackBarrier.oldLayout = frame.unpackedTexture.initialized
                ? VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL : VK_IMAGE_LAYOUT_UNDEFINED;
            unpackBarrier.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            unpackBarrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            unpackBarrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            unpackBarrier.image = frame.unpackedTexture.image;
            unpackBarrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
            vkCmdPipelineBarrier(frame.rawCommandBuffer, frame.unpackedTexture.initialized
                ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &unpackBarrier);
            vkCmdBindPipeline(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, frame.unpackPipeline);
            vkCmdBindDescriptorSets(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                computePipelineLayout_, 0, 1, &frame.computeDescriptor, 0, nullptr);
            // The plain unpack handles four samples per invocation.
            uint32_t width = frame.areaPrefilter ? frame.unpackedTexture.width / 2 :
                frame.mhcPrefilter ? frame.unpackedTexture.width : (frame.unpackedTexture.width + 3) / 4;
            uint32_t height = frame.unpackedTexture.height;
            if (frame.areaPrefilter || frame.mhcPrefilter) {
                const auto& raw = *static_cast<const RawParameters*>(frame.rawMapped);
                const auto& geometry = *static_cast<const GeometryParameters*>(frame.geometryMapped);
                const bool stabilization = frame.mhcPrefilter && geometry.stabilization[0] > 0.5f;
                const float* crop = stabilization ? geometry.stabilizationBounds : geometry.sourceCrop;
                const auto extent = [&](size_t axis, int halo, int alignment) {
                    const int first = std::max(static_cast<int>(std::floor(crop[axis] * raw.dimensions[axis])) - halo, 0) & ~(alignment - 1);
                    const int end = std::min(static_cast<int>(std::ceil((crop[axis] + crop[axis + 2]) * raw.dimensions[axis])) + halo, raw.dimensions[axis]);
                    return static_cast<uint32_t>(std::max(end - first, 1));
                };
                height = extent(1, frame.areaPrefilter || stabilization ? 2 : 0, frame.areaPrefilter ? 8 : 16);
                if (frame.mhcPrefilter) width = extent(0, stabilization ? 2 : 0, 16);
            }
            vkCmdDispatch(frame.rawCommandBuffer, (width + 15) / 16,
                frame.mhcPrefilter ? (height + 15) / 16 : (height + 7) / 8, 1);
            unpackBarrier.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            unpackBarrier.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            unpackBarrier.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
            unpackBarrier.newLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            vkCmdPipelineBarrier(frame.rawCommandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
                0, 0, nullptr, 0, nullptr, 1, &unpackBarrier);
        }
        frame.metrics.endPrepareGpu(frame.rawCommandBuffer);
        if (frame.rasterRaw) {
            VkRenderPassBeginInfo render{VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
            render.renderPass = rawRenderPass_;
            render.framebuffer = shadows ? frame.shadows.framebuffer : frame.processingFramebuffer;
            render.renderArea.extent = {processingWidth_, processingHeight_};
            vkCmdBeginRenderPass(frame.rawCommandBuffer, &render, VK_SUBPASS_CONTENTS_INLINE);
            VkViewport viewport{0.0f, 0.0f, static_cast<float>(processingWidth_),
                static_cast<float>(processingHeight_), 0.0f, 1.0f};
            VkRect2D scissor{{0, 0}, {processingWidth_, processingHeight_}};
            vkCmdSetViewport(frame.rawCommandBuffer, 0, 1, &viewport);
            vkCmdSetScissor(frame.rawCommandBuffer, 0, 1, &scissor);
            vkCmdBindPipeline(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS, frame.previewPipeline);
            vkCmdBindDescriptorSets(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS,
                computePipelineLayout_, 0, 1, &frame.computeDescriptor, 0, nullptr);
            vkCmdDraw(frame.rawCommandBuffer, 3, 1, 0, 0);
            vkCmdEndRenderPass(frame.rawCommandBuffer);
        } else if (frame.stabilizedStage.active && !frame.ispActive) {
            recordStabilizedStage(frame, recorder);
        } else {
            recorder.bindPipeline(
                frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                frame.previewPipeline);
            recorder.bindDescriptors(
                frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                frame.ispActive ? ispPipelineLayout(frame) : computePipelineLayout_, 0, 1,
                frame.ispActive ? &ispDescriptor(frame) : &frame.computeDescriptor, 0, nullptr);
            if (frame.nativeRawQuad || frame.recordingNative) {
                const auto geometry = static_cast<const GeometryParameters*>(frame.geometryMapped);
                const bool swapsAxes = (geometry->transform[0] & 1) != 0;
                auto width = swapsAxes ? processingHeight_ : processingWidth_;
                auto height = swapsAxes ? processingWidth_ : processingHeight_;
                if (frame.recordingNative) {
                    const auto raw = static_cast<const RawParameters*>(frame.rawMapped);
                    width += static_cast<uint32_t>(std::lround(geometry->sourceCrop[0] * raw->dimensions[0])) & 1u;
                    height += static_cast<uint32_t>(std::lround(geometry->sourceCrop[1] * raw->dimensions[1])) & 1u;
                }
                recorder.dispatch(frame.rawCommandBuffer, (width + 15) / 16, (height + 15) / 16, 1);
            } else {
                recorder.dispatch(frame.rawCommandBuffer,
                                  (processingWidth_ + 7) / 8,
                                  (processingHeight_ + 7) / 8, 1);
            }
        }
        VkImageMemoryBarrier sourceReady{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        sourceReady.srcAccessMask = frame.rasterRaw ? VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT : VK_ACCESS_SHADER_WRITE_BIT;
        sourceReady.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        sourceReady.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
        sourceReady.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        sourceReady.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        sourceReady.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        sourceReady.image = rawOutput;
        sourceReady.subresourceRange = toGeneral.subresourceRange;
        vkCmdPipelineBarrier(
            frame.rawCommandBuffer,
            frame.rasterRaw ? VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT : VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            0, 0, nullptr, 0, nullptr,
            1, &sourceReady);

        if (shadows) {
            frame.shadows.source.initialized = true;
            recordShadowGuide(frame.rawCommandBuffer, frame.shadows);
            VkImageMemoryBarrier target = toGeneral;
            target.srcAccessMask = frame.processingInitialized ? VK_ACCESS_SHADER_READ_BIT : 0;
            target.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            target.oldLayout = frame.processingInitialized ? VK_IMAGE_LAYOUT_GENERAL : VK_IMAGE_LAYOUT_UNDEFINED;
            target.image = frame.processingImage;
            vkCmdPipelineBarrier(frame.rawCommandBuffer,
                frame.processingInitialized ? VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT
                    : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr, 1, &target);
            vkCmdBindPipeline(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, shadowColorPipeline_);
            vkCmdBindDescriptorSets(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                computePipelineLayout_, 0, 1, &frame.shadows.descriptors[3], 0, nullptr);
            vkCmdDispatch(frame.rawCommandBuffer, (processingWidth_ + 7) / 8, (processingHeight_ + 7) / 8, 1);
            sourceReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            sourceReady.image = frame.processingImage;
            vkCmdPipelineBarrier(frame.rawCommandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
                0, 0, nullptr, 0, nullptr, 1, &sourceReady);
        }
        recordAverage(frame);
        frame.metrics.endRawGpu(frame.rawCommandBuffer);
        recordVideoChroma(frame);
        frame.metrics.endChromaGpu(frame.rawCommandBuffer);

        if (frame.useSpektraOutput && !frame.spektraLayoutInitialized) {
            VkImageMemoryBarrier initializeSpektra{
                VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
            initializeSpektra.srcAccessMask = 0;
            initializeSpektra.dstAccessMask = VK_ACCESS_SHADER_WRITE_BIT;
            initializeSpektra.oldLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            initializeSpektra.newLayout = VK_IMAGE_LAYOUT_GENERAL;
            initializeSpektra.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initializeSpektra.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
            initializeSpektra.image = frame.spektraImage;
            initializeSpektra.subresourceRange = toGeneral.subresourceRange;
            vkCmdPipelineBarrier(
                frame.rawCommandBuffer, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT,
                VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr,
                0, nullptr, 1, &initializeSpektra);
            frame.spektraLayoutInitialized = true;
        }

        if (meter.requestId > 0) {
            VkRect2D region{{0, 0}, {processingWidth_, processingHeight_}};
            const bool image = processedRawKind(frame) == RawImportKind::Image;
            const auto pipeline = frame.ispActive ? (frame.ispImageInput ? isp_.imageMeterPipeline : isp_.bufferMeterPipeline) :
                // Downsampled recording input builds cells at a fixed two-pixel step, which only the full-cell meter reads.
                prepareMeterPipeline(frame.bayerCells ? (videoOutput_ || frame.recordingDownsample ? 4 : 3) :
                frame.remosaic.previewSized ? 2 : image ? 1 : 0);
            const VkPipelineLayout meterLayout = frame.ispActive ? ispPipelineLayout(frame) : computePipelineLayout_;
            const VkDescriptorSet* meterSet = frame.ispActive ? &ispDescriptor(frame) : &frame.computeDescriptor;
            const double scale = std::min(1.0, 256.0 / std::max(region.extent.width, region.extent.height));
            const uint32_t sampleWidth = std::max(1u, static_cast<uint32_t>(std::lround(region.extent.width * scale)));
            const uint32_t sampleHeight = std::max(1u, static_cast<uint32_t>(std::lround(region.extent.height * scale)));
            // The RAW meter also takes the source crop its sample sites are found from.
            uint32_t parameters[10] = {static_cast<uint32_t>(region.offset.x), static_cast<uint32_t>(region.offset.y),
                region.extent.width, region.extent.height, sampleWidth, sampleHeight};
            const auto siteCrop = frame.ispActive ? std::array<int32_t, 4>{} : meterSiteCrop(frame);
            std::memcpy(parameters + 6, siteCrop.data(), sizeof(siteCrop));
            vkCmdBindPipeline(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE, pipeline);
            vkCmdBindDescriptorSets(frame.rawCommandBuffer, VK_PIPELINE_BIND_POINT_COMPUTE,
                meterLayout, 0, 1, meterSet, 0, nullptr);
            vkCmdPushConstants(frame.rawCommandBuffer, meterLayout, VK_SHADER_STAGE_COMPUTE_BIT,
                0, frame.ispActive ? 6 * sizeof(uint32_t) : sizeof(parameters), parameters);
            vkCmdDispatch(frame.rawCommandBuffer, (sampleWidth + 7) / 8, (sampleHeight + 7) / 8, 1);
            if (!spektraRenderer_->recordAutoExposure(frame.rawCommandBuffer, frameIndex_, frame.meterPixels,
                    region.extent.width, region.extent.height, static_cast<spektrafilm::AutoExposureMethod>(meter.method),
                    frame.meterResult, meter.x, meter.y)) {
                throw std::runtime_error("Exposure metering failed: " + spektraRenderer_->lastError());
            }
        }
        if (frame.ispActive) releaseIspFromCompute(frame.rawCommandBuffer, frame);
        else releaseRawFromCompute(frame.rawCommandBuffer, frame);

        if (!averageComplete) frame.metrics.endFrameGpu(frame.rawCommandBuffer);
        require(vkEndCommandBuffer(frame.rawCommandBuffer),
                "vkEndCommandBuffer for RAW processing");
        frame.processingInitialized = true;
    }

    void reportPresentSamples(Frame& frame)
    {
        auto& samples = frame.samples;
        if (!samples.ready) return;
        samples.ready = false;
        const auto* bytes = static_cast<const uint8_t*>(samples.mapped);
        uint32_t minimum = 255, maximum = 0, sum = 0, black = 0, zeroAlpha = 0;
        for (uint32_t index = 0; index < PresentSamples::kCount; ++index) {
            uint32_t peak = 0;
            for (uint32_t channel = 0; channel < 3; ++channel) {
                const uint32_t value = bytes[index * 4 + channel];
                minimum = std::min(minimum, value);
                maximum = std::max(maximum, value);
                sum += value;
                peak = std::max(peak, value);
            }
            if (peak <= 1) ++black;
            if (bytes[index * 4 + 3] == 0) ++zeroAlpha;
        }
        recordNativeDiagnostic(ANDROID_LOG_INFO, "PresentSamples",
            "renderer=%p sequence=%llu slot=%zu image=%u size=%ux%u vf_s=%d aspect=%.4f blur=%.3f "
            "min=%u max=%u mean=%.3f black=%u/%u zero_alpha=%u",
            static_cast<void*>(this), static_cast<unsigned long long>(samples.sequence),
            static_cast<size_t>(&frame - frames_.data()), samples.imageIndex,
            samples.extent.width, samples.extent.height, samples.spektra, samples.aspect, samples.blur,
            minimum, maximum, sum / (PresentSamples::kCount * 3.0), black, PresentSamples::kCount, zeroAlpha);
    }

    void recordPresentSamples(Frame& frame, uint32_t imageIndex,
                              const PreviewPresentation& presentation, float blurStrength)
    {
        auto& samples = frame.samples;
        samples.recorded = false;
#if !defined(NDEBUG)
        ++presentSampleSequence_;
        if (!presentSamplesSupported_ ||
            (presentSampleSequence_ > 4 && presentSampleSequence_ % 120 >= 2 &&
             samples.buffer != VK_NULL_HANDLE && samples.spektra == frame.useSpektraOutput &&
             samples.extent.width == swapchainExtent_.width && samples.extent.height == swapchainExtent_.height)) return;
        if (samples.buffer == VK_NULL_HANDLE) {
            makeBuffer(PresentSamples::kCount * 4, VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                       VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT | VK_MEMORY_PROPERTY_HOST_COHERENT_BIT,
                       samples.buffer, samples.memory, &samples.mapped);
        }
        samples.sequence = presentSampleSequence_;
        samples.imageIndex = imageIndex;
        samples.extent = swapchainExtent_;
        samples.spektra = frame.useSpektraOutput;
        samples.aspect = presentation.aspect;
        samples.blur = blurStrength;
        VkImageMemoryBarrier barrier{VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        barrier.srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        barrier.dstAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        barrier.oldLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        barrier.newLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        barrier.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        barrier.image = swapchainImages_.at(imageIndex);
        barrier.subresourceRange = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
                             VK_PIPELINE_STAGE_TRANSFER_BIT, 0, 0, nullptr, 0, nullptr, 1, &barrier);
        std::array<VkBufferImageCopy, PresentSamples::kCount> regions{};
        const float contentWidth = std::min(static_cast<float>(samples.extent.width), samples.extent.height * presentation.aspect);
        const float contentHeight = std::min(static_cast<float>(samples.extent.height), samples.extent.width / presentation.aspect);
        for (uint32_t index = 0; index < regions.size(); ++index) {
            auto& region = regions[index];
            region.bufferOffset = index * 4;
            region.imageSubresource = {VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1};
            region.imageOffset = {
                static_cast<int32_t>(samples.extent.width * 0.5f + ((index % 4) / 3.0f - 0.5f) * contentWidth * 0.6f),
                static_cast<int32_t>(samples.extent.height - contentHeight * 0.5f + ((index / 4) / 3.0f - 0.5f) * contentHeight * 0.6f), 0};
            region.imageExtent = {1, 1, 1};
        }
        vkCmdCopyImageToBuffer(frame.commandBuffer, barrier.image, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                               samples.buffer, static_cast<uint32_t>(regions.size()), regions.data());
        barrier.srcAccessMask = VK_ACCESS_TRANSFER_READ_BIT;
        barrier.dstAccessMask = 0;
        barrier.oldLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL;
        barrier.newLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;
        vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_TRANSFER_BIT,
                             VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, 0, 0, nullptr, 0, nullptr, 1, &barrier);
        VkMemoryBarrier host{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
        host.srcAccessMask = VK_ACCESS_TRANSFER_WRITE_BIT;
        host.dstAccessMask = VK_ACCESS_HOST_READ_BIT;
        vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT,
                             0, 1, &host, 0, nullptr, 0, nullptr);
        samples.recorded = true;
#else
        (void)imageIndex;
        (void)presentation;
        (void)blurStrength;
#endif
    }

    void recordPresentCommands(
        Frame& frame,
        uint32_t imageIndex,
        VkImage outputImage,
        const PreviewPresentation& presentation,
        float blurStrength,
        bool processFocus = true,
        bool videoAcquired = false)
    {
        VkCommandBufferBeginInfo begin{
            VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO};
        begin.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
        require(vkBeginCommandBuffer(frame.commandBuffer, &begin),
                "vkBeginCommandBuffer for presentation");
        frame.metrics.beginPresentGpu(frame.commandBuffer);

        if (frame.focusStrength > 0.5f && processFocus)
            recordFocusPreview(frame);
        // Lens switch frames reuse an older image, so they never show the loupe.
        const bool loupe = processFocus && frame.loupe.active && loupeDrawPipeline_ != VK_NULL_HANDLE;
        if (loupe) recordFocusLoupe(frame);

        if ((frame.focusStrength > 0.5f || frame.useSpektraOutput) && frame.exposureZebra > 0.5f) {
            VkMemoryBarrier exposureReady{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
            exposureReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
            exposureReady.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
            vkCmdPipelineBarrier(frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
                VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, 1, &exposureReady, 0, nullptr, 0, nullptr);
        }

        VkImageMemoryBarrier toSample{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        toSample.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT |
                                 VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
        toSample.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
        toSample.oldLayout = VK_IMAGE_LAYOUT_GENERAL;
        toSample.newLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        toSample.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toSample.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        toSample.image = outputImage;
        toSample.subresourceRange = {
            VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1};
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
            VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &toSample);

        VkClearValue clear{};
        clear.color.float32[3] = 1.0f;
        VkRenderPassBeginInfo renderBegin{
            VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO};
        renderBegin.renderPass = renderPass_;
        renderBegin.framebuffer = framebuffers_.at(imageIndex);
        renderBegin.renderArea.extent = swapchainExtent_;
        renderBegin.clearValueCount = 1;
        renderBegin.pClearValues = &clear;
        vkCmdBeginRenderPass(
            frame.commandBuffer, &renderBegin, VK_SUBPASS_CONTENTS_INLINE);
        VkViewport viewport{0.0f, 0.0f,
            static_cast<float>(swapchainExtent_.width),
            static_cast<float>(swapchainExtent_.height), 0.0f, 1.0f};
        VkRect2D scissor{{0, 0}, swapchainExtent_};
        vkCmdSetViewport(frame.commandBuffer, 0, 1, &viewport);
        vkCmdSetScissor(frame.commandBuffer, 0, 1, &scissor);
        vkCmdBindPipeline(frame.commandBuffer,
                          VK_PIPELINE_BIND_POINT_GRAPHICS, presentPipeline_);
        vkCmdBindDescriptorSets(
            frame.commandBuffer, VK_PIPELINE_BIND_POINT_GRAPHICS,
            presentPipelineLayout_, 0, 1, &frame.presentDescriptor, 0, nullptr);
        std::array<float, 12> presentationParameters{
            presentation.aspect,
            static_cast<float>(swapchainExtent_.width) /
                static_cast<float>(swapchainExtent_.height),
            swapchainFormat_ == VK_FORMAT_B8G8R8A8_SRGB ||
                    swapchainFormat_ == VK_FORMAT_R8G8B8A8_SRGB
                ? 1.0f : 0.0f,
            std::clamp(blurStrength, 0.0f, 1.0f),
            presentation.crop[0], presentation.crop[1],
            presentation.crop[2], presentation.crop[3],
            frame.exposureZebra, frame.focusStrength > 0.5f ? 1.0f : frame.compactActive ? 2.0f : 0.0f,
            std::max(6.0f, std::min(swapchainExtent_.width, swapchainExtent_.height) / 80.0f),
            frame.useSpektraOutput ? 1.0f : 0.0f};
        vkCmdPushConstants(
            frame.commandBuffer, presentPipelineLayout_,
            VK_SHADER_STAGE_FRAGMENT_BIT, 0, sizeof(presentationParameters),
            presentationParameters.data());
        vkCmdDraw(frame.commandBuffer, 3, 1, 0, 0);
        if (loupe) recordFocusLoupeDraw(frame);
        vkCmdEndRenderPass(frame.commandBuffer);
        frame.metrics.endPresentGpu(frame.commandBuffer);
        if (videoAcquired && videoOutput_) {
            if (frame.focusStrength > 0.5f) {
                VkMemoryBarrier videoReady{VK_STRUCTURE_TYPE_MEMORY_BARRIER};
                videoReady.srcAccessMask = VK_ACCESS_SHADER_WRITE_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT;
                videoReady.dstAccessMask = VK_ACCESS_SHADER_READ_BIT;
                vkCmdPipelineBarrier(frame.commandBuffer,
                    VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT,
                    VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, 1, &videoReady, 0, nullptr, 0, nullptr);
            }
            videoOutput_->record(frame.commandBuffer,
                frame.focusStrength > 0.5f ? frame.videoDescriptor : frame.presentDescriptor,
                processingWidth_ < processingHeight_);
        }
        frame.metrics.endFrameGpu(frame.commandBuffer);
        recordPresentSamples(frame, imageIndex, presentation, blurStrength);

        VkImageMemoryBarrier backToGeneral{
            VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER};
        backToGeneral.srcAccessMask = VK_ACCESS_SHADER_READ_BIT;
        backToGeneral.dstAccessMask = VK_ACCESS_SHADER_READ_BIT |
                                      VK_ACCESS_SHADER_WRITE_BIT;
        backToGeneral.oldLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
        backToGeneral.newLayout = VK_IMAGE_LAYOUT_GENERAL;
        backToGeneral.srcQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        backToGeneral.dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
        backToGeneral.image = outputImage;
        backToGeneral.subresourceRange = toSample.subresourceRange;
        vkCmdPipelineBarrier(
            frame.commandBuffer, VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT,
            VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT, 0, 0, nullptr, 0, nullptr,
            1, &backToGeneral);
        require(vkEndCommandBuffer(frame.commandBuffer),
                "vkEndCommandBuffer for presentation");
    }

    static void injectAcquisitionFailure()
    {
#if !defined(NDEBUG)
        const char* value = std::getenv("UNSPEKTRA_FAIL_AFTER_ACQUIRE");
        if (value != nullptr && std::strcmp(value, "1") == 0)
            throw std::runtime_error("Injected failure after image acquisition");
#endif
    }

    void drainAcquiredImages()
    {
        for (Frame& frame : frames_) {
            if (!frame.acquirePending) continue;
            // An aborted frame still owns the acquire signal, even after swapchain recreation.
            VkPipelineStageFlags waitStage = VK_PIPELINE_STAGE_ALL_COMMANDS_BIT;
            VkSubmitInfo drain{VK_STRUCTURE_TYPE_SUBMIT_INFO};
            drain.waitSemaphoreCount = 1;
            drain.pWaitSemaphores = &frame.imageAvailable;
            drain.pWaitDstStageMask = &waitStage;
            std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
            require(vkQueueSubmit(queue_, 1, &drain, VK_NULL_HANDLE), "vkQueueSubmit to drain abandoned acquisition");
            frame.acquirePending = false;
            require(vkQueueWaitIdle(queue_), "vkQueueWaitIdle to drain abandoned acquisition");
            recordNativeDiagnostic(ANDROID_LOG_INFO, "CameraRecovery", "Abandoned image acquisition drained");
        }
    }

    void recreateSwapchain()
    {
        swapchainRecoveryPending_ = true;
        drainAcquiredImages();
        require(vkDeviceWaitIdle(device_), "vkDeviceWaitIdle");
        destroySwapchain();
        createSwapchain();
        swapchainRecoveryPending_ = false;
    }

    void destroySwapchain()
    {
        averageLastIndex_ = -1;
        if (spektraRenderer_) spektraRenderer_->resetPreviewScheduling();
        for (Frame& frame : frames_) {
            reportPresentSamples(frame);
            frame.metrics.cancel();
        }
        for (VkSemaphore semaphore : presentSemaphores_)
            if (semaphore != VK_NULL_HANDLE) vkDestroySemaphore(device_, semaphore, nullptr);
        presentSemaphores_.clear();
        for (VkFramebuffer framebuffer : framebuffers_)
            vkDestroyFramebuffer(device_, framebuffer, nullptr);
        framebuffers_.clear();
        if (presentPipeline_ != VK_NULL_HANDLE)
            vkDestroyPipeline(device_, presentPipeline_, nullptr);
        presentPipeline_ = VK_NULL_HANDLE;
        // The loupe draw pipeline belongs to the presentation render pass.
        if (loupeDrawPipeline_ != VK_NULL_HANDLE)
            vkDestroyPipeline(device_, loupeDrawPipeline_, nullptr);
        loupeDrawPipeline_ = VK_NULL_HANDLE;
        if (presentPipelineLayout_ != VK_NULL_HANDLE)
            vkDestroyPipelineLayout(device_, presentPipelineLayout_, nullptr);
        presentPipelineLayout_ = VK_NULL_HANDLE;
        if (renderPass_ != VK_NULL_HANDLE)
            vkDestroyRenderPass(device_, renderPass_, nullptr);
        renderPass_ = VK_NULL_HANDLE;
        for (VkImageView view : swapchainViews_)
            vkDestroyImageView(device_, view, nullptr);
        swapchainViews_.clear();
        swapchainImages_.clear();
        if (swapchain_ != VK_NULL_HANDLE)
            vkDestroySwapchainKHR(device_, swapchain_, nullptr);
        swapchain_ = VK_NULL_HANDLE;
    }

    void destroyProcessingImages()
    {
        drainHistogram();
        ++processingImageGeneration_;
        averageLastIndex_ = -1;
        destroyPreviewTexture(averageHistory_);
        for (Frame& frame : frames_) {
            if (frame.averagePool) vkDestroyDescriptorPool(device_, frame.averagePool, nullptr);
            frame.averagePool = VK_NULL_HANDLE;
            frame.averageDescriptor = VK_NULL_HANDLE;
            frame.averageCount = 1;
            if (frame.videoChromaPool) vkDestroyDescriptorPool(device_, frame.videoChromaPool, nullptr);
            frame.videoChromaPool = VK_NULL_HANDLE;
            frame.videoChromaDescriptors = {};
            frame.videoChromaStrength = 0.0f;
            destroyPreviewTexture(frame.videoChromaOutput);
            destroyPreviewTexture(frame.videoChromaTemporary);
            destroyStabilizedStage(frame);
            destroyShadowResources(frame);
            destroyPreviewTexture(frame.focusIntermediate);
            destroyPreviewTexture(frame.focusOutput);
            if (frame.focusPool) vkDestroyDescriptorPool(device_, frame.focusPool, nullptr);
            frame.focusPool = VK_NULL_HANDLE;
            frame.focusDescriptors.fill(VK_NULL_HANDLE);
            frame.focusStrength = 0.0f;
            frame.computeDescriptorsDirty = true;
            if (frame.processingFramebuffer != VK_NULL_HANDLE)
                vkDestroyFramebuffer(device_, frame.processingFramebuffer, nullptr);
            frame.processingFramebuffer = VK_NULL_HANDLE;
            if (frame.spektraView != VK_NULL_HANDLE)
                vkDestroyImageView(device_, frame.spektraView, nullptr);
            if (frame.spektraImage != VK_NULL_HANDLE)
                vkDestroyImage(device_, frame.spektraImage, nullptr);
            if (frame.spektraMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, frame.spektraMemory, nullptr);
            if (frame.compactActive) swapProcessingImages(frame);
            if (frame.stashedView != VK_NULL_HANDLE) vkDestroyImageView(device_, frame.stashedView, nullptr);
            if (frame.stashedImage != VK_NULL_HANDLE) vkDestroyImage(device_, frame.stashedImage, nullptr);
            if (frame.stashedMemory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.stashedMemory, nullptr);
            frame.stashedView = VK_NULL_HANDLE;
            frame.stashedImage = VK_NULL_HANDLE;
            frame.stashedMemory = VK_NULL_HANDLE;
            frame.stashedInitialized = false;
            if (frame.processingView != VK_NULL_HANDLE)
                vkDestroyImageView(device_, frame.processingView, nullptr);
            if (frame.processingImage != VK_NULL_HANDLE)
                vkDestroyImage(device_, frame.processingImage, nullptr);
            if (frame.processingMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, frame.processingMemory, nullptr);
            frame.processingView = VK_NULL_HANDLE;
            frame.processingImage = VK_NULL_HANDLE;
            frame.processingMemory = VK_NULL_HANDLE;
            frame.processingInitialized = false;
            frame.spektraView = VK_NULL_HANDLE;
            frame.spektraImage = VK_NULL_HANDLE;
            frame.spektraMemory = VK_NULL_HANDLE;
            frame.spektraLayoutInitialized = false;
            frame.spektraInitialized = false;
            frame.useSpektraOutput = false;
        }
        processingWidth_ = 0;
        processingHeight_ = 0;
        hasPresentedFrame_ = false;
        ++presentationEpoch_;
        lastPresentedImage_ = VK_NULL_HANDLE;
    }

    void destroyDevice()
    {
        gpuPerformance_.stop();
        if (device_ == VK_NULL_HANDLE)
            return;
        vkDeviceWaitIdle(device_);
        destroyEditorReadback();
        spektraRenderer_.reset();
        destroyRawImageProbe();
        destroyIspResources();
        if (videoChromaPipeline_) vkDestroyPipeline(device_, videoChromaPipeline_, nullptr);
        if (videoChromaPipelineLayout_) vkDestroyPipelineLayout(device_, videoChromaPipelineLayout_, nullptr);
        if (videoChromaDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, videoChromaDescriptorLayout_, nullptr);
        videoChromaPipeline_ = VK_NULL_HANDLE;
        videoChromaPipelineLayout_ = VK_NULL_HANDLE;
        videoChromaDescriptorLayout_ = VK_NULL_HANDLE;
        if (stabilizedWarpPipeline_) vkDestroyPipeline(device_, stabilizedWarpPipeline_, nullptr);
        if (stabilizedGridPipeline_) vkDestroyPipeline(device_, stabilizedGridPipeline_, nullptr);
        stabilizedGridPipeline_ = VK_NULL_HANDLE;
        if (stabilizedWarpPipelineLayout_) vkDestroyPipelineLayout(device_, stabilizedWarpPipelineLayout_, nullptr);
        if (stabilizedWarpDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, stabilizedWarpDescriptorLayout_, nullptr);
        stabilizedWarpPipeline_ = VK_NULL_HANDLE;
        stabilizedWarpPipelineLayout_ = VK_NULL_HANDLE;
        stabilizedWarpDescriptorLayout_ = VK_NULL_HANDLE;
        if (focusPipeline_) vkDestroyPipeline(device_, focusPipeline_, nullptr);
        if (focusOverlayPipeline_) vkDestroyPipeline(device_, focusOverlayPipeline_, nullptr);
        if (focusPipelineLayout_) vkDestroyPipelineLayout(device_, focusPipelineLayout_, nullptr);
        if (focusDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, focusDescriptorLayout_, nullptr);
        focusPipeline_ = VK_NULL_HANDLE;
        focusOverlayPipeline_ = VK_NULL_HANDLE;
        focusPipelineLayout_ = VK_NULL_HANDLE;
        focusDescriptorLayout_ = VK_NULL_HANDLE;
        if (loupePreparePipeline_) vkDestroyPipeline(device_, loupePreparePipeline_, nullptr);
        for (VkPipeline pipeline : loupeDemosaicPipelines_) if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
        if (loupeRemosaicPipeline_) vkDestroyPipeline(device_, loupeRemosaicPipeline_, nullptr);
        if (loupeScorePipeline_) vkDestroyPipeline(device_, loupeScorePipeline_, nullptr);
        if (loupeFinishPipeline_) vkDestroyPipeline(device_, loupeFinishPipeline_, nullptr);
        if (loupeDrawPipeline_) vkDestroyPipeline(device_, loupeDrawPipeline_, nullptr);
        if (loupePipelineLayout_) vkDestroyPipelineLayout(device_, loupePipelineLayout_, nullptr);
        if (loupeDrawPipelineLayout_) vkDestroyPipelineLayout(device_, loupeDrawPipelineLayout_, nullptr);
        if (loupeDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, loupeDescriptorLayout_, nullptr);
        if (loupeDrawDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, loupeDrawDescriptorLayout_, nullptr);
        loupePreparePipeline_ = VK_NULL_HANDLE;
        loupeDemosaicPipelines_ = {};
        loupeRemosaicPipeline_ = VK_NULL_HANDLE;
        loupeScorePipeline_ = VK_NULL_HANDLE;
        loupeFinishPipeline_ = VK_NULL_HANDLE;
        loupeDrawPipeline_ = VK_NULL_HANDLE;
        loupePipelineLayout_ = VK_NULL_HANDLE;
        loupeDrawPipelineLayout_ = VK_NULL_HANDLE;
        loupeDescriptorLayout_ = VK_NULL_HANDLE;
        loupeDrawDescriptorLayout_ = VK_NULL_HANDLE;
        for (Frame& frame : frames_)
            releaseImportedBuffer(frame);
        releaseImportedBuffer(captureFrame_);
        rawUploads_->detach();
        destroyProcessingImages();
        destroyAmazeResources();
        destroyCaptureResources();
        for (auto& pipeline : shadowPipelines_) {
            if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        if (shadowColorPipeline_) vkDestroyPipeline(device_, shadowColorPipeline_, nullptr);
        shadowColorPipeline_ = VK_NULL_HANDLE;
        for (auto& layout : shadowPipelineLayouts_) {
            if (layout) vkDestroyPipelineLayout(device_, layout, nullptr);
            layout = VK_NULL_HANDLE;
        }
        for (auto& layout : shadowDescriptorLayouts_) {
            if (layout) vkDestroyDescriptorSetLayout(device_, layout, nullptr);
            layout = VK_NULL_HANDLE;
        }
        destroySwapchain();
        if (averagePipeline_) vkDestroyPipeline(device_, averagePipeline_, nullptr);
        if (averagePipelineLayout_) vkDestroyPipelineLayout(device_, averagePipelineLayout_, nullptr);
        if (averageDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, averageDescriptorLayout_, nullptr);
        averagePipeline_ = VK_NULL_HANDLE;
        averagePipelineLayout_ = VK_NULL_HANDLE;
        averageDescriptorLayout_ = VK_NULL_HANDLE;
        destroyPreviewTexture(previewFallbackTexture_);
        if (histogramPipeline_) vkDestroyPipeline(device_, histogramPipeline_, nullptr);
        if (histogramPipelineLayout_) vkDestroyPipelineLayout(device_, histogramPipelineLayout_, nullptr);
        if (histogramDescriptorPool_) vkDestroyDescriptorPool(device_, histogramDescriptorPool_, nullptr);
        if (histogramDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, histogramDescriptorLayout_, nullptr);
        if (histogramFence_) vkDestroyFence(device_, histogramFence_, nullptr);
        histogramPipeline_ = VK_NULL_HANDLE;
        histogramPipelineLayout_ = VK_NULL_HANDLE;
        histogramDescriptorPool_ = VK_NULL_HANDLE;
        histogramDescriptorLayout_ = VK_NULL_HANDLE;
        histogramDescriptor_ = VK_NULL_HANDLE;
        histogramFence_ = VK_NULL_HANDLE;
        histogramBinsRequest_ = false;
        histogramGpuAvailable_ = false;
        destroyPreviewTexture(histogramTexture_);
        histogramCommand_ = VK_NULL_HANDLE;
        for (Frame& frame : frames_) {
            frame.metrics.destroy(device_);
            destroyPreviewTexture(frame.lensTexture);
            destroyPreviewTexture(frame.unpackedTexture);
            destroyStabilizedStage(frame);
            if (frame.areaWeights) vkDestroyBuffer(device_, frame.areaWeights, nullptr);
            if (frame.areaWeightsMemory) vkFreeMemory(device_, frame.areaWeightsMemory, nullptr);
            frame.areaWeights = VK_NULL_HANDLE;
            frame.areaWeightsMemory = VK_NULL_HANDLE;
            frame.areaWeightsCapacity = 0;
            destroyPackedRawBuffer(frame);
            destroyRawBufferResources(frame.remosaic);
            destroyRawBufferResources(frame.hotPixels);
            releaseDspRemosaic(frame);
            releaseIspImage(frame);
            destroyIspPlanes(frame);
            if (frame.ispMapped != nullptr) vkUnmapMemory(device_, frame.ispUniformMemory);
            if (frame.ispUniform != VK_NULL_HANDLE) vkDestroyBuffer(device_, frame.ispUniform, nullptr);
            if (frame.ispUniformMemory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.ispUniformMemory, nullptr);
            if (frame.samples.mapped != nullptr) vkUnmapMemory(device_, frame.samples.memory);
            if (frame.samples.buffer != VK_NULL_HANDLE) vkDestroyBuffer(device_, frame.samples.buffer, nullptr);
            if (frame.samples.memory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.samples.memory, nullptr);
            if (frame.rawMapped != nullptr)
                vkUnmapMemory(device_, frame.rawUniformMemory);
            if (frame.spektraMapped != nullptr)
                vkUnmapMemory(device_, frame.spektraUniformMemory);
            if (frame.geometryMapped != nullptr)
                vkUnmapMemory(device_, frame.geometryUniformMemory);
            if (frame.rawUniform != VK_NULL_HANDLE)
                vkDestroyBuffer(device_, frame.rawUniform, nullptr);
            if (frame.rawUniformMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, frame.rawUniformMemory, nullptr);
            if (frame.spektraUniform != VK_NULL_HANDLE)
                vkDestroyBuffer(device_, frame.spektraUniform, nullptr);
            if (frame.spektraUniformMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, frame.spektraUniformMemory, nullptr);
            if (frame.geometryUniform != VK_NULL_HANDLE)
                vkDestroyBuffer(device_, frame.geometryUniform, nullptr);
            if (frame.geometryUniformMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, frame.geometryUniformMemory, nullptr);
            if (frame.exposureRange != VK_NULL_HANDLE)
                vkDestroyBuffer(device_, frame.exposureRange, nullptr);
            if (frame.exposureRangeMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, frame.exposureRangeMemory, nullptr);
            if (frame.meterMapped != nullptr) vkUnmapMemory(device_, frame.meterMemory);
            if (frame.meterPixels != VK_NULL_HANDLE) vkDestroyBuffer(device_, frame.meterPixels, nullptr);
            if (frame.meterPixelsMemory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.meterPixelsMemory, nullptr);
            if (frame.meterResult != VK_NULL_HANDLE) vkDestroyBuffer(device_, frame.meterResult, nullptr);
            if (frame.meterMemory != VK_NULL_HANDLE) vkFreeMemory(device_, frame.meterMemory, nullptr);
            if (frame.lensShadingMapped != nullptr)
                vkUnmapMemory(device_, frame.lensShadingMemory);
            if (frame.lensShadingBuffer != VK_NULL_HANDLE)
                vkDestroyBuffer(device_, frame.lensShadingBuffer, nullptr);
            if (frame.lensShadingMemory != VK_NULL_HANDLE)
                vkFreeMemory(device_, frame.lensShadingMemory, nullptr);
            if (frame.imageAvailable != VK_NULL_HANDLE)
                vkDestroySemaphore(device_, frame.imageAvailable, nullptr);
            if (frame.fence != VK_NULL_HANDLE)
                vkDestroyFence(device_, frame.fence, nullptr);
            destroyFocusLoupe(frame);
            frame = {};
        }
        destroyPackedRawBuffer(captureFrame_);
        destroyRawBufferResources(captureFrame_.remosaic);
        destroyRawBufferResources(captureFrame_.hotPixels);
        releaseDspRemosaic(captureFrame_);
        if (captureFrame_.rawMapped != nullptr)
            vkUnmapMemory(device_, captureFrame_.rawUniformMemory);
        if (captureFrame_.spektraMapped != nullptr)
            vkUnmapMemory(device_, captureFrame_.spektraUniformMemory);
        if (captureFrame_.geometryMapped != nullptr)
            vkUnmapMemory(device_, captureFrame_.geometryUniformMemory);
        if (captureFrame_.lensShadingMapped != nullptr)
            vkUnmapMemory(device_, captureFrame_.lensShadingMemory);
        if (captureFrame_.rawUniform != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, captureFrame_.rawUniform, nullptr);
        if (captureFrame_.rawUniformMemory != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureFrame_.rawUniformMemory, nullptr);
        if (captureFrame_.spektraUniform != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, captureFrame_.spektraUniform, nullptr);
        if (captureFrame_.spektraUniformMemory != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureFrame_.spektraUniformMemory, nullptr);
        if (captureFrame_.geometryUniform != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, captureFrame_.geometryUniform, nullptr);
        if (captureFrame_.geometryUniformMemory != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureFrame_.geometryUniformMemory, nullptr);
        if (captureFrame_.lensShadingBuffer != VK_NULL_HANDLE)
            vkDestroyBuffer(device_, captureFrame_.lensShadingBuffer, nullptr);
        if (captureFrame_.lensShadingMemory != VK_NULL_HANDLE)
            vkFreeMemory(device_, captureFrame_.lensShadingMemory, nullptr);
        if (captureFrame_.fence != VK_NULL_HANDLE)
            vkDestroyFence(device_, captureFrame_.fence, nullptr);
        captureFrame_ = {};
        if (rawIntegerSampler_ != VK_NULL_HANDLE)
            vkDestroySampler(device_, rawIntegerSampler_, nullptr);
        if (sampler_ != VK_NULL_HANDLE)
            vkDestroySampler(device_, sampler_, nullptr);
        if (chromaPipeline_) vkDestroyPipeline(device_, chromaPipeline_, nullptr);
        chromaPipeline_ = VK_NULL_HANDLE;
        if (chromaPipelineLayout_) vkDestroyPipelineLayout(device_, chromaPipelineLayout_, nullptr);
        chromaPipelineLayout_ = VK_NULL_HANDLE;
        if (chromaDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, chromaDescriptorLayout_, nullptr);
        chromaDescriptorLayout_ = VK_NULL_HANDLE;
        destroyAmazePipelines();
        highlightRecovery_.destroy();
        highlightRecoveryCreated_ = false;
        if (amazePipelineLayout_ != VK_NULL_HANDLE)
            vkDestroyPipelineLayout(device_, amazePipelineLayout_, nullptr);
        if (amazeDescriptorPool_ != VK_NULL_HANDLE)
            vkDestroyDescriptorPool(device_, amazeDescriptorPool_, nullptr);
        if (amazeDescriptorLayout_ != VK_NULL_HANDLE)
            vkDestroyDescriptorSetLayout(
                device_, amazeDescriptorLayout_, nullptr);
        for (VkPipeline& pipeline : meterPipelines_) {
            if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        for (VkPipeline& pipeline : previewCompatiblePipelines_) {
            if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        for (VkPipeline& pipeline : bayerCellPipelines_) {
            if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        for (VkPipeline& pipeline : recordingPipelines_) {
            if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        for (VkPipeline& pipeline : nativeRecordingPipelines_) {
            if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        for (VkPipeline& pipeline : compactRecordingPipelines_) {
            if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        compactRecordingRejected_.fill(false);
        nativeRecordingRasterRejected_.fill(false);
        recordingPipelineRejected_.fill(false);
        for (VkPipeline& pipeline : previewPipelines_) {
            if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        previewShadingRejected_.fill(false);
        scalarPreviewRejected_ = false;
        for (VkPipeline& pipeline : previewRasterPipelines_) {
            if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        previewRasterRejected_.fill(false);
        for (VkPipeline& pipeline : hotPixelPipelines_) {
            if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        if (hotPixelPipelineLayout_) vkDestroyPipelineLayout(device_, hotPixelPipelineLayout_, nullptr);
        if (hotPixelDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, hotPixelDescriptorLayout_, nullptr);
        hotPixelPipelineLayout_ = VK_NULL_HANDLE;
        hotPixelDescriptorLayout_ = VK_NULL_HANDLE;
        for (VkPipeline& pipeline : remosaicPipelines_) {
            if (pipeline) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        if (remosaicPipelineLayout_) vkDestroyPipelineLayout(device_, remosaicPipelineLayout_, nullptr);
        if (remosaicDescriptorLayout_) vkDestroyDescriptorSetLayout(device_, remosaicDescriptorLayout_, nullptr);
        remosaicPipelineLayout_ = VK_NULL_HANDLE;
        remosaicDescriptorLayout_ = VK_NULL_HANDLE;
        if (rawAreaWeightsPipeline_) vkDestroyPipeline(device_, rawAreaWeightsPipeline_, nullptr);
        rawAreaWeightsPipeline_ = VK_NULL_HANDLE;
        for (VkPipeline& pipeline : rawAreaPipelines_) {
            if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        for (VkPipeline& pipeline : nativeRawPipelines_) {
            if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        nativeRawRejected_.fill(false);
        for (VkPipeline& pipeline : rawUnpackPipelines_) {
            if (pipeline != VK_NULL_HANDLE) vkDestroyPipeline(device_, pipeline, nullptr);
            pipeline = VK_NULL_HANDLE;
        }
        if (rawRenderPass_ != VK_NULL_HANDLE) vkDestroyRenderPass(device_, rawRenderPass_, nullptr);
        rawRenderPass_ = VK_NULL_HANDLE;
        if (captureColorPipeline_ != VK_NULL_HANDLE)
            vkDestroyPipeline(device_, captureColorPipeline_, nullptr);
        if (captureColorDiagnosticPipeline_ != VK_NULL_HANDLE)
            vkDestroyPipeline(device_, captureColorDiagnosticPipeline_, nullptr);
        if (captureComparisonSamplesPipeline_ != VK_NULL_HANDLE)
            vkDestroyPipeline(device_, captureComparisonSamplesPipeline_, nullptr);
        if (captureComparisonDescriptorPool_ != VK_NULL_HANDLE)
            vkDestroyDescriptorPool(device_, captureComparisonDescriptorPool_, nullptr);
        if (captureComparisonPipelineLayout_ != VK_NULL_HANDLE)
            vkDestroyPipelineLayout(device_, captureComparisonPipelineLayout_, nullptr);
        if (captureComparisonDescriptorLayout_ != VK_NULL_HANDLE)
            vkDestroyDescriptorSetLayout(device_, captureComparisonDescriptorLayout_, nullptr);
        if (computePipelineLayout_ != VK_NULL_HANDLE)
            vkDestroyPipelineLayout(device_, computePipelineLayout_, nullptr);
        if (descriptorPool_ != VK_NULL_HANDLE)
            vkDestroyDescriptorPool(device_, descriptorPool_, nullptr);
        if (presentDescriptorLayout_ != VK_NULL_HANDLE)
            vkDestroyDescriptorSetLayout(
                device_, presentDescriptorLayout_, nullptr);
        if (computeDescriptorLayout_ != VK_NULL_HANDLE)
            vkDestroyDescriptorSetLayout(
                device_, computeDescriptorLayout_, nullptr);
        if (commandPool_ != VK_NULL_HANDLE)
            vkDestroyCommandPool(device_, commandPool_, nullptr);
        pipelineCache_.destroy();
        vkDestroyDevice(device_, nullptr);
        device_ = VK_NULL_HANDLE;
        queue_ = VK_NULL_HANDLE;
        physicalDevice_ = VK_NULL_HANDLE;
        frameIndex_ = 0;
        hasPresentedFrame_ = false;
        ++presentationEpoch_;
        lastPresentedImage_ = VK_NULL_HANDLE;
        lensSwitchRevealPending_ = false;
        lensSwitchRevealActive_ = false;
        rawIntegerSampler_ = VK_NULL_HANDLE;
        sampler_ = VK_NULL_HANDLE;
        captureColorPipeline_ = VK_NULL_HANDLE;
        captureColorDiagnosticPipeline_ = VK_NULL_HANDLE;
        captureComparisonSamplesPipeline_ = VK_NULL_HANDLE;
        captureComparisonDescriptorPool_ = VK_NULL_HANDLE;
        captureComparisonDescriptorSet_ = VK_NULL_HANDLE;
        captureComparisonPipelineLayout_ = VK_NULL_HANDLE;
        captureComparisonDescriptorLayout_ = VK_NULL_HANDLE;
        amazePipelineLayout_ = VK_NULL_HANDLE;
        amazeDescriptorPool_ = VK_NULL_HANDLE;
        amazeDescriptorLayout_ = VK_NULL_HANDLE;
        amazeDescriptorSets_.fill(VK_NULL_HANDLE);
        computePipelineLayout_ = VK_NULL_HANDLE;
        descriptorPool_ = VK_NULL_HANDLE;
        presentDescriptorLayout_ = VK_NULL_HANDLE;
        computeDescriptorLayout_ = VK_NULL_HANDLE;
        commandPool_ = VK_NULL_HANDLE;
        getAhbProperties_ = nullptr;
    }

public:
    bool setVideoSurface(JNIEnv* environment, jobject surface, uint32_t width, uint32_t height, bool fullRange)
    {
        std::lock_guard<std::mutex> operationLock(operationMutex_);
        std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
        videoOutput_.reset();
        videoFailed_ = false;
        if (!surface) return true;
        try {
            if (!device_ || !swapchain_ || !displayTimingSupported_)
                throw std::runtime_error("Timed Vulkan video presentation is unavailable");
            videoOutput_ = std::make_unique<VideoOutput>(instance_, physicalDevice_, device_, queue_, queueFamily_, kFramesInFlight);
            videoOutput_->create(environment, surface, width, height, fullRange, presentDescriptorLayout_,
                [this](VkRenderPass renderPass, VkPipelineLayout layout) {
                    return createGraphicsProgram(kVideoFragmentSpirv.data(), kVideoFragmentSpirv.size(), renderPass, layout, nullptr);
                });
            return true;
        } catch (const std::exception& error) {
            failVideo(error.what());
            return false;
        }
    }

    int64_t presentedFrames() const { return presentedSequence_; }

    void setFocusLoupe(const focus_loupe::Request& request)
    {
        std::lock_guard<std::mutex> lock(loupeMutex_);
        loupeRequest_ = request;
    }

    std::array<float, focus_loupe::kResultSize> focusLoupeResult()
    {
        std::lock_guard<std::mutex> lock(loupeMutex_);
        return loupeResult_;
    }

    int64_t videoFrames() const { return videoFailed_ ? -1 : videoOutput_ ? videoOutput_->frames : 0; }

private:
    void failVideo(const char* error)
    {
        std::lock_guard<std::recursive_mutex> queueLock(queueMutex_);
        recordNativeDiagnostic(ANDROID_LOG_ERROR, "VideoRecording", "%s", error);
        videoOutput_.reset();
        videoFailed_ = true;
    }

    void clearSurface()
    {
        gpuPerformance_.stop();
        if (videoOutput_) failVideo("Viewfinder surface was replaced");
        if (device_ != VK_NULL_HANDLE) {
            try {
                drainAcquiredImages();
            } catch (const std::exception& error) {
                recordNativeDiagnostic(ANDROID_LOG_ERROR, "CameraRecovery", "%s", error.what());
            }
            vkDeviceWaitIdle(device_);
            pipelineCache_.save();
            resetRawImageValidation();
            for (Frame& frame : frames_) {
                releaseImportedBuffer(frame);
                if (frame.cameraBridge) frame.cameraBridge->resetValidation();
            }
            destroySwapchain();
            hasPresentedFrame_ = false;
            ++presentationEpoch_;
            lastPresentedImage_ = VK_NULL_HANDLE;
            swapchainRecoveryPending_ = false;
        }
        if (surface_ != VK_NULL_HANDLE) {
            vkDestroySurfaceKHR(instance_, surface_, nullptr);
            surface_ = VK_NULL_HANDLE;
        }
        if (window_ != nullptr) {
            ANativeWindow_release(window_);
            window_ = nullptr;
        }
    }

    VkInstance instance_ = VK_NULL_HANDLE;
    GpuPerformanceSession gpuPerformance_;
    std::atomic<bool> gpuPerformanceAllowed_{false};
    std::atomic<int64_t> frameBudgetNs_{0};
    std::shared_ptr<RawUploadPool> rawUploads_ = std::make_shared<RawUploadPool>();
    std::unique_ptr<VideoOutput> videoOutput_;
    bool videoFailed_ = false;
    VulkanDiagnostics validation_;
    std::string cachePath_;
    PipelineCache pipelineCache_;
    bool swapchainRecoveryPending_ = false;
    VkSurfaceKHR surface_ = VK_NULL_HANDLE;
    ANativeWindow* window_ = nullptr;
    VkPhysicalDevice physicalDevice_ = VK_NULL_HANDLE;
    VkDevice device_ = VK_NULL_HANDLE;
    VkQueue queue_ = VK_NULL_HANDLE;
    uint32_t queueFamily_ = 0;
    bool displayTimingSupported_ = false;
    PipelineCreationStats pipelineCreationStats_;
    PFN_vkGetRefreshCycleDurationGOOGLE getRefreshCycleDuration_ = nullptr;
    PFN_vkGetPastPresentationTimingGOOGLE getPastPresentationTiming_ = nullptr;
    uint32_t nextPresentId_ = 1;
    std::vector<VkSemaphore> presentSemaphores_;
    PFN_vkGetAndroidHardwareBufferPropertiesANDROID getAhbProperties_ = nullptr;
    VkCommandPool commandPool_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout computeDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout presentDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorPool descriptorPool_ = VK_NULL_HANDLE;
    VkPipelineLayout computePipelineLayout_ = VK_NULL_HANDLE;
    std::array<VkPipeline, 768> bayerCellPipelines_{};
    std::array<VkPipeline, 2304> recordingPipelines_{};
    std::array<VkPipeline, 1152> nativeRecordingPipelines_{};
    std::array<VkPipeline, 576> compactRecordingPipelines_{};
    std::array<bool, 576> compactRecordingRejected_{};
    bool compactProcessingSupported_ = false;
    std::array<bool, 24> nativeRecordingRasterRejected_{};
    std::array<bool, 2304> recordingPipelineRejected_{};
    std::array<bool, 768> bayerCellRasterRejected_{};
    std::vector<std::array<uint64_t, 12>> rejectedRawImports_;
    std::array<uint64_t, 12> validatedRawImageLayout_{};
    std::vector<AHardwareBuffer*> validatedRawImages_;
    struct RawImageProbe {
        VkDescriptorSetLayout descriptorLayout = VK_NULL_HANDLE;
        VkPipelineLayout pipelineLayout = VK_NULL_HANDLE;
        VkPipeline pipeline = VK_NULL_HANDLE;
        VkDescriptorPool pool = VK_NULL_HANDLE;
        VkDescriptorSet descriptor = VK_NULL_HANDLE;
        VkCommandBuffer command = VK_NULL_HANDLE;
        VkFence fence = VK_NULL_HANDLE;
        VkBuffer buffer = VK_NULL_HANDLE;
        VkDeviceMemory memory = VK_NULL_HANDLE;
        void* mapped = nullptr;
    } rawImageProbe_;
    bool reportedRawImageImport_ = false;
    struct IspResources {
        VkDescriptorPool pool = VK_NULL_HANDLE;
        VkDescriptorSetLayout bufferLayout = VK_NULL_HANDLE;
        VkPipelineLayout bufferPipelineLayout = VK_NULL_HANDLE;
        VkPipeline bufferPipeline = VK_NULL_HANDLE;
        VkPipeline bufferMeterPipeline = VK_NULL_HANDLE;
        VkSamplerYcbcrConversion conversion = VK_NULL_HANDLE;
        VkSampler sampler = VK_NULL_HANDLE;
        VkDescriptorSetLayout imageLayout = VK_NULL_HANDLE;
        VkPipelineLayout imagePipelineLayout = VK_NULL_HANDLE;
        VkPipeline imagePipeline = VK_NULL_HANDLE;
        VkPipeline imageMeterPipeline = VK_NULL_HANDLE;
        IspFormatKey key;
        bool hasConversion = false;
        bool driverConverted = false;
        bool imageRejected = false;
        bool reportedInput = false;
    } isp_;
    bool ispImageSupported_ = false;
    std::vector<std::array<uint64_t, 12>> rejectedCameraImports_;
    std::vector<std::array<uint64_t, 12>> rejectedDspImports_;
    int reportedDspFormat_ = -1;
    std::deque<MeterReading> dspMeterReadings_;
    std::vector<std::array<int32_t, 8>> rejectedDspRemosaic_;
    const char* dspMeterSourceName_ = "";
    std::deque<MeterReading> gpuMeterReadings_;
    double dspMeterLargest_ = 0.0;
    int dspMeterCompared_ = 0;
    int dspFailures_ = 0;
    static constexpr int kDspSlowFrameLimit = 8;
    std::array<uint64_t, 12> dspPaceKey_{};
    int dspSlowFrames_ = 0;
    std::chrono::steady_clock::time_point dspPausedUntil_{};
    int reportedCameraFormat_ = -1;
    std::array<VkPipeline, 24576> previewPipelines_{};
    std::array<VkPipeline, 9> previewCompatiblePipelines_{};
    std::array<VkPipeline, 5> meterPipelines_{};
    std::array<VkDescriptorSetLayout, 2> shadowDescriptorLayouts_{};
    std::array<VkPipelineLayout, 2> shadowPipelineLayouts_{};
    std::array<VkPipeline, 2> shadowPipelines_{};
    VkPipeline shadowColorPipeline_ = VK_NULL_HANDLE;
    std::array<VkPipeline, 1536> previewRasterPipelines_{};
    std::array<bool, 1536> previewRasterRejected_{};
    std::array<VkPipeline, 54> remosaicPipelines_{};
    VkPipelineLayout remosaicPipelineLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout remosaicDescriptorLayout_ = VK_NULL_HANDLE;
    std::array<VkPipeline, 2> hotPixelPipelines_{};
    VkPipelineLayout hotPixelPipelineLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout hotPixelDescriptorLayout_ = VK_NULL_HANDLE;
    std::array<VkPipeline, 48> nativeRawPipelines_{};
    std::array<bool, 48> nativeRawRejected_{};
    std::array<VkPipeline, 3> rawUnpackPipelines_{};
    std::array<VkPipeline, 12> rawAreaPipelines_{};
    VkPipeline rawAreaWeightsPipeline_ = VK_NULL_HANDLE;
    bool lensTextureSupported_ = false;
    bool unpackSupported_ = false;
    bool mhcPrefilterSupported_ = true;
    VkDescriptorSetLayout averageDescriptorLayout_ = VK_NULL_HANDLE;
    VkPipelineLayout averagePipelineLayout_ = VK_NULL_HANDLE;
    VkPipeline averagePipeline_ = VK_NULL_HANDLE;
    VkPipeline videoChromaPipeline_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout stabilizedWarpDescriptorLayout_ = VK_NULL_HANDLE;
    VkPipelineLayout stabilizedWarpPipelineLayout_ = VK_NULL_HANDLE;
    VkPipeline stabilizedWarpPipeline_ = VK_NULL_HANDLE;
    VkPipeline stabilizedGridPipeline_ = VK_NULL_HANDLE;
    VkPipelineLayout videoChromaPipelineLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout videoChromaDescriptorLayout_ = VK_NULL_HANDLE;
    PreviewTexture averageHistory_;
    GeometryParameters averageGeometry_{};
    int64_t averageGroup_ = 0, averageRevision_ = 0;
    int averageLastIndex_ = -1, averageCount_ = 1;
    bool averageLightweight_ = false;
    bool averageRecordingDownsample_ = false;
    bool averageRecordingNative_ = false;
    bool averageRecordingTile_ = false;
    PreviewTexture previewFallbackTexture_;
    VkRenderPass rawRenderPass_ = VK_NULL_HANDLE;
    std::array<bool, 768> previewShadingRejected_{};
    bool scalarPreviewRejected_ = false;
    VkPhysicalDeviceProperties physicalProperties_{};
    bool lightweightPreview_ = false;
    VkPhysicalDeviceMemoryProperties memoryProperties_{};
    VkPipeline captureColorPipeline_ = VK_NULL_HANDLE;
    VkPipeline captureColorDiagnosticPipeline_ = VK_NULL_HANDLE;
    VkPipeline captureComparisonSamplesPipeline_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout captureComparisonDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorPool captureComparisonDescriptorPool_ = VK_NULL_HANDLE;
    VkDescriptorSet captureComparisonDescriptorSet_ = VK_NULL_HANDLE;
    VkPipelineLayout captureComparisonPipelineLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout amazeDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorPool amazeDescriptorPool_ = VK_NULL_HANDLE;
    VkPipelineLayout amazePipelineLayout_ = VK_NULL_HANDLE;
    std::array<VkDescriptorSet, AmazeStageCount> amazeDescriptorSets_{};
    std::array<std::array<std::array<VkPipeline, AmazeStageCount>, AmazeInputCount>, 4> amazePipelines_{};
    AmazeWorkgroup amazeWorkgroup_{8, 8};
    int32_t amazePipelinePattern_ = -1;
    VkSampler sampler_ = VK_NULL_HANDLE;
    VkSampler rawIntegerSampler_ = VK_NULL_HANDLE;
    std::array<Frame, kFramesInFlight> frames_{};
    Frame captureFrame_{};
    uint32_t frameIndex_ = 0;
    uint32_t processingWidth_ = 0;
    uint32_t processingHeight_ = 0;
    uint32_t lastPresentedFrameIndex_ = 0;
    VkImage lastPresentedImage_ = VK_NULL_HANDLE;
    VkImage lastCleanPreviewImage_ = VK_NULL_HANDLE;
    int64_t lastPreviewTimestamp_ = 0;
    PreviewPresentation lastPresentation_;
    PreviewTexture histogramTexture_;
    VkCommandBuffer histogramCommand_ = VK_NULL_HANDLE;
    VkFence histogramFence_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout histogramDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorPool histogramDescriptorPool_ = VK_NULL_HANDLE;
    VkDescriptorSet histogramDescriptor_ = VK_NULL_HANDLE;
    VkPipelineLayout histogramPipelineLayout_ = VK_NULL_HANDLE;
    VkPipeline histogramPipeline_ = VK_NULL_HANDLE;
    HistogramKey histogramKey_;
    bool histogramPending_ = false;
    bool histogramBinsRequest_ = false;
    bool histogramGpuAvailable_ = false;
    bool histogramGpuRequest_ = false;
    uint64_t histogramSequence_ = 0;
    uint64_t presentedSequence_ = 0;
    uint64_t presentationEpoch_ = 0;
    bool hasPresentedFrame_ = false;
    bool lensSwitchRevealPending_ = false;
    bool lensSwitchRevealActive_ = false;
    std::chrono::steady_clock::time_point lensSwitchRevealStarted_{};
    VkImage captureImage_ = VK_NULL_HANDLE;
    VkDeviceMemory captureMemory_ = VK_NULL_HANDLE;
    VkImageView captureView_ = VK_NULL_HANDLE;
    uint64_t processingImageGeneration_ = 0;
    VkImage captureSpektraImage_ = VK_NULL_HANDLE;
    VkImage chromaImage_ = VK_NULL_HANDLE;
    VkDeviceMemory chromaMemory_ = VK_NULL_HANDLE;
    VkImageView chromaView_ = VK_NULL_HANDLE;
    VkPipeline chromaPipeline_ = VK_NULL_HANDLE;
    VkPipelineLayout chromaPipelineLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout chromaDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorPool chromaDescriptorPool_ = VK_NULL_HANDLE;
    std::array<VkDescriptorSet, 2> chromaDescriptors_{};
    float captureChromaStrength_ = 0.0f;
    bool chromaInitialized_ = false;
    VkDeviceMemory captureSpektraMemory_ = VK_NULL_HANDLE;
    VkImageView captureSpektraView_ = VK_NULL_HANDLE;
    static constexpr uint32_t kAmazeTileCore = 512;
    static constexpr uint32_t kAmazeTileHalo = 32;
    static constexpr uint32_t kAmzPlanes = 23;
    VkBuffer amzWorkBuffer_ = VK_NULL_HANDLE;
    VkDeviceMemory amzWorkMemory_ = VK_NULL_HANDLE;
    VkBufferView amzWorkView_ = VK_NULL_HANDLE;
    bool amzTexelReads_ = false;
    bool amzTexelReadsChecked_ = false;
    VkImage amazeDemosaicImage_ = VK_NULL_HANDLE;
    VkDeviceMemory amazeDemosaicMemory_ = VK_NULL_HANDLE;
    VkImageView amazeDemosaicView_ = VK_NULL_HANDLE;
    uint32_t amazeWidth_ = 0;
    uint32_t amazeHeight_ = 0;
    bool amazeLayoutsInitialized_ = false;
    bool captureHighlightRecovery_ = false;
    hr::HighlightRecovery highlightRecovery_;
    bool highlightRecoveryCreated_ = false;
    hr::HighlightRecovery::Frame highlightRecoveryFrame_;
    VkBuffer recoveredMosaicBuffer_ = VK_NULL_HANDLE;
    VkDeviceMemory recoveredMosaicMemory_ = VK_NULL_HANDLE;
    VkImage captureReadbackImage_ = VK_NULL_HANDLE;
    VkDeviceMemory captureReadbackMemory_ = VK_NULL_HANDLE;
    VkBuffer captureStaging_ = VK_NULL_HANDLE;
    VkDeviceMemory captureStagingMemory_ = VK_NULL_HANDLE;
    void* captureStagingMapped_ = nullptr;
    uint32_t captureWidth_ = 0;
    bool captureHalfFloat_ = false;
    uint32_t captureHeight_ = 0;
    bool captureInitialized_ = false;
    bool captureSpektraLayoutInitialized_ = false;
    bool captureReadbackInitialized_ = false;
    bool editorDeveloped_ = false;
    bool editorGraded_ = false;
    VkImage editorDevelopedImage_ = VK_NULL_HANDLE;
    std::array<std::byte, kSpektraFilmParametersSize> editorGradedFilm_{};
    double editorGradedTime_ = 0.0;
    bool editorGradedPreview_ = false;
    std::vector<EditorImage> editorSteps_;
    VkBuffer editorStaging_ = VK_NULL_HANDLE;
    VkDeviceMemory editorStagingMemory_ = VK_NULL_HANDLE;
    void* editorStagingMapped_ = nullptr;
    VkDeviceSize editorStagingSize_ = 0;
    VkSwapchainKHR swapchain_ = VK_NULL_HANDLE;
    VkFormat swapchainFormat_ = VK_FORMAT_UNDEFINED;
    bool presentSamplesSupported_ = false;
#if !defined(NDEBUG)
    uint64_t presentSampleSequence_ = 0;
#endif
    VkExtent2D swapchainExtent_{};
    VkExtent2D swapchainSurfaceExtent_{};
    VkSurfaceTransformFlagBitsKHR swapchainSurfaceTransform_ = VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR;
    bool compositorTurnsSwapchain_ = false;
    std::vector<VkImage> swapchainImages_;
    std::vector<VkImageView> swapchainViews_;
    VkRenderPass renderPass_ = VK_NULL_HANDLE;
    VkPipelineLayout presentPipelineLayout_ = VK_NULL_HANDLE;
    VkPipeline presentPipeline_ = VK_NULL_HANDLE;
    VkPipeline focusPipeline_ = VK_NULL_HANDLE;
    VkPipeline focusOverlayPipeline_ = VK_NULL_HANDLE;
    VkPipelineLayout focusPipelineLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout focusDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout loupeDescriptorLayout_ = VK_NULL_HANDLE;
    VkDescriptorSetLayout loupeDrawDescriptorLayout_ = VK_NULL_HANDLE;
    VkPipelineLayout loupePipelineLayout_ = VK_NULL_HANDLE;
    VkPipelineLayout loupeDrawPipelineLayout_ = VK_NULL_HANDLE;
    VkPipeline loupePreparePipeline_ = VK_NULL_HANDLE;
    std::array<VkPipeline, 2> loupeDemosaicPipelines_{};
    VkPipeline loupeRemosaicPipeline_ = VK_NULL_HANDLE;
    VkPipeline loupeScorePipeline_ = VK_NULL_HANDLE;
    VkPipeline loupeFinishPipeline_ = VK_NULL_HANDLE;
    VkPipeline loupeDrawPipeline_ = VK_NULL_HANDLE;
    std::mutex loupeMutex_;
    focus_loupe::Request loupeRequest_;
    // Laid out as described by focus_loupe::kResultSize.
    std::array<float, focus_loupe::kResultSize> loupeResult_{};
    uint32_t loupeReadings_ = 0;
    std::vector<float> loupeGroupFine_;
    std::vector<int> loupeColumns_;
    bool loupeErrorReported_ = false;
    // The DSP copy of the loupe's region: given up for good when a buffer cannot be shared or a region
    // differed from the CPU's, and for a while after a failed call.
    bool loupeDspRejected_ = false;
    bool loupeDspErrorReported_ = false;
    std::chrono::steady_clock::time_point loupeDspPausedUntil_{};
    std::vector<std::array<int32_t, 6>> loupeDspChecked_;
    std::vector<uint16_t> loupeCheck_;
    std::array<int32_t, 10> loupeCheckRecorded_{};
    uint32_t loupeChecks_ = 0;
    uint32_t loupeDeclines_ = 0;
    std::vector<VkFramebuffer> framebuffers_;
    mutable std::mutex diagnosticMutex_;
    std::mutex operationMutex_;
    std::recursive_mutex queueMutex_;
    std::unique_ptr<spektrafilm::VulkanRenderer> spektraRenderer_;
    std::string diagnostic_ = "Renderer created without a surface";
};

VulkanRenderer* renderer(jlong handle)
{
    return reinterpret_cast<VulkanRenderer*>(static_cast<intptr_t>(handle));
}

void throwRuntimeException(JNIEnv* environment, const char* message)
{
    jclass exceptionClass = environment->FindClass("java/lang/RuntimeException");
    if (exceptionClass != nullptr)
        environment->ThrowNew(exceptionClass, message);
}

} // namespace

extern "C" jlong JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeCreate(
    JNIEnv* environment,
    jobject,
    jstring cachePath)
{
    try {
        const char* chars = cachePath == nullptr ? nullptr : environment->GetStringUTFChars(cachePath, nullptr);
        const std::string path = chars == nullptr ? "" : chars;
        if (chars != nullptr) environment->ReleaseStringUTFChars(cachePath, chars);
        return static_cast<jlong>(
            reinterpret_cast<intptr_t>(new VulkanRenderer(path)));
    } catch (const std::exception& error) {
        throwRuntimeException(environment, error.what());
        return 0;
    }
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeWarmUp(
    JNIEnv*,
    jobject,
    jlong handle,
    jboolean preview,
    jint step,
    jint part)
{
    VulkanRenderer* instance = renderer(handle);
    const auto stepCount = preview == JNI_TRUE ? kWarmupStepCount : kExportWarmupStepCount;
    return instance != nullptr && step >= 0 && step < stepCount &&
        instance->warmUp(preview == JNI_TRUE, static_cast<uint32_t>(step), part) ? JNI_TRUE : JNI_FALSE;
}

extern "C" jint JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeWarmupPartCount(JNIEnv*, jclass, jboolean preview, jint step)
{
    return step > 0 && step <= 24
        ? spektrafilm::VulkanRenderer::startupPipelinePartCount(preview == JNI_TRUE, static_cast<uint32_t>(step - 1))
        : 1;
}

extern "C" jint JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeWarmupStepCount(JNIEnv*, jclass, jboolean preview)
{
    return preview == JNI_TRUE ? kWarmupStepCount : kExportWarmupStepCount;
}

extern "C" jlongArray JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePipelineCreationStats(JNIEnv* environment, jobject, jlong handle)
{
    VulkanRenderer* instance = renderer(handle);
    if (instance == nullptr) return nullptr;
    const auto stats = instance->pipelineCreationStats();
    jlongArray result = environment->NewLongArray(stats.size());
    if (result != nullptr) environment->SetLongArrayRegion(result, 0, stats.size(), stats.data());
    return result;
}

extern "C" jstring JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePreparationIdentity(JNIEnv* environment, jobject, jlong handle)
{
    return environment->NewStringUTF(renderer(handle)->preparationIdentity().c_str());
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeLoadedPipelineCache(JNIEnv*, jobject, jlong handle)
{
    return renderer(handle)->loadedPipelineCache() ? JNI_TRUE : JNI_FALSE;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetSurface(
    JNIEnv* environment,
    jobject,
    jlong handle,
    jobject surface)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->setSurface(environment, surface)
        ? JNI_TRUE : JNI_FALSE;
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetGpuPerformanceAllowed(
    JNIEnv*, jobject, jlong handle, jboolean allowed)
{
    if (VulkanRenderer* instance = renderer(handle))
        instance->setGpuPerformanceAllowed(allowed == JNI_TRUE);
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetFrameBudgetNs(
    JNIEnv*, jobject, jlong handle, jlong budgetNs)
{
    if (VulkanRenderer* instance = renderer(handle))
        instance->setFrameBudgetNs(static_cast<int64_t>(budgetNs));
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetGpuPerformanceActive(
    JNIEnv*, jobject, jlong handle, jboolean active)
{
    if (VulkanRenderer* instance = renderer(handle))
        instance->setGpuPerformanceActive(active == JNI_TRUE);
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeRender(
    JNIEnv* environment,
    jobject,
    jlong handle,
    jobject hardwareBuffer,
    jobject packedRawBytes,
    jobject rawParameters,
    jobject rawColorParameters,
    jobject geometryParameters,
    jobject spektraFilmParameters,
    jobject lensShadingMap,
    jint processingWidth,
    jint processingHeight,
    jobject performanceOutput,
    jobject exposureMeter,
    jlong videoTimestampNs,
    jlong rawUpload, jlong averageGroup, jint averageIndex, jint averageCount, jlong averageRevision,
    jlong previewTimestampNs,
    jobject ispHardwareBuffer, jobject ispPlanes, jobject ispParameters)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->render(
        environment, hardwareBuffer, packedRawBytes, rawParameters,
        rawColorParameters,
        geometryParameters,
        spektraFilmParameters,
        lensShadingMap,
        processingWidth, processingHeight, performanceOutput, exposureMeter, videoTimestampNs,
        reinterpret_cast<RawUploadPool::Lease*>(static_cast<intptr_t>(rawUpload)),
        averageGroup, averageIndex, averageCount, averageRevision,
        previewTimestampNs,
        ispHardwareBuffer, ispPlanes, ispParameters) ? JNI_TRUE : JNI_FALSE;
}

extern "C" jlong JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeRawUploads(JNIEnv*, jobject, jlong handle)
{
    try {
        auto* instance = renderer(handle);
        return instance ? reinterpret_cast<jlong>(new std::shared_ptr<RawUploadPool>(instance->rawUploads())) : 0;
    } catch (...) { return 0; }
}

extern "C" jlong JNICALL
Java_com_unspektrawesome_vulkan_RawUploadPool_nativeCopy(
    JNIEnv* environment, jobject, jlong handle, jobject source, jlong rowLayoutBytes)
{
    if (!handle || !source || rowLayoutBytes <= 0) return 0;
    const auto capacity = environment->GetDirectBufferCapacity(source);
    const auto* data = environment->GetDirectBufferAddress(source);
    if (!data || capacity <= 0) return 0;
    try {
        auto& pool = *reinterpret_cast<std::shared_ptr<RawUploadPool>*>(static_cast<intptr_t>(handle));
        return reinterpret_cast<jlong>(pool->copy(data, static_cast<size_t>(capacity),
            static_cast<size_t>(rowLayoutBytes)).release());
    } catch (...) { return 0; }
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_RawUploadPool_nativeRelease(JNIEnv*, jobject, jlong handle)
{
    delete reinterpret_cast<std::shared_ptr<RawUploadPool>*>(static_cast<intptr_t>(handle));
}

extern "C" jobject JNICALL
Java_com_unspektrawesome_vulkan_RawUpload_nativeBeginRead(JNIEnv* environment, jobject, jlong handle)
{
    auto* lease = reinterpret_cast<RawUploadPool::Lease*>(static_cast<intptr_t>(handle));
    if (!lease) return nullptr;
    void* data = lease->beginRead();
    if (!data) return nullptr;
    jobject buffer = environment->NewDirectByteBuffer(data, static_cast<jlong>(lease->size()));
    if (!buffer) lease->endRead();
    return buffer;
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_RawUpload_nativeEndRead(JNIEnv*, jobject, jlong handle)
{
    reinterpret_cast<RawUploadPool::Lease*>(static_cast<intptr_t>(handle))->endRead();
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_RawUpload_nativeRelease(JNIEnv*, jobject, jlong handle)
{
    delete reinterpret_cast<RawUploadPool::Lease*>(static_cast<intptr_t>(handle));
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetVideoColorSpace(
    JNIEnv* environment, jclass, jobject surface, jboolean fullRange)
{
    ANativeWindow* window = ANativeWindow_fromSurface(environment, surface);
    if (!window) return JNI_FALSE;
    const bool supported = VideoOutput::setColorSpace(window, fullRange == JNI_TRUE);
    ANativeWindow_release(window);
    return supported ? JNI_TRUE : JNI_FALSE;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetVideoSurface(
    JNIEnv* environment, jobject, jlong handle, jobject surface, jint width, jint height, jboolean fullRange)
{
    auto* instance = renderer(handle);
    return instance && instance->setVideoSurface(environment, surface, width, height, fullRange == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetFocusLoupe(JNIEnv* environment, jobject, jlong handle,
    jfloatArray values)
{
    auto* instance = renderer(handle);
    if (!instance || !values || environment->GetArrayLength(values) < 16) return;
    float data[16]{};
    environment->GetFloatArrayRegion(values, 0, 16, data);
    focus_loupe::Request request;
    request.enabled = data[0] > 0.5f;
    request.centerX = data[1];
    request.centerY = data[2];
    request.width = static_cast<int>(data[3]);
    request.height = static_cast<int>(data[4]);
    for (int i = 0; i < 4; ++i) request.rect[i] = data[5 + i];
    request.cornerRadius = data[9];
    request.peaking = data[10];
    request.opacity = data[11];
    request.noiseScale = data[12];
    request.noiseOffset = data[13];
    request.generation = static_cast<int64_t>(data[14]);
    bool valid = true;
    for (float value : data) valid = valid && std::isfinite(value);
    if (!valid || request.width <= 0 || request.height <= 0 || request.rect[2] <= 0.0f || request.rect[3] <= 0.0f)
        request.enabled = false;
    instance->setFocusLoupe(request);
}

extern "C" jfloatArray JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeFocusLoupeResult(JNIEnv* environment, jobject, jlong handle)
{
    auto* instance = renderer(handle);
    if (!instance) return nullptr;
    const auto values = instance->focusLoupeResult();
    jfloatArray result = environment->NewFloatArray(static_cast<jsize>(values.size()));
    if (result) environment->SetFloatArrayRegion(result, 0, static_cast<jsize>(values.size()), values.data());
    return result;
}

extern "C" jlong JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePresentedFrames(JNIEnv*, jobject, jlong handle)
{
    auto* instance = renderer(handle);
    return instance ? instance->presentedFrames() : -1;
}

extern "C" jlong JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeVideoFrames(JNIEnv*, jobject, jlong handle)
{
    auto* instance = renderer(handle);
    return instance ? instance->videoFrames() : -1;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePollExposureMeter(
    JNIEnv* environment, jobject, jlong handle, jobject buffer)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->pollExposureMeter(environment, buffer) ? JNI_TRUE : JNI_FALSE;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeBeginLensSwitchBlur(
    JNIEnv*,
    jobject,
    jlong handle)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->beginLensSwitchBlur()
        ? JNI_TRUE : JNI_FALSE;
}

extern "C" jintArray JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeHistogramBins(
    JNIEnv* environment, jobject, jlong handle, jfloat cropAspect, jlong generation)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr ? instance->histogramBins(environment, cropAspect, generation) : nullptr;
}

extern "C" jlong JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePreviewSnapshot(
    JNIEnv* environment, jobject, jlong handle, jobject bitmap)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr ? instance->previewSnapshot(environment, bitmap) : 0;
}

extern "C" jintArray JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeHistogramPixels(
    JNIEnv* environment, jobject, jlong handle, jfloat cropAspect)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr ? instance->histogramPixels(environment, cropAspect) : nullptr;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeCaptureAmaze(
    JNIEnv* environment,
    jobject,
    jlong handle,
    jobject hardwareBuffer,
    jobject packedRawBytes,
    jobject rawParameters,
    jobject rawColorParameters,
    jobject geometryParameters,
    jobject spektraFilmParameters,
    jobject lensShadingMap,
    jobject rgbaOutput,
    jdouble spektraTimeSeconds,
    jboolean halfFloatOutput,
    jboolean cooperativeScheduling,
    jboolean bitmapOutput,
    jint gpuPauseMillis)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->captureAmaze(
        environment, hardwareBuffer, packedRawBytes, rawParameters,
        rawColorParameters,
        geometryParameters,
        spektraFilmParameters,
        lensShadingMap, rgbaOutput,
        spektraTimeSeconds, halfFloatOutput == JNI_TRUE, cooperativeScheduling == JNI_TRUE,
        bitmapOutput == JNI_TRUE, static_cast<uint32_t>(std::clamp(gpuPauseMillis, 0, 20))) ? JNI_TRUE : JNI_FALSE;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeCaptureAmazeDiagnostics(
    JNIEnv* environment, jobject, jlong handle, jobject packedRawBytes, jobject rawParameters,
    jobject rawColorParameters, jobject geometryParameters, jobject spektraFilmParameters,
    jobject lensShadingMap, jobject bitmap, jdouble spektraTimeSeconds,
    jobject diagnosticsOutput, jint gpuPauseMillis)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->captureAmaze(
        environment, nullptr, packedRawBytes, rawParameters, rawColorParameters,
        geometryParameters, spektraFilmParameters, lensShadingMap, bitmap,
        spektraTimeSeconds, false, true, true,
        static_cast<uint32_t>(std::clamp(gpuPauseMillis, 0, 20)), diagnosticsOutput) ? JNI_TRUE : JNI_FALSE;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeEditorDevelop(
    JNIEnv* environment, jobject, jlong handle, jobject packedRawBytes, jobject rawParameters,
    jobject rawColorParameters, jobject geometryParameters, jobject lensShadingMap)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->editorDevelop(environment, packedRawBytes, rawParameters,
        rawColorParameters, geometryParameters, lensShadingMap) ? JNI_TRUE : JNI_FALSE;
}

extern "C" jboolean JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeEditorGrade(
    JNIEnv* environment, jobject, jlong handle, jobject spektraFilmParameters, jdouble timeSeconds, jobject bitmap,
    jfloat viewX, jfloat viewY, jfloat viewWidth, jfloat viewHeight, jboolean preview)
{
    VulkanRenderer* instance = renderer(handle);
    return instance != nullptr && instance->editorGrade(environment, spektraFilmParameters, timeSeconds, bitmap,
        viewX, viewY, viewWidth, viewHeight, preview == JNI_TRUE) ? JNI_TRUE : JNI_FALSE;
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeEditorRelease(JNIEnv*, jobject, jlong handle)
{
    VulkanRenderer* instance = renderer(handle);
    if (instance != nullptr) instance->editorRelease();
}

extern "C" jstring JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeGetDiagnosticString(
    JNIEnv* environment,
    jobject,
    jlong handle)
{
    VulkanRenderer* instance = renderer(handle);
    std::string value = instance != nullptr
        ? instance->diagnostic() : "Renderer is released";
    return environment->NewStringUTF(value.c_str());
}

extern "C" void JNICALL
Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeRelease(
    JNIEnv*,
    jobject,
    jlong handle)
{
    delete renderer(handle);
}

bool registerVulkanRenderer(JNIEnv* environment) {
    const JNINativeMethod methods0[] = {
        {"nativeCreate", "(Ljava/lang/String;)J", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeCreate)},
        {"nativeRawUploads", "(J)J", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeRawUploads)},
        {"nativeWarmUp", "(JZII)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeWarmUp)},
        {"nativePipelineCreationStats", "(J)[J", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePipelineCreationStats)},
        {"nativePreparationIdentity", "(J)Ljava/lang/String;", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePreparationIdentity)},
        {"nativeLoadedPipelineCache", "(J)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeLoadedPipelineCache)},
        {"nativeSetSurface", "(JLandroid/view/Surface;)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetSurface)},
        {"nativeSetGpuPerformanceActive", "(JZ)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetGpuPerformanceActive)},
        {"nativeSetGpuPerformanceAllowed", "(JZ)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetGpuPerformanceAllowed)},
        {"nativeSetFrameBudgetNs", "(JJ)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetFrameBudgetNs)},
        {"nativeSetVideoSurface", "(JLandroid/view/Surface;IIZ)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetVideoSurface)},
        {"nativeSetVideoColorSpace", "(Landroid/view/Surface;Z)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetVideoColorSpace)},
        {"nativeVideoFrames", "(J)J", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeVideoFrames)},
        {"nativePresentedFrames", "(J)J", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePresentedFrames)},
        {"nativeSetFocusLoupe", "(J[F)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeSetFocusLoupe)},
        {"nativeFocusLoupeResult", "(J)[F", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeFocusLoupeResult)},
        {"nativeBeginLensSwitchBlur", "(J)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeBeginLensSwitchBlur)},
        {"nativeHistogramPixels", "(JF)[I", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeHistogramPixels)},
        {"nativeHistogramBins", "(JFJ)[I", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeHistogramBins)},
        {"nativePreviewSnapshot", "(JLandroid/graphics/Bitmap;)J", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePreviewSnapshot)},
        {"nativePollExposureMeter", "(JLjava/nio/ByteBuffer;)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativePollExposureMeter)},
        {"nativeRender", "(JLandroid/hardware/HardwareBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;IILjava/nio/ByteBuffer;Ljava/nio/ByteBuffer;JJJIIJJLandroid/hardware/HardwareBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeRender)},
        {"nativeGetDiagnosticString", "(J)Ljava/lang/String;", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeGetDiagnosticString)},
        {"nativeCaptureAmaze", "(JLandroid/hardware/HardwareBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/lang/Object;DZZZI)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeCaptureAmaze)},
        {"nativeCaptureAmazeDiagnostics", "(JLjava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Landroid/graphics/Bitmap;DLjava/nio/ByteBuffer;I)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeCaptureAmazeDiagnostics)},
        {"nativeEditorDevelop", "(JLjava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;Ljava/nio/ByteBuffer;)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeEditorDevelop)},
        {"nativeEditorGrade", "(JLjava/nio/ByteBuffer;DLandroid/graphics/Bitmap;FFFFZ)Z", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeEditorGrade)},
        {"nativeEditorRelease", "(J)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeEditorRelease)},
        {"nativeRelease", "(J)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeRelease)},
        {"nativeWarmupPartCount", "(ZI)I", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeWarmupPartCount)},
        {"nativeWarmupStepCount", "(Z)I", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_VulkanRenderer_nativeWarmupStepCount)},
    };
    if (!registerNativeMethods(environment, "com/unspektrawesome/vulkan/VulkanRenderer", methods0)) return false;
    const JNINativeMethod methods1[] = {
        {"nativeCopy", "(JLjava/nio/ByteBuffer;J)J", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_RawUploadPool_nativeCopy)},
        {"nativeRelease", "(J)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_RawUploadPool_nativeRelease)},
    };
    if (!registerNativeMethods(environment, "com/unspektrawesome/vulkan/RawUploadPool", methods1)) return false;
    const JNINativeMethod methods2[] = {
        {"nativeBeginRead", "(J)Ljava/nio/ByteBuffer;", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_RawUpload_nativeBeginRead)},
        {"nativeEndRead", "(J)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_RawUpload_nativeEndRead)},
        {"nativeRelease", "(J)V", reinterpret_cast<void*>(Java_com_unspektrawesome_vulkan_RawUpload_nativeRelease)},
    };
    if (!registerNativeMethods(environment, "com/unspektrawesome/vulkan/RawUpload", methods2)) return false;
    return true;
}
