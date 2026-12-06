package com.festivalgpt.familymeds

/**
 * 가족 얼굴 그림 세트 (v0.6). 폰마다 모양이 다른 시스템 이모지 대신 앱 안에 넣은 벡터 그림.
 *
 * 이 앱에서 직접 그린 평면 일러스트다(외부 그림 세트 아님, 앱과 같은 조건으로 배포).
 * 48×48 격자, 같은 얼굴 틀·눈·볼·입을 모든 사람 그림이 함께 쓰고, 칠은 [AvatarPaint]의 정해진 톤:
 * 피부 2톤(얼굴·귀목), 머리 3톤(검은 갈색·밤색·흰머리), 옷(가족 색), 흰 깃, 눈·입·볼.
 * 역할별 특징: 할머니 쪽진 머리와 비녀, 할아버지 흰머리·안경·콧수염, 엄마 긴 머리, 아빠 옆가르마 머리·눈썹·넥타이(v0.7 다시 그림),
 * 딸 양갈래와 리본, 아들 짧은 머리와 줄무늬 티, 아기 큰 얼굴·머리 한 가닥·턱받이.
 * 바탕 동그라미(가족 색)는 그리는 쪽에서 깔고 동그라미 밖은 잘라 낸다.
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

/** 그림 한 겹: SVG 경로(48×48)와 칠. [stroke]가 0보다 크면 그 굵기의 선으로 그린다. */
data class AvatarLayer(val d: String, val paint: AvatarPaint, val stroke: Float = 0f)

/**
 * 그림에 쓰는 색. [CLOTH]만 가족 색을 따르고 나머지는 정해진 색(라이트·다크 같음).
 * ARGB 정수라 Compose와 공유 이미지(android.graphics) 양쪽에서 쓴다.
 */
enum class AvatarPaint(val argb: Long) {
    SKIN(0xFFFFDCC2), SKIN_SHADE(0xFFF5BF9B),
    HAIR(0xFF3D2B26), HAIR_SHINE(0xFF57403A), HAIR_BROWN(0xFF7A4E36), HAIR_GRAY(0xFFE4E6EA), HAIR_GRAY_SHADE(0xFFB9BEC6),
    /** 가족 색 (그리는 쪽에서 바꿔 칠함) */
    CLOTH(0xFF888888),
    WHITE(0xFFFFFFFF), EYE(0xFF2E2320), MOUTH(0xFFC0503F), CHEEK(0xFFFFA8A0),
    TONGUE(0xFFFF8A94), GOLD(0xFFE0A93B), RIBBON(0xFFFF5D82), TIE(0xFF35425C), GLASSES(0xFF5A4842),
    FUR_CREAM(0xFFF7E3C4), FUR_BROWN(0xFFA8714D), CAT_ORANGE(0xFFF6A64F), CAT_STRIPE(0xFFDB7A2C), PINK(0xFFFFB4B8),
    LEAF(0xFF6CC56B), LEAF_DARK(0xFF3F9E4C), POT(0xFFE07B52), POT_RIM(0xFFC4613C), SOIL(0xFF6B4636),
}

object AvatarArt {
    const val VIEWPORT = 48f

    private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"
    private fun ellipse(cx: Float, cy: Float, rx: Float, ry: Float) = "M${cx - rx} ${cy}a$rx $ry 0 1 0 ${2 * rx} 0a$rx $ry 0 1 0 ${-2 * rx} 0Z"
    private fun f(d: String, p: AvatarPaint) = AvatarLayer(d, p)
    private fun s(d: String, p: AvatarPaint, w: Float = 1.3f) = AvatarLayer(d, p, w)

    /** 얼굴 틀: 귀·얼굴 (중심 cx=24, cy, 반지름 r) */
    private fun head(cy: Float, r: Float) = listOf(
        f(circle(24f - r + 0.6f, cy + 1f, 2.3f) + circle(24f + r - 0.6f, cy + 1f, 2.3f), AvatarPaint.SKIN_SHADE),
        f(circle(24f, cy, r), AvatarPaint.SKIN),
    )

    /** 눈·볼·웃는 입. dy는 얼굴 중심에서 눈까지 */
    private fun features(cy: Float, gap: Float = 3.6f, eye: Float = 1.25f, cheek: Float = 1.8f, mouth: Boolean = true) = buildList {
        add(f(circle(24f - gap, cy + 1.2f, eye) + circle(24f + gap, cy + 1.2f, eye), AvatarPaint.EYE))
        add(f(circle(24f - gap - 2.2f, cy + 4f, cheek) + circle(24f + gap + 2.2f, cy + 4f, cheek), AvatarPaint.CHEEK))
        if (mouth) add(s("M${24f - 1.9f} ${cy + 4.6f}q1.9 1.7 3.8 0", AvatarPaint.MOUTH))
    }

    private const val ADULT_BODY = "M6 50C6 40.5 14 35 24 35S42 40.5 42 50Z"
    private const val NECK = "M20.6 29h6.8v6.4q-3.4 2.6-6.8 0Z"
    private const val CHILD_BODY = "M10 50C10 42.4 16.2 37.6 24 37.6S38 42.4 38 50Z"
    private const val CHILD_NECK = "M21.2 31h5.6v7q-2.8 2-5.6 0Z"

    fun layers(k: AvatarKind): List<AvatarLayer> = when (k) {
        AvatarKind.MOM -> listOf(
            // 뒤로 내려온 긴 머리
            f("M13.2 22.5C13.2 14.6 17.8 11 24 11S34.8 14.6 34.8 22.5V37.5Q29.4 39 24 39T13.2 37.5Z", AvatarPaint.HAIR),
            f(ADULT_BODY, AvatarPaint.CLOTH),
            f("M19.6 35.4L24 40.6L28.4 35.4Q24 36.8 19.6 35.4Z", AvatarPaint.WHITE),
            f(NECK, AvatarPaint.SKIN_SHADE),
        ) + head(21.5f, 8.8f) + listOf(
            // 옆으로 넘긴 앞머리
            f("M15 21.6C15.2 15.6 19.2 12.4 24 12.4S32.8 15.6 33 21.6C29.4 21 26.2 18.8 24.6 15.9C22.6 19 19.4 21 15 21.6Z", AvatarPaint.HAIR),
            f(circle(15.6f, 26.6f, 1f) + circle(32.4f, 26.6f, 1f), AvatarPaint.GOLD),
        ) + features(21.5f)

        AvatarKind.DAD -> listOf(
            // v0.7 다시 그림: 정장 깃·넥타이(매듭+날)
            f(ADULT_BODY, AvatarPaint.CLOTH),
            f("M19.2 35.2L24 43L28.8 35.2Q24 36.6 19.2 35.2Z", AvatarPaint.WHITE),
            f(NECK, AvatarPaint.SKIN_SHADE),
            f("M22.5 37.2h3l-0.6 2.1h-1.8Z", AvatarPaint.TIE),
            f("M23.1 39.1h1.8l1.2 6.3-2.1 2.3-2.1-2.3Z", AvatarPaint.TIE),
        ) + head(21.5f, 8.8f) + listOf(
            // 볼륨 있게 빗어 넘긴 옆가르마 머리 + 짧은 구레나룻
            f("M15 22.6C14 15.8 17.6 10 24.2 9.9C30.8 9.8 34.2 14.6 33 22.4L31.9 22.2C31.9 20.2 31.6 18.8 31 18C28.2 17.4 23.8 17.2 20.6 14.9Q17.4 16.8 16.6 22.4Z", AvatarPaint.HAIR),
            s("M23.6 12.4C26.2 12.9 28.6 13.9 30.4 15.4", AvatarPaint.HAIR_SHINE, 0.8f),
            // 부드러운 눈썹
            s("M18.9 19.9q1.5-0.9 3.1-0.4M26 19.5q1.6-0.5 3.1 0.4", AvatarPaint.HAIR, 1f),
        ) + features(21.5f, cheek = 1.5f)

        AvatarKind.GRANDMA -> listOf(
            // 쪽진 머리(뒤통수 위 쪽) + 비녀
            f(circle(24f, 10.4f, 4.4f), AvatarPaint.HAIR_GRAY_SHADE),
            s("M17.8 9.4L30.4 11.6", AvatarPaint.GOLD, 1.5f),
            f(circle(30.4f, 11.6f, 1.2f), AvatarPaint.GOLD),
            f(ADULT_BODY, AvatarPaint.CLOTH),
            f("M19.6 35.4L24 39.8L28.4 35.4Q24 36.8 19.6 35.4Z", AvatarPaint.WHITE),
            f(NECK, AvatarPaint.SKIN_SHADE),
            f(circle(24f, 40.6f, 0.9f) + circle(24f, 43.8f, 0.9f), AvatarPaint.WHITE),
        ) + head(22f, 8.8f) + listOf(
            // 가운데 가르마로 빗어 넘긴 흰머리
            f("M14.9 23.2C14.4 16.4 18.6 12.8 24 12.8S33.6 16.4 33.1 23.2C32 19.8 29.4 17.4 24.6 17C24.4 16.4 24.2 15.8 24 15.2C23.8 15.8 23.6 16.4 23.4 17C18.6 17.4 16 19.8 14.9 23.2Z", AvatarPaint.HAIR_GRAY),
            s("M24 15.4V17", AvatarPaint.HAIR_GRAY_SHADE, 0.9f),
        ) + features(22f, mouth = true)

        AvatarKind.GRANDPA -> listOf(
            f(ADULT_BODY, AvatarPaint.CLOTH),
            f("M19.4 35.2L24 40.6L28.6 35.2Q24 36.6 19.4 35.2Z", AvatarPaint.WHITE),
            f(NECK, AvatarPaint.SKIN_SHADE),
            f(circle(21.4f, 43.4f, 0.8f) + circle(21.8f, 47f, 0.8f), AvatarPaint.HAIR_GRAY_SHADE),
        ) + head(21.5f, 8.8f) + listOf(
            // 정수리는 벗겨지고 옆머리만 흰머리
            f("M14.8 24.6C13.8 19.4 15.2 15.6 18.2 14.2C17.8 17.4 18 21 18.6 24.6Z", AvatarPaint.HAIR_GRAY),
            f("M33.2 24.6C34.2 19.4 32.8 15.6 29.8 14.2C30.2 17.4 30 21 29.4 24.6Z", AvatarPaint.HAIR_GRAY),
            f("M21 13.4Q24 11.2 27 13.4Q24 12.6 21 13.4Z", AvatarPaint.HAIR_GRAY_SHADE),
            s("M18.6 18.6q2-1 3.8 0M25.6 18.6q1.8-1 3.8 0", AvatarPaint.HAIR_GRAY_SHADE, 1.4f),
        ) + features(21.5f, mouth = false) + listOf(
            s(circle(20.4f, 22.7f, 3f) + circle(27.6f, 22.7f, 3f) + "M23.4 22.4h1.2", AvatarPaint.GLASSES, 1.2f),
            // 콧수염
            f("M20.4 26.6Q22.4 24.8 24 26Q25.6 24.8 27.6 26.6Q24 28.6 20.4 26.6Z", AvatarPaint.HAIR_GRAY),
        )

        AvatarKind.DAUGHTER -> listOf(
            // 양갈래 머리와 리본
            f(ellipse(13.6f, 29.4f, 3.6f, 4.6f) + ellipse(34.4f, 29.4f, 3.6f, 4.6f), AvatarPaint.HAIR_BROWN),
            f(CHILD_BODY, AvatarPaint.CLOTH),
            f("M20.4 38L24 41.6L27.6 38Q24 39 20.4 38Z", AvatarPaint.WHITE),
            f(CHILD_NECK, AvatarPaint.SKIN_SHADE),
        ) + head(24.4f, 8.4f) + listOf(
            f("M15.6 25C15.4 18.8 19.2 15.6 24 15.6S32.6 18.8 32.4 25C29.6 23.6 27.4 21.8 26 19.6C24.2 21.8 20.4 23.8 15.6 25Z", AvatarPaint.HAIR_BROWN),
            f("M12.4 22.4l3.6 1.6-3.2 2.4Z" + "M18.6 22.6l-3.6 1.4 3.2 2.6Z", AvatarPaint.RIBBON),
            f("M29.4 22.6l3.6 1.4-3.2 2.6Z" + "M35.6 22.4l-3.6 1.6 3.2 2.4Z", AvatarPaint.RIBBON),
        ) + features(24.4f, gap = 3.4f)

        AvatarKind.SON -> listOf(
            f(CHILD_BODY, AvatarPaint.CLOTH),
            s("M11.6 44.2h24.8", AvatarPaint.WHITE, 1.8f),
            f(CHILD_NECK, AvatarPaint.SKIN_SHADE),
        ) + head(24.4f, 8.4f) + listOf(
            // 짧은 머리 + 솟은 머리카락 한 올
            f("M15.7 24.2C15.2 18.6 18.8 15.4 24.2 15.4C29.4 15.4 33.2 18.4 32.4 24C30.8 21.6 28.6 20.2 25.8 19.6C24.4 21 22 21.6 19.8 21.2C18.2 21.8 16.8 22.8 15.7 24.2Z", AvatarPaint.HAIR),
            f("M22.8 15.8C22.6 13.6 23.8 12 26.4 11.8C25.4 13 25.4 14.4 26 15.8Z", AvatarPaint.HAIR),
        ) + features(24.4f, gap = 3.4f)

        AvatarKind.BABY -> listOf(
            f("M13 50C13 43.6 18 39.6 24 39.6S35 43.6 35 50Z", AvatarPaint.CLOTH),
            // 턱받이
            f("M18.6 38.6Q24 44.6 29.4 38.6Q24 36.8 18.6 38.6Z", AvatarPaint.WHITE),
        ) + head(26.4f, 10.4f) + listOf(
            s("M24 16.4C23.2 13.4 25.2 11.6 27.4 12.6C28.8 13.4 28.4 15.4 26.8 15.4", AvatarPaint.HAIR_BROWN, 1.5f),
        ) + features(27.2f, gap = 3.8f, eye = 1.3f, cheek = 2.2f, mouth = false) + listOf(
            f(ellipse(24f, 32.6f, 1.6f, 1.2f), AvatarPaint.MOUTH),
        )

        AvatarKind.PERSON -> listOf(
            f(ADULT_BODY, AvatarPaint.CLOTH),
            // 후드 끈
            s("M21 37v5M27 37v5", AvatarPaint.WHITE, 1.3f),
            f(NECK, AvatarPaint.SKIN_SHADE),
        ) + head(21.5f, 8.8f) + listOf(
            f("M14.9 22.4C14.6 15.4 18.8 12 24 12S33.4 15.4 33.1 22.4C32 19.6 30.4 17.8 28.4 17.2C25.8 18.8 20.4 19 17.6 17.8C16.4 19 15.6 20.6 14.9 22.4Z", AvatarPaint.HAIR_BROWN),
        ) + features(21.5f)

        AvatarKind.DOG -> listOf(
            f(circle(24f, 26f, 12f), AvatarPaint.FUR_CREAM),
            // 한쪽 눈 얼룩
            f("M26.4 17.2C31 16.6 33.8 19.6 33.4 24C31.6 25.6 28 25 26.6 22.6C25.6 20.8 25.6 18.6 26.4 17.2Z", AvatarPaint.FUR_BROWN),
            // 늘어진 귀
            f("M14.4 16.2C9.4 16.2 7 22.8 8.4 29.8C12.6 30.4 15.4 26.6 16.6 20.4Z", AvatarPaint.FUR_BROWN),
            f("M33.6 16.2C38.6 16.2 41 22.8 39.6 29.8C35.4 30.4 32.6 26.6 31.4 20.4Z", AvatarPaint.FUR_BROWN),
            f(ellipse(24f, 31.2f, 5.6f, 4.4f), AvatarPaint.WHITE),
            f(circle(19.8f, 24f, 1.4f) + circle(28.2f, 24f, 1.4f), AvatarPaint.EYE),
            f("M21.6 28.6Q24 27.2 26.4 28.6Q26 30.8 24 31Q22 30.8 21.6 28.6Z", AvatarPaint.EYE),
            f("M22.6 33.2h2.8v1.6q-1.4 1.8-2.8 0Z", AvatarPaint.TONGUE),
            s("M21.2 32.4q1.4 1.2 2.8 0q1.4 1.2 2.8 0", AvatarPaint.EYE, 1f),
            f(circle(16.2f, 29f, 1.8f) + circle(31.8f, 29f, 1.8f), AvatarPaint.CHEEK),
        )

        AvatarKind.CAT -> listOf(
            f("M13.4 24L13.8 10.2L23 16.4Z", AvatarPaint.CAT_ORANGE),
            f("M34.6 24L34.2 10.2L25 16.4Z", AvatarPaint.CAT_ORANGE),
            f("M15.4 19.4L15.6 13.6L19.6 16.4Z", AvatarPaint.PINK),
            f("M32.6 19.4L32.4 13.6L28.4 16.4Z", AvatarPaint.PINK),
            f(ellipse(24f, 27.4f, 12.2f, 11.2f), AvatarPaint.CAT_ORANGE),
            // 이마 줄무늬
            f("M22.6 16.4h2.8l-1.4 4.6Z" + "M18.4 17.6l2.2-0.8 0.4 3.6Z" + "M29.6 17.6l-2.2-0.8-0.4 3.6Z", AvatarPaint.CAT_STRIPE),
            f(ellipse(24f, 32f, 6f, 4.4f), AvatarPaint.WHITE),
            f(ellipse(19.6f, 26.4f, 1.5f, 1.8f) + ellipse(28.4f, 26.4f, 1.5f, 1.8f), AvatarPaint.EYE),
            f("M22.4 29.6h3.2l-1.6 1.8Z", AvatarPaint.PINK),
            s("M21.8 32.6q1.1 1 2.2 0q1.1 1 2.2 0", AvatarPaint.EYE, 1f),
            s("M9.4 29.2l5.4 0.8M9.4 33.4l5.4-0.8M38.6 29.2l-5.4 0.8M38.6 33.4l-5.4-0.8", AvatarPaint.EYE, 0.9f),
        )

        AvatarKind.SPROUT -> listOf(
            s("M24 37V24.4", AvatarPaint.LEAF_DARK, 2f),
            f("M24 30C16.6 30.6 11.8 26.4 11.2 18.6C18.8 18 23.4 22.4 24 30Z", AvatarPaint.LEAF),
            s("M23.2 29.2C19.6 26.6 16.8 23.4 14.6 20.6", AvatarPaint.LEAF_DARK, 0.9f),
            f("M24 25.6C24 17.6 28.8 12.6 36.8 12.2C36.8 20.4 32 25.2 24 25.6Z", AvatarPaint.LEAF_DARK),
            s("M24.8 24.8C28 21.6 31 18.4 34.4 14.8", AvatarPaint.LEAF, 0.9f),
            f("M15.2 37.4h17.6l-2.4 10h-12.8Z", AvatarPaint.POT),
            f("M14 35.2h20v3.6h-20Z", AvatarPaint.POT_RIM),
            f(ellipse(24f, 35.2f, 9.4f, 1.2f), AvatarPaint.SOIL),
        )
    }
}
