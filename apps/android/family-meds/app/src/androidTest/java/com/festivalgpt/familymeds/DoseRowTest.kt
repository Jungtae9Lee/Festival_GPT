package com.festivalgpt.familymeds

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/**
 * v0.9 round2 리뷰 P1-3: 약 이름·설명을 누르거나 그 위에서 스크롤해도 기록되지 않고,
 * 이름·사람·예정 시각이 담긴 '먹었음' 버튼 하나만 기록한다(48dp 이상). 보통 글자와 아주 큰 글자 모두.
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
        // 누를 수 있는 것은 '먹었음' 버튼 하나뿐
        rule.onAllNodes(hasClickAction()).assertCountEquals(1)
        val label = "엄마 비타민 B ${plannedLabel(dose)}, 먹었음으로 기록"
        rule.onAllNodesWithContentDescription(label).assertCountEquals(1)
        rule.onNodeWithContentDescription(label)
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        rule.waitForIdle()
        assertEquals(1, marks)
    }

    @Test
    fun onlyTheButtonMarks_normalText() = check(TextSize.NORMAL)

    @Test
    fun onlyTheButtonMarks_maxText() = check(TextSize.MAX)
}
