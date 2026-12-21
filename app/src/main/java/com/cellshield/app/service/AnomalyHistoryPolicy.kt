package com.cellshield.app.service

/**
 * Rate-limits local history writes for recurring weak anomaly observations.
 * The timestamp is committed only after Room confirms the write succeeded.
 */
internal class AnomalyHistoryPolicy(
    private val cooldownMillis: Long
) {
    private var lastRecordedAtMillis: Long = 0L

    init {
        require(cooldownMillis > 0L) { "Cooldown must be positive" }
    }

    fun shouldRecord(nowMillis: Long): Boolean {
        require(nowMillis > 0L) { "Timestamp must be positive" }
        return lastRecordedAtMillis == 0L ||
            nowMillis < lastRecordedAtMillis ||
            nowMillis - lastRecordedAtMillis >= cooldownMillis
    }

    fun markRecorded(nowMillis: Long) {
        require(nowMillis > 0L) { "Timestamp must be positive" }
        lastRecordedAtMillis = nowMillis
    }

    fun reset() {
        lastRecordedAtMillis = 0L
    }
}
