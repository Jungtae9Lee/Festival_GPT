package com.festivalgpt.familymeds

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate
import java.util.Date

/**
 * Firebase(익명 로그인 + Firestore) 연결. google-services.json이 없는 빌드에서는 [available]이 false이고
 * 앱은 v0.1처럼 기기 안에서만 동작한다.
 *
 * 동기화 방식: 화면·알림은 언제나 기기 안 저장소([Repo])를 읽는다.
 * - 기기에서 바꾸면 [Repo.update]가 바뀐 부분([FamilySchema.diff])만 Firestore에 쓴다.
 *   Firestore 오프라인 캐시가 쓰기를 보관했다가 연결되면 보낸다.
 * - Firestore 실시간 리스너가 받은 가족 상태를 [FamilySchema.merge]로 기기 저장소에 합친다.
 * - 같은 복용을 두 사람이 동시에 체크하면 같은 문서 id라 한 건으로 모이고, 보안 규칙이 덮어쓰기를 막아
 *   먼저 체크한 사람이 남는다(늦은 쪽 쓰기는 거절되고 화면은 원격 상태로 맞춰짐).
 */
object Cloud {
    private const val TAG = "FamilyCloud"
    private const val EMULATOR_PROJECT = "demo-familymeds"

    enum class Status { LOCAL, CONNECTING, LIVE, OFFLINE, ERROR }

    /** (round3) 받기 실패의 종류: 권한 없음(가족에서 빠짐)과 다시 연결하면 될 문제를 나눠 보인다 */
    enum class Problem { DENIED, OTHER }

    private val _problem = MutableStateFlow<Problem?>(null)
    val problem: StateFlow<Problem?> = _problem.asStateFlow()

    @Volatile
    var available: Boolean = false
        private set

    /** 에뮬레이터(Firebase Local Emulator Suite)에 붙은 디버그 빌드인지 */
    @Volatile
    var emulator: Boolean = false
        private set

    private val _status = MutableStateFlow(Status.LOCAL)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** 쓰기 실패를 바로 알리는 짧은 안내. v0.7: 시스템 Toast 대신 앱 안 스낵바로 보여 준다(앱 글꼴·글자 크기·스타일 적용) */
    private val _notices = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 4)
    val notices: kotlinx.coroutines.flow.SharedFlow<String> = _notices

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var appCtx: Context? = null
    private lateinit var firebaseApp: FirebaseApp

    /** Application.onCreate에서 한 번. */
    fun init(ctx: Context) {
        appCtx = ctx.applicationContext
        // (round3) 지난번에 서버가 거절한 변경을 다시 불러온다(앱을 다시 켜도 다시 보내기·비교 근거가 남게)
        runCatching { File(ctx.filesDir, SyncRepair.FILE).takeIf { it.exists() }?.readText() }.getOrNull()
            ?.let { _failed.value = SyncRepair.decode(it) }
        try {
            val host = BuildConfig.FIREBASE_EMULATOR_HOST
            val existing = FirebaseApp.getApps(ctx)
            val app = if (host.isNotEmpty()) {
                FirebaseApp.initializeApp(
                    ctx,
                    FirebaseOptions.Builder()
                        .setProjectId(EMULATOR_PROJECT)
                        .setApplicationId("1:000000000000:android:0000000000000000")
                        .setApiKey("demo-api-key-emulator-only")
                        .build(),
                    EMULATOR_PROJECT,
                )
            } else FirebaseApp.initializeApp(ctx) // google-services.json이 없으면 null
            if (app == null) {
                Log.i(TAG, "Firebase 설정 없음 → 로컬 전용 모드")
                return
            }
            firebaseApp = app
            if (host.isNotEmpty()) {
                db().useEmulator(host, 8080)
                auth().useEmulator(host, 9099)
                emulator = true
            }
            available = true
        } catch (e: Exception) {
            Log.w(TAG, "Firebase 초기화 실패 → 로컬 전용 모드", e)
            available = false
        }
    }

    private fun db() = FirebaseFirestore.getInstance(firebaseApp)
    private fun auth() = FirebaseAuth.getInstance(firebaseApp)
    private fun fam(fid: String) = db().collection(FamilySchema.FAMILIES).document(fid)

    fun currentUid(): String? = if (available) auth().currentUser?.uid else null

    /** 익명 로그인. 한 번 로그인하면 앱을 지우기 전까지 같은 uid가 유지된다. */
    suspend fun uid(): String {
        auth().currentUser?.let { return it.uid }
        return withTimeout(15_000) { auth().signInAnonymously().await() }.user!!.uid
    }

    // ---------- 가족 만들기 / 초대 / 참여 / 나가기 ----------

    /** 가족을 만들고 기기 안 데이터를 올린다(마이그레이션). 인터넷이 필요하다. */
    suspend fun createFamily(ctx: Context, name: String, meId: String?): String {
        val uid = uid()
        val data = Repo.current(ctx)
        val ref = db().collection(FamilySchema.FAMILIES).document()
        val b = db().batch()
        b.set(
            ref, mapOf(
                "name" to name.take(30),
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "schema" to FamilySchema.VERSION.toLong(),
                "slotMinutes" to FamilySchema.slotsDoc(data.settings),
            )
        )
        b.set(ref.collection(FamilySchema.USERS).document(uid), mapOf("meId" to meId, "joinedAt" to FieldValue.serverTimestamp(), "code" to ""))
        withTimeout(20_000) { b.commit().await() }
        // v0.1 기기 데이터 → Firestore (구성원·약·복용 기록 전부)
        FamilySchema.migration(data, uid).chunked(FamilySchema.BATCH).forEach { chunk ->
            val batch = db().batch()
            chunk.forEach { op -> applyTo(batch, ref, op) }
            withTimeout(30_000) { batch.commit().await() }
        }
        // 방금 올린 것이 곧 가족 기록이라 '받은 적 있음'으로 시작
        Repo.store(ctx).updateData { it.copy(family = FamilyLink(ref.id, meId, name, syncedAt = System.currentTimeMillis())) }
        startListening(ctx, ref.id)
        return ref.id
    }

    data class Invite(val code: String, val expiresAt: Long)

    suspend fun createInvite(fid: String): Invite {
        val uid = uid()
        var last: Exception? = null
        repeat(5) {
            val code = InviteCode.generate()
            val exp = System.currentTimeMillis() + InviteCode.TTL_MINUTES * 60_000
            try {
                withTimeout(15_000) {
                    db().collection(FamilySchema.INVITES).document(code).set(
                        mapOf(
                            "familyId" to fid,
                            "createdBy" to uid,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "expiresAt" to Timestamp(Date(exp)),
                            "uses" to 0L,
                            "maxUses" to InviteCode.MAX_USES,
                        )
                    ).await()
                }
                return Invite(code, exp)
            } catch (e: FirebaseFirestoreException) {
                // 같은 코드가 이미 있으면 규칙이 덮어쓰기를 막는다 → 다른 코드로 다시
                last = e
                if (e.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
            }
        }
        throw last ?: IllegalStateException("초대 코드를 만들지 못했어요")
    }

    enum class JoinResult(val message: String) {
        JOINED(""),
        BAD_FORMAT("코드는 6자리예요. 숫자 2~9와 영문 대문자로 되어 있어요."),
        NOT_FOUND("그런 초대 코드가 없어요. 다시 확인해 주세요."),
        EXPIRED("코드가 만료됐어요. 가족에게 새 코드를 받아 주세요."),
        FULL("이 코드로 참여할 수 있는 수를 넘었어요. 새 코드를 받아 주세요."),
        TOO_MANY("코드를 너무 여러 번 넣었어요. 한 시간 뒤에 다시 해 주세요."),
    }

    /** 초대 코드로 가족에 참여한다. 성공하면 기기 데이터는 백업 파일로 남기고 가족 데이터로 바꾼다. */
    suspend fun join(ctx: Context, input: String): JoinResult {
        val code = InviteCode.normalize(input) ?: return JoinResult.BAD_FORMAT
        val uid = uid()
        // 1) 시도 횟수 기록(보안 규칙이 이 기록이 있어야 초대 코드 문서를 읽게 해 줌)
        val attRef = db().collection(FamilySchema.ATTEMPTS).document(uid)
        val att = withTimeout(15_000) { attRef.get(Source.SERVER).await() }
        val prevAt = att.getTimestamp("at")?.toDate()?.time ?: 0L
        val prevCount = att.getLong("count") ?: 0L
        val reset = !att.exists() || System.currentTimeMillis() - prevAt > 60 * 60_000L
        if (!reset && prevCount >= InviteCode.MAX_ATTEMPTS) return JoinResult.TOO_MANY
        try {
            withTimeout(15_000) {
                attRef.set(mapOf("code" to code, "count" to if (reset) 1L else prevCount + 1, "at" to FieldValue.serverTimestamp())).await()
            }
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) return JoinResult.TOO_MANY
            throw e
        }
        // 2) 초대 코드 확인
        val inv = withTimeout(15_000) { db().collection(FamilySchema.INVITES).document(code).get(Source.SERVER).await() }
        if (!inv.exists()) return JoinResult.NOT_FOUND
        val fid = inv.getString("familyId") ?: return JoinResult.NOT_FOUND
        val exp = inv.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
        if (exp < System.currentTimeMillis()) return JoinResult.EXPIRED
        val uses = inv.getLong("uses") ?: 0L
        if (uses >= (inv.getLong("maxUses") ?: InviteCode.MAX_USES)) return JoinResult.FULL
        // 3) 참여: 내 users 문서 + 코드 사용 횟수 +1 (한 묶음, 규칙이 함께 검사)
        val b = db().batch()
        b.set(fam(fid).collection(FamilySchema.USERS).document(uid), mapOf("meId" to null, "joinedAt" to FieldValue.serverTimestamp(), "code" to code))
        b.update(inv.reference, "uses", uses + 1)
        try {
            withTimeout(20_000) { b.commit().await() }
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) return JoinResult.EXPIRED
            throw e
        }
        // 4) 기기 데이터 백업 후 가족 데이터로
        val name = runCatching { withTimeout(10_000) { fam(fid).get(Source.SERVER).await() }.getString("name") }.getOrNull() ?: ""
        // (round2) 참여 전 기록은 시각을 붙인 새 파일로 보관(덮어쓰지 않음). 공유를 끄면 가족 화면에서 되살린다.
        val before = Repo.current(ctx)
        if (LocalBackups.worthKeeping(before)) Backups.save(ctx, LocalBackups.Kind.JOIN, before)
        Repo.store(ctx).updateData {
            AppData(settings = it.settings.copy(slotMinutes = emptyMap(), remindMineOnly = true), family = FamilyLink(fid, null, name, syncedAt = null))
        }
        loadOlderHistory(ctx, fid)
        stopListening() // 같은 가족에 다시 참여한 경우에도 권한을 다시 확인하며 새로 듣는다
        startListening(ctx, fid)
        return JoinResult.JOINED
    }

    /** 듣는 범위보다 오래된 기록을 한 번만 받아 온다(새로 참여한 휴대폰의 기록 화면용). */
    private suspend fun loadOlderHistory(ctx: Context, fid: String) {
        val start = FamilySchema.windowStart(LocalDate.now().toEpochDay())
        val snap = runCatching {
            withTimeout(20_000) { fam(fid).collection(FamilySchema.LOGS).whereLessThan("day", start).get().await() }
        }.getOrNull() ?: return
        val logs = snap.documents.mapNotNull { it.data?.let(FamilySchema::doseFrom) }
        val drinks = snap.documents.mapNotNull { FamilySchema.drinkFrom(it.id, it.data.orEmpty()) }
        if (logs.isEmpty() && drinks.isEmpty()) return
        Repo.store(ctx).updateData { d ->
            if (d.family?.familyId != fid) d
            else d.copy(
                intakes = d.intakes + logs.associate { it.first to it.second },
                drinks = d.drinks + drinks.associateBy { it.id },
                checkedBy = d.checkedBy + logs.mapNotNull { l -> l.third?.let { l.first to it } },
            )
        }
    }

    /** 이 휴대폰이 가족 중 누구인지 정한다. */
    suspend fun setMe(ctx: Context, meId: String?) {
        val d = Repo.store(ctx).updateData { it.copy(family = it.family?.copy(meId = meId)) }
        val fid = d.family?.familyId ?: return
        runCatching { fam(fid).collection(FamilySchema.USERS).document(uid()).update("meId", meId) }
    }

    /** 이 휴대폰만 가족 공유를 끈다. 지금까지 받은 가족 데이터는 기기 안에 남는다. */
    suspend fun leave(ctx: Context) {
        val fid = Repo.current(ctx).family?.familyId
        stopListening()
        if (fid != null) {
            runCatching { withTimeoutOrNull(8_000) { fam(fid).collection(FamilySchema.USERS).document(uid()).delete().await() } }
        }
        Repo.store(ctx).updateData { it.copy(family = null) }
        _status.value = Status.LOCAL
        _error.value = null
        _problem.value = null
        // 거절된 변경 기록은 지우지 않는다(다시 참여하면 비교해 보낼 수 있게). 다른 가족 것은 화면에 보이지 않는다.
        _pending.value = false
    }

    // ---------- 실시간 듣기 ----------

    private val regs = ArrayList<ListenerRegistration>()
    private var listening: Pair<String, Long>? = null

    private class Acc {
        var remote = FamilySchema.Remote()
        val got = BooleanArray(4)
        val cached = BooleanArray(4) { true }
        val pending = BooleanArray(4)
        val err = arrayOfNulls<Problem>(4)
    }

    /** (round2) 이 휴대폰에서 바꾼 것 중 아직 서버가 확인하지 않은 것이 있는지(스냅샷 hasPendingWrites) */
    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    /** (round2→round3) 서버가 거절한 쓰기. 기준 값과 함께 파일([SyncRepair.FILE])에 남는다. */
    private val _failed = MutableStateFlow<List<SyncRepair.Failure>>(emptyList())
    val failed: StateFlow<List<SyncRepair.Failure>> = _failed.asStateFlow()

    @Synchronized
    private fun setFailed(list: List<SyncRepair.Failure>) {
        _failed.value = list
        val ctx = appCtx ?: return
        runCatching {
            val f = File(ctx.filesDir, SyncRepair.FILE)
            if (list.isEmpty()) f.delete()
            else File(ctx.filesDir, SyncRepair.FILE + ".tmp").apply { writeText(SyncRepair.encode(list)) }.renameTo(f)
        }.onFailure { Log.w(TAG, "거절 목록 저장 실패", it) }
    }

    /** 다시 보내기 결과(화면에 대화상자로). null이면 보일 것 없음 */
    private val _retryReport = MutableStateFlow<RetryReport?>(null)
    val retryReport: StateFlow<RetryReport?> = _retryReport.asStateFlow()
    fun clearRetryReport() { _retryReport.value = null }

    private val _retrying = MutableStateFlow(false)
    val retrying: StateFlow<Boolean> = _retrying.asStateFlow()

    private fun docRef(fid: String, op: FamilySchema.Op): DocumentReference =
        if (op.collection.isEmpty()) fam(fid) else fam(fid).collection(op.collection).document(op.id)

    private fun isDenied(e: Throwable?) =
        (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED

    /**
     * (round4) '비교하고 다시 보내기': 거절 내역마다 Firestore 트랜잭션 하나로 서버 문서를 읽고 [SyncRepair.plan]으로 비교해,
     * 바꾸기 전 값 그대로일 때만 같은 트랜잭션에서 쓴다. 읽은 뒤 커밋 전에 다른 기기가 문서를 바꾸면 Firestore가 커밋을 거절하고
     * 처음부터 다시 읽으므로 옛 쓰기가 최신 기록을 덮지 않는다. 트랜잭션은 오프라인 대기열에 들어가지 않아
     * 결과는 언제나 서버 커밋의 실제 성공/실패이고, 성공한 것만 목록에서 지운다.
     */
    fun retryFailed(ctx: Context, fid: String) {
        if (_retrying.value) return
        _retrying.value = true
        val app = ctx.applicationContext
        scope.launch {
            try {
                val mine = _failed.value.filter { it.fid == fid }
                val before = Repo.current(app)
                val results = SyncRepair.retryAll(mine, txBackend(app, fid))
                val start = FamilySchema.windowStart(LocalDate.now().toEpochDay())
                for (r in results.filter { it.done && FamilySchema.isDrinkId(it.failure.op.id) }) {
                    val id = r.failure.op.id
                    val drink = before.drinks[id]
                    if (drink == null || drink.day < start) reconcileDrink(fid, id, drink)
                }
                synchronized(this@Cloud) { setFailed(SyncRepair.applyResults(_failed.value, results)) }
                if (results.isNotEmpty()) _retryReport.value = RetryReport(SyncRepair.reportTitle(results), results.map { it.line })
            } finally {
                _retrying.value = false
            }
        }
    }

    data class RetryReport(val title: String, val lines: List<String>)

    private fun txBackend(app: Context, fid: String) = object : SyncRepair.RetryBackend {
        override suspend fun transact(f: SyncRepair.Failure, decide: (Map<String, Any?>?) -> SyncRepair.Plan): SyncRepair.Plan {
            val ref = docRef(fid, f.op)
            val readOk = java.util.concurrent.atomic.AtomicBoolean(false)
            val attempt = java.util.concurrent.atomic.AtomicInteger(0)
            try {
                return withTimeout(30_000) {
                    db().runTransaction { tx ->
                        val snap = tx.get(ref)
                        readOk.set(true)
                        if (attempt.getAndIncrement() == 0) debugPause(app)
                        val plan = decide(if (snap.exists()) snap.data.orEmpty() else null)
                        if (plan == SyncRepair.Plan.RETRY) when (val op = f.op) {
                            is FamilySchema.Op.Put -> tx.set(ref, op.data)
                            is FamilySchema.Op.Create -> tx.set(ref, op.data)
                            is FamilySchema.Op.Delete -> tx.delete(ref)
                            is FamilySchema.Op.Update -> tx.update(ref, op.fields)
                            is FamilySchema.Op.UpdateFamily -> tx.update(ref, op.fields)
                        }
                        plan
                    }.await()
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                throw SyncRepair.RetryError(SyncRepair.RetryFail.OFFLINE, e)
            } catch (e: Exception) {
                Log.w(TAG, "다시 보내기 트랜잭션 실패 ${f.key} (읽음=${readOk.get()})", e)
                val code = (e as? FirebaseFirestoreException)?.code
                    ?: ((e.cause as? FirebaseFirestoreException)?.code)
                throw SyncRepair.RetryError(
                    when (code) {
                        FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                            if (readOk.get()) SyncRepair.RetryFail.WRITE_DENIED else SyncRepair.RetryFail.READ_DENIED
                        FirebaseFirestoreException.Code.UNAVAILABLE, FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> SyncRepair.RetryFail.OFFLINE
                        else -> SyncRepair.RetryFail.OTHER
                    },
                    e,
                )
            }
        }
    }

    /**
     * 디버그 빌드 전용 시험 장치: `files/debug_tx_pause_ms`가 있으면 트랜잭션 첫 시도에서 읽은 뒤 그만큼 멈춘다.
     * 에뮬레이터 스위트로 '비교 직후 다른 기기가 바꿈', '커밋 도중 앱 종료'를 재현하려고 둔다. 출시 빌드에서는 아무것도 안 한다.
     */
    private fun debugPause(app: Context) {
        if (!BuildConfig.DEBUG) return
        val ms = runCatching { File(app.filesDir, "debug_tx_pause_ms").readText().trim().toLong() }.getOrNull() ?: return
        Log.i(TAG, "debug: 트랜잭션 읽은 뒤 ${ms}ms 멈춤")
        Thread.sleep(ms.coerceIn(0, 30_000))
    }

    /** 이 휴대폰의 변경을 버리고 가족 기록(서버 값)대로 둔다. 화면은 이미 서버 값이다. */
    fun dismissFailed(fid: String) {
        setFailed(_failed.value.filterNot { it.fid == fid && it.reason == SyncRepair.Reason.REJECTED })
    }

    /** (round3) 받기가 끊긴 뒤 '다시 연결': 리스너를 새로 만든다 */
    suspend fun reconnect(ctx: Context) {
        val fid = Repo.current(ctx).family?.familyId ?: return
        synchronized(this) { stopListening() }
        startListening(ctx, fid)
    }

    /** 가족 데이터 듣기 시작(이미 같은 가족·같은 날 범위로 듣고 있으면 그대로). */
    @Synchronized
    fun startListening(ctx: Context, fid: String) {
        if (!available) return
        val start = FamilySchema.windowStart(LocalDate.now().toEpochDay())
        // 오류로 끊긴 구독(Firestore는 오류 뒤 구독을 끝낸다)이면 같은 가족이라도 새로 듣는다 — 다시 참여한 뒤 등
        if (listening == fid to start && _problem.value == null) return
        stopListening()
        listening = fid to start
        _status.value = Status.CONNECTING
        val app = ctx.applicationContext
        _problem.value = null
        _error.value = null
        val acc = Acc().also { it.remote = it.remote.copy(windowStart = start) }
        val ref = fam(fid)

        // (round3) 오류는 구독마다: 한 구독이 끊기면(Firestore는 오류 뒤 그 구독을 끝낸다) 다른 구독이 LIVE로 덮지 않는다
        fun onError(i: Int, e: FirebaseFirestoreException) {
            Log.w(TAG, "listen error #$i", e)
            val denied = e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            acc.err[i] = if (denied) Problem.DENIED else Problem.OTHER
            _status.value = Status.ERROR
            _problem.value = if (acc.err.any { it == Problem.DENIED }) Problem.DENIED else Problem.OTHER
            _error.value = if (_problem.value == Problem.DENIED)
                "이 휴대폰이 가족에서 빠졌거나 초대가 끝났을 수 있어요."
            else "가족 서버와의 연결이 끊겼어요."
        }

        fun publish(i: Int, meta: com.google.firebase.firestore.SnapshotMetadata) {
            acc.got[i] = true
            acc.err[i] = null
            acc.cached[i] = meta.isFromCache
            acc.pending[i] = meta.hasPendingWrites()
            _pending.value = acc.pending.any { it }
            if (!acc.got.all { it }) return
            val anyCached = acc.cached.any { it }
            if (acc.err.all { it == null }) {
                _status.value = if (anyCached) Status.OFFLINE else Status.LIVE
                _error.value = null
                _problem.value = null
                // 다시 참여해 서버를 읽을 수 있게 되면, 권한 때문에 못 보낸 변경은 '비교하고 다시 보내기' 대상으로
                if (!anyCached && _failed.value.any { it.fid == fid && it.reason == SyncRepair.Reason.ACCESS_LOST }) {
                    setFailed(_failed.value.map { if (it.fid == fid) it.copy(reason = SyncRepair.Reason.REJECTED) else it })
                }
            }
            val remote = acc.remote
            scope.launch {
                val d = Repo.store(app).updateData { cur ->
                    val f = cur.family
                    // (round2) 서버에서 한 번도 못 받았는데 캐시(빈 것일 수 있음)뿐이면 합치지 않고 '불러오는 중'으로 둔다
                    if (f?.familyId != fid || !SyncView.shouldMerge(anyCached, f.loaded)) cur
                    else FamilySchema.merge(cur, remote).let { m ->
                        if (anyCached) m else m.copy(family = m.family?.copy(syncedAt = System.currentTimeMillis()))
                    }
                }
                Reminders.reschedule(app, d)
            }
        }

        regs += ref.addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
            if (e != null) return@addSnapshotListener onError(0, e)
            if (s == null) return@addSnapshotListener
            acc.remote = acc.remote.copy(name = s.getString("name") ?: "", slotMinutes = FamilySchema.slotsFrom(s.get("slotMinutes")))
            publish(0, s.metadata)
        }
        regs += ref.collection(FamilySchema.PEOPLE).addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
            if (e != null) return@addSnapshotListener onError(1, e)
            if (s == null) return@addSnapshotListener
            acc.remote = acc.remote.copy(people = s.documents.map { FamilySchema.personFrom(it.id, it.data.orEmpty()) })
            publish(1, s.metadata)
        }
        regs += ref.collection(FamilySchema.MEDS).addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
            if (e != null) return@addSnapshotListener onError(2, e)
            if (s == null) return@addSnapshotListener
            acc.remote = acc.remote.copy(meds = s.documents.mapNotNull { FamilySchema.medFrom(it.id, it.data.orEmpty()) })
            publish(2, s.metadata)
        }
        regs += ref.collection(FamilySchema.LOGS).whereGreaterThanOrEqualTo("day", start)
            .addSnapshotListener(MetadataChanges.INCLUDE) { s, e ->
                if (e != null) return@addSnapshotListener onError(3, e)
                if (s == null) return@addSnapshotListener
                acc.remote = acc.remote.copy(
                    logs = s.documents.mapNotNull { it.data?.let(FamilySchema::doseFrom) }
                        .associate { it.first to (it.second to it.third) },
                    drinks = s.documents.mapNotNull { FamilySchema.drinkFrom(it.id, it.data.orEmpty()) }
                        .associateBy { it.id },
                )
                publish(3, s.metadata)
            }
    }

    @Synchronized
    fun stopListening() {
        regs.forEach { it.remove() }
        regs.clear()
        listening = null
    }

    /**
     * 알림을 띄우기 직전, 그 날 기록만 서버에서 빠르게 다시 받아 온다(다른 가족이 이미 체크했으면 알림을 안 띄우려고).
     * 연결이 안 되면 기기에 있는 것으로 그냥 진행.
     */
    suspend fun refreshDay(ctx: Context, day: Long) {
        if (!available) return
        val fid = Repo.current(ctx).family?.familyId ?: return
        val snap = withTimeoutOrNull(4_000) {
            runCatching { fam(fid).collection(FamilySchema.LOGS).whereEqualTo("day", day).get(Source.SERVER).await() }.getOrNull()
        } ?: return
        val logs = snap.documents.mapNotNull { it.data?.let(FamilySchema::doseFrom) }
        Repo.store(ctx).updateData { d -> if (d.family?.familyId != fid) d else FamilySchema.mergeDay(d, day, logs) }
    }

    // ---------- 쓰기 ----------

    /**
     * 바뀐 부분을 Firestore에 쓴다. 오프라인이면 Firestore가 보관했다가 연결되면 보낸다.
     * [old]·[new]는 거절될 때 기준 값과 대상 이름을 남기려고 받는다.
     */
    fun push(fid: String, ops: List<FamilySchema.Op>, old: AppData? = null, new: AppData? = null) {
        if (!available || ops.isEmpty()) return
        // 기록 만들기는 하나씩: 다른 가족이 먼저 체크해 거절돼도 다른 쓰기에 영향이 없게
        ops.forEach { op ->
            val base = old?.let { SyncRepair.baseFor(op, it) }
            val target = if (old != null && new != null) SyncRepair.target(op, old, new) else SyncView.opLabel(op)
            send(fid, op, base, target, old?.drinks?.get(op.id), new?.drinks?.get(op.id))
        }
    }

    private fun send(
        fid: String, op: FamilySchema.Op, base: Map<String, Any?>?, target: String,
        oldDrink: Drink?, newDrink: Drink?,
    ) {
        val doc = docRef(fid, op)
        val task = when (op) {
            is FamilySchema.Op.Put -> doc.set(op.data)
            is FamilySchema.Op.Create -> doc.set(op.data)
            is FamilySchema.Op.Delete -> doc.delete()
            is FamilySchema.Op.Update -> doc.update(op.fields)
            is FamilySchema.Op.UpdateFamily -> doc.update(op.fields)
        }
        task.addOnFailureListener { e ->
            Log.w(TAG, "쓰기 거절 $op", e)
            scope.launch {
                classifyRejection(fid, op, base, target, e)
                val day = (oldDrink ?: newDrink)?.day
                if (day != null && day < FamilySchema.windowStart(LocalDate.now().toEpochDay())) {
                    reconcileDrink(fid, op.id, newDrink)
                }
            }
        }
    }

    // Older drinks are outside the snapshot listener. Re-read a rejected or retried document
    // without replacing a newer local edit that arrived during the fetch.
    private suspend fun reconcileDrink(fid: String, id: String, expected: Drink?) {
        val ctx = appCtx ?: return
        val snap = runCatching {
            withTimeout(4_000) { fam(fid).collection(FamilySchema.LOGS).document(id).get(Source.SERVER).await() }
        }.getOrNull() ?: return
        val remote = FamilySchema.drinkFrom(id, snap.data.orEmpty())
        Repo.store(ctx).updateData { d ->
            if (d.family?.familyId != fid || d.drinks[id] != expected) d
            else d.copy(drinks = if (remote == null) d.drinks - id else d.drinks + (id to remote))
        }
    }

    /**
     * (round3) 거절 이유를 서버에서 확인한 뒤에만 말한다.
     *  - 기록 만들기: 같은 문서를 서버에서 읽어 같은 복용 기록이 정말 있으면 '가족이 먼저 기록'. 읽기도 거절되면 권한 상실.
     *  - 그 밖: 가족 문서를 읽어 볼 수 없으면 권한 상실, 읽히면 이 변경만 거절됨.
     */
    private suspend fun classifyRejection(fid: String, op: FamilySchema.Op, base: Map<String, Any?>?, target: String, e: Exception) {
        val label = SyncView.opLabel(op)
        suspend fun read(ref: DocumentReference): Triple<Map<String, Any?>?, Boolean, Boolean> = try {
            val s = withTimeout(10_000) { ref.get(Source.SERVER).await() }
            Triple(if (s.exists()) s.data.orEmpty() else null, false, false)
        } catch (x: Exception) {
            Triple(null, isDenied(x), !isDenied(x))
        }
        val reason = if (op is FamilySchema.Op.Create && isDenied(e)) {
            val (server, denied, failed) = read(docRef(fid, op))
            when (SyncRepair.createDenied(op, server, denied, failed)) {
                SyncRepair.CreateOutcome.DUPLICATE -> {
                    Log.i(TAG, "이미 다른 가족이 체크함: ${op.id}")
                    _notices.tryEmit("$target — 이미 가족이 먼저 기록했어요")
                    return
                }
                SyncRepair.CreateOutcome.ACCESS_LOST -> SyncRepair.Reason.ACCESS_LOST
                SyncRepair.CreateOutcome.REJECTED -> SyncRepair.Reason.REJECTED
            }
        } else if (isDenied(e)) {
            val (_, denied, _) = read(fam(fid))
            if (denied) SyncRepair.Reason.ACCESS_LOST else SyncRepair.Reason.REJECTED
        } else SyncRepair.Reason.REJECTED
        synchronized(this) {
            setFailed(SyncRepair.add(_failed.value, SyncRepair.Failure(fid, op, label, target, base, reason, System.currentTimeMillis())))
        }
    }

    private fun applyTo(batch: com.google.firebase.firestore.WriteBatch, ref: DocumentReference, op: FamilySchema.Op) {
        when (op) {
            is FamilySchema.Op.Put -> batch.set(ref.collection(op.collection).document(op.id), op.data)
            is FamilySchema.Op.Create -> batch.set(ref.collection(op.collection).document(op.id), op.data)
            is FamilySchema.Op.Delete -> batch.delete(ref.collection(op.collection).document(op.id))
            is FamilySchema.Op.Update -> batch.update(ref.collection(op.collection).document(op.id), op.fields)
            is FamilySchema.Op.UpdateFamily -> batch.update(ref, op.fields)
        }
    }
}
