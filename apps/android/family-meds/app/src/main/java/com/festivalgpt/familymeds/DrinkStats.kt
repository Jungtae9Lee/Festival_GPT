package com.festivalgpt.familymeds

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (v0.9.3) 물·음료 그래프에 쓰는 순수 집계. Android 타입이 없어 단위 테스트에서 바로 확인한다.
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

    /** 하루 안 한 잔: 자정부터 지난 분(0..1439)과 물인지 */
    data class Sip(val minute: Int, val water: Boolean, val type: String)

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

    /** 그날 마신 시각들(이른 순). 시간 수정으로 앞뒤 날로 넘어간 시각은 그날 0:00~23:59 안으로 붙인다. */
    fun sips(data: AppData, date: LocalDate, member: String? = null, zone: ZoneId = ZoneId.systemDefault()): List<Sip> {
        val day = date.toEpochDay()
        return of(data, member).filter { it.day == day }.sortedBy { it.at }.map { d ->
            val t = Instant.ofEpochMilli(d.at).atZone(zone)
            val minute = when {
                t.toLocalDate().isBefore(date) -> 0
                t.toLocalDate().isAfter(date) -> 24 * 60 - 1
                else -> t.hour * 60 + t.minute
            }
            Sip(minute, d.isWater, d.type)
        }.toList()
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

    /** TalkBack용 하루 시각 요약: "12월 6일 마신 시각. 물: 오전 8:10, 오후 1:00. 음료: 오전 9:30 아이스 아메리카노." */
    fun daySummary(sips: List<Sip>, date: LocalDate, today: LocalDate): String {
        val head = "${dayName(date, today)} 마신 시각."
        if (sips.isEmpty()) return "$head 기록이 없어요."
        val water = sips.filter { it.water }
        val other = sips.filterNot { it.water }
        val parts = mutableListOf(head)
        parts += if (water.isEmpty()) "물 기록 없음." else "물 ${water.size}잔: " + water.joinToString(", ") { clock(it.minute) } + "."
        parts += if (other.isEmpty()) "음료 기록 없음." else "음료 ${other.size}잔: " +
            other.joinToString(", ") { "${clock(it.minute)} ${it.type}" } + "."
        return parts.joinToString(" ")
    }

    fun dayName(d: LocalDate, today: LocalDate): String = when (d) {
        today -> "오늘"
        today.minusDays(1) -> "어제"
        else -> "${d.monthValue}월 ${d.dayOfMonth}일"
    }

    fun clock(minute: Int): String {
        val h = minute / 60
        val m = minute % 60
        val ap = if (h < 12) "오전" else "오후"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$ap $h12:${m.toString().padStart(2, '0')}"
    }
}
