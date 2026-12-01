package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2

class GuidedConstructionTest {
    private val rectangle = DrawingForms.rectangle(400.0, 300.0)
    private val measured = DrawingContour(
        vertices = rectangle,
        closed = true,
        measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
        diagonals = listOf(Diagonal(0, 2, 500.0)),
    )

    @Test fun `back restores the preceding triangle before changes to the current triangle`() {
        val first = GuidedConstruction(rectangle).alternate()
        val last = first.advance().alternate()
        assertTrue(last.canGoBack)
        assertEquals(first, last.back())
        assertNull(first.back())
    }

    @Test fun `confirmed geometry must match dimensions and retain openings`() {
        val guide = GuidedConstruction(rectangle).advance()
        assertNull(guide.completionProblem(measured, emptyList()))
        assertNotNull(guide.completionProblem(measured.copy(diagonals = listOf(Diagonal(0, 2, 20.0))), emptyList()))
        val opening = DrawingForms.rectangle(10.0, 10.0).map { it + Vec2(30.0, 30.0) }
        assertNull(guide.completionProblem(measured, listOf(opening)))
        assertNotNull(GuidedConstruction(rectangle).alternate().advance().completionProblem(measured, listOf(opening)))
    }
}
