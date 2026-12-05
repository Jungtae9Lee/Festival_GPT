package com.festivalgpt.lunchroulette

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import android.view.HapticFeedbackConstants
import kotlin.random.Random

private fun Float.mod360(): Float = ((this % 360f) + 360f) % 360f

/** 원판이 [angle]만큼 시계 방향으로 돌았을 때 12시 바늘이 가리키는 조각 번호. */
private fun pointerIndex(angle: Float, count: Int): Int =
    ((-angle).mod360() / (360f / count)).toInt().coerceIn(0, count - 1)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LunchRouletteScreen(vm: MenuViewModel = viewModel()) {
    val loaded by vm.menus.collectAsStateWithLifecycle()
    val menus = loaded ?: emptyList()

    // 화면이 다시 만들어져도(설정 변경·프로세스 복원) 원판 각도와 진행 중이던 결과를 잃지 않도록 저장한다.
    var restAngle by rememberSaveable { mutableFloatStateOf(0f) }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingEnd by rememberSaveable { mutableFloatStateOf(0f) }
    // 회전 관련 값은 Animatable 대신 일반 상태로 두고 프레임 시간으로 직접 갱신한다(시스템 애니메이션 배율 무시).
    var rotation by remember { mutableFloatStateOf(restAngle) }
    var pointerKick by remember { mutableFloatStateOf(0f) }
    var wheelScale by remember { mutableFloatStateOf(1f) }
    var winnerGlow by remember { mutableFloatStateOf(0f) }
    var spinning by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf<String?>(null) }
    var passing by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    // 회전 도중 화면이 새로 만들어졌다면 애니메이션은 건너뛰고 이미 정해진 결과로 바로 정착한다.
    LaunchedEffect(Unit) {
        val p = pending
        if (p != null && !spinning) {
            rotation = pendingEnd.mod360()
            restAngle = rotation
            result = p
            pending = null
            winnerGlow = 1f
        } else if (result != null) {
            winnerGlow = 1f
        }
    }

    // 메뉴 구성이 바뀌면 지난 결과는 원판과 맞지 않으므로 지운다(최초 로딩은 제외).
    var lastMenus by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(loaded) {
        val prev = lastMenus
        if (prev != null && loaded != null && prev != loaded && !spinning) result = null
        if (loaded != null) lastMenus = loaded
    }

    val spin: () -> Unit = spin@{
        if (spinning || menus.size < 2) return@spin
        val snapshot = menus
        val sweep = 360f / snapshot.size
        // 결과를 먼저 정하고, 바늘(12시)이 그 조각 안쪽에 오도록 회전 각도를 역산한다.
        val target = Random.nextInt(snapshot.size)
        val within = SpinConfig.STOP_MIN_WITHIN +
            Random.nextFloat() * (SpinConfig.STOP_MAX_WITHIN - SpinConfig.STOP_MIN_WITHIN)
        val desired = (-(target + within) * sweep).mod360()
        val current = rotation
        val turns = Random.nextInt(SpinConfig.MIN_TURNS, SpinConfig.MAX_TURNS)
        val end = current - current.mod360() + 360f * turns + desired
        spinning = true
        result = null
        pending = snapshot[target]
        pendingEnd = end
        scope.launch {
            try {
                winnerGlow = 0f
                var lastIndex = pointerIndex(current, snapshot.size)
                var lastTick = 0L
                passing = snapshot[lastIndex]
                var kickJob: Job? = null
                val easing = SpinEasing()
                val distance = end - current
                // 시스템 애니메이션 배율(0·0.5 등)에 영향받지 않도록 프레임 시간으로 직접 진행한다.
                runFrameAnimation(SpinConfig.DURATION_MS) { t ->
                    val value = current + distance * easing.transform(t)
                    rotation = value
                    val idx = pointerIndex(value, snapshot.size)
                    if (idx != lastIndex) {
                        lastIndex = idx
                        passing = snapshot[idx]
                        // 칸이 바늘을 지나갈 때: 바늘 튕김 + 가벼운 진동(너무 촘촘하면 생략).
                        kickJob?.cancel()
                        kickJob = scope.launch {
                            runFrameAnimation(SpinConfig.POINTER_SETTLE_MS) { k ->
                                pointerKick = -SpinConfig.POINTER_KICK_DEGREES * dampedWave(k)
                            }
                            pointerKick = 0f
                        }
                        val now = System.currentTimeMillis()
                        if (SpinConfig.HAPTIC_TICKS && now - lastTick >= SpinConfig.TICK_MIN_INTERVAL_MS) {
                            lastTick = now
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    }
                }
                rotation = end.mod360()
                restAngle = rotation
                result = snapshot[target]
                pending = null
                // 결과 순간 강조: 묵직한 진동 + 원판 펄스 + 당첨 조각 빛내기.
                view.performHapticFeedback(
                    if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM
                    else HapticFeedbackConstants.LONG_PRESS,
                )
                launch {
                    runFrameAnimation(SpinConfig.WINNER_GLOW_MS) { g -> winnerGlow = FastOutSlowInEasing.transform(g) }
                }
                val peak = SpinConfig.RESULT_PULSE_SCALE - 1f
                runFrameAnimation(SpinConfig.RESULT_PULSE_MS) { p ->
                    wheelScale = 1f + peak * FastOutSlowInEasing.transform(p)
                }
                runFrameAnimation(SpinConfig.RESULT_SETTLE_MS) { p ->
                    wheelScale = 1f + peak * dampedWave(p, cycles = 1.2f, decay = 4f)
                }
                wheelScale = 1f
            } finally {
                spinning = false
                passing = null
                restAngle = rotation
            }
        }
    }
    val wheelState = WheelVisuals(
        rotation = { rotation },
        pointerKick = { pointerKick },
        scale = { wheelScale },
        winnerIndex = result?.let { menus.indexOf(it) }?.takeIf { it >= 0 } ?: -1,
        winnerGlow = { winnerGlow },
        spinning = spinning,
    )

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("오늘 뭐 먹지", fontWeight = FontWeight.Bold) },
                actions = { VersionLabel() },
            )
        },
    ) { padding ->
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            val landscape = maxWidth > maxHeight && maxWidth >= 560.dp
            if (landscape) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.fillMaxHeight().weight(1f), contentAlignment = Alignment.Center) {
                        RouletteWheel(menus, wheelState, Modifier.fillMaxHeight().padding(vertical = 8.dp))
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ResultCard(result, spinning, passing, menus.size)
                        SpinButton(spinning, result != null, menus.size >= 2, spin)
                        MenuEditor(menus, !spinning && loaded != null, vm)
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    RouletteWheel(menus, wheelState, Modifier.widthIn(max = 420.dp).fillMaxWidth())
                    ResultCard(result, spinning, passing, menus.size)
                    SpinButton(spinning, result != null, menus.size >= 2, spin)
                    MenuEditor(menus, !spinning && loaded != null, vm)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ResultCard(result: String?, spinning: Boolean, passing: String?, count: Int) {
    // 결과가 나오면 카드 색이 바뀌어 눈에 띄게 한다.
    val container by animateColorAsState(
        if (result != null && !spinning) MaterialTheme.colorScheme.secondaryContainer
        else MaterialTheme.colorScheme.primaryContainer,
        tween(400),
        label = "cardColor",
    )
    val content by animateColorAsState(
        if (result != null && !spinning) MaterialTheme.colorScheme.onSecondaryContainer
        else MaterialTheme.colorScheme.onPrimaryContainer,
        tween(400),
        label = "cardContent",
    )
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(containerColor = container, contentColor = content),
        shape = RoundedCornerShape(24.dp),
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 128.dp).padding(16.dp), contentAlignment = Alignment.Center) {
            val state = when {
                spinning -> "spinning"
                result != null -> "result:$result"
                count < 2 -> "need"
                else -> "idle"
            }
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    if (targetState.startsWith("result:")) {
                        // 결과는 통통 튀며 커지게(오버슈트 스프링).
                        (fadeIn(tween(150)) + scaleIn(spring(dampingRatio = 0.45f, stiffness = 260f), initialScale = 0.4f)) togetherWith
                            fadeOut(tween(100))
                    } else {
                        fadeIn(tween(200)) togetherWith fadeOut(tween(150))
                    }
                },
                label = "result",
            ) { s ->
                when {
                    s.startsWith("result:") -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("오늘은 바로!", style = MaterialTheme.typography.titleMedium)
                        Text(
                            s.removePrefix("result:"),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                    s == "spinning" -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("두구두구두구…", style = MaterialTheme.typography.titleMedium)
                        // 바늘이 지금 가리키는 메뉴를 실시간으로 보여 줘 긴장감을 더한다.
                        Text(
                            passing ?: "",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            color = LocalContentColor.current.copy(alpha = 0.6f),
                            maxLines = 1,
                        )
                    }
                    s == "need" -> Text(
                        "메뉴를 2개 이상 넣어야 돌릴 수 있어요",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    else -> Text(
                        "돌려서 오늘 메뉴를 정해 보세요",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SpinButton(spinning: Boolean, hasResult: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled && !spinning,
        modifier = Modifier.fillMaxWidth().height(60.dp),
        shape = RoundedCornerShape(30.dp),
    ) {
        Text(
            when {
                spinning -> "돌아가는 중…"
                hasResult -> "다시 돌리기"
                else -> "돌리기!"
            },
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MenuEditor(menus: List<String>, enabled: Boolean, vm: MenuViewModel) {
    var input by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        error = when (vm.add(input)) {
            AddResult.Ok -> { input = ""; null }
            AddResult.Blank -> "메뉴 이름을 입력해 주세요"
            AddResult.Duplicate -> "이미 있는 메뉴예요"
            AddResult.Full -> "메뉴는 최대 ${MenuRepository.MAX_MENUS}개까지 넣을 수 있어요"
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "메뉴 목록 (${menus.size}/${MenuRepository.MAX_MENUS})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { vm.resetToDefault(); error = null }, enabled = enabled) {
                Text("기본 메뉴로")
            }
        }
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it.replace("\n", "").take(MenuRepository.MAX_NAME_LENGTH)
                    error = null
                },
                modifier = Modifier.weight(1f),
                enabled = enabled,
                singleLine = true,
                label = { Text("새 메뉴") },
                placeholder = { Text("예: 냉면") },
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            FilledTonalButton(
                onClick = { submit() },
                enabled = enabled,
                modifier = Modifier.padding(top = 8.dp).height(56.dp),
            ) { Text("추가") }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            menus.forEachIndexed { i, name ->
                MenuChip(name, segmentColor(i, menus.size), enabled) { vm.remove(name) }
            }
        }
        if (menus.isEmpty()) {
            Text(
                "메뉴가 없어요. 위에서 추가하거나 기본 메뉴로 되돌려 보세요.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MenuChip(
    name: String,
    color: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(color))
            Text(name, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyLarge)
            TextButton(
                onClick = onDelete,
                enabled = enabled,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier
                    .size(48.dp)
                    .semantics { contentDescription = "$name 삭제" },
            ) {
                Text("✕", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** 설치된 앱 버전 표시(예: v0.3). 폰에 예전 버전이 남아 있는지 한눈에 확인하는 용도. */
@Composable
private fun VersionLabel() {
    val context = LocalContext.current
    val name = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
    }
    Text(
        "v${name ?: "?"}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(end = 16.dp),
    )
}
