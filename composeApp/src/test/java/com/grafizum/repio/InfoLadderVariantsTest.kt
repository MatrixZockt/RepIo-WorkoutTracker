package com.grafizum.repio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
 * THE INFORMATION-ONLY LADDER, FIVE WAYS.
 *
 * Owner, 2026-11-21: *"for the weightless ladder that shows all the levels which are not to be
 * edited we should change the design since the user doesn't actually have to press on a level but
 * can only see information about the levels of that exercise"*.
 *
 * The sheet opened from the card is read-only ([LevelDetailRowItem] with `enabled = false`), yet it
 * draws every rung as a bordered card with a '+' glyph, and the one tap it does answer unfolds the
 * Roman steps. So the ladder still promises three things it does not do: pick a level, open a level,
 * and behave like the editable ladder in the editor. These frames are the same three levels of a
 * weightless exercise (Push-Up, nine Roman steps, level 2 current) drawn as information:
 *
 * - 00-before-card-rows.png  - today: card per level, '+' glyph, steps behind a tap.
 * - 01-ledger.png            - hairlines instead of cards, everything on two quiet lines.
 * - 02-table.png             - one row per level, numerals inline, no second line at all.
 * - 03-density-strip.png     - borderless chips with a tick per Roman step.
 * - 04-bare-numerals.png     - bare numerals, grouped per level, nothing clickable-looking.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class InfoLadderVariantsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/info-ladder-2026-11-21").apply { mkdirs() }

    private fun stages(count: Int = 9): List<WorkoutViewModel.LevelStageDetail> =
        (1..count).map { stage ->
            WorkoutViewModel.LevelStageDetail(
                stage = stage,
                roman = ProgressionEngine.stageName(stage),
                reps = List(4) { 8 + (stage - 1) / 3 }
            )
        }

    private val steps = stages()

    /** The weightless prescription every rung shares: variation only, no load. */
    private val weightless = ProgressionEngine.PrescribedValue(
        kind = ProgressionEngine.ValueKind.VARIATION,
        value = null,
        variation = "Push-Up",
        loadUnit = null
    )

    private fun row(level: Int, current: Boolean) = WorkoutViewModel.LevelDetailRow(
        level = level,
        prescribed = weightless,
        stageReps = steps.first().reps,
        isCurrent = current,
        isBeyondPlan = false,
        repUnitKey = "reps",
        stages = steps
    )

    private val rows = listOf(row(1, false), row(2, true), row(3, false))

    /** "I — IX · 8–10 reps", the whole ladder of one level on one line. */
    private val strip = "${steps.first().roman} \u2014 ${steps.last().roman}"
    private val span = "8\u201310 reps"

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        WorkoutTrackerTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .width(380.dp)
                        .padding(14.dp)
                ) {
                    content()
                }
            }
        }
    }

    private fun capture(name: String) {
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    // ---------------------------------------------------------------------------------------
    // A - what ships today.
    // ---------------------------------------------------------------------------------------

    @Test
    fun aToday() {
        composeTestRule.setContent {
            Frame {
                rows.forEach { r ->
                    LevelDetailRowItem(
                        row = r,
                        maxSelectableLevel = rows.size,
                        enabled = false,
                        expanded = r.isCurrent,
                        expandedRangeFirst = 1,
                        onSelect = {}
                    )
                }
            }
        }
        capture("00-before-card-rows.png")
    }

    // ---------------------------------------------------------------------------------------
    // B - the ledger: no cards, the rule between levels is the structure.
    // ---------------------------------------------------------------------------------------

    @Test
    fun bLedger() {
        composeTestRule.setContent {
            Frame {
                Column(modifier = Modifier.fillMaxWidth()) {
                    rows.forEachIndexed { index, r ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 11.dp)
                        ) {
                            // The only selection mark: a rule on the current level's own edge.
                            Box(
                                modifier = Modifier
                                    .width(2.dp)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(1.dp))
                                    .background(
                                        if (r.isCurrent) MaterialTheme.colorScheme.primary
                                        else Color.Transparent
                                    )
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Level ${r.level}",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = if (r.isCurrent) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "$strip \u00b7 $span",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (index != rows.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }
        }
        capture("01-ledger.png")
    }

    // ---------------------------------------------------------------------------------------
    // C - the table: one line per level, numerals at the right edge, current row tinted.
    // ---------------------------------------------------------------------------------------

    @Test
    fun cTable() {
        composeTestRule.setContent {
            Frame {
                Column(modifier = Modifier.fillMaxWidth()) {
                    rows.forEach { r ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (r.isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                    else Color.Transparent
                                )
                                .padding(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = "Level ${r.level}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (r.isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.width(74.dp)
                            )
                            Text(
                                text = span,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Text(
                                text = strip,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.sp
                                ),
                                color = if (r.isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }
        capture("02-table.png")
    }

    // ---------------------------------------------------------------------------------------
    // D - the density strip: a borderless chip per level, one tick per Roman step.
    // ---------------------------------------------------------------------------------------

    @Test
    fun dDensityStrip() {
        composeTestRule.setContent {
            Frame {
                rows.forEach { r ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(
                                    alpha = if (r.isCurrent) 0.85f else 0.35f
                                )
                            )
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Level ${r.level}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (r.isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = span,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        // One tick per Roman step: the level's shape read at a glance, with no
                        // numeral asked to be a control.
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            steps.forEach { _ ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(
                                            if (r.isCurrent) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
        capture("03-density-strip.png")
    }

    // ---------------------------------------------------------------------------------------
    // E - bare numerals: the group per level, no surface anywhere.
    // ---------------------------------------------------------------------------------------

    @Test
    fun eBareNumerals() {
        composeTestRule.setContent {
            Frame {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    rows.forEach { r ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.width(96.dp)) {
                                Text(
                                    text = "Level ${r.level}",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = if (r.isCurrent) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = span,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                steps.forEach { step ->
                                    Text(
                                        text = step.roman,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.sp
                                        ),
                                        color = if (r.isCurrent) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        capture("04-bare-numerals.png")
    }
}
