package com.festivalgpt.familymeds

import androidx.compose.foundation.selection.selectable
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 화면 좌우 여백 (v0.7 스타일 명세: 16) */
val ScreenPad = 16.dp

@Composable
fun pal(): Palette = LocalPalette.current

fun View.confirmHaptic() {
    performHapticFeedback(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
    )
}

/** 그림 경로는 한 번만 해석해 둔다 (그리기 전용, 바꾸지 않음) */
private val avatarPaths = HashMap<AvatarKind, List<Pair<Path, AvatarLayer>>>()

private fun pathsOf(k: AvatarKind) = avatarPaths.getOrPut(k) {
    k.layers.map { PathParser().parsePathString(it.d).toPath() to it }
}

/** 가족 얼굴 그림만 (바탕 없이). [AvatarSet.kt]의 벡터를 정해진 톤으로 칠하고, 옷만 [cloth](가족 색)로 칠한다. */
@Composable
fun AvatarArtwork(kind: AvatarKind, cloth: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val k = size.minDimension / AvatarArt.VIEWPORT
        val dx = (size.width - AvatarArt.VIEWPORT * k) / 2f
        val dy = (size.height - AvatarArt.VIEWPORT * k) / 2f
        withTransform({ translate(dx, dy); scale(k, k, Offset.Zero) }) {
            pathsOf(kind).forEach { (path, layer) ->
                val c = if (layer.paint == AvatarPaint.CLOTH) cloth else Color(layer.paint.argb)
                if (layer.stroke > 0f) drawPath(path, c, style = Stroke(layer.stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                else drawPath(path, c)
            }
        }
    }
}

/** 가족 얼굴: 가족 색 동그라미 안에 그림(엄마·아빠…) 또는 이름 첫 글자 */
@Composable
fun Avatar(member: Member, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val p = pal()
    val s = look()
    val kind = AvatarKind.of(member.icon)
    // 둥근 카드: 가족 색을 옅게 섞은 동그라미 / 정돈된 칸: 반경 8 중립 칸 안의 동그라미 / 또렷한 목록: 중립 동그라미 + 작은 가족 색 점
    val circle = if (s == AppStyle.OUTLINED) size * 0.9f else size
    val bg = if (s == AppStyle.BOLD) p.paper2 else p.memberBg(member.color)
    Box(
        modifier
            .size(size)
            .then(if (s == AppStyle.OUTLINED) Modifier.clip(RoundedCornerShape(8.dp)).background(p.paper2) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(circle)
                .clip(CircleShape)
                .background(bg),
            contentAlignment = Alignment.Center,
        ) {
            if (kind != null) {
                AvatarArtwork(kind, p.member(member.color), Modifier.matchParentSize())
            } else {
                Text(
                    member.name.take(1).ifBlank { "?" },
                    color = if (s == AppStyle.BOLD) p.ink else p.memberInk(member.color),
                    fontSize = with(LocalDensity.current) { (circle * 0.42f).toSp() },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
        if (s == AppStyle.BOLD) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.3f)
                    .clip(CircleShape)
                    .background(p.paper)
                    .padding(size * 0.05f)
                    .clip(CircleShape)
                    .background(p.member(member.color))
            )
        }
    }
}

/** 주 버튼 (v0.9: [AppButton] 주 채움 L) */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) =
    AppButton(text, onClick, modifier, kind = BtnKind.PRIMARY, enabled = enabled, loading = loading)

/** 보조 버튼 (v0.9: [AppButton] 회색 면 L) */
@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, color: Color? = null) =
    AppButton(text, onClick, modifier, kind = BtnKind.SECONDARY, icon = icon)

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

/** 작은 버튼(줄 오른쪽 '허용' 등): 옅은 초록 면 S */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, a11y: String? = null) =
    AppButton(text, onClick, modifier, kind = BtnKind.WEAK, size = BtnSize.S, a11y = a11y)

/**
 * 입력창 (v0.9, 토스 TextField box): 위에 이름표, 면(높이 56) 안 글자, 아래 도움말 또는 오류 문구.
 *  - 누르고 있으면 주색 테두리, 오류면 빨간 테두리 + 빨간 문구(TalkBack 오류 정보)
 *  - 글자가 있고 포커스가 있으면 오른쪽 지우기(X)
 *  - [maxLength]를 주면 오른쪽 아래 글자 수
 *  - [imeAction]·[onImeAction]으로 키보드 '다음/완료' 동작, [autoFocus]면 화면이 열릴 때 키보드를 띄운다
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    helper: String? = null,
    error: String? = null,
    maxLength: Int? = null,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onImeAction: (() -> Unit)? = null,
    autoFocus: Boolean = false,
    focusRequester: FocusRequester? = null,
    clearable: Boolean = true,
) {
    val p = pal()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val fr = focusRequester ?: remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (autoFocus) {
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(320) // 화면·시트가 다 올라온 뒤
            runCatching { fr.requestFocus() }
            keyboard?.show()
        }
    }
    Column(modifier) {
        if (label != null) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = if (error != null) p.danger else p.ink2)
            Spacer(Modifier.height(Space.s))
        }
        BasicTextField(
            value = value,
            onValueChange = { v -> onValueChange(if (maxLength != null) v.take(maxLength) else v) },
            singleLine = true,
            textStyle = textStyle.copy(color = p.ink),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = keyboardOptions,
            keyboardActions = KeyboardActions(
                onDone = { if (onImeAction != null) onImeAction() else keyboard?.hide() },
                onNext = { onImeAction?.invoke() },
                onGo = { onImeAction?.invoke() },
                onSearch = { onImeAction?.invoke() },
            ),
            interactionSource = interaction,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(fr)
                .semantics {
                    if (label != null) contentDescription = label
                    if (error != null) error(error)
                },
            decorationBox = { inner ->
                // 둥근 카드: 반경 12 채운 면 / 정돈된 칸: 반경 8, 1dp 테두리 / 또렷한 목록: 반경 4 채운 면 + 하단 경계
                val s = look()
                val shape = RoundedCornerShape(Look.inputRadius(s))
                val edge = when {
                    error != null -> p.danger
                    focused -> p.accent
                    else -> p.outline
                }
                val strong = focused || error != null
                Row(
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clip(shape)
                        .background(if (s == AppStyle.OUTLINED) p.surface else p.paper2)
                        .then(
                            when {
                                s == AppStyle.OUTLINED -> Modifier.border(if (strong) 2.dp else 1.dp, edge, shape)
                                s == AppStyle.BOLD -> Modifier.drawBehind {
                                    val w = (if (strong) 2.dp else 1.dp).toPx()
                                    drawRect(edge, Offset(0f, size.height - w), Size(size.width, w))
                                }
                                strong -> Modifier.border(1.5.dp, edge, shape)
                                // (round2) 둥근 카드도 입력칸 경계를 outline 1dp로(다크에서 채운 면만으로는 칸이 안 보임, 인접 면 대비 3:1 이상)
                                else -> Modifier.border(1.dp, p.outline, shape)
                            }
                        )
                        .padding(start = Space.l, end = if (clearable) Space.xs else Space.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.weight(1f).padding(vertical = 14.dp),
                        contentAlignment = if (textStyle.textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart,
                    ) {
                        if (value.isEmpty() && placeholder != null) {
                            Text(placeholder, style = textStyle, color = p.ink4, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                    if (clearable) {
                        val show = value.isNotEmpty() && focused
                        Box(
                            Modifier
                                .size(48.dp)
                                .alpha(if (show) 1f else 0f)
                                .clip(CircleShape)
                                .then(if (show) Modifier.clickable(role = Role.Button, onClickLabel = "지우기") { onValueChange("") } else Modifier)
                                .semantics { if (show) contentDescription = "${label ?: "입력"} 지우기" else invisibleToUser() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(Modifier.size(20.dp).clip(CircleShape).background(p.ink4), contentAlignment = Alignment.Center) {
                                Icon(AppIcons.Close, null, tint = p.surface, modifier = Modifier.size(12.dp))
                            }
                        }
                    }
                }
            },
        )
        val bottomText = error ?: helper
        if (bottomText != null || (maxLength != null && (label != null || focused))) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp, end = 2.dp)) {
                Text(
                    bottomText ?: "", style = MaterialTheme.typography.bodySmall,
                    color = if (error != null) p.danger else p.ink3, modifier = Modifier.weight(1f),
                )
                if (maxLength != null && focused) {
                    Text(
                        "${value.length}/$maxLength", style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = p.ink4, modifier = Modifier.padding(start = Space.s).clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

/** 구역 사이: 둥근 카드는 빈 간격, 정돈된 칸·또렷한 목록은 1dp 구분선 (v0.7) */
@Composable
fun SectionGap(modifier: Modifier = Modifier) {
    when (look()) {
        AppStyle.ROUNDED -> Spacer(modifier.fillMaxWidth().height(12.dp))
        else -> Box(
            modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .height(1.dp)
                .background(pal().rule)
        )
    }
}

@Composable
fun IconAction(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color? = null, enabled: Boolean = true) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            // (round2) 끝에 닿은 이전/다음은 회색만이 아니라 실제로 비활성(TalkBack '사용 중지됨')
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (!enabled) pal().line else tint ?: pal().ink, modifier = Modifier.size(24.dp))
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
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp)
                    .semantics { heading() },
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
fun SectionLabel(text: String, modifier: Modifier = Modifier) = ListHeader(text, modifier)

/** 선택 칩(모서리 10). 선택되면 옅은 초록 면 + 초록 테두리·글자, 아니면 회색 면. [color]를 주면 그 색 점을 앞에 찍는다(가족 고르기). */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null, single: Boolean = false) {
    val p = pal()
    val s = look()
    val shape = Look.chipShape(s)
    Row(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(if (selected) p.accentSoft else if (s == AppStyle.OUTLINED) p.surface else p.paper2)
            .border(1.dp, if (selected) p.accent else if (s == AppStyle.OUTLINED) p.rule else Color.Transparent, shape)
            // (round2) 여러 개 고르기는 체크(toggleable), 하나만 고르기는 라디오(selectable)로 읽힌다
            .then(
                if (single) Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                else Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (color != null) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) p.onSelected else p.ink2)
    }
}

/**
 * (v0.8) X로 지울 수 있는 칩(약 이름 빠른 선택). 이름 부분을 누르면 고르고, 오른쪽 X를 누르면 [onRemove].
 * X는 따로 48dp 높이의 누름 영역이라 큰 글자에서도 잘못 누르기 어렵다. 모양·색은 [Chip]과 같은 스타일 토큰을 쓴다.
 */
@Composable
fun RemovableChip(
    text: String, selected: Boolean, onClick: (() -> Unit)?, onRemove: () -> Unit, modifier: Modifier = Modifier,
    removeLabel: String = "$text 목록에서 빼기",
) {
    val p = pal()
    val s = look()
    val shape = Look.chipShape(s)
    Row(
        modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(if (selected) p.accentSoft else if (s == AppStyle.OUTLINED) p.surface else p.paper2)
            .border(1.dp, if (selected) p.accent else if (s == AppStyle.OUTLINED) p.rule else Color.Transparent, shape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .defaultMinSize(minHeight = 48.dp)
                // (round2) 누를 수 없는 본문(직접 정한 시각)은 체크 상자로 읽히지 않게 그냥 글
                .then(if (onClick != null) Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() }) else Modifier)
                .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) p.onSelected else p.ink2)
        }
        // (round2) X는 48×48dp를 따로 차지하고 본문과 4dp 띄운다
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier
                .size(48.dp)
                .clickable(role = Role.Button, onClick = onRemove)
                .semantics { contentDescription = removeLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Close, null, tint = if (selected) p.onSelected else p.ink3, modifier = Modifier.size(16.dp))
        }
    }
}

/** (v0.8) 화면 안 '실행 취소' 안내 — 앱 스낵바와 같은 모양(진한 면 + 밝은 글자). */
@Composable
fun UndoBar(message: String, onUndo: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val p = pal()
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Look.cardRadius(look()).coerceAtLeast(8.dp)))
            .background(p.ink)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(message, style = MaterialTheme.typography.bodyMedium, color = p.paper, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        Text(
            "되돌리기", style = MaterialTheme.typography.labelLarge, color = p.paper, fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onUndo)
                .defaultMinSize(minHeight = 44.dp)
                .padding(horizontal = 10.dp, vertical = 12.dp),
        )
        Box(
            Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClose)
                .semantics { contentDescription = "안내 닫기" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Close, null, tint = p.paper, modifier = Modifier.size(16.dp))
        }
    }
}

/** 스위치 줄 (v0.9): 줄 전체가 하나의 스위치(TalkBack 한 번에 읽음), 최소 64dp */
@Composable
fun SwitchRow(title: String, desc: String?, checked: Boolean, onChange: (Boolean) -> Unit, hPad: Dp = ScreenPad) {
    val p = pal()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = hPad, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (desc != null) {
                Spacer(Modifier.height(2.dp))
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = p.ink3)
            }
        }
        Spacer(Modifier.width(Space.m))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = p.accent, checkedThumbColor = p.face, checkedBorderColor = p.accent,
                uncheckedTrackColor = p.paper3, uncheckedBorderColor = p.line, uncheckedThumbColor = p.face,
            ),
        )
    }
}

/** 시각 고르기 (v0.9: 가운데 대화상자 → 바텀시트, 아래 '닫기 / 저장' 버튼) */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickDialog(initialMinute: Int, title: String, onDismiss: () -> Unit, sub: String? = null, confirm: String = "저장", onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialMinute / 60, initialMinute % 60, is24Hour = is24h())
    AppBottomSheet(
        onDismiss = onDismiss, title = title, sub = sub,
        actions = { sheet ->
            SheetActions {
                AppButton("닫기", { sheet.close() }, Modifier.weight(1f), kind = BtnKind.SECONDARY)
                AppButton(confirm, { sheet.close { onPick(state.hour * 60 + state.minute) } }, Modifier.weight(2f))
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Space.xxl), contentAlignment = Alignment.Center) {
            AppTimePicker(state)
        }
    }
}

/** 앱 색으로 칠한 M3 시계 고르기 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTimePicker(state: androidx.compose.material3.TimePickerState) {
    val p = pal()
    // (round2) 다이얼이 어려우면 숫자로 바로 입력. 기기가 24시간제면 24시간, 아니면 오전/오후.
    var typing by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Segmented(listOf("시계로 고르기", "숫자로 입력"), if (typing) 1 else 0, { typing = it == 1 })
        Spacer(Modifier.height(Space.l))
        if (typing) {
            androidx.compose.material3.TimeInput(state = state)
        } else {
            TimePicker(state = state, colors = appTimeColors())
        }
    }
}

/** 기기 설정의 24시간제 */
@Composable
fun is24h(): Boolean = android.text.format.DateFormat.is24HourFormat(androidx.compose.ui.platform.LocalContext.current)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun appTimeColors(): androidx.compose.material3.TimePickerColors {
    val p = pal()
    return TimePickerDefaults.colors(
            clockDialColor = p.paper2,
            selectorColor = p.accent,
            clockDialSelectedContentColor = p.onAccent,
            containerColor = p.surface,
            timeSelectorSelectedContainerColor = p.accentSoft,
            timeSelectorSelectedContentColor = p.onSelected,
            periodSelectorSelectedContainerColor = p.accentSoft,
            periodSelectorSelectedContentColor = p.onSelected,
            periodSelectorBorderColor = p.outline,
        )
}

/** 확인 대화상자 (v0.9: [AppDialog]). 되돌릴 수 없는 동작에만. */
@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit, danger: Boolean = true) =
    AppDialog(title, body, confirm, onDismiss, onConfirm, danger = danger)

/**
 * 앱 공통 대화상자 (v0.7). M3 AlertDialog와 같지만, 대화상자 창 안에서도 앱 글자 크기가 그대로 적용되게
 * 각 칸을 [AppWindowContent]로 감싼다. 바탕색·모서리도 앱 기본값으로 맞춘다.
 */
@Composable
fun AppAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    containerColor: Color = pal().surface,
    shape: Shape = Look.dialogShape(look()),
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = { AppWindowContent(confirmButton) },
        dismissButton = dismissButton?.let { b -> { AppWindowContent(b) } },
        title = title?.let { t -> { AppWindowContent(t) } },
        text = text?.let { t -> { AppWindowContent(t) } },
        containerColor = containerColor,
        shape = shape,
    )
}
