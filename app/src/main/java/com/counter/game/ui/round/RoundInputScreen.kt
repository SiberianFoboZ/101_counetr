package com.counter.game.ui.round

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.counter.game.AppContainer
import com.counter.game.data.dao.GamePlayerWithScore
import com.counter.game.ui.viewModelFactory
import kotlinx.coroutines.launch

private const val KEY_SAVED_ROUND = "saved_round_number"

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun RoundInputScreen(
    container: AppContainer,
    gameId: Long,
    onSaved: () -> Unit,
    onBack: () -> Unit,
    gameEntry: androidx.navigation.NavBackStackEntry? = null,
) {
    val vm: RoundInputViewModel = viewModel(factory = viewModelFactory(container))
    val state by vm.state.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    var activeId by rememberSaveable { mutableStateOf<Long?>(null) }
    val first = state.step == RoundStep.WINNER
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    val back: () -> Unit = {
        when {
            state.isSaving -> Unit
            !first -> vm.backToWinner()
            state.hasDraft -> confirmExit = true
            else -> onBack()
        }
    }
    BackHandler(onBack = back)
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Выйти из раунда?") },
            text = { Text("Введённые карты и очки не сохранятся.") },
            confirmButton = {
                TextButton(onClick = { confirmExit = false; onBack() }) { Text("Выйти") }
            },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Остаться") } },
        )
    }

    var pendingWinner by rememberSaveable { mutableStateOf<Long?>(null) }
    state.players.find { it.id == pendingWinner }?.let { player ->
        AlertDialog(
            onDismissRequest = { pendingWinner = null },
            title = { Text("Выбрать победителя?") },
            text = { Text("Карты и ручные очки игрока ${player.displayName} за этот раунд будут удалены.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.selectWinner(player.id)
                    pendingWinner = null
                }) { Text("Выбрать и очистить") }
            },
            dismissButton = { TextButton(onClick = { pendingWinner = null }) { Text("Отмена") } },
        )
    }
    LaunchedEffect(gameId) { vm.load(gameId) }
    // Сразу после успешного сохранения раунда: кладём номер в savedStateHandle
    // предыдущего backstack entry (GameScreen покажет snackbar у себя) и вызываем
    // onSaved() — навигация назад не должна ждать авто-скрытия snackbar (~4 сек).
    LaunchedEffect(state.savedRoundNumber) {
        val n = state.savedRoundNumber ?: return@LaunchedEffect
        gameEntry?.savedStateHandle?.set(KEY_SAVED_ROUND, n)
        onSaved()
    }
    LaunchedEffect(state.limitMessage) {
        state.limitMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            vm.consumeLimitMessage()
        }
    }

    val players = state.players.filter { it.id != state.winnerGamePlayerId }
    val active = players.find { it.id == activeId } ?: players.firstOrNull()
    val cards = state.inputMode == InputMode.CARDS
    val nextId = if (cards && active != null) state.nextUnfilled(active.id) else null
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (first) "Шаг 1 из 2" else "Шаг 2 из 2 · Заполнено ${players.count { state.isComplete(it.id) }} из ${players.size}",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(if (first) "Победитель раунда" else "Очки игроков")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = back, enabled = !state.isSaving) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                },
                actions = {
                    if (!first) {
                        val canUndo = state.lastEdit != null && !state.isSaving
                        val colors = MaterialTheme.colorScheme
                        IconButton(
                            enabled = canUndo,
                            modifier = Modifier.padding(end = 12.dp)
                                .size(width = 64.dp, height = 56.dp)
                                .background(
                                    if (canUndo) colors.primary else colors.onSurface.copy(alpha = 0.06f),
                                    RoundedCornerShape(16.dp),
                                ),
                            onClick = {
                                val id = vm.undo() ?: return@IconButton
                                if (cards) activeId = id else {
                                    val index = players.indexOfFirst { it.id == id }
                                    if (index >= 0) scope.launch { listState.animateScrollToItem(2 + index) }
                                }
                            },
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                "Отменить последнее действие",
                                modifier = Modifier.size(34.dp),
                                tint = if (canUndo) colors.onPrimary else colors.onSurface.copy(alpha = 0.38f),
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Surface(shadowElevation = 4.dp) {
                Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (first && state.winnerGamePlayerId != null) {
                        WinnerDeltaRow(state.winnerDelta, vm::setWinnerDelta)
                    }
                    if (!first) state.ruleError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!first) {
                            OutlinedButton(
                                onClick = back,
                                enabled = !state.isSaving,
                                modifier = Modifier.sizeIn(minHeight = 52.dp),
                            ) { Text("Назад") }
                        }
                        Button(
                            onClick = {
                                when {
                                    first -> vm.next()
                                    nextId != null && active != null -> {
                                        if (!state.isComplete(active.id)) vm.confirmEmpty(active.id)
                                        activeId = nextId
                                    }
                                    cards && active != null && !state.isComplete(active.id) -> vm.confirmEmpty(active.id)
                                    else -> vm.save()
                                }
                            },
                            enabled = if (first) state.canContinue else !state.isSaving && (nextId != null || state.canSave),
                            modifier = Modifier.weight(1f).sizeIn(minHeight = 52.dp),
                        ) {
                            Text(when {
                                first -> "Далее"
                                state.isSaving -> "Сохранение…"
                                nextId != null && active != null && !state.isComplete(active.id) -> "Нет карт · далее"
                                nextId != null -> "Следующий игрок"
                                cards && active != null && !state.isComplete(active.id) -> "Нет карт · готово"
                                else -> "Сохранить раунд"
                            })
                        }
                    }
                }
            }
        },
        modifier = Modifier.imePadding(),
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        if (first) {
            WinnerScreen(state, content) { id ->
                if (id != null && (id in state.handCounts || (state.manualDelta[id] ?: 0) != 0)) {
                    pendingWinner = id
                } else {
                    vm.selectWinner(id)
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = content,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    val winner = state.players.find { it.id == state.winnerGamePlayerId }
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
                            .clickable(enabled = !state.isSaving, onClick = back)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Default.EmojiEvents, null)
                        Text(
                            if (winner == null) "Без победителя" else "${winner.displayName} · бонус ${state.winnerDelta}",
                            modifier = Modifier.weight(1f),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text("Изменить", style = MaterialTheme.typography.labelLarge)
                    }
                }
                item { InputModeSwitcher(state.inputMode, vm::setInputMode) }
                if (state.inputMode == InputMode.CARDS && active != null) {
                    item {
                        HandEditor(state, players, active, { activeId = it }) { code, step ->
                            if (vm.changeCard(active.id, code, step) && step > 0) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                        }
                    }
                } else if (state.inputMode == InputMode.MANUAL) {
                    players.forEach { p ->
                        item(key = p.id) {
                            val value = state.manualDelta[p.id] ?: 0
                            Box(Modifier.padding(horizontal = 12.dp)) {
                                ManualDeltaRow(
                                    player = p,
                                    complete = state.isComplete(p.id),
                                    value = value,
                                    delta = state.deltas[p.id] ?: 0,
                                    onChange = { vm.setManualDelta(p.id, it) },
                                    onIncrement = { if (value < Int.MAX_VALUE) vm.setManualDelta(p.id, value + 1) },
                                    onDecrement = { if (value > Int.MIN_VALUE) vm.setManualDelta(p.id, value - 1) },
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

// Обычные дамы и короли хранятся под общим кодом, как в стандартных правилах.
private val ranks = listOf(
    listOf("6", "7", "8", "9"),
    listOf("10", "J", "A"),
    listOf("Q_hearts", "Q_spades", "K_hearts", "K_spades"),
)

private fun rank(code: String) = code.substringBefore('_') + if (code.endsWith("_spades")) "♠︎" else ""

@Composable
private fun HandEditor(
    state: RoundInputState,
    players: List<GamePlayerWithScore>,
    active: GamePlayerWithScore,
    select: (Long) -> Unit,
    change: (String, Int) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val hand = state.handCounts[active.id].orEmpty()
    val delta = state.deltas[active.id] ?: 0
    val total = active.totalScore + delta
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (players.size > 1) {
            val tabs = rememberLazyListState()
            LaunchedEffect(active.id, players) {
                val index = players.indexOf(active)
                val layout = tabs.layoutInfo
                val tab = layout.visibleItemsInfo.find { it.index == index }
                if (tab == null || tab.offset < 0 || tab.offset + tab.size > layout.viewportEndOffset) {
                    tabs.animateScrollToItem(index)
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // Ширина не меняется, когда появляется галочка или растёт счётчик.
                val gap = 12.dp
                val fitsAll = maxWidth + gap >= (88.dp + gap) * players.size
                val slots = if (fitsAll) players.size else ((maxWidth + gap) / (100.dp + gap)).toInt().coerceAtLeast(2)
                val peek = if (players.size > slots) 32.dp else 0.dp
                val width = (maxWidth - gap * (slots - 1) - peek) / slots
                LazyRow(
                    modifier = Modifier.selectableGroup(),
                    state = tabs,
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    items(players, key = { it.id }) { p ->
                        val selected = active.id == p.id
                        val shape = RoundedCornerShape(14.dp)
                        val content = if (selected) colors.onPrimary else colors.onSurface
                        Column(
                            modifier = Modifier.width(width)
                                .background(if (selected) colors.primary else colors.surface, shape)
                                .border(1.dp, if (selected) colors.primary else colors.outline, shape)
                                .selectable(selected, enabled = !state.isSaving, role = Role.Tab) { select(p.id) }
                                .sizeIn(minHeight = 64.dp).padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                p.displayName, color = content, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (state.isComplete(p.id)) {
                                    Icon(Icons.Default.Check, "Заполнено", Modifier.size(20.dp), tint = content)
                                }
                                Text("${state.handCounts[p.id].orEmpty().values.sum()} шт.", color = content, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(active.displayName, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            key(active.id) {
                val animated by animateIntAsState(total, tween(200), label = "Итог игрока")
                Text(
                    "${active.totalScore} ${if (delta >= 0) "+$delta" else delta} → $animated",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (total > state.threshold) colors.error else colors.onBackground,
                )
            }
        }
        if (total > state.threshold) Text("Превышен лимит ${state.threshold}", color = colors.error)
        Text("Нажмите на карту, чтобы добавить", style = MaterialTheme.typography.bodyMedium)
        ranks.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { code ->
                    val count = hand[code] ?: 0
                    val available = canAddCard(state.handCounts, active.id, code, state.winnerDelta) is AddCardResult.Ok
                    DeckCard(
                        code = code,
                        name = state.cardDefs[code]?.label ?: rank(code),
                        count = count,
                        available = available && !state.isSaving,
                        modifier = Modifier.weight(1f),
                        onClick = { change(code, 1) },
                    )
                }
            }
        }
        Text("На руках · ${hand.values.sum()} шт.", style = MaterialTheme.typography.titleMedium)
        if (hand.isNotEmpty()) {
            hand.entries.chunked(3).forEach { group ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.forEach { (code, count) ->
                        InputChip(
                            selected = false,
                            onClick = { change(code, -1) },
                            label = { Text("${rank(code)} ×$count") },
                            trailingIcon = { Icon(Icons.Default.Remove, "Убрать одну ${rank(code)}") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WinnerScreen(
    state: RoundInputState,
    modifier: Modifier,
    onSelect: (Long?) -> Unit,
) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Кто выиграл?", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Text("Счёт", style = MaterialTheme.typography.labelLarge)
            }
        }
        state.players.forEach { player ->
            item(key = player.id) {
                WinnerOption(player.displayName, player.totalScore, state.winnerGamePlayerId == player.id) {
                    onSelect(player.id)
                }
            }
        }
        item {
            WinnerOption("Без победителя", null, state.noWinner) { onSelect(null) }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun WinnerOption(label: String, score: Int?, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)
            .background(colors.surface, shape)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outline, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .sizeIn(minHeight = 68.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(28.dp).border(2.dp, if (selected) colors.primary else colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(16.dp).background(colors.primary, CircleShape))
        }
        Text(label, Modifier.weight(1f), color = colors.onSurface,
            fontSize = 17.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        if (score != null) Text(score.toString(), color = colors.onSurface, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun WinnerDeltaRow(
    current: Int,
    onSelect: (Int) -> Unit,
) {
    val options = listOf(0, -20, -40, -50)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            "Бонус победителю",
            style = MaterialTheme.typography.titleMedium,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { v ->
                val isSelected = v == current
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                            RoundedCornerShape(8.dp),
                        )
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable { onSelect(v) }
                        .sizeIn(minHeight = 48.dp)
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (v == 0) "0" else v.toString(),
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    )
                }
            }
        }

    }
}

@Composable
private fun InputModeSwitcher(
    mode: InputMode,
    onChange: (InputMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val colors = SegmentedButtonDefaults.colors(
            activeContainerColor = MaterialTheme.colorScheme.primary,
            activeContentColor = MaterialTheme.colorScheme.onPrimary,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
            SegmentedButton(
                colors = colors,
                selected = mode == InputMode.CARDS,
                onClick = { onChange(InputMode.CARDS) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) { Text("Карты") }
            SegmentedButton(
                colors = colors,
                selected = mode == InputMode.MANUAL,
                onClick = { onChange(InputMode.MANUAL) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text("Вручную") }
        }

    }
}

/**
 * Строка проигравшего в ручном режиме: имя, числовое поле и кнопки «+/−».
 *
 * Поле принимает произвольные целые (включая отрицательные — например, штраф −5).
 * Под полем — строка-превью «итого очков» с подписью; для 0 показывается «0».
 * При изменении значения через «+/−» фокус с текстового поля не сбрасывается —
 * каждый чип имеет собственный click-handler.
 */
@Composable
private fun ManualDeltaRow(
    player: GamePlayerWithScore,
    complete: Boolean,
    value: Int,
    delta: Int,
    onChange: (Int) -> Unit,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
) {
    var draft by rememberSaveable(player.id) { mutableStateOf(value.toString()) }
    // Синхронизируем локальный черновик с состоянием VM, если оно изменилось
    // снаружи (например, после save() или переключения режима).
    LaunchedEffect(value) { if ((draft.toIntOrNull() ?: 0) != value) draft = value.toString() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(8.dp),
            )
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (complete) Icon(Icons.Default.Check, "Заполнено", Modifier.padding(end = 6.dp).size(18.dp))
            Text(
                player.displayName,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                "текущий счёт: ${player.totalScore}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.size(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Default.Remove,
                    contentDescription = "Уменьшить",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            OutlinedTextField(
                value = draft,
                onValueChange = { newText ->
                    // Разрешаем только то, что может распарситься как Int (включая «-»).
                    val parsed = newText.toIntOrNull()
                    if (parsed != null || newText.isEmpty() || newText == "-") {
                        draft = newText
                        onChange(parsed ?: 0)
                    }
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                label = { Text("Очки за раунд") },
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                ),
            )
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = "Увеличить",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        Spacer(Modifier.size(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val total by animateIntAsState(player.totalScore + delta, tween(200), label = "Итог игрока")
            Text(
                "После раунда: $total",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            if (!complete) {
                TextButton(onClick = { draft = "0"; onChange(0) }) { Text("Оставить 0") }
            }
        }
    }
}
