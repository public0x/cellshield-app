// In app/src/main/java/com/cellshield/app/ui/DashboardViewModel.kt
package com.cellshield.app.ui

import android.app.Application
import android.telephony.TelephonyManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.cellshield.app.MainApplication
import com.cellshield.app.btsdetection.BTSDetector
import com.cellshield.app.btsdetection.DetectionResult
import com.cellshield.app.data.Alert
import com.cellshield.app.data.DailyTrend
import com.cellshield.app.data.DetectionEvent
import com.cellshield.app.data.Review
import com.cellshield.app.data.ReviewRepository
import com.google.firebase.firestore.Query
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.content.Intent
import android.os.Build

class DashboardViewModel(private val application: Application) : ViewModel() {

    private val historyDao = (application as MainApplication).database.historyDao()

    // ============ BTS DETECTION INTEGRATION ============
    private val btsDetector = BTSDetector(application)
    private val telephonyManager = application.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    private val notificationManager = com.cellshield.app.btsdetection.BTSNotificationManager(application)

    // Detection state flows
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning

    private val _currentDetectionResult = MutableStateFlow<DetectionResult?>(null)
    val currentDetectionResult: StateFlow<DetectionResult?> = _currentDetectionResult

    private val _detectionStatus = MutableStateFlow("Idle")
    val detectionStatus: StateFlow<String> = _detectionStatus

    // ============ EXISTING FLOWS ============
    val historyEvents = historyDao.getAllEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detectionTrends = historyDao.getDetectionTrends()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<DailyTrend>())

    val latestEvent = historyDao.getLatestEvent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // --- Alerts (Firestore + Local) ---
    private val _alerts = MutableStateFlow<List<Alert>>(emptyList())
    val alerts: StateFlow<List<Alert>> = _alerts

    // --- Reviews (Firestore) ---
    private val _reviews = MutableStateFlow<List<Review>>(emptyList())
    val reviews: StateFlow<List<Review>> = _reviews

    init {
        listenForAlerts()
        listenForReviews()
        // ❌ REMOVED: addSampleHistoryItem() - No more dummy data!
    }

    // ============ BTS DETECTION FUNCTIONS ============

    /**
     * Start continuous BTS detection scanning
     */
    fun startScanning() {
        android.util.Log.d("DashboardViewModel", "startScanning() called")

        if (_isScanning.value) {
            android.util.Log.d("DashboardViewModel", "Already scanning, returning")
            return
        }

        _isScanning.value = true
        _detectionStatus.value = "Scanning..."

        android.util.Log.d("DashboardViewModel", "About to start service...")

        try {
            val serviceIntent = Intent(application, com.cellshield.app.service.BTSDetectionService::class.java).apply {
                action = com.cellshield.app.service.BTSDetectionService.ACTION_START
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                android.util.Log.d("DashboardViewModel", "Starting foreground service (Android O+)")
                application.startForegroundService(serviceIntent)
            } else {
                android.util.Log.d("DashboardViewModel", "Starting regular service")
                application.startService(serviceIntent)
            }

            android.util.Log.d("DashboardViewModel", "Service start command sent successfully")
        } catch (e: Exception) {
            android.util.Log.e("DashboardViewModel", "Error starting service", e)
        }
    }

    /**
     * Stop BTS detection scanning
     */
    fun stopScanning() {
        _isScanning.value = false
        _detectionStatus.value = "Idle"
        _currentDetectionResult.value = null

        // 🔥 Cancel scanning notification
        notificationManager.cancelScanningNotification()
    }

    /**
     * Run a single detection scan
     */
    fun runSingleScan(onComplete: (DetectionResult) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = btsDetector.detectFakeBTS(telephonyManager)

                withContext(Dispatchers.Main) {
                    _currentDetectionResult.value = result
                    onComplete(result)
                }

                if (result.isThreats) {
                    handleThreatDetection(result)
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    val errorResult = DetectionResult(
                        isThreats = false,
                        riskLevel = 0,
                        confidence = "ERROR",
                        errorMessage = e.message
                    )
                    onComplete(errorResult)
                }
            }
        }
    }

    /**
     * Handle detected threats - save to database and create alerts
     */
    private suspend fun handleThreatDetection(result: DetectionResult) {
        withContext(Dispatchers.IO) {
            try {
                // Determine severity based on risk level and confidence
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
                    location = null // You can add location if available
                )

                // Save to Room database (local)
                historyDao.insertEvent(event)

                // Create alert for real-time notification
                val alert = Alert(
                    id = timestamp.toString(),
                    title = event.title,
                    location = "Operator: ${result.networkOperator}",
                    severity = severity,
                    timestamp = timestamp
                )

                // 🔥 Save alert to Firebase Firestore
                saveAlertToFirebase(alert)

                // 🔥 Save detection event to Firebase Firestore
                saveDetectionEventToFirebase(event, timestamp)

                // Add to alerts list
                withContext(Dispatchers.Main) {
                    _alerts.value = listOf(alert) + _alerts.value
                }

            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    /**
     * Save alert to Firebase Firestore
     */
    private fun saveAlertToFirebase(alert: Alert) {
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("alerts")
                .document(alert.id)
                .set(alert)
                .addOnSuccessListener {
                    android.util.Log.d("DashboardViewModel", "Alert saved to Firebase: ${alert.id}")
                }
                .addOnFailureListener { e ->
                    android.util.Log.e("DashboardViewModel", "Failed to save alert to Firebase", e)
                }
        } catch (e: Exception) {
            android.util.Log.e("DashboardViewModel", "Error saving alert to Firebase", e)
        }
    }

    /**
     * Save detection event to Firebase Firestore
     */
    private fun saveDetectionEventToFirebase(event: DetectionEvent, timestamp: Long) {
        try {
            val eventData = hashMapOf(
                "title" to event.title,
                "details" to event.details,
                "severity" to event.severity,
                "towerId" to event.towerId,
                "signalStrength" to event.signalStrength,
                "location" to event.location,
                "timestamp" to timestamp
            )

            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("detection_events")
                .document(timestamp.toString())
                .set(eventData)
                .addOnSuccessListener {
                    android.util.Log.d("DashboardViewModel", "Detection event saved to Firebase: $timestamp")
                }
                .addOnFailureListener { e ->
                    android.util.Log.e("DashboardViewModel", "Failed to save detection event to Firebase", e)
                }
        } catch (e: Exception) {
            android.util.Log.e("DashboardViewModel", "Error saving detection event to Firebase", e)
        }
    }

    /**
     * Reset detection alert count
     */
    fun resetDetectionAlerts() {
        btsDetector.resetAlertCount()
    }

    /**
     * Clear detection history
     */
    fun clearDetectionHistory() {
        btsDetector.clearHistory()
    }

    // ============ EXISTING FUNCTIONS ============

    suspend fun exportHistoryToTxt(startDate: Long, endDate: Long): File? {
        return withContext(Dispatchers.IO) {
            try {
                val events = historyDao.getEventsForExport(startDate, endDate)
                if (events.isEmpty()) {
                    return@withContext null
                }

                val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

                val content = buildString {
                    appendLine("CellShield History Export")
                    appendLine("Period: ${dateFormatter.format(Date(startDate))} to ${dateFormatter.format(Date(endDate))}")
                    appendLine("============================================\n")

                    events.forEach { event ->
                        appendLine("Date: ${dateFormatter.format(Date(event.timestamp))}")
                        appendLine("Title: ${event.title}")
                        appendLine("Severity: ${event.severity}")
                        appendLine("Details: ${event.details}")
                        event.towerId?.let { appendLine("Tower ID: $it") }
                        event.signalStrength?.let { appendLine("Signal: $it dBm") }
                        event.location?.let { appendLine("Location: $it") }
                        appendLine("--------------------")
                    }
                }

                val context: Context = application
                val fileName = "cellshield_export_${System.currentTimeMillis()}.txt"
                val file = File(context.cacheDir, fileName)

                file.writeText(content)

                return@withContext file

            } catch (e: Exception) {
                e.printStackTrace()
                return@withContext null
            }
        }
    }

    private fun listenForAlerts() {
        com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("alerts")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { return@addSnapshotListener }

                if (snapshot != null && !snapshot.isEmpty) {
                    // Use Firestore alerts if available
                    _alerts.value = snapshot.toObjects(Alert::class.java)
                } else {
                    // ✅ Start with empty list - real alerts will be added by detection
                    // Alerts are kept empty until real detection creates them
                }
            }
    }

    private fun listenForReviews() {
        ReviewRepository.listenForReviews { list ->
            _reviews.value = list
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopScanning() // Stop scanning when ViewModel is destroyed
    }

    companion object {
        val Factory: ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val application = checkNotNull(extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                return DashboardViewModel(application) as T
            }
        }
    }
}