package com.cellshield.app.btsdetection

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CellObservationFreshnessTest {

    @Test
    fun currentObservationIsFresh() {
        assertTrue(CellObservationFreshness.isFresh(0L))
    }

    @Test
    fun observationAtMaximumAgeIsStillFresh() {
        assertTrue(
            CellObservationFreshness.isFresh(
                CellObservationFreshness.DEFAULT_MAX_AGE_MILLIS
            )
        )
    }

    @Test
    fun observationOlderThanMaximumAgeIsRejected() {
        assertFalse(
            CellObservationFreshness.isFresh(
                CellObservationFreshness.DEFAULT_MAX_AGE_MILLIS + 1L
            )
        )
    }

    @Test
    fun invalidFutureOrUnknownAgeIsRejected() {
        assertFalse(CellObservationFreshness.isFresh(-1L))
    }

    @Test
    fun customMaximumAgeIsRespected() {
        assertTrue(CellObservationFreshness.isFresh(4_000L, maxAgeMillis = 5_000L))
        assertFalse(CellObservationFreshness.isFresh(6_000L, maxAgeMillis = 5_000L))
    }
}
