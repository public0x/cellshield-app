package com.cellshield.app.btsdetection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetectionHeuristicsTest {

    private fun cell(
        technology: String = "LTE",
        operator: String? = "50212",
        registered: Boolean = true,
        signalDbm: Int? = -90
    ) = CellObservation(technology, "12345", operator, registered, signalDbm)

    @Test
    fun strongSignalAloneDoesNotCreateRiskOrFakeCellLabel() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation("50212", "50212", false, listOf(cell(signalDbm = -35)), listOf(1))
        )

        assertEquals(0, result.riskLevel)
        assertTrue(result.suspiciousCells.isEmpty())
        assertTrue(result.reasons.any { it.contains("signal strength alone") })
    }

    @Test
    fun operatorMismatchIsInformationalBecauseRoamingCanExplainIt() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation("50212", "50213", false, listOf(cell(operator = "50213")), listOf(1))
        )

        assertEquals(0, result.riskLevel)
        assertTrue(result.reasons.any { it.contains("roaming") })
    }

    @Test
    fun mixedRadioTechnologiesDoNotCreateRiskByThemselves() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation(
                "50212", "50212", false,
                listOf(cell("LTE"), cell("NR"), cell("WCDMA")),
                listOf(3)
            )
        )

        assertEquals(0, result.riskLevel)
        assertFalse(result.isDowngrade)
    }

    @Test
    fun visibleLteDuring2GIsOnlyAWeakIndicator() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation("50212", "50212", true, listOf(cell("LTE")), listOf(1))
        )

        assertEquals(1, result.riskLevel)
        assertFalse(result.isDowngrade)
        assertTrue(result.suspiciousCells.isEmpty())
    }

    @Test
    fun visibleLteFromDifferentOperatorDoesNotCountAsDowngradeIndicator() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation(
                "50212", "50212", true,
                listOf(cell("LTE", operator = "50213")),
                listOf(1)
            )
        )

        assertEquals(0, result.riskLevel)
        assertTrue(result.reasons.any { it.contains("operator identity") })
        assertTrue(result.suspiciousCells.isEmpty())
    }

    @Test
    fun missingHigherGenerationCellOperatorDoesNotCountAsDowngradeIndicator() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation(
                "50212", "50212", true,
                listOf(cell("LTE", operator = null)),
                listOf(1)
            )
        )

        assertEquals(0, result.riskLevel)
        assertTrue(result.reasons.any { it.contains("operator identity") })
        assertFalse(result.isDowngrade)
    }

    @Test
    fun missingCellDataIsInconclusiveNotSafeOrThreatened() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation("50212", "50212", false, emptyList(), emptyList())
        )

        assertEquals(0, result.riskLevel)
        assertTrue(result.reasons.any { it.contains("inconclusive") })
    }

    @Test
    fun rapidCellCountChangesAreOnlyAWeakIndicator() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation("50212", "50212", false, listOf(cell()), listOf(1, 5, 1))
        )

        assertEquals(1, result.riskLevel)
        assertFalse(result.isDowngrade)
    }

    @Test
    fun unavailableSentinelSignalIsNotTreatedAsVeryStrong() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation("50212", "50212", false, listOf(cell(signalDbm = Int.MAX_VALUE)), listOf(1))
        )
        assertEquals(0, result.riskLevel)
        assertFalse(result.reasons.any { it.contains("Very strong signal") })
    }

    @Test
    fun invalidCellRecordsDoNotCreateAnAssessment() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation(
                "50212", "50212", false,
                listOf(cell(technology = "UNKNOWN"), cell().copy(cellId = "unknown")),
                listOf(1)
            )
        )
        assertEquals(0, result.riskLevel)
        assertTrue(result.reasons.any { it.contains("inconclusive") })
        assertTrue(result.suspiciousCells.isEmpty())
    }

    @Test
    fun repeatedWeakIndicatorsRemainCappedAndNeverLabelCells() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation(
                "50212", "50212", true,
                listOf(cell("LTE"), cell("GSM")),
                listOf(1, 5, 1, 5, 1, 5)
            )
        )
        assertEquals(2, result.riskLevel)
        assertFalse(result.isDowngrade)
        assertTrue(result.suspiciousCells.isEmpty())
    }

    @Test
    fun androidUnavailableAndOutOfRangeCellIdsAreRejected() {
        assertFalse(DetectionHeuristics.isUsableCellIdentity("LTE", "-1"))
        assertFalse(DetectionHeuristics.isUsableCellIdentity("LTE", "2147483647"))
        assertFalse(DetectionHeuristics.isUsableCellIdentity("GSM", "65536"))
        assertFalse(DetectionHeuristics.isUsableCellIdentity("NR", "68719476736"))
        assertFalse(DetectionHeuristics.isUsableCellIdentity("UNKNOWN", "123"))
    }

    @Test
    fun validMaximumWidthCellIdsAreAccepted() {
        assertTrue(DetectionHeuristics.isUsableCellIdentity("GSM", "65535"))
        assertTrue(DetectionHeuristics.isUsableCellIdentity("LTE", "268435455"))
        assertTrue(DetectionHeuristics.isUsableCellIdentity("WCDMA", "268435455"))
        assertTrue(DetectionHeuristics.isUsableCellIdentity("NR", "68719476735"))
    }

    @Test
    fun recordsWithNumericSentinelIdsAreInconclusive() {
        val result = DetectionHeuristics.evaluate(
            DetectionObservation(
                "50212", "50212", false,
                listOf(cell().copy(cellId = "-1"), cell().copy(cellId = "2147483647")),
                listOf(2)
            )
        )
        assertEquals(0, result.riskLevel)
        assertTrue(result.reasons.any { it.contains("inconclusive") })
    }
}
