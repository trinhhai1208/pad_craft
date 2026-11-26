package com.personal.padcraft.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF4A6FA5),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEEFB),
    onPrimaryContainer = Color(0xFF1E3A5F),
    secondary = Color(0xFF7BC96F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEAD3),
    onSecondaryContainer = Color(0xFF28422B),
    tertiary = Color(0xFFF48FB1),
    background = Color(0xFFFFFBF4),
    onBackground = Color(0xFF2A3447),
    surface = Color(0xFFFFFDF8),
    onSurface = Color(0xFF2A3447),
    surfaceVariant = Color(0xFFF3EFE6),
    onSurfaceVariant = Color(0xFF566176)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9AC6F7),
    onPrimary = Color(0xFF112640),
    primaryContainer = Color(0xFF273959),
    onPrimaryContainer = Color(0xFFDCEEFB),
    secondary = Color(0xFF8CE08F),
    onSecondary = Color(0xFF163319),
    secondaryContainer = Color(0xFF243B28),
    onSecondaryContainer = Color(0xFFDCEAD3),
    tertiary = Color(0xFFF7B2C4),
    background = Color(0xFF171C2B),
    onBackground = Color(0xFFF2F4F8),
    surface = Color(0xFF1F263A),
    onSurface = Color(0xFFF2F4F8),
    surfaceVariant = Color(0xFF2A324B),
    onSurfaceVariant = Color(0xFFC4CBDA)
)

@Composable
fun PadCraftTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
