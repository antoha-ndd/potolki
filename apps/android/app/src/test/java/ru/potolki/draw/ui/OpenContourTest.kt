package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.EuroKraabMark
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind
import ru.potolki.draw.geometry.Diagonal
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.onWall
import ru.potolki.draw.geometry.wallPlacement

class OpenContourTest {
    private val points = listOf(Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 80.0), Vec2(0.0, 80.0))

    @Test fun opensSelectedSideAndKeepsRemainingMeasurements() {
        val contour = DrawingContour(vertices = points, closed = true,
            measuredSides = mapOf(0 to 100.0, 1 to 80.0, 2 to 100.0, 3 to 80.0),
            measuredAngles = mapOf(0 to 90.0, 1 to 90.0, 2 to 90.0, 3 to 90.0),
            diagonals = listOf(Diagonal(0, 2, 128.0)))
        val result = openContourAt(DrawingDocument(base = contour), contour, 1)
        val opened = result.base!!
        assertFalse(opened.closed)
        assertEquals(listOf(points[2], points[3], points[0], points[1]), opened.vertices)
        assertEquals(mapOf(0 to 100.0, 1 to 80.0, 2 to 100.0), opened.measuredSides)
        assertEquals(mapOf(1 to 90.0, 2 to 90.0), opened.measuredAngles)
        assertEquals(listOf(Diagonal(2, 0, 128.0)), opened.diagonals)
    }

    @Test fun remapsCurvesAndMarksAndDropsMarkOnRemovedSide() {
        val contour = DrawingContour(vertices = points, closed = true, curvedEdges = setOf(0, 3))
        val keep = EuroKraabMark(contour.id, 0, 1)
        val removed = EuroKraabMark(contour.id, 1, 2)
        val result = openContourAt(DrawingDocument(base = contour, euroKraabMarks = listOf(keep, removed)), contour, 1)
        assertEquals(setOf(1, 2), result.base!!.curvedEdges)
        assertEquals(listOf(keep.copy(from = 2, to = 3)), result.euroKraabMarks)
    }

    @Test fun rejectsInvalidOrAlreadyOpenContours() {
        val contour = DrawingContour(vertices = points, closed = true)
        assertThrows(IllegalArgumentException::class.java) { openContourAt(DrawingDocument(base = contour), contour, 4) }
        assertThrows(IllegalArgumentException::class.java) { openContourAt(DrawingDocument(base = contour.copy(closed = false)), contour.copy(closed = false), 0) }
    }

    @Test fun preservesObjectsOnRetainedWallsAndDetachesRemovedWall() {
        val contour = DrawingContour(vertices = points, closed = true)
        val walls = contour.objectWalls()
        val kept = DrawingObject(kind = DrawingObjectKind.PIPE, position = points[0]).onWall(walls[0], 30.0, 5.0)
        val removed = DrawingObject(kind = DrawingObjectKind.PIPE, position = points[0]).onWall(walls[1], 30.0, 5.0)
        val result = openContourAt(DrawingDocument(base = contour, objects = listOf(kept, removed)), contour, 1)
        assertEquals(2, result.objects[0].wallPlacement?.wallIndex)
        assertEquals(kept.position.x, result.objects[0].position.x, 0.00001)
        assertEquals(kept.position.y, result.objects[0].position.y, 0.00001)
        assertNull(result.objects[1].wallPlacement)
        assertEquals(removed.position.x, result.objects[1].position.x, 0.00001)
        assertEquals(removed.position.y, result.objects[1].position.y, 0.00001)
    }

    @Test fun preservesWallObjectPositionForClockwiseContour() {
        val contour = DrawingContour(vertices = points.reversed(), closed = true)
        val obj = DrawingObject(kind = DrawingObjectKind.PIPE, position = points[0])
            .onWall(contour.objectWalls()[0], 30.0, 5.0)
        val result = openContourAt(DrawingDocument(base = contour, objects = listOf(obj)), contour, 1)
        assertEquals(2, result.objects.single().wallPlacement?.wallIndex)
        assertEquals(obj.position.x, result.objects.single().position.x, 0.00001)
        assertEquals(obj.position.y, result.objects.single().position.y, 0.00001)
    }
}
