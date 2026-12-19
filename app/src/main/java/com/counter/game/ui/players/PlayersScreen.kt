package com.counter.game.ui.players

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counter.game.AppContainer
import com.counter.game.ui.common.*
import com.counter.game.ui.viewModelFactory

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PlayersScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val vm: PlayersViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()

    Scaffold(
        topBar = { ScreenHeader("Игроки", onBack) },
        bottomBar = { ActionBar("Добавить игрока", icon = Icons.Default.Add, onClick = vm::add) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.items.isEmpty()) {
                EmptyListMessage(Icons.Default.People, "Список игроков пока пуст")
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.items, key = { it.id }) { player ->
                        Panel {
                            Row(
                                Modifier.fillMaxWidth().padding(end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    Modifier.weight(1f).combinedClickable(
                                        onClick = { vm.startRename(player) },
                                        onClickLabel = "Переименовать игрока",
                                        onLongClick = { vm.startRename(player) },
                                    ).heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(player.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                                    Icon(Icons.Default.Edit, null, Modifier.size(22.dp))
                                }
                                IconButton(onClick = { vm.startArchive(player) }, modifier = Modifier.size(56.dp)) {
                                    Icon(Icons.Default.Archive, "Архивировать игрока ${player.name}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.renaming?.let { player ->
        RenameDialog(
            title = "Переименовать игрока",
            initial = player.name,
            onDismiss = vm::cancelRename,
            onConfirm = vm::confirmRename,
        )
    }
    state.archiving?.let { player ->
        ConfirmDialog(
            title = "Архивировать игрока",
            text = "Игрок «${player.name}» будет скрыт из справочника, история игр сохранится.",
            onConfirm = vm::confirmArchive,
            onDismiss = vm::cancelArchive,
        )
    }
}