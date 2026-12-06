package com.festivalgpt.familymeds

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * v0.9 round2 리뷰 P1-3: 약 이름·설명을 누르거나 그 위에서 스크롤해도 기록되지 않고,
 * 이름·사람·예정 시각이 담긴 '먹자' 버튼 하나만 기록한다(48dp 이상). 보통 글자와 아주 큰 글자 모두.
 */
@RunWith(AndroidJUnit4::class)
class DoseRowTest {
    @get:Rule
    val rule = createComposeRule()

    private val day = LocalDate.of(2026, 12, 6)
    private val mom = Member("m", "엄마", 0)
    private val data = AppData(
        members = listOf(mom),
        meds = listOf(Med("b", "m", "비타민 B", amount = "1알", times = listOf(DoseTime(Slot.MORNING)), memo = "식후", startDay = day.toEpochDay() - 3)),
    )

    private fun check(size: TextSize) {
        var marks = 0
        val dose = Schedule.dosesOn(data, day).first()
        rule.setContent {
            FamilyMedsTheme(textSize = size) {
                DoseRow(dose, day, day, null, onMark = { marks++ }, onSetTime = {}, onUnmark = {})
            }
        }
        // 이름·설명을 눌러도, 그 위에서 쓸어 올려도 기록되지 않는다
        rule.onNodeWithText("비타민 B", useUnmergedTree = true).performClick()
        rule.onNodeWithText("식후", substring = true, useUnmergedTree = true).performClick()
        rule.onNodeWithText("비타민 B", useUnmergedTree = true).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(0, marks)
        // 누를 수 있는 것은 '먹자' 버튼 하나뿐
        rule.onAllNodes(hasClickAction()).assertCountEquals(1)
        val label = "엄마 비타민 B ${plannedLabel(dose)}, 먹자, 복약 기록"
        rule.onAllNodesWithContentDescription(label).assertCountEquals(1)
        rule.onNodeWithContentDescription(label)
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.waitForIdle()
        assertEquals(1, marks)
    }

    /**
     * (v0.9.9) 먹은 뒤: 작은 '수정' '취소'가 따로 한 줄을 쓰지 않는다.
     * 큰 글자는 '✓ 먹었음'과 같은 줄('복약 완료' 위), 보통 글자는 '복약 완료' 줄 오른쪽 끝. 누르는 곳 48dp, 읽기 이름 '… 시간 수정'·'… 기록 취소'.
     */
    private fun checkTaken(size: TextSize) {
        var cancels = 0
        val dose = Schedule.dosesOn(data, day).first().copy(takenAt = day.atTime(9, 5).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), takenBy = "m")
        rule.setContent {
            FamilyMedsTheme(textSize = size) {
                DoseRow(dose, day, day, mom, onMark = {}, onSetTime = {}, onUnmark = { cancels++ })
            }
        }
        val edit = rule.onNodeWithText("수정", useUnmergedTree = true)
        val cancel = rule.onNodeWithText("취소", useUnmergedTree = true)
        val done = rule.onNodeWithText("복약 완료", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val e = edit.getUnclippedBoundsInRoot()
        val c = cancel.getUnclippedBoundsInRoot()
        // 둘은 같은 줄, '취소'가 오른쪽
        assertEquals(e.top.value, c.top.value, 1f)
        assert(c.left > e.left)
        if (size == TextSize.MAX) assert(e.bottom <= done.top) { "큰 글자: '먹었음' 줄에 있어야 함" }
        else assert(e.top < done.bottom && e.bottom > done.top) { "보통 글자: '복약 완료' 줄에 있어야 함" }
        // (v0.9.11) 화면에는 이름만('엄마'), 읽기는 '엄마가 기록'. '본인이 기록' 글자는 없다
        rule.onAllNodesWithText("본인이 기록", substring = true, useUnmergedTree = true).assertCountEquals(0)
        rule.onAllNodesWithText("가 기록", substring = true, useUnmergedTree = true).assertCountEquals(0)
        // (v0.9.10) 기록한 사람은 '복약 완료' 줄 바로 옆(보통 글자), 큰 글자에서도 그 위로 가지 않는다
        val who = rule.onNodeWithContentDescription("엄마가 기록", useUnmergedTree = true).getUnclippedBoundsInRoot()
        if (size == TextSize.NORMAL) {
            assert(who.top < done.bottom && who.bottom > done.top) { "보통 글자: 기록한 사람이 '복약 완료' 줄에 있어야 함" }
            assert(who.left >= done.right) { "기록한 사람은 '복약 완료' 오른쪽" }
        } else assert(who.top >= done.top)
        assertEquals("엄마 비타민 B 복약 시간 수정", doseEditTimeA11y(dose))
        assertEquals("엄마 비타민 B 기록 취소", doseCancelA11y(dose))
        // 누르는 곳(48dp)은 글자를 감싼 부모 버튼
        rule.onAllNodes(hasClickAction()).assertCountEquals(2)
        rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach {
            assert(it.size.height >= with(rule.density) { 48.dp.roundToPx() })
        }
        cancel.performClick()
        rule.waitForIdle()
        assertEquals(1, cancels)
    }

    @Test
    fun takenActionsShareRow_normalText() = checkTaken(TextSize.NORMAL)

    @Test
    fun takenActionsShareRow_maxText() = checkTaken(TextSize.MAX)

    @Test
    fun onlyTheButtonMarks_normalText() = check(TextSize.NORMAL)

    @Test
    fun onlyTheButtonMarks_maxText() = check(TextSize.MAX)

    /** (v0.9.10) 좁은 칸·큰 글자: 기록한 사람이 다음 줄 맨 앞으로 내려가고 구분점 '·'은 그리지 않는다. */
    @Test
    fun recorderWrapsWithoutDot_narrow() {
        val dose = Schedule.dosesOn(data, day).first().copy(takenAt = day.atTime(9, 5).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), takenBy = "m")
        rule.setContent {
            FamilyMedsTheme(textSize = TextSize.MAX) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(240.dp)) {
                    TakenInfo(dose, day, mom, onEditTime = {}, onCancel = {}, actionsHere = false)
                }
            }
        }
        val done = rule.onNodeWithText("복약 완료", substring = true, useUnmergedTree = true).getUnclippedBoundsInRoot()
        val who = rule.onNodeWithContentDescription("엄마가 기록", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assert(who.top >= done.bottom) { "좁으면 기록한 사람은 다음 줄" }
        val dots = rule.onAllNodesWithText("·", useUnmergedTree = true).fetchSemanticsNodes()
        assert(dots.none { it.layoutInfo.isPlaced }) { "줄바꿈되면 '·'은 그리지 않음" }
    }

    /**
     * (v0.9.11) 기록 탭 복약 카드(왼쪽 사람 아바타, 폭 411dp 휴대폰 = StyleCard 바깥 여백 16dp 안쪽 카드 379dp), 기본 글자:
     * '✓ 복약 완료 · 오후 12:30 · (아바타) 정태'가 한 줄. 화면에는 이름만, 읽기 이름은 '정태가 기록'.
     */
    @Test
    fun historyRecorderFitsOneLine_normalText() {
        val dad = Member("d", "정태", 1, AvatarKind.PERSON.id)
        val at = day.atTime(12, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val dose = Schedule.dosesOn(data, day).first().copy(takenAt = at, takenBy = "d")
        rule.setContent {
            FamilyMedsTheme(textSize = TextSize.NORMAL) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.width(411.dp)) {
                    StyleCard(inner = false) {
                        DoseRow(dose, day, day, dad, onMark = {}, onSetTime = {}, onUnmark = {}, showMember = true, hPad = 16.dp)
                    }
                }
            }
        }
        val done = rule.onNodeWithText("복약 완료 · 오후 12:30", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val who = rule.onNodeWithContentDescription("정태가 기록", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val edit = rule.onNodeWithText("수정", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assert(who.top < done.bottom && who.bottom > done.top) { "기록 탭에서도 기록한 사람이 '복약 완료' 줄에: done=$done who=$who edit=$edit cancel=${rule.onNodeWithText("취소", useUnmergedTree = true).getUnclippedBoundsInRoot()} dot=${rule.onAllNodesWithText("·", useUnmergedTree = true).fetchSemanticsNodes().map { it.size }}" }
        assert(who.right <= edit.left) { "기록한 사람이 '수정'과 겹치면 안 됨" }
        rule.onAllNodesWithText("가 기록", substring = true, useUnmergedTree = true).assertCountEquals(0)
    }
}
