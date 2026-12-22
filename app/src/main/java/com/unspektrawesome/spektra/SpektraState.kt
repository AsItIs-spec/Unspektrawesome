package com.unspektrawesome.spektra

/**
 * Versioned application state for the exact SpektraFilm processing parameters.
 *
 * [revisionId] belongs to application state synchronization. Film parameters are serialized into
 * the native SpektraFilm block; creative RAW WB Shift remains in the separate RAW color block.
 */
data class SpektraState(
    val revisionId: Long = INITIAL_REVISION,
    val params: SpektraFilmParams = DEFAULT_PARAMS,
) {
    init {
        require(revisionId >= INITIAL_REVISION) { "revisionId must be non-negative" }
    }

    internal fun sameProcessingAs(other: SpektraState): Boolean = params == other.params

    companion object {
        const val INITIAL_REVISION = 0L
        val DEFAULT_PARAMS = SpektraFilmParams(enabled = true)
        val DEFAULT = SpektraState()
    }
}

/** A shutter-time value object that cannot change while capture processing is in flight. */
data class SpektraCaptureSnapshot(
    val revisionId: Long,
    val state: SpektraState,
    /** Name of the custom preset selected at the shutter press, if any. */
    val profileName: String? = null,
) {
    init {
        require(revisionId == state.revisionId) { "Snapshot revision must match state revision" }
    }

    val params: SpektraFilmParams get() = state.params
}
