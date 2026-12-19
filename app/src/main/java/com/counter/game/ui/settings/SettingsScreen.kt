package com.counter.game.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counter.game.AppContainer
import com.counter.game.ui.common.*
import com.counter.game.ui.viewModelFactory
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenRules: () -> Unit,
    onOpenTheme: () -> Unit,
) {
    val vm: SettingsViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = { ScreenHeader("Настройки", onBack) },
        bottomBar = { ActionBar("Сохранить") { vm.save(onBack) } },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Panel {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Новые партии", style = MaterialTheme.typography.titleMedium)
                    QuickClearTextField(
                        value = state.thresholdScore.toString(),
                        onValueChange = { it.toIntOrNull()?.let(vm::updateThreshold) },
                        label = { Text("Лимит проигрыша") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
            }
            MenuAction("Правила подсчёта", Icons.AutoMirrored.Filled.Rule, onClick = onOpenRules)
            Panel {
                Column(Modifier.padding(16.dp)) {
                    Text("Размер шрифта · ${(state.fontScale * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium)
                    Slider(value = state.fontScale, onValueChange = vm::updateFontScale, valueRange = 0.85f..1.5f, steps = 12)
                }
            }
            MenuAction("Тема", Icons.Default.Palette, onClick = onOpenTheme)
        }
    }
}
