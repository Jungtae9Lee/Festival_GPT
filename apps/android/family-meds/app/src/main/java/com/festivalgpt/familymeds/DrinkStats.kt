package com.festivalgpt.familymeds

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 복약·물·음료 그래프에 쓰는 순수 집계. Android 타입이 없어 단위 테스트에서 바로 확인한다.
 *
 * - 물·음료는 챙겨야 하는 일이 아니라서 진행률·연속 날수·알림에는 넣지 않는다(여기서만 센다).
 * - 날짜는 기록의 [Drink.day](기록한 날), 시각은 [Drink.at](마신 시각, 시간 수정 반영)을 쓴다.
 */
object DrinkStats {
    data class Counts(val water: Int = 0, val other: Int = 0) {
        val total: Int get() = water + other
    }

    data class DayBar(val date: LocalDate, val water: Int, val other: Int) {
        val total: Int get() = water + other
    }

    private fun of(data: AppData, member: String?): Sequence<Drink> =
        data.drinks.values.asSequence().filter { member == null || it.memberId == member }

    /** 그날 물·음료 잔 수 */
    fun counts(data: AppData, date: LocalDate, member: String? = null): Counts {
        val day = date.toEpochDay()
        val list = of(data, member).filter { it.day == day }.toList()
        return Counts(list.count { it.isWater }, list.count { !it.isWater })
    }

    /** [end]까지 [days]일(오래된 날 → [end]) 날마다 물·음료 잔 수 */
    fun daily(data: AppData, end: LocalDate, member: String? = null, days: Int = 7): List<DayBar> {
        val byDay = of(data, member).groupBy { it.day }
        return (days - 1 downTo 0).map { back ->
            val d = end.minusDays(back.toLong())
            val list = byDay[d.toEpochDay()].orEmpty()
            DayBar(d, list.count { it.isWater }, list.count { !it.isWater })
        }
    }

    /**
     * (v0.9.4) 음료(물 제외) 종류별 잔 수, 많은 순(같으면 이름 순). [end]까지 [days]일.
     * 그래프 아래 '음료 종류' 줄에 쓴다. 종류 이름은 앞뒤 공백을 정리해 같은 음료로 묶는다.
     */
    fun typeTotals(data: AppData, end: LocalDate, member: String? = null, days: Int = 7): List<Pair<String, Int>> {
        val from = end.minusDays((days - 1).toLong()).toEpochDay()
        val to = end.toEpochDay()
        return of(data, member).filter { !it.isWater && it.day in from..to }
            .groupingBy { NameChips.clean(it.type).ifEmpty { "음료" } }.eachCount()
            .toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    }

    /** "아이스 아메리카노 3잔 · 바닐라 라떼 1잔" (없으면 빈 문자열) */
    fun typeLine(totals: List<Pair<String, Int>>): String = totals.joinToString(" · ") { "${it.first} ${it.second}잔" }

    enum class EventKind(val label: String) { MEDICATION("복약"), WATER("물"), BEVERAGE("음료") }

    data class Event(val kind: EventKind, val name: String, val member: String?, val time: ZonedDateTime?) {
        val minute: Int? get() = time?.let { it.hour * 60 + it.minute }

        fun label(date: LocalDate): String =
            listOfNotNull(historyTimeLabel(time, date), name, member).joinToString(" · ")
    }

    fun events(data: AppData, date: LocalDate, member: String? = null, zone: ZoneId = ZoneId.systemDefault()): List<Event> {
        val day = date.toEpochDay()
        val members = data.members.associateBy { it.id }
        val meds = data.meds.associateBy { it.id }
        fun memberName(id: String) = if (member == null) members[id]?.name else null
        val doses = data.intakes.mapNotNull { (key, at) ->
            val (doseDay, medId) = Schedule.parseKey(key) ?: return@mapNotNull null
            val med = meds[medId]
            if (doseDay != day || (member != null && med?.memberId != member)) return@mapNotNull null
            Event(EventKind.MEDICATION, med?.name ?: "복약", med?.memberId?.let(::memberName), historyTime(at, zone))
        }
        val drinks = of(data, member).filter { it.day == day }.map {
            val kind = if (it.isWater) EventKind.WATER else EventKind.BEVERAGE
            Event(kind, if (it.isWater) Drink.WATER else it.type, memberName(it.memberId), historyTime(it.at, zone))
        }
        return (doses + drinks).sortedWith(compareBy(nullsLast()) { it.time?.toInstant() })
    }

    /** TalkBack용 주간 그래프 요약: "최근 7일 물 12잔, 음료 5잔. 물은 12월 5일에 가장 많이(4잔) 마셨어요. 오늘 물 2잔, 음료 1잔." */
    fun weekSummary(bars: List<DayBar>, today: LocalDate): String {
        val water = bars.sumOf { it.water }
        val other = bars.sumOf { it.other }
        if (water + other == 0) return "최근 ${bars.size}일 동안 물과 음료 기록이 없어요."
        val parts = mutableListOf("최근 ${bars.size}일 물 ${water}잔, 음료 ${other}잔.")
        bars.filter { it.water > 0 }.maxByOrNull { it.water }?.let {
            parts += "물은 ${dayName(it.date, today)}에 가장 많이 마셨어요(${it.water}잔)."
        }
        bars.firstOrNull { it.date == today }?.let { parts += "오늘 물 ${it.water}잔, 음료 ${it.other}잔." }
        return parts.joinToString(" ")
    }

    fun dayName(d: LocalDate, today: LocalDate): String = when (d) {
        today -> "오늘"
        today.minusDays(1) -> "어제"
        else -> "${d.monthValue}월 ${d.dayOfMonth}일"
    }
}

internal fun historyTime(at: Long, zone: ZoneId = ZoneId.systemDefault()): ZonedDateTime? =
    at.takeIf { it > 0L }?.let { Instant.ofEpochMilli(it).atZone(zone) }

internal fun historyTimeLabel(time: ZonedDateTime?, date: LocalDate): String {
    if (time == null) return "시각 미기록"
    val clock = formatClock(time.hour * 60 + time.minute)
    val localDate = time.toLocalDate()
    return if (localDate == date) clock else "${localDate.monthValue}월 ${localDate.dayOfMonth}일 $clock"
}
