package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (round3 P1-2) 숫자로 적은 시각: 화면에 보이는 그대로 검사하고, 틀리면 저장할 값이 없어야 한다. */
class TimeDraftTest {
    private fun p(h: String, m: String, pm: Boolean = false, is24: Boolean = false) = TimeDraft.parse(h, m, pm, is24)

    @Test fun blankFieldsAreErrorsNotLastValue() {
        val r = p("", "30")
        assertFalse(r.valid); assertNull(r.minuteOfDay)
        assertEquals("시를 적어 주세요", r.hourError)
        assertEquals("분을 적어 주세요", p("8", "").minuteError)
        assertEquals("시를 적어 주세요", p("", "").message) // 둘 다 비면 시부터
    }

    @Test fun outOfRangeMinute() {
        val r = p("8", "75")
        assertNull(r.minuteOfDay)
        assertEquals("분은 0~59로 적어 주세요", r.minuteError)
        assertNull(r.hourError)
    }

    @Test fun hourRange12h() {
        assertEquals("시는 1~12로 적어 주세요", p("0", "00").hourError)
        assertEquals("시는 1~12로 적어 주세요", p("13", "00").hourError)
        assertTrue(p("12", "00").valid)
    }

    @Test fun hourRange24h() {
        assertEquals("시는 0~23으로 적어 주세요", p("24", "00", is24 = true).hourError)
        assertEquals(0, p("0", "00", is24 = true).minuteOfDay)
        assertEquals(23 * 60 + 59, p("23", "59", is24 = true).minuteOfDay)
    }

    @Test fun twelveHourConversion() {
        assertEquals(0, p("12", "00", pm = false).minuteOfDay)          // 오전 12시 = 자정
        assertEquals(12 * 60, p("12", "00", pm = true).minuteOfDay)     // 오후 12시 = 정오
        assertEquals(8 * 60 + 5, p("8", "05").minuteOfDay)
        assertEquals(20 * 60 + 5, p("8", "5", pm = true).minuteOfDay)
        assertEquals(20 * 60, p(" 08 ", "00", pm = true).minuteOfDay)
    }

    @Test fun pmIgnoredIn24h() {
        assertEquals(8 * 60, p("8", "00", pm = true, is24 = true).minuteOfDay)
    }

    @Test fun nonDigits() {
        assertEquals("시는 숫자로 적어 주세요", p("8a", "00").hourError)
        assertEquals("분은 숫자로 적어 주세요", p("8", "-1").minuteError)
    }

    @Test fun fillRoundTrips() {
        for (is24 in listOf(true, false)) for (m in listOf(0, 1, 59, 60, 11 * 60 + 59, 12 * 60, 12 * 60 + 30, 23 * 60 + 59)) {
            val (h, mm, pm) = TimeDraft.fill(m, is24)
            assertEquals("m=$m is24=$is24", m, TimeDraft.parse(h, mm, pm, is24).minuteOfDay)
        }
        assertEquals(Triple("12", "00", false), TimeDraft.fill(0, false))
        assertEquals(Triple("8", "05", true), TimeDraft.fill(20 * 60 + 5, false))
    }
}

/** (round3 P3-2) 기록에서 달을 바꿀 때 고르는 날 */
class DayInMonthTest {
    private val today = java.time.LocalDate.of(2026, 12, 6)
    private val first = java.time.LocalDate.of(2026, 9, 1)

    @Test fun sameDayClampedToMonthEnd() {
        val r = dayInMonth(java.time.LocalDate.of(2026, 10, 31), java.time.YearMonth.of(2026, 11), today, first)
        assertEquals(java.time.LocalDate.of(2026, 11, 30), r)
    }

    @Test fun notAfterToday() {
        val r = dayInMonth(java.time.LocalDate.of(2026, 11, 20), java.time.YearMonth.of(2026, 12), today, first)
        assertEquals(today, r)
    }

    @Test fun notBeforeFirstDay() {
        val r = dayInMonth(java.time.LocalDate.of(2026, 10, 15), java.time.YearMonth.of(2026, 8), today, first)
        assertEquals(first, r)
        assertEquals(java.time.LocalDate.of(2026, 10, 6), dayInMonth(today, java.time.YearMonth.of(2026, 10), today, first))
    }
}
