package com.counter.game.data.repo

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.counter.game.data.db.AppDatabase
import com.counter.game.data.db.DatabaseSeeder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GamesRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: GamesRepository

    @Before
    fun setUp() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        // Сразу сидим, минуя callback (in-memory создаётся без onCreate с нашей логикой).
        val handle = db.openHelper.writableDatabase
        DatabaseSeeder.seed(handle as SupportSQLiteDatabase)
        // Создаём репозитории.
        val settings = SettingsRepository(db.settingsDao())
        val players = PlayersRepository(db.playerDao())
        val cards = CardDefinitionsRepository(db.cardDefinitionDao())
        val rules = RulesRepository(db.ruleDao())
        repo = GamesRepository(
            db = db,
            gameDao = db.gameDao(),
            gamePlayerDao = db.gamePlayerDao(),
            playerDao = db.playerDao(),
            roundDao = db.roundDao(),
            roundEntryDao = db.roundEntryDao(),
            rulesRepo = rules,
            cardRepo = cards,
            settingsRepo = settings,
        )
        // 12 игроков для теста лимитов.
        repeat(12) { players.add("Игрок ${it + 1}") }
    }

    @Test
    fun gameThresholdIsFixedAndFinishedGameStaysFinished() = runBlocking {
        val ids = db.playerDao().listActive().take(2).map { it.id }
        val gameId = repo.startGame(NewGameInput(20, ids))
        val players = db.gamePlayerDao().listByGame(gameId)
        val result = repo.saveRound(
            RoundInput(gameId, players.first().id, manualDelta = mapOf(players.last().id to 21)),
        )
        assertEquals(20, result.thresholdScore)
        assertEquals(ids.first(), result.winnerPlayerId)
        repo.pause(gameId)
        repo.resume(gameId)
        assertEquals("FINISHED", db.gameDao().byId(gameId)?.status)
    }

    @After
    fun tearDown() { db.close() }

    @Test
    fun rejectsFewerThan2() = runBlocking {
        val ids = db.playerDao().listActive().take(1).map { it.id }
        val ex = assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.startGame(NewGameInput(thresholdScore = 101, selectedPlayerIds = ids)) }
        }
        assertTrue(ex.message!!.contains("2"))
    }

    @Test
    fun rejectsMoreThan10() = runBlocking<Unit> {
        val ids = db.playerDao().listActive().take(11).map { it.id }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repo.startGame(NewGameInput(thresholdScore = 101, selectedPlayerIds = ids)) }
        }
    }

    @Test
    fun startGameSucceedsFor2to10() = runBlocking {
        val ids = db.playerDao().listActive().take(10).map { it.id }
        val gameId = repo.startGame(NewGameInput(thresholdScore = 101, selectedPlayerIds = ids))
        assertTrue(gameId > 0)
        assertEquals(10, db.gamePlayerDao().listByGame(gameId).size)
    }

    @Test
    fun historyIdentifiesWinnerWithBonusEvenWhenAnotherPlayerHasZero() = runBlocking {
        val ids = db.playerDao().listActive().take(2).map { it.id }
        val game = repo.startGame(NewGameInput(101, ids))
        val players = db.gamePlayerDao().listByGame(game)
        val winner = players.first().id
        repo.saveRound(RoundInput(game, winner, winnerDelta = -20))
        repo.saveRound(RoundInput(game, winner, winnerDelta = -40, manualDelta = emptyMap()))
        repo.saveRound(RoundInput(game, null, manualDelta = mapOf(winner to 5)))
        val entries = db.roundEntryDao().observeCards(game).first()
        assertEquals(listOf(1, 2), entries.filter { it.wonRound() }.map { it.roundNumber })
        assertTrue(entries.filter { it.wonRound() }.all { it.gamePlayerId == winner })
    }

    @Test
    fun pauseChangesStatus() = runBlocking {
        val ids = db.playerDao().listActive().take(3).map { it.id }
        val gameId = repo.startGame(NewGameInput(thresholdScore = 101, selectedPlayerIds = ids))
        repo.pause(gameId)
        assertEquals("PAUSED", db.gameDao().byId(gameId)?.status)
        val paused = requireNotNull(db.gameDao().observeLatestPaused().first())
        assertEquals(gameId, paused.id)
        assertEquals(3, paused.playerCount)
        assertEquals(0, paused.roundNumber)
        repo.resume(gameId)
        assertEquals(null, db.gameDao().observeLatestPaused().first())
    }

    @Test
    fun manualRoundResetsScoreWhenTotalReaches101() = runBlocking {
        // Регресс: в ручном режиме движок правил не вызывался, поэтому правило
        // «обнуление при 101» не срабатывало.
        val ids = db.playerDao().listActive().take(2).map { it.id }
        val gameId = repo.startGame(NewGameInput(thresholdScore = 101, selectedPlayerIds = ids))
        val gpIds = db.gamePlayerDao().listByGame(gameId).map { it.id }

        // Набираем игроку 95 очков: 50 + 45 двумя ручными раундами.
        repo.saveRound(
            RoundInput(
                gameId = gameId,
                winnerGamePlayerId = null,
                manualDelta = mapOf(gpIds[0] to 50),
            ),
        )
        repo.saveRound(
            RoundInput(
                gameId = gameId,
                winnerGamePlayerId = null,
                manualDelta = mapOf(gpIds[0] to 45),
            ),
        )
        assertEquals(95, db.gamePlayerDao().totalScore(gameId, gpIds[0]))
        val board = db.gamePlayerDao().observeBoard(gameId)
        assertEquals(45, board.first().first().lastDelta)

        // +6 → ровно 101 → счёт обнуляется.
        repo.saveRound(
            RoundInput(
                gameId = gameId,
                winnerGamePlayerId = null,
                manualDelta = mapOf(gpIds[0] to 6),
            ),
        )
        assertEquals(0, db.gamePlayerDao().totalScore(gameId, gpIds[0]))
        val rows = board.first()
        assertEquals(gpIds, rows.map { it.id })
        assertEquals(3, rows.first().roundNumber)
        assertEquals(0, rows.first().totalScore)
        assertEquals(-95, rows.first().lastDelta)
        assertEquals(0, rows.last().lastDelta)
    }

    @Test
    fun manualRoundKeepsScoreBelow101() = runBlocking {
        val ids = db.playerDao().listActive().take(2).map { it.id }
        val gameId = repo.startGame(NewGameInput(thresholdScore = 101, selectedPlayerIds = ids))
        val gpIds = db.gamePlayerDao().listByGame(gameId).map { it.id }

        repo.saveRound(
            RoundInput(
                gameId = gameId,
                winnerGamePlayerId = null,
                manualDelta = mapOf(gpIds[0] to 50),
            ),
        )
        repo.saveRound(
            RoundInput(
                gameId = gameId,
                winnerGamePlayerId = null,
                manualDelta = mapOf(gpIds[0] to 6),
            ),
        )
        assertEquals(56, db.gamePlayerDao().totalScore(gameId, gpIds[0]))
    }

    @Test
    fun restartWithSamePlayersCopiesRosterAndResetsScores() = runBlocking {
        val ids = db.playerDao().listActive().take(3).map { it.id }
        val gameId = repo.startGame(NewGameInput(thresholdScore = 101, selectedPlayerIds = ids))
        val gpIds = db.gamePlayerDao().listByGame(gameId).map { it.id }
        repo.saveRound(
            RoundInput(
                gameId = gameId,
                winnerGamePlayerId = null,
                manualDelta = mapOf(gpIds[0] to 50),
            ),
        )

        val newGameId = repo.restartWithSamePlayers(gameId)

        assertTrue(newGameId != gameId)
        assertEquals("IN_PROGRESS", db.gameDao().byId(newGameId)?.status)
        val newPlayers = db.gamePlayerDao().listByGame(newGameId)
        assertEquals(
            db.gamePlayerDao().listByGame(gameId).map { it.playerId },
            newPlayers.map { it.playerId },
        )
        // Порядок мест сохранён, очки обнулены.
        assertEquals(
            db.gamePlayerDao().listByGame(gameId).map { it.seatOrder },
            newPlayers.map { it.seatOrder },
        )
        assertEquals(0, db.gamePlayerDao().totalScore(newGameId, newPlayers[0].id))
        // Очки прошлой игры не тронуты.
        assertEquals(50, db.gamePlayerDao().totalScore(gameId, gpIds[0]))
    }
}
