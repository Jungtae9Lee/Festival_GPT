package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.8: 기본 시각 마이그레이션, 약 이름 칩 추가·숨김·복원 */
class NameChipsTest {
    @Test fun newDefaultSlotTimes() {
        val s = Settings()
        assertEquals(9 * 60, s.slotMinute(Slot.MORNING))
        assertEquals(12 * 60 + 30, s.slotMinute(Slot.LUNCH))
        assertEquals(20 * 60, s.slotMinute(Slot.EVENING))
        assertEquals(22 * 60, s.slotMinute(Slot.BEDTIME))
        assertEquals(SlotDefaults.CURRENT, s.slotDefaults)
    }

    @Test fun migrateMovesOldDefaultsKeepsCustom() {
        val old = Settings(
            slotMinutes = mapOf(Slot.MORNING to 480, Slot.LUNCH to 13 * 60, Slot.EVENING to 1110, Slot.BEDTIME to 22 * 60),
            slotDefaults = 1,
        )
        val m = SlotDefaults.migrate(old)
        assertEquals(540, m.slotMinute(Slot.MORNING)) // 옛 기본 8:00 → 9:00
        assertEquals(13 * 60, m.slotMinute(Slot.LUNCH)) // 직접 바꾼 값 유지
        assertEquals(1200, m.slotMinute(Slot.EVENING)) // 옛 기본 6:30 → 8:00
        assertEquals(22 * 60, m.slotMinute(Slot.BEDTIME))
        assertEquals(mapOf(Slot.LUNCH to 13 * 60), m.slotMinutes)
        assertEquals(SlotDefaults.CURRENT, m.slotDefaults)
        // 한 번만: 이후 사용자가 일부러 8:00을 골라도 그대로
        val again = m.copy(slotMinutes = m.slotMinutes + (Slot.MORNING to 480))
        assertEquals(480, SlotDefaults.migrate(again).slotMinute(Slot.MORNING))
    }

    @Test fun migrateEmptyMapUsesNewDefaults() {
        val m = SlotDefaults.migrate(Settings(slotDefaults = 1))
        assertEquals(540, m.slotMinute(Slot.MORNING))
        assertEquals(1200, m.slotMinute(Slot.EVENING))
    }

    @Test fun oldJsonDecodesAsVersion1AndMigrates() {
        val v07 = """{"v":2,"members":[],"meds":[],"intakes":{},"settings":{"reminders":true,"slots":{"MORNING":480,"EVENING":1140}}}"""
        val d = Codec.decode(v07)
        assertEquals(1, d.settings.slotDefaults)
        val m = SlotDefaults.migrate(d.settings)
        assertEquals(540, m.slotMinute(Slot.MORNING))
        assertEquals(1140, m.slotMinute(Slot.EVENING)) // 7:00 PM은 직접 정한 값
        // 새로 저장한 것은 다시 마이그레이션하지 않음
        assertEquals(SlotDefaults.CURRENT, Codec.decode(Codec.encode(d.copy(settings = m))).settings.slotDefaults)
    }

    @Test fun slotMedFollowsNewDefault() {
        val mem = Member("a", "엄마")
        val med = Med("m", "a", "비타민", times = listOf(DoseTime(Slot.MORNING), DoseTime(minute = 480)))
        val d = AppData(listOf(mem), listOf(med), settings = SlotDefaults.migrate(Settings(slotMinutes = mapOf(Slot.MORNING to 480), slotDefaults = 1)))
        val minutes = Schedule.dosesOn(d, java.time.LocalDate.of(2026, 12, 7)).map { it.minute }.sorted()
        assertEquals(listOf(480, 540), minutes) // 고정 시각 8:00은 그대로, '아침'은 9:00
    }

    @Test fun pickingDefaultClearsOverride() {
        val s = SlotDefaults.set(Settings(slotMinutes = mapOf(Slot.MORNING to 420)), Slot.MORNING, 540)
        assertFalse(Slot.MORNING in s.slotMinutes)
        assertEquals(mapOf(Slot.EVENING to 1140), SlotDefaults.set(Settings(), Slot.EVENING, 1140).slotMinutes)
    }

    @Test fun presetsHaveMytaminNoLutein() {
        assertTrue("마이타민" in NameChips.PRESETS)
        assertFalse("루테인" in NameChips.PRESETS)
        assertEquals(NameChips.PRESETS, NameChips.visible(AppData()))
    }

    @Test fun customNameAddedAndShown() {
        val s = NameChips.remember(Settings(), "  홍삼   스틱 ")
        assertEquals(listOf("홍삼 스틱"), s.customNames)
        assertTrue("홍삼 스틱" in NameChips.visible(AppData(settings = s)))
        // 기본 이름이나 이미 있는 이름은 중복으로 넣지 않음
        assertEquals(listOf("홍삼 스틱"), NameChips.remember(NameChips.remember(s, "유산균"), "홍삼 스틱").customNames)
    }

    @Test fun familyMedNamesAppear() {
        val d = AppData(meds = listOf(Med("m", "a", "아연")))
        assertTrue("아연" in NameChips.visible(d))
        assertEquals(1, NameChips.visible(d.copy(meds = d.meds + Med("n", "b", "유산균"))).count { it == "유산균" })
    }

    @Test fun hideAndRestore() {
        var s = NameChips.remember(Settings(), "홍삼")
        s = NameChips.hide(s, "철분")
        s = NameChips.hide(s, "홍삼")
        val v = NameChips.visible(AppData(settings = s))
        assertFalse("철분" in v); assertFalse("홍삼" in v)
        // 숨겨도 등록된 약은 그대로
        val withMed = AppData(meds = listOf(Med("m", "a", "철분")), settings = s)
        assertEquals("철분", withMed.meds.single().name)
        assertFalse("철분" in NameChips.visible(withMed))
        // 하나 되살리기
        assertTrue("홍삼" in NameChips.visible(AppData(settings = NameChips.restore(s, "홍삼"))))
        // 기본 목록 되돌리기: 기본 이름만 다시, 직접 추가한 숨김은 그대로
        val r = NameChips.restorePresets(s)
        assertTrue("철분" in NameChips.visible(AppData(settings = r)))
        assertFalse("홍삼" in NameChips.visible(AppData(settings = r)))
        // 숨긴 이름을 다시 적어 저장하면 보인다
        assertTrue("홍삼" in NameChips.visible(AppData(settings = NameChips.remember(s, "홍삼"))))
    }

    @Test fun namesSurviveCodecRoundTrip() {
        val s = NameChips.hide(NameChips.remember(Settings(), "홍삼"), "루테인")
        val back = Codec.decode(Codec.encode(AppData(settings = s))).settings
        assertEquals(listOf("홍삼"), back.customNames)
        assertEquals(setOf("루테인"), back.hiddenNames)
    }

    @Test fun localNameListNotSentToFamily() {
        val base = AppData(family = FamilyLink("f"))
        val ops = FamilySchema.diff(base, base.copy(settings = NameChips.hide(NameChips.remember(base.settings, "홍삼"), "철분")), "u")
        assertTrue(ops.isEmpty())
    }

    @Test fun eulReul() {
        assertEquals("을", josaEulReul("철분"))
        assertEquals("를", josaEulReul("마이타민 비타"))
        assertEquals("을", josaEulReul("오메가3"))
        assertEquals("를", josaEulReul("비타민 B"))
    }
}
