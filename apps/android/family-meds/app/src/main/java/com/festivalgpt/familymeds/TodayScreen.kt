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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
        byMember.forEach { (member, list) ->
            item(key = "h-${member.id}") { MemberHeader(member, list) }
            if (list.isEmpty()) {
                item(key = "e-${member.id}") {
                    Text(
                        "오늘은 챙길 게 없어요",
                        style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                        modifier = Modifier.padding(start = ScreenPad + 52.dp, bottom = 8.dp),
                    )
                }
            }
            list.forEach { dose ->
                item(key = dose.key) {
                    val checker = dose.takenBy?.let { id -> data.members.firstOrNull { it.id == id } }
                    DoseRow(dose, checker, showChecker = data.family != null) { vm.toggle(dose, today) }
                }
            }
            item(key = "s-${member.id}") { Spacer(Modifier.height(20.dp)) }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (sharing) ShareDialog(data, today) { sharing = false }
}

@Composable
private fun Welcome(onAdd: () -> Unit, onSample: () -> Unit) {
    val p = pal()
    Column(Modifier.padding(horizontal = ScreenPad, vertical = 12.dp)) {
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
        SecondaryButton("예시 가족으로 둘러보기", onSample, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        Text(
            "예시 가족에는 지난 3주 기록이 들어 있어요. 가족 화면에서 언제든 고치거나 지울 수 있어요.",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
        )
    }
}

/** 맨 위 한 줄 요약: 얼굴 둘레에 진행 고리 + "엄마 2/3" */
@Composable
private fun SummaryStrip(data: AppData, today: LocalDate, byMember: Map<Member, List<Dose>>) {
    val p = pal()
    val all = byMember.values.flatten()
    val total = all.size
    val taken = all.count { it.taken }
    Column(Modifier.padding(bottom = 12.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ScreenPad),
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
                                p.member(m.color), -90f, 360f * ring, false, Offset(inset, inset),
                                Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round),
                            )
                        }
                        Avatar(m, 46.dp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(m.name, style = MaterialTheme.typography.labelMedium, color = p.ink2, maxLines = 1)
                    Text(
                        if (n == 0) "-" else "$t/$n",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (n > 0 && t == n) p.accent else p.ink,
                    )
                }
            }
        }
        if (total > 0) {
            Spacer(Modifier.height(12.dp))
            val left = total - taken
            Text(
                if (left == 0) "오늘 우리 가족 모두 다 챙겼어요" else "가족 전체 $taken/$total · 아직 ${left}개 남았어요",
                style = MaterialTheme.typography.bodyMedium,
                color = if (left == 0) p.accent else p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad),
            )
        }
    }
}

@Composable
private fun MemberHeader(member: Member, list: List<Dose>) {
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

    Column(Modifier.padding(horizontal = ScreenPad)) {
        Rule()
        Row(
            Modifier.padding(top = 16.dp, bottom = 10.dp),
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
                        .clip(RoundedCornerShape(20.dp))
                        .background(p.accentSoft)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Check, null, tint = p.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("다 챙겼어요", style = MaterialTheme.typography.labelLarge, color = p.accent)
                }
            } else if (n > 0) {
                Text("$t/$n", style = MaterialTheme.typography.titleMedium, color = p.ink2)
            }
        }
        if (n > 0) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(p.paper3)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(bar.coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(p.member(member.color))
                )
            }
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
            .clip(RoundedCornerShape(14.dp))
            .background(p.paper2)
            .padding(16.dp)
    ) {
        Text("이 휴대폰은 누구 것인가요?", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text("고르면 체크할 때 누가 체크했는지 가족에게 보여요.", style = MaterialTheme.typography.bodyMedium, color = p.ink2)
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            data.members.forEach { m -> Chip(m.name, false, { vm.setMe(m.id) }, color = p.member(m.color)) }
        }
    }
}

/** "엄마가 체크 · 오전 8:12" */
fun checkerLabel(dose: Dose, checker: Member?): String? {
    val at = dose.takenAt ?: return null
    val t = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    val clock = formatClock(t.hour * 60 + t.minute)
    return when {
        checker == null -> null
        checker.id == dose.member.id -> "직접 체크 · $clock"
        else -> "${checker.name}${josaIGa(checker.name)} 체크 · $clock"
    }
}

/** 받침 있으면 '이', 없으면 '가' */
fun josaIGa(word: String): String {
    val c = word.lastOrNull() ?: return "가"
    if (c !in '가'..'힣') return "가"
    return if ((c - '가') % 28 != 0) "이" else "가"
}

@Composable
private fun DoseRow(dose: Dose, checker: Member?, showChecker: Boolean, onToggle: () -> Unit) {
    val p = pal()
    val view = LocalView.current
    // 이 휴대폰에서 누른 것인지 기억: 아니면 다른 가족이 체크한 것 → 줄 전체가 은은하게 빛나는 연출
    val tappedHere = remember { booleanArrayOf(false) }
    val lastTaken = remember { booleanArrayOf(dose.taken) }
    val glow = remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(dose.taken) {
        if (lastTaken[0] == dose.taken) return@LaunchedEffect
        lastTaken[0] = dose.taken
        val remote = !tappedHere[0]
        tappedHere[0] = false
        if (dose.taken && remote) {
            frameProgress(AnimConfig.REMOTE_MS) { glow.floatValue = it }
            glow.floatValue = -1f
        }
    }
    val clickToggle = {
        tappedHere[0] = true
        if (!dose.taken) view.confirmHaptic()
        onToggle()
    }
    val g = glow.floatValue
    val glowAlpha = if (g in 0f..1f) remoteGlow(g) else 0f
    Row(
        Modifier
            .fillMaxWidth()
            .background(p.member(dose.member.color).copy(alpha = 0.22f * glowAlpha))
            .heightIn(min = 72.dp)
            .clickable(role = Role.Checkbox, onClick = clickToggle)
            .semantics(mergeDescendants = true) {
                stateDescription = if (dose.taken) "먹음" else "아직"
            }
            .padding(start = ScreenPad, end = ScreenPad - 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(if (LocalBigText.current) 84.dp else 64.dp)) {
            val slot = dose.time.slot
            Text(
                slot?.label ?: formatClock(dose.minute).substringBefore(' '),
                style = MaterialTheme.typography.labelLarge, color = p.ink2, maxLines = 1,
            )
            Text(
                formatClock(dose.minute).substringAfter(' '),
                style = MaterialTheme.typography.bodySmall, color = p.ink3, maxLines = 1,
            )
        }
        Column(
            Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
        ) {
            Text(
                dose.med.name,
                style = MaterialTheme.typography.titleMedium,
                color = if (dose.taken) p.ink3 else p.ink,
                textDecoration = if (dose.taken) TextDecoration.LineThrough else null,
            )
            val sub = listOf(dose.med.amount, dose.med.memo).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = p.ink3)
            val who = if (showChecker && dose.taken) checkerLabel(dose, checker) else null
            if (who != null && checker != null) {
                // 다른 가족이 체크한 순간에는 이름표가 살짝 밀려 들어온다
                val slide = if (g in 0f..1f) 1f - easeOutCubic((g / 0.4f).coerceAtMost(1f)) else 0f
                Row(
                    Modifier
                        .padding(top = 4.dp)
                        .graphicsLayer { translationX = -24.dp.toPx() * slide; alpha = 1f - slide },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Avatar(checker, 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        who,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (checker.id != dose.member.id) p.member(checker.color) else p.ink3,
                    )
                }
            }
        }
        CheckButton(dose.taken, p.member(dose.member.color), clickToggle)
    }
}

/**
 * 먹음 체크 버튼. 체크하면 동그라미가 톡 튀며 차오르고, 체크 표시가 그려지고, 작은 알갱이가 퍼진다.
 * 모두 프레임 시각 기반이라 애니메이터 배율이 0이어도 그대로 보인다.
 */
@Composable
fun CheckButton(taken: Boolean, color: Color, onClick: () -> Unit, size: Dp = if (LocalBigText.current) 64.dp else 52.dp) {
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
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { contentDescription = if (taken) "먹음, 눌러서 취소" else "먹었으면 누르기" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size + 20.dp)) {
            val c = center
            val r = size.toPx() / 2f
            val f = fill.floatValue
            // 바탕 고리
            drawCircle(p.rule, r - 1.dp.toPx(), c, style = Stroke(2.dp.toPx()))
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
            .clip(RoundedCornerShape(14.dp))
            .background(p.paper2)
            .padding(16.dp)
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
            Text(
                "나중에",
                style = MaterialTheme.typography.labelLarge, color = p.ink3,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { hidden = true }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            )
        }
    }
}
