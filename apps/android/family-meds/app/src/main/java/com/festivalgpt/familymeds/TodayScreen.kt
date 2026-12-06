package com.festivalgpt.familymeds

import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalDate

fun dateTitle(d: LocalDate): String = "${d.monthValue}월 ${d.dayOfMonth}일 ${dayName(d.dayOfWeek)}요일"

/**
 * 오늘 (v0.9): 접히는 큰 제목, 요약 카드, 작은 권한 안내, 사람별 묶음.
 * 오늘 챙길 게 없는 사람은 카드 대신 맨 아래 한 줄로 모은다.
 */
@Composable
fun TodayScreen(
    vm: AppViewModel,
    data: AppData,
    onAddFamily: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFamily: () -> Unit,
    onPickWho: () -> Unit,
) {
    val today by vm.today.collectAsState()
    val p = pal()
    var sharing by rememberSaveable { mutableStateOf(false) }
    val doses = Schedule.dosesOn(data, today)
    // (v0.9.4) 이 휴대폰 사용자가 맨 위 (설정 → 이 휴대폰 사용자)
    val byMember = data.membersOwnerFirst().associateWith { m -> doses.filter { it.member.id == m.id } }
    val drinkCounts = data.members.associate { it.id to DrinkStats.counts(data, today, it.id) }
    val hasMeds = data.meds.any { !it.archived }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = rememberCoroutineScope()
    val pageInfo = remember { TabPageInfo() }
    val margin = with(androidx.compose.ui.platform.LocalDensity.current) { Space.s.roundToPx() }
    // (round3 P2-3) 얼굴을 눌러 이동하면 TalkBack에도 어디로 갔는지 읽어 준다
    var jumpNote by remember { mutableStateOf("") }
    Box(Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = jumpNote })
    TabPage(
        // (v0.9.7) '오늘 챙길 것' 제목 없이 오늘 날짜를 큰 제목으로
        title = dateTitle(today),
        state = listState,
        info = pageInfo,
        // (round2) 보낼 약이 없으면 보내기 버튼을 두지 않는다
        actions = { if (hasMeds) IconAction(AppIcons.Share, "오늘 현황 보내기", { sharing = true }) },
    ) {
        if (data.family != null) {
            if (!data.family.loaded) {
                // 처음 받기 전: 상태 줄과 같은 말을 두 번 하지 않게 가운데 안내 하나만
                item(key = "loading") { FamilyLoading(vm, data) }
                return@TabPage
            }
            item(key = "sync") { SyncStatusLine(vm, data, Modifier.padding(horizontal = ScreenPad).padding(bottom = Space.m)) }
            if (data.me == null && data.members.isNotEmpty()) item(key = "who") { WhoAmIBanner(onPickWho) }
            if (data.members.isEmpty()) {
                // (round3 P2-1) 받은 가족이 비어 있을 때 다음 할 일
                item(key = "emptyfam") {
                    EmptyState(
                        AppIcons.People, "가족에 아직 아무도 없어요",
                        "가족 화면에서 나와 가족을 추가하면, 함께 보는 다른 휴대폰에도 똑같이 보여요.",
                        action = "가족 추가하기", onAction = onAddFamily,
                    )
                }
                return@TabPage
            }
        }
        if (!hasMeds) {
            item(key = "empty") {
                EmptyState(
                    AppIcons.Pill, "아직 등록한 약이 없어요",
                    "가족 화면에서 누가 어떤 약을 먹는지 등록하면, 여기에 오늘 챙길 것이 나와요.",
                    action = "약 등록하러 가기", onAction = onOpenFamily,
                )
            }
        }
        if (hasMeds && doses.isEmpty()) {
            // (round2) 일정이 없는 날: 0/0 대신 말로
            item(key = "noday") {
                EmptyState(
                    AppIcons.Check, "오늘 먹을 약이 없어요",
                    "요일을 정해 둔 약은 그 요일에만 나와요. 기록 탭에서 지난 날을 볼 수 있어요.",
                )
            }
        }
        // 얼굴을 누르면 그 사람 카드로 내려간다(round2: 숫자를 되풀이하지 않고 이동 역할)
        val emptyNoticeCount = if (!hasMeds || doses.isEmpty()) 1 else 0
        val headCount = emptyNoticeCount + 1 + (if (data.family != null) 1 + (if (data.me == null && data.members.isNotEmpty()) 1 else 0) else 0) +
            (if (doses.isNotEmpty()) 1 else 0) + (if (doses.isNotEmpty() && data.settings.reminders) 1 else 0)
        val memberIndex = byMember.keys.withIndex().associate { (i, m) -> m.id to headCount + i }
        if (doses.isNotEmpty()) item(key = "summary") {
            SummaryStrip(byMember) { id ->
                memberIndex[id]?.let { i ->
                    scope.launch {
                        // 헤더가 덮는 만큼 더 내려 카드 이름과 첫 약이 헤더 아래에 보이게
                        listState.animateScrollToItem(i, -(pageInfo.overlapPx + margin))
                        val m = data.members.firstOrNull { it.id == id } ?: return@launch
                        val left = byMember[m].orEmpty().count { it.takenAt == null }
                        // (round4 P3-2) 같은 카드로 다시 이동해도 값이 바뀌어 다시 읽히도록 한 번 비운 뒤 채운다
                        jumpNote = ""
                        kotlinx.coroutines.delay(150)
                        jumpNote = "${m.name} 카드로 이동했어요. " + when {
                            byMember[m].isNullOrEmpty() -> "오늘 먹을 약이 없어요"
                            left == 0 -> "다 챙겼어요"
                            else -> "남은 약 ${left}개"
                        }
                    }
                }
            }
        }
        if (doses.isNotEmpty() && data.settings.reminders) item(key = "perm") { PermissionNotice() }
        byMember.entries.forEachIndexed { gi, (member, list) ->
            item(key = "m-${member.id}") {
                val st = look()
                val hPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
                if (st == AppStyle.BOLD) {
                    if (gi > 0) Rule(Modifier.padding(horizontal = ScreenPad))
                } else {
                    Spacer(Modifier.height(Space.m))
                }
                StyleCard(inner = false) {
                    MemberHeader(member, list, hPad)
                    list.forEachIndexed { i, dose ->
                        if (i > 0 && st != AppStyle.ROUNDED) Rule(Modifier.padding(horizontal = hPad))
                        val recorder = dose.takenBy?.takeIf { data.family != null }?.let { id -> data.members.firstOrNull { it.id == id } }
                        DoseRow(
                            dose, today, today, recorder,
                            onMark = { vm.markTaken(dose, today) },
                            onSetTime = { vm.setTakenAt(dose, it) },
                            onUnmark = { vm.unmark(dose) },
                            hPad = hPad,
                        )
                    }
                    if (list.isNotEmpty()) RowDivider(hPad)
                    DrinkQuickEntry(vm, member, data.settings.drinkChoices, drinkCounts[member.id] ?: DrinkStats.Counts())
                    Spacer(Modifier.height(Space.s))
                }
            }
        }
        // 마지막 줄이 스낵바에 가리지 않게
        item(key = "end") { Spacer(Modifier.height(96.dp)) }
    }

    if (sharing) ShareDialog(data, today) { sharing = false }
}

/**
 * 첫 화면 (v0.9 온보딩): 가족 얼굴 그림, 한 줄 제목, 할 수 있는 것 세 가지, 아래 고정 '가족 추가하기'.
 * 초대 코드를 받은 가족은 여기서 바로 '초대 코드가 있어요'로 참여한다.
 */
@Composable
fun Welcome(onAdd: () -> Unit, onSample: () -> Unit, onJoin: (() -> Unit)?, onTextSize: () -> Unit) {
    val p = pal()
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
        ) {
            Row(Modifier.fillMaxWidth().padding(end = Space.xs, top = Space.xs), horizontalArrangement = Arrangement.End) {
                TextAction("글자 크기", onTextSize, icon = AppIcons.TextSize, color = p.ink2)
            }
            WelcomeHero(Modifier.padding(top = Space.l))
            Column(Modifier.padding(horizontal = ScreenPad)) {
                Spacer(Modifier.height(Space.xxl))
                // (v0.9.1) 앱 이름 옆에 런처와 같은 앱 아이콘
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppMarkIcon(28.dp)
                    Spacer(Modifier.width(Space.s))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = p.accentText)
                }
                Spacer(Modifier.height(Space.s))
                Text("가족이 먹는 약,\n함께 챙겨요", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
                // (round2) 기능 소개 카드 셋 → 한 문장으로 줄이고 시작·참여 동작을 살린다
                Spacer(Modifier.height(Space.m))
                Text(
                    "먹을 시각에 알려 드리고, 누가 먹었는지 가족이 함께 봐요.",
                    style = MaterialTheme.typography.bodyLarge, color = p.ink3,
                )
                Spacer(Modifier.height(Space.l))
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(p.paper)
                .navigationBarsPadding()
                .padding(start = ScreenPad, end = ScreenPad, top = Space.s, bottom = Space.s)
        ) {
            AppButton("가족 추가하기", onAdd, Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = Space.xs), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextAction("예시로 둘러보기", onSample, color = p.ink2)
                if (onJoin != null) TextAction("초대 코드가 있어요", onJoin, color = p.accentText)
            }
        }
    }
}

/** 첫 화면 그림: 가족 얼굴 넷이 겹쳐 놓이고 하나씩 톡톡 올라온다(프레임 기반, 한 번) */
@Composable
private fun WelcomeHero(modifier: Modifier = Modifier) {
    val p = pal()
    val faces = listOf(
        Member("a", "엄마", 0, AvatarKind.MOM.id), Member("b", "아빠", 1, AvatarKind.DAD.id),
        Member("c", "딸", 3, AvatarKind.DAUGHTER.id), Member("d", "할머니", 7, AvatarKind.GRANDMA.id),
    )
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { motionProgress(900) { t.floatValue = it } }
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = ScreenPad)
            .clip(RoundedCornerShape(Look.cardRadius(look()).coerceAtLeast(12.dp)))
            .background(p.accentSoft)
            .padding(vertical = Space.xxl)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-14).dp)) {
            faces.forEachIndexed { i, m ->
                val local = ((t.floatValue - i * 0.12f) / 0.55f).coerceIn(0f, 1f)
                val e = easeOutBack(local, 2f)
                Avatar(
                    m, 72.dp,
                    Modifier
                        .graphicsLayer { translationY = (1f - e) * 24.dp.toPx(); alpha = local.coerceAtMost(1f) }
                        .border(3.dp, p.accentSoft, CircleShape),
                )
            }
        }
    }
}

/**
 * 맨 위 요약 (v0.7 스타일별 + v0.9 정리): 큰 '먹은 수/전체'와 막대, 아래 가족 얼굴 둘레 진행 고리.
 * 가족 모두 다 챙기면 체크 배지가 톡 튀어나오고 한 번 더 진동한다.
 */
@Composable
private fun SummaryStrip(byMember: Map<Member, List<Dose>>, onJump: (String) -> Unit = {}) {
    val p = pal()
    val st = look()
    val view = LocalView.current
    val all = byMember.values.flatten()
    val total = all.size
    val taken = all.count { it.taken }
    val left = total - taken
    val allDone = total > 0 && left == 0
    val frac by rememberFrameFloat(if (total == 0) 0f else taken.toFloat() / total)
    val num = keyNumberStyle(LocalAppFont.current, st)
    val pop = remember { mutableFloatStateOf(if (allDone) 1f else 0f) }
    val lastDone = remember { booleanArrayOf(allDone) }
    LaunchedEffect(allDone) {
        if (lastDone[0] == allDone) return@LaunchedEffect
        lastDone[0] = allDone
        if (allDone) {
            // 햅틱은 '먹었음'을 누를 때 한 번만(겹치는 진동을 줄임, round2)
            kotlinx.coroutines.delay(AnimConfig.CHECK_MS)
            motionProgress(AnimConfig.DONE_MS) { pop.floatValue = it }
        } else pop.floatValue = 0f
    }
    StyleCard(Modifier.padding(bottom = if (st == AppStyle.BOLD) Space.l else Space.xs)) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            if (st == AppStyle.BOLD && !allDone) {
                Text("오늘 남은 약", style = MaterialTheme.typography.titleSmall, color = p.ink2)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$left", style = num, color = p.ink)
                    Text("개", style = MaterialTheme.typography.titleLarge, color = p.ink, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
                    Spacer(Modifier.weight(1f))
                    Text("$taken/$total 먹음", style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), color = p.ink3, modifier = Modifier.padding(bottom = 6.dp))
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (allDone) "오늘 다 챙겼어요" else "오늘 먹은 약",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (allDone) FontWeight.Bold else FontWeight.SemiBold),
                        color = if (allDone) p.done else p.ink2, modifier = Modifier.weight(1f),
                    )
                    if (allDone) {
                        val pp = pop.floatValue
                        val s = if (pp < 1f) 0.4f + 0.6f * easeOutBack((pp / 0.5f).coerceAtMost(1f), 2.6f) else 1f
                        Box(
                            Modifier.scale(s).size(28.dp).clip(CircleShape).background(p.accent),
                            contentAlignment = Alignment.Center,
                        ) { Icon(AppIcons.Check, null, tint = p.onAccent, modifier = Modifier.size(18.dp)) }
                    }
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$taken", style = num, color = p.ink)
                    Text("/$total", style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"), color = p.ink3, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
                    Spacer(Modifier.weight(1f))
                    if (!allDone) {
                        Text(
                            "${left}개 남았어요",
                            style = MaterialTheme.typography.titleSmall, color = p.ink2,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.m))
        StyleProgress(taken, total, frac)
        if (byMember.size > 1) {
            Spacer(Modifier.height(Space.l))
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Space.l),
            ) {
                byMember.forEach { (m, list) ->
                    val t = list.count { it.taken }
                    val n = list.size
                    val ring by rememberFrameFloat(if (n == 0) 0f else t.toFloat() / n)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = n > 0, role = Role.Button, onClickLabel = "${m.name} 약으로 이동") { onJump(m.id) }
                            .padding(Space.xs)
                            .semantics(mergeDescendants = true) {
                                contentDescription = if (n == 0) "${m.name}, 오늘 없음" else "${m.name}, ${n}개 중 ${t}개 먹음"
                            },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Canvas(Modifier.size(56.dp)) {
                                val sw = 3.5.dp.toPx()
                                val inset = sw / 2
                                drawArc(p.paper3, 0f, 360f, false, Offset(inset, inset), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                                if (ring > 0f) drawArc(
                                    p.accent, -90f, 360f * ring, false, Offset(inset, inset),
                                    Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round),
                                )
                            }
                            Avatar(m, 44.dp)
                        }
                        Spacer(Modifier.height(Space.xs))
                        // (round2) 사람별 숫자는 바로 아래 카드에 있으니 여기선 이름과 고리만
                        Text(m.name, style = MaterialTheme.typography.labelMedium, color = if (n > 0 && t == n) p.done else p.ink2, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberHeader(member: Member, list: List<Dose>, hPad: Dp) {
    val p = pal()
    val t = list.count { it.taken }
    val n = list.size
    val done = n > 0 && t == n
    val bar by rememberFrameFloat(if (n == 0) 0f else t.toFloat() / n)

    // 다 먹은 순간에만 '다 챙겼어요'가 톡 튀어 나온다 (처음 화면을 열 때는 조용히)
    val pop = remember { mutableFloatStateOf(if (done) 1f else 0f) }
    val lastDone = remember { booleanArrayOf(done) }
    LaunchedEffect(done) {
        if (lastDone[0] == done) return@LaunchedEffect
        lastDone[0] = done
        if (done) {
            kotlinx.coroutines.delay(AnimConfig.CHECK_MS / 2)
            motionProgress(AnimConfig.DONE_MS) { pop.floatValue = it }
        } else pop.floatValue = 0f
    }

    val st = look()
    Column(Modifier.padding(horizontal = hPad)) {
        Row(
            Modifier
                .padding(top = if (st == AppStyle.BOLD) Space.xl else Space.l, bottom = Space.m)
                .semantics(mergeDescendants = true) { heading() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(member, 40.dp)
            Spacer(Modifier.width(Space.m))
            Text(member.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1)
            if (done) {
                val pp = pop.floatValue
                val s = if (pp < 1f) 0.6f + 0.4f * easeOutBack((pp / 0.45f).coerceAtMost(1f), 2.6f) else 1f
                Row(
                    Modifier
                        .scale(s)
                        .clip(Look.chipShape(st))
                        .background(p.doneFill)
                        .padding(horizontal = Space.m, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Check, null, tint = p.done, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(Space.xs))
                    Text("다 챙겼어요", style = MaterialTheme.typography.labelLarge, color = p.done)
                }
            } else if (n > 0) {
                Text(
                    if (st == AppStyle.BOLD) "${n - t}개 남음" else "$t/$n",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (st == AppStyle.BOLD) p.ink else p.ink2,
                )
            }
        }
        if (n > 0) StyleProgress(t, n, bar)
        Spacer(Modifier.height(Space.xs))
    }
}

/** 가족 공유 중 이 휴대폰 주인을 아직 안 골랐을 때: 한 줄 안내 + '고르기' */
@Composable
private fun WhoAmIBanner(onPick: () -> Unit) {
    val p = pal()
    StyleCard(Modifier.padding(bottom = Space.m), inner = false) {
        ListRow(
            "이 휴대폰은 누구 것인가요?",
            sub = "고르면 누가 기록했는지 가족에게 보여요.",
            leading = { IconBadge(AppIcons.People) },
            trailing = { SmallButton("고르기", onPick) },
            hPad = if (look() == AppStyle.BOLD) 0.dp else Look.cardPad(look()),
        )
    }
}

/** 받침 있으면 '이', 없으면 '가' */
/** (v0.8) 을/를: 한글 받침, 끝 숫자(영·일·삼·육·칠·팔 → 을)로 고른다. 그 밖은 '를'. */
fun josaEulReul(word: String): String {
    val c = word.trimEnd().lastOrNull() ?: return "를"
    return when (c) {
        in '가'..'힣' -> if ((c - '가') % 28 != 0) "을" else "를"
        in "013678" -> "을"
        else -> "를"
    }
}

fun josaIGa(word: String): String {
    val c = word.lastOrNull() ?: return "가"
    if (c !in '가'..'힣') return "가"
    return if ((c - '가') % 28 != 0) "이" else "가"
}

/**
 * 복용 한 줄 (오늘 탭·기록 탭 공용, v0.4 → v0.9 정리).
 *  - 약 이름 + 한 줄 설명("아침 오전 9:00 · 1알 · 식후"), 오른쪽 복약 버튼.
 *  - 아직이면 '먹자' 버튼을 한 번 눌러 그 순간 시각으로 바로 기록 → 실행 취소 스낵바. 줄의 글은 누르는 곳이 아니다(round2).
 *  - 기록했으면 '복약 완료 · 오후 9:36' · 기록한 사람과 '시간 수정' '기록 취소'(바로 지우고 되돌리기).
 *  - 약 이름은 기록 뒤에도 흐려지거나 줄이 그어지지 않는다.
 */
@Composable
fun DoseRow(
    dose: Dose,
    doseDay: LocalDate,
    today: LocalDate,
    recorder: Member?,
    onMark: () -> Unit,
    onSetTime: (Long) -> Unit,
    onUnmark: () -> Unit,
    showMember: Boolean = false,
    hPad: Dp = ScreenPad,
) {
    val p = pal()
    val view = LocalView.current
    var editing by rememberSaveable(dose.key) { mutableStateOf(false) }
    // 이 휴대폰에서 바꾼 것인지 기억: 아니면 다른 가족이 기록·시간 수정한 것 → 줄 전체가 은은하게 빛나는 연출
    val changedHere = remember { booleanArrayOf(false) }
    val lastAt = remember { arrayOf(dose.takenAt) }
    val glow = remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(dose.takenAt) {
        if (lastAt[0] == dose.takenAt) return@LaunchedEffect
        lastAt[0] = dose.takenAt
        val remote = !changedHere[0]
        changedHere[0] = false
        if (dose.taken && remote) {
            motionProgress(AnimConfig.REMOTE_MS) { glow.floatValue = it }
            glow.floatValue = -1f
        }
    }
    val mark = {
        if (!dose.taken) {
            changedHere[0] = true
            view.confirmHaptic()
            onMark()
        }
    }
    val g = glow.floatValue
    val glowAlpha = if (g in 0f..1f) remoteGlow(g) else 0f
    val big = LocalBigText.current
    val action = "먹자, 복약 기록"
    val markLabel = "${dose.member.name} ${dose.med.name} ${plannedLabel(dose)}, $action"
    val texts: @Composable ColumnScope.() -> Unit = {
        Text(dose.med.name, style = MaterialTheme.typography.titleMedium, color = p.ink)
        Spacer(Modifier.height(2.dp))
        Text(doseMeta(dose, showMember), style = MaterialTheme.typography.bodyMedium, color = p.ink3)
    }
    val taken: @Composable () -> Unit = {
        if (dose.taken) {
            // 다른 가족이 기록한 순간에는 기록 정보가 살짝 밀려 들어온다
            val slide = if (g in 0f..1f) 1f - easeOutCubic((g / 0.4f).coerceAtMost(1f)) else 0f
            TakenInfo(
                dose, doseDay, recorder,
                onEditTime = { editing = true },
                onCancel = { changedHere[0] = true; onUnmark() },
                modifier = Modifier
                    .padding(top = Space.s)
                    .graphicsLayer { translationX = -24.dp.toPx() * slide; alpha = 1f - slide },
            )
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .background(p.accent.copy(alpha = 0.16f * glowAlpha))
            .heightIn(min = 72.dp)
            .padding(start = hPad, end = hPad.coerceAtLeast(Space.s)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showMember) {
            Avatar(dose.member, 32.dp, Modifier.align(Alignment.Top).padding(top = Space.l))
            Spacer(Modifier.width(Space.m))
        }
        if (!showMember) {
            Column(Modifier.weight(1f).padding(vertical = Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(
                        Modifier.weight(1f).semantics(mergeDescendants = true) {
                            stateDescription = if (dose.taken) "먹었음" else "아직 안 먹음"
                        },
                        content = texts,
                    )
                    Spacer(Modifier.width(Space.s))
                    MarkButton(dose.taken, onClick = if (dose.taken) null else mark, a11y = markLabel, labeled = true)
                }
                taken()
            }
        } else if (big) {
            // 큰 글자: 글은 줄 전체 폭으로, 버튼·기록 정보는 그 아래로
            Column(Modifier.weight(1f).padding(vertical = Space.m)) {
                Column(Modifier.semantics(mergeDescendants = true) { stateDescription = if (dose.taken) "먹었음" else "아직 안 먹음" }, content = texts)
                Spacer(Modifier.height(Space.s))
                MarkButton(dose.taken, onClick = if (dose.taken) null else mark, a11y = markLabel, alignStart = true, labeled = true)
                taken()
            }
        } else {
            Column(Modifier.weight(1f).padding(vertical = Space.m)) {
                Column(Modifier.semantics(mergeDescendants = true) { stateDescription = if (dose.taken) "먹었음" else "아직 안 먹음" }, content = texts)
                taken()
            }
            Spacer(Modifier.width(Space.m))
            Box(Modifier.align(if (dose.taken) Alignment.Top else Alignment.CenterVertically).padding(top = if (dose.taken) Space.m else 0.dp)) {
                MarkButton(dose.taken, onClick = if (dose.taken) null else mark, compact = showMember, a11y = markLabel, labeled = true)
            }
        }
    }

    if (editing) {
        EditTakenTimeDialog(dose, doseDay, today, onDismiss = { editing = false }) { at ->
            if (at != dose.takenAt) {
                changedHere[0] = true
                onSetTime(at)
            }
        }
    }
}

/** 알림 권한 상태. 화면에 돌아올 때마다 다시 확인한다. */
class PermState(val notifications: Boolean, val exact: Boolean)

@Composable
fun rememberPermState(): PermState {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return remember(tick) { PermState(Reminders.notificationsEnabled(ctx), Reminders.canExact(ctx)) }
}

private const val PREFS = "ui"
private const val KEY_ASKED = "asked_notif"

/** 알림 권한 요청. 이미 한 번 거절해 시스템 창이 다시 안 뜨면 앱 알림 설정으로 보낸다. */
@Composable
fun rememberNotificationRequester(): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val activity = ctx as? android.app.Activity
        val canAsk = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            (!prefs.getBoolean(KEY_ASKED, false) ||
                activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == true)
        if (canAsk) {
            prefs.edit().putBoolean(KEY_ASKED, true).apply()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings(ctx)
        }
    }
}

fun openNotificationSettings(ctx: Context) {
    val i = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)
    runCatching { ctx.startActivity(i) }
}

fun openExactAlarmSettings(ctx: Context) {
    if (Build.VERSION.SDK_INT >= 31) {
        val i = Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
        runCatching { ctx.startActivity(i) }
    }
}

/**
 * 알림 권한 안내 (v0.9): 큰 카드·꽉 찬 버튼 대신 한 줄짜리 안내 + 작은 '허용' 버튼 + 닫기(X).
 * 화면의 주 동작('먹었음')보다 앞서지 않게 하고, 닫으면 이번 실행 동안은 다시 안 보인다.
 */
@Composable
private fun PermissionNotice() {
    val perm = rememberPermState()
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (hidden || (perm.notifications && perm.exact)) return
    val p = pal()
    val ctx = LocalContext.current
    val request = rememberNotificationRequester()
    val st = look()
    val big = LocalBigText.current
    val title = if (!perm.notifications) "알림이 꺼져 있어요" else "알림이 몇 분 늦을 수 있어요"
    val body = if (!perm.notifications) "허용하면 먹을 시각에 알려 드려요." else "'알람 및 리마인더'를 허용하면 딱 맞춰 울려요."
    val allow = { if (!perm.notifications) request() else openExactAlarmSettings(ctx) }
    Row(
        Modifier
            .padding(horizontal = ScreenPad)
            .padding(top = Space.s)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Look.cardRadius(st)))
            .background(if (st == AppStyle.OUTLINED) p.surface else p.paper2)
            .then(if (st == AppStyle.OUTLINED) Modifier.border(1.dp, p.rule, RoundedCornerShape(Look.cardRadius(st))) else Modifier)
            .padding(start = Space.l, top = Space.m, bottom = Space.m, end = Space.xs),
        verticalAlignment = if (big) Alignment.Top else Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Bell, null, tint = p.ink2, modifier = Modifier.padding(top = if (big) 14.dp else 0.dp).size(20.dp))
        Spacer(Modifier.width(Space.m))
        Column(Modifier.weight(1f).padding(top = if (big) Space.s else 0.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall, color = p.ink3)
            // 큰 글자에서는 버튼을 글 아래로 (제목이 한 글자씩 꺾이지 않게)
            if (big) {
                Spacer(Modifier.height(Space.s))
                SmallButton("허용", allow, a11y = "알림 허용하기")
            }
        }
        if (!big) {
            Spacer(Modifier.width(Space.s))
            SmallButton("허용", allow, a11y = "알림 허용하기")
        }
        IconAction(AppIcons.Close, "알림 안내 닫기", { hidden = true }, tint = p.ink3)
    }
}
