package com.grafizum.repio

import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.WorkoutTemplates
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * DROPPED FOR MEN (owner, 2026-11-20): "Drop the bench dip and have it swapped with triceps
 * extension". Bench Dips leave a man's plan entirely - even with a full gym, where nothing would
 * block them - and the first triceps movement his kit allows takes their place. A woman's card,
 * and the "not given" default that every older plan and every fixture uses, are untouched.
 */
class SexExerciseSwapTest {

    @Before
    fun setUp() {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile.REFERENCE
    }

    @After
    fun tearDown() {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile.REFERENCE
    }

    @Test
    fun aManIsGivenATricepsExtensionInsteadOfBenchDips() {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile(ProgressionEngine.Sex.MALE, null)

        assertEquals("Dumbbell Tricep Extension", WorkoutTemplates.sexSwapFor("Bench Dips"))
        // The swap happens at the equipment gate, so no other kit rule can hand it back.
        assertEquals(
            "Dumbbell Tricep Extension",
            WorkoutTemplates.substituteExercise("Bench Dips", emptyList())
        )
    }

    @Test
    fun aWomanKeepsBenchDips() {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile(ProgressionEngine.Sex.FEMALE, null)

        assertNull(WorkoutTemplates.sexSwapFor("Bench Dips"))
        assertEquals("Bench Dips", WorkoutTemplates.substituteExercise("Bench Dips", emptyList()))
    }

    @Test
    fun notGivenTheSexChangesNothing() {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile(ProgressionEngine.Sex.NOT_GIVEN, null)

        assertNull(WorkoutTemplates.sexSwapFor("Bench Dips"))
        assertEquals("Bench Dips", WorkoutTemplates.substituteExercise("Bench Dips", emptyList()))
    }

    @Test
    fun theSwapOnlyTouchesTheNamedMovement() {
        ProgressionEngine.profile = ProgressionEngine.LifterProfile(ProgressionEngine.Sex.MALE, null)

        assertNull(WorkoutTemplates.sexSwapFor("Barbell Bench Press"))
        assertEquals(
            "Barbell Bench Press",
            WorkoutTemplates.substituteExercise("Barbell Bench Press", emptyList())
        )
    }
}
