package com.grafizum.repio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import com.grafizum.repio.ui.components.RankPalette
import com.grafizum.repio.ui.theme.WorkoutTrackerTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * THE SAME STRONG DESIGN ON ALL NINE THEMES.
 *
 * Owner, 2026-11-21: *"I want it to be strongly recognizable like d2 and d6 but if we put it in a
 * different theme it's gonna look an absolute chaos of colors. Can we maybe find a fix for that
 * somehow? Not for every single theme but a general fix."*
 *
 * Two frames per theme, identical content, differing ONLY in the colour maths:
 *
 *  - [Mode.RAW] is what the D2/D6 study did: `rank.copy(alpha = 0.12f)` for the fill, the rank
 *    colour itself for the label. Correct on a light card, wrong everywhere else.
 *  - [Mode.FIXED] is [RankPalette]: the fill takes the surface's lightness and keeps the rank's
 *    hue, the label walks toward the far end of its own hue until it clears 4.5:1.
 *
 * The frames with five ranks stacked are a STRESS TEST, not the real sheet: the shipping dialog
 * lists one band's rungs at a time, so a real sheet shows ONE rank colour. `79`/`80` are that real
 * case - four Novice rungs, one open with the four-column block.
 *
 * Frames in `evidence/ladder-rank-themes-2026-11-21/`.
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel7Pro, sdk = [34])
class LadderThemeRankStudyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val out = File("../evidence/ladder-rank-themes-2026-11-21").apply { mkdirs() }

    private val tierColors = listOf(
        Color(0xFF8A97A6), Color(0xFF3FA36B), Color(0xFF3B82D6), Color(0xFF8E5BD0), Color(0xFFD4A21A)
    )

    private val tierNames = listOf("Beginner", "Novice", "Intermediate", "Advanced", "Elite")

    private fun rankIndex(level: Int, maxLevel: Int): Int {
        if (maxLevel <= 1) return 0
        val fraction = ((level - 1).toFloat() / (maxLevel - 1)).coerceIn(0f, 1f)
        return (fraction * tierColors.size).toInt().coerceIn(0, tierColors.lastIndex)
    }

    private data class Cell(val label: String, val value: String, val primary: Boolean = false)

    /** [accent] is what the leading value is written in: the rank's ink here, so the block under
     * a tinted card stays in ONE hue instead of adding the theme accent as a sixth colour. */
    @Composable
    private fun Columns(cells: List<Cell>, accent: Color) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.06f))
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
                        color = if (cell.primary) accent else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    /** The five bands; always all five at once, which is the hardest case for a rank colour. */
    @Composable
    private fun Strip(mode: Mode, surface: Color, selected: Int) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxWidth()) {
            tierNames.forEachIndexed { i, name ->
                val raw = tierColors[i]
                val ink = if (mode == Mode.FIXED) RankPalette.ink(raw, surface) else raw
                val isSelected = i == selected
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                isSelected && mode == Mode.FIXED ->
                                    RankPalette.tint(raw, surface, 1.2f)
                                isSelected -> raw.copy(alpha = 0.16f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            }
                        )
                        .padding(horizontal = 2.dp, vertical = 6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .background(ink)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 7.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) ink else MaterialTheme.colorScheme.onSurfaceVariant,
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
        val summary: String,
        val rank: Color,
        val rankName: String,
        val fraction: Float
    )

    private enum class Mode { RAW, FIXED }

    @Composable
    private fun RungRow(
        rung: Rung,
        open: Boolean,
        mode: Mode,
        surface: Color,
        block: (@Composable () -> Unit)? = null
    ) {
        val fill = when (mode) {
            Mode.RAW -> rung.rank.copy(alpha = if (open) 0.18f else 0.12f)
            Mode.FIXED -> RankPalette.tint(rung.rank, surface, if (open) 1.7f else 1f)
        }
        val ink = when (mode) {
            Mode.RAW -> rung.rank
            Mode.FIXED -> RankPalette.ink(rung.rank, surface)
        }
        val border = when (mode) {
            Mode.RAW -> rung.rank.copy(alpha = if (open) 1f else 0.5f)
            Mode.FIXED -> RankPalette.edge(rung.rank, surface)
        }
        val pillFill = when (mode) {
            Mode.RAW -> rung.rank.copy(alpha = 0.16f)
            Mode.FIXED -> ink.copy(alpha = 0.14f)
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = fill,
                border = BorderStroke(if (open) 2.dp else 1.5.dp, border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Level ${rung.level}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = ink,
                        modifier = Modifier.widthIn(min = 66.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(pillFill)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = rung.rankName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 7.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = ink,
                            maxLines = 1
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (!open && rung.summary.isNotEmpty()) {
                        Text(
                            text = rung.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(
                        text = if (open) "\u2212" else "+",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            .background(
                                when (mode) {
                                    Mode.RAW -> MaterialTheme.colorScheme.primary
                                    Mode.FIXED -> RankPalette.ink(rung.rank, surface)
                                }.copy(alpha = 0.3f)
                            )
                    )
                    Box(modifier = Modifier.padding(start = 9.dp)) { block() }
                }
            }
        }
    }

    @Composable
    private fun ThemeSheet(
        themeKey: String,
        mode: Mode,
        rungs: List<Rung>,
        openLevel: Int?,
        selectedBand: Int,
        block: (@Composable () -> Unit)? = null
    ) {
        WorkoutTrackerTheme(themeOption = themeKey) {
            val surface = MaterialTheme.colorScheme.surface
            Surface(color = MaterialTheme.colorScheme.background) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = surface,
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
                                text = "Push-Up",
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
                            Strip(mode, surface, selectedBand)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                rungs.forEach { rung ->
                                    RungRow(
                                        rung = rung,
                                        open = openLevel == rung.level,
                                        mode = mode,
                                        surface = surface,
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

    /** Six rungs across five bands: the worst case, five hues on one sheet. */
    private fun rainbowRungs(): List<Rung> = (1..6).map { lvl ->
        val i = rankIndex(lvl, 6)
        Rung(
            level = lvl,
            summary = "8\u201312 reps",
            rank = tierColors[i],
            rankName = tierNames[i],
            fraction = 0.15f + 0.85f * (lvl - 1) / 5f
        )
    }

    /** The real sheet: ONE band's rungs, so one rank colour. Four Novice levels, 6 open. */
    private fun noviceBandRungs(): List<Rung> = (5..8).map { lvl ->
        Rung(
            level = lvl,
            summary = "8\u201312 reps",
            rank = tierColors[1],
            rankName = tierNames[1],
            fraction = 0.3f + 0.2f * (lvl - 5)
        )
    }

    private fun stressFrame(name: String, themeKey: String, mode: Mode) {
        composeTestRule.setContent {
            ThemeSheet(
                themeKey = themeKey,
                mode = mode,
                rungs = rainbowRungs(),
                openLevel = null,
                selectedBand = 2
            )
        }
        capture(name)
    }

    private fun bandFrame(name: String, themeKey: String) {
        composeTestRule.setContent {
            ThemeSheet(
                themeKey = themeKey,
                mode = Mode.FIXED,
                rungs = noviceBandRungs(),
                openLevel = 6,
                selectedBand = 1
            ) {
                // A push-up has no load, so the block is three columns - the other half of
                // the owner's rule, on the realistic sheet. Its leading value is written in the
                // rank's ink, not the theme accent: one hue under a rank-tinted card.
                val accent = RankPalette.ink(tierColors[1], MaterialTheme.colorScheme.surface)
                Columns(
                    listOf(
                        Cell("Stages", "I \u2014 VIII", primary = true),
                        Cell("Reps", "8\u201312"),
                        Cell("Sets", "3")
                    ),
                    accent = accent
                )
            }
        }
        capture(name)
    }

    // The pair that shows the difference: the same sheet, raw maths and fixed maths.
    @Test
    fun flameRaw() = stressFrame("70-flame-raw.png", "FLAME", Mode.RAW)

    @Test
    fun flameFixed() = stressFrame("71-flame-fixed.png", "FLAME", Mode.FIXED)

    @Test
    fun beigeRaw() = stressFrame("72-beige-raw.png", "BEIGE", Mode.RAW)

    @Test
    fun beigeFixed() = stressFrame("73-beige-fixed.png", "BEIGE", Mode.FIXED)

    // The rest of the themes, fixed only: the rule is supposed to need no per-theme tuning.
    @Test
    fun oceanFixed() = stressFrame("74-ocean-fixed.png", "OCEAN", Mode.FIXED)

    @Test
    fun purpleFixed() = stressFrame("75-purple-fixed.png", "PURPLE", Mode.FIXED)

    @Test
    fun royalFixed() = stressFrame("76-royal-fixed.png", "ROYAL_BLUE", Mode.FIXED)

    @Test
    fun crimsonFixed() = stressFrame("77-crimson-fixed.png", "CRIMSON", Mode.FIXED)

    @Test
    fun emeraldFixed() = stressFrame("78-emerald-fixed.png", "EMERALD", Mode.FIXED)

    // And the sheet as it actually opens: one band, one rank, four columns.
    @Test
    fun flameBand() = bandFrame("79-flame-band.png", "FLAME")

    @Test
    fun beigeBand() = bandFrame("80-beige-band.png", "BEIGE")
}
