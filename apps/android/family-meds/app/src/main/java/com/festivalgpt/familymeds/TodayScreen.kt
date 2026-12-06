package com.festivalgpt.familymeds

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

fun dateTitle(d: LocalDate): String = "${d.monthValue}월 ${d.dayOfMonth}일 ${dayName(d.dayOfWeek)}요일"

@Composable
fun TodayScreen(vm: AppViewModel, data: AppData, onAddFamily: () -> Unit, onOpenSettings: () -> Unit) {
    val today by vm.today.collectAsState()
    val p = pal()
    var sharing by rememberSaveable { mutableStateOf(false) }
    val doses = Schedule.dosesOn(data, today)
    val byMember = data.members.associateWith { m -> doses.filter { it.member.id == m.id } }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            ScreenTitle("오늘 챙길 것", sub = dateTitle(today)) {
                if (data.members.isNotEmpty()) IconAction(AppIcons.Share, "오늘 현황 공유", { sharing = true })
            }
        }
        if (data.members.isEmpty()) {
            item { Welcome(onAddFamily, vm::loadSample) }
            return@LazyColumn
        }
        if (data.family != null) {
            item { SyncStatusLine(vm, Modifier.padding(horizontal = ScreenPad).padding(bottom = 12.dp)) }
            if (data.me == null) item { WhoAmIBanner(vm, data) }
        }
        item { SummaryStrip(data, today, byMember) }
        if (data.settings.reminders && data.meds.any { !it.archived }) {
            item { PermissionBanner(onOpenSettings) }
        }
        // v0.7 스타일: 둥근 카드는 사람마다 흰 카드, 정돈된 칸은 사람별 테두리 패널, 또렷한 목록은 구분선으로 나눈 줄 목록
        byMember.entries.forEachIndexed { gi, (member, list) ->
            item(key = "m-${member.id}") {
                val st = look()
                val hPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
                if (st == AppStyle.BOLD) {
                    if (gi > 0) Rule(Modifier.padding(horizontal = ScreenPad))
                } else {
                    Spacer(Modifier.height(if (gi == 0) 4.dp else 12.dp))
                }
                StyleCard(inner = false) {
                    MemberHeader(member, list, hPad)
                    if (list.isEmpty()) {
                        Text(
                            "오늘은 챙길 게 없어요",
                            style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                            modifier = Modifier.padding(start = hPad, end = hPad, bottom = 16.dp),
                        )
                    }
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
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (sharing) ShareDialog(data, today) { sharing = false }
}

@Composable
private fun Welcome(onAdd: () -> Unit, onSample: () -> Unit) {
    val p = pal()
    Column(Modifier.padding(horizontal = ScreenPad, vertical = 12.dp)) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium, color = p.accentText)
        Spacer(Modifier.height(6.dp))
        Text(
            "가족이 먹는 약과 영양제를\n한곳에서 함께 챙겨요",
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "누가 무엇을 언제 먹는지 등록하면, 오늘 먹은 사람과 아직인 사람이 한눈에 보여요. " +
                "정한 시각에 알림을 받고, 오늘 현황을 가족 단톡방에 보낼 수도 있어요.",
            style = MaterialTheme.typography.bodyLarge, color = p.ink2,
        )
        Spacer(Modifier.height(28.dp))
        PrimaryButton("가족 추가하기", onAdd, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        TextAction("예시 가족으로 둘러보기", onSample, Modifier.fillMaxWidth(), color = p.accentText)
        Spacer(Modifier.height(8.dp))
        Text(
            "예시 가족에는 지난 3주 기록이 들어 있어요. 가족 화면에서 언제든 고치거나 지울 수 있어요.",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
        )
    }
}

/**
 * 맨 위 요약 (v0.7 스타일별): 둥근 카드는 흰 카드 속 큰 '먹은 수/전체', 정돈된 칸은 테두리 패널 속 전체 진행,
 * 또렷한 목록은 배경 위 가장 큰 '남은 건수'. 아래에 가족 얼굴 둘레 진행 고리 + "엄마 2/3".
 */
@Composable
private fun SummaryStrip(data: AppData, today: LocalDate, byMember: Map<Member, List<Dose>>) {
    val p = pal()
    val st = look()
    val all = byMember.values.flatten()
    val total = all.size
    val taken = all.count { it.taken }
    val left = total - taken
    val frac by rememberFrameFloat(if (total == 0) 0f else taken.toFloat() / total)
    val num = keyNumberStyle(LocalAppFont.current, st)
    StyleCard(Modifier.padding(bottom = if (st == AppStyle.BOLD) 16.dp else 8.dp)) {
        if (total > 0) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                if (st == AppStyle.BOLD) {
                    Text(if (left == 0) "오늘 남은 약 없음" else "오늘 남은 약", style = MaterialTheme.typography.titleSmall, color = p.ink2)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(if (left == 0) "다 챙겼어요" else "$left", style = if (left == 0) MaterialTheme.typography.headlineMedium else num, color = if (left == 0) p.done else p.ink)
                        if (left > 0) Text("개", style = MaterialTheme.typography.titleLarge, color = p.ink, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
                    }
                    Text("가족 전체 $taken/$total 먹음", style = MaterialTheme.typography.bodyMedium, color = p.ink3)
                } else {
                    Text(if (st == AppStyle.OUTLINED) "전체 진행" else "오늘 먹은 약", style = MaterialTheme.typography.titleSmall, color = p.ink2)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$taken", style = num, color = p.ink)
                        Text("/$total", style = MaterialTheme.typography.titleLarge, color = p.ink3, modifier = Modifier.padding(start = 2.dp, bottom = 4.dp))
                        Spacer(Modifier.weight(1f))
                        Text(
                            if (left == 0) "모두 다 챙겼어요" else "아직 ${left}개 남았어요",
                            style = MaterialTheme.typography.titleSmall,
                            color = if (left == 0) p.done else p.ink2,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            StyleProgress(taken, total, frac)
            Spacer(Modifier.height(16.dp))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            byMember.forEach { (m, list) ->
                val t = list.count { it.taken }
                val n = list.size
                val ring by rememberFrameFloat(if (n == 0) 0f else t.toFloat() / n)
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(Modifier.size(60.dp)) {
                            val sw = 4.dp.toPx()
                            val inset = sw / 2
                            drawArc(p.paper3, 0f, 360f, false, Offset(inset, inset), Size(size.width - sw, size.height - sw), style = Stroke(sw))
                            if (ring > 0f) drawArc(
                                p.accent, -90f, 360f * ring, false, Offset(inset, inset),
                                Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round),
                            )
                        }
                        Avatar(m, 46.dp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(m.name, style = MaterialTheme.typography.labelMedium, color = p.ink2, maxLines = 1)
                    Text(
                        if (n == 0) "-" else "$t/$n",
                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                        color = if (n > 0 && t == n) p.done else p.ink,
                    )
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
        if (done) frameProgress(AnimConfig.DONE_MS) { pop.floatValue = it } else pop.floatValue = 0f
    }

    val st = look()
    Column(Modifier.padding(horizontal = hPad)) {
        Row(
            Modifier.padding(top = if (st == AppStyle.BOLD) 20.dp else 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(member, 40.dp)
            Spacer(Modifier.width(12.dp))
            Text(member.name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1)
            if (done) {
                val pp = pop.floatValue
                val s = if (pp < 1f) 0.6f + 0.4f * easeOutBack((pp / 0.45f).coerceAtMost(1f), 2.6f) else 1f
                Row(
                    Modifier
                        .scale(s)
                        .clip(Look.chipShape(st))
                        .background(p.doneFill)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Check, null, tint = p.done, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("다 챙겼어요", style = MaterialTheme.typography.labelLarge, color = p.done)
                }
            } else if (n > 0) {
                if (st == AppStyle.BOLD) {
                    Text("${n - t}개 남음", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = p.ink)
                } else {
                    Text("$t/$n", style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), color = p.ink2)
                }
            }
        }
        if (n > 0) {
            StyleProgress(t, n, bar)
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** 가족 공유 중 이 휴대폰 주인을 아직 안 골랐을 때 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun WhoAmIBanner(vm: AppViewModel, data: AppData) {
    val p = pal()
    Column(
        Modifier
            .padding(horizontal = ScreenPad)
            .padding(bottom = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Look.cardRadius(look())))
            .background(if (look() == AppStyle.BOLD) p.paper2 else p.surface)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Text("이 휴대폰은 누구 것인가요?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text("고르면 기록할 때 누가 기록했는지 가족에게 보여요.", style = MaterialTheme.typography.bodyMedium, color = p.ink2)
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            data.members.forEach { m -> Chip(m.name, false, { vm.setMe(m.id) }, color = p.member(m.color)) }
        }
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
 * 복용 한 줄 (오늘 탭·기록 탭 공용, v0.4).
 *  - 아직이면 오른쪽 '먹었음' 버튼(또는 줄 전체)을 한 번 눌러 그 순간 시각으로 바로 기록.
 *  - 기록했으면 '복약 완료 · 복약 오후 9:36 · 아들이 기록'과 '시간 수정' '기록 취소'. 완료 버튼을 다시 눌러도 지워지지 않는다.
 *  - 약 이름은 기록 뒤에도 흐려지거나 줄이 그어지지 않는다. 가족 색은 얼굴(아바타)에만, 버튼·상태는 강조색 하나.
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
    var cancelling by rememberSaveable(dose.key) { mutableStateOf(false) }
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
            frameProgress(AnimConfig.REMOTE_MS) { glow.floatValue = it }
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
    Row(
        Modifier
            .fillMaxWidth()
            .background(p.accent.copy(alpha = 0.16f * glowAlpha))
            .heightIn(min = 72.dp)
            .then(
                if (dose.taken) Modifier
                else Modifier.clickable(role = Role.Button, onClickLabel = "먹었음으로 기록", onClick = mark)
            )
            .semantics(mergeDescendants = true) {
                if (!dose.taken) stateDescription = "아직 안 먹음"
            }
            .padding(start = hPad, end = (hPad - 10.dp).coerceAtLeast(0.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showMember) {
            Avatar(dose.member, 32.dp, Modifier.align(Alignment.Top).padding(top = 14.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
        ) {
            Text(dose.med.name, style = MaterialTheme.typography.titleMedium, color = p.ink)
            val sub = listOfNotNull(
                dose.member.name.takeIf { showMember },
                dose.med.amount.ifBlank { null },
                dose.med.memo.ifBlank { null },
            ).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = p.ink3)
            Text(plannedLabel(dose), style = MaterialTheme.typography.bodyMedium, color = p.ink2)
            if (dose.taken) {
                // 다른 가족이 기록한 순간에는 기록 정보가 살짝 밀려 들어온다
                val slide = if (g in 0f..1f) 1f - easeOutCubic((g / 0.4f).coerceAtMost(1f)) else 0f
                TakenInfo(
                    dose, doseDay, recorder,
                    onEditTime = { editing = true },
                    onCancel = { cancelling = true },
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .graphicsLayer { translationX = -24.dp.toPx() * slide; alpha = 1f - slide },
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CheckButton(
                dose.taken, p.accent,
                onClick = if (dose.taken) null else mark,
                size = if (showMember) (if (big) 48.dp else 40.dp) else (if (big) 64.dp else 52.dp),
            )
            if (!dose.taken) {
                Text(
                    "먹었음", style = MaterialTheme.typography.labelMedium, color = p.accentText,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.offset(y = (-6).dp),
                )
            }
        }
    }

    if (editing) {
        EditTakenTimeDialog(dose, doseDay, today, onDismiss = { editing = false }) { at ->
            editing = false
            if (at != dose.takenAt) {
                changedHere[0] = true
                onSetTime(at)
            }
        }
    }
    if (cancelling) {
        CancelRecordDialog(dose, onDismiss = { cancelling = false }) {
            cancelling = false
            changedHere[0] = true
            onUnmark()
        }
    }
}

/**
 * 먹음 체크 버튼. 체크하면 동그라미가 톡 튀며 차오르고, 체크 표시가 그려지고, 작은 알갱이가 퍼진다.
 * 모두 프레임 시각 기반이라 애니메이터 배율이 0이어도 그대로 보인다.
 */
@Composable
fun CheckButton(taken: Boolean, color: Color, onClick: (() -> Unit)?, size: Dp = if (LocalBigText.current) 64.dp else 52.dp) {
    val p = pal()
    val fill = remember { mutableFloatStateOf(if (taken) 1f else 0f) }
    val burst = remember { mutableFloatStateOf(-1f) }
    val last = remember { booleanArrayOf(taken) }
    LaunchedEffect(taken) {
        if (last[0] == taken) {
            fill.floatValue = if (taken) 1f else 0f
            return@LaunchedEffect
        }
        last[0] = taken
        if (taken) {
            launch {
                frameProgress(AnimConfig.BURST_MS) { burst.floatValue = it }
                burst.floatValue = -1f
            }
            frameProgress(AnimConfig.CHECK_MS) { fill.floatValue = it }
        } else {
            burst.floatValue = -1f
            val from = fill.floatValue
            frameProgress(AnimConfig.UNCHECK_MS) { fill.floatValue = from * (1f - it) }
        }
    }
    val checkPath = remember { Path() }
    val seg = remember { Path() }
    Box(
        Modifier
            .size(size + 20.dp)
            .clip(RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            // 줄(DoseRow)이 약 이름·상태와 '먹었음' 동작을 한 번에 읽어 주므로 버튼은 따로 읽지 않는다
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size + 20.dp)) {
            val c = center
            val r = size.toPx() / 2f
            val f = fill.floatValue
            // 바탕 고리
            drawCircle(p.line, r - 1.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            // 퍼지는 알갱이와 고리
            val b = burst.floatValue
            if (b in 0f..1f) {
                val e = easeOutCubic(b)
                drawCircle(color.copy(alpha = 0.35f * (1f - b)), r * (1f + 0.45f * e), c, style = Stroke(2.dp.toPx() * (1f - b) + 0.5f))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val dist = r * (1.05f + 0.55f * e)
                    val dot = 3.2.dp.toPx() * (1f - b * 0.8f)
                    drawCircle(
                        color.copy(alpha = 1f - b),
                        dot,
                        Offset(c.x + (cos(a) * dist).toFloat(), c.y + (sin(a) * dist).toFloat()),
                    )
                }
            }
            if (f > 0f) {
                val grow = (f / 0.55f).coerceAtMost(1f)
                val s = easeOutBack(grow, 2.2f)
                drawCircle(color, (r * s).coerceAtLeast(0f), c)
                // 체크 표시는 동그라미가 반쯤 찼을 때부터 그려진다
                val drawT = ((f - 0.3f) / 0.7f).coerceIn(0f, 1f)
                if (drawT > 0f) {
                    checkPath.reset()
                    checkPath.moveTo(c.x - r * 0.38f, c.y + r * 0.02f)
                    checkPath.lineTo(c.x - r * 0.1f, c.y + r * 0.3f)
                    checkPath.lineTo(c.x + r * 0.4f, c.y - r * 0.26f)
                    val pm = PathMeasure()
                    pm.setPath(checkPath, false)
                    seg.reset()
                    pm.getSegment(0f, pm.length * easeOutCubic(drawT), seg, true)
                    drawPath(seg, p.paper, style = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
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

@Composable
private fun PermissionBanner(onOpenSettings: () -> Unit) {
    val perm = rememberPermState()
    var hidden by rememberSaveable { mutableStateOf(false) }
    if (hidden || (perm.notifications && perm.exact)) return
    val p = pal()
    val ctx = LocalContext.current
    val request = rememberNotificationRequester()
    Column(
        Modifier
            .padding(horizontal = ScreenPad)
            .padding(bottom = 16.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Look.cardRadius(look())))
            .background(if (look() == AppStyle.BOLD) p.paper2 else p.surface)
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Bell, null, tint = p.accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (!perm.notifications) "복용 시간 알림이 꺼져 있어요" else "알림이 몇 분 늦을 수 있어요",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (!perm.notifications) "알림을 허용하면 정해 둔 시각에 누가 무엇을 먹을 차례인지 알려 드리고, 알림에서 바로 '먹었음'을 누를 수 있어요."
            else "정해 둔 시각에 딱 맞춰 알리려면 '알람 및 리마인더' 허용이 필요해요.",
            style = MaterialTheme.typography.bodyMedium, color = p.ink2,
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(
                if (!perm.notifications) "알림 허용" else "허용하러 가기",
                { if (!perm.notifications) request() else openExactAlarmSettings(ctx) },
            )
            Spacer(Modifier.width(8.dp))
            TextAction("나중에", { hidden = true })
        }
    }
}
