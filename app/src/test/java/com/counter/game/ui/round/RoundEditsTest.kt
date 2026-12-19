package com.counter.game.ui.round

import com.counter.game.data.dao.GamePlayerWithScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RoundEditsTest {
    private val start = RoundInputState(
        step = RoundStep.SCORES,
        winnerGamePlayerId = 2L,
        players = (1L..4L).map { GamePlayerWithScore(it, it, "Игрок $it", it.toInt(), 0) },
    )

    @Test
    fun navigationWrapsAndSkipsWinnerAndCompletedHands() {
        assertEquals(3L, start.nextUnfilled(1))
        val draft = start.editCard(3, "A", 1).confirmEmptyHand(4)
        assertEquals(1L, draft.nextUnfilled(3))
        assertNull(draft.nextUnfilled(1))
        assertTrue(draft.isComplete(4))
        assertFalse(draft.undoEdit().isComplete(4))
    }

    @Test
    fun rejectedEditsDoNotConsumeUndoOrChangeTheDeck() {
        val draft = start.editCard(1, "Q_spades", 1)
        assertSame(draft, draft.editCard(3, "Q_spades", 1))
        assertSame(draft, draft.editCard(2, "6", 1))
        assertSame(draft, draft.editCard(4, "6", -1))
        assertEquals(start, draft.undoEdit())
        assertEquals(draft, draft.editCard(1, "Q_spades", -1).undoEdit())
    }

    @Test
    fun undoOnlyAffectsCurrentMode() {
        val cards = start.editCard(1, "6", 1)
        val manual = cards.copy(inputMode = InputMode.MANUAL).editPoints(3, 0).editPoints(3, 7)
        assertEquals(0, manual.undoEdit().manualDelta[3L])
        val undone = manual.copy(inputMode = InputMode.CARDS).undoEdit()
        assertTrue(undone.handCounts.isEmpty())
        assertEquals(7, undone.manualDelta[3L])
        assertNull(undone.lastEdit)
    }

    @Test
    fun confirmedEmptyHandDoesNotEnableEmptyRoundWithoutWinner() {
        val empty = start.copy(noWinner = true, winnerGamePlayerId = null).confirmEmptyHand(1)
        assertFalse(empty.canSave)
        assertTrue(empty.editCard(1, "9", 1).canSave)
    }
}
