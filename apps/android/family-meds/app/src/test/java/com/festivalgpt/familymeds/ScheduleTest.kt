package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ScheduleTest {
    private val sat = LocalDate.of(2026, 12, 5) // 토요일
    private val mom = Member("m", "엄마", 0)
    private val son = Member("s", "아들", 1)

    private fun base(): AppData {
        val start = sat.minusDays(10).toEpochDay()
        return AppData(
            members = listOf(mom, son),
            meds = listOf(
                Med("b", "m", "비타민 B", times = listOf(DoseTime(Slot.MORNING)), startDay = start),
                Med("al", "m", "알레르기 약", times = listOf(DoseTime(Slot.MORNING), DoseTime(Slot.BEDTIME)), startDay = start),
                Med("o", "m", "오메가3", times = listOf(DoseTime(minute = 13 * 60)), days = 0b001_1111, startDay = start), // 평일
                Med("v", "s", "비타민", times = listOf(DoseTime(Slot.MORNING)), startDay = start),
            ),
        )
    }

    private fun takeAll(d: AppData, date: LocalDate, memberId: String? = null): AppData =
        Schedule.markTaken(d, Schedule.dosesOn(d, date, memberId).map { it.key }, 1L)

    @Test
    fun weekdayOnlyMedSkippedOnWeekend() {
        val d = base()
        assertEquals(3, Schedule.dosesOn(d, sat, "m").size)
        assertEquals(4, Schedule.dosesOn(d, sat.minusDays(1), "m").size) // 금요일
    }

    @Test
    fun progressCountsPerMember() {
        var d = base()
        val first = Schedule.dosesOn(d, sat, "m").first()
        d = Schedule.toggle(d, first.key, 5L)
        assertEquals(Progress(1, 3), Schedule.progress(d, sat, "m"))
        assertEquals(Progress(0, 1), Schedule.progress(d, sat, "s"))
        assertEquals(Progress(1, 4), Schedule.progress(d, sat))
        d = Schedule.toggle(d, first.key, 6L)
        assertEquals(Progress(0, 3), Schedule.progress(d, sat, "m"))
    }

    @Test
    fun dosesSortedByTime() {
        val d = base().copy(settings = Settings(slotMinutes = mapOf(Slot.MORNING to 7 * 60)))
        val mins = Schedule.dosesOn(d, sat.minusDays(1), "m").map { it.minute }
        assertEquals(listOf(420, 420, 780, 1320), mins)
    }

    @Test
    fun streakSkipsTodayIfIncompleteAndCountsBack() {
        var d = base()
        for (i in 1..3) d = takeAll(d, sat.minusDays(i.toLong()))
        assertEquals(3, Schedule.streak(d, sat))
        d = takeAll(d, sat)
        assertEquals(4, Schedule.streak(d, sat))
    }

    @Test
    fun streakBreaksOnMissedDay() {
        var d = base()
        d = takeAll(d, sat.minusDays(1))
        d = takeAll(d, sat.minusDays(3))
        assertEquals(1, Schedule.streak(d, sat))
    }

    @Test
    fun streakPerMemberAndDaysWithoutDosesDontBreak() {
        val start = sat.minusDays(10).toEpochDay()
        // 월·수·금만 먹는 약
        var d = AppData(
            members = listOf(son),
            meds = listOf(Med("x", "s", "철분", days = 0b001_0101, startDay = start)),
        )
        d = takeAll(d, sat.minusDays(1)) // 금
        d = takeAll(d, sat.minusDays(3)) // 수
        d = takeAll(d, sat.minusDays(5)) // 월
        assertEquals(3, Schedule.streak(d, sat, "s"))
    }

    @Test
    fun medStartAndEndRespected() {
        val m = Med("a", "m", "x", startDay = sat.toEpochDay(), endDay = sat.plusDays(2).toEpochDay())
        assertFalse(m.activeOn(sat.minusDays(1)))
        assertTrue(m.activeOn(sat))
        assertTrue(m.activeOn(sat.plusDays(1)))
        assertFalse(m.activeOn(sat.plusDays(2)))
    }

    @Test
    fun nextReminderSkipsTakenAndPast() {
        var d = base()
        val now = sat.atTime(9, 0)
        // 아침(8:00)은 지났고 다음은 자기 전 22:00
        assertEquals(sat.atTime(22, 0), Schedule.nextReminder(d, now))
        d = takeAll(d, sat)
        // 오늘 다 먹었으면 내일(일) 아침
        assertEquals(sat.plusDays(1).atTime(8, 0), Schedule.nextReminder(d, now))
        // 약이 없으면 없음
        assertNull(Schedule.nextReminder(AppData(members = listOf(mom)), LocalDateTime.of(2026, 1, 1, 0, 0)))
    }

    @Test
    fun dueAtGroupsByMember() {
        val due = Schedule.dueAt(base(), sat, 8 * 60)
        assertEquals(2, due[mom]?.size)
        assertEquals(1, due[son]?.size)
    }

    @Test
    fun monthProgressStopsAtToday() {
        val mp = Schedule.monthProgress(base(), java.time.YearMonth.of(2026, 12), sat)
        assertEquals(5, mp.size)
        assertEquals(0, mp[LocalDate.of(2026, 12, 1)]?.taken)
    }

    @Test
    fun labels() {
        assertEquals("오전 8:00", formatClock(480))
        assertEquals("오후 12:30", formatClock(750))
        assertEquals("오전 12:05", formatClock(5))
        assertEquals("매일", daysLabel(ALL_DAYS))
        assertEquals("평일", daysLabel(0b001_1111))
        assertEquals("월·수·금", daysLabel(0b001_0101))
    }

    @Test
    fun codecRoundTrip() {
        val d = takeAll(base(), sat).copy(
            settings = Settings(slotMinutes = mapOf(Slot.EVENING to 19 * 60), bigText = true, reminders = false),
        ).let { it.copy(meds = it.meds + Med("e", "s", "끝난 약", amount = "1포", memo = "식후", endDay = 99L)) }
        val back = Codec.decode(Codec.encode(d))
        assertEquals(d, back)
        assertEquals(AppData(), Codec.decode(""))
    }

    @Test
    fun doseTimeKeys() {
        assertEquals(DoseTime(Slot.BEDTIME), DoseTime.parse("S:BEDTIME"))
        assertEquals(DoseTime(minute = 615), DoseTime.parse("T:615"))
        assertNull(DoseTime.parse("T:9999"))
        assertNull(DoseTime.parse("X"))
    }
}

class SampleTest {
    @Test
    fun sampleHasRecentStreak() {
        val now = LocalDate.of(2026, 12, 5)
        val d = AppViewModel.sampleData(AppData(), now)
        assertEquals(3, d.members.size)
        assertTrue(Schedule.streak(d, now) >= 6)
        assertEquals(0, Schedule.progress(d, now).taken)
    }
}
