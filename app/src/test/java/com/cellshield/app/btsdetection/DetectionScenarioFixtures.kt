package com.cellshield.app.btsdetection

/**
 * Synthetic regression scenarios. These are not captured radio measurements
 * and must never be presented as field-validation evidence.
 */
internal object DetectionScenarioFixtures {
    data class Scenario(
        val id: String,
        val observation: DetectionObservation,
        val expectedRisk: Int
    )

    private fun cell(
        id: String,
        technology: String = "LTE",
        operator: String? = "50212",
        registered: Boolean = true,
        signalDbm: Int? = -90
    ) = CellObservation(technology, id, operator, registered, signalDbm)

    val all = listOf(
        Scenario("normal_single_operator_lte",
            DetectionObservation("50212", "50212", false,
                listOf(cell("a"), cell("b", signalDbm = -103)), listOf(2, 2, 3)), 0),
        Scenario("roaming_operator_difference",
            DetectionObservation("50212", "50213", false,
                listOf(cell("a", operator = "50213")), listOf(1, 1, 1)), 0),
        Scenario("very_strong_signal",
            DetectionObservation("50212", "50212", false,
                listOf(cell("a", signalDbm = -38)), listOf(1, 1, 1)), 0),
        Scenario("mixed_radio_technologies",
            DetectionObservation("50212", "50212", false,
                listOf(cell("a", "LTE"), cell("b", "NR"), cell("c", "WCDMA")), listOf(3, 3, 3)), 0),
        Scenario("active_2g_with_lte_visible",
            DetectionObservation("50212", "50212", true,
                listOf(cell("a", "LTE"), cell("b", "GSM")), listOf(2, 2, 2)), 1),
        Scenario("rapid_visible_cell_count_change",
            DetectionObservation("50212", "50212", false,
                listOf(cell("a")), listOf(1, 5, 1)), 1),
        Scenario("no_cell_data",
            DetectionObservation("50212", "50212", false, emptyList(), emptyList()), 0)
    )
}
