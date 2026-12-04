package com.grafizum.repio

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.grafizum.repio.data.ExerciseCatalog
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.EvolutionOffer
import com.grafizum.repio.data.ProgressionEngine.EvolutionSide
import com.grafizum.repio.ui.screens.ProgressionFullScreen
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.MasteryCardData
import org.junit.Assert.assertEquals
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import org.robolectric.annotation.GraphicsMode

/**
 * The two states of the progression screen, rendered for real.
 *
 * [ProgressionScreenTest] pins the pure rules; this one proves the screen the
 * rules feed: one progression draws NO wheel and shows the exercise's own
 * description instead, and several draw a wheel that opens on the recommended
 * row rather than the first one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class ProgressionScreenRenderTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun side(name: String, level: Int, reps: List<Int>) = EvolutionSide(
        exerciseName = name,
        level = level,
        maxLevel = 36,
        stageRoman = "I",
        load = null,
        unit = "reps",
        reps = reps,
        nodes = emptyList(),
    )

    private fun offer(target: String, tag: String = "branch") = EvolutionOffer(
        from = side("Dumbbell Bench Press", level = 34, reps = listOf(8, 8, 8)),
        to = side(target, level = 16, reps = listOf(8, 8, 8)),
        targetName = target,
        note = "",
        tag = tag,
    )

    private val card = MasteryCardData(
        exerciseName = "Dumbbell Bench Press",
        muscleGroup = "Pectorals",
        equipment = "Dumbbell",
        level = 34,
        stageRoman = "XIII",
        load = null,
        unit = "reps",
        reason = ProgressionEngine.MasteryReason.LADDER_COMPLETE,
        ceiling = null,
        branches = emptyList(),
        suggestions = emptyList(),
    )

    private fun show(offers: List<EvolutionOffer>, theme: String = "DEFAULT") {
        composeTestRule.setContent {
            WorkoutTrackerTheme(themeOption = theme) {
                ProgressionFullScreen(
                    card = card,
                    offers = offers,
                    onEvolve = {},
                    onDismiss = {},
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    /**
     * The redesign of 2026-12-02, painted rather than described: bare arrow, the accent-washed
     * Next card instead of the grey one, no `outlineVariant` hairlines, and the system bars gone.
     * Kept as a picture because "nothing grey" and "better spacing" are exactly the kind of claim a
     * text dump cannot settle.
     */
    @Test
    fun theRedesignedPagePaintsWithoutGrey() {
        show(
            listOf(
                offer("Incline Dumbbell Press"),
                offer("Barbell Bench Press", tag = "advanced"),
                offer("EZ-Bar Bench Press"),
            ),
        )
        // The Dialog adds a second root, so the capture names the page itself rather than the
        // window root (onRoot() fails with "expected exactly 1 node ... found 2").
        composeTestRule.onNodeWithTag("progression_screen")
            .captureRoboImage("src/test/screenshots/progression_page_2026-12-02.png")
    }

    /**
     * The same page on a dark palette.
     *
     * "Nothing grey" is a claim about every theme: a rim mixed from the accent and a wash mixed
     * from the accent look warm on paper and must still look like the accent - not like the panel
     * ladder - on the thin dark grey the app ships. Painted because the two cannot be argued about.
     */
    @Test
    fun theRedesignOnADarkPalette() {
        show(
            listOf(
                offer("Incline Dumbbell Press"),
                offer("Barbell Bench Press", tag = "advanced"),
                offer("EZ-Bar Bench Press"),
            ),
            theme = "DEVELOPER",
        )
        composeTestRule.onNodeWithTag("progression_screen")
            .captureRoboImage("src/test/screenshots/progression_page_dark_2026-12-02.png")
    }

    /** The page with the write-up open, where the steps column has to give way to the wheel. */
    @Test
    fun theRedesignWithTheDescriptionOpen() {
        show(
            listOf(
                offer("Incline Dumbbell Press"),
                offer("Barbell Bench Press", tag = "advanced"),
            ),
        )
        composeTestRule.onNodeWithTag("progression_next_card").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("progression_screen")
            .captureRoboImage("src/test/screenshots/progression_page_open_2026-12-02.png")
    }

    @Test
    fun oneProgressionHasNoWheelAndShowsTheDescription() {
        show(listOf(offer("Barbell Bench Press")))
        assertEquals(
            "a single progression must not invite a scroll",
            0,
            composeTestRule.onAllNodesWithTag("progression_wheel").fetchSemanticsNodes().size,
        )
        // the exercise's own description is what fills the card when there is nothing to compare
        val description = ExerciseCatalog.descriptionFor("Barbell Bench Press")
        if (!description.isNullOrBlank()) {
            composeTestRule.onNodeWithText(description).assertExists()
        }
        composeTestRule.onNodeWithTag("progression_start").assertExists()
    }

    @Test
    fun theNextCardOpensOnTapAndClosesAgain() {
        show(listOf(offer("Incline Dumbbell Press"), offer("Barbell Bench Press")))
        // Closed: the chevron offers the description.
        composeTestRule.onNodeWithContentDescription(
            "Show the full description",
            useUnmergedTree = true,
        ).assertExists()
        composeTestRule.onNodeWithTag("progression_next_card").performScrollTo().performClick()
        // Open: the same chevron flipped.
        composeTestRule.onNodeWithContentDescription(
            "Hide the description",
            useUnmergedTree = true,
        ).assertExists()
        composeTestRule.onNodeWithTag("progression_next_card").performClick()
        composeTestRule.onNodeWithContentDescription(
            "Show the full description",
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun pickingAnotherExerciseFoldsTheDescription() {
        show(
            listOf(
                offer("Incline Dumbbell Press"),
                offer("Barbell Bench Press", tag = "advanced"),
            ),
        )
        composeTestRule.onNodeWithTag("progression_next_card").performScrollTo().performClick()
        composeTestRule.onNodeWithContentDescription(
            "Hide the description",
            useUnmergedTree = true,
        ).assertExists()
        // Picking the other exercise: the read belongs to the exercise it described.
        composeTestRule.onAllNodesWithText("Incline Dumbbell Press").onFirst().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription(
            "Show the full description",
            useUnmergedTree = true,
        ).assertExists()
    }

    @Test
    fun severalProgressionsOpenOnTheRecommendedRow() {
        show(
            listOf(
                offer("Incline Dumbbell Press"),
                offer("Barbell Bench Press", tag = "advanced"),
                offer("EZ-Bar Bench Press"),
            ),
        )
        composeTestRule.onNodeWithTag("progression_wheel").assertExists()
        // the recommended offer is the second of three, so the wheel opens on it
        assertEquals(
            "the wheel must open on the recommended row, not the first",
            1,
            composeTestRule.onAllNodesWithText(context.getString(R.string.progression_n_of_n, 2, 3)).fetchSemanticsNodes().size,
        )
        composeTestRule
            .onNodeWithText(context.getString(R.string.progression_next_recommended).uppercase())
            .assertExists()
    }
}
