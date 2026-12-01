package ru.potolki.draw.geometry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import ru.potolki.draw.geometry.DrawingEdits.CutoutShape

class DrawingEditsTest {
    private val room = DrawingForms.rectangle(120.0, 100.0)
    private val tolerance = 1e-6

    @Test
    fun `insertion measures from wall start on regular and closing walls`() {
        val regular = DrawingEdits.insertPoint(room, 0, 35.0)
        assertEquals(listOf(room[0], Vec2(35.0, 0.0)) + room.drop(1), regular)
        val closing = DrawingEdits.insertPoint(room, room.lastIndex, 35.0)
        assertEquals(room + Vec2(0.0, 65.0), closing)
        assertEquals(room, DrawingEdits.deleteCorner(closing, closing.lastIndex))
        assertEquals(12_000.0, ContourSolver.polygonArea(closing), tolerance)
        for (distance in listOf(Double.NaN, -1.0, 0.0, 100.0, 101.0)) {
            assertThrows(IllegalArgumentException::class.java) {
                DrawingEdits.insertPoint(room, room.lastIndex, distance)
            }
        }
    }

    @Test
    fun `deletion joins neighbors and rejects a crossing replacement chord`() {
        val triangle = DrawingEdits.deleteCorner(room, 0)
        assertEquals(room.drop(1), triangle)
        assertEquals(6_000.0, ContourSolver.polygonArea(triangle), tolerance)
        assertThrows(IllegalArgumentException::class.java) { DrawingEdits.deleteCorner(triangle, 0) }

        val concave = listOf(
            Vec2(0.0, 0.0), Vec2(200.0, 0.0), Vec2(200.0, 100.0),
            Vec2(100.0, 100.0), Vec2(100.0, 200.0), Vec2(0.0, 200.0)
        )
        assertThrows(IllegalArgumentException::class.java) { DrawingEdits.deleteCorner(concave, 0) }
    }

    @Test
    fun `shift intersects oblique neighbors and works for a closing wall in reverse winding`() {
        val trapezoid = listOf(Vec2(0.0, 0.0), Vec2(120.0, 0.0), Vec2(80.0, 80.0), Vec2(40.0, 80.0))
        val inward = DrawingEdits.shiftWall(trapezoid, 0, 20.0)
        assertPoint(Vec2(10.0, 20.0), inward[0])
        assertPoint(Vec2(110.0, 20.0), inward[1])
        assertEquals(trapezoid.drop(2), inward.drop(2))

        val outward = DrawingEdits.shiftWall(trapezoid, 0, -20.0)
        assertPoint(Vec2(-10.0, -20.0), outward[0])
        assertPoint(Vec2(130.0, -20.0), outward[1])

        val reversed = trapezoid.asReversed()
        val reversedInward = DrawingEdits.shiftWall(reversed, 2, 20.0)
        inward.zip(reversedInward.asReversed()).forEach { (a, b) -> assertPoint(a, b) }
        val closing = listOf(trapezoid[1], trapezoid[2], trapezoid[3], trapezoid[0])
        val shiftedClosing = DrawingEdits.shiftWall(closing, closing.lastIndex, 20.0)
        assertPoint(inward[1], shiftedClosing.first())
        assertPoint(inward[0], shiftedClosing.last())
    }

    @Test
    fun `shift rejects wall collapse and parallel adjacent lines`() {
        val split = DrawingEdits.insertPoint(room, 0, 35.0)
        assertEquals(split, DrawingEdits.shiftWall(split, 0, 0.0))
        assertThrows(IllegalArgumentException::class.java) { DrawingEdits.shiftWall(split, 0, 1.0) }
        for (offset in listOf(100.0, 120.0, Double.POSITIVE_INFINITY)) {
            assertThrows(IllegalArgumentException::class.java) { DrawingEdits.shiftWall(room, 0, offset) }
        }
    }

    @Test
    fun `cutout dimensions are centered and circular width is a diameter`() {
        val center = Vec2(45.0, 75.0)
        for (shape in CutoutShape.entries) {
            val outline = DrawingEdits.placeCutout(room.asReversed(), shape, center, 30.0, 10.0)
            val halfHeight = if (shape == CutoutShape.CIRCLE) 15.0 else 5.0
            assertEquals(center.x - 15.0, outline.minOf { it.x }, tolerance)
            assertEquals(center.x + 15.0, outline.maxOf { it.x }, tolerance)
            assertEquals(center.y - halfHeight, outline.minOf { it.y }, tolerance)
            assertEquals(center.y + halfHeight, outline.maxOf { it.y }, tolerance)
            assertEquals(if (shape == CutoutShape.RECTANGLE) 4 else 48, outline.size)
        }
    }

    @Test
    fun `cutout crossing a concavity is rejected even when its vertices are inside`() {
        val concave = listOf(
            Vec2(0.0, 0.0), Vec2(100.0, 0.0), Vec2(100.0, 100.0), Vec2(60.0, 100.0),
            Vec2(60.0, 50.0), Vec2(40.0, 50.0), Vec2(40.0, 100.0), Vec2(0.0, 100.0)
        )
        assertThrows(IllegalArgumentException::class.java) {
            DrawingEdits.placeCutout(concave, CutoutShape.RECTANGLE, Vec2(50.0, 50.0), 40.0, 20.0)
        }
    }

    @Test
    fun `cutouts cannot touch the outer wall or overlap other cutouts`() {
        assertThrows(IllegalArgumentException::class.java) {
            DrawingEdits.placeCutout(room, CutoutShape.CIRCLE, Vec2(10.0, 40.0), 20.0)
        }
        val existing = DrawingEdits.placeCutout(room, CutoutShape.RECTANGLE, Vec2(40.0, 40.0), 20.0)
        val separate = DrawingEdits.placeCutout(room, CutoutShape.CIRCLE, Vec2(80.0, 40.0), 20.0,
            existingCutouts = listOf(existing))
        DrawingEdits.validateCutouts(room, listOf(existing, separate.asReversed()))

        val touching = DrawingEdits.placeCutout(room, CutoutShape.RECTANGLE, Vec2(60.0, 40.0), 20.0)
        val crossing = DrawingEdits.placeCutout(room, CutoutShape.RECTANGLE, Vec2(50.0, 40.0), 20.0)
        val nested = DrawingEdits.placeCutout(room, CutoutShape.RECTANGLE, Vec2(40.0, 40.0), 5.0)
        for (invalid in listOf(touching, crossing, nested)) {
            assertThrows(IllegalArgumentException::class.java) {
                DrawingEdits.validateCutouts(room, listOf(existing, invalid))
            }
        }
    }

    private fun assertPoint(expected: Vec2, actual: Vec2) {
        assertEquals(expected.x, actual.x, tolerance)
        assertEquals(expected.y, actual.y, tolerance)
    }
}
