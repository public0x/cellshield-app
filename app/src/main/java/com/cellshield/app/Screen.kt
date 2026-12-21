package com.cellshield.app

sealed class Screen(val route: String) {
    object Dashboard : Screen("dashboard")
}
