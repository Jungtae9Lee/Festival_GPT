package com.festivalgpt.ladder

import android.content.res.Configuration
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** 연출이 진행 중인 동안 매 프레임 갱신되는 현재 시각(ms). 끝나면 멈춘다. */
@Composable
private fun rememberNow(endMs: Long): Long {
    var now by remember { mutableLongStateOf(LadderViewModel.now()) }
    LaunchedEffect(endMs) {
        while (true) {
            withFrameMillis { }
            now = LadderViewModel.now()
            if (now > endMs + 50) break
        }
    }
    return now
}

/** 0..1 사이 진행률 */
private fun frac(elapsed: Long, duration: Long): Float =
    if (duration <= 0) 1f else (elapsed.toFloat() / duration).coerceIn(0f, 1f)

/** 결과 순간 "톡" 튀어 오르는 배율: 빠르게 커졌다가 살짝 출렁이며 제자리로 */
private fun popScale(t: Float): Float {
    if (t <= 0f || t >= 1f) return 1f
    val a = AnimConfig.ARRIVAL_POP_SCALE
    return if (t < 0.3f) {
        1f + a * FastOutSlowInEasing.transform(t / 0.3f)
    } else {
        val u = (t - 0.3f) / 0.7f
        1f + a * (1f - LinearOutSlowInEasing.transform(u)) - 0.05f * sin(u * PI.toFloat())
    }
}

private fun arrivalT(vm: LadderViewModel, now: Long): Float? {
    val a = vm.arrival ?: return null
    val t = frac(now - a.atMs, AnimConfig.ms(AnimConfig.ARRIVAL_POP_MS))
    return if (t < 1f) t else null
}

private fun runProgress(run: Run?, now: Long): Float? =
    run?.let { AnimConfig.RUN_EASING.transform(frac(now - it.startMs, it.durationMs)) }

@Composable
fun LadderScreen(vm: LadderViewModel) {
    val ladder = vm.ladder ?: return
    val colors = playerColors()
    val now = rememberNow(vm.animEndMs)
    val haptic = LocalHapticFeedback.current

    // 결과 도착 순간 진동 (회전으로 다시 그려질 때 또 울리지 않도록 막 도착한 경우에만)
    LaunchedEffect(vm.arrival) {
        val a = vm.arrival ?: return@LaunchedEffect
        if (LadderViewModel.now() - a.atMs < 300) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    }

    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        if (landscape) {
            Row(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                LadderBoard(vm, ladder, colors, now, Modifier.weight(1f).fillMaxHeight())
                Column(
                    Modifier
                        .width(220.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusCard(vm, colors, now)
                    Actions(vm, vertical = true)
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "사다리 타기",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                )
                StatusCard(vm, colors, now)
                LadderBoard(vm, ladder, colors, now, Modifier.weight(1f).fillMaxWidth())
                Actions(vm, vertical = false)
            }
        }
    }

    if (vm.showAll) {
        AllResultsDialog(vm, ladder, colors) { vm.showAll = false }
    }
}

@Composable
private fun StatusCard(vm: LadderViewModel, colors: List<Color>, now: Long) {
    val ladder = vm.ladder ?: return
    val run = vm.run
    val current = run?.player ?: vm.revealed.lastOrNull()
    val pop = if (run == null) arrivalT(vm, now)?.let(::popScale) ?: 1f else 1f
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().zIndex(1f),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).heightIn(min = 24.dp)) {
            when {
                vm.building -> Text(
                    "사다리를 그리는 중…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                run != null -> {
                    val p = runProgress(run, now) ?: 0f
                    val name = vm.displayName(run.player)
                    val prefix = if (vm.sequence) "(${vm.revealed.size + 1}/${vm.count}) " else ""
                    Text(
                        prefix + if (p >= AnimConfig.SUSPENSE_FROM) "두근두근… $name 님의 결과는?" else "$name 님이 내려가는 중…",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors[run.player % colors.size],
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                current == null -> Text(
                    "위의 이름을 눌러 사다리를 타 보세요!",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                vm.allRevealed && !vm.sequence -> Text(
                    "모든 결과를 공개했어요. 아래 칸에서 확인하세요!",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                else -> Text(
                    "${vm.displayName(current)}  →  ${vm.displayResult(ladder.destination(current))}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors[current % colors.size],
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    modifier = Modifier.scale(pop),
                )
            }
        }
    }
}

@Composable
private fun Actions(vm: LadderViewModel, vertical: Boolean) {
    val busy = vm.busy
    val buttons: List<@Composable (Modifier) -> Unit> = listOf(
        { m ->
            if (vm.sequence) {
                Button(onClick = { vm.skip() }, modifier = m) { Text("건너뛰기", maxLines = 1) }
            } else {
                Button(onClick = { vm.revealAll() }, enabled = !busy, modifier = m) { Text("전체 결과 보기", maxLines = 1) }
            }
        },
        { m -> FilledTonalButton(onClick = { vm.shuffle() }, enabled = !busy, modifier = m) { Text("다시 섞기", maxLines = 1) } },
        // 수정(=뒤로 가기)은 연출 중에도 누를 수 있다: 진행 중인 연출을 취소하고 입력 화면으로
        { m -> OutlinedButton(onClick = { vm.backToEdit() }, modifier = m) { Text("수정", maxLines = 1) } },
    )
    if (vertical) {
        buttons.forEach { it(Modifier.fillMaxWidth()) }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons[0](Modifier.weight(1.3f))
            buttons[1](Modifier.weight(1f))
            buttons[2](Modifier.weight(0.75f))
        }
    }
}

@Composable
private fun LadderBoard(
    vm: LadderViewModel,
    ladder: Ladder,
    colors: List<Color>,
    now: Long,
    modifier: Modifier,
) {
    val n = ladder.columns
    val small = n >= 6
    val labelSize = if (small) 12.sp else 14.sp
    val haptic = LocalHapticFeedback.current
    val pad = with(LocalDensity.current) { 10.dp.toPx() }
    // 결과칸 → 그 결과에 도착한 참가자
    val arrivedBy = remember(ladder, vm.revealed.toList()) {
        vm.revealed.associateBy { ladder.destination(it) }
    }
    var boardSize by remember { mutableStateOf(IntSize.Zero) }

    val run = vm.run
    val progress = runProgress(run, now)
    // 말의 현재 위치: 몇 번째 선분 위인지, 어느 세로줄 아래인지
    val trail = if (run != null && progress != null && boardSize != IntSize.Zero) {
        val sz = Size(boardSize.width.toFloat(), boardSize.height.toFloat())
        trail(ladder.path(run.player).map { toOffset(ladder, it, sz, pad) }, progress)
    } else null
    val candidateCol = trail?.let { t ->
        if (boardSize.width == 0) null
        else (t.tip.x / (boardSize.width.toFloat() / n) - 0.5f).roundToInt().coerceIn(0, n - 1)
    }
    // 가로줄로 꺾일 때마다 가볍게 "틱"
    val segment = trail?.segment ?: -1
    LaunchedEffect(run, segment) {
        if (run != null && segment % 2 == 1) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    val buildElapsed = if (vm.building) now - vm.buildStartMs else Long.MAX_VALUE
    val arrival = vm.arrival
    val arrT = arrivalT(vm, now)

    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            for (i in 0 until n) {
                val c = colors[i % colors.size]
                val done = i in vm.revealed
                val running = run?.player == i
                Box(Modifier.weight(1f).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = { vm.start(i) },
                        enabled = !vm.busy,
                        shape = RoundedCornerShape(10.dp),
                        color = if (done || running) c else MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = if (done || running) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(2.dp, c),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(4.dp)) {
                            Text(
                                vm.displayName(i),
                                fontSize = labelSize,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                lineHeight = labelSize * 1.15f,
                            )
                        }
                    }
                }
            }
        }

        val lineColor = MaterialTheme.colorScheme.outline
        val revealed = vm.revealed.toList()
        val pulse = 0.5f + 0.5f * sin(now / 110f)
        Canvas(Modifier.fillMaxWidth().weight(1f).onSizeChanged { boardSize = it }) {
            drawLadder(ladder, lineColor, buildElapsed, pad)
            val justArrived = if (arrT != null) arrival?.player else null
            for (i in revealed) {
                val w = if (i == justArrived) 7.dp.toPx() else 5.dp.toPx()
                drawTrail(ladder, i, 1f, colors[i % colors.size], w, pad, head = null)
            }
            if (run != null && progress != null) {
                drawTrail(ladder, run.player, progress, colors[run.player % colors.size], 7.dp.toPx(), pad, head = pulse)
            }
        }

        Row(Modifier.fillMaxWidth()) {
            for (col in 0 until n) {
                val who = arrivedBy[col]
                val c = who?.let { colors[it % colors.size] }
                val popping = arrT != null && arrival?.col == col
                val scale = if (popping) popScale(arrT!!) else 1f
                // 막 도착한 칸은 진한 색으로 번쩍였다가 옅어짐
                val bgAlpha = if (popping) 0.18f + 0.5f * (1f - arrT!!) else 0.18f
                // 말이 지금 지나가는 세로줄의 결과칸은 "여기일까?" 하고 테두리가 깜빡임
                val candidate = run != null && candidateCol == col && who == null
                val runColor = run?.let { colors[it.player % colors.size] }
                Box(
                    Modifier.weight(1f).padding(horizontal = 2.dp).zIndex(if (popping) 1f else 0f),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c?.copy(alpha = bgAlpha) ?: MaterialTheme.colorScheme.surfaceContainer,
                        border = when {
                            c != null -> BorderStroke(if (popping) 3.dp else 2.dp, c)
                            candidate && runColor != null -> BorderStroke(2.dp, runColor.copy(alpha = 0.35f + 0.5f * pulse))
                            else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).scale(scale),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                vm.displayResult(col),
                                fontSize = labelSize,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                lineHeight = labelSize * 1.15f,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (who != null) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    vm.displayName(who),
                                    fontSize = if (small) 9.sp else 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = c!!,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun toOffset(ladder: Ladder, p: PathPoint, size: Size, pad: Float): Offset {
    val colW = size.width / ladder.columns
    val x = (p.col + 0.5f) * colW
    val usable = size.height - pad * 2
    val y = pad + (p.row + 1f) / (ladder.rows + 1f) * usable
    return Offset(x, y)
}

private fun lerp(a: Offset, b: Offset, t: Float) = Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

/** 사다리 그리기. buildElapsed: 그려지는 연출 시작 후 경과 시간(끝났으면 Long.MAX_VALUE) */
private fun DrawScope.drawLadder(ladder: Ladder, color: Color, buildElapsed: Long, pad: Float) {
    val w = 3.dp.toPx()
    val e = buildElapsed - AnimConfig.ms(AnimConfig.BUILD_DELAY_MS)
    val vertMs = AnimConfig.ms(AnimConfig.BUILD_VERTICAL_MS)
    val v = FastOutSlowInEasing.transform(frac(e, vertMs))
    if (v <= 0f) return
    for (c in 0 until ladder.columns) {
        val top = toOffset(ladder, PathPoint(c.toFloat(), -1f), size, pad)
        val bottom = toOffset(ladder, PathPoint(c.toFloat(), ladder.rows.toFloat()), size, pad)
        drawLine(color, top, lerp(top, bottom, v), strokeWidth = w, cap = StrokeCap.Round)
    }
    val growMs = AnimConfig.ms(AnimConfig.BUILD_RUNG_GROW_MS)
    ladder.rungOrder.forEachIndexed { k, (r, c) ->
        val appear = vertMs + k * ladder.rungStaggerMs
        val g = LinearOutSlowInEasing.transform(frac(e - appear, growMs))
        if (g > 0f) {
            val a = toOffset(ladder, PathPoint(c.toFloat(), r.toFloat()), size, pad)
            val b = toOffset(ladder, PathPoint(c + 1f, r.toFloat()), size, pad)
            drawLine(color, a, lerp(a, b, g), strokeWidth = w, cap = StrokeCap.Round)
        }
    }
}

private class Trail(val path: Path, val tip: Offset, val segment: Int)

/** 경로 꼭짓점을 따라 progress(길이 비율)만큼 잘라낸 궤적. 길이 기준이라 가로줄에서 꺾이는 모습이 그대로 보인다. */
private fun trail(pts: List<Offset>, progress: Float): Trail {
    val lengths = pts.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
    var remaining = lengths.sum() * progress.coerceIn(0f, 1f)
    val path = Path().apply { moveTo(pts[0].x, pts[0].y) }
    var tip = pts[0]
    var segment = 0
    for (k in lengths.indices) {
        segment = k
        val seg = lengths[k]
        if (remaining >= seg && k < lengths.lastIndex) {
            path.lineTo(pts[k + 1].x, pts[k + 1].y)
            tip = pts[k + 1]
            remaining -= seg
        } else {
            val t = if (seg == 0f) 0f else (remaining / seg).coerceAtMost(1f)
            tip = lerp(pts[k], pts[k + 1], t)
            path.lineTo(tip.x, tip.y)
            break
        }
    }
    return Trail(path, tip, segment)
}

/** head: null이면 말 없이 선만, 값이 있으면 그 값(0..1)으로 맥박 치는 말을 끝에 그린다 */
private fun DrawScope.drawTrail(
    ladder: Ladder,
    start: Int,
    progress: Float,
    color: Color,
    width: Float,
    pad: Float,
    head: Float?,
) {
    val t = trail(ladder.path(start).map { toOffset(ladder, it, size, pad) }, progress)
    drawPath(t.path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (head != null) {
        drawCircle(color.copy(alpha = 0.18f + 0.12f * head), radius = width * (2.3f + 0.5f * head), center = t.tip)
        drawCircle(color, radius = width * 1.45f, center = t.tip)
        drawCircle(Color.White, radius = width * 0.6f, center = t.tip)
    }
}

@Composable
private fun AllResultsDialog(vm: LadderViewModel, ladder: Ladder, colors: List<Color>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        dismissButton = {
            TextButton(onClick = { onDismiss(); vm.shuffle() }) { Text("다시 섞기") }
        },
        title = { Text("전체 결과") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                for (i in 0 until ladder.columns) {
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            vm.displayName(i),
                            color = colors[i % colors.size],
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            vm.displayResult(ladder.destination(i)),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
    )
}
