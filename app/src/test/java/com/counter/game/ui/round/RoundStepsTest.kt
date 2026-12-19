package com.counter.game.ui.round

import com.counter.game.data.dao.GamePlayerWithScore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoundStepsTest {
    private val start = RoundInputState(players = listOf(
        GamePlayerWithScore(1, 1, "А", 0, 0),
        GamePlayerWithScore(2, 2, "Б", 1, 0),
    ))

    @Test
    fun winnerMustBeSelectedBeforeContinuing() {
        assertFalse(start.canContinue)
        assertFalse(start.copy(winnerGamePlayerId = 3).canContinue)
        val chosen = start.copy(winnerGamePlayerId = 1)
        assertTrue(chosen.canContinue)
        assertFalse(chosen.canSave)
        val second = chosen.copy(step = RoundStep.SCORES)
        assertTrue(second.canSave)
        assertFalse(second.copy(isSaving = true).canSave)
        assertFalse(second.copy(ruleError = "Ошибка").canSave)
    }

    @Test
    fun noWinnerNeedsInputInCurrentMode() {
        val chosen = start.copy(noWinner = true)
        assertTrue(chosen.canContinue)
        val scores = chosen.copy(step = RoundStep.SCORES, handCounts = mapOf(1L to mapOf("6" to 1)))
        assertTrue(scores.canSave)
        val manual = scores.copy(inputMode = InputMode.MANUAL)
        assertFalse(manual.canSave)
        assertTrue(manual.copy(manualDelta = mapOf(2L to 10)).canSave)
        val back = manual.copy(step = RoundStep.WINNER)
        assertTrue(back.hasDraft)
        assertFalse(back.canSave)
    }
}
