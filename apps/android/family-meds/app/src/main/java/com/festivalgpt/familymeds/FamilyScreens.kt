package com.festivalgpt.familymeds

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * 가족 (v0.9): 접히는 큰 제목. 가족 공유 중이면 공유 카드가 맨 위, 아니면 가족 목록 아래.
 * 가족 줄은 얼굴 · 이름 · 먹는 것 요약 · 화살표, 마지막 줄은 '가족 추가'.
 */
@Composable
fun FamilyScreen(
    vm: AppViewModel, data: AppData,
    onOpenMember: (String) -> Unit, onAddMember: () -> Unit,
    onStartShare: () -> Unit, onJoin: () -> Unit, onPickWho: () -> Unit, onInvite: (Cloud.Invite) -> Unit,
) {
    val p = pal()
    val cloudStatus by vm.cloudStatus.collectAsStateWithLifecycle()
    var leaving by rememberSaveable { mutableStateOf(false) }
    val shareCard: @Composable () -> Unit = {
        FamilyShareCard(vm, data, onStart = onStartShare, onJoin = onJoin, onPickWho = onPickWho, onInvite = onInvite)
    }
    TabPage(title = "가족", sub = "누가 무엇을 먹는지 정해요") {
        if (data.family != null) item(key = "share") { shareCard() }
        if (data.family?.loaded == false) {
            // (round2) 가족 기록을 처음 받기 전: 빈 목록·'가족 추가' 대신 불러오는 중
            item(key = "loading") { FamilyLoading(vm, data) }
        } else item(key = "members") {
            ListHeader(if (data.members.isEmpty()) "구성원" else "구성원 ${data.members.size}명")
            val st = look()
            val rowPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
            StyleCard(inner = false) {
                data.members.forEachIndexed { i, m ->
                    val meds = data.meds.filter { it.memberId == m.id && !it.archived }
                    if (i > 0) RowDivider(rowPad)
                    ListRow(
                        m.name,
                        sub = if (meds.isEmpty()) "아직 등록한 약이 없어요" else meds.joinToString(", ") { it.name },
                        leading = { Avatar(m, 48.dp) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (meds.isNotEmpty()) Text("${meds.size}개", style = MaterialTheme.typography.bodyMedium, color = p.ink3)
                                Spacer(Modifier.width(Space.xs))
                                Chevron()
                            }
                        },
                        onClick = { onOpenMember(m.id) }, onClickLabel = "${m.name} 약 보기",
                        hPad = rowPad, minHeight = 72.dp,
                    )
                }
                if (data.members.isNotEmpty()) RowDivider(rowPad)
                ListRow(
                    "가족 추가",
                    titleColor = p.accentText,
                    leading = { IconBadge(AppIcons.PersonAdd, 48.dp) },
                    onClick = onAddMember, hPad = rowPad, minHeight = 72.dp,
                )
            }
        }
        if (data.family == null && vm.cloudAvailable) {
            item(key = "share") {
                ListHeader("여러 휴대폰에서")
                shareCard()
            }
        }
        item(key = "foot") {
            Column(Modifier.padding(horizontal = ScreenPad, vertical = Space.xl)) {
                Text(
                    when {
                        data.family != null -> SyncView.familyFooter(cloudStatus)
                        vm.cloudAvailable -> "부모님이 직접 쓰신다면 설정에서 글자 크기를 키워 보세요."
                        else -> "이 휴대폰 안에서만 써요. 오늘 화면의 보내기 버튼으로 가족 단톡방에 현황을 보낼 수 있어요."
                    },
                    style = MaterialTheme.typography.bodySmall, color = p.ink3,
                )
                if (data.family != null) {
                    Spacer(Modifier.height(Space.s))
                    TextAction("이 휴대폰에서 가족 공유 끄기", { leaving = true }, Modifier.offset(x = (-12).dp), color = p.danger, icon = AppIcons.Logout)
                }
            }
        }
        item(key = "end") { Spacer(Modifier.height(72.dp)) }
    }
    if (leaving) {
        AppDialog(
            "이 휴대폰에서 가족 공유를 끌까요?",
            "지금까지 받은 가족 기록은 이 휴대폰에 남고, 앞으로는 이 휴대폰 안에서만 바뀌어요. " +
                "서버의 가족 기록은 다른 가족 휴대폰에 그대로 남아요. 다시 함께 보려면 새 초대 코드가 필요해요." +
                if (vm.backups.collectAsStateWithLifecycle().value.isNotEmpty()) " 참여 전 기록은 공유를 끈 뒤 가족 화면에서 되살릴 수 있어요." else "",
            "공유 끄기", onDismiss = { leaving = false }, onConfirm = { leaving = false; vm.leaveFamily() }, danger = true,
        )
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
        SubTopBar(if (scroll.value > 120) m.name else "", onBack, divider = scroll.value > 0) {
            TextAction("정보 수정", { onEditMember(m.id) }, color = p.ink2, icon = AppIcons.Pencil)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
        ) {
            Row(Modifier.padding(horizontal = ScreenPad, vertical = Space.s), verticalAlignment = Alignment.CenterVertically) {
                Avatar(m, 64.dp)
                Spacer(Modifier.width(Space.l))
                Column {
                    Text(m.name, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                    // (round2) 약이 없을 때는 아래 빈 화면 제목 하나로만 말한다(중복 문구 없앰)
                    if (meds.isNotEmpty()) Text("약·영양제 ${meds.size}개", style = MaterialTheme.typography.bodyLarge, color = p.ink3)
                }
            }
            if (meds.isEmpty()) {
                EmptyState(
                    AppIcons.Pill, "${m.name}${josaIGa(m.name)} 먹는 약을 등록해요",
                    "약이나 영양제를 등록하면 먹을 시각에 알려 드리고, 오늘 화면에 나와요.",
                )
            } else {
                ListHeader("약·영양제")
                val st = look()
                val rowPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
                StyleCard(inner = false) {
                    meds.forEachIndexed { i, med ->
                        if (i > 0) RowDivider(rowPad)
                        val times = med.times.sortedBy { it.minuteOf(data.settings) }
                            .joinToString(", ") { t -> timeLabel(t, data.settings) }
                        ListRow(
                            listOf(med.name, med.amount).filter { it.isNotBlank() }.joinToString(" · "),
                            sub = listOfNotNull("${daysLabel(med.days)} · $times", med.memo.ifBlank { null }).joinToString("\n"),
                            leading = { IconBadge(AppIcons.Pill, 40.dp, bg = p.paper2, tint = p.ink2) },
                            trailing = { Chevron() },
                            onClick = { onEditMed(m.id, med.id) }, onClickLabel = "${med.name} 고치기",
                            hPad = rowPad, minHeight = 72.dp, subMaxLines = 3,
                        )
                    }
                }
            }
            Spacer(Modifier.height(Space.xxl))
        }
        BottomCta {
            AppButton("약·영양제 추가", { onEditMed(m.id, null) }, Modifier.weight(1f), icon = AppIcons.Plus)
        }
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
    val focus = LocalFocusManager.current
    val save = {
        if (name.isNotBlank()) {
            val id = existing?.id ?: AppViewModel.newId()
            vm.saveMember(Member(id, name.trim(), color, AvatarKind.normalize(icon)))
            Snack.show(if (existing == null) "${name.trim()}${josaEulReul(name.trim())} 가족에 추가했어요" else "저장했어요")
            onSaved(id, existing == null)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        SubTopBar(if (existing == null) "가족 추가" else "가족 정보", onClose, divider = scroll.value > 0)
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = ScreenPad)
        ) {
            // 미리보기는 이름 칸 옆에 작게: 위쪽에 큰 원을 두면 스크롤할 때 잘려 보였다(v0.4 피드백)
            Spacer(Modifier.height(Space.s))
            Row(verticalAlignment = Alignment.Top) {
                Avatar(preview.copy(name = name.trim().ifBlank { "?" }), 64.dp, Modifier.padding(top = 28.dp))
                Spacer(Modifier.width(Space.l))
                AppTextField(
                    value = name, onValueChange = { name = it },
                    label = "이름 또는 호칭",
                    placeholder = "예: 엄마, 아들, 나",
                    maxLength = 12,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onImeAction = { focus.clearFocus() },
                    autoFocus = existing == null,
                    modifier = Modifier.weight(1f),
                )
            }

            // v0.7: 둥근 카드는 둥근 묶음, 정돈된 칸은 얼굴·색을 각각 테두리 구획에, 또렷한 목록은 구분선으로 나눈다
            EditorSection("얼굴") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AvatarChoice(label = "글자", selected = icon.isEmpty(), onClick = { icon = "" }) {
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
            if (existing != null) {
                Spacer(Modifier.height(Space.xxl))
                TextAction("가족에서 지우기", { confirmDelete = true }, Modifier.offset(x = (-12).dp), color = p.danger, icon = AppIcons.Trash)
            }
            Spacer(Modifier.height(Space.xxl))
        }
        BottomCta(hint = if (name.isBlank()) "이름을 적으면 ${if (existing == null) "추가할" else "저장할"} 수 있어요" else null) {
            AppButton(if (existing == null) "추가하기" else "저장", save, Modifier.weight(1f), enabled = name.isNotBlank())
        }
    }
    if (confirmDelete && existing != null) {
        AppDialog(
            "${existing.name}${josaEulReul(existing.name)} 가족에서 지울까요?",
            "${existing.name}의 약·영양제와 지난 기록도 함께 지워져요. 지우면 되돌릴 수 없어요.",
            "지우기",
            onDismiss = { confirmDelete = false },
            onConfirm = { confirmDelete = false; vm.deleteMember(existing.id); Snack.show("${existing.name}${josaEulReul(existing.name)} 지웠어요"); onDeleted() },
            danger = true,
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
    // (round2) 새 약은 먹는 때를 미리 골라 두지 않는다 — 직접 골라야 등록할 수 있다
    var timeKeys by rememberSaveable { mutableStateOf(existing?.times?.map { it.key } ?: emptyList()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val times = timeKeys.mapNotNull { DoseTime.parse(it) }
    val focus = LocalFocusManager.current

    fun toggleKey(k: String) {
        timeKeys = if (k in timeKeys) timeKeys - k else timeKeys + k
    }

    val valid = name.isNotBlank() && times.isNotEmpty() && days != 0
    val save = {
        if (valid) {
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
            Snack.show(if (existing == null) "${name.trim()}${josaEulReul(name.trim())} 등록했어요" else "저장했어요")
            onClose()
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        val scroll = rememberScrollState()
        SubTopBar(
            if (existing == null) "${member?.name ?: ""} · 약·영양제 추가" else "${member?.name ?: ""} · ${existing.name}",
            onClose,
            divider = scroll.value > 0,
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = ScreenPad)
        ) {
            AppTextField(
                value = name, onValueChange = { name = it },
                label = "이름",
                placeholder = "예: 비타민 C",
                maxLength = 24,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onImeAction = { focus.clearFocus() },
                autoFocus = existing == null,
                modifier = Modifier.fillMaxWidth().padding(top = Space.s),
            )
            if (existing == null) {
                // (round2) 추천 이름은 입력 아래 한 줄(옆으로 넘김)만. 숨기기(X)는 설정 → 약 이름 목록에서.
                val q = name.trim()
                val names = NameChips.visible(data).let { all -> if (q.isEmpty()) all else all.filter { it != q && it.contains(q, ignoreCase = true) } }
                if (names.isNotEmpty()) {
                    Spacer(Modifier.height(Space.s))
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Space.s),
                    ) {
                        names.forEach { s -> Chip(s, name.trim() == s, { name = s; focus.clearFocus() }, single = true) }
                    }
                    Text(
                        "자주 쓰는 이름은 설정 → 약 이름 목록에서 정리해요.",
                        style = MaterialTheme.typography.bodySmall, color = p.ink3,
                        modifier = Modifier.padding(top = Space.xs),
                    )
                }
            }

            EditorLabel("언제 먹나요")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Slot.entries.forEach { s ->
                    val k = DoseTime(s).key
                    Chip(timeLabel(DoseTime(s), data.settings), k in timeKeys, { toggleKey(k) })
                }
                times.filter { it.slot == null }.sortedBy { it.minute }.forEach { t ->
                    RemovableChip(formatClock(t.minute), true, null, { toggleKey(t.key) }, removeLabel = "${formatClock(t.minute)} 빼기")
                }
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(Look.chipShape(look()))
                        .border(1.dp, p.line, Look.chipShape(look()))
                        .clickable(role = Role.Button) { picking = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Plus, null, tint = p.ink2, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("시각 직접 정하기", style = MaterialTheme.typography.labelLarge, color = p.ink2)
                }
            }
            Text(
                if (times.isEmpty()) "먹는 때를 하나 이상 골라 주세요. 여러 개 고를 수 있어요." else "아침·점심·저녁·자기 전 시각은 설정에서 바꿀 수 있어요.",
                style = MaterialTheme.typography.bodySmall, color = if (times.isEmpty()) p.ink2 else p.ink3,
                modifier = Modifier.padding(top = Space.s),
            )

            EditorLabel("먹는 요일", error = days == 0)
            // (round2) 한 칸 48dp 이상: 좁은 화면(7칸이 안 들어가면)은 4+3 두 줄. 칸마다 '월요일, 먹는 날' 체크로 읽힌다.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val perRow = if (maxWidth >= 48.dp * 7 + 6.dp * 6) 7 else 4
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayOfWeek.entries.chunked(perRow).forEach { rowDays ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowDays.forEach { d ->
                                val on = takesOn(days, d)
                                val shape = RoundedCornerShape(Look.inputRadius(look()))
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(shape)
                                        .background(if (on) p.accentSoft else p.paper2)
                                        .border(if (on) 1.5.dp else 0.dp, if (on) p.accent else p.paper2, shape)
                                        .toggleable(value = on, role = Role.Checkbox) { days = days xor dayBit(d) }
                                        .semantics { contentDescription = "${dayName(d)}요일" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        dayName(d),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.Normal),
                                        color = if (on) p.onSelected else p.ink3,
                                    )
                                }
                            }
                            // 두 줄일 때 둘째 줄 빈칸
                            repeat(perRow - rowDays.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.s))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Chip("매일", days == ALL_DAYS, { days = ALL_DAYS }, single = true)
                Chip("평일", days == 0b001_1111, { days = 0b001_1111 }, single = true)
                Chip("주말", days == 0b110_0000, { days = 0b110_0000 }, single = true)
            }
            if (days == 0) {
                Text("요일을 하나 이상 골라 주세요.", style = MaterialTheme.typography.bodySmall, color = p.danger, modifier = Modifier.padding(top = Space.s))
            }

            EditorLabel("한 번에 먹는 양")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                AMOUNT_SUGGEST.forEach { s -> Chip(s, amount == s, { amount = if (amount == s) "" else s }) }
            }
            Spacer(Modifier.height(Space.s))
            AppTextField(
                value = amount, onValueChange = { amount = it }, maxLength = 12,
                placeholder = "직접 적기 (예: 반 알)",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onImeAction = { focus.clearFocus() },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "한 번에 먹는 양 직접 적기" },
            )

            EditorLabel("메모")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                MEMO_SUGGEST.forEach { s -> Chip(s, memo == s, { memo = if (memo == s) "" else s }) }
            }
            Spacer(Modifier.height(Space.s))
            AppTextField(
                value = memo, onValueChange = { memo = it }, maxLength = 40,
                placeholder = "직접 적기 (예: 우유와 함께)",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onImeAction = { focus.clearFocus() },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "메모 직접 적기" },
            )
            if (existing != null) {
                Spacer(Modifier.height(Space.xxl))
                TextAction(
                    "목록에서 빼기", { vm.deleteMed(existing.id); onClose() },
                    Modifier.offset(x = (-12).dp), color = p.danger, icon = AppIcons.Trash,
                )
                Text(
                    "오늘부터 일정에서 빠져요. 지난 기록은 달력에 그대로 남아요.",
                    style = MaterialTheme.typography.bodySmall, color = p.ink3,
                )
            }
            Spacer(Modifier.height(Space.xxl))
        }
        BottomCta(
            hint = when {
                name.isBlank() -> "이름을 적으면 저장할 수 있어요"
                times.isEmpty() -> "먹는 때를 하나 이상 골라 주세요"
                days == 0 -> "요일을 하나 이상 골라 주세요"
                // (round2) 버튼 바로 위에 지금 고른 일정 요약
                else -> medSummary(times, days, amount, data.settings)
            },
        ) {
            AppButton(if (existing == null) "등록하기" else "저장", save, Modifier.weight(1f), enabled = valid)
        }
    }
    if (picking) {
        TimePickDialog(9 * 60, "먹는 시각", sub = "아침·점심 같은 때가 아닌 정해진 시각에 먹을 때 골라요.", confirm = "추가", onDismiss = { picking = false }) { m ->
            val k = DoseTime(minute = m).key
            if (k !in timeKeys) timeKeys = timeKeys + k
        }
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
            Text(title, style = MaterialTheme.typography.titleSmall, color = pal().ink2, modifier = Modifier.padding(bottom = Space.m).semantics { heading() })
            content()
        }
    }
}

@Composable
private fun EditorLabel(text: String, error: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = if (error) pal().danger else pal().ink2,
        modifier = Modifier.padding(top = Space.xxl, bottom = Space.m).semantics { heading() },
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
