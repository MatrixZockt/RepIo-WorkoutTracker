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
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ABOUT YOU (owner, 2026-11-11): sex and bodyweight personalise the load ladders,
 * and every level carries the Strength Level tier it reaches. Swept over the pool,
 * for both sexes, because a profile that broke one row's grid would ship a weight
 * nobody can load.
 */
class LifterProfileTest {

    @After
    fun resetProfile() {
        ProgressionEngine.profile = LifterProfile.REFERENCE
    }

    private fun entry(name: String) = checkNotNull(ProgressionEngine.entryFor(name)) { "$name left the pool" }

    private val kgRows = ExerciseProgression.ENTRIES.filter {
        ProgressionEngine.isProgressionReady(it) &&
            ProgressionEngine.valueKindOf(it) == ValueKind.LOAD &&
            it.unit.startsWith("kg") && it.unit != "kg_total_load" &&
            it.ceiling?.load != null
    }

    @Test
    fun notGivenIsExactlyTheReferenceLifter() {
        val dl = entry("Barbell Deadlift")
        ProgressionEngine.profile = LifterProfile(Sex.NOT_GIVEN, null)
        assertEquals(dl.ceiling!!.load, ProgressionEngine.ceilingLoad(dl))
        assertEquals(20.0, ProgressionEngine.floorLoad(dl)!!, 1e-9)
        ProgressionEngine.profile = LifterProfile(Sex.MALE, null)
        assertEquals(dl.ceiling!!.load, ProgressionEngine.ceilingLoad(dl))
    }

    @Test
    fun aWomansDeadliftClimbsFromTheFifteenKiloBarToTheFemaleTop() {
        val dl = entry("Barbell Deadlift")
        ProgressionEngine.profile = LifterProfile(Sex.FEMALE, null)
        assertEquals(15.0, ProgressionEngine.floorLoad(dl)!!, 1e-9)
        assertEquals(dl.ceiling!!.femaleLoad!!, ProgressionEngine.ceilingLoad(dl)!!, 1e-9)
        assertEquals(15.0, ProgressionEngine.valueAtLevelWithCeiling(dl, 1)!!, 1e-9)
        val max = ProgressionEngine.effectiveMaxLevel(dl)
        assertEquals(dl.ceiling!!.femaleLoad!!, ProgressionEngine.valueAtLevelWithCeiling(dl, max)!!, 1e-9)
        // ...and her starts and cap are shares of HER top, not his.
        val hard = ProgressionEngine.startingPrescription(dl, Difficulty.HARD)!!.value!!
        assertTrue("a woman's hard deadlift ($hard) is lighter than the man's", hard < 72.5)
    }

    @Test
    fun everyKilogramRowStaysOnItsGridForBothSexesAndABodyweight() {
        val offenders = mutableListOf<String>()
        for (profile in listOf(
            LifterProfile(Sex.FEMALE, null), LifterProfile(Sex.FEMALE, 55.0),
            LifterProfile(Sex.MALE, 100.0), LifterProfile(Sex.NOT_GIVEN, 62.0),
        )) {
            ProgressionEngine.profile = profile
            for (row in kgRows) {
                val (base, step) = ProgressionEngine.constantStepLadder(row) ?: continue
                val top = ProgressionEngine.ceilingLoad(row)!!
                val k = (top - base) / step
                if (kotlin.math.abs(k - Math.round(k)) > 1e-6) offenders += "$profile ${row.slug}: top $top off the $step grid from $base"
                if (top < base + 3 * step - 1e-6) offenders += "$profile ${row.slug}: fewer than four rungs"
                val cap = ProgressionEngine.hardCapLevel(row)
                val atCap = ProgressionEngine.valueAtLevelWithCeiling(row, cap)!!
                if (atCap > top * ProgressionEngine.ABSOLUTE_MAX_OVER_MAX + 1e-6) offenders += "$profile ${row.slug}: cap $atCap past the absolute ceiling of $top"
            }
        }
        assertEquals(emptyList<String>(), offenders.take(10))
    }

    @Test
    fun aHeavierLifterGetsAHeavierTopAndALighterOneALighterTop() {
        val squat = entry("Barbell Back Squat")
        ProgressionEngine.profile = LifterProfile(Sex.MALE, 80.0)
        val reference = ProgressionEngine.ceilingLoad(squat)!!
        ProgressionEngine.profile = LifterProfile(Sex.MALE, 100.0)
        val heavy = ProgressionEngine.ceilingLoad(squat)!!
        ProgressionEngine.profile = LifterProfile(Sex.MALE, 60.0)
        val light = ProgressionEngine.ceilingLoad(squat)!!
        assertEquals("80 kg is the reference lifter", squat.ceiling!!.load!!, reference, 1e-9)
        assertTrue("$light < $reference < $heavy", light < reference && reference < heavy)
        // Sub-linear: 25 % more bodyweight is ~16 % more strength, never 25 %.
        assertTrue(heavy < reference * 1.2)
    }

    @Test
    fun aWomansPushUpCeilingFollowsStrengthLevelsOwnRatio() {
        val pushUp = entry("Push-Up")
        assertEquals(42, ProgressionEngine.repCeilingFor(pushUp))
        ProgressionEngine.profile = LifterProfile(Sex.FEMALE, null)
        // 31 / 60 reps on strengthlevel.com, x 42 = 21.7 -> 22.
        assertEquals(22, ProgressionEngine.repCeilingFor(pushUp))
    }

    @Test
    fun theMaxLevelIsAdvancedTheCapIsEliteAndTiersNeverGoBackwards() {
        for (profile in listOf(LifterProfile.REFERENCE, LifterProfile(Sex.FEMALE, null))) {
            ProgressionEngine.profile = profile
            val offenders = mutableListOf<String>()
            for (row in ExerciseProgression.ENTRIES.filter { ProgressionEngine.isProgressionReady(it) }) {
                val max = ProgressionEngine.effectiveMaxLevel(row)
                val cap = ProgressionEngine.hardCapLevel(row)
                val tiers = (1..cap).map { ProgressionEngine.strengthTierAt(row, it) }
                if (tiers.any { it == null }) { offenders += "${row.slug}: a level has no tier"; continue }
                if (tiers[max - 1] != StrengthTier.ADVANCED) offenders += "${row.slug}: max level is ${tiers[max - 1]}"
                if (cap > max && tiers.last() != StrengthTier.ELITE) offenders += "${row.slug}: cap level is ${tiers.last()}"
                if (tiers.zipWithNext().any { (a, b) -> b!!.ordinal < a!!.ordinal }) offenders += "${row.slug}: tiers go backwards"
                if (tiers.first() == StrengthTier.ADVANCED && max > 1) offenders += "${row.slug}: level 1 is already advanced"
            }
            assertEquals("$profile", emptyList<String>(), offenders.take(10))
        }
    }

    @Test
    fun theDeadliftShowsAllFiveTiersAtStrengthLevelsBoundaries() {
        val dl = entry("Barbell Deadlift")
        val cap = ProgressionEngine.hardCapLevel(dl)
        val tiers = (1..cap).map { ProgressionEngine.strengthTierAt(dl, it)!! }.toSet()
        assertEquals(StrengthTier.entries.toSet(), tiers)
        // Novice starts at Strength Level's novice/advanced ratio (119 / 196) of the
        // 135 kg top = 82 kg -> the first rung at or above it, 82.5 kg.
        val firstNovice = (1..cap).first { ProgressionEngine.strengthTierAt(dl, it) == StrengthTier.NOVICE }
        assertEquals(82.5, ProgressionEngine.valueAtLevelWithCeiling(dl, firstNovice)!!, 1e-9)
    }
}
