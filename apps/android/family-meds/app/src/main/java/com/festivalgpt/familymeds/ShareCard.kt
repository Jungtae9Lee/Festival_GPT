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
    append("[우리집 약챙김] ").append(dateTitle(date)).append('\n')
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

/** '오늘 복용 현황' 이미지 카드. 화면 테마와 상관없이 밝은 종이 카드로 만든다. */
fun renderShareCard(ctx: Context, data: AppData, date: LocalDate): Bitmap {
    val p = LightPalette
    val w = 1080
    val pad = 72f
    val bold = ResourcesCompat.getFont(ctx, R.font.pretendard_bold) ?: Typeface.DEFAULT_BOLD
    val semi = ResourcesCompat.getFont(ctx, R.font.pretendard_semibold) ?: Typeface.DEFAULT_BOLD
    val regular = ResourcesCompat.getFont(ctx, R.font.pretendard_regular) ?: Typeface.DEFAULT

    val rows = data.members.map { it to Schedule.dosesOn(data, date, it.id) }
    val memberBlock = 150f
    val doseLine = 58f
    val h = (pad + 170f + rows.sumOf { (_, d) -> (memberBlock + d.size * doseLine + 36f).toDouble() }.toFloat() + 120f).toInt()

    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(p.paper.toArgb())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // 제목
    paint.typeface = semi; paint.textSize = 36f; paint.color = p.ink3.toArgb()
    c.drawText(dateTitle(date), pad, pad + 36f, paint)
    paint.typeface = bold; paint.textSize = 64f; paint.color = p.ink.toArgb()
    c.drawText("오늘 우리 가족 복용 현황", pad, pad + 116f, paint)
    var y = pad + 170f

    rows.forEach { (m, doses) ->
        paint.color = p.rule.toArgb(); paint.strokeWidth = 2f
        c.drawLine(pad, y, w - pad, y, paint)
        y += 36f
        val cx = pad + 40f
        val cy = y + 40f
        paint.color = p.memberSoft(m.color).toArgb()
        c.drawCircle(cx, cy, 40f, paint)
        val kind = AvatarKind.of(m.icon)
        if (kind != null) {
            drawAvatarArt(c, kind, cx, cy, 40f, p.member(m.color).toArgb(), p.face.toArgb())
        } else {
            paint.typeface = bold; paint.textSize = 36f
            paint.color = p.member(m.color).toArgb(); paint.textAlign = Paint.Align.CENTER
            c.drawText(m.name.take(1), cx, cy - (paint.descent() + paint.ascent()) / 2f, paint)
            paint.textAlign = Paint.Align.LEFT
        }

        paint.typeface = bold; paint.textSize = 46f; paint.color = p.ink.toArgb()
        c.drawText(m.name, pad + 104f, cy + 16f, paint)
        val t = doses.count { it.taken }
        val status = when {
            doses.isEmpty() -> "오늘은 없음"
            t == doses.size -> "다 챙겼어요 $t/${doses.size}"
            else -> "$t/${doses.size}"
        }
        paint.typeface = semi; paint.textSize = 38f
        paint.color = (if (doses.isNotEmpty() && t == doses.size) p.accent else p.ink2).toArgb()
        paint.textAlign = Paint.Align.RIGHT
        c.drawText(status, w - pad, cy + 14f, paint)
        paint.textAlign = Paint.Align.LEFT
        y += 100f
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
            if (d.taken) {
                paint.color = p.member(m.color).toArgb(); paint.style = Paint.Style.FILL
                c.drawCircle(mx, y - 14f, 16f, paint)
                paint.color = p.paper.toArgb(); paint.style = Paint.Style.STROKE; paint.strokeWidth = 5f
                paint.strokeCap = Paint.Cap.ROUND
                val path = android.graphics.Path().apply {
                    moveTo(mx - 7f, y - 14f); lineTo(mx - 2f, y - 8f); lineTo(mx + 8f, y - 20f)
                }
                c.drawPath(path, paint)
                paint.style = Paint.Style.FILL
            } else {
                paint.color = p.ink3.toArgb(); paint.style = Paint.Style.STROKE; paint.strokeWidth = 3f
                c.drawCircle(mx, y - 14f, 15f, paint)
                paint.style = Paint.Style.FILL
            }
            paint.typeface = if (d.taken) semi else regular; paint.textSize = 38f
            paint.color = (if (d.taken) p.ink else p.ink2).toArgb()
            c.drawText(d.med.name, pad + 56f, y, paint)
            paint.typeface = regular; paint.textSize = 32f; paint.color = p.ink3.toArgb()
            paint.textAlign = Paint.Align.RIGHT
            c.drawText(d.time.label(), w - pad, y, paint)
            paint.textAlign = Paint.Align.LEFT
        }
        y += 36f
    }
    paint.typeface = regular; paint.textSize = 28f; paint.color = p.ink3.toArgb()
    c.drawText("우리집 약챙김", pad, h - pad + 20f, paint)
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

@Composable
fun ShareDialog(data: AppData, date: LocalDate, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val p = pal()
    val bmp = remember(data, date) { renderShareCard(ctx, data, date) }
    val text = remember(data, date) { shareText(data, date) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .padding(16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(p.paper)
                .padding(20.dp)
        ) {
            Text("오늘 현황 보내기", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(4.dp))
            Text(
                "카카오톡 같은 메신저로 가족에게 보낼 수 있어요.",
                style = MaterialTheme.typography.bodyMedium, color = p.ink3,
            )
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .heightIn(max = 380.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.paper3)
                    .verticalScroll(rememberScrollState())
            ) {
                Image(
                    bmp.asImageBitmap(), "오늘 현황 카드 미리보기",
                    modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth,
                )
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton("이미지로 보내기", { shareImage(ctx, bmp); onDismiss() }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextAction("글로 보내기", { shareTextOnly(ctx, text); onDismiss() }, color = p.accentText)
                TextAction("닫기", onDismiss)
            }
        }
    }
}

/** 공유 이미지에 가족 얼굴 그림을 그린다(화면의 [AvatarArtwork]와 같은 경로·같은 두 색). 동그라미 바탕은 부르는 쪽이 깐다. */
internal fun drawAvatarArt(c: Canvas, kind: AvatarKind, cx: Float, cy: Float, radius: Float, main: Int, face: Int) {
    val k = radius * 2f / AvatarArt.VIEWPORT
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = AvatarArt.STROKE
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    val save = c.save()
    // 바탕 동그라미 밖으로 나가는 몸통은 잘라 낸다
    val clip = android.graphics.Path().apply { addCircle(cx, cy, radius, android.graphics.Path.Direction.CW) }
    c.clipPath(clip)
    c.translate(cx - radius, cy - radius)
    c.scale(k, k)
    kind.layers.forEach { layer ->
        val path = PathParser.createPathFromPathData(layer.d)
        when (layer.paint) {
            AvatarPaint.MAIN -> { fill.color = main; c.drawPath(path, fill) }
            AvatarPaint.FACE_OUTLINED -> {
                fill.color = face; c.drawPath(path, fill)
                stroke.color = main; c.drawPath(path, stroke)
            }
            AvatarPaint.LINE -> { stroke.color = main; c.drawPath(path, stroke) }
            AvatarPaint.FACE_LINE -> { stroke.color = face; c.drawPath(path, stroke) }
        }
    }
    c.restoreToCount(save)
}
