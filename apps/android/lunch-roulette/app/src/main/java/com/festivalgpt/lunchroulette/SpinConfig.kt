package com.festivalgpt.lunchroulette

import androidx.compose.animation.core.Easing

/**
 * 룰렛 연출 속도·느낌을 한곳에서 조절하는 상수 모음.
 * 더 빠르게/느리게 하고 싶으면 여기 숫자만 바꾸면 된다.
 */
object SpinConfig {
    /** 버튼을 누른 뒤 원판이 멈출 때까지 걸리는 시간(ms). 2000~4000 권장. */
    const val DURATION_MS = 3400

    /** 멈추기 전 최소/최대 바퀴 수(최대는 포함하지 않음). 많을수록 초반이 빨라 보인다. */
    const val MIN_TURNS = 5
    const val MAX_TURNS = 7

    /** 전체 시간 중 가속 구간 비율(0~1). 나머지는 서서히 감속한다. */
    const val ACCEL_FRACTION = 0.12f

    /** 감속 곡선의 세기. 클수록 끝부분에서 오래 '걸릴 듯 말 듯' 천천히 돈다(2~5). */
    const val DECEL_POWER = 3.2f

    /** 결과가 경계에 걸리지 않도록 조각 안쪽 이 범위(비율) 안에서 멈춘다. */
    const val STOP_MIN_WITHIN = 0.18f
    const val STOP_MAX_WITHIN = 0.82f

    /** 칸이 바늘을 지날 때 진동(틱)을 낼지, 그리고 틱 사이 최소 간격(ms). 너무 촘촘한 진동을 막는다. */
    const val HAPTIC_TICKS = true
    const val TICK_MIN_INTERVAL_MS = 40L

    /** 칸을 지날 때 바늘이 튕기는 각도(도). */
    const val POINTER_KICK_DEGREES = 22f

    /** 결과 순간 원판이 커졌다 돌아오는 배율과 시간(ms). */
    const val RESULT_PULSE_SCALE = 1.07f
    const val RESULT_PULSE_MS = 160
}

/**
 * 가속 → 감속 이징. [SpinConfig.ACCEL_FRACTION] 동안 2차 곡선으로 빨라지고,
 * 이후 (1-t)^n 곡선으로 서서히 멈춘다. 두 구간의 위치·속도가 이어지도록 계수를 맞췄다.
 */
class SpinEasing(
    private val accel: Float = SpinConfig.ACCEL_FRACTION,
    private val power: Float = SpinConfig.DECEL_POWER,
) : Easing {
    private val c = 1f / (accel * accel + 2f * accel * (1f - accel) / power)
    private val d = 2f * c * accel / (power * Math.pow((1f - accel).toDouble(), (power - 1f).toDouble()).toFloat())

    override fun transform(fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f)
        return if (t < accel) {
            c * t * t
        } else {
            1f - d * Math.pow((1f - t).toDouble(), power.toDouble()).toFloat()
        }
    }
}
