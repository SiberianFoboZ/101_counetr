package com.counter.game.ui.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import com.counter.game.AppContainer
import com.counter.game.data.entity.GameStatus
import com.counter.game.ui.common.ConfirmDialog
import com.counter.game.ui.common.WinnerDialog
import com.counter.game.ui.viewModelFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val KEY_SAVED_ROUND = "saved_round_number"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    container: AppContainer,
    gameId: Long,
    onBack: () -> Unit,
    onRound: (Long) -> Unit,
    onHistory: (Long) -> Unit,
    onNewGame: (Long) -> Unit,
    navBackStackEntry: NavBackStackEntry? = null,
) {
    val vm: GameViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()
    var winnerDismissed by rememberSaveable(gameId) { mutableStateOf(false) }
    var restartDialogShown by rememberSaveable { mutableStateOf(false) }
    var finishDialogShown by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val isFinished = state.game?.status == GameStatus.FINISHED.name
    val colors = MaterialTheme.colorScheme
    val round = state.players.firstOrNull()?.roundNumber ?: 0
    val remaining = state.players.count { it.totalScore <= state.threshold }

    LaunchedEffect(gameId) { vm.load(gameId) }

    // Новая игра с тем же набором игроков: VM создала её и отдала id — уходим на этот экран.
    LaunchedEffect(state.newGameId) {
        state.newGameId?.let { id ->
            onNewGame(id)
            vm.consumeNewGameId()
        }
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.consumeError()
        }
    }

    // Навигация и Room могут доставить результат в разном порядке.
    val handle = navBackStackEntry?.savedStateHandle
    val pending = handle?.getStateFlow<Int?>(KEY_SAVED_ROUND, null)?.collectAsState()?.value
    val play = pending != null && pending == round
    val progress = remember(gameId, round, play) { Animatable(if (play) 0f else 1f) }
    val scope = rememberCoroutineScope()
    // При уходе в историю во время анимации не проигрываем её заново.
    DisposableEffect(handle, pending) {
        onDispose {
            if (pending != null && handle?.get<Int>(KEY_SAVED_ROUND) == pending) {
                handle.set<Int?>(KEY_SAVED_ROUND, null)
            }
        }
    }
    LaunchedEffect(gameId, pending, round) {
        if (!play) return@LaunchedEffect
        delay(220)
        progress.animateTo(1f, tween(850))
        handle?.set<Int?>(KEY_SAVED_ROUND, null)
        if (!isFinished) scope.launch { snackbarHostState.showSnackbar("Раунд $round сохранён") }
    }

    val leaveGame = { vm.pauseAndLeave(gameId, onBack) }
    BackHandler(onBack = leaveGame)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Игра №$gameId  ·  Лимит ${state.threshold}", style = MaterialTheme.typography.labelMedium)
                        Text("Общий счёт")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = leaveGame, modifier = Modifier.size(56.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "В меню", Modifier.size(28.dp))
                    }
                },
                actions = {
                    if (!isFinished) {
                        TextButton(
                            enabled = state.game != null,
                            onClick = { finishDialogShown = true },
                            modifier = Modifier.heightIn(min = 52.dp),
                        ) { Text("Завершить") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Surface(shadowElevation = 4.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = { onHistory(gameId) },
                        modifier = Modifier.heightIn(min = 56.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                    ) {
                        Icon(Icons.Default.History, null)
                        Text("История", Modifier.padding(start = 6.dp))
                    }
                    Button(
                        onClick = { if (isFinished) restartDialogShown = true else onRound(gameId) },
                        enabled = state.game != null && !state.isRestarting,
                        modifier = Modifier.weight(1f).heightIn(min = 56.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        if (!isFinished) Icon(Icons.Default.Add, null)
                        Text(when {
                            state.isRestarting -> "Создаём игру…"
                            isFinished -> "Сыграть ещё"
                            else -> "Новый раунд"
                        })
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (round == 0) "Начало игры" else "Раунд $round",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        if (isFinished) "Игра завершена" else "В игре $remaining из ${state.players.size}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(state.players, key = { it.id }) { player ->
                ScoreCard(
                    player = player,
                    threshold = state.threshold,
                    winner = player.playerId == state.game?.winnerPlayerId,
                    progress = progress.value,
                )
            }
        }
    }

    if (!winnerDismissed && pending == null) {
        state.winnerName?.let { WinnerDialog(it) { winnerDismissed = true } }
    }
    if (finishDialogShown) {
        ConfirmDialog(
            title = "Завершить игру?",
            text = "Счёт останется в истории. Чтобы продолжить позже, вернитесь в меню стрелкой назад.",
            confirmLabel = "Завершить",
            dismissLabel = "Отмена",
            onConfirm = {
                finishDialogShown = false
                vm.finishGame(onBack)
            },
            onDismiss = { finishDialogShown = false },
        )
    }

    if (restartDialogShown) {
        ConfirmDialog(
            title = "Новая игра",
            text = "Создать новую игру с этими же игроками? Очки и раунды начнутся с нуля.",
            confirmLabel = "Создать",
            dismissLabel = "Отмена",
            onConfirm = {
                restartDialogShown = false
                vm.restartWithSamePlayers()
            },
            onDismiss = { restartDialogShown = false },
        )
    }
}
