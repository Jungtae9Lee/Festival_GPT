package com.festivalgpt.familymeds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** (v0.9.3) 물·음료 그래프 색: 물은 파랑, 음료는 커피 갈색(색약에도 파랑↔주황 계열로 구별). 라이트·다크 따로. */
data class DrinkColors(val water: Color, val other: Color, val grid: Color)

@Composable
fun drinkColors(): DrinkColors {
    val p = pal()
    return if (p.paper.luminance() > 0.5f) DrinkColors(Color(0xFF2B7BD6), Color(0xFFB0662A), p.rule)
    else DrinkColors(Color(0xFF6CB4F7), Color(0xFFE6A468), p.line)
}

private val WEEK_HEADS = listOf("월", "화", "수", "목", "금", "토", "일")

/**
 * (v0.9.3) 기록 탭의 물·음료 그래프. 사람 필터([member])를 따른다(가족 전체면 합계).
 * 1) 최근 7일 날마다 물·음료 잔 수 막대(두 계열 나란히), 2) 고른 날 마신 시각(0~24시 위 점, 물·음료 줄 따로).
 * TalkBack은 그림 대신 요약 문장을 읽는다. 막대는 프레임 시각 기반으로 자라 애니메이터 배율과 무관하다.
 */
@Composable
fun DrinkCharts(data: AppData, member: Member?, today: LocalDate, date: LocalDate) {
    val p = pal()
    val c = drinkColors()
    val bars = DrinkStats.daily(data, today, member?.id)
    val sips = DrinkStats.sips(data, date, member?.id)
    val who = member?.name ?: "가족 전체"
    Column(Modifier.padding(top = Space.xxl)) {
        Text(
            "물·음료 그래프", style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = ScreenPad).semantics { heading() },
        )
        Text(
            "$who · 챙길 일은 아니라서 달성률·알림에는 넣지 않아요",
            style = MaterialTheme.typography.bodySmall, color = p.ink3,
            modifier = Modifier.padding(horizontal = ScreenPad, vertical = Space.xs),
        )
        Spacer(Modifier.height(Space.s))
        StyleCard {
            Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.m)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("최근 7일", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    LegendDot(c.water, "물")
                    Spacer(Modifier.width(Space.m))
                    LegendDot(c.other, "음료")
                }
                WeekBars(bars, today, c, Modifier.clearAndSetSemantics {
                    contentDescription = "$who 최근 7일 막대그래프. " + DrinkStats.weekSummary(bars, today)
                })
                // (v0.9.4) 어떤 음료를 마셨는지 이름으로
                val kinds = DrinkStats.typeLine(DrinkStats.typeTotals(data, today, member?.id))
                if (kinds.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape).background(c.other))
                        Spacer(Modifier.width(6.dp))
                        Text("최근 7일 음료: $kinds", style = MaterialTheme.typography.bodyMedium, color = p.ink2)
                    }
                }
                Spacer(Modifier.height(Space.s))
                Text("${DrinkStats.dayName(date, today)} 마신 시각", style = MaterialTheme.typography.titleMedium)
                if (sips.isEmpty()) {
                    Text("이 날은 물·음료 기록이 없어요.", style = MaterialTheme.typography.bodyMedium, color = p.ink3)
                } else {
                    DayDots(sips, c, Modifier.clearAndSetSemantics {
                        contentDescription = "$who " + DrinkStats.daySummary(sips, date, today)
                    })
                    // (v0.9.4) 그날 마신 음료 이름과 시각 (TalkBack은 위 그래프 요약에 이미 들어 있음)
                    val named = sips.filterNot { it.water }
                    if (named.isNotEmpty()) {
                        Text(
                            named.joinToString(" · ") { "${DrinkStats.clock(it.minute)} ${it.type}" },
                            style = MaterialTheme.typography.bodyMedium, color = p.ink2,
                            modifier = Modifier.clearAndSetSemantics { },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = pal().ink2)
    }
}

/** 최근 7일 막대: 날마다 [물 | 음료] 두 막대, 위에 잔 수. 오늘 날짜는 굵게. */
@Composable
private fun WeekBars(bars: List<DrinkStats.DayBar>, today: LocalDate, c: DrinkColors, modifier: Modifier) {
    val p = pal()
    val measurer = rememberTextMeasurer()
    val numStyle = MaterialTheme.typography.labelMedium.copy(color = p.ink2)
    val grow = remember { mutableFloatStateOf(0f) }
    val key = bars.joinToString { "${it.water}/${it.other}" }
    // 처음 보일 때와 값이 바뀔 때 막대가 0에서 자란다 — withFrameNanos 기반이라 애니메이터 배율 0에서도 끝 상태까지 그려짐
    LaunchedEffect(key) { frameProgress(AnimConfig.BAR_MS * 2) { grow.floatValue = easeOutCubic(it) } }
    val top = maxOf(bars.maxOf { maxOf(it.water, it.other) }, 2)
    val numH = measurer.measure("0", numStyle).size.height
    val big = LocalBigText.current
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(132.dp + with(androidx.compose.ui.platform.LocalDensity.current) { numH.toDp() })) {
            val g = grow.floatValue
            val base = size.height - 1.dp.toPx()
            val chartTop = numH + 4.dp.toPx()
            val h = base - chartTop
            // 가로 눈금: 바닥선 + 최대값 점선
            drawLine(c.grid, Offset(0f, base), Offset(size.width, base), 1.dp.toPx())
            drawLine(c.grid, Offset(0f, chartTop), Offset(size.width, chartTop), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            val slot = size.width / bars.size
            val barW = minOf(slot * 0.3f, 18.dp.toPx())
            val gap = 2.dp.toPx()
            bars.forEachIndexed { i, b ->
                val cx = slot * i + slot / 2
                bar(c.water, cx - gap / 2 - barW, barW, base, h * b.water / top * g)
                bar(c.other, cx + gap / 2, barW, base, h * b.other / top * g)
                if (g >= 0.999f) {
                    if (b.water > 0) num(measurer, "${b.water}", numStyle, cx - gap / 2 - barW / 2, base - h * b.water / top)
                    if (b.other > 0) num(measurer, "${b.other}", numStyle, cx + gap / 2 + barW / 2, base - h * b.other / top)
                }
            }
        }
        Spacer(Modifier.height(Space.xs))
        Row(Modifier.fillMaxWidth()) {
            bars.forEach { b ->
                val isToday = b.date == today
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        // 큰 글자에서는 '오늘' 두 글자가 칸을 넘으므로 요일 한 글자를 굵게
                        if (isToday && !big) "오늘" else WEEK_HEADS[b.date.dayOfWeek.value - 1],
                        style = if (isToday) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMedium,
                        color = if (isToday) p.ink else p.ink3, textAlign = TextAlign.Center, maxLines = 1,
                    )
                    Text("${b.date.dayOfMonth}", style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) p.ink else p.ink3, maxLines = 1)
                }
            }
        }
    }
}

private fun DrawScope.bar(color: Color, x: Float, w: Float, base: Float, h: Float) {
    if (h <= 0f) return
    val r = minOf(w / 2, 4.dp.toPx())
    drawRoundRect(color, Offset(x, base - h), Size(w, h), CornerRadius(r, r))
    // 아래쪽 모서리는 각지게(바닥선에 붙음)
    if (h > r) drawRect(color, Offset(x, base - r), Size(w, r))
}

private fun DrawScope.num(
    m: androidx.compose.ui.text.TextMeasurer, s: String, style: androidx.compose.ui.text.TextStyle, cx: Float, topY: Float,
) {
    val layout = m.measure(s, style)
    drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, topY - layout.size.height - 2.dp.toPx()))
}

/** 고른 날 마신 시각: 물 줄·음료 줄에 점, 아래 0·6·12·18·24시 눈금 */
@Composable
private fun DayDots(sips: List<DrinkStats.Sip>, c: DrinkColors, modifier: Modifier) {
    val p = pal()
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelMedium.copy(color = p.ink2)
    val tick = MaterialTheme.typography.labelSmall.copy(color = p.ink3)
    val laneW = maxOf(measurer.measure("음료", label).size.width, measurer.measure("물", label).size.width)
    val tickH = measurer.measure("24", tick).size.height
    val density = androidx.compose.ui.platform.LocalDensity.current
    // 줄 높이는 글자 크기를 따라 늘린다(최대 글자에서도 '물'·'음료' 이름이 겹치지 않게)
    val laneH = maxOf(32.dp, with(density) { measurer.measure("음료", label).size.height.toDp() } + 16.dp)
    Canvas(modifier.fillMaxWidth().height(laneH * 2 + with(density) { (tickH).toDp() } + 8.dp)) {
        val left = laneW + 12.dp.toPx()
        val right = size.width - 8.dp.toPx()
        val w = right - left
        val lh = laneH.toPx()
        listOf("물" to c.water, "음료" to c.other).forEachIndexed { lane, (name, color) ->
            val cy = lh * lane + lh / 2
            val l = measurer.measure(name, label)
            drawText(l, topLeft = Offset(0f, cy - l.size.height / 2f))
            drawLine(c.grid, Offset(left, cy), Offset(right, cy), 1.dp.toPx())
            val r = 6.dp.toPx()
            sips.filter { it.water == (lane == 0) }.forEach { s ->
                val x = left + w * s.minute / (24 * 60f)
                drawCircle(p.surface, r + 1.5.dp.toPx(), Offset(x, cy))
                drawCircle(color, r, Offset(x, cy))
            }
        }
        val axisY = lh * 2
        listOf(0, 6, 12, 18, 24).forEach { hr ->
            val x = left + w * hr / 24f
            drawLine(c.grid, Offset(x, axisY - 4.dp.toPx()), Offset(x, axisY), 1.dp.toPx())
            val t = measurer.measure("$hr", tick)
            val tx = (x - t.size.width / 2f).coerceIn(left - t.size.width / 2f, size.width - t.size.width.toFloat())
            drawText(t, topLeft = Offset(tx, axisY + 2.dp.toPx()))
        }
    }
}
