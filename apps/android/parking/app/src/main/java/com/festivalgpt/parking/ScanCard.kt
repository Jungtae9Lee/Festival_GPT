package com.festivalgpt.parking

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/**
 * 입력 화면의 사진 카드: 사진 + 글자 읽기 연출 + 찾은 후보 칩.
 * 모든 움직임은 withFrameNanos 기반(애니메이터 배율과 무관).
 */
@Composable
fun ScanCard(photo: String, d: Draft, vm: ParkingViewModel) {
    val p = Pal
    val sc = d.scan
    val reading = sc.phase == ScanPhase.Reading
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(18.dp)),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
            PhotoImage(photo, Modifier.fillMaxSize())
            ScanOverlay(reading, Modifier.fillMaxSize())
        }
        Column(Modifier.padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            when (sc.phase) {
                ScanPhase.Reading -> ReadingLabel()
                ScanPhase.Done -> Candidates(d, vm)
                ScanPhase.Failed -> {
                    Text("표지 글자를 찾지 못했어요", style = Type.heading, color = p.ink)
                    Text(
                        "아래에서 층·구역을 직접 눌러 주세요. 표지가 화면 가운데에 크게, 흔들리지 않게 찍히면 더 잘 읽어요.",
                        style = Type.caption, color = p.ink2, modifier = Modifier.padding(top = 2.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    BigButton("다시 읽기", vm::scanPhoto, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 48.dp)
                }
                ScanPhase.Confirmed -> Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(Glyph.Check, p.ink2, size = 18.dp)
                    Text("  사진에서 읽은 값을 썼어요", style = Type.label, color = p.ink2, modifier = Modifier.weight(1f))
                    Text(
                        "후보 다시 보기", style = Type.label, color = p.ink,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = vm::reopenScan).padding(8.dp),
                    )
                }
                ScanPhase.Idle -> BigButton("이 사진에서 층·구역 읽기", vm::scanPhoto, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 48.dp)
            }
        }
    }
}

@Composable
private fun ReadingLabel() {
    val p = Pal
    var dots by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            dots = ((now - start) / 1_000_000f / 400f) % 4f
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics { contentDescription = "표지 글자 읽는 중" }) {
        Text("표지 글자 읽는 중", style = Type.heading, color = p.ink)
        Text(".".repeat(dots.toInt()), style = Type.heading, color = p.ink, modifier = Modifier.widthIn(min = 24.dp))
    }
    Text("인터넷 없이 이 기기 안에서 읽어요", style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 2.dp))
}

/**
 * 읽는 동안: 사진이 살짝 어두워지고 노란 스캔 선이 위아래로 오가며 모서리 표시가 숨 쉰다.
 * 끝나면 0.35초에 걸쳐 걷힌다.
 */
@Composable
private fun ScanOverlay(reading: Boolean, modifier: Modifier) {
    val p = Pal
    var phase by remember { mutableFloatStateOf(0f) }
    var shown by remember { mutableFloatStateOf(if (reading) 1f else 0f) }
    LaunchedEffect(reading) {
        if (reading) {
            shown = 1f
            val start = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                phase = ((now - start) / 1_000_000f % SWEEP_MS) / SWEEP_MS
            }
        } else if (shown > 0f) {
            val from = shown
            runFrames(350) { t -> shown = from * (1f - Ease.outCubic(t)) }
        }
    }
    if (shown <= 0f) return
    Canvas(modifier.graphicsLayer { alpha = shown }) {
        drawRect(Color.Black.copy(alpha = 0.38f))
        // 위→아래→위 왕복
        val tri = if (phase < 0.5f) phase * 2f else 2f - phase * 2f
        val y = size.height * (0.08f + 0.84f * Ease.inOutCubic(tri))
        val band = size.height * 0.22f
        val down = phase < 0.5f
        drawRect(
            Brush.verticalGradient(
                if (down) listOf(Color.Transparent, p.accent.copy(alpha = 0.35f)) else listOf(p.accent.copy(alpha = 0.35f), Color.Transparent),
                startY = if (down) y - band else y, endY = if (down) y else y + band,
            ),
            topLeft = Offset(0f, if (down) y - band else y), size = Size(size.width, band),
        )
        drawLine(p.accent, Offset(0f, y), Offset(size.width, y), strokeWidth = 3.dp.toPx())
        // 모서리 표시
        val breathe = (sin(phase * 2 * Math.PI * 2).toFloat() + 1f) / 2f
        val inset = 14.dp.toPx() + 4.dp.toPx() * breathe
        val arm = 26.dp.toPx()
        val w = 4.dp.toPx()
        val l = inset; val t = inset; val r = size.width - inset; val b = size.height - inset
        fun corner(x: Float, yy: Float, dx: Float, dy: Float) {
            drawLine(p.accent, Offset(x, yy), Offset(x + dx * arm, yy), w, StrokeCap.Round)
            drawLine(p.accent, Offset(x, yy), Offset(x, yy + dy * arm), w, StrokeCap.Round)
        }
        corner(l, t, 1f, 1f); corner(r, t, -1f, 1f); corner(l, b, 1f, -1f); corner(r, b, -1f, -1f)
    }
}

private const val SWEEP_MS = 1800f

/**
 * 찾은 층·구역 후보. 자동으로 고른 칩은 노랗게, 다른 칩을 누르면 바뀐다. 칩이 하나씩 떠오른다.
 * 진행률은 graphicsLayer 안(그리기 단계)에서 읽어야 매 프레임 갱신된다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Candidates(d: Draft, vm: ParkingViewModel) {
    val p = Pal
    val r = d.scan.result ?: return
    val total = r.floors.size + r.zones.size
    var reveal by remember(r) { mutableFloatStateOf(0f) }
    LaunchedEffect(r) { runFrames(450 + 90 * total) { reveal = it } }
    fun chipT(i: Int): Float {
        val step = 1f / (total + 3)
        return Ease.outBack(Ease.segment(reveal, i * step, i * step + 4 * step), 2f)
    }

    val filled = listOfNotNull(d.scan.autoFloor, d.scan.autoZone).joinToString(" · ")
    Text("$filled 자동으로 채웠어요", style = Type.heading, color = p.ink)
    Text(
        when {
            d.scan.autoFloor == null -> "층은 찾지 못했어요. 아래에서 골라 주세요."
            d.scan.autoZone == null -> "구역은 찾지 못했어요. 아래에서 눌러 주세요."
            else -> "다르면 다른 후보를 누르거나 아래에서 고쳐 주세요."
        },
        style = Type.caption, color = p.ink2, modifier = Modifier.padding(top = 2.dp),
    )
    var i = 0
    if (r.floors.isNotEmpty()) {
        ChipRow("층") {
            r.floors.forEach { f -> val k = i++; Chip(f, d.floor == f, { chipT(k) }) { vm.pickFloorChip(f) } }
        }
    }
    if (r.zones.isNotEmpty()) {
        ChipRow("구역") {
            r.zones.forEach { z -> val k = i++; Chip(z, d.zone == z, { chipT(k) }) { vm.pickZoneChip(z) } }
        }
    }
    if (r.lines.isNotEmpty()) {
        Text(
            "읽은 글자: " + r.lines.joinToString("  ·  "),
            style = Type.caption, color = p.ink3, maxLines = 2, modifier = Modifier.padding(top = 10.dp),
        )
    }
    Spacer(Modifier.height(12.dp))
    BigButton("이대로 확인", vm::confirmScan, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, height = 48.dp, leading = Glyph.Check)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(label: String, content: @Composable () -> Unit) {
    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = Type.label, color = Pal.ink3, modifier = Modifier.width(40.dp).padding(top = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, progress: () -> Float, onClick: () -> Unit) {
    val p = Pal
    Box(
        Modifier
            .graphicsLayer { val t = progress(); alpha = t.coerceIn(0f, 1f); scaleX = 0.6f + 0.4f * t; scaleY = 0.6f + 0.4f * t; translationY = (1f - t) * 10.dp.toPx() }
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(if (selected) p.accent else p.surface2)
            .border(1.dp, if (selected) p.accent else p.line, RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClickLabel = if (selected) "선택 해제" else "이 값으로", onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.title, color = if (selected) p.onAccent else p.ink)
    }
}
