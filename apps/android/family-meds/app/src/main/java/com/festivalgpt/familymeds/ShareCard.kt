package com.festivalgpt.familymeds

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.PathParser
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import java.io.File
import java.time.LocalDate

/** 카카오톡 등으로 보낼 '오늘 복용 현황' — 글 버전 */
fun shareText(data: AppData, date: LocalDate): String = buildString {
    append("[냠냠꿀꺽] ").append(dateTitle(date)).append('\n')
    data.members.forEach { m ->
        val doses = Schedule.dosesOn(data, date, m.id)
        if (doses.isEmpty()) {
            append('\n').append(m.name).append(" — 오늘은 없음\n")
            return@forEach
        }
        val t = doses.count { it.taken }
        append('\n').append(m.name).append(' ').append(t).append('/').append(doses.size)
        if (t == doses.size) append(" 다 챙김")
        append('\n')
        doses.forEach { d ->
            append(if (d.taken) "  ✓ " else "  ○ ").append(d.med.name)
            append(" (").append(d.time.label()).append(")\n")
        }
    }
}

/** 한 줄에 안 들어가면 글자를 들어갈 만큼 줄인다(최소 60%) */
private fun fitText(paint: Paint, text: String, maxWidth: Float) {
    val wNow = paint.measureText(text)
    if (wNow > maxWidth && wNow > 0f) paint.textSize = maxOf(paint.textSize * 0.6f, paint.textSize * maxWidth / wNow)
}

private class CardFaces(val regular: Typeface, val semi: Typeface, val bold: Typeface)

/** 공유 카드용 글꼴: 화면과 같은 글꼴 파일. 굵기가 한 가지뿐인 고운돋움은 굵게를 덧그리고, 주아는 원래 굵어 그대로 */
private fun cardTypefaces(ctx: Context, font: AppFont): CardFaces {
    fun res(id: Int, fallback: Typeface) = ResourcesCompat.getFont(ctx, id) ?: fallback
    return when (font) {
        AppFont.SYSTEM -> CardFaces(Typeface.DEFAULT, Typeface.create(Typeface.DEFAULT, Typeface.BOLD), Typeface.DEFAULT_BOLD)
        AppFont.PRETENDARD -> CardFaces(
            res(R.font.pretendard_regular, Typeface.DEFAULT), res(R.font.pretendard_semibold, Typeface.DEFAULT_BOLD),
            res(R.font.pretendard_bold, Typeface.DEFAULT_BOLD),
        )
        AppFont.NOTO_SANS_KR -> res(R.font.notosanskr_bold, Typeface.DEFAULT_BOLD).let { b -> CardFaces(res(R.font.notosanskr_regular, Typeface.DEFAULT), b, b) }
        AppFont.NANUM_GOTHIC -> res(R.font.nanumgothic_bold, Typeface.DEFAULT_BOLD).let { b -> CardFaces(res(R.font.nanumgothic_regular, Typeface.DEFAULT), b, b) }
        AppFont.GOWUN_DODUM -> res(R.font.gowundodum_regular, Typeface.DEFAULT).let { r -> Typeface.create(r, Typeface.BOLD).let { b -> CardFaces(r, b, b) } }
        AppFont.JUA -> res(R.font.jua_regular, Typeface.DEFAULT).let { r -> CardFaces(r, r, r) }
    }
}

/** '오늘 복용 현황' 이미지 카드. 화면 테마와 상관없이 밝은 종이 카드로 만든다. */
fun renderShareCard(ctx: Context, data: AppData, date: LocalDate): Bitmap {
    val p = LightPalette
    val w = 1080
    val pad = 72f
    // v0.7: 설정의 글꼴·글자 크기를 카드에도 쓴다(카드 폭은 그대로, 글자와 줄 높이만 커짐)
    val faces = cardTypefaces(ctx, data.settings.font)
    val bold = faces.bold
    val semi = faces.semi
    val regular = faces.regular
    val z = data.settings.textSize.scale

    val rows = data.members.map { it to Schedule.dosesOn(data, date, it.id) }
    val memberBlock = 150f * z
    val doseLine = 58f * z
    val h = (pad + 170f * z + rows.sumOf { (_, d) -> (memberBlock + d.size * doseLine + 36f).toDouble() }.toFloat() + 120f).toInt()

    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(p.paper.toArgb())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 제목
    paint.typeface = semi; paint.textSize = 36f * z; paint.color = p.ink3.toArgb()
    c.drawText(dateTitle(date), pad, pad + 36f * z, paint)
    paint.typeface = bold; paint.textSize = 64f * z; paint.color = p.ink.toArgb()
    fitText(paint, "오늘 우리 가족 복용 현황", w - 2 * pad)
    c.drawText("오늘 우리 가족 복용 현황", pad, pad + 116f * z, paint)
    var y = pad + 170f * z

    rows.forEach { (m, doses) ->
        paint.color = p.rule.toArgb(); paint.strokeWidth = 2f
        c.drawLine(pad, y, w - pad, y, paint)
        y += 36f
        val cx = pad + 40f
        val cy = y + 40f
        paint.color = p.memberBg(m.color).toArgb()
        c.drawCircle(cx, cy, 40f, paint)
        val kind = AvatarKind.of(m.icon)
        if (kind != null) {
            drawAvatarArt(c, kind, cx, cy, 40f, p.member(m.color).toArgb())
        } else {
            paint.typeface = bold; paint.textSize = 36f
            paint.color = p.memberInk(m.color).toArgb(); paint.textAlign = Paint.Align.CENTER
            c.drawText(m.name.take(1), cx, cy - (paint.descent() + paint.ascent()) / 2f, paint)
            paint.textAlign = Paint.Align.LEFT
        }

        val t = doses.count { it.taken }
        val status = when {
            doses.isEmpty() -> "오늘은 없음"
            t == doses.size -> "다 챙겼어요 $t/${doses.size}"
            else -> "$t/${doses.size}"
        }
        paint.typeface = semi; paint.textSize = 38f * z
        val statusW = paint.measureText(status)
        paint.typeface = bold; paint.textSize = 46f * z; paint.color = p.ink.toArgb()
        fitText(paint, m.name, w - 2 * pad - 104f - statusW - 24f)
        c.drawText(m.name, pad + 104f, cy + 16f * z, paint)
        paint.typeface = semi; paint.textSize = 38f * z
        paint.color = (if (doses.isNotEmpty() && t == doses.size) p.accent else p.ink2).toArgb()
        paint.textAlign = Paint.Align.RIGHT
        c.drawText(status, w - pad, cy + 14f * z, paint)
        paint.textAlign = Paint.Align.LEFT
        y += memberBlock - 50f
        if (doses.isNotEmpty()) {
            paint.color = p.paper3.toArgb()
            c.drawRoundRect(RectF(pad, y, w - pad, y + 12f), 6f, 6f, paint)
            paint.color = p.member(m.color).toArgb()
            val frac = t.toFloat() / doses.size
            if (frac > 0f) c.drawRoundRect(RectF(pad, y, pad + (w - 2 * pad) * frac, y + 12f), 6f, 6f, paint)
        }
        y += 14f
        doses.forEach { d ->
            y += doseLine
            val mx = pad + 18f
            val my = y - 14f * z
            if (d.taken) {
                paint.color = p.member(m.color).toArgb(); paint.style = Paint.Style.FILL
                c.drawCircle(mx, my, 16f, paint)
                paint.color = p.paper.toArgb(); paint.style = Paint.Style.STROKE; paint.strokeWidth = 5f
                paint.strokeCap = Paint.Cap.ROUND
                val path = android.graphics.Path().apply {
                    moveTo(mx - 7f, my); lineTo(mx - 2f, my + 6f); lineTo(mx + 8f, my - 6f)
                }
                c.drawPath(path, paint)
                paint.style = Paint.Style.FILL
            } else {
                paint.color = p.ink3.toArgb(); paint.style = Paint.Style.STROKE; paint.strokeWidth = 3f
                c.drawCircle(mx, my, 15f, paint)
                paint.style = Paint.Style.FILL
            }
            paint.typeface = regular; paint.textSize = 32f * z
            val timeW = paint.measureText(d.time.label())
            paint.typeface = if (d.taken) semi else regular; paint.textSize = 38f * z
            paint.color = (if (d.taken) p.ink else p.ink2).toArgb()
            fitText(paint, d.med.name, w - 2 * pad - 56f - timeW - 24f)
            c.drawText(d.med.name, pad + 56f, y, paint)
            paint.typeface = regular; paint.textSize = 32f * z; paint.color = p.ink3.toArgb()
            paint.textAlign = Paint.Align.RIGHT
            c.drawText(d.time.label(), w - pad, y, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        y += 36f
    }
    // (v0.9.1) 맨 아래: 앱 아이콘 + 앱 이름
    paint.typeface = regular; paint.textSize = 28f * z; paint.color = p.ink3.toArgb()
    val markSize = 44f * z
    val baseY = h - pad + 20f
    val markTop = baseY + (paint.ascent() + paint.descent()) / 2f - markSize / 2f
    AppMark.draw(ctx, c, pad, markTop, markSize)
    c.drawText("냠냠꿀꺽", pad + markSize + 14f, baseY, paint)
    return bmp
}

private fun shareImage(ctx: Context, bmp: Bitmap) {
    val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "today.png")
    file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.share", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = android.content.ClipData.newRawUri("오늘 현황", uri) // 공유 창 미리보기
    ctx.startActivity(Intent.createChooser(send, "오늘 현황 보내기").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

private fun shareTextOnly(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    ctx.startActivity(Intent.createChooser(send, "오늘 현황 보내기"))
}

/** 오늘 현황 보내기 (v0.9): 바텀시트. 미리보기 + 아래 두 버튼(글로 / 이미지로) */
@Composable
fun ShareDialog(data: AppData, date: LocalDate, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val p = pal()
    val bmp = remember(data, date) { renderShareCard(ctx, data, date) }
    val text = remember(data, date) { shareText(data, date) }
    val big = LocalBigText.current
    // (round2) 미리보기: 이미지(보낼 모양 그대로) / 글(큰 글자·TalkBack으로 읽기). 큰 글자면 글로 먼저.
    var asText by rememberSaveable { mutableStateOf(big) }
    AppBottomSheet(
        onDismiss = onDismiss, title = "오늘 현황 보내기", sub = "카카오톡 같은 메신저로 가족에게 보낼 수 있어요.",
        actions = { sheet ->
            if (big) {
                // 큰 글자: 버튼을 위아래로 (글자가 꺾이지 않게), 주 버튼이 위
                Column(Modifier.padding(horizontal = Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    AppButton("이미지로 보내기", { sheet.close { shareImage(ctx, bmp) } }, Modifier.fillMaxWidth())
                    AppButton("글로 보내기", { sheet.close { shareTextOnly(ctx, text) } }, Modifier.fillMaxWidth(), kind = BtnKind.WEAK)
                    AppButton("닫기", { sheet.close() }, Modifier.fillMaxWidth(), kind = BtnKind.SECONDARY)
                }
            } else {
                SheetActions {
                    AppButton("글로 보내기", { sheet.close { shareTextOnly(ctx, text) } }, Modifier.weight(1f), kind = BtnKind.WEAK)
                    AppButton("이미지로 보내기", { sheet.close { shareImage(ctx, bmp) } }, Modifier.weight(1f))
                }
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextAction("닫기", { sheet.close() }, color = p.ink2)
                }
            }
        },
    ) {
        Segmented(
            listOf("이미지 미리보기", "글로 미리보기"), if (asText) 1 else 0, { asText = it == 1 },
            Modifier.padding(horizontal = Space.xxl),
        )
        Spacer(Modifier.height(Space.m))
        val scroll = rememberScrollState()
        val shape = RoundedCornerShape(Look.inputRadius(look()).coerceAtLeast(8.dp))
        Box(
            Modifier
                .padding(horizontal = Space.xxl)
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .clip(shape)
                // (round2) 내보낼 이미지의 범위가 시트 면과 구분되게 1dp 경계
                .border(1.dp, p.rule, shape)
                .background(if (asText) p.surface else p.paper3)
        ) {
            Column(Modifier.verticalScroll(scroll)) {
                if (asText) {
                    Text(text, style = MaterialTheme.typography.bodyLarge, color = p.ink, modifier = Modifier.padding(Space.l))
                } else {
                    Image(
                        bmp.asImageBitmap(), "보낼 이미지 미리보기. 내용: $text",
                        modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth,
                    )
                }
            }
            // 아래에 더 있으면 옅은 띠로 이어짐을 보여 준다
            if (scroll.value < scroll.maxValue) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(28.dp)
                        .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, p.ink.copy(alpha = 0.12f))))
                )
            }
        }
        if (scroll.maxValue > 0) {
            Text(
                if (scroll.value < scroll.maxValue) "미리보기를 위로 밀면 나머지가 보여요" else "미리보기 끝이에요",
                style = MaterialTheme.typography.bodySmall, color = p.ink3,
                modifier = Modifier.padding(horizontal = Space.xxl, vertical = Space.xs),
            )
        }
    }
}

/** 공유 이미지에 가족 얼굴 그림을 그린다(화면의 [AvatarArtwork]와 같은 경로·같은 색). 동그라미 바탕은 부르는 쪽이 깐다. */
internal fun drawAvatarArt(c: Canvas, kind: AvatarKind, cx: Float, cy: Float, radius: Float, cloth: Int) {
    val k = radius * 2f / AvatarArt.VIEWPORT
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    val save = c.save()
    // 바탕 동그라미 밖으로 나가는 몸통은 잘라 낸다
    val clip = android.graphics.Path().apply { addCircle(cx, cy, radius, android.graphics.Path.Direction.CW) }
    c.clipPath(clip)
    c.translate(cx - radius, cy - radius)
    c.scale(k, k)
    kind.layers.forEach { layer ->
        val path = PathParser.createPathFromPathData(layer.d)
        val color = if (layer.paint == AvatarPaint.CLOTH) cloth else layer.paint.argb.toInt()
        if (layer.stroke > 0f) {
            stroke.color = color; stroke.strokeWidth = layer.stroke; c.drawPath(path, stroke)
        } else {
            fill.color = color; c.drawPath(path, fill)
        }
    }
    c.restoreToCount(save)
}
