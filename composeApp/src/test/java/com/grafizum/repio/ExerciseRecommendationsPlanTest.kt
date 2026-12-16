package com.grafizum.repio

import com.grafizum.repio.data.WorkoutTemplates
import com.grafizum.repio.ui.components.recommendedExercisesForDay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure tests for the week-plan recommendation filter (no Compose, no database). */
class ExerciseRecommendationsPlanTest {

    private val fiveDayWeek = listOf("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY")
    private val allPool = WorkoutTemplates.getAllExerciseNames().toList()

    private fun topicsOf(result: List<String>): List<String> = result.map {
        WorkoutTemplates.getTopicForMuscle(WorkoutTemplates.getMuscleGroupForExercise(it))
    }

    @Test
    fun aPushDaySkipsWhatIsAlreadySavedAndStaysOnPushMuscles() {
        val result = recommendedExercisesForDay(
            inUseNames = setOf("Barbell Bench Press"),
            allAvailableExercises = allPool,
            equipmentCategories = emptyList(),
            grantedTags = null,
            limit = 4,
            dayOfWeek = "MONDAY",
            selectedDays = fiveDayWeek
        )
        assertTrue("a push day must produce suggestions", result.isNotEmpty())
        assertFalse(result.contains("Barbell Bench Press"))
        assertTrue(topicsOf(result).all { it in setOf("Chest", "Shoulders", "Arms") })
    }

    @Test
    fun aPullDayRecommendsPullMuscles() {
        val result = recommendedExercisesForDay(
            inUseNames = emptySet(),
            allAvailableExercises = allPool,
            equipmentCategories = emptyList(),
            grantedTags = null,
            limit = 4,
            dayOfWeek = "TUESDAY",
            selectedDays = fiveDayWeek
        )
        assertTrue("a pull day must produce suggestions", result.isNotEmpty())
        val muscles = result.map { WorkoutTemplates.getMuscleGroupForExercise(it) }
        assertTrue("pull recommendations must stay on pull muscles: $muscles", muscles.all {
            it in setOf("Lats", "Upper Traps", "Rear Deltoids", "Biceps")
        })
    }

    @Test
    fun theChosenBodyPartsFilterTheSuggestions() {
        val result = recommendedExercisesForDay(
            inUseNames = emptySet(),
            allAvailableExercises = allPool,
            equipmentCategories = emptyList(),
            grantedTags = null,
            limit = 4,
            dayOfWeek = "MONDAY",
            selectedDays = fiveDayWeek,
            chosenBodyParts = listOf("Chest")
        )
        assertTrue("chest is chosen, so a push day must offer chest work", result.isNotEmpty())
        assertTrue(result.all { WorkoutTemplates.getMuscleGroupForExercise(it) == "Pectorals" })
    }

    @Test
    fun theDayCountChangesTheDayPlan() {
        val fourDay = recommendedExercisesForDay(
            inUseNames = emptySet(),
            allAvailableExercises = allPool,
            equipmentCategories = emptyList(),
            grantedTags = null,
            limit = 4,
            dayOfWeek = "MONDAY",
            selectedDays = listOf("MONDAY", "TUESDAY", "THURSDAY", "FRIDAY")
        )
        assertTrue(
            "the first day of a 4-day week is upper, so it includes back work: ${topicsOf(fourDay)}",
            topicsOf(fourDay).contains("Back")
        )
    }

    @Test
    fun aRestDayGetsNoRecommendations() {
        val result = recommendedExercisesForDay(
            inUseNames = emptySet(),
            allAvailableExercises = allPool,
            equipmentCategories = emptyList(),
            grantedTags = null,
            limit = 4,
            dayOfWeek = "SUNDAY",
            selectedDays = fiveDayWeek
        )
        assertTrue("a day the saved week does not train is a rest day", result.isEmpty())
    }

    @Test
    fun suggestionsRespectTheUsersGrantedKit() {
        val result = recommendedExercisesForDay(
            inUseNames = emptySet(),
            allAvailableExercises = listOf("Barbell Bench Press", "Push-Up"),
            equipmentCategories = listOf("Dumbbell"),
            grantedTags = null,
            limit = 4,
            dayOfWeek = "MONDAY",
            selectedDays = fiveDayWeek
        )
        assertTrue("a dumbbell-only kit must not be offered a barbell movement", result.isEmpty())
    }
}
