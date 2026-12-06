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

        // 기기별 설정(글자 크기·글꼴)은 올리지 않는다
        assertTrue(FamilySchema.diff(base, base.copy(settings = base.settings.copy(textSize = TextSize.MAX, font = AppFont.JUA)), "u").isEmpty())
    }

    @Test
    fun migrationUploadsEverything() {
        val d = AppViewModel.sampleData(AppData(), day)
        val ops = FamilySchema.migration(d, "uid-a")
        assertEquals(d.members.size, ops.count { it.collection == FamilySchema.PEOPLE })
        assertEquals(d.meds.size, ops.count { it.collection == FamilySchema.MEDS })
        assertEquals(d.intakes.size + d.drinks.size, ops.count { it is FamilySchema.Op.Create })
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
            settings = Settings(textSize = TextSize.XLARGE, font = AppFont.NANUM_GOTHIC),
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
        assertEquals(TextSize.XLARGE, m.settings.textSize) // 기기별 설정 유지
        assertEquals(AppFont.NANUM_GOTHIC, m.settings.font)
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
    fun recorderLabelAndJosa() {
        assertEquals("이", josaIGa("민준"))
        assertEquals("가", josaIGa("엄마"))
        assertEquals("가", josaIGa("Dad"))
        val d = Schedule.markTaken(base, listOf(key), 0L, "mom")
        val dose = Schedule.dosesOn(d, day, "son").first { it.key == key }
        assertEquals("엄마가 기록", recorderLabel(dose, mom))
        assertEquals("본인이 기록", recorderLabel(dose, son))
        assertNull(recorderLabel(dose, null))
        assertEquals("아침 · 예정 오전 9:00", plannedLabel(dose))
        val fixed = Schedule.dosesOn(d, day, "son").first { it.time.slot == null }
        assertEquals("예정 오후 1:30", plannedLabel(fixed))
    }

    // ---------- v0.4: 한 번 눌러 기록, 시간 수정, 기록 취소 ----------

    private val zone = java.time.ZoneId.of("Asia/Seoul")
    private fun ms(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun markTakenTwiceKeepsFirstRecord() {
        val d1 = Schedule.markTaken(base, listOf(key), 5L, "mom")
        val d2 = Schedule.markTaken(d1, listOf(key), 9L, "son")
        assertEquals(5L, d2.intakes[key])
        assertEquals("mom", d2.checkedBy[key])
    }

    @Test
    fun setTakenAtChangesOnlyTime() {
        val d = Schedule.markTaken(base, listOf(key), ms(day, 8, 0), "mom")
        val fixed = Schedule.setTakenAt(d, key, ms(day, 21, 36))
        assertEquals(ms(day, 21, 36), fixed.intakes[key])
        assertEquals("mom", fixed.checkedBy[key])
        // 기록이 없는 것은 시간 수정으로 생기지 않는다
        val other = Schedule.intakeKey(day, "vit", DoseTime(minute = 13 * 60 + 30))
        assertEquals(fixed, Schedule.setTakenAt(fixed, other, 1L))
        // 표시: "복약 오후 9:36", 다른 날이면 날짜도
        assertEquals("복약 오후 9:36", takenLabel(ms(day, 21, 36), day, zone))
        assertEquals("복약 12월 6일 오전 12:20", takenLabel(ms(day.plusDays(1), 0, 20), day, zone))
    }

    @Test
    fun timeEditBecomesFirestoreUpdateOfAtOnly() {
        val d = Schedule.markTaken(base, listOf(key), 100L, "mom")
        val fixed = Schedule.setTakenAt(d, key, 200L)
        val ops = FamilySchema.diff(d, fixed, "uid-b")
        assertEquals(listOf(FamilySchema.Op.Update("logs", FamilySchema.logId(key), mapOf("at" to 200L))), ops)
        // 같은 시각으로 저장하면 아무것도 안 보낸다
        assertTrue(FamilySchema.diff(d, Schedule.setTakenAt(d, key, 100L), "uid-b").isEmpty())
        // 다른 휴대폰이 고친 시각이 들어오면 기록한 사람은 그대로, 시각만 바뀐다
        val merged = FamilySchema.merge(d.copy(family = FamilyLink("f")), FamilySchema.Remote(
            people = listOf(mom to 0, son to 1), meds = listOf(vit), logs = mapOf(key to (200L to "mom")), windowStart = 0,
        ))
        assertEquals(200L, merged.intakes[key])
        assertEquals("mom", merged.checkedBy[key])
    }

    @Test
    fun unmarkDeletesRecord() {
        val d = Schedule.markTaken(base, listOf(key), 100L, "mom")
        val off = Schedule.unmark(d, key)
        assertFalse(key in off.intakes)
        assertFalse(key in off.checkedBy)
        assertEquals(listOf(FamilySchema.Op.Delete("logs", FamilySchema.logId(key))), FamilySchema.diff(d, off, "u"))
    }

    @Test
    fun takenAtDefaultsAndEditLimits() {
        val now = ms(day, 21, 36)
        // 오늘은 누른 순간, 지난 날은 그날 예정 시각
        assertEquals(now, AppViewModel.takenAtFor(day, 8 * 60, day, now, zone))
        assertEquals(ms(day.minusDays(2), 18, 30), AppViewModel.takenAtFor(day.minusDays(2), 18 * 60 + 30, day, now, zone))
        // 고를 수 있는 날: 하루 전 ~ 하루 뒤, 오늘을 넘지 않음
        assertEquals(day.minusDays(1)..day, editableDays(day, day))
        assertEquals(day.minusDays(4)..day.minusDays(2), editableDays(day.minusDays(3), day))
        // 아직 오지 않은 시각은 저장 안 됨
        assertNull(editedTakenAt(day, 22 * 60, now, zone))
        assertEquals(ms(day, 21, 0), editedTakenAt(day, 21 * 60, now, zone))
    }
}
