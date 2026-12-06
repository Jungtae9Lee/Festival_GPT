package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** v0.9 round2 리뷰 P1-1·P1-2·P1-4: 저장 안내, 참여 전 기록 보관·되살리기, 가족 공유 상태 표시 */
class DataSafetyTest {
    private val zone = ZoneId.of("Asia/Seoul")
    private val day = LocalDate.of(2026, 12, 6)
    private val mom = Member("m", "엄마", 0)
    private val son = Member("s", "아들", 1)
    private val med = Med("b", "m", "비타민 B", times = listOf(DoseTime(Slot.MORNING)), startDay = day.toEpochDay() - 5)
    private val key = Schedule.intakeKey(day, "b", DoseTime(Slot.MORNING))
    private val local = AppData(
        members = listOf(mom, son), meds = listOf(med), intakes = mapOf(key to 10L), checkedBy = mapOf(key to "m"),
        settings = Settings(slotMinutes = mapOf(Slot.MORNING to 420), textSize = TextSize.LARGE, customNames = listOf("오메가3")),
    )
    private fun at(h: Int, m: Int, d: LocalDate = day) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()

    // ---------- P1-1 저장 안내 ----------

    @Test
    fun storageNoticeMatchesRealBehaviour() {
        val l = StorageNotice.local.lines.joinToString(" ")
        assertTrue("휴대폰 안" in l && "지워져요" in l)
        val f = StorageNotice.family.lines.joinToString(" ")
        assertTrue("Firebase" in f)
        // 앱 삭제·공유 끄기 뒤에도 서버 기록은 다른 가족에게 남는다(Cloud.leave는 이 기기 연결만 지움)
        assertTrue("그대로 남아요" in f && "연결만" in f)
        // 코드 소지 = 참여 가능 (가족 자격으로 오해하지 않게)
        assertTrue("누구나" in f && "가족에게만" in f)
        assertFalse("초대 코드를 받은 가족만" in f)
    }

    @Test
    fun startDisclosureCountsWhatGoesUp() {
        val t = StorageNotice.startDisclosure(local)
        assertTrue(t, "가족 2명 · 약 1개 · 복약 기록 1건" in t)
        assertTrue("서버" in t)  // (round3) 누가 보고 고치는지는 첫 문단에서 한 번만
        // 실제로 올라가는 것(FamilySchema.migration)과 같은 수
        val ops = FamilySchema.migration(local, "u")
        assertEquals(2, ops.count { it.collection == FamilySchema.PEOPLE })
        assertEquals(1, ops.count { it.collection == FamilySchema.MEDS })
        assertEquals(1, ops.count { it.collection == FamilySchema.LOGS })
    }

    // ---------- P1-2 참여 전 기록 ----------

    @Test
    fun joinWarningOnlyWhenSomethingWouldBeHidden() {
        assertNull(LocalBackups.joinWarning(AppData()))
        assertFalse(LocalBackups.worthKeeping(AppData()))
        val w = LocalBackups.joinWarning(local)
        assertNotNull(w)
        assertTrue(w!!, "더 이상 볼 수 없어요" in w && "되살릴 수" in w && "가족 2명" in w)
        // 약만 있어도(구성원 없음) 보관
        assertTrue(LocalBackups.worthKeeping(AppData(meds = listOf(med))))
    }

    @Test
    fun backupNamesRoundTripAndDoNotCollide() {
        val n1 = LocalBackups.fileName(LocalBackups.Kind.JOIN, 1000L)
        val n2 = LocalBackups.fileName(LocalBackups.Kind.RESTORE, 1000L)
        assertTrue(n1 != n2)
        assertEquals(LocalBackups.Kind.JOIN to 1000L, LocalBackups.parse(n1))
        assertEquals(LocalBackups.Kind.RESTORE to 1000L, LocalBackups.parse(n2))
        // v0.9까지의 한 장짜리 파일도 목록에 (시각 = 파일 수정 시각)
        assertEquals(LocalBackups.Kind.JOIN to 77L, LocalBackups.parse(LocalBackups.LEGACY, 77L))
        assertNull(LocalBackups.parse("join_abc.json"))
        assertNull(LocalBackups.parse("other.txt"))
        val list = listOf(1L, 5L, 3L).map { LocalBackups.Entry("$it", LocalBackups.Kind.JOIN, it, DataCounts(0, 0, 0)) }
        assertEquals(listOf(5L, 3L, 1L), LocalBackups.newestFirst(list).map { it.at })
    }

    @Test
    fun restoreBringsBackRecordsButKeepsThisPhonesDisplay() {
        // 참여 뒤 공유를 끈 상태: 가족 기록이 남아 있고 화면 설정은 바꿨다
        val now = AppData(
            members = listOf(Member("x", "할머니", 3)),
            settings = Settings(textSize = TextSize.XLARGE, font = AppFont.entries.last(), style = AppStyle.BOLD, remindMineOnly = true, customNames = listOf("유산균")),
        )
        val r = LocalBackups.restored(now, local.copy(family = FamilyLink("f")))
        assertEquals(local.members, r.members)
        assertEquals(local.meds, r.meds)
        assertEquals(local.intakes, r.intakes)
        assertEquals(local.checkedBy, r.checkedBy)
        assertEquals(local.settings.slotMinutes, r.settings.slotMinutes)
        assertNull(r.family)
        assertEquals(TextSize.XLARGE, r.settings.textSize)
        assertEquals(AppStyle.BOLD, r.settings.style)
        assertEquals(AppFont.entries.last(), r.settings.font)
        assertFalse(r.settings.remindMineOnly)
        assertEquals(listOf("유산균", "오메가3"), r.settings.customNames)
        // 가족 공유 중에는 되살리지 않는다(다른 가족 휴대폰까지 바뀜)
        assertFalse(LocalBackups.canRestore(now.copy(family = FamilyLink("f"))))
        assertTrue(LocalBackups.canRestore(now))
    }

    @Test
    fun backupSurvivesCodecWithoutFamily() {
        val enc = Codec.encode(local.copy(family = null))
        assertEquals(DataCounts(2, 1, 1), DataCounts.of(Codec.decode(enc)))
    }

    @Test
    fun whenLabels() {
        assertEquals("오늘 오후 3:05", LocalBackups.whenLabel(at(15, 5), day, zone))
        assertEquals("어제 오전 9:00", LocalBackups.whenLabel(at(9, 0, day.minusDays(1)), day, zone))
        assertEquals("11월 2일 오전 9:00", LocalBackups.whenLabel(at(9, 0, LocalDate.of(2026, 11, 2)), day, zone))
        assertEquals("2025년 1월 2일 오전 9:00", LocalBackups.whenLabel(at(9, 0, LocalDate.of(2025, 1, 2)), day, zone))
        assertEquals("날짜 모름", LocalBackups.whenLabel(0L, day, zone))
    }

    // ---------- P1-2 / P2-6 초대 코드 입력 ----------

    @Test
    fun codeInputDropsLettersTheCodeNeverUses() {
        assertEquals(InviteCode.Clean("AB2", "1"), InviteCode.cleanInput("ab12"))
        assertEquals("ABC234", InviteCode.cleanInput("abc-234").code)
        assertEquals("ABC234", InviteCode.cleanInput(" ABC 2345 6").code)
        assertTrue(InviteCode.rejectedHint(InviteCode.cleanInput("O0").rejected)!!.contains("0·1·I·L·O"))
        assertTrue(InviteCode.rejectedHint("!")!!.contains("2~9"))
        assertNull(InviteCode.rejectedHint(""))
        // 고친 입력은 그대로 참여 검사를 통과
        assertNotNull(InviteCode.normalize(InviteCode.cleanInput("abc 234").code))
    }

    // ---------- P1-4 가족 공유 상태 ----------

    private fun line(f: SyncView.Facts, now: Long = at(12, 0)) = SyncView.describe(f, now, zone)

    @Test
    fun beforeFirstServerLoadSaysLoadingNotEmpty() {
        assertEquals("가족 기록을 불러오는 중이에요", line(SyncView.Facts(Cloud.Status.CONNECTING, loaded = false))!!.text)
        assertEquals("인터넷에 연결되면 가족 기록을 불러와요", line(SyncView.Facts(Cloud.Status.OFFLINE, loaded = false))!!.text)
        assertEquals(SyncView.Tone.DANGER, line(SyncView.Facts(Cloud.Status.ERROR, loaded = false))!!.tone)
        assertNull(line(SyncView.Facts(Cloud.Status.LOCAL, loaded = true)))
    }

    @Test
    fun pendingOfflineIsNotShownAsDone() {
        val l = line(SyncView.Facts(Cloud.Status.OFFLINE, loaded = true, pending = true, lastServerAt = at(11, 50)))!!
        assertEquals("이 휴대폰에 저장했어요 · 아직 가족에게 보내지 못했어요", l.text)
        assertTrue(l.detail!!, "10분 전 가족과 맞췄어요" in l.detail!!)
        assertEquals(SyncView.Tone.WARN, l.tone)
        assertEquals("가족에게 보내는 중이에요", line(SyncView.Facts(Cloud.Status.LIVE, loaded = true, pending = true))!!.text)
        assertEquals(SyncView.Tone.OK, line(SyncView.Facts(Cloud.Status.LIVE, loaded = true))!!.tone)
        // 오래전에 맞췄으면 시각으로
        val old = line(SyncView.Facts(Cloud.Status.OFFLINE, loaded = true, lastServerAt = at(8, 30)))!!
        assertEquals("오늘 오전 8:30에 가족과 맞췄어요", old.detail)
        // 시각을 모르면(이전 버전에서 넘어옴) 시각 없이
        assertNull(line(SyncView.Facts(Cloud.Status.OFFLINE, loaded = true, lastServerAt = 0L))!!.detail)
    }

    private fun fail(reason: SyncRepair.Reason, target: String = "엄마 · 비타민 B · 오늘 아침 오전 7:00") = SyncRepair.Failure(
        "f", FamilySchema.Op.Update(FamilySchema.LOGS, "x", mapOf("at" to 2L)), "복약 시간 수정", target, mapOf("at" to 1L), reason, 0L,
    )

    @Test
    fun rejectedWritesSayServerValuesAndOfferCompareRetry() {
        val l = line(SyncView.Facts(Cloud.Status.LIVE, loaded = true, failed = listOf(fail(SyncRepair.Reason.REJECTED))))!!
        assertEquals("가족 서버가 변경 1건을 받지 않았어요", l.text)
        // (round3) '이 휴대폰에만 있어요'가 아니라 화면이 가족 기록으로 돌아갔다고, 다시 보내기 전 비교한다고
        assertTrue(l.detail!!, "엄마 · 비타민 B" in l.detail!! && "가족 기록으로 돌아갔어요" in l.detail!! && "비교" in l.detail!!)
        assertFalse("이 휴대폰에만" in l.detail!!)
        assertEquals(SyncView.Action.RETRY, l.action)
        assertEquals(SyncView.Tone.DANGER, l.tone)
        // 여러 건이면 두 개 이름 + 외 N건
        val many = (1..4).map { fail(SyncRepair.Reason.REJECTED, "대상$it") }
        assertTrue(line(SyncView.Facts(Cloud.Status.LIVE, loaded = true, failed = many))!!.detail!!.contains("외 2건"))
    }

    @Test
    fun accessLostOffersRejoinAndKeepsChangeForLater() {
        val l = line(SyncView.Facts(Cloud.Status.ERROR, loaded = true, failed = listOf(fail(SyncRepair.Reason.ACCESS_LOST)), problem = Cloud.Problem.DENIED))!!
        assertEquals("이 휴대폰이 가족 기록에 들어갈 수 없어요", l.text)
        assertTrue("가족 기록에 들어가지 않았어요" in l.detail!! && "기억해" in l.detail!!)
        assertEquals(SyncView.Action.REJOIN, l.action)
    }

    @Test
    fun threeWaitingStatesBeforeFirstLoad() {
        fun w(s: Cloud.Status, p: Cloud.Problem? = null) = SyncView.waitOf(SyncView.Facts(s, loaded = false, problem = p))
        assertEquals(SyncView.Wait.LOADING, w(Cloud.Status.CONNECTING))
        assertEquals(SyncView.Wait.OFFLINE, w(Cloud.Status.OFFLINE))
        assertEquals(SyncView.Wait.ERROR, w(Cloud.Status.ERROR, Cloud.Problem.OTHER))
        assertEquals(SyncView.Wait.DENIED, w(Cloud.Status.ERROR, Cloud.Problem.DENIED))
        assertEquals(SyncView.Action.RECONNECT, SyncView.waitText(SyncView.Wait.ERROR).action)
        assertEquals(SyncView.Action.REJOIN, SyncView.waitText(SyncView.Wait.DENIED).action)
        assertEquals(SyncView.Action.NONE, SyncView.waitText(SyncView.Wait.OFFLINE).action)
        // 상태 줄도 같은 구분
        assertEquals(SyncView.Action.REJOIN, line(SyncView.Facts(Cloud.Status.ERROR, loaded = false, problem = Cloud.Problem.DENIED))!!.action)
        assertEquals(SyncView.Action.RECONNECT, line(SyncView.Facts(Cloud.Status.ERROR, loaded = true, problem = Cloud.Problem.OTHER))!!.action)
    }

    @Test
    fun shareControlsHideWhatCannotBeDone() {
        fun c(st: Cloud.Status, loaded: Boolean = true, p: Cloud.Problem? = null) = SyncView.shareControls(SyncView.Facts(st, loaded, problem = p))
        // (round4 P2) 권한 없음: 주인 바꾸기·초대 숨김(새 초대 코드로 참여만)
        c(Cloud.Status.ERROR, p = Cloud.Problem.DENIED).let { assertFalse(it.showOwner); assertFalse(it.showInvite) }
        assertFalse(SyncView.shareControls(SyncView.Facts(Cloud.Status.LIVE, true, failed = listOf(fail(SyncRepair.Reason.ACCESS_LOST)))).showInvite)
        // 처음 받기 전: 주인 고르기 숨김, 초대는 꺼짐 + 이유
        c(Cloud.Status.CONNECTING, loaded = false).let { assertFalse(it.showOwner); assertFalse(it.inviteEnabled); assertTrue("다 받은 뒤" in it.inviteHint!!) }
        // 오프라인: 초대는 서버 연결이 필요
        c(Cloud.Status.OFFLINE).let { assertTrue(it.showOwner); assertFalse(it.inviteEnabled); assertTrue("인터넷" in it.inviteHint!!) }
        c(Cloud.Status.LIVE).let { assertTrue(it.showOwner && it.showInvite && it.inviteEnabled); assertNull(it.inviteHint) }
    }

    @Test
    fun accessLostSaysRecordsBelowAreLastReceived() {
        val l = line(SyncView.Facts(Cloud.Status.ERROR, loaded = true, problem = Cloud.Problem.DENIED, lastServerAt = at(11, 30)))!!
        assertTrue(l.detail!!, "아래는 오늘 오전 11:30에 마지막으로 받은 가족 기록이에요." in l.detail!!)
        // 받은 적 없으면 그 말을 하지 않음
        assertFalse("마지막으로 받은" in line(SyncView.Facts(Cloud.Status.ERROR, loaded = false, problem = Cloud.Problem.DENIED))!!.detail!!)
    }

    @Test
    fun familyFooterFollowsConnection() {
        assertTrue("바로 반영" in SyncView.familyFooter(Cloud.Status.LIVE))
        assertTrue("인터넷에 연결되면 다른 가족 휴대폰에도 보여요" in SyncView.familyFooter(Cloud.Status.OFFLINE))
        assertFalse("바로" in SyncView.familyFooter(Cloud.Status.ERROR))
    }

    @Test
    fun emptyCacheNeverReplacesBeforeFirstServerLoad() {
        assertFalse(SyncView.shouldMerge(anyFromCache = true, everLoaded = false))
        assertTrue(SyncView.shouldMerge(anyFromCache = false, everLoaded = false))
        assertTrue(SyncView.shouldMerge(anyFromCache = true, everLoaded = true))
    }

    @Test
    fun opLabels() {
        assertEquals("복약 기록", SyncView.opLabel(FamilySchema.Op.Create(FamilySchema.LOGS, "1", emptyMap())))
        assertEquals("기록 취소", SyncView.opLabel(FamilySchema.Op.Delete(FamilySchema.LOGS, "1")))
        assertEquals("가족 정보", SyncView.opLabel(FamilySchema.Op.Put(FamilySchema.PEOPLE, "1", emptyMap())))
        assertEquals("약 정보", SyncView.opLabel(FamilySchema.Op.Put(FamilySchema.MEDS, "1", emptyMap())))
        assertEquals("복약 시간 수정", SyncView.opLabel(FamilySchema.Op.Update(FamilySchema.LOGS, "1", emptyMap())))
        assertEquals("시간대 설정", SyncView.opLabel(FamilySchema.Op.UpdateFamily(emptyMap())))
    }

    @Test
    fun loadedFlagSurvivesStorage() {
        val joining = AppData(family = FamilyLink("f", null, "우리", syncedAt = null))
        assertFalse(Codec.decode(Codec.encode(joining)).family!!.loaded)
        val synced = AppData(family = FamilyLink("f", "m", "우리", syncedAt = 1234L))
        assertEquals(1234L, Codec.decode(Codec.encode(synced)).family!!.syncedAt)
        // v0.9 이전 데이터(키 없음)는 이미 받은 적 있는 것으로 → 오프라인으로 켜도 '불러오는 중'에 갇히지 않음
        val old = Codec.decode("""{"members":[],"meds":[],"intakes":{},"family":{"id":"f","name":"우리"}}""")
        assertTrue(old.family!!.loaded)
        assertEquals(0L, old.family!!.syncedAt)
    }
}
