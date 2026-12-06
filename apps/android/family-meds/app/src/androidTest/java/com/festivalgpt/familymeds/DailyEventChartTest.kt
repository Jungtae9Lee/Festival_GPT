package com.festivalgpt.familymeds

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class DailyEventChartTest {
    @get:Rule
    val rule = createComposeRule()

    private val date = LocalDate.of(2026, 12, 6)
    private val event = DrinkStats.Event(
        DrinkStats.EventKind.MEDICATION,
        "비타민",
        "엄마",
        date.atTime(23, 59, 59).atZone(ZoneId.of("Asia/Seoul")),
    )

    private fun render(events: List<DrinkStats.Event>) {
        rule.setContent {
            FamilyMedsTheme { DailyEventChart(events, date, date) }
        }
    }

    @Test
    fun emptyDayHasNoChartAction() {
        render(emptyList())
        rule.onNodeWithText("이 날은 복약·물·음료 기록이 없어요.").assertIsDisplayed()
        rule.onNodeWithContentDescription("시간선").assertDoesNotExist()
    }

    @Test
    fun untimedLegacyRecordStillAppears() {
        val untimed = event.copy(time = null)
        render(listOf(untimed))
        rule.onNodeWithText(untimed.label(date)).assertIsDisplayed()
        rule.onNodeWithContentDescription("시간선").assertDoesNotExist()
    }

    @Test
    fun sparseDayPinchZoomsAndTapSwitchesBothWays() {
        render(listOf(event))
        rule.onNodeWithContentDescription("시간선").performTouchInput {
            pinch(
                start0 = center - Offset(20f, 0f),
                end0 = center - Offset(90f, 0f),
                start1 = center + Offset(20f, 0f),
                end1 = center + Offset(90f, 0f),
            )
        }
        rule.onNodeWithText("확대 초기화").assertIsDisplayed().performTouchInput { click() }
        rule.onNodeWithContentDescription("시간선").performTouchInput { click() }
        rule.onNodeWithContentDescription("24시간 시계").assertIsDisplayed().performTouchInput { click() }
        rule.onNodeWithContentDescription("시간선").assertIsDisplayed()
        rule.onNodeWithText(event.label(date)).assertIsDisplayed()
    }
}
