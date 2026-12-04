package com.grafizum.repio

import com.grafizum.repio.data.ProgressionEngine
import com.grafizum.repio.data.ProgressionEngine.StrengthTier.ADVANCED
import com.grafizum.repio.data.ProgressionEngine.StrengthTier.BEGINNER
import com.grafizum.repio.data.ProgressionEngine.StrengthTier.ELITE
import com.grafizum.repio.data.ProgressionEngine.StrengthTier.INTERMEDIATE
import com.grafizum.repio.data.ProgressionEngine.StrengthTier.NOVICE
import com.grafizum.repio.ui.components.initialTierGroup
import com.grafizum.repio.ui.components.tierGroups
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * THE LEVEL LIST IN TIER SECTIONS (owner, 2026-11-12: "showing all the levels in a vertical
 * row is way too much"). The dialog folds every tier but the current one, so the cut has to be
 * exact: every level in exactly one section, sections in ladder order, and the open section the
 * one that holds the current level.
 */
class TierGroupsTest {

    @Test
    fun consecutiveLevelsOfOneTierFormOneSection() {
        val tiers = listOf(BEGINNER, BEGINNER, NOVICE, NOVICE, NOVICE, INTERMEDIATE, ADVANCED, ELITE, ELITE)
        assertEquals(listOf(0..1, 2..4, 5..5, 6..6, 7..8), tierGroups(tiers))
        assertEquals(1, initialTierGroup(tierGroups(tiers), currentIndex = 3))
        assertEquals("no current level opens the first section", 0, initialTierGroup(tierGroups(tiers), -1))
    }

    @Test
    fun aLadderOutsideTheTierSystemIsOneSection() {
        assertEquals(listOf(0..3), tierGroups(listOf(null, null, null, null)))
        assertEquals(emptyList<IntRange>(), tierGroups(emptyList()))
    }

    @Test
    fun everyRealLadderFoldsToAtMostFiveSectionsCoveringEveryLevel() {
        val offenders = mutableListOf<String>()
        for (entry in com.grafizum.repio.data.ExerciseProgression.ENTRIES.filter { ProgressionEngine.isProgressionReady(it) }) {
            val cap = ProgressionEngine.hardCapLevel(entry)
            val tiers = (1..cap).map { ProgressionEngine.strengthTierAt(entry, it) }
            val groups = tierGroups(tiers)
            if (groups.sumOf { it.count() } != cap) offenders += "${entry.slug}: sections drop levels"
            if (groups.size > 5) offenders += "${entry.slug}: ${groups.size} sections"
            if (groups.zipWithNext().any { (a, b) -> b.first != a.last + 1 }) offenders += "${entry.slug}: gap"
        }
        assertTrue(offenders.take(10).toString(), offenders.isEmpty())
    }
}
