package com.cellshield.app.data

data class Alert(
    val id: String = "",
    val title: String = "",
    val location: String = "",
    val severity: String = "Low", // <-- add this
    val timestamp: Long = 0L
)
