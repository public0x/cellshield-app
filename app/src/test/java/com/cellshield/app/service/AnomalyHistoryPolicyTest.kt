package com.cellshield.app.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyHistoryPolicyTest {

    @Test
    fun firstObservationCanBeRecorded() {
        val policy = AnomalyHistoryPolicy(cooldownMillis = 300_000L)

        assertTrue(policy.shouldRecord(1_000L))
    }

    @Test
    fun observationInsideCooldownIsSuppressed() {
        val policy = AnomalyHistoryPolicy(cooldownMillis = 300_000L)
        policy.markRecorded(1_000L)

        assertFalse(policy.shouldRecord(299_999L))
    }

    @Test
    fun observationAtCooldownBoundaryCanBeRecorded() {
        val policy = AnomalyHistoryPolicy(cooldownMillis = 300_000L)
        policy.markRecorded(1_000L)

        assertTrue(policy.shouldRecord(301_000L))
    }

    @Test
    fun failedWriteDoesNotConsumeCooldownUntilMarked() {
        val policy = AnomalyHistoryPolicy(cooldownMillis = 300_000L)

        assertTrue(policy.shouldRecord(1_000L))
        // No markRecorded call represents a failed persistence operation.
        assertTrue(policy.shouldRecord(2_000L))
    }

    @Test
    fun clockMovingBackwardsAllowsARecordRatherThanBlockingIndefinitely() {
        val policy = AnomalyHistoryPolicy(cooldownMillis = 300_000L)
        policy.markRecorded(10_000L)

        assertTrue(policy.shouldRecord(5_000L))
    }

    @Test
    fun resetAllowsTheNextSessionToRecordImmediately() {
        val policy = AnomalyHistoryPolicy(cooldownMillis = 300_000L)
        policy.markRecorded(10_000L)
        policy.reset()

        assertTrue(policy.shouldRecord(11_000L))
    }
}
