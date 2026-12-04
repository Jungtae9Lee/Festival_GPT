package com.festivalgpt.lunchroulette

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import kotlinx.coroutines.launch
import kotlin.random.Random

private val SpinEasing = CubicBezierEasing(0.12f, 0.75f, 0.2f, 1f)
private const val SPIN_MILLIS = 4600

private fun Float.mod360(): Float = ((this % 360f) + 360f) % 360f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LunchRouletteScreen(vm: MenuViewModel = viewModel()) {
    val loaded by vm.menus.collectAsStateWithLifecycle()
    val menus = loaded ?: emptyList()

    val rotation = remember { Animatable(0f) }
    var spinning by remember { mutableStateOf(false) }
    var result by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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
        val target = Random.nextInt(snapshot.size)
        // 조각 경계에 걸리지 않도록 조각 안쪽 15~85% 지점에 멈춘다.
        val within = 0.15f + Random.nextFloat() * 0.7f
        val desired = (-(target + within) * sweep).mod360()
        val current = rotation.value
        val end = current - current.mod360() + 360f * Random.nextInt(5, 8) + desired
        spinning = true
        result = null
        scope.launch {
            try {
                rotation.animateTo(end, tween(SPIN_MILLIS, easing = SpinEasing))
                rotation.snapTo(end.mod360())
                result = snapshot[target]
            } finally {
                spinning = false
            }
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("오늘 뭐 먹지", fontWeight = FontWeight.Bold) },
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
                        RouletteWheel(menus, { rotation.value }, Modifier.fillMaxHeight().padding(vertical = 8.dp))
                    }
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        ResultCard(result, spinning, menus.size)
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
                    RouletteWheel(menus, { rotation.value }, Modifier.widthIn(max = 420.dp).fillMaxWidth())
                    ResultCard(result, spinning, menus.size)
                    SpinButton(spinning, result != null, menus.size >= 2, spin)
                    MenuEditor(menus, !spinning && loaded != null, vm)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun ResultCard(result: String?, spinning: Boolean, count: Int) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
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
                    (fadeIn() + scaleIn(initialScale = 0.6f)) togetherWith fadeOut()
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
                    s == "spinning" -> Text("두구두구두구…", style = MaterialTheme.typography.headlineSmall)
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
