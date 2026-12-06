package com.festivalgpt.familymeds

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 스타일 3종의 모양 값 (v0.7, 디자인 명세의 '형태와 글자' 표).
 *  1 둥근 카드: 반경 16 카드(무테), 높이 8 둥근 막대, 알약형 버튼, 반경 12 입력창
 *  2 정돈된 칸: 반경 8 + 1dp 구분선 테두리, 높이 4 얇은 막대, 반경 8 버튼·입력창(1dp 테두리)
 *  3 또렷한 목록: 카드 없이 배경에 바로, 그룹 사이 1dp 구분선, 높이 10 분절 막대, 진한 알약형 버튼, 반경 4 입력창
 */
object Look {
    fun cardRadius(s: AppStyle): Dp = when (s) {
        AppStyle.ROUNDED -> 16.dp
        AppStyle.OUTLINED -> 8.dp
        AppStyle.BOLD -> 4.dp
    }

    fun buttonShape(s: AppStyle): Shape = when (s) {
        AppStyle.OUTLINED -> RoundedCornerShape(8.dp)
        else -> RoundedCornerShape(50)
    }

    fun inputRadius(s: AppStyle): Dp = when (s) {
        AppStyle.ROUNDED -> 12.dp
        AppStyle.OUTLINED -> 8.dp
        AppStyle.BOLD -> 4.dp
    }

    fun chipShape(s: AppStyle): Shape = when (s) {
        AppStyle.ROUNDED -> RoundedCornerShape(50)
        AppStyle.OUTLINED -> RoundedCornerShape(8.dp)
        AppStyle.BOLD -> RoundedCornerShape(4.dp)
    }

    fun dialogShape(s: AppStyle): Shape = when (s) {
        AppStyle.ROUNDED -> RoundedCornerShape(24.dp)
        AppStyle.OUTLINED -> RoundedCornerShape(8.dp)
        AppStyle.BOLD -> RoundedCornerShape(4.dp)
    }

    /** 섹션 사이 간격 */
    fun sectionGap(s: AppStyle): Dp = when (s) {
        AppStyle.OUTLINED -> 20.dp
        else -> 24.dp
    }

    /** 카드 안 여백 */
    fun cardPad(s: AppStyle): Dp = when (s) {
        AppStyle.OUTLINED -> 12.dp
        else -> 16.dp
    }

    /** 분절 막대 최대 칸 수 (많으면 이 개수로 비율 표시) */
    const val MAX_SEGMENTS = 10

    /** 분절 막대에서 채울 칸 수: 건수가 적으면 한 건 = 한 칸, 많으면 [MAX_SEGMENTS]칸에 비율로 */
    fun segments(taken: Int, total: Int): Pair<Int, Int> {
        if (total <= 0) return 0 to 0
        if (total <= MAX_SEGMENTS) return taken.coerceIn(0, total) to total
        val filled = Math.round(MAX_SEGMENTS * taken.toFloat() / total).coerceIn(0, MAX_SEGMENTS)
        // 하나라도 먹었으면 한 칸은, 다 못 먹었으면 마지막 칸은 비워 둔다
        val f = when {
            taken in 1 until total -> filled.coerceIn(1, MAX_SEGMENTS - 1)
            else -> filled
        }
        return f to MAX_SEGMENTS
    }
}

@Composable
fun look(): AppStyle = LocalAppStyle.current

/**
 * 스타일 카드: 둥근 카드는 흰 면(반경 16), 정돈된 칸은 1dp 테두리(반경 8), 또렷한 목록은 장식 없이 그대로.
 * 바깥 좌우 여백은 화면 여백([ScreenPad]). 안쪽 여백은 [inner]일 때만 준다(줄 목록은 줄이 직접 여백을 가진다).
 */
@Composable
fun StyleCard(modifier: Modifier = Modifier, inner: Boolean = true, outer: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val s = LocalAppStyle.current
    val p = pal()
    val shape = RoundedCornerShape(Look.cardRadius(s))
    val deco = when (s) {
        AppStyle.ROUNDED -> Modifier.clip(shape).background(p.surface)
        AppStyle.OUTLINED -> Modifier.clip(shape).background(p.surface).border(1.dp, p.rule, shape)
        AppStyle.BOLD -> Modifier
    }
    Column(
        modifier
            .then(if (outer) Modifier.padding(horizontal = ScreenPad) else Modifier)
            .fillMaxWidth()
            .then(deco)
            .then(if (inner) Modifier.padding(if (s == AppStyle.BOLD) 0.dp else Look.cardPad(s)) else Modifier),
        content = content,
    )
}

/** 진행 막대: 둥근(8, 연속) · 정돈된(4, 얇게) · 또렷한(10, 분절) */
@Composable
fun StyleProgress(taken: Int, total: Int, frac: Float, modifier: Modifier = Modifier) {
    val s = LocalAppStyle.current
    val p = pal()
    when (s) {
        AppStyle.BOLD -> {
            val (filled, count) = Look.segments(taken, total)
            Row(modifier.fillMaxWidth().height(10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(count.coerceAtLeast(1)) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (i < filled) p.accent else p.paper3)
                    )
                }
            }
        }
        else -> {
            val h = if (s == AppStyle.OUTLINED) 4.dp else 8.dp
            val shape = RoundedCornerShape(h / 2)
            Box(modifier.fillMaxWidth().height(h).clip(shape).background(p.paper3)) {
                Box(
                    Modifier
                        .fillMaxWidth(frac.coerceIn(0f, 1f))
                        .height(h)
                        .clip(shape)
                        .background(p.accent)
                )
            }
        }
    }
}
