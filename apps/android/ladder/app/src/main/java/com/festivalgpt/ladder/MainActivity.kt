package com.festivalgpt.ladder

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.runtime.Composable

class MainActivity : ComponentActivity() {
    private val vm: LadderViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LadderTheme { App(vm) }
        }
    }
}

@Composable
fun App(vm: LadderViewModel) {
    AnimatedContent(targetState = vm.ladder != null, label = "screen") { playing ->
        if (playing) {
            BackHandler { vm.backToEdit() }
            LadderScreen(vm)
        } else {
            SetupScreen(vm)
        }
    }
}
