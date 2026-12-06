package com.festivalgpt.familymeds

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate


@Composable
fun FamilyScreen(vm: AppViewModel, data: AppData, onOpenMember: (String) -> Unit, onAddMember: () -> Unit) {
    val p = pal()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        ScreenTitle("가족", sub = "누가 무엇을 먹는지")
        FamilyShareSection(vm, data)
        SectionLabel("구성원 ${data.members.size}명")
        if (data.members.isEmpty()) {
            Text(
                "아직 등록한 가족이 없어요. 나부터 추가해 보세요.",
                style = MaterialTheme.typography.bodyLarge, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
            )
        }
        val st = look()
        val rowPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
        StyleCard(inner = false) {
        data.members.forEachIndexed { i, m ->
            val meds = data.meds.filter { it.memberId == m.id && !it.archived }
            if (i > 0) Rule(Modifier.padding(horizontal = rowPad))
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp)
                    .clickable(role = Role.Button) { onOpenMember(m.id) }
                    .padding(horizontal = rowPad, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(m, 48.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(m.name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        if (meds.isEmpty()) "등록한 약·영양제 없음" else meds.joinToString(", ") { it.name },
                        style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(AppIcons.ChevronRight, null, tint = p.ink4)
            }
        }
        if (data.members.isNotEmpty()) Rule(Modifier.padding(horizontal = rowPad))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .clickable(role = Role.Button, onClick = onAddMember)
                .padding(horizontal = rowPad, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(p.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.PersonAdd, null, tint = p.accentText, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(14.dp))
            Text("가족 추가", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = p.accentText)
        }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            if (data.family != null) "가족 공유 중이라 여기서 고친 내용은 가족 모두의 휴대폰에 바로 반영돼요. 부모님이 직접 쓰신다면 설정에서 글자 크기를 키워 보세요."
            else "한 휴대폰에서 가족 모두의 약을 함께 관리해요. 부모님이 직접 쓰신다면 설정에서 글자 크기를 키워 보세요.",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** 한 사람의 약·영양제 목록 */
@Composable
fun MemberPage(
    vm: AppViewModel, data: AppData, memberId: String,
    onBack: () -> Unit, onEditMember: (String) -> Unit, onEditMed: (String, String?) -> Unit,
) {
    val p = pal()
    val m = data.members.firstOrNull { it.id == memberId } ?: return
    val meds = data.meds.filter { it.memberId == m.id && !it.archived }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        SubTopBar(m.name, onBack, divider = scroll.value > 0) {
            TextAction("정보 수정", { onEditMember(m.id) }, color = p.ink2)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
        ) {
            Row(Modifier.padding(horizontal = ScreenPad, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(m, 64.dp)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(m.name, style = MaterialTheme.typography.headlineSmall)
                    Text("약·영양제 ${meds.size}개", style = MaterialTheme.typography.bodyMedium, color = p.ink3)
                }
            }
            Spacer(Modifier.height(12.dp))
            SectionGap()
            SectionLabel("약·영양제")
            val st = look()
            val rowPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
            if (meds.isNotEmpty()) StyleCard(inner = false) {
            meds.forEachIndexed { i, med ->
                if (i > 0) Rule(Modifier.padding(horizontal = rowPad))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 76.dp)
                        .clickable(role = Role.Button) { onEditMed(m.id, med.id) }
                        .padding(horizontal = rowPad, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            listOf(med.name, med.amount).filter { it.isNotBlank() }.joinToString("  "),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val times = med.times.sortedBy { it.minuteOf(data.settings) }
                            .joinToString(", ") { t -> t.slot?.let { "${it.label} ${formatClock(t.minuteOf(data.settings)).substringAfter(' ')}" } ?: formatClock(t.minute) }
                        Text("${daysLabel(med.days)} · $times", style = MaterialTheme.typography.bodyMedium, color = p.ink2)
                        if (med.memo.isNotBlank()) Text(med.memo, style = MaterialTheme.typography.bodySmall, color = p.ink3)
                    }
                    Icon(AppIcons.ChevronRight, null, tint = p.ink4)
                }
            }
            }
            if (meds.isEmpty()) {
                Text(
                    "${m.name}님이 먹는 약이나 영양제를 등록해 보세요.",
                    style = MaterialTheme.typography.bodyLarge, color = p.ink3,
                    modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        PrimaryButton(
            "약·영양제 추가", { onEditMed(m.id, null) },
            Modifier
                .navigationBarsPadding()
                .padding(ScreenPad)
                .fillMaxWidth(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberEditor(
    vm: AppViewModel, data: AppData, memberId: String?,
    onClose: () -> Unit, onSaved: (String, Boolean) -> Unit, onDeleted: () -> Unit,
) {
    val p = pal()
    val existing = data.members.firstOrNull { it.id == memberId }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var color by rememberSaveable { mutableIntStateOf(existing?.color ?: (data.members.size % LightPalette.members.size)) }
    var icon by rememberSaveable { mutableStateOf(AvatarKind.normalize(existing?.icon)) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val preview = Member(existing?.id ?: "", name.trim(), color, icon)
    val scroll = rememberScrollState()

    Column(Modifier.fillMaxSize().imePadding()) {
        SubTopBar(if (existing == null) "가족 추가" else "가족 정보", onClose, divider = scroll.value > 0) {
            if (existing != null) TextAction("삭제", { confirmDelete = true }, color = p.danger)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = ScreenPad)
        ) {
            // 미리보기는 이름 칸 옆에 작게: 위쪽에 큰 원을 두면 스크롤할 때 잘려 보였다(v0.4 피드백)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Avatar(preview.copy(name = name.trim().ifBlank { "?" }), 64.dp)
                Spacer(Modifier.width(16.dp))
                AppTextField(
                    value = name, onValueChange = { name = it.take(12) },
                    label = "이름 또는 호칭",
                    placeholder = "예: 엄마, 아들, 나",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }

            // v0.7: 둥근 카드는 둥근 묶음, 정돈된 칸은 얼굴·색을 각각 테두리 구획에, 또렷한 목록은 구분선으로 나눈다
            EditorSection("얼굴") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AvatarChoice(
                    label = "글자", selected = icon.isEmpty(), onClick = { icon = "" },
                ) {
                    Avatar(Member("", name.trim().ifBlank { "가" }, color, ""), 52.dp)
                }
                AvatarKind.entries.forEach { k ->
                    AvatarChoice(label = k.label, selected = icon == k.id, onClick = { icon = k.id }) {
                        Avatar(Member("", k.label, color, k.id), 52.dp)
                    }
                }
            }

            }
            EditorSection("색") {
            // 8가지: 한 줄에 다 안 들어가면 다음 줄로
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                p.members.forEachIndexed { i, c ->
                    val sel = color == i
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.RadioButton) { color = i }
                            .semantics { contentDescription = MemberColorNames.getOrElse(i) { "색 ${i + 1}" }; selected = sel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(if (sel) 46.dp else 40.dp)
                                .then(if (sel) Modifier.border(3.dp, p.ink, CircleShape) else Modifier)
                                .padding(if (sel) 4.dp else 0.dp)
                                .clip(CircleShape)
                                .background(c),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (sel) Icon(AppIcons.Check, null, tint = p.onMember(i), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
            Text(
                MemberColorNames.getOrElse(color) { "" },
                style = MaterialTheme.typography.labelMedium, color = p.ink3,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
            )
            }
            Spacer(Modifier.height(24.dp))
        }
        PrimaryButton(
            "저장", {
                val id = existing?.id ?: AppViewModel.newId()
                vm.saveMember(Member(id, name.trim(), color, AvatarKind.normalize(icon)))
                onSaved(id, existing == null)
            },
            Modifier
                .navigationBarsPadding()
                .padding(ScreenPad)
                .fillMaxWidth(),
            enabled = name.isNotBlank(),
        )
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            "${existing.name}님을 지울까요?",
            "${existing.name}님의 약·영양제와 지난 기록도 함께 지워져요. 되돌릴 수 없어요.",
            "지우기",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; vm.deleteMember(existing.id); onDeleted() },
        )
    }
}

private val AMOUNT_SUGGEST = listOf("1알", "2알", "1정", "1포", "1캡슐", "5ml")
private val MEMO_SUGGEST = listOf("식후", "식전", "공복", "물 많이")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedEditor(vm: AppViewModel, data: AppData, memberId: String, medId: String?, onClose: () -> Unit) {
    val p = pal()
    val existing = data.meds.firstOrNull { it.id == medId }
    val member = data.members.firstOrNull { it.id == memberId }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var amount by rememberSaveable { mutableStateOf(existing?.amount ?: "1알") }
    var memo by rememberSaveable { mutableStateOf(existing?.memo ?: "") }
    var days by rememberSaveable { mutableIntStateOf(existing?.days ?: ALL_DAYS) }
    // 복용 시각들을 key 문자열로 저장 (회전해도 유지)
    var timeKeys by rememberSaveable { mutableStateOf(existing?.times?.map { it.key } ?: listOf(DoseTime(Slot.MORNING).key)) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    /** (v0.8) 방금 X로 뺀 약 이름 칩 — 아래 '되돌리기' 안내에 쓴다 */
    var removedName by rememberSaveable { mutableStateOf<String?>(null) }
    val times = timeKeys.mapNotNull { DoseTime.parse(it) }
    LaunchedEffect(removedName) {
        if (removedName != null) {
            delay(10_000)
            removedName = null
        }
    }

    fun toggleKey(k: String) {
        timeKeys = if (k in timeKeys) timeKeys - k else timeKeys + k
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        val scroll = rememberScrollState()
        SubTopBar(
            if (existing == null) "${member?.name ?: ""} · 약·영양제 추가" else "${member?.name ?: ""} · ${existing.name}",
            onClose,
            divider = scroll.value > 0,
        ) {
            if (existing != null) TextAction("빼기", { confirmDelete = true }, color = p.danger)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = ScreenPad)
        ) {
            AppTextField(
                value = name, onValueChange = { name = it.take(24) },
                label = "이름",
                placeholder = "예: 비타민 C",
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            if (existing == null) {
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NameChips.visible(data).forEach { s ->
                        RemovableChip(s, name.trim() == s, { name = s }, { vm.hideName(s); removedName = s })
                    }
                }
                Text(
                    "직접 적어 저장한 이름은 여기 계속 나와요. 필요 없는 이름은 X로 빼요(등록된 약은 그대로예요).",
                    style = MaterialTheme.typography.bodySmall, color = p.ink3,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            EditorLabel("1회 양")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AMOUNT_SUGGEST.forEach { s -> Chip(s, amount == s, { amount = if (amount == s) "" else s }) }
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(
                value = amount, onValueChange = { amount = it.take(12) },
                placeholder = "직접 적기 (예: 반 알)",
                modifier = Modifier.fillMaxWidth(),
            )

            EditorLabel("언제 먹나요")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Slot.entries.forEach { s ->
                    val k = DoseTime(s).key
                    Chip("${s.label} ${formatClock(data.settings.slotMinute(s)).substringAfter(' ')}", k in timeKeys, { toggleKey(k) })
                }
                times.filter { it.slot == null }.sortedBy { it.minute }.forEach { t ->
                    Chip("${formatClock(t.minute)}  ✕", true, { toggleKey(t.key) })
                }
                Row(
                    Modifier
                        .heightIn(min = 44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, p.line, RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { picking = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Clock, null, tint = p.ink2, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("시각 직접 정하기", style = MaterialTheme.typography.labelLarge, color = p.ink2)
                }
            }
            Text(
                "아침·점심·저녁·자기 전 시각은 설정에서 우리 집에 맞게 바꿀 수 있어요.",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(top = 8.dp),
            )

            EditorLabel("요일")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayOfWeek.entries.forEach { d ->
                    val on = takesOn(days, d)
                    Box(
                        Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (on) p.accent else p.paper2)
                            .clickable(role = Role.Checkbox) { days = days xor dayBit(d) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(dayName(d), style = MaterialTheme.typography.labelLarge, color = if (on) p.onAccent else p.ink2)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("매일", days == ALL_DAYS, { days = ALL_DAYS })
                Chip("평일", days == 0b001_1111, { days = 0b001_1111 })
                Chip("주말", days == 0b110_0000, { days = 0b110_0000 })
            }

            EditorLabel("메모")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MEMO_SUGGEST.forEach { s -> Chip(s, memo == s, { memo = if (memo == s) "" else s }) }
            }
            Spacer(Modifier.height(8.dp))
            AppTextField(
                value = memo, onValueChange = { memo = it.take(40) },
                placeholder = "직접 적기 (예: 우유와 함께)",
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
        val valid = name.isNotBlank() && times.isNotEmpty() && days != 0
        Column(Modifier.navigationBarsPadding().padding(ScreenPad)) {
            removedName?.let { r ->
                UndoBar("'$r'${josaEulReul(r)} 빠른 선택에서 뺐어요.", onUndo = { vm.restoreName(r); removedName = null }, onClose = { removedName = null })
                Spacer(Modifier.height(10.dp))
            }
            if (!valid && name.isNotBlank()) {
                Text(
                    if (times.isEmpty()) "먹는 때를 하나 이상 골라 주세요." else "요일을 하나 이상 골라 주세요.",
                    style = MaterialTheme.typography.bodySmall, color = p.danger,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            PrimaryButton(
                "저장", {
                    val today = LocalDate.now().toEpochDay()
                    vm.saveMed(
                        Med(
                            id = existing?.id ?: AppViewModel.newId(),
                            memberId = memberId,
                            name = name.trim(),
                            amount = amount.trim(),
                            times = times,
                            days = days,
                            memo = memo.trim(),
                            startDay = existing?.startDay ?: today,
                            endDay = existing?.endDay,
                        )
                    )
                    onClose()
                },
                Modifier.fillMaxWidth(),
                enabled = valid,
            )
        }
    }
    if (picking) {
        TimePickDialog(9 * 60, "먹는 시각", onDismiss = { picking = false }) { m ->
            picking = false
            val k = DoseTime(minute = m).key
            if (k !in timeKeys) timeKeys = timeKeys + k
        }
    }
    if (confirmDelete && existing != null) {
        ConfirmDialog(
            "${existing.name}을(를) 목록에서 뺄까요?",
            "오늘부터 일정에서 빠져요. 지난 기록은 달력에 그대로 남아요.",
            "빼기",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; vm.deleteMed(existing.id); onClose() },
        )
    }
}

@Composable
private fun EditorSection(title: String, content: @Composable () -> Unit) {
    val st = look()
    if (st == AppStyle.BOLD) {
        Spacer(Modifier.height(20.dp))
        Rule()
        EditorLabel(title)
        content()
    } else {
        Spacer(Modifier.height(if (st == AppStyle.OUTLINED) 20.dp else 24.dp))
        StyleCard(outer = false) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = pal().ink2, modifier = Modifier.padding(bottom = 10.dp))
            content()
        }
    }
}

@Composable
private fun EditorLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = pal().ink2,
        modifier = Modifier.padding(top = 28.dp, bottom = 10.dp),
    )
}

/** 얼굴 고르기 한 칸: 그림 + 아래 이름. 고르면 초록 고리. */
@Composable
private fun AvatarChoice(label: String, selected: Boolean, onClick: () -> Unit, content: @Composable () -> Unit) {
    val p = pal()
    // 큰 글씨에서도 '할아버지'가 잘리지 않게 칸을 넓힌다
    val cell = if (LocalBigText.current) 92.dp else 68.dp
    Column(
        Modifier
            .width(cell)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) p.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) { this.selected = selected; contentDescription = label }
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(60.dp)
                .then(if (selected) Modifier.border(2.dp, p.accent, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            content()
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(p.accent),
                    contentAlignment = Alignment.Center,
                ) { Icon(AppIcons.Check, null, tint = p.onAccent, modifier = Modifier.size(14.dp)) }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label, style = MaterialTheme.typography.labelMedium,
            color = if (selected) p.onSelected else p.ink3, maxLines = 1, softWrap = false,
        )
    }
}
