package com.festivalgpt.familymeds

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DrinkTest {
    private val day = LocalDate.of(2026, 12, 6)
    private val first = Drink("coffee_12345678-1234-1234-1234-123456789abc", "mom", day.toEpochDay(), "물", 1796544000000, "mom")
    private val second = first.copy(id = "coffee_12345678-1234-1234-1234-123456789abd")
    private val local = AppData(members = listOf(Member("mom", "엄마")))

    @Test fun choicesRememberCustomAndSkipHiddenTypes() {
        val chosen = DrinkChoices().choose("  보리차   따뜻한  ")
        assertEquals("보리차 따뜻한", chosen.selected)
        val hidden = chosen.copy(hidden = setOf("보리차 따뜻한", "아이스 아메리카노"))
        assertEquals("따뜻한 아메리카노", hidden.selected)
        assertEquals("보리차 따뜻한", hidden.choose("보리차 따뜻한").selected)
        assertNull(DrinkChoices(hidden = DrinkChoices.PRESETS.toSet()).selected)
    }

    @Test fun storageKeepsMultipleGlassesAndReadsPreviousVersion() {
        val data = local.copy(
            settings = Settings(drinkChoices = DrinkChoices().choose("물")),
            drinks = listOf(first, second).associateBy { it.id },
        )
        assertEquals(data, Codec.decode(Codec.encode(data)))
        assertTrue(Codec.decode("""{"v":2,"settings":{}}""").drinks.isEmpty())
        assertEquals(Progress(0, 0), Schedule.progress(data, day))
        assertNull(Schedule.nextReminder(data, day.atStartOfDay()))
    }

    @Test fun syncMigratesGlassesIndependentlyAndChangesOnlyTime() {
        val one = local.copy(drinks = mapOf(first.id to first))
        val two = one.copy(drinks = one.drinks + (second.id to second))
        val creates = FamilySchema.migration(two, "uid").filterIsInstance<FamilySchema.Op.Create>()
        assertEquals(listOf(first, second), creates.map { FamilySchema.drinkFrom(it.id, it.data) })
        assertTrue(creates.all { FamilySchema.doseFrom(it.data) == null })

        val edited = first.copy(at = first.at + 60000)
        val ops = FamilySchema.diff(two, one.copy(drinks = mapOf(edited.id to edited)), "uid")
        assertEquals(listOf(
            FamilySchema.Op.Update(FamilySchema.LOGS, first.id, mapOf("at" to edited.at)),
            FamilySchema.Op.Delete(FamilySchema.LOGS, second.id),
        ), ops)

        val old = first.copy(id = "coffee_old", day = first.day - 50)
        val merged = FamilySchema.merge(two.copy(drinks = two.drinks + (old.id to old)),
            FamilySchema.Remote(windowStart = first.day - 44, drinks = mapOf(edited.id to edited)))
        assertEquals(mapOf(old.id to old, edited.id to edited), merged.drinks)
    }

    @Test fun retryDoesNotOverwriteAnotherVersionOfTheSameGlass() {
        val op = FamilySchema.Op.Create(FamilySchema.LOGS, first.id, FamilySchema.drinkDoc(first, "uid"))
        val failure = SyncRepair.Failure("family", op, "음료 기록", "물", null, SyncRepair.Reason.REJECTED, first.at)
        val other = FamilySchema.drinkDoc(first.copy(type = "라떼"), "other-uid")
        assertEquals(SyncRepair.Plan.RETRY, SyncRepair.plan(failure, null))
        assertEquals(SyncRepair.Plan.ALREADY_DONE, SyncRepair.plan(failure, op.data))
        assertEquals(SyncRepair.Plan.CHANGED_BY_FAMILY, SyncRepair.plan(failure, other))
        assertEquals(SyncRepair.CreateOutcome.REJECTED, SyncRepair.createDenied(op, other, false))
        assertEquals(SyncRepair.CreateOutcome.DUPLICATE, SyncRepair.createDenied(op, op.data, false))
    }
}
