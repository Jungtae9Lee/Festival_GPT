package com.festivalgpt.parking

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

private val LETTERS = ('A'..'Z').map { it.toString() }

@Composable
fun EntryScreen(vm: ParkingViewModel, st: ParkingState) {
    val p = Pal
    val d = vm.draft
    val ctx = LocalContext.current
    BackHandler { vm.cancelEntry() }

    var pendingCamera by rememberSaveable { mutableStateOf<String?>(null) }
    var explainLocation by rememberSaveable { mutableStateOf(false) }
    var editLot by rememberSaveable { mutableStateOf(false) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        pendingCamera?.let { vm.photoCaptured(File(it), ok) }
        pendingCamera = null
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.photoPicked(uri)
    }
    val locPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.any { it }) vm.locate()
        else Toast.makeText(ctx, "위치 권한 없이도 층·구역·사진으로 기록할 수 있어요", Toast.LENGTH_LONG).show()
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        // 상단: 닫기 + 실시간 미리보기
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Glyph.Close, "닫기", vm::cancelEntry)
            Text(if (d.editingParkedAt != null) "주차 위치 수정" else "여기 주차", style = Type.heading, color = p.ink, modifier = Modifier.weight(1f))
            Text(ParkingLogic.hhmm(d.editingParkedAt ?: rememberNow()), style = Type.label, color = p.ink3)
        }
        // 사진에서 층·구역을 채우면 미리보기가 톡 튀어 오른다(프레임 시간 기반).
        var pop by remember { mutableFloatStateOf(1f) }
        val filled = d.scan.phase == ScanPhase.Done
        LaunchedEffect(filled, d.scan.result) {
            if (!filled) return@LaunchedEffect
            runFrames(700) { t -> pop = 1f + 0.22f * Ease.dampedWave(t, cycles = 1.2f, decay = 3f) }
            pop = 1f
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).widthIn(max = 560.dp)
                .graphicsLayer { scaleX = pop; scaleY = pop; transformOrigin = TransformOrigin(0f, 0.5f) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (d.floor.isBlank()) {
                Box(
                    Modifier.clip(RoundedCornerShape(16.dp)).border(2.dp, p.line, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
                ) { Text("층", style = Type.zone, color = p.ink3) }
            } else FloorTile(d.floor, Type.zone, radius = 16.dp, pad = PaddingValues(horizontal = 16.dp, vertical = 8.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                d.zone.ifBlank { "구역" }, style = Type.zone, color = if (d.zone.isBlank()) p.ink3 else p.ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
        }
        Hairline()

        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
        ) {
            // 사진 → 표지 글자 읽기
            SectionLabel("사진으로 자동 입력 (선택)")
            val takePhoto: () -> Unit = {
                val f = PhotoStore.newFile(ctx); pendingCamera = f.absolutePath
                runCatching { camera.launch(PhotoStore.uriFor(ctx, f)) }.onFailure { pendingCamera = null; Toast.makeText(ctx, "카메라 앱을 열 수 없어요", Toast.LENGTH_SHORT).show() }
            }
            val photo = d.photoPath
            if (photo != null) {
                ScanCard(photo, d, vm)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("다시 찍기", takePhoto, Modifier.weight(1f), kind = ButtonKind.Outline, height = 48.dp, leading = Glyph.Camera)
                    BigButton("사진 빼기", vm::removePhoto, Modifier.weight(1f), kind = ButtonKind.Danger, height = 48.dp, leading = Glyph.Trash)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigButton("표지 찍기", takePhoto, Modifier.weight(1.3f), kind = ButtonKind.Ink, height = 56.dp, leading = Glyph.Camera)
                    BigButton("앨범에서", {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, Modifier.weight(1f), kind = ButtonKind.Outline, height = 56.dp, leading = Glyph.Image)
                }
                Text("기둥·벽의 층·구역 표지(예: B2, C-17)를 찍으면 글자를 읽어 아래 층·구역을 채워요. 사진과 글자 읽기는 이 기기 안에서만 처리돼요.", style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 6.dp))
            }

            // 층: 자주 쓰는 주차장이 있으면 그 층만 크게, 나머지는 "다른 층"에
            val lot = st.settings.lot
            var showAll by rememberSaveable { mutableStateOf(false) }
            val outsideLot = d.floor.isNotBlank() && d.floor !in lot.floors
            if (lot.isSet) {
                SectionLabel("층 · ${lot.label}")
                lot.floors.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { f -> KeyCell(f, d.floor == f, { vm.setFloor(f) }, height = 64.dp) }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (showAll) "다른 층 접기" else if (outsideLot) "다른 층: ${d.floor}" else "다른 층 고르기",
                        style = Type.label, color = p.ink,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { showAll = !showAll }.padding(vertical = 12.dp, horizontal = 4.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "층 목록 바꾸기", style = Type.label, color = p.ink2,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { editLot = true }.padding(vertical = 12.dp, horizontal = 4.dp),
                    )
                }
            } else {
                SectionLabel("층")
            }
            if (!lot.isSet || showAll) AllFloors(d, st, vm, showFrequent = !lot.isSet)
            if (!lot.isSet) {
                Text(
                    "회사처럼 매일 가는 주차장이 있으면 그 층만 먼저 보이게 할 수 있어요 ›",
                    style = Type.label, color = p.ink,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { editLot = true }.padding(vertical = 10.dp, horizontal = 4.dp),
                )
            }

            // 구역
            SectionLabel("구역")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LETTERS.forEach { l -> KeyBox(l, d.letter == l, { vm.setLetter(l) }, Modifier.width(48.dp), height = 48.dp) }
            }
            Spacer(Modifier.height(10.dp))
            val rows = listOf(listOf('1', '2', '3'), listOf('4', '5', '6'), listOf('7', '8', '9'))
            rows.forEach { r ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.forEach { c -> KeyCell(c.toString(), false, { vm.digit(c) }) }
                }
                Spacer(Modifier.height(8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyCell("전체 지움", false, vm::clearZone, style = Type.label)
                KeyCell("0", false, { vm.digit('0') })
                KeyBox("", false, vm::backspace, Modifier.weight(1f)) { Text("⌫", style = Type.title, color = p.ink) }
            }

            // 메모
            SectionLabel("메모 (선택)", trailing = "${d.memo.length}/60")
            OutlinedTextField(
                value = d.memo, onValueChange = vm::setMemo, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("엘리베이터 옆, 3번 출구 쪽", style = Type.body, color = p.ink3) },
                textStyle = Type.body.copy(color = p.ink), singleLine = false, maxLines = 3,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink,
                    focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
                ),
            )

            // 위치
            SectionLabel("위치 (야외 주차일 때)")
            val on = d.locState != LocState.Off
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).border(1.dp, p.line, RoundedCornerShape(14.dp))
                    .clickable(role = Role.Switch) {
                        if (on) vm.clearLocation()
                        else if (LocationHelper.hasPermission(ctx)) vm.locate()
                        else explainLocation = true
                    }
                    .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlyphIcon(Glyph.Pin, p.ink)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text("현재 위치도 저장", style = Type.heading, color = p.ink)
                    Text(
                        when (d.locState) {
                            LocState.Off -> "지도 앱으로 차까지 길 안내를 받을 수 있어요"
                            LocState.Locating -> "위치 찾는 중…"
                            LocState.Found -> "저장할 위치를 찾았어요" + (d.accuracyM?.let { " · 오차 약 ${it.toInt()}m" } ?: "")
                            LocState.Failed -> "위치를 찾지 못했어요. 눌러서 끄거나 아래에서 다시 시도"
                        },
                        style = Type.caption, color = if (d.locState == LocState.Failed) p.danger else p.ink2,
                    )
                }
                Switch(
                    checked = on, onCheckedChange = null,
                    colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent, uncheckedTrackColor = p.surface2, uncheckedBorderColor = p.line, uncheckedThumbColor = p.ink3),
                )
            }
            if (d.locState == LocState.Failed) {
                Text(
                    "다시 시도", style = Type.label, color = p.ink,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { vm.locate() }.padding(12.dp),
                )
            }
            Text(
                "지하·실내에서는 GPS가 잘 안 잡혀요. 이때는 층·구역·사진만으로 충분해요. 위치 권한은 이 스위치를 켤 때만 묻고, 좌표는 이 기기 안에만 저장돼요.",
                style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 6.dp),
            )
        }

        // 하단 고정 저장 버튼
        Hairline()
        BigButton(
            if (d.editingParkedAt != null) "수정 저장" else "여기 주차 저장",
            vm::save,
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            kind = ButtonKind.Primary, height = 64.dp, leading = Glyph.Check,
            enabled = d.locState != LocState.Locating,
        )
    }

    if (editLot) {
        LotDialog(st.settings.lot, onSave = { vm.setLot(it); editLot = false }, onDismiss = { editLot = false })
    }
    if (explainLocation) {
        ConfirmDialog(
            title = "위치 권한이 필요해요",
            text = "야외 주차장에서 저장한 위치까지 지도 앱으로 길 안내를 하려면 지금 위치를 한 번 읽어야 해요. 백그라운드에서 위치를 추적하지 않고, 좌표는 이 기기 밖으로 나가지 않아요.",
            confirm = "계속", onConfirm = { locPermission.launch(LocationHelper.PERMISSIONS) },
            onDismiss = { explainLocation = false }, dismiss = "나중에",
        )
    }
}

/** 전체 층 고르기: (자주) + B4~B1 / 1F~4F + 위·아래 + 야외. */
@Composable
private fun AllFloors(d: Draft, st: ParkingState, vm: ParkingViewModel, showFrequent: Boolean) {
    val p = Pal
    Column {
        val frequent = ParkingLogic.frequentFloors(st.history)
        if (showFrequent && frequent.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("자주", style = Type.caption, color = p.ink3, modifier = Modifier.width(36.dp))
                frequent.forEach { f -> KeyBox(f, d.floor == f, { vm.setFloor(f) }, Modifier.width(76.dp), height = 48.dp) }
            }
            Spacer(Modifier.height(8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParkingLogic.FLOORS_BASEMENT.forEach { f -> KeyCell(f, d.floor == f, { vm.setFloor(f) }) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParkingLogic.FLOORS_GROUND.forEach { f -> KeyCell(f, d.floor == f, { vm.setFloor(f) }) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val custom = d.floor.isNotBlank() && d.floor != ParkingLogic.OUTDOOR &&
                d.floor !in ParkingLogic.FLOORS_BASEMENT && d.floor !in ParkingLogic.FLOORS_GROUND
            KeyBox("", false, { vm.stepFloor(up = false) }, Modifier.weight(1f)) { GlyphIcon(Glyph.Down, p.ink) }
            KeyBox(if (custom) d.floor else "그 외", custom, {}, Modifier.weight(1f), style = if (custom) Type.title else Type.label)
            KeyBox("", false, { vm.stepFloor(up = true) }, Modifier.weight(1f)) { GlyphIcon(Glyph.Up, p.ink) }
            KeyCell(ParkingLogic.OUTDOOR, d.floor == ParkingLogic.OUTDOOR, { vm.setFloor(ParkingLogic.OUTDOOR) }, style = Type.heading)
        }
        Text("화살표로 B5 이하, 5F 이상도 고를 수 있어요", style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 6.dp))
    }
}
