package com.festivalgpt.parking

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ParkingApp(vm: ParkingViewModel) {
    val st by vm.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(Pal.bg)) {
        val s = st ?: return@Box
        when (vm.screen) {
            Screen.Home -> HomeScreen(vm, s)
            Screen.Entry -> EntryScreen(vm, s)
            Screen.Settings -> SettingsScreen(vm, s)
        }
        vm.confirming?.let { SavedOverlay(it, vm::confirmDone) }
    }
}

/**
 * 저장 확인 연출(1.5초, 프레임 시간 기반).
 * 배경이 덮이고 → 노란 원이 튀어나오며 → 체크 표시가 그려지고 → 층·구역이 올라온 뒤 → 사라진다.
 */
@Composable
private fun SavedOverlay(s: ParkingSession, onDone: () -> Unit) {
    val p = Pal
    var t by remember(s.parkedAt) { mutableFloatStateOf(0f) }
    LaunchedEffect(s.parkedAt) {
        runFrames(1500) { t = it }
        onDone()
    }
    val fadeIn = Ease.segment(t, 0f, 0.12f)
    val fadeOut = 1f - Ease.segment(t, 0.86f, 1f)
    val circle = Ease.outBack(Ease.segment(t, 0.05f, 0.4f), 2.4f)
    val check = Ease.inOutCubic(Ease.segment(t, 0.3f, 0.58f))
    val text = Ease.outCubic(Ease.segment(t, 0.45f, 0.72f))
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fadeIn * fadeOut }
            .background(p.bg.copy(alpha = 0.94f))
            .clickable(remember { MutableInteractionSource() }, null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(132.dp)) {
                val r = size.minDimension / 2f * circle
                drawCircle(p.accent, r)
                val u = size.minDimension / 24f
                val path = Path().apply { moveTo(7f * u, 12.5f * u); lineTo(10.6f * u, 16f * u); lineTo(17.2f * u, 8.6f * u) }
                val pm = PathMeasure().apply { setPath(path, false) }
                val seg = Path()
                pm.getSegment(0f, pm.length * check, seg, true)
                if (check > 0f) drawPath(seg, p.onAccent, style = Stroke(2.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawCircle(p.accent.copy(alpha = 0.35f * (1f - circle.coerceIn(0f, 1f) * 0.6f)), r * 1.18f, Offset(center.x, center.y), style = Stroke(2.dp.toPx()))
            }
            Spacer(Modifier.height(24.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer { alpha = text; translationY = (1f - text) * 24.dp.toPx() },
            ) {
                Text(s.placeLabel, style = Type.display, color = p.ink)
                Spacer(Modifier.height(4.dp))
                Text("${ParkingLogic.hhmm(s.parkedAt)} 주차를 기억했어요", style = Type.body, color = p.ink2)
            }
        }
    }
}
