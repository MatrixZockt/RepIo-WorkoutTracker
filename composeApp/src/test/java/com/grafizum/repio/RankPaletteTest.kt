package com.grafizum.repio

import androidx.compose.ui.graphics.Color
import com.grafizum.repio.ui.components.Hsl
import com.grafizum.repio.ui.components.RankPalette
import com.grafizum.repio.ui.components.STRENGTH_TIERS
import com.grafizum.repio.ui.theme.isDarkThemeUsedFor
import com.grafizum.repio.ui.theme.resolveColorScheme
import com.grafizum.repio.ui.theme.withThemedContainers
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

/**
 * THE GENERAL FIX, MEASURED ON EVERY THEME THE APP HAS.
 *
 * Owner, 2026-11-21: *"I want it to be strongly recognizable like d2 and d6 but if we put it in a
 * different theme it's gonna look an absolute chaos of colors. Can we maybe find a fix for that
 * somehow? Not for every single theme but a general fix."*
 *
 * So the rule in [RankPalette] is asserted against ALL NINE real schemes - the four light ones and
 * the five dark ones - rather than against a hand-picked pair. No theme gets its own numbers:
 * every case below is the same two promises.
 *
 *  1. A rank used as text clears 4.5:1 on that theme's surface. This is the promise that fails
 *     today: Intermediate blue #3B82D6 is ~3:1 on a dark surface, so the one label that names the
 *     rank is the hardest thing on the row to read.
 *  2. A rank used as a fill stays a TINT of that theme's own card: its HSL lightness is within
 *     [RankPalette.MAX_TINT_LIGHTNESS_SHIFT] of the surface's, and its saturation is capped. Five
 *     of those together are five soft cards - not five saturated slabs.
 *
 * The old behaviour is asserted too, at the bottom: raw rank ink on a dark theme must FAIL the
 * floor. That is what keeps this file from passing on a rule that stopped meaning anything.
 */
class RankPaletteTest {

    /** Every theme the app can select, exactly the ids `resolveColorScheme` routes on. */
    private val themes = listOf(
        "BEIGE", "EMERALD", "CRIMSON", "ROYAL_BLUE",
        "FLAME", "OCEAN", "ROSE", "PURPLE", "DEVELOPER"
    )

    /** The scheme the running app paints with, containers included. */
    private fun surfaceOf(option: String): Color {
        val dark = isDarkThemeUsedFor(option, isSystemDark = true)
        return resolveColorScheme(option, isDark = true).withThemedContainers(dark).surface
    }

    @Test
    fun everyRankReadsAsTextOnEveryTheme() {
        themes.forEach { option ->
            val surface = surfaceOf(option)
            STRENGTH_TIERS.forEach { tier ->
                val ink = RankPalette.ink(tier.color, surface)
                val ratio = RankPalette.contrastRatio(ink, surface)
                assertTrue(
                    "$option: ${tier.labelKey} ink ${hex(ink)} on ${hex(surface)} is " +
                        "${"%.2f".format(ratio)}:1, under the ${RankPalette.MIN_INK_CONTRAST}:1 floor",
                    ratio >= RankPalette.MIN_INK_CONTRAST
                )
            }
        }
    }

    @Test
    fun everyRankTintStaysATintOfItsOwnTheme() {
        themes.forEach { option ->
            val surface = surfaceOf(option)
            val surfaceHsl = Hsl.of(surface)
            STRENGTH_TIERS.forEach { tier ->
                val tint = RankPalette.tint(tier.color, surface)
                val tintHsl = Hsl.of(tint)
                assertTrue(
                    "$option: ${tier.labelKey} tint ${hex(tint)} sits " +
                        "${"%.3f".format(abs(tintHsl.l - surfaceHsl.l))} in lightness away from " +
                        "the surface ${hex(surface)}, past the " +
                        "${RankPalette.MAX_TINT_LIGHTNESS_SHIFT} cap",
                    abs(tintHsl.l - surfaceHsl.l) <= RankPalette.MAX_TINT_LIGHTNESS_SHIFT + QUANTISATION
                )
                assertTrue(
                    "$option: ${tier.labelKey} tint ${hex(tint)} carries ${"%.2f".format(tintHsl.s)} " +
                        "saturation, past the ${RankPalette.MAX_TINT_SATURATION} cap",
                    tintHsl.s <= RankPalette.MAX_TINT_SATURATION + QUANTISATION
                )
                // And it is still a visible box: a tint that matched the surface exactly would be
                // an invisible card on a sheet whose rows are supposed to read as rank-coloured.
                assertTrue(
                    "$option: ${tier.labelKey} tint ${hex(tint)} is indistinguishable from the " +
                        "surface ${hex(surface)}",
                    RankPalette.contrastRatio(tint, surface) >= 1.03f
                )
            }
        }
    }

    /**
     * The failure this rule exists for, kept as a case so the fix cannot be "reverted" by a future
     * change that passes only because the old numbers were never written down.
     *
     * It is the WORST rank per theme, not a named one: on the light themes most ranks fail (about
     * 2.1:1) and on the dark ones the Advanced violet does (4.0:1), so naming Intermediate blue -
     * the first version of this case did - asserted a failure that does not exist on Flame.
     */
    @Test
    fun theRawRankInkBreaksOnEveryThemeAndTheRuleFixesIt() {
        themes.forEach { option ->
            val surface = surfaceOf(option)
            val rawWorst = STRENGTH_TIERS.minOf { RankPalette.contrastRatio(it.color, surface) }
            assertTrue(
                "$option: the raw rank colours already clear " +
                    "${RankPalette.MIN_INK_CONTRAST}:1 on ${hex(surface)} at their worst " +
                    "(${"%.2f".format(rawWorst)}:1), so this test no longer describes a real " +
                    "failure and the palette rule should be re-justified rather than kept",
                rawWorst < RankPalette.MIN_INK_CONTRAST
            )
            val fixedWorst = STRENGTH_TIERS.minOf {
                RankPalette.contrastRatio(RankPalette.ink(it.color, surface), surface)
            }
            assertTrue(
                "$option: the rule did not fix it - ${hex(surface)} worst is " +
                    "${"%.2f".format(fixedWorst)}:1",
                fixedWorst >= RankPalette.MIN_INK_CONTRAST
            )
        }
    }

    /**
     * Compose packs each colour channel into a 16-bit float, so an HSL round-trip can come back a
     * hair off the number it was built from. One percent is well inside what that costs and far
     * outside what a violated cap would show.
     */
    private val QUANTISATION = 0.01f

    /**
     * The numbers the evidence page prints, written from THIS code so the page cannot drift from
     * what the app does. Worst ratio per theme, over the five ranks.
     */
    @Test
    fun writesTheContrastTable() {
        val rows = themes.map { option ->
            val surface = surfaceOf(option)
            val worstInk = STRENGTH_TIERS.minOf { RankPalette.contrastRatio(RankPalette.ink(it.color, surface), surface) }
            val worstRaw = STRENGTH_TIERS.minOf { RankPalette.contrastRatio(it.color, surface) }
            val widestTint = STRENGTH_TIERS.maxOf { abs(Hsl.of(RankPalette.tint(it.color, surface)).l - Hsl.of(surface).l) }
            "| $option | ${hex(surface)} | ${"%.1f".format(worstRaw)}:1 | ${"%.1f".format(worstInk)}:1 | ${"%.3f".format(widestTint)} |"
        }
        val table = buildString {
            appendLine("| Theme | Card surface | Raw rank ink (worst) | Fixed ink (worst) | Widest tint shift |")
            appendLine("| --- | --- | --- | --- | --- |")
            rows.forEach { appendLine(it) }
        }
        val out = File("../evidence/ladder-rank-themes-2026-11-21").apply { mkdirs() }
        File(out, "contrast.md").writeText(table)
        assertTrue(table.lines().size >= themes.size + 2)
    }

    private fun hex(color: Color): String {
        fun channel(c: Float) = (c * 255f).toInt().coerceIn(0, 255).toString(16).padStart(2, '0')
        return "#${channel(color.red)}${channel(color.green)}${channel(color.blue)}"
    }
}
