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
            FamilyMedsTheme(bigText = data?.settings?.bigText == true) {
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

@Composable
private fun BottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    val p = pal()
    Column(
        Modifier
            .fillMaxWidth()
            .background(p.paper)
            .navigationBarsPadding()
    ) {
        Rule()
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            Tab.entries.forEach { t ->
                val sel = t == current
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) { onSelect(t) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (sel) p.accentSoft else p.paper)
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                    ) {
                        Icon(t.icon, null, tint = if (sel) p.accent else p.ink3, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        t.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (sel) p.ink else p.ink3,
                    )
                }
            }
        }
    }
}
