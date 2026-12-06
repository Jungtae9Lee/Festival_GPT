package com.festivalgpt.familymeds

import com.festivalgpt.familymeds.FamilySchema.Op
import com.festivalgpt.familymeds.SyncRepair.CreateOutcome
import com.festivalgpt.familymeds.SyncRepair.Plan
import com.festivalgpt.familymeds.SyncRepair.Reason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * (round3 리뷰 P1-1) 거절된 동기화: '가족이 먼저 기록'은 서버에 같은 복용 기록이 있을 때만,
 * 거절 내역은 기준 값과 함께 남고, 다시 보내기는 지금 서버 값과 비교한 뒤에만.
 */
class SyncRepairTest {
    private val day = LocalDate.of(2026, 12, 6)
    private val mom = Member("m", "엄마", 0)
    private val med = Med("b", "m", "비타민 B", times = listOf(DoseTime(Slot.MORNING)), startDay = day.toEpochDay() - 5)
    private val key = Schedule.intakeKey(day, "b", DoseTime(Slot.MORNING))
    private val logId = FamilySchema.logId(key)
    private val base = AppData(members = listOf(mom), meds = listOf(med), settings = Settings(slotMinutes = mapOf(Slot.MORNING to 420)))

    /** 서버가 돌려주는 기록 문서 모양(정수는 Long) */
    private fun serverLog(at: Long, k: String = key) = FamilySchema.doseLogDoc(k, "m", at, "m", "other")!!

    private fun failureOf(old: AppData, new: AppData): SyncRepair.Failure {
        val op = FamilySchema.diff(old, new, "me").single()
        return SyncRepair.Failure("f", op, SyncView.opLabel(op), SyncRepair.target(op, old, new, day), SyncRepair.baseFor(op, old), Reason.REJECTED, 1L)
    }

    // ---------- 거절된 기록 만들기 ----------

    @Test
    fun createDeniedIsDuplicateOnlyWhenSameDoseExistsOnServer() {
        val op = FamilySchema.diff(base, base.copy(intakes = mapOf(key to 100L)), "me").single() as Op.Create
        assertEquals(CreateOutcome.DUPLICATE, SyncRepair.createDenied(op, serverLog(90L), readDenied = false))
        // 서버를 읽을 수도 없으면: 가족이 먼저가 아니라 이 휴대폰이 권한을 잃은 것
        assertEquals(CreateOutcome.ACCESS_LOST, SyncRepair.createDenied(op, null, readDenied = true))
        // 서버에 없는데 거절: 중복이라고 말하지 않는다
        assertEquals(CreateOutcome.REJECTED, SyncRepair.createDenied(op, null, readDenied = false))
        // 연결 문제로 확인 못 함: 중복이라고 단정하지 않는다
        assertEquals(CreateOutcome.REJECTED, SyncRepair.createDenied(op, null, readDenied = false, readFailed = true))
        // 같은 id라도 다른 복용 내용이면 중복 아님
        val other = Schedule.intakeKey(day, "b", DoseTime(Slot.EVENING))
        assertEquals(CreateOutcome.REJECTED, SyncRepair.createDenied(op, serverLog(90L, other), readDenied = false))
    }

    // ---------- 다시 보내기 전 비교 ----------

    @Test
    fun editedTimeRetriesOnlyIfServerStillHasBase() {
        val old = base.copy(intakes = mapOf(key to 100L))
        val f = failureOf(old, old.copy(intakes = mapOf(key to 200L)))
        assertEquals(mapOf("at" to 100L), f.base)
        assertEquals(Plan.RETRY, SyncRepair.plan(f, serverLog(100L)))
        assertEquals(Plan.ALREADY_DONE, SyncRepair.plan(f, serverLog(200L)))
        // 거절 뒤 다른 기기가 시간을 고침 → 옛 수정을 그대로 덮지 않는다
        assertEquals(Plan.CHANGED_BY_FAMILY, SyncRepair.plan(f, serverLog(150L)))
        // 다른 기기가 기록을 취소함 → 되살리지 않는다
        assertEquals(Plan.CHANGED_BY_FAMILY, SyncRepair.plan(f, null))
    }

    @Test
    fun cancelledRecordRetry() {
        val old = base.copy(intakes = mapOf(key to 100L))
        val f = failureOf(old, base)
        assertTrue(f.op is Op.Delete)
        assertEquals(Plan.RETRY, SyncRepair.plan(f, serverLog(100L)))
        assertEquals(Plan.ALREADY_DONE, SyncRepair.plan(f, null))
        assertEquals(Plan.CHANGED_BY_FAMILY, SyncRepair.plan(f, serverLog(130L)))
    }

    @Test
    fun newRecordRetry() {
        val f = failureOf(base, base.copy(intakes = mapOf(key to 100L)))
        assertNull(f.base)
        assertEquals(Plan.RETRY, SyncRepair.plan(f, null))
        assertEquals(Plan.ALREADY_DONE, SyncRepair.plan(f, serverLog(100L)))
        assertEquals(Plan.CHANGED_BY_FAMILY, SyncRepair.plan(f, serverLog(90L)))
    }

    @Test
    fun medEditComparesWholeDocAndNormalisesNumbers() {
        val f = failureOf(base, base.copy(meds = listOf(med.copy(amount = "2알"))))
        // 서버 문서는 정수를 Long으로 돌려주고 우리 문서엔 Int가 섞일 수 있다 → 같은 값으로 본다
        val server = FamilySchema.medDoc(med).mapValues { (_, v) -> if (v is Long) v.toInt() else v }
        assertEquals(Plan.RETRY, SyncRepair.plan(f, server))
        assertEquals(Plan.ALREADY_DONE, SyncRepair.plan(f, FamilySchema.medDoc(med.copy(amount = "2알"))))
        assertEquals(Plan.CHANGED_BY_FAMILY, SyncRepair.plan(f, FamilySchema.medDoc(med.copy(name = "비타민 C"))))
        assertEquals("엄마 · 비타민 B", f.target)
    }

    @Test
    fun slotEditCompares() {
        val f = failureOf(base, base.copy(settings = base.settings.copy(slotMinutes = mapOf(Slot.MORNING to 480))))
        assertEquals(Plan.RETRY, SyncRepair.plan(f, mapOf("name" to "우리", "slotMinutes" to mapOf("MORNING" to 420L))))
        assertEquals(Plan.CHANGED_BY_FAMILY, SyncRepair.plan(f, mapOf("slotMinutes" to mapOf("MORNING" to 450L))))
        assertEquals(Plan.ALREADY_DONE, SyncRepair.plan(f, mapOf("slotMinutes" to mapOf("MORNING" to 480L))))
        assertEquals("가족 시간대", f.target)
    }

    @Test
    fun resultLinesSaySafeNextStep() {
        val f = failureOf(base.copy(intakes = mapOf(key to 100L)), base.copy(intakes = mapOf(key to 200L)))
        assertTrue(SyncRepair.resultLine(f, Plan.RETRY).endsWith("가족 서버가 받았어요."))
        assertTrue("가족 기록을 그대로 뒀어요" in SyncRepair.resultLine(f, Plan.CHANGED_BY_FAMILY))
        assertTrue("이미 가족 기록에 반영" in SyncRepair.resultLine(f, Plan.ALREADY_DONE))
    }

    @Test
    fun targetNamesWhoWhatWhen() {
        val f = failureOf(base, base.copy(intakes = mapOf(key to 100L)))
        assertEquals("엄마 · 비타민 B · 오늘 아침 오전 7:00", f.target)
        assertEquals("엄마 · 비타민 B · 오늘 아침 오전 7:00 복약 기록", f.title)
    }

    // ---------- 파일로 남기기(닫기·앱 재시작 뒤에도) ----------

    @Test
    fun persistedFailuresRoundTrip() {
        val list = listOf(
            failureOf(base, base.copy(intakes = mapOf(key to 100L))),
            failureOf(base.copy(intakes = mapOf(key to 100L)), base.copy(intakes = mapOf(key to 200L))).copy(reason = Reason.ACCESS_LOST),
            failureOf(base, base.copy(meds = listOf(med.copy(endDay = null, memo = "식후")))),
            failureOf(base, base.copy(settings = base.settings.copy(slotMinutes = mapOf(Slot.MORNING to 480)))),
            failureOf(base.copy(intakes = mapOf(key to 100L)), base),
        )
        val back = SyncRepair.decode(SyncRepair.encode(list))
        assertEquals(list.size, back.size)
        list.zip(back).forEach { (a, b) ->
            assertEquals(a.op::class, b.op::class)
            assertEquals(a.op.id, b.op.id)
            assertEquals(a.target, b.target)
            assertEquals(a.reason, b.reason)
            assertEquals(SyncRepair.norm(a.base), SyncRepair.norm(b.base))
            // 다시 읽은 것으로도 같은 판단
            assertEquals(SyncRepair.plan(a, null), SyncRepair.plan(b, null))
            assertEquals(SyncRepair.plan(a, serverLog(100L)), SyncRepair.plan(b, serverLog(100L)))
        }
        val put = back[2].op as Op.Put
        assertEquals(SyncRepair.norm(FamilySchema.medDoc(med.copy(memo = "식후"))), SyncRepair.norm(put.data))
        assertTrue(put.data.containsKey("endDay") && put.data["endDay"] == null)
    }

    @Test
    fun brokenFileDoesNotCrash() {
        assertEquals(emptyList<SyncRepair.Failure>(), SyncRepair.decode("{not json"))
        assertEquals(emptyList<SyncRepair.Failure>(), SyncRepair.decode("""{"v":1,"items":[{"kind":"Nope"}]}"""))
    }

    @Test
    fun sameDocRejectedTwiceKeepsFirstBase() {
        val old = base.copy(intakes = mapOf(key to 100L))
        val first = failureOf(old, old.copy(intakes = mapOf(key to 200L)))
        val second = failureOf(old.copy(intakes = mapOf(key to 200L)), old.copy(intakes = mapOf(key to 300L)))
        val list = SyncRepair.add(SyncRepair.add(emptyList(), first), second)
        assertEquals(1, list.size)
        assertEquals(mapOf("at" to 100L), list[0].base)        // 처음 거절 전 서버 값이 기준
        assertEquals(mapOf("at" to 300L), (list[0].op as Op.Update).fields)  // 보낼 것은 마지막 값
        assertEquals(Plan.RETRY, SyncRepair.plan(list[0], serverLog(100L)))
        assertEquals(logId, list[0].op.id)
    }
}
