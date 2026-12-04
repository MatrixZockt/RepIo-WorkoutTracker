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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
 * ROUND FOUR: the rank colours are FIXED - what changes is where they are worn.
 *
 * Owner, 2026-11-21:
 *
 *  - *"let's make it four columns when there is a weight"*
 *  - *"remove the weight from the status bar of the level above if it's being extended and put it
 *    back when it's being minimized so that it's adaptive. Same goes for the reps showing. So that
 *    it is removed when it's extended and shown when it's not extended."*
 *  - *"the reps are supposed to show when there is no weight for an exercise, otherwise if there is
 *    a weight then show the weight"*
 *  - *"for the rank colors, the rank colors will always stay the same, what I wanted to see as a
 *    difference is how it is displayed. Currently you are showing different colors as the status
 *    bar, but I was wondering if we should maybe do it as the general level box in that color or if
 *    we should you have the level labels colored or other things"*
 *
 * So every frame in this file uses the app's own five tiers, in the app's own colours
 * ([com.grafizum.repio.ui.components.STRENGTH_TIERS], repeated below because the study has to draw
 * them on a plain Surface). The only thing that varies across D1-D5 is how a rung WEARS its rank:
 *
 *  - D1 [RowLook.BAR]   the rank dot + the rank fill in the level bar (what ships today)
 *  - D2 [RowLook.BOX]   the whole level box tinted, its border in the rank colour
 *  - D3 [RowLook.LABEL] only the "Level N" text in the rank colour, box and bar neutral
 *  - D4 [RowLook.PILL]  the rank's own name ("Intermediate") as a pill beside the level
 *  - D5 [RowLook.RAIL]  a rank rail down the card's left edge, everything else neutral
 *
 * E1/E2 are the adaptive block: four columns once the ladder has a load, three when it has none,
 * and the open rung drops the weight/reps from its own status line while it is extended.
 *
 * Frames in `evidence/ladder-rank-2026-11-21/`.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LadderRankStudyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/ladder-rank-2026-11-21").apply { mkdirs() }

    private val range = "I \u2014 XI"

    // ---------------------------------------------------------------------------------------
    // The five tiers, exactly as STRENGTH_TIERS has them. Same colours in every frame.
    // ---------------------------------------------------------------------------------------

    private val tierColors = listOf(
        Color(0xFF8A97A6), // Beginner
        Color(0xFF3FA36B), // Novice
        Color(0xFF3B82D6), // Intermediate
        Color(0xFF8E5BD0), // Advanced
        Color(0xFFD4A21A)  // Elite
    )

    private val tierNames = listOf("Beginner", "Novice", "Intermediate", "Advanced", "Elite")

    /** The app's fifths rule: the same cut [strengthTierFor] makes. */
    private fun rankIndex(level: Int, maxLevel: Int): Int {
        if (maxLevel <= 1) return 0
        val fraction = ((level - 1).toFloat() / (maxLevel - 1)).coerceIn(0f, 1f)
        return (fraction * tierColors.size).toInt().coerceIn(0, tierColors.lastIndex)
    }

    // ---------------------------------------------------------------------------------------
    // Pieces.
    // ---------------------------------------------------------------------------------------

    /** One fact: a micro-label over its value, laid out like the picked screenshot. */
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
                        maxLines = 1,
                        overflow = TextOverflow.Clip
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

    /** The five bands as a strip; the band the sheet is opened on is the filled one. */
    @Composable
    private fun RankStrip(selectedIndex: Int) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            tierNames.forEachIndexed { i, name ->
                val color = tierColors[i]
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
                    // Under the dot, one line: "Intermediate" is wider than a fifth of the sheet.
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) color else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    private data class Rung(
        val level: Int,
        /** The rung's own status line while it is FOLDED. An open rung prints none of it. */
        val summary: String,
        val rank: Color,
        val rankName: String,
        val fraction: Float
    )

    /** How a rung wears its rank. The colour itself never changes across these. */
    private enum class RowLook { BAR, BOX, LABEL, PILL, RAIL, BOX_PILL }

    @Composable
    private fun RungRow(
        rung: Rung,
        open: Boolean,
        look: RowLook,
        block: (@Composable () -> Unit)? = null
    ) {
        val scheme = MaterialTheme.colorScheme
        val tinted = look == RowLook.BOX || look == RowLook.BOX_PILL
        val pill = look == RowLook.PILL || look == RowLook.BOX_PILL
        val fill = if (tinted) rung.rank.copy(alpha = if (open) 0.18f else 0.12f)
                   else scheme.surfaceVariant.copy(alpha = 0.5f)
        val border = when {
            tinted -> BorderStroke(
                if (open) 2.dp else 1.5.dp,
                rung.rank.copy(alpha = if (open) 1f else 0.5f)
            )
            else -> BorderStroke(
                if (open) 2.dp else 1.5.dp,
                if (open) scheme.primary else scheme.outlineVariant.copy(alpha = 0.4f)
            )
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = fill,
                border = border,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    when (look) {
                        RowLook.RAIL -> {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(rung.rank)
                            )
                            Spacer(modifier = Modifier.width(9.dp))
                        }
                        RowLook.LABEL, RowLook.PILL, RowLook.BOX_PILL -> Unit
                        else -> {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(rung.rank)
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                        }
                    }
                    Text(
                        text = "Level ${rung.level}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = when {
                            look == RowLook.LABEL || look == RowLook.BOX_PILL -> rung.rank
                            look == RowLook.BOX -> if (open) rung.rank else scheme.onSurface
                            else -> scheme.onSurface
                        },
                        modifier = Modifier.widthIn(min = 66.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (pill) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(rung.rank.copy(alpha = 0.14f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = rung.rankName,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 7.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = rung.rank,
                                maxLines = 1
                            )
                        }
                    }
                    if (!pill) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(scheme.outlineVariant.copy(alpha = 0.3f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(rung.fraction)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        when (look) {
                                            RowLook.BAR -> rung.rank
                                            RowLook.BOX -> rung.rank.copy(alpha = 0.55f)
                                            else -> scheme.onSurfaceVariant.copy(alpha = 0.35f)
                                        }
                                    )
                            )
                        }
                    }
                    // The pill looks have no bar, so the free space is taken here instead.
                    if (pill) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    // THE ADAPTIVE LINE. Folded: the rung says what it costs. Open: the block
                    // underneath says it, so the rung stops repeating it (owner, 2026-11-21).
                    if (!open && rung.summary.isNotEmpty()) {
                        Text(
                            text = rung.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (open) "\u2212" else "+",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            if (open && block != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 5.dp, end = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(44.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    )
                    Box(modifier = Modifier.padding(start = 9.dp)) { block() }
                }
            }
        }
    }

    @Composable
    private fun Sheet(
        title: String,
        rungs: List<Rung>,
        openLevel: Int?,
        look: RowLook,
        banner: (@Composable () -> Unit)? = null,
        // LAST so the trailing lambda is the open rung's block.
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
                            .padding(top = 48.dp)
                            .fillMaxWidth(0.94f)
                            .widthIn(max = 560.dp)
                            .heightIn(max = 760.dp)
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
                                rungs.forEach { rung ->
                                    RungRow(
                                        rung = rung,
                                        open = openLevel == rung.level,
                                        look = look,
                                        block = if (openLevel == rung.level) block else null
                                    )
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

    /** Six rungs of a bodyweight ladder: one summary for every rung, so only the rank moves. */
    private fun rankRungs(): List<Rung> = (1..6).map { lvl ->
        val i = rankIndex(lvl, 6)
        Rung(
            level = lvl,
            summary = "8\u201312 reps",
            rank = tierColors[i],
            rankName = tierNames[i],
            fraction = 0.15f + 0.85f * (lvl - 1) / 5f
        )
    }

    /** Six rungs of a loaded ladder: the load climbs, the rank climbs with it. */
    private fun loadedRungs(): List<Rung> = (1..6).map { lvl ->
        val i = rankIndex(lvl, 6)
        Rung(
            level = lvl,
            summary = "${35 + lvl * 5} kg \u00b7 8\u201312 reps",
            rank = tierColors[i],
            rankName = tierNames[i],
            fraction = 0.15f + 0.85f * (lvl - 1) / 5f
        )
    }

    /** Three rungs, all Beginner/Novice: a short weightless ladder. */
    private fun pushUpRungs(): List<Rung> = (1..3).map { lvl ->
        Rung(
            level = lvl,
            summary = "8\u201312 reps",
            rank = tierColors[rankIndex(lvl, 3)],
            rankName = tierNames[rankIndex(lvl, 3)],
            fraction = 0.2f + 0.8f * (lvl - 1) / 2f
        )
    }

    private fun weightedBlock(): @Composable () -> Unit = {
        Columns(
            listOf(
                Cell("Stages", range, primary = true),
                Cell("Weight", "50 kg"),
                Cell("Reps", "8\u201312"),
                Cell("Sets", "4")
            )
        )
    }

    private fun weightlessBlock(): @Composable () -> Unit = {
        Columns(
            listOf(
                Cell("Stages", "I \u2014 VIII", primary = true),
                Cell("Reps", "8\u201312"),
                Cell("Sets", "3")
            )
        )
    }

    // ---------------------------------------------------------------------------------------
    // D - one palette, five ways of wearing it.
    // ---------------------------------------------------------------------------------------

    private fun rankFrame(name: String, look: RowLook) {
        composeTestRule.setContent {
            Sheet("Push-Up", rankRungs(), openLevel = null, look = look)
        }
        capture(name)
    }

    @Test
    fun d1RankInTheBar() = rankFrame("40-rank-bar.png", RowLook.BAR)

    @Test
    fun d2RankTintsTheBox() = rankFrame("41-rank-box.png", RowLook.BOX)

    @Test
    fun d3RankColoursTheLabel() = rankFrame("42-rank-label.png", RowLook.LABEL)

    @Test
    fun d4RankAsAPill() = rankFrame("43-rank-pill.png", RowLook.PILL)

    @Test
    fun d5RankAsARail() = rankFrame("44-rank-rail.png", RowLook.RAIL)

    /** Everything at once: the box in the rank colour, the label in it, and the rank's name. */
    @Test
    fun d6RankBoxAndName() = rankFrame("45-rank-box-and-name.png", RowLook.BOX_PILL)

    // ---------------------------------------------------------------------------------------
    // E - four columns with a load, three without; the open rung stops repeating itself.
    // ---------------------------------------------------------------------------------------

    @Test
    fun e1LoadedFourColumnsAndQuietOpenRung() {
        composeTestRule.setContent {
            Sheet("Barbell Bench Press", loadedRungs(), openLevel = 3, look = RowLook.BOX) {
                weightedBlock()()
            }
        }
        capture("50-weighted-expanded.png")
    }

    @Test
    fun e2WeightlessThreeColumnsAndQuietOpenRung() {
        composeTestRule.setContent {
            Sheet("Push-Up", pushUpRungs(), openLevel = 2, look = RowLook.BOX) {
                weightlessBlock()()
            }
        }
        capture("51-weightless-expanded.png")
    }

    // ---------------------------------------------------------------------------------------
    // F - the whole sheet, as it would land on the phone.
    // ---------------------------------------------------------------------------------------

    private fun fullFrame(name: String, look: RowLook) {
        composeTestRule.setContent {
            Sheet(
                title = "Barbell Bench Press",
                rungs = loadedRungs(),
                openLevel = 3,
                look = look,
                banner = { RankStrip(selectedIndex = rankIndex(3, 6)) }
            ) {
                weightedBlock()()
            }
        }
        capture(name)
    }

    @Test
    fun f1ComposedBox() = fullFrame("60-full-box.png", RowLook.BOX)

    @Test
    fun f2ComposedLabel() = fullFrame("61-full-label.png", RowLook.LABEL)

    @Test
    fun f3ComposedPill() = fullFrame("62-full-pill.png", RowLook.PILL)

    @Test
    fun f4ComposedRail() = fullFrame("63-full-rail.png", RowLook.RAIL)

    @Test
    fun f5ComposedBoxAndName() = fullFrame("64-full-box-and-name.png", RowLook.BOX_PILL)
}
