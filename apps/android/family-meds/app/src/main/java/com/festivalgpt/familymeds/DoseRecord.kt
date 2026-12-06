package com.festivalgpt.familymeds

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.lerp as dpLerp
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/*
 * (v0.4) 복용 기록 표시와 고치기. v0.9에서 모양·흐름을 다듬었다.
 *  - '먹었음'은 한 번 눌러 바로 기록(시각 선택 없음) + 실행 취소 스낵바.
 *  - 기록한 줄: '복약 완료 · 오후 9:36 · 아들이 기록' 한 줄(v0.9.10). 작은 '수정' · '취소'는 '✓ 먹었음' 버튼 곁에(v0.9.9).
 *  - 시간 수정은 바텀시트(날짜는 어제·오늘 같은 버튼으로, 시각은 시계), 기록 취소는 바로 지우고 '되돌리기'.
 */

/** "예정 오후 6:30" (시간대면 "아침 · 예정 오전 8:00") */
fun plannedLabel(dose: Dose): String {
    val clock = "예정 ${formatClock(dose.minute)}"
    return dose.time.slot?.let { "${it.label} · $clock" } ?: clock
}

/** (v0.9) 약 줄 한 줄 설명: "아침 오전 9:00 · 1알 · 식후" (기록 탭이면 앞에 사람 이름) */
fun doseMeta(dose: Dose, showMember: Boolean = false): String = listOfNotNull(
    dose.member.name.takeIf { showMember },
    dose.time.slot?.let { "${it.label} ${formatClock(dose.minute)}" } ?: formatClock(dose.minute),
    dose.med.amount.ifBlank { null },
    dose.med.memo.ifBlank { null },
).joinToString(" · ")

/** "복약 오후 9:36". 복용 날짜와 다른 날이면 "복약 12월 7일 오전 0:20". */
fun takenLabel(takenAt: Long, doseDay: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    return "복약 " + historyTimeLabel(historyTime(takenAt, zone), doseDay)
}

/** (round2) 기록 줄 상태 한 덩어리: "복약 완료 · 오후 9:36" (다른 날이면 "복약 완료 · 12월 7일 오전 0:20") */
fun takenSummary(takenAt: Long, doseDay: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String =
    "복약 완료 · " + takenLabel(takenAt, doseDay, zone).removePrefix("복약 ")

/**
 * (v0.9.11) 기록한 사람 읽기 이름: "정태가 기록". 본인이 누른 것도 그 사람 이름으로("로운이 기록").
 * 화면에는 아바타 + 이름만 보인다. 누가 눌렀는지 모르면 null(로컬 모드).
 */
fun recorderLabel(recorder: Member?): String? = recorder?.let { "${it.name}${josaIGa(it.name)} 기록" }

/** 시간 수정에서 고를 수 있는 날: 복용 날 하루 전 ~ 하루 뒤(오늘을 넘지 않음). 규칙은 앞뒤 2일까지 허용. */
fun editableDays(doseDay: LocalDate, today: LocalDate): ClosedRange<LocalDate> {
    val end = minOf(doseDay.plusDays(1), maxOf(today, doseDay))
    return doseDay.minusDays(1)..end
}

/** (v0.9) 날짜 버튼 이름: "오늘", "어제", "그제", 그 밖은 "12월 3일" */
fun dayChoiceLabel(day: LocalDate, today: LocalDate): String = when (today.toEpochDay() - day.toEpochDay()) {
    0L -> "오늘"
    1L -> "어제"
    2L -> "그제"
    -1L -> "내일"
    else -> "${day.monthValue}월 ${day.dayOfMonth}일"
}

/** 고른 날짜·시각 → ms. 지금보다 뒤면 null(아직 오지 않은 시각). */
fun editedTakenAt(day: LocalDate, minute: Int, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
    val ms = LocalDateTime.of(day, java.time.LocalTime.of(minute / 60, minute % 60)).atZone(zone).toInstant().toEpochMilli()
    return if (ms > nowMs + 59_000) null else ms
}

/** (v0.9.9) 복약 기록 작은 버튼의 읽기 이름: 누구의 어떤 약인지 + '시간 수정' / '기록 취소' */
fun doseEditTimeA11y(dose: Dose): String = "${dose.member.name} ${dose.med.name} 복약 시간 수정"
fun doseCancelA11y(dose: Dose): String = "${dose.member.name} ${dose.med.name} 기록 취소"

/** (v0.9.9) 기록한 줄의 작은 '수정' '취소'(물·음료 기록과 같은 모양, 누르는 곳 48dp) */
@Composable
fun DoseRecordActions(dose: Dose, onEditTime: () -> Unit, onCancel: () -> Unit) {
    val p = pal()
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        // (v0.9.10 12→9dp, v0.9.11 9→8dp·사이 4→2dp) 좌우 여백을 줄여 '복약 완료 · 시각 · 기록한 사람'이
        // 기록 탭(왼쪽에 사람 아바타)에서도 같은 줄에 들어갈 자리를 만든다. 누르는 곳 높이 48dp는 그대로.
        RecordAction("수정", p.ink, onEditTime, a11y = doseEditTimeA11y(dose), hPad = 8.dp)
        RecordAction("취소", p.ink2, onCancel, a11y = doseCancelA11y(dose), hPad = 8.dp)
    }
}

/**
 * 기록한 줄 아래: '✓ 복약 완료 · 오후 9:36 · (아바타) 정태' 한 줄(v0.9.11 아바타 + 이름만, 읽기는 '정태가 기록')(넘치면 기록한 사람만 다음 줄, v0.9.10).
 * (v0.9.9) 작은 '수정' '취소'는 따로 한 줄을 차지하지 않는다:
 *  - [actionsHere] true(보통 글자): '복약 완료' 줄 오른쪽 끝 = 위의 '✓ 먹었음' 버튼 바로 아래.
 *  - false(큰 글자): 버튼은 '✓ 먹었음' 버튼 오른쪽에 따로 그린다(DoseRow).
 */
@Composable
fun TakenInfo(
    dose: Dose,
    doseDay: LocalDate,
    recorder: Member?,
    onEditTime: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    actionsHere: Boolean = true,
) {
    val p = pal()
    val at = dose.takenAt ?: return
    val who = recorderLabel(recorder)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // (v0.9.10) 기록한 사람은 '복약 완료 · 오후 2:33' 바로 옆에. 자리가 모자라면 다음 줄로(그때는 '·' 없이).
        TakenLine(Modifier.weight(1f)) {
            // '복약 완료 · 오후 2:33'을 한 덩어리로: 큰 글자에서도 '복약 완료 ·'와 시각이 따로 떨어지지 않게 (round2)
            Row(verticalAlignment = Alignment.Top) {
                Icon(AppIcons.Check, null, tint = p.done, modifier = Modifier.padding(top = 2.dp).size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    takenSummary(at, doseDay),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    color = p.done,
                )
            }
            if (who != null && recorder != null) {
                // 한 줄에 들어가도록 촘촘하게: 구분점 좌우 3dp, 아바타 16dp (v0.9.11 글자는 이름만)
                Text("·", style = MaterialTheme.typography.labelMedium, color = p.ink3, modifier = Modifier.padding(horizontal = 3.dp))
                Row(Modifier.clearAndSetSemantics { contentDescription = who }, verticalAlignment = Alignment.CenterVertically) {
                    Avatar(recorder, 16.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(recorder.name, style = MaterialTheme.typography.labelMedium, color = p.ink2, maxLines = 1, softWrap = false)
                }
            }
        }
        if (actionsHere) {
            // (v0.9.11) 사이 여백 없이(2→0dp): 기록 탭에서도 시각·기록한 사람이 한 줄에 들어가게
            DoseRecordActions(dose, onEditTime, onCancel)
        }
    }
}

/**
 * (v0.9.10) [상태, 구분점, 기록한 사람] 세 칸을 한 줄에. 다 들어가면 세로 가운데로 나란히,
 * 안 들어가면 기록한 사람을 다음 줄 맨 앞으로 내리고 구분점은 그리지 않는다. 칸이 하나면 그대로.
 */
@Composable
private fun TakenLine(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val ps = measurables.map { it.measure(loose) }
        val first = ps[0]
        // weight로 받은 칸을 다 차지해야 가운데로 밀리지 않는다
        fun w(content: Int) = if (constraints.hasBoundedWidth) constraints.maxWidth else content
        if (ps.size < 3) {
            return@Layout layout(w(first.width), first.height) { first.place(0, 0) }
        }
        val (_, dot, who) = ps
        val oneLine = first.width + dot.width + who.width <= constraints.maxWidth
        if (oneLine) {
            val h = maxOf(first.height, dot.height, who.height)
            layout(w(first.width + dot.width + who.width), h) {
                first.place(0, (h - first.height) / 2)
                dot.place(first.width, (h - dot.height) / 2)
                who.place(first.width + dot.width, (h - who.height) / 2)
            }
        } else {
            val gap = 2.dp.roundToPx()
            layout(w(maxOf(first.width, who.width)), first.height + gap + who.height) {
                first.place(0, 0)
                who.place(0, first.height + gap)
            }
        }
    }
}

/** 기록 줄의 작은 버튼(회색 면 32dp, 누르는 곳 48dp). 큰 글씨에서도 줄바꿈되지 않고 늘어난다. */
@Composable
fun RecordAction(text: String, color: Color, onClick: () -> Unit, a11y: String = text, hPad: Dp = Space.m) {
    val p = pal()
    val interaction = remember { MutableInteractionSource() }
    val scale = pressScale(interaction)
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClickLabel = a11y, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            softWrap = false,
            modifier = Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clip(Look.chipShape(look()))
                .background(p.paper2)
                .padding(horizontal = hPad, vertical = 6.dp),
        )
    }
}

/**
 * (v0.9) '먹었음' 버튼. 아직이면 옅은 초록 알약("먹었음"), 누르면 알약이 동그라미로 줄어들며 초록으로 차고
 * 체크가 그려지고 알갱이가 퍼진다. 되돌리면 거꾸로. 모두 프레임 시각 기반이라 애니메이터 배율 0에서도 그대로 보인다.
 * 읽기는 줄(DoseRow)이 한 번에 하므로 버튼은 따로 읽지 않는다.
 */
@Composable
fun MarkButton(
    taken: Boolean,
    onClick: (() -> Unit)?,
    compact: Boolean = false,
    a11y: String = "먹었음으로 기록",
    alignStart: Boolean = false,
    labeled: Boolean = false,
) {
    val p = pal()
    val big = LocalBigText.current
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
            // 퍼지는 알갱이는 큰 움직임: 모션 줄이기면 생략
            if (!ReduceMotion.on) launch {
                kotlinx.coroutines.delay(AnimConfig.CHECK_MS / 3)
                frameProgress(AnimConfig.BURST_MS) { burst.floatValue = it }
                burst.floatValue = -1f
            }
            frameProgress(AnimConfig.CHECK_MS) { fill.floatValue = it }
        } else {
            burst.floatValue = -1f
            val from = fill.floatValue
            frameProgress(AnimConfig.UNCHECK_MS + 100) { fill.floatValue = from * (1f - easeInOutCubic(it)) }
        }
    }
    val h: Dp = when {
        big -> 56.dp
        compact -> 40.dp
        else -> 44.dp
    }
    val pillW: Dp = when {
        big -> 120.dp
        compact -> 84.dp
        else -> 96.dp
    }
    val interaction = remember { MutableInteractionSource() }
    val press = pressScale(interaction, onClick != null)
    val f = fill.floatValue
    // 앞 55%: 알약 → 동그라미(살짝 튀며), 뒤: 체크 그리기
    val shrink = easeInOutCubic((f / 0.55f).coerceIn(0f, 1f))
    val pop = if (f in 0.001f..0.999f && !ReduceMotion.on) 1f + 0.08f * sin((f * Math.PI).toFloat()) else 1f
    val w = dpLerp(pillW, h, shrink)
    val checkPath = remember { Path() }
    val seg = remember { Path() }
    val accent = p.accent
    Box(
        Modifier
            .then(if (labeled) Modifier.widthIn(min = 48.dp) else Modifier.width(pillW))
            .heightIn(min = 48.dp)
            .then(
                // 기록하는 유일한 곳: 누가·무엇·언제가 들어간 이름을 읽어 준다 (round2)
                if (onClick != null) Modifier
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                    .semantics { contentDescription = a11y }
                else Modifier.clearAndSetSemantics {}
            ),
        contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        // 퍼지는 알갱이(동그라미 둘레)
        Canvas(Modifier.size(h).align(if (alignStart) Alignment.CenterStart else Alignment.CenterEnd).clearAndSetSemantics {}) {
            val b = burst.floatValue
            if (b in 0f..1f) {
                val c = center
                val r = size.minDimension / 2f
                val e = easeOutCubic(b)
                drawCircle(accent.copy(alpha = 0.35f * (1f - b)), r * (1f + 0.5f * e), c, style = Stroke(2.dp.toPx() * (1f - b) + 0.5f))
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0 + 22.5)
                    val dist = r * (1.1f + 0.6f * e)
                    drawCircle(
                        accent.copy(alpha = 1f - b), 3.dp.toPx() * (1f - b * 0.8f),
                        Offset(c.x + (cos(a) * dist).toFloat(), c.y + (sin(a) * dist).toFloat()),
                    )
                }
            }
        }
        Box(
            Modifier
                .graphicsLayer { scaleX = press * pop; scaleY = press * pop }
                .then(if (labeled) Modifier.heightIn(min = 48.dp) else Modifier.width(w).height(h))
                // 아직 안 먹은 버튼은 스타일의 버튼 모양(정돈된 칸은 반경 8), 먹으면 공통 동그라미로
                .clip(if (look() == AppStyle.OUTLINED) RoundedCornerShape(dpLerp(8.dp, h / 2, shrink)) else RoundedCornerShape(50))
                .background(lerp(p.accentSoft, p.accent, shrink))
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            val textAlpha = (1f - shrink * 2.5f).coerceIn(0f, 1f)
            if (labeled) {
                val color = androidx.compose.ui.graphics.lerp(p.onSelected, p.onAccent, shrink)
                Row(
                    Modifier.padding(horizontal = Space.s, vertical = Space.xs),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (taken) Icon(AppIcons.Check, null, tint = color, modifier = Modifier.size(16.dp))
                    Text(
                        if (taken) "먹었음" else "먹자",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = color,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            } else if (textAlpha > 0f) {
                Row(
                    Modifier.graphicsLayer { alpha = textAlpha },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(if (big) 20.dp else 16.dp).clip(RoundedCornerShape(50)).background(p.onSelected.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Icon(AppIcons.Check, null, tint = p.onSelected, modifier = Modifier.size(if (big) 14.dp else 12.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "먹었음",
                        style = (if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge).copy(fontWeight = FontWeight.Bold),
                        color = p.onSelected, maxLines = 1, softWrap = false,
                    )
                }
            }
            val onAccent = p.onAccent
            if (!labeled) Canvas(Modifier.size(h)) {
                val drawT = ((f - 0.45f) / 0.55f).coerceIn(0f, 1f)
                if (drawT > 0f) {
                    val c = center
                    val r = size.minDimension / 2f
                    checkPath.reset()
                    checkPath.moveTo(c.x - r * 0.36f, c.y + r * 0.02f)
                    checkPath.lineTo(c.x - r * 0.1f, c.y + r * 0.28f)
                    checkPath.lineTo(c.x + r * 0.38f, c.y - r * 0.24f)
                    val pm = PathMeasure()
                    pm.setPath(checkPath, false)
                    seg.reset()
                    pm.getSegment(0f, pm.length * easeOutCubic(drawT), seg, true)
                    drawPath(seg, onAccent, style = Stroke(r * 0.14f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}

/**
 * (v0.9) 시간 수정 바텀시트: 지금 기록된 복약 시각으로 열고, 날짜는 '어제 · 오늘' 같은 버튼으로(고를 수 있는 날이 최대 3일),
 * 시각은 시계로 고른다. '예정 시각으로' · '지금' 빠른 선택. 아직 오지 않은 시각이면 안에서 바로 알려 준다.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditTakenTimeDialog(dose: Dose, doseDay: LocalDate, today: LocalDate, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    val p = pal()
    val zone = ZoneId.systemDefault()
    val at = dose.takenAt?.let { historyTime(it, zone) }
    val range = editableDays(doseDay, today)
    val days = generateSequence(range.start) { it.plusDays(1) }.takeWhile { it <= range.endInclusive }.toList()
    var day by rememberSaveable { mutableStateOf((at?.toLocalDate() ?: doseDay).coerceIn(range.start, range.endInclusive).toEpochDay()) }
    val time = rememberTimeEntry(at?.let { it.hour * 60 + it.minute })
    val pickDay = LocalDate.ofEpochDay(day)
    // (round3) 숫자 칸이 비었거나 범위를 벗어나면 저장하지 않는다 — 이유는 칸 아래에. 미래 시각이면 저장 버튼 바로 위에.
    val draft = time.result
    val picked = draft.minuteOfDay?.let { editedTakenAt(pickDay, it, System.currentTimeMillis(), zone) }
    fun submit(sheet: SheetScope) { picked?.let { ms -> sheet.close { onSave(ms) } } }

    AppBottomSheet(
        onDismiss = onDismiss,
        title = "복약 시간 수정",
        sub = "${dose.member.name} · ${dose.med.name} · ${plannedLabel(dose)}",
        actions = { sheet ->
            if (draft.valid && picked == null) {
                Text(
                    "아직 오지 않은 시각이에요. 지금보다 앞선 시각을 골라 주세요.",
                    style = MaterialTheme.typography.bodyMedium, color = p.danger,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Space.xxl, vertical = Space.xs)
                        .semantics { error("아직 오지 않은 시각"); liveRegion = LiveRegionMode.Polite },
                )
            }
            SheetActions {
                AppButton("닫기", { sheet.close() }, Modifier.weight(1f), kind = BtnKind.SECONDARY)
                AppButton("저장", { submit(sheet) }, Modifier.weight(2f), enabled = picked != null)
            }
        },
    ) { sheet ->
        Column(Modifier.padding(horizontal = Space.xxl)) {
            if (days.size > 1) {
                Text("날짜", style = MaterialTheme.typography.titleSmall, color = p.ink2)
                Spacer(Modifier.height(Space.s))
                Segmented(
                    options = days.map { dayChoiceLabel(it, today) },
                    selected = days.indexOf(pickDay).coerceAtLeast(0),
                    onSelect = { i -> day = days[i].toEpochDay() },
                )
                Spacer(Modifier.height(Space.l))
            }
            Text("시각", style = MaterialTheme.typography.titleSmall, color = p.ink2)
            Spacer(Modifier.height(Space.s))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                Chip("예정 시각 ${formatClock(dose.minute)}", false, {
                    day = doseDay.toEpochDay(); time.set(dose.minute)
                })
                if (range.contains(today)) {
                    Chip("지금", false, {
                        val n = java.time.LocalTime.now()
                        day = today.toEpochDay(); time.set(n.hour * 60 + n.minute)
                    })
                }
            }
            Spacer(Modifier.height(Space.l))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimeEntryField(time, onDone = { submit(sheet) }) }
        }
    }
}

/** (v0.9) 나란한 선택 버튼(토스 Segmented Control): 회색 바탕 안에서 고른 칸만 흰 면 */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = pal()
    val shape = RoundedCornerShape(Look.inputRadius(look()))
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(p.paper2)
            .selectableGroup()
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape((Look.inputRadius(look()) - 2.dp).coerceAtLeast(2.dp)))
                    .background(if (sel) p.surface else Color.Transparent)
                    .selectable(selected = sel, role = Role.RadioButton) { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                    color = if (sel) p.ink else p.ink3, maxLines = 1,
                )
            }
        }
    }
}
