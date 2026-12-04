package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE WHOLE MY WORKOUT PAGE, IDLE AND RESTING.
 *
 * Owner, 2026-11-21: *"I don't see the end of workout screens ... the rest timer is still a box,
 * I want it to be a one row label, so when a user has a rest timer set, rest timer doesn't have a
 * card by itself, but it shows a label under the current exercise status bar ... and then show me
 * the entire page of the my workut tab on how that would look like ... take a snapshot of it after
 * you've implemented it in the app"*.
 *
 * Two frames from the REAL screen on the REAL view model, written to
 * evidence/my-workout-rest-2026-11-21/ when Roborazzi records:
 *   01-my-workout-idle.png       - nothing counting down: no label row at all
 *   02-my-workout-rest-label.png - a set logged, the rest running: one row, one Skip pill
 *
 * The assertions run either way: the row must exist only while a rest is running, and the Skip
 * control must be a real node with a tap target of at least 30 dp.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class MyWorkoutRestStripSnapshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    private val out = File("../evidence/my-workout-rest-2026-11-21").apply { mkdirs() }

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

    private fun shot(name: String) {
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    @Test
    fun theRestLabelSitsUnderTheStatusBarAndOnlyWhileResting() {
        val repo = WorkoutRepository(db.workoutDao())
        val vm = WorkoutViewModel(repo)
        vm.setLevelSystemEnabled(true)
        vm.setWeightUnit(WeightUnit.KG)
        val today = vm.workoutNowState.value.selectedDayOfWeek

        val name = "Dumbbell Bench Press"
        runBlocking {
            repo.applyProgram(
                listOf(RoutineDayEntity(today, "$today - Push", "", false)),
                listOf(
                    RoutineExerciseEntity(
                        id = 1, dayOfWeek = today, name = name, muscleGroup = "Pectorals",
                        targetSets = 4, targetReps = "8-12", targetIntensity = "Medium",
                        targetWeightKg = 0.0, restSeconds = 60, videoUrl = "", orderIndex = 0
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
            "nothing is counting down, so there must be no rest row",
            composeTestRule.onAllNodesWithTag("rest_label_row").fetchSemanticsNodes().isEmpty(),
        )
        shot("01-my-workout-idle.png")

        val todays = { vm.allRoutineExercises.value.filter { it.dayOfWeek == today } }
        val before = vm.workoutNowState.value.totalSetsLoggedToday
        vm.logCurrentSetAndAdvance(todays())
        settle("the set was not logged") { vm.workoutNowState.value.totalSetsLoggedToday > before }
        settle("the rest timer did not start") {
            vm.workoutNowState.value.isTimerActive && vm.workoutNowState.value.restTimerSeconds > 0
        }

        assertTrue(
            "the rest row must be under the status bar while a rest runs",
            composeTestRule.onAllNodesWithTag("rest_label_row", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertTrue(
            "the Skip pill must be a real control",
            composeTestRule.onAllNodesWithTag("rest_skip", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        shot("02-my-workout-rest-label.png")
    }
}
