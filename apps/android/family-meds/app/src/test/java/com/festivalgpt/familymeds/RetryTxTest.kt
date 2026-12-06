package com.festivalgpt.familymeds

import com.festivalgpt.familymeds.SyncRepair.Plan
import com.festivalgpt.familymeds.SyncRepair.Reason
import com.festivalgpt.familymeds.SyncRepair.RetryError
import com.festivalgpt.familymeds.SyncRepair.RetryFail
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * (round4 리뷰 P1) '비교하고 다시 보내기'는 비교와 쓰기가 한 트랜잭션: 커밋 전에 다른 기기가 바꾸면 다시 비교해 옛 쓰기를
 * 버리고, 성공 문구는 커밋이 끝난 것에만, 실패한 항목은 지우지 않는다.
 *
 * [FakeServer]는 Firestore 트랜잭션 규칙을 흉내 낸다: 읽은 뒤 커밋 전에 문서가 바뀌면 커밋을 거절하고 처음부터 다시 돌린다
 * (최대 5번), 규칙이 막으면 PERMISSION_DENIED, 연결이 없으면 대기열 없이 실패.
 */
class RetryTxTest {
    private val day = LocalDate.of(2026, 12, 6)
    private val mom = Member("m", "엄마", 0)
    private val med = Med("b", "m", "비타민 B", times = listOf(DoseTime(Slot.MORNING)), startDay = day.toEpochDay() - 5)
    private val key = Schedule.intakeKey(day, "b", DoseTime(Slot.MORNING))
    private val base = AppData(members = listOf(mom), meds = listOf(med), settings = Settings(slotMinutes = mapOf(Slot.MORNING to 420)))
    private fun log(at: Long) = FamilySchema.doseLogDoc(key, "m", at, "m", "x")!!

    private fun failureOf(old: AppData, new: AppData, at: Long = 1L): SyncRepair.Failure {
        val op = FamilySchema.diff(old, new, "me").single()
        return SyncRepair.Failure("f", op, SyncView.opLabel(op), SyncRepair.target(op, old, new, day), SyncRepair.baseFor(op, old), Reason.REJECTED, at)
    }

    /** 시간 수정 100 → 200이 거절된 내역 */
    private val editTime = failureOf(base.copy(intakes = mapOf(key to 100L)), base.copy(intakes = mapOf(key to 200L)))

    private class FakeServer(var doc: Map<String, Any?>?) : SyncRepair.RetryBackend {
        var online = true
        var canRead = true
        var canWrite = true
        /** 첫 시도에서 읽은 뒤·커밋 전에 다른 기기가 할 일 */
        var between: (() -> Unit)? = null
        var decides = 0
        var writes = 0

        override suspend fun transact(f: SyncRepair.Failure, decide: (Map<String, Any?>?) -> Plan): Plan {
            if (!online) throw RetryError(RetryFail.OFFLINE)
            repeat(5) { attempt ->
                if (!canRead) throw RetryError(RetryFail.READ_DENIED)
                val read = doc
                decides++
                val plan = decide(read)
                if (attempt == 0) between?.invoke()
                if (doc !== read) return@repeat // 읽은 문서가 바뀜 → 커밋 거절, 처음부터
                if (plan == Plan.RETRY) {
                    if (!canWrite) throw RetryError(RetryFail.WRITE_DENIED)
                    doc = when (val op = f.op) {
                        is FamilySchema.Op.Update -> doc!! + op.fields
                        is FamilySchema.Op.Delete -> null
                        is FamilySchema.Op.Create -> op.data
                        is FamilySchema.Op.Put -> op.data
                        is FamilySchema.Op.UpdateFamily -> (doc ?: emptyMap()) + op.fields
                    }
                    writes++
                }
                return plan
            }
            throw RetryError(RetryFail.OTHER)
        }
    }

    @Test
    fun familyChangeBetweenCompareAndCommitIsNotOverwritten() = runBlocking {
        val server = FakeServer(log(100L))
        // 비교(서버 = 기준 100 → 보내도 됨)한 직후, 커밋 전에 다른 기기가 150으로 고침
        server.between = { server.doc = log(150L) }
        val r = SyncRepair.retryAll(listOf(editTime), server).single()
        assertEquals(150L, server.doc!!["at"])           // 옛 수정(200)이 최신 기록을 덮지 않음
        assertEquals(0, server.writes)
        assertEquals(2, server.decides)                   // 다시 읽고 다시 비교함
        assertTrue(r.done)
        assertTrue(r.line, "가족이 바꿔서 가족 기록을 그대로" in r.line)
    }

    @Test
    fun familyCancelBetweenCompareAndCommitIsNotRevived() = runBlocking {
        val server = FakeServer(log(100L))
        server.between = { server.doc = null }
        val r = SyncRepair.retryAll(listOf(editTime), server).single()
        assertNull(server.doc)
        assertTrue("그대로" in r.line)
    }

    @Test
    fun successLineOnlyAfterCommit() = runBlocking {
        val server = FakeServer(log(100L))
        val r = SyncRepair.retryAll(listOf(editTime), server).single()
        assertEquals(200L, server.doc!!["at"])
        assertTrue(r.done)
        assertTrue(r.line.endsWith("가족 서버가 받았어요."))
    }

    @Test
    fun readAllowedWriteDeniedKeepsItemAndSaysNotSent() = runBlocking {
        val server = FakeServer(log(100L)).apply { canWrite = false }
        val results = SyncRepair.retryAll(listOf(editTime), server)
        val r = results.single()
        assertFalse(r.done)
        assertTrue(r.line, "보내지 못했어요" in r.line && "이번에도 받지 않았어요" in r.line)
        assertFalse("받았어요." in r.line.substringAfter("—").substringBefore("이번"))
        assertEquals(100L, server.doc!!["at"])
        // 항목은 남는다(이유 그대로), 다시 누를 수 있다
        val left = SyncRepair.applyResults(listOf(editTime), results)
        assertEquals(listOf(editTime), left)
        assertEquals("보내지 못했어요", SyncRepair.reportTitle(results))
    }

    @Test
    fun offlineNeverShowsSuccessAndKeepsItem() = runBlocking {
        val server = FakeServer(log(100L)).apply { online = false }
        val r = SyncRepair.retryAll(listOf(editTime), server).single()
        assertFalse(r.done)
        assertTrue("인터넷에 연결된 뒤 다시" in r.line)
        assertEquals(1, SyncRepair.applyResults(listOf(editTime), listOf(r)).size)
    }

    @Test
    fun readDeniedBecomesAccessLost() = runBlocking {
        val server = FakeServer(log(100L)).apply { canRead = false }
        val results = SyncRepair.retryAll(listOf(editTime), server)
        assertFalse(results.single().done)
        assertEquals(Reason.ACCESS_LOST, SyncRepair.applyResults(listOf(editTime), results).single().reason)
    }

    @Test
    fun mixedResultsRemoveOnlyCommitted() = runBlocking {
        val createOp = failureOf(base, base.copy(intakes = mapOf(key to 300L)), at = 2L)
        // 하나는 커밋, 하나는 서버가 이미 가진 값(이미 반영)
        val server = object : SyncRepair.RetryBackend {
            override suspend fun transact(f: SyncRepair.Failure, decide: (Map<String, Any?>?) -> Plan): Plan =
                if (f === editTime) throw RetryError(RetryFail.WRITE_DENIED) else decide(log(300L))
        }
        val results = SyncRepair.retryAll(listOf(editTime, createOp), server)
        assertEquals("일부만 보냈어요", SyncRepair.reportTitle(results))
        assertTrue("이미 가족 기록에 반영" in results[1].line)
        // 그사이 같은 문서가 또 거절돼 새 항목이 생겼으면(시각이 다름) 그것은 지우지 않는다
        val newer = editTime.copy(at = 99L)
        val left = SyncRepair.applyResults(listOf(editTime, createOp, newer), results)
        assertEquals(listOf(editTime, newer), left)
    }

    @Test
    fun appKilledMidCommitThenReopenedIsSafe() = runBlocking {
        // 커밋은 서버에 닿았는데 앱이 결과를 받기 전에 꺼짐 → 항목은 파일에 그대로(성공 전에는 지우지 않으므로)
        val saved = SyncRepair.decode(SyncRepair.encode(listOf(editTime)))
        val server = FakeServer(log(200L)) // 서버는 이미 200
        val r = SyncRepair.retryAll(saved, server).single()
        assertTrue(r.done)
        assertTrue("이미 가족 기록에 반영" in r.line)
        assertEquals(0, server.writes) // 두 번 쓰지 않음
        // 커밋이 서버에 닿지 않았으면 다음 비교에서 그대로 보냄
        val server2 = FakeServer(log(100L))
        assertTrue(SyncRepair.retryAll(saved, server2).single().line.endsWith("가족 서버가 받았어요."))
        assertEquals(200L, server2.doc!!["at"])
    }
}
