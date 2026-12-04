package com.grafizum.repio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
 * THE DROP-DOWN LADDER, WITH ONE ROMAN RANGE INSTEAD OF ONE CARD PER NUMERAL.
 *
 * Owner, 2026-11-21: the strip was rejected - *"it doesn't make sense, the density strip, what is
 * it for, because it will always adapt based on the maximum reps, right? And the reps always range
 * from 8 to 12"* - and so was the bare list: *"the display looks way too simple ... I need to stay
 * a little bit more in the old design of how the levels were showing other information when being
 * dropped down. I still liked that design."* The change he does want: *"instead of having Roman
 * numbers each as one step, we should remake it so that the content shows the nice I - XI or
 * something in roman numbers and then it shows the reps information, the weight range etc. that is
 * supposed to be the actual show"*.
 *
 * So every frame here keeps the old card and its drop-down, and only the DROP-DOWN's content
 * changes: one "I - XI" plus what the level actually costs. Five ways to lay that block out, each
 * rendered on a whole phone screen so spacing and position can be judged:
 *
 * - 00-before-eleven-step-cards.png - today: one card per numeral inside the box.
 * - 01-one-line-box.png             - the same box, one line: I - XI, reps, load.
 * - 02-quiet-line.png              - no box at all, a hairline and one quiet line.
 * - 03-range-headline.png           - the range as the block's headline, cost as its caption.
 * - 04-fact-columns.png             - range, then labelled Reps / Load columns.
 * - 05-one-line-box-loaded.png      - the recommended block on a loaded ladder (60 kg).
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LadderContentVariantsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/ladder-content-2026-11-21").apply { mkdirs() }

    private val stageCount = 11

    private fun stages(count: Int = stageCount): List<WorkoutViewModel.LevelStageDetail> =
        (1..count).map { stage ->
            // 8 -> 12 across the level, four sets each: the "8 to 12" the owner describes.
            val reps = 8 + (stage - 1) * 4 / (count - 1)
            WorkoutViewModel.LevelStageDetail(
                stage = stage,
                roman = ProgressionEngine.stageName(stage),
                reps = List(4) { reps }
            )
        }

    private val steps = stages()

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

    private fun row(level: Int, current: Boolean, prescribed: ProgressionEngine.PrescribedValue) =
        WorkoutViewModel.LevelDetailRow(
            level = level,
            prescribed = prescribed,
            stageReps = steps.first().reps,
            isCurrent = current,
            isBeyondPlan = false,
            repUnitKey = "reps",
            stages = steps
        )

    /** One screen: the real sheet chrome around the ladder, at the phone's own size. */
    @Composable
    private fun PhoneScreen(
        prescribed: ProgressionEngine.PrescribedValue,
        ladder: @Composable (List<WorkoutViewModel.LevelDetailRow>) -> Unit
    ) {
        val rows = listOf(
            row(1, false, prescribed),
            row(2, true, prescribed),
            row(3, false, prescribed)
        )
        WorkoutTrackerTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .padding(top = 64.dp)
                            .fillMaxWidth(0.94f)
                            .widthIn(max = 560.dp)
                            .heightIn(max = 700.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text(
                                text = "Push-Up",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "These are this exercise's levels. The app moves you up by itself " +
                                    "once the sets at your level are done.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ladder(rows)
                            }
                            Text(
                                text = "Done",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun capture(name: String) {
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    // ---------------------------------------------------------------------------------------
    // The rung card every variant keeps: dot, level, meter, what it costs, and the drop mark.
    // ---------------------------------------------------------------------------------------

    @Composable
    private fun RungHeader(
        level: Int,
        current: Boolean,
        cost: String,
        fraction: Float,
        expanded: Boolean
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        if (current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    )
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "Level $level",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = if (current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.widthIn(min = 76.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (current) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        )
                )
            }
            Text(
                text = cost,
                style = MaterialTheme.typography.labelSmall,
                color = if (current) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (expanded) "\u2212" else "+",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    /** A rung: the card, plus [content] hanging off its own edge on the rail when open. */
    @Composable
    private fun Rung(
        level: Int,
        current: Boolean,
        cost: String,
        fraction: Float,
        expanded: Boolean,
        content: @Composable () -> Unit = {}
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (current) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = androidx.compose.foundation.BorderStroke(
                    if (current) 2.dp else 1.5.dp,
                    if (current) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                RungHeader(level, current, cost, fraction, expanded)
            }
            if (expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 5.dp, bottom = 2.dp, end = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    )
                    Box(modifier = Modifier.padding(start = 9.dp)) { content() }
                }
            }
        }
    }

    private val range = "I \u2014 ${ProgressionEngine.stageName(stageCount)}"

    @Composable
    private fun BOneLineBox() {
        PhoneScreen(weightless) { rows ->
            rows.forEach { r ->
                Rung(r.level, r.isCurrent, "8\u201312 reps", 0.5f, r.isCurrent) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = range,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "8\u201312 reps",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "4 sets",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun aBeforeElevenStepCards() {
        composeTestRule.setContent {
            PhoneScreen(weightless) { rows ->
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
        capture("00-before-eleven-step-cards.png")
    }

    @Test
    fun bOneLineBox() {
        composeTestRule.setContent { BOneLineBox() }
        capture("01-one-line-box.png")
    }

    @Test
    fun cQuietLine() {
        composeTestRule.setContent {
            PhoneScreen(weightless) { rows ->
                rows.forEach { r ->
                    Rung(r.level, r.isCurrent, "8\u201312 reps", 0.5f, r.isCurrent) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                            ) {
                                Text(
                                    text = range,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "8\u201312 reps \u00b7 4 sets",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        capture("02-quiet-line.png")
    }

    @Test
    fun dRangeHeadline() {
        composeTestRule.setContent {
            PhoneScreen(weightless) { rows ->
                rows.forEach { r ->
                    Rung(r.level, r.isCurrent, "8\u201312 reps", 0.5f, r.isCurrent) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = range,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.sp
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "8\u201312 reps \u00b7 4 sets each",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        capture("03-range-headline.png")
    }

    @Test
    fun eFactColumns() {
        composeTestRule.setContent {
            PhoneScreen(weightless) { rows ->
                rows.forEach { r ->
                    Rung(r.level, r.isCurrent, "8\u201312 reps", 0.5f, r.isCurrent) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Steps",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = range,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Reps",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = "8\u201312",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Sets",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = "4",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
        capture("04-fact-columns.png")
    }

    /** The recommended block on a LOADED ladder, where the load has to sit beside the reps. */
    @Test
    fun fOneLineBoxLoaded() {
        composeTestRule.setContent {
            PhoneScreen(loaded) { rows ->
                rows.forEach { r ->
                    Rung(r.level, r.isCurrent, "60 kg", 0.5f, r.isCurrent) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = range,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.sp
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "60 kg",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "8\u201312 reps",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        capture("05-one-line-box-loaded.png")
    }
}
