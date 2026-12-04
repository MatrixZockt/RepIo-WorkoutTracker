package com.grafizum.repio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.data.ProgressionEngine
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
 * DESIGN D WITH THE STAGE LABEL, ON EVERY PRESCRIPTION TYPE.
 *
 * Owner, 2026-11-21: *"I like design D the most but show also the labels stage so from stage to
 * stage make sure you get a few nice designs with also the label ... And then you still need to
 * show me the two types, one for the exercise with weights, the other one without and if there is
 * any other type also show me"*.
 *
 * D is the drop-down whose range is the block's headline and whose cost is its caption. These are
 * four ways to attach the word STAGE to that headline, each rendered on a whole phone screen for
 * three prescription types:
 *
 * - weightless (VARIATION: reps only, a bodyweight movement),
 * - weighted (LOAD in kg),
 * - timed (DURATION: seconds, which is the third and last [ProgressionEngine.ValueKind]).
 *
 * Plus the same headline in the three other LOAD units the engine has - per-arm kg, a stack pin and
 * a band - because those print differently and a block that only fits "60 kg" is not finished.
 *
 * Frames, `evidence/design-d-2026-11-21/`:
 * - 1{0..3}-weightless-*.png, 2{0..3}-weighted-*.png, 3{0..3}-timed-*.png
 * - 4{0..2}-unit-*.png
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class DesignDStageLabelTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/design-d-2026-11-21").apply { mkdirs() }

    /** Where the word STAGE sits, and how the range is written. */
    private enum class Style(val file: String) {
        /** "Stage I — XI" as the headline; the label is read once, inline. */
        INLINE("inline"),
        /** A micro-label "STAGES" above the range; the range keeps the block to itself. */
        MICRO("micro"),
        /** "Stage I → XI" with the cost on the right of the same line. */
        ARROW("arrow"),
        /** "Stage I — Stage XI", the phrase spelled out from stage to stage. */
        SPELLED("spelled"),
    }

    private enum class Kind(val file: String) {
        WEIGHTLESS("weightless"),
        WEIGHTED("weighted"),
        TIMED("timed"),
    }

    private val stageCount = 11
    private val rangeCompact = "I \u2014 ${ProgressionEngine.stageName(stageCount)}"
    private val rangeSpelled =
        "I \u2014 Stage ${ProgressionEngine.stageName(stageCount)}"

    private fun stages(repsPerSet: Int?): List<WorkoutViewModel.LevelStageDetail> =
        (1..stageCount).map { stage ->
            WorkoutViewModel.LevelStageDetail(
                stage = stage,
                roman = ProgressionEngine.stageName(stage),
                reps = if (repsPerSet == null) emptyList() else List(4) { repsPerSet }
            )
        }

    private val weightPlain = ProgressionEngine.PrescribedValue(
        kind = ProgressionEngine.ValueKind.VARIATION,
        value = null,
        variation = "Push-Up",
        loadUnit = null
    )

    private fun load(value: Double, unit: ProgressionEngine.LoadUnit) =
        ProgressionEngine.PrescribedValue(
            kind = ProgressionEngine.ValueKind.LOAD,
            value = value,
            variation = null,
            loadUnit = unit
        )

    private val timed = ProgressionEngine.PrescribedValue(
        kind = ProgressionEngine.ValueKind.DURATION,
        value = 45.0,
        variation = null,
        loadUnit = null
    )

    /** The headline + caption a type prints inside the block. */
    private data class Facts(val headline: String, val caption: String, val microLabel: String)

    private fun facts(kind: Kind): Facts = when (kind) {
        // The closed row already prints the load or the reps, so the caption adds what it does not:
        // the set count, and the reps on a loaded level.
        Kind.WEIGHTLESS -> Facts(rangeCompact, "8\u201312 reps \u00b7 4 sets", "Stages")
        Kind.WEIGHTED -> Facts(rangeCompact, "60 kg \u00b7 8\u201312 reps \u00b7 4 sets", "Stages")
        // A timed level has no Roman stages in the data today (its stage rows carry no reps), so the
        // block's headline is the duration itself - see the page's note.
        Kind.TIMED -> Facts("45 s", "4 sets at this level", "Hold")
    }

    private fun prescribed(kind: Kind): ProgressionEngine.PrescribedValue = when (kind) {
        Kind.WEIGHTLESS -> weightPlain
        Kind.WEIGHTED -> load(60.0, ProgressionEngine.LoadUnit.KG)
        Kind.TIMED -> timed
    }

    private fun rowCost(kind: Kind): String = when (kind) {
        Kind.WEIGHTLESS -> "8\u201312 reps"
        Kind.WEIGHTED -> "60 kg"
        Kind.TIMED -> "45 s"
    }

    // ---------------------------------------------------------------------------------------
    // The phone: real sheet width, real insets, three rungs, the current one open.
    // ---------------------------------------------------------------------------------------

    @Composable
    private fun PhoneScreen(
        kind: Kind,
        style: Style,
        weighlessReps: Int = 10,
        openBlock: @Composable (Facts) -> Unit
    ) {
        val f = facts(kind)
        val rows = listOf(1, 2, 3)
        WorkoutTrackerTheme {
            Surface(color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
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
                                text = when (kind) {
                                    Kind.WEIGHTLESS -> "Push-Up"
                                    Kind.WEIGHTED -> "Barbell Bench Press"
                                    Kind.TIMED -> "Plank"
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "These are this exercise's levels. The app moves you up by " +
                                    "itself once the sets at your level are done.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                rows.forEach { level ->
                                    val current = level == 2
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (current)
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                            else
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            border = BorderStroke(
                                                if (current) 2.dp else 1.5.dp,
                                                if (current) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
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
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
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
                                                            .fillMaxWidth(0.5f)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(
                                                                if (current) MaterialTheme.colorScheme.primary
                                                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                                            )
                                                    )
                                                }
                                                Text(
                                                    text = rowCost(kind),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (current) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                    maxLines = 1
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (current) "\u2212" else "+",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (current) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, top = 5.dp, bottom = 2.dp, end = 2.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(2.dp)
                                                        .height(46.dp)
                                                        .clip(RoundedCornerShape(1.dp))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                                )
                                                Box(modifier = Modifier.padding(start = 9.dp)) {
                                                    openBlock(f)
                                                }
                                            }
                                        }
                                    }
                                }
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

    // ---------------------------------------------------------------------------------------
    // The four label treatments - only the inside of the D block differs.
    // ---------------------------------------------------------------------------------------

    @Composable
    private fun DBlock(style: Style, facts: Facts) {
        val primary = MaterialTheme.colorScheme.primary
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        when (style) {
            Style.INLINE -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(primary.copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Stage ${facts.headline}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.sp
                    ),
                    color = primary
                )
                Text(
                    text = facts.caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
            }

            Style.MICRO -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(primary.copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = facts.microLabel.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    ),
                    color = muted.copy(alpha = 0.8f)
                )
                Text(
                    text = facts.headline,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.sp
                    ),
                    color = primary
                )
                Text(
                    text = facts.caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
            }

            Style.ARROW -> Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(primary.copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "Stage I \u2192 ${ProgressionEngine.stageName(stageCount)}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.sp
                    ),
                    color = primary
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = facts.caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted,
                    maxLines = 1
                )
            }

            Style.SPELLED -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(primary.copy(alpha = 0.06f))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Stage $rangeSpelled",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.sp
                    ),
                    color = primary
                )
                Text(
                    text = facts.caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = muted
                )
            }
        }
    }

    // ---------------------------------------------------------------------------------------
    // One test per type: the four treatments in a row, captured one after the other.
    // ---------------------------------------------------------------------------------------

    private fun captureAll(kind: Kind, firstIndex: Int) {
        var style by mutableStateOf(Style.INLINE)
        composeTestRule.setContent {
            PhoneScreen(kind = kind, style = style) { f -> DBlock(style, f) }
        }
        Style.entries.forEachIndexed { i, s ->
            style = s
            composeTestRule.waitForIdle()
            captureScreenRoboImage(
                filePath = File(out, "${firstIndex + i}-${kind.file}-${s.file}.png").path
            )
        }
    }

    @Test
    fun weightless() = captureAll(Kind.WEIGHTLESS, 10)

    @Test
    fun weighted() = captureAll(Kind.WEIGHTED, 20)

    @Test
    fun timed() = captureAll(Kind.TIMED, 30)

    /** The same headline in the other LOAD units: per-arm kg, a stack pin, a band. */
    @Test
    fun otherLoadUnits() {
        val units = listOf(
            Triple(load(20.0, ProgressionEngine.LoadUnit.KG_EACH), "20 kg each", "8\u201312 reps"),
            Triple(load(7.0, ProgressionEngine.LoadUnit.STACK_STEP), "Pin 7", "8\u201312 reps"),
            Triple(load(2.0, ProgressionEngine.LoadUnit.RESISTANCE_STEP), "Red band", "8\u201312 reps")
        )
        var index by mutableStateOf(0)
        composeTestRule.setContent {
            val (rx, cost, reps) = units[index]
            WorkoutTrackerTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .padding(top = 64.dp)
                                .fillMaxWidth(0.94f)
                                .widthIn(max = 560.dp)
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "Dumbbell Lateral Raise",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "These are this exercise's levels. The app moves you up by " +
                                        "itself once the sets at your level are done.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                        Spacer(modifier = Modifier.width(7.dp))
                                        Text(
                                            text = "Level 2",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.widthIn(min = 76.dp)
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
                                                    .fillMaxWidth(0.5f)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                        Text(
                                            text = cost,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "\u2212",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, top = 5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .height(46.dp)
                                            .clip(RoundedCornerShape(1.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                    )
                                    Box(modifier = Modifier.padding(start = 9.dp)) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "Stage $rangeCompact",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.ExtraBold,
                                                    letterSpacing = 0.sp
                                                ),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = "$cost \u00b7 $reps",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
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
        val names = listOf("each", "pin", "band")
        names.forEachIndexed { i, name ->
            index = i
            composeTestRule.waitForIdle()
            captureScreenRoboImage(filePath = File(out, "${40 + i}-unit-$name.png").path)
        }
    }
}
