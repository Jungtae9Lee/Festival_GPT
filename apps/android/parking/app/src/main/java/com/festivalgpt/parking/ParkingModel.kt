package com.festivalgpt.parking

import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.ceil

/** 주차 기록 한 건. [endedAt]이 null이면 지금 주차 중. */
data class ParkingSession(
    val parkedAt: Long,
    val floor: String = "",
    val zone: String = "",
    val memo: String = "",
    val photoPath: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val accuracyM: Float? = null,
    val endedAt: Long? = null,
) {
    val hasLocation: Boolean get() = lat != null && lng != null

    /** "B2 · C-17" 형태. 아무것도 없으면 "위치 메모 없음". */
    val placeLabel: String
        get() = listOf(floor, zone).filter { it.isNotBlank() }.joinToString(" · ").ifEmpty { "층·구역 없음" }
}

/** 주차비 계산 규칙. 기본 시간까지 기본 요금, 이후 단위 시간마다 추가 요금, 하루(24시간) 최대 요금. */
data class FeeRule(
    val baseMinutes: Int = 30,
    val baseWon: Int = 0,
    val unitMinutes: Int = 10,
    val unitWon: Int = 0,
    val dailyMaxWon: Int = 0,
) {
    val isSet: Boolean get() = baseWon > 0 || unitWon > 0
}

data class AppSettings(
    val reminderHours: Int = 0,
    val fee: FeeRule = FeeRule(),
)

object ParkingLogic {
    val FLOORS_BASEMENT = listOf("B4", "B3", "B2", "B1")
    val FLOORS_GROUND = listOf("1F", "2F", "3F", "4F")
    const val OUTDOOR = "야외"
    const val HISTORY_LIMIT = 50

    /** 층 한 칸 위/아래. B1 위는 1F, 1F 아래는 B1. 범위 B9~20F. */
    fun stepFloor(floor: String, up: Boolean): String {
        val n = floorToNumber(floor) ?: return if (up) "1F" else "B1"
        var next = if (up) n + 1 else n - 1
        if (next == 0) next = if (up) 1 else -1
        next = next.coerceIn(-9, 20)
        return numberToFloor(next)
    }

    fun floorToNumber(floor: String): Int? {
        val f = floor.trim().uppercase()
        return when {
            f.startsWith("B") -> f.drop(1).toIntOrNull()?.takeIf { it > 0 }?.let { -it }
            f.endsWith("F") -> f.dropLast(1).toIntOrNull()?.takeIf { it > 0 }
            else -> null
        }
    }

    fun numberToFloor(n: Int): String = if (n < 0) "B${-n}" else "${n}F"

    /** 구역 문자 + 번호 → "C-17", "C", "17". */
    fun zoneOf(letter: String, number: String): String = when {
        letter.isNotEmpty() && number.isNotEmpty() -> "$letter-$number"
        else -> letter + number
    }

    /** 숫자 패드 입력: 최대 4자리, 앞자리 0은 하나만. */
    fun appendDigit(number: String, digit: Char): String {
        if (!digit.isDigit() || number.length >= 4) return number
        if (number == "0") return digit.toString()
        return number + digit
    }

    /** 기록에서 많이 쓴 층 순서(동률이면 최근 순), 최대 [limit]개. */
    fun frequentFloors(history: List<ParkingSession>, limit: Int = 3): List<String> {
        val counts = LinkedHashMap<String, Int>()
        history.sortedByDescending { it.parkedAt }.forEach {
            if (it.floor.isNotBlank()) counts[it.floor] = (counts[it.floor] ?: 0) + 1
        }
        return counts.entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    /** 경과 시간을 "1:05:09" 형태로. */
    fun clock(elapsedMs: Long): String {
        val s = (elapsedMs.coerceAtLeast(0) / 1000)
        return "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
    }

    /** 사람이 읽는 길이: "방금", "12분", "2시간 5분", "1일 3시간". */
    fun duration(elapsedMs: Long): String {
        val m = elapsedMs.coerceAtLeast(0) / 60_000
        return when {
            m < 1 -> "1분 미만"
            m < 60 -> "${m}분"
            m < 60 * 24 -> if (m % 60 == 0L) "${m / 60}시간" else "${m / 60}시간 ${m % 60}분"
            else -> {
                val h = (m / 60) % 24
                if (h == 0L) "${m / 1440}일" else "${m / 1440}일 ${h}시간"
            }
        }
    }

    /** 주차비 추정(원). 규칙이 없으면 null. */
    fun estimateFee(rule: FeeRule, elapsedMs: Long): Int? {
        if (!rule.isSet) return null
        val minutes = ceil(elapsedMs.coerceAtLeast(0) / 60_000.0).toLong()
        fun partial(min: Long): Long {
            if (min <= 0) return 0
            if (min <= rule.baseMinutes) return rule.baseWon.toLong()
            val unit = rule.unitMinutes.coerceAtLeast(1)
            val extraUnits = ceil((min - rule.baseMinutes) / unit.toDouble()).toLong()
            return rule.baseWon + extraUnits * rule.unitWon
        }
        val total = if (rule.dailyMaxWon > 0) {
            val days = minutes / 1440
            val rest = minutes % 1440
            days * rule.dailyMaxWon + minOf(partial(rest), rule.dailyMaxWon.toLong())
        } else partial(minutes)
        return total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun won(amount: Int): String = "%,d원".format(amount)

    private val DAYS = arrayOf("일", "월", "화", "수", "목", "금", "토")

    /** "14:05" */
    fun hhmm(time: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = time }
        return "%02d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
    }

    /** "12월 5일 (목)" */
    fun dateLabel(time: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = time }
        return "${c.get(Calendar.MONTH) + 1}월 ${c.get(Calendar.DAY_OF_MONTH)}일 (${DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]})"
    }

    /** 기록 목록에 쓰는 시작 시각: 오늘이면 "오늘 14:05", 아니면 "12월 5일 (목) 14:05". */
    fun startLabel(time: Long, now: Long): String {
        val a = Calendar.getInstance().apply { timeInMillis = time }
        val b = Calendar.getInstance().apply { timeInMillis = now }
        val sameDay = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
        return (if (sameDay) "오늘" else dateLabel(time)) + " " + hhmm(time)
    }
}

/** 기기 안 저장용 JSON 변환. */
object ParkingCodec {
    fun toJson(s: ParkingSession): JSONObject = JSONObject().apply {
        put("parkedAt", s.parkedAt)
        put("floor", s.floor)
        put("zone", s.zone)
        put("memo", s.memo)
        s.photoPath?.let { put("photo", it) }
        s.lat?.let { put("lat", it) }
        s.lng?.let { put("lng", it) }
        s.accuracyM?.let { put("acc", it.toDouble()) }
        s.endedAt?.let { put("endedAt", it) }
    }

    fun fromJson(o: JSONObject): ParkingSession = ParkingSession(
        parkedAt = o.getLong("parkedAt"),
        floor = o.optString("floor", ""),
        zone = o.optString("zone", ""),
        memo = o.optString("memo", ""),
        photoPath = if (o.has("photo")) o.getString("photo") else null,
        lat = if (o.has("lat")) o.getDouble("lat") else null,
        lng = if (o.has("lng")) o.getDouble("lng") else null,
        accuracyM = if (o.has("acc")) o.getDouble("acc").toFloat() else null,
        endedAt = if (o.has("endedAt")) o.getLong("endedAt") else null,
    )

    fun encode(s: ParkingSession?): String = s?.let { toJson(it).toString() } ?: ""

    fun decode(text: String?): ParkingSession? =
        if (text.isNullOrBlank()) null else runCatching { fromJson(JSONObject(text)) }.getOrNull()

    fun encodeList(list: List<ParkingSession>): String =
        JSONArray().apply { list.forEach { put(toJson(it)) } }.toString()

    fun decodeList(text: String?): List<ParkingSession> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(text)
            (0 until arr.length()).mapNotNull { i -> runCatching { fromJson(arr.getJSONObject(i)) }.getOrNull() }
        }.getOrDefault(emptyList())
    }
}
