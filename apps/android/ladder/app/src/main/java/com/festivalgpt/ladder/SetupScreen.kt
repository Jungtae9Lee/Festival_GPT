package com.festivalgpt.ladder

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(vm: LadderViewModel) {
    val colors = playerColors()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    Scaffold(
        topBar = {
            if (!landscape) TopAppBar(title = { Text("사다리 타기", fontWeight = FontWeight.Bold) })
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = if (landscape) 6.dp else 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Button(
                        onClick = { vm.build() },
                        modifier = Modifier
                            .widthIn(max = 480.dp)
                            .fillMaxWidth()
                            .height(if (landscape) 44.dp else 52.dp),
                    ) { Text("사다리 만들기", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                }
            }
        },
    ) { inner ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (landscape) {
                item {
                    Text(
                        "사다리 타기",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(vertical = 4.dp),
                    )
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("참가 인원", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "2~8명 · 결과도 같은 수만큼",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { vm.setCount(vm.count - 1) },
                            enabled = vm.count > LadderViewModel.MIN,
                        ) { Text("−", fontSize = 22.sp) }
                        Text(
                            "${vm.count}명",
                            modifier = Modifier.width(56.dp),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        FilledTonalIconButton(
                            onClick = { vm.setCount(vm.count + 1) },
                            enabled = vm.count < LadderViewModel.MAX,
                        ) { Text("+", fontSize = 22.sp) }
                    }
                }
            }
            item {
                Row(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "이름은 위, 결과는 아래에 놓여요. 비워 두면 예시가 들어가요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        for (i in 0 until vm.count) {
                            vm.names[i] = ""
                            vm.results[i] = ""
                        }
                    }) { Text("지우기") }
                }
            }
            item {
                Row(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Spacer(Modifier.width(28.dp))
                    Text("이름", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    Text("결과", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
                }
            }
            itemsIndexed(vm.names, key = { i, _ -> i }) { i, _ ->
                Row(
                    Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(28.dp)
                            .background(colors[i % colors.size], CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${i + 1}",
                            color = MaterialTheme.colorScheme.surface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                    OutlinedTextField(
                        value = vm.names[i],
                        onValueChange = { vm.names[i] = it.take(10) },
                        placeholder = { Text("참가자 ${i + 1}") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = vm.results[i],
                        onValueChange = { vm.results[i] = it.take(10) },
                        placeholder = { Text(LadderViewModel.defaultResult(i, vm.count)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            imeAction = if (i == vm.count - 1) ImeAction.Done else ImeAction.Next,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
}
