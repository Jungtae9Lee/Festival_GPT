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
    /** 다른 가족이 체크한 것이 실시간으로 들어올 때 줄이 빛났다 사라지는 시간 */
    const val REMOTE_MS = 1600L
}

/**
 * (v0.9 round2) 휴대폰 '애니메이션 삭제'(애니메이터 배율 0) 설정. 켜져 있으면 **큰 움직임**(화면·시트 미끄러짐,
 * 튀는 크기 변화, 퍼지는 알갱이, 줄 빛남)은 바로 끝 상태로 보여 준다.
 * 주인 요청(배율 0에서도 기록 연출이 보일 것)에 따라 체크가 차오르는 짧은 색 변화는 그대로 둔다.
 */
object ReduceMotion {
    @Volatile
    var on: Boolean = false
        private set

    fun refresh(ctx: android.content.Context) {
        on = runCatching {
            android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    /** 테스트용 */
    internal fun set(v: Boolean) { on = v }
}

/** 큰 움직임 연출: 모션 줄이기면 바로 끝(1) */
suspend fun motionProgress(durationMs: Long, onFrame: (Float) -> Unit) {
    if (ReduceMotion.on) { onFrame(1f); return }
    frameProgress(durationMs, onFrame)
}

/** 다른 가족 체크 연출: 빠르게 밝아졌다가(앞 18%) 천천히 사라진다. 0~1 → 밝기 0~1 */
fun remoteGlow(t: Float): Float =
    if (t < 0.18f) easeOutCubic(t / 0.18f) else 1f - easeInOutCubic((t - 0.18f) / 0.82f)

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
