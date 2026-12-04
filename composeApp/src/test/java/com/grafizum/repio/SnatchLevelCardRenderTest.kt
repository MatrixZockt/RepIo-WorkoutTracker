package com.grafizum.repio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.components.LevelStepperCard
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * THE LEVEL CARD FOR A ONE-BELL MOVEMENT, as the owner meets it while training.
 *
 * Board task_1r221i0z6a2n0z2m6n5q151u: *"An exercise like dumbell snatch showed a weird design
 * for the level. Find out what I mean and fix it for every level."* The card was rendered beside
 * two ordinary ones to find it: a 4 kg goblet squat read "4 kg" and a push-up read an em dash,
 * while the snatch read **"10 kg each"** - a pair's wording on a lift pulled with one hand on one
 * bell - and its footer repeated it: "Level 1 · 10 kg each · 2 / 1 / 1 Reps".
 *
 * The wording is fixed at the source ([ProgressionEngine.SINGLE_IMPLEMENT_SLUGS]); this renders
 * the card at three rungs and reads the value straight off the screen, so the change is proven on
 * the card and not only inside the engine - and it walks all three levels, because a label that
 * follows a row's unit is wrong at EVERY rung, not at level 1 alone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h1600dp-xhdpi", sdk = [34])
class SnatchLevelCardRenderTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val levelName = "Dumbbell Snatch"

    @Test
    fun everyLevelOfTheSnatchReadsKilograms() {
        val entry = ProgressionEngine.entryFor(levelName)
        requireNotNull(entry) { "the pool must still contain $levelName" }
        val maxLevel = entry.maxLevel ?: 1
        val rungs = listOf(1, 3, 8).filter { it <= maxLevel }
        assertEquals("the snatch must have a ladder to walk", 3, rungs.size)

        composeTestRule.setContent {
            WorkoutTrackerTheme {
                Column(modifier = Modifier.fillMaxWidth().background(Color.White).padding(12.dp)) {
                    rungs.forEach { level ->
                        LevelStepperCard(
                            levelName = levelName,
                            level = level,
                            maxLevel = maxLevel,
                            selectedStage = 1,
                            repUnitKey = ProgressionEngine.repUnitKeyFor(levelName),
                            onSelectLevel = {},
                            onSelectStage = null,
                            onOpenLadder = null,
                            setCount = 3,
                        )
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        val printed = composeTestRule.onAllNodesWithTag("level_stepper_load", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { node -> node.config.getOrNull(SemanticsProperties.Text)?.joinToString("").orEmpty() }

        // One bell's weight, as a bare figure: no "each" beside a single dumbbell.
        assertEquals(
            "each rendered level must print its own weight and no 'each'",
            listOf("10 kg", "14 kg", "24 kg"),
            printed,
        )

        captureScreenRoboImage("src/test/screenshots/snatch_level_card_2026-12-02.png")
    }
}
