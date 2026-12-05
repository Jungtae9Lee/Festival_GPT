package com.festivalgpt.parking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp

/** 자주 쓰는 주차장: 이름 + 쓰는 층(여러 개). */
@Composable
fun LotEditor(lot: FavoriteLot, onChange: (FavoriteLot) -> Unit) {
    val p = Pal
    var name by rememberSaveable { mutableStateOf(lot.name) }
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(12); onChange(lot.copy(name = name)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("이름", style = Type.caption) },
        placeholder = { Text("회사", style = Type.body, color = p.ink3) },
        textStyle = Type.heading.copy(color = p.ink), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = p.ink, unfocusedBorderColor = p.line, cursorColor = p.ink,
            focusedLabelColor = p.ink, unfocusedLabelColor = p.ink3,
            focusedContainerColor = p.surface, unfocusedContainerColor = p.surface,
        ),
    )
    Text("이 주차장에서 쓰는 층을 모두 눌러 주세요", style = Type.caption, color = p.ink2, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
    ParkingLogic.LOT_FLOOR_CHOICES.chunked(5).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { f ->
                val on = f in lot.floors
                KeyCell(f, on, {
                    val next = if (on) lot.floors - f else lot.floors + f
                    onChange(lot.copy(name = name, floors = ParkingLogic.sortFloors(next)))
                }, height = 48.dp, style = Type.heading)
            }
            repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
fun LotDialog(initial: FavoriteLot, onSave: (FavoriteLot) -> Unit, onDismiss: () -> Unit) {
    val p = Pal
    var lot by rememberSaveable(stateSaver = FavoriteLotSaver) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.surface,
        title = { Text("자주 쓰는 주차장", style = Type.title, color = p.ink) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("고른 층만 입력 화면 맨 위에 크게 보여요. 다른 층도 언제든 고를 수 있어요.", style = Type.body, color = p.ink2, modifier = Modifier.padding(bottom = 12.dp))
                LotEditor(lot) { lot = it }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(lot) }) { Text("저장", style = Type.heading, color = p.ink) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소", style = Type.heading, color = p.ink2) } },
    )
}

private val FavoriteLotSaver = androidx.compose.runtime.saveable.Saver<FavoriteLot, String>(
    save = { it.name.replace("\n", " ") + "\n" + ParkingLogic.encodeFloors(it.floors) },
    restore = { s -> s.split("\n", limit = 2).let { FavoriteLot(it[0], ParkingLogic.decodeFloors(it.getOrNull(1))) } },
)
