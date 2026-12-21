package com.cellshield.app.btsdetection

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.telephony.*

/**
 * On-device adapter for Android cellular observations.
 *
 * The current public-API rules produce weak anomaly indicators only. They do not
 * independently confirm a fake base station or identify a particular cell as fake.
 */
class BTSDetector(@Suppress("UNUSED_PARAMETER") context: Context) {

    private val cellHistory = mutableListOf<CellEvent>()

    /**
     * Main detection method - analyzes current network state
     * @return DetectionResult with risk assessment and details
     */
    fun detectFakeBTS(telephonyManager: TelephonyManager): DetectionResult {
        try {
            val rawCellInfoList = telephonyManager.allCellInfo
            val nowElapsedNanos = SystemClock.elapsedRealtimeNanos()
            val freshCellInfoList = rawCellInfoList?.filter { cellInfo ->
                val timestampNanos = cellInfo.timeStamp
                val ageMillis = if (timestampNanos <= 0L || timestampNanos > nowElapsedNanos) {
                    -1L
                } else {
                    (nowElapsedNanos - timestampNanos) / 1_000_000L
                }
                CellObservationFreshness.isFresh(ageMillis)
            }
            val simOperator = telephonyManager.simOperator ?: "Unknown"
            val networkOperator = telephonyManager.networkOperator ?: "Unknown"

            val enhancedResult = performEnhancedDetection(
                telephonyManager,
                freshCellInfoList,
                simOperator,
                networkOperator
            )

            // No public-API heuristic in this prototype is validated strongly
            // enough to classify an observation as a confirmed fake base station.
            return DetectionResult(
                isThreats = false,
                riskLevel = enhancedResult.riskLevel,
                confidence = "LOW",
                suspiciousCells = enhancedResult.suspiciousCells.toList(),
                detectionReasons = enhancedResult.detectionReasons,
                isDowngrade = enhancedResult.isDowngrade,
                cellCount = enhancedResult.observedCellCount,
                registeredCellCount = enhancedResult.registeredCellCount,
                alertCount = 0,
                simOperator = simOperator,
                networkOperator = networkOperator,
                cellDetails = parseCellDetails(freshCellInfoList)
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

        cellHistory.add(CellEvent(now, observations.size))
        cellHistory.removeAll { now - it.timestamp > 30_000L }

        val networkType = telephonyManager.networkType
        val is2G = networkType == TelephonyManager.NETWORK_TYPE_GPRS ||
            networkType == TelephonyManager.NETWORK_TYPE_EDGE ||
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

    fun clearHistory() {
        cellHistory.clear()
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
)

internal data class CellEvent(
    val timestamp: Long,
    val cellCount: Int
)