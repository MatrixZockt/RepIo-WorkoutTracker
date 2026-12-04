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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE MIX-AND-MATCH STUDY: one block, one place for the weight, one set of rank colours.
 *
 * Owner, 2026-11-21 (with a marked-up screenshot of the columns block): *"let's go with the design
 * that is shown in the attached image but instead of steps to show stages and have another label
 * added if there is also a weight that has to do with it. And give a few different examples if maybe
 * we should also show the weight on the level card itself or if we should show it in the content
 * and I also wanted to be shown ranked so novice, intermediate, expert etc with the appropriate
 * colors so make sure you also show me a few different color designs ... I can pick all the few
 * different designs, mix them together and then you will create the final design."*
 *
 * Three independent choices, each rendered on its own, so they can be combined:
 *
 * - A: the block's columns - three facts, or four once a weight exists.
 * - B: where the weight lives - on the closed card, in the block, or both.
 * - C: the rank colours - the app's five tiers, drawn four different ways.
 *
 * Frames in `evidence/ladder-mix-2026-11-21/`.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LadderMixStudyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/ladder-mix-2026-11-21").apply { mkdirs() }

    private val range = "I \u2014 XI"

    // ---------------------------------------------------------------------------------------
    // Pieces.
    // ---------------------------------------------------------------------------------------

    /** One fact: a micro-label over its value, exactly like the picked screenshot. */
    private data class Cell(val label: String, val value: String, val primary: Boolean = false)

    @Composable
    private fun Columns(cells: List<Cell>) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f))
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            cells.forEach { cell ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cell.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.4.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1
                    )
                    Text(
                        text = cell.value,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.sp
                        ),
                        color = if (cell.primary) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    /** The five rank bands as a strip of chips; the band the open level sits in is filled. */
    @Composable
    private fun RankStrip(tiers: List<Pair<String, Color>>, selectedIndex: Int) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            tiers.forEachIndexed { i, (name, color) ->
                val selected = i == selectedIndex
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (selected) color.copy(alpha = 0.16f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        )
                        .padding(horizontal = 2.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (selected) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(if (selected) color else color.copy(alpha = 0.45f))
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    // The word sits UNDER the dot, not beside it: "Intermediate" is wider than a
                    // fifth of the sheet and beside a dot it broke mid-word ("Intermediat / e").
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }

    private data class Rung(
        val level: Int,
        val cost: String,
        val current: Boolean,
        val fraction: Float,
        /** The rank colour of this rung, when the frame is showing ranks. */
        val rank: Color? = null
    )

    @Composable
    private fun Sheet(
        title: String,
        rows: List<Rung>,
        openLevel: Int?,
        banner: (@Composable () -> Unit)? = null,
        // LAST so a trailing lambda is the open level's block, which is how every frame here
        // reads. As a middle parameter it silently bound to `banner` and the block was drawn
        // above the whole ladder.
        block: (@Composable () -> Unit)? = null
    ) {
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
                            .padding(top = 56.dp)
                            .fillMaxWidth(0.94f)
                            .widthIn(max = 560.dp)
                            .heightIn(max = 720.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text(
                                text = title,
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
                            banner?.invoke()
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                rows.forEach { r ->
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (r.current)
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                            else
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            border = BorderStroke(
                                                if (r.current) 2.dp else 1.5.dp,
                                                if (r.current) MaterialTheme.colorScheme.primary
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
                                                            when {
                                                                r.rank != null -> r.rank
                                                                r.current -> MaterialTheme.colorScheme.primary
                                                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                            }
                                                        )
                                                )
                                                Spacer(modifier = Modifier.width(7.dp))
                                                Text(
                                                    text = "Level ${r.level}",
                                                    style = MaterialTheme.typography.labelLarge.copy(
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = if (r.current) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.widthIn(min = 68.dp),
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
                                                            .fillMaxWidth(r.fraction)
                                                            .clip(RoundedCornerShape(4.dp))
                                                            .background(r.rank ?: MaterialTheme.colorScheme.primary.copy(alpha = if (r.current) 1f else 0.4f))
                                                    )
                                                }
                                                if (r.cost.isNotEmpty()) {
                                                    Text(
                                                        text = r.cost,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (r.current) MaterialTheme.colorScheme.primary
                                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                                        maxLines = 1
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                }
                                                Text(
                                                    text = if (openLevel == r.level) "\u2212" else "+",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (openLevel == r.level && block != null) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, top = 5.dp, end = 2.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(2.dp)
                                                        .height(48.dp)
                                                        .clip(RoundedCornerShape(1.dp))
                                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                                                )
                                                Box(modifier = Modifier.padding(start = 9.dp)) { block() }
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

    private fun capture(name: String) {
        composeTestRule.waitForIdle()
        captureScreenRoboImage(filePath = File(out, name).path)
    }

    private fun rungs(cost: String, levels: Int = 3, currentLevel: Int = 2): List<Rung> =
        (1..levels).map { lvl ->
            Rung(
                level = lvl,
                cost = cost,
                current = lvl == currentLevel,
                fraction = 0.15f + 0.85f * (lvl - 1) / (levels - 1).coerceAtLeast(1)
            )
        }

    // ---------------------------------------------------------------------------------------
    // A - the columns.
    // ---------------------------------------------------------------------------------------

    @Test
    fun a1WeightlessThreeColumns() {
        composeTestRule.setContent {
            Sheet("Push-Up", rungs("8\u201312 reps"), openLevel = 2) {
                Columns(
                    listOf(
                        Cell("Stages", range, primary = true),
                        Cell("Reps", "8\u201312"),
                        Cell("Sets", "4")
                    )
                )
            }
        }
        capture("10-columns-weightless.png")
    }

    @Test
    fun a2WeightedFourColumns() {
        composeTestRule.setContent {
            Sheet("Barbell Bench Press", rungs("60 kg"), openLevel = 2) {
                Columns(
                    listOf(
                        Cell("Stages", range, primary = true),
                        Cell("Weight", "60 kg"),
                        Cell("Reps", "8\u201312"),
                        Cell("Sets", "4")
                    )
                )
            }
        }
        capture("11-columns-weighted-four.png")
    }

    @Test
    fun a3WeightFoldedIntoStages() {
        composeTestRule.setContent {
            Sheet("Barbell Bench Press", rungs("60 kg"), openLevel = 2) {
                Columns(
                    listOf(
                        Cell("Stages", "$range \u00b7 60 kg", primary = true),
                        Cell("Reps", "8\u201312"),
                        Cell("Sets", "4")
                    )
                )
            }
        }
        capture("12-columns-weighted-folded.png")
    }

    // ---------------------------------------------------------------------------------------
    // B - where the weight lives.
    // ---------------------------------------------------------------------------------------

    @Test
    fun b1WeightOnTheCardOnly() {
        composeTestRule.setContent {
            Sheet("Barbell Bench Press", rungs("60 kg"), openLevel = 2) {
                Columns(
                    listOf(
                        Cell("Stages", range, primary = true),
                        Cell("Reps", "8\u201312"),
                        Cell("Sets", "4")
                    )
                )
            }
        }
        capture("20-weight-on-card.png")
    }

    @Test
    fun b2WeightInTheBlockOnly() {
        composeTestRule.setContent {
            Sheet("Barbell Bench Press", rungs(""), openLevel = 2) {
                Columns(
                    listOf(
                        Cell("Stages", range, primary = true),
                        Cell("Weight", "60 kg"),
                        Cell("Reps", "8\u201312"),
                        Cell("Sets", "4")
                    )
                )
            }
        }
        capture("21-weight-in-block.png")
    }

    @Test
    fun b3WeightInBoth() {
        composeTestRule.setContent {
            Sheet("Barbell Bench Press", rungs("60 kg"), openLevel = 2) {
                Columns(
                    listOf(
                        Cell("Stages", range, primary = true),
                        Cell("Weight", "60 kg"),
                        Cell("Reps", "8\u201312"),
                        Cell("Sets", "4")
                    )
                )
            }
        }
        capture("22-weight-both.png")
    }

    // ---------------------------------------------------------------------------------------
    // C - rank colours. Same six rungs, five bands, four palettes.
    // ---------------------------------------------------------------------------------------

    private val bandNames = listOf("Beginner", "Novice", "Intermediate", "Advanced", "Elite")

    private fun rankedRungs(colors: List<Color>): List<Rung> =
        (1..6).map { lvl ->
            val band = ((lvl - 1) * colors.size / 6).coerceIn(0, colors.lastIndex)
            Rung(
                level = lvl,
                cost = "8\u201312 reps",
                current = lvl == 3,
                fraction = 0.15f + 0.85f * (lvl - 1) / 5f,
                rank = colors[band]
            )
        }

    @Composable
    private fun RankedSheet(colors: List<Color>, selected: Int = 1) {
        Sheet(
            title = "Push-Up",
            rows = rankedRungs(colors),
            openLevel = null,
            banner = { RankStrip(bandNames.zip(colors), selected) }
        )
    }

    @Test
    fun c1AppPalette() {
        composeTestRule.setContent {
            RankedSheet(
                listOf(
                    Color(0xFF8A97A6), Color(0xFF3FA36B), Color(0xFF3B82D6),
                    Color(0xFF8E5BD0), Color(0xFFD4A21A)
                )
            )
        }
        capture("30-ranks-app-palette.png")
    }

    @Test
    fun c2PrimaryRamp() {
        composeTestRule.setContent {
            RankedSheet(
                listOf(
                    Color(0xFFD8C3AC), Color(0xFFC2A183), Color(0xFFA87E56),
                    Color(0xFF8A5A2B), Color(0xFF5E3A17)
                )
            )
        }
        capture("31-ranks-primary-ramp.png")
    }

    @Test
    fun c3CoolToWarm() {
        composeTestRule.setContent {
            RankedSheet(
                listOf(
                    Color(0xFF7E8C99), Color(0xFF5E9E8F), Color(0xFF4E86B8),
                    Color(0xFF7A6BB5), Color(0xFFB4654B)
                )
            )
        }
        capture("32-ranks-cool-to-warm.png")
    }

    @Test
    fun c4SingleAccent() {
        composeTestRule.setContent {
            // Only the band the open level sits in is coloured; every other band is greys, so the
            // sheet says "you are HERE" and nothing else competes. Level 3 of 6 is Novice, which
            // is why the accent sits at index 1 and the strip selects index 1.
            RankedSheet(
                listOf(
                    Color(0xFF9A9A96), Color(0xFF8A5A2B), Color(0xFF7E7E79),
                    Color(0xFF5D5D58), Color(0xFF3C3C38)
                ),
                selected = 1
            )
        }
        capture("33-ranks-single-accent.png")
    }
}
