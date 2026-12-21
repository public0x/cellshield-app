package com.cellshield.app.service

import org.junit.Assert.assertEquals
import org.junit.Test

class ScanStartPolicyTest {

    @Test
    fun startsWhenLocationAndPhoneStatePermissionsAreGranted() {
        assertEquals(
            ScanStartDecision.START,
            ScanStartPolicy.evaluate(
                isRunning = false,
                hasLocationPermission = true,
                hasPhoneStatePermission = true
            )
        )
    }

    @Test
    fun refusesToStartWithoutLocationPermission() {
        assertEquals(
            ScanStartDecision.MISSING_PERMISSIONS,
            ScanStartPolicy.evaluate(
                isRunning = false,
                hasLocationPermission = false,
                hasPhoneStatePermission = true
            )
        )
    }

    @Test
    fun refusesToStartWithoutPhoneStatePermission() {
        assertEquals(
            ScanStartDecision.MISSING_PERMISSIONS,
            ScanStartPolicy.evaluate(
                isRunning = false,
                hasLocationPermission = true,
                hasPhoneStatePermission = false
            )
        )
    }

    @Test
    fun doesNotStartDuplicateScanWhenAlreadyRunning() {
        assertEquals(
            ScanStartDecision.ALREADY_RUNNING,
            ScanStartPolicy.evaluate(
                isRunning = true,
                hasLocationPermission = true,
                hasPhoneStatePermission = true
            )
        )
    }

    @Test
    fun refusesToContinueWhenPermissionsAreRevokedDuringAnActiveScan() {
        assertEquals(
            ScanStartDecision.MISSING_PERMISSIONS,
            ScanStartPolicy.evaluate(
                isRunning = true,
                hasLocationPermission = false,
                hasPhoneStatePermission = true
            )
        )
    }
}
