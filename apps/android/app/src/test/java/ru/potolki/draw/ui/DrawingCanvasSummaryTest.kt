package ru.potolki.draw.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class DrawingCanvasSummaryTest {
    private val contour = DrawingContour(
        vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)),
        closed = true,
        measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
    )

    @Test
    fun showsResultsOnlyForAReadyDrawing() {
        val draft = drawingMeasurements(contour, emptyList())
        assertNull(draft.areaLabel)
        assertNull(draft.perimeterLabel)
        val ready = drawingMeasurements(contour.copy(diagonals = listOf(Diagonal(0, 2, 500.0))), emptyList())
        assertEquals("12 м²", ready.areaLabel)
        assertEquals("14 м", ready.perimeterLabel)
    }

    @Test
    fun hidesResultsForConflictingMeasurements() {
        val conflicting = contour.copy(diagonals = listOf(Diagonal(0, 2, 500.0), Diagonal(1, 3, 600.0)))
        val result = drawingMeasurements(conflicting, emptyList())
        assertNull(result.areaLabel)
        assertNull(result.perimeterLabel)
    }
}
