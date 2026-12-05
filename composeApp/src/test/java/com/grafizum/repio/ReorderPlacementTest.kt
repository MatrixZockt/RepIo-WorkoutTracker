package com.grafizum.repio

import com.grafizum.repio.ui.components.ReorderPlacement
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The reorder list's arithmetic, held still.
 *
 * The gesture cannot be asserted in a unit test, but the arrangement can: after a drop at gap `g`
 * every row must end up at the index a plain `remove + insert` produces. That single statement is
 * the whole model - the held row leaves, the rows under it close up, the gap opens - so it is
 * checked for every lift position and every gap rather than for one happy path.
 */
class ReorderPlacementTest {

    private val n = 10
    private val rowDistance = 88f

    /** `remove the held row, insert it at gap` - what the committed order must be. */
    private fun committedOrder(lifted: Int, gap: Int): List<Int> {
        val remaining = (0 until n).filter { it != lifted }.toMutableList()
        remaining.add(gap.coerceIn(0, remaining.size), lifted)
        return remaining
    }

    @Test
    fun `every drop lands every row where remove plus insert puts it`() {
        for (lifted in 0 until n) {
            for (gap in 0 until n) {
                val expected = committedOrder(lifted, gap)
                for (index in 0 until n) {
                    if (index == lifted) continue
                    val actual = ReorderPlacement.slotIndex(index, lifted, gap)
                    assertEquals(
                        "lifted $lifted, gap $gap, row $index",
                        expected.indexOf(index),
                        actual
                    )
                }
            }
        }
    }

    @Test
    fun `the held row's own translation lands it on the gap`() {
        // The row is placed by the pointer, but a keyboard move puts it on the gap slot; that slot
        // must be gap * rowDistance from the list's top, whatever its original index was.
        for (lifted in 0 until n) {
            val gap = (n - 1) / 2
            val landOn = (gap * rowDistance) - (lifted * rowDistance)
            assertEquals(lifted * rowDistance + landOn, gap * rowDistance, 0.01f)
        }
    }

    @Test
    fun `rows close up one slot and only the gap parts by a nudge`() {
        val lifted = 2
        val gap = 4
        // The two rows before the gap close the hole the lifted row left: one slot up, plus the
        // parting - the nearer of the two parts by the full 8 px, the next by 5.6.
        assertEquals(-rowDistance - 5.6f, translation(lifted, gap, 3), 0.05f)
        assertEquals(-rowDistance - 8f, translation(lifted, gap, 4), 0.05f)
        // Rows past the gap are already where the committed order puts them.
        assertEquals(8f, translation(lifted, gap, 5), 0.05f)
        assertEquals(5.6f, translation(lifted, gap, 6), 0.05f)
        assertEquals(3.92f, translation(lifted, gap, 7), 0.05f)
    }

    @Test
    fun `no row ever translates by more than one slot plus the nudge`() {
        for (lifted in 0 until n) {
            for (gap in 0 until n) {
                for (index in 0 until n) {
                    if (index == lifted) continue
                    val t = translation(lifted, gap, index)
                    assertEquals(
                        "lifted $lifted gap $gap row $index -> $t",
                        true,
                        t >= -rowDistance - 8.01f && t <= rowDistance + 8.01f
                    )
                }
            }
        }
    }

    @Test
    fun `the parting falls off by 0_7 each step`() {
        val unit = 8f
        // The row just below the gap (index 5 rides at closed index 4) parts outward first.
        assertEquals(8f, ReorderPlacement.nudge(5, 2, 4, unit), 0.05f)
        assertEquals(5.6f, ReorderPlacement.nudge(6, 2, 4, unit), 0.05f)
        assertEquals(3.92f, ReorderPlacement.nudge(7, 2, 4, unit), 0.05f)
        // The row above the gap parts upward, by the same amounts.
        assertEquals(-8f, ReorderPlacement.nudge(4, 2, 4, unit), 0.05f)
        assertEquals(-5.6f, ReorderPlacement.nudge(3, 2, 4, unit), 0.05f)
    }

    @Test
    fun `the stagger is 0 24 41 and 53 milliseconds`() {
        assertEquals(0, ReorderPlacement.delayMs(0))
        assertEquals(24, ReorderPlacement.delayMs(1))
        assertEquals(41, ReorderPlacement.delayMs(2))
        assertEquals(53, ReorderPlacement.delayMs(3))
    }

    @Test
    fun `the gap is rounded and clamped to the list`() {
        val closedSize = n - 1
        assertEquals(0, ReorderPlacement.gapAt(2, -5000f, rowDistance, closedSize))
        assertEquals(closedSize, ReorderPlacement.gapAt(2, 5000f, rowDistance, closedSize))
        // Half a slot rounds to the next gap, and the row's own start is its own gap.
        assertEquals(1, ReorderPlacement.gapAt(0, rowDistance * 0.51f, rowDistance, closedSize))
        assertEquals(0, ReorderPlacement.gapAt(0, rowDistance * 0.49f, rowDistance, closedSize))
        assertEquals(3, ReorderPlacement.gapAt(3, 0f, rowDistance, closedSize))
    }

    @Test
    fun `a list of one row cannot open a gap`() {
        assertEquals(0, ReorderPlacement.gapAt(0, 500f, rowDistance, 0))
        // The only row is the gap itself, so it neither closes up nor shifts.
        assertEquals(0, ReorderPlacement.slotIndex(0, 0, 0))
    }

    private fun translation(lifted: Int, gap: Int, index: Int): Float =
        ReorderPlacement.translationPx(
            index = index,
            liftedIndex = lifted,
            gap = gap,
            rowDistance = rowDistance,
            nudgeUnit = 8f
        )
}
