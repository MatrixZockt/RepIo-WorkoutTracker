package com.grafizum.repio

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The full-screen progression's geometry, held to the owner's rulings.
 *
 * He rejected the first two versions by eye: a 2 dp frame everywhere, stars and
 * chips. What he kept is the boxed finished exercise (a 1 dp rim, nothing more)
 * and rows that are a whisper of a box with the chosen one washed and rimmed in
 * the accent. The hand-off is stated by one arrow floating in the gap - never a
 * ruled line that joins the two boxes - plus the caption and the subtitle.
 *
 * ON 2026-12-02 HE RULED OUT GREY: the rim, the card and the wheel rows are all
 * mixed from the accent now, and `outlineVariant` - the neutral rung that made the
 * finished box read as a disabled field - is barred from this file outright.
 *
 * The drawing is private and the project has no ui-test on the classpath, so the
 * rules are checked against the source the way the old popup's guard was.
 */
class ProgressionConnectorGuardTest {

    private val code = File("src/main/java/com/grafizum/repio/ui/screens/ProgressionFullScreen.kt")
        .readText()
        .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
        .replace(Regex("//[^\\n]*"), "")

    @Test
    fun theArrowFloatsBetweenTheSteps() {
        val arrow = code.substringAfter("private fun FloatingArrow(")
            .substringBefore("private fun arrowMotionEnabled")
        assertTrue("bigger than the 16 dp one on the card", arrow.contains("size(ARROW_SIZE)"))
        assertFalse(
            "no fill and no ring behind it (owner, 2026-11-20: \"the arrow to not have a background color or border\")",
            arrow.contains(".background(") || arrow.contains(".border(") || arrow.contains("CircleShape"),
        )
        assertTrue(
            "a stock vector glyph, not a hand-made path (owner, 2026-11-20: \"professionally drawn\")",
            arrow.contains("Icons.Default.ArrowDownward"),
        )
        assertFalse(
            "no hand-drawn shaft: the bend read as sketchy",
            arrow.contains("quadraticBezierTo") || arrow.contains("Canvas("),
        )
        assertFalse(
            "no ruled line joins the two blocks",
            code.contains("private fun Link(") ||
                code.contains("private fun Divider(") ||
                code.contains("VerticalDivider"),
        )
    }

    @Test
    fun theArrowBouncesInPlace() {
        val arrow = code.substringAfter("private fun FloatingArrow(")
            .substringBefore("private fun arrowMotionEnabled")
        assertTrue(
            "it moves on the spot, not across the gap",
            arrow.contains("translationY = -bounce * ARROW_LIFT.toPx()"),
        )
        assertTrue(
            "up and back down are both eased, so it never snaps between the two ends",
            arrow.contains("using ARROW_EASE") && arrow.contains("0f at ARROW_LOOP_MS - ARROW_REST_MS using ARROW_EASE"),
        )
        assertTrue(
            "and every loop ends where it started",
            arrow.contains("0f at ARROW_LOOP_MS"),
        )
    }

    @Test
    fun theFinishedExerciseIsTheOneBox() {
        assertTrue(
            "the finished exercise keeps a single 1 dp rim, drawn in the accent",
            code.contains("BorderStroke(1.dp, colors.primary.copy(alpha = 0.22f))"),
        )
        assertFalse("and no 2 dp frame anywhere", code.contains("CARD_STROKE"))
        assertFalse(
            "NOTHING GREY (owner, 2026-12-02): no neutral rung in this file - the box, the card " +
                "and the rows take the accent's wash instead of `outlineVariant`",
            code.contains("outlineVariant"),
        )
    }

    @Test
    fun theRowsAreWashedAndRimmedInTheAccent() {
        assertTrue(
            "every row carries a whisper of the accent, never a black wash that greys over paper",
            code.contains("accent.copy(alpha = 0.03f)"),
        )
        assertTrue(
            "the chosen row is tinted more deeply",
            code.contains("accent.copy(alpha = 0.12f)"),
        )
        assertTrue(
            "and rimmed, so the pick and the rest are told apart by more than a fade",
            code.contains("if (centred) 1.dp else 0.6.dp"),
        )
        assertFalse(
            "the flush underline is gone: clipped by the row's corners it read as a stray rule",
            code.contains("size = Size(size.width, thickness)"),
        )
    }

    @Test
    fun theChipsTheStarsAndTheStripAreGone() {
        assertFalse("the star is gone", code.contains("★"))
        assertFalse("the muscle chips are gone", code.contains("MuscleChip"))
        assertFalse("the three-column strip is gone", code.contains("StatColumn"))
    }

    @Test
    fun theRankIsDrawnInItsOwnColour() {
        assertTrue(
            "a rank is a category, so it carries the tier colour, not the accent",
            code.contains("strengthTierColor(tier)"),
        )
    }
}
