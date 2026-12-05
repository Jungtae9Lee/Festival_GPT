package com.festivalgpt.familymeds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun HistoryScreen(vm: AppViewModel, data: AppData) {
    val today by vm.today.collectAsState()
    val p = pal()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    if (filter != null && data.members.none { it.id == filter }) filter = null
    var monthIndex by rememberSaveable { mutableLongStateOf(YearMonth.from(today).let { it.year * 12L + it.monthValue - 1 }) }
    val month = YearMonth.of((monthIndex / 12).toInt(), (monthIndex % 12).toInt() + 1)
    var selected by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }

    val earliest = data.meds.filter { filter == null || it.memberId == filter }.minOfOrNull { it.startDay }
        ?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } ?: YearMonth.from(today)
    val thisMonth = YearMonth.from(today)
    val progress = Schedule.monthProgress(data, month, today, filter)
    val streak = Schedule.streak(data, today, filter)
    val monthDays = progress.values.filter { it.total > 0 }
    val monthRate = if (monthDays.isEmpty()) null else monthDays.sumOf { it.taken }.toFloat() / monthDays.sumOf { it.total }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        ScreenTitle("기록", sub = "날마다 얼마나 챙겼는지")
        if (data.members.isEmpty()) {
            Text(
                "가족과 약을 등록하면 여기에 날짜별 기록이 쌓여요.",
                style = MaterialTheme.typography.bodyLarge, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad),
            )
            return@Column
        }
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ScreenPad),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip("가족 전체", filter == null, { filter = null })
            data.members.forEach { m ->
                Chip(m.name, filter == m.id, { filter = m.id }, color = p.member(m.color))
            }
        }
        Spacer(Modifier.height(20.dp))
        // 요약 숫자 두 개
        Row(Modifier.padding(horizontal = ScreenPad), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("연속 복용", style = MaterialTheme.typography.labelLarge, color = p.ink3)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(AppIcons.Flame, null, tint = if (streak > 0) p.accent else p.ink3, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("${streak}일", style = MaterialTheme.typography.displaySmall)
                }
            }
            Column(Modifier.weight(1f)) {
                Text("${month.monthValue}월 달성률", style = MaterialTheme.typography.labelLarge, color = p.ink3)
                Text(
                    monthRate?.let { "${(it * 100).toInt()}%" } ?: "-",
                    style = MaterialTheme.typography.displaySmall,
                )
            }
        }
        Text(
            "먹을 것을 다 먹은 날이 이어진 날수예요. 챙길 게 없는 날은 건너뛰어요.",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad, vertical = 6.dp),
        )
        Spacer(Modifier.height(12.dp))
        Rule(Modifier.padding(horizontal = ScreenPad))
        // 달 이동
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val canPrev = month > earliest
            val canNext = month < thisMonth
            IconAction(AppIcons.ChevronLeft, "이전 달", { if (canPrev) monthIndex-- }, tint = if (canPrev) p.ink else p.paper3)
            Text(
                "${month.year}년 ${month.monthValue}월",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconAction(AppIcons.ChevronRight, "다음 달", { if (canNext) monthIndex++ }, tint = if (canNext) p.ink else p.paper3)
        }
        MonthGrid(month, today, progress, LocalDate.ofEpochDay(selected)) { selected = it.toEpochDay() }
        Row(
            Modifier.padding(horizontal = ScreenPad, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Legend(1f, "다 먹음"); Legend(0.5f, "일부"); Legend(0f, "못 먹음")
        }
        Spacer(Modifier.height(8.dp))
        Rule(Modifier.padding(horizontal = ScreenPad))
        DayDetail(vm, data, LocalDate.ofEpochDay(selected), filter)
        Spacer(Modifier.height(32.dp))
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
    Column(Modifier.padding(horizontal = 12.dp)) {
        Row {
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
                    Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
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

@Composable
private fun DayCell(d: LocalDate, pr: Progress?, isToday: Boolean, isSelected: Boolean, future: Boolean, onClick: () -> Unit) {
    val p = pal()
    val rate = pr?.takeIf { it.total > 0 }?.rate
    val desc = when {
        future -> "${d.dayOfMonth}일"
        rate == null -> "${d.dayOfMonth}일, 챙길 것 없음"
        else -> "${d.dayOfMonth}일, ${pr.taken}/${pr.total}"
    }
    Box(
        Modifier
            .padding(3.dp)
            .fillMaxSize()
            .clip(CircleShape)
            .then(if (isSelected) Modifier.border(2.dp, p.ink, CircleShape) else Modifier)
            .clickable(enabled = !future, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
        if (rate != null) DayMark(rate, Modifier.fillMaxSize().padding(5.dp))
        Text(
            "${d.dayOfMonth}",
            style = if (isToday) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = when {
                future -> p.paper3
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

/** 고른 날의 상세. 지난 날도 깜빡한 체크를 고칠 수 있다. */
@Composable
private fun DayDetail(vm: AppViewModel, data: AppData, date: LocalDate, filter: String?) {
    val p = pal()
    val doses = Schedule.dosesOn(data, date, filter)
    Column(Modifier.padding(top = 16.dp)) {
        Row(Modifier.padding(horizontal = ScreenPad), verticalAlignment = Alignment.CenterVertically) {
            Text(dateTitle(date), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (doses.isNotEmpty()) {
                Text("${doses.count { it.taken }}/${doses.size}", style = MaterialTheme.typography.titleMedium, color = p.ink2)
            }
        }
        if (doses.isEmpty()) {
            Text(
                "이 날은 챙길 게 없었어요.",
                style = MaterialTheme.typography.bodyMedium, color = p.ink3,
                modifier = Modifier.padding(horizontal = ScreenPad, vertical = 8.dp),
            )
            return@Column
        }
        Text(
            "깜빡하고 체크를 못 했다면 여기서 고칠 수 있어요.",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad, vertical = 4.dp),
        )
        doses.forEach { d ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(role = Role.Checkbox) { vm.toggle(d, date) }
                    .padding(start = ScreenPad, end = ScreenPad - 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(d.member, 32.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.med.name, style = MaterialTheme.typography.titleMedium, color = if (d.taken) p.ink else p.ink2)
                    Text("${d.member.name} · ${d.time.label()}", style = MaterialTheme.typography.bodySmall, color = p.ink3)
                }
                CheckButton(d.taken, p.member(d.member.color), { vm.toggle(d, date) }, size = 40.dp)
            }
        }
    }
}
