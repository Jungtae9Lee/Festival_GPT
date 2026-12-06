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

fun statusLabel(s: Cloud.Status): String = when (s) {
    Cloud.Status.LOCAL -> "이 휴대폰에서만 써요"
    Cloud.Status.CONNECTING -> "가족과 연결하는 중이에요"
    Cloud.Status.LIVE -> "가족과 실시간으로 함께 보고 있어요"
    Cloud.Status.OFFLINE -> "인터넷이 끊겼어요 · 연결되면 맞춰져요"
    Cloud.Status.ERROR -> "연결에 문제가 있어요"
}

/** 연결 상태 (오늘 화면 위, 가족 화면): 점 + 글. 오프라인·문제일 때는 면을 깔아 눈에 띄게 */
@Composable
fun SyncStatusLine(vm: AppViewModel, modifier: Modifier = Modifier) {
    val p = pal()
    val status by vm.cloudStatus.collectAsStateWithLifecycle()
    val color = when (status) {
        Cloud.Status.LIVE -> p.accent
        Cloud.Status.ERROR -> p.danger
        else -> p.ink3
    }
    val alert = status == Cloud.Status.OFFLINE || status == Cloud.Status.ERROR
    Row(
        modifier
            .then(
                if (alert) Modifier.clip(RoundedCornerShape(50)).background(if (status == Cloud.Status.ERROR) p.warningFill else p.paper2)
                    .padding(horizontal = Space.m, vertical = 6.dp)
                else Modifier
            )
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (status == Cloud.Status.OFFLINE) {
            Icon(AppIcons.Wifi, null, tint = p.ink2, modifier = Modifier.size(16.dp))
        } else {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        }
        Spacer(Modifier.width(Space.s))
        Text(statusLabel(status), style = MaterialTheme.typography.labelMedium, color = if (status == Cloud.Status.ERROR) p.danger else p.ink2)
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
        } else {
            Column(Modifier.padding(horizontal = pad).padding(top = Space.l)) {
                Text(fam.name.ifBlank { "우리 가족" }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Spacer(Modifier.height(Space.xs))
                SyncStatusLine(vm)
                if (err != null) {
                    Text(err!!, style = MaterialTheme.typography.bodySmall, color = p.danger, modifier = Modifier.padding(top = Space.xs))
                }
            }
            val me = data.me
            ListRow(
                if (me != null) "이 휴대폰은 ${me.name}" else "이 휴대폰은 누구 것인가요?",
                sub = if (me != null) "기록하면 '${me.name}${josaIGa(me.name)} 기록'으로 남아요" else "고르면 누가 기록했는지 가족에게 보여요",
                leading = { if (me != null) Avatar(me, 40.dp) else IconBadge(AppIcons.People) },
                trailing = { RowValue("바꾸기", color = p.accentText) },
                onClick = onPickWho, onClickLabel = "이 휴대폰 주인 바꾸기", hPad = pad,
            )
            AppButton(
                "초대 코드 만들기",
                { vm.createInvite({ Snack.show(it) }) { onInvite(it) } },
                Modifier.padding(horizontal = pad).padding(bottom = Space.l).fillMaxWidth(),
                kind = BtnKind.WEAK, size = BtnSize.M, loading = busy, icon = AppIcons.Key,
            )
        }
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
                Point(AppIcons.Lock, "초대 코드를 받은 가족만 볼 수 있어요", "이 휴대폰의 가족·약·기록을 Google Firebase로 옮겨요. 로그인 정보는 받지 않아요.")
                Point(AppIcons.Key, "코드를 보내 가족을 불러요", "시작하면 바로 초대 코드가 나와요. 한 시간 동안 쓸 수 있어요.")
                Point(AppIcons.Check, "누가 먹었는지 함께 봐요", "다른 가족이 체크하면 내 휴대폰에도 바로 보여요.")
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
        BottomCta(hint = if (me == null) "이 휴대폰 주인을 고르면 시작할 수 있어요" else null) {
            AppButton(
                "가족 공유 시작하기",
                { error = null; vm.createFamily(name.trim().ifBlank { "우리 가족" }, me, { error = it }) { inv -> onDone(inv) } },
                Modifier.weight(1f), enabled = me != null, loading = busy,
            )
        }
    }
}

/**
 * 초대 코드로 참여 (v0.9: 대화상자 → 전체 화면). 6칸 코드 입력, 화면이 열리면 키보드가 바로 뜨고,
 * 6자리를 다 넣으면 자동으로 확인한다. 틀리면 칸이 빨개지고 이유를 알려 준다.
 */
@Composable
fun JoinFamilyScreen(vm: AppViewModel, data: AppData, onBack: () -> Unit, onJoined: () -> Unit) {
    val p = pal()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var code by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val valid = InviteCode.normalize(code) != null
    val join = {
        if (valid && !busy) {
            error = null
            vm.joinFamily(code, { error = it }) { onJoined() }
        }
    }
    Column(Modifier.fillMaxSize().imePadding()) {
        SubTopBar("초대 코드로 참여", { if (!busy) onBack() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = ScreenPad)) {
            Spacer(Modifier.height(Space.s))
            Text("가족에게 받은\n초대 코드를 넣어 주세요", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(Space.s))
            Text("영어와 숫자 6자리예요. 대소문자는 상관없어요.", style = MaterialTheme.typography.bodyLarge, color = p.ink3)
            Spacer(Modifier.height(Space.xxl))
            CodeInput(code, { v ->
                code = v; error = null
                if (InviteCode.normalize(v) != null && !busy) { vm.joinFamily(v, { error = it }) { onJoined() } }
            }, error = error != null, onDone = join)
            error?.let {
                Text(
                    it, style = MaterialTheme.typography.bodyMedium, color = p.danger,
                    modifier = Modifier.padding(top = Space.m).semantics { error(it); liveRegion = LiveRegionMode.Polite },
                )
            }
            if (data.members.isNotEmpty()) {
                Spacer(Modifier.height(Space.xl))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Look.cardRadius(look()))).background(p.paper2).padding(Space.l),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(AppIcons.Info, null, tint = p.ink3, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(Space.m))
                    Text(
                        "참여하면 이 휴대폰에는 가족 기록이 보여요. 지금 기록은 휴대폰 안에 따로 남겨 둬요.",
                        style = MaterialTheme.typography.bodyMedium, color = p.ink2,
                    )
                }
            }
            Spacer(Modifier.height(Space.xxl))
        }
        BottomCta {
            AppButton("참여하기", join, Modifier.weight(1f), enabled = valid, loading = busy)
        }
    }
}

/** 6칸 코드 입력: 보이지 않는 입력창 하나 + 칸 6개. 지금 칸은 초록 테두리, 오류면 빨강. */
@Composable
fun CodeInput(value: String, onChange: (String) -> Unit, error: Boolean, onDone: () -> Unit) {
    val p = pal()
    val fr = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300)
        runCatching { fr.requestFocus() }
        keyboard?.show()
    }
    BasicTextField(
        value = TextFieldValue(value, TextRange(value.length)),
        onValueChange = { v -> onChange(v.text.uppercase().filter { it.isLetterOrDigit() }.take(InviteCode.LENGTH)) },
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
fun WhoAmIDialog(data: AppData, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    AppBottomSheet(
        onDismiss = onDismiss,
        title = "이 휴대폰은 누구 것인가요?",
        sub = "기록하면 누가 기록했는지 이 이름으로 남아요. '내 것만 알림'도 이 사람 기준이에요.",
    ) { sheet ->
        if (data.members.isEmpty()) {
            Text(
                "가족 목록을 받는 중이에요. 잠시 뒤 다시 골라 주세요.",
                style = MaterialTheme.typography.bodyLarge, color = pal().ink3,
                modifier = Modifier.padding(horizontal = Space.xxl, vertical = Space.l),
            )
        }
        data.members.forEach { m ->
            SheetChoiceRow(m.name, data.family?.meId == m.id, { sheet.close { onPick(m.id) } }, leading = { Avatar(m, 40.dp) })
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
