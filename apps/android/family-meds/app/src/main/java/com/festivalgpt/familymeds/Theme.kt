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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.LineHeightStyle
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
 * 가족 색 8가지 (v0.6): 주황·파랑·노랑·분홍·하늘·회청·보라·청록. 노랑은 겨자색이 아닌 선명한 노랑.
 *  - [members]: 고르는 동그라미·옷·막대에 쓰는 진한 색
 *  - [membersBg]: 얼굴 동그라미 바탕. v0.5(14%)보다 진하게 섞어 고른 색이 바탕에 분명히 보인다
 *  - [membersInk]: 바탕 위 글자(이름 첫 글자)용 어두운 색 — 노랑도 읽히게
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
    /** 아바타 얼굴색 · 스위치 손잡이 */
    val face: Color,
    /** v0.7 스타일 토큰: 카드·대화상자 면 */
    val surface: Color = paper,
    /** 주 버튼 면 / 글자 */
    val primary: Color = accent,
    val onPrimary: Color = onAccent,
    /** 선택 면 위 글자 */
    val onSelected: Color = accentText,
    /** 완료 글자·아이콘 / 면 */
    val done: Color = accentText,
    val doneFill: Color = accentSoft2,
    /** (round2) 위험 버튼 면 위 글자. 다크의 밝은 빨강 위에는 흰 글자가 2.7:1이라 어두운 글자 */
    val onDanger: Color = Color.White,
    /** 경고 글자 / 면 */
    val warning: Color = danger,
    val warningFill: Color = paper2,
    /** 입력 경계 */
    val outline: Color = line,
    val members: List<Color>,
    val membersBg: List<Color>,
    val membersInk: List<Color>,
) {
    fun member(i: Int) = members[Math.floorMod(i, members.size)]
    fun memberBg(i: Int) = membersBg[Math.floorMod(i, membersBg.size)]
    fun memberInk(i: Int) = membersInk[Math.floorMod(i, membersInk.size)]
    /** 가족 색으로 칠한 면 위의 체크 표시 색 (노랑 위에서는 어두운 색) */
    fun onMember(i: Int) = if (member(i).luminance() > 0.5f) Color(0xFF1E1E23) else Color.White
}

/** 저장 값(Member.color)은 이 목록의 번호. 0~5는 v0.5와 같은 계열(호박→노랑)이라 기존 가족 색이 크게 바뀌지 않는다. */
val MemberColorNames = listOf("주황", "파랑", "노랑", "분홍", "하늘", "회청", "보라", "청록")

private val MembersLight = listOf(
    Color(0xFFF2711C), // 주황
    Color(0xFF2F6BDB), // 파랑
    Color(0xFFFFC21A), // 노랑
    Color(0xFFE04F98), // 분홍
    Color(0xFF27A9E8), // 하늘
    Color(0xFF66707C), // 회청
    Color(0xFF8A5CD6), // 보라
    Color(0xFF11A69A), // 청록
)
private val MembersInkLight = listOf(
    Color(0xFFA9440A), Color(0xFF1F4FAE), Color(0xFF7A5600), Color(0xFF9E2C66),
    Color(0xFF0B668F), Color(0xFF454C55), Color(0xFF5E35A8), Color(0xFF07665E),
)
private val MembersDark = listOf(
    Color(0xFFFF9A52), Color(0xFF6E9CF2), Color(0xFFFFD234), Color(0xFFF27DB8),
    Color(0xFF5CC4F5), Color(0xFFA7B0BB), Color(0xFFB08CF0), Color(0xFF3FCDBE),
)
private val DarkPaper = Color(0xFF141517)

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
    membersBg = MembersLight.map { lerp(Color.White, it, 0.4f) },
    membersInk = MembersInkLight,
)

val DarkPalette = Palette(
    paper = DarkPaper,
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
    onDanger = Color(0xFF151B18),
    face = Color(0xFFF2F3F5),
    members = MembersDark,
    membersBg = MembersDark.map { lerp(DarkPaper, it, 0.42f) },
    membersInk = MembersDark.map { lerp(Color.White, it, 0.35f) },
)

/**
 * 스타일 3종 색 토큰 (v0.7, 디자인 명세 'nyamnyam-style-spec' 표 그대로). 라이트·다크 각각.
 * 기존 Palette 이름에 맞춰: paper=배경 bg, surface=카드 면, paper2=약한 면 fill, rule=구분선 line, line=컨트롤 테두리(outline),
 * ink=text, ink3=muted, ink2=text와 muted 사이, accent=진행·강조, accentSoft=선택 면 selected.
 */
private class StyleTokens(
    val bg: Long, val surface: Long, val fill: Long, val text: Long, val muted: Long, val line: Long, val outline: Long,
    val primary: Long, val onPrimary: Long, val accent: Long, val selected: Long, val onSelected: Long,
    val done: Long, val doneFill: Long, val warning: Long, val warningFill: Long,
)

private fun tokens(style: AppStyle, dark: Boolean): StyleTokens = when (style) {
    AppStyle.ROUNDED -> if (!dark) StyleTokens(
        0xFFF1F4F2, 0xFFFFFFFF, 0xFFE7EEE9, 0xFF18231D, 0xFF4F6056, 0xFFD9E3DC, 0xFF74867A,
        0xFF17643F, 0xFFFFFFFF, 0xFF1C7149, 0xFFDDEFE3, 0xFF175539, 0xFF245D3C, 0xFFE4F1E8, 0xFF843714, 0xFFFFF0E4,
    ) else StyleTokens(
        0xFF151B18, 0xFF202923, 0xFF2B3930, 0xFFF0F5F1, 0xFFB4C4B9, 0xFF35423A, 0xFF829788,
        0xFF9ADDB3, 0xFF12281B, 0xFF9ADDB3, 0xFF293E31, 0xFFB5EBC9, 0xFFBCE7C7, 0xFF2B3C30, 0xFFFFC096, 0xFF492C21,
    )
    AppStyle.OUTLINED -> if (!dark) StyleTokens(
        0xFFF1F3F2, 0xFFFFFFFF, 0xFFE9EEEA, 0xFF18211B, 0xFF506057, 0xFFD7E1D9, 0xFF74867A,
        0xFF205D43, 0xFFFFFFFF, 0xFF23694A, 0xFFDFEEE5, 0xFF20523C, 0xFF265D43, 0xFFE7F0EA, 0xFF843714, 0xFFFFF0E4,
    ) else StyleTokens(
        0xFF171C19, 0xFF222A25, 0xFF2C3830, 0xFFF0F4F0, 0xFFB4C2B8, 0xFF3A483F, 0xFF829788,
        0xFF9DD1AF, 0xFF14291C, 0xFFA3DBB6, 0xFF304738, 0xFFC2E8CE, 0xFFBBE5CA, 0xFF2C4034, 0xFFFFC096, 0xFF492C21,
    )
    AppStyle.BOLD -> if (!dark) StyleTokens(
        0xFFF5F6F1, 0xFFFCFDF8, 0xFFE9EDE2, 0xFF171C13, 0xFF515A49, 0xFFDDE2D4, 0xFF75816B,
        0xFF1A2315, 0xFFD1F88C, 0xFF477118, 0xFFE4F1CE, 0xFF304C13, 0xFF325520, 0xFFE8F0E0, 0xFF843714, 0xFFFFF0E4,
    ) else StyleTokens(
        0xFF151814, 0xFF1D231A, 0xFF293127, 0xFFF3F6ED, 0xFFB8C1AF, 0xFF384431, 0xFF87977C,
        0xFFB9E66E, 0xFF172212, 0xFFB9E66E, 0xFF344629, 0xFFD0F497, 0xFFC7E6B0, 0xFF2F4228, 0xFFFFC096, 0xFF492C21,
    )
}

/** 스타일·밝기에 맞는 색. 가족 색 8가지는 스타일과 상관없이 같다(바탕 섞기만 표면색 기준). */
fun paletteFor(style: AppStyle, dark: Boolean): Palette {
    val t = tokens(style, dark)
    val base = if (dark) DarkPalette else LightPalette
    val surface = Color(t.surface)
    val text = Color(t.text)
    val muted = Color(t.muted)
    return base.copy(
        paper = Color(t.bg),
        paper2 = Color(t.fill),
        paper3 = lerp(Color(t.fill), Color(t.line), 0.6f),
        rule = Color(t.line),
        line = Color(t.outline),
        ink = text,
        ink2 = lerp(text, muted, 0.55f),
        ink3 = muted,
        ink4 = Color(t.outline),
        accent = Color(t.accent),
        onAccent = if (dark) Color(t.onPrimary) else Color.White,
        accentText = Color(t.accent),
        accentSoft = Color(t.selected),
        accentSoft2 = Color(t.doneFill),
        face = if (dark) base.face else surface,
        membersBg = base.members.map { lerp(surface, it, if (dark) 0.42f else 0.4f) },
        surface = surface,
        primary = Color(t.primary),
        onPrimary = Color(t.onPrimary),
        onSelected = Color(t.onSelected),
        done = Color(t.done),
        doneFill = Color(t.doneFill),
        warning = Color(t.warning),
        warningFill = Color(t.warningFill),
        outline = Color(t.outline),
    )
}

/** 지금 화면 스타일 (v0.7) */
val LocalAppStyle = staticCompositionLocalOf { AppStyle.ROUNDED }

val LocalPalette = staticCompositionLocalOf { LightPalette }

/** 글자가 커진 상태(앱 글자 크기 × 휴대폰 글꼴 크기가 1.3배 이상). 글자 말고도 체크 버튼 같은 누르는 곳을 키울 때 쓴다. */
val LocalBigText = staticCompositionLocalOf { false }

/**
 * 앱 글자 크기를 반영한 Density (v0.7). 대화상자·드롭다운 같은 새 창(Dialog/Popup)은 안쪽에서
 * LocalDensity를 휴대폰 값으로 다시 깔기 때문에, 그 안에서 [AppWindowContent]로 이 값을 다시 씌운다.
 * 글꼴(MaterialTheme.typography)·색(LocalPalette)은 새 창에도 그대로 이어진다.
 */
val LocalAppDensity = staticCompositionLocalOf<Density?> { null }

/** Dialog/Popup 안쪽 내용을 감싼다: 앱 글자 크기 그대로 */
@Composable
fun AppWindowContent(content: @Composable () -> Unit) {
    val d = LocalAppDensity.current
    if (d == null) content() else CompositionLocalProvider(LocalDensity provides d, content = content)
}

val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

/** 앱에 넣은 글꼴 (v0.6). 굵기 두 가지만 넣은 글꼴은 SemiBold 자리에 Bold를 쓴다. 고운돋움·주아는 한 굵기뿐이라 굵게는 휴대폰이 덧그린다. */
fun AppFont.family(): FontFamily = when (this) {
    AppFont.SYSTEM -> FontFamily.Default
    AppFont.PRETENDARD -> Pretendard
    AppFont.NOTO_SANS_KR -> FontFamily(
        Font(R.font.notosanskr_regular, FontWeight.Normal),
        Font(R.font.notosanskr_bold, FontWeight.SemiBold),
        Font(R.font.notosanskr_bold, FontWeight.Bold),
    )
    AppFont.NANUM_GOTHIC -> FontFamily(
        Font(R.font.nanumgothic_regular, FontWeight.Normal),
        Font(R.font.nanumgothic_bold, FontWeight.SemiBold),
        Font(R.font.nanumgothic_bold, FontWeight.Bold),
    )
    AppFont.GOWUN_DODUM -> FontFamily(Font(R.font.gowundodum_regular, FontWeight.Normal))
    AppFont.JUA -> FontFamily(Font(R.font.jua_regular, FontWeight.Normal))
}

/**
 * 글꼴마다 글자 몸집이 달라서 같은 sp라도 크기·줄 간격이 다르게 보인다.
 * 나눔고딕은 글자가 커 보여서 조금 줄인다. 또 나눔고딕·주아는 글꼴 안의 위아래 여백 값(ascent+descent)이 1em뿐이라,
 * Compose 기본(첫 줄 위·끝 줄 아래 여백을 글꼴 값까지 잘라 냄)으로는 제목과 설명이 붙어 보인다 → 자르지 않게 한다.
 */
private fun metricsFix(font: AppFont): Pair<Float, Float> = when (font) {
    AppFont.NANUM_GOTHIC -> 0.95f to 1f
    else -> 1f to 1f
}

private fun style(font: AppFont, family: FontFamily, size: Int, line: Float, weight: FontWeight, tracking: Double = -0.01) = TextStyle(
    fontFamily = family,
    fontSize = (size * metricsFix(font).first).sp,
    lineHeight = (size * line * metricsFix(font).second).sp,
    fontWeight = weight,
    letterSpacing = tracking.em,
    lineHeightStyle = if (font == AppFont.NANUM_GOTHIC || font == AppFont.JUA) LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None) else null,
    // (round2) 한글을 글자 단위가 아니라 어절 단위로 줄바꿈("기록했어 / 요" 방지). 안드로이드 13 이상에서 적용.
    lineBreak = androidx.compose.ui.text.style.LineBreak(
        strategy = androidx.compose.ui.text.style.LineBreak.Strategy.HighQuality,
        strictness = androidx.compose.ui.text.style.LineBreak.Strictness.Strict,
        wordBreak = androidx.compose.ui.text.style.LineBreak.WordBreak.Phrase,
    ),
    // 어절 줄바꿈은 글자의 언어가 한국어일 때만 동작한다 — 휴대폰 언어가 영어여도 앱 글자는 한국어로
    localeList = androidx.compose.ui.text.intl.LocaleList("ko-KR"),
)

/**
 * 주아는 글자 자체가 굵어서 굵게를 덧그리지 않는다.
 * v0.7 스타일별 글자 위계(명세): 제목 24·700(또렷한 목록 28), 본문 16, 보조 14, 또렷한 목록은 본문을 한 단계 굵게.
 * 넣은 글꼴에 500·750·800 굵기가 없어 가장 가까운 굵기(Regular·SemiBold·Bold)로 쓴다.
 */
private fun appTypography(font: AppFont, look: AppStyle): Typography {
    val fam = font.family()
    val jua = font == AppFont.JUA
    val bold = if (jua) FontWeight.Normal else FontWeight.Bold
    val semi = if (jua) FontWeight.Normal else FontWeight.SemiBold
    val reg = FontWeight.Normal
    val body = if (look == AppStyle.BOLD && !jua) FontWeight.SemiBold else reg
    val title = if (look == AppStyle.BOLD) 28 else 24
    return Typography(
        displayLarge = style(font, fam, 44, 1.15f, bold, -0.03),
        displayMedium = style(font, fam, 36, 1.2f, bold, -0.03),
        displaySmall = style(font, fam, 28, 1.2f, bold, -0.02),
        headlineLarge = style(font, fam, title, 1.3f, bold, -0.025),
        headlineMedium = style(font, fam, 24, 1.3f, bold, -0.02),
        headlineSmall = style(font, fam, 22, 1.35f, bold, -0.02),
        titleLarge = style(font, fam, 19, 1.35f, bold, -0.02),
        titleMedium = style(font, fam, 17, 1.4f, semi),
        titleSmall = style(font, fam, 15, 1.4f, semi),
        bodyLarge = style(font, fam, 16, 1.5f, body),
        bodyMedium = style(font, fam, 14, 1.5f, reg),
        bodySmall = style(font, fam, 13, 1.45f, reg, 0.0),
        labelLarge = style(font, fam, 15, 1.3f, semi, -0.01),
        labelMedium = style(font, fam, 13, 1.3f, semi, 0.0),
        labelSmall = style(font, fam, 12, 1.3f, semi, 0.01),
    )
}

/** 스타일별 핵심 숫자 크기(sp): 둥근 36 · 정돈된 32 · 또렷한 44 */
fun keyNumberSize(look: AppStyle): Int = when (look) {
    AppStyle.ROUNDED -> 36
    AppStyle.OUTLINED -> 32
    AppStyle.BOLD -> 44
}

/** 핵심 숫자 글자 모양: 지금 글꼴, 고정폭 숫자 */
fun keyNumberStyle(font: AppFont, look: AppStyle): TextStyle =
    style(font, font.family(), keyNumberSize(look), 1.1f, if (font == AppFont.JUA) FontWeight.Normal else FontWeight.Bold, -0.02)
        .copy(fontFeatureSettings = "tnum")

/** 글꼴·스타일마다 한 번만 만든다 */
private val typographyCache = HashMap<Pair<AppFont, AppStyle>, Typography>()
fun typographyFor(font: AppFont, look: AppStyle = AppStyle.ROUNDED): Typography =
    typographyCache.getOrPut(font to look) { appTypography(font, look) }

/** 지금 글꼴 (v0.7: 핵심 숫자 등 Typography 밖 글자에도 쓰려고) */
val LocalAppFont = staticCompositionLocalOf { AppFont.PRETENDARD }

@Composable
fun FamilyMedsTheme(
    font: AppFont = AppFont.PRETENDARD,
    textSize: TextSize = TextSize.NORMAL,
    look: AppStyle = AppStyle.ROUNDED,
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val p = paletteFor(look, dark)
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.ink,
            secondary = p.ink2, background = p.paper, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
            surfaceVariant = p.paper2, onSurfaceVariant = p.ink2, surfaceContainer = p.paper2,
            surfaceContainerHigh = p.paper2, surfaceContainerHighest = p.paper3, surfaceContainerLow = p.paper,
            outline = p.line, outlineVariant = p.rule, error = p.danger,
        )
    } else {
        lightColorScheme(
            primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accentSoft, onPrimaryContainer = p.ink,
            secondary = p.ink2, background = p.paper, onBackground = p.ink, surface = p.surface, onSurface = p.ink,
            surfaceVariant = p.paper2, onSurfaceVariant = p.ink2, surfaceContainer = p.paper2,
            surfaceContainerHigh = p.paper2, surfaceContainerHighest = p.paper3, surfaceContainerLow = p.paper,
            outline = p.line, outlineVariant = p.rule, error = p.danger,
        )
    }
    val density = LocalDensity.current
    val fontScale = TextSize.effectiveFontScale(density.fontScale, textSize)
    // '보통'이면 휴대폰 Density를 그대로 둔다(안드로이드 14의 비선형 글자 크기 변환 유지)
    val scaled = if (textSize == TextSize.NORMAL) density else Density(density.density, fontScale)
    CompositionLocalProvider(
        LocalPalette provides p, LocalDensity provides scaled, LocalAppDensity provides scaled,
        LocalBigText provides (fontScale >= 1.3f), LocalAppStyle provides look, LocalAppFont provides font,
    ) {
        MaterialTheme(colorScheme = scheme, typography = typographyFor(font, look)) {
            // 색을 따로 주지 않은 글자·아이콘은 먹색 (다크 모드에서 검은 글자가 되지 않도록)
            CompositionLocalProvider(LocalContentColor provides p.ink, content = content)
        }
    }
}
