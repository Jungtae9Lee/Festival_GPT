package com.festivalgpt.familymeds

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/*
 * (v0.4) 복용 기록 표시와 고치기.
 *  - '먹었음'은 한 번 눌러 바로 기록(시각 선택 없음).
 *  - 기록한 행에는 '복약 완료' · '복약 오후 9:36' · '아들이 기록'과 글자 버튼 '시간 수정' · '기록 취소'.
 *  - 시간 수정은 같은 기록의 시각만 바꾸고(Firestore 문서의 at만 update), 기록 취소는 확인 창을 거친다.
 */

/** "예정 오후 6:30" (시간대면 "아침 · 예정 오전 8:00") */
fun plannedLabel(dose: Dose): String {
    val clock = "예정 ${formatClock(dose.minute)}"
    return dose.time.slot?.let { "${it.label} · $clock" } ?: clock
}

/** "복약 오후 9:36". 복용 날짜와 다른 날이면 "복약 12월 7일 오전 0:20". */
fun takenLabel(takenAt: Long, doseDay: LocalDate, zone: ZoneId = ZoneId.systemDefault()): String {
    val t = Instant.ofEpochMilli(takenAt).atZone(zone)
    val clock = formatClock(t.hour * 60 + t.minute)
    val d = t.toLocalDate()
    return if (d == doseDay) "복약 $clock" else "복약 ${d.monthValue}월 ${d.dayOfMonth}일 $clock"
}

/** "아들이 기록", 본인이 누른 것은 "본인이 기록". 누가 눌렀는지 모르면 null(로컬 모드). */
fun recorderLabel(dose: Dose, recorder: Member?): String? = when {
    recorder == null -> null
    recorder.id == dose.member.id -> "본인이 기록"
    else -> "${recorder.name}${josaIGa(recorder.name)} 기록"
}

/** 시간 수정에서 고를 수 있는 날: 복용 날 하루 전 ~ 하루 뒤(오늘을 넘지 않음). 규칙은 앞뒤 2일까지 허용. */
fun editableDays(doseDay: LocalDate, today: LocalDate): ClosedRange<LocalDate> {
    val end = minOf(doseDay.plusDays(1), maxOf(today, doseDay))
    return doseDay.minusDays(1)..end
}

/** 고른 날짜·시각 → ms. 지금보다 뒤면 null(아직 오지 않은 시각). */
fun editedTakenAt(day: LocalDate, minute: Int, nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
    val ms = LocalDateTime.of(day, java.time.LocalTime.of(minute / 60, minute % 60)).atZone(zone).toInstant().toEpochMilli()
    return if (ms > nowMs + 59_000) null else ms
}

/** 기록한 행 아래: 복약 완료 · 복약 시각 · 기록자, 그리고 '시간 수정' '기록 취소' */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TakenInfo(
    dose: Dose,
    doseDay: LocalDate,
    recorder: Member?,
    onEditTime: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = pal()
    val at = dose.takenAt ?: return
    Column(modifier) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.Check, null, tint = p.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text("복약 완료", style = MaterialTheme.typography.labelLarge, color = p.accentText)
            }
            Text(takenLabel(at, doseDay), style = MaterialTheme.typography.labelLarge, color = p.ink)
        }
        val who = recorderLabel(dose, recorder)
        if (who != null && recorder != null) {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(recorder, 22.dp)
                Spacer(Modifier.width(6.dp))
                Text(who, style = MaterialTheme.typography.labelMedium, color = p.ink2)
            }
        }
        // 보조 동작은 글자 버튼. 글자 시작선을 위 줄과 맞추려고 버튼 안쪽 여백만큼 왼쪽으로 당긴다.
        FlowRow(
            Modifier
                .padding(top = 2.dp)
                .offset(x = (-10).dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            RecordAction("시간 수정", p.accentText, onEditTime, a11y = "${dose.med.name} 복약 시간 수정")
            RecordAction("기록 취소", p.ink3, onCancel, a11y = "${dose.med.name} 기록 취소")
        }
    }
}

/** 기록 줄의 글자 버튼(바탕 없음). 큰 글씨에서도 줄바꿈되지 않고 늘어나며 터치 높이 44dp 이상. */
@Composable
fun RecordAction(text: String, color: Color, onClick: () -> Unit, a11y: String = text) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        softWrap = false,
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClickLabel = a11y, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
    )
}

/** 기록 취소 확인 */
@Composable
fun CancelRecordDialog(dose: Dose, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val p = pal()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text("기록을 취소할까요?", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                "${dose.member.name}의 ${dose.med.name}(${plannedLabel(dose)}) 복약 기록을 지워요. 가족 공유 중이면 다른 가족 휴대폰에서도 지워져요.",
                style = MaterialTheme.typography.bodyLarge, color = p.ink2,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("기록 취소", style = MaterialTheme.typography.labelLarge, color = p.danger) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("그대로 두기", style = MaterialTheme.typography.labelLarge, color = p.ink2) }
        },
    )
}

/**
 * 시간 수정: 지금 기록된 복약 시각으로 날짜·시간 선택을 연다. 저장하면 [onSave](새 ms), 취소하면 아무것도 안 바뀐다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTakenTimeDialog(dose: Dose, doseDay: LocalDate, today: LocalDate, onDismiss: () -> Unit, onSave: (Long) -> Unit) {
    val p = pal()
    val zone = ZoneId.systemDefault()
    val at = Instant.ofEpochMilli(dose.takenAt ?: System.currentTimeMillis()).atZone(zone)
    val range = editableDays(doseDay, today)
    var day by rememberSaveable { mutableStateOf(at.toLocalDate().coerceIn(range.start, range.endInclusive).toEpochDay()) }
    var pickingDay by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }
    val time = rememberTimePickerState(at.hour, at.minute, is24Hour = false)
    val pickDay = LocalDate.ofEpochDay(day)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text("복약 시간 수정", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "${dose.member.name} · ${dose.med.name} · ${plannedLabel(dose)}",
                    style = MaterialTheme.typography.bodyMedium, color = p.ink2,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.paper2)
                        .clickable(role = Role.Button, onClickLabel = "날짜 바꾸기") { pickingDay = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(AppIcons.Calendar, null, tint = p.ink2, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("날짜", style = MaterialTheme.typography.labelLarge, color = p.ink2)
                    Spacer(Modifier.width(12.dp))
                    Text(dateTitle(pickDay), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(16.dp))
                TimePicker(
                    state = time,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = p.paper2,
                        selectorColor = p.accent,
                        timeSelectorSelectedContainerColor = p.accentSoft,
                        periodSelectorSelectedContainerColor = p.accentSoft,
                    ),
                )
                if (error) {
                    Text("아직 오지 않은 시각이에요. 지금보다 앞선 시각을 골라 주세요.", style = MaterialTheme.typography.bodyMedium, color = p.danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ms = editedTakenAt(pickDay, time.hour * 60 + time.minute, System.currentTimeMillis(), zone)
                if (ms == null) error = true else onSave(ms)
            }) { Text("저장", style = MaterialTheme.typography.labelLarge, color = p.accentText) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소", style = MaterialTheme.typography.labelLarge, color = p.ink2) }
        },
    )

    if (pickingDay) {
        // DatePicker는 UTC 자정 ms를 쓴다
        val toUtc = { d: LocalDate -> d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = toUtc(pickDay),
            yearRange = range.start.year..range.endInclusive.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return d in range
                }
                override fun isSelectableYear(year: Int): Boolean = year in range.start.year..range.endInclusive.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            colors = DatePickerDefaults.colors(containerColor = p.paper),
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay() }
                    error = false
                    pickingDay = false
                }) { Text("확인", style = MaterialTheme.typography.labelLarge, color = p.accentText) }
            },
            dismissButton = {
                TextButton(onClick = { pickingDay = false }) { Text("취소", style = MaterialTheme.typography.labelLarge, color = p.ink2) }
            },
        ) {
            DatePicker(
                state = state,
                showModeToggle = false,
                colors = DatePickerDefaults.colors(
                    containerColor = p.paper,
                    selectedDayContainerColor = p.accent,
                    selectedDayContentColor = p.onAccent,
                    todayDateBorderColor = p.accent,
                    todayContentColor = p.accent,
                ),
            )
        }
    }
}
