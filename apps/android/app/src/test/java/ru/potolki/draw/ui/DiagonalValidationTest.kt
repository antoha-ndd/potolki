package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class DiagonalValidationTest {
    private val contour = DrawingContour(closed = true, vertices = listOf(
        Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0),
    ), measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0))

    @Test fun acceptsPossibleDiagonalAndRejectsImpossibleOne() {
        assertNull(diagonalMeasurementProblem(contour, emptyList(), 0, 2, 500.0))
        assertNotNull(diagonalMeasurementProblem(contour, emptyList(), 0, 2, 900.0))
        assertNotNull(diagonalMeasurementProblem(contour, emptyList(), 0, 2, 10.0))
    }

    @Test fun replacementUsesNewValueAndPreservesPreviousOnFailure() {
        val measured = contour.copy(diagonals = listOf(Diagonal(0, 2, 500.0)))
        assertNotNull(diagonalMeasurementProblem(measured, emptyList(), 0, 2, 900.0))
        assertEquals(500.0, measured.diagonals.single().lengthCm, 0.0)
        assertNull(diagonalMeasurementProblem(measured, emptyList(), 0, 2, 500.0))
    }
}
