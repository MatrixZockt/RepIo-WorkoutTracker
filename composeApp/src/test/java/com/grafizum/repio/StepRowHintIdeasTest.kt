package com.grafizum.repio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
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
 * WHAT MAKES THE OTHER STEPS LOOK TAPPABLE, NOW THAT THE ROWS CARRY NOTHING.
 *
 * Owner, 2026-11-21: option C is in the card - one caption, and the separator of the selected row IS
 * the selection. The next question is his own: *"give me based on that design a few ideas that can imply
 * that the user could technically also click on the other levels if he wishes to. Maybe a small dot on
 * the right side or something ... I like the arrow idea ... but that looks like it would expand into a
 * new popup screen and I don't want that."*
 *
 * So nothing below is an arrow. Each study keeps the shipped base - caption, caption only, one rule per
 * row, the current row's rule in primary - and adds ONE quiet hint to the rows you could pick:
 *
 * - 01: a 4 dp dot at the right edge.
 * - 02: the roman numeral stays in the primary colour at 55% on every step, full primary on the one you
 *       are on - they are all the same kind of thing.
 * - 03: a 12 dp hairline ring at the right edge (a radio, but 6 dp smaller than option A's).
 * - 04: the numbers carry a 1 dp dashed rule, the way a link does.
 *
 * Studies only: the shipped row is [LevelStepperCard], and none of these is wired into it.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class StepRowHintIdeasTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/step-rows-hints-2026-11-21").apply { mkdirs() }

    private enum class Hint(val file: String) {
        NONE("00-base.png"),
        DOT("01-dot.png"),
        TINTED_ROMAN("02-tinted-roman.png"),
        SMALL_RING("03-small-ring.png"),
        DASHED_NUMBERS("04-dashed-numbers.png"),
    }

    /** The four steps of level 3 on the four-set Dumbbell Bench Press row, in ladder order. */
    private val steps = listOf(
        "I" to listOf(8, 8, 8, 8),
        "II" to listOf(9, 8, 8, 8),
        "III" to listOf(9, 9, 8, 8),
        "IV" to listOf(9, 9, 8, 8),
    )

    private fun shot(hint: Hint) {
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        Card(hint)
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, hint.file).path)
    }

    @Test fun base() = shot(Hint.NONE)
    @Test fun dot() = shot(Hint.DOT)
    @Test fun tintedRoman() = shot(Hint.TINTED_ROMAN)
    @Test fun smallRing() = shot(Hint.SMALL_RING)
    @Test fun dashedNumbers() = shot(Hint.DASHED_NUMBERS)

    @Composable
    private fun Card(hint: Hint) {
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
                Text(
                    text = getString("tap_a_step_to_switch"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Column {
                    steps.forEachIndexed { index, (roman, reps) ->
                        Step(
                            hint = hint,
                            roman = roman,
                            reps = reps,
                            current = index == 0
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun Step(hint: Hint, roman: String, reps: List<Int>, current: Boolean) {
        val primary = MaterialTheme.colorScheme.primary
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val romanColor = when {
            current -> primary
            hint == Hint.TINTED_ROMAN -> primary.copy(alpha = 0.55f)
            else -> muted
        }
        val repsColor = if (current) primary else muted

        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = roman,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = romanColor,
                    modifier = Modifier.widthIn(min = 34.dp),
                    maxLines = 1
                )
                // 04: the numbers get a dashed rule, the way a link does - 2 dp under the glyphs.
                val numbers = @Composable {
                    Text(
                        text = reps.joinToString(" / "),
                        style = MaterialTheme.typography.labelMedium,
                        color = repsColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hint == Hint.DASHED_NUMBERS && !current) {
                    Box(
                        modifier = Modifier
                            .drawBehind {
                                val y = size.height - 1.dp.toPx()
                                drawLine(
                                    color = muted.copy(alpha = 0.45f),
                                    start = androidx.compose.ui.geometry.Offset(0f, y),
                                    end = androidx.compose.ui.geometry.Offset(size.width, y),
                                    strokeWidth = 1.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(
                                        floatArrayOf(2.dp.toPx(), 3.dp.toPx())
                                    )
                                )
                            }
                            .padding(bottom = 3.dp)
                    ) { numbers() }
                } else {
                    numbers()
                }
                Spacer(modifier = Modifier.weight(1f))
                // 01: a 4 dp dot at the right edge - his own suggestion, as small as it can be drawn.
                if (hint == Hint.DOT && !current) {
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(muted.copy(alpha = 0.3f))
                    )
                }
                // 03: the radio of option A, 6 dp smaller and one step quieter.
                if (hint == Hint.SMALL_RING && !current) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .border(1.2.dp, muted.copy(alpha = 0.35f), CircleShape)
                    )
                }
            }
            // The separator IS the selection, exactly as shipped: one 2 dp slot per row.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp)
                    .height(2.dp)
            ) {
                if (current) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(primary)
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .align(Alignment.Center)
                            .background(muted.copy(alpha = 0.14f))
                    )
                }
            }
        }
    }
}
