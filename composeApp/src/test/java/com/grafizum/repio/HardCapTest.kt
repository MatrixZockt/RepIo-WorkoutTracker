package com.grafizum.repio

import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.ValueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE CLIMB PAST THE MAX ENDS AT THE HARD CAP (owner, 2026-11-11: *"it doesn't
 * have like 300kg which is basically impossible to lift for a normal human
 * being"*).
 *
 * The 2026-10-13 ruling made the max a marker rather than a wall, and the list
 * then ran to [ProgressionEngine.PICKER_LEVEL_LIMIT] = 500 rungs on every row:
 * a deadlift ladder that walks 2.5 kg per level read 1,267.5 kg on its last
 * rung, and the median load row listed over 1,000 kg. The marker stays, the
 * rungs above it stay selectable, and they end where the standards end - at
 * [ProgressionEngine.HARD_CAP_OVER_MAX] times the max (the elite tier over the
 * advanced one), bounded only as a last resort by the picker limit.
 *
 * Swept over the whole pool, not a hand-picked row, because the defect was in
 * every row at once.
 */
class HardCapTest {

    private val ready = ExerciseProgression.ENTRIES.filter { ProgressionEngine.isProgressionReady(it) }

    private fun entry(name: String) = checkNotNull(ProgressionEngine.entryFor(name)) { "$name left the pool" }

    @Test
    fun theSweepIsNotVacuous() {
        assertTrue(ready.size > 400)
        assertTrue(ready.count { ProgressionEngine.valueKindOf(it) == ValueKind.LOAD } > 200)
    }

    /** The reported number, pinned: a deadlift never lists 300 kg. */
    @Test
    fun theDeadliftLadderEndsBelowThreeHundredKilograms() {
        val dl = entry("Barbell Deadlift")
        val cap = ProgressionEngine.hardCapLevel(dl)
        val top = ProgressionEngine.valueAtLevelWithCeiling(dl, cap)!!
        assertTrue("the last rung is $top kg", top < 300.0)
        // ...and the list, the clamp and the level-up all agree on that rung.
        assertEquals(cap, ProgressionEngine.ladderRungs(dl).size)
        assertEquals(cap, ProgressionEngine.clampLevel(dl, 999))
        assertNull(
            "nothing levels up past the cap",
            ProgressionEngine.levelUp(dl, ProgressionEngine.ProgressionState(cap, ProgressionEngine.patternLength(dl)))
        )
        assertNotNull(
            "the rung below the cap still levels up into it",
            ProgressionEngine.levelUp(dl, ProgressionEngine.ProgressionState(cap - 1, ProgressionEngine.patternLength(dl)))
        )
    }

    /** Every load row's last rung is at its absolute ceiling, never past it. */
    @Test
    fun noLoadRungIsListedPastTheEliteMultipleOfItsMax() {
        val offenders = mutableListOf<String>()
        for (row in ready) {
            if (ProgressionEngine.valueKindOf(row) != ValueKind.LOAD) continue
            val max = ProgressionEngine.effectiveMaxLevel(row)
            val cap = ProgressionEngine.hardCapLevel(row)
            val atMax = ProgressionEngine.valueAtLevelWithCeiling(row, max) ?: continue
            val atCap = ProgressionEngine.valueAtLevelWithCeiling(row, cap) ?: continue
            // A LOAD ends at the absolute human ceiling (the 1RM the Elite working load
            // implies), not at the Elite working load itself - owner, 2026-11-21.
            val ceiling = atMax * ProgressionEngine.ABSOLUTE_MAX_OVER_MAX + 1e-6
            if (atCap > ceiling) {
                offenders += "${row.slug}: cap rung $atCap over $ceiling"
            }
            if (cap < max) offenders += "${row.slug}: cap $cap below max $max"
            if (ProgressionEngine.ladderRungs(row).size != cap) offenders += "${row.slug}: list length is not the cap"
        }
        assertEquals(emptyList<String>(), offenders)
    }

    /** The climb past the max is still real: the cap is above the max wherever the ladder can step. */
    @Test
    fun theMarkerIsStillAMarkerWhereTheLadderCanClimb() {
        val stuck = ready.filter { row ->
            ProgressionEngine.valueKindOf(row) == ValueKind.LOAD &&
                row.unit.contains("kg") &&
                ProgressionEngine.hardCapLevel(row) <= ProgressionEngine.effectiveMaxLevel(row)
        }.map { it.slug }
        assertEquals("kilogram rows with no rung above their max", emptyList<String>(), stuck)
    }

    /** A pin stack and a band ladder end on their own top: there is no pin 13. */
    @Test
    fun aStackOrBandLadderEndsOnItsOwnTop() {
        val offenders = ready.filter { it.unit == "stack_step" || it.unit == "resistance_step" }
            .filter { ProgressionEngine.hardCapLevel(it) != ProgressionEngine.effectiveMaxLevel(it) }
            .map { it.slug }
        assertEquals(emptyList<String>(), offenders)
    }

    /** A rep ladder stops at the elite multiple of its own authored ceiling too. */
    @Test
    fun aRepLadderStopsAtTheEliteMultipleOfItsCeiling() {
        val pushUp = entry("Push-Up")
        assertTrue(ProgressionEngine.isRepLadder(pushUp))
        val max = ProgressionEngine.effectiveMaxLevel(pushUp)
        val cap = ProgressionEngine.hardCapLevel(pushUp)
        val ceiling = ProgressionEngine.repsAtLevel(pushUp, max)
        assertTrue(cap > max)
        assertTrue(ProgressionEngine.repsAtLevel(pushUp, cap) <= (ceiling * ProgressionEngine.HARD_CAP_OVER_MAX).toInt())
        assertTrue(ProgressionEngine.repsAtLevel(pushUp, cap + 1) > (ceiling * ProgressionEngine.HARD_CAP_OVER_MAX).toInt())
    }

    /** No row anywhere lists more rungs than the sanity limit. */
    @Test
    fun theSanityLimitStillHolds() {
        for (row in ready) {
            assertTrue(row.slug, ProgressionEngine.hardCapLevel(row) <= ProgressionEngine.PICKER_LEVEL_LIMIT)
        }
    }
}
