package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.potolki.draw.document.DrawingContour
import ru.potolki.draw.document.DrawingObject
import ru.potolki.draw.document.DrawingObjectKind

/**
 * Wall attachment for placed objects. The tablet check placed a 180 cm cornice on the 400 cm wall
 * C–D and a free-standing chandelier; these tests keep that behaviour and its edge cases fixed.
 */
class ObjectGeometryTest {
    private val rectangle = DrawingContour(vertices = DrawingForms.rectangle(400.0, 300.0), closed = true)

    private fun objectOn(wallIndex: Int, kind: DrawingObjectKind = DrawingObjectKind.CORNICE, width: Double = 180.0): DrawingObject {
        val wall = rectangle.objectWalls().first { it.index == wallIndex }
        return DrawingObject(kind = kind, position = Vec2(0.0, 0.0))
            .withDimensions(width, 12.0)
            .onWall(wall, wall.lengthCm / 2, 0.0)
    }

    @Test
    fun `walls follow the contour and keep the vertex names`() {
        val walls = rectangle.objectWalls()
        assertEquals(4, walls.size)
        assertEquals(listOf("A–B", "B–C", "C–D", "D–A"), walls.map { it.label })
        assertEquals(listOf(400.0, 300.0, 400.0, 300.0), walls.map { it.lengthCm })
        // Inward normals point into the room for this counter-clockwise rectangle.
        val inside = Vec2(200.0, 150.0)
        walls.forEach { wall ->
            assertTrue("нормаль стены ${wall.label} смотрит наружу", wall.offset(inside) > 0.0)
        }
    }

    @Test
    fun `a cornice sits on the chosen wall and survives a solved contour`() {
        val cornice = objectOn(2)
        val placement = requireNotNull(cornice.wallPlacement)
        assertEquals(2, placement.wallIndex)
        // Centred on the 400 cm wall C–D, which runs from (400, 300) to (0, 300).
        assertEquals(200.0, placement.alongCm, 1e-6)
        assertEquals(300.0, cornice.position.y, 1e-6)
        assertEquals(0.0, cornice.attributes["wallOffsetCm"]?.toDouble() ?: -1.0, 1e-6)

        val resolved = cornice.resolveObjectWall(rectangle.objectWalls())
        assertEquals(cornice.position, resolved.position)
        assertEquals(cornice.rotationDeg, resolved.rotationDeg, 1e-9)
    }

    @Test
    fun `a free object keeps its place when the contour changes shape`() {
        val chandelier = DrawingObject(kind = DrawingObjectKind.CHANDELIER, position = Vec2(173.333, 151.556))
        assertNull("у свободного объекта нет привязки", chandelier.wallPlacement)
        val resolved = chandelier.resolveObjectWall(rectangle.objectWalls())
        assertEquals(chandelier, resolved)
    }

    @Test
    fun `moving a wall object follows the nearest wall and keeps its inset`() {
        val wall = rectangle.objectWalls().first { it.index == 1 }
        val window = DrawingObject(kind = DrawingObjectKind.WINDOW, position = Vec2(0.0, 0.0))
            .withDimensions(120.0, 10.0)
            .onWall(wall, 150.0, 25.0)
        // Drag towards the opposite wall: the object should attach there with the same inset.
        val moved = window.moveObjectTo(Vec2(30.0, 40.0), rectangle.objectWalls())
        val placement = requireNotNull(moved.wallPlacement)
        assertEquals(3, placement.wallIndex)
        assertEquals(25.0, placement.offsetCm, 1e-6)
    }

    @Test
    fun `an object wider than the wall is detached instead of overflowing`() {
        val wall = rectangle.objectWalls().first { it.index == 1 }
        val wide = DrawingObject(kind = DrawingObjectKind.WINDOW, position = Vec2(0.0, 0.0))
            .withDimensions(500.0, 10.0)
            .onWall(wall, 150.0, 0.0)
        val moved = wide.moveObjectTo(Vec2(400.0, 150.0), rectangle.objectWalls())
        // No wall can host 500 cm in this room, so the object must not stay bound to a short wall.
        val placement = moved.wallPlacement
        assertTrue("объект не должен быть привязан к короткой стене", placement == null || placement.wallIndex == 0 || placement.wallIndex == 2)
    }

    @Test
    fun `a whole wall profile spans exactly the chosen side`() {
        val wall = rectangle.objectWalls().first { it.index == 0 }
        val profile = DrawingObject(kind = DrawingObjectKind.PROFILE, position = Vec2(0.0, 0.0))
            .onWholeWall(wall, 0.0)
        assertEquals(400.0, profile.widthCm, 1e-6)
        assertEquals("true", profile.attributes["spanWall"])
        // Solving the contour again must keep the profile spanning the full wall.
        val resolved = profile.resolveObjectWall(rectangle.objectWalls())
        assertEquals(400.0, resolved.widthCm, 1e-6)
    }

    @Test
    fun `copies get fresh identifiers and keep the attachment`() {
        val cornice = objectOn(0)
        val copy = cornice.copyForPlacement()
        assertNotNull(copy.id)
        assertTrue("копия должна получить новый id", copy.id != cornice.id)
        assertEquals(cornice.wallPlacement, copy.wallPlacement)

        val series = cornice.offsetCopies(3, Vec2(20.0, 0.0), 15.0)
        assertEquals(3, series.size)
        assertEquals(3, series.map { it.id }.toSet().size)
        series.forEachIndexed { index, item ->
            assertEquals((index + 1) * 20.0, item.position.x - cornice.position.x, 1e-6)
            assertEquals((index + 1) * 15.0, item.rotationDeg, 1e-6)
        }
    }

    @Test
    fun `a mounted series must fit the wall or it is refused`() {
        val wall = rectangle.objectWalls().first { it.index == 1 }
        val spotlight = DrawingObject(kind = DrawingObjectKind.SPOTLIGHT, position = Vec2(0.0, 0.0))
            .withDimensions(8.0, 8.0)
            .onWall(wall, wall.lengthCm / 2, 0.0)
        // Three copies every 20 cm fit inside 300 cm; every 200 cm they cannot.
        assertTrue(spotlight.fitsWallSeries(wall, 3, 20.0))
        assertEquals(3, spotlight.wallSeries(wall, 3, 20.0, 0.0).size)
        assertFalse(spotlight.fitsWallSeries(wall, 3, 200.0))
        assertTrue(spotlight.wallSeries(wall, 3, 200.0, 0.0).isEmpty())
    }

    @Test
    fun `hit testing finds the object near its outline only`() {
        val cornice = objectOn(2)
        val resolved = cornice.resolveObjectWall(rectangle.objectWalls())
        assertTrue(resolved.hitDistanceCm(cornice.position) <= 1.0)
        // Far above the cornice inside the room there is nothing to hit.
        assertTrue(resolved.hitDistanceCm(Vec2(200.0, 100.0)) > 50.0)
    }
}
