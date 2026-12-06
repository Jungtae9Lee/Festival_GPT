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

    @Test fun eventsUseRecordedLocalTimesAndKeepUntimedRecords() {
        val water = drink(son, today, 7, 30, "물")
        val beverage = drink(son, today, 15, 45, "초코우유")
        val untimed = drink(son, today, 9, 0, "녹차").copy(at = 0L)
        val med = Med(id = "med", memberId = son.id, name = "비타민", startDay = today.toEpochDay())
        val key = "${today.toEpochDay()}|med|S:MORNING"
        val takenAt = today.plusDays(1).atTime(1, 5).atZone(zone).toInstant().toEpochMilli()
        val d = data(water, beverage, untimed, drink(mom, today, 9, 0, "카페 라떼"))
            .copy(meds = listOf(med), intakes = mapOf(key to takenAt))
        val events = DrinkStats.events(d, today, son.id, zone)
        assertEquals(listOf(450, 945, 65, null), events.map { it.minute })
        assertEquals(
            listOf("오전 7:30 · 물", "오후 3:45 · 초코우유", "12월 7일 오전 1:05 · 비타민", "시각 미기록 · 녹차"),
            events.map { it.label(today) },
        )
        assertTrue(DrinkStats.events(d, today.minusDays(1), son.id, zone).isEmpty())
        assertEquals("시각 미기록", takenLabel(0L, today, zone).removePrefix("복약 "))
    }
}
