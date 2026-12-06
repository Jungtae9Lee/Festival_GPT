package com.festivalgpt.parking

import android.Manifest
import android.app.Activity
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/**
 * 홈의 "남은 자리" 카드. 버튼을 눌러야만 시작한다:
 * 자리 확인 → (알림 권한) → 시스템 화면 캡처 동의 → 화면 공유 시작 + 아우어티 열기 → 알림의 '지금 읽기'.
 */
@Composable
fun SpotCheckCard(vm: ParkingViewModel, st: ParkingState, modifier: Modifier = Modifier) {
    val p = Pal
    val ctx = LocalContext.current
    val phase by SpotCheckBus.phase.collectAsState()
    val memLines by SpotCheckBus.lines.collectAsState()
    var explain by rememberSaveable { mutableStateOf(false) }
    var showLines by rememberSaveable { mutableStateOf(false) }
    val installed = OurtLauncher.isInstalled(ctx)

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode != Activity.RESULT_OK || data == null) {
            Toast.makeText(ctx, "화면 공유를 허용하지 않아 읽지 않았어요", Toast.LENGTH_SHORT).show()
            return@rememberLauncherForActivityResult
        }
        ContextCompat.startForegroundService(ctx, SpotCheckService.startIntent(ctx, r.resultCode, data))
        if (!OurtLauncher.open(ctx)) Toast.makeText(ctx, "아우어티 앱이 없어요. 남은 자리 화면을 직접 띄우고 알림의 '지금 읽기'를 누르세요", Toast.LENGTH_LONG).show()
    }
    fun askConsent() {
        val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
        consent.launch(mpm.createScreenCaptureIntent())
    }
    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askConsent()
        else Toast.makeText(ctx, "알림을 허용해야 '지금 읽기' 버튼과 남은 자리 알림을 보여 줄 수 있어요", Toast.LENGTH_LONG).show()
    }

    Column(
        modifier.fillMaxWidth().padding(top = 16.dp).clip(RoundedCornerShape(24.dp)).background(p.surface)
            .border(1.dp, p.line, RoundedCornerShape(24.dp)).padding(20.dp),
    ) {
        Text("남은 자리 (아우어티 화면 읽기)", style = Type.heading, color = p.ink)
        val targets = st.watchTargets
        if (targets.isEmpty()) {
            Text("설정에서 지켜볼 건물(예: H1-B 주차빌딩)과 층을 먼저 저장하세요.", style = Type.body, color = p.ink2, modifier = Modifier.padding(top = 6.dp))
        } else {
            targets.forEach { t ->
                Text(
                    "${t.building} · ${if (t.floors.isEmpty()) "모든 층" else t.floors.joinToString(", ")} · ${t.threshold} 이하면 알림" + (if (t.includeTotal) " (합계 포함)" else ""),
                    style = Type.caption, color = p.ink2, modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        when (phase) {
            SpotCheckBus.Phase.Idle -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("자리 확인", {
                    when {
                        targets.isEmpty() -> vm.open(Screen.Settings)
                        else -> explain = true
                    }
                }, Modifier.weight(1f), kind = ButtonKind.Primary, height = 56.dp)
                BigButton("아우어티 열기", {
                    if (!OurtLauncher.open(ctx)) Toast.makeText(ctx, "아우어티 앱(com.ourt.ourt_app)이 설치되어 있지 않아요", Toast.LENGTH_LONG).show()
                }, Modifier.weight(1f), kind = ButtonKind.Outline, height = 56.dp)
            }
            else -> Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(p.accent, 10.dp)
                    Text(
                        if (phase == SpotCheckBus.Phase.Reading) "읽는 중…" else "화면 공유 중 · 아우어티에서 직접 새로고침한 뒤 알림의 '지금 읽기'(다음부터 '다시 읽기')",
                        style = Type.label, color = p.ink2, modifier = Modifier.weight(1f).padding(start = 8.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("아우어티 열기", {
                        if (!OurtLauncher.open(ctx)) Toast.makeText(ctx, "아우어티 앱이 설치되어 있지 않아요", Toast.LENGTH_LONG).show()
                    }, Modifier.weight(1f), kind = ButtonKind.Outline, height = 52.dp)
                    BigButton("공유 끝내기", { ctx.startService(SpotCheckService.stopIntent(ctx)) }, Modifier.weight(1f), kind = ButtonKind.Ink, height = 52.dp)
                }
            }
        }
        if (!installed) {
            Text("이 기기에 아우어티 앱이 없어요. 자리 확인은 가능하지만 남은 자리 화면은 직접 띄워야 해요.", style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 8.dp))
        }

        st.lastCheck?.let { c ->
            Spacer(Modifier.height(16.dp))
            Hairline()
            Spacer(Modifier.height(12.dp))
            Text("${ParkingLogic.dateLabel(c.at)} ${ParkingLogic.hhmm(c.at)} 읽음", style = Type.caption, color = p.ink3)
            Text(c.headline, style = Type.heading, color = if (c.low.isNotEmpty()) p.danger else p.ink, modifier = Modifier.padding(top = 2.dp))
            c.buildings.forEach { b -> BuildingResult(b, st.watchTargets) }
            if (c.status == SpotCheck.Status.Read && c.watchedMissing.isNotEmpty()) {
                Text("화면에 없던 지켜보는 건물: ${c.watchedMissing.joinToString(", ")} (스크롤해서 보이게 한 뒤 다시 읽기)", style = Type.caption, color = p.ink2, modifier = Modifier.padding(top = 8.dp))
            }
            val lines = memLines?.takeIf { it.first == c.at }?.second
            if (lines != null) {
                TextButton(onClick = { showLines = !showLines }) {
                    Text(if (showLines) "읽은 글자 접기" else "읽은 글자 전체 보기 (${lines.size}줄)", style = Type.label, color = p.ink)
                }
                if (showLines) {
                    Text(lines.joinToString("\n"), style = Type.caption, color = p.ink2)
                }
            }
        }
    }

    if (explain) {
        val needNotify = Build.VERSION.SDK_INT >= 33 && !SpotCheckService.canNotify(ctx)
        ConfirmDialog(
            title = "아우어티 화면을 읽을까요?",
            text = "다음 화면에서 Android가 화면 공유를 물어요. 허용하면 아우어티를 열어 드려요.\n\n" +
                "1) 아우어티에서 직접 새로고침\n2) 알림을 내려 '지금 읽기'\n\n누를 때마다 화면 한 장만 이 기기 안에서 읽고, 밖으로 보내지 않아요. " +
                "'끝내기'를 누르거나 5분 동안 읽지 않으면 공유가 끝나요." + if (needNotify) "\n\n'지금 읽기' 버튼을 알림에 띄우려고 먼저 알림 권한을 물어요." else "",
            confirm = "계속",
            onConfirm = {
                if (Build.VERSION.SDK_INT >= 33 && !SpotCheckService.canNotify(ctx)) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else if (!SpotCheckService.canNotify(ctx)) Toast.makeText(ctx, "시스템 설정에서 이 앱의 알림을 켜 주세요", Toast.LENGTH_LONG).show()
                else askConsent()
            },
            onDismiss = { explain = false },
        )
    }
}

@Composable
private fun BuildingResult(b: BuildingReading, targets: List<WatchTarget>) {
    val p = Pal
    val target = targets.firstOrNull { OurtParser.sameBuilding(b.name, it.building) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.name, style = Type.label, color = if (target != null) p.ink else p.ink2, modifier = Modifier.weight(1f))
            Text(
                "합계 " + valueText(b.totalState, b.total, b.totalNote),
                style = Type.caption, color = p.ink3,
            )
        }
        b.sumMatches?.let { ok ->
            Text(if (ok) "층 합계와 건물 합계가 맞아요" else "층 합계와 건물 합계가 달라요 — 잘못 읽었을 수 있어요", style = Type.caption, color = if (ok) p.ink3 else p.danger)
        }
        b.floors.forEach { f ->
            val watched = target?.watches(f.floor) == true
            val low = watched && f.state == ValueState.Count && f.count!! <= target!!.threshold
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(f.floor, style = Type.body.copy(fontWeight = if (watched) FontWeight.SemiBold else FontWeight.Normal), color = if (watched) p.ink else p.ink2, modifier = Modifier.width(56.dp))
                Text(
                    valueText(f.state, f.count, f.note), style = Type.body.copy(fontWeight = if (low) FontWeight.ExtraBold else FontWeight.Normal),
                    color = when { low -> p.danger; f.state == ValueState.Unreadable -> p.ink3; else -> p.ink },
                    textAlign = TextAlign.End, modifier = Modifier.weight(1f),
                )
                if (low) Text("  알림", style = Type.caption, color = p.danger)
            }
        }
        if (b.floors.isEmpty()) Text("층 줄을 찾지 못했어요", style = Type.caption, color = p.ink3)
    }
}

private fun valueText(s: ValueState, n: Int?, note: String): String = when (s) {
    ValueState.Count -> n.toString()
    ValueState.Preparing -> "준비중"
    ValueState.Unreadable -> "못 읽음" + if (note.isNotBlank()) " ($note)" else ""
}

/** 설정: 지켜볼 건물 목록. */
@Composable
fun WatchTargetsEditor(vm: ParkingViewModel, st: ParkingState) {
    val p = Pal
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    st.watchTargets.forEach { t ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.building, style = Type.heading, color = p.ink)
                Text(
                    "${if (t.floors.isEmpty()) "모든 층" else t.floors.joinToString(", ")} · ${t.threshold} 이하" + if (t.includeTotal) " · 합계 포함" else "",
                    style = Type.caption, color = p.ink2,
                )
            }
            TextButton(onClick = { editing = t.building }) { Text("수정", style = Type.label, color = p.ink) }
            TextButton(onClick = { vm.removeWatchTarget(t.building) }) { Text("삭제", style = Type.label, color = p.danger) }
        }
    }
    if (st.watchTargets.size < WatchTarget.MAX_TARGETS) {
        BigButton("건물 추가", { adding = true }, Modifier.fillMaxWidth().padding(top = 6.dp), kind = ButtonKind.Outline, height = 52.dp)
    }
    val initial = editing?.let { name -> st.watchTargets.firstOrNull { it.building == name } }
    if (adding || initial != null) {
        WatchTargetDialog(
            initial = initial ?: WatchTarget("H1-B 주차빌딩"),
            onSave = { vm.saveWatchTarget(it, replacing = initial?.building); adding = false; editing = null },
            onDismiss = { adding = false; editing = null },
        )
    }
}

private val FLOOR_CHOICES = listOf("옥상", "5F", "4F", "3F", "2F", "1F", "B1", "B2", "B3", "B4")

@Composable
private fun WatchTargetDialog(initial: WatchTarget, onSave: (WatchTarget) -> Unit, onDismiss: () -> Unit) {
    val p = Pal
    var name by rememberSaveable { mutableStateOf(initial.building) }
    var floors by rememberSaveable { mutableStateOf(initial.floors.joinToString(",")) }
    var threshold by rememberSaveable { mutableStateOf(initial.threshold.toString()) }
    var total by rememberSaveable { mutableStateOf(initial.includeTotal) }
    val floorList = floors.split(",").filter { it.isNotBlank() }
    val colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink,
        focusedLabelColor = p.ink, unfocusedLabelColor = p.ink3,
        focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("지켜볼 건물", style = Type.title, color = p.ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it.take(WatchTarget.MAX_NAME) }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("건물 이름 (아우어티에 보이는 그대로)", style = Type.caption) },
                    placeholder = { Text("H1-B 주차빌딩", style = Type.body, color = p.ink3) },
                    textStyle = Type.heading.copy(color = p.ink), singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), shape = RoundedCornerShape(12.dp), colors = colors,
                )
                Text("층 (아무것도 안 고르면 모든 층)", style = Type.caption, color = p.ink2, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FLOOR_CHOICES.chunked(5).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { f ->
                            val on = f in floorList
                            KeyCell(f, on, {
                                floors = (if (on) floorList - f else floorList + f).joinToString(",")
                            }, height = 44.dp, style = Type.label)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                OutlinedTextField(
                    value = threshold, onValueChange = { v -> threshold = v.filter { it.isDigit() }.take(5) }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    label = { Text("이 수 이하로 남으면 알림", style = Type.caption) },
                    textStyle = Type.heading.copy(color = p.ink), singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), shape = RoundedCornerShape(12.dp), colors = colors,
                )
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("건물 합계 숫자도 비교", style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
                    Switch(
                        checked = total, onCheckedChange = { total = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = p.onAccent, checkedTrackColor = p.accent, uncheckedTrackColor = p.surface2, uncheckedBorderColor = p.line),
                    )
                }
                Text("‘준비중’이거나 가려져 못 읽은 층은 알림을 보내지 않아요.", style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(WatchTarget(name, floorList, threshold.toIntOrNull() ?: WatchTarget.DEFAULT_THRESHOLD, total)) },
                enabled = name.isNotBlank(),
            ) { Text("저장", style = Type.heading, color = if (name.isNotBlank()) p.ink else p.ink3) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소", style = Type.heading, color = p.ink2) } },
    )
}
