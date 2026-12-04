package com.grafizum.repio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grafizum.repio.data.ProgressionEngine.StrengthTier
import com.grafizum.repio.util.getString

/**
 * THE STRENGTH TIER COLOURS of the level lists (owner, 2026-11-11: "small colored
 * borders of each level depending on strengthlevel.com ... so that each level
 * section or group can be split up into the categories").
 *
 * The tier itself is the engine's ([com.grafizum.repio.data.ProgressionEngine.strengthTierAt]);
 * this file only decides how a tier looks, so the level-details sheet and the
 * exercise editor cannot draw the same level in two colours.
 *
 * The five hues are fixed rather than themed: they are a CATEGORY scale, and a
 * category has to read the same on every theme, light or dark. They run from a
 * neutral slate (just started) through green, blue and violet to gold (the top
 * 5 %), mid-tone so each one holds against both a light and a dark card.
 */
fun strengthTierColor(tier: StrengthTier): Color = when (tier) {
    StrengthTier.BEGINNER -> Color(0xFF8A97A6)
    StrengthTier.NOVICE -> Color(0xFF3FA36B)
    StrengthTier.INTERMEDIATE -> Color(0xFF3B82D6)
    StrengthTier.ADVANCED -> Color(0xFF8E5BD0)
    StrengthTier.ELITE -> Color(0xFFD4A21A)
}

/** The string key naming [tier]. */
fun strengthTierLabelKey(tier: StrengthTier): String = "strength_tier_${tier.name.lowercase()}"

/**
 * The small heading that opens a tier's group of levels: a dot in the tier's colour
 * and its name. Drawn above the FIRST level of each tier, so the list reads as five
 * labelled sections rather than five colours to decode.
 */
@Composable
fun StrengthTierHeader(tier: StrengthTier, modifier: Modifier = Modifier) {
    val color = strengthTierColor(tier)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp, start = 2.dp)
            .testTag("strength_tier_header_${tier.name.lowercase()}")
    ) {
        Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = getString(strengthTierLabelKey(tier)),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = color
        )
    }
}

/** Where a tier heading belongs: above the first row, and wherever the tier changes. */
fun startsTierGroup(tiers: List<StrengthTier?>, index: Int): Boolean {
    val tier = tiers.getOrNull(index) ?: return false
    return index == 0 || tiers.getOrNull(index - 1) != tier
}

/**
 * THE LEVEL LIST IN SECTIONS (owner, 2026-11-12: "showing all the levels in a vertical row is
 * way too much"). The ladder is cut into runs of consecutive levels that share a strength
 * tier, and the list opens ONE run at a time - the one holding the current level - with every
 * other tier folded to a one-line header. A 58-rung bench is five headers and one tier's rows.
 *
 * Returns index ranges into [tiers]. A row with no tier forms its own run, so a ladder outside
 * the tier system is one run that the caller draws without a header. Pure, so the cut is
 * testable without a composition.
 */
fun tierGroups(tiers: List<StrengthTier?>): List<IntRange> {
    if (tiers.isEmpty()) return emptyList()
    val groups = mutableListOf<IntRange>()
    var start = 0
    for (i in 1..tiers.size) {
        if (i == tiers.size || tiers[i] != tiers[start]) {
            groups += start until i
            start = i
        }
    }
    return groups
}

/** The run [tierGroups] opens first: the one holding [currentIndex], else the first. */
fun initialTierGroup(groups: List<IntRange>, currentIndex: Int): Int =
    groups.indexOfFirst { currentIndex in it }.coerceAtLeast(0)

/**
 * A folded (or open) tier section: the tier's dot and name, the levels it spans, what those
 * levels ask for from first to last, and a chevron. The whole row is the tap target.
 */
@Composable
fun StrengthTierSectionHeader(
    tier: StrengthTier,
    firstLevel: Int,
    lastLevel: Int,
    valueSpan: String,
    open: Boolean,
    containsCurrent: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = strengthTierColor(tier)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (open) color.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(if (containsCurrent) 1.5.dp else 1.dp, color.copy(alpha = if (open) 0.9f else 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onToggle)
            .testTag("strength_tier_section_${tier.name.lowercase()}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = getString(strengthTierLabelKey(tier)),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = color
                )
                Text(
                    text = buildString {
                        append(
                            if (firstLevel == lastLevel) getString("adjust_levels_n", firstLevel)
                            else getString("level_tier_range", firstLevel, lastLevel)
                        )
                        if (valueSpan.isNotBlank()) append(" · ").append(valueSpan)
                        if (containsCurrent) append(" · ").append(getString("level_details_current"))
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * A level's small mark - "progression" or "max" - drawn the same way in the Levels sheet, the
 * edit-exercise list and the guide (owner, 2026-11-12: the progression label "the same as it
 * shows Max"). One shape so the two marks read as one family.
 */
@Composable
fun LevelMarkChip(textKey: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Text(
            text = getString(textKey),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
        )
    }
}
