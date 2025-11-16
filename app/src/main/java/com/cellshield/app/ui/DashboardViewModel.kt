// In app/src/main/java/com/cellshield/app/ui/DashboardViewModel.kt
package com.cellshield.app.ui

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.cellshield.app.MainApplication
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
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DashboardViewModel(private val application: Application) : ViewModel() {

    private val historyDao = (application as MainApplication).database.historyDao()

    // --- History (Room) ---
    val historyEvents = historyDao.getAllEvents()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // --- NEW FLOWS ---
    val detectionTrends = historyDao.getDetectionTrends()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<DailyTrend>())

    val latestEvent = historyDao.getLatestEvent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /**
     * Fetches history for a date range, formats it as text, and saves it to a file.
     * This runs on the IO dispatcher for file operations.
     * @return The File object on success, or null on failure.
     */
    suspend fun exportHistoryToTxt(startDate: Long, endDate: Long): File? {
        return withContext(Dispatchers.IO) {
            try {
                // 1. Fetch data from database
                val events = historyDao.getEventsForExport(startDate, endDate)
                if (events.isEmpty()) {
                    return@withContext null // No data to export
                }

                val dateFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

                // 2. Format data into a string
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

                // 3. Save the string to a file in the cache
                val context: Context = application
                val fileName = "cellshield_export_${System.currentTimeMillis()}.txt"
                val file = File(context.cacheDir, fileName)

                file.writeText(content)

                return@withContext file

            } catch (e: Exception) {
                e.printStackTrace()
                return@withContext null // Return null on error
            }
        }
    }


    // --- Alerts (Firestore) ---
    private val _alerts = MutableStateFlow<List<Alert>>(emptyList())
    val alerts: StateFlow<List<Alert>> = _alerts

    // --- Reviews (Firestore) ---
    private val _reviews = MutableStateFlow<List<Review>>(emptyList())
    val reviews: StateFlow<List<Review>> = _reviews

    init {
        listenForAlerts()
        listenForReviews()
        addSampleHistoryItem()
    }

    private fun listenForAlerts() {
        com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("alerts")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { return@addSnapshotListener }

                if (snapshot != null && !snapshot.isEmpty) {
                    _alerts.value = snapshot.toObjects(Alert::class.java)
                } else {
                    // 👇 ADDED THIS DECOY DATA BLOCK
                    _alerts.value = listOf(
                        Alert(id = "1", title = "High Severity Threat Detected", location = "1.234, 100.567", severity = "High", timestamp = System.currentTimeMillis()),
                        Alert(id = "2", title = "Unusual Network Activity", location = "1.235, 100.568", severity = "Medium", timestamp = System.currentTimeMillis() - 100000),
                        Alert(id = "3", title = "Network Scan Initiated", location = "N/A", severity = "Low", timestamp = System.currentTimeMillis() - 200000)
                    )
                }
            }
    }

    private fun listenForReviews() {
        // uses ReviewRepository to keep code organized
        ReviewRepository.listenForReviews { list ->
            _reviews.value = list
        }
    }

    private fun addSampleHistoryItem() {
        //  👇  ADD (Dispatchers.IO) here
        viewModelScope.launch(Dispatchers.IO) {
            // Add new fields to the sample data
            historyDao.insertEvent(
                DetectionEvent(
                    title = "Safe Network Verified",
                    details = "Connected to Tower 4G-A5B1",
                    severity = "Low",
                    towerId = "T-4G-A5B1",
                    signalStrength = -85,
                    location = "1.234, 100.567"
                )
            )
        }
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