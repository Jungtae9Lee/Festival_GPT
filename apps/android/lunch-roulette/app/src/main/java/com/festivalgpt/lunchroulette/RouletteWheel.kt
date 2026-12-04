package com.festivalgpt.lunchroulette

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp

/** 원판 조각 색. 서로 이웃해도 구분되도록 색상환을 돌며 배치했다. */
val SegmentColors = listOf(
    Color(0xFFE8505B), Color(0xFFFFB534), Color(0xFF4CB5AE), Color(0xFF6C5CE7),
    Color(0xFFFF7A45), Color(0xFF2E86DE), Color(0xFF8BC34A), Color(0xFFD6438A),
    Color(0xFF00A8A8), Color(0xFFF9D342), Color(0xFF9B59B6), Color(0xFF26A65B),
)

/** i번째 조각 색. 마지막 조각이 첫 조각과 같은 색이 되지 않도록 보정한다. */
fun segmentColor(index: Int, count: Int): Color {
    val c = SegmentColors.size
    if (count > 1 && index == count - 1 && (count - 1) % c == 0) return SegmentColors[c / 2]
    return SegmentColors[index % c]
}

/**
 * 원판 애니메이션 값 묶음. 람다들은 그리기 단계에서만 읽어 매 프레임 재구성을 피한다.
 * [winnerIndex]가 0 이상이면 당첨 조각을 [winnerGlow](0~1) 정도로 강조하고 나머지는 어둡게 한다.
 */
class WheelVisuals(
    val rotation: () -> Float = { 0f },
    val pointerKick: () -> Float = { 0f },
    val scale: () -> Float = { 1f },
    val winnerIndex: Int = -1,
    val winnerGlow: () -> Float = { 0f },
    val spinning: Boolean = false,
)

/**
 * 룰렛 원판. [rotation]은 시계 방향 회전 각도(도)를 돌려주는 람다(그리기 단계에서만 읽어 매 프레임 재구성을 피함)이며 바늘은 12시 방향에 고정.
 */
@Composable
fun RouletteWheel(
    items: List<String>,
    visuals: WheelVisuals,
    modifier: Modifier = Modifier,
) {
    val rotation = visuals.rotation
    val measurer = rememberTextMeasurer()
    val outline = MaterialTheme.colorScheme.onSurface
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant
    val emptyText = MaterialTheme.colorScheme.onSurfaceVariant
    val hubColor = MaterialTheme.colorScheme.surface
    val pointerColor = MaterialTheme.colorScheme.onSurface
    val pointerPath = remember { Path() }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .graphicsLayer {
                val s = visuals.scale()
                scaleX = s
                scaleY = s
            }
            .semantics { contentDescription = "룰렛 원판, 메뉴 ${items.size}개" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = rotation() },
        ) {
            val inset = size.minDimension * 0.06f
            val radius = size.minDimension / 2f - inset
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)

            if (items.isEmpty()) {
                drawCircle(emptyColor, radius)
                val layout = measurer.measure(
                    "메뉴를 추가해 주세요",
                    TextStyle(color = emptyText, fontSize = 16.sp),
                )
                rotate(-rotation()) {
                    drawText(layout, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
                }
                return@Canvas
            }

            val sweep = 360f / items.size
            val r = rotation()
            val underPointer = (((-r % 360f) + 360f) % 360f / sweep).toInt().coerceIn(0, items.size - 1)
            val glow = if (visuals.winnerIndex >= 0) visuals.winnerGlow() else 0f
            items.forEachIndexed { i, name ->
                val color = segmentColor(i, items.size)
                // 캔버스 각도 0°=3시. 첫 조각이 12시에서 시작하도록 -90°.
                val start = -90f + i * sweep
                drawArc(color, start, sweep, useCenter = true, topLeft = topLeft, size = arcSize)
                if (visuals.spinning && i == underPointer) {
                    // 회전 중 바늘 아래 칸을 살짝 밝혀 칸이 지나가는 느낌을 준다.
                    drawArc(Color.White.copy(alpha = 0.28f), start, sweep, useCenter = true, topLeft = topLeft, size = arcSize)
                } else if (glow > 0f && i != visuals.winnerIndex) {
                    // 결과 순간 당첨 칸 외에는 어둡게.
                    drawArc(Color.Black.copy(alpha = 0.42f * glow), start, sweep, useCenter = true, topLeft = topLeft, size = arcSize)
                }
                if (items.size > 1) {
                    drawArc(
                        Color.White.copy(alpha = 0.7f), start, sweep, useCenter = true,
                        topLeft = topLeft, size = arcSize, style = Stroke(width = 2f),
                    )
                }

                val textColor = if (color.luminance() > 0.5f) Color(0xFF2B2118) else Color.White
                val fontSize = when {
                    items.size <= 6 -> 18.sp
                    items.size <= 10 -> 15.sp
                    items.size <= 14 -> 13.sp
                    else -> 11.sp
                }
                val maxWidth = (radius * 0.62f).toInt().coerceAtLeast(1)
                val layout = measurer.measure(
                    text = name,
                    style = TextStyle(color = textColor, fontSize = fontSize, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = maxWidth),
                )
                // 조각 중심선을 따라 바깥쪽부터 글자를 배치.
                rotate(start + sweep / 2f, pivot = center) {
                    val x = center.x + radius * 0.84f - layout.size.width
                    val y = center.y - layout.size.height / 2f
                    drawText(layout, topLeft = Offset(x, y))
                }
            }
            if (glow > 0f && visuals.winnerIndex in items.indices) {
                val start = -90f + visuals.winnerIndex * sweep
                drawArc(
                    Color.White.copy(alpha = glow), start, sweep, useCenter = true,
                    topLeft = topLeft, size = arcSize, style = Stroke(width = radius * 0.04f),
                )
            }
            drawCircle(outline.copy(alpha = 0.85f), radius, style = Stroke(width = radius * 0.035f))
            drawCircle(hubColor, radius * 0.13f)
            drawCircle(outline.copy(alpha = 0.85f), radius * 0.13f, style = Stroke(width = radius * 0.025f))
        }

        // 고정 바늘(12시 방향, 아래를 가리키는 삼각형). 칸을 지날 때 위쪽 꼭짓점을 축으로 튕긴다.
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    rotationZ = visuals.pointerKick()
                    transformOrigin = TransformOrigin(0.5f, 0.01f)
                },
        ) {
            val inset = size.minDimension * 0.06f
            val w = size.minDimension * 0.06f
            val top = inset * 0.15f
            pointerPath.reset()
            pointerPath.moveTo(center.x - w, top)
            pointerPath.lineTo(center.x + w, top)
            pointerPath.lineTo(center.x, inset + w * 0.9f)
            pointerPath.close()
            drawPath(pointerPath, pointerColor)
            drawPath(pointerPath, hubColor, style = Stroke(width = 3f))
        }
    }
}
