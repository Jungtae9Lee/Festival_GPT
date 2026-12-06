package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.7: 스타일 3종 저장 값, 글자 크기 슬라이더 위치 */
class StyleTest {
    @Test fun styleIdsMatchSpec() {
        assertEquals(listOf("rounded", "outlined", "bold"), AppStyle.entries.map { it.id })
        AppStyle.entries.forEach { assertEquals(it, AppStyle.parse(it.id)) }
    }

    /** 예전(v0.6 이하) 데이터·모르는 값은 1번(기본 · 둥근 카드) */
    @Test fun oldOrUnknownStyleFallsBackToRounded() {
        assertEquals(AppStyle.ROUNDED, Settings().style)
        assertEquals(AppStyle.ROUNDED, Codec.decode("""{"settings":{"font":"jua","textSize":"LARGE"}}""").settings.style)
        assertEquals(AppStyle.ROUNDED, Codec.decode("""{"settings":{"style":"neon"}}""").settings.style)
        assertEquals(AppStyle.OUTLINED, Codec.decode("""{"settings":{"style":"outlined"}}""").settings.style)
    }

    /** 스타일은 이 휴대폰에만: 가족 공유 문서로 나가지 않는다 */
    @Test fun styleIsNotSynced() {
        val base = AppData()
        assertTrue(FamilySchema.diff(base, base.copy(settings = base.settings.copy(style = AppStyle.BOLD)), "u").isEmpty())
    }

    @Test fun sliderStepsCoverAllSizesInOrder() {
        assertEquals(5, TextSize.entries.size)
        TextSize.entries.forEachIndexed { i, t ->
            assertEquals(t, TextSize.atSlider(i.toFloat()))
            assertEquals(i.toFloat(), t.sliderValue)
        }
        // 손가락 위치는 가까운 단계로, 범위 밖은 양 끝으로
        assertEquals(TextSize.LARGE, TextSize.atSlider(2.4f))
        assertEquals(TextSize.XLARGE, TextSize.atSlider(2.6f))
        assertEquals(TextSize.SMALL, TextSize.atSlider(-3f))
        assertEquals(TextSize.MAX, TextSize.atSlider(9f))
        // 단계가 커질수록 글자도 커진다
        assertTrue(TextSize.entries.zipWithNext().all { (a, b) -> a.scale < b.scale })
    }
}
