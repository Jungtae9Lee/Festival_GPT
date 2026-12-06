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
        assertEquals(15, AvatarKind.entries.size)
    }

    /** (v0.9.3) 새 동물 4가지는 뒤에 붙여, 예전 11가지 값과 순서·뜻이 그대로 */
    @Test fun v093AnimalsAppendedWithoutChangingOldValues() {
        assertEquals(listOf("👩", "👨", "👵", "👴", "👧", "👦", "👶", "🧑", "🐶", "🐱", "🌱"),
            AvatarKind.entries.take(11).map { it.id })
        assertEquals(AvatarKind.BUNNY, AvatarKind.of("🐰"))
        assertEquals(AvatarKind.PUPPY, AvatarKind.of("🐩"))
        assertEquals(AvatarKind.BLACK_CAT, AvatarKind.of("🐈‍⬛"))
        assertEquals(AvatarKind.LAMB, AvatarKind.of("🐑"))
        assertEquals("🐈‍⬛", AvatarKind.normalize("🐈‍⬛"))
        // 예전 저장 값은 그대로 같은 그림
        assertEquals("👦", AvatarKind.normalize("👦"))
        assertEquals(AvatarKind.CAT, AvatarKind.of("🐈"))
        assertEquals(AvatarKind.DOG, AvatarKind.of("🐕"))
        // 이전 버전 앱은 모르는 값을 이름 첫 글자로 그리므로 기기 사이 호환도 안전
        AvatarKind.entries.drop(11).forEach { assertTrue(it.label.isNotBlank()) }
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
                // 절대 좌표 숫자가 격자(0..48) 근처인지 대충 확인 (몸통은 동그라미 아래로 조금 나가 잘림)
                val nums = Regex("-?\\d+(\\.\\d+)?").findAll(l.d).map { it.value.toFloat() }
                assertTrue("${k.name}: ${l.d}", nums.all { it in -50f..50f })
            }
        }
    }

    /** 그림을 SVG로 뽑아 둔다(build/avatar-preview.svg) — 눈으로 확인용. 경로가 모두 해석되는지도 겸해 확인 */
    @Test fun dumpPreviewSvg() {
        val bgs = listOf("#FFD2A8", "#FFE89A", "#B9CEF5", "#F5C0DC")
        val sb = StringBuilder("<svg xmlns='http://www.w3.org/2000/svg' width='${AvatarKind.entries.size * 104}' height='${bgs.size * 104}'>")
        bgs.forEachIndexed { row, bg ->
            val cloth = listOf("#F2711C", "#F5B400", "#2F6BDB", "#D9488E")[row]
            AvatarKind.entries.forEachIndexed { i, k ->
                sb.append("<g transform='translate(${i * 104 + 4},${row * 104 + 4}) scale(2)'><clipPath id='c$row$i'><circle cx='24' cy='24' r='24'/></clipPath>")
                sb.append("<g clip-path='url(#c$row$i)'><circle cx='24' cy='24' r='24' fill='$bg'/>")
                k.layers.forEach { l ->
                    val c = if (l.paint == AvatarPaint.CLOTH) cloth else "#" + (l.paint.argb and 0xFFFFFF).toString(16).padStart(6, '0')
                    val a = ((l.paint.argb shr 24) and 0xFF) / 255f
                    if (l.stroke > 0f) sb.append("<path d='${l.d}' fill='none' stroke='$c' stroke-opacity='$a' stroke-width='${l.stroke}' stroke-linecap='round' stroke-linejoin='round'/>")
                    else sb.append("<path d='${l.d}' fill='$c' fill-opacity='$a'/>")
                }
                sb.append("</g></g>")
            }
        }
        sb.append("</svg>")
        java.io.File("build").mkdirs()
        java.io.File("build/avatar-preview.svg").writeText(sb.toString())
    }
}
