package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.screens.WorkoutTabScreen
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.util.getTodayDayOfWeek
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * MY WORKOUT'S EDIT PENCIL OPENS THE EDIT EXERCISE POPUP.
 *
 * Owner, 2026-12-16: *"the edit button shouldnt open the edit in the my workout tab but instead
 * the popup that the edit button INSIDE the my workout tab also does."* The pencil on the live
 * level card opens the same Edit Exercise popup the expanded routine card's Edit button opens,
 * and the live view stays underneath.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class MyWorkoutPencilOpensTheEditPopupTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: WorkoutViewModel

    private val only = "Barbell Bench Press"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = WorkoutViewModel(WorkoutRepository(db.workoutDao()))
        viewModel.setLevelSystemEnabled(true)
        val day = getTodayDayOfWeek()
        kotlinx.coroutines.runBlocking {
            WorkoutRepository(db.workoutDao()).saveExercise(
                RoutineExerciseEntity(
                    id = 0,
                    dayOfWeek = day,
                    name = only,
                    muscleGroup = "Chest",
                    targetSets = 3,
                    targetReps = "8-12",
                    targetIntensity = "Medium",
                    targetWeightKg = 0.0,
                    restSeconds = 60,
                    videoUrl = "",
                    orderIndex = 1,
                )
            )
        }
    }

    @After
    fun tearDown() {
        // Let the flows and frames settle before closing Room, or a late query
        // raises "connection is closed" into the next test in the same JVM.
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()
        rule.waitForIdle()
        db.close()
    }

    /** Room's Flow and the animation frames need both clocks driven; the message names the wait. */
    private fun settle(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            rule.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what\n" + rule.onRoot().printToString())
    }

    private fun onTheLiveView() = rule.onAllNodesWithTag("level_edit").fetchSemanticsNodes().isNotEmpty()

    private fun editorIsOpen() =
        rule.onAllNodesWithText("Edit Exercise").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun thePencilOpensTheEditPopupOverTheLiveView() {
        rule.setContent { WorkoutTrackerTheme { WorkoutTabScreen(viewModel = viewModel) } }
        settle("the live card's pencil") { onTheLiveView() }

        rule.onAllNodesWithTag("level_edit").onFirst().performClick()

        settle("the Edit Exercise popup to open") { editorIsOpen() }
        assertTrue("the pencil must open the Edit Exercise popup", editorIsOpen())
        assertTrue("the live workout view stays underneath", onTheLiveView())
        // The popup title is the editor's, not the routine editor's own screen.
        assertFalse(
            "the routine day list must not replace the live view",
            rule.onAllNodesWithTag("workout_day_list").fetchSemanticsNodes().isNotEmpty(),
        )
    }
}
