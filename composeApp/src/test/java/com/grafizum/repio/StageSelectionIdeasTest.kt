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
 * FIVE WAYS TO SAY "THIS IS THE STEP YOU ARE ON".
 *
 * Owner, 2026-11-21: *"inside the edit of that exercise make sure that the selected box of the reps has
 * a better spacing and matching with the rest of the non-selected reps inside that list. I like the
 * design of not having a box but then it would be difficult to show which reps is currently selected so
 * give me a few design ideas"*.
 *
 * So the box is not the only candidate - it is the one on trial. Every study below draws the SAME four
 * step rows (I..IV of a four-set level, the real numbers of Dumbbell Bench Press on level 3) at the real
 * card width, in the app's own theme, tokens and type styles. Only the way of marking the current row
 * changes. These are studies, not the shipped row: nothing here is wired into [LevelStepperCard] until
 * one is picked.
 *
 * Frames: 00-today-box.png (the row as the card draws it now, with the spacing fixed),
 * 01-a-rail.png, 02-b-dot.png, 03-c-ring.png, 04-d-underline.png.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class StageSelectionIdeasTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/stage-selector-ideas-2026-11-21").apply { mkdirs() }

    private enum class Marker(val file: String) {
        BOX("00-today-box.png"),
        RAIL("01-a-rail.png"),
        DOT("02-b-dot.png"),
        RING("03-c-ring.png"),
        UNDERLINE("04-d-underline.png"),
    }

    /** The four steps of level 3 on the four-set Dumbbell Bench Press row, in ladder order. */
    private val steps = listOf(
        "I" to listOf(8, 8, 8, 8),
        "II" to listOf(9, 8, 8, 8),
        "III" to listOf(9, 9, 8, 8),
        "IV" to listOf(9, 9, 8, 8),
    )

    private fun shot(marker: Marker) {
        composeTestRule.setContent {
            WorkoutTrackerTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        Study(marker)
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, marker.file).path)
    }

    @Test fun todayBox() = shot(Marker.BOX)
    @Test fun aRail() = shot(Marker.RAIL)
    @Test fun bDot() = shot(Marker.DOT)
    @Test fun cRing() = shot(Marker.RING)
    @Test fun dUnderline() = shot(Marker.UNDERLINE)

    @Composable
    private fun Study(marker: Marker) {
        val primary = MaterialTheme.colorScheme.primary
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
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    steps.forEachIndexed { index, (roman, reps) ->
                        // The underline study does not need a hairline right under its own rule:
                        // one marker per row is the point, two parallel lines is decoration.
                        if (index > 0 && (marker != Marker.UNDERLINE || index > 1)) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
                            )
                        }
                        val current = index == 0
                        StepRow(marker = marker, roman = roman, reps = reps, current = current, primary = primary)
                    }
                }
            }
        }
    }

    @Composable
    private fun StepRow(
        marker: Marker,
        roman: String,
        reps: List<Int>,
        current: Boolean,
        primary: Color
    ) {
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        val romanStyle = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
        val repsStyle = MaterialTheme.typography.labelMedium
        val line: @Composable (Modifier, Color) -> Unit = { modifier, color ->
            Text(
                text = roman,
                style = romanStyle,
                color = color,
                maxLines = 1,
                modifier = modifier.widthIn(min = 34.dp)
            )
        }
        val repText: @Composable (Color) -> Unit = { color ->
            Text(
                text = reps.joinToString(" / "),
                style = repsStyle,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val currentLabel: @Composable () -> Unit = {
            Text(
                text = getString("level_details_current"),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = primary,
                maxLines = 1
            )
        }
        val rowPadding = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)

        when (marker) {
            Marker.BOX -> Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (current) primary.copy(alpha = 0.12f) else Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                    line(Modifier, if (current) primary else muted)
                    repText(if (current) primary else muted)
                    Spacer(modifier = Modifier.weight(1f))
                    if (current) currentLabel()
                }
            }

            // The rail keeps its gutter on EVERY row, so the numerals stay in one column and the
            // rail reads as a marker rather than as an indent.
            Marker.RAIL -> Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(20.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (current) primary else Color.Transparent)
                )
                Spacer(modifier = Modifier.width(9.dp))
                line(Modifier, if (current) primary else muted)
                repText(if (current) primary else muted)
                Spacer(modifier = Modifier.weight(1f))
            }

            Marker.DOT -> Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                Box(modifier = Modifier.width(16.dp), contentAlignment = Alignment.CenterStart) {
                    if (current) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(primary)
                        )
                    }
                }
                line(Modifier, primary.takeIf { current } ?: MaterialTheme.colorScheme.onSurface)
                repText(if (current) MaterialTheme.colorScheme.onSurface else muted)
                Spacer(modifier = Modifier.weight(1f))
            }

            Marker.RING -> Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .then(
                            if (current) Modifier.border(1.5.dp, primary, CircleShape)
                            else Modifier
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = roman,
                        style = romanStyle,
                        color = if (current) primary else muted,
                        maxLines = 1
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                repText(if (current) primary else muted)
                Spacer(modifier = Modifier.weight(1f))
            }

            Marker.UNDERLINE -> Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = rowPadding) {
                    line(Modifier, if (current) primary else muted)
                    repText(if (current) primary else muted)
                    Spacer(modifier = Modifier.weight(1f))
                    if (current) currentLabel()
                }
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
        }
    }
}
