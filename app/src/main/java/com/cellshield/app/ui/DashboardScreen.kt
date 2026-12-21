package com.cellshield.app.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.cellshield.app.BuildConfig
import com.cellshield.app.NotificationHelper
import com.cellshield.app.btsdetection.DetectionResult
import com.cellshield.app.data.DetectionEvent
import com.cellshield.app.util.rememberBTSPermissionsState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class DashboardTab(val label: String) {
    OVERVIEW("Overview"),
    NETWORK("Network"),
    HISTORY("History"),
    SETTINGS("Settings")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    @Suppress("UNUSED_PARAMETER") navController: NavController,
    viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.Factory)
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val result by viewModel.currentDetectionResult.collectAsStateWithLifecycle()
    val status by viewModel.detectionStatus.collectAsStateWithLifecycle()
    val history by viewModel.historyEvents.collectAsStateWithLifecycle()
    val permissions = rememberBTSPermissionsState { granted ->
        val message = if (granted) {
            "Permissions granted. You can now start monitoring."
        } else {
            "Location and phone-state permissions are required for cellular observations."
        }
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    var selectedTab by remember { mutableStateOf(DashboardTab.OVERVIEW) }
    var showStartConfirmation by remember { mutableStateOf(false) }
    var showResponseGuide by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.syncScanningState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "CELLSHIELD",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                                                    )
                        Text(
                            "ON-DEVICE CELLULAR MONITOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    Icon(
                        Icons.Filled.Shield,
                        contentDescription = "CellShield",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 18.dp).size(24.dp)
                    )
                },
                actions = {
                    Text(
                        "LOCAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(end = 18.dp)
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface
            ) {
                DashboardTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        DashboardTab.OVERVIEW -> Icons.Filled.Home
                        DashboardTab.NETWORK -> Icons.Filled.SignalCellularAlt
                        DashboardTab.HISTORY -> Icons.Filled.History
                        DashboardTab.SETTINGS -> Icons.Filled.Settings
                    }
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }
    ) { padding ->
        when (selectedTab) {
            DashboardTab.OVERVIEW -> OverviewScreen(
                modifier = Modifier.padding(padding),
                isScanning = isScanning,
                result = result,
                status = status,
                history = history,
                onStart = {
                    if (permissions.hasPermissions) showStartConfirmation = true
                    else permissions.requestPermissions()
                },
                onStop = viewModel::stopScanning,
                onOpenHistory = { selectedTab = DashboardTab.HISTORY },
                onOpenResponseGuide = { showResponseGuide = true }
            )
            DashboardTab.NETWORK -> NetworkScreen(
                modifier = Modifier.padding(padding),
                result = result,
                isScanning = isScanning
            )
            DashboardTab.HISTORY -> HistoryScreen(
                modifier = Modifier.padding(padding),
                history = history,
                viewModel = viewModel
            )
            DashboardTab.SETTINGS -> SettingsPanel(
                modifier = Modifier.padding(padding),
                permissionsGranted = permissions.hasPermissions,
                onRequestPermissions = permissions.requestPermissions,
                onOpenResponseGuide = { showResponseGuide = true },
                onClearHistory = viewModel::clearHistory
            )
        }
    }

    if (showResponseGuide) {
        ResponseGuideDialog(onDismiss = { showResponseGuide = false })
    }

    if (showStartConfirmation) {
        AlertDialog(
            onDismissRequest = { showStartConfirmation = false },
            title = { Text("Start network monitoring?") },
            text = {
                Text(
                    "CellShield will periodically read cellular information while its foreground service is active. " +
                        "This uses battery. Observations stay on this device."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showStartConfirmation = false
                    viewModel.startScanning()
                }) { Text("Start monitoring") }
            },
            dismissButton = {
                TextButton(onClick = { showStartConfirmation = false }) { Text("Not now") }
            }
        )
    }
}

@Composable
private fun OverviewScreen(
    modifier: Modifier,
    isScanning: Boolean,
    result: DetectionResult?,
    status: String,
    history: List<DetectionEvent>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenResponseGuide: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "Cellular security,",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "without sending your network data to a cloud account.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            MonitoringCard(
                isScanning = isScanning,
                result = result,
                status = status,
                onStart = onStart,
                onStop = onStop,
                onOpenResponseGuide = onOpenResponseGuide
            )
        }
        item {
            SectionHeading("Current network", "Latest information reported by Android")
        }
        item { NetworkSummaryCard(result) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SectionHeading("Recent activity", "Stored locally on this device")
                TextButton(onClick = onOpenHistory) { Text("View all") }
            }
        }
        if (history.isEmpty()) {
            item {
                EmptyState(
                    title = "Nothing recorded yet",
                    body = "Session events and notable anomaly observations will appear here."
                )
            }
        } else {
            items(history.take(3), key = { it.id }) { event ->
                HistoryEventCard(event)
            }
        }
        item {
            NoteCard(
                title = "A careful interpretation",
                body = "CellShield reports observable network anomalies. A weak indicator is not proof of a fake base station, and no warning does not guarantee that a network is safe."
            )
        }
    }
}

@Composable
private fun MonitoringCard(
    isScanning: Boolean,
    result: DetectionResult?,
    status: String,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenResponseGuide: () -> Unit
) {
    val hasError = result?.errorMessage != null
    val hasNoUsableCells = result != null && result.cellCount == 0
    val risk = result?.riskLevel?.coerceIn(0, 2) ?: 0
    val indicatorColor = when {
        hasError -> MaterialTheme.colorScheme.error
        risk > 0 -> Color(0xFFC59A57)
        isScanning && !hasNoUsableCells -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val headline = when {
        hasError -> "Observation unavailable"
        !isScanning -> "Monitoring paused"
        result == null -> "Collecting observations"
        hasNoUsableCells -> "Insufficient cell data"
        risk == 0 -> "No weak indicators observed"
        risk == 1 -> "Weak indicator observed"
        else -> "Multiple weak indicators observed"
    }
    val explanation = when {
        hasError -> result?.errorMessage ?: "Android did not return cellular data."
        !isScanning -> "Start monitoring to collect on-device cellular observations."
        result == null -> "Waiting for the first cellular observation."
        hasNoUsableCells -> result.detectionReasons.firstOrNull()
            ?: "Android did not expose a usable cell identity. This assessment is inconclusive."
        risk == 0 -> "The latest usable observations did not trigger the current weak-indicator rules."
        else -> result.detectionReasons.firstOrNull()
            ?: "One or more weak network indicators were observed. Further validation is required."
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "MONITORING STATUS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified
                )
                Spacer(Modifier.weight(1f))
                StatusPill(
                    label = if (isScanning) "ACTIVE" else "PAUSED",
                    color = if (isScanning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = when {
                        hasError -> Icons.Filled.Warning
                        risk > 0 -> Icons.Filled.Info
                        isScanning -> Icons.Filled.Shield
                        else -> Icons.Filled.Pause
                    },
                    contentDescription = null,
                    tint = indicatorColor,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        headline,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        explanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (result != null && !hasError && !hasNoUsableCells) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Indicator score",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "$risk / 2",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                LinearProgressIndicator(
                    progress = risk / 2f,
                    modifier = Modifier.fillMaxWidth(),
                    color = indicatorColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
                Text(
                    "This is a heuristic indicator score, not a probability or confidence rating.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (isScanning) "Monitoring is running" else "Monitoring is off",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        status,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isScanning) {
                    Button(onClick = onStop) {
                        Icon(Icons.Filled.Stop, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Stop")
                    }
                } else {
                    Button(onClick = onStart) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Start")
                    }
                }
            }
            if (risk > 0) {
                TextButton(onClick = onOpenResponseGuide) {
                    Text("Review response guidance")
                }
            }
        }
    }
}

@Composable
private fun NetworkSummaryCard(result: DetectionResult?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            MetricRow("Serving operator", result?.networkOperator?.takeIf { it.isNotBlank() && it != "Unknown" } ?: "Not reported")
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    label = "Visible cells",
                    value = result?.cellCount?.toString() ?: "—",
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    label = "Registered",
                    value = result?.registeredCellCount?.toString() ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                "Cell information is supplied by Android and may be incomplete or restricted by the device, carrier, or OS version.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NetworkScreen(
    modifier: Modifier,
    result: DetectionResult?,
    isScanning: Boolean
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Network observations", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Cell details returned by the Android telephony API.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            NetworkSummaryCard(result)
        }
        if (result?.errorMessage != null) {
            item {
                EmptyState(
                    title = "Observation unavailable",
                    body = result?.errorMessage ?: "Android did not return cellular information."
                )
            }
        } else if (result?.cellDetails.isNullOrEmpty()) {
            item {
                EmptyState(
                    title = if (isScanning) "Waiting for cell data" else "No observations available",
                    body = if (isScanning) {
                        "The device has not returned a usable cell record yet. Some phones expose limited neighbour-cell information."
                    } else {
                        "Start monitoring to request cellular observations from Android."
                    }
                )
            }
        } else {
            items(result!!.cellDetails, key = { "${it.type}-${it.cellId}-${it.index}" }) { cell ->
                CellObservationCard(cell)
            }
        }
        if (!result?.detectionReasons.isNullOrEmpty()) {
            item { SectionHeading("Assessment notes", "Context for the current observation") }
            items(result!!.detectionReasons) { reason ->
                NoteCard(title = "Observation", body = reason)
            }
        }
    }
}

@Composable
private fun CellObservationCard(cell: com.cellshield.app.btsdetection.CellDetail) {
    val signal = cell.signalStrength.takeIf { it in -160..-1 }?.let { "$it dBm" } ?: "Unavailable"
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(cell.type, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (cell.isRegistered) "Registered serving cell" else "Visible neighbour cell",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = if (cell.isRegistered) "REGISTERED" else "VISIBLE",
                    color = if (cell.isRegistered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            MetricRow("Cell identity", cell.cellId)
            MetricRow("PLMN", if (cell.mcc == "Unknown" || cell.mnc == "Unknown") "Not reported" else cell.mcc + cell.mnc)
            MetricRow("Signal", signal)
            if (cell.additionalInfo.isNotBlank()) {
                Text(
                    cell.additionalInfo,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryScreen(
    modifier: Modifier,
    history: List<DetectionEvent>,
    viewModel: DashboardViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showDatePicker by remember { mutableStateOf(false) }
    var exportFormat by remember { mutableStateOf("PDF") }
    var showExportMenu by remember { mutableStateOf(false) }
    val dateRange = rememberDateRangePickerState()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Activity history", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "Session records and anomaly observations",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { showExportMenu = true }) {
                    Icon(Icons.Filled.Share, contentDescription = "Export history")
                }
                DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Export as PDF") },
                        onClick = { exportFormat = "PDF"; showExportMenu = false; showDatePicker = true }
                    )
                    DropdownMenuItem(
                        text = { Text("Export as text") },
                        onClick = { exportFormat = "TXT"; showExportMenu = false; showDatePicker = true }
                    )
                }
            }
        }
        if (history.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = "No history yet",
                    body = "Start monitoring. CellShield will keep session records and rate-limited anomaly observations on this device."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(history, key = { it.id }) { event -> HistoryEventCard(event) }
            }
        }
    }

    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = dateRange.selectedStartDateMillis != null && dateRange.selectedEndDateMillis != null,
                    onClick = {
                        val start = dateRange.selectedStartDateMillis
                        val end = dateRange.selectedEndDateMillis
                        showDatePicker = false
                        if (start != null && end != null) {
                            scope.launch {
                                val inclusiveEnd = end + 86_399_999L
                                val file = if (exportFormat == "PDF") {
                                    viewModel.exportHistoryToPdf(start, inclusiveEnd)
                                } else {
                                    viewModel.exportHistoryToTxt(start, inclusiveEnd)
                                }
                                if (file != null) {
                                    shareHistoryFile(context, file)
                                } else {
                                    Toast.makeText(context, "No history found in that date range.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                ) { Text("Export $exportFormat") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(state = dateRange)
        }
    }
}

@Composable
private fun HistoryEventCard(event: DetectionEvent) {
    var expanded by remember(event.id) { mutableStateOf(false) }
    val date = remember(event.timestamp) {
        SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault()).format(Date(event.timestamp))
    }
    Card(
        modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(event.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(
                    label = event.severity.uppercase(),
                    color = when (event.severity.lowercase()) {
                        "high" -> MaterialTheme.colorScheme.error
                        "medium" -> Color(0xFFC59A57)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
            Text(
                event.details,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis
            )
            if (expanded) {
                event.towerId?.let { MetricRow("Cell identity", it) }
                event.signalStrength?.let { MetricRow("Signal", "$it dBm") }
            }
            Text(
                if (expanded) "Show less" else "Details",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SettingsPanel(
    modifier: Modifier,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
    onOpenResponseGuide: () -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    var showClearHistoryConfirmation by remember { mutableStateOf(false) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                "Privacy, permissions and app information.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            SettingsCard(
                icon = Icons.Filled.Lock,
                title = "Private by design",
                body = "Cellular observations and scan history are processed and stored locally. CellShield does not require an account or upload your network history."
            )
        }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text("Required permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        "Location and phone-state access allow Android to expose nearby and serving-cell information. Location is not saved by CellShield.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusPill(
                        label = if (permissionsGranted) "GRANTED" else "ACTION REQUIRED",
                        color = if (permissionsGranted) MaterialTheme.colorScheme.primary else Color(0xFFC59A57)
                    )
                    if (!permissionsGranted) {
                        OutlinedButton(onClick = onRequestPermissions) { Text("Review permissions") }
                    }
                }
            }
        }
        item {
            SettingsCard(
                icon = Icons.Filled.Notifications,
                title = "Notifications",
                body = "CellShield does not issue fake-base-station warnings from unverified weak indicators. You can use this test to check whether Android allows local notifications.",
                action = {
                    OutlinedButton(onClick = {
                        NotificationHelper(context).showHighPriorityAlert(
                            "CellShield notification test",
                            "Local notifications are available on this device."
                        )
                        Toast.makeText(context, "Notification request sent.", Toast.LENGTH_SHORT).show()
                    }) { Text("Send test notification") }
                }
            )
        }
        item {
            SettingsCard(
                icon = Icons.Filled.Info,
                title = "About CellShield",
                body = "Proactive detection and mitigation research for fake base stations. Version " +
                    BuildConfig.VERSION_NAME + ". Detection output is heuristic and cannot independently confirm whether a base station is fake."
            )
        }
        item {
            SettingsCard(
                icon = Icons.Filled.Delete,
                title = "Local history",
                body = "Delete all saved scan-session records and anomaly observations from this device.",
                action = {
                    OutlinedButton(onClick = { showClearHistoryConfirmation = true }) {
                        Text("Clear local history")
                    }
                }
            )
        }
        item {
            SettingsCard(
                icon = Icons.Filled.Info,
                title = "Response guidance",
                body = "Review optional, user-controlled steps for reducing cellular exposure. CellShield will never toggle radio settings automatically.",
                action = {
                    OutlinedButton(onClick = onOpenResponseGuide) { Text("Open response guide") }
                }
            )
        }
        item {
            NoteCard(
                title = "Research limitation",
                body = "Android's public telephony APIs expose only a partial view of cellular networks. Device and carrier behaviour varies. Real detection-performance claims require controlled tests with independently verified ground truth."
            )
        }
    }

    if (showClearHistoryConfirmation) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirmation = false },
            title = { Text("Clear local history?") },
            text = { Text("This permanently deletes all saved scan-session records and anomaly observations from this device. Export anything you want to keep first.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearHistoryConfirmation = false
                    onClearHistory()
                }) { Text("Delete history", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirmation = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    action: (@Composable () -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action?.invoke()
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatusPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun NoteCard(title: String, body: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptyState(title: String, body: String) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            Icons.Filled.RadioButtonUnchecked,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(30.dp)
        )
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun ResponseGuideDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Response guidance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "CellShield currently reports weak indicators only. These observations do not confirm that a fake base station is present."
                )
                Text(
                    "• If you choose to disconnect temporarily, open Airplane mode settings and enable it manually. This disconnects cellular calls, SMS and mobile data."
                )
                Text(
                    "• If your device and carrier provide a 2G network option, review it in Mobile network settings. Disabling 2G may reduce coverage or affect service availability."
                )
                Text(
                    "• A VPN can protect some app internet traffic after its tunnel is established. It does not protect cellular voice, SMS or radio signalling."
                )
                Text(
                    "• If unusual behaviour persists, contact your mobile carrier and record the time and network conditions."
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                openSystemSettings(context, Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            }) { Text("Airplane mode settings") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    openSystemSettings(context, Settings.ACTION_NETWORK_OPERATOR_SETTINGS)
                }) { Text("Mobile network") }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

private fun openSystemSettings(context: Context, action: String) {
    runCatching {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        Toast.makeText(context, "This settings page is not available on this device.", Toast.LENGTH_LONG).show()
    }
}

private fun shareHistoryFile(context: Context, file: File) {
    runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.provider",
            file
        )
        val mimeType = if (file.extension.equals("pdf", ignoreCase = true)) "application/pdf" else "text/plain"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share CellShield history"))
    }.onFailure {
        Toast.makeText(context, "Unable to share the export file.", Toast.LENGTH_LONG).show()
    }
}
