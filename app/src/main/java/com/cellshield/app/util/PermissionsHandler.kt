// Create this file: app/src/main/java/com/cellshield/app/util/PermissionsHandler.kt

package com.cellshield.app.util

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

@Composable
fun rememberBTSPermissionsState(
    onPermissionsResult: (Boolean) -> Unit
): BTSPermissionsState {
    val context = LocalContext.current

    val permissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    var permissionsGranted by remember {
        mutableStateOf(
            permissions.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsMap ->
        val allGranted = permissionsMap.values.all { it }
        permissionsGranted = allGranted
        onPermissionsResult(allGranted)
    }

    return remember {
        BTSPermissionsState(
            hasPermissions = permissionsGranted,
            requestPermissions = { launcher.launch(permissions.toTypedArray()) }
        )
    }
}

data class BTSPermissionsState(
    val hasPermissions: Boolean,
    val requestPermissions: () -> Unit
)