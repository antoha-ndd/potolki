package ru.potolki.draw.ui

import org.junit.Assert.*
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingDocument
import ru.potolki.draw.document.DrawingLibrary
import ru.potolki.draw.document.DrawingLibraryJson
import ru.potolki.draw.geometry.Vec2
import ru.potolki.draw.geometry.objectWalls
import ru.potolki.draw.geometry.ObjectWall
import kotlin.math.cos
import kotlin.math.sin

class FormWallPositionTest {
    private val walls = DrawingContour(
        vertices = listOf(Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0)),
        closed = true,
    ).objectWalls()

    @Test fun findsCenterFromPerpendicularDistances() {
        val center = centerFromWalls(walls[0], 50.0, walls[3], 70.0)
        assertEquals(70.0, center.x, 0.0001)
        assertEquals(50.0, center.y, 0.0001)
    }

    @Test fun rejectsParallelWalls() {
        assertThrows(IllegalArgumentException::class.java) {
            centerFromWalls(walls[0], 50.0, walls[2], 70.0)
        }
    }

    @Test fun wallAngleMustBeAtLeastTenDegreesInEitherDirection() {
        fun wall(angle: Double): ObjectWall {
            val radians = Math.toRadians(angle)
            val direction = Vec2(cos(radians), sin(radians))
            return ObjectWall(4, 5, Vec2(0.0, 0.0), direction * 100.0,
                Vec2(-direction.y, direction.x))
        }
        assertFalse(wallsHaveUsableAngle(walls[0], wall(9.9)))
        assertFalse(wallsHaveUsableAngle(walls[0], wall(170.1)))
        assertTrue(wallsHaveUsableAngle(walls[0], wall(10.0)))
        assertTrue(wallsHaveUsableAngle(walls[0], wall(170.0)))
        assertThrows(IllegalArgumentException::class.java) { centerFromWalls(walls[0], 50.0, wall(9.9), 70.0) }
    }

    @Test fun wallReferencesSurviveSavingAndProducePerpendicularDimensions() {
        val cutout = DrawingContour(id = "hole", vertices = listOf(
            Vec2(60.0, 40.0), Vec2(80.0, 40.0), Vec2(80.0, 60.0), Vec2(60.0, 60.0),
        ), closed = true, isCutout = true, positioningWalls = listOf(0, 3))
        val document = DrawingDocument(base = DrawingContour(vertices = listOf(
            Vec2(0.0, 0.0), Vec2(400.0, 0.0), Vec2(400.0, 300.0), Vec2(0.0, 300.0),
        ), closed = true), contours = listOf(cutout))
        val restored = DrawingLibraryJson.decode(DrawingLibraryJson.encode(DrawingLibrary(listOf(document)))).current
        val lines = formWallDimensions(requireNotNull(restored.base), restored.contours.single())
        assertEquals(2, lines.size)
        assertEquals(50.0, lines[0].start.dist(lines[0].end), 0.0001)
        assertEquals(70.0, lines[1].start.dist(lines[1].end), 0.0001)
    }
}
