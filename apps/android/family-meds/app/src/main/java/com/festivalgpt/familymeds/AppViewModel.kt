package com.festivalgpt.familymeds

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    /** null = 아직 저장소를 읽는 중 */
    val data: StateFlow<AppData?> = Repo.store(app).data
        .map<AppData, AppData?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    init {
        // 자정이 지나면 '오늘'을 바꾼다.
        viewModelScope.launch {
            while (true) {
                delay(30_000)
                refreshToday()
            }
        }
        viewModelScope.launch { Reminders.reschedule(ctx, Repo.current(ctx)) }
        ensureListening()
    }

    fun refreshToday() {
        val now = LocalDate.now()
        if (now != _today.value) {
            _today.value = now
            ensureListening() // 듣는 기록 범위를 새 날짜로
        }
    }

    // ---------- 가족 공유 ----------

    val cloudAvailable: Boolean get() = Cloud.available
    val cloudStatus: StateFlow<Cloud.Status> = Cloud.status
    val cloudError: StateFlow<String?> = Cloud.error

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun ensureListening() {
        viewModelScope.launch {
            Repo.current(ctx).family?.let { Cloud.startListening(ctx, it.familyId) }
        }
    }

    private fun cloudJob(onError: (String) -> Unit, block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                onError("인터넷 연결을 확인해 주세요. 가족 공유를 시작할 때는 연결이 필요해요.")
            } catch (e: Exception) {
                android.util.Log.w("FamilyCloud", "cloud job", e)
                onError(cloudErrorMessage(e))
            } finally {
                _busy.value = false
            }
        }
    }

    /**
     * (v0.3) Firebase 콘솔 설정이 덜 된 경우를 알아볼 수 있는 문구로 바꾼다.
     * 실제 프로젝트에서 본 오류: 익명 로그인 전 Authentication 미시작 → CONFIGURATION_NOT_FOUND.
     */
    private fun cloudErrorMessage(e: Exception): String {
        val m = generateSequence<Throwable>(e) { it.cause }.mapNotNull { it.message }.joinToString(" ")
        return when {
            "CONFIGURATION_NOT_FOUND" in m || "ADMIN_ONLY_OPERATION" in m || "OPERATION_NOT_ALLOWED" in m || "restricted to administrators" in m ->
                "가족 공유 준비가 덜 됐어요: Firebase 콘솔에서 Authentication → 익명 로그인을 사용 설정해 주세요."
            "does not exist" in m || "has not been used" in m || "is disabled" in m ->
                "가족 공유 준비가 덜 됐어요: Firebase 콘솔에서 Firestore 데이터베이스를 만들어 주세요."
            "insufficient permissions" in m ->
                "가족 공유 준비가 덜 됐어요: Firestore 보안 규칙(firestore.rules)을 게시해 주세요."
            else -> "잠시 뒤 다시 해 주세요 (${e.javaClass.simpleName})"
        }
    }

    /** 가족 만들기: 기기 데이터를 Firestore로 옮기고 첫 초대 코드를 만든다. */
    fun createFamily(name: String, meId: String?, onError: (String) -> Unit, onDone: (Cloud.Invite) -> Unit) =
        cloudJob(onError) {
            val fid = Cloud.createFamily(ctx, name, meId)
            onDone(Cloud.createInvite(fid))
        }

    fun createInvite(onError: (String) -> Unit, onDone: (Cloud.Invite) -> Unit) = cloudJob(onError) {
        val fid = Repo.current(ctx).family?.familyId ?: return@cloudJob
        onDone(Cloud.createInvite(fid))
    }

    fun joinFamily(code: String, onError: (String) -> Unit, onDone: () -> Unit) = cloudJob(onError) {
        val r = Cloud.join(ctx, code)
        if (r == Cloud.JoinResult.JOINED) onDone() else onError(r.message)
    }

    fun setMe(id: String?) {
        viewModelScope.launch { Cloud.setMe(ctx, id) }
    }

    fun leaveFamily() = cloudJob({}) { Cloud.leave(ctx) }

    private fun update(f: (AppData) -> AppData) {
        viewModelScope.launch { Repo.update(ctx, f) }
    }

    fun toggle(dose: Dose, date: LocalDate) {
        val nowTaking = !dose.taken
        update { Schedule.toggle(it, dose.key, System.currentTimeMillis(), it.family?.meId) }
        if (nowTaking) {
            // 이미 떠 있는 알림이 있고 그 시각 것을 다 먹었으면 치운다.
            viewModelScope.launch {
                val d = Repo.current(ctx)
                val left = Schedule.dosesOn(d, date, dose.member.id).filter { it.minute == dose.minute && !it.taken }
                if (left.isEmpty()) Reminders.cancel(ctx, date.toEpochDay(), dose.member.id, dose.minute)
            }
        }
    }

    fun saveMember(m: Member) = update { d ->
        val exists = d.members.any { it.id == m.id }
        d.copy(members = if (exists) d.members.map { if (it.id == m.id) m else it } else d.members + m)
    }

    fun deleteMember(id: String) = update { d ->
        val medIds = d.meds.filter { it.memberId == id }.map { it.id }.toSet()
        d.copy(
            members = d.members.filterNot { it.id == id },
            meds = d.meds.filterNot { it.memberId == id },
            intakes = d.intakes.filterKeys { k -> k.split('|').getOrNull(1) !in medIds },
        )
    }

    fun moveMember(id: String, delta: Int) = update { d ->
        val i = d.members.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in d.members.indices) d
        else d.copy(members = d.members.toMutableList().apply { add(j, removeAt(i)) })
    }

    fun saveMed(m: Med) = update { d ->
        val exists = d.meds.any { it.id == m.id }
        d.copy(meds = if (exists) d.meds.map { if (it.id == m.id) m else it } else d.meds + m)
    }

    /** 기록이 있으면 '오늘부터 그만'으로 남겨 과거 달성률을 지키고, 기록이 없으면 지운다. */
    fun deleteMed(id: String) = update { d ->
        val hasHistory = d.intakes.keys.any { it.split('|').getOrNull(1) == id }
        val today = LocalDate.now().toEpochDay()
        val med = d.meds.firstOrNull { it.id == id } ?: return@update d
        if (hasHistory && med.startDay < today) {
            d.copy(meds = d.meds.map { if (it.id == id) it.copy(endDay = today) else it })
        } else {
            d.copy(
                meds = d.meds.filterNot { it.id == id },
                intakes = d.intakes.filterKeys { k -> k.split('|').getOrNull(1) != id },
            )
        }
    }

    fun setSettings(f: (Settings) -> Settings) = update { it.copy(settings = f(it.settings)) }

    fun rescheduleNow() {
        viewModelScope.launch { Reminders.reschedule(ctx, Repo.current(ctx)) }
    }

    /** 처음 둘러보기용 예시 가족(지난 3주 기록 포함). 언제든 지울 수 있다. */
    fun loadSample() = update { d ->
        if (d.members.isNotEmpty()) return@update d
        sampleData(d, LocalDate.now())
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString().take(12)

        fun sampleData(d: AppData, now: LocalDate): AppData {
        val start = now.minusDays(20).toEpochDay()
        val me = Member(newId(), "나", 1, "")
        val mom = Member(newId(), "엄마", 0, "")
        val son = Member(newId(), "아들", 4, "")
        val withMeds = d.copy(
            members = listOf(me, mom, son),
            meds = listOf(
                Med(newId(), me.id, "비타민 B", "1알", listOf(DoseTime(Slot.MORNING)), memo = "식후", startDay = start),
                Med(newId(), me.id, "비타민 C", "1알", listOf(DoseTime(Slot.MORNING)), memo = "식후", startDay = start),
                Med(newId(), mom.id, "알레르기 약", "1알", listOf(DoseTime(Slot.EVENING)), startDay = start),
                Med(newId(), mom.id, "유산균", "1포", listOf(DoseTime(Slot.MORNING)), memo = "공복", startDay = start),
                Med(newId(), mom.id, "오메가3", "1알", listOf(DoseTime(minute = 13 * 60)), days = 0b001_0101, startDay = start),
                Med(newId(), son.id, "어린이 비타민", "2알", listOf(DoseTime(Slot.MORNING)), startDay = start),
            ),
        )
        // 예시 기록: 가끔 깜빡한 날이 있고, 최근 6일은 모두 다 먹음
        val rnd = java.util.Random(7)
        val keys = ArrayList<String>()
        var day = LocalDate.ofEpochDay(start)
        while (day.isBefore(now)) {
            val recent = day.isAfter(now.minusDays(7))
            Schedule.dosesOn(withMeds, day).forEach { dose ->
                if (recent || rnd.nextFloat() > 0.13f) keys += dose.key
            }
            day = day.plusDays(1)
        }
        return Schedule.markTaken(withMeds, keys, System.currentTimeMillis())
        }
    }
}
