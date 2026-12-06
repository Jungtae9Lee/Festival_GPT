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
        DisplaySettings(s.textSize, s.font,
            onSize = { v -> vm.setSettings { it.copy(textSize = v) } },
            onFont = { v -> vm.setSettings { it.copy(font = v) } },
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
                "디자인: 오마이디자인(oh-my-design.kr)에 정리된 네이버페이 디자인 시스템의 색·글자·간격을 참고했어요.\n" +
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
            vm.setSettings { it.copy(slotMinutes = it.slotMinutes + (slot to m)) }
        }
    }
}

/** 글자 크기 5단계 + 글꼴 고르기. 둘 다 이 휴대폰에만 저장된다(가족 공유 데이터 아님). */
@Composable
private fun DisplaySettings(size: TextSize, font: AppFont, onSize: (TextSize) -> Unit, onFont: (AppFont) -> Unit) {
    val p = pal()
    val density = LocalDensity.current
    // 미리보기: 지금 고른 글꼴·크기가 바로 반영된 앱 글자 그대로
    Column(
        Modifier
            .padding(horizontal = ScreenPad, vertical = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.paper2)
            .padding(16.dp)
    ) {
        Text("미리보기", style = MaterialTheme.typography.labelMedium, color = p.ink3)
        Spacer(Modifier.height(6.dp))
        Text("엄마 · 아침 챙길 시간", style = MaterialTheme.typography.titleMedium)
        Text("종합비타민 1알 · 식후", style = MaterialTheme.typography.bodyLarge, color = p.ink2)
        Spacer(Modifier.height(4.dp))
        Text("${size.label} · ${font.label}", style = MaterialTheme.typography.bodySmall, color = p.accentText)
    }

    Text(
        "글자 크기", style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = ScreenPad, end = ScreenPad, top = 16.dp, bottom = 8.dp),
    )
    Row(
        Modifier
            .padding(horizontal = ScreenPad)
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TextSize.entries.forEach { t ->
            val sel = t == size
            Box(
                Modifier
                    .weight(1f)
                    .height(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (sel) p.accentSoft else p.paper2)
                    .border(if (sel) 2.dp else 0.dp, if (sel) p.accent else Color.Transparent, RoundedCornerShape(12.dp))
                    .selectable(sel, role = Role.RadioButton) { onSize(t) }
                    .semantics { contentDescription = "글자 크기 ${t.label}" },
                contentAlignment = Alignment.Center,
            ) {
                // 단추 속 '가'는 휴대폰 글자 크기와 상관없이 단계만큼만 커진다(넘치지 않게)
                Text(
                    "가",
                    fontSize = with(density) { (15 * t.scale).dp.toSp() },
                    fontWeight = FontWeight.Bold,
                    color = if (sel) p.accentText else p.ink2,
                    maxLines = 1,
                )
            }
        }
    }
    Text(
        "${size.label} — 휴대폰 설정의 글자 크기 위에 한 번 더 적용돼요. 둘을 합쳐 2배까지만 커져요.",
        style = MaterialTheme.typography.bodySmall, color = p.ink3,
        modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
    )

    Text(
        "글꼴", style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = ScreenPad, end = ScreenPad, top = 12.dp, bottom = 4.dp),
    )
    Column(Modifier.selectableGroup()) {
        AppFont.entries.forEach { f ->
            val sel = f == font
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .selectable(sel, role = Role.RadioButton) { onFont(f) }
                    .padding(horizontal = ScreenPad, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    // 글꼴 이름을 그 글꼴로 보여 준다
                    Text(f.label, style = typographyFor(f).titleMedium)
                    Text(f.note, style = typographyFor(f).bodyMedium, color = p.ink3)
                }
                Spacer(Modifier.width(12.dp))
                RadioDot(sel)
            }
        }
    }
    Text(
        "글꼴과 글자 크기는 이 휴대폰에만 저장돼요. 가족 휴대폰에는 바뀌지 않아요.",
        style = MaterialTheme.typography.bodySmall, color = p.ink3,
        modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
    )
}

@Composable
private fun RadioDot(selected: Boolean) {
    val p = pal()
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .border(2.dp, if (selected) p.accent else p.line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(p.accent))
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
