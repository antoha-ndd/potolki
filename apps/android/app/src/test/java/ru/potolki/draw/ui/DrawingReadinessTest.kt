package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class DrawingReadinessTest {
    private val contour = DrawingContour(
        vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)),
        closed = true,
        measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
    )

    @Test
    fun readinessRequiresEnoughConsistentMeasurements() {
        assertNull(drawingMeasurements(contour, emptyList()).readyLabel)
        val diagonal = contour.copy(diagonals = listOf(Diagonal(0, 2, 500.0)))
        assertEquals("Чертёж готов", drawingMeasurements(diagonal, emptyList()).readyLabel)
        val angle = contour.copy(measuredAngles = mapOf(0 to 90.0))
        assertEquals("Чертёж готов", drawingMeasurements(angle, emptyList()).readyLabel)
    }

    @Test
    fun conflictingDiagonalsOrAnglesSuppressReadiness() {
        val diagonal = contour.copy(diagonals = listOf(Diagonal(0, 2, 500.0), Diagonal(1, 3, 600.0)))
        val diagonalResult = drawingMeasurements(diagonal, emptyList())
        assertTrue(diagonalResult.conflict)
        assertNull(diagonalResult.readyLabel)

        val angle = contour.copy(diagonals = listOf(Diagonal(0, 2, 500.0)), measuredAngles = mapOf(0 to 45.0))
        val angleResult = drawingMeasurements(angle, emptyList())
        assertTrue(angleResult.conflict)
        assertNull(angleResult.readyLabel)
    }
}
