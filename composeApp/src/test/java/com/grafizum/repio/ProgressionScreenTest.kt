package com.grafizum.repio

import com.grafizum.repio.ui.screens.ProgressionChoiceMode
import com.grafizum.repio.ui.screens.progressionChoiceMode
import com.grafizum.repio.ui.screens.wheelCentredIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The full-screen progression's two decisions, held as pure rules.
 *
 * How many progressions there are decides whether there is a wheel at all, and
 * which row the wheel reports as chosen is arithmetic on the list's own scroll
 * position - the place this screen can silently start lying by naming one offer
 * while the band shows another.
 */
class ProgressionScreenTest {

    @Test
    fun oneProgressionHasNoWheel() {
        assertEquals(ProgressionChoiceMode.NONE, progressionChoiceMode(0))
        assertEquals(ProgressionChoiceMode.NONE, progressionChoiceMode(1))
    }

    @Test
    fun severalProgressionsGetTheWheel() {
        assertEquals(ProgressionChoiceMode.WHEEL, progressionChoiceMode(2))
        assertEquals(ProgressionChoiceMode.WHEEL, progressionChoiceMode(4))
    }

    /** A row is in the band once more than half of it has passed the band's top edge. */
    @Test
    fun theRowInTheBandIsTheChosenOne() {
        val row = 54f
        assertEquals(1, wheelCentredIndex(firstIndex = 1, firstOffsetPx = 0f, rowHeightPx = row, lastIndex = 3))
        assertEquals(1, wheelCentredIndex(firstIndex = 1, firstOffsetPx = 26f, rowHeightPx = row, lastIndex = 3))
        assertEquals(2, wheelCentredIndex(firstIndex = 1, firstOffsetPx = 28f, rowHeightPx = row, lastIndex = 3))
        assertEquals(2, wheelCentredIndex(firstIndex = 1, firstOffsetPx = 54f, rowHeightPx = row, lastIndex = 3))
    }

    /** The first and last rows are reachable, because the band's padding lets them be. */
    @Test
    fun theEndsAreClamped() {
        assertEquals(0, wheelCentredIndex(firstIndex = 0, firstOffsetPx = 0f, rowHeightPx = 54f, lastIndex = 3))
        assertEquals(3, wheelCentredIndex(firstIndex = 3, firstOffsetPx = 54f, rowHeightPx = 54f, lastIndex = 3))
        assertEquals(0, wheelCentredIndex(firstIndex = 0, firstOffsetPx = 0f, rowHeightPx = 54f, lastIndex = 0))
    }
}
