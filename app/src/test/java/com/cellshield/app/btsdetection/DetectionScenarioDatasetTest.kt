package com.cellshield.app.btsdetection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class DetectionScenarioDatasetTest {

    @Test
    fun everySyntheticScenarioMatchesItsDocumentedExpectation() {
        DetectionScenarioFixtures.all.forEach { scenario ->
            val result = DetectionHeuristics.evaluate(scenario.observation)

            assertEquals("${scenario.id}: risk", scenario.expectedRisk, result.riskLevel)
            assertTrueNoFakeClassification(scenario.id, result.suspiciousCells.size)
            assertFalse("${scenario.id}: heuristic cannot prove downgrade", result.isDowngrade)
        }
    }

    private fun assertTrueNoFakeClassification(id: String, actualLabels: Int) {
        assertEquals("$id: no fake-cell labels from synthetic observations", 0, actualLabels)
    }
}
