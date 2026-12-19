package com.counter.game.ui.newgame

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counter.game.AppContainer
import com.counter.game.ui.common.*
import com.counter.game.ui.viewModelFactory

@Composable
fun NewGameScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onGameStarted: (Long) -> Unit,
) {
    val vm: NewGameViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.startedGameId) {
        state.startedGameId?.let { id ->
            onGameStarted(id)
            vm.consumeStartedGame()
        }
    }

    LaunchedEffect(state.infoMessage) {
        state.infoMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.consumeInfo()
        }
    }

    val count = state.selectedIds.size
    Scaffold(
        topBar = { ScreenHeader("Новая игра", onBack, "Выбрано $count из 10") },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            ActionBar(if (state.isStarting) "Создаём игру…" else "Начать игру", count in 2..10 && !state.isStarting,
                Icons.Default.PlayArrow, onClick = vm::start)
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("От 2 до 10 игроков", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = { vm.addPlayer() }, modifier = Modifier.heightIn(min = 52.dp)) {
                    Icon(Icons.Default.Add, null)
                    Text("Добавить")
                }
            }
            state.errorMessage?.let { Text(it, Modifier.padding(16.dp)) }
            if (state.players.isEmpty()) {
                EmptyListMessage(Icons.Default.People, "Добавьте первого игрока")
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp, 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.players, key = { it.id }) { p ->
                        val selected = p.id in state.selectedIds
                        Panel(selected = selected) {
                            Row(
                                Modifier.fillMaxWidth().toggleable(selected, role = Role.Checkbox) { vm.toggle(p.id) }
                                    .heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Checkbox(checked = selected, onCheckedChange = null)
                                Text(p.name, fontSize = 17.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}
