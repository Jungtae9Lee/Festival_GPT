package com.festivalgpt.familymeds

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** 하루 중 복용 시간대. 실제 시각은 설정에서 가족에 맞게 바꿀 수 있다. (v0.8 기본값: 아침 9:00, 저녁 오후 8:00) */
enum class Slot(val label: String, val defaultMinute: Int) {
    MORNING("아침", 9 * 60),
    LUNCH("점심", 12 * 60 + 30),
    EVENING("저녁", 20 * 60),
    BEDTIME("자기 전", 22 * 60),
}

/**
 * (v0.8) 시간대 기본값 바꾸기. v0.7까지 기본은 아침 8:00 · 저녁 6:30.
 * 설정에 옛 기본값과 같은 값이 그대로 있으면(직접 바꾼 적 없음) 지워서 새 기본값을 따르게 하고, 직접 바꾼 값은 둔다.
 * 한 번만 한다([Settings.slotDefaults]) — 그 뒤 사용자가 일부러 8:00으로 정해도 다시 바뀌지 않게.
 */
object SlotDefaults {
    const val CURRENT = 2
    val OLD: Map<Slot, Int> = mapOf(Slot.MORNING to 8 * 60, Slot.LUNCH to 12 * 60 + 30, Slot.EVENING to 18 * 60 + 30, Slot.BEDTIME to 22 * 60)

    fun migrate(s: Settings): Settings =
        if (s.slotDefaults >= CURRENT) s
        else s.copy(slotMinutes = s.slotMinutes.filterNot { (k, v) -> OLD[k] == v }, slotDefaults = CURRENT)

    /** 설정에서 시각을 고를 때: 기본값과 같으면 따로 적지 않는다(나중에 기본값이 바뀌어도 따라가게). */
    fun set(s: Settings, slot: Slot, minute: Int): Settings =
        s.copy(slotMinutes = if (minute == slot.defaultMinute) s.slotMinutes - slot else s.slotMinutes + (slot to minute))
}

/**
 * (v0.8) 약 이름 빠른 선택 칩. 기본 목록 + 직접 적어 저장한 이름 + 가족이 등록한 약 이름(가족 공유 중이면 Firestore로 이미 함께 보임),
 * 그중 X로 숨긴 것은 뺀다. 목록 자체는 이 휴대폰에만 저장한다(Firestore 규칙 변경 없음). 칩을 지워도 등록된 약은 그대로다.
 */
object NameChips {
    val PRESETS = listOf("종합비타민", "비타민 B", "비타민 C", "비타민 D", "유산균", "오메가3", "철분", "마그네슘", "마이타민", "알레르기 약")
    const val MAX_CUSTOM = 40
    const val MAX_LEN = 24

    fun clean(name: String): String = name.trim().replace(Regex("\\s+"), " ").take(MAX_LEN)

    /** 칩에 보일 이름들(순서: 기본 → 직접 추가 → 가족 약 이름) */
    fun visible(data: AppData): List<String> {
        val s = data.settings
        val all = PRESETS + s.customNames + data.meds.map { clean(it.name) }
        return all.filter { it.isNotEmpty() && it !in s.hiddenNames }.distinct()
    }

    /** 약을 저장할 때: 기본 목록에 없는 이름이면 직접 추가 목록에 넣고, 숨겨 둔 이름이면 다시 보이게 한다. */
    fun remember(s: Settings, name: String): Settings {
        val n = clean(name)
        if (n.isEmpty()) return s
        val custom = if (n in PRESETS || n in s.customNames) s.customNames else (s.customNames + n).takeLast(MAX_CUSTOM)
        return s.copy(customNames = custom, hiddenNames = s.hiddenNames - n)
    }

    fun hide(s: Settings, name: String): Settings = clean(name).let { n -> s.copy(hiddenNames = s.hiddenNames + n) }

    fun restore(s: Settings, name: String): Settings = s.copy(hiddenNames = s.hiddenNames - clean(name))

    /** 기본 목록 되돌리기: 숨긴 기본 이름만 다시 보이게 한다. */
    fun restorePresets(s: Settings): Settings = s.copy(hiddenNames = s.hiddenNames - PRESETS.toSet())
}

/** 복용 시각 하나. [slot]이 있으면 시간대(설정 시각을 따름), 없으면 [minute](0~1439) 고정 시각. */
data class DoseTime(val slot: Slot? = null, val minute: Int = 0) {
    val key: String get() = slot?.let { "S:${it.name}" } ?: "T:$minute"

    fun minuteOf(settings: Settings): Int = slot?.let { settings.slotMinute(it) } ?: minute

    /** 화면용 이름: "아침" 또는 "오전 9:30" */
    fun label(): String = slot?.label ?: formatClock(minute)

    companion object {
        fun parse(key: String): DoseTime? = when {
            key.startsWith("S:") -> Slot.entries.firstOrNull { it.name == key.substring(2) }?.let { DoseTime(slot = it) }
            key.startsWith("T:") -> key.substring(2).toIntOrNull()?.takeIf { it in 0 until 1440 }?.let { DoseTime(minute = it) }
            else -> null
        }
    }
}

data class Member(
    val id: String,
    val name: String,
    val color: Int = 0,
    /** 이모지 한 글자. 비어 있으면 이름 첫 글자를 쓴다. */
    val icon: String = "",
)

data class Med(
    val id: String,
    val memberId: String,
    val name: String,
    val amount: String = "",
    val times: List<DoseTime> = listOf(DoseTime(Slot.MORNING)),
    /** 요일 비트: 월=1, 화=2, … 일=64. 127이면 매일. */
    val days: Int = ALL_DAYS,
    val memo: String = "",
    /** 이 날부터 일정에 들어감(epochDay). 과거 기록 달성률이 새로 등록한 약 때문에 바뀌지 않게 한다. */
    val startDay: Long = 0,
    /** 그만 먹기로 한 날(epochDay, 이 날부터 일정에서 빠짐). null이면 계속. */
    val endDay: Long? = null,
) {
    fun activeOn(date: LocalDate): Boolean {
        val e = date.toEpochDay()
        return e >= startDay && (endDay == null || e < endDay) && takesOn(days, date.dayOfWeek)
    }

    val archived: Boolean get() = endDay != null
}

const val ALL_DAYS = 0b111_1111

fun dayBit(d: DayOfWeek): Int = 1 shl (d.value - 1)
fun takesOn(days: Int, d: DayOfWeek): Boolean = days and dayBit(d) != 0

data class Drink(
    val id: String,
    val memberId: String,
    val day: Long,
    val type: String,
    val at: Long,
    val by: String = "",
) {
    /** (v0.9.3) 물 기록인지. v0.9.2에서 음료 종류 '물'로 저장한 기록도 그대로 물로 본다(문서 구조 같음). */
    val isWater: Boolean get() = isWaterType(type)

    companion object {
        /** 물 기록의 종류 값. Firestore `logs` 문서는 v0.9.2 음료와 같은 `kind: "coffee"`, `type: "물"`. */
        const val WATER = "물"
        fun isWaterType(type: String): Boolean = NameChips.clean(type) == WATER
    }
}

data class DrinkChoices(
    val custom: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val last: String = "",
) {
    /** (v0.9.3) 물은 따로 버튼이 있어 음료 칩에서 뺀다(v0.9.2에 직접 추가·선택했던 '물'도). */
    val visible: List<String> get() = (PRESETS + custom).distinct().filterNot { it in hidden || Drink.isWaterType(it) }
    val selected: String? get() = last.takeIf { it in visible } ?: visible.firstOrNull()

    fun choose(raw: String): DrinkChoices {
        val name = NameChips.clean(raw)
        if (name.isEmpty() || Drink.isWaterType(name)) return this
        val names = if (name in PRESETS || name in custom) custom else (custom + name).takeLast(NameChips.MAX_CUSTOM)
        return copy(custom = names, hidden = hidden - name, last = name)
    }

    companion object {
        val PRESETS = listOf("아이스 아메리카노", "따뜻한 아메리카노", "바닐라 라떼", "카페 라떼", "디카페인")
    }
}

data class Settings(
    val slotMinutes: Map<Slot, Int> = emptyMap(),
    /** 글자 크기 (v0.6, 이 휴대폰에만 저장 — 가족 공유 안 함). v0.5의 '큰 글씨 모드'는 [TextSize.XLARGE]로 옮긴다. */
    val textSize: TextSize = TextSize.NORMAL,
    /** 글꼴 (v0.6, 이 휴대폰에만 저장) */
    val font: AppFont = AppFont.PRETENDARD,
    /** 화면 스타일 (v0.7, 이 휴대폰에만 저장) */
    val style: AppStyle = AppStyle.ROUNDED,
    val reminders: Boolean = true,
    /** 가족 공유 중일 때: 이 휴대폰에서는 '나'로 정한 사람 것만 알림. (기기마다 따로) */
    val remindMineOnly: Boolean = false,
    /** (v0.8) 시간대 기본값 버전 — [SlotDefaults]. 새 설치는 최신, 예전 데이터는 1에서 시작. */
    val slotDefaults: Int = SlotDefaults.CURRENT,
    /** (v0.8, 이 휴대폰에만 저장) 직접 적어 저장한 약 이름 — 빠른 선택 칩에 늘 나온다. */
    val customNames: List<String> = emptyList(),
    /** (v0.8, 이 휴대폰에만 저장) X로 숨긴 칩 이름 — 설정의 '약 이름 목록'에서 되살린다. */
    val hiddenNames: Set<String> = emptySet(),
    val drinkChoices: DrinkChoices = DrinkChoices(),
    /**
     * (v0.9.4, 이 휴대폰에만 저장 — 가족 공유 안 함) 가족 공유를 쓰지 않을 때 이 휴대폰 사용자(구성원 id, 없으면 "").
     * 가족 공유 중에는 이미 있는 '이 휴대폰은 누구'([FamilyLink.meId])를 쓴다. 오늘 화면에서 이 사람이 맨 위에 온다.
     */
    val localMeId: String = "",
) {
    fun slotMinute(s: Slot): Int = slotMinutes[s] ?: s.defaultMinute
}

data class AppData(
    val members: List<Member> = emptyList(),
    val meds: List<Med> = emptyList(),
    /** 먹음 기록: [Schedule.intakeKey] → 체크한 시각(ms) */
    val intakes: Map<String, Long> = emptyMap(),
    /** 누가 체크했는지: [Schedule.intakeKey] → 체크한 사람(구성원 id). 모르면 항목 없음. */
    val checkedBy: Map<String, String> = emptyMap(),
    val settings: Settings = Settings(),
    /** 가족 공유(Firestore) 연결 정보. null이면 이 휴대폰 안에서만 쓰는 로컬 모드. */
    val family: FamilyLink? = null,
    val drinks: Map<String, Drink> = emptyMap(),
) {
    /** 이 휴대폰을 쓰는 사람(가족 공유 중에만 의미가 있음) */
    val me: Member? get() = family?.meId?.let { id -> members.firstOrNull { it.id == id } }

    /** (v0.9.4) 이 휴대폰 사용자: 가족 공유 중이면 [me], 아니면 설정의 [Settings.localMeId]. 안 골랐거나 지운 사람이면 null. */
    val owner: Member? get() = if (family != null) me else settings.localMeId.takeIf { it.isNotEmpty() }?.let { id -> members.firstOrNull { it.id == id } }

    /** (v0.9.4) 오늘 화면 순서: 이 휴대폰 사용자를 맨 위로, 나머지는 원래 가족 순서 그대로. 안 골랐으면 원래 순서. */
    fun membersOwnerFirst(): List<Member> {
        val o = owner ?: return members
        return listOf(o) + members.filter { it.id != o.id }
    }

    /** 알림 대상: '내 것만 알림'이면 나만 남긴다. */
    fun forReminders(): AppData {
        val my = me
        return if (family != null && settings.remindMineOnly && my != null) copy(members = listOf(my)) else this
    }
}

/** 이 휴대폰이 참여한 가족. 기기마다 따로 저장되고 Firestore에는 올라가지 않는다. */
data class FamilyLink(
    val familyId: String,
    /** 이 휴대폰 주인이 가족 중 누구인지(구성원 id). 아직 안 골랐으면 null. */
    val meId: String? = null,
    val name: String = "",
    /**
     * (v0.9 round2) 마지막으로 서버에서 가족 기록을 모두 받아 맞춘 시각(ms). null = 참여 뒤 아직 한 번도 못 받음
     * → 화면은 빈 상태 대신 '가족 기록을 불러오는 중'. 0 = 받은 적은 있지만 시각 모름(이전 버전에서 넘어옴).
     */
    val syncedAt: Long? = 0L,
) {
    val loaded: Boolean get() = syncedAt != null
}

/** 특정 날의 복용 한 번 */
data class Dose(
    val member: Member,
    val med: Med,
    val time: DoseTime,
    val minute: Int,
    val key: String,
    val takenAt: Long?,
    /** 체크한 사람의 구성원 id (모르면 null) */
    val takenBy: String? = null,
) {
    val taken: Boolean get() = takenAt != null
}

data class Progress(val taken: Int, val total: Int) {
    val done: Boolean get() = total > 0 && taken >= total
    val rate: Float get() = if (total == 0) 0f else taken.toFloat() / total
}

object Schedule {
    fun intakeKey(date: LocalDate, medId: String, time: DoseTime): String =
        "${date.toEpochDay()}|$medId|${time.key}"

    /** 그 날 먹을 것 전부. 가족 순서 → 시각 → 약 이름 순. */
    fun dosesOn(data: AppData, date: LocalDate, memberId: String? = null): List<Dose> {
        val out = ArrayList<Dose>()
        data.members.forEach { m ->
            if (memberId != null && m.id != memberId) return@forEach
            val list = ArrayList<Dose>()
            data.meds.filter { it.memberId == m.id && it.activeOn(date) }.forEach { med ->
                med.times.distinctBy { it.key }.forEach { t ->
                    val k = intakeKey(date, med.id, t)
                    list += Dose(m, med, t, t.minuteOf(data.settings), k, data.intakes[k], data.intakes[k]?.let { data.checkedBy[k] })
                }
            }
            list.sortWith(compareBy({ it.minute }, { it.med.name }))
            out += list
        }
        return out
    }

    fun progress(data: AppData, date: LocalDate, memberId: String? = null): Progress {
        val d = dosesOn(data, date, memberId)
        return Progress(d.count { it.taken }, d.size)
    }

    /**
     * 연속 복용 일수: 먹을 것을 다 먹은 날이 며칠째 이어지는지.
     * 먹을 게 없는 날은 건너뛰고(끊기지 않음), 오늘은 아직 덜 먹었어도 끊지 않는다.
     */
    fun streak(data: AppData, today: LocalDate, memberId: String? = null): Int {
        val meds = data.meds.filter { memberId == null || it.memberId == memberId }
        val earliest = meds.minOfOrNull { it.startDay } ?: return 0
        var count = 0
        if (progress(data, today, memberId).done) count++
        var d = today.minusDays(1)
        var guard = 0
        while (d.toEpochDay() >= earliest && guard++ < 3660) {
            val p = progress(data, d, memberId)
            if (p.total > 0) {
                if (p.done) count++ else break
            }
            d = d.minusDays(1)
        }
        return count
    }

    /** 달력용: 그 달 각 날짜의 진행률. 오늘 이후 날짜는 넣지 않는다. */
    fun monthProgress(data: AppData, month: YearMonth, today: LocalDate, memberId: String? = null): Map<LocalDate, Progress> {
        val out = LinkedHashMap<LocalDate, Progress>()
        for (day in 1..month.lengthOfMonth()) {
            val d = month.atDay(day)
            if (d.isAfter(today)) break
            out[d] = progress(data, d, memberId)
        }
        return out
    }

    /** [now] 이후 가장 가까운, 아직 안 먹은 복용 시각. 일주일 안에서 찾는다. */
    fun nextReminder(data: AppData, now: LocalDateTime): LocalDateTime? {
        for (offset in 0..7L) {
            val date = now.toLocalDate().plusDays(offset)
            val next = dosesOn(data, date)
                .filter { !it.taken }
                .map { date.atStartOfDay().plusMinutes(it.minute.toLong()) }
                .filter { it.isAfter(now) }
                .minOrNull()
            if (next != null) return next
        }
        return null
    }

    /** 알림 한 번에 묶을 복용들: 그 날·그 시각에 아직 안 먹은 것, 가족별로. */
    fun dueAt(data: AppData, date: LocalDate, minute: Int): Map<Member, List<Dose>> =
        dosesOn(data, date).filter { it.minute == minute && !it.taken }.groupBy { it.member }

    /** [by]: 체크한 사람(구성원 id). null이면 '누가'를 남기지 않는다. 이미 먹음인 것은 그대로 둔다. */
    fun markTaken(data: AppData, keys: Collection<String>, at: Long, by: String? = null): AppData {
        val fresh = keys.filter { it !in data.intakes }
        return data.copy(
            intakes = data.intakes + fresh.associateWith { at },
            checkedBy = if (by == null) data.checkedBy else data.checkedBy + fresh.associateWith { by },
        )
    }

    /** (v0.4) 이미 있는 기록의 복약 시각만 바꾼다. 기록한 사람은 그대로. 기록이 없으면 그대로 둔다. */
    fun setTakenAt(data: AppData, key: String, at: Long): AppData =
        if (key !in data.intakes) data else data.copy(intakes = data.intakes + (key to at))

    /** (v0.4) 기록 취소: 기록과 기록한 사람을 지운다. */
    fun unmark(data: AppData, key: String): AppData =
        data.copy(intakes = data.intakes - key, checkedBy = data.checkedBy - key)

    /** (v0.9) 기록 취소 되돌리기: 지운 기록을 원래 시각·기록한 사람 그대로 다시 넣는다. 그새 새 기록이 생겼으면 그대로 둔다. */
    fun restore(data: AppData, key: String, at: Long, by: String?): AppData =
        if (key in data.intakes) data
        else data.copy(
            intakes = data.intakes + (key to at),
            checkedBy = if (by == null) data.checkedBy else data.checkedBy + (key to by),
        )

    /** (v0.9) '먹었음' 되돌리기: 방금 [at]으로 남긴 기록일 때만 지운다(그사이 시간을 고쳤거나 다른 기록이면 그대로). */
    fun undoMark(data: AppData, key: String, at: Long): AppData =
        if (data.intakes[key] == at) unmark(data, key) else data

    fun toggle(data: AppData, key: String, at: Long, by: String? = null): AppData =
        if (data.intakes.containsKey(key)) data.copy(intakes = data.intakes - key, checkedBy = data.checkedBy - key)
        else markTaken(data, listOf(key), at, by)

    /** intakeKey → (epochDay, medId, DoseTime 키). 잘못된 키면 null. */
    fun parseKey(key: String): Triple<Long, String, String>? {
        val parts = key.split('|')
        if (parts.size != 3) return null
        val day = parts[0].toLongOrNull() ?: return null
        if (parts[1].isEmpty() || DoseTime.parse(parts[2]) == null) return null
        return Triple(day, parts[1], parts[2])
    }
}

fun formatClock(minute: Int): String {
    val h = minute / 60
    val m = minute % 60
    val ampm = if (h < 12) "오전" else "오후"
    val h12 = when (val x = h % 12) { 0 -> 12; else -> x }
    return "$ampm $h12:${m.toString().padStart(2, '0')}"
}

/** (round2) 시각 이름: 때는 "아침 오전 8:00"처럼 오전/오후를 지우지 않는다(저녁을 오전 8시로 잘못 바꿔도 알아보게) */
fun timeLabel(t: DoseTime, s: Settings): String =
    t.slot?.let { "${it.label} ${formatClock(s.slotMinute(it))}" } ?: formatClock(t.minute)

/** (round2) 약 등록 버튼 위 요약: "매일 · 아침 오전 8:00, 저녁 오후 7:00 · 1알" */
fun medSummary(times: List<DoseTime>, days: Int, amount: String, s: Settings): String =
    listOf(
        daysLabel(days),
        times.sortedBy { it.minuteOf(s) }.joinToString(", ") { timeLabel(it, s) },
        amount.trim(),
    ).filter { it.isNotEmpty() }.joinToString(" · ")

private val DAY_NAMES = listOf("월", "화", "수", "목", "금", "토", "일")

fun dayName(d: DayOfWeek): String = DAY_NAMES[d.value - 1]

/** "매일", "평일", "주말", "월·수·금" */
fun daysLabel(days: Int): String = when (days and ALL_DAYS) {
    ALL_DAYS -> "매일"
    0b001_1111 -> "평일"
    0b110_0000 -> "주말"
    0 -> "요일 없음"
    else -> DayOfWeek.entries.filter { takesOn(days, it) }.joinToString("·") { dayName(it) }
}

/** 앱 글자 크기 단계 (v0.6). 휴대폰 글꼴 크기 설정 위에 곱한다. */
enum class TextSize(val label: String, val scale: Float) {
    SMALL("작게", 0.9f),
    NORMAL("보통", 1f),
    LARGE("크게", 1.15f),
    XLARGE("아주 크게", 1.3f),
    MAX("최대", 1.5f);

    /** 설정 화면 슬라이더 위치 (v0.7): 작게 0 … 최대 4 */
    val sliderValue: Float get() = ordinal.toFloat()

    companion object {
        /** 슬라이더 위치 → 가장 가까운 단계 */
        fun atSlider(v: Float): TextSize = entries[Math.round(v).coerceIn(0, entries.size - 1)]

        /** 휴대폰 설정 × 앱 설정이 너무 커져 화면이 무너지지 않게: 최대 2배(휴대폰 설정이 이미 그보다 크면 그대로) */
        const val MAX_COMBINED = 2f

        fun effectiveFontScale(system: Float, size: TextSize): Float =
            (system * size.scale).coerceAtMost(maxOf(system, MAX_COMBINED))

        fun parse(name: String?): TextSize? = entries.firstOrNull { it.name == name }
    }
}

/** 앱 글꼴 (v0.6). [id]는 저장 값. 모두 SIL Open Font License 1.1 (시스템 기본 제외). */
enum class AppFont(val id: String, val label: String, val note: String) {
    PRETENDARD("pretendard", "프리텐다드", "앱 기본 · 반듯하고 또렷해요"),
    NOTO_SANS_KR("noto_sans_kr", "본고딕 (Noto Sans KR)", "안드로이드 기본 글꼴과 비슷해요"),
    NANUM_GOTHIC("nanum_gothic", "나눔고딕", "익숙하고 편안해요"),
    GOWUN_DODUM("gowun_dodum", "고운돋움", "부드럽고 단정해요"),
    JUA("jua", "주아", "동글동글 귀여워요"),
    SYSTEM("system", "휴대폰 기본 글꼴", "휴대폰 설정의 글꼴을 따라가요");

    companion object {
        fun parse(id: String?): AppFont = entries.firstOrNull { it.id == id } ?: PRETENDARD
    }
}

/**
 * 화면 스타일 3종 (v0.7, 엑시 위젯의 스타일 고르기 방식). [id]는 저장 값. 처음·예전 사용자는 [ROUNDED].
 * 색·모서리·카드·탭·버튼 모양이 바뀌고, 글꼴·글자 크기·가족 색·얼굴 그림은 그대로다.
 */
enum class AppStyle(val id: String, val label: String, val note: String) {
    ROUNDED("rounded", "기본 · 둥근 카드", "부드러운 흰 카드로 가족 복용 상태를 읽어요."),
    OUTLINED("outlined", "정돈된 칸", "얇은 테두리로 사람과 약을 구분해요."),
    BOLD("bold", "또렷한 목록", "큰 숫자와 구분선으로 남은 약을 빨리 찾아요.");

    companion object {
        fun parse(id: String?): AppStyle = entries.firstOrNull { it.id == id } ?: ROUNDED
    }
}

/**
 * (v0.9) 약 빼기와 되돌리기. 빼기 직전 그 약과 그 약의 기록을 남겨 두었다가 '되돌리기'로 그대로 돌려놓는다.
 * 기록이 있고 어제 이전부터 먹던 약은 '오늘부터 그만'(endDay)으로, 아니면 기록째 지운다(v0.1부터 같은 규칙).
 */
data class MedSnapshot(val med: Med, val intakes: Map<String, Long>, val checkedBy: Map<String, String>)

object MedRemoval {
    fun remove(d: AppData, id: String, today: Long): Pair<AppData, MedSnapshot?> {
        val med = d.meds.firstOrNull { it.id == id } ?: return d to null
        val mine = { k: String -> k.split('|').getOrNull(1) == id }
        val snap = MedSnapshot(med, d.intakes.filterKeys(mine), d.checkedBy.filterKeys(mine))
        val hasHistory = snap.intakes.isNotEmpty()
        val next = if (hasHistory && med.startDay < today) {
            d.copy(meds = d.meds.map { if (it.id == id) it.copy(endDay = today) else it })
        } else {
            d.copy(
                meds = d.meds.filterNot { it.id == id },
                intakes = d.intakes.filterKeys { !mine(it) },
                checkedBy = d.checkedBy.filterKeys { !mine(it) },
            )
        }
        return next to snap
    }

    /** 빼기 전 모습으로: 약은 원래 값으로 바꾸거나 다시 넣고, 지운 기록은 (그새 생긴 기록을 덮지 않고) 다시 넣는다. */
    fun restore(d: AppData, s: MedSnapshot): AppData {
        val exists = d.meds.any { it.id == s.med.id }
        return d.copy(
            meds = if (exists) d.meds.map { if (it.id == s.med.id) s.med else it } else d.meds + s.med,
            intakes = s.intakes + d.intakes,
            checkedBy = s.checkedBy + d.checkedBy,
        )
    }
}

