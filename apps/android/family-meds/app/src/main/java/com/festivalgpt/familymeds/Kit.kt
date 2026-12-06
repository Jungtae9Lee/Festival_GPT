package com.festivalgpt.familymeds

import androidx.compose.ui.composed
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * v0.9 공용 부품(Kit). 토스 TDS·Material 3·Apple HIG에서 가져온 규칙을 한곳에 모았다(docs/design-review-v0.9.md).
 *  - 간격은 4/8 배수 [Space]
 *  - 버튼은 [AppButton] 하나로: 크기 L/M/S, 종류 주/약한/보조/위험, 눌림 0.96배·비활성·로딩(폭 유지)
 *  - 아래 고정 버튼 [BottomCta], 목록 줄 [ListRow], 구역 제목 [ListHeader]
 *  - 짧은 선택·입력은 [AppBottomSheet], 되돌릴 수 없는 동작 확인만 [AppDialog], 되돌릴 수 있는 동작은 [Snack] 실행 취소
 *  - 모든 연출은 프레임 시각 기반(withFrameNanos) — 애니메이터 배율 0에서도 같은 길이
 */

/** 간격 단계 (4/8 배수) */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
}

/** 연출 시간(ms) — 모두 [frameProgress]로 진행 */
object Motion {
    const val PRESS = 110L
    const val SHEET_IN = 280L
    const val SHEET_OUT = 200L
    const val DIALOG_IN = 200L
    const val DIALOG_OUT = 150L
    const val SNACK_IN = 220L
    const val SNACK_OUT = 160L
    const val SPIN = 900L
    const val PULSE = 1100L
}

enum class BtnKind { PRIMARY, WEAK, SECONDARY, DANGER, DANGER_WEAK }

enum class BtnSize(val height: Dp, val hPad: Dp) { L(56.dp, 20.dp), M(48.dp, 16.dp), S(40.dp, 14.dp) }

/** 버튼 면·글자 색 */
@Composable
private fun btnColors(kind: BtnKind, enabled: Boolean): Pair<Color, Color> {
    val p = pal()
    if (!enabled) return when (kind) {
        BtnKind.PRIMARY, BtnKind.DANGER -> p.paper3 to p.ink3
        else -> p.paper2 to p.ink4
    }
    return when (kind) {
        BtnKind.PRIMARY -> p.primary to p.onPrimary
        BtnKind.WEAK -> p.accentSoft to p.onSelected
        BtnKind.SECONDARY -> (if (look() == AppStyle.OUTLINED) p.surface else p.paper2) to p.ink
        BtnKind.DANGER -> p.danger to p.onDanger
        BtnKind.DANGER_WEAK -> p.warningFill to p.danger
    }
}

/** 누르는 동안 0.96배로 줄어드는 크기 (프레임 기반) */
@Composable
fun pressScale(interaction: MutableInteractionSource, enabled: Boolean = true): Float {
    val pressed by interaction.collectIsPressedAsState()
    val s by rememberFrameFloat(if (pressed && enabled) 0.96f else 1f, Motion.PRESS)
    return s
}

/**
 * 앱 버튼 (v0.9). 모양은 스타일(알약 / 반경 8 / 진한 알약), 높이 [BtnSize].
 * 로딩 중에는 글자를 숨기되 자리는 그대로 두고 돌아가는 고리를 보여 준다(폭 유지, 다시 누를 수 없음).
 */
@Composable
fun AppButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: BtnKind = BtnKind.PRIMARY,
    size: BtnSize = BtnSize.L,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    a11y: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val active = enabled && !loading
    val scale = pressScale(interaction, active)
    val (bg, fg) = btnColors(kind, enabled || loading)
    val shape = Look.buttonShape(look())
    val outlinedSecondary = look() == AppStyle.OUTLINED && kind == BtnKind.SECONDARY && enabled
    val focused by interaction.collectIsFocusedAsState()
    Box(
        modifier
            // (round2) 작은 버튼도 누르는 자리는 48dp를 실제로 차지한다(보이는 면은 40dp)
            .then(if (size == BtnSize.S) Modifier.minimumInteractiveComponentSize() else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .defaultMinSize(minHeight = size.height, minWidth = 48.dp)
            .clip(shape)
            .background(bg)
            .then(if (outlinedSecondary) Modifier.border(1.dp, pal().outline, shape) else Modifier)
            // (round2) 키보드·스위치 조작 때 어디에 있는지 보이는 초점 테두리
            .then(if (focused) Modifier.border(2.dp, pal().ink, shape) else Modifier)
            .clickable(
                interactionSource = interaction, indication = null,
                enabled = active, role = Role.Button, onClick = onClick,
            )
            .semantics {
                if (a11y != null) contentDescription = a11y
                if (loading) stateDescription = "진행 중"
            }
            .padding(horizontal = size.hPad, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.alpha(if (loading) 0f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = fg, modifier = Modifier.size(if (size == BtnSize.S) 18.dp else 20.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text,
                style = (if (size == BtnSize.S) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium)
                    .copy(fontWeight = FontWeight.Bold),
                color = fg, textAlign = TextAlign.Center,
            )
        }
        if (loading) Spinner(fg, if (size == BtnSize.S) 18.dp else 22.dp)
    }
}

/** 돌아가는 고리(로딩). 프레임 시각 기반 */
@Composable
fun Spinner(color: Color, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        // (round2) 모션 줄이기: 돌지 않는 고리. 기다리는 중이라는 건 버튼의 '진행 중'·화면 문구로 알린다
        if (ReduceMotion.on) { t.floatValue = 0.1f; return@LaunchedEffect }
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            t.floatValue = ((now - start) / 1_000_000f % Motion.SPIN) / Motion.SPIN
        }
    }
    Canvas(modifier.size(size).clearAndSetSemantics {}) {
        val sw = (size.toPx() * 0.12f).coerceAtLeast(2f)
        drawArc(color.copy(alpha = 0.25f), 0f, 360f, false, style = Stroke(sw), topLeft = androidx.compose.ui.geometry.Offset(sw / 2, sw / 2), size = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw))
        drawArc(color, t.floatValue * 360f - 90f, 100f, false, style = Stroke(sw, cap = StrokeCap.Round), topLeft = androidx.compose.ui.geometry.Offset(sw / 2, sw / 2), size = androidx.compose.ui.geometry.Size(this.size.width - sw, this.size.height - sw))
    }
}

/**
 * 아래 고정 버튼 자리 (토스 BottomCTA). 화면 바탕색 + 위쪽으로 옅어지는 띠, 키보드가 뜨면 키보드 위로 따라 올라온다
 * (부르는 쪽 Column에 imePadding). [hint]는 버튼이 비활성일 때 이유를 한 줄로.
 */
@Composable
fun BottomCta(modifier: Modifier = Modifier, hint: String? = null, content: @Composable RowScope.() -> Unit) {
    val p = pal()
    Column(modifier.fillMaxWidth().snackAnchor()) {
        // 위쪽 옅은 띠: 자리를 차지하지 않고 스크롤 내용 위에 겹친다
        Box(Modifier.fillMaxWidth().height(0.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .requiredHeight(24.dp)
                    .offset(y = (-12).dp)
                    .background(Brush.verticalGradient(listOf(p.paper.copy(alpha = 0f), p.paper)))
            )
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(p.paper)
                .navigationBarsPadding()
                .padding(start = ScreenPad, end = ScreenPad, top = Space.s, bottom = Space.m)
        ) {
            if (hint != null) {
                Text(
                    hint, style = MaterialTheme.typography.bodyMedium, color = p.ink3, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = Space.s).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s), content = content)
        }
    }
}

/** 구역 제목 (토스 List Header): 작고 회색, 제목 정보(heading) */
@Composable
fun ListHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = ScreenPad, end = ScreenPad, top = Space.xxl, bottom = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = pal().ink3,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        trailing()
    }
}

/**
 * 목록 한 줄 (토스 ListRow). 왼쪽(얼굴·아이콘) · 제목 · 보조 · 오른쪽(값·화살표·스위치·버튼).
 * 최소 높이 64dp, 안쪽 세로 12dp. [onClick]이 있으면 줄 전체가 누르는 곳.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    sub: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleColor: Color? = null,
    subMaxLines: Int = 2,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    role: Role = Role.Button,
    hPad: Dp = ScreenPad,
    minHeight: Dp = 64.dp,
) {
    val p = pal()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .then(if (onClick != null) Modifier.clickable(role = role, onClickLabel = onClickLabel, onClick = onClick) else Modifier)
            .padding(horizontal = hPad, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(Space.m))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor ?: p.ink)
            if (sub != null) {
                Spacer(Modifier.height(2.dp))
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = p.ink3, maxLines = subMaxLines, overflow = TextOverflow.Ellipsis)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(Space.m))
            trailing()
        }
    }
}

/** 줄 오른쪽 화살표 */
@Composable
fun Chevron() = Icon(AppIcons.ChevronRight, null, tint = pal().ink4, modifier = Modifier.size(20.dp))

/** 줄 오른쪽 값 + 화살표 */
@Composable
fun RowValue(text: String, color: Color? = null, chevron: Boolean = true) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = color ?: pal().ink3, maxLines = 1)
        if (chevron) {
            Spacer(Modifier.width(Space.xs))
            Chevron()
        }
    }
}

/** 둥근 면 안 아이콘 (줄 왼쪽·빈 화면) */
@Composable
fun IconBadge(icon: ImageVector, size: Dp = 40.dp, bg: Color? = null, tint: Color? = null) {
    val p = pal()
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg ?: p.accentSoft),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = tint ?: p.onSelected, modifier = Modifier.size(size * 0.5f)) }
}

/** 줄 사이 구분선: 둥근 카드는 없음(간격으로), 나머지는 1dp */
@Composable
fun RowDivider(inset: Dp = ScreenPad) {
    if (look() != AppStyle.ROUNDED) Rule(Modifier.padding(horizontal = inset))
}

/** 빈 화면: 아이콘 원 + 제목 + 설명 + 버튼 하나 */
@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    val p = pal()
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenPad, vertical = Space.xxxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon, 64.dp)
        Spacer(Modifier.height(Space.l))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(Space.s))
        Text(body, style = MaterialTheme.typography.bodyLarge, color = p.ink3, textAlign = TextAlign.Center)
        if (action != null && onAction != null) {
            Spacer(Modifier.height(Space.xl))
            AppButton(action, onAction, kind = BtnKind.WEAK, size = BtnSize.M)
        }
    }
}

/** 뼈대 로딩: 은은하게 밝아졌다 어두워지는 면 (프레임 기반) */
@Composable
fun rememberPulse(): Float {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val x = ((now - start) / 1_000_000f % Motion.PULSE) / Motion.PULSE
            t.floatValue = (kotlin.math.sin(x * 2 * Math.PI).toFloat() + 1f) / 2f
        }
    }
    return t.floatValue
}

@Composable
fun SkeletonBlock(width: Dp?, height: Dp, pulse: Float, modifier: Modifier = Modifier, radius: Dp = 8.dp) {
    val p = pal()
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .height(height)
            .clip(RoundedCornerShape(radius))
            .background(lerp(p.paper2, p.paper3, pulse))
    )
}

/** 저장소를 읽는 동안 보이는 오늘 화면 뼈대 */
@Composable
fun TodaySkeleton() {
    val pulse = rememberPulse()
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = ScreenPad)
            .semantics { contentDescription = "불러오는 중" }
    ) {
        Spacer(Modifier.height(72.dp))
        SkeletonBlock(160.dp, 32.dp, pulse)
        Spacer(Modifier.height(Space.s))
        SkeletonBlock(120.dp, 18.dp, pulse)
        Spacer(Modifier.height(Space.xxl))
        SkeletonBlock(null, 180.dp, pulse, radius = 16.dp)
        Spacer(Modifier.height(Space.m))
        repeat(3) {
            SkeletonBlock(null, 72.dp, pulse, radius = 16.dp)
            Spacer(Modifier.height(Space.m))
        }
    }
}

// ---------------------------------------------------------------- 탭 화면 머리

/** (round3) 탭 화면 헤더가 목록 위를 얼마나 덮는지(px). 목록 안 항목으로 스크롤할 때 이만큼 더 내려 둔다. */
class TabPageInfo {
    var overlapPx by mutableIntStateOf(0)
        internal set
}

/**
 * 탭 화면 (v0.9): 고정 상단 바(상태 표시줄 + 56dp) + 큰 제목.
 * 스크롤하면 큰 제목이 접히고 상단 바에 작은 제목·구분선이 나타난다(Apple Large Title / M3 top app bar).
 * 내용은 상태 표시줄 밑으로 지나가지 않는다.
 */
@Composable
fun TabPage(
    title: String,
    sub: String? = null,
    state: LazyListState = rememberLazyListState(),
    actions: @Composable RowScope.() -> Unit = {},
    showTitle: Boolean = true,
    info: TabPageInfo? = null,
    content: LazyListScope.() -> Unit,
) {
    val p = pal()
    val density = LocalDensity.current
    // (round2) 헤더는 목록 위에 겹쳐 둔다. 도구 버튼이 없는 탭은 첫 화면에서 빈 56dp를 비워 두지 않고 큰 제목을 바로 위로 당긴다.
    var hasActions by remember { mutableStateOf(false) }
    val topPad = if (hasActions || !showTitle) 56.dp else Space.m
    val overlap = with(density) { (56.dp - topPad).roundToPx() }
    SideEffect { info?.overlapPx = overlap }
    // (round3 P2-3) 큰 제목과 작은 제목은 한 자리에서 바꿔 낀다: 큰 제목이 헤더 밑으로 다 들어간 뒤에야
    // 헤더 면이 차고 작은 제목이 나온다(두 제목이 함께 보이는 순간이 없다).
    var titleH by remember { mutableIntStateOf(0) }
    // (round4 P3-1) 큰 제목이 가려지기 시작하는 곳(도구 버튼이 없으면 상태 표시줄 칸, 있으면 헤더 아래 끝)에서
    // 앞뒤 12dp 동안 투명해진다 — 글자 윗부분만 잘린 채 보이는 프레임을 없앤다. 다 투명해진 뒤에 작은 제목이 나온다.
    val clipStart = with(density) { (if (hasActions || !showTitle) 0.dp else topPad).toPx() }
    val fadeHalf = with(density) { 12.dp.toPx() }
    val fadeStart = (clipStart - fadeHalf).coerceAtLeast(0f)
    val fadeEnd = clipStart + fadeHalf
    val titleAlpha by remember(state) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) 0f
            else (1f - (state.firstVisibleItemScrollOffset - fadeStart) / (fadeEnd - fadeStart)).coerceIn(0f, 1f)
        }
    }
    val hidden by remember(state) {
        derivedStateOf {
            !showTitle || state.firstVisibleItemIndex > 0 ||
                (titleH > 0 && state.firstVisibleItemScrollOffset >= minOf(titleH - overlap, fadeEnd.toInt()))
        }
    }
    val shown = remember { mutableFloatStateOf(if (hidden) 1f else 0f) }
    LaunchedEffect(hidden) {
        val from = shown.floatValue
        val to = if (hidden) 1f else 0f
        motionProgress(140) { shown.floatValue = from + (to - from) * it }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(), state = state,
            contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + topPad),
        ) {
            if (showTitle) item(key = "__title") {
                LargeTitle(title, sub, Modifier.onSizeChanged { titleH = it.height }.graphicsLayer { alpha = titleAlpha }, heading = !hidden)
            }
            content()
        }
        Column(Modifier.fillMaxWidth()) {
            // 상태 표시줄 칸은 늘 바탕색: 큰 제목이 시계·배터리 아래로 비쳐 보이지 않게
            Box(Modifier.fillMaxWidth().background(p.paper).statusBarsPadding())
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(p.paper.copy(alpha = if (hasActions || hidden) 1f else 0f))
                    .padding(start = ScreenPad, end = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { alpha = if (hidden) shown.floatValue else 0f }
                        .then(if (!hidden) Modifier.clearAndSetSemantics {} else Modifier.semantics { heading() }),
                )
                Row(
                    Modifier.onSizeChanged { hasActions = it.width > 0 },
                    verticalAlignment = Alignment.CenterVertically,
                ) { actions() }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(p.rule.copy(alpha = if (hidden) 1f else 0f)))
        }
    }
}

/** 큰 제목 + 작은 설명 */
@Composable
fun LargeTitle(title: String, sub: String? = null, modifier: Modifier = Modifier, heading: Boolean = true) {
    Column(modifier.fillMaxWidth().padding(start = ScreenPad, end = ScreenPad, top = 0.dp, bottom = Space.l)) {
        Text(
            title, style = MaterialTheme.typography.headlineLarge,
            modifier = if (heading) Modifier.semantics { heading() } else Modifier.clearAndSetSemantics {},
        )
        if (sub != null) {
            Spacer(Modifier.height(Space.xs))
            Text(sub, style = MaterialTheme.typography.bodyLarge, color = pal().ink3)
        }
    }
}

// ---------------------------------------------------------------- 대화상자

/**
 * 확인 대화상자 (v0.9): 되돌릴 수 없는 동작에만 쓴다. 제목 + 설명 + 아래 두 버튼(왼쪽 '닫기' 회색 면, 오른쪽 동작 채움).
 * 토스 UX 라이팅: 왼쪽 버튼은 '닫기'('취소'는 하던 일이 취소된다고 오해할 수 있음). 큰 글자에서는 버튼을 위아래로.
 */
@Composable
fun AppDialog(
    title: String,
    body: String?,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    danger: Boolean = false,
    /** null이면 확인 버튼 하나(알림만 하는 대화상자) */
    dismissLabel: String? = "닫기",
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val p = pal()
    val prog = remember { mutableFloatStateOf(0f) }
    var closing by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(Unit) { motionProgress(Motion.DIALOG_IN) { prog.floatValue = easeOutCubic(it) } }
    LaunchedEffect(closing) {
        val then = closing ?: return@LaunchedEffect
        val from = prog.floatValue
        motionProgress(Motion.DIALOG_OUT) { prog.floatValue = from * (1f - it) }
        then()
    }
    val close = { then: () -> Unit -> if (closing == null) closing = then }
    Dialog(onDismissRequest = { close(onDismiss) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AppWindowContent {
            val big = LocalBigText.current
            Column(
                Modifier
                    .padding(horizontal = Space.xxl)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .graphicsLayer {
                        val v = prog.floatValue
                        alpha = v; scaleX = 0.94f + 0.06f * v; scaleY = 0.94f + 0.06f * v
                    }
                    .clip(Look.dialogShape(look()))
                    .background(p.surface)
                    .semantics { paneTitle = title }
                    .padding(start = Space.xxl, end = Space.xxl, top = Space.xxl, bottom = Space.l)
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                if (body != null) {
                    Spacer(Modifier.height(Space.s))
                    Text(body, style = MaterialTheme.typography.bodyLarge, color = p.ink2)
                }
                content?.invoke(this)
                Spacer(Modifier.height(Space.xxl))
                if (dismissLabel == null) {
                    AppButton(confirm, { close(onConfirm) }, Modifier.fillMaxWidth(), kind = if (danger) BtnKind.DANGER else BtnKind.PRIMARY, size = BtnSize.M)
                } else if (big) {
                    AppButton(confirm, { close(onConfirm) }, Modifier.fillMaxWidth(), kind = if (danger) BtnKind.DANGER else BtnKind.PRIMARY, size = BtnSize.M)
                    Spacer(Modifier.height(Space.s))
                    AppButton(dismissLabel, { close(onDismiss) }, Modifier.fillMaxWidth(), kind = BtnKind.SECONDARY, size = BtnSize.M)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        AppButton(dismissLabel, { close(onDismiss) }, Modifier.weight(1f), kind = BtnKind.SECONDARY, size = BtnSize.M)
                        AppButton(confirm, { close(onConfirm) }, Modifier.weight(1f), kind = if (danger) BtnKind.DANGER else BtnKind.PRIMARY, size = BtnSize.M)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- 바텀시트

/** 시트 안에서 닫기: 내려가는 연출이 끝난 뒤 [then]을 부르고 시트를 없앤다 */
class SheetScope internal constructor(private val request: (() -> Unit) -> Unit) {
    fun close(then: () -> Unit = {}) = request(then)
}

/**
 * 바텀시트 (v0.9). 화면 맥락을 유지한 채 짧은 선택·입력을 받는다.
 * 아래에서 올라오고(280ms) 내려간다(200ms) — 프레임 기반. 손잡이·제목을 아래로 끌거나 바깥을 누르거나 뒤로 가기로 닫힌다.
 * 키보드가 뜨면 시트가 키보드 위로 올라온다. 높이는 화면의 92%까지, 넘치면 안쪽이 스크롤되고 [actions] 버튼은 아래에 고정된다.
 */
@Composable
fun AppBottomSheet(
    onDismiss: () -> Unit,
    title: String? = null,
    sub: String? = null,
    scrollable: Boolean = true,
    actions: (@Composable ColumnScope.(SheetScope) -> Unit)? = null,
    content: @Composable ColumnScope.(SheetScope) -> Unit,
) {
    val p = pal()
    val prog = remember { mutableFloatStateOf(0f) }
    val drag = remember { mutableFloatStateOf(0f) }
    var sheetH by remember { mutableFloatStateOf(1f) }
    var closing by remember { mutableStateOf<(() -> Unit)?>(null) }
    LaunchedEffect(Unit) { motionProgress(Motion.SHEET_IN) { prog.floatValue = easeOutCubic(it) } }
    LaunchedEffect(closing) {
        val then = closing ?: return@LaunchedEffect
        val from = prog.floatValue
        motionProgress(Motion.SHEET_OUT) { prog.floatValue = from * (1f - easeInOutCubic(it)) }
        then()
        onDismiss()
    }
    val request: (() -> Unit) -> Unit = { then -> if (closing == null) closing = then }
    val scope = remember { SheetScope(request) }
    var settle by remember { mutableStateOf(0) }
    LaunchedEffect(settle) {
        if (settle == 0) return@LaunchedEffect
        val from = drag.floatValue
        frameProgress(180) { drag.floatValue = from * (1f - easeOutCubic(it)) }
    }
    Dialog(
        onDismissRequest = { request {} },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        AppWindowContent {
            Box(Modifier.fillMaxSize()) {
                // 어두운 막: 시트가 올라오는 만큼 짙어진다
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f * prog.floatValue * (1f - (drag.floatValue / sheetH).coerceIn(0f, 1f))))
                        .pointerInput(Unit) { detectTapGestures { request {} } }
                        .clearAndSetSemantics {}
                )
                BoxWithConstraints(Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding()) {
                    val maxH = maxHeight * 0.92f
                    val radius = when (look()) {
                        AppStyle.ROUNDED -> 24.dp
                        AppStyle.OUTLINED -> 12.dp
                        AppStyle.BOLD -> 8.dp
                    }
                    val shape = RoundedCornerShape(topStart = radius, topEnd = radius)
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .heightIn(max = maxH)
                            .onSizeChanged { sheetH = it.height.toFloat().coerceAtLeast(1f) }
                            .graphicsLayer { translationY = (1f - prog.floatValue) * size.height + drag.floatValue }
                            .clip(shape)
                            .background(p.surface)
                            .then(if (look() == AppStyle.OUTLINED) Modifier.border(1.dp, p.rule, shape) else Modifier)
                            .pointerInput(Unit) { detectTapGestures { } }
                            .semantics { if (title != null) paneTitle = title }
                            .navigationBarsPadding()
                    ) {
                        // 손잡이 + 제목: 아래로 끌면 닫힘
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .draggable(
                                    orientation = Orientation.Vertical,
                                    state = rememberDraggableState { d -> drag.floatValue = (drag.floatValue + d).coerceAtLeast(0f) },
                                    onDragStopped = { v ->
                                        if (drag.floatValue > sheetH * 0.25f || v > 1800f) request {} else settle++
                                    },
                                )
                        ) {
                            Box(Modifier.fillMaxWidth().padding(top = Space.m, bottom = Space.xs), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(p.line.copy(alpha = 0.6f)))
                            }
                            if (title != null) {
                                Text(
                                    title, style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(start = Space.xxl, end = Space.xxl, top = Space.m).semantics { heading() },
                                )
                            }
                            if (sub != null) {
                                Text(
                                    sub, style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                                    modifier = Modifier.padding(start = Space.xxl, end = Space.xxl, top = Space.xs),
                                )
                            }
                            Spacer(Modifier.height(Space.l))
                        }
                        Column(
                            Modifier
                                .weight(1f, fill = false)
                                .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                                .padding(bottom = if (actions != null) Space.s else Space.m)
                        ) { content(scope) }
                        // 아래 버튼은 스크롤 밖에 고정: 큰 글자에서도 늘 보인다
                        if (actions != null) {
                            Column(Modifier.fillMaxWidth().padding(bottom = Space.m)) { actions(scope) }
                        }
                    }
                }
            }
        }
    }
}

/** 시트·대화상자 아래 버튼 줄: 시트 좌우 여백 24 */
@Composable
fun SheetActions(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Space.xxl - Space.s, end = Space.xxl - Space.s, top = Space.s),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        content = content,
    )
}

/** 시트 안 선택 줄: 왼쪽 그림 · 이름 · 오른쪽 체크 (라디오) */
@Composable
fun SheetChoiceRow(title: String, selected: Boolean, onClick: () -> Unit, sub: String? = null, leading: (@Composable () -> Unit)? = null) {
    val p = pal()
    ListRow(
        title, sub = sub, leading = leading, onClick = onClick, role = Role.RadioButton, hPad = Space.xxl,
        modifier = Modifier
            .background(if (selected) p.accentSoft else Color.Transparent)
            .semantics { this.selected = selected },
        trailing = {
            Box(
                Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .then(if (selected) Modifier.background(p.accent) else Modifier.border(2.dp, p.line, CircleShape)),
                contentAlignment = Alignment.Center,
            ) { if (selected) Icon(AppIcons.Check, null, tint = p.onAccent, modifier = Modifier.size(16.dp)) }
        },
    )
}

// ---------------------------------------------------------------- 스낵바

data class SnackMsg(
    val text: String,
    val action: String? = null,
    val onAction: (() -> Unit)? = null,
    val millis: Long = 4000,
    val id: Long = System.nanoTime(),
    /** (round2) 묶인 되돌리기 수(1 = 하나) */
    val count: Int = 1,
)

/**
 * (round2) 스낵바 차례 정하기 — 되돌리기가 있는 안내는 다른 안내에 덮이지 않는다.
 *  - 되돌리기 위에 또 되돌리기: 하나로 묶어 '모두 되돌리기'(나중 것부터 되돌림)
 *  - 되돌리기 위에 그냥 안내: 되돌리기가 끝난 뒤 보여 줌(줄 세움)
 *  - 그냥 안내 위에는: 새 것으로 바꿈
 */
object SnackQueue {
    data class State(val current: SnackMsg? = null, val queue: List<SnackMsg> = emptyList())

    fun push(s: State, m: SnackMsg): State {
        val cur = s.current ?: return State(m, s.queue)
        return when {
            cur.action != null && m.action != null -> {
                val a = cur.onAction
                val b = m.onAction
                val n = cur.count + m.count
                State(
                    m.copy(
                        text = "${m.text} 외 ${n - 1}건",
                        action = "모두 되돌리기",
                        onAction = { b?.invoke(); a?.invoke() },
                        count = n,
                    ),
                    s.queue,
                )
            }
            cur.action != null -> State(cur, (s.queue + m).takeLast(3))
            else -> State(m, s.queue)
        }
    }

    fun pop(s: State, id: Long): State =
        if (s.current?.id != id) s else State(s.queue.firstOrNull(), s.queue.drop(1))
}

/** 앱 안 짧은 안내 + 실행 취소 (어느 화면에서든 띄울 수 있게 전역 하나) */
object Snack {
    private val q = MutableStateFlow(SnackQueue.State())
    private val _state = MutableStateFlow<SnackMsg?>(null)
    val state: StateFlow<SnackMsg?> = _state.asStateFlow()

    @Synchronized
    fun show(text: String, action: String? = null, millis: Long = if (action != null) 6000 else 4000, onAction: (() -> Unit)? = null) {
        q.value = SnackQueue.push(q.value, SnackMsg(text, action, onAction, millis))
        _state.value = q.value.current
    }

    @Synchronized
    fun hide(id: Long) {
        q.value = SnackQueue.pop(q.value, id)
        _state.value = q.value.current
    }
}

/** (round3 P2-4) 스낵바 기준선: 화면 아래에 붙은 탭 막대·고정 버튼이 자기 윗변(창 기준 px)을 등록한다. */
object SnackAnchors {
    internal val tops = androidx.compose.runtime.mutableStateMapOf<Any, Float>()
}

fun Modifier.snackAnchor(): Modifier = composed {
    val id = remember { Any() }
    DisposableEffect(id) { onDispose { SnackAnchors.tops.remove(id) } }
    onGloballyPositioned { SnackAnchors.tops[id] = it.boundsInWindow().top }
}

/**
 * 스낵바 자리. 아래에서 살짝 올라오며 나타나고(220ms) 정한 시간 뒤 사라진다. TalkBack이 바로 읽는다.
 * 동작(되돌리기)을 누르면 바로 닫힌다.
 */
@Composable
fun SnackHost(modifier: Modifier = Modifier) {
    val p = pal()
    // (round3 P2-4) 고정 오프셋 대신 실제 아래 탭·고정 버튼의 윗변, 키보드, 내비게이션 바 중 가장 높은 것 위에
    val density = LocalDensity.current
    val windowH = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
    val ime = WindowInsets.ime.getBottom(density)
    val nav = WindowInsets.navigationBars.getBottom(density)
    val anchorTop = SnackAnchors.tops.values.minOrNull()
    val liftPx = maxOf(anchorTop?.let { windowH - it } ?: 0f, ime.toFloat(), nav.toFloat())
    val bottom = with(density) { liftPx.toDp() } + Space.m
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val msg by Snack.state.collectAsStateLifecycleFree()
    var shown by remember { mutableStateOf<SnackMsg?>(null) }
    val prog = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(msg) {
        val m = msg
        if (m == null) {
            val from = prog.floatValue
            if (from > 0f) motionProgress(Motion.SNACK_OUT) { prog.floatValue = from * (1f - it) }
            shown = null
            return@LaunchedEffect
        }
        shown = m
        val from = prog.floatValue
        motionProgress(Motion.SNACK_IN) { prog.floatValue = from + (1f - from) * easeOutCubic(it) }
        // (round2) 시스템 접근성 '조치를 취할 시간' 설정을 따른다(되돌리기가 있으면 컨트롤 포함)
        delay(recommendedTimeout(ctx, m.millis, m.action != null))
        Snack.hide(m.id)
    }
    val m = shown ?: return
    val view = LocalView.current
    val big = LocalBigText.current
    val actionColor = if (p.paper.luminance() > 0.5f) lerp(p.accent, Color.White, 0.55f) else lerp(p.accent, Color.Black, 0.55f)
    val actionButton: @Composable () -> Unit = {
        if (m.action != null) {
            Text(
                m.action, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = actionColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        m.onAction?.invoke()
                        Snack.hide(m.id)
                    }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = Space.m, vertical = 14.dp),
            )
        }
    }
    if (big) {
        // (round2) 큰 글자: 문장을 한 줄 전체로 쓰고 동작은 아랫줄 오른쪽에(‘기록했어 / 요’로 끊기지 않게)
        Column(
            modifier
                .padding(start = ScreenPad, end = ScreenPad, bottom = bottom)
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val v = prog.floatValue
                    alpha = v; translationY = (1f - v) * 16.dp.toPx()
                }
                .clip(RoundedCornerShape(Look.cardRadius(look()).coerceAtLeast(8.dp)))
                .background(lerp(p.ink, p.paper, 0.06f))
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(start = Space.l, end = Space.xs, top = Space.s, bottom = Space.xs),
        ) {
            Text(m.text, style = MaterialTheme.typography.bodyLarge, color = p.paper, modifier = Modifier.padding(top = Space.s, end = Space.m))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { actionButton() }
        }
        return
    }
    Row(
        modifier
            .padding(start = ScreenPad, end = ScreenPad, bottom = bottom)
            .widthIn(max = 600.dp)
            .fillMaxWidth()
            .graphicsLayer {
                val v = prog.floatValue
                alpha = v; translationY = (1f - v) * 16.dp.toPx()
            }
            .clip(RoundedCornerShape(Look.cardRadius(look()).coerceAtLeast(8.dp)))
            .background(lerp(p.ink, p.paper, 0.06f))
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = Space.l, end = Space.xs, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            m.text, style = MaterialTheme.typography.bodyLarge, color = p.paper,
            modifier = Modifier.weight(1f).padding(vertical = Space.m),
        )
        if (m.action != null) {
            actionButton()
        } else {
            Spacer(Modifier.width(Space.m))
        }
    }
}

/** 접근성 설정의 권장 표시 시간(안드로이드 10+). 설정이 없으면 원래 시간 그대로. */
private fun recommendedTimeout(ctx: android.content.Context, millis: Long, controls: Boolean): Long {
    if (android.os.Build.VERSION.SDK_INT < 29) return millis
    val am = ctx.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager ?: return millis
    val flags = android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT or
        (if (controls) android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS else 0)
    return am.getRecommendedTimeoutMillis(millis.toInt(), flags).toLong().coerceAtLeast(millis)
}

/** StateFlow → State (생명주기 의존 없이; 전역 스낵바용) */
@Composable
private fun <T> StateFlow<T>.collectAsStateLifecycleFree() = collectAsState()
