package com.grafizum.repio

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.grafizum.repio.ui.components.LevelStepperCard
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * THE LABEL OVER THE STAGE BOXES.
 *
 * Owner, 2026-11-21: *"under the rank and weight when extending an exercise show a small section
 * label on the left aligned saying stages so the user understands that those are the stages of the
 * level"*. Bare numerals (I, V, IX, XIII, XVII) had nothing saying what they counted, so the label
 * has to be there in BOTH layouts the card has: the two-set row's one-box-per-step grid and the
 * grouped boxes with the list under them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xhdpi", sdk = [34])
class StepperStagesLabelTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun render(setCount: Int) {
        composeTestRule.setContent {
            WorkoutTrackerTheme(themeOption = "BEIGE") {
                LevelStepperCard(
                    levelName = "Dumbbell Deadlift",
                    level = 27,
                    maxLevel = 40,
                    selectedStage = 1,
                    repUnitKey = "reps",
                    onSelectLevel = {},
                    onSelectStage = { _, _ -> },
                    onOpenLadder = {},
                    setCount = setCount
                )
            }
        }
    }

    @Test
    fun groupedBoxesCarryTheLabel() {
        render(setCount = 4)
        composeTestRule.onNodeWithTag("level_stepper_stages_label")
            .assertExists()
            .assertTextEquals("STAGES")
    }

    @Test
    fun twoSetGridCarriesTheLabel() {
        render(setCount = 2)
        composeTestRule.onNodeWithTag("level_stepper_stages_label")
            .assertExists()
            .assertTextEquals("STAGES")
    }
}
