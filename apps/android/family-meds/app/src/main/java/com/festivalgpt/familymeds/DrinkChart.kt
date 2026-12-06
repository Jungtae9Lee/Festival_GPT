package com.festivalgpt.familymeds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ceil
import kotlin.math.sin

/** (v0.9.3) 물·음료 그래프 색: 물은 파랑, 음료는 커피 갈색(색약에도 파랑↔주황 계열로 구별). 라이트·다크 따로. */
data class DrinkColors(val water: Color, val other: Color, val grid: Color)

@Composable
fun drinkColors(): DrinkColors {
    val p = pal()
    return if (p.paper.luminance() > 0.5f) DrinkColors(Color(0xFF2B7BD6), Color(0xFFB0662A), p.rule)
    else DrinkColors(Color(0xFF6CB4F7), Color(0xFFE6A468), p.line)
}

private val WEEK_HEADS = listOf("월", "화", "수", "목", "금", "토", "일")

@Composable
internal fun DailyEventChart(events: List<DrinkStats.Event>, date: LocalDate, today: LocalDate) {
    val p = pal()
    val colors = drinkColors()
    StyleCard {
        Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Text(
                "${DrinkStats.dayName(date, today)} 복약·물·음료 시각",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            if (events.isEmpty()) {
                Text("이 날은 복약·물·음료 기록이 없어요.", style = MaterialTheme.typography.bodyMedium, color = p.ink3)
            } else {
                val timed = events.filter { it.time != null }
                if (timed.isNotEmpty()) {
                    var clock by rememberSaveable(date.toEpochDay()) { mutableStateOf(false) }
                    val switchLabel = if (clock) "시간선 보기" else "24시간 시계 보기"
                    val chartModifier = Modifier
                        .clickable(role = Role.Button, onClickLabel = switchLabel) { clock = !clock }
                        .semantics { contentDescription = if (clock) "24시간 시계" else "시간선" }
                    if (clock) DayClock(timed, colors, chartModifier)
                    else DayTimeline(timed, date, colors, chartModifier)
                    Text(
                        if (clock) "눌러서 시간선 보기" else "두 손가락으로 확대 · 눌러서 24시간 시계 보기",
                        style = MaterialTheme.typography.bodySmall,
                        color = p.ink3,
                    )
                }
                DrinkStats.EventKind.entries.forEach { kind ->
                    val lane = events.filter { it.kind == kind }
                    if (lane.isNotEmpty()) {
                        LegendDot(eventColor(kind, colors), kind.label)
                        lane.forEach { event ->
                            Text(event.label(date), style = MaterialTheme.typography.bodyMedium, color = p.ink2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun eventColor(kind: DrinkStats.EventKind, colors: DrinkColors): Color = when (kind) {
    DrinkStats.EventKind.MEDICATION -> pal().ink
    DrinkStats.EventKind.WATER -> colors.water
    DrinkStats.EventKind.BEVERAGE -> colors.other
}

@Composable
fun WeeklyDrinkChart(data: AppData, member: Member?, today: LocalDate) {
    val p = pal()
    val c = drinkColors()
    val bars = DrinkStats.daily(data, today, member?.id)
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


private const val SECONDS_PER_HOUR = 3600
private const val HOURS_PER_DAY = 24

/** 실제 타임스탬프가 있는 첫 시간부터 마지막 시간까지 동일한 척도로 그린다. */
@Composable
private fun DayTimeline(events: List<DrinkStats.Event>, date: LocalDate, colors: DrinkColors, modifier: Modifier) {
    val p = pal()
    val zone = requireNotNull(events.first().time).zone
    val midnight = date.atStartOfDay(zone).toEpochSecond()
    val points = events.map { event ->
        val time = requireNotNull(event.time)
        event.kind to ((time.toEpochSecond() - midnight) / SECONDS_PER_HOUR.toFloat())
    }
    val first = floor(points.minOf { it.second })
    val last = floor(points.maxOf { it.second }) + 1f
    val fullSpan = last - first
    var start by remember(date, first, last) { mutableFloatStateOf(first) }
    var span by remember(date, first, last) { mutableFloatStateOf(fullSpan) }

    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelMedium.copy(color = p.ink2)
    val tick = MaterialTheme.typography.labelSmall.copy(color = p.ink3)
    val lanes = DrinkStats.EventKind.entries.map { it to eventColor(it, colors) }
    val laneWidth = lanes.maxOf { (kind, _) -> measurer.measure(kind.label, label).size.width }
    val tickSize = measurer.measure("00:00", tick).size
    val laneHeight = maxOf(32.dp, with(LocalDensity.current) { measurer.measure("음료", label).size.height.toDp() } + 16.dp)
    val gutter = maxOf(with(LocalDensity.current) { (tickSize.width / 2f).toDp() }, 8.dp)

    Canvas(
        modifier.fillMaxWidth()
            .height(laneHeight * lanes.size + with(LocalDensity.current) { tickSize.height.toDp() } + 8.dp)
            .pointerInput(date, first, last, laneWidth, gutter) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (event.changes.count { it.pressed } >= 2 && centroid != Offset.Unspecified) {
                            val left = laneWidth + 12.dp.toPx()
                            val width = (size.width - gutter.toPx() - left).coerceAtLeast(1f)
                            val anchor = ((centroid.x - left) / width).coerceIn(0f, 1f)
                            val nextSpan = (span / event.calculateZoom()).coerceIn(0.25f, fullSpan)
                            val panHours = event.calculatePan().x / width * nextSpan
                            start = (start + anchor * (span - nextSpan) - panHours).coerceIn(first, last - nextSpan)
                            span = nextSpan
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val left = laneWidth + 12.dp.toPx()
        val right = size.width - gutter.toPx()
        val width = right - left
        val lh = laneHeight.toPx()
        val stop = start + span
        lanes.forEachIndexed { lane, (kind, color) ->
            val y = lh * (lane + 0.5f)
            val name = measurer.measure(kind.label, label)
            drawText(name, topLeft = Offset(0f, y - name.size.height / 2f))
            drawLine(colors.grid, Offset(left, y), Offset(right, y), 1.dp.toPx())
            points.forEach { (eventKind, hour) ->
                if (eventKind == kind && hour in start..stop) {
                    eventDot(color, p.surface, Offset(left + width * (hour - start) / span, y))
                }
            }
        }
        val axisY = lh * lanes.size
        val slots = (width / (tickSize.width + 10.dp.toPx())).toInt().coerceAtLeast(1)
        val interval = listOf(5, 10, 15, 30, 60, 120, 180, 360, 720).firstOrNull {
            span * 60 / it <= slots
        } ?: 1440
        val firstMinute = ceil(start * 60).toInt()
        val lastMinute = floor(stop * 60).toInt()
        for (minute in firstMinute..lastMinute) {
            if (minute % interval != 0) continue
            val x = left + width * (minute / 60f - start) / span
            val time = Instant.ofEpochSecond(midnight + minute * 60L).atZone(zone)
            val caption = if (interval >= 60 && time.minute == 0) "${time.hour}"
            else "${time.hour}:${time.minute.toString().padStart(2, '0')}"
            val mark = measurer.measure(caption, tick)
            drawLine(colors.grid, Offset(x, axisY - 4.dp.toPx()), Offset(x, axisY), 1.dp.toPx())
            drawText(mark, topLeft = Offset((x - mark.size.width / 2f).coerceIn(0f, (size.width - mark.size.width).coerceAtLeast(0f)), axisY + 2.dp.toPx()))
        }
    }
    if (span < fullSpan) {
        TextButton(onClick = { start = first; span = fullSpan }) { Text("확대 초기화") }
    }
}

@Composable
private fun DayClock(events: List<DrinkStats.Event>, colors: DrinkColors, modifier: Modifier) {
    val p = pal()
    val measurer = rememberTextMeasurer()
    val tick = MaterialTheme.typography.labelSmall.copy(color = p.ink3)
    val kinds = DrinkStats.EventKind.entries
    val laneColors = kinds.map { eventColor(it, colors) }
    Canvas(modifier.fillMaxWidth().height(232.dp)) {
        val captionSize = measurer.measure("00", tick).size
        val margin = 16.dp.toPx() + maxOf(captionSize.width, captionSize.height) / 2f
        val outer = (size.minDimension / 2 - margin).coerceAtLeast(1f)
        val gap = minOf(19.dp.toPx(), outer / 4)
        fun point(hour: Float, radius: Float): Offset {
            val angle = hour * 2 * PI / HOURS_PER_DAY
            return center + Offset((sin(angle) * radius).toFloat(), (-cos(angle) * radius).toFloat())
        }
        kinds.forEachIndexed { index, _ ->
            drawCircle(colors.grid, outer - gap * index, style = Stroke(1.dp.toPx()))
        }
        for (hour in 0 until HOURS_PER_DAY) {
            val major = hour % 3 == 0
            drawLine(colors.grid, point(hour.toFloat(), outer + 3.dp.toPx()),
                point(hour.toFloat(), outer + if (major) 8.dp.toPx() else 5.dp.toPx()), 1.dp.toPx())
            if (major) {
                val caption = measurer.measure("$hour", tick)
                val at = point(hour.toFloat(), outer + 16.dp.toPx())
                drawText(caption, topLeft = at - Offset(caption.size.width / 2f, caption.size.height / 2f))
            }
        }
        events.forEach { event ->
            val index = kinds.indexOf(event.kind)
            val hour = requireNotNull(event.time).toLocalTime().toSecondOfDay() / SECONDS_PER_HOUR.toFloat()
            eventDot(laneColors[index], p.surface, point(hour, outer - gap * index))
        }
    }
}

private fun DrawScope.eventDot(color: Color, surface: Color, position: Offset) {
    drawCircle(surface, 7.5.dp.toPx(), position)
    drawCircle(color, 6.dp.toPx(), position)
}
