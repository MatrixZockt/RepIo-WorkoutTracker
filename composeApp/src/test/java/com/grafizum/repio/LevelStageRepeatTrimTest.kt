package com.grafizum.repio

import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.ui.viewmodel.trimTrailingRepeatSteps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE SAME REPS DO NOT GET A SECOND ROMAN NUMERAL.
 *
 * Owner, 2026-11-19, on Elite - an exercise's maximum rung: *"it shows 13 different roman
 * numbers which are all the same reps for level 8 ... I don't want to have 13 roman numbers for
 * a level that only has different reps until Eight roman numbers"*.
 *
 * The level sheet prints one card per stage, so a thirteen-stage pattern whose reps stop moving
 * at VIII drew thirteen cards asking the same work. [trimTrailingRepeatSteps] is the fold, and
 * these tests pin both halves of it: a repeated tail collapses to its first numeral, and nothing
 * else in a list changes.
 */
class LevelStageRepeatTrimTest {

    private fun steps(vararg reps: List<Int>): List<WorkoutViewModel.LevelStageDetail> =
        reps.mapIndexed { index, perSet ->
            WorkoutViewModel.LevelStageDetail(
                stage = index + 1,
                roman = ProgressionEngine.stageName(index + 1),
                reps = perSet
            )
        }

    @Test
    fun aRepeatedTailFoldsToItsFirstNumeral() {
        val trimmed = steps(
            listOf(10, 10, 10),
            listOf(11, 11, 11),
            listOf(12, 12, 12),
            listOf(12, 12, 12),
            listOf(12, 12, 12),
            listOf(12, 12, 12)
        ).trimTrailingRepeatSteps()

        // I - III: the stage the reps changed TO stays, the four repetitions of it go.
        assertEquals(listOf(1, 2, 3), trimmed.map { it.stage })
        assertEquals(listOf(12, 12, 12), trimmed.last().reps)
    }

    @Test
    fun aClimbThatKeepsMovingKeepsEveryNumeral() {
        val all = steps(
            listOf(8, 8, 8),
            listOf(9, 9, 9),
            listOf(10, 10, 10)
        )

        assertEquals(all, all.trimTrailingRepeatSteps())
    }

    @Test
    fun identicalRowsInTheMiddleAreLeftAlone() {
        // II repeats I, but III is different - so II is still a position the user can be in.
        val trimmed = steps(
            listOf(9, 9, 9),
            listOf(9, 9, 9),
            listOf(10, 10, 10)
        ).trimTrailingRepeatSteps()

        assertEquals(listOf(1, 2, 3), trimmed.map { it.stage })
    }

    @Test
    fun aRungWhoseStepsNeverChangeListsOne() {
        val trimmed = steps(
            listOf(12, 12, 12),
            listOf(12, 12, 12),
            listOf(12, 12, 12)
        ).trimTrailingRepeatSteps()

        assertEquals(1, trimmed.size)
        assertEquals(1, trimmed.single().stage)
    }

    @Test
    fun timedStepsWithNoRepsAreNeverFolded() {
        // A duration row's stages carry no reps; their numerals are not numbers of reps, and
        // "every empty list equals every other" must not read as "every stage is the same".
        val all = steps(emptyList(), emptyList(), emptyList())

        assertEquals(all, all.trimTrailingRepeatSteps())
    }

    /**
     * The whole catalog, read exactly the way the sheet reads it: no listed rung may end on a
     * numeral that asks what the numeral before it asks.
     */
    @Test
    fun noRungInTheCatalogEndsOnARepeatedStep() {
        var checked = 0
        var folded = 0
        for (entry in ExerciseProgression.ENTRIES) {
            if (!ProgressionEngine.isProgressionReady(entry)) continue
            val stageCount = ProgressionEngine.patternLength(entry).coerceAtLeast(1)
            val top = ProgressionEngine.effectiveMaxLevel(entry)
            for (level in 1..top) {
                val stages = (1..stageCount)
                    .map { stage ->
                        WorkoutViewModel.LevelStageDetail(
                            stage = stage,
                            roman = ProgressionEngine.stageName(stage),
                            reps = ProgressionEngine.stageRowReps(entry, level, stage)
                        )
                    }
                    .trimTrailingRepeatSteps()
                checked++
                if (stages.size < stageCount) folded++
                if (stages.size < 2) continue
                assertTrue(
                    "${entry.slug} level $level ends on a repeated step: " +
                        stages.takeLast(2).map { it.roman + " " + it.reps.joinToString("/") },
                    stages.last().reps.isEmpty() ||
                        stages.last().reps != stages[stages.size - 2].reps
                )
            }
        }
        println("level stages: checked=$checked folded=$folded")
        assertTrue("the catalog should have been walked", checked > 100)
        // The rule has to be doing something on the real data: this catalog is full of
        // thirteen-stage patterns whose rep ladders clamp before the last stage.
        assertTrue("no rung in the catalog folded anything ($checked checked)", folded > 0)
    }
}
