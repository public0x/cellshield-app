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
    private val supportedTechnologies = setOf("GSM", "WCDMA", "LTE", "NR")

    /**
     * Conservative first-stage assessment. The score is an anomaly indicator
     * (0..2), not a probability or a threat-confidence score.
     *
     * Roaming, signal strength, radio coexistence, and changing neighbour-cell
     * counts are not independently reliable evidence of a fake base station.
     */
    fun evaluate(observation: DetectionObservation): HeuristicAssessment {
        val reasons = mutableListOf<String>()
        var risk = 0

        val cells = observation.cells.filter { cell ->
            isUsableCellIdentity(cell.technology, cell.cellId)
        }

        if (cells.isEmpty()) {
            reasons += "No usable cell observations available; assessment is inconclusive"
            return HeuristicAssessment(0, false, emptyList(), reasons)
        }

        if (cells.none { it.isRegistered }) {
            reasons += "No registered cell was reported; Android may restrict or omit serving-cell details"
        }

        val sim = observation.simOperator.filter(Char::isDigit)
        val serving = observation.networkOperator.filter(Char::isDigit)
        if (sim.length in 5..6 && serving.length in 5..6 && sim != serving) {
            reasons += "SIM and serving-network operators differ; roaming or network configuration may explain this"
        }

        val visibleOperators = cells.mapNotNull { it.operator }
            .map { it.filter(Char::isDigit) }
            .filter { it.length in 5..6 }
            .distinct()
        if (visibleOperators.size > 1) {
            reasons += "Cells from multiple operators are visible; this can be normal near network borders or during roaming"
        }

        val technologies = cells.map { it.technology.uppercase() }.distinct()
        if (technologies.size > 2) {
            reasons += "Multiple radio technologies are visible; coexistence is not suspicious by itself"
        }

        // Treat only plausible received-power values as measurements. Android
        // uses sentinel values such as Int.MAX_VALUE for unavailable NR metrics.
        val validSignals = cells.mapNotNull { cell ->
            cell.signalDbm?.takeIf { it in -160..-1 }
        }
        val veryStrongSignals = validSignals.count { it > -60 }
        if (veryStrongSignals > 0) {
            reasons += "Very strong signal observed on $veryStrongSignals cell(s); signal strength alone is not evidence of a fake base station"
        }

        // Only compare against higher-generation cells whose PLMN matches the
        // currently registered network. A nearby cell from another operator
        // does not establish that this device could have stayed on that network.
        // If Android omits either operator identity, keep the assessment neutral.
        val servingOperator = observation.networkOperator
            .filter(Char::isDigit)
            .takeIf { it.length in 5..6 }
        val hasSameOperatorHigherGenerationCell = servingOperator != null && cells.any { cell ->
            val isHigherGeneration = cell.technology.equals("LTE", ignoreCase = true) ||
                cell.technology.equals("NR", ignoreCase = true)
            val cellOperator = cell.operator?.filter(Char::isDigit)
            isHigherGeneration && cellOperator == servingOperator
        }
        val hasAnyHigherGenerationCell = cells.any {
            it.technology.equals("LTE", ignoreCase = true) ||
                it.technology.equals("NR", ignoreCase = true)
        }
        if (observation.activeNetworkIs2G && hasSameOperatorHigherGenerationCell) {
            risk += 1
            reasons += "2G is active while a same-operator LTE/5G cell is visible; this is a weak indicator and does not establish a forced downgrade"
        } else if (observation.activeNetworkIs2G && hasAnyHigherGenerationCell) {
            reasons += "2G is active while LTE/5G is visible, but operator identity does not confirm that the higher-generation cell belongs to the serving network; no downgrade indicator was counted"
        }

        val recentCounts = observation.recentCellCounts.filter { it >= 0 }
        val rapidChanges = recentCounts.zipWithNext()
            .count { (previous, current) -> kotlin.math.abs(current - previous) > 2 }
        if (rapidChanges >= 2) {
            risk += 1
            reasons += "Visible cell count changed repeatedly; mobility, handovers and radio conditions can also cause this"
        }

        // Never identify a particular cell as fake from these public API
        // observations. The maximum score from these weak indicators is 2.
        return HeuristicAssessment(
            riskLevel = risk.coerceIn(0, 2),
            isDowngrade = false,
            suspiciousCells = emptyList(),
            reasons = reasons
        )
    }

    /**
     * Reject Android's unavailable identity sentinels and values outside the
     * identifier width defined for each radio technology.
     *
     * LTE ECI and WCDMA UTRAN cell IDs are 28-bit; GSM cell IDs are 16-bit;
     * NR NCI is 36-bit. Keep this validation independent of Android classes.
     */
    internal fun isUsableCellIdentity(technology: String, cellId: String): Boolean {
        val normalizedTechnology = technology.uppercase()
        if (normalizedTechnology !in supportedTechnologies) return false
        val numericId = cellId.toLongOrNull() ?: return false
        if (numericId < 0L) return false

        val maximum = when (normalizedTechnology) {
            "GSM" -> 65_535L
            "WCDMA", "LTE" -> 268_435_455L
            "NR" -> 68_719_476_735L
            else -> return false
        }
        return numericId <= maximum
    }
}
