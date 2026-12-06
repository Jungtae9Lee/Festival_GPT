package com.festivalgpt.familymeds

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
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
                        data?.let { App(vm, it) }
                        AppNotices(Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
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

/** 하위 화면 경로. 회전해도 유지되도록 문자열로 저장한다. "member:<id|new>" / "med:<memberId>:<medId|new>" */
@Composable
fun App(vm: AppViewModel, data: AppData) {
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var route by rememberSaveable { mutableStateOf<String?>(null) }
    var memberPage by rememberSaveable { mutableStateOf<String?>(null) }

    val r = route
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
                onSaved = { saved, isNew -> route = null; if (isNew) memberPage = saved },
                onDeleted = { route = null; memberPage = null },
            )
        }
        memberPage != null && tab == Tab.FAMILY && data.members.any { it.id == memberPage } -> {
            BackHandler { memberPage = null }
            MemberPage(
                vm = vm, data = data, memberId = memberPage!!,
                onBack = { memberPage = null },
                onEditMember = { route = "member:$it" },
                onEditMed = { m, med -> route = "med:$m:${med ?: "new"}" },
            )
        }
        else -> {
            if (tab != Tab.TODAY) BackHandler { tab = Tab.TODAY }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f)) {
                    when (tab) {
                        Tab.TODAY -> TodayScreen(
                            vm, data,
                            onAddFamily = { tab = Tab.FAMILY; route = "member:new" },
                            onOpenSettings = { tab = Tab.SETTINGS },
                        )
                        Tab.HISTORY -> HistoryScreen(vm, data)
                        Tab.FAMILY -> FamilyScreen(
                            vm, data,
                            onOpenMember = { memberPage = it },
                            onAddMember = { route = "member:new" },
                        )
                        Tab.SETTINGS -> SettingsScreen(vm, data)
                    }
                }
                BottomBar(tab) { tab = it; memberPage = null }
            }
        }
    }
}

/**
 * 앱 안 짧은 안내(스낵바, v0.7). 시스템 Toast는 앱 글꼴·글자 크기를 따르지 않아 바꿨다.
 * 아래 탭 위에 떠서 4초 뒤 사라진다. TalkBack은 내용을 바로 읽는다(liveRegion).
 */
@Composable
private fun AppNotices(modifier: Modifier = Modifier) {
    val p = pal()
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        Cloud.notices.collect { m ->
            msg = m
        }
    }
    LaunchedEffect(msg) {
        if (msg != null) {
            kotlinx.coroutines.delay(4000)
            msg = null
        }
    }
    val m = msg ?: return
    Row(
        modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Look.cardRadius(look()).coerceAtLeast(8.dp)))
            .background(p.ink)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(m, style = MaterialTheme.typography.bodyMedium, color = p.paper, modifier = Modifier.weight(1f))
        Text(
            "닫기", style = MaterialTheme.typography.labelLarge, color = p.paper,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { msg = null }
                .padding(horizontal = 8.dp, vertical = 8.dp),
        )
    }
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
