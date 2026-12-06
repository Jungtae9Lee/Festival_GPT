package com.festivalgpt.familymeds

/**
 * 가족 얼굴 그림 세트 (v0.6). 폰마다 모양이 다른 시스템 이모지 대신 앱 안에 넣은 벡터 그림.
 *
 * 이 앱에서 직접 그린 평면 일러스트다(외부 그림 세트 아님, 앱과 같은 조건으로 배포).
 * 48×48 격자, 같은 얼굴 틀·눈·볼·입을 모든 사람 그림이 함께 쓰고, 칠은 [AvatarPaint]의 정해진 톤:
 * 피부 2톤(얼굴·귀목), 머리 3톤(검은 갈색·밤색·흰머리), 옷(가족 색), 흰 깃, 눈·입·볼.
 * 역할별 특징: 할머니 쪽진 머리와 비녀, 할아버지 흰머리·안경·콧수염, 엄마 긴 머리, 아빠 옆가르마 머리·눈썹·넥타이(v0.7 다시 그림),
 * 딸 양갈래와 리본, 아들(v0.9.3 다시 그림: 중학생 또래 비율, 짧은 앞머리·눈썹, 후드티와 끈), 아기 큰 얼굴·머리 한 가닥·턱받이.
 * (v0.9.3) 파스텔 동물 4가지 — 노란 리본 토끼, 구름 강아지, 윙크하는 검은 고양이, 분홍 아기 양.
 * 모두 이 앱에서 새로 그린 캐릭터이고 기존 캐릭터(산리오 등)의 모양을 따르지 않는다:
 * 리본은 토끼 귀에, 모든 동물에 입이 있고, 두건·해골·긴 늘어진 귀는 쓰지 않는다.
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
    SPROUT("🌱", "새싹"),
    // v0.9.3 파스텔 동물 친구 4가지 (이 앱에서 새로 그린 오리지널 캐릭터)
    BUNNY("🐰", "리본 토끼"),
    PUPPY("🐩", "구름 강아지"),
    BLACK_CAT("🐈‍⬛", "장난 고양이"),
    LAMB("🐑", "분홍 아기 양");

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
            "bunny" to BUNNY, "puppy" to PUPPY, "black_cat" to BLACK_CAT, "lamb" to LAMB,
            // 비슷한 이모지
            "🧓" to GRANDPA, "🧒" to PERSON, "👱" to PERSON, "🙂" to PERSON, "😀" to PERSON, "😊" to PERSON,
            "👸" to DAUGHTER, "🤴" to SON, "👼" to BABY, "🍼" to BABY,
            "🐕" to DOG, "🦮" to DOG, "🐇" to BUNNY, "🐏" to LAMB, "🐈" to CAT, "😺" to CAT, "😸" to CAT,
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
    /** 옷 그늘(가족 색 위에 반투명) */
    SHADOW(0x29000000),
    BUNNY_FUR(0xFFFFF3EE), BUNNY_SHADE(0xFFF6D9D2), RIBBON_YELLOW(0xFFFFCF4D), RIBBON_YELLOW_DARK(0xFFE9AE2A),
    CLOUD(0xFFFFFFFF), CLOUD_SHADE(0xFFD3E1F2), PUP_EAR(0xFFF2D3AE), NOSE(0xFF5B3B33),
    CAT_BLACK(0xFF35323C), CAT_BLACK_SHINE(0xFF4C4856), EYE_YELLOW(0xFFF7D560), WHISKER(0xFFCFCAD8),
    WOOL_PINK(0xFFFAC4D5), WOOL_PINK_SHADE(0xFFEDA6BE), LAMB_FACE(0xFFFFF5EC), PINK_DEEP(0xFFF28AA0),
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
            // v0.9.3 다시 그림: 초등 고학년~중학생. 어른보다 조금 좁은 어깨, 목 뒤로 접힌 후드, 끈 두 줄
            f("M8 50C8 41.2 15.2 36.4 24 36.4S40 41.2 40 50Z", AvatarPaint.CLOTH),
            f("M14.8 39.4C15.6 35 19.4 33.4 24 33.4S32.4 35 33.2 39.4Q28.6 37.6 24 41.4Q19.4 37.6 14.8 39.4Z", AvatarPaint.CLOTH),
            f("M14.8 39.4C15.6 35 19.4 33.4 24 33.4S32.4 35 33.2 39.4Q28.6 37.6 24 41.4Q19.4 37.6 14.8 39.4Z", AvatarPaint.SHADOW),
            f("M21 29.6h6v6.6q-3 2.6-6 0Z", AvatarPaint.SKIN_SHADE),
            s("M21.6 40.6v5.6M26.4 40.6v5.6", AvatarPaint.WHITE, 1.2f),
            f(circle(21.6f, 46.6f, 0.9f) + circle(26.4f, 46.6f, 0.9f), AvatarPaint.WHITE),
            // 귀·조금 갸름한 얼굴
            f(circle(16.2f, 23.6f, 2.1f) + circle(31.8f, 23.6f, 2.1f), AvatarPaint.SKIN_SHADE),
            f(ellipse(24f, 22.4f, 8.1f, 8.9f), AvatarPaint.SKIN),
            // 짧게 다듬은 머리, 삐죽한 앞머리를 한쪽으로
            f("M15.8 22.8C14.6 15.2 18.6 11.2 24.4 11.2C30.4 11.2 34 15.2 32.4 22.6L31.6 22.4C31.4 20.6 30.9 19.3 30.2 18.4L28.6 19.8L27.9 17.9L25.6 19.6L24.9 17.7L22.1 19.5L21.8 17.8Q18.8 19.4 17 22.8Z", AvatarPaint.HAIR),
            s("M22.6 13.2C25.6 12.8 28.4 13.6 30.2 15.4", AvatarPaint.HAIR_SHINE, 0.8f),
            s("M18.9 21q1.6-0.8 3.2-0.3M25.9 20.7q1.6-0.5 3.2 0.3", AvatarPaint.HAIR, 1.1f),
            f(circle(20.4f, 23.8f, 1.1f) + circle(27.6f, 23.8f, 1.1f), AvatarPaint.EYE),
            f(circle(18.4f, 26.8f, 1.2f) + circle(29.6f, 26.8f, 1.2f), AvatarPaint.CHEEK),
            s("M22.3 27.4q1.7 1.2 3.4 0", AvatarPaint.MOUTH, 1.2f),
        )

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

        AvatarKind.BUNNY -> listOf(
            // 위로 선 귀(안쪽 분홍)와 오른쪽 귀의 노란 리본
            f("M15.6 19.4C13.2 12.2 13.6 3.8 17.6 3.4C21.4 3 22 11.4 21 19Z", AvatarPaint.BUNNY_FUR),
            f("M32.4 19.4C34.8 12.2 34.4 3.8 30.4 3.4C26.6 3 26 11.4 27 19Z", AvatarPaint.BUNNY_FUR),
            f("M16.7 16.8C15.4 11.8 15.8 6.2 17.8 6C19.8 5.8 20 11.6 19.6 16.6Z", AvatarPaint.PINK),
            f("M31.3 16.8C32.6 11.8 32.2 6.2 30.2 6C28.2 5.8 28 11.6 28.4 16.6Z", AvatarPaint.PINK),
            f(ellipse(24f, 29f, 12.8f, 11.4f), AvatarPaint.BUNNY_SHADE),
            f(ellipse(24f, 28.4f, 12.4f, 11f), AvatarPaint.BUNNY_FUR),
            f("M31.6 15.4Q28.2 11.4 26.8 13.4Q26 15.4 26.8 17.4Q28.2 19.4 31.6 15.4Z" +
                "M31.6 15.4Q35 11.4 36.4 13.4Q37.2 15.4 36.4 17.4Q35 19.4 31.6 15.4Z", AvatarPaint.RIBBON_YELLOW),
            f(circle(31.6f, 15.4f, 1.4f), AvatarPaint.RIBBON_YELLOW_DARK),
            f(ellipse(19.4f, 27.6f, 1.4f, 1.7f) + ellipse(28.6f, 27.6f, 1.4f, 1.7f), AvatarPaint.EYE),
            f(circle(19.9f, 27f, 0.45f) + circle(29.1f, 27f, 0.45f), AvatarPaint.WHITE),
            f(circle(15.8f, 31.6f, 2.2f) + circle(32.2f, 31.6f, 2.2f), AvatarPaint.CHEEK),
            f(ellipse(24f, 30.4f, 1.2f, 0.85f), AvatarPaint.PINK_DEEP),
            s("M22.2 31.9q0.9 0.9 1.8 0q0.9 0.9 1.8 0", AvatarPaint.EYE, 0.9f),
        )

        AvatarKind.PUPPY -> {
            // 몽글몽글 구름 머리(동그라미 여럿), 작고 짧은 귀, 갈색 코
            val cloud = circle(24f, 27f, 11.4f) + circle(15.4f, 22f, 4.8f) + circle(19.6f, 17.8f, 5f) +
                circle(24f, 16.4f, 5.2f) + circle(28.4f, 17.8f, 5f) + circle(32.6f, 22f, 4.8f) +
                circle(13.4f, 28.4f, 4.4f) + circle(34.6f, 28.4f, 4.4f) + circle(16.4f, 34f, 4.6f) +
                circle(31.6f, 34f, 4.6f) + circle(24f, 36.6f, 5f)
            listOf(
                AvatarLayer(cloud, AvatarPaint.CLOUD_SHADE, 1.6f),
                f(cloud, AvatarPaint.CLOUD),
                // 짧게 접혀 내려온 귀(머리 옆에 붙음)
                f("M16 17.6C11.4 17.4 9.6 22.4 10.8 27.2C11.6 29.8 14.8 29.4 16 26.8C17.2 24 17.8 20 16 17.6Z", AvatarPaint.PUP_EAR),
                f("M32 17.6C36.6 17.4 38.4 22.4 37.2 27.2C36.4 29.8 33.2 29.4 32 26.8C30.8 24 30.2 20 32 17.6Z", AvatarPaint.PUP_EAR),
                s("M21.8 15.4q2.2-2.6 4.4 0", AvatarPaint.CLOUD_SHADE, 1f),
                f(circle(19.6f, 26.2f, 1.5f) + circle(28.4f, 26.2f, 1.5f), AvatarPaint.EYE),
                f(circle(20.1f, 25.6f, 0.45f) + circle(28.9f, 25.6f, 0.45f), AvatarPaint.WHITE),
                f(circle(16.2f, 30.4f, 2f) + circle(31.8f, 30.4f, 2f), AvatarPaint.CHEEK),
                f("M22 29Q24 27.9 26 29Q25.6 30.8 24 31Q22.4 30.8 22 29Z", AvatarPaint.NOSE),
                f("M23 32.8h2v1.2q-1 1.4-2 0Z", AvatarPaint.TONGUE),
                s("M21.6 32.2q1.2 1 2.4 0q1.2 1 2.4 0", AvatarPaint.NOSE, 0.9f),
            )
        }

        AvatarKind.BLACK_CAT -> listOf(
            f("M13.4 24L13.8 10.2L23 16.4Z", AvatarPaint.CAT_BLACK),
            f("M34.6 24L34.2 10.2L25 16.4Z", AvatarPaint.CAT_BLACK),
            f("M15.4 19.4L15.6 13.6L19.6 16.4Z", AvatarPaint.PINK),
            f("M32.6 19.4L32.4 13.6L28.4 16.4Z", AvatarPaint.PINK),
            f(ellipse(24f, 27.4f, 12.2f, 11.2f), AvatarPaint.CAT_BLACK),
            f(ellipse(19.6f, 19.6f, 2.8f, 1.2f), AvatarPaint.CAT_BLACK_SHINE),
            // 한쪽 눈은 크게 뜨고, 한쪽은 윙크 — 장난스러운 표정
            f(ellipse(19.4f, 26.2f, 2.4f, 2.6f), AvatarPaint.EYE_YELLOW),
            f(ellipse(19.6f, 26.4f, 1.1f, 1.8f), AvatarPaint.EYE),
            f(circle(20.1f, 25.4f, 0.5f), AvatarPaint.WHITE),
            s("M26.4 27.2q2-2.4 4 0", AvatarPaint.EYE_YELLOW, 1.4f),
            f(circle(15.6f, 30.6f, 1.9f) + circle(32.4f, 30.6f, 1.9f), AvatarPaint.PINK_DEEP),
            f("M22.8 29.6h2.4l-1.2 1.4Z", AvatarPaint.PINK),
            s("M21.6 31.6q1.2 1 2.4 0q1.2 1 2.4 0", AvatarPaint.WHISKER, 0.9f),
            f("M24.9 32.3h2v1.6q-1 1.4-2 0Z", AvatarPaint.TONGUE),
            s("M9.4 28.8l5.2 0.8M9.4 33l5.2-0.8M38.6 28.8l-5.2 0.8M38.6 33l-5.2-0.8", AvatarPaint.WHISKER, 0.9f),
        )

        AvatarKind.LAMB -> {
            val wool = circle(24f, 26f, 12f) + circle(24f, 14.6f, 5f) + circle(18.4f, 16.4f, 4.8f) +
                circle(29.6f, 16.4f, 4.8f) + circle(14.4f, 21f, 4.6f) + circle(33.6f, 21f, 4.6f) +
                circle(13f, 27.6f, 4.4f) + circle(35f, 27.6f, 4.4f) + circle(15.6f, 34f, 4.6f) +
                circle(32.4f, 34f, 4.6f) + circle(20.2f, 38f, 4.6f) + circle(27.8f, 38f, 4.6f)
            listOf(
                // 옆으로 늘어진 작은 귀
                f("M14 23.6C10.4 21.4 6.6 22.4 6.2 25C6 27.4 9.8 28.6 13.6 27.6Z", AvatarPaint.WOOL_PINK_SHADE),
                f("M34 23.6C37.6 21.4 41.4 22.4 41.8 25C42 27.4 38.2 28.6 34.4 27.6Z", AvatarPaint.WOOL_PINK_SHADE),
                AvatarLayer(wool, AvatarPaint.WOOL_PINK_SHADE, 1.6f),
                f(wool, AvatarPaint.WOOL_PINK),
                f(ellipse(24f, 28.6f, 7.6f, 8.2f), AvatarPaint.LAMB_FACE),
                // 이마 위 털 뭉치
                f(circle(20.4f, 20.8f, 3.2f) + circle(24f, 19.8f, 3.4f) + circle(27.6f, 20.8f, 3.2f), AvatarPaint.WOOL_PINK),
                f(circle(21f, 28.2f, 1.25f) + circle(27f, 28.2f, 1.25f), AvatarPaint.EYE),
                f(circle(21.4f, 27.7f, 0.4f) + circle(27.4f, 27.7f, 0.4f), AvatarPaint.WHITE),
                f(circle(18.6f, 31.6f, 1.6f) + circle(29.4f, 31.6f, 1.6f), AvatarPaint.CHEEK),
                f(ellipse(24f, 31f, 0.95f, 0.65f), AvatarPaint.PINK_DEEP),
                s("M22.6 32.4q1.4 1.4 2.8 0", AvatarPaint.MOUTH, 1f),
                // 가족 색 목줄과 작은 방울
                s("M15.6 42.4Q24 45.8 32.4 42.4", AvatarPaint.CLOTH, 2.2f),
                f(circle(24f, 45f, 1.9f), AvatarPaint.GOLD),
            )
        }
    }
}
