package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v0.9 실행 취소(스낵바 '되돌리기')와 새 문구 도우미 */
class UndoTest {
    private val day = LocalDate.of(2026, 12, 5)
    private val today = day.toEpochDay()
    private val mom = Member("m", "엄마", 0)
    private val son = Member("s", "아들", 1)

    private fun base(start: Long = today - 10): AppData = AppData(
        members = listOf(mom, son),
        meds = listOf(
            Med("b", "m", "비타민 B", amount = "1알", times = listOf(DoseTime(Slot.MORNING)), memo = "식후", startDay = start),
            Med("v", "s", "비타민", times = listOf(DoseTime(minute = 13 * 60 + 5)), amount = "", startDay = start),
        ),
    )

    private fun dose(d: AppData, medId: String, date: LocalDate = day) = Schedule.dosesOn(d, date).first { it.med.id == medId }

    @Test
    fun undoMarkRemovesOnlyTheSameRecord() {
        val d0 = base()
        val k = dose(d0, "b").key
        val d1 = Schedule.markTaken(d0, listOf(k), 100L, "s")
        assertEquals(d0.intakes, Schedule.undoMark(d1, k, 100L).intakes)
        assertFalse(k in Schedule.undoMark(d1, k, 100L).checkedBy)
        // 그사이 시간을 고쳤으면 되돌리기가 지우지 않는다
        val edited = Schedule.setTakenAt(d1, k, 200L)
        assertEquals(200L, Schedule.undoMark(edited, k, 100L).intakes[k])
    }

    @Test
    fun restoreBringsBackTimeAndRecorder() {
        val k = dose(base(), "b").key
        val marked = Schedule.markTaken(base(), listOf(k), 100L, "s")
        val cancelled = Schedule.unmark(marked, k)
        val back = Schedule.restore(cancelled, k, 100L, "s")
        assertEquals(100L, back.intakes[k])
        assertEquals("s", back.checkedBy[k])
        // 그새 새로 기록했으면 덮지 않는다
        val again = Schedule.markTaken(cancelled, listOf(k), 300L, "m")
        assertEquals(300L, Schedule.restore(again, k, 100L, "s").intakes[k])
        assertEquals("m", Schedule.restore(again, k, 100L, "s").checkedBy[k])
        // 기록한 사람을 모르면(로컬) 기록만
        assertNull(Schedule.restore(cancelled, k, 100L, null).checkedBy[k])
    }

    @Test
    fun removeMedWithHistoryEndsTodayAndUndoRestores() {
        val d0 = base()
        val past = dose(d0, "b", day.minusDays(1)).key
        val withHistory = Schedule.markTaken(d0, listOf(past), 50L, "m")
        val (removed, snap) = MedRemoval.remove(withHistory, "b", today)
        assertNotNull(snap)
        assertEquals(today, removed.meds.first { it.id == "b" }.endDay)
        assertEquals(50L, removed.intakes[past]) // 지난 기록은 남는다
        assertTrue(Schedule.dosesOn(removed, day).none { it.med.id == "b" })
        val back = MedRemoval.restore(removed, snap!!)
        assertEquals(withHistory.meds, back.meds)
        assertEquals(withHistory.intakes, back.intakes)
        assertEquals(withHistory.checkedBy, back.checkedBy)
    }

    @Test
    fun removeNewMedDeletesAndUndoPutsBack() {
        val d0 = base(start = today)
        val k = dose(d0, "b").key
        val marked = Schedule.markTaken(d0, listOf(k), 70L, "m")
        val (removed, snap) = MedRemoval.remove(marked, "b", today)
        assertTrue(removed.meds.none { it.id == "b" })
        assertFalse(k in removed.intakes)
        val back = MedRemoval.restore(removed, snap!!)
        assertTrue(back.meds.any { it.id == "b" && it.endDay == null })
        assertEquals(70L, back.intakes[k])
        assertEquals("m", back.checkedBy[k])
    }

    @Test
    fun removeUnknownMedIsNoop() {
        val d0 = base()
        val (same, snap) = MedRemoval.remove(d0, "nope", today)
        assertEquals(d0, same)
        assertNull(snap)
    }

    @Test
    fun dayChoiceLabels() {
        assertEquals("오늘", dayChoiceLabel(day, day))
        assertEquals("어제", dayChoiceLabel(day.minusDays(1), day))
        assertEquals("그제", dayChoiceLabel(day.minusDays(2), day))
        assertEquals("내일", dayChoiceLabel(day.plusDays(1), day))
        assertEquals("11월 30일", dayChoiceLabel(LocalDate.of(2026, 11, 30), day))
    }

    @Test
    fun doseMetaJoinsOnlyFilledParts() {
        val d = base()
        val b = dose(d, "b")
        assertEquals("아침 ${formatClock(b.minute)} · 1알 · 식후", doseMeta(b))
        assertEquals("엄마 · 아침 ${formatClock(b.minute)} · 1알 · 식후", doseMeta(b, showMember = true))
        assertEquals("오후 1:05", doseMeta(dose(d, "v")))
    }

    @Test
    fun markMessages() {
        val d0 = base()
        val b = dose(d0, "b")
        val v = dose(d0, "v")
        // 엄마는 하나뿐이라 다 챙김
        val d1 = Schedule.markTaken(d0, listOf(b.key), 1L)
        assertEquals("엄마 오늘 것을 다 챙겼어요", AppViewModel.markMessage(d0, d1, b, day))
        // 마지막 하나를 챙기면 가족 모두
        val d2 = Schedule.markTaken(d1, listOf(v.key), 2L)
        assertEquals("오늘 우리 가족 모두 다 챙겼어요", AppViewModel.markMessage(d1, d2, v, day))
        // 아직 남았으면 무엇을 기록했는지
        val two = d0.copy(meds = d0.meds + Med("c", "m", "비타민 C", times = listOf(DoseTime(Slot.MORNING)), startDay = today - 10))
        val bb = dose(two, "b")
        val t1 = Schedule.markTaken(two, listOf(bb.key), 1L)
        assertEquals("엄마 · 비타민 B 기록했어요", AppViewModel.markMessage(two, t1, bb, day))
    }
}
