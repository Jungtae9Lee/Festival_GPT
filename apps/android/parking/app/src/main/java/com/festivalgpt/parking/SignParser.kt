package com.festivalgpt.parking

/**
 * 사진에서 읽은 글자(기둥·벽 표지) → 층·구역 후보.
 *
 * 입력은 글자 인식기가 돌려준 줄 목록이며, 글자 크기가 큰 줄(멀리서도 보이는 표지)이 앞에 오도록
 * 정렬해서 넣는다. 앞에 있는 후보가 자동 선택된다.
 *
 * 읽는 형태:
 * - 층: `B2`, `B2F`, `B2층`, `지하2층`, `지하 2`, `2층`, `지상 3층`, `3F`
 * - 구역: `C-17`, `C17`, `C 17`, `C구역 17`, `C구역 17번`, 한 줄에 `C`만, 한 줄에 `17`만, `17번`
 */
object SignParser {
    data class Result(
        val floors: List<String>,
        val zones: List<String>,
        /** 화면에 "읽은 글자"로 보여 줄 짧은 줄들 */
        val lines: List<String>,
    ) {
        val floor: String? get() = floors.firstOrNull()
        val zone: String? get() = zones.firstOrNull()
        val isEmpty: Boolean get() = floors.isEmpty() && zones.isEmpty()
    }

    private val UNDERGROUND = Regex("""지하\s*([1-9])(?![0-9])\s*층?""")
    private val ABOVE = Regex("""지상\s*([1-9][0-9]?)\s*층""")
    private val B_FLOOR = Regex("""(?<![A-Z0-9])B\s?([1-9])(?![0-9])\s*(?:F|층)?(?![0-9]|\s?-\s?[0-9])""")
    private val NUM_FLOOR = Regex("""(?<![A-Z0-9\-])([1-9][0-9]?)\s*(?:F|층)(?![A-Z0-9])""")

    private val LETTER_NUMBER = Regex("""(?<![A-Z0-9])([A-Z])\s?[-–—_.·]?\s?([0-9OIL]{1,4})(?![A-Z0-9])""")
    private val LETTER_AREA = Regex("""(?<![A-Z0-9])([A-Z])\s*구역(?:\s*([0-9]{1,4})\s*번?)?""")
    private val LONE_LETTER = Regex("""^([A-Z])$""")
    private val LONE_NUMBER = Regex("""^(?:NO\.?\s*)?([0-9]{1,4})\s*번?$""")
    private val NUMBER_BEON = Regex("""(?<![0-9])([0-9]{1,4})\s*번(?!지|출)""")

    fun parse(rawLines: List<String>): Result {
        val lines = rawLines.map { normalize(it) }.filter { it.isNotBlank() }
        val floors = LinkedHashSet<String>()
        val combined = LinkedHashSet<String>()
        val letters = LinkedHashSet<String>()
        val numbers = LinkedHashSet<String>()

        for (line in lines) {
            // 층으로 쓰인 부분은 구역 검사에서 지운다("B2 C-17" → " C-17").
            var rest = line
            fun takeFloor(r: Regex, toFloor: (MatchResult) -> String?) {
                r.findAll(rest).toList().forEach { m ->
                    toFloor(m)?.let { floors += it }
                }
                rest = r.replace(rest, " ")
            }
            takeFloor(UNDERGROUND) { "B${it.groupValues[1]}" }
            takeFloor(ABOVE) { m -> m.groupValues[1].toInt().takeIf { it in 1..20 }?.let { "${it}F" } }
            takeFloor(B_FLOOR) { "B${it.groupValues[1]}" }
            takeFloor(NUM_FLOOR) { m -> m.groupValues[1].toInt().takeIf { it in 1..20 }?.let { "${it}F" } }

            LETTER_AREA.findAll(rest).forEach { m ->
                val num = m.groupValues[2]
                if (num.isNotEmpty()) combined += ParkingLogic.zoneOf(m.groupValues[1], trimZeros(num))
                else letters += m.groupValues[1]
            }
            rest = LETTER_AREA.replace(rest, " ")

            LETTER_NUMBER.findAll(rest).forEach { m ->
                val tail = m.groupValues[2]
                if (tail.any { it.isDigit() }) {
                    val digits = tail.replace('O', '0').replace('I', '1').replace('L', '1')
                    combined += ParkingLogic.zoneOf(m.groupValues[1], trimZeros(digits))
                }
            }
            rest = LETTER_NUMBER.replace(rest, " ")

            val t = rest.trim()
            LONE_LETTER.find(t)?.let { letters += it.groupValues[1] }
            LONE_NUMBER.find(t)?.let { numbers += trimZeros(it.groupValues[1]) }
                ?: NUMBER_BEON.findAll(t).forEach { numbers += trimZeros(it.groupValues[1]) }
        }

        val zones = LinkedHashSet<String>()
        zones += combined
        if (letters.isNotEmpty() && numbers.isNotEmpty()) zones += ParkingLogic.zoneOf(letters.first(), numbers.first())
        if (combined.isEmpty()) {
            zones += letters
            zones += numbers
        }
        return Result(floors.toList(), zones.toList(), rawLines.map { it.trim() }.filter { it.isNotEmpty() && it.length <= 24 }.distinct().take(8))
    }

    /** 대문자, 전각 → 반각, 여러 공백 → 하나. */
    fun normalize(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) {
            sb.append(
                when (c) {
                    in '！'..'～' -> c - 0xFEE0
                    '　' -> ' '
                    else -> c
                },
            )
        }
        return sb.toString().uppercase().replace(Regex("""\s+"""), " ").trim()
    }

    private fun trimZeros(n: String): String = n.trimStart('0').ifEmpty { "0" }
}
