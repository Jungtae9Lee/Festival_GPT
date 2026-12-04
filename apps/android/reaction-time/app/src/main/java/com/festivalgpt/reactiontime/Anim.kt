package com.festivalgpt.reactiontime

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.sin
import kotlin.random.Random

/**
 * 연출 속도 설정. 모든 연출 시간은 여기서 조절한다.
 * SPEED 를 0.5 로 바꾸면 전체가 두 배 빨라지고, 1.5 면 1.5배 느려진다.
 * (측정 자체 — 빨강→초록 전환과 탭 시각 — 은 이 값과 무관하게 항상 즉시 처리된다.)
 */
object AnimConfig {
    const val SPEED = 1.0f

    /** 화면(홈/게임/결과) 사이 페이드 */
    val SCREEN_FADE_MS get() = ms(320)
    /** 빨간 화면 "기다리세요" 숨쉬기 한 주기 */
    val WAIT_PULSE_MS get() = ms(900)
    /** 너무 빨리 눌렀을 때 흔들림 */
    val SHAKE_MS get() = ms(420)
    /** 너무 빨리 눌렀을 때 탭 잠금(실수로 바로 다시 시작하는 것 방지) */
    val TOO_EARLY_LOCK_MS get() = ms(700)
    /** 한 회 결과 ms 카운트업 */
    val COUNT_UP_MS get() = ms(650)
    /** 한 회 결과 탭 잠금(카운트업 + 강조가 끝날 때까지) */
    val ROUND_LOCK_MS get() = ms(950)
    /** 5회 평균 "계산 중" 기대감 연출 (가속→감속) */
    val CALC_MS get() = ms(2400)
    /** 평균 공개 후 평가 문구·버튼이 나타나기까지 */
    val FINISH_REVEAL_MS get() = ms(900)
    /** 최고 기록 축하 꽃가루 */
    val CONFETTI_MS get() = ms(2600)

    fun ms(base: Int): Int = (base * SPEED).toInt().coerceAtLeast(1)
}

/** 가벼운 햅틱. VIBRATE 권한 없이 동작하는 View 햅틱만 쓴다(시스템 설정을 따름). */
object Haptics {
    fun success(view: View) = view.performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
    )

    fun reject(view: View) = view.performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
    )

    fun tick(view: View) = view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
}

/** ease-in-out (가속→감속) */
fun easeInOutCubic(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return if (x < 0.5f) 4 * x * x * x else 1 - (-2 * x + 2).let { it * it * it } / 2
}

private class Piece(
    val x: Float, val delay: Float, val speed: Float, val drift: Float,
    val spin: Float, val size: Float, val color: Color,
)

private val confettiColors = listOf(
    Color(0xFFFFD54F), Color(0xFFE57373), Color(0xFF64B5F6),
    Color(0xFF81C784), Color(0xFFBA68C8), Color(0xFFFFB74D),
)

/** 최고 기록 축하 꽃가루. 터치를 가로채지 않는다. */
@Composable
fun Confetti(modifier: Modifier = Modifier, count: Int = 90) {
    val pieces = remember {
        val r = Random(42)
        List(count) {
            Piece(
                x = r.nextFloat(), delay = r.nextFloat() * 0.35f, speed = 0.7f + r.nextFloat() * 0.6f,
                drift = (r.nextFloat() - 0.5f) * 0.25f, spin = (r.nextFloat() - 0.5f) * 1440f,
                size = 6f + r.nextFloat() * 8f, color = confettiColors[it % confettiColors.size],
            )
        }
    }
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(AnimConfig.CONFETTI_MS, easing = LinearEasing))
    }
    Canvas(modifier) {
        val p = progress.value
        if (p >= 1f) return@Canvas
        pieces.forEach { pc ->
            val t = ((p - pc.delay) / (1f - pc.delay)).coerceIn(0f, 1f)
            if (t <= 0f) return@forEach
            val y = -20f + t * pc.speed * (size.height + 40f)
            val x = (pc.x + pc.drift * t + sin(t * 12f + pc.x * 6f) * 0.02f) * size.width
            val alpha = if (t > 0.8f) (1f - t) / 0.2f else 1f
            rotate(pc.spin * t, pivot = Offset(x, y)) {
                drawRect(
                    pc.color.copy(alpha = alpha),
                    topLeft = Offset(x - pc.size / 2, y - pc.size / 4),
                    size = Size(pc.size, pc.size / 2),
                )
            }
        }
    }
}
