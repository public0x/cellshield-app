package com.cellshield.app.btsdetection

/**
 * Platform-independent inputs for the first-stage cellular anomaly assessment.
 *
 * These observations are indicators only. Android's public telephony APIs do not
 * expose enough information to prove that a cell is a fake base station.
 */
internal data class CellObservation(
    val technology: String,
    val cellId: String,
    val operator: String?,
    val isRegistered: Boolean,
    val signalDbm: Int?
)

internal data class DetectionObservation(
    val simOperator: String,
    val networkOperator: String,
    val activeNetworkIs2G: Boolean,
    val cells: List<CellObservation>,
    val recentCellCounts: List<Int>
)

internal data class HeuristicAssessment(
    val riskLevel: Int,
    val isDowngrade: Boolean,
    val suspiciousCells: List<String>,
    val reasons: List<String>
)

internal object DetectionHeuristics {
    /**
     * Applies conservative rules. Roaming/operator differences, strong signal,
     * visible cell count and mixed radio technologies are informational only.
     * A 2G connection while higher-generation cells are visible is a weak
     * indicator, not proof of a forced downgrade or fake base station.
     */
    fun evaluate(observation: DetectionObservation): HeuristicAssessment {
        val reasons = mutableListOf<String>()
        var risk = 0

        if (observation.cells.isEmpty()) {
            reasons += "No cell observations available; assessment is inconclusive"
            return HeuristicAssessment(0, false, emptyList(), reasons)
        }

        val registeredCount = observation.cells.count { it.isRegistered }
        if (registeredCount == 0) {
            reasons += "No registered cell was reported; this may reflect unavailable or restricted telephony data"
        }

        if (observation.simOperator.isNotBlank() &&
            observation.networkOperator.isNotBlank() &&
            observation.simOperator != observation.networkOperator
        ) {
            reasons += "SIM and serving-network operators differ; roaming or network configuration may explain this"
        }

        val visibleOperators = observation.cells.mapNotNull { it.operator }.distinct()
        if (visibleOperators.size > 1) {
            reasons += "Cells from multiple operators are visible; this can be normal near network borders or during roaming"
        }

        val technologies = observation.cells.map { it.technology }.distinct()
        if (technologies.size > 2) {
            reasons += "Multiple radio technologies are visible; this is not suspicious by itself"
        }

        val strongSignals = observation.cells.count { (it.signalDbm ?: Int.MIN_VALUE) > -60 }
        if (strongSignals > 0) {
            reasons += "Very strong signal observed on $strongSignals cell(s); signal strength alone is not evidence of a fake base station"
        }

        val hasHigherGenerationCell = observation.cells.any {
            it.technology == "LTE" || it.technology == "NR"
        }
        if (observation.activeNetworkIs2G && hasHigherGenerationCell) {
            risk += 1
            reasons += "2G is active while LTE/5G cells are visible; this is a weak indicator and does not establish a forced downgrade"
        }

        val rapidChanges = observation.recentCellCounts
            .zipWithNext()
            .count { (previous, current) -> kotlin.math.abs(current - previous) > 2 }
        if (rapidChanges >= 2) {
            risk += 1
            reasons += "Visible cell count changed rapidly; mobility and radio conditions can also cause this"
        }

        // No cell is labelled as fake from these observations alone.
        return HeuristicAssessment(
            riskLevel = risk,
            isDowngrade = false,
            suspiciousCells = emptyList(),
            reasons = reasons
        )
    }
}
