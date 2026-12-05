package com.festivalgpt.parking

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 한 가지 선 굵기로 직접 그린 아이콘 세트(외부 아이콘 라이브러리 없이). 24 단위 격자. */
enum class Glyph { Camera, Image, Pin, Gear, Back, Close, Check, Nav, Clock, Trash, Up, Down }

@Composable
fun GlyphIcon(glyph: Glyph, color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val u = this.size.minDimension / 24f
        val stroke = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(block: Path.() -> Unit) = drawPath(Path().apply(block), color, style = stroke)
        fun o(x: Float, y: Float) = Offset(x * u, y * u)
        when (glyph) {
            Glyph.Camera -> {
                p {
                    moveTo(3 * u, 8 * u); lineTo(3 * u, 19 * u); lineTo(21 * u, 19 * u); lineTo(21 * u, 8 * u)
                    lineTo(16.5f * u, 8 * u); lineTo(15 * u, 5 * u); lineTo(9 * u, 5 * u); lineTo(7.5f * u, 8 * u); close()
                }
                drawCircle(color, 3.6f * u, o(12f, 13f), style = stroke)
            }
            Glyph.Image -> {
                drawRoundRect(color, o(3f, 4f), Size(18 * u, 16 * u), CornerRadius(2 * u), style = stroke)
                p { moveTo(3.5f * u, 17 * u); lineTo(9 * u, 11.5f * u); lineTo(13 * u, 15.5f * u); lineTo(15.5f * u, 13 * u); lineTo(20.5f * u, 18 * u) }
                drawCircle(color, 1.6f * u, o(16f, 8.5f), style = stroke)
            }
            Glyph.Pin -> {
                p {
                    moveTo(12 * u, 21.5f * u)
                    cubicTo(12 * u, 21.5f * u, 4.5f * u, 14.5f * u, 4.5f * u, 9.5f * u)
                    cubicTo(4.5f * u, 5.4f * u, 7.9f * u, 2.5f * u, 12 * u, 2.5f * u)
                    cubicTo(16.1f * u, 2.5f * u, 19.5f * u, 5.4f * u, 19.5f * u, 9.5f * u)
                    cubicTo(19.5f * u, 14.5f * u, 12 * u, 21.5f * u, 12 * u, 21.5f * u); close()
                }
                drawCircle(color, 2.6f * u, o(12f, 9.5f), style = stroke)
            }
            Glyph.Gear -> {
                drawCircle(color, 3f * u, o(12f, 12f), style = stroke)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val c = kotlin.math.cos(a).toFloat(); val s = kotlin.math.sin(a).toFloat()
                    drawLine(color, o(12 + 6.2f * c, 12 + 6.2f * s), o(12 + 8.8f * c, 12 + 8.8f * s), 2.4f * u, StrokeCap.Round)
                }
                drawCircle(color, 6.4f * u, o(12f, 12f), style = stroke)
            }
            Glyph.Back -> p { moveTo(15 * u, 5 * u); lineTo(8 * u, 12 * u); lineTo(15 * u, 19 * u) }
            Glyph.Close -> {
                p { moveTo(6 * u, 6 * u); lineTo(18 * u, 18 * u) }
                p { moveTo(18 * u, 6 * u); lineTo(6 * u, 18 * u) }
            }
            Glyph.Check -> p { moveTo(5 * u, 12.5f * u); lineTo(10 * u, 17.5f * u); lineTo(19 * u, 7 * u) }
            Glyph.Nav -> p {
                moveTo(20 * u, 4 * u); lineTo(4 * u, 11 * u); lineTo(11 * u, 13 * u); lineTo(13 * u, 20 * u); close()
            }
            Glyph.Clock -> {
                drawCircle(color, 8.5f * u, o(12f, 12f), style = stroke)
                p { moveTo(12 * u, 7.5f * u); lineTo(12 * u, 12 * u); lineTo(15 * u, 14 * u) }
            }
            Glyph.Trash -> {
                p { moveTo(4 * u, 7 * u); lineTo(20 * u, 7 * u) }
                p { moveTo(9 * u, 7 * u); lineTo(9.5f * u, 4 * u); lineTo(14.5f * u, 4 * u); lineTo(15 * u, 7 * u) }
                p { moveTo(6 * u, 7 * u); lineTo(7 * u, 20 * u); lineTo(17 * u, 20 * u); lineTo(18 * u, 7 * u) }
            }
            Glyph.Up -> p { moveTo(6 * u, 15 * u); lineTo(12 * u, 9 * u); lineTo(18 * u, 15 * u) }
            Glyph.Down -> p { moveTo(6 * u, 9 * u); lineTo(12 * u, 15 * u); lineTo(18 * u, 9 * u) }
        }
    }
}
