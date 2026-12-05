package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SyncTest {
    private val day = LocalDate.of(2026, 12, 5)
    private val mom = Member("mom", "엄마", 0)
    private val son = Member("son", "아들", 4, "👦")
    private val vit = Med("vit", "son", "어린이 비타민", "2알", listOf(DoseTime(Slot.MORNING), DoseTime(minute = 13 * 60 + 30)), startDay = 20000)
    private val base = AppData(members = listOf(mom, son), meds = listOf(vit))
    private val key = Schedule.intakeKey(day, "vit", DoseTime(Slot.MORNING))

    @Test
    fun personAndMedRoundTrip() {
        val (m, order) = FamilySchema.personFrom("son", FamilySchema.personDoc(son, 3))
        assertEquals(son, m)
        assertEquals(3, order)
        val archived = vit.copy(endDay = 20500, days = 0b001_0101, memo = "식후")
        assertEquals(archived, FamilySchema.medFrom("vit", FamilySchema.medDoc(archived)))
        assertEquals(vit, FamilySchema.medFrom("vit", FamilySchema.medDoc(vit)))
    }

    @Test
    fun doseLogRoundTripKeepsWhoChecked() {
        val doc = FamilySchema.doseLogDoc(key, "son", 123L, "mom", "uid-a")!!
        assertEquals("dose", doc["kind"])
        assertEquals(day.toEpochDay(), doc["day"])
        assertEquals("son", doc["memberId"])
        assertEquals(Triple(key, 123L, "mom"), FamilySchema.doseFrom(doc))
        // 문서 id는 보안 규칙과 같은 모양: "{day}_{medId}_{time}"
        assertEquals("${day.toEpochDay()}_vit_S:MORNING", FamilySchema.logId(key))
        // 앞으로 추가될 다른 종류 기록은 복용으로 읽지 않는다
        assertNull(FamilySchema.doseFrom(doc + ("kind" to "coffee")))
        assertNull(FamilySchema.doseLogDoc("bad-key", "son", 1L, null, "u"))
    }

    @Test
    fun toggleRecordsWhoCheckedAndUncheckClears() {
        val d = Schedule.toggle(base, key, 5L, "mom")
        val dose = Schedule.dosesOn(d, day, "son").first { it.key == key }
        assertEquals("mom", dose.takenBy)
        val off = Schedule.toggle(d, key, 6L, "mom")
        assertFalse(key in off.intakes)
        assertFalse(key in off.checkedBy)
    }

    @Test
    fun markTakenKeepsFirstChecker() {
        val d = Schedule.markTaken(base, listOf(key), 1L, "mom")
        val again = Schedule.markTaken(d, listOf(key), 9L, "son")
        assertEquals(1L, again.intakes[key])
        assertEquals("mom", again.checkedBy[key])
    }

    @Test
    fun diffProducesOnlyChangedDocs() {
        val withCheck = Schedule.toggle(base, key, 5L, "mom")
        val ops = FamilySchema.diff(base, withCheck, "uid-a")
        assertEquals(1, ops.size)
        val create = ops.single() as FamilySchema.Op.Create
        assertEquals(FamilySchema.LOGS, create.collection)
        assertEquals("son", create.data["memberId"])
        assertEquals("mom", create.data["by"])
        assertEquals("uid-a", create.data["byUid"])

        val unchecked = FamilySchema.diff(withCheck, base, "uid-a")
        assertEquals(listOf<FamilySchema.Op>(FamilySchema.Op.Delete(FamilySchema.LOGS, FamilySchema.logId(key))), unchecked)

        // 이름 바꾸기 → 그 사람 문서 하나. 순서 바꾸기 → 두 사람 문서.
        val renamed = base.copy(members = listOf(mom.copy(name = "어머니"), son))
        assertEquals(listOf("mom"), FamilySchema.diff(base, renamed, "u").map { it.id })
        val swapped = base.copy(members = listOf(son, mom))
        assertEquals(setOf("mom", "son"), FamilySchema.diff(base, swapped, "u").map { it.id }.toSet())

        // 시간대 변경 → 가족 문서 갱신
        val slots = base.copy(settings = base.settings.copy(slotMinutes = mapOf(Slot.MORNING to 450)))
        val up = FamilySchema.diff(base, slots, "u").single() as FamilySchema.Op.UpdateFamily
        assertEquals(mapOf("MORNING" to 450L), up.fields["slotMinutes"])

        // 기기별 설정(큰 글씨)은 올리지 않는다
        assertTrue(FamilySchema.diff(base, base.copy(settings = base.settings.copy(bigText = true)), "u").isEmpty())
    }

    @Test
    fun migrationUploadsEverything() {
        val d = AppViewModel.sampleData(AppData(), day)
        val ops = FamilySchema.migration(d, "uid-a")
        assertEquals(d.members.size, ops.count { it.collection == FamilySchema.PEOPLE })
        assertEquals(d.meds.size, ops.count { it.collection == FamilySchema.MEDS })
        assertEquals(d.intakes.size, ops.count { it is FamilySchema.Op.Create })
        assertTrue(ops.none { it is FamilySchema.Op.Delete || it is FamilySchema.Op.UpdateFamily })
        // 마이그레이션한 데이터를 다시 원격 상태로 합치면 같은 화면이 나온다
        val remote = FamilySchema.Remote(
            people = d.members.mapIndexed { i, m -> m to i },
            meds = d.meds,
            logs = ops.filterIsInstance<FamilySchema.Op.Create>().mapNotNull { FamilySchema.doseFrom(it.data) }
                .associate { it.first to (it.second to it.third) },
            windowStart = 0,
        )
        val merged = FamilySchema.merge(d.copy(family = FamilyLink("f")), remote)
        assertEquals(Schedule.progress(d, day.minusDays(3)), Schedule.progress(merged, day.minusDays(3)))
        assertEquals(Schedule.streak(d, day), Schedule.streak(merged, day))
    }

    @Test
    fun mergeReplacesWindowAndKeepsOlderHistory() {
        val oldKey = Schedule.intakeKey(day.minusDays(100), "vit", DoseTime(Slot.MORNING))
        val staleKey = Schedule.intakeKey(day.minusDays(1), "vit", DoseTime(Slot.MORNING))
        val local = base.copy(
            intakes = mapOf(oldKey to 1L, staleKey to 2L),
            checkedBy = mapOf(oldKey to "son", staleKey to "son"),
            settings = Settings(bigText = true),
            family = FamilyLink("f", "mom", "우리"),
        )
        val remote = FamilySchema.Remote(
            name = "우리 집",
            slotMinutes = mapOf(Slot.MORNING to 420),
            people = listOf(son to 1, mom to 0, Member("dad", "아빠", 2) to 2),
            meds = listOf(vit),
            logs = mapOf(key to (7L to "mom")), // 어제 기록은 다른 폰에서 해제됨
            windowStart = FamilySchema.windowStart(day.toEpochDay()),
        )
        val m = FamilySchema.merge(local, remote)
        assertEquals(listOf("mom", "son", "dad"), m.members.map { it.id })
        assertEquals(setOf(oldKey, key), m.intakes.keys)
        assertEquals("son", m.checkedBy[oldKey])
        assertEquals("mom", m.checkedBy[key])
        assertEquals(420, m.settings.slotMinute(Slot.MORNING))
        assertTrue(m.settings.bigText) // 기기별 설정 유지
        assertEquals(FamilyLink("f", "mom", "우리 집"), m.family)
    }

    @Test
    fun mergeDayOnlyTouchesThatDay() {
        val other = Schedule.intakeKey(day.minusDays(1), "vit", DoseTime(Slot.MORNING))
        val local = base.copy(intakes = mapOf(other to 1L))
        val m = FamilySchema.mergeDay(local, day.toEpochDay(), listOf(Triple(key, 3L, "mom")))
        assertEquals(setOf(other, key), m.intakes.keys)
        assertEquals("mom", m.checkedBy[key])
    }

    @Test
    fun remindMineOnlyFiltersMembers() {
        val d = base.copy(family = FamilyLink("f", "son"), settings = Settings(remindMineOnly = true))
        assertEquals(listOf("son"), d.forReminders().members.map { it.id })
        // 로컬 모드에서는 그대로 모두
        assertEquals(2, d.copy(family = null).forReminders().members.size)
    }

    @Test
    fun inviteCodes() {
        val r = java.util.Random(1)
        repeat(200) {
            val c = InviteCode.generate(r)
            assertEquals(6, c.length)
            assertTrue(c.matches(Regex("^[2-9A-HJKMNP-Z]{6}$"))) // firestore.rules의 codeOk와 같은 규칙
        }
        assertEquals("ABC234", InviteCode.normalize(" abc-234 "))
        assertNull(InviteCode.normalize("ABC23")) // 짧음
        assertNull(InviteCode.normalize("ABCO12")) // O, 1 은 쓰지 않음
        assertEquals("ABC 234", InviteCode.pretty("ABC234"))
    }

    @Test
    fun codecV2RoundTripAndV1Compat() {
        val d = Schedule.toggle(base, key, 5L, "mom").copy(
            family = FamilyLink("fam", "mom", "우리 가족"),
            settings = Settings(remindMineOnly = true),
        )
        assertEquals(d, Codec.decode(Codec.encode(d)))
        val v1 = """{"v":1,"members":[{"id":"m","name":"엄마","color":0,"icon":""}],"meds":[],"intakes":{"1|a|S:MORNING":5}}"""
        val old = Codec.decode(v1)
        assertNull(old.family)
        assertTrue(old.checkedBy.isEmpty())
        assertEquals(5L, old.intakes["1|a|S:MORNING"])
    }

    @Test
    fun checkerLabelAndJosa() {
        assertEquals("이", josaIGa("민준"))
        assertEquals("가", josaIGa("엄마"))
        assertEquals("가", josaIGa("Dad"))
        val d = Schedule.toggle(base, key, 0L, "mom")
        val dose = Schedule.dosesOn(d, day, "son").first { it.key == key }
        assertTrue(checkerLabel(dose, mom)!!.startsWith("엄마가 체크 · "))
        assertTrue(checkerLabel(dose, son)!!.startsWith("직접 체크"))
    }
}
