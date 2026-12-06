package com.festivalgpt.familymeds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HistoryScreen(vm: AppViewModel, data: AppData, onAddMeds: () -> Unit = {}) {
    val today by vm.today.collectAsState()
    val p = pal()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    if (filter != null && data.members.none { it.id == filter }) filter = null
    var monthIndex by rememberSaveable { mutableLongStateOf(YearMonth.from(today).let { it.year * 12L + it.monthValue - 1 }) }
    val month = YearMonth.of((monthIndex / 12).toInt(), (monthIndex % 12).toInt() + 1)
    var selected by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }

    val firstMed = data.meds.filter { filter == null || it.memberId == filter }.minOfOrNull { it.startDay }
    val firstDrink = data.drinks.values.filter { filter == null || it.memberId == filter }.minOfOrNull { it.day }
    val earliest = listOfNotNull(firstMed, firstDrink).minOrNull()
        ?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } ?: YearMonth.from(today)
    val thisMonth = YearMonth.from(today)
    val progress = Schedule.monthProgress(data, month, today, filter)
    val streak = Schedule.streak(data, today, filter)
    val monthDays = progress.values.filter { it.total > 0 }
    val monthRate = if (monthDays.isEmpty()) null else monthDays.sumOf { it.taken }.toFloat() / monthDays.sumOf { it.total }

    val firstDay = earliest.atDay(1)
    // (round3 P3-2) 달을 바꾸면 그 달 안의 같은 날(없으면 말일, 오늘 뒤·첫날 앞이면 그 끝)을 함께 고른다
    val goMonth = { delta: Int ->
        monthIndex += delta
        val m = YearMonth.of((monthIndex / 12).toInt(), (monthIndex % 12).toInt() + 1)
        selected = dayInMonth(LocalDate.ofEpochDay(selected), m, today, firstDay).toEpochDay()
    }

    TabPage(title = "기록", sub = "날마다 얼마나 챙겼는지 봐요") {
        // (round3 P2-2) 가족 기록을 처음 받기 전에는 '기록 없음'·'약 등록' 대신 받는 상태를
        if (data.family?.loaded == false) {
            item(key = "loading") { FamilyLoading(vm, data) }
            return@TabPage
        }
        if (data.members.isEmpty() || (data.meds.isEmpty() && data.drinks.isEmpty())) {
            item(key = "empty") {
                EmptyState(
                    AppIcons.Calendar, "아직 기록이 없어요",
                    "가족과 약을 등록하고 '먹었음'을 누르면 여기에 날마다 쌓여요.",
                    action = "약 등록하러 가기", onAction = onAddMeds,
                )
            }
            return@TabPage
        }
        item(key = "filter") {
            if (data.members.size > 1) {
                Row(
                    Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = ScreenPad),
                    horizontalArrangement = Arrangement.spacedBy(Space.s),
                ) {
                    Chip("가족 전체", filter == null, { filter = null })
                    data.members.forEach { m ->
                        Chip(m.name, filter == m.id, { filter = m.id }, color = p.member(m.color))
                    }
                }
                Spacer(Modifier.height(Space.l))
            }
        }
        item(key = "stats") {
            // 요약 숫자 두 개: 카드 안 두 칸
            StyleCard {
                val streakBlock: @Composable (Modifier) -> Unit = { m ->
                    Column(m.semantics(mergeDescendants = true) {}) {
                        Text("연속으로 다 챙긴 날", style = MaterialTheme.typography.labelLarge, color = p.ink3)
                        Spacer(Modifier.height(Space.xs))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.Flame, null, tint = if (streak > 0) p.accent else p.ink4, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(Space.xs))
                            Text("${streak}일", style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                }
                val rateBlock: @Composable (Modifier) -> Unit = { m ->
                    Column(m.semantics(mergeDescendants = true) {}) {
                        Text("${month.monthValue}월에 챙긴 비율", style = MaterialTheme.typography.labelLarge, color = p.ink3)
                        Spacer(Modifier.height(Space.xs))
                        Text(monthRate?.let { "${(it * 100).toInt()}%" } ?: "-", style = MaterialTheme.typography.headlineMedium)
                    }
                }
                // 큰 글자에서는 두 숫자를 위아래로
                if (LocalBigText.current) {
                    streakBlock(Modifier)
                    Spacer(Modifier.height(Space.l))
                    rateBlock(Modifier)
                } else {
                    Row(verticalAlignment = Alignment.Top) {
                        streakBlock(Modifier.weight(1f))
                        rateBlock(Modifier.weight(1f))
                    }
                }
            }
            Text(
                "연속 날수는 챙길 게 없는 날을 빼고 세요.",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.s),
            )
        }
        item(key = "calendar") {
            Spacer(Modifier.height(Space.s))
            StyleCard(inner = false) {
                // 달 이동
                Row(
                    Modifier.padding(horizontal = Space.xs, vertical = Space.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val canPrev = month > earliest
                    val canNext = month < thisMonth
                    IconAction(AppIcons.ChevronLeft, "이전 달", { if (canPrev) goMonth(-1) }, enabled = canPrev)
                    Text(
                        "${month.year}년 ${month.monthValue}월",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    IconAction(AppIcons.ChevronRight, "다음 달", { if (canNext) goMonth(1) }, enabled = canNext)
                }
                MonthGrid(month, today, progress, LocalDate.ofEpochDay(selected)) { selected = it.toEpochDay() }
                Row(
                    Modifier.padding(horizontal = Space.l, vertical = Space.m),
                    horizontalArrangement = Arrangement.spacedBy(Space.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Legend(1f, "다 먹음"); Legend(0.5f, "일부"); Legend(0f, "못 먹음")
                }
            }
        }
        item(key = "day-chart") {
            val date = LocalDate.ofEpochDay(selected)
            Spacer(Modifier.height(Space.l))
            DailyEventChart(DrinkStats.events(data, date, filter), date, today)
        }
        item(key = "day") {
            DayDetail(vm, data, LocalDate.ofEpochDay(selected), filter, today, firstDay) { d ->
                selected = d.toEpochDay()
                monthIndex = d.year * 12L + d.monthValue - 1
            }
        }
        // (v0.9.3) 물·음료 그래프: 이 사람(또는 가족 전체)의 기록이 하나라도 있을 때만
        if (data.drinks.values.any { filter == null || it.memberId == filter }) item(key = "drink-chart") {
            WeeklyDrinkChart(data, data.members.firstOrNull { it.id == filter }, today)
        }
        item(key = "end") { Spacer(Modifier.height(Space.xxxl)) }
    }
}

@Composable
private fun Legend(rate: Float, label: String) {
    val p = pal()
    Row(verticalAlignment = Alignment.CenterVertically) {
        DayMark(rate, Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = p.ink3)
    }
}

/** 하루 표시: 다 먹으면 꽉 찬 원, 일부면 비율만큼 호, 하나도 못 먹으면 빈 고리 */
@Composable
private fun DayMark(rate: Float, modifier: Modifier) {
    val p = pal()
    Canvas(modifier) {
        val sw = (size.minDimension * 0.12f).coerceAtLeast(2f)
        val inset = sw / 2
        val arcSize = Size(size.width - sw, size.height - sw)
        when {
            rate >= 1f -> drawCircle(p.accent)
            else -> {
                drawArc(p.paper3, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
                if (rate > 0f) drawArc(p.accent, -90f, 360f * rate, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, today: LocalDate, progress: Map<LocalDate, Progress>, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    val p = pal()
    val heads = listOf("일", "월", "화", "수", "목", "금", "토")
    // (round2) 날짜 한 칸 = 누르는 영역 전체(안쪽 여백으로 줄이지 않음), 높이 48dp 이상.
    // 폭이 모자라면(360dp 기기) 바깥 여백을 0으로 해 칸을 최대한 넓힌다. 그래도 좁으면 아래 상세의 '이전 날/다음 날'로 옮겨 다닐 수 있다.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val side = if (maxWidth - 24.dp >= 48.dp * 7) 12.dp else 0.dp
        val cellH = maxOf((maxWidth - side * 2) / 7, 48.dp)
        Column(Modifier.padding(horizontal = side)) {
            Row(Modifier.clearAndSetSemantics {}) {
                heads.forEach { h ->
                    Text(
                        h, style = MaterialTheme.typography.labelMedium, color = p.ink3,
                        textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            val first = month.atDay(1)
            val lead = if (first.dayOfWeek == DayOfWeek.SUNDAY) 0 else first.dayOfWeek.value
            val cells = lead + month.lengthOfMonth()
            val rows = (cells + 6) / 7
            for (r in 0 until rows) {
                Row {
                    for (col in 0 until 7) {
                        val idx = r * 7 + col - lead + 1
                        Box(Modifier.weight(1f).height(cellH), contentAlignment = Alignment.Center) {
                            if (idx in 1..month.lengthOfMonth()) {
                                val d = month.atDay(idx)
                                DayCell(d, progress[d], d == today, d == selected, d.isAfter(today)) { onPick(d) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** (round2) 날짜 칸 낭독: "12월 6일 일요일, 오늘, 선택됨, 5개 중 2개 먹음" */
fun dayCellLabel(d: LocalDate, pr: Progress?, isToday: Boolean, isSelected: Boolean, future: Boolean): String {
    val parts = mutableListOf(dateTitle(d))
    if (isToday) parts += "오늘"
    if (isSelected) parts += "선택됨"
    parts += when {
        future -> "아직 오지 않은 날"
        pr == null || pr.total == 0 -> "챙길 것 없음"
        else -> "${pr.total}개 중 ${pr.taken}개 먹음"
    }
    return parts.joinToString(", ")
}

@Composable
private fun DayCell(d: LocalDate, pr: Progress?, isToday: Boolean, isSelected: Boolean, future: Boolean, onClick: () -> Unit) {
    val p = pal()
    val rate = pr?.takeIf { it.total > 0 }?.rate
    val desc = dayCellLabel(d, pr, isToday, isSelected, future)
    // 누르는 영역은 칸 전체(사각), 원·테두리는 그 안쪽에 그린다
    Box(
        Modifier
            .fillMaxSize()
            .clickable(enabled = !future, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = desc
                if (!future) onClick(label = "이 날 기록 보기") { onClick(); true } else disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .padding(3.dp)
                .fillMaxSize()
                .clip(CircleShape)
                .then(if (isSelected) Modifier.border(2.dp, p.ink, CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            if (rate != null) DayMark(rate, Modifier.fillMaxSize().padding(5.dp))
            Text(
                "${d.dayOfMonth}",
                style = if (isToday) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                color = when {
                    future -> p.ink4
                    rate != null && rate >= 1f -> p.onAccent
                    rate == null -> p.ink3
                    else -> p.ink
                },
            )
            if (isToday) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(p.ink)
                )
            }
        }
    }
}

/** 고른 날의 상세. 지난 날도 깜빡한 체크를 고칠 수 있다. */
@Composable
private fun DayDetail(
    vm: AppViewModel, data: AppData, date: LocalDate, filter: String?, today: LocalDate,
    firstDay: LocalDate, onPick: (LocalDate) -> Unit,
) {
    val p = pal()
    var backfillKey by rememberSaveable { mutableStateOf<String?>(null) }
    val doses = Schedule.dosesOn(data, date, filter)
    val drinks = data.drinks.values.filter { it.day == date.toEpochDay() && (filter == null || it.memberId == filter) }
        .sortedBy { it.at }
    Column(Modifier.padding(top = Space.xxl)) {
        // (round2) 날짜 칸이 좁은 화면에서도 48dp 버튼으로 하루씩 옮겨 다닐 수 있게
        Row(Modifier.padding(start = ScreenPad, end = Space.xs), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dateTitle(date), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                if (doses.isNotEmpty()) {
                    Text("${doses.size}개 중 ${doses.count { it.taken }}개 먹음", style = MaterialTheme.typography.bodyMedium, color = p.ink2)
                }
            }
            IconAction(AppIcons.ChevronLeft, "이전 날", { onPick(date.minusDays(1)) }, enabled = date.isAfter(firstDay))
            IconAction(AppIcons.ChevronRight, "다음 날", { onPick(date.plusDays(1)) }, enabled = date.isBefore(today))
        }
        if (drinks.isNotEmpty()) DrinkHistory(vm, data.members, drinks)
        if (doses.isEmpty()) {
            if (drinks.isNotEmpty()) return@Column
            Text(
                "이 날은 챙길 게 없었어요.",
                style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
            )
            return@Column
        }
        if (date.isBefore(today) && doses.any { !it.taken }) {
            Text(
                "지난 복약은 '먹었음'을 누르고 실제로 먹은 시각을 골라 기록할 수 있어요.",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.xs),
            )
        }
        Spacer(Modifier.height(Space.s))
        val st = look()
        val hPad = if (st == AppStyle.BOLD) 0.dp else Look.cardPad(st)
        StyleCard(inner = false) {
            doses.forEachIndexed { i, d ->
                if (i > 0) RowDivider(hPad)
                val recorder = d.takenBy?.takeIf { data.family != null }?.let { id -> data.members.firstOrNull { it.id == id } }
                DoseRow(
                    d, date, today, recorder,
                    onMark = { if (date.isBefore(today)) backfillKey = d.key else vm.markTaken(d, date) },
                    onSetTime = { vm.setTakenAt(d, it) },
                    onUnmark = { vm.unmark(d) },
                    showMember = true,
                    hPad = hPad,
                )
            }
        }
    }
    doses.firstOrNull { it.key == backfillKey && !it.taken }?.let { dose ->
        TimePickDialog(null, "실제로 먹은 시각", { backfillKey = null },
            sub = "${dateTitle(date)} · ${dose.member.name} · ${dose.med.name}") { minute ->
            backfillKey = null
            editedTakenAt(date, minute, System.currentTimeMillis())?.let { vm.markTaken(dose, date, it) }
        }
    }
}

/** (round3 P3-2) 달을 바꿀 때 고를 날: 같은 날짜(그 달에 없으면 말일)를 [firstDay]~[today] 안으로 */
fun dayInMonth(selected: LocalDate, month: YearMonth, today: LocalDate, firstDay: LocalDate): LocalDate {
    val d = month.atDay(minOf(selected.dayOfMonth, month.lengthOfMonth()))
    return when {
        d.isAfter(today) -> today
        d.isBefore(firstDay) -> firstDay
        else -> d
    }
}
