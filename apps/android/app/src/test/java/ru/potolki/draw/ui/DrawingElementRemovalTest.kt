package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2

class DrawingElementRemovalTest {
    private val rectangle = DrawingContour(
        vertices = DrawingForms.rectangle(400.0, 300.0), closed = true, fixedGeometry = true)

    @Test fun removingVertexJoinsNeighboursAndKeepsOnlySurvivingMeasures() {
        val points = rectangle.vertices + Vec2(0.0, 150.0)
        val base = rectangle.copy(vertices = points, measuredSides = mapOf(0 to 400.0, 2 to 400.0, 3 to 150.0),
            measuredAngles = mapOf(0 to 90.0, 1 to 90.0, 3 to 90.0, 4 to 180.0),
            diagonals = listOf(Diagonal(0, 2, 500.0), Diagonal(1, 4, 420.0)))
        val document = DrawingDocument(base = base)
        val result = removeDrawingVertex(document, base, 4)
        assertEquals(rectangle.vertices, result.base!!.vertices)
        assertEquals(mapOf(0 to 400.0, 2 to 400.0), result.base!!.measuredSides)
        assertEquals(mapOf(1 to 90.0), result.base!!.measuredAngles)
        assertEquals(listOf(Diagonal(0, 2, 500.0)), result.base!!.diagonals)
        assertEquals(document, DrawingHistory(document).edit(result).undo().document)
    }

    @Test fun removingASegmentFromAnOpenPathKeepsBothRemainingStrokes() {
        val base = rectangle.copy(closed = false, measuredSides = mapOf(0 to 400.0, 1 to 300.0, 2 to 400.0))
        val result = removeDrawingSegment(DrawingDocument(base = base), base, 1)
        assertEquals(base.vertices.take(2), result.base!!.vertices)
        assertEquals(base.vertices.drop(2), result.contours.single().vertices)
        assertEquals(mapOf(0 to 400.0), result.contours.single().measuredSides)
        assertFalse(result.base!!.closed)
    }

    @Test fun deletingAnEarlierRoundingKeepsTheLaterChamfer() {
        val initial = DrawingHistory(DrawingDocument(base = rectangle))
        val firstEdit = FormEditing(initial, rectangle, true, emptyList())
        val rounded = firstEdit.apply(firstEdit.newInput(FormKind.Round).withStartVertex(0).copy(first = "20"))
        val nextBase = rounded.document.base!!
        val nextEdit = FormEditing(rounded, nextBase, true, emptyList())
        val chamfered = nextEdit.apply(nextEdit.newInput(FormKind.Chamfer)
            .withStartVertex(nextBase.vertices.lastIndex - 1).copy(first = "15", second = "15")).document
        val result = removeDrawingForm(chamfered, chamfered.base!!, chamfered.formHistory.first())
        assertEquals(5, result.base!!.vertices.size)
        assertTrue(rectangle.vertices[0] in result.base!!.vertices)
        assertTrue(result.base!!.curvedEdges.isEmpty())
        assertTrue(result.formHistory.any { it.name == FormKind.Chamfer.title })
        assertEquals(chamfered, DrawingHistory(chamfered).edit(result).undo().document)
    }

    @Test fun curvedJointsCanStartAndEndADiagonal() {
        val edit = FormEditing(DrawingHistory(DrawingDocument(base = rectangle)), rectangle, true, emptyList())
        val rounded = edit.apply(edit.newInput(FormKind.Round).withStartVertex(0).copy(first = "20")).document.base!!
        val start = rounded.constructionVertexNames.keys.first()
        val end = rounded.constructionVertexNames.keys.last()
        assertFalse(rounded.isCorner(start))
        assertEquals(start, drawingDiagonalStart(rounded, start, blocked = false))
        assertNotNull(drawingDiagonalTarget(rounded, start, end - 1))
        assertNull(drawingDiagonalTarget(rounded, start, 1))
        assertNull(drawingDiagonalStart(rounded, start, blocked = true))
    }
}
