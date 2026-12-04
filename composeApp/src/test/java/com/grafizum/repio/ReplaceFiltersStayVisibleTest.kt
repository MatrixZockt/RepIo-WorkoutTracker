package com.grafizum.repio

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.grafizum.repio.data.RoutineExerciseEntity
import com.grafizum.repio.ui.components.ReplaceExerciseDialog
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * BOTH FILTER ROWS ARE ON SCREEN, whatever the window is doing.
 *
 * Owner, 2026-11-23: *"Replacing an exercise keeps the muscle group part invisible which is only
 * visible when opening equipment. Fix it"*.
 *
 * The measured cause: the dialog's header is capped at (area - listMin - gap) and scrolls, and the
 * muscle row sat LAST inside it, so on a window too short to hold the description, the search field
 * and both rows, the muscle row was laid out at 0x0 — invisible — and only appeared once the
 * equipment filter was opened, because an open filter drops `listMin` from 3.5 cards to one and so
 * grows the cap. Reproduced at `de-rDE-w360dp-h740dp`: header 157dp tall, `muscle_filter_value`
 * 0..0.
 *
 * The rule this holds: a filter row is a CONTROL and is never the thing that gives way; the prose
 * and the search field scroll inside whatever the filters leave. Both geometries are checked
 * because the failure only shows on the small one, and a fix that traded the roomy layout for the
 * tight one would pass half of this file.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReplaceFiltersStayVisibleTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun render() {
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                ReplaceExerciseDialog(
                    exercise = RoutineExerciseEntity(
                        id = 1,
                        dayOfWeek = "MONDAY",
                        name = "Superman",
                        muscleGroup = "Spinal Erectors",
                        targetSets = 3,
                        targetReps = "8-12",
                        targetIntensity = "medium",
                        targetWeightKg = 0.0,
                        restSeconds = 60,
                        orderIndex = 0,
                        videoUrl = ""
                    ),
                    onDismiss = {},
                    onReplace = { _, _ -> }
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun bounds(tag: String) =
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot

    /**
     * The muscle row is drawn at its real size, not squeezed to nothing, and it sits inside the
     * header that clips it - the two halves of "you can see it", since a row with height that is
     * scrolled past the fold is just as invisible as a zero-height one.
     */
    private fun assertBothFilterRowsAreOnScreen() {
        composeTestRule.onNodeWithTag("equipment_filter_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("muscle_filter_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("muscle_filter_value", useUnmergedTree = true)
            .assertIsDisplayed()

        val muscle = bounds("muscle_filter_value")
        val header = bounds("replace_header")
        assertTrue(
            "the muscle row was laid out with no height (${muscle.top}..${muscle.bottom})",
            muscle.height > 0f
        )
        assertTrue(
            "the muscle row (${muscle.top}..${muscle.bottom}) fell below the header's fold " +
                "(${header.top}..${header.bottom})",
            muscle.bottom <= header.bottom + 1f
        )
        // The list it filters is still the thing the dialog is for.
        assertTrue("the alternatives list lost all its room", bounds("replace_alternatives_list").height > 0f)
    }

    /** The window the owner reported it on: narrow, short, and German (longest description). */
    @Test
    @Config(qualifiers = "de-rDE-w360dp-h740dp", sdk = [34])
    fun aShortNarrowWindowStillDrawsTheMuscleRow() {
        render()
        assertBothFilterRowsAreOnScreen()
    }

    /** And the roomy case, which always worked and must keep working. */
    @Test
    @Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
    fun aRoomyWindowDrawsBothRows() {
        render()
        assertBothFilterRowsAreOnScreen()
    }
}
