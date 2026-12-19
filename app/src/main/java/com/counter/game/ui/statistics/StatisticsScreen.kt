package com.counter.game.ui.statistics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import com.counter.game.data.dao.GameWithWinner
import com.counter.game.data.entity.GameStatus
import com.counter.game.ui.common.*
import com.counter.game.ui.viewModelFactory

private enum class StatsTab(val label: String) {
    Games("Игры"),
    Players("Игроки"),
}

@Composable
fun StatisticsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenGame: (Long) -> Unit,
    onOpenPlayer: (Long) -> Unit,
    onResumeGame: (Long) -> Unit,
) {
    val vm: StatisticsViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(StatsTab.Games) }

    Scaffold(topBar = { ScreenHeader("Статистика", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                StatsTab.entries.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = tab == item,
                        onClick = { tab = item },
                        modifier = Modifier.heightIn(min = 52.dp),
                        shape = SegmentedButtonDefaults.itemShape(index, StatsTab.entries.size),
                        colors = SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primary,
                            activeContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) { Text(item.label) }
                }
            }
            when {
                tab == StatsTab.Games && state.games.isEmpty() ->
                    EmptyListMessage(Icons.Default.History, "Здесь появятся ваши партии")
                tab == StatsTab.Players && state.players.isEmpty() ->
                    EmptyListMessage(Icons.Default.People, "Пока нет игроков")
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp, 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (tab == StatsTab.Games) {
                        items(state.games, key = { "game-${it.id}" }) { game ->
                            GameCard(game, onOpenGame, onResumeGame)
                        }
                    } else {
                        items(state.players, key = { "player-${it.playerId}" }) { p ->
                            MenuAction(p.name, Icons.Default.Person, "Побед ${p.wins}  ·  Игр ${p.games}") {
                                onOpenPlayer(p.playerId)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameCard(game: GameWithWinner, onOpen: (Long) -> Unit, onResume: (Long) -> Unit) {
    val paused = game.status == GameStatus.PAUSED.name
    val finished = game.status == GameStatus.FINISHED.name
    val status = when {
        paused -> "На паузе"
        finished -> "Завершена"
        else -> "В игре"
    }
    Panel {
        Row(
            Modifier.fillMaxWidth().clickable(enabled = paused || finished) {
                if (paused) onResume(game.id) else onOpen(game.id)
            }.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(if (paused) Icons.Default.PlayArrow else Icons.Default.History, null, Modifier.size(28.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Игра №${game.id}", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text("$status  ·  Лимит ${game.thresholdScore}", style = MaterialTheme.typography.bodyMedium)
                game.winnerName?.let { Text("Победитель · $it", fontWeight = FontWeight.Medium) }
            }
            if (paused || finished) Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                if (paused) "Продолжить игру" else "Открыть историю",
            )
        }
    }
}
