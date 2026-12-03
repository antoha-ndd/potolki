package ru.potolki.draw.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiagonalSelectionTest {
    @Test
    fun selectsDiagonalInEitherOrder() {
        val expected = MeasureSelection(MeasureMode.Diagonal, 0, 2)
        assertEquals(expected, diagonalSelection(4, 0, 2))
        assertEquals(expected, diagonalSelection(4, 2, 0))
    }

    @Test
    fun rejectsSidesSameVertexAndInvalidIndices() {
        assertNull(diagonalSelection(4, 0, 1))
        assertNull(diagonalSelection(4, 0, 3))
        assertNull(diagonalSelection(4, 1, 1))
        assertNull(diagonalSelection(4, -1, 2))
        assertNull(diagonalSelection(4, 0, 4))
    }
}
