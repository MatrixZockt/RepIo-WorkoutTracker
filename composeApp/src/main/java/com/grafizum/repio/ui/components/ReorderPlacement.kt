package com.grafizum.repio.ui.components

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The arithmetic behind [ReorderableList]'s lift, kept pure so it can be tested without a device.
 *
 * The model: the held row leaves the arrangement, so every row under it moves up one slot. The gap
 * is the index the row would be inserted at in that shorter list. Rows at or past the gap move down
 * a slot again, which is what opens the space, and each row beside the gap parts from it by
 * `8 px × 0.7ⁿ`, where n counts the steps outward - nearest pair first, each further pair less.
 */
internal object ReorderPlacement {

    /** A row's place once the held row has left. */
    fun closedIndex(index: Int, liftedIndex: Int): Int =
        if (liftedIndex >= 0 && index > liftedIndex) index - 1 else index

    /** The slot the row takes if the held row is dropped at [gap]. */
    fun slotIndex(index: Int, liftedIndex: Int, gap: Int): Int {
        // The held row is the gap: it is not closed up and then shifted, it is placed at the gap.
        if (index == liftedIndex) return gap
        val closed = closedIndex(index, liftedIndex)
        return if (liftedIndex >= 0 && closed >= gap) closed + 1 else closed
    }

    /** How many rows sit between this row and the gap. 0 is the pair right beside it. */
    fun stepsFromGap(index: Int, liftedIndex: Int, gap: Int): Int {
        val closed = closedIndex(index, liftedIndex)
        return if (closed < gap) gap - 1 - closed else closed - gap
    }

    /** The parting from the gap: 8 px for the nearest pair, then 5.6, 3.9, ... */
    fun nudge(index: Int, liftedIndex: Int, gap: Int, unit: Float): Float {
        if (liftedIndex < 0) return 0f
        val closed = closedIndex(index, liftedIndex)
        val steps = stepsFromGap(index, liftedIndex, gap)
        val sign = if (closed < gap) -1f else 1f
        return sign * unit * 0.7f.pow(steps.coerceIn(0, 12))
    }

    /**
     * The row's translation, in pixels, from the slot it is laid out in: the slot change plus the
     * nudge. The held row is not placed by this - the pointer places it.
     */
    fun translationPx(
        index: Int,
        liftedIndex: Int,
        gap: Int,
        rowDistance: Float,
        nudgeUnit: Float
    ): Float {
        if (liftedIndex < 0 || liftedIndex == index) return 0f
        return (slotIndex(index, liftedIndex, gap) * rowDistance) -
            (index * rowDistance) +
            nudge(index, liftedIndex, gap, nudgeUnit)
    }

    /**
     * The gap under the pointer: the held row's start plus its travel, divided by the row distance,
     * rounded and clamped. [closedSize] is the list without the held row, so the last legal gap is
     * its size - the row can always go back to the end.
     */
    fun gapAt(
        liftedIndex: Int,
        translationPx: Float,
        rowDistance: Float,
        closedSize: Int
    ): Int {
        if (rowDistance <= 0f) return 0
        val raw = (liftedIndex * rowDistance + translationPx) / rowDistance
        return raw.roundToInt().coerceIn(0, closedSize.coerceAtLeast(0))
    }

    /** `24 ms × (1 − 0.7ⁿ) / 0.3`, only ever applied to a row at rest. */
    fun delayMs(steps: Int): Int =
        (24f * (1f - 0.7f.pow(steps.coerceIn(0, 12))) / 0.3f).roundToInt()
}
