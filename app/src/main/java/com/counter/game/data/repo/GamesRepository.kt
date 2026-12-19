package com.counter.game.data.repo

import androidx.room.withTransaction
import com.counter.game.data.dao.GameDao
import com.counter.game.data.dao.GamePlayerDao
import com.counter.game.data.dao.GamePlayerWithScore
import com.counter.game.data.dao.PlayerDao
import com.counter.game.data.dao.RoundDao
import com.counter.game.data.dao.RoundEntryDao
import com.counter.game.data.db.AppDatabase
import com.counter.game.data.entity.GameEntity
import com.counter.game.data.entity.GamePlayerEntity
import com.counter.game.data.entity.GameStatus
import com.counter.game.data.entity.RoundCardEntity
import com.counter.game.data.entity.RoundEntryEntity
import com.counter.game.data.entity.RoundEntity
import com.counter.game.engine.RuleContext
import com.counter.game.engine.RuleEngine
import com.counter.game.engine.RoundHand
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class NewGameInput(
    val thresholdScore: Int,
    val selectedPlayerIds: List<Long>,
    val displayNames: Map<Long, String> = emptyMap(),
)

data class RoundInput(
    val gameId: Long,
    val winnerGamePlayerId: Long?,
    val winnerDelta: Int = 0,
    val hands: Map<Long, Map<String, Int>> = emptyMap(),
    /**
     * Ручной режим ввода: дельта для каждого проигравшего (по gamePlayerId).
     * Если задано — для проигравших движок правил не вызывается, `round_cards` не пишутся,
     * `delta_score` берётся напрямую из карты. Для победителя по-прежнему применяется
     * `winnerDelta`. В БД пометка `mode=manual` пишется в `raw_input_json`.
     */
    val manualDelta: Map<Long, Int>? = null,
)

class GamesRepository(
    private val db: AppDatabase,
    private val gameDao: GameDao,
    private val gamePlayerDao: GamePlayerDao,
    private val playerDao: PlayerDao,
    private val roundDao: RoundDao,
    private val roundEntryDao: RoundEntryDao,
    private val rulesRepo: RulesRepository,
    private val cardRepo: CardDefinitionsRepository,
    private val settingsRepo: SettingsRepository,
) {
    private val engine = RuleEngine()

    suspend fun startGame(input: NewGameInput): Long {
        require(input.selectedPlayerIds.size in 2..10) {
            "Game must have between 2 and 10 players, got ${input.selectedPlayerIds.size}"
        }
        return db.withTransaction {
            val gameId = gameDao.insert(
                GameEntity(
                    status = GameStatus.IN_PROGRESS.name,
                    thresholdScore = input.thresholdScore,
                ),
            )
            val players = input.selectedPlayerIds.mapIndexed { idx, pid ->
                GamePlayerEntity(
                    gameId = gameId,
                    playerId = pid,
                    displayName = input.displayNames[pid].orEmpty(),
                    seatOrder = idx,
                )
            }
            gamePlayerDao.insertAll(players)
            gameId
        }
    }

    /**
     * Создаёт новую игру с тем же набором игроков, что и в [sourceGameId].
     * Раунды и очки не переносятся — новая игра стартует с нуля, порог берётся из настроек.
     * Порядок игроков (seat_order) сохраняется, имена — актуальные из справочника игроков
     * (на случай, если игрока переименовали после прошлой игры).
     */
    suspend fun restartWithSamePlayers(sourceGameId: Long): Long {
        val sourcePlayers = gamePlayerDao.listByGame(sourceGameId)
        require(sourcePlayers.size in 2..10) {
            "Game $sourceGameId has ${sourcePlayers.size} players, cannot restart"
        }
        val names = sourcePlayers.associate { gp ->
            gp.playerId to (playerDao.byId(gp.playerId)?.name ?: gp.displayName)
        }
        val settings = settingsRepo.get()
        return startGame(
            NewGameInput(
                thresholdScore = settings.thresholdScore,
                selectedPlayerIds = sourcePlayers.map { it.playerId },
                displayNames = names,
            ),
        )
    }

    suspend fun pause(gameId: Long) {
        gameDao.setStatus(gameId, GameStatus.PAUSED.name)
    }

    suspend fun resume(gameId: Long) {
        gameDao.setStatus(gameId, GameStatus.IN_PROGRESS.name)
    }

    suspend fun finish(gameId: Long) {
        gameDao.finish(
            id = gameId,
            finishedAt = System.currentTimeMillis(),
            winnerId = null,
        )
    }

    suspend fun latestPausedId(): Long? = gameDao.latestByStatus(GameStatus.PAUSED.name)?.id

    suspend fun saveRound(input: RoundInput): RoundResult = db.withTransaction {
        val game = requireNotNull(gameDao.byId(input.gameId)) { "Игра не найдена" }
        require(game.status != GameStatus.FINISHED.name) { "Игра уже завершена" }
        val settings = settingsRepo.get().copy(thresholdScore = game.thresholdScore)
        val cardDefs = cardRepo.listAll().associateBy { it.code }
        val parsedRules = engine.prepare(rulesRepo.listEnabled())

        val roundNumber = roundDao.maxRoundNumber(input.gameId) + 1
        val roundId = roundDao.insert(
            RoundEntity(gameId = input.gameId, roundNumber = roundNumber),
        )
        val before = gamePlayerDao.scores(input.gameId).associateBy { it.id }
        val winnerId = input.winnerGamePlayerId
        require(winnerId == null || before[winnerId]?.totalScore?.let { it <= game.thresholdScore } == true) {
            "Выберите участника текущего раунда"
        }

        val manual = input.manualDelta
        val isManual = manual != null

        for (gp in before.values) {
            val previous = gp.totalScore
            if (previous > game.thresholdScore) continue
            val isWinner = gp.id == winnerId
            val hand: Map<String, Int> = if (isWinner) emptyMap() else input.hands[gp.id].orEmpty()
            val rawJson = when {
                isManual -> encodeManual(isWinner, manual!![gp.id], input.winnerDelta)
                isWinner -> buildJsonObject { put("winner", true) }.toString()
                else -> encodeHand(hand)
            }
            val entryId = roundEntryDao.insertEntry(
                RoundEntryEntity(
                    roundId = roundId,
                    gamePlayerId = gp.id,
                    rawInputJson = rawJson,
                ),
            )

            val delta: Int = when {
                isWinner -> input.winnerDelta
                isManual -> {
                    // Ручной режим: карт нет, поэтому per-card правила не применяются.
                    // Финальные корректировки (обнуление при 101) — применяются,
                    // иначе игрок, набравший 101 вручную, не сбросится.
                    val manualDelta = manual!![gp.id] ?: 0
                    val ctx = RuleContext(
                        settings = settings,
                        cardDefs = cardDefs,
                        hand = RoundHand(cards = emptyList()),
                        totalScoreBeforeRound = previous,
                    )
                    engine.computeManualWith(parsedRules, ctx, manualDelta)
                }
                else -> {
                    val cards = hand
                        .filter { it.value > 0 }
                        .map { (code, count) -> RoundCardEntity(roundEntryId = entryId, cardCode = code, count = count) }
                    if (cards.isNotEmpty()) roundEntryDao.insertCards(cards)
                    val ctx = RuleContext(
                        settings = settings,
                        cardDefs = cardDefs,
                        hand = RoundHand(cards = cards),
                        totalScoreBeforeRound = previous,
                    )
                    engine.computeWith(parsedRules, ctx)
                }
            }
            roundEntryDao.updateDelta(entryId, delta)
        }

        // Пересчёт итогов и проверка победителя.
        val scores = gamePlayerDao.scores(input.gameId)
        val winnerPlayerId = finishIfNeeded(input.gameId, scores, settings.thresholdScore)

        RoundResult(
            gameId = input.gameId,
            roundNumber = roundNumber,
            scores = scores,
            winnerPlayerId = winnerPlayerId,
            thresholdScore = settings.thresholdScore,
        )
    }

    private suspend fun finishIfNeeded(
        gameId: Long,
        scores: List<GamePlayerWithScore>,
        threshold: Int,
    ): Long? {
        val alive = scores.filter { it.totalScore <= threshold }
        if (scores.size > 1 && alive.size == 1) {
            val winner = alive.single()
            gameDao.finish(
                id = gameId,
                finishedAt = System.currentTimeMillis(),
                winnerId = winner.playerId,
            )
            return winner.playerId
        }
        return null
    }

    private fun encodeHand(hand: Map<String, Int>): String = buildJsonObject {
        for ((code, count) in hand) {
            put(code, count)
        }
    }.toString()

    private fun encodeManual(isWinner: Boolean, manualDelta: Int?, winnerDelta: Int): String =
        buildJsonObject {
            put("mode", "manual")
            if (isWinner) {
                put("winner", true)
                put("delta", winnerDelta)
            } else {
                put("delta", manualDelta ?: 0)
            }
        }.toString()
}
