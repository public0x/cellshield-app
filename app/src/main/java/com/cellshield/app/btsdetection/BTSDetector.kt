package com.cellshield.app.btsdetection

import android.content.Context
import android.os.Build
import android.telephony.*
import androidx.annotation.RequiresApi
import java.text.SimpleDateFormat
import java.util.*
import kotlin.collections.HashSet
import kotlin.math.abs

/**
 * Core BTS Detection Engine
 * Analyzes cellular network behavior to detect fake base stations
 */
class BTSDetector(private val context: Context) {

    // Detection data
    private val suspiciousCells = HashSet<String>()
    private var alertCount = 0
    private val cellHistory = mutableListOf<CellEvent>()
    private var consecutiveSuspiciousCount = 0

    // Configuration - Tune these values for your region
    companion object {
        // Detection thresholds
        private const val MIN_CONSECUTIVE_ALERTS = 3 //test:1 , normal: 3
        private const val SIGNAL_STRENGTH_THRESHOLD = -60// dBm test:-100, normal: 60
        private const val MAX_CELLS_NORMAL = 5 //test:2, normal: 5
        private const val MIN_REGISTERED_CELLS = 1

        // Known legitimate operators - ADD YOUR LOCAL CARRIERS HERE
        private val KNOWN_OPERATORS = setOf(
            // Malaysia Known Carriers
           "50210", "50214", "50218", "502152", "50212", "50219", "50213", "50216", "502156", "502151", "502155", "50220", "50217", "502154", "50211",
            "502157", "502150", "502153", "502152", "50201"
        )
    }

    /**
     * Main detection method - analyzes current network state
     * @return DetectionResult with risk assessment and details
     */
    fun detectFakeBTS(telephonyManager: TelephonyManager): DetectionResult {
        try {
            val cellInfoList = telephonyManager.allCellInfo
            val simOperator = telephonyManager.simOperator ?: "Unknown"
            val networkOperator = telephonyManager.networkOperator ?: "Unknown"

            val enhancedResult = performEnhancedDetection(
                telephonyManager,
                cellInfoList,
                simOperator,
                networkOperator
            )

            val shouldAlert = isHighConfidenceDetection(enhancedResult)

            if (shouldAlert) {
                consecutiveSuspiciousCount++
                if (consecutiveSuspiciousCount >= MIN_CONSECUTIVE_ALERTS) {
                    alertCount++
                }
            } else {
                consecutiveSuspiciousCount = 0
            }

            return DetectionResult(
                isThreats = shouldAlert,
                riskLevel = enhancedResult.riskLevel,
                confidence = "LOW",
                suspiciousCells = enhancedResult.suspiciousCells.toList(),
                detectionReasons = enhancedResult.detectionReasons,
                isDowngrade = enhancedResult.isDowngrade,
                cellCount = enhancedResult.observedCellCount,
                registeredCellCount = enhancedResult.registeredCellCount,
                alertCount = alertCount,
                simOperator = simOperator,
                networkOperator = networkOperator,
                cellDetails = parseCellDetails(cellInfoList)
            )
        } catch (e: SecurityException) {
            return DetectionResult(
                isThreats = false,
                riskLevel = 0,
                confidence = "ERROR",
                errorMessage = "Permission denied: ${e.message}"
            )
        } catch (e: Exception) {
            return DetectionResult(
                isThreats = false,
                riskLevel = 0,
                confidence = "ERROR",
                errorMessage = "Detection error: ${e.message}"
            )
        }
    }

    private fun performEnhancedDetection(
        telephonyManager: TelephonyManager,
        cellInfoList: List<CellInfo>?,
        simOperator: String,
        networkOperator: String
    ): EnhancedDetectionResult {
        val result = EnhancedDetectionResult()
        if (cellInfoList == null) {
            result.detectionReasons.add("Cell information is unavailable; no assessment was made")
            return result
        }

        val now = System.currentTimeMillis()
        val observations = cellInfoList.mapNotNull { cellInfo ->
            try {
                val (technology, cellId, operator, signalDbm) = when (cellInfo) {
                    is CellInfoLte -> listOf(
                        "LTE",
                        cellInfo.cellIdentity.ci.toString(),
                        (cellInfo.cellIdentity.mccString ?: "") + (cellInfo.cellIdentity.mncString ?: ""),
                        cellInfo.cellSignalStrength.rsrp.toString()
                    )
                    is CellInfoGsm -> listOf(
                        "GSM",
                        cellInfo.cellIdentity.cid.toString(),
                        (cellInfo.cellIdentity.mccString ?: "") + (cellInfo.cellIdentity.mncString ?: ""),
                        cellInfo.cellSignalStrength.dbm.toString()
                    )
                    is CellInfoWcdma -> listOf(
                        "WCDMA",
                        cellInfo.cellIdentity.cid.toString(),
                        (cellInfo.cellIdentity.mccString ?: "") + (cellInfo.cellIdentity.mncString ?: ""),
                        cellInfo.cellSignalStrength.dbm.toString()
                    )
                    is CellInfoNr -> {
                        val identity = cellInfo.cellIdentity as? CellIdentityNr
                        val signal = cellInfo.cellSignalStrength as? CellSignalStrengthNr
                        listOf(
                            "NR",
                            identity?.nci?.toString() ?: "unknown",
                            (identity?.mccString ?: "") + (identity?.mncString ?: ""),
                            (signal?.ssRsrp ?: Int.MAX_VALUE).toString()
                        )
                    }
                    else -> return@mapNotNull null
                }
                CellObservation(
                    technology = technology,
                    cellId = cellId,
                    operator = operator.takeIf { it.length >= 5 },
                    isRegistered = cellInfo.isRegistered,
                    signalDbm = signalDbm.toIntOrNull()?.takeIf { it in -160..-1 }
                )
            } catch (_: SecurityException) {
                null
            }
        }

        // Track only supported records with usable identities. Android can
        // include unavailable/sentinel records in allCellInfo; counting those
        // would make ordinary API omissions look like radio-environment churn.
        result.observedCellCount = observations.size
        result.registeredCellCount = observations.count { it.isRegistered }

        cellHistory.add(CellEvent(now, observations.size, 0))
        cellHistory.removeAll { now - it.timestamp > 30_000L }

        val networkType = telephonyManager.networkType
        val is2G = networkType == TelephonyManager.NETWORK_TYPE_GPRS ||
            networkType == TelephonyManager.NETWORK_TYPE_EDGE ||
            networkType == TelephonyManager.NETWORK_TYPE_CDMA ||
            networkType == TelephonyManager.NETWORK_TYPE_1xRTT ||
            networkType == TelephonyManager.NETWORK_TYPE_IDEN ||
            networkType == TelephonyManager.NETWORK_TYPE_GSM

        val assessment = DetectionHeuristics.evaluate(
            DetectionObservation(
                simOperator = simOperator,
                networkOperator = networkOperator,
                activeNetworkIs2G = is2G,
                cells = observations,
                recentCellCounts = cellHistory.map { it.cellCount }
            )
        )

        result.riskLevel = assessment.riskLevel
        result.isDowngrade = assessment.isDowngrade
        result.suspiciousCells.addAll(assessment.suspiciousCells)
        result.detectionReasons.addAll(assessment.reasons)
        return result
    }

    /**
     * No current public-API heuristic is independently validated as proof of a
     * fake base station. Keep alerting disabled until controlled evidence exists.
     */
    private fun isHighConfidenceDetection(result: EnhancedDetectionResult): Boolean = false

    private fun parseCellDetails(cellInfoList: List<CellInfo>?): List<CellDetail> {
        if (cellInfoList == null) return emptyList()

        return cellInfoList.mapIndexedNotNull { index, cellInfo ->
            try {
                when (cellInfo) {
                    is CellInfoLte -> {
                        val identity = cellInfo.cellIdentity
                        if (!DetectionHeuristics.isUsableCellIdentity("LTE", identity.ci.toString())) {
                            return@mapIndexedNotNull null
                        }
                        val signal = cellInfo.cellSignalStrength
                        CellDetail(
                            index = index + 1,
                            type = "LTE",
                            isRegistered = cellInfo.isRegistered,
                            mcc = identity.mccString ?: "Unknown",
                            mnc = identity.mncString ?: "Unknown",
                            cellId = identity.ci.toString(),
                            signalStrength = signal.rsrp,
                            additionalInfo = "TAC: ${identity.tac}, RSRQ: ${signal.rsrq} dB"
                        )
                    }
                    is CellInfoNr -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val identity = cellInfo.cellIdentity as? CellIdentityNr
                            if (identity == null || !DetectionHeuristics.isUsableCellIdentity("NR", identity.nci.toString())) {
                                return@mapIndexedNotNull null
                            }
                            val signal = cellInfo.cellSignalStrength as? CellSignalStrengthNr
                            CellDetail(
                                index = index + 1,
                                type = "5G NR",
                                isRegistered = cellInfo.isRegistered,
                                mcc = identity?.mccString ?: "Unknown",
                                mnc = identity?.mncString ?: "Unknown",
                                cellId = identity?.nci?.toString() ?: "Unknown",
                                signalStrength = signal?.ssRsrp ?: 0,
                                additionalInfo = "NCI: ${identity?.nci}"
                            )
                        } else {
                            CellDetail(index + 1, "5G NR", cellInfo.isRegistered)
                        }
                    }
                    is CellInfoGsm -> {
                        val identity = cellInfo.cellIdentity
                        if (!DetectionHeuristics.isUsableCellIdentity("GSM", identity.cid.toString())) {
                            return@mapIndexedNotNull null
                        }
                        val signal = cellInfo.cellSignalStrength
                        CellDetail(
                            index = index + 1,
                            type = "GSM (2G)",
                            isRegistered = cellInfo.isRegistered,
                            mcc = identity.mccString ?: "Unknown",
                            mnc = identity.mncString ?: "Unknown",
                            cellId = identity.cid.toString(),
                            signalStrength = signal.dbm,
                            additionalInfo = "LAC: ${identity.lac}"
                        )
                    }
                    is CellInfoWcdma -> {
                        val identity = cellInfo.cellIdentity
                        if (!DetectionHeuristics.isUsableCellIdentity("WCDMA", identity.cid.toString())) {
                            return@mapIndexedNotNull null
                        }
                        val signal = cellInfo.cellSignalStrength
                        CellDetail(
                            index = index + 1,
                            type = "WCDMA (3G)",
                            isRegistered = cellInfo.isRegistered,
                            mcc = identity.mccString ?: "Unknown",
                            mnc = identity.mncString ?: "Unknown",
                            cellId = identity.cid.toString(),
                            signalStrength = signal.dbm,
                            additionalInfo = "LAC: ${identity.lac}"
                        )
                    }
                    else -> null
                }
            } catch (e: Exception) {
                android.util.Log.w("BTSDetector", "Could not parse cell detail at index $index", e)
                null
            }
        }
    }

    fun resetAlertCount() {
        alertCount = 0
    }

    fun clearHistory() {
        cellHistory.clear()
        suspiciousCells.clear()
        consecutiveSuspiciousCount = 0
    }
}

// Data classes
data class DetectionResult(
    val isThreats: Boolean,
    val riskLevel: Int,
    val confidence: String,
    val suspiciousCells: List<String> = emptyList(),
    val detectionReasons: List<String> = emptyList(),
    val isDowngrade: Boolean = false,
    val cellCount: Int = 0,
    val registeredCellCount: Int = 0,
    val alertCount: Int = 0,
    val simOperator: String = "Unknown",
    val networkOperator: String = "Unknown",
    val cellDetails: List<CellDetail> = emptyList(),
    val errorMessage: String? = null
)

data class CellDetail(
    val index: Int,
    val type: String,
    val isRegistered: Boolean,
    val mcc: String = "Unknown",
    val mnc: String = "Unknown",
    val cellId: String = "Unknown",
    val signalStrength: Int = 0,
    val additionalInfo: String = "",
    val errorMessage: String? = null
)

internal data class EnhancedDetectionResult(
    var riskLevel: Int = 0,
    var observedCellCount: Int = 0,
    var registeredCellCount: Int = 0,
    var isDowngrade: Boolean = false,
    val suspiciousCells: MutableSet<String> = mutableSetOf(),
    val detectionReasons: MutableList<String> = mutableListOf()
) {
    fun combineWith(other: EnhancedDetectionResult) {
        this.riskLevel += other.riskLevel
        this.isDowngrade = this.isDowngrade || other.isDowngrade
        this.suspiciousCells.addAll(other.suspiciousCells)
        this.detectionReasons.addAll(other.detectionReasons)
    }
}

internal data class CellEvent(
    val timestamp: Long,
    val cellCount: Int,
    val suspiciousCount: Int
)