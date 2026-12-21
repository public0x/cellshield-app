package com.cellshield.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cellshield.app.ui.DashboardScreen
import com.cellshield.app.ui.theme.CellShieldTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CellShieldTheme {
                AppNavigator()
            }
        }
    }
}

/**
 * CellShield is moving to an offline-first, account-free experience.
 * The dashboard is now the launcher destination; authentication and
 * onboarding screens are no longer part of the active navigation flow.
 */
@Composable
fun AppNavigator() {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = Screen.Dashboard.route
    ) {
        composable(Screen.Dashboard.route) {
            DashboardScreen(navController)
        }
    }
}
