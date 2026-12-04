package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performClick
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
 * MY WORKOUT'S PENCIL OPENS THE EDIT TAB, ON THAT EXERCISE'S CARD.
 *
 * Owner, 2026-12-03: *"the edit button under my workout should open the edit tab with the workout
 * expanded."* The pencil on the live level card is that button, and it used to stack the exercise
 * editor popup on top of the running session instead. Now it hands the exercise's name to the
 * parent tab, which switches to the routine and asks it to open the matching card.
 *
 * Both halves are asserted here because either one alone is not the behaviour asked for: landing on
 * the routine with nothing open, or opening a card without leaving the live view, would both pass a
 * one-sided check.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class MyWorkoutPencilOpensTheRoutineCardTest {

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
    fun tearDown() = db.close()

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

    /**
     * The live view is the only screen with the level card's pencil, so this tag is what says which
     * of the two screens is up. Card bodies cannot answer that: both screens draw the shared card,
     * and the live one opens itself.
     */
    private fun onTheLiveView() = rule.onAllNodesWithTag("level_edit").fetchSemanticsNodes().isNotEmpty()

    /**
     * A CARD IS OPEN when its level stepper is composed: [LevelStepperCard] lives inside an expanded
     * card's body (and inside the editor popup, which is ruled out separately below).
     */
    private fun aCardIsOpen() = rule.onAllNodesWithTag("level_stepper").fetchSemanticsNodes().isNotEmpty()

    private fun editorIsOpen() =
        rule.onAllNodesWithText("Edit Exercise").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun thePencilOpensTheRoutineWithThatCardExpanded() {
        rule.setContent { WorkoutTrackerTheme { WorkoutTabScreen(viewModel = viewModel) } }
        settle("the live card's pencil") { onTheLiveView() }

        rule.onAllNodesWithTag("level_edit").onFirst().performClick()

        // The popup the pencil used to open would leave this tag in place, so this wait is what
        // fails if the pencil ever goes back to stacking a dialog over the session.
        settle("the live view to give way to the routine") { !onTheLiveView() }
        settle("a routine card to open itself") { aCardIsOpen() }

        assertTrue(
            "the pencil must open the exercise's card, not just the routine tab",
            aCardIsOpen(),
        )
        // The popup the pencil used to open over the live session must not appear on the way.
        assertFalse("the pencil navigates, it does not stack a popup", editorIsOpen())
    }
}
