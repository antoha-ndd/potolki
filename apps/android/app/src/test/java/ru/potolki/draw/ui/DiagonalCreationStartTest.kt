package ru.potolki.draw.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiagonalCreationStartTest {
    @Test
    fun requiresASelectedCornerOnAClosedStraightContour() {
        val angle = MeasureSelection(MeasureMode.Angle, 2)
        assertEquals(2, diagonalCreationStart(angle, true, 5, false, false, false))
        assertNull(diagonalCreationStart(null, true, 5, false, false, false))
        assertNull(diagonalCreationStart(MeasureSelection(MeasureMode.Side, 2), true, 5, false, false, false))
        assertNull(diagonalCreationStart(angle, false, 5, false, false, false))
        assertNull(diagonalCreationStart(angle, true, 3, false, false, false))
        assertNull(diagonalCreationStart(angle, true, 5, true, false, false))
        assertNull(diagonalCreationStart(angle, true, 5, false, true, false))
        assertNull(diagonalCreationStart(angle, true, 5, false, false, true))
    }
}
