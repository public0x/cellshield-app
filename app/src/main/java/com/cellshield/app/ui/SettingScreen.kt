package com.cellshield.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.cellshield.app.NotificationHelper
import com.cellshield.app.ui.theme.Cyan
import com.cellshield.app.ui.theme.LightBlue
import com.cellshield.app.ui.theme.SurfaceBlue

@Composable
fun SettingsScreen(navController: NavController) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("CellShield Settings", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceBlue)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.PrivacyTip, contentDescription = null, tint = Cyan)
                Text("Private by design", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text("CellShield runs detection on this device. No account is required. Detection history is stored locally. Your location is not uploaded or shared with other users.", color = LightBlue)
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceBlue)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Notifications, contentDescription = null, tint = Cyan)
                Text("Notifications", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text("Detection notifications are generated on this device. Android notification permission may be required.", color = LightBlue)
                OutlinedButton(onClick = {
                    NotificationHelper(context).showHighPriorityAlert("CellShield test notification", "Local notifications are working.")
                    Toast.makeText(context, "Test notification requested", Toast.LENGTH_SHORT).show()
                }) { Text("Send test notification") }
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = SurfaceBlue)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Info, contentDescription = null, tint = Cyan)
                Text("About CellShield", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text("Proactive detection and mitigation of fake base stations in cellular networks.", color = LightBlue)
                Text("Detection results are heuristic indicators, not proof that a base station is fake or safe.", color = LightBlue)
                Text("Version 1.0", color = LightBlue)
            }
        }
    }
}
