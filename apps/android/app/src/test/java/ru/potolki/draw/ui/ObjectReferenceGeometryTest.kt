package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.geometry.ObjectWall
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind

class ObjectReferenceGeometryTest {
    private val bottom = ObjectWall(0, 1, Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(0.0, 1.0))
    private val right = ObjectWall(1, 2, Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(-1.0, 0.0))
    private val top = ObjectWall(2, 3, Vec2(400.0, 300.0), Vec2(0.0, 300.0), Vec2(0.0, -1.0))

    @Test fun findsCenterFromPerpendicularDistances() {
        val result = positionFromWallDistances(bottom, 80.0, right, 100.0)!!
        assertEquals(300.0, result.x, 1e-8)
        assertEquals(80.0, result.y, 1e-8)
        assertEquals(100.0, result.dist(perpendicularFoot(right, result)), 1e-8)
    }

    @Test fun rejectsParallelOrInvalidMeasurements() {
        assertNull(positionFromWallDistances(bottom, 20.0, top, 40.0))
        assertNull(positionFromWallDistances(bottom, -1.0, right, 20.0))
        assertNull(positionFromWallDistances(bottom, Double.NaN, right, 20.0))
    }

    @Test fun referencePairSkipsParallelWallsAndPrefersNearbyWalls() {
        val pair = defaultReferenceWalls(listOf(bottom, top, right), Vec2(300.0, 80.0))!!
        assertEquals(setOf(bottom.index, right.index), setOf(pair.first.index, pair.second.index))
    }

    @Test fun acceptsInsideAndBoundaryButRejectsOutsideAndConcaveCutout() {
        val polygon = listOf(Vec2(0.0, 0.0), Vec2(4.0, 0.0), Vec2(4.0, 1.0), Vec2(1.0, 1.0), Vec2(1.0, 4.0), Vec2(0.0, 4.0))
        assertTrue(pointInOrOnContour(Vec2(0.5, 2.0), polygon))
        assertTrue(pointInOrOnContour(Vec2(0.0, 2.0), polygon))
        assertFalse(pointInOrOnContour(Vec2(2.0, 2.0), polygon))
        assertFalse(pointInOrOnContour(Vec2(5.0, 0.5), polygon))
    }

    @Test fun remapsChangedSideNumbersAndPreservesLocation() {
        val original = DrawingObject(kind = DrawingObjectKind.SPOTLIGHT, position = Vec2(300.0, 80.0)).withReferences(bottom, right, Vec2(300.0, 80.0))
        val renumberedBottom = bottom.copy(index = 4)
        val renumberedRight = right.copy(index = 5)
        val remapped = remapObjectReferences(original, original, listOf(bottom, right), listOf(renumberedBottom, renumberedRight), false)
        assertEquals(4, remapped.attributes["referenceWall1"]?.toInt())
        assertEquals(5, remapped.attributes["referenceWall2"]?.toInt())
        assertEquals(0.0, remapped.position.dist(original.position), 1e-8)
    }

    @Test fun missingReferenceDoesNotMoveObjectToWrongSide() {
        val original = DrawingObject(kind = DrawingObjectKind.SPOTLIGHT, position = Vec2(300.0, 80.0)).withReferences(bottom, right, Vec2(300.0, 80.0))
        val remapped = remapObjectReferences(original, original, listOf(bottom, right), listOf(bottom, top), false)
        assertFalse(remapped.attributes.containsKey("referenceWall1"))
        assertEquals(original.position, remapped.position)
    }
}
