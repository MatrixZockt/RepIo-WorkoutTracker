package com.grafizum.repio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import com.grafizum.repio.util.getString
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * PRESSABLE WITHOUT BEING A BUTTON.
 *
 * Owner, 2026-11-21: the roman-number tiles are *"too thin"* and *"have a too strong contrast"*; he
 * does not want the steps to be buttons at all, no box around the numerals and no different background
 * colour - the list should be *"seamless integrated"* while still reading as pressable.
 *
 * So no study below gives a row a fill, an outline or a corner radius. What is left is a plain text row
 * on the card's own wash plus ONE quiet signal that the row can be pressed. Five different signals:
 *
 * - 01 A: a trailing radio ring, hollow until picked - the row is a choice and the ring says so.
 * - 02 B: a trailing chevron on the rows you can take, the word "current" where the chevron would be.
 * - 03 C: nothing on the rows at all - one caption under the header tells the finger what to do.
 * - 04 D: the accent rail we already liked, in a gutter every row keeps, and no other row chrome.
 * - 05 E: C at rest, plus the press itself: the pressed row shows a soft wash and primary numerals.
 *
 * 00 keeps the tiles that ship today, for comparison only. Studies only: nothing here is wired into
 * [LevelStepperCard] until one is picked.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class StepRowAffordanceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/step-rows-2026-11-21").apply { mkdirs() }

    private enum class Study(val file: String) {
        TODAY("00-today-tiles.png"),
        RING("01-a-ring.png"),
        CHEVRON("02-b-chevron.png"),
        HINT("03-c-hint.png"),
        RAIL("04-d-rail.png"),
        PRESSED("05-e-pressed.png"),
    }

    /** The four steps of level 3 on the four-set Dumbbell Bench Press row, in ladder order. */
    private val steps = listOf(
        "I" to listOf(8, 8, 8, 8),
        "II" to listOf(9, 8, 8, 8),
        "III" to listOf(9, 9, 8, 8),
        "IV" to listOf(9, 9, 8, 8),
    )

    private fun shot(study: Study) {
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        Card(study)
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, study.file).path)
    }

    @Test fun todayTiles() = shot(Study.TODAY)
    @Test fun aRing() = shot(Study.RING)
    @Test fun bChevron() = shot(Study.CHEVRON)
    @Test fun cHint() = shot(Study.HINT)
    @Test fun dRail() = shot(Study.RAIL)
    @Test fun ePressed() = shot(Study.PRESSED)

    @Composable
    private fun Card(study: Study) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.width(360.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                Text(
                    text = getString("level_stepper_steps_in_level"),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // C and E spend their one signal on a caption instead of on the rows.
                if (study == Study.HINT || study == Study.PRESSED) {
                    Text(
                        text = "Tap a step to switch",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    steps.forEachIndexed { index, (roman, reps) ->
                        // A hairline between rows is a list cue, not a button cue: it comes back only
                        // for the studies that keep the rows as plain text (never for the tiles).
                        if (index > 0 && study != Study.TODAY) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
                            )
                        }
                        Step(
                            study = study,
                            roman = roman,
                            reps = reps,
                            current = index == 0,
                            // E shows what a press looks like: the second step is the finger's.
                            pressed = study == Study.PRESSED && index == 1
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Step(
        study: Study,
        roman: String,
        reps: List<Int>,
        current: Boolean,
        pressed: Boolean
    ) {
        val primary = MaterialTheme.colorScheme.primary
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val romanColor = if (current) primary else muted
        val repsColor = if (current) primary else muted
        val romanStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
        val repsStyle = MaterialTheme.typography.labelMedium

        val body: @Composable RowScope.(
            leading: @Composable () -> Unit,
            trailing: @Composable () -> Unit
        ) -> Unit = { leading, trailing ->
            leading()
            Text(
                text = roman,
                style = romanStyle,
                color = romanColor,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 34.dp)
            )
            Text(
                text = reps.joinToString(" / "),
                style = repsStyle,
                color = repsColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.weight(1f))
            trailing()
        }

        val rowPadding = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)

        val currentWord: @Composable () -> Unit = {
            Text(
                text = getString("level_details_current"),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = primary,
                maxLines = 1
            )
        }
        val underline: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(if (current) primary else Color.Transparent)
            )
            Spacer(modifier = Modifier.height(2.dp))
        }

        when (study) {
            // Not a candidate: the tiles that ship today, kept as the thing to beat.
            Study.TODAY -> Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = if (current) 0.92f else 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                        body({}, { if (current) currentWord() })
                    }
                    underline()
                }
            }

            // A: one trailing ring per row. Hollow on the rows you can take, a filled primary dot on
            // the one you are on. The only chrome in the list, and it is 18 dp across.
            Study.RING -> Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                body(
                    {},
                    {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .border(
                                    width = 1.5.dp,
                                    color = if (current) primary else muted.copy(alpha = 0.35f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (current) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(primary)
                                )
                            }
                        }
                    }
                )
            }

            // B: a chevron where the row is a step you can take, and the plain word where you already
            // are. No underline: the word carries the state.
            Study.CHEVRON -> Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                body(
                    {},
                    {
                        if (current) {
                            currentWord()
                        } else {
                            Text(
                                text = "\u203A",
                                style = MaterialTheme.typography.labelLarge,
                                color = muted.copy(alpha = 0.5f),
                                maxLines = 1
                            )
                        }
                    }
                )
            }

            // C: the rows say nothing, the caption says everything. Only the marker is on the row.
            Study.HINT -> Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                    body({}, { if (current) currentWord() })
                }
                underline()
            }

            // D: the accent rail, in a gutter every row keeps so the numerals stay in one column.
            Study.RAIL -> Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                body(
                    {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (current) primary else Color.Transparent)
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                    },
                    { if (current) currentWord() }
                )
            }

            // E: C at rest, with the press itself as the affordance - a transient wash and primary
            // numerals, gone the moment the finger lifts. The row under the finger is step II.
            Study.PRESSED -> if (!pressed) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                        body({}, { if (current) currentWord() })
                    }
                    underline()
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(muted.copy(alpha = 0.10f))
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                        body({}, {})
                    }
                }
            }
        }
    }
}
