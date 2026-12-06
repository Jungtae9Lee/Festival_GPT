package com.festivalgpt.familymeds

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** (v0.9.4) 고양이 아바타 6가지, 음료 종류 고르기·이름 집계, 이 휴대폰 사용자 맨 위 */
class V094Test {
    private val cats = listOf(
        AvatarKind.TABBY_CAT, AvatarKind.TUXEDO_CAT, AvatarKind.CALICO_CAT,
        AvatarKind.CROWN_CAT, AvatarKind.BEANIE_CAT, AvatarKind.STAR_CAT,
    )

    @Test fun catsAppendedAfterV093WithoutChangingOldValues() {
        assertEquals(cats, AvatarKind.entries.drop(15))
        assertEquals(
            listOf("👩", "👨", "👵", "👴", "👧", "👦", "👶", "🧑", "🐶", "🐱", "🌱", "🐰", "🐩", "🐈‍⬛", "🐑"),
            AvatarKind.entries.take(15).map { it.id },
        )
        cats.forEach { k ->
            assertEquals(k, AvatarKind.of(k.id))
            assertEquals(k.id, AvatarKind.normalize(k.id))
            assertTrue("Firestore icon 필드 제한", k.id.length <= 8)
        }
        assertEquals(cats.size, cats.map { it.id }.toSet().size)
        assertEquals(AvatarKind.STAR_CAT, AvatarKind.of("star_cat"))
        // 예전 별칭은 그대로
        assertEquals(AvatarKind.CAT, AvatarKind.of("🐈"))
        assertEquals(AvatarKind.BLACK_CAT, AvatarKind.of("🐈‍⬛"))
    }

    /** v0.9.3 앱은 모르는 값을 ZWJ 앞 글자로 본다: 🐈 → '고양이' 그림으로 보이도록 모두 🐈+ZWJ로 시작 */
    @Test fun olderAppsFallBackToCat() {
        cats.forEach { k ->
            assertTrue(k.name, k.id.startsWith("🐈‍"))
            assertEquals(AvatarKind.CAT, AvatarKind.of(k.id.substringBefore('‍')))
        }
    }

    /** 헬로키티 등 기존 캐릭터와 섞이지 않게: 이름에 'Kitty/키티' 없음, 모든 고양이에 입(입 안·웃는 입 선)이 있음 */
    @Test fun originalCatDesignRules() {
        cats.forEach { k ->
            assertFalse(k.label.contains("키티") || k.name.contains("KITTY") || k.label.lowercase().contains("kitty"))
            val paints = k.layers.map { it.paint }.toSet()
            assertTrue("${k.name} 입", AvatarPaint.MOUTH_IN in paints || k.layers.any { it.stroke > 0f && it.paint == AvatarPaint.EYE && it.d.contains("q1.2") })
            assertTrue(k.name, k.layers.isNotEmpty())
        }
        // 흰 얼굴 고양이 없음: 얼굴(큰 타원) 칠이 흰색이 아님
        cats.forEach { k -> assertTrue(k.name, k.layers.none { it.paint == AvatarPaint.WHITE && it.d.startsWith("M11.8 27.4") }) }
    }

    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.of(2026, 12, 6)
    private val mom = Member("mom", "엄마")
    private val dad = Member("dad", "정태")
    private val son = Member("son", "로운")
    private var n = 0
    private fun drink(m: Member, day: LocalDate, type: String, h: Int = 9): Drink {
        val id = "coffee_%04d".format(n++)
        return Drink(id, m.id, day.toEpochDay(), type, day.atTime(h, 0).atZone(zone).toInstant().toEpochMilli(), m.id)
    }

    @Test fun choosingDrinkRemembersAndAddsCustom() {
        val c = DrinkChoices().choose("바닐라 라떼")
        assertEquals("바닐라 라떼", c.last)
        assertEquals(emptyList<String>(), c.custom)
        val g = c.choose("  녹차 ")
        assertEquals(listOf("녹차"), g.custom)
        assertEquals("녹차", g.last)
        assertTrue("녹차" in g.visible)
        assertEquals(g, g.choose("물"))  // 물은 물 버튼으로만
    }

    @Test fun graphNamesDrinkTypes() {
        val d = AppData(members = listOf(mom, son), drinks = listOf(
            drink(son, today, "바닐라 라떼"), drink(son, today.minusDays(1), "녹차"), drink(son, today.minusDays(2), "바닐라 라떼 "),
            drink(son, today, Drink.WATER), drink(mom, today, "아이스 아메리카노"), drink(son, today.minusDays(7), "콜라"),
        ).associateBy { it.id })
        assertEquals(listOf("바닐라 라떼" to 2, "녹차" to 1), DrinkStats.typeTotals(d, today, son.id))
        assertEquals(listOf("바닐라 라떼" to 2, "녹차" to 1, "아이스 아메리카노" to 1), DrinkStats.typeTotals(d, today))
        assertEquals("바닐라 라떼 2잔 · 녹차 1잔", DrinkStats.typeLine(DrinkStats.typeTotals(d, today, son.id)))
        assertEquals("", DrinkStats.typeLine(DrinkStats.typeTotals(d, today, "nobody")))
        // 하루 시각 목록에도 음료 이름이 남는다
        assertEquals(listOf("바닐라 라떼"), DrinkStats.events(d, today, son.id, zone).filter { it.kind == DrinkStats.EventKind.BEVERAGE }.map { it.name })
    }

    @Test fun ownerComesFirstLocally() {
        val base = AppData(members = listOf(mom, dad, son))
        assertEquals(listOf(mom, dad, son), base.membersOwnerFirst())  // 안 골랐으면 그대로
        val dadPhone = base.copy(settings = Settings(localMeId = "dad"))
        assertEquals(listOf(dad, mom, son), dadPhone.membersOwnerFirst())
        val sonPhone = base.copy(settings = Settings(localMeId = "son"))
        assertEquals(listOf(son, mom, dad), sonPhone.membersOwnerFirst())
        // 지운 사람이면 원래 순서
        assertNull(base.copy(settings = Settings(localMeId = "gone")).owner)
        assertEquals(listOf(mom, dad, son), base.copy(settings = Settings(localMeId = "gone")).membersOwnerFirst())
        // 기기 저장소에 남고(가족 문서와 무관), 예전 데이터는 빈 값
        val round = Codec.decode(Codec.encode(dadPhone))
        assertEquals("dad", round.settings.localMeId)
        assertEquals("", Codec.decode(Codec.encode(base)).settings.localMeId)
    }

    @Test fun familyModeUsesExistingWhoAmI() {
        val d = AppData(members = listOf(mom, dad, son), family = FamilyLink("f1", meId = "son"), settings = Settings(localMeId = "dad"))
        assertEquals(son, d.owner)
        assertEquals(listOf(son, mom, dad), d.membersOwnerFirst())
        assertEquals(listOf(mom, dad, son), d.copy(family = FamilyLink("f1", meId = null)).membersOwnerFirst())
    }
}
