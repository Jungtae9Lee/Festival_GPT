package com.festivalgpt.ladder

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Color(0xFFE5602A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCC),
    onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Color(0xFF6B5B4E),
    secondaryContainer = Color(0xFFF7DCCB),
    onSecondaryContainer = Color(0xFF2B160A),
    background = Color(0xFFFFF8F0),
    surface = Color(0xFFFFF8F0),
    surfaceContainer = Color(0xFFF8EDE3),
    surfaceContainerHigh = Color(0xFFF2E6DB),
    onSurface = Color(0xFF221A15),
    onSurfaceVariant = Color(0xFF6E5D52),
    outline = Color(0xFFA08C80),
    outlineVariant = Color(0xFFDCC8BB),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB596),
    onPrimary = Color(0xFF5A1C00),
    primaryContainer = Color(0xFF7E2C08),
    onPrimaryContainer = Color(0xFFFFDBCC),
    secondary = Color(0xFFD9C2B4),
    secondaryContainer = Color(0xFF55402F),
    onSecondaryContainer = Color(0xFFF7DCCB),
    background = Color(0xFF1A1612),
    surface = Color(0xFF1A1612),
    surfaceContainer = Color(0xFF26201B),
    surfaceContainerHigh = Color(0xFF312A24),
    onSurface = Color(0xFFF0E0D6),
    onSurfaceVariant = Color(0xFFD3C2B7),
    outline = Color(0xFF9C8C82),
    outlineVariant = Color(0xFF52443B),
)

/** 참가자별 경로 색 (밝은/어두운 배경 모두에서 잘 보이는 채도) */
val PlayerColorsLight = listOf(
    Color(0xFFE5482A), Color(0xFF1E88E5), Color(0xFF2E9E4F), Color(0xFF8E44AD),
    Color(0xFFF39C12), Color(0xFF00897B), Color(0xFFD81B60), Color(0xFF5D4037),
)
val PlayerColorsDark = listOf(
    Color(0xFFFF8A65), Color(0xFF64B5F6), Color(0xFF81C784), Color(0xFFCE93D8),
    Color(0xFFFFD54F), Color(0xFF4DD0C4), Color(0xFFF48FB1), Color(0xFFBCAAA4),
)

@Composable
fun playerColors(): List<Color> = if (isSystemInDarkTheme()) PlayerColorsDark else PlayerColorsLight

@Composable
fun LadderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        content = content,
    )
}
