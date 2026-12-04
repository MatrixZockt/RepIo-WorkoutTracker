package com.grafizum.repio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.DayOfWeekEnum
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.ui.components.ExpandableExerciseCard
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE EDITOR'S EXERCISE CARD, AS THE OWNER SEES IT.
 *
 * Owner, 2026-11-21: the editor row keeps the LEVEL AND SETS and only swaps their order -
 * *"keep showing the level and sets but inverse it so it shows level and then 'x' and then sets"* -
 * so the collapsed row reads "Level 3 x 4 sets". The set/reps line that briefly replaced it was
 * reverted at the same instruction: no reps on this row, only the level and the sets. These frames
 * are the comparison: the collapsed row is what the user reads while editing, and the expanded one
 * shows the level stepper that carries the reps.
 *
 * Two frames: 01-collapsed.png and 02-expanded.png.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class ExerciseCardSnapshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/exercise-card-2026-11-21/reverted").apply { mkdirs() }

    private val exercise = RoutineExerciseEntity(
        id = 1, dayOfWeek = DayOfWeekEnum.MONDAY.name, name = "Dumbbell Bench Press",
        muscleGroup = "Pectorals", targetSets = 4, targetReps = "8-12",
        targetIntensity = "Medium", targetWeightKg = 12.0, restSeconds = 60,
        videoUrl = "", orderIndex = 0
    )

    private fun shot(name: String) {
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    @Test
    fun theHeaderShowsTheSetTheSessionWillAskFor() {
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        ExpandableExerciseCard(
                            exercise = exercise,
                            levelManaged = true,
                            level = 3,
                            stage = 1,
                            maxLevel = 20,
                            showActions = true,
                            showDescription = true,
                            onLevelChange = {},
                            onStageChange = { _, _ -> },
                            onOpenLevels = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        shot("01-collapsed.png")

        // The row names the level first, then how many sets it prescribes.
        check(
            composeTestRule.onAllNodesWithText("Level 3 × 4 sets", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        ) { "the collapsed row must state the level and then the sets" }
        check(
            composeTestRule.onAllNodesWithText("Reps", substring = true)
                .fetchSemanticsNodes().isEmpty()
        ) { "the row must not carry a reps line any more" }

        composeTestRule.onNodeWithTag("exercise_card_header").performClick()
        composeTestRule.waitForIdle()
        shot("02-expanded.png")
    }
}
