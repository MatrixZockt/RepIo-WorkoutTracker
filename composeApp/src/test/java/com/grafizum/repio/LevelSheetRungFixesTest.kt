package com.grafizum.repio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.screens.LevelDetailRowItem
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE TWO THINGS THE DEVICE PASS OF 2026-11-11 FOUND ON THE LEVEL SHEET, PINNED BY A RENDER.
 *
 * 1. The CURRENT rung printed "current" and nothing else - "while every other rung prints
 *    '27.5 kg - 8 / 8 / 8 Reps' … it is the one row a user opens the sheet to read, so it should
 *    probably keep its numbers". The marker is now a suffix: "60 kg · current".
 * 2. The strength end of a load ladder must WEAR ITS TAG only above the working max, and the three
 *    last rungs must be 3 / 2 / 1 reps. A clean works at two or three reps, so the tag cannot be
 *    keyed to the rep count alone (that is `CeilingRepTaperTest`'s job on the engine); this file
 *    checks what the composable actually DRAWS with such rows.
 *
 * Three frames, each from the real [LevelDetailRowItem] in the app's own theme:
 *
 * - 01-current-row-keeps-its-numbers.png - the current rung, folded: load AND the marker.
 * - 02-strength-end-three-two-one.png - rungs 53/54/55 of a load ladder: (3RM), (2RM), (1RM).
 * - 03-working-rung-is-not-tagged.png - a two-rep WORKING rung: no tag at all.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LevelSheetRungFixesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/level-sheet-fixes-2026-11-21").apply { mkdirs() }

    private fun stages(reps: Int) = (1..9).map { stage ->
        WorkoutViewModel.LevelStageDetail(
            stage = stage,
            roman = ProgressionEngine.stageName(stage),
            reps = List(4) { reps }
        )
    }

    private fun loadRow(
        level: Int,
        kg: Double,
        reps: Int,
        current: Boolean = false,
        aboveWorkingMax: Boolean = false
    ): WorkoutViewModel.LevelDetailRow {
        val steps = stages(reps)
        return WorkoutViewModel.LevelDetailRow(
            level = level,
            prescribed = ProgressionEngine.PrescribedValue(
                kind = ProgressionEngine.ValueKind.LOAD,
                value = kg,
                variation = null,
                loadUnit = ProgressionEngine.LoadUnit.KG
            ),
            stageReps = steps.first().reps,
            isCurrent = current,
            isBeyondPlan = false,
            repUnitKey = "reps",
            stages = steps,
            isAboveWorkingMax = aboveWorkingMax
        )
    }

    @Composable
    private fun FoldedRows(rows: List<WorkoutViewModel.LevelDetailRow>) {
        WorkoutTrackerTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(modifier = Modifier.width(380.dp).padding(14.dp)) {
                    rows.forEach { row ->
                        LevelDetailRowItem(
                            row = row,
                            maxSelectableLevel = 55,
                            enabled = true,
                            expanded = false,
                            expandedRangeFirst = 1,
                            onSelect = {}
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theCurrentRungKeepsItsNumbers() {
        composeTestRule.setContent {
            FoldedRows(listOf(loadRow(4, 60.0, 8, current = true)))
        }
        composeTestRule.waitForIdle()

        // The load is still there...
        composeTestRule.onNodeWithText("60", substring = true).assertExists()
        // ...and so is the marker, exactly once.
        composeTestRule.onAllNodesWithText("current", substring = true, ignoreCase = true)
            .assertCountEquals(1)

        captureScreenRoboImage(filePath = File(out, "01-current-row-keeps-its-numbers.png").path)
    }

    /**
     * THE SHIPPING MARK, after the owner picked the rail (2026-11-21: *"make sure that the line is
     * outside the box and the line is slightly thinner"*): the current rung is marked by a line
     * beside its card, the word is gone, and its numbers are still there - one rail, no "current",
     * and only on the rung that is actually current.
     */
    @Test
    fun theCurrentRungIsMarkedByARailOutsideItsCard() {
        composeTestRule.setContent {
            FoldedRows(
                listOf(
                    loadRow(3, 55.0, 8), loadRow(4, 60.0, 8, current = true), loadRow(5, 65.0, 8)
                )
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithTag("level_current_rail_4").assertCountEquals(1)
        // ...AND IT TAKES THE PLACE OF THE OTHER CARDS' LEFT BORDER. Owner, 2026-11-21: *"move the
        // current card more to the right so that the line that is outside of the card aligns with
        // the border of the other cards"*. Neighbours start at the list's margin; the marked card
        // starts the line plus its gap further in, so the line's left edge is that same border.
        val rail = composeTestRule.onNodeWithTag("level_current_rail_4").getUnclippedBoundsInRoot()
        val above = composeTestRule.onNodeWithTag("level_row_card_3").getUnclippedBoundsInRoot()
        val marked = composeTestRule.onNodeWithTag("level_row_card_4").getUnclippedBoundsInRoot()
        assertEquals(above.left.value, rail.left.value, 0.5f)
        assertTrue(
            "marked card must step in past the line: ${marked.left} vs ${rail.left}",
            marked.left.value > rail.left.value + 6f
        )
        composeTestRule.onAllNodesWithTag("level_current_rail_3").assertCountEquals(0)
        // The owner picked the mid-row word on top of the rail (2026-11-21), so the word is back -
        // ONCE, in the middle, and never glued to the numbers it used to sit beside.
        composeTestRule.onAllNodesWithText("current", substring = true, ignoreCase = true)
            .assertCountEquals(1)
        composeTestRule.onAllNodesWithText("60 kg", substring = true).assertCountEquals(1)
        composeTestRule.onAllNodesWithText("60 kg \u00b7 current", substring = true)
            .assertCountEquals(0)

        captureScreenRoboImage(filePath = File(out, "04-current-row-rail.png").path)
    }

    @Test
    fun theStrengthEndIsTaggedThreeTwoOne() {
        composeTestRule.setContent {
            FoldedRows(
                listOf(
                    loadRow(53, 70.0, 3, aboveWorkingMax = true),
                    loadRow(54, 72.0, 2, aboveWorkingMax = true),
                    loadRow(55, 74.0, 1, aboveWorkingMax = true)
                )
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("(3RM)", substring = true).assertExists()
        composeTestRule.onNodeWithText("(2RM)", substring = true).assertExists()
        composeTestRule.onNodeWithText("(1RM)", substring = true).assertExists()

        captureScreenRoboImage(filePath = File(out, "02-strength-end-three-two-one.png").path)
    }

    @Test
    fun aWorkingRungIsNotTagged() {
        // The reported bug: a clean's two-rep working sets are not max effort.
        composeTestRule.setContent { FoldedRows(listOf(loadRow(1, 60.0, 2))) }
        composeTestRule.waitForIdle()

        composeTestRule.onAllNodesWithText("RM)", substring = true).assertCountEquals(0)
        composeTestRule.onNodeWithText("60", substring = true).assertExists()

        captureScreenRoboImage(filePath = File(out, "03-working-rung-is-not-tagged.png").path)
    }
}
