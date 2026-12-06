package com.festivalgpt.familymeds

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

fun statusLabel(s: Cloud.Status): String = when (s) {
    Cloud.Status.LOCAL -> "이 휴대폰에서만"
    Cloud.Status.CONNECTING -> "가족과 연결하는 중"
    Cloud.Status.LIVE -> "가족과 실시간 공유 중"
    Cloud.Status.OFFLINE -> "오프라인 · 연결되면 맞춰져요"
    Cloud.Status.ERROR -> "연결 문제"
}

/** 연결 상태 점 + 글 (오늘 화면 위, 가족 화면) */
@Composable
fun SyncStatusLine(vm: AppViewModel, modifier: Modifier = Modifier) {
    val p = pal()
    val status by vm.cloudStatus.collectAsStateWithLifecycle()
    val color = when (status) {
        Cloud.Status.LIVE -> p.accent
        Cloud.Status.ERROR -> p.danger
        else -> p.ink3
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(8.dp)) { drawCircle(color) }
        Spacer(Modifier.width(6.dp))
        Text(statusLabel(status), style = MaterialTheme.typography.labelMedium, color = p.ink2)
    }
}

/** 가족 화면 맨 위: 가족 공유 켜기/참여/초대/끄기 */
@Composable
fun FamilyShareSection(vm: AppViewModel, data: AppData) {
    val p = pal()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val err by vm.cloudError.collectAsStateWithLifecycle()
    var dialog by rememberSaveable { mutableStateOf<String?>(null) } // start | join | who | leave
    var invite by remember { mutableStateOf<Cloud.Invite?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .padding(horizontal = ScreenPad)
            .padding(bottom = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(p.paper2)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        val fam = data.family
        when {
            !vm.cloudAvailable -> {
                Text("여러 휴대폰에서 함께 보기", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "이 앱에는 가족 공유 설정(Firebase)이 들어 있지 않아서, 지금은 이 휴대폰 안에서만 써요.",
                    style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                )
            }
            fam == null -> {
                Text("여러 휴대폰에서 함께 보기", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "가족이 각자 휴대폰에 이 앱을 깔고 초대 코드로 들어오면, 누가 무엇을 먹었는지 실시간으로 함께 봐요. " +
                        "다른 사람 것을 대신 체크하면 누가 체크했는지도 보여요.",
                    style = MaterialTheme.typography.bodyMedium, color = p.ink2,
                )
                Spacer(Modifier.height(12.dp))
                if (LocalBigText.current) {
                    // 글자가 크면 한 줄에 둘이 안 들어가 '시작'이 줄바꿈된다 → 위아래로
                    PrimaryButton("가족 공유 시작", { dialog = "start" }, Modifier.fillMaxWidth(), enabled = !busy && data.members.isNotEmpty())
                    TextAction("코드로 참여", { dialog = "join" }, Modifier.fillMaxWidth(), color = p.accentText)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PrimaryButton("가족 공유 시작", { dialog = "start" }, Modifier.weight(1f), enabled = !busy && data.members.isNotEmpty())
                        Spacer(Modifier.width(8.dp))
                        TextAction("코드로 참여", { dialog = "join" }, color = p.accentText)
                    }
                }
                if (data.members.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("가족 공유를 시작하려면 먼저 가족을 한 명 이상 추가해 주세요.", style = MaterialTheme.typography.bodySmall, color = p.ink3)
                }
            }
            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fam.name.ifBlank { "우리 가족" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    SyncStatusLine(vm)
                }
                if (err != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(err!!, style = MaterialTheme.typography.bodySmall, color = p.danger)
                }
                Spacer(Modifier.height(10.dp))
                val me = data.me
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.Button) { dialog = "who" }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (me != null) {
                        Avatar(me, 32.dp)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        if (me != null) "이 휴대폰은 ${me.name}" else "이 휴대폰은 누구 것인가요?",
                        style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                    )
                    Text("바꾸기", style = MaterialTheme.typography.labelLarge, color = p.accentText)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrimaryButton(
                        "초대 코드 만들기",
                        { vm.createInvite({ message = it }) { invite = it } },
                        Modifier.weight(1f), enabled = !busy,
                    )
                    Spacer(Modifier.width(8.dp))
                    TextAction("공유 끄기", { dialog = "leave" })
                }
            }
        }
    }

    when (dialog) {
        "start" -> StartFamilyDialog(data, busy, onDismiss = { dialog = null }) { name, meId ->
            vm.createFamily(name, meId, { message = it; dialog = null }) { inv -> dialog = null; invite = inv }
        }
        "join" -> JoinFamilyDialog(data, busy, onDismiss = { dialog = null }) { code, setError ->
            vm.joinFamily(code, setError) { dialog = "who" }
        }
        "who" -> WhoAmIDialog(data, onDismiss = { dialog = null }) { vm.setMe(it); dialog = null }
        "leave" -> ConfirmDialog(
            "이 휴대폰에서 가족 공유를 끌까요?",
            "지금까지의 가족 데이터는 이 휴대폰에 남고, 앞으로는 이 휴대폰 안에서만 바뀌어요. 다른 가족의 휴대폰에는 영향이 없어요. 다시 함께 보려면 새 초대 코드가 필요해요.",
            "끄기",
            onDismiss = { dialog = null },
        ) { dialog = null; vm.leaveFamily() }
    }
    invite?.let { InviteDialog(it) { invite = null } }
    message?.let { m ->
        AlertDialog(
            onDismissRequest = { message = null },
            containerColor = p.paper,
            shape = RoundedCornerShape(16.dp),
            text = { Text(m, style = MaterialTheme.typography.bodyLarge, color = p.ink2) },
            confirmButton = { TextButton({ message = null }) { Text("확인", color = p.accentText) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StartFamilyDialog(data: AppData, busy: Boolean, onDismiss: () -> Unit, onStart: (String, String?) -> Unit) {
    val p = pal()
    var name by rememberSaveable { mutableStateOf("우리 가족") }
    var me by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text("가족 공유 시작", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(
                    "이 휴대폰의 가족·약·복용 기록을 가족 공유 저장소(Google Firebase)로 옮겨요. " +
                        "초대 코드로 들어온 가족만 볼 수 있어요.",
                    style = MaterialTheme.typography.bodyMedium, color = p.ink2,
                )
                Spacer(Modifier.height(12.dp))
                AppTextField(
                    value = name, onValueChange = { name = it.take(30) },
                    label = "가족 이름", modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text("이 휴대폰은 누구 것인가요?", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.members.forEach { m -> Chip(m.name, me == m.id, { me = m.id }, color = p.member(m.color)) }
                }
                if (busy) {
                    Spacer(Modifier.height(12.dp))
                    Text("옮기는 중…", style = MaterialTheme.typography.bodyMedium, color = p.accentText)
                }
            }
        },
        confirmButton = {
            TextButton({ onStart(name.trim().ifBlank { "우리 가족" }, me) }, enabled = !busy && me != null) {
                Text("시작", style = MaterialTheme.typography.labelLarge, color = if (me != null) p.accentText else p.ink4)
            }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text("취소", color = p.ink2) } },
    )
}

@Composable
private fun JoinFamilyDialog(data: AppData, busy: Boolean, onDismiss: () -> Unit, onJoin: (String, (String) -> Unit) -> Unit) {
    val p = pal()
    var code by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val valid = InviteCode.normalize(code) != null
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text("초대 코드로 참여", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text("가족에게 받은 6자리 코드를 넣어 주세요.", style = MaterialTheme.typography.bodyMedium, color = p.ink2)
                Spacer(Modifier.height(12.dp))
                AppTextField(
                    value = code,
                    onValueChange = { v -> code = v.uppercase().filter { it.isLetterOrDigit() }.take(InviteCode.LENGTH); error = null },
                    label = "초대 코드",
                    textStyle = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 6.sp, textAlign = TextAlign.Center),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = p.danger)
                }
                if (data.members.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "참여하면 이 휴대폰의 지금 기록 대신 가족 기록이 보여요. 지금 기록은 휴대폰 안에 백업으로 남겨 둬요.",
                        style = MaterialTheme.typography.bodySmall, color = p.ink3,
                    )
                }
                if (busy) {
                    Spacer(Modifier.height(8.dp))
                    Text("확인하는 중…", style = MaterialTheme.typography.bodyMedium, color = p.accentText)
                }
            }
        },
        confirmButton = {
            TextButton({ onJoin(code) { error = it } }, enabled = valid && !busy) {
                Text("참여", style = MaterialTheme.typography.labelLarge, color = if (valid) p.accentText else p.ink4)
            }
        },
        dismissButton = { TextButton(onDismiss, enabled = !busy) { Text("취소", color = p.ink2) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhoAmIDialog(data: AppData, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    val p = pal()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text("이 휴대폰은 누구 것인가요?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column {
                Text(
                    "체크하면 \"누가 체크했는지\"에 이 이름이 남아요. '내 것만 알림'도 이 사람 기준이에요.",
                    style = MaterialTheme.typography.bodyMedium, color = p.ink2,
                )
                Spacer(Modifier.height(12.dp))
                if (data.members.isEmpty()) {
                    Text("가족 목록을 받는 중이에요. 잠시 뒤 다시 골라 주세요.", style = MaterialTheme.typography.bodyMedium, color = p.ink3)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.members.forEach { m ->
                        Chip(m.name, data.family?.meId == m.id, { onPick(m.id) }, color = p.member(m.color))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("목록에 내가 없으면 가족 화면에서 추가한 뒤 골라 주세요.", style = MaterialTheme.typography.bodySmall, color = p.ink3)
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("닫기", color = p.ink2) } },
    )
}

@Composable
private fun InviteDialog(invite: Cloud.Invite, onDismiss: () -> Unit) {
    val p = pal()
    val ctx = LocalContext.current
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(invite) {
        while (true) {
            now.longValue = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val leftMin = ((invite.expiresAt - now.longValue) / 60_000).coerceAtLeast(0)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text("가족 초대 코드", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    InviteCode.pretty(invite.code),
                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = FontFamily.Monospace, letterSpacing = 4.sp),
                    color = p.accent,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (leftMin > 0) "${leftMin}분 동안 쓸 수 있어요 · 최대 ${InviteCode.MAX_USES}대" else "만료됐어요. 새 코드를 만들어 주세요.",
                    style = MaterialTheme.typography.bodyMedium, color = if (leftMin > 0) p.ink2 else p.danger,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "가족 휴대폰에서 '냠냠꿀꺽 → 가족 → 코드로 참여'를 누르고 이 코드를 넣으면 돼요. " +
                        "코드는 믿을 수 있는 가족에게만 보내 주세요.",
                    style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                )
            }
        },
        confirmButton = { TextButton({ shareInvite(ctx, invite) }) { Text("코드 보내기", color = p.accentText) } },
        dismissButton = { TextButton(onDismiss) { Text("닫기", color = p.ink2) } },
    )
}

private fun shareInvite(ctx: Context, invite: Cloud.Invite) {
    val text = "[냠냠꿀꺽] 가족 초대 코드: ${InviteCode.pretty(invite.code)}\n" +
        "앱 → 가족 → '코드로 참여'에 넣어 주세요. (${InviteCode.TTL_MINUTES}분 안에)"
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(i, "초대 코드 보내기")) }
}
