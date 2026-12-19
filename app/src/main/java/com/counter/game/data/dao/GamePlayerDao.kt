package com.counter.game.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.counter.game.data.entity.GamePlayerEntity
import kotlinx.coroutines.flow.Flow

data class GamePlayerWithScore(
    val id: Long,
    val playerId: Long,
    val displayName: String,
    val seatOrder: Int,
    val totalScore: Int,
)

data class ScoreRow(
    val id: Long,
    val playerId: Long,
    val displayName: String,
    val totalScore: Int,
    val lastDelta: Int,
    val roundNumber: Int,
)

@Dao
interface GamePlayerDao {
    @Query("SELECT * FROM game_players WHERE game_id = :gameId ORDER BY seat_order ASC")
    fun observeByGame(gameId: Long): Flow<List<GamePlayerEntity>>

    @Query("SELECT * FROM game_players WHERE game_id = :gameId ORDER BY seat_order ASC")
    suspend fun listByGame(gameId: Long): List<GamePlayerEntity>

    @Query("SELECT * FROM game_players WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): GamePlayerEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(players: List<GamePlayerEntity>): List<Long>

    @Query(SCORES_SQL)
    fun observeWithScores(gameId: Long): Flow<List<GamePlayerWithScore>>

    @Query(SCORES_SQL)
    suspend fun scores(gameId: Long): List<GamePlayerWithScore>

    // Итог и изменение читаются одним запросом, в том числе при обнулении счёта.
    @Query("""
        SELECT gp.id, gp.player_id AS playerId, gp.display_name AS displayName,
               COALESCE(SUM(e.delta_score), 0) AS totalScore,
               COALESCE(SUM(CASE WHEN r.round_number = latest.n THEN e.delta_score ELSE 0 END), 0) AS lastDelta,
               latest.n AS roundNumber
        FROM game_players gp
        CROSS JOIN (SELECT COALESCE(MAX(round_number), 0) AS n FROM rounds WHERE game_id = :gameId) latest
        LEFT JOIN round_entries e ON e.game_player_id = gp.id
        LEFT JOIN rounds r ON r.id = e.round_id
        WHERE gp.game_id = :gameId
        GROUP BY gp.id
        ORDER BY gp.seat_order
    """)
    fun observeBoard(gameId: Long): Flow<List<ScoreRow>>

    @Query(
        """
        SELECT COALESCE((
            SELECT SUM(re.delta_score) FROM round_entries re
            JOIN rounds r ON r.id = re.round_id
            WHERE re.game_player_id = :gamePlayerId AND r.game_id = :gameId
        ), 0)
        """,
    )
    suspend fun totalScore(gameId: Long, gamePlayerId: Long): Int
}
private const val SCORES_SQL = """
        SELECT gp.id AS id, gp.player_id AS playerId, gp.display_name AS displayName,
               gp.seat_order AS seatOrder,
               COALESCE((
                   SELECT SUM(re.delta_score) FROM round_entries re
                   JOIN rounds r ON r.id = re.round_id
                   WHERE re.game_player_id = gp.id AND r.game_id = gp.game_id
               ), 0) AS totalScore
        FROM game_players gp
        WHERE gp.game_id = :gameId
        ORDER BY gp.seat_order ASC
        """
