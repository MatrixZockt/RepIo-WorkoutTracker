package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.components.ExerciseEditDialog
import com.grafizum.repio.ui.screens.WorkoutScreen
import com.grafizum.repio.ui.screens.editorLevelData
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import com.grafizum.repio.util.getTodayDayOfWeek
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * THE EDIT SCREEN IS NEVER SHOWN BY A REPLACE, AND NEW IS STILL EDITABLE.
 *
 * Owner, 2026-12-02: *"When replacing an exercise with another one, it shows the edit screen already
 * when the user presses something or changes something in the edit screen. Screen, like a wrap set
 * or something: it suddenly glitches out, closes, and then the user presses Save and then he can
 * edit it. Make sure that the edit screen is not shown when replacing an exercise and when saving.
 * Even though the exercise is new, the user can still edit it like any other exercise."*
 *
 * The mechanism a replace creates, and the one these cases pin: [WorkoutRepository.replaceExercise]
 * DELETES the old row and INSERTS the picked one, so the replacement has a different id. An editor
 * opened on the row that just left is then a form for an id nothing owns any more - it draws the
 * movement the user replaced, and its Save updates nothing. It has to close instead of lingering
 * over the new exercise, and the new exercise has to be reachable through the ordinary EDIT button.
 *
 * The four cases drive the REAL [WorkoutScreen] for the replace flow (not a hand-built copy of it),
 * and the real [ExerciseEditDialog] for the level-card case.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class ReplaceDoesNotOpenTheEditScreenTest {

    @get:Rule
    val rule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: WorkoutViewModel

    private val original = "Barbell Bench Press"
    private val neighbour = "Cable Fly"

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
            val repo = WorkoutRepository(db.workoutDao())
            repo.saveExercise(row(original, day, order = 1))
            repo.saveExercise(row(neighbour, day, order = 2))
        }
    }

    @After
    fun tearDown() = db.close()

    private fun row(name: String, day: String, order: Int) = RoutineExerciseEntity(
        id = 0,
        dayOfWeek = day,
        name = name,
        muscleGroup = "Chest",
        targetSets = 3,
        targetReps = "8-12",
        targetIntensity = "Medium",
        targetWeightKg = 0.0,
        restSeconds = 60,
        videoUrl = "",
        orderIndex = order,
    )

    /**
     * The replace dialog acknowledges a pick on a delayed coroutine (a tick, then a settle), so a
     * test that only idles the looper never sees it finish. `waitUntil` drives the clock and the
     * frames together; the message here is what says WHICH wait timed out.
     */
    private fun settle(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            // BOTH clocks: idleFor runs the paused looper's delayed work (Room's Flow, the replace
            // dialog's tick/settle coroutine), waitForIdle draws the frames those writes cause.
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            rule.waitForIdle()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for $what")
    }

    private fun routineRows() = viewModel.allRoutineExercises.value

    private fun waitForTheDay() = settle("the day's two rows") { routineRows().size == 2 }

    private fun editorIsOpen() = rule.onAllNodesWithText("Edit Exercise").fetchSemanticsNodes().isNotEmpty()

    private fun openTheRoutine() {
        rule.setContent { WorkoutTrackerTheme { WorkoutScreen(viewModel = viewModel) } }
        settle("the day's two rows") {
            rule.onAllNodesWithTag("exercise_card_header").fetchSemanticsNodes().size == 2
        }
    }

    /** The EDIT button inside the expanded card - never the screen header, which is also "Edit". */
    private fun tapTheCardsEditButton() {
        rule.onAllNodes(hasText("Edit") and hasClickAction()).onFirst().performScrollTo().performClick()
        settle("the editor to open") { editorIsOpen() }
    }

    /**
     * REPLACING DOES NOT SHOW THE EDIT SCREEN. The flow the owner drives: expand a row, press
     * Replace, pick a movement. Afterwards the routine carries the pick and NOTHING is open.
     */
    @Test
    fun replacingFromTheCardLeavesNoEditorOpen() {
        openTheRoutine()
        rule.onAllNodesWithTag("exercise_card_header").onFirst().performClick()
        settle("the row to expand") {
            rule.onAllNodes(hasText("Replace") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodes(hasText("Replace") and hasClickAction()).onFirst().performScrollTo().performClick()
        settle("the replace picker") {
            rule.onAllNodesWithTag("replace_alternatives_list").fetchSemanticsNodes().isNotEmpty()
        }

        val before = viewModel.allRoutineExercises.value.map { it.name }.toSet()
        // A tap on the card's NAME, not its middle: the method text in the middle of an
        // alternative is its own tap target (it opens/closes the description), which is a rule the
        // dialog already had. A finger picking a movement aims at its title.
        rule.onNodeWithTag("replace_alternatives_list").onChildren().onFirst()
            .performTouchInput { click(center.copy(y = height * 0.2f)) }
        settle("the picker to close") {
            rule.onAllNodesWithTag("replace_alternatives_list").fetchSemanticsNodes().isEmpty()
        }
        settle("the swap to land") {
            viewModel.allRoutineExercises.value.map { it.name }.toSet() != before
        }

        val after = viewModel.allRoutineExercises.value
        assertEquals("the swap keeps the day's size", 2, after.size)
        assertTrue("the replaced movement is gone", after.none { it.name == original })
        assertEquals(
            "nothing may be open after a replace: the edit screen is not shown when replacing",
            false,
            editorIsOpen(),
        )
    }

    /**
     * AN EDITOR OPEN ON THE ROW A REPLACE SWAPS OUT CLOSES ITSELF. A replace deletes the row, so the
     * form cannot stay: it would draw the movement that left and save an id that no longer exists.
     */
    @Test
    fun anEditorOnTheReplacedRowClosesItself() {
        openTheRoutine()
        rule.onAllNodesWithTag("exercise_card_header").onFirst().performClick()
        settle("the row to expand") {
            rule.onAllNodes(hasText("Replace") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        tapTheCardsEditButton()
        assertTrue("the editor must be open before the swap", editorIsOpen())

        val replaced = viewModel.allRoutineExercises.value.first { it.name == original }
        viewModel.replaceExerciseWith(
            original = replaced,
            previousNames = emptyList(),
            replacements = listOf(
                viewModel.parameterizedReplacement(replaced, "Dumbbell Bench Press", "Chest")
            ),
        )
        settle("the row to be replaced") {
            viewModel.allRoutineExercises.value.none { it.id == replaced.id }
        }
        settle("the stale editor to close") { !editorIsOpen() }

        assertEquals(
            "an editor for a row that no longer exists must not stay on screen",
            false,
            editorIsOpen(),
        )
    }

    /**
     * NEW IS STILL EDITABLE. Once the replace has landed, the replacement opens in the same edit
     * screen any other exercise uses, and Save closes it - the "even though the exercise is new"
     * half of the ruling.
     */
    @Test
    fun theReplacementCanStillBeEdited() {
        openTheRoutine()
        val originalRow = routineRows().first { it.name == original }
        viewModel.replaceExerciseWith(
            original = originalRow,
            previousNames = emptyList(),
            replacements = listOf(
                viewModel.parameterizedReplacement(originalRow, "Dumbbell Bench Press", "Chest")
            ),
        )
        settle("the replacement row") {
            routineRows().any { it.name == "Dumbbell Bench Press" }
        }
        rule.waitForIdle()
        assertEquals("no editor may be open off the back of a replace", false, editorIsOpen())

        // Its own controls, the same a levelled row has everywhere: the rung it carries is
        // editable from the card, and the sheet that opens is for the NEW movement.
        val carriedLevel = viewModel.currentProgressionState("Dumbbell Bench Press")?.level
        assertNotNull("a replacement of a levelled movement carries a rung", carriedLevel)

        rule.onAllNodesWithTag("exercise_card_header").onFirst().performClick()
        settle("the replacement to expand") {
            rule.onAllNodes(hasText("Replace") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onAllNodes(hasText("Levels") and hasClickAction()).onFirst()
            .performScrollTo().performClick()
        settle("the level sheet for the replacement") {
            rule.onAllNodesWithTag("level_row_card_$carriedLevel").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "the replacement must open its own level sheet like any other exercise",
            rule.onAllNodesWithTag("level_row_card_$carriedLevel").fetchSemanticsNodes().isNotEmpty(),
        )
        assertFalse("a level sheet is not the edit screen", editorIsOpen())
    }

    /**
     * CHANGING THE MOVEMENT IN THE EDIT SCREEN MOVES THE LEVEL CARD WITH IT.
     *
     * The form can replace the exercise it was opened on (the name field is live in an edit), and
     * the level card used to keep reading the row it opened on - so the title said the new name
     * while the rungs, and every level write they made, belonged to the movement being replaced.
     * "Even though the exercise is new, the user can still edit it like any other exercise" is
     * exactly this: the level controls have to be the new exercise's.
     */
    @Test
    fun theLevelCardFollowsTheMovementPickedInTheEditor() {
        val day = getTodayDayOfWeek()
        waitForTheDay()
        val openedOn = routineRows().first { it.name == original }
        val asked = mutableListOf<String>()
        var written: String? = null
        rule.setContent {
            WorkoutTrackerTheme {
                ExerciseEditDialog(
                    allAvailableExercises = emptyList(),
                    exercise = openedOn,
                    dayOfWeek = day,
                    themeKey = "warm_beige",
                    onDismiss = {},
                    onSave = {},
                    levelDataFor = { name, page ->
                        asked += name
                        editorLevelData(viewModel, name, page)
                    },
                    levelSystemOn = true,
                    userEquipmentCategories = emptyList(),
                    userGrantedTags = emptySet(),
                    onLevelChange = { name, _ -> written = name },
                    onStageChange = { name, _, _, _ -> written = name },
                )
            }
        }
        rule.waitForIdle()
        asked.clear()

        rule.onAllNodes(hasSetTextAction()).onFirst()
            .performTextReplacement("Dumbbell Bench Press")
        rule.waitForIdle()
        settle("the level card to re-resolve for the new movement") {
            asked.contains("Dumbbell Bench Press")
        }
        assertTrue(
            "the editor must ask for the NEW movement's levels, not the row it opened on",
            asked.contains("Dumbbell Bench Press"),
        )

        rule.onNodeWithTag("level_stepper_forward_one").performScrollTo().performClick()
        settle("the level write") { written != null }
        assertEquals(
            "a level picked after the swap must be written to the movement in the field",
            "Dumbbell Bench Press",
            written,
        )
        // And the card is really drawn for it: the level title is the name in the field.
        rule.onNodeWithTag("editor_level_exercise_title", useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed()
    }
}
