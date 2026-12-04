package com.grafizum.repio

import com.grafizum.repio.data.ExerciseProgression
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.Difficulty
import com.grafizum.repio.data.ProgressionEngine.LifterProfile
import com.grafizum.repio.data.ProgressionEngine.Sex
import com.grafizum.repio.data.ProgressionEngine.StrengthTier
import com.grafizum.repio.data.ProgressionEngine.ValueKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * EASY MEANS EASY ON EVERY EXERCISE (owner, 2026-11-12: the user must not "start at 60
 * kilograms which is hard even though he put easy").
 *
 * The audit behind this found three families starting above the difficulty the user picked:
 * 33 coach-reviewed weighted lifts opened Easy on level 2 (they took the bodyweight rep rule),
 * every timed row opened Hard on its TOP level (the Advanced tier), and the 3-rung skill
 * ladders did the same. The rule now, swept over the whole pool for both sexes:
 *  - a difficulty never starts above its tier: Easy in Beginner, Medium no higher than Novice,
 *    Hard no higher than Intermediate (level 1 is exempt: nothing lighter exists);
 *  - a weighted lift's Easy start is its lightest weight, level 1;
 *  - Easy <= Medium <= Hard, and the prescribed value is the start level's own value.
 */
class StartTierTest {

    @After
    fun resetProfile() {
        ProgressionEngine.profile = LifterProfile.REFERENCE
    }

    private val limit = mapOf(
        Difficulty.EASY to StrengthTier.BEGINNER,
        Difficulty.MEDIUM to StrengthTier.NOVICE,
        Difficulty.HARD to StrengthTier.INTERMEDIATE,
    )

    @Test
    fun noDifficultyStartsAboveItsTierOnAnyExercise() {
        for (profile in listOf(LifterProfile.REFERENCE, LifterProfile(Sex.FEMALE, 60.0))) {
            ProgressionEngine.profile = profile
            val offenders = mutableListOf<String>()
            for (entry in ExerciseProgression.ENTRIES.filter { ProgressionEngine.isProgressionReady(it) }) {
                val levels = Difficulty.entries.map { d ->
                    val start = ProgressionEngine.startingPrescription(entry, d)
                    if (start == null) { offenders += "${entry.slug} $d: no start"; return@map 0 }
                    val tier = ProgressionEngine.strengthTierAt(entry, start.level)
                    if (start.level > 1 && tier != null && tier.ordinal > limit.getValue(d).ordinal) {
                        offenders += "${entry.slug} $d: level ${start.level} is $tier"
                    }
                    val own = ProgressionEngine.valueAtLevelWithCeiling(entry, start.level)
                    if (own != null && start.value != null && kotlin.math.abs(own - start.value!!) > 1e-9) {
                        offenders += "${entry.slug} $d: value ${start.value} is not level ${start.level}'s $own"
                    }
                    start.level
                }
                if (levels != levels.sorted()) offenders += "${entry.slug}: starts $levels go backwards"
                if (ProgressionEngine.valueKindOf(entry) == ValueKind.LOAD && levels.first() != 1) {
                    offenders += "${entry.slug}: Easy opens on level ${levels.first()}, not the lightest weight"
                }
            }
            assertEquals("$profile", emptyList<String>(), offenders.take(15))
        }
    }

    @Test
    fun aTimedStretchNoLongerStartsHardOnItsTopHold() {
        val stretch = checkNotNull(ExerciseProgression.ENTRIES.firstOrNull { it.slug == "banded_hamstring_stretch" })
        val max = ProgressionEngine.effectiveMaxLevel(stretch)
        val hard = ProgressionEngine.startingPrescription(stretch, Difficulty.HARD)!!
        assert(hard.level < max) { "Hard opens on the top hold (level ${hard.level} of $max)" }
        assertEquals(1, ProgressionEngine.startingPrescription(stretch, Difficulty.EASY)!!.level)
    }
}
