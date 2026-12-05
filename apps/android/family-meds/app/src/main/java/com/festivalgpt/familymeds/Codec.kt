package com.festivalgpt.familymeds

import org.json.JSONArray
import org.json.JSONObject

/** 앱 데이터를 JSON 한 덩어리로 저장한다. 버전 필드로 나중에 구조가 바뀌어도 읽을 수 있게 한다. */
object Codec {
    const val VERSION = 1

    fun encode(d: AppData): String {
        val o = JSONObject()
        o.put("v", VERSION)
        o.put("members", JSONArray().apply {
            d.members.forEach { m ->
                put(JSONObject().put("id", m.id).put("name", m.name).put("color", m.color).put("icon", m.icon))
            }
        })
        o.put("meds", JSONArray().apply {
            d.meds.forEach { m ->
                put(JSONObject().apply {
                    put("id", m.id); put("memberId", m.memberId); put("name", m.name)
                    put("amount", m.amount); put("memo", m.memo); put("days", m.days)
                    put("startDay", m.startDay)
                    if (m.endDay != null) put("endDay", m.endDay)
                    put("times", JSONArray().apply { m.times.forEach { put(it.key) } })
                })
            }
        })
        o.put("intakes", JSONObject().apply { d.intakes.forEach { (k, v) -> put(k, v) } })
        o.put("settings", JSONObject().apply {
            put("bigText", d.settings.bigText)
            put("reminders", d.settings.reminders)
            put("slots", JSONObject().apply { d.settings.slotMinutes.forEach { (s, v) -> put(s.name, v) } })
        })
        return o.toString()
    }

    fun decode(text: String): AppData {
        if (text.isBlank()) return AppData()
        val o = JSONObject(text)
        val members = o.optJSONArray("members").objects().map {
            Member(it.getString("id"), it.optString("name"), it.optInt("color"), it.optString("icon"))
        }
        val meds = o.optJSONArray("meds").objects().map { m ->
            val times = m.optJSONArray("times")?.let { a -> (0 until a.length()).mapNotNull { DoseTime.parse(a.optString(it)) } }.orEmpty()
            Med(
                id = m.getString("id"),
                memberId = m.optString("memberId"),
                name = m.optString("name"),
                amount = m.optString("amount"),
                times = times,
                days = m.optInt("days", ALL_DAYS),
                memo = m.optString("memo"),
                startDay = m.optLong("startDay", 0),
                endDay = if (m.has("endDay")) m.getLong("endDay") else null,
            )
        }
        val intakes = HashMap<String, Long>()
        o.optJSONObject("intakes")?.let { i -> i.keys().forEach { k -> intakes[k] = i.optLong(k) } }
        val s = o.optJSONObject("settings")
        val slots = HashMap<Slot, Int>()
        s?.optJSONObject("slots")?.let { j ->
            Slot.entries.forEach { sl -> if (j.has(sl.name)) slots[sl] = j.getInt(sl.name).coerceIn(0, 1439) }
        }
        val settings = Settings(
            slotMinutes = slots,
            bigText = s?.optBoolean("bigText", false) ?: false,
            reminders = s?.optBoolean("reminders", true) ?: true,
        )
        return AppData(members, meds, intakes, settings)
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
