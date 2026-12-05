package com.festivalgpt.parking

import androidx.compose.runtime.withFrameNanos
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow

/**
 * 프레임 시간 기반 애니메이션.
 *
 * Compose tween/spring, ValueAnimator는 기기의 '애니메이터 길이 배율'(개발자 옵션, 절전 모드,
 * 접근성 '애니메이션 삭제')을 곱해 쓰므로 배율 0이면 즉시 끝난다. 저장 확인·층 강조처럼
 * 의미가 있는 연출은 withFrameNanos로 실제 경과 시간을 재서 항상 같은 길이로 재생한다.
 */
suspend fun runFrames(durationMs: Int, onFrame: (Float) -> Unit) {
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

object Ease {
    fun outCubic(t: Float): Float = 1f - (1f - t).pow(3)
    fun inOutCubic(t: Float): Float = if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).pow(3) / 2f
    /** 살짝 넘쳤다 돌아오는 곡선 */
    fun outBack(t: Float, s: Float = 1.70158f): Float {
        val x = t - 1f
        return 1f + (s + 1f) * x * x * x + s * x * x
    }
    /** t=0에서 1, 흔들리며 0으로 수렴 */
    fun dampedWave(t: Float, cycles: Float = 1.5f, decay: Float = 5f): Float =
        (exp(-decay * t.toDouble()) * cos(2 * PI * cycles * t)).toFloat() * (1f - t)

    /** 전체 진행률 t에서 [from, to] 구간만 0~1로 */
    fun segment(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)
}
