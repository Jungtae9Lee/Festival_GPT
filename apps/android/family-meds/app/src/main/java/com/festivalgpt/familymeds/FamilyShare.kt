package com.festivalgpt.familymeds

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

/** (round2) 가족 공유 상태의 사실들 → [SyncView.Facts] */
@Composable
fun rememberSyncFacts(vm: AppViewModel, data: AppData): SyncView.Facts {
    val status by vm.cloudStatus.collectAsStateWithLifecycle()
    val pending by vm.cloudPending.collectAsStateWithLifecycle()
    val failed by vm.cloudFailed.collectAsStateWithLifecycle()
    val err by vm.cloudError.collectAsStateWithLifecycle()
    val problem by vm.cloudProblem.collectAsStateWithLifecycle()
    val fid = data.family?.familyId
    return SyncView.Facts(
        status = status,
        loaded = data.family?.loaded ?: true,
        pending = pending,
        failed = failed.filter { it.fid == fid },
        lastServerAt = data.family?.syncedAt ?: 0L,
        error = err,
        problem = problem,
    )
}

/** (round3) '새 초대 코드로 참여' — 참여 화면으로 가는 길은 App이 정한다 */
val LocalRejoin = androidx.compose.runtime.staticCompositionLocalOf<() -> Unit> { {} }

/** (round3) 상태 줄·불러오기 화면 공통 버튼: 비교하고 다시 보내기 / 다시 연결 / 새 초대 코드로 참여 */
@Composable
fun SyncActionButtons(vm: AppViewModel, action: SyncView.Action, modifier: Modifier = Modifier) {
    val p = pal()
    val rejoin = LocalRejoin.current
    val retrying by vm.retrying.collectAsStateWithLifecycle()
    when (action) {
        SyncView.Action.NONE -> Unit
        SyncView.Action.RETRY -> androidx.compose.foundation.layout.FlowRow(
            modifier, horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            SmallButton(if (retrying) "비교하는 중…" else "비교하고 다시 보내기", { vm.retryFailed() }, a11y = "가족 기록과 비교한 뒤 받지 않은 변경 다시 보내기")
            TextAction("가족 기록대로 두기", { vm.dismissFailed() }, color = p.ink2)
        }
        SyncView.Action.RECONNECT -> Row(modifier) { SmallButton("다시 연결", { vm.reconnect() }, a11y = "가족 서버에 다시 연결") }
        SyncView.Action.REJOIN -> Row(modifier) { SmallButton("새 초대 코드로 참여", rejoin, a11y = "새 초대 코드로 가족에 다시 참여") }
    }
}

/** (round3) '비교하고 다시 보내기' 결과: 무엇을 보냈고 무엇을 가족 기록대로 뒀는지 */
@Composable
fun RetryReportDialog(vm: AppViewModel) {
    val report by vm.retryReport.collectAsStateWithLifecycle()
    val r = report ?: return
    AppDialog(
        title = r.title,
        body = r.lines.joinToString("\n\n"),
        confirm = "확인",
        onDismiss = { vm.clearRetryReport() },
        onConfirm = { vm.clearRetryReport() },
        danger = false,
        dismissLabel = null,
    )
}

/**
 * 연결 상태 (오늘 화면 위, 가족 화면). v0.9 round2: 받는 중 / 보내는 중 / 이 휴대폰에만 저장됨 / 보내지 못함을 구분하고
 * 마지막으로 가족과 맞춘 시각, 못 보낸 변경이 있으면 그 자리에 '다시 보내기'.
 */
@Composable
fun SyncStatusLine(vm: AppViewModel, data: AppData, modifier: Modifier = Modifier) {
    val p = pal()
    val facts = rememberSyncFacts(vm, data)
    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(30_000); value = System.currentTimeMillis() }
    }
    val line = SyncView.describe(facts, now) ?: return
    val boxed = line.tone == SyncView.Tone.WARN || line.tone == SyncView.Tone.DANGER || line.detail != null
    val fill = when (line.tone) {
        SyncView.Tone.DANGER -> p.warningFill
        SyncView.Tone.WARN -> p.paper2
        else -> Color.Transparent
    }
    Column(
        modifier
            .fillMaxWidth()
            .then(
                if (boxed && fill != Color.Transparent) Modifier.clip(RoundedCornerShape(12.dp)).background(fill)
                    .padding(horizontal = Space.m, vertical = Space.s)
                else Modifier
            )
    ) {
        Row(
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.Top,
        ) {
            Box(Modifier.height(20.dp), contentAlignment = Alignment.Center) {
                when {
                    facts.status == Cloud.Status.OFFLINE -> Icon(AppIcons.Wifi, null, tint = p.ink2, modifier = Modifier.size(16.dp))
                    line.tone == SyncView.Tone.QUIET && !facts.loaded -> SpinnerDot(p.ink3)
                    else -> Box(
                        Modifier.size(8.dp).clip(CircleShape).background(
                            when (line.tone) {
                                SyncView.Tone.OK -> p.accent
                                SyncView.Tone.DANGER -> p.danger
                                else -> p.ink3
                            }
                        )
                    )
                }
            }
            Spacer(Modifier.width(Space.s))
            Column(Modifier.weight(1f)) {
                Text(
                    line.text, style = MaterialTheme.typography.labelLarge,
                    color = if (line.tone == SyncView.Tone.DANGER) p.danger else p.ink2,
                )
                line.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.ink3) }
            }
        }
        SyncActionButtons(vm, line.action, Modifier.padding(top = Space.s))
    }
}

/** 처음 받는 중 표시용 작은 점(숨쉬기). 모션 줄이기면 멈춘 점 */
@Composable
private fun SpinnerDot(color: Color) {
    val a = if (ReduceMotion.on) 1f else rememberPulse()
    Box(Modifier.size(8.dp).graphicsLayer { alpha = 0.35f + 0.65f * a }.clip(CircleShape).background(color))
}

/**
 * (round2→round3) 가족 공유에 참여한 뒤 서버에서 가족 기록을 처음 받기 전: 빈 상태 대신 이것.
 * 오늘·기록·가족 탭이 함께 쓴다. 기다리는 중 / 연결 필요 / 연결 오류(다시 연결) / 권한 없음(새 초대 코드로 참여).
 */
@Composable
fun FamilyLoading(vm: AppViewModel, data: AppData) {
    val p = pal()
    val facts = rememberSyncFacts(vm, data)
    val w = SyncView.waitOf(facts)
    val t = SyncView.waitText(w)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = ScreenPad, vertical = Space.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        when (w) {
            SyncView.Wait.LOADING -> Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { SpinnerDot(p.accent) }
            SyncView.Wait.OFFLINE -> IconBadge(AppIcons.Wifi, 56.dp)
            SyncView.Wait.ERROR -> IconBadge(AppIcons.Wifi, 56.dp, tint = p.danger)
            SyncView.Wait.DENIED -> IconBadge(AppIcons.Key, 56.dp, tint = p.danger)
        }
        Spacer(Modifier.height(Space.m))
        Text(
            t.title,
            style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
            color = if (t.action == SyncView.Action.NONE) p.ink else p.danger,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        Spacer(Modifier.height(Space.xs))
        Text(t.body, style = MaterialTheme.typography.bodyMedium, color = p.ink3, textAlign = TextAlign.Center)
        if (t.action != SyncView.Action.NONE) {
            Spacer(Modifier.height(Space.l))
            SyncActionButtons(vm, t.action)
        }
    }
}

/**
 * 가족 화면의 가족 공유 카드 (v0.9).
 *  - 공유 전: 아이콘 + 한 줄 설명 + '시작하기'(약한 초록) · '코드로 참여'(회색) — 가족 목록 아래
 *  - 공유 중: 가족 이름 + 연결 상태, '이 휴대폰은 엄마 · 바꾸기', '초대 코드 만들기' — 가족 목록 위
 */
@Composable
fun FamilyShareCard(
    vm: AppViewModel,
    data: AppData,
    onStart: () -> Unit,
    onJoin: () -> Unit,
    onPickWho: () -> Unit,
    onInvite: (Cloud.Invite) -> Unit,
) {
    val p = pal()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val err by vm.cloudError.collectAsStateWithLifecycle()
    val st = look()
    val pad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
    val fam = data.family
    StyleCard(inner = false) {
        if (fam == null) {
            Column(Modifier.padding(horizontal = pad, vertical = Space.l)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(AppIcons.People)
                    Spacer(Modifier.width(Space.m))
                    Column(Modifier.weight(1f)) {
                        Text("가족 휴대폰과 함께 보기", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        Text("초대 코드로 묶으면 누가 먹었는지 실시간으로 보여요.", style = MaterialTheme.typography.bodyMedium, color = p.ink3)
                    }
                }
                Spacer(Modifier.height(Space.l))
                val big = LocalBigText.current
                if (big) {
                    AppButton("가족 공유 시작하기", onStart, Modifier.fillMaxWidth(), kind = BtnKind.WEAK, size = BtnSize.M, enabled = data.members.isNotEmpty())
                    Spacer(Modifier.height(Space.s))
                    AppButton("초대 코드로 참여", onJoin, Modifier.fillMaxWidth(), kind = BtnKind.SECONDARY, size = BtnSize.M)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        AppButton("코드로 참여", onJoin, Modifier.weight(1f), kind = BtnKind.SECONDARY, size = BtnSize.M)
                        AppButton("공유 시작하기", onStart, Modifier.weight(1f), kind = BtnKind.WEAK, size = BtnSize.M, enabled = data.members.isNotEmpty())
                    }
                }
                if (data.members.isEmpty()) {
                    Text(
                        "가족을 한 명 이상 추가하면 시작할 수 있어요.",
                        style = MaterialTheme.typography.bodySmall, color = p.ink3, modifier = Modifier.padding(top = Space.s),
                    )
                }
            }
            BackupRestoreRow(vm, data, pad)
        } else {
            Column(Modifier.padding(horizontal = pad).padding(top = Space.l)) {
                Text(fam.name.ifBlank { "우리 가족" }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(Space.xs))
                // 처음 받기 전에는 아래 불러오기 화면이 같은 내용을 크게 보인다
                if (fam.loaded) SyncStatusLine(vm, data)
            }
            val ctl = SyncView.shareControls(rememberSyncFacts(vm, data))
            val me = data.me
            if (ctl.showOwner) {
                ListRow(
                    if (me != null) "이 휴대폰은 ${me.name}" else "이 휴대폰은 누구 것인가요?",
                    sub = if (me != null) "기록하면 '${me.name}${josaIGa(me.name)} 기록'으로 남아요" else "고르면 누가 기록했는지 가족에게 보여요",
                    leading = { if (me != null) Avatar(me, 40.dp) else IconBadge(AppIcons.People) },
                    trailing = { RowValue("바꾸기", color = p.accentText) },
                    onClick = onPickWho, onClickLabel = "이 휴대폰 주인 바꾸기", hPad = pad,
                )
            }
            if (ctl.showInvite) {
                Column(Modifier.padding(horizontal = pad).padding(top = if (ctl.showOwner) 0.dp else Space.m, bottom = Space.l)) {
                    AppButton(
                        "초대 코드 만들기",
                        { vm.createInvite({ Snack.show(it) }) { onInvite(it) } },
                        Modifier.fillMaxWidth(),
                        kind = BtnKind.WEAK, size = BtnSize.M, loading = busy, icon = AppIcons.Key, enabled = ctl.inviteEnabled,
                    )
                    ctl.inviteHint?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = p.ink3, modifier = Modifier.padding(top = Space.xs))
                    }
                }
            } else Spacer(Modifier.height(Space.l))
        }
    }
}

/**
 * (round2) 보관한 기록 되살리기: 초대 코드로 참여하기 전 이 휴대폰 기록. 공유를 끈 상태에서만 보인다.
 * 줄 → 보관본 목록 시트(언제·가족 N명·약 N개·기록 N건) → 확인 → 되살림(지금 기록도 먼저 보관).
 */
@Composable
private fun BackupRestoreRow(vm: AppViewModel, data: AppData, pad: androidx.compose.ui.unit.Dp) {
    val backups by vm.backups.collectAsStateWithLifecycle()
    LaunchedEffect(data.family) { vm.refreshBackups() }
    var open by rememberSaveable { mutableStateOf(false) }
    var pick by remember { mutableStateOf<LocalBackups.Entry?>(null) }
    if (backups.isEmpty() || !LocalBackups.canRestore(data)) return
    RowDivider(pad)
    ListRow(
        "보관한 기록 ${backups.size}개",
        sub = "가족에 참여하기 전 이 휴대폰 기록을 되살릴 수 있어요",
        leading = { IconBadge(AppIcons.Restore) },
        trailing = { Chevron() },
        onClick = { open = true }, onClickLabel = "보관한 기록 보기", hPad = pad,
    )
    if (open) {
        AppBottomSheet(
            onDismiss = { open = false }, title = "보관한 기록",
            sub = "고른 기록으로 이 휴대폰을 되돌려요. 지금 기록도 따로 보관해 둬서 다시 바꿀 수 있어요.",
        ) { sheet ->
            backups.forEach { e ->
                ListRow(
                    "${LocalBackups.whenLabel(e.at)} · ${e.kind.label}",
                    sub = e.counts.label(),
                    leading = { IconBadge(AppIcons.Restore, 40.dp) },
                    trailing = { RowValue("되살리기", color = pal().accentText) },
                    onClick = { sheet.close { pick = e } }, onClickLabel = "이 기록 되살리기", hPad = Space.xxl,
                )
            }
            Spacer(Modifier.height(Space.m))
        }
    }
    pick?.let { e ->
        AppDialog(
            "이 기록으로 되돌릴까요?",
            "${LocalBackups.whenLabel(e.at)}에 보관한 기록(${e.counts.label()})으로 바뀌어요. " +
                if (LocalBackups.worthKeeping(data)) "지금 기록(${DataCounts.of(data).label()})은 '되살리기 전 기록'으로 보관돼요." else "",
            "되살리기", onDismiss = { pick = null }, onConfirm = { pick = null; vm.restoreBackup(e) },
        )
    }
}

/** 가족 공유 안내 한 줄(시작 화면) */
@Composable
private fun Point(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, body: String) {
    val p = pal()
    Row(Modifier.padding(vertical = Space.s).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.Top) {
        IconBadge(icon, 36.dp)
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = p.ink3)
        }
    }
}

/**
 * 가족 공유 시작 (v0.9: 대화상자 → 전체 화면). 무엇이 어떻게 되는지 세 줄, 가족 이름, '이 휴대폰은 누구'를 고르고
 * 아래 고정 버튼으로 시작한다. 진행 중에는 버튼이 로딩(폭 유지), 실패하면 안에 빨간 글로 알려 준다.
 */
@Composable
fun StartFamilyScreen(vm: AppViewModel, data: AppData, onBack: () -> Unit, onDone: (Cloud.Invite) -> Unit) {
    val p = pal()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("우리 가족") }
    var me by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().imePadding()) {
        SubTopBar("가족 공유 시작", { if (!busy) onBack() }, divider = scroll.value > 0)
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            Column(Modifier.padding(horizontal = ScreenPad)) {
                Spacer(Modifier.height(Space.s))
                Text("가족 휴대폰과\n함께 챙겨요", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(Space.l))
                // (round2) 저장 위치·열람 범위·코드 전달 범위를 실제 동작대로 (StorageNotice와 같은 내용)
                Point(AppIcons.Cloud, "기록이 가족 공유 서버로 올라가요", "Google Firebase에 저장돼요. 참여한 가족은 올린 기록을 함께 보고 고칠 수 있어요.")
                Point(AppIcons.Key, "코드를 가진 사람은 누구나 들어올 수 있어요", "시작하면 초대 코드가 나와요. 한 시간 동안 쓸 수 있으니 가족에게만 보내 주세요.")
                Point(AppIcons.Lock, "공유를 꺼도 서버 기록은 가족에게 남아요", "공유 끄기는 이 휴대폰의 연결만 끊어요. 로그인 정보는 받지 않아요.")
                Spacer(Modifier.height(Space.xl))
                AppTextField(
                    value = name, onValueChange = { name = it }, label = "가족 이름", maxLength = 30,
                    placeholder = "예: 우리 가족", helper = "가족 휴대폰에 이 이름으로 보여요.",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                )
            }
            ListHeader("이 휴대폰은 누구 것인가요?")
            data.members.forEach { m ->
                SheetChoiceRow(m.name, me == m.id, { me = m.id; error = null }, leading = { Avatar(m, 40.dp) })
            }
            error?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyMedium, color = p.danger,
                    modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.m).semantics { error(it) },
                )
            }
            Spacer(Modifier.height(Space.xxl))
        }
        // (round2) 버튼 바로 위: 무엇이 올라가고 누가 보는지
        BottomCta(hint = if (me == null) "이 휴대폰 주인을 고르면 시작할 수 있어요" else StorageNotice.startDisclosure(data)) {
            AppButton(
                "가족 공유 시작하기",
                { error = null; vm.createFamily(name.trim().ifBlank { "우리 가족" }, me, { error = it }) { inv -> onDone(inv) } },
                Modifier.weight(1f), enabled = me != null, loading = busy,
            )
        }
    }
}

/**
 * 초대 코드로 참여. v0.9 round2: 6자리를 채워도 바로 참여하지 않고 '참여하기'를 눌러야 한다.
 * 이 휴대폰에 기록이 있으면 무엇이 바뀌는지 버튼 위에 알리고 한 번 더 묻는다(기록은 보관 → 공유를 끄면 되살리기).
 * 확인하는 동안에는 칸을 잠그고 '초대 코드를 확인하는 중이에요'를 읽어 준다.
 */
@Composable
fun JoinFamilyScreen(vm: AppViewModel, data: AppData, onBack: () -> Unit, onJoined: () -> Unit) {
    val p = pal()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var code by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var hint by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    val valid = InviteCode.normalize(code) != null
    val warning = LocalBackups.joinWarning(data)
    val doJoin = {
        if (valid && !busy) {
            error = null
            vm.joinFamily(code, { error = it }) { onJoined() }
        }
    }
    val join = { if (valid && !busy) { if (warning != null) confirm = true else doJoin() } }
    Column(Modifier.fillMaxSize().imePadding()) {
        SubTopBar("초대 코드로 참여", { if (!busy) onBack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPad)) {
            Spacer(Modifier.height(Space.s))
            Text("가족에게 받은\n초대 코드를 넣어 주세요", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(Space.s))
            Text("숫자와 영문 6자리예요. 소문자로 적어도 돼요.", style = MaterialTheme.typography.bodyLarge, color = p.ink3)
            Spacer(Modifier.height(Space.xxl))
            CodeInput(code, { raw ->
                val c = InviteCode.cleanInput(raw)
                code = c.code; error = null; hint = InviteCode.rejectedHint(c.rejected)
            }, error = error != null, enabled = !busy, onDone = join)
            val below = when {
                busy -> "초대 코드를 확인하는 중이에요"
                error != null -> error
                hint != null -> hint
                else -> null
            }
            below?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyMedium,
                    color = if (busy) p.ink2 else if (error != null) p.danger else p.ink2,
                    modifier = Modifier.padding(top = Space.m).semantics {
                        liveRegion = LiveRegionMode.Polite
                        if (error != null && !busy) error(it)
                    },
                )
            }
            if (warning != null) {
                Spacer(Modifier.height(Space.xl))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.cardRadius(look()))).background(p.warningFill).padding(Space.l)
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(AppIcons.Info, null, tint = p.warning, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(Space.m))
                    Column(Modifier.weight(1f)) {
                        Text("내 기록은 여기서 더 이상 볼 수 없어요", style = MaterialTheme.typography.titleSmall, color = p.ink)
                        Spacer(Modifier.height(Space.xs))
                        Text(warning, style = MaterialTheme.typography.bodyMedium, color = p.ink2)
                    }
                }
            }
            Spacer(Modifier.height(Space.xxl))
        }
        BottomCta(hint = if (!valid && !busy) "6자리를 모두 넣으면 참여할 수 있어요" else null) {
            AppButton("참여하기", join, Modifier.weight(1f), enabled = valid, loading = busy)
        }
    }
    if (confirm) {
        AppDialog(
            "가족 기록으로 바꿀까요?",
            "이 휴대폰의 기록(${DataCounts.of(data).label()})은 화면에서 사라지고 가족 기록이 보여요. " +
                "지금 기록은 이 휴대폰 안에 보관돼요. 공유를 끄면 가족 화면의 '보관한 기록'에서 되살릴 수 있어요.",
            "참여하기", onDismiss = { confirm = false }, onConfirm = { confirm = false; doJoin() },
        )
    }
}

/** 6칸 코드 입력: 보이지 않는 입력창 하나 + 칸 6개. 지금 칸은 초록 테두리, 오류면 빨강. */
@Composable
fun CodeInput(value: String, onChange: (String) -> Unit, error: Boolean, onDone: () -> Unit, enabled: Boolean = true) {
    val p = pal()
    val fr = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        runCatching { fr.requestFocus() }
        keyboard?.show()
    }
    // (round2) 칸이 실제로 가진 글자를 늘 정리된 코드로 맞춘다(빼 버린 글자가 입력기 쪽에 남아 다음 글자를 먹지 않게)
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    BasicTextField(
        value = field,
        onValueChange = { v ->
            if (enabled) {
                val clean = InviteCode.cleanInput(v.text).code
                field = TextFieldValue(clean, TextRange(clean.length))
                onChange(v.text)
            }
        },
        readOnly = !enabled,
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(fr)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = "초대 코드 6자리, 지금 ${value.length}자리"; if (error) error("코드를 다시 확인해 주세요") },
        decorationBox = { _ ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
                for (i in 0 until InviteCode.LENGTH) {
                    val ch = value.getOrNull(i)
                    val current = focused && i == value.length.coerceAtMost(InviteCode.LENGTH - 1)
                    val edge = when {
                        error -> p.danger
                        current -> p.accent
                        ch != null -> p.outline
                        else -> Color.Transparent
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 60.dp)
                            .clip(RoundedCornerShape(Look.inputRadius(look())))
                            .background(p.paper2)
                            .border(if (current || error) 2.dp else 1.dp, edge, RoundedCornerShape(Look.inputRadius(look()))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            ch?.toString() ?: "",
                            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            color = p.ink, textAlign = TextAlign.Center,
                        )
                    }
                    if (i == 2) Spacer(Modifier.width(Space.xs))
                }
            }
        },
    )
}

/** 이 휴대폰은 누구 (v0.9: 바텀시트, 얼굴 + 이름 줄을 누르면 바로 고르고 닫힌다) */
@Composable
fun WhoAmIDialog(data: AppData, onDismiss: () -> Unit, allowNone: Boolean = false, onPick: (String?) -> Unit) {
    AppBottomSheet(
        onDismiss = onDismiss,
        title = "이 휴대폰은 누구 것인가요?",
        sub = if (data.family != null) "기록하면 누가 기록했는지 이 이름으로 남아요. '내 것만 알림'도 이 사람 기준이고, 오늘 화면에서 맨 위에 와요."
        else "오늘 화면에서 이 사람이 맨 위에 와요. 이 휴대폰에만 저장해요.",
    ) { sheet ->
        if (data.members.isEmpty()) {
            Text(
                // (round3) 받는 중인지, 받았는데 비어 있는지 나눠서 다음 할 일을 말한다
                if (data.family?.loaded == false) "가족 목록을 받는 중이에요. 다 받으면 여기서 고를 수 있어요."
                else "아직 가족 목록에 아무도 없어요. 가족 화면에서 나를 추가한 뒤 골라 주세요.",
                style = MaterialTheme.typography.bodyLarge, color = pal().ink3,
                modifier = Modifier.padding(horizontal = Space.xxl, vertical = Space.l),
            )
        }
        data.members.forEach { m ->
            SheetChoiceRow(m.name, data.owner?.id == m.id, { sheet.close { onPick(m.id) } }, leading = { Avatar(m, 40.dp) })
        }
        if (allowNone && data.members.isNotEmpty()) {
            SheetChoiceRow("고르지 않음 (가족 순서 그대로)", data.owner == null, { sheet.close { onPick(null) } })
        }
        Text(
            "목록에 내가 없으면 가족 화면에서 추가한 뒤 골라 주세요.",
            style = MaterialTheme.typography.bodySmall, color = pal().ink3,
            modifier = Modifier.padding(horizontal = Space.xxl, vertical = Space.m),
        )
    }
}

/** 초대 코드 (v0.9: 바텀시트, 큰 코드 칸, 남은 시간, '복사' · '코드 보내기') */
@Composable
fun InviteDialog(invite: Cloud.Invite, onDismiss: () -> Unit) {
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
    // 복사하면 버튼 글이 잠깐 '복사했어요'로 (스낵바는 시트 뒤에 가려지므로)
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2000); copied = false } }
    AppBottomSheet(
        onDismiss = onDismiss, title = "가족 초대 코드", sub = "가족 휴대폰에서 '초대 코드로 참여'를 누르고 이 코드를 넣으면 돼요.",
        actions = {
            SheetActions {
                AppButton(if (copied) "복사했어요" else "복사", {
                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("초대 코드", invite.code))
                    copied = true
                }, Modifier.weight(1f), kind = BtnKind.SECONDARY, icon = if (copied) AppIcons.Check else AppIcons.Copy)
                AppButton("코드 보내기", { shareInvite(ctx, invite) }, Modifier.weight(2f), icon = AppIcons.Share)
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Space.xxl)
                .semantics(mergeDescendants = true) { contentDescription = "초대 코드 ${invite.code.toList().joinToString(" ")}" },
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            invite.code.forEachIndexed { i, c ->
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 60.dp)
                        .clip(RoundedCornerShape(Look.inputRadius(look())))
                        .background(p.accentSoft)
                        .clearAndSetSemantics {},
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        c.toString(),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                        color = p.onSelected,
                    )
                }
                if (i == 2) Spacer(Modifier.width(Space.xs))
            }
        }
        Row(Modifier.padding(horizontal = Space.xxl, vertical = Space.m), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Clock, null, tint = if (leftMin > 0) p.ink3 else p.danger, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (leftMin > 0) "${leftMin}분 동안 쓸 수 있어요 · 휴대폰 ${InviteCode.MAX_USES}대까지" else "시간이 지났어요. 새 코드를 만들어 주세요.",
                style = MaterialTheme.typography.bodyMedium, color = if (leftMin > 0) p.ink2 else p.danger,
            )
        }
        Text(
            "코드는 믿을 수 있는 가족에게만 보내 주세요.",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
            modifier = Modifier.padding(horizontal = Space.xxl),
        )
        Spacer(Modifier.height(Space.s))
    }
}

private fun shareInvite(ctx: Context, invite: Cloud.Invite) {
    val text = "[냠냠꿀꺽] 가족 초대 코드: ${InviteCode.pretty(invite.code)}\n" +
        "앱 → 가족 → '코드로 참여'에 넣어 주세요. (${InviteCode.TTL_MINUTES}분 안에)"
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { ctx.startActivity(Intent.createChooser(i, "초대 코드 보내기")) }
}
