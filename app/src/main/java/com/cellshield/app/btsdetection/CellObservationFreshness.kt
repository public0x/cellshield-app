package com.cellshield.app.btsdetection

/**
 * Rejects cached Android cell records that are too old to describe the current
 * radio environment. The age is measured against elapsed realtime, not wall time.
 */
internal object CellObservationFreshness {
    const val DEFAULT_MAX_AGE_MILLIS = 60_000L

    fun isFresh(
        ageMillis: Long,
        maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS
    ): Boolean {
        require(maxAgeMillis >= 0L) { "Maximum age cannot be negative" }
        return ageMillis in 0L..maxAgeMillis
    }
}
