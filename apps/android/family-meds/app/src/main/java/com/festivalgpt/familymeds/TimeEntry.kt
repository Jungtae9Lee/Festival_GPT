package com.festivalgpt.familymeds

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * (v0.9 round3) 숫자로 적는 시각. Material TimeInput은 잘못 적은 값(분 75, 빈칸)을 버리고 마지막 올바른 값을 들고 있어
 * '추가/저장'이 화면과 다른 시각을 저장할 수 있었다. 그래서 숫자 입력은 앱이 직접 받고, 적은 그대로 검사한다.
 */
object TimeDraft {
    data class Result(val minuteOfDay: Int?, val hourError: String?, val minuteError: String?) {
        val valid: Boolean get() = minuteOfDay != null
        /** 화면 아래 한 줄·TalkBack용: 둘 다 틀리면 시부터 */
        val message: String? get() = hourError ?: minuteError
    }

    /** [pm]은 12시간제에서만 의미가 있다(24시간제면 무시). */
    fun parse(hourText: String, minuteText: String, pm: Boolean, is24h: Boolean): Result {
        val h = hourText.trim()
        val m = minuteText.trim()
        val hourErr = when {
            h.isEmpty() -> "시를 적어 주세요"
            !h.all { it.isDigit() } -> "시는 숫자로 적어 주세요"
            is24h && h.toInt() !in 0..23 -> "시는 0~23으로 적어 주세요"
            !is24h && h.toInt() !in 1..12 -> "시는 1~12로 적어 주세요"
            else -> null
        }
        val minErr = when {
            m.isEmpty() -> "분을 적어 주세요"
            !m.all { it.isDigit() } -> "분은 숫자로 적어 주세요"
            m.toInt() !in 0..59 -> "분은 0~59로 적어 주세요"
            else -> null
        }
        if (hourErr != null || minErr != null) return Result(null, hourErr, minErr)
        val hh = h.toInt()
        val hour24 = if (is24h) hh else (hh % 12) + if (pm) 12 else 0
        return Result(hour24 * 60 + m.toInt(), null, null)
    }

    /** 하루 안의 분 → 칸에 채울 (시, 분, 오후인지) */
    fun fill(minuteOfDay: Int, is24h: Boolean): Triple<String, String, Boolean> {
        val h = minuteOfDay / 60
        val m = minuteOfDay % 60
        val shown = if (is24h) h else (h % 12).let { if (it == 0) 12 else it }
        return Triple(shown.toString(), m.toString().padStart(2, '0'), h >= 12)
    }
}

/** 시계 다이얼과 숫자 입력을 함께 들고, 지금 화면에 보이는 값이 올바른지 알려 준다. 저장 버튼은 [result]만 본다. */
@Stable
@OptIn(ExperimentalMaterial3Api::class)
class TimeEntry internal constructor(
    val dial: TimePickerState,
    val is24h: Boolean,
    private val typingState: MutableState<Boolean>,
    private val hourState: MutableState<String>,
    private val minuteState: MutableState<String>,
    private val pmState: MutableState<Boolean>,
) {
    var typing by typingState
        private set
    var hourText by hourState
    var minuteText by minuteState
    var pm by pmState

    val result: TimeDraft.Result
        get() = if (typing) TimeDraft.parse(hourText, minuteText, pm, is24h)
        else TimeDraft.Result(dial.hour * 60 + dial.minute, null, null)

    fun useKeyboard(on: Boolean) {
        if (on == typing) return
        if (on) {
            val (h, m, p) = TimeDraft.fill(dial.hour * 60 + dial.minute, is24h)
            hourText = h; minuteText = m; pm = p
        } else {
            // 올바르게 적은 값은 다이얼로 옮긴다(틀린 값은 버리지 않고 다이얼은 그대로)
            result.minuteOfDay?.let { dial.hour = it / 60; dial.minute = it % 60 }
        }
        typing = on
    }

    /** '예정 시각으로'·'지금' 같은 빠른 선택 */
    fun set(minuteOfDay: Int) {
        dial.hour = minuteOfDay / 60
        dial.minute = minuteOfDay % 60
        if (typing) {
            val (h, m, p) = TimeDraft.fill(minuteOfDay, is24h)
            hourText = h; minuteText = m; pm = p
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberTimeEntry(initialMinute: Int?): TimeEntry {
    val is24 = is24h()
    val minute = initialMinute ?: 0
    val dial = rememberTimePickerState(minute / 60, minute % 60, is24Hour = is24)
    return TimeEntry(
        dial, is24,
        rememberSaveable { mutableStateOf(initialMinute == null) },
        rememberSaveable { mutableStateOf("") },
        rememberSaveable { mutableStateOf("") },
        rememberSaveable { mutableStateOf(false) },
    )
}

/**
 * 시각 고르기: '시계로 고르기 / 숫자로 입력'. 숫자 칸은 적은 그대로 검사하고 틀리면 칸 아래에 이유를 보이고 읽어 준다.
 * 키보드 '완료'는 [onDone] — 부르는 쪽의 저장 버튼과 같은 검사를 거친다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeEntryField(entry: TimeEntry, onDone: () -> Unit) {
    val p = pal()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Segmented(listOf("시계로 고르기", "숫자로 입력"), if (entry.typing) 1 else 0, { entry.useKeyboard(it == 1) })
        Spacer(Modifier.height(Space.l))
        if (!entry.typing) {
            TimePicker(state = entry.dial, colors = appTimeColors())
            return@Column
        }
        val r = entry.result
        val numStyle = MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            AppTextField(
                value = entry.hourText,
                onValueChange = { v -> entry.hourText = v.filter { it.isDigit() }.take(2) },
                label = "시", placeholder = if (entry.is24h) "0~23" else "1~12",
                error = r.hourError,
                textStyle = numStyle, clearable = false, autoFocus = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f),
            )
            Text(":", style = MaterialTheme.typography.headlineMedium, color = p.ink2, modifier = Modifier.padding(top = 36.dp))
            AppTextField(
                value = entry.minuteText,
                onValueChange = { v -> entry.minuteText = v.filter { it.isDigit() }.take(2) },
                label = "분", placeholder = "0~59",
                error = r.minuteError,
                textStyle = numStyle, clearable = false,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                onImeAction = onDone,
                modifier = Modifier.weight(1f),
            )
        }
        if (!entry.is24h) {
            Spacer(Modifier.height(Space.m))
            Segmented(listOf("오전", "오후"), if (entry.pm) 1 else 0, { entry.pm = it == 1 })
        }
        // 올바르면 무엇으로 저장되는지 한 줄(틀렸을 때 이유는 각 칸 아래에서 보이고 읽힌다)
        Text(
            r.minuteOfDay?.let { "저장할 시각: ${formatClock(it)}" } ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = p.ink2,
            modifier = Modifier.fillMaxWidth().padding(top = Space.m).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}
