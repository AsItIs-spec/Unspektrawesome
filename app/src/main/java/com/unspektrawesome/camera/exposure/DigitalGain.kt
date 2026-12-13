package com.unspektrawesome.camera.exposure

import com.unspektrawesome.settings.LensDigitalExposure
import kotlin.math.abs
import kotlin.math.exp

/**
 * Digital gain that continues the sensor's ISO. Each brightness reading states how many stops the sensor could not
 * deliver, with the gain already applied taken out, so the gain follows the scene and never its own result. Between
 * readings the gain moves a little on every frame instead of jumping. While the ISO is set by hand or locked, the gain
 * is part of that ISO and stays at the held value.
 */
class DigitalGainController {
    /** Gain of the current frame, in stops. */
    var ev = 0.0
        private set
    /** Whether the sensor has reached the ISO from which the gain works. */
    var open = false
        private set
    /** Whether the gain belongs to an ISO that is set by hand or locked. */
    var held = false
        private set
    private var targetEv = 0.0
    private var moving = false
    private var lastFrameNs = 0L
    private var lastReadingNs = 0L
    private var fastUntilNs = 0L
    private val recent = ArrayDeque<Pair<Long, Double>>()

    fun reset() {
        ev = 0.0
        open = false
        held = false
        targetEv = 0.0
        moving = false
        lastFrameNs = 0L
        lastReadingNs = 0L
        fastUntilNs = 0L
        recent.clear()
    }

    /** Uses exactly [gainEv] until the ISO is automatic again. */
    fun hold(gainEv: Double) {
        ev = gainEv
        held = true
        moving = false
        recent.clear()
    }

    /** Lets the gain follow the light again, starting from its present value. */
    fun release() {
        if (!held) return
        held = false
        targetEv = ev
    }

    /** Notes the ISO of a frame and returns whether its brightness matters to the gain. */
    fun reachesStart(settings: LensDigitalExposure, iso: Int?, isoLimit: Int): Boolean {
        if (!settings.enabled) return false
        if (iso != null && iso > 0) {
            // An ISO the camera cannot reach would keep the gain off for good, so the limit counts as reached.
            val start = settings.start(isoLimit)
            open = iso >= start * if (open) CLOSE_BELOW else OPEN_FROM
        }
        if (!open) {
            targetEv = 0.0
            recent.clear()
        }
        return open
    }

    /** Takes a reading of how many stops are still missing after everything the sensor can do. */
    fun observe(settings: LensDigitalExposure, missingEv: Double, timestampNs: Long) {
        if (!settings.enabled || held || !open || !missingEv.isFinite() || timestampNs <= lastReadingNs) return
        lastReadingNs = timestampNs
        recent.addLast(timestampNs to missingEv.coerceIn(0.0, settings.maxEv.toDouble()))
        while (recent.first().first < timestampNs - HISTORY_NS) recent.removeFirst()
        // The middle reading of the last moments ignores single flickering frames.
        val values = recent.map { it.second }.sorted()
        targetEv = (values[(values.size - 1) / 2] + values[values.size / 2]) * .5
    }

    /** Moves the gain toward its target for the frame taken at [timestampNs]. */
    fun advance(settings: LensDigitalExposure, timestampNs: Long): Double {
        if (!settings.enabled) {
            if (lastFrameNs != 0L || ev != 0.0) reset()
            return 0.0
        }
        if (timestampNs <= lastFrameNs) return ev
        if (held) {
            lastFrameNs = timestampNs
            return ev
        }
        val elapsed = if (lastFrameNs == 0L) 0.0 else minOf((timestampNs - lastFrameNs) * 1e-9, MAX_FRAME_SECONDS)
        if (lastFrameNs == 0L) fastUntilNs = timestampNs + FAST_NS
        lastFrameNs = timestampNs
        val target = targetEv.coerceAtMost(settings.maxEv.toDouble())
        val error = target - ev
        // Small wobble in the readings does not move the gain, but a started move runs to its end.
        if (abs(error) > START_EV || target == 0.0) moving = true
        if (!moving) return ev
        val fast = timestampNs < fastUntilNs
        val step = error * (1.0 - exp(-elapsed / if (fast) FAST_RESPONSE_SECONDS else RESPONSE_SECONDS))
        val limit = elapsed * if (fast) FAST_EV_PER_SECOND else EV_PER_SECOND
        ev += step.coerceIn(-limit, limit)
        if (abs(target - ev) < SETTLED_EV) {
            if (target == 0.0) ev = 0.0
            moving = false
        }
        return ev
    }

    private companion object {
        // Cameras report their highest ISO slightly low, and a small gap keeps the gain from switching back and forth.
        const val OPEN_FROM = .97f
        const val CLOSE_BELOW = .93f
        const val HISTORY_NS = 300_000_000L
        const val MAX_FRAME_SECONDS = .1
        const val START_EV = .04
        const val SETTLED_EV = .004
        const val RESPONSE_SECONDS = .25
        const val EV_PER_SECOND = 2.0
        // Right after the camera starts the picture settles quickly, together with the automatic ISO.
        const val FAST_NS = 1_500_000_000L
        const val FAST_RESPONSE_SECONDS = .08
        const val FAST_EV_PER_SECOND = 10.0
    }
}
