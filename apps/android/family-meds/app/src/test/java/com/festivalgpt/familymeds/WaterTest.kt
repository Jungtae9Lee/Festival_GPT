package com.festivalgpt.familymeds

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (v0.9.3) 물과 음료 분리, v0.9.2 기록 호환, 그래프 집계 */
class WaterTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val today = LocalDate.of(2026, 12, 6)
    private val son = Member("son", "아들")
    private val mom = Member("mom", "엄마")
    private var n = 0

    private fun drink(m: Member, day: LocalDate, h: Int, min: Int, type: String): Drink {
        val id = "coffee_00000000-0000-0000-0000-%012d".format(n++)
        return Drink(id, m.id, day.toEpochDay(), type, day.atTime(h, min).atZone(zone).toInstant().toEpochMilli(), m.id)
    }

    private fun data(vararg d: Drink) = AppData(members = listOf(mom, son), drinks = d.associateBy { it.id })

    @Test fun waterIsNotADrinkChip() {
        assertFalse(Drink.WATER in DrinkChoices().visible)
        assertFalse(Drink.WATER in DrinkChoices.PRESETS)
        // v0.9.2에서 '물'을 골라 두었거나 직접 추가했던 설정도 음료 칩에는 물이 안 나온다
        val old = DrinkChoices(custom = listOf("물", "보리차"), last = "물")
        assertEquals(listOf("아이스 아메리카노", "따뜻한 아메리카노", "바닐라 라떼", "카페 라떼", "디카페인", "보리차"), old.visible)
        assertEquals("아이스 아메리카노", old.selected)
        // 음료 칩으로 물을 다시 추가할 수 없음(물 버튼을 쓰게)
        assertEquals(old, old.choose("  물 "))
        assertNull(DrinkChoices(custom = listOf("물"), hidden = DrinkChoices.PRESETS.toSet()).selected)
    }

    @Test fun v092WaterRecordsReadAsWater() {
        // v0.9.2는 물을 음료 종류 '물'로 저장했다: 기기 저장소와 Firestore 문서 모두 그대로 물로 보인다
        val legacy = Codec.decode(
            """{"v":2,"members":[{"id":"son","name":"아들","color":0,"icon":"👦"}],
               "drinks":[{"id":"coffee_x","memberId":"son","day":${today.toEpochDay()},"type":"물","at":1796544000000,"by":"son"},
                         {"id":"coffee_y","memberId":"son","day":${today.toEpochDay()},"type":"카페 라떼","at":1796545000000,"by":"son"}]}""",
        )
        assertTrue(legacy.drinks.getValue("coffee_x").isWater)
        assertFalse(legacy.drinks.getValue("coffee_y").isWater)
        val remote = FamilySchema.drinkFrom("coffee_x", mapOf(
            "kind" to "coffee", "day" to today.toEpochDay(), "memberId" to "son", "type" to " 물 ", "at" to 1796544000000L, "by" to "son",
        ))
        assertTrue(remote!!.isWater)
        assertEquals(DrinkStats.Counts(1, 1), DrinkStats.counts(legacy, today, "son"))
    }

    @Test fun waterSyncsAsTheSameDocumentShape() {
        // 새 물 기록도 v0.9.2 음료와 같은 문서(kind=coffee, type=물) → 보안 규칙 변경 없이 공유·재전송
        val w = drink(son, today, 8, 10, Drink.WATER)
        val doc = FamilySchema.drinkDoc(w, "uid")
        assertEquals("coffee", doc["kind"])
        assertEquals("물", doc["type"])
        assertEquals(w, FamilySchema.drinkFrom(w.id, doc))
        assertTrue(FamilySchema.isDrinkId(w.id))
    }

    @Test fun waterAndDrinksStayOutOfProgressAndReminders() {
        val d = data(drink(son, today, 8, 0, Drink.WATER), drink(mom, today, 9, 0, "카페 라떼"))
        assertEquals(Progress(0, 0), Schedule.progress(d, today))
        assertNull(Schedule.nextReminder(d, today.atStartOfDay()))
        assertEquals(0, Schedule.streak(d, today, null))
    }

    @Test fun dailyBarsSplitWaterAndDrinksPerPerson() {
        val d = data(
            drink(son, today, 8, 0, "물"), drink(son, today, 12, 0, "물"), drink(son, today, 15, 0, "초코우유"),
            drink(son, today.minusDays(2), 9, 0, "물"),
            drink(son, today.minusDays(7), 9, 0, "물"),  // 7일 밖
            drink(mom, today, 9, 0, "카페 라떼"), drink(mom, today.minusDays(1), 10, 0, "물"),
        )
        val sonBars = DrinkStats.daily(d, today, "son")
        assertEquals(7, sonBars.size)
        assertEquals(today.minusDays(6), sonBars.first().date)
        assertEquals(DrinkStats.DayBar(today, 2, 1), sonBars.last())
        assertEquals(DrinkStats.DayBar(today.minusDays(2), 1, 0), sonBars[4])
        assertEquals(3, sonBars.sumOf { it.water })
        val family = DrinkStats.daily(d, today, null)
        assertEquals(DrinkStats.DayBar(today, 2, 2), family.last())
        assertEquals(DrinkStats.DayBar(today.minusDays(1), 1, 0), family[5])
        assertEquals(
            "최근 7일 물 3잔, 음료 1잔. 물은 오늘에 가장 많이 마셨어요(2잔). 오늘 물 2잔, 음료 1잔.",
            DrinkStats.weekSummary(sonBars, today),
        )
        assertEquals("최근 7일 동안 물과 음료 기록이 없어요.", DrinkStats.weekSummary(DrinkStats.daily(AppData(), today), today))
    }

    @Test fun sipsKeepExactTimesInOrderAndFollowTimeEdits() {
        val late = drink(son, today, 21, 5, "물")
        val early = drink(son, today, 7, 30, "물")
        val choco = drink(son, today, 15, 45, "초코우유")
        val d = data(late, early, choco, drink(mom, today, 9, 0, "카페 라떼"))
        val sips = DrinkStats.sips(d, today, "son", zone)
        assertEquals(listOf(7 * 60 + 30, 15 * 60 + 45, 21 * 60 + 5), sips.map { it.minute })
        assertEquals(listOf(true, false, true), sips.map { it.water })
        assertEquals(
            "오늘 마신 시각. 물 2잔: 오전 7:30, 오후 9:05. 음료 1잔: 오후 3:45 초코우유.",
            DrinkStats.daySummary(sips, today, today),
        )
        // 시간 수정이 반영되고, 날짜를 넘어간 시각은 그날 끝으로 붙는다
        val edited = d.copy(drinks = d.drinks + (late.id to late.copy(at = late.at + 4 * 3600_000L)))
        assertEquals(24 * 60 - 1, DrinkStats.sips(edited, today, "son", zone).last().minute)
        assertEquals("12월 4일 마신 시각. 기록이 없어요.", DrinkStats.daySummary(emptyList(), today.minusDays(2), today))
        assertEquals("오후 12:00", DrinkStats.clock(12 * 60))
        assertEquals("오전 12:05", DrinkStats.clock(5))
    }

    @Test fun sampleFamilyHasWaterForSonAndValidIds() {
        val d = AppViewModel.sampleData(AppData(), today)
        val son = d.members.first { it.name == "아들" }
        val sonDrinks = d.drinks.values.filter { it.memberId == son.id }
        assertTrue(sonDrinks.count { it.isWater } > sonDrinks.count { !it.isWater })
        assertTrue(d.drinks.keys.all { Regex("^coffee_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$").matches(it) })
        assertTrue(d.drinks.values.none { it.day >= today.toEpochDay() })
    }
}
