package com.grafizum.repio

import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Changing the set count must not change the work.
 *
 * Owner, 2026-12-02 (dashboard task_3p2a15260c3b2m67002d034g): *"When changing sets, the amount of
 * reps should not differ because the roman number stays the same, instead switch the roman numbers
 * when switching sets so that the reps stay the same."* And the shrug (task_2x6d2u263o6f1834452a371p):
 * *"the issue is that it confuses with other sets and so it bugs between 2 sets and 3 or 4, the
 * roman reps number is not selectable anymore."*
 *
 * The Roman ladder is set-shaped (ProgressionEngine.stageLadder), so a numeral only means something
 * at a width. These tests pin the two halves of the rule: the numeral moves so that the reps stay,
 * and the numeral it moves to always exists on the ladder the card is drawing.
 */
class SetsKeepTheRepsTest {

    private val ready = ExerciseProgression.ENTRIES.filter { ProgressionEngine.isProgressionReady(it) }

    /** Every numeral the move lands on must be one the new ladder actually has. */
    @Test
    fun theMovedNumeralAlwaysExistsOnTheNewLadder() {
        var moved = 0
        for (e in ready) {
            for (from in 2..4) {
                val fromCount = ProgressionEngine.patternLength(e, from)
                for (to in 2..4) {
                    val toCount = ProgressionEngine.patternLength(e, to)
                    for (stage in 1..fromCount) {
                        val next = ProgressionEngine.stagePreservingReps(e, 1, stage, from, to)
                        assertTrue(
                            "${e.slug}: ${from}s stage $stage -> ${to}s gave $next of $toCount",
                            next in 1..toCount
                        )
                        if (next != stage) moved++
                    }
                }
            }
        }
        assertTrue("non-vacuous: some numeral had to move between widths", moved > 0)
    }

    /**
     * Where the two ladders share a row, the reps are IDENTICAL after the move - which is the whole
     * request. A row whose shape the new width cannot express at all falls back to the nearest rung
     * by volume, and that case is allowed to differ (a two-set row has no [9,9,9]).
     */
    @Test
    fun theRepsSurviveTheSetCountChangeWhereverTheShapeExists() {
        var preserved = 0
        for (e in ready) {
            for (from in 2..4) {
                val fromCount = ProgressionEngine.patternLength(e, from)
                for (to in 2..4) {
                    val toCount = ProgressionEngine.patternLength(e, to)
                    for (stage in 1..fromCount) {
                        val wanted = ProgressionEngine.stageRepsForSets(e, 1, stage, from)
                        if (wanted.isEmpty()) continue
                        // The same reps read at the new width: a rung is exactly [toSetCount]
                        // values wide, so "nine a set" at three sets is [9,9] at two.
                        val expected = if (wanted.size >= to) wanted.take(to)
                        else wanted + List(to - wanted.size) { wanted.last() }
                        val next = ProgressionEngine.stagePreservingReps(e, 1, stage, from, to)
                        val got = ProgressionEngine.stageRepsForSets(e, 1, next, to)
                        val expressible = (1..toCount).any { s ->
                            ProgressionEngine.stageRepsForSets(e, 1, s, to) == expected
                        }
                        if (!expressible) continue
                        assertEquals("${e.slug}: ${from}s stage $stage -> ${to}s stage $next", expected, got)
                        if (from != to) preserved++
                    }
                }
            }
        }
        assertTrue("non-vacuous: no row preserved its reps across a width change", preserved > 0)
    }

    /**
     * The shrug, concretely: a three-set row sitting on the three-equal numeral comes down to two
     * sets on the SAME reps ([9,9,9] -> [9,9]) rather than dropping to whatever numeral IV means at
     * two sets.
     */
    @Test
    fun aThreeSetRowKeepsItsNineNinesWhenItBecomesTwoSets() {
        val row = ready.firstOrNull { e ->
            ProgressionEngine.stageLadder(e, 3).any { it.reps == listOf(9, 9, 9) }
        } ?: error("some three-set row must walk the 9/9/9 cascade")
        val stage = ProgressionEngine.stageLadder(row, 3).indexOfFirst { it.reps == listOf(9, 9, 9) } + 1
        assertEquals(
            "non-vacuous: the row sits on 9/9/9 at that numeral",
            listOf(9, 9, 9),
            ProgressionEngine.stageRepsForSets(row, 1, stage, 3)
        )

        val next = ProgressionEngine.stagePreservingReps(row, 1, stage, 3, 2)
        assertEquals(
            "${row.slug}: two sets must still ask for nine reps a set",
            listOf(9, 9),
            ProgressionEngine.stageRepsForSets(row, 1, next, 2)
        )
        assertTrue("the numeral moved with the work, not against it", next in 1..9)
    }

    /** A width the ladder already has is a no-op, and an out-of-range numeral is clamped, not thrown. */
    @Test
    fun sameWidthIsANoOpAndWildInputIsClamped() {
        val row = ready.first()
        val count = ProgressionEngine.patternLength(row, 3)
        for (stage in 1..count) {
            assertEquals(stage, ProgressionEngine.stagePreservingReps(row, 1, stage, 3, 3))
        }
        val clamped = ProgressionEngine.stagePreservingReps(row, 1, count + 40, 3, 2)
        assertTrue(clamped in 1..ProgressionEngine.patternLength(row, 2))
    }
}
