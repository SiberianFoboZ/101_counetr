package com.counter.game.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counter.game.AppContainer
import com.counter.game.ui.common.MenuAction
import com.counter.game.ui.viewModelFactory

@Composable
fun HomeScreen(
    container: AppContainer,
    onContinue: (Long) -> Unit,
    onNewGame: () -> Unit,
    onPlayers: () -> Unit,
    onStatistics: () -> Unit,
    onSettings: () -> Unit,
) {
    val vm: HomeViewModel = viewModel(factory = viewModelFactory(container))
    val paused by vm.pausedGame.collectAsState()
    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            CardFan()
            Text("101 Counter", fontSize = 36.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
            Spacer(Modifier.height(28.dp))
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                paused?.let { game ->
                    MenuAction(
                        "Продолжить игру", Icons.Default.PlayArrow,
                        subtitle = "Игра №${game.id}  ·  Игроков ${game.playerCount}  ·  Раундов ${game.roundNumber}",
                        primary = true,
                    ) { onContinue(game.id) }
                }
                MenuAction("Новая игра", Icons.Default.Add, primary = paused == null, onClick = onNewGame)
                Spacer(Modifier.height(2.dp))
                MenuAction("Игроки", Icons.Default.People, onClick = onPlayers)
                MenuAction("Статистика", Icons.Default.BarChart, onClick = onStatistics)
                MenuAction("Настройки", Icons.Default.Settings, onClick = onSettings)
            }
        }
    }
}

@Composable
private fun CardFan() {
    Box(
        Modifier.fillMaxWidth().height(128.dp).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        listOf(-1 to "♥︎", 1 to "♦︎", 0 to "♠︎").forEach { (position, suit) ->
            val ink = if (position == 0) Color(0xFF172621) else Color(0xFFB51D39)
            Surface(
                modifier = Modifier.offset(x = (position * 53).dp, y = if (position == 0) (-9).dp else 3.dp)
                    .size(70.dp, 96.dp).graphicsLayer { rotationZ = position * 19f },
                color = Color.White,
                contentColor = ink,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFBFCBC5)),
                shadowElevation = 3.dp,
            ) {
                Box(Modifier.padding(horizontal = 7.dp, vertical = 3.dp)) {
                    Text("A", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(suit, Modifier.align(Alignment.Center), fontSize = 32.sp)
                    Text("A", Modifier.align(Alignment.BottomEnd).graphicsLayer { rotationZ = 180f },
                        fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
        }
    }
}
