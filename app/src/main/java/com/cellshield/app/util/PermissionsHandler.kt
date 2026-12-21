// app/src/main/java/com/cellshield/app/util/PermissionsHandler.kt

package com.cellshield.app.util

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun rememberBTSPermissionsState(
    onPermissionsResult: (Boolean) -> Unit
): BTSPermissionsState {
    val context = LocalContext.current

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.READ_PHONE_STATE)
        }
    }

    val optionalPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Android permission changes are external to Compose, so keep an explicit
    // state and refresh it when the permission launcher returns.
    fun checkRequiredPermissions(): Boolean {
        val hasLocation =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        val hasPhoneState =
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

        return hasLocation && hasPhoneState
    }

    var hasRequiredPermissions by remember {
        mutableStateOf(checkRequiredPermissions())
    }

    // Permissions can be changed in Android Settings while CellShield is in the
    // background. Refresh the state when the Activity returns to the foreground.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasRequiredPermissions = checkRequiredPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissionsMap ->
        // Check if required permissions were granted
        val hasLocation = (permissionsMap[Manifest.permission.ACCESS_FINE_LOCATION] == true) ||
                (permissionsMap[Manifest.permission.ACCESS_COARSE_LOCATION] == true)

        val hasPhoneState = permissionsMap[Manifest.permission.READ_PHONE_STATE] == true

        // Re-check the actual OS permission state rather than relying only
        // on the result map (which may omit permissions not shown by Android).
        val granted = checkRequiredPermissions()
        hasRequiredPermissions = granted
        onPermissionsResult(granted)
    }

    return remember(hasRequiredPermissions) {
        BTSPermissionsState(
            hasPermissions = hasRequiredPermissions,
            requestPermissions = {
                launcher.launch((requiredPermissions + optionalPermissions).toTypedArray())
            }
        )
    }
}

data class BTSPermissionsState(
    val hasPermissions: Boolean,
    val requestPermissions: () -> Unit
)