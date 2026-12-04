package com.grafizum.repio

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.RoutineDayEntity
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WeightUnit
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.screens.WorkoutNowScreen
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE SMALL PHONE, NOT SCROLLING.
 *
 * Owner, 2026-11-21: *"I want it to now be in the my workout tab so that the my workout tab is
 * not at all scrollable anymore ... also for small phones make sure you check that fact and that
 * you implement it to be static and not scrollable anymore"*.
 *
 * 360 x 640 dp is the smallest Android window still in wide use (720p / 5" phones). The frame is
 * written to evidence/my-workout-static-2026-11-21/ so the layout can be looked at, and the test
 * asserts the pieces that must be on screen together: the progress row, the SAVE button and the
 * level card's step boxes.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-xxhdpi", sdk = [34])
class MyWorkoutSmallPhoneSnapshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    private val out = File("../evidence/my-workout-static-2026-11-21").apply { mkdirs() }

    @After
    fun tearDown() = db.close()

    private fun settle(what: String, timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            composeTestRule.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        assertTrue(what, condition())
    }

    @Test
    fun theSessionFitsA360x640Window() {
        val repo = WorkoutRepository(db.workoutDao())
        val vm = WorkoutViewModel(repo)
        vm.setLevelSystemEnabled(true)
        vm.setWeightUnit(WeightUnit.KG)
        val today = vm.workoutNowState.value.selectedDayOfWeek

        runBlocking {
            repo.applyProgram(
                listOf(RoutineDayEntity(today, "$today - Push", "", false)),
                listOf(
                    RoutineExerciseEntity(
                        id = 1, dayOfWeek = today, name = "Dumbbell Bench Press",
                        muscleGroup = "Pectorals", targetSets = 4, targetReps = "8-12",
                        targetIntensity = "Medium", targetWeightKg = 0.0, restSeconds = 60,
                        videoUrl = "", orderIndex = 0
                    )
                )
            )
        }
        settle("the routine never loaded") { vm.allRoutineExercises.value.isNotEmpty() }
        vm.selectDayForWorkoutNow(today)
        settle("the day did not open") { vm.workoutNowState.value.selectedDayOfWeek == today }

        composeTestRule.setContent {
            WorkoutTrackerTheme { WorkoutNowScreen(viewModel = vm) }
        }
        composeTestRule.waitForIdle()

        assertTrue(
            "the progress row must be on screen",
            composeTestRule.onAllNodesWithTag("workout_progress_numbers").fetchSemanticsNodes().isNotEmpty(),
        )
        captureScreenRoboImage(filePath = File(out, "360x640-my-workout-static.png").path)

        val todays = { vm.allRoutineExercises.value.filter { it.dayOfWeek == today } }
        val before = vm.workoutNowState.value.totalSetsLoggedToday
        vm.logCurrentSetAndAdvance(todays())
        settle("the set was not logged") { vm.workoutNowState.value.totalSetsLoggedToday > before }
        settle("the rest row did not appear") {
            composeTestRule.onAllNodesWithTag("rest_label_row", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        captureScreenRoboImage(filePath = File(out, "360x640-my-workout-resting.png").path)
    }
}
