package com.festivalgpt.parking

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val Scrim = Color(0xFF0B0B0C)
private val OnCam = Color(0xFFF5F4F1)
private val OnCam2 = Color(0xFFC9C8C4)

/** 첫 화면: 카메라 미리보기. 셔터를 누를 때만 한 장 찍는다. */
@Composable
fun CameraScreen(vm: ShotViewModel) {
    val ctx = LocalContext.current
    val shots by vm.shots.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(hasCamera(ctx)) }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it; asked = true
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasCamera(ctx) }

    val capture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    var flashKey by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize().background(Scrim)) {
        if (granted) {
            CameraPreview(capture, Modifier.fillMaxSize())
        } else {
            NoPermission(asked, onAsk = { launcher.launch(Manifest.permission.CAMERA) }, onSettings = {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            })
        }

        ShutterFlash(flashKey)

        // 위: 앱 이름·버전, 아우어티 열기
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Scrim.copy(alpha = 0.72f), Color.Transparent)))
                .statusBarsPadding()
                .padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("어디 댔지", style = Type.title, color = OnCam)
                Spacer(Modifier.width(8.dp))
                VersionTag(dark = true)
                Spacer(Modifier.weight(1f))
                OurtButton(onCamera = true)
            }
            Spacer(Modifier.height(6.dp))
            Text("층·자리 표지를 화면에 담고 셔터를 누르세요", style = Type.caption, color = OnCam2)
        }

        // 아래: 결과 카드, 기록·셔터
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Scrim.copy(alpha = 0.8f))))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val latest = vm.latest?.let { t -> shots.firstOrNull { it.takenAt == t } }
            if (latest != null) {
                ResultCard(latest, onOpen = { vm.go(Screen.Detail(latest.takenAt)) }, onClose = vm::dismissLatest)
                Spacer(Modifier.height(16.dp))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    HistoryButton(shots, onClick = { vm.go(Screen.History) })
                }
                Shutter(enabled = granted && !vm.capturing, onClick = {
                    flashKey++
                    vm.shoot(capture)
                })
                Spacer(Modifier.weight(1f))
            }
        }
    }

    vm.message?.let { m ->
        LaunchedEffect(m) {
            Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()
            vm.message = null
        }
    }
}

private fun hasCamera(ctx: android.content.Context) =
    ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

@Composable
private fun CameraPreview(capture: ImageCapture, modifier: Modifier) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val view = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(ctx)
        var provider: ProcessCameraProvider? = null
        future.addListener({
            val p = runCatching { future.get() }.getOrNull() ?: return@addListener
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val selector = if (runCatching { p.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false))
                CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
            runCatching {
                p.unbindAll()
                p.bindToLifecycle(owner, selector, preview, capture)
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { provider?.unbindAll() }
    }
    AndroidView({ view }, modifier.semantics { contentDescription = "카메라 미리보기" })
}

/** 셔터를 누르는 순간 화면이 하얗게 번쩍였다 사라진다(260ms, 프레임 시간 기반). */
@Composable
private fun ShutterFlash(key: Int) {
    if (key == 0) return
    var a by remember(key) { mutableFloatStateOf(0f) }
    LaunchedEffect(key) {
        runFrames(260) { t -> a = 0.85f * (1f - Ease.outCubic(t)) }
        a = 0f
    }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = a }.background(Color.White))
}

@Composable
private fun Shutter(enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    Box(
        Modifier.size(84.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .border(4.dp, OnCam, CircleShape)
            .padding(8.dp)
            .graphicsLayer { val s = if (pressed) 0.88f else 1f; scaleX = s; scaleY = s }
            .clip(CircleShape)
            .background(Pal.accent)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "셔터: 사진 찍기" },
    )
}

@Composable
private fun HistoryButton(shots: List<Shot>, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp))
            .background(Scrim.copy(alpha = 0.55f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val newest = shots.firstOrNull()
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).border(1.5.dp, OnCam.copy(alpha = 0.6f), RoundedCornerShape(10.dp))) {
            if (newest != null) PhotoImage(newest.photo, Modifier.fillMaxSize(), maxSide = 200)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.Clock, OnCam2, size = 20.dp) }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.padding(end = 6.dp)) {
            Text("기록", style = Type.label, color = OnCam)
            Text("${shots.size}장", style = Type.caption, color = OnCam2)
        }
    }
}

/** 방금 찍은 사진에서 읽은 글자. 못 읽었으면 글자 대신 그 사실을 그대로 쓴다. */
@Composable
private fun ResultCard(shot: Shot, onOpen: () -> Unit, onClose: () -> Unit) {
    val p = Pal
    var rise by remember(shot.takenAt) { mutableFloatStateOf(0f) }
    LaunchedEffect(shot.takenAt) { runFrames(320) { rise = Ease.outCubic(it) } }
    Row(
        Modifier.fillMaxWidth()
            .graphicsLayer { alpha = rise; translationY = (1f - rise) * 28.dp.toPx() }
            .clip(RoundedCornerShape(18.dp))
            .background(p.surface)
            .clickable(role = Role.Button, onClickLabel = "사진 보기", onClick = onOpen)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhotoImage(shot.photo, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)), maxSide = 300)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("${shot.date}  ${shot.time}", style = Type.caption, color = p.ink3)
            Spacer(Modifier.height(2.dp))
            ShotText(shot, maxLines = 3, big = true)
            if (shot.status == Shot.Status.Reading) {
                Spacer(Modifier.height(6.dp))
                ReadingBar()
            }
        }
        IconTap(Glyph.Close, "결과 닫기", onClose)
    }
}

/** 읽는 동안 왕복하는 노란 막대(프레임 시간 기반, 애니메이터 배율과 무관). */
@Composable
private fun ReadingBar() {
    val p = Pal
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            phase = (((now - start) / 1_000_000L) % 1200L) / 1200f
        }
    }
    Canvas(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.surface2)) {
        val tri = if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
        val w = size.width * 0.3f
        val x = Ease.inOutCubic(tri) * (size.width - w)
        drawRect(p.accent, topLeft = androidx.compose.ui.geometry.Offset(x, 0f), size = androidx.compose.ui.geometry.Size(w, size.height))
    }
}

@Composable
private fun NoPermission(asked: Boolean, onAsk: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlyphIcon(Glyph.Camera, OnCam, size = 48.dp)
        Spacer(Modifier.height(16.dp))
        Text("카메라 권한이 필요해요", style = Type.title, color = OnCam)
        Spacer(Modifier.height(8.dp))
        Text(
            "표지를 찍어 층·자리 글자를 남기는 앱이에요. 셔터를 누를 때만 찍고, 사진은 이 폰 안에만 둡니다.",
            style = Type.body, color = OnCam2,
        )
        Spacer(Modifier.height(24.dp))
        BigButton(if (asked) "설정에서 허용" else "카메라 허용", onClick = if (asked) onSettings else onAsk, modifier = Modifier.fillMaxWidth())
        if (asked) {
            Spacer(Modifier.height(8.dp))
            BigButton("다시 묻기", onClick = onAsk, kind = ButtonKind.Outline, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** 아우어티 앱을 여는 버튼 하나. 없으면 그렇게만 알린다. */
@Composable
fun OurtButton(onCamera: Boolean) {
    val ctx = LocalContext.current
    val fg = if (onCamera) OnCam else Pal.ink
    Row(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp))
            .background(if (onCamera) Scrim.copy(alpha = 0.55f) else Pal.surface)
            .border(1.dp, if (onCamera) OnCam.copy(alpha = 0.35f) else Pal.line, RoundedCornerShape(22.dp))
            .clickable(role = Role.Button) {
                if (!OurtLauncher.open(ctx)) Toast.makeText(ctx, "아우어티 앱이 설치돼 있지 않아요", Toast.LENGTH_SHORT).show()
            }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("아우어티 열기", style = Type.label, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun VersionTag(dark: Boolean) {
    val ctx = LocalContext.current
    val v = remember { appVersion(ctx) }
    Text(
        v, style = Type.caption, color = if (dark) OnCam2 else Pal.ink3,
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .border(1.dp, if (dark) OnCam2.copy(alpha = 0.5f) else Pal.line, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp),
    )
}
