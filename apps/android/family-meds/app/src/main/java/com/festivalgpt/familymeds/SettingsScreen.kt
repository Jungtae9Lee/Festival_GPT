package com.festivalgpt.familymeds

import androidx.compose.foundation.clickable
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
        SwitchRow(
            "큰 글씨 모드",
            "글자와 버튼을 크게 보여 줘요. 부모님 휴대폰에 좋아요.",
            s.bigText,
        ) { v -> vm.setSettings { it.copy(bigText = v) } }

        Rule(Modifier.padding(horizontal = ScreenPad, vertical = 8.dp))
        SectionLabel("알림")
        SwitchRow(
            "복용 시간 알림",
            "먹을 시각이 되면 가족별로 알려 줘요. 알림에서 바로 '먹었음'을 누를 수 있어요.",
            s.reminders,
        ) { v -> vm.setSettings { it.copy(reminders = v) } }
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

        Rule(Modifier.padding(horizontal = ScreenPad, vertical = 8.dp))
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
                Text(formatClock(s.slotMinute(slot)), style = MaterialTheme.typography.titleMedium, color = p.accent)
            }
        }

        Rule(Modifier.padding(horizontal = ScreenPad, vertical = 8.dp))
        SectionLabel("앱 정보")
        Column(Modifier.padding(horizontal = ScreenPad)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ctx.getString(R.string.app_name), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = p.ink2)
            }
            Spacer(Modifier.height(8.dp))
            Text(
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
                "여러 휴대폰에서 함께 보는 기능은 다음 버전에서 준비하고 있어요. 지금은 '오늘' 화면의 공유 버튼으로 가족 단톡방에 현황을 보낼 수 있어요.",
                style = MaterialTheme.typography.bodyMedium, color = p.ink3,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "글꼴: Pretendard (SIL Open Font License 1.1)",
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
            SecondaryButton(action, onClick)
        }
    }
}
