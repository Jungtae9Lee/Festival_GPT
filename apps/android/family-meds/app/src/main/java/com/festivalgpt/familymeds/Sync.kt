package com.festivalgpt.familymeds

import java.security.SecureRandom

/**
 * 가족 공유(Firestore) 문서 구조와 앱 데이터 사이의 변환·변경분 계산·원격 상태 합치기.
 * Firebase 타입을 쓰지 않는 순수 함수라 단위 테스트로 확인한다. 실제 읽기/쓰기는 [Cloud].
 *
 * Firestore 구조 (자세한 설명과 보안 규칙은 firestore.rules, README 참고)
 * ```
 * families/{familyId}                 name, createdBy, createdAt, schema, slotMinutes{MORNING:480,…}
 *   users/{uid}                       참여한 휴대폰(익명 로그인 사용자). meId, joinedAt, code(참여 때 쓴 초대 코드)
 *   people/{memberId}                 구성원: name, color, icon, order
 *   meds/{medId}                      약·영양제 일정: memberId, name, amount, times[], days, memo, startDay, endDay
 *   logs/{logId}                      기록 한 건. kind="dose"(복용), kind="coffee"(음료)
 *                                     공통: kind, day(epochDay), memberId(누구의 기록), at(ms), by(체크한 구성원), byUid
 *                                     dose: medId, time("S:MORNING"/"T:810")  · 문서 id = "{day}_{medId}_{time}"
 *                                     (v0.4) '시간 수정'은 같은 문서의 at만 update
 * invites/{code}                      familyId, createdBy, expiresAt, uses, maxUses
 * joinAttempts/{uid}                  code, count, at  (초대 코드 시도 제한)
 * ```
 */
object FamilySchema {
    const val VERSION = 1
    const val FAMILIES = "families"
    const val USERS = "users"
    const val PEOPLE = "people"
    const val MEDS = "meds"
    const val LOGS = "logs"
    const val INVITES = "invites"
    const val ATTEMPTS = "joinAttempts"
    const val KIND_DOSE = "dose"

    /** 실시간으로 듣는 기록 범위(오늘 포함 지난 N일). 읽기 횟수를 무료 한도 안에 두려고 제한한다. */
    const val WINDOW_DAYS = 45L

    /** 한 번에 보내는 쓰기 묶음(Firestore 배치 한도 500) */
    const val BATCH = 400

    fun windowStart(todayEpochDay: Long): Long = todayEpochDay - WINDOW_DAYS + 1

    /** 복용 기록 문서 id. 같은 복용은 어느 휴대폰에서 체크해도 같은 id → 동시 체크가 한 건으로 모인다. */
    fun logId(intakeKey: String): String = intakeKey.replace('|', '_')

    fun personDoc(m: Member, order: Int): Map<String, Any?> =
        mapOf("name" to m.name.take(40), "color" to m.color.toLong(), "icon" to m.icon.take(8), "order" to order.toLong())

    fun personFrom(id: String, d: Map<String, Any?>): Pair<Member, Int> =
        Member(id, d["name"] as? String ?: "", (d["color"] as? Number)?.toInt() ?: 0, d["icon"] as? String ?: "") to
            ((d["order"] as? Number)?.toInt() ?: 0)

    fun medDoc(m: Med): Map<String, Any?> = mapOf(
        "memberId" to m.memberId,
        "name" to m.name.take(60),
        "amount" to m.amount.take(30),
        "times" to m.times.map { it.key },
        "days" to m.days.toLong(),
        "memo" to m.memo.take(60),
        "startDay" to m.startDay,
        "endDay" to m.endDay,
    )

    fun medFrom(id: String, d: Map<String, Any?>): Med? {
        val memberId = d["memberId"] as? String ?: return null
        val times = (d["times"] as? List<*>)?.mapNotNull { (it as? String)?.let(DoseTime::parse) }.orEmpty()
        return Med(
            id = id,
            memberId = memberId,
            name = d["name"] as? String ?: "",
            amount = d["amount"] as? String ?: "",
            times = times,
            days = (d["days"] as? Number)?.toInt() ?: ALL_DAYS,
            memo = d["memo"] as? String ?: "",
            startDay = (d["startDay"] as? Number)?.toLong() ?: 0L,
            endDay = (d["endDay"] as? Number)?.toLong(),
        )
    }

    /** 복용 기록 문서. [ownerId]는 약 주인(나중에 사람별 조회용), [by]는 체크한 사람. */
    fun doseLogDoc(key: String, ownerId: String, at: Long, by: String?, byUid: String): Map<String, Any?>? {
        val (day, medId, time) = Schedule.parseKey(key) ?: return null
        return mapOf(
            "kind" to KIND_DOSE,
            "day" to day,
            "medId" to medId,
            "time" to time,
            "memberId" to ownerId,
            "at" to at,
            "by" to (by ?: ""),
            "byUid" to byUid,
        )
    }

    /** 기록 문서 → (intakeKey, 체크 시각, 체크한 사람). 복용이 아닌 기록(앞으로 추가될 종류)은 건너뛴다. */
    fun doseFrom(d: Map<String, Any?>): Triple<String, Long, String?>? {
        if (d["kind"] != KIND_DOSE) return null
        val day = (d["day"] as? Number)?.toLong() ?: return null
        val medId = d["medId"] as? String ?: return null
        val time = d["time"] as? String ?: return null
        if (DoseTime.parse(time) == null) return null
        val by = (d["by"] as? String)?.takeIf { it.isNotEmpty() }
        return Triple("$day|$medId|$time", (d["at"] as? Number)?.toLong() ?: 0L, by)
    }

    fun drinkDoc(d: Drink, uid: String): Map<String, Any?> = mapOf(
        "kind" to "coffee", "day" to d.day, "memberId" to d.memberId,
        "type" to d.type, "at" to d.at, "by" to d.by, "byUid" to uid,
    )

    fun drinkFrom(id: String, d: Map<String, Any?>): Drink? {
        if (d["kind"] != "coffee" || !isDrinkId(id)) return null
        val member = (d["memberId"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val type = (d["type"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val day = (d["day"] as? Number)?.toLong()?.takeIf { it in 0..200000 } ?: return null
        val at = (d["at"] as? Number)?.toLong() ?: return null
        return Drink(id, member, day, type, at, (d["by"] as? String).orEmpty())
    }

    fun isDrinkId(id: String): Boolean = id.startsWith("coffee_")

    fun slotsDoc(s: Settings): Map<String, Any?> = s.slotMinutes.entries.associate { (k, v) -> k.name to v.toLong() }

    fun slotsFrom(d: Any?): Map<Slot, Int> {
        val m = d as? Map<*, *> ?: return emptyMap()
        return Slot.entries.mapNotNull { s -> (m[s.name] as? Number)?.toInt()?.coerceIn(0, 1439)?.let { s to it } }.toMap()
    }

    /** Firestore에서 받은 가족 상태 한 벌 */
    data class Remote(
        val name: String = "",
        val slotMinutes: Map<Slot, Int> = emptyMap(),
        val people: List<Pair<Member, Int>> = emptyList(),
        val meds: List<Med> = emptyList(),
        /** intakeKey → (시각, 체크한 사람). [windowStart] 이후 것만. */
        val logs: Map<String, Pair<Long, String?>> = emptyMap(),
        val windowStart: Long = 0,
        val drinks: Map<String, Drink> = emptyMap(),
    )

    /**
     * 원격 상태를 기기 데이터에 합친다. 구성원·약·시간대는 원격이 정답,
     * 기록은 듣는 범위([Remote.windowStart] 이후)만 원격으로 바꾸고 그 전 것은 기기에 남은 것을 둔다.
     * 기기별 설정(글자 크기·글꼴, 알림)과 [AppData.family]는 그대로.
     */
    fun merge(local: AppData, r: Remote): AppData {
        val keepOld = local.intakes.filterKeys { k -> (Schedule.parseKey(k)?.first ?: Long.MIN_VALUE) < r.windowStart }
        val intakes = keepOld + r.logs.mapValues { it.value.first }
        val by = local.checkedBy.filterKeys { it in keepOld } +
            r.logs.mapNotNull { (k, v) -> v.second?.let { k to it } }.toMap()
        val members = r.people.sortedWith(compareBy({ it.second }, { it.first.name })).map { it.first }
        // 약은 기기에 있던 순서를 유지하고 새로 온 것은 뒤에
        val order = local.meds.withIndex().associate { it.value.id to it.index }
        return local.copy(
            members = members,
            meds = r.meds.sortedWith(compareBy({ order[it.id] ?: Int.MAX_VALUE }, { it.name })),
            intakes = intakes,
            drinks = local.drinks.filterValues { it.day < r.windowStart } + r.drinks,
            checkedBy = by,
            settings = local.settings.copy(slotMinutes = r.slotMinutes),
            family = local.family?.let { f -> f.copy(name = r.name.ifBlank { f.name }) },
        )
    }

    /** 하루치 기록만 서버 것으로 바꾼다(알림 직전 확인용). [logs]는 [doseFrom] 결과. */
    fun mergeDay(local: AppData, day: Long, logs: List<Triple<String, Long, String?>>): AppData {
        val isDay = { k: String -> Schedule.parseKey(k)?.first == day }
        val dayLogs = logs.filter { isDay(it.first) }
        return local.copy(
            intakes = local.intakes.filterKeys { !isDay(it) } + dayLogs.associate { it.first to it.second },
            checkedBy = local.checkedBy.filterKeys { !isDay(it) } + dayLogs.mapNotNull { l -> l.third?.let { l.first to it } },
        )
    }

    /** Firestore에 보낼 쓰기 한 건. [collection]이 ""이면 가족 문서 자체. */
    sealed class Op {
        abstract val collection: String
        abstract val id: String

        /** 문서를 통째로 덮어쓴다(구성원·약). */
        data class Put(override val collection: String, override val id: String, val data: Map<String, Any?>) : Op()

        /** 새로 만들기만 한다(기록). 이미 있으면 보안 규칙이 거절 → 먼저 체크한 사람이 남는다. */
        data class Create(override val collection: String, override val id: String, val data: Map<String, Any?>) : Op()

        data class Delete(override val collection: String, override val id: String) : Op()

        /** (v0.4) 있는 문서의 일부 필드만 바꾼다(기록의 복약 시각 수정). 규칙은 기록에서 at만 허용. */
        data class Update(override val collection: String, override val id: String, val fields: Map<String, Any?>) : Op()

        /** 가족 문서 일부 필드 */
        data class UpdateFamily(val fields: Map<String, Any?>) : Op() {
            override val collection = ""
            override val id = ""
        }
    }

    /** 기기에서 바꾼 내용([old]→[new])을 Firestore 쓰기로 바꾼다. */
    fun diff(old: AppData, new: AppData, uid: String): List<Op> {
        val ops = ArrayList<Op>()
        // 구성원 (순서 포함)
        val oldPeople = old.members.withIndex().associate { it.value.id to (it.value to it.index) }
        new.members.forEachIndexed { i, m ->
            if (oldPeople[m.id] != (m to i)) ops += Op.Put(PEOPLE, m.id, personDoc(m, i))
        }
        val newIds = new.members.map { it.id }.toSet()
        old.members.filter { it.id !in newIds }.forEach { ops += Op.Delete(PEOPLE, it.id) }
        // 약
        val oldMeds = old.meds.associateBy { it.id }
        new.meds.forEach { m -> if (oldMeds[m.id] != m) ops += Op.Put(MEDS, m.id, medDoc(m)) }
        val newMedIds = new.meds.map { it.id }.toSet()
        old.meds.filter { it.id !in newMedIds }.forEach { ops += Op.Delete(MEDS, it.id) }
        // 기록
        val owner = (old.meds + new.meds).associate { it.id to it.memberId }
        new.intakes.forEach { (k, at) ->
            val before = old.intakes[k]
            if (before == null) {
                val medId = Schedule.parseKey(k)?.second ?: return@forEach
                doseLogDoc(k, owner[medId] ?: "", at, new.checkedBy[k], uid)?.let { ops += Op.Create(LOGS, logId(k), it) }
            } else if (before != at && Schedule.parseKey(k) != null) {
                ops += Op.Update(LOGS, logId(k), mapOf("at" to at))
            }
        }
        old.intakes.keys.filter { it !in new.intakes }.forEach { ops += Op.Delete(LOGS, logId(it)) }
        new.drinks.forEach { (id, drink) ->
            val before = old.drinks[id]
            if (before == null) ops += Op.Create(LOGS, id, drinkDoc(drink, uid))
            else if (before.at != drink.at) ops += Op.Update(LOGS, id, mapOf("at" to drink.at))
        }
        old.drinks.keys.filter { it !in new.drinks }.forEach { ops += Op.Delete(LOGS, it) }
        // 시간대
        if (old.settings.slotMinutes != new.settings.slotMinutes) {
            ops += Op.UpdateFamily(mapOf("slotMinutes" to slotsDoc(new.settings)))
        }
        return ops
    }

    /** 가족을 새로 만들 때 기기 안 v0.1 데이터를 그대로 올리는 쓰기 목록. */
    fun migration(data: AppData, uid: String): List<Op> = diff(AppData(), data.copy(settings = data.settings.copy(slotMinutes = emptyMap())), uid)
}

/** 6자리 가족 초대 코드. 헷갈리는 글자(0 O 1 I L)는 뺐다. 31^6 ≈ 8.9억 가지. */
object InviteCode {
    const val ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ"
    const val LENGTH = 6

    /** 코드가 살아 있는 시간. 보안 규칙도 최대 2시간까지만 허용한다. */
    const val TTL_MINUTES = 60L
    /** 코드 하나로 참여할 수 있는 휴대폰 수 */
    const val MAX_USES = 10L
    /** 휴대폰(익명 사용자) 하나가 한 시간에 넣어 볼 수 있는 코드 수 (규칙과 같아야 함) */
    const val MAX_ATTEMPTS = 10L

    private val rnd = SecureRandom()

    fun generate(random: java.util.Random = rnd): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** 사용자가 친 글자를 코드로. 공백·하이픈 무시, 소문자 허용. 맞지 않으면 null. */
    fun normalize(input: String): String? {
        val c = input.uppercase().filter { !it.isWhitespace() && it != '-' }
        return c.takeIf { it.length == LENGTH && it.all { ch -> ch in ALPHABET } }
    }

    /** (round2) 코드 입력 칸: 대문자로 바꾸고 코드에 없는 글자는 받지 않는다. [rejected]는 빼 버린 글자(안내용). */
    data class Clean(val code: String, val rejected: String)

    fun cleanInput(raw: String): Clean {
        val up = raw.uppercase().filter { !it.isWhitespace() && it != '-' }
        val ok = up.filter { it in ALPHABET }
        return Clean(ok.take(LENGTH), up.filter { it !in ALPHABET }.toSet().joinToString(""))
    }

    /** 빼 버린 글자가 있을 때 칸 아래 안내 */
    fun rejectedHint(rejected: String): String? = when {
        rejected.isEmpty() -> null
        rejected.all { it in "01ILO" } -> "초대 코드에는 헷갈리는 0·1·I·L·O를 쓰지 않아요. 비슷한 글자를 다시 확인해 주세요."
        else -> "초대 코드는 숫자 2~9와 영문 대문자로만 되어 있어요."
    }

    /** 화면용: "ABC 123" */
    fun pretty(code: String): String = if (code.length == LENGTH) code.substring(0, 3) + " " + code.substring(3) else code
}
