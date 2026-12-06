package com.festivalgpt.familymeds

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.semantics.focused
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Density

/**
 * 설정 (v0.9): 한 화면에 다 늘어놓던 것을 토스·iOS 설정처럼 묶음 목록으로.
 * 자주 바꾸지 않는 것(글자·글꼴, 스타일, 약 이름, 앱 정보)은 하위 화면으로 들어간다.
 */
@Composable
fun SettingsScreen(vm: AppViewModel, data: AppData, onOpen: (String) -> Unit) {
    val p = pal()
    val ctx = LocalContext.current
    val s = data.settings
    val perm = rememberPermState()
    val requestNotif = rememberNotificationRequester()
    var editingSlot by rememberSaveable { mutableStateOf<String?>(null) }
    var pickOwner by rememberSaveable { mutableStateOf(false) }
    val st = look()
    val rowPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)

    TabPage(title = "설정") {
        // (v0.9.4) 이 휴대폰 사용자: 오늘 화면에서 맨 위. 가족 공유 중이면 '이 휴대폰은 누구'와 같은 값
        if (data.members.isNotEmpty()) item(key = "owner") {
            ListHeader("이 휴대폰", Modifier.padding(top = 0.dp))
            StyleCard(inner = false) {
                val owner = data.owner
                ListRow(
                    "이 휴대폰 사용자",
                    sub = if (owner != null) "오늘 화면에서 ${owner.name}${josaIGa(owner.name)} 맨 위에 와요" else "고르면 오늘 화면에서 맨 위에 와요",
                    leading = { if (owner != null) Avatar(owner, 40.dp) else IconBadge(AppIcons.People, 40.dp, bg = p.paper2, tint = p.ink2) },
                    trailing = { RowValue(owner?.name ?: "고르기", color = if (owner != null) null else p.accentText) },
                    onClick = { pickOwner = true }, onClickLabel = "이 휴대폰 사용자 고르기", hPad = rowPad,
                )
            }
            Text(
                if (data.family != null) "가족 화면의 '이 휴대폰은 누구'와 같은 설정이에요. 다른 가족 휴대폰의 순서는 바뀌지 않아요."
                else "이 휴대폰에만 저장하고 가족에게 보내지 않아요.",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.s),
            )
        }
        item(key = "view") {
            if (data.members.isNotEmpty()) ListHeader("보기") else ListHeader("보기", Modifier.padding(top = 0.dp))
            StyleCard(inner = false) {
                // 큰 글자에서는 값을 제목 아래로 내려 제목이 꺾이지 않게
                val big = LocalBigText.current
                val sizeFont = "${s.textSize.label} · ${s.font.label}"
                ListRow(
                    "글자 크기와 글꼴",
                    sub = if (big) sizeFont else null,
                    leading = { IconBadge(AppIcons.TextSize, 40.dp, bg = p.paper2, tint = p.ink2) },
                    trailing = { if (big) Chevron() else RowValue(sizeFont) },
                    onClick = { onOpen("display") }, hPad = rowPad,
                )
                RowDivider(rowPad)
                ListRow(
                    "스타일",
                    sub = if (big) s.style.label else null,
                    leading = { IconBadge(AppIcons.Layout, 40.dp, bg = p.paper2, tint = p.ink2) },
                    trailing = { if (big) Chevron() else RowValue(s.style.label) },
                    onClick = { onOpen("style") }, hPad = rowPad,
                )
            }
        }
        item(key = "alarm") {
            ListHeader("알림")
            StyleCard(inner = false) {
                SwitchRow(
                    "복용 시간 알림",
                    "알림에서 바로 '먹었음'을 누를 수 있어요.",
                    s.reminders,
                    onChange = { v -> vm.setSettings { it.copy(reminders = v) } },
                    hPad = rowPad,
                )
                if (s.reminders && data.family != null) {
                    RowDivider(rowPad)
                    SwitchRow(
                        "내 것만 알림",
                        data.me?.let { "이 휴대폰에서는 ${it.name} 것만 알려요." }
                            ?: "가족 화면에서 '이 휴대폰은 누구'를 먼저 골라 주세요.",
                        s.remindMineOnly,
                        onChange = { v -> vm.setSettings { it.copy(remindMineOnly = v) } },
                        hPad = rowPad,
                    )
                }
                if (s.reminders) {
                    RowDivider(rowPad)
                    PermissionRow(
                        "알림 표시", perm.notifications,
                        if (perm.notifications) "허용했어요" else "허용해야 알림이 떠요",
                        hPad = rowPad,
                    ) { if (!perm.notifications) requestNotif() else openNotificationSettings(ctx) }
                    RowDivider(rowPad)
                    PermissionRow(
                        "정확한 시각에 울리기", perm.exact,
                        if (perm.exact) "허용했어요" else "허용하지 않으면 절전 중에 몇 분 늦을 수 있어요",
                        hPad = rowPad,
                    ) { openExactAlarmSettings(ctx) }
                }
            }
            if (s.reminders) {
                Text(
                    "휴대폰을 껐다 켜도 알림은 다시 맞춰져요.",
                    style = MaterialTheme.typography.bodySmall, color = p.ink3,
                    modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.s),
                )
            }
        }
        item(key = "slots") {
            ListHeader("우리 집 시간대")
            StyleCard(inner = false) {
                Slot.entries.forEachIndexed { i, slot ->
                    if (i > 0) RowDivider(rowPad)
                    ListRow(
                        slot.label,
                        trailing = { RowValue(formatClock(s.slotMinute(slot)), color = p.accentText) },
                        onClick = { editingSlot = slot.name }, onClickLabel = "${slot.label} 시각 바꾸기",
                        hPad = rowPad, minHeight = 56.dp,
                    )
                }
            }
            Text(
                "약을 '아침'으로 등록하면 위 시각에 알려 드려요.",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.s),
            )
        }
        item(key = "etc") {
            ListHeader("기타")
            StyleCard(inner = false) {
                val hidden = s.hiddenNames.size
                ListRow(
                    "약 이름 빠른 선택",
                    leading = { IconBadge(AppIcons.Tag, 40.dp, bg = p.paper2, tint = p.ink2) },
                    trailing = { RowValue(if (hidden > 0) "숨긴 이름 ${hidden}개" else "") },
                    onClick = { onOpen("names") }, hPad = rowPad,
                )
                RowDivider(rowPad)
                ListRow(
                    "음료 종류 빠른 선택",
                    leading = { IconBadge(AppIcons.Tag, 40.dp, bg = p.paper2, tint = p.ink2) },
                    onClick = { onOpen("drinkNames") }, hPad = rowPad,
                )
                RowDivider(rowPad)
                ListRow(
                    "앱 정보",
                    leading = { IconBadge(AppIcons.Info, 40.dp, bg = p.paper2, tint = p.ink2) },
                    trailing = { RowValue("v${BuildConfig.VERSION_NAME}") },
                    onClick = { onOpen("about") }, hPad = rowPad,
                )
            }
        }
        item(key = "end") { Spacer(Modifier.height(Space.xxxl)) }
    }

    if (pickOwner) {
        WhoAmIDialog(data, onDismiss = { pickOwner = false }, allowNone = true) { id ->
            pickOwner = false
            vm.setOwner(id)
            Snack.show(data.members.firstOrNull { it.id == id }?.let { "오늘 화면에서 ${it.name}${josaIGa(it.name)} 맨 위에 와요" } ?: "오늘 화면을 가족 순서대로 보여 줘요")
        }
    }
    editingSlot?.let { name ->
        val slot = Slot.valueOf(name)
        TimePickDialog(
            s.slotMinute(slot), "${slot.label} 시각",
            sub = "'${slot.label}'으로 등록한 약을 이 시각에 알려 드려요.",
            onDismiss = { editingSlot = null },
        ) { m ->
            editingSlot = null
            vm.setSettings { SlotDefaults.set(it, slot, m) }
            Snack.show("${slot.label} 시각을 ${formatClock(m)}로 바꿨어요")
        }
    }
}

/** 설정 하위 화면 틀: 뒤로 + 제목, 스크롤 */
@Composable
internal fun SettingsSub(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        SubTopBar(title, onBack, divider = scroll.value > 0)
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            content()
            Spacer(Modifier.height(Space.xxxl))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun DisplayScreen(vm: AppViewModel, data: AppData, onBack: () -> Unit) {
    SettingsSub("글자 크기와 글꼴", onBack) {
        DisplaySettings(
            data.settings.textSize, data.settings.font,
            onSize = { v -> vm.setSettings { it.copy(textSize = v) } },
            onFont = { v -> vm.setSettings { it.copy(font = v) } },
        )
    }
}

@Composable
fun StyleScreen(vm: AppViewModel, data: AppData, onBack: () -> Unit) {
    val p = pal()
    SettingsSub("스타일", onBack) {
        Text(
            "색은 그대로고, 카드 모양과 글자 굵기가 바뀌어요.",
            style = MaterialTheme.typography.bodyLarge, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.s),
        )
        Column(
            Modifier
                .padding(horizontal = ScreenPad)
                .padding(top = Space.s)
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(if (look() == AppStyle.BOLD) 0.dp else 12.dp),
        ) {
            AppStyle.entries.forEachIndexed { i, st ->
                if (i > 0 && look() == AppStyle.BOLD) Rule()
                StyleOption(st, st == data.settings.style) { vm.setSettings { it.copy(style = st) } }
            }
        }
        Text(
            "이 휴대폰에만 저장돼요. 가족 휴대폰은 바뀌지 않아요.",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.m),
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun NameListScreen(vm: AppViewModel, data: AppData, onBack: () -> Unit) {
    val p = pal()
    val s = data.settings
    val hidden = s.hiddenNames.sortedWith(compareBy({ it !in NameChips.PRESETS }, { NameChips.PRESETS.indexOf(it) }, { it }))
    val custom = s.customNames.filter { it !in s.hiddenNames }
    val st = look()
    val rowPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
    SettingsSub("약 이름 빠른 선택", onBack) {
        Text(
            "약을 추가할 때 눌러서 고르는 이름이에요. 직접 적은 이름은 저절로 들어가요. 이미 등록한 약은 바뀌지 않아요.",
            style = MaterialTheme.typography.bodyLarge, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.s),
        )
        // (round2) 숨기기(X)는 약 추가 화면이 아니라 여기서: 빠른 선택에 지금 나오는 이름
        val shown = NameChips.visible(data)
        ListHeader("빠른 선택에 나오는 이름 ${shown.size}개")
        if (shown.isEmpty()) {
            Text("모두 숨겼어요. 아래에서 되살릴 수 있어요.", style = MaterialTheme.typography.bodyLarge, color = p.ink3, modifier = Modifier.padding(horizontal = ScreenPad))
        } else {
            FlowRow(
                Modifier.padding(horizontal = ScreenPad),
                horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                shown.forEach { n ->
                    RemovableChip(n, false, null, { vm.hideName(n) }, removeLabel = "$n 빠른 선택에서 숨기기")
                }
            }
            Text(
                "X를 누르면 숨겨요. ${if (custom.isNotEmpty()) "직접 적어 저장한 이름: ${custom.joinToString(", ")}" else ""}",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.s),
            )
        }
        ListHeader("빠른 선택에서 숨긴 이름", trailing = {
            if (hidden.any { it in NameChips.PRESETS }) {
                TextAction("기본 목록 되돌리기", { vm.restorePresetNames(); Snack.show("기본 이름을 되살렸어요") }, color = p.accentText)
            }
        })
        if (hidden.isEmpty()) {
            EmptyState(AppIcons.Tag, "숨긴 이름이 없어요", "위 목록에서 이름 옆 X를 누르면 여기로 옮겨져요.")
        } else {
            StyleCard(inner = false) {
                hidden.forEachIndexed { i, n ->
                    if (i > 0) RowDivider(rowPad)
                    ListRow(
                        n,
                        sub = if (n in NameChips.PRESETS) "기본 이름" else "직접 추가한 이름",
                        trailing = { SmallButton("되살리기", { vm.restoreName(n); Snack.show("${n}${josaEulReul(n)} 되살렸어요") }, a11y = "$n 되살리기") },
                        hPad = rowPad, minHeight = 64.dp,
                    )
                }
            }
        }
    }
}

@Composable
fun AboutScreen(vm: AppViewModel, data: AppData, onBack: () -> Unit) {
    val p = pal()
    val ctx = LocalContext.current
    val st = look()
    val rowPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
    SettingsSub("앱 정보", onBack) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = Space.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppMarkIcon(72.dp) // (v0.9.1) 런처와 같은 앱 아이콘
            Spacer(Modifier.height(Space.m))
            Text(ctx.getString(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
            Text("버전 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyLarge, color = p.ink3)
        }
        // (round2) 두 경우를 모두 실제 동작대로 보여 주고 지금 어느 쪽인지 표시한다 (StorageNotice)
        ListHeader("내 기록은 어디에 저장되나요")
        StorageBlock(StorageNotice.local, AppIcons.Lock, current = data.family == null)
        if (vm.cloudAvailable || data.family != null) StorageBlock(StorageNotice.family, AppIcons.Cloud, current = data.family != null)
        Spacer(Modifier.height(Space.s))
        AboutBlock(
            AppIcons.Info,
            "이 앱은 복약 기록과 알림을 돕는 도구예요. 약은 처방받은 대로 드세요.",
        )
        if (!vm.cloudAvailable) {
            AboutBlock(AppIcons.People, "이 앱에는 가족 공유 설정이 없어 이 휴대폰 안에서만 동작해요. 오늘 화면의 보내기 버튼으로 가족 단톡방에 현황을 보낼 수 있어요.")
        }
        ListHeader("만든 재료")
        StyleCard(inner = false) {
            Column(Modifier.padding(horizontal = rowPad, vertical = Space.m)) {
                Text(
                    "디자인: 오마이디자인(oh-my-design.kr)에 정리된 네이버페이·토스 디자인 시스템을 바탕으로, 스타일 3종은 엑시 위젯의 스타일 고르기 방식을 참고했어요.\n\n" +
                        "가족 얼굴 그림·앱 아이콘: 이 앱에서 직접 그린 벡터 그림이에요(외부 그림 없음, 앱과 같은 조건으로 배포).\n\n" +
                        "글꼴: 모두 SIL Open Font License 1.1 — Pretendard(길형진), Noto Sans KR(Google·Adobe), " +
                        "나눔고딕(NAVER), 고운돋움(류양희), 주아(우아한형제들). 본고딕·고운돋움·주아는 앱 크기를 줄이려고 " +
                        "자주 쓰는 한글 2,350자만 남겼고, 없는 글자는 휴대폰 글꼴로 보여요.\n\n" +
                        "아이콘: Google Material Symbols (Apache License 2.0)",
                    style = MaterialTheme.typography.bodyMedium, color = p.ink2,
                )
            }
        }
    }
}

/** 저장 위치 안내 한 덩어리: 제목(+ '지금 이 휴대폰' 표시) + 줄마다 점 */
@Composable
private fun StorageBlock(b: StorageNotice.Block, icon: androidx.compose.ui.graphics.vector.ImageVector, current: Boolean) {
    val p = pal()
    Column(Modifier.fillMaxWidth().padding(horizontal = ScreenPad, vertical = Space.s).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (current) p.accentText else p.ink3, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Space.m))
            Text(b.title, style = MaterialTheme.typography.titleSmall, color = p.ink, modifier = Modifier.weight(1f, fill = false))
            if (current) {
                Spacer(Modifier.width(Space.s))
                Text(
                    "지금 이 휴대폰", style = MaterialTheme.typography.labelMedium, color = p.onSelected,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(p.accentSoft).padding(horizontal = Space.s, vertical = 2.dp),
                )
            }
        }
        b.lines.forEach { line ->
            Row(Modifier.padding(start = 32.dp, top = Space.xs)) {
                Text("·", style = MaterialTheme.typography.bodyLarge, color = p.ink3)
                Spacer(Modifier.width(Space.s))
                Text(line, style = MaterialTheme.typography.bodyLarge, color = p.ink2, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun AboutBlock(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val p = pal()
    Row(Modifier.padding(horizontal = ScreenPad, vertical = Space.s), verticalAlignment = Alignment.Top) {
        Icon(icon, null, tint = p.ink3, modifier = Modifier.padding(top = 2.dp).size(20.dp))
        Spacer(Modifier.width(Space.m))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = p.ink2, modifier = Modifier.weight(1f))
    }
}

/** 권한 한 줄: 상태를 부제로, 허용 안 됐으면 오른쪽 '허용' 작은 버튼, 허용됐으면 초록 '허용됨' */
@Composable
private fun PermissionRow(title: String, granted: Boolean, sub: String, hPad: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val p = pal()
    ListRow(
        title, sub = sub,
        trailing = {
            if (granted) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Check, null, tint = p.accentText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text("허용됨", style = MaterialTheme.typography.labelLarge, color = p.accentText)
                }
            } else SmallButton("허용", onClick, a11y = "$title 허용")
        },
        onClick = if (granted) onClick else null,
        onClickLabel = "알림 설정 열기",
        hPad = hPad,
    )
}

/**
 * 글자 크기 슬라이더 · 글꼴 드롭다운 · 미리보기 (v0.9부터 '글자 크기와 글꼴' 하위 화면).
 * 모두 이 휴대폰에만 저장된다(가족 공유 데이터 아님).
 */
@Composable
private fun DisplaySettings(
    size: TextSize, font: AppFont,
    onSize: (TextSize) -> Unit, onFont: (AppFont) -> Unit,
) {
    val p = pal()
    // 끄는 동안에는 미리보기만 바뀌고, 손을 떼면 앱 전체에 적용한다(끄는 중에 화면이 커지며 슬라이더가 손가락 밑에서 밀리지 않게)
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shown = dragValue?.let { TextSize.atSlider(it) } ?: size
    val interaction = remember { MutableInteractionSource() }
    val dragged by interaction.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val sliderFocused by interaction.collectIsFocusedAsState()
    // TalkBack·키보드로 조절하면 끌기 없이 값만 바뀐다 → 바로 적용
    LaunchedEffect(dragValue, dragged, pressed) {
        val v = dragValue ?: return@LaunchedEffect
        if (!dragged && !pressed) {
            onSize(TextSize.atSlider(v))
            dragValue = null
        }
    }

    Row(
        Modifier.padding(start = ScreenPad, end = ScreenPad, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("글자 크기", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(shown.label, style = MaterialTheme.typography.titleMedium, color = p.accentText)
    }
    Row(
        Modifier
            .padding(horizontal = ScreenPad)
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 양 끝 '가'는 휴대폰 글자 크기와 상관없이 작게/크게 고정(넘치지 않게)
        val density = LocalDensity.current
        Text("가", fontSize = with(density) { 14.dp.toSp() }, color = p.ink3, modifier = Modifier.clearAndSetSemantics {})
        Slider(
            value = dragValue ?: size.sliderValue,
            onValueChange = { dragValue = it },
            onValueChangeFinished = {
                dragValue?.let { onSize(TextSize.atSlider(it)) }
                dragValue = null
            },
            valueRange = 0f..(TextSize.entries.size - 1).toFloat(),
            steps = TextSize.entries.size - 2,
            interactionSource = interaction,
            colors = SliderDefaults.colors(
                thumbColor = p.accent, activeTrackColor = p.accent, inactiveTrackColor = p.paper3,
                activeTickColor = p.onAccent.copy(alpha = 0.7f), inactiveTickColor = p.ink4,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .heightIn(min = 48.dp)
                // TalkBack: "글자 크기, 보통, 슬라이더" 한 덩어리로 읽고, 위아래 쓸기·볼륨키로 한 단계씩 바로 적용
                .clearAndSetSemantics {
                    contentDescription = "글자 크기"
                    stateDescription = shown.label
                    focused = sliderFocused
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        shown.sliderValue, 0f..(TextSize.entries.size - 1).toFloat(), steps = TextSize.entries.size - 2,
                    )
                    setProgress("글자 크기 바꾸기") { v ->
                        val t = TextSize.atSlider(v)
                        if (t != size) onSize(t)
                        true
                    }
                },
        )
        Text("가", fontSize = with(density) { 24.dp.toSp() }, fontWeight = FontWeight.Bold, color = p.ink3, modifier = Modifier.clearAndSetSemantics {})
    }
    Row(Modifier.padding(horizontal = ScreenPad).fillMaxWidth()) {
        Text("작게", style = MaterialTheme.typography.labelMedium, color = p.ink3, modifier = Modifier.weight(1f).clearAndSetSemantics {})
        Text("최대", style = MaterialTheme.typography.labelMedium, color = p.ink3, modifier = Modifier.clearAndSetSemantics {})
    }

    Text(
        "글꼴", style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = ScreenPad, end = ScreenPad, top = 20.dp, bottom = 8.dp),
    )
    FontDropdown(font, onFont)

    // 미리보기: 지금 고른 글꼴·크기(끄는 중인 값 포함)가 바로 반영된 앱 글자 그대로
    val appDensity = LocalDensity.current
    val sysScale = LocalConfiguration.current.fontScale
    val previewDensity = if (shown == size) appDensity else Density(appDensity.density, TextSize.effectiveFontScale(sysScale, shown))
    CompositionLocalProvider(LocalDensity provides previewDensity) {
        Column(
            Modifier
                .padding(horizontal = ScreenPad)
                .padding(top = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(Look.cardRadius(look())))
                .background(p.paper2)
                .padding(16.dp)
        ) {
            Text("미리보기", style = MaterialTheme.typography.labelMedium, color = p.ink3)
            Spacer(Modifier.height(6.dp))
            Text("엄마 · 아침 챙길 시간", style = MaterialTheme.typography.titleMedium)
            Text("종합비타민 1알 · 식후", style = MaterialTheme.typography.bodyLarge, color = p.ink2)
            Spacer(Modifier.height(4.dp))
            Text("${shown.label} · ${font.label}", style = MaterialTheme.typography.bodySmall, color = p.accentText)
        }
    }

    Text(
        "휴대폰 설정의 글자 크기 위에 한 번 더 적용돼요. 둘을 합쳐 2배까지만 커져요. 이 휴대폰에만 저장돼요.",
        style = MaterialTheme.typography.bodySmall, color = p.ink3,
        modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
    )
}

/** 글꼴 드롭다운: 누르면 6가지가 펼쳐지고, 각 항목은 그 글꼴로 이름을 보여 준다 */
@Composable
private fun FontDropdown(font: AppFont, onFont: (AppFont) -> Unit) {
    val p = pal()
    val s = look()
    var open by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(Look.inputRadius(s))
    Box(Modifier.padding(horizontal = ScreenPad)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(if (s == AppStyle.OUTLINED) p.surface else p.paper2)
                .border(if (open || s == AppStyle.OUTLINED) 1.dp else 0.dp, if (open) p.accent else if (s == AppStyle.OUTLINED) p.outline else Color.Transparent, shape)
                .clickable(role = Role.DropdownList, onClickLabel = "글꼴 목록 열기") { open = true }
                .semantics(mergeDescendants = true) {
                    contentDescription = "글꼴, ${font.label}"
                    stateDescription = if (open) "펼쳐짐" else "접힘"
                }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(font.label, style = typographyFor(font, s).titleMedium)
                Text(font.note, style = typographyFor(font, s).bodySmall, color = p.ink3)
            }
            Icon(AppIcons.ChevronDown, null, tint = p.ink2, modifier = Modifier.size(22.dp).rotate(if (open) 180f else 0f))
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = p.surface,
            shape = RoundedCornerShape(Look.inputRadius(s).coerceAtLeast(8.dp)),
            modifier = Modifier.fillMaxWidth(0.9f),
        ) {
            AppWindowContent {
                AppFont.entries.forEach { f ->
                    val sel = f == font
                    DropdownMenuItem(
                        text = {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                // 주아는 주아체로, 나눔고딕은 나눔고딕으로…
                                Text(f.label, style = typographyFor(f, s).titleMedium, color = if (sel) p.accentText else p.ink)
                                Text(f.note, style = typographyFor(f, s).bodySmall, color = p.ink3)
                            }
                        },
                        trailingIcon = if (sel) ({ Icon(AppIcons.Check, null, tint = p.accent, modifier = Modifier.size(20.dp)) }) else null,
                        onClick = { onFont(f); open = false },
                        modifier = Modifier
                            .heightIn(min = 56.dp)
                            .background(if (sel) p.accentSoft else Color.Transparent)
                            .semantics { selected = sel },
                    )
                }
            }
        }
    }
}

/** 스타일 한 칸: 이름·설명·색 견본·작은 미리보기. 카드 전체가 누르는 곳 */
@Composable
private fun StyleOption(st: AppStyle, sel: Boolean, onClick: () -> Unit) {
    val p = pal()
    val cur = look()
    val shape = RoundedCornerShape(Look.cardRadius(cur))
    val dark = isSystemInDarkTheme()
    val sp = paletteFor(st, dark)
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                when (cur) {
                    AppStyle.ROUNDED -> Modifier.clip(shape).background(if (sel) p.accentSoft else p.surface)
                    AppStyle.OUTLINED -> Modifier.clip(shape).background(p.surface).border(if (sel) 2.dp else 1.dp, if (sel) p.accent else p.rule, shape)
                    AppStyle.BOLD -> Modifier.background(if (sel) p.accentSoft else Color.Transparent)
                }
            )
            .selectable(sel, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = if (cur == AppStyle.BOLD) 8.dp else 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("${st.ordinal + 1}. ${st.label}", style = MaterialTheme.typography.titleMedium)
            if (sel) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Check, null, tint = p.accentText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("선택됨", style = MaterialTheme.typography.labelMedium, color = p.accentText)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(st.note, style = MaterialTheme.typography.bodyMedium, color = p.ink2)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.clearAndSetSemantics {}) {
                listOf(sp.paper, sp.surface, sp.accent).forEach { c ->
                    Box(Modifier.size(20.dp).clip(CircleShape).background(c).border(1.dp, p.rule, CircleShape))
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        // 그 스타일 자체의 색·모양으로 그린 작은 오늘 화면 (장식)
        CompositionLocalProvider(LocalPalette provides sp, LocalAppStyle provides st) {
            StyleThumb(Modifier.clearAndSetSemantics {})
        }
    }
}

@Composable
private fun StyleThumb(modifier: Modifier = Modifier) {
    val p = pal()
    val st = look()
    val density = LocalDensity.current
    // 썸네일 글자는 앱 글자 크기와 상관없이 고정(칸을 넘지 않게)
    val fs = { v: Int -> with(density) { v.dp.toSp() } }
    Column(
        modifier
            .width(112.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(p.paper)
            .border(1.dp, p.rule, RoundedCornerShape(8.dp))
            .padding(8.dp)
    ) {
        val inner = RoundedCornerShape(Look.cardRadius(st) / 2)
        Column(
            Modifier
                .fillMaxWidth()
                .then(
                    when (st) {
                        AppStyle.ROUNDED -> Modifier.clip(inner).background(p.surface).padding(6.dp)
                        AppStyle.OUTLINED -> Modifier.clip(inner).background(p.surface).border(1.dp, p.rule, inner).padding(6.dp)
                        AppStyle.BOLD -> Modifier.padding(vertical = 2.dp)
                    }
                )
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("오늘 ", fontSize = fs(10), color = p.ink3, maxLines = 1)
                Text(
                    "2/5", fontSize = fs(if (st == AppStyle.BOLD) 18 else 14),
                    fontWeight = FontWeight.Bold, color = p.ink, maxLines = 1,
                )
            }
            Spacer(Modifier.height(4.dp))
            StyleProgress(2, 5, 0.4f)
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .clip(Look.buttonShape(st))
                    .background(p.primary)
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text("먹었음", fontSize = fs(10), fontWeight = FontWeight.Bold, color = p.onPrimary, maxLines = 1)
            }
        }
    }
}

