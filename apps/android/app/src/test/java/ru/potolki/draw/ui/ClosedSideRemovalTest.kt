package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingHistory
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.DrawingForms
import ru.potolki.draw.geometry.Vec2

class ClosedSideRemovalTest {
    @Test fun removingChamferJoinsWallsResetsTheirMeasurementsAndReindexesTheRest() {
        val points = listOf(Vec2(0.0, 0.0), Vec2(80.0, 0.0), Vec2(100.0, 20.0), Vec2(100.0, 80.0), Vec2(0.0, 80.0))
        val contour = DrawingContour(
            vertices = points, closed = true, fixedGeometry = true,
            measuredSides = mapOf(0 to 80.0, 1 to 28.3, 2 to 60.0, 3 to 100.0, 4 to 80.0),
            measuredAngles = mapOf(0 to 90.0, 1 to 135.0, 2 to 135.0, 3 to 90.0, 4 to 90.0),
            diagonals = listOf(Diagonal(0, 3, 128.1), Diagonal(1, 4, 113.1)),
        )
        val document = DrawingDocument(base = contour)
        val result = removeDrawingSegment(document, contour, 1)
        val joined = result.base!!
        assertTrue(joined.closed)
        assertEquals(listOf(points[0], Vec2(100.0, 0.0), points[3], points[4]), joined.vertices)
        assertEquals(mapOf(2 to 100.0, 3 to 80.0), joined.measuredSides)
        assertEquals(mapOf(3 to 90.0), joined.measuredAngles)
        assertEquals(listOf(Diagonal(0, 2, 128.1)), joined.diagonals)
        assertEquals(listOf("A", "B", "C", "D"), joined.constructionVertexNames.values.toList())
        assertEquals(document, DrawingHistory(document).edit(result).undo().document)
    }

    @Test fun parallelWallsJoinAtTheMiddleOfTheDeletedSide() {
        val points = DrawingForms.rectangle(100.0, 80.0)
        val contour = DrawingContour(vertices = points, closed = true, measuredSides = mapOf(2 to 100.0))
        val joined = removeDrawingSegment(DrawingDocument(base = contour), contour, 0).base!!
        assertTrue(joined.closed)
        assertEquals(listOf(Vec2(50.0, 0.0), points[2], points[3]), joined.vertices)
        assertEquals(mapOf(1 to 100.0), joined.measuredSides)
    }

    @Test fun aNeighbourWithAnUnchangedEndpointStillLosesItsMeasurements() {
        val rectangle = DrawingForms.rectangle(100.0, 80.0)
        val points = rectangle.take(1) + Vec2(50.0, 0.0) + rectangle.drop(1)
        val contour = DrawingContour(
            vertices = points, closed = true,
            measuredSides = mapOf(0 to 50.0, 1 to 50.0, 2 to 80.0, 3 to 100.0, 4 to 80.0),
            measuredAngles = points.indices.associateWith { 90.0 },
        )
        val joined = removeDrawingSegment(DrawingDocument(base = contour), contour, 1).base!!
        assertEquals(rectangle, joined.vertices)
        assertEquals(mapOf(2 to 100.0, 3 to 80.0), joined.measuredSides)
        assertEquals(mapOf(3 to 90.0), joined.measuredAngles)
    }

    @Test fun removingClosingSideKeepsTheFirstLetterAtTheJoin() {
        val points = listOf(Vec2(20.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 80.0), Vec2(0.0, 80.0), Vec2(0.0, 20.0))
        val contour = DrawingContour(vertices = points, closed = true, measuredAngles = points.indices.associateWith { 90.0 })
        val joined = removeDrawingSegment(DrawingDocument(base = contour), contour, points.lastIndex).base!!
        assertTrue(joined.closed)
        assertEquals(listOf(Vec2(0.0, 0.0), points[1], points[2], points[3]), joined.vertices)
        assertEquals(mapOf(2 to 90.0), joined.measuredAngles)
    }

    @Test fun aSideNextToAnArcJoinsAtTheArcEndpoint() {
        val rectangle = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0), closed = true, fixedGeometry = true)
        val editor = FormEditing(DrawingHistory(DrawingDocument(base = rectangle)), rectangle, true, emptyList())
        val document = editor.apply(editor.initial(FormKind.Arc, edge = 0).copy(first = "5")).document
        val contour = document.base!!
        val arc = contour.curves.single()
        val joined = removeDrawingSegment(document, contour, arc.to).base!!
        assertTrue(joined.closed)
        assertEquals(contour.vertices.take(arc.to + 1), joined.vertices.take(arc.to + 1))
        assertEquals(contour.curvedEdges, joined.curvedEdges)
        assertEquals(listOf("A", "B", "C"), joined.constructionVertexNames.values.toList())
    }

    @Test fun removingASideOfATriangleLeavesTheDrawingIntact() {
        val contour = DrawingContour(vertices = DrawingForms.rectangle(100.0, 80.0).take(3), closed = true)
        val document = DrawingDocument(base = contour)
        assertThrows(IllegalArgumentException::class.java) { removeDrawingSegment(document, contour, 0) }
        assertEquals(contour, document.base)
    }
}
