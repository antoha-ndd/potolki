package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2

class ContourFormAfterMeasurementsTest {
    @Test fun changingWallArcPreservesSubsequentMeasurements() {
        val base = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0), closed = true, fixedGeometry = true)
        val original = DrawingHistory(DrawingDocument(base = base))
        val creator = FormEditing(original, base, true, emptyList())
        val created = creator.apply(creator.initial(FormKind.Arc, edge = 0).copy(first = "5"))
        val arc = created.document.base!!
        val corner = arc.vertices.lastIndex
        val measured = arc.copy(
            measuredAngles = mapOf(corner to 89.5),
            measuredSides = arc.measuredSides + (corner to 80.5),
            diagonals = listOf(Diagonal(0, corner - 1, 128.0)),
            fixedGeometry = false,
        )
        val history = created.edit(created.document.copy(base = measured))
        val visible = arc.vertices.map { it + Vec2(5.0, 4.0) }
        val (editor, input) = requireNotNull(existingContourLineEditor(history, false, emptyList(), visible[8], 0.1, visible))
        assertEquals(FormKind.Arc, input.kind)
        assertEquals("5", input.first)
        val updated = editor.apply(input.copy(first = "7"))
        val contour = updated.document.base!!
        assertEquals(7.0, contour.vertices[8].y, 0.01)
        assertEquals(measured.id, contour.id)
        assertEquals(mapOf(corner to 89.5), contour.measuredAngles)
        assertEquals(80.5, contour.measuredSides[corner]!!, 1e-8)
        assertEquals(measured.diagonals, contour.diagonals)
        assertFalse(contour.fixedGeometry)
        assertEquals(history.document, updated.undo().document)
    }

    @Test fun roundingCanBeOpenedAfterSettingAnAngleElsewhere() {
        val base = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0), closed = true, fixedGeometry = true)
        val creator = FormEditing(DrawingHistory(DrawingDocument(base = base)), base, true, emptyList())
        val created = creator.apply(creator.initial(FormKind.Round, vertex = 0).copy(first = "10"))
        val round = created.document.base!!
        val opposite = round.vertices.indexOf(base.vertices[2])
        val measured = created.edit(created.document.copy(base = round.copy(measuredAngles = mapOf(opposite to 89.5))))
        val (editor, input) = requireNotNull(existingContourLineEditor(measured, true, emptyList(), round.vertices[6], 0.1))
        val adjusted = editor.apply(input.copy(first = "12")).document.base!!
        assertEquals(89.5, adjusted.measuredAngles[adjusted.vertices.indexOf(base.vertices[2])]!!, 1e-8)
    }
}
