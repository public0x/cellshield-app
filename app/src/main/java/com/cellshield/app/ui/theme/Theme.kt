package com.cellshield.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Cyan,
    secondary = LightBlue,
    background = DarkBlue,
    surface = DeepBlue,
    surfaceVariant = SurfaceBlue,
    onPrimary = DarkBlue,
    onSecondary = DarkBlue,
    onBackground = Color(0xFFE8EFEC),
    onSurface = Color(0xFFE8EFEC),
    onSurfaceVariant = LightBlue,
    outline = Color(0xFF52636A),
    error = ErrorRed
)

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF416B5C),
    secondary = Color(0xFF617A78),
    background = Color(0xFFF3F6F3),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE8EEEA),
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Color(0xFF1B2925),
    onSurface = Color(0xFF1B2925),
    onSurfaceVariant = Color(0xFF52635D),
    outline = Color(0xFFB5C2BB),
    error = Color(0xFFB64F49)
)

@Composable
fun CellShieldTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = Typography,
        content = content
    )
}
