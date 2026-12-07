package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.DrawingForms

class VertexSideRemovalTest {
    private val rectangle = DrawingContour(
        vertices = DrawingForms.rectangle(100.0, 80.0), closed = true, fixedGeometry = true,
    )

    @Test fun removingArcJointDeletesTheEntireArcAndBuildsAStraightSide() {
        val arc = withArc(0)
        val contour = arc.document.base!!
        val joint = contour.curves.single().to
        val points = rectangle.vertices
        val result = removeDrawingVertex(arc.document, contour, joint)
        val joined = result.base!!
        assertTrue(joined.closed)
        assertEquals(listOf(points[0], points[2], points[3]), joined.vertices)
        assertTrue(joined.curvedEdges.isEmpty())
        assertFalse(0 in joined.measuredSides)
        assertEquals(listOf("A", "B", "C"), joined.constructionVertexNames.values.toList())
        assertEquals(arc.document, arc.edit(result).undo().document)
    }

    @Test fun removingFirstVertexWithAnIncomingArcPreservesTheFollowingOrder() {
        val arc = withArc(rectangle.vertices.lastIndex)
        val contour = arc.document.base!!
        val joined = removeDrawingVertex(arc.document, contour, 0).base!!
        assertTrue(joined.closed)
        assertEquals(rectangle.vertices.drop(1), joined.vertices)
        assertTrue(joined.curvedEdges.isEmpty())
        assertEquals(listOf("A", "B", "C"), joined.constructionVertexNames.values.toList())
    }

    @Test fun removingCornerOfTriangleLeavesOneSideBetweenTheRemainingVertices() {
        val triangle = rectangle.copy(vertices = rectangle.vertices.take(3))
        val joined = removeDrawingVertex(DrawingDocument(base = triangle), triangle, 1).base!!
        assertFalse(joined.closed)
        assertEquals(listOf(triangle.vertices.first(), triangle.vertices.last()), joined.vertices)
        assertEquals(1, joined.sides.size)
        assertEquals(listOf("A", "B"), joined.constructionVertexNames.values.toList())
    }

    @Test fun removingEndpointOfOpenContourRemovesItsWholeIncidentCurve() {
        val arc = withArc(0).document.base!!.copy(closed = false)
        val joined = removeDrawingVertex(DrawingDocument(base = arc), arc, 0).base!!
        assertFalse(joined.closed)
        assertEquals(rectangle.vertices.drop(1), joined.vertices)
        assertTrue(joined.curvedEdges.isEmpty())
    }

    @Test fun angleRemovalToolUsesTheSameNewSideAndCanBeReopened() {
        val arc = withArc(0)
        val contour = arc.document.base!!
        val joint = contour.curves.single().to
        val editor = FormEditing(arc, contour, true, emptyList())
        val removed = editor.apply(editor.initial(FormKind.Remove, vertex = joint))
        val joined = removed.document.base!!
        assertEquals(removeDrawingVertex(arc.document, contour, joint).base, joined)
        val midpoint = (joined.vertices[0] + joined.vertices[1]) * 0.5
        val (_, input) = requireNotNull(existingContourLineEditor(removed, true, emptyList(), midpoint, 0.1))
        assertEquals(FormKind.Remove, input.kind)
        assertEquals(joint, input.index)
    }

    private fun withArc(edge: Int): DrawingHistory {
        val editor = FormEditing(DrawingHistory(DrawingDocument(base = rectangle)), rectangle, true, emptyList())
        return editor.apply(editor.initial(FormKind.Arc, edge = edge).copy(first = "5"))
    }
}
