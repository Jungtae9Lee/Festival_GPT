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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    /** (round2) 저장소를 읽다 실패(입출력 오류) — 빈 화면·끝없는 로딩 대신 '다시 읽기' */
    private val _readError = MutableStateFlow(false)
    val readError: StateFlow<Boolean> = _readError.asStateFlow()
    private val reload = MutableStateFlow(0)

    /** null = 아직 저장소를 읽는 중 */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val data: StateFlow<AppData?> = reload
        .flatMapLatest {
            Repo.store(app).data
                .map<AppData, AppData?> { _readError.value = false; it }
                .catch { e -> android.util.Log.w("FamilyMeds", "저장소 읽기 실패", e); _readError.value = true; emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun retryRead() { reload.value++ }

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
        viewModelScope.launch { Reminders.reschedule(ctx, Repo.migrate(ctx)) }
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
    val cloudPending: StateFlow<Boolean> = Cloud.pending
    val cloudFailed: StateFlow<List<SyncRepair.Failure>> = Cloud.failed
    val cloudProblem: StateFlow<Cloud.Problem?> = Cloud.problem
    val retryReport: StateFlow<Cloud.RetryReport?> = Cloud.retryReport
    val retrying: StateFlow<Boolean> = Cloud.retrying

    /** (round3) 지금 가족 기록과 비교한 뒤 바꾸기 전 값 그대로인 것만 다시 보낸다 */
    fun retryFailed() {
        viewModelScope.launch { Repo.current(ctx).family?.let { Cloud.retryFailed(ctx, it.familyId) } }
    }
    fun dismissFailed() {
        viewModelScope.launch { Repo.current(ctx).family?.let { Cloud.dismissFailed(it.familyId) } }
    }
    fun clearRetryReport() = Cloud.clearRetryReport()
    fun reconnect() {
        viewModelScope.launch { Cloud.reconnect(ctx) }
    }

    // ---------- (round2) 참여 전 기록 보관·되살리기 ----------

    private val _backups = MutableStateFlow<List<LocalBackups.Entry>>(emptyList())
    val backups: StateFlow<List<LocalBackups.Entry>> = _backups.asStateFlow()

    fun refreshBackups() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { _backups.value = Backups.list(ctx) }
    }

    // 보관한 기록 목록은 위 속성이 만들어진 뒤에 읽는다(초기화 순서)
    init { refreshBackups() }

    fun restoreBackup(e: LocalBackups.Entry) {
        viewModelScope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Backups.restore(ctx, e.name) }
            Snack.show(if (ok) "${LocalBackups.whenLabel(e.at)}에 보관한 기록을 되살렸어요" else "기록을 되살리지 못했어요")
            refreshBackups()
        }
    }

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
                onError("인터넷 연결을 확인하고 다시 해 주세요. 가족 공유는 연결이 필요해요.")
            } catch (e: Exception) {
                android.util.Log.w("FamilyCloud", "cloud job", e)
                onError(cloudErrorMessage(e))
            } finally {
                _busy.value = false
            }
        }
    }

    private fun cloudErrorMessage(e: Exception): String = friendlyCloudError(e)

    /** 가족 만들기: 기기 데이터를 Firestore로 옮기고 첫 초대 코드를 만든다. */
    fun createFamily(name: String, meId: String?, onError: (String) -> Unit, onDone: (Cloud.Invite) -> Unit) =
        cloudJob(onError) {
            // (round2) 가족은 만들어졌는데 초대 코드만 실패했으면 다시 누를 때 가족을 또 만들지 않고 코드만 다시 만든다
            val fid = Repo.current(ctx).family?.familyId ?: Cloud.createFamily(ctx, name, meId)
            onDone(Cloud.createInvite(fid))
        }

    fun createInvite(onError: (String) -> Unit, onDone: (Cloud.Invite) -> Unit) = cloudJob(onError) {
        val fid = Repo.current(ctx).family?.familyId ?: return@cloudJob
        onDone(Cloud.createInvite(fid))
    }

    fun joinFamily(code: String, onError: (String) -> Unit, onDone: () -> Unit) = cloudJob(onError) {
        val r = Cloud.join(ctx, code)
        if (r == Cloud.JoinResult.JOINED) { refreshBackups(); onDone() } else onError(r.message)
    }

    fun setMe(id: String?) {
        viewModelScope.launch { Cloud.setMe(ctx, id) }
    }

    /** (v0.9.4) 설정의 '이 휴대폰 사용자'. 가족 공유 중이면 기존 '이 휴대폰은 누구'와 같은 값, 아니면 이 휴대폰에만 저장. */
    fun setOwner(id: String?) {
        viewModelScope.launch {
            if (Repo.current(ctx).family != null) Cloud.setMe(ctx, id)
            else Repo.update(ctx) { it.copy(settings = it.settings.copy(localMeId = id.orEmpty())) }
        }
    }

    fun leaveFamily() = cloudJob({}) { Cloud.leave(ctx) }

    private fun update(f: (AppData) -> AppData) {
        viewModelScope.launch { Repo.update(ctx, f) }
    }

    /**
     * (v0.4) 한 번 눌러 기록. 오늘이면 누른 순간의 시각, 지난 날을 기록 탭에서 채우면 그날 예정 시각으로 남긴다
     * (둘 다 '시간 수정'으로 고칠 수 있음). 이미 기록된 것은 그대로 둔다 — 지우기는 [unmark]로만.
     */
    fun markTaken(dose: Dose, date: LocalDate) {
        if (dose.taken) return
        val at = takenAtFor(date, dose.minute, LocalDate.now(), System.currentTimeMillis())
        viewModelScope.launch {
            val before = Repo.current(ctx)
            val after = Repo.update(ctx) { Schedule.markTaken(it, listOf(dose.key), at, it.family?.meId) }
            // (v0.9) 실행 취소 스낵바: 잘못 눌렀을 때 바로 되돌린다. 한 사람·가족 모두를 다 챙긴 순간은 문구로 알려 준다.
            Snack.show(markMessage(before, after, dose, date), "되돌리기") { undoMark(dose.key, at) }
            // 이미 떠 있는 알림이 있고 그 시각 것을 다 먹었으면 치운다.
            val left = Schedule.dosesOn(after, date, dose.member.id).filter { it.minute == dose.minute && !it.taken }
            if (left.isEmpty()) Reminders.cancel(ctx, date.toEpochDay(), dose.member.id, dose.minute)
        }
    }

    /** (round2) 그사이 가족이 시간을 고치거나 지웠으면 되돌리지 않고 그 사실을 알린다 */
    private fun undoMark(key: String, at: Long) {
        viewModelScope.launch {
            val now = Repo.current(ctx)
            if (now.intakes[key] != at) Snack.show(UndoText.alreadyChanged(now.intakes[key]))
            else Repo.update(ctx) { Schedule.undoMark(it, key, at) }
        }
    }

    /** (v0.4) 시간 수정: 같은 기록의 복약 시각만 바꾼다. 가족 공유 중이면 그 문서의 at만 고쳐 다른 휴대폰에 바로 보인다. */
    fun setTakenAt(dose: Dose, at: Long) {
        update { Schedule.setTakenAt(it, dose.key, at) }
        Snack.show("복약 시간을 고쳤어요 · ${clockOf(at)}")
    }

    /** (v0.9) 기록 취소: 확인 창 대신 바로 지우고 '되돌리기'로 원래 시각·기록한 사람 그대로 돌려놓는다. */
    fun unmark(dose: Dose) {
        val at = dose.takenAt ?: return
        val by = dose.takenBy
        update { Schedule.unmark(it, dose.key) }
        Snack.show("${dose.med.name} 기록을 취소했어요", "되돌리기") {
            viewModelScope.launch {
                val now = Repo.current(ctx)
                if (now.intakes[dose.key] != null) Snack.show("이미 가족이 다시 기록했어요")
                else Repo.update(ctx) { Schedule.restore(it, dose.key, at, by) }
            }
        }
    }

    fun recordDrink(member: Member, type: String) {
        val now = java.time.ZonedDateTime.now()
        val at = now.toInstant().toEpochMilli()
        val id = "coffee_${UUID.randomUUID()}"
        viewModelScope.launch {
            val result = Repo.update(ctx) { d ->
                if (d.members.none { it.id == member.id }) d
                else d.copy(drinks = d.drinks + (id to Drink(id, member.id, now.toLocalDate().toEpochDay(),
                    type, at, d.family?.meId.orEmpty())))
            }
            val saved = result.drinks[id] ?: return@launch
            val what = if (saved.isWater) "물 한 잔" else type
            Snack.show("${member.name} · $what 기록했어요 · ${clockOf(at)}", "되돌리기") {
                update { d -> if (d.drinks[id] == saved) d.copy(drinks = d.drinks - id) else d }
            }
        }
    }

    fun setDrinkTime(drink: Drink, minute: Int) {
        val zone = java.time.ZoneId.systemDefault()
        val at = LocalDate.ofEpochDay(drink.day).atTime(minute / 60, minute % 60).atZone(zone).toInstant().toEpochMilli()
        if (at > System.currentTimeMillis()) {
            Snack.show("아직 오지 않은 시각은 저장할 수 없어요")
            return
        }
        update { d ->
            if (d.drinks[drink.id] != drink) d
            else d.copy(drinks = d.drinks + (drink.id to drink.copy(at = at)))
        }
        Snack.show("${if (drink.isWater) "물" else drink.type} 시간을 고쳤어요 · ${clockOf(at)}")
    }

    /** (v0.9.3) 물 한 잔: 칩 없이 바로 지금 시각으로 */
    fun recordWater(member: Member) = recordDrink(member, Drink.WATER)

    fun removeDrink(drink: Drink) {
        viewModelScope.launch {
            val result = Repo.update(ctx) { d ->
                if (d.drinks[drink.id] != drink) d else d.copy(drinks = d.drinks - drink.id)
            }
            if (drink.id !in result.drinks) Snack.show("${drink.type} 기록을 취소했어요", "되돌리기") {
                update { d ->
                    if (drink.id in d.drinks || d.members.none { it.id == drink.memberId }) d
                    else d.copy(drinks = d.drinks + (drink.id to drink))
                }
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
            drinks = d.drinks.filterValues { it.memberId != id },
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

    /** 저장한 약 이름은 빠른 선택 칩에 남긴다(v0.8, [NameChips.remember]). */
    fun saveMed(m: Med) = update { d ->
        val exists = d.meds.any { it.id == m.id }
        d.copy(
            meds = if (exists) d.meds.map { if (it.id == m.id) m else it } else d.meds + m,
            settings = NameChips.remember(d.settings, m.name),
        )
    }

    /** (v0.8) 약 이름 칩 숨기기·되살리기. 등록된 약에는 영향 없음. */
    fun hideName(name: String) {
        setSettings { NameChips.hide(it, name) }
        Snack.show("'$name'${josaEulReul(name)} 빠른 선택에서 숨겼어요", "되돌리기") { restoreName(name) }
    }
    fun restoreName(name: String) = setSettings { NameChips.restore(it, name) }
    fun restorePresetNames() = setSettings { NameChips.restorePresets(it) }

    /** 약 빼기 (v0.9: 확인 창 대신 실행 취소). 기록이 있으면 '오늘부터 그만'으로 남겨 과거 달성률을 지키고, 기록이 없으면 지운다. */
    fun deleteMed(id: String) {
        viewModelScope.launch {
            var snap: MedSnapshot? = null
            Repo.update(ctx) { d -> MedRemoval.remove(d, id, LocalDate.now().toEpochDay()).also { snap = it.second }.first }
            snap?.let { s ->
                Snack.show("${s.med.name}${josaEulReul(s.med.name)} 목록에서 뺐어요", "되돌리기") { update { MedRemoval.restore(it, s) } }
            }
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
        /**
         * (round2) 사용자에게는 할 수 있는 행동만 말한다. Firebase 콘솔·보안 규칙 같은 개발자용 원인은 로그로
         * (v0.3에서 실제로 본 원인: 익명 로그인 미사용 → CONFIGURATION_NOT_FOUND 등).
         */
        fun friendlyCloudError(e: Throwable): String {
            val m = generateSequence(e) { it.cause }.mapNotNull { it.message }.joinToString(" ")
            val setup = listOf("CONFIGURATION_NOT_FOUND", "ADMIN_ONLY_OPERATION", "OPERATION_NOT_ALLOWED", "restricted to administrators",
                "does not exist", "has not been used", "is disabled", "insufficient permissions")
            return when {
                setup.any { it in m } -> {
                    android.util.Log.w("FamilyCloud", "가족 공유 서버 설정 문제(Firebase 콘솔 확인): $m")
                    "지금은 가족 공유를 쓸 수 없어요. 이 휴대폰 기록은 그대로 있어요. 잠시 뒤 다시 해 주세요."
                }
                "UNAVAILABLE" in m || "network" in m.lowercase() || "Unable to resolve host" in m ->
                    "인터넷 연결을 확인하고 다시 해 주세요."
                else -> {
                    android.util.Log.w("FamilyCloud", "cloud error: $m")
                    "잠시 뒤 다시 해 주세요."
                }
            }
        }

        /** 다 챙긴 순간이면 그 사실을, 아니면 무엇을 기록했는지 */
        fun markMessage(before: AppData, after: AppData, dose: Dose, date: LocalDate): String {
            val all = Schedule.progress(after, date)
            val wasAll = Schedule.progress(before, date).done
            val mine = Schedule.progress(after, date, dose.member.id)
            return when {
                all.done && !wasAll && after.members.size > 1 -> "오늘 우리 가족 모두 다 챙겼어요"
                mine.done -> "${dose.member.name} 오늘 것을 다 챙겼어요"
                else -> "${dose.member.name} · ${dose.med.name} 기록했어요"
            }
        }

        fun clockOf(ms: Long): String {
            val t = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
            return formatClock(t.hour * 60 + t.minute)
        }

        fun newId(): String = UUID.randomUUID().toString().take(12)

        /** 기록 시각: 오늘이면 지금, 다른 날이면 그날의 예정 시각. */
        fun takenAtFor(date: LocalDate, minute: Int, today: LocalDate, nowMs: Long, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long =
            if (date == today) nowMs
            else date.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli()

        fun sampleData(d: AppData, now: LocalDate): AppData {
        val start = now.minusDays(20).toEpochDay()
        val me = Member(newId(), "나", 1, AvatarKind.PERSON.id)
        val mom = Member(newId(), "엄마", 0, AvatarKind.MOM.id)
        val son = Member(newId(), "아들", 2, AvatarKind.SON.id)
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
        // 예시 기록: 가끔 깜빡한 날이 있고, 최근 6일은 모두 다 먹음. 복약 시각은 예정 시각 언저리(0~40분 뒤).
        val rnd = java.util.Random(7)
        val intakes = LinkedHashMap<String, Long>()
        var day = LocalDate.ofEpochDay(start)
        while (day.isBefore(now)) {
            val recent = day.isAfter(now.minusDays(7))
            Schedule.dosesOn(withMeds, day).forEach { dose ->
                if (recent || rnd.nextFloat() > 0.13f) {
                    intakes[dose.key] = takenAtFor(day, dose.minute + rnd.nextInt(41), now, 0L)
                }
            }
            day = day.plusDays(1)
        }
        // (v0.9.3) 예시 물·음료: 지난 6일. 아들은 거의 물, 엄마·나는 커피와 물. 시각은 하루 중 흩어지게.
        val drinks = LinkedHashMap<String, Drink>()
        val zone = java.time.ZoneId.systemDefault()
        fun sip(m: Member, day: LocalDate, minute: Int, type: String) {
            val id = "coffee_${UUID.randomUUID()}"
            drinks[id] = Drink(id, m.id, day.toEpochDay(), type,
                day.atStartOfDay(zone).plusMinutes(minute.toLong()).toInstant().toEpochMilli(), m.id)
        }
        for (back in 6 downTo 1) {
            val day = now.minusDays(back.toLong())
            repeat(3 + rnd.nextInt(4)) { sip(son, day, 7 * 60 + it * 150 + rnd.nextInt(60), Drink.WATER) }
            if (rnd.nextFloat() > 0.6f) sip(son, day, 16 * 60 + rnd.nextInt(90), "초코우유")
            sip(mom, day, 9 * 60 + rnd.nextInt(40), "카페 라떼")
            repeat(1 + rnd.nextInt(3)) { sip(mom, day, 11 * 60 + it * 180 + rnd.nextInt(50), Drink.WATER) }
            sip(me, day, 8 * 60 + rnd.nextInt(30), "아이스 아메리카노")
            if (rnd.nextFloat() > 0.5f) sip(me, day, 14 * 60 + rnd.nextInt(60), "아이스 아메리카노")
            repeat(1 + rnd.nextInt(2)) { sip(me, day, 12 * 60 + it * 240 + rnd.nextInt(40), Drink.WATER) }
        }
        return withMeds.copy(intakes = intakes, drinks = drinks)
        }
    }
}

/** (round2) 되돌리기를 할 수 없을 때의 안내 */
object UndoText {
    fun alreadyChanged(nowAt: Long?): String = if (nowAt == null) "이미 가족이 지운 기록이에요" else "이미 가족이 고친 기록이에요"
}
