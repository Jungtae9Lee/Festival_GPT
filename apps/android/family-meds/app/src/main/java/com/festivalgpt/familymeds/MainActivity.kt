package com.festivalgpt.familymeds

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Reminders.ensureChannel(this)
        setContent {
            val data by vm.data.collectAsStateWithLifecycle()
            FamilyMedsTheme(
                font = data?.settings?.font ?: AppFont.PRETENDARD,
                textSize = data?.settings?.textSize ?: TextSize.NORMAL,
                look = data?.settings?.style ?: AppStyle.ROUNDED,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(pal().paper),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // 가로 화면·태블릿에서는 가운데 폭을 제한해 읽기 쉽게
                    Box(
                        Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxSize()
                    ) {
                        val d = data
                        val readError by vm.readError.collectAsStateWithLifecycle()
                        when {
                            d != null -> App(vm, d)
                            readError -> Box(Modifier.fillMaxSize().statusBarsPadding(), contentAlignment = Alignment.Center) {
                                EmptyState(
                                    AppIcons.Info, "기록을 읽지 못했어요",
                                    "휴대폰 저장 공간에 문제가 있을 수 있어요. 기록은 지우지 않았어요.",
                                    action = "다시 읽기", onAction = { vm.retryRead() },
                                )
                            }
                            else -> TodaySkeleton()
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ReduceMotion.refresh(this)
        vm.refreshToday()
        vm.rescheduleNow()
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    TODAY("오늘", AppIcons.Pill),
    HISTORY("기록", AppIcons.Calendar),
    FAMILY("가족", AppIcons.People),
    SETTINGS("설정", AppIcons.Sliders),
}

/**
 * 하위 화면 경로. 회전해도 유지되도록 문자열로 저장한다.
 * "member:<id|new>" / "med:<memberId>:<medId|new>" / "share:start" / "share:join" / "set:display|style|names|about"
 */
@Composable
fun App(vm: AppViewModel, data: AppData) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    var memberPage by rememberSaveable { mutableStateOf<String?>(null) }
    var askWho by rememberSaveable { mutableStateOf(false) }
    // (round3 P2-1) 참여 직후: 가족 기록을 다 받은 뒤에야 '함께 보기 시작' 안내와 '누구 것인가요?'를 띄운다
    var joinedPending by rememberSaveable { mutableStateOf(false) }
    val famLoaded = data.family?.loaded == true
    LaunchedEffect(joinedPending, famLoaded, data.family?.familyId) {
        if (!joinedPending) return@LaunchedEffect
        if (data.family == null) { joinedPending = false; return@LaunchedEffect }
        if (!famLoaded) return@LaunchedEffect
        joinedPending = false
        if (data.members.isEmpty()) {
            Snack.show("가족과 함께 보기 시작했어요 · 아직 가족 목록이 비어 있어요")
        } else {
            Snack.show("가족과 함께 보기 시작했어요")
            if (data.me == null) askWho = true
        }
    }
    var invite by remember { mutableStateOf<Cloud.Invite?>(null) }
    // 하위 화면에 들어갔다 돌아와도 탭 화면의 스크롤 위치를 기억한다
    val holder = rememberSaveableStateHolder()

    // 가족 공유 알림(동기화 오류·다른 휴대폰에서 바뀜 등)은 앱 스낵바로
    LaunchedEffect(Unit) { Cloud.notices.collect { Snack.show(it) } }
    LaunchedEffect(Unit) {
        StoreHealth.recovered.collect { r ->
            if (r) {
                Snack.show("저장된 기록 파일을 읽지 못해 새로 시작했어요. 읽지 못한 파일은 휴대폰 안에 따로 보관했어요.", millis = 10_000)
                StoreHealth.recovered.value = false
            }
        }
    }

    val r = route
    val welcome = data.members.isEmpty() && data.family == null && tab == Tab.TODAY
    // 화면 단위 열쇠: 바뀔 때마다 들어오는 연출
    val screenKey = r ?: memberPage?.takeIf { tab == Tab.FAMILY }?.let { "page:$it" } ?: if (welcome) "welcome" else "tab:${tab.name}"
    // (round3) 권한을 잃었을 때 상태 줄·불러오기 화면의 '새 초대 코드로 참여' → 참여 화면
    androidx.compose.runtime.CompositionLocalProvider(LocalRejoin provides { memberPage = null; route = "share:join" }) {
    ScreenEnter(screenKey) {
        when {
            r != null && r.startsWith("med:") -> {
                val (_, memberId, medId) = r.split(":", limit = 3)
                BackHandler { route = null }
                MedEditor(
                    vm = vm, data = data, memberId = memberId,
                    medId = medId.takeIf { it != "new" },
                    onClose = { route = null },
                )
            }
            r != null && r.startsWith("member:") -> {
                val id = r.removePrefix("member:")
                BackHandler { route = null }
                MemberEditor(
                    vm = vm, data = data, memberId = id.takeIf { it != "new" },
                    onClose = { route = null },
                    onSaved = { saved, isNew -> route = null; if (isNew) { tab = Tab.FAMILY; memberPage = saved } },
                    onDeleted = { route = null; memberPage = null },
                )
            }
            r == "share:start" -> {
                // (round2) 시스템 뒤로 가기도 화면 위 뒤로 가기와 같게: 처리 중에는 막는다
                BackHandler { if (!vm.busy.value) route = null }
                StartFamilyScreen(vm, data, onBack = { route = null }, onDone = { inv -> route = null; tab = Tab.FAMILY; invite = inv })
            }
            r == "share:join" -> {
                BackHandler { if (!vm.busy.value) route = null }
                JoinFamilyScreen(vm, data, onBack = { route = null }, onJoined = {
                    route = null; tab = Tab.TODAY; memberPage = null
                    joinedPending = true
                })
            }
            r != null && r.startsWith("set:") -> {
                BackHandler { route = null }
                val back = { route = null }
                when (r.removePrefix("set:")) {
                    "display" -> DisplayScreen(vm, data, back)
                    "style" -> StyleScreen(vm, data, back)
                    "names" -> NameListScreen(vm, data, back)
                    "drinkNames" -> DrinkChoicesScreen(vm, data.settings.drinkChoices, back)
                    else -> AboutScreen(vm, data, back)
                }
            }
            memberPage != null && tab == Tab.FAMILY && data.members.any { it.id == memberPage } -> {
                BackHandler { memberPage = null }
                holder.SaveableStateProvider("page:$memberPage") {
                    MemberPage(
                        vm = vm, data = data, memberId = memberPage!!,
                        onBack = { memberPage = null },
                        onEditMember = { route = "member:$it" },
                        onEditMed = { m, med -> route = "med:$m:${med ?: "new"}" },
                    )
                }
            }
            welcome -> {
                Welcome(
                    onAdd = { route = "member:new" },
                    onSample = { vm.loadSample(); Snack.show("예시 가족을 넣었어요") },
                    onJoin = if (vm.cloudAvailable) ({ route = "share:join" }) else null,
                    onTextSize = { route = "set:display" },
                )
            }
            else -> {
                if (tab != Tab.TODAY) BackHandler { tab = Tab.TODAY }
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) { holder.SaveableStateProvider("tab:${tab.name}") {
                        when (tab) {
                            Tab.TODAY -> TodayScreen(
                                vm, data,
                                onAddFamily = { route = "member:new" },
                                onOpenSettings = { tab = Tab.SETTINGS },
                                onOpenFamily = { tab = Tab.FAMILY; memberPage = null },
                                onPickWho = { askWho = true },
                            )
                            Tab.HISTORY -> HistoryScreen(vm, data, onAddMeds = { tab = Tab.FAMILY; memberPage = null })
                            Tab.FAMILY -> FamilyScreen(
                                vm, data,
                                onOpenMember = { memberPage = it },
                                onAddMember = { route = "member:new" },
                                onStartShare = { route = "share:start" },
                                onJoin = { route = "share:join" },
                                onPickWho = { askWho = true },
                                onInvite = { invite = it },
                            )
                            Tab.SETTINGS -> SettingsScreen(vm, data, onOpen = { route = "set:$it" })
                        }
                    } }
                    BottomBar(tab) { t ->
                        if (t == tab && t == Tab.FAMILY) memberPage = null
                        tab = t; memberPage = null
                    }
                }
            }
        }
    }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        SnackHost()
    }

    RetryReportDialog(vm)
    if (askWho && data.family != null) {
        WhoAmIDialog(data, onDismiss = { askWho = false }) { id ->
            vm.setMe(id)
            askWho = false
            data.members.firstOrNull { it.id == id }?.let { Snack.show("이 휴대폰은 ${it.name}${josaEulReul(it.name).let { j -> if (j == "을") "이에요" else "예요" }}") }
        }
    }
    invite?.let { inv -> InviteDialog(inv) { invite = null } }
}

/** 화면이 바뀔 때 살짝 옆에서 밀려 들어오며 나타난다 (프레임 기반 220ms) */
@Composable
private fun ScreenEnter(key: String, content: @Composable () -> Unit) {
    val prog = remember { mutableFloatStateOf(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(key) {
        if (first) { first = false; return@LaunchedEffect }
        motionProgress(220) { prog.floatValue = easeOutCubic(it) }
    }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val v = prog.floatValue
                alpha = 0.4f + 0.6f * v
                translationX = (1f - v) * 24.dp.toPx()
            }
    ) { content() }
}

/**
 * 아래 탭 (v0.7 스타일별): 둥근 카드는 아이콘 뒤 옅은 초록 알약 면 + 굵은 이름,
 * 정돈된 칸은 이름 아래 2dp 밑줄, 또렷한 목록은 진한 알약 면 위 라임 아이콘 + 굵은 이름.
 */
@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val p = pal()
    val s = look()
    Column(
        Modifier
            .fillMaxWidth()
            .snackAnchor()
            .background(if (s == AppStyle.BOLD) p.paper else p.surface)
            .navigationBarsPadding()
    ) {
        Rule()
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            Tab.entries.forEach { t ->
                val sel = t == current
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) { onSelect(t) }
                        .semantics { selected = sel }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val pill = sel && s != AppStyle.OUTLINED
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                when {
                                    !pill -> Color.Transparent
                                    s == AppStyle.BOLD -> p.primary
                                    else -> p.accentSoft
                                }
                            )
                            .padding(horizontal = 18.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            t.icon, null,
                            tint = when {
                                !sel -> p.ink3
                                s == AppStyle.BOLD -> p.onPrimary
                                s == AppStyle.ROUNDED -> p.onSelected
                                else -> p.ink
                            },
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        t.label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal),
                        color = if (sel) p.ink else p.ink3,
                    )
                    if (s == AppStyle.OUTLINED) {
                        Spacer(Modifier.height(3.dp))
                        Box(
                            Modifier
                                .width(28.dp)
                                .height(2.dp)
                                .background(if (sel) p.accent else Color.Transparent)
                        )
                    }
                }
            }
        }
    }
}
