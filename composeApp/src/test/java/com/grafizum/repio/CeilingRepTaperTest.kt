package com.grafizum.repio

import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.ValueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE TOP OF A LOAD LADDER ASKS FOR ONE REP, NOT TWELVE.
 *
 * The ladder climbs past its max rung to the absolute human ceiling, which is a 1RM-scale load
 * (owner, 2026-11-21: *"having 44kg should not even be the maximum for a human can possibly
 * lift"* -> `ABSOLUTE_MAX_OVER_MAX`). The rung's rep target could not stay at the authored 8-12
 * through that climb: eight reps at a 1RM is work nobody can do, so the last card promised
 * something impossible.
 *
 * The rule now is a taper ([ProgressionEngine.loadRepsAtLevel]): the authored pattern holds up to
 * the max rung - the researched working load, which is where the ladder is trained - and above it
 * the target falls, one step at a time, to a single rep on the final rung. These cases hold that
 * down on the whole pool, not one hand-picked row.
 */
class CeilingRepTaperTest {

    private val loadRows = ExerciseProgression.ENTRIES.filter {
        ProgressionEngine.isProgressionReady(it) &&
            ProgressionEngine.valueKindOf(it) == ValueKind.LOAD
    }

    private fun entry(name: String) = checkNotNull(ProgressionEngine.entryFor(name)) { "$name left the pool" }

    @Test
    fun theSweepIsNotVacuous() {
        assertTrue(loadRows.size > 200)
    }

    /** The working region is untouched: at and below the max, the authored pattern is the answer. */
    @Test
    fun atOrBelowTheMaxTheAuthoredPatternStillHolds() {
        val dl = entry("Dumbbell Deadlift")
        val max = ProgressionEngine.effectiveMaxLevel(dl)
        val pattern = ProgressionEngine.romanStageReps(dl, 1)!!
        assertEquals("the max rung is still a working set", pattern, ProgressionEngine.prescribedReps(dl, max, 1))
        assertEquals("and so is the bottom of the ladder", pattern, ProgressionEngine.prescribedReps(dl, 1, 1))

        val offenders = mutableListOf<String>()
        for (row in loadRows) {
            val top = ProgressionEngine.effectiveMaxLevel(row)
            for (level in 1..top) {
                val reps = ProgressionEngine.prescribedReps(row, level, 1) ?: continue
                val base = ProgressionEngine.romanStageReps(row, 1) ?: continue
                if (reps != base) offenders += "${row.slug} level $level: $reps vs authored $base"
            }
        }
        assertEquals(emptyList<String>(), offenders.take(10))
    }

    /** The last rung is one rep on every set - the ceiling, honestly labelled by what it asks. */
    @Test
    fun theTopRungAsksForASingleRep() {
        val offenders = mutableListOf<String>()
        for (row in loadRows) {
            val max = ProgressionEngine.effectiveMaxLevel(row)
            val cap = ProgressionEngine.hardCapLevel(row)
            if (cap <= max) continue
            val reps = ProgressionEngine.prescribedReps(row, cap, 1) ?: continue
            if (reps.isEmpty() || reps.any { it != 1 }) {
                offenders += "${row.slug}: cap rung $cap asks for $reps"
            }
        }
        assertEquals(emptyList<String>(), offenders.take(10))
    }

    /**
     * THE (nRM) TAG BELONGS TO THE PAST-MAX STRETCH ONLY. A clean works at two or three reps, so a
     * tag keyed to the rep count alone marked its level 1 as max effort; the rung has to be above
     * the exercise's working max for the word to be true.
     */
    @Test
    fun onlyRungsAboveTheWorkingMaxCountAsMaxEffort() {
        val offenders = mutableListOf<String>()
        for (row in loadRows) {
            val max = ProgressionEngine.effectiveMaxLevel(row)
            val cap = ProgressionEngine.hardCapLevel(row)
            for (level in 1..cap) {
                val expected = level > max
                if (ProgressionEngine.isMaxEffortRung(row, level) != expected) {
                    offenders += "${row.slug} level $level (max $max): expected $expected"
                }
            }
        }
        assertEquals(emptyList<String>(), offenders.take(10))
    }

    /** The reported case, pinned: a low-rep working ladder tags nothing at its first rungs. */
    @Test
    fun aLowRepWorkingLadderTagsNoWorkingRung() {
        val lowRep = loadRows.firstOrNull {
            (ProgressionEngine.romanStageReps(it, 1)?.maxOrNull() ?: 99) <= 3 &&
                ProgressionEngine.hardCapLevel(it) > ProgressionEngine.effectiveMaxLevel(it)
        } ?: error("the pool must carry a low-rep working load row to prove the tag stays off it")
        val max = ProgressionEngine.effectiveMaxLevel(lowRep)
        assertTrue(lowRep.slug, !ProgressionEngine.isMaxEffortRung(lowRep, 1))
        assertTrue(lowRep.slug, !ProgressionEngine.isMaxEffortRung(lowRep, max))
        assertTrue(lowRep.slug, ProgressionEngine.isMaxEffortRung(lowRep, max + 1))
    }

    /**
     * The strength end is exactly three rungs wide, 3 - 2 - 1 (owner, 2026-11-21: *"id do the 1-3
     * reps as it approaches the ceiling the last one being 1 rep"*), so the (3RM)/(2RM)/(1RM) tags
     * the card prints describe a real range instead of whatever rounding happened to produce.
     */
    @Test
    fun theLastThreeRungsAreThreeTwoOne() {
        val offenders = mutableListOf<String>()
        for (row in loadRows) {
            val max = ProgressionEngine.effectiveMaxLevel(row)
            val cap = ProgressionEngine.hardCapLevel(row)
            if (cap <= max + 2) continue
            val working = ProgressionEngine.romanStageReps(row, 1)?.maxOrNull() ?: continue
            if (working < 3) continue
            val last = (0..2).map { back ->
                ProgressionEngine.prescribedReps(row, cap - back, 1)?.maxOrNull()
            }
            if (last != listOf(1, 2, 3)) offenders += "${row.slug}: last three $last"
        }
        assertEquals(emptyList<String>(), offenders.take(10))
    }

    /**
     * The climb never asks for MORE reps as the load grows, and never for zero: a rung above the
     * max is heavier, so it is shorter or the same, monotonically, all the way to the ceiling.
     */
    @Test
    fun repsNeverRiseAsTheLoadDoes() {
        val offenders = mutableListOf<String>()
        for (row in loadRows) {
            val cap = ProgressionEngine.hardCapLevel(row)
            val series = (1..cap).map { level ->
                ProgressionEngine.prescribedReps(row, level, 1)?.maxOrNull()
            }
            for ((a, b) in series.zipWithNext()) {
                if (a == null || b == null) continue
                if (b > a) offenders += "${row.slug}: reps rise from $a to $b"
                if (b < 1) offenders += "${row.slug}: reps fall to $b"
            }
        }
        assertEquals(emptyList<String>(), offenders.take(10))
    }

    /** The printed card and the ladder's rung agree, taper included. */
    @Test
    fun theLaddersRungCarriesTheTaperedReps() {
        val dl = entry("Dumbbell Deadlift")
        val cap = ProgressionEngine.hardCapLevel(dl)
        val rung = ProgressionEngine.ladderRungs(dl).last()
        assertEquals(cap, rung.level)
        assertTrue("the max rung is still marked", rung.isMax)
        assertEquals(listOf(1, 1, 1), rung.stageReps)
        // ...and the working rung below it still says what it always said.
        val working = ProgressionEngine.ladderRungs(dl)
            .first { it.level == ProgressionEngine.effectiveMaxLevel(dl) }
        assertEquals(ProgressionEngine.romanStageReps(dl, 1), working.stageReps)
    }
}
