package com.festivalgpt.familymeds

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AvatarTest {
    /** v0.4에서 고를 수 있던 이모지 11가지는 모두 같은 뜻의 그림으로 */
    @Test fun v04EmojiMapToVectorAvatars() {
        val expect = mapOf(
            "👩" to AvatarKind.MOM, "👨" to AvatarKind.DAD, "👵" to AvatarKind.GRANDMA, "👴" to AvatarKind.GRANDPA,
            "👧" to AvatarKind.DAUGHTER, "👦" to AvatarKind.SON, "👶" to AvatarKind.BABY, "🧑" to AvatarKind.PERSON,
            "🐶" to AvatarKind.DOG, "🐱" to AvatarKind.CAT, "🌱" to AvatarKind.SPROUT,
        )
        expect.forEach { (emoji, kind) -> assertEquals(emoji, kind, AvatarKind.of(emoji)) }
        assertEquals(11, AvatarKind.entries.size)
    }

    /** 저장 값은 v0.4와 같은 이모지라 Firestore 문서·v0.4 휴대폰과 그대로 호환 */
    @Test fun storedValueStaysV04Compatible() {
        AvatarKind.entries.forEach { k ->
            assertEquals(k.id, AvatarKind.normalize(k.id))
            assertTrue("Firestore icon 필드는 8자까지", k.id.length <= 8)
        }
    }

    @Test fun blankOrUnknownFallsBackToInitial() {
        assertNull(AvatarKind.of(""))
        assertNull(AvatarKind.of(null))
        assertNull(AvatarKind.of("🚀"))
        assertNull(AvatarKind.of("엄"))
        assertEquals("", AvatarKind.normalize("🚀"))
    }

    @Test fun variantsMapToClosestAvatar() {
        assertEquals(AvatarKind.MOM, AvatarKind.of("👩🏻"))            // 피부색
        assertEquals(AvatarKind.DAD, AvatarKind.of("👨🏽"))
        assertEquals(AvatarKind.MOM, AvatarKind.of("👩‍🦳"))           // ZWJ 조합
        assertEquals(AvatarKind.PERSON, AvatarKind.of("🧑‍🦱"))
        assertEquals(AvatarKind.DOG, AvatarKind.of("🐕"))
        assertEquals(AvatarKind.CAT, AvatarKind.of("🐈"))
        assertEquals(AvatarKind.SPROUT, AvatarKind.of("🍀"))
        assertEquals(AvatarKind.SPROUT, AvatarKind.of("☘️"))           // 변형 선택자
        assertEquals(AvatarKind.GRANDMA, AvatarKind.of("grandma"))
        assertEquals("👵", AvatarKind.normalize(" GRANDMA "))
    }

    @Test fun everyAvatarHasArtInsideViewport() {
        AvatarKind.entries.forEach { k ->
            assertTrue(k.name, k.layers.isNotEmpty())
            k.layers.forEach { l ->
                // 절대 좌표 숫자가 격자(0..48) 안인지 대충 확인
                val nums = Regex("-?\\d+(\\.\\d+)?").findAll(l.d).map { it.value.toFloat() }
                assertTrue("${k.name}: ${l.d}", nums.all { it in -48f..48f })
            }
        }
    }
}
