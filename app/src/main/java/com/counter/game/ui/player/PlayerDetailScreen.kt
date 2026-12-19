package com.counter.game.ui.player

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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counter.game.AppContainer
import com.counter.game.data.entity.GameStatus
import com.counter.game.ui.common.*

@Composable
fun PlayerDetailScreen(
    container: AppContainer,
    playerId: Long,
    onBack: () -> Unit,
) {
    val factory = remember(playerId) {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                PlayerDetailViewModel(container, playerId) as T
        }
    }
    val vm: PlayerDetailViewModel = viewModel(factory = factory, key = "player_detail_$playerId")
    val state by vm.state.collectAsState()

    Scaffold(topBar = { ScreenHeader(state.playerName.ifBlank { "Игрок" }, onBack, "Статистика") }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.games == 0) {
                EmptyListMessage(Icons.Default.History, "У игрока пока нет партий")
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Panel {
                            Row(
                                Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                listOf("Игр" to state.games, "Побед" to state.wins).forEach { (label, count) ->
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(count.toString(), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                                        Text(label, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                    items(state.history, key = { it.gameId }) { game -> GameHistoryCard(game) }
                }
            }
        }
    }
}

@Composable
private fun GameHistoryCard(game: PlayerGameHistory) {
    val status = when {
        game.isWin -> "Победа"
        game.status == GameStatus.PAUSED.name -> "На паузе"
        game.status != GameStatus.FINISHED.name -> "В игре"
        game.winnerName == null -> "Завершена"
        else -> "Проигрыш"
    }
    Panel {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (game.isWin) Icon(Icons.Default.EmojiEvents, "Победа")
                Column(Modifier.weight(1f)) {
                    Text("Игра №${game.gameId}", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text(status, style = MaterialTheme.typography.bodyMedium)
                }
                Text(game.totalDelta.toString(), fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
            HorizontalDivider()
            if (game.rounds.isEmpty()) Text("Нет раундов")
            game.rounds.forEach { round ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Раунд ${round.roundNumber}", Modifier.weight(1f))
                    ScoreChange(round.delta)
                }
            }
        }
    }
}
