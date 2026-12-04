package com.grafizum.repio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.screens.LevelDetailRowItem
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE PROGRESSION WORD, IN THE SAME PLACE AND TYPE AS CURRENT.
 *
 * Owner, 2026-11-21: *"make the progression label inside the levels list to show the exact same as
 * the current label and if the current level is a progressive level then remove the current label
 * and only show the progressive label with the line on the left side of it"*.
 *
 * Two things have to hold, and they are what these tests measure:
 * 1. the word moved from a chip beside the numeral to the row's middle, in the CURRENT stamp;
 * 2. a rung that is BOTH current and progression shows PROGRESSION alone (CURRENT steps aside),
 *    while the rail stays - the rail comes from `isCurrent`, not from the word.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LevelProgressionLabelTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/levels-progression-label-2026-11-21").apply { mkdirs() }

    private fun row(
        level: Int,
        isCurrent: Boolean = false,
        isProgression: Boolean = false,
        isMax: Boolean = false
    ) = WorkoutViewModel.LevelDetailRow(
        level = level,
        prescribed = null,
        stageReps = listOf(8, 8, 8),
        isCurrent = isCurrent,
        isBeyondPlan = false,
        isMax = isMax,
        isProgression = isProgression,
        tier = ProgressionEngine.strengthTierByPosition(level, 14),
        stages = listOf(
            WorkoutViewModel.LevelStageDetail(1, "I", listOf(8, 8, 8)),
            WorkoutViewModel.LevelStageDetail(2, "II", listOf(9, 8, 8)),
            WorkoutViewModel.LevelStageDetail(3, "III", listOf(9, 9, 8))
        )
    )

    private fun render(
        rows: List<WorkoutViewModel.LevelDetailRow>,
        widthDp: Int = 411,
        theme: String = "BEIGE",
        name: String
    ) {
        composeTestRule.setContent {
            WorkoutTrackerTheme(themeOption = theme) {
                Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .width(widthDp.dp)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rows.forEach { row ->
                            LevelDetailRowItem(
                                row = row,
                                maxSelectableLevel = 14,
                                enabled = false,
                                expanded = false,
                                onToggleLevel = {},
                                onSelect = {}
                            )
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    @Test
    fun progressionReplacesCurrentOnTheSameRung() {
        // One rung that is only current, one that is both, one that is only progression.
        render(
            rows = listOf(
                row(7, isCurrent = true),
                row(8, isCurrent = true, isProgression = true),
                row(11, isProgression = true),
                row(12, isMax = true)
            ),
            name = "01-both-states.png"
        )
        // CURRENT is on ONE row only - the current rung that is not a progression offer.
        assertEquals(1, composeTestRule.onAllNodesWithText("CURRENT").fetchSemanticsNodes().size)
        // PROGRESSION is on TWO - the both-state rung and the offer-only rung.
        assertEquals(2, composeTestRule.onAllNodesWithText("PROGRESSION").fetchSemanticsNodes().size)
    }

    @Test
    fun theWordFitsANarrowPhone() {
        // 360dp is the narrowest screen the sheet is designed for; the word is longer than
        // CURRENT, so this frame is where a truncation would show up.
        render(
            rows = listOf(row(8, isCurrent = true, isProgression = true)),
            widthDp = 360,
            name = "02-360dp.png"
        )
        assertEquals(1, composeTestRule.onAllNodesWithText("PROGRESSION").fetchSemanticsNodes().size)
    }

    @Test
    fun theInkSurvivesTheDarkTheme() {
        render(
            rows = listOf(
                row(8, isCurrent = true, isProgression = true),
                row(11, isProgression = true)
            ),
            theme = "DEVELOPER",
            name = "03-dark.png"
        )
        assertEquals(2, composeTestRule.onAllNodesWithText("PROGRESSION").fetchSemanticsNodes().size)
    }
}
