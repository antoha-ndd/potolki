package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class DrawingMeasurementsTest {
    private val sketch = DrawingContour(
        vertices = listOf(Vec2(0.0, 0.0), Vec2(500.0, 0.0), Vec2(500.0, 600.0), Vec2(0.0, 600.0)),
        closed = true,
    )
    private val measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0)

    @Test
    fun readySummaryUsesMeasuredGeometryAndIncludesCutouts() {
        val ceiling = DrawingDocument(
            base = sketch.copy(measuredSides = measuredSides, diagonals = listOf(Diagonal(0, 2, 500.0))),
        )
        val measured = drawingMeasurements(ceiling.base, ceiling.contours)
        assertTrue(measured.ready)
        assertEquals(120_000.0, measured.areaCm2!!, 0.5)
        assertEquals(1_400.0, measured.perimeterCm, 0.01)

        val hole = DrawingContour(
            vertices = listOf(Vec2(50.0, 50.0), Vec2(100.0, 50.0), Vec2(100.0, 100.0), Vec2(50.0, 100.0)),
            closed = true,
            isCutout = true,
        )
        val withCutout = drawingMeasurements(ceiling.base, listOf(hole))
        assertTrue(withCutout.ready)
        assertEquals(117_500.0, withCutout.areaCm2!!, 0.5)
        assertEquals(1_600.0, withCutout.perimeterCm, 0.01)
    }

    @Test
    fun unfinishedContourSuggestsOnlyMissingMeasurements() {
        val partial = sketch.copy(measuredSides = measuredSides - 1)
        val lastSide = MeasureSelection(MeasureMode.Side, 3)
        assertEquals(MeasureSelection(MeasureMode.Side, 1), nextUnmeasured(partial, lastSide))
        assertEquals(MeasureSelection(MeasureMode.Side, 1), drawingMeasurements(partial, emptyList()).suggestion)

        val fourSides = sketch.copy(measuredSides = measuredSides)
        assertNull(nextUnmeasured(fourSides, lastSide))
        val draft = drawingMeasurements(fourSides, emptyList())
        assertFalse(draft.ready)
        assertEquals(MeasureSelection(MeasureMode.Diagonal, 0, 2), draft.suggestion)

        val finished = drawingMeasurements(fourSides.copy(diagonals = listOf(Diagonal(0, 2, 500.0))), emptyList())
        assertTrue(finished.ready)
        assertNull(finished.suggestion)
    }

    @Test
    fun conflictAndOpenSketchAreNotReadyButFixedTemplateIs() {
        val conflicting = sketch.copy(
            measuredSides = measuredSides,
            diagonals = listOf(Diagonal(0, 2, 100.0), Diagonal(1, 3, 100.0)),
        )
        val result = drawingMeasurements(conflicting, emptyList())
        assertTrue(result.conflict)
        assertFalse(result.ready)
        assertNull(result.suggestion)
        assertFalse(drawingMeasurements(sketch.copy(closed = false), emptyList()).ready)
        assertTrue(drawingMeasurements(sketch.copy(fixedGeometry = true), emptyList()).ready)
    }

    @Test
    fun orderTotalIncludesOnlyReadyCeilings() {
        val ready = DrawingDocument(
            base = sketch.copy(measuredSides = measuredSides, diagonals = listOf(Diagonal(0, 2, 500.0))),
        )
        val draft = DrawingDocument(base = sketch.copy(measuredSides = measuredSides))
        val total = OrderMeasurements(listOf(ready, draft))

        assertEquals(12.0, total.areaM2!!, 0.0001)
        assertEquals("Готовые · 12 м²", total.areaLabel)
        assertEquals("Черновик", OrderMeasurements(listOf(draft)).areaLabel)
    }
}
