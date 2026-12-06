package com.festivalgpt.familymeds

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val ScreenPad = 20.dp

@Composable
fun pal(): Palette = LocalPalette.current

fun View.confirmHaptic() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    )
}

/** 그림 경로는 한 번만 해석해 둔다 (그리기 전용, 바꾸지 않음) */
private val avatarPaths = HashMap<AvatarKind, List<Pair<Path, AvatarPaint>>>()

private fun pathsOf(k: AvatarKind) = avatarPaths.getOrPut(k) {
    k.layers.map { PathParser().parsePathString(it.d).toPath() to it.paint }
}

/** 가족 얼굴 그림만 (바탕 없이). [AvatarSet.kt]의 벡터를 가족 색·얼굴색 두 가지로 칠한다. */
@Composable
fun AvatarArtwork(kind: AvatarKind, main: Color, modifier: Modifier = Modifier) {
    val face = pal().face
    Canvas(modifier) {
        val k = size.minDimension / AvatarArt.VIEWPORT
        val dx = (size.width - AvatarArt.VIEWPORT * k) / 2f
        val dy = (size.height - AvatarArt.VIEWPORT * k) / 2f
        val stroke = Stroke(AvatarArt.STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)
        withTransform({ translate(dx, dy); scale(k, k, Offset.Zero) }) {
            pathsOf(kind).forEach { (path, paint) ->
                when (paint) {
                    AvatarPaint.MAIN -> drawPath(path, main)
                    AvatarPaint.FACE_OUTLINED -> {
                        drawPath(path, face)
                        drawPath(path, main, style = stroke)
                    }
                    AvatarPaint.LINE -> drawPath(path, main, style = stroke)
                    AvatarPaint.FACE_LINE -> drawPath(path, face, style = stroke)
                }
            }
        }
    }
}

/** 가족 얼굴: 옅은 가족 색 동그라미 안에 그림(엄마·아빠…) 또는 이름 첫 글자 */
@Composable
fun Avatar(member: Member, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val p = pal()
    val kind = AvatarKind.of(member.icon)
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(p.memberSoft(member.color)),
        contentAlignment = Alignment.Center,
    ) {
        if (kind != null) {
            AvatarArtwork(kind, p.member(member.color), Modifier.matchParentSize())
        } else {
            Text(
                member.name.take(1).ifBlank { "?" },
                color = p.member(member.color),
                fontSize = with(LocalDensity.current) { (size * 0.42f).toSp() },
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

/** 주 버튼: 꽉 찬 초록, 56dp, 모서리 12 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val p = pal()
    Box(
        modifier
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (enabled) p.accent else p.paper3)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (enabled) p.onAccent else p.ink4, textAlign = TextAlign.Center,
        )
    }
}

/** 보조 버튼: 회색 면(테두리 없음). 주 버튼 옆에 나란히 둘 때만 쓴다. */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color? = null) {
    val p = pal()
    val c = color ?: p.ink2
    Row(
        modifier
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(p.paper3)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = c, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = c)
    }
}

/** 글자 버튼: 보조 동작(나중에, 코드로 참여, 공유 끄기…). 누르는 곳은 48dp 이상. */
@Composable
fun TextAction(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    color: Color? = null, icon: ImageVector? = null, enabled: Boolean = true,
) {
    val p = pal()
    val c = if (enabled) color ?: p.ink3 else p.ink4
    Row(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = c, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = c)
    }
}

/** 작은 버튼(줄 오른쪽 '허용' 등): 옅은 초록 면 + 초록 글자 */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val p = pal()
    Box(
        modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(p.accentSoft2)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = p.accentText)
    }
}

/**
 * 입력창: 위에 굵은 이름표, 아래 옅은 회색 면(모서리 10, 높이 56). 테두리 없이, 누르고 있을 때만 초록 테두리.
 * 기본 Material 윤곽선 입력창 대신 쓴다.
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val p = pal()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(modifier) {
        if (label != null) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = p.ink2)
            Spacer(Modifier.height(8.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = textStyle.copy(color = p.ink),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = keyboardOptions,
            interactionSource = interaction,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { if (label != null) contentDescription = label },
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.paper2)
                        .then(if (focused) Modifier.border(1.5.dp, p.accent, RoundedCornerShape(10.dp)) else Modifier)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    contentAlignment = if (textStyle.textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder != null) {
                        Text(placeholder, style = textStyle, color = p.ink4)
                    }
                    inner()
                }
            },
        )
    }
}

/** 구역 사이 띠: 회색 면 10dp (카드 대신 구역을 나눈다) */
@Composable
fun SectionGap(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(10.dp)
            .background(pal().paper2)
    )
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color? = null) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint ?: pal().ink, modifier = Modifier.size(24.dp))
    }
}

/** 하위 화면 상단: 뒤로 + 제목 + 오른쪽 동작. 아래 내용이 밀려 올라가 있으면([divider]) 구분선을 그어 잘려 보이지 않게 한다. */
@Composable
fun SubTopBar(title: String, onBack: () -> Unit, divider: Boolean = false, actions: @Composable () -> Unit = {}) {
    val p = pal()
    Column(Modifier.fillMaxWidth().background(p.paper).statusBarsPadding()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(AppIcons.Back, "뒤로", onBack)
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            actions()
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (divider) p.rule else Color.Transparent)
        )
    }
}

/** 탭 화면 제목: 굵은 26sp 제목, 아래에 작은 설명 */
@Composable
fun ScreenTitle(title: String, sub: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = ScreenPad, end = 8.dp, top = 24.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge)
            if (sub != null) {
                Spacer(Modifier.height(4.dp))
                Text(sub, style = MaterialTheme.typography.bodyMedium, color = pal().ink3)
            }
        }
        trailing()
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(pal().rule)
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = pal().ink,
        modifier = modifier.padding(start = ScreenPad, end = ScreenPad, top = 24.dp, bottom = 8.dp),
    )
}

/** 선택 칩(모서리 10). 선택되면 옅은 초록 면 + 초록 테두리·글자, 아니면 회색 면. [color]를 주면 그 색 점을 앞에 찍는다(가족 고르기). */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null) {
    val p = pal()
    val shape = RoundedCornerShape(10.dp)
    Row(
        modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(shape)
            .background(if (selected) p.accentSoft else p.paper2)
            .border(1.dp, if (selected) p.accent else Color.Transparent, shape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (color != null) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) p.accentText else p.ink2)
    }
}

@Composable
fun SwitchRow(title: String, desc: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = pal()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Switch) { onChange(!checked) }
            .padding(horizontal = ScreenPad, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (desc != null) {
                Spacer(Modifier.height(2.dp))
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = p.ink3)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = p.accent, checkedThumbColor = p.face, checkedBorderColor = p.accent,
                uncheckedTrackColor = p.line, uncheckedBorderColor = p.line, uncheckedThumbColor = p.face,
            ),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(initialMinute: Int, title: String, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val p = pal()
    val state = rememberTimePickerState(initialMinute / 60, initialMinute % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = p.paper2,
                    selectorColor = p.accent,
                    timeSelectorSelectedContainerColor = p.accentSoft2,
                    periodSelectorSelectedContainerColor = p.accentSoft2,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) {
                Text("확인", style = MaterialTheme.typography.labelLarge, color = p.accentText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소", style = MaterialTheme.typography.labelLarge, color = p.ink2) }
        },
    )
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val p = pal()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.paper,
        shape = RoundedCornerShape(16.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(body, style = MaterialTheme.typography.bodyLarge, color = p.ink2) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirm, style = MaterialTheme.typography.labelLarge, color = p.danger) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소", style = MaterialTheme.typography.labelLarge, color = p.ink2) }
        },
    )
}
