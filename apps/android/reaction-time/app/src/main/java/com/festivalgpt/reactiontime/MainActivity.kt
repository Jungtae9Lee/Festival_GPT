package com.festivalgpt.reactiontime

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlin.math.abs
import kotlin.math.roundToLong

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ReactionTheme {
                ReactionApp()
            }
        }
    }
}

private val Red = Color(0xFFD32F2F)
private val Green = Color(0xFF2E7D32)
private val Orange = Color(0xFFEF6C00)
private val Blue = Color(0xFF1565C0)
private val Gold = Color(0xFFFFD54F)
private val DeepBlue = Color(0xFF0D3C7A)

@Composable
fun ReactionTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF81C784), onPrimary = Color(0xFF00390A))
    } else {
        lightColorScheme(primary = Green, onPrimary = Color.White)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private enum class Screen { Home, Game, Finished }

private fun Phase.screen() = when (this) {
    Phase.Home -> Screen.Home
    is Phase.Finished -> Screen.Finished
    else -> Screen.Game
}

@Composable
fun ReactionApp(vm: GameViewModel = viewModel()) {
    val phase = vm.phase
    BackHandler(enabled = phase != Phase.Home) { vm.goHome() }

    // 홈/게임/결과 화면 사이만 페이드. 게임 내부(빨강→초록)는 즉시 전환해 측정에 영향이 없다.
    AnimatedContent(
        targetState = phase,
        contentKey = { it.screen() },
        transitionSpec = {
            fadeIn(tween(AnimConfig.SCREEN_FADE_MS)) togetherWith fadeOut(tween(AnimConfig.SCREEN_FADE_MS))
        },
        label = "screen",
    ) { target ->
        val live = vm.phase
        val shown = if (live.screen() == target.screen()) live else target
        when (shown) {
            Phase.Home -> HomeScreen(vm)
            is Phase.Finished -> FinishedScreen(vm, shown)
            is Phase.Calculating -> CalculatingScreen(vm, shown)
            else -> GameScreen(vm, shown)
        }
    }
}

/** 세로: 위아래로, 가로: 좌우 2단으로 배치 */
@Composable
private fun AdaptiveScreen(
    top: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (landscape) {
            Row(
                Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = top,
                )
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = bottom,
                )
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                top()
                Spacer(Modifier.height(20.dp))
                bottom()
            }
        }
    }
}

@Composable
private fun HomeScreen(vm: GameViewModel) {
    var askReset by rememberSaveable { mutableStateOf(false) }
    AdaptiveScreen(
        top = {
            Text("⚡", fontSize = 56.sp)
            Text(
                "반응속도 테스트",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "빨간 화면에서 기다리다가\n초록색으로 바뀌는 순간 탭하세요!\n총 ${TOTAL_ROUNDS}회 측정해 평균을 냅니다.",
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        bottom = {
            Card(
                Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Row(Modifier.padding(16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    RecordItem("최고 평균", vm.bestAverage)
                    RecordItem("최고 한 방", vm.bestSingle)
                }
            }
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = vm::startSet,
                modifier = Modifier.widthIn(min = 220.dp).height(56.dp),
            ) { Text("시작하기", fontSize = 20.sp) }
            if (vm.bestAverage != null || vm.bestSingle != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { askReset = true }) { Text("기록 초기화") }
            }
        },
    )
    if (askReset) {
        AlertDialog(
            onDismissRequest = { askReset = false },
            title = { Text("기록 초기화") },
            text = { Text("저장된 최고 기록을 모두 지울까요?") },
            confirmButton = {
                TextButton(onClick = { vm.resetRecords(); askReset = false }) { Text("지우기") }
            },
            dismissButton = { TextButton(onClick = { askReset = false }) { Text("취소") } },
        )
    }
}

@Composable
private fun RecordItem(label: String, ms: Long?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            ms?.let { "$it ms" } ?: "—",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun GameScreen(vm: GameViewModel, phase: Phase) {
    val view = LocalView.current
    val target = when (phase) {
        Phase.Waiting -> Red
        Phase.Go -> Green
        Phase.TooEarly -> Orange
        is Phase.RoundResult -> Blue
        else -> Red
    }
    val animatedBg by animateColorAsState(target, tween(AnimConfig.ms(220)), label = "bg")
    // 초록(측정 시작)은 애니메이션 없이 첫 프레임부터 완전한 초록으로 그린다
    val bg = if (phase == Phase.Go) Green else animatedBg

    if (phase == Phase.Go) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            vm.onGoFrameDrawn()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(bg)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    vm.onTap(down.uptimeMillis)
                }
            }
            .safeDrawingPadding()
            .padding(24.dp),
    ) {
        RoundDots(
            done = vm.results.size,
            current = if (phase is Phase.RoundResult) vm.results.size else vm.results.size + 1,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (phase) {
                Phase.Waiting -> WaitingContent()
                Phase.Go -> BigText("지금 탭!")
                Phase.TooEarly -> TooEarlyContent(vm, view)
                is Phase.RoundResult -> RoundResultContent(vm, phase, view)
                else -> Unit
            }
        }
    }
}

@Composable
private fun BigText(text: String, modifier: Modifier = Modifier, color: Color = Color.White, size: Int = 44) {
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
}

@Composable
private fun SubText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = Color.White.copy(alpha = 0.9f), fontSize = 18.sp, textAlign = TextAlign.Center)
}

/** 빨간 화면: 일정한 박자로 숨쉬듯 커졌다 작아짐(타이밍 힌트는 주지 않음) */
@Composable
private fun WaitingContent() {
    val pulse = rememberInfiniteTransition(label = "wait")
    val s by pulse.animateFloat(
        1f, 1.07f,
        infiniteRepeatable(tween(AnimConfig.WAIT_PULSE_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "waitScale",
    )
    val a by pulse.animateFloat(
        0.55f, 1f,
        infiniteRepeatable(tween(AnimConfig.WAIT_PULSE_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "waitAlpha",
    )
    BigText("기다리세요…", Modifier.scale(s))
    Spacer(Modifier.height(12.dp))
    SubText("초록색이 되면 바로 탭!", Modifier.graphicsLayer { alpha = a })
}

/** 너무 빨리 누름: 좌우 흔들림 + 거부 햅틱, 잠깐 탭 잠금 */
@Composable
private fun TooEarlyContent(vm: GameViewModel, view: android.view.View) {
    val shake = remember { Animatable(0f) }
    val emojiScale = remember { Animatable(0.3f) }
    LaunchedEffect(Unit) {
        if (!vm.revealDone) Haptics.reject(view)
        emojiScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
    LaunchedEffect(Unit) {
        shake.animateTo(0f, keyframes {
            durationMillis = AnimConfig.SHAKE_MS
            -28f at durationMillis * 1 / 7
            28f at durationMillis * 2 / 7
            -20f at durationMillis * 3 / 7
            20f at durationMillis * 4 / 7
            -10f at durationMillis * 5 / 7
            10f at durationMillis * 6 / 7
        })
    }
    Text("🙈", fontSize = 64.sp, modifier = Modifier.scale(emojiScale.value))
    BigText("너무 빨라요!", Modifier.graphicsLayer { translationX = shake.value * density })
    Spacer(Modifier.height(12.dp))
    SubText("초록색이 될 때까지 기다리세요.")
    AnimatedVisibility(vm.revealDone, enter = fadeIn(tween(AnimConfig.ms(250)))) {
        SubText("탭해서 이번 회차 다시 하기", Modifier.padding(top = 4.dp))
    }
}

/** 한 회 결과: 0 → ms 카운트업, 끝나면 톡 튀는 강조 + 햅틱, 최고 한 방이면 금색 */
@Composable
private fun RoundResultContent(vm: GameViewModel, phase: Phase.RoundResult, view: android.view.View) {
    // 회전 등으로 다시 그려질 때 이미 연출이 끝났으면 최종값부터
    val count = remember(phase) { Animatable(if (vm.revealDone) phase.ms.toFloat() else 0f) }
    val pop = remember(phase) { Animatable(1f) }
    var landed by remember(phase) { mutableStateOf(vm.revealDone) }
    LaunchedEffect(phase) {
        if (landed) return@LaunchedEffect
        count.animateTo(phase.ms.toFloat(), tween(AnimConfig.COUNT_UP_MS, easing = FastOutSlowInEasing))
        landed = true
        if (phase.newBestSingle) Haptics.success(view) else Haptics.tick(view)
        pop.animateTo(1.18f, tween(AnimConfig.ms(90)))
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
    }
    val numColor by animateColorAsState(
        if (landed && phase.newBestSingle) Gold else Color.White, tween(AnimConfig.ms(250)), label = "numColor",
    )
    BigText("${count.value.roundToLong()} ms", Modifier.scale(pop.value), color = numColor, size = 64)
    AnimatedVisibility(
        landed && phase.newBestSingle,
        enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(),
    ) {
        Text(
            "🔥 최고 한 방 갱신!",
            color = Gold,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
    Spacer(Modifier.height(12.dp))
    AnimatedVisibility(vm.revealDone, enter = fadeIn(tween(AnimConfig.ms(250))) + slideInVertically { it / 2 }) {
        SubText(if (vm.results.size >= TOTAL_ROUNDS) "탭해서 결과 보기" else "탭해서 다음 회차")
    }
}

/**
 * 5회 평균 공개 전 기대감 연출.
 * 숫자가 굴러가는 속도가 가속→감속(ease-in-out)하고, 흔들림 폭이 점점 줄어들며 실제 평균에 안착한다.
 * 진행률은 ViewModel의 시작 시각 기준이라 회전해도 이어진다.
 */
@Composable
private fun CalculatingScreen(vm: GameViewModel, phase: Phase.Calculating) {
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            withFrameMillis { }
            now = SystemClock.uptimeMillis()
        }
    }
    val p = ((now - vm.phaseStartUptime).toFloat() / AnimConfig.CALC_MS).coerceIn(0f, 1f)
    val eased = easeInOutCubic(p)
    val ticks = 42
    val tick = (eased * ticks).toInt()
    val shown = if (p >= 0.96f) {
        phase.average
    } else {
        // tick 마다 다른 값. 폭은 진행할수록 줄어든다.
        val noise = ((tick * 7919 + 13) % 1000) / 1000f * 2f - 1f
        val spread = phase.average * 0.8f * (1f - eased) + 8f
        (phase.average + noise * spread).roundToLong().coerceAtLeast(1)
    }
    val view = LocalView.current
    LaunchedEffect(tick) { if (tick in 1 until ticks && tick % 3 == 0) Haptics.tick(view) }

    val bgT = remember { Animatable(0f) }
    LaunchedEffect(Unit) { bgT.animateTo(1f, tween(AnimConfig.ms(600))) }
    val bg = lerp(Blue, DeepBlue, bgT.value)
    Box(
        Modifier.fillMaxSize().background(bg).safeDrawingPadding().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${TOTAL_ROUNDS}회 평균 계산 중…", color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp)
            Spacer(Modifier.height(16.dp))
            val jitter = if (p < 0.96f) (1f - eased) * 0.06f else 0f
            BigText(
                "$shown ms",
                Modifier.scale(1f + jitter * if (tick % 2 == 0) 1f else -1f),
                size = 60,
                color = Color.White.copy(alpha = 0.6f + 0.4f * eased),
            )
            Spacer(Modifier.height(24.dp))
            LinearProgressIndicator(
                progress = { eased },
                modifier = Modifier.widthIn(max = 280.dp).fillMaxWidth().height(6.dp),
                color = Gold,
                trackColor = Color.White.copy(alpha = 0.2f),
            )
            Spacer(Modifier.height(16.dp))
            // 회차 기록이 하나씩 켜짐
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                vm.results.forEachIndexed { i, ms ->
                    val on = eased >= (i + 1f) / (vm.results.size + 1f)
                    Text(
                        "$ms",
                        color = Color.White.copy(alpha = if (on) 0.95f else 0.25f),
                        fontSize = 15.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

@Composable
private fun RoundDots(done: Int, current: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "${current.coerceIn(1, TOTAL_ROUNDS)} / $TOTAL_ROUNDS",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(TOTAL_ROUNDS) { i ->
                val c by animateColorAsState(
                    if (i < done) Color.White else Color.White.copy(alpha = 0.35f),
                    tween(AnimConfig.ms(300)), label = "dot",
                )
                val s = remember { Animatable(1f) }
                LaunchedEffect(i < done) {
                    if (i < done && i == done - 1) {
                        s.animateTo(1.6f, tween(AnimConfig.ms(120)))
                        s.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                    }
                }
                Box(Modifier.size(10.dp).scale(s.value).background(c, CircleShape))
            }
        }
    }
}

@Composable
private fun FinishedScreen(vm: GameViewModel, phase: Phase.Finished) {
    val rating = remember(phase.average) { keepAll(ratingFor(phase.average)) }
    val view = LocalView.current
    val revealed = vm.revealDone
    // 평균 숫자: 계산 화면에서 안착한 값이 크게 '쿵' 하고 자리 잡는 강조
    val numScale = remember(phase) { Animatable(if (revealed) 1f else 1.6f) }
    var confettiPlayed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(phase) {
        if (!revealed) {
            if (phase.newBest) Haptics.success(view) else Haptics.tick(view)
            numScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow))
        }
    }
    val numColor by animateColorAsState(
        if (phase.newBest && revealed) Color(0xFFF9A825) else MaterialTheme.colorScheme.primary,
        tween(AnimConfig.ms(400)), label = "avgColor",
    )
    Box(Modifier.fillMaxSize()) {
        AdaptiveScreen(
            top = {
                Text("${TOTAL_ROUNDS}회 평균", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "${phase.average} ms",
                    fontSize = 60.sp,
                    fontWeight = FontWeight.Bold,
                    color = numColor,
                    modifier = Modifier.scale(numScale.value),
                )
                AnimatedVisibility(
                    phase.newBest && revealed,
                    enter = scaleIn(spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessLow)) + fadeIn(),
                ) {
                    Text("🏆 최고 기록 갱신!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                AnimatedVisibility(revealed, enter = fadeIn(tween(AnimConfig.ms(400))) + slideInVertically { it / 3 }) {
                    Text(
                        rating,
                        style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading),
                        textAlign = TextAlign.Center,
                    )
                }
            },
            bottom = {
                Card(
                    Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        val best = vm.results.minOrNull()
                        vm.results.forEachIndexed { i, ms ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${i + 1}회차")
                                Text(
                                    if (ms == best) "$ms ms ⚡" else "$ms ms",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("최고 평균", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${vm.bestAverage ?: phase.average} ms", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                // 공개 연출이 끝나기 전에는 비활성화 → 연타로 바로 넘어가거나 중복 시작 방지
                Button(
                    onClick = vm::startSet,
                    enabled = revealed,
                    modifier = Modifier.widthIn(min = 220.dp).height(56.dp),
                ) {
                    Text("다시 도전", fontSize = 20.sp)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = vm::goHome, enabled = revealed) { Text("처음으로") }
            },
        )
        if (phase.newBest && revealed && !confettiPlayed) {
            Confetti(Modifier.fillMaxSize())
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(AnimConfig.CONFETTI_MS.toLong())
                confettiPlayed = true
            }
        }
    }
}

/** 한글이 음절 중간에서 줄바꿈되지 않도록 어절 안의 글자 사이에 WORD JOINER를 넣는다 (CSS keep-all과 비슷) */
private fun keepAll(text: String): String = buildString {
    text.forEachIndexed { i, c ->
        if (i > 0 && c.isHangul() && text[i - 1].let { it.isHangul() || it.isLetterOrDigit() }) append('\u2060')
        append(c)
    }
}

private fun Char.isHangul() = this in '\uAC00'..'\uD7A3'
