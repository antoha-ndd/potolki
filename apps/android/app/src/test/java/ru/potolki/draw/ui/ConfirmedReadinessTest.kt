package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingLibrary
import ru.potolki.draw.document.DrawingLibraryJson
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2

class ConfirmedReadinessTest {
    private val base = DrawingContour(
        vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)),
        closed = true,
        measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0, 3 to 300.0),
        diagonals = listOf(Diagonal(0, 2, 500.0)),
    )

    @Test fun calculatedSidesRequireConfirmationEvenWhenShapeIsFixed() {
        val result = drawingMeasurements(base.copy(fixedGeometry = true, unconfirmedSides = setOf(1)), emptyList())
        assertNull(result.readyLabel)
        assertFalse(result.confirmedReady)
        assertEquals(listOf(1), result.unconfirmedSideIndices)
    }

    @Test fun allSidesAndIndependentMeasurementsAreRequired() {
        assertNull(drawingMeasurements(base.copy(measuredSides = base.measuredSides - 1), emptyList()).readyLabel)
        assertNull(drawingMeasurements(base.copy(diagonals = emptyList()), emptyList()).readyLabel)
        assertEquals("Чертёж готов", drawingMeasurements(base, emptyList()).readyLabel)
        val unchecked = DrawingDocument(base = base.copy(fixedGeometry = true, measuredSides = emptyMap()))
        assertEquals("Черновик", OrderMeasurements(listOf(unchecked), requireConfirmed = true).areaLabel)
    }

    @Test fun templateCalculatedSidesAndAnglesAreNotConfirmed() {
        val rectangle = buildDrawingTemplate(DrawingTemplateKind.Rectangle, "400", "300")
        val result = drawingMeasurements(rectangle, emptyList())
        assertNull(result.readyLabel)
        assertEquals(listOf(2, 3), result.unconfirmedSideIndices)
        assertEquals(setOf(0, 1, 2, 3), rectangle.unconfirmedAngles)
    }

    @Test fun generatedRoundContourKeepsIndependentCurveConstraints() {
        val circle = buildDrawingTemplate(DrawingTemplateKind.Circle, "200", "")
        val constraints = curveShapeConstraints(circle)
        assertTrue(constraints.isNotEmpty())
        assertEquals("Чертёж готов", drawingMeasurements(circle, emptyList()).readyLabel)
        assertEquals("Чертёж готов", drawingMeasurements(circle.copy(fixedGeometry = false), emptyList()).readyLabel)
    }

    @Test fun unconfirmedMarkersSurviveReopeningAndOldDrawingsRemainReadable() {
        val saved = DrawingDocument(base = base.copy(unconfirmedSides = setOf(1), unconfirmedAngles = setOf(2)))
        val restored = DrawingLibraryJson.decode(DrawingLibraryJson.encode(DrawingLibrary(listOf(saved)))).current
        assertEquals(setOf(1), restored.base!!.unconfirmedSides)
        assertEquals(setOf(2), restored.base!!.unconfirmedAngles)
        assertNull(drawingMeasurements(restored.base, restored.contours).readyLabel)
        assertEquals("Чертёж готов", drawingMeasurements(base, emptyList()).readyLabel)
    }

    @Test fun newlyCalculatedSidesRemainUnconfirmedAfterAddingAForm() {
        val history = DrawingHistory(DrawingDocument(base = base))
        val editing = FormEditing(history, base, true, emptyList())
        val modified = editing.apply(editing.initial(FormKind.Chamfer, vertex = 0)).document.base!!
        assertTrue(modified.unconfirmedSides.isNotEmpty())
        assertTrue(modified.unconfirmedSides.all { it in modified.measuredSides })
        assertNull(drawingMeasurements(modified, emptyList()).readyLabel)
    }
}
