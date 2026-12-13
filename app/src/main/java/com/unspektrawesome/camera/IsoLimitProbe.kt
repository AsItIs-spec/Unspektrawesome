package com.unspektrawesome.camera

import android.hardware.camera2.CameraManager
import com.unspektrawesome.camera.session.*
import com.unspektrawesome.diagnostics.InternalLogRecorder
import com.unspektrawesome.preview.RawPreviewPlanSelector
import com.unspektrawesome.settings.*
import kotlinx.coroutines.*
import java.util.concurrent.Executors

/** Opens a lens profile's camera just long enough for it to state its highest ISO. */
class IsoLimitProbe(private val manager: CameraManager) {
    suspend fun ask(camera: CameraDescriptor, profile: LensProfile) {
        val preferences = LensProfiles.effective(CameraPreferences(lensProfiles = listOf(profile),
            activeLensProfileId = profile.id, rawPreviewStreams = mapOf(profile.routeId to profile.rawStream)))
        val plan = RawPreviewPlanSelector.select(camera, preferences)
        val session = Camera2RawSession(manager, camera.sensorMetadata)
        session.setExactConfiguration(plan.sessionConfiguration)
        session.setIsoLimitSource(SensorIsoLimits.source(SensorIsoMode(camera.route.routeId,
            RawStreamSelection.from(plan.acquisitionOutput), profile.vendorOverrides)))
        val done = CompletableDeferred<Unit>()
        val executor = Executors.newSingleThreadExecutor { Thread(it, "IsoLimitProbe").apply { isDaemon = true } }
        try {
            executor.execute {
                runCatching {
                    session.start(camera.route, plan.acquisitionOutput, plan.aeTargetRange, {
                        if (!session.isoLimitPending()) done.complete(Unit)
                    }, object : RawSessionListener {
                        override fun onStateChanged(state: Camera2RawSession.State) {
                            if (state == Camera2RawSession.State.ERROR) done.complete(Unit)
                        }
                        override fun onError(error: Camera2RawSession.SessionError) = Unit
                    })
                }.onFailure { done.complete(Unit) }
            }
            withTimeoutOrNull(6_000) { done.await() }
        } finally {
            done.cancel()
            withContext(NonCancellable + Dispatchers.IO) {
                try {
                    session.requestClose()
                    if (!session.awaitReleased(3_000))
                        InternalLogRecorder.warning("IsoLimit", "route=${camera.route.routeId} close_timeout")
                } finally { executor.shutdownNow() }
            }
        }
    }
}

/** Camera questions that a lens profile's settings can ask while the viewfinder is paused. */
fun interface LensCameraCheck {
    suspend operator fun invoke(camera: CameraDescriptor, profile: LensProfile): RawFrameRateReport
    /** Lets the camera state its highest ISO, which then appears in [SensorIsoLimits]. */
    suspend fun isoLimit(camera: CameraDescriptor, profile: LensProfile) = Unit
}
