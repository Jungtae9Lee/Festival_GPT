package com.festivalgpt.familymeds

import org.json.JSONArray
import org.json.JSONObject

/** 앱 데이터를 JSON 한 덩어리로 저장한다. 버전 필드로 나중에 구조가 바뀌어도 읽을 수 있게 한다. */
object Codec {
    const val VERSION = 2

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
        o.put("checkedBy", JSONObject().apply { d.checkedBy.forEach { (k, v) -> put(k, v) } })
        o.put("drinks", JSONArray().apply {
            d.drinks.values.forEach { drink ->
                put(JSONObject().put("id", drink.id).put("memberId", drink.memberId)
                    .put("day", drink.day).put("type", drink.type).put("at", drink.at).put("by", drink.by))
            }
        })
        d.family?.let { f ->
            o.put("family", JSONObject().apply {
                put("id", f.familyId); put("name", f.name)
                if (f.meId != null) put("me", f.meId)
                put("syncedAt", f.syncedAt ?: -1L)
            })
        }
        o.put("settings", JSONObject().apply {
            put("textSize", d.settings.textSize.name)
            put("font", d.settings.font.id)
            put("style", d.settings.style.id)
            // v0.5 이하로 되돌려 설치해도 큰 글씨가 이어지게
            put("bigText", d.settings.textSize.scale >= TextSize.XLARGE.scale)
            put("reminders", d.settings.reminders)
            put("mineOnly", d.settings.remindMineOnly)
            put("slotDefaults", d.settings.slotDefaults)
            put("customNames", JSONArray(d.settings.customNames))
            put("hiddenNames", JSONArray(d.settings.hiddenNames.toList()))
            put("drinkCustom", JSONArray(d.settings.drinkChoices.custom))
            put("drinkHidden", JSONArray(d.settings.drinkChoices.hidden.toList()))
            put("drinkLast", d.settings.drinkChoices.last)
            if (d.settings.localMeId.isNotEmpty()) put("localMe", d.settings.localMeId)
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
            textSize = TextSize.parse(s?.optString("textSize"))
                ?: if (s?.optBoolean("bigText", false) == true) TextSize.XLARGE else TextSize.NORMAL,
            font = AppFont.parse(s?.optString("font")),
            style = AppStyle.parse(s?.optString("style")),
            reminders = s?.optBoolean("reminders", true) ?: true,
            remindMineOnly = s?.optBoolean("mineOnly", false) ?: false,
            // 이 값이 없던 v0.7 이하 데이터는 1 → 앱이 켜질 때 SlotDefaults.migrate
            slotDefaults = s?.optInt("slotDefaults", 1) ?: SlotDefaults.CURRENT,
            customNames = s?.optJSONArray("customNames").strings().map { NameChips.clean(it) }.filter { it.isNotEmpty() }.distinct(),
            drinkChoices = DrinkChoices(
                s?.optJSONArray("drinkCustom").strings(),
                s?.optJSONArray("drinkHidden").strings().toSet(),
                s?.optString("drinkLast").orEmpty(),
            ),
            localMeId = s?.optString("localMe").orEmpty(),
            hiddenNames = s?.optJSONArray("hiddenNames").strings().map { NameChips.clean(it) }.filter { it.isNotEmpty() }.toSet(),
        )
        val checkedBy = HashMap<String, String>()
        o.optJSONObject("checkedBy")?.let { c -> c.keys().forEach { k -> if (k in intakes) checkedBy[k] = c.optString(k) } }
        val family = o.optJSONObject("family")?.let { f ->
            f.optString("id").takeIf { it.isNotBlank() }?.let { id ->
                FamilyLink(
                    id, if (f.has("me")) f.getString("me") else null, f.optString("name"),
                    // 키가 없으면 이전 버전 데이터 = 이미 받은 적 있음(0), -1은 아직 못 받음(null)
                    syncedAt = if (f.has("syncedAt")) f.optLong("syncedAt", 0L).takeIf { it >= 0 } else 0L,
                )
            }
        }
        val drinks = o.optJSONArray("drinks").objects().mapNotNull { j ->
            runCatching {
                Drink(j.getString("id"), j.getString("memberId"), j.getLong("day"),
                    j.getString("type"), j.optLong("at"), j.optString("by"))
            }.getOrNull()
        }.associateBy { it.id }
        return AppData(members, meds, intakes, checkedBy, settings, family, drinks)
    }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it, null) }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
