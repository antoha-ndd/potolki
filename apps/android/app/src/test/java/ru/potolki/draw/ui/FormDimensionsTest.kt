package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2
import kotlin.math.PI
import kotlin.math.sqrt

class FormDimensionsTest {
    @Test fun decimalFieldsAcceptOneFractionalDigit() {
        for (value in listOf("", "12,", "12,3", "-0.5")) assertTrue(value, acceptsTenths(value))
        for (value in listOf("12,34", "5.1.2", "1e2")) assertFalse(value, acceptsTenths(value))
        assertEquals("12.4", 12.35.fieldText())
    }

    @Test fun roundingShowsTrueArcDimensionsAndKeepsUnchangedAngleMeasurements() {
        val original = DrawingContour(
            vertices = DrawingForms.rectangle(400.0, 300.0), closed = true, fixedGeometry = true,
            measuredAngles = (0..3).associateWith { 90.0 },
        )
        val history = DrawingHistory(DrawingDocument(base = original))
        val edit = FormEditing(history, original, true, emptyList())
        val result = edit.apply(edit.newInput(FormKind.Round).withStartVertex(0).copy(first = "20,5"))
        val contour = result.document.base!!
        val dimension = curveDimensions(contour).single()
        assertEquals(20.5, dimension.radiusCm!!, 1e-8)
        assertEquals(20.5 * PI / 2, dimension.lengthCm, 1e-8)
        assertEquals(3, contour.measuredAngles.size)
        assertTrue(contour.measuredAngles.keys.all(contour::isCorner))
        assertEquals(original.measuredAngles, result.undo().document.base!!.measuredAngles)
    }

    @Test fun storedArcDimensionsSurviveAdjustedWallEndpoints() {
        val original = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true)
        val edit = FormEditing(DrawingHistory(DrawingDocument(base = original)), original, true, emptyList())
        val result = edit.apply(edit.newInput(FormKind.Round).withStartVertex(0).copy(first = "20")).document
        val rounded = result.base!!
        val arc = rounded.curves.single()
        val shifted = rounded.copy(id = "after-chamfer", vertices = rounded.vertices.mapIndexed { index, point ->
            if (index == arc.to) point.copy(y = point.y + 1.0) else point
        })
        val fromStored = curveDimensions(shifted, rounded).single()
        assertEquals(20.0, fromStored.radiusCm!!, 1e-8)
        assertEquals(10 * PI, fromStored.lengthCm, 1e-8)
        val recovered = curveDimensions(shifted, recorded = result.formHistory).single()
        assertEquals(20.0, recovered.radiusCm!!, 1e-8)
        assertEquals(10 * PI, recovered.lengthCm, 1e-8)

        val unrelated = shifted.copy(vertices = shifted.vertices.map { it.copy(x = it.x + 100.0) })
        assertNull(curveDimensions(unrelated, recorded = result.formHistory).single().radiusCm)
    }

    @Test fun arcLengthUsesTheSweepEvenWithOnlyThreeSamples() {
        val diagonal = 10 / sqrt(2.0)
        val contour = DrawingContour(
            vertices = listOf(Vec2(10.0, 0.0), Vec2(diagonal, diagonal), Vec2(0.0, 10.0), Vec2(0.0, 0.0)),
            closed = true,
            curvedEdges = setOf(0, 1),
        )
        val arc = curveDimensions(contour).single()
        assertEquals(10.0, arc.radiusCm!!, 1e-8)
        assertEquals(5 * PI, arc.lengthCm, 1e-8)
    }
}
