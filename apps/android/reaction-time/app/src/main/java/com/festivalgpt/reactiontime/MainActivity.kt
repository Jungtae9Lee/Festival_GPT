package com.festivalgpt.reactiontime

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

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

@Composable
fun ReactionTheme(content: @Composable () -> Unit) {
    val scheme = if (isSystemInDarkTheme()) {
        darkColorScheme(primary = Color(0xFF81C784), onPrimary = Color(0xFF00390A))
    } else {
        lightColorScheme(primary = Green, onPrimary = Color.White)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
fun ReactionApp(vm: GameViewModel = viewModel()) {
    val phase = vm.phase
    BackHandler(enabled = phase != Phase.Home) { vm.goHome() }

    when (phase) {
        Phase.Home -> HomeScreen(vm)
        is Phase.Finished -> FinishedScreen(vm, phase)
        else -> GameScreen(vm, phase)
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
    val (bg, title, subtitle) = when (phase) {
        Phase.Waiting -> Triple(Red, "기다리세요…", "초록색이 되면 바로 탭!")
        Phase.Go -> Triple(Green, "지금 탭!", "")
        Phase.TooEarly -> Triple(Orange, "너무 빨라요! 🙈", "초록색이 될 때까지 기다리세요.\n탭해서 이번 회차 다시 하기")
        is Phase.RoundResult -> Triple(
            Blue,
            "${phase.ms} ms",
            if (vm.results.size >= TOTAL_ROUNDS) "탭해서 결과 보기" else "탭해서 다음 회차",
        )
        else -> Triple(Red, "", "")
    }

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
            Text(
                title,
                color = Color.White,
                fontSize = if (phase is Phase.RoundResult) 64.sp else 44.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (subtitle.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                )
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
                Box(
                    Modifier
                        .size(10.dp)
                        .background(
                            if (i < done) Color.White else Color.White.copy(alpha = 0.35f),
                            CircleShape,
                        ),
                )
            }
        }
    }
}

@Composable
private fun FinishedScreen(vm: GameViewModel, phase: Phase.Finished) {
    val rating = remember(phase.average) { keepAll(ratingFor(phase.average)) }
    AdaptiveScreen(
        top = {
            Text("${TOTAL_ROUNDS}회 평균", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${phase.average} ms",
                fontSize = 60.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            if (phase.newBest) {
                Text("🏆 최고 기록 갱신!", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Text(
                rating,
                style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
            )
        },
        bottom = {
            Card(
                Modifier.widthIn(max = 420.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            ) {
                Column(Modifier.padding(16.dp)) {
                    vm.results.forEachIndexed { i, ms ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${i + 1}회차")
                            Text("$ms ms", fontWeight = FontWeight.SemiBold)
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
            Button(onClick = vm::startSet, modifier = Modifier.widthIn(min = 220.dp).height(56.dp)) {
                Text("다시 도전", fontSize = 20.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = vm::goHome) { Text("처음으로") }
        },
    )
}

/** 한글이 음절 중간에서 줄바꿈되지 않도록 어절 안의 글자 사이에 WORD JOINER를 넣는다 (CSS keep-all과 비슷) */
private fun keepAll(text: String): String = buildString {
    text.forEachIndexed { i, c ->
        if (i > 0 && c.isHangul() && text[i - 1].let { it.isHangul() || it.isLetterOrDigit() }) append('\u2060')
        append(c)
    }
}

private fun Char.isHangul() = this in '\uAC00'..'\uD7A3'
