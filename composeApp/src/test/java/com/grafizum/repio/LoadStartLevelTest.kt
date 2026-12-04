package com.grafizum.repio

import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.Difficulty
import com.grafizum.repio.data.ProgressionEngine.ValueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WHERE A LOAD LADDER STARTS (2026-11-11): Easy on the implement floor, Medium a
 * quarter of the way to the max rung, Hard 0.45 of it - Strength Level's beginner
 * and novice working loads, as shares of its advanced one, instead of
 * the CSV's "level 4 for everything" (which, on a one-step-per-level ladder, was
 * the empty bar plus three plates' worth for every lifter alike).
 */
class LoadStartLevelTest {

    private fun entry(name: String) = checkNotNull(ProgressionEngine.entryFor(name)) { "$name left the pool" }

    private fun startLoad(name: String, difficulty: Difficulty): Double =
        checkNotNull(ProgressionEngine.startingPrescription(name, difficulty)?.value)

    /** The reference lifter's numbers, in kilograms: the loads these programs actually open on. */
    @Test
    fun theBigLiftsOpenOnTheStandardsBeginnerAndNoviceLoads() {
        assertEquals(20.0, startLoad("Barbell Deadlift", Difficulty.EASY), 1e-9)
        assertEquals(50.0, startLoad("Barbell Deadlift", Difficulty.MEDIUM), 1e-9)
        assertEquals(72.5, startLoad("Barbell Deadlift", Difficulty.HARD), 1e-9)

        assertEquals(20.0, startLoad("Barbell Back Squat", Difficulty.EASY), 1e-9)
        assertEquals(45.0, startLoad("Barbell Back Squat", Difficulty.MEDIUM), 1e-9)
        assertEquals(65.0, startLoad("Barbell Back Squat", Difficulty.HARD), 1e-9)

        assertEquals(20.0, startLoad("Barbell Bench Press", Difficulty.EASY), 1e-9)
        assertEquals(37.5, startLoad("Barbell Bench Press", Difficulty.MEDIUM), 1e-9)
        assertEquals(50.0, startLoad("Barbell Bench Press", Difficulty.HARD), 1e-9)
    }

    /** Easy is the floor, Hard is above Medium, and Hard never passes the max, on every load row. */
    @Test
    fun everyLoadLadderOrdersItsThreeStartsAndStaysInsideItsOwnProgram() {
        val rows = ExerciseProgression.ENTRIES.filter {
            ProgressionEngine.isProgressionReady(it) &&
                ProgressionEngine.valueKindOf(it) == ValueKind.LOAD &&
                !ProgressionEngine.isCoachReviewed(it)
        }
        assertTrue(rows.size > 200)
        val offenders = mutableListOf<String>()
        for (row in rows) {
            val easy = ProgressionEngine.loadLadderStartLevel(row, Difficulty.EASY)
            val medium = ProgressionEngine.loadLadderStartLevel(row, Difficulty.MEDIUM)
            val hard = ProgressionEngine.loadLadderStartLevel(row, Difficulty.HARD)
            val max = ProgressionEngine.effectiveMaxLevel(row)
            if (easy != 1) offenders += "${row.slug}: easy opens on $easy"
            if (medium < easy || hard < medium) offenders += "${row.slug}: $easy/$medium/$hard not ordered"
            if (hard > max) offenders += "${row.slug}: hard $hard past max $max"
            if (max >= 7 && hard == medium) offenders += "${row.slug}: hard and medium coincide on a $max-rung ladder"
            // The prescription the setup flow hands out is the same rung - held under the
            // difficulty's strength tier since 2026-11-12 (see StartTierTest) - and its value is
            // that rung's load.
            val p = ProgressionEngine.startingPrescription(row, Difficulty.MEDIUM) ?: continue
            val capped = minOf(medium, ProgressionEngine.startTierCap(row, Difficulty.MEDIUM))
            if (p.level != capped) offenders += "${row.slug}: prescription level ${p.level} != $capped"
            val expected = ProgressionEngine.valueAtLevelWithCeiling(row, capped)
            if (p.value != expected) offenders += "${row.slug}: prescription value ${p.value} != ladder $expected"
        }
        assertEquals(emptyList<String>(), offenders)
    }

    /** The 50-row disagreement between the CSV's start value and the ladder's rung is gone. */
    @Test
    fun aStartValueIsAlwaysTheLoadOfTheRungItNames() {
        val curl = entry("Barbell Curl")
        for (difficulty in Difficulty.entries) {
            val p = ProgressionEngine.startingPrescription(curl, difficulty)!!
            assertEquals(ProgressionEngine.valueAtLevelWithCeiling(curl, p.level), p.value)
        }
    }

    /** Duration rows keep their CSV start: a hold has no implement floor to count from. */
    @Test
    fun durationRowsAreUntouched() {
        val plank = ExerciseProgression.ENTRIES.first {
            ProgressionEngine.isProgressionReady(it) && ProgressionEngine.isDurationBased(it) && it.mediumLevel != null
        }
        assertEquals(plank.mediumLevel, ProgressionEngine.startingPrescription(plank, Difficulty.MEDIUM)!!.level)
    }
}
