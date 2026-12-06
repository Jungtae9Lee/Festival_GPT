package com.festivalgpt.familymeds

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * (v0.9 round3, 리뷰 P1-1) 가족 서버가 거절한 쓰기를 다루는 규칙. Firebase 타입 없이 순수 함수로 두고 단위 테스트한다.
 *
 *  - 기록 만들기가 거절됐을 때 '이미 가족이 먼저 기록'이라고 말하려면 서버에 **같은 복용의 기록이 실제로 있어야** 한다.
 *    서버를 읽지 못하면(권한 없음) 이 휴대폰이 가족에서 빠진 것이다([createDenied]).
 *  - 거절된 쓰기는 무엇을([Failure.op]) 누구의 무엇에([Failure.target]) 하려 했는지, 바꾸기 전 이 휴대폰이 알던
 *    서버 값([Failure.base])과 함께 파일에 남긴다([encode]/[decode]) — 닫거나 앱을 다시 켜도 사라지지 않는다.
 *  - 다시 보내기 전에 지금 서버 값을 읽어 [plan]으로 비교한다. 그사이 가족이 바꿨으면 옛 쓰기를 그대로 보내지 않는다.
 */
object SyncRepair {
    enum class Reason {
        /** 서버가 이 변경만 받지 않음(규칙·충돌). 화면은 리스너가 가족 기록(서버 값)으로 되돌린다. */
        REJECTED,
        /** 이 휴대폰이 가족 기록에 접근할 수 없음(가족에서 빠짐 등). 변경은 이 휴대폰에만 남아 있다. */
        ACCESS_LOST,
    }

    data class Failure(
        val fid: String,
        val op: FamilySchema.Op,
        /** "복약 시간 수정" */
        val label: String,
        /** "엄마 · 혈압약 · 12월 6일 아침" */
        val target: String,
        /** 바꾸기 전 이 휴대폰이 알던 서버 문서(비교할 필드만). null = 없던 문서 */
        val base: Map<String, Any?>?,
        val reason: Reason,
        val at: Long,
    ) {
        val key: String get() = "${op.collection}/${op.id}"
        val title: String get() = "$target $label"
    }

    // ---------- 거절된 기록 만들기: 정말 중복인가 ----------

    enum class CreateOutcome { DUPLICATE, ACCESS_LOST, REJECTED }

    /**
     * 기록 만들기가 PERMISSION_DENIED로 거절된 뒤 같은 문서를 서버에서 읽은 결과로 판단한다.
     * [readDenied]: 읽기도 거절됨. [server]: 읽은 문서(없으면 null). [readFailed]: 연결 문제로 읽지 못함.
     */
    fun createDenied(op: FamilySchema.Op.Create, server: Map<String, Any?>?, readDenied: Boolean, readFailed: Boolean = false): CreateOutcome {
        if (readDenied) return CreateOutcome.ACCESS_LOST
        if (readFailed || server == null) return CreateOutcome.REJECTED
        val mine = FamilySchema.doseFrom(op.data)?.first
        val theirs = FamilySchema.doseFrom(server)?.first
        return if (mine != null && mine == theirs) CreateOutcome.DUPLICATE else CreateOutcome.REJECTED
    }

    // ---------- 기준 값·목표 값 ----------

    /** 바꾸기 전([old]) 이 휴대폰이 알던 그 문서의 값. 비교할 필드만. */
    fun baseFor(op: FamilySchema.Op, old: AppData): Map<String, Any?>? = when {
        op is FamilySchema.Op.UpdateFamily -> mapOf("slotMinutes" to FamilySchema.slotsDoc(old.settings))
        op.collection == FamilySchema.PEOPLE ->
            old.members.indexOfFirst { it.id == op.id }.takeIf { it >= 0 }?.let { FamilySchema.personDoc(old.members[it], it) }
        op.collection == FamilySchema.MEDS -> old.meds.firstOrNull { it.id == op.id }?.let(FamilySchema::medDoc)
        op.collection == FamilySchema.LOGS ->
            old.intakes.entries.firstOrNull { FamilySchema.logId(it.key) == op.id }?.let { mapOf("at" to it.value) }
        else -> null
    }

    /** 이 쓰기가 성공했다면 서버 문서가 가졌을 값(비교할 필드만). 지우기면 null. */
    fun intended(op: FamilySchema.Op): Map<String, Any?>? = when (op) {
        is FamilySchema.Op.Put -> op.data
        is FamilySchema.Op.Create -> mapOf("at" to op.data["at"])
        is FamilySchema.Op.Update -> op.fields
        is FamilySchema.Op.UpdateFamily -> op.fields
        is FamilySchema.Op.Delete -> null
    }

    private fun compareKeys(op: FamilySchema.Op, base: Map<String, Any?>?): Set<String> = when {
        op.collection == FamilySchema.LOGS -> setOf("at")
        else -> (intended(op)?.keys.orEmpty() + base?.keys.orEmpty())
    }

    enum class Plan {
        /** 서버가 아직 바꾸기 전 값 그대로 → 다시 보내도 안전 */
        RETRY,
        /** 서버가 이미 원하던 값 → 보낼 것 없음 */
        ALREADY_DONE,
        /** 그사이 가족이 다르게 바꿈(또는 지움) → 옛 쓰기를 보내지 않고 가족 기록을 둔다 */
        CHANGED_BY_FAMILY,
    }

    /** [server]: 지금 서버 문서(없으면 null) */
    fun plan(f: Failure, server: Map<String, Any?>?): Plan {
        val keys = compareKeys(f.op, f.base)
        fun same(a: Map<String, Any?>?, b: Map<String, Any?>?): Boolean =
            if (a == null || b == null) a == null && b == null
            else keys.all { norm(a[it]) == norm(b[it]) }
        return when {
            same(server, intended(f.op)) -> Plan.ALREADY_DONE
            same(server, f.base) -> Plan.RETRY
            else -> Plan.CHANGED_BY_FAMILY
        }
    }

    /** 다시 보내기 결과 한 줄 */
    fun resultLine(f: Failure, plan: Plan): String = when (plan) {
        Plan.RETRY -> "${f.title} — 다시 보냈어요."
        Plan.ALREADY_DONE -> "${f.title} — 이미 가족 기록에 반영돼 있어요."
        Plan.CHANGED_BY_FAMILY -> "${f.title} — 그사이 가족이 바꿔서 가족 기록을 그대로 뒀어요. 필요하면 지금 화면에서 다시 고쳐 주세요."
    }

    // ---------- 무엇에 대한 변경인지 ----------

    /** 사람이 알아볼 대상 이름. [old]·[new] 어느 쪽에 있든 찾는다. */
    fun target(op: FamilySchema.Op, old: AppData, new: AppData, today: LocalDate = LocalDate.now()): String {
        val members = (old.members + new.members).associateBy { it.id }
        val meds = (old.meds + new.meds).associateBy { it.id }
        fun medName(medId: String) = meds[medId]?.let { m -> listOfNotNull(members[m.memberId]?.name, m.name).joinToString(" · ") } ?: "약"
        return when (op.collection) {
            "" -> "가족 시간대"
            FamilySchema.PEOPLE -> members[op.id]?.name ?: "가족"
            FamilySchema.MEDS -> medName(op.id)
            FamilySchema.LOGS -> {
                val key = (new.intakes.keys + old.intakes.keys).firstOrNull { FamilySchema.logId(it) == op.id }
                    ?: (op as? FamilySchema.Op.Create)?.data?.let { FamilySchema.doseFrom(it)?.first }
                val parsed = key?.let(Schedule::parseKey) ?: return "복약 기록"
                val (day, medId, time) = parsed
                val d = LocalDate.ofEpochDay(day)
                val dayLabel = when (d) {
                    today -> "오늘"
                    today.minusDays(1) -> "어제"
                    else -> "${d.monthValue}월 ${d.dayOfMonth}일"
                }
                val t = DoseTime.parse(time)?.let { timeLabel(it, new.settings) } ?: ""
                "${medName(medId)} · $dayLabel $t".trim()
            }
            else -> "가족 기록"
        }
    }

    // ---------- 파일로 남기기 ----------

    const val FILE = "sync_failed.json"
    private const val VERSION = 1

    fun encode(list: List<Failure>): String = JSONObject().apply {
        put("v", VERSION)
        put("items", JSONArray().apply {
            list.forEach { f ->
                put(JSONObject().apply {
                    put("fid", f.fid)
                    put("kind", f.op::class.simpleName)
                    put("collection", f.op.collection)
                    put("id", f.op.id)
                    put("data", toJson(opData(f.op)))
                    put("label", f.label)
                    put("target", f.target)
                    put("base", f.base?.let(::toJson) ?: JSONObject.NULL)
                    put("reason", f.reason.name)
                    put("at", f.at)
                })
            }
        })
    }.toString()

    /** 읽지 못하는 항목은 건너뛴다(파일이 깨져도 앱은 뜬다). */
    fun decode(text: String): List<Failure> = runCatching {
        val arr = JSONObject(text).optJSONArray("items") ?: return emptyList()
        (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                val col = o.getString("collection")
                val id = o.getString("id")
                @Suppress("UNCHECKED_CAST")
                val data = (fromJson(o.opt("data")) as? Map<String, Any?>).orEmpty()
                val op = when (o.getString("kind")) {
                    "Put" -> FamilySchema.Op.Put(col, id, data)
                    "Create" -> FamilySchema.Op.Create(col, id, data)
                    "Delete" -> FamilySchema.Op.Delete(col, id)
                    "Update" -> FamilySchema.Op.Update(col, id, data)
                    "UpdateFamily" -> FamilySchema.Op.UpdateFamily(data)
                    else -> return@runCatching null
                }
                @Suppress("UNCHECKED_CAST")
                Failure(
                    fid = o.getString("fid"), op = op,
                    label = o.optString("label", SyncView.opLabel(op)),
                    target = o.optString("target", ""),
                    base = fromJson(o.opt("base")) as? Map<String, Any?>,
                    reason = runCatching { Reason.valueOf(o.getString("reason")) }.getOrDefault(Reason.REJECTED),
                    at = o.optLong("at", 0L),
                )
            }.getOrNull()
        }
    }.getOrDefault(emptyList())

    /** 같은 문서에 대한 거절이 또 오면 마지막 쓰기만, 기준 값은 처음 것을 둔다(처음 거절 전 서버 값이 비교 기준). */
    fun add(list: List<Failure>, f: Failure, max: Int = 50): List<Failure> {
        val prev = list.firstOrNull { it.fid == f.fid && it.key == f.key }
        val merged = if (prev == null) f else f.copy(base = prev.base, reason = if (f.reason == Reason.ACCESS_LOST) f.reason else prev.reason)
        return (list.filterNot { it === prev } + merged).takeLast(max)
    }

    private fun opData(op: FamilySchema.Op): Map<String, Any?> = when (op) {
        is FamilySchema.Op.Put -> op.data
        is FamilySchema.Op.Create -> op.data
        is FamilySchema.Op.Update -> op.fields
        is FamilySchema.Op.UpdateFamily -> op.fields
        is FamilySchema.Op.Delete -> emptyMap()
    }

    /** 숫자는 Long으로(Firestore가 정수를 Long으로 돌려준다), 목록·맵은 안쪽까지 */
    fun norm(v: Any?): Any? = when (v) {
        is Double, is Float -> (v as Number).toDouble().let { if (it % 1.0 == 0.0) it.toLong() else it }
        is Number -> v.toLong()
        is Map<*, *> -> v.entries.associate { it.key.toString() to norm(it.value) }
        is List<*> -> v.map(::norm)
        else -> v
    }

    private fun toJson(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().apply { v.forEach { (k, x) -> put(k.toString(), toJson(x)) } }
        is List<*> -> JSONArray().apply { v.forEach { put(toJson(it)) } }
        is Number -> norm(v)!!
        else -> v
    }

    private fun fromJson(v: Any?): Any? = when (v) {
        null, JSONObject.NULL -> null
        is JSONObject -> v.keys().asSequence().associateWith { fromJson(v.get(it)) }
        is JSONArray -> (0 until v.length()).map { fromJson(v.get(it)) }
        is Number -> norm(v)
        else -> v
    }
}
