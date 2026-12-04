package com.grafizum.repio

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.grafizum.repio.data.AppDatabase
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.data.WorkoutRepository
import com.grafizum.repio.ui.components.ExerciseEditDialog
import com.grafizum.repio.ui.screens.editorLevelData
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * AN EXERCISE THE USER HAS NEVER LEVELLED, opened in the edit screen, must still offer its levels.
 *
 * Owner, 2026-11-23 (board task_1e1q3p0e4m124k1p6d5i3l2y): *"When an exercise is new, the user cant
 * change its level in the edit screen. Fix that too"*.
 *
 * A "new" row is one the routine carries but the user has never picked a rung for, so
 * `storedProgressionLevel` answers null and every surface that prints a level is showing the one
 * the SETUP DIFFICULTY would start it at (see `currentProgressionState`). That distinction is the
 * whole suspect: a screen that treats "no stored level" as "no level" draws nothing to change,
 * while a screen that treats it as "this is the level you would start at" draws the stepper and
 * writes the first choice.
 */
@RunWith(RobolectricTestRunner::class)
// A PHONE'S OWN GEOMETRY, not Robolectric's 320x470 default: the editor is a scrolling form, so
// "is the level card on screen" is a question about a screen size. Measured at 411x891 dp the card
// sits at y=402..780 dp and every control is inside the dialog.
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class NewExerciseLevelEditTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var db: AppDatabase
    private lateinit var viewModel: WorkoutViewModel

    /** A pool movement with a rep ladder, and one this test never gives a stored level. */
    private val exercise = "Push-Up"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        viewModel = WorkoutViewModel(WorkoutRepository(db.workoutDao()))
        viewModel.setLevelSystemEnabled(true)
    }

    @After
    fun tearDown() = db.close()

    private fun settle(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        assertTrue("timed out waiting for $what", condition())
    }

    private fun seedUnlevelledRow(): RoutineExerciseEntity {
        val row = RoutineExerciseEntity(
            // ZERO, not an invented id: [WorkoutRepository.saveExercise] inserts at 0 and UPDATES
            // at anything else, so an explicit id in an in-memory database updated a row that did
            // not exist, wrote nothing, and left the test timing out on its own seed.
            id = 0L,
            dayOfWeek = "Monday",
            name = exercise,
            muscleGroup = "Chest",
            targetSets = 3,
            targetReps = "8-12",
            targetIntensity = "Medium",
            targetWeightKg = 0.0,
            restSeconds = 60,
            videoUrl = "",
            orderIndex = 0,
        )
        viewModel.saveExercise(row)
        settle("$exercise must be on the routine") {
            viewModel.allRoutineExercises.value.any { it.name == exercise }
        }
        return row
    }

    private fun renderEditor(row: RoutineExerciseEntity, onLevel: (String, Int) -> Unit = { _, _ -> }) {
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                ExerciseEditDialog(
                    allAvailableExercises = emptyList(),
                    exercise = row,
                    dayOfWeek = row.dayOfWeek,
                    themeKey = "warm_beige",
                    onDismiss = {},
                    onSave = {},
                    levelDataFor = { name, page -> editorLevelData(viewModel, name, page) },
                    levelSystemOn = true,
                    userEquipmentCategories = emptyList(),
                    userGrantedTags = emptySet(),
                    onLevelChange = { name, level -> onLevel(name, level) },
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    /**
     * The row really is "new": nothing stored, while the engine still answers a starting level for
     * it. If this ever stops holding, the test below would be passing for the wrong reason.
     */
    @Test
    fun theRowStartsNewAndTheEngineStillAnswersALevel() {
        seedUnlevelledRow()
        assertNull("a never-levelled row must not report a stored level", viewModel.storedProgressionLevel(exercise))
        val state = viewModel.currentProgressionState(exercise)
        assertNotNull("the engine must still say where this movement would start", state)
        assertTrue("and that starting level is a real rung", (state?.level ?: 0) >= 1)
    }

    /** The edit screen has to DRAW the level control for such a row. */
    @Test
    fun theEditorDrawsTheLevelStepperForANewExercise() {
        val row = seedUnlevelledRow()
        renderEditor(row)
        // The card's tag sits on a laid-out Column, so it is read from the UNMERGED tree - which
        // is also the tree this assertion has to use to say anything about its size.
        val card = composeTestRule.onNodeWithTag("level_stepper", useUnmergedTree = true)
        card.assertExists()
        val bounds = card.fetchSemanticsNode().boundsInRoot
        assertTrue("the level card must be laid out, measured ${bounds.height}px", bounds.height > 0f)
        assertTrue("and it must start inside the dialog, measured top ${bounds.top}px", bounds.top > 0f)
        // The four arrows are the control the owner could not reach.
        composeTestRule.onNodeWithTag("level_stepper_forward_one").assertIsDisplayed()
        composeTestRule.onNodeWithTag("level_stepper_back_one").assertExists()
    }

    /** And tapping it has to WRITE the level, which is what the owner could not do. */
    @Test
    fun tappingTheArrowWritesTheFirstLevelOnANewExercise() {
        val row = seedUnlevelledRow()
        val startLevel = viewModel.currentProgressionState(exercise)?.level ?: 1
        var written: Pair<String, Int>? = null
        renderEditor(row) { name, level ->
            written = name to level
            viewModel.setExerciseLevelFromEditor(name, level)
        }
        composeTestRule.onNodeWithTag("level_stepper_forward_one").performClick()
        composeTestRule.waitForIdle()
        assertEquals("the arrow must ask for the next level", startLevel + 1, written?.second)
        assertEquals("and for THIS exercise", exercise, written?.first)
        settle("the level must be stored") { viewModel.storedProgressionLevel(exercise) == startLevel + 1 }
    }
}
