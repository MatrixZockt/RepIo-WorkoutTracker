package com.grafizum.repio.ui.components

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * PAINTING A RANK COLOUR ON A THEME IT WAS NOT DESIGNED FOR.
 *
 * The five rank tiers ([STRENGTH_TIERS]) are fixed brand colours: Beginner grey, Novice green,
 * Intermediate blue, Advanced violet, Elite gold. They were chosen against a light card, where
 * `rank.copy(alpha = 0.12f)` gives a soft pastel wash and the rank colour itself is readable as
 * text.
 *
 * On any theme but a light one the same two moves fail, and the owner saw it coming
 * (2026-11-21): *"if we put it in a different theme it's gonna look an absolute chaos of
 * colors."* Both failures are measurable rather than a matter of taste - the numbers below are
 * from `RankPaletteTest` against the app's real schemes:
 *
 *  - A tint made by ALPHA follows the surface's value, not the rank's, so on Flame's #141414 a
 *    12% gold is a muddy ochre, and five of them stacked read as five different browns - the hue
 *    survives but the card no longer looks like a card.
 *  - The rank colour used as INK is tuned for white paper. On the light themes the worst rank
 *    lands at 2.1-2.2:1 (Advanced violet, Elite gold), and on the dark ones at 4.0:1 (violet
 *    again) - all under the 4.5:1 the app holds every theme to
 *    ([com.grafizum.repio.DarkThemeContrastTest]). So the label that carries the rank is the
 *    least readable text on the row, on nine themes out of nine.
 *
 * The fix is one rule in two halves, and it needs no per-theme table:
 *
 *  - [tint] keeps the rank's HUE, takes the SURFACE's lightness (moved a fixed small step toward
 *    the rank, capped), and caps saturation. So a tinted level box is always a tinted version of
 *    the theme's own card: pale cream on Beige, deep slate on Flame, never a saturated slab.
 *  - [ink] keeps the rank's hue and saturation but walks its lightness toward the far end until
 *    it clears [MIN_INK_CONTRAST] on that surface. Gold stays gold on a dark theme by becoming a
 *    brighter gold, and stays gold on a light one by becoming a deeper gold.
 *
 * Together with [edge] (the same ink, diluted, for borders) that is everything a rank needs to
 * draw: a fill, a label, a rim. The rank's NAME is the third leg - text does not depend on the
 * theme at all - which is why the pill option wins on recognisability.
 *
 * NOT A NEW PALETTE. Every colour here is derived from the rank and the surface it is drawn on,
 * so adding a theme needs nothing from this file, and changing a rank's brand colour moves all
 * nine themes with it.
 */
internal object RankPalette {

    /** How far a tint travels from the surface toward the rank's own lightness, before capping. */
    internal const val TINT_LIGHTNESS_STEP = 0.16f

    /** The share of the rank's saturation a tint keeps, before capping. */
    internal const val TINT_SATURATION_SCALE = 0.45f

    /** A tint never carries more saturation than this, whatever the rank is. */
    internal const val MAX_TINT_SATURATION = 0.34f

    /**
     * A tint never moves more than this in HSL lightness away from its surface.
     *
     * This is the number that keeps a dark theme dark: an uncapped step toward a light rank
     * (gold on Flame) would lift the card toward the text and turn the sheet into a lit panel.
     */
    internal const val MAX_TINT_LIGHTNESS_SHIFT = 0.10f

    /** Ink keeps the rank's saturation up to here, so gold cannot become a neon yellow. */
    internal const val MAX_INK_SATURATION = 0.80f

    /** The body-text floor the rest of the app is held to. */
    internal const val MIN_INK_CONTRAST = 4.5f

    /**
     * Where [ink] stops walking: a hair above the floor, because Compose stores each channel in
     * a 16-bit float, so the colour that comes back out of a [Color] can differ from the one
     * that went in by enough to land a 4.500 on 4.499.
     */
    internal const val INK_TARGET_CONTRAST = 4.6f

    /** How much lightness one ink step moves. At most 50 steps are taken. */
    private const val INK_STEP = 0.02f

    /** The rim is the ink, diluted, so it is visible without drawing a second colour system. */
    private const val EDGE_ALPHA = 0.55f

    /**
     * The fill of a rank-coloured level box on [surface].
     *
     * [strength] scales how far the tint leans off the surface: 1 is a folded rung, ~1.6 an open
     * one, so the open card reads as the same rank with more of it rather than a different colour.
     */
    fun tint(rank: Color, surface: Color, strength: Float = 1f): Color {
        val rankHsl = Hsl.of(rank)
        val surfaceHsl = Hsl.of(surface)
        val shift = (rankHsl.l - surfaceHsl.l) * TINT_LIGHTNESS_STEP * strength
        return Hsl(
            h = rankHsl.h,
            s = (rankHsl.s * TINT_SATURATION_SCALE * strength).coerceIn(0f, MAX_TINT_SATURATION),
            l = (surfaceHsl.l + shift.coerceIn(-MAX_TINT_LIGHTNESS_SHIFT, MAX_TINT_LIGHTNESS_SHIFT))
                .coerceIn(0.04f, 0.96f)
        ).color()
    }

    /**
     * The rank as TEXT on [surface]: the brand hue, lightened on a dark surface or deepened on a
     * light one, until it clears [MIN_INK_CONTRAST].
     *
     * Walking lightness rather than picking a fixed lighter/darker variant is what makes this
     * hold for a surface of ANY value - including the mid-tones a future theme might use, where
     * neither "always lighten" nor "always darken" is right. It starts at the brand colour, so a
     * rank that already passes (Elite gold on charcoal, say) is returned untouched.
     */
    fun ink(rank: Color, surface: Color): Color {
        val base = Hsl.of(rank)
        val saturation = min(base.s, MAX_INK_SATURATION)
        // Which end of the scale is "away from the surface". Derived, so a mid-grey surface gets
        // the same rule instead of a guess.
        val lighten = luminance(surface) < 0.22f
        var lightness = base.l
        var candidate = Hsl(base.h, saturation, lightness).color()
        var steps = 0
        while (contrastRatio(candidate, surface) < INK_TARGET_CONTRAST && steps < 50) {
            lightness = (lightness + if (lighten) INK_STEP else -INK_STEP).coerceIn(0f, 1f)
            candidate = Hsl(base.h, saturation, lightness).color()
            steps++
        }
        return candidate
    }

    /** The rim of a rank-coloured box: the ink, diluted, so the border belongs to the fill. */
    fun edge(rank: Color, surface: Color): Color = ink(rank, surface).copy(alpha = EDGE_ALPHA)

    /** WCAG 2.1 relative luminance. */
    fun luminance(color: Color): Float {
        fun channel(c: Float): Float =
            if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * channel(color.red) +
            0.7152f * channel(color.green) +
            0.0722f * channel(color.blue)
    }

    /** WCAG 2.1 contrast ratio, always >= 1. */
    fun contrastRatio(a: Color, b: Color): Float {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }
}

/**
 * A colour in HSL, the space this rule works in.
 *
 * HSL rather than the sRGB bytes because "same hue, the surface's lightness" is one line here and
 * an interpolation puzzle there. Not public API: it exists so [RankPalette] can state its rule in
 * the units the rule is written in, and so a test can measure the cap it promises.
 */
internal data class Hsl(val h: Float, val s: Float, val l: Float) {

    fun color(): Color {
        val hue = h.mod(360f)
        val chroma = (1f - abs(2f * l - 1f)) * s
        val x = chroma * (1f - abs((hue / 60f).mod(2f) - 1f))
        val m = l - chroma / 2f
        val (r, g, b) = when {
            hue < 60f -> Triple(chroma, x, 0f)
            hue < 120f -> Triple(x, chroma, 0f)
            hue < 180f -> Triple(0f, chroma, x)
            hue < 240f -> Triple(0f, x, chroma)
            hue < 300f -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        return Color(r + m, g + m, b + m, 1f)
    }

    companion object {
        fun of(color: Color): Hsl {
            val hi = max(color.red, max(color.green, color.blue))
            val lo = min(color.red, min(color.green, color.blue))
            val lightness = (hi + lo) / 2f
            val delta = hi - lo
            if (delta == 0f) return Hsl(0f, 0f, lightness)
            // The denominator is zero only at pure black and pure white, where delta is zero too:
            // the mid-grey case is handled by the early return above.
            val denominator = 1f - abs(2f * lightness - 1f)
            if (denominator == 0f) return Hsl(0f, 0f, lightness)
            val hue = when (hi) {
                color.red -> 60f * (((color.green - color.blue) / delta).mod(6f))
                color.green -> 60f * (((color.blue - color.red) / delta) + 2f)
                else -> 60f * (((color.red - color.green) / delta) + 4f)
            }
            return Hsl(hue.mod(360f), delta / denominator, lightness)
        }
    }
}
