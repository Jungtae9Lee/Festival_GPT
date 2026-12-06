package com.festivalgpt.familymeds

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** v0.9 round2 리뷰 P2: 달력 낭독, 오전/오후 표시, 약 등록 요약, 다크 대비 */
class Round2UiTest {
    private val day = LocalDate.of(2026, 12, 6) // 일요일

    @Test
    fun calendarCellReadsFullDateAndState() {
        assertEquals("12월 6일 일요일, 오늘, 선택됨, 5개 중 2개 먹음", dayCellLabel(day, Progress(2, 5), true, true, false))
        assertEquals("12월 5일 토요일, 챙길 것 없음", dayCellLabel(day.minusDays(1), Progress(0, 0), false, false, false))
        assertEquals("12월 7일 월요일, 아직 오지 않은 날", dayCellLabel(day.plusDays(1), null, false, false, true))
    }

    @Test
    fun doseRecordActionsReadWhoWhatAndAction() {
        // (v0.9.9) 보이는 글은 작은 '수정' '취소', 읽기 이름은 누구의 어떤 약인지 + '시간 수정' / '기록 취소'
        val d = Dose(Member("r", "로운"), Med("i", "r", "철분", amount = "2알"), DoseTime(minute = 20 * 60), 20 * 60, "k", takenAt = 1L)
        assertEquals("로운 철분 복약 시간 수정", doseEditTimeA11y(d))
        assertEquals("로운 철분 기록 취소", doseCancelA11y(d))
    }

    @Test
    fun slotTimesKeepAmPm() {
        val s = Settings(slotMinutes = mapOf(Slot.EVENING to 8 * 60))
        // 저녁을 실수로 오전 8시로 바꿨으면 그대로 드러난다
        assertEquals("저녁 오전 8:00", timeLabel(DoseTime(Slot.EVENING), s))
        assertEquals("오후 1:05", timeLabel(DoseTime(minute = 13 * 60 + 5), s))
    }

    @Test
    fun medSummaryNearCta() {
        val s = Settings(slotMinutes = mapOf(Slot.MORNING to 8 * 60, Slot.EVENING to 19 * 60))
        assertEquals(
            "매일 · 아침 오전 8:00, 저녁 오후 7:00 · 1알",
            medSummary(listOf(DoseTime(Slot.EVENING), DoseTime(Slot.MORNING)), ALL_DAYS, "1알", s),
        )
        assertEquals("평일 · 오후 1:00", medSummary(listOf(DoseTime(minute = 13 * 60)), 0b001_1111, " ", s))
    }

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    @Test
    fun dangerButtonAndInputEdgesHaveContrastInEveryStyle() {
        for (style in AppStyle.entries) for (dark in listOf(false, true)) {
            val p = paletteFor(style, dark)
            val tag = "$style dark=$dark"
            assertTrue("$tag 위험 버튼 ${contrast(p.danger, p.onDanger)}", contrast(p.danger, p.onDanger) >= 4.5f)
            assertTrue("$tag 입력 경계/카드 ${contrast(p.outline, p.surface)}", contrast(p.outline, p.surface) >= 3f)
            assertTrue("$tag 입력 경계/채운 칸 ${contrast(p.outline, p.paper2)}", contrast(p.outline, p.paper2) >= 3f)
            assertTrue("$tag 오류 경계 ${contrast(p.danger, p.surface)}", contrast(p.danger, p.surface) >= 3f)
        }
    }

    @Test
    fun undoSnacksAreNeverSilentlyReplaced() {
        val done = mutableListOf<String>()
        var q = SnackQueue.State()
        q = SnackQueue.push(q, SnackMsg("A 기록했어요", "되돌리기", { done += "A" }, id = 1))
        q = SnackQueue.push(q, SnackMsg("B 기록했어요", "되돌리기", { done += "B" }, id = 2))
        // 두 되돌리기는 하나로 묶인다 — 나중 것부터 되돌림
        assertEquals("B 기록했어요 외 1건", q.current!!.text)
        assertEquals("모두 되돌리기", q.current!!.action)
        q.current!!.onAction!!()
        assertEquals(listOf("B", "A"), done)
        // 그냥 안내는 되돌리기를 덮지 않고 뒤에 선다
        q = SnackQueue.push(q, SnackMsg("이미 가족이 먼저 기록했어요", id = 3))
        assertEquals(2L, q.current!!.id)
        q = SnackQueue.pop(q, 2)
        assertEquals("이미 가족이 먼저 기록했어요", q.current!!.text)
        // 그냥 안내끼리는 새 것으로
        q = SnackQueue.push(q, SnackMsg("저장했어요", id = 4))
        assertEquals(4L, q.current!!.id)
        // 다른 id로 닫으려 하면 그대로
        assertEquals(q, SnackQueue.pop(q, 99))
        assertEquals(null, SnackQueue.pop(q, 4).current)
    }

    @Test
    fun undoExplainsRemoteChange() {
        assertEquals("이미 가족이 고친 기록이에요", UndoText.alreadyChanged(123L))
        assertEquals("이미 가족이 지운 기록이에요", UndoText.alreadyChanged(null))
    }
}
