package com.festivalgpt.ladder

import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.hypot

@Composable
fun LadderScreen(vm: LadderViewModel) {
    val ladder = vm.ladder ?: return
    val colors = playerColors()
    val progress = remember { Animatable(0f) }

    LaunchedEffect(vm.animationToken) {
        val i = vm.animating ?: return@LaunchedEffect
        progress.snapTo(0f)
        val steps = ladder.path(i).size
        progress.animateTo(1f, tween(durationMillis = 900 + steps * 110, easing = LinearEasing))
        vm.finishAnimation(i)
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
                LadderBoard(vm, ladder, colors, progress.value, Modifier.weight(1f).fillMaxHeight())
                Column(
                    Modifier
                        .width(220.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusCard(vm, colors)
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
                StatusCard(vm, colors)
                LadderBoard(vm, ladder, colors, progress.value, Modifier.weight(1f).fillMaxWidth())
                Actions(vm, vertical = false)
            }
        }
    }

    if (vm.showAll) {
        AllResultsDialog(vm, ladder, colors) { vm.showAll = false }
    }
}

@Composable
private fun StatusCard(vm: LadderViewModel, colors: List<Color>) {
    val ladder = vm.ladder ?: return
    val current = vm.animating ?: vm.revealed.lastOrNull()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp).heightIn(min = 24.dp)) {
            when {
                current == null -> Text(
                    "위의 이름을 눌러 사다리를 타 보세요!",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                vm.allRevealed -> Text(
                    "모든 결과를 공개했어요. 아래 칸에서 확인하세요!",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
                vm.animating != null -> Text(
                    "${vm.displayName(current)} 님이 내려가는 중…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors[current % colors.size],
                    fontWeight = FontWeight.SemiBold,
                )
                else -> Text(
                    "${vm.displayName(current)}  →  ${vm.displayResult(ladder.destination(current))}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors[current % colors.size],
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun Actions(vm: LadderViewModel, vertical: Boolean) {
    val buttons: List<@Composable (Modifier) -> Unit> = listOf(
        { m -> Button(onClick = { vm.revealAll() }, modifier = m) { Text("전체 결과 보기", maxLines = 1) } },
        { m -> FilledTonalButton(onClick = { vm.shuffle() }, modifier = m) { Text("다시 섞기", maxLines = 1) } },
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
    progress: Float,
    modifier: Modifier,
) {
    val n = ladder.columns
    val small = n >= 6
    val labelSize = if (small) 12.sp else 14.sp
    // 결과칸 → 그 결과에 도착한 참가자
    val arrivedBy = remember(ladder, vm.revealed.toList()) {
        vm.revealed.associateBy { ladder.destination(it) }
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            for (i in 0 until n) {
                val c = colors[i % colors.size]
                val done = i in vm.revealed
                val running = vm.animating == i
                Box(Modifier.weight(1f).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        onClick = { vm.start(i) },
                        enabled = vm.animating == null,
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
        val animating = vm.animating
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            drawLadder(ladder, lineColor)
            for (i in revealed) {
                if (i != animating) drawPath(ladder, i, 1f, colors[i % colors.size], 5.dp.toPx(), head = false)
            }
            if (animating != null) {
                drawPath(ladder, animating, progress, colors[animating % colors.size], 7.dp.toPx(), head = true)
            }
        }

        Row(Modifier.fillMaxWidth()) {
            for (col in 0 until n) {
                val who = arrivedBy[col]
                val c = who?.let { colors[it % colors.size] }
                Box(Modifier.weight(1f).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c?.copy(alpha = 0.18f) ?: MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(if (c != null) 2.dp else 1.dp, c ?: MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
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

private fun DrawScope.toOffset(ladder: Ladder, p: PathPoint): Offset {
    val pad = 10.dp.toPx()
    val colW = size.width / ladder.columns
    val x = (p.col + 0.5f) * colW
    val usable = size.height - pad * 2
    val y = pad + (p.row + 1f) / (ladder.rows + 1f) * usable
    return Offset(x, y)
}

private fun DrawScope.drawLadder(ladder: Ladder, color: Color) {
    val w = 3.dp.toPx()
    for (c in 0 until ladder.columns) {
        drawLine(
            color,
            toOffset(ladder, PathPoint(c.toFloat(), -1f)),
            toOffset(ladder, PathPoint(c.toFloat(), ladder.rows.toFloat())),
            strokeWidth = w,
            cap = StrokeCap.Round,
        )
    }
    for (r in 0 until ladder.rows) {
        for (c in 0 until ladder.columns - 1) {
            if (ladder.rungs[r][c]) {
                drawLine(
                    color,
                    toOffset(ladder, PathPoint(c.toFloat(), r.toFloat())),
                    toOffset(ladder, PathPoint(c + 1f, r.toFloat())),
                    strokeWidth = w,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

private fun DrawScope.drawPath(
    ladder: Ladder,
    start: Int,
    progress: Float,
    color: Color,
    width: Float,
    head: Boolean,
) {
    val pts = ladder.path(start).map { toOffset(ladder, it) }
    val lengths = pts.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
    val total = lengths.sum()
    var remaining = total * progress.coerceIn(0f, 1f)
    val path = Path().apply { moveTo(pts[0].x, pts[0].y) }
    var tip = pts[0]
    for (k in lengths.indices) {
        val seg = lengths[k]
        if (remaining >= seg) {
            path.lineTo(pts[k + 1].x, pts[k + 1].y)
            tip = pts[k + 1]
            remaining -= seg
        } else {
            val t = if (seg == 0f) 0f else remaining / seg
            tip = Offset(pts[k].x + (pts[k + 1].x - pts[k].x) * t, pts[k].y + (pts[k + 1].y - pts[k].y) * t)
            path.lineTo(tip.x, tip.y)
            break
        }
    }
    drawPath(path, color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
    if (head) {
        drawCircle(color, radius = width * 1.3f, center = tip)
        drawCircle(Color.White, radius = width * 0.55f, center = tip)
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
