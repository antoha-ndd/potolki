package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class VertexMovementTest {
    private val contour = DrawingContour(closed = true, vertices = listOf(
        Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 100.0), Vec2(0.0, 100.0),
    ))

    @Test fun anyMeasuredSideLocksAllVertices() {
        val measured = contour.copy(measuredSides = mapOf(1 to 100.0))
        assertTrue(contour.vertices.indices.all { !measured.canMoveVertex(it) })
        assertTrue(contour.vertices.indices.all { contour.canMoveVertex(it) })
    }

    @Test fun measuredAngleAndDiagonalLockTheirVertices() {
        val measured = contour.copy(measuredAngles = mapOf(1 to 90.0), diagonals = listOf(Diagonal(0, 2, 140.0)))
        assertFalse(measured.canMoveVertex(0))
        assertFalse(measured.canMoveVertex(1))
        assertFalse(measured.canMoveVertex(2))
        assertTrue(measured.canMoveVertex(3))
        assertFalse(measured.canMoveVertex(4))
    }
}
