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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * 색 원칙 (v0.5): 오마이디자인(oh-my-design.kr)에 보관된 **네이버페이** 디자인 시스템의 토큰을 따른다.
 *  - 바탕 흰색 #FFFFFF, 면 #F6F8FA·#EDEFF2(회색은 푸른 기 도는 중립 회색, 베이지 없음)
 *  - 글자 #1E1E23 / #404048 / #767678 / #929294
 *  - 주색 Green 600 #0B9552(버튼 채움, 흰 글자 3.9:1 — 17sp 굵은 글자 기준 통과), 옅은 면 Green 100 #EEF9F3·Green 200 #E3F6ED
 *  - 선 #DCDEE0(입력·고리) / #EFEFF0(구분선), 오류는 #FF5252를 흰 바탕 4.5:1에 맞춰 #D93A3A로 어둡게
 * 다크 모드는 네이버페이에 정의가 없어 같은 위계로 직접 만들었다.
 * 가족 색 6가지는 색약 안전 팔레트(Okabe–Ito)를 바탕으로 주색 초록을 빼고 명도를 고르게 맞췄다.
 */
@Immutable
data class Palette(
    /** 화면 바탕 */
    val paper: Color,
    /** 옅은 면(입력창·안내 상자·구역 사이 띠) */
    val paper2: Color,
    /** 진한 면(진행 막대 바탕·비활성 버튼) */
    val paper3: Color,
    /** 구분선 */
    val rule: Color,
    /** 컨트롤 테두리(체크 고리 등) */
    val line: Color,
    val ink: Color,
    val ink2: Color,
    val ink3: Color,
    /** 자리 표시 글자·꺼진 아이콘 */
    val ink4: Color,
    val accent: Color,
    val onAccent: Color,
    /** 작은 초록 글자 (흰 바탕 4.5:1) */
    val accentText: Color,
    val accentSoft: Color,
    val accentSoft2: Color,
    val danger: Color,
    /** 아바타 얼굴색 */
    val face: Color,
    val members: List<Color>,
    val membersSoft: List<Color>,
) {
    fun member(i: Int) = members[Math.floorMod(i, members.size)]
    fun memberSoft(i: Int) = membersSoft[Math.floorMod(i, membersSoft.size)]
}

private val MembersLight = listOf(
    Color(0xFFD55E00), // 주홍
    Color(0xFF1F6FC0), // 파랑
    Color(0xFFB27C00), // 호박
    Color(0xFFB04F93), // 자주
    Color(0xFF2E97CF), // 하늘
    Color(0xFF66707C), // 회청
)
private val MembersDark = listOf(
    Color(0xFFFF8F4D), Color(0xFF6FA6F2), Color(0xFFF2BE3C),
    Color(0xFFE48BCB), Color(0xFF8AD2F6), Color(0xFFAAB3BE),
)

val LightPalette = Palette(
    paper = Color(0xFFFFFFFF),
    paper2 = Color(0xFFF6F8FA),
    paper3 = Color(0xFFEDEFF2),
    rule = Color(0xFFEFEFF0),
    line = Color(0xFFDCDEE0),
    ink = Color(0xFF1E1E23),
    ink2 = Color(0xFF404048),
    ink3 = Color(0xFF767678),
    ink4 = Color(0xFF929294),
    accent = Color(0xFF0B9552),
    onAccent = Color(0xFFFFFFFF),
    accentText = Color(0xFF08804A),
    accentSoft = Color(0xFFEEF9F3),
    accentSoft2 = Color(0xFFE3F6ED),
    danger = Color(0xFFD93A3A),
    face = Color(0xFFFFFFFF),
    members = MembersLight,
    membersSoft = MembersLight.map { lerp(Color.White, it, 0.14f) },
)

val DarkPalette = Palette(
    paper = Color(0xFF141517),
    paper2 = Color(0xFF1E2023),
    paper3 = Color(0xFF2A2D31),
    rule = Color(0xFF26282C),
    line = Color(0xFF3A3D42),
    ink = Color(0xFFF2F3F5),
    ink2 = Color(0xFFC9CBD0),
    ink3 = Color(0xFF9A9CA3),
    ink4 = Color(0xFF6E7177),
    accent = Color(0xFF2FCB7A),
    onAccent = Color(0xFF05240F),
    accentText = Color(0xFF3DD68C),
    accentSoft = Color(0xFF132A1E),
    accentSoft2 = Color(0xFF173A28),
    danger = Color(0xFFFF7070),
    face = Color(0xFFF2F3F5),
    members = MembersDark,
    membersSoft = MembersDark.map { lerp(Color(0xFF141517), it, 0.22f) },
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
    headlineLarge = style(26, 1.3f, FontWeight.Bold, -0.025),
    headlineMedium = style(24, 1.3f, FontWeight.Bold, -0.02),
    headlineSmall = style(22, 1.35f, FontWeight.Bold, -0.02),
    titleLarge = style(19, 1.35f, FontWeight.Bold, -0.02),
    titleMedium = style(17, 1.4f, FontWeight.SemiBold),
    titleSmall = style(15, 1.4f, FontWeight.SemiBold),
    bodyLarge = style(17, 1.5f, FontWeight.Normal),
    bodyMedium = style(15, 1.5f, FontWeight.Normal),
    bodySmall = style(13, 1.45f, FontWeight.Normal, 0.0),
    labelLarge = style(15, 1.3f, FontWeight.SemiBold, -0.01),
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
            outline = p.line, outlineVariant = p.rule, error = p.danger,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.ink,
            secondary = p.ink2, background = p.paper, onBackground = p.ink, surface = p.paper, onSurface = p.ink,
            surfaceVariant = p.paper2, onSurfaceVariant = p.ink2, surfaceContainer = p.paper2,
            surfaceContainerHigh = p.paper2, surfaceContainerHighest = p.paper3, surfaceContainerLow = p.paper,
            outline = p.line, outlineVariant = p.rule, error = p.danger,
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
