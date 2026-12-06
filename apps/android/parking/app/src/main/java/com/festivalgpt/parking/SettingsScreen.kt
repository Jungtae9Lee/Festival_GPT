package com.festivalgpt.parking

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val REMINDER_CHOICES = listOf(0, 1, 2, 3, 4, 6)

@Composable
fun SettingsScreen(vm: ParkingViewModel, st: ParkingState) {
    val p = Pal
    val ctx = LocalContext.current
    BackHandler { vm.open(Screen.Home) }
    var pendingHours by rememberSaveable { mutableIntStateOf(0) }
    var explainNotify by rememberSaveable { mutableStateOf(false) }
    var askClear by rememberSaveable { mutableStateOf(false) }

    val notifyPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.setReminderHours(pendingHours)
        else Toast.makeText(ctx, "알림이 꺼져 있어 경과 알림을 보낼 수 없어요", Toast.LENGTH_LONG).show()
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Glyph.Back, "뒤로", { vm.open(Screen.Home) })
            Text("설정", style = Type.title, color = p.ink)
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp).widthIn(max = 560.dp),
        ) {
            SectionLabel("주차 경과 알림")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                REMINDER_CHOICES.forEach { h ->
                    KeyCell(if (h == 0) "끔" else "${h}시간", st.settings.reminderHours == h, {
                        if (h == 0 || Reminder.canNotify(ctx)) vm.setReminderHours(h)
                        else { pendingHours = h; explainNotify = true }
                    }, height = 52.dp, style = Type.label)
                }
            }
            Text(
                "주차하고 정한 시간이 지나면 한 번 알려 줘요. 배터리 절약 때문에 최대 10분쯤 늦게 올 수 있어요. 출차 완료하면 알림은 취소돼요.",
                style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 8.dp),
            )

            SectionLabel("자주 쓰는 주차장")
            Text(
                "회사처럼 매일 가는 주차장의 층을 골라 두면, 입력 화면 맨 위에 그 층만 크게 보여요.",
                style = Type.caption, color = p.ink3, modifier = Modifier.padding(bottom = 10.dp),
            )
            LotEditor(st.settings.lot, vm::setLot)

            SectionLabel("남은 자리 확인 (아우어티)")
            Text(
                "아우어티 캠퍼스 화면에 보이는 건물 이름과 층을 저장하세요. 자리 확인 때 그 층의 남은 자리가 기준 이하로 읽히면 알려 줘요.",
                style = Type.caption, color = p.ink3, modifier = Modifier.padding(bottom = 6.dp),
            )
            WatchTargetsEditor(vm, st)

            SectionLabel("권한과 데이터")
            InfoRow("위치", "‘현재 위치도 저장’을 켤 때만 물어요. 야외 주차 위치를 지도 앱 길 안내에 쓰고, 백그라운드 추적은 하지 않아요.")
            InfoRow("알림", "경과 알림을 켤 때만 물어요(Android 13 이상).")
            InfoRow("카메라", "권한을 받지 않아요. 휴대폰 기본 카메라 앱으로 찍은 사진 한 장만 받아요.")
            InfoRow("글자 읽기", "사진 속 층·구역 표지는 앱에 들어 있는 글자 인식 모델(Google ML Kit)로 이 기기 안에서 읽어요. 사진을 밖으로 보내지 않아요.")
            InfoRow("사진", "앨범 선택기로 고른 사진 한 장만 앱 안으로 복사해요. 갤러리 전체를 읽지 않아요.")
            InfoRow("화면 공유", "‘자리 확인’을 누르고 Android 화면 공유를 허용했을 때만 써요. 알림의 ‘지금 읽기’를 누를 때마다 화면 한 장만 기기 안에서 읽고, 끝내기나 5분 뒤 공유를 멈춰요. 아우어티 서버에 접속하거나 그 앱을 대신 조작하지 않아요.")
            InfoRow("데이터", "모든 기록은 이 기기 안에만 저장돼요. 인터넷을 쓰지 않고 서버도 없어요. 앱을 지우면 함께 지워져요.")

            SectionLabel("위젯")
            Text("홈 화면 빈 곳을 길게 누르고 위젯에서 ‘어디 댔지’를 추가하면, 앱을 열지 않아도 층·구역과 경과 시간이 보여요.", style = Type.body, color = p.ink2)

            SectionLabel("기록")
            BigButton("최근 기록 모두 지우기", { askClear = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Danger, height = 52.dp, enabled = st.history.isNotEmpty())

            SectionLabel("앱 정보")
            Row(verticalAlignment = Alignment.CenterVertically) {
                FloorTile("P", Type.title, radius = 10.dp, pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text("어디 댔지  v0.3", style = Type.heading, color = p.ink)
                    Text("주차 위치 기억 · 버전 0.3 (3)", style = Type.caption, color = p.ink3)
                }
            }
            Text("글꼴: Pretendard (SIL Open Font License 1.1) · 글자 인식: Google ML Kit", style = Type.caption, color = p.ink3, modifier = Modifier.padding(top = 12.dp))
        }
    }

    if (explainNotify) {
        ConfirmDialog(
            title = "알림 권한이 필요해요",
            text = "주차한 지 ${pendingHours}시간이 지나면 알림 한 번을 보내려면 알림 권한이 있어야 해요. 다른 알림은 보내지 않아요.",
            confirm = "계속",
            onConfirm = {
                if (Build.VERSION.SDK_INT >= 33) notifyPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else Toast.makeText(ctx, "시스템 설정에서 이 앱의 알림을 켜 주세요", Toast.LENGTH_LONG).show()
            },
            onDismiss = { explainNotify = false }, dismiss = "나중에",
        )
    }
    if (askClear) {
        ConfirmDialog("최근 기록을 모두 지울까요?", "사진도 함께 지워져요. 지금 주차 중인 기록은 남아요.", "모두 지우기", { vm.clearHistory() }, { askClear = false })
    }
}

@Composable
private fun InfoRow(title: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(title, style = Type.label, color = Pal.ink, modifier = Modifier.widthIn(min = 56.dp))
        Text(text, style = Type.body.copy(fontSize = Type.caption.fontSize * 1.08f), color = Pal.ink2, modifier = Modifier.weight(1f))
    }
}
