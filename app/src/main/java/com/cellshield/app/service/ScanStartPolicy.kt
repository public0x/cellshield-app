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
        isRunning -> ScanStartDecision.ALREADY_RUNNING
        !hasLocationPermission || !hasPhoneStatePermission -> ScanStartDecision.MISSING_PERMISSIONS
        else -> ScanStartDecision.START
    }
}
