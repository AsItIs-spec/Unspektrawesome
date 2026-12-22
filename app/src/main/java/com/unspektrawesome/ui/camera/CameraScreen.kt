package com.unspektrawesome.ui.camera

import com.unspektrawesome.camera.LensCameraCheck
import androidx.compose.ui.draw.drawBehind
import com.unspektrawesome.language.languageSemantics
import com.unspektrawesome.language.AppLanguage
import com.unspektrawesome.video.landscapeVideoCrop
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import com.unspektrawesome.language.LanguageText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.unspektrawesome.camera.CameraDescriptor
import com.unspektrawesome.camera.CameraOrientation
import com.unspektrawesome.camera.LensFacing
import com.unspektrawesome.camera.LensRole
import com.unspektrawesome.camera.RawOutput
import com.unspektrawesome.preview.RawImportCapability
import com.unspektrawesome.preview.RawImportCapabilityState
import com.unspektrawesome.preview.RawImportStreamKey
import com.unspektrawesome.preview.CameraControlState
import com.unspektrawesome.preview.TapMeteringPhase
import com.unspektrawesome.preview.TapMeteringStatus
import com.unspektrawesome.settings.CameraPreferences
import com.unspektrawesome.settings.PreviewSlider
import com.unspektrawesome.settings.aeBalance
import com.unspektrawesome.settings.lensCaptureSettings
import com.unspektrawesome.camera.exposure.AeMode
import com.unspektrawesome.settings.withAeBalance
import com.unspektrawesome.settings.withAeEngine
import com.unspektrawesome.settings.LensButtonMapping
import com.unspektrawesome.settings.RawPreviewQuality
import com.unspektrawesome.settings.RawStreamSelection
import com.unspektrawesome.spektra.SpektraFilmParams
import com.unspektrawesome.spektra.SpektraState
import com.unspektrawesome.spektra.SpektraStateRepository
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

private val Accent: Color get() = CameraColors.Accent
private val Glass: Color get() = CameraColors.Glass
private val Muted: Color get() = CameraColors.Muted

@Composable
fun CameraScreen(
    cameras: List<CameraDescriptor>,
    selectedLensId: String?,
    preferences: CameraPreferences,
    status: String,
    vulkanDiagnostics: String,
    rawImportCapabilities: Map<RawImportStreamKey, RawImportCapability>,
    spektraRepository: SpektraStateRepository,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onLensSelected: (String) -> Unit,
    onPreferencesChanged: (CameraPreferences) -> Unit,
    onShutter: () -> Unit,
    onLockedRecording: () -> Unit = {},
    controlsLocked: Boolean = false,
    onControlsLockChanged: (Boolean) -> Unit = {},
    /** Starts a recording without ever stopping one; returns false when the microphone permission had to be requested. */
    onStartRecording: () -> Boolean = { false },
    onOpenGallery: () -> Unit,
    onOpenGalleryOverview: () -> Unit = onOpenGallery,
    viewfinderAspectRatio: Float,
    controlRotationDegrees: Float,
    lensSwitching: Boolean,
    // How the phone is physically held. Level and panorama guides follow it rather than the controls.
    deviceRotationDegrees: Float = controlRotationDegrees,
    startupLoading: Boolean,
    captureBusy: Boolean,
    captureInProgress: Boolean = captureBusy,
    captureFeedback: CaptureFeedback?,
    shutterFeedbackId: Long = 0,
    onManageCaptureQueue: (() -> Unit)? = null,
    lastPhotoUri: android.net.Uri?,
    tapMeteringStatus: TapMeteringStatus,
    exposureMeteringStatus: TapMeteringStatus = TapMeteringStatus(),
    trackedFace: com.unspektrawesome.preview.TrackedFaceBox? = null,
    onExposurePointChanged: (Float, Float) -> Unit = { _, _ -> },
    onFocusPointChanged: (Float, Float) -> Unit = { _, _ -> },
    onClearExposurePoint: () -> Unit = {},
    onViewfinderTap: (Float, Float) -> Unit,
    cameraControls: CameraControlState,
    onExposureCompensationChanged: (Int) -> Boolean,
    onAutoExposure: () -> Boolean,
    onIsoChanged: (Int) -> Boolean,
    onExposureTimeChanged: (Long) -> Boolean,
    onAutoFocus: () -> Boolean,
    onRestartPassiveFocus: () -> Boolean = { false },
    onFocusDistanceChanged: (Float) -> Boolean,
    onFocusPeakingVisibilityChanged: (Boolean) -> Unit = {},
    focusLoupeStatus: com.unspektrawesome.preview.FocusLoupeStatus = com.unspektrawesome.preview.FocusLoupeStatus(),
    onFocusLoupeChanged: (com.unspektrawesome.preview.FocusLoupeRequest?) -> Unit = {},
    onAutoWhiteBalance: () -> Boolean,
    onWhiteBalanceTemperatureChanged: (Int) -> Boolean,
    onWhiteBalanceTintChanged: (Int) -> Boolean = { false },
    viewfinderSpektraEnabled: Boolean = true,
    onViewfinderSpektraChanged: (Boolean) -> Unit = {},
    viewfinderRawPreview: Boolean = false,
    onViewfinderRawPreviewChanged: (Boolean) -> Unit = {},
    modeSwipeHintPending: Boolean = false,
    onModeSwipeHintFinished: () -> Unit = {},
    onGuideShown: (String) -> Unit = {},
    guideStep: Int = CAMERA_GUIDE_STEPS,
    onGuideStepChanged: (Int) -> Unit = {},
    processingGuideStep: Int = CAMERA_PROCESSING_GUIDE_STEPS,
    onProcessingGuideStepChanged: (Int) -> Unit = {},
    videoGuideStep: Int = VIDEO_GUIDE_STEPS,
    onVideoGuideStepChanged: (Int) -> Unit = {},
    onOpenGalleryGuide: () -> Unit = onOpenGallery,
    onCheckForUpdates: (() -> Unit)? = null,
    updateDialogVisible: Boolean = false,
    lensSessionRecovery: com.unspektrawesome.preview.LensSessionRecoveryStatus? = null,
    onCancelLensSessionRetries: () -> Unit = {},
    onRetryLensSession: () -> Unit = {},
    onHardwareShutterChanged: ((() -> Unit)?) -> Unit = {},
    /** Receives the handler that runs camera actions from buttons, or null while the camera controls are hidden. */
    onHardwareControlsChanged: (((com.unspektrawesome.controls.ControlAction, Int) -> Unit)?) -> Unit = {},
    locationStatus: String = "Off",
    onLocationEnabledChanged: (Boolean) -> Unit = { onPreferencesChanged(preferences.copy(saveLocation = it)) },
    onCameraVisibilityChanged: (Boolean) -> Unit = {},
    onRawSourceActive: (Boolean) -> Unit = {},
    onCropPreviewChanged: (com.unspektrawesome.capture.PhotoCrop?) -> Unit = {},
    viewfinderSurfaceAspectRatio: Float = viewfinderAspectRatio,
    cropTransitionRevision: Long = 0L,
    onCropTransitionFinished: (Long) -> Unit = {},
    onAutoLensDiscovery: (() -> Unit)? = null,
    manualLensProfilesRequest: Int = 0,
    cropOutputSize: (com.unspektrawesome.capture.PhotoCrop) -> com.unspektrawesome.camera.Size2d? = { null },
    readPreviewPerformance: () -> com.unspektrawesome.preview.PreviewPerformance = { com.unspektrawesome.preview.PreviewPerformance() },
    readHistogram: suspend (Float, Float) -> com.unspektrawesome.preview.RgbHistogram? = { _, _ -> null },
    onIsoPriority: () -> Boolean = { false },
    onShutterPriority: () -> Boolean = { false },
    onApplyLongShutter: () -> Boolean = { false },
    onCancelLongShutter: () -> Boolean = { false },
    captureExposureTimeNs: Long = 0L,
    captureExposureStartedAtMs: Long? = null,
    spektraAeFeedbackId: Int = 0,
    videoState: com.unspektrawesome.video.VideoRecordingState = com.unspektrawesome.video.VideoRecordingState(),
    burstState: com.unspektrawesome.burst.BurstStatus = com.unspektrawesome.burst.BurstStatus(),
    panoramaState: com.unspektrawesome.panorama.PanoramaState = com.unspektrawesome.panorama.PanoramaState(),
    onPanoramaModeChanged: (Boolean, Boolean) -> Unit = { _, _ -> },
    onPanoramaExportLater: (Boolean) -> Unit = {},
    onPanoramaProjection: (com.unspektrawesome.panorama.PanoramaProjection) -> Unit = {},
    onPanoramaAuto: () -> Unit = {},
    onGridAimRadiusChanged: (Double) -> Unit = {},
    onStopPanorama: () -> Unit = {},
    onBurstModeChanged: (Boolean) -> Unit = {},
    onVideoModeChanged: (Boolean) -> Unit = {},
    onVideoDownscaleChanged: (com.unspektrawesome.video.VideoDownscale) -> Unit = {},
    onVideoBitrateChanged: (Int) -> Unit = {},
    onVideoFrameRateChanged: (Int?) -> Unit = {},
    onCaptureGyroChanged: (Boolean) -> Unit = {},
    onLiveStabilizationChanged: (Boolean) -> Unit = {},
    onVideoChromaDenoiseChanged: (Boolean) -> Unit = {},
    onVideoChromaDenoiseStrengthChanged: (Float) -> Unit = {},
    onVideoHotPixelRemovalChanged: (Boolean) -> Unit = {},
    onStabilizationSettingsChanged: (com.unspektrawesome.video.LiveStabilizationSettings) -> Unit = {},
    onVideoOisChanged: (Boolean) -> Unit = {},
    onCheckLensFrameRates: LensCameraCheck? = null,
    onStopVideo: () -> Unit = {},
    viewfinder: @Composable BoxScope.() -> Unit,
) {
    // The content is a separate function so that neither part grows past the size Android compiles ahead of time.
    CameraScreenContent(CameraScreenInputs(
        cameras = cameras,
        selectedLensId = selectedLensId,
        preferences = preferences,
        status = status,
        vulkanDiagnostics = vulkanDiagnostics,
        rawImportCapabilities = rawImportCapabilities,
        spektraRepository = spektraRepository,
        hasCameraPermission = hasCameraPermission,
        onRequestCameraPermission = onRequestCameraPermission,
        onLensSelected = onLensSelected,
        onPreferencesChanged = onPreferencesChanged,
        onShutter = onShutter,
        onLockedRecording = onLockedRecording,
        controlsLocked = controlsLocked,
        onControlsLockChanged = onControlsLockChanged,
        onStartRecording = onStartRecording,
        onOpenGallery = onOpenGallery,
        onOpenGalleryOverview = onOpenGalleryOverview,
        viewfinderAspectRatio = viewfinderAspectRatio,
        controlRotationDegrees = controlRotationDegrees,
        lensSwitching = lensSwitching,
        deviceRotationDegrees = deviceRotationDegrees,
        startupLoading = startupLoading,
        captureBusy = captureBusy,
        captureInProgress = captureInProgress,
        captureFeedback = captureFeedback,
        shutterFeedbackId = shutterFeedbackId,
        onManageCaptureQueue = onManageCaptureQueue,
        lastPhotoUri = lastPhotoUri,
        tapMeteringStatus = tapMeteringStatus,
        exposureMeteringStatus = exposureMeteringStatus,
        trackedFace = trackedFace,
        onExposurePointChanged = onExposurePointChanged,
        onFocusPointChanged = onFocusPointChanged,
        onClearExposurePoint = onClearExposurePoint,
        onViewfinderTap = onViewfinderTap,
        cameraControls = cameraControls,
        onExposureCompensationChanged = onExposureCompensationChanged,
        onAutoExposure = onAutoExposure,
        onIsoChanged = onIsoChanged,
        onExposureTimeChanged = onExposureTimeChanged,
        onAutoFocus = onAutoFocus,
        onRestartPassiveFocus = onRestartPassiveFocus,
        onFocusDistanceChanged = onFocusDistanceChanged,
        onFocusPeakingVisibilityChanged = onFocusPeakingVisibilityChanged,
        focusLoupeStatus = focusLoupeStatus,
        onFocusLoupeChanged = onFocusLoupeChanged,
        onAutoWhiteBalance = onAutoWhiteBalance,
        onWhiteBalanceTemperatureChanged = onWhiteBalanceTemperatureChanged,
        onWhiteBalanceTintChanged = onWhiteBalanceTintChanged,
        viewfinderSpektraEnabled = viewfinderSpektraEnabled,
        onViewfinderSpektraChanged = onViewfinderSpektraChanged,
        viewfinderRawPreview = viewfinderRawPreview,
        onViewfinderRawPreviewChanged = onViewfinderRawPreviewChanged,
        modeSwipeHintPending = modeSwipeHintPending,
        onModeSwipeHintFinished = onModeSwipeHintFinished,
        onGuideShown = onGuideShown,
        guideStep = guideStep,
        onGuideStepChanged = onGuideStepChanged,
        processingGuideStep = processingGuideStep,
        onProcessingGuideStepChanged = onProcessingGuideStepChanged,
        videoGuideStep = videoGuideStep,
        onVideoGuideStepChanged = onVideoGuideStepChanged,
        onOpenGalleryGuide = onOpenGalleryGuide,
        onCheckForUpdates = onCheckForUpdates,
        updateDialogVisible = updateDialogVisible,
        lensSessionRecovery = lensSessionRecovery,
        onCancelLensSessionRetries = onCancelLensSessionRetries,
        onRetryLensSession = onRetryLensSession,
        onHardwareShutterChanged = onHardwareShutterChanged,
        onHardwareControlsChanged = onHardwareControlsChanged,
        locationStatus = locationStatus,
        onLocationEnabledChanged = onLocationEnabledChanged,
        onCameraVisibilityChanged = onCameraVisibilityChanged,
        onRawSourceActive = onRawSourceActive,
        onCropPreviewChanged = onCropPreviewChanged,
        viewfinderSurfaceAspectRatio = viewfinderSurfaceAspectRatio,
        cropTransitionRevision = cropTransitionRevision,
        onCropTransitionFinished = onCropTransitionFinished,
        onAutoLensDiscovery = onAutoLensDiscovery,
        manualLensProfilesRequest = manualLensProfilesRequest,
        cropOutputSize = cropOutputSize,
        readPreviewPerformance = readPreviewPerformance,
        readHistogram = readHistogram,
        onIsoPriority = onIsoPriority,
        onShutterPriority = onShutterPriority,
        onApplyLongShutter = onApplyLongShutter,
        onCancelLongShutter = onCancelLongShutter,
        captureExposureTimeNs = captureExposureTimeNs,
        captureExposureStartedAtMs = captureExposureStartedAtMs,
        spektraAeFeedbackId = spektraAeFeedbackId,
        videoState = videoState,
        burstState = burstState,
        panoramaState = panoramaState,
        onPanoramaModeChanged = onPanoramaModeChanged,
        onPanoramaExportLater = onPanoramaExportLater,
        onPanoramaProjection = onPanoramaProjection,
        onPanoramaAuto = onPanoramaAuto,
        onGridAimRadiusChanged = onGridAimRadiusChanged,
        onStopPanorama = onStopPanorama,
        onBurstModeChanged = onBurstModeChanged,
        onVideoModeChanged = onVideoModeChanged,
        onVideoDownscaleChanged = onVideoDownscaleChanged,
        onVideoBitrateChanged = onVideoBitrateChanged,
        onVideoFrameRateChanged = onVideoFrameRateChanged,
        onCaptureGyroChanged = onCaptureGyroChanged,
        onLiveStabilizationChanged = onLiveStabilizationChanged,
        onVideoChromaDenoiseChanged = onVideoChromaDenoiseChanged,
        onVideoChromaDenoiseStrengthChanged = onVideoChromaDenoiseStrengthChanged,
        onVideoHotPixelRemovalChanged = onVideoHotPixelRemovalChanged,
        onStabilizationSettingsChanged = onStabilizationSettingsChanged,
        onVideoOisChanged = onVideoOisChanged,
        onCheckLensFrameRates = onCheckLensFrameRates,
        onStopVideo = onStopVideo,
        viewfinder = viewfinder,
    ))
}

/** The inputs of [CameraScreen], handed to its content in one piece. */
private class CameraScreenInputs(
    @JvmField val cameras: List<CameraDescriptor>,
    @JvmField val selectedLensId: String?,
    @JvmField val preferences: CameraPreferences,
    @JvmField val status: String,
    @JvmField val vulkanDiagnostics: String,
    @JvmField val rawImportCapabilities: Map<RawImportStreamKey, RawImportCapability>,
    @JvmField val spektraRepository: SpektraStateRepository,
    @JvmField val hasCameraPermission: Boolean,
    @JvmField val onRequestCameraPermission: () -> Unit,
    @JvmField val onLensSelected: (String) -> Unit,
    @JvmField val onPreferencesChanged: (CameraPreferences) -> Unit,
    @JvmField val onShutter: () -> Unit,
    @JvmField val onLockedRecording: () -> Unit,
    @JvmField val controlsLocked: Boolean,
    @JvmField val onControlsLockChanged: (Boolean) -> Unit,
    @JvmField val onStartRecording: () -> Boolean,
    @JvmField val onOpenGallery: () -> Unit,
    @JvmField val onOpenGalleryOverview: () -> Unit,
    @JvmField val viewfinderAspectRatio: Float,
    @JvmField val controlRotationDegrees: Float,
    @JvmField val lensSwitching: Boolean,
    @JvmField val deviceRotationDegrees: Float,
    @JvmField val startupLoading: Boolean,
    @JvmField val captureBusy: Boolean,
    @JvmField val captureInProgress: Boolean,
    @JvmField val captureFeedback: CaptureFeedback?,
    @JvmField val shutterFeedbackId: Long,
    @JvmField val onManageCaptureQueue: (() -> Unit)?,
    @JvmField val lastPhotoUri: android.net.Uri?,
    @JvmField val tapMeteringStatus: TapMeteringStatus,
    @JvmField val exposureMeteringStatus: TapMeteringStatus,
    @JvmField val trackedFace: com.unspektrawesome.preview.TrackedFaceBox?,
    @JvmField val onExposurePointChanged: (Float, Float) -> Unit,
    @JvmField val onFocusPointChanged: (Float, Float) -> Unit,
    @JvmField val onClearExposurePoint: () -> Unit,
    @JvmField val onViewfinderTap: (Float, Float) -> Unit,
    @JvmField val cameraControls: CameraControlState,
    @JvmField val onExposureCompensationChanged: (Int) -> Boolean,
    @JvmField val onAutoExposure: () -> Boolean,
    @JvmField val onIsoChanged: (Int) -> Boolean,
    @JvmField val onExposureTimeChanged: (Long) -> Boolean,
    @JvmField val onAutoFocus: () -> Boolean,
    @JvmField val onRestartPassiveFocus: () -> Boolean,
    @JvmField val onFocusDistanceChanged: (Float) -> Boolean,
    @JvmField val onFocusPeakingVisibilityChanged: (Boolean) -> Unit,
    @JvmField val focusLoupeStatus: com.unspektrawesome.preview.FocusLoupeStatus,
    @JvmField val onFocusLoupeChanged: (com.unspektrawesome.preview.FocusLoupeRequest?) -> Unit,
    @JvmField val onAutoWhiteBalance: () -> Boolean,
    @JvmField val onWhiteBalanceTemperatureChanged: (Int) -> Boolean,
    @JvmField val onWhiteBalanceTintChanged: (Int) -> Boolean,
    @JvmField val viewfinderSpektraEnabled: Boolean,
    @JvmField val onViewfinderSpektraChanged: (Boolean) -> Unit,
    @JvmField val viewfinderRawPreview: Boolean,
    @JvmField val onViewfinderRawPreviewChanged: (Boolean) -> Unit,
    @JvmField val modeSwipeHintPending: Boolean,
    @JvmField val onModeSwipeHintFinished: () -> Unit,
    @JvmField val onGuideShown: (String) -> Unit,
    @JvmField val guideStep: Int,
    @JvmField val onGuideStepChanged: (Int) -> Unit,
    @JvmField val processingGuideStep: Int,
    @JvmField val onProcessingGuideStepChanged: (Int) -> Unit,
    @JvmField val videoGuideStep: Int,
    @JvmField val onVideoGuideStepChanged: (Int) -> Unit,
    @JvmField val onOpenGalleryGuide: () -> Unit,
    @JvmField val onCheckForUpdates: (() -> Unit)?,
    @JvmField val updateDialogVisible: Boolean,
    @JvmField val lensSessionRecovery: com.unspektrawesome.preview.LensSessionRecoveryStatus?,
    @JvmField val onCancelLensSessionRetries: () -> Unit,
    @JvmField val onRetryLensSession: () -> Unit,
    @JvmField val onHardwareShutterChanged: ((() -> Unit)?) -> Unit,
    @JvmField val onHardwareControlsChanged: (((com.unspektrawesome.controls.ControlAction, Int) -> Unit)?) -> Unit,
    @JvmField val locationStatus: String,
    @JvmField val onLocationEnabledChanged: (Boolean) -> Unit,
    @JvmField val onCameraVisibilityChanged: (Boolean) -> Unit,
    @JvmField val onRawSourceActive: (Boolean) -> Unit,
    @JvmField val onCropPreviewChanged: (com.unspektrawesome.capture.PhotoCrop?) -> Unit,
    @JvmField val viewfinderSurfaceAspectRatio: Float,
    @JvmField val cropTransitionRevision: Long,
    @JvmField val onCropTransitionFinished: (Long) -> Unit,
    @JvmField val onAutoLensDiscovery: (() -> Unit)?,
    @JvmField val manualLensProfilesRequest: Int,
    @JvmField val cropOutputSize: (com.unspektrawesome.capture.PhotoCrop) -> com.unspektrawesome.camera.Size2d?,
    @JvmField val readPreviewPerformance: () -> com.unspektrawesome.preview.PreviewPerformance,
    @JvmField val readHistogram: suspend (Float, Float) -> com.unspektrawesome.preview.RgbHistogram?,
    @JvmField val onIsoPriority: () -> Boolean,
    @JvmField val onShutterPriority: () -> Boolean,
    @JvmField val onApplyLongShutter: () -> Boolean,
    @JvmField val onCancelLongShutter: () -> Boolean,
    @JvmField val captureExposureTimeNs: Long,
    @JvmField val captureExposureStartedAtMs: Long?,
    @JvmField val spektraAeFeedbackId: Int,
    @JvmField val videoState: com.unspektrawesome.video.VideoRecordingState,
    @JvmField val burstState: com.unspektrawesome.burst.BurstStatus,
    @JvmField val panoramaState: com.unspektrawesome.panorama.PanoramaState,
    @JvmField val onPanoramaModeChanged: (Boolean, Boolean) -> Unit,
    @JvmField val onPanoramaExportLater: (Boolean) -> Unit,
    @JvmField val onPanoramaProjection: (com.unspektrawesome.panorama.PanoramaProjection) -> Unit,
    @JvmField val onPanoramaAuto: () -> Unit,
    @JvmField val onGridAimRadiusChanged: (Double) -> Unit,
    @JvmField val onStopPanorama: () -> Unit,
    @JvmField val onBurstModeChanged: (Boolean) -> Unit,
    @JvmField val onVideoModeChanged: (Boolean) -> Unit,
    @JvmField val onVideoDownscaleChanged: (com.unspektrawesome.video.VideoDownscale) -> Unit,
    @JvmField val onVideoBitrateChanged: (Int) -> Unit,
    @JvmField val onVideoFrameRateChanged: (Int?) -> Unit,
    @JvmField val onCaptureGyroChanged: (Boolean) -> Unit,
    @JvmField val onLiveStabilizationChanged: (Boolean) -> Unit,
    @JvmField val onVideoChromaDenoiseChanged: (Boolean) -> Unit,
    @JvmField val onVideoChromaDenoiseStrengthChanged: (Float) -> Unit,
    @JvmField val onVideoHotPixelRemovalChanged: (Boolean) -> Unit,
    @JvmField val onStabilizationSettingsChanged: (com.unspektrawesome.video.LiveStabilizationSettings) -> Unit,
    @JvmField val onVideoOisChanged: (Boolean) -> Unit,
    @JvmField val onCheckLensFrameRates: LensCameraCheck?,
    @JvmField val onStopVideo: () -> Unit,
    @JvmField val viewfinder: @Composable BoxScope.() -> Unit,
)

// The camera screen's layout block captures every value it uses. Grouping callbacks keeps that count low enough for
// the release optimizer, which can otherwise generate code that Android rejects.
private class ManualControlActions(
    val onExposureCompensationChanged: (Int) -> Boolean,
    val onAutoExposure: () -> Boolean,
    val onIsoChanged: (Int) -> Boolean,
    val onExposureTimeChanged: (Long) -> Boolean,
    val onAutoFocus: () -> Boolean,
    val onFocusDistanceChanged: (Float) -> Boolean,
    val onAutoWhiteBalance: () -> Boolean,
    val onWhiteBalanceTemperatureChanged: (Int) -> Boolean,
    val onWhiteBalanceTintChanged: (Int) -> Boolean,
    val onIsoPriority: () -> Boolean,
    val onShutterPriority: () -> Boolean,
    val onFocusSliding: (Boolean) -> Unit,
)

private class VideoProcessingActions(
    val onVideoChromaDenoiseChanged: (Boolean) -> Unit,
    val onVideoChromaDenoiseStrengthChanged: (Float) -> Unit,
    val onVideoHotPixelRemovalChanged: (Boolean) -> Unit,
)

@Composable
private fun CameraScreenContent(inputs: CameraScreenInputs) {
    val cameras = inputs.cameras
    val selectedLensId = inputs.selectedLensId
    val preferences = inputs.preferences
    val status = inputs.status
    val vulkanDiagnostics = inputs.vulkanDiagnostics
    val rawImportCapabilities = inputs.rawImportCapabilities
    val spektraRepository = inputs.spektraRepository
    val hasCameraPermission = inputs.hasCameraPermission
    val onRequestCameraPermission = inputs.onRequestCameraPermission
    val onLensSelected = inputs.onLensSelected
    val onPreferencesChanged = inputs.onPreferencesChanged
    val onShutter = inputs.onShutter
    val onLockedRecording = inputs.onLockedRecording
    val controlsLocked = inputs.controlsLocked
    val onControlsLockChanged = inputs.onControlsLockChanged
    val onStartRecording = inputs.onStartRecording
    val onOpenGallery = inputs.onOpenGallery
    val onOpenGalleryOverview = inputs.onOpenGalleryOverview
    val viewfinderAspectRatio = inputs.viewfinderAspectRatio
    val controlRotationDegrees = inputs.controlRotationDegrees
    val lensSwitching = inputs.lensSwitching
    val deviceRotationDegrees = inputs.deviceRotationDegrees
    val startupLoading = inputs.startupLoading
    val captureBusy = inputs.captureBusy
    val captureInProgress = inputs.captureInProgress
    val captureFeedback = inputs.captureFeedback
    val shutterFeedbackId = inputs.shutterFeedbackId
    val onManageCaptureQueue = inputs.onManageCaptureQueue
    val lastPhotoUri = inputs.lastPhotoUri
    val tapMeteringStatus = inputs.tapMeteringStatus
    val exposureMeteringStatus = inputs.exposureMeteringStatus
    val trackedFace = inputs.trackedFace
    val onExposurePointChanged = inputs.onExposurePointChanged
    val onFocusPointChanged = inputs.onFocusPointChanged
    val onClearExposurePoint = inputs.onClearExposurePoint
    val onViewfinderTap = inputs.onViewfinderTap
    val cameraControls = inputs.cameraControls
    val onExposureCompensationChanged = inputs.onExposureCompensationChanged
    val onAutoExposure = inputs.onAutoExposure
    val onIsoChanged = inputs.onIsoChanged
    val onExposureTimeChanged = inputs.onExposureTimeChanged
    val onAutoFocus = inputs.onAutoFocus
    val onRestartPassiveFocus = inputs.onRestartPassiveFocus
    val onFocusDistanceChanged = inputs.onFocusDistanceChanged
    val onFocusPeakingVisibilityChanged = inputs.onFocusPeakingVisibilityChanged
    val focusLoupeStatus = inputs.focusLoupeStatus
    val onFocusLoupeChanged = inputs.onFocusLoupeChanged
    val onAutoWhiteBalance = inputs.onAutoWhiteBalance
    val onWhiteBalanceTemperatureChanged = inputs.onWhiteBalanceTemperatureChanged
    val onWhiteBalanceTintChanged = inputs.onWhiteBalanceTintChanged
    val viewfinderSpektraEnabled = inputs.viewfinderSpektraEnabled
    val onViewfinderSpektraChanged = inputs.onViewfinderSpektraChanged
    val viewfinderRawPreview = inputs.viewfinderRawPreview
    val onViewfinderRawPreviewChanged = inputs.onViewfinderRawPreviewChanged
    val modeSwipeHintPending = inputs.modeSwipeHintPending
    val onModeSwipeHintFinished = inputs.onModeSwipeHintFinished
    val onGuideShown = inputs.onGuideShown
    val guideStep = inputs.guideStep
    val onGuideStepChanged = inputs.onGuideStepChanged
    val processingGuideStep = inputs.processingGuideStep
    val onProcessingGuideStepChanged = inputs.onProcessingGuideStepChanged
    val videoGuideStep = inputs.videoGuideStep
    val onVideoGuideStepChanged = inputs.onVideoGuideStepChanged
    val onOpenGalleryGuide = inputs.onOpenGalleryGuide
    val onCheckForUpdates = inputs.onCheckForUpdates
    val updateDialogVisible = inputs.updateDialogVisible
    val lensSessionRecovery = inputs.lensSessionRecovery
    val onCancelLensSessionRetries = inputs.onCancelLensSessionRetries
    val onRetryLensSession = inputs.onRetryLensSession
    val onHardwareShutterChanged = inputs.onHardwareShutterChanged
    val onHardwareControlsChanged = inputs.onHardwareControlsChanged
    val locationStatus = inputs.locationStatus
    val onLocationEnabledChanged = inputs.onLocationEnabledChanged
    val onCameraVisibilityChanged = inputs.onCameraVisibilityChanged
    val onRawSourceActive = inputs.onRawSourceActive
    val onCropPreviewChanged = inputs.onCropPreviewChanged
    val viewfinderSurfaceAspectRatio = inputs.viewfinderSurfaceAspectRatio
    val cropTransitionRevision = inputs.cropTransitionRevision
    val onCropTransitionFinished = inputs.onCropTransitionFinished
    val onAutoLensDiscovery = inputs.onAutoLensDiscovery
    val manualLensProfilesRequest = inputs.manualLensProfilesRequest
    val cropOutputSize = inputs.cropOutputSize
    val readPreviewPerformance = inputs.readPreviewPerformance
    val readHistogram = inputs.readHistogram
    val onIsoPriority = inputs.onIsoPriority
    val onShutterPriority = inputs.onShutterPriority
    val onApplyLongShutter = inputs.onApplyLongShutter
    val onCancelLongShutter = inputs.onCancelLongShutter
    val captureExposureTimeNs = inputs.captureExposureTimeNs
    val captureExposureStartedAtMs = inputs.captureExposureStartedAtMs
    val spektraAeFeedbackId = inputs.spektraAeFeedbackId
    val videoState = inputs.videoState
    val burstState = inputs.burstState
    val panoramaState = inputs.panoramaState
    val onPanoramaModeChanged = inputs.onPanoramaModeChanged
    val onPanoramaExportLater = inputs.onPanoramaExportLater
    val onPanoramaProjection = inputs.onPanoramaProjection
    val onPanoramaAuto = inputs.onPanoramaAuto
    val onGridAimRadiusChanged = inputs.onGridAimRadiusChanged
    val onStopPanorama = inputs.onStopPanorama
    val onBurstModeChanged = inputs.onBurstModeChanged
    val onVideoModeChanged = inputs.onVideoModeChanged
    val onVideoDownscaleChanged = inputs.onVideoDownscaleChanged
    val onVideoBitrateChanged = inputs.onVideoBitrateChanged
    val onVideoFrameRateChanged = inputs.onVideoFrameRateChanged
    val onCaptureGyroChanged = inputs.onCaptureGyroChanged
    val onLiveStabilizationChanged = inputs.onLiveStabilizationChanged
    val onStabilizationSettingsChanged = inputs.onStabilizationSettingsChanged
    val onVideoOisChanged = inputs.onVideoOisChanged
    val onCheckLensFrameRates = inputs.onCheckLensFrameRates
    val onStopVideo = inputs.onStopVideo
    val viewfinder = inputs.viewfinder
    val cameraView = androidx.compose.ui.platform.LocalView.current
    val cameraHaptics = rememberCameraHaptics(enabled = !videoState.enabled && !videoState.busy)
    val recordingInProgress = videoState.phase == com.unspektrawesome.video.VideoPhase.STARTING ||
        videoState.phase == com.unspektrawesome.video.VideoPhase.RECORDING
    val shutterWarningFrameRate = if (videoState.enabled)
        videoState.frameRateOverride ?: preferences.lensCaptureSettings().frameRate ?: 30 else 30
    val shutterWarningThresholdNs = 1_000_000_000L / shutterWarningFrameRate
    var pendingLensSelection by rememberSaveable { mutableStateOf<String?>(null) }
    val selectLens by rememberUpdatedState(onLensSelected)
    val lensChangeBusy = captureInProgress || burstState.busy || videoState.busy || panoramaState.busy
    LaunchedEffect(pendingLensSelection, lensChangeBusy) {
        if (com.unspektrawesome.BuildConfig.DEBUG) com.unspektrawesome.diagnostics.InternalLogRecorder.event("LensInput",
            "pending=$pendingLensSelection busy=$lensChangeBusy acquiring=$captureInProgress burst=${burstState.busy} video=${videoState.busy} panorama=${panoramaState.busy}")
        if (!lensChangeBusy) pendingLensSelection?.let { target ->
            pendingLensSelection = null
            selectLens(target)
        }
    }
    DisposableEffect(videoState.busy, panoramaState.busy, cameraView) {
        val previous = cameraView.keepScreenOn
        if (videoState.busy || panoramaState.busy) cameraView.keepScreenOn = true
        onDispose { cameraView.keepScreenOn = previous }
    }
    BackHandler(videoState.busy) { onStopVideo() }
    BackHandler(panoramaState.recording) { onStopPanorama() }
    val cameraGuide = CameraGuideStep.entries.getOrNull(guideStep).takeUnless { videoState.enabled || panoramaState.enabled || modeSwipeHintPending }
    val requestBurstStorage = com.unspektrawesome.burst.rememberBurstStorageAccess()
    val videoGuide = VideoGuideStep.entries.getOrNull(videoGuideStep).takeIf { videoState.enabled && !modeSwipeHintPending }
    var spektraVisible by rememberSaveable {
        mutableStateOf(cameraGuide in setOf(CameraGuideStep.CHOOSE_LOOK, CameraGuideStep.REORDER_CARDS, CameraGuideStep.CLOSE_CONTROLS))
    }
    var recordingSliders by remember(recordingInProgress) { mutableStateOf(emptySet<PreviewSlider>()) }
    var previewSliders by remember(preferences.expandedPreviewSliders) {
        mutableStateOf(preferences.expandedPreviewSliders)
    }
    val expandedSliders = if (recordingInProgress) recordingSliders else previewSliders
    fun setPreviewSliderExpanded(slider: PreviewSlider, expanded: Boolean) {
        val current = if (recordingInProgress) recordingSliders else previewSliders
        val selection = if (expanded) current + slider else current - slider
        if (recordingInProgress) recordingSliders = selection
        else {
            previewSliders = selection
            onPreferencesChanged(preferences.copy(expandedPreviewSliders = selection))
        }
    }
    var advancedSpektraVisible by rememberSaveable { mutableStateOf(false) }
    var videoFramingVisible by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(videoState.enabled, videoState.busy) {
        if (!videoState.enabled || videoState.busy) videoFramingVisible = false
    }
    var customSelectionRequest by rememberSaveable { mutableStateOf(0) }
    var processingSelectionRequest by rememberSaveable { mutableStateOf(0) }
    var customSectionVisible by rememberSaveable { mutableStateOf(false) }
    val guideTargets = remember { mutableStateMapOf<String, Rect>() }
    fun openProfileEditor() {
        videoFramingVisible = false
        advancedSpektraVisible = true
        if (cameraGuide == CameraGuideStep.CREATE_PROFILE) onGuideStepChanged(CameraGuideStep.SAVE_PROFILE.ordinal)
        if (!viewfinderSpektraEnabled) onViewfinderSpektraChanged(true)
    }
    var settingsVisible by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(manualLensProfilesRequest) { if (manualLensProfilesRequest > 0) settingsVisible = true }
    var compositionToolsOpen by remember { mutableStateOf(false) }
    var previewCrop by remember { mutableStateOf<com.unspektrawesome.capture.PhotoCrop?>(null) }
    CameraBrightness(preferences.maxBrightness, !settingsVisible && !updateDialogVisible)
    val currentVisibilityChanged by rememberUpdatedState(onCameraVisibilityChanged)
    DisposableEffect(settingsVisible) {
        currentVisibilityChanged(!settingsVisible)
        onDispose { currentVisibilityChanged(false) }
    }
    val processingGuideActive = !modeSwipeHintPending && !videoState.enabled && guideStep >= CAMERA_GUIDE_STEPS && processingGuideStep < CAMERA_PROCESSING_GUIDE_STEPS
    fun openGalleryGuide() {
        onProcessingGuideStepChanged(CAMERA_PROCESSING_GUIDE_STEPS)
        onOpenGalleryGuide()
    }
    // Set when Settings is opened from a lens's profile list, so it starts on the Lens Profiles page.
    var settingsOnLensProfiles by rememberSaveable { mutableStateOf(false) }
    fun closeSettings() {
        settingsVisible = false
        settingsOnLensProfiles = false
        if (processingGuideActive && processingGuideStep in 1..2) onProcessingGuideStepChanged(3)
    }
    var recoveryDismissed by remember(lensSessionRecovery, selectedLensId, preferences.activeLensProfileId) {
        mutableStateOf(false)
    }
    val showLensFailureCard = lensSessionRecovery?.busy == false && recoveryDismissed
    val visibleFeedback = if (showLensFailureCard) CaptureFeedback(CaptureFeedbackKind.Error,
        "Camera ${lensSessionRecovery.lensName} failed to start", "Details") else captureFeedback
    val bannerFeedback = visibleFeedback?.takeIf { it.requiresAttention }
    val lensRecoveryDialogVisible = lensSessionRecovery != null && !settingsVisible && !recoveryDismissed
    if (lensRecoveryDialogVisible) {
        LensSessionRecoveryDialog(lensSessionRecovery,
            onCancel = onCancelLensSessionRetries,
            onRetry = onRetryLensSession,
            onClose = { recoveryDismissed = true },
            onLensSettings = {
                onCancelLensSessionRetries()
                settingsVisible = true
            })
    }
    var activeCameraParameter by rememberSaveable { mutableStateOf<CameraParameter?>(null) }
    val shutterFlash = remember { Animatable(0f) }
    var lastShutterFeedbackId by remember { mutableStateOf(shutterFeedbackId) }
    LaunchedEffect(shutterFeedbackId) {
        if (shutterFeedbackId != lastShutterFeedbackId) {
            lastShutterFeedbackId = shutterFeedbackId
            shutterFlash.snapTo(1f)
            shutterFlash.animateTo(0f, tween(160, easing = LinearEasing))
        }
    }
    val spektra by spektraRepository.state.collectAsState()
    // The editor's picture source. RAW stops the camera; leaving the editor always returns to the viewfinder.
    val rawSource = rememberRawSourceState(spektraRepository)
    val rawSourceActive = rawSource.raw
    LaunchedEffect(rawSourceActive) { onRawSourceActive(rawSourceActive) }
    DisposableEffect(Unit) { onDispose { onRawSourceActive(false) } }
    LaunchedEffect(advancedSpektraVisible) { if (!advancedSpektraVisible && rawSource.raw) rawSource.live() }
    var showSpektraAeFeedback by remember { mutableStateOf(false) }
    val accessibilityManager = LocalAccessibilityManager.current
    LaunchedEffect(spektraAeFeedbackId) {
        showSpektraAeFeedback = spektraAeFeedbackId != 0
        if (showSpektraAeFeedback) {
            delay(accessibilityManager?.calculateRecommendedTimeoutMillis(2_000L, containsText = true) ?: 2_000L)
            showSpektraAeFeedback = false
        }
    }
    val guideLook = remember(guideStep, videoState.enabled) { spektra.params }
    LaunchedEffect(guideStep, spektra.params) {
        if (cameraGuide == CameraGuideStep.CHOOSE_LOOK && spektra.params != guideLook)
            onGuideStepChanged(CameraGuideStep.REORDER_CARDS.ordinal)
    }
    fun setSpektraVisible(visible: Boolean) {
        if (visible && panoramaState.busy) return
        if (visible) videoFramingVisible = false
        if (spektraVisible == visible) return
        spektraVisible = visible
        if (visible && cameraGuide == CameraGuideStep.OPEN_CONTROLS) onGuideStepChanged(CameraGuideStep.CHOOSE_LOOK.ordinal)
        if (!visible && cameraGuide in setOf(CameraGuideStep.CHOOSE_LOOK, CameraGuideStep.REORDER_CARDS, CameraGuideStep.CLOSE_CONTROLS))
            onGuideStepChanged(CameraGuideStep.PREVIEW.ordinal)
        if (!visible) advancedSpektraVisible = false
    }
    val enabledCameras = remember(cameras, preferences) {
        LensButtonMapping.resolvedCameras(cameras, preferences)
    }
    var actionsVisible by rememberSaveable { mutableStateOf(false) }
    var customCropRequest by remember { mutableStateOf(0) }
    fun toggleVideoFraming() {
        if (videoState.busy) return
        setSpektraVisible(false)
        advancedSpektraVisible = false
        activeCameraParameter = null
        actionsVisible = false
        videoFramingVisible = !videoFramingVisible
    }
    var resetLookConfirmationVisible by rememberSaveable { mutableStateOf(false) }
    val peakingStrength = preferences.peakingStrengthFor(cameraControls.autoFocus)
    val focusPeakingActive = peakingStrength != null &&
        (cameraControls.autoFocus || activeCameraParameter == CameraParameter.FOCUS) && !spektraVisible && !advancedSpektraVisible &&
        !settingsVisible && !actionsVisible && !compositionToolsOpen
    val currentPeakingVisibilityChanged by rememberUpdatedState(onFocusPeakingVisibilityChanged)
    LaunchedEffect(focusPeakingActive) { currentPeakingVisibilityChanged(focusPeakingActive) }
    DisposableEffect(Unit) { onDispose { currentPeakingVisibilityChanged(false) } }
    val currentFocusLoupeChanged by rememberUpdatedState(onFocusLoupeChanged)
    DisposableEffect(Unit) { onDispose { currentFocusLoupeChanged(null) } }
    var viewfinderSurfaceBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var histogramBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    LaunchedEffect(preferences.histogramEnabled) { if (!preferences.histogramEnabled) histogramBounds = null }
    var loupeBounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val loupeSelected = preferences.focusAssist == com.unspektrawesome.settings.FocusAssist.LOUPE
    val loupeControlsFree = !spektraVisible && !advancedSpektraVisible && !settingsVisible && !actionsVisible && !compositionToolsOpen
    // Opening FOCUS shows the loupe before the first adjustment, as manual focusing starts there.
    // Sliding on the focus value opens the loupe too, and keeps it a moment after the finger lifts.
    var focusSlideLoupe by remember { mutableStateOf(false) }
    val focusSlideScope = rememberCoroutineScope()
    var focusSlideJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val onFocusSliding: (Boolean) -> Unit = { sliding ->
        focusSlideJob?.cancel()
        if (sliding) focusSlideLoupe = true
        else focusSlideJob = focusSlideScope.launch { delay(1_200); focusSlideLoupe = false }
    }
    val manualActions = remember(onExposureCompensationChanged, onAutoExposure, onIsoChanged, onExposureTimeChanged,
        onAutoFocus, onFocusDistanceChanged, onAutoWhiteBalance, onWhiteBalanceTemperatureChanged,
        onWhiteBalanceTintChanged, onIsoPriority, onShutterPriority, onFocusSliding) {
        ManualControlActions(onExposureCompensationChanged, onAutoExposure, onIsoChanged, onExposureTimeChanged,
            onAutoFocus, onFocusDistanceChanged, onAutoWhiteBalance, onWhiteBalanceTemperatureChanged,
            onWhiteBalanceTintChanged, onIsoPriority, onShutterPriority, onFocusSliding)
    }
    val videoProcessing = remember(inputs.onVideoChromaDenoiseChanged, inputs.onVideoChromaDenoiseStrengthChanged,
        inputs.onVideoHotPixelRemovalChanged) {
        VideoProcessingActions(inputs.onVideoChromaDenoiseChanged, inputs.onVideoChromaDenoiseStrengthChanged,
            inputs.onVideoHotPixelRemovalChanged)
    }
    val loupeManual = loupeSelected && preferences.loupeManualFocus && cameraControls.manualFocusSupported &&
        (activeCameraParameter == CameraParameter.FOCUS || focusSlideLoupe) && loupeControlsFree
    val loupeOnTap = loupeSelected && preferences.loupeOnTap && cameraControls.autoFocus && loupeControlsFree
    // While focusing manually with the loupe, a tap chooses the point to magnify instead of metering.
    var loupeTargetRequest by remember { mutableStateOf<LoupeTargetRequest?>(null) }
    // The look when the editor opened or was last saved as a profile. Leaving with a different look asks first.
    var editorBaseline by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(advancedSpektraVisible) {
        editorBaseline = if (!advancedSpektraVisible) null
            else editorBaseline ?: spektraRepository.state.value.params.toJsonObject().toString()
    }
    val editorBaselineParams = remember(editorBaseline) {
        editorBaseline?.let { runCatching { SpektraFilmParams.fromJson(org.json.JSONObject(it)) }.getOrNull() }
    }
    var confirmLeaveEditor by rememberSaveable { mutableStateOf(false) }
    // A swipe down closes the whole look drawer once leaving is confirmed; Back returns to the look cards.
    var leaveClosesDrawer by rememberSaveable { mutableStateOf(false) }
    fun leaveEditor(closeDrawer: Boolean = false) {
        advancedSpektraVisible = false
        if (closeDrawer) setSpektraVisible(false)
        if (cameraGuide == CameraGuideStep.SAVE_PROFILE) onGuideStepChanged(CameraGuideStep.SETTINGS.ordinal)
    }
    fun requestLeaveEditor(closeDrawer: Boolean = false) {
        if (editorBaselineParams != null && editorBaselineParams != spektra.params) {
            leaveClosesDrawer = closeDrawer
            confirmLeaveEditor = true
        } else leaveEditor(closeDrawer)
    }
    if (confirmLeaveEditor) LeaveEditorDialog(rotation = controlRotationDegrees,
        onDismiss = { confirmLeaveEditor = false },
        onLeave = { confirmLeaveEditor = false; leaveEditor(leaveClosesDrawer) })
    if (resetLookConfirmationVisible) {
        ResetLookDialog(
            rotation = controlRotationDegrees,
            onDismiss = { resetLookConfirmationVisible = false },
            onConfirm = {
                spektraRepository.reset()
                resetLookConfirmationVisible = false
            },
        )
    }
    val lifecycleState by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val hardwareShutterReady by rememberUpdatedState(when {
        panoramaState.recording -> true
        panoramaState.finishing || panoramaState.enabled && !cameraControls.manualExposureSupported || panoramaState.grid?.available == false -> false
        videoState.phase == com.unspektrawesome.video.VideoPhase.RECORDING -> true
        else -> !videoState.busy && (!videoState.enabled || videoState.outputSupported) &&
            !captureBusy && !startupLoading && !lensSwitching && cameraControls.pendingExposureTimeNs == null
    })
    val hardwareShutterActive = hasCameraPermission && !settingsVisible && !actionsVisible && !resetLookConfirmationVisible && !compositionToolsOpen && !videoFramingVisible &&
        lifecycleState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) &&
        (lensSessionRecovery == null || recoveryDismissed)
    val timedShutter = rememberTimedShutter(hardwareShutterActive, hardwareShutterReady,
        if (videoState.enabled || panoramaState.enabled) 0 else preferences.shutterTimerSeconds) {
        if (videoState.enabled && !videoState.busy || panoramaState.enabled) {
            spektraVisible = false
            advancedSpektraVisible = false
            activeCameraParameter = null
        }
        onShutter()
    }
    val captureMode = when {
        panoramaState.enabled -> if (panoramaState.grid != null) CaptureMode.GRID else CaptureMode.PANORAMA
        videoState.enabled -> CaptureMode.VIDEO
        burstState.enabled -> CaptureMode.BURST
        else -> CaptureMode.PHOTO
    }
    val modeSwipeEnabled = hardwareShutterActive && !videoState.busy && !burstState.busy && !panoramaState.busy &&
        !captureInProgress &&
        cameraControls.pendingExposureTimeNs == null && timedShutter.remaining == 0
    // While a lens is switching or starting, the value row keeps the last values of the previous lens. The new camera
    // briefly reports placeholder values, and a missing value would make the whole row jump.
    val lastSettledControls = remember { arrayOf(cameraControls) }
    // A newly chosen lens counts as settling from the tap, before the camera reports the switch.
    var chosenLensId by remember { mutableStateOf(selectedLensId) }
    LaunchedEffect(selectedLensId) {
        delay(700)
        chosenLensId = selectedLensId
    }
    val cameraSettling = lensSwitching || startupLoading || selectedLensId != chosenLensId
    if (!cameraSettling) lastSettledControls[0] = cameraControls
    val settledControls = if (cameraSettling) lastSettledControls[0] else cameraControls
    val modeHintAllowed = modeSwipeHintPending && modeSwipeEnabled && preferences.modeSwipeEnabled &&
        cameraGuide == null && videoGuide == null && !processingGuideActive &&
        !spektraVisible && !advancedSpektraVisible && activeCameraParameter == null
    var modeHintStarted by remember(modeHintAllowed) { mutableStateOf(false) }
    LaunchedEffect(modeHintAllowed, startupLoading, lensSwitching, captureBusy) {
        if (modeHintAllowed && !startupLoading && !lensSwitching && !captureBusy) modeHintStarted = true
    }
    val modeHintVisible = modeHintAllowed && modeHintStarted
    LaunchedEffect(modeHintVisible) { if (modeHintVisible) onGuideShown("mode_swipe") }
    val changeCaptureMode: (CaptureMode) -> Unit = { mode ->
        if (modeSwipeEnabled && mode != captureMode) {
            val switch = {
                cameraHaptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick)
                setSpektraVisible(false)
                activeCameraParameter = null
                when (mode) {
                    CaptureMode.PHOTO -> when { panoramaState.enabled -> onPanoramaModeChanged(false, false); videoState.enabled -> onVideoModeChanged(false); else -> onBurstModeChanged(false) }
                    CaptureMode.BURST -> onBurstModeChanged(true)
                    CaptureMode.VIDEO -> onVideoModeChanged(true)
                    CaptureMode.PANORAMA -> onPanoramaModeChanged(true, false)
                    CaptureMode.GRID -> onPanoramaModeChanged(true, true)
                }
            }
            if (mode == CaptureMode.BURST) requestBurstStorage(switch) else switch()
        }
    }
    val currentShutter by rememberUpdatedState(timedShutter.onPress)
    DisposableEffect(hardwareShutterActive, onHardwareShutterChanged) {
        onHardwareShutterChanged(if (hardwareShutterActive) ({
            if (hardwareShutterReady) currentShutter()
        }) else null)
        onDispose { onHardwareShutterChanged(null) }
    }
    // Values just requested by a button, so quick repeated steps continue from them before the camera reports back.
    val requestedControlValues = remember { mutableMapOf<com.unspektrawesome.controls.ControlAction, Pair<Long, Float>>() }
    fun controlBase(action: com.unspektrawesome.controls.ControlAction, current: Float): Float =
        requestedControlValues[action]?.takeIf { android.os.SystemClock.uptimeMillis() - it.first < 700 }?.second ?: current
    fun requestedControl(action: com.unspektrawesome.controls.ControlAction, value: Float) {
        requestedControlValues[action] = android.os.SystemClock.uptimeMillis() to value
    }
    // A photo or recording requested from another capture mode starts once that mode is ready.
    var pendingControlCapture by remember { mutableStateOf<com.unspektrawesome.controls.ControlAction?>(null) }
    // The mode to return to after a recording started with a record button, and whether that recording began.
    var modeAfterControlRecording by remember { mutableStateOf<CaptureMode?>(null) }
    var controlRecordingStarted by remember { mutableStateOf(false) }
    LaunchedEffect(pendingControlCapture) {
        if (pendingControlCapture != null) {
            delay(8_000)
            pendingControlCapture = null
            if (!controlRecordingStarted) modeAfterControlRecording = null
        }
    }
    val currentStartRecording by rememberUpdatedState(onStartRecording)
    LaunchedEffect(pendingControlCapture, captureMode, hardwareShutterReady, hardwareShutterActive, videoState.busy) {
        val target = pendingControlCapture ?: return@LaunchedEffect
        if (target == com.unspektrawesome.controls.ControlAction.RECORD_VIDEO) {
            if (videoState.busy) {
                pendingControlCapture = null
                return@LaunchedEffect
            }
            if (captureMode != CaptureMode.VIDEO || !hardwareShutterActive || !hardwareShutterReady) return@LaunchedEffect
            spektraVisible = false
            advancedSpektraVisible = false
            activeCameraParameter = null
            // Video mode can look ready while the camera is still switching over, which turns a start
            // request away. Keep asking until the recording starts; a running recording is never stopped.
            while (true) {
                if (!currentStartRecording()) {
                    pendingControlCapture = null
                    return@LaunchedEffect
                }
                delay(400)
            }
        }
        if (captureMode == CaptureMode.PHOTO && hardwareShutterActive && hardwareShutterReady && !videoState.busy) {
            pendingControlCapture = null
            currentShutter()
        }
    }
    LaunchedEffect(recordingInProgress) {
        if (recordingInProgress && modeAfterControlRecording != null) controlRecordingStarted = true
    }
    LaunchedEffect(controlRecordingStarted, videoState.busy, modeSwipeEnabled) {
        val mode = modeAfterControlRecording ?: return@LaunchedEffect
        if (controlRecordingStarted && !videoState.busy && modeSwipeEnabled) {
            modeAfterControlRecording = null
            controlRecordingStarted = false
            changeCaptureMode(mode)
        }
    }
    // True while a half press is held, which keeps the focus loupe open.
    var halfPressHeld by remember { mutableStateOf(false) }
    LaunchedEffect(hardwareShutterActive) { if (!hardwareShutterActive) halfPressHeld = false }
    var spektraAeControlFeedback by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(spektraAeControlFeedback) {
        if (spektraAeControlFeedback == 0) return@LaunchedEffect
        showSpektraAeFeedback = true
        delay(accessibilityManager?.calculateRecommendedTimeoutMillis(2_000L, containsText = true) ?: 2_000L)
        showSpektraAeFeedback = false
    }
    val controlHandler: (com.unspektrawesome.controls.ControlAction, Int) -> Unit = handler@{ action, step ->
        when (action) {
            com.unspektrawesome.controls.ControlAction.SHUTTER -> {
                halfPressHeld = false
                if (hardwareShutterReady) currentShutter()
            }
            com.unspektrawesome.controls.ControlAction.TAKE_PHOTO -> {
                halfPressHeld = false
                when {
                    videoState.busy || panoramaState.busy || burstState.busy -> Unit
                    captureMode == CaptureMode.PHOTO || captureMode == CaptureMode.BURST -> if (hardwareShutterReady) currentShutter()
                    else -> {
                        changeCaptureMode(CaptureMode.PHOTO)
                        pendingControlCapture = action
                    }
                }
            }
            com.unspektrawesome.controls.ControlAction.RECORD_VIDEO -> when {
                captureMode == CaptureMode.VIDEO -> if (hardwareShutterReady) currentShutter()
                panoramaState.busy || burstState.busy || captureInProgress -> Unit
                else -> {
                    modeAfterControlRecording = captureMode
                    controlRecordingStarted = false
                    changeCaptureMode(CaptureMode.VIDEO)
                    pendingControlCapture = action
                }
            }
            com.unspektrawesome.controls.ControlAction.HALF_PRESS -> {
                halfPressHeld = step != 0
                if (step != 0 && cameraControls.autoFocus) {
                    // Refocus on the chosen focus point, or the center when none is shown.
                    val point = tapMeteringStatus.takeIf {
                        it.generation != 0L && it.phase != com.unspektrawesome.preview.TapMeteringPhase.IDLE && !it.hidden
                    }
                    onFocusPointChanged(point?.normalizedX ?: .5f, point?.normalizedY ?: .5f)
                }
            }
            com.unspektrawesome.controls.ControlAction.LENS -> {
                if (lensChangeBusy) return@handler
                val front = enabledCameras.firstOrNull { it.route.routeId == selectedLensId }?.facing == LensFacing.FRONT
                val lenses = enabledCameras.filter { (it.facing == LensFacing.FRONT) == front }
                lensStepTarget(lenses, preferences, selectedLensId, step)?.let { (id, _) -> pendingLensSelection = id }
            }
            com.unspektrawesome.controls.ControlAction.CAPTURE_MODE ->
                if (modeSwipeEnabled) changeCaptureMode(captureMode.step(step.coerceIn(-1, 1)))
            com.unspektrawesome.controls.ControlAction.EV -> {
                val minimum = cameraControls.exposureCompensationMin
                val maximum = cameraControls.exposureCompensationMax
                if (!cameraControls.autoExposure || minimum >= maximum) return@handler
                val value = (controlBase(action, cameraControls.exposureCompensation.toFloat()).roundToInt() + step)
                    .coerceIn(minimum, maximum)
                if (onExposureCompensationChanged(value)) requestedControl(action, value.toFloat())
            }
            com.unspektrawesome.controls.ControlAction.ISO -> {
                if (!cameraControls.manualExposureSupported) return@handler
                val values = cameraControls.isoStops()
                val current = closestIndex(values, controlBase(action, cameraControls.extendedIso.toFloat()).roundToInt())
                val value = values[(current + step).coerceIn(0, values.lastIndex)]
                if (onIsoChanged(value)) requestedControl(action, value.toFloat())
            }
            com.unspektrawesome.controls.ControlAction.SHUTTER_SPEED -> {
                if (!cameraControls.manualExposureSupported) return@handler
                val values = shutterStops(cameraControls.exposureTimeMinNs, cameraControls.exposureTimeMaxNs)
                val base = controlBase(action, cameraControls.selectedExposureTimeNs.toFloat()).toLong()
                val current = closestIndex(values.map(ShutterStop::nanoseconds), base)
                // Positive steps make the shutter faster, like a camera's command dial.
                val value = values[(current - step).coerceIn(0, values.lastIndex)]
                if (onExposureTimeChanged(value.nanoseconds)) requestedControl(action, value.nanoseconds.toFloat())
            }
            com.unspektrawesome.controls.ControlAction.AE_BALANCE -> {
                if (!cameraControls.customAe || cameraControls.exposureMode != AeMode.AUTO) return@handler
                val value = com.unspektrawesome.camera.exposure.AeBalance.normalize(
                    ((controlBase(action, preferences.aeBalance()) * 10).roundToInt() + step) / 10f)
                onPreferencesChanged(preferences.withAeBalance(value))
                requestedControl(action, value)
            }
            com.unspektrawesome.controls.ControlAction.SHADOWS -> spektraRepository.updateParams {
                it.copy(inputShadows = (((it.inputShadows * 20).roundToInt() + step) / 20f).coerceIn(0f, 1f))
            }
            com.unspektrawesome.controls.ControlAction.HIGHLIGHTS -> spektraRepository.updateParams {
                it.copy(inputHighlights = (((it.inputHighlights * 20).roundToInt() + step) / 20f).coerceIn(-1f, 1f))
            }
            com.unspektrawesome.controls.ControlAction.FOCUS -> {
                if (!cameraControls.manualFocusSupported) return@handler
                val nearest = cameraControls.minimumFocusDistance
                val position = (controlBase(action, FocusScale.position(cameraControls.focusDistance, nearest)) + step * .01f)
                    .coerceIn(0f, 1f)
                if (onFocusDistanceChanged(FocusScale.distance(position, nearest))) requestedControl(action, position)
            }
            com.unspektrawesome.controls.ControlAction.WHITE_BALANCE -> {
                if (!cameraControls.manualWhiteBalanceSupported) return@handler
                val base = controlBase(action, (cameraControls.whiteBalanceTemperatureKelvin ?: 5000).toFloat()).roundToInt()
                val value = ((base / 100 + step) * 100).coerceIn(WHITE_BALANCE_STOPS.first(), WHITE_BALANCE_STOPS.last())
                if (onWhiteBalanceTemperatureChanged(value)) requestedControl(action, value.toFloat())
            }
            com.unspektrawesome.controls.ControlAction.AUTO_EXPOSURE -> {
                requestedControlValues.clear()
                onAutoExposure()
            }
            com.unspektrawesome.controls.ControlAction.AUTO_FOCUS -> {
                requestedControlValues.remove(com.unspektrawesome.controls.ControlAction.FOCUS)
                onAutoFocus()
            }
            com.unspektrawesome.controls.ControlAction.SPEKTRA_AE -> {
                // Panorama keeps one exposure across all of its frames.
                if (panoramaState.enabled) return@handler
                spektraRepository.updateParams { com.unspektrawesome.camera.VolumeExposure.cycle(it, step.coerceIn(-1, 1)) }
                spektraAeControlFeedback++
            }
            com.unspektrawesome.controls.ControlAction.GALLERY -> onOpenGallery()
        }
    }
    val currentControlHandler by rememberUpdatedState(controlHandler)
    DisposableEffect(hardwareShutterActive, onHardwareControlsChanged) {
        onHardwareControlsChanged(if (hardwareShutterActive) ({ action, step -> currentControlHandler(action, step) }) else null)
        onDispose { onHardwareControlsChanged(null) }
    }
    val restartFocus by rememberUpdatedState(onRestartPassiveFocus)
    val focusRefreshActive = hardwareShutterActive && hardwareShutterReady && cameraControls.autoFocus && timedShutter.remaining == 0
    LaunchedEffect(focusRefreshActive, preferences.passiveFocusIntervalSeconds) {
        val seconds = preferences.passiveFocusIntervalSeconds
        if (focusRefreshActive && seconds > 0) while (true) {
            delay(seconds * 1000L)
            restartFocus()
        }
    }
    LaunchedEffect(guideStep, processingGuideStep, videoState.enabled, modeSwipeHintPending) {
        if (processingGuideActive) {
            spektraVisible = false
            advancedSpektraVisible = false
            activeCameraParameter = null
            actionsVisible = false
            settingsVisible = processingGuideStep in 1..2
        }
    }
    LaunchedEffect(guideStep, videoState.enabled, modeSwipeHintPending) {
        when (cameraGuide) {
            CameraGuideStep.CHOOSE_LOOK, CameraGuideStep.REORDER_CARDS, CameraGuideStep.CLOSE_CONTROLS -> {
                spektraVisible = true
                advancedSpektraVisible = false
                actionsVisible = false
            }
            CameraGuideStep.EXPOSURE, CameraGuideStep.AUTO_EXPOSURE, CameraGuideStep.AE_BALANCE,
            CameraGuideStep.SHADOWS, CameraGuideStep.HIGHLIGHTS, CameraGuideStep.MANUAL_CONTROLS,
            CameraGuideStep.FOCUS_METERING, CameraGuideStep.TOP_TOOLS, CameraGuideStep.SETTINGS -> {
                spektraVisible = false
                advancedSpektraVisible = false
                activeCameraParameter = null
                actionsVisible = false
            }
            CameraGuideStep.CREATE_PROFILE -> {
                processingSelectionRequest = 0
                spektraVisible = true
                advancedSpektraVisible = false
                actionsVisible = false
                customSelectionRequest++
            }
            CameraGuideStep.SAVE_PROFILE -> {
                spektraRepository.clearProfileSelection()
                openProfileEditor()
            }
            else -> Unit
        }
    }
    LaunchedEffect(videoGuide) {
        if (videoGuide != VideoGuideStep.PROCESSING)
            processingSelectionRequest = 0
        if (videoGuide != null && !videoState.busy) {
            advancedSpektraVisible = false
            activeCameraParameter = null
            videoFramingVisible = false
            actionsVisible = videoGuide in setOf(VideoGuideStep.CAPTURE, VideoGuideStep.STABILIZATION)
            spektraVisible = videoGuide == VideoGuideStep.PROCESSING
            if (spektraVisible) processingSelectionRequest++
        }
    }
    LaunchedEffect(panoramaState.busy) {
        if (panoramaState.busy) {
            spektraVisible = false
            advancedSpektraVisible = false
            activeCameraParameter = null
            actionsVisible = false
            videoFramingVisible = false
        }
    }
    val landscape = abs(controlRotationDegrees) == 90f
    BackHandler(spektraVisible || activeCameraParameter != null || actionsVisible || settingsVisible || advancedSpektraVisible || videoFramingVisible) {
        when {
            settingsVisible -> closeSettings()
            actionsVisible -> actionsVisible = false
            videoFramingVisible -> videoFramingVisible = false
            advancedSpektraVisible -> requestLeaveEditor()
            activeCameraParameter != null -> activeCameraParameter = null
            else -> setSpektraVisible(false)
        }
    }
    val filmSwipeThreshold = with(LocalDensity.current) { 24.dp.toPx() }
    val changeFilmPanel by rememberUpdatedState<(Boolean) -> Unit> { towardFilmPanel ->
        if (towardFilmPanel) {
            if (actionsVisible) actionsVisible = false else {
                activeCameraParameter = null
                setSpektraVisible(true)
            }
        } else {
            when {
                videoFramingVisible -> videoFramingVisible = false
                advancedSpektraVisible -> requestLeaveEditor(closeDrawer = true)
                spektraVisible -> setSpektraVisible(false)
                activeCameraParameter != null -> activeCameraParameter = null
                else -> actionsVisible = true
            }
        }
    }
    val filmSwipeEnabled = !settingsVisible && !compositionToolsOpen && !resetLookConfirmationVisible && !panoramaState.busy
    // With the rounded viewfinder on a phone, the top bar and the margins around the picture take the paper
    // of the controls below, so the picture sits in one seamless surface.
    val screenPaper by animateColorAsState(
        if (preferences.roundedViewfinder && !com.unspektrawesome.settings.AppDisplaySize.isLargeScreen(
                androidx.compose.ui.platform.LocalConfiguration.current)) CameraColors.Sheet else CameraColors.Background,
        tween(220))
    BoxWithConstraints(Modifier.fillMaxSize().background(screenPaper)
        .traceLensInput("screen") { "pending=$pendingLensSelection busy=$lensChangeBusy" }
        .pointerInput(controlRotationDegrees, filmSwipeEnabled, filmSwipeThreshold) {
            if (!filmSwipeEnabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                var handled = false
                var blocked = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (event.changes.count { it.pressed } > 1) blocked = true
                    if (change.pressed && change.isConsumed && !handled) blocked = true
                    if (change.pressed && !blocked && !handled) {
                        val delta = change.position - down.position
                        filmPanelSwipe(delta.x, delta.y, filmSwipeThreshold)?.let { visible ->
                            handled = true
                            change.consume()
                            changeFilmPanel(visible)
                        }
                    } else if (handled) change.consume()
                } while (event.changes.any { it.pressed })
            }
        }) {
        val screenWidth = maxWidth
        val screenHeight = maxHeight
        val viewfinderBounds = remember { ViewfinderBounds() }
        CompositionLocalProvider(LocalCameraRotation provides controlRotationDegrees,
            LocalCameraWindowRotation provides controlRotationDegrees,
            LocalViewfinderBounds provides viewfinderBounds,
            LocalHapticFeedback provides cameraHaptics,
            LocalCameraControlBackground provides CameraColors.PictureShade.copy(alpha = preferences.controlOpacity.coerceIn(0f, 1f))) {
            CameraPageTransition(settingsVisible, Modifier.fillMaxSize(), order = { if (it) 1 else 0 }) { showSettings ->
            if (showSettings) {
                BackHandler { closeSettings() }
                OrientedLookPanel(abs(controlRotationDegrees) == 90f, controlRotationDegrees, Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalCameraRotation provides 0f) {
                CameraSettingsScreen(cameras, preferences, rawImportCapabilities, onPreferencesChanged,
                    burstState = burstState, openOnLensProfiles = settingsOnLensProfiles,
                    onAutoLensDiscovery = onAutoLensDiscovery, onCheckLensFrameRates = onCheckLensFrameRates,
                    locationStatus = locationStatus, onLocationEnabledChanged = onLocationEnabledChanged,
                    onDismiss = ::closeSettings, onCheckForUpdates = onCheckForUpdates,
                    processingGuideStep = if (processingGuideActive) processingGuideStep else CAMERA_PROCESSING_GUIDE_STEPS,
                    onProcessingGuideStepChanged = onProcessingGuideStepChanged,
                    onShowProcessingGuide = {
                        onVideoModeChanged(false)
                        onGuideStepChanged(CAMERA_GUIDE_STEPS)
                        onProcessingGuideStepChanged(0)
                        settingsVisible = false
                    }, onShowGuide = {
                        onVideoModeChanged(false)
                        advancedSpektraVisible = false
                        activeCameraParameter = null
                        actionsVisible = false
                        spektraVisible = false
                        onGuideStepChanged(0)
                        onProcessingGuideStepChanged(0)
                        settingsVisible = false
                    }, onShowVideoGuide = {
                        advancedSpektraVisible = false
                        activeCameraParameter = null
                        actionsVisible = false
                        spektraVisible = false
                        videoFramingVisible = false
                        onVideoGuideStepChanged(0)
                        onVideoModeChanged(true)
                        settingsVisible = false
                    })
                }
                }
            } else {
            var guideOrigin by remember { mutableStateOf(Offset.Zero) }
            val systemInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
                .union(WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom))
            val cameraInsets = if (advancedSpektraVisible) systemInsets else
                WindowInsets.safeDrawing.union(WindowInsets.mandatorySystemGestures.only(WindowInsetsSides.Bottom))
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(cameraInsets)
                .onGloballyPositioned { guideOrigin = it.positionInRoot() }.testTag("Camera content area")) {
                val chromeWidth = maxWidth
                val chromeHeight = maxHeight
                // Tablets and unfolded foldables split the controls between both hands: lenses on the left and
                // the shutter on the right. Near-square screens keep the viewfinder above the controls. Wide
                // screens put it between two full-height control columns.
                val splitLayout = com.unspektrawesome.settings.AppDisplaySize.isLargeScreen(
                    androidx.compose.ui.platform.LocalConfiguration.current)
                val wideSplit = splitLayout && maxWidth > maxHeight * 1.3f
                val splitSideWidth = if (splitLayout) (maxWidth * (if (wideSplit) .14f else .24f)).coerceIn(160.dp, if (wideSplit) 220.dp else 260.dp) else 0.dp
                var splitLensActionsHeight by remember { mutableStateOf(64.dp) }
                val animatedAspectRatio by animateFloatAsState(viewfinderAspectRatio,
                    tween(300, easing = FastOutSlowInEasing), label = "Photo crop framing")
                val cropFramingSettled = animatedAspectRatio == viewfinderAspectRatio
                LaunchedEffect(cropFramingSettled, cropTransitionRevision) {
                    if (cropFramingSettled) onCropTransitionFinished(cropTransitionRevision)
                }
                val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
                val quickMenuControlsAlpha by animateFloatAsState(if (actionsVisible) 0f else 1f,
                    tween(180), label = "Quick menu control visibility")
                // Phones open the profile editor as a sheet of its own over the picture, with the camera controls
                // put away. Large screens keep it in the controls panel.
                val phoneEditor = !splitLayout && advancedSpektraVisible
                val dockEditor = splitLayout && advancedSpektraVisible
                val editorProgress by animateFloatAsState(if (phoneEditor) 1f else 0f,
                    tween(280, easing = FastOutSlowInEasing), label = "Profile editor sheet")
                val chromeAlpha = 1f - editorProgress
                val filmExpansion by animateFloatAsState(
                    if (spektraVisible || dockEditor) 1f else 0f,
                    tween(220, easing = LinearOutSlowInEasing), label = "Film panel expansion")
                var lastOpenPageWasEditor by remember { mutableStateOf(dockEditor) }
                SideEffect {
                    if (spektraVisible || dockEditor) {
                        lastOpenPageWasEditor = dockEditor
                    }
                }
                val showEditorPage = if (spektraVisible || dockEditor) dockEditor else lastOpenPageWasEditor
                val sliderExpansion by animateFloatAsState(
                    if (activeCameraParameter != null) 1f else 0f,
                    tween(260, easing = FastOutSlowInEasing), label = "Manual slider expansion")
                var lastManualParameter by remember { mutableStateOf(CameraParameter.ISO) }
                LaunchedEffect(activeCameraParameter) { activeCameraParameter?.let { lastManualParameter = it } }
                val manualCardHeight = manualValueRowHeight()
                val manualRows = manualValueRows(LocalDensity.current.fontScale)
                // Room above the values and a gap under them before the capture modes.
                val manualBaseHeight = 6.dp + manualCardHeight * manualRows + 6.dp * (manualRows - 1) + 6.dp
                var manualRulerHeight by remember { mutableStateOf(74.dp) }
                val manualSliderHeight = manualRulerHeight + 16.dp
                val manualHeight = manualBaseHeight + manualSliderHeight * sliderExpansion
                val density = LocalDensity.current
                var videoOutputHeight by remember(density) { mutableStateOf(24.dp) }
                var lensControlsTop by remember(density) { mutableStateOf<Dp?>(null) }
                var measuredActionsHeight by remember { mutableStateOf(80.dp) }
                var modeRailHeight by remember { mutableStateOf(44.dp) }
                // The mode row's own height, kept while a manual slider folds it away.
                var restingModeRailHeight by remember { mutableStateOf(44.dp) }
                var measuredSelectorHeight by remember(maxWidth, fontScale, controlRotationDegrees) { mutableStateOf(160.dp) }
                var measuredEditorHeight by remember(maxWidth, fontScale, controlRotationDegrees) { mutableStateOf(spektraEditorPreferredHeight(fontScale)) }
                val actionsHeight = if (splitLayout) 0.dp else measuredActionsHeight
                var feedbackHeight by remember(density) { mutableStateOf(maxOf(48.dp, with(density) { 32.sp.toDp() } + 16.dp)) }
                val showLongShutterNotice = (!cameraControls.autoExposure && cameraControls.selectedExposureTimeNs > 1_000_000_000L ||
                    captureExposureTimeNs > 1_000_000_000L) && hasCameraPermission && !startupLoading && !lensSwitching &&
                    !actionsVisible && !compositionToolsOpen
                val showFocusPeaking = focusPeakingActive && hasCameraPermission && !startupLoading &&
                    !lensSwitching && !actionsVisible && !compositionToolsOpen
                // Phones keep the shutter row a little above the bottom edge, within easy reach of the thumb.
                val captureLift = if (splitLayout) 8.dp else 6.dp
                // Height of the side control columns. Wide screens give them the height below the top toolbar.
                val splitColumnHeight = when {
                    !splitLayout -> 0.dp
                    wideSplit -> (maxHeight - captureLift - SPLIT_TOOLBAR_HEIGHT).coerceAtLeast(0.dp)
                    else -> (maxHeight * .3f).coerceIn(minOf(240.dp, maxHeight * .5f), maxHeight * .5f)
                }
                // On phones the mode switch folds away as the look drawer opens. Its height is taken from the
                // drawer's progress, so both move together from the first frame.
                // A manual slider folds it away the same way, from the slider's own progress, so the growing slider
                // and the shrinking row add up to a smooth change instead of bobbing the controls up and down.
                val railFold = if (splitLayout) 0f
                    else maxOf(if (activeCameraParameter == null) filmExpansion else 0f, sliderExpansion)
                val railFolding = railFold > 0f
                val modeRowHeight = if (!splitLayout && !recordingInProgress) restingModeRailHeight * (1f - railFold)
                    else modeRailHeight
                val panelCapacity = if (splitLayout) (maxHeight * .55f - modeRowHeight - 8.dp).coerceAtLeast(0.dp)
                    else CameraLayout.panelCapacity(maxWidth.value, maxHeight.value,
                    animatedAspectRatio, (actionsHeight + modeRowHeight).value, captureLift.value).dp
                val panoramaAnimation = rememberPanoramaCaptureAnimation(panoramaState)
                val panoramaCapture = panoramaAnimation.visible
                val panoramaDock = panoramaCapture && panoramaAnimation.state.grid == null
                val panoramaSidePreview = panoramaDock && landscape
                val panoramaPreviewSize = if (landscape) minOf(144.dp, maxWidth * .32f) else minOf(168.dp, maxHeight * .22f, panelCapacity)
                val panoramaDockHeight = if (panoramaDock && !landscape) panoramaPreviewSize * panoramaAnimation.progress else 0.dp
                val manualPanelHeight = minOf(manualHeight, panelCapacity)
                val visibleManualHeight = manualPanelHeight * (1f - filmExpansion) * (1f - panoramaAnimation.progress)
                val dockWidth = if (splitLayout) maxWidth - splitSideWidth * 2 else maxWidth
                val editorHeight = minOf(if (landscape) spektraEditorPreferredHeight(fontScale) else measuredEditorHeight, panelCapacity)
                val selectorHeight = minOf(measuredSelectorHeight, panelCapacity)
                // Page changes inside the open drawer resize smoothly. While the drawer opens or closes it takes
                // its measured height at once, so a late measurement cannot make it grow and then settle back.
                val animatedFilmHeight by animateDpAsState(
                    if (showEditorPage) editorHeight else selectorHeight,
                    if (filmExpansion >= 1f) tween(280, easing = FastOutSlowInEasing) else snap(),
                    label = "Profile editor height")
                val filmHeight = minOf(animatedFilmHeight, panelCapacity)
                val dockContentHeight = actionsHeight + modeRowHeight + visibleManualHeight + filmHeight * filmExpansion + panoramaDockHeight
                val stackedSplit = splitLayout && !wideSplit
                val splitRailRow = 0.dp
                val dockHeight = when {
                    !splitLayout -> dockContentHeight
                    wideSplit -> dockContentHeight + 8.dp
                    else -> maxOf(splitColumnHeight + splitRailRow, dockContentHeight + 8.dp)
                }
                val freeHeight = maxHeight - dockHeight - captureLift
                // Measured with the mode row's resting height, so opening a manual slider, which folds the row away,
                // does not move the picture.
                val restingPanelCapacity = if (splitLayout) panelCapacity else CameraLayout.panelCapacity(maxWidth.value,
                    maxHeight.value, animatedAspectRatio, (actionsHeight + restingModeRailHeight).value, captureLift.value).dp
                val collapsedPreviewHeight = maxHeight - actionsHeight - restingModeRailHeight -
                    minOf(manualBaseHeight, restingPanelCapacity) - captureLift
                val previewBehindControls by animateFloatAsState(if (!splitLayout && preferences.extendTallCropPreview && !panoramaState.busy) 1f else 0f,
                    tween(PANORAMA_TRANSITION_MILLIS, easing = FastOutSlowInEasing), label = "Preview behind controls")
                val extendPreview = !splitLayout && !panoramaState.busy && preferences.extendTallCropPreview &&
                    maxWidth / viewfinderAspectRatio > collapsedPreviewHeight + .5.dp
                val previewExtension by animateFloatAsState(if (extendPreview) 1f else 0f,
                    tween(PANORAMA_TRANSITION_MILLIS, easing = FastOutSlowInEasing), label = "Crop behind controls")
                val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
                val splitPreviewInset = if (wideSplit) splitSideWidth else 0.dp
                val previewLeft = with(density) { -cameraInsets.getLeft(this, direction).toDp() } * previewExtension + splitPreviewInset
                // On large screens the viewfinder sits below the top toolbar instead of under it.
                val splitPreviewTop = if (splitLayout) SPLIT_TOOLBAR_HEIGHT else 0.dp
                // A tall frame grows down to the bottom edge of the screen, but stays below the band at the top kept
                // free for the front camera.
                // On phones the window starts just under the top bar, unless a tall crop fills the screen.
                val phoneFrameTop = if (splitLayout) 0.dp else (56.dp - (with(density) {
                    systemInsets.getTop(this).toDp() } * .4f).coerceAtMost(18.dp) + 4.dp) * (1f - previewExtension)
                val previewTop = splitPreviewTop + phoneFrameTop
                val topBand = with(density) { cameraInsets.getTop(this).toDp() }
                val previewWidth = maxWidth - splitPreviewInset * 2 + (screenWidth - maxWidth) * previewExtension
                val previewHeight = freeHeight - previewTop + (collapsedPreviewHeight - freeHeight) * previewBehindControls +
                    (screenHeight - topBand - collapsedPreviewHeight) * previewExtension
                val panoramaSideSpace = if (panoramaSidePreview) (panoramaPreviewSize + 8.dp) * panoramaAnimation.progress else 0.dp
                // The rounded viewfinder setting leaves a small margin at the picture's sides and rounds its corners,
                // except while a tall frame fills the screen behind the controls.
                val roundedFrame by animateFloatAsState(if (preferences.roundedViewfinder) 1f else 0f,
                    tween(220, easing = FastOutSlowInEasing), label = "Rounded viewfinder")
                val roundedAmount = roundedFrame * (1f - previewExtension)
                val roundedMargin = ROUNDED_VIEWFINDER_MARGIN * roundedAmount
                // On phones with the rounded viewfinder the look drawer is the same paper as the margins around the
                // picture: square at the top, with the picture's corners rounded where the drawer meets it.
                val phoneRounded = if (splitLayout) 0f else roundedAmount
                val lookSheetCorner = LOOK_SHEET_CORNER * (1f - phoneRounded)
                val lookSheetShape = remember(lookSheetCorner) { RoundedCornerShape(topStart = lookSheetCorner, topEnd = lookSheetCorner) }
                var lookSheetTop by remember { mutableStateOf(Float.NaN) }
                if (filmExpansion == 0f && !lookSheetTop.isNaN()) SideEffect { lookSheetTop = Float.NaN }
                // The uncropped picture with the controls at rest. It hangs from the top bar on phones, and gives crops
                // their center and the lens buttons their place, whatever frame is chosen.
                val restingPicture = CameraLayout.fittedViewfinder(CameraArea(
                    (previewLeft + roundedMargin).value, previewTop.value,
                    (previewWidth - roundedMargin * 2).coerceAtLeast(1.dp).value,
                    (collapsedPreviewHeight - previewTop).coerceAtLeast(1.dp).value), viewfinderSurfaceAspectRatio)
                    .copy(top = previewTop.value)
                val layoutViewport = CameraLayout.fittedViewfinder(CameraArea(
                    (previewLeft + roundedMargin + if (panoramaSidePreview && controlRotationDegrees == 90f) panoramaSideSpace else 0.dp).value,
                    previewTop.value,
                    (previewWidth - panoramaSideSpace - roundedMargin * 2).coerceAtLeast(1.dp).value, previewHeight.value), animatedAspectRatio)
                    // A near-square screen keeps the picture at the top and gives the space below it to the controls.
                    // A tall frame that runs behind the controls also starts right under the camera band.
                    // On phones a crop stays centered on the uncropped picture, and moves up when the open drawer
                    // would cover it.
                    .let {
                        if (stackedSplit) it.copy(top = previewTop.value)
                        else if (!splitLayout) {
                            val centered = CameraLayout.centeredCropTop(restingPicture, it.height, freeHeight.value)
                            it.copy(top = centered + (previewTop.value - centered) * previewExtension)
                        } else it.copy(top = it.top + (previewTop.value - it.top) * previewExtension)
                    }
                // With the phone editor open the picture fills the screen from the top edge down to just behind the
                // sheet's rounded corners, cropped to fill.
                val fullWidth = screenWidth
                val topInsetDp = with(density) { cameraInsets.getTop(this).toDp() }
                val bottomInsetDp = with(density) { cameraInsets.getBottom(this).toDp() }
                val leftInsetDp = with(density) { cameraInsets.getLeft(this, direction).toDp() }
                val editorSheetHeight = (screenHeight * EDITOR_SHEET_FRACTION).coerceAtMost(screenHeight - 120.dp)
                val editorSheetTop = maxHeight + bottomInsetDp - editorSheetHeight
                val viewport = if (editorProgress == 0f) layoutViewport else {
                    val editorArea = CameraArea(-leftInsetDp.value, -topInsetDp.value, fullWidth.value,
                        (editorSheetTop + EDITOR_SHEET_OVERLAP + topInsetDp).value)
                    fun mix(from: Float, to: Float) = from + (to - from) * editorProgress
                    CameraArea(mix(layoutViewport.left, editorArea.left), mix(layoutViewport.top, editorArea.top),
                        mix(layoutViewport.width, editorArea.width), mix(layoutViewport.height, editorArea.height))
                }
                // Where the uncropped picture sits. A sideways tools menu is centered on it, whatever frame is chosen.
                val nativeViewport = run {
                    val extension = if (!splitLayout && !panoramaState.busy && preferences.extendTallCropPreview &&
                        maxWidth / viewfinderSurfaceAspectRatio > collapsedPreviewHeight + .5.dp) 1f else 0f
                    val margin = ROUNDED_VIEWFINDER_MARGIN * roundedFrame * (1f - extension)
                    val left = with(density) { -cameraInsets.getLeft(this, direction).toDp() } * extension + splitPreviewInset + margin
                    val width = maxWidth - splitPreviewInset * 2 + (screenWidth - maxWidth) * extension - margin * 2
                    val height = freeHeight - previewTop + (collapsedPreviewHeight - freeHeight) * previewBehindControls +
                        (screenHeight - topBand - collapsedPreviewHeight) * extension
                    CameraLayout.fittedViewfinder(CameraArea(left.value, previewTop.value, width.coerceAtLeast(1.dp).value,
                        height.coerceAtLeast(1.dp).value), viewfinderSurfaceAspectRatio)
                        .let { it.copy(top = it.top + (previewTop.value - it.top) * extension) }
                }
                SideEffect {
                    viewfinderBounds.rect = with(density) {
                        Rect(guideOrigin.x + viewport.left.dp.toPx(), guideOrigin.y + viewport.top.dp.toPx(),
                            guideOrigin.x + (viewport.left + viewport.width).dp.toPx(),
                            guideOrigin.y + (viewport.top + viewport.height).dp.toPx())
                    }
                }
                val splitPanelTop = if (stackedSplit) (viewport.top + viewport.height).dp + 8.dp else freeHeight
                val viewfinderBottom = splitPanelTop
                val sideColumnTop = if (stackedSplit) splitPanelTop + splitRailRow else maxHeight - captureLift - splitColumnHeight
                val sideColumnHeight = (maxHeight - captureLift - sideColumnTop).coerceAtLeast(0.dp)
                val drawnDockHeight = if (stackedSplit) (maxHeight - captureLift - splitPanelTop).coerceAtLeast(0.dp) else dockHeight
                val pictureBehindDock = layoutViewport.top + layoutViewport.height > freeHeight.value + .5f
                // Decided from where the picture and the drawer end up, not from their animations, so the grey
                // labels do not flash white while the drawer closes and the picture returns.
                // Opening a control card makes the control area taller a frame before the picture moves, so for a
                // moment the picture seems to reach behind the controls. Only an overlap that lasts counts.
                val settledBehindDock by androidx.compose.runtime.produceState(pictureBehindDock, pictureBehindDock) {
                    if (pictureBehindDock) kotlinx.coroutines.delay(250)
                    value = pictureBehindDock
                }
                val dockOverlap by animateFloatAsState(
                    if (settledBehindDock) 1f else 0f,
                    tween(220, easing = LinearOutSlowInEasing), label = "Preview dock transparency")
                // Decided from where the drawer ends up, so the labels do not flash white while it closes: a closing
                // drawer still covers the picture until it has shrunk, so the closed controls' height is used.
                val closedDockHeight = dockHeight - filmHeight * filmExpansion
                val pictureBehindClosedDock = layoutViewport.top + layoutViewport.height >
                    (maxHeight - closedDockHeight - captureLift).value + .5f
                val controlsOverPicture = !splitLayout && settledBehindDock && pictureBehindDock && pictureBehindClosedDock &&
                    !(spektraVisible || dockEditor)
                // On phones the picture behind the controls gets a shade, as strong as the control opacity setting.
                val phoneShade = if (splitLayout) 0f else dockOverlap * preferences.controlOpacity.coerceIn(0f, 1f)
                val systemBottom = systemInsets.getBottom(density)
                val keyboardHeight = if (advancedSpektraVisible) 0.dp else
                    with(density) { (WindowInsets.ime.getBottom(this) - systemBottom).coerceAtLeast(0).toDp() }
                ViewfinderSurface(viewfinderSurfaceAspectRatio, viewport, surfaceHeight = maxHeight + keyboardHeight,
                    cropAspectRatio = animatedAspectRatio) {
                    // The loupe is drawn into the viewfinder surface, so its position is measured against it.
                    Box(Modifier.fillMaxSize().onGloballyPositioned { viewfinderSurfaceBounds = it.visualBoundsInRoot() }) {
                        viewfinder()
                    }
                }
                val cornerRadius = ROUNDED_VIEWFINDER_RADIUS * roundedAmount * (1f - editorProgress)
                // The open drawer covers the bottom of the picture, so the rounded corners follow its top edge.
                val cornerHeight = if (!splitLayout && filmExpansion > 0f && !lookSheetTop.isNaN())
                    with(density) { lookSheetTop.toDp() }.value.minus(viewport.top).coerceIn(1f, viewport.height) else viewport.height
                if (cornerRadius > .5.dp) ViewfinderCorners(Modifier.offset(viewport.left.dp, viewport.top.dp)
                    .wrapContentSize(Alignment.TopStart, unbounded = true).size(viewport.width.dp, cornerHeight.dp), cornerRadius, screenPaper)
                // The picture's guides, touch targets and overlays step aside while the phone editor is open.
                if (editorProgress < 1f) CameraViewport(Modifier.offset(viewport.left.dp, viewport.top.dp).wrapContentSize(Alignment.TopStart, unbounded = true)
                    .size(viewport.width.dp, viewport.height.dp).graphicsLayer { alpha = chromeAlpha }.testTag("Camera viewport")
                    .cameraModeGestures(captureMode, controlRotationDegrees, modeSwipeEnabled, preferences.modeSwipeEnabled, changeCaptureMode)) {
                    CompositionGuides(preferences.compositionGrid, preferences.horizonEnabled && !actionsVisible,
                        deviceRotationDegrees, visible = !panoramaCapture && panoramaState.grid == null)
                    val horizontal = minOf(1f, animatedAspectRatio / viewfinderSurfaceAspectRatio)
                    val vertical = minOf(1f, viewfinderSurfaceAspectRatio / animatedAspectRatio)
                    ViewfinderMeteringOverlay(
                        status = tapMeteringStatus.copy(
                            normalizedX = .5f + (tapMeteringStatus.normalizedX - .5f) / horizontal,
                            normalizedY = .5f + (tapMeteringStatus.normalizedY - .5f) / vertical,
                        ),
                        exposureStatus = exposureMeteringStatus.copy(
                            normalizedX = .5f + (exposureMeteringStatus.normalizedX - .5f) / horizontal,
                            normalizedY = .5f + (exposureMeteringStatus.normalizedY - .5f) / vertical,
                        ),
                        onTap = { x, y ->
                            if (spektraVisible && !advancedSpektraVisible) setSpektraVisible(false)
                            val surfaceX = .5f + (x - .5f) * horizontal
                            val surfaceY = .5f + (y - .5f) * vertical
                            if (loupeManual && hasCameraPermission && !startupLoading && !lensSwitching && !panoramaCapture)
                                loupeTargetRequest = LoupeTargetRequest((loupeTargetRequest?.generation ?: 0L) + 1L, surfaceX, surfaceY)
                            else onViewfinderTap(surfaceX, surfaceY)
                        },
                        onExposure = { x, y -> onExposurePointChanged(.5f + (x - .5f) * horizontal, .5f + (y - .5f) * vertical) },
                        onFocus = { x, y -> onFocusPointChanged(.5f + (x - .5f) * horizontal, .5f + (y - .5f) * vertical) },
                        onResetFocus = { manualActions.onAutoFocus() },
                        onResetExposure = onClearExposurePoint,
                    )
                    val exposureFollowsFace = preferences.faceExposureActive() && exposureMeteringStatus.phase == TapMeteringPhase.IDLE &&
                        (if (cameraControls.customAe) cameraControls.exposureMode != AeMode.MANUAL else cameraControls.autoExposure)
                    val focusFollowsFace = preferences.faceFocusActive() && cameraControls.autoFocus &&
                        tapMeteringStatus.phase == TapMeteringPhase.IDLE
                    TrackedFaceOverlay(trackedFace.takeIf {
                        (focusFollowsFace || exposureFollowsFace) && hasCameraPermission && !startupLoading &&
                            !lensSwitching && !panoramaCapture && !actionsVisible
                    }, horizontal, vertical)
                    FaceDetectionDebugOverlay(horizontal, vertical)
                    if (loupeSelected && hasCameraPermission && !startupLoading && !lensSwitching && !panoramaCapture) {
                        FocusLoupeLayer(
                            manualActive = loupeManual,
                            tapEnabled = loupeOnTap || halfPressHeld && cameraControls.autoFocus && loupeControlsFree,
                            held = halfPressHeld,
                            tapStatus = tapMeteringStatus,
                            status = focusLoupeStatus,
                            zoom = preferences.loupeZoom,
                            peaking = if (preferences.loupePeaking) preferences.focusPeakingStrength.shaderValue else 0f,
                            horizontal = horizontal,
                            vertical = vertical,
                            surfaceBounds = viewfinderSurfaceBounds,
                            obstacles = listOfNotNull(histogramBounds),
                            topInset = (56.dp - viewport.top.dp).coerceAtLeast(0.dp),
                            rotation = controlRotationDegrees,
                            placement = preferences.loupePlacement,
                            targetRequest = loupeTargetRequest,
                            onPlacementChange = { onPreferencesChanged(preferences.copy(loupePlacement = it)) },
                            onZoomChange = { onPreferencesChanged(preferences.copy(loupeZoom = it)) },
                            onRequest = onFocusLoupeChanged,
                            onBoundsChange = { loupeBounds = it },
                        )
                    } else LaunchedEffect(Unit) { onFocusLoupeChanged(null); loupeBounds = null }
                    LensSwitchLoadingOverlay(
                        lensSwitching || startupLoading,
                        coverPreview = startupLoading,
                        // The lens recovery dialog shows its own progress ring.
                        showSpinner = !lensRecoveryDialogVisible,
                    )
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shutterFlash.value * .5f }.background(Color.Black))
                    CameraModeOverlay(captureMode, controlRotationDegrees, enabled = !panoramaCapture)
                    CameraModeHint(modeHintVisible && !panoramaCapture, captureMode, controlRotationDegrees, onModeSwipeHintFinished)
                    PanoramaOverlay(panoramaState, controlRotationDegrees, cameraControls.manualExposureSupported, onGridAimRadiusChanged,
                        deviceRotation = deviceRotationDegrees)
                    if (timedShutter.remaining > 0) FlowRow(Modifier.align(Alignment.Center).offset(y = (-56).dp)
                        .clip(RoundedCornerShape(50)).background(CameraColors.Glass)
                        .border(1.dp, CameraColors.MenuBorder, RoundedCornerShape(50))
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), itemVerticalAlignment = Alignment.CenterVertically) {
                        CameraIcon(com.unspektrawesome.R.drawable.ic_sleek_timer, Modifier.size(16.dp), CameraColors.Muted)
                        val count = timedShutter.remaining.toString()
                        val phrase = AppLanguage.format("Photo in {value1}", mapOf("value1" to timedShutter.remaining))
                        val label = androidx.compose.ui.text.buildAnnotatedString {
                            append(phrase)
                            val start = phrase.indexOf(count)
                            if (start >= 0) addStyle(androidx.compose.ui.text.SpanStyle(color = CameraColors.Accent,
                                fontFamily = CameraTypography.Readout, fontSize = 16.sp), start, start + count.length)
                        }
                        androidx.compose.material3.Text(label, color = CameraColors.Text, fontSize = 13.sp, lineHeight = 20.sp,
                            modifier = Modifier.testTag("Shutter countdown"))
                        Box(Modifier.heightIn(min = 36.dp).clip(CameraStyle.ActionShape)
                            .border(1.dp, CameraColors.MenuBorder, CameraStyle.ActionShape).clickable(onClick = timedShutter.onPress)
                            .padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text("Cancel", color = CameraColors.Text, fontSize = 12.sp, lineHeight = 16.sp)
                        }
                    }
                }
                val railHeight = minOf((viewfinderBottom - 146.dp).coerceIn(120.dp, 360.dp) * .6f,
                    (viewfinderBottom - 76.dp).coerceAtLeast(0.dp))
                val rearCameras = enabledCameras.filter { it.facing != LensFacing.FRONT }
                val frontCamera = enabledCameras.firstOrNull { it.facing == LensFacing.FRONT }
                val selectedFront = enabledCameras.firstOrNull { it.route.routeId == selectedLensId }?.facing == LensFacing.FRONT
                val flipTarget = if (selectedFront) rearCameras.minWithOrNull(compareBy<CameraDescriptor>(
                    { if (it.lensRole == LensRole.MAIN) 0 else 1 },
                    { it.relativeZoom?.let { zoom -> abs(zoom - 1f) } ?: Float.MAX_VALUE },
                )) else frontCamera
                if (editorProgress < 1f) CameraDock(
                    Modifier.align(Alignment.BottomCenter).offset(y = -captureLift).width(dockWidth).height(drawnDockHeight)
                        .graphicsLayer { alpha = chromeAlpha }.testTag("Camera dock")
                        // The shade carries on below the controls to the bottom of the screen, so no strip of
                        // picture between the controls and the screen edge is left unshaded.
                        .then(if (phoneShade > 0f) Modifier.drawBehind {
                            val below = (captureLift + 96.dp).toPx()
                            // Below the open drawer's rounded top corners, so the picture beside them is not darkened.
                            val top = lookSheetCorner.toPx() * filmExpansion
                            drawRect(Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = phoneShade * .55f), .18f to Color.Black.copy(alpha = phoneShade),
                                1f to Color.Black.copy(alpha = phoneShade), startY = top, endY = size.height),
                                Offset(0f, top), androidx.compose.ui.geometry.Size(size.width, size.height - top + below))
                        } else Modifier)
                        // Phones put the controls on the same paper as the look drawer, down to the screen edge,
                        // leaving the drawer's rounded top corners clear while it opens. With the drawer closed the
                        // paper also fills the spare space between the picture and the controls.
                        .then(if (splitLayout) Modifier.background(remember(dockOverlap) { CameraColors.viewfinderDockBackground(dockOverlap) })
                            else Modifier.drawBehind {
                                val fill = 1f - dockOverlap
                                if (fill > 0f) {
                                    val gap = (maxHeight - captureLift - drawnDockHeight - (viewport.top + viewport.height).dp)
                                        .coerceAtLeast(0.dp).toPx()
                                    val top = lookSheetCorner.toPx() * filmExpansion - gap * (1f - filmExpansion)
                                    val below = (captureLift + 96.dp).toPx()
                                    drawRect(CameraColors.Sheet.copy(alpha = fill), Offset(0f, top),
                                        androidx.compose.ui.geometry.Size(size.width, size.height - top + below))
                                }
                            })
                        // On phones the open look drawer's sheet runs on under the controls to the screen edge,
                        // drawn over the controls' own background so the band below them matches.
                        // It starts below the sheet's rounded top corners.
                        .then(if (!splitLayout && filmExpansion > 0f) Modifier.drawBehind {
                            val top = lookSheetCorner.toPx()
                            val below = (captureLift + 96.dp).toPx()
                            drawRect(CameraColors.Sheet.copy(alpha = filmExpansion), Offset(0f, top),
                                androidx.compose.ui.geometry.Size(size.width, size.height - top + below))
                        } else Modifier)
                        .clip(androidx.compose.ui.graphics.RectangleShape)
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) },
                    // The open look drawer's sheet lies under the phone controls, so they read as on paper.
                    overPicture = controlsOverPicture,
                ) {
                    // The free space shows the last photo, and makes way while looks and processing are open.
                    if (stackedSplit) LastPhotoPreview(lastPhotoUri, {
                        if (processingGuideActive && processingGuideStep == 3) openGalleryGuide()
                        else onOpenGallery()
                    }, onOpenGalleryOverview, interactive = filmExpansion == 0f,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                            .graphicsLayer { alpha = 1f - filmExpansion })
                    else if (splitLayout) Spacer(Modifier.weight(1f))
                    if (panoramaDock && !landscape) PanoramaPreviewDock(panoramaAnimation.state, controlRotationDegrees,
                        Modifier.fillMaxWidth().height(panoramaDockHeight).graphicsLayer {
                            alpha = panoramaAnimation.progress
                            translationY = 12.dp.toPx() * (1f - panoramaAnimation.progress)
                        }, cardWidth = viewport.width.dp)
                    if (spektraVisible || advancedSpektraVisible || filmExpansion > 0f) Box(
                        Modifier.fillMaxWidth().height(filmHeight * filmExpansion).clipToBounds()
                            .onGloballyPositioned { lookSheetTop = it.positionInRoot().y - guideOrigin.y }
                            // The phone sheet slides open solid; fading it as a layer would make the card shadows
                            // and the selected glow pop in only when the fade ends.
                            .then(if (splitLayout) Modifier.graphicsLayer { alpha = filmExpansion } else Modifier)
                            // On phones the look drawer is a paper sheet with a grab handle, even over the picture.
                            // Large screens keep the controls' own shade.
                            .then(if (splitLayout) Modifier.background(remember(dockOverlap) { CameraColors.viewfinderDockBackground(dockOverlap) })
                                // Joined to the margins it is flat paper, without the raised edge's highlight.
                                else (if (phoneRounded > .5f) Modifier.clip(lookSheetShape).background(CameraColors.Sheet)
                                    else Modifier.paperRaised(lookSheetShape, CameraColors.Sheet, 0.dp, OverPicture.SOLID))
                                    .drawBehind {
                                        val grab = androidx.compose.ui.geometry.Size(32.dp.toPx(), 4.dp.toPx())
                                        drawRoundRect(CameraColors.Track, Offset((size.width - grab.width) / 2, 8.dp.toPx()), grab,
                                            androidx.compose.ui.geometry.CornerRadius(grab.height / 2))
                                    }.padding(top = LookSheetHandleSpace)),
                    ) {
                        // Over the picture the large-screen film menu's text gets the white, outlined look of the other controls.
                        androidx.compose.runtime.CompositionLocalProvider(
                            com.unspektrawesome.language.LocalTextOverPicture provides (splitLayout && phoneShade > 0f)) {
                        CameraPageTransition(showEditorPage, Modifier.fillMaxSize(), order = { if (it) 1 else 0 }) { showEditor ->
                        if (showEditor) {
                            OrientedLookPanel(landscape, controlRotationDegrees,
                                Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).height(editorHeight)
                                    .onGloballyPositioned { guideTargets["editor"] = it.boundsInRoot() }) {
                                SpektraAdjustmentTray(spektra, spektraRepository, {
                                    advancedSpektraVisible = false
                                    if (cameraGuide == CameraGuideStep.SAVE_PROFILE) onGuideStepChanged(CameraGuideStep.SETTINGS.ordinal)
                                },
                                    landscape, controlRotationDegrees, Modifier.fillMaxSize(), onSaved = {
                                        advancedSpektraVisible = false
                                        setSpektraVisible(true)
                                        customSelectionRequest++
                                        if (cameraGuide == CameraGuideStep.SAVE_PROFILE) onGuideStepChanged(CameraGuideStep.SETTINGS.ordinal)
                                    }, onSaveBounds = { guideTargets["save"] = it },
                                    manualExposureOnly = panoramaState.enabled,
                                    videoMode = videoState.enabled,
                                    onContentHeightChanged = { if (!landscape) measuredEditorHeight = it })
                            }
                        } else SpektraLookSelector(spektra, spektraRepository,
                            { if (advancedSpektraVisible) requestLeaveEditor() else setSpektraVisible(false) },
                            { openProfileEditor() },
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                                .wrapContentHeight(Alignment.Top, unbounded = true)
                                .onSizeChanged {
                                    // On phones the sheet's grab handle sits above the cards, so the drawer opens that much
                                    // taller and the page dots under the cards stay in view without scrolling.
                                    measuredSelectorHeight = with(density) { it.height.toDp() } + if (splitLayout) 0.dp else LookSheetHandleSpace
                                },
                             rotationDegrees = controlRotationDegrees, customSelectionRequest = customSelectionRequest,
                             processingSelectionRequest = processingSelectionRequest,
                             panoramaActive = panoramaState.enabled, videoState = videoState,
                             onVideoChromaDenoiseChanged = videoProcessing.onVideoChromaDenoiseChanged,
                             onVideoChromaDenoiseStrengthChanged = videoProcessing.onVideoChromaDenoiseStrengthChanged,
                             onVideoHotPixelRemovalChanged = videoProcessing.onVideoHotPixelRemovalChanged,
                            onCustomSectionChanged = { customSectionVisible = it },
                            onReorderBounds = { guideTargets["reorder"] = it },
                            onReorderFinished = {
                                if (cameraGuide == CameraGuideStep.REORDER_CARDS) onGuideStepChanged(CameraGuideStep.CLOSE_CONTROLS.ordinal)
                            },
                            onCreateBounds = { guideTargets["custom"] = it })
                        }
                        }
                    }
                    if (filmExpansion < 1f && panoramaAnimation.progress < 1f) Box(
                        Modifier.fillMaxWidth().height(visibleManualHeight).clipToBounds()
                            .graphicsLayer { alpha = (1f - filmExpansion) * (1f - panoramaAnimation.progress) },
                    ) {
                        ManualCameraPanel(
                            active = activeCameraParameter, controls = cameraControls,
                            onIsoPriority = manualActions.onIsoPriority, onShutterPriority = manualActions.onShutterPriority,
                            manualOnly = panoramaState.busy, enabled = !panoramaState.busy && !panoramaCapture,
                            onAutoFocus = manualActions.onAutoFocus, onAutoWhiteBalance = manualActions.onAutoWhiteBalance,
                            shutterWarningThresholdNs = shutterWarningThresholdNs,
                            onSelect = {
                                videoFramingVisible = false
                                setSpektraVisible(false)
                                activeCameraParameter = if (activeCameraParameter == it) null else it
                            },
                            sliderExpansion = sliderExpansion,
                            sliderHeight = manualSliderHeight,
                            overlayFraction = dockOverlap,
                            compactValues = phoneManualValues(settledControls, shutterWarningThresholdNs,
                                manualOnly = panoramaState.busy, aeBalance = preferences.aeBalance(),
                                aeBalanceSupported = settledControls.exposureMode == com.unspektrawesome.camera.exposure.AeMode.AUTO &&
                                    (!captureBusy || cameraSettling),
                                shadows = spektra.params.inputShadows, highlights = spektra.params.inputHighlights,
                                onExposureCompensationChanged = manualActions.onExposureCompensationChanged, onAutoExposure = manualActions.onAutoExposure,
                                onIsoPriority = manualActions.onIsoPriority, onShutterPriority = manualActions.onShutterPriority,
                                onAutoFocus = manualActions.onAutoFocus, onAutoWhiteBalance = manualActions.onAutoWhiteBalance,
                                onAeBalance = { onPreferencesChanged(preferences.withAeBalance(it)) },
                                onShadows = { value -> spektraRepository.updateParams { it.copy(inputShadows = value) } },
                                onHighlights = { value -> spektraRepository.updateParams { it.copy(inputHighlights = value) } },
                                onIsoChanged = manualActions.onIsoChanged, onExposureTimeChanged = manualActions.onExposureTimeChanged,
                                onFocusDistanceChanged = manualActions.onFocusDistanceChanged,
                                onWhiteBalanceTemperatureChanged = manualActions.onWhiteBalanceTemperatureChanged,
                                onWhiteBalanceTintChanged = manualActions.onWhiteBalanceTintChanged,
                                onFocusSliding = manualActions.onFocusSliding),
                            onClose = { activeCameraParameter = null },
                            modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).height(manualHeight)
                                .onGloballyPositioned { guideTargets["manual"] = it.boundsInRoot() },
                        ) {
                            CameraParameterSlider(activeCameraParameter ?: lastManualParameter, cameraControls, manualActions.onExposureCompensationChanged,
                                manualActions.onAutoExposure, manualActions.onIsoChanged, manualActions.onExposureTimeChanged, manualActions.onAutoFocus, manualActions.onFocusDistanceChanged,
                                // The scale stays upright when the phone turns, so the drawer keeps its height; the values
                                // in the row above turn instead.
                                manualActions.onAutoWhiteBalance, manualActions.onWhiteBalanceTemperatureChanged, 0f, Modifier.fillMaxSize(),
                                onContentHeightChanged = { manualRulerHeight = it },
                                shutterWarningThresholdNs = shutterWarningThresholdNs, manualOnly = panoramaState.busy,
                                compact = true,
                                onWhiteBalanceTintChanged = manualActions.onWhiteBalanceTintChanged,
                                wbShiftRed = spektra.params.wbShiftRed,
                                wbShiftBlue = spektra.params.wbShiftBlue,
                                onWhiteBalanceShiftChanged = { red, blue -> spektraRepository.updateParams {
                                    it.copy(wbShiftRed = red, wbShiftBlue = blue)
                                } },
                                aeBalance = preferences.aeBalance(),
                                onAeBalance = { onPreferencesChanged(preferences.withAeBalance(it)) },
                                shadows = spektra.params.inputShadows,
                                onShadows = { value -> spektraRepository.updateParams { it.copy(inputShadows = value) } },
                                highlights = spektra.params.inputHighlights,
                                onHighlights = { value -> spektraRepository.updateParams { it.copy(inputHighlights = value) } })
                        }
                    }
                    AnimatedVisibility(!recordingInProgress,
                        Modifier.onSizeChanged { modeRailHeight = with(density) { it.height.toDp() } },
                        enter = fadeIn(tween(200)) + expandVertically(tween(260, easing = FastOutSlowInEasing)),
                        exit = fadeOut(tween(160)) + shrinkVertically(tween(260, easing = FastOutSlowInEasing))) {
                        // Phones leave a band of air between the mode switch and the shutter row.
                        Box(Modifier.then(if (railFolding) Modifier.layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                val height = (placeable.height * (1f - railFold)).roundToInt()
                                layout(placeable.width, height) { placeable.place(0, 0) }
                            }.clipToBounds().graphicsLayer { alpha = 1f - railFold } else Modifier)
                            .onSizeChanged { restingModeRailHeight = with(density) { it.height.toDp() } }
                            .padding(bottom = if (splitLayout) 0.dp else 18.dp)) {
                            CameraModeRail(captureMode, modeSwipeEnabled, changeCaptureMode)
                        }
                    }
                    Spacer(Modifier.height(actionsHeight))
                }
                    // What a held shutter locks on the camera in use.
                    val recordingLock = preferences.recordingLock.resolve(cameraControls.manualExposureSupported,
                        cameraControls.customAe)
                    val captureActions: @Composable (CaptureActionsLayout, Modifier) -> Unit = { actionsLayout, actionsModifier ->
                    androidx.compose.runtime.CompositionLocalProvider(LocalControlsOverPicture provides (controlsOverPicture)) {
                    // With the camera's own preview chosen, the photo modes' VF-R button switches to the RAW preview.
                    val rawToggle = preferences.viewfinderSource == com.unspektrawesome.settings.ViewfinderSource.ISP &&
                        (captureMode == CaptureMode.PHOTO || captureMode == CaptureMode.BURST)
                    CaptureActions(if (rawToggle) viewfinderRawPreview else viewfinderSpektraEnabled, !hardwareShutterReady, lastPhotoUri, {
                        if (processingGuideActive && processingGuideStep == 3) openGalleryGuide()
                        else onOpenGallery()
                    },
                        {
                            if (rawToggle) onViewfinderRawPreviewChanged(!viewfinderRawPreview)
                            else onViewfinderSpektraChanged(!viewfinderSpektraEnabled)
                            if (cameraGuide == CameraGuideStep.PREVIEW) onGuideStepChanged(CameraGuideStep.EXPOSURE.ordinal)
                        },
                        timedShutter.onPress, { flipTarget?.let { pendingLensSelection = it.route.routeId } }, flipTarget != null && !videoState.busy && !panoramaState.busy,
                        {
                            if (cameraGuide == CameraGuideStep.SETTINGS) onGuideStepChanged(CAMERA_GUIDE_STEPS)
                            if (processingGuideStep == 0 && (processingGuideActive || cameraGuide == CameraGuideStep.SETTINGS))
                                onProcessingGuideStepChanged(1)
                            settingsVisible = true
                        },
                        actionsModifier,
                        layout = actionsLayout,
                        shutterPulse = { shutterFlash.value },
                        exposureTimeNs = captureExposureTimeNs,
                        exposureStartedAtMs = captureExposureStartedAtMs,
                        showBusyProgress = cameraControls.pendingExposureTimeNs == null,
                        onGalleryHold = onOpenGalleryOverview,
                        overlayFraction = dockOverlap,
                        thumbnailFeedback = visibleFeedback?.takeUnless { it.requiresAttention },
                        mode = captureMode,
                        rawPreviewToggle = rawToggle,
                        burst = burstState.takeIf { it.enabled },
                        finishPulse = panoramaState.recording && panoramaState.grid == null &&
                            panoramaState.guide == com.unspektrawesome.panorama.PanoramaGuide.LIMIT,
                        recording = panoramaState.recording || videoState.phase == com.unspektrawesome.video.VideoPhase.RECORDING,
                        panoramaAuto = if (!panoramaState.busy && activeCameraParameter == null) ({ modifier ->
                            PanoramaAutoButton(cameraControls.autoExposure && cameraControls.autoFocus && cameraControls.autoWhiteBalance,
                                cameraControls.manualExposureSupported, controlRotationDegrees, onPanoramaAuto, modifier)
                        }) else null,
                        // With nothing to lock on this camera, holding the shutter is an ordinary press.
                        onShutterLongPress = if (videoState.enabled && !videoState.busy && hardwareShutterReady &&
                            recordingLock.any) ({
                            spektraVisible = false
                            advancedSpektraVisible = false
                            activeCameraParameter = null
                            onLockedRecording()
                        }) else null,
                        recordingLock = recordingLock,
                        // Phones get the lock button beside the shutter; large screens put it in the left column.
                        controlsLocked = controlsLocked,
                        onControlsLock = if (actionsLayout != CaptureActionsLayout.SHUTTER_SIDE &&
                            actionsLayout != CaptureActionsLayout.SHUTTER_STACK && !videoState.busy && !panoramaState.busy)
                            ({ onControlsLockChanged(!controlsLocked) }) else null,
                        selfieButton = preferences.selfieButton,
                        retryCountdown = lensSessionRecovery?.takeIf { lensRecoveryDialogVisible && it.busy }?.let {
                            if (it.phase == com.unspektrawesome.preview.LensSessionRecoveryPhase.WAITING)
                                it.retryInSeconds * 1000f / com.unspektrawesome.preview.LensSessionRecovery.RETRY_DELAY_MS
                            else -1f
                        },
                        onGuideTarget = { name, bounds -> guideTargets[name] = bounds })
                    }
                    }
                    if (splitLayout) {
                        captureActions(if (wideSplit) CaptureActionsLayout.SHUTTER_SIDE else CaptureActionsLayout.SHUTTER_STACK,
                            Modifier.align(Alignment.BottomEnd)
                            .offset(y = -captureLift).width(splitSideWidth).height(sideColumnHeight))
                        captureActions(CaptureActionsLayout.LENS_SIDE, Modifier.align(Alignment.BottomStart)
                            .offset(y = -captureLift).width(splitSideWidth).padding(bottom = 12.dp)
                            .onSizeChanged { splitLensActionsHeight = with(density) { it.height.toDp() } })
                    } else if (editorProgress < 1f) captureActions(CaptureActionsLayout.ROW, Modifier.align(Alignment.BottomCenter)
                        .offset(y = -captureLift).fillMaxWidth().graphicsLayer { alpha = chromeAlpha }
                        .wrapContentHeight(Alignment.Bottom, unbounded = true)
                        .onSizeChanged { measuredActionsHeight = with(density) { it.height.toDp() } })
                val bannerTop = minOf(64.dp, (viewfinderBottom - feedbackHeight - 8.dp).coerceAtLeast(0.dp))
                if (editorProgress < 1f) Box(Modifier.align(Alignment.TopCenter).offset(y = bannerTop)
                    .fillMaxWidth().heightIn(max = viewfinderBottom.coerceAtLeast(48.dp)).padding(horizontal = 16.dp)
                    .graphicsLayer { alpha = chromeAlpha }) {
                    AnimatedVisibility(visible = bannerFeedback != null,
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 400.dp).fillMaxWidth(),
                        enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
                        var lastFeedback by remember { mutableStateOf(bannerFeedback) }
                        SideEffect { if (bannerFeedback != null) lastFeedback = bannerFeedback }
                        (bannerFeedback ?: lastFeedback)?.let { feedback ->
                            RotatingCameraPanel(controlRotationDegrees, Modifier.onSizeChanged {
                                feedbackHeight = with(density) { it.height.toDp() }
                            }, maxWidth = 400.dp) {
                            CaptureStatusCard(feedback,
                                if (showLensFailureCard) ({ recoveryDismissed = false }) else onManageCaptureQueue,
                                Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                // On phones the top bar moves up into the band kept free for the status bar, staying clear of
                // the front camera that sits in the middle of that band.
                val phoneTopLift = if (splitLayout) 0.dp
                    else (with(density) { systemInsets.getTop(this).toDp() } * .4f).coerceAtMost(18.dp)
                // Bottom of the top bar when it sits around the front camera hole, ending with the menu arrow.
                val cameraHolePresent = !splitLayout && rememberCameraHole() != null
                val holeBarBottom = guideTargets["tools"]?.takeIf { cameraHolePresent }
                    ?.let { with(density) { (it.bottom - guideOrigin.y).toDp() } }
                if (editorProgress < 1f) Box(Modifier.fillMaxSize().graphicsLayer { alpha = chromeAlpha }) {
                CameraPreviewOverlays(viewport, viewfinderBottom, controlRotationDegrees, railHeight,
                    // On phones held upright, the recording status sits just under the top bar.
                    topBarBottom = if (splitLayout) null else holeBarBottom ?: (56.dp - phoneTopLift),
                    pinnedUnderTopBar = holeBarBottom != null,
                    exposure = null, highlights = null,
                    lensArea = if (wideSplit) CameraArea(0f, sideColumnTop.value,
                        splitSideWidth.value, (sideColumnHeight - splitLensActionsHeight - 12.dp).coerceAtLeast(0.dp).value) else null,
                    sideInset = splitPreviewInset,
                    controlsBottom = if (splitLayout) null else (restingPicture.top + restingPicture.height).dp,
                    controlsAlpha = quickMenuControlsAlpha,
                    loupe = loupeBounds,
                    videoControls = recordingInProgress,
                    expandedSliders = expandedSliders,
                    idleGrid = panoramaState.grid?.takeUnless { panoramaState.busy },
                    gridRotation = deviceRotationDegrees,
                    video = {
                        if (!burstState.enabled) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!actionsVisible) VideoOutputIndicator(videoState, Modifier.onSizeChanged {
                                videoOutputHeight = with(density) { it.height.toDp() }
                            }, ::toggleVideoFraming)
                            VideoRecordingStatus(videoState, readPreviewPerformance)
                        }
                    },
                    lenses = {
                        Column(Modifier.onGloballyPositioned {
                            lensControlsTop = if (it.size.width > 0 && it.size.height > 0)
                                with(density) { (it.boundsInRoot().top - guideOrigin.y).toDp() } else null
                        },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            AnimatedVisibility(showSpektraAeFeedback,
                                enter = fadeIn(tween(220)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 4 },
                                exit = fadeOut(tween(180)) + slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it / 4 }) {
                                RotatingCameraPanel(controlRotationDegrees, Modifier.padding(bottom = 8.dp)) {
                                    Text("spektrafilm AE · {value1}", arguments = mapOf("value1" to (com.unspektrawesome.camera.VolumeExposure.label(spektra.params))),
                                        modifier = Modifier.previewControlSurface(RoundedCornerShape(14.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .semantics { liveRegion = LiveRegionMode.Polite },
                                        color = if (spektra.params.autoExposure) CameraColors.Accent else CameraColors.Text,
                                        fontSize = 12.sp, lineHeight = 16.sp, textAlign = TextAlign.Center)
                                }
                            }
                            if (!videoState.busy && !panoramaState.busy &&
                                timedShutter.remaining == 0 &&
                                cameraControls.pendingExposureTimeNs == null && !showLongShutterNotice) {
                            CameraLensRail(if (selectedFront) enabledCameras.filter { it.facing == LensFacing.FRONT } else rearCameras,
                                selectedLensId, { pendingLensSelection = it }, preferences = preferences, glass = true,
                                // The lens buttons step aside while the tools menu is open.
                                visible = !actionsVisible,
                                onDefaultProfile = { onPreferencesChanged(com.unspektrawesome.settings.LensProfiles.setLensDefault(preferences, it)) },
                                onOpenLensProfiles = {
                                    settingsOnLensProfiles = true
                                    settingsVisible = true
                                })
                            }
                        }
                    },
                    banner = if (bannerFeedback != null) {
                        val width = minOf(400.dp, chromeWidth - 32.dp)
                        CameraArea((chromeWidth - width).value / 2, bannerTop.value, width.value, feedbackHeight.value)
                    } else null,
                    performance = if (preferences.performanceOverlay && hasCameraPermission && !videoState.busy && !panoramaState.busy) ({
                        PreviewPerformanceOverlay(readPreviewPerformance,
                            listOf(selectedLensId, viewfinderSpektraEnabled, startupLoading, lensSwitching,
                                preferences.previewShortEdge, videoState.phase), videoMode = videoState.enabled)
                    }) else null,
                    longShutter = if (showLongShutterNotice || showFocusPeaking) ({ interactive ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (showFocusPeaking) FocusPeakingOverlay(requireNotNull(peakingStrength),
                                { onPreferencesChanged(if (cameraControls.autoFocus) preferences.copy(autofocusPeakingStrength = it)
                                    else preferences.copy(focusPeakingStrength = it)) }, interactive)
                            if (showLongShutterNotice) LongShutterOverlay(cameraControls, captureExposureTimeNs,
                                onApplyLongShutter, onCancelLongShutter, interactive = interactive)
                        }
                    }) else null,
                    histogram = if (preferences.histogramEnabled && hasCameraPermission) ({
                        Box(Modifier.onGloballyPositioned { histogramBounds = it.visualBoundsInRoot() }) {
                        ViewfinderHistogram(preferences.histogramSize,
                            readHistogram = {
                                if (startupLoading || lensSwitching) null
                                else readHistogram(viewfinderSurfaceAspectRatio, animatedAspectRatio)
                            },
                            resetKey = listOf(selectedLensId, spektra.params.enabled, viewfinderSpektraEnabled,
                                startupLoading, lensSwitching, viewfinderSurfaceAspectRatio, viewfinderAspectRatio),
                            onResize = { onPreferencesChanged(preferences.copy(histogramSize = preferences.histogramSize.next())) },
                            onDisable = { onPreferencesChanged(preferences.copy(histogramEnabled = false)) })
                        }
                    }) else null)
                }
                if (panoramaSidePreview) PanoramaPreviewDock(panoramaAnimation.state, controlRotationDegrees,
                    Modifier.offset(x = if (controlRotationDegrees == 90f) 0.dp else chromeWidth - panoramaPreviewSize * panoramaAnimation.progress)
                        .size(panoramaPreviewSize * panoramaAnimation.progress, freeHeight).graphicsLayer {
                            alpha = panoramaAnimation.progress
                            translationX = 12.dp.toPx() * (1f - panoramaAnimation.progress) * if (controlRotationDegrees == 90f) -1f else 1f
                        }.background(CameraColors.MenuBackground))
                val menuBottom = actionsHeight + captureLift + 16.dp
                val screenTopBand = with(density) { cameraInsets.getTop(this).toDp() }
                val screenBottomBand = with(density) { cameraInsets.getBottom(this).toDp() }
                val quickMenuBottom = maxOf(drawnDockHeight + captureLift + 16.dp,
                    lensControlsTop?.let { chromeHeight - it + 8.dp } ?: 0.dp)
                val menuTop = if (landscape) 16.dp else if (videoState.busy && controlRotationDegrees == 0f)
                    maxOf(56.dp, viewport.top.dp) + videoOutputHeight + 16.dp else 64.dp - phoneTopLift
                // On phones the tools menu reaches almost to both edges of the screen.
                val menuSides = if (landscape && videoState.busy) maxOf(24.dp,
                    maxOf(viewport.left.dp, chromeWidth - (viewport.left + viewport.width).dp) +
                        videoOutputHeight + 18.dp) else if (splitLayout) 24.dp else 10.dp
                // The tile whose choices are open, kept while the menu is closed and reopened.
                var quickTool by rememberSaveable { mutableStateOf<QuickTool?>(null) }
                AnimatedVisibility(visible = actionsVisible, enter = fadeIn(tween(240)), exit = fadeOut(tween(200))) {
                    BackHandler(actionsVisible) { actionsVisible = false }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(Modifier.matchParentSize().clickable(interactionSource = null, indication = null) { actionsVisible = false })
                        val centerOnPicture = !splitLayout
                        // The menu keeps clear of the toolbar and, upright, of the controls at the bottom.
                        val pictureMenuTop = menuTop
                        val pictureMenuBottom = if (landscape) menuTop else quickMenuBottom
                        Box(Modifier
                            .align(Alignment.Center)
                            // On phones the menu is centered on the uncropped picture in every orientation,
                            // whatever frame is chosen, moved only as far as needed to stay within its limits.
                            .then(if (centerOnPicture) Modifier.layout { measurable, constraints ->
                                val width = constraints.maxWidth
                                val height = constraints.maxHeight
                                val top = pictureMenuTop.roundToPx()
                                val bottom = height - pictureMenuBottom.roundToPx()
                                val placeable = measurable.measure(constraints.copy(minHeight = 0,
                                    maxHeight = (bottom - top).coerceAtLeast(0)))
                                layout(width, height) {
                                    val x = ((nativeViewport.left + nativeViewport.width / 2).dp.roundToPx() - placeable.width / 2)
                                        .coerceIn(0, (width - placeable.width).coerceAtLeast(0))
                                    // Centered on the picture, within reach of a thumb when the phone is held in one hand.
                                    val y = ((nativeViewport.top + nativeViewport.height / 2).dp.roundToPx() - placeable.height / 2)
                                        .coerceIn(top, (bottom - placeable.height).coerceAtLeast(top))
                                    placeable.place(x, y)
                                }
                            } else Modifier)
                            // Turned sideways on a large screen, the menu sits in the middle of the whole screen.
                            // The camera area leaves out different bands at the top and bottom of the screen,
                            // so the smaller side gets the difference.
                            .padding(start = menuSides, end = menuSides,
                                top = if (centerOnPicture) 0.dp else menuTop + if (landscape) (screenBottomBand - screenTopBand).coerceAtLeast(0.dp) else 0.dp,
                                bottom = if (centerOnPicture) 0.dp else if (landscape) menuTop + (screenTopBand - screenBottomBand).coerceAtLeast(0.dp)
                                    else quickMenuBottom)) {
                            RotatingCameraPanel(controlRotationDegrees, maxWidth = if (splitLayout) minOf(640.dp, chromeWidth * .9f)
                                else chromeWidth - menuSides * 2) {
                                Box(Modifier.fillMaxWidth().clip(CameraStyle.PanelShape)
                                    .background(CameraColors.QuickMenuBackground)
                                    .border(1.dp, CameraColors.MenuBorder, CameraStyle.PanelShape)
                                    // Every touch that starts on the menu stays with it: a fast swipe along its rows
                                    // must not reach the screen-wide swipe that opens the film controls.
                                    .pointerInput(Unit) {
                                        awaitEachGesture {
                                            // Taps pass through untouched; only a real swipe is held back.
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            var swiping = false
                                            do {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id }
                                                if (!swiping && change != null &&
                                                    (change.position - down.position).getDistance() > viewConfiguration.touchSlop) swiping = true
                                                if (swiping) event.changes.forEach { it.consume() }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    }
                                    .then(if (videoState.enabled) Modifier.testTag("Video quick menu surface") else Modifier.testTag("Photo quick menu surface"))
                                    .onGloballyPositioned { guideTargets["quickMenu"] = it.boundsInRoot() }) {
                                Column(Modifier.fillMaxWidth().testTag("Camera quick menu")) {
                                    val videoSize = videoState.displayOutputSize
                                    PhoneToolsHeader(when {
                                        panoramaState.enabled -> "Panorama tools"
                                        videoState.enabled -> "Video tools"
                                        else -> "Photo tools"
                                    }, if (videoState.enabled && videoSize != null) {
                                        val frame = preferences.videoPixelCrop?.aspectLabel
                                            ?: AppLanguage.text(preferences.videoCrop.landscapeVideoCrop().label())
                                        "$frame · ${videoSize.width} × ${videoSize.height}"
                                    } else null)
                                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(), overscrollEffect = null)
                                        .padding(bottom = 6.dp).testTag("Camera quick menu body")) {
                                        // Large screens have room for every tile in one row.
                                        CameraQuickTools(preferences, videoState, burstState, panoramaState, splitLayout,
                                            quickTool, { quickTool = it }, onPreferencesChanged,
                                            onCustomCrop = {
                                                actionsVisible = false
                                                customCropRequest++
                                            },
                                            onVideoDownscaleChanged, onVideoBitrateChanged, onVideoFrameRateChanged,
                                            onCaptureGyroChanged, onVideoOisChanged, onLiveStabilizationChanged,
                                            onStabilizationSettingsChanged, onPanoramaExportLater, onPanoramaProjection,
                                            onResetLook = {
                                                actionsVisible = false
                                                resetLookConfirmationVisible = true
                                            },
                                            onAllSettings = {
                                                actionsVisible = false
                                                settingsVisible = true
                                            })
                                    }
                                }
                                }
                            }
                        }
                    }
                }
                VideoFramingDialog(videoFramingVisible, preferences, videoState, controlRotationDegrees,
                    menuTop, menuSides, menuBottom, onPreferencesChanged, onVideoDownscaleChanged, { videoFramingVisible = false })
                val compositionPreferences = if (videoState.enabled) preferences.copy(
                    photoCrop = preferences.videoCrop, selectedPhotoCropId = preferences.selectedVideoCropId) else preferences
                AnimatedVisibility(!panoramaCapture && !phoneEditor, Modifier.fillMaxSize(),
                    enter = fadeIn(tween(200)), exit = fadeOut(tween(160))) {
                    // The top bar sits over the picture when the frame reaches up behind it.
                    val topBarOverPicture = !splitLayout && viewport.top.dp < 56.dp - phoneTopLift
                    Box(Modifier.fillMaxSize()) {
                        androidx.compose.runtime.CompositionLocalProvider(LocalControlsOverPicture provides topBarOverPicture) {
                        CameraCompositionToolbar(compositionPreferences, { updated ->
                            onPreferencesChanged(if (videoState.enabled) updated.copy(
                                photoCrop = preferences.photoCrop, selectedPhotoCropId = preferences.selectedPhotoCropId,
                                videoCrop = updated.photoCrop, selectedVideoCropId = updated.selectedPhotoCropId) else updated)
                        }, actionsVisible,
                            {
                                val opening = !actionsVisible
                                if (opening) {
                                    setSpektraVisible(false)
                                    advancedSpektraVisible = false
                                    activeCameraParameter = null
                                }
                                actionsVisible = opening
                            }, { actionsVisible = false }, controlRotationDegrees,
                            (chromeHeight - actionsHeight - captureLift - 74.dp).coerceAtLeast(64.dp), cropOutputSize,
                            { previewCrop = it; onCropPreviewChanged(it) },
                            { compositionToolsOpen = it },
                            { guideTargets["menu"] = it }, { guideTargets["tools"] = it },
                            flashAvailable = settledControls.flashAvailable && !panoramaState.enabled,
                            captureBusy = (captureBusy && !cameraSettling) || panoramaState.busy,
                            videoMode = videoState.enabled, cropEnabled = !videoState.busy && !panoramaState.busy,
                            onVideoCrop = ::toggleVideoFraming, panelTop = menuTop, panelSides = menuSides, panelBottom = menuBottom,
                            textCells = true, textCellsMaxWidth = if (splitLayout) 600.dp else 420.dp, topLift = phoneTopLift, cameraHole = !splitLayout,
                            // It shows the chosen engine straight away, without waiting for the camera to confirm it.
                            // A lens that cannot use Unspektra AE shows the engine it runs, and the switch is disabled.
                            aeCustom = (if (settledControls.manualExposureSupported)
                                preferences.aeEngine == com.unspektrawesome.camera.exposure.AeEngine.SPEKTRA
                                else settledControls.customAe).takeIf { hasCameraPermission },
                            aeEnabled = settledControls.manualExposureSupported && !panoramaState.busy,
                            onAeToggle = {
                                if (!cameraSettling && !captureBusy) onPreferencesChanged(preferences.withAeEngine(
                                    if (preferences.aeEngine == com.unspektrawesome.camera.exposure.AeEngine.SPEKTRA)
                                        com.unspektrawesome.camera.exposure.AeEngine.ANDROID
                                    else com.unspektrawesome.camera.exposure.AeEngine.SPEKTRA))
                            },
                            customCropRequest = customCropRequest)
                        }
                    }
                }
                if (advancedSpektraVisible) RawSourceOverlay(rawSource, spektra.params,
                    topInset = if (splitLayout) 12.dp else maxOf(40.dp, topInsetDp + 4.dp),
                    bottomInset = if (splitLayout) 0.dp else EDITOR_SHEET_OVERLAP,
                    modifier = Modifier.offset(viewport.left.dp, viewport.top.dp).wrapContentSize(Alignment.TopStart, unbounded = true)
                        .size(viewport.width.dp, viewport.height.dp).graphicsLayer { alpha = if (splitLayout) 1f else editorProgress })
                if (!splitLayout && (advancedSpektraVisible || editorProgress > 0f)) {
                    // Runs from the screen's left to right edge and down under the navigation bar.
                    val sheetWidth = fullWidth
                    Box(Modifier.align(Alignment.BottomStart).offset(x = -leftInsetDp, y = bottomInsetDp)
                        .wrapContentSize(Alignment.BottomStart, unbounded = true)
                        .requiredSize(sheetWidth, editorSheetHeight)
                        .graphicsLayer { translationY = editorSheetHeight.toPx() * (1f - editorProgress) }
                        .onGloballyPositioned { guideTargets["editor"] = it.boundsInRoot() }) {
                        SpektraAdjustmentTray(spektra, spektraRepository, {
                            advancedSpektraVisible = false
                            if (cameraGuide == CameraGuideStep.SAVE_PROFILE) onGuideStepChanged(CameraGuideStep.SETTINGS.ordinal)
                        }, landscape = false, menuRotationDegrees = 0f, modifier = Modifier.fillMaxSize(), onSaved = {
                            advancedSpektraVisible = false
                            setSpektraVisible(true)
                            customSelectionRequest++
                            if (cameraGuide == CameraGuideStep.SAVE_PROFILE) onGuideStepChanged(CameraGuideStep.SETTINGS.ordinal)
                        }, onSaveBounds = { guideTargets["save"] = it },
                            manualExposureOnly = panoramaState.enabled, videoMode = videoState.enabled,
                            sheet = true, bottomInset = bottomInsetDp)
                    }
                }
                if (advancedSpektraVisible) RawSourcePicker(rawSource, bottomInset = bottomInsetDp,
                    modifier = Modifier.offset(-leftInsetDp, -topInsetDp).wrapContentSize(Alignment.TopStart, unbounded = true)
                        .requiredSize(fullWidth, screenHeight))
                if (advancedSpektraVisible) RawSourceBar(rawSource,
                    topInset = if (splitLayout) 12.dp else maxOf(40.dp, topInsetDp + 4.dp),
                    modifier = Modifier.offset(viewport.left.dp, viewport.top.dp).wrapContentSize(Alignment.TopStart, unbounded = true)
                        .size(viewport.width.dp, viewport.height.dp).graphicsLayer { alpha = if (splitLayout) 1f else editorProgress })
                if (!hasCameraPermission) PermissionPrompt(onRequestCameraPermission)
                val visibleVideoGuide = videoGuide.takeIf { hasCameraPermission && !startupLoading && !lensSwitching &&
                    !captureBusy && !videoState.busy && !settingsVisible && !advancedSpektraVisible &&
                    !videoFramingVisible && !compositionToolsOpen && activeCameraParameter == null }
                LaunchedEffect(visibleVideoGuide != null) { if (visibleVideoGuide != null) onGuideShown("video") }
                GuideTransition(visibleVideoGuide) { displayedGuide ->
                    VideoGuide(displayedGuide, guideTargets[when {
                        actionsVisible -> "quickMenu"
                        spektraVisible -> "reorder"
                        displayedGuide == VideoGuideStep.FRAMING -> "tools"
                        displayedGuide == VideoGuideStep.REVIEW -> "gallery"
                        else -> "manual"
                    }], onSkip = { onVideoGuideStepChanged(VIDEO_GUIDE_STEPS) },
                        onNext = { onVideoGuideStepChanged(displayedGuide.ordinal + 1) })
                }
                val visibleCameraGuide = cameraGuide.takeIf { hasCameraPermission && !startupLoading && !lensSwitching &&
                    !captureBusy && (!actionsVisible || cameraGuide == CameraGuideStep.TOP_TOOLS) &&
                    (!advancedSpektraVisible || cameraGuide in setOf(CameraGuideStep.TOP_TOOLS, CameraGuideStep.SAVE_PROFILE)) &&
                    (activeCameraParameter == null || cameraGuide in setOf(CameraGuideStep.MANUAL_CONTROLS, CameraGuideStep.FOCUS_METERING)) &&
                    !settingsVisible && !compositionToolsOpen }?.let { it to (it == CameraGuideStep.TOP_TOOLS && actionsVisible) }
                LaunchedEffect(visibleCameraGuide != null) { if (visibleCameraGuide != null) onGuideShown("camera") }
                GuideTransition(visibleCameraGuide) { (displayedGuide, displayedMenuOpen) ->
                    CameraGuideOverlay(
                        step = displayedGuide,
                        dockHeight = drawnDockHeight,
                        captureLift = captureLift,
                        actionsHeight = actionsHeight,
                        targetBounds = guideTargets[when (displayedGuide) {
                            CameraGuideStep.REORDER_CARDS -> "reorder"
                            CameraGuideStep.EXPOSURE -> "ev"
                            CameraGuideStep.AUTO_EXPOSURE -> "settings"
                            CameraGuideStep.AE_BALANCE -> if (cameraControls.customAe) "aeBalance" else ""
                            CameraGuideStep.SHADOWS -> "shadows"
                            CameraGuideStep.HIGHLIGHTS -> "hc"
                            CameraGuideStep.MANUAL_CONTROLS, CameraGuideStep.FOCUS_METERING -> "manual"
                            CameraGuideStep.TOP_TOOLS -> if (displayedMenuOpen) "quickMenu" else "tools"
                            CameraGuideStep.CREATE_PROFILE -> if (spektraVisible) "custom" else "menu"
                            CameraGuideStep.SAVE_PROFILE -> "save"
                            else -> ""
                        }]?.translate(-guideOrigin),
                        menuOpen = displayedMenuOpen,
                        originInRoot = guideOrigin,
                        onSkip = {
                            onProcessingGuideStepChanged(CAMERA_PROCESSING_GUIDE_STEPS)
                            onGuideStepChanged(CAMERA_GUIDE_STEPS)
                        },
                        onNext = {
                            when (displayedGuide) {
                                CameraGuideStep.OPEN_CONTROLS -> setSpektraVisible(true)
                                CameraGuideStep.CLOSE_CONTROLS -> setSpektraVisible(false)
                                CameraGuideStep.CREATE_PROFILE -> {
                                    spektraRepository.clearProfileSelection()
                                    openProfileEditor()
                                }
                                else -> onGuideStepChanged(displayedGuide.ordinal + 1)
                            }
                        },
                    )
                }
                val visibleProcessingGuide = processingGuideStep.takeIf { processingGuideActive && it in setOf(0, 3) && hasCameraPermission &&
                    !startupLoading && !lensSwitching && !captureBusy && !settingsVisible &&
                    !actionsVisible && !spektraVisible && activeCameraParameter == null }
                GuideTransition(visibleProcessingGuide) { displayedGuide ->
                    CameraProcessingGuide(displayedGuide, guideTargets[if (displayedGuide == 0) "settings" else "gallery"],
                        onSkip = { onProcessingGuideStepChanged(CAMERA_PROCESSING_GUIDE_STEPS) },
                        onNext = {
                            if (displayedGuide == CAMERA_PROCESSING_GUIDE_STEPS - 1) openGalleryGuide()
                            else onProcessingGuideStepChanged(displayedGuide + 1)
                        })
                }
            }
            }
            }
        }
    }
}

private fun manualCameraCardHeight(fontScale: Float) = 56.dp * fontScale + 24.dp * (fontScale - 1f).coerceAtLeast(0f)

/** Corner rounding and side margin of the viewfinder with the rounded viewfinder setting on. */
private val ROUNDED_VIEWFINDER_RADIUS = 14.dp
private val ROUNDED_VIEWFINDER_MARGIN = 8.dp

/** Fine steps per step of the ISO and shutter sliders when sliding on the value, and the slide each one takes. */
private const val FINE_SWIPE_STEPS = 3
private val FINE_SWIPE_STEP_DP = 5.dp

/** Sliding on the tint value moves it one unit at a time across the whole tint range. */
private val TINT_SWIPE_RANGE = -150..150
private val TINT_SWIPE_STEP_DP = 3.dp

/** Sliding on the white balance value moves it in steps of 10 K from 2000 K to 10000 K. */
private const val WB_SWIPE_STEP = 10
private val WB_SWIPE_STEP_DP = 2.dp

/** The phone's row of values, left to right: EV, ISO, S, F, WB, TINT, BAL (with the app's own exposure), SH and HC. */
private fun phoneManualValues(
    controls: CameraControlState,
    shutterWarningThresholdNs: Long,
    manualOnly: Boolean,
    aeBalance: Float,
    aeBalanceSupported: Boolean,
    shadows: Float,
    highlights: Float,
    onExposureCompensationChanged: (Int) -> Boolean,
    onAutoExposure: () -> Boolean,
    onIsoPriority: () -> Boolean,
    onShutterPriority: () -> Boolean,
    onAutoFocus: () -> Boolean,
    onAutoWhiteBalance: () -> Boolean,
    onAeBalance: (Float) -> Unit,
    onShadows: (Float) -> Unit,
    onHighlights: (Float) -> Unit,
    onIsoChanged: (Int) -> Boolean,
    onExposureTimeChanged: (Long) -> Boolean,
    onFocusDistanceChanged: (Float) -> Boolean,
    onWhiteBalanceTemperatureChanged: (Int) -> Boolean,
    onWhiteBalanceTintChanged: (Int) -> Boolean,
    onFocusSliding: (Boolean) -> Unit,
): List<ManualValue> {
    fun signed(value: Float, text: String) = when {
        value > 0f -> "+$text"
        value < 0f -> "-$text"
        else -> text
    }
    val ev = controls.exposureCompensation * controls.exposureCompensationStepEv
    val evText = formatEv(abs(ev))
    val canLock = !manualOnly && controls.customAe
    fun exposureValue(parameter: CameraParameter, label: String, value: String, auto: Boolean, slow: Boolean = false,
        digitalGain: Boolean = false, swipe: ManualSwipe? = null): ManualValue {
        val priority = controls.isPriorityLocked(parameter)
        val (mode, modeColor) = manualValueMode(auto, priority)
        // A value set by hand stays lime while its slider is closed. A priority lock is blue instead, and an ISO with
        // digital gain is amber.
        return ManualValue(parameter, label, value, mode = mode, modeColor = modeColor,
            valueColor = when {
                slow -> CameraColors.SlowShutter
                digitalGain -> CameraColors.DigitalGain
                priority -> CameraColors.ExposurePriority
                !auto -> CameraColors.Accent
                else -> CameraColors.Text
            },
            labelColor = if (priority) CameraColors.ExposurePriority else if (!auto) CameraColors.Accent else null,
            digitalGain = digitalGain, keepValueColor = digitalGain,
            enabled = controls.manualExposureSupported || auto,
            swipe = swipe.takeIf { controls.manualExposureSupported },
            reset = if (!manualOnly && !auto) ({ onAutoExposure(); Unit }) else null,
            resetDescription = "Return to Auto",
            onLongClick = if (canLock) ({ if (parameter == CameraParameter.ISO) onIsoPriority() else onShutterPriority(); Unit }) else null,
            longClickLabel = if (canLock) AppLanguage.format("Toggle {label} priority lock", mapOf("label" to label)) else null)
    }
    val focusText = when {
        controls.autoFocus -> "AF"
        FocusScale.isInfinity(controls.focusDistance) -> "∞"
        else -> String.format(Locale.ROOT, "%.2fm", 1f / controls.focusDistance)
    }
    val kelvin = controls.whiteBalanceTemperatureKelvin
    val balance = com.unspektrawesome.camera.exposure.AeBalance.normalize(aeBalance)
    val shadowPercent = (shadows * 100f).roundToInt()
    val highlightPercent = (highlights * 100f).roundToInt()
    // In auto the tint is not shown, so the value does not jump around while the camera adjusts it.
    val tintAuto = controls.autoWhiteBalance || controls.whiteBalanceTint == null
    return listOfNotNull(
        ManualValue(CameraParameter.EV, "EV", signed(ev, evText), signed(ev, evText), evValueColor(ev), keepValueColor = true,
            swipe = ManualSwipe(controls.exposureCompensation,
                controls.exposureCompensationMin..controls.exposureCompensationMax,
                // The camera's own EV step is the finest it accepts, so each step takes a longer slide instead.
                stepDp = 9.dp,
                onIndex = { onExposureCompensationChanged(it) }) { index ->
                val value = index * controls.exposureCompensationStepEv
                signed(value, formatEv(abs(value))) to evValueColor(value)
            },
            enabled = controls.autoExposure && controls.exposureCompensationMin < controls.exposureCompensationMax,
            reset = if (controls.exposureCompensation != 0) ({ onExposureCompensationChanged(0); Unit }) else null,
            resetDescription = "Reset to 0"),
        exposureValue(CameraParameter.ISO, "ISO", "${controls.extendedIso}", controls.isoAuto, digitalGain = controls.digitalGainEv > 0f,
            // Sliding moves in ninths of a stop, three steps between the slider's third-stop marks.
            swipe = ExposureRulerScale(controls.isoStops().map(Int::toLong)).let { scale ->
                ManualSwipe((scale.position(controls.extendedIso.toLong()) * FINE_SWIPE_STEPS).roundToInt(),
                    0..scale.stops.lastIndex * FINE_SWIPE_STEPS, stepDp = FINE_SWIPE_STEP_DP,
                    onIndex = { onIsoChanged(scale.value(it.toFloat() / FINE_SWIPE_STEPS).toInt()) }) {
                    val iso = scale.value(it.toFloat() / FINE_SWIPE_STEPS).toInt()
                    controls.isoLabel(iso) to if (controls.usesDigitalGain(iso)) CameraColors.DigitalGain else CameraColors.Accent
                }
            }),
        exposureValue(CameraParameter.SHUTTER, "S", formatFineShutter(controls.selectedExposureTimeNs), controls.shutterAuto,
            slow = controls.selectedExposureTimeNs > shutterWarningThresholdNs,
            swipe = ExposureRulerScale(shutterStops(controls.exposureTimeMinNs, controls.exposureTimeMaxNs)
                .map(ShutterStop::nanoseconds)).let { scale ->
                ManualSwipe((scale.position(controls.selectedExposureTimeNs) * FINE_SWIPE_STEPS).roundToInt(),
                    0..scale.stops.lastIndex * FINE_SWIPE_STEPS, stepDp = FINE_SWIPE_STEP_DP,
                    onIndex = { onExposureTimeChanged(scale.shutterValue(it.toFloat() / FINE_SWIPE_STEPS)) }) {
                    val nanoseconds = scale.shutterValue(it.toFloat() / FINE_SWIPE_STEPS)
                    formatFineShutter(nanoseconds) to
                        (if (nanoseconds > shutterWarningThresholdNs) CameraColors.SlowShutter else CameraColors.Accent)
                }
            }),
        ManualValue(CameraParameter.FOCUS, "F", focusText,
            mode = manualValueMode(controls.autoFocus).first, modeColor = manualValueMode(controls.autoFocus).second,
            valueColor = if (controls.autoFocus) CameraColors.Text else CameraColors.Accent,
            labelColor = if (controls.autoFocus) null else CameraColors.Accent,
            enabled = controls.manualFocusSupported || controls.autoFocus,
            swipe = if (!controls.manualFocusSupported) null else ManualSwipe(
                (FocusScale.position(controls.focusDistance, controls.minimumFocusDistance) * 100f).roundToInt().coerceIn(0, 100),
                0..100, onIndex = { onFocusDistanceChanged(FocusScale.distance(it / 100f, controls.minimumFocusDistance)) },
                onSliding = onFocusSliding) {
                val diopters = FocusScale.distance(it / 100f, controls.minimumFocusDistance)
                (if (FocusScale.isInfinity(diopters)) "∞" else String.format(Locale.ROOT, "%.2fm", 1f / diopters)) to
                    CameraColors.Accent
            },
            reset = if (!manualOnly && !controls.autoFocus) ({ onAutoFocus(); Unit }) else null,
            resetDescription = "Return to Auto"),
        ManualValue(CameraParameter.WHITE_BALANCE, "WB", if (controls.autoWhiteBalance || kelvin == null) "AWB" else "${kelvin}K",
            mode = manualValueMode(controls.autoWhiteBalance).first, modeColor = manualValueMode(controls.autoWhiteBalance).second,
            valueColor = if (!controls.autoWhiteBalance && kelvin != null) CameraColors.Accent else CameraColors.Text,
            labelColor = if (!controls.autoWhiteBalance && kelvin != null) CameraColors.Accent else null,
            enabled = controls.manualWhiteBalanceSupported || controls.autoWhiteBalance,
            swipe = if (!controls.manualWhiteBalanceSupported) null else ManualSwipe(
                (((kelvin ?: 5000) - 2000) / WB_SWIPE_STEP).coerceIn(0, 8000 / WB_SWIPE_STEP), 0..8000 / WB_SWIPE_STEP,
                stepDp = WB_SWIPE_STEP_DP,
                onIndex = { onWhiteBalanceTemperatureChanged(2000 + it * WB_SWIPE_STEP) }) {
                val kelvin = 2000 + it * WB_SWIPE_STEP
                "${kelvin}K" to CameraColors.whiteBalanceColor((kelvin - 2000) / 8000f)
            },
            reset = if (!manualOnly && !controls.autoWhiteBalance) ({ onAutoWhiteBalance(); Unit }) else null,
            resetDescription = "Return to Auto"),
        // Tint follows the camera's automatic white balance until either it or the temperature is set by hand.
        (if (tintAuto) "AT" else formatTint(controls.whiteBalanceTint ?: 0)).let { text ->
            ManualValue(CameraParameter.TINT, "TINT", text, if (tintAuto) "Auto" else text,
                if (tintAuto) CameraColors.Text else tintColor(controls.whiteBalanceTint ?: 0), keepValueColor = !tintAuto,
                mode = manualValueMode(controls.autoWhiteBalance).first, modeColor = manualValueMode(controls.autoWhiteBalance).second,
                labelColor = if (!controls.autoWhiteBalance) CameraColors.Accent else null,
                enabled = controls.manualWhiteBalanceSupported || controls.autoWhiteBalance,
                swipe = if (!controls.manualWhiteBalanceSupported) null else ManualSwipe(
                    (controls.whiteBalanceTint ?: 0).coerceIn(TINT_SWIPE_RANGE), TINT_SWIPE_RANGE,
                    stepDp = TINT_SWIPE_STEP_DP,
                    onIndex = { onWhiteBalanceTintChanged(it) }) {
                    formatTint(it) to tintColor(it)
                },
                reset = if (!manualOnly && !controls.autoWhiteBalance) ({ onAutoWhiteBalance(); Unit }) else null,
                resetDescription = "Return to Auto")
        },
        if (controls.customAe) formatEv(abs(balance)).let { text ->
            ManualValue(CameraParameter.AE_BALANCE, "BAL", text, signed(balance, text), evValueColor(balance), keepValueColor = true,
                swipe = ManualSwipe((balance * 10f).roundToInt(), -30..30, onIndex = { onAeBalance(it / 10f) }) {
                    formatEv(abs(it / 10f)) to evValueColor(it.toFloat())
                },
                enabled = aeBalanceSupported,
                reset = if (balance != 0f) ({ onAeBalance(0f) }) else null, resetDescription = "Reset to 0")
        } else null,
        ManualValue(CameraParameter.SHADOWS, "SH", "$shadowPercent", valueColor = signedValueColor(shadowPercent.toFloat()),
            swipe = ManualSwipe((shadows * 20f).roundToInt().coerceIn(0, 20), 0..20, onIndex = { onShadows(it / 20f) }) {
                "${it * 5}" to signedValueColor(it.toFloat())
            },
            reset = if (shadowPercent != 0) ({ onShadows(0f) }) else null, resetDescription = "Reset to 0"),
        "${abs(highlightPercent)}".let { text ->
            ManualValue(CameraParameter.HIGHLIGHTS, "HC", signed(highlightPercent.toFloat(), text),
                signed(highlightPercent.toFloat(), text), evValueColor(highlightPercent.toFloat()), keepValueColor = true,
                swipe = ManualSwipe((highlights * 20f).roundToInt().coerceIn(-20, 20), -20..20, onIndex = { onHighlights(it / 20f) }) {
                    signed(it.toFloat(), "${abs(it * 5)}") to evValueColor(it.toFloat())
                },
                reset = if (highlightPercent != 0) ({ onHighlights(0f) }) else null, resetDescription = "Reset to 0")
        },
    )
}

@Composable
private fun ManualCameraPanel(
    active: CameraParameter?,
    controls: CameraControlState,
    onSelect: (CameraParameter) -> Unit,
    onIsoPriority: () -> Boolean,
    onShutterPriority: () -> Boolean,
    onAutoFocus: () -> Boolean,
    onAutoWhiteBalance: () -> Boolean,
    shutterWarningThresholdNs: Long,
    sliderExpansion: Float,
    sliderHeight: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    overlayFraction: Float = 0f,
    manualOnly: Boolean = false,
    enabled: Boolean = true,
    compactValues: List<ManualValue>? = null,
    onClose: () -> Unit = {},
    slider: @Composable () -> Unit,
) {
    val choices = listOf(CameraParameter.ISO to "ISO", CameraParameter.SHUTTER to "SHUTTER", CameraParameter.FOCUS to "FOCUS",
        CameraParameter.WHITE_BALANCE to "WB", CameraParameter.TINT to "TINT")
    val rotation = LocalCameraRotation.current
    val sideways = abs(rotation) == 90f
    val cardFontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
    val controlBackground = LocalCameraControlBackground.current
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (compactValues != null) 10.dp else 12.dp)) {
        if (compactValues != null) ManualValueRow(compactValues, active, onSelect, onClose,
            Modifier.padding(top = 6.dp), enabled = enabled)
        else BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            // One row of narrower cards; only very narrow space or large text splits them.
            val columns = if (maxWidth / choices.size < 64.dp * LocalDensity.current.fontScale) (choices.size + 1) / 2 else choices.size
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.chunked(columns).forEach { group ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        group.forEach { (parameter, label) ->
                            val locked = controls.customAe && when (parameter) {
                                CameraParameter.ISO -> controls.exposureMode.isoLocked
                                CameraParameter.SHUTTER -> controls.exposureMode.shutterLocked
                                else -> false
                            }
                            val canLock = !manualOnly && controls.customAe && (parameter == CameraParameter.ISO || parameter == CameraParameter.SHUTTER)
                            val canResetFocus = !manualOnly && controls.manualFocusSupported && parameter == CameraParameter.FOCUS && active != CameraParameter.FOCUS
                            val whiteBalance = parameter == CameraParameter.WHITE_BALANCE || parameter == CameraParameter.TINT
                            val manualWb = whiteBalance && !controls.autoWhiteBalance
                            val canResetWb = !manualOnly && controls.manualWhiteBalanceSupported && whiteBalance && active != parameter
                            val slowShutter = parameter == CameraParameter.SHUTTER && controls.selectedExposureTimeNs > shutterWarningThresholdNs
                            val priorityLocked = controls.isPriorityLocked(parameter)
                            val digitalGain = parameter == CameraParameter.ISO && controls.digitalGainEv > 0f
                            val selectionColor = when {
                                digitalGain -> CameraColors.DigitalGain
                                manualWb && parameter == CameraParameter.TINT -> tintColor(controls.whiteBalanceTint ?: 0)
                                    .takeIf { it != CameraColors.Text } ?: Accent
                                manualWb -> CameraColors.whiteBalanceColor(((controls.whiteBalanceTemperatureKelvin ?: 6000) - 2000) / 8000f)
                                priorityLocked -> CameraColors.ExposurePriority
                                else -> Accent
                            }
                            Box(Modifier.weight(1f).height(manualCameraCardHeight(cardFontScale))
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active != null) CameraColors.MenuCard.copy(alpha = 1f - overlayFraction * .3f)
                                    else controlBackground.copy(alpha = controlBackground.alpha * overlayFraction))
                                .border(1.dp, if (active == parameter || locked || manualWb) selectionColor else
                                    CameraColors.MenuBorder.copy(alpha = if (active != null) 1f else overlayFraction), RoundedCornerShape(12.dp))
                                .combinedClickable(enabled = enabled, role = Role.Tab, onClick = { onSelect(parameter) },
                                    onLongClickLabel = when {
                                        canLock -> AppLanguage.format("Toggle {label} priority lock", mapOf("label" to (label)))
                                        canResetFocus -> AppLanguage.text("Reset focus to Auto")
                                        canResetWb -> AppLanguage.text("Reset white balance to Auto")
                                        else -> null
                                    },
                                    onLongClick = when {
                                        canLock -> ({ if (parameter == CameraParameter.ISO) onIsoPriority() else onShutterPriority(); Unit })
                                        canResetFocus -> ({ onAutoFocus(); Unit })
                                        canResetWb -> ({ onAutoWhiteBalance(); Unit })
                                        else -> null
                                    })
                                .testTag("Camera $label control")
                                .languageSemantics { language ->
                                    selected = active == parameter || locked
                                    if (canLock) stateDescription = language.text(
                                        if (priorityLocked) controls.exposureMode.label else if (locked) "Locked" else "Automatic")
                                }
                                .padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                                val value = when (parameter) {
                                    CameraParameter.ISO -> "${controls.extendedIso}"
                                    CameraParameter.SHUTTER -> "${formatFineShutter(controls.selectedExposureTimeNs)} s"
                                    CameraParameter.FOCUS -> if (controls.autoFocus) "Auto" else if (FocusScale.isInfinity(controls.focusDistance)) "Infinity" else String.format(Locale.ROOT, "%.2f m", 1f / controls.focusDistance)
                                    CameraParameter.WHITE_BALANCE -> controls.whiteBalanceTemperatureKelvin?.let { "$it K" } ?: "Auto"
                                    CameraParameter.TINT -> if (controls.autoWhiteBalance) "Auto"
                                        else controls.whiteBalanceTint?.let(::formatTint) ?: "Auto"
                                    else -> ""
                                }
                                OrientedLookPanel(sideways, rotation, Modifier.matchParentSize()) {
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center) {
                                    val labelSize = if (sideways && parameter == CameraParameter.SHUTTER) 9.sp else 10.sp
                                    Text(label, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                        color = if (slowShutter) CameraColors.SlowShutter else if (active == parameter || locked || manualWb) selectionColor else Muted,
                                        fontSize = labelSize, lineHeight = 13.sp, letterSpacing = .8.sp)
                                    Text(value, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                        color = if (slowShutter) CameraColors.SlowShutter else if (active == parameter || locked || manualWb || digitalGain) selectionColor else CameraColors.Text,
                                        fontSize = 14.sp, lineHeight = 18.sp, fontFamily = CameraTypography.Readout)
                                    if (priorityLocked) Text("Priority", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                        color = CameraColors.ExposurePriority,
                                        fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false)
                                    else if (digitalGain) Text(DigitalGainMark, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                                        color = CameraColors.DigitalGain,
                                        fontSize = 9.sp, lineHeight = 11.sp, maxLines = 1, softWrap = false)
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
        val supported = when (active) {
            CameraParameter.ISO, CameraParameter.SHUTTER -> controls.manualExposureSupported
            CameraParameter.FOCUS -> controls.manualFocusSupported
            CameraParameter.WHITE_BALANCE, CameraParameter.TINT -> controls.manualWhiteBalanceSupported
            else -> true
        }
        if (sliderExpansion > 0f) Box(Modifier.fillMaxWidth().height(sliderHeight * sliderExpansion)
            .padding(top = 4.dp).clipToBounds()
            .graphicsLayer { alpha = sliderExpansion }
            // On phones the ruler sits on its own raised panel under the values.
            .then(if (compactValues != null) Modifier.padding(top = 4.dp).paperRaised(RoundedCornerShape(14.dp), overPicture = OverPicture.CLEAR) else Modifier)
            .testTag("Manual control ruler").padding(horizontal = if (compactValues != null) 0.dp else 8.dp, vertical = 6.dp)) {
            if (supported) slider() else Text("Manual adjustment is unavailable on this lens.", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}

@Composable
private fun BoxScope.LensSwitchLoadingOverlay(visible: Boolean, coverPreview: Boolean = false, showSpinner: Boolean = true) {
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(tween(if (coverPreview) 0 else 90)),
        exit = fadeOut(tween(160)),
    ) {
        Box(
            Modifier.fillMaxSize().background(
                if (coverPreview) CameraColors.Background else Color.Black.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            if (showSpinner) LensSwitchSpinner()
        }
    }
}

@Composable
private fun LensSwitchSpinner() {
    val transition = rememberInfiniteTransition(label = "Lens switch spinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(760, easing = LinearEasing)),
        label = "Lens switch rotation",
    )
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.58f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = Color.White.copy(alpha = 0.14f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke,
            )
            drawArc(
                color = Accent,
                startAngle = rotation,
                sweepAngle = 248f,
                useCenter = false,
                style = stroke,
            )
        }
    }
}

@Composable
private fun BoxScope.ViewfinderScrims() {
    Box(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(120.dp).background(
            Brush.verticalGradient(listOf(Color(0xC9000000), Color.Transparent)),
        ),
    )
}

@Composable
private fun BoxScope.TopSpektraControl(
    active: Boolean,
    filmStock: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.align(Alignment.TopStart).padding(start = 8.dp, end = 72.dp).fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(if (active) Accent else Color(0xE8191B1A))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            "spektrafilm",
            color = if (active) Color.Black else Accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )
        Text(
            filmStock,
            color = if (active) Color(0xFF35382F) else Color.White,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
    }
}

@Composable
private fun BoxScope.TopSettingsControl(rotation: Float, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.align(Alignment.TopEnd)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(top = 4.dp, end = 8.dp),
    ) {
        Text("SET", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.animatedCameraRotation(rotation))
    }
}

@Composable
private fun BoxScope.PermissionPrompt(onRequest: () -> Unit) {
    Surface(
        modifier = Modifier.align(Alignment.Center).padding(28.dp),
        color = Glass,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Camera access is required for the RAW viewfinder", color = CameraColors.Text)
            Button(onClick = onRequest, colors = ButtonDefaults.buttonColors(containerColor = Accent)) {
                Text("Allow camera", color = CameraColors.OnAccent)
            }
        }
    }
}

@Composable
private fun LensSelector(
    cameras: List<CameraDescriptor>,
    selectedLensId: String?,
    controlRotationDegrees: Float,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animatedRotation = remember { Animatable(controlRotationDegrees) }
    LaunchedEffect(controlRotationDegrees) {
        animatedRotation.animateTo(
            targetValue = CameraOrientation.nearestEquivalentRotation(
                animatedRotation.value,
                controlRotationDegrees,
            ),
            animationSpec = tween(
                durationMillis = LENS_ROTATION_DURATION_MILLIS,
                easing = FastOutSlowInEasing,
            ),
        )
    }
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        cameras.forEach { camera ->
            val selected = camera.route.routeId == selectedLensId
            val label = lensButtonLabel(camera)
            Text(
                label,
                color = if (selected) Color.Black else Color.White,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 3.dp, vertical = 5.dp)
                    .rotate(animatedRotation.value)
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Accent else Color(0x55191B1A))
                    .clickable { onSelect(camera.route.routeId) }
                    .padding(horizontal = 13.dp, vertical = 7.dp),
            )
        }
    }
}

internal enum class CameraParameter { WHITE_BALANCE, EV, SHUTTER, ISO, FOCUS, AE_BALANCE, SHADOWS, HIGHLIGHTS, TINT }

private fun CameraControlState.isPriorityLocked(parameter: CameraParameter?): Boolean = customAe && when (parameter) {
    CameraParameter.ISO -> exposureMode == AeMode.ISO_PRIORITY
    CameraParameter.SHUTTER -> exposureMode == AeMode.SHUTTER_PRIORITY
    else -> false
}

private enum class SliderLeadingAction { AUTO, RESET, NONE }

internal data class ShutterStop(val nanoseconds: Long, val label: String)

@Composable
private fun CameraParameterPanel(
    controls: CameraControlState,
    active: CameraParameter?,
    controlRotationDegrees: Float,
    panelHeight: androidx.compose.ui.unit.Dp,
    onSelect: (CameraParameter) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(panelHeight).background(Color.Black).clipToBounds()) {
        val slotWidth = maxWidth / CameraParameter.entries.size
        val cardWidth = slotWidth * 0.66f
        val cardHeight = maxHeight * 0.82f
        val horizontalPadding = slotWidth * 0.035f
        Row(Modifier.fillMaxSize()) {
            CameraParameterCard(
                controls.whiteBalanceTemperatureKelvin?.let { "${it}K" }
                    ?: "--",
                "WB",
                active == CameraParameter.WHITE_BALANCE,
                onClick = { onSelect(CameraParameter.WHITE_BALANCE) },
                controlRotationDegrees = controlRotationDegrees,
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                horizontalPadding = horizontalPadding,
            )
            CameraParameterCard(
                formatFineShutter(controls.selectedExposureTimeNs),
                "S",
                active == CameraParameter.SHUTTER,
                { onSelect(CameraParameter.SHUTTER) },
                auto = controls.autoExposure,
                controlRotationDegrees = controlRotationDegrees,
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                horizontalPadding = horizontalPadding,
            )
            CameraParameterCard(
                controls.extendedIso.toString(),
                "ISO",
                active == CameraParameter.ISO,
                { onSelect(CameraParameter.ISO) },
                auto = controls.autoExposure,
                controlRotationDegrees = controlRotationDegrees,
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                horizontalPadding = horizontalPadding,
            )
            CameraParameterCard(
                formatEv(controls.exposureCompensation * controls.exposureCompensationStepEv),
                "EV",
                active == CameraParameter.EV,
                onClick = { onSelect(CameraParameter.EV) },
                controlRotationDegrees = controlRotationDegrees,
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                horizontalPadding = horizontalPadding,
            )
            CameraParameterCard(
                if (controls.autoFocus) "AF" else "MF",
                "F",
                active == CameraParameter.FOCUS,
                { onSelect(CameraParameter.FOCUS) },
                controlRotationDegrees = controlRotationDegrees,
                cardWidth = cardWidth,
                cardHeight = cardHeight,
                horizontalPadding = horizontalPadding,
            )
        }
    }
}

@Composable
private fun RowScope.CameraParameterCard(
    value: String,
    label: String,
    selected: Boolean,
    onClick: (() -> Unit)?,
    auto: Boolean = false,
    controlRotationDegrees: Float,
    cardWidth: androidx.compose.ui.unit.Dp,
    cardHeight: androidx.compose.ui.unit.Dp,
    horizontalPadding: androidx.compose.ui.unit.Dp,
) {
    val valueColor = Color.White
    val detailColor = Color(0xFF929292)
    val valueFontSize = 12.sp
    val labelFontSize = 9.sp
    Box(
        Modifier.weight(1f).fillMaxHeight()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .width(cardWidth)
                .height(cardHeight)
                .background(if (selected) Color(0xFF3F3F3F) else Color.Transparent, RoundedCornerShape(8.dp))
                .padding(horizontal = horizontalPadding, vertical = cardHeight * 0.04f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(cardHeight * 0.08f, Alignment.CenterVertically),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (auto) {
                    Text("A", color = Accent, fontSize = valueFontSize, lineHeight = valueFontSize)
                }
                Text(
                    value,
                    color = valueColor,
                    fontSize = valueFontSize,
                    lineHeight = valueFontSize,
                    maxLines = 1,
                    softWrap = false,
                    modifier = if (auto) Modifier.padding(start = 3.dp) else Modifier,
                )
            }
            Text(
                label,
                color = detailColor,
                fontSize = labelFontSize,
                lineHeight = labelFontSize,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
internal fun CameraParameterSlider(
    parameter: CameraParameter?,
    controls: CameraControlState,
    onExposureCompensationChanged: (Int) -> Boolean,
    onAutoExposure: () -> Boolean,
    onIsoChanged: (Int) -> Boolean,
    onExposureTimeChanged: (Long) -> Boolean,
    onAutoFocus: () -> Boolean,
    onFocusDistanceChanged: (Float) -> Boolean,
    onAutoWhiteBalance: () -> Boolean,
    onWhiteBalanceTemperatureChanged: (Int) -> Boolean,
    controlRotationDegrees: Float,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    onContentHeightChanged: ((Dp) -> Unit)? = null,
    shutterWarningThresholdNs: Long = 1_000_000_000L / 30,
    manualOnly: Boolean = false,
    compact: Boolean = false,
    aeBalance: Float = 0f,
    onAeBalance: (Float) -> Unit = {},
    shadows: Float = 0f,
    onShadows: (Float) -> Unit = {},
    highlights: Float = 0f,
    onHighlights: (Float) -> Unit = {},
    onWhiteBalanceTintChanged: (Int) -> Boolean = { false },
    wbShiftRed: Int = 0,
    wbShiftBlue: Int = 0,
    onWhiteBalanceShiftChanged: (Int, Int) -> Unit = { _, _ -> },
) {
    var showWbShift by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(parameter) { showWbShift = parameter == CameraParameter.WHITE_BALANCE }
    val selectionColor = if (controls.isPriorityLocked(parameter)) CameraColors.ExposurePriority else Accent
    val layoutLabels = remember(controls.isoMin, controls.selectableIsoMax, controls.digitalGainStartIso,
        controls.exposureTimeMinNs, controls.exposureTimeMaxNs) {
        controls.isoStops().map(controls::isoLabel) +
            shutterStops(controls.exposureTimeMinNs, controls.exposureTimeMaxNs).map(ShutterStop::label) +
            (2000..10000 step 1000).map { "${it}K" } + listOf("AF", "MF")
    }
    when (parameter) {
        CameraParameter.WHITE_BALANCE, CameraParameter.TINT -> {
            val values = WHITE_BALANCE_STOPS
            val tints = remember { (com.unspektrawesome.camera.WhiteBalanceTemperature.MIN_TINT..com.unspektrawesome.camera.WhiteBalanceTemperature.MAX_TINT).toList() }
            // White balance and tint share one ruler set-up; each button shows its own scale.
            var temperatureHeight by remember { mutableStateOf(0.dp) }
            var tintHeight by remember { mutableStateOf(0.dp) }
            Column(modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showWbShift = false }) {
                        Text("WB Controls", color = if (!showWbShift) CameraColors.Accent else CameraColors.Muted)
                    }
                    TextButton(onClick = { showWbShift = true }) {
                        Text("WB Shift", color = if (showWbShift) CameraColors.Accent else CameraColors.Muted)
                    }
                }
                LaunchedEffect(temperatureHeight, tintHeight, parameter) {
                        (if (parameter == CameraParameter.TINT) tintHeight else temperatureHeight)
                            .takeIf { it > 0.dp }?.let { onContentHeightChanged?.invoke(it + 48.dp) }
                    }
                    val temperatureRuler = @Composable { rulerModifier: Modifier ->
                        ParameterRuler(
                            layoutLabels = layoutLabels,
                            labels = values.map { "${it}K" },
                            index = controls.whiteBalanceTemperatureKelvin
                                ?.let { closestIndex(values, it) } ?: 0,
                            majorTickInterval = 50,
                            fineSteps = true,
                            leadingAction = if (manualOnly) SliderLeadingAction.NONE else SliderLeadingAction.AUTO,
                            autoActive = controls.autoWhiteBalance,
                            autoLabel = controls.whiteBalanceTemperatureKelvin
                                ?.let { "${it}K" } ?: "--",
                            focusScale = false,
                            temperatureScale = true,
                            onIndexChanged = { onWhiteBalanceTemperatureChanged(values[it]) },
                            onLeadingAction = { onAutoWhiteBalance() },
                            controlRotationDegrees = controlRotationDegrees,
                            modifier = rulerModifier,
                            vertical = vertical,
                            onContentHeightChanged = { temperatureHeight = it },
                            compact = compact,
                        )
                    }
                    val tintRuler = @Composable { rulerModifier: Modifier ->
                        ParameterRuler(
                            layoutLabels = layoutLabels,
                            labels = tints.map(::formatTint),
                            index = ((controls.whiteBalanceTint ?: 0) - tints.first()).coerceIn(tints.indices),
                            majorTickInterval = 50,
                            majorOffset = Math.floorMod(-tints.first(), 50),
                            fineSteps = true,
                            leadingAction = if (manualOnly) SliderLeadingAction.NONE else SliderLeadingAction.AUTO,
                            autoActive = controls.autoWhiteBalance,
                            autoLabel = controls.whiteBalanceTint?.let(::formatTint) ?: "--",
                            focusScale = false,
                            labelColor = { tintColor(tints[it]) },
                            onIndexChanged = { onWhiteBalanceTintChanged(tints[it]) },
                            onLeadingAction = { onAutoWhiteBalance() },
                            controlRotationDegrees = controlRotationDegrees,
                            modifier = rulerModifier,
                            vertical = vertical,
                            onContentHeightChanged = { tintHeight = it },
                            compact = compact,
                        )
                    }
                    if (parameter == CameraParameter.TINT) tintRuler(modifier) else temperatureRuler(modifier)
            }
        }
        CameraParameter.EV -> {
            val values = (controls.exposureCompensationMin..controls.exposureCompensationMax).toList()
            val step = controls.exposureCompensationStepEv
            val labels = values.map {
                if (compact) formatEv(abs(it * step)) else "${formatEv(it * step)} EV"
            }
            // The phone scale labels whole stops, coloured by direction.
            val stopsPerLabel = if (step > 0f) (1f / step).roundToInt().coerceAtLeast(1) else 4
            ParameterRuler(
                layoutLabels = layoutLabels,
                labels = labels,
                index = values.indexOf(controls.exposureCompensation).coerceAtLeast(0),
                majorTickInterval = if (compact) stopsPerLabel else 4,
                labelColor = if (compact) ({ evValueColor(values[it].toFloat()) }) else null,
                majorOffset = if (compact) Math.floorMod(-values.first(), stopsPerLabel) else 0,
                leadingAction = SliderLeadingAction.RESET,
                autoActive = false,
                focusScale = false,
                onIndexChanged = { onExposureCompensationChanged(values[it]) },
                onLeadingAction = { onExposureCompensationChanged(0) },
                controlRotationDegrees = controlRotationDegrees,
                modifier = modifier,
                vertical = vertical,
                onContentHeightChanged = onContentHeightChanged,
                compact = compact,
                momentum = true,
            )
        }
        CameraParameter.SHUTTER -> {
            val values = remember(controls.exposureTimeMinNs, controls.exposureTimeMaxNs) {
                shutterStops(controls.exposureTimeMinNs, controls.exposureTimeMaxNs)
            }
            val scale = remember(values) { ExposureRulerScale(values.map(ShutterStop::nanoseconds)) }
            ParameterRuler(
                layoutLabels = layoutLabels,
                labels = values.map(ShutterStop::label),
                index = closestIndex(values.map(ShutterStop::nanoseconds), controls.selectedExposureTimeNs),
                majorTickInterval = 4,
                leadingAction = if (manualOnly) SliderLeadingAction.NONE else SliderLeadingAction.AUTO,
                autoActive = controls.shutterAuto,
                focusScale = false,
                onIndexChanged = { onExposureTimeChanged(values[it].nanoseconds) },
                onLeadingAction = { onAutoExposure() },
                fractionalIndex = scale.position(controls.selectedExposureTimeNs),
                onPositionChanged = { onExposureTimeChanged(scale.shutterValue(it)) },
                positionLabel = { formatFineShutter(scale.shutterValue(it)) },
                positionColor = { if (scale.shutterValue(it) > shutterWarningThresholdNs) CameraColors.SlowShutter else selectionColor },
                selectionColor = selectionColor,
                controlRotationDegrees = controlRotationDegrees,
                modifier = modifier,
                vertical = vertical,
                onContentHeightChanged = onContentHeightChanged,
                compact = compact,
                momentum = true,
            )
        }
        CameraParameter.ISO -> {
            val start = controls.digitalGainStartIso
            val values = remember(controls.isoMin, controls.selectableIsoMax, start) { controls.isoStops() }
            val scale = remember(values) { ExposureRulerScale(values.map(Int::toLong)) }
            ParameterRuler(
                layoutLabels = layoutLabels,
                labels = values.map(Int::toString),
                index = closestIndex(values.map(Int::toLong), controls.extendedIso.toLong()),
                majorTickInterval = 3,
                // Full stops, both ends of the range and the start of the digital gain are labelled.
                majorAt = { it == 0 || it == values.lastIndex || isFullIsoStop(values[it]) || values[it] == start },
                // Everything beyond the sensor's share is amber.
                markColor = { if (controls.usesDigitalGain(values[it])) CameraColors.DigitalGain else null },
                endMark = "MAX",
                leadingAction = if (manualOnly) SliderLeadingAction.NONE else SliderLeadingAction.AUTO,
                autoActive = controls.isoAuto,
                focusScale = false,
                onIndexChanged = { onIsoChanged(values[it]) },
                onLeadingAction = { onAutoExposure() },
                fractionalIndex = scale.position(controls.extendedIso.toLong()),
                onPositionChanged = { onIsoChanged(scale.value(it).toInt()) },
                positionLabel = { controls.isoLabel(scale.value(it).toInt()) },
                positionColor = { if (controls.usesDigitalGain(scale.value(it).toInt())) CameraColors.DigitalGain else selectionColor },
                selectionColor = if (controls.digitalGainEv > 0f) CameraColors.DigitalGain else selectionColor,
                controlRotationDegrees = controlRotationDegrees,
                modifier = modifier,
                vertical = vertical,
                onContentHeightChanged = onContentHeightChanged,
                compact = compact,
                momentum = true,
            )
        }
        CameraParameter.FOCUS -> {
            // Marks only control the ruler's appearance; focus uses fractional positions between them.
            val marks = remember { List(201) { "" } }
            val position = FocusScale.position(controls.focusDistance, controls.minimumFocusDistance) * marks.lastIndex
            val changeFocus: (Float) -> Unit = {
                onFocusDistanceChanged(FocusScale.distance(it / marks.lastIndex, controls.minimumFocusDistance))
            }
            // Distances are only shown when the lens reports them in real units.
            val distances = controls.focusDistanceCalibration > 0
            val distanceMarks = remember(controls.minimumFocusDistance, distances) {
                if (!distances) emptyList() else FocusScale.marks(controls.minimumFocusDistance)
                    .map { (meters, at) -> at * marks.lastIndex to formatFocusDistance(meters) }
            }
            val approximate = controls.focusDistanceCalibration == 1
            ParameterRuler(
                layoutLabels = layoutLabels,
                labels = marks,
                index = position.roundToInt(),
                majorTickInterval = 20,
                leadingAction = if (manualOnly) SliderLeadingAction.NONE else SliderLeadingAction.AUTO,
                autoActive = controls.autoFocus,
                focusScale = true,
                onIndexChanged = { changeFocus(it.toFloat()) },
                onLeadingAction = { onAutoFocus() },
                fractionalIndex = position,
                onPositionChanged = changeFocus,
                scaleMarks = distanceMarks,
                positionLabel = if (!distances || controls.autoFocus) null else ({ at ->
                    val diopters = FocusScale.distance(at / marks.lastIndex, controls.minimumFocusDistance)
                    if (FocusScale.isInfinity(diopters)) "∞"
                    else (if (approximate) "≈" else "") + formatFocusDistance(1f / diopters)
                }),
                controlRotationDegrees = controlRotationDegrees,
                modifier = modifier,
                vertical = vertical,
                onContentHeightChanged = onContentHeightChanged,
                compact = compact,
                momentum = true,
            )
        }
        CameraParameter.AE_BALANCE -> {
            val values = (-30..30).toList()
            ParameterRuler(
                layoutLabels = layoutLabels,
                labels = values.map { formatEv(abs(it / 10f)) },
                index = values.indexOf((com.unspektrawesome.camera.exposure.AeBalance.normalize(aeBalance) * 10).roundToInt()).coerceAtLeast(0),
                majorTickInterval = 10,
                leadingAction = SliderLeadingAction.NONE,
                autoActive = false,
                focusScale = false,
                labelColor = { evValueColor(values[it].toFloat()) },
                onIndexChanged = { onAeBalance(values[it] / 10f) },
                onLeadingAction = {},
                controlRotationDegrees = controlRotationDegrees,
                modifier = modifier,
                vertical = vertical,
                onContentHeightChanged = onContentHeightChanged,
                compact = compact,
                momentum = true,
            )
        }
        CameraParameter.SHADOWS -> {
            val values = (0..20).toList()
            ParameterRuler(
                layoutLabels = layoutLabels,
                labels = values.map { "${it * 5}" },
                index = (shadows * 20f).roundToInt().coerceIn(0, 20),
                majorTickInterval = 4,
                leadingAction = SliderLeadingAction.NONE,
                autoActive = false,
                focusScale = false,
                labelColor = { signedValueColor(values[it].toFloat()) },
                onIndexChanged = { onShadows(values[it] / 20f) },
                onLeadingAction = {},
                controlRotationDegrees = controlRotationDegrees,
                modifier = modifier,
                vertical = vertical,
                onContentHeightChanged = onContentHeightChanged,
                compact = compact,
                momentum = true,
            )
        }
        CameraParameter.HIGHLIGHTS -> {
            val values = (-20..20).toList()
            ParameterRuler(
                layoutLabels = layoutLabels,
                labels = values.map { "${abs(it * 5)}" },
                index = ((highlights * 20f).roundToInt() + 20).coerceIn(0, 40),
                majorTickInterval = 4,
                leadingAction = SliderLeadingAction.NONE,
                autoActive = false,
                focusScale = false,
                labelColor = { evValueColor(values[it].toFloat()) },
                onIndexChanged = { onHighlights(values[it] / 20f) },
                onLeadingAction = {},
                controlRotationDegrees = controlRotationDegrees,
                modifier = modifier,
                vertical = vertical,
                onContentHeightChanged = onContentHeightChanged,
                compact = compact,
                momentum = true,
            )
        }
        null -> Unit
    }
    if (showWbShift && parameter in setOf(CameraParameter.WHITE_BALANCE, CameraParameter.TINT)) {
        WhiteBalanceShiftDialog(wbShiftRed, wbShiftBlue, onWhiteBalanceShiftChanged) { showWbShift = false }
    }
}

// Release speed that starts the scale gliding, and how quickly it slows down afterwards.
private const val MOMENTUM_MIN_SPEED_DP = 600f
private const val MOMENTUM_FRICTION = .8f

@Composable
private fun ParameterRuler(
    labels: List<String>,
    layoutLabels: List<String>,
    index: Int,
    majorTickInterval: Int,
    leadingAction: SliderLeadingAction,
    autoActive: Boolean,
    autoLabel: String? = null,
    focusScale: Boolean,
    onIndexChanged: (Int) -> Unit,
    onLeadingAction: () -> Unit,
    controlRotationDegrees: Float,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    fractionalIndex: Float? = null,
    onPositionChanged: ((Float) -> Unit)? = null,
    positionLabel: ((Float) -> String)? = null,
    positionColor: ((Float) -> Color)? = null,
    selectionColor: Color = Accent,
    temperatureScale: Boolean = false,
    // Many small steps: compact spacing, a tick every fifth step and faster travel on quick drags.
    fineSteps: Boolean = false,
    onContentHeightChanged: ((Dp) -> Unit)? = null,
    // Phone style: no panel or reset button, scale labels above the ticks and faded ends.
    compact: Boolean = false,
    labelColor: ((Int) -> Color)? = null,
    // Colors a tick together with its number, for a part of the scale that differs from the rest.
    markColor: ((Int) -> Color?)? = null,
    // Shifts which ticks are labelled, so that zero gets a label.
    majorOffset: Int = 0,
    // A quick swipe keeps the scale moving and slowing down after the finger lifts, to reach the ends faster.
    momentum: Boolean = false,
    // Picks the labelled ticks in place of [majorTickInterval].
    majorAt: ((Int) -> Boolean)? = null,
    // Extra labels at fractional positions, such as focus distances.
    scaleMarks: List<Pair<Float, String>> = emptyList(),
    // A short word after the last tick, such as MAX.
    endMark: String? = null,
) {
    if (labels.isEmpty()) return
    val leadingAction = if (compact) SliderLeadingAction.NONE else leadingAction
    val tickStride = if (focusScale || fineSteps) 5 else 1
    val animatedRotation = rememberAnimatedCameraRotation(controlRotationDegrees)
    val density = LocalDensity.current
    val view = LocalView.current
    val controlBackground = LocalCameraControlBackground.current
    // Ticks and numbers are ink on the plain band and white over the picture.
    val tickInk = controlInk(CameraColors.Text)
    val rulerMuted = controlInk(Muted)
    val flagBackdrop = if (LocalControlsOverPicture.current) CameraColors.PictureShade else CameraColors.Background
    val rulerTypeface = CameraTypography.loadNativeReadout(LocalContext.current)
    val rulerMeasurePaint = remember(rulerTypeface) { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = rulerTypeface } }
    val dragThresholdPx = with(density) { 5.dp.toPx() }
    var position by remember(labels) { mutableStateOf(fractionalIndex ?: index.toFloat()) }
    var localIndex by remember(labels) { mutableStateOf(index.coerceIn(labels.indices)) }
    var dragging by remember { mutableStateOf(false) }
    var flinging by remember { mutableStateOf(false) }
    var flingJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val flingScope = rememberCoroutineScope()
    val currentAutoActive by rememberUpdatedState(autoActive)
    val currentOnIndexChanged by rememberUpdatedState(onIndexChanged)
    val currentOnLeadingAction by rememberUpdatedState(onLeadingAction)
    val currentOnPositionChanged by rememberUpdatedState(onPositionChanged)

    LaunchedEffect(index, fractionalIndex, labels) {
        if (!dragging && !flinging) {
            localIndex = index.coerceIn(labels.indices)
            position = fractionalIndex ?: localIndex.toFloat()
        }
    }

    val activeLabel = autoLabel?.takeIf { autoActive }
        ?: positionLabel?.invoke(position)
        ?: if (focusScale) if (autoActive) "AF" else "MF" else labels[localIndex]

    BoxWithConstraints(modifier.fillMaxWidth().background(if (compact) Color.Transparent else controlBackground, RoundedCornerShape(12.dp))) {
        val selectedTextSize = with(density) { 12.sp.toPx() }
        val nearbyTextSize = with(density) { 10.sp.toPx() }
        val actionTextSize = with(density) { 10.sp.toPx() }
        val radians = Math.toRadians(animatedRotation.toDouble())
        val horizontalExtent = abs(cos(radians)).toFloat()
        val verticalExtent = abs(sin(radians)).toFloat()
        fun labelExtent(label: String, textSize: Float, rotate: Boolean = true): Offset {
            rulerMeasurePaint.textSize = textSize
            val width = rulerMeasurePaint.measureText(AppLanguage.text(label))
            val metrics = rulerMeasurePaint.fontMetrics
            val height = metrics.descent - metrics.ascent
            if (!rotate) return Offset(width, height)
            return Offset(width * horizontalExtent + height * verticalExtent,
                width * verticalExtent + height * horizontalExtent)
        }
        val actionLabel = if (leadingAction == SliderLeadingAction.AUTO) "Auto" else "Reset"
        val actionExtent = labelExtent(actionLabel, actionTextSize)
        val selectedExtent = labelExtent(activeLabel, selectedTextSize, rotate = false)
        val actionWidth = with(density) { maxOf(44.dp, actionExtent.x.toDp() + 16.dp) }
        val actionHeight = with(density) { maxOf(32.dp, actionExtent.y.toDp() + 8.dp) }
        val headerHeightPx = with(density) { selectedExtent.y + 6.dp.toPx() }
        val labelHeight = maxOf(layoutLabels.maxOf { labelExtent(it, nearbyTextSize).y }, with(density) { 12.dp.toPx() })
        val contentHeight = with(density) { if (compact) labelHeight.toDp() + 34.dp else (headerHeightPx + labelHeight).toDp() + 30.dp }
        LaunchedEffect(contentHeight, vertical) {
            if (!vertical) onContentHeightChanged?.invoke(contentHeight)
        }
        fun scaleColor(value: Float): Color = CameraColors.whiteBalanceColor(value / labels.lastIndex.coerceAtLeast(1))
        val spacingPx = with(density) {
            val available = if (vertical) maxHeight else maxWidth
            if (focusScale) (available * 0.0085f).coerceIn(3.dp, 6.dp).toPx()
            else if (fineSteps) (available * 0.016f).coerceIn(5.dp, 8.dp).toPx()
            else (available * 0.058f).coerceIn(12.dp, 24.dp).toPx()
        }
        val leadingEdgePx = with(density) {
            val available = if (vertical) maxHeight else maxWidth
            (available * 0.12f).coerceIn(42.dp, 68.dp).toPx()
        }
        val fadePx = with(density) { 28.dp.toPx() }
        Canvas(
            Modifier.fillMaxSize()
            .then(if (compact) Modifier.graphicsLayer {
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
            }.then(Modifier.drawWithContent {
                drawContent()
                val edge = (fadePx / size.width).coerceIn(0f, .4f)
                drawRect(Brush.horizontalGradient(0f to Color.Transparent, edge to Color.Black,
                    1f - edge to Color.Black, 1f to Color.Transparent),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
            }) else Modifier)
            .languageSemantics { language ->
                contentDescription = language.text("Manual adjustment")
                stateDescription = language.text(activeLabel)
                progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..labels.lastIndex.toFloat(),
                    if (fractionalIndex != null) 0 else (labels.size - 2).coerceAtLeast(0))
                setProgress { value ->
                    val next = value.roundToInt().coerceIn(labels.indices)
                    position = if (fractionalIndex != null) value.coerceIn(0f, labels.lastIndex.toFloat()) else next.toFloat()
                    localIndex = next
                    if (onPositionChanged != null) onPositionChanged(position) else onIndexChanged(next)
                    true
                }
            }
            .pointerInput(labels, spacingPx, leadingAction, vertical) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // Touching the scale stops it where it is.
                    flingJob?.cancel()
                    val leadingPressed = if (vertical && leadingAction != SliderLeadingAction.NONE) {
                        down.position.y > size.height - leadingEdgePx
                    } else false
                    val startPosition = position
                    var totalDrag = 0f
                    var moved = false
                    val velocity = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    velocity.addPosition(down.uptimeMillis, down.position)
                    dragging = !leadingPressed
                    var manualStarted = false
                    var lastMoveTime = down.uptimeMillis
                    var releaseTime = down.uptimeMillis
                    try {
                    var pressed = true
                    while (pressed) {
                        val event = awaitPointerEvent()
                        val change = event.changes.first()
                        if (change.pressed) {
                            val delta = if (vertical) change.positionChange().y else change.positionChange().x
                            totalDrag += delta
                            val wasMoved = moved
                            moved = moved || abs(totalDrag) >= dragThresholdPx
                            if (fineSteps || momentum) velocity.addPointerInputChange(change)
                            if (delta != 0f) lastMoveTime = change.uptimeMillis
                            if (!leadingPressed && moved) {
                                val previousPosition = position
                                position = (if (fineSteps) {
                                    // Slow drags move one step at a time; quick drags cover the range up to ten times faster.
                                    val speed = velocity.calculateVelocity().let { if (vertical) it.y else it.x }
                                    val speedDp = abs(speed).toDp().value / 1000f
                                    val gain = (1f + (speedDp - 0.25f) * 6f).coerceIn(1f, 10f)
                                    position - (if (wasMoved) delta else totalDrag) * gain / spacingPx
                                } else {
                                    startPosition - totalDrag / spacingPx
                                }).coerceIn(0f, labels.lastIndex.toFloat())
                                val next = position.roundToInt().coerceIn(labels.indices)
                                if (currentOnPositionChanged != null && (position != previousPosition || !manualStarted && currentAutoActive)) {
                                    currentOnPositionChanged?.invoke(position)
                                }
                                if (next != localIndex || !manualStarted && currentAutoActive) {
                                    localIndex = next
                                    if (next % tickStride == 0) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    if (currentOnPositionChanged == null) currentOnIndexChanged(next)
                                }
                                manualStarted = true
                            }
                            change.consume()
                        } else {
                            releaseTime = change.uptimeMillis
                            pressed = false
                        }
                    }
                    // Only a swipe still moving fast when the finger lifts keeps going.
                    val releaseSpeed = if (momentum && moved && !leadingPressed && releaseTime - lastMoveTime <= 40L)
                        velocity.calculateVelocity().let { if (vertical) it.y else it.x } else 0f
                    val fling = abs(releaseSpeed).toDp().value >= MOMENTUM_MIN_SPEED_DP
                    if (leadingPressed && !moved) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        currentOnLeadingAction()
                    } else if (!leadingPressed) {
                        if (!moved) {
                            val tappedPosition = if (vertical) {
                                (startPosition + (down.position.y - size.height / 2f) / spacingPx)
                            } else {
                                (startPosition + (down.position.x - (size.width + if (leadingAction == SliderLeadingAction.NONE) 0f else actionWidth.toPx()) / 2f) / spacingPx)
                            }
                                .coerceIn(0f, labels.lastIndex.toFloat())
                            val tapped = tappedPosition.roundToInt().coerceIn(labels.indices)
                            if (currentOnPositionChanged != null) {
                                position = tappedPosition
                                currentOnPositionChanged?.invoke(position)
                            } else if (tapped != localIndex || currentAutoActive) currentOnIndexChanged(tapped)
                            localIndex = tapped
                        }
                        if (fling) {
                            flinging = true
                            val lastIndex = labels.lastIndex.toFloat()
                            flingJob = flingScope.launch {
                                try {
                                    androidx.compose.animation.core.AnimationState(position, -releaseSpeed / spacingPx)
                                        .animateDecay(androidx.compose.animation.core.exponentialDecay(
                                            MOMENTUM_FRICTION, absVelocityThreshold = .5f)) {
                                            val next = value.coerceIn(0f, lastIndex)
                                            val previous = position
                                            position = next
                                            if (currentOnPositionChanged != null && next != previous) {
                                                currentOnPositionChanged?.invoke(next)
                                            }
                                            val nextIndex = next.roundToInt().coerceIn(labels.indices)
                                            if (nextIndex != localIndex) {
                                                localIndex = nextIndex
                                                if (nextIndex % tickStride == 0) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                if (currentOnPositionChanged == null) currentOnIndexChanged(nextIndex)
                                            }
                                            // Stops at either end of the scale.
                                            if (next != value) cancelAnimation()
                                        }
                                } finally {
                                    if (currentOnPositionChanged == null) position = localIndex.toFloat()
                                    flinging = false
                                }
                            }
                        } else {
                            if (currentOnPositionChanged == null) position = localIndex.toFloat()
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }
                    }
                    } finally {
                        dragging = false
                    }
                }
            },
        ) {
            if (vertical) {
                val centerY = size.height / 2f
                val tickStartX = size.width * 0.62f
                val tickEndX = size.width * 0.76f
                val minorTickStartX = size.width * 0.68f
                val labelX = size.width * 0.40f
                val actionX = size.width * 0.42f
                val actionY = size.height * 0.90f
                val actionRadius = (size.width * 0.07f).coerceIn(10.dp.toPx(), 14.dp.toPx())
                val rulerStartY = size.height * 0.08f
                val rulerEndY = size.height * 0.82f
                val first = (position - centerY / spacingPx).toInt().coerceAtLeast(0)
                val last = (position + centerY / spacingPx + 2).toInt().coerceAtMost(labels.lastIndex)

                for (i in first..last) {
                    if (i % tickStride != 0 && i != labels.lastIndex) continue
                    val y = centerY + (i - position) * spacingPx
                    if (y < rulerStartY || y > rulerEndY) continue
                    val major = i % majorTickInterval == 0 || i == 0 || i == labels.lastIndex
                    drawLine(
                        color = markColor?.invoke(i) ?: if (temperatureScale) scaleColor(i.toFloat()) else tickInk.copy(alpha = if (major) 0.68f else 0.44f),
                        start = androidx.compose.ui.geometry.Offset(if (major) tickStartX else minorTickStartX, y),
                        end = androidx.compose.ui.geometry.Offset(tickEndX, y),
                        strokeWidth = if (major) 1.1.dp.toPx() else 0.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    if (focusScale && abs(i - localIndex) > 1) {
                        if (i == 0) drawFocusFlower(labelX, y)
                        if (i == labels.lastIndex) drawFocusMountain(labelX, y, 0f)
                    } else if (!focusScale && major && abs(i - localIndex) > 1) {
                        drawRulerText(
                            labels[i],
                            labelX,
                            y,
                            markColor?.invoke(i) ?: if (temperatureScale) scaleColor(i.toFloat()) else rulerMuted,
                            (size.width * 0.055f).coerceIn(9.sp.toPx(), 11.sp.toPx()),
                        )
                    }
                }

                drawLine(
                    selectionColor,
                    androidx.compose.ui.geometry.Offset(tickStartX, centerY),
                    androidx.compose.ui.geometry.Offset(tickEndX, centerY),
                    2.4.dp.toPx(),
                    StrokeCap.Round,
                )
                drawRulerText(
                    activeLabel,
                    labelX,
                    centerY,
                    positionColor?.invoke(position) ?: if (temperatureScale) scaleColor(position) else selectionColor,
                    (size.width * 0.065f).coerceIn(11.sp.toPx(), 13.sp.toPx()),
                )

                if (leadingAction == SliderLeadingAction.NONE) return@Canvas
                if (leadingAction == SliderLeadingAction.AUTO && autoActive) {
                    drawCircle(Accent, actionRadius, androidx.compose.ui.geometry.Offset(actionX, actionY))
                } else {
                    drawCircle(
                        Accent.copy(alpha = 0.55f),
                        actionRadius,
                        androidx.compose.ui.geometry.Offset(actionX, actionY),
                        style = Stroke(1.dp.toPx()),
                    )
                }
                drawRulerAction(
                    if (leadingAction == SliderLeadingAction.AUTO) "A" else "↺",
                    actionX,
                    actionY,
                    if (leadingAction == SliderLeadingAction.AUTO && autoActive) CameraColors.OnAccent else Accent,
                    (actionRadius * 0.95f).coerceIn(10.sp.toPx(), 13.sp.toPx()),
                )
                return@Canvas
            }

            if (compact) {
                val centerX = size.width / 2f
                val labelY = labelHeight / 2f + 2.dp.toPx()
                val tickTop = labelHeight + 12.dp.toPx()
                val tickBottom = tickTop + 16.dp.toPx()
                val labelGap = 8.dp.toPx()
                val marker = positionColor?.invoke(position) ?: selectionColor
                // The current value rides on the needle in a flag; scale numbers make room for it.
                val flagExtent = labelExtent(activeLabel, nearbyTextSize)
                val flagHalfWidth = flagExtent.x / 2 + 6.dp.toPx()
                fun clearOfFlag(x: Float, halfWidth: Float) = abs(x - centerX) >= flagHalfWidth + halfWidth + 4.dp.toPx()
                fun isMajor(i: Int) = majorAt?.invoke(i)
                    // With distance marks, they are the long ticks and the regular ones stay short.
                    ?: if (focusScale && scaleMarks.isNotEmpty()) i == 0 || i == labels.lastIndex
                    else Math.floorMod(i - majorOffset, majorTickInterval) == 0
                // The scale's last number always shows, so the lens's top value is never hidden by a neighbour.
                val lastX = centerX + (labels.lastIndex - position) * spacingPx
                val lastHalfWidth = labelExtent(labels.last(), nearbyTextSize).x / 2
                val lastLabelled = !focusScale && isMajor(labels.lastIndex) && lastX <= size.width && clearOfFlag(lastX, lastHalfWidth)
                val first = (position - centerX / spacingPx).toInt().coerceAtLeast(0)
                val last = (position + centerX / spacingPx + 2).toInt().coerceAtMost(labels.lastIndex)
                var previousLabelEnd = -Float.MAX_VALUE
                for (i in first..last) {
                    if (i % tickStride != 0 && i != labels.lastIndex) continue
                    val x = centerX + (i - position) * spacingPx
                    if (x < 0f || x > size.width) continue
                    val major = isMajor(i)
                    val top = if (major) tickTop else tickBottom - 7.dp.toPx()
                    drawLine(markColor?.invoke(i) ?: if (temperatureScale) scaleColor(i.toFloat()) else tickInk.copy(alpha = if (major) .72f else .38f),
                        Offset(x, top), Offset(x, tickBottom), if (major) 1.2.dp.toPx() else .9.dp.toPx(), StrokeCap.Round)
                    if (focusScale) {
                        if (clearOfFlag(x, 8.dp.toPx())) {
                            if (i == 0) drawFocusFlower(x, labelY)
                            if (i == labels.lastIndex) drawFocusMountain(x, labelY, animatedRotation)
                        }
                    } else if (major) {
                        val halfWidth = labelExtent(labels[i], nearbyTextSize).x / 2
                        val beforeLast = i == labels.lastIndex || !lastLabelled || x + halfWidth + labelGap <= lastX - lastHalfWidth
                        if (x - halfWidth >= previousLabelEnd && beforeLast && clearOfFlag(x, halfWidth)) {
                            drawRulerText(labels[i], x, labelY,
                                markColor?.invoke(i) ?: labelColor?.invoke(i) ?: if (temperatureScale) scaleColor(i.toFloat()) else rulerMuted,
                                nearbyTextSize, animatedRotation)
                            previousLabelEnd = x + halfWidth + labelGap
                        }
                    }
                }
                if (focusScale && scaleMarks.isNotEmpty()) {
                    // Distances between the near and far symbols, skipping any that would crowd their neighbours.
                    val iconHalfWidth = 9.dp.toPx()
                    val nearX = centerX - position * spacingPx
                    var markEnd = nearX + iconHalfWidth + labelGap
                    for ((at, text) in scaleMarks) {
                        val x = centerX + (at - position) * spacingPx
                        val halfWidth = labelExtent(text, nearbyTextSize).x / 2
                        if (x - halfWidth < maxOf(markEnd, 0f) || x + halfWidth > minOf(lastX - iconHalfWidth - labelGap, size.width)) continue
                        if (!clearOfFlag(x, halfWidth)) continue
                        drawLine(tickInk.copy(alpha = .72f), Offset(x, tickTop), Offset(x, tickBottom), 1.2.dp.toPx(), StrokeCap.Round)
                        drawRulerText(text, x, labelY, rulerMuted, nearbyTextSize, animatedRotation)
                        markEnd = x + halfWidth + labelGap
                    }
                }
                if (endMark != null && lastX + 4.dp.toPx() < size.width) {
                    val markSize = 8.sp.toPx()
                    val markHalfWidth = labelExtent(endMark, markSize).x / 2
                    drawRulerText(endMark, lastX + 5.dp.toPx() + markHalfWidth, (tickTop + tickBottom) / 2, rulerMuted, markSize, animatedRotation)
                }
                val flagFilled = !autoActive
                rotate(animatedRotation, Offset(centerX, labelY)) {
                    val rotatedHalfWidth = labelExtent(activeLabel, nearbyTextSize, rotate = false).x / 2 + 6.dp.toPx()
                    val rotatedHalfHeight = labelExtent(activeLabel, nearbyTextSize, rotate = false).y / 2 + 2.dp.toPx()
                    val topLeft = Offset(centerX - rotatedHalfWidth, labelY - rotatedHalfHeight)
                    val flagSize = Size(rotatedHalfWidth * 2, rotatedHalfHeight * 2)
                    val radius = CornerRadius(6.dp.toPx())
                    if (flagFilled) drawRoundRect(marker, topLeft, flagSize, radius)
                    else {
                        drawRoundRect(flagBackdrop.copy(alpha = .7f), topLeft, flagSize, radius)
                        drawRoundRect(CameraColors.MenuBorder, topLeft, flagSize, radius, style = Stroke(1.dp.toPx()))
                    }
                }
                drawRulerText(activeLabel, centerX, labelY, if (flagFilled) { if (marker == CameraColors.Accent) CameraColors.OnAccent else Color(0xFF1B1B1B) } else tickInk,
                    nearbyTextSize, animatedRotation)
                val pointer = androidx.compose.ui.graphics.Path().apply {
                    moveTo(centerX - 4.dp.toPx(), tickTop - 7.dp.toPx())
                    lineTo(centerX + 4.dp.toPx(), tickTop - 7.dp.toPx())
                    lineTo(centerX, tickTop - 2.dp.toPx())
                    close()
                }
                drawPath(pointer, marker)
                drawLine(marker, Offset(centerX, tickTop - 1.dp.toPx()), Offset(centerX, tickBottom + 2.dp.toPx()),
                    2.dp.toPx(), StrokeCap.Round)
                return@Canvas
            }
            val centerX = (size.width + if (leadingAction == SliderLeadingAction.NONE) 0f else actionWidth.toPx()) / 2f
            val inset = 12.dp.toPx()
            val rulerStartX = if (leadingAction == SliderLeadingAction.NONE) inset else actionWidth.toPx() + 8.dp.toPx()
            val rulerEndX = size.width - inset
            val labelY = headerHeightPx + 26.dp.toPx() + labelHeight / 2
            val tickCenterY = headerHeightPx + 9.dp.toPx()
            val tickHalfHeight = 6.dp.toPx()
            val tickTop = tickCenterY - tickHalfHeight
            val tickBottom = tickCenterY + tickHalfHeight
            val headerValueX = maxOf(centerX, actionWidth.toPx() + selectedExtent.x / 2 + 12.dp.toPx())
                .coerceAtMost(size.width - selectedExtent.x / 2 - inset)
            drawRoundRect(
                color = controlBackground,
                topLeft = Offset(headerValueX - selectedExtent.x / 2 - 6.dp.toPx(),
                    (headerHeightPx - selectedExtent.y) / 2 - 3.dp.toPx()),
                size = Size(selectedExtent.x + 12.dp.toPx(), selectedExtent.y + 6.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx()),
            )
            drawRoundRect(CameraColors.MenuBorder,
                topLeft = Offset(headerValueX - selectedExtent.x / 2 - 6.dp.toPx(), (headerHeightPx - selectedExtent.y) / 2 - 3.dp.toPx()),
                size = Size(selectedExtent.x + 12.dp.toPx(), selectedExtent.y + 6.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx()), style = Stroke(1.dp.toPx()))
            if (temperatureScale) {
                val gradientStops = (0..16).map { step ->
                    val fraction = step / 16f
                    val x = rulerStartX + (rulerEndX - rulerStartX) * fraction
                    fraction to scaleColor(position + (x - centerX) / spacingPx)
                }.toTypedArray()
                drawLine(Brush.horizontalGradient(*gradientStops, startX = rulerStartX, endX = rulerEndX),
                    Offset(rulerStartX, tickCenterY), Offset(rulerEndX, tickCenterY), 2.dp.toPx())
            }
            val first = (position - centerX / spacingPx).toInt().coerceAtLeast(0)
            val last = (position + centerX / spacingPx + 2).toInt().coerceAtMost(labels.lastIndex)
            var previousLabelEnd = 0f

            for (i in first..last) {
                if (i % tickStride != 0 && i != labels.lastIndex) continue
                val x = centerX + (i - position) * spacingPx
                if (x < rulerStartX || x > rulerEndX) continue
                val major = i % majorTickInterval == 0 || i == 0 || i == labels.lastIndex
                val halfHeight = if (major) tickHalfHeight else tickHalfHeight * .4f
                drawLine(
                    color = markColor?.invoke(i) ?: if (temperatureScale) scaleColor(i.toFloat())
                        else tickInk.copy(alpha = if (major) .85f else .35f),
                    start = Offset(x, tickCenterY - halfHeight),
                    end = Offset(x, tickCenterY + halfHeight),
                    strokeWidth = if (major) 1.2.dp.toPx() else .8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                if (focusScale) {
                    if (i == 0) drawFocusFlower(x, labelY)
                    if (i == labels.lastIndex) drawFocusMountain(x, labelY, animatedRotation)
                } else if (major) {
                    val halfWidth = labelExtent(labels[i], nearbyTextSize).x / 2
                    if (x - halfWidth >= previousLabelEnd && x + halfWidth <= size.width - 2.dp.toPx()) {
                        drawRulerText(labels[i], x, labelY,
                            markColor?.invoke(i) ?: if (temperatureScale) scaleColor(i.toFloat()) else rulerMuted,
                            nearbyTextSize, animatedRotation)
                        previousLabelEnd = x + halfWidth + 12.dp.toPx()
                    }
                }
            }

            drawLine(selectionColor, Offset(centerX, tickTop - 2.dp.toPx()),
                Offset(centerX, tickBottom + 2.dp.toPx()), 1.5.dp.toPx(), StrokeCap.Round)
            val pointerTop = tickBottom + 3.dp.toPx()
            val pointer = androidx.compose.ui.graphics.Path().apply {
                moveTo(centerX, pointerTop)
                lineTo(centerX - 3.dp.toPx(), pointerTop + 3.dp.toPx())
                lineTo(centerX + 3.dp.toPx(), pointerTop + 3.dp.toPx())
                close()
            }
            drawPath(pointer, selectionColor)
            drawRulerText(activeLabel, headerValueX, headerHeightPx / 2,
                positionColor?.invoke(position) ?: if (temperatureScale) scaleColor(position) else selectionColor,
                selectedTextSize)
        }
        if (!vertical && leadingAction != SliderLeadingAction.NONE) {
            val selected = leadingAction == SliderLeadingAction.AUTO && autoActive
            Box(Modifier.align(Alignment.TopStart)
                .offset(y = with(density) { headerHeightPx.toDp() + 9.dp - actionHeight / 2 })
                .size(actionWidth, actionHeight)
                .previewControlSurface(RoundedCornerShape(16.dp), selected = selected)
                .clickable(role = Role.Button) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    currentOnLeadingAction()
                }
                .testTag("Manual ruler action")
                .languageSemantics { language ->
                    contentDescription = language.text(actionLabel)
                    this.selected = selected
                }) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRulerAction(actionLabel, center.x, center.y,
                        if (selected) Accent else CameraColors.Text, actionTextSize, animatedRotation)
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRulerAction(
    text: String,
    x: Float,
    y: Float,
    color: Color,
    size: Float,
    rotationDegrees: Float = 0f,
) {
    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            textSize = size
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val bounds = android.graphics.Rect()
        val label = AppLanguage.text(text)
        paint.getTextBounds(label, 0, label.length, bounds)
        val nativeCanvas = canvas.nativeCanvas
        nativeCanvas.save()
        nativeCanvas.rotate(rotationDegrees, x, y)
        nativeCanvas.drawText(label, x - bounds.exactCenterX(), y - bounds.exactCenterY(), paint)
        nativeCanvas.restore()
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRulerText(
    text: String,
    x: Float,
    y: Float,
    color: Color,
    size: Float,
    rotationDegrees: Float = 0f,
) {
    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.toArgb()
            textSize = size
            typeface = CameraTypography.nativeReadout ?: Typeface.MONOSPACE
        }
        val bounds = android.graphics.Rect()
        val label = AppLanguage.text(text)
        paint.getTextBounds(label, 0, label.length, bounds)
        val nativeCanvas = canvas.nativeCanvas
        nativeCanvas.save()
        nativeCanvas.rotate(rotationDegrees, x, y)
        nativeCanvas.drawText(label, x - bounds.exactCenterX(), y - bounds.exactCenterY(), paint)
        nativeCanvas.restore()
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFocusFlower(x: Float, y: Float) {
    val color = Color(0xFF919191)
    val petal = 3.dp.toPx()
    drawCircle(color, 2.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
    drawCircle(color, petal, androidx.compose.ui.geometry.Offset(x - petal, y))
    drawCircle(color, petal, androidx.compose.ui.geometry.Offset(x + petal, y))
    drawCircle(color, petal, androidx.compose.ui.geometry.Offset(x, y - petal))
    drawCircle(color, petal, androidx.compose.ui.geometry.Offset(x, y + petal))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFocusMountain(
    x: Float,
    y: Float,
    rotationDegrees: Float,
) {
    drawIntoCanvas { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(145, 145, 145)
            style = Paint.Style.FILL
        }
        val path = Path().apply {
            moveTo(x - 10.dp.toPx(), y + 5.dp.toPx())
            lineTo(x - 3.dp.toPx(), y - 6.dp.toPx())
            lineTo(x + 2.dp.toPx(), y + 5.dp.toPx())
            close()
            moveTo(x - 1.dp.toPx(), y + 5.dp.toPx())
            lineTo(x + 5.dp.toPx(), y - 4.dp.toPx())
            lineTo(x + 11.dp.toPx(), y + 5.dp.toPx())
            close()
        }
        val nativeCanvas = canvas.nativeCanvas
        nativeCanvas.save()
        nativeCanvas.rotate(rotationDegrees, x, y)
        nativeCanvas.drawPath(path, paint)
        nativeCanvas.restore()
    }
}

// Third-stop ISO values, so every step on the ruler is the same exposure change across the whole range.
private val isoThirdStops = listOf(
    25, 32, 40, 50, 64, 80, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000,
    1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000, 10000, 12800, 16000, 20000,
    25600, 32000, 40000, 51200, 64000, 80000, 102400, 128000, 160000, 204800, 256000, 320000, 409600, 512000,
    640000, 819200,
)
private val isoFullStops = setOf(25, 50, 100, 200, 400, 800, 1600, 3200, 6400, 12800, 25600, 51200, 102400, 204800, 409600, 819200)

internal fun isoStops(min: Int, max: Int): List<Int> =
    (listOf(min) + isoThirdStops.filter { it in min..max } + max).distinct().sorted()

/** ISO stops that can be chosen, with digital gain continuing past the sensor's share. The start is always a stop. */
internal fun CameraControlState.isoStops(): List<Int> {
    val stops = isoStops(isoMin, selectableIsoMax)
    val start = digitalGainStartIso ?: return stops
    // A regular stop right next to the start would only crowd it.
    return (stops.filter { it == isoMin || it == selectableIsoMax || abs(it - start) > start * .1f } + start).distinct().sorted()
}

/** Whether choosing [iso] takes digital gain. */
internal fun CameraControlState.usesDigitalGain(iso: Int): Boolean = digitalGainStartIso?.let { iso > it } == true

internal fun CameraControlState.isoLabel(iso: Int): String =
    if (usesDigitalGain(iso)) listOf(iso, DigitalGainMark).joinToString(" ") else iso.toString()

internal fun isFullIsoStop(iso: Int): Boolean = iso in isoFullStops

/** A focus distance in centimeters below one meter, in meters from there on. */
internal fun formatFocusDistance(meters: Float): String = when {
    meters < .995f -> String.format(Locale.ROOT, "%d cm", (meters * 100f).roundToInt())
    meters >= 9.95f || abs(meters - meters.roundToInt()) < .05f -> String.format(Locale.ROOT, "%d m", meters.roundToInt())
    else -> String.format(Locale.ROOT, "%.1f m", meters)
}

internal fun shutterStops(min: Long, max: Long): List<ShutterStop> {
    // Third stops beyond 1/8000 for lenses that go faster; the list below keeps only what the lens offers.
    val denominators = listOf(
        128000, 100000, 80000, 64000, 50000, 40000, 32000, 25000, 20000, 16000, 12500, 10000,
        8000, 6400, 5000, 4000, 3200, 2500, 2000, 1600, 1250, 1000, 800, 640,
        500, 400, 320, 250, 200, 160, 125, 100, 80, 60, 50, 48, 40, 30, 25, 24,
        20, 15, 13, 10, 8, 6, 5, 4, 3,
    )
    val fractional = denominators.map { ShutterStop(1_000_000_000L / it, "1/$it") }
    val seconds = listOf(0.4, 0.5, 0.6, 0.8, 1.0, 1.3, 1.6, 2.0, 2.5, 3.0, 4.0,
        5.0, 6.0, 8.0, 10.0, 13.0, 15.0, 20.0, 25.0, 30.0).map {
        ShutterStop((it * 1_000_000_000L).toLong(), String.format(Locale.ROOT, "%.1f", it))
    }
    // The lens's own fastest and slowest speeds are always offered. A standard stop closer than a sixth of a stop
    // to either end is left out, so the ends do not take two nearly identical steps.
    val nearEnd = 1.12
    val standard = (fractional + seconds).filter {
        it.nanoseconds > min * nearEnd && it.nanoseconds * nearEnd < max
    }
    val available = (standard + listOf(ShutterStop(min, formatShutter(min)), ShutterStop(max, formatShutter(max))))
        .filter { it.nanoseconds in min..max }.distinctBy { it.nanoseconds }.sortedBy { it.nanoseconds }
    return if (available.isNotEmpty()) available else listOf(ShutterStop(min, formatShutter(min)))
}

// 20 K steps across the whole range; fast drags move further per finger movement.
internal val WHITE_BALANCE_STOPS: List<Int> = (2000..10000 step 20).toList()

private fun closestIndex(values: List<Long>, target: Long): Int =
    values.indices.minByOrNull { abs(values[it] - target) } ?: 0

private fun closestIndex(values: List<Int>, target: Int): Int =
    values.indices.minByOrNull { abs(values[it] - target) } ?: 0

private fun formatEv(value: Float): String = when {
    abs(value) < 0.005f -> "0"
    abs(value - value.roundToInt()) < 0.005f -> value.roundToInt().toString()
    else -> String.format(Locale.ROOT, "%.1f", value)
}

internal fun formatShutter(nanoseconds: Long): String {
    if (nanoseconds <= 0L) return "-"
    if (nanoseconds < 1_000_000_000L) return "1/${(1_000_000_000.0 / nanoseconds).roundToInt()}"
    return String.format(Locale.ROOT, "%.1f", nanoseconds / 1_000_000_000.0)
}

@Composable
private fun CaptureBar(
    onShutter: () -> Unit,
    enabled: Boolean,
    shutterSize: androidx.compose.ui.unit.Dp,
    verticalPadding: androidx.compose.ui.unit.Dp,
) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(shutterSize).languageSemantics { language ->
                contentDescription = language.text("Take photo")
                role = Role.Button
            }.border(2.dp, if (enabled) Color.White else Accent, CircleShape).padding(5.dp)
                .clip(CircleShape).background(if (enabled) Color.White else CameraColors.Surface)
                .clickable(enabled = enabled, onClick = onShutter),
        )
    }
}

@Composable
internal fun CompactDropdownField(
    label: String,
    value: String,
    detail: String?,
    expanded: Boolean,
    enabled: Boolean = true,
    onExpand: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column {
        Text(label, color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp))
                    .background(CameraColors.MenuCard)
                    .border(1.dp, CameraColors.MenuBorder, RoundedCornerShape(11.dp))
                    .clickable(enabled = enabled, onClick = onExpand)
                    .languageSemantics { language -> contentDescription = language.text(label) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(value, color = if (enabled) Color.White else Muted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    detail?.let { Text(it, color = Muted, fontSize = 8.sp, lineHeight = 12.sp) }
                }
                Text("▾", color = Accent, fontSize = 13.sp)
            }
            CompactCameraMenu(expanded, onDismiss, Modifier.width(maxWidth.coerceAtMost(320.dp)).heightIn(max = 280.dp)) {
                content()
            }
        }
    }
}

private fun sensorProfileTitle(camera: CameraDescriptor): String = buildString {
    append(lensButtonLabel(camera))
    camera.equivalentFocalLengthMm?.let {
        append(String.format(Locale.ROOT, "  %.0f mm eq", it))
    }
}

private fun lensButtonLabel(camera: CameraDescriptor): String = when (camera.facing) {
    LensFacing.FRONT -> "Front"
    LensFacing.EXTERNAL -> "External"
    else -> camera.relativeZoom?.let(::formatZoom) ?: camera.lensRole.label
}

private const val LENS_ROTATION_DURATION_MILLIS = 300

private fun sensorProfileDetail(camera: CameraDescriptor): String = buildString {
    append(camera.facing.name.lowercase().replaceFirstChar(Char::uppercase))
    camera.focalLengthMm?.let {
        append(String.format(Locale.ROOT, " · %.2f mm", it))
    }
    if (camera.sensorWidthMm != null && camera.sensorHeightMm != null) {
        append(String.format(Locale.ROOT, " · %.2f x %.2f mm sensor", camera.sensorWidthMm, camera.sensorHeightMm))
    }
}

internal fun rawOutputLabel(output: RawOutput): String = rawOutputLabel(RawStreamSelection.from(output))

internal fun rawOutputLabel(stream: RawStreamSelection): String = String.format(
    Locale.ROOT,
    "%d x %d (%s, %.2f)",
    stream.width,
    stream.height,
    stream.format.name,
    stream.width.toFloat() / stream.height,
) + if (stream.maximumResolutionMode) " · " + AppLanguage.text("Maximum resolution") else ""

internal fun outputCapabilityDetail(
    camera: CameraDescriptor,
    output: RawOutput,
    capabilities: Map<RawImportStreamKey, RawImportCapability>,
    overrides: com.unspektrawesome.settings.VendorOverrides = com.unspektrawesome.settings.VendorOverrides.NONE,
    layout: com.unspektrawesome.settings.RawLayoutOverride = com.unspektrawesome.settings.RawLayoutOverride.NONE,
    capture: com.unspektrawesome.settings.LensCaptureSettings = com.unspektrawesome.settings.LensCaptureSettings(),
    rawSession: com.unspektrawesome.camera.session.RawSessionConfiguration? = null,
): String? {
    val capability = capabilities[RawImportStreamKey.from(camera.route.routeId, output, overrides, layout, capture, rawSession)]
    return when (capability?.state) {
        RawImportCapabilityState.COMPATIBLE -> null
        RawImportCapabilityState.INCOMPATIBLE -> "Unavailable: ${capability.reason}"
        null -> null
    }
}

private fun formatZoom(value: Float): String = if (value == value.toInt().toFloat()) {
    "${value.toInt()}x"
} else {
    String.format(Locale.ROOT, "%.1fx", value)
}

private fun formatValue(value: Float, suffix: String?): String {
    val number = String.format(Locale.ROOT, "%+.2f", value)
    return if (suffix == null) number else "$number $suffix"
}

/** The app's interface size, which popups and dialogs need because their windows start at the phone's display size. */
internal val LocalAppDensity = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.ui.unit.Density?> { null }

/** Wraps the content of a popup or dialog so it uses the app's interface size like the rest of the app. */
@Composable
internal fun AppSizedWindow(content: @Composable () -> Unit) {
    val density = LocalAppDensity.current ?: LocalDensity.current
    CompositionLocalProvider(LocalDensity provides density, content = content)
}

/** Screen width and height in the app's interface size. The phone reports them in its own display size. */
@Composable
internal fun appScreenSize(): androidx.compose.ui.unit.DpSize {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val scale = LocalContext.current.resources.displayMetrics.density / LocalDensity.current.density
    return androidx.compose.ui.unit.DpSize((configuration.screenWidthDp * scale).dp, (configuration.screenHeightDp * scale).dp)
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun UnspektrawesomeTheme(rotation: Float = 0f, content: @Composable () -> Unit) {
    val backdropWindows = remember { CameraBackdropWindows() }
    val displaySize by com.unspektrawesome.settings.AppDisplaySize.state.collectAsState()
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val systemDensity = LocalDensity.current
    // The app keeps its own interface size unless Auto follows the phone's display size. Text keeps the phone's font size.
    val density = remember(displaySize, configuration, systemDensity, context) {
        if (displaySize.auto) systemDensity
        else com.unspektrawesome.settings.AppDisplaySize.standardDensity(context)
            ?.let { androidx.compose.ui.unit.Density(it * displaySize.percent / 100f, systemDensity.fontScale) } ?: systemDensity
    }
    val view = androidx.compose.ui.platform.LocalView.current
    // The window behind the app gets the Paper background, with light status and navigation bar icons.
    if (!view.isInEditMode) androidx.compose.runtime.SideEffect {
        var host = view.context
        while (host is android.content.ContextWrapper && host !is android.app.Activity) host = host.baseContext
        (host as? android.app.Activity)?.window?.let { window ->
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(CameraColors.Background.toArgb()))
            androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }
    val colors = androidx.compose.material3.darkColorScheme(
        primary = Accent, onPrimary = CameraColors.OnAccent, surface = CameraColors.Sheet,
        surfaceVariant = CameraColors.Surface, surfaceContainer = CameraColors.Surface,
        surfaceContainerHigh = CameraColors.Surface, surfaceContainerHighest = CameraColors.Surface,
        onSurface = CameraColors.Text, onSurfaceVariant = CameraColors.Muted, secondary = Accent,
        onSecondary = CameraColors.OnAccent, outline = CameraColors.Muted, background = CameraColors.Background,
        onBackground = CameraColors.Text,
    )
    MaterialTheme(
        typography = CameraTypography.Body,
        colorScheme = colors,
        content = { CompositionLocalProvider(androidx.compose.foundation.LocalIndication provides CameraPressIndication,
            androidx.compose.material3.LocalRippleConfiguration provides null, LocalCameraBackdropWindows provides backdropWindows,
            LocalCameraWindowRotation provides rotation, LocalDensity provides density, LocalAppDensity provides density) {
            com.unspektrawesome.language.LanguageRoot(content)
        } },
    )
}

// Space the top toolbar keeps free above the side control columns of a wide screen.
private val SPLIT_TOOLBAR_HEIGHT = 64.dp
/** Gap between the screen edges and the rounded viewfinder window. */
private val LOOK_SHEET_CORNER = 26.dp

/** Room at the top of the phone look drawer for its grab handle. */
private val LookSheetHandleSpace = 12.dp

/** Share of the screen height the phone profile editor sheet takes, and how far it covers the picture. */
private const val EDITOR_SHEET_FRACTION = .5344f
private val EDITOR_SHEET_OVERLAP = 20.dp
