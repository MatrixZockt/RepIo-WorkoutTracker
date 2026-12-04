package com.grafizum.repio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.ui.screens.LevelDetailRowItem
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.ui.viewmodel.WorkoutViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * ONE ROMAN RANGE PER LEVEL WHEN THERE IS NO WEIGHT.
 *
 * Owner, 2026-11-21: *"when there is now weight for an exercise and only reps. The roman numbers will
 * be a level or at least a small range inside a level, so instead of having groups like it would be
 * with weights. We will have one range of roman numbers per level. If u understood generate a snapshot
 * to show me"*.
 *
 * The rule under test is [com.grafizum.repio.ui.screens.stageRangesFor]: a LOAD ladder keeps its
 * three-step boxes (each box is a load step, so the boxes are information), while a weightless or
 * rep-progressed level draws ONE box around all of its Roman stages (there the level itself is the
 * rep count, so sub-boxes would invent groups the ladder does not have).
 *
 * Two frames, same nine stages (I..IX), same expanded level, same width:
 *
 * - 01-weightless-single-range.png - prescribed by variation, so no load: one "I — IX" box, nine cards.
 * - 02-loaded-three-ranges.png - prescribed 60 kg: three boxes, I — III, IV — VI, VII — IX.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LevelRangeSnapshotTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/weightless-ranges-2026-11-21").apply { mkdirs() }

    /** Nine stages, four sets each: 8/8/8 for I, 9/9/9 for IV, 10/10/10 for VII. */
    private fun stages(count: Int = 9): List<WorkoutViewModel.LevelStageDetail> =
        (1..count).map { stage ->
            WorkoutViewModel.LevelStageDetail(
                stage = stage,
                roman = ProgressionEngine.stageName(stage),
                reps = List(4) { 8 + (stage - 1) / 3 }
            )
        }

    private fun row(
        prescribed: ProgressionEngine.PrescribedValue?,
        repUnitKey: String = "reps"
    ): WorkoutViewModel.LevelDetailRow {
        val steps = stages()
        return WorkoutViewModel.LevelDetailRow(
            level = 3,
            prescribed = prescribed,
            stageReps = steps.first().reps,
            isCurrent = true,
            isBeyondPlan = false,
            repUnitKey = repUnitKey,
            stages = steps
        )
    }

    private val weightless = ProgressionEngine.PrescribedValue(
        kind = ProgressionEngine.ValueKind.VARIATION,
        value = null,
        variation = "Push-Up",
        loadUnit = null
    )

    private val loaded = ProgressionEngine.PrescribedValue(
        kind = ProgressionEngine.ValueKind.LOAD,
        value = 60.0,
        variation = null,
        loadUnit = ProgressionEngine.LoadUnit.KG
    )

    @Composable
    private fun Ladder(row: WorkoutViewModel.LevelDetailRow) {
        WorkoutTrackerTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.width(380.dp).padding(14.dp)) {
                    LevelDetailRowItem(
                        row = row,
                        maxSelectableLevel = 3,
                        enabled = true,
                        expanded = true,
                        expandedRangeFirst = 1,
                        onSelect = {}
                    )
                }
            }
        }
    }

    @Test
    fun aWeightlessLevelDrawsOneRangeAroundAllItsStages() {
        composeTestRule.setContent { Ladder(row(weightless)) }
        composeTestRule.waitForIdle()

        // One box: the first range exists and the 4..6 / 7..9 boxes do not.
        composeTestRule.onNodeWithTag("level_range_3_1").assertExists()
        composeTestRule.onAllNodesWithTag("level_range_3_4").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("level_range_3_7").assertCountEquals(0)
        // ...and all nine cards are drawn inside it, because the one box is open.
        composeTestRule.onNodeWithTag("level_stage_3_9").assertExists()

        captureScreenRoboImage(filePath = File(out, "01-weightless-single-range.png").path)
    }

    @Test
    fun aLoadedLevelKeepsItsThreeStepRanges() {
        composeTestRule.setContent { Ladder(row(loaded)) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("level_range_3_1").assertExists()
        composeTestRule.onNodeWithTag("level_range_3_4").assertExists()
        composeTestRule.onNodeWithTag("level_range_3_7").assertExists()
        // Only the OPEN box draws its cards: the others stay folded.
        composeTestRule.onNodeWithTag("level_stage_3_3").assertExists()
        composeTestRule.onAllNodesWithTag("level_stage_3_4").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("level_stage_3_9").assertCountEquals(0)

        captureScreenRoboImage(filePath = File(out, "02-loaded-three-ranges.png").path)
    }
}
