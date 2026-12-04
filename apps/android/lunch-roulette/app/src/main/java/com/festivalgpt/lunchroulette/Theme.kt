package com.festivalgpt.lunchroulette

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFFD9480F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCC),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondaryContainer = Color(0xFFFFE8B0),
    onSecondaryContainer = Color(0xFF2B2118),
    background = Color(0xFFFFFBF5),
    onBackground = Color(0xFF2B2118),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF2B2118),
    surfaceVariant = Color(0xFFF3E6DC),
    onSurfaceVariant = Color(0xFF52443C),
    surfaceContainerHigh = Color(0xFFF7ECE4),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB59A),
    onPrimary = Color(0xFF5A1A00),
    primaryContainer = Color(0xFF7F2B05),
    onPrimaryContainer = Color(0xFFFFDBCC),
    secondaryContainer = Color(0xFF5A4316),
    onSecondaryContainer = Color(0xFFFFE8B0),
    background = Color(0xFF1A1512),
    onBackground = Color(0xFFEFE0D7),
    surface = Color(0xFF1A1512),
    onSurface = Color(0xFFEFE0D7),
    surfaceVariant = Color(0xFF3A302A),
    onSurfaceVariant = Color(0xFFD7C2B8),
    surfaceContainerHigh = Color(0xFF2A221E),
)

@Composable
fun LunchRouletteTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
