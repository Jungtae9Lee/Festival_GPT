package com.festivalgpt.parking

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ParkingApp(vm: ShotViewModel) {
    BackHandler(enabled = vm.screen != Screen.Camera) { vm.back() }
    Box(Modifier.fillMaxSize().background(Pal.bg)) {
        when (val s = vm.screen) {
            Screen.Camera -> CameraScreen(vm)
            Screen.History -> HistoryScreen(vm)
            is Screen.Detail -> DetailScreen(vm, s.takenAt)
        }
    }
}

/** 기록 표: 날짜 · 시간 · 읽은 글자. 최신이 위. 줄을 누르면 사진. */
@Composable
private fun HistoryScreen(vm: ShotViewModel) {
    val p = Pal
    val shots by vm.shots.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Glyph.Back, "카메라로", { vm.back() })
            Text("촬영 기록", style = Type.title, color = p.ink)
            Spacer(Modifier.width(8.dp))
            VersionTag(dark = false)
            Spacer(Modifier.weight(1f))
            OurtButton(onCamera = false)
        }
        Spacer(Modifier.height(8.dp))
        // 표 머리
        Row(Modifier.fillMaxWidth().background(p.surface2).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("날짜", style = Type.label, color = p.ink2, modifier = Modifier.width(DateW))
            Text("시간", style = Type.label, color = p.ink2, modifier = Modifier.width(TimeW))
            Text("읽은 글자", style = Type.label, color = p.ink2, modifier = Modifier.weight(1f))
        }
        if (shots.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(24.dp)) {
                Text("아직 찍은 기록이 없어요", style = Type.heading, color = p.ink)
                Spacer(Modifier.height(4.dp))
                Text("카메라 화면에서 셔터를 누르면 여기에 날짜·시간·읽은 글자가 쌓입니다.", style = Type.body, color = p.ink2)
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(shots, key = { it.takenAt }) { s ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .clickable(role = Role.Button, onClickLabel = "사진 보기") { vm.go(Screen.Detail(s.takenAt)) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        Column(Modifier.width(DateW)) {
                            Text(ShotFormat.dateShort(s.takenAt), style = Type.body, color = p.ink)
                            Text(ShotFormat.weekday(s.takenAt), style = Type.caption, color = p.ink3)
                        }
                        Text(s.time, style = Type.body, color = p.ink, modifier = Modifier.width(TimeW))
                        Box(Modifier.weight(1f)) { ShotText(s, maxLines = 3, big = false) }
                    }
                    Hairline()
                }
            }
        }
    }
}

private val DateW = 104.dp
private val TimeW = 80.dp

/** 기록 하나: 사진 전체, 셔터 시각, 읽은 글자 그대로. */
@Composable
private fun DetailScreen(vm: ShotViewModel, takenAt: Long) {
    val p = Pal
    val shots by vm.shots.collectAsStateWithLifecycle()
    val shot = shots.firstOrNull { it.takenAt == takenAt }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Glyph.Back, "기록으로", { vm.back() })
            Text(shot?.let { "${it.date}  ${it.time}" } ?: "기록", style = Type.heading, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (shot == null) return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            PhotoImage(
                shot.photo,
                Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(16.dp)),
                maxSide = 1600, contentScale = ContentScale.Fit,
            )
            SectionLabel("읽은 글자 (사진에서 읽은 그대로)")
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface).padding(16.dp)) {
                ShotText(shot, maxLines = Int.MAX_VALUE, big = true)
            }
            if (shot.status != Shot.Status.Read && shot.status != Shot.Status.Reading) {
                Spacer(Modifier.height(8.dp))
                Text("숫자를 짐작해 채우지 않았어요. 사진에서 직접 확인하세요.", style = Type.caption, color = p.ink3)
            }
            Spacer(Modifier.height(24.dp))
            BigButton("이 기록 지우기", onClick = { confirm = true }, kind = ButtonKind.Danger, leading = Glyph.Trash, modifier = Modifier.fillMaxWidth())
        }
        if (confirm) {
            ConfirmDialog("이 기록을 지울까요?", "사진과 읽은 글자가 함께 지워집니다.", "지우기", onConfirm = { vm.delete(shot) }, onDismiss = { confirm = false })
        }
    }
}

/**
 * 읽은 글자. 읽었으면 그대로, 못 읽었으면 글자로 오해하지 않도록 기울임 없이
 * 색 점 + "글자를 못 읽었어요"/"글자 인식 실패"로 분명히 쓴다.
 */
@Composable
fun ShotText(shot: Shot, maxLines: Int, big: Boolean) {
    val p = Pal
    val notRead = ShotFormat.notRead(shot.status)
    if (notRead == null) {
        Text(
            shot.text, style = if (big) Type.heading else Type.body, color = p.ink,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val c = if (shot.status == Shot.Status.Reading) p.ink3 else p.danger
            Dot(c)
            Spacer(Modifier.width(6.dp))
            Text(notRead, style = if (big) Type.heading else Type.body, color = c)
        }
    }
}
