package com.counter.game.ui.game

import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreAnimationTest {
    @Test
    fun gainAndBonusStartAtPreviousScoreAndEndAtSavedTotal() {
        val frames = listOf(0f, 0.5f, 1f)
        assertEquals(listOf(12, 22, 32), frames.map { scoreAt(32, 20, it) })
        assertEquals(listOf(10, 0, -10), frames.map { scoreAt(-10, -20, it) })
    }

    @Test
    fun resetAndUnchangedScoresUseActualDelta() {
        assertEquals(95, scoreAt(0, -95, 0f))
        assertEquals(0, scoreAt(0, -95, 1f))
        assertEquals(42, scoreAt(42, 0, 0.5f))
    }
}
