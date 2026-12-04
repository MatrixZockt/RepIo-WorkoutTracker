package com.grafizum.repio

import com.grafizum.repio.ui.components.STRENGTH_TIERS
import com.grafizum.repio.ui.components.strengthTierFor
import com.grafizum.repio.ui.components.LEVEL_JUMP
import com.grafizum.repio.ui.components.stepperTargetLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The exercise editor's level card: BOTH pairs of arrows step whole LEVELS - the outer pair three
 * at a time, the inner pair one - and the stages are picked on the boxes underneath, never with a
 * chevron. The rung's strength category still comes from the site's five bands.
 *
 * Owner, 2026-11-19: *"the double buttons are going to skip each level and the smaller buttons are
 * going to skip each roman number"* -> superseded 2026-11-21: *"the outside arrows need to skip
 * three levels, I'm talking about levels, not stages and the inside arrow should only skip one
 * level, not stage, so that I can have the buttons at the top switch to level and then select
 * stages underneath it"*.
 */
class LevelStepperTest {

    @Test
    fun theOuterArrowsJumpThreeLevels() {
        assertEquals(7, stepperTargetLevel(current = 4, maxLevel = 20, step = LEVEL_JUMP))
        assertEquals(1, stepperTargetLevel(current = 4, maxLevel = 20, step = -LEVEL_JUMP))
    }

    @Test
    fun theInnerArrowsMoveExactlyOneLevel() {
        assertEquals(5, stepperTargetLevel(current = 4, maxLevel = 20, step = 1))
        assertEquals(3, stepperTargetLevel(current = 4, maxLevel = 20, step = -1))
    }

    @Test
    fun aThreeLevelJumpNeverPassesEitherEndOfTheLadder() {
        assertEquals(1, stepperTargetLevel(current = 1, maxLevel = 12, step = -LEVEL_JUMP))
        assertEquals(12, stepperTargetLevel(current = 12, maxLevel = 12, step = LEVEL_JUMP))
        // Two rungs from the top, a three-rung jump lands ON the top rather than past it.
        assertEquals(12, stepperTargetLevel(current = 10, maxLevel = 12, step = LEVEL_JUMP))
        assertEquals(1, stepperTargetLevel(current = 1, maxLevel = 12, step = -1))
        assertEquals(12, stepperTargetLevel(current = 12, maxLevel = 12, step = 1))
    }

    @Test
    fun anUnknownCeilingLeavesTheLevelWhereItIs() {
        assertEquals(7, stepperTargetLevel(current = 7, maxLevel = 0, step = 1))
    }

    @Test
    fun theStrengthCategoryRisesInFiveEqualBands() {
        // The site's strip: five spans of 20%, lowest first.
        assertEquals(5, STRENGTH_TIERS.size)
        assertEquals("strength_tier_beginner", strengthTierFor(level = 1, maxLevel = 41).labelKey)
        // Equal bands of a 41-rung ladder: 1..8, 9..16, 17..24, 25..32, 33..41.
        assertEquals("strength_tier_beginner", strengthTierFor(level = 8, maxLevel = 41).labelKey)
        assertEquals("strength_tier_novice", strengthTierFor(level = 9, maxLevel = 41).labelKey)
        assertEquals("strength_tier_intermediate", strengthTierFor(level = 17, maxLevel = 41).labelKey)
        assertEquals("strength_tier_advanced", strengthTierFor(level = 25, maxLevel = 41).labelKey)
        assertEquals("strength_tier_elite", strengthTierFor(level = 41, maxLevel = 41).labelKey)
    }

    @Test
    fun everyCategoryKeepsItsOwnColour() {
        val colours = STRENGTH_TIERS.map { it.color.value }
        assertEquals("two categories share a colour", colours.size, colours.toSet().size)
    }

    @Test
    fun aOneRungLadderIsBeginnerRatherThanADivisionByZero() {
        assertEquals("strength_tier_beginner", strengthTierFor(level = 4, maxLevel = 1).labelKey)
        assertTrue(strengthTierFor(level = 4, maxLevel = 0).index == 0)
    }
}
