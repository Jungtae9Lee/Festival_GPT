package com.festivalgpt.familymeds

/**
 * 가족 얼굴 그림 세트 (v0.5). 폰마다 모양이 다른 시스템 이모지 대신 앱 안에 넣은 벡터 그림.
 *
 * 이 앱에서 직접 그린 그림이다(외부 아이콘 세트 아님). 48×48 격자, 선 굵기 1.6 하나, 색은 두 가지만:
 *  - 주색(MAIN): 가족 색. 머리카락·옷·귀·잎.
 *  - 얼굴색(FACE): 흰색에 가까운 밝은 색. 얼굴·셔츠 깃.
 * 바탕 동그라미(가족 색의 옅은 색)는 그리는 쪽에서 깐다.
 *
 * 저장·공유 값([Member.icon])은 v0.4와 같은 이모지 문자열 그대로다(예: "👩").
 * 그래서 Firestore 문서도 그대로이고, 아직 v0.4인 가족 휴대폰에서는 이모지로, v0.5에서는 이 그림으로 보인다.
 * 예전·다른 기기에서 들어온 비슷한 이모지(피부색·성별 변형, 🐕 등)도 [of]가 가장 가까운 그림으로 맞춘다.
 *
 * Android/Compose 타입이 없는 순수 데이터라 단위 테스트에서 바로 확인한다.
 */
enum class AvatarKind(val id: String, val label: String) {
    MOM("👩", "엄마"),
    DAD("👨", "아빠"),
    GRANDMA("👵", "할머니"),
    GRANDPA("👴", "할아버지"),
    DAUGHTER("👧", "딸"),
    SON("👦", "아들"),
    BABY("👶", "아기"),
    PERSON("🧑", "사람"),
    DOG("🐶", "강아지"),
    CAT("🐱", "고양이"),
    SPROUT("🌱", "새싹");

    val layers: List<AvatarLayer> get() = AvatarArt.layers(this)

    companion object {
        /** 이모지·별칭 → 그림. 모르는 값이나 빈 값이면 null(이름 첫 글자로 그린다). */
        fun of(icon: String?): AvatarKind? {
            val s = icon?.trim().orEmpty()
            if (s.isEmpty()) return null
            entries.firstOrNull { it.id == s }?.let { return it }
            ALIASES[s.lowercase()]?.let { return it }
            // 피부색(U+1F3FB..1F3FF)·변형 선택자(FE0F)를 떼고, ZWJ 조합(👩‍🦳 등)은 앞 글자로 본다
            val base = buildString {
                var i = 0
                while (i < s.length) {
                    val cp = s.codePointAt(i)
                    i += Character.charCount(cp)
                    if (cp == 0x200D) break
                    if (cp in 0x1F3FB..0x1F3FF || cp == 0xFE0F) continue
                    appendCodePoint(cp)
                }
            }
            entries.firstOrNull { it.id == base }?.let { return it }
            ALIASES[base]?.let { return it }
            val first = if (base.isEmpty()) "" else String(Character.toChars(base.codePointAt(0)))
            return entries.firstOrNull { it.id == first } ?: ALIASES[first]
        }

        /** 저장할 값: 아는 그림이면 그 그림의 이모지 값으로 맞추고, 아니면 "" (이름 첫 글자) */
        fun normalize(icon: String?): String = of(icon)?.id ?: ""

        private val ALIASES: Map<String, AvatarKind> = mapOf(
            // 영어 이름 (앞으로 다른 값 형식이 들어와도 읽을 수 있게)
            "mom" to MOM, "dad" to DAD, "grandma" to GRANDMA, "grandpa" to GRANDPA,
            "daughter" to DAUGHTER, "son" to SON, "baby" to BABY, "person" to PERSON,
            "dog" to DOG, "cat" to CAT, "sprout" to SPROUT,
            // 비슷한 이모지
            "🧓" to GRANDPA, "🧒" to PERSON, "👱" to PERSON, "🙂" to PERSON, "😀" to PERSON, "😊" to PERSON,
            "👸" to DAUGHTER, "🤴" to SON, "👼" to BABY, "🍼" to BABY,
            "🐕" to DOG, "🐩" to DOG, "🦮" to DOG, "🐈" to CAT, "😺" to CAT, "😸" to CAT,
            "🌿" to SPROUT, "☘" to SPROUT, "🍀" to SPROUT, "🪴" to SPROUT, "🌳" to SPROUT, "🌷" to SPROUT,
        )
    }
}

/** 그림 한 겹: SVG 경로(48×48)와 칠하는 방법 */
data class AvatarLayer(val d: String, val paint: AvatarPaint)

enum class AvatarPaint {
    /** 가족 색으로 채움 */
    MAIN,
    /** 얼굴색으로 채우고 가족 색 선(1.6)으로 테두리 */
    FACE_OUTLINED,
    /** 가족 색 선(1.6) */
    LINE,
    /** 얼굴색 선(1.6) — 셔츠 깃처럼 주색 위에 그리는 선 */
    FACE_LINE,
}

object AvatarArt {
    const val VIEWPORT = 48f
    const val STROKE = 1.6f

    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"
    private fun eyes(y: Float, l: Float = 20.8f, rr: Float = 27.2f, r: Float = 1.25f) = circle(l, y, r) + circle(rr, y, r)
    private fun smile(y: Float) = "M21.6 ${y}q2.4 2 4.8 0"

    private fun m(d: String) = AvatarLayer(d, AvatarPaint.MAIN)
    private fun face(d: String) = AvatarLayer(d, AvatarPaint.FACE_OUTLINED)
    private fun line(d: String) = AvatarLayer(d, AvatarPaint.LINE)

    private const val ADULT_BODY = "M7 48C7 39.5 14.5 34 24 34S41 39.5 41 48Z"
    private const val CHILD_BODY = "M10 48C10 41 16.2 36.5 24 36.5S38 41 38 48Z"
    private val ADULT_FACE = circle(24f, 22f, 9f)
    private val CHILD_FACE = circle(24f, 24.5f, 8.6f)
    private val GLASSES = circle(20.8f, 22.6f, 2.7f) + circle(27.2f, 22.6f, 2.7f) + "M23.5 22.4h1"

    fun layers(k: AvatarKind): List<AvatarLayer> = when (k) {
        AvatarKind.MOM -> listOf(
            m("M13.5 23C13.5 15 18 11.5 24 11.5S34.5 15 34.5 23V33.2Q29 35 24 35T13.5 33.2Z"),
            m(ADULT_BODY),
            face(ADULT_FACE),
            m("M15 21.5C15.4 15.8 19.2 12.8 24 12.8S32.6 15.8 33 21.5C29.5 21 26.5 19 24.6 16.4C22.6 19.3 19.3 21.1 15 21.5Z"),
            m(eyes(22.8f)), line(smile(26.4f)),
        )
        AvatarKind.DAD -> listOf(
            m(ADULT_BODY),
            AvatarLayer("M20.5 34.3L24 38.6L27.5 34.3", AvatarPaint.FACE_LINE),
            face(ADULT_FACE),
            m("M15.2 20.6C14.9 14.8 18.8 12 24 12S33.1 14.8 32.8 20.6C31.5 18.3 28.5 17.1 24 17.1S16.5 18.3 15.2 20.6Z"),
            m(eyes(22.8f)), line(smile(26.4f)),
        )
        AvatarKind.GRANDMA -> listOf(
            m(circle(24f, 10.6f, 3.8f)),
            m(ADULT_BODY),
            face(ADULT_FACE),
            m("M15 21C15 15.5 19 12.5 24 12.5S33 15.5 33 21C30.5 18.6 27.5 17.6 24 17.6S17.5 18.6 15 21Z"),
            line(GLASSES),
            m(eyes(22.6f, r = 1f)), line(smile(26.6f)),
        )
        AvatarKind.GRANDPA -> listOf(
            m(ADULT_BODY),
            AvatarLayer("M20.5 34.3L24 38.6L27.5 34.3", AvatarPaint.FACE_LINE),
            face(ADULT_FACE),
            m("M15.3 25C14.6 20.5 15.6 17.5 17.6 16.3C17.3 19 17.3 22 17.8 25Z"),
            m("M32.7 25C33.4 20.5 32.4 17.5 30.4 16.3C30.7 19 30.7 22 30.2 25Z"),
            line(GLASSES),
            m(eyes(22.6f, r = 1f)),
            m("M20.8 26.8Q24 24.8 27.2 26.8Q24 28.4 20.8 26.8Z"),
        )
        AvatarKind.DAUGHTER -> listOf(
            m(circle(13.4f, 25f, 3.6f)), m(circle(34.6f, 25f, 3.6f)),
            m(CHILD_BODY),
            face(CHILD_FACE),
            m("M15.4 23.5C15.4 18.2 19.2 15.4 24 15.4S32.6 18.2 32.6 23.5C29.4 23 26.4 21 24 18.6C21.6 21 18.6 23 15.4 23.5Z"),
            m(eyes(25.2f)), line(smile(28.6f)),
        )
        AvatarKind.SON -> listOf(
            m(CHILD_BODY),
            face(CHILD_FACE),
            m("M15.4 23.4C15.2 18 19 15.2 24.4 15.2C29.8 15.2 33 18.6 32.6 23C28 22.6 22.8 21 20 18.2C19 20.4 17.6 22.2 15.4 23.4Z"),
            m("M22.6 16L25.6 12.2L27.4 16Z"),
            m(eyes(25.2f)), line(smile(28.6f)),
        )
        AvatarKind.BABY -> listOf(
            m("M13 48C13 42.5 18 39 24 39S35 42.5 35 48Z"),
            face(circle(24f, 27f, 10f)),
            line("M24 17C23.4 14.2 25.2 12.6 27.2 13.4C28.6 14 28.4 16 26.8 16"),
            m(eyes(27.4f, 20.4f, 27.6f)), line("M21.8 30.6q2.2 1.8 4.4 0"),
        )
        AvatarKind.PERSON -> listOf(
            m(ADULT_BODY),
            face(ADULT_FACE),
            m("M15 21.5C15 15.5 19 12.3 24 12.3S33 15.5 33 21.5C32 19.5 30.6 18 28.6 17.4C26 18.8 20.5 19 17.6 17.8C16.4 18.7 15.6 20 15 21.5Z"),
            m(eyes(22.8f)), line(smile(26.4f)),
        )
        AvatarKind.DOG -> listOf(
            face(circle(24f, 26f, 12f)),
            m("M13.8 17.2C9.4 17.4 7.4 23.6 8.8 29.6C12.4 29.9 14.7 26.4 15.8 20.6Z"),
            m("M34.2 17.2C38.6 17.4 40.6 23.6 39.2 29.6C35.6 29.9 33.3 26.4 32.2 20.6Z"),
            m(eyes(25f, 19.8f, 28.2f)),
            m("M21.4 29.2Q24 27.6 26.6 29.2Q26.2 31.6 24 31.8Q21.8 31.6 21.4 29.2Z"),
            line("M21.4 34q2.6 1.8 5.2 0"),
        )
        AvatarKind.CAT -> listOf(
            m("M13.6 23L14.4 10.8L22.4 16.4Z"),
            m("M34.4 23L33.6 10.8L25.6 16.4Z"),
            face(circle(24f, 27.5f, 11.5f)),
            m(eyes(26.4f, 19.8f, 28.2f)),
            m("M22.6 29.6h2.8l-1.4 1.6Z"),
            line("M21.8 32.6q1.1 1 2.2 0q1.1 1 2.2 0"),
            line("M9.6 28.8l5.2 0.8M9.6 33l5.2-0.8M38.4 28.8l-5.2 0.8M38.4 33l-5.2-0.8"),
        )
        AvatarKind.SPROUT -> listOf(
            line("M24 37.5V24.5"),
            m("M24 29.5C17 30 12.4 26 11.8 18.6C19 18.1 23.5 22.2 24 29.5Z"),
            m("M24 25.5C24 17.8 28.6 13.1 36.2 12.6C36.2 20.4 31.6 25 24 25.5Z"),
            m("M15.5 36.5h17l-2.2 9h-12.6Z"),
        )
    }
}
