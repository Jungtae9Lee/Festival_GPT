package com.festivalgpt.familymeds

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos

/**
 * 모든 의미 있는 연출은 프레임 시각(withFrameNanos)으로 직접 진행한다.
 * Compose tween/spring은 휴대폰 '애니메이터 길이 배율'을 따라가서 0이면 순식간에 끝나 버리기 때문.
 */
object AnimConfig {
    /** 체크할 때 동그라미가 차오르고 톡 튀는 시간 */
    const val CHECK_MS = 420L
    /** 체크할 때 작은 알갱이가 퍼지는 시간 */
    const val BURST_MS = 650L
    /** 진행 막대가 새 값으로 차는 시간 */
    const val BAR_MS = 480L
    /** 한 사람 것을 다 먹었을 때 이름표가 반짝이는 시간 */
    const val DONE_MS = 900L
    /** 체크 해제 시 빠지는 시간 */
    const val UNCHECK_MS = 200L
}

/** 0→1 진행을 프레임마다 [onFrame]에 넘긴다. 실제 경과 시간 기준이라 애니메이터 배율과 무관. */
suspend fun frameProgress(durationMs: Long, onFrame: (Float) -> Unit) {
    val start = withFrameNanos { it }
    onFrame(0f)
    while (true) {
        val now = withFrameNanos { it }
        val p = ((now - start) / 1_000_000f / durationMs).coerceIn(0f, 1f)
        onFrame(p)
        if (p >= 1f) break
    }
}

fun easeOutCubic(t: Float): Float = 1f - (1f - t).let { it * it * it }

fun easeInOutCubic(t: Float): Float =
    if (t < 0.5f) 4f * t * t * t else 1f - (-2f * t + 2f).let { it * it * it } / 2f

/** 살짝 넘쳤다가 돌아오는 곡선 (체크 동그라미가 톡 튀는 느낌) */
fun easeOutBack(t: Float, s: Float = 1.9f): Float {
    val x = t - 1f
    return 1f + (s + 1f) * x * x * x + s * x * x
}

/** [target]이 바뀔 때마다 현재 값에서 새 값으로 프레임 기반으로 움직이는 Float. */
@Composable
fun rememberFrameFloat(target: Float, durationMs: Long = AnimConfig.BAR_MS, initial: Float = target): State<Float> {
    val state = remember { mutableFloatStateOf(initial) }
    LaunchedEffect(target) {
        val from = state.floatValue
        if (from == target) return@LaunchedEffect
        frameProgress(durationMs) { p -> state.floatValue = from + (target - from) * easeInOutCubic(p) }
    }
    return state
}
