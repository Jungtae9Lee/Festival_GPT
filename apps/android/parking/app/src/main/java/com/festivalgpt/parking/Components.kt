package com.festivalgpt.parking

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

val Pal: Palette @Composable get() = LocalPalette.current

/** 1초마다 갱신되는 현재 시각(경과 시간 표시용). 초 경계에 맞춘다. */
@Composable
fun rememberNow(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000 - value % 1000 + 5)
        }
    }
    return now
}

/** 층 표지: 노란 면 위에 먹색 글자. 주차장 기둥 표지처럼. */
@Composable
fun FloorTile(floor: String, style: TextStyle, modifier: Modifier = Modifier, minWidth: Dp = 0.dp, radius: Dp = 18.dp, pad: PaddingValues = PaddingValues(horizontal = 18.dp, vertical = 10.dp)) {
    Box(
        modifier
            .heightIn(min = 0.dp)
            .clip(RoundedCornerShape(radius))
            .background(Pal.accent)
            .padding(pad),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            floor.ifBlank { "P" }, style = style, color = Pal.onAccent, maxLines = 1,
            textAlign = TextAlign.Center, modifier = if (minWidth > 0.dp) Modifier.width(minWidth) else Modifier,
        )
    }
}

/** 큰 터치 영역 버튼. 누르면 살짝 눌린다(상태 기반이라 애니메이터 배율과 무관). */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    enabled: Boolean = true,
    height: Dp = 60.dp,
    leading: Glyph? = null,
) {
    val p = Pal
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val (bg, fg, border) = when (kind) {
        ButtonKind.Primary -> Triple(p.accent, p.onAccent, null)
        ButtonKind.Ink -> Triple(p.ink, p.bg, null)
        ButtonKind.Outline -> Triple(p.surface, p.ink, BorderStroke(1.dp, p.line))
        ButtonKind.Danger -> Triple(p.surface, p.danger, BorderStroke(1.dp, p.line))
    }
    Row(
        modifier
            .heightIn(min = height)
            .graphicsLayer { val s = if (pressed) 0.97f else 1f; scaleX = s; scaleY = s; alpha = if (enabled) 1f else 0.4f }
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .then(if (border != null) Modifier.border(border, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            GlyphIcon(leading, fg, size = 22.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Type.heading, color = fg, maxLines = 1)
    }
}

enum class ButtonKind { Primary, Ink, Outline, Danger }

/** 선택형 칸(층·구역 문자). */
@Composable
fun RowScope.KeyCell(text: String, selected: Boolean, onClick: () -> Unit, height: Dp = 56.dp, style: TextStyle = Type.title) {
    KeyBox(text, selected, onClick, Modifier.weight(1f), height, style)
}

@Composable
fun KeyBox(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 56.dp, style: TextStyle = Type.title, content: (@Composable () -> Unit)? = null) {
    val p = Pal
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) p.accent else if (pressed) p.surface2 else p.surface)
            .border(1.dp, if (selected) p.accent else p.line, RoundedCornerShape(14.dp))
            .clickable(source, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (content != null) content() else Text(text, style = style, color = if (selected) p.onAccent else p.ink)
    }
}

@Composable
fun IconTap(glyph: Glyph, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).clip(RoundedCornerShape(24.dp)).clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, Pal.ink) }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
        Text(text, style = Type.label, color = Pal.ink2, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, style = Type.caption, color = Pal.ink3)
    }
}

/** 앱 폴더의 사진을 IO 스레드에서 줄여 읽는다. */
@Composable
fun PhotoImage(path: String, modifier: Modifier = Modifier, maxSide: Int = 1200, contentScale: ContentScale = ContentScale.Crop) {
    val bmp by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { runCatching { PhotoStore.decode(path, maxSide)?.asImageBitmap() }.getOrNull() }
    }
    Box(modifier.background(Pal.surface2)) {
        bmp?.let { Image(it, contentDescription = "주차 위치 사진", contentScale = contentScale, modifier = Modifier.fillMaxSize()) }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, dismiss: String = "취소") {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Pal.surface,
        title = { Text(title, style = Type.title, color = Pal.ink) },
        text = { Text(text, style = Type.body, color = Pal.ink2) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm, style = Type.heading, color = Pal.ink) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, style = Type.heading, color = Pal.ink3) } },
    )
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 1.dp).background(Pal.line))
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size)).background(color))
}

@Composable
fun Labeled(label: String, value: String, sub: String? = null, modifier: Modifier = Modifier, valueStyle: TextStyle = Type.timer) {
    Column(modifier) {
        Text(label, style = Type.caption, color = Pal.ink3)
        Text(value, style = valueStyle, color = Pal.ink)
        if (sub != null) Text(sub, style = Type.caption, color = Pal.ink2)
    }
}
