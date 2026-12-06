package com.festivalgpt.familymeds

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat

/**
 * 앱 아이콘 (v0.9.1): 런처와 같은 그림(밥그릇·숟가락 + 작은 알약)을 앱 안에서 그린다.
 * adaptive icon의 108 격자 중 가운데 72만 보이게(런처와 같게) 전경을 1.5배로 놓고 둥근 사각으로 자른다.
 * 그림을 바꾸려면 `res/drawable/ic_launcher_foreground.xml`만 바꾸면 된다(다른 시안: docs/icon-candidates/).
 */
object AppMark {
    /** @color/ic_bg, ic_launcher_background와 같은 값 */
    const val BG: Long = 0xFF13894F

    /** 런처 둥근 사각 마스크와 비슷한 모서리 비율 */
    const val CORNER = 0.26f

    /** 공유 카드(Canvas)용: [left],[top]에 [size]px 크기로 그린다 */
    fun draw(ctx: Context, c: Canvas, left: Float, top: Float, size: Float) {
        val r = RectF(left, top, left + size, top + size)
        val clip = Path().apply { addRoundRect(r, size * CORNER, size * CORNER, Path.Direction.CW) }
        c.save()
        c.clipPath(clip)
        c.drawRect(r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BG.toInt() })
        ContextCompat.getDrawable(ctx, R.drawable.ic_launcher_foreground)?.let { d ->
            val full = size * 1.5f
            val off = (full - size) / 2f
            d.setBounds((left - off).toInt(), (top - off).toInt(), (left - off + full).toInt(), (top - off + full).toInt())
            d.draw(c)
        }
        c.restore()
    }
}

/** 앱 아이콘 (화면용). 장식이라 접근성 설명은 붙이지 않는다(옆에 앱 이름 글자가 함께 나온다). */
@Composable
fun AppMarkIcon(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(percent = (AppMark.CORNER * 100).toInt()))
            .background(Color(AppMark.BG)),
        contentAlignment = Alignment.Center,
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(size * 1.5f))
    }
}
