package com.grafizum.repio

import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.ValueKind
import com.grafizum.repio.data.ProgressionEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * EVERY SOURCED LADDER, CHECKED AGAINST THE TABLE IT WAS BUILT FROM - the JVM half of the Tier A
 * pass, over all 40 primary lifts at once instead of one screen at a time.
 *
 * The board card ("Test the new level values on the device (Tier A: 40 primary lifts)") exists
 * because the level rebuild replaced each ladder's first and last load with a sourced number. A
 * screenshot can only ever show one lift, and a pass that opens 40 sheets by hand checks 40 rungs
 * out of the ~500 the table touches - so the values are checked here, where the whole table is
 * readable, and the device pass is left to prove what only a device can prove: that the sheet DRAWS
 * those numbers, on the phone, in this build (see `evidence/tier-a-2026-11-21/`).
 *
 * WHAT IS ASSERTED, per row of `level_minmax_sources.csv`:
 *  - the exercise resolves in the app's own pool (a rename would otherwise orphan a sourced row);
 *  - level 1 prescribes the sourced MINIMUM;
 *  - the top rung the app will let the user climb to prescribes the sourced MAXIMUM;
 *  - a load ladder never goes backwards on the way up.
 *
 * The table is the build's own input - `tools/exercise-db/level_minmax.py` fails the build when a
 * source is missing - so a disagreement here means the app and the data have drifted apart, which
 * is exactly the defect the card was opened for.
 */
class TierALevelsTest {

    private data class Row(
        val name: String,
        val unit: String,
        val min: Double,
        val max: Double
    )

    /** A tiny CSV reader: the file's quoted source fields contain commas, so splitting is not safe. */
    private fun rows(): List<Row> {
        // Render tests run with composeApp as the working directory (they write to ../evidence).
        val csv = File("../tools/exercise-db/data/level_minmax_sources.csv")
        assertTrue("Tier A table missing at ${csv.absolutePath}", csv.exists())
        val lines = csv.readLines().filter { it.isNotBlank() }
        return lines.drop(1).map { line ->
            val cells = mutableListOf<String>()
            val cell = StringBuilder()
            var quoted = false
            for (c in line) {
                when {
                    c == '"' -> quoted = !quoted
                    c == ',' && !quoted -> {
                        cells += cell.toString()
                        cell.clear()
                    }
                    else -> cell.append(c)
                }
            }
            cells += cell.toString()
            Row(
                name = cells[0],
                unit = cells[1],
                min = cells[2].toDouble(),
                max = cells[4].toDouble()
            )
        }
    }

    private fun valueAt(entry: ProgressionEntry, level: Int, name: String): Double {
        val prescribed = ProgressionEngine.prescribedValueAtLevel(entry, level)
        assertNotNull("$name has no prescription at level $level", prescribed)
        return prescribed!!.value ?: error("$name level $level carries no value")
    }

    /**
     * Resolve a sourced name to the app's own entry.
     *
     * Two of the forty rows are renamed by the pipeline's display convention - the table says
     * "Smith Machine Romanian Deadlift" and the app shows "Romanian Deadlift (Smith Machine)"
     * (likewise the split squat) - so an exact lookup alone would report them as missing lifts
     * when they are the same rung with the same numbers. The fallback compares the same identity
     * the rename preserves: the SET of words in the name, punctuation and order ignored, and it
     * only accepts an unambiguous match so it cannot paper over a genuinely unknown exercise.
     */
    private fun resolve(name: String): ProgressionEntry? {
        ProgressionEngine.entryFor(name)?.let { return it }
        fun words(text: String) = text.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .split(" ")
            .filter { it.isNotBlank() }
            .toSet()
        val target = words(name)
        val matches = com.grafizum.repio.data.ExerciseProgression.ENTRIES.filter { entry ->
            // The app's own display names live in the catalog, not in the generated entry.
            val display = com.grafizum.repio.data.ExerciseCatalog.entryForId(entry.id)?.name
                ?: return@filter false
            words(display) == target
        }
        return matches.singleOrNull()
    }

    @Test
    fun everySourcedLadderStartsAndEndsOnItsSourcedNumbers() {
        val table = rows()
        assertEquals("the table is the owner's 40 primary lifts", 40, table.size)

        val problems = mutableListOf<String>()
        val checked = mutableListOf<String>()

        for (row in table) {
            val entry = resolve(row.name)
            if (entry == null) {
                problems += "${row.name}: not in the exercise pool (renamed?)"
                continue
            }
            if (!ProgressionEngine.isProgressionReady(entry)) {
                problems += "${row.name}: the app refuses its progression data"
                continue
            }
            if (ProgressionEngine.valueKindOf(entry) != ValueKind.LOAD) {
                // The table carries load rows only; a rep ladder cannot honour a kg minimum.
                problems += "${row.name}: built as ${ProgressionEngine.valueKindOf(entry)}, not LOAD"
                continue
            }
            val top = ProgressionEngine.effectiveMaxLevel(entry)
            val first = valueAt(entry, 1, row.name)
            val last = valueAt(entry, top, row.name)
            if (kotlin.math.abs(first - row.min) > 0.01) {
                problems += "${row.name}: level 1 is $first, table says ${row.min} (${row.unit})"
            }
            if (kotlin.math.abs(last - row.max) > 0.01) {
                problems += "${row.name}: level $top (top) is $last, table says ${row.max} (${row.unit})"
            }
            // The climb must never step back down, whatever the increments are.
            var previous = first
            for (level in 2..top) {
                val next = valueAt(entry, level, row.name)
                if (next < previous - 1e-6) {
                    problems += "${row.name}: level $level is $next, below level ${level - 1} ($previous)"
                    break
                }
                previous = next
            }
            checked += row.name
        }

        assertTrue(
            "Tier A: ${problems.size} problem(s) across ${table.size} rows\n" +
                problems.joinToString("\n"),
            problems.isEmpty()
        )
        println("Tier A verified: ${checked.size} ladders, level 1 and top rung against the sourced table")
    }
}
