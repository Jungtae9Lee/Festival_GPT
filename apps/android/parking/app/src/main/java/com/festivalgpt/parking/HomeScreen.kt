package com.festivalgpt.parking

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun HomeScreen(vm: ParkingViewModel, st: ParkingState) {
    val p = Pal
    val now = rememberNow()
    var detail by rememberSaveable { mutableStateOf<Long?>(null) }
    var askLeave by rememberSaveable { mutableStateOf(false) }
    var viewPhoto by rememberSaveable { mutableStateOf<String?>(null) }
    val wide = LocalConfiguration.current.screenWidthDp > 600

    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(Modifier.fillMaxWidth().widthIn(max = 560.dp).padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("어디 댔지", style = Type.title, color = p.ink, modifier = Modifier.weight(1f))
                IconTap(Glyph.Gear, "설정", { vm.open(Screen.Settings) })
            }
        }
        val cur = st.current
        if (cur == null) {
            item { ParkHereButton(onClick = vm::startEntry, modifier = Modifier.widthIn(max = 560.dp)) }
        } else {
            item {
                ParkedCard(
                    s = cur, now = now, fee = st.settings.fee,
                    highlight = vm.highlightParkedAt == cur.parkedAt, onHighlightDone = vm::highlightDone,
                    onEdit = vm::editCurrent, onPhoto = { viewPhoto = it }, wide = wide,
                    modifier = Modifier.widthIn(max = 560.dp),
                )
            }
            item {
                Column(Modifier.widthIn(max = 560.dp).padding(top = 12.dp)) {
                    BigButton("출차 완료", { askLeave = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Ink, height = 64.dp, leading = Glyph.Check)
                    Spacer(Modifier.height(8.dp))
                    BigButton("다른 곳에 새로 주차", vm::startEntry, Modifier.fillMaxWidth(), kind = ButtonKind.Outline, height = 52.dp)
                }
            }
        }
        item {
            SectionLabel("최근 기록", Modifier.widthIn(max = 560.dp).padding(top = 12.dp), trailing = if (st.history.isEmpty()) null else "${st.history.size}건")
        }
        if (st.history.isEmpty()) {
            item {
                Text(
                    "출차 완료한 주차가 여기에 쌓여요. 자주 대는 층은 다음 입력 때 먼저 보여 줘요.",
                    style = Type.body, color = p.ink3, modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        } else {
            items(st.history.take(20), key = { it.parkedAt }) { h ->
                HistoryRow(h, now, Modifier.widthIn(max = 560.dp)) { detail = h.parkedAt }
            }
        }
    }

    if (askLeave) {
        ConfirmDialog(
            title = "출차 완료할까요?",
            text = "지금 주차 기록을 끝내고 최근 기록으로 옮겨요." + (st.current?.let { " (${ParkingLogic.duration(now - it.parkedAt)} 주차)" } ?: ""),
            confirm = "출차 완료", onConfirm = vm::leave, onDismiss = { askLeave = false },
        )
    }
    detail?.let { id ->
        val h = st.history.firstOrNull { it.parkedAt == id }
        if (h == null) detail = null else HistoryDialog(h, st.settings.fee, onDelete = { vm.deleteHistory(id); detail = null }, onPhoto = { viewPhoto = it }, onDismiss = { detail = null })
    }
    viewPhoto?.let { PhotoViewer(it) { viewPhoto = null } }
}

@Composable
private fun ParkHereButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = Pal
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = 300.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(p.accent)
            .clickable(role = Role.Button, onClickLabel = "여기 주차", onClick = onClick)
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.size(84.dp).clip(RoundedCornerShape(20.dp)).background(p.onAccent),
            contentAlignment = Alignment.Center,
        ) { Text("P", style = Type.floor.copy(fontSize = Type.display.fontSize * 2, lineHeight = Type.display.fontSize * 2), color = p.accent) }
        Column {
            Text("여기 주차", style = Type.floor.copy(fontSize = Type.zone.fontSize, lineHeight = Type.zone.lineHeight), color = p.onAccent)
            Spacer(Modifier.height(6.dp))
            Text("층·구역을 두 번 눌러 기록해요", style = Type.body, color = p.onAccent.copy(alpha = 0.75f))
        }
    }
}

@Composable
private fun ParkedCard(
    s: ParkingSession, now: Long, fee: FeeRule, highlight: Boolean, onHighlightDone: () -> Unit,
    onEdit: () -> Unit, onPhoto: (String) -> Unit, wide: Boolean, modifier: Modifier = Modifier,
) {
    val p = Pal
    val ctx = LocalContext.current
    // 층 강조 연출(프레임 시간 기반): 표지가 크게 들어왔다 자리 잡고, 테두리 파동이 두 번 퍼진다.
    var scale by remember { mutableFloatStateOf(1f) }
    var ring by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(highlight) {
        if (!highlight) return@LaunchedEffect
        runFrames(1100) { t ->
            val a = Ease.segment(t, 0f, 0.55f)
            scale = 1.6f - 0.6f * Ease.outBack(a, 2.2f)
            ring = Ease.segment(t, 0.25f, 1f)
        }
        scale = 1f; ring = -1f
        onHighlightDone()
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(p.surface)
            .border(1.dp, p.line, RoundedCornerShape(24.dp))
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(p.accent, 10.dp)
            Text("  지금 주차 중", style = Type.label, color = p.ink2, modifier = Modifier.weight(1f))
            TextButton(onClick = onEdit) { Text("수정", style = Type.label, color = p.ink) }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f) }
                    .drawBehind {
                        if (ring in 0f..1f) {
                            for (k in 0..1) {
                                val r = (ring - k * 0.3f).coerceIn(0f, 1f)
                                if (r <= 0f || r >= 1f) continue
                                val grow = 22.dp.toPx() * Ease.outCubic(r)
                                drawRoundRect(
                                    p.accent.copy(alpha = (1f - r) * 0.9f),
                                    topLeft = Offset(-grow, -grow), size = Size(size.width + grow * 2, size.height + grow * 2),
                                    cornerRadius = CornerRadius(18.dp.toPx() + grow), style = Stroke(3.dp.toPx()),
                                )
                            }
                        }
                    },
            ) {
                FloorTile(s.floor, Type.floor, pad = PaddingValues(horizontal = 20.dp, vertical = 8.dp))
            }
            Spacer(Modifier.size(18.dp))
            Column(Modifier.weight(1f)) {
                Text(s.zone.ifBlank { "구역 없음" }, style = if (s.zone.isBlank()) Type.title else Type.zone, color = if (s.zone.isBlank()) p.ink3 else p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.floor == ParkingLogic.OUTDOOR || s.floor.isBlank()) Unit
                else Text(floorWords(s.floor), style = Type.label, color = p.ink2)
            }
        }
        if (s.memo.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            Text(s.memo, style = Type.heading, color = p.ink)
        }
        s.photoPath?.let { path ->
            Spacer(Modifier.height(16.dp))
            PhotoImage(
                path,
                Modifier.fillMaxWidth().aspectRatio(if (wide) 16f / 9f else 4f / 3f).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = "사진 크게 보기") { onPhoto(path) },
            )
        }
        Spacer(Modifier.height(18.dp))
        Hairline()
        Spacer(Modifier.height(16.dp))
        Row {
            Labeled("주차 시각", ParkingLogic.hhmm(s.parkedAt), ParkingLogic.dateLabel(s.parkedAt), Modifier.weight(1f))
            Labeled("경과", ParkingLogic.clock(now - s.parkedAt), ParkingLogic.duration(now - s.parkedAt), Modifier.weight(1.2f))
        }
        ParkingLogic.estimateFee(fee, now - s.parkedAt)?.let { won ->
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface2).padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("예상 주차비", style = Type.label, color = p.ink2, modifier = Modifier.weight(1f))
                Text(ParkingLogic.won(won), style = Type.title, color = p.ink)
            }
        }
        if (s.hasLocation) {
            val lat = s.lat!!; val lng = s.lng!!
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.Pin, p.ink2, size = 18.dp)
                Text(
                    "  저장한 위치까지 길 안내" + (s.accuracyM?.let { " · 오차 약 ${it.toInt()}m" } ?: ""),
                    style = Type.caption, color = p.ink2,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MapLauncher.App.entries.forEach { app ->
                    BigButton(app.label, {
                        if (!MapLauncher.open(ctx, app, lat, lng)) {
                            if (!MapLauncher.openAny(ctx, lat, lng)) Toast.makeText(ctx, "${app.label} 앱이 없어요", Toast.LENGTH_SHORT).show()
                            else Toast.makeText(ctx, "${app.label}이 없어 다른 지도 앱으로 열었어요", Toast.LENGTH_SHORT).show()
                        }
                    }, Modifier.weight(1f), kind = ButtonKind.Outline, height = 52.dp, leading = Glyph.Nav)
                }
            }
        }
    }
}

/** "B2" → "지하 2층", "3F" → "지상 3층" */
fun floorWords(floor: String): String {
    val n = ParkingLogic.floorToNumber(floor) ?: return floor
    return if (n < 0) "지하 ${-n}층" else "지상 ${n}층"
}

@Composable
private fun HistoryRow(h: ParkingSession, now: Long, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = Pal
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FloorTile(h.floor, Type.heading, minWidth = 40.dp, radius = 10.dp, pad = PaddingValues(horizontal = 6.dp, vertical = 8.dp))
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(h.zone.ifBlank { h.memo.ifBlank { "구역 없음" } }, style = Type.heading, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                ParkingLogic.startLabel(h.parkedAt, now) + (h.endedAt?.let { " · " + ParkingLogic.duration(it - h.parkedAt) } ?: ""),
                style = Type.caption, color = p.ink3,
            )
        }
        if (h.photoPath != null) GlyphIcon(Glyph.Image, p.ink3, size = 18.dp)
        if (h.hasLocation) { Spacer(Modifier.size(6.dp)); GlyphIcon(Glyph.Pin, p.ink3, size = 18.dp) }
    }
}

@Composable
private fun HistoryDialog(h: ParkingSession, fee: FeeRule, onDelete: () -> Unit, onPhoto: (String) -> Unit, onDismiss: () -> Unit) {
    val p = Pal
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FloorTile(h.floor, Type.title, radius = 10.dp, pad = PaddingValues(horizontal = 10.dp, vertical = 4.dp))
                Text("  " + h.zone.ifBlank { "구역 없음" }, style = Type.title, color = p.ink)
            }
        },
        text = {
            Column {
                Text("${ParkingLogic.dateLabel(h.parkedAt)} ${ParkingLogic.hhmm(h.parkedAt)} 주차", style = Type.body, color = p.ink2)
                h.endedAt?.let {
                    Text("${ParkingLogic.hhmm(it)} 출차 · ${ParkingLogic.duration(it - h.parkedAt)}", style = Type.body, color = p.ink2)
                    ParkingLogic.estimateFee(fee, it - h.parkedAt)?.let { w -> Text("예상 주차비 ${ParkingLogic.won(w)}", style = Type.body, color = p.ink2) }
                }
                if (h.memo.isNotBlank()) Text(h.memo, style = Type.body, color = p.ink, modifier = Modifier.padding(top = 8.dp))
                h.photoPath?.let { path ->
                    PhotoImage(path, Modifier.padding(top = 12.dp).fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)).clickable { onPhoto(path) })
                }
                if (h.hasLocation) {
                    TextButton(onClick = { if (!MapLauncher.openAny(ctx, h.lat!!, h.lng!!)) Toast.makeText(ctx, "지도 앱이 없어요", Toast.LENGTH_SHORT).show() }) {
                        Text("지도에서 위치 보기", style = Type.label, color = p.ink)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기", style = Type.heading, color = p.ink) } },
        dismissButton = { TextButton(onClick = onDelete) { Text("기록 삭제", style = Type.heading, color = p.danger) } },
    )
}

@Composable
fun PhotoViewer(path: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).clickable(onClickLabel = "닫기", onClick = onDismiss)) {
            PhotoImage(path, Modifier.fillMaxSize(), maxSide = 2000, contentScale = ContentScale.Fit)
            Box(Modifier.safeDrawingPadding().padding(8.dp).align(Alignment.TopEnd)) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.5f)).clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Close, androidx.compose.ui.graphics.Color.White)
                }
            }
        }
    }
}
