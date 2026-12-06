package com.festivalgpt.parking

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/**
 * 지켜볼 주차 건물 하나. 예: "H1-B 주차빌딩".
 * [floors]가 비면 그 건물의 모든 층. [threshold] 이하로 남으면 알림. [includeTotal]이면 건물 합계도 비교한다.
 */
data class WatchTarget(
    val building: String,
    val floors: List<String> = emptyList(),
    val threshold: Int = DEFAULT_THRESHOLD,
    val includeTotal: Boolean = false,
) {
    fun watches(floor: String): Boolean = floors.isEmpty() || floors.any { OurtParser.floorKey(it) == floor }

    companion object {
        const val DEFAULT_THRESHOLD = 100
        const val MAX_TARGETS = 6
        const val MAX_NAME = 24
    }
}

/** 화면에서 읽은 글자 한 줄과 상자(픽셀). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val height: Int get() = (bottom - top).coerceAtLeast(1)
    val cy: Float get() = (top + bottom) / 2f
}

/** 오른쪽 값 칸 하나를 읽은 상태. */
enum class ValueState {
    /** 정수로 읽음 */
    Count,
    /** "준비중" — 수가 아니므로 알림 대상 아님 */
    Preparing,
    /** 새로고침 버튼에 가렸거나 화면 끝에서 잘렸거나 글자를 알아볼 수 없음 */
    Unreadable,
}

data class FloorReading(val floor: String, val state: ValueState, val count: Int?, val raw: String, val note: String = "")

data class BuildingReading(
    val name: String,
    val totalState: ValueState,
    val total: Int?,
    val totalRaw: String,
    val totalNote: String,
    val floors: List<FloorReading>,
) {
    /** 층 수가 모두 읽혔고 합계도 읽혔을 때 합계가 맞는지. 확인할 수 없으면 null. */
    val sumMatches: Boolean?
        get() {
            if (total == null || floors.isEmpty() || floors.any { it.state == ValueState.Unreadable }) return null
            return floors.sumOf { it.count ?: 0 } == total
        }
}

/** 알림 한 건: 지켜보는 건물·층의 남은 자리가 기준 이하. */
data class LowSpot(val building: String, val floor: String, val count: Int, val threshold: Int) {
    val label: String get() = "$building $floor $count"
}

/**
 * 아우어티(OUR T) 캠퍼스 탭 화면 읽기. 주인이 보낸 화성캠퍼스 캡처 두 장의 배치를 기준으로 한다.
 *
 * 화면 구조: 건물 머리줄("H1-B 주차빌딩", "DSR 주차장" + 오른쪽 큰 합계 숫자) → "지난주 만차시간 HH:MM"(무시) →
 * 층 줄(왼쪽 옥상·1F·B1…, 오른쪽 정수 또는 "준비중"). 다음 건물 머리줄까지가 한 건물 블록이다.
 *
 * 안전 규칙(숫자를 지어내지 않는다):
 * - 상태 표시줄·로고·탭·아래 메뉴(홈·차량정보·고객센터·마이메뉴)·새로고침은 값으로 쓰지 않는다.
 * - 새로고침 버튼(파란 원) 영역에 걸친 값은 [ValueState.Unreadable](가림).
 * - 아래 메뉴 바로 위에서 잘린 줄, 같은 블록 다른 줄보다 눈에 띄게 낮은 줄은 [ValueState.Unreadable](잘림).
 * - 층 이름 오른쪽에 값이 없으면 [ValueState.Unreadable].
 */
object OurtParser {
    /**
     * 건물 머리줄: 영문으로 시작하는 건물 코드 + 한글 2~5자(딩/장으로 끝나고 주·차·치·빌 중 하나 포함).
     * 실제 캡처에서 ML Kit가 "H3 주차발빌딩", "DSR 주치장"처럼 읽어서 접미어는 느슨하게 본다.
     */
    private val HEADER = Regex("""^([a-z][a-z0-9]{0,5})([가-힣]{2,5})$""")
    private val CODE = Regex("""^\s*([A-Za-z][A-Za-z0-9-]{0,7})""")
    private val DIGITS = Regex("""^\d{1,5}$""")
    private val NAV_WORDS = setOf("홈", "차량정보", "고객센터", "마이메뉴")
    private val CHROME_WORDS = setOf("전체", "화성캠퍼스", "ourt", "새로고침")

    data class Result(val buildings: List<BuildingReading>, val refreshVisible: Boolean)

    fun parse(lines: List<OcrLine>): Result {
        val all = lines.filter { it.text.isNotBlank() }
        val refresh = all.filter { compact(it.text).contains("새로고침") }
        // 파란 원은 글자보다 크다: 위로 아이콘, 좌우로 여백. 글자 상자를 넉넉히 키운 영역을 가림 영역으로 본다.
        val covers = refresh.map { r ->
            val h = r.height
            val w = r.right - r.left
            intArrayOf(r.left - w / 3, r.top - h * 3, r.right + w / 3, r.bottom + h)
        }
        val nav = all.filter { compact(it.text) in NAV_WORDS }
        // 메뉴 글자 위에 아이콘이 있으므로 아이콘 높이만큼 더 위를 화면 끝으로 본다.
        val navTop: Int? = nav.minOfOrNull { (it.top - it.height * 2.5f).toInt() }

        fun covered(l: OcrLine) = covers.any { c -> l.right > c[0] && l.left < c[2] && l.bottom > c[1] && l.top < c[3] }
        fun cutOff(l: OcrLine) = navTop != null && l.bottom >= navTop

        val content = all.filter { compact(it.text) !in NAV_WORDS && compact(it.text) !in CHROME_WORDS && !compact(it.text).contains("새로고침") }
        val headers = content.mapNotNull { l -> headerName(l.text)?.let { l to it } }
            .filter { (l, _) -> !cutOff(l) }
            .sortedBy { it.first.top }
        // 층 줄의 보통 높이(화면 전체 기준). 이보다 눈에 띄게 낮은 줄은 위·아래가 잘린 것으로 본다.
        val floorHeights = content.filter { floorKey(it.text) != null }.map { it.height }.sorted()
        val medianH = if (floorHeights.isEmpty()) 0 else floorHeights[floorHeights.size / 2]

        val buildings = headers.mapIndexed { i, (h, name) ->
            val blockEnd = headers.getOrNull(i + 1)?.first?.top ?: Int.MAX_VALUE
            // 머리줄 오른쪽 합계: 머리줄과 그 아래 설명 줄 높이 안쪽, 머리줄보다 오른쪽.
            val totalLine = content.filter { l ->
                l !== h && l.left > h.right && l.cy > h.top && l.cy < h.bottom + h.height * 1.6f && l.top < blockEnd
            }.minByOrNull { kotlin.math.abs(it.cy - h.cy) }
            val (tState, tVal, tNote) = when {
                covers.any { c -> c[1] < h.bottom + h.height * 2 && c[3] > h.top && c[0] > h.left } ->
                    Triple(ValueState.Unreadable, null, "새로고침 버튼에 가림")
                totalLine == null -> Triple(ValueState.Unreadable, null, "합계 숫자 없음")
                cutOff(totalLine) -> Triple(ValueState.Unreadable, null, "화면 끝에서 잘림")
                else -> valueOf(totalLine.text)
            }
            // 층 줄
            val labels = content.filter { l ->
                l.top > h.bottom && l.top < blockEnd && floorKey(l.text) != null && l !== totalLine
            }.sortedBy { it.top }
            val floors = labels.map { lab ->
                val key = floorKey(lab.text)!!
                val v = content.filter { l ->
                    l !== lab && l.left > lab.right + lab.height && floorKey(l.text) == null &&
                        overlapY(l, lab) >= 0.5f * minOf(l.height, lab.height)
                }.minByOrNull { kotlin.math.abs(it.cy - lab.cy) }
                when {
                    cutOff(lab) || (v != null && cutOff(v)) -> FloorReading(key, ValueState.Unreadable, null, v?.text.orEmpty(), "화면 끝에서 잘림")
                    medianH > 0 && lab.height < medianH * 0.75f -> FloorReading(key, ValueState.Unreadable, null, v?.text.orEmpty(), "줄이 잘려 보임")
                    v != null && covered(v) -> FloorReading(key, ValueState.Unreadable, null, v.text, "새로고침 버튼에 가림")
                    covers.any { c -> lab.bottom > c[1] && lab.top < c[3] } && v == null -> FloorReading(key, ValueState.Unreadable, null, "", "새로고침 버튼에 가림")
                    v == null -> FloorReading(key, ValueState.Unreadable, null, "", "값 없음")
                    else -> valueOf(v.text).let { (s, n, note) -> FloorReading(key, s, n, v.text, note) }
                }
            }.distinctBy { it.floor }
            BuildingReading(name, tState, tVal, totalLine?.text.orEmpty(), tNote, floors)
        }
        return Result(buildings, refresh.isNotEmpty())
    }

    /** 지켜보는 건물·층 중 기준 이하인 것. 준비중·못 읽은 값은 절대 포함하지 않는다. */
    fun lowSpots(buildings: List<BuildingReading>, targets: List<WatchTarget>): List<LowSpot> = buildList {
        for (t in targets) {
            val b = buildings.firstOrNull { sameBuilding(it.name, t.building) } ?: continue
            b.floors.filter { it.state == ValueState.Count && t.watches(it.floor) && it.count!! <= t.threshold }
                .forEach { add(LowSpot(b.name, it.floor, it.count!!, t.threshold)) }
            if (t.includeTotal && b.totalState == ValueState.Count && b.total!! <= t.threshold) add(LowSpot(b.name, "합계", b.total, t.threshold))
        }
    }

    private fun valueOf(text: String): Triple<ValueState, Int?, String> {
        val t = compact(text).replace(",", "")
        return when {
            t.contains("준비") -> Triple(ValueState.Preparing, null, "")
            DIGITS.matches(t) -> Triple(ValueState.Count, t.toInt(), "")
            else -> Triple(ValueState.Unreadable, null, "숫자로 읽히지 않음")
        }
    }

    private fun overlapY(a: OcrLine, b: OcrLine): Float = (minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)).coerceAtLeast(0).toFloat()

    /** "1F"/"1층"/"1 F" → "1F", "B1"/"지하1층" → "B1", "옥상" → "옥상". 층 이름이 아니면 null. */
    fun floorKey(text: String): String? {
        val t = compact(text)
        if (t == "옥상") return "옥상"
        Regex("""^(\d{1,2})(f|층)$""").matchEntire(t)?.let { return "${it.groupValues[1].toInt()}F" }
        Regex("""^(?:b|지하)(\d{1,2})(?:f|층)?$""").matchEntire(t)?.let { return "B${it.groupValues[1].toInt()}" }
        return null
    }

    /** "H1-B 주차빌딩" == "h1b", "H1-B" == "H1-B 주차빌딩". H1-A ≠ H1-B. */
    fun sameBuilding(screenName: String, saved: String): Boolean = buildingKey(screenName) == buildingKey(saved)

    fun buildingKey(s: String): String = compact(s).removeSuffix("주차빌딩").removeSuffix("주차장").ifEmpty { compact(s) }

    /** 머리줄이면 "H1-B 주차빌딩"/"DSR 주차장"처럼 정리한 이름, 아니면 null. */
    fun headerName(text: String): String? {
        val m = HEADER.matchEntire(compact(text)) ?: return null
        val kor = m.groupValues[2]
        if (!(kor.endsWith("딩") || kor.endsWith("장"))) return null
        if (kor.none { it in "주차치빌" }) return null
        val code = CODE.find(Normalizer.normalize(text, Normalizer.Form.NFKC))?.groupValues?.get(1)?.uppercase()?.trimEnd('-') ?: return null
        return code + if (kor.endsWith("딩")) " 주차빌딩" else " 주차장"
    }

    internal fun compact(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase().filter { !it.isWhitespace() && it !in "·-_./" }
}

/** 한 번 읽은 결과(앱 화면·알림용). 읽은 원문 전체는 저장하지 않는다. */
data class SpotCheck(
    val at: Long,
    val status: Status,
    val buildings: List<BuildingReading> = emptyList(),
    val low: List<LowSpot> = emptyList(),
    val watchedMissing: List<String> = emptyList(),
    val watchedSeen: Int = 0,
    val lineCount: Int = 0,
    val message: String = "",
) {
    enum class Status { Read, Failed, Cancelled }

    val headline: String
        get() = when (status) {
            Status.Failed -> message.ifBlank { "화면을 읽지 못했어요" }
            Status.Cancelled -> message.ifBlank { "자리 확인을 끝냈어요" }
            Status.Read -> when {
                low.isNotEmpty() -> "남은 자리 적음: " + low.joinToString(", ") { it.label }
                buildings.isEmpty() && lineCount == 0 -> "화면은 읽었지만 글자가 없었어요"
                buildings.isEmpty() -> "화면은 읽었지만 주차 건물을 찾지 못했어요"
                watchedSeen == 0 && watchedMissing.isNotEmpty() -> "화면에 지켜보는 건물이 없어요"
                else -> "기준 이하로 읽힌 층 없음"
            }
        }
}

object SpotCodec {
    fun encodeTargets(list: List<WatchTarget>): String = JSONArray().apply {
        list.forEach {
            put(JSONObject().put("building", it.building).put("floors", JSONArray(it.floors))
                .put("threshold", it.threshold).put("total", it.includeTotal))
        }
    }.toString()

    fun decodeTargets(text: String?): List<WatchTarget> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val a = JSONArray(text)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val fs = o.optJSONArray("floors") ?: JSONArray()
                WatchTarget(
                    o.getString("building"), (0 until fs.length()).map { fs.getString(it) },
                    o.optInt("threshold", WatchTarget.DEFAULT_THRESHOLD), o.optBoolean("total", false),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun encodeCheck(c: SpotCheck?): String = c?.let {
        JSONObject().apply {
            put("at", it.at); put("status", it.status.name); put("lines", it.lineCount); put("message", it.message)
            put("missing", JSONArray(it.watchedMissing)); put("seen", it.watchedSeen)
            put("low", JSONArray().apply { it.low.forEach { l -> put(JSONObject().put("b", l.building).put("f", l.floor).put("n", l.count).put("t", l.threshold)) } })
            put("buildings", JSONArray().apply {
                it.buildings.forEach { b ->
                    put(JSONObject().put("name", b.name).put("ts", b.totalState.name).put("raw", b.totalRaw).put("note", b.totalNote)
                        .apply { b.total?.let { v -> put("total", v) } }
                        .put("floors", JSONArray().apply {
                            b.floors.forEach { f ->
                                put(JSONObject().put("f", f.floor).put("s", f.state.name).put("raw", f.raw).put("note", f.note)
                                    .apply { f.count?.let { v -> put("n", v) } })
                            }
                        }))
                }
            })
        }.toString()
    } ?: ""

    fun decodeCheck(text: String?): SpotCheck? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val o = JSONObject(text)
            val bs = o.optJSONArray("buildings") ?: JSONArray()
            val ls = o.optJSONArray("low") ?: JSONArray()
            val ms = o.optJSONArray("missing") ?: JSONArray()
            SpotCheck(
                at = o.getLong("at"),
                status = SpotCheck.Status.valueOf(o.getString("status")),
                buildings = (0 until bs.length()).map { i ->
                    val b = bs.getJSONObject(i)
                    val fs = b.optJSONArray("floors") ?: JSONArray()
                    BuildingReading(
                        b.getString("name"), ValueState.valueOf(b.getString("ts")),
                        if (b.has("total")) b.getInt("total") else null, b.optString("raw"), b.optString("note"),
                        (0 until fs.length()).map { j ->
                            val f = fs.getJSONObject(j)
                            FloorReading(f.getString("f"), ValueState.valueOf(f.getString("s")), if (f.has("n")) f.getInt("n") else null, f.optString("raw"), f.optString("note"))
                        },
                    )
                },
                low = (0 until ls.length()).map { i -> ls.getJSONObject(i).let { LowSpot(it.getString("b"), it.getString("f"), it.getInt("n"), it.getInt("t")) } },
                watchedMissing = (0 until ms.length()).map { ms.getString(it) },
                watchedSeen = o.optInt("seen", 0),
                lineCount = o.optInt("lines", 0),
                message = o.optString("message", ""),
            )
        }.getOrNull()
    }
}
