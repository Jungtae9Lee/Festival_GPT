package com.festivalgpt.lunchroulette

import androidx.compose.animation.core.Easing
import androidx.compose.runtime.withFrameNanos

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

    /** 바늘 튕김이 잦아드는 시간, 결과 후 원판이 제자리로 돌아오는 시간, 당첨 조각이 밝아지는 시간(ms). */
    const val POINTER_SETTLE_MS = 260
    const val RESULT_SETTLE_MS = 520
    const val WINNER_GLOW_MS = 450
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

/**
 * 시스템 애니메이션 배율과 무관하게 실제 경과 시간(프레임 타임스탬프)으로 진행률을 계산해
 * [durationMs] 동안 매 프레임 [onFrame](0~1 진행률)을 호출한다.
 *
 * Compose의 tween/spring(Animatable.animateTo, animate*AsState)은 기기의
 * '애니메이터 길이 배율'(개발자 옵션, 절전 모드, 접근성 '애니메이션 삭제')을 곱해 쓰기 때문에
 * 배율이 0이면 즉시, 0.5면 절반 시간에 끝난다. 룰렛 회전은 연출 자체가 기능이므로
 * withFrameNanos로 직접 시간을 재서 항상 같은 길이로 돈다.
 */
suspend fun runFrameAnimation(durationMs: Int, onFrame: (Float) -> Unit) {
    val start = withFrameNanos { it }
    onFrame(0f)
    val total = durationMs * 1_000_000L
    while (true) {
        val now = withFrameNanos { it }
        val t = ((now - start).toDouble() / total).toFloat().coerceIn(0f, 1f)
        onFrame(t)
        if (t >= 1f) break
    }
}

/** 감쇠 진동 곡선: t=0에서 1, 시간이 갈수록 흔들리며 0으로 수렴한다(바늘 튕김·펄스 복귀용). */
fun dampedWave(t: Float, cycles: Float = 1.5f, decay: Float = 5f): Float =
    (Math.exp(-decay * t.toDouble()) * Math.cos(2 * Math.PI * cycles * t)).toFloat() * (1f - t)
