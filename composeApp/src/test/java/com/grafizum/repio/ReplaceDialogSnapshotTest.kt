package com.grafizum.repio

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.DayOfWeekEnum
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.ui.components.ReplaceExerciseDialog
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE REPLACE SCREEN, AS THE OWNER SEES IT.
 *
 * Owner, 2026-11-21: *"Allow the user to extend the muscle group tab the same way he can extend
 * the equipment tab because currently that's not working. The equipment tab is showing everything
 * not just the equipment so that needs to be fixed. The spacing and content position also need to
 * be remade for that replacement screen because when tapping on it, users have to scroll down to
 * see everything they shouldnt need to do that"*.
 *
 * Three frames in evidence/replace-screen-2026-11-21/:
 *   01-closed.png            - both filters collapsed, the list's share of the dialog
 *   02-muscle-expanded.png   - the muscle filter opened
 *   03-equipment-expanded.png- the equipment filter opened
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class ReplaceDialogSnapshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/replace-screen-2026-11-21").apply { mkdirs() }

    private fun shot(name: String) {
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    @Test
    fun theFiltersOpenAndTheListKeepsItsShare() {
        val exercise = RoutineExerciseEntity(
            id = 1, dayOfWeek = DayOfWeekEnum.MONDAY.name, name = "Dumbbell Bench Press",
            muscleGroup = "Pectorals", targetSets = 4, targetReps = "8-12",
            targetIntensity = "Medium", targetWeightKg = 12.0, restSeconds = 60,
            videoUrl = "", orderIndex = 0
        )
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                ReplaceExerciseDialog(
                    exercise = exercise,
                    onDismiss = {},
                    onReplace = { _, _ -> },
                    inUseNames = setOf("Cable Fly")
                )
            }
        }
        composeTestRule.waitForIdle()
        shot("01-closed.png")

        composeTestRule.onNodeWithTag("muscle_filter_toggle").performClick()
        composeTestRule.waitForIdle()
        shot("02-muscle-expanded.png")
        composeTestRule.onNodeWithTag("muscle_filter_toggle").performClick()

        composeTestRule.onNodeWithTag("equipment_filter_toggle").performClick()
        composeTestRule.waitForIdle()
        shot("03-equipment-expanded.png")
        composeTestRule.waitForIdle()
        check(
            composeTestRule.onAllNodesWithTag("replace_alternatives_list").fetchSemanticsNodes().isNotEmpty()
        ) { "the alternatives list must survive an open filter" }
    }

    /**
     * AN OPEN FILTER FOLDS ITSELF AWAY WHEN THE LIST UNDER IT IS SCROLLED.
     *
     * OWNER, 2026-11-21: *"if the user scrolls for the cards under it, that it automatically minimizes
     * back to normal But don't have it jump hard, I want it to have a nice clean transition so the user
     * can keep scrolling while he's scrolling and he doesn't need to refocus"*.
     *
     * The gesture is the assertion: one swipe on the alternatives - the list the dialog exists for -
     * must close the panel with no second tap, and the list must still be there afterwards. The fold
     * itself runs over 220 ms, which a still frame cannot show, so the frames are the two states the
     * swipe moves between.
     */
    @Test
    fun theOpenFilterFoldsWhenTheListIsScrolled() {
        val foldOut = File("../evidence/filter-autofold-2026-11-21").apply { mkdirs() }
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                ReplaceExerciseDialog(
                    exercise = RoutineExerciseEntity(
                        id = 1, dayOfWeek = DayOfWeekEnum.MONDAY.name, name = "Dumbbell Bench Press",
                        muscleGroup = "Pectorals", targetSets = 4, targetReps = "8-12",
                        targetIntensity = "Medium", targetWeightKg = 12.0, restSeconds = 60,
                        videoUrl = "", orderIndex = 0
                    ),
                    onDismiss = {},
                    onReplace = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("muscle_filter_toggle").performClick()
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(foldOut, "01-filter-open.png").path)

        composeTestRule.onNodeWithTag("replace_alternatives_list").performTouchInput { swipeUp() }
        composeTestRule.waitUntil(timeoutMillis = 4_000) {
            composeTestRule.onAllNodesWithTag("muscle_chip_any").fetchSemanticsNodes().isEmpty()
        }
        captureScreenRoboImage(filePath = File(foldOut, "02-folded-while-scrolling.png").path)

        check(
            composeTestRule.onAllNodesWithTag("replace_alternatives_list").fetchSemanticsNodes().isNotEmpty()
        ) { "the list must survive the fold it triggered" }
    }

    /**
     * OWNER, 2026-11-21: *"The equipment tab is showing everything not just the equipment"*.
     * With a declared kit the grid must offer that kit and nothing else - a dumbbell-only
     * setup was being invited to filter by barbells and machines, which can only empty the list.
     */
    @Test
    fun theEquipmentChipsAreTheUsersOwnKit() {
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                ReplaceExerciseDialog(
                    exercise = RoutineExerciseEntity(
                        id = 1, dayOfWeek = DayOfWeekEnum.MONDAY.name, name = "Dumbbell Bench Press",
                        muscleGroup = "Pectorals", targetSets = 4, targetReps = "8-12",
                        targetIntensity = "Medium", targetWeightKg = 12.0, restSeconds = 60,
                        videoUrl = "", orderIndex = 0
                    ),
                    onDismiss = {},
                    onReplace = { _, _ -> },
                    // The canonical category key (the chips' labels are the plural form).
                    userEquipmentCategories = listOf("Dumbbell")
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("equipment_filter_toggle").performClick()
        composeTestRule.waitForIdle()
        shot("04-equipment-own-kit-only.png")

        check(composeTestRule.onAllNodesWithText("Dumbbells").fetchSemanticsNodes().isNotEmpty()) {
            "the user's own equipment must still be offered"
        }
        check(composeTestRule.onAllNodesWithText("Barbells").fetchSemanticsNodes().isEmpty()) {
            "kit the user does not own must not be offered"
        }
        check(composeTestRule.onAllNodesWithText("No exercises match these filters.").fetchSemanticsNodes().isEmpty()) {
            "the list must still hold the exercises the kit can do"
        }
    }
}
