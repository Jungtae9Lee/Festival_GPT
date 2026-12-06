package com.festivalgpt.familymeds

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.Instant
import java.time.ZoneId

/**
 * (v0.9.3) 사람별 물·음료: 물은 칩 없이 한 번 눌러 바로 기록.
 * (v0.9.4) 음료는 v0.9.2처럼 마실 때마다 종류를 고른다: '음료 마시기'를 누르면 종류 칩이 펼쳐지고,
 * 칩을 누르면 그 음료로 지금 시각에 기록, 목록에 없으면 직접 적어 추가하면서 바로 기록한다.
 * 둘 다 마신 시각(지금)이 남고 스낵바 '되돌리기'로 취소한다. 의무가 아니라서 진행률·알림에는 넣지 않는다.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DrinkQuickEntry(vm: AppViewModel, member: Member, choices: DrinkChoices, counts: DrinkStats.Counts) {
    var expanded by rememberSaveable(member.id) { mutableStateOf(false) }
    var draft by rememberSaveable(member.id) { mutableStateOf("") }
    val p = pal()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Text(
            "오늘 물 ${counts.water}잔 · 음료 ${counts.other}잔",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { contentDescription = "${member.name} 오늘 물 ${counts.water}잔, 음료 ${counts.other}잔" },
        )
        val water: @Composable (Modifier) -> Unit = { m ->
            AppButton(
                "물 마시기", { vm.recordWater(member) }, m,
                kind = BtnKind.SECONDARY, icon = AppIcons.WaterCup, a11y = "${member.name} 물 한 잔 기록",
            )
        }
        val drink: @Composable (Modifier) -> Unit = { m ->
            AppButton(
                if (expanded) "음료 닫기" else "음료 마시기",
                { expanded = !expanded }, m,
                kind = if (expanded) BtnKind.PRIMARY else BtnKind.SECONDARY, icon = AppIcons.Mug,
                a11y = if (expanded) "${member.name} 음료 종류 닫기" else "${member.name} 음료 종류 골라 기록",
            )
        }
        // 큰 글자에서는 두 버튼을 위아래로
        if (LocalBigText.current) {
            water(Modifier.fillMaxWidth()); drink(Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                water(Modifier.weight(1f)); drink(Modifier.weight(1f))
            }
        }
        if (expanded) {
            Text("어떤 음료를 마셨어요? 누르면 지금 시각으로 기록해요", style = MaterialTheme.typography.bodyMedium, color = p.ink2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                choices.visible.forEach { name ->
                    Chip(name, choices.last == name, {
                        vm.setSettings { it.copy(drinkChoices = it.drinkChoices.choose(name)) }
                        vm.recordDrink(member, name)
                        expanded = false
                    }, modifier = Modifier.semantics { contentDescription = "${member.name} $name 한 잔 기록" })
                }
            }
            OutlinedTextField(
                draft, { draft = it.take(NameChips.MAX_LEN) }, Modifier.fillMaxWidth(),
                label = { Text("직접 적기 (예: 녹차)") }, singleLine = true,
            )
            AppButton("추가하고 기록", {
                val name = NameChips.clean(draft)
                vm.setSettings { it.copy(drinkChoices = it.drinkChoices.choose(name)) }
                vm.recordDrink(member, name)
                draft = ""
                expanded = false
            }, Modifier.fillMaxWidth(), kind = BtnKind.SECONDARY,
                enabled = NameChips.clean(draft).let { it.isNotEmpty() && !Drink.isWaterType(it) },
                a11y = "${member.name} 적은 음료 추가하고 한 잔 기록")
            Text("목록 정리(숨기기·되살리기)는 설정 → 음료 종류 빠른 선택에서 해요", style = MaterialTheme.typography.bodySmall, color = p.ink3)
        }
    }
}

@Composable
private fun DrinkChoiceEditor(vm: AppViewModel, choices: DrinkChoices, onChoose: () -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    choices.visible.forEach { name ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Chip(name, choices.selected == name, {
                vm.setSettings { it.copy(drinkChoices = it.drinkChoices.choose(name)) }
                onChoose()
            }, modifier = Modifier.weight(1f))
            IconAction(AppIcons.Close, "$name 숨기기", {
                vm.setSettings { it.copy(drinkChoices = it.drinkChoices.copy(hidden = it.drinkChoices.hidden + name)) }
            })
        }
    }
    OutlinedTextField(
        draft, { draft = it.take(NameChips.MAX_LEN) }, Modifier.fillMaxWidth(),
        label = { Text("직접 추가할 음료") }, singleLine = true,
    )
    AppButton("음료 추가", {
        val name = draft
        vm.setSettings { it.copy(drinkChoices = it.drinkChoices.choose(name)) }
        draft = ""
        onChoose()
    }, Modifier.fillMaxWidth(), enabled = NameChips.clean(draft).isNotEmpty())
}

@Composable
internal fun DrinkChoicesScreen(vm: AppViewModel, choices: DrinkChoices, onBack: () -> Unit) {
    SettingsSub("음료 종류 빠른 선택", onBack) {
        StyleCard {
            Column(Modifier.padding(Space.l), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                DrinkChoiceEditor(vm, choices) {}
                if (choices.hidden.isNotEmpty()) {
                    Text("숨긴 음료", style = MaterialTheme.typography.titleMedium)
                    choices.hidden.sorted().forEach { name ->
                        AppButton("$name 되살리기", {
                            vm.setSettings { it.copy(drinkChoices = it.drinkChoices.copy(hidden = it.drinkChoices.hidden - name)) }
                        }, Modifier.fillMaxWidth(), kind = BtnKind.SECONDARY)
                    }
                }
            }
        }
    }
}

@Composable
internal fun DrinkHistory(vm: AppViewModel, members: List<Member>, drinks: List<Drink>) {
    Column(Modifier.padding(horizontal = ScreenPad, vertical = Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Text("물 ${drinks.count { it.isWater }}잔 · 음료 ${drinks.count { !it.isWater }}잔", style = MaterialTheme.typography.titleMedium)
        StyleCard {
            drinks.forEachIndexed { index, drink ->
                key(drink.id) {
                    if (index > 0) RowDivider()
                    var editing by rememberSaveable { mutableStateOf(false) }
                    val member = members.firstOrNull { it.id == drink.memberId }?.name ?: "가족"
                    val label = "$member · ${if (drink.isWater) Drink.WATER else drink.type} · ${AppViewModel.clockOf(drink.at)}"
                    Column(Modifier.fillMaxWidth().padding(Space.m), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                        Text(label, style = MaterialTheme.typography.titleMedium)
                        AppButton("시간 수정", { editing = true }, Modifier.fillMaxWidth(),
                            kind = BtnKind.SECONDARY, a11y = "$label 시간 수정")
                        AppButton("기록 취소", { vm.removeDrink(drink) }, Modifier.fillMaxWidth(),
                            kind = BtnKind.SECONDARY, a11y = "$label 기록 취소")
                    }
                    if (editing) {
                        val time = Instant.ofEpochMilli(drink.at).atZone(ZoneId.systemDefault())
                        TimePickDialog(time.hour * 60 + time.minute, if (drink.isWater) "물 마신 시간 수정" else "음료 시간 수정", { editing = false }, sub = label) {
                            editing = false
                            vm.setDrinkTime(drink, it)
                        }
                    }
                }
            }
        }
    }
}
