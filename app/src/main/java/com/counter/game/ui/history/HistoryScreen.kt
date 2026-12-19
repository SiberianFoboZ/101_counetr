package com.counter.game.ui.history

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

private val CardLabels: Map<String, String> = mapOf(
    "6" to "6", "7" to "7", "8" to "8", "9" to "9", "10" to "10",
    "J" to "Валет", "A" to "Туз",
    "Q_hearts" to "Д♥", "Q_diamonds" to "Д♦", "Q_clubs" to "Д♣", "Q_spades" to "Д♠",
    "K_hearts" to "К♥", "K_diamonds" to "К♦", "K_clubs" to "К♣", "K_spades" to "К♠",
)

@Composable
fun HistoryScreen(
    container: AppContainer,
    gameId: Long,
    onBack: () -> Unit,
) {
    val vm: HistoryViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()

    LaunchedEffect(gameId) { vm.load(gameId) }

    Scaffold(topBar = { ScreenHeader("История раундов", onBack, "Игра №$gameId") }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            if (state.rounds.isEmpty()) {
                EmptyListMessage(Icons.Default.History, "Пока нет сыгранных раундов")
            } else {
                LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(state.rounds, key = { it.roundId }) { round ->
                        Panel {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Раунд ${round.roundNumber}", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                HorizontalDivider()
                                round.entries.forEach { entry ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(entry.playerName, fontWeight = FontWeight.Medium)
                                            if (entry.cards.isNotEmpty()) {
                                                Text(formatCards(entry.cards), style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                        if (entry.isWinner) Icon(Icons.Default.EmojiEvents, "Победитель раунда")
                                        ScoreChange(entry.delta)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Panel {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Общий счёт", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                                HorizontalDivider()
                                state.players.forEach { p ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(p.displayName, Modifier.weight(1f))
                                        Text(p.totalScore.toString(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCards(cards: Map<String, Int>): String {
    if (cards.isEmpty()) return ""
    return cards.entries
        .sortedBy { it.key }
        .joinToString(", ") { (code, count) ->
            val label = CardLabels[code] ?: code
            if (count == 1) label else "$label × $count"
        }
}