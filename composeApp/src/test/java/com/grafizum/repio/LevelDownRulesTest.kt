package com.grafizum.repio

import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.ProgressionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE LEVEL CAN COME DOWN (owner, 2026-11-11: *"a exercise leveling system that
 * actually makes sense and decreases correctly"*). Until this change a level only
 * ever went up; these are the two pure rules the view model applies at the day's
 * end, pinned on their own numbers.
 */
class LevelDownRulesTest {

    private fun entry(name: String) = checkNotNull(ProgressionEngine.entryFor(name)) { "$name left the pool" }

    @Test
    fun aDeloadIsDueAfterTwoConsecutiveMissedSessionsAndNotBefore() {
        assertEquals(2, ProgressionEngine.DELOAD_AFTER_FAILED_SESSIONS)
        assertFalse(ProgressionEngine.deloadIsDue(0))
        assertFalse(ProgressionEngine.deloadIsDue(1))
        assertTrue(ProgressionEngine.deloadIsDue(2))
        assertTrue(ProgressionEngine.deloadIsDue(3))
    }

    @Test
    fun aLevelDownIsOneRungOnStageOneAndNeverBelowLevelOne() {
        val dl = entry("Barbell Deadlift")
        assertEquals(ProgressionState(6, 1), ProgressionEngine.levelDown(dl, ProgressionState(7, 5)))
        assertEquals(ProgressionState(4, 1), ProgressionEngine.levelDown(dl, ProgressionState(7, 2), levels = 3))
        assertEquals(ProgressionState(1, 1), ProgressionEngine.levelDown(dl, ProgressionState(2, 9), levels = 3))
        assertNull("level 1 has nothing below it", ProgressionEngine.levelDown(dl, ProgressionState(1, 3)))
        assertNull(ProgressionEngine.levelDown(dl, ProgressionState(5, 1), levels = 0))
    }

    /** One rung down is one implement step: the load the user just failed minus the smallest change the bar can make. */
    @Test
    fun oneRungDownIsOneImplementStep() {
        val dl = entry("Barbell Deadlift")
        val at = ProgressionEngine.valueAtLevelWithCeiling(dl, 20)!!
        val below = ProgressionEngine.valueAtLevelWithCeiling(dl, 19)!!
        assertEquals(ProgressionEngine.loadGridStep(dl)!!, at - below, 1e-9)
    }

    @Test
    fun nothingComesOffInsideThreeWeeksAway() {
        for (days in 0L until ProgressionEngine.DETRAINING_GRACE_DAYS) {
            assertEquals("day $days", 0, ProgressionEngine.detrainingLevelDrop(days))
        }
    }

    @Test
    fun oneLevelPerFurtherFourWeeksCappedAtThree() {
        assertEquals(1, ProgressionEngine.detrainingLevelDrop(21))
        assertEquals(1, ProgressionEngine.detrainingLevelDrop(48))
        assertEquals(2, ProgressionEngine.detrainingLevelDrop(49))
        assertEquals(2, ProgressionEngine.detrainingLevelDrop(76))
        assertEquals(3, ProgressionEngine.detrainingLevelDrop(77))
        assertEquals(3, ProgressionEngine.detrainingLevelDrop(365))
        assertEquals(ProgressionEngine.DETRAINING_MAX_DROP, ProgressionEngine.detrainingLevelDrop(10_000))
    }

    /** The rules apply to every progression-ready row, rep ladders included. */
    @Test
    fun everyReadyRowCanComeDownFromAnyLevelAboveOne() {
        for (row in ExerciseProgression.ENTRIES.filter { ProgressionEngine.isProgressionReady(it) }) {
            val down = ProgressionEngine.levelDown(row, ProgressionState(3, 2))
            assertEquals(row.slug, ProgressionState(2, 1), down)
        }
    }
}
