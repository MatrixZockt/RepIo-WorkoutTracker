package com.grafizum.repio

import com.grafizum.repio.data.ExerciseCatalog
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.SexTypical
import com.grafizum.repio.data.WorkoutTemplates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE SEX RULE IS A PREFERENCE, NOT A FILTER.
 *
 * Owner, 2026-11-21 (first pass): *"for every exercise where the Male is chosen … I don't want to
 * see a male trying to do yoga"*. Then, correcting the strictness: *"I don't want it to be so
 * strict … only propose for the week when creating it, exercises that mostly females would do …
 * It shouldn't force the exercise to be only for male but if there would be an exercise for female
 * usually that a male gender sees then would be covered to be a male exercise not a female one"*.
 *
 * So the rule now reorders a part's candidates (typical → neutral → opposite) and the generator
 * takes the head of that list. These cases hold the three properties that matter: the week LEANS,
 * the week keeps the same shape (same days, same number of slots, every part still trained), and a
 * profile with no sex given is untouched.
 */
class SexTypicalGeneratorTest {

    @After
    fun reset() {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile.REFERENCE
    }

    private fun asSex(sex: ProgressionEngine.Sex) {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile(sex, null)
    }

    private fun weekOf(sex: ProgressionEngine.Sex): List<String> {
        asSex(sex)
        return WorkoutTemplates.generateEngineProgram(
            selectedDays = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "FRIDAY", "SATURDAY")
        ).exercises.map { it.name }
    }

    private fun leaning(name: String) = SexTypical.leaningOf(name)

    /** Both lists have to be real, or the preference has nothing to prefer. */
    @Test
    fun theClassificationIsNotVacuous() {
        val female = ExerciseCatalog.NAMES.filter { leaning(it) == SexTypical.Leaning.FEMALE }
        val male = ExerciseCatalog.NAMES.filter { leaning(it) == SexTypical.Leaning.MALE }
        assertTrue("no movement reads as female-typical", female.size > 20)
        assertTrue("no movement reads as male-typical", male.size > 20)
        assertTrue(
            "the families are not discriminating: " +
                (female + male).mapNotNull { SexTypical.familyOf(it) }.toSet(),
            (female + male).mapNotNull { SexTypical.familyOf(it) }.toSet().size >= 4
        )
        assertEquals(
            "a bodyweight squat belongs to both sexes",
            SexTypical.Leaning.NEUTRAL,
            leaning("Bodyweight Squat")
        )
        assertEquals(
            "a barbell bench press is ordinary for both and must stay neutral",
            SexTypical.Leaning.NEUTRAL,
            leaning("Barbell Bench Press")
        )
        assertEquals(
            "the loaded barbell squat is at the heavy end",
            SexTypical.Leaning.MALE,
            leaning("Barbell Back Squat")
        )
        assertEquals("the owner's own example", SexTypical.Leaning.FEMALE, leaning("Bench Dips"))
        // The false positive that classifying by keyword invites: a tricep kickback is not a
        // glute-toning movement, and treating it as one removes arm work from every male plan.
        assertEquals(
            "a tricep kickback is not a female-typical movement",
            SexTypical.Leaning.NEUTRAL,
            leaning("Dumbbell Tricep Kickback")
        )
        assertEquals(SexTypical.Leaning.FEMALE, leaning("Cable Glute Kickback"))
        assertEquals("barbell strength is male-typical", SexTypical.Leaning.MALE, leaning("Barbell Deadlift"))
        assertEquals("and a bodyweight push-up is neither", SexTypical.Leaning.NEUTRAL, leaning("Push-Up"))
    }

    /** The rule itself: a reorder that keeps every candidate. */
    @Test
    fun thePreferenceReordersButDropsNothing() {
        val pool = listOf("Push-Up", "Child's Pose", "Barbell Deadlift", "Crunches")

        asSex(ProgressionEngine.Sex.MALE)
        val maleOrder = WorkoutTemplates.sexPreferredOrder(pool)
        assertEquals("nothing may be dropped", pool.sorted(), maleOrder.sorted())
        assertEquals("typical first", "Barbell Deadlift", maleOrder.first())
        assertEquals(
            "the opposite-typical movement is last, not gone",
            "Child's Pose",
            maleOrder.last()
        )

        asSex(ProgressionEngine.Sex.FEMALE)
        val femaleOrder = WorkoutTemplates.sexPreferredOrder(pool)
        assertEquals(pool.sorted(), femaleOrder.sorted())
        assertEquals("typical first, the other way round", "Child's Pose", femaleOrder.first())

        asSex(ProgressionEngine.Sex.NOT_GIVEN)
        assertEquals("no sex given means no reorder at all", pool, WorkoutTemplates.sexPreferredOrder(pool))
    }

    /** A male week is built mostly of what men mostly do — and is still a full week. */
    @Test
    fun aMaleWeekLeansMaleAndKeepsItsShape() {
        val neutral = weekOf(ProgressionEngine.Sex.NOT_GIVEN)
        val male = weekOf(ProgressionEngine.Sex.MALE)

        assertEquals("the week changed length", neutral.size, male.size)
        val opposite = male.count { leaning(it) == SexTypical.Leaning.FEMALE }
        assertTrue(
            "a male week still leans female: $opposite of ${male.size} exercises",
            opposite * 100 <= male.size * 15
        )
        assertTrue(
            "the preference did nothing at all - the male week is identical to the neutral one",
            male.sorted() != neutral.sorted()
        )
    }

    /** And the same the other way round. */
    @Test
    fun aFemaleWeekLeansFemaleAndKeepsItsShape() {
        val neutral = weekOf(ProgressionEngine.Sex.NOT_GIVEN)
        val female = weekOf(ProgressionEngine.Sex.FEMALE)

        assertEquals("the week changed length", neutral.size, female.size)
        // A quarter is the honest ceiling: the day's MAIN lift comes from the goal template rather
        // than the part pool (a deadlift day leads with a deadlift whoever you are), so what the
        // preference controls is the rest of the day.
        val opposite = female.count { leaning(it) == SexTypical.Leaning.MALE }
        assertTrue(
            "a female week still leans male: $opposite of ${female.size} exercises",
            opposite * 100 <= female.size * 25
        )
        assertTrue(
            "the preference did nothing at all - the female week is identical to the neutral one",
            female.sorted() != neutral.sorted()
        )
    }

    /** "Other" in the setup means the generator behaves exactly as it always has. */
    @Test
    fun aProfileWithoutASexChangesNothing() {
        val a = weekOf(ProgressionEngine.Sex.NOT_GIVEN)
        val b = weekOf(ProgressionEngine.Sex.NOT_GIVEN)
        assertEquals("the neutral build is not deterministic, so this proves nothing", b, a)
        ProgressionEngine.profile = ProgressionEngine.LifterProfile.REFERENCE
        val c = WorkoutTemplates.generateEngineProgram(
            selectedDays = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "FRIDAY", "SATURDAY")
        ).exercises.map { it.name }
        assertEquals("the reference profile is not the neutral one", a, c)
    }
}
