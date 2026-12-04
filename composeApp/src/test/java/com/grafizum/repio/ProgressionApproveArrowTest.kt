package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.RoutineDayEntity
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WeightUnit
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.screens.WorkoutNowScreen
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * APPROVING A PROGRESSION, and what the live card shows afterwards.
 *
 * The reopen arrow was added for the DECLINED offer ("so that the user knows
 * technically he could progress if he so wants to"). Accepting is a different
 * act: the routine row is rewritten to the target movement and that movement
 * starts at its own first level, so the card has nothing above it to offer.
 * This test drives the real flow to see which of the two the card reports.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class ProgressionApproveArrowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    @After
    fun tearDown() = db.close()

    private fun settle(what: String, timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        assertTrue(what, condition())
    }

    @Test
    fun approvingSwapsTheMovementAndLeavesNothingToReopen() {
        val repo = WorkoutRepository(db.workoutDao())
        val vm = WorkoutViewModel(repo)
        vm.setLevelSystemEnabled(true)
        vm.setWeightUnit(WeightUnit.KG)
        val today = vm.workoutNowState.value.selectedDayOfWeek

        val name = "Dumbbell Bench Press"
        val entry = ProgressionEngine.entryFor(name)!!
        val offerLevel = ProgressionEngine.progressionOfferLevels(entry, vm.weightUnit.value).min()
        val topStage = ProgressionEngine.patternLength(entry)
        val sets = ProgressionEngine.prescribedReps(entry, offerLevel, topStage)!!.size

        runBlocking {
            repo.applyProgram(
                listOf(RoutineDayEntity(today, "$today - Push", "", false)),
                listOf(
                    RoutineExerciseEntity(
                        id = 1, dayOfWeek = today, name = name, muscleGroup = "Pectorals",
                        targetSets = sets, targetReps = "8-12", targetIntensity = "Medium",
                        targetWeightKg = 0.0, restSeconds = 60, videoUrl = "", orderIndex = 0
                    )
                )
            )
        }
        settle("the routine never loaded") { vm.allRoutineExercises.value.size == 1 }

        vm.setExerciseStateFromEditor(name, offerLevel, topStage)
        vm.commitExerciseEditPass(name)
        vm.selectDayForWorkoutNow(today)
        settle("the level did not land") { vm.currentProgressionState(name)?.level == offerLevel }

        composeTestRule.setContent {
            WorkoutTrackerTheme { WorkoutNowScreen(viewModel = vm) }
        }
        composeTestRule.waitForIdle()

        repeat(sets) {
            val before = vm.workoutNowState.value.totalSetsLoggedToday
            vm.logCurrentSetAndAdvance(vm.allRoutineExercises.value.filter { it.dayOfWeek == today })
            settle("a set was not logged") { vm.workoutNowState.value.totalSetsLoggedToday > before }
        }
        settle("the workout did not finish") { vm.workoutNowState.value.isWorkoutCompleted }
        // NO SCREEN BY ITSELF (owner, 2026-11-21: *"instead of showing a big progress
        // screen at the end multiple times, simply add a label saying the next time u do
        // the exercise x, u can tap on the arrow button"*). Finishing the workout lists
        // the offer as one line; the screen only opens when the user asks for it.
        settle("the progression line never appeared") {
            composeTestRule.onAllNodesWithTag("progression_hint").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(
            "finishing a workout must not open the full screen by itself",
            0,
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().size,
        )

        println("BEFORE: row=$name arrow=${composeTestRule.onAllNodesWithTag("progression_arrow_up").fetchSemanticsNodes().size}")

        // The line is the same door one tap early, so the approval flow is unchanged.
        composeTestRule.onNodeWithTag("progression_hint").performClick()
        settle("the line did not open the offer") {
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().isNotEmpty()
        }

        // APPROVE the offer.
        composeTestRule.onNodeWithTag("progression_start").performClick()
        settle("the screen did not close") {
            composeTestRule.onAllNodesWithTag("progression_screen").fetchSemanticsNodes().isEmpty()
        }

        // The rewrite runs on the view model's own scope, so it lands a frame or
        // two after the screen closes.
        settle("the routine row was never rewritten to the accepted movement", 8_000) {
            vm.allRoutineExercises.value.none { it.name == name }
        }
        val rows = vm.allRoutineExercises.value.filter { it.dayOfWeek == today }.map { it.name }
        val accepted = rows.first()
        val arrows = composeTestRule.onAllNodesWithTag("progression_arrow_up").fetchSemanticsNodes().size
        println(
            "AFTER APPROVING: rows=$rows state=${vm.currentProgressionState(accepted)} " +
                "pending=${vm.isProgressionAvailable(accepted)} reopenable=${vm.canReopenProgression(accepted)} " +
                "arrows=$arrows"
        )
        assertTrue("the day must now carry the accepted movement", rows.none { it == name })
        // The arrow is the way back into an offer the user did NOT take. Approving
        // takes it: the row is now the new movement, at its own first level, so
        // there is nothing above it to reopen and no arrow to draw.
        assertEquals("an approved offer leaves nothing to reopen", 0, arrows)
    }
}
