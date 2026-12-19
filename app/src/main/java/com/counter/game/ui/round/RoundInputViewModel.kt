package com.counter.game.ui.round

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.counter.game.AppContainer
import com.counter.game.data.dao.GamePlayerWithScore
import com.counter.game.data.entity.CardDefinitionEntity
import com.counter.game.data.entity.RoundCardEntity
import com.counter.game.data.entity.SettingsEntity
import com.counter.game.data.repo.RoundInput
import com.counter.game.engine.RoundHand
import com.counter.game.engine.RuleContext
import com.counter.game.engine.RuleEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Режим ввода штрафных очков в раунде.
 * - [CARDS] — обычный режим: по чипу на каждую карту, движок правил считает дельту.
 * - [MANUAL] — быстрый режим: пользователь вводит итоговое число очков вручную на каждого
 *   проигравшего, применяются только финальные корректировки.
 */
enum class InputMode { CARDS, MANUAL }
enum class RoundStep { WINNER, SCORES }

data class RoundInputState(
    val step: RoundStep = RoundStep.WINNER,
    val noWinner: Boolean = false,
    val players: List<GamePlayerWithScore> = emptyList(),
    val cardDefs: Map<String, CardDefinitionEntity> = emptyMap(),
    val settings: SettingsEntity = SettingsEntity(),
    val threshold: Int = settings.thresholdScore,
    val inputMode: InputMode = InputMode.CARDS,
    val winnerGamePlayerId: Long? = null,
    val winnerDelta: Int = 0,
    // Отсутствие ключа означает пропуск, пустая рука — явно подтверждённый ноль.
    val handCounts: Map<Long, Map<String, Int>> = emptyMap(),
    val manualDelta: Map<Long, Int> = emptyMap(),
    val edits: List<RoundEdit> = emptyList(),
    val deltas: Map<Long, Int> = emptyMap(),
    val ruleError: String? = null,
    val isSaving: Boolean = false,
    val savedRoundNumber: Int? = null,
    val limitMessage: String? = null,
)

class RoundInputViewModel(private val container: AppContainer) : ViewModel() {
    private val draft = MutableStateFlow(RoundInputState())
    val state = draft.asStateFlow()
    private var gameId: Long? = null
    private val engine = RuleEngine()
    private var rules = engine.prepare(emptyList())

    fun load(id: Long) {
        if (gameId == id) return
        gameId = id
        viewModelScope.launch {
            val cards = container.cardDefinitionsRepository.listAll().associateBy { it.code }
            combine(
                container.database.gamePlayerDao().observeWithScores(id),
                container.database.gameDao().observe(id),
                container.settingsRepository.observe(),
                container.rulesRepository.observeAll(),
            ) { players, game, settings, definitions ->
                val defaults = settings ?: SettingsEntity()
                val threshold = game?.thresholdScore ?: defaults.thresholdScore
                val parsed = runCatching { engine.prepare(definitions) }
                rules = parsed.getOrDefault(emptyList())
                draft.value.copy(
                    players = players.filter { it.totalScore <= threshold },
                    cardDefs = cards,
                    settings = defaults.copy(thresholdScore = threshold),
                    threshold = threshold,
                    ruleError = parsed.exceptionOrNull()?.message,
                )
            }.collect {
                // После записи Room уже отдаёт новые суммы. Не прибавляем к ним черновик повторно.
                if (!draft.value.isSaving) update(it)
            }
        }
    }

    private fun update(next: RoundInputState) {
        val deltas = next.players.associate { player ->
            val id = player.id
            val cards = next.handCounts[id].takeIf { next.inputMode == InputMode.CARDS }.orEmpty().map { (code, count) ->
                RoundCardEntity(roundEntryId = 0, cardCode = code, count = count)
            }
            val ctx = RuleContext(next.settings, next.cardDefs, RoundHand(cards), player.totalScore)
            id to when {
                id == next.winnerGamePlayerId -> next.winnerDelta
                next.inputMode == InputMode.MANUAL ->
                    engine.computeManualWith(rules, ctx, next.manualDelta[id] ?: 0)
                else -> engine.computeWith(rules, ctx)
            }
        }
        draft.value = next.copy(deltas = deltas)
    }

    // Оба черновика сохраняются, в расчёт и запись попадает только активный режим.
    fun setInputMode(mode: InputMode) {
        val s = draft.value
        if (mode == InputMode.CARDS && !fitsWinnerBonus(s.handCounts, s.winnerDelta)) {
            draft.value = s.copy(limitMessage = "Бонус несовместим с картами. Выберите бонус 0")
            return
        }
        update(s.copy(inputMode = mode))
    }

    fun selectWinner(id: Long?) {
        val s = draft.value
        if (s.step != RoundStep.WINNER || (id != null && id == s.winnerGamePlayerId)) return
        update(s.copy(
            winnerGamePlayerId = id,
            edits = emptyList(),
            noWinner = id == null,
            winnerDelta = 0,
            handCounts = if (id == null) s.handCounts else s.handCounts - id,
            manualDelta = if (id == null) s.manualDelta else s.manualDelta - id,
        ))
    }

    fun next() {
        val s = draft.value
        if (s.canContinue) draft.value = s.copy(step = RoundStep.SCORES)
    }

    fun backToWinner() {
        val s = draft.value
        if (!s.isSaving) draft.value = s.copy(step = RoundStep.WINNER)
    }

    fun setWinnerDelta(value: Int) {
        val s = draft.value
        if (s.inputMode == InputMode.CARDS && !fitsWinnerBonus(s.handCounts, value)) {
            draft.value = s.copy(limitMessage = "Сначала уберите лишние карты у игроков")
            return
        }
        if (value != s.winnerDelta) {
            // После смены бонуса ранее доступная карта может быть заблокирована.
            update(s.copy(winnerDelta = value, edits = s.edits.filter { it.mode != InputMode.CARDS }))
        }
    }

    fun changeCard(id: Long, code: String, step: Int): Boolean {
        val s = draft.value
        val changed = s.editCard(id, code, step)
        if (changed === s) return false
        update(changed)
        return true
    }

    fun confirmEmpty(id: Long) {
        update(draft.value.confirmEmptyHand(id))
    }

    fun setManualDelta(id: Long, value: Int) {
        update(draft.value.editPoints(id, value))
    }

    fun undo(): Long? {
        val s = draft.value
        val last = s.lastEdit ?: return null
        update(s.undoEdit())
        return last.playerId
    }

    fun consumeLimitMessage() {
        draft.value = draft.value.copy(limitMessage = null)
    }

    fun save() {
        val id = gameId ?: return
        val s = draft.value
        if (!s.canSave) return
        draft.value = s.copy(isSaving = true)
        viewModelScope.launch {
            try {
                val result = container.gamesRepository.saveRound(
                    RoundInput(
                        gameId = id,
                        winnerGamePlayerId = s.winnerGamePlayerId,
                        winnerDelta = s.winnerDelta,
                        hands = if (s.inputMode == InputMode.CARDS) s.handCounts else emptyMap(),
                        manualDelta = s.manualDelta.takeIf { s.inputMode == InputMode.MANUAL },
                    ),
                )
                draft.value = draft.value.copy(savedRoundNumber = result.roundNumber)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                draft.value = draft.value.copy(
                    isSaving = false,
                    limitMessage = if (e is IllegalArgumentException) e.message else "Не удалось сохранить раунд. Повторите попытку.",
                )
            }
        }
    }
}

private val RoundInputState.hasResultChoice: Boolean
    get() = players.size >= 2 && (noWinner || players.any { it.id == winnerGamePlayerId })

val RoundInputState.canContinue: Boolean
    get() = step == RoundStep.WINNER && hasResultChoice && !isSaving

val RoundInputState.hasDraft: Boolean
    get() = winnerGamePlayerId != null || handCounts.isNotEmpty() || manualDelta.values.any { it != 0 }

val RoundInputState.canSave: Boolean
    get() = step == RoundStep.SCORES && hasResultChoice && !isSaving && ruleError == null &&
        (winnerGamePlayerId != null || if (inputMode == InputMode.CARDS) handCounts.values.any { it.isNotEmpty() }
        else manualDelta.values.any { it != 0 })
