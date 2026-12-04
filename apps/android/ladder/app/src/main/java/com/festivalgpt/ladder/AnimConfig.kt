package com.festivalgpt.ladder

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/**
 * 애니메이션 속도·길이 설정을 한곳에 모은다. 전체를 빠르게/느리게 하려면 [SPEED]만 바꾸면 된다.
 * (SPEED 2.0 = 모든 연출이 2배 빠름, 0.5 = 2배 느림)
 */
object AnimConfig {
    const val SPEED = 1.0f

    // ── 사다리 그려지는 연출 ──
    /** 화면 전환이 끝날 때까지 기다리는 시간 */
    const val BUILD_DELAY_MS = 280
    /** 세로줄이 위에서 아래로 그려지는 시간 */
    const val BUILD_VERTICAL_MS = 450
    /** 가로줄이 하나씩 나타나는 간격 (가로줄이 많으면 [BUILD_RUNGS_MAX_MS] 안에 들어가도록 줄어듦) */
    const val BUILD_RUNG_STAGGER_MS = 55
    const val BUILD_RUNGS_MAX_MS = 1300
    /** 가로줄 하나가 왼쪽에서 오른쪽으로 뻗는 시간 */
    const val BUILD_RUNG_GROW_MS = 170

    // ── 말이 내려가는 연출 ──
    /** 한 명이 내려가는 시간 = BASE + 꺾임 수 × PER_TURN, [RUN_MIN_MS]~[RUN_MAX_MS]로 제한 */
    const val RUN_BASE_MS = 1700
    const val RUN_PER_TURN_MS = 170
    const val RUN_MIN_MS = 2300
    const val RUN_MAX_MS = 3800
    /** 천천히 출발 → 중간에 빨라짐 → 도착 직전 길게 감속(두근두근) */
    val RUN_EASING: Easing = CubicBezierEasing(0.55f, 0f, 0.25f, 1f)
    /** 진행률이 이 값을 넘으면 상태 문구가 "두근두근…"으로 바뀜 */
    const val SUSPENSE_FROM = 0.8f

    // ── 전체 결과 보기 (한 명씩 순서대로) ──
    /** 한 명 기준 시간에 곱하는 배수 (0.45 = 약 2배 빠르게) */
    const val REVEAL_ALL_FACTOR = 0.45f
    const val REVEAL_ALL_GAP_MS = 350

    // ── 결과 강조 ──
    const val ARRIVAL_POP_MS = 900
    const val ARRIVAL_POP_SCALE = 0.22f

    fun ms(base: Number): Long = (base.toFloat() / SPEED).toLong().coerceAtLeast(0)
}
