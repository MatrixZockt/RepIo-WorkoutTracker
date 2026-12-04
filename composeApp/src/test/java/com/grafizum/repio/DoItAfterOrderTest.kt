package com.grafizum.repio

import com.grafizum.repio.ui.screens.doItAfterOrder
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * "DO IT AFTER", the order it writes.
 *
 * Board task_671n676r6p2n5m3u5j392l5o. The owner asked for the button and, in the same breath,
 * whether order matters: *"Or would this be bad because order is important in exercises?"* The
 * answer the button gives is that it NEVER drops or skips anything - the movement in hand and the
 * one after it trade places, and the session keeps walking the day from the same index. These
 * cases pin that: a swap, a stable prefix, nothing invented, nothing lost.
 */
class DoItAfterOrderTest {

    private val day = listOf(11L, 22L, 33L, 44L)

    @Test
    fun theDeferredExerciseMovesExactlyOneSlot() {
        // The busy rack at index 0: the second movement comes forward, the first waits one slot.
        assertEquals(listOf(22L, 11L, 33L, 44L), doItAfterOrder(day, 0))
    }

    @Test
    fun everythingBeforeThePairIsUntouched() {
        // Whatever the session already did stays where it was - the swap only looks forward.
        assertEquals(listOf(11L, 22L, 44L, 33L), doItAfterOrder(day, 2))
    }

    @Test
    fun nothingIsLostOrInvented() {
        val after = doItAfterOrder(day, 1)
        assertEquals("the day must still hold the same movements", day.toSet(), after.toSet())
        assertEquals("the day must still hold the same number of movements", day.size, after.size)
    }

    @Test
    fun theLastMovementHasNothingToSwapWith() {
        assertEquals("the last exercise must answer unchanged", day, doItAfterOrder(day, 3))
    }

    @Test
    fun anIndexPastTheEndCannotBreakTheDay() {
        assertEquals(day, doItAfterOrder(day, 9))
        assertEquals(day, doItAfterOrder(day, -1))
        assertEquals(emptyList<Long>(), doItAfterOrder(emptyList(), 0))
        assertEquals(listOf(7L), doItAfterOrder(listOf(7L), 0))
    }

    @Test
    fun pressingItTwiceReturnsToTheRoutineOrder() {
        // A user who frees the rack presses again: the pair swaps back, so the button is
        // reversible and cannot leave a session walking a scrambled version of the day.
        val once = doItAfterOrder(day, 0)
        assertEquals(day, doItAfterOrder(once, 0))
    }
}
