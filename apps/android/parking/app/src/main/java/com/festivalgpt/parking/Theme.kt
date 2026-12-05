package com.festivalgpt.parking

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 주차장 표지판에서 가져온 팔레트: 콘크리트 회색 바탕 + 먹색 글자 + 강조색은 안전 노랑 하나.
 * 노랑은 면(층 표지, 주 버튼)에만 쓰고 글자에는 쓰지 않는다(밝은 바탕에서 대비 부족).
 */
@Immutable
data class Palette(
    val bg: Color,
    val surface: Color,
    val surface2: Color,
    val line: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
    val isDark: Boolean,
)

val LightPalette = Palette(
    bg = Color(0xFFF2F1EE),
    surface = Color(0xFFFBFAF8),
    surface2 = Color(0xFFE6E4DF),
    line = Color(0xFFD9D6CF),
    ink = Color(0xFF17181A),
    ink2 = Color(0xFF45474B),
    ink3 = Color(0xFF66686D),
    accent = Color(0xFFFFC31F),
    onAccent = Color(0xFF17181A),
    danger = Color(0xFFB3261E),
    isDark = false,
)

val DarkPalette = Palette(
    bg = Color(0xFF111213),
    surface = Color(0xFF1B1C1E),
    surface2 = Color(0xFF26272A),
    line = Color(0xFF34363A),
    ink = Color(0xFFECEBE8),
    ink2 = Color(0xFFC2C1BD),
    ink3 = Color(0xFF94938F),
    accent = Color(0xFFFFC93D),
    onAccent = Color(0xFF17181A),
    danger = Color(0xFFF2867C),
    isDark = true,
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_extrabold, FontWeight.ExtraBold),
)

object Type {
    private val base = TextStyle(fontFamily = Pretendard, letterSpacing = (-0.01).em, fontFeatureSettings = "tnum")
    /** 층 표시: 카드 안에서 가장 큰 글자 */
    val floor = base.copy(fontSize = 84.sp, lineHeight = 84.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.04).em)
    val zone = base.copy(fontSize = 44.sp, lineHeight = 48.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em)
    val display = base.copy(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em)
    val title = base.copy(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em)
    val heading = base.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val body = base.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal)
    val label = base.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.em)
    val caption = base.copy(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.em)
    val timer = base.copy(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em)
}

@Composable
fun ParkingTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(
        primary = p.accent, onPrimary = p.onAccent, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.ink2,
        surfaceContainerHigh = p.surface, outline = p.line, error = p.danger,
    ) else lightColorScheme(
        primary = p.ink, onPrimary = p.surface, background = p.bg, onBackground = p.ink,
        surface = p.surface, onSurface = p.ink, surfaceVariant = p.surface2, onSurfaceVariant = p.ink2,
        surfaceContainerHigh = p.surface, outline = p.line, error = p.danger,
    )
    // 모든 슬롯을 같은 단위(em 자간)로 채운다. 단위가 섞이면 TextField 라벨 보간에서 예외가 난다.
    val typography = Typography(
        displayLarge = Type.display, displayMedium = Type.display, displaySmall = Type.display,
        headlineLarge = Type.title, headlineMedium = Type.title, headlineSmall = Type.title,
        titleLarge = Type.title, titleMedium = Type.heading, titleSmall = Type.label,
        bodyLarge = Type.body, bodyMedium = Type.body.copy(fontSize = 15.sp), bodySmall = Type.caption,
        labelLarge = Type.label, labelMedium = Type.caption, labelSmall = Type.caption.copy(fontSize = 11.sp),
    )
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
