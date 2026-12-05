package com.festivalgpt.familymeds

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 색 원칙: 바탕은 따뜻한 종이색, 글자는 먹색, 강조색은 짙은 초록 하나(주 버튼·선택·연속일).
 * 가족 색은 "누구 것인지" 표시에만 쓰고 채도를 낮췄다.
 */
@Immutable
data class Palette(
    val paper: Color,
    val paper2: Color,
    val paper3: Color,
    val rule: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val danger: Color,
    val members: List<Color>,
    val membersSoft: List<Color>,
) {
    fun member(i: Int) = members[Math.floorMod(i, members.size)]
    fun memberSoft(i: Int) = membersSoft[Math.floorMod(i, membersSoft.size)]
}

val LightPalette = Palette(
    paper = Color(0xFFF6F4EE),
    paper2 = Color(0xFFEDEAE1),
    paper3 = Color(0xFFE1DDD1),
    rule = Color(0xFFDAD5C8),
    ink = Color(0xFF1C1F1D),
    ink2 = Color(0xFF474C49),
    ink3 = Color(0xFF676D69),
    accent = Color(0xFF2F6B55),
    onAccent = Color(0xFFFFFFFF),
    accentSoft = Color(0xFFD5E6DC),
    danger = Color(0xFFB3261E),
    members = listOf(
        Color(0xFFC0624A), Color(0xFF3D76A3), Color(0xFFB58A2A),
        Color(0xFF86568A), Color(0xFF5B8648), Color(0xFF5E6978),
    ),
    membersSoft = listOf(
        Color(0xFFF3DDD5), Color(0xFFD9E6F0), Color(0xFFF1E6CC),
        Color(0xFFEBDDEA), Color(0xFFDDE9D6), Color(0xFFE0E3E8),
    ),
)

val DarkPalette = Palette(
    paper = Color(0xFF131614),
    paper2 = Color(0xFF1C201E),
    paper3 = Color(0xFF282D2A),
    rule = Color(0xFF323834),
    ink = Color(0xFFE7E9E5),
    ink2 = Color(0xFFC0C5C1),
    ink3 = Color(0xFF959B97),
    accent = Color(0xFF86C9AD),
    onAccent = Color(0xFF0E2A1F),
    accentSoft = Color(0xFF223B31),
    danger = Color(0xFFF2867C),
    members = listOf(
        Color(0xFFE59A85), Color(0xFF86B4DA), Color(0xFFDDBB6A),
        Color(0xFFC39AC6), Color(0xFF9BC587), Color(0xFFA3ADBB),
    ),
    membersSoft = listOf(
        Color(0xFF3D2A24), Color(0xFF233444), Color(0xFF3A3220),
        Color(0xFF362838), Color(0xFF26361F), Color(0xFF2C3139),
    ),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** 큰 글씨 모드 여부. 글자 말고도 체크 버튼 같은 누르는 곳을 키울 때 쓴다. */
val LocalBigText = staticCompositionLocalOf { false }

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

private fun style(size: Int, line: Float, weight: FontWeight, tracking: Double = -0.01) = TextStyle(
    fontFamily = Pretendard,
    fontSize = size.sp,
    lineHeight = (size * line).sp,
    fontWeight = weight,
    letterSpacing = tracking.em,
)

private val AppTypography = Typography(
    displayLarge = style(40, 1.15f, FontWeight.Bold, -0.03),
    displayMedium = style(32, 1.2f, FontWeight.Bold, -0.03),
    displaySmall = style(28, 1.2f, FontWeight.Bold, -0.02),
    headlineLarge = style(26, 1.25f, FontWeight.Bold, -0.02),
    headlineMedium = style(24, 1.3f, FontWeight.Bold, -0.02),
    headlineSmall = style(22, 1.35f, FontWeight.Bold, -0.02),
    titleLarge = style(20, 1.35f, FontWeight.Bold, -0.02),
    titleMedium = style(17, 1.4f, FontWeight.SemiBold),
    titleSmall = style(15, 1.4f, FontWeight.SemiBold),
    bodyLarge = style(17, 1.5f, FontWeight.Normal),
    bodyMedium = style(15, 1.5f, FontWeight.Normal),
    bodySmall = style(13, 1.45f, FontWeight.Normal, 0.0),
    labelLarge = style(15, 1.3f, FontWeight.SemiBold, 0.0),
    labelMedium = style(13, 1.3f, FontWeight.SemiBold, 0.0),
    labelSmall = style(12, 1.3f, FontWeight.SemiBold, 0.01),
)

/** 큰 글씨 모드에서 글자에 곱하는 배율 (휴대폰 글꼴 크기 설정 위에 추가로 곱함) */
const val BIG_TEXT_SCALE = 1.3f

@Composable
fun FamilyMedsTheme(bigText: Boolean, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.ink,
            secondary = p.ink2, background = p.paper, onBackground = p.ink, surface = p.paper, onSurface = p.ink,
            surfaceVariant = p.paper2, onSurfaceVariant = p.ink2, surfaceContainer = p.paper2,
            surfaceContainerHigh = p.paper2, surfaceContainerHighest = p.paper3, surfaceContainerLow = p.paper,
            outline = p.ink3, outlineVariant = p.rule, error = p.danger,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.ink,
            secondary = p.ink2, background = p.paper, onBackground = p.ink, surface = p.paper, onSurface = p.ink,
            surfaceVariant = p.paper2, onSurfaceVariant = p.ink2, surfaceContainer = p.paper2,
            surfaceContainerHigh = p.paper2, surfaceContainerHighest = p.paper3, surfaceContainerLow = p.paper,
            outline = p.ink3, outlineVariant = p.rule, error = p.danger,
        )
    }
    val density = LocalDensity.current
    val scaled = if (bigText) Density(density.density, density.fontScale * BIG_TEXT_SCALE) else density
    CompositionLocalProvider(LocalPalette provides p, LocalDensity provides scaled, LocalBigText provides bigText) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography) {
            // 색을 따로 주지 않은 글자·아이콘은 먹색 (다크 모드에서 검은 글자가 되지 않도록)
            CompositionLocalProvider(LocalContentColor provides p.ink, content = content)
        }
    }
}
