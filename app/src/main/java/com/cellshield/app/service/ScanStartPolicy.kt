package com.cellshield.app.service

/**
 * Pure startup decision logic so permission and duplicate-start behavior can
 * be verified without instantiating an Android Service.
 */
internal enum class ScanStartDecision {
    START,
    ALREADY_RUNNING,
    MISSING_PERMISSIONS
}

internal object ScanStartPolicy {
    fun evaluate(
        isRunning: Boolean,
        hasLocationPermission: Boolean,
        hasPhoneStatePermission: Boolean
    ): ScanStartDecision = when {
        !hasLocationPermission || !hasPhoneStatePermission -> ScanStartDecision.MISSING_PERMISSIONS
        isRunning -> ScanStartDecision.ALREADY_RUNNING
        else -> ScanStartDecision.START
    }
}
