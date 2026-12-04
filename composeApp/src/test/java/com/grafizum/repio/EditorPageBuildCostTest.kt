package com.grafizum.repio

import com.grafizum.repio.data.ProgressionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WHAT ONE EDITOR PAGE COSTS THE ENGINE - the measurement behind the memoisation in
 * `levelEditorOptions`, and a pin on the page's shape.
 *
 * The editor used to rebuild this page on every recomposition: fifteen rungs, and for each rung a
 * tier call, a prescribed-value call and one stage-reps call per stage (thirteen on a three-set
 * pattern). That is roughly two hundred engine calls per recomposition, and the add form
 * recomposes on every keystroke of its search field.
 *
 * The engine half is now remembered, so the number below is what a page now costs ONCE per key
 * change instead of once per recomposition. It is NOT a frame time and it is not claimed as one:
 * the phone this ran against is an S22 Ultra, not the "old phone" the card is about, and no
 * before/after frame capture was taken for it.
 */
class EditorPageBuildCostTest {

    private val exercise = "Barbell Back Squat"

    @Test
    fun oneEditorPageOfRungsAndStagesIsMeasuredAndWhole() {
        val entry = ProgressionEngine.entryFor(exercise)
        assertTrue("$exercise must be in the pool", entry != null)
        entry!!
        assertTrue("$exercise must be progression-ready", ProgressionEngine.isProgressionReady(entry))

        val setCount = 3
        val stageCount = ProgressionEngine.patternLength(entry, setCount)
        val levels = 1..15
        val shown = ProgressionEngine.effectiveMaxLevel(entry)

        fun buildPage() {
            for (level in levels) {
                ProgressionEngine.strengthTierAt(entry, level)
                    ?: ProgressionEngine.strengthTierByPosition(level, shown)
                ProgressionEngine.prescribedValueAtLevel(entry, level)
                for (stage in 1..stageCount) {
                    ProgressionEngine.stageRepsForSets(entry, level, stage, setCount)
                }
            }
        }

        // Warm the JIT so the printed number is the steady state, not the first pass.
        repeat(200) { buildPage() }
        val runs = 400
        val started = System.nanoTime()
        repeat(runs) { buildPage() }
        val perPageMicros = (System.nanoTime() - started) / 1_000.0 / runs

        println(
            "editor page: ${levels.count()} rungs x $stageCount stages = " +
                "${levels.count() * (2 + stageCount)} engine calls, " +
                "%.1f us per page (%.2f us per rung)".format(perPageMicros, perPageMicros / levels.count())
        )

        // The shape the measurement describes: a page is whole, and every rung has a prescription.
        assertEquals(15, levels.count())
        assertTrue("a three-set loaded pattern has stages to draw", stageCount >= 1)
        for (level in levels) {
            assertTrue(
                "$exercise level $level must prescribe a load",
                ProgressionEngine.prescribedValueAtLevel(entry, level) != null
            )
        }
    }
}
