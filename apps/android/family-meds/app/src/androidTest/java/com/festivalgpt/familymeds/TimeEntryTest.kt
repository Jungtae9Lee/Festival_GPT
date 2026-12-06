package com.festivalgpt.familymeds

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * (round3 리뷰 P1-2) 숫자로 입력: 분을 75로 바꾸거나 지우면 '저장'이 꺼지고, 키보드 '완료'도 저장하지 않는다.
 * 이유는 칸 아래에서 읽힌다(error 의미). 올바르게 고치면 화면의 값 그대로 저장된다.
 */
@RunWith(AndroidJUnit4::class)
class TimeEntryTest {
    @get:Rule
    val rule = createComposeRule()

    private fun fields() = rule.onAllNodes(hasSetTextAction())

    @Test
    fun invalidMinuteBlocksSaveAndDone() {
        var picked: Int? = null
        rule.setContent {
            FamilyMedsTheme {
                TimePickDialog(9 * 60, "먹는 시각", onDismiss = {}, confirm = "추가") { picked = it }
            }
        }
        rule.onNodeWithText("숫자로 입력").performClick()
        rule.waitForIdle()
        // 시·분 칸에 09:00이 채워져 있다
        val minute = fields()[1]
        minute.performTextReplacement("75")
        rule.waitForIdle()
        rule.onNodeWithText("추가").assertIsNotEnabled()
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Error, "분은 0~59로 적어 주세요"))
            .fetchSemanticsNodes().let { assertEquals(true, it.isNotEmpty()) }
        // 키보드 '완료'도 같은 검사 → 저장 안 됨
        minute.performImeAction()
        rule.waitForIdle()
        assertNull(picked)

        // 비우면 '분을 적어 주세요'
        minute.performTextReplacement("")
        rule.waitForIdle()
        rule.onNodeWithText("추가").assertIsNotEnabled()
        rule.onAllNodes(hasText("분을 적어 주세요")).fetchSemanticsNodes().let { assertEquals(true, it.isNotEmpty()) }

        // 고치면 화면 값 그대로 저장
        minute.performTextReplacement("45")
        rule.waitForIdle()
        rule.onNodeWithText("추가").assertIsEnabled().performClick()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        assertEquals(9 * 60 + 45, picked)
    }

    @Test
    fun hourOutOfRangeBlocks() {
        var picked: Int? = null
        rule.setContent {
            FamilyMedsTheme { TimePickDialog(20 * 60, "시각", onDismiss = {}) { picked = it } }
        }
        rule.onNodeWithText("숫자로 입력").performClick()
        rule.waitForIdle()
        val hour = fields()[0]
        hour.performTextReplacement("")
        rule.waitForIdle()
        rule.onNodeWithText("저장").assertIsNotEnabled()
        hour.performTextReplacement("8")
        rule.waitForIdle()
        rule.onNodeWithText("저장").assertIsEnabled()
        fields()[1].performImeAction() // 완료 = 저장과 같은 검사, 올바르면 저장
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
        // 기기 설정이 12시간제면 오후 8시(처음 값의 오후가 유지), 24시간제면 8시
        val is24 = android.text.format.DateFormat.is24HourFormat(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals(if (is24) 8 * 60 else 20 * 60, picked)
    }
}
