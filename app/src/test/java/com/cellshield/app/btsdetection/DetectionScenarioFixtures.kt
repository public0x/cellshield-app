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
                listOf(cell("1001"), cell("1002", signalDbm = -103)), listOf(2, 2, 3)), 0),
        Scenario("roaming_operator_difference",
            DetectionObservation("50212", "50213", false,
                listOf(cell("1003", operator = "50213")), listOf(1, 1, 1)), 0),
        Scenario("very_strong_signal",
            DetectionObservation("50212", "50212", false,
                listOf(cell("1004", signalDbm = -38)), listOf(1, 1, 1)), 0),
        Scenario("mixed_radio_technologies",
            DetectionObservation("50212", "50212", false,
                listOf(cell("1005", "LTE"), cell("1006", "NR"), cell("1007", "WCDMA")), listOf(3, 3, 3)), 0),
        Scenario("active_2g_with_lte_visible",
            DetectionObservation("50212", "50212", true,
                listOf(cell("1010", "LTE"), cell("1008", "GSM")), listOf(2, 2, 2)), 1),
        Scenario("active_2g_with_same_operator_nr_visible",
            DetectionObservation("50212", "50212", true,
                listOf(cell("1015", "NR"), cell("1016", "GSM")), listOf(2, 2, 2)), 1),
        Scenario("active_2g_with_different_operator_lte_visible",
            DetectionObservation("50212", "50212", true,
                listOf(cell("1011", "LTE", operator = "50213"), cell("1012", "GSM")), listOf(2, 2, 2)), 0),
        Scenario("active_2g_with_unknown_operator_lte_visible",
            DetectionObservation("50212", "50212", true,
                listOf(cell("1013", "LTE", operator = null), cell("1014", "GSM")), listOf(2, 2, 2)), 0),
        Scenario("rapid_visible_cell_count_change",
            DetectionObservation("50212", "50212", false,
                listOf(cell("1009")), listOf(1, 5, 1)), 1),
        Scenario("no_cell_data",
            DetectionObservation("50212", "50212", false, emptyList(), emptyList()), 0)
    )
}
