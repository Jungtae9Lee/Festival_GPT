package com.festivalgpt.familymeds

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

@Composable
fun SettingsScreen(vm: AppViewModel, data: AppData) {
    val p = pal()
    val ctx = LocalContext.current
    val s = data.settings
    val perm = rememberPermState()
    val requestNotif = rememberNotificationRequester()
    var editingSlot by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        ScreenTitle("설정")

        SectionLabel("보기")
        DisplaySettings(s.textSize, s.font, s.style,
            onSize = { v -> vm.setSettings { it.copy(textSize = v) } },
            onFont = { v -> vm.setSettings { it.copy(font = v) } },
            onStyle = { v -> vm.setSettings { it.copy(style = v) } },
        )

        SectionGap(Modifier.padding(top = 12.dp))
        SectionLabel("알림")
        SwitchRow(
            "복용 시간 알림",
            "먹을 시각이 되면 가족별로 알려 줘요. 알림에서 바로 '먹었음'을 누를 수 있어요.",
            s.reminders,
        ) { v -> vm.setSettings { it.copy(reminders = v) } }
        if (s.reminders && data.family != null) {
            SwitchRow(
                "내 것만 알림",
                data.me?.let { "가족 공유 중이에요. 켜면 이 휴대폰에서는 ${it.name} 것만 알려요." }
                    ?: "가족 공유 중이에요. 가족 화면에서 '이 휴대폰은 누구'를 먼저 골라 주세요.",
                s.remindMineOnly,
            ) { v -> vm.setSettings { it.copy(remindMineOnly = v) } }
        }
        if (s.reminders) {
            PermissionRow(
                "알림 표시 권한",
                perm.notifications,
                "복용 시각에 알림을 띄우려면 필요해요. 다른 용도로는 쓰지 않아요.",
                "허용",
            ) { if (!perm.notifications) requestNotif() else openNotificationSettings(ctx) }
            PermissionRow(
                "정확한 시각 알림 (알람 및 리마인더)",
                perm.exact,
                "정해 둔 시각에 딱 맞춰 울리게 해요. 허용하지 않으면 휴대폰이 절전 중일 때 몇 분 늦을 수 있어요.",
                "허용",
            ) { openExactAlarmSettings(ctx) }
            Text(
                "휴대폰을 껐다 켜도 알림은 다시 맞춰져요.",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = 4.dp),
            )
        }

        SectionGap(Modifier.padding(top = 12.dp))
        SectionLabel("우리 집 시간대")
        Text(
            "약을 '아침'으로 등록하면 아래 시각에 알려요.",
            style = MaterialTheme.typography.bodyMedium, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad),
        )
        Slot.entries.forEach { slot ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(role = Role.Button) { editingSlot = slot.name }
                    .padding(horizontal = ScreenPad),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(slot.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(formatClock(s.slotMinute(slot)), style = MaterialTheme.typography.titleMedium, color = p.accentText)
            }
        }

        SectionGap(Modifier.padding(top = 12.dp))
        SectionLabel("약 이름 목록")
        NameListSettings(s, onRestore = vm::restoreName, onRestorePresets = vm::restorePresetNames)

        SectionGap(Modifier.padding(top = 12.dp))
        SectionLabel("앱 정보")
        Column(Modifier.padding(horizontal = ScreenPad)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ctx.getString(R.string.app_name), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = p.ink2)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (data.family != null)
                    "가족 공유 중이에요. 가족·약·복용 기록은 Google Firebase(Cloud Firestore)에 저장되고, " +
                        "초대 코드로 들어온 가족 휴대폰만 읽고 쓸 수 있어요. 로그인 정보는 받지 않아요(익명 로그인). 광고에 쓰지 않아요."
                else
                    "모든 기록은 이 휴대폰 안에만 저장돼요. 서버로 보내거나 광고에 쓰지 않아요. " +
                        "앱을 지우면 기록도 함께 지워져요.",
                style = MaterialTheme.typography.bodyMedium, color = p.ink2,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "이 앱은 복용 기록과 알림을 돕는 도구예요. 약에 대한 안내는 처방받은 대로 따라 주세요.",
                style = MaterialTheme.typography.bodyMedium, color = p.ink2,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (vm.cloudAvailable) "여러 휴대폰에서 함께 보려면 '가족' 화면에서 가족 공유를 켜세요."
                else "이 앱에는 가족 공유 설정이 없어 이 휴대폰 안에서만 동작해요. '오늘' 화면의 공유 버튼으로 가족 단톡방에 현황을 보낼 수 있어요.",
                style = MaterialTheme.typography.bodyMedium, color = p.ink3,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "디자인: 오마이디자인(oh-my-design.kr)에 정리된 네이버페이 디자인 시스템을 바탕으로, 스타일 3종은 엑시 위젯의 스타일 고르기 방식을 참고했어요.\n" +
                    "가족 얼굴 그림: 이 앱에서 직접 그린 벡터 그림이에요(외부 그림 없음, 앱과 같은 조건으로 배포).\n" +
                    "글꼴: 모두 SIL Open Font License 1.1 — Pretendard(길형진), Noto Sans KR(Google·Adobe), " +
                    "나눔고딕(NAVER), 고운돋움(류양희), 주아(우아한형제들). 본고딕·고운돋움·주아는 앱 크기를 줄이려고 " +
                    "자주 쓰는 한글 2,350자만 남겼고, 없는 글자는 휴대폰 글꼴로 보여요.\n" +
                    "가족 추가 아이콘: Google Material Symbols (Apache License 2.0)",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
            )
            Spacer(Modifier.height(32.dp))
        }
    }

    editingSlot?.let { name ->
        val slot = Slot.valueOf(name)
        TimePickDialog(s.slotMinute(slot), "${slot.label} 시각", onDismiss = { editingSlot = null }) { m ->
            editingSlot = null
            vm.setSettings { SlotDefaults.set(it, slot, m) }
        }
    }
}

/**
 * 보기 설정 (v0.7): 글자 크기 슬라이더 · 글꼴 드롭다운 · 미리보기 · 스타일 3종.
 * 모두 이 휴대폰에만 저장된다(가족 공유 데이터 아님).
 */
@Composable
private fun DisplaySettings(
    size: TextSize, font: AppFont, style: AppStyle,
    onSize: (TextSize) -> Unit, onFont: (AppFont) -> Unit, onStyle: (AppStyle) -> Unit,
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
        "휴대폰 설정의 글자 크기 위에 한 번 더 적용돼요. 둘을 합쳐 2배까지만 커져요.",
        style = MaterialTheme.typography.bodySmall, color = p.ink3,
        modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
    )

    Text(
        "스타일", style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = ScreenPad, end = ScreenPad, top = 16.dp, bottom = 8.dp),
    )
    Column(
        Modifier
            .padding(horizontal = ScreenPad)
            .selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(if (look() == AppStyle.BOLD) 0.dp else 12.dp),
    ) {
        AppStyle.entries.forEachIndexed { i, st ->
            if (i > 0 && look() == AppStyle.BOLD) Rule()
            StyleOption(st, st == style) { onStyle(st) }
        }
    }
    Text(
        "글꼴·글자 크기·스타일은 이 휴대폰에만 저장돼요. 가족 휴대폰에는 바뀌지 않아요.",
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

@Composable
private fun PermissionRow(title: String, granted: Boolean, why: String, action: String, onClick: () -> Unit) {
    val p = pal()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenPad, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                if (granted) "허용됨" else "꺼져 있음",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) p.accent else p.danger,
            )
            Text(why, style = MaterialTheme.typography.bodySmall, color = p.ink3)
        }
        if (!granted) {
            Spacer(Modifier.width(12.dp))
            SmallButton(action, onClick)
        }
    }
}

/**
 * (v0.8) 약 이름 목록 관리: 약 추가 화면에서 X로 뺀 이름을 다시 보이게 한다. 이 휴대폰에만 저장.
 */
@Composable
private fun NameListSettings(s: Settings, onRestore: (String) -> Unit, onRestorePresets: () -> Unit) {
    val p = pal()
    val hidden = s.hiddenNames.sortedWith(compareBy({ it !in NameChips.PRESETS }, { NameChips.PRESETS.indexOf(it) }, { it }))
    val custom = s.customNames.filter { it !in s.hiddenNames }
    Text(
        "약 추가 화면의 빠른 선택 이름이에요. 직접 적어 저장한 이름은 자동으로 들어가고, X로 뺀 이름은 여기서 되살릴 수 있어요. 등록된 약에는 영향이 없어요.",
        style = MaterialTheme.typography.bodyMedium, color = p.ink3,
        modifier = Modifier.padding(horizontal = ScreenPad),
    )
    if (custom.isNotEmpty()) {
        Text(
            "직접 추가한 이름: " + custom.joinToString(", "),
            style = MaterialTheme.typography.bodyMedium, color = p.ink2,
            modifier = Modifier.padding(horizontal = ScreenPad).padding(top = 8.dp),
        )
    }
    if (hidden.isEmpty()) {
        Text(
            "뺀 이름이 없어요.",
            style = MaterialTheme.typography.bodyMedium, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad, vertical = 12.dp),
        )
    } else {
        hidden.forEach { n ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(start = ScreenPad, end = ScreenPad - 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(n, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (n in NameChips.PRESETS) "기본 이름 · 빠른 선택에서 뺐어요" else "빠른 선택에서 뺐어요",
                        style = MaterialTheme.typography.bodySmall, color = p.ink3,
                    )
                }
                TextAction("되살리기", { onRestore(n) }, color = p.accentText)
            }
        }
    }
    if (hidden.any { it in NameChips.PRESETS }) {
        TextAction(
            "기본 목록 되돌리기", onRestorePresets,
            modifier = Modifier.padding(horizontal = ScreenPad - 12.dp),
            color = p.accentText,
        )
    }
}
