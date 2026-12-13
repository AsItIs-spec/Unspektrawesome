package com.unspektrawesome.camera.session

/**
 * Asks a camera for its real highest ISO. The advertised maximum can be too low or too high, but every capture result
 * states the ISO that was applied, and how much brightening was added after the RAW image to make up the rest. The
 * first request asks for the advertised maximum and each further one doubles it, until the camera no longer follows.
 * Only the camera's own statement counts, so the scene and its brightness do not matter.
 */
class IsoLimitQuestion(private val advertisedMax: Int) {
    private var asked = 0
    private var confirmed = 0
    // Some sensor modes state ISO on a scale of their own; the first answer shows how it relates to requests.
    private var scale = 1.0

    /** Highest usable ISO in request units, or null while the camera still has to answer. */
    var limit: Int? = null
        private set

    /** ISO to request next, or null once [limit] is known. */
    fun next(): Int? {
        if (limit != null) return null
        asked = if (confirmed == 0) advertisedMax else confirmed * 2
        return asked
    }

    /** [resultIso] and [postRawBoost] as stated by the result of the last request. */
    fun answer(resultIso: Int, postRawBoost: Int?) {
        if (limit != null || asked == 0 || resultIso <= 0) return
        if (confirmed == 0) scale = resultIso.toDouble() / asked
        val stated = resultIso / scale
        val boosted = postRawBoost != null && postRawBoost > 100
        val reached = if (boosted) asked * 100.0 / postRawBoost!! else stated
        if (reached < asked * FULLY_APPLIED) {
            // The boost is a whole percentage, so the stated ISO is more exact when both agree.
            val exact = if (confirmed > 0 && stated in reached * .98..reached * 1.02) stated else reached
            limit = maxOf(confirmed, Math.round(exact).toInt(), 1)
        } else if (asked >= HIGHEST_REQUEST) {
            // A camera that repeats every request without ever reaching a limit is not stating what it applied.
            limit = advertisedMax
        } else confirmed = asked
    }

    private companion object {
        const val HIGHEST_REQUEST = 200_000
        const val FULLY_APPLIED = .98
    }
}
