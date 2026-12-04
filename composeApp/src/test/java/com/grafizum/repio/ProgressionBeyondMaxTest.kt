package com.grafizum.repio

import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.WeightUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An exercise put ABOVE the rung its progression was offered on.
 *
 * The engine's rule is that the researched max is a marker, not a wall
 * ("the ladder keeps climbing there"), so a level past it is a legal state:
 * no error, a prescription, a load and a tier all still answer. What changes is
 * that mastery is true AT OR PAST the max, so the offer is armed again - the
 * owner's question after accepting an offer and adding the old exercise back in
 * above where he left it.
 */
class ProgressionBeyondMaxTest {

    private val name = "Dumbbell Bench Press"
    private val entry = ProgressionEngine.entryFor(name)!!
    private val max = ProgressionEngine.effectiveMaxLevel(entry, WeightUnit.KG)
    private val stage = ProgressionEngine.patternLength(entry)

    private fun state(level: Int) = ProgressionEngine.ProgressionState(level = level, stage = stage)

    @Test
    fun theOfferIsDueOnTheMaxRungOnly() {
        assertEquals(
            "the progression label sits on the max rung, not on every rung above it",
            setOf(max),
            ProgressionEngine.progressionOfferLevels(entry, WeightUnit.KG),
        )
    }

    @Test
    fun aLevelPastTheMaxIsNotAnError() {
        listOf(max + 1, max + 4).forEach { level ->
            assertTrue(
                "mastery is at or past the max, so level $level still holds",
                ProgressionEngine.isMastered(entry, state(level)),
            )
            assertNotNull(
                "and the reason still answers: the ceiling is what it hit",
                ProgressionEngine.masteryReason(entry, state(level)),
            )
            assertTrue(
                "the prescription never comes back empty, so the card has reps to show",
                !ProgressionEngine.prescribedReps(entry, level, stage).isNullOrEmpty(),
            )
            assertNotNull(
                "and the load keeps climbing past the researched top",
                ProgressionEngine.valueAtLevelWithCeiling(entry, level),
            )
        }
    }

    @Test
    fun acceptingFromPastTheMaxStillGivesTheTargetRoomToGrow() {
        val target = ProgressionEngine.entryFor(
            ProgressionEngine.branchesFor(entry).first().entry,
        )!!
        val targetMax = ProgressionEngine.effectiveMaxLevel(target)
        val start = ProgressionEngine.branchStartLevel(entry, state(max + 4), target)
        assertTrue(
            "an equal-length ladder starts below its top ($start of $targetMax), never maxed out",
            start in 1 until targetMax,
        )
    }
}
