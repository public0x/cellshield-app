// Create: app/src/main/java/com/cellshield/app/service/BTSDetectionService.kt

package com.cellshield.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import com.cellshield.app.MainActivity
import com.cellshield.app.btsdetection.BTSDetector
import com.cellshield.app.btsdetection.BTSNotificationManager
import com.cellshield.app.data.DetectionEvent
import com.cellshield.app.MainApplication
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.*

class BTSDetectionService : Service() {

    companion object {
        private const val CHANNEL_ID = "bts_detection_service"
        private const val NOTIFICATION_ID = 1000
        private const val SESSION_PREFERENCES = "cellshield_scan_session"
        private const val KEY_ACTIVE_SESSION_STARTED_AT = "active_session_started_at"

        const val ACTION_START = "ACTION_START"
        const val ACTION_STOP = "ACTION_STOP"

        private const val SCAN_INTERVAL_MS = 10_000L // Avoid aggressive polling and reduce battery/API pressure
        private const val ANOMALY_HISTORY_COOLDOWN_MS = 5 * 60_000L

        // Service state
        @Volatile
        private var isServiceRunning = false

        fun isRunning(): Boolean = isServiceRunning
    }

    private lateinit var btsDetector: BTSDetector
    private lateinit var telephonyManager: TelephonyManager
    private lateinit var notificationManager: BTSNotificationManager
    private lateinit var historyDao: com.cellshield.app.data.HistoryDao

    private var serviceJob: Job? = null
    private var sessionStartJob: Deferred<Boolean>? = null
    private val serviceScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private var detectionCount = 0
    private var threatCount = 0
    private var anomalyScanCount = 0
    private var highestObservedRisk = 0
    private val anomalyHistoryPolicy = AnomalyHistoryPolicy(ANOMALY_HISTORY_COOLDOWN_MS)
    private var sessionStartedAt = 0L
    private var sessionSummarySaved = false
    private var lastThreatTime = 0L


    override fun onCreate() {
        super.onCreate()

        btsDetector = BTSDetector(applicationContext)
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        notificationManager = BTSNotificationManager(applicationContext)
        historyDao = (application as MainApplication).database.historyDao()

        createNotificationChannel()
        android.util.Log.d("BTSDetectionService", "Service created")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (!startDetection(startId)) return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopDetection()
                return START_NOT_STICKY
            }
            null -> {
                // START_STICKY may recreate this service with a null intent.
                // Resume only when the permissions and foreground-service
                // prerequisites are still satisfied.
                android.util.Log.w("BTSDetectionService", "Service recreated by system; attempting to resume scanning")
                if (!startDetection(startId)) return START_NOT_STICKY
            }
            else -> {
                android.util.Log.w("BTSDetectionService", "Ignoring unknown service action: ${intent.action}")
                return if (isServiceRunning) START_STICKY else START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Start continuous BTS detection in background
     */
    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun hasPhoneStatePermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

    private fun publishServiceError(message: String) {
        com.cellshield.app.btsdetection.DetectionBroadcaster.broadcastResult(
            com.cellshield.app.btsdetection.DetectionResult(
                isThreats = false,
                riskLevel = 0,
                confidence = "ERROR",
                errorMessage = message
            )
        )
    }

    private fun persistActiveSessionMarker(startedAt: Long): Boolean =
        getSharedPreferences(SESSION_PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ACTIVE_SESSION_STARTED_AT, startedAt)
            .commit()

    private fun clearActiveSessionMarker(expectedStartedAt: Long) {
        val preferences = getSharedPreferences(SESSION_PREFERENCES, Context.MODE_PRIVATE)
        if (preferences.getLong(KEY_ACTIVE_SESSION_STARTED_AT, 0L) != expectedStartedAt) {
            return
        }
        if (!preferences.edit().remove(KEY_ACTIVE_SESSION_STARTED_AT).commit()) {
            android.util.Log.e("BTSDetectionService", "Could not clear the persisted active-session marker")
        }
    }

    /**
     * Start continuous BTS detection in the foreground service.
     * Returns false when Android prerequisites are no longer satisfied.
     */
    private fun startDetection(startId: Int): Boolean {
        when (
            ScanStartPolicy.evaluate(
                isRunning = isServiceRunning,
                hasLocationPermission = hasLocationPermission(),
                hasPhoneStatePermission = hasPhoneStatePermission()
            )
        ) {
            ScanStartDecision.ALREADY_RUNNING -> {
                android.util.Log.d("BTSDetectionService", "Service already running")
                return true
            }
            ScanStartDecision.MISSING_PERMISSIONS -> {
                android.util.Log.w("BTSDetectionService", "Required scan permissions are missing; refusing to resume")
                publishServiceError("Location and phone-state permissions are required to start monitoring.")
                stopSelf(startId)
                return false
            }
            ScanStartDecision.START -> Unit
        }

        detectionCount = 0
        threatCount = 0
        anomalyScanCount = 0
        highestObservedRisk = 0
        anomalyHistoryPolicy.reset()
        sessionStartedAt = 0L
        sessionSummarySaved = true

        android.util.Log.d("BTSDetectionService", "Promoting service to foreground")

        // A sticky restart can occur after permissions or OS execution
        // conditions have changed. Never report an active scan unless the
        // foreground transition actually succeeds.
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    createForegroundNotification(),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, createForegroundNotification())
            }
        } catch (error: RuntimeException) {
            android.util.Log.e("BTSDetectionService", "Unable to enter foreground mode; scanning will not start", error)
            isServiceRunning = false
            publishServiceError("Android could not start the foreground scanning service: ${error.message ?: "unknown system error"}")
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf(startId)
            return false
        }

        sessionStartedAt = System.currentTimeMillis()
        sessionSummarySaved = false
        isServiceRunning = true
        android.util.Log.d("BTSDetectionService", "Foreground promotion succeeded; starting scan session")

        // Recover a session left open by abrupt process death before replacing
        // its marker with the new session. The scan loop waits for this sequence.
        val previousSessionStartedAt = getSharedPreferences(
            SESSION_PREFERENCES,
            Context.MODE_PRIVATE
        ).getLong(KEY_ACTIVE_SESSION_STARTED_AT, 0L)
        val currentSessionStartedAt = sessionStartedAt

        sessionStartJob = serviceScope.async(Dispatchers.IO) {
            if (previousSessionStartedAt > 0L) {
                val recovered = runCatching {
                    historyDao.insertEvent(
                        DetectionEvent(
                            title = "Scan session interrupted",
                            details = "A previous scan session started at $previousSessionStartedAt and ended without a recorded normal stop. Final counters are unavailable because the process ended before teardown could be persisted.",
                            timestamp = System.currentTimeMillis(),
                            severity = "Info"
                        )
                    )
                }.onFailure { error ->
                    android.util.Log.e("BTSDetectionService", "Could not recover the previous session record", error)
                }.isSuccess

                if (!recovered) return@async false
                clearActiveSessionMarker(previousSessionStartedAt)
            }

            if (!persistActiveSessionMarker(currentSessionStartedAt)) {
                android.util.Log.e("BTSDetectionService", "Could not persist the active-session marker")
                return@async false
            }

            val startSaved = runCatching {
                historyDao.insertEvent(
                    DetectionEvent(
                        title = "Scan session started",
                        details = "CellShield began monitoring the cellular network. Individual routine scans are summarized at the end of the session.",
                        severity = "Info"
                    )
                )
            }.onFailure { error ->
                android.util.Log.e("BTSDetectionService", "Could not save session start", error)
            }.isSuccess

            if (!startSaved) {
                clearActiveSessionMarker(currentSessionStartedAt)
            }
            startSaved
        }

        serviceJob = serviceScope.launch {
            val sessionReady = try {
                sessionStartJob?.await() == true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                android.util.Log.e("BTSDetectionService", "Session initialization failed", error)
                false
            }
            if (!sessionReady) {
                android.util.Log.e("BTSDetectionService", "Session persistence could not be initialized; stopping without scanning")
                isServiceRunning = false
                publishServiceError("CellShield could not save the scan session locally, so monitoring was not started.")
                sessionStartedAt = 0L
                sessionSummarySaved = true
                withContext(Dispatchers.Main) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return@launch
            }

            while (isActive && isServiceRunning) {
                try {
                    performDetection()
                    delay(SCAN_INTERVAL_MS)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("BTSDetectionService", "Detection error", e)
                    delay(SCAN_INTERVAL_MS)
                }
            }
        }

        return true
    }

    /**
     * Stop detection service
     */
    private fun stopDetection() {
        android.util.Log.d("BTSDetectionService", "Stopping detection service")

        isServiceRunning = false
        val pendingScanJob = serviceJob
        pendingScanJob?.cancel()
        serviceJob = null

        if (sessionStartedAt > 0L && !sessionSummarySaved) {
            sessionSummarySaved = true
            val endedAt = System.currentTimeMillis()
            val durationSeconds = ((endedAt - sessionStartedAt).coerceAtLeast(0L)) / 1000L
            val pendingStartRecord = sessionStartJob
            serviceScope.launch(Dispatchers.IO) {
                // Wait for any in-flight scan to finish before taking the final
                // counters, then preserve start-before-summary history ordering.
                pendingScanJob?.join()
                val sessionInitialized = runCatching {
                    pendingStartRecord?.await() == true
                }.getOrDefault(false)
                if (sessionInitialized) {
                    val finalDetectionCount = detectionCount
                    val finalAnomalyScanCount = anomalyScanCount
                    val finalThreatCount = threatCount
                    val finalHighestRisk = highestObservedRisk
                    val summarySaved = runCatching {
                        historyDao.insertEvent(
                            DetectionEvent(
                                title = "Scan session summary",
                                details = "Duration: ${durationSeconds}s | Completed scans: $finalDetectionCount | Scans with anomaly indicators: $finalAnomalyScanCount | Confirmed threat events: $finalThreatCount | Highest observed indicator score: $finalHighestRisk/2. Anomaly indicators are not proof of a fake base station.",
                                timestamp = endedAt,
                                severity = "Info"
                            )
                        )
                    }.onFailure { error ->
                        android.util.Log.e("BTSDetectionService", "Could not save session summary", error)
                    }.isSuccess
                    if (summarySaved) clearActiveSessionMarker(sessionStartedAt)
                } else {
                    android.util.Log.w("BTSDetectionService", "Skipping session summary because session initialization did not complete")
                }
                withContext(Dispatchers.Main) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /**
     * Perform single detection scan
     */
    private suspend fun performDetection() {
        withContext(Dispatchers.IO) {
            try {
                val result = btsDetector.detectFakeBTS(telephonyManager)

                if (result.errorMessage?.startsWith("Permission denied:") == true) {
                    isServiceRunning = false
                    publishServiceError("A required permission was revoked. Monitoring has stopped.")
                    withContext(Dispatchers.Main) { stopDetection() }
                    return@withContext
                }

                detectionCount++
                highestObservedRisk = maxOf(highestObservedRisk, result.riskLevel)
                if (result.isThreats || result.riskLevel > 0) {
                    anomalyScanCount++
                }

                // 🔥 Broadcast result to ViewModel/UI
                com.cellshield.app.btsdetection.DetectionBroadcaster.broadcast(result)

                // Update foreground notification with stats
                updateForegroundNotification()

                // Record a rate-limited observation for the local history. Weak indicators
                // are not promoted to fake-base-station alerts or countermeasures.
                if (result.riskLevel > 0) {
                    recordAnomalyObservation(result)
                }

                // This remains reserved for a future independently validated detector.
                if (result.isThreats) {
                    handleThreatDetection(result)
                }

                android.util.Log.d(
                    "BTSDetectionService",
                    "Scan #$detectionCount - Threats: ${result.isThreats}, Risk: ${result.riskLevel}"
                )

            } catch (e: SecurityException) {
                android.util.Log.e("BTSDetectionService", "A required permission was revoked; stopping the scan session", e)
                publishServiceError("A required permission was revoked. Monitoring has stopped.")
                withContext(Dispatchers.Main) {
                    stopDetection()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("BTSDetectionService", "Detection failed", e)
            }
        }
    }

    /**
     * Persist weak anomaly observations without presenting them as confirmed threats.
     * At most one observation is recorded per cooldown window to avoid filling
     * local history with an entry for every ten-second scan.
     */
    private suspend fun recordAnomalyObservation(result: com.cellshield.app.btsdetection.DetectionResult) {
        val now = System.currentTimeMillis()
        if (!anomalyHistoryPolicy.shouldRecord(now)) return

        val details = buildString {
            appendLine("Indicator score: ${result.riskLevel.coerceIn(0, 2)}/2")
            result.detectionReasons.take(4).forEach { appendLine("• $it") }
            append("These are weak observations, not confirmation of a fake base station.")
        }
        val saved = runCatching {
            historyDao.insertEvent(
                DetectionEvent(
                    title = "Network anomaly indicators observed",
                    details = details,
                    timestamp = now,
                    severity = "Info",
                    signalStrength = result.cellDetails
                        .firstOrNull { it.isRegistered }
                        ?.signalStrength
                        ?.takeIf { it in -160..-1 }
                )
            )
        }.onFailure { error ->
            android.util.Log.e("BTSDetectionService", "Could not save anomaly observation", error)
        }.isSuccess

        if (saved) anomalyHistoryPolicy.markRecorded(now)
    }

    /**
     * Handle a future independently validated threat classification.
     */
    private suspend fun handleThreatDetection(result: com.cellshield.app.btsdetection.DetectionResult) {
        withContext(Dispatchers.IO) {
            try {
                threatCount++
                lastThreatTime = System.currentTimeMillis()

                // Determine severity
                val severity = when {
                    result.riskLevel >= 8 || result.confidence == "HIGH" -> "High"
                    result.riskLevel >= 5 || result.confidence == "MEDIUM" -> "Medium"
                    else -> "Low"
                }

                val timestamp = System.currentTimeMillis()

                // Create detection event for history
                val event = DetectionEvent(
                    title = if (result.isDowngrade) "Network Downgrade Detected" else "Suspicious Cell Tower Detected",
                    details = result.detectionReasons.joinToString(", "),
                    severity = severity,
                    towerId = result.suspiciousCells.firstOrNull() ?: "Unknown",
                    signalStrength = result.cellDetails.firstOrNull()?.signalStrength,
                    location = null
                )

                // ALWAYS save to Room database (no cooldown for logging)
                historyDao.insertEvent(event)


                // 🔥 Send notification (cooldown is handled inside BTSNotificationManager)
                notificationManager.sendThreatNotification(result)

                // Update foreground notification
                updateForegroundNotification()

                android.util.Log.d("BTSDetectionService", "Threat #$threatCount detected and saved")

            } catch (e: Exception) {
                android.util.Log.e("BTSDetectionService", "Error handling threat", e)
            }
        }
    }

    /**
     * Create foreground notification
     */
    private fun createForegroundNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BTSDetectionService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🛡️ CellShield Active")
            .setContentText("Monitoring network for suspicious activity...")
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPendingIntent
            )
            .build()
    }

    /**
     * Update foreground notification with current stats
     */
    private fun updateForegroundNotification() {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BTSDetectionService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        val lastThreatText = if (threatCount > 0) {
            " | Last threat: ${timeFormatter.format(Date(lastThreatTime))}"
        } else {
            ""
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🛡️ CellShield Active")
            .setContentText("Scans: $detectionCount | Threats: $threatCount$lastThreatText")
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPendingIntent
            )
            .build()

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    /**
     * Create notification channel for service
     */
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "BTS Detection Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Ongoing notification for background BTS detection"
                setShowBadge(false)
            }

            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        // Best-effort recovery for service teardown paths that did not pass through
        // ACTION_STOP. Android can still kill the process without calling onDestroy,
        // so this is a fallback rather than a crash-proof persistence guarantee.
        isServiceRunning = false
        val pendingScanJob = serviceJob
        pendingScanJob?.cancel()
        serviceJob = null

        if (sessionStartedAt > 0L && !sessionSummarySaved) {
            sessionSummarySaved = true
            val endedAt = System.currentTimeMillis()
            val startedAt = sessionStartedAt
            val durationSeconds = ((endedAt - startedAt).coerceAtLeast(0L)) / 1000L
            val pendingStartRecord = sessionStartJob

            // This cleanup coroutine is deliberately independent from serviceScope.
            // Do not cancel serviceScope until its session-start Deferred has finished:
            // cancelling it here would cancel the very write we need to await.
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    // Best effort: wait for the in-flight scan and start record before
                    // taking counters and recording the unexpected end.
                    pendingScanJob?.join()
                    val sessionInitialized = runCatching {
                        pendingStartRecord?.await() == true
                    }.getOrDefault(false)

                    if (sessionInitialized) {
                        val scans = detectionCount
                        val anomalyScans = anomalyScanCount
                        val threats = threatCount
                        val highestRisk = highestObservedRisk
                        val summarySaved = runCatching {
                            historyDao.insertEvent(
                                DetectionEvent(
                                    title = "Scan session ended unexpectedly",
                                    details = "Duration: ${durationSeconds}s | Completed scans: $scans | Scans with anomaly indicators: $anomalyScans | Confirmed threat events: $threats | Highest observed indicator score: $highestRisk/2. The service ended without a normal stop request. Anomaly indicators are not proof of a fake base station.",
                                    timestamp = endedAt,
                                    severity = "Info"
                                )
                            )
                        }.onFailure { error ->
                            android.util.Log.e("BTSDetectionService", "Could not save teardown summary", error)
                        }.isSuccess

                        if (summarySaved) clearActiveSessionMarker(startedAt)
                    } else {
                        android.util.Log.w(
                            "BTSDetectionService",
                            "Skipping teardown summary because session initialization did not complete"
                        )
                    }
                } finally {
                    // Cancel remaining service-owned work only after the pending
                    // persistence operation has completed or failed.
                    serviceScope.cancel()
                }
            }
        } else {
            serviceScope.cancel()
        }

        super.onDestroy()
        android.util.Log.d("BTSDetectionService", "Service destroyed")
    }
}